package io.github.gobinathm.portalistv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.gobinathm.portalistv.core.model.Viewer
import io.github.gobinathm.portalistv.core.model.ViewerAvatar

/** A person who uses the app; what they watched and saved refers to this. */
@Entity(tableName = "viewers", indices = [Index(value = ["uuid"], unique = true)])
data class ViewerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val uuid: String,
    val name: String,
    val avatar: String,
    val kids: Boolean,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
)

fun ViewerEntity.toModel() = Viewer(
    id = id,
    uuid = uuid,
    name = name,
    // A picture from a newer app version falls back to the first one.
    avatar = ViewerAvatar.entries.firstOrNull { it.name == avatar } ?: ViewerAvatar.entries.first(),
    kids = kids,
    createdAtMillis = createdAtMillis,
)

fun Viewer.toEntity() = ViewerEntity(id, uuid, name, avatar.name, kids, createdAtMillis)
