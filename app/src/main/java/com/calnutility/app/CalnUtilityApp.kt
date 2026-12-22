package com.calnutility.app

import android.app.Application
import com.calnutility.app.core.data.AppPreferences
import com.calnutility.app.features.calendar.ReminderScheduler
import com.calnutility.app.features.screentime.ScreenTimeMonitorWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CalnUtilityApp : Application() {
    lateinit var preferences: AppPreferences
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        ReminderScheduler.ensureChannels(this)
        ScreenTimeMonitorWorker.ensureChannel(this)
        appScope.launch {
            ReminderScheduler.rescheduleAll(this@CalnUtilityApp)
            ScreenTimeMonitorWorker.rescheduleIfEnabled(this@CalnUtilityApp)
        }
    }
}
