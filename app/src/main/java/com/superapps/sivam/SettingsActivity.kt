package com.superapps.sivam

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** One plain list. Big rows, real words, no hidden menus. */
class SettingsActivity : Activity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        setContentView(scroll)
        if (Build.VERSION.SDK_INT >= 30) scroll.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            val top = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).top else insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            val bot = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).bottom else insets.systemWindowInsetBottom
            v.setPadding(0, top, 0, bot)
            insets
        }
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        build()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun build() {
        list.removeAllViews()

        // header with a back arrow drawn as text, and the page title in the display face
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(20), dp(12))
        }
        head.addView(TextView(this).apply {
            text = "‹"; textSize = 34f; setTextColor(getColor(R.color.ink))
            setPadding(dp(12), 0, dp(12), dp(4)); contentDescription = L.t("பின்னால்", "Back")
            setOnClickListener { finish() }
        })
        head.addView(TextView(this).apply {
            text = L.t("அமைப்புகள்", "Settings"); textSize = 26f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); setTextColor(getColor(R.color.ink))
        })
        list.addView(head)
        rule(true)

        row(L.t("மொழி", "Language"), if (Prefs.tamil) "தமிழ்" else "English") {
            Prefs.tamil = !Prefs.tamil
            Daily.schedule(this); build()
        }

        toggle(L.t("காலை அறிவிப்பு", "Morning notification"),
            L.t("அன்றைய வால்பேப்பரை ஒரு சின்ன அறிவிப்பாகக் காட்டும்", "Shows that day's wallpaper in a small notification"),
            Prefs.remind) {
            Prefs.remind = it
            if (it && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            Daily.schedule(this)
        }

        row(L.t("காலை நேரம்", "Morning time"), timeText()) {
            TimePickerDialog(this, { _, h, m ->
                Prefs.hour = h; Prefs.minute = m; Daily.schedule(this); build()
            }, Prefs.hour, Prefs.minute, false).show()
        }

        val autoNames = arrayOf(L.t("வேண்டாம்", "Off"), L.t("முகப்புத் திரை", "Home screen"), L.t("பூட்டுத் திரை", "Lock screen"), L.t("இரண்டிலும்", "Both"))
        row(L.t("தினமும் தானாக மாற்று", "Change by itself every morning"), autoNames[Prefs.autoSet]) {
            AlertDialog.Builder(this)
                .setTitle(L.t("தினமும் தானாக மாற்று", "Change by itself every morning"))
                .setSingleChoiceItems(autoNames, Prefs.autoSet) { d, which ->
                    Prefs.autoSet = which; Daily.schedule(this); d.dismiss(); build()
                }.show()
        }

        toggle(L.t("காலண்டரில் மந்திரம்", "Mantra on the calendar style"),
            L.t("கீழே \"ஓம் நமசிவாய\" என்று அச்சாகும்", "Prints \"Om Namah Shivaya\" at the bottom"),
            Prefs.showText) { Prefs.showText = it }

        toggle(L.t("உடுக்கை சத்தம்", "Damaru sound"),
            L.t("குலுக்கும்போது சத்தம் வரும். அதிர்வு எப்போதும் உண்டு", "Plays when you shake. The buzz always stays"),
            Prefs.sound) { Prefs.sound = it }

        rule(true)
        row(L.t("நண்பர்களுக்குப் பகிர்", "Share the app with friends"), L.t("வாட்ஸ்அப் குரூப்பில் போடுங்க", "Post it in your WhatsApp group")) {
            Walls.shareApp(this)
        }
        rule(true)

        list.addView(TextView(this).apply {
            text = L.t(
                "புது படங்களை இறக்க மட்டும் இன்டர்நெட் பயன்படுகிறது. பார்த்த படங்கள் போனில் சேமிக்கப்படுவதால் இன்டர்நெட் இல்லாமலும் தெரியும். லாகின் தேவையில்லை. நீங்க படம் அனுப்பினால் மட்டும், அந்தப் படமும் நீங்க எழுதிய பெயரும் சரிபார்க்க எங்களுக்கு வரும்.",
                "Internet is used only to download new wallpapers. Ones you've seen are kept on the phone, so they work offline too. There's no login. Only if you send a picture, that picture and the name you type come to us for review.")
            textSize = 15f; setTextColor(getColor(R.color.muted)); setLineSpacing(0f, 1.25f)
            setPadding(dp(20), dp(20), dp(20), dp(4))
        })
        list.addView(TextView(this).apply {
            text = "Sivam " + packageManager.getPackageInfo(packageName, 0).versionName
            textSize = 13f; setTextColor(getColor(R.color.muted)); setPadding(dp(20), dp(4), dp(20), dp(32))
        })
    }

    private fun timeText(): String {
        val h12 = if (Prefs.hour % 12 == 0) 12 else Prefs.hour % 12
        val m = Prefs.minute.toString().padStart(2, '0')
        val part = when { Prefs.hour < 12 -> "காலை "; Prefs.hour < 16 -> "மதியம் "; Prefs.hour < 19 -> "மாலை "; else -> "இரவு " }
        return if (Prefs.tamil) part + "$h12:$m"
        else "$h12:$m " + (if (Prefs.hour < 12) "AM" else "PM")
    }

    private fun rule(strong: Boolean = false) {
        list.addView(View(this).apply {
            setBackgroundColor(getColor(if (strong) R.color.ink else R.color.rule))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (strong) dp(2) else dp(1)).apply {
            if (!strong) { marginStart = dp(20); marginEnd = dp(20) }
        })
    }

    private fun texts(title: String, sub: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@SettingsActivity).apply { text = title; textSize = 19f; setTextColor(getColor(R.color.ink)) })
        addView(TextView(this@SettingsActivity).apply {
            text = sub; textSize = 15f; setTextColor(getColor(R.color.muted)); setPadding(0, dp(3), 0, 0)
        })
    }

    private fun row(title: String, value: String, onClick: () -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16)); minimumHeight = dp(64)
            isClickable = true; setOnClickListener { onClick() }
            setBackgroundResource(android.R.drawable.list_selector_background)
        }
        r.addView(texts(title, value), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(TextView(this).apply { text = "›"; textSize = 26f; setTextColor(getColor(R.color.vermilion)) })
        list.addView(r); rule()
    }

    private fun toggle(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
        val sw = Switch(this).apply { isChecked = on }
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(16), dp(16)); minimumHeight = dp(64)
            isClickable = true; setOnClickListener { sw.toggle() }
        }
        sw.setOnCheckedChangeListener { _, c -> onChange(c) }
        r.addView(texts(title, sub), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(sw)
        list.addView(r); rule()
    }
}
