package io.github.zahakj.tandem.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The short tune for good news: in the key of the soundtrack it rings over, soft at both ends, and laid over the music
 * without stopping it. With TANDEM_MUSIC_OUT set to a folder, [heard] also writes the tune there
 * as WAVs, alone and over each soundtrack, with a table of what was measured.
 */
class GoodNewsTest {
    private val rate = 48000
    private val out = System.getenv("TANDEM_MUSIC_OUT")?.let { File(it, "good-news").apply { mkdirs() } }
    /** The soundtracks it rings over, each with its tune. */
    private val tunes = Tracks.songs.map { it to Tracks.jingle(it) }

    private fun db(x: Double) = 20 * log10(maxOf(x, 1e-9))
    private fun peak(d: FloatArray, from: Int = 0, to: Int = d.size / 2): Float { var m = 0f; for (i in from * 2 until to * 2) m = maxOf(m, abs(d[i])); return m }
    private fun rms(d: FloatArray, from: Int, to: Int): Double { var s = 0.0; for (i in from * 2 until to * 2) s += d[i] * d[i]; return db(sqrt(s / ((to - from) * 2))) }
    /** The third difference: music is smooth in it, a click is not. */
    private fun edge(d: FloatArray, from: Int, to: Int): Float {
        var m = 0f
        for (i in maxOf(0, from) * 2 until minOf(d.size - 6, to * 2)) m = maxOf(m, abs(d[i + 6] - 3 * d[i + 4] + 3 * d[i + 2] - d[i]))
        return m
    }

    private fun alone(tune: Song, seconds: Double): FloatArray {
        val p = Player(tune, rate, seed = 7)
        val d = FloatArray((seconds * rate).toInt() / 64 * 64 * 2)
        val b = FloatArray(128)
        for (i in 0 until d.size step 128) { p.render(b, 64); b.copyInto(d, i) }
        return d
    }

    /** [seconds] of [music] as the engine plays it, with [tune] (if any) asked for at [at]; and the frame it began. */
    private fun laid(music: Song, tune: Song?, at: Double, seconds: Double): Pair<FloatArray, Int> {
        val n = 1024
        val p = Player(music, rate, seed = 7)
        val over = Over(rate, n)
        val d = FloatArray((seconds * rate).toInt() / n * n * 2)
        val b = FloatArray(n * 2)
        var began = -1
        for (f in 0 until d.size / 2 step n) {
            if (tune != null && began < 0 && f >= at * rate) { val w = Over.lead(p); over.start(Player(tune, rate, seed = 7), w); began = f + w }
            p.render(b, n)
            over.mix(b, n)
            b.copyInto(d, f * 2)
        }
        return d to began
    }

    /** In the soundtrack's key, never a note that rubs against a chord it may meet, and never one of the retro waves. */
    @Test fun belongsToTheMusic() {
        assertEquals(mapOf("cloud" to 2, "lamp" to 8, "shore" to 4, "plaza" to 10, "terrace" to 7), Tracks.songs.associate { it.id to GoodNews.key(it) })
        for ((s, tune) in tunes) {
            val t = Compiler.compile(tune)
            assertTrue(tune.oneShot)
            assertTrue("over ${s.id} lasts ${tune.seconds} s", tune.seconds in 2.0..4.0)
            assertTrue("over ${s.id} keeps its beat", tune.bpm == s.bpm || tune.bpm == 2 * s.bpm)
            val scale = listOf(0, 2, 4, 7, 9).map { (it + GoodNews.key(s)) % 12 }
            val low = t.events.minOf { it.note }
            val chords = Compiler.compile(s).chords.distinctBy { it.name }
            for (e in t.events) {
                assertTrue("over ${s.id}: ${e.note} is out of its key", e.note % 12 in scale)
                // The note a semitone over one of the chord's is the one that grates; only the floor may be the keynote.
                if (e.note != low) for (c in chords) assertFalse("over ${s.id}: ${e.note} rubs against ${c.name}", (e.note + 11) % 12 in c.tones)
            }
            val retro = setOf(Osc.Pulse, Osc.Saw, Osc.ChipTriangle, Osc.Noise, Osc.Marimba, Osc.Glockenspiel, Osc.MusicBox)
            for (p in tune.parts) {
                assertTrue("over ${s.id}: ${p.name}", p.kit == null && p.patch!!.osc !in retro)
                assertTrue("over ${s.id}: ${p.name} starts hard", p.patch!!.attack >= 0.006)
            }
        }
    }

    /** New games, an achievement and somebody bumped into, and nothing else, ring the tune. */
    @Test fun onlyForGoodNews() {
        val main = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        fun callers(what: String) = main.walk().filter { it.extension == "kt" }
            .flatMap { f -> f.readLines().filter { l -> what in l && "fun " !in l }.map { f.name } }.toList().groupingBy { it }.eachCount()
        assertEquals(mapOf("App.kt" to 1), callers("Music.jingle()"))
        assertEquals(mapOf("PlazaScreen.kt" to 3, "RaUnlocks.kt" to 1, "SteamUi.kt" to 1), callers("Sounds.goodNews()"))
    }

