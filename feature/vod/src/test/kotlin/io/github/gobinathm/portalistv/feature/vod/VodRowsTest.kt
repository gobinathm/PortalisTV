package io.github.gobinathm.portalistv.feature.vod

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.VodCategory
import org.junit.Test

class VodRowsTest {
    private val categories = listOf(
        VodCategory(ALL_CATEGORIES, "All", adult = false),
        VodCategory("1", "HINDI MOVIES", adult = false),
        VodCategory("2", "HINDI SERIES", adult = false),
        VodCategory("3", "Kids", adult = false),
        VodCategory("4", "TAMIL MOVIES", adult = false),
        VodCategory("5", "TAMIL 4K", adult = false),
        VodCategory("6", "TAMIL ADULT", adult = true),
        VodCategory("7", "Adults", adult = true),
    )

    @Test
    fun `one row per language and per category on its own, in the portal's order`() {
        val rows = categoryRows(categories, recentIds = emptyList())
        assertThat(rows.map { it.id }).containsExactly("group:HINDI", "cat:3", "group:TAMIL").inOrder()
        assertThat(rows.map { it.title }).containsExactly("HINDI", "Kids", "TAMIL").inOrder()
        assertThat(rows.last().groupKey).isEqualTo("TAMIL")
        assertThat(rows[1].groupKey).isNull()
    }

    @Test
    fun `adult categories get no row and join none`() {
        val rows = categoryRows(categories, recentIds = listOf("cat:7"))
        assertThat(rows.flatMap { it.categoryIds }).containsExactly("1", "2", "3", "4", "5").inOrder()
        assertThat(categoryRows(categories.filter { it.adult }, emptyList())).isEmpty()
    }

    @Test
    fun `rows watched lately come first, most recent first, and gone ones are ignored`() {
        val rows = categoryRows(categories, recentIds = listOf("group:TAMIL", "group:GONE", "cat:3"))
        assertThat(rows.map { it.id }).containsExactly("group:TAMIL", "cat:3", "group:HINDI").inOrder()
    }

    @Test
    fun `finds the row a category belongs to`() {
        assertThat(rowIdOf(categories, "5")).isEqualTo("group:TAMIL")
        assertThat(rowIdOf(categories, "3")).isEqualTo("cat:3")
        assertThat(rowIdOf(categories, "6")).isNull()
        assertThat(rowIdOf(categories, ALL_CATEGORIES)).isNull()
    }

    @Test
    fun `a group's members include its adult categories, for the grid to ask the PIN`() {
        val tamil = groupMembers(categories, "TAMIL")
        assertThat(tamil.map { it.item.id }).containsExactly("4", "5", "6").inOrder()
        assertThat(tamil.map { it.label }).containsExactly("MOVIES", "4K", "ADULT").inOrder()
        assertThat(groupMembers(categories, "GONE")).isEmpty()
    }

    @Test
    fun `remembers which row a title was seen in`() {
        val item = vodItem("1")
        val seen = VodItems()
        seen.remember(listOf(item), rowId = "group:TAMIL")
        // Seen again in a list that belongs to no row, such as everything.
        seen.remember(listOf(item))
        assertThat(seen["1"]).isEqualTo(item)
        assertThat(seen.rowIdOf("1")).isEqualTo("group:TAMIL")
        assertThat(seen.rowIdOf("2")).isNull()
    }
}
