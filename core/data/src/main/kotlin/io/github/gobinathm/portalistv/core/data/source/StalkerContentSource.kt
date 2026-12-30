package io.github.gobinathm.portalistv.core.data.source

import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.Episode
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.LogoPack
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.Programme
import io.github.gobinathm.portalistv.core.model.Season
import io.github.gobinathm.portalistv.core.model.SourceAccount
import io.github.gobinathm.portalistv.core.model.SourceException
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.VodFilter
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.VodPlayback
import io.github.gobinathm.portalistv.core.model.VodYear
import io.github.gobinathm.portalistv.core.stalker.AccountBlockedException
import io.github.gobinathm.portalistv.core.stalker.AuthorizationException
import io.github.gobinathm.portalistv.core.stalker.Channel
import io.github.gobinathm.portalistv.core.stalker.InvalidPortalUrlException
import io.github.gobinathm.portalistv.core.stalker.Page
import io.github.gobinathm.portalistv.core.stalker.PortalNotFoundException
import io.github.gobinathm.portalistv.core.stalker.ProtocolException
import io.github.gobinathm.portalistv.core.stalker.StalkerClient
import io.github.gobinathm.portalistv.core.stalker.StalkerException
import io.github.gobinathm.portalistv.core.stalker.VodSection
import io.github.gobinathm.portalistv.core.stalker.catchupLink
import io.github.gobinathm.portalistv.core.stalker.dayGuide
import io.github.gobinathm.portalistv.core.stalker.seriesContents
import io.github.gobinathm.portalistv.core.stalker.vodCategories
import io.github.gobinathm.portalistv.core.stalker.vodLink
import io.github.gobinathm.portalistv.core.stalker.vodPage
import io.github.gobinathm.portalistv.core.stalker.vodYears
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import io.github.gobinathm.portalistv.core.stalker.VodItem as PortalVodItem

