package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.gobinathm.portalistv.core.database.entity.WatchProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchProgressDao {
    /** Everything a viewer has watched, most recent first. */
    @Query("SELECT * FROM watch_progress WHERE $OWNED ORDER BY updated_at DESC")
    fun observe(viewerId: Long, profileId: Long): Flow<List<WatchProgressEntity>>

    /** One movie's entry, or every episode of a series. */
    @Query(
        "SELECT * FROM watch_progress WHERE $OWNED AND item_id = :itemId ORDER BY updated_at DESC",
    )
    fun observeItem(viewerId: Long, profileId: Long, itemId: String): Flow<List<WatchProgressEntity>>

    @Query(
        "SELECT * FROM watch_progress " +
            "WHERE $OWNED AND item_id = :itemId AND episode_key = :episodeKey",
    )
    suspend fun get(viewerId: Long, profileId: Long, itemId: String, episodeKey: String): WatchProgressEntity?

    @Upsert
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE $OWNED AND item_id = :itemId")
    suspend fun deleteItem(viewerId: Long, profileId: Long, itemId: String)

    @Query("DELETE FROM watch_progress WHERE viewer_id = :viewerId")
    suspend fun deleteViewer(viewerId: Long)

    @Query("DELETE FROM watch_progress WHERE profile_id = :profileId")
    suspend fun deleteAll(profileId: Long)
}
