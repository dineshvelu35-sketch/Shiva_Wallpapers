package com.superapps.sivam

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Every wallpaper is drawn on the phone from vector shapes. No image files ship with the app.
 * Drawing units: width is always 1000, height is 1000 * (screen height / screen width).
 * Keep the top ~35% quiet so the lock-screen clock stays readable.
 */
/** Colour from hex with optional alpha. */
fun col(hex: String, a: Int = 255): Int = (a shl 24) or (Color.parseColor(hex) and 0xFFFFFF)

object Art {
    const val STYLE_COUNT = 6
    const val CALENDAR = 0
    const val VIBHUTI = 1
    const val KAILASH = 2
    const val LINGAM = 3
    const val MALA = 4
    const val PATTERN = 5

    fun styleName(style: Int): String = when (style) {
        CALENDAR -> L.t("காலண்டர்", "Calendar")
        VIBHUTI -> L.t("திருநீறு", "Vibhuti")
        KAILASH -> L.t("கைலாயம்", "Kailash")
        LINGAM -> L.t("லிங்கம்", "Lingam")
        MALA -> L.t("ருத்ராட்சம்", "Rudraksha")
        else -> L.t("கரை", "Border")
    }

    fun render(wPx: Int, hPx: Int, style: Int, seed: Long, tamil: Boolean, showText: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = wPx / 1000f
        c.save()
        c.scale(k, k)
        val d = Draw(c, hPx / k)
        val r = Random(seed * 7919L + style)
        when (style) {
            CALENDAR -> d.calendar(r, tamil, showText)
            VIBHUTI -> d.vibhuti(r)
            KAILASH -> d.kailash(r)
            LINGAM -> d.lingam(r)
            MALA -> d.mala(r)
            else -> d.pattern(r)
        }
        c.restore()
        grain(c, wPx, hPx, if (style == VIBHUTI) 34 else 22, seed)
        return bmp
    }

    private var grainTile: Bitmap? = null

    /** Paper grain: a small noise tile repeated over the picture. */
    private fun grain(c: Canvas, w: Int, h: Int, alpha: Int, seed: Long) {
        val tile = grainTile ?: run {
            val n = 160
            val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val rr = Random(42)
            val px = IntArray(n * n) {
                val v = rr.nextInt(256)
                if (v > 150) Color.argb((v - 150) * 2, 60, 40, 20)
                else if (v < 40) Color.argb((40 - v) * 3, 255, 250, 240)
                else 0
            }
            b.setPixels(px, 0, n, 0, 0, n, n)
            grainTile = b
            b
        }
        val p = Paint()
        p.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        p.alpha = alpha * 3
        c.save()
        c.translate(-(seed % 97).toFloat(), 0f)
        c.drawRect(0f, 0f, w + 100f, h.toFloat(), p)
        c.restore()
    }

    private class Draw(val c: Canvas, val H: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun u(r: Random, a: Float, b: Float) = a + r.nextFloat() * (b - a)

        fun fill(path: Path, color: Int, dx: Float = 0f, dy: Float = 0f) {
            p.style = Paint.Style.FILL; p.color = color
            if (dx != 0f || dy != 0f) {
                c.save(); c.translate(dx, dy); c.drawPath(path, p); c.restore()
            } else c.drawPath(path, p)
        }

        fun rect(x0: Float, y0: Float, x1: Float, y1: Float, color: Int) {
            p.style = Paint.Style.FILL; p.color = color; c.drawRect(x0, y0, x1, y1, p)
        }

        fun circle(x: Float, y: Float, r: Float, color: Int) {
            p.style = Paint.Style.FILL; p.color = color; c.drawCircle(x, y, r, p)
        }

        fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int) {
            p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND
            p.color = color; c.drawLine(x0, y0, x1, y1, p)
        }

