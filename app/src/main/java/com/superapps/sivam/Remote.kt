package com.superapps.sivam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One uploaded photo from the admin page. */
data class Photo(val id: String, val title: String, val category: String, val w: Int, val h: Int, val createdAt: Long)

/**
 * Uploaded wallpapers. The list and every image the phone has seen are kept on disk,
 * so they keep working without internet; drawn wallpapers need no network at all.
 */
object Remote {
    // Set after deploying backend/worker.js (see backend/README.md).
    const val API = "https://sivam-api.dineshvelu35.workers.dev"

    private var photos: List<Photo>? = null

    fun categoryName(c: String): String = when (c) {
        "lingam" -> L.t("லிங்கம்", "Lingam")
        "nataraja" -> L.t("நடராஜர்", "Nataraja")
        "temple" -> L.t("கோவில்", "Temple")
        "kailash" -> L.t("கைலாயம்", "Kailash")
        "quotes" -> L.t("வாசகம்", "Quotes")
        else -> L.t("சிவன்", "Shiva")
    }

    private fun dir(c: Context) = File(c.filesDir, "walls").apply { mkdirs() }
    private fun listFile(c: Context) = File(dir(c), "list.json")

    /** Cached list, newest first. Never touches the network. */
    @Synchronized
    fun cached(c: Context): List<Photo> {
        photos?.let { return it }
        val f = listFile(c)
        val p = if (f.exists()) try { parse(f.readText()) } catch (e: Exception) { emptyList() } else emptyList()
        photos = p
        return p
    }

    fun find(c: Context, id: String): Photo? = cached(c).firstOrNull { it.id == id }

    private fun parse(s: String): List<Photo> {
        val arr = JSONObject(s).getJSONArray("walls")
        val out = ArrayList<Photo>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            if (!id.matches(Regex("[a-z0-9]{6,32}"))) continue
            out.add(Photo(id, o.optString("title"), o.optString("category", "shiva"), o.optInt("w"), o.optInt("h"), o.optLong("created_at")))
        }
        return out
    }

    private fun get(url: String): ByteArray? {
        if (API.contains("REPLACE")) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 20_000
                setRequestProperty("User-Agent", "Sivam-Android")
            }
            if (conn.responseCode != 200) null else conn.inputStream.use { it.readBytes() }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Fetches the latest list. Returns how many photos are new since the last sync, or -1 when offline. */
    fun sync(c: Context): Int {
        val bytes = get("$API/api/walls") ?: return -1
        val text = String(bytes, Charsets.UTF_8)
        val fresh = try { parse(text) } catch (e: Exception) { return -1 }
        val old = cached(c).map { it.id }.toHashSet()
        val added = fresh.count { it.id !in old }
        listFile(c).writeText(text)
        synchronized(this) { photos = fresh }
        // drop images of wallpapers that were removed
        val keep = fresh.map { it.id }.toHashSet()
        dir(c).listFiles()?.forEach { f ->
            val id = f.name.substringBefore('_')
            if (f.name != "list.json" && id !in keep) f.delete()
        }
        return added
    }

    private fun file(c: Context, id: String, full: Boolean) = File(dir(c), if (full) "${id}_f.jpg" else "${id}_t.jpg")

    /** Downloads (once) and decodes an image, scaled down to about reqW wide. Null when offline and not cached. */
    fun bitmap(c: Context, id: String, full: Boolean, reqW: Int): Bitmap? {
        val f = file(c, id, full)
        if (!f.exists()) {
            val bytes = get("$API/img/${if (full) "full" else "thumb"}/$id.jpg") ?: return null
            val tmp = File(f.path + ".part")
            tmp.writeBytes(bytes)
            tmp.renameTo(f)
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= reqW) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
