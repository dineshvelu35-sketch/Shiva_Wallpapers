package com.superapps.sivam

import android.content.Context
import android.graphics.Bitmap
import java.util.Collections

/**
 * One wallpaper. Drawn ones are a style plus a seed (everything else comes from those two numbers).
 * Uploaded ones carry the photo id from the admin page.
 */
data class Wall(val style: Int, val seed: Long, val photo: String? = null) {
    val id: String get() = if (photo != null) "p:$photo" else "$style:$seed"

    companion object {
        fun photo(id: String) = Wall(0, 0L, id)

        fun parse(s: String): Wall? {
            if (s.startsWith("p:")) return s.substring(2).takeIf { it.matches(Regex("[a-z0-9]{6,32}")) }?.let { photo(it) }
            val p = s.split(":")
            if (p.size != 2) return null
            val st = p[0].toIntOrNull() ?: return null
            val sd = p[1].toLongOrNull() ?: return null
            if (st !in 0 until Art.STYLE_COUNT) return null
            return Wall(st, sd)
        }
    }
}

object Catalog {
    const val ALL = -1
    const val LIKED = -2
    const val NEW = -3
    private const val PER_STYLE = 24

    private fun seedFor(style: Int, n: Int): Long = 100_003L * (n + 1) + style * 17L

    fun today() = Wall(Today.style(), Today.seed())

    fun uploads(c: Context): List<Wall> = Remote.cached(c).map { Wall.photo(it.id) }

    /** Uploaded photos first (newest on top), then the drawn ones. */
    fun all(c: Context): List<Wall> = uploads(c) + drawn()

    /** Mixed feed: styles interleaved so no two neighbours match, and the order moves every morning. */
    fun drawn(): List<Wall> {
        val list = ArrayList<Wall>()
        for (n in 0 until PER_STYLE / 2) for (s in 0 until Art.STYLE_COUNT) {
            val st = (s + n) % Art.STYLE_COUNT
            list.add(Wall(st, seedFor(st, n)))
        }
        val shift = Math.floorMod(Today.epochDay() * 2, list.size.toLong()).toInt()
        Collections.rotate(list, -shift)
        return list
    }

    fun byStyle(style: Int): List<Wall> = (0 until PER_STYLE).map { Wall(style, seedFor(style, it)) }

    /** Liked ones, minus photos that were taken down. */
    fun liked(c: Context): List<Wall> {
        val live = Remote.cached(c).map { it.id }.toHashSet()
        return Likes.all().mapNotNull { Wall.parse(it) }.filter { it.photo == null || it.photo in live }
    }

    fun forFilter(c: Context, f: Int): List<Wall> = when (f) {
        ALL -> all(c)
        NEW -> uploads(c)
        LIKED -> liked(c)
        else -> byStyle(f)
    }

    fun title(c: Context, w: Wall): String {
        if (w.photo == null) return Art.styleName(w.style)
        val p = Remote.find(c, w.photo) ?: return L.t("சிவன்", "Shiva")
        return p.title.ifBlank { Remote.categoryName(p.category) }
    }

    /** Full-size picture for viewing, setting, saving and sending. Null if a photo can't be fetched. */
    fun full(c: Context, w: Wall): Bitmap? =
        if (w.photo != null) Remote.bitmap(c, w.photo, true, 4000) else Walls.renderFull(c, w.style, w.seed)

    fun thumb(c: Context, w: Wall, tw: Int, th: Int): Bitmap? =
        if (w.photo != null) Remote.bitmap(c, w.photo, false, tw) else Art.render(tw, th, w.style, w.seed, Prefs.tamil, false)
}
