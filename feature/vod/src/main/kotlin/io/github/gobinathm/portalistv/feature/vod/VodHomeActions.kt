package io.github.gobinathm.portalistv.feature.vod

import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.WatchProgress

/** Where the On Demand page leads. */
class VodHomeActions(
    val onOpen: (VodItem) -> Unit,
    /** A movie or episode from Continue watching: play it from where it stopped. */
    val onResume: (WatchProgress) -> Unit,
    val onAllCategories: () -> Unit,
    val onSearch: (String) -> Unit,
    /** Everything in a row's category. */
    val onSeeAll: (VodRowSource) -> Unit,
)