        fun text(t: String, x: Float, y: Float, size: Float, color: Int) {
            p.style = Paint.Style.FILL; p.color = color; p.textSize = size
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            p.letterSpacing = 0.06f
            c.drawText(t, x, y + size * 0.35f, p)
            p.letterSpacing = 0f
        }

        // ---------------- motifs ----------------

        fun trishul(cx: Float, top: Float, h: Float, color: Int, shadow: Int? = null) {
            val s = h / 1000f
            val path = Path()
            path.addRect(cx - 13 * s, top + 330 * s, cx + 13 * s, top + h, Path.Direction.CW)
            // centre blade
            path.moveTo(cx, top)
            path.cubicTo(cx + 40 * s, top + 70 * s, cx + 34 * s, top + 150 * s, cx + 14 * s, top + 250 * s)
            path.lineTo(cx + 14 * s, top + 340 * s); path.lineTo(cx - 14 * s, top + 340 * s)
            path.lineTo(cx - 14 * s, top + 250 * s)
            path.cubicTo(cx - 34 * s, top + 150 * s, cx - 40 * s, top + 70 * s, cx, top)
            path.close()
            for (sg in intArrayOf(1, -1)) {
                path.moveTo(cx, top + 300 * s); path.lineTo(cx, top + 345 * s)
                path.cubicTo(cx + sg * 150 * s, top + 345 * s, cx + sg * 200 * s, top + 250 * s, cx + sg * 170 * s, top + 70 * s)
                path.cubicTo(cx + sg * 160 * s, top + 190 * s, cx + sg * 120 * s, top + 300 * s, cx, top + 300 * s)
                path.close()
            }
            path.moveTo(cx - 40 * s, top + 340 * s); path.lineTo(cx + 40 * s, top + 340 * s)
            path.lineTo(cx + 30 * s, top + 372 * s); path.lineTo(cx - 30 * s, top + 372 * s); path.close()
            if (shadow != null) fill(path, shadow, 5 * s, 4 * s)
            fill(path, color)
        }

        fun damaru(cx: Float, cy: Float, w: Float, color: Int, band: Int, cord: Int? = null) {
            val hh = w * 0.62f
            val path = Path()
            for (sg in intArrayOf(-1, 1)) {
                path.moveTo(cx + sg * w / 2, cy - hh / 2)
                path.lineTo(cx + sg * w * 0.06f, cy - hh * 0.06f)
                path.lineTo(cx + sg * w * 0.06f, cy + hh * 0.06f)
                path.lineTo(cx + sg * w / 2, cy + hh / 2)
                path.quadTo(cx + sg * (w / 2 + w * 0.08f), cy, cx + sg * w / 2, cy - hh / 2)
                path.close()
            }
            fill(path, color)
            rect(cx - w * 0.07f, cy - hh * 0.09f, cx + w * 0.07f, cy + hh * 0.09f, band)
            for (sg in intArrayOf(-1, 1)) line(cx + sg * w * 0.44f, cy - hh * 0.4f, cx + sg * w * 0.44f, cy + hh * 0.4f, w * 0.03f, band)
            if (cord != null) for (sg in intArrayOf(-1, 1)) {
                val ex = cx + sg * w * 0.32f; val ey = cy + hh * 0.85f
                line(cx, cy, ex, ey, w * 0.015f, cord); circle(ex, ey, w * 0.05f, cord)
            }
        }

        fun crescent(cx: Float, cy: Float, r: Float, color: Int, tilt: Float) {
            val a = Path(); a.addCircle(cx, cy, r, Path.Direction.CW)
            val b = Path(); b.addCircle(cx + r * 0.42f * cos(tilt), cy + r * 0.42f * sin(tilt), r * 0.88f, Path.Direction.CW)
            a.op(b, Path.Op.DIFFERENCE)
            fill(a, color)
        }

