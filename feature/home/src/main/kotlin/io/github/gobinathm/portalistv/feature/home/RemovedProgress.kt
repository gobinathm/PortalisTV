package io.github.gobinathm.portalistv.feature.home

import io.github.gobinathm.portalistv.core.model.WatchProgress

/**
 * A title just taken off Continue watching. Its card stays where it was, at [index], until the user
 * moves on, so it can be put back: [saved] is every position stored for it. [undone] once it was.
 */
data class RemovedProgress(
    val progress: WatchProgress,
    val index: Int,
    val saved: List<WatchProgress>,
    val undone: Boolean = false,
)

/** This list with [removed] in its old place, unless it is listed anyway. */
internal fun List<WatchProgress>.withRemoved(removed: RemovedProgress?): List<WatchProgress> {
    if (removed == null || any { it.playback.itemId == removed.progress.playback.itemId }) return this
    val index = removed.index.coerceIn(0, size)
    return take(index) + removed.progress + drop(index)
}
