package io.github.zahakj.tandem.ui

import android.content.Intent
import androidx.compose.runtime.MutableState
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Start › Tools › one of Tandem's own apps, and B: back in Start, on that tool, whichever way it fills the screen. */
@Config(qualifiers = "w2740dp-h1000dp-land-mdpi")
class ToolBackShot : OneScreenPages() {
    private fun through(tools: List<String>) {
        open()
        val wrong = ArrayList<String>()
        for (id in tools) {
            go("carousel", "en", {}) { StartMenu.show(); StartMenu.page = "tools" }
            rule.runOnUiThread { StartMenu.goTool(id) { BuiltInApps.byId(id)!!.open(rule.activity) } }
            settle(2500)
            if (StartMenu.open) wrong += "$id: Start stands over it"
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            settle(2500)
            shoot("$id, B")
            if (!StartMenu.open || StartMenu.page != "tools") wrong += "$id: open ${StartMenu.open}, page ${StartMenu.page}"
            else if (FocusMemory.get(StartMenu.ROUTE + ":tools") != id) wrong += "$id: on ${FocusMemory.get(StartMenu.ROUTE + ":tools")}"
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            settle(1200)
            if (!StartMenu.open || StartMenu.page != null || FocusMemory.get(StartMenu.ROUTE + ":main") != "tools") wrong += "$id, B, B: open ${StartMenu.open}, page ${StartMenu.page}, on ${FocusMemory.get(StartMenu.ROUTE + ":main")}"
        }
        sheetOut("tool-back-$size")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** [id] opened through Start › Tools, then [then]: Start stays shut, now and once all of it has come to rest. */
    private fun staysShut(id: String, name: String, wrong: MutableList<String>, then: () -> Unit) {
        go("carousel", "en", {}) { StartMenu.show(); StartMenu.page = "tools" }
        rule.runOnUiThread { StartMenu.goTool(id) { BuiltInApps.byId(id)!!.open(rule.activity) } }
        settle(2500)
        rule.runOnUiThread(then)
        repeat(25) { settle(100); if (StartMenu.open && wrong.lastOrNull() != name) wrong += name }
    }

    /** What A on a day's picture does first: the Journal waits under the Gallery. */
    private fun journalWaits() {
        @Suppress("UNCHECKED_CAST")
        (JournalUi.javaClass.getDeclaredField("away\$delegate").apply { isAccessible = true }.get(JournalUi) as MutableState<Boolean>).value = true
    }

    private fun back() = rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

    /** Another way out than B: on to the next place, Home, or a game. */
    private fun elsewhere() {
        open()
        val wrong = ArrayList<String>()
        staysShut("upnext", "Play next, R1", wrong) { PlayNextUi.goPlace(1) }
        if (!JournalUi.open) wrong += "R1 did not open the Journal"
        staysShut("upnext", "Play next, L1", wrong) { PlayNextUi.goPlace(2) }
        staysShut("journal", "Journal, a picture", wrong) { journalWaits(); openTool(rule.activity, "gallery") }
        if (Nav.route == Route.Home) wrong += "the Gallery did not open"
        back()
        repeat(25) { settle(100); if (StartMenu.open && wrong.lastOrNull() != "Gallery, B") wrong += "Gallery, B" }
        if (!JournalUi.open) wrong += "the Journal is gone after the Gallery"
        back(); settle(2500)
        if (!StartMenu.open || StartMenu.page != "tools") wrong += "Journal, Gallery, B, B: Start open ${StartMenu.open}, page ${StartMenu.page}"
        for (id in listOf("journal", "themes", "notes")) staysShut(id, "$id, Home", wrong) {
            Host.onNewIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        }
        // As Launcher.launch does it; the launch itself does nothing in the build the pictures are made with.
        staysShut("journal", "Journal, a game", wrong) { StartMenu.forgetTool(); Places.closeAll() }
        if (JournalUi.open) wrong += "the Journal stands over the game"
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun elsewhereOnTwo() { size = Size(832, 468); other = Size(538, 468); elsewhere() }
    @Test fun elsewhereOnOne() { size = Size(854, 480); elsewhere() }
    @Test fun twoScreens() { size = Size(832, 468); other = Size(538, 468); through(listOf("journal", "achievements", "upnext", "themes", "notes", "gallery")) }
    @Test fun oneScreen() { size = Size(854, 480); through(listOf("journal", "achievements", "upnext", "notes")) }
}