        fun mountains(r: Random, base: Float, peakY: Float, color: Int, snow: Int) {
            val path = Path(); path.moveTo(0f, base)
            val pk = u(r, 380f, 620f)
            path.lineTo(0f, base - u(r, 60f, 160f))
            path.lineTo(pk - 260, peakY + 260 + u(r, -30f, 30f))
            path.lineTo(pk - 120, peakY + 120); path.lineTo(pk, peakY)
            path.lineTo(pk + 90, peakY + 90); path.lineTo(pk + 150, peakY + 70)
            path.lineTo(pk + 330, peakY + 300)
            path.lineTo(1000f, base - u(r, 80f, 200f)); path.lineTo(1000f, base); path.close()
            fill(path, color)
            val s = Path()
            s.moveTo(pk - 120, peakY + 120); s.lineTo(pk, peakY); s.lineTo(pk + 90, peakY + 90)
            s.lineTo(pk + 150, peakY + 70); s.lineTo(pk + 215, peakY + 150); s.lineTo(pk + 150, peakY + 130)
            s.lineTo(pk + 110, peakY + 175); s.lineTo(pk + 60, peakY + 140); s.lineTo(pk + 10, peakY + 195)
            s.lineTo(pk - 40, peakY + 150); s.lineTo(pk - 90, peakY + 185); s.close()
            fill(s, snow)
        }

        fun ridge(r: Random, base: Float, top: Float, color: Int, amp: Float = 60f) {
            val path = Path(); path.moveTo(0f, base); path.lineTo(0f, top + u(r, 0f, amp))
            var x = 0f
            while (x < 1000f) { x += u(r, 70f, 160f); path.lineTo(minOf(x, 1000f), top + u(r, 0f, amp)) }
            path.lineTo(1000f, base); path.close(); fill(path, color)
        }

        fun flame(cx: Float, base: Float, h: Float, outer: Int, inner: Int) {
            val a = Path(); a.moveTo(cx, base - h)
            a.cubicTo(cx + h * 0.42f, base - h * 0.45f, cx + h * 0.32f, base, cx, base)
            a.cubicTo(cx - h * 0.32f, base, cx - h * 0.42f, base - h * 0.45f, cx, base - h); fill(a, outer)
            val b = Path(); b.moveTo(cx, base - h * 0.6f)
            b.cubicTo(cx + h * 0.2f, base - h * 0.3f, cx + h * 0.15f, base, cx, base)
            b.cubicTo(cx - h * 0.15f, base, cx - h * 0.2f, base - h * 0.3f, cx, base - h * 0.6f); fill(b, inner)
        }

        fun diya(cx: Float, base: Float, w: Float, body: Int) {
            val path = Path(); path.moveTo(cx - w / 2, base - w * 0.18f)
            path.quadTo(cx, base + w * 0.28f, cx + w / 2, base - w * 0.18f)
            path.lineTo(cx + w * 0.62f, base - w * 0.26f)
            path.quadTo(cx, base - w * 0.08f, cx - w / 2, base - w * 0.18f); path.close()
            fill(path, body)
            flame(cx + w * 0.5f, base - w * 0.24f, w * 0.55f, col("#F0A63A"), col("#FFF1C9"))
        }

        fun bilva(cx: Float, cy: Float, size: Float, ang: Float, color: Int, vein: Int) {
            for (da in floatArrayOf(-0.9f, 0f, 0.9f)) {
                val a = ang + da; val len = size * (if (da == 0f) 1f else 0.8f)
                val tx = cx + sin(a) * len; val ty = cy - cos(a) * len
                val nx = cos(a) * len * 0.32f; val ny = sin(a) * len * 0.32f
                val mx = (cx + tx) / 2; val my = (cy + ty) / 2
                val path = Path(); path.moveTo(cx, cy)
                path.quadTo(mx + nx, my + ny, tx, ty); path.quadTo(mx - nx, my - ny, cx, cy); path.close()
                fill(path, color)
                line(cx, cy, tx * 0.85f + cx * 0.15f, ty * 0.85f + cy * 0.15f, size * 0.03f, vein)
            }
        }

