package io.github.gobinathm.portalistv.feature.profiles.portals

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.ActionRow
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceDialog
import io.github.gobinathm.portalistv.core.designsystem.component.ChoiceOption
import io.github.gobinathm.portalistv.core.designsystem.component.SectionHeader
import io.github.gobinathm.portalistv.core.designsystem.component.ValueRow
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.feature.profiles.R
import io.github.gobinathm.portalistv.feature.profiles.backup.BackupActions

private const val USE = "use"
private const val EDIT = "edit"

/** Settings > Portal: the portals set up here, adding and editing them, and backups. */
@Composable
fun PortalsScreen(
    /** Edits a portal, or sets up another when the id is 0. */
    onEdit: (portalId: Long) -> Unit,
    /** Another portal is in use now. */
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PortalsViewModel = hiltViewModel(),
) {
    val portals by viewModel.portals.collectAsStateWithLifecycle()
    val changed by viewModel.changed.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf<PortalSummary?>(null) }
    LaunchedEffect(changed) { if (changed) onChanged() }
    val list = portals ?: return

    PortalList(
        portals = list,
        // The portal in use has nothing to choose but editing.
        onClick = { if (it.inUse) onEdit(it.id) else choosing = it },
        onAdd = { onEdit(0) },
        modifier = modifier,
    )
    choosing?.let { portal ->
        ChoiceDialog(
            title = portal.name,
            options = listOf(
                ChoiceOption(USE, stringResource(R.string.portals_use)),
                ChoiceOption(EDIT, stringResource(R.string.portals_edit)),
            ),
            selectedKey = null,
            onSelect = { key ->
                choosing = null
                if (key == USE) viewModel.use(portal) else onEdit(portal.id)
            },
            onDismiss = { choosing = null },
        )
    }
}

@Composable
private fun PortalList(
    portals: List<PortalSummary>,
    onClick: (PortalSummary) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val firstRow = remember { FocusRequester() }
    LazyColumn(
        modifier = modifier.fillMaxSize().backdrop(MaterialTheme.colorScheme),
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenVertical),
    ) {
        item { Text(stringResource(R.string.portals_title), style = MaterialTheme.typography.displayMedium) }
        item {
            Text(
                stringResource(R.string.portals_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = Spacing.s),
            )
        }
        items(portals, key = { it.id }) { portal ->
            ValueRow(
                label = portal.name,
                value = summary(portal),
                onClick = { onClick(portal) },
                modifier = if (portal == portals.first()) Modifier.focusRequester(firstRow) else Modifier,
            )
        }
        item(key = "add") {
            ActionRow(
                label = stringResource(R.string.portals_add),
                onClick = onAdd,
                modifier = if (portals.isEmpty()) Modifier.focusRequester(firstRow) else Modifier,
            )
        }
        item { SectionHeader(stringResource(R.string.portals_backup)) }
        item { BackupActions(canExport = portals.isNotEmpty()) }
    }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
}

@Composable
private fun summary(portal: PortalSummary): String = listOfNotNull(
    if (portal.inUse) stringResource(R.string.portals_in_use) else null,
    if (portal.notSecure) stringResource(R.string.profiles_not_secure) else null,
    portal.model,
).joinToString(" · ")
