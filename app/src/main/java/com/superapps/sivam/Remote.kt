package com.superapps.sivam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One wallpaper from the server. */
data class Photo(
    val id: String, val title: String, val category: String, val w: Int, val h: Int, val createdAt: Long,
    val byName: String, val credit: String, val licence: String, val hasFull: Boolean,
) {
    /** 4K only when a big copy exists */
    val is4k: Boolean get() = hasFull && maxOf(w, h) >= 3800
}

/** A special day: Maha Shivaratri or Pradosham. */
data class Event(val type: String, val day: Long)

/** One of my own uploads and where it stands: pending, live or removed. */
data class MyUpload(val id: String, val title: String, val category: String, val status: String, val createdAt: Long)

enum class Size(val path: String) { THUMB("thumb"), HD("hd"), FULL("full") }

/**
 * Uploaded wallpapers. The list, every thumbnail and every favourite are kept on the phone,
 * so the app keeps working without internet.
 */
object Remote {
    const val API = "https://sivam-api.dineshvelu35.workers.dev"

    @Volatile private var photos: List<Photo>? = null
    @Volatile private var events: List<Event>? = null
    @Volatile var online = true

    private fun dir(c: Context) = File(c.filesDir, "walls").apply { mkdirs() }
    private fun favDir(c: Context) = File(c.filesDir, "fav").apply { mkdirs() }
    private fun hdCache(c: Context) = File(c.cacheDir, "hd").apply { mkdirs() }
    private fun listFile(c: Context) = File(dir(c), "list.json")

    @Synchronized
    private fun load(c: Context) {
        if (photos != null) return
        val f = listFile(c)
        val text = if (f.exists()) try { f.readText() } catch (e: Exception) { null } else null
        if (text == null) { photos = emptyList(); events = emptyList(); return }
        try { parse(text) } catch (e: Exception) { photos = emptyList(); events = emptyList() }
    }

    /** Cached list, newest first. Never touches the network. */
    fun cached(c: Context): List<Photo> { load(c); return photos ?: emptyList() }
    fun events(c: Context): List<Event> { load(c); return events ?: emptyList() }
    fun find(c: Context, id: String): Photo? = cached(c).firstOrNull { it.id == id }

