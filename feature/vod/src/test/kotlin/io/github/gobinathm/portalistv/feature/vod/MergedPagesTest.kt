package io.github.gobinathm.portalistv.feature.vod

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

class MergedPagesTest {
    private val requests = mutableListOf<String>()
    private val lists = mapOf(
        "a" to listOf(listOf("a1", "a2", "both"), listOf("a3")),
        "b" to listOf(listOf("b1", "both")),
    )

    private suspend fun ids(pages: MergedPages, page: Int) = pages.load(page).items.map { it.id }

    private fun merged(vararg categories: String) = MergedPages(categories.toList()) { category, page ->
        requests += "$category$page"
        val pages = lists[category] ?: throw IOException("down")
        PagedResult(pages.getOrElse(page - 1) { emptyList() }.map(::vodItem), pages.sumOf { it.size }, pages.size)
    }

    @Test
    fun `takes turns between categories and shows a title once`() = runTest {
        val pages = merged("a", "b")
        assertThat(ids(pages, 1)).containsExactly("a1", "b1", "a2", "both").inOrder()
        val result = merged("a", "b").load(1)
        assertThat(result.pageCount).isEqualTo(2)
        assertThat(result.totalItems).isEqualTo(6)
    }

    @Test
    fun `later pages ask only the categories that have them`() = runTest {
        val pages = merged("a", "b")
        pages.load(1)
        requests.clear()
        assertThat(ids(pages, 2)).containsExactly("a3")
        assertThat(requests).containsExactly("a2")
    }

    @Test
    fun `a failing category leaves the others showing`() = runTest {
        assertThat(ids(merged("down", "b"), 1)).containsExactly("b1", "both").inOrder()
    }

    @Test
    fun `fails when every category does`() = runTest {
        val error = runCatching { merged("down", "gone").load(1) }.exceptionOrNull()
        assertThat(error).isInstanceOf(IOException::class.java)
    }

    @Test
    fun `no categories is an empty page`() = runTest {
        assertThat(merged().load(1)).isEqualTo(PagedResult(emptyList<VodItem>(), 0, 1))
    }
}

internal fun vodItem(id: String, adult: Boolean = false) =
    VodItem(id, "Title $id", null, null, null, null, null, null, null, null, isSeries = false, adult, null)
