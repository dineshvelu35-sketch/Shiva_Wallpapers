package com.superapps.sivam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ListView

/** All wallpapers, or one category, in a two-column grid. */
class GridActivity : BaseActivity() {
    companion object {
        /** key "" = all wallpapers */
        fun open(c: Context, key: String) {
            c.startActivity(Intent(c, GridActivity::class.java).putExtra("cat", key))
        }
    }

    private lateinit var adapter: WallGridAdapter
    private var key = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        key = intent.getStringExtra("cat") ?: ""
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c(R.color.bg)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), 0, dp(16), dp(6)) }
        top.addView(iconButton(R.drawable.ic_back, getString(R.string.back)) { finish() })
        val name = if (key.isEmpty()) getString(R.string.all_walls) else getString(Catalog.cat(key).name)
        top.addView(text(name, 22f, c(R.color.ink), true).apply { setPadding(dp(4), 0, 0, 0) }, lp(0, WRAP, 1f))
        root.addView(top, lp(MATCH, WRAP))
        val list = ListView(this).apply {
            divider = null; selector = android.graphics.drawable.ColorDrawable(0); clipToPadding = false
        }
        adapter = WallGridAdapter(this, walls(), if (key.isEmpty()) R.string.empty_all else R.string.empty_cat)
        list.adapter = adapter
        root.addView(list, lp(MATCH, 0, 1f))
        setContentView(root)
        edgeToEdge(root) { t, b ->
            top.setPadding(dp(6), t + dp(4), dp(16), dp(6))
            list.setPadding(0, dp(4), 0, b + dp(16))
        }
    }

    private fun walls() = if (key.isEmpty()) Catalog.all(this) else Catalog.byCategory(this, key)

    override fun onResume() {
        super.onResume()
        adapter.walls = walls(); adapter.notifyDataSetChanged()
    }
}
