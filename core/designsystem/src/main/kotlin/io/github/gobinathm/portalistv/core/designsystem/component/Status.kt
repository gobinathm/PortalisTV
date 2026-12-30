package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.MaterialTheme
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius

private const val PLACEHOLDER_ALPHA = 0.5f

/** For text about what the app is doing or what went wrong: screen readers say it when it appears or changes. */
fun Modifier.announced(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/** The shape of something still loading. It doesn't move, which costs a slow TV nothing. */
@Composable
fun Placeholder(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = PLACEHOLDER_ALPHA)
    Box(modifier.background(color, RoundedCornerShape(Radius.card)))
}
