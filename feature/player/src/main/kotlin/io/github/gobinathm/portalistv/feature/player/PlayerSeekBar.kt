package io.github.gobinathm.portalistv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.player.PlaybackState

private val ProgressHeight = 4.dp
private val FocusedProgressHeight = 8.dp
private val HandleRadius = 9.dp

/** The progress bar as a control: left/right move it, OK plays or pauses, and with focus it shows a handle. */
@Composable
internal fun SeekBar(
    playback: PlaybackState,
    targetMs: Long?,
    onScrub: (forward: Boolean, repeatCount: Int) -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val label = stringResource(R.string.player_seek_bar)
    Column(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val pressed = event.type == KeyEventType.KeyDown
                val repeats = event.nativeKeyEvent.repeatCount
                when (event.key) {
                    Key.DirectionLeft, Key.DirectionRight ->
                        if (pressed) onScrub(event.key == Key.DirectionRight, repeats)
                    // Holding OK to show the controls must not go on to pause.
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (pressed && repeats == 0) onPlayPause()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .semantics { contentDescription = label },
    ) {
        if (targetMs != null) ScrubTarget(targetMs, playback)
        Progress(playback.copy(positionMs = targetMs ?: playback.positionMs), focused)
    }
}

@Composable
internal fun Progress(playback: PlaybackState, focused: Boolean = false) {
    val height = if (focused) FocusedProgressHeight else ProgressHeight
    val fraction = (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(height)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(height)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(height))
                    .drawBehind {
                        if (focused) drawCircle(Color.White, HandleRadius.toPx(), Offset(size.width, center.y))
                    },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(playback.positionMs), style = MaterialTheme.typography.bodyMedium)
            Text(
                "-" + formatTime((playback.durationMs - playback.positionMs).coerceAtLeast(0)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
