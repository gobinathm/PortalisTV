package io.github.gobinathm.portalistv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import io.github.gobinathm.portalistv.core.model.LiveChannel

/**
 * A live channel the profile watched recently. Like a favorite, the whole channel is kept, so
 * Home's row plays it without asking the portal first.
 */
@Entity(
    tableName = "recent_channels",
    primaryKeys = ["profile_id", "channel_id"],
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
data class RecentChannelEntity(
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "channel_id") val channelId: String,
    val name: String,
    val number: Int?,
    @ColumnInfo(name = "logo_url") val logoUrl: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    val adult: Boolean,
    @ColumnInfo(name = "playback_ref") val playbackRef: String,
    @ColumnInfo(name = "watched_at") val watchedAtMillis: Long,
)

fun RecentChannelEntity.toModel() = LiveChannel(
    id = channelId,
    name = name,
    number = number,
    logoUrl = logoUrl,
    categoryId = categoryId,
    adult = adult,
    playbackRef = playbackRef,
)

fun LiveChannel.toRecentEntity(profileId: Long, watchedAtMillis: Long) = RecentChannelEntity(
    profileId = profileId,
    channelId = id,
    name = name,
    number = number,
    logoUrl = logoUrl,
    categoryId = categoryId,
    adult = adult,
    playbackRef = playbackRef,
    watchedAtMillis = watchedAtMillis,
)
