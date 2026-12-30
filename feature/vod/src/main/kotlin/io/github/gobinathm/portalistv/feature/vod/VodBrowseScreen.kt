package io.github.gobinathm.portalistv.feature.vod

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.data.PinResult
import io.github.gobinathm.portalistv.core.designsystem.component.CategoryRail
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.designsystem.component.PinDialog
import io.github.gobinathm.portalistv.core.designsystem.component.PosterImageCard
import io.github.gobinathm.portalistv.core.designsystem.component.TextInputDialog
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.groupOf
import io.github.gobinathm.portalistv.core.designsystem.component.mark
import io.github.gobinathm.portalistv.core.designsystem.component.pausedMessage
import io.github.gobinathm.portalistv.core.designsystem.component.railEntries
import io.github.gobinathm.portalistv.core.designsystem.component.rowsAhead
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.PortalisTheme
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.CategoryNode
import io.github.gobinathm.portalistv.core.model.MY_LIST_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.groupCategories
import io.github.gobinathm.portalistv.core.designsystem.R as DesignR

private val RailWidth = 260.dp

/** Lines posters up with the screen margin when there is no rail; the grid adds its own padding. */
private val GridStart = Spacing.screenHorizontal - Spacing.m
private val GridPoster = DpSize(132.dp, 198.dp)

/** Movies and series: a category rail and a poster grid. [onOpen] shows an item's details. */
@Composable
fun VodBrowseScreen(
    onOpen: (VodItem) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VodBrowseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    VodBrowseContent(
        state = state,
        imageLoader = imageLoader,
        onSelectCategory = { viewModel.selectCategory(it) },
        onFocusCategory = { viewModel.selectCategory(it, ask = false) },
        onScrolledTo = viewModel::onScrolledTo,
        onRetry = viewModel::retry,
        onOpen = onOpen,
        filterActions = FilterActions(onSearch = viewModel::search, onSelectYear = viewModel::selectYear),
        onToggleMyList = viewModel::toggleMyList,
        modifier = modifier,
    )
    if (state.pinFor != null) {
        val paused = pausedMessage()
        PinDialog(
            title = stringResource(DesignR.string.pin_enter),
            error = when (val result = state.pinResult) {
                PinResult.Wrong -> stringResource(DesignR.string.pin_wrong)
                is PinResult.Paused -> paused(result.seconds)
                else -> null
            },
            onSubmit = viewModel::submitPin,
            onDismiss = viewModel::cancelPin,
        )
    }
}

@Composable
private fun VodBrowseContent(
    state: VodBrowseUiState,
    imageLoader: ImageLoader?,
    onSelectCategory: (String) -> Unit,
    onFocusCategory: (String) -> Unit,
    onScrolledTo: (Int) -> Unit,
    onRetry: () -> Unit,
    onOpen: (VodItem) -> Unit,
    filterActions: FilterActions,
    onToggleMyList: (VodItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Hold OK on a poster offers to add it to My list or take it off.
    var menuFor by remember { mutableStateOf<VodItem?>(null) }
    // The title opened last, so coming back from its page returns to its poster.
    var openedId by rememberSaveable { mutableStateOf<String?>(null) }
    // Without a rail the posters take the first focus; with one, only when coming back to a poster.
    val posterFocus = remember { PosterFocus(openedId, pending = openedId != null || !state.showRail) }
    Row(
        modifier = modifier
            .fillMaxSize()
            .backdrop(MaterialTheme.colorScheme)
            .padding(vertical = Spacing.screenVertical),
    ) {
        if (state.showRail) {
            Rail(state, onSelectCategory, onFocusCategory, takeFocus = !posterFocus.pending)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = if (state.showRail) 0.dp else GridStart, end = Spacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            GridHeader(state, filterActions)
            if (state.members.isNotEmpty()) MemberChips(state, onSelectCategory)
            val message = state.message()
            if (message != null && state.items.isEmpty()) {
                Column(
                    Modifier.padding(horizontal = Spacing.m),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    Hint(stringResource(message), Modifier.announced())
                    if (state.failed) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.tapToClick(onRetry)
                        ) { Text(stringResource(R.string.vod_retry)) }
                    }
                }
            } else {
                val open = { item: VodItem ->
                    openedId = item.id
                    onOpen(item)
                }
                PosterGrid(state, imageLoader, posterFocus, onScrolledTo, open) { menuFor = it }
            }
        }
    }
    menuFor?.let { item ->
        MyListMenu(item, onList = item.id in state.myListIds, onToggleMyList) { menuFor = null }
    }
}

