package io.github.gobinathm.portalistv.feature.home

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.VodCategory
import org.junit.Test

class VodRowStateTest {
    private val hindi = VodCategory("7", "Hindi", adult = false)
    private val loading = HomeUiState().vodLoading()

    private fun HomeUiState.ids() = vodCategories.map { it.id }

    @Test
    fun `the row starts with the tile that needs no portal, and the categories join behind it`() {
        assertThat(loading.ids()).containsExactly(ALL_CATEGORIES)
        assertThat(loading.vodLoaded(listOf(hindi)).ids()).isEqualTo(loading.ids() + "7")
    }

    @Test
    fun `the portal's own entry for everything isn't shown twice`() {
        val portal = listOf(VodCategory(ALL_CATEGORIES, "All", adult = false), hindi)
        assertThat(loading.vodLoaded(portal).ids()).isEqualTo(loading.ids() + "7")
    }

    @Test
    fun `a portal without on demand, or a failure, takes the row away`() {
        assertThat(loading.vodLoaded(emptyList()).ids()).isEmpty()
        assertThat(loading.vodUnavailable().ids()).isEmpty()
    }

    @Test
    fun `connecting again keeps the categories already there`() {
        val loaded = loading.vodLoaded(listOf(hindi))
        assertThat(loaded.vodLoading()).isEqualTo(loaded)
        assertThat(loaded.vodUnavailable()).isEqualTo(loaded)
    }
}
