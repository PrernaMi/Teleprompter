package com.prernamittal.teleprompter.app

import android.app.Application
import com.prernamittal.teleprompter.core.common.AppContainer
import com.prernamittal.teleprompter.core.common.DefaultAppContainer

class TeleprompterApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }
}
