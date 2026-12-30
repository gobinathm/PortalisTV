@file:Suppress("TooManyFunctions") // One function per group of screens, and the routes they share.

package io.github.gobinathm.portalistv

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.FAVORITES_CATEGORY
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.Programme
import io.github.gobinathm.portalistv.core.model.RECENT_CATEGORY
import io.github.gobinathm.portalistv.core.model.VodCategory
import io.github.gobinathm.portalistv.core.model.WatchProgress
import io.github.gobinathm.portalistv.feature.home.HomeActions
import io.github.gobinathm.portalistv.feature.home.HomeScreen
import io.github.gobinathm.portalistv.feature.home.HomeViewModel
import io.github.gobinathm.portalistv.feature.live.GuideScreen
import io.github.gobinathm.portalistv.feature.live.LiveScreen
import io.github.gobinathm.portalistv.feature.player.PlayerScreen
import io.github.gobinathm.portalistv.feature.profiles.editor.ProfileEditorScreen
import io.github.gobinathm.portalistv.feature.profiles.editor.ProfileEditorViewModel
import io.github.gobinathm.portalistv.feature.profiles.portals.PortalsScreen
import io.github.gobinathm.portalistv.feature.profiles.viewers.ViewerEditorScreen
import io.github.gobinathm.portalistv.feature.profiles.viewers.ViewersActions
import io.github.gobinathm.portalistv.feature.profiles.viewers.ViewersScreen
import io.github.gobinathm.portalistv.feature.settings.AboutScreen
import io.github.gobinathm.portalistv.feature.settings.ParentalGate
import io.github.gobinathm.portalistv.feature.settings.SettingsScreen
import io.github.gobinathm.portalistv.feature.vod.SearchScreen
import io.github.gobinathm.portalistv.feature.vod.VodBrowseScreen
import io.github.gobinathm.portalistv.feature.vod.VodDetailScreen
import io.github.gobinathm.portalistv.feature.vod.VodHomeActions
import io.github.gobinathm.portalistv.feature.vod.VodHomeScreen
import io.github.gobinathm.portalistv.feature.vod.VodPlayRequest
import kotlinx.serialization.Serializable

/** "Who's watching?", where the app starts. */
@Serializable
private data object ViewersRoute

/** Edits a person, or adds one when [viewerId] is 0. The name is ViewerEditorViewModel's argument key. */
@Serializable
private data class ViewerEditorRoute(val viewerId: Long = 0)

/** Settings > Portal. */
@Serializable
private data object PortalsRoute

@Serializable
private data object SettingsRoute

@Serializable
private data object AboutRoute

/**
 * Edits a portal, or sets one up when [profileId] is 0. The property name is the argument key
 * that [ProfileEditorViewModel.PROFILE_ID_ARG] reads.
 */
@Serializable
private data class ProfileEditorRoute(val profileId: Long = 0)

/** The property name is the argument key that [HomeViewModel.PROFILE_ID_ARG] reads. */
@Serializable
private data class HomeRoute(val profileId: Long)

/** Live TV opened at [categoryId]. Names match LiveViewModel's args. */
@Serializable
private data class LiveRoute(val profileId: Long, val categoryId: String = ALL_CATEGORIES)

/** The On Demand page, at the row holding [startCategoryId] if given. Names match VodHomeViewModel's args. */
@Serializable
private data class VodHomeRoute(val profileId: Long, val startCategoryId: String? = null)

/**
 * On demand opened at [categoryId], among its language's categories if [groupKey] is given (all of them
 * without a category), or showing the results of [search].
 * Names match VodBrowseViewModel's args.
 */
@Serializable
private data class VodRoute(
    val profileId: Long,
    val categoryId: String = ALL_CATEGORIES,
    val groupKey: String? = null,
    val search: String? = null,
)

/** Search over channels and titles. The name matches SearchViewModel's arg. */
@Serializable
private data class SearchRoute(val profileId: Long)

/** Names match VodDetailViewModel's args. */
@Serializable
private data class VodDetailRoute(val profileId: Long, val itemId: String)

/** Plays a movie or an episode. Names match VodRequest's args in the player. */
@Serializable
private data class VodPlayerRoute(
    val profileId: Long,
    val vodItemId: String,
    val vodSeasonId: String?,
    val vodEpisodeId: String?,
    val vodPlaybackRef: String?,
    val vodTitle: String,
    val vodSubtitle: String?,
    val vodPosterUrl: String?,
    val vodIsSeries: Boolean,
    val vodStartOver: Boolean = false,
    val vodIsCatchup: Boolean = false,
)

private fun VodPlayRequest.toRoute(profileId: Long) = VodPlayerRoute(
    profileId = profileId,
    vodItemId = playback.itemId,
    vodSeasonId = playback.seasonId,
    vodEpisodeId = playback.episodeId,
    vodPlaybackRef = playback.playbackRef,
    vodTitle = item.title,
    vodSubtitle = subtitle,
    vodPosterUrl = item.posterUrl,
    vodIsSeries = item.isSeries,
    vodStartOver = startOver,
)

