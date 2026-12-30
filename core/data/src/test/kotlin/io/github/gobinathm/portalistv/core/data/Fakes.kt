package io.github.gobinathm.portalistv.core.data

import io.github.gobinathm.portalistv.core.datastore.AppSettings
import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.Viewer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class InMemorySettingsRepository : SettingsRepository {
    override val settings = MutableStateFlow(AppSettings())

    override suspend fun update(transform: (AppSettings) -> AppSettings) = settings.update(transform)
}

class InMemoryViewerRepository : ViewerRepository {
    private val store = MutableStateFlow<Map<Long, Viewer>>(emptyMap())
    private var nextId = 1L

    fun all() = store.value.values.toList()

    override val viewers: Flow<List<Viewer>> = store.map { it.values.toList() }

    override suspend fun get(id: Long) = store.value[id]

    override suspend fun getByUuid(uuid: String) = store.value.values.firstOrNull { it.uuid == uuid }

    override suspend fun save(viewer: Viewer): Long {
        val id = if (viewer.id == 0L) nextId++ else viewer.id
        store.value += id to viewer.copy(id = id)
        return id
    }

    override suspend fun delete(id: Long) {
        store.value -= id
    }
}
