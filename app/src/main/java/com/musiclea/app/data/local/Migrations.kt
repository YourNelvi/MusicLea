package com.musiclea.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 1 held the scanned device library. Version 2 adds the `downloads` table, which records
 * every download attempt. The `tracks` table is untouched, so the library survives the upgrade.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `downloads` (
                `id` TEXT NOT NULL,
                `sourceUrl` TEXT NOT NULL,
                `sourceId` TEXT,
                `title` TEXT NOT NULL,
                `artist` TEXT,
                `durationMs` INTEGER,
                `thumbnailUrl` TEXT,
                `state` TEXT NOT NULL,
                `bytesWritten` INTEGER NOT NULL,
                `destinationUri` TEXT,
                `errorMessage` TEXT,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
    }
}

/**
 * Version 3 keeps the album id MediaStore reports, so the library can address the album's cover
 * art. The column starts empty: the next scan fills it, and until then every row keeps its music
 * mark.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `tracks` ADD COLUMN `albumId` INTEGER")
    }
}

/**
 * Version 4 records what the app could not verify about a finished file. The column starts empty:
 * every attempt made before this version either had its cover, or the app never looked.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `downloads` ADD COLUMN `warning` TEXT")
    }
}

/**
 * Version 5 records which kind of media every attempt produces.
 *
 * The column starts as audio, because every attempt made before this version downloaded sound:
 * a row written years ago keeps meaning what it meant then, and the upgrade needs no rewrite.
 * The default is part of the statement, so the migration cannot leave a row without a medium.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `downloads` ADD COLUMN `outputType` TEXT NOT NULL DEFAULT 'AUDIO'",
        )
    }
}

/**
 * Version 6 gives the videos their own table.
 *
 * A video is not a song: it lands in the movies collection, it has no album art and it is read
 * with its own permission. Keeping it in a table of its own is what lets the library show the
 * two apart instead of mixing them in one list. The table starts empty and nothing that is
 * already stored is touched; the next scan fills it.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `videos` (" +
                "`id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, `width` INTEGER, `height` INTEGER, " +
                "`uri` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/**
 * Version 7 records the size and the date the device reports for every item of both libraries.
 *
 * The library can be ordered by date, name or size and a row can show its details, so the two
 * numbers have to be stored next to the item instead of being asked for one by one. The columns
 * start at zero: nothing was measured before this version, and zero means "unknown" rather than
 * an empty file or a date in 1970. The next scan fills them in.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `tracks` ADD COLUMN `sizeBytes` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `tracks` ADD COLUMN `dateAddedMs` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `videos` ADD COLUMN `sizeBytes` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `videos` ADD COLUMN `dateAddedMs` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * Version 8 renames the running state in the rows that were already stored and records the
 * quality every attempt was produced with.
 *
 * The queue reads the column by its raw name, so a row written before the split still said
 * `RUNNING` and the new names did not match it: the attempt did not keep its link busy and the
 * recovery did not close it. The old name is rewritten in place, so an upgraded app sees one
 * active attempt again and closes it as failed when the app was closed under it.
 *
 * The quality column starts empty: nothing was recorded about the quality before this version,
 * and an attempt that says nothing is better than one that names a quality it never had. The
 * settings may change once a file is saved, so the quality an attempt used is kept with the
 * attempt itself and the queue can keep saying how the file was made.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE `downloads` SET `state` = 'DOWNLOADING' WHERE `state` = 'RUNNING'",
        )
        db.execSQL("ALTER TABLE `downloads` ADD COLUMN `qualityLabel` TEXT")
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `tracks` ADD COLUMN `dateModifiedMs` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `tracks` ADD COLUMN `folder` TEXT")
    }
}

/**
 * Version 10 keeps the playlist a download came from.
 *
 * A retry, or a download picked up again after the app was closed, used to forget the playlist
 * title and the song's position, so the file lost its track number and its folder. Both columns
 * start empty: a row written before this version simply has no playlist to remember.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `downloads` ADD COLUMN `playlistTitle` TEXT")
        db.execSQL("ALTER TABLE `downloads` ADD COLUMN `trackNumber` INTEGER")
    }
}
