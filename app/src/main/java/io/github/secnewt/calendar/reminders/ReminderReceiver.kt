package io.github.secnewt.calendar.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.CalendarAlerts
import androidx.core.app.NotificationCompat
import io.github.secnewt.calendar.MainActivity
import io.github.secnewt.calendar.R
import java.time.ZoneId

/**
 * Android's calendar keeps the alarms: when a reminder is due it sends EVENT_REMINDER to
 * every calendar app. This posts one notification per due alert and marks it fired.
 *
 * Etar (or another calendar app) may mark the same alert first, so alerts are matched by
 * time, not only by state, and the ones already shown are remembered here. That way a
 * reminder still shows exactly once.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CalendarContract.ACTION_EVENT_REMINDER) return
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        val pending = goAsync()
        Thread {
            try {
                post(context, System.currentTimeMillis())
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun post(context: Context, now: Long) {
        val shown = ShownAlerts(context)
        val alerts = dueAlerts(context, now).filterNot { shown.has(it.id) }
        if (alerts.isEmpty()) return
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(NotificationChannel(CHANNEL, "Event reminders", NotificationManager.IMPORTANCE_HIGH))
        val canNotify = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        for (alert in alerts) {
            if (canNotify) system.notify(alert.id.toInt(), build(context, alert, now))
            markFired(context, alert.id)
            shown.add(alert.id, now)
        }
        shown.forgetBefore(now - KEEP_MILLIS)
    }

    private fun build(context: Context, alert: Alert, now: Long): android.app.Notification {
        val (title, body) = reminderText(alert.title, alert.begin, alert.location, now, ZoneId.systemDefault(), alert.allDay)
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, alert.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, alert.begin)
        val tap = PendingIntent.getActivity(
            context,
            alert.id.toInt(),
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
    }

    private fun dueAlerts(context: Context, now: Long): List<Alert> {
        val columns = arrayOf(
            CalendarAlerts._ID,
            CalendarAlerts.EVENT_ID,
            CalendarAlerts.BEGIN,
            CalendarAlerts.TITLE,
            CalendarAlerts.EVENT_LOCATION,
            CalendarAlerts.ALL_DAY,
        )
        val where = "${CalendarAlerts.STATE} IN (?, ?) AND ${CalendarAlerts.ALARM_TIME} <= ? AND ${CalendarAlerts.ALARM_TIME} > ?"
        val args = arrayOf(
            CalendarAlerts.STATE_SCHEDULED.toString(),
            CalendarAlerts.STATE_FIRED.toString(),
            now.toString(),
            (now - KEEP_MILLIS).toString(),
        )
        val found = mutableListOf<Alert>()
        context.contentResolver.query(CalendarAlerts.CONTENT_URI, columns, where, args, null)?.use { c ->
            while (c.moveToNext()) {
                found += Alert(
                    id = c.getLong(0),
                    eventId = c.getLong(1),
                    begin = c.getLong(2),
                    title = c.getString(3).orEmpty(),
                    location = c.getString(4).orEmpty(),
                    allDay = c.getInt(5) == 1,
                )
            }
        }
        return found
    }

    private fun markFired(context: Context, id: Long) {
        val values = ContentValues().apply { put(CalendarAlerts.STATE, CalendarAlerts.STATE_FIRED) }
        try {
            context.contentResolver.update(
                ContentUris.withAppendedId(CalendarAlerts.CONTENT_URI, id),
                values,
                "${CalendarAlerts.STATE} = ?",
                arrayOf(CalendarAlerts.STATE_SCHEDULED.toString()),
            )
        } catch (_: SecurityException) {
            // No write access: the notification is still shown, and remembered here.
        }
    }

    private data class Alert(val id: Long, val eventId: Long, val begin: Long, val title: String, val location: String, val allDay: Boolean)

    companion object {
        const val CHANNEL = "event_reminders"

        /** An alert older than this is not shown (the phone was off); shown ones are forgotten after it. */
        const val KEEP_MILLIS = 24 * 60 * 60 * 1000L
    }
}

/** Alert ids already shown, with when, so a reminder never shows twice. */
private class ShownAlerts(context: Context) {
    private val prefs = context.getSharedPreferences("shown_alerts", Context.MODE_PRIVATE)
    fun has(id: Long) = prefs.contains(id.toString())
    fun add(id: Long, at: Long) = prefs.edit().putLong(id.toString(), at).apply()
    fun forgetBefore(time: Long) {
        val old = prefs.all.filter { (_, v) -> v is Long && v < time }.keys
        if (old.isNotEmpty()) prefs.edit().apply { old.forEach { remove(it) } }.apply()
    }
}
