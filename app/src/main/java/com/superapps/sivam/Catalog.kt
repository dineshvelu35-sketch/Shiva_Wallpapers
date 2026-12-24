package com.superapps.sivam

import android.content.Context
import android.graphics.Bitmap

/** One wallpaper: an uploaded photo, by its id on the server. */
data class Wall(val photo: String) {
    val id: String get() = "p:$photo"

    companion object {
        fun parse(s: String): Wall? =
            if (s.startsWith("p:")) s.substring(2).takeIf { it.matches(Regex("[a-z0-9]{6,32}")) }?.let { Wall(it) } else null
    }
}

object Catalog {
    const val ALL = -1
    const val LIKED = -2
    val CATS = arrayOf("shiva", "lingam", "nataraja", "temple", "kailash", "quotes")

    /** Everything live, newest first. */
    fun all(c: Context): List<Wall> = Remote.cached(c).map { Wall(it.id) }

    fun byCategory(c: Context, cat: String): List<Wall> = Remote.cached(c).filter { it.category == cat }.map { Wall(it.id) }

    /** Categories that have at least one wallpaper, in a fixed order. */
    fun usedCategories(c: Context): List<Int> {
        val have = Remote.cached(c).map { it.category }.toHashSet()
        return CATS.indices.filter { CATS[it] in have }
    }

    /** Liked ones, minus photos that were taken down. */
    fun liked(c: Context): List<Wall> {
        val live = Remote.cached(c).map { it.id }.toHashSet()
        return Likes.all().mapNotNull { Wall.parse(it) }.filter { it.photo in live }
    }

    fun forFilter(c: Context, f: Int): List<Wall> = when (f) {
        ALL -> all(c)
        LIKED -> liked(c)
        else -> byCategory(c, CATS[f])
    }

    /** Today's wallpaper: the same pick for everyone on the same date. Null until there are uploads. */
    fun today(c: Context): Wall? {
        val list = Remote.cached(c).sortedBy { it.createdAt }
        if (list.isEmpty()) return null
        return Wall(list[Math.floorMod(Today.epochDay(), list.size.toLong()).toInt()].id)
    }

    fun title(c: Context, w: Wall): String {
        val p = Remote.find(c, w.photo) ?: return L.t("சிவன்", "Shiva")
        return p.title.ifBlank { Remote.categoryName(p.category) }
    }

    /** Full-size picture for viewing, setting, saving and sending. Null if it can't be fetched. */
    fun full(c: Context, w: Wall): Bitmap? = Remote.bitmap(c, w.photo, true, 4000)

    fun thumb(c: Context, w: Wall, tw: Int): Bitmap? = Remote.bitmap(c, w.photo, false, tw)
}
