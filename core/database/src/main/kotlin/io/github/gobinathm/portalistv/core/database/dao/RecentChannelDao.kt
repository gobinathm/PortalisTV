package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import io.github.gobinathm.portalistv.core.database.entity.RecentChannelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentChannelDao {
    /** A profile's recent channels, most recent first. */
    @Query("SELECT * FROM recent_channels WHERE profile_id = :profileId ORDER BY watched_at DESC")
    fun observe(profileId: Long): Flow<List<RecentChannelEntity>>

    @Query("SELECT * FROM recent_channels WHERE profile_id = :profileId ORDER BY watched_at DESC")
    suspend fun getAll(profileId: Long): List<RecentChannelEntity>

    @Upsert
    suspend fun upsert(channel: RecentChannelEntity)

    /** Keeps only the [keep] most recent channels of the profile. */
    @Query(
        """
        DELETE FROM recent_channels WHERE profile_id = :profileId AND channel_id NOT IN (
            SELECT channel_id FROM recent_channels WHERE profile_id = :profileId
            ORDER BY watched_at DESC LIMIT :keep
        )
        """,
    )
    suspend fun trim(profileId: Long, keep: Int)

    @Transaction
    suspend fun record(channel: RecentChannelEntity, keep: Int) {
        upsert(channel)
        trim(channel.profileId, keep)
    }

    @Query("DELETE FROM recent_channels WHERE profile_id = :profileId AND channel_id = :channelId")
    suspend fun delete(profileId: Long, channelId: String)
}
