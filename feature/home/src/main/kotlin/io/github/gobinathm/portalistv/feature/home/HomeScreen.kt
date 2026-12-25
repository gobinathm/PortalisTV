package io.github.gobinathm.portalistv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.datastore.HomeRow
import io.github.gobinathm.portalistv.core.designsystem.component.ActionDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.designsystem.component.FavoriteAction
import io.github.gobinathm.portalistv.core.designsystem.component.FavoriteMenu
import io.github.gobinathm.portalistv.core.designsystem.component.ReturnFocus
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.rememberReturnFocus
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.PortalisTheme
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.CategoryNode
import io.github.gobinathm.portalistv.core.model.LiveCategory
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.WatchProgress

private val StatusDotSize = 10.dp

/** What the home screen can ask the app to do. */
@Suppress("LongParameterList") // One callback per destination.
class HomeActions(
    val onOpenCategory: (LiveCategory) -> Unit,
    val onPlayFavorite: (LiveChannel) -> Unit,
    /** A channel from Recently watched: play it, zapping through the recent channels. */
    val onPlayRecent: (LiveChannel) -> Unit,
    /** A channel from the row under the categories: play it, zapping within [categoryId]. */
    val onPlayChannel: (channel: LiveChannel, categoryId: String) -> Unit,
    /** A movie or episode from Continue Watching: play it from where it stopped. */
    val onResume: (WatchProgress) -> Unit,
    /** The On Demand page ([ALL_CATEGORIES]), My list, or the page at the row holding this category. */
    val onOpenVodCategory: (VodCategory) -> Unit,
    /** A language or theme with adult categories only, by its group key: it has no row on the page. */
    val onOpenVodGroup: (groupKey: String) -> Unit,
    /** Looks for channels and titles by name. */
    val onSearch: () -> Unit,
    val onSwitchProfile: () -> Unit,
    val onSettings: () -> Unit,
    /** The profile's connection settings, for when they are why the portal can't be reached. */
    val onEditProfile: () -> Unit,
) {
    /** A language opens at its row, found by any category in it that isn't adult: those have no row. */
    internal fun openVod(node: CategoryNode<VodCategory>) = when (node) {
        is CategoryNode.Single -> onOpenVodCategory(node.item)
        is CategoryNode.Group -> {
            val shown = node.children.firstOrNull { !it.item.adult }
            if (shown == null) onOpenVodGroup(node.key) else onOpenVodCategory(shown.item)
        }
    }
}

/** The selected profile's home: favorite channels, then live TV categories. */
@Composable
fun HomeScreen(actions: HomeActions, modifier: Modifier = Modifier, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    // Coming back from the editor tries the connection again, with whatever was changed.
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.finishRemoval()
        if (editing) {
            editing = false
            viewModel.retry()
        }
    }
    LaunchedEffect(state.profileGone) { if (state.profileGone) actions.onSwitchProfile() }
    HomeContent(
        state,
        imageLoader,
        actions,
        onRetry = viewModel::retry,
        onEditProfile = {
            editing = true
            actions.onEditProfile()
        },
        onCategoryFocused = viewModel::previewCategory,
        onFavoriteAction = viewModel::onFavoriteAction,
        progressActions = ProgressActions(
            viewModel::removeFromContinueWatching,
            viewModel::undoRemove,
            viewModel::finishRemoval,
        ),
        onRetryOnDemand = viewModel::retryOnDemand,
        modifier = modifier,
    )
}

/** Taking a title off Continue watching, putting it back, and moving on from it. */
private class ProgressActions(
    val onRemove: (WatchProgress) -> Unit,
    val onUndo: () -> Unit,
    val onFinish: () -> Unit,
)

