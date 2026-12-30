package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.theme.LocalLightMode
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import kotlinx.coroutines.delay

private val PanelWidth = 300.dp
private const val TITLE_LINES = 2
private const val FACTS_LINES = 2

/** How long a poster keeps focus before it opens, so moving along a row stays smooth. */
private const val OPEN_DELAY_MS = 500L

/** What an open poster says about its title. */
data class PosterDetails(val title: String, val facts: String, val description: String?)

/**
 * Opens a poster sideways while it keeps focus, showing its [details] beside the picture. It closes
 * at once when focus leaves, so only one poster is ever open.
 */
@Stable
class PosterPanel internal constructor() {
    internal var details by mutableStateOf<PosterDetails?>(null)
        private set
    internal val open = Animatable(0f)
    internal val inView = BringIntoViewRequester()
    internal var focused by mutableStateOf(false)
        private set

    internal fun onFocus(isFocused: Boolean) {
        focused = isFocused
        if (!isFocused) details = null
    }

    internal suspend fun show(shown: PosterDetails, animate: Boolean) {
        open.snapTo(if (animate) 0f else 1f)
        details = shown
        if (animate) open.animateTo(1f)
        // At the end of a row the panel would open past the edge of the screen.
        inView.bringIntoView()
    }
}

/** For a [PosterImageCard] that opens while focused. [details] is read as it opens; null keeps it closed. */
@Composable
fun rememberPosterPanel(details: () -> PosterDetails?): PosterPanel {
    val panel = remember { PosterPanel() }
    // Only the focused card runs anything: a page of rows holds dozens of closed ones.
    if (panel.focused) {
        val current by rememberUpdatedState(details)
        val animate = !LocalLightMode.current
        LaunchedEffect(panel) {
            delay(OPEN_DELAY_MS)
            current()?.let { panel.show(it, animate) }
        }
    }
    return panel
}

/** The card's size: [poster], and wider while [panel] is open. Read in the layout phase only. */
internal fun Modifier.openingSize(poster: DpSize, panel: PosterPanel): Modifier = this
    .bringIntoViewRequester(panel.inView)
    .layout { measurable, _ ->
        val extra = if (panel.details == null) 0.dp else PanelWidth * panel.open.value
        val width = (poster.width + extra).roundToPx()
        val height = poster.height.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { placeable.place(0, 0) }
    }

/** The words beside the picture. Laid out at full width from the start, so opening doesn't reflow them. */
@Composable
internal fun PosterPanelText(details: PosterDetails, posterWidth: Dp) {
    Column(
        Modifier
            .offset(x = posterWidth)
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .requiredWidth(PanelWidth)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
    ) {
        Text(
            details.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = TITLE_LINES,
            overflow = TextOverflow.Ellipsis,
        )
        if (details.facts.isNotEmpty()) {
            Text(
                details.facts,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = FACTS_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        details.description?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}
