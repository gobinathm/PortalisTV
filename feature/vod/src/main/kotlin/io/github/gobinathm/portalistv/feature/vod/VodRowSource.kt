package io.github.gobinathm.portalistv.feature.vod

/** A row of titles on the On Demand page: one of the portal's categories, or a special one. */
data class VodRowSource(
    /** Stable across visits, so the page can return to a row. */
    val id: String,
    val title: String,
    val categoryId: String,
    /** The language or theme the category belongs to, if it isn't on its own. */
    val groupKey: String? = null,
    /** What watching from this row is remembered as, so its language's rows come first next time. */
    val watchedId: String? = null,
)
