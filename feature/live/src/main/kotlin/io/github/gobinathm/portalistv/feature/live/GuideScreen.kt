package io.github.gobinathm.portalistv.feature.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.ImageLoader
import io.github.gobinathm.portalistv.core.designsystem.component.ChannelLogo
import io.github.gobinathm.portalistv.core.designsystem.component.backdrop
import io.github.gobinathm.portalistv.core.designsystem.component.rememberReturnFocus
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.Programme
import java.text.DateFormat
import java.util.Date
import android.text.format.DateFormat as AndroidDateFormat

private val ChannelColumnWidth = 200.dp
private val RowHeight = 56.dp
private val LogoSize = DpSize(48.dp, 32.dp)
private val NowLineWidth = 2.dp
private val DetailsHeight = 64.dp
private val BlockShape = RoundedCornerShape(6.dp)

/**
 * Blocks and labels are laid out this far either side of the timeline's position, so the glide to a
 * new position never shows an empty edge: focus moves at most a couple of spans at a time.
 */
private const val LAYOUT_MARGIN_MS = 2 * GUIDE_SPAN_MS

/**
 * A TV guide for one Live TV category: channels down the side, their programmes along a timeline.
 * Up and down move between channels, left and right between programmes; the timeline follows.
 */
@Composable
fun GuideScreen(
    onPlay: (channel: LiveChannel, categoryId: String, page: Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Follows the TV's 12/24-hour setting.
    val timeFormat = remember(context) { AndroidDateFormat.getTimeFormat(context) }
    // The earliest the timeline goes: the half hour around now, from when the guide was opened.
    val earliest = remember { halfHourBefore(System.currentTimeMillis()) }
    var windowStart by rememberWindowStart(earliest)
    var focused by remember { mutableStateOf<GuideBlock?>(null) }
    // Glides to the new position rather than jumping. Relative to [earliest]: a Float can't hold epoch millis.
    val shownOffset = animateFloatAsState((windowStart - earliest).toFloat(), label = "guide")
    val glide = remember(windowStart) { Glide(earliest, windowStart, shownOffset) }

    Column(modifier.fillMaxSize().backdrop(MaterialTheme.colorScheme).padding(vertical = Spacing.screenVertical)) {
        GuideHeader(state, glide, timeFormat, focused?.programme)
        val listState = rememberLazyListState()
        val firstFocus = remember { FocusRequester() }
        val returning = rememberReturnFocus()
        // Back from the player: the channel that was played. Otherwise the first one.
        val focusChannel = remember(state.channels.isNotEmpty()) {
            (state.channels.firstOrNull { returning.isReturning(it.id) } ?: state.channels.firstOrNull())?.id
        }
        // Every row's timeline has the same width, so it's measured once here: a BoxWithConstraints
        // in each row would compose every row twice while scrolling.
        BoxWithConstraints(Modifier.weight(1f)) {
            val timelineWidth = maxWidth - Spacing.screenHorizontal * 2 - ChannelColumnWidth
            val scale = rememberTimelineScale(timelineWidth)
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                items(state.channels, key = { it.id }) { channel ->
                    GuideRow(
                        channel = channel,
                        programmes = state.guide[channel.id].orEmpty(),
                        glide = glide,
                        scale = scale,
                        nowMillis = state.nowMillis,
                        imageLoader = imageLoader,
                        firstFocus = firstFocus.takeIf { channel.id == focusChannel },
                        onFocusBlock = { block ->
                            focused = block
                            windowStart = windowFor(block, windowStart, earliest)
                        },
                        onClick = {
                            returning.open(channel.id)
                            onPlay(channel, state.selectedCategoryId, viewModel.pageOf(channel))
                        },
                    )
                }
            }
            LaunchedEffect(listState) {
                snapshotFlow {
                    val items = listState.layoutInfo.visibleItemsInfo
                    (items.firstOrNull()?.index ?: 0) to (items.lastOrNull()?.index ?: 0)
                }.collect { (first, last) -> viewModel.onVisible(first, last) }
            }
        }
        FocusOnceShown(firstFocus, shown = state.channels.isNotEmpty())
    }
}

@Composable
private fun FocusOnceShown(focus: FocusRequester, shown: Boolean) {
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        // The rows are laid out a frame later; focusing one before that fails.
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
}

/** The timeline's position, kept while a channel plays, but never before [earliest]. */
@Composable
private fun rememberWindowStart(earliest: Long): MutableLongState {
    val start = rememberSaveable { mutableLongStateOf(earliest) }
    return remember { start.apply { if (longValue < earliest) longValue = earliest } }
}

/**
 * Where the timeline is: [target] is where it is going, and the glide towards it is applied when
 * drawing ([glide]), so rows are laid out once per target instead of on every frame.
 */
private class Glide(val earliest: Long, val target: Long, private val shownOffset: State<Float>) {
    /** How far the timeline still has to go to reach [target]. Read it only while drawing. */
    val remainingMs: Float get() = target - earliest - shownOffset.value
}

/** How wide a millisecond of the timeline is. */
private class TimelineScale(val dpPerMs: Dp, val pxPerMs: Float)

@Composable
private fun rememberTimelineScale(timelineWidth: Dp): TimelineScale {
    val density = LocalDensity.current
    return remember(timelineWidth, density) {
        TimelineScale(
            dpPerMs = timelineWidth / GUIDE_SPAN_MS.toFloat(),
            pxPerMs = with(density) { timelineWidth.toPx() } / GUIDE_SPAN_MS,
        )
    }
}

/** Shifts content laid out relative to [Glide.target] to where the timeline is shown right now. */
private fun Modifier.glide(glide: Glide, pxPerMs: Float): Modifier = graphicsLayer {
    translationX = glide.remainingMs * pxPerMs
}

