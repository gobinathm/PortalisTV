package io.github.gobinathm.portalistv.feature.home

import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory

/**
 * The On demand row while connecting and until the portal's categories load: the tiles that don't
 * need them, so the row is in its place from the start and Down doesn't skip it. Categories already there stay.
 */
internal fun HomeUiState.vodLoading(): HomeUiState =
    if (vodCategories.isEmpty()) copy(vodCategories = vodRow(emptyList())) else this

/** The row with the [portal]'s categories, or no row when it has none. */
internal fun HomeUiState.vodLoaded(portal: List<VodCategory>): HomeUiState =
    if (portal.isEmpty()) vodUnavailable() else copy(vodCategories = vodRow(portal))

/** Takes back the row [vodLoading] made; one filled by an earlier connection stays. */
internal fun HomeUiState.vodUnavailable(): HomeUiState =
    if (vodCategories == vodRow(emptyList())) copy(vodCategories = emptyList()) else this

private fun vodRow(portal: List<VodCategory>): List<VodCategory> {
    val myList = VodCategory(MY_LIST_CATEGORY, "", adult = false)
    val all = portal.firstOrNull { it.id == ALL_CATEGORIES } ?: VodCategory(ALL_CATEGORIES, "", adult = false)
    return listOf(myList, all) + portal.filter { it.id != ALL_CATEGORIES }
}
