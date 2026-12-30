package io.github.gobinathm.portalistv.feature.player

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.nowNext
import io.github.gobinathm.portalistv.core.player.PlaybackState
import io.github.gobinathm.portalistv.core.player.PlaybackState.Status
import io.github.gobinathm.portalistv.core.player.Player
import io.github.gobinathm.portalistv.core.player.labelRes
import kotlinx.coroutines.delay
import java.util.Date

private const val MILLIS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60
private val ControlSize = 40.dp
private val ControlIconSize = 20.dp

/** Dark enough behind the controls that text burned into the video doesn't compete with them. */
internal val ScrimColors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f), Color.Black.copy(alpha = 0.95f))

/** The side panels the control bar opens. */
internal enum class PlayerPanel { TRACKS, PICTURE, SLEEP }

/**
 * The control bar: title, progress for seekable streams, and a row of icon buttons whose name shows
 * under the focused one. [returnFocusTo] is the panel just closed, so its button gets focus back.
 * A movie or recording starts on its seek bar, where left/right skip through [onScrub] and OK pauses.
 */
@Composable
internal fun ControlsOverlay(
    ui: PlayerUiState,
    playback: PlaybackState,
    player: Player,
    sleep: SleepTimer,
    returnFocusTo: PlayerPanel?,
    onOpenPanel: (PlayerPanel) -> Unit,
    onScrub: (forward: Boolean, repeatCount: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { ControlsFocus() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(ScrimColors))
            .padding(horizontal = Spacing.screenHorizontal)
            .padding(top = Spacing.xl, bottom = Spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // Live HLS reports itself seekable within its short window; a progress bar there only confuses.
        val live = ui.channel != null
        TitleRow(ui, live)
        val seekBar = !live && playback.seekable && playback.durationMs > 0
        val playPause = { if (playback.status == Status.PAUSED) player.resume() else player.pause() }
        if (seekBar) {
            SeekBar(
                playback,
                ui.scrubTargetMs,
                onScrub,
                playPause,
                Modifier.focusRequester(focus.seek).focusProperties { down = focus.play },
            )
        }
        ControlButtons(playback, sleep, focus, playPause, onOpenPanel)
    }
    LaunchedEffect(Unit) {
        focus.request(returnFocusTo)
    }
}

/** The controls that can take focus. */
private class ControlsFocus {
    val seek = FocusRequester()
    val play = FocusRequester()
    val tracks = FocusRequester()
    val picture = FocusRequester()
    val sleep = FocusRequester()

    /** The button of the panel just [closed]; without one, the seek bar, or Play on live TV, which has no bar. */
    fun request(closed: PlayerPanel?) {
        val onBar = closed == null && runCatching { seek.requestFocus() }.getOrDefault(false)
        if (onBar) return
        val button = when (closed) {
            PlayerPanel.TRACKS -> tracks
            PlayerPanel.PICTURE -> picture
            PlayerPanel.SLEEP -> sleep
            null -> play
        }
        runCatching { button.requestFocus() }
    }
}

@Composable
private fun ControlButtons(
    playback: PlaybackState,
    sleep: SleepTimer,
    focus: ControlsFocus,
    onPlayPause: () -> Unit,
    onOpenPanel: (PlayerPanel) -> Unit,
) {
    val paused = playback.status == Status.PAUSED
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
        ControlButton(
            icon = if (paused) R.drawable.ic_player_play else R.drawable.ic_player_pause,
            label = stringResource(if (paused) R.string.player_play else R.string.player_pause),
            onClick = onPlayPause,
            focusRequester = focus.play,
        )
        ControlButton(
            icon = R.drawable.ic_player_subtitles,
            label = stringResource(R.string.player_audio_subtitles),
            onClick = { onOpenPanel(PlayerPanel.TRACKS) },
            focusRequester = focus.tracks,
        )
        ControlButton(
            icon = R.drawable.ic_player_aspect,
            label = stringResource(R.string.player_aspect, stringResource(playback.aspect.labelRes())),
            onClick = { onOpenPanel(PlayerPanel.PICTURE) },
            focusRequester = focus.picture,
        )
        ControlButton(
            icon = R.drawable.ic_player_sleep,
            label = sleepLabel(sleep),
            onClick = { onOpenPanel(PlayerPanel.SLEEP) },
            focusRequester = focus.sleep,
        )
    }
}

@Composable
private fun TitleRow(ui: PlayerUiState, live: Boolean) {
    val channel = ui.channel
    if (channel == null) {
        ui.vod?.let { VodTitleRow(it) }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (live) {
            Text(
                stringResource(R.string.player_live),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.error, RoundedCornerShape(Spacing.xs))
                    .padding(horizontal = Spacing.s, vertical = Spacing.xs),
            )
        }
        channel.number?.let {
            Text(
                it.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(channel.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
    NowPlaying(ui)
}

@Composable
private fun VodTitleRow(title: VodTitle) {
    Text(title.title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    title.subtitle?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What's on now and next, under the channel name, when the portal has a guide for the channel. */
@Composable
private fun NowPlaying(ui: PlayerUiState) {
    val nowNext = ui.guide.nowNext(System.currentTimeMillis())
    val context = LocalContext.current
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    val parts = listOfNotNull(
        nowNext.now?.title,
        nowNext.next?.let { stringResource(R.string.player_next, timeFormat.format(Date(it.startMillis)), it.title) },
    )
    if (parts.isNotEmpty()) {
        Text(
            parts.joinToString("   ·   "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A round icon button; its name appears underneath while it has focus. */
@Composable
private fun ControlButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(ControlSize)
                .tapToClick(onClick)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
        ) {
            Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(ControlIconSize))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.alpha(if (focused) 1f else 0f),
        )
    }
}

/** Changing channels is often quicker than this, and then a message would only flash. */
private const val STATUS_DELAY_MS = 500L

/** Loading and buffering messages in the middle of the screen; [ProblemPanel] takes over when it fails. */
@Composable
internal fun PlaybackStatus(ui: PlayerUiState, playback: PlaybackState, modifier: Modifier = Modifier) {
    val message = when {
        playbackProblem(ui, playback) != null -> null
        ui.resolving || playback.status == Status.OPENING -> stringResource(R.string.player_loading)
        playback.status == Status.BUFFERING -> stringResource(R.string.player_buffering, playback.bufferingPercent)
        else -> null
    }
    val waiting = message != null
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(waiting, ui.channel?.id) {
        shown = false
        if (waiting) {
            delay(STATUS_DELAY_MS)
            shown = true
        }
    }
    if (message == null || !shown) return
    Text(
        message,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier
            .announced()
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(Spacing.s))
            .padding(Spacing.m),
    )
}

internal fun formatTime(ms: Long): String {
    val totalSeconds = ms / MILLIS_PER_SECOND
    val hours = totalSeconds / (SECONDS_PER_MINUTE * SECONDS_PER_MINUTE)
    val minutes = totalSeconds / SECONDS_PER_MINUTE % SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

/** "Sleep timer", or with the minutes left when it's on. */
@Composable
private fun sleepLabel(sleep: SleepTimer): String {
    val endsAt = sleep.endsAtMillis ?: return stringResource(R.string.player_sleep)
    val minutesLeft = ((endsAt - System.currentTimeMillis() + MINUTE_MS - 1) / MINUTE_MS).coerceAtLeast(1)
    return stringResource(R.string.player_sleep_on, stringResource(R.string.player_sleep_minutes, minutesLeft.toInt()))
}

private const val MINUTE_MS = 60_000L
