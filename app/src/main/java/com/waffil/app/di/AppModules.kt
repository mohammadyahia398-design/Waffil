package com.waffil.app.di

import androidx.room.Room
import com.waffil.app.core.DefaultDispatcherProvider
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.backup.BackupRepository
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.repository.BookRepository
import com.waffil.app.data.source.PageSourceFactory
import com.waffil.app.ui.library.LibraryViewModel
import com.waffil.app.ui.reader.ReaderViewModel
import com.waffil.app.ui.settings.SettingsViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val dispatcherModule = module {
    single<DispatcherProvider> { DefaultDispatcherProvider() }
}

val databaseModule = module {
    single { Room.databaseBuilder(androidContext(), WaffilDatabase::class.java, "waffil.db").build() }
    single { get<WaffilDatabase>().bookDao() }
}

val libraryModule = module {
    single { PageSourceFactory(androidContext(), get()) }
    single { BookRepository(androidContext(), get(), get(), get(), get()) }
    viewModelOf(::LibraryViewModel)
}

val readerModule = module {
    viewModel { params -> ReaderViewModel(params.get(), get(), get(), get()) }
}

val settingsModule = module {
    single { SettingsRepository(androidContext()) }
    single { BackupRepository(androidContext(), get(), get(), get()) }
    viewModelOf(::SettingsViewModel)
}

val appModules = listOf(dispatcherModule, databaseModule, settingsModule, libraryModule, readerModule)
