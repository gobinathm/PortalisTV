package io.github.gobinathm.portalistv.feature.vod

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.VodItem
import org.junit.Test

class PosterDetailsTest {
    private val labels = FactLabels(series = "Series", minutes = "%d min")

    @Test
    fun `an open poster shows the facts and the description`() {
        val details = item(description = "A story.", genres = "Drama", isSeries = true).posterDetails(labels)

        assertThat(details?.title).isEqualTo("Title")
        assertThat(details?.facts).isEqualTo("Series${FACT_GAP}2026${FACT_GAP}Drama")
        assertThat(details?.description).isEqualTo("A story.")
    }

    @Test
    fun `an episode being watched comes first in the facts`() {
        val details = item(description = "A story.").posterDetails(labels, episode = "S1 E2")

        assertThat(details?.facts).isEqualTo("S1 E2${FACT_GAP}2026")
    }

    @Test
    fun `a poster stays closed when there is no more to say`() {
        assertThat(item(description = null).posterDetails(labels)).isNull()
        assertThat(item(description = " ").posterDetails(labels)).isNull()
    }

    @Test
    fun `facts alone are enough to open`() {
        assertThat(item(genres = "Drama").posterDetails(labels)?.facts).isEqualTo("2026${FACT_GAP}Drama")
    }

    private fun item(description: String? = null, genres: String? = null, isSeries: Boolean = false) = VodItem(
        id = "1",
        title = "Title",
        description = description,
        posterUrl = null,
        year = "2026",
        rating = null,
        genres = genres,
        director = null,
        actors = null,
        durationMinutes = null,
        isSeries = isSeries,
        adult = false,
        playbackRef = null,
    )
}
