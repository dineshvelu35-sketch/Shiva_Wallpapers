package com.superapps.sivam

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.ImageView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen picture you can pinch and drag. What stays on screen is the crop
 * used when the wallpaper is set. A tap and a sideways swipe (when not zoomed) go to the listener.
 */
@SuppressLint("ClickableViewAccessibility")
class ZoomImageView(c: Context) : ImageView(c) {
    var onTap: (() -> Unit)? = null
    var onSwipe: ((dir: Int) -> Unit)? = null

    private val m = Matrix()
    private var base = 1f
    private var scale = 1f
    private var bw = 0
    private var bh = 0

    private val scaler = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val next = (scale * d.scaleFactor).coerceIn(1f, 4f)
            val f = next / scale
            scale = next
            m.postScale(f, f, d.focusX, d.focusY)
            clamp(); imageMatrix = m
            return true
        }
    })

    private val gestures = GestureDetector(c, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean { onTap?.invoke(); return true }
        override fun onDoubleTap(e: MotionEvent): Boolean { reset(); return true }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            m.postTranslate(-dx, -dy); clamp(); imageMatrix = m; return true
        }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            // a fast sideways swipe moves to the next picture, unless the person is choosing a crop
            if (scale <= 1.02f && abs(vx) > 1200 && abs(vx) > abs(vy) * 1.5f && atHorizontalEdge(vx)) {
                onSwipe?.invoke(if (vx < 0) 1 else -1); return true
            }
            return false
        }
    })

    init { scaleType = ScaleType.MATRIX }

    override fun setImageBitmap(bm: Bitmap?) {
        super.setImageBitmap(bm)
        bw = bm?.width ?: 0; bh = bm?.height ?: 0
        post { reset() }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh); reset()
    }

    fun reset() {
        if (bw == 0 || width == 0) return
        base = max(width / bw.toFloat(), height / bh.toFloat()) // fill the screen, like a wallpaper
        scale = 1f
        m.reset(); m.postScale(base, base)
        m.postTranslate((width - bw * base) / 2f, (height - bh * base) / 2f)
        imageMatrix = m
    }

    private fun bounds(): RectF = RectF(0f, 0f, bw.toFloat(), bh.toFloat()).also { m.mapRect(it) }

    /** Never let the picture leave a gap at the screen edge. */
    private fun clamp() {
        val r = bounds()
        var dx = 0f; var dy = 0f
        if (r.left > 0) dx = -r.left else if (r.right < width) dx = width - r.right
        if (r.top > 0) dy = -r.top else if (r.bottom < height) dy = height - r.bottom
        m.postTranslate(dx, dy)
    }

    private fun atHorizontalEdge(vx: Float): Boolean {
        val r = bounds()
        return if (vx < 0) r.right <= width + 2 else r.left >= -2
    }

    /** The part of the picture now on screen, in the bitmap's own pixels. */
    fun visibleCrop(): Rect? {
        if (bw == 0 || width == 0) return null
        val inv = Matrix(); if (!m.invert(inv)) return null
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat()); inv.mapRect(r)
        return Rect(max(0, r.left.toInt()), max(0, r.top.toInt()), min(bw, r.right.toInt()), min(bh, r.bottom.toInt()))
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        if (!scaler.isInProgress) gestures.onTouchEvent(e)
        return true
    }
}
