package io.github.gobinathm.portalistv.feature.player

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.PlaybackState.Status
import org.junit.Test

class PlaybackProblemTest {
    private val tuned = PlayerUiState(resolving = false)

    @Test
    fun `a stream that fails is a problem`() {
        assertThat(playbackProblem(tuned, PlaybackState(status = Status.ERROR))).isEqualTo(PlaybackProblem.STREAM)
    }

    @Test
    fun `the last stream's error is over once another link is being asked for`() {
        val ui = PlayerUiState(resolving = true)
        assertThat(playbackProblem(ui, PlaybackState(status = Status.ERROR))).isNull()
    }

    @Test
    fun `a missing link is a problem whatever the player is doing`() {
        val ui = tuned.copy(linkFailed = true)
        assertThat(playbackProblem(ui, PlaybackState(status = Status.PLAYING))).isEqualTo(PlaybackProblem.LINK)
    }

    @Test
    fun `no app for the stream is a problem of its own`() {
        val ui = tuned.copy(noExternalPlayer = true)
        assertThat(playbackProblem(ui, PlaybackState())).isEqualTo(PlaybackProblem.NO_EXTERNAL_PLAYER)
    }

    @Test
    fun `playing and buffering are fine`() {
        assertThat(playbackProblem(tuned, PlaybackState(status = Status.PLAYING))).isNull()
        assertThat(playbackProblem(tuned, PlaybackState(status = Status.BUFFERING))).isNull()
    }

    @Test
    fun `trying again resumes, except a start-over that never started`() {
        assertThat(resumeOnRetry(startOver = false, started = false)).isTrue()
        assertThat(resumeOnRetry(startOver = true, started = true)).isTrue()
        assertThat(resumeOnRetry(startOver = true, started = false)).isFalse()
    }
}
