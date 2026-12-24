package io.github.gobinathm.portalistv.feature.live

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.Programme
import org.junit.Test
import java.time.LocalDate

class PastGuideTest {
    private val hour = 60 * 60 * 1000L
    private val today = LocalDate.of(2026, 1, 2)
    private val yesterday = today.minusDays(1)
    private val past = PastGuide()

    private fun show(start: Long, ref: String? = null) = Programme("Show", null, start * hour, (start + 1) * hour, ref)

    private fun channel(hours: Int?) = LiveChannel("1", "One", 1, null, null, false, "", catchupHours = hours)

    @Test
    fun `asks for a finished day once, and for today again after a while`() {
        assertThat(past.claim("1", yesterday, today, 0)).isTrue()
        assertThat(past.claim("1", yesterday, today, 0)).isFalse()
        past.store("1", yesterday, listOf(show(1)), 0)
        assertThat(past.claim("1", yesterday, today, 5 * hour)).isFalse()

        assertThat(past.claim("1", today, today, 0)).isTrue()
        past.store("1", today, listOf(show(2)), 0)
        assertThat(past.claim("1", today, today, 1_000)).isFalse()
        assertThat(past.claim("1", today, today, hour)).isTrue()
    }

    @Test
    fun `retries a day that came back empty or was cancelled`() {
        past.claim("1", yesterday, today, 0)
        past.release("1", yesterday)
        assertThat(past.claim("1", yesterday, today, 0)).isTrue()
        past.store("1", yesterday, emptyList(), 0)
        assertThat(past.claim("1", yesterday, today, 1_000)).isFalse()
        assertThat(past.claim("1", yesterday, today, hour)).isTrue()
    }

    @Test
    fun `puts past programmes in front and prefers the one that can be played`() {
        past.store("1", today, listOf(show(1, "a"), show(2, "b")), 0)
        val merged = past.mergeInto(mapOf("1" to listOf(show(2), show(3)), "2" to listOf(show(3))))
        assertThat(merged.getValue("1").map { it.catchupRef }).containsExactly("a", "b", null).inOrder()
        assertThat(merged.getValue("2")).hasSize(1)
    }

    @Test
    fun `a row reaches back as far as its channel keeps programmes, within a limit`() {
        val origin = 1_000 * hour
        assertThat(earliestFor(channel(0), origin)).isEqualTo(origin)
        assertThat(earliestFor(channel(120), origin)).isEqualTo(origin - 120 * hour)
        assertThat(earliestFor(channel(9_000), origin)).isEqualTo(origin - CATCHUP_LIMIT_HOURS * hour)
        assertThat(earliestFor(channel(null), origin)).isEqualTo(origin - CATCHUP_LIMIT_HOURS * hour)
    }
}
