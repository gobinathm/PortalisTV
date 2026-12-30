package io.github.gobinathm.portalistv.tools.portalcheck

import io.github.gobinathm.portalistv.core.catalog.resolve
import io.github.gobinathm.portalistv.core.common.log.Redactor
import io.github.gobinathm.portalistv.core.network.HttpClients
import io.github.gobinathm.portalistv.core.stalker.AccountBlockedException
import io.github.gobinathm.portalistv.core.stalker.CaptureRedaction
import io.github.gobinathm.portalistv.core.stalker.Channel
import io.github.gobinathm.portalistv.core.stalker.ExchangeRecorder
import io.github.gobinathm.portalistv.core.stalker.StalkerClient
import io.github.gobinathm.portalistv.core.stalker.VodSection
import io.github.gobinathm.portalistv.core.stalker.catchupLink
import io.github.gobinathm.portalistv.core.stalker.dayGuide
import io.github.gobinathm.portalistv.core.stalker.seriesContents
import io.github.gobinathm.portalistv.core.stalker.vodCategories
import io.github.gobinathm.portalistv.core.stalker.vodLink
import io.github.gobinathm.portalistv.core.stalker.vodPage
import io.github.gobinathm.portalistv.core.stalker.vodYears
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/**
 * Connects to a real portal with the app's own client and records the exchange, redacted, so
 * the protocol can be checked without a TV or emulator.
 *
 * Usage: `./gradlew :tools:portal-check:run --args="portal-check.properties"`. The settings file
 * holds the portal URL and MAC and must never be committed (it is gitignored). Console output
 * shows only counts and outcomes; the full redacted exchange goes to `build/portal-check/`.
 */
fun main(args: Array<String>) {
    val settingsFile = File(args.firstOrNull() ?: "portal-check.properties")
    require(settingsFile.isFile) { "Settings file not found. Copy portal-check.properties.example and fill it in." }
    val config = loadPortalSettings(settingsFile)

    val capture = File("build/portal-check").apply { mkdirs() }
        .resolve("capture-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt")
    val recorder = ExchangeRecorder { exchange ->
        val query = exchange.query.joinToString("&") { (name, value) -> CaptureRedaction.redact("$name=$value") }
        capture.appendText("### ${exchange.label} HTTP ${exchange.httpCode}\n$query\n")
        capture.appendText("${CaptureRedaction.redact(exchange.body)}\n\n")
    }

    val client = StalkerClient(HttpClients.defaultClient(), config, recorder = recorder)
    val ok = runBlocking { runSteps(client) }
    println("Redacted capture: ${capture.path}")
    if (!ok) System.exit(1)
}

