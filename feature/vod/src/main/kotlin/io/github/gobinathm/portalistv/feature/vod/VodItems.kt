package io.github.gobinathm.portalistv.feature.vod

import io.github.gobinathm.portalistv.core.model.VodItem
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Items seen in on-demand lists, so the detail page can show one without asking the portal again
 * (portals have no call for a single item). Kept in memory only.
 */
@Singleton
class VodItems @Inject constructor() {
    private val items = ConcurrentHashMap<String, VodItem>()

    private val rowIds = ConcurrentHashMap<String, String>()

    /** Keeps [list], and the On Demand row its titles belong to when the list was one row's. */
    fun remember(list: List<VodItem>, rowId: String? = null) = list.forEach { item ->
        items[item.id] = item
        if (rowId != null) rowIds[item.id] = rowId
    }

    /** The id of the row a title was seen in, such as its language's. */
    fun rowIdOf(itemId: String): String? = rowIds[itemId]

    operator fun get(id: String): VodItem? = items[id]
}