    /** The music goes on: as it was until the tune is asked for and again once the tune is over, and never under [Over.LOW] between. */
    @Test fun theMusicGoesOnUnderIt() {
        for ((s, tune) in tunes) {
            val (plain, _) = laid(s, null, 0.0, 26.0)
            val (with, began) = laid(s, tune, 9.0, 26.0)
            val asked = began - (1.1 * rate).toInt()
            assertTrue(s.id, (0 until asked * 2).all { plain[it] == with[it] })
            val end = plain.size / 2
            assertTrue("${s.id}: it isn't over", (end - 2 * rate until end).all { plain[it * 2] == with[it * 2] })
            // On the beat.
            val beat = 60.0 / s.bpm * rate * (if (s.bpm < 80) 0.5 else 1.0)
            val off = began % beat
            assertTrue("${s.id}: $off frames off the beat", minOf(off, beat - off) < 64)
            // No click: nowhere sharper than the music and the tune are by themselves.
            val bare = alone(tune, 6.0)
            val most = edge(plain, 0, end) + edge(bare, 0, bare.size / 2)
            assertTrue("${s.id} clicks", edge(with, asked, end) <= most)
            // The music under it: what is left when the tune is taken off is the music, a little quieter.
            val b = FloatArray(1024 * 2)
            val p = Player(tune, rate, seed = 7)
            val rest = with.copyOf()
            var i = began
            while (i + 1024 <= end) { p.render(b, 1024); for (k in b.indices) rest[i * 2 + k] -= b[k]; i += 1024 }
            val under = rms(rest, began + rate, began + 2 * rate) - rms(plain, began + rate, began + 2 * rate)
            assertEquals("${s.id} steps back by", 20 * log10(Over.LOW).toDouble(), under, 0.3)
        }
    }

    /** From nothing, and back to nothing over seconds. */
    @Test fun softAtBothEnds() {
        for ((s, tune) in tunes) {
            val d = alone(tune, 12.0)
            assertTrue("${s.id}: ${peak(d, 0, rate / 1000)} in the first millisecond", peak(d, 0, rate / 1000) < 0.02f)
            val last = (tune.seconds * rate).toInt()
            assertTrue("${s.id} is cut off", rms(d, last, last + rate / 2) > -50)
            assertTrue("${s.id} goes on", rms(d, 11 * rate, 12 * rate) < -80)
        }
    }

    /** As loud as the music it joins, and with the achievement's own sound on top of both still under full scale. */
    @Test fun levels() {
        for ((s, tune) in tunes) {
            val (plain, _) = laid(s, null, 0.0, 26.0)
            val (with, began) = laid(s, tune, 9.0, 26.0)
            val step = rms(with, began, began + 3 * rate) - rms(plain, 0, plain.size / 2)
            assertTrue("${s.id} is $step dB louder with it", step in -1.5..3.0)
            assertTrue("${s.id} peaks at ${peak(with)}", peak(with) < 0.708f)
            for (pack in SoundPack.entries) {
                val sfx = SfxSynth.render(pack, Sfx.Achievement, rate)
                val at = 9 * rate
                var most = 0f
                // At the volumes Tandem starts with, twice over.
                for (i in sfx.indices) for (c in 0..1) most = maxOf(most, abs(sfx[i] + with[(at + i) * 2 + c] * 0.8f))
                assertTrue("${s.id} with ${pack.id} peaks at $most", most < 1f)
            }
        }
    }

