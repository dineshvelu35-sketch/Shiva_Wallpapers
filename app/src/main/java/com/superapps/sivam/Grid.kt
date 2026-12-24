package com.superapps.sivam

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Two-column grid of wallpapers for a ListView. Tapping opens the viewer on that list. */
class WallGridAdapter(
    private val a: BaseActivity,
    var walls: List<Wall>,
    private val emptyText: Int,
) : BaseAdapter() {
    private val tileW = (a.resources.displayMetrics.widthPixels - a.dp(16) * 2 - a.dp(12)) / 2
    private val tileH = (tileW * 1.72f).toInt()

    override fun getCount() = if (walls.isEmpty()) 1 else (walls.size + 1) / 2
    override fun getItem(position: Int): Any? = null
    override fun getItemId(position: Int) = position.toLong()
    override fun getViewTypeCount() = 2
    override fun getItemViewType(position: Int) = if (walls.isEmpty()) 1 else 0

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        if (walls.isEmpty()) {
            val tv = (convertView as? TextView) ?: a.text("", 16f, a.c(R.color.muted)).apply {
                gravity = Gravity.CENTER; setPadding(a.dp(28), a.dp(48), a.dp(28), a.dp(48))
            }
            tv.setText(emptyText)
            return tv
        }
        val row = (convertView as? LinearLayout) ?: LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(a.dp(16), 0, a.dp(16), a.dp(12))
            addView(tile(a, tileH), LinearLayout.LayoutParams(0, tileH, 1f))
            addView(View(a), LinearLayout.LayoutParams(a.dp(12), 1))
            addView(tile(a, tileH), LinearLayout.LayoutParams(0, tileH, 1f))
        }
        bind(row.getChildAt(0) as FrameLayout, position * 2)
        bind(row.getChildAt(2) as FrameLayout, position * 2 + 1)
        return row
    }

    private fun bind(cell: FrameLayout, i: Int) {
        if (i >= walls.size) { cell.visibility = View.INVISIBLE; cell.setOnClickListener(null); return }
        cell.visibility = View.VISIBLE
        val w = walls[i]
        Images.load(a, cell.getChildAt(0) as ImageView, w, Size.THUMB, 480)
        cell.getChildAt(1).visibility = if (Likes.has(w.id)) View.VISIBLE else View.GONE
        cell.contentDescription = Catalog.title(a, w)
        cell.setOnClickListener { ViewerActivity.open(a, walls, i) }
    }

    companion object {
        /** A rounded picture tile with a small heart for favourites. */
        fun tile(a: BaseActivity, h: Int): FrameLayout = FrameLayout(a).apply {
            background = a.round(a.c(R.color.surface2), 16f)
            clipToOutline = true
            isClickable = true; isFocusable = true
            foreground = a.ripple(null, 16f)
            addView(ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, h))
            addView(ImageView(a).apply {
                setImageResource(R.drawable.ic_heart_fill)
                imageTintList = android.content.res.ColorStateList.valueOf(col("#F2C46B"))
                setPadding(a.dp(6), a.dp(6), a.dp(6), a.dp(6))
                background = a.round(col("#0B1120", 150), 14f)
            }, FrameLayout.LayoutParams(a.dp(28), a.dp(28), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, a.dp(8), a.dp(8)) })
        }
    }
}
