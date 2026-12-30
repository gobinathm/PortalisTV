package io.github.gobinathm.portalistv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import io.github.gobinathm.portalistv.core.model.VodItem

/**
 * A movie or series on a profile's My list. The whole item is kept: portals have no call for a
 * single item, so this is what opens its page after the app restarts.
 */
@Entity(
    tableName = "watchlist",
    primaryKeys = ["profile_id", "item_id"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profile_id", "added_at"])],
)
data class WatchlistEntity(
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "item_id") val itemId: String,
    val title: String,
    val description: String?,
    @ColumnInfo(name = "poster_url") val posterUrl: String?,
    val year: String?,
    val rating: String?,
    val genres: String?,
    val director: String?,
    val actors: String?,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int?,
    @ColumnInfo(name = "is_series") val isSeries: Boolean,
    val adult: Boolean,
    @ColumnInfo(name = "playback_ref") val playbackRef: String?,
    @ColumnInfo(name = "added_at") val addedAtMillis: Long,
)

fun WatchlistEntity.toModel() = VodItem(
    id = itemId,
    title = title,
    description = description,
    posterUrl = posterUrl,
    year = year,
    rating = rating,
    genres = genres,
    director = director,
    actors = actors,
    durationMinutes = durationMinutes,
    isSeries = isSeries,
    adult = adult,
    playbackRef = playbackRef,
)

fun VodItem.toWatchlistEntity(profileId: Long, addedAtMillis: Long) = WatchlistEntity(
    profileId = profileId,
    itemId = id,
    title = title,
    description = description,
    posterUrl = posterUrl,
    year = year,
    rating = rating,
    genres = genres,
    director = director,
    actors = actors,
    durationMinutes = durationMinutes,
    isSeries = isSeries,
    adult = adult,
    playbackRef = playbackRef,
    addedAtMillis = addedAtMillis,
)
