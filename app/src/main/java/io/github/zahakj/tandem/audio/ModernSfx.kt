package io.github.zahakj.tandem.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The "Modern" pack: soft, short and quiet, like a current console's menu. Every sound is built from the same four
 * pieces, so they all sound like one instrument:
 *
 * - a tap: a 1-2 ms burst of band-passed noise, the "touch" of a button;
 * - a body: a low sine that drops a little in pitch, the soft "thock" under the tap;
 * - a tone: a sine with a whisper of FM at the very start (so it speaks, then turns pure), and a quick decay;
 * - air: a breath of noise swept through a band-pass, for panels and screens sliding.
 *
 * Tones come from one palette (D major with its 7th), the whole set is low-passed, and each sound is levelled to a
 * loudness target rather than to a peak, so a tap and a chime feel equally present.
 *
 * Studio, Glass and Air play the same gestures through another [Timbre]: lower and woodier, brighter and longer, or
 * breathier, so each is a whole set that hangs together rather than a filter on top.
 */
internal object ModernSfx {
    // The palette, in Hz.
    private const val D5 = 587.33; private const val E5 = 659.26; private const val Fs5 = 739.99; private const val A5 = 880.0
    private const val B5 = 987.77; private const val Cs6 = 1108.73; private const val D6 = 1174.66; private const val E6 = 1318.51
    private const val Fs6 = 1479.98; private const val A6 = 1760.0; private const val D7 = 2349.32
    private const val A4 = 440.0; private const val Gs4 = 415.30; private const val D4 = 293.66

    /**
     * How a pack voices the pieces: [pitch] scales every tone, [tap] the click's colour and [tapGain] its level,
     * [body] and [bodyGain] the thump, [decay] how long tones ring, [fm] their bite at the start, [air] the breaths,
     * [cutoff] the top of the sound, [room] the reverb and [level] the overall loudness (dB).
     */
    class Timbre(
        val pitch: Double = 1.0, val tap: Double = 1.0, val tapGain: Double = 1.0, val body: Double = 1.0, val bodyGain: Double = 1.0,
        val decay: Double = 1.0, val fm: Double = 1.0, val air: Double = 1.0, val cutoff: Double = 6200.0, val room: Double = 1.0,
        val level: Double = 0.0, val thud: Double = 0.0,
    ) {
        companion object {
            val MODERN = Timbre()
            // An octave down, darker tap, more thump, short and dry: felt on wood.
            val STUDIO = Timbre(pitch = 0.5, tap = 0.55, tapGain = 1.1, body = 0.75, bodyGain = 1.5, decay = 1.15, fm = 0.35, air = 0.7, cutoff = 3600.0, room = 0.5, level = 0.5)
            // A fifth up, a crisp bright tap, pure tones that ring out, more room.
            val GLASS = Timbre(pitch = 1.5, tap = 1.35, tapGain = 0.8, body = 1.4, bodyGain = 0.35, decay = 1.9, fm = 1.5, air = 0.8, cutoff = 9500.0, room = 2.6, level = -1.0)
            // Pure sines, a whisper of a tap, breaths doing most of the work, soft room.
            val AIR = Timbre(pitch = 1.0, tap = 0.7, tapGain = 0.35, body = 0.9, bodyGain = 0.5, decay = 1.4, fm = 0.0, air = 1.9, cutoff = 5000.0, room = 2.0)
            // A good keyboard's thock: the weight moved down to ~450–600 Hz (low enough to feel heavy, high enough
            // for a handheld's small speakers to play), a muffled click on top, tones an octave down in the same key,
            // a thud under every sound, nothing bright, almost no room.
            val THOCK = Timbre(pitch = 0.5, tap = 0.62, tapGain = 0.9, body = 0.38, bodyGain = 1.8, decay = 1.7, fm = 0.25, air = 0.5, cutoff = 3800.0, room = 0.35, level = 2.0, thud = 0.6)

            /** The timbre for [pack], or null for the packs made another way. */
            fun of(pack: SoundPack): Timbre? = when (pack) {
                SoundPack.Modern -> MODERN
                SoundPack.Studio -> STUDIO
                SoundPack.Glass -> GLASS
                SoundPack.Air -> AIR
                SoundPack.Thock -> THOCK
                else -> null
            }
        }
    }