    /** Processor time in milliseconds for the whole of a tune, until it has rung out: the least of a few runs. */
    private fun cost(tune: Song, seconds: Double): Double {
        // This thread's own time (by name: it isn't on Android's class path), else the clock.
        val bean = runCatching { Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null) }.getOrNull()
        val read = bean?.let { runCatching { Class.forName("java.lang.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime") }.getOrNull() }
        fun now(): Long = read?.invoke(bean) as Long? ?: System.nanoTime()
        val b = FloatArray(1024 * 2)
        var best = Double.MAX_VALUE
        repeat(8) {
            val p = Player(tune, rate, seed = 7)
            val t0 = now()
            var left = (seconds * rate).toInt()
            while (left > 0) { p.render(b, 1024); left -= 1024 }
            best = minOf(best, (now() - t0) / 1e6)
        }
        return best
    }

    /** How long a tune sounds: until [Over] lets it go. */
    private fun rings(d: FloatArray): Double { var i = d.size - 1; while (i > 0 && abs(d[i]) < Over.SILENT) i--; return i / 2.0 / rate }

    /** What it costs for the few seconds it rings, next to the soundtracks; build/test-results/music/good-news-cost.txt. */
    @Test fun lightOnTheProcessor() {
        cost(Tracks.of("lamp"), 10.0)
        val music = Tracks.songs.associate { it.id to cost(it, 10.0) / 10 }
        val rung = tunes.associate { (s, tune) -> val sec = rings(alone(tune, 14.0)); s.id to (sec to cost(tune, sec)) }
        val report = music.entries.joinToString("") { (id, ms) ->
            "%-8s %.2f ms a second".format(id, ms) + (rung[id]?.let { (sec, all) -> "; the tune rings %.1f s, %.1f ms in all (%.2f ms a second)".format(sec, all, all / sec) } ?: "; no tune") + "\n"
        }
        println(report)
        File("build/test-results/music").apply { mkdirs() }.resolve("good-news-cost.txt").writeText(report)
        // For a few seconds no more than about the dearest soundtrack again.
        for ((id, c) in rung) assertTrue("the tune over $id costs ${c.second / c.first} ms a second, Lamp ${music["lamp"]}", c.second / c.first < music.getValue("lamp") * 1.6)
    }

    // --- To hear and to measure ------------------------------------------------------------------------------------

    /** Where the energy lies: the spectrum's centre in Hz, and the share over 4 kHz in dB, over the first three seconds. */
    private fun spectrum(d: FloatArray): Pair<Double, Double> {
        val n = 8192
        var total = 0.0; var weighted = 0.0; var high = 0.0
        for (at in 0 until minOf(3 * rate, d.size / 2 - n) step n / 2) {
            val re = DoubleArray(n) { (d[(at + it) * 2] + d[(at + it) * 2 + 1]) * 0.5 * (0.5 - 0.5 * cos(2 * PI * it / n)) }
            val im = DoubleArray(n)
            fft(re, im)
            for (k in 1 until n / 2) { val e = re[k] * re[k] + im[k] * im[k]; val f = k.toDouble() * rate / n; total += e; weighted += e * f; if (f > 4000) high += e }
        }
        return weighted / total to 10 * log10(maxOf(high / total, 1e-12))
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) { var bit = n shr 1; while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }; j = j or bit; if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b } }
        var len = 2
        while (len <= n) {
            for (i in 0 until n step len) for (k in 0 until len / 2) {
                val c = cos(-2 * PI * k / len); val s = sin(-2 * PI * k / len)
                val a = i + k; val b = a + len / 2
                val x = re[b] * c - im[b] * s; val y = re[b] * s + im[b] * c
                re[b] = re[a] - x; im[b] = im[a] - y; re[a] += x; im[a] += y
            }
            len *= 2
        }
    }

    /** Milliseconds from a hundredth to nine tenths of the first note's top (the highest 10 ms in its first 200). */
    private fun rise(d: FloatArray): Double {
        val w = rate / 1000
        val e = DoubleArray(240) { rms(d, it * w, it * w + 5 * w).let { x -> Math.pow(10.0, x / 20) } }
        val top = e.max()
        return (e.indexOfFirst { it >= top * 0.9 } - e.indexOfFirst { it >= top * 0.01 }).toDouble()
    }

    @Test fun heard() {
        val dir = out ?: return
        val lines = ArrayList<String>()
        fun tell(name: String, d: FloatArray) {
            val (centre, high) = spectrum(d)
            lines += "%-9s peak %6.1f dB, loudest 0.4 s %6.1f dB, centre %5.0f Hz, over 4 kHz %6.1f dB, rise %3.0f ms, rings %.1f s".format(
                name, db(peak(d).toDouble()), (0 until d.size / 2 - rate * 2 / 5 step rate / 10).maxOf { rms(d, it, it + rate * 2 / 5) }, centre, high, rise(d), rings(d))
        }
        for ((s, tune) in tunes) {
            val bare = alone(tune, 14.0)
            tell(s.id, bare)
            if (s.id == Tracks.DEFAULT) wav(File(dir, "new-alone.wav"), bare.copyOf(14 * rate))
            val (d, began) = laid(s, tune, 16.0, 26.0)
            wav(File(dir, "new-${s.id}.wav"), cut(d, began - (2.2 * rate).toInt(), began + (7.6 * rate).toInt()))
            val (plain, _) = laid(s, null, 0.0, 26.0)
            lines += "  over it: peak %5.1f dB; the music %6.2f dB before, %6.2f dB with the tune; %6.2f dB without it then, %6.2f dB on average".format(
                db(peak(d).toDouble()), rms(d, began - 3 * rate, began - rate), rms(d, began, began + 3 * rate), rms(plain, began, began + 3 * rate), rms(plain, 0, plain.size / 2))
        }
        println(lines.joinToString("\n"))
        File(dir, "measured.txt").writeText(lines.joinToString("\n") + "\n")
    }

    /** The frames from [from] until [to], with half a second of fade at both ends. */
    private fun cut(d: FloatArray, from: Int, to: Int): FloatArray {
        val o = d.copyOfRange(from * 2, minOf(to * 2, d.size))
        val n = o.size / 2
        for (i in 0 until rate / 2) { val g = i / (rate / 2f); for (c in 0..1) { o[i * 2 + c] *= g; o[(n - 1 - i) * 2 + c] *= g } }
        return o
    }

    private fun wav(file: File, d: FloatArray) {
        val b = ByteBuffer.allocate(44 + d.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + d.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16)
        b.put("data".toByteArray()).putInt(d.size * 2)
        for (x in d) b.putShort((x.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort())
        file.writeBytes(b.array())
    }
}
