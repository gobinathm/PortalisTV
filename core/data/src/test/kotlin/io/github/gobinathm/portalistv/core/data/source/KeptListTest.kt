package io.github.gobinathm.portalistv.core.data.source

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

class KeptListTest {
    private val time = TestTimeSource()
    private var asked = 0
    private var answer: () -> List<String> = { listOf("Hindi", "Tamil") }
    private val list = KeptList(time) {
        asked++
        delay(10)
        answer()
    }

    @Test
    fun `asks once, even for callers at the same time`() = runTest {
        List(3) { async { list.get() } }.awaitAll()
        assertThat(list.get()).containsExactly("Hindi", "Tamil").inOrder()
        assertThat(asked).isEqualTo(1)
    }

    @Test
    fun `asks again after a while, or when told to forget`() = runTest {
        list.get()
        time += KeptList.KEEP + 1.minutes
        list.get()
        assertThat(asked).isEqualTo(2)
        list.forget()
        list.get()
        assertThat(asked).isEqualTo(3)
    }

    @Test
    fun `keeps no failure and no empty list`() = runTest {
        answer = { throw IOException("down") }
        assertThat(runCatching { list.get() }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        answer = { emptyList() }
        assertThat(list.get()).isEmpty()
        answer = { listOf("Hindi") }
        assertThat(list.get()).containsExactly("Hindi")
        assertThat(asked).isEqualTo(3)
    }
}
