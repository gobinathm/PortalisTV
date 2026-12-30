package io.github.gobinathm.portalistv.feature.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

private val OkKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

/** What is open over the picture: the control bar, and a side panel on top of it. */
internal class PlayerLayers {
    var overlayVisible by mutableStateOf(true)
    var panel by mutableStateOf<PlayerPanel?>(null)

    /** The last panel closed, so its button gets focus back. */
    var lastPanel by mutableStateOf<PlayerPanel?>(null)

    /** OK is still down from the press that opened the controls. */
    private var openingPress = false

    val anyOpen: Boolean get() = panel != null || overlayVisible

    /** Shows the control bar afresh, with focus on its first button. */
    fun showControls() {
        lastPanel = null
        overlayVisible = true
    }

    fun hideControls() {
        overlayVisible = false
        lastPanel = null
    }

    fun closeAll() {
        panel = null
        hideControls()
    }

    /** Closes the panel if one is open, otherwise the control bar. */
    fun closeTop() {
        if (panel != null) {
            lastPanel = panel
            panel = null
        } else {
            overlayVisible = false
        }
    }

    /** A tap on the picture closes the panel, or shows or hides the control bar. */
    fun onTap() {
        if (panel != null) panel = null else overlayVisible = !overlayVisible
    }

    /**
     * The rest of the press that opened the controls. The button that has focus by then would take
     * its release as a click, and showing the controls would also pause.
     */
    fun onOkKey(event: KeyEvent): Boolean = event.key in OkKeys && onOk(down = event.type == KeyEventType.KeyDown)

    /** OK went [down] (again, while held) or up; true when that is part of the opening press. */
    fun onOk(down: Boolean): Boolean {
        if (down && !anyOpen) {
            openingPress = true
            showControls()
            return true
        }
        val opening = openingPress
        if (!down) openingPress = false
        return opening
    }

    /**
     * Back while something is open. Left to Compose, the first press would only move focus out of
     * the panel or the controls, and closing them would take a second one.
     */
    fun onBackKey(event: KeyEvent): Boolean {
        if (event.key != Key.Back || !anyOpen) return false
        if (event.type == KeyEventType.KeyDown) closeTop()
        return true
    }
}