@Suppress("LongMethod") // A plain list of steps.
private suspend fun runSteps(client: StalkerClient): Boolean {
    var channelCmd: String? = null
    var channelIds: List<String> = emptyList()
    var channels: List<Channel> = emptyList()
    var logoUrls: List<Pair<String, String?>> = emptyList()
    val steps: List<Pair<String, suspend () -> String>> = listOf(
        "connect" to {
            val account = client.connect()
            "status ${account.status}${account.message?.let { ", portal message present" }.orEmpty()}"
        },
        "genres" to { "${client.genres().size} categories" },
        "channels" to {
            val page = client.channels(genreId = "*", page = 1)
            channelCmd = page.items.firstOrNull()?.cmd
            channelIds = page.items.map { it.id }
            channels = page.items
            logoUrls = page.items.map { it.id to it.logoUrl }
            "${page.items.size} on page 1, ${page.totalItems} in total, ${page.pageCount} pages"
        },
        "short_epg" to {
            // Some channels have no guide; report how many of the first page do.
            val guides = channelIds.take(EPG_SAMPLE).map { client.shortEpg(it) }
            "${guides.count { it.isNotEmpty() }} of ${guides.size} channels have now/next"
        },
        "logos" to {
            // Some portals send the same logo for every channel; compare with a file named after the id.
            val distinct = logoUrls.mapNotNull { it.second }.distinct()
            val (id, url) = logoUrls.drop(1).firstOrNull { it.second != null } ?: ("" to null)
            val byId = url?.substringBeforeLast('/')?.let { "$it/$id.png" }
            "${distinct.size} distinct logo URLs for ${logoUrls.size} channels; " +
                "as sent ${url?.let(::httpStatus)}, named after the id ${byId?.let(::httpStatus)}"
        },
        "guide" to {
            // The guide needs hours ahead, not just now/next; see how far one request reaches.
            val guides = channelIds.take(EPG_SAMPLE).map { client.shortEpg(it, size = LONG_EPG_SIZE) }
            val longest = guides.maxByOrNull { it.size }.orEmpty()
            val seconds = if (longest.size < 2) 0 else longest.last().stopSeconds - longest.first().startSeconds
            val hours = seconds / SECONDS_PER_HOUR
            "up to ${longest.size} programmes ($hours h) per channel when asking for $LONG_EPG_SIZE"
        },
        "catch_up" to { catchUpSummary(client, channels) },
        "vod" to { vodSummary(client, VodSection.MOVIES) },
        "series" to { vodSummary(client, VodSection.SERIES) },
        "vod_search" to { searchSummary(client) },
        "vod_years" to { yearsSummary(client) },
        "create_link" to {
            val cmd = channelCmd ?: error("no channel to resolve")
            "stream scheme ${client.createLink(cmd).substringBefore(':')}"
        },
    )
    for ((name, step) in steps) {
        val result = runCatching { step() }
        result.onSuccess { println("OK    $name: $it") }
        result.onFailure { e ->
            println("FAIL  $name: ${e.javaClass.simpleName}: ${Redactor.redact(e.message.orEmpty())}")
            (e as? AccountBlockedException)?.portalMessage?.let { println("      portal says: ${Redactor.redact(it)}") }
            e.cause?.let { cause ->
                println("      caused by ${cause.javaClass.simpleName}: ${Redactor.redact(cause.message.orEmpty())}")
            }
            return false
        }
    }
    return true
}

/**
 * Checks on demand the way the app uses it: categories, a page, a movie played through its file,
 * and a series drilled down to an episode's file.
 */
private suspend fun vodSummary(client: StalkerClient, section: VodSection): String {
    val categories = client.vodCategories(section).filter { it.id != "*" }
    if (categories.isEmpty()) return "no categories"
    // The first categories may hold only series (or only movies); look a little further.
    val pages = categories.take(SEARCH_CATEGORIES).map { client.vodPage(section, it.id, page = 1) }
    val movie = pages.firstNotNullOfOrNull { page -> page.items.firstOrNull { !it.isSeries } }
    val series = pages.firstNotNullOfOrNull { page -> page.items.firstOrNull { it.isSeries } }
    val parts = mutableListOf("${categories.size} categories", "${pages.first().totalItems} items in the first")
    movie?.let { parts += "movie ${outcome { fileLink(client, section, it.id) }}" }
    series?.let { parts += seriesSummary(client, section, it.id) }
    return parts.joinToString(", ")
}

private suspend fun seriesSummary(client: StalkerClient, section: VodSection, seriesId: String): String {
    val season = client.seriesContents(section, seriesId).items.firstOrNull { it.isSeason }
    val episodes = season?.let { client.seriesContents(section, seriesId, it.id).items.filter { e -> e.isEpisode } }
    val episode = episodes?.firstOrNull()
    if (season == null || episode == null) return "series without seasons or episodes"
    val link = outcome { fileLink(client, section, seriesId, season.id, episode.id) }
    return "series: ${episodes.size} episodes in a season, episode $link"
}

/**
 * Whether the portal searches: looks up a word from the newest title across all movies and
 * compares with the unfiltered total. A portal that ignores the search sends everything.
 */
