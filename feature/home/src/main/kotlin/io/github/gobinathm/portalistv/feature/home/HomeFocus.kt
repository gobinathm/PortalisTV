package io.github.gobinathm.portalistv.feature.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import io.github.gobinathm.portalistv.core.designsystem.component.ReturnFocus

/**
 * Where focus goes on Home: back to the card opened last, or to the first card of the first row. Rows
 * that load later may take it over, but only until the user presses a key; then it stays put.
 */
internal class HomeFocus(val returning: ReturnFocus) {
    /** For the first card of the first row, or the error's first button. */
    val first = FocusRequester()

    /** Nobody has moved around the rows yet, so the focus can still go to a better place. */
    var mayMove = true
        private set

    fun onKey(contentShown: Boolean) {
        if (contentShown) mayMove = false
    }

    /** Connecting again: what loads next takes the focus, as on a first visit. */
    fun startOver() {
        mayMove = true
        returning.forget()
    }

    /** [action], after [startOver]. */
    fun startingOver(action: () -> Unit): () -> Unit = {
        startOver()
        action()
    }

    suspend fun place(list: LazyListState) {
        if (!mayMove || returning.restore()) return
        // The card opened last is gone; the first one may have been scrolled away.
        if (returning.pending) list.scrollToItem(0)
        // Lets a row that just appeared be laid out; focusing it before that fails.
        withFrameNanos { }
        if (mayMove) runCatching { first.requestFocus() }
    }
}

/** Brings the item at [index] on screen, e.g. a channel that moved to the front of Recently watched. */
internal suspend fun LazyListState.reveal(index: Int) {
    if (index < 0) return
    withFrameNanos { }
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
}
