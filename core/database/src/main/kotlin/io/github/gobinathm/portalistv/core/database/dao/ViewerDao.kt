package io.github.gobinathm.portalistv.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import io.github.gobinathm.portalistv.core.database.entity.ViewerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ViewerDao {
    /** Everyone, in the order they were added. */
    @Query("SELECT * FROM viewers ORDER BY id")
    fun observeAll(): Flow<List<ViewerEntity>>

    @Query("SELECT * FROM viewers WHERE id = :id")
    suspend fun get(id: Long): ViewerEntity?

    @Query("SELECT * FROM viewers WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): ViewerEntity?

    /** @return the new row id. Fails if a viewer with the same uuid exists. */
    @Insert
    suspend fun insert(viewer: ViewerEntity): Long

    /** @return the number of rows updated: 0 if the viewer no longer exists. */
    @Update
    suspend fun update(viewer: ViewerEntity): Int

    /** Their history and lists go too, through the foreign keys. */
    @Query("DELETE FROM viewers WHERE id = :id")
    suspend fun delete(id: Long)
}
