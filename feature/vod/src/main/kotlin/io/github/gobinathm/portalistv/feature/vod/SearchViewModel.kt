package io.github.gobinathm.portalistv.feature.vod

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.common.log.Log
import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.RecentChannelsRepository
import io.github.gobinathm.portalistv.core.data.image.PortalImages
import io.github.gobinathm.portalistv.core.data.source.ContentSources
import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.VodItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** One kind of result: what was found so far, whether more is on its way, and whether asking failed. */
data class SearchSection<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

data class SearchUiState(
    val query: String = "",
    val channels: SearchSection<LiveChannel> = SearchSection(),
    val titles: SearchSection<VodItem> = SearchSection(),
)

/** Looks for live channels and on-demand titles at once; either half can fail without the other. */
@HiltViewModel
@Suppress("LongParameterList") // Injected collaborators; each is a separate concern.
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ProfileRepository,
    private val sources: ContentSources,
    private val settings: SettingsRepository,
    private val images: PortalImages,
    private val recents: RecentChannelsRepository,
    private val seen: VodItems,
) : ViewModel() {
    private val profileId: Long = savedStateHandle[ARG_PROFILE_ID] ?: 0L

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val _imageLoader = MutableStateFlow<ImageLoader?>(null)
    val imageLoader: StateFlow<ImageLoader?> = _imageLoader.asStateFlow()

    private var portal: PortalSearch? = null
    private var pages: PagedItems<VodItem>? = null
    private var channelsJob: Job? = null
    private var titlesJob: Job? = null

    init {
        // While the search is being typed. A search joins this, and starting another one doesn't stop it.
        viewModelScope.launch {
            try {
                portal().prepare()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                // The search asks again, and says so if that fails too.
                Log.w(TAG, e) { "The channel list could not be loaded ahead" }
            }
        }
    }

    fun search(text: String) {
        channelsJob?.cancel()
        titlesJob?.cancel()
        pages = null
        _state.value = SearchUiState(text.trim(), SearchSection(loading = true), SearchSection(loading = true))
        searchChannels()
        loadTitles()
    }

    fun retry() = search(_state.value.query)

    /** Called with the last title on screen: loads more when near the end. */
    fun onTitlesShown(lastIndex: Int) {
        if (titlesJob?.isActive != true && pages?.needsMore(lastIndex) == true) loadTitles()
    }

    /**
     * Makes [channel] the latest of the recently watched ones, then calls [play]. The player finds it
     * there: a search result doesn't say which page of which category it is on.
     */
    fun openChannel(channel: LiveChannel, play: () -> Unit) {
        viewModelScope.launch {
            recents.record(profileId, channel)
            play()
        }
    }

    private fun searchChannels() {
        val query = _state.value.query
        channelsJob = viewModelScope.launch {
            val section = try {
                SearchSection(portal().channels(query))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, e) { "Channels could not be searched" }
                SearchSection(failed = true)
            }
            _state.update { it.copy(channels = section) }
        }
    }

    private fun loadTitles() {
        val query = _state.value.query
        titlesJob = viewModelScope.launch {
            val section = try {
                val search = portal()
                val found = search.moreTitles(pages ?: search.titles(), query).also { pages = it }
                seen.remember(found.items)
                SearchSection(found.items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, e) { "Titles could not be searched" }
                val items = _state.value.titles.items
                SearchSection(items, failed = items.isEmpty())
            }
            _state.update { it.copy(titles = section) }
        }
    }

    private suspend fun portal(): PortalSearch {
        portal?.let { return it }
        val profile = repository.get(profileId) ?: throw IOException("The profile is gone")
        _imageLoader.value = images.loader(profile)
        val showAdult = settings.settings.first().showAdultContent
        // Channels and titles both start here; whichever comes first makes the one they share.
        return portal ?: PortalSearch(sources.forProfile(profile), showAdult).also { portal = it }
    }

    companion object {
        const val ARG_PROFILE_ID = "profileId"
        private const val TAG = "Search"
    }
}
