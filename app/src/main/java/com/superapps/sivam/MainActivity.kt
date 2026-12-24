package com.superapps.sivam

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** The wallpapers page: today's card, Shivaratri countdown, category tabs and a two-column grid. */
class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var header: View
    private lateinit var tabs: LinearLayout
    private val adapter = GridAdapter()

    private var filter = Catalog.ALL
    private var items: List<Wall> = emptyList()
    private var lang = true

    private var tileW = 0
    private var tileH = 0
    private var screenW = 0
    private var screenH = 0

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val loading = HashSet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        lang = Prefs.tamil
        setContentView(R.layout.activity_main)
        list = findViewById(R.id.list)
        header = layoutInflater.inflate(R.layout.header, list, false)
        tabs = header.findViewById(R.id.tabs)
        list.addHeaderView(header, null, false)
        list.adapter = adapter
        edgeToEdge()

        val dm = resources.displayMetrics
        screenW = minOf(dm.widthPixels, dm.heightPixels)
        screenH = maxOf(dm.widthPixels, dm.heightPixels)
        tileW = (screenW - dp(22) - dp(20)) / 2
        tileH = tileW * screenH / screenW

        filter = savedInstanceState?.getInt("filter") ?: Catalog.ALL

        header.findViewById<View>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        header.findViewById<View>(R.id.uploadBtn).setOnClickListener {
            startActivity(Intent(this, UploadActivity::class.java))
        }
        header.findViewById<View>(R.id.todayCard).setOnClickListener { Catalog.today(this)?.let { ViewerActivity.open(this, listOf(it), 0) } }
        header.findViewById<View>(R.id.todaySet).setOnClickListener { Catalog.today(this)?.let { Actions.askWhere(this, it) } }

        bindHeader()
        load()
        Daily.schedule(this)
        Actions.bg {
            val added = Remote.sync(this)
            Actions.ui { if (!isFinishing) { if (added != 0) { bindHeader(); load() } else if (items.isEmpty()) load() } }
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("filter", filter)
    }

    override fun onResume() {
        super.onResume()
        if (lang != Prefs.tamil) { lang = Prefs.tamil; bindHeader() }
        if (filter == Catalog.LIKED) load() else adapter.notifyDataSetChanged() // hearts may have changed
    }

    @Suppress("DEPRECATION")
    private fun edgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        list.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int; val bot: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars()); top = sb.top; bot = sb.bottom
            } else { top = insets.systemWindowInsetTop; bot = insets.systemWindowInsetBottom }
            v.setPadding(0, top, 0, bot + dp(16))
            insets
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun bindHeader() {
        header.findViewById<TextView>(R.id.appTitle).text = L.t("சிவம்", "Sivam")
        header.findViewById<TextView>(R.id.dateLine).text = Today.label()
        header.findViewById<TextView>(R.id.uploadBtn).text = L.t("அனுப்பு", "Upload")

        val cd = header.findViewById<View>(R.id.countdown)
        val days = Festival.daysLeft()
        if (days == null) cd.visibility = View.GONE else {
            cd.visibility = View.VISIBLE
            header.findViewById<TextView>(R.id.cdTitle).text = L.t("மகா சிவராத்திரி", "Maha Shivaratri")
            header.findViewById<TextView>(R.id.cdSub).text = when (days) {
                0 -> L.t("இன்று. ஓம் நமசிவாய", "Today. Om Namah Shivaya")
                1 -> L.t("நாளை", "Tomorrow")
                else -> L.t("இன்னும் $days நாள் இருக்கு", "$days days to go")
            }
            header.findViewById<TextView>(R.id.cdDays).text = if (days == 0) "ॐ" else days.toString()
        }

        val today = Catalog.today(this)
        header.findViewById<View>(R.id.todayCard).visibility = if (today == null) View.GONE else View.VISIBLE
        if (today != null) {
        header.findViewById<TextView>(R.id.todayLabel).text =
            if (Today.isMonday()) L.t("இன்றைய படம், சோமவாரம்", "Today's wallpaper, Somavaram") else L.t("இன்றைய படம்", "Today's wallpaper")
        header.findViewById<TextView>(R.id.todayName).text = Catalog.title(this, today)
        header.findViewById<TextView>(R.id.todaySub).text = L.t("இன்று எல்லோருக்கும் இதே படம்", "Everyone gets this one today")
        header.findViewById<TextView>(R.id.todaySet).text = L.t("இப்போ வை", "Set now")
        val frame = header.findViewById<View>(R.id.todayFrame)
        frame.clipToOutline = true
        thumb(header.findViewById(R.id.todayImg), today)
        }

        buildTabs()
    }

    private fun buildTabs() {
        tabs.removeAllViews()
        val cats = Catalog.usedCategories(this)
        if (filter >= 0 && filter !in cats) filter = Catalog.ALL
        val ids = intArrayOf(Catalog.ALL, Catalog.LIKED) + cats.toIntArray()
        for (f in ids) {
            val name = when (f) {
                Catalog.ALL -> L.t("எல்லாம்", "All")
                Catalog.LIKED -> L.t("பிடித்தவை", "Liked")
                else -> Remote.categoryName(Catalog.CATS[f])
            }
            val on = f == filter
            tabs.addView(TextView(this).apply {
                text = name
                textSize = 17f
                setTextColor(getColor(if (on) R.color.ink else R.color.muted))
                typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(10), dp(10), dp(12))
                if (on) setBackgroundResource(R.drawable.tab_on)
                isClickable = true
                setOnClickListener {
                    if (filter != f) { filter = f; buildTabs(); load(); list.setSelectionFromTop(1, dp(8)) }
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(4); marginEnd = dp(4)
            })
        }
    }

    private fun load() {
        items = Catalog.forFilter(this, filter)
        adapter.notifyDataSetChanged()
    }

    /** Thumbnails are drawn in the background and kept in a small memory cache. */
    private fun thumb(img: ImageView, w: Wall) {
        img.tag = w.id
        val hit = cache.get(w.id)
        if (hit != null) { img.setImageBitmap(hit); return }
        img.setImageDrawable(null)
        if (!loading.add(w.id)) return
        val tw = maxOf(tileW, 160); val th = tw * screenH / screenW
        Actions.bg {
            val b = try { Catalog.thumb(this, w, tw) } catch (e: Exception) { null }
            Actions.ui {
                loading.remove(w.id)
                if (b == null) return@ui // offline and never seen: stays a blank paper tile
                cache.put(w.id, b)
                if (isFinishing) return@ui
                // the view may have been recycled for another tile meanwhile
                if (img.tag == w.id) img.setImageBitmap(b)
                else adapter.notifyDataSetChanged()
            }
        }
    }

    private inner class GridAdapter : BaseAdapter() {
        override fun getCount() = if (items.isEmpty()) 1 else (items.size + 1) / 2
        override fun getItem(position: Int): Any? = null
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(position: Int) = if (items.isEmpty()) 1 else 0

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            if (items.isEmpty()) {
                val tv = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                    textSize = 17f; setTextColor(getColor(R.color.muted)); setLineSpacing(0f, 1.25f)
                    setPadding(dp(28), dp(40), dp(28), dp(40)); gravity = Gravity.CENTER
                }
                tv.text = if (filter == Catalog.LIKED) L.t(
                    "இன்னும் எதுவும் இல்லை. ஒரு படத்தைத் திறந்து இதயத்தைத் தொடுங்க, அது இங்கே வரும்.",
                    "Nothing here yet. Open a wallpaper and tap the heart, it will show up here.")
                else L.t(
                    "படங்கள் வந்துகொண்டிருக்கின்றன. முதல் முறை இன்டர்நெட் வேணும். உங்ககிட்ட நல்ல சிவன் படம் இருந்தா மேலே \"அனுப்பு\" தொட்டு அனுப்புங்க.",
                    "Wallpapers are on their way. The first time needs internet. Got a good Shiva picture? Tap \"Upload\" above to send it.")
                return tv
            }
            val row = convertView ?: layoutInflater.inflate(R.layout.row_two, parent, false)
            bind(row, R.id.cellA, R.id.imgA, R.id.heartA, position * 2)
            bind(row, R.id.cellB, R.id.imgB, R.id.heartB, position * 2 + 1)
            return row
        }

        private fun bind(row: View, cellId: Int, imgId: Int, heartId: Int, i: Int) {
            val cell = row.findViewById<View>(cellId)
            if (i >= items.size) { cell.visibility = View.INVISIBLE; cell.setOnClickListener(null); return }
            cell.visibility = View.VISIBLE
            cell.clipToOutline = true
            val w = items[i]
            val img = row.findViewById<ImageView>(imgId)
            if (img.layoutParams.height != tileH) { img.layoutParams.height = tileH; img.requestLayout() }
            thumb(img, w)
            row.findViewById<View>(heartId).visibility = if (Likes.has(w.id)) View.VISIBLE else View.GONE
            cell.contentDescription = Catalog.title(this@MainActivity, w)
            cell.setOnClickListener { ViewerActivity.open(this@MainActivity, items, i) }
        }
    }
}
