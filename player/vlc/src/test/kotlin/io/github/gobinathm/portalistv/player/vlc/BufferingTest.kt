package io.github.gobinathm.portalistv.player.vlc

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.player.PlaybackState.Status
import org.junit.Test

class BufferingTest {
    @Test
    fun `seeking while paused stays paused, so Play resumes it`() {
        assertThat(Status.PAUSED.afterBuffering(0f)).isEqualTo(Status.PAUSED)
        assertThat(Status.PAUSED.afterBuffering(100f)).isEqualTo(Status.PAUSED)
    }

    @Test
    fun `a rebuffer while playing ends in playing`() {
        assertThat(Status.PLAYING.afterBuffering(40f)).isEqualTo(Status.BUFFERING)
        assertThat(Status.BUFFERING.afterBuffering(100f)).isEqualTo(Status.PLAYING)
    }
}
