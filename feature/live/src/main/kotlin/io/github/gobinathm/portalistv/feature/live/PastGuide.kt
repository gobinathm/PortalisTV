package io.github.gobinathm.portalistv.feature.live

import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.Programme
import java.time.LocalDate

/** How far back the guide goes at most, however much a portal keeps. */
internal const val CATCHUP_LIMIT_HOURS = 7 * 24
private const val HOUR_MS = 60 * 60 * 1000L
internal const val CATCHUP_LIMIT_MS = CATCHUP_LIMIT_HOURS * HOUR_MS

/** The earliest time worth showing on [channel]'s row: [origin] when it keeps nothing to watch again. */
internal fun earliestFor(channel: LiveChannel, origin: Long): Long =
    origin - (channel.catchupHours ?: CATCHUP_LIMIT_HOURS).coerceAtMost(CATCHUP_LIMIT_HOURS) * HOUR_MS

/** The days (in the caller's time zone) of past programmes, per channel, and when each was fetched. */
internal class PastGuide {
    private data class Day(val channelId: String, val date: LocalDate)
    private class Entry(val programmes: List<Programme>, val fetchedAtMillis: Long)

    private val entries = mutableMapOf<Day, Entry>()
    private val inFlight = mutableSetOf<Day>()

    /**
     * Marks a channel's [date] as being fetched if it needs it. Days that are over don't change;
     * [today], and days that came back empty or failed, are asked for again after a while.
     */
    fun claim(channelId: String, date: LocalDate, today: LocalDate, nowMillis: Long): Boolean {
        val day = Day(channelId, date)
        if (day in inFlight) return false
        val entry = entries[day]
        val changes = entry == null || entry.programmes.isEmpty() || date == today
        val needed = entry == null || (changes && nowMillis - entry.fetchedAtMillis >= REFETCH_MS)
        if (needed) inFlight += day
        return needed
    }

    fun store(channelId: String, date: LocalDate, programmes: List<Programme>, nowMillis: Long) {
        val day = Day(channelId, date)
        inFlight -= day
        entries[day] = Entry(programmes, nowMillis)
    }

    /** A fetch that was cancelled, so the day can be claimed again. */
    fun release(channelId: String, date: LocalDate) {
        inFlight -= Day(channelId, date)
    }

    /** [upcoming] with each channel's past programmes in front; the past entry wins, as it can be played. */
    fun mergeInto(upcoming: Map<String, List<Programme>>): Map<String, List<Programme>> {
        val past = entries.entries.groupBy({ it.key.channelId }, { it.value.programmes })
        return upcoming + past.mapValues { (channelId, days) ->
            (days.flatten() + upcoming[channelId].orEmpty()).distinctBy { it.startMillis }.sortedBy { it.startMillis }
        }
    }

    private companion object {
        const val REFETCH_MS = 10 * 60 * 1000L
    }
}
