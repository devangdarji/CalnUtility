package com.calnutility.app.features.calendar

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.calnutility.app.MainActivity
import com.calnutility.app.R
import com.calnutility.app.features.screentime.ScreenTimeMonitorWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {

    const val CHANNEL_RING = "calnutility_remember_ring"
    const val CHANNEL_BANNER = "calnutility_remember_banner"
    private const val EXTRA_TITLE = "extra_title"
    private const val EXTRA_BODY = "extra_body"
    private const val EXTRA_NOTIF_ID = "extra_notif_id"
    private const val EXTRA_RING = "extra_ring"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (nm.getNotificationChannel(CHANNEL_RING) == null) {
                val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val ringChannel = NotificationChannel(
                    CHANNEL_RING,
                    "Remember Alerts (Ring & Banner)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "High-priority banner with ring & vibration for Remember items"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
                    setSound(ringUri, audioAttrs)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(ringChannel)
            }

            if (nm.getNotificationChannel(CHANNEL_BANNER) == null) {
                val bannerChannel = NotificationChannel(
                    CHANNEL_BANNER,
                    "Remember Banners (Quiet)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Heads-up notification banner without loud ring"
                    enableVibration(true)
                    setSound(null, null)
                }
                nm.createNotificationChannel(bannerChannel)
            }
        }
    }

    fun scheduleForItem(context: Context, item: RememberItem) {
        cancelForItem(context, item.id)
        if (!item.notifyEnabled) return
        ensureChannels(context)

        val now = LocalDateTime.now()
        val nextDate = nextOccurrenceDate(item, now) ?: return
        val dayBefore = nextDate.minusDays(1)

        // 1. Day before — Morning (9:00 AM)
        val morningBefore = dayBefore.atTime(9, 0)
        if (morningBefore.isAfter(now)) {
            scheduleAlarm(
                context = context,
                triggerAt = morningBefore,
                requestCode = requestCodeFor(item.id, 1),
                title = "Tomorrow: ${item.title}",
                body = item.content.ifBlank { "Scheduled for tomorrow at ${formatTime(item.hour, item.minute)}" },
                ring = item.ringAlert
            )
        }

        // 2. Day before — Evening (7:00 PM)
        val eveningBefore = dayBefore.atTime(19, 0)
        if (eveningBefore.isAfter(now)) {
            scheduleAlarm(
                context = context,
                triggerAt = eveningBefore,
                requestCode = requestCodeFor(item.id, 2),
                title = "Reminder for Tomorrow: ${item.title}",
                body = item.content.ifBlank { "Starts tomorrow at ${formatTime(item.hour, item.minute)}" },
                ring = item.ringAlert
            )
        }

        // 3. On the Day (at chosen time)
        val onDay = nextDate.atTime(item.hour, item.minute)
        if (onDay.isAfter(now)) {
            scheduleAlarm(
                context = context,
                triggerAt = onDay,
                requestCode = requestCodeFor(item.id, 3),
                title = "Remember Today: ${item.title}",
                body = item.content.ifBlank { "Scheduled for ${formatTime(item.hour, item.minute)}" },
                ring = item.ringAlert
            )
        }
    }

    fun cancelForItem(context: Context, itemId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (slot in 1..3) {
            val pi = buildPendingIntent(context, requestCodeFor(itemId, slot), "", "", true)
            am.cancel(pi)
        }
    }

    fun rescheduleAll(context: Context) {
        CalendarUserStore.loadAll(context)
            .filter { it.notifyEnabled }
            .forEach { scheduleForItem(context, it) }
    }

    /**
     * Computes the next future occurrence date for [item] relative to [now].
     * For recurring items, advances past today once today's alert time has elapsed
     * so Receiver rescheduling immediately arms the next cycle.
     */
    internal fun nextOccurrenceDate(item: RememberItem, now: LocalDateTime): LocalDate? {
        val start = item.localDate()
        val today = now.toLocalDate()
        val targetTime = LocalTime.of(item.hour.coerceIn(0, 23), item.minute.coerceIn(0, 59))

        if (item.recurrence == RecurrenceType.NONE) {
            return if (start.atTime(targetTime).isAfter(now)) start else null
        }

        var d = when (item.recurrence) {
            RecurrenceType.NONE -> start
            RecurrenceType.DAILY -> if (start.isAfter(today)) start else today
            RecurrenceType.WEEKLY -> {
                var c = start
                while (c.isBefore(today)) c = c.plusWeeks(1)
                c
            }
            RecurrenceType.MONTHLY -> {
                var c = start
                while (c.isBefore(today)) c = c.plusMonths(1)
                c
            }
            RecurrenceType.YEARLY -> {
                var c = start
                while (c.isBefore(today)) c = c.plusYears(1)
                c
            }
        }

        while (!d.atTime(targetTime).isAfter(now)) {
            d = when (item.recurrence) {
                RecurrenceType.DAILY -> d.plusDays(1)
                RecurrenceType.WEEKLY -> d.plusWeeks(1)
                RecurrenceType.MONTHLY -> d.plusMonths(1)
                RecurrenceType.YEARLY -> d.plusYears(1)
                RecurrenceType.NONE -> return null
            }
        }
        return d
    }

    fun hasExactAlarmPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    private fun scheduleAlarm(
        context: Context,
        triggerAt: LocalDateTime,
        requestCode: Int,
        title: String,
        body: String,
        ring: Boolean
    ) {
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = buildPendingIntent(context, requestCode, title, body, ring)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            }
        }.onFailure {
            am.set(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    private fun buildPendingIntent(
        context: Context,
        requestCode: Int,
        title: String,
        body: String,
        ring: Boolean
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, requestCode)
            putExtra(EXTRA_RING, ring)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(id: String, slot: Int): Int {
        return (id.hashCode() * 31 + slot) and 0x7FFFFFFF
    }

    private fun formatTime(hour: Int, minute: Int): String {
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val amPm = if (hour < 12) "AM" else "PM"
        return String.format("%d:%02d %s", h12, minute, amPm)
    }

    fun showNotification(context: Context, id: Int, title: String, body: String, ring: Boolean) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            data = Uri.parse("calnutility://shortcut/calendar")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val channelId = if (ring) CHANNEL_RING else CHANNEL_BANNER
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_calnutility)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pi)

        if (ring) {
            builder.setDefaults(NotificationCompat.DEFAULT_ALL)
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(id, builder.build()) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("extra_title") ?: "CalnUtility Remember"
        val body = intent.getStringExtra("extra_body") ?: ""
        val id = intent.getIntExtra("extra_notif_id", System.currentTimeMillis().toInt())
        val ring = intent.getBooleanExtra("extra_ring", true)
        ReminderScheduler.showNotification(context, id, title, body, ring)
        ReminderScheduler.rescheduleAll(context)
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderScheduler.ensureChannels(context)
                    ReminderScheduler.rescheduleAll(context)
                    ScreenTimeMonitorWorker.ensureChannel(context)
                    ScreenTimeMonitorWorker.rescheduleIfEnabled(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
