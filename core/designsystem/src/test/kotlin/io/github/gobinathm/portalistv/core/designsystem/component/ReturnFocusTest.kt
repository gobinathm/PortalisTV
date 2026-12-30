package io.github.gobinathm.portalistv.core.designsystem.component

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReturnFocusTest {
    @Test
    fun `the item opened last is the one to come back to`() {
        val focus = ReturnFocus(openedItem = null) {}
        focus.open("a")
        focus.open("b")
        assertThat(focus.isReturning("a")).isFalse()
        assertThat(focus.isReturning("b")).isTrue()
    }

    @Test
    fun `opening an item saves it, so it survives leaving the screen`() {
        var saved: String? = null
        ReturnFocus(openedItem = null) { saved = it }.open("a")
        assertThat(ReturnFocus(openedItem = saved) {}.isReturning("a")).isTrue()
    }

    @Test
    fun `forgetting leaves nothing to come back to`() {
        var saved: String? = "a"
        val focus = ReturnFocus(openedItem = saved) { saved = it }
        focus.forget()
        assertThat(focus.isReturning("a")).isFalse()
        assertThat(saved).isNull()
    }
}
