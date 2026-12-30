package io.github.gobinathm.portalistv.core.data

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.Viewer
import io.github.gobinathm.portalistv.core.security.PinHasher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ViewerSessionTest {
    private val settings = InMemorySettingsRepository()
    private val viewers = InMemoryViewerRepository()

    private fun TestScope.lock() =
        ParentalLock(settings, PinHasher(iterations = 1_000), { 0L }, StandardTestDispatcher(testScheduler))

    private suspend fun add(name: String, kids: Boolean = false): Viewer {
        val viewer = Viewer(uuid = name, name = name, kids = kids, createdAtMillis = 0)
        return viewer.copy(id = viewers.save(viewer))
    }

    @Test
    fun `starts with the first viewer, then remembers the last one opened`() = runTest {
        val session = ViewerSession(viewers, settings, lock())
        assertThat(session.current()).isNull()
        val parent = add("Parent")
        val child = add("Child")
        assertThat(session.current()).isEqualTo(parent)

        session.open(child)

        assertThat(ViewerSession(viewers, settings, lock()).current()).isEqualTo(child)
        viewers.delete(child.id)
        assertThat(session.current()).isEqualTo(parent)
    }

    @Test
    fun `leaving a kids viewer needs the pin, also after a restart`() = runTest {
        val parent = add("Parent")
        val child = add("Child", kids = true)
        val sibling = add("Sibling", kids = true)
        lock().setPin("2468")
        ViewerSession(viewers, settings, lock()).open(child)

        val lock = lock()
        val session = ViewerSession(viewers, settings, lock)
        assertThat(session.needsPin(parent)).isTrue()
        assertThat(session.needsPin(sibling)).isFalse()
        assertThat(lock.check("2468")).isEqualTo(PinResult.Correct)
        assertThat(session.needsPin(parent)).isFalse()
    }

    @Test
    fun `opening a kids viewer locks again what the pin had opened`() = runTest {
        val parent = add("Parent")
        val child = add("Child", kids = true)
        val lock = lock()
        lock.setPin("2468")
        val session = ViewerSession(viewers, settings, lock)
        session.open(child)
        assertThat(session.needsPin(parent)).isTrue()
    }

    @Test
    fun `leaving a kids viewer is free without a pin`() = runTest {
        val parent = add("Parent")
        val session = ViewerSession(viewers, settings, lock())
        session.open(add("Child", kids = true))
        assertThat(session.needsPin(parent)).isFalse()
    }

    @Test
    fun `data follows the viewer`() = runTest {
        val session = ViewerSession(viewers, settings, lock())
        val names = session.observe("nobody") { flowOf(it.name) }
        assertThat(names.first()).isEqualTo("nobody")
        add("Parent")
        session.open(add("Child"))
        assertThat(names.first()).isEqualTo("Child")
    }
}
