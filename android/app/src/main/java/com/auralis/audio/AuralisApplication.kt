package com.auralis.audio

import android.app.Application
import com.auralis.audio.di.AppContainer

class AuralisApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
