package com.superapps.sivam

import java.util.Collections

/** One wallpaper = a style plus a seed. Everything else is drawn from those two numbers. */
data class Wall(val style: Int, val seed: Long) {
    val id: String get() = "$style:$seed"

    companion object {
        fun parse(s: String): Wall? {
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
    private const val PER_STYLE = 24

    private fun seedFor(style: Int, n: Int): Long = 100_003L * (n + 1) + style * 17L

    fun today() = Wall(Today.style(), Today.seed())

    /** Mixed feed: styles interleaved so no two neighbours match, and the order moves every morning. */
    fun all(): List<Wall> {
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

    fun liked(): List<Wall> = Likes.all().mapNotNull { Wall.parse(it) }

    fun forFilter(f: Int): List<Wall> = when (f) {
        ALL -> all()
        LIKED -> liked()
        else -> byStyle(f)
    }
}
