package com.superapps.sivam

import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Full-screen wallpaper: swipe for the next one, tap for the lock-screen peek, shake for a new one. */
class ViewerActivity : Activity() {
    companion object {
        fun open(c: Context, walls: List<Wall>, index: Int) {
            c.startActivity(Intent(c, ViewerActivity::class.java)
                .putExtra("ids", walls.map { it.id }.toTypedArray())
                .putExtra("index", index))
        }
    }

    private lateinit var preview: ImageView
    private lateinit var peek: View
    private lateinit var bottom: View
    private lateinit var topBar: View
    private lateinit var damaru: Damaru

    private var walls: List<Wall> = emptyList()
    private var index = 0
    private var shaken = 0
    private var wall = Catalog.today()
    private var current: Bitmap? = null
    private var renderId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContentView(R.layout.activity_viewer)
        preview = findViewById(R.id.preview)
        peek = findViewById(R.id.peek)
        bottom = findViewById(R.id.bottom)
        topBar = findViewById(R.id.topBar)
        edgeToEdge()

        walls = (intent.getStringArrayExtra("ids") ?: emptyArray()).mapNotNull { Wall.parse(it) }
        if (walls.isEmpty()) walls = listOf(Catalog.today())
        index = (savedInstanceState?.getInt("index") ?: intent.getIntExtra("index", 0)).coerceIn(0, walls.size - 1)
        wall = walls[index]

