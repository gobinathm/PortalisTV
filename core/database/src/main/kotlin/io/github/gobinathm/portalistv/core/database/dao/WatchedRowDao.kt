package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.gobinathm.portalistv.core.database.entity.WatchedRowEntity

@Dao
interface WatchedRowDao {
    /** The ids of the [limit] rows a profile watched from last, most recent first. */
    @Query("SELECT row_id FROM watched_rows WHERE profile_id = :profileId ORDER BY watched_at DESC LIMIT :limit")
    suspend fun recent(profileId: Long, limit: Int): List<String>

    @Upsert
    suspend fun upsert(row: WatchedRowEntity)
}
