package io.github.gobinathm.portalistv.feature.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerLayersTest {
    private val layers = PlayerLayers().apply { hideControls() }

    @Test
    fun `the press that shows the controls does nothing else, even held`() {
        assertThat(layers.onOk(down = true)).isTrue()
        assertThat(layers.overlayVisible).isTrue()
        assertThat(layers.onOk(down = true)).isTrue()
        assertThat(layers.onOk(down = false)).isTrue()
    }

    @Test
    fun `the next press reaches the focused control`() {
        layers.onOk(down = true)
        layers.onOk(down = false)
        assertThat(layers.onOk(down = true)).isFalse()
        assertThat(layers.onOk(down = false)).isFalse()
    }
}
