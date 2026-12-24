package com.superapps.sivam

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.Executors

/** Set / download / send, shared by every screen. */
object Actions {
    private val work = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private var busy = false
    private var pendingSave: Pair<Wall, Int>? = null

    fun bg(task: () -> Unit) { work.execute(task) }
    fun ui(task: () -> Unit) { main.post(task) }

    private fun toast(a: Activity, res: Int) = Toast.makeText(a, res, Toast.LENGTH_LONG).show()

    private fun hd(a: Activity, w: Wall, ready: Bitmap?): Bitmap? =
        if (ready != null && !ready.isRecycled) ready else Remote.bitmap(a, w.photo, Size.HD, 4000)

    /** crop: the part of `ready` the person chose in the viewer (null = let the phone decide). */
    fun askWhere(a: Activity, w: Wall, ready: Bitmap? = null, crop: Rect? = null) {
        if (!Walls.canSet(a)) { toast(a, R.string.not_supported); return }
        val items = arrayOf(a.getString(R.string.home_screen), a.getString(R.string.lock_screen), a.getString(R.string.both))
        AlertDialog.Builder(a)
            .setTitle(R.string.set_where)
            .setItems(items) { _, which -> set(a, w, which + 1, ready, crop) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun set(a: Activity, w: Wall, which: Int, ready: Bitmap?, crop: Rect?) {
        if (busy) return
        busy = true
        Toast.makeText(a, R.string.setting, Toast.LENGTH_SHORT).show()
        bg {
            val ok = try {
                val b = hd(a, w, ready) ?: throw IllegalStateException("offline")
                Walls.set(a, b, if (b === ready) crop else null, which); true
            } catch (e: Exception) { false }
            ui {
                busy = false
                if (ok) {
                    Prefs.setCount = Prefs.setCount + 1
                    toast(a, R.string.set_done)
                    if (Prefs.setCount == 1 && !a.isFinishing) offerMorning(a)
                } else toast(a, R.string.failed_net)
            }
        }
    }

    /** Download: uses the quality picked in Settings, or asks. */
    fun download(a: Activity, w: Wall) {
        val p = Remote.find(a, w.photo)
        val has4k = p?.is4k == true
        val q = Prefs.quality
        if (q != 0) { save(a, w, if (q == 3 && !has4k) 2 else q); return }
        val items = arrayOf(a.getString(R.string.q_hd), a.getString(R.string.q_fhd),
            a.getString(if (has4k) R.string.q_4k else R.string.q_4k_na))
        AlertDialog.Builder(a)
            .setTitle(R.string.quality_title)
            .setItems(items) { _, which -> save(a, w, if (which == 2 && !has4k) 2 else which + 1) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** quality: 1 = HD 720p, 2 = Full HD, 3 = 4K */
    private fun save(a: Activity, w: Wall, quality: Int) {
        if (Build.VERSION.SDK_INT < 29 && a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = w to quality
            a.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
            return
        }
        Toast.makeText(a, R.string.loading, Toast.LENGTH_SHORT).show()
        bg {
            val ok = try {
                val b = when (quality) {
                    3 -> Remote.bitmap(a, w.photo, Size.FULL, 8000)
                    else -> Remote.bitmap(a, w.photo, Size.HD, 4000)
                }
                if (b == null) false else {
                    val out = if (quality == 1 && b.width > 720) Bitmap.createScaledBitmap(b, 720, b.height * 720 / b.width, true) else b
                    Walls.save(a, out, arrayOf("", "HD", "FHD", "4K")[quality])
                }
            } catch (e: Exception) { false }
            ui { toast(a, if (ok) R.string.saved else R.string.failed_net) }
        }
    }

    /** Call from onRequestPermissionsResult. */
    fun onPermission(a: Activity, requestCode: Int, grants: IntArray) {
        if (requestCode == 1 && grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            pendingSave?.let { save(a, it.first, it.second) }
        }
        pendingSave = null
    }

    fun share(a: Activity, w: Wall, ready: Bitmap?, whatsapp: Boolean) {
        bg {
            val b = try { hd(a, w, ready) } catch (e: Exception) { null }
            ui {
                if (a.isFinishing) return@ui
                if (b == null) { toast(a, R.string.failed_net); return@ui }
                try { Walls.share(a, b, whatsapp) } catch (e: Exception) { toast(a, R.string.failed_net) }
            }
        }
    }

    /** Asked right after the first wallpaper is set, when it makes sense. */
    private fun offerMorning(a: Activity) {
        if (Prefs.askedNotif) return
        Prefs.askedNotif = true
        AlertDialog.Builder(a)
            .setTitle(R.string.offer_title)
            .setMessage(R.string.offer_msg)
            .setPositiveButton(R.string.offer_yes) { _, _ ->
                Prefs.autoSet = 3; Prefs.remind = true
                Daily.schedule(a)
                askNotif(a)
            }
            .setNegativeButton(R.string.offer_no) { _, _ -> askNotif(a) }
            .show()
    }

    fun askNotif(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }
}
