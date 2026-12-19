package com.vylo.downloader

import android.app.Application
import com.vylo.downloader.di.appModule
import com.vylo.downloader.engine.SealEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class VyloApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@VyloApplication)
            modules(appModule)
        }
        // Pre-initialize native SealEngine (YoutubeDL + FFmpeg) off the main thread just like Seal's App.kt
        val sealEngine: SealEngine = get()
        appScope.launch {
            sealEngine.ensureInitialized()
        }
    }
}
