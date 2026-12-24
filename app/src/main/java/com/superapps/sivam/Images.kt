package com.superapps.sivam

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import android.widget.ImageView

/** Loads thumbnails and Full HD pictures into image views, with a small memory cache. */
object Images {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val loading = HashSet<String>()
    private val waiting = HashMap<String, MutableList<ImageView>>()

    fun get(key: String): Bitmap? = cache.get(key)

    /** size HD is used for the big daily card; THUMB for tiles. onDone runs on the main thread. */
    fun load(c: Context, img: ImageView, w: Wall, size: Size, reqW: Int, onDone: ((Boolean) -> Unit)? = null) {
        val key = "${w.photo}:${size.path}"
        img.tag = key
        cache.get(key)?.let { img.setImageBitmap(it); onDone?.invoke(true); return }
        img.setImageDrawable(null)
        waiting.getOrPut(key) { ArrayList() }.add(img)
        if (!loading.add(key)) return
        val app = c.applicationContext
        Actions.bg {
            val b = try { Remote.bitmap(app, w.photo, size, reqW) } catch (e: Exception) { null }
            Actions.ui {
                loading.remove(key)
                if (b != null) cache.put(key, b)
                val views = waiting.remove(key).orEmpty()
                for (v in views) if (v.tag == key) { if (b != null) v.setImageBitmap(b) }
                onDone?.invoke(b != null)
            }
        }
    }

    fun clear() = cache.evictAll()
}
