package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** The home made anew: what it tells of first is what gets the highlight, never the first tile for a moment before. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class BannerFirstTest : BannerHome() {
    @After fun tidy() { HomeExtras.cardKey = null; HomeExtras.recentOpen = false; ExtrasStore.update { it.copy(continueCard = true, recentStrip = "button") } }

    private fun frame() { rule.mainClock.advanceTimeByFrame(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }

    private fun banners(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(BannerLayerKey), useUnmergedTree = true).fetchSemanticsNodes().map { it.config[BannerLayerKey].item.key }

    private val first get() = IconGridStore.config.order.first { it.isNotEmpty() }

    /** What [look] sees in each of the first [FRAMES] frames after a start with [key] remembered, or nothing. By the last one [lands] has the highlight. */
    private fun start(key: String?, lands: String = key!!, prepare: () -> Unit = {}, look: (Int) -> List<String> = { banners() }): Set<String> {
        rule.runOnUiThread { shown.value = {} }
        settle(600)
        rule.runOnUiThread {
            IconGrid.spot = null; Selection.current = Selected.Home
            if (key != null) FocusMemory.remember(home, key) else FocusMemory.forget(home)
            prepare()
            shown.value = null
        }
        val seen = LinkedHashSet<String>()
        val was = IconGrid.spot
        var waited = 0
        repeat(FRAMES) { i ->
            frame(); seen += look(i)
            if (IconGrid.spot === was && Selection.page == Selected.Home) waited++
        }
        assertTrue("$key: some frames come before the highlight", waited > 0)
        assertEquals("$key: the highlight is there within $FRAMES frames", lands, FocusMemory.holder(home))
        return seen
    }

    @Test(timeout = LIMIT) fun theRememberedTileIsFirst() {
        open()
        for (key in listOf(tools.first(), tools.last(), widget("battery"))) {
            assertNotEquals("another than the first", key, first)
            assertEquals("start on $key", setOf(key), start(key))
        }
        // An app in the dock has no banner, and the first tile's doesn't stand in for it.
        assertEquals("start in the dock", emptySet<String>(), start("app:tandem:settings") - "${IconGrid.DOCKED}tandem:settings")
        // Nor for an empty spot.
        val gap = gapKey(IconGrid.home!!.slots.size + 1)
        assertEquals("start on an empty spot", emptySet<String>(), start(gap) - gap)
    }

    /** Nothing remembered: the Continue card leads the home and gets the highlight. */
    @Test(timeout = LIMIT) fun nothingRememberedWithTheCard() {
        open()
        assertEquals(setOf("card:${Collections.continuePlaying().first().key}"), start(null, HomeExtras.RESUME))
    }

    /** Without the card the first tile gets the highlight, and its banner is there at once. */
    @Test(timeout = LIMIT) fun nothingRememberedWithoutTheCard() {
        open()
        ExtrasStore.update { it.copy(continueCard = false) }
        assertEquals(setOf(first), start(null, first))
    }

    /** The card remembered, on the game it was turned to. */
    @Test(timeout = LIMIT) fun theCardRemembered() {
        open()
        val game = Collections.continuePlaying()[1]
        assertEquals(setOf("card:${game.key}"), start(HomeExtras.RESUME, prepare = { HomeExtras.cardKey = game.key }))
    }

    /** A game of the strip of recent ones remembered, another than the card's. */
    @Test(timeout = LIMIT) fun aRecentGameRemembered() {
        open()
        val game = Collections.continuePlaying()[1]
        assertEquals(setOf("card:${game.key}"), start(HomeExtras.recentKey(game), prepare = { HomeExtras.recentOpen = true }))
    }

    /** The large names on the top screen. */
    private fun names(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.boundsInRoot.right < 1920f && it.size.height >= 60 }.flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    /** The banner over more rows, and the details over one plain row, start the same way. */
    @Test(timeout = LIMIT) fun theOtherGridsToo() {
        open()
        val clock = IconGrid.spot!!.title
        val tool = BuiltInApps.all.first { it.key == tools.last() }.title
        val game = Collections.continuePlaying().first().title
        for (rows in listOf(2, 1)) {
            Store.updateSettings { it.copy(look = it.look.copy(gridRows = rows, oneRow = null, gridHeroSplit = if (rows == 2) 0.35f else 0f)) }
            for ((key, title) in listOf(tools.last() to tool, HomeExtras.RESUME to game)) {
                val seen = start(key) { names() }
                assertTrue("$rows rows, $key: $title in $seen", title in seen)
                assertFalse("$rows rows, $key: $clock in $seen", clock in seen)
            }
            // The dock has no place there: the first tile's stays, as it does while the dock has the highlight.
            assertTrue("$rows rows, the dock", clock in start("app:tandem:settings") { names() })
        }
    }

    /** The first frames of a start in order, on the card; "before" has the first tile told of until the highlight lands, as it was. */
    @Test(timeout = LIMIT) fun pictures() {
        open()
        val tile = IconGrid.spot!!
        assertEquals(first, tile.key)
        for (name in listOf("before", "after")) {
            val at = listOf(0, 2, 4, 8, 12, 16, 24, 36, 59)
            val sheet = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(sheet)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 24f; setShadowLayer(4f, 0f, 0f, android.graphics.Color.BLACK) }
            val seen = start(null, HomeExtras.RESUME, prepare = { if (name == "before") IconGrid.spot = tile }) { i ->
                val n = at.indexOf(i)
                if (n >= 0) {
                    val b = shot()
                    val x = n % 3 * 640; val y = n / 3 * 360
                    c.drawBitmap(b, android.graphics.Rect(0, 0, 1920, 1080), android.graphics.Rect(x, y, x + 636, y + 358), p)
                    c.drawText("frame ${i + 1}", x + 12f, y + 346f, p)
                    b.recycle()
                }
                banners()
            }
            save("first-$name", sheet)
            assertEquals(name, name == "before", tile.key in seen)
        }
    }

    private companion object {
        const val FRAMES = 60
        /** The longest one of these may take (ms). */
        const val LIMIT = 240_000L
    }
}
