package com.ludwig.pushup.workout

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sin

/** Short sine beeps and buzzes for the workout (the old page used Web Audio for these). */
class Sounds(ctx: Context) {
    private val app = ctx.applicationContext
    private val audio = Executors.newScheduledThreadPool(4)
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    /** f = frequency (Hz), d = seconds, v = volume 0..1 */
    fun beep(f: Double, d: Double, v: Double = .15, delayMs: Long = 0) {
        runCatching { audio.schedule({ play(tone(f, d, v), d) }, delayMs, TimeUnit.MILLISECONDS) }
    }

    /** Several beeps, one every gapMs (they may overlap, like the old page). */
    fun run(freqs: List<Double>, d: Double, v: Double, gapMs: Long, startMs: Long = 0) {
        freqs.forEachIndexed { i, f -> beep(f, d, v, startMs + i * gapMs) }
    }

    fun vib(ms: Long) {
        runCatching { vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    /** pattern like the web's navigator.vibrate([on, off, on, ...]) */
    fun vib(vararg p: Long) {
        if (p.size == 1) return vib(p[0])
        runCatching { vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0) + p, -1)) }
    }

    /** Loud "rest is over" chime on the alarm volume. */
    fun chime() = Chime.play(app)

    private fun tone(f: Double, d: Double, v: Double): ShortArray {
        val n = (SR * d).toInt().coerceAtLeast(1)
        val out = ShortArray(n)
        val k = ln(v / .0001) / d
        for (i in 0 until n) {
            val t = i / SR.toDouble()
            val g = v * exp(-k * t) * min(1.0, t * 600)
            out[i] = (sin(2 * PI * f * t) * g * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun play(pcm: ShortArray, d: Double) {
        var at: AudioTrack? = null
        try {
            at = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            at.write(pcm, 0, pcm.size)
            at.play()
            Thread.sleep((d * 1000).toLong() + 30)
        } catch (_: Exception) {
        } finally {
            runCatching { at?.release() }
        }
    }

    companion object { const val SR = 44100 }
}

/** Loud "rest is over" chime: two rising bell runs on the alarm volume, plus a strong buzz. */
object Chime {
    private const val SR = 44100
    private const val LEN = 2.3
    private var pcm: ShortArray? = null

    @Synchronized
    private fun sound(): ShortArray {
        pcm?.let { return it }
        val n = (SR * LEN).toInt()
        val buf = DoubleArray(n)
        val freq = doubleArrayOf(1046.5, 1318.5, 1568.0, 2093.0)
        for (run in 0..1) for (k in freq.indices) {
            val start = (SR * (run * 0.9 + k * 0.15)).toInt()
            val f = freq[k]
            for (i in start until n) {
                val t = (i - start) / SR.toDouble()
                val env = exp(-t * 4.5) * min(1.0, t * 400)
                buf[i] += env * (sin(2 * PI * f * t) + 0.35 * sin(2 * PI * 2 * f * t) + 0.12 * sin(2 * PI * 3 * f * t))
            }
        }
        val peak = buf.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
        val out = ShortArray(n) { (buf[it] / peak * 0.97 * Short.MAX_VALUE).toInt().toShort() }
        pcm = out
        return out
    }

    fun play(c: Context) {
        runCatching {
            val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
            v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 150, 400, 150, 700), intArrayOf(0, 255, 0, 255, 0, 255), -1))
        }
        Thread {
            var at: AudioTrack? = null
            try {
                val s = sound()
                at = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(s.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                at.write(s, 0, s.size)
                at.play()
                Thread.sleep((LEN * 1000).toLong() + 200)
            } catch (_: Exception) {
            } finally {
                runCatching { at?.release() }
            }
        }.start()
    }
}
