package io.github.gobinathm.portalistv.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID

/** All schema migrations, oldest first. Registered on the database and run by `MigrationTest`. */
object Migrations {
    val ALL: Array<Migration> = arrayOf(AddViewers)
}

private const val WITHOUT_VIEWERS = 7

/**
 * Version 8: history, My list and favorites belong to a viewer. Whatever was there goes to a first
 * viewer, created only if a portal was set up. The tables are rebuilt, because SQLite can't change
 * a primary key in place.
 */
internal object AddViewers : Migration(WITHOUT_VIEWERS, WITHOUT_VIEWERS + 1) {
    private const val FIRST_VIEWER_NAME = "Me"

    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `viewers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uuid` TEXT NOT NULL, `name` TEXT NOT NULL, `avatar` TEXT NOT NULL, `kids` INTEGER NOT NULL, " +
                "`created_at` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_viewers_uuid` ON `viewers` (`uuid`)")
        db.execSQL(
            "INSERT INTO viewers (uuid, name, avatar, kids, created_at) " +
                "SELECT ?, ?, 'FOX', 0, ? WHERE EXISTS (SELECT 1 FROM profiles)",
            arrayOf<Any>(UUID.randomUUID().toString(), FIRST_VIEWER_NAME, System.currentTimeMillis()),
        )
        OWNED_TABLES.forEach { it.rebuild(db) }
    }
}

/** A table that gains `viewer_id` in version 8; [columns] and [key] are those besides the two owner ids. */
private class OwnedTable(val name: String, val columns: List<String>, val key: String, val sortedBy: String) {
    fun rebuild(db: SupportSQLiteDatabase) {
        val names = columns.joinToString { it.substringBefore(' ', it) }
        db.execSQL(
            "CREATE TABLE `${name}_new` (`viewer_id` INTEGER NOT NULL, `profile_id` INTEGER NOT NULL, " +
                "${columns.joinToString()}, PRIMARY KEY(`viewer_id`, `profile_id`, $key), " +
                "FOREIGN KEY(`viewer_id`) REFERENCES `viewers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`profile_id`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO `${name}_new` (viewer_id, profile_id, $names) " +
                "SELECT (SELECT MIN(id) FROM viewers), profile_id, $names FROM `$name`",
        )
        db.execSQL("DROP TABLE `$name`")
        db.execSQL("ALTER TABLE `${name}_new` RENAME TO `$name`")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_${name}_viewer_id_profile_id_$sortedBy` " +
                "ON `$name` (`viewer_id`, `profile_id`, `$sortedBy`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_${name}_profile_id` ON `$name` (`profile_id`)")
    }
}

private val CHANNEL_COLUMNS = listOf(
    "`channel_id` TEXT NOT NULL",
    "`name` TEXT NOT NULL",
    "`number` INTEGER",
    "`logo_url` TEXT",
    "`category_id` TEXT",
    "`adult` INTEGER NOT NULL",
    "`playback_ref` TEXT NOT NULL",
)

private val OWNED_TABLES = listOf(
    OwnedTable(
        "favorite_channels",
        CHANNEL_COLUMNS + listOf("`added_at` INTEGER NOT NULL", "`on_home` INTEGER NOT NULL DEFAULT 0"),
        key = "`channel_id`",
        sortedBy = "added_at",
    ),
    OwnedTable(
        "recent_channels",
        CHANNEL_COLUMNS + "`watched_at` INTEGER NOT NULL",
        key = "`channel_id`",
        sortedBy = "watched_at",
    ),
    OwnedTable(
        "watch_progress",
        listOf(
            "`item_id` TEXT NOT NULL",
            "`episode_key` TEXT NOT NULL",
            "`season_id` TEXT",
            "`playback_ref` TEXT",
            "`title` TEXT NOT NULL",
            "`subtitle` TEXT",
            "`poster_url` TEXT",
            "`is_series` INTEGER NOT NULL",
            "`position_ms` INTEGER NOT NULL",
            "`duration_ms` INTEGER NOT NULL",
            "`updated_at` INTEGER NOT NULL",
        ),
        key = "`item_id`, `episode_key`",
        sortedBy = "updated_at",
    ),
    OwnedTable(
        "watchlist",
        listOf(
            "`item_id` TEXT NOT NULL",
            "`title` TEXT NOT NULL",
            "`description` TEXT",
            "`poster_url` TEXT",
            "`year` TEXT",
            "`rating` TEXT",
            "`genres` TEXT",
            "`director` TEXT",
            "`actors` TEXT",
            "`duration_minutes` INTEGER",
            "`is_series` INTEGER NOT NULL",
            "`adult` INTEGER NOT NULL",
            "`playback_ref` TEXT",
            "`added_at` INTEGER NOT NULL",
        ),
        key = "`item_id`",
        sortedBy = "added_at",
    ),
    OwnedTable(
        "watched_rows",
        listOf("`row_id` TEXT NOT NULL", "`watched_at` INTEGER NOT NULL"),
        key = "`row_id`",
        sortedBy = "watched_at",
    ),
)
