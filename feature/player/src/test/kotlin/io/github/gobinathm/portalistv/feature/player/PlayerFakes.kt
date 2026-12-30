package io.github.gobinathm.portalistv.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.gobinathm.portalistv.core.data.FavoritesRepository
import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.RecentChannelsRepository
import io.github.gobinathm.portalistv.core.data.WatchProgressRepository
import io.github.gobinathm.portalistv.core.datastore.AppSettings
import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.Profile
import io.github.gobinathm.portalistv.core.model.Programme
import io.github.gobinathm.portalistv.core.model.SourceAccount
import io.github.gobinathm.portalistv.core.model.TestProfiles
import io.github.gobinathm.portalistv.core.model.VodPlayback
import io.github.gobinathm.portalistv.core.model.WatchProgress
import io.github.gobinathm.portalistv.core.player.AspectMode
import io.github.gobinathm.portalistv.core.player.MediaSource
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.io.IOException

/** 9 channels numbered 1 to 9, 3 per page. The hold properties keep a kind of request waiting until completed. */
internal class FakePortalSource : ContentSource {
    var holdLinks: CompletableDeferred<Unit>? = null
    var holdPages: CompletableDeferred<Unit>? = null
    var holdGuides: CompletableDeferred<Unit>? = null
    var pagesFail = false
    var guide = emptyList<Programme>()
    val guidesCancelled = mutableListOf<String>()

    override val playbackUserAgent: String? = null

    fun releaseLinks() = release(holdLinks)

    fun releasePages() = release(holdPages)

    private fun release(hold: CompletableDeferred<Unit>?) {
        hold?.complete(Unit)
    }

    override suspend fun connect() = SourceAccount(null, null)

    override suspend fun liveCategories() = emptyList<LiveCategory>()

    override suspend fun liveChannels(categoryId: String, page: Int): PagedResult<LiveChannel> {
        holdPages?.await()
        if (pagesFail) throw IOException("No answer")
        val channels = (1..TOTAL).drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE).map {
            LiveChannel("$it", "Channel $it", it, null, null, adult = false, playbackRef = "$it")
        }
        return PagedResult(channels, TOTAL, TOTAL / PAGE_SIZE)
    }

    override suspend fun nowNext(channel: LiveChannel): List<Programme> {
        try {
            holdGuides?.await()
        } catch (e: CancellationException) {
            guidesCancelled += channel.id
            throw e
        }
        return guide
    }

    override suspend fun streamUrl(channel: LiveChannel): String = link(channel.id)

    override suspend fun vodStreamUrl(item: VodPlayback): String = link(item.itemId)

    private suspend fun link(id: String): String {
        holdLinks?.await()
        return "http://streams.invalid/$id"
    }

    private companion object {
        const val TOTAL = 9
        const val PAGE_SIZE = 3
    }
}

internal class FakePlayer : Player {
    val media = mutableListOf<MediaSource>()
    val played get() = media.map { it.url }

    override val state = MutableStateFlow(PlaybackState())

    @Composable
    override fun VideoSurface(modifier: Modifier) = Unit

    override fun play(media: MediaSource) {
        this.media += media
    }

    override fun pause() = Unit

    override fun resume() = Unit

    override fun seekTo(positionMs: Long) = Unit

    override fun stop() = Unit

    override fun selectAudioTrack(id: Int) = Unit

    override fun selectSubtitleTrack(id: Int?) = Unit

    override fun setAspect(mode: AspectMode) = Unit

    override fun release() = Unit
}

internal object FakeProfiles : ProfileRepository {
    override val profiles: Flow<List<Profile>> = flowOf(emptyList())

    override suspend fun get(id: Long): Profile = TestProfiles.minimal().copy(id = id)

    override suspend fun getByUuid(uuid: String): Profile? = null

    override suspend fun save(profile: Profile): Long = profile.id

    override suspend fun saveAll(profiles: List<Profile>) = Unit

    override suspend fun delete(id: Long) = Unit
}

internal object FakeSettings : SettingsRepository {
    override val settings = flowOf(AppSettings())

    override suspend fun update(transform: (AppSettings) -> AppSettings) = Unit
}

internal object FakeFavorites : FavoritesRepository {
    override fun channels(profileId: Long): Flow<List<LiveChannel>> = flowOf(emptyList())

    override suspend fun getChannels(profileId: Long): List<LiveChannel> = emptyList()

    override fun homeChannels(profileId: Long): Flow<List<LiveChannel>> = flowOf(emptyList())

    override fun homeIds(profileId: Long): Flow<Set<String>> = flowOf(emptySet())

    override suspend fun toggle(profileId: Long, channel: LiveChannel): Boolean = true

    override suspend fun add(profileId: Long, channel: LiveChannel) = Unit

    override suspend fun remove(profileId: Long, channelId: String) = Unit

    override suspend fun setOnHome(profileId: Long, channelId: String, onHome: Boolean) = Unit
}

internal object FakeRecents : RecentChannelsRepository {
    override fun channels(profileId: Long): Flow<List<LiveChannel>> = flowOf(emptyList())

    override suspend fun getChannels(profileId: Long): List<LiveChannel> = emptyList()

    override suspend fun record(profileId: Long, channel: LiveChannel) = Unit

    override suspend fun remove(profileId: Long, channelId: String) = Unit
}

/** Every movie was watched up to one minute. */
internal object FakeWatchProgress : WatchProgressRepository {
    override fun continueWatching(profileId: Long): Flow<List<WatchProgress>> = flowOf(emptyList())

    override fun forItem(profileId: Long, itemId: String): Flow<List<WatchProgress>> = flowOf(emptyList())

    override suspend fun get(profileId: Long, playback: VodPlayback) = WatchProgress(
        playback = playback,
        title = "Movie",
        subtitle = null,
        posterUrl = null,
        isSeries = false,
        positionMs = 60_000,
        durationMs = 6_000_000,
        updatedAtMillis = 0,
    )

    override suspend fun save(profileId: Long, progress: WatchProgress) = Unit

    override suspend fun forget(profileId: Long, itemId: String) = Unit
}
