package com.superapps.sivam

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Home, Categories, Favourites and Settings, with a bottom bar. */
class MainActivity : BaseActivity() {
    private lateinit var pages: Array<View>
    private lateinit var navItems: List<LinearLayout>
    private lateinit var title: TextView
    private lateinit var menuBtn: View
    private lateinit var homeBox: LinearLayout
    private lateinit var catBox: LinearLayout
    private lateinit var setBox: LinearLayout
    private lateinit var favAdapter: WallGridAdapter
    private var tab = 0
    private lateinit var drawer: LinearLayout
    private lateinit var scrim: View
    private var drawerOpen = false
    private var backCb: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = savedInstanceState?.getInt("tab") ?: 0

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c(R.color.bg)) }

        // top bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), dp(4))
        }
        menuBtn = iconButton(R.drawable.ic_menu, getString(R.string.menu)) { openMenu() }
        title = text(getString(R.string.app_name), 22f, c(R.color.gold), true).apply { setPadding(dp(4), 0, 0, 0) }
        val themeBtn = iconButton(if (Look.isDark(this)) R.drawable.ic_moon else R.drawable.ic_sun, getString(R.string.theme_toggle)) {
            Prefs.theme = if (Look.isDark(this)) 1 else 2
            recreate()
        }
        val uploadBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(14), 0)
            background = ripple(round(c(R.color.surface), 20f, c(R.color.gold)), 20f)
            isClickable = true; isFocusable = true; contentDescription = getString(R.string.s_upload)
            addView(icon(R.drawable.ic_upload, c(R.color.gold), 18))
            addView(text(getString(R.string.upload), 14f, c(R.color.gold), true).apply { setPadding(dp(6), 0, 0, 0) })
            setOnClickListener { startActivity(Intent(this@MainActivity, UploadActivity::class.java)) }
        }
        top.addView(menuBtn); top.addView(title, lp(0, WRAP, 1f))
        top.addView(uploadBtn, lp(WRAP, dp(40)).apply { marginEnd = dp(2) })
        top.addView(themeBtn)
        root.addView(top, lp(MATCH, WRAP))

        // pages
        val frame = FrameLayout(this)
        homeBox = column(); catBox = column(); setBox = column()
        val favList = ListView(this).apply {
            divider = null; selector = android.graphics.drawable.ColorDrawable(0); clipToPadding = false
            setPadding(0, dp(8), 0, dp(16))
        }
        favAdapter = WallGridAdapter(this, emptyList(), R.string.empty_fav)
        favList.adapter = favAdapter
        pages = arrayOf(scroll(homeBox), scroll(catBox), favList, scroll(setBox))
        for (p in pages) frame.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(frame, lp(MATCH, 0, 1f))

        // bottom bar
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(c(R.color.nav))
            elevation = dpf(8f)
        }
        val tabs = listOf(
            R.drawable.ic_home to R.string.tab_home, R.drawable.ic_grid to R.string.tab_categories,
            R.drawable.ic_heart to R.string.tab_favourites, R.drawable.ic_settings to R.string.tab_settings,
        )
        navItems = tabs.mapIndexed { i, (ic, label) ->
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(8)); isClickable = true; isFocusable = true
                background = ripple(null, 20f)
                addView(icon(ic, c(R.color.muted), 24))
                addView(text(getString(label), 12f, c(R.color.muted)).apply { gravity = Gravity.CENTER; setPadding(0, dp(2), 0, 0) })
                setOnClickListener { show(i) }
                nav.addView(this, lp(0, WRAP, 1f))
            }
        }
        root.addView(nav, lp(MATCH, WRAP))
        val outer = FrameLayout(this)
        outer.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        scrim = View(this).apply {
            setBackgroundColor(0x73000000); alpha = 0f; visibility = View.GONE
            isClickable = true; contentDescription = getString(R.string.close); setOnClickListener { closeDrawer() }
        }
        outer.addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
        drawer = buildDrawer()
        val dw = minOf(dp(312), (resources.displayMetrics.widthPixels * 0.84f).toInt())
        outer.addView(drawer, FrameLayout.LayoutParams(dw, MATCH))
        drawer.translationX = -dw.toFloat() - dp(24); drawer.visibility = View.INVISIBLE
        setContentView(outer)
        edgeToEdge(outer) { t, b ->
            top.setPadding(dp(6), t + dp(4), dp(6), dp(4))
            nav.setPadding(0, 0, 0, b)
            drawer.setPadding(0, t + dp(20), 0, b + dp(12))
        }

        buildHome(); buildCategories(); buildSettings(); refreshFavs()
        show(tab)
        Daily.schedule(this)
        Actions.bg {
            val added = Remote.sync(this)
            Actions.ui { if (!isFinishing && (added != -1)) { buildHome(); buildCategories(); refreshFavs() } }
        }
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }

    override fun onResume() {
        super.onResume()
        if (::favAdapter.isInitialized) refreshFavs()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Actions.onPermission(this, requestCode, grantResults)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(24)) }
    private fun scroll(v: View) = ScrollView(this).apply { isFillViewport = true; addView(v) }

    private fun show(i: Int) {
        tab = i
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
        navItems.forEachIndexed { k, item ->
            val on = k == i
            (item.getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(c(if (on) R.color.gold else R.color.muted))
            (item.getChildAt(1) as TextView).apply {
                setTextColor(c(if (on) R.color.gold else R.color.muted))
                typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            item.isSelected = on
        }
        title.text = getString(if (i == 0) R.string.app_name else arrayOf(R.string.app_name, R.string.tab_categories, R.string.tab_favourites, R.string.tab_settings)[i])
        title.setTextColor(c(if (i == 0) R.color.gold else R.color.ink))
    }

    private fun openMenu() = openDrawer()

    // ---------------- Side drawer ----------------

    private fun buildDrawer(): LinearLayout {
        val d = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true
            background = GradientDrawable().apply {
                setColor(c(R.color.surface))
                val r = dpf(26f); cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
            }
            elevation = dpf(16f)
        }
        // header: the logo, the name and today's date
        val head = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), 0, dp(22), dp(18)) }
        head.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_bg); scaleType = ImageView.ScaleType.CENTER_CROP
            background = round(c(R.color.logo_bg), 18f); clipToOutline = true
            contentDescription = getString(R.string.app_name)
        }, lp(dp(72), dp(72)))
        head.addView(text(getString(R.string.app_name), 24f, c(R.color.gold), true).apply { setPadding(0, dp(12), 0, 0) })
        head.addView(text(getString(R.string.mantra), 15f, c(R.color.ink)))
        head.addView(text(Today.label(this), 13f, c(R.color.muted)).apply { setPadding(0, dp(2), 0, 0) })
        d.addView(head)
        d.addView(goldButton(getString(R.string.s_upload)) { closeDrawer(); startActivity(Intent(this, UploadActivity::class.java)) }.apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_upload, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(c(R.color.on_gold)); compoundDrawablePadding = dp(8)
        }, lp(MATCH, dp(50)).apply { setMargins(dp(18), 0, dp(18), dp(10)) })
        d.addView(View(this).apply { setBackgroundColor(c(R.color.line)) }, lp(MATCH, dp(1)).apply { setMargins(0, dp(6), 0, dp(6)) })

        fun row(ic: Int, label: Int, onClick: () -> Unit) {
            d.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(22), 0, dp(16), 0); minimumHeight = dp(54)
                background = ripple(null, 0f); isClickable = true; isFocusable = true
                addView(icon(ic, c(R.color.gold), 22))
                addView(text(getString(label), 16f, c(R.color.ink)).apply { setPadding(dp(18), 0, 0, 0) })
                setOnClickListener { closeDrawer(); onClick() }
            }, lp(MATCH, WRAP))
        }
        row(R.drawable.ic_home, R.string.tab_home) { show(0) }
        row(R.drawable.ic_grid, R.string.tab_categories) { show(1) }
        row(R.drawable.ic_heart, R.string.tab_favourites) { show(2) }
        row(R.drawable.ic_upload, R.string.u_mine) { startActivity(Intent(this, UploadActivity::class.java).putExtra("mine", true)) }
        row(R.drawable.ic_credit, R.string.s_credits) { startActivity(Intent(this, CreditsActivity::class.java)) }
        row(R.drawable.ic_refer, R.string.s_refer) { Walls.shareApp(this) }
        row(R.drawable.ic_apps, R.string.s_more) { Walls.moreApps(this) }
        row(R.drawable.ic_settings, R.string.tab_settings) { show(3) }
        d.addView(View(this), lp(1, 0, 1f))
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        d.addView(text("${getString(R.string.app_name)} $ver", 13f, c(R.color.muted)).apply { setPadding(dp(22), dp(8), dp(22), 0) })
        return d
    }

    private fun openDrawer() {
        if (drawerOpen) return
        drawerOpen = true
        drawer.visibility = View.VISIBLE; scrim.visibility = View.VISIBLE
        drawer.animate().translationX(0f).setDuration(220).start()
        scrim.animate().alpha(1f).setDuration(220).start()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val cb = android.window.OnBackInvokedCallback { closeDrawer() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
            backCb = cb
        }
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        drawer.animate().translationX(-drawer.width.toFloat() - dp(24)).setDuration(200).withEndAction { drawer.visibility = View.INVISIBLE }.start()
        scrim.animate().alpha(0f).setDuration(200).withEndAction { scrim.visibility = View.GONE }.start()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            (backCb as? android.window.OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
            backCb = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawerOpen) closeDrawer() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ---------------- Home ----------------

    private fun sectionHead(label: Int, onSeeAll: (() -> Unit)?): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(22), dp(8), dp(10))
        addView(text(getString(label), 18f, c(R.color.ink), true), lp(0, WRAP, 1f))
        if (onSeeAll != null) addView(text(getString(R.string.see_all), 15f, c(R.color.gold), true).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = ripple(null, 16f)
            isClickable = true; setOnClickListener { onSeeAll() }
        })
    }

    private fun buildHome() {
        homeBox.removeAllViews()
        homeBox.addView(text(getString(R.string.mantra), 15f, c(R.color.gold)).apply { setPadding(dp(16), 0, dp(16), dp(12)) })
        val all = Catalog.all(this)
        if (!Remote.online && all.isNotEmpty())
            homeBox.addView(text(getString(R.string.offline), 14f, c(R.color.muted)).apply { setPadding(dp(16), 0, dp(16), dp(10)) })

        // daily wallpaper
        Catalog.today(this)?.let { w ->
            val h = dp(220)
            val hero = FrameLayout(this).apply {
                background = round(c(R.color.surface2), 20f); clipToOutline = true
                isClickable = true; foreground = ripple(null, 20f)
                setOnClickListener { ViewerActivity.open(this@MainActivity, listOf(w), 0) }
            }
            val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; contentDescription = getString(R.string.daily_wallpaper) }
            hero.addView(img, FrameLayout.LayoutParams(MATCH, h))
            Images.load(this, img, w, Size.HD, resources.displayMetrics.widthPixels)
            val shade = View(this).apply {
                // keeps the white words readable on any picture
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, 0xCC000000.toInt()))
            }
            hero.addView(shade, FrameLayout.LayoutParams(MATCH, dp(120), Gravity.BOTTOM))
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), 0, dp(12), dp(14))
                val words = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(getString(R.string.daily_wallpaper), 17f, 0xFFFFFFFF.toInt(), true))
                    addView(text(getString(R.string.daily_sub), 13f, 0xDDFFFFFF.toInt()))
                }
                addView(words, lp(0, WRAP, 1f))
                addView(goldButton(getString(R.string.set_now)) { Actions.askWhere(this@MainActivity, w) }, lp(WRAP, dp(44)))
            }
            hero.addView(bar, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            homeBox.addView(hero, lp(MATCH, h).apply { setMargins(dp(16), 0, dp(16), 0) })
        }

        // next special day
        Catalog.nextEvent(this)?.let { ev ->
            val days = (ev.day - Today.epochDay()).toInt()
            if (days <= 10) {
                val name = getString(Catalog.cat(ev.type).name)
                val line = when (days) {
                    0 -> getString(R.string.event_today, name)
                    1 -> getString(R.string.event_tomorrow, name)
                    else -> getString(R.string.event_in_days, name, days)
                }
                val has = Catalog.count(this, ev.type) > 0
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(10), dp(12))
                    background = ripple(round(c(R.color.surface), 16f, c(R.color.line)), 16f)
                    addView(icon(R.drawable.ic_bell, c(R.color.gold), 26))
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0)
                        addView(text(line, 16f, c(R.color.ink), true))
                        if (has) addView(text(getString(R.string.event_open), 13f, c(R.color.muted)))
                    }, lp(0, WRAP, 1f))
                    if (has) {
                        addView(icon(R.drawable.ic_chevron, c(R.color.muted), 20))
                        isClickable = true
                        setOnClickListener { GridActivity.open(this@MainActivity, ev.type) }
                    }
                }
                homeBox.addView(card, lp(MATCH, WRAP).apply { setMargins(dp(16), dp(14), dp(16), 0) })
            }
        }

        if (all.isEmpty()) {
            homeBox.addView(text(getString(R.string.empty_all), 16f, c(R.color.muted)).apply {
                gravity = Gravity.CENTER; setPadding(dp(28), dp(48), dp(28), dp(16))
            })
            homeBox.addView(goldButton(getString(R.string.s_upload)) { startActivity(Intent(this, UploadActivity::class.java)) },
                lp(WRAP, dp(48)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            return
        }

        // collections
        val cats = Catalog.CATS.filter { Catalog.count(this, it.key) > 0 }
        if (cats.isNotEmpty()) {
            homeBox.addView(sectionHead(R.string.explore) { show(1) })
            val tileH = dp(200)
            cats.take(6).chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), 0, dp(16), dp(14)) }
                pair.forEachIndexed { k, cat ->
                    if (k == 1) row.addView(View(this), lp(dp(12), 1))
                    val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    val t = WallGridAdapter.tile(this, tileH)
                    t.getChildAt(1).visibility = View.GONE
                    Catalog.cover(this, cat.key)?.let { Images.load(this, t.getChildAt(0) as ImageView, it, Size.THUMB, 480) }
                    t.contentDescription = getString(cat.name)
                    t.setOnClickListener { GridActivity.open(this, cat.key) }
                    cell.addView(t, lp(MATCH, tileH))
                    cell.addView(text(getString(cat.name), 14f, c(R.color.ink), true).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) }, lp(MATCH, WRAP))
                    row.addView(cell, lp(0, WRAP, 1f))
                }
                if (pair.size == 1) { row.addView(View(this), lp(dp(12), 1)); row.addView(View(this), lp(0, 1, 1f)) }
                homeBox.addView(row)
            }
        }

        // latest
        homeBox.addView(sectionHead(R.string.latest) { GridActivity.open(this, "") })
        val tileW = (resources.displayMetrics.widthPixels - dp(44)) / 2
        val tileH = (tileW * 1.72f).toInt()
        all.take(6).chunked(2).forEachIndexed { r, pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(16), 0, dp(16), dp(12)) }
            pair.forEachIndexed { k, w ->
                if (k == 1) row.addView(View(this), lp(dp(12), 1))
                val t = WallGridAdapter.tile(this, tileH)
                t.getChildAt(1).visibility = if (Likes.has(w.id)) View.VISIBLE else View.GONE
                Images.load(this, t.getChildAt(0) as ImageView, w, Size.THUMB, 480)
                t.contentDescription = Catalog.title(this, w)
                t.setOnClickListener { ViewerActivity.open(this, all, r * 2 + k) }
                row.addView(t, lp(0, tileH, 1f))
            }
            if (pair.size == 1) { row.addView(View(this), lp(dp(12), 1)); row.addView(View(this), lp(0, 1, 1f)) }
            homeBox.addView(row)
        }
    }

    // ---------------- Categories ----------------

    private fun buildCategories() {
        catBox.removeAllViews()
        for (cat in Catalog.CATS) {
            val n = Catalog.count(this, cat.key)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(12), dp(10)); background = ripple(null, 0f)
                isClickable = true; setOnClickListener { GridActivity.open(this@MainActivity, cat.key) }
            }
            val th = WallGridAdapter.tile(this, dp(72))
            th.getChildAt(1).visibility = View.GONE; th.isClickable = false; th.foreground = null
            Catalog.cover(this, cat.key)?.let { Images.load(this, th.getChildAt(0) as ImageView, it, Size.THUMB, 240) }
            row.addView(th, lp(dp(54), dp(72)))
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
                addView(text(getString(cat.name), 17f, c(R.color.ink), true))
                addView(text(if (n > 0) getString(R.string.count_walls, n) else getString(R.string.empty_cat), 14f, c(R.color.muted)))
            }, lp(0, WRAP, 1f))
            row.addView(icon(R.drawable.ic_chevron, c(R.color.muted), 20))
            catBox.addView(row)
            catBox.addView(View(this).apply { setBackgroundColor(c(R.color.line)) }, lp(MATCH, dp(1)).apply { marginStart = dp(84) })
        }
    }

    private fun refreshFavs() {
        favAdapter.walls = Catalog.liked(this)
        favAdapter.notifyDataSetChanged()
    }

    // ---------------- Settings ----------------

    private fun setRow(ic: Int, label: String, value: String?, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(12), dp(14)); minimumHeight = dp(60)
            background = ripple(null, 0f); isClickable = true; setOnClickListener { onClick() }
        }
        row.addView(icon(ic, c(R.color.gold), 24))
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, 0, 0)
            addView(text(label, 17f, c(R.color.ink)))
            if (value != null) addView(text(value, 14f, c(R.color.muted)))
        }, lp(0, WRAP, 1f))
        row.addView(icon(R.drawable.ic_chevron, c(R.color.muted), 18))
        setBox.addView(row)
    }

    private fun setToggle(ic: Int, label: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
        val sw = Switch(this).apply { isChecked = on }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(12), dp(14)); minimumHeight = dp(60)
            background = ripple(null, 0f); isClickable = true; setOnClickListener { sw.toggle() }
        }
        sw.setOnCheckedChangeListener { _, v -> onChange(v) }
        row.addView(icon(ic, c(R.color.gold), 24))
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, 0, 0)
            addView(text(label, 17f, c(R.color.ink)))
            if (sub != null) addView(text(sub, 14f, c(R.color.muted)))
        }, lp(0, WRAP, 1f))
        row.addView(sw)
        setBox.addView(row)
    }

    private fun setHead(res: Int) {
        setBox.addView(text(getString(res), 14f, c(R.color.gold), true).apply { setPadding(dp(16), dp(20), dp(16), dp(4)) })
    }

    private fun buildSettings() {
        setBox.removeAllViews()
        setHead(R.string.s_language)
        val langIdx = Look.LANGS.indexOf(Look.lang(this))
        setRow(R.drawable.ic_globe, getString(R.string.s_language), Look.LANG_NAMES[maxOf(0, langIdx)]) {
            val sh = Sheet(this).title(getString(R.string.s_language))
            Look.LANG_NAMES.forEachIndexed { i, n -> sh.item(R.drawable.ic_globe, n, i == langIdx) { Prefs.lang = Look.LANGS[i]; Daily.schedule(this); recreate() } }
            sh.show()
        }
        val themes = arrayOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark))
        setRow(R.drawable.ic_palette, getString(R.string.s_theme), themes[Prefs.theme]) {
            val sh = Sheet(this).title(getString(R.string.s_theme))
            val ics = intArrayOf(R.drawable.ic_palette, R.drawable.ic_sun, R.drawable.ic_moon)
            themes.forEachIndexed { i, n -> sh.item(ics[i], n, i == Prefs.theme) { Prefs.theme = i; recreate() } }
            sh.show()
        }

        setHead(R.string.s_daily)
        val autos = arrayOf(getString(R.string.s_auto_off), getString(R.string.home_screen), getString(R.string.lock_screen), getString(R.string.both))
        setRow(R.drawable.ic_set, getString(R.string.s_auto), autos[Prefs.autoSet]) {
            if (!Walls.canSet(this)) { toast(R.string.not_supported); return@setRow }
            val sh = Sheet(this).title(getString(R.string.s_auto))
            val ics = intArrayOf(R.drawable.ic_close, R.drawable.ic_home, R.drawable.ic_lock, R.drawable.ic_both)
            autos.forEachIndexed { i, n -> sh.item(ics[i], n, i == Prefs.autoSet) { Prefs.autoSet = i; Daily.schedule(this); buildSettings() } }
            sh.show()
        }
        setToggle(R.drawable.ic_bell, getString(R.string.s_notif), getString(R.string.s_notif_sub), Prefs.remind) {
            Prefs.remind = it; if (it) Actions.askNotif(this); Daily.schedule(this)
        }
        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, java.util.Locale.forLanguageTag(Look.lang(this)))
            .format(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, Prefs.hour); set(java.util.Calendar.MINUTE, Prefs.minute) }.time)
        setRow(R.drawable.ic_clock, getString(R.string.s_time), time) {
            TimePickerDialog(this, { _, h, m -> Prefs.hour = h; Prefs.minute = m; Daily.schedule(this); buildSettings() },
                Prefs.hour, Prefs.minute, android.text.format.DateFormat.is24HourFormat(this)).show()
        }

        setHead(R.string.download)
        val qs = arrayOf(getString(R.string.s_quality_ask), getString(R.string.q_hd), getString(R.string.q_fhd), getString(R.string.q_4k))
        setRow(R.drawable.ic_quality, getString(R.string.s_quality), qs[Prefs.quality]) {
            val sh = Sheet(this).title(getString(R.string.s_quality))
            qs.forEachIndexed { i, n -> sh.item(R.drawable.ic_quality, n, i == Prefs.quality) { Prefs.quality = i; buildSettings() } }
            sh.show()
        }
        setToggle(R.drawable.ic_bell, getString(R.string.s_sound), null, Prefs.sound) { Prefs.sound = it }
        setRow(R.drawable.ic_upload, getString(R.string.s_upload), getString(R.string.s_upload_sub)) { startActivity(Intent(this, UploadActivity::class.java)) }
        setRow(R.drawable.ic_credit, getString(R.string.s_credits), null) { startActivity(Intent(this, CreditsActivity::class.java)) }
        setRow(R.drawable.ic_refer, getString(R.string.s_refer), getString(R.string.s_refer_sub)) { Walls.shareApp(this) }
        setRow(R.drawable.ic_apps, getString(R.string.s_more), getString(R.string.s_more_sub)) { Walls.moreApps(this) }

        setBox.addView(text(getString(R.string.s_privacy), 14f, c(R.color.muted)).apply { setPadding(dp(16), dp(20), dp(16), dp(4)) })
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        setBox.addView(text("${getString(R.string.app_name)} $ver", 13f, c(R.color.muted)).apply { setPadding(dp(16), dp(4), dp(16), dp(16)) })
    }
}
