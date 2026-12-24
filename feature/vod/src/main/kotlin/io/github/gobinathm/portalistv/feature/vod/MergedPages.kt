package io.github.gobinathm.portalistv.feature.vod

import io.github.gobinathm.portalistv.core.common.log.Log
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException

/**
 * Several categories listed as one, for a whole language: portals only list one category at a time.
 * Page n holds page n of each category that has one, taking turns, so the newest of each come first.
 * A category that fails is left out of that page; it fails as a whole only when all of them do.
 */
internal class MergedPages(
    private val categoryIds: List<String>,
    private val loadPage: suspend (categoryId: String, page: Int) -> PagedResult<VodItem>,
) {
    private var pageCounts: Map<String, Int> = emptyMap()
    private var totalItems = 0

    suspend fun load(page: Int): PagedResult<VodItem> {
        val asked = categoryIds.filter { page == 1 || page <= (pageCounts[it] ?: 0) }
        if (asked.isEmpty()) return PagedResult(emptyList(), totalItems, pageCount())
        val results = coroutineScope { asked.map { id -> async { id to attempt(id, page) } }.awaitAll() }
        val loaded = results.mapNotNull { (id, result) -> result.getOrNull()?.let { id to it } }
        if (loaded.isEmpty()) throw checkNotNull(results.first().second.exceptionOrNull())
        if (page == 1) {
            pageCounts = loaded.associate { (id, result) -> id to result.pageCount }
            totalItems = loaded.sumOf { (_, result) -> result.totalItems }
        }
        return PagedResult(takeTurns(loaded.map { it.second.items }), totalItems, pageCount())
    }

    private fun pageCount() = pageCounts.values.maxOrNull() ?: 1

    private suspend fun attempt(categoryId: String, page: Int): Result<PagedResult<VodItem>> = try {
        Result.success(loadPage(categoryId, page))
    } catch (e: IOException) {
        Log.w("Vod", e) { "Category $categoryId could not be loaded" }
        Result.failure(e)
    }

    private fun takeTurns(lists: List<List<VodItem>>): List<VodItem> =
        (0 until (lists.maxOfOrNull { it.size } ?: 0))
            .flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
            .distinctBy { it.id }
}
