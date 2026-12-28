package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.ArtHome
import io.github.zahakj.tandem.data.ArtOrigin
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.ScreenArt
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.inside.GamePictures
import io.github.zahakj.tandem.inside.InsideGame
import io.github.zahakj.tandem.inside.MadeUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

/**
 * A library with no art at all, before and after the pictures in the games' own files (inside/GamePictures.kt), both
 * screens side by side. Every game file is made up here ([MadeUp]). Pictures: <shots>/inside/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class GamePicturesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "inside").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(15) }
    }

    private fun picture(save: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$save.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private var artRow: SettingRow? = null

    private fun argb(c: Long) = c.toInt()

    /** A little drawn picture of [w] by [h]: a sky, a moon, hills and a hero in blocks, in the colours of [a] and [b]. */
    private fun drawn(w: Int, h: Int, a: Long, b: Long): (Int, Int) -> Int = { x, y ->
        val fx = x / w.toFloat(); val fy = y / h.toFloat()
        val hill = 0.66f + 0.10f * kotlin.math.sin(fx * 9f)
        val near = 0.82f + 0.05f * kotlin.math.sin(fx * 14f + 2f)
        val wide = w.toFloat() / h
        when {
            hypot((fx - 0.5f) * wide, fy - 0.60f) < 0.13f -> argb(0xFFFFF3D6)
            hypot((fx - 0.5f) * wide, fy - 0.80f) < 0.17f -> argb(b)
            fy > near -> argb(0xFF1C1630)
            fy > hill -> argb(b)
            hypot((fx - 0.74f) * wide, fy - 0.27f) < 0.15f -> argb(0xFFFFE9A8)
            (x * 7 + y * 13) % 61 == 0 && fy < 0.5f -> argb(0xFFFFFFFF)
            else -> argb(a)
        }
    }

    private val palette = listOf(0xFFFF00FF, 0xFFFFF3D6, 0xFFE8553D, 0xFF1C1630, 0xFFFFE9A8, 0xFFFFFFFF, 0xFF3C6FE0).map { it.toInt() }

    private fun games(roms: File): Map<String, List<Pair<String, ByteArray>>> {
        fun sfo(t: String) = MadeUp.sfo(mapOf("CATEGORY" to "UG", "TITLE" to t))
        fun ds(sky: Int) = { x: Int, y: Int -> palette.indexOf(drawn(32, 32, palette[6].toLong() and 0xFFFFFFFF, palette[2].toLong() and 0xFFFFFFFF)(x, y)).let { if (it == 6 && sky != 6) sky else it }.coerceAtLeast(0) }
        fun smdh(t: String, a: Long, b: Long) = MadeUp.smdh(mapOf(1 to t), drawn(48, 48, a, b))
        File(roms, "dreamcast").mkdirs()
        val head = MadeUp.Out(256).put(0, "SEGA SEGAKATANA ").put(0x80, "NIGHT KITE      ").b
        File(roms, "dreamcast/track03.bin").writeBytes(MadeUp.iso(mapOf("0GDTEX.PVR" to MadeUp.pvr(256, 1, drawn(256, 256, 0xFF2B2F77, 0xFFEF6A3A))), 45000, head))
        return mapOf(
            "nds" to listOf(
                "Moon Trip.nds" to MadeUp.nds(listOf("Moon Trip", "Moon Trip"), palette, draw = ds(6)),
                "0123.nds" to MadeUp.nds(listOf("Paper Harbor", "Paper Harbor"), palette, draw = ds(3)),
            ),
            "n3ds" to listOf(
                "Star Station.3ds" to smdh("Star Station", 0xFF1E8C7A, 0xFFF2C14E).let { MadeUp.ncsd(MadeUp.ncch(it)) },
                "Leaf Letters.cia" to smdh("Leaf Letters", 0xFF7BC86C, 0xFF2F6B3C).let { MadeUp.cia(MadeUp.ncch(it, scrambled = true), it) },
                // Encrypted, with no copy of its icon outside: stays as it was.
                "Sealed Vault.3ds" to MadeUp.ncsd(MadeUp.ncch(smdh("Sealed Vault", 0xFF000000, 0xFF000000), scrambled = true)),
            ),
            "psp" to listOf(
                "Tide Run.pbp" to MadeUp.pbp(listOf(sfo("Tide Run"), MadeUp.png(144, 80, drawn(144, 80, 0xFF2D7DD2, 0xFF97CC04)), null, null, MadeUp.png(480, 272, drawn(480, 272, 0xFF2D7DD2, 0xFF97CC04)))),
                "Neon Alley.pbp" to MadeUp.pbp(listOf(sfo("Neon Alley"), MadeUp.png(144, 80, drawn(144, 80, 0xFF8A2BE2, 0xFFFF4FA3)))),
            ),
            "gc" to listOf("Lantern Bay.rvz" to MadeUp.rvz(MadeUp.gameCube(MadeUp.banner(listOf("Lantern Bay"), drawn(96, 32, 0xFF5B3FA8, 0xFFF28F3B))))),
            "dreamcast" to listOf("Night Kite.gdi" to "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 track02.raw 0\n3 45000 4 2048 track03.bin 0\n".toByteArray()),
            "switch" to listOf("Tiny Tools.nro" to MadeUp.nro(MadeUp.png(256, 256, drawn(256, 256, 0xFF20A4F3, 0xFFFF3366)), mapOf(0 to "Tiny Tools"))),
        )
    }

    /** [layout] in [lang]: the library with the pictures off, then on. */
    private fun start(lang: String, layout: String, bottomAlone: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().loader()
        Lang.choose(lang)
        Store.updateSettings { it.copy(gamePictures = false, welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout, wallTop = "theme", wallBottom = "theme")) }
        IconGridStore.update { it.copy(styles = emptyMap()) }
        ExtrasStore.update { it.copy(continueCard = false) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        val roms = File(ctx.cacheDir, "made-up-$lang-$layout").apply { deleteRecursively(); mkdirs() }
        Libraries.all = games(roms).map { (id, files) ->
            val p = Platforms.all(ctx).first { it.id == id }
            val list = files.map { (name, data) -> File(roms, "$id/$name").apply { parentFile!!.mkdirs(); writeBytes(data) } }.map { Game(p, it, it.nameWithoutExtension, null) }
            PlatformLibrary(p, list, ArtIndex(listOf(id), false, listOf(roms), roms))
        }
        GamePictures.loadIn(File(roms, "kept"))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(if (bottomAlone) 369f / 160f else 369f / 320f, 1f), LocalLibraryGuest provides true) {
                artRow = ArtPlaceUi.placeRow()
                if (bottomAlone) {
                    Themes.Driver()
                    SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                } else                 Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    /** What the background pass does, without waiting for its quiet. */
    private fun look() {
        Store.updateSettings { it.copy(gamePictures = true) }
        for (g in Libraries.games) GamePictures.look(g)
        GamePictures.tell(InsideGame.SYSTEMS)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        settle(4000)
        // A picture fades in from the first time it is drawn, which here is only when a picture is taken.
        SettingsClarityShot.picture(rule.activity).recycle()
        settle(3000)
    }

    private fun game(title: String) = Libraries.games.first { it.title == title }

    private fun beforeAfter(lang: String, layout: String, at: Route = Route.Home) {
        start(lang, layout)
        if (at != Route.Home) { rule.runOnUiThread { Nav.goNow(at) }; settle(3000) }
        picture("$layout-$lang-before")
        look()
        picture("$layout-$lang-after")
    }

    @Test fun grid() {
        beforeAfter("en", "grid", Route.System("psp"))
        val tide = game("Tide Run")
        val lib = Libraries.of(tide)!!
        assertNotNull(lib.box(tide)); assertNotNull(lib.hero(tide)); assertNull(lib.ownBox(tide)); assertNull(lib.ownHero(tide))
        assertNull("encrypted: nothing", Libraries.of(game("Sealed Vault"))!!.box(game("Sealed Vault")))
        assertEquals("the library keeps the file's name", "0123", game("0123").title)
        assertEquals("Paper Harbor", GamePictures.title(game("0123")))
        for (g in Libraries.games) GamePictures.cover(g)?.let { it.copyTo(File(dir, "tiles/${g.title}.${it.extension}").apply { parentFile!!.mkdirs() }, overwrite = true) }
        // The picker, on the game with an icon and a background.
        for (s in ArtScreen.entries) {
            rule.runOnUiThread { GameEditor.edit(tide); GameEditor.section = GameEditSection.Art; ScreenArtUi.openScreen(tide, s) }
            settle(3000)
            picture("picker-${s.name.lowercase()}-en")
            rule.runOnUiThread { GameEditor.close() }
            settle(600)
        }
        rule.runOnUiThread { GameEditor.chooseArt(tide, MediaKind.Box) }
        settle(3000)
        picture("chooser-en")
        rule.runOnUiThread { GameEditor.close() }
        // Art of the player's own takes over at once, and the picture stays a choice.
        val own = File(dir, "own.png").apply { writeBytes(MadeUp.png(300, 420, drawn(300, 420, 0xFFFFC857, 0xFFDB3A34))) }
        Store.update(tide.key) { it.copy(box = own.path) }
        assertEquals(own, lib.box(tide))
        assertNull(lib.ownHero(tide))
        assertTrue(ScreenArt.options(tide).any { it.origin == ArtOrigin.Game })
        Store.update(tide.key) { it.copy(box = null) }
        Store.updateSettings { it.copy(gamePictures = false) }
        assertNull("switched off", lib.box(tide)); assertNull(lib.hero(tide)); assertFalse(ScreenArt.options(tide).any { it.origin == ArtOrigin.Game })
        Store.updateSettings { it.copy(gamePictures = true) }
        // Read back from the list, as at the next start; the tile is a square of 512.
        val kept = GamePictures.cover(tide)!!
        GamePictures.loadIn(File(dir, "none")); assertNull(GamePictures.cover(tide))
        GamePictures.lookNow(tide)
        assertEquals(512, BitmapFactory.decodeFile(kept.path).run { assertEquals(width, height); width })
    }

    @Test fun gridArabic() = beforeAfter("ar", "grid", Route.System("n3ds"))
    @Test fun carousel() = beforeAfter("en", "carousel")
    @Test fun console() = beforeAfter("en", "console", Route.System("nds"))

    /** The bottom screen at its real size: a DS icon, a 3DS one, and a PSP game with a background. */
    @Config(sdk = [34], qualifiers = "w1240dp-h1080dp-land-mdpi")
    @Test fun bottomScreen() {
        start("en", "carousel", bottomAlone = true)
        for (on in listOf(false, true)) {
            if (on) look()
            for (t in listOf("Moon Trip", "Star Station", "Lantern Bay", "Tide Run")) {
                rule.runOnUiThread { io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(game(t)) }
                settle(3000)
                picture("bottom-${t.lowercase().replace(' ', '-')}-${if (on) "after" else "before"}")
            }
        }
    }
    @Test fun spotlight() = beforeAfter("en", "spotlight")
    @Test fun stage() = beforeAfter("en", "stage")

    private fun settings(lang: String) {
        start(lang, "grid")
        look()
        FocusMemory.remember(Route.SettingsPage("library").key, rowKey("Artwork & accounts", "Pictures from games"))
        rule.runOnUiThread { Nav.goNow(Route.SettingsPage("library")) }
        settle(3000)
        picture("settings-$lang")
    }

    @Test fun settingsEnglish() = settings("en")
    @Test fun settingsArabic() = settings("ar")

    /** Save art to: the page with each choice, its picker, and what is asked when there is art to move. */
    private fun artPlace(lang: String) {
        val volume = ArtHome.volumeOf
        start(lang, "grid")
        look()
        Media.init(ApplicationProvider.getApplicationContext())
        val card = "/storage/1234-ABCD"
        val cards = ArtPlaceUi.cards
        ArtHome.volumeOf = { null }
        ArtPlaceUi.cards = { listOf(File(card)) }
        SystemPrefs.update { it.copy(roots = listOf("$card/Games"), artPlace = "", artPlaces = emptyList()) }
        try {
            FocusMemory.remember(Route.SettingsPage("library").key, rowKey("Artwork & accounts", "Save art to"))
            rule.runOnUiThread { Nav.goNow(Route.SettingsPage("library")) }
            settle(3000)
            picture("artplace-1-roms-$lang")
            rule.runOnUiThread { ChoicePicker.open(artRow!!) }
            settle(2000)
            picture("artplace-6-first-$lang")
            rule.runOnUiThread { ChoicePicker.close() }
            for (g in Libraries.games) Media.save(g, MediaKind.Box, MadeUp.png(256, 256, drawn(256, 256, 0xFF20A4F3, 0xFFFF3366)))
            rule.runOnUiThread { ArtPlaceUi.choose("$card/Art") }
            settle(3000)
            picture("artplace-3-ask-$lang")
            rule.runOnUiThread { Confirm.back() }
            settle(1500)
            picture("artplace-4-card-$lang")
            rule.runOnUiThread { ArtPlaceUi.choose(ArtHome.WITH_GAMES) }
            settle(2000)
            rule.runOnUiThread { Confirm.close() }
            settle(1500)
            picture("artplace-5-games-$lang")
            rule.runOnUiThread { ChoicePicker.open(artRow!!) }
            settle(2000)
            picture("artplace-2-picker-$lang")
            rule.runOnUiThread { ChoicePicker.close() }
        } finally { ArtHome.volumeOf = volume; ArtPlaceUi.cards = cards; SystemPrefs.update { it.copy(roots = emptyList(), artPlace = "", artPlaces = emptyList()) } }
    }

    @Test fun artPlaceEnglish() = artPlace("en")
    @Test fun artPlaceArabic() = artPlace("ar")
}
