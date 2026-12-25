package io.github.gobinathm.portalistv.feature.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.pointer.pointerInput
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
import io.github.gobinathm.portalistv.core.designsystem.component.rowsAhead
import io.github.gobinathm.portalistv.core.designsystem.theme.Spacing
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.Programme
import android.text.format.DateFormat as AndroidDateFormat

internal val ChannelColumnWidth = 200.dp
private val RowHeight = 56.dp
private val LogoSize = DpSize(48.dp, 32.dp)
private val NowLineWidth = 2.dp

/** How far ahead a swipe can go; portals tell about a day. */
private const val SWIPE_AHEAD_MS = 24 * 60 * 60 * 1000L
private const val OVER_ALPHA = 0.5f
private val BlockShape = RoundedCornerShape(6.dp)

/**
 * Blocks and labels are laid out this far either side of the timeline's position, so the glide to a
 * new position never shows an empty edge: focus moves at most a couple of spans at a time.
 */
internal const val LAYOUT_MARGIN_MS = 2 * GUIDE_SPAN_MS

/**
 * A TV guide for one Live TV category: channels down the side, their programmes along a timeline.
 * Up and down move between channels, left and right between programmes; the timeline follows.
 */
@OptIn(ExperimentalFoundationApi::class)
@Suppress("LongMethod") // One layout, with the position and focus its parts share.
@Composable
fun GuideScreen(
    onPlay: (channel: LiveChannel, categoryId: String, page: Int) -> Unit,
    onPlayPast: (channel: LiveChannel, programme: Programme) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imageLoader by viewModel.imageLoader.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Follows the TV's 12/24-hour setting.
    val timeFormat = remember(context) { AndroidDateFormat.getTimeFormat(context) }
    // Where the timeline opens: the half hour around now. Rows reach back from there if they keep programmes.
    // Kept, like the position and focus, for coming back from a programme.
    val origin = rememberSaveable { halfHourBefore(System.currentTimeMillis()) }
    var windowStart by rememberSaveable { mutableLongStateOf(origin) }
    var focusedChannel by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedMillis by rememberSaveable { mutableLongStateOf(origin) }
    // Where focus goes first: the first channel now, or where it was before a programme was played.
    val startChannel = remember { focusedChannel }
    val startMillis = remember { focusedMillis }
    // Glides to the new position rather than jumping. Relative to [origin]: a Float can't hold epoch millis.
    val shownOffset = animateFloatAsState((windowStart - origin).toFloat(), label = "guide")
    val glide = remember(windowStart) { Glide(origin, windowStart, shownOffset) }

    Column(modifier.fillMaxSize().backdrop(MaterialTheme.colorScheme).padding(vertical = Spacing.screenVertical)) {
        // Looked up rather than kept: a past programme can turn up after its empty block took focus.
        val shown = state.guide[focusedChannel]?.firstOrNull { focusedMillis in it }
        GuideHeader(state, glide, timeFormat, shown)
        val listState = rememberLazyListState(cacheWindow = remember { rowsAhead() })
        val firstFocus = remember { FocusRequester() }
        // Back from the player: the channel that was played. Otherwise the first one.
        val focusChannel = remember(state.channels.isNotEmpty()) {
            (state.channels.firstOrNull { it.id == startChannel } ?: state.channels.firstOrNull())?.id
        }
        // Every row's timeline has the same width, so it's measured once here: a BoxWithConstraints
        // in each row would compose every row twice while scrolling.
        BoxWithConstraints(
            Modifier.weight(1f).swipeTimeline { spans ->
                val moved = halfHourBefore(windowStart + (spans * GUIDE_SPAN_MS).toLong() + GUIDE_STEP_MS / 2)
                windowStart = moved.coerceIn(origin - CATCHUP_LIMIT_MS, origin + SWIPE_AHEAD_MS)
                viewModel.onGuideMoved(focusedChannel, windowStart)
            },
        ) {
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
                        firstFocusAt = startMillis,
                        onFocusBlock = { block ->
                            focusedChannel = channel.id
                            focusedMillis = block.startMillis
                            windowStart = windowFor(block, windowStart, earliestFor(channel, origin))
                            viewModel.onGuideMoved(channel.id, windowStart)
                        },
                        onClick = { block ->
                            val past = block.programme?.takeIf { it.catchupRef != null }
                            // Over and not kept: there is nothing to play, and live TV would be a surprise.
                            val over = block.endMillis <= state.nowMillis
                            when {
                                past != null -> onPlayPast(channel, past)
                                !over -> onPlay(channel, state.selectedCategoryId, viewModel.pageOf(channel))
                            }
                        },
                    )
                }
            }
            ReportVisible(listState, viewModel::onVisible)
        }
        FocusOnceShown(firstFocus, shown = state.channels.isNotEmpty())
    }
}

