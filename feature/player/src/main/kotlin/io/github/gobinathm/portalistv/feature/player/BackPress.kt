package io.github.gobinathm.portalistv.feature.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * Back over buttons that fill in for the picture: one press calls [onLeave]. Left to Compose, the first
 * would only move focus off the button.
 */
internal class BackPress(private val onLeave: () -> Unit) {
    private var pressed = false

    fun onKey(event: KeyEvent): Boolean = event.key == Key.Back && onBack(down = event.type == KeyEventType.KeyDown)

    /** Back went [down] (again, while held) or up; true when that is part of a press that leaves. */
    fun onBack(down: Boolean): Boolean {
        // Up without down: the press began before these buttons showed.
        val ours = down || pressed
        if (!down && pressed) onLeave()
        pressed = down
        return ours
    }
}
