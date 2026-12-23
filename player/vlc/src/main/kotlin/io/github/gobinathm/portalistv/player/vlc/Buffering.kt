package io.github.gobinathm.portalistv.player.vlc

import io.github.gobinathm.portalistv.core.player.PlaybackState.Status

private const val FULL_BUFFER = 100f

/**
 * The status once libVLC reports [percent] buffered. It sends no Playing event when a mid-stream
 * rebuffer completes, so a full buffer means playing again, unless playback is paused: seeking
 * while paused also buffers, and must leave the Play button showing.
 */
internal fun Status.afterBuffering(percent: Float): Status = when {
    this == Status.PAUSED -> Status.PAUSED
    percent >= FULL_BUFFER -> Status.PLAYING
    else -> Status.BUFFERING
}
