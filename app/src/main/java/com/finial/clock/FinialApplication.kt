package com.finial.clock

import android.app.Application
import com.finial.clock.di.FinialContainer

class FinialApplication : Application() {

    lateinit var container: FinialContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = FinialContainer(this)
        container.mediaBridgeController.start()
    }
}