private suspend fun searchSummary(client: StalkerClient): String {
    val all = client.vodPage(VodSection.MOVIES, ALL, page = 1)
    val word = all.items.asSequence().flatMap { it.name.split(' ') }.firstOrNull { it.length >= MIN_SEARCH_WORD }
        ?: return "no title to search for"
    val found = client.vodPage(VodSection.MOVIES, ALL, page = 1, search = word)
    val matching = found.items.count { it.name.contains(word, ignoreCase = true) }
    // Whether search also covers cast: look up a surname from the first title that lists actors.
    val actor = all.items.firstNotNullOfOrNull { item ->
        item.actors?.split(',')?.firstOrNull()?.trim()?.substringAfterLast(' ')
            ?.takeIf { it.length >= MIN_SEARCH_WORD }
    }
    val byActor = actor?.let { client.vodPage(VodSection.MOVIES, ALL, page = 1, search = it) }
    val byActorSummary = byActor?.let { page ->
        val listing = page.items.count { it.actors?.contains(actor, ignoreCase = true) == true }
        "${page.totalItems} found, $listing of ${page.items.size} list the actor"
    } ?: "no actors"
    return "${found.totalItems} of ${all.totalItems} titles found; $matching of ${found.items.size} on page 1 match" +
        "; by actor: $byActorSummary"
}

/** Whether past programmes can be listed and played on the first channel that keeps them. */
private suspend fun catchUpSummary(client: StalkerClient, channels: List<Channel>): String {
    val archived = channels.filter { it.archiveHours > 0 }
    val now = System.currentTimeMillis() / MILLIS
    val hours = archived.maxOfOrNull { it.archiveHours }
    val summary = "${archived.size} of ${channels.size} channels keep up to $hours h"
    for (channel in archived.take(EPG_SAMPLE)) {
        val pages = listOf(0L, 1L).map { client.dayGuide(channel.id, LocalDate.now().minusDays(it).toString(), 1) }
        val past = pages.flatMap { it.items }.filter { it.stopSeconds < now }
        val programme = past.maxByOrNull { it.stopSeconds } ?: continue
        val link = programme.id?.let { id -> outcome { "scheme ${client.catchupLink(id).substringBefore(':')}" } }
        return "$summary; today and yesterday list ${pages.map { it.totalItems }} programmes, " +
            "${pages.first().pageSize} a page; ${past.size} are over; link: ${link ?: "no programme id"}"
    }
    return "$summary; no past programmes listed"
}

/** Whether the portal lists years, and whether filtering by one narrows the list. */
private suspend fun yearsSummary(client: StalkerClient): String {
    val years = client.vodYears(VodSection.MOVIES, ALL)
    val year = years.firstOrNull() ?: return "no years listed"
    val all = client.vodPage(VodSection.MOVIES, ALL, page = 1)
    val filtered = client.vodPage(VodSection.MOVIES, ALL, page = 1, yearId = year.id)
    val matching = filtered.items.count { it.year == year.title }
    return "${years.size} years (e.g. ${year.title}); ${filtered.totalItems} of ${all.totalItems} titles for it, " +
        "$matching of ${filtered.items.size} on page 1 match"
}

/** The scheme of the stream link for an item's first file, as the app resolves it. */
private suspend fun fileLink(
    client: StalkerClient,
    section: VodSection,
    itemId: String,
    seasonId: String = "0",
    episodeId: String = "0",
): String {
    val file = client.seriesContents(section, itemId, seasonId, episodeId).items.first { it.isFile }
    return "link ${client.vodLink("/media/file_${file.id}.mpg").substringBefore(':')}"
}

/** HTTP status and size of an image, without printing its address. */
private fun httpStatus(url: String): String = runCatching {
    HttpClients.defaultClient().newCall(okhttp3.Request.Builder().url(url).head().build()).execute().use {
        "${it.code} (${it.header("Content-Type")}, ${it.header("Content-Length")} bytes)"
    }
}.getOrElse { "failed (${it.javaClass.simpleName})" }

private suspend fun outcome(block: suspend () -> String): String =
    runCatching { block() }.getOrElse { "failed (${it.javaClass.simpleName})" }

private const val SEARCH_CATEGORIES = 6
private const val ALL = "*"
private const val MIN_SEARCH_WORD = 4

private const val EPG_SAMPLE = 5
private const val LONG_EPG_SIZE = 30
private const val SECONDS_PER_HOUR = 3600
private const val MILLIS = 1000
