package io.github.gobinathm.portalistv.feature.profiles.viewers

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.data.ActivePortal
import io.github.gobinathm.portalistv.core.data.ParentalLock
import io.github.gobinathm.portalistv.core.data.PinResult
import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.ViewerRepository
import io.github.gobinathm.portalistv.core.data.ViewerSession
import io.github.gobinathm.portalistv.core.datastore.AppSettings
import io.github.gobinathm.portalistv.core.datastore.SettingsRepository
import io.github.gobinathm.portalistv.core.model.Profile
import io.github.gobinathm.portalistv.core.model.TestProfiles
import io.github.gobinathm.portalistv.core.model.Viewer
import io.github.gobinathm.portalistv.core.model.ViewerAvatar
import io.github.gobinathm.portalistv.core.security.PinHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewersViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val portals = Portals()
    private val viewers = Viewers()
    private val settings = Settings()
    private val lock = ParentalLock(settings, PinHasher(iterations = 1_000), { 0L }, dispatcher)
    private val session = ViewerSession(viewers, settings, lock)
    private val portal = TestProfiles.minimal().copy(id = 7)
    private val parent = Viewer(1, "p", "Parent", createdAtMillis = 0)
    private val child = Viewer(2, "c", "Child", kids = true, createdAtMillis = 0)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        ViewersViewModel(handle, ActivePortal(portals, settings), session, lock, viewers)

    @Test
    fun `first launch asks for a portal, then a viewer, then opens home`() = runTest {
        val model = viewModel()
        assertThat(model.state.value.content).isEqualTo(ViewersContent.NoPortal)
        portals.profiles.value = listOf(portal)
        assertThat(model.state.value.content).isEqualTo(ViewersContent.Loaded(emptyList()))
        assertThat(model.state.value.openHome).isNull()
        viewers.viewers.value = listOf(parent)
        assertThat(model.state.value.openHome).isEqualTo(7)
    }

    @Test
    fun `a single viewer is skipped once per start, several are asked`() = runTest {
        portals.profiles.value = listOf(portal)
        viewers.viewers.value = listOf(parent)
        val handle = SavedStateHandle()
        assertThat(viewModel(handle).state.value.openHome).isEqualTo(7)
        // Coming back from Home to switch must show the picker.
        assertThat(viewModel(handle).state.value.openHome).isNull()

        viewers.viewers.value = listOf(parent, child)
        assertThat(viewModel().state.value.openHome).isNull()
    }

    @Test
    fun `leaving a kids viewer waits for the pin`() = runTest {
        portals.profiles.value = listOf(portal)
        viewers.viewers.value = listOf(parent, child)
        lock.setPin("2468")
        val model = viewModel()
        model.open(child)
        model.onHomeOpened()

        model.open(parent)
        assertThat(model.state.value.pinFor).isEqualTo(parent)
        assertThat(model.state.value.openHome).isNull()
        model.submitPin("0000")
        assertThat(model.state.value.pinResult).isEqualTo(PinResult.Wrong)
        assertThat(session.current()).isEqualTo(child)

        model.submitPin("2468")
        assertThat(model.state.value.pinFor).isNull()
        assertThat(model.state.value.openHome).isEqualTo(7)
        assertThat(session.current()).isEqualTo(parent)
    }

    @Test
    fun `reopening keeps whoever was watching, and does nothing without anyone`() = runTest {
        portals.profiles.value = listOf(portal)
        val model = viewModel()
        model.reopen()
        assertThat(model.state.value.openHome).isNull()

        viewers.viewers.value = listOf(parent, child)
        session.open(child)
        model.reopen()
        assertThat(model.state.value.openHome).isEqualTo(7)
        assertThat(session.current()).isEqualTo(child)
    }

    @Test
    fun `a new viewer gets a picture nobody has`() {
        val new = ViewerEditorViewModel.newViewer(listOf(parent), nowMillis = 0)
        assertThat(new.avatar).isNotEqualTo(parent.avatar)
        val everyPicture = ViewerAvatar.entries.map { parent.copy(avatar = it) }
        assertThat(ViewerEditorViewModel.newViewer(everyPicture, nowMillis = 0).avatar).isNotNull()
    }
}

private class Settings : SettingsRepository {
    override val settings = MutableStateFlow(AppSettings())

    override suspend fun update(transform: (AppSettings) -> AppSettings) = settings.update(transform)
}

private class Portals : ProfileRepository {
    override val profiles = MutableStateFlow<List<Profile>>(emptyList())

    override suspend fun get(id: Long) = profiles.first().firstOrNull { it.id == id }

    override suspend fun getByUuid(uuid: String) = profiles.first().firstOrNull { it.uuid == uuid }

    override suspend fun save(profile: Profile) = error("Not used")

    override suspend fun saveAll(profiles: List<Profile>) = error("Not used")

    override suspend fun delete(id: Long) = error("Not used")
}

private class Viewers : ViewerRepository {
    override val viewers = MutableStateFlow<List<Viewer>>(emptyList())

    override suspend fun get(id: Long) = viewers.first().firstOrNull { it.id == id }

    override suspend fun getByUuid(uuid: String) = viewers.first().firstOrNull { it.uuid == uuid }

    override suspend fun save(viewer: Viewer) = error("Not used")

    override suspend fun delete(id: Long) = error("Not used")
}