        fun lingamShape(cx: Float, base: Float, w: Float, stone: Int, hi: Int) {
            val bw = w * 1.7f; val bh = w * 0.42f
            val path = Path()
            path.moveTo(cx - bw / 2, base - bh); path.lineTo(cx + bw / 2, base - bh)
            path.lineTo(cx + bw / 2 + w * 0.55f, base - bh * 0.95f)
            path.quadTo(cx + bw / 2 + w * 0.7f, base - bh * 0.7f, cx + bw / 2 + w * 0.5f, base - bh * 0.55f)
            path.lineTo(cx + bw / 2, base - bh * 0.55f); path.lineTo(cx + bw / 2 - w * 0.08f, base)
            path.lineTo(cx - bw / 2 + w * 0.08f, base); path.lineTo(cx - bw / 2, base - bh * 0.55f); path.close()
            fill(path, stone)
            rect(cx - bw / 2, base - bh * 0.62f, cx + bw / 2, base - bh * 0.55f, hi)
            val sh = w * 1.15f
            val q = Path(); q.moveTo(cx - w / 2, base - bh); q.lineTo(cx - w / 2, base - bh - sh + w / 2)
            q.cubicTo(cx - w / 2, base - bh - sh - w * 0.18f, cx + w / 2, base - bh - sh - w * 0.18f, cx + w / 2, base - bh - sh + w / 2)
            q.lineTo(cx + w / 2, base - bh); q.close(); fill(q, stone)
            rect(cx - w * 0.36f, base - bh - sh + w * 0.5f, cx - w * 0.3f, base - bh - w * 0.05f, hi)
            val ty = base - bh - sh * 0.62f
            for (i in 0 until 3) rect(cx - w * 0.42f, ty + i * w * 0.11f, cx + w * 0.42f, ty + i * w * 0.11f + w * 0.055f, col("#E9E4DA"))
            circle(cx, ty + w * 0.135f, w * 0.07f, col("#B3261E"))
        }

        fun rudraksha(cx: Float, cy: Float, rad: Float, r: Random) {
            circle(cx, cy, rad, col("#7A3E22"))
            val a0 = u(r, 0f, 6.28f)
            for (i in 0 until 5) {
                val a = a0 + i * 2 * PI.toFloat() / 5
                line(cx + cos(a) * rad * 0.25f, cy + sin(a) * rad * 0.25f, cx + cos(a) * rad * 0.92f, cy + sin(a) * rad * 0.92f, rad * 0.12f, col("#4A2412"))
            }
            circle(cx - rad * 0.3f, cy - rad * 0.3f, rad * 0.18f, Color.argb(40, 255, 255, 255))
        }

        fun halftone(y0: Float, y1: Float, color: Int) {
            val step = 22f; val maxR = 8f
            var y = y0; var row = 0
            while (y < y1) {
                val rad = maxR * ((y - y0) / (y1 - y0))
                var x = if (row % 2 == 1) step / 2 else 0f
                while (x < 1000f + step) { if (rad > 0.6f) circle(x, y, rad, color); x += step }
                y += step * 0.866f; row++
            }
        }

        // ---------------- styles ----------------

