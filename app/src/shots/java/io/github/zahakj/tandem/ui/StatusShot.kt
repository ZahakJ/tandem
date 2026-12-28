package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.BatteryShow
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The battery and the clock on every home, both screens at their real sizes: one battery on the two screens together,
 * shown as the setting says at every charge; and on the icon grid's strip nothing touching anything else, at every
 * zoom, text size, language and choice of hints.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h2160dp-port-mdpi")
class StatusShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "status").apply { mkdirs() }
    private val wrong = ArrayList<String>()
    private var font by mutableStateOf(1f)

    @After fun tidy() { Charge.sample = null; WallClock.now = { System.currentTimeMillis() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
    }

    private fun look(change: (Look) -> Look) { Store.updateSettings { it.copy(look = change(it.look)) } }

    private fun open() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        // At its widest, whatever the time of day the test runs at.
        WallClock.now = { java.util.GregorianCalendar(2025, java.util.Calendar.JUNE, 14, 12, 58).timeInMillis }
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, font), LocalLibraryGuest provides true) {
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.size(with(d) { 1920.toDp() }, with(d) { 1080.toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.size(with(d) { 1240.toDp() }, with(d) { 1080.toDp() }).clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    private class Seen(val node: SemanticsNode, val said: String)

    /** Everything placed on the screens that says something. */
    private fun seen(): List<Seen> {
        val out = ArrayList<Seen>()
        fun walk(n: SemanticsNode) {
            if (!n.layoutInfo.isPlaced) return
            val said = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            if (!said.isNullOrBlank() && n.boundsInRoot.width > 1f && n.boundsInRoot.height > 1f) out += Seen(n, said)
            // What a thing says stands for what is in it.
            if (SemanticsProperties.ContentDescription in n.config) return
            n.children.forEach { walk(it) }
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    private fun batteries(all: List<Seen>, level: Int) = all.filter { it.said.startsWith(Tx.s(R.string.monitor_battery, level)) }

    @Test fun everyHomeAndChoice() {
        open()
        val charges = listOf(Charge(12, false), Charge(64, true), Charge(100, false))
        val strips = ArrayList<Pair<String, Bitmap>>()
        for (layout in listOf("grid", "shelves", "carousel", "list", "console", "orbit", "spotlight", "stage", "prism")) {
            look { it.copy(homeLayout = layout) }
            settle(3000)
            for (show in BatteryShow.ids) for (charge in charges) {
                look { it.withBattery(show) }
                Charge.sample = charge
                settle(400)
                val there = batteries(seen(), charge.level)
                val want = if (show == BatteryShow.OFF) 0 else 1
                if (there.size != want) wrong += "$layout $show ${charge.level}: ${there.size} batteries"
                // Prism's bare bar leaves both to the other screen.
                val top = there.firstOrNull()?.let { it.node.boundsInRoot.top < 1080f }
                if (top != null && top != (layout != "prism")) wrong += "$layout $show ${charge.level}: on the wrong screen"
                if (layout == "grid" || layout == "carousel" || (layout == "prism" && charge.level == 12)) {
                    val b = SettingsClarityShot.picture(rule.activity)
                    val y = if (layout == "prism") 1080 else 0
                    val from = if (layout == "prism") 0 else 700
                    val s = Bitmap.createBitmap(1220, 130, Bitmap.Config.ARGB_8888)
                    Canvas(s).drawBitmap(b, Rect(from, y, from + 1220, y + 130), Rect(0, 0, 1220, 130), null)
                    b.recycle()
                    strips += "$layout-$show-${charge.level}" to s
                }
            }
        }
        val sheet = Bitmap.createBitmap(2 * 1226, (strips.size + 1) / 2 * 136, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); c.drawColor(android.graphics.Color.WHITE)
        strips.forEachIndexed { i, (_, s) -> c.drawBitmap(s, (i % 2 * 1226).toFloat(), (i / 2 * 136).toFloat(), null); s.recycle() }
        save("choices", sheet)
        assertEquals(emptyList<String>(), wrong)
    }

    private fun save(name: String, b: Bitmap) { File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }

    @Test fun gridStripKeepsApart() {
        open()
        Charge.sample = Charge(100, true)
        look { it.copy(homeLayout = "grid", clock = "12").withBattery(BatteryShow.BOTH) }
        settle(3000)
        val high = 36f * 369f / 160f
        fun check(what: String) {
            val strip = seen().filter { it.node.boundsInRoot.top < high - 4 && it.node.boundsInRoot.left < 1920f }
            val battery = batteries(strip, 100).singleOrNull() ?: run { wrong += "$what: no battery"; return }
            val clock = strip.singleOrNull { it.said == Clock.format(java.util.Date(WallClock.now())) } ?: run { wrong += "$what: no clock"; return }
            // Every one against the rest: the readouts, the zoom hint, the bar's buttons, the name.
            for (mine in strip) {
                if (mine.node.boundsInRoot.width > 900f) continue
                val r = mine.node.boundsInRoot
                if ((mine === battery || mine === clock) && r.bottom > high + 1 || r.left < 0 || r.right > 1920f) wrong += "$what: ${mine.said} leaves the strip $r"
                for (o in strip) {
                    if (o === mine) continue
                    val q = o.node.boundsInRoot
                    // What holds it, or a layer over the whole screen, is not beside it.
                    if (q.left <= r.left && q.right >= r.right && q.top <= r.top && q.bottom >= r.bottom) continue
                    if (q.left < r.right - 1 && r.left < q.right - 1 && q.top < r.bottom && r.top < q.bottom) wrong += "$what: ${mine.said} touches ${o.said.take(30)}"
                }
            }
        }
        for (tag in listOf("en", "fr", "es", "pt-BR", "ar", "ja", "zh-CN")) for (f in listOf(1f, 1.3f)) for (hints in listOf("icons", "words")) for (bar in listOf(true, false)) {
            Lang.choose(tag); font = f
            look { it.copy(hintStyle = hints, systemBar = bar) }
            for (across in listOf(4, 8)) {
                look { it.copy(gridAcross = across) }
                settle(600)
                check("$tag $f $hints bar=$bar across=$across")
            }
            if (f == 1.3f && hints == "words") {
                val b = SettingsClarityShot.picture(rule.activity)
                save("strip-$tag-${if (bar) "bar" else "nobar"}", Bitmap.createBitmap(b, 0, 0, 1920, 330)); b.recycle()
            }
        }
        // The highlight on the bar: its button's name joins the strip.
        for (tag in listOf("fr", "en")) for (id in SystemBar.shownIds()) {
            Lang.choose(tag); font = 1.3f
            look { it.copy(systemBar = true, hintStyle = "words") }
            io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.Bar(id)
            TopBarFocus.hold(this, true)
            settle(400)
            check("$tag on $id")
        }
        File(dir, "strip.txt").writeText(wrong.joinToString("\n"))
        assertEquals(emptyList<String>(), wrong)
    }

    /** The other places with a clock of their own: each battery choice, and the clock switched off. */
    @Test fun clocks() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        Charge.sample = Charge(64, false)
        rule.mainClock.autoAdvance = false
        val places = 4
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1.5f, 1f)) {
                TandemTheme {
                    val now by rememberMinute()
                    val d = LocalDensity.current
                    Column(Modifier.background(Palette.Night)) {
                        for (row in 0 until places / 2) androidx.compose.foundation.layout.Row {
                            for (i in 0 until 2) Box(Modifier.size(with(d) { 930.toDp() }, with(d) { 780.toDp() }), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                when (row * 2 + i) {
                                    0 -> ClockFace()
                                    1 -> StartHeader { 1f }
                                    2 -> HomeClock(now.time, null, null)
                                    else -> IdleClock(now.time, null, 12, Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
        }
        for (show in BatteryShow.ids) for (clock in listOf("24", "off")) {
            look { it.copy(clock = clock).withBattery(show) }
            settle(1500)
            val all = seen()
            // The idle clock has no battery: the pill beside it does.
            val want = if (show == BatteryShow.OFF) 0 else places - 1
            val there = batteries(all, 64).size
            if (there != want) wrong += "$show $clock: $there batteries, not $want"
            val times = all.count { Regex("\\d\\d:\\d\\d").matches(it.said) }
            if (times != if (clock == "off") 0 else places) wrong += "$show $clock: $times clocks"
            save("clocks-$show-$clock", SettingsClarityShot.picture(rule.activity))
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** The big clocks at their widest, the 12-hour one in every language: whole in the narrowest widget and on a whole lower screen. */
    @Test fun bigClocksHoldTheWidestTime() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        val at = java.util.GregorianCalendar(2025, java.util.Calendar.JUNE, 14, 12, 58).timeInMillis
        WallClock.now = { at }
        var on by mutableStateOf(Triple(0, 537, 1f))
        rule.setContent {
            val (what, wide, large) = on
            CompositionLocalProvider(LocalDensity provides Density(2f, large)) { TandemTheme { androidx.compose.runtime.key(on, Lang.locale) {
                Box(Modifier.size(wide.dp, 300.dp).background(Palette.Night).clipToBounds(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    when (what) { 0 -> IdleClock(at, null, 12, Modifier.fillMaxSize()); 1 -> HomeClock(at, null, null); else -> ClockFace() }
                }
            } } }
        }
        var clocks = 0
        for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (what in 0..2) for (wide in if (what == 0) listOf(110, 160, 220, 300, 420, 537) else listOf(489, 537)) for (large in listOf(1f, 1.3f)) {
            rule.runOnUiThread { Lang.choose(lang); look { it.copy(clock = "12") }; on = Triple(what, wide, large) }
            settle(400)
            val all = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            for (n in all) {
                val said = n.config[SemanticsProperties.Text].joinToString { it.text }
                if (!Regex(".*(12|0):58.*").matches(said)) continue
                clocks++
                val lines = ArrayList<androidx.compose.ui.text.TextLayoutResult>().also { l -> n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(l) }
                val short = maxOf(lines.maxOfOrNull { it.multiParagraph.maxIntrinsicWidth - it.size.width } ?: 0f, n.size.width - n.boundsInRoot.width)
                if (short > 1.5f) wrong += "$lang ${listOf("idle", "home", "face")[what]} $wide dp x$large: \"$said\" lacks ${(short / 2).toInt()} dp"
            }
        }
        File(dir, "big-clocks.txt").writeText("$clocks clocks\n" + wrong.joinToString("\n"))
        assertEquals("clocks seen", 7 * 10 * 2, clocks)
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun beforeAndAfter() {
        open()
        Charge.sample = Charge(64, false)
        look { it.copy(homeLayout = "grid").withBattery(BatteryShow.BOTH) }
        settle(4000)
        save("grid", SettingsClarityShot.picture(rule.activity))
    }
}
