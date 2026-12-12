package com.fly2x.metrics

import android.app.Application
import com.fly2x.metrics.di.AppContainer

class Fly2xApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
