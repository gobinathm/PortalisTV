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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.PosterImageCard
import io.github.gobinathm.portalistv.core.designsystem.component.mark
import io.github.gobinathm.portalistv.core.designsystem.component.markForName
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

/** A row's [id] and whether it is the first on the screen, for where [focus] goes. */
internal data class RowPlace(val id: String, val focus: HomeFocus, val isFirst: Boolean) {
    fun key(cardId: String): String = "$id/$cardId"
}

/** A row of live channels, such as the favorites chosen for Home or the recently watched ones. */
@Composable
internal fun ChannelsRow(
    title: String,
    channels: List<LiveChannel>,
    imageLoader: ImageLoader?,
    place: RowPlace,
    onPlay: (LiveChannel) -> Unit,
    onLongClick: (LiveChannel) -> Unit,
) {
    CardRow(title, channels, place, key = { it.id }) { modifier, channel ->
        ChannelCard(
            channel,
            imageLoader,
            onClick = { onPlay(channel) },
            onLongClick = { onLongClick(channel) },
            modifier = modifier,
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
    place: RowPlace,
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
    CardRow(title, nodes, place, key = { it.key { category -> category.id } }) { modifier, node ->
        val first = node.first()
        CategoryTile(
            label = if (node is CategoryNode.Group) node.title else categoryLabel(first),
            mark = if (node is CategoryNode.Group) markForName(node.title) else first.mark(),
            kind = TileKind.LIVE,
            onClick = { actions.onOpenCategory(first) },
            modifier = modifier.onFocusChanged { if (it.isFocused) focused = first },
        )
    }
}

@Composable
internal fun ContinueWatchingRow(
    items: List<WatchProgress>,
    imageLoader: ImageLoader?,
    actions: HomeActions,
    place: RowPlace,
    onLongClick: (WatchProgress) -> Unit,
) {
    val title = stringResource(R.string.home_row_continue)
    CardRow(title, items, place, key = { it.playback.itemId }) { modifier, progress ->
        PosterImageCard(
            title = progress.title,
            imageUrl = progress.posterUrl,
            imageLoader = imageLoader,
            onClick = { actions.onResume(progress) },
            onLongClick = { onLongClick(progress) },
            modifier = modifier,
            size = ContinuePoster,
            subtitle = progress.subtitle,
            progress = progress.fraction,
        )
    }
}

@Composable
internal fun VodCategoriesRow(
    categories: List<VodCategory>,
    myListCount: Int,
    actions: HomeActions,
    place: RowPlace,
) {
    // My list and Everything first, then the portal's categories grouped.
    val nodes = remember(categories) {
        val (pinned, portal) = categories.partition { it.id == MY_LIST_CATEGORY || it.id == ALL_CATEGORIES }
        pinned.map { CategoryNode.Single(it) } + groupCategories(portal) { it.title }
    }
    val title = stringResource(R.string.home_row_vod)
    CardRow(title, nodes, place, key = { it.key { category -> category.id } }) { modifier, node ->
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
    place: RowPlace,
    onLongClick: (LiveChannel) -> Unit,
) {
    CardRow(categoryLabel(preview.category), preview.channels, place, key = { it.id }) { modifier, channel ->
        ChannelCard(
            channel,
            imageLoader,
            onClick = { actions.onPlayChannel(channel, preview.category.id) },
            onLongClick = { onLongClick(channel) },
            modifier = modifier,
        )
    }
}

@Composable
private fun <T> CardRow(
    title: String,
    items: List<T>,
    place: RowPlace,
    key: (T) -> String,
    card: @Composable (modifier: Modifier, item: T) -> Unit,
) {
    val listState = rememberLazyListState()
    // Watching something moves it to the front of its row, which may be scrolled further along.
    LaunchedEffect(items) {
        val index = items.indexOfFirst { place.key(key(it)) == place.focus.current }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.scrollToItem(index)
        }
    }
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
                card(Modifier.homeFocus(place.focus, place.key(key(item)), place.isFirst && index == 0), item)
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