        damaru = Damaru(this) { Actions.ui { shake() } }

        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { togglePeek(); return true }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (peek.visibility == View.VISIBLE || abs(vx) < abs(vy) || abs(vx) < 600) return false
                go(if (vx < 0) 1 else -1)
                return true
            }
        })
        preview.setOnTouchListener { _, ev -> gestures.onTouchEvent(ev) }
        peek.setOnClickListener { togglePeek() }

        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.damaruBtn).setOnClickListener { shake() }
        findViewById<TextView>(R.id.reportBtn).apply {
            text = L.t("புகார்", "Report")
            setOnClickListener { askReport() }
        }
        findViewById<View>(R.id.likeBtn).setOnClickListener { like() }
        findViewById<View>(R.id.setBtn).setOnClickListener { Actions.askWhere(this, wall, current) }
        findViewById<View>(R.id.saveBtn).setOnClickListener { Actions.save(this, wall, current) }
        findViewById<View>(R.id.waBtn).setOnClickListener { Actions.whatsapp(this, wall, current) }

        findViewById<TextView>(R.id.damaruLabel).text = L.t("குலுக்குங்க", "Shake")
        findViewById<TextView>(R.id.setLabel).text = L.t("வை", "Set")
        findViewById<TextView>(R.id.saveLabel).text = L.t("சேமி", "Save")
        findViewById<TextView>(R.id.waLabel).text = L.t("வாட்ஸ்அப்", "WhatsApp")
        findViewById<TextView>(R.id.peekHint).text = L.t("பூட்டுத் திரையில் இப்படித் தெரியும். மீண்டும் தொடுங்க", "This is how your lock screen will look. Tap to go back")
        show()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("index", index)
    }

    /** Opened from the notification: going back should land on the wallpapers page, not close the app. */
    override fun finish() {
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        super.finish()
    }

    override fun onResume() { super.onResume(); damaru.start() }
    override fun onPause() { super.onPause(); damaru.stop() }
    override fun onDestroy() { super.onDestroy(); damaru.release() }

    @Suppress("DEPRECATION")
    private fun edgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        val panel = findViewById<View>(R.id.panel)
        val topPad = topBar.paddingTop
        val panelPad = panel.paddingBottom
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { _, insets ->
            val top: Int; val bot: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars()); top = sb.top; bot = sb.bottom
            } else { top = insets.systemWindowInsetTop; bot = insets.systemWindowInsetBottom }
            topBar.setPadding(topBar.paddingLeft, topPad + top, topBar.paddingRight, topBar.paddingBottom)
            panel.setPadding(panel.paddingLeft, panel.paddingTop, panel.paddingRight, panelPad + bot)
            peek.setPadding(0, top + (72 * resources.displayMetrics.density).toInt(), 0, 0)
            insets
        }
    }

    private fun show() {
        findViewById<TextView>(R.id.title).text = Catalog.title(this, wall)
        val by = wall.photo?.let { Remote.find(this, it)?.byName }.orEmpty()
        findViewById<TextView>(R.id.counter).text = when {
            by.isNotBlank() -> L.t("அனுப்பியவர்: $by", "by $by")
            shaken > 0 -> L.t("புதுசு", "new")
            walls.size > 1 -> "${index + 1} / ${walls.size}"
            else -> L.t("இன்று", "today")
        }
        findViewById<View>(R.id.reportBtn).visibility = if (wall.photo != null) View.VISIBLE else View.GONE
        bindLike()
        val id = ++renderId
        val w = wall
        if (w.photo != null) preview.setImageDrawable(null)
        Actions.bg {
            val bmp = try { Catalog.full(this, w) } catch (e: Exception) { null }
            Actions.ui {
                if (id != renderId || isFinishing) return@ui
                if (bmp == null) {
                    android.widget.Toast.makeText(this, L.t("இந்தப் படத்தை இறக்க இன்டர்நெட் வேணும்", "This photo needs internet to load"), android.widget.Toast.LENGTH_LONG).show()
                    return@ui
                }
                current = bmp
                preview.alpha = 0.35f
                preview.setImageBitmap(bmp)
                preview.animate().alpha(1f).setDuration(240).start()
            }
        }
    }

    private fun go(step: Int) {
        if (walls.size < 2) return
        index = Math.floorMod(index + step, walls.size)
        shaken = 0
        wall = walls[index]
        current = null
        show()
    }

    /** Signature interaction: the damaru rattles and a fresh composition of this style comes up. */
    private fun shake() {
        if (peek.visibility == View.VISIBLE) return
        damaru.play()
        ObjectAnimator.ofFloat(findViewById<View>(R.id.damaruIcon), "rotation", 0f, -24f, 22f, -16f, 10f, 0f).setDuration(520).start()
        shaken++
        wall = if (wall.photo != null) {
            val ups = Catalog.uploads(this).filter { it.id != wall.id }
            if (ups.isEmpty()) wall else ups[(Math.random() * ups.size).toInt()]
        } else Wall(wall.style, walls[index].seed * 31 + shaken)
        current = null
        show()
    }

    /** Users can flag a bad upload; three reports send it back for the admin to review. */
    private fun askReport() {
        val id = wall.photo ?: return
        android.app.AlertDialog.Builder(this)
            .setTitle(L.t("இந்தப் படத்தில் ஏதாவது தப்பா?", "Something wrong with this picture?"))
            .setMessage(L.t("தவறான படம், வேறு ஒருவரின் படம், அல்லது சிவனுக்குத் தொடர்பில்லாதது என்றால் புகார் செய்யுங்க. நாங்கள் பார்த்து நீக்குவோம்.",
                "Report it if it's offensive, someone else's work, or not about Shiva. We'll check it and take it down."))
            .setPositiveButton(L.t("புகார் செய்", "Report")) { _, _ ->
                Actions.bg {
                    val ok = Remote.report(id)
                    Actions.ui {
                        android.widget.Toast.makeText(this,
                            if (ok) L.t("நன்றி. நாங்கள் பார்க்கிறோம்", "Thanks. We'll take a look") else L.t("அனுப்ப முடியலை, இன்டர்நெட் பாருங்க", "Couldn't send, check your internet"),
                            android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(L.t("வேண்டாம்", "Cancel"), null)
            .show()
    }

    private fun like() {
        val on = Likes.toggle(wall.id)
        bindLike()
        val icon = findViewById<View>(R.id.likeBtnIcon)
        if (on) icon.animate().scaleX(1.2f).scaleY(1.2f).setDuration(120).withEndAction {
            icon.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }.start()
    }

    private fun bindLike() {
        val on = Likes.has(wall.id)
        findViewById<ImageView>(R.id.likeBtnIcon).setImageResource(if (on) R.drawable.ic_heart_fill else R.drawable.ic_heart_line)
        findViewById<TextView>(R.id.likeLabel).text = if (on) L.t("பிடித்தது", "Liked") else L.t("பிடிச்சிருக்கு", "Like")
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Actions.onPermission(this, requestCode, grantResults)
    }
}
