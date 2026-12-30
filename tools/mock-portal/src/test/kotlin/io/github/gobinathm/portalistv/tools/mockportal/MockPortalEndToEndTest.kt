package io.github.gobinathm.portalistv.tools.mockportal

import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.network.HttpClients
import io.github.gobinathm.portalistv.core.stalker.AccountBlockedException
import io.github.gobinathm.portalistv.core.stalker.DeviceIdentity
import io.github.gobinathm.portalistv.core.stalker.StalkerClient
import io.github.gobinathm.portalistv.core.stalker.StalkerConfig
import io.github.gobinathm.portalistv.core.stalker.VodSection
import io.github.gobinathm.portalistv.core.stalker.catchupLink
import io.github.gobinathm.portalistv.core.stalker.dayGuide
import io.github.gobinathm.portalistv.core.stalker.seriesContents
import io.github.gobinathm.portalistv.core.stalker.vodCategories
import io.github.gobinathm.portalistv.core.stalker.vodLink
import io.github.gobinathm.portalistv.core.stalker.vodPage
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

/** The app's real portal client against the mock portal over real HTTP. */
class MockPortalEndToEndTest {
    private var now = 0L
    private val catalog = Catalog()
    private val server = serve(
        MockPortal(catalog, allowedMacs = setOf(MAC), tokenLifetimeMillis = 1_000, clock = { now }),
        port = 0,
        host = "127.0.0.1",
    )

    @After
    fun tearDown() = server.stop(0)

    private fun client(mac: String = MAC, path: String = "/c/") = StalkerClient(
        HttpClients.defaultClient(),
        StalkerConfig(
            portalUrl = "http://127.0.0.1:${server.address.port}$path",
            allowInsecureHttp = true,
            mac = mac,
            serial = "062014N012345",
            language = "en",
            timezone = "UTC",
            identity = DeviceIdentity(
                stbModel = "MAG250",
                userAgent = "Mozilla/5.0 (QtEmbedded; U; Linux; C) MAG200 stbapp ver: 2 rev: 250 Safari/533.3",
                imageVersion = "218",
                imageDate = "Mon Jun 12 11:04:49 EEST 2017",
                imageDescription = "0.2.18-r19-pub-250",
                jsApiVersion = "343",
                stbApiVersion = "146",
                playerEngineVersion = "0x588",
                hardwareVersion = null,
            ),
            deviceIds = null,
        ),
    )

    @Test
    fun `connects and browses live tv`() = runTest {
        val client = client()

        assertThat(client.connect().name).isEqualTo("Mock portal")
        assertThat(client.genres().map { it.title }).contains("Test streams")

        val first = client.channels(genreId = "*", page = 1)
        assertThat(first.items).hasSize(MockPortal.PAGE_SIZE)
        assertThat(first.totalItems).isEqualTo(catalog.channels.size)
        val last = client.channels(genreId = "*", page = first.pageCount)
        assertThat(last.items.last().name).isEqualTo(catalog.channels.last().name)

        assertThat(client.channels(genreId = "2", page = 1).items.map { it.name }).containsExactly("Big Buck Bunny")
        assertThat(client.allChannels()).hasSize(catalog.channels.size)

        val bunny = client.channels(genreId = "2", page = 1).items.single()
        assertThat(client.createLink(bunny.cmd)).isEqualTo("https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8")

        val guide = client.shortEpg(bunny.id)
        assertThat(guide).hasSize(2)
        assertThat(guide[0].stopSeconds).isEqualTo(guide[1].startSeconds)
        assertThat(client.shortEpg(client.channels(genreId = "3", page = 1).items.first().id)).isEmpty()
    }

    @Test
    fun `lists and plays past programmes on channels that keep them`() = runTest {
        now = NOON
        val client = client()
        val kept = client.channels(genreId = "1", page = 1).items.first()
        assertThat(kept.archiveHours).isEqualTo(48)

        val pages = (1..client.dayGuide(kept.id, "2026-01-01", page = 1).pageCount)
            .flatMap { client.dayGuide(kept.id, "2026-01-01", it).items }
        assertThat(pages).hasSize(48)
        assertThat(pages.filter { it.archived }.maxOf { it.stopSeconds }).isEqualTo(NOON / 1000)
        assertThat(client.catchupLink(pages.first().id!!)).startsWith("https://")
        assertThat(runCatching { client.catchupLink(pages.last().id!!) }.isFailure).isTrue()

        val other = client.channels(genreId = "2", page = 1).items.single()
        assertThat(other.archiveHours).isEqualTo(0)
        assertThat(client.dayGuide(other.id, "2026-01-01", page = 1).items.none { it.archived }).isTrue()
    }

    @Test
    fun `browses and plays on demand like a current portal`() = runTest {
        val client = client()
        assertThat(client.vodCategories(VodSection.MOVIES).map { it.title }).contains("Series")

        val all = client.vodPage(VodSection.MOVIES, "*", page = 1)
        assertThat(all.totalItems).isEqualTo(catalog.vod.size)
        // Newest first.
        assertThat(all.items.first().name).isEqualTo(catalog.vod.last().name)

        val series = client.vodPage(VodSection.MOVIES, "11", page = 1).items.single()
        assertThat(series.isSeries).isTrue()
        val seasons = client.seriesContents(VodSection.MOVIES, series.id).items
        assertThat(seasons.map { it.number }).containsExactly(2, 1).inOrder()
        val season1 = seasons.last()
        val episodes = client.seriesContents(VodSection.MOVIES, series.id, season1.id).items
        assertThat(episodes.map { it.number }).containsExactly(3, 2, 1).inOrder()
        val file = client.seriesContents(VodSection.MOVIES, series.id, season1.id, episodes.last().id).items.single()
        assertThat(client.vodLink("/media/file_${file.id}.mpg")).startsWith("https://")

        val movie = client.vodPage(VodSection.MOVIES, "10", page = 1).items.first { it.name == "Big Buck Bunny" }
        val movieFile = client.seriesContents(VodSection.MOVIES, movie.id).items.single()
        assertThat(client.vodLink("/media/file_${movieFile.id}.mpg"))
            .isEqualTo("https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8")
    }

    @Test
    fun `works through the stalker_portal path too`() = runTest {
        assertThat(client(path = "/stalker_portal/c/").connect().status).isEqualTo(0)
    }

    @Test
    fun `refuses an unregistered mac address`() = runTest {
        val error = runCatching { client(mac = "00:1A:79:FF:FF:FF").connect() }.exceptionOrNull()
        assertThat(error).isInstanceOf(AccountBlockedException::class.java)
        assertThat((error as AccountBlockedException).portalMessage).contains("not registered")
    }

    @Test
    fun `reconnects after the token expires`() = runTest {
        val client = client()
        client.connect()
        now += 5_000
        assertThat(client.genres()).isNotEmpty()
    }

    private companion object {
        const val NOON = 1_767_268_800_000L // 2026-01-01 12:00 UTC
        const val MAC = "00:1A:79:00:00:01"
    }
}
