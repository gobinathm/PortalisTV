package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.gobinathm.portalistv.core.designsystem.R
import io.github.gobinathm.portalistv.core.model.LiveChannel

enum class FavoriteAction { ADD, REMOVE }

/** What can be done with [channel] from a hold of OK: add it to My list, or take it off. */
@Composable
fun FavoriteMenu(
    channel: LiveChannel,
    isFavorite: Boolean,
    onAction: (FavoriteAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val action = if (isFavorite) FavoriteAction.REMOVE else FavoriteAction.ADD
    ActionDialog(
        title = channel.name,
        actions = listOf(ChoiceOption(action.name, stringResource(action.labelRes()))),
        onSelect = { onAction(action) },
        onDismiss = onDismiss,
    )
}

private fun FavoriteAction.labelRes() = when (this) {
    FavoriteAction.ADD -> R.string.favorite_add
    FavoriteAction.REMOVE -> R.string.favorite_remove
}
