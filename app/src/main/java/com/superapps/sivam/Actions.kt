package com.superapps.sivam

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.Executors

/** Set / save / send, shared by the wallpapers page and the full-screen viewer. */
object Actions {
    private val work = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private var busy = false
    var pendingSave: Pair<Wall, Bitmap?>? = null

    fun bg(task: () -> Unit) { work.execute(task) }
    fun ui(task: () -> Unit) { main.post(task) }

    private fun toast(a: Activity, ta: String, en: String, long: Boolean = false) {
        Toast.makeText(a, L.t(ta, en), if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private fun full(a: Activity, w: Wall, ready: Bitmap?): Bitmap =
        if (ready != null && !ready.isRecycled) ready
        else Catalog.full(a, w) ?: throw IllegalStateException("offline")

    fun askWhere(a: Activity, w: Wall, ready: Bitmap? = null) {
        val items = arrayOf(L.t("முகப்புத் திரை", "Home screen"), L.t("பூட்டுத் திரை", "Lock screen"), L.t("இரண்டிலும்", "Both"))
        AlertDialog.Builder(a)
            .setTitle(L.t("எங்கே வைக்கணும்?", "Set wallpaper on"))
            .setItems(items) { _, which -> set(a, w, which + 1, ready) }
            .setNegativeButton(L.t("வேண்டாம்", "Cancel"), null)
            .show()
    }

    private fun set(a: Activity, w: Wall, which: Int, ready: Bitmap?) {
        if (busy) return
        busy = true
        toast(a, "வைக்கிறோம்...", "Setting...")
        bg {
            val ok = try { Walls.set(a, full(a, w, ready), which); true } catch (e: Exception) { false }
            ui {
                busy = false
                if (ok) {
                    Prefs.setCount = Prefs.setCount + 1
                    toast(a, "வைத்தாச்சு. ஓம் நமசிவாய", "Done. Om Namah Shivaya", true)
                    if (Prefs.setCount == 1 && !a.isFinishing) offerMorning(a)
                } else toast(a, "முடியலை. இன்டர்நெட் இருக்கான்னு பாருங்க", "That didn't work. Check your internet and try again", true)
            }
        }
    }

    fun save(a: Activity, w: Wall, ready: Bitmap? = null) {
        if (Build.VERSION.SDK_INT < 29 && a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = w to ready
            a.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
            return
        }
        bg {
            val ok = try { Walls.save(a, full(a, w, ready)) } catch (e: Exception) { false }
            ui {
                if (ok) toast(a, "கேலரியில் சேமித்தாச்சு (Pictures/Sivam)", "Saved to your gallery (Pictures/Sivam)", true)
                else toast(a, "சேமிக்க முடியலை", "Couldn't save", true)
            }
        }
    }

    /** Call from onRequestPermissionsResult. */
    fun onPermission(a: Activity, requestCode: Int, grants: IntArray) {
        if (requestCode == 1 && grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            pendingSave?.let { save(a, it.first, it.second) }
        }
        pendingSave = null
    }

    fun whatsapp(a: Activity, w: Wall, ready: Bitmap? = null) {
        bg {
            val b = try { full(a, w, ready) } catch (e: Exception) { null }
            ui {
                if (b == null || a.isFinishing) return@ui
                try { Walls.share(a, b, true) } catch (e: Exception) {
                    toast(a, "அனுப்ப முடியலை", "Couldn't send", true)
                }
            }
        }
    }

    /** Asked right after the first wallpaper is set, when it makes sense. */
    private fun offerMorning(a: Activity) {
        if (Prefs.askedNotif) return
        Prefs.askedNotif = true
        AlertDialog.Builder(a)
            .setTitle(L.t("தினமும் காலையில் புது படம்?", "A new picture every morning?"))
            .setMessage(L.t(
                "காலை 6 மணிக்கு அன்றைய சிவன் வால்பேப்பர் தானாகவே உங்க போனில் மாறும். ஒரு சின்ன அறிவிப்பும் வரும். நேரத்தை அமைப்புகளில் மாற்றலாம்.",
                "At 6 AM your phone gets that day's Shiva wallpaper by itself, with a small notification. You can change the time in settings."))
            .setPositiveButton(L.t("சரி, மாத்துங்க", "Yes, please")) { _, _ ->
                Prefs.autoSet = 3; Prefs.remind = true
                Daily.schedule(a)
                askNotif(a)
            }
            .setNegativeButton(L.t("வேண்டாம்", "No thanks")) { _, _ -> askNotif(a) }
            .show()
    }

    private fun askNotif(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }
}
