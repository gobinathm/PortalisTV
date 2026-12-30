package io.github.gobinathm.portalistv.feature.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BackPressTest {
    private var left = 0
    private val back = BackPress { left++ }

    @Test
    fun `one press leaves, once it is let go`() {
        assertThat(back.onBack(down = true)).isTrue()
        assertThat(left).isEqualTo(0)
        assertThat(back.onBack(down = false)).isTrue()
        assertThat(left).isEqualTo(1)
    }

    @Test
    fun `holding the button leaves only once`() {
        repeat(3) { back.onBack(down = true) }
        back.onBack(down = false)
        assertThat(left).isEqualTo(1)
    }

    @Test
    fun `the end of a press that closed something else does not leave`() {
        assertThat(back.onBack(down = false)).isFalse()
        assertThat(left).isEqualTo(0)
    }
}
