package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import io.github.gobinathm.portalistv.core.database.entity.RecentChannelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentChannelDao {
    /** A viewer's recent channels, most recent first. */
    @Query("SELECT * FROM recent_channels WHERE $OWNED ORDER BY watched_at DESC")
    fun observe(viewerId: Long, profileId: Long): Flow<List<RecentChannelEntity>>

    @Query("SELECT * FROM recent_channels WHERE $OWNED ORDER BY watched_at DESC")
    suspend fun getAll(viewerId: Long, profileId: Long): List<RecentChannelEntity>

    @Upsert
    suspend fun upsert(channel: RecentChannelEntity)

    /** Keeps only the [keep] most recent channels of the viewer. */
    @Query(
        """
        DELETE FROM recent_channels WHERE $OWNED AND channel_id NOT IN (
            SELECT channel_id FROM recent_channels WHERE $OWNED
            ORDER BY watched_at DESC LIMIT :keep
        )
        """,
    )
    suspend fun trim(viewerId: Long, profileId: Long, keep: Int)

    @Transaction
    suspend fun record(channel: RecentChannelEntity, keep: Int) {
        upsert(channel)
        trim(channel.viewerId, channel.profileId, keep)
    }

    @Query("DELETE FROM recent_channels WHERE $OWNED AND channel_id = :channelId")
    suspend fun delete(viewerId: Long, profileId: Long, channelId: String)
}
