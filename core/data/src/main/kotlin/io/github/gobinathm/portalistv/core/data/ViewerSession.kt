package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.Viewer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Who is watching. Repositories of history and lists, and the content sources, ask here, so screens
 * need not pass the viewer around. The choice is stored, so it survives the app being closed.
 */
@Singleton
class ViewerSession @Inject constructor(
    private val viewers: ViewerRepository,
    private val settings: SettingsRepository,
    private val parentalLock: ParentalLock,
) {
    /** The viewer opened last, or the first one; null only when there is none. Follows edits. */
    val viewer: Flow<Viewer?> = combine(viewers.viewers, settings.settings) { list, app ->
        list.firstOrNull { it.uuid == app.lastViewerUuid } ?: list.firstOrNull()
    }.distinctUntilChanged()

    suspend fun current(): Viewer? = viewer.first()

    /** Whether opening [next] needs the parental PIN first: only when leaving a kids viewer. */
    suspend fun needsPin(next: Viewer): Boolean = !next.kids && current()?.kids == true && !parentalLock.isOpen()

    /** Starts watching as [next]. A kids viewer locks again whatever the PIN had opened. */
    suspend fun open(next: Viewer) {
        settings.update { it.copy(lastViewerUuid = next.uuid) }
        if (next.kids) parentalLock.lock()
    }

    /** The viewer's own data, following a change of viewer; [none] while there is no viewer. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun <T> observe(none: T, data: (Viewer) -> Flow<T>): Flow<T> =
        viewer.flatMapLatest { if (it == null) flowOf(none) else data(it) }
}
