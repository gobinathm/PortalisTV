package io.github.gobinathm.portalistv.core.datastore

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeRowsTest {
    @Test
    fun `lists every row once, adding missing ones at the end`() {
        val stored = listOf(HomeRowSetting(HomeRow.ON_DEMAND), HomeRowSetting(HomeRow.ON_DEMAND, visible = false))
        val rows = normalizedHomeRows(stored)
        assertThat(rows.map { it.row }).containsExactly(
            HomeRow.ON_DEMAND,
            HomeRow.CONTINUE_WATCHING,
            HomeRow.FAVORITES,
            HomeRow.RECENT_CHANNELS,
            HomeRow.LIVE_TV,
        ).inOrder()
        assertThat(rows.first().visible).isTrue()
    }

    @Test
    fun `moves a row up and down, not past the ends`() {
        val rows = normalizedHomeRows(emptyList())
        assertThat(rows.moved(HomeRow.ON_DEMAND, -1).map { it.row }.take(2))
            .containsExactly(HomeRow.ON_DEMAND, HomeRow.CONTINUE_WATCHING).inOrder()
        assertThat(rows.moved(HomeRow.CONTINUE_WATCHING, -1)).isEqualTo(rows)
        assertThat(rows.moved(HomeRow.LIVE_TV, +1)).isEqualTo(rows)
    }

    @Test
    fun `an order saved before On demand moved up gets it above the channels, once`() {
        val old = listOf("CONTINUE_WATCHING", "FAVORITES", "RECENT_CHANNELS", "LIVE_TV", "ON_DEMAND")
        val updated = StoredSettings(homeRowOrder = old, hiddenHomeRows = setOf("FAVORITES")).toAppSettings()
        assertThat(updated.homeRows.map { it.row }).containsExactlyElementsIn(HomeRow.entries).inOrder()
        assertThat(updated.homeRows.filterNot { it.visible }.map { it.row }).containsExactly(HomeRow.FAVORITES)

        // Moving it back down afterwards sticks.
        val chosen = updated.toStored().copy(homeRowOrder = old).toAppSettings()
        assertThat(chosen.homeRows.map { it.row.name }).containsExactlyElementsIn(old).inOrder()
    }
}
