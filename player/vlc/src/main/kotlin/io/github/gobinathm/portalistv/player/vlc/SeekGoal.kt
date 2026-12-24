package io.github.gobinathm.portalistv.player.vlc

/** Where a skip should end up, and what to do about it as playback reports positions. */
internal class SeekGoal(
    val targetMs: Long,
    private val fromMs: Long,
    private val sentAtMs: Long,
    /** How often it was asked for since the stream was opened again; null while it hasn't been. */
    private val retries: Int? = null,
) {
    val isReopened: Boolean get() = retries != null

    enum class Outcome { WAIT, LANDED, REOPEN, RETRY, GIVE_UP }

    /**
     * libVLC silently drops a seek in an HLS recording while it plays out what it has loaded before a
     * break in the segments, which takes seconds, and longer when paused. Playback then just carries on
     * from [fromMs]. Opening the stream again gets past it: just after opening, seeks are taken.
     */
    fun check(positionMs: Long, nowMs: Long): Outcome {
        val waited = nowMs - sentAtMs
        // It may land at the start of a segment, so what counts is having left the old position.
        val landed = if (targetMs >= fromMs) positionMs > fromMs + waited + MARGIN_MS else positionMs < fromMs
        return when {
            waited < SETTLE_MS -> Outcome.WAIT
            landed || targetMs - fromMs in 0..MARGIN_MS -> Outcome.LANDED
            retries == null -> Outcome.REOPEN
            retries < MAX_RETRIES -> Outcome.RETRY
            else -> Outcome.GIVE_UP
        }
    }

    /** The same goal, asked for again at [nowMs] from [positionMs], after the stream was opened again. */
    fun again(positionMs: Long, nowMs: Long) = SeekGoal(targetMs, positionMs, nowMs, (retries ?: -1) + 1)

    internal companion object {
        const val SETTLE_MS = 400L
        const val MARGIN_MS = 1_500L

        /** Enough to outlast one segment, at a retry every [SETTLE_MS]. */
        const val MAX_RETRIES = 25
    }
}
