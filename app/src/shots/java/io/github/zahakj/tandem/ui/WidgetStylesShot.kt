package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.StorageInfo
import io.github.zahakj.tandem.VolumeInfo
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Every style of every widget, at every size, on several looks; the home with them; and choosing one. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class WidgetStylesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "widgetstyles").apply { mkdirs() } }

    @After fun shut() { Lang.choose("en"); WallClock.now = { System.currentTimeMillis() } }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) { rule.mainClock.advanceTimeBy(16); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); if (it % 6 == 0) Thread.sleep(8) }
        rule.waitForIdle()
    }

    private fun picture(name: String) = File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    private fun data(theme: String? = null, tag: String = "en") {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, watchFolders = false, autoImportDone = true, look = it.look.copy(theme = theme ?: it.look.theme, homeLayout = "grid", gridScroll = "horizontal", gridRows = 3, gridRowsBelow = 3, oneRow = null)) }
        ctx.sendStickyBroadcast(
            android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("status", android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("level", 64).putExtra("scale", 100).putExtra("temperature", 310),
        )
        @Suppress("UNCHECKED_CAST")
        (StorageInfo::class.java.getDeclaredField("volumes\$delegate").apply { isAccessible = true }.get(StorageInfo) as MutableState<List<VolumeInfo>>).value =
            listOf(VolumeInfo(null, 41_000_000_000, 128_000_000_000, removable = false, primary = true), VolumeInfo(null, 310_000_000_000, 512_000_000_000, removable = true))
        val now = java.util.GregorianCalendar(2026, 5, 17, 22, 8, 24).timeInMillis
        WallClock.now = { now }
        val day = 24 * 3600_000L
        val games = io.github.zahakj.tandem.Libraries.games
        @Suppress("UNCHECKED_CAST")
        (HomeStore::class.java.getDeclaredField("sessions\$delegate").apply { isAccessible = true }.get(HomeStore) as MutableState<List<PlaySession>>).value =
            listOf(0 to 47, 1 to 80, 2 to 25, 4 to 130, 5 to 40).map { (ago, m) -> PlaySession(games[ago].key, System.currentTimeMillis() - ago * day - 60_000, m * 60L) }
    }

    /** The home, turned to where its widgets are. */
    private fun turn(to: String = WidgetStore.widgets.first().id) { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, GridWidgets.key(to)); Nav.focusTick++ }; settle(1600) }

    private fun show(w: Int, h: Int, density: Float, font: Float = 1f, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("w${w}dp-h${h}dp-mdpi")
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.recreate()
        rule.runOnUiThread {
            rule.activity.setContent { CompositionLocalProvider(LocalDensity provides Density(density, font), LocalLayoutDirection provides Lang.layoutDirection) { Themes.Driver(); TandemTheme { content() } } }
        }
        // The battery and the sizes are read off the main thread.
        settle(1200); Thread.sleep(250); settle(1200)
    }

    // ---- sheets: a row to a style, a column to a size, all as large as on the grid

    private val sizes = listOf(GridSpan(1, 1) to 53, GridSpan(1, 1) to 92, GridSpan(2, 1) to 92, GridSpan(1, 2) to 92, GridSpan(2, 2) to 92, GridSpan(2, 2) to 150)

    @Composable
    private fun Sheet(kinds: List<Pair<String, Map<String, String>>>, ground: Brush, only: (WidgetStyle) -> Boolean) = Box(Modifier.fillMaxSize().background(ground).padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for ((id, more) in kinds) {
                val kind = WidgetKinds.byId(id)!!
                for (style in kind.styles.filter(only)) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$id\n${style.name}", Modifier.width(80.dp), style = MaterialTheme.typography.labelSmall)
                    for ((span, cell) in sizes) {
                        val w = WidgetStyles.wear(Widget("$id-${style.id}-$span-$cell", id, GridWidgets.sizeFor(span), WidgetPlace.Grid, more), kind, style)
                        Box(Modifier.size((cell * span.w + 10 * (span.w - 1)).dp, (cell * span.h + 10 * (span.h - 1)).dp)) {
                            if (w.size in kind.sizes) WidgetView(w, w.size, Modifier.fillMaxSize(), interactive = false, grid = true)
                        }
                    }
                }
            }
        }
    }

    private val dark: Brush @Composable get() = Brush.linearGradient(listOf(Palette.Night, Palette.NightDeep))
    private val busy = Brush.linearGradient(listOf(Color(0xFFF7D9A0), Color(0xFF3E6FA8), Color(0xFFEFF6FF), Color(0xFF27412F), Color(0xFFE88F5A)))

    private fun sheet(name: String, vararg kinds: Pair<String, Map<String, String>>, theme: String? = null, tag: String = "en", picture: Boolean = false, font: Float = 1f, only: (WidgetStyle) -> Boolean = { true }) {
        data(theme, tag)
        val rows = kinds.sumOf { (id, _) -> WidgetKinds.byId(id)!!.styles.count(only) }
        show(1700, rows * 490 + 40, 1.5f, font) { Sheet(kinds.toList(), if (picture) busy else dark, only) }
        picture(name)
    }

    private val own: (WidgetStyle) -> Boolean = { it.id !in listOf("digital", "analog", "big") }
    private val dated = mapOf("weekday" to "on", "day" to "on")

    @Test fun clocks() = sheet("clock", "clock" to emptyMap(), only = own)
    @Test fun clocksPaper() = sheet("clock-paper", "clock" to dated, theme = "paper", only = own)

    /** Every face as the guide shows them. */
    @Test fun clocksGuide() {
        data()
        show(1600, 760, 1.5f) {
            Column(Modifier.fillMaxSize().background(dark).padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                val kind = WidgetKinds.byId("clock")!!
                for (line in kind.styles.chunked(5)) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    for (style in line) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val w = WidgetStyles.wear(Widget("g-${style.id}", "clock", GridWidgets.sizeFor(GridSpan(2, 2)), WidgetPlace.Grid), kind, style)
                        Box(Modifier.size(180.dp)) { WidgetView(w, w.size, Modifier.fillMaxSize(), interactive = false, grid = true) }
                        Text(style.name, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        picture("clock-guide")
    }

    /** No cards, on a bright and busy picture, dark words and light ones. */
    private fun bare(name: String, theme: String?, night: Boolean = false) {
        data(theme)
        val wall = if (night) nightPicture() else File(System.getProperty("tandem.shots") ?: "build/shots", "art/home/wallpaper.png")
        Store.updateSettings { it.copy(look = it.look.copy(wallTop = "file:" + wall.path)) }
        fun w(id: String, type: String, span: GridSpan, vararg o: Pair<String, String>) = Widget(id, type, GridWidgets.sizeFor(span), WidgetPlace.Grid, o.toMap() + ("card" to "off")) to span
        home(
            listOf(
                w("a", "clock", GridSpan(2, 2), "style" to "numerals"), w("b", "clock", GridSpan(2, 1), "style" to "number", "day" to "on", "weekday" to "on"), w("c", "clock", GridSpan(1, 1), "style" to "dial"), w("d", "battery", GridSpan(1, 1), "style" to "number"),
                w("e", "clock", GridSpan(2, 2), "style" to "blocks", "color" to "text"), w("f", "stats", GridSpan(2, 1), "style" to "days"), w("g", "clock", GridSpan(2, 2), "style" to "dots"), w("h", "clock", GridSpan(2, 1), "style" to "pixel"),
            ),
        )
        show(1920, 1080, 2.3f) { Stage(1920, 1080) }
        // The highlighted one has its card, so the last of them is: the rest stand on the picture.
        turn("h")
        picture(name)
    }

    /** A city at night: nearly black, with small bright windows. */
    private fun nightPicture(): File {
        val b = android.graphics.Bitmap.createBitmap(1920, 1080, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); val p = android.graphics.Paint(); val dice = java.util.Random(7)
        c.drawColor(0xFF070B18.toInt())
        for (i in 0 until 24) {
            val x = i * 80f; val top = 200f + dice.nextInt(500)
            p.color = 0xFF121A30.toInt(); c.drawRect(x, top, x + 74f, 1080f, p)
            for (y in top.toInt() + 20 until 1080 step 34) for (k in 0 until 3) if (dice.nextInt(3) == 0) { p.color = if (dice.nextBoolean()) 0xFFFFD98A.toInt() else 0xFFBFE3FF.toInt(); c.drawRect(x + 8 + k * 22, y.toFloat(), x + 22 + k * 22, y + 18f, p) }
        }
        return File(dir, "night-wall.png").also { f -> f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun bareDark() = bare("bare-dark", null)
    @Test fun barePaper() = bare("bare-paper", "paper")
    @Test fun bareNight() = bare("bare-night", null, night = true)
    @Test fun barePaperNight() = bare("bare-paper-night", "paper", night = true)
    @Test fun clocksSeconds() = sheet("clock-seconds", "clock" to mapOf("seconds" to "on", "hours" to "12", "color" to "peach"), only = own)
    @Test fun clocksArabic() = sheet("clock-ar", "clock" to dated, tag = "ar", only = own)
    @Test fun clocksLarge() = sheet("clock-large", "clock" to dated, font = 1.5f, only = own)
    @Test fun gauges() = sheet("gauges", "storage" to emptyMap(), "battery" to emptyMap(), "sysmon" to emptyMap())
    @Test fun gaugesPaper() = sheet("gauges-paper", "storage" to emptyMap(), "battery" to mapOf("words" to "off"), theme = "paper")
    @Test fun gaugesArabic() = sheet("gauges-ar", "storage" to emptyMap(), "battery" to emptyMap(), tag = "ar", font = 1.5f)
    @Test fun games() = sheet("games", "continue" to emptyMap(), "random" to emptyMap(), "stats" to emptyMap())
    @Test fun gamesPaper() = sheet("games-paper", "favorites" to mapOf("words" to "off"), "stats" to emptyMap(), "greeting" to emptyMap(), theme = "paper")
    @Test fun rest() = sheet("rest", "pip" to emptyMap(), "apps" to emptyMap(), "music" to emptyMap(), "greeting" to emptyMap())
    @Test fun restArabic() = sheet("rest-ar", "stats" to emptyMap(), "greeting" to emptyMap(), "recent" to emptyMap(), tag = "ar", font = 1.5f)

    /** The trophies' two, with drawn badges (there is no account here). */
    @Test fun badges() {
        data()
        val pics = (0 until 14).map { i -> android.graphics.drawable.ColorDrawable(android.graphics.Color.HSVToColor(floatArrayOf(i * 26f, 0.5f, 0.9f))) to "First Light" }
        show(1700, 1000, 1.5f) {
            Box(Modifier.fillMaxSize().background(dark).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val kind = WidgetKinds.byId("achievements")!!
                    for (style in kind.styles.drop(1)) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for ((span, cell) in sizes) {
                            val w = WidgetStyles.wear(Widget("a", "achievements", GridWidgets.sizeFor(span), WidgetPlace.Grid), kind, style)
                            val s = WidgetScope(w, kind, w.size, WidgetArea.Top, false, {}, true)
                            Box(Modifier.size((cell * span.w + 10 * (span.w - 1)).dp, (cell * span.h + 10 * (span.h - 1)).dp)) { WidgetCard(s, Modifier.fillMaxSize()) { _, _ -> BadgeLook(s, pics) } }
                        }
                    }
                }
            }
        }
        picture("badges")
    }

    // ---- the real home, and choosing

    private fun home(widgets: List<Pair<Widget, GridSpan>>) {
        WidgetStore.updateWidgets { widgets.map { it.first } }
        val keys = widgets.map { GridWidgets.key(it.first.id) }
        IconGridStore.update { IconGridConfig(added = keys, order = keys, spans = widgets.associate { GridWidgets.key(it.first.id) to it.second }) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null; Toasts.message = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.remember(Route.Home.key, keys[0])
    }

    private fun set(styled: Boolean): List<Pair<Widget, GridSpan>> {
        fun w(id: String, type: String, span: GridSpan, vararg o: Pair<String, String>) = Widget(id, type, GridWidgets.sizeFor(span), WidgetPlace.Grid, if (styled) o.toMap() else emptyMap()) to span
        return listOf(
            w("c", "clock", GridSpan(2, 2), "style" to "dial", "card" to "off"), w("n", "clock", GridSpan(2, 1), "style" to "flip"), w("b", "battery", GridSpan(1, 1), "style" to "level"),
            w("s", "storage", GridSpan(2, 1), "style" to "bar"), w("p", "continue", GridSpan(2, 2), "style" to "picture"), w("t", "stats", GridSpan(2, 1), "style" to "days"),
        )
    }

    @Composable
    private fun Stage(w: Int, h: Int) = Box(Modifier.size(with(LocalDensity.current) { w.toDp() }, with(LocalDensity.current) { h.toDp() }).background(Color.Black).clipToBounds()) {
        SwapStage(ScreenSlot.Top) { Box(Modifier.fillMaxSize()) { Main(1) } }
    }

    private fun homeShot(name: String, styled: Boolean, theme: String? = null, w: Int = 1920, h: Int = 1080, density: Float = 2.3f, tag: String = "en") {
        data(theme, tag); home(set(styled)); show(w, h, density) { Stage(w, h) }; turn("t"); picture(name)
    }

    @Test fun homeBefore() = homeShot("home-before", false)
    @Test fun homeAfter() = homeShot("home-after", true)
    @Test fun homePaper() = homeShot("home-paper", true, "paper")
    @Test fun homeSmall() = homeShot("home-small", true, w = 640, h = 480, density = 1f)

    private fun key(code: Int) {
        rule.runOnUiThread { for (a in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(a, code)) }
    }

    private fun choosing(name: String, w: Int, h: Int, density: Float, tag: String = "en") {
        data(tag = tag); home(set(false)); show(w, h, density) { Stage(w, h) }
        rule.runOnUiThread { WidgetUi.openMenu("c", WidgetArea.Top, false) }
        settle(900); picture("$name-0")
        var n = 1
        fun film(frames: Int) = repeat(frames) { settle(48); picture("$name-f%03d".format(n++)) }
        for (i in 0 until 5) { key(if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) android.view.KeyEvent.KEYCODE_DPAD_LEFT else android.view.KeyEvent.KEYCODE_DPAD_RIGHT); film(6); if (i > 1) { key(android.view.KeyEvent.KEYCODE_DPAD_CENTER); film(8) } }
        picture("$name-1")
        for (i in 0 until 3) { key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); film(6) }
        picture("$name-2")
        rule.runOnUiThread { WidgetUi.close() }; settle(600)
    }

    @Test fun choose() = choosing("choose", 1920, 1080, 2.3f)
    @Test fun chooseSmall() = choosing("choose-small", 640, 480, 1f)
    @Test fun chooseArabic() = choosing("choose-ar", 1920, 1080, 2.3f, "ar")

    /** Adding: the styles under the highlighted widget, L2 and R2. */
    @Test fun adding() {
        for ((name, w, h, d) in listOf(listOf("add", 1920, 1080, 2.3f), listOf("add-small", 640, 480, 1f))) {
            data()
            FocusMemory.remember(IconGrid.ADD_ROUTE + ":widgets", "w:clock")
            show(w as Int, h as Int, d as Float) { Box(Modifier.fillMaxSize().background(dark).padding(top = 40.dp)) { WidgetAddList(null, 0) {} } }
            picture("$name-0")
            repeat(5) { io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.R2); settle(300) }
            picture("$name-1")
        }
    }
}
