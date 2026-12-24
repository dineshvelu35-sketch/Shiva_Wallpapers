package com.superapps.sivam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One uploaded photo from the admin page. */
data class Photo(val id: String, val title: String, val category: String, val w: Int, val h: Int, val createdAt: Long, val byName: String = "")

/** One of my own uploads and where it stands: pending, live or removed. */
data class MyUpload(val id: String, val title: String, val category: String, val status: String, val createdAt: Long)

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
            out.add(Photo(id, o.optString("title"), o.optString("category", "shiva"), o.optInt("w"), o.optInt("h"), o.optLong("created_at"), o.optString("by_name")))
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

    /** This phone's uploads, newest first. Null when offline. */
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

    fun report(id: String): Boolean = post("$API/api/report", "{\"id\":\"$id\",\"device\":\"${Prefs.deviceId}\"}".toByteArray(), "application/json") != null

    private fun post(url: String, body: ByteArray, type: String): Pair<Int, String>? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 15_000; readTimeout = 60_000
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

    /** Result of one upload: ok, or a message to show. */
    data class UploadResult(val ok: Boolean, val message: String)

    /** Sends one prepared photo. It waits for review before anyone else sees it. */
    fun upload(full: ByteArray, thumb: ByteArray, w: Int, h: Int, category: String, title: String, name: String): UploadResult {
        val b = "----sivam" + System.nanoTime()
        val out = java.io.ByteArrayOutputStream()
        fun field(k: String, v: String) {
            out.write("--$b\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n".toByteArray()); out.write(v.toByteArray()); out.write("\r\n".toByteArray())
        }
        fun file(k: String, data: ByteArray) {
            out.write("--$b\r\nContent-Disposition: form-data; name=\"$k\"; filename=\"$k.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray())
            out.write(data); out.write("\r\n".toByteArray())
        }
        file("full", full); file("thumb", thumb)
        field("w", w.toString()); field("h", h.toString())
        field("category", category); field("title", title); field("name", name)
        field("device", Prefs.deviceId); field("rights", "yes")
        out.write("--$b--\r\n".toByteArray())
        val r = post("$API/api/upload", out.toByteArray(), "multipart/form-data; boundary=$b")
            ?: return UploadResult(false, L.t("இன்டர்நெட் இல்லை போல. மீண்டும் முயற்சி செய்யுங்க", "Looks like there's no internet. Please try again"))
        if (r.first == 200) return UploadResult(true, "")
        if (r.first == 429) return UploadResult(false, L.t("ஒரு நாளைக்கு 5 படங்கள் தான். நாளை மீண்டும் அனுப்புங்க", "You can upload 5 a day. Please try again tomorrow"))
        val err = try { JSONObject(r.second).optString("error") } catch (e: Exception) { "" }
        return UploadResult(false, L.t("அனுப்ப முடியலை", "Couldn't upload") + if (err.isNotBlank()) " ($err)" else "")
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
