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

    private val watchedIds = ConcurrentHashMap<String, String>()

    /** Keeps [list], and what watching its titles is remembered as ([VodRowSource.watchedId]), if known. */
    fun remember(list: List<VodItem>, watchedId: String? = null) = list.forEach { item ->
        items[item.id] = item
        if (watchedId != null) watchedIds[item.id] = watchedId
    }

    /** What watching a title is remembered as, such as its language. */
    fun watchedIdOf(itemId: String): String? = watchedIds[itemId]

    operator fun get(id: String): VodItem? = items[id]
}
