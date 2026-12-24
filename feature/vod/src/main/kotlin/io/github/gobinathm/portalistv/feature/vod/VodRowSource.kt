package io.github.gobinathm.portalistv.feature.vod

/** A row of titles on the On Demand page: a language or theme ([groupKey]), or a category on its own. */
data class VodRowSource(
    /** Stable across visits, so a row watched before can be found again. */
    val id: String,
    val title: String,
    val categoryIds: List<String>,
    val groupKey: String?,
)
