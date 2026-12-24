package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.data.di.IoDispatcher
import io.github.gobinathm.portalistv.core.database.PortalisDatabase
import io.github.gobinathm.portalistv.core.database.entity.WatchedRowEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The On Demand rows (languages and categories) each profile watched from lately; kept on the device. */
interface WatchedRowsRepository {
    /** At most [WATCHED_ROWS_USED] row ids, most recent first. */
    suspend fun recent(profileId: Long): List<String>

    suspend fun record(profileId: Long, rowId: String)
}

/** Few enough that the portal's own order still shows below them. */
const val WATCHED_ROWS_USED = 5

@Singleton
class LocalWatchedRowsRepository @Inject constructor(
    // Lazy for the same reason as in LocalProfileRepository: opening the database needs the Keystore.
    private val database: dagger.Lazy<PortalisDatabase>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    private val session: ViewerSession,
    private val clock: Clock,
) : WatchedRowsRepository {
    private val dao get() = database.get().watchedRowDao()

    override suspend fun recent(profileId: Long): List<String> = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext emptyList()
        dao.recent(viewerId, profileId, WATCHED_ROWS_USED)
    }

    override suspend fun record(profileId: Long, rowId: String) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.upsert(WatchedRowEntity(viewerId, profileId, rowId, clock.nowMillis()))
    }
}
