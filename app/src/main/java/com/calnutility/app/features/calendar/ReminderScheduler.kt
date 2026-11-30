package com.calnutility.app.features.calendar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.calnutility.app.MainActivity
import com.calnutility.app.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object ReminderScheduler {

    const val CHANNEL_ID = "calnutility_reminders"
    private const val EXTRA_TITLE = "extra_title"
    private const val EXTRA_BODY = "extra_body"
    private const val EXTRA_NOTIF_ID = "extra_notif_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Calendar Events & Notes",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Reminders for events (day before & event day) and notes"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun scheduleForItem(context: Context, item: CalendarUserItem) {
        cancelForItem(context, item.id)
        if (!item.notifyEnabled) return
        ensureChannel(context)

        val now = LocalDateTime.now()
        if (item.type == CalendarItemType.EVENT) {
            val nextDate = nextOccurrence(item, LocalDate.now())
            val dayBefore = nextDate.minusDays(1)

            // 1. Day before — Morning (9:00 AM)
            val morningBefore = dayBefore.atTime(9, 0)
            if (morningBefore.isAfter(now)) {
                scheduleAlarm(
                    context = context,
                    triggerAt = morningBefore,
                    requestCode = requestCodeFor(item.id, 1),
                    title = "Tomorrow: ${item.title}",
                    body = item.content.ifBlank { "Scheduled for tomorrow at ${formatTime(item.hour, item.minute)}" }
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
                    body = item.content.ifBlank { "Event starts tomorrow at ${formatTime(item.hour, item.minute)}" }
                )
            }

            // 3. On the Event Day (at event time)
            val onDay = nextDate.atTime(item.hour, item.minute)
            if (onDay.isAfter(now)) {
                scheduleAlarm(
                    context = context,
                    triggerAt = onDay,
                    requestCode = requestCodeFor(item.id, 3),
                    title = "Today: ${item.title}",
                    body = item.content.ifBlank { "Happening now (${formatTime(item.hour, item.minute)})" }
                )
            }
        } else {
            // Note reminder at chosen date & time
            val noteDate = runCatching { LocalDate.parse(item.notifyDateIso ?: item.dateIso) }
                .getOrDefault(item.localDate())
            val noteTime = noteDate.atTime(item.hour, item.minute)
            if (noteTime.isAfter(now)) {
                scheduleAlarm(
                    context = context,
                    triggerAt = noteTime,
                    requestCode = requestCodeFor(item.id, 4),
                    title = "Note: ${item.title}",
                    body = item.content.ifBlank { "Calendar note reminder" }
                )
            }
        }
    }

    fun cancelForItem(context: Context, itemId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (slot in 1..4) {
            val pi = buildPendingIntent(context, requestCodeFor(itemId, slot), "", "")
            am.cancel(pi)
        }
    }

    fun rescheduleAll(context: Context) {
        CalendarUserStore.loadAll(context)
            .filter { it.notifyEnabled }
            .forEach { scheduleForItem(context, it) }
    }

    private fun nextOccurrence(item: CalendarUserItem, fromDate: LocalDate): LocalDate {
        val start = item.localDate()
        if (!fromDate.isAfter(start)) return start
        return when (item.recurrence) {
            RecurrenceType.NONE -> start
            RecurrenceType.DAILY -> fromDate
            RecurrenceType.WEEKLY -> {
                var d = start
                while (d.isBefore(fromDate)) d = d.plusWeeks(1)
                d
            }
            RecurrenceType.MONTHLY -> {
                var d = start
                while (d.isBefore(fromDate)) d = d.plusMonths(1)
                d
            }
            RecurrenceType.YEARLY -> {
                var d = start
                while (d.isBefore(fromDate)) d = d.plusYears(1)
                d
            }
        }
    }

    private fun scheduleAlarm(
        context: Context,
        triggerAt: LocalDateTime,
        requestCode: Int,
        title: String,
        body: String
    ) {
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = buildPendingIntent(context, requestCode, title, body)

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
        body: String
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, requestCode)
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

    fun showNotification(context: Context, id: Int, title: String, body: String) {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, notification)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("extra_title") ?: "CalnUtility Reminder"
        val body = intent.getStringExtra("extra_body") ?: ""
        val id = intent.getIntExtra("extra_notif_id", System.currentTimeMillis().toInt())
        ReminderScheduler.showNotification(context, id, title, body)
        // Schedule subsequent recurring alarms if applicable
        ReminderScheduler.rescheduleAll(context)
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.rescheduleAll(context)
        }
    }
}
