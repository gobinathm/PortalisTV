package io.github.gobinathm.portalistv.feature.vod

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.Episode
import io.github.gobinathm.portalistv.core.model.VodPlayback
import io.github.gobinathm.portalistv.core.model.WatchProgress
import org.junit.Test

class UpNextTest {
    private val episodes = listOf(Episode("e1", 1, "One"), Episode("e2", 2, "Two"))

    @Test
    fun `a series not started begins with the first episode`() {
        assertThat(VodDetailUiState(episodes = episodes).upNext?.id).isEqualTo("e1")
    }

    @Test
    fun `after a finished episode comes the next one`() {
        assertThat(watched("e1", positionMs = 100).upNext?.id).isEqualTo("e2")
    }

    @Test
    fun `an unfinished episode is continued instead`() {
        assertThat(watched("e1", positionMs = 50).upNext).isNull()
    }

    @Test
    fun `another season starts from its first episode, and the last episode has none after it`() {
        assertThat(watched("other-season", positionMs = 100).upNext?.id).isEqualTo("e1")
        assertThat(watched("e2", positionMs = 100).upNext).isNull()
        assertThat(VodDetailUiState().upNext).isNull()
    }

    private fun watched(episodeId: String, positionMs: Long) = VodDetailUiState(
        episodes = episodes,
        progress = listOf(
            WatchProgress(VodPlayback("s", "1", episodeId), "S", null, null, true, positionMs, 100, 1),
        ),
    )
}
