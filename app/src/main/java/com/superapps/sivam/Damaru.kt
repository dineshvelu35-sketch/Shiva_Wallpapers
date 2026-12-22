package com.superapps.sivam

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The signature interaction: shake the phone (or tap the drum) like a damaru.
 * The "da-ma-ru" sound is synthesised in code, so no audio file ships.
 */
class Damaru(private val ctx: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var last = 0L
    private var track: AudioTrack? = null

    fun start() {
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sm.unregisterListener(this)
    }

    fun release() {
        track?.release(); track = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (g > 2.4f && now - last > 1300) {
            last = now
            onShake()
        }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    fun play() {
        buzz()
        if (!Prefs.sound) return
        try {
            val t = track ?: build().also { track = it }
            t.stop()
            t.reloadStaticData()
            t.play()
        } catch (_: Exception) { }
    }

    private fun buzz() {
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 28, 70, 28, 60, 40), -1))
        } catch (_: Exception) { }
    }

    private fun build(): AudioTrack {
        val rate = 22050
        val hits = floatArrayOf(0f, 0.11f, 0.20f, 0.33f)
        val pitch = floatArrayOf(190f, 240f, 190f, 250f)
        val len = (rate * 0.6f).toInt()
        val pcm = ShortArray(len)
        val rnd = java.util.Random(3)
        for (h in hits.indices) {
            val start = (hits[h] * rate).toInt()
            var phase = 0.0
            for (i in 0 until (rate * 0.16f).toInt()) {
                val idx = start + i
                if (idx >= len) break
                val t = i / rate.toFloat()
                val f = pitch[h] * (1f + 0.6f * exp(-t * 40f)) // skin pitch drops after the strike
                phase += 2 * PI * f / rate
                val body = sin(phase).toFloat() * exp(-t * 22f)
                val slap = (rnd.nextFloat() * 2 - 1) * exp(-t * 160f) * 0.5f
                val s = (body + slap) * 0.55f * (if (h % 2 == 0) 1f else 0.8f)
                pcm[idx] = (pcm[idx] + (s * 32767).toInt()).coerceIn(-32767, 32767).toShort()
            }
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val fmt = AudioFormat.Builder().setSampleRate(rate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val t = AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(fmt)
            .setBufferSizeInBytes(len * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        t.write(pcm, 0, len)
        return t
    }
}
