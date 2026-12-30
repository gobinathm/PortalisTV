package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.gobinathm.portalistv.core.database.entity.WatchedRowEntity

@Dao
interface WatchedRowDao {
    /** The ids of the [limit] rows a viewer watched from last, most recent first. */
    @Query("SELECT row_id FROM watched_rows WHERE $OWNED ORDER BY watched_at DESC LIMIT :limit")
    suspend fun recent(viewerId: Long, profileId: Long, limit: Int): List<String>

    @Upsert
    suspend fun upsert(row: WatchedRowEntity)
}
