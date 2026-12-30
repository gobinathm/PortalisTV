package io.github.gobinathm.portalistv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.ChannelLogo
import io.github.gobinathm.portalistv.core.designsystem.component.artwork
import io.github.gobinathm.portalistv.core.designsystem.component.tapToClick
import io.github.gobinathm.portalistv.core.designsystem.theme.Focus
import io.github.gobinathm.portalistv.core.designsystem.theme.Radius
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.designsystem.R as DesignR

internal val CardSize = DpSize(208.dp, 136.dp)
private val LogoSize = DpSize(120.dp, 64.dp)
private val StarSize = 20.dp

/** The number badge's backing on a title card. */
private const val BADGE_ALPHA = 0.35f

@Composable
internal fun ChannelCard(
    channel: LiveChannel,
    imageLoader: ImageLoader?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    favorite: Boolean = false,
    size: DpSize = CardSize,
) {
    if (channel.logoUrl == null || imageLoader == null) {
        ChannelTitleCard(channel, favorite, onClick, onLongClick, modifier, size)
        return
    }
    HomeCard(onClick, modifier, onLongClick, size) {
        CenteredContent {
            ChannelLogo(channel.name, channel.logoUrl, imageLoader, size = LogoSize)
            Text(
                listOfNotNull(channel.number?.toString(), channel.name).joinToString("  "),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (favorite) FavoriteStar()
    }
}

/** A channel without a logo: its name, large, on its own colour, with the number in a badge. */
@Composable
private fun ChannelTitleCard(
    channel: LiveChannel,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    size: DpSize,
) {
    HomeCard(onClick, modifier, onLongClick, size) {
        Box(Modifier.fillMaxSize().artwork(channel.name).padding(Spacing.m)) {
            channel.number?.let { number ->
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(Color.Black.copy(alpha = BADGE_ALPHA), RoundedCornerShape(Spacing.xs))
                        .padding(horizontal = Spacing.s, vertical = 2.dp),
                )
            }
            Text(
                channel.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
        if (favorite) FavoriteStar()
    }
}

/** In the card's top corner, so holding OK to add a favorite shows that it worked. */
@Composable
private fun FavoriteStar() {
    Box(Modifier.fillMaxSize().padding(Spacing.s), contentAlignment = Alignment.TopEnd) {
        Icon(
            painterResource(DesignR.drawable.ic_favorite),
            contentDescription = stringResource(R.string.home_favorite),
            modifier = Modifier.size(StarSize),
        )
    }
}

@Composable
private fun CenteredContent(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(Spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterVertically),
    ) { Box { content() } }
}

/** A focusable card that scales and glows in the accent color when focused. */
@Composable
internal fun HomeCard(
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    size: DpSize = CardSize,
    content: @Composable () -> Unit,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(size).tapToClick(onClick, onLongClick),
        shape = CardDefaults.shape(RoundedCornerShape(Radius.card)),
        scale = CardDefaults.scale(focusedScale = Focus.CARD_SCALE),
        border = CardDefaults.border(focusedBorder = Border.None),
        glow = CardDefaults.glow(
            focusedGlow = Glow(elevationColor = MaterialTheme.colorScheme.primary, elevation = 16.dp),
        ),
    ) { Box { content() } }
}
