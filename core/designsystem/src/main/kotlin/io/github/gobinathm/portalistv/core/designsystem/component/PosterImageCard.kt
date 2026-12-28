package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.ImageLoader
import coil3.compose.AsyncImage
import io.github.gobinathm.portalistv.core.designsystem.theme.Focus
import io.github.gobinathm.portalistv.core.designsystem.theme.LocalLightMode
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing

private val ProgressHeight = 4.dp
private const val TITLE_LINES = 2
private val OutlineWidth = 3.dp
private val CardShape = RoundedCornerShape(Radius.card)
private val TitleScrim = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
private val SubtitleColor = Color.White.copy(alpha = 0.8f)
private val TrackColor = Color.White.copy(alpha = 0.3f)

/**
 * A poster for a movie or series: the image with the title over a dark fade at the bottom, or
 * just the title on a plain card when there's no image. [progress] (0–1) draws how far it's been watched.
 *
 * Built from plain modifiers rather than the TV `Card`: a grid shows dozens of these, and the
 * `Card`'s surface, glow shadow and per-state animations cost about 4 ms each to compose on a
 * Google TV Streamer. Focus only changes values read in the layer and draw phases, so moving
 * focus redraws two cards without recomposing them.
 *
 * With a [panel] the card opens while focused, to show more about the title beside the picture.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterImageCard(
    title: String,
    imageUrl: String?,
    imageLoader: ImageLoader?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DpSize = PosterSize.Portrait,
    subtitle: String? = null,
    progress: Float? = null,
    onLongClick: (() -> Unit)? = null,
    panel: PosterPanel? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val targetScale = if (focused) Focus.CARD_SCALE else 1f
    // Light mode skips the animation: the card grows at once, without drawing the frames between.
    val scale by if (LocalLightMode.current) {
        remember(targetScale) { mutableFloatStateOf(targetScale) }
    } else {
        animateFloatAsState(targetScale, label = "posterScale")
    }
    val outline = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .then(if (panel == null) Modifier.size(size) else Modifier.openingSize(size, panel))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shape = CardShape
                clip = true
            }
            .onFocusChanged {
                focused = it.isFocused
                panel?.onFocus(it.isFocused)
            }
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .artwork(title)
            .focusOutline(outline) { focused },
    ) {
        if (imageUrl != null && imageLoader != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                imageLoader = imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        }
        val details = panel?.details
        val caption = Modifier.align(Alignment.BottomStart).width(size.width)
        if (details == null) {
            PosterCaption(title, subtitle, progress, caption)
        } else {
            PosterPanelText(details, size.width)
            progress?.let { Box(caption.padding(Spacing.s)) { ProgressBar(it) } }
        }
    }
}

/** Drawn over the card while [focused], which is read in the draw phase. */
private fun Modifier.focusOutline(color: Color, focused: () -> Boolean): Modifier = drawWithContent {
    drawContent()
    if (focused()) {
        val stroke = OutlineWidth.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(Radius.card.toPx()),
            style = Stroke(stroke),
        )
    }
}

@Composable
private fun PosterCaption(title: String, subtitle: String?, progress: Float?, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(TitleScrim)
            .padding(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        // One text block for title and year: on a slow TV, laying out text is the largest cost in a
        // grid frame, and each block is laid out separately.
        val subtitleStyle = MaterialTheme.typography.labelSmall
        val caption = remember(title, subtitle, subtitleStyle) {
            buildAnnotatedString {
                append(title)
                if (subtitle != null) {
                    withStyle(ParagraphStyle(lineHeight = subtitleStyle.lineHeight)) {
                        withStyle(subtitleStyle.toSpanStyle().copy(color = SubtitleColor)) { append(subtitle) }
                    }
                }
            }
        }
        Text(
            caption,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            maxLines = if (subtitle != null) TITLE_LINES + 1 else TITLE_LINES,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
        )
        progress?.let { ProgressBar(it) }
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(ProgressHeight).background(TrackColor)) {
        Box(Modifier.fillMaxWidth(fraction).height(ProgressHeight).background(MaterialTheme.colorScheme.primary))
    }
}