    fun render(kind: Sfx, rate: Int, tm: Timbre = Timbre.MODERN): FloatArray {
        // Longer-ringing timbres get more room, except where length is a promise: the launch (the game starts) and the
        // D-pad sounds (held scrolling must never pile up). Nothing runs past two seconds.
        val fixed = kind == Sfx.Launch || kind == Sfx.Move || kind == Sfx.Key
        val b = Kit(rate, if (fixed) lengthOf(kind) else minOf(2.0, lengthOf(kind) * maxOf(1.0, tm.decay)), tm)
        when (kind) {
            // Navigation: a tap and a small body, done in under 50 ms so held D-pad scrolling never piles up.
            Sfx.Move -> { b.tap(0.0, 3600.0, 0.5); b.body(0.0, 1250.0, 0.55, 0.006) }
            Sfx.Key -> { b.tap(0.0, 4200.0, 0.55); b.body(0.0, 1600.0, 0.35, 0.004) }
            Sfx.Page -> { b.air(0.0, 0.075, 1800.0, 4200.0, 0.55, q = 1.1); b.tap(0.02, 3000.0, 0.35); b.body(0.02, 900.0, 0.4, 0.008) }
            Sfx.Select -> { b.tap(0.0, 3400.0, 0.7); b.body(0.0, 700.0, 0.5, 0.012); b.tone(0.004, A5, 0.55, 0.045); b.tone(0.022, E6, 0.32, 0.05) }
            Sfx.Back -> { b.tap(0.0, 2800.0, 0.6); b.body(0.0, 520.0, 0.5, 0.012); b.tone(0.004, E5, 0.5, 0.04, glide = -0.03) }
            Sfx.ToggleOn -> { b.tap(0.0, 3800.0, 0.6); b.tone(0.0, B5, 0.4, 0.022); b.tone(0.028, E6, 0.5, 0.045) }
            Sfx.ToggleOff -> { b.tap(0.0, 3000.0, 0.55); b.tone(0.0, E6, 0.3, 0.02); b.tone(0.028, B5, 0.45, 0.04) }
            Sfx.MenuOpen -> { b.air(0.0, 0.16, 700.0, 3400.0, 0.7); b.tone(0.07, D6, 0.4, 0.06); b.tone(0.1, A6, 0.22, 0.07) }
            Sfx.MenuClose -> { b.air(0.0, 0.14, 3000.0, 650.0, 0.6); b.tone(0.05, A5, 0.4, 0.05, glide = -0.02) }
            Sfx.Swap -> {
                // Two screens trading places: a breath down then up, and two tones that answer each other.
                b.air(0.0, 0.12, 2600.0, 700.0, 0.55); b.air(0.1, 0.14, 700.0, 3000.0, 0.55)
                b.tone(0.06, A5, 0.35, 0.05); b.tone(0.15, D6, 0.4, 0.07)
            }
            Sfx.Unwrap -> {
                // Silk drawn off, a soft knock as it drops, paper folding back, then one warm chord as the cover settles.
                b.air(0.02, 0.24, 5200.0, 1800.0, 0.34, q = 1.4); b.body(0.27, 340.0, 0.35, 0.03); b.tap(0.27, 2200.0, 0.22)
                b.air(0.38, 0.38, 1100.0, 4600.0, 0.5, q = 0.9)
                for ((i, t) in doubleArrayOf(0.40, 0.44, 0.51, 0.55, 0.63, 0.69).withIndex()) b.tap(t, 2600.0 + 420 * (i % 3), 0.2)
                b.tone(0.74, Fs5, 0.3, 0.07); b.tone(0.82, A5, 0.36, 0.2); b.tone(0.82, D5, 0.3, 0.24); b.tone(0.82, D6, 0.12, 0.16)
            }
            Sfx.UnwrapAll -> {
                b.air(0.0, 0.8, 900.0, 4800.0, 0.42, q = 0.9)
                for ((i, f) in doubleArrayOf(D5, Fs5, A5, B5, D6, Fs6).withIndex()) { b.tap(0.1 + i * 0.11, 2600.0 + 300 * i, 0.2); b.tone(0.16 + i * 0.11, f, 0.26 + i * 0.015, 0.055) }
                b.tone(0.86, A6, 0.22, 0.18); b.tone(0.86, D6, 0.34, 0.24); b.tone(0.86, D5, 0.28, 0.28)
            }
            Sfx.Error -> {
                // Two muted low notes a semitone apart: clearly "no", never harsh.
                b.tap(0.0, 1800.0, 0.45)
                b.tone(0.0, A4, 0.8, 0.06, fm = 0.4, harm = 0.3); b.tone(0.11, Gs4, 0.8, 0.08, fm = 0.4, harm = 0.3)
            }
            Sfx.Confirm -> {
                b.tap(0.0, 3400.0, 0.7); b.body(0.0, 600.0, 0.5, 0.015)
                b.tone(0.005, D6, 0.5, 0.11); b.tone(0.005, A6, 0.28, 0.1); b.tone(0.005, D5, 0.25, 0.12)
            }
            Sfx.Favorite -> {
                b.tap(0.0, 4200.0, 0.45)
                for ((i, f) in doubleArrayOf(D6, Fs6, A6, D7).withIndex()) b.tone(i * 0.038, f, 0.42 - i * 0.04, 0.09 + i * 0.03)
                b.air(0.08, 0.2, 5000.0, 7000.0, 0.18, q = 2.0)
            }
            Sfx.Toast -> { b.pop(0.0, 0.6); b.tone(0.02, A6, 0.25, 0.05) }
            Sfx.Found -> { b.tone(0.0, A6, 0.4, 0.025); b.tone(0.035, D7, 0.35, 0.035) }
            Sfx.Launch -> launch(b)
            Sfx.Achievement -> {
                b.tap(0.0, 3400.0, 0.5)
                b.tone(0.0, D5, 0.45, 0.06); b.tone(0.07, Fs5, 0.48, 0.06); b.tone(0.14, A5, 0.5, 0.07)
                for ((f, v) in listOf(D6 to 0.5, Fs6 to 0.32, A6 to 0.3, Cs6 * 2 to 0.18)) b.tone(0.22, f, v, 0.32)
                b.body(0.22, 300.0, 0.35, 0.06)
                b.air(0.2, 0.5, 4000.0, 7000.0, 0.15, q = 2.0)
            }
            Sfx.SaverIn -> { b.tone(0.0, A5, 0.35, 0.25); b.tone(0.16, Fs5, 0.33, 0.25); b.tone(0.32, D5, 0.35, 0.4); b.tone(0.32, A4, 0.2, 0.4) }
            Sfx.SaverOut -> { b.tap(0.0, 3200.0, 0.4); b.tone(0.0, D5, 0.35, 0.08); b.tone(0.06, Fs5, 0.38, 0.08); b.tone(0.12, A5, 0.42, 0.18) }
        }
        // Timbres with a thud put one under every sound that has no weight of its own yet (navigation already does).
        if (tm.thud > 0 && kind !in setOf(Sfx.Move, Sfx.Key, Sfx.Page, Sfx.SaverIn)) b.thud(0.0, tm.thud)
        return b.finish(levelDb(kind) + tm.level, (if (kind == Sfx.Launch) 0.06 else 0.035) * tm.room)
    }

