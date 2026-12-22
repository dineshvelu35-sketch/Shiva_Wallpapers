package com.superapps.sivam

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar
import java.util.Locale

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) {
            sp = c.applicationContext.getSharedPreferences("sivam", Context.MODE_PRIVATE)
            if (!sp.contains("lang")) {
                sp.edit().putString("lang", if (Locale.getDefault().language == "ta") "ta" else "en").apply()
            }
        }
    }

    var tamil: Boolean
        get() = sp.getString("lang", "ta") == "ta"
        set(v) = sp.edit().putString("lang", if (v) "ta" else "en").apply()

    var remind: Boolean
        get() = sp.getBoolean("remind", true)
        set(v) = sp.edit().putBoolean("remind", v).apply()

    var hour: Int
        get() = sp.getInt("hour", 6)
        set(v) = sp.edit().putInt("hour", v).apply()

    var minute: Int
        get() = sp.getInt("minute", 0)
        set(v) = sp.edit().putInt("minute", v).apply()

    /** 0 = off, 1 = home, 2 = lock, 3 = both */
    var autoSet: Int
        get() = sp.getInt("autoSet", 0)
        set(v) = sp.edit().putInt("autoSet", v).apply()

    var showText: Boolean
        get() = sp.getBoolean("showText", true)
        set(v) = sp.edit().putBoolean("showText", v).apply()

    var sound: Boolean
        get() = sp.getBoolean("sound", true)
        set(v) = sp.edit().putBoolean("sound", v).apply()

    var askedNotif: Boolean
        get() = sp.getBoolean("askedNotif", false)
        set(v) = sp.edit().putBoolean("askedNotif", v).apply()

    var setCount: Int
        get() = sp.getInt("setCount", 0)
        set(v) = sp.edit().putInt("setCount", v).apply()
}

/** Tamil / English text picked by the in-app language switch. */
object L {
    fun t(ta: String, en: String) = if (Prefs.tamil) ta else en
}

/** Today's wallpaper is the same for everyone on the same date, so a family can share "today's". */
object Today {
    fun epochDay(cal: Calendar = Calendar.getInstance()): Long {
        val offset = cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)
        return Math.floorDiv(cal.timeInMillis + offset, 86_400_000L)
    }

    fun isMonday(cal: Calendar = Calendar.getInstance()) = cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY

    /** Monday (Somavaram) is always the lingam. Other days rotate through the rest. */
    fun style(cal: Calendar = Calendar.getInstance()): Int {
        if (isMonday(cal)) return Art.LINGAM
        val others = intArrayOf(Art.CALENDAR, Art.KAILASH, Art.VIBHUTI, Art.PATTERN, Art.MALA)
        return others[Math.floorMod(epochDay(cal), others.size.toLong()).toInt()]
    }

    fun seed(cal: Calendar = Calendar.getInstance()) = epochDay(cal)

    private val taDays = arrayOf("ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி")
    private val enDays = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val taMonths = arrayOf("ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்")
    private val enMonths = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    fun label(cal: Calendar = Calendar.getInstance()): String {
        val d = cal.get(Calendar.DAY_OF_WEEK) - 1
        val m = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return if (Prefs.tamil) "${taDays[d]}, $day ${taMonths[m]}" else "${enDays[d]}, $day ${enMonths[m]}"
    }
}
