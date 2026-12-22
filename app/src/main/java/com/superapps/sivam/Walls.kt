package com.superapps.sivam

import android.app.WallpaperManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

/** Rendering at screen size, setting, saving and sharing. */
object Walls {
    const val PLAY_LINK = "https://play.google.com/store/apps/details?id=com.superapps.sivam"

    fun screenSize(c: Context): Pair<Int, Int> {
        val dm = c.resources.displayMetrics
        var w = minOf(dm.widthPixels, dm.heightPixels)
        var h = maxOf(dm.widthPixels, dm.heightPixels)
        // keep memory sane on very large screens
        if (w > 1440) { h = h * 1440 / w; w = 1440 }
        return w to h
    }

    fun renderFull(c: Context, style: Int, seed: Long): Bitmap {
        val (w, h) = screenSize(c)
        return Art.render(w, h, style, seed, Prefs.tamil, Prefs.showText)
    }

    /** which: 1 = home, 2 = lock, 3 = both */
    fun set(c: Context, bmp: Bitmap, which: Int) {
        val wm = WallpaperManager.getInstance(c)
        val flags = when (which) {
            1 -> WallpaperManager.FLAG_SYSTEM
            2 -> WallpaperManager.FLAG_LOCK
            else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }
        wm.setBitmap(bmp, null, true, flags)
    }

    /** Saves into Pictures/Sivam. Returns true on success. */
    fun save(c: Context, bmp: Bitmap): Boolean {
        val name = "Sivam_${System.currentTimeMillis()}.png"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Sivam")
                }
                val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return false
                c.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Sivam")
                dir.mkdirs()
                val f = File(dir, name)
                FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                @Suppress("DEPRECATION")
                c.sendBroadcast(Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(f)))
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun shareText(): String = L.t(
        "இன்றைய சிவன் வால்பேப்பர் இதே படம் உங்க போனிலும் வேணுமா? சிவம் ஆப் இலவசம், இன்டர்நெட் தேவையில்லை:\n$PLAY_LINK",
        "Today's Shiva wallpaper Want the same one on your phone? Sivam is free and works without internet:\n$PLAY_LINK"
    )

    /** Shares the picture to WhatsApp if installed, otherwise the normal share sheet. */
    fun share(c: Context, bmp: Bitmap, whatsapp: Boolean) {
        val dir = File(c.cacheDir, "share"); dir.mkdirs()
        val f = File(dir, "sivam.jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val uri = Uri.parse("content://${c.packageName}.files/sivam.jpg")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText())
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (whatsapp) {
            for (pkg in arrayOf("com.whatsapp", "com.whatsapp.w4b")) {
                try {
                    c.startActivity(Intent(send).setPackage(pkg))
                    return
                } catch (_: Exception) { }
            }
        }
        c.startActivity(Intent.createChooser(send, L.t("அனுப்பு", "Send")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun shareApp(c: Context) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, L.t(
                "தினமும் ஒரு புது சிவன் வால்பேப்பர். இன்டர்நெட் இல்லாமலும் வேலை செய்யும். சிவம் ஆப்:\n$PLAY_LINK",
                "A new Shiva wallpaper every morning, works even without internet. Sivam app:\n$PLAY_LINK"
            ))
        }
        c.startActivity(Intent.createChooser(send, L.t("பகிர்", "Share")))
    }
}

/** Tiny read-only provider for the one shared picture (keeps the app free of AndroidX). */
class ShareProvider : ContentProvider() {
    private fun file(): File = File(File(context!!.cacheDir, "share"), "sivam.jpg")

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? =
        ParcelFileDescriptor.open(file(), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        val row: List<Any?> = cols.map { if (it == OpenableColumns.SIZE) file().length() else if (it == OpenableColumns.DISPLAY_NAME) "sivam.jpg" else null }
        cursor.addRow(row.toTypedArray())
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