    /**
     * The launch sting, about half a second: a breath of air rises while a soft three-note figure climbs into an open
     * chord over a low bloom, then everything decays on its own (no hold, no tail to be cut off by the game).
     */
    private fun launch(b: Kit) {
        b.tap(0.0, 3200.0, 0.6)
        b.body(0.0, 220.0, 0.7, 0.06)
        b.air(0.0, 0.24, 500.0, 4200.0, 0.5)
        b.tone(0.0, D5, 0.38, 0.05)
        b.tone(0.055, A5, 0.42, 0.05)
        b.tone(0.11, D6, 0.46, 0.06)
        // The open chord: D, A, E on top (a sus2 colour that sounds like "go" rather than "the end").
        b.tone(0.165, D6, 0.45, 0.1)
        b.tone(0.165, A6, 0.3, 0.09)
        b.tone(0.17, E6 * 2, 0.12, 0.06)
        b.tone(0.165, D4, 0.3, 0.1)
    }

    private fun lengthOf(kind: Sfx): Double = when (kind) {
        Sfx.Move, Sfx.Key -> 0.05
        Sfx.Page -> 0.1
        Sfx.Found -> 0.16
        Sfx.Select, Sfx.Back, Sfx.ToggleOn, Sfx.ToggleOff, Sfx.Toast -> 0.22
        Sfx.MenuOpen, Sfx.MenuClose -> 0.32
        Sfx.Error, Sfx.Swap -> 0.42
        Sfx.Confirm -> 0.5
        Sfx.Unwrap -> 1.2
        Sfx.UnwrapAll -> 1.3
        Sfx.Favorite -> 0.6
        Sfx.Launch -> 0.62
        Sfx.SaverOut -> 0.7
        Sfx.Achievement -> 1.4
        Sfx.SaverIn -> 1.5
    }

