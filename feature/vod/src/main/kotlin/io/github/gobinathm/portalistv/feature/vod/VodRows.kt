package io.github.gobinathm.portalistv.feature.vod

import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.CategoryNode
import io.github.gobinathm.portalistv.core.model.GroupChild
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.groupCategories

private val CategoryNode<VodCategory>.watchedId: String
    get() = when (this) {
        is CategoryNode.Single -> "cat:${item.id}"
        is CategoryNode.Group -> "group:$key"
    }

private fun CategoryNode<VodCategory>.toRows(): List<VodRowSource> = when (this) {
    is CategoryNode.Single -> listOf(item.toRow(groupKey = null, watchedId))
    is CategoryNode.Group -> children.map { it.item.toRow(key, watchedId) }
}

private fun VodCategory.toRow(groupKey: String?, watchedId: String) =
    VodRowSource(id = "cat:$id", title = title, categoryId = id, groupKey = groupKey, watchedId = watchedId)

private fun List<VodCategory>.fromPortal() = filter { it.id != ALL_CATEGORIES && it.id != MY_LIST_CATEGORY }

/**
 * A row for each of [categories], a language's together: first the languages in [recentIds] (watched
 * lately, most recent first), then the rest in the portal's order. Adult categories are left out;
 * they open from All categories, with the PIN.
 */
internal fun categoryRows(categories: List<VodCategory>, recentIds: List<String>): List<VodRowSource> =
    groupCategories(categories.fromPortal().filter { !it.adult }) { it.title }
        // The sort is stable, so languages not watched lately keep their order.
        .sortedBy { node -> recentIds.indexOf(node.watchedId).takeIf { it >= 0 } ?: Int.MAX_VALUE }
        .flatMap { it.toRows() }

/** The row of [categoryId], or null for adult and special categories. */
internal fun rowOf(categories: List<VodCategory>, categoryId: String): VodRowSource? =
    categoryRows(categories, emptyList()).firstOrNull { it.categoryId == categoryId }

private fun groupNode(categories: List<VodCategory>, groupKey: String): CategoryNode.Group<VodCategory>? =
    groupCategories(categories.fromPortal()) { it.title }
        .filterIsInstance<CategoryNode.Group<VodCategory>>()
        .firstOrNull { it.key == groupKey }

/** The categories of a group, adult ones included, with their names inside it. */
internal fun groupMembers(categories: List<VodCategory>, groupKey: String): List<GroupChild<VodCategory>> =
    groupNode(categories, groupKey)?.children.orEmpty()

/** A group's name as the portal writes it. */
internal fun groupTitle(categories: List<VodCategory>, groupKey: String): String? =
    groupNode(categories, groupKey)?.title
