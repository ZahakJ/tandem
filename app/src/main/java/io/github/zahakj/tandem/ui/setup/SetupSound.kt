package io.github.zahakj.tandem.ui.setup

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import io.github.zahakj.tandem.audio.Reverb
import io.github.zahakj.tandem.audio.Wave
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Music
import io.github.zahakj.tandem.ui.SynthEngine
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * The opening's sound, written and played here like every other of Tandem's: one low note as the light appears, a
 * shimmer that rises with the front, and a soft chord as the name is lit. In D, the key of Cloud, the music a new
 * Tandem starts with.
 */
internal object SetupSound {
    const val SECONDS = 5.2

    private val worker = Executors.newSingleThreadExecutor { Thread(it, "tandem-opening") }
    private var made: FloatArray? = null
    private var rate = 48_000
    private var track: AudioTrack? = null

    /** Stereo, interleaved. Plain, for tests. */
    fun render(rate: Int): FloatArray {
        val n = (SECONDS * rate).toInt()
        val out = FloatArray(n * 2)
        val wet = FloatArray(n * 2)
        // A sine with an envelope, somewhere between the two sides.
        fun tone(at: Double, midi: Double, len: Double, gain: Double, attack: Double, fall: Double, pan: Double, send: Double, glide: Double = 0.0, sway: Double = 0.0) {
            val from = (at * rate).toInt()
            val m = (len * rate).toInt()
            val f0 = Wave.midiToHz(midi)
            var ph = 0.0
            val l = gain * (1 - pan) / 2
            val r = gain * (1 + pan) / 2
            for (i in 0 until m) {
                val k = from + i
                if (k >= n) break
                val t = i.toDouble() / rate
                ph += f0 * (1 + glide * (1 - exp(-t * 3)) + sway * sin(2 * PI * 4.3 * t)) / rate
                val rise = if (t < attack) sin(PI / 2 * t / attack) else 1.0
                val end = ((len - t) / 0.12).coerceAtMost(1.0)
                val s = sin(2 * PI * ph) * rise * rise * exp(-t / fall) * end
                out[k * 2] += (s * l).toFloat(); out[k * 2 + 1] += (s * r).toFloat()
                wet[k * 2] += (s * l * send).toFloat(); wet[k * 2 + 1] += (s * r * send).toFloat()
            }
        }
        // The low note: D, with enough above it to be heard from a small speaker.
        tone(0.0, 38.0, 3.4, 0.85, 0.09, 1.3, 0.0, 0.25)
        tone(0.0, 50.0, 3.0, 0.55, 0.12, 1.0, -0.2, 0.4)
        tone(0.03, 57.0, 2.6, 0.22, 0.2, 0.8, 0.25, 0.5)
        tone(0.02, 62.0, 2.0, 0.12, 0.16, 0.6, -0.3, 0.6)
        // The shimmer: small high notes, closer together and higher as the front climbs.
        val from = 0.56
        val to = Spark.NAMED / 1000.0
        val ladder = doubleArrayOf(74.0, 76.0, 81.0, 78.0, 83.0, 86.0, 85.0, 88.0, 90.0, 93.0, 90.0, 95.0, 98.0)
        for ((i, note) in ladder.withIndex()) {
            val p = i / (ladder.size - 1.0)
            tone(from + (to - from) * (1 - (1 - p) * (1 - p) * 0.25 - (1 - p) * 0.75), note, 1.1, 0.045 + 0.05 * p, 0.03, 0.26, if (i % 2 == 0) -0.6 + 0.2 * p else 0.6 - 0.2 * p, 1.3)
        }
        // The chord on the name: D with its ninth, soft at the front of each note.
        val chord = listOf(62.0 to -0.1, 69.0 to 0.25, 74.0 to -0.35, 76.0 to 0.45, 78.0 to 0.1, 81.0 to -0.5)
        for ((i, c) in chord.withIndex()) {
            tone(to + i * 0.018, c.first, 3.6, 0.24 - i * 0.02, 0.05, 1.15, c.second, 0.9, sway = 0.0006)
            tone(to + i * 0.018, c.first + 12.04, 2.2, 0.05, 0.02, 0.5, -c.second, 1.0)
        }
        tone(to, 38.0, 3.2, 0.4, 0.08, 1.2, 0.0, 0.2)
        val room = Reverb(rate).apply { configure(0.8, 0.45) }
        var peak = 1e-6f
        for (i in 0 until n) {
            room.process(wet[i * 2], wet[i * 2 + 1])
            out[i * 2] += room.outL * 0.6f; out[i * 2 + 1] += room.outR * 0.6f
            peak = maxOf(peak, abs(out[i * 2]), abs(out[i * 2 + 1]))
        }
        val fade = rate * 6 / 10
        for (i in 0 until n) {
            val g = 0.62f / peak * ((n - i).toFloat() / fade).coerceAtMost(1f)
            out[i * 2] *= g; out[i * 2 + 1] *= g
        }
        return out
    }

    /** Makes the sound on a thread of its own, before the opening is up. */
    fun prepare(ctx: Context) {
        if (!Store.settings.look.sounds) return
        val app = ctx.applicationContext
        worker.execute {
            if (made != null) return@execute
            rate = SynthEngine.outputRate(app)
            made = render(rate)
        }
    }

    /** Plays it, in step with the light: [at] tells how far the light has come, asked when the sound is ready. */
    fun play(at: () -> Float) {
        val look = Store.settings.look
        if (!look.sounds) return
        Music.ensureHeard()
        val volume = look.soundVolume.coerceIn(0f, 1f)
        worker.execute {
            val s = made ?: return@execute
            made = null
            runCatching {
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(s.size * 4)
                    .build()
                t.write(s, 0, s.size, AudioTrack.WRITE_BLOCKING)
                t.setVolume(volume)
                val ms = at()
                if (ms > 0f) t.setPlaybackHeadPosition((ms / 1000f * rate).toInt().coerceIn(0, s.size / 2 - 1))
                t.play()
                track = t
            }.onFailure { Log.w("Tandem", "The opening's sound couldn't play", it) }
        }
    }

    /** Gone, faded in [ms]: the setup moves on, or Tandem leaves the screen. */
    fun leave(ms: Int = 500) = worker.execute {
        made = null
        val t = track ?: return@execute
        track = null
        runCatching {
            val v = Store.settings.look.soundVolume.coerceIn(0f, 1f)
            for (i in 9 downTo 0) { t.setVolume(v * i * i / 100f); Thread.sleep(ms / 10L) }
            t.stop(); t.release()
        }
    }
}
