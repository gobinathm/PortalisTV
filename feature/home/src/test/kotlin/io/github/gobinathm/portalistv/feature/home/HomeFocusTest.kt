package io.github.gobinathm.portalistv.feature.home

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.designsystem.component.ReturnFocus
import org.junit.Test

class HomeFocusTest {
    private val focus = HomeFocus(ReturnFocus(openedItem = "RECENT_CHANNELS/1") {})

    @Test
    fun `rows that load later take the focus while nobody has pressed a key`() {
        assertThat(focus.mayMove).isTrue()
    }

    @Test
    fun `a key pressed on the rows keeps the focus where the user put it`() {
        focus.onKey(contentShown = true)
        assertThat(focus.mayMove).isFalse()
    }

    @Test
    fun `a key pressed while there is nothing to browse yet doesn't count`() {
        focus.onKey(contentShown = false)
        assertThat(focus.mayMove).isTrue()
    }

    @Test
    fun `trying again starts over, with no card to come back to`() {
        focus.onKey(contentShown = true)
        focus.startOver()
        assertThat(focus.mayMove).isTrue()
        assertThat(focus.returning.isReturning("RECENT_CHANNELS/1")).isFalse()
    }
}
