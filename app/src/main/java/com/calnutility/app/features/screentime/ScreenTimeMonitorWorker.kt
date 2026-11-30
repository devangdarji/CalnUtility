package com.calnutility.app.features.screentime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.calnutility.app.CalnUtilityApp
import com.calnutility.app.MainActivity
import com.calnutility.app.R
import com.calnutility.app.features.privacy.PermissionDashboardRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class ScreenTimeMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!PermissionDashboardRepository.hasUsageAccess(context)) return Result.success()

        val prefs = (context.applicationContext as CalnUtilityApp).preferences
        val settings = prefs.settingsFlow.first()
        if (!settings.screenTimeAlertsEnabled) return Result.success()

        val summary = ScreenTimeRepository.loadSummary(context)
        val todayKey = LocalDate.now().toString()
        val alertPrefs = context.getSharedPreferences("screentime_alerts_sent", Context.MODE_PRIVATE)

        val totalMinutesToday = TimeUnit.MILLISECONDS.toMinutes(summary.todayTotalMillis).toInt()
        if (totalMinutesToday >= settings.dailyScreenTimeLimitMinutes) {
            val dailyFlag = "daily_${todayKey}_${settings.dailyScreenTimeLimitMinutes}"
            if (!alertPrefs.getBoolean(dailyFlag, false)) {
                sendAlert(
                    context = context,
                    notifId = 8001,
                    title = "Daily Screen Time Limit Reached",
                    body = "You've used your phone for ${ScreenTimeRepository.formatDuration(summary.todayTotalMillis)} today (limit: ${ScreenTimeRepository.formatMinutes(settings.dailyScreenTimeLimitMinutes)})."
                )
                alertPrefs.edit().putBoolean(dailyFlag, true).apply()
            }
        }

        val appLimits = ScreenTimeRepository.loadAppLimits(context)
        for (limit in appLimits) {
            val usage = summary.todayApps.find { it.packageName == limit.packageName } ?: continue
            val usedMin = TimeUnit.MILLISECONDS.toMinutes(usage.totalMillis).toInt()
            if (usedMin >= limit.limitMinutes) {
                val appFlag = "app_${limit.packageName}_${todayKey}_${limit.limitMinutes}"
                if (!alertPrefs.getBoolean(appFlag, false)) {
                    sendAlert(
                        context = context,
                        notifId = 8100 + (limit.packageName.hashCode() and 0xFFF),
                        title = "App Time Limit: ${limit.appName}",
                        body = "Used ${limit.appName} for ${ScreenTimeRepository.formatDuration(usage.totalMillis)} today (limit: ${ScreenTimeRepository.formatMinutes(limit.limitMinutes)})."
                    )
                    alertPrefs.edit().putBoolean(appFlag, true).apply()
                }
            }
        }

        return Result.success()
    }

    private fun sendAlert(context: Context, notifId: Int, title: String, body: String) {
        val channelId = "calnutility_screentime_v2"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(channelId) == null) {
            val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Screen Time Limit Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    enableVibration(true)
                    setSound(ringUri, attrs)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(notifId, notif)
    }

    companion object {
        private const val WORK_NAME = "calnutility_screentime_monitor"

        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            val periodic = PeriodicWorkRequestBuilder<ScreenTimeMonitorWorker>(15, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodic
            )
            // Also run an immediate check right now
            wm.enqueue(OneTimeWorkRequestBuilder<ScreenTimeMonitorWorker>().build())
        }
    }
}