/**
 * The category name, the focused programme's details, then the time labels above the timeline,
 * every half hour.
 */
@Composable
private fun GuideHeader(state: LiveUiState, glide: Glide, timeFormat: DateFormat, focused: Programme?) {
    Column(Modifier.padding(horizontal = Spacing.screenHorizontal)) {
        val category = state.categories.firstOrNull { it.id == state.selectedCategoryId }
        Text(
            stringResource(R.string.guide_title, category?.label().orEmpty()),
            style = MaterialTheme.typography.headlineMedium,
        )
        ProgrammeDetails(focused, state.nowMillis, timeFormat)
        Row(Modifier.fillMaxWidth().padding(top = Spacing.s)) {
            Box(Modifier.width(ChannelColumnWidth))
            BoxWithConstraints(Modifier.weight(1f).height(24.dp).clipToBounds()) {
                val dpPerMs = maxWidth / GUIDE_SPAN_MS.toFloat()
                val pxPerMs = constraints.maxWidth / GUIDE_SPAN_MS.toFloat()
                Box(Modifier.glide(glide, pxPerMs).fillMaxSize()) {
                    val firstLabel = halfHourBefore(glide.target - LAYOUT_MARGIN_MS)
                    for (step in 0..2 * LAYOUT_MARGIN_MS / GUIDE_STEP_MS + GUIDE_SPAN_MS / GUIDE_STEP_MS) {
                        val time = firstLabel + step * GUIDE_STEP_MS
                        Text(
                            timeFormat.format(Date(time)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.offset(x = dpPerMs * (time - glide.target).toFloat()),
                        )
                    }
                }
            }
        }
    }
}

/** The focused programme's time, title and description. Its height is fixed, so the rows below don't move. */
@Composable
private fun ProgrammeDetails(programme: Programme?, nowMillis: Long, timeFormat: DateFormat) {
    Column(Modifier.fillMaxWidth().height(DetailsHeight).padding(top = Spacing.xs)) {
        if (programme == null) return@Column
        Text(
            stringResource(
                R.string.guide_programme_heading,
                timeFormat.format(Date(programme.startMillis)),
                timeFormat.format(Date(programme.endMillis)),
                programme.title,
            ),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val later = programme.startMillis > nowMillis
        if (later) Text(stringResource(R.string.guide_later), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        programme.description?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (later) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GuideRow(
    channel: LiveChannel,
    programmes: List<Programme>,
    glide: Glide,
    scale: TimelineScale,
    nowMillis: Long,
    imageLoader: ImageLoader?,
    firstFocus: FocusRequester?,
    onFocusBlock: (GuideBlock) -> Unit,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(RowHeight), verticalAlignment = Alignment.CenterVertically) {
        ChannelCell(channel, imageLoader)
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val dpPerMs = scale.dpPerMs
            val pxPerMs = scale.pxPerMs
            val target = glide.target
            // Off-screen blocks either side too, so focus can move onto them; none before the timeline's
            // earliest point, which it never scrolls back past.
            val blocks = remember(programmes, target) {
                val from = maxOf(glide.earliest, target - LAYOUT_MARGIN_MS)
                guideBlocks(programmes, from, target + GUIDE_SPAN_MS + LAYOUT_MARGIN_MS)
            }
            Box(Modifier.glide(glide, pxPerMs).fillMaxSize()) {
                // Keyed, so the focused programme keeps its cell when the timeline moves.
                blocks.forEach { block ->
                    key(block.startMillis) {
                        // The first row's block at the left edge takes the first focus.
                        val requester = firstFocus?.takeIf { block.startMillis <= target && block.endMillis > target }
                        BlockCell(
                            block = block,
                            x = dpPerMs * (block.startMillis - target).toFloat(),
                            width = dpPerMs * (block.endMillis - block.startMillis).toFloat(),
                            modifier = Modifier
                                .onFocusChanged { if (it.isFocused) onFocusBlock(block) }
                                .then(requester?.let { Modifier.focusRequester(it) } ?: Modifier),
                            onClick = onClick,
                        )
                    }
                }
                if (nowMillis >= target - LAYOUT_MARGIN_MS) {
                    Box(
                        Modifier
                            .offset(x = dpPerMs * (nowMillis - target).toFloat())
                            .width(NowLineWidth)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelCell(channel: LiveChannel, imageLoader: ImageLoader?) {
    Row(
        Modifier.width(ChannelColumnWidth).padding(end = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        ChannelLogo(channel.name, channel.logoUrl, imageLoader, size = LogoSize)
        Text(
            listOfNotNull(channel.number?.toString(), channel.name).joinToString("  "),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A programme at [x] from the timeline's left edge. It keeps its full [width] even beyond the row,
 * and its title starts at the left edge if the programme began before it.
 */
@Composable
private fun BlockCell(block: GuideBlock, x: Dp, width: Dp, modifier: Modifier, onClick: () -> Unit) {
    // Plain modifiers rather than the TV Surface: a guide screen holds over a hundred blocks, and
    // scrolling down composes a full row of them in one frame.
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .offset(x = x)
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(width)
            .fillMaxHeight()
            .padding(end = 2.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .background(if (focused) colors.primary else colors.surface, BlockShape),
    ) {
        Text(
            block.programme?.title ?: stringResource(R.string.guide_no_info),
            style = MaterialTheme.typography.bodySmall,
            color = if (focused) colors.onPrimary else colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                start = Spacing.s + (-x).coerceAtLeast(0.dp),
                end = Spacing.s,
                top = Spacing.xs,
                bottom = Spacing.xs,
            ),
        )
    }
}
