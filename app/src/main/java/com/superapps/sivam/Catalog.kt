package com.superapps.sivam

import android.content.Context

/** One wallpaper: an uploaded photo, by its id on the server. */
data class Wall(val photo: String) {
    val id: String get() = "p:$photo"

    companion object {
        fun parse(s: String): Wall? =
            if (s.startsWith("p:")) s.substring(2).takeIf { it.matches(Regex("[a-z0-9]{6,32}")) }?.let { Wall(it) } else null
    }
}

data class Category(val key: String, val name: Int, val special: Boolean = false)

object Catalog {
    val CATS = listOf(
        Category("mahadev", R.string.c_mahadev), Category("adiyogi", R.string.c_adiyogi),
        Category("lingam", R.string.c_lingam), Category("parvati", R.string.c_parvati),
        Category("nataraja", R.string.c_nataraja), Category("kailash", R.string.c_kailash),
        Category("temples", R.string.c_temples), Category("trishul", R.string.c_trishul),
        Category("minimal", R.string.c_minimal), Category("mantra", R.string.c_mantra),
        Category("shivaratri", R.string.c_shivaratri, true), Category("pradosham", R.string.c_pradosham, true),
    )

    fun cat(key: String): Category = CATS.firstOrNull { it.key == key } ?: CATS[0]

    fun all(c: Context): List<Wall> = Remote.cached(c).map { Wall(it.id) }

    fun byCategory(c: Context, key: String): List<Wall> = Remote.cached(c).filter { it.category == key }.map { Wall(it.id) }

    fun count(c: Context, key: String) = Remote.cached(c).count { it.category == key }

    /** Newest picture of a category, for its cover. */
    fun cover(c: Context, key: String): Wall? = Remote.cached(c).firstOrNull { it.category == key }?.let { Wall(it.id) }

    /** Favourites, minus pictures that were taken down. */
    fun liked(c: Context): List<Wall> {
        val live = Remote.cached(c).map { it.id }.toHashSet()
        return Likes.all().mapNotNull { Wall.parse(it) }.filter { it.photo in live }
    }

    /** The next Maha Shivaratri or Pradosham, today included. */
    fun nextEvent(c: Context): Event? {
        val today = Today.epochDay()
        return Remote.events(c).firstOrNull { it.day >= today }
    }

    /** Today's wallpaper: the same pick for everyone on the same date. On a special day it comes from that day's collection. */
    fun today(c: Context): Wall? {
        val day = Today.epochDay()
        val ev = Remote.events(c).firstOrNull { it.day == day }
        val pool = ev?.let { e -> Remote.cached(c).filter { it.category == e.type } }?.takeIf { it.isNotEmpty() }
            ?: Remote.cached(c)
        if (pool.isEmpty()) return null
        val sorted = pool.sortedBy { it.createdAt }
        return Wall(sorted[Math.floorMod(day, sorted.size.toLong()).toInt()].id)
    }

    fun title(c: Context, w: Wall): String {
        val p = Remote.find(c, w.photo) ?: return c.getString(R.string.c_mahadev)
        return p.title.ifBlank { c.getString(cat(p.category).name) }
    }

    fun licenceText(c: Context, key: String): String = c.getString(when (key) {
        "uploader" -> R.string.lic_uploader
        "permission" -> R.string.lic_permission
        "ccby" -> R.string.lic_ccby
        "ccby2" -> R.string.lic_ccby2
        "cc0" -> R.string.lic_cc0
        "pd" -> R.string.lic_pd
        "ai" -> R.string.lic_ai
        else -> R.string.lic_own
    })
}
