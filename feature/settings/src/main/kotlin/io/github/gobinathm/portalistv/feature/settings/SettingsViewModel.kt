package io.github.gobinathm.portalistv.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gobinathm.portalistv.core.data.ActivePortal
import io.github.gobinathm.portalistv.core.data.ParentalLock
import io.github.gobinathm.portalistv.core.data.PinResult
import io.github.gobinathm.portalistv.core.datastore.AppSettings
import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.player.PlayerSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** App-wide settings. Changes are saved at once and apply to the next channel played. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    activePortal: ActivePortal,
    private val parentalLock: ParentalLock,
) : ViewModel() {
    /** Whether the PIN was entered since the app started, so it needn't be asked again. */
    val unlocked: StateFlow<Boolean> = parentalLock.unlocked

    suspend fun checkPin(pin: String): PinResult = parentalLock.check(pin)

    fun setPin(pin: String) {
        viewModelScope.launch { parentalLock.setPin(pin) }
    }

    fun removePin() {
        viewModelScope.launch { parentalLock.removePin() }
    }

    /** Null until the stored settings are read, so the screen never shows defaults that aren't saved. */
    val settings: StateFlow<AppSettings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The portal in use; null while reading, or without one. */
    val portalName: StateFlow<String?> = activePortal.portal
        .map { it?.name }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun updatePlayer(transform: (PlayerSettings) -> PlayerSettings) = update { it.copy(player = transform(it.player)) }

    fun setPictureInPicture(enabled: Boolean) = update { it.copy(pictureInPicture = enabled) }

    fun setShowAdultContent(enabled: Boolean) = update { it.copy(showAdultContent = enabled) }

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(transform) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