/** The poster that takes focus when the grid appears: [itemId], or the first; [pending] until it has. */
private class PosterFocus(val itemId: String?, var pending: Boolean) {
    val requester = FocusRequester()
}

@Composable
private fun Rail(
    state: VodBrowseUiState,
    onSelect: (String) -> Unit,
    onFocusCategory: (String) -> Unit,
    takeFocus: Boolean,
) {
    // My list and Everything stay on top; the portal's categories are grouped by their first word.
    val nodes = remember(state.categories) {
        val (all, portal) = state.categories.partition { it.id == ALL_CATEGORIES || it.id == MY_LIST_CATEGORY }
        all.map { CategoryNode.Single(it) } + groupCategories(portal) { it.title }
    }
    var expanded by remember(nodes) { mutableStateOf(groupOf(nodes, state.selectedCategoryId) { it.id }) }
    val everything = stringResource(R.string.vod_all)
    val myList = stringResource(R.string.vod_my_list)
    val label = remember(everything, myList) { labelsWith(everything, myList) }
    // Kept across page loads, which update the screen often; a new list would redraw the whole rail.
    val entries = remember(nodes, expanded, label) { railEntries(nodes, expanded, { it.id }, label, { it.mark() }) }
    CategoryRail(
        entries = entries,
        selectedId = state.selectedCategoryId,
        onSelect = onSelect,
        modifier = Modifier.width(RailWidth).fillMaxHeight(),
        onToggleGroup = { key -> expanded = if (expanded == key) null else key },
        onFocusSelect = onFocusCategory,
        takeFocus = remember { takeFocus },
    )
}

/** The categories of the language shown, to narrow it by; All is every one of them. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MemberChips(state: VodBrowseUiState, onSelect: (String) -> Unit) {
    val all = stringResource(R.string.vod_group_all)
    val chips = remember(state.members, all) {
        listOf(VodBrowseViewModel.WHOLE_GROUP to all) + state.members.map { it.item.id to it.label }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        items(chips, key = { it.first }) { (id, label) ->
            val select = { onSelect(id) }
            FilterChip(
                selected = id == state.selectedCategoryId,
                onClick = select,
                modifier = Modifier.tapToClick(select),
            ) { Text(label) }
        }
    }
}

/** What the grid area says instead of posters, if anything. */
private fun VodBrowseUiState.message(): Int? = when {
    failed -> R.string.vod_failed
    loadingCategories || (loadingItems && items.isEmpty()) -> R.string.vod_loading
    items.isEmpty() && pages.complete -> when {
        !filter.isEmpty -> R.string.vod_no_matches
        showingMyList -> R.string.vod_my_list_empty
        else -> R.string.vod_empty
    }
    else -> null
}

/** What the header's search and year buttons do. */
private class FilterActions(val onSearch: (String) -> Unit, val onSelectYear: (String?) -> Unit)

