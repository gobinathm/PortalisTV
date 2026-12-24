package io.github.gobinathm.portalistv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** When a profile last played something from an On Demand row (a language or a category). */
@Entity(
    tableName = "watched_rows",
    primaryKeys = ["profile_id", "row_id"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profile_id", "watched_at"])],
)
data class WatchedRowEntity(
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "row_id") val rowId: String,
    @ColumnInfo(name = "watched_at") val watchedAtMillis: Long,
)
