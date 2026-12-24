package com.superapps.sivam

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import java.util.Calendar

/** Morning wallpaper: optional auto-change plus a gentle notification with today's picture. */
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
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, L.t("காலை வால்பேப்பர்", "Morning wallpaper"), NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = L.t("தினமும் காலையில் புது சிவன் வால்பேப்பர்", "A new Shiva wallpaper every morning")
            nm.createNotificationChannel(ch)
        }
    }

    fun runMorning(c: Context) {
        Prefs.init(c)
        val added = Remote.sync(c)
        val today = Catalog.today(c)
        if (Prefs.knownLive.isNotEmpty() || Prefs.uploaderName.isNotEmpty()) {
            val approved = Remote.newlyApproved()
            if (approved > 0) notifyApproved(c, approved)
        }
        var changed = false
        if (Prefs.autoSet != 0 && today != null) {
            try {
                val full = Catalog.full(c, today)
                if (full != null) { Walls.set(c, full, Prefs.autoSet); changed = true }
            } catch (_: Exception) { }
        }
        if (Prefs.remind && today != null) notify(c, today, changed, added)
    }

    private fun notify(c: Context, today: Wall, changed: Boolean, added: Int) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannel(c)
        // the small picture is enough for a notification; the middle of a tall photo is where the subject usually is
        val thumb: Bitmap? = try { Catalog.thumb(c, today, 360) } catch (e: Exception) { null }
        val pic = thumb?.let { Bitmap.createBitmap(it, 0, (it.height - it.width / 2) / 2, it.width, it.width / 2) }
        val icon = thumb?.let { val s = minOf(it.width, it.height); Bitmap.createBitmap(it, 0, (it.height - s) / 2, s, s) }
        val monday = Today.isMonday()
        val days = Festival.daysLeft()
        val title = when {
            days == 0 -> L.t("இன்று மகா சிவராத்திரி. ஓம் நமசிவாய", "Maha Shivaratri today. Om Namah Shivaya")
            days == 1 -> L.t("நாளை மகா சிவராத்திரி", "Maha Shivaratri is tomorrow")
            monday -> L.t("சோமவாரம். இன்று சிவனுக்கு உகந்த நாள்", "Somavaram. Shiva's own day")
            changed -> L.t("உங்க போனில் இன்றைய சிவன் படம் வந்தாச்சு", "Today's Shiva wallpaper is on your phone")
            else -> L.t("இன்றைய சிவன் வால்பேப்பர் தயார்", "Today's Shiva wallpaper is ready")
        }
        val text = if (added > 0) L.t("$added புது சிவன் படங்கள் வந்திருக்கு. தொட்டுப் பாருங்க", "$added new Shiva wallpapers just came in. Tap to see")
            else L.t("தொட்டுப் பாருங்க, குடும்ப குரூப்புக்கும் அனுப்புங்க", "Tap to see it, and send it to the family group")
        val open = PendingIntent.getActivity(c, 1, Intent(c, ViewerActivity::class.java)
            .putExtra("ids", arrayOf(today.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
        if (pic != null && icon != null) b.setLargeIcon(icon).setStyle(Notification.BigPictureStyle().bigPicture(pic).setSummaryText(text))
        val n = b
            .setColor(col("#C8341E"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(1, n)
    }
}

/** "Your picture is in the app now" - the moment people share the app with friends. */
private fun notifyApproved(c: Context, n: Int) {
    if (Build.VERSION.SDK_INT >= 33 &&
        c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
    Daily.ensureChannel(c)
    val open = PendingIntent.getActivity(c, 3, Intent(c, UploadActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val n2 = Notification.Builder(c, "morning")
        .setSmallIcon(R.drawable.ic_notif)
        .setContentTitle(L.t("உங்க படம் இப்போ எல்லோர் ஆப்பிலும்!", "Your picture is in everyone's app now!"))
        .setContentText(L.t("$n படம் சேர்க்கப்பட்டது. நண்பர்களுக்கும் சொல்லுங்க", "$n added. Tell your friends to look for it"))
        .setColor(col("#1F6B3F"))
        .setContentIntent(open).setAutoCancel(true).build()
    c.getSystemService(NotificationManager::class.java).notify(2, n2)
}

class MorningReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pending = goAsync()
        Thread {
            try { Daily.runMorning(c) } finally {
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
