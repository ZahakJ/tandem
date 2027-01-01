package io.github.zahakj.tandem.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** The calm soundtracks (Air.kt): slow, in tune, without knocks, and round their loops without a click. */
class AirTest {
    private val rate = 48000

    @Test fun slowChordsAndNothingStruckHard() {
        assertEquals(listOf("cloud", "lamp", "shore"), Air.all.map { it.id })
        for (s in Air.all) {
            assertTrue("${s.id} is ${s.seconds} s", s.seconds in 60.0..90.0)
            assertTrue("${s.id} has drums", s.parts.all { it.kit == null })
            val mallets = setOf(Osc.Marimba, Osc.Kalimba, Osc.Vibes, Osc.MusicBox, Osc.Glockenspiel, Osc.Pluck)
            assertTrue("${s.id} has mallets", s.parts.none { it.patch!!.osc in mallets })
        }
    }

    /** Every note belongs to the chord it sounds over, and no two held together rub (a semitone or a flat ninth). */
    @Test fun theChordsAreWhatIsWritten() {
        for (s in Air.all) {
            val t = Compiler.compile(s)
            val notes = t.events.filter { s.parts[it.part].patch!!.osc != Osc.Noise }
            for (e in notes) {
                val c = t.chords[e.start.toInt()]
                assertTrue("${s.id}: ${e.note} at ${e.start} is not in ${c.name}", e.note % 12 in c.tones || e.note % 12 == c.bass)
            }
            for (a in notes) for (b in notes) {
                val together = minOf(a.start + a.len, b.start + b.len) - maxOf(a.start, b.start)
                if (together > 1) assertTrue("${s.id}: ${a.note} against ${b.note} at ${b.start}", b.note - a.note != 1 && b.note - a.note != 13)
            }
        }
    }

    /** About as loud as each other, far from clipping, and nothing at the seam that is not everywhere else. */
    @Test fun levelAndSeam() {
        for (s in Air.all) {
            val p = Player(s, rate, seed = 7)
            val frames = ((p.lengthSeconds + 10) * rate).toInt() / 64 * 64
            val d = FloatArray(frames * 2)
            val block = FloatArray(128)
            var seam = 0
            for (i in 0 until frames step 64) {
                p.render(block, 64)
                block.copyInto(d, i * 2)
                if (seam == 0 && p.loops == 1) seam = i
            }
            assertTrue("${s.id} never looped", seam > 0)
            var sum = 0.0
            for (x in d) sum += x * x
            val rms = 20 * log10(sqrt(sum / d.size))
            assertTrue("${s.id} is at $rms dB", rms in -28.0..-22.0)
            assertTrue("${s.id} peaks at ${d.maxOf { abs(it) }}", d.maxOf { abs(it) } < 0.5f)
            // The third difference: music is smooth in it, a click is not.
            fun edge(i: Int) = abs(d[i + 6] - 3 * d[i + 4] + 3 * d[i + 2] - d[i])
            fun most(from: Int, to: Int): Float { var m = 0f; for (i in from * 2 until to * 2) m = maxOf(m, edge(i)); return m }
            assertTrue("${s.id} clicks at its seam", most(seam - 96, seam + 160) <= most(seam - 8 * rate, seam - 96) * 1.05f)
        }
    }

    /** Each can be chosen, has its line on the card, and the two that were only sketches are gone. */
    @Test fun amongTheSoundtracks() {
        assertTrue(Air.all.all { it.id in Tracks.ids && it.moodRes != 0 })
        assertEquals(3, Air.all.map { it.moodRes }.toSet().size)
        assertTrue(Tracks.ids.none { it == "window" || it == "hover" })
    }

    /** The third difference: music is smooth in it, a click is not. */
    private fun edge(d: FloatArray, from: Int, to: Int): Float {
        var m = 0f
        for (i in maxOf(0, from) * 2 until minOf(d.size - 6, to * 2)) m = maxOf(m, abs(d[i + 6] - 3 * d[i + 4] + 3 * d[i + 2] - d[i]))
        return m
    }

    /**
     * Music as the engine plays it (ui/SoundEngine.kt): [from] swells in from silence, plays, fades out for [to],
     * which swells in, and that fades to silence when the music stops (sleep, a game).
     */
    private class Played(val d: FloatArray, /** The change was asked for. */ val change: Int, /** The new song began. */ val began: Int, /** The stop was asked for. */ val stop: Int)

