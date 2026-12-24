package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.data.Clock
import io.github.gobinathm.portalistv.core.data.ParentalLock
import io.github.gobinathm.portalistv.core.data.ViewerRepository
import io.github.gobinathm.portalistv.core.model.Viewer
import io.github.gobinathm.portalistv.core.model.ViewerAvatar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ViewerEditorUiState(
    /** Null while loading. */
    val draft: Viewer? = null,
    /** Someone else remains, so this viewer may be deleted. */
    val canDelete: Boolean = false,
    /** Without a parental PIN, nothing stops a child from leaving a kids viewer; the screen says so. */
    val hasPin: Boolean = false,
    /** Kids is being turned on for an existing viewer; saving clears their watch progress. */
    val becomesKids: Boolean = false,
    /** Shown only after trying to save without a name. */
    val nameMissing: Boolean = false,
    /** The editor should close: saved, deleted, or the viewer no longer exists. */
    val finished: Boolean = false,
)

@HiltViewModel
class ViewerEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ViewerRepository,
    parentalLock: ParentalLock,
    clock: Clock,
) : ViewModel() {
    private val viewerId: Long = savedStateHandle[VIEWER_ID_ARG] ?: 0L
    private var busy = false
    private var wasKids = true

    private val _state = MutableStateFlow(ViewerEditorUiState())
    val state: StateFlow<ViewerEditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val everyone = repository.viewers.first()
            val draft = if (viewerId == 0L) newViewer(everyone, clock.nowMillis()) else repository.get(viewerId)
            wasKids = draft == null || draft.id == 0L || draft.kids
            _state.value = ViewerEditorUiState(
                draft = draft,
                canDelete = viewerId != 0L && everyone.size > 1,
                hasPin = parentalLock.hasPin(),
                finished = draft == null,
            )
        }
    }

    fun update(transform: (Viewer) -> Viewer) = _state.update { state ->
        val draft = state.draft?.let(transform)
        state.copy(
            draft = draft,
            becomesKids = !wasKids && draft?.kids == true,
            nameMissing = state.nameMissing && draft?.name.isNullOrBlank(),
        )
    }

    fun save() {
        val draft = _state.value.draft?.let { it.copy(name = it.name.trim()) } ?: return
        if (draft.name.isEmpty()) {
            _state.update { it.copy(nameMissing = true) }
        } else {
            finishAfter { repository.save(draft) }
        }
    }

    fun delete() {
        if (_state.value.canDelete) finishAfter { repository.delete(viewerId) }
    }

    private fun finishAfter(change: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            change()
            _state.update { it.copy(finished = true) }
        }
    }

    companion object {
        /** Navigation argument holding the id of the viewer to edit; absent or 0 adds one. */
        const val VIEWER_ID_ARG = "viewerId"

        /** A blank viewer with a picture nobody has yet, while there are any left. */
        internal fun newViewer(everyone: List<Viewer>, nowMillis: Long): Viewer {
            val taken = everyone.mapTo(HashSet()) { it.avatar }
            return Viewer(
                uuid = UUID.randomUUID().toString(),
                name = "",
                avatar = ViewerAvatar.entries.firstOrNull { it !in taken } ?: ViewerAvatar.entries.first(),
                createdAtMillis = nowMillis,
            )
        }
    }
}
