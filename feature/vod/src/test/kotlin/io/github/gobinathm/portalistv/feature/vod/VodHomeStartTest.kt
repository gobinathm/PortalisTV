package io.github.gobinathm.portalistv.feature.vod

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VodHomeStartTest {
    private val rows = listOf("recent", "cat:HINDI", "cat:TAMIL").map {
        VodRow(VodRowSource(it, it, categoryId = it))
    }

    @Test
    fun `opens at the picked language's row, or at the top without one`() {
        assertThat(VodHomeUiState(rows = rows, startRowId = "cat:TAMIL").startIndex).isEqualTo(2)
        assertThat(VodHomeUiState(rows = rows).startIndex).isEqualTo(0)
        assertThat(VodHomeUiState(rows = rows, startRowId = "cat:GONE").startIndex).isEqualTo(0)
    }

    @Test
    fun `counts My list when it is above the rows`() {
        val state = VodHomeUiState(myList = listOf(vodItem("1")), rows = rows, startRowId = "cat:TAMIL")
        assertThat(state.startIndex).isEqualTo(3)
    }

    @Test
    fun `the first card of the start row takes focus, not one in a row shown with it`() {
        val focus = CardFocus(initial = null, startRow = "cat:TAMIL") {}
        assertThat(focus.isFirst("cat:HINDI", "1")).isFalse()
        assertThat(focus.isFirst("cat:TAMIL", "7")).isTrue()
        assertThat(focus.isFirst("cat:TAMIL", "8")).isFalse()
        assertThat(focus.isFirst("cat:TAMIL", "7")).isTrue()
    }

    @Test
    fun `a card left earlier takes focus over the start row`() {
        val focus = CardFocus(initial = "cat:HINDI/3", startRow = "cat:TAMIL") {}
        assertThat(focus.isFirst("cat:TAMIL", "7")).isFalse()
        assertThat(focus.isFirst("cat:HINDI", "3")).isTrue()
    }

    @Test
    fun `tells which row a card is in`() {
        assertThat(isInRow("cat:1/5", "cat:1")).isTrue()
        assertThat(isInRow("cat:12/5", "cat:1")).isFalse()
        assertThat(isInRow(null, "cat:1")).isFalse()
        assertThat(isInRow("cat:1/5", null)).isFalse()
    }

    @Test
    fun `finds the row of a card left earlier, though rows were added above it`() {
        val before = VodHomeUiState(rows = rows)
        assertThat(before.indexOfCard("cat:HINDI/3")).isEqualTo(1)
        val after = before.copy(myList = listOf(vodItem("3")))
        assertThat(after.indexOfCard("cat:HINDI/3")).isEqualTo(2)
        assertThat(after.indexOfCard("my-list/3")).isEqualTo(0)
    }

    @Test
    fun `finds no row for a card that is gone, or when none was left`() {
        val state = VodHomeUiState(rows = rows)
        assertThat(state.indexOfCard("continue/3")).isEqualTo(-1)
        assertThat(state.indexOfCard("cat:GONE/3")).isEqualTo(-1)
        assertThat(state.indexOfCard(null)).isEqualTo(-1)
    }

    @Test
    fun `focus enters a row at the card left there, if the row still has it`() {
        val focus = CardFocus(initial = "cat:HINDI/3") {}
        assertThat(focus.returnsTo("cat:HINDI", listOf("1", "2", "3"))).isTrue()
        assertThat(focus.returnsTo("cat:HINDI", listOf("1", "2"))).isFalse()
        assertThat(focus.returnsTo("cat:TAMIL", listOf("3"))).isFalse()
        assertThat(CardFocus(initial = null) {}.returnsTo("cat:HINDI", listOf("3"))).isFalse()
    }
}
