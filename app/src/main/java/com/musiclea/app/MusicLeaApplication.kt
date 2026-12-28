package com.musiclea.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.appModule
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.platform.DownloadForegroundService
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

class MusicLeaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        DownloadForegroundService.ensureChannel(this)
        startKoin {
            if (isDebuggable) androidLogger()
            androidContext(this@MusicLeaApplication)
            modules(appModule)
        }
        // A download belongs to the process that started it, so any row still active now was
        // interrupted when the previous process died. Recovering before the user acts frees the
        // link those rows were holding.
        val koin = GlobalContext.get()
        koin.get<ApplicationScope>().scope.launch {
            val repository = koin.get<DownloadRepository>()
            repository.recoverInterrupted()
            // What the closed app left half way carries on from its partial files, and the
            // folders nobody came back for are cleaned up.
            repository.resumeInterrupted()
            repository.purgeAbandonedStaging()
        }
    }
}