/** Tells [onVisible] which rows are on screen, whenever that changes. */
@Composable
private fun ReportVisible(listState: LazyListState, onVisible: (first: Int, last: Int) -> Unit) {
    LaunchedEffect(listState) {
        snapshotFlow {
            val items = listState.layoutInfo.visibleItemsInfo
            (items.firstOrNull()?.index ?: 0) to (items.lastOrNull()?.index ?: 0)
        }.collect { (first, last) -> onVisible(first, last) }
    }
}

/** A sideways swipe, for tablets: reports how far it went once it ends, in widths; to the right is back in time. */
private fun Modifier.swipeTimeline(onSwipe: (widths: Float) -> Unit): Modifier = pointerInput(Unit) {
    var dragged = 0f
    detectHorizontalDragGestures(
        onDragStart = { dragged = 0f },
        onDragEnd = { onSwipe(-dragged / size.width) },
    ) { _, amount -> dragged += amount }
}

private operator fun Programme.contains(millis: Long) = millis in startMillis until endMillis

@Composable
private fun FocusOnceShown(focus: FocusRequester, shown: Boolean) {
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        // The rows are laid out a frame later; focusing one before that fails.
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
}

/**
 * Where the timeline is: [target] is where it is going, and the glide towards it is applied when
 * drawing ([glide]), so rows are laid out once per target instead of on every frame.
 */
internal class Glide(val origin: Long, val target: Long, private val shownOffset: State<Float>) {
    /** How far the timeline still has to go to reach [target]. Read it only while drawing. */
    val remainingMs: Float get() = target - origin - shownOffset.value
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
internal fun Modifier.glide(glide: Glide, pxPerMs: Float): Modifier = graphicsLayer {
    translationX = glide.remainingMs * pxPerMs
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
    firstFocusAt: Long,
    onFocusBlock: (GuideBlock) -> Unit,
    onClick: (GuideBlock) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(RowHeight), verticalAlignment = Alignment.CenterVertically) {
        ChannelCell(channel, imageLoader)
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val dpPerMs = scale.dpPerMs
            val pxPerMs = scale.pxPerMs
            val target = glide.target
            // Off-screen blocks either side too, so focus can move onto them; none before the row's
            // earliest point, so focus stops there (unless another row took the timeline further back).
            val focusedKey = remember { FocusedKey() }
            val blocks = remember(programmes, target) {
                val from = maxOf(minOf(earliestFor(channel, glide.origin), target), target - LAYOUT_MARGIN_MS)
                guideBlocks(programmes, from, target + GUIDE_SPAN_MS + LAYOUT_MARGIN_MS)
            }
            val keys = remember(blocks) { blockKeys(blocks, focusedKey.value) }
            Box(Modifier.glide(glide, pxPerMs).fillMaxSize()) {
                // Keyed, so the focused programme keeps its cell when the timeline moves.
                blocks.forEachIndexed { index, block ->
                    val blockKey = keys[index]
                    key(blockKey) {
                        val requester =
                            firstFocus?.takeIf { firstFocusAt >= block.startMillis && firstFocusAt < block.endMillis }
                        BlockCell(
                            block = block,
                            x = dpPerMs * (block.startMillis - target).toFloat(),
                            width = dpPerMs * (block.endMillis - block.startMillis).toFloat(),
                            over = block.endMillis <= nowMillis && block.programme?.catchupRef == null,
                            modifier = Modifier
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        focusedKey.value = blockKey
                                        onFocusBlock(block)
                                    }
                                }
                                .then(requester?.let { Modifier.focusRequester(it) } ?: Modifier),
                            onClick = { onClick(block) },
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

/** Which block of a row last had focus. Not state: it only matters when the blocks change. */
private class FocusedKey(var value: Long? = null)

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
 * and its title starts at the left edge if the programme began before it. Programmes that are [over]
 * and can't be watched again are dimmed.
 */
@Composable
private fun BlockCell(
    block: GuideBlock,
    x: Dp,
    width: Dp,
    over: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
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
            color = when {
                focused -> colors.onPrimary
                over -> colors.onSurface.copy(alpha = OVER_ALPHA)
                else -> colors.onSurface
            },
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
