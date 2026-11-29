package com.calnutility.app

import android.app.Application
import com.calnutility.app.core.data.AppPreferences

class CalnUtilityApp : Application() {
    lateinit var preferences: AppPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
    }
}
