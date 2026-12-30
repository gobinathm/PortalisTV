package io.github.gobinathm.portalistv.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.PosterImageCard
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodItem

private sealed interface Saved {
    data class Channel(val channel: LiveChannel) : Saved
    data class Title(val item: VodItem) : Saved
}

/** Everything the viewer saved, in one row: channels first, then movies and series, all poster-sized. */
@Composable
internal fun MyListRow(
    state: HomeUiState,
    imageLoader: ImageLoader?,
    actions: HomeActions,
    focus: FocusRequester?,
    onMenu: (HomeMenu) -> Unit,
) {
    val saved = remember(state.favorites, state.savedTitles) {
        state.favorites.map { Saved.Channel(it) } + state.savedTitles.map { Saved.Title(it) }
    }
    CardRow(stringResource(R.string.home_my_list), saved, key = { it.key }) { index, entry ->
        val modifier = if (index == 0 && focus != null) Modifier.focusRequester(focus) else Modifier
        when (entry) {
            is Saved.Channel -> ChannelCard(
                entry.channel,
                imageLoader,
                onClick = { actions.onPlayFavorite(entry.channel) },
                onLongClick = { onMenu(HomeMenu.Channel(entry.channel)) },
                modifier = modifier,
                size = HomePoster,
            )
            is Saved.Title -> PosterImageCard(
                title = entry.item.title,
                imageUrl = entry.item.posterUrl,
                imageLoader = imageLoader,
                onClick = { actions.onOpenTitle(entry.item) },
                onLongClick = { onMenu(HomeMenu.Title(entry.item)) },
                modifier = modifier,
                size = HomePoster,
                subtitle = entry.item.year,
            )
        }
    }
}

/** Channels and titles may share an id on the portal. */
private val Saved.key: String
    get() = when (this) {
        is Saved.Channel -> "channel:${channel.id}"
        is Saved.Title -> "title:${item.id}"
    }
