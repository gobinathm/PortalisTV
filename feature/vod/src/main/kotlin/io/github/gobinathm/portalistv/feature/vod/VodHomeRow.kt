package io.github.gobinathm.portalistv.feature.vod

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.PosterImageCard
import io.github.gobinathm.portalistv.core.designsystem.component.rememberPosterPanel
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.WatchProgress

internal const val CONTINUE_ROW = "continue"
private val RowPoster = DpSize(132.dp, 198.dp)

/** Card keys that aren't titles; titles use their portal id with a prefix. */
private const val STATUS_CARD = "status"
private const val SEE_ALL_CARD = "see-all"

/** What the rows' cards do. */
@Suppress("LongParameterList") // One callback per action.
internal class VodRowActions(
    val onOpen: (VodItem) -> Unit,
    val onResume: (WatchProgress) -> Unit,
    val onSeeAll: (VodRowSource) -> Unit,
    val onTitleMenu: (VodItem) -> Unit,
    val onProgressMenu: (WatchProgress) -> Unit,
    /** The row with this id is on screen or about to be. */
    val onReached: (String) -> Unit,
    val onRetry: (String) -> Unit,
    val detailsOf: (WatchProgress) -> VodItem?,
)

/**
 * Which card takes the first focus: the one focused before the page was left ([initial]), else the
 * first card shown, in [startRow] if given. [onFocused] keeps the current one for next time.
 */
internal class CardFocus(initial: String?, private val startRow: String? = null, val onFocused: (String) -> Unit) {
    val requester = FocusRequester()
    private var target = initial

    /** Whether this card takes the first focus. The first to ask does, if none was left. */
    fun isFirst(rowId: String, cardId: String): Boolean {
        val key = cardKey(rowId, cardId)
        if (target == null && (startRow == null || rowId == startRow)) target = key
        return key == target
    }

    /** Whether focus goes back to one of the cards [cardIds] in the row [rowId]. */
    fun returnsTo(rowId: String, cardIds: List<String>): Boolean = cardIds.any { cardKey(rowId, it) == target }
}

private fun cardKey(rowId: String, cardId: String) = "$rowId/$cardId"

/** Whether [card], as [CardFocus] keeps it, is in the row [rowId]. */
internal fun isInRow(card: String?, rowId: String?): Boolean =
    rowId != null && card?.startsWith(cardKey(rowId, "")) == true

private fun Modifier.cardFocus(focus: CardFocus, rowId: String, cardId: String): Modifier = this
    .then(if (focus.isFirst(rowId, cardId)) Modifier.focusRequester(focus.requester) else Modifier)
    .onFocusChanged { if (it.isFocused) focus.onFocused(cardKey(rowId, cardId)) }

/** The row's first card, where focus enters it. */
private fun Modifier.firstIn(row: FocusRequester, index: Int): Modifier =
    if (index == 0) focusRequester(row) else this

@Composable
internal fun ContinueRow(
    items: List<WatchProgress>,
    imageLoader: ImageLoader?,
    actions: VodRowActions,
    focus: CardFocus,
) {
    val labels = factLabels()
    val first = remember { FocusRequester() }
    val entry = if (focus.returnsTo(CONTINUE_ROW, items.map { it.playback.itemId })) focus.requester else first
    PosterRow(stringResource(R.string.vod_continue), entry) {
        itemsIndexed(items, key = { _, progress -> progress.playback.itemId }) { index, progress ->
            PosterImageCard(
                title = progress.title,
                imageUrl = progress.posterUrl,
                imageLoader = imageLoader,
                onClick = { actions.onResume(progress) },
                onLongClick = { actions.onProgressMenu(progress) },
                modifier = Modifier.cardFocus(focus, CONTINUE_ROW, progress.playback.itemId).firstIn(first, index),
                size = RowPoster,
                subtitle = progress.subtitle,
                progress = progress.fraction,
                panel = rememberPosterPanel {
                    actions.detailsOf(progress)?.posterDetails(labels, progress.subtitle)
                },
            )
        }
    }
}

/** A category's titles, ending in See all; one card says so while it loads or after it failed. */
@Composable
internal fun TitlesRow(row: VodRow, imageLoader: ImageLoader?, actions: VodRowActions, focus: CardFocus) {
    val rowId = row.source.id
    val items = row.items
    val firstTitle = remember { FocusRequester() }
    val loaded by rememberUpdatedState(items != null)
    // Focus was on the loading card when the titles replaced it: hand it to the first of them.
    var waiting by remember { mutableStateOf(false) }
    val title = when (rowId) {
        VodHomeViewModel.RECENT_ROW -> stringResource(R.string.vod_recent)
        VodHomeViewModel.MY_LIST_ROW -> stringResource(R.string.vod_my_list)
        else -> row.source.title
    }
    val returns = items != null && focus.returnsTo(rowId, items.map { it.id } + SEE_ALL_CARD)
    PosterRow(title, if (returns) focus.requester else firstTitle) {
        if (items == null) {
            item(key = STATUS_CARD) {
                val status = if (row.failed) R.string.vod_retry else R.string.vod_loading
                val card = Modifier.cardFocus(focus, rowId, STATUS_CARD).focusRequester(firstTitle).onFocusChanged {
                    if (it.isFocused) {
                        waiting = true
                    } else if (!loaded) {
                        waiting = false
                    }
                }
                TextCard(stringResource(status), card) { if (row.failed) actions.onRetry(rowId) }
            }
        } else {
            titles(rowId, items, imageLoader, actions, focus, firstTitle)
            item(key = SEE_ALL_CARD) {
                val card = Modifier.cardFocus(focus, rowId, SEE_ALL_CARD).firstIn(firstTitle, index = items.size)
                TextCard(stringResource(R.string.vod_see_all), card) { actions.onSeeAll(row.source) }
            }
        }
    }
    LaunchedEffect(rowId) { actions.onReached(rowId) }
    LaunchedEffect(items != null) {
        if (items != null && waiting) {
            waiting = false
            withFrameNanos { }
            runCatching { firstTitle.requestFocus() }
        }
    }
}

/** A card in a row that isn't a title. */
@Composable
private fun TextCard(text: String, modifier: Modifier, onClick: () -> Unit) {
    PosterImageCard(text, imageUrl = null, imageLoader = null, onClick = onClick, modifier = modifier, size = RowPoster)
}

@Suppress("LongParameterList") // The row's content and what its cards do.
private fun LazyListScope.titles(
    rowId: String,
    items: List<VodItem>,
    imageLoader: ImageLoader?,
    actions: VodRowActions,
    focus: CardFocus,
    firstTitle: FocusRequester,
) = itemsIndexed(items, key = { _, item -> "title:${item.id}" }) { index, item ->
    val labels = factLabels()
    PosterImageCard(
        title = item.title,
        imageUrl = item.posterUrl,
        imageLoader = imageLoader,
        onClick = { actions.onOpen(item) },
        onLongClick = { actions.onTitleMenu(item) },
        modifier = Modifier.cardFocus(focus, rowId, item.id).firstIn(firstTitle, index),
        size = RowPoster,
        subtitle = item.posterSubtitle(labels.series),
        panel = rememberPosterPanel { item.posterDetails(labels) },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterRow(title: String, entry: FocusRequester, cards: LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.screenHorizontal),
        )
        LazyRow(
            // Coming back to a row returns to the card left there; a new row starts at [entry], its first
            // card or the one the page was left at, not the one below an open poster's middle.
            modifier = Modifier.focusRestorer(entry),
            contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            content = cards,
        )
    }
}