private fun WatchProgress.toRoute(profileId: Long) = VodPlayerRoute(
    profileId = profileId,
    vodItemId = playback.itemId,
    vodSeasonId = playback.seasonId,
    vodEpisodeId = playback.episodeId,
    vodPlaybackRef = playback.playbackRef,
    vodTitle = title,
    vodSubtitle = subtitle,
    vodPosterUrl = posterUrl,
    vodIsSeries = isSeries,
)

/** A past programme on [channel], which plays like a movie. */
private fun catchupRoute(profileId: Long, channel: LiveChannel, programme: Programme, catchupRef: String) =
    VodPlayerRoute(
        profileId = profileId,
        vodItemId = catchupRef,
        vodSeasonId = null,
        vodEpisodeId = null,
        vodPlaybackRef = null,
        vodTitle = programme.title,
        vodSubtitle = channel.name,
        vodPosterUrl = null,
        vodIsSeries = false,
        vodIsCatchup = true,
    )

/** A category as a TV guide. Names match LiveViewModel's args, which the guide shares. */
@Serializable
private data class GuideRoute(val profileId: Long, val categoryId: String)

/** Plays [channelId], zapping within [categoryId] starting from its [page]. Names match PlayerViewModel's args. */
@Serializable
private data class PlayerRoute(val profileId: Long, val categoryId: String, val page: Int, val channelId: String)

/** How long one screen fades into the next; what NavHost does on its own. */
private const val FADE_MS = 700

private typealias ScreenChange = AnimatedContentTransitionScope<NavBackStackEntry>

/**
 * To or from the player. Video has a surface of its own that can't fade, and drawing the next screen
 * while the video still runs drops frames, so these changes are a plain cut.
 */
private val ScreenChange.isPlayer: Boolean
    get() = listOf(initialState, targetState).any {
        it.destination.hasRoute<PlayerRoute>() || it.destination.hasRoute<VodPlayerRoute>()
    }

private fun ScreenChange.enter(): EnterTransition = if (isPlayer) EnterTransition.None else fadeIn(tween(FADE_MS))

private fun ScreenChange.exit(): ExitTransition = if (isPlayer) ExitTransition.None else fadeOut(tween(FADE_MS))

/** The app's screens. Feature modules never navigate themselves; they report intents here. */
@Composable
fun PortalisNavHost() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = ViewersRoute,
        // Going back uses these too.
        enterTransition = { enter() },
        exitTransition = { exit() },
    ) {
        viewers(navController)
        settings(navController)
        home(navController)
        liveTv(navController)
        onDemand(navController)
    }
}

/** The On Demand page, at [category]'s row. An adult category has none and opens its posters. */
private fun NavController.openVodCategory(profileId: Long, category: VodCategory) = when {
    category.id == ALL_CATEGORIES -> navigate(VodHomeRoute(profileId))
    category.adult -> navigate(VodRoute(profileId, category.id))
    else -> navigate(VodHomeRoute(profileId, startCategoryId = category.id))
}

private fun NavGraphBuilder.home(navController: NavController) {
    composable<HomeRoute> { entry ->
        val profileId = entry.toRoute<HomeRoute>().profileId
        HomeScreen(
            HomeActions(
                onOpenCategory = { category -> navController.navigate(LiveRoute(profileId, category.id)) },
                onPlayFavorite = { channel ->
                    navController.navigate(
                        PlayerRoute(profileId, FAVORITES_CATEGORY, page = 1, channelId = channel.id),
                    )
                },
                onPlayRecent = { channel ->
                    navController.navigate(
                        PlayerRoute(profileId, RECENT_CATEGORY, page = 1, channelId = channel.id),
                    )
                },
                onPlayChannel = { channel, categoryId ->
                    navController.navigate(PlayerRoute(profileId, categoryId, page = 1, channelId = channel.id))
                },
                onResume = { progress -> navController.navigate(progress.toRoute(profileId)) },
                onOpenTitle = { title -> navController.navigate(VodDetailRoute(profileId, title.id)) },
                onOpenVodCategory = { category -> navController.openVodCategory(profileId, category) },
                onOpenVodGroup = { key -> navController.navigate(VodRoute(profileId, groupKey = key)) },
                onSearch = { navController.navigate(SearchRoute(profileId)) },
                onSwitchProfile = { navController.popBackStack() },
                onSettings = { navController.navigate(SettingsRoute) },
                onEditProfile = { navController.navigate(ProfileEditorRoute(profileId)) },
            ),
        )
    }
}

private const val KEY_REOPEN = "reopen"

/** Opens Home afresh for whoever was watching, after the portal behind it changed. */
private fun NavController.reopenHome() {
    getBackStackEntry<ViewersRoute>().savedStateHandle[KEY_REOPEN] = true
    popBackStack<ViewersRoute>(inclusive = false)
}

