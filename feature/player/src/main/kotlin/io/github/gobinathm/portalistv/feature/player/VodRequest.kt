package io.github.gobinathm.portalistv.feature.player

import androidx.lifecycle.SavedStateHandle
import io.github.gobinathm.portalistv.core.model.VodPlayback

/**
 * A movie, episode or past programme to play, from the navigation arguments. Names match the app's
 * route properties.
 */
internal data class VodRequest(
    val playback: VodPlayback,
    val title: VodTitle,
    val posterUrl: String?,
    val isSeries: Boolean,
    /** Play from the beginning even if it was watched part-way. */
    val startOver: Boolean,
    /** A past programme from the guide: its item id is a `Programme.catchupRef`, and it isn't kept for resuming. */
    val isCatchup: Boolean = false,
) {
    companion object {
        const val ARG_ITEM_ID = "vodItemId"
        const val ARG_SEASON_ID = "vodSeasonId"
        const val ARG_EPISODE_ID = "vodEpisodeId"
        const val ARG_PLAYBACK_REF = "vodPlaybackRef"
        const val ARG_TITLE = "vodTitle"
        const val ARG_SUBTITLE = "vodSubtitle"
        const val ARG_POSTER_URL = "vodPosterUrl"
        const val ARG_IS_SERIES = "vodIsSeries"
        const val ARG_START_OVER = "vodStartOver"
        const val ARG_IS_CATCHUP = "vodIsCatchup"

        /** Null for live TV, which has no on-demand item. */
        fun from(args: SavedStateHandle): VodRequest? {
            val itemId = args.get<String>(ARG_ITEM_ID) ?: return null
            return VodRequest(
                playback = VodPlayback(itemId, args[ARG_SEASON_ID], args[ARG_EPISODE_ID], args[ARG_PLAYBACK_REF]),
                title = VodTitle(args[ARG_TITLE] ?: "", args[ARG_SUBTITLE]),
                posterUrl = args[ARG_POSTER_URL],
                isSeries = args[ARG_IS_SERIES] ?: false,
                startOver = args[ARG_START_OVER] ?: false,
                isCatchup = args[ARG_IS_CATCHUP] ?: false,
            )
        }
    }
}
