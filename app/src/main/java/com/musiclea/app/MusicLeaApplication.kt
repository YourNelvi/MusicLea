package com.musiclea.app

import android.app.Application
import com.musiclea.app.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class MusicLeaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger()
            androidContext(this@MusicLeaApplication)
            modules(appModule)
        }
    }
}
