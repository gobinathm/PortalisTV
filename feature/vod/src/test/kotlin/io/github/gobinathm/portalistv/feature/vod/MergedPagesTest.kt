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

    private val movies = mapOf("a" to 2, "b" to 1, "c" to 1)
    private var offline = false

    /** Two categories at a time; "a" has two pages, the others one, each with one title. */
    private fun inPairs(vararg categories: String) = MergedPages(categories.toList(), perLoad = 2) { category, page ->
        requests += "$category$page"
        val pages = movies[category]
        if (offline || pages == null) throw IOException("down")
        PagedResult(listOf(vodItem("$category$page")), totalItems = pages, pageCount = pages)
    }

    @Test
    fun `shows the first categories before asking the rest`() = runTest {
        val pages = inPairs("a", "b", "c")
        val first = pages.load(1)
        assertThat(first.items.map { it.id }).containsExactly("a1", "b1").inOrder()
        assertThat(requests).containsExactly("a1", "b1")
        assertThat(first.pageCount).isEqualTo(2)
        // The total isn't known until every category was asked.
        assertThat(first.totalItems).isEqualTo(0)

        val second = pages.load(2)
        assertThat(second.items.map { it.id }).containsExactly("c1", "a2").inOrder()
        assertThat(second.pageCount).isEqualTo(2)
        assertThat(second.totalItems).isEqualTo(4)
    }

    @Test
    fun `categories that fail give way to the next ones`() = runTest {
        assertThat(ids(inPairs("down", "gone", "c"), 1)).containsExactly("c1")
    }

    @Test
    fun `asks again for what was left after the connection failed`() = runTest {
        val pages = inPairs("a", "b", "c")
        pages.load(1)
        offline = true
        assertThat(runCatching { pages.load(2) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        offline = false
        assertThat(ids(pages, 2)).containsExactly("c1", "a2").inOrder()
    }

    @Test
    fun `no categories is an empty page`() = runTest {
        assertThat(merged().load(1)).isEqualTo(PagedResult(emptyList<VodItem>(), 0, 1))
    }
}

internal fun vodItem(id: String, adult: Boolean = false) =
    VodItem(id, "Title $id", null, null, null, null, null, null, null, null, isSeries = false, adult, null)
