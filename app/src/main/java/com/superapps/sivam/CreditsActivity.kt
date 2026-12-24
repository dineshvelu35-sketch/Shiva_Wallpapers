package com.superapps.sivam

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Who made each wallpaper, and under which licence. */
class CreditsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c(R.color.bg)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), 0, dp(16), dp(4)) }
        top.addView(iconButton(R.drawable.ic_back, getString(R.string.back)) { finish() })
        top.addView(text(getString(R.string.s_credits), 20f, c(R.color.ink), true).apply { setPadding(dp(4), 0, 0, 0) }, lp(0, WRAP, 1f))
        root.addView(top)

        val photos = Remote.cached(this)
        val list = ListView(this).apply { divider = null; selector = android.graphics.drawable.ColorDrawable(0); clipToPadding = false }
        list.addHeaderView(text(getString(R.string.credits_intro), 15f, c(R.color.muted)).apply { setPadding(dp(20), dp(4), dp(20), dp(12)) }, null, false)
        list.adapter = object : BaseAdapter() {
            override fun getCount() = photos.size
            override fun getItem(position: Int) = photos[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = (convertView as? LinearLayout) ?: LinearLayout(this@CreditsActivity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(10), dp(20), dp(10))
                    val f = FrameLayout(this@CreditsActivity).apply { background = round(c(R.color.surface2), 10f); clipToOutline = true }
                    f.addView(ImageView(this@CreditsActivity).apply { scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(dp(48), dp(80)))
                    addView(f, lp(dp(48), dp(80)))
                    addView(LinearLayout(this@CreditsActivity).apply {
                        orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
                        addView(text("", 16f, c(R.color.ink), true))
                        addView(text("", 14f, c(R.color.ink)))
                        addView(text("", 13f, c(R.color.muted)))
                    }, lp(0, WRAP, 1f))
                }
                val p = photos[position]
                val w = Wall(p.id)
                Images.load(this@CreditsActivity, (row.getChildAt(0) as FrameLayout).getChildAt(0) as ImageView, w, Size.THUMB, 160)
                val words = row.getChildAt(1) as LinearLayout
                (words.getChildAt(0) as TextView).text = Catalog.title(this@CreditsActivity, w)
                (words.getChildAt(1) as TextView).text = getString(R.string.info_credit) + ": " + p.credit.ifBlank { p.byName }.ifBlank { getString(R.string.app_name) }
                (words.getChildAt(2) as TextView).text = Catalog.licenceText(this@CreditsActivity, p.licence)
                return row
            }
        }
        root.addView(list, lp(MATCH, 0, 1f))
        setContentView(root)
        edgeToEdge(root) { t, b ->
            top.setPadding(dp(6), t + dp(4), dp(16), dp(4))
            list.setPadding(0, 0, 0, b + dp(16))
        }
    }
}
