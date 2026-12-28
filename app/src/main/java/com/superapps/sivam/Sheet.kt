package com.superapps.sivam

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The app's own bottom sheet, in the app's colours (light or dark), used instead of the
 * phone's plain dialogs. Build it with title / message / item / button, then show().
 */
class Sheet(private val a: BaseActivity) {
    private val d = Dialog(a)
    private val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, a.dp(10), 0, a.dp(16)) }
    private val buttons = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(a.dp(20), a.dp(12), a.dp(20), 0) }

    init {
        // little handle at the top, like every bottom sheet people already know
        box.addView(View(a).apply { background = a.round(a.c(R.color.line), 3f) },
            LinearLayout.LayoutParams(a.dp(40), a.dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = a.dp(10) })
    }

    fun title(t: String) = apply {
        box.addView(a.text(t, 19f, a.c(R.color.ink), true).apply { setPadding(a.dp(22), a.dp(6), a.dp(22), a.dp(6)) })
    }

    fun message(t: String) = apply {
        box.addView(a.text(t, 15f, a.c(R.color.muted)).apply { setPadding(a.dp(22), a.dp(2), a.dp(22), a.dp(10)); setLineSpacing(0f, 1.3f) })
    }

    /** A tappable row; the sheet closes before onClick runs. */
    fun item(icon: Int?, label: String, checked: Boolean = false, onClick: () -> Unit) = apply {
        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(a.dp(22), a.dp(4), a.dp(18), a.dp(4)); minimumHeight = a.dp(56)
            background = a.ripple(null, 0f); isClickable = true; isFocusable = true
            setOnClickListener { d.dismiss(); onClick() }
        }
        if (icon != null) row.addView(a.icon(icon, a.c(R.color.gold), 24), LinearLayout.LayoutParams(a.dp(24), a.dp(24)).apply { marginEnd = a.dp(16) })
        row.addView(a.text(label, 17f, a.c(R.color.ink), checked), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (checked) row.addView(ImageView(a).apply {
            setImageResource(R.drawable.ic_check); imageTintList = ColorStateList.valueOf(a.c(R.color.gold))
        }, LinearLayout.LayoutParams(a.dp(22), a.dp(22)))
        box.addView(row)
    }

    fun button(label: String, primary: Boolean = false, onClick: (() -> Unit)? = null) = apply {
        val b = a.text(label, 16f, if (primary) a.c(R.color.on_gold) else a.c(R.color.ink), true).apply {
            gravity = Gravity.CENTER; minHeight = a.dp(50)
            background = a.ripple(a.round(if (primary) a.c(R.color.gold) else a.c(R.color.surface2), 25f), 25f)
            isClickable = true; setOnClickListener { d.dismiss(); onClick?.invoke() }
        }
        if (buttons.childCount > 0) buttons.addView(View(a), LinearLayout.LayoutParams(a.dp(10), 1))
        buttons.addView(b, LinearLayout.LayoutParams(0, a.dp(50), 1f))
    }

    fun show() {
        if (buttons.childCount > 0) box.addView(buttons)
        val scroll = ScrollView(a).apply {
            background = GradientDrawable().apply {
                setColor(a.c(R.color.surface))
                val r = a.dpf(26f); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            addView(box)
        }
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(scroll)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setWindowAnimations(android.R.style.Animation_InputMethod)
            setDimAmount(0.45f)
            if (android.os.Build.VERSION.SDK_INT >= 29) decorView.isForceDarkAllowed = false
        }
        d.show()
    }
}