    private fun played(from: Song, to: Song, volume: Float = 0.4f): Played {
        val block = 1024
        val fade = Fade()
        val out = ArrayList<FloatArray>()
        var p = Player(from, rate, seed = 7)
        fun run(seconds: Double, want: Float, until: () -> Boolean = { false }) {
            var left = (seconds * rate).toInt()
            while (left > 0 && !until()) {
                val b = FloatArray(block * 2)
                p.render(b, block)
                fade.apply(b, block, want, 0.6f, rate)
                out += b
                left -= block
            }
        }
        // Far enough into the first for every part to be sounding when the change comes.
        run(14.0, volume)
        val change = out.size * block
        run(5.0, 0f) { fade.gain <= 0f }
        val began = out.size * block
        p = Player(to, rate, seed = 7)
        run(14.0, volume)
        val stop = out.size * block
        run(5.0, 0f) { fade.gain <= 0f }
        assertEquals(0f, fade.gain)
        val d = FloatArray(out.size * block * 2)
        out.forEachIndexed { i, b -> b.copyInto(d, i * block * 2) }
        return Played(d, change, began, stop)
    }

    /** Starting, changing to another song and stopping are swells and fades: nothing sharper than the music itself. */
    @Test fun startsChangesAndStopsSoftly() {
        val songs = Tracks.songs
        for (a in Air.all) for (b in songs) for ((from, to) in listOf(a to b, b to a)) {
            if (from == to || from !in Air.all && to !in Air.all) continue
            val played = played(from, to)
            val d = played.d; val change = played.change; val gone = played.began; val stop = played.stop
            val name = "${from.id} to ${to.id}"
            val frames = d.size / 2
            fun peak(a: Int, b: Int): Float { var m = 0f; for (i in a * 2 until b * 2) m = maxOf(m, abs(d[i])); return m }
            // From silence: nothing in the first sample, next to nothing in the first hundredth of a second.
            // (After a hundredth of a second the swell has let a sixtieth of the volume through.)
            assertEquals(name, 0f, d[0], 1e-6f)
            assertTrue("$name starts at ${peak(0, rate / 100)}", peak(0, rate / 100) < 0.005f)
            // To silence: the last block ends on nothing. From a volume of 0.4 the fade takes 0.4 of its 0.6 s, a
            // quarter of a second: neither cut off nor left hanging.
            val quarter = (0.2 * rate).toInt()..(0.3 * rate).toInt()
            assertTrue("$name ends at ${peak(frames - 64, frames)}", peak(frames - 64, frames) < 0.0005f)
            assertTrue("$name stopped in ${frames - stop} frames", frames - stop in quarter)
            // The change: the old song fades as quickly, the new one comes from nothing, and no moment of the fades,
            // the change or the stop is sharper than the two songs at full volume are anyway.
            assertTrue("$name changed in ${gone - change} frames", gone - change in quarter)
            assertTrue("$name: ${peak(gone - 48, gone + 48)} at the change", peak(gone - 48, gone + 48) < 0.005f)
            val music = maxOf(edge(d, rate, change), edge(d, gone + rate, stop))
            assertTrue("$name clicks at its start", edge(d, 0, rate) <= music)
            assertTrue("$name clicks at the change", edge(d, change - 96, gone + rate) <= music)
            assertTrue("$name clicks at its stop", edge(d, stop - 96, frames) <= music)
        }
    }

