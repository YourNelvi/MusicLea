package com.musiclea.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [TrackEntity::class, DownloadEntity::class, VideoEntity::class],
    version = 10,
    exportSchema = true,
)
@TypeConverters(DownloadStateConverter::class, OutputTypeConverter::class)
abstract class MusicLeaDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun downloadDao(): DownloadDao
    abstract fun videoDao(): VideoDao
}
