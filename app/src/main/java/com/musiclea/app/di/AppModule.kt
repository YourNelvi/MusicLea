package com.musiclea.app.di

import androidx.room.Room
import com.musiclea.app.data.catalog.YouTubeMusicCatalog
import com.musiclea.app.data.download.OfflineDownloadRepository
import com.musiclea.app.data.engine.COOKIE_DIRECTORY_NAME
import com.musiclea.app.data.engine.FileCookieStore
import com.musiclea.app.data.engine.YtDlpDownloadEngine
import com.musiclea.app.data.lyrics.FfmpegLyricsEmbedder
import com.musiclea.app.data.lyrics.LrcLibClient
import com.musiclea.app.data.library.LibraryScanner
import com.musiclea.app.data.library.MediaStoreLibraryScanner
import com.musiclea.app.data.library.OfflineLibraryRepository
import com.musiclea.app.data.local.MIGRATION_1_2
import com.musiclea.app.data.local.MIGRATION_2_3
import com.musiclea.app.data.local.MIGRATION_3_4
import com.musiclea.app.data.local.MIGRATION_4_5
import com.musiclea.app.data.local.MIGRATION_5_6
import com.musiclea.app.data.local.MIGRATION_6_7
import com.musiclea.app.data.local.MIGRATION_7_8
import com.musiclea.app.data.local.MIGRATION_8_9
import com.musiclea.app.data.local.MIGRATION_9_10
import com.musiclea.app.data.local.MusicLeaDatabase
import com.musiclea.app.data.media.MediaMetadataCoverInspector
import com.musiclea.app.data.publish.MediaStorePublisher
import com.musiclea.app.data.settings.SharedPreferencesDownloadSettings
import com.musiclea.app.data.update.PublishedApkDownloader
import com.musiclea.app.data.update.SystemApkInstaller
import com.musiclea.app.data.update.UpdateChecker
import com.musiclea.app.data.update.UpdatePreferences
import com.musiclea.app.domain.catalog.MusicCatalog
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.lyrics.LyricsEmbedder
import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.media.CoverInspector
import com.musiclea.app.domain.network.NetworkPolicy
import com.musiclea.app.domain.power.PowerPolicy
import com.musiclea.app.domain.publish.MediaPublisher
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.DownloadServiceController
import com.musiclea.app.domain.repository.LibraryRepository
import com.musiclea.app.domain.settings.DownloadSettings
import com.musiclea.app.domain.update.ApkDownloader
import com.musiclea.app.domain.update.ApkInstaller
import com.musiclea.app.domain.update.AppUpdateChecker
import com.musiclea.app.platform.AndroidDownloadServiceController
import com.musiclea.app.platform.AndroidNetworkPolicy
import com.musiclea.app.platform.AndroidPowerPolicy
import com.musiclea.app.ui.AppViewModel
import com.musiclea.app.ui.downloads.DownloadsViewModel
import com.musiclea.app.ui.home.HomeViewModel
import com.musiclea.app.ui.home.MusicCatalogViewModel
import com.musiclea.app.ui.lyrics.LyricsViewModel
import com.musiclea.app.ui.settings.SettingsViewModel
import com.musiclea.app.ui.update.UpdateViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import java.io.File

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            MusicLeaDatabase::class.java,
            "musiclea.db",
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
            )
            .build()
    }

    single { get<MusicLeaDatabase>().trackDao() }
    single { get<MusicLeaDatabase>().downloadDao() }
    single { get<MusicLeaDatabase>().videoDao() }

    single { ApplicationScope() }

    single {
        DownloadRoot(
            File(
                androidContext().getExternalFilesDir(null) ?: androidContext().filesDir,
                "downloads",
            ),
        )
    }

    single<CookieStore> {
        FileCookieStore(File(androidContext().filesDir, COOKIE_DIRECTORY_NAME))
    }

    single<DownloadEngine> { YtDlpDownloadEngine(androidContext(), get()) }

    single<MusicCatalog> { YouTubeMusicCatalog(get()) }

    single<DownloadSettings> { SharedPreferencesDownloadSettings(androidContext()) }

    single<MediaPublisher> { MediaStorePublisher(androidContext()) }

    single<CoverInspector> { MediaMetadataCoverInspector() }

    single<LyricsProvider> { LrcLibClient() }

    single<LyricsEmbedder> { FfmpegLyricsEmbedder(androidContext()) }

    single<LibraryScanner> { MediaStoreLibraryScanner(androidContext().contentResolver) }

    single<LibraryRepository> { OfflineLibraryRepository(get(), get(), get()) }

    single<NetworkPolicy> { AndroidNetworkPolicy(androidContext()) }

    single<DownloadServiceController> { AndroidDownloadServiceController(androidContext(), get()) }

    single<PowerPolicy> { AndroidPowerPolicy(androidContext()) }

    single<DownloadRepository> {
        OfflineDownloadRepository(
            downloadDao = get(),
            engine = get(),
            publisher = get(),
            coverInspector = get(),
            settings = get(),
            applicationScope = get(),
            downloadRoot = get(),
            lyricsProvider = get(),
            lyricsEmbedder = get(),
            networkPolicy = get(),
            serviceController = get(),
            powerPolicy = get(),
        )
    }

    single { UpdatePreferences(androidContext()) }

    single<AppUpdateChecker> { UpdateChecker(androidContext(), get()) }

    single<ApkDownloader> { PublishedApkDownloader(androidContext()) }

    single<ApkInstaller> { SystemApkInstaller(androidContext()) }

    viewModelOf(::AppViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::MusicCatalogViewModel)
    viewModel { DownloadsViewModel(get(), get()) }
    viewModelOf(::LyricsViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::UpdateViewModel)
}
