package io.github.gobinathm.portalistv.feature.home

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.gobinathm.portalistv.core.designsystem.component.ActionDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.designsystem.component.FavoriteAction
import io.github.gobinathm.portalistv.core.designsystem.component.FavoriteMenu
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.WatchProgress

private const val REMOVE = "remove"

/** What the hold-OK menu on Home is open for. */
internal sealed interface HomeMenu {
    data class Channel(val channel: LiveChannel) : HomeMenu
    data class Progress(val progress: WatchProgress) : HomeMenu
    data class Title(val item: VodItem) : HomeMenu
}

/** The hold-OK menu for a channel, a title on My list, or an entry of Continue Watching. */
@Composable
@Suppress("LongParameterList") // What each menu can do.
internal fun HomeMenus(
    state: HomeUiState,
    menu: HomeMenu,
    onFavoriteAction: (LiveChannel, FavoriteAction) -> Unit,
    onRemoveProgress: (WatchProgress) -> Unit,
    onRemoveTitle: (VodItem) -> Unit,
    onClose: () -> Unit,
) {
    when (menu) {
        is HomeMenu.Channel -> FavoriteMenu(
            channel = menu.channel,
            isFavorite = state.favorites.any { it.id == menu.channel.id },
            onAction = { action ->
                onFavoriteAction(menu.channel, action)
                onClose()
            },
            onDismiss = onClose,
        )
        is HomeMenu.Progress -> RemoveMenu(menu.progress.title, R.string.home_continue_remove, onClose) {
            onRemoveProgress(menu.progress)
        }
        is HomeMenu.Title -> RemoveMenu(menu.item.title, R.string.home_my_list_remove, onClose) {
            onRemoveTitle(menu.item)
        }
    }
}

@Composable
private fun RemoveMenu(title: String, @StringRes label: Int, onClose: () -> Unit, onRemove: () -> Unit) {
    ActionDialog(
        title = title,
        actions = listOf(ChoiceOption(REMOVE, stringResource(label))),
        onSelect = {
            onRemove()
            onClose()
        },
        onDismiss = onClose,
    )
}
