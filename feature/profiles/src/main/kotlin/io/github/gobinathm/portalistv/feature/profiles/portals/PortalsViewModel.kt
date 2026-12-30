package io.github.gobinathm.portalistv.feature.profiles.portals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.data.ActivePortal
import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.usesPlainHttp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PortalSummary(
    val id: Long,
    val uuid: String,
    val name: String,
    val model: String,
    val notSecure: Boolean,
    val inUse: Boolean,
)

/** The portals set up on this device, and which one everyone watches. */
@HiltViewModel
class PortalsViewModel @Inject constructor(
    repository: ProfileRepository,
    private val activePortal: ActivePortal,
) : ViewModel() {
    /** Null until read. */
    val portals: StateFlow<List<PortalSummary>?> =
        combine(repository.profiles, activePortal.portal) { profiles, active ->
            profiles.map {
                PortalSummary(it.id, it.uuid, it.name, it.device.stbModel, it.usesPlainHttp, it.id == active?.id)
            }
        }
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _changed = MutableStateFlow(false)

    /** Another portal was chosen, so Home has to open again. */
    val changed: StateFlow<Boolean> = _changed.asStateFlow()

    fun use(portal: PortalSummary) {
        viewModelScope.launch {
            activePortal.use(portal.uuid)
            _changed.value = true
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
