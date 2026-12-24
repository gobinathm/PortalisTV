package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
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
import io.github.gobinathm.portalistv.core.data.PinResult
import io.github.gobinathm.portalistv.core.designsystem.component.PinDialog
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.pausedMessage
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.component.usingTouch
import io.github.gobinathm.portalistv.core.designsystem.theme.Focus
import io.github.gobinathm.portalistv.core.designsystem.theme.PortalisTheme
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.Viewer
import io.github.gobinathm.portalistv.core.model.ViewerAvatar
import io.github.gobinathm.portalistv.feature.profiles.R
import io.github.gobinathm.portalistv.feature.profiles.backup.BackupActions
import io.github.gobinathm.portalistv.core.designsystem.R as DesignR

private val TileSize = 168.dp
private val PictureSize = 80.dp

/** Where "Who's watching?" can lead. */
class ViewersActions(
    /** A viewer was chosen; opens Home on this portal. */
    val onOpenHome: (portalId: Long) -> Unit,
    /** Edits a viewer, or adds one when the id is 0. */
    val onEditViewer: (viewerId: Long) -> Unit,
    val onSetUpPortal: () -> Unit,
    val onSettings: () -> Unit,
)

/** [reopen] goes straight back to Home for whoever was watching; [onReopened] says it was taken care of. */
@Composable
fun ViewersScreen(
    actions: ViewersActions,
    reopen: Boolean,
    onReopened: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ViewersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(reopen) {
        if (reopen) {
            onReopened()
            viewModel.reopen()
        }
    }
    LaunchedEffect(state.openHome) {
        state.openHome?.let { portalId ->
            viewModel.onHomeOpened()
            actions.onOpenHome(portalId)
        }
    }
    ViewersContent(state.content, actions, onOpen = viewModel::open, modifier)
    if (state.pinFor != null) LeaveKidsDialog(state.pinResult, viewModel::submitPin, viewModel::cancelPin)
}

@Composable
private fun LeaveKidsDialog(result: PinResult?, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    val paused = pausedMessage()
    PinDialog(
        title = stringResource(DesignR.string.pin_enter),
        message = stringResource(R.string.viewers_leave_kids),
        error = when (result) {
            PinResult.Wrong -> stringResource(DesignR.string.pin_wrong)
            is PinResult.Paused -> paused(result.seconds)
            else -> null
        },
        onSubmit = onSubmit,
        onDismiss = onDismiss,
    )
}

@Composable
private fun ViewersContent(
    content: ViewersContent,
    actions: ViewersActions,
    onOpen: (Viewer) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .backdrop(MaterialTheme.colorScheme)
            .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenVertical),
        contentAlignment = Alignment.Center,
    ) {
        when (content) {
            ViewersContent.Loading -> Unit
            ViewersContent.Unavailable -> Text(
                stringResource(R.string.profiles_unavailable),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            ViewersContent.NoPortal -> Welcome(actions)
            is ViewersContent.Loaded -> ViewerPicker(content.viewers, actions, onOpen)
        }
    }
}

/** The first launch: set up the portal, or bring everything over from a backup. */
@Composable
private fun Welcome(actions: ViewersActions) {
    val focus = remember { FocusRequester() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.displayMedium)
        Hint(stringResource(R.string.welcome_hint))
        Button(
            onClick = actions.onSetUpPortal,
            modifier = Modifier.focusRequester(focus).tapToClick(actions.onSetUpPortal),
        ) { Text(stringResource(R.string.welcome_set_up)) }
        BackupActions(canExport = false)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun ViewerPicker(viewers: List<Viewer>, actions: ViewersActions, onOpen: (Viewer) -> Unit) {
    val firstTile = remember { FocusRequester() }
    val hint = when {
        viewers.isEmpty() -> R.string.viewers_empty
        usingTouch() -> R.string.viewers_hint_touch
        else -> R.string.viewers_hint
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Text(stringResource(R.string.profiles_title), style = MaterialTheme.typography.displayMedium)
        Hint(stringResource(hint))
        LazyRow(
            contentPadding = PaddingValues(Spacing.l),
            horizontalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            items(viewers, key = { it.id }) { viewer ->
                Tile(
                    title = viewer.name,
                    subtitle = if (viewer.kids) stringResource(R.string.viewers_kids) else null,
                    onClick = { onOpen(viewer) },
                    onLongClick = { actions.onEditViewer(viewer.id) },
                    modifier = if (viewer == viewers.first()) Modifier.focusRequester(firstTile) else Modifier,
                ) { ViewerPicture(viewer.avatar, PictureSize) }
            }
            item(key = "add") {
                Tile(
                    title = stringResource(R.string.profiles_add),
                    subtitle = null,
                    onClick = { actions.onEditViewer(0) },
                    modifier = if (viewers.isEmpty()) Modifier.focusRequester(firstTile) else Modifier,
                ) {
                    Box(Modifier.size(PictureSize), contentAlignment = Alignment.Center) {
                        Text("+", style = MaterialTheme.typography.displayMedium)
                    }
                }
            }
        }
        OutlinedButton(onClick = actions.onSettings, modifier = Modifier.tapToClick(actions.onSettings)) {
            Text(stringResource(R.string.profiles_settings))
        }
    }
    LaunchedEffect(viewers.isEmpty()) { firstTile.requestFocus() }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)

@Composable
private fun Tile(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    picture: @Composable () -> Unit,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(TileSize).tapToClick(onClick, onLongClick),
        shape = CardDefaults.shape(RoundedCornerShape(Radius.card)),
        scale = CardDefaults.scale(focusedScale = Focus.CARD_SCALE),
        border = CardDefaults.border(focusedBorder = Border.None),
        glow = CardDefaults.glow(
            focusedGlow = Glow(elevationColor = MaterialTheme.colorScheme.primary, elevation = 16.dp),
        ),
    ) {
        Column(
            Modifier.fillMaxSize().padding(Spacing.s),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
        ) {
            picture()
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun ViewersPreview() {
    PortalisTheme {
        ViewersContent(
            ViewersContent.Loaded(
                listOf(
                    Viewer(1, "a", "Mum", ViewerAvatar.OWL, createdAtMillis = 0),
                    Viewer(2, "b", "Leo", ViewerAvatar.LION, kids = true, createdAtMillis = 0),
                ),
            ),
            actions = ViewersActions({}, {}, {}, {}),
            onOpen = {},
        )
    }
}