@Composable
private fun GridHeader(state: VodBrowseUiState, actions: FilterActions) {
    val category = state.categories.firstOrNull { it.id == state.selectedCategoryId }
    Row(
        Modifier.padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Column(Modifier.weight(1f)) {
            val searched = state.filter.search.takeIf { !state.showRail && state.groupTitle == null && it.isNotEmpty() }
            val title = searched?.let { stringResource(R.string.vod_results, it) }
                ?: state.groupTitle
                ?: category?.label().orEmpty()
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (state.pages.totalItems > 0) {
                Text(
                    pluralStringResource(R.plurals.vod_item_count, state.pages.totalItems, state.pages.totalItems),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FilterButtons(state, actions)
    }
}

/** Search (titles and, on most portals, actors), a year when the portal lists years, and Clear. */
@Composable
private fun FilterButtons(state: VodBrowseUiState, actions: FilterActions) {
    var searching by remember { mutableStateOf(false) }
    var pickingYear by remember { mutableStateOf(false) }
    val filter = state.filter
    val year = state.years.firstOrNull { it.id == filter.yearId }
    val searchFocus = remember { FocusRequester() }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        val search = { searching = true }
        OutlinedButton(onClick = search, modifier = Modifier.focusRequester(searchFocus).tapToClick(search)) {
            val label = filter.search.ifBlank { null }?.let { stringResource(R.string.vod_search_for, it) }
            Text(label ?: stringResource(R.string.vod_search))
        }
        if (state.years.isNotEmpty()) {
            val pickYear = { pickingYear = true }
            OutlinedButton(onClick = pickYear, modifier = Modifier.tapToClick(pickYear)) {
                Text(year?.title ?: stringResource(R.string.vod_any_year))
            }
        }
        if (!filter.isEmpty) {
            val clear = {
                // Clear goes away with the filter; keep focus in the header rather than losing it to the rail.
                searchFocus.requestFocus()
                actions.onSearch("")
                actions.onSelectYear(null)
            }
            OutlinedButton(onClick = clear, modifier = Modifier.tapToClick(clear)) {
                Text(stringResource(R.string.vod_clear_filter))
            }
        }
    }
    if (searching) {
        TextInputDialog(
            title = stringResource(R.string.vod_search),
            initial = filter.search,
            hint = stringResource(R.string.vod_search_hint),
            onConfirm = {
                searching = false
                actions.onSearch(it)
            },
            onDismiss = { searching = false },
        )
    }
    if (pickingYear) {
        ChoiceDialog(
            title = stringResource(R.string.vod_year),
            options = listOf(ChoiceOption(ANY_YEAR, stringResource(R.string.vod_any_year))) +
                state.years.map { ChoiceOption(it.id, it.title) },
            selectedKey = filter.yearId ?: ANY_YEAR,
            onSelect = {
                pickingYear = false
                actions.onSelectYear(it.takeUnless { key -> key == ANY_YEAR })
            },
            onDismiss = { pickingYear = false },
        )
    }
}

/** The year choice that lifts the filter; not a portal year id. */
private const val ANY_YEAR = "portalis:any-year"

/** Where the grid was. `LazyGridState.Saver` would bring it back without the rows prepared ahead. */
@OptIn(ExperimentalFoundationApi::class)
private val GridStateSaver = listSaver<LazyGridState, Int>(
    save = { listOf(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset) },
    restore = { (index, offset) -> LazyGridState(rowsAhead(), index, offset) },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterGrid(
    state: VodBrowseUiState,
    imageLoader: ImageLoader?,
    posterFocus: PosterFocus,
    onScrolledTo: (Int) -> Unit,
    onOpen: (VodItem) -> Unit,
    onLongClick: (VodItem) -> Unit,
) {
    // A new grid per category, so each starts at the top; the same one, where it was, after a title's page.
    val gridState = rememberSaveable(state.selectedCategoryId, saver = GridStateSaver) { LazyGridState(rowsAhead()) }
    val series = stringResource(R.string.vod_series)
    val focusId = posterFocus.itemId ?: state.items.firstOrNull()?.id
    LazyVerticalGrid(
        columns = GridCells.Adaptive(GridPoster.width),
        state = gridState,
        modifier = Modifier.focusGroup().focusRestorer(),
        contentPadding = PaddingValues(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        items(state.items, key = { it.id }) { item ->
            PosterImageCard(
                title = item.title,
                imageUrl = item.posterUrl,
                imageLoader = imageLoader,
                onClick = { onOpen(item) },
                onLongClick = { onLongClick(item) },
                modifier = if (item.id == focusId) Modifier.focusRequester(posterFocus.requester) else Modifier,
                size = GridPoster,
                subtitle = item.posterSubtitle(series),
            )
        }
    }
    LaunchedEffect(Unit) {
        if (!posterFocus.pending) return@LaunchedEffect
        posterFocus.pending = false
        withFrameNanos { }
        runCatching { posterFocus.requester.requestFocus() }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect(onScrolledTo)
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun VodBrowsePreview() {
    val items = (1..10).map {
        VodItem("$it", "Movie $it", null, null, "2024", null, null, null, null, 90, false, false, null)
    }
    PortalisTheme {
        VodBrowseContent(
            state = VodBrowseUiState(
                categories = listOf(VodCategory(ALL_CATEGORIES, "", false), VodCategory("1", "KIDS MOVIES", false)),
                selectedCategoryId = "1",
                pages = PagedItems<VodItem>("1").append(1, items, 1, items.size) { it.id },
                loadingCategories = false,
            ),
            imageLoader = null,
            onSelectCategory = {},
            onFocusCategory = {},
            onScrolledTo = {},
            onRetry = {},
            onOpen = {},
            filterActions = FilterActions(onSearch = {}, onSelectYear = {}),
            onToggleMyList = {},
        )
    }
}
