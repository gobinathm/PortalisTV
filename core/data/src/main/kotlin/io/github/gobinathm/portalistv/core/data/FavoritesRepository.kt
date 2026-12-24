package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.data.di.IoDispatcher
import io.github.gobinathm.portalistv.core.database.PortalisDatabase
import io.github.gobinathm.portalistv.core.database.entity.FavoriteChannelEntity
import io.github.gobinathm.portalistv.core.database.entity.toFavoriteEntity
import io.github.gobinathm.portalistv.core.database.entity.toModel
import io.github.gobinathm.portalistv.core.model.LiveChannel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The favorite live channels of whoever is watching ([ViewerSession]), in the order they were added. */
interface FavoritesRepository {
    fun channels(profileId: Long): Flow<List<LiveChannel>>

    suspend fun getChannels(profileId: Long): List<LiveChannel>

    /** The favorites chosen for Home's Favorites row. */
    fun homeChannels(profileId: Long): Flow<List<LiveChannel>>

    /** Ids of the favorites on Home. */
    fun homeIds(profileId: Long): Flow<Set<String>>

    /** Adds [channel], or removes it if it is already a favorite. @return whether it is now a favorite. */
    suspend fun toggle(profileId: Long, channel: LiveChannel): Boolean

    /** Adds [channel] if it isn't a favorite yet; it starts off Home. */
    suspend fun add(profileId: Long, channel: LiveChannel)

    suspend fun remove(profileId: Long, channelId: String)

    /** Shows a favorite in Home's Favorites row, or hides it there. */
    suspend fun setOnHome(profileId: Long, channelId: String, onHome: Boolean)
}

@Singleton
class LocalFavoritesRepository @Inject constructor(
    // Lazy for the same reason as in LocalProfileRepository: opening the database needs the Keystore.
    private val database: dagger.Lazy<PortalisDatabase>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    private val session: ViewerSession,
    private val clock: Clock,
) : FavoritesRepository {
    private val dao get() = database.get().favoriteChannelDao()

    /** The viewer's favorites on a portal; a kids viewer never sees adult ones added before the switch. */
    private fun rows(profileId: Long): Flow<List<FavoriteChannelEntity>> =
        session.observe(emptyList()) { viewer ->
            flow { emitAll(dao.observe(viewer.id, profileId)) }
                .map { list -> list.filterNot { viewer.kids && it.adult } }
        }.flowOn(io)

    override fun channels(profileId: Long): Flow<List<LiveChannel>> =
        rows(profileId).map { list -> list.map { it.toModel() } }

    override suspend fun getChannels(profileId: Long): List<LiveChannel> = channels(profileId).first()

    override fun homeChannels(profileId: Long): Flow<List<LiveChannel>> =
        rows(profileId).map { list -> list.filter { it.onHome }.map { it.toModel() } }

    override fun homeIds(profileId: Long): Flow<Set<String>> =
        rows(profileId).map { list -> list.filter { it.onHome }.mapTo(HashSet()) { it.channelId } }

    override suspend fun add(profileId: Long, channel: LiveChannel) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.insert(channel.toFavoriteEntity(viewerId, profileId, clock.nowMillis()))
    }

    override suspend fun remove(profileId: Long, channelId: String) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.delete(viewerId, profileId, channelId)
    }

    override suspend fun setOnHome(profileId: Long, channelId: String, onHome: Boolean) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.setOnHome(viewerId, profileId, channelId, onHome)
    }

    override suspend fun toggle(profileId: Long, channel: LiveChannel): Boolean {
        val isFavorite = getChannels(profileId).any { it.id == channel.id }
        if (isFavorite) remove(profileId, channel.id) else add(profileId, channel)
        return !isFavorite
    }
}

/** Wall-clock time, replaceable in tests. */
fun interface Clock {
    fun nowMillis(): Long
}
