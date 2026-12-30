package io.github.gobinathm.portalistv.core.data.source

import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.VodFilter
import io.github.gobinathm.portalistv.core.model.VodItem

/**
 * [source] without adult content, whatever the settings say. Filtering here rather than in each
 * screen means a new screen can't forget it. Besides the portal's own flag, a category counts as
 * adult when its name says so, since some portals leave "18+" categories unflagged.
 */
internal class KidsContentSource(private val source: ContentSource) : ContentSource by source {
    private var hiddenLive: Set<String>? = null
    private var hiddenVod: Set<String>? = null

    override suspend fun liveCategories(): List<LiveCategory> {
        val (hidden, shown) = source.liveCategories().partition { it.adult || namesAdultContent(it.title) }
        hiddenLive = hidden.mapTo(HashSet()) { it.id }
        return shown
    }

    override suspend fun liveChannels(categoryId: String, page: Int): PagedResult<LiveChannel> {
        val hidden = hiddenLive ?: liveCategories().let { hiddenLive.orEmpty() }
        if (categoryId in hidden) return nothing()
        val result = source.liveChannels(categoryId, page)
        return result.copy(items = result.items.filterNot { it.adult || it.categoryId in hidden })
    }

    override suspend fun allChannels(): List<LiveChannel> {
        val hidden = hiddenLive ?: liveCategories().let { hiddenLive.orEmpty() }
        return source.allChannels().filterNot { it.adult || it.categoryId in hidden }
    }

    override suspend fun vodCategories(): List<VodCategory> {
        val (hidden, shown) = source.vodCategories().partition { it.adult || namesAdultContent(it.title) }
        hiddenVod = hidden.mapTo(HashSet()) { it.id }
        return shown
    }

    override suspend fun vodItems(categoryId: String, page: Int, filter: VodFilter): PagedResult<VodItem> {
        val hidden = hiddenVod ?: vodCategories().let { hiddenVod.orEmpty() }
        if (categoryId in hidden) return nothing()
        val result = source.vodItems(categoryId, page, filter)
        return result.copy(items = result.items.filterNot { it.adult })
    }

    private fun <T> nothing() = PagedResult<T>(emptyList(), totalItems = 0, pageCount = 1)
}

private val ADULT_NAME = Regex("""\b(adults?|xxx)\b|\b(18|21)\s?\+""", RegexOption.IGNORE_CASE)

internal fun namesAdultContent(title: String): Boolean = ADULT_NAME.containsMatchIn(title)
