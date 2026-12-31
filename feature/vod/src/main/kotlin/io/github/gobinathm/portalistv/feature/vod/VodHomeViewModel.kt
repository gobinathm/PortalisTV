package io.github.gobinathm.portalistv.feature.vod

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.common.log.Log
import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.WatchProgressRepository
import io.github.gobinathm.portalistv.core.data.WatchedRowsRepository
import io.github.gobinathm.portalistv.core.data.WatchlistRepository
import io.github.gobinathm.portalistv.core.data.image.PortalImages
import io.github.gobinathm.portalistv.core.data.source.ContentSources
import io.github.gobinathm.portalistv.core.model.ALL_CATEGORIES
import io.github.gobinathm.portalistv.core.model.ContentSource
import io.github.gobinathm.portalistv.core.model.VodItem
import io.github.gobinathm.portalistv.core.model.WatchProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import javax.inject.Inject

/** A row of the On Demand page; [items] is null until its titles are loaded. */
data class VodRow(val source: VodRowSource, val items: List<VodItem>? = null, val failed: Boolean = false)

data class VodHomeUiState(
    val loading: Boolean = true,
    /** The categories couldn't be loaded; [VodHomeViewModel.retry] repeats it. */
    val failed: Boolean = false,
    /** Movies and episodes started and not finished, most recent first. */
    val continueWatching: List<WatchProgress> = emptyList(),
    /** The titles on My list, most recently added first; a row of its own when there are any. */
    val myList: List<VodItem> = emptyList(),
    /** Recently added first, then a row per category; those found empty are left out. */
    val rows: List<VodRow> = emptyList(),
    /** Ids of the titles on My list, for the hold-OK menu. */
    val myListIds: Set<String> = emptySet(),
    /** The row the page opens at, for a language picked on Home; null opens it at the top. */
    val startRowId: String? = null,
) {
    /** Where [startRowId] is in the page's list, which has Continue watching and My list above [rows]. */
    val startIndex: Int
        get() {
            val index = rows.indexOfFirst { it.source.id == startRowId }
            return if (index < 0) 0 else index + listOf(continueWatching, myList).count { it.isNotEmpty() }
        }

    /** Where the row of [card], as [CardFocus] keeps it, is in the page's list; -1 when it isn't there. */
    fun indexOfCard(card: String?): Int = buildList {
        if (continueWatching.isNotEmpty()) add(CONTINUE_ROW)
        if (myList.isNotEmpty()) add(VodHomeViewModel.MY_LIST_ROW)
        rows.forEach { add(it.source.id) }
    }.indexOfFirst { isInRow(card, it) }
}

/**
 * The On Demand page: what to continue, My list, what's new, and a row per category. Rows load
 * when the page reaches them, so opening it costs a few requests however many categories there are.
 */
