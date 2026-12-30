package io.github.gobinathm.portalistv.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.common.log.Log
import io.github.gobinathm.portalistv.core.data.FavoritesRepository
import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.RecentChannelsRepository
import io.github.gobinathm.portalistv.core.data.WatchProgressRepository
import io.github.gobinathm.portalistv.core.data.source.ContentSources
import io.github.gobinathm.portalistv.core.datastore.PlayerAction
import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.FAVORITES_CATEGORY
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.PlayerEngine
import io.github.gobinathm.portalistv.core.model.Programme
import io.github.gobinathm.portalistv.core.model.RECENT_CATEGORY
import io.github.gobinathm.portalistv.core.model.WatchProgress
import io.github.gobinathm.portalistv.core.player.MediaSource
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.Player
import io.github.gobinathm.portalistv.core.player.PlayerFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import kotlin.math.sign

data class PlayerUiState(
    val channel: LiveChannel? = null,
    /** Asking the portal for the stream link. */
    val resolving: Boolean = true,
    /** The portal could not provide a stream for this channel. */
    val linkFailed: Boolean = false,
    /** Continue in a picture-in-picture window when the user presses Home. */
    val pictureInPicture: Boolean = false,
    /** A stream to hand to the external player app; cleared once launched. */
    val externalStream: MediaSource? = null,
    /** The profile uses an external player, but no installed app can open the stream. */
    val noExternalPlayer: Boolean = false,
    /** Digits typed on the remote so far, before they jump to that channel number. */
    val typedNumber: String = "",
    /** A typed channel number that doesn't exist in this lineup; shown briefly. */
    val numberNotFound: Int? = null,
    /** Now/next for the channel, when the portal has a guide for it. */
    val guide: List<Programme> = emptyList(),
    /** What's playing when it's a movie or an episode rather than a channel. */
    val vod: VodTitle? = null,
    /** [vod] is a past programme of a channel. */
    val catchup: Boolean = false,
    /** Where left/right presses are taking playback; it seeks there once they pause. */
    val scrubTargetMs: Long? = null,
    /** Shown briefly after a remote button added (true) or removed (false) the channel as a favorite. */
    val favoriteChanged: Boolean? = null,
)

/**
 * The sleep timer: [minutes] chosen (null when off), when it ends, whether the last minute has begun,
 * and whether it has stopped playback. Kept apart from [PlayerUiState], which each channel change resets.
 */
data class SleepTimer(
    val minutes: Int? = null,
    val endsAtMillis: Long? = null,
    val warning: Boolean = false,
    val stopped: Boolean = false,
)

/** The sleep timer's choices, in minutes. */
internal val SLEEP_CHOICES = listOf(15, 30, 60, 90, 120)
private const val SLEEP_WARNING_MS = 60_000L
private const val MINUTE_MS = 60_000L

data class VodTitle(val title: String, val subtitle: String?)

/**
 * Plays a live channel and zaps through its category, or plays a movie or episode and keeps track
 * of how far it got. Owns the [Player] for the screen's lifetime, created once the settings are
 * read; profiles set to an external player get no internal player.
 */