        /** Sivakasi calendar print: flat ink, halftone sky, printed border, name strip at the bottom. */
        fun calendar(r: Random, tamil: Boolean, showText: Boolean) {
            val pals = arrayOf(
                arrayOf("#C8341E", "#E9A23B", "#2B1D14", "#F3E3C3", "#1E6F7A"),
                arrayOf("#B8326A", "#F0B23E", "#24161C", "#F6E6CF", "#2C5E8C"),
                arrayOf("#1E6F7A", "#E9A23B", "#122126", "#F3E3C3", "#C8341E"),
            )
            val pal = pals[r.nextInt(pals.size)]
            val bg = col(pal[0]); val acc = col(pal[1]); val ink = col(pal[2]); val paper = col(pal[3]); val alt = col(pal[4])
            rect(0f, 0f, 1000f, H, paper)
            rect(40f, 40f, 960f, H - 40f, bg)
            halftone(40f, H * 0.42f, (acc and 0xFFFFFF) or (120 shl 24))
            crescent(500f, H * 0.30f, 70f, paper, -2.4f)
            mountains(r, H * 0.80f, H * 0.40f, alt, paper)
            ridge(r, H - 40f, H * 0.70f, ink)
            trishul(500f, H * 0.36f, H * 0.50f, ink, acc)
            damaru(500f, H * 0.36f + H * 0.50f * 0.47f, 150f, acc, bg, paper)
            val b = 58f; val bw = 8f
            rect(b, b, 1000f - b, b + bw, acc); rect(b, H - b - bw, 1000f - b, H - b, acc)
            rect(b, b, b + bw, H - b, acc); rect(1000f - b - bw, b, 1000f - b, H - b, acc)
            if (showText) {
                rect(40f, H - 190f, 960f, H - 40f, paper)
                text(if (tamil) "ஓம் நமசிவாய" else "OM NAMAH SHIVAYA", 500f, H - 115f, if (tamil) 58f else 46f, bg)
            }
        }

        /** Three lines of holy ash with a kumkum dot. */
        fun vibhuti(r: Random) {
            val dark = r.nextBoolean()
            rect(0f, 0f, 1000f, H, col(if (dark) "#2A2622" else "#E6C79C"))
            val cy = H * 0.56f; val bw = 110f; val gap = 58f
            for (i in 0 until 3) {
                val y = cy - (bw * 1.5f + gap) + i * (bw + gap)
                val path = Path()
                val x0 = 120f + u(r, -20f, 20f); val x1 = 880f + u(r, -20f, 20f)
                path.moveTo(x0, y + bw * 0.5f)
                var x = x0
                while (x < x1) { x += u(r, 25f, 50f); path.lineTo(minOf(x, x1), y + u(r, -8f, 8f)) }
                path.quadTo(x1 + 40f, y + bw / 2, x1, y + bw)
                while (x > x0) { x -= u(r, 25f, 50f); path.lineTo(maxOf(x, x0), y + bw + u(r, -8f, 8f)) }
                path.quadTo(x0 - 40f, y + bw / 2, x0, y + bw * 0.5f); path.close()
                fill(path, col("#ECE7DE"))
            }
            circle(500f, cy, 46f, col("#B3261E"))
            circle(500f, cy, 21f, col("#8E1B15"))
        }

        /** Kailash at night: flat colour bands, moon, a single lamp. */
        fun kailash(r: Random) {
            val skies = arrayOf("#1C2640", "#22304F", "#162033")
            rect(0f, 0f, 1000f, H, col(skies[r.nextInt(3)]))
            rect(0f, H * 0.40f, 1000f, H, col("#26365A"))
            crescent(u(r, 250f, 750f), H * 0.18f, 52f, col("#F2E6C8"), u(r, -3f, -2f))
            mountains(r, H * 0.82f, H * 0.42f, col("#3B4F7A"), col("#DCE3EE"))
            ridge(r, H, H * 0.70f, col("#18223A"), 90f)
            ridge(r, H, H * 0.80f, col("#0F1628"), 70f)
            diya(500f, H * 0.90f, 90f, col("#8A5A2B"))
        }

