package com.vylo.downloader.di

import androidx.room.Room
import com.google.gson.Gson
import com.vylo.downloader.converter.MediaConverter
import com.vylo.downloader.data.PreferencesManager
import com.vylo.downloader.data.VyloDatabase
import com.vylo.downloader.download.DownloadEngine
import com.vylo.downloader.download.DownloadNotificationHelper
import com.vylo.downloader.engine.EngineVersionManager
import com.vylo.downloader.engine.NativeMediaEngine
import com.vylo.downloader.engine.SealEngine
import com.vylo.downloader.parser.LinkAnalyzer
import com.vylo.downloader.player.MediaPlayerController
import com.vylo.downloader.provider.authorized.AuthorizedBackendClient
import com.vylo.downloader.provider.authorized.AuthorizedMediaProvider
import com.vylo.downloader.provider.instagram.InstagramProvider
import com.vylo.downloader.provider.youtube.YouTubeMetadataProvider
import com.vylo.downloader.storage.StorageManager
import com.vylo.downloader.ui.MainViewModel
import com.vylo.downloader.update.UpdateManager
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module
import java.util.concurrent.TimeUnit

val appModule = module {
    single { Gson() }

    single {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "VYLO-Android/1.0.0")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    single {
        Room.databaseBuilder(androidContext(), VyloDatabase::class.java, "vylo.db")
            .addMigrations(VyloDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigration()
            .build()
    }
    single { get<VyloDatabase>().downloadDao() }
    single { get<VyloDatabase>().analysisHistoryDao() }

    single { PreferencesManager(androidContext()) }
    single { StorageManager(androidContext()) }
    single { DownloadNotificationHelper(androidContext()) }

    single { SealEngine(androidContext()) }
    single { AuthorizedBackendClient(get(), get()) }
    single { AuthorizedMediaProvider(get()) }
    single { InstagramProvider(get(), get(), get()) }
    single { YouTubeMetadataProvider(get(), get(), get()) }
    single { LinkAnalyzer(get(), get(), get(), get()) }

    single { MediaConverter(androidContext(), get(), get()) }
    single { NativeMediaEngine(androidContext()) }
    single { DownloadEngine(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    single { UpdateManager(get()) }
    single { EngineVersionManager(get(), get(), get()) }
    single { MediaPlayerController(androidContext()) }

    viewModel {
        MainViewModel(
            preferencesManager = get(),
            downloadDao = get(),
            historyDao = get(),
            linkAnalyzer = get(),
            downloadEngine = get(),
            storageManager = get(),
            mediaConverter = get(),
            updateManager = get(),
            playerController = get(),
            backendClient = get(),
            engineVersionManager = get()
        )
    }
}
