package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.model.ViewerAvatar

private const val EMOJI_SHARE = 0.55f

/** A viewer's picture: an emoji on a colored square. Drawn by the system font, so nothing to download. */
@Composable
internal fun ViewerPicture(avatar: ViewerAvatar, size: Dp, modifier: Modifier = Modifier) {
    // Sized with the square rather than the text scale, so it always fits.
    val emojiSize = with(LocalDensity.current) { (size * EMOJI_SHARE).toSp() }
    Box(
        modifier = modifier.size(size).background(avatar.color, RoundedCornerShape(Radius.card)),
        contentAlignment = Alignment.Center,
    ) {
        Text(avatar.emoji, fontSize = emojiSize)
    }
}

internal val ViewerAvatar.emoji: String
    get() = when (this) {
        ViewerAvatar.FOX -> "🦊"
        ViewerAvatar.PANDA -> "🐼"
        ViewerAvatar.LION -> "🦁"
        ViewerAvatar.OWL -> "🦉"
        ViewerAvatar.UNICORN -> "🦄"
        ViewerAvatar.DINOSAUR -> "🦖"
        ViewerAvatar.OCTOPUS -> "🐙"
        ViewerAvatar.ROBOT -> "🤖"
        ViewerAvatar.ROCKET -> "🚀"
        ViewerAvatar.FOOTBALL -> "⚽"
        ViewerAvatar.GUITAR -> "🎸"
        ViewerAvatar.STAR -> "⭐"
    }

/** Bright enough to tell people apart from the couch. */
private val Backgrounds = listOf(
    Color(0xFFC2571A),
    Color(0xFF1F8A70),
    Color(0xFFB98A12),
    Color(0xFF5B4BB5),
    Color(0xFFB03A7E),
    Color(0xFF3F8F3A),
)

private val ViewerAvatar.color: Color get() = Backgrounds[ordinal % Backgrounds.size]