/** [ContentSource] for Stalker/Ministra portals. Channels without a logo get one from [logos] if it has one. */
@Suppress("TooManyFunctions") // One override per ContentSource call.
internal class StalkerContentSource(
    private val client: StalkerClient,
    override val playbackUserAgent: String?,
    private val logos: BundledLogos,
) : ContentSource {
    // Home, Live TV and On Demand each start from these.
    private val liveCategories = KeptList {
        client.genres().map { LiveCategory(id = it.id, title = it.title, adult = it.censored) }
    }
    private val vodCategories = KeptList {
        client.vodCategories(VodSection.MOVIES).map { VodCategory(it.id, it.title, it.censored) }
    }

    // Search's list: tens of thousands on some portals, so it's converted off the caller's (often the main) thread.
    private val allChannels = KeptList {
        val bundled = logos.index()
        withContext(Dispatchers.Default) { client.allChannels().map { it.toLive(bundled) } }
    }

    override suspend fun connect(): SourceAccount = mapErrors {
        liveCategories.forget()
        vodCategories.forget()
        allChannels.forget()
        client.connect().let { SourceAccount(displayName = it.name, message = it.message) }
    }

    override suspend fun liveCategories(): List<LiveCategory> = mapErrors { liveCategories.get() }

    override suspend fun liveChannels(categoryId: String, page: Int): PagedResult<LiveChannel> = mapErrors {
        val result = client.channels(categoryId, page)
        val bundled = logos.index()
        PagedResult(result.items.map { it.toLive(bundled) }, result.totalItems, result.pageCount)
    }

    override suspend fun allChannels(): List<LiveChannel> = mapErrors { allChannels.get() }

    override suspend fun nowNext(channel: LiveChannel): List<Programme> = programmes(channel, size = 2)

    // Portals without a per-day guide still answer the short guide for many hours ahead.
    override suspend fun guide(channel: LiveChannel): List<Programme> = programmes(channel, GUIDE_SIZE)

    private suspend fun programmes(channel: LiveChannel, size: Int): List<Programme> = mapErrors {
        client.shortEpg(channel.id, size).map {
            Programme(it.title, it.description, it.startSeconds * MILLIS, it.stopSeconds * MILLIS)
        }
    }

    override suspend fun pastProgrammes(channel: LiveChannel, date: LocalDate): List<Programme> = mapErrors {
        val now = System.currentTimeMillis()
        val found = mutableListOf<Programme>()
        var page = 1
        do {
            // A day comes a few hours at a time; today's later pages are still to come, so they're not asked for.
            val result = client.dayGuide(channel.id, date.toString(), page)
            result.items.mapTo(found) {
                val end = it.stopSeconds * MILLIS
                val ref = it.id.takeIf { _ -> it.archived && end <= now }
                Programme(it.title, it.description, it.startSeconds * MILLIS, end, ref)
            }
            page++
        } while (result.items.isNotEmpty() && page <= result.pageCount.coerceAtMost(MAX_PAGES) &&
            found.last().endMillis < now
        )
        found.filter { it.startMillis < now }
    }

    override suspend fun catchupUrl(catchupRef: String): String = mapErrors { client.catchupLink(catchupRef) }

    override suspend fun streamUrl(channel: LiveChannel): String = mapErrors { client.createLink(channel.playbackRef) }

    override suspend fun vodCategories(): List<VodCategory> = mapErrors { vodCategories.get() }

    override suspend fun vodItems(categoryId: String, page: Int, filter: VodFilter): PagedResult<VodItem> = mapErrors {
        val search = filter.search.trim().takeIf { it.isNotEmpty() }
        val result = client.vodPage(VodSection.MOVIES, categoryId, page, search = search, yearId = filter.yearId)
        PagedResult(result.items.map { it.toVod() }, result.totalItems, result.pageCount)
    }

    override suspend fun vodYears(categoryId: String): List<VodYear> = mapErrors {
        client.vodYears(VodSection.MOVIES, categoryId).map { VodYear(it.id, it.title) }
    }

    override suspend fun seasons(series: VodItem): List<Season> = mapErrors {
        allPages { page -> client.seriesContents(VodSection.MOVIES, series.id, page = page) }
            .filter { it.isSeason }
            .map { Season(it.id, it.number, it.name) }
            .sortedBy { it.number ?: Int.MAX_VALUE }
    }

    override suspend fun episodes(series: VodItem, season: Season): List<Episode> = mapErrors {
        allPages { page -> client.seriesContents(VodSection.MOVIES, series.id, season.id, page = page) }
            .filter { it.isEpisode }
            .map { Episode(it.id, it.number, it.episodeTitle ?: it.name) }
            // Portals list the newest episode first.
            .sortedBy { it.number ?: Int.MAX_VALUE }
    }

    /**
     * Movies and episodes are played through their file, the way current portals expect; an
     * item's own command is the fallback for portals that list no files.
     */
    override suspend fun vodStreamUrl(item: VodPlayback): String = mapErrors {
        val files = client.seriesContents(
            VodSection.MOVIES,
            item.itemId,
            seasonId = item.seasonId ?: "0",
            episodeId = item.episodeId ?: "0",
        ).items.filter { it.isFile }
        val file = files.firstOrNull()
        val command = item.playbackRef
        when {
            file != null -> client.vodLink("/media/file_${file.id}.mpg")
            command != null -> client.vodLink(command)
            else -> throw SourceException(SourceException.Reason.BAD_RESPONSE)
        }
    }

    /** Every page of a list, up to a limit that keeps a broken portal from looping. */
    private suspend fun allPages(load: suspend (page: Int) -> Page<PortalVodItem>): List<PortalVodItem> {
        val first = load(1)
        val rest = (2..first.pageCount.coerceAtMost(MAX_PAGES)).flatMap { load(it).items }
        return first.items + rest
    }

    private fun PortalVodItem.toVod() = VodItem(
        id = id,
        title = name,
        description = description,
        posterUrl = posterUrl,
        year = year,
        rating = rating,
        genres = genres,
        director = director,
        actors = actors,
        durationMinutes = durationMinutes,
        isSeries = isSeries,
        adult = censored,
        playbackRef = cmd,
    )

    private fun Channel.toLive(bundledLogos: Map<String, String>) = LiveChannel(
        id = id,
        name = name,
        number = number,
        logoUrl = logoUrl ?: bundledLogos[LogoPack.key(name)],
        categoryId = genreId,
        adult = censored,
        playbackRef = cmd,
        catchupHours = archiveHours,
    )
}

private const val MILLIS = 1000L
private const val MAX_PAGES = 30

/** About 16 hours on a typical portal. */
private const val GUIDE_SIZE = 30

/** Translates portal client errors into [SourceException]; plain network errors pass through. */
internal inline fun <T> mapErrors(block: () -> T): T = try {
    block()
} catch (e: StalkerException) {
    throw e.toSourceException()
}

internal fun StalkerException.toSourceException(): SourceException = when (this) {
    is InvalidPortalUrlException -> SourceException(SourceException.Reason.INVALID_ADDRESS, cause = this)
    is PortalNotFoundException -> SourceException(SourceException.Reason.NOT_FOUND, cause = this)
    is AccountBlockedException -> SourceException(SourceException.Reason.DEVICE_REFUSED, portalMessage, this)
    is AuthorizationException -> SourceException(SourceException.Reason.AUTHORIZATION, cause = this)
    is ProtocolException -> SourceException(SourceException.Reason.BAD_RESPONSE, cause = this)
}
