package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.saves.SaveDesk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The top screen as the Thor has it (1920 x 1080), a folder of Windows games open: Y's card on a tile low on the page
 * with every row such a game has, at the normal and the largest text size, no row under the hint; and a tile picked up
 * in the first row, whole with its ring and glow, while the others stay where they are. Pictures: <shots>/liftclip/.
 * Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class LiftClipShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "liftclip").apply { mkdirs() } }
    private val id = "pcfolder"
    private val desk = SaveUi.desk

    @After fun putBack() { SaveUi.desk = desk; IconGrid.closeMenu(); IconGrid.openFolder = null }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun picture(save: String? = null): Bitmap = SettingsClarityShot.picture(rule.activity).also { b ->
        if (save != null) File(dir, "$save.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class Desk(from: SaveDesk) : SaveDesk by from { override val on = true; override val place = "PC" }

    private fun open(lang: String, font: Float, across: Int = 0, folder: Boolean = true, full: Boolean = false, cache: Int? = null): List<String> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        if (cache != null) gatedLoader(ctx, cache)
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "grid", gridFolders = if (full) FolderOpen.FULLSCREEN else "", gridScroll = if (folder) it.look.gridScroll else "vertical")) }
        val drawn = Libraries.all.orEmpty().flatMap { it.games }
        val pc = Platforms.all(ctx).first { it.id == "windows" }
        val games = List(20) { i -> drawn[i % drawn.size].let { d -> Game(pc, File("/sdcard/ROMs/windows/${d.title}${if (i < drawn.size) "" else " ${i / drawn.size + 1}"}.pcgame"), d.title, null) } }
        val metas = games.mapIndexed { i, g -> g.key to drawn[i % drawn.size].meta }.toMap()
        Store.updateAll(metas.mapValues { (_, m) -> { _: io.github.zahakj.tandem.data.GameMeta -> m } })
        val roms = File(dir, "art/roms").apply { mkdirs() }
        Libraries.all = Libraries.all.orEmpty() + PlatformLibrary(pc, games, ArtIndex(listOf("windows"), false, listOf(roms), roms))
        // Every player the system knows is installed, and saves are kept on a PC: the rows both bring.
        @Suppress("UNCHECKED_CAST")
        (Emulators::class.java.getDeclaredField("installed\$delegate").apply { isAccessible = true }.get(Emulators) as MutableState<Set<String>>).value = pc.allPlayers.map { it.packageName }.toSet()
        SaveUi.desk = Desk(desk)
        val keys = games.map { "game:${it.key}" }
        IconGridStore.update { c -> c.copy(folders = c.folders.filter { it.id != id } + HomeFolder(id, "Windows", keys, across = across)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; IconGrid.closeMenu(); TextEntry.request = null
        while (Nav.back()) Unit
        Nav.menuFor = null
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, font), LocalLibraryGuest provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Themes.Driver()
                    SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                }
            }
        }
        settle(4000)
        if (folder) IconGrid.openFolder = id
        settle(2500)
        return keys
    }

    private fun focus(key: String) {
        rule.runOnUiThread { FocusMemory.remember(IconGrid.folderRoute(id), key); Nav.focusTick++ }
        settle(1200)
    }

    private fun menu(name: String, lang: String, font: Float) {
        val keys = open(lang, font)
        val low = keys[2 * 7 + 1]
        focus(low)
        rule.runOnUiThread { IconGrid.openMenu(low, id) }
        settle(2000)
        picture("$name-$lang").recycle()
        fun last(word: Int) = rule.onAllNodes(hasText(Tx.s(word)), useUnmergedTree = true).fetchSemanticsNodes().last()
        val edit = last(R.string.grid_lift_edit)
        assertTrue("every row a Windows game has", rule.onAllNodes(hasText(Tx.s(R.string.menus_game_emulator)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        val end = edit.positionInRoot.y + edit.size.height
        val hint = rule.onAllNodes(hasText(Tx.s(R.string.grid_lift_hold_move)), useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()
        assertTrue("Edit ends at $end, the hint starts at ${hint?.positionInRoot?.y}", hint == null || end <= hint.positionInRoot.y)
        rule.runOnUiThread { IconGrid.closeMenu() }; settle(800)
    }

    @Test fun menuLow() = menu("menu", "en", 1f)
    @Test fun menuLowArabic() = menu("menu", "ar", 1f)
    @Test fun menuLowLargest() = menu("menu-largest", "en", 1.3f)
    @Test fun menuLowLargestArabic() = menu("menu-largest", "ar", 1.3f)
    /** Android 14's largest. */
    @Test fun menuLowTwice() = menu("menu-twice", "en", 2f)

    /** How much of the page's far half (tiles that are not in hand) differs. */
    private fun moved(a: Bitmap, b: Bitmap, rtl: Boolean): Int {
        var n = 0
        val from = if (rtl) 120 else 1000
        for (y in 260 until 1000 step 4) for (x in from until from + 800 step 4) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            if (kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255)) > 60) n++
        }
        return n
    }

    private fun lifted(name: String, lang: String, across: Int = 0, full: Boolean = false, at: Int = 0) {
        val keys = open(lang, 1f, across, full = full)
        assertEquals(full, FolderOpen.fullscreen)
        focus(keys[at])
        val rest = picture("$name-rest-$lang")
        rule.runOnUiThread { startMove(keys[at], id, IconGrid.folderShown!!.slots, announce = false) }
        repeat(8) { i -> rule.mainClock.advanceTimeBy(32); rule.waitForIdle(); picture().let { b -> assertTrue("the others stay, frame $i", moved(rest, b, lang == "ar") < 200); b.recycle() } }
        settle(700)
        picture("$name-$lang").recycle()
        rule.runOnUiThread { cancelMoveNow() }
        repeat(12) { i -> rule.mainClock.advanceTimeBy(64); rule.waitForIdle(); picture().let { b -> assertTrue("and as it goes down, frame $i", moved(rest, b, lang == "ar") < 200); b.recycle() } }
        rest.recycle()
    }

    @Test fun liftedFirstRow() = lifted("lifted", "en")
    @Test fun liftedFirstRowArabic() = lifted("lifted", "ar")
    @Test fun liftedBig() = lifted("lifted-big", "en", across = 4)
    @Test fun liftedBigArabic() = lifted("lifted-big", "ar", across = 4)

    /** Scrolled, a tile whose row stands at the top edge comes clear of it. */
    @Test fun liftedScrolled() {
        val keys = open("en", 1f, across = 4)
        focus(keys[16])
        picture("scrolled-rest").recycle()
        rule.runOnUiThread { startMove(keys[8], id, IconGrid.folderShown!!.slots, announce = false) }
        settle(1500)
        // Drawn twice: the first drawing after a long wait can still be the one before the picture came.
        picture("scrolled-first").recycle()
        picture("scrolled-lifted").recycle()
        rule.runOnUiThread { cancelMoveNow() }; settle(800)
        assertEquals(null, IconGrid.moving)
    }

    /** The home grid that scrolls down, its first row. */
    @Test fun liftedHomeVertical() {
        open("en", 1f, folder = false)
        rule.runOnUiThread { val slots = IconGrid.home!!.slots.toList(); startMove(slots.first { it.startsWith("s:") }, null, slots, announce = false) }
        settle(1500)
        picture("home-vertical-lifted").recycle()
        rule.runOnUiThread { cancelMoveNow() }; settle(800)
    }

    /** A folder that opens full page: a big tile at either side and in the first row stays on the screen, ring and all. */
    @Test fun liftedFullPage() = lifted("full-big", "en", across = 4, full = true)
    @Test fun liftedFullPageArabic() = lifted("full-big", "ar", across = 4, full = true)
    @Test fun liftedFullPageSmall() = lifted("full", "en", full = true)
    @Test fun liftedFullPageEnd() {
        val keys = open("en", 1f, across = 4, full = true)
        focus(keys[3])
        rule.runOnUiThread { startMove(keys[3], id, IconGrid.folderShown!!.slots, announce = false) }
        settle(1000)
        picture("full-big-end").recycle()
        rule.runOnUiThread { cancelMoveNow() }; settle(800)
    }

    /** Shut, no picture is read from its file: only what is in memory, or on the screen, can be drawn. */
    private val gate = MutableStateFlow(true)

    private fun gatedLoader(ctx: android.content.Context, cache: Int) = coil.Coil.setImageLoader(
        coil.ImageLoader.Builder(ctx).dispatcher(kotlinx.coroutines.Dispatchers.IO)
            .memoryCache { coil.memory.MemoryCache.Builder(ctx).maxSizeBytes(cache).build() }
            .components {
                add(coil.decode.Decoder.Factory { result, options, loader ->
                    val real = coil.decode.BitmapFactoryDecoder.Factory().create(result, options, loader)
                    coil.decode.Decoder { gate.first { it }; real.decode() }
                })
            }.build(),
    )

    /** The mean color of the middle of [title]'s picture, the topmost one: the tile's own, or the one Y's card holds. */
    private fun look(title: String): IntArray? {
        val n = rule.onAllNodes(hasContentDescription(title), useUnmergedTree = true).fetchSemanticsNodes().lastOrNull() ?: return null
        val r = n.boundsInRoot
        val b = picture()
        val sum = LongArray(3)
        var c = 0
        for (i in 6..14) for (j in 6..14) {
            val x = (r.left + r.width * i / 20f).toInt(); val y = (r.top + r.height * j / 20f).toInt()
            if (x !in 0 until b.width || y !in 0 until b.height) continue
            val p = b.getPixel(x, y); sum[0] += (p shr 16 and 255).toLong(); sum[1] += (p shr 8 and 255).toLong(); sum[2] += (p and 255).toLong(); c++
        }
        b.recycle()
        return if (c == 0) null else IntArray(3) { (sum[it] / c).toInt() }
    }

    /**
     * No frame of a tile in hand is without its picture: Y's card opening and closing, the pick-up, a step along the
     * grid, the drop. With no file read from the moment it rests, with a usual cache and with one that keeps nothing.
     */
    private fun keepsItsPicture(cache: Int) {
        val keys = open("en", 1f, across = 4, cache = cache)
        val bad = StringBuilder()
        // A picture too small for its tile (shown whole over its blur), a see-through one, plain boxes.
        for (at in listOf(8, 9, 10, 5)) {
            gate.value = true
            focus(keys[at])
            settle(1500)
            val title = Libraries.all.orEmpty().last().games[at].title
            val rest = look(title)!!
            gate.value = false
            fun watch(what: String, frames: Int) {
                val off = (0 until frames).filter { f -> rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); look(title).let { n -> (n == null || (0..2).sumOf { kotlin.math.abs(n[it] - rest[it]) } > 90).also { b -> if (b) { bad.append("$what $f: ${n?.toList()} for ${rest.toList()}\n"); picture("bad-$cache-$at-${what.replace(' ', '-')}-$f").recycle() } } } }
                if (off.isNotEmpty()) { bad.append("$title, $what: frames $off\n"); picture("art-$cache-$at-${what.replace(' ', '-')}").recycle() }
            }
            rule.runOnUiThread { IconGrid.openMenu(keys[at], id) }
            watch("card opens", 24)
            rule.runOnUiThread { IconGrid.closeMenu() }
            watch("card closes", 24)
            rule.runOnUiThread { startMove(keys[at], id, IconGrid.folderShown!!.slots, announce = false) }
            watch("picked up", 24)
            val before = IconGrid.moving!!.order.toList()
            rule.runOnUiThread {
                val k = if (at % 4 == 0) android.view.KeyEvent.KEYCODE_DPAD_RIGHT else android.view.KeyEvent.KEYCODE_DPAD_LEFT
                rule.activity.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, k)); rule.activity.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, k))
            }
            watch("a step", 24)
            if (before == IconGrid.moving?.order?.toList()) bad.append("$title did not move\n")
            rule.runOnUiThread { cancelMoveNow() }
            watch("put back", 24)
        }
        gate.value = true
        File(dir, "art-$cache.txt").writeText(bad.toString())
        assertEquals("", bad.toString())
    }

    @Test fun keepsItsPicture() = keepsItsPicture(64 * 1024 * 1024)
    @Test fun keepsItsPictureWithASmallCache() = keepsItsPicture(64 * 1024)
}
