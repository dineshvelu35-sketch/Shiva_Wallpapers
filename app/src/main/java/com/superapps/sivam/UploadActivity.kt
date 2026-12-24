package com.superapps.sivam

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Anyone can send a Shiva picture. It waits for the admin's approval before it shows up for everyone. */
class UploadActivity : BaseActivity() {
    private val maxPick = 5
    private lateinit var list: LinearLayout
    private lateinit var picked: LinearLayout
    private lateinit var pickedScroll: View
    private lateinit var nameBox: EditText
    private lateinit var rights: CheckBox
    private lateinit var sendBtn: TextView
    private lateinit var status: TextView
    private lateinit var catRow: LinearLayout
    private lateinit var mineBox: LinearLayout
    private lateinit var mineHead: View

    private val uris = ArrayList<Uri>()
    private var category = "mahadev"
    private var sending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { setBackgroundColor(c(R.color.bg)) }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        setContentView(scroll)
        edgeToEdge(scroll) { t, b -> scroll.setPadding(0, t, 0, b) }
        build()
        loadMine()
        // opened from "My uploads" in the menu: start at that list
        if (intent.getBooleanExtra("mine", false)) scroll.postDelayed({ scroll.smoothScrollTo(0, mineHead.top) }, 250)
    }

    private fun label(res: Int) = text(getString(res), 15f, c(R.color.muted), true).apply { setPadding(dp(20), dp(20), dp(20), dp(6)) }

    private fun build() {
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), dp(4), dp(16), dp(4)) }
        head.addView(iconButton(R.drawable.ic_back, getString(R.string.back)) { finish() })
        head.addView(text(getString(R.string.u_title), 22f, c(R.color.ink), true).apply { setPadding(dp(4), 0, 0, 0) })
        list.addView(head)
        list.addView(text(getString(R.string.u_intro), 16f, c(R.color.ink)).apply { setPadding(dp(20), dp(4), dp(20), dp(8)) })

        list.addView(text(getString(R.string.u_pick), 17f, c(R.color.gold), true).apply {
            gravity = Gravity.CENTER; minHeight = dp(56)
            background = ripple(round(c(R.color.surface), 16f, c(R.color.gold)), 16f)
            isClickable = true; setOnClickListener { pick() }
        }, lp(MATCH, WRAP).apply { setMargins(dp(20), dp(10), dp(20), 0) })
        picked = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), dp(12), dp(16), 0) }
        pickedScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(picked); visibility = View.GONE }
        list.addView(pickedScroll)

        list.addView(label(R.string.u_name))
        nameBox = EditText(this).apply {
            setText(Prefs.uploaderName); setHint(R.string.u_name_hint)
            textSize = 17f; setTextColor(c(R.color.ink)); setHintTextColor(c(R.color.muted))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine(); filters = arrayOf(InputFilter.LengthFilter(30))
            background = round(c(R.color.surface), 12f, c(R.color.line)); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        list.addView(nameBox, lp(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), 0) })

        list.addView(label(R.string.u_category))
        catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), 0, dp(16), 0) }
        list.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(catRow) })
        drawCats()

        rights = CheckBox(this).apply { setText(R.string.u_rights); textSize = 15f; setTextColor(c(R.color.ink)); buttonTintList = android.content.res.ColorStateList.valueOf(c(R.color.gold)) }
        list.addView(rights, lp(MATCH, WRAP).apply { setMargins(dp(14), dp(16), dp(20), 0) })

        sendBtn = goldButton(getString(R.string.u_send)) { send() }
        list.addView(sendBtn, lp(MATCH, dp(54)).apply { setMargins(dp(20), dp(16), dp(20), 0) })
        status = text("", 15f, c(R.color.muted)).apply { setPadding(dp(20), dp(10), dp(20), 0) }
        list.addView(status)

        list.addView(View(this).apply { setBackgroundColor(c(R.color.line)) }, lp(MATCH, dp(1)).apply { topMargin = dp(24) })
        mineHead = text(getString(R.string.u_mine), 19f, c(R.color.ink), true).apply { setPadding(dp(20), dp(16), dp(20), dp(4)) }
        list.addView(mineHead)
        mineBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.addView(mineBox)
        list.addView(View(this), lp(1, dp(32)))
    }

    /** Categories as tappable chips; the special days come last. */
    private fun drawCats() {
        catRow.removeAllViews()
        for (cat in Catalog.CATS) {
            val on = cat.key == category
            catRow.addView(text(getString(cat.name), 15f, if (on) c(R.color.on_gold) else c(R.color.ink), on).apply {
                gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0); minHeight = dp(44)
                background = round(if (on) c(R.color.gold) else c(R.color.surface), 22f, if (on) null else c(R.color.line))
                isClickable = true; setOnClickListener { category = cat.key; drawCats() }
            }, lp(WRAP, dp(44)).apply { marginEnd = dp(8) })
        }
    }

    private fun pick() {
        val i = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, maxPick)
        else Intent(Intent.ACTION_GET_CONTENT).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).addCategory(Intent.CATEGORY_OPENABLE)
        try { startActivityForResult(i, 5) } catch (e: Exception) { status.setText(R.string.u_open_fail) }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 5 || resultCode != RESULT_OK || data == null) return
        uris.clear()
        val clip = data.clipData
        if (clip != null) for (k in 0 until minOf(clip.itemCount, maxPick)) uris.add(clip.getItemAt(k).uri)
        else data.data?.let { uris.add(it) }
        showPicked()
    }

    private fun showPicked() {
        picked.removeAllViews()
        pickedScroll.visibility = if (uris.isEmpty()) View.GONE else View.VISIBLE
        status.text = if (uris.isEmpty()) "" else getString(R.string.u_picked, uris.size)
        for (u in uris) {
            val f = FrameLayout(this).apply { background = round(c(R.color.surface2), 12f); clipToOutline = true }
            val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            f.addView(img, FrameLayout.LayoutParams(dp(72), dp(128)))
            picked.addView(f, lp(WRAP, WRAP).apply { marginEnd = dp(8) })
            Actions.bg {
                val b = try { decode(u, 260) } catch (e: Exception) { null }
                Actions.ui { if (b != null) img.setImageBitmap(b) }
            }
        }
    }

    /** Decodes a picked photo with the long side at most maxSide, rotated the right way up. */
    private fun decode(u: Uri, maxSide: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, u)) { dec, info, _ ->
                val w = info.size.width; val h = info.size.height
                val s = minOf(1f, maxSide.toFloat() / maxOf(w, h))
                dec.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val b = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw IllegalStateException("unreadable")
        val s = minOf(1f, maxSide.toFloat() / maxOf(b.width, b.height))
        return if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).roundToInt(), (b.height * s).roundToInt(), true) else b
    }

    private fun jpeg(b: Bitmap, q: Int): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()

    private fun scaled(b: Bitmap, longSide: Int): Bitmap {
        val s = longSide.toFloat() / maxOf(b.width, b.height)
        return if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).roundToInt(), (b.height * s).roundToInt(), true)
    }

    private fun send() {
        if (sending) return
        val name = nameBox.text.toString().trim()
        when {
            uris.isEmpty() -> { status.setText(R.string.u_need_pick); return }
            name.isEmpty() -> { status.setText(R.string.u_need_name); nameBox.requestFocus(); return }
            !rights.isChecked -> { status.setText(R.string.u_need_tick); return }
        }
        Prefs.uploaderName = name
        sending = true; sendBtn.alpha = 0.5f
        val todo = ArrayList(uris); val cat = category
        Actions.bg {
            var ok = 0
            val problems = ArrayList<String>()
            todo.forEachIndexed { i, u ->
                Actions.ui { status.text = getString(R.string.u_sending, i + 1, todo.size) }
                val msg: Int? = try {
                    val big = decode(u, 3840)
                    when {
                        big.height < big.width -> R.string.u_landscape
                        big.width < 540 || big.height < 900 -> R.string.u_small
                        else -> {
                            val hd = scaled(big, 1920)
                            val thumb = Bitmap.createScaledBitmap(big, 480, (big.height * 480f / big.width).roundToInt(), true)
                            var full: ByteArray? = null
                            if (big.height > 2000) {
                                var q = 88; full = jpeg(big, q)
                                while (full!!.size > 5_500_000 && q > 60) { q -= 8; full = jpeg(big, q) }
                            }
                            var hq = 86; var hdBytes = jpeg(hd, hq)
                            while (hdBytes.size > 2_800_000 && hq > 60) { hq -= 8; hdBytes = jpeg(hd, hq) }
                            val w = if (full != null) big.width else hd.width
                            val h = if (full != null) big.height else hd.height
                            when (Remote.upload(jpeg(thumb, 80), hdBytes, full, w, h, cat, name)) {
                                0 -> null; 1 -> R.string.failed_net; 2 -> R.string.u_limit; else -> R.string.u_failed
                            }
                        }
                    }
                } catch (e: Exception) { R.string.u_unreadable }
                if (msg == null) ok++ else problems.add("${i + 1}: ${getString(msg)}")
            }
            Actions.ui {
                sending = false; sendBtn.alpha = 1f
                val sb = StringBuilder()
                if (ok > 0) sb.append(getString(R.string.u_sent, ok))
                if (problems.isNotEmpty()) { if (sb.isNotEmpty()) sb.append("\n"); sb.append(problems.joinToString("\n")) }
                if (ok > 0) { uris.clear(); showPicked(); rights.isChecked = false }
                status.text = sb.toString()
                loadMine()
            }
        }
    }

    private fun loadMine() {
        Actions.bg {
            val mine = Remote.mine()
            Actions.ui { if (!isFinishing) drawMine(mine) }
        }
    }

    private fun drawMine(mine: List<MyUpload>?) {
        mineBox.removeAllViews()
        if (mine == null || mine.isEmpty()) {
            mineBox.addView(text(getString(if (mine == null) R.string.u_mine_offline else R.string.u_mine_none), 15f, c(R.color.muted)).apply { setPadding(dp(20), dp(6), dp(20), 0) })
            return
        }
        val fmt = SimpleDateFormat("d MMM", Locale.forLanguageTag(Look.lang(this)))
        for (m in mine) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(12)) }
            val name = m.title.ifBlank { getString(Catalog.cat(m.category).name) }
            row.addView(text(name + "\n" + fmt.format(Date(m.createdAt)), 15f, c(R.color.ink)), lp(0, WRAP, 1f))
            val (label, color) = when (m.status) {
                "live" -> R.string.u_live to R.color.wa
                "removed" -> R.string.u_removed to R.color.danger
                else -> R.string.u_pending to R.color.muted
            }
            row.addView(text(getString(label), 14f, c(color), true))
            mineBox.addView(row)
            mineBox.addView(View(this).apply { setBackgroundColor(c(R.color.line)) }, lp(MATCH, dp(1)).apply { marginStart = dp(20); marginEnd = dp(20) })
        }
    }
}
