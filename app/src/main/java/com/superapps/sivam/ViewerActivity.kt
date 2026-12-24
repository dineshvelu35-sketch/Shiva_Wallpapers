package com.superapps.sivam

import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Full-screen preview: pinch to crop, swipe for the next, tap for the lock-screen look, shake for a surprise. */
class ViewerActivity : BaseActivity() {
    companion object {
        fun open(c: Context, walls: List<Wall>, index: Int) {
            c.startActivity(Intent(c, ViewerActivity::class.java)
                .putExtra("ids", walls.map { it.id }.toTypedArray())
                .putExtra("index", index))
        }
    }

    private val white = 0xFFFFFFFF.toInt()
    private val glass = 0x99000000.toInt()

    private lateinit var pic: ZoomImageView
    private lateinit var top: LinearLayout
    private lateinit var bottom: LinearLayout
    private lateinit var peek: LinearLayout
    private lateinit var hint: TextView
    private lateinit var titleTv: TextView
    private lateinit var byTv: TextView
    private lateinit var favIcon: ImageView
    private lateinit var spinner: ProgressBar
    private lateinit var damaru: Damaru

    private var walls: List<Wall> = emptyList()
    private var index = 0
    private lateinit var wall: Wall
    private var current: Bitmap? = null
    private var renderId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        walls = (intent.getStringArrayExtra("ids") ?: emptyArray()).mapNotNull { Wall.parse(it) }
        if (walls.isEmpty()) { finish(); return }
        index = (savedInstanceState?.getInt("index") ?: intent.getIntExtra("index", 0)).coerceIn(0, walls.size - 1)
        wall = walls[index]

