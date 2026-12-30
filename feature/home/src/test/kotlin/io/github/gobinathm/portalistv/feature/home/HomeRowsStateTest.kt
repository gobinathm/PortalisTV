package io.github.gobinathm.portalistv.feature.home

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.datastore.HomeRow
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.VodPlayback
import io.github.gobinathm.portalistv.core.model.WatchProgress
import org.junit.Test

class HomeRowsStateTest {
    @Test
    fun `on demand stays on Home when it fails, so it can be tried again`() {
        val failed = HomeUiState(vodFailed = true)

        assertThat(failed.isShown(HomeRow.ON_DEMAND)).isTrue()
        assertThat(failed.hasContent(HomeRow.ON_DEMAND)).isFalse()
    }

    @Test
    fun `a portal without on demand gets no row for it`() {
        assertThat(HomeUiState().isShown(HomeRow.ON_DEMAND)).isFalse()
        val categories = listOf(VodCategory("1", "Drama", adult = false))
        assertThat(HomeUiState(vodCategories = categories).isShown(HomeRow.ON_DEMAND)).isTrue()
    }

    @Test
    fun `a removed title keeps its place until it is let go`() {
        val removed = RemovedProgress(progress("b"), index = 1, saved = listOf(progress("b")))
        val state = HomeUiState(continueWatching = listOf(progress("a"), progress("c")), removed = removed)

        assertThat(state.continueRow.map { it.playback.itemId }).containsExactly("a", "b", "c").inOrder()
        assertThat(state.continueRow.map(state::isRemoved)).containsExactly(false, true, false).inOrder()
        assertThat(state.copy(removed = null).continueRow).hasSize(2)
    }

    @Test
    fun `a title put back is listed once and no longer marked as removed`() {
        val undone = RemovedProgress(progress("a"), index = 0, saved = listOf(progress("a")), undone = true)

        val waiting = HomeUiState(removed = undone)
        val stored = HomeUiState(continueWatching = listOf(progress("a")), removed = undone)

        assertThat(waiting.continueRow).hasSize(1)
        assertThat(stored.continueRow).hasSize(1)
        assertThat(stored.isRemoved(progress("a"))).isFalse()
    }

    @Test
    fun `the row stays while its only title can still be put back`() {
        val removed = RemovedProgress(progress("a"), index = 3, saved = listOf(progress("a")))

        assertThat(HomeUiState(removed = removed).hasContent(HomeRow.CONTINUE_WATCHING)).isTrue()
        assertThat(HomeUiState().hasContent(HomeRow.CONTINUE_WATCHING)).isFalse()
    }

    @Test
    fun `My list shows with only channels or only titles on it`() {
        val channel = LiveChannel("1", "News", 1, null, null, adult = false, playbackRef = "")
        val title = VodItem("1", "Film", null, null, null, null, null, null, null, null, false, false, null)

        assertThat(HomeUiState(favorites = listOf(channel)).hasContent(HomeRow.FAVORITES)).isTrue()
        assertThat(HomeUiState(savedTitles = listOf(title)).hasContent(HomeRow.FAVORITES)).isTrue()
        assertThat(HomeUiState().hasContent(HomeRow.FAVORITES)).isFalse()
    }

    private fun progress(id: String) =
        WatchProgress(VodPlayback(id), id, null, null, isSeries = false, 10, 100, updatedAtMillis = 1)
}
