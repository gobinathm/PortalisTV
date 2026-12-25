@file:Suppress("TooManyFunctions") // One function per kind of row.

package io.github.gobinathm.portalistv.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.datastore.HomeRow
import io.github.gobinathm.portalistv.core.designsystem.component.PosterImageCard
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.mark
import io.github.gobinathm.portalistv.core.designsystem.component.markForName
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.CategoryNode
import io.github.gobinathm.portalistv.core.model.FAVORITES_CATEGORY
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.WatchProgress
import io.github.gobinathm.portalistv.core.model.groupCategories
import kotlinx.coroutines.delay

/** A short pause on a category before its channels load, so moving along the row doesn't load every one. */
private const val PREVIEW_DELAY_MS = 300L
private val ContinuePoster = DpSize(132.dp, 198.dp)
private const val REMOVED_ALPHA = 0.5f

/** A row's [id] and whether it is the first on the screen, for where [focus] goes. */
internal data class RowPlace(val id: String, val focus: HomeFocus, val isFirst: Boolean) {
    fun key(cardId: String): String = "$id/$cardId"
}

/** A row of live channels, such as the favorites chosen for Home or the recently watched ones. */
@Composable
internal fun ChannelsRow(
    row: HomeRow,
    title: String,
    channels: List<LiveChannel>,
    imageLoader: ImageLoader?,
    focus: HomeFocus,
    isFirst: Boolean,
    onPlay: (LiveChannel) -> Unit,
    onLongClick: (LiveChannel) -> Unit,
    isFavorite: (LiveChannel) -> Boolean = { false },
) {
    CardRow(row.name, title, channels, { it.id }, focus, isFirst) { channel, modifier, opening ->
        ChannelCard(
            channel,
            imageLoader,
            onClick = {
                opening()
                onPlay(channel)
            },
            onLongClick = { onLongClick(channel) },
            modifier = modifier,
            favorite = isFavorite(channel),
        )
    }
}

/**
 * Live TV categories, with Favorites after all channels when there are any; the one focused fills
 * the row below with its channels.
 */
@Composable
internal fun CategoriesRow(
    categories: List<LiveCategory>,
    hasFavorites: Boolean,
    actions: HomeActions,
    focus: HomeFocus,
    isFirst: Boolean,
    onFocused: (LiveCategory) -> Unit,
) {
    var focused by remember { mutableStateOf<LiveCategory?>(null) }
    LaunchedEffect(focused) {
        val category = focused ?: return@LaunchedEffect
        delay(PREVIEW_DELAY_MS)
        onFocused(category)
    }
    // One card per group (e.g. all the Tamil categories), so the row stays short.
    val nodes = remember(categories, hasFavorites) {
        val grouped = groupedWithAllFirst(categories) { it.title }
        if (hasFavorites) {
            grouped.take(1) + CategoryNode.Single(LiveCategory(FAVORITES_CATEGORY, "", adult = false)) + grouped.drop(1)
        } else {
            grouped
        }
    }
    val title = stringResource(R.string.home_row_live)
    val key: (CategoryNode<LiveCategory>) -> String = { it.key { category -> category.id } }
    CardRow(HomeRow.LIVE_TV.name, title, nodes, key, focus, isFirst) { node, modifier, opening ->
        val first = node.first()
        CategoryTile(
            label = if (node is CategoryNode.Group) node.title else categoryLabel(first),
            mark = if (node is CategoryNode.Group) markForName(node.title) else first.mark(),
            kind = TileKind.LIVE,
            onClick = {
                opening()
                actions.onOpenCategory(first)
            },
            modifier = modifier.onFocusChanged { if (it.isFocused) focused = first },
        )
    }
}

/** What can happen to a title in Continue watching: its hold-OK menu, and undoing its removal. */
internal class ContinueActions(
    val onHold: (WatchProgress) -> Unit,
    val onUndo: () -> Unit,
    /** The focus left the title just removed. */
    val onMovedOn: () -> Unit,
)

@Composable
internal fun ContinueWatchingRow(
    state: HomeUiState,
    imageLoader: ImageLoader?,
    actions: HomeActions,
    focus: HomeFocus,
    isFirst: Boolean,
    continueActions: ContinueActions,
) {
    val row = HomeRow.CONTINUE_WATCHING.name
    val title = stringResource(R.string.home_row_continue)
    val removedText = stringResource(R.string.home_continue_removed)
    CardRow(row, title, state.continueRow, { it.playback.itemId }, focus, isFirst) { progress, modifier, opening ->
        val removed = state.isRemoved(progress)
        PosterImageCard(
            title = progress.title,
            imageUrl = progress.posterUrl,
            imageLoader = imageLoader,
            onClick = {
                if (removed) {
                    continueActions.onUndo()
                } else {
                    opening()
                    actions.onResume(progress)
                }
            },
            onLongClick = { if (!removed) continueActions.onHold(progress) },
            modifier = if (removed) modifier.alpha(REMOVED_ALPHA).onFocusLost(continueActions.onMovedOn) else modifier,
            size = ContinuePoster,
            subtitle = if (removed) removedText else progress.subtitle,
            progress = progress.fraction.takeUnless { removed },
        )
    }
}