        val root = FrameLayout(this).apply { setBackgroundColor(c(R.color.logo_bg)) }
        pic = ZoomImageView(this).apply { contentDescription = getString(R.string.cd_preview) }
        pic.onTap = { togglePeek() }
        pic.onSwipe = { go(it) }
        root.addView(pic, FrameLayout.LayoutParams(MATCH, MATCH))
        spinner = ProgressBar(this).apply { indeterminateTintList = ColorStateList.valueOf(c(R.color.gold)) }
        root.addView(spinner, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))

        // lock-screen peek
        peek = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; visibility = View.GONE; isClickable = true; setOnClickListener { togglePeek() } }
        root.addView(peek, FrameLayout.LayoutParams(MATCH, MATCH))

        // top bar
        top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), 0) }
        top.addView(pill(iconButton(R.drawable.ic_back, getString(R.string.back), white) { finish() }))
        val words = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(6))
            background = round(glass, 22f)
        }
        titleTv = text("", 16f, white, true).apply { maxLines = 1 }
        byTv = text("", 13f, 0xCCFFFFFF.toInt()).apply { maxLines = 1 }
        words.addView(titleTv); words.addView(byTv)
        top.addView(words, lp(0, WRAP, 1f).apply { setMargins(dp(8), 0, dp(8), 0) })
        top.addView(pill(iconButton(R.drawable.ic_info, getString(R.string.info), white) { info() }))
        top.addView(View(this), lp(dp(8), 1))
        top.addView(pill(iconButton(R.drawable.ic_flag, getString(R.string.report), white) { askReport() }))
        root.addView(top, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))

        // bottom actions
        bottom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        hint = text(getString(R.string.crop_hint), 13f, white).apply {
            gravity = Gravity.CENTER; setPadding(dp(14), dp(6), dp(14), dp(6)); background = round(glass, 16f)
        }
        bottom.addView(hint, lp(WRAP, WRAP).apply { bottomMargin = dp(12) })
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10)); background = round(0xB3000000.toInt(), 28f)
        }
        val fav = action(R.drawable.ic_heart, R.string.fav) { like() }
        favIcon = fav.getChildAt(0) as ImageView
        bar.addView(fav, lp(0, WRAP, 1f))
        bar.addView(action(R.drawable.ic_download, R.string.download) { Actions.download(this, wall) }, lp(0, WRAP, 1f))
        bar.addView(action(R.drawable.ic_set, R.string.set, primary = true) { Actions.askWhere(this, wall, current, pic.visibleCrop()) }, lp(0, WRAP, 1.2f))
        bar.addView(action(R.drawable.ic_wa, R.string.whatsapp) { Actions.share(this, wall, current, true) }, lp(0, WRAP, 1f))
        bar.addView(action(R.drawable.ic_share, R.string.share) { Actions.share(this, wall, current, false) }, lp(0, WRAP, 1f))
        bottom.addView(bar, lp(MATCH, WRAP))
        root.addView(bottom, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(dp(12), 0, dp(12), 0) })

        setContentView(root)
        edgeToEdge(root) { t, b ->
            top.setPadding(dp(10), t + dp(8), dp(10), 0)
            (bottom.layoutParams as FrameLayout.LayoutParams).bottomMargin = b + dp(14)
            bottom.requestLayout()
            peek.setPadding(0, t + dp(80), 0, 0)
        }

        damaru = Damaru(this) { Actions.ui { shake() } }
        show()
        hint.postDelayed({ hint.animate().alpha(0f).setDuration(600).start() }, 4000)
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("index", index) }
    override fun onResume() { super.onResume(); if (::damaru.isInitialized) damaru.start() }
    override fun onPause() { super.onPause(); if (::damaru.isInitialized) damaru.stop() }
    override fun onDestroy() { super.onDestroy(); if (::damaru.isInitialized) damaru.release() }

    /** Opened from the notification: going back lands on the app, not outside it. */
    override fun finish() {
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        super.finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Actions.onPermission(this, requestCode, grantResults)
    }

    private fun pill(v: View): View = v.apply { background = ripple(round(glass, 24f), 24f) }

    private fun action(ic: Int, label: Int, primary: Boolean = false, onClick: () -> Unit): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        isClickable = true; isFocusable = true; contentDescription = getString(label)
        background = ripple(null, 20f); setPadding(0, dp(4), 0, dp(4))
        val size = if (primary) 52 else 40
        val ivw = ImageView(this@ViewerActivity).apply {
            setImageResource(ic)
            imageTintList = ColorStateList.valueOf(if (primary) c(R.color.on_gold) else white)
            setPadding(dp(if (primary) 14 else 8), dp(if (primary) 14 else 8), dp(if (primary) 14 else 8), dp(if (primary) 14 else 8))
            if (primary) background = round(col("#D9A84A"), 26f)
        }
        addView(ivw, lp(dp(size), dp(size)))
        addView(text(getString(label), 12f, white).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0); maxLines = 1 })
        setOnClickListener { onClick() }
    }

    private fun show() {
        titleTv.text = Catalog.title(this, wall)
        val p = Remote.find(this, wall.photo)
        val by = p?.credit?.ifBlank { p.byName }.orEmpty()
        byTv.text = if (by.isNotBlank()) getString(R.string.by_name, by) else if (walls.size > 1) "${index + 1} / ${walls.size}" else ""
        byTv.visibility = if (byTv.text.isEmpty()) View.GONE else View.VISIBLE
        bindFav()
        val id = ++renderId
        val w = wall
        current = null
        spinner.visibility = View.VISIBLE
        // the small picture first, so something shows at once; then Full HD
        Images.get("${w.photo}:thumb")?.let { pic.setImageBitmap(it) }
        Actions.bg {
            val b = try { Remote.bitmap(this, w.photo, Size.HD, 4000) } catch (e: Exception) { null }
            Actions.ui {
                if (id != renderId || isFinishing) return@ui
                spinner.visibility = View.GONE
                if (b == null) { Toast.makeText(this, R.string.needs_net, Toast.LENGTH_LONG).show(); return@ui }
                current = b
                pic.setImageBitmap(b)
            }
        }
    }

    private fun go(step: Int) {
        if (walls.size < 2) return
        index = Math.floorMod(index + step, walls.size)
        wall = walls[index]
        show()
    }

    /** Signature: shake the phone like a damaru, the drum rattles and a surprise wallpaper comes up. */
    private fun shake() {
        if (peek.visibility == View.VISIBLE) return
        val others = Catalog.all(this).filter { it.id != wall.id }
        if (others.isEmpty()) return
        damaru.play()
        ObjectAnimator.ofFloat(pic, "rotation", 0f, -2f, 2f, -1f, 0f).setDuration(400).start()
        wall = others[(Math.random() * others.size).toInt()]
        show()
    }

    private fun like() {
        val on = Likes.toggle(wall.id)
        bindFav()
        val id = wall.photo
        Actions.bg { try { Remote.keepOffline(this, id, on) } catch (_: Exception) { } }
        if (on) favIcon.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).withEndAction {
            favIcon.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }.start()
    }

    private fun bindFav() {
        val on = Likes.has(wall.id)
        favIcon.setImageResource(if (on) R.drawable.ic_heart_fill else R.drawable.ic_heart)
        favIcon.imageTintList = ColorStateList.valueOf(if (on) col("#F2C46B") else white)
    }

    private fun togglePeek() {
        val showing = peek.visibility != View.VISIBLE
        peek.removeAllViews()
        if (showing) {
            val fmt = SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(this)) "H:mm" else "h:mm", Locale.getDefault())
            peek.addView(text(fmt.format(Date()), 76f, white).apply { setShadowLayer(8f, 0f, 2f, 0x66000000) })
            peek.addView(text(Today.label(this), 18f, white).apply { setShadowLayer(6f, 0f, 1f, 0x66000000) })
            peek.addView(text(getString(R.string.peek_hint), 14f, white).apply {
                setPadding(dp(14), dp(6), dp(14), dp(6)); background = round(glass, 16f)
            }, lp(WRAP, WRAP).apply { topMargin = dp(24) })
        }
        peek.visibility = if (showing) View.VISIBLE else View.GONE
        top.visibility = if (showing) View.GONE else View.VISIBLE
        bottom.visibility = if (showing) View.GONE else View.VISIBLE
    }

    private fun info() {
        val p = Remote.find(this, wall.photo) ?: return
        val size = when {
            p.is4k -> "4K"
            maxOf(p.w, p.h) >= 1900 -> "Full HD"
            else -> "HD"
        } + " (${p.w} x ${p.h})"
        val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Locale.forLanguageTag(Look.lang(this))).format(Date(p.createdAt))
        val credit = p.credit.ifBlank { p.byName }.ifBlank { getString(R.string.app_name) }
        val msg = listOf(
            getString(R.string.info_category) to getString(Catalog.cat(p.category).name),
            getString(R.string.info_credit) to credit,
            getString(R.string.info_licence) to Catalog.licenceText(this, p.licence),
            getString(R.string.info_size) to size,
            getString(R.string.info_added) to date,
        ).joinToString("\n\n") { "${it.first}\n${it.second}" }
        AlertDialog.Builder(this).setTitle(R.string.info_title).setMessage(msg).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun askReport() {
        val id = wall.photo
        AlertDialog.Builder(this)
            .setTitle(R.string.report_title)
            .setMessage(R.string.report_msg)
            .setPositiveButton(R.string.report) { _, _ ->
                Actions.bg {
                    val ok = Remote.report(id)
                    Actions.ui { Toast.makeText(this, if (ok) R.string.report_ok else R.string.failed_net, Toast.LENGTH_LONG).show() }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
