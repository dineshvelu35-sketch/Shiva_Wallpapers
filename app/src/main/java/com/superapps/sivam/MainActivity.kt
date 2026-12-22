package com.superapps.sivam

import android.Manifest
import android.animation.ObjectAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val work = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private lateinit var preview: ImageView
    private lateinit var styles: LinearLayout
    private lateinit var bottom: View
    private lateinit var topBar: View
    private lateinit var peek: View
    private lateinit var damaru: Damaru

    private var curStyle = 0
    private var variant = 0
    private var current: Bitmap? = null
    private var renderId = 0
    private var busy = false
    private var lang = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        lang = Prefs.tamil
        setContentView(R.layout.activity_main)

        preview = findViewById(R.id.preview)
        styles = findViewById(R.id.styles)
        bottom = findViewById(R.id.bottom)
        topBar = findViewById(R.id.topBar)
        peek = findViewById(R.id.peek)
        edgeToEdge()

        curStyle = savedInstanceState?.getInt("curStyle") ?: Today.style()
        variant = savedInstanceState?.getInt("variant") ?: 0

        damaru = Damaru(this) { main.post { shake() } }

        preview.setOnClickListener { togglePeek() }
        peek.setOnClickListener { togglePeek() }
        findViewById<View>(R.id.damaruBtn).setOnClickListener { shake() }
        findViewById<ImageButton>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.setBtn).setOnClickListener { askWhere() }
        findViewById<View>(R.id.waBtn).setOnClickListener { withBitmap { Walls.share(this, it, true) } }
        findViewById<View>(R.id.saveBtn).setOnClickListener { save() }

        applyTexts()
        buildStyleStrip()
        render()
        Daily.schedule(this)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("curStyle", curStyle); out.putInt("variant", variant)
    }

    override fun onResume() {
        super.onResume()
        damaru.start()
        if (lang != Prefs.tamil) { // language changed in settings
            lang = Prefs.tamil
            applyTexts(); buildStyleStrip(); render()
        }
    }

    override fun onPause() {
        super.onPause()
        damaru.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        damaru.release()
        work.shutdown()
    }

    @Suppress("DEPRECATION")
    private fun edgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        val root = findViewById<View>(R.id.root)
        val panel = findViewById<View>(R.id.panel)
        val topPad = topBarPad()
        val panelPad = panel.paddingBottom
        root.setOnApplyWindowInsetsListener { _, insets ->
            val top: Int; val bot: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars())
                top = sb.top; bot = sb.bottom
            } else {
                top = insets.systemWindowInsetTop; bot = insets.systemWindowInsetBottom
            }
            topBar.setPadding(topBar.paddingLeft, topPad + top, topBar.paddingRight, topBar.paddingBottom)
            panel.setPadding(panel.paddingLeft, panel.paddingTop, panel.paddingRight, panelPad + bot)
            peek.setPadding(0, top + dp(72), 0, 0)
            insets
        }
    }

    private fun topBarPad() = findViewById<View>(R.id.topBar).paddingTop

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun applyTexts() {
        findViewById<TextView>(R.id.dateTag).text = Today.label()
        findViewById<TextView>(R.id.damaruLabel).text = L.t("குலுக்குங்க", "Shake")
        findViewById<TextView>(R.id.setBtn).text = L.t("வால்பேப்பராக வை", "Set as wallpaper")
        findViewById<TextView>(R.id.waBtn).text = L.t("வாட்ஸ்அப்பில் அனுப்பு", "Send on WhatsApp")
        findViewById<TextView>(R.id.saveBtn).text = L.t("போனில் சேமி", "Save to phone")
        findViewById<TextView>(R.id.peekHint).text = L.t("பூட்டுத் திரையில் இப்படித் தெரியும். மீண்டும் தொடுங்க", "This is how your lock screen will look. Tap to go back")
    }

    private fun seed(): Long = if (variant == 0) Today.seed() else Today.seed() * 131 + variant

    private fun render() {
        val id = ++renderId
        val s = curStyle; val sd = seed()
        work.execute {
            val bmp = Walls.renderFull(this, s, sd)
            main.post {
                if (id != renderId || isFinishing) return@post
                current = bmp
                preview.alpha = 0.35f
                preview.setImageBitmap(bmp)
                preview.animate().alpha(1f).setDuration(260).start()
            }
        }
    }

    private fun buildStyleStrip() {
        styles.removeAllViews()
        val (sw, sh) = Walls.screenSize(this)
        val tw = dp(66); val th = tw * sh / sw
        for (i in 0 until Art.STYLE_COUNT) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(5), 0, dp(5), 0)
                isClickable = true
                contentDescription = Art.styleName(i)
                setOnClickListener { if (curStyle != i) { curStyle = i; markStyle(); render() } }
            }
            val frame = FrameLayout(this).apply { setPadding(dp(3), dp(3), dp(3), dp(3)); tag = "frame" }
            val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            frame.addView(img, FrameLayout.LayoutParams(tw, th))
            cell.addView(frame)
            val name = TextView(this).apply {
                text = Art.styleName(i); textSize = 14f
                setTextColor(getColor(R.color.ink)); gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            }
            cell.addView(name)
            styles.addView(cell)
            val small = 200
            val sd = Today.seed()
            work.execute {
                val b = Art.render(small, small * sh / sw, i, sd, Prefs.tamil, false)
                main.post { img.setImageBitmap(b) }
            }
        }
        markStyle()
    }

    private fun markStyle() {
        for (i in 0 until styles.childCount) {
            val cell = styles.getChildAt(i) as LinearLayout
            cell.getChildAt(0).setBackgroundResource(if (i == curStyle) R.drawable.thumb_on else R.drawable.thumb_off)
            (cell.getChildAt(1) as TextView).setTypeface(null, if (i == curStyle) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
    }

    /** Signature interaction: the damaru rattles and a fresh composition comes up. */
    private fun shake() {
        if (peek.visibility == View.VISIBLE) return
        damaru.play()
        val icon = findViewById<View>(R.id.damaruIcon)
        ObjectAnimator.ofFloat(icon, "rotation", 0f, -24f, 22f, -16f, 10f, 0f).setDuration(520).start()
        variant++
        render()
    }

    private fun togglePeek() {
        val show = peek.visibility != View.VISIBLE
        if (show) {
            val fmt = SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(this)) "H:mm" else "h:mm", Locale.getDefault())
            findViewById<TextView>(R.id.peekTime).text = fmt.format(Date())
            findViewById<TextView>(R.id.peekDate).text = Today.label()
        }
        peek.visibility = if (show) View.VISIBLE else View.GONE
        bottom.visibility = if (show) View.GONE else View.VISIBLE
        topBar.visibility = if (show) View.GONE else View.VISIBLE
    }

    private fun withBitmap(block: (Bitmap) -> Unit) {
        val b = current
        if (b == null || b.isRecycled) {
            Toast.makeText(this, L.t("ஒரு நொடி...", "One moment..."), Toast.LENGTH_SHORT).show(); return
        }
        try { block(b) } catch (e: Exception) {
            Toast.makeText(this, L.t("முடியலை, மீண்டும் முயற்சி செய்யுங்க", "That didn't work, please try again"), Toast.LENGTH_LONG).show()
        }
    }

    private fun askWhere() {
        val items = arrayOf(
            L.t("முகப்புத் திரை", "Home screen"),
            L.t("பூட்டுத் திரை", "Lock screen"),
            L.t("இரண்டிலும்", "Both")
        )
        AlertDialog.Builder(this)
            .setTitle(L.t("எங்கே வைக்கணும்?", "Where should it go?"))
            .setItems(items) { _, which -> setWallpaper(which + 1) }
            .setNegativeButton(L.t("வேண்டாம்", "Cancel"), null)
            .show()
    }

    private fun setWallpaper(which: Int) {
        if (busy) return
        withBitmap { bmp ->
            busy = true
            Toast.makeText(this, L.t("வைக்கிறோம்...", "Setting..."), Toast.LENGTH_SHORT).show()
            work.execute {
                val ok = try { Walls.set(this, bmp, which); true } catch (e: Exception) { false }
                main.post {
                    busy = false
                    if (ok) {
                        Prefs.setCount = Prefs.setCount + 1
                        Toast.makeText(this, L.t("வைத்தாச்சு. ஓம் நமசிவாய", "Done. Om Namah Shivaya"), Toast.LENGTH_LONG).show()
                        if (Prefs.setCount == 1) offerMorning()
                    } else {
                        Toast.makeText(this, L.t("முடியலை, மீண்டும் முயற்சி செய்யுங்க", "That didn't work, please try again"), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    /** Asked right after the first wallpaper is set, when it makes sense. */
    private fun offerMorning() {
        if (Prefs.askedNotif) return
        Prefs.askedNotif = true
        AlertDialog.Builder(this)
            .setTitle(L.t("தினமும் காலையில் புது படம்?", "A new picture every morning?"))
            .setMessage(L.t(
                "காலை 6 மணிக்கு அன்றைய சிவன் வால்பேப்பர் தானாகவே உங்க போனில் மாறும். ஒரு சின்ன அறிவிப்பும் வரும். நேரத்தை அமைப்புகளில் மாற்றலாம்.",
                "At 6 AM your phone gets that day's Shiva wallpaper by itself, with a small notification. You can change the time in settings."))
            .setPositiveButton(L.t("சரி, மாத்துங்க", "Yes, please")) { _, _ ->
                Prefs.autoSet = 3; Prefs.remind = true
                Daily.schedule(this)
                askNotifPermission()
            }
            .setNegativeButton(L.t("வேண்டாம்", "No thanks")) { _, _ -> askNotifPermission() }
            .show()
    }

    private fun askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }

    private fun save() {
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1); return
        }
        withBitmap { bmp ->
            work.execute {
                val ok = Walls.save(this, bmp)
                main.post {
                    Toast.makeText(this,
                        if (ok) L.t("கேலரியில் சேமித்தாச்சு (Pictures/Sivam)", "Saved to your gallery (Pictures/Sivam)")
                        else L.t("சேமிக்க முடியலை", "Couldn't save"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) save()
    }
}