private fun NavGraphBuilder.viewers(navController: NavController) {
    composable<ViewersRoute> { entry ->
        val reopen by entry.savedStateHandle.getStateFlow(KEY_REOPEN, false).collectAsStateWithLifecycle()
        ViewersScreen(
            ViewersActions(
                onOpenHome = { portalId -> navController.navigate(HomeRoute(portalId)) },
                onEditViewer = { id -> navController.navigate(ViewerEditorRoute(id)) },
                onSetUpPortal = { navController.navigate(ProfileEditorRoute()) },
                onSettings = { navController.navigate(SettingsRoute) },
            ),
            reopen = reopen,
            onReopened = { entry.savedStateHandle[KEY_REOPEN] = false },
        )
    }
    composable<ViewerEditorRoute> {
        ParentalGate(onLeave = { navController.popBackStack() }) {
            ViewerEditorScreen(onDone = { navController.popBackStack() })
        }
    }
}

private fun NavGraphBuilder.settings(navController: NavController) {
    composable<SettingsRoute> {
        ParentalGate(onLeave = { navController.popBackStack() }) {
            SettingsScreen(
                version = BuildConfig.VERSION_NAME,
                onPortal = { navController.navigate(PortalsRoute) },
                onAbout = { navController.navigate(AboutRoute) },
            )
        }
    }
    composable<AboutRoute> { AboutScreen(version = BuildConfig.VERSION_NAME) }
    composable<PortalsRoute> {
        ParentalGate(onLeave = { navController.popBackStack() }) {
            PortalsScreen(
                onEdit = { id -> navController.navigate(ProfileEditorRoute(id)) },
                onChanged = navController::reopenHome,
            )
        }
    }
    composable<ProfileEditorRoute> {
        ParentalGate(onLeave = { navController.popBackStack() }) {
            ProfileEditorScreen(
                onDone = navController::reopenHome,
                onDiscard = { navController.popBackStack() },
            )
        }
    }
}

private fun NavGraphBuilder.liveTv(navController: NavController) {
    composable<LiveRoute> { entry ->
        val profileId = entry.toRoute<LiveRoute>().profileId
        LiveScreen(
            onPlay = { channel, categoryId, page ->
                navController.navigate(PlayerRoute(profileId, categoryId, page, channel.id))
            },
            onOpenGuide = { categoryId -> navController.navigate(GuideRoute(profileId, categoryId)) },
        )
    }
    composable<GuideRoute> { entry ->
        val profileId = entry.toRoute<GuideRoute>().profileId
        GuideScreen(
            onPlay = { channel, categoryId, page ->
                navController.navigate(PlayerRoute(profileId, categoryId, page, channel.id))
            },
            onPlayPast = { channel, programme ->
                programme.catchupRef?.let {
                    navController.navigate(catchupRoute(profileId, channel, programme, it))
                }
            },
        )
    }
    composable<PlayerRoute> {
        PlayerScreen(onExit = { navController.popBackStack() })
    }
}

private fun NavGraphBuilder.onDemand(navController: NavController) {
    composable<VodHomeRoute> { entry ->
        val profileId = entry.toRoute<VodHomeRoute>().profileId
        VodHomeScreen(
            VodHomeActions(
                onOpen = { item -> navController.navigate(VodDetailRoute(profileId, item.id)) },
                onResume = { progress -> navController.navigate(progress.toRoute(profileId)) },
                onAllCategories = { navController.navigate(VodRoute(profileId)) },
                onSearch = { text -> navController.navigate(VodRoute(profileId, search = text)) },
                onSeeAll = { row -> navController.navigate(VodRoute(profileId, row.categoryId, row.groupKey)) },
            ),
        )
    }
    composable<VodRoute> { entry ->
        val profileId = entry.toRoute<VodRoute>().profileId
        VodBrowseScreen(onOpen = { item -> navController.navigate(VodDetailRoute(profileId, item.id)) })
    }
    composable<SearchRoute> { entry ->
        val profileId = entry.toRoute<SearchRoute>().profileId
        SearchScreen(
            // The search puts the channel first among the recent ones, so that's where it plays from.
            onPlayChannel = { channel ->
                navController.navigate(PlayerRoute(profileId, RECENT_CATEGORY, page = 1, channelId = channel.id))
            },
            onOpenTitle = { item -> navController.navigate(VodDetailRoute(profileId, item.id)) },
            onExit = { navController.popBackStack() },
        )
    }
    composable<VodDetailRoute> { entry ->
        val profileId = entry.toRoute<VodDetailRoute>().profileId
        VodDetailScreen(onPlay = { request -> navController.navigate(request.toRoute(profileId)) })
    }
    composable<VodPlayerRoute> {
        PlayerScreen(onExit = { navController.popBackStack() })
    }
}
