package io.github.gobinathm.portalistv.core.stalker

import kotlinx.serialization.json.JsonObject

/**
 * One page of a channel's programmes on [date] (`yyyy-MM-dd`, in the portal's time zone), including
 * the ones that are over. Pages start at 1.
 */
suspend fun StalkerClient.dayGuide(channelId: String, date: String, page: Int): Page<Programme> {
    val js = call(
        "epg",
        "get_simple_data_table",
        "ch_id" to channelId,
        "date" to date,
        "p" to page.toString(),
    )
    val data = js as? JsonObject ?: return Page(emptyList(), 0, 0)
    val items = data["data"].objects().mapNotNull(::parseProgramme)
    return Page(items, data.int("total_items") ?: items.size, data.int("max_page_items") ?: 0)
}

/** Resolves a programme that is over, by its [Programme.id], into a URL the player can open. */
suspend fun StalkerClient.catchupLink(programmeId: String): String {
    val js = call(
        "tv_archive",
        "create_link",
        "cmd" to "auto /media/$programmeId.mpg",
        "series" to "",
        "forced_storage" to "",
        "disable_ad" to "0",
    )
    val link = (js as? JsonObject)?.string("cmd") ?: throw ProtocolException("No catch-up link")
    return StreamUrls.clean(link)
}
