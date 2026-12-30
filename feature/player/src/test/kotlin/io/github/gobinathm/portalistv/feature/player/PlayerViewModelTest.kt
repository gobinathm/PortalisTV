package io.github.gobinathm.portalistv.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.Programme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/** The portal answers when the test says so, to press buttons while it is still busy. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** 9 channels, 3 per page: pages [1,2,3] [4,5,6] [7,8,9]. */
    private val portal = FakePortalSource()
    private val player = FakePlayer()
    private val models = mutableListOf<PlayerViewModel>()

    /** A loop on the test's clock can't be interrupted from inside the test. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(30)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun playerTest(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            // A movie saves its position every few seconds for as long as the screen is open, so the test
            // would never run out of work.
            models.forEach { it.viewModelScope.cancel() }
        }
    }

    private fun TestScope.watch(channel: Int): PlayerViewModel =
        viewModel("channelId" to "$channel").also { runCurrent() }

    private fun viewModel(vararg args: Pair<String, Any?>) = PlayerViewModel(
        SavedStateHandle(mapOf("profileId" to 1L, "categoryId" to ALL_CATEGORIES, "page" to 1) + args),
        FakeProfiles,
        { portal },
        FakeSettings,
        FakeFavorites,
        FakeRecents,
        FakeWatchProgress,
        { player },
    ).also { models += it }

    private val PlayerViewModel.channel get() = state.value.channel?.id

    @Test
    fun `plays the channel asked for`() = playerTest {
        val model = watch(channel = 1)
        assertThat(model.channel).isEqualTo("1")
        assertThat(player.played).containsExactly("http://streams.invalid/1")
    }

    @Test
    fun `a link that arrives after leaving the app does not start playing`() = playerTest {
        portal.holdLinks = CompletableDeferred()
        val model = watch(channel = 1)
        model.onBackground()
        portal.releaseLinks()
        runCurrent()
        assertThat(player.played).isEmpty()
    }

    @Test
    fun `a movie's link that arrives after leaving the app does not start playing`() = playerTest {
        portal.holdLinks = CompletableDeferred()
        val model = viewModel(VodRequest.ARG_ITEM_ID to "m1")
        runCurrent()
        model.onBackground()
        portal.releaseLinks()
        runCurrent()
        assertThat(player.played).isEmpty()
    }

    @Test
    fun `leaving while the channel list loads does not start playing`() = playerTest {
        portal.holdPages = CompletableDeferred()
        val model = watch(channel = 1)
        model.onBackground()
        portal.releasePages()
        runCurrent()
        assertThat(player.played).isEmpty()
    }

    @Test
    fun `coming back after leaving while the channel list loads plays the channel`() = playerTest {
        portal.holdPages = CompletableDeferred()
        val model = watch(channel = 1)
        model.onBackground()
        portal.releasePages()
        runCurrent()
        model.onForeground()
        runCurrent()
        assertThat(model.state.value.linkFailed).isFalse()
        assertThat(player.played).containsExactly("http://streams.invalid/1")
    }

    @Test
    fun `a movie left before it started over still starts over`() = playerTest {
        portal.holdLinks = CompletableDeferred()
        val model = viewModel(VodRequest.ARG_ITEM_ID to "m1", VodRequest.ARG_START_OVER to true)
        runCurrent()
        model.onBackground()
        portal.releaseLinks()
        model.onForeground()
        runCurrent()
        assertThat(player.media.single().startMs).isEqualTo(0)
    }

    @Test
    fun `a channel change still looking for its page does not start playing after leaving`() = playerTest {
        val model = watch(channel = 3)
        portal.holdPages = CompletableDeferred()
        model.zap(1)
        runCurrent()
        model.onBackground()
        portal.releasePages()
        runCurrent()
        assertThat(player.played).containsExactly("http://streams.invalid/3")
    }

    @Test
    fun `a typed number does not start playing after leaving`() = playerTest {
        val model = watch(channel = 1)
        model.typeDigit(2)
        model.onBackground()
        advanceTimeBy(10_000)
        assertThat(player.played).containsExactly("http://streams.invalid/1")
        assertThat(model.state.value.typedNumber).isEmpty()
    }

    @Test
    fun `two presses at the end of a page move two channels`() = playerTest {
        val model = watch(channel = 3)
        portal.holdPages = CompletableDeferred()
        model.zap(1)
        runCurrent()
        model.zap(1)
        runCurrent()
        portal.releasePages()
        runCurrent()
        assertThat(model.channel).isEqualTo("5")
    }

    @Test
    fun `changing channel gives up a number still being looked for`() = playerTest {
        val model = watch(channel = 1)
        portal.holdPages = CompletableDeferred()
        model.typeDigit(8)
        advanceTimeBy(3_000)
        model.zap(1)
        runCurrent()
        portal.releasePages()
        advanceTimeBy(1)
        runCurrent()
        assertThat(model.channel).isEqualTo("2")
        assertThat(model.state.value.numberNotFound).isNull()
    }

    @Test
    fun `typing a number gives up a channel change still looking for its page`() = playerTest {
        val model = watch(channel = 3)
        portal.holdPages = CompletableDeferred()
        model.zap(1)
        runCurrent()
        model.typeDigit(1)
        portal.releasePages()
        runCurrent()
        assertThat(model.channel).isEqualTo("3")
        advanceTimeBy(3_000)
        assertThat(model.channel).isEqualTo("1")
    }

    @Test
    fun `a page that fails to load does not add to the next press`() = playerTest {
        val model = watch(channel = 3)
        portal.pagesFail = true
        model.zap(1)
        runCurrent()
        assertThat(model.channel).isEqualTo("3")
        portal.pagesFail = false
        model.zap(1)
        runCurrent()
        assertThat(model.channel).isEqualTo("4")
    }

    @Test
    fun `changing channel stops the guide request of the one before`() = playerTest {
        portal.holdGuides = CompletableDeferred()
        val model = watch(channel = 1)
        model.zap(1)
        runCurrent()
        assertThat(portal.guidesCancelled).containsExactly("1")
    }

    @Test
    fun `tuning the same channel again keeps its new guide`() = playerTest {
        portal.holdGuides = CompletableDeferred()
        val model = watch(channel = 1)
        model.retry()
        runCurrent()
        portal.guide = listOf(Programme("News", null, 0, 1))
        portal.holdGuides?.complete(Unit)
        runCurrent()
        assertThat(model.state.value.guide.map { it.title }).containsExactly("News")
    }
}
