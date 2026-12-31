@file:Suppress("TooManyFunctions") // The page in parts, top to bottom.

package io.github.gobinathm.portalistv.feature.vod

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.ImageLoader
import coil3.compose.AsyncImage
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.rememberReturnFocus
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.Episode
import io.github.gobinathm.portalistv.core.model.Season
import io.github.gobinathm.portalistv.core.model.VodItem

private val PosterWidth = 180.dp
private val PosterHeight = 270.dp
private val EpisodeProgressHeight = 3.dp
private const val DESCRIPTION_LINES = 5
private const val EPISODE_PROGRESS_WIDTH = 0.4f

/** A movie's or series' page. [onPlay] starts a movie or an episode. */
@Composable
fun VodDetailScreen(
    onPlay: (VodPlayRequest) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VodDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    val item = state.item
    Box(modifier.fillMaxSize().backdrop(MaterialTheme.colorScheme)) {
        if (item == null) {
            if (state.notFound) {
                Text(
                    stringResource(R.string.vod_not_found),
                    modifier = Modifier.align(Alignment.Center).padding(Spacing.screenHorizontal),
                )
            }
        } else {
            val play = { request: VodPlayRequest ->
                viewModel.onPlay()
                onPlay(request)
            }
            val actions = DetailActions(play, viewModel::selectSeason, viewModel::retry, viewModel::toggleMyList)
            DetailContent(item, state, imageLoader, actions)
        }
    }
}

/** What the detail page's buttons do. */
private class DetailActions(
    val onPlay: (VodPlayRequest) -> Unit,
    val onSelectSeason: (Season) -> Unit,
    val onRetry: () -> Unit,
    val onToggleMyList: () -> Unit,
)

@Composable
private fun DetailContent(item: VodItem, state: VodDetailUiState, imageLoader: ImageLoader?, actions: DetailActions) {
    val returning = rememberReturnFocus()
    val mainFocus = remember { FocusRequester() }
    // The main button takes the focus as it appears, but only until the user has moved.
    var moved by remember { mutableStateOf(returning.pending) }
    LaunchedEffect(Unit) { if (returning.pending && !returning.restore()) mainFocus.requestFocusSafely() }
    val onRetry = {
        // Try again goes away; the focus waits on the main button.
        moved = false
        runCatching { mainFocus.requestFocus() }
        actions.onRetry()
    }
    LazyColumn(
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) moved = true
            false
        },
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        item(key = "header") {
            val play = { request: VodPlayRequest ->
                returning.forget()
                actions.onPlay(request)
            }
            Header(item, state, imageLoader, actions, play, MainFocus(mainFocus, mayMove = { !moved }))
        }
        if (item.isSeries) {
            item(key = "seasons") { SeasonTabs(state, actions.onSelectSeason) }
            val season = state.selectedSeason
            when {
                state.failed -> item(key = "failed") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Hint(stringResource(R.string.vod_episodes_failed), Modifier.announced())
                        Button(onClick = onRetry, modifier = Modifier.tapToClick(onRetry)) {
                            Text(stringResource(R.string.vod_retry))
                        }
                    }
                }
                state.loadingSeasons -> item(key = "loading") { Hint(stringResource(R.string.vod_seasons_loading)) }
                state.loadingEpisodes -> item(key = "loading") { Hint(stringResource(R.string.vod_episodes_loading)) }
                season == null || state.episodes.isEmpty() ->
                    item(key = "none") { Hint(stringResource(R.string.vod_no_episodes)) }
                else -> items(state.episodes, key = { it.id }) { episode ->
                    val label = episodeLabel(season, episode)
                    val modifier = with(returning) { Modifier.returnsTo(episode.id) }
                    EpisodeRow(episode, state.progressOf(episode)?.fraction, modifier) {
                        returning.open(episode.id)
                        actions.onPlay(VodPlayRequest.episode(item, season, episode, label))
                    }
                }
            }
        }
    }
}

/** The page's main button: Play, Continue or, without either, My list. */
private class MainFocus(val requester: FocusRequester, val mayMove: () -> Boolean)

private suspend fun FocusRequester.requestFocusSafely() {
    // A button that just appeared is laid out a frame later; focusing it before that fails.
    withFrameNanos { }
    runCatching { requestFocus() }
}

@Composable
private fun Header(
    item: VodItem,
    state: VodDetailUiState,
    imageLoader: ImageLoader?,
    actions: DetailActions,
    onPlay: (VodPlayRequest) -> Unit,
    mainFocus: MainFocus,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        Box(
            Modifier
                .size(PosterWidth, PosterHeight)
                .clip(RoundedCornerShape(Radius.card))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (item.posterUrl != null && imageLoader != null) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = null,
                    imageLoader = imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(item.title, style = MaterialTheme.typography.displaySmall, maxLines = 2)
            MetaLine(item)
            item.description?.let {
                Text(it, maxLines = DESCRIPTION_LINES, overflow = TextOverflow.Ellipsis)
            }
            item.director?.let { Muted(stringResource(R.string.vod_director, it)) }
            item.actors?.let { Muted(stringResource(R.string.vod_cast, it)) }
            PlayButtons(item, state, onPlay, actions.onToggleMyList, mainFocus, Modifier.padding(top = Spacing.s))
        }
    }
}

