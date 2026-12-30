package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.common.log.Log
import io.github.gobinathm.portalistv.core.data.ActivePortal
import io.github.gobinathm.portalistv.core.data.ParentalLock
import io.github.gobinathm.portalistv.core.data.PinResult
import io.github.gobinathm.portalistv.core.data.ViewerRepository
import io.github.gobinathm.portalistv.core.data.ViewerSession
import io.github.gobinathm.portalistv.core.model.Viewer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ViewersUiState(
    val content: ViewersContent = ViewersContent.Loading,
    /** Leaving a kids viewer for this one waits for the parental PIN, with the last try's outcome. */
    val pinFor: Viewer? = null,
    val pinResult: PinResult? = null,
    /** The portal whose Home to open now; cleared once that has happened. */
    val openHome: Long? = null,
)

sealed interface ViewersContent {
    data object Loading : ViewersContent

    /** Nothing is set up yet, or the last portal was deleted. */
    data object NoPortal : ViewersContent

    data class Loaded(val viewers: List<Viewer>) : ViewersContent

    /** The database exists but cannot be decrypted. */
    data object Unavailable : ViewersContent
}

/** "Who's watching?": the app's first screen, skipped when there is only one viewer to choose. */
@HiltViewModel
class ViewersViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val activePortal: ActivePortal,
    private val session: ViewerSession,
    private val parentalLock: ParentalLock,
    repository: ViewerRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ViewersUiState())
    val state: StateFlow<ViewersUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(activePortal.portal, repository.viewers) { portal, viewers ->
                if (portal == null) ViewersContent.NoPortal else ViewersContent.Loaded(viewers)
            }
                .catch { e ->
                    Log.e(TAG, e) { "Viewers could not be loaded" }
                    emit(ViewersContent.Unavailable)
                }
                .collect(::show)
        }
    }

    private suspend fun show(content: ViewersContent) {
        // Skipping happens once per app start, or once the first viewer has been added: after
        // that the viewer came here on purpose, from Home.
        val viewers = (content as? ViewersContent.Loaded)?.viewers.orEmpty()
        val startHandled = savedStateHandle.get<Boolean>(KEY_START_HANDLED) == true
        if (viewers.isNotEmpty() && !startHandled) {
            savedStateHandle[KEY_START_HANDLED] = true
            viewers.singleOrNull()?.let { enter(it) }
        }
        _state.update { it.copy(content = content) }
    }

    fun open(viewer: Viewer) {
        viewModelScope.launch {
            if (session.needsPin(viewer)) {
                _state.update { it.copy(pinFor = viewer, pinResult = null) }
            } else {
                enter(viewer)
            }
        }
    }

    fun submitPin(pin: String) {
        val viewer = _state.value.pinFor ?: return
        viewModelScope.launch {
            val result = parentalLock.check(pin)
            _state.update { it.copy(pinResult = result) }
            if (result == PinResult.Correct) {
                cancelPin()
                enter(viewer)
            }
        }
    }

    fun cancelPin() = _state.update { it.copy(pinFor = null, pinResult = null) }

    /** Back to Home for whoever was watching, e.g. after the portal was changed in Settings. */
    fun reopen() {
        viewModelScope.launch { session.current()?.let { enter(it) } }
    }

    fun onHomeOpened() = _state.update { it.copy(openHome = null) }

    private suspend fun enter(viewer: Viewer) {
        val portal = activePortal.current() ?: return
        session.open(viewer)
        _state.update { it.copy(openHome = portal.id) }
    }

    private companion object {
        const val TAG = "Viewers"
        const val KEY_START_HANDLED = "startHandled"
    }
}
