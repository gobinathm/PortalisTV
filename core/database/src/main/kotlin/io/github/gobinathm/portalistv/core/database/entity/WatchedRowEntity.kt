package io.github.gobinathm.portalistv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** When a viewer last played something from an On Demand row (a language or a category). */
@Entity(
    tableName = "watched_rows",
    primaryKeys = ["viewer_id", "profile_id", "row_id"],
    foreignKeys = [
        ForeignKey(
            entity = ViewerEntity::class,
            parentColumns = ["id"],
            childColumns = ["viewer_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["viewer_id", "profile_id", "watched_at"]), Index(value = ["profile_id"])],
)
data class WatchedRowEntity(
    @ColumnInfo(name = "viewer_id") val viewerId: Long,
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "row_id") val rowId: String,
    @ColumnInfo(name = "watched_at") val watchedAtMillis: Long,
)
