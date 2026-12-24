package io.github.gobinathm.portalistv.feature.vod

import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.CategoryNode
import io.github.gobinathm.portalistv.core.model.GroupChild
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.groupCategories

private fun CategoryNode<VodCategory>.toRow(): VodRowSource = when (this) {
    is CategoryNode.Single -> VodRowSource("cat:${item.id}", item.title, listOf(item.id), groupKey = null)
    is CategoryNode.Group -> VodRowSource("group:$key", title, children.map { it.item.id }, key)
}

private fun List<VodCategory>.fromPortal() = filter { it.id != ALL_CATEGORIES && it.id != MY_LIST_CATEGORY }

/**
 * The rows for [categories]: those in [recentIds] (watched lately, most recent first), then the
 * rest in the portal's order. Adult categories are left out; they open from All categories, with the PIN.
 */
internal fun categoryRows(categories: List<VodCategory>, recentIds: List<String>): List<VodRowSource> {
    val rows = groupCategories(categories.fromPortal().filter { !it.adult }) { it.title }.map { it.toRow() }
    // The sort is stable, so rows not watched lately keep their order.
    return rows.sortedBy { row -> recentIds.indexOf(row.id).takeIf { it >= 0 } ?: Int.MAX_VALUE }
}

/** The id of the row [categoryId] shows in, or null for adult and special categories. */
internal fun rowIdOf(categories: List<VodCategory>, categoryId: String): String? =
    categoryRows(categories, emptyList()).firstOrNull { categoryId in it.categoryIds }?.id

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
