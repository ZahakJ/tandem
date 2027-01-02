package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.StorageInfo
import io.github.zahakj.tandem.VolumeInfo
import io.github.zahakj.tandem.data.HomeSettings
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.SetupRules
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetConfig
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetSize
import io.github.zahakj.tandem.data.WidgetStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The widgets' styles: what is saved, what an unknown one does, and that none of them, and none of their settings, is the same as another. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h600dp-land-mdpi")
class WidgetStylesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun up() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx); WidgetStore.init(ctx)
        // 22:08 in the evening: 12 and 24 hours never read alike.
        val at = java.util.GregorianCalendar(2026, 5, 17, 22, 8, 24).timeInMillis
        WallClock.now = { at }
        ctx.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("status", android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("level", 64).putExtra("scale", 100).putExtra("temperature", 310))
        @Suppress("UNCHECKED_CAST")
        (StorageInfo::class.java.getDeclaredField("volumes\$delegate").apply { isAccessible = true }.get(StorageInfo) as androidx.compose.runtime.MutableState<List<VolumeInfo>>).value =
            listOf(VolumeInfo(null, 41_000_000_000, 128_000_000_000, removable = false, primary = true))
        // Memory in use, and a game played today: bars and days with something in them.
        val memory = android.app.ActivityManager.MemoryInfo().apply { totalMem = 1L shl 50; availMem = 1L shl 49 }
        org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.app.ActivityManager::class.java)).setMemoryInfo(memory)
        io.github.zahakj.tandem.data.HomeStore.init(ctx)
        @Suppress("UNCHECKED_CAST")
        (io.github.zahakj.tandem.data.HomeStore::class.java.getDeclaredField("sessions\$delegate").apply { isAccessible = true }.get(io.github.zahakj.tandem.data.HomeStore) as androidx.compose.runtime.MutableState<List<io.github.zahakj.tandem.data.PlaySession>>).value =
            listOf(io.github.zahakj.tandem.data.PlaySession("snes/a", System.currentTimeMillis() - 7_200_000, 1800), io.github.zahakj.tandem.data.PlaySession("snes/a", System.currentTimeMillis() - 90_000_000, 1800))
    }

    @After fun down() { WallClock.now = { System.currentTimeMillis() }; WidgetStore.update { WidgetConfig() }; Toasts.message = null }

    private val styled get() = WidgetKinds.all.filter { it.styles.isNotEmpty() }

    @Test(timeout = 60_000) fun aWidgetWithNoStyleOrAnUnknownOneIsAsItAlwaysWas() {
        assertEquals("digital", WidgetKinds.byId("clock")!!.styles.first().id)
        for (k in styled) {
            assertSame(k.id, k.styles.first(), WidgetStyles.of(Widget("a", k.id), k))
            assertSame(k.id, k.styles.first(), WidgetStyles.of(Widget("a", k.id, options = mapOf(k.styleKey to "from-a-newer-one")), k))
            // Put back to the first, nothing of it is left behind.
            val w = Widget("a", k.id, options = mapOf("x" to "y"))
            assertEquals(w, WidgetStyles.wear(WidgetStyles.wear(w, k, k.styles.last()), k, k.styles.first()))
        }
        // The three the clock had keep their names, so a saved clock is the clock it was.
        for (id in listOf("digital", "analog", "big")) assertEquals(id, WidgetStyles.of(Widget("a", "clock", options = mapOf("style" to id)))?.id)
    }

    @Test(timeout = 60_000) fun everyKindOfOursHasChoices() {
        assertEquals(listOf("android"), WidgetKinds.all.filter { it.styles.size < 3 }.map { it.id })
        for (k in styled) assertEquals(k.id, k.styles.size, k.styles.map { it.name }.distinct().size)
    }

    @Test(timeout = 60_000) fun setupsAndBackupsCarryIt() {
        val w = Widget("c", "clock", WidgetSize.Wide, WidgetPlace.Grid, mapOf("style" to "flip", "card" to "off", "color" to "#12AB34", "seconds" to "sweep"))
        val config = WidgetConfig(widgets = listOf(w))
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        assertEquals(config, json.decodeFromString<WidgetConfig>(json.encodeToString(config)))
        val saved = SetupRules.capture("s", "Mine", 1, Settings(), HomeSettings(), config)
        assertEquals(listOf(w), SetupRules.restore(saved, Settings(), HomeSettings(), WidgetConfig()).third.widgets)
    }

    @Test(timeout = 60_000) fun aStyleIsPutOnAtOnceAndUndoTakesOnlyItBack() {
        WidgetStore.updateWidgets { listOf(Widget("c", "clock", WidgetSize.Small, WidgetPlace.Grid, mapOf("hours" to "24"))) }
        val kind = WidgetKinds.byId("clock")!!
        WidgetStyles.choose("c", kind.styles.first { it.id == "pixel" })
        assertEquals(mapOf("hours" to "24", "style" to "pixel"), Widgets.byId("c")!!.options)
        Widgets.setOption("c", "card", "off")
        val undo = Toasts.action
        assertNotNull("nothing to undo it with", undo)
        undo!!.run()
        assertEquals(mapOf("hours" to "24", "card" to "off"), Widgets.byId("c")!!.options)
    }

    @Test(timeout = 60_000) fun aSizeItIsNotMadeForIsNotOfferedButStays() {
        val k = WidgetKinds.byId("random")!!
        val w = WidgetStyles.wear(Widget("r", "random", WidgetSize.Medium), k, k.styles.first { it.id == "covers" })
        assertEquals(listOf(WidgetSize.Small, WidgetSize.Medium, WidgetSize.Tall), WidgetStyles.sizes(w, k))
        assertEquals(listOf(WidgetSize.Small, WidgetSize.Tall), WidgetStyles.sizes(w.copy(size = WidgetSize.Small), k))
    }

    private var drawn by mutableStateOf<Widget?>(null)

    private fun look(w: Widget): IntArray {
        rule.runOnUiThread { drawn = w }
        // The battery and the memory are read off the main thread: a moment of real time.
        repeat(4) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); Thread.sleep(if (w.type in listOf("battery", "sysmon", "storage")) 25 else 1) }
        rule.waitForIdle()
        return now()
    }

    private fun now(): IntArray {
        val v = rule.activity.window.decorView
        val b = android.graphics.Bitmap.createBitmap(420, 220, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(b))
        return IntArray(420 * 220).also { b.getPixels(it, 0, 420, 0, 0, 420, 220) }
    }

    private fun differ(a: IntArray, b: IntArray): Int = a.indices.count { a[it] != b[it] }

    /** Each style, and each setting it offers, changes what is seen: no choice that does nothing. */
    @Test(timeout = 300_000) fun noChoiceDoesNothing() {
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.size(420.dp, 220.dp).background(Color(0xFF203040))) { drawn?.let { w -> androidx.compose.runtime.key(w) { WidgetView(w, w.size, Modifier.size(200.dp, 200.dp), interactive = false, grid = true) } } } } }
        val dead = ArrayList<String>()
        // What needs no library and no account.
        for (id in listOf("clock", "battery", "storage", "sysmon", "stats", "pip", "greeting", "sticker")) {
            val k = WidgetKinds.byId(id)!!
            val size = WidgetSize.Wide.takeIf { it in k.sizes } ?: k.sizes.last()
            val all = k.styles.map { s -> s to look(WidgetStyles.wear(Widget("w", id, size, WidgetPlace.Grid), k, s)) }
            for (i in all.indices) for (j in 0 until i) if (differ(all[i].second, all[j].second) < 200) dead += "$id: ${all[i].first.id} is ${all[j].first.id}"
            for ((s, seen) in all) {
                val w = WidgetStyles.wear(Widget("w", id, size, WidgetPlace.Grid), k, s)
                for (o in k.options.filter { it.shownFor(w) && it.key in listOf("words", "card", "weekday", "day", "hours", "seconds") }) for ((v, _) in o.choices) {
                    if (v == o.default || v == "system" || v == "12") continue
                    val a = if (o.key == "hours") look(w.copy(options = w.options + ("hours" to "12"))) else seen
                    if (differ(a, look(w.copy(options = w.options + (o.key to v)))) < 20) dead += "$id ${s.id}: ${o.key}=$v"
                }
                if (s.tint && differ(seen, look(w.copy(options = w.options + ("color" to "#FF3355")))) < 20) dead += "$id ${s.id}: color"
            }
        }
        assertTrue("these change nothing: $dead", dead.isEmpty())
    }

    @Suppress("UNCHECKED_CAST")
    /** In one cell the line under a storage bar is the free room alone, without the storage's name; where there is room it has both. */
    @Test(timeout = 60_000) fun aSmallStorageTileSaysOnlyTheFreeRoom() {
        @Suppress("UNCHECKED_CAST")
        val vols = StorageInfo::class.java.getDeclaredField("volumes\$delegate").apply { isAccessible = true }.get(StorageInfo) as androidx.compose.runtime.MutableState<List<VolumeInfo>>
        vols.value = listOf(VolumeInfo(null, 41_000_000_000, 128_000_000_000, removable = false, primary = true), VolumeInfo(null, 310_000_000_000, 512_000_000_000, removable = true))
        show()
        val k = WidgetKinds.byId("storage")!!
        fun says(text: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size
        val free = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.widgets_free, io.github.zahakj.tandem.Tx.size(41_000_000_000))
        val label = vols.value.first().label
        for (style in k.styles.filter { it.id == "bar" || it.id == "level" }) {
            look(WidgetStyles.wear(Widget("w", "storage", WidgetSize.Small, WidgetPlace.Grid), k, style))
            assertEquals("${style.id}: the free room alone", 1, says(free))
            assertEquals("${style.id}: no name", 0, rule.onAllNodes(androidx.compose.ui.test.hasText(label, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
            look(WidgetStyles.wear(Widget("w", "storage", WidgetSize.Wide, WidgetPlace.Grid), k, style))
            assertTrue("${style.id}: the name where there is room", rule.onAllNodes(androidx.compose.ui.test.hasText(label, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        }
    }

    private fun rest(on: Boolean) { (Ambient::class.java.getDeclaredField("settled\$delegate").apply { isAccessible = true }.get(Ambient) as androidx.compose.runtime.MutableState<Boolean>).value = on }

    /** With seconds on, a second makes nothing again but the seconds: no face, no card, no other digits. They go on however long nobody has used it. */
    @OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
    @Test(timeout = 120_000) fun aSecondOnlyMovesTheSeconds() {
        rule.mainClock.autoAdvance = false
        // Far from the minute, which does make the face again.
        val start = WallClock.now() - 20_000
        var at = start
        WallClock.now = { at }
        rule.setContent { TandemTheme { Box(Modifier.size(420.dp, 220.dp)) { drawn?.let { w -> androidx.compose.runtime.key(w) { WidgetView(w, w.size, Modifier.size(200.dp, 200.dp), interactive = false, grid = true) } } } } }
        val made = ArrayList<String>()
        var listening = false
        androidx.compose.runtime.Composer.setTracer(object : androidx.compose.runtime.CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { if (listening) made += info }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = listening
        })
        fun pass() {
            made.clear(); listening = true
            repeat(3) { at += 1000; rule.mainClock.advanceTimeBy(1010); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1010)); rule.mainClock.advanceTimeBy(500) }
            listening = false
        }
        val k = WidgetKinds.byId("clock")!!
        val wrong = ArrayList<String>()
        try {
            for (style in k.styles.filter { it.id != "big" }) {
                val w = WidgetStyles.wear(Widget("w", "clock", WidgetSize.Medium, WidgetPlace.Grid, mapOf("seconds" to "on")), k, style)
                at = start
                val before = look(w)
                pass()
                if (differ(before, look(w)) < 4) wrong += "${style.id}: no second passed"
                made.filter { m -> listOf("ClockWidget", "FaceWidget", ".Face ", "WidgetCard", "DialFace", "AnalogFace", "Dots", ".Flip ", "Pixels").any { it in m } }.toSet().forEach { wrong += "${style.id}: $it" }
                rest(true)
                val still = look(w)
                pass()
                if (differ(still, look(w)) < 4) wrong += "${style.id} at rest: no second passed"
                made.filter { m -> listOf("ClockWidget", "FaceWidget", ".Face ", "WidgetCard", ".Flip ").any { it in m } }.toSet().forEach { wrong += "${style.id} at rest: $it" }
                // The second comes in one step: nothing folds or slides to it, so no frame moves before the next.
                at += 1000
                var was = now(); var moved = 0
                repeat(40) { rule.mainClock.advanceTimeBy(30); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(30)); val n = now(); if (!n.contentEquals(was)) moved++; was = n }
                if (moved != 1) wrong += "${style.id} at rest: $moved frames moved for one second"
                rest(false)
            }
        } finally { listening = false; rest(false) }
        assertTrue("made again: $wrong", wrong.isEmpty())
    }

    private val dials = listOf("dial", "numerals", "blocks")

    private fun show() { rule.mainClock.autoAdvance = false; rule.setContent { TandemTheme { Box(Modifier.size(420.dp, 220.dp)) { drawn?.let { w -> androidx.compose.runtime.key(w) { WidgetView(w, w.size, Modifier.size(200.dp, 200.dp), interactive = false, grid = true) } } } } } }

    /** Only a dial sweeps. Saved from one, a sweep is plain seconds in every other style: in what is drawn and in the switch. */
    @Test(timeout = 120_000) fun aSweepFromADialIsPlainSecondsElsewhere() {
        show()
        val k = WidgetKinds.byId("clock")!!
        for (style in k.styles) {
            val w = WidgetStyles.wear(Widget("w", "clock", WidgetSize.Medium, WidgetPlace.Grid, mapOf("seconds" to "sweep")), k, style)
            val dial = style.id in dials
            assertEquals(style.id, if (dial) "sweep" else if (style.id == "big") "off" else "on", ClockFaces.seconds(w))
            val o = k.options.firstOrNull { it.key == "seconds" && it.shownFor(w) }
            if (style.id == "big") { assertEquals(null, o); continue }
            assertEquals(style.id, if (dial) "sweep" else "on", o!!.value(w))
            assertTrue(style.id, o.value(w) in o.choices.map { it.first })
            if (!dial) assertEquals("${style.id}: not as with seconds on", 0, differ(look(w), look(w.copy(options = w.options + ("seconds" to "on")))))
        }
    }

    /** A sweep moves between two seconds while Tandem is used; later it goes on by the second, and its hand stays. */
    @Test(timeout = 120_000) fun aSweepRestsAsOneStepASecond() {
        show()
        val start = WallClock.now()
        var at = start
        WallClock.now = { at }
        val k = WidgetKinds.byId("clock")!!
        fun after(ms: Long, w: Widget): IntArray { at += ms; repeat(3) { rule.mainClock.advanceTimeBy(1010) }; return look(w) }
        try {
            for (id in dials) {
                at = start; rest(false)
                val w = Widget("w", "clock", WidgetSize.Medium, WidgetPlace.Grid, mapOf("seconds" to "sweep", "style" to id))
                val bare = look(w.copy(options = w.options - "seconds"))
                val first = look(w)
                assertTrue("$id stands still", differ(first, after(400, w)) > 4)
                at = start; rest(true)
                val held = after(0, w)
                assertTrue("$id has lost its hand", differ(bare, held) > 4)
                assertEquals("$id moves between seconds at rest", 0, differ(held, after(400, w)))
                assertTrue("$id stopped", differ(held, after(1000, w)) > 4)
            }
        } finally { rest(false) }
    }

    /** With something else in front nothing ticks. */
    @Test(timeout = 120_000) fun nothingTicksWhileTandemIsAway() {
        show()
        var at = WallClock.now(); WallClock.now = { at }
        for (id in listOf("digital", "analog", "dial", "flip")) {
            val w = Widget("w", "clock", WidgetSize.Medium, WidgetPlace.Grid, mapOf("seconds" to (if (id == "dial") "sweep" else "on"), "style" to id))
            val before = look(w)
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
            at += 7000
            assertEquals("$id ticked", 0, differ(before, look(w)))
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            assertTrue("$id did not go on", differ(before, look(w)) > 4)
        }
    }

    /** A face that is drawn says the time, once. */
    @Test(timeout = 120_000) fun aDrawnFaceSaysTheTimeOnce() {
        show()
        val k = WidgetKinds.byId("clock")!!
        for (style in k.styles.filter { ClockFaces.own(it.id) || it.id == "analog" }) {
            look(WidgetStyles.wear(Widget("w", "clock", WidgetSize.Small, WidgetPlace.Grid, mapOf("hours" to "24", "seconds" to "on")), k, style))
            val said = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("22:08", substring = true)).fetchSemanticsNodes().size
            val written = rule.onAllNodes(androidx.compose.ui.test.hasText("0", substring = true)).fetchSemanticsNodes().size
            assertEquals(style.id, 1 to 0, said to written)
        }
    }

    @Test fun onlySizesAStyleIsMadeForAreOfferedWhenAdding() {
        val k = WidgetKinds.byId("random")!!
        val picks = StylePicks()
        assertEquals(k.defaultSize, picks.size(k))
        picks.set(k, k.styles.first { it.id == "covers" })
        assertEquals(WidgetSize.Small, picks.size(k))
        assertEquals(setOf(WidgetSize.Small, WidgetSize.Tall), WidgetAdd.sizes(k, false, picks.of(k)).map { GridWidgets.sizeFor(it) }.toSet())
        for (kind in styled) for (s in kind.styles) assertTrue("${kind.id} ${s.id}", WidgetAdd.sizes(kind, false, s).isNotEmpty())
    }
}
