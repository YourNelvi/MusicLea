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
