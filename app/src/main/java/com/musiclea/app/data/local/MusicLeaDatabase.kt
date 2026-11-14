package com.musiclea.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [TrackEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class MusicLeaDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
}
