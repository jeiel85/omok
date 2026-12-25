package com.jeiel85.omok.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What the table asks to hear. The screen knows only this, so that it can be drawn where nothing can sound (the previews). */
interface Sounds {
    /** A stone is put on the board; the computer's a little lower. */
    fun stone(mine: Boolean)
    /** A stone is taken back. */
    fun back()
    /** The game is over: won, lost, or neither. */
    fun end(won: Boolean, lost: Boolean)
}

/** Small sounds made here instead of shipped as files. */
class Sound(context: Context) : Sounds {
    var on = true
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val dir = context.cacheDir
    @Volatile private var tock: Int? = null
    @Volatile private var slide: Int? = null
    @Volatile private var up: Int? = null
    @Volatile private var down: Int? = null

    init {
        // Making the waves takes a moment on a slow phone, so the game starts without waiting for them.
        thread(name = "sound", priority = Thread.MIN_PRIORITY) {
            /** A hiss that is the same every time: a number between -1 and 1 for each sample. */
            fun hiss(t: Double) = (sin((t * RATE).toInt() * 12.9898) * 43758.5453).let { it - Math.floor(it) } * 2 - 1
            /** A soft struck note. */
            fun note(t: Double, at: Double, pitch: Double) = if (t < at) 0.0 else (t - at).let { d -> (sin(2 * PI * pitch * d) + .3 * sin(4 * PI * pitch * d)) * exp(-6 * d) * (d / .004).coerceAtMost(1.0) }
            // A stone on wood: a short, dry knock with a little ring of the board under it.
            tock = load("tock-v1", .16) { t -> (sin(2 * PI * 1150 * t) * exp(-70 * t) * .5 + sin(2 * PI * 310 * t) * exp(-34 * t) * .45 + hiss(t) * exp(-140 * t) * .2) * (t / .001).coerceAtMost(1.0) }
            // A stone taken off: it slides.
            slide = load("slide-v1", .2) { t -> hiss(t) * sin(PI * t / .2) * .16 }
            // Won: three notes going up. Lost or drawn: two going down.
            up = load("up-v1", 1.2) { t -> (note(t, 0.0, 523.3) + note(t, .12, 659.3) + note(t, .24, 784.0)) * .24 }
            down = load("down-v1", 1.0) { t -> (note(t, 0.0, 392.0) + note(t, .16, 311.1)) * .24 }
        }
    }

    override fun stone(mine: Boolean) { if (on) tock?.let { pool.play(it, .8f, .8f, 1, 0, if (mine) 1f else .84f) } }
    override fun back() = play(slide, .6f)
    override fun end(won: Boolean, lost: Boolean) = play(if (won) up else down, .6f)
    fun release() = pool.release()

    private fun play(id: Int?, volume: Float) { if (on && id != null) pool.play(id, volume, volume, 1, 0, 1f) }

    private fun load(name: String, seconds: Double, wave: (Double) -> Double): Int? = try {
        val file = File(dir, "$name.wav"); val n = (RATE * seconds).toInt()
        // Written once and kept; a half-written file from a killed app never gets the final name.
        if (!file.exists()) {
            val part = File.createTempFile(name, ".part", dir)
            DataOutputStream(part.outputStream().buffered()).use { o ->
                fun le(v: Int, bytes: Int) = repeat(bytes) { o.write(v shr (8 * it)) }
                o.writeBytes("RIFF"); le(36 + n * 2, 4); o.writeBytes("WAVEfmt "); le(16, 4); le(1, 2); le(1, 2); le(RATE, 4); le(RATE * 2, 4); le(2, 2); le(16, 2); o.writeBytes("data"); le(n * 2, 4)
                for (i in 0 until n) le((wave(i / RATE.toDouble()).coerceIn(-1.0, 1.0) * ((n - i) / 1500.0).coerceAtMost(1.0) * 32000).toInt(), 2)
            }
            if (!part.renameTo(file)) throw IOException("cannot rename $part")
        }
        pool.load(file.path, 1)
    } catch (e: IOException) { Log.w("Gamnamu", "no sound: $name could not be written", e); null }

    private companion object { const val RATE = 22050 }
}
