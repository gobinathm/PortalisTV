package io.github.gobinathm.portalistv.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Creates the oldest exported schema and migrates it to the current version, so a missing or
 * wrong migration fails here instead of on users' devices. Runs on plain SQLite: migrations are
 * SQL and behave the same under SQLCipher.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PortalisDatabase::class.java,
    )

    @Test
    fun migratesFromFirstVersionToLatest() {
        helper.createDatabase(DB_NAME, FIRST_VERSION).close()

        val database = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            PortalisDatabase::class.java,
            DB_NAME,
        ).addMigrations(*Migrations.ALL).build()
        // Opening runs the migrations and validates the result against the current schema.
        database.openHelper.writableDatabase
        database.close()
    }

    /** What was watched and saved before viewers existed belongs to the first one afterwards. */
    @Test
    fun givesExistingHistoryToTheFirstViewer() {
        helper.createDatabase(DB_NAME, BEFORE_VIEWERS).use { db ->
            insertProfile(db)
            db.execSQL("INSERT INTO favorite_channels VALUES (1, '7', 'News', 7, NULL, NULL, 0, 'ref', 10, 1)")
            db.execSQL("INSERT INTO recent_channels VALUES (1, '7', 'News', 7, NULL, NULL, 0, 'ref', 20)")
            db.execSQL(
                "INSERT INTO watch_progress VALUES (1, '501', '', NULL, NULL, 'Film', NULL, NULL, 0, 60, 100, 30)",
            )
            db.execSQL(
                "INSERT INTO watchlist VALUES " +
                    "(1, '501', 'Film', NULL, NULL, NULL, NULL, NULL, NULL, NULL, 90, 0, 0, NULL, 40)",
            )
            db.execSQL("INSERT INTO watched_rows VALUES (1, 'group:TAMIL', 50)")
        }

        helper.runMigrationsAndValidate(DB_NAME, BEFORE_VIEWERS + 1, true, AddViewers).use { db ->
            assertThat(db.single("SELECT COUNT(*) || name FROM viewers")).isEqualTo("1Me")
            val mine = "WHERE viewer_id = (SELECT id FROM viewers) AND profile_id = 1"
            val favorite = db.single("SELECT name || on_home || added_at FROM favorite_channels $mine")
            assertThat(favorite).isEqualTo("News110")
            assertThat(db.single("SELECT name || watched_at FROM recent_channels $mine")).isEqualTo("News20")
            assertThat(db.single("SELECT title || position_ms FROM watch_progress $mine")).isEqualTo("Film60")
            assertThat(db.single("SELECT title || duration_minutes FROM watchlist $mine")).isEqualTo("Film90")
            assertThat(db.single("SELECT row_id FROM watched_rows $mine")).isEqualTo("group:TAMIL")
        }
    }

    @Test
    fun createsNoViewerWithoutAPortal() {
        helper.createDatabase(DB_NAME, BEFORE_VIEWERS).close()
        helper.runMigrationsAndValidate(DB_NAME, BEFORE_VIEWERS + 1, true, AddViewers).use { db ->
            assertThat(db.single("SELECT COUNT(*) FROM viewers")).isEqualTo("0")
        }
    }

    /** A row with id 1 and a placeholder in every other required column. */
    private fun insertProfile(db: SupportSQLiteDatabase) {
        val columns = db.query("PRAGMA table_info(profiles)").use { rows ->
            generateSequence { if (rows.moveToNext()) rows.getString(1) to rows.getInt(3) else null }
                .filter { (_, required) -> required == 1 }.map { (name, _) -> name }.toList()
        }
        db.execSQL("INSERT INTO profiles (${columns.joinToString()}) VALUES (${columns.joinToString { "1" }})")
    }

    private fun SupportSQLiteDatabase.single(sql: String): String = query(sql).use { rows ->
        check(rows.moveToFirst()) { "No row for $sql" }
        rows.getString(0)
    }

    private companion object {
        const val BEFORE_VIEWERS = 7
        const val DB_NAME = "migration-test.db"
        const val FIRST_VERSION = 1
    }
}
