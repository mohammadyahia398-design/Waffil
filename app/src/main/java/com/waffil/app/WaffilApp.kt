package com.waffil.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.waffil.app.di.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class WaffilApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Timber.plant(Timber.DebugTree())
        startKoin {
            androidContext(this@WaffilApp)
            modules(appModules)
        }
    }
}