    /** Processor time for a second of music, in milliseconds: the least of a few runs over [seconds] of the song. */
    private fun cost(song: Song, seconds: Int = 40): Double {
        // This thread's processor time: the JVM's own count (not on Android's class path, so by name), else the clock.
        val bean = runCatching { Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null) }.getOrNull()
        val read = bean?.let { b -> runCatching { Class.forName("java.lang.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime") }.getOrNull()?.let { m -> { m.invoke(b) as Long } } }
        fun now(): Long = read?.invoke() ?: System.nanoTime()
        val buf = FloatArray(1024 * 2)
        var best = Double.MAX_VALUE
        repeat(4) {
            val p = Player(song, rate, seed = 7)
            val t0 = now()
            var left = seconds * rate
            while (left > 0) { p.render(buf, 1024); left -= 1024 }
            best = minOf(best, (now() - t0) / 1e6 / seconds)
        }
        return best
    }

    /** How many notes sound at once on average over two passes of [song]. */
    private fun sounding(song: Song): Double {
        val p = Player(song, rate, seed = 7)
        @Suppress("UNCHECKED_CAST")
        val voices = Player::class.java.getDeclaredField("voices").apply { isAccessible = true }.get(p) as Array<Voice>
        val buf = FloatArray(1024 * 2)
        var sum = 0L
        var blocks = 0
        var left = (p.lengthSeconds * 2 * rate).toInt()
        while (left > 0) { p.render(buf, 1024); sum += voices.count { it.active }; blocks++; left -= 1024 }
        return sum.toDouble() / blocks
    }

    private fun <T> theLongWay(run: () -> T): T { Synth.reference = true; try { return run() } finally { Synth.reference = false } }

    /**
     * The synthesizer's shortcuts (a loop of its own for the plain oscillators, and what only depends on the patch
     * worked out once a note instead of every block, no echo where none is heard) change nothing: every soundtrack
     * and the jingle come out sample for sample as the long way does, for more than a pass, so the seam and the
     * variations are in it.
     */
    @Test fun theShortcutsChangeNothing() {
        for (s in Tracks.songs + Tracks.songs.map(Tracks::jingle)) {
            fun render(): FloatArray {
                val p = Player(s, rate, seed = 7)
                val frames = ((if (s.oneShot) p.lengthSeconds + 2 else p.lengthSeconds * 1.25) * rate).toInt() / 64 * 64
                val d = FloatArray(frames * 2)
                val block = FloatArray(128)
                for (i in 0 until frames step 64) { p.render(block, 64); block.copyInto(d, i * 2) }
                return d
            }
            val short = render()
            val long = theLongWay { render() }
            val first = short.indices.firstOrNull { short[it] != long[it] }
            assertTrue("${s.id} differs at sample $first: ${first?.let { short[it] }} for ${first?.let { long[it] }}", first == null)
            assertTrue("${s.id} is silent", short.any { abs(it) > 0.01f })
        }
    }

    /**
     * What each soundtrack costs to play, next to Plaza, and what it cost the long way. Written to
     * build/test-results/music/cost.txt.
     */
    @Test fun costNextToPlaza() {
        cost(Tracks.of("plaza"), 10)
        theLongWay { cost(Tracks.of("plaza"), 10) }
        val costs = Tracks.songs.associate { it.id to cost(it) }
        val before = theLongWay { Tracks.songs.associate { it.id to cost(it) } }
        val plaza = costs.getValue("plaza")
        val report = costs.entries.joinToString("\n") { (id, ms) ->
            "%-8s %.2f ms a second of music, %.2f of Plaza, %.2f %% of one core; the long way %.2f ms, %.2f of Plaza then; %.1f notes at once"
                .format(id, ms, ms / plaza, ms / 10, before.getValue(id), before.getValue(id) / before.getValue("plaza"), sounding(Tracks.of(id)))
        }
        println(report)
        File("build/test-results/music").apply { mkdirs() }.resolve("cost.txt").writeText(report + "\n")
        // The calm ones hold a dozen notes and a long hall where Plaza holds three or four: more work, but never out of
        // proportion. (Lamp, the dearest, is a little under twice Plaza.)
        for ((id, ms) in costs) assertTrue("$id costs ${ms / plaza} of Plaza", ms < plaza * 2.6)
    }

    /**
     * One of the three as it was chosen by ear, measured from the recording that was listened to (one pass of the
     * loop, 48 kHz): its length in frames, its level in dB, the level in each octave from 62 Hz to 8 kHz (left
     * channel, a two-pole band-pass each), and the level of every four seconds.
     */
    private class Chosen(val frames: Int, val level: Double, val bands: DoubleArray, val contour: DoubleArray)

    private val chosen = mapOf(
        "cloud" to Chosen(3840000, -25.18, doubleArrayOf(-34.4, -30.0, -26.1, -27.9, -32.7, -38.6, -45.1, -51.8),
            doubleArrayOf(-26.0, -24.8, -25.7, -24.7, -25.2, -25.3, -26.7, -24.9, -25.8, -23.8, -25.8, -24.5, -25.6, -24.7, -26.0, -24.2, -25.8, -25.0, -25.7, -24.4)),
        "lamp" to Chosen(3657152, -24.89, doubleArrayOf(-31.7, -28.9, -25.9, -28.4, -33.9, -40.2, -46.6, -53.3),
            doubleArrayOf(-25.7, -25.1, -24.7, -24.5, -25.1, -23.6, -25.6, -23.5, -25.8, -23.7, -26.2, -23.0, -25.8, -24.4, -25.5, -25.4, -25.7, -25.3, -26.2)),
        "shore" to Chosen(3665472, -25.27, doubleArrayOf(-34.1, -31.1, -29.2, -27.1, -30.7, -36.9, -43.3, -50.1),
            doubleArrayOf(-26.3, -24.2, -27.5, -24.3, -23.4, -25.4, -24.7, -25.4, -26.6, -24.6, -26.1, -26.2, -25.0, -26.6, -23.9, -24.3, -27.8, -24.9, -25.6)),
    )

    /**
     * Each plays as the recording that was chosen: as long to the frame, as loud, with the same weight in every octave
     * and the same rise and fall through the loop. The small things that differ from one playing to the next (which
     * of Cloud's glass notes sound, a few milliseconds of timing) stay inside these margins, whatever the seed.
     * What was measured, next to the recording, is written to build/test-results/music/chosen.txt.
     */
    @Test fun soundsAsChosen() {
        fun db(x: Double) = 20 * log10(maxOf(x, 1e-9))
        val report = StringBuilder()
        val bad = ArrayList<String>()
        for (s in Air.all) for (seed in listOf(7, 1, 4321)) {
            val c = chosen.getValue(s.id)
            val p = Player(s, rate, seed = seed)
            // (The recording ends on a block of 64 frames.)
            assertEquals("${s.id} is as long", c.frames.toDouble(), p.lengthSeconds * rate, 64.0)
            // The second time round, as the recording was: the first begins from an empty hall.
            val all = FloatArray(c.frames * 4)
            val block = FloatArray(128)
            var i = 0
            while (i < c.frames * 2) { val n = minOf(64, c.frames * 2 - i); p.render(block, n); block.copyInto(all, i * 2, 0, n * 2); i += n }
            // As a 16-bit recording holds it.
            val d = DoubleArray(c.frames * 2) { (all[c.frames * 2 + it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt() / 32768.0 }
            fun rms(from: Int, n: Int): Double { var sum = 0.0; for (k in from until from + n) sum += d[k] * d[k]; return sqrt(sum / n) }
            val level = db(rms(0, d.size))
            val bands = doubleArrayOf(62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0).map { f ->
                val w = 2 * Math.PI * f / rate; val al = kotlin.math.sin(w) / 2; val a0 = 1 + al; val a1 = -2 * kotlin.math.cos(w); val a2 = 1 - al
                var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0; var sum = 0.0; var n = 0
                var k = 0
                while (k < d.size) { val y = (al * d[k] - al * x2 - a1 * y1 - a2 * y2) / a0; x2 = x1; x1 = d[k]; y2 = y1; y1 = y; sum += y * y; n++; k += 2 }
                db(sqrt(sum / n))
            }
            val win = 4 * rate * 2
            val contour = (0 until d.size / win).map { db(rms(it * win, win)) }
            val worstBand = bands.indices.maxOf { abs(bands[it] - c.bands[it]) }
            val worstTime = contour.indices.maxOf { abs(contour[it] - c.contour[it]) }
            report.append("%-6s seed %-5d level %.2f (chosen %.2f), octaves off by at most %.2f dB, four seconds off by at most %.2f dB\n        octaves %s\n        chosen  %s\n"
                .format(s.id, seed, level, c.level, worstBand, worstTime, bands.joinToString(" ") { "%.1f".format(it) }, c.bands.joinToString(" ") { "%.1f".format(it) }))
            if (abs(level - c.level) > 0.25) bad += "${s.id} (seed $seed) is at $level dB, chosen at ${c.level}"
            if (worstBand > 0.5) bad += "${s.id} (seed $seed): an octave is $worstBand dB off"
            if (worstTime > 1.5) bad += "${s.id} (seed $seed): four seconds are $worstTime dB off"
        }
        println(report)
        File("build/test-results/music").apply { mkdirs() }.resolve("chosen.txt").writeText(report.toString())
        assertTrue(bad.joinToString("; "), bad.isEmpty())
    }
}