    private fun parse(s: String) {
        val o = JSONObject(s)
        val arr = o.getJSONArray("walls")
        val out = ArrayList<Photo>(arr.length())
        for (i in 0 until arr.length()) {
            val w = arr.getJSONObject(i)
            val id = w.optString("id")
            if (!id.matches(Regex("[a-z0-9]{6,32}"))) continue
            out.add(Photo(id, w.optString("title"), w.optString("category", "mahadev"), w.optInt("w"), w.optInt("h"),
                w.optLong("created_at"), w.optString("by_name"), w.optString("credit"), w.optString("licence", "own"),
                w.optInt("has_full", 1) == 1))
        }
        val ev = ArrayList<Event>()
        o.optJSONArray("events")?.let { a ->
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                Today.parse(e.optString("date"))?.let { d -> ev.add(Event(e.optString("type"), d)) }
            }
        }
        photos = out; events = ev.sortedBy { it.day }
    }

    private fun get(url: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 30_000
                setRequestProperty("User-Agent", "Sivam-Android")
            }
            if (conn.responseCode != 200) null else conn.inputStream.use { it.readBytes() }.also { online = true }
        } catch (e: java.io.IOException) {
            online = false; null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Fetches the latest list. Returns how many wallpapers are new since the last sync, or -1 when offline. */
    fun sync(c: Context): Int {
        val bytes = get("$API/api/walls") ?: return -1
        val text = String(bytes, Charsets.UTF_8)
        val before = cached(c).map { it.id }.toHashSet()
        synchronized(this) { try { parse(text) } catch (e: Exception) { return -1 } }
        val fresh = photos ?: emptyList()
        listFile(c).writeText(text)
        val added = if (before.isEmpty()) 0 else fresh.count { it.id !in before }
        // drop pictures of wallpapers that were taken down
        val keep = fresh.map { it.id }.toHashSet()
        for (d in arrayOf(dir(c), favDir(c), hdCache(c))) d.listFiles()?.forEach { f ->
            val id = f.name.substringBefore('_').substringBefore('.')
            if (f.name != "list.json" && id !in keep) f.delete()
        }
        return added
    }

    private fun file(c: Context, id: String, size: Size): File = when (size) {
        Size.THUMB -> File(dir(c), "${id}_t.jpg")
        Size.HD -> File(favDir(c), "$id.jpg").takeIf { it.exists() } ?: File(hdCache(c), "$id.jpg")
        Size.FULL -> File(c.cacheDir, "4k_$id.jpg")
    }

    fun has(c: Context, id: String, size: Size) = file(c, id, size).exists()

    /** Downloads (once) and decodes a picture, scaled down to about reqW wide. Null when offline and not saved. */
    fun bitmap(c: Context, id: String, size: Size, reqW: Int): Bitmap? {
        val f = file(c, id, size)
        if (!f.exists()) {
            val bytes = get("$API/img/${size.path}/$id.jpg") ?: return null
            val tmp = File(f.path + ".part")
            tmp.writeBytes(bytes)
            tmp.renameTo(f)
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= reqW) sample *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        if (size == Size.FULL) f.delete() // 4K is only for saving to the gallery
        return b
    }

    /** Keeps a favourite's Full HD copy for offline use, or lets it go back to the cache. */
    fun keepOffline(c: Context, id: String, keep: Boolean) {
        val fav = File(favDir(c), "$id.jpg"); val cache = File(hdCache(c), "$id.jpg")
        if (keep) {
            if (fav.exists()) return
            if (!cache.exists()) bitmap(c, id, Size.HD, 64) // downloads into the cache
            if (cache.exists()) cache.copyTo(fav, overwrite = true)
        } else if (fav.exists()) {
            fav.renameTo(cache)
        }
    }

    // ---------- uploads ----------

    fun mine(): List<MyUpload>? {
        val bytes = get("$API/api/mine?device=${Prefs.deviceId}") ?: return null
        return try {
            val arr = JSONObject(String(bytes, Charsets.UTF_8)).getJSONArray("walls")
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                MyUpload(o.optString("id"), o.optString("title"), o.optString("category"), o.optString("status"), o.optLong("created_at"))
            }
        } catch (e: Exception) { null }
    }

    /** How many of my uploads went live since we last looked. */
    fun newlyApproved(): Int {
        val mine = mine() ?: return 0
        val known = Prefs.knownLive.split(",").filter { it.isNotBlank() }.toHashSet()
        val live = mine.filter { it.status == "live" }.map { it.id }
        val fresh = live.count { it !in known }
        Prefs.knownLive = live.joinToString(",")
        return fresh
    }

    fun report(id: String): Boolean =
        post("$API/api/report", "{\"id\":\"$id\",\"device\":\"${Prefs.deviceId}\"}".toByteArray(), "application/json")?.first == 200

    private fun post(url: String, body: ByteArray, type: String): Pair<Int, String>? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 15_000; readTimeout = 90_000
                setRequestProperty("Content-Type", type)
                setRequestProperty("User-Agent", "Sivam-Android")
                setFixedLengthStreamingMode(body.size)
            }
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val text = (if (code < 400) conn.inputStream else conn.errorStream)?.use { String(it.readBytes(), Charsets.UTF_8) } ?: ""
            code to text
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** 0 = sent, 1 = offline, 2 = daily limit, 3 = refused */
    fun upload(thumb: ByteArray, hd: ByteArray, full: ByteArray?, w: Int, h: Int, category: String, name: String): Int {
        val b = "----sivam" + System.nanoTime()
        val out = ByteArrayOutputStream()
        fun field(k: String, v: String) {
            out.write("--$b\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n".toByteArray()); out.write(v.toByteArray()); out.write("\r\n".toByteArray())
        }
        fun file(k: String, data: ByteArray) {
            out.write("--$b\r\nContent-Disposition: form-data; name=\"$k\"; filename=\"$k.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray())
            out.write(data); out.write("\r\n".toByteArray())
        }
        file("thumb", thumb); file("hd", hd); if (full != null) file("full", full)
        field("w", w.toString()); field("h", h.toString())
        field("category", category); field("name", name)
        field("device", Prefs.deviceId); field("rights", "yes")
        out.write("--$b--\r\n".toByteArray())
        val r = post("$API/api/upload", out.toByteArray(), "multipart/form-data; boundary=$b") ?: return 1
        return when (r.first) { 200 -> 0; 429 -> 2; else -> 3 }
    }
}
