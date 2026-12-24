package io.github.gobinathm.portalistv.feature.home

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Where Home's focus goes: back to the card it was on, [returnTo], when coming back from another
 * screen, otherwise to the first card.
 */
internal class HomeFocus(val returnTo: String?, private val onFocused: (String) -> Unit) {
    val first = FocusRequester()
    val previous = FocusRequester()
    private var returned = false

    /** The card with focus, or the one it is going back to. */
    var current: String? = returnTo
        private set

    fun onCardFocused(key: String) {
        if (key == returnTo) returned = true
        current = key
        onFocused(key)
    }

    /**
     * Asked again as rows load and the first one changes; once back on the old card, focus stays.
     * A card that isn't on screen can't take focus, so its row scrolls to it first, which can take a
     * few frames, and [scrollToTop] brings up the first card.
     */
    suspend fun request(scrollToTop: suspend () -> Unit) {
        if (returned) return
        if (returnTo != null) {
            var frames = 0
            while (!returned && frames++ < MAX_FRAMES) {
                withFrameNanos { }
                runCatching { previous.requestFocus() }
            }
            if (returned) return
            // The card is gone, e.g. a finished movie off Continue Watching.
            scrollToTop()
        }
        runCatching { first.requestFocus() }
    }

    private companion object {
        const val MAX_FRAMES = 10
    }
}

/** For the card [key]; [isFirst] when it is the first one on the screen. */
internal fun Modifier.homeFocus(focus: HomeFocus, key: String, isFirst: Boolean): Modifier = this
    .then(if (isFirst) Modifier.focusRequester(focus.first) else Modifier)
    .then(if (key == focus.returnTo) Modifier.focusRequester(focus.previous) else Modifier)
    .onFocusChanged { if (it.isFocused) focus.onCardFocused(key) }
