package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onPlaced

/** How long to wait for the item opened last to be laid out before giving up on it. */
private const val RETURN_FRAMES = 6

/**
 * Remembers which item of a screen was opened, so that coming back puts the focus on it again instead
 * of at the start. [onChange] keeps the item while the screen is away; see [rememberReturnFocus].
 */
class ReturnFocus(openedItem: String?, private val onChange: (String?) -> Unit) {
    private var opened by mutableStateOf(openedItem)
    private val requester = FocusRequester()
    private var shown = false

    /** Something was opened from this screen, so there is an item to come back to. */
    val pending: Boolean get() = opened != null

    /** Call just before leaving the screen through [item]. */
    fun open(item: String) {
        opened = item
        onChange(item)
    }

    fun forget() {
        opened = null
        onChange(null)
    }

    fun isReturning(item: String): Boolean = item == opened

    /** Marks [item] as the one to focus on return, if it is the one opened last. */
    fun Modifier.returnsTo(item: String): Modifier =
        if (item != opened) this else this.onPlaced { shown = true }.focusRequester(requester)

    /** Focuses the item opened last. False if there is none, or it's no longer on the screen. */
    suspend fun restore(): Boolean {
        if (opened == null) return false
        var frames = 0
        while (!shown && frames++ < RETURN_FRAMES) withFrameNanos { }
        return shown && runCatching { requester.requestFocus() }.isSuccess
    }
}

/** A [ReturnFocus] that lasts while other screens are open on top of this one. */
@Composable
fun rememberReturnFocus(): ReturnFocus {
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    return remember { ReturnFocus(saved) { saved = it } }
}
