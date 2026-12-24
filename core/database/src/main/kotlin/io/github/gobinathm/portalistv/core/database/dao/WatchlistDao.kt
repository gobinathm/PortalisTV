package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.gobinathm.portalistv.core.database.entity.WatchlistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    /** A viewer's list, most recently added first. */
    @Query("SELECT * FROM watchlist WHERE $OWNED ORDER BY added_at DESC")
    fun observe(viewerId: Long, profileId: Long): Flow<List<WatchlistEntity>>

    /** Keeps the original position when an item is added again. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE $OWNED AND item_id = :itemId")
    suspend fun delete(viewerId: Long, profileId: Long, itemId: String)
}
