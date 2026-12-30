package io.github.gobinathm.portalistv.feature.player

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.Player
import kotlinx.coroutines.delay

private const val OVERLAY_TIMEOUT_MS = 5_000L

/**
 * Full-screen playback. Up/Down zap, OK shows the controls, Left/Right choose where to seek when possible.
 * Profiles set to an external player hand the stream to that app and leave through [onExit].
 */
@Composable
fun PlayerScreen(onExit: () -> Unit, modifier: Modifier = Modifier, viewModel: PlayerViewModel = hiltViewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Here rather than with the player's controls: leaving counts while the player is still opening too.
    BackgroundPlayback(onBackground = viewModel::onBackground, onForeground = viewModel::onForeground)
    ui.externalStream?.let { media ->
        LaunchedEffect(media) {
            val found = launchExternalPlayer(context, media)
            viewModel.onExternalLaunched(found)
            if (found) onExit()
        }
    }
    val current = player
    if (current == null) {
        Box(modifier.fillMaxSize().background(Color.Black)) {
            PlaybackStatus(ui, PlaybackState(), Modifier.align(Alignment.Center))
            playbackProblem(ui, PlaybackState())?.let { Problem(it, ui, viewModel) }
        }
        return
    }
    InternalPlayback(ui, current, viewModel, modifier)
}

@Suppress("LongMethod") // The screen's state with its key, touch and Back handling, which all change it.
@Composable
private fun InternalPlayback(ui: PlayerUiState, player: Player, viewModel: PlayerViewModel, modifier: Modifier) {
    val playback by player.state.collectAsStateWithLifecycle()
    val sleep by viewModel.sleep.collectAsStateWithLifecycle()
    val inPip = pictureInPicture(enabled = ui.pictureInPicture)
    val layers = remember { PlayerLayers() }
    val problem = playbackProblem(ui, playback).takeUnless { sleep.stopped }
    // Bumped on every key press and touch so the overlay's hide timer restarts.
    var interaction by remember { mutableIntStateOf(0) }
    val rootFocus = remember { FocusRequester() }
    val screenActions = PlayerUi(showOverlay = { layers.overlayVisible = true }, openPanel = { layers.panel = it })
    if (!sleep.stopped) KeepScreenOn()
    HideControlsWhenIdle(layers, interaction, paused = playback.status == PlaybackState.Status.PAUSED)
    LayerEffects(ui, layers, problem, rootFocus)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                interaction++
                // After the sleep timer stopped playback, the first button only resumes it.
                if (sleep.stopped) {
                    if (event.type == KeyEventType.KeyDown) viewModel.wakeFromSleep()
                    return@onPreviewKeyEvent true
                }
                // OK opens the controls, but not over a problem: its buttons take the press.
                val opens = problem == null && layers.onOkKey(event)
                if (layers.onBackKey(event) || opens) return@onPreviewKeyEvent true
                event.type == KeyEventType.KeyDown &&
                    viewModel.handleKey(
                        event.nativeKeyEvent,
                        // Left, Right and OK go to the buttons on screen.
                        layers.overlayVisible || problem != null,
                        layers.panel,
                        playback,
                        player,
                        screenActions,
                    )
            }
            .playerGestures(
                onTouch = { interaction++ },
                onTap = layers::onTap,
                onSwipe = { viewModel.handleSwipe(it, playback) },
            )
            .focusRequester(rootFocus)
            .focusable(),
    ) {
        player.VideoSurface(Modifier.fillMaxSize())
        // The small window shows only the picture.
        if (!inPip) StatusLayer(ui, playback, sleep, controlsVisible = layers.overlayVisible)
        val openPanel = layers.panel
        when {
            inPip -> Unit
            problem != null -> Problem(problem, ui, viewModel)
            openPanel != null -> SidePanel(openPanel, playback, player, sleep, onSleep = viewModel::setSleepTimer)
            layers.overlayVisible -> ControlsOverlay(
                ui = ui,
                playback = playback,
                player = player,
                sleep = sleep,
                returnFocusTo = layers.lastPanel,
                onOpenPanel = { layers.panel = it },
                onScrub = viewModel::scrub,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Panels stay until closed, and the control bar while [paused]; otherwise it hides by itself. */
@Composable
private fun HideControlsWhenIdle(layers: PlayerLayers, interaction: Int, paused: Boolean) {
    LaunchedEffect(layers.overlayVisible, interaction, layers.panel, paused) {
        if (layers.overlayVisible && layers.panel == null && !paused) {
            delay(OVERLAY_TIMEOUT_MS)
            layers.hideControls()
        }
    }
}

/** Shows and hides the controls as channels change, time passes and things go wrong; focus follows. */
@Composable
private fun LayerEffects(
    ui: PlayerUiState,
    layers: PlayerLayers,
    problem: PlaybackProblem?,
    rootFocus: FocusRequester,
) {
    BackHandler(enabled = layers.anyOpen, onBack = layers::closeTop)
    // A new channel shows its title briefly.
    LaunchedEffect(ui.channel?.id) {
        if (ui.channel != null) layers.showControls()
    }
    // The problem's buttons replace the controls and panels. One left open behind them, by a new channel
    // or a remote button, would take the first press of Back.
    LaunchedEffect(problem, layers.anyOpen) { if (problem != null) layers.closeAll() }
    LaunchedEffect(layers.overlayVisible, problem) {
        if (!layers.overlayVisible && problem == null) runCatching { rootFocus.requestFocus() }
    }
}

@Composable
private fun BoxScope.Problem(problem: PlaybackProblem, ui: PlayerUiState, viewModel: PlayerViewModel) {
    val nextChannel = { viewModel.zap(+1) }.takeIf { ui.channel != null }
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val back = remember(dispatcher) { BackPress { dispatcher?.onBackPressed() } }
    // The player keeps showing the last picture of what played before.
    Box(Modifier.matchParentSize().background(Color.Black))
    ProblemPanel(
        problem,
        ui,
        viewModel::retry,
        nextChannel,
        Modifier.align(Alignment.Center).onPreviewKeyEvent(back::onKey),
    )
}

/** Messages over the picture: loading and errors in the middle, a typed channel number at the top. */
@Composable
private fun BoxScope.StatusLayer(
    ui: PlayerUiState,
    playback: PlaybackState,
    sleep: SleepTimer,
    controlsVisible: Boolean,
) {
    if (sleep.stopped) {
        Text(
            stringResource(R.string.player_sleep_stopped),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.align(Alignment.Center).padding(Spacing.screenHorizontal),
        )
        return
    }
    SleepNotice(sleep, Modifier.align(Alignment.TopStart).padding(Spacing.screenHorizontal))
    // While choosing where to seek, the bar says it all; a "buffering" note would only distract.
    if (ui.scrubTargetMs == null) PlaybackStatus(ui, playback, Modifier.align(Alignment.Center))
    // The controls have their own seek bar.
    if (!controlsVisible) {
        ui.scrubTargetMs?.let { ScrubBar(it, playback, Modifier.align(Alignment.BottomCenter)) }
    }
    NumberEntry(ui, Modifier.align(Alignment.TopEnd).padding(Spacing.screenHorizontal))
    FavoriteNotice(ui, Modifier.align(Alignment.TopEnd).padding(Spacing.screenHorizontal))
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Stops on leaving the app and re-tunes on return, since live links expire. */
@Composable
private fun BackgroundPlayback(onBackground: () -> Unit, onForeground: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var stopped = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    stopped = true
                    onBackground()
                }
                Lifecycle.Event.ON_START -> if (stopped) {
                    stopped = false
                    onForeground()
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}
