package io.github.gobinathm.portalistv.core.datastore

/** The app's base colors. The design system maps these to its own palettes. */
enum class AppTheme { DARK, OLED_BLACK, DIM }

/** The one saturated color in the UI. */
enum class AccentColor { AZURE, CORAL, MINT, AMBER, ORCHID }

/**
 * The content rows on Home in their default order; they can be reordered and hidden. [FAVORITES] is My
 * list, channels and titles alike; it keeps the name it is stored under.
 */
enum class HomeRow { CONTINUE_WATCHING, ON_DEMAND, FAVORITES, RECENT_CHANNELS, LIVE_TV }

data class HomeRowSetting(val row: HomeRow, val visible: Boolean = true)

/** Every row once, in [rows]' order, with rows missing from it (e.g. added in an update) shown at the end. */
fun normalizedHomeRows(rows: List<HomeRowSetting>): List<HomeRowSetting> {
    val known = rows.distinctBy { it.row }
    return known + HomeRow.entries.filter { row -> known.none { it.row == row } }.map { HomeRowSetting(it) }
}

/** On demand used to come last by default. Puts it above the first row of channels, if it is below. */
internal fun List<HomeRowSetting>.withOnDemandAboveChannels(): List<HomeRowSetting> {
    val from = indexOfFirst { it.row == HomeRow.ON_DEMAND }
    val to = indexOfFirst { it.row in CHANNEL_ROWS }
    if (to < 0 || from < to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

private val CHANNEL_ROWS = setOf(HomeRow.FAVORITES, HomeRow.RECENT_CHANNELS, HomeRow.LIVE_TV)

/** Moves [row] one place up (-1) or down (+1); no change at either end. */
fun List<HomeRowSetting>.moved(row: HomeRow, step: Int): List<HomeRowSetting> {
    val index = indexOfFirst { it.row == row }
    val target = index + step
    if (index < 0 || target !in indices) return this
    return toMutableList().apply { add(target, removeAt(index)) }
}