@HiltViewModel
@Suppress("LongParameterList", "TooManyFunctions") // Injected collaborators; one entry point per player action.
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ProfileRepository,
    private val sources: ContentSources,
    private val settings: SettingsRepository,
    private val favorites: FavoritesRepository,
    private val recents: RecentChannelsRepository,
    private val watchProgress: WatchProgressRepository,
    private val playerFactory: PlayerFactory,
) : ViewModel() {
    private val profileId: Long = savedStateHandle[ARG_PROFILE_ID] ?: 0L
    private val categoryId: String = savedStateHandle[ARG_CATEGORY_ID] ?: ALL_CATEGORIES
    private val page: Int = savedStateHandle[ARG_PAGE] ?: 1
    private val channelId: String? = savedStateHandle[ARG_CHANNEL_ID]

    private val vod: VodRequest? = VodRequest.from(savedStateHandle)

    private val _player = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var source: ContentSource? = null
    private var lineup: ChannelLineup? = null
    private var tuneJob: Job? = null
    private var loadJob: Job? = null

    /** The movie or episode has played, so there is a position worth going back to. */
    private var started = false
    private var guideJob: Job? = null
    private var numberJob: Job? = null
    private var zapJob: Job? = null

    /** Channel presses not carried out yet, up minus down: they add up while a page of channels loads. */
    private var pendingSteps = 0
    private var progressJob: Job? = null
    private var scrubJob: Job? = null
    private var noticeJob: Job? = null
    private var previousChannel: LiveChannel? = null
    private var catchupPositionMs = 0L

    private val _sleep = MutableStateFlow(SleepTimer())
    val sleep: StateFlow<SleepTimer> = _sleep.asStateFlow()
    private var sleepJob: Job? = null

    /** What the remote's extra buttons do; read with the settings when the screen opens. */
    var keyBindings: Map<Int, PlayerAction> = emptyMap()
        private set

    init {
        load()
    }

    /** Reads the profile and its lineup, then starts what was asked for. */
    private fun load() {
        loadJob?.cancel()
        _state.update { it.copy(resolving = true, linkFailed = false) }
        loadJob = viewModelScope.launch {
            val profile = repository.get(profileId)
            if (profile == null) {
                _state.update { it.copy(resolving = false, linkFailed = true) }
                return@launch
            }
            val appSettings = settings.settings.first()
            keyBindings = appSettings.keyBindings
            val external = profile.playback.engine == PlayerEngine.EXTERNAL
            if (!external && _player.value == null) _player.value = playerFactory.create(appSettings.player)
            _state.update { it.copy(pictureInPicture = appSettings.pictureInPicture && !external) }
            val contentSource = try {
                sources.forProfile(profile)
            } catch (e: IOException) {
                Log.w(TAG, e) { "The portal's address can't be used" }
                _state.update { it.copy(resolving = false, linkFailed = true) }
                return@launch
            }
            source = contentSource
            if (vod != null) {
                playVod(vod, resume = !vod.startOver)
                return@launch
            }
            val channels = lineup(contentSource, appSettings.showAdultContent).also { lineup = it }
            val start = runCatching { channels.load(page) }.getOrDefault(emptyList())
            ensureActive()
            start.firstOrNull { it.id == channelId }?.let(::tune)
                ?: _state.update { it.copy(resolving = false, linkFailed = true) }
        }
    }

    /** Asks the portal for a fresh link after a failure, starting over if nothing was loaded yet. */
    fun retry() {
        val request = vod
        val channel = _state.value.channel
        when {
            source == null -> load()
            request != null -> playVod(request, resume = resumeOnRetry(request.startOver, started))
            channel != null -> tune(channel)
            else -> load()
        }
    }

    /** Next (+1) or previous (-1) channel. Rapid presses cancel tuning of the channels skipped over. */
    fun zap(step: Int) {
        val channels = lineup ?: return
        if (zapJob?.isActive == true) {
            pendingSteps += step
            return
        }
        cancelChannelLookup()
        pendingSteps = step
        zapJob = viewModelScope.launch {
            while (pendingSteps != 0) {
                val next = pendingSteps.sign
                val channel = _state.value.channel?.let { runCatching { channels.neighbour(it, next) }.getOrNull() }
                ensureActive()
                if (channel == null) break
                pendingSteps -= next
                tune(channel)
            }
        }
    }

    /** Gives up a channel number or channel change still in progress: the latest button decides. */
    private fun cancelChannelLookup() {
        numberJob?.cancel()
        zapJob?.cancel()
        _state.update { it.copy(typedNumber = "", numberNotFound = null) }
    }

    /**
     * A digit from the remote. The number is taken after a short pause, or at once when it has as
     * many digits as channel numbers can have.
     */
    fun typeDigit(digit: Int) {
        // Movies have no channel numbers to jump to.
        if (vod != null) return
        val typed = (_state.value.typedNumber + digit).takeLast(MAX_NUMBER_DIGITS)
        cancelChannelLookup()
        _state.update { it.copy(typedNumber = typed) }
        numberJob = viewModelScope.launch {
            if (typed.length < MAX_NUMBER_DIGITS) delay(NUMBER_ENTRY_MS)
            _state.update { it.copy(typedNumber = "") }
            val number = typed.toInt()
            val found = runCatching { lineup?.findNumber(number) }.getOrNull()
            ensureActive()
            if (found != null) {
                tune(found)
            } else {
                _state.update { it.copy(numberNotFound = number) }
                delay(NUMBER_ENTRY_MS)
                _state.update { it.copy(numberNotFound = null) }
            }
        }
    }

    /**
     * Moves the seek target forward or back without seeking yet, like other streaming apps: the
     * picture keeps playing while the target is chosen, and one seek follows a short pause.
     */
    fun scrub(forward: Boolean, repeatCount: Int) {
        val player = _player.value ?: return
        val playback = player.state.value
        if (!playback.seekable || playback.durationMs <= 0) return
        val from = _state.value.scrubTargetMs ?: playback.positionMs
        val target = scrubTarget(from, forward, repeatCount, playback.durationMs)
        _state.update { it.copy(scrubTargetMs = target) }
        scrubJob?.cancel()
        scrubJob = viewModelScope.launch {
            delay(SCRUB_COMMIT_MS)
            player.seekTo(target)
            // The picture doesn't move while paused, so a skip would look stuck: play from there.
            if (player.state.value.status == PlaybackState.Status.PAUSED) player.resume()
            _state.update { it.copy(scrubTargetMs = null) }
        }
    }

    /** Back to the channel watched before this one, as the "last channel" button does on a set-top box. */
    fun lastChannel() {
        val channel = previousChannel ?: return
        cancelChannelLookup()
        tune(channel)
    }

    /** Adds the channel playing to favorites, or removes it, and says which briefly. */
    fun toggleFavorite() {
        val channel = _state.value.channel ?: return
        viewModelScope.launch {
            val added = favorites.toggle(profileId, channel)
            _state.update { it.copy(favoriteChanged = added) }
            noticeJob?.cancel()
            noticeJob = launch {
                delay(NUMBER_ENTRY_MS)
                _state.update { it.copy(favoriteChanged = null) }
            }
        }
    }

    /**
     * Stops playback while the app is in the background, remembering where a movie got to. Whatever is
     * still being asked of the portal is given up, or its answer would start playing in the background.
     */
    fun onBackground() {
        saveProgress()
        cancelChannelLookup()
        listOf(loadJob, tuneJob, guideJob, progressJob, scrubJob).forEach { it?.cancel() }
        _state.update { it.copy(scrubTargetMs = null) }
        _player.value?.stop()
    }

    /** Starts the sleep timer for [minutes], or turns it off (null). Choosing again starts it over. */
    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null) {
            _sleep.value = SleepTimer()
            return
        }
        val totalMs = minutes * MINUTE_MS
        _sleep.value = SleepTimer(minutes, endsAtMillis = System.currentTimeMillis() + totalMs)
        sleepJob = viewModelScope.launch {
            delay(totalMs - SLEEP_WARNING_MS)
            _sleep.update { it.copy(warning = true) }
            delay(SLEEP_WARNING_MS)
            onBackground()
            _sleep.value = SleepTimer(stopped = true)
        }
    }

    /** A button pressed after the sleep timer stopped playback: carry on watching. */
    fun wakeFromSleep() {
        if (!_sleep.value.stopped) return
        _sleep.value = SleepTimer()
        onForeground()
    }

    /**
     * Re-tunes on return: links expire, so a fresh one is requested. A movie resumes where it stopped,
     * and a screen left before it had loaded starts over.
     */
    fun onForeground() = retry()

    private fun playVod(request: VodRequest, resume: Boolean) {
        val contentSource = source ?: return
        tuneJob?.cancel()
        progressJob?.cancel()
        _state.update {
            PlayerUiState(vod = request.title, catchup = request.isCatchup, pictureInPicture = it.pictureInPicture)
        }
        tuneJob = viewModelScope.launch {
            try {
                val url = contentSource.urlOf(request)
                val startMs = if (resume) resumePosition(request) else 0
                val media = MediaSource(
                    url,
                    listOfNotNull(request.title.title, request.title.subtitle).joinToString("  ·  "),
                    isLive = false,
                    userAgent = contentSource.playbackUserAgent,
                    startMs = startMs,
                )
                val player = _player.value
                if (player != null) {
                    player.play(media)
                    _state.update { it.copy(resolving = false) }
                } else {
                    _state.update { it.copy(resolving = false, externalStream = media) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, e) { "No stream link for on-demand item ${request.playback.itemId}" }
                _state.update { it.copy(resolving = false, linkFailed = true) }
            }
        }
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(PROGRESS_SAVE_MS)
                saveProgress()
            }
        }
    }

    private suspend fun resumePosition(request: VodRequest): Long =
        if (request.isCatchup) catchupPositionMs else watchProgress.get(profileId, request.playback)?.resumeMs ?: 0

    /** Stores the position of the movie or episode playing; nothing for live TV or before it starts. */
    private fun saveProgress() {
        val request = vod
        // Nothing to keep before the stream has started, or for live TV.
        val playback = _player.value?.state?.value?.takeIf { it.durationMs > 0 && it.positionMs > 0 }
        if (request == null || playback == null) return
        started = true
        if (request.isCatchup) {
            // Only for coming back to the app: the portal deletes it in a few days, so it isn't listed on Home.
            catchupPositionMs = playback.positionMs
            return
        }
        val progress = WatchProgress(
            playback = request.playback,
            title = request.title.title,
            subtitle = request.title.subtitle,
            posterUrl = request.posterUrl,
            isSeries = request.isSeries,
            positionMs = playback.positionMs,
            durationMs = playback.durationMs,
            updatedAtMillis = System.currentTimeMillis(),
        )
        // Not the view model's scope: the last save happens as the screen closes.
        progressScope.launch { watchProgress.save(profileId, progress) }
    }

    /** Favorites and recent channels come from the device; other categories page through the portal. */
    private fun lineup(contentSource: ContentSource, showAdult: Boolean): ChannelLineup = when (categoryId) {
        FAVORITES_CATEGORY -> ChannelLineup(
            fetch = { favorites.getChannels(profileId).let { PagedResult(it, it.size, pageCount = 1) } },
            showAdult = showAdult,
        )
        RECENT_CATEGORY -> ChannelLineup(
            fetch = { recents.getChannels(profileId).let { PagedResult(it, it.size, pageCount = 1) } },
            showAdult = showAdult,
        )
        else -> ChannelLineup(contentSource, categoryId, showAdult)
    }

    private fun tune(channel: LiveChannel) {
        val contentSource = source ?: return
        _state.value.channel?.takeIf { it.id != channel.id }?.let { previousChannel = it }
        tuneJob?.cancel()
        guideJob?.cancel()
        _state.update {
            PlayerUiState(channel = channel, pictureInPicture = it.pictureInPicture, typedNumber = it.typedNumber)
        }
        guideJob = viewModelScope.launch {
            // Best effort: the guide is a nice-to-have next to the picture.
            val guide = runCatching { contentSource.nowNext(channel) }.getOrDefault(emptyList())
            ensureActive()
            _state.update { if (it.channel?.id == channel.id) it.copy(guide = guide) else it }
        }
        tuneJob = viewModelScope.launch {
            try {
                val url = contentSource.streamUrl(channel)
                val title = listOfNotNull(channel.number?.toString(), channel.name).joinToString("  ")
                val media = MediaSource(url, title, isLive = true, userAgent = contentSource.playbackUserAgent)
                val player = _player.value
                if (player != null) {
                    player.play(media)
                    _state.update { it.copy(resolving = false) }
                } else {
                    _state.update { it.copy(resolving = false, externalStream = media) }
                }
                // Not the tune job: zapping on would cancel it before the channel is remembered.
                progressScope.launch { recents.record(profileId, channel) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, e) { "No stream link for channel ${channel.id}" }
                _state.update { it.copy(resolving = false, linkFailed = true) }
            }
        }
    }

    /** The screen started the external player, or found none. */
    fun onExternalLaunched(found: Boolean) {
        _state.update { it.copy(externalStream = null, noExternalPlayer = !found) }
    }

    override fun onCleared() {
        saveProgress()
        _player.value?.release()
    }

    companion object {
        const val ARG_PROFILE_ID = "profileId"
        const val ARG_CATEGORY_ID = "categoryId"
        const val ARG_PAGE = "page"
        const val ARG_CHANNEL_ID = "channelId"
        private const val MAX_NUMBER_DIGITS = 4
        private const val NUMBER_ENTRY_MS = 2_000L
        private const val PROGRESS_SAVE_MS = 15_000L

        /** Outlives the screen, so the position is saved even as the player closes. */
        private val progressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private const val TAG = "Player"
    }
}

private suspend fun ContentSource.urlOf(request: VodRequest): String =
    if (request.isCatchup) catchupUrl(request.playback.itemId) else vodStreamUrl(request.playback)
