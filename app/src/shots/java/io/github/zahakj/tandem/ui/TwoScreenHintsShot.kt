package io.github.zahakj.tandem.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Two screens: what the buttons do is said on the lower one only ([KeyHints]), and with the screens swapped on one of them. */
class TwoScreenHintsShot : OneScreenPages() {
    @org.junit.After fun back() { ScreenRoles.bottomShowing = false; clear(); io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(hintsAt = null, zoomHintAt = null)) } }

    /**
     * With the details on the lower screen that screen alone says the buttons: no hint with a word is drawn on the upper
     * one, and wherever a page or a popup is open there is a row of them below.
     */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreensSayTheButtonsBelow() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val wrong = ArrayList<String>()
        val inGame = listOf("setups", "pieces", "looks", "motion", "mine").mapIndexed { i, tab -> Triple("in game $tab", "carousel", { InGameStudio.backAt = i; Nav.goNow(Route.InGame) }) }
        // The PC's games last: they are the only ones there from then on.
        // (Something else on the lower screen: the library has them itself, as with one screen.)
        for ((name, layout, open) in (pages() + inGame + asks() + gets()).filter { !it.first.startsWith("taken ") }.distinctBy { it.first }.sortedBy { it.first == "shop connected" }) {
            runCatching { go(layout, "en", ::clear, open) }.onFailure { wrong += "$name: did not open, $it"; settle(2000) }
            if (name in setOf("search results", "update", "shop connected")) settle(900)
            // ("home app" is the question whether Tandem is the Home screen, a card like the others.)
            val home = name.startsWith("home ") && name != "home app"
            shoot(name) { now ->
                val hints = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("button-hint"), useUnmergedTree = true).placed().filter { drawn(now, it) }
                val edge = size.w * 2f
                val above = hints.count { it.left < edge }
                if (above > 0) wrong += "$name: $above hints on the upper screen"
                // L1 and R1 stand together: one of them left alone above says nothing. (On pages of their own: behind a menu the home is only a blur.)
                val alone = listOf("L1", "R1").map { b -> rule.onAllNodes(androidx.compose.ui.test.hasText(b), useUnmergedTree = true).placed().count { it.left < edge && drawn(now, it) } }
                if (name in setOf("system storage", "system monitor", "system memory", "handbook page") && alone[0] != alone[1]) wrong += "$name: on the upper screen L1 stands ${alone[0]} times and R1 ${alone[1]}"
                if (!home && hints.none { it.left >= edge }) wrong += "$name: no hints on the lower screen"
                // A or B at least, and neither twice: a page that only adds a button never says that one alone.
                val low = rows(now, edge).second
                val (a, b) = said("A", low) to said("B", low)
                // (Setup's own large buttons are no hints.)
                if (low.isNotEmpty() && (a + b == 0 && !name.startsWith("setup") || a > 1 || b > 1)) wrong += "$name: A is said $a times and B $b times, A at ${lettered("A", low)}, B at ${lettered("B", low)}"
                // Y opens the same list on every home, and is called the same.
                if (home && hints.any { it.left >= edge } && rule.onAllNodes(pictured(R.string.screens_hint_options), useUnmergedTree = true).placed().none { it.left >= edge && drawn(now, it) }) wrong += "$name: Y is not called Options"
            }
        }
        sheetOut("below-$size")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A hint that is a small picture, heard as [word]. */
    private fun pictured(word: Int) = androidx.compose.ui.test.hasTestTag("button-hint") and androidx.compose.ui.test.hasContentDescription(": " + Tx.s(word), substring = true)

    /** An emulator that isn't there, and RetroArch's cores: the questions they ask. */
    private fun gets(): List<Triple<String, String, () -> Unit>> {
        val g = sys("snes").games.first()
        val retro = g.platform.allPlayers.first { io.github.zahakj.tandem.RetroArchCores.core(it) != null }
        fun one(name: String, go: () -> Unit) = Triple(name, "carousel", go)
        return listOf(
            one("emulators") { EmulatorsUi.open() },
            one("emulators of a system") { EmulatorsUi.open(rule.activity, g.platform) },
            one("no emulator") { LaunchFx.problem = io.github.zahakj.tandem.LaunchProblem.NoEmulator(g, retro) },
            one("cores") { CoreStepsPanel.before(io.github.zahakj.tandem.Launcher.Plan(g, retro, null, null, false), null) },
        )
    }

    /** The home's own hints with the details, whichever screen that is: every other place for them is HomeHintsShot's. */
    private fun clear() { io.github.zahakj.tandem.data.Store.updateSettings { s -> (if (swap) "top" else "bottom").let { s.copy(look = s.look.copy(hintsAt = it, zoomHintAt = it)) } }; LaunchFx.problem = null; CoreStepsPanel.close(); EmulatorSetup.reset(); IconGrid.moving = null; HomeExtras.recentOpen = false; running() }

    private fun running(vararg g: io.github.zahakj.tandem.Game) {
        val f = io.github.zahakj.tandem.RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(io.github.zahakj.tandem.RunningGames) as androidx.compose.runtime.MutableState<List<io.github.zahakj.tandem.RunningGame>>).value =
            g.mapIndexed { i, it -> io.github.zahakj.tandem.RunningGame("one.player$i", "Player", it, System.currentTimeMillis() - 600_000) }
    }

    /** Where they stand: a row that tries itself in several sizes puts down only one of them. */
    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.placed() = fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.distinct()

    /** The hint's button is on the picture: its letter, and its colour above and below that. A row that faded out under the one in front keeps its place, and has neither. */
    private fun badge(b: android.graphics.Bitmap, h: androidx.compose.ui.geometry.Rect) = letters.any { r ->
        fun light(y: Float) = b.getPixel(r.center.x.toInt().coerceIn(0, b.width - 1), y.toInt().coerceIn(0, b.height - 1)).let { p -> ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10 }
        onBadge(r, h) && drawn(b, r) && light(r.center.y - r.height * 0.42f) > 100 && light(r.center.y + r.height * 0.42f) > 100
    }
    private fun onBadge(r: androidx.compose.ui.geometry.Rect, h: androidx.compose.ui.geometry.Rect) = h.contains(r.center) && r.center.x < h.left + r.height * 1.4f

    /** Every button's letter there is, drawn or not. */
    private val letters get() = listOf("A", "B", "X", "Y", "L1", "R1", "L2", "R2", "L3", "R3", "Select", "Start").flatMap { rule.onAllNodes(androidx.compose.ui.test.hasText(it) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("button-hint")), useUnmergedTree = true).placed() }

    /** How many of [hints] are for the button, or have the label, [word]. */
    private fun said(word: String, hints: List<androidx.compose.ui.geometry.Rect>): Int {
        if (word.length == 1) return lettered(word, hints).size
        val at = rule.onAllNodes(androidx.compose.ui.test.hasText(word), useUnmergedTree = true).placed()
        return hints.count { h -> at.any { r -> h.contains(r.center) && r.right > h.right - r.height } }
    }

    /** Those of [hints] for the button [letter], by their own letter: one of a row that faded out behind may stand on another's badge. */
    private fun lettered(letter: String, hints: List<androidx.compose.ui.geometry.Rect>): List<androidx.compose.ui.geometry.Rect> {
        fun has(n: androidx.compose.ui.semantics.SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == letter } == true || n.children.any(::has)
        val all = rule.onAllNodes(hasTestTag("button-hint"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        return hints.filter { h -> all.lastOrNull { it.boundsInRoot == h }?.let(::has) == true }
    }

    /** Without the rows that lie faded out under another: of two that stand in the same place only the one in front can be seen, and that is written last. */
    private fun front(all: List<androidx.compose.ui.geometry.Rect>) = all.asReversed().fold(emptyList<androidx.compose.ui.geometry.Rect>()) { seen, h -> if (seen.any { it.contains(androidx.compose.ui.geometry.Offset(h.left + h.height / 2, h.center.y)) }) seen else seen + h }.asReversed()

    /** What the row says, on the left of [edge] and on its right. */
    private fun rows(now: android.graphics.Bitmap, edge: Float) = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("button-hint"), useUnmergedTree = true).placed().let(::front).filter { badge(now, it) }.partition { it.left < edge }

    /** With the screens swapped the buttons are said once: over the details for a home, a system or a folder, else where the page is. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun swappedScreensSayThemOnce() {
        size = Size(832, 468); other = Size(538, 468); swap = true; ScreenRoles.bottomShowing = true
        open()
        val wrong = ArrayList<String>()
        val some = setOf(
            "system page", "collection page", "genres", "folder popup", "system folder", "system folder menu", "system folder marking", "week popup", "week page", "genres popup", "grid add", "game menu", "search empty",
            "search results", "start", "settings", "game edit", "emulator picker", "confirm", "apps", "systems", "systems open", "widgets", "play next", "journal Month evening", "achievements played", "gallery pictures", "downloads", "in game mine",
        )
        // A page under another name now would pass unseen.
        val gone = some - pages().map { it.first }.toSet() - "in game mine"
        assertTrue("no such page: $gone", gone.isEmpty())
        val moving = Triple("moving", "grid") { val at = homeShown().slots; startMove(at.first { it.startsWith("s:") }, null, at) }
        val inGame = Triple("in game mine", "carousel") { InGameStudio.backAt = 4; Nav.goNow(Route.InGame) }
        val editTile = Triple("tile edit", "grid") { TileEditor.open("s:snes", null) }
        // What opens over the details says A and B there, each once.
        val over = setOf("game menu", "system menu", "system folder menu", "game edit", "tile edit")
        for ((name, layout, open) in (pages().filter { it.first in some + over || it.first.startsWith("home ") } + inGame + moving + editTile + gets()).distinctBy { it.first }) {
            runCatching { go(layout, "en", ::clear, open) }.onFailure { wrong += "$name: did not open, $it"; settle(2000) }
            shoot("swapped $name") { now ->
                val (up, low) = rows(now, size.w * 2f)
                if (up.isNotEmpty() && low.isNotEmpty()) wrong += "$name: ${up.size} hints above and ${low.size} below"
                if (name in over && (said("A", up) != 1 || said("B", up) != 1)) wrong += "$name: A is said ${said("A", up)} times above and B ${said("B", up)} times"
            }
        }
        sheetOut("swapped-$size")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The strip that came with L2 and a second game that runs: the row beside the details has their buttons, whichever screen that is. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun theStripAndTheCardSayTheirButton() = stripAndCard(false)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun theStripAndTheCardSayTheirButtonSwapped() = stripAndCard(true)

    private fun stripAndCard(turned: Boolean) {
        size = Size(832, 468); other = Size(538, 468)
        swap = turned; ScreenRoles.bottomShowing = turned
        open()
        val wrong = ArrayList<String>()
        for ((name, word, open) in listOf<Triple<String, Int, () -> Unit>>(
            Triple("strip", R.string.home_recent_hint_hide) { HomeExtras.toggleRecent() },
            Triple("two running", R.string.home_resume_hint_switch) { running(game("Coral Quest"), game("Star Kite Racing")); FocusMemory.remember(Route.Home.key, HomeExtras.RESUME); Nav.focusTick++ },
        )) {
            go("grid", "en", ::clear, open)
            settle(1500)
            // Tandem looks for itself what runs, and finds nothing here: said again for the picture.
            if (name == "two running") { rule.runOnUiThread { running(game("Coral Quest"), game("Star Kite Racing")) }; settle(700) }
            shoot("$name $turned") { now ->
                val (left, right) = rows(now, size.w * 2f)
                val (on, off) = if (turned) left to right else right to left
                if (said(Tx.s(word), on) != 1 || said(Tx.s(word), off) != 0) wrong += "$name, swapped $turned: its button is said ${said(Tx.s(word), on)} times in the row and ${said(Tx.s(word), off)} times on the other screen"
            }
        }
        sheetOut("below-home-extras-$turned")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** In game's tabs, one after another: Y before X before B on each of them, and nothing to use, change or keep where the shelf is bare. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun everyTabSaysThemInOneOrder() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val wrong = ArrayList<String>()
        go("carousel", "en", ::clear) { InGameStudio.backAt = 3; Nav.goNow(Route.InGame) }
        for (tab in listOf(3, 0, 1, 2, 4)) {
            rule.runOnUiThread { InGameStudio.tab = tab; Nav.focusTick++ }; settle(1500)
            shoot("tab $tab") { now ->
                fun at(word: Int) = rule.onAllNodes(androidx.compose.ui.test.hasText(Tx.s(word)), useUnmergedTree = true).placed()
                    .filter { it.left >= size.w * 2f && it.top > size.h * 2f - 160f && drawn(now, it) }.minByOrNull { it.left }?.left
                val (y, x, b) = listOf(at(R.string.bottom_ingame_more), at(R.string.studio_hint_save), at(R.string.common_back))
                if (b == null) wrong += "tab $tab: B isn't said"
                else if (tab == 4) { if (y != null || x != null) wrong += "a bare shelf offers more ($y) or save ($x)" }
                else if (x == null || x > b || y != null && y > x) wrong += "tab $tab: Y at $y, X at $x, B at $b"
            }
        }
        sheetOut("below-in-game-order")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A tile's menu that adds "Hold to move it" still says how to choose and how to close, in that order. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aTileMenuSaysHowToClose() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val at = ArrayList<Float>()
        // One Tandem suggests: its menu has the most rows, and no room for the line on the card itself.
        val key = "game:" + game("Coral Quest").key
        go("grid", "en", ::clear) { io.github.zahakj.tandem.data.IconGridStore.update { it.copy(added = listOf(key)) } }
        rule.runOnUiThread { IconGrid.openMenu(key, null) }
        settle(2000)
        val wrong = ArrayList<String>()
        shoot("tile menu") { now ->
            val hints = rows(now, size.w * 2f).second
            for (word in listOf(R.string.common_choose, R.string.grid_lift_hold_move, R.string.common_close)) {
                val said = hints.filter { h -> said(Tx.s(word), listOf(h)) == 1 }
                if (said.size == 1) at += said[0].left else wrong += "${Tx.s(word)} is said ${said.size} times, the row is at $hints"
            }
        }
        sheetOut("below-tile-menu")
        rule.runOnUiThread { IconGrid.menu = null; io.github.zahakj.tandem.data.IconGridStore.update { it.copy(added = emptyList()) } }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertTrue("$at", at == at.sorted())
    }

    /** Under a popup's row lies no other: a finger beside it would press a button nobody sees, and start the menu's game. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aRowNobodySeesTakesNoFinger() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val wrong = ArrayList<String>()
        for ((name, layout, open) in pages().filter { it.first in setOf("game menu", "confirm", "start", "game edit", "keyboard") }) {
            go(layout, "en", ::clear, open)
            shoot("finger $name") { now ->
                val low = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("button-hint"), useUnmergedTree = true).placed().filter { it.left >= size.w * 2f }
                if (low.isEmpty() || low.size != front(low).size) wrong += "$name: $low"
                // Nor beside the row in front: whatever has a button there shows it.
                val unseen = low.filter { h -> letters.any { onBadge(it, h) } && !badge(now, h) }
                if (unseen.isNotEmpty()) wrong += "$name: there and not seen, $unseen"
            }
        }
        sheetOut("finger")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Looking for "hints" in Settings finds how they are written. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun lookingForHintsFindsThem() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        go("grid", "en", ::clear) { Nav.goNow(Route.Settings); SettingsSearch.show(); SettingsSearch.query = "hints" }
        shoot("search hints")
        sheetOut("search-hints")
        SettingsSearch.query = ""
        assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText(Tx.s(R.string.look_controls_hints)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