@Composable
private fun MetaLine(item: VodItem) {
    val parts = listOfNotNull(
        item.year,
        item.rating?.let { "★ $it" },
        item.durationMinutes?.let { stringResource(R.string.vod_minutes, it) },
        item.genres,
    )
    if (parts.isNotEmpty()) Muted(parts.joinToString("  ·  "))
}

@Composable
private fun PlayButtons(
    item: VodItem,
    state: VodDetailUiState,
    onPlay: (VodPlayRequest) -> Unit,
    onToggleMyList: () -> Unit,
    mainFocus: MainFocus,
    modifier: Modifier,
) {
    val focus = mainFocus.requester
    val seriesButton = if (item.isSeries) seriesButton(item, state) else null
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (seriesButton != null) {
            val (label, request) = seriesButton
            val play = { onPlay(request) }
            // The label has the episode's name: shortened if long, and not growing over the next button.
            Button(
                onClick = play,
                scale = ButtonDefaults.scale(focusedScale = 1f),
                modifier = Modifier.weight(1f, fill = false).focusRequester(focus).tapToClick(play),
            ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else if (!item.isSeries) {
            val progress = state.movieProgress?.takeIf { !it.finished && it.positionMs > 0 }
            val play = { onPlay(VodPlayRequest.movie(item)) }
            Button(onClick = play, modifier = Modifier.focusRequester(focus).tapToClick(play)) {
                Text(
                    progress?.let { stringResource(R.string.vod_resume, formatTime(it.positionMs)) }
                        ?: stringResource(R.string.vod_play),
                )
            }
            if (progress != null) {
                val startOver = { onPlay(VodPlayRequest.movie(item, startOver = true)) }
                OutlinedButton(onClick = startOver, modifier = Modifier.tapToClick(startOver)) {
                    Text(stringResource(R.string.vod_start_over))
                }
            }
        }
        // A series still loading, or watched to its end, has nothing to play here.
        val myListFocus = if (item.isSeries && seriesButton == null) Modifier.focusRequester(focus) else Modifier
        OutlinedButton(onClick = onToggleMyList, modifier = myListFocus.tapToClick(onToggleMyList)) {
            Text(
                stringResource(
                    if (state.onMyList) R.string.vod_my_list_button_remove else R.string.vod_my_list_button_add,
                ),
            )
        }
    }
    LaunchedEffect(seriesButton != null) { if (mainFocus.mayMove()) focus.requestFocusSafely() }
}

/** What a series' main button says and plays: the episode to carry on with, or the next one to watch. */
@Composable
private fun seriesButton(item: VodItem, state: VodDetailUiState): Pair<String, VodPlayRequest>? {
    val last = state.lastEpisode?.takeIf { !it.finished }
    val season = state.selectedSeason
    val next = state.upNext
    return when {
        last != null -> stringResource(R.string.vod_continue_episode, last.subtitle.orEmpty()) to
            VodPlayRequest(item, last.playback, last.subtitle, startOver = false)
        next != null && season != null -> {
            val label = episodeLabel(season, next)
            stringResource(R.string.vod_play_episode, label) to VodPlayRequest.episode(item, season, next, label)
        }
        else -> null
    }
}

@Composable
private fun SeasonTabs(state: VodDetailUiState, onSelect: (Season) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        items(state.seasons, key = { it.id }) { season ->
            val label = season.number?.let { "S$it" } ?: season.title
            val select = { onSelect(season) }
            if (season.id == state.selectedSeasonId) {
                Button(onClick = select, modifier = Modifier.tapToClick(select)) { Text(label) }
            } else {
                OutlinedButton(onClick = select, modifier = Modifier.tapToClick(select)) { Text(label) }
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: Episode, progress: Float?, modifier: Modifier, onClick: () -> Unit) {
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.tapToClick(onClick),
        headlineContent = {
            Text(
                listOfNotNull(episode.number?.let { "E$it" }, episode.title).joinToString("   "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = progress?.let {
            {
                Box(
                    Modifier
                        .fillMaxWidth(EPISODE_PROGRESS_WIDTH)
                        .height(EpisodeProgressHeight)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
                ) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(it).background(MaterialTheme.colorScheme.primary))
                }
            }
        },
    )
}

@Composable
private fun episodeLabel(season: Season, episode: Episode): String {
    val seasonNumber = season.number
    val episodeNumber = episode.number
    return if (seasonNumber != null && episodeNumber != null) {
        stringResource(R.string.vod_episode_label, seasonNumber, episodeNumber, episode.title)
    } else {
        episode.title
    }
}
