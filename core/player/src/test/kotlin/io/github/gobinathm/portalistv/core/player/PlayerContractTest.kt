package io.github.gobinathm.portalistv.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerContractTest {
    @Test
    fun `every aspect mode has a distinct label`() {
        val labels = AspectMode.entries.map { it.labelRes() }
        assertThat(labels).containsNoDuplicates()
    }

    @Test
    fun `fixed zoom modes use the intended scale`() {
        assertThat(AspectMode.ZOOM_115.zoom).isWithin(0.001f).of(1.15f)
        assertThat(AspectMode.ZOOM_133.zoom).isWithin(0.001f).of(4f / 3f)
        assertThat(AspectMode.BEST_FIT.zoom).isEqualTo(1f)
    }
}
