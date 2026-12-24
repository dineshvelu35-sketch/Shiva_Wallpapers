package com.superapps.sivam

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Colour from hex with optional alpha. */
fun col(hex: String, a: Int = 255): Int = (a shl 24) or (Color.parseColor(hex) and 0xFFFFFF)

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("sivam", Context.MODE_PRIVATE)
    }

    private fun s(k: String, d: String) = sp.getString(k, d) ?: d
    private fun put(k: String, v: String) = sp.edit().putString(k, v).apply()
    private fun put(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    private fun put(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    /** "" = follow the phone, else ta / en / hi / te */
    var lang: String get() = s("lang2", ""); set(v) = put("lang2", v)
    /** 0 = follow the phone, 1 = light, 2 = dark */
    var theme: Int get() = sp.getInt("theme", 0); set(v) = put("theme", v)
    var remind: Boolean get() = sp.getBoolean("remind", true); set(v) = put("remind", v)
    var hour: Int get() = sp.getInt("hour", 6); set(v) = put("hour", v)
    var minute: Int get() = sp.getInt("minute", 0); set(v) = put("minute", v)
    /** 0 = off, 1 = home, 2 = lock, 3 = both */
    var autoSet: Int get() = sp.getInt("autoSet", 0); set(v) = put("autoSet", v)
    var sound: Boolean get() = sp.getBoolean("sound", true); set(v) = put("sound", v)
    /** 0 = ask, 1 = HD, 2 = Full HD, 3 = 4K */
    var quality: Int get() = sp.getInt("quality", 0); set(v) = put("quality", v)
    var askedNotif: Boolean get() = sp.getBoolean("askedNotif", false); set(v) = put("askedNotif", v)
    var setCount: Int get() = sp.getInt("setCount", 0); set(v) = put("setCount", v)
    var likedRaw: String get() = s("liked", ""); set(v) = put("liked", v)
    var uploaderName: String get() = s("uploaderName", ""); set(v) = put("uploaderName", v)
    var knownLive: String get() = s("knownLive", ""); set(v) = put("knownLive", v)

    /** Random id for this install, used only to count uploads per phone and show "My uploads". */
    val deviceId: String
        get() {
            var id = sp.getString("deviceId", null)
            if (id == null) { id = java.util.UUID.randomUUID().toString(); put("deviceId", id) }
            return id
        }
}

/** Favourites live only on the phone, newest first. */
object Likes {
    fun all(): List<String> = Prefs.likedRaw.split(",").filter { it.isNotBlank() }
    fun has(id: String) = all().contains(id)
    fun toggle(id: String): Boolean {
        val l = all().toMutableList()
        val now = if (l.remove(id)) false else { l.add(0, id); true }
        Prefs.likedRaw = l.joinToString(",")
        return now
    }
}

object Today {
    fun epochDay(cal: Calendar = Calendar.getInstance()): Long {
        val offset = cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)
        return Math.floorDiv(cal.timeInMillis + offset, 86_400_000L)
    }

    /** "2027-03-06" -> epoch day, or null */
    fun parse(date: String): Long? {
        val p = date.split("-").mapNotNull { it.toIntOrNull() }
        if (p.size != 3) return null
        val c = Calendar.getInstance(); c.set(p[0], p[1] - 1, p[2], 12, 0, 0)
        return epochDay(c)
    }

    fun isMonday(cal: Calendar = Calendar.getInstance()) = cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY

    /** "Thursday, 24 December" in the app's language */
    fun label(c: Context): String =
        SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag(Look.lang(c))).format(java.util.Date())
}
