package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.Text
import io.github.gobinathm.portalistv.core.model.ViewerAvatar

private const val EMOJI_SHARE = 0.55f

/** A viewer's picture: an emoji on a round, colored background. Drawn by the system font, so nothing to download. */
@Composable
internal fun ViewerPicture(avatar: ViewerAvatar, size: Dp, modifier: Modifier = Modifier) {
    // Sized with the circle rather than the text scale, so it always fits.
    val emojiSize = with(LocalDensity.current) { (size * EMOJI_SHARE).toSp() }
    Box(modifier.size(size).background(avatar.color, CircleShape), contentAlignment = Alignment.Center) {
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

/** Muted enough for the emoji to stand out on, and apart from each other. */
private val Backgrounds = listOf(
    Color(0xFF7A3E1D),
    Color(0xFF2F5D50),
    Color(0xFF6B5416),
    Color(0xFF4A3F6B),
    Color(0xFF6B2F55),
    Color(0xFF35602A),
)

private val ViewerAvatar.color: Color get() = Backgrounds[ordinal % Backgrounds.size]
