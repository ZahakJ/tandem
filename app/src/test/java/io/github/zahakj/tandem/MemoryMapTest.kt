package io.github.zahakj.tandem

import io.github.zahakj.tandem.ui.IdleBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** System › Memory's pure half (MemoryMap.kt): reading, grouping, states, what may be closed, pace. */
class MemoryMapTest {
    private val meminfo = """
        MemTotal:       11800000 kB
        MemFree:          900000 kB
        MemAvailable:    6300000 kB
        Buffers:           12000 kB
        Cached:          5000000 kB
        SwapTotal:       4000000 kB
        SwapFree:        3000000 kB
    """.trimIndent()

    @Test fun readsMeminfo() {
        val m = MemoryMap.parseMemInfo(meminfo)!!
        assertEquals(11_800_000L * 1024, m.total)
        assertEquals(6_300_000L * 1024, m.available)
        assertEquals(5_500_000L * 1024, m.used)
        assertEquals(1_000_000L * 1024, m.swapUsed)
        assertEquals(5_400_000L * 1024, m.reclaimable)
        assertEquals(5.5f / 11.8f, m.usedFraction, 0.001f)
    }

    @Test fun oldKernelsEstimateAvailable() {
        val m = MemoryMap.parseMemInfo("MemTotal: 1000 kB\nMemFree: 100 kB\nCached: 200 kB\nBuffers: 50 kB")!!
        assertEquals(350L * 1024, m.available)
        assertNull(MemoryMap.parseMemInfo("nothing here"))
    }

    private val ps = """
          PID   UID    RSS NAME
            1     0  12000 init
            2     0      0 [kthreadd]
          900  1000 400000 system_server
         1200 10090 250000 com.android.systemui
         3000 10150 900000 dev.eden.eden_emulator
         3001 10150 100000 dev.eden.eden_emulator:EmulationProcess
         3100 10160 300000 com.example.music
         3200 10170  80000 com.example.old
         3300 10180 200000 io.github.zahakj.tandem
          700  1000  30000 /system/bin/surfaceflinger
    """.trimIndent()

    private val lru = """
        ACTIVITY MANAGER LRU PROCESSES (dumpsys activity lru)
          Activities:
          #60: fg     TOP  LCMNFUA 3300:io.github.zahakj.tandem/u0a180  act:activities|recents
          #59: cch+ 5 CEM  ---N---  3000:dev.eden.eden_emulator/u0a150  act:activities|recents
          Other:
          #58: prcp   FGS  ---N---  3100:com.example.music/u0a160
          #57: cch+15 CEM  ---N---  3200:com.example.old/u0a170
          #56: pers   PER  LCMNFUA  1200:com.android.systemui/u0a90
          #55: sys    PER  LCMNFUA  900:system/1000
          #54: svcb   SVC  ---N---  3001:dev.eden.eden_emulator:EmulationProcess/u0a150
    """.trimIndent()

    @Test fun readsPsWithoutKernelThreads() {
        val lines = MemoryMap.parsePs(ps)
        assertTrue(lines.none { it.name.startsWith("[") })
        assertEquals(10, lines.size + 1) // header gone too, [kthreadd] gone
        assertEquals(900_000L * 1024, lines.first { it.pid == 3000 }.rss)
        // ps without numeric uids: user names.
        assertEquals(10_150, MemoryMap.uidOf("u0_a150"))
        assertEquals(1000, MemoryMap.uidOf("system"))
    }

    @Test fun readsLruStates() {
        val l = MemoryMap.parseLru(lru)
        assertEquals(ProcState.Front, l.getValue(3300).state)
        assertEquals(ProcState.Cached, l.getValue(3000).state)
        assertTrue(l.getValue(3000).activities)
        assertEquals(ProcState.Active, l.getValue(3100).state)
        assertEquals(ProcState.System, l.getValue(1200).state)
        assertEquals(ProcState.Background, l.getValue(3001).state)
        assertEquals("dev.eden.eden_emulator:EmulationProcess", l.getValue(3001).process)
    }

    @Test fun statesFromAdjustments() {
        assertEquals(ProcState.Front, MemoryMap.stateOf("fg", "TOP"))
        assertEquals(ProcState.Active, MemoryMap.stateOf("fg", "BFGS"))
        assertEquals(ProcState.Active, MemoryMap.stateOf("vis", "BTOP"))
        assertEquals(ProcState.Background, MemoryMap.stateOf("prev", "LAST"))
        assertEquals(ProcState.Background, MemoryMap.stateOf("home", "HOME"))
        assertEquals(ProcState.Cached, MemoryMap.stateOf("cch", "CEM"))
        assertEquals(ProcState.System, MemoryMap.stateOf("pers", "PER"))
    }

