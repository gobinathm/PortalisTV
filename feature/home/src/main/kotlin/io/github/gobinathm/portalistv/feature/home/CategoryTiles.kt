@file:Suppress("MatchingDeclarationName") // The tile is the subject; TileKind is its parameter.

package io.github.gobinathm.portalistv.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.component.CategoryMark
import io.github.gobinathm.portalistv.core.designsystem.component.CategoryMarkView
import io.github.gobinathm.portalistv.core.designsystem.component.artworkBrush
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing

/** What a category holds, so the same language or genre looks different under Live TV and On demand. */
internal enum class TileKind { LIVE, ON_DEMAND }

private val PictureSize = 92.dp

/** Film edges leave less room beside the name, so the picture is smaller. */
private val FilmPictureSize = 72.dp
private val IconSize = 56.dp

/** In the top corner of a film tile, clear of a name on two lines. */
private val FilmIconSize = 40.dp
private const val PICTURE_ALPHA = 0.5f
private const val LABEL_ALPHA = 0.85f

private val LiveRed = Color(0xFFE5484D)
private val BadgeDot = 5.dp
private val PlayBadge = 20.dp

private const val RING_COUNT = 4
private const val RING_ALPHA = 0.10f

/** Where the rings start, as fractions of the tile: behind the picture. */
private const val RINGS_X = 0.74f
private const val RINGS_Y = 0.6f
private val FirstRing = 52.dp
private val RingStep = 16.dp
private val RingWidth = 5.dp

private val FilmEdge = 18.dp
private val FilmEdgeColor = Color(0xFF15161C)
private const val HOLE_COUNT = 8
private const val HOLE_ALPHA = 0.28f
private val HoleSize = 8.dp
private val HoleCorner = 2.dp

/**
 * A category as a tile: its language's picture and script on that language's colours, or its genre
 * icon on a plain surface. Live tiles carry a badge and broadcast rings, on-demand ones a play button
 * and the edges of a film strip.
 */
@Composable
internal fun CategoryTile(
    label: String,
    mark: CategoryMark,
    kind: TileKind,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val language = (mark as? CategoryMark.Script)?.language
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val brush = language?.let(::artworkBrush) ?: SolidColor(surface)
    val film = kind == TileKind.ON_DEMAND
    val decoration: DrawScope.() -> Unit = if (film) DrawScope::filmEdges else DrawScope::broadcastRings
    HomeCard(onClick, modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .background(brush)
                .drawBehind(decoration)
                .padding(horizontal = if (film) FilmEdge else 0.dp),
        ) {
            TilePicture(mark, film)
            Column(
                Modifier.fillMaxSize().padding(horizontal = if (film) Spacing.s else Spacing.m, vertical = Spacing.m),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                if (film) PlayMark() else LiveBadge()
                if (language == null) {
                    TileTitle(label, maxLines = 2)
                } else {
                    Column {
                        TileTitle(language.native)
                        // "English" needs no translation underneath.
                        if (!label.equals(language.native, ignoreCase = true)) TileLabel(label)
                    }
                }
            }
        }
    }
}

/** The language's picture standing on the bottom edge, or the genre icon (or initials) at the side or top corner. */
@Composable
private fun BoxScope.TilePicture(mark: CategoryMark, film: Boolean) {
    val art = (mark as? CategoryMark.Script)?.language?.art
    if (art != null) {
        Image(
            painterResource(art.picture),
            contentDescription = null,
            alpha = PICTURE_ALPHA,
            modifier = Modifier.align(Alignment.BottomEnd).size(if (film) FilmPictureSize else PictureSize),
        )
    } else if (mark !is CategoryMark.Script) {
        val place = if (film) {
            Modifier.align(Alignment.TopEnd).padding(top = Spacing.m, end = Spacing.s)
        } else {
            Modifier.align(Alignment.CenterEnd).padding(end = Spacing.m)
        }
        CategoryMarkView(mark, place.alpha(PICTURE_ALPHA), size = if (film) FilmIconSize else IconSize)
    }
}

@Composable
private fun TileTitle(text: String, maxLines: Int = 1) {
    Text(
        text,
        // The shadow keeps long names readable where they reach the picture.
        style = MaterialTheme.typography.titleLarge.copy(shadow = Shadow(Color.Black, blurRadius = 8f)),
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TileLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(shadow = Shadow(Color.Black, blurRadius = 6f)),
        color = Color.White.copy(alpha = LABEL_ALPHA),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun LiveBadge() {
    Row(
        Modifier
            .background(LiveRed, RoundedCornerShape(Spacing.xs))
            .padding(horizontal = Spacing.s, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box(Modifier.size(BadgeDot).background(Color.White, CircleShape))
        Text(
            stringResource(R.string.home_live_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

@Composable
private fun PlayMark() {
    Icon(
        painterResource(R.drawable.ic_home_play),
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(PlayBadge),
    )
}

/** Rings spreading from behind the picture, like a signal. */
private fun DrawScope.broadcastRings() {
    val center = Offset(size.width * RINGS_X, size.height * RINGS_Y)
    repeat(RING_COUNT) { ring ->
        drawCircle(
            Color.White.copy(alpha = RING_ALPHA),
            radius = (FirstRing + RingStep * ring).toPx(),
            center = center,
            style = Stroke(RingWidth.toPx()),
        )
    }
}

/** A dark edge with sprocket holes down both sides. */
private fun DrawScope.filmEdges() {
    val edge = FilmEdge.toPx()
    val hole = HoleSize.toPx()
    val pitch = size.height / HOLE_COUNT
    for (left in listOf(0f, size.width - edge)) {
        drawRect(FilmEdgeColor, Offset(left, 0f), Size(edge, size.height))
        repeat(HOLE_COUNT) { index ->
            drawRoundRect(
                Color.White.copy(alpha = HOLE_ALPHA),
                topLeft = Offset(left + (edge - hole) / 2, pitch * index + (pitch - hole) / 2),
                size = Size(hole, hole),
                cornerRadius = CornerRadius(HoleCorner.toPx()),
            )
        }
    }
}
