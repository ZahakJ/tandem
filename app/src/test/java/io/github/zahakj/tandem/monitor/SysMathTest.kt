package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SysMathTest {
    @Test fun readsOneGrepOfManyFiles() {
        val out = """
            /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage:79 %
            /sys/class/kgsl/kgsl-3d0/gpuclk:680000000
            /proc/stat:cpu  100 0 50 1000 10 0 0 0 0 0
            /proc/stat:cpu0 10 0 5 100 1 0 0 0 0 0
            /proc/meminfo:MemTotal:       11800000 kB
            not a line from grep
        """.trimIndent()
        val b = Batch.parse(out)
        assertEquals("79 %", Batch.first(b, "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage"))
        assertEquals(680_000_000L, Batch.long(b, "/sys/class/kgsl/kgsl-3d0/gpuclk"))
        assertEquals(2, b["/proc/stat"]!!.size)
        // A colon inside the content stays in the content.
        assertEquals("MemTotal:       11800000 kB", b["/proc/meminfo"]!!.single())
        assertTrue(Batch.parse(null).isEmpty())
    }

    @Test fun cpuLoadFromTwoReads() {
        val a = Cpu.parseStat(listOf("cpu  1 1 1 1", "cpu0 100 0 100 800 0 0 0 0", "cpu7 0 0 0 1000 0 0 0 0", "intr 1 2 3"))
        val b = Cpu.parseStat(listOf("cpu0 190 0 110 800 0 0 0 0", "cpu7 50 0 0 1050 0 0 0 0"))
        assertEquals(setOf(0, 7), a.keys)
        val load = Cpu.load(a, b)
        assertEquals(1f, load[0]!!, 0.001f)
        assertEquals(0.5f, load[7]!!, 0.001f)
        // A core offline in one read is left out.
        assertTrue(Cpu.load(a, Cpu.parseStat(listOf("cpu3 5 5 5 5"))).isEmpty())
    }

    @Test fun iowaitIsIdle() {
        val a = Cpu.parseStat(listOf("cpu0 0 0 0 0 0 0 0 0"))
        val b = Cpu.parseStat(listOf("cpu0 0 0 0 50 50 0 0 0"))
        assertEquals(0f, Cpu.load(a, b)[0]!!, 0.001f)
    }

    @Test fun gpuReadings() {
        assertEquals(79, Gpu.busy("79 %"))
        assertEquals(5, Gpu.busy("5"))
        assertNull(Gpu.busy("busy"))
        assertNull(Gpu.busy("120 %"))
        assertEquals(680, Gpu.mhz("680000000"))
        assertEquals(719, Gpu.mhz("719"))
        assertNull(Gpu.mhz("0"))
    }

    @Test fun capsAreSeen() {
        assertTrue(CoreNow(7, 1f, 2_000_000, 2_000_000, 3_187_200).capped)
        assertFalse(CoreNow(7, 1f, 3_187_200, 3_187_200, 3_187_200).capped)
        assertFalse(CoreNow(7, 1f, null, null, null).capped)
    }

    @Test fun picksTheZonesWorthShowing() {
        val types = mapOf(
            0 to "aoss-0", 1 to "cpu-0-0-0", 2 to "cpu-0-1-0", 3 to "cpu-1-0-0", 10 to "gpuss-0", 11 to "gpuss-1",
            20 to "skin-msm-therm", 21 to "sys-therm-0", 30 to "battery", 31 to "pm8550-ibat-lvl0", 40 to "cpu-1-0-0-usr",
        )
        val z = Thermal.pick(types)
        assertEquals(listOf(1, 2, 3), z.filterValues { it == ZoneKind.Cpu }.keys.toList())
        assertEquals(listOf(10, 11), z.filterValues { it == ZoneKind.Gpu }.keys.toList())
        assertEquals(listOf(20), z.filterValues { it == ZoneKind.Skin }.keys.toList())
        assertEquals(listOf(30), z.filterValues { it == ZoneKind.Battery }.keys.toList())
        // No skin sensor by name: a board sensor stands in.
        assertEquals(ZoneKind.Skin, Thermal.pick(mapOf(5 to "sys-therm-1"))[5])
    }

    @Test fun temperaturesInEitherUnit() {
        assertEquals(45.2f, Thermal.celsius("45200")!!, 0.01f)
        assertEquals(45f, Thermal.celsius("45")!!, 0.01f)
        assertNull(Thermal.celsius("-273000"))
        assertNull(Thermal.celsius("x"))
    }

    @Test fun wattsFromTheBattery() {
        // 1.85 A discharging at 4.0 V.
        val p = Battery.power("-1850000", "4000000")!!
        assertEquals(7.4f, p.watts, 0.01f)
        assertFalse(p.charging)
        // mA and mV kernels.
        assertEquals(7.4f, Battery.power("-1850", "4000")!!.watts, 0.01f)
        assertTrue(Battery.power("900000", "4200000", charging = true)!!.charging)
        assertNull(Battery.power("0", "4000000"))
        assertNull(Battery.power(null, "4000000"))
    }

    @Test fun wattsWhateverTheSign() {
        // Some kernels count discharge as positive: the draw is the same, the status says which way.
        val out = Battery.power("1850000", "4000000", charging = false)!!
        assertEquals(7.4f, out.watts, 0.01f)
        assertFalse(out.charging)
        // With no status, Android's convention: positive flows into the battery.
        assertTrue(Battery.power("1850000", "4000000")!!.charging)
        assertFalse(Battery.power("-1850000", "4000000")!!.charging)
    }

    @Test fun wattsFromBatteryManager() {
        // BatteryManager: µA and mV.
        assertEquals(7.4f, Battery.power("-1850000", "4000")!!.watts, 0.01f)
        // Android's "not supported".
        assertNull(Battery.power(Long.MIN_VALUE.toString(), "4000"))
        assertNull(Battery.power(Int.MIN_VALUE.toString(), "4000"))
        assertNull(Battery.power("-1850000", "0"))
        assertNull(Battery.power("-1850000", null))
        assertNull(Battery.power("-1850000", "x"))
    }

    @Test fun smallCurrentsOnceTheUnitIsKnown() {
        // 8 000 alone reads as mA (8 A at 4 V)...
        assertEquals(32f, Battery.power("-8000", "4000000")!!.watts, 0.01f)
        // ...but from a source already seen in µA it's 8 mA.
        assertEquals(0.032f, Battery.power("-8000", "4000000", microAmps = true)!!.watts, 0.001f)
        assertTrue(Battery.showsMicro("-1850000"))
        assertFalse(Battery.showsMicro("-1850"))
        assertFalse(Battery.showsMicro(Long.MIN_VALUE.toString()))
        assertFalse(Battery.showsMicro(null))
    }

    @Test fun fullOnTheChargerIsZeroWatts() {
        val p = Battery.power("0", "4400000", charging = true)!!
        assertEquals(0f, p.watts, 0.001f)
        assertTrue(p.charging)
        assertNull(Battery.power("0", "4400000", charging = false))
    }

    @Test fun nonsenseIsNoReading() {
        // 50 000 A is no battery: say nothing rather than nonsense.
        assertNull(Battery.power("-50000000000", "4000000"))
    }

    @Test fun memoryPressure() {
        val p = Psi.parse(listOf("some avg10=12.50 avg60=3.00 avg300=1.00 total=123", "full avg10=4.25 avg60=1.00 avg300=0.00 total=45"))!!
        assertEquals(12.5f, p.some10, 0.001f)
        assertEquals(4.25f, p.full10, 0.001f)
        assertNull(Psi.parse(listOf("nothing here")))
    }

    @Test fun processTicks() {
        val stat = "4321 (sh with space) S 1 4321 4321 0 -1 4194560 300 0 0 0 25 15 120 80 20 0 1 0 100 1000 100"
        val t = ProcStat.parse(stat)!!
        assertEquals(40L, t.own)
        assertEquals(200L, t.children)
        assertEquals(240L, t.all)
        assertNull(ProcStat.parse("garbage"))
        // 6 ticks at 100 Hz in a minute: 0.1 % of one core.
        assertEquals(0.1f, ProcStat.percent(100, 106, 60_000, 100)!!, 0.0001f)
        assertNull(ProcStat.percent(100, 90, 60_000, 100))
    }

    @Test fun peanutsFrames() {
        val f = PeanutsFrames.parse("""{"schema":1,"written":1000,"game_fps":17.5,"display_fps":35,"target_fps":30,"off_cadence":12,"bottleneck":"GPU-BOUND","extra":{"x":1}}""")!!
        assertEquals(17.5f, f.gameFps!!, 0.001f)
        assertEquals(35f, f.displayFps!!, 0.001f)
        assertEquals(0.12f, f.offCadence!!, 0.001f)
        assertEquals("GPU-BOUND", f.bottleneck)
        assertTrue(f.fresh(4_000))
        assertFalse(f.fresh(10_000))
        assertNull(PeanutsFrames.parse("""{"written":1000}"""))
        assertNull(PeanutsFrames.parse("""{"game_fps":17}"""))
        assertNull(PeanutsFrames.parse("not json"))
        assertTrue(PeanutsFrames.isPeanuts("dev.nxnative.android.peanuts.plus"))
        assertFalse(PeanutsFrames.isPeanuts("dev.eden.eden_emulator"))
        // Schema 1 and 2 never say generated_fps: no frame generation, the counts as they are.
        assertFalse(f.fg)
        assertNull(f.generatedFps)
        assertEquals(17.5f, f.realFps!!, 0.001f)
        assertEquals(35f, PeanutsFrames.real(f, 35f)!!, 0.001f)
    }

    @Test fun peanutsGpuAndCpuTimes() {
        // A push from a Peanuts+ that says its GPU and CPU time a frame (plus157+): kept; nonsense is not.
        val f = PeanutsFrames.parse("""{"schema":2,"written":1000,"game_fps":30,"gpu_ms":18.6,"cpu_ms":12.9}""")!!
        assertEquals(18.6f, f.gpuMs!!, 0.001f)
        assertEquals(12.9f, f.cpuMs!!, 0.001f)
        val old = PeanutsFrames.parse("""{"schema":2,"written":1000,"game_fps":30,"gpu_ms":-1}""")!!
        assertNull(old.gpuMs)
        assertNull(old.cpuMs)
    }

    @Test fun peanutsFrameGenerationIsNeverCountedAsReal() {
        // plus105, frame generation on: 30 real frames, 30 made up, 60 shown.
        val f = PeanutsFrames.parse("""{"schema":2,"written":1000,"game_fps":30,"display_fps":60,"generated_fps":30,"target_fps":30}""")!!
        assertTrue(f.fg)
        assertEquals(30f, f.generatedFps!!, 0.001f)
        assertEquals(30f, f.realFps!!, 0.001f)
        // No game_fps: the display's count less the generated frames.
        val g = PeanutsFrames.parse("""{"written":1000,"display_fps":45,"generated_fps":15}""")!!
        assertEquals(30f, g.realFps!!, 0.001f)
        // A SurfaceFlinger count (generated frames and all) has them taken out too, never below 0.
        assertEquals(31f, PeanutsFrames.real(g, 46f)!!, 0.001f)
        assertEquals(0f, PeanutsFrames.real(g, 10f)!!, 0.001f)
        // On but making none yet: still frame generation, nothing taken out.
        val idle = PeanutsFrames.parse("""{"written":1000,"game_fps":30,"display_fps":30,"generated_fps":0}""")!!
        assertTrue(idle.fg)
        assertEquals(30f, idle.realFps!!, 0.001f)
    }

    @Test fun realFramesAimAtTheRealTarget() {
        // Peanuts+' own target wins.
        val own = PeanutsFrames.parse("""{"written":1000,"game_fps":28,"display_fps":56,"generated_fps":28,"target_fps":30}""")!!
        assertEquals(30f, PeanutsFrames.realTarget(own, 60f, 56f)!!, 0.001f)
        // None: the display's cadence (60, made-up frames included) over how many show for each real one (2).
        val none = own.copy(targetFps = null)
        assertEquals(2, PeanutsFrames.fgFactor(28f, 56f))
        assertEquals(30f, PeanutsFrames.realTarget(none, 60f, 56f)!!, 0.001f)
        // Frame generation off: the display's cadence as it is.
        assertEquals(60f, PeanutsFrames.realTarget(null, 60f, 58f)!!, 0.001f)
        assertEquals(60f, PeanutsFrames.realTarget(own.copy(targetFps = null, generatedFps = null), 60f, 56f)!!, 0.001f)
        assertEquals(1, PeanutsFrames.fgFactor(null, 60f))
        assertEquals(3, PeanutsFrames.fgFactor(20f, 60f))
    }

    @Test fun findsTheGamesLayer() {
        val pkg = "dev.nxnative.android.peanuts.plus"
        val list = """
            Display 0 HWC layers:
            Task=12#80
            ActivityRecord{abc u0 $pkg/dev.nxnative.android.GameActivity t12}#81
            $pkg/dev.nxnative.android.GameActivity#82
            SurfaceView[$pkg/dev.nxnative.android.GameActivity]#83
            SurfaceView[$pkg/dev.nxnative.android.GameActivity](BLAST)#84
            Splash Screen $pkg#85
            com.android.systemui.ImageWallpaper#9
        """.trimIndent()
        assertEquals(
            listOf("SurfaceView[$pkg/dev.nxnative.android.GameActivity](BLAST)#84", "SurfaceView[$pkg/dev.nxnative.android.GameActivity]#83", "$pkg/dev.nxnative.android.GameActivity#82"),
            Layers.candidates(list, pkg),
        )
        assertTrue(Layers.candidates("it's $pkg#1", pkg).isEmpty())
    }

    @Test fun findsTheFocusedGame() {
        val out = """
              Display: mDisplayId=0 (organized)
                mFocusedApp=ActivityRecord{1a u0 dev.eden.eden_emulator/org.yuzu.yuzu_emu.activities.EmulationActivity t31}
              Display: mDisplayId=4
                mFocusedApp=ActivityRecord{2b u0 io.github.zahakj.tandem/.CompanionActivity t32}
        """.trimIndent()
        val f = Layers.focused(out)
        assertEquals("dev.eden.eden_emulator", f[0])
        assertEquals("io.github.zahakj.tandem", f[4])
        assertEquals("dev.eden.eden_emulator", Layers.game(f, "io.github.zahakj.tandem"))
        assertNull(Layers.game(mapOf(0 to "io.github.zahakj.tandem", 4 to "com.odin.dualscreen.assistant"), "io.github.zahakj.tandem"))
    }

    @Test fun theFanFromItsPwmLine() {
        // On the Thor: duty 26500 of a 50000 period.
        assertEquals(53, Fan.percent("26500", "50000"))
        assertEquals(0, Fan.percent("0", "50000"))
        assertEquals(100, Fan.percent("60000", "50000"))
        assertEquals(null, Fan.percent("26500", "0"))
        assertEquals(null, Fan.percent(null, "50000"))
        assertEquals(null, Fan.percent("x", "50000"))
    }
}
