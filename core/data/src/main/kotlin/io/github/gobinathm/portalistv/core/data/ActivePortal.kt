package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.Profile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** The portal in use: the one chosen in Settings, or the first; null until one is set up. */
@Singleton
class ActivePortal @Inject constructor(
    profiles: ProfileRepository,
    private val settings: SettingsRepository,
) {
    val portal: Flow<Profile?> = combine(profiles.profiles, settings.settings) { list, app ->
        list.firstOrNull { it.uuid == app.portalUuid } ?: list.firstOrNull()
    }.distinctUntilChanged()

    suspend fun current(): Profile? = portal.first()

    suspend fun use(uuid: String) = settings.update { it.copy(portalUuid = uuid) }
}
