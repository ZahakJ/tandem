package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameSourceTest {
    private val refresh = 16_666_666L
    private val frame = 16_666_666L

    /** SurfaceFlinger as the shell sees it: the layers it lists, and each one's newest presents (ns). */
    private class FakeSf(val names: MutableList<String>, val presents: MutableMap<String, List<Long>> = HashMap()) : ShellCmd {
        val cmds = ArrayList<String>()

        /** `--latency` of [name]: the period, then the ring's 127 slots (empty slots first), as Android 13 prints it. */
        fun latency(name: String): String = buildString {
            append(16_666_666L).append('\n')
            // A name SurfaceFlinger doesn't know: the period alone.
            if (name !in names) return@buildString
            val ps = presents[name].orEmpty().takeLast(127)
            repeat(127 - ps.size) { append("0\t0\t0\n") }
            for (p in ps) append(p - 2_000_000).append('\t').append(p).append('\t').append(p - 5_000_000).append('\n')
            append('\n')
        }

        override fun run(cmd: String): String? {
            cmds += cmd
            return when {
                cmd == FrameSource.LIST -> names.joinToString("") { "$it\n" }
                cmd.startsWith("dumpsys SurfaceFlinger --latency '") -> latency(cmd.substringAfter("--latency '").removeSuffix("'"))
                cmd.startsWith("for l in ") -> {
                    // The probe's loop, as sh runs it: each quoted name, its mark, its dump.
                    val list = cmd.substringAfter("for l in ").substringBefore("; do")
                    Regex("'([^']*)'").findAll(list).joinToString("") { m -> "${Probe.MARK}${m.groupValues[1]}\n" + latency(m.groupValues[1]) }
                }
                else -> null
            }
        }
    }

    private val eden = "io.github.zahakj.edenduo"
    private val edenAct = "$eden/org.yuzu.yuzu_emu.activities.EmulationActivity"

    /** `dumpsys SurfaceFlinger --list | grep edenduo` on the Thor (Android 13) while a game plays, in list order. */
    private fun edenLayers(blastFirst: String = "#110236") = mutableListOf(
        "ActivityRecord{7c1d2e0 u0 $edenAct t1186}#110214",
        "$edenAct#110228",
        "ActivityRecordInputSink ActivityRecord{7c1d2e0 u0 $edenAct t1186}#110226",
        "SurfaceView[$edenAct]#110233",
        "SurfaceView[$edenAct](BLAST)$blastFirst",
        "SurfaceView[$edenAct](BLAST)#110234",
        "Background for SurfaceView[$edenAct]#110235",
    ).distinct().toMutableList()

    private fun run(at: Long, n: Int = 127, every: Long = frame): List<Long> = (0 until n).map { at - (n - 1 - it) * every }

    @Test fun edenOnTheThorIsTimedOnItsBlastLayer() {
        val now = 50_000_000_000L
        val sf = FakeSf(edenLayers())
        sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now - 5_000_000)
        val said = ArrayList<String>()
        val src = FrameSource(sf) { said += it }

        val r = src.poll(eden, now)
        assertEquals("SurfaceView[$edenAct](BLAST)#110234", r.layer)
        assertTrue(r.switched)
        assertEquals(127, r.dump!!.presents.size)
        assertEquals(60f, r.dump!!.refreshHz, 0.01f)
        assertFalse(src.trouble)
        // One list and one probe: every candidate tried at once, the empty sibling passed over with its reason.
        assertEquals(2, sf.cmds.size)
        val line = said.single()
        assertTrue(line, line.startsWith("Monitor times $eden on layer SurfaceView[$edenAct](BLAST)#110234"))
        assertTrue(line, "SurfaceView[$edenAct](BLAST)#110236: no frames" in line)
        assertTrue(line, "$edenAct#110228: no frames" in line)
        // Containers never probed.
        val probe = sf.cmds[1]
        assertFalse(probe, "InputSink" in probe || "Background for" in probe || "ActivityRecord{" in probe)

        // Next polls: only the chosen layer, frames keep coming.
        sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now + 1_000_000_000L)
        val r2 = src.poll(eden, now + 1_000_000_000L)
        assertEquals("dumpsys SurfaceFlinger --latency 'SurfaceView[$edenAct](BLAST)#110234'", sf.cmds.last())
        assertFalse(r2.switched)
        assertEquals(now + 1_000_000_000L, r2.dump!!.presents.last())
        assertEquals(1, said.size)
    }

    @Test fun theOrderOfBlastSiblingsDoesNotMatter() {
        val now = 50_000_000_000L
        // The empty sibling listed after the live one, and the live one listed first: the same pick either way.
        for (other in listOf("#110236", "#110230")) {
            val sf = FakeSf(edenLayers(other))
            sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now)
            assertEquals("SurfaceView[$edenAct](BLAST)#110234", FrameSource(sf).poll(eden, now).layer)
        }
    }

    @Test fun anOldSurfaceWithStaleFramesLosesToTheOneDrawing() {
        val now = 80_000_000_000L
        val sf = FakeSf(edenLayers())
        sf.presents["SurfaceView[$edenAct](BLAST)#110236"] = run(now - 20_000_000_000L)
        sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now)
        val said = ArrayList<String>()
        val r = FrameSource(sf) { said += it }.poll(eden, now)
        assertEquals("SurfaceView[$edenAct](BLAST)#110234", r.layer)
        assertTrue(said.single(), "#110236: last frame 2" in said.single())
    }

    @Test fun aNewSurfaceIsFoundWhenTheOldOneStops() {
        var now = 50_000_000_000L
        val sf = FakeSf(edenLayers())
        val a = "SurfaceView[$edenAct](BLAST)#110234"
        sf.presents[a] = run(now)
        val src = FrameSource(sf)
        assertEquals(a, src.poll(eden, now).layer)
        // The emulator recreates its surface (a resize, a new game): the old layer stays, frozen; a new one draws.
        val b = "SurfaceView[$edenAct](BLAST)#120001"
        sf.names += b
        var r: SourcePoll? = null
        repeat(10) {
            now += 500_000_000L
            sf.presents[b] = run(now)
            r = src.poll(eden, now)
        }
        assertEquals(b, r!!.layer)
    }

    @Test fun aLayerThatDisappearsIsReplacedAtOnce() {
        var now = 50_000_000_000L
        val a = "SurfaceView[$edenAct](BLAST)#110234"
        val sf = FakeSf(edenLayers())
        sf.presents[a] = run(now)
        val src = FrameSource(sf)
        assertEquals(a, src.poll(eden, now).layer)
        sf.names.remove(a)
        val b = "SurfaceView[$edenAct](BLAST)#120001"
        sf.names += b
        now += 500_000_000L
        sf.presents[b] = run(now)
        val r = src.poll(eden, now)
        assertEquals(b, r.layer)
        assertTrue(r.switched)
    }

    @Test fun noLayersIsTroubleAndIsTriedAgainLater() {
        var now = 10_000_000_000L
        val sf = FakeSf(mutableListOf())
        val said = ArrayList<String>()
        val src = FrameSource(sf) { said += it }
        assertNull(src.poll(eden, now).dump)
        assertTrue(src.trouble)
        // Backing off: no shell call until the next probe is due.
        val calls = sf.cmds.size
        now += 500_000_000L
        src.poll(eden, now)
        assertEquals(calls, sf.cmds.size)
        // The game starts: found by itself, no dead end.
        sf.names += edenLayers()
        sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now)
        var r: SourcePoll? = null
        repeat(8) { now += 500_000_000L; sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now); r = src.poll(eden, now) }
        assertEquals("SurfaceView[$edenAct](BLAST)#110234", r!!.layer)
        assertFalse(src.trouble)
        // Said once, not every poll.
        assertEquals(1, said.count { "no layer" in it })
    }

    @Test fun allLayersEmptyKeepsLookingInsteadOfGivingUp() {
        // The old sampler dropped each empty candidate and, with fewer than three, stopped for good.
        var now = 10_000_000_000L
        val sf = FakeSf(mutableListOf("$edenAct#5", "SurfaceView[$edenAct](BLAST)#7"))
        val src = FrameSource(sf)
        repeat(3) { now += 1_000_000_000L; assertNull(src.poll(eden, now).dump) }
        assertTrue(src.trouble)
        sf.presents["SurfaceView[$edenAct](BLAST)#7"] = run(now)
        var r: SourcePoll? = null
        repeat(12) { now += 1_000_000_000L; sf.presents["SurfaceView[$edenAct](BLAST)#7"] = run(now); r = src.poll(eden, now) }
        assertEquals("SurfaceView[$edenAct](BLAST)#7", r!!.layer)
    }

    @Test fun anotherAppStartsAfresh() {
        val now = 50_000_000_000L
        val sf = FakeSf(edenLayers())
        sf.presents["SurfaceView[$edenAct](BLAST)#110234"] = run(now)
        val src = FrameSource(sf)
        src.poll(eden, now)
        val r = src.poll("org.ppsspp.ppsspp", now + 1)
        assertTrue(r.switched)
        assertNull(r.layer)
    }

    /** Layer names of other emulators and apps, as SurfaceFlinger lists them, and the one that draws. */
    @Test fun anyEmulatorsLayerIsFound() {
        val now = 30_000_000_000L
        data class Case(val pkg: String, val names: List<String>, val drawing: String)
        val cases = listOf(
            // yuzu family: a SurfaceView in EmulationActivity.
            Case("org.citron.citron_emu", listOf("org.citron.citron_emu/org.citron.citron_emu.activities.EmulationActivity#41", "SurfaceView[org.citron.citron_emu/org.citron.citron_emu.activities.EmulationActivity]#44", "SurfaceView[org.citron.citron_emu/org.citron.citron_emu.activities.EmulationActivity](BLAST)#45"), "SurfaceView[org.citron.citron_emu/org.citron.citron_emu.activities.EmulationActivity](BLAST)#45"),
            Case("org.sudachi.sudachi_emu", listOf("org.sudachi.sudachi_emu/org.sudachi.sudachi_emu.activities.EmulationActivity#9", "SurfaceView[org.sudachi.sudachi_emu/org.sudachi.sudachi_emu.activities.EmulationActivity](BLAST)#12"), "SurfaceView[org.sudachi.sudachi_emu/org.sudachi.sudachi_emu.activities.EmulationActivity](BLAST)#12"),
            // RetroArch: a NativeActivity, drawing straight into its window.
            Case("com.retroarch", listOf("ActivityRecord{1 u0 com.retroarch/.browser.retroactivity.RetroActivityFuture t5}#20", "com.retroarch/com.retroarch.browser.retroactivity.RetroActivityFuture#22"), "com.retroarch/com.retroarch.browser.retroactivity.RetroActivityFuture#22"),
            // PPSSPP, beside PPSSPP Gold's layers (a package that starts with the other's name).
            Case("org.ppsspp.ppsspp", listOf("org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity#3", "SurfaceView[org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity](BLAST)#6", "SurfaceView[org.ppsspp.ppssppgold/org.ppsspp.ppsspp.PpssppActivity](BLAST)#8"), "SurfaceView[org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity](BLAST)#6"),
            // Dolphin.
            Case("org.dolphinemu.dolphinemu", listOf("org.dolphinemu.dolphinemu/org.dolphinemu.dolphinemu.activities.EmulationActivity#70", "SurfaceView[org.dolphinemu.dolphinemu/org.dolphinemu.dolphinemu.activities.EmulationActivity](BLAST)#73"), "SurfaceView[org.dolphinemu.dolphinemu/org.dolphinemu.dolphinemu.activities.EmulationActivity](BLAST)#73"),
            // A TextureView app: its SurfaceView-less window carries the frames; an idle SurfaceView elsewhere doesn't.
            Case("com.example.texture", listOf("SurfaceView[com.example.texture/.Ad](BLAST)#4", "com.example.texture/com.example.texture.Main#2"), "com.example.texture/com.example.texture.Main#2"),
            // Android 11 and older.
            Case("org.yuzu.yuzu_emu", listOf("org.yuzu.yuzu_emu/org.yuzu.yuzu_emu.activities.EmulationActivity#0", "SurfaceView - org.yuzu.yuzu_emu/org.yuzu.yuzu_emu.activities.EmulationActivity#0"), "SurfaceView - org.yuzu.yuzu_emu/org.yuzu.yuzu_emu.activities.EmulationActivity#0"),
        )
        for (c in cases) {
            val sf = FakeSf(c.names.toMutableList())
            sf.presents[c.drawing] = run(now)
            // Another of the app's layers drew a while ago (the menu behind the game).
            c.names.firstOrNull { it != c.drawing && c.pkg in it }?.let { sf.presents[it] = run(now - 10_000_000_000L, n = 20) }
            val r = FrameSource(sf).poll(c.pkg, now)
            assertEquals(c.pkg, c.drawing, r.layer)
            assertNotNull(r.dump)
        }
    }

    @Test fun theProbesOutputSplitsByLayer() {
        val text = "${Probe.MARK}a(BLAST)#1\n16666666\n0\t0\t0\n1\t100\t1\n2\t200\t2\n\n${Probe.MARK}b#2\n16666666\n${Probe.MARK}c#3\n"
        val m = Probe.split(text)
        assertEquals(listOf(100L, 200L), m["a(BLAST)#1"]!!.presents.toList())
        assertEquals(0, m["b#2"]!!.presents.size)
        assertNull(m["c#3"])
        assertTrue(Probe.split(null).isEmpty())
        // Every name in single quotes, the loop's variable in double quotes: brackets, parentheses and # stay as they are.
        assertEquals(
            "for l in 'SurfaceView[p/A](BLAST)#1' 'p/A#2'; do print -r -- \"${Probe.MARK}\$l\"; dumpsys SurfaceFlinger --latency \"\$l\"; done",
            Probe.command(listOf("SurfaceView[p/A](BLAST)#1", "p/A#2")),
        )
    }

    @Test fun aStaleTargetDoesNotHideTheGameInFront() {
        val self = "io.github.zahakj.tandem"
        val front = mapOf(4 to "$self", 0 to eden)
        // The companion was opened for Peanuts, Eden plays: Eden.
        assertEquals(eden, Layers.pick("dev.nxnative.android.peanuts.plus", front, self))
        // The target in front: the target.
        assertEquals(eden, Layers.pick(eden, front, self))
        // Nothing known about the displays: the target as it is.
        assertEquals("x.y", Layers.pick("x.y", emptyMap(), self))
        // Nothing in front but Tandem: the target.
        assertEquals("x.y", Layers.pick("x.y", mapOf(0 to self), self))
        assertEquals(eden, Layers.pick(null, front, self))
    }

    @Test fun aPackageIsNotAnotherThatStartsWithIt() {
        assertTrue(Layers.mentions("SurfaceView[org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity](BLAST)#6", "org.ppsspp.ppsspp"))
        assertFalse(Layers.mentions("SurfaceView[org.ppsspp.ppssppgold/org.ppsspp.ppsspp.PpssppActivity](BLAST)#8", "org.ppsspp.ppsspp"))
        assertTrue(Layers.mentions("Splash Screen $eden#85", eden))
        assertTrue(Layers.mentions(eden, eden))
    }

    private val gn = "app.gamenative"
    private val gnAct = "$gn/app.gamenative.MainActivity"

    /**
     * `dumpsys SurfaceFlinger --list` on the Thor while GameNative plays Lies of P: its DRM daemon scans the game out
     * through a layer of its own under the SurfaceView (ASurfaceControl_createFromWindow), named without the package,
     * with the mouse cursor's beside it. Another app's task and a toast are listed around it.
     */
    private fun gameNativeLayers() = mutableListOf(
        "Display 0 name=\"Built-in Screen\"#3",
        "Leaf:0:1#8",
        "DefaultTaskDisplayArea#9",
        "Task=13528#177631",
        "8439f55 ActivityRecordInputSink com.bachatas4.android.github/com.bachatas4.android.MainActivity#177639",
        "ActivityRecord{26d3409 u0 com.bachatas4.android.github/com.bachatas4.android.MainActivity}#177632",
        "288edf com.bachatas4.android.github/com.bachatas4.android.MainActivity#177642",
        "gndrm-scanout#170001",
        "Task=13533#177723",
        "b455e89 ActivityRecordInputSink app.gamenative/.MainActivity#177729",
        "ActivityRecord{9619abc u0 app.gamenative/.MainActivity}#177724",
        "f001c11 $gnAct#177731",
        "Background for SurfaceView[$gnAct]#177760",
        "SurfaceView[$gnAct]#177758",
        "SurfaceView[$gnAct](BLAST)#177759",
        "gndrm-scanout#177761BackgroundColorLayer#177763",
        "gndrm-scanout#177761",
        "gndrm-cursor#177762",
        "$gnAct#177732",
        "Bounds for - $gnAct#177757",
        "ImeContainer#12",
        "Leaf:3:12#10",
        "WindowToken{eff402b type=2005 android.os.Binder@26707a}#177706",
        "e93f934 Toast#177707",
        "Toast#177708",
    )

    @Test fun gameNativeIsTimedOnItsScanoutLayer() {
        val now = 40_000_000_000L
        val sf = FakeSf(gameNativeLayers())
        // The game at 20 fps on the scan-out; GameNative's own window redraws at 60 (its menu over the game), more
        // recently than the game's last frame; the cursor moves.
        sf.presents["gndrm-scanout#177761"] = run(now - 20_000_000, every = 50_000_000L)
        sf.presents["$gnAct#177732"] = run(now - 2_000_000)
        sf.presents["gndrm-cursor#177762"] = run(now - 1_000_000, n = 60)
        val said = ArrayList<String>()
        val r = FrameSource(sf) { said += it }.poll(gn, now)
        assertEquals("gndrm-scanout#177761", r.layer)
        assertTrue(said.single(), "$gnAct#177732: passed over for gndrm-scanout#177761 (60 vs 20 in the last second)" in said.single())
        // Never probed: the cursor, another app's scan-out, a toast.
        val probe = sf.cmds[1]
        assertFalse(probe, "gndrm-cursor" in probe || "#170001" in probe || "Toast" in probe)
    }

    @Test fun layersAnAppMakesUnderItsWindowAreItsOwn() {
        val list = gameNativeLayers().joinToString("\n")
        // The scan-out after the SurfaceView and the window, before the rest; no cursor, no colour fill, no other app's.
        assertEquals(
            listOf("SurfaceView[$gnAct](BLAST)#177759", "SurfaceView[$gnAct]#177758", "$gnAct#177732", "gndrm-scanout#177761", "f001c11 $gnAct#177731"),
            Layers.candidates(list, gn),
        )
        assertTrue(Layers.isWindow("f001c11 $gnAct#177731", gn) && Layers.isWindow("$gnAct#177732", gn))
        assertFalse(Layers.isWindow("SurfaceView[$gnAct](BLAST)#177759", gn) || Layers.isWindow("gndrm-scanout#177761", gn))
        // Another app's part of the list: only its own scan-out, not GameNative's.
        assertEquals(listOf("gndrm-scanout#170001"), Layers.owned(list.lines(), "com.bachatas4.android.github"))
        // A Winlator-style window layer under the app's SurfaceView; the wallpaper after it isn't taken.
        val winlator = listOf(
            "Task=7#70", "ActivityRecord{1 u0 com.winlator/.XServerDisplayActivity t7}#71", "com.winlator/com.winlator.XServerDisplayActivity#72",
            "SurfaceView[com.winlator/com.winlator.XServerDisplayActivity](BLAST)#74", "wnd-0x400001#75", "#76",
            "com.android.systemui.wallpapers.ImageWallpaper#100",
        )
        assertEquals(listOf("wnd-0x400001#75"), Layers.owned(winlator, "com.winlator"))
    }

    @Test fun theBusiestDrawingLayerWinsOverTheNewestPresent() {
        val now = 20_000_000_000L
        val a = mapOf<String, LatencyDump?>(
            "busy" to SfLatency.parse("16666666\n" + run(now - 30_000_000).joinToString("") { "1\t$it\t1\n" }),
            "lone" to SfLatency.parse("16666666\n1\t${now - 1_000_000}\t1\n"),
            "old" to SfLatency.parse("16666666\n" + run(now - 9_000_000_000L).joinToString("") { "1\t$it\t1\n" }),
        )
        assertEquals("busy", Probe.best(listOf("lone", "busy", "old"), a, now))
        assertEquals(59, Probe.busy(a["busy"]!!, now))
        // Nothing drawing now (a paused game): the newest present, as before.
        assertEquals("busy", Probe.best(listOf("old", "busy"), a, now + 5_000_000_000L))
        // A tie: the likelier (earlier) name.
        assertEquals("x", Probe.best(listOf("x", "y"), mapOf("x" to a["busy"], "y" to a["busy"]), now))
        assertNull(Probe.best(listOf("none"), mapOf("none" to null), now))
    }

    @Test fun aBusierLayerThatStartsLaterIsTakenOnTheNextCheck() {
        var now = 40_000_000_000L
        val sf = FakeSf(gameNativeLayers())
        val window = "$gnAct#177732"
        val scan = "gndrm-scanout#177761"
        // The launcher's screen first: only the window draws.
        sf.presents[window] = run(now)
        val src = FrameSource(sf)
        assertEquals(window, src.poll(gn, now).layer)
        // The game starts on the scan-out while the window keeps drawing a little.
        var r: SourcePoll? = null
        while (now < 40_000_000_000L + FrameSource.RECHECK_NS + 1_000_000_000L) {
            now += 500_000_000L
            sf.presents[window] = run(now, n = 5, every = 100_000_000L)
            sf.presents[scan] = run(now, every = 33_333_333L)
            r = src.poll(gn, now)
        }
        assertEquals(scan, r!!.layer)
    }
}
