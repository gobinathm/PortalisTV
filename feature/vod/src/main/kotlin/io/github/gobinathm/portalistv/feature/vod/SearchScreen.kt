package io.github.gobinathm.portalistv.feature.vod

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.ChannelLogo
import io.github.gobinathm.portalistv.core.designsystem.component.PosterImageCard
import io.github.gobinathm.portalistv.core.designsystem.component.ReturnFocus
import io.github.gobinathm.portalistv.core.designsystem.component.TextInputDialog
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.rememberReturnFocus
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Focus
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodItem

private val ChannelCardSize = DpSize(208.dp, 136.dp)
private val LogoSize = DpSize(120.dp, 64.dp)
private val ResultPoster = DpSize(132.dp, 198.dp)

/**
 * Search over live channels and on-demand titles. The keyboard opens first; leaving it without having
 * searched calls [onExit]. It is part of on demand because a title's page shows items seen in its lists.
 */
@Composable
fun SearchScreen(
    onPlayChannel: (LiveChannel) -> Unit,
    onOpenTitle: (VodItem) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    // Nothing searched yet, also when Android restarted the app on this screen: ask.
    var asking by remember { mutableStateOf(state.query.isEmpty()) }
    val returning = rememberReturnFocus()
    val searchFocus = remember { FocusRequester() }
    val results = ResultActions(
        onPlayChannel = { channel ->
            returning.open(channel.returnId())
            viewModel.openChannel(channel) { onPlayChannel(channel) }
        },
        onOpenTitle = { item ->
            returning.open(item.returnId())
            onOpenTitle(item)
        },
        onTitlesShown = viewModel::onTitlesShown,
        onRetry = {
            // Try again goes away; the focus waits on the search button.
            runCatching { searchFocus.requestFocus() }
            viewModel.retry()
        },
    )
    Results(state, imageLoader, results, returning, searchFocus, onSearch = { asking = true }, modifier)
    LaunchedEffect(asking) {
        if (!asking && !returning.restore()) runCatching { searchFocus.requestFocus() }
    }
    if (asking) {
        val stop = { if (state.query.isEmpty()) onExit() else asking = false }
        TextInputDialog(
            title = stringResource(R.string.vod_search),
            initial = state.query,
            hint = stringResource(R.string.search_hint),
            onConfirm = { text ->
                if (text.isBlank()) {
                    stop()
                } else {
                    returning.forget()
                    asking = false
                    viewModel.search(text)
                }
            },
            onDismiss = stop,
        )
    }
}

/** What the results can do. */
private class ResultActions(
    val onPlayChannel: (LiveChannel) -> Unit,
    val onOpenTitle: (VodItem) -> Unit,
    val onTitlesShown: (Int) -> Unit,
    val onRetry: () -> Unit,
)

private fun LiveChannel.returnId() = "channel/$id"

private fun VodItem.returnId() = "title/$id"

@Composable
private fun Results(
    state: SearchUiState,
    imageLoader: ImageLoader?,
    actions: ResultActions,
    returning: ReturnFocus,
    searchFocus: FocusRequester,
    onSearch: () -> Unit,
    modifier: Modifier,
) {
    LazyColumn(
        modifier.fillMaxSize().backdrop(MaterialTheme.colorScheme),
        contentPadding = PaddingValues(vertical = Spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        item(key = "search") {
            OutlinedButton(
                onClick = onSearch,
                modifier = Modifier
                    .padding(horizontal = Spacing.screenHorizontal)
                    .focusRequester(searchFocus)
                    .tapToClick(onSearch),
            ) {
                val query = state.query.ifEmpty { null }
                Text(query?.let { stringResource(R.string.vod_search_for, it) } ?: stringResource(R.string.vod_search))
            }
        }
        if (state.query.isEmpty()) return@LazyColumn
        item(key = "channels") {
            Section(R.string.search_channels, state.channels, R.string.search_no_channels, actions.onRetry) {
                ChannelRow(state.channels.items, imageLoader, actions, returning)
            }
        }
        item(key = "titles") {
            Section(R.string.search_titles, state.titles, R.string.search_no_titles, actions.onRetry) {
                TitleRow(state.titles.items, imageLoader, actions, returning)
            }
        }
    }
}

/** A heading with the results under it, or with why there are none. */
@Composable
private fun <T> Section(
    @StringRes title: Int,
    section: SearchSection<T>,
    @StringRes none: Int,
    onRetry: () -> Unit,
    row: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        val inset = Modifier.padding(horizontal = Spacing.screenHorizontal)
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, modifier = inset)
        if (section.items.isNotEmpty()) {
            row()
            return@Column
        }
        val message = when {
            section.loading -> R.string.search_searching
            section.failed -> R.string.search_failed
            else -> none
        }
        Hint(stringResource(message), inset.announced())
        if (section.failed) {
            Button(onClick = onRetry, modifier = inset.tapToClick(onRetry)) { Text(stringResource(R.string.vod_retry)) }
        }
    }
}

@Composable
private fun ChannelRow(
    channels: List<LiveChannel>,
    imageLoader: ImageLoader?,
    actions: ResultActions,
    returning: ReturnFocus,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        items(channels, key = { it.id }) { channel ->
            val play = { actions.onPlayChannel(channel) }
            ChannelResult(channel, imageLoader, play, with(returning) { Modifier.returnsTo(channel.returnId()) })
        }
    }
}

@Composable
private fun TitleRow(
    titles: List<VodItem>,
    imageLoader: ImageLoader?,
    actions: ResultActions,
    returning: ReturnFocus,
) {
    val listState = rememberLazyListState()
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        items(titles, key = { it.id }) { item ->
            PosterImageCard(
                title = item.title,
                imageUrl = item.posterUrl,
                imageLoader = imageLoader,
                onClick = { actions.onOpenTitle(item) },
                modifier = with(returning) { Modifier.returnsTo(item.returnId()) },
                size = ResultPoster,
                subtitle = item.year,
            )
        }
    }
    // Again when a page arrives, as it may be too short to fill the screen.
    LaunchedEffect(listState, titles.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect(actions.onTitlesShown)
    }
}

/** A channel found: its logo with the number and name under it. */
@Composable
private fun ChannelResult(channel: LiveChannel, imageLoader: ImageLoader?, onClick: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.size(ChannelCardSize).tapToClick(onClick),
        shape = CardDefaults.shape(RoundedCornerShape(Radius.card)),
        scale = CardDefaults.scale(focusedScale = Focus.CARD_SCALE),
        border = CardDefaults.border(focusedBorder = Border.None),
        glow = CardDefaults.glow(
            focusedGlow = Glow(elevationColor = MaterialTheme.colorScheme.primary, elevation = 16.dp),
        ),
    ) {
        Column(
            Modifier.fillMaxSize().padding(Spacing.m),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterVertically),
        ) {
            ChannelLogo(channel.name, channel.logoUrl, imageLoader, size = LogoSize)
            Text(
                listOfNotNull(channel.number?.toString(), channel.name).joinToString("  "),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