    /** Loudness (dB, loudest 30 ms) of each sound: navigation whispers, celebrations speak up a little. */
    private fun levelDb(kind: Sfx): Double = when (kind) {
        Sfx.Move, Sfx.Key, Sfx.Found -> -23.0
        Sfx.Page -> -22.0
        Sfx.SaverIn, Sfx.SaverOut -> -21.0
        Sfx.Select, Sfx.Back, Sfx.ToggleOn, Sfx.ToggleOff, Sfx.Toast, Sfx.MenuOpen, Sfx.MenuClose, Sfx.Swap, Sfx.Unwrap, Sfx.UnwrapAll -> -19.0
        Sfx.Error -> -18.0
        Sfx.Confirm, Sfx.Favorite, Sfx.Launch, Sfx.Achievement -> -16.0
    }

    /** Peak ceiling for every sound (-4.4 dBFS), whatever its loudness target. */
    private const val PEAK = 0.6f

    /** A mono buffer and the four building blocks. */
    private class Kit(val rate: Int, seconds: Double, val tm: Timbre) {
        val data = FloatArray((seconds * rate).toInt())
        private val noise = Noise(0x7A9D)

        private fun idx(t: Double) = (t * rate).toInt()

        /** A noise burst through a band-pass at [center]: the click of a button. */
        fun tap(at: Double, center0: Double, vel0: Double, tau: Double = 0.0011) {
            val center = center0 * tm.tap
            val vel = vel0 * tm.tapGain
            val bp = Svf().apply { set(center, 1.3, rate) }
            val start = idx(at)
            for (i in 0 until idx(tau * 9)) {
                val k = start + i
                if (k >= data.size) break
                val t = i.toDouble() / rate
                data[k] += (bp.bp(noise.next()) * env(t, 0.0002, tau) * vel * 1.6).toFloat()
            }
        }

        /** A keycap bottoming out: a muffled click and a ~460 Hz knock that drops a little as it dies. */
        fun thud(at: Double, vel: Double) {
            tap(at, 2200.0 / tm.tap, 0.45 * vel / tm.tapGain)
            val start = idx(at)
            var ph = 0.0
            for (i in 0 until idx(0.016 * 7)) {
                val k = start + i
                if (k >= data.size) break
                val t = i.toDouble() / rate
                ph += 460.0 * (1 + 0.4 * exp(-t / 0.005)) / rate
                data[k] += (sin(2 * PI * ph) * env(t, 0.0008, 0.016) * vel).toFloat()
            }
        }

        /** A sine that starts a little sharp and settles: the soft weight under a tap. */
        fun body(at: Double, f0: Double, vel0: Double, tau0: Double) {
            val f = f0 * tm.body
            val vel = vel0 * tm.bodyGain
            val tau = tau0 * tm.decay
            val start = idx(at)
            var ph = 0.0
            for (i in 0 until idx(tau * 7)) {
                val k = start + i
                if (k >= data.size) break
                val t = i.toDouble() / rate
                ph += f * (1 + 0.35 * exp(-t / 0.004)) / rate
                data[k] += (sin(2 * PI * ph) * env(t, 0.0008, tau) * vel).toFloat()
            }
        }

