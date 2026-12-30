package io.github.gobinathm.portalistv.core.data.source

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.PagedResult
import io.github.gobinathm.portalistv.core.model.SourceAccount
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.VodFilter
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.test.runTest
import org.junit.Test

class KidsContentSourceTest {
    private val kids = KidsContentSource(FakeSource())

    @Test
    fun `hides categories flagged or named adult`() = runTest {
        assertThat(kids.liveCategories().map { it.title }).containsExactly("KIDS", "NEWS")
        assertThat(kids.vodCategories().map { it.title }).containsExactly("HINDI MOVIES")
    }

    @Test
    fun `hides adult channels in every list, even before the categories were read`() = runTest {
        // Channel 2 is flagged; channel 3 only sits in a hidden category.
        assertThat(kids.liveChannels(ALL_CATEGORIES, 1).items.map { it.id }).containsExactly("1")
        assertThat(kids.liveChannels("adult", 1).items).isEmpty()
    }

    @Test
    fun `hides adult channels from search, even before the categories were read`() = runTest {
        assertThat(kids.allChannels().map { it.id }).containsExactly("1")
    }

    @Test
    fun `hides adult titles, and hidden categories asked for directly`() = runTest {
        assertThat(kids.vodItems(ALL_CATEGORIES, 1).items.map { it.id }).containsExactly("1")
        assertThat(kids.vodItems("18", 1).items).isEmpty()
    }

    @Test
    fun `reads adult names, not lookalikes`() {
        listOf("ADULT", "Adults only", "XXX", "HINDI INDIAN SERIES (18+)", "21 +").forEach {
            assertThat(namesAdultContent(it)).isTrue()
        }
        listOf("KIDS", "ADULTHOOD", "Top 180", "TSN+", "ENGLISH ANIME (PG)", "4K 2018").forEach {
            assertThat(namesAdultContent(it)).isFalse()
        }
    }
}

private class FakeSource : ContentSource {
    override val playbackUserAgent: String? = null

    override suspend fun connect() = SourceAccount(null, null)

    override suspend fun liveCategories() = listOf(
        LiveCategory("kids", "KIDS", adult = false),
        LiveCategory("adult", "ADULT", adult = false),
        LiveCategory("late", "LATE NIGHT", adult = true),
        LiveCategory("news", "NEWS", adult = false),
    )

    override suspend fun liveChannels(categoryId: String, page: Int) = PagedResult(
        listOf(channel("1", "kids"), channel("2", "news", adult = true), channel("3", "adult")),
        totalItems = 3,
        pageCount = 1,
    )

    override suspend fun allChannels() = liveChannels(ALL_CATEGORIES, page = 1).items

    override suspend fun streamUrl(channel: LiveChannel) = ""

    override suspend fun vodCategories() = listOf(
        VodCategory("hindi", "HINDI MOVIES", adult = false),
        VodCategory("18", "HINDI INDIAN SERIES (18+)", adult = false),
    )

    override suspend fun vodItems(categoryId: String, page: Int, filter: VodFilter) =
        PagedResult(listOf(title("1", adult = false), title("2", adult = true)), totalItems = 2, pageCount = 1)

    private fun channel(id: String, category: String, adult: Boolean = false) =
        LiveChannel(id, id, null, null, category, adult, "")

    private fun title(id: String, adult: Boolean) = VodItem(
        id = id,
        title = id,
        description = null,
        posterUrl = null,
        year = null,
        rating = null,
        genres = null,
        director = null,
        actors = null,
        durationMinutes = null,
        isSeries = false,
        adult = adult,
        playbackRef = null,
    )
}
