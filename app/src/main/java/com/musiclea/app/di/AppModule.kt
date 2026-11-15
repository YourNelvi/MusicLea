package com.musiclea.app.di

import androidx.room.Room
import com.musiclea.app.data.library.LibraryScanner
import com.musiclea.app.data.library.MediaStoreLibraryScanner
import com.musiclea.app.data.library.OfflineLibraryRepository
import com.musiclea.app.data.local.MIGRATION_1_2
import com.musiclea.app.data.local.MusicLeaDatabase
import com.musiclea.app.domain.repository.LibraryRepository
import com.musiclea.app.ui.library.LibraryViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            MusicLeaDatabase::class.java,
            "musiclea.db",
        )
            .addMigrations(MIGRATION_1_2)
            .build()
    }

    single { get<MusicLeaDatabase>().trackDao() }
    single { get<MusicLeaDatabase>().downloadDao() }

    single<LibraryScanner> { MediaStoreLibraryScanner(androidContext().contentResolver) }

    single<LibraryRepository> { OfflineLibraryRepository(get(), get()) }

    viewModelOf(::LibraryViewModel)
}
