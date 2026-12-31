package io.github.gobinathm.portalistv.feature.vod

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.SourceAccount
import io.github.gobinathm.portalistv.core.model.VodFilter
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PortalSearchTest {
    @Test
    fun `finds channels by any part of the name, best matches first`() {
        val channels = listOf(
            channel("1", "The Sundance Channel"),
            channel("2", "|IN| SUN TV HD"),
            channel("3", "Sun News"),
            channel("4", "Midsun"),
            channel("5", "Movies"),
        )

        assertThat(matchChannels(channels, " sun ").map { it.id }).containsExactly("3", "1", "2", "4").inOrder()
        assertThat(matchChannels(channels, "tv sun").map { it.id }).containsExactly("2")
    }

    @Test
    fun `a channel number finds that channel first`() {
        val channels = listOf(channel("1", "Channel 42", number = 7), channel("2", "News", number = 42))

        assertThat(matchChannels(channels, "42").map { it.id }).containsExactly("2", "1").inOrder()
    }

    @Test
    fun `nothing typed finds nothing`() {
        assertThat(matchChannels(listOf(channel("1", "News")), "  ")).isEmpty()
    }

    @Test
    fun `asks for the channel list once, and leaves adult channels out`() = runTest {
        val source = FakeSource(channels = listOf(channel("1", "News"), channel("2", "News X", adult = true)))
        val search = PortalSearch(source, showAdult = false)

        assertThat(search.channels("news").map { it.id }).containsExactly("1")
        search.channels("new")

        assertThat(source.channelRequests).isEqualTo(1)
        assertThat(PortalSearch(source, showAdult = true).channels("news")).hasSize(2)
    }

    @Test
    fun `gets the channel list ready before anything is searched`() = runTest {
        val source = FakeSource(channels = listOf(channel("1", "News")))
        val search = PortalSearch(source, showAdult = false)

        search.prepare()
        assertThat(source.channelRequests).isEqualTo(1)

        assertThat(search.channels("news")).hasSize(1)
        assertThat(source.channelRequests).isEqualTo(1)
    }

    @Test
    fun `goes through the channels away from the caller's thread, which draws the screen`() = runTest {
        val used = mutableSetOf<Thread>()
        val channels = object : AbstractList<LiveChannel>() {
            override val size = 1
            override fun get(index: Int) = channel("1", "News").also { used += Thread.currentThread() }
        }

        assertThat(PortalSearch(FakeSource(channels), showAdult = false).channels("news")).hasSize(1)

        assertThat(used).isNotEmpty()
        assertThat(used).doesNotContain(Thread.currentThread())
    }

    @Test
    fun `searches every title, reading on past a page with nothing to show`() = runTest {
        val pages = listOf(listOf(title("1", adult = true)), listOf(title("2")), listOf(title("3")))
        val source = FakeSource(pages = pages)
        val search = PortalSearch(source, showAdult = false)

        val found = search.moreTitles(search.titles(), "night")

        assertThat(found.items.map { it.id }).containsExactly("2")
        assertThat(found.complete).isFalse()
        assertThat(source.searches).containsExactly("*" to "night", "*" to "night")
    }

    private fun channel(id: String, name: String, number: Int? = null, adult: Boolean = false) =
        LiveChannel(id, name, number, null, null, adult, playbackRef = "")

    private fun title(id: String, adult: Boolean = false) =
        VodItem(id, id, null, null, null, null, null, null, null, null, isSeries = false, adult = adult, null)

    private class FakeSource(
        private val channels: List<LiveChannel> = emptyList(),
        private val pages: List<List<VodItem>> = emptyList(),
    ) : ContentSource {
        var channelRequests = 0
        val searches = mutableListOf<Pair<String, String>>()
        override val playbackUserAgent: String? = null

        override suspend fun allChannels(): List<LiveChannel> = channels.also { channelRequests++ }

        override suspend fun vodItems(categoryId: String, page: Int, filter: VodFilter): PagedResult<VodItem> {
            searches += categoryId to filter.search
            return PagedResult(pages[page - 1], totalItems = pages.size, pageCount = pages.size)
        }

        override suspend fun connect() = SourceAccount(null, null)

        override suspend fun liveCategories(): List<LiveCategory> = emptyList()

        override suspend fun liveChannels(categoryId: String, page: Int) =
            PagedResult(emptyList<LiveChannel>(), 0, 1)

        override suspend fun streamUrl(channel: LiveChannel) = ""
    }
}
