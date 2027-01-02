package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.StorageInfo
import io.github.zahakj.tandem.VolumeInfo
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.UpNextEntry
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetSize
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * The widgets people had before there were styles look as they did in 0.18.0, pixel for pixel. The pictures in
 * resources/widgets018 were drawn by this same file in 0.18.0's code (`-Ptandem.shots` with the picture missing writes it).
 * A widget meant to change is taken out here, or its picture made anew, on purpose.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h640dp-land-mdpi")
class WidgetsAsBeforeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Spot(val name: String, val w: Widget, val x: Int, val y: Int, val wide: Int, val high: Int)

    private val spots: List<Spot> = buildList {
        val cells = mapOf(WidgetSize.Small to (86 to 86), WidgetSize.Medium to (182 to 86), WidgetSize.Tall to (86 to 182), WidgetSize.Wide to (182 to 182))
        var x = 8; var y = 8; var line = 0
        fun put(type: String, size: WidgetSize, vararg o: Pair<String, String>) {
            val (wide, high) = cells.getValue(size)
            if (x + wide > 792) { x = 8; y += line + 8; line = 0 }
            add(Spot("$type $size ${o.toList()}", Widget("w$this$size".hashCode().toString(), type, size, WidgetPlace.Grid, o.toMap()), x, y, wide, high))
            x += wide + 8; line = maxOf(line, high)
        }
        val s = "seconds" to "on"; val h12 = "hours" to "12"; val h24 = "hours" to "24"
        val analog = "style" to "analog"; val big = "style" to "big"
        put("clock", WidgetSize.Small, h24); put("clock", WidgetSize.Medium, h12, s); put("clock", WidgetSize.Medium, h24, s); put("clock", WidgetSize.Medium, h12); put("clock", WidgetSize.Small, analog, h12, s)
        put("clock", WidgetSize.Wide, h12, s); put("clock", WidgetSize.Wide, analog, h12, s); put("clock", WidgetSize.Tall, analog, h24, s); put("clock", WidgetSize.Tall, big, h24, s); put("clock", WidgetSize.Medium, analog, h12, s)
        put("clock", WidgetSize.Medium, big, h12); put("clock", WidgetSize.Small, analog); put("battery", WidgetSize.Small); put("battery", WidgetSize.Medium); put("greeting", WidgetSize.Medium)
        put("battery", WidgetSize.Tall); put("storage", WidgetSize.Small); put("storage", WidgetSize.Medium, "list" to "none"); put("upnext", WidgetSize.Medium); put("upnext", WidgetSize.Wide)
    }

    @Before fun up() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx); WidgetStore.init(ctx); HomeStore.init(ctx); PlayNextStore.init(ctx)
        val at = java.util.GregorianCalendar(2026, 5, 17, 22, 8, 24).timeInMillis
        WallClock.now = { at }
        ctx.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("status", android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("level", 64).putExtra("scale", 100).putExtra("temperature", 310))
        @Suppress("UNCHECKED_CAST")
        (StorageInfo::class.java.getDeclaredField("volumes\$delegate").apply { isAccessible = true }.get(StorageInfo) as androidx.compose.runtime.MutableState<List<VolumeInfo>>).value =
            listOf(VolumeInfo(null, 41_000_000_000, 128_000_000_000, removable = false, primary = true))
        PlayNextStore.updateList { listOf(UpNextEntry(note = "Finish the castle", added = 1), UpNextEntry(note = "A short one", added = 2)) }
    }

    @After fun down() { rest(false); WallClock.now = { System.currentTimeMillis() }; PlayNextStore.updateList { emptyList() }; Store.updateSettings { s -> s.copy(reduceMotion = false, look = s.look.copy(theme = io.github.zahakj.tandem.data.Settings().look.theme)) } }

    @Suppress("UNCHECKED_CAST")
    private fun rest(on: Boolean) { (Ambient::class.java.getDeclaredField("settled\$delegate").apply { isAccessible = true }.get(Ambient) as androidx.compose.runtime.MutableState<Boolean>).value = on }

    private fun draw(): Bitmap {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        return Bitmap.createBitmap(800, 640, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }

    private fun compare(name: String, theme: String?) {
        // The theme at once, without a fade.
        Store.updateSettings { it.copy(reduceMotion = true, look = it.look.copy(theme = theme ?: it.look.theme)) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Themes.Driver()
            TandemTheme {
                Box(Modifier.size(800.dp, 640.dp).background(Palette.NightDeep)) {
                    for (s in spots) Box(Modifier.offset(s.x.dp, s.y.dp).size(s.wide.dp, s.high.dp)) { WidgetView(s.w, s.w.size, Modifier.size(s.wide.dp, s.high.dp), interactive = false, grid = true) }
                }
            }
        }
        // The battery is read off the main thread.
        var tries = 0
        while (rule.onAllNodesWithText("64", substring = true).fetchSemanticsNodes().size < 3) { check(tries++ < 400) { "the battery never came" }; Thread.sleep(10); rule.mainClock.advanceTimeBy(50) }
        rule.mainClock.advanceTimeBy(3000)
        val now = draw()
        val shots = System.getProperty("tandem.shots")
        if (shots != null) File(shots, "widgets018").apply { mkdirs() }.let { d -> File(d, "$name.png").outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val kept = javaClass.getResourceAsStream("/widgets018/$name.png")
        if (shots != null && kept == null) return
        assertNotNull("no picture of 0.18.0's widgets", kept)
        val before = BitmapFactory.decodeStream(kept, null, BitmapFactory.Options().apply { inScaled = false })!!
        val changed = other(before, now).map { "$it" } + run {
            // Half a minute without input changes nothing on them either.
            rest(true); rule.mainClock.advanceTimeBy(3000)
            other(before, draw()).map { "$it, at rest" }
        }
        assertTrue("not as in 0.18.0: $changed", changed.isEmpty())
    }

    /** The widgets that differ, and by how many pixels; a rounding step of a color, which nobody can see, is none. */
    private fun other(a: Bitmap, b: Bitmap): List<String> = spots.mapNotNull { s ->
        var n = 0
        for (y in s.y until s.y + s.high) for (x in s.x until s.x + s.wide) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            if ((0..24 step 8).any { abs((p ushr it and 255) - (q ushr it and 255)) > 2 }) n++
        }
        if (n > 0) "${s.name}: $n" else null
    }

    @Test(timeout = 120_000) fun inTheDark() = compare("dark", null)
    @Test(timeout = 120_000) fun inTheLight() = compare("light", "paper")
}
