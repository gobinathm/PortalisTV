package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.SwitchRow
import io.github.gobinathm.portalistv.core.designsystem.component.TextInputDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ValueRow
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.Viewer
import io.github.gobinathm.portalistv.core.model.ViewerAvatar
import io.github.gobinathm.portalistv.feature.profiles.R
import io.github.gobinathm.portalistv.feature.profiles.component.ConfirmDialog

private val FormWidth = 760.dp
private val ChoiceSize = 56.dp

private enum class ViewerDialog { NAME, DELETE }

/** Adds or edits a person: name, picture, and whether they are a child. */
@Composable
fun ViewerEditorScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ViewerEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<ViewerDialog?>(null) }
    val save = remember { FocusRequester() }
    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    val draft = state.draft ?: return

    LazyColumn(
        modifier = modifier.fillMaxSize().backdrop(MaterialTheme.colorScheme),
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenVertical),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(Modifier.width(FormWidth), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Header(draft, state.canDelete, save, viewModel::save, onDelete = { dialog = ViewerDialog.DELETE })
                NameRow(
                    draft,
                    state.nameMissing,
                    onClick = { dialog = ViewerDialog.NAME },
                    // Up goes to Save, never to Delete beside it.
                    modifier = Modifier.focusProperties { up = save },
                )
                PictureRow(draft.avatar, onPick = { avatar -> viewModel.update { it.copy(avatar = avatar) } })
                SwitchRow(
                    label = stringResource(R.string.viewer_kids),
                    checked = draft.kids,
                    onCheckedChange = { kids -> viewModel.update { it.copy(kids = kids) } },
                    hint = kidsHint(state),
                )
            }
        }
    }
    when (dialog) {
        null -> Unit
        ViewerDialog.NAME -> TextInputDialog(
            title = stringResource(R.string.field_name),
            initial = draft.name,
            onConfirm = { name ->
                viewModel.update { it.copy(name = name) }
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        ViewerDialog.DELETE -> ConfirmDialog(
            message = stringResource(R.string.viewer_delete_confirm, draft.name),
            confirmLabel = stringResource(R.string.editor_delete),
            onConfirm = {
                dialog = null
                viewModel.delete()
            },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun kidsHint(state: ViewerEditorUiState): String {
    val rules = stringResource(if (state.hasPin) R.string.viewer_kids_hint else R.string.viewer_kids_hint_no_pin)
    return if (state.becomesKids) rules + " " + stringResource(R.string.viewer_kids_becomes) else rules
}

@Composable
private fun Header(
    draft: Viewer,
    canDelete: Boolean,
    saveFocus: FocusRequester,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Text(
        stringResource(if (draft.id == 0L) R.string.viewer_title_new else R.string.viewer_title_edit),
        style = MaterialTheme.typography.displayMedium,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Button(onClick = onSave, modifier = Modifier.focusRequester(saveFocus).tapToClick(onSave)) {
            Text(stringResource(R.string.editor_save))
        }
        if (canDelete) {
            OutlinedButton(onClick = onDelete, modifier = Modifier.tapToClick(onDelete)) {
                Text(stringResource(R.string.editor_delete))
            }
        }
    }
}

@Composable
private fun NameRow(draft: Viewer, missing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    ValueRow(
        label = stringResource(R.string.field_name),
        value = draft.name.ifEmpty { stringResource(R.string.editor_not_set) },
        error = if (missing) stringResource(R.string.error_name_required) else null,
        onClick = onClick,
        modifier = modifier.focusRequester(focus),
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun PictureRow(selected: ViewerAvatar, onPick: (ViewerAvatar) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        items(ViewerAvatar.entries) { avatar ->
            val pick = { onPick(avatar) }
            // The ring around the picture: accent when chosen, light while focused.
            Surface(
                onClick = pick,
                modifier = Modifier.tapToClick(pick),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(Radius.card + Spacing.xs)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = with(MaterialTheme.colorScheme) { if (avatar == selected) primary else surface },
                    focusedContainerColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) { ViewerPicture(avatar, ChoiceSize, Modifier.padding(Spacing.xs)) }
        }
    }
}
