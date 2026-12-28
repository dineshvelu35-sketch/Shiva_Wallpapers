package com.superapps.sivam

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** Applies the chosen language and light/dark theme to any context. */
object Look {
    val LANGS = arrayOf("ta", "en", "hi", "te")
    val LANG_NAMES = arrayOf("தமிழ்", "English", "हिन्दी", "తెలుగు")

    fun lang(c: Context): String {
        Prefs.init(c)
        val p = Prefs.lang
        if (p in LANGS) return p
        val sys = Locale.getDefault().language
        return if (sys in LANGS) sys else "en"
    }

    fun wrap(base: Context): Context {
        Prefs.init(base)
        val cfg = Configuration(base.resources.configuration)
        val loc = Locale.forLanguageTag(lang(base))
        Locale.setDefault(loc)
        cfg.setLocale(loc)
        val night = when (Prefs.theme) {
            1 -> Configuration.UI_MODE_NIGHT_NO
            2 -> Configuration.UI_MODE_NIGHT_YES
            else -> base.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        }
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return base.createConfigurationContext(cfg)
    }

    fun isDark(c: Context) = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

/** Every screen: language + theme, edge to edge, and a few drawing helpers. */
open class BaseActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Look.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        // the app draws its own light and dark themes; stop the phone from inverting them
        if (Build.VERSION.SDK_INT >= 29) window.decorView.isForceDarkAllowed = false
    }

    fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    fun dpf(v: Float) = v * resources.displayMetrics.density
    fun c(id: Int) = getColor(id)

    @Suppress("DEPRECATION")
    fun edgeToEdge(root: View, onInsets: (top: Int, bottom: Int) -> Unit) {
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                onInsets(sb.top, sb.bottom)
            } else onInsets(insets.systemWindowInsetTop, insets.systemWindowInsetBottom)
            insets
        }
    }

    fun round(color: Int, radiusDp: Float, strokeColor: Int? = null): GradientDrawable = GradientDrawable().apply {
        setColor(color); cornerRadius = dpf(radiusDp)
        if (strokeColor != null) setStroke(dp(1), strokeColor)
    }

    fun ripple(bg: android.graphics.drawable.Drawable?, radiusDp: Float = 12f): RippleDrawable {
        val mask = round(0xFFFFFFFF.toInt(), radiusDp)
        return RippleDrawable(ColorStateList.valueOf(0x33808080), bg, mask)
    }

    fun text(t: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp); setTextColor(color)
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setLineSpacing(0f, 1.15f)
    }

    fun icon(res: Int, tint: Int, sizeDp: Int = 24): ImageView = ImageView(this).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    /** A 48 dp round icon button. */
    fun iconButton(res: Int, desc: String, tint: Int = c(R.color.ink), onClick: () -> Unit): ImageView = ImageView(this).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(tint)
        contentDescription = desc
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = ripple(null, 24f)
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    }

    /** Filled gold button, the one main action on a screen. */
    fun goldButton(t: String, onClick: () -> Unit): TextView = text(t, 16f, c(R.color.on_gold), true).apply {
        gravity = Gravity.CENTER
        background = ripple(round(c(R.color.gold), 24f), 24f)
        setPadding(dp(20), 0, dp(20), 0)
        minHeight = dp(48); isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
    }

    fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun toast(res: Int) = android.widget.Toast.makeText(this, res, android.widget.Toast.LENGTH_LONG).show()
}
