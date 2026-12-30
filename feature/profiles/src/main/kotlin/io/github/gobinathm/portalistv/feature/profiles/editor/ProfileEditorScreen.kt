package io.github.gobinathm.portalistv.feature.profiles.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.ActionDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ActionRow
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.designsystem.component.TextInputDialog
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.feature.profiles.R
import io.github.gobinathm.portalistv.feature.profiles.component.ConfirmDialog
import kotlinx.coroutines.launch

/** The form is a single column of rows, sized for reading from a couch. */
private val FormWidth = 760.dp

private const val SAVE = "save"
private const val KEEP_EDITING = "keep"
private const val DISCARD = "discard"

internal sealed interface EditorDialog {
    data class TextInput(
        val title: String,
        val initial: String,
        val onConfirm: (String) -> Unit,
        val secret: Boolean = false,
        val keyboardType: KeyboardType = KeyboardType.Text,
        val hint: String? = null,
    ) : EditorDialog

    data class Choice(
        val title: String,
        val options: List<ChoiceOption>,
        val selectedKey: String?,
        val onSelect: (String) -> Unit,
    ) : EditorDialog

    data object ConfirmDelete : EditorDialog

    /** Leaving with changes that aren't saved. */
    data object Unsaved : EditorDialog
}

/** Edits a profile, or creates one: [onCreated] gets a new profile's id, [onDone] is any other way out. */
@Composable
fun ProfileEditorScreen(
    onDone: () -> Unit,
    onCreated: (profileId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<EditorDialog?>(null) }
    val firstField = remember { FocusRequester() }

    LaunchedEffect(state.finished) {
        if (state.finished) state.createdId?.let(onCreated) ?: onDone()
    }
    val draft = state.draft ?: return

    val urlTitle = stringResource(R.string.field_portal_url)
    val editUrl = { text: String ->
        dialog = EditorDialog.TextInput(urlTitle, text, viewModel::setPortalUrl, keyboardType = KeyboardType.Uri)
    }
    val editor = EditorController(
        draft = draft,
        catalog = viewModel.catalog,
        errors = if (state.showErrors) state.errors else emptySet(),
        macMadeUp = state.macMadeUp,
        viewModel = viewModel,
        open = { dialog = it },
        editUrl = editUrl,
    )
    val listState = rememberLazyListState()
    EditorForm(state, editor, listState, firstField, modifier)
    LaunchedEffect(Unit) { firstField.requestFocus() }

    BackHandler(enabled = state.hasUnsavedChanges) { dialog = EditorDialog.Unsaved }
    val scope = rememberCoroutineScope()
    EditorDialogHost(
        dialog = dialog,
        onDelete = viewModel::delete,
        onSave = {
            viewModel.save()
            // If something is missing the form stays open: show it from the top, where that is.
            scope.launch { listState.scrollToItem(0) }
        },
        onDiscard = onDone,
        onDismiss = { dialog = null },
    )
    InsecureUrlDialog(state.insecureUrl, onAllow = viewModel::allowInsecureUrl) { url ->
        // Back to the field with the text kept, to correct it.
        viewModel.declineInsecureUrl()
        editUrl(url)
    }
}

/** The essentials and Save first; everything else stays folded away under them. */
@Composable
private fun EditorForm(
    state: EditorUiState,
    editor: EditorController,
    listState: LazyListState,
    firstField: FocusRequester,
    modifier: Modifier = Modifier,
) {
    // Closed to begin with, but never hiding a field that keeps the profile from being saved.
    var advanced by rememberSaveable { mutableStateOf(false) }
    val advancedNeeded = editor.errors.anyAdvanced()
    LaunchedEffect(advancedNeeded) { if (advancedNeeded) advanced = true }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .backdrop(MaterialTheme.colorScheme),
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenVertical),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "title") {
            Text(
                stringResource(if (state.isNew) R.string.editor_title_new else R.string.editor_title_edit),
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.width(FormWidth).padding(bottom = Spacing.m),
            )
        }
        item(key = "essentials") { EssentialsSection(editor, firstField, Modifier.width(FormWidth)) }
        item(key = "actions") {
            EditorActions(
                state,
                onSave = editor.viewModel::save,
                onDelete = { editor.open(EditorDialog.ConfirmDelete) },
            )
        }
        item(key = "advanced") {
            ActionRow(
                stringResource(if (advanced) R.string.editor_advanced_hide else R.string.editor_advanced_show),
                onClick = { advanced = !advanced },
                modifier = Modifier.width(FormWidth),
                hint = stringResource(R.string.editor_advanced_hint),
            )
        }
        if (advanced) advancedSections(editor, Modifier.width(FormWidth))
    }
}

@Composable
private fun InsecureUrlDialog(url: String?, onAllow: () -> Unit, onDecline: (url: String) -> Unit) {
    if (url == null) return
    ConfirmDialog(
        message = stringResource(R.string.editor_http_confirm),
        confirmLabel = stringResource(R.string.editor_http_allow),
        onConfirm = onAllow,
        onDismiss = { onDecline(url) },
    )
}

@Composable
private fun EditorActions(state: EditorUiState, onSave: () -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier.width(FormWidth).padding(vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Button(onClick = onSave, modifier = Modifier.tapToClick(onSave), enabled = !state.busy) {
                Text(stringResource(R.string.editor_save))
            }
            if (!state.isNew) {
                OutlinedButton(onClick = onDelete, modifier = Modifier.tapToClick(onDelete), enabled = !state.busy) {
                    Text(stringResource(R.string.editor_delete))
                }
            }
        }
        val message = when {
            state.saveFailed -> R.string.editor_save_failed
            state.showErrors && state.errors.isNotEmpty() -> R.string.editor_fix_errors
            else -> null
        }
        message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun EditorDialogHost(
    dialog: EditorDialog?,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        null -> Unit
        is EditorDialog.TextInput -> TextInputDialog(
            title = dialog.title,
            initial = dialog.initial,
            onConfirm = {
                dialog.onConfirm(it)
                onDismiss()
            },
            onDismiss = onDismiss,
            secret = dialog.secret,
            keyboardType = dialog.keyboardType,
            hint = dialog.hint,
        )
        is EditorDialog.Choice -> ChoiceDialog(
            title = dialog.title,
            options = dialog.options,
            selectedKey = dialog.selectedKey,
            onSelect = {
                dialog.onSelect(it)
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        EditorDialog.ConfirmDelete -> ConfirmDialog(
            message = stringResource(R.string.editor_delete_confirm),
            confirmLabel = stringResource(R.string.editor_delete),
            onConfirm = {
                onDismiss()
                onDelete()
            },
            onDismiss = onDismiss,
        )
        EditorDialog.Unsaved -> ActionDialog(
            title = stringResource(R.string.editor_unsaved),
            actions = listOf(
                ChoiceOption(SAVE, stringResource(R.string.editor_save)),
                ChoiceOption(KEEP_EDITING, stringResource(R.string.editor_keep_editing)),
                ChoiceOption(DISCARD, stringResource(R.string.editor_discard)),
            ),
            onSelect = { choice ->
                onDismiss()
                if (choice == SAVE) onSave() else if (choice == DISCARD) onDiscard()
            },
            onDismiss = onDismiss,
        )
    }
}
