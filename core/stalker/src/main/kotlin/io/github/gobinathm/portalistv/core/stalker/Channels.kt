package io.github.gobinathm.portalistv.core.stalker

import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A channel entry, or null when it lacks the id or command needed to play it. [logos] keeps the
 * addresses worked out so far: in a long list, thousands of channels can share one.
 */
internal fun parseChannel(
    channel: JsonObject,
    endpoint: HttpUrl?,
    logos: MutableMap<String, String?> = mutableMapOf(),
): Channel? {
    val id = channel.string("id")
    val cmd = channel.string("cmd")
    if (id == null || cmd == null) return null
    return Channel(
        id = id,
        name = channel.string("name") ?: id,
        number = channel.int("number"),
        cmd = cmd,
        logoUrl = channel.string("logo")?.let { logos.getOrPut(it) { resolveLogo(it, endpoint) } },
        genreId = channel.string("tv_genre_id"),
        censored = channel.flag("censored"),
        archiveHours = if (channel.flag("enable_tv_archive")) channel.int("tv_archive_duration") ?: 0 else 0,
    )
}

/**
 * Some portals send one placeholder logo for every channel. A logo shared by most of a page says
 * nothing about the channel, so it's dropped and the app shows the channel's initials instead.
 */
internal fun dropSharedLogos(channels: List<Channel>): List<Channel> {
    val counts = channels.mapNotNull { it.logoUrl }.groupingBy { it }.eachCount()
    val placeholders = counts.filter { (_, count) -> count >= MIN_SHARED && count * 2 > channels.size }.keys
    if (placeholders.isEmpty()) return channels
    return channels.map { if (it.logoUrl in placeholders) it.copy(logoUrl = null) else it }
}

/** Fewer than this many channels may share a logo (e.g. HD and SD versions of one channel). */
private const val MIN_SHARED = 3

/** Logos are absolute URLs or file names under the portal's logo folder. */
private fun resolveLogo(logo: String, endpoint: HttpUrl?): String? =
    logo.toHttpUrlOrNull()?.toString() ?: endpoint?.resolve("/stalker_portal/misc/logos/320/$logo")?.toString()

/** A guide entry, or null without a title or valid times. */
internal fun parseProgramme(programme: JsonObject): Programme? {
    val title = programme.string("name")
    val start = programme.long("start_timestamp") ?: MISSING
    val stop = programme.long("stop_timestamp") ?: MISSING
    // A missing time fails the check too.
    if (title == null || start == MISSING || stop <= start) return null
    return Programme(
        title = title,
        description = programme.string("descr"),
        startSeconds = start,
        stopSeconds = stop,
        id = programme.string("id"),
        archived = programme.flag("mark_archive"),
    )
}

private const val MISSING = -1L
