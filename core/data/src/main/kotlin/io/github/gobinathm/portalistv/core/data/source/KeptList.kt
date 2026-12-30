package io.github.gobinathm.portalistv.core.data.source

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * A list the portal is slow to send and rarely changes, kept for a while so that each screen
 * doesn't ask for it again. Callers at the same time share one request. Failures and empty lists
 * aren't kept.
 */
internal class KeptList<T>(
    private val time: TimeSource = TimeSource.Monotonic,
    private val load: suspend () -> List<T>,
) {
    private val mutex = Mutex()
    private var kept: List<T> = emptyList()
    private var until: TimeMark? = null

    suspend fun get(): List<T> = mutex.withLock {
        if (until?.hasPassedNow() == false) return@withLock kept
        load().also {
            kept = it
            until = if (it.isEmpty()) null else time.markNow() + KEEP
        }
    }

    /** The next [get] asks the portal again. */
    suspend fun forget() = mutex.withLock { until = null }

    companion object {
        val KEEP = 30.minutes
    }
}
