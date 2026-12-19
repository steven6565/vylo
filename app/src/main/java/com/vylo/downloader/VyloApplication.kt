package com.vylo.downloader

import android.app.Application
import com.vylo.downloader.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class VyloApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@VyloApplication)
            modules(appModule)
        }
    }
}
