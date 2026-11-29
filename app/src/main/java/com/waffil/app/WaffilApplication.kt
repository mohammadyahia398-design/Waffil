package com.waffil.app

import android.app.Application
import com.waffil.app.di.AppContainer

class WaffilApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
