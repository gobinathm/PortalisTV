package io.github.gobinathm.portalistv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import io.github.gobinathm.portalistv.core.model.LiveChannel

/**
 * A live channel the user marked as a favorite, per viewer and portal. The whole channel is kept so the
 * favorites list opens and zaps without asking the portal for every category. [onHome] puts it in
 * Home's Favorites row; new favorites start without it.
 */
@Entity(
    tableName = "favorite_channels",
    primaryKeys = ["viewer_id", "profile_id", "channel_id"],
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
    indices = [Index(value = ["viewer_id", "profile_id", "added_at"]), Index(value = ["profile_id"])],
)
data class FavoriteChannelEntity(
    @ColumnInfo(name = "viewer_id") val viewerId: Long,
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "channel_id") val channelId: String,
    val name: String,
    val number: Int?,
    @ColumnInfo(name = "logo_url") val logoUrl: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    val adult: Boolean,
    @ColumnInfo(name = "playback_ref") val playbackRef: String,
    @ColumnInfo(name = "added_at") val addedAtMillis: Long,
    @ColumnInfo(name = "on_home", defaultValue = "0") val onHome: Boolean = false,
)

fun FavoriteChannelEntity.toModel() = LiveChannel(
    id = channelId,
    name = name,
    number = number,
    logoUrl = logoUrl,
    categoryId = categoryId,
    adult = adult,
    playbackRef = playbackRef,
)

fun LiveChannel.toFavoriteEntity(viewerId: Long, profileId: Long, addedAtMillis: Long) = FavoriteChannelEntity(
    viewerId = viewerId,
    profileId = profileId,
    channelId = id,
    name = name,
    number = number,
    logoUrl = logoUrl,
    categoryId = categoryId,
    adult = adult,
    playbackRef = playbackRef,
    addedAtMillis = addedAtMillis,
)
