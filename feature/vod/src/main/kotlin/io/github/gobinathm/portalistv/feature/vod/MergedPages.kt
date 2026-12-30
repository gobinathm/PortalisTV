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
 * Each load asks [perLoad] categories at once, first for their first pages, then for the second ones
 * and so on, and mixes what they return, taking turns. A language can have dozens of categories, so
 * asking all of them before showing anything would take a while.
 * A category that fails is left out; loading fails only when all the ones left do.
 */
internal class MergedPages(
    categoryIds: List<String>,
    private val perLoad: Int = categoryIds.size.coerceAtLeast(1),
    private val loadPage: suspend (categoryId: String, page: Int) -> PagedResult<VodItem>,
) {
    private class Request(val categoryId: String, val page: Int)

    private var waiting = categoryIds.map { Request(it, page = 1) }
    private var titles = 0

    /**
     * The next titles, as [page] of the merged list. The total stays 0 until every category has told
     * its own; until then it would be far too low.
     */
    suspend fun load(page: Int): PagedResult<VodItem> {
        var left = waiting
        var error: IOException? = null
        var loaded = emptyList<Pair<Request, PagedResult<VodItem>>>()
        while (loaded.isEmpty() && left.isNotEmpty()) {
            val results = coroutineScope { left.take(perLoad).map { async { it to attempt(it) } }.awaitAll() }
            left = left.drop(perLoad)
            loaded = results.mapNotNull { (request, result) -> result.getOrNull()?.let { request to it } }
            error = error ?: results.firstNotNullOfOrNull { (_, result) -> result.exceptionOrNull() as? IOException }
        }
        // Nothing left works, e.g. the connection is down: keep the list as it was, to try again.
        if (loaded.isEmpty() && error != null) throw error
        titles += loaded.sumOf { (request, result) -> if (request.page == 1) result.totalItems else 0 }
        waiting = left + loaded
            .filter { (request, result) -> request.page < result.pageCount }
            .map { (request, _) -> Request(request.categoryId, request.page + 1) }
        return PagedResult(
            items = takeTurns(loaded.map { (_, result) -> result.items }),
            totalItems = if (waiting.any { it.page == 1 }) 0 else titles,
            pageCount = if (waiting.isEmpty()) page else page + 1,
        )
    }

    private suspend fun attempt(request: Request): Result<PagedResult<VodItem>> = try {
        Result.success(loadPage(request.categoryId, request.page))
    } catch (e: IOException) {
        Log.w("Vod", e) { "Category ${request.categoryId} could not be loaded" }
        Result.failure(e)
    }

    private fun takeTurns(lists: List<List<VodItem>>): List<VodItem> =
        (0 until (lists.maxOfOrNull { it.size } ?: 0))
            .flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
            .distinctBy { it.id }
}
