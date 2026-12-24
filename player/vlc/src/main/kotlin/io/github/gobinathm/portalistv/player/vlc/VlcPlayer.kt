package io.github.gobinathm.portalistv.player.vlc

import android.content.Context
import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import io.github.gobinathm.portalistv.core.player.AspectMode
import io.github.gobinathm.portalistv.core.player.Deinterlace
import io.github.gobinathm.portalistv.core.player.HardwareDecoding
import io.github.gobinathm.portalistv.core.player.MediaSource
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.PlaybackState.Status
import io.github.gobinathm.portalistv.core.player.Player
import io.github.gobinathm.portalistv.core.player.PlayerError
import io.github.gobinathm.portalistv.core.player.PlayerSettings
import io.github.gobinathm.portalistv.core.player.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.concurrent.Executors
import org.videolan.R as VlcR

/**
 * [Player] on libVLC. Create and use it on the main thread; libVLC delivers events there too.
 * Calls that can block on the network (changing media, stopping, seeking) run in order on a
 * private thread, so a stalled stream never freezes the UI.
 */
@Suppress("TooManyFunctions") // Most are the Player interface.
internal class VlcPlayer(
    context: Context,
    private val settings: PlayerSettings,
    verboseLogging: Boolean,
) : Player {
    // LibVLC appends its own defaults to the list it is given, so it must be mutable.
    private val libVlc = LibVLC(
        context.applicationContext,
        ArrayList(vlcOptions(settings, verboseLogging, textSubtitles = VlcFonts.prepare(context))),
    )
    private val mediaPlayer = MediaPlayer(libVlc)
    private var videoLayout: VLCVideoLayout? = null
    private val control = Executors.newSingleThreadExecutor { Thread(it, "Portalis-VLC") }

    private var source: MediaSource? = null

    /** A skip in a recording that hasn't been seen to land yet; see [SeekGoal]. */
    private var goal: SeekGoal? = null

    private val _state = MutableStateFlow(PlaybackState(aspect = settings.defaultAspect))
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    init {
        mediaPlayer.setEventListener(::onEvent)
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        AndroidView(
            factory = { context ->
                VLCVideoLayout(context).also {
                    mediaPlayer.attachViews(it, null, ENABLE_SUBTITLES, USE_TEXTURE_VIEW)
                    videoLayout = it
                    applyAspect()
                }
            },
            modifier = modifier,
            onRelease = {
                videoLayout = null
                mediaPlayer.detachViews()
            },
        )
    }

    override fun play(media: MediaSource) {
        _state.value = PlaybackState(status = Status.OPENING, aspect = _state.value.aspect)
        source = media
        // Recordings ignore the start time option, so they skip there once open.
        goal = media.startMs.takeIf { it > 0 && media.isRecording }?.let { SeekGoal(it, 0, now()).again(0, now()) }
        open(media)
    }

    private fun open(media: MediaSource) {
        control.execute {
            val vlcMedia = Media(libVlc, media.url.toUri()).apply {
                setHWDecoderEnabled(
                    settings.hardwareDecoding != HardwareDecoding.OFF,
                    settings.hardwareDecoding == HardwareDecoding.ON,
                )
                addOption(":network-caching=${settings.networkCachingMs}")
                media.userAgent?.let { addOption(":http-user-agent=${httpSafeAgent(it)}") }
                // Starting at the position avoids playing the opening seconds before a seek.
                if (media.startMs > 0) addOption(":start-time=${media.startMs / MILLIS_PER_SECOND}")
            }
            // Waits for the previous stream's input thread to close.
            mediaPlayer.media = vlcMedia
            // The player holds its own reference.
            vlcMedia.release()
            mediaPlayer.play()
        }
    }

    override fun pause() = control.execute { mediaPlayer.pause() }

    override fun resume() = control.execute { mediaPlayer.play() }

    override fun seekTo(positionMs: Long) {
        if (!_state.value.seekable) return
        val target = positionMs.coerceAtLeast(0)
        if (source?.isRecording == true) goal = SeekGoal(target, _state.value.positionMs, now())
        setTime(target)
    }

    private fun setTime(positionMs: Long) = control.execute { mediaPlayer.setTime(positionMs, FAST_SEEK) }

    /** The position moved. While a skip is on its way the target stays on screen instead. */
    private fun onTime(positionMs: Long) {
        val skip = goal
        when (skip?.check(positionMs, now())) {
            SeekGoal.Outcome.WAIT -> return
            SeekGoal.Outcome.REOPEN -> source?.let {
                goal = skip.again(0, now())
                _state.update { state -> state.copy(status = Status.BUFFERING, positionMs = skip.targetMs) }
                open(it)
            }
            SeekGoal.Outcome.RETRY -> {
                goal = skip.again(positionMs, now())
                setTime(skip.targetMs)
            }
            SeekGoal.Outcome.LANDED, SeekGoal.Outcome.GIVE_UP, null -> {
                goal = null
                _state.update { it.copy(positionMs = positionMs) }
            }
        }
    }

    /** The length is known as soon as a recording's segment list is in: the moment it takes a seek. */
    private fun onLength(durationMs: Long) {
        _state.update { it.copy(durationMs = durationMs) }
        val skip = goal?.takeIf { durationMs > 0 && it.isReopened } ?: return
        goal = skip.again(0, now())
        setTime(skip.targetMs)
    }

    private fun now() = SystemClock.elapsedRealtime()

    override fun stop() = control.execute { mediaPlayer.stop() }

    override fun selectAudioTrack(id: Int) = control.execute {
        mediaPlayer.setAudioTrack(id)
        refreshTracks()
    }

    override fun selectSubtitleTrack(id: Int?) = control.execute {
        mediaPlayer.setSpuTrack(id ?: DISABLED_TRACK)
        refreshTracks()
    }

    override fun setAspect(mode: AspectMode) {
        _state.update { it.copy(aspect = mode) }
        applyAspect()
    }

    /**
     * libVLC drops the scale unless a view is attached, starts every view at best fit, and can work
     * out Fill and Stretch only once it knows the picture's size. So this runs again for each new
     * view and each new picture, not just when the choice changes.
     *
     * The fixed zooms enlarge only the video's view, so subtitles stay whole and on screen.
     */
    private fun applyAspect() {
        val mode = _state.value.aspect
        mediaPlayer.setVideoScale(mode.toScale())
        videoLayout?.findViewById<View>(VlcR.id.surface_video)?.apply {
            scaleX = mode.zoom
            scaleY = mode.zoom
        }
    }

    override fun release() {
        mediaPlayer.setEventListener(null)
        control.execute {
            mediaPlayer.stop()
            mediaPlayer.release()
            libVlc.release()
        }
        control.shutdown()
    }

    private fun onEvent(event: MediaPlayer.Event) {
        when (event.type) {
            MediaPlayer.Event.Opening -> setStatus(Status.OPENING)
            MediaPlayer.Event.Buffering -> onBuffering(event.buffering)
            MediaPlayer.Event.Playing -> setStatus(Status.PLAYING)
            MediaPlayer.Event.Paused -> setStatus(Status.PAUSED)
            MediaPlayer.Event.Stopped -> onStopped()
            MediaPlayer.Event.EndReached -> setStatus(Status.ENDED)
            MediaPlayer.Event.EncounteredError ->
                _state.update { it.copy(status = Status.ERROR, error = PlayerError.STREAM_FAILED) }
            MediaPlayer.Event.TimeChanged -> onTime(event.timeChanged)
            MediaPlayer.Event.LengthChanged -> onLength(event.lengthChanged)
            MediaPlayer.Event.SeekableChanged -> _state.update { it.copy(seekable = event.seekable) }
            MediaPlayer.Event.Vout -> applyAspect()
            MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> refreshTracks()
            else -> Unit
        }
    }

    /** A failed stream stops too; its error stays on screen. So does a recording being opened again. */
    private fun onStopped() {
        if (goal?.isReopened == true) return
        if (_state.value.status != Status.ERROR) setStatus(Status.IDLE)
    }

    private fun onBuffering(percent: Float) {
        _state.update {
            it.copy(bufferingPercent = percent.toInt(), status = it.status.afterBuffering(percent))
        }
    }

    private fun setStatus(status: Status) = _state.update { it.copy(status = status) }

    private fun refreshTracks() {
        // libVLC lists a "Disable" entry with id -1; the UI offers its own "off" choice.
        val audio = mediaPlayer.audioTracks.orEmpty().filter { it.id != DISABLED_TRACK }.map { Track(it.id, it.name) }
        val subtitles = mediaPlayer.spuTracks.orEmpty().filter { it.id != DISABLED_TRACK }.map { Track(it.id, it.name) }
        _state.update {
            it.copy(
                audioTracks = audio,
                selectedAudioTrack = mediaPlayer.audioTrack.takeIf { id -> id != DISABLED_TRACK },
                subtitleTracks = subtitles,
                selectedSubtitleTrack = mediaPlayer.spuTrack.takeIf { id -> id != DISABLED_TRACK },
            )
        }
    }

    private companion object {
        const val ENABLE_SUBTITLES = true
        const val USE_TEXTURE_VIEW = false
        const val FAST_SEEK = true
        const val DISABLED_TRACK = -1
        const val MILLIS_PER_SECOND = 1000L

        /** A past programme as an HLS list of segments; live channels can be HLS too, but aren't skipped in. */
        val MediaSource.isRecording: Boolean get() = !isLive && ".m3u8" in url

        fun vlcOptions(settings: PlayerSettings, verbose: Boolean, textSubtitles: Boolean): List<String> = buildList {
            // libVLC logs to logcat directly, bypassing the redacting logger, and its errors contain
            // stream URLs. Only debug builds get its messages.
            add(if (verbose) "-vv" else "--quiet")
            add("--http-reconnect")
            // Without the small font set (see VlcFonts), FreeType would index every system font and stall
            // the video thread. Bitmap subtitles (DVB, teletext) render either way.
            if (!textSubtitles) add("--text-renderer=none")
            add(if (settings.audioTimeStretch) "--audio-time-stretch" else "--no-audio-time-stretch")
            when (settings.deinterlace) {
                Deinterlace.AUTO -> add("--deinterlace=-1")
                Deinterlace.ON -> add("--deinterlace=1")
                Deinterlace.OFF -> add("--deinterlace=0")
            }
            add("--deinterlace-mode=yadif")
            settings.preferredAudioLanguage?.let { add("--audio-language=$it") }
            settings.preferredSubtitleLanguage?.let { add("--sub-language=$it") }
        }

        fun AspectMode.toScale(): MediaPlayer.ScaleType = when (this) {
            AspectMode.BEST_FIT, AspectMode.ZOOM_115, AspectMode.ZOOM_133 -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            AspectMode.FILL -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            AspectMode.STRETCH -> MediaPlayer.ScaleType.SURFACE_FILL
            AspectMode.RATIO_16_9 -> MediaPlayer.ScaleType.SURFACE_16_9
            AspectMode.RATIO_4_3 -> MediaPlayer.ScaleType.SURFACE_4_3
            AspectMode.ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL
        }
    }
}
