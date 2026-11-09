package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.gobinathm.portalistv.core.database.entity.WatchlistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    /** A profile's list, most recently added first. */
    @Query("SELECT * FROM watchlist WHERE profile_id = :profileId ORDER BY added_at DESC")
    fun observe(profileId: Long): Flow<List<WatchlistEntity>>

    /** Keeps the original position when an item is added again. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE profile_id = :profileId AND item_id = :itemId")
    suspend fun delete(profileId: Long, itemId: String)
}
