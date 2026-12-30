package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.data.di.IoDispatcher
import io.github.gobinathm.portalistv.core.database.PortalisDatabase
import io.github.gobinathm.portalistv.core.database.entity.toEntity
import io.github.gobinathm.portalistv.core.database.entity.toModel
import io.github.gobinathm.portalistv.core.model.Viewer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The people who use the app. */
interface ViewerRepository {
    /** Everyone, in the order they were added. */
    val viewers: Flow<List<Viewer>>

    suspend fun get(id: Long): Viewer?

    suspend fun getByUuid(uuid: String): Viewer?

    /**
     * Inserts a new viewer (id 0) or updates an existing one. Turning a viewer into a kids one clears
     * their watch progress: unlike channels and My list, it doesn't record what was adult.
     *
     * @return the viewer's id.
     */
    suspend fun save(viewer: Viewer): Long

    /** Removes the viewer with their history, My list and favorites. */
    suspend fun delete(id: Long)
}

@Singleton
class LocalViewerRepository @Inject constructor(
    // Lazy for the same reason as in LocalProfileRepository: opening the database needs the Keystore.
    private val database: dagger.Lazy<PortalisDatabase>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewerRepository {
    private val dao get() = database.get().viewerDao()

    override val viewers: Flow<List<Viewer>> =
        flow { emitAll(dao.observeAll()) }.map { list -> list.map { it.toModel() } }.flowOn(io)

    override suspend fun get(id: Long): Viewer? = withContext(io) { dao.get(id)?.toModel() }

    override suspend fun getByUuid(uuid: String): Viewer? = withContext(io) { dao.getByUuid(uuid)?.toModel() }

    override suspend fun save(viewer: Viewer): Long = withContext(io) {
        if (viewer.id == 0L) {
            dao.insert(viewer.toEntity())
        } else {
            val becomesKids = viewer.kids && dao.get(viewer.id)?.kids == false
            check(dao.update(viewer.toEntity()) == 1) { "Viewer ${viewer.id} no longer exists" }
            if (becomesKids) database.get().watchProgressDao().deleteViewer(viewer.id)
            viewer.id
        }
    }

    override suspend fun delete(id: Long) = withContext(io) { dao.delete(id) }
}
