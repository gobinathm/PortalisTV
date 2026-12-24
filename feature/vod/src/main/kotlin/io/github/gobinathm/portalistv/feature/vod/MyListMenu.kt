package io.github.gobinathm.portalistv.feature.vod

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.gobinathm.portalistv.core.designsystem.component.ActionDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.model.VodItem

private const val MY_LIST_ACTION = "my-list"

/** The hold-OK menu of a poster: add it to My list, or take it off. */
@Composable
internal fun MyListMenu(item: VodItem, onList: Boolean, onToggle: (VodItem) -> Unit, onClose: () -> Unit) {
    ActionDialog(
        title = item.title,
        actions = listOf(
            ChoiceOption(
                MY_LIST_ACTION,
                stringResource(if (onList) R.string.vod_my_list_remove else R.string.vod_my_list_add),
            ),
        ),
        onSelect = {
            onToggle(item)
            onClose()
        },
        onDismiss = onClose,
    )
}