@Composable
private fun HomeContent(
    state: HomeUiState,
    imageLoader: ImageLoader?,
    actions: HomeActions,
    onRetry: () -> Unit,
    onEditProfile: () -> Unit,
    onCategoryFocused: (LiveCategory) -> Unit,
    onFavoriteAction: (LiveChannel, FavoriteAction) -> Unit,
    progressActions: ProgressActions,
    onRetryOnDemand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val returning = rememberReturnFocus()
    val focus = remember { HomeFocus(returning) }
    val listState = rememberLazyListState()
    val menus = remember { OpenMenus() }
    // The first focus goes to the first row that is shown and has something in it.
    val firstRow = state.rows.firstOrNull { row -> state.hasContent(row) }.takeIf { state.error == null }
    LazyColumn(
        state = listState,
        modifier = modifier
            .onPreviewKeyEvent { event ->
                val contentShown = firstRow != null || state.error != null
                if (event.type == KeyEventType.KeyDown) focus.onKey(contentShown)
                false
            }
            .fillMaxSize()
            .backdrop(MaterialTheme.colorScheme),
        contentPadding = PaddingValues(vertical = Spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        item(key = "header") { Header(state, actions, returning) }
        if (state.error != null) {
            item(key = "error") {
                ErrorPanel(state, focus.startingOver(onRetry), focus.startingOver(onEditProfile), focus.first)
            }
        }
        if (state.connecting && firstRow == null) item(key = "placeholder") { HomePlaceholder() }
        val rowActions = RowActions(
            onCategoryFocused,
            // As in Live TV: holding OK adds a channel at once, and opens the menu of a favorite.
            onHoldChannel = { channel ->
                if (state.isFavorite(channel)) {
                    menus.channel = channel
                } else {
                    onFavoriteAction(channel, FavoriteAction.ADD)
                }
            },
            ContinueActions({ menus.progress = it }, progressActions.onUndo, progressActions.onFinish),
            onRetryOnDemand = {
                // The button goes away once it works; its row's first card takes the focus then.
                focus.startOver()
                focus.returning.open("${HomeRow.ON_DEMAND.name}/$ALL_CATEGORIES")
                onRetryOnDemand()
            },
        )
        state.rows.filter { state.isShown(it) }.forEach { row ->
            homeRow(row, state, imageLoader, actions, focus, row == firstRow, rowActions)
        }
    }
    LaunchedEffect(state.error != null, firstRow, state.vodFailed) {
        focus.place(listState)
    }
    HomeMenus(state, menus, onFavoriteAction, progressActions.onRemove)
}

/** What the small menu opened by holding OK is for: a channel, a title in Continue watching, or neither. */
private class OpenMenus {
    var channel by mutableStateOf<LiveChannel?>(null)
    var progress by mutableStateOf<WatchProgress?>(null)

    fun close() {
        channel = null
        progress = null
    }
}

private fun HomeUiState.isFavorite(channel: LiveChannel): Boolean = favorites.any { it.id == channel.id }

/** What the rows do besides opening things. */
private class RowActions(
    val onCategoryFocused: (LiveCategory) -> Unit,
    val onHoldChannel: (LiveChannel) -> Unit,
    val continueWatching: ContinueActions,
    val onRetryOnDemand: () -> Unit,
)

/** One of Home's rows, as chosen in Settings. */
@Suppress("LongParameterList") // The row's content and what its cards can open.
private fun LazyListScope.homeRow(
    row: HomeRow,
    state: HomeUiState,
    imageLoader: ImageLoader?,
    actions: HomeActions,
    focus: HomeFocus,
    isFirst: Boolean,
    rowActions: RowActions,
) {
    when (row) {
        HomeRow.CONTINUE_WATCHING -> item(key = "continue") {
            ContinueWatchingRow(state, imageLoader, actions, focus, isFirst, rowActions.continueWatching)
        }
        HomeRow.FAVORITES -> item(key = "favorites") {
            ChannelsRow(
                row,
                stringResource(R.string.home_row_favorites),
                state.homeFavorites,
                imageLoader,
                focus,
                isFirst,
                onPlay = actions.onPlayFavorite,
                onLongClick = rowActions.onHoldChannel,
            )
        }
        HomeRow.RECENT_CHANNELS -> item(key = "recent") {
            ChannelsRow(
                row,
                stringResource(R.string.home_row_recent),
                state.recentChannels,
                imageLoader,
                focus,
                isFirst,
                onPlay = actions.onPlayRecent,
                onLongClick = rowActions.onHoldChannel,
                isFavorite = state::isFavorite,
            )
        }
        HomeRow.LIVE_TV -> {
            item(key = "categories") {
                val hasFavorites = state.favorites.isNotEmpty()
                CategoriesRow(state.categories, hasFavorites, actions, focus, isFirst, rowActions.onCategoryFocused)
            }
            // The focused category's channels stay right under the categories.
            state.preview?.takeIf { it.channels.isNotEmpty() }?.let { preview ->
                item(key = "preview") {
                    PreviewRow(preview, imageLoader, actions, focus, state::isFavorite, rowActions.onHoldChannel)
                }
            }
        }
        HomeRow.ON_DEMAND -> item(key = "vod") {
            if (state.vodCategories.isEmpty()) {
                VodFailedRow(state.vodRetrying, rowActions.onRetryOnDemand)
            } else {
                VodCategoriesRow(state.vodCategories, state.myListCount, actions, focus, isFirst)
            }
        }
    }
}

/** The hold-OK menu open, if any: for a channel, or for an entry of Continue Watching. */
@Composable
@Suppress("LongParameterList") // The menu targets and their callbacks.
private fun HomeMenus(
    state: HomeUiState,
    menus: OpenMenus,
    onFavoriteAction: (LiveChannel, FavoriteAction) -> Unit,
    onRemoveProgress: (WatchProgress) -> Unit,
) {
    val onClose = menus::close
    menus.channel?.let { channel ->
        FavoriteMenu(
            channel = channel,
            isFavorite = state.isFavorite(channel),
            onHome = state.homeFavorites.any { it.id == channel.id },
            onAction = { action ->
                onFavoriteAction(channel, action)
                onClose()
            },
            onDismiss = onClose,
        )
    }
    menus.progress?.let { progress ->
        ActionDialog(
            title = progress.title,
            actions = listOf(ChoiceOption(REMOVE, stringResource(R.string.home_continue_remove))),
            onSelect = {
                onRemoveProgress(progress)
                onClose()
            },
            onDismiss = onClose,
        )
    }
}

private const val REMOVE = "remove"

/** The header's buttons, among the things Home can come back to. */
private const val SETTINGS = "settings"
private const val SEARCH = "search"

@Composable
private fun Header(state: HomeUiState, actions: HomeActions, returning: ReturnFocus) {
    val openSettings = {
        returning.open(SETTINGS)
        actions.onSettings()
    }
    val openSearch = {
        returning.open(SEARCH)
        actions.onSearch()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screenHorizontal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(state.profileName, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            ConnectionStatus(state)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (state.error == null) {
                OutlinedButton(
                    onClick = openSearch,
                    modifier = with(returning) { Modifier.returnsTo(SEARCH) }.tapToClick(openSearch),
                ) {
                    Text(stringResource(R.string.home_search))
                }
            }
            OutlinedButton(onClick = actions.onSwitchProfile, modifier = Modifier.tapToClick(actions.onSwitchProfile)) {
                Text(stringResource(R.string.home_switch_profile))
            }
            OutlinedButton(
                onClick = openSettings,
                modifier = with(returning) { Modifier.returnsTo(SETTINGS) }.tapToClick(openSettings),
            ) {
                Text(stringResource(R.string.home_settings))
            }
        }
    }
}

/** A small dot and a word: quiet when all is well, so the page stays about the content. */
@Composable
private fun ConnectionStatus(state: HomeUiState) {
    val (color, text) = when {
        state.error != null -> MaterialTheme.colorScheme.error to stringResource(R.string.home_status_offline)
        state.connecting ->
            MaterialTheme.colorScheme.onSurfaceVariant to stringResource(R.string.home_status_connecting)
        else -> MaterialTheme.colorScheme.primary to stringResource(R.string.home_status_connected)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(Modifier.size(StatusDotSize).background(color, CircleShape))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.announced(),
        )
        if (state.notSecure) {
            Text(
                stringResource(R.string.home_not_secure),
                style = MaterialTheme.typography.bodyMedium,
                // Brighter than the status beside it, but not red: that's for things that failed.
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ErrorPanel(
    state: HomeUiState,
    onRetry: () -> Unit,
    onEditProfile: () -> Unit,
    retryFocus: FocusRequester,
) {
    val error = state.error ?: return
    Column(
        Modifier
            .padding(horizontal = Spacing.screenHorizontal)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Radius.card))
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text(
            stringResource(error.messageRes()),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.announced(),
        )
        state.portalMessage?.let {
            Text(
                stringResource(R.string.home_portal_says, it),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(retryFocus).tapToClick(onRetry)) {
                Text(stringResource(R.string.home_retry))
            }
            OutlinedButton(onClick = onEditProfile, modifier = Modifier.tapToClick(onEditProfile)) {
                Text(stringResource(R.string.home_edit_profile))
            }
        }
    }
}

private fun ConnectionError.messageRes() = when (this) {
    ConnectionError.INVALID_ADDRESS -> R.string.home_error_address
    ConnectionError.NOT_FOUND -> R.string.home_error_not_found
    ConnectionError.DEVICE_REFUSED -> R.string.home_error_refused
    ConnectionError.AUTHORIZATION -> R.string.home_error_authorization
    ConnectionError.BAD_RESPONSE -> R.string.home_error_bad_response
    ConnectionError.NO_NETWORK -> R.string.home_error_network
    ConnectionError.TIMEOUT -> R.string.home_error_timeout
    ConnectionError.TLS -> R.string.home_error_tls
    ConnectionError.UNKNOWN -> R.string.home_error_unknown
}

@Preview(device = "id:tv_1080p")
@Composable
private fun HomePreview() {
    PortalisTheme {
        HomeContent(
            HomeUiState(
                profileName = "Living room",
                connecting = false,
                categories = listOf(
                    LiveCategory(ALL_CATEGORIES, "", adult = false),
                    LiveCategory("1", "News", adult = false),
                    LiveCategory("2", "Kids", adult = false),
                    LiveCategory("3", "Tamil", adult = false),
                ),
                favorites = listOf(LiveChannel("1", "Test Pattern", 1, null, "1", adult = false, playbackRef = "")),
                homeFavorites = listOf(LiveChannel("1", "Test Pattern", 1, null, "1", adult = false, playbackRef = "")),
            ),
            imageLoader = null,
            actions = HomeActions({}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}),
            onRetry = {},
            onEditProfile = {},
            onCategoryFocused = {},
            onFavoriteAction = { _, _ -> },
            progressActions = ProgressActions({}, {}, {}),
            onRetryOnDemand = {},
        )
    }
}