        /** Temple sanctum: arched niche, lingam with vibhuti, bilva leaves, two lamps. */
        fun lingam(r: Random) {
            rect(0f, 0f, 1000f, H, col("#2B2723"))
            val a = Path(); a.moveTo(120f, H * 0.94f); a.lineTo(120f, H * 0.40f)
            a.cubicTo(120f, H * 0.22f, 880f, H * 0.22f, 880f, H * 0.40f); a.lineTo(880f, H * 0.94f); a.close()
            fill(a, col("#4A3423"))
            val b = Path(); b.moveTo(150f, H * 0.94f); b.lineTo(150f, H * 0.41f)
            b.cubicTo(150f, H * 0.25f, 850f, H * 0.25f, 850f, H * 0.41f); b.lineTo(850f, H * 0.94f); b.close()
            fill(b, col("#3A2A1D"))
            rect(0f, H * 0.94f, 1000f, H, col("#1A1714"))
            lingamShape(500f, H * 0.86f, 290f, col("#141212"), col("#4A423C"))
            for (i in 0 until 6) bilva(290f + i * 84f + u(r, -10f, 10f), H * 0.86f - u(r, -6f, 14f), 62f, u(r, -0.6f, 0.6f), col("#5E7F36"), col("#2F4419"))
            diya(210f, H * 0.91f, 110f, col("#9A6A33"))
            diya(790f, H * 0.91f, 110f, col("#9A6A33"))
            for (i in 0 until 9) {
                val x = 200f + i * 75f
                circle(x, H * 0.30f + sin(i / 8f * PI.toFloat()) * 70f, 14f, col(if (i % 2 == 1) "#E2A527" else "#E86A1E"))
            }
        }

        /** A 36-bead rudraksha mala around a trishul. */
        fun mala(r: Random) {
            val bgs = arrayOf("#E8D9BE", "#D9C7A3", "#1F2A44")
            val bg = bgs[r.nextInt(3)]; val dark = bg == "#1F2A44"
            rect(0f, 0f, 1000f, H, col(bg))
            val cx = 500f; val cy = H * 0.58f; val rad = 330f; val n = 36
            for (i in 0 until n) {
                val a = (-PI / 2 + i * 2 * PI / n).toFloat()
                rudraksha(cx + rad * cos(a), cy + rad * 1.15f * sin(a), 30f, r)
            }
            rudraksha(cx, cy + rad * 1.15f + 50f, 38f, r)
            for (k in -3..3) line(cx, cy + rad * 1.15f + 80f, cx + k * 8f, cy + rad * 1.15f + 200f, 4f, col("#C8341E"))
            trishul(cx, cy - 210f, 420f, col(if (dark) "#E9E4DA" else "#2B1D14"))
        }

        /** Temple-cloth repeat of tridents with a woven border band and a damaru. */
        fun pattern(r: Random) {
            val pairs = arrayOf(arrayOf("#7A1F1F", "#E2A527"), arrayOf("#1E4D3A", "#E9D7A8"), arrayOf("#2A1E3A", "#E08A3C"))
            val pr = pairs[r.nextInt(3)]
            val bg = col(pr[0]); val fg = col(pr[1])
            rect(0f, 0f, 1000f, H, bg)
            val step = 170f; var row = 0; var y = -60f
            val soft = (fg and 0xFFFFFF) or (170 shl 24)
            while (y < H + 100f) {
                var x = if (row % 2 == 1) step / 2 else 0f
                while (x < 1100f) { trishul(x, y, 150f, soft); x += step }
                y += step; row++
            }
            rect(0f, H * 0.50f, 1000f, H * 0.70f, bg)
            rect(0f, H * 0.50f, 1000f, H * 0.505f, fg); rect(0f, H * 0.695f, 1000f, H * 0.70f, fg)
            for (i in 0 until 14) {
                val x = i * 75f + 37f
                val t1 = Path(); t1.moveTo(x - 20, H * 0.515f); t1.lineTo(x + 20, H * 0.515f); t1.lineTo(x, H * 0.53f); t1.close(); fill(t1, fg)
                val t2 = Path(); t2.moveTo(x - 20, H * 0.685f); t2.lineTo(x + 20, H * 0.685f); t2.lineTo(x, H * 0.67f); t2.close(); fill(t2, fg)
            }
            damaru(500f, H * 0.60f, 220f, fg, bg)
        }
    }
}
