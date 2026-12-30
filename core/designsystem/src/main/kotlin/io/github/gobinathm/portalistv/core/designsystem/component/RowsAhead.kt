package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow

/** Half a screen: a row or two of posters, a few rows of the guide. */
private const val SCREENS_AHEAD = 0.5f

/**
 * Keeps rows just off screen ready, prepared in the idle time between key presses. Without it each
 * press builds a whole new row in one frame, which a slow TV can't do in time.
 */
@OptIn(ExperimentalFoundationApi::class)
fun rowsAhead(): LazyLayoutCacheWindow =
    LazyLayoutCacheWindow(aheadFraction = SCREENS_AHEAD, behindFraction = SCREENS_AHEAD)
