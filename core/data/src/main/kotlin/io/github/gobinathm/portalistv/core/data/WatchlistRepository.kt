package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.data.di.IoDispatcher
import io.github.gobinathm.portalistv.core.database.PortalisDatabase
import io.github.gobinathm.portalistv.core.database.entity.toModel
import io.github.gobinathm.portalistv.core.database.entity.toWatchlistEntity
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** My list of movies and series for whoever is watching ([ViewerSession]), most recently added first. */
interface WatchlistRepository {
    fun items(profileId: Long): Flow<List<VodItem>>

    suspend fun add(profileId: Long, item: VodItem)

    suspend fun remove(profileId: Long, itemId: String)
}

@Singleton
class LocalWatchlistRepository @Inject constructor(
    // Lazy for the same reason as in LocalProfileRepository: opening the database needs the Keystore.
    private val database: dagger.Lazy<PortalisDatabase>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    private val session: ViewerSession,
    private val clock: Clock,
) : WatchlistRepository {
    private val dao get() = database.get().watchlistDao()

    override fun items(profileId: Long): Flow<List<VodItem>> =
        session.observe(emptyList()) { viewer ->
            // A kids viewer never sees adult titles added before the switch.
            flow { emitAll(dao.observe(viewer.id, profileId)) }
                .map { list -> list.filterNot { viewer.kids && it.adult }.map { it.toModel() } }
        }.flowOn(io)

    override suspend fun add(profileId: Long, item: VodItem) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.insert(item.toWatchlistEntity(viewerId, profileId, clock.nowMillis()))
    }

    override suspend fun remove(profileId: Long, itemId: String) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.delete(viewerId, profileId, itemId)
    }
}