@HiltViewModel
@Suppress("LongParameterList") // Injected collaborators; each is a separate concern.
class VodHomeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ProfileRepository,
    private val sources: ContentSources,
    private val images: PortalImages,
    private val seen: VodItems,
    private val watchProgress: WatchProgressRepository,
    private val watchlist: WatchlistRepository,
    private val watchedRows: WatchedRowsRepository,
) : ViewModel() {
    private val profileId: Long = savedStateHandle[ARG_PROFILE_ID] ?: 0L

    private val startCategoryId: String? = savedStateHandle[ARG_START_CATEGORY_ID]

    private val _state = MutableStateFlow(VodHomeUiState())
    val state: StateFlow<VodHomeUiState> = _state.asStateFlow()

    private val _imageLoader = MutableStateFlow<ImageLoader?>(null)

    /** Loads posters through the profile's connection settings; null until the profile is read. */
    val imageLoader: StateFlow<ImageLoader?> = _imageLoader.asStateFlow()

    private var source: ContentSource? = null
    private val loadingRows = mutableSetOf<String>()

    /** Rows load side by side, but a portal isn't sent more than a couple of requests at once. */
    private val requests = Semaphore(MAX_REQUESTS)

    init {
        loadRows()
        viewModelScope.launch {
            watchProgress.continueWatching(profileId).collect { list ->
                _state.update { it.copy(continueWatching = list) }
            }
        }
        viewModelScope.launch {
            watchlist.items(profileId).collect { list -> _state.update { it.withMyList(list) } }
        }
    }

    /** Loads the categories again, after they failed. */
    fun retry() = loadRows()

    private fun loadRows() {
        _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                val profile = repository.get(profileId) ?: return@launch
                _imageLoader.value = images.loader(profile)
                val contentSource = sources.forProfile(profile).also { source = it }
                val categories = contentSource.vodCategories()
                val portalRows = categoryRows(categories, watchedRows.recent(profileId))
                val recent = VodRowSource(RECENT_ROW, "", ALL_CATEGORIES)
                // Known before the page shows, so these rows don't push the others down afterwards.
                val myList = watchlist.items(profileId).first()
                val continueWatching = watchProgress.continueWatching(profileId).first()
                _state.update { state ->
                    state.withMyList(myList).copy(
                        loading = false,
                        continueWatching = continueWatching,
                        rows = (listOf(recent) + portalRows).map { VodRow(it) },
                        startRowId = startCategoryId?.let { rowOf(categories, it)?.id },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, e) { "On-demand categories could not be loaded" }
                _state.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    /** The page shows this row, or is about to: loads it and the next one. */
    fun onRowReached(rowId: String) {
        val rows = _state.value.rows
        val index = rows.indexOfFirst { it.source.id == rowId }
        if (index < 0) return
        rows.drop(index).take(1 + ROWS_AHEAD).filter { it.items == null && !it.failed }.forEach { loadRow(it.source) }
    }

    /** Loads one row again, after it failed. */
    fun retryRow(rowId: String) {
        val row = _state.value.rows.firstOrNull { it.source.id == rowId && it.failed } ?: return
        updateRow(rowId) { it.copy(failed = false) }
        loadRow(row.source)
    }

    private fun loadRow(row: VodRowSource) {
        val contentSource = source ?: return
        if (!loadingRows.add(row.id)) return
        viewModelScope.launch {
            try {
                val page = requests.withPermit { contentSource.vodItems(row.categoryId, page = 1) }
                // Adult titles stay out of the rows even when shown elsewhere: rows ask for no PIN.
                val items = page.items.filter { !it.adult }.distinctBy { it.id }.take(ITEMS_PER_ROW)
                seen.remember(items, row.watchedId)
                updateRow(row.id) { it.copy(items = items) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, e) { "On-demand row ${row.id} could not be loaded" }
                updateRow(row.id) { it.copy(failed = true) }
            } finally {
                loadingRows -= row.id
            }
        }
    }

    /** My list as a row; kept in [seen] so a title opens. Adult titles stay out, as in the other rows. */
    private fun VodHomeUiState.withMyList(list: List<VodItem>): VodHomeUiState {
        seen.remember(list)
        return copy(myList = list.filter { !it.adult }, myListIds = list.mapTo(HashSet()) { it.id })
    }

    /** Changes a row; one that turns out empty is dropped. */
    private fun updateRow(rowId: String, change: (VodRow) -> VodRow) = _state.update { state ->
        val rows = state.rows.map { if (it.source.id == rowId) change(it) else it }
        state.copy(rows = rows.filterNot { it.items?.isEmpty() == true })
    }

    /** Adds [item] to My list, or takes it off. */
    fun toggleMyList(item: VodItem) {
        viewModelScope.launch {
            if (item.id in _state.value.myListIds) {
                watchlist.remove(profileId, item.id)
            } else {
                watchlist.add(profileId, item)
            }
        }
    }

    /** Takes a movie or series off Continue watching; its saved position goes too. */
    fun removeFromContinueWatching(progress: WatchProgress) {
        viewModelScope.launch { watchProgress.forget(profileId, progress.playback.itemId) }
    }

    /** What's known of a title in Continue watching, if it was seen in a list since the app started. */
    fun details(progress: WatchProgress): VodItem? = seen[progress.playback.itemId]

    companion object {
        const val ARG_PROFILE_ID = "profileId"
        const val ARG_START_CATEGORY_ID = "startCategoryId"

        /** The id of the Recently added row, the newest of every category. */
        const val RECENT_ROW = "recent"
        const val MY_LIST_ROW = "my-list"
        const val ITEMS_PER_ROW = 20
        private const val TAG = "VodHome"
        private const val MAX_REQUESTS = 2
        private const val ROWS_AHEAD = 1
    }
}
