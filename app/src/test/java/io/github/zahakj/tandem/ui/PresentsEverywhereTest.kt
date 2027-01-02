package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.PlayNextPicks
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.ThisWeek
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Whatever shows some of many games by itself gives away neither the name nor a picture of one that is still wrapped.
 * The present here is the game each of them would show first: a favourite, the newest, the best rated, with a name and
 * files that tell. Each is asked before it is wrapped too, where it has to tell, or the question would prove nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PresentsEverywhereTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val tell = "Telltale"
    private val snes = Platform("snes", "Super Nintendo", "SNES", listOf("snes"), setOf("sfc"), emptySet(), emptyList(), emptyList())
    private lateinit var games: List<Game>
    private val present get() = games[0]

    private fun art(name: String, w: Int, h: Int, clear: Boolean = false): String {
        val f = File(ctx.cacheDir, "presents/$name.png").apply { parentFile!!.mkdirs() }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (!clear) b.eraseColor(0xFF336699.toInt()) else for (x in w / 4 until w / 2) for (y in h / 4 until h / 2) b.setPixel(x, y, -1)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    @Before fun library() {
        Lang.init(ctx); Store.init(ctx); HomeStore.init(ctx)
        games = (listOf("$tell Sparrow") + (1..9).map { "Plain $it" }).map { Game(snes, File("/roms/snes/$it.sfc"), it, null) }
        Libraries.all = listOf(PlatformLibrary(snes, games, ArtIndex(listOf("snes"), false, emptyList(), File("/none"))))
        val now = System.currentTimeMillis()
        Store.updateAll(games.withIndex().associate { (i, g) -> g.key to { _: GameMeta ->
            val n = if (i == 0) tell else "plain$i"
            GameMeta(box = art("$n-box", 90, 120), hero = art("$n-hero", 320, 180), logo = art("$n-logo", 120, 40, clear = true), favorite = i == 0, rating = if (i == 0) 99f else 40f, firstSeen = now - i * 1000L)
        } })
        IconGridStore.update { it.copy(folders = listOf(HomeFolder("some", "Some", games.map { g -> "game:${g.key}" }))) }
        wraps(false)
    }

    @After fun over() { wraps(false); IconGridStore.update { it.copy(folders = emptyList()) }; Libraries.all = emptyList() }

    private fun wraps(on: Boolean, which: List<Game> = listOf(present)) {
        Store.updateSettings { it.copy(look = it.look.copy(wrapNew = on)) }
        NewWrap.arrived(ctx, Libraries.all!!, games.map { it.key }.toSet() - which.map { it.key }.toSet() + "one that was there", emptySet())
    }

    private fun folder(kind: TileKind, style: FolderStyle? = null) = GridItem(
        "folder:x", kind, "Some", "", "", Color.Red, TileArt.Folder(Color.Red, Glyph.Folder, games.map { TileArt.GameBox(it) }, null), games,
        Selected.Group("Some", "", games, Color.Red), default = false, open = {}, style = style,
    )

    /** What each of them shows, in words and files. */
    private fun shown(): Map<String, String> {
        val own = "game:${present.key}"
        fun icon(style: FolderStyle) = FolderLooks.restyle(folder(TileKind.Folder), style).art.let { a -> if (a is TileArt.Rendered) a.spec.toString() else "its own" }
        return linkedMapOf(
            "a folder's hero" to "${FolderLooks.hero(folder(TileKind.Folder))}",
            "a folder's chosen hero" to "${FolderLooks.hero(folder(TileKind.Folder, FolderStyle(hero = FolderStyle.HERO_GAME, heroRef = present.key)))}",
            "a folder's chosen logo" to "${FolderLooks.logo(folder(TileKind.Folder, FolderStyle(logo = FolderStyle.LOGO_GAME, logoRef = present.key)))}",
            "a folder's icon of a game" to icon(FolderStyle(icon = FolderStyle.ICON_GAME, iconRef = own)),
            "a folder's mosaic" to icon(FolderStyle(icon = FolderStyle.ICON_MOSAIC)),
            "a folder's fan" to icon(FolderStyle(icon = FolderStyle.ICON_FAN)),
            "a genre's icon" to icon(FolderStyle(icon = FolderStyle.ICON_GENRE)),
            "a cover wall and its names" to FolderLooks.strongGames(games).take(3).joinToString { it.title },
            "a folder's line" to GridCatalog(ctx, Libraries.all!!).item("folder:some")!!.blurb.replace('\u00A0', ' '),
            "a collection's hero" to "${heroFor(folder(TileKind.Collection))}",
            "a home entry's picture" to "${heroOf(games)}",
            "a card's covers" to coversOf(games, 3).joinToString(),
            "the screensavers" to SaverRun.pick().joinToString { "${it.title} ${it.cover} ${it.art} ${it.logo}" },
            "the random widget" to (1..60).mapNotNull { Surprise.reroll("t", "any"); Surprise.current("t", "any")?.title }.distinct().joinToString(),
            "the board of the week" to ThisWeek.games().joinToString { it.title },
            "Play next" to PlayNextPicks.board().let { p -> (p.board.any + p.board.lines.values.flatten()).mapNotNull { p.game(it)?.title }.distinct().joinToString() },
            "its name" to NewWrap.name(present),
        )
    }

    @Test fun nothingTellsOfAPresent() {
        val before = shown()
        assertEquals("these show it while it is no present", emptyList<String>(), before.filterValues { tell !in it }.keys.toList())
        wraps(true)
        assertTrue(NewWrap.has(present))
        val told = shown()
        assertEquals("these give it away", emptyMap<String, String>(), told.filterValues { tell in it })
        Surprise.reroll("f", "favorites"); assertTrue("the only favourite, in its paper", NewWrap.hides(Surprise.current("f", "favorites")))
        // Another game stands there instead, not an empty place.
        for (k in listOf("a folder's hero", "a folder's mosaic", "a folder's line", "a collection's hero", "a home entry's picture", "a card's covers", "the screensavers", "the random widget", "the board of the week", "Play next"))
            assertTrue("$k: ${told[k]}", "lain" in told.getValue(k))
        NewWrap.started(ctx, present.key)
        assertEquals("opened, all of them show it again", emptyList<String>(), shown().filterValues { tell !in it }.keys.toList())
    }

    /** With nothing but presents a folder has its designed look, and a random pick is still a pick. */
    @Test fun allOfThemPresents() {
        wraps(true, games)
        assertEquals(games.size, NewWrap.waiting().size)
        assertEquals("null", "${FolderLooks.hero(folder(TileKind.Folder))}"); assertEquals(emptyList<File>(), coversOf(games, 3)); assertEquals("", shown()["a folder's line"])
        Surprise.reroll("t", "any"); assertTrue(NewWrap.hides(Surprise.current("t", "any")))
        // The random widget has nothing else to pick from, and shows it in its paper.
        assertEquals(emptyMap<String, String>(), (shown() - "the random widget").filterValues { tell in it })
    }

    /** Nothing wrapped, or wrapping off: the lists are the very same ones, nothing is gone over. */
    @Test fun nothingChangesWithoutPresents() {
        assertTrue(NewWrap.told(games) === games)
        wraps(true, emptyList()); assertTrue(NewWrap.told(games) === games)
        wraps(true); Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }; assertTrue(NewWrap.told(games) === games)
    }
}
