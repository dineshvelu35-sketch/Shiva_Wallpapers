package com.superapps.sivam

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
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

/**
 * Anyone can send a Shiva photo. It waits for the admin to approve it before it
 * shows up in everyone's app; the uploader sees where each one stands below.
 */
class UploadActivity : Activity() {
    private val maxPick = 5
    private val cats = arrayOf("shiva", "lingam", "nataraja", "temple", "kailash", "quotes")

    private lateinit var list: LinearLayout
    private lateinit var picked: LinearLayout
    private lateinit var pickedScroll: View
    private lateinit var nameBox: EditText
    private lateinit var rights: CheckBox
    private lateinit var sendBtn: TextView
    private lateinit var status: TextView
    private lateinit var catRow: LinearLayout
    private lateinit var mineBox: LinearLayout

    private val uris = ArrayList<Uri>()
    private var category = "shiva"
    private var sending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        setContentView(scroll)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val sb = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(0, sb.top, 0, sb.bottom); insets
            }
        }
        build()
        loadMine()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun ink() = getColor(R.color.ink)
    private fun muted() = getColor(R.color.muted)

    private fun build() {
        // header
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(20), dp(12))
        }
        head.addView(TextView(this).apply {
            text = "‹"; textSize = 34f; setTextColor(ink())
            setPadding(dp(12), 0, dp(12), dp(4)); contentDescription = L.t("பின்னால்", "Back")
            setOnClickListener { finish() }
        })
        head.addView(TextView(this).apply {
            text = L.t("படம் அனுப்புங்க", "Send a wallpaper"); textSize = 26f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); setTextColor(ink())
        })
        list.addView(head)
        rule(true)

        list.addView(para(L.t(
            "உங்களிடம் உள்ள நல்ல சிவன் படத்தை எல்லோருடனும் பகிருங்க. நாங்கள் பார்த்து சரி என்றதும் எல்லோருடைய ஆப்பிலும் உங்க பெயருடன் வரும்.",
            "Share a good Shiva picture with everyone. Once we check it, it shows up in everyone's app with your name."), 17f, ink(), top = 18))

        // pick
        list.addView(TextView(this).apply {
            text = L.t("படங்களைத் தேர்வு செய்ங்க (5 வரை)", "Pick photos (up to 5)")
            textSize = 18f; setTextColor(ink()); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.card_paper); isClickable = true
            setOnClickListener { pick() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { setMargins(dp(20), dp(16), dp(20), 0) })

        picked = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), dp(10), dp(16), 0) }
        pickedScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(picked); visibility = View.GONE }
        list.addView(pickedScroll)

        // name
        list.addView(label(L.t("உங்க பெயர், ஊர்", "Your name and town")))
        nameBox = EditText(this).apply {
            setText(Prefs.uploaderName)
            hint = L.t("உதா: கார்த்திக், மதுரை", "e.g. Karthik, Madurai")
            textSize = 18f; setTextColor(ink()); setHintTextColor(muted())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine(); filters = arrayOf(android.text.InputFilter.LengthFilter(30))
            setBackgroundResource(R.drawable.tag_paper); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        list.addView(nameBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(20), dp(6), dp(20), 0) })

        // category
        list.addView(label(L.t("வகை", "Category")))
        catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), 0, dp(12), 0) }
        list.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(catRow) })
        drawCats()

        // rights
        rights = CheckBox(this).apply {
            text = L.t("இது என் சொந்த படம், அல்லது இதைப் பகிர எனக்கு உரிமை உண்டு. சினிமா போஸ்டர், மற்றவர்கள் வாட்டர்மார்க் போட்ட படம் இல்லை.",
                "This is my own photo or I have the right to share it. It isn't a movie poster or someone else's watermarked picture.")
            textSize = 15f; setTextColor(ink())
        }
        list.addView(rights, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(14), dp(16), dp(20), 0) })

        sendBtn = TextView(this).apply {
            text = L.t("அனுப்பு", "Send"); textSize = 20f; setTextColor(getColor(R.color.paper))
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.btn_vermilion); isClickable = true
            setOnClickListener { send() }
        }
        list.addView(sendBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { setMargins(dp(20), dp(16), dp(20), 0) })

        status = para("", 16f, muted(), top = 10)
        list.addView(status)

        // my uploads
        list.addView(View(this), LinearLayout.LayoutParams(1, dp(18)))
        rule(true)
        list.addView(TextView(this).apply {
            text = L.t("நான் அனுப்பியவை", "My uploads"); textSize = 22f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); setTextColor(ink())
            setPadding(dp(20), dp(14), dp(20), dp(4))
        })
        mineBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.addView(mineBox)
        list.addView(View(this), LinearLayout.LayoutParams(1, dp(32)))
    }

    private fun para(t: String, size: Float, color: Int, top: Int = 0) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color); setLineSpacing(0f, 1.25f)
        setPadding(dp(20), dp(top), dp(20), 0)
    }

    private fun label(t: String) = TextView(this).apply {
        text = t; textSize = 16f; setTextColor(muted()); typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(20), dp(18), dp(20), 0)
    }

    private fun rule(strong: Boolean = false) {
        list.addView(View(this).apply { setBackgroundColor(getColor(if (strong) R.color.ink else R.color.rule)) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (strong) dp(2) else dp(1)))
    }

    private fun drawCats() {
        catRow.removeAllViews()
        for (c in cats) {
            val on = c == category
            catRow.addView(TextView(this).apply {
                text = Remote.categoryName(c); textSize = 17f
                setTextColor(if (on) ink() else muted())
                typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setPadding(dp(10), dp(10), dp(10), dp(12))
                if (on) setBackgroundResource(R.drawable.tab_on)
                isClickable = true; setOnClickListener { category = c; drawCats() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4); marginEnd = dp(4) })
        }
    }

    // ---------- picking ----------

    private fun pick() {
        val i = if (Build.VERSION.SDK_INT >= 33) {
            Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, maxPick)
        } else {
            Intent(Intent.ACTION_GET_CONTENT).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).addCategory(Intent.CATEGORY_OPENABLE)
        }
        try { startActivityForResult(i, 5) } catch (e: Exception) {
            status.text = L.t("படம் தேர்வு செய்ய முடியலை", "Couldn't open your photos")
        }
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
        status.text = if (uris.isEmpty()) "" else L.t("${uris.size} படம் தேர்வு செய்தாச்சு", "${uris.size} picked")
        for (u in uris) {
            val f = FrameLayout(this).apply { setBackgroundResource(R.drawable.tile_frame); clipToOutline = true }
            val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            f.addView(img, FrameLayout.LayoutParams(dp(72), dp(128)))
            picked.addView(f, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            Actions.bg {
                val b = try { decode(u, 240) } catch (e: Exception) { null }
                Actions.ui { if (b != null) img.setImageBitmap(b) }
            }
        }
    }

    /** Decodes a picked photo with the long side at most maxSide, rotated the right way up. */
    private fun decode(u: Uri, maxSide: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(contentResolver, u)
            return ImageDecoder.decodeBitmap(src) { dec, info, _ ->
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

    // ---------- sending ----------

    private fun send() {
        if (sending) return
        val name = nameBox.text.toString().trim()
        when {
            uris.isEmpty() -> { status.text = L.t("முதலில் படத்தைத் தேர்வு செய்ங்க", "Pick a photo first"); return }
            name.isEmpty() -> { status.text = L.t("உங்க பெயரை எழுதுங்க", "Please write your name"); nameBox.requestFocus(); return }
            !rights.isChecked -> { status.text = L.t("மேலே உள்ள பெட்டியை டிக் செய்ங்க", "Please tick the box above"); return }
        }
        Prefs.uploaderName = name
        sending = true
        sendBtn.alpha = 0.5f
        val todo = ArrayList(uris)
        val cat = category
        Actions.bg {
            var ok = 0
            val problems = ArrayList<String>()
            todo.forEachIndexed { i, u ->
                Actions.ui { status.text = L.t("அனுப்புகிறோம் ${i + 1} / ${todo.size}...", "Sending ${i + 1} of ${todo.size}...") }
                val r = try {
                    val full = decode(u, 2560)
                    if (full.height < full.width) Remote.UploadResult(false, L.t("படுக்கை வசப் படம். நின்ற வசப் படம் வேண்டும்", "This one is landscape. Please use a tall (portrait) photo"))
                    else if (full.width < 540 || full.height < 900) Remote.UploadResult(false, L.t("படம் ரொம்ப சின்னது", "This photo is too small"))
                    else {
                        val tw = 360; val th = (full.height * 360f / full.width).roundToInt()
                        val thumb = Bitmap.createScaledBitmap(full, tw, th, true)
                        var q = 88
                        var fullBytes = jpeg(full, q)
                        while (fullBytes.size > 3_800_000 && q > 60) { q -= 10; fullBytes = jpeg(full, q) }
                        Remote.upload(fullBytes, jpeg(thumb, 80), full.width, full.height, cat, "", name)
                    }
                } catch (e: Exception) {
                    Remote.UploadResult(false, L.t("இந்தப் படத்தைப் படிக்க முடியலை", "Couldn't read this photo"))
                }
                if (r.ok) ok++ else problems.add("${i + 1}: ${r.message}")
            }
            Actions.ui {
                sending = false
                sendBtn.alpha = 1f
                val msg = StringBuilder()
                if (ok > 0) msg.append(L.t("$ok படம் அனுப்பியாச்சு. பார்த்து சரி என்றதும் ஆப்பில் வரும். நன்றி!", "$ok sent. It shows up in the app once we check it. Thank you!"))
                if (problems.isNotEmpty()) { if (msg.isNotEmpty()) msg.append("\n"); msg.append(problems.joinToString("\n")) }
                status.text = msg.toString()
                if (ok > 0) { uris.clear(); showPicked(); status.text = msg.toString(); rights.isChecked = false }
                loadMine()
            }
        }
    }

    // ---------- my uploads ----------

    private fun loadMine() {
        Actions.bg {
            val mine = Remote.mine()
            Actions.ui { if (!isFinishing) drawMine(mine) }
        }
    }

    private fun drawMine(mine: List<MyUpload>?) {
        mineBox.removeAllViews()
        if (mine == null || mine.isEmpty()) {
            mineBox.addView(para(
                if (mine == null) L.t("இன்டர்நெட் இல்லாததால் காட்ட முடியலை", "Can't show these without internet")
                else L.t("இன்னும் எதுவும் அனுப்பலை", "Nothing sent yet"), 16f, muted(), top = 6))
            return
        }
        val fmt = SimpleDateFormat("d MMM", Locale.getDefault())
        for (m in mine) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(12), dp(20), dp(12))
            }
            row.addView(TextView(this).apply {
                text = (m.title.ifBlank { Remote.categoryName(m.category) }) + "\n" + fmt.format(Date(m.createdAt))
                textSize = 16f; setTextColor(ink()); setLineSpacing(0f, 1.15f)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val (label, color) = when (m.status) {
                "live" -> L.t("ஆப்பில் வந்தாச்சு", "In the app") to R.color.leaf
                "removed" -> L.t("சேர்க்கப்படவில்லை", "Not added") to R.color.vermilion
                else -> L.t("பார்த்துக்கொண்டிருக்கோம்", "Being checked") to R.color.muted
            }
            row.addView(TextView(this).apply {
                text = label; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(getColor(color))
            })
            mineBox.addView(row)
            mineBox.addView(View(this).apply { setBackgroundColor(getColor(R.color.rule)) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(20); marginEnd = dp(20) })
        }
    }
}
