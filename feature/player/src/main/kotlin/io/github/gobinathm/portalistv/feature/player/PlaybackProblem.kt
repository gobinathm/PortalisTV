package io.github.gobinathm.portalistv.feature.player

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.announced
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.player.PlaybackState

private val PanelMaxWidth = 640.dp

/** Why nothing is playing. */
internal enum class PlaybackProblem { NO_EXTERNAL_PLAYER, LINK, STREAM }

/**
 * What went wrong, if anything. The player keeps its last error until it gets a new stream, so while
 * another link is being asked for that error is already over.
 */
internal fun playbackProblem(ui: PlayerUiState, playback: PlaybackState): PlaybackProblem? = when {
    ui.noExternalPlayer -> PlaybackProblem.NO_EXTERNAL_PLAYER
    ui.linkFailed -> PlaybackProblem.LINK
    playback.status == PlaybackState.Status.ERROR && !ui.resolving -> PlaybackProblem.STREAM
    else -> null
}

/** Trying again carries on from the saved position, except for a start-over that never got going. */
internal fun resumeOnRetry(startOver: Boolean, started: Boolean): Boolean = !startOver || started

@StringRes
private fun PlaybackProblem.messageRes(onDemand: Boolean, catchup: Boolean): Int = when (this) {
    PlaybackProblem.NO_EXTERNAL_PLAYER -> R.string.player_no_external
    PlaybackProblem.LINK -> when {
        catchup -> R.string.player_error_catchup
        onDemand -> R.string.player_error_link_title
        else -> R.string.player_error_link
    }
    PlaybackProblem.STREAM -> if (onDemand) R.string.player_error_stream_title else R.string.player_error_stream
}

/** What failed and why, with ways out. [onNextChannel] is null when there is no channel to move on from. */
@Composable
internal fun ProblemPanel(
    problem: PlaybackProblem,
    ui: PlayerUiState,
    onRetry: () -> Unit,
    onNextChannel: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    Column(
        modifier
            .widthIn(max = PanelMaxWidth)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Radius.card))
            .padding(Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        val channel = ui.channel?.let { listOfNotNull(it.number?.toString(), it.name).joinToString("  ") }
        val title = ui.vod?.title ?: channel
        title?.let { Text(it, style = MaterialTheme.typography.headlineMedium, maxLines = 1) }
        Text(
            stringResource(problem.messageRes(onDemand = ui.vod != null, catchup = ui.catchup)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.announced(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(focus).tapToClick(onRetry)) {
                Text(stringResource(R.string.player_retry))
            }
            if (onNextChannel != null) {
                OutlinedButton(onClick = onNextChannel, modifier = Modifier.tapToClick(onNextChannel)) {
                    Text(stringResource(R.string.player_next_channel))
                }
            }
        }
    }
    // Again for each channel that fails, as the panel may stay up while zapping past several.
    LaunchedEffect(ui.channel?.id, problem) { runCatching { focus.requestFocus() } }
}
