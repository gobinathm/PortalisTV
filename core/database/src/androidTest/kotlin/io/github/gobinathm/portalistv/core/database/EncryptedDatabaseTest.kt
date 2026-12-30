package io.github.gobinathm.portalistv.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.gobinathm.portalistv.core.database.entity.WatchedRowEntity
import io.github.gobinathm.portalistv.core.database.entity.toEntity
import io.github.gobinathm.portalistv.core.database.entity.toFavoriteEntity
import io.github.gobinathm.portalistv.core.database.entity.toModel
import io.github.gobinathm.portalistv.core.model.LiveChannel
import io.github.gobinathm.portalistv.core.model.TestProfiles
import io.github.gobinathm.portalistv.core.model.VodPlayback
import io.github.gobinathm.portalistv.core.model.WatchProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file: File = context.getDatabasePath("encrypted-test.db")
    private val key = "x'${"ab".repeat(32)}'"

    @Before
    fun setUp() {
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(file.name)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(file.name)
    }

    @Test
    fun storesAndReadsProfiles() = runTest {
        open(key).useDb { db ->
            val dao = db.profileDao()
            val id = dao.insert(TestProfiles.full().toEntity())
            dao.insert(TestProfiles.minimal().toEntity())

            assertThat(dao.get(id)?.toModel()).isEqualTo(TestProfiles.full().copy(id = id))
            // Ordered by sort order: minimal (0) before full (3).
            assertThat(dao.observeAll().first().map { it.name }).containsExactly("Minimal", "Full").inOrder()
        }
    }

    @Test
    fun updatesAndDeletesProfiles() = runTest {
        open(key).useDb { db ->
            val dao = db.profileDao()
            val id = dao.insert(TestProfiles.minimal().toEntity())

            val renamed = TestProfiles.minimal().copy(id = id, name = "Renamed")
            assertThat(dao.update(renamed.toEntity())).isEqualTo(1)
            assertThat(dao.getByUuid(renamed.uuid)?.name).isEqualTo("Renamed")

            dao.delete(id)
            assertThat(dao.get(id)).isNull()
            assertThat(dao.update(renamed.toEntity())).isEqualTo(0)
        }
    }

    @Test
    fun savesAllProfilesOrNone() = runTest {
        open(key).useDb { db ->
            val dao = db.profileDao()
            val id = dao.insert(TestProfiles.minimal().toEntity())
            val renamed = TestProfiles.minimal().copy(id = id, name = "Renamed").toEntity()
            val missing = TestProfiles.full().copy(id = 99).toEntity()

            assertThat(runCatching { dao.saveAll(listOf(renamed, missing)) }.isFailure).isTrue()
            assertThat(dao.observeAll().first().map { it.name }).containsExactly("Minimal")

            dao.saveAll(listOf(renamed, TestProfiles.full().toEntity()))
            assertThat(dao.observeAll().first().map { it.name }).containsExactly("Renamed", "Full")
        }
    }

    @Test
    fun keepsFavoritesPerProfileInOrderAdded() = runTest {
        open(key).useDb { db ->
            val profileId = db.profileDao().insert(TestProfiles.minimal().toEntity())
            val otherId = db.profileDao().insert(TestProfiles.full().toEntity())
            val favorites = db.favoriteChannelDao()
            favorites.insert(channel("2").toFavoriteEntity(profileId, addedAtMillis = 10))
            favorites.insert(channel("1").toFavoriteEntity(profileId, addedAtMillis = 20))
            favorites.insert(channel("9").toFavoriteEntity(otherId, addedAtMillis = 5))
            // Adding again keeps the original position.
            favorites.insert(channel("2").toFavoriteEntity(profileId, addedAtMillis = 30))

            assertThat(favorites.getAll(profileId).map { it.channelId }).containsExactly("2", "1").inOrder()
            assertThat(favorites.getAll(profileId).first().toModel()).isEqualTo(channel("2"))

            favorites.delete(profileId, "2")
            favorites.deleteAll(otherId)
            assertThat(favorites.observe(profileId).first().map { it.channelId }).containsExactly("1")
            assertThat(favorites.getAll(otherId)).isEmpty()
        }
    }

    @Test
    fun favoritesStartOffHomeUntilShown() = runTest {
        open(key).useDb { db ->
            val profileId = db.profileDao().insert(TestProfiles.minimal().toEntity())
            val favorites = db.favoriteChannelDao()
            favorites.insert(channel("1").toFavoriteEntity(profileId, addedAtMillis = 10))
            favorites.insert(channel("2").toFavoriteEntity(profileId, addedAtMillis = 20))
            assertThat(favorites.getAll(profileId).map { it.onHome }).containsExactly(false, false)

            favorites.setOnHome(profileId, "2", onHome = true)
            assertThat(favorites.getAll(profileId).filter { it.onHome }.map { it.channelId }).containsExactly("2")
            // Adding a favorite again leaves its Home choice alone.
            favorites.insert(channel("2").toFavoriteEntity(profileId, addedAtMillis = 30))
            assertThat(favorites.getAll(profileId).single { it.channelId == "2" }.onHome).isTrue()
        }
    }

    @Test
    fun keepsWatchProgressPerEpisode() = runTest {
        open(key).useDb { db ->
            val profileId = db.profileDao().insert(TestProfiles.minimal().toEntity())
            val dao = db.watchProgressDao()
            val episode = WatchProgress(
                playback = VodPlayback("502", seasonId = "601", episodeId = "701", playbackRef = "/media/502.mpg"),
                title = "Test Series",
                subtitle = "S1 E1 · Pilot",
                posterUrl = "https://images.invalid/502.jpg",
                isSeries = true,
                positionMs = 60_000,
                durationMs = 1_200_000,
                updatedAtMillis = 10,
            )
            dao.upsert(episode.toEntity(profileId))
            dao.upsert(episode.copy(positionMs = 90_000, updatedAtMillis = 20).toEntity(profileId))
            dao.upsert(episode.copy(playback = VodPlayback("501"), title = "Movie", updatedAtMillis = 15).toEntity(profileId))

            assertThat(dao.get(profileId, "502", "701")?.toModel()?.positionMs).isEqualTo(90_000)
            assertThat(dao.observe(profileId).first().map { it.title }).containsExactly("Test Series", "Movie").inOrder()
            assertThat(dao.get(profileId, "501", "")?.toModel()?.playback).isEqualTo(VodPlayback("501"))

            dao.deleteItem(profileId, "502")
            assertThat(dao.observeItem(profileId, "502").first()).isEmpty()
        }
    }

    @Test
    fun keepsRowsWatchedPerProfileMostRecentFirst() = runTest {
        open(key).useDb { db ->
            val profileId = db.profileDao().insert(TestProfiles.minimal().toEntity())
            val otherId = db.profileDao().insert(TestProfiles.full().toEntity())
            val dao = db.watchedRowDao()
            dao.upsert(WatchedRowEntity(profileId, "group:TAMIL", watchedAtMillis = 10))
            dao.upsert(WatchedRowEntity(profileId, "cat:3", watchedAtMillis = 20))
            dao.upsert(WatchedRowEntity(otherId, "group:HINDI", watchedAtMillis = 30))
            dao.upsert(WatchedRowEntity(profileId, "group:TAMIL", watchedAtMillis = 40))

            assertThat(dao.recent(profileId, limit = 5)).containsExactly("group:TAMIL", "cat:3").inOrder()
            assertThat(dao.recent(profileId, limit = 1)).containsExactly("group:TAMIL")

            db.profileDao().delete(profileId)
            assertThat(dao.recent(profileId, limit = 5)).isEmpty()
        }
    }

    @Test
    fun rejectsDuplicateUuid() = runTest {
        open(key).useDb { db ->
            val dao = db.profileDao()
            dao.insert(TestProfiles.minimal().toEntity())
            val duplicate = runCatching { dao.insert(TestProfiles.minimal().toEntity()) }
            assertThat(duplicate.exceptionOrNull()).isInstanceOf(SQLiteConstraintException::class.java)
        }
    }

    private fun channel(id: String) =
        LiveChannel(id, "Channel $id", id.toInt(), "https://logos.invalid/$id.png", "3", false, "ffrt http://x/$id")

    @Test
    fun fileIsEncryptedOnDisk() = runTest {
        open(key).useDb { db -> db.profileDao().insert(TestProfiles.full().toEntity()) }

        val bytes = file.readBytes()
        assertThat(bytes.copyOfRange(0, 15).decodeToString()).isNotEqualTo("SQLite format 3")
        val text = bytes.decodeToString()
        assertThat(text).doesNotContain("portal.invalid")
        assertThat(text).doesNotContain("00:1A:79:00:00:02")
    }

    @Test
    fun wrongKeyCannotOpen() = runTest {
        open(key).useDb { db -> db.profileDao().insert(TestProfiles.minimal().toEntity()) }

        val wrongKey = "x'${"cd".repeat(32)}'"
        open(wrongKey).useDb { db ->
            assertThrows(SQLiteException::class.java) { db.openHelper.readableDatabase }
        }
    }

    private fun open(key: String) =
        Room.databaseBuilder(context, PortalisDatabase::class.java, file.absolutePath)
            .openHelperFactory(SupportOpenHelperFactory(key.encodeToByteArray()))
            .addMigrations(*Migrations.ALL)
            .build()

    private inline fun <T> PortalisDatabase.useDb(block: (PortalisDatabase) -> T): T =
        try {
            block(this)
        } finally {
            close()
        }
}
