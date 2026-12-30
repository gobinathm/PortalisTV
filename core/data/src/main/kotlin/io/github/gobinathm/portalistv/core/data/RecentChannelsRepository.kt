package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.data.di.IoDispatcher
import io.github.gobinathm.portalistv.core.database.PortalisDatabase
import io.github.gobinathm.portalistv.core.database.entity.toModel
import io.github.gobinathm.portalistv.core.database.entity.toRecentEntity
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

/** The live channels whoever is watching ([ViewerSession]) saw last, newest first, at most [RECENT_CHANNELS_KEPT]. */
interface RecentChannelsRepository {
    fun channels(profileId: Long): Flow<List<LiveChannel>>

    suspend fun getChannels(profileId: Long): List<LiveChannel>

    /** Puts [channel] first, dropping the oldest beyond the limit. */
    suspend fun record(profileId: Long, channel: LiveChannel)

    suspend fun remove(profileId: Long, channelId: String)
}

const val RECENT_CHANNELS_KEPT = 12

@Singleton
class LocalRecentChannelsRepository @Inject constructor(
    // Lazy for the same reason as in LocalProfileRepository: opening the database needs the Keystore.
    private val database: dagger.Lazy<PortalisDatabase>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    private val session: ViewerSession,
    private val clock: Clock,
) : RecentChannelsRepository {
    private val dao get() = database.get().recentChannelDao()

    override fun channels(profileId: Long): Flow<List<LiveChannel>> =
        session.observe(emptyList()) { viewer ->
            // A kids viewer never sees adult channels watched before the switch.
            flow { emitAll(dao.observe(viewer.id, profileId)) }
                .map { list -> list.filterNot { viewer.kids && it.adult }.map { it.toModel() } }
        }.flowOn(io)

    override suspend fun getChannels(profileId: Long): List<LiveChannel> = channels(profileId).first()

    override suspend fun record(profileId: Long, channel: LiveChannel) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.record(channel.toRecentEntity(viewerId, profileId, clock.nowMillis()), RECENT_CHANNELS_KEPT)
    }

    override suspend fun remove(profileId: Long, channelId: String) = withContext(io) {
        val viewerId = session.current()?.id ?: return@withContext
        dao.delete(viewerId, profileId, channelId)
    }
}
