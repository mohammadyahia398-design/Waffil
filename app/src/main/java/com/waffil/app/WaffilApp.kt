package com.waffil.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.updates.UpdateWorker
import com.waffil.app.di.appModules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class WaffilApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Timber.plant(Timber.DebugTree())
        startKoin {
            androidContext(this@WaffilApp)
            modules(appModules)
        }
        keepUpdatesScheduled()
    }

    /** Re-applies the background update job whenever its settings change. */
    private fun keepUpdatesScheduled() {
        val settings: SettingsRepository by inject()
        appScope.launch {
            settings.settings
                .map { Triple(it.updateInterval, it.updateWifiOnly, it.updateCharging) }
                .distinctUntilChanged()
                .catch { Timber.e(it, "WaffilApp: update settings failed") }
                .collect {
                    val current = settings.current()
                    runCatching { UpdateWorker.schedule(this@WaffilApp, current) }
                        .onFailure { error -> Timber.e(error, "WaffilApp: could not schedule updates") }
                }
        }
    }
}