        /**
         * A short tone: FM brightness at the start that fades within ~10 ms, then a pure sine decaying over [tau].
         * [harm] adds a soft 2nd partial (for low notes, so they read on small speakers); [glide] bends the pitch by
         * that fraction over the note.
         */
        fun tone(at: Double, f0: Double, vel: Double, tau0: Double, fm: Double = 0.8, harm: Double = 0.0, glide: Double = 0.0) {
            val f = f0 * tm.pitch
            val tau = tau0 * tm.decay
            val start = idx(at)
            var pc = 0.0
            var pm = 0.0
            for (i in 0 until idx(0.004 + tau * 6.5)) {
                val k = start + i
                if (k >= data.size) break
                val t = i.toDouble() / rate
                val fr = f * (1 + glide * (1 - exp(-t / (tau * 0.8))))
                pc += fr / rate; pm += fr * 2 / rate
                if (pc >= 1) pc -= 1
                if (pm >= 1) pm -= 1
                val index = fm * tm.fm * exp(-t / 0.009)
                val s = sin(2 * PI * pc + index * sin(2 * PI * pm)) + harm * sin(4 * PI * pc) * exp(-t / (tau * 0.6))
                data[k] += (s * env(t, 0.0025, tau) * vel).toFloat()
            }
        }

        /** Noise swept from [from] to [to] Hz through a band-pass, swelling quickly and fading slowly. */
        fun air(at: Double, len: Double, from: Double, to: Double, vel0: Double, q: Double = 0.9) {
            val vel = vel0 * tm.air
            val bp = Svf()
            val start = idx(at)
            val n = idx(len)
            for (i in 0 until n) {
                val k = start + i
                if (k >= data.size) break
                val p = i.toDouble() / n
                if (i % 16 == 0) bp.set(from * (to / from).pow(p), q, rate)
                val peak = 0.35
                val e = if (p < peak) sin(PI / 2 * p / peak).pow(2) else cos(PI / 2 * (p - peak) / (1 - peak)).pow(2)
                data[k] += (bp.bp(noise.next()) * e * vel * 0.9).toFloat()
            }
        }

        /** A rounded upward "pop" for notifications. */
        fun pop(at: Double, vel: Double) {
            val start = idx(at)
            var ph = 0.0
            for (i in 0 until idx(0.07)) {
                val k = start + i
                if (k >= data.size) break
                val t = i.toDouble() / rate
                ph += (420.0 + 360.0 * (1 - exp(-t / 0.01))) / rate
                data[k] += (sin(2 * PI * ph) * env(t, 0.002, 0.018) * vel).toFloat()
            }
        }

        /**
         * Low-passes the whole sound (nothing glassy above ~6 kHz), adds a touch of room, removes DC, eases the last
         * 8 ms (30 ms for longer sounds) to silence and sets the level: loudness to [db], but never a peak over [PEAK].
         */
        fun finish(db: Double, room: Double): FloatArray {
            val rv = Reverb(rate).apply { configure(0.25, 0.6) }
            val lp = Svf().apply { set(tm.cutoff, 0.7, rate) }
            val hp = OnePole().apply { set(60.0, rate) }
            for (i in data.indices) {
                val x = data[i]
                rv.process(x, x)
                data[i] = hp.hp(lp.lp(x + ((rv.outL + rv.outR) * 0.5f * room).toFloat()))
            }
            val fade = minOf(data.size, rate * (if (data.size > rate * 3 / 10) 30 else 8) / 1000)
            for (i in 0 until fade) { val x = i.toFloat() / fade; data[data.size - 1 - i] *= x * x }
            val loud = loudness(data, rate)
            var g = 10.0.pow(db / 20) / loud.coerceAtLeast(1e-6)
            var peak = 1e-6f
            for (s in data) peak = maxOf(peak, abs(s))
            g = minOf(g, PEAK / peak.toDouble())
            for (i in data.indices) data[i] = (data[i] * g).toFloat()
            return data
        }

        private fun env(t: Double, attack: Double, tau: Double): Double = when {
            t < 0 -> 0.0
            t < attack -> 0.5 - 0.5 * cos(PI * t / attack)
            else -> exp(-(t - attack) / tau)
        }
    }

    /** RMS of the loudest 30 ms window. */
    fun loudness(data: FloatArray, rate: Int): Double {
        val w = (rate * 0.03).toInt().coerceAtMost(data.size).coerceAtLeast(1)
        var sum = 0.0
        for (i in 0 until w) sum += data[i] * data[i]
        var best = sum
        for (i in w until data.size) {
            sum += data[i] * data[i] - data[i - w] * data[i - w]
            if (sum > best) best = sum
        }
        return sqrt(best.coerceAtLeast(0.0) / w)
    }

    fun dbfs(x: Double): Double = 20 * log10(x.coerceAtLeast(1e-9))
}
