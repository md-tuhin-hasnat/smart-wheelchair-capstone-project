package com.wheelguard.manager

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WheelGuardApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize any global SDKs here
    }
}
