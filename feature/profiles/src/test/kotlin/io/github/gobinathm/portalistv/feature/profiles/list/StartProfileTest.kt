package io.github.gobinathm.portalistv.feature.profiles.list

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.model.TestProfiles
import org.junit.Test

class StartProfileTest {
    @Test
    fun `a sole profile opens even without a saved choice`() {
        val profile = TestProfiles.minimal().copy(id = 1, uuid = "first")
        assertThat(ProfilesViewModel.startProfile(listOf(profile), null)).isEqualTo(profile)
    }

    @Test
    fun `saved choice selects the matching profile when several exist`() {
        val first = TestProfiles.minimal().copy(id = 1, uuid = "first")
        val second = TestProfiles.minimal().copy(id = 2, uuid = "second")
        assertThat(ProfilesViewModel.startProfile(listOf(first, second), "second")).isEqualTo(second)
        assertThat(ProfilesViewModel.startProfile(listOf(first, second), "missing")).isNull()
        assertThat(ProfilesViewModel.startProfile(emptyList(), "second")).isNull()
    }
}