    @Test fun groupsByAppLargestFirst() {
        val apps = MemoryMap.group(MemoryMap.parsePs(ps), MemoryMap.parseLru(lru))
        val eden = apps.first { it.pkg == "dev.eden.eden_emulator" }
        assertEquals(2, eden.processes.size)
        assertEquals(1_000_000L * 1024, eden.rss)
        // The most awake of its processes: Background beats Cached.
        assertEquals(ProcState.Background, eden.state)
        assertTrue(eden.hasActivities)
        assertEquals("dev.eden.eden_emulator", apps.first().pkg)
        assertEquals(apps.sortedByDescending { it.rss }.map { it.pkg }, apps.map { it.pkg })
        // Daemons and system_server are one read-only group.
        val native = apps.first { it.pkg == MemoryMap.NATIVE }
        assertEquals(setOf("init", "system_server", "/system/bin/surfaceflinger"), native.processes.map { it.name }.toSet())
        assertFalse(native.isApp)
        assertEquals(ProcState.System, native.state)
    }

    @Test fun packagesOfProcesses() {
        assertEquals("com.foo", MemoryMap.packageOf("com.foo:remote"))
        assertNull(MemoryMap.packageOf("/system/bin/vold"))
        assertNull(MemoryMap.packageOf("surfaceflinger"))
    }

    private fun app(pkg: String, state: ProcState, uid: Int = 10_200) = AppMemory(pkg, listOf(ProcLine(1, uid, 1000, pkg)), state, uid)

    @Test fun neverClosesCriticalApps() {
        val self = "io.github.zahakj.tandem"
        val ime = setOf("com.example.keyboard")
        fun g(a: AppMemory, home: String? = "com.example.launcher") = MemoryMap.guard(a, self, ime, home)
        assertEquals(MemoryMap.Guard.Self, g(app(self, ProcState.Front)))
        assertEquals(MemoryMap.Guard.Core, g(app("com.android.systemui", ProcState.System, 10_090)))
        assertEquals(MemoryMap.Guard.Core, g(app("com.android.phone", ProcState.System, 1001)))
        assertEquals(MemoryMap.Guard.Core, g(app("com.google.android.gms", ProcState.Background)))
        assertEquals(MemoryMap.Guard.Core, g(app("moe.shizuku.privileged.api", ProcState.Background)))
        assertEquals(MemoryMap.Guard.Core, g(AppMemory(MemoryMap.NATIVE, emptyList(), ProcState.System, 0)))
        assertEquals(MemoryMap.Guard.Input, g(app("com.example.keyboard", ProcState.Active)))
        assertEquals(MemoryMap.Guard.Home, g(app("com.example.launcher", ProcState.Background)))
        assertEquals(MemoryMap.Guard.Persistent, g(app("com.vendor.fan", ProcState.System)))
        assertEquals(MemoryMap.Guard.Ok, g(app("dev.eden.eden_emulator", ProcState.Background)))
        assertEquals(MemoryMap.Guard.Ok, g(app("com.example.music", ProcState.Active), home = null))
    }

    @Test fun bulkCloseKeepsGamesRunningAppsAndAndroid() {
        val apps = listOf(
            app("dev.eden.eden_emulator", ProcState.Background),
            app("com.example.music", ProcState.Active),
            app("com.example.old", ProcState.Cached),
            app("com.example.browser", ProcState.Background),
            app("com.example.front", ProcState.Front),
            app("com.android.systemui", ProcState.System, 10_090),
            app("io.github.zahakj.tandem", ProcState.Front),
        )
        val closing = MemoryMap.bulkClose(apps, games = setOf("dev.eden.eden_emulator"), self = "io.github.zahakj.tandem", inputs = emptySet(), home = null)
        assertEquals(listOf("com.example.old", "com.example.browser"), closing.map { it.pkg })
    }

    @Test fun readsPss() {
        assertEquals(123_456L * 1024, MemoryMap.parsePss("  TOTAL PSS:   123456            TOTAL RSS:   234567      TOTAL SWAP PSS:  0"))
        assertEquals(98_765L * 1024, MemoryMap.parsePss("        TOTAL    98765    12000    1000\n"))
        assertNull(MemoryMap.parsePss("No process found for: x"))
    }

    @Test fun samplesOnlyWhileAwake() {
        assertEquals(1000L, MemoryMap.samplePeriodMs(IdleBudget.Stage.Active))
        assertEquals(1000L, MemoryMap.samplePeriodMs(IdleBudget.Stage.Slow))
        assertNull(MemoryMap.samplePeriodMs(IdleBudget.Stage.Settled))
        assertNull(MemoryMap.samplePeriodMs(IdleBudget.Stage.Resting))
        assertNull(MemoryMap.listPeriodMs(IdleBudget.Stage.Settled))
        assertTrue(MemoryMap.listPeriodMs(IdleBudget.Stage.Active)!! >= 2000L)
    }

    @Test fun historyKeepsTheLastMinute() {
        val h = MemoryHistory(3)
        h.add(0.1f); h.add(0.2f)
        assertEquals(listOf(0.1f, 0.2f), h.toList())
        h.add(0.3f); h.add(2f)
        assertEquals(listOf(0.2f, 0.3f, 1f), h.toList())
        h.clear()
        assertEquals(0, h.size)
    }
}
