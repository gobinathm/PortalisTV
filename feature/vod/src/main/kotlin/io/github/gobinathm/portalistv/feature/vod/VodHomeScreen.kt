package io.github.gobinathm.portalistv.feature.vod

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.ActionDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.designsystem.component.TextInputDialog
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.WatchProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Tall enough for a title, a line of facts and two lines of description, so the rows never move. */
private val DetailsHeight = 112.dp
private const val DESCRIPTION_LINES = 2

/** A short pause on a poster before its details show, so moving along a row stays smooth. */
private const val DETAILS_DELAY_MS = 150L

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

/** The On Demand page: details of the focused title above rows of posters. */
@Composable
fun VodHomeScreen(
    actions: VodHomeActions,
    modifier: Modifier = Modifier,
    viewModel: VodHomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    var focusedTitle by remember { mutableStateOf<TitleDetails?>(null) }
    var titleMenu by remember { mutableStateOf<VodItem?>(null) }
    var progressMenu by remember { mutableStateOf<WatchProgress?>(null) }
    val searchFocus = remember { FocusRequester() }
    Column(
        modifier
            .fillMaxSize()
            .backdrop(MaterialTheme.colorScheme)
            .padding(top = Spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        PageHeader(actions, searchFocus)
        DetailsPanel { focusedTitle }
        if (state.loading || state.failed) {
            PageMessage(state.failed, viewModel::retry)
        } else {
            val rowActions = VodRowActions(
                onOpen = actions.onOpen,
                onResume = actions.onResume,
                onSeeAll = actions.onSeeAll,
                onTitleMenu = { titleMenu = it },
                onProgressMenu = { progressMenu = it },
                onReached = viewModel::onRowReached,
                onRetry = viewModel::retryRow,
                onFocusTitle = { focusedTitle = it },
                detailsOf = viewModel::details,
            )
            Rows(state, imageLoader, rowActions, searchFocus)
        }
    }
    titleMenu?.let { item ->
        MyListMenu(item, onList = item.id in state.myListIds, viewModel::toggleMyList) { titleMenu = null }
    }
    progressMenu?.let { ProgressMenu(it, viewModel::removeFromContinueWatching) { progressMenu = null } }
}

/** The hold-OK menu of a title in Continue watching. */
@Composable
private fun ProgressMenu(progress: WatchProgress, onRemove: (WatchProgress) -> Unit, onClose: () -> Unit) {
    ActionDialog(
        title = progress.title,
        actions = listOf(ChoiceOption("remove", stringResource(R.string.vod_continue_remove))),
        onSelect = {
            onRemove(progress)
            onClose()
        },
        onDismiss = onClose,
    )
}

@Composable
private fun PageHeader(actions: VodHomeActions, searchFocus: FocusRequester) {
    var searching by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = Spacing.screenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        HeaderButton(stringResource(R.string.vod_search), Modifier.focusRequester(searchFocus)) { searching = true }
        HeaderButton(stringResource(R.string.vod_all_categories), onClick = actions.onAllCategories)
    }
    if (searching) {
        TextInputDialog(
            title = stringResource(R.string.vod_search),
            initial = "",
            hint = stringResource(R.string.vod_search_hint),
            onConfirm = {
                searching = false
                if (it.isNotBlank()) actions.onSearch(it.trim())
            },
            onDismiss = { searching = false },
        )
    }
}

@Composable
private fun HeaderButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.tapToClick(onClick)) { Text(text) }
}

/** The focused title's details. [title] is read here alone, so moving focus redraws only this panel. */
@Composable
private fun DetailsPanel(title: () -> TitleDetails?) {
    var shown by remember { mutableStateOf(title()) }
    LaunchedEffect(Unit) {
        snapshotFlow(title).collectLatest {
            delay(DETAILS_DELAY_MS)
            shown = it
        }
    }
    Column(
        Modifier.height(DetailsHeight).padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        val details = shown ?: return@Column
        Text(
            details.title,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (details.facts.isNotEmpty()) Muted(details.facts)
        details.description?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = DESCRIPTION_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PageMessage(failed: Boolean, onRetry: () -> Unit) {
    Column(
        Modifier.padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Hint(stringResource(if (failed) R.string.vod_failed else R.string.vod_loading))
        if (failed) {
            val focus = remember { FocusRequester() }
            Button(onClick = onRetry, modifier = Modifier.focusRequester(focus).tapToClick(onRetry)) {
                Text(stringResource(R.string.vod_retry))
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
    }
}

@Composable
private fun Rows(
    state: VodHomeUiState,
    imageLoader: ImageLoader?,
    actions: VodRowActions,
    searchFocus: FocusRequester,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.startIndex)
    val scope = rememberCoroutineScope()
    // The card focused last, kept while a title's page is open so Back returns to it.
    var lastCard by rememberSaveable { mutableStateOf<String?>(null) }
    var hasFocus by remember { mutableStateOf(false) }
    val focus = remember { CardFocus(lastCard, state.startRowId) { lastCard = it } }
    val onStartRow by remember(state.startRowId) { derivedStateOf { isInRow(lastCard, state.startRowId) } }

    // From further down, Back first goes to the top; from there, or the row the page opened at, it leaves.
    BackHandler(enabled = hasFocus && !onStartRow && listState.canScrollBackward) {
        searchFocus.requestFocus()
        scope.launch { listState.scrollToItem(0) }
    }
    val myList = remember(state.myList) {
        val source = VodRowSource(VodHomeViewModel.MY_LIST_ROW, "", MY_LIST_CATEGORY)
        VodRow(source, state.myList.take(VodHomeViewModel.ITEMS_PER_ROW))
    }
    if (state.rows.isEmpty() && state.continueWatching.isEmpty() && state.myList.isEmpty()) {
        Column(Modifier.padding(horizontal = Spacing.screenHorizontal)) { Hint(stringResource(R.string.vod_none)) }
        LaunchedEffect(Unit) { runCatching { searchFocus.requestFocus() } }
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().onFocusChanged { hasFocus = it.hasFocus },
        contentPadding = PaddingValues(bottom = Spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (state.continueWatching.isNotEmpty()) {
            item(key = CONTINUE_ROW) { ContinueRow(state.continueWatching, imageLoader, actions, focus) }
        }
        if (myList.items?.isNotEmpty() == true) {
            item(key = VodHomeViewModel.MY_LIST_ROW) { TitlesRow(myList, imageLoader, actions, focus) }
        }
        items(state.rows, key = { it.source.id }) { row -> TitlesRow(row, imageLoader, actions, focus) }
    }
    LaunchedEffect(Unit) {
        // The rows are laid out first; a card that isn't on screen can't take focus.
        withFrameNanos { }
        runCatching { focus.requester.requestFocus() }
        withFrameNanos { }
        // The card is gone, e.g. a movie finished and off Continue watching.
        if (!hasFocus) runCatching { searchFocus.requestFocus() }
    }
}
