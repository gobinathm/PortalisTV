package io.github.gobinathm.portalistv.tools.mockportal

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.ZoneOffset

/** How long the mock portal keeps programmes to watch again. */
internal const val ARCHIVE_HOURS = 48

/** Filler channels have no guide, as many real channels don't. */
private const val FILLER_GENRE = "3"

/** Channels in the first genre keep their programmes; the others show a guide only. */
internal fun Catalog.keepsArchive(channel: MockChannel) = channel.genreId == genres.first().id

/** The guide and catch-up calls: half-hour programmes, day and night. Days are in UTC. */
internal class MockGuideApi(private val catalog: Catalog, private val clock: () -> Long) {
    private val nowSeconds: Long get() = clock() / MILLIS

    /** The programme on now and the ones after it. */
    fun short(query: Map<String, String>) = buildJsonArray {
        val channel = guided(query["ch_id"]) ?: return@buildJsonArray
        val size = query["size"]?.toIntOrNull()?.coerceIn(1, MAX_SHORT_SIZE) ?: 2
        val slot = nowSeconds / SLOT_SECONDS
        repeat(size) { add(programme(channel, slot + it)) }
    }

    /** A page of one day, including what is over. */
    fun day(query: Map<String, String>): JsonObject {
        val channel = guided(query["ch_id"])
        val date = query["date"]?.let(LocalDate::parse)
        val page = query["p"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val slots = if (channel == null || date == null) {
            emptyList()
        } else {
            val first = date.atStartOfDay(ZoneOffset.UTC).toEpochSecond() / SLOT_SECONDS
            (first until first + SLOTS_PER_DAY).toList()
        }
        return buildJsonObject {
            put("cur_page", 0)
            put("total_items", slots.size)
            put("max_page_items", DAY_PAGE_SIZE)
            put(
                "data",
                buildJsonArray {
                    slots.drop((page - 1) * DAY_PAGE_SIZE).take(DAY_PAGE_SIZE)
                        .forEach { slot -> channel?.let { add(programme(it, slot)) } }
                },
            )
        }
    }

    /** `auto /media/<programme id>.mpg` for a programme that was kept. */
    fun createLink(query: Map<String, String>): JsonObject {
        val id = query["cmd"]?.substringAfterLast('/')?.substringBefore('.').orEmpty()
        val channel = catalog.channels.firstOrNull { it.id.toString() == id.substringBefore(ID_SEPARATOR) }
        val slot = id.substringAfter(ID_SEPARATOR, "").toLongOrNull()
        val kept = channel != null && slot != null && archived(channel, slot)
        return buildJsonObject {
            put("id", 0)
            put("cmd", if (kept) channel.streamUrl else "")
            put("error", if (kept) "" else "nothing_to_play")
        }
    }

    private fun guided(id: String?): MockChannel? =
        catalog.channels.firstOrNull { it.id.toString() == id && it.genreId != FILLER_GENRE }

    private fun archived(channel: MockChannel, slot: Long): Boolean {
        val end = (slot + 1) * SLOT_SECONDS
        return catalog.keepsArchive(channel) && end <= nowSeconds && end > nowSeconds - ARCHIVE_HOURS * SECONDS_PER_HOUR
    }

    private fun programme(channel: MockChannel, slot: Long) = buildJsonObject {
        val start = slot * SLOT_SECONDS
        put("id", "${channel.id}$ID_SEPARATOR$slot")
        put("ch_id", channel.id.toString())
        put("name", "${channel.name}: part ${slot % PARTS + 1}")
        put("descr", "A test programme on ${channel.name}.")
        // Real portals send the times as strings.
        put("start_timestamp", start.toString())
        put("stop_timestamp", (start + SLOT_SECONDS).toString())
        put("mark_archive", if (archived(channel, slot)) 1 else 0)
    }

    private companion object {
        const val SLOT_SECONDS = 30L * 60
        const val SECONDS_PER_HOUR = 3600L
        const val SLOTS_PER_DAY = 48
        const val DAY_PAGE_SIZE = 10
        const val MILLIS = 1000L
        const val PARTS = 12
        const val MAX_SHORT_SIZE = 48
        const val ID_SEPARATOR = "_"
    }
}
