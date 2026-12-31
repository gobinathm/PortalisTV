package io.github.gobinathm.portalistv.feature.vod

import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodFilter
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** More than anyone looks through; better to type another word. */
private const val MAX_CHANNELS = 60

/** Which matches come first. */
private const val RANK_NUMBER = 0
private const val RANK_NAME_START = 1
private const val RANK_WORD_START = 2
private const val RANK_ANYWHERE = 3

private val whitespace = Regex("\\s+")
private val betweenWords = Regex("[^\\p{L}\\p{N}]+")

/**
 * Searches a portal's channels and titles. Portals search titles themselves but not all of them search
 * channels, so the channel list is read once and searched here.
 */
internal class PortalSearch(private val source: ContentSource, private val showAdult: Boolean) {
    private var allChannels: List<LiveChannel>? = null

    /** Gets the channel list, which can take a TV box many seconds, before anything is searched. */
    suspend fun prepare() {
        channelList()
    }

    /** Some portals have tens of thousands of channels, so going through them stays off the main thread. */
    suspend fun channels(text: String): List<LiveChannel> = withContext(Dispatchers.Default) {
        matchChannels(channelList(), text)
    }

    private suspend fun channelList(): List<LiveChannel> = allChannels ?: withContext(Dispatchers.Default) {
        source.allChannels().filter { showAdult || !it.adult }.distinctBy { it.id }.also { allChannels = it }
    }

    /** The titles found before any page has loaded. */
    fun titles(): PagedItems<VodItem> = PagedItems(ALL_CATEGORIES)

    /** [found] with the next page of titles matching [text]; reads on while pages bring nothing to show. */
    suspend fun moreTitles(found: PagedItems<VodItem>, text: String): PagedItems<VodItem> {
        var pages = found
        do {
            val result = source.vodItems(pages.categoryId, pages.nextPage, VodFilter(search = text))
            val items = result.items.filter { showAdult || !it.adult }
            pages = pages.append(pages.nextPage, items, result.pageCount, result.totalItems) { it.id }
        } while (pages.items.size == found.items.size && !pages.complete)
        return pages
    }
}

/** Channels with every word of [text] in their name, or with that number; the closest matches first. */
internal fun matchChannels(channels: List<LiveChannel>, text: String): List<LiveChannel> {
    val query = text.trim()
    val words = query.split(whitespace).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val number = query.toIntOrNull()
    fun rank(channel: LiveChannel): Int? {
        // Only split for the few names that match.
        val nameWords by lazy(LazyThreadSafetyMode.NONE) { channel.name.split(betweenWords) }
        return when {
            number != null && channel.number == number -> RANK_NUMBER
            !words.all { channel.name.contains(it, ignoreCase = true) } -> null
            channel.name.startsWith(query, ignoreCase = true) -> RANK_NAME_START
            words.all { word -> nameWords.any { it.startsWith(word, ignoreCase = true) } } -> RANK_WORD_START
            else -> RANK_ANYWHERE
        }
    }
    return channels.mapNotNull { channel -> rank(channel)?.let { it to channel } }
        .sortedBy { (rank, _) -> rank }
        .take(MAX_CHANNELS)
        .map { (_, channel) -> channel }
}
