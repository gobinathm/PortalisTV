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
    fun `one row per category, a language's together, in the portal's order`() {
        val spread = categories + VodCategory("8", "HINDI KIDS", adult = false)
        val rows = categoryRows(spread, recentIds = emptyList())
        assertThat(rows.map { it.categoryId }).containsExactly("1", "2", "8", "3", "4", "5").inOrder()
        assertThat(rows.map { it.title }.take(2)).containsExactly("HINDI MOVIES", "HINDI SERIES").inOrder()
        assertThat(rows.last().groupKey).isEqualTo("TAMIL")
        assertThat(rows.first { it.categoryId == "3" }.groupKey).isNull()
        assertThat(rows.map { it.id }).containsNoDuplicates()
    }

    @Test
    fun `adult categories get no row`() {
        val rows = categoryRows(categories, recentIds = listOf("cat:7"))
        assertThat(rows.map { it.categoryId }).containsExactly("1", "2", "3", "4", "5").inOrder()
        assertThat(categoryRows(categories.filter { it.adult }, emptyList())).isEmpty()
    }

    @Test
    fun `languages watched lately come first, most recent first, and gone ones are ignored`() {
        val rows = categoryRows(categories, recentIds = listOf("group:TAMIL", "group:GONE", "cat:3"))
        assertThat(rows.map { it.categoryId }).containsExactly("4", "5", "3", "1", "2").inOrder()
    }

    @Test
    fun `finds a category's row, and what watching from it is remembered as`() {
        assertThat(rowOf(categories, "5")?.id).isEqualTo("cat:5")
        assertThat(rowOf(categories, "5")?.watchedId).isEqualTo("group:TAMIL")
        assertThat(rowOf(categories, "3")?.watchedId).isEqualTo("cat:3")
        assertThat(rowOf(categories, "6")).isNull()
        assertThat(rowOf(categories, ALL_CATEGORIES)).isNull()
    }

    @Test
    fun `a group's members include its adult categories, for the grid to ask the PIN`() {
        val tamil = groupMembers(categories, "TAMIL")
        assertThat(tamil.map { it.item.id }).containsExactly("4", "5", "6").inOrder()
        assertThat(tamil.map { it.label }).containsExactly("MOVIES", "4K", "ADULT").inOrder()
        assertThat(groupMembers(categories, "GONE")).isEmpty()
    }

    @Test
    fun `remembers which language a title was seen in`() {
        val item = vodItem("1")
        val seen = VodItems()
        seen.remember(listOf(item), watchedId = "group:TAMIL")
        // Seen again in a list that belongs to no row, such as everything.
        seen.remember(listOf(item))
        assertThat(seen["1"]).isEqualTo(item)
        assertThat(seen.watchedIdOf("1")).isEqualTo("group:TAMIL")
        assertThat(seen.watchedIdOf("2")).isNull()
    }
}
