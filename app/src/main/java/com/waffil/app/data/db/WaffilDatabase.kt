package com.waffil.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [MangaEntity::class, ChapterEntity::class, DownloadEntity::class], version = 4, exportSchema = false)
abstract class WaffilDatabase : RoomDatabase() {
    abstract fun mangaDao(): MangaDao
    abstract fun chapterDao(): ChapterDao
    abstract fun downloadDao(): DownloadDao
}

/**
 * v1 kept one row per file in `books`. Each book becomes a title with a single chapter.
 * Ids are kept so existing covers (covers/<id>.jpg) and page caches (archives/<id>) stay valid.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2_SQL.forEach(db::execSQL)
    }
}

internal val MIGRATION_1_2_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `manga` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, " +
        "`url` TEXT NOT NULL, `title` TEXT NOT NULL, `isFolder` INTEGER NOT NULL, `coverPath` TEXT, `favorite` INTEGER NOT NULL, " +
        "`category` TEXT, `readerMode` TEXT NOT NULL, `chapterSortDesc` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `lastReadAt` INTEGER)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_manga_url` ON `manga` (`url`)",
    "CREATE TABLE IF NOT EXISTS `chapters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mangaId` INTEGER NOT NULL, " +
        "`uri` TEXT NOT NULL, `name` TEXT NOT NULL, `format` TEXT NOT NULL, `number` REAL NOT NULL, `sortIndex` INTEGER NOT NULL, " +
        "`pageCount` INTEGER NOT NULL, `lastPage` INTEGER NOT NULL, `read` INTEGER NOT NULL, `bookmark` INTEGER NOT NULL, " +
        "`addedAt` INTEGER NOT NULL, `lastReadAt` INTEGER, " +
        "FOREIGN KEY(`mangaId`) REFERENCES `manga`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_chapters_mangaId` ON `chapters` (`mangaId`)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapters_uri` ON `chapters` (`uri`)",
    "INSERT INTO `manga` (`id`, `source`, `url`, `title`, `isFolder`, `coverPath`, `favorite`, `category`, `readerMode`, " +
        "`chapterSortDesc`, `addedAt`, `lastReadAt`) " +
        "SELECT `id`, '$LOCAL_SOURCE', `uri`, `title`, 0, `coverPath`, `favorite`, `category`, `readerMode`, 0, `addedAt`, `lastReadAt` FROM `books`",
    "INSERT INTO `chapters` (`id`, `mangaId`, `uri`, `name`, `format`, `number`, `sortIndex`, `pageCount`, `lastPage`, `read`, " +
        "`bookmark`, `addedAt`, `lastReadAt`) " +
        "SELECT `id`, `id`, `uri`, `title`, `format`, -1, 0, `pageCount`, `lastPage`, " +
        "CASE WHEN `pageCount` > 0 AND `lastPage` >= `pageCount` - 1 THEN 1 ELSE 0 END, 0, `addedAt`, `lastReadAt` FROM `books`",
    "DROP TABLE `books`",
)

/** Adds the library tab of each title. Titles filed under a "Manhwa" or "Manhua" category start in that tab. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3_SQL.forEach(db::execSQL)
    }
}

internal val MIGRATION_2_3_SQL = listOf(
    "ALTER TABLE `manga` ADD COLUMN `type` TEXT NOT NULL DEFAULT 'MANGA'",
    "UPDATE `manga` SET `type` = 'MANHWA' WHERE LOWER(TRIM(`category`)) = 'manhwa'",
    "UPDATE `manga` SET `type` = 'MANHUA' WHERE LOWER(TRIM(`category`)) = 'manhua'",
)

/** Adds the offline downloads queue. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4_SQL.forEach(db::execSQL)
    }
}

internal val MIGRATION_3_4_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `downloads` (`chapterId` INTEGER NOT NULL, `mangaId` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
        "`totalPages` INTEGER NOT NULL, `donePages` INTEGER NOT NULL, `error` TEXT, `queuedAt` INTEGER NOT NULL, " +
        "PRIMARY KEY(`chapterId`), FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_downloads_mangaId` ON `downloads` (`mangaId`)",
)