/** Calls [action] when the item had the focus and no longer does. */
@Composable
private fun Modifier.onFocusLost(action: () -> Unit): Modifier {
    var held by remember { mutableStateOf(false) }
    return onFocusChanged {
        if (held && !it.isFocused) action()
        held = it.isFocused
    }
}

/** On demand couldn't be loaded: says so where its categories would be. */
@Composable
internal fun VodFailedRow(retrying: Boolean, onRetry: () -> Unit) {
    Column(
        Modifier.padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text(stringResource(R.string.home_row_vod), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(if (retrying) R.string.home_vod_retrying else R.string.home_vod_failed),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.announced(),
        )
        OutlinedButton(onClick = onRetry, modifier = Modifier.tapToClick(onRetry)) {
            Text(stringResource(R.string.home_retry))
        }
    }
}

@Composable
internal fun VodCategoriesRow(
    categories: List<VodCategory>,
    myListCount: Int,
    actions: HomeActions,
    focus: HomeFocus,
    isFirst: Boolean,
) {
    // My list and Everything first, then the portal's categories grouped.
    val nodes = remember(categories) {
        val (pinned, portal) = categories.partition { it.id == MY_LIST_CATEGORY || it.id == ALL_CATEGORIES }
        pinned.map { CategoryNode.Single(it) } + groupCategories(portal) { it.title }
    }
    val title = stringResource(R.string.home_row_vod)
    val key: (CategoryNode<VodCategory>) -> String = { it.key { category -> category.id } }
    CardRow(HomeRow.ON_DEMAND.name, title, nodes, key, focus, isFirst) { node, modifier, opening ->
        val first = node.first()
        val label = when {
            node is CategoryNode.Group -> node.title
            first.id == ALL_CATEGORIES -> stringResource(R.string.home_vod_all)
            first.id == MY_LIST_CATEGORY && myListCount > 0 ->
                stringResource(R.string.home_my_list_count, stringResource(R.string.home_my_list), myListCount)
            first.id == MY_LIST_CATEGORY -> stringResource(R.string.home_my_list)
            else -> first.title
        }
        CategoryTile(
            label = label,
            mark = if (node is CategoryNode.Group) markForName(node.title) else first.mark(),
            kind = TileKind.ON_DEMAND,
            onClick = {
                opening()
                if (node is CategoryNode.Group) actions.onOpenVodGroup(node.key) else actions.onOpenVodCategory(first)
            },
            modifier = modifier,
        )
    }
}

/** The all-items entry first, then the portal's categories grouped by their first word. */
private fun <T> groupedWithAllFirst(categories: List<T>, title: (T) -> String): List<CategoryNode<T>> =
    categories.take(1).map { CategoryNode.Single(it) } + groupCategories(categories.drop(1), title)

/** The category a card opens: the item itself, or a group's first category. */
private fun <T> CategoryNode<T>.first(): T = when (this) {
    is CategoryNode.Single -> item
    is CategoryNode.Group -> children.first().item
}

private fun <T> CategoryNode<T>.key(id: (T) -> String): String = when (this) {
    is CategoryNode.Single -> id(item)
    is CategoryNode.Group -> "group:$key"
}

@Composable
internal fun PreviewRow(
    preview: CategoryPreview,
    imageLoader: ImageLoader?,
    actions: HomeActions,
    focus: HomeFocus,
    isFavorite: (LiveChannel) -> Boolean,
    onLongClick: (LiveChannel) -> Unit,
) {
    val title = categoryLabel(preview.category)
    CardRow("preview", title, preview.channels, { it.id }, focus, isFirst = false) { channel, modifier, opening ->
        ChannelCard(
            channel,
            imageLoader,
            onClick = {
                opening()
                actions.onPlayChannel(channel, preview.category.id)
            },
            onLongClick = { onLongClick(channel) },
            modifier = modifier,
            favorite = isFavorite(channel),
        )
    }
}

/**
 * A titled row of cards. [card] gets the modifier that places the focus, and what to call just before
 * opening something, so that coming back lands on the same card.
 */
@Composable
private fun <T> CardRow(
    row: String,
    title: String,
    items: List<T>,
    key: (T) -> String,
    focus: HomeFocus,
    isFirst: Boolean,
    card: @Composable (item: T, modifier: Modifier, opening: () -> Unit) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { listState.reveal(items.indexOfFirst { focus.returning.isReturning("$row/${key(it)}") }) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.screenHorizontal),
        )
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
                val id = "$row/${key(item)}"
                val modifier = if (isFirst && index == 0) Modifier.focusRequester(focus.first) else Modifier
                card(item, with(focus.returning) { modifier.returnsTo(id) }) { focus.returning.open(id) }
            }
        }
    }
}

@Composable
internal fun categoryLabel(category: LiveCategory): String = when (category.id) {
    ALL_CATEGORIES -> stringResource(R.string.home_all_channels)
    FAVORITES_CATEGORY -> stringResource(R.string.home_row_favorites)
    else -> category.title
}
