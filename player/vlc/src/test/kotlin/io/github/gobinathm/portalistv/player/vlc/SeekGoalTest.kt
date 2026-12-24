package io.github.gobinathm.portalistv.player.vlc

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.player.vlc.SeekGoal.Outcome
import org.junit.Test

class SeekGoalTest {
    @Test
    fun `waits a moment, then sees a skip forward land at the start of a segment`() {
        val goal = SeekGoal(targetMs = 199_000, fromMs = 39_000, sentAtMs = 0)
        assertThat(goal.check(39_100, 100)).isEqualTo(Outcome.WAIT)
        assertThat(goal.check(194_000, 500)).isEqualTo(Outcome.LANDED)
    }

    @Test
    fun `opens the stream again when playback carried on as if nothing was asked`() {
        assertThat(SeekGoal(199_000, 39_000, 0).check(39_900, 900)).isEqualTo(Outcome.REOPEN)
        assertThat(SeekGoal(27_000, 57_000, 0).check(57_400, 900)).isEqualTo(Outcome.REOPEN)
    }

    @Test
    fun `sees a skip back land`() {
        assertThat(SeekGoal(27_000, 57_000, 0).check(24_000, 900)).isEqualTo(Outcome.LANDED)
    }

    @Test
    fun `asks again after opening, but not for ever`() {
        var goal = SeekGoal(199_000, 39_000, 0).again(0, 0)
        var retries = 0
        while (goal.check(500, 1_000) == Outcome.RETRY) {
            goal = goal.again(500, 0)
            retries++
        }
        assertThat(goal.check(500, 1_000)).isEqualTo(Outcome.GIVE_UP)
        assertThat(retries).isEqualTo(SeekGoal.MAX_RETRIES)
    }
}
