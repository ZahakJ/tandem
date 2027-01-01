package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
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
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.OwnData
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.SearchFilter
import io.github.zahakj.tandem.data.Store
import androidx.compose.ui.layout.boundsInRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The player's own statuses and ratings on both screens of the whole of Tandem (the bottom one beside the top one), in
 * English and Arabic: status/<what>-<language>.png. On the way it checks what the buttons do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class StatusRatingShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "status").apply { mkdirs() } }
    private lateinit var tag: String

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private val games: List<Game> get() = Libraries.games

    private fun open(tag: String, layout: String = "shelves") {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; SearchState.filter = SearchFilter()
        while (StatusEditor.open) StatusEditor.back()
        RatingUi.cancel(); RatingUi.party = null
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        val ar = tag == "ar"
        OwnStore.update {
            OwnData(
                listOf(OwnStatus("own:a", if (ar) "تركتها" else "Dropped", "cross", "peach"), OwnStatus("own:b", if (ar) "لعبة سنتي" else "Personal GOTY", "crown", "butter")),
                games.take(5).mapIndexed { i, g -> g.key to listOf(3, 10, 7, 8, 9)[i] }.toMap(),
            )
        }
        val given = listOf("finished", "playing", "own:a", "backlog", "own:b", "own:a")
        Store.updateAll(games.take(6).mapIndexed { i, g -> g.key to { m: io.github.zahakj.tandem.data.GameMeta -> m.copy(status = given[i], statusAt = 1_700_000_000_000 + i, rating = 0.82f) } }.toMap())
        val now = System.currentTimeMillis()
        HomeStore.editSessions { games.take(3).mapIndexed { i, g -> io.github.zahakj.tandem.data.PlaySession(g.key, now - (i + 1) * 5_400_000L, 2400L) } }
        ExtrasStore.updateNotes { it.copy(games = mapOf(games[0].key to (if (ar) "أعدت المستوى الأخير ثلاث مرات." else "Played the last level three times over."))) }
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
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

    private fun menu(g: Game) { Selection.current = Selected.GameItem(g); Nav.openMenu(g); settle() }

    /** Favorite in the Y menu says the button it is on, where it has one: a setup from before, and a new one. */
    @Test fun favoriteButton() {
        open("en")
        val g = games.first { !it.meta.favorite }
        val bindings = io.github.zahakj.tandem.data.ControllerStore
        val new = io.github.zahakj.tandem.Bindings.defaults
        rule.runOnUiThread { bindings.setBindings(new + (io.github.zahakj.tandem.Command.Favourite to null)) }
        menu(g); save("favorite-before"); Nav.closeMenus(); settle()
        rule.runOnUiThread { bindings.setBindings(new) }
        menu(g); save("favorite-after"); Nav.closeMenus(); settle()
    }

    private fun statuses(tag: String) {
        open(tag)
        val g = games[4]
        menu(g); save("menu")
        ActionMenu.group = "status"; settle(); save("status-page")
        Nav.closeMenus(); settle()

        StatusEditor.create(games[7]); settle()
        TextEntry.request!!.onDone(if (tag == "ar") "أعيدها" else "Replaying"); TextEntry.request = null; settle(); save("new-status")
        Buttons.press(Button.Start); settle()
        assertEquals("the new status is the game's", 3, OwnStore.data.statuses.size)
        assertEquals(OwnStore.data.statuses[2].id, games[7].meta.status)

        // A name that is taken isn't saved.
        StatusEditor.create(games[8]); TextEntry.request = null
        StatusEditor.change { it.copy(name = OwnStore.data.statuses[0].name) }
        StatusEditor.save(); assertEquals(3, OwnStore.data.statuses.size)
        StatusEditor.back(); settle()

        StatusEditor.manage(); settle(); save("edit-statuses")
        StatusEditor.edit(OwnStore.data.statuses[0]); settle(); save("edit-status")
        StatusEditor.askDelete(); settle(); save("delete-status")
        Confirm.request!!.action(); Confirm.request = null; settle()
        assertEquals("the games that had it have none", 0, Store.meta.values.count { it.status == "own:a" })
        while (StatusEditor.open) StatusEditor.back()
        settle()

        JournalUi.show(); JournalUi.stepIn(StatStep.Library); settle(3500); save("stats-library")
        JournalUi.stepIn(StatStep.Status(StatStep.TOP)); settle(3000); save("stats-top")
        StatusSorter.open(); settle(); save("stats-sorter"); StatusSorter.close(); settle()
        JournalUi.close(); settle()
    }

    private fun ratings(tag: String) {
        open(tag)
        val g = games[5]
        RatingUi.open(g); settle(); save("rating-empty")
        RatingUi.show(9); settle(); save("rating")
        assertNull("nothing is kept before A", g.myRating)
        RatingUi.save(); settle(400); save("rating-party")
        assertEquals(9, g.myRating)
        settle(3000)
        assertNull("the party ends", RatingUi.party)
        RatingUi.open(g); RatingUi.show(2); RatingUi.cancel(); settle()
        assertEquals("B keeps the old one", 9, g.myRating)
        RatingUi.open(g); settle(300); Buttons.press(Button.X); RatingUi.save(); settle()
        assertNull("X clears", g.myRating)
        assertEquals("the downloaded one is as it was", 0.82f, g.meta.rating)

        menu(games[4]); Nav.closeMenus(); settle(); save("details")
        JournalUi.show(); settle(2500); save("journal")
        JournalUi.close(); settle()
        Nav.search = true; settle(); SearchState.filter = SearchFilter(myRating = 0.8f, status = "own:b"); settle(); save("search")
    }

    /** B on the stars opens the menu again, with the game's own picture lifted from its own place. */
    @Test fun backToTheMenuFromTheStars() {
        open("en", "carousel"); settle(2500)
        fun place() = checkNotNull(ActionMenu.origin?.takeIf { it.isAttached }) { "nothing highlighted" }.boundsInRoot()
        val at = place()
        val g = (Selection.current as Selected.GameItem).game
        Nav.openMenu(g); settle(); save("rating-menu-before")
        RatingUi.action(g, back = { Nav.openMenu(g) }) { Nav.closeMenus() }.onClick(); settle()
        assertNotEquals("the stars take the highlight", at, place())
        RatingUi.cancel(); settle(); save("rating-menu-after")
        assertEquals("the menu lifts the game again", at, place())
    }

    /** The delete popup with [g]'s files worked out, which here have nowhere to be. */
    private fun askDelete(g: Game) {
        DeleteGame.ask(rule.activity, g); settle()
        DeleteGame::class.java.getDeclaredMethod("setRequest", DeleteRequest::class.java).apply { isAccessible = true }
            .invoke(DeleteGame, DeleteRequest(g, io.github.zahakj.tandem.FilePlan(listOf(io.github.zahakj.tandem.DeleteFile(g.file, 734_003_200L)))))
        FocusMemory.remember("deletegame", "stats"); Nav.focusTick++
        settle()
    }

    private fun others(tag: String) {
        open(tag, "spotlight")
        save("spotlight")
        val shop = io.github.zahakj.tandem.remote.PcGames
        val setGames = shop::class.java.getDeclaredMethod("setGames", Map::class.java).apply { isAccessible = true }
        askDelete(games[0])
        assertEquals("a game of the player's own: off", false, DeleteGame.keepStats)
        save("delete"); DeleteGame.close(); settle()
        setGames.invoke(shop, mapOf(games[1].platform.id to listOf(games[1])))
        askDelete(games[1])
        assertEquals("a game the Shop has: on", true, DeleteGame.keepStats)
        save("delete-shop"); DeleteGame.close(); settle()
        setGames.invoke(shop, emptyMap<String, List<Game>>())

        SmartFolderForm.openNew(); settle()
        for (k in listOf("myRatingTo", "myRatingFrom")) { FocusMemory.remember(SmartFolderForm.ROUTE, k); Nav.focusTick++; settle() }
        save("smart-folder"); SmartFolderForm.close(); settle()
        NotesUi.openFor(games[0]); settle(3000); Nav.goNow(Route.Tool("notes")); settle(2500); save("notebook")
    }

    @Test fun othersEnglish() = others("en")
    @Test fun othersArabic() = others("ar")
    @Test fun statusesEnglish() = statuses("en")
    @Test fun statusesArabic() = statuses("ar")
    @Test fun ratingsEnglish() = ratings("en")
    @Test fun ratingsArabic() = ratings("ar")
}
