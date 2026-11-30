package com.waffil.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.waffil.app.data.extensions.ExtensionRegistry
import com.waffil.app.di.appModules
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.serialization.json.Json
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

class WaffilApp : Application() {
    private val extensionRegistry: ExtensionRegistry by inject()

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Timber.plant(Timber.DebugTree())
        startKoin {
            androidContext(this@WaffilApp)
            modules(appModules)
        }
        registerExtensionApi()
        extensionRegistry.start()
    }

    /** Mihon extensions look these up through Injekt. */
    private fun registerExtensionApi() {
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        Injekt.addSingleton<Application>(this)
        Injekt.addSingleton<android.content.Context>(this)
        Injekt.addSingleton<NetworkHelper>(NetworkHelper(this))
        Injekt.addSingleton<Json>(json)
    }
}
