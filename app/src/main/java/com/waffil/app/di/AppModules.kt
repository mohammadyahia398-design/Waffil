package com.waffil.app.di

import androidx.room.Room
import com.waffil.app.core.DefaultDispatcherProvider
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.backup.BackupRepository
import com.waffil.app.data.db.MIGRATION_1_2
import com.waffil.app.data.db.MIGRATION_2_3
import com.waffil.app.data.db.MIGRATION_3_4
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.downloads.DownloadRepository
import com.waffil.app.data.extensions.ExtensionInstaller
import com.waffil.app.data.extensions.ExtensionLoader
import com.waffil.app.data.extensions.ExtensionRegistry
import com.waffil.app.data.extensions.ExtensionRepository
import com.waffil.app.data.remote.OnlineRepository
import com.waffil.app.data.repository.LibraryRepository
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.source.LocalScanner
import com.waffil.app.data.source.PageSourceFactory
import com.waffil.app.ui.browse.BrowseViewModel
import com.waffil.app.ui.downloads.DownloadsViewModel
import com.waffil.app.ui.extensions.ExtensionsViewModel
import com.waffil.app.ui.history.HistoryViewModel
import com.waffil.app.ui.library.LibraryViewModel
import com.waffil.app.ui.manga.MangaViewModel
import com.waffil.app.ui.reader.ReaderViewModel
import com.waffil.app.ui.settings.SettingsViewModel
import com.waffil.app.ui.updates.UpdatesViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

val dispatcherModule = module {
    single<DispatcherProvider> { DefaultDispatcherProvider() }
}

val databaseModule = module {
    single {
        Room.databaseBuilder(androidContext(), WaffilDatabase::class.java, "waffil.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()
    }
}

val networkModule = module {
    single {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .cache(Cache(File(androidContext().cacheDir, "http"), 50L * 1024 * 1024))
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", "Waffil/0.1 (Android)").build())
            }
            .build()
    }
    single { ExtensionLoader(androidContext()) }
    single { ExtensionRegistry(get(), get(), get()) }
    single { OnlineRepository(androidContext(), get(), get(), get(), get(), get()) }
    single { DownloadRepository(androidContext(), get(), get(), get(), get()) }
    single { ExtensionRepository(androidContext(), get(), get()) }
    single { ExtensionInstaller(androidContext(), get()) }
    viewModelOf(::BrowseViewModel)
    viewModelOf(::ExtensionsViewModel)
    viewModelOf(::DownloadsViewModel)
    viewModelOf(::UpdatesViewModel)
}

val libraryModule = module {
    single { PageSourceFactory(androidContext(), get()) }
    single { LocalScanner(androidContext()) }
    single { LibraryRepository(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    viewModelOf(::LibraryViewModel)
    viewModelOf(::HistoryViewModel)
    viewModel { params -> MangaViewModel(params.get(), get(), get(), get(), get()) }
}

val readerModule = module {
    viewModel { params -> ReaderViewModel(params.get(), get(), get(), get()) }
}

val settingsModule = module {
    single { SettingsRepository(androidContext()) }
    single { BackupRepository(androidContext(), get(), get(), get()) }
    viewModelOf(::SettingsViewModel)
}

val appModules = listOf(dispatcherModule, databaseModule, settingsModule, networkModule, libraryModule, readerModule)
