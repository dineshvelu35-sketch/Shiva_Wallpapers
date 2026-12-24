package com.superapps.sivam

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import java.util.Calendar

/** Morning wallpaper: optional auto-change plus a notification with the day's picture. */
object Daily {
    private const val CHANNEL = "morning"
    private const val REQ = 7

    fun schedule(c: Context) {
        Prefs.init(c)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(c, REQ, Intent(c, MorningReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        if (!Prefs.remind && Prefs.autoSet == 0) return
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, Prefs.hour); set(Calendar.MINUTE, Prefs.minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 30_000) add(Calendar.DAY_OF_YEAR, 1)
        }
        // Inexact on purpose: no exact-alarm permission needed, a few minutes late is fine.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
    }

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.n_channel), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canNotify(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun runMorning(raw: Context) {
        val c = Look.wrap(raw)
        val added = Remote.sync(c)
        val today = Catalog.today(c)
        var changed = false
        if (Prefs.autoSet != 0 && today != null && Walls.canSet(c)) {
            try {
                Remote.bitmap(c, today.photo, Size.HD, 4000)?.let { Walls.set(c, it, null, Prefs.autoSet); changed = true }
            } catch (_: Exception) { }
        }
        if (Prefs.remind && today != null && canNotify(c)) notify(c, today, changed, added)
        if (Prefs.uploaderName.isNotEmpty()) {
            val approved = Remote.newlyApproved()
            if (approved > 0 && canNotify(c)) notifyApproved(c)
        }
    }

    private fun notify(c: Context, today: Wall, changed: Boolean, added: Int) {
        ensureChannel(c)
        val thumb: Bitmap? = try { Remote.bitmap(c, today.photo, Size.THUMB, 480) } catch (e: Exception) { null }
        val pic = thumb?.let { Bitmap.createBitmap(it, 0, maxOf(0, (it.height - it.width / 2) / 2), it.width, minOf(it.height, it.width / 2)) }
        val icon = thumb?.let { val s = minOf(it.width, it.height); Bitmap.createBitmap(it, 0, (it.height - s) / 2, s, s) }
        val ev = Remote.events(c).firstOrNull { it.day == Today.epochDay() }
        val title = when {
            ev != null -> c.getString(R.string.event_today, c.getString(Catalog.cat(ev.type).name))
            changed -> c.getString(R.string.n_changed)
            Today.isMonday() -> c.getString(R.string.n_monday)
            else -> c.getString(R.string.n_daily)
        }
        val text = if (added > 0) c.getString(R.string.n_new, added) else c.getString(R.string.n_text)
        val open = PendingIntent.getActivity(c, 1, Intent(c, ViewerActivity::class.java)
            .putExtra("ids", arrayOf(today.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(col("#D9A84A"))
            .setContentIntent(open)
            .setAutoCancel(true)
        if (pic != null && icon != null) b.setLargeIcon(icon).setStyle(Notification.BigPictureStyle().bigPicture(pic).setSummaryText(text))
        c.getSystemService(NotificationManager::class.java).notify(1, b.build())
    }

    /** "Your picture is in everyone's app now": the moment people tell their friends. */
    private fun notifyApproved(c: Context) {
        ensureChannel(c)
        val open = PendingIntent.getActivity(c, 3, Intent(c, UploadActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(c.getString(R.string.n_approved))
            .setContentText(c.getString(R.string.n_approved_text))
            .setColor(col("#D9A84A"))
            .setContentIntent(open).setAutoCancel(true).build()
        c.getSystemService(NotificationManager::class.java).notify(2, n)
    }
}

class MorningReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pending = goAsync()
        Thread {
            try { Daily.runMorning(c) } catch (_: Exception) { } finally {
                Daily.schedule(c)
                pending.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Daily.schedule(c)
    }
}
