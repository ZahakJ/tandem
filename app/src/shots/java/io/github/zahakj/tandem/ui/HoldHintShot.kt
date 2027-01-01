package io.github.zahakj.tandem.ui

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What can't be undone is held, not pressed: the buttons say so, on one screen and on two, and a short press is answered. */
class HoldHintShot : OneScreenPages() {
    private var done = 0
    private val langs = listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")

    private fun ask() = Confirm.hold({ Tx.s(R.string.stats_sessions_clear_all_ask) }, { "" }, { Tx.s(R.string.common_clear) }) { done++ }

    private fun whole(words: String): List<Rect> = rule.onAllNodes(hasText(words), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.onEach { n ->
        val lines = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }
        assertTrue("\"$words\" is cut", lines.none { l -> l.isLineEllipsized(l.lineCount - 1) || l.didOverflowHeight })
    }.map { it.boundsInRoot }

    /** "Hold" as it stands beside the button. */
    private fun holdWord() = holdWords().single { it.isNotEmpty() }

    /** A finger at [at], in the window itself. */
    private fun finger(action: Int, at: Offset) = rule.runOnUiThread {
        val now = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(now, now, action, at.x, at.y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        rule.activity.findViewById<View>(android.R.id.content).dispatchTouchEvent(e); e.recycle()
    }

    private fun key(action: Int) = rule.runOnUiThread { rule.activity.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_DPAD_CENTER)) }

    /** "Hold" in every language, whole, and gone with the highlight; [clear]: how often the button's own word is there. */
    private fun says(sheet: String, clear: Int) {
        open()
        for (lang in langs) {
            go("carousel", lang) { ask() }
            val hold = holdWord()
            shoot("$lang hold")
            assertEquals("$lang: $hold", 1, whole(hold).size)
            assertEquals("$lang: the button's word", clear, whole(Tx.s(R.string.common_clear)).size)
            assertEquals("$lang: A only chooses", 0, whole(Tx.s(R.string.common_choose)).size)
            rule.runOnUiThread { FocusMemory.remember("confirm", "no"); Nav.focusTick++ }
            settle(500)
            assertEquals("$lang: still held on Cancel", 0, whole(hold).size)
            assertEquals("$lang: Cancel is chosen", 1, whole(Tx.s(R.string.common_choose)).size)
        }
        sheetOut(sheet)
    }

    @Test fun oneScreen() { size = nova; says("hold-one", 2) }
    @Test fun oneScreenLarge() { size = nova.copy(font = 1.3f); says("hold-one-large", 2) }
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() { size = Size(832, 468); other = Size(538, 468); says("hold-two", 2) }
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreensLarge() { size = Size(832, 468, 1.3f); other = Size(538, 468); says("hold-two-large", 2) }

    /** The other questions and menus with something to hold. Not a game's own Delete: the games here have no files, and it offers none then. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun everywhere() { size = Size(832, 468); other = Size(538, 468); menus("en", "hold-everywhere") }
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun everywhereArabic() { size = Size(832, 468); other = Size(538, 468); menus("ar", "hold-everywhere-ar") }
    @Test fun everywhereOne() { size = nova; menus("en", "hold-everywhere-one") }
    @Test fun everywhereOneArabic() { size = nova; menus("ar", "hold-everywhere-one-ar") }
    /** A narrow lower screen with large text: the row has no room for every word, and "Hold A" is still whole. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun everywhereTight() { size = Size(832, 468); other = Size(320, 300, 1.3f); menus("fr", "hold-everywhere-tight") }

    /** A popup that comes over a question and leaves the highlight where it was: its buttons are its own, and back after it. */
    @Test fun aPopupOverIt() {
        size = nova
        open()
        go("carousel", "en") { ask() }
        val hold = holdWord()
        assertEquals(1, whole(hold).size)
        val over = Any()
        rule.runOnUiThread { Layers.push(over) }
        settle(300)
        assertNotNull("the highlight stays", HoldFocus.state)
        assertEquals("nothing to hold in the one above", 0, whole(hold).size)
        rule.runOnUiThread { Layers.pop(over) }
        settle(300)
        assertEquals("back again", 1, whole(hold).size)
        sheetOut("hold-popup-over")
    }

    /** A popup that comes while a finger holds the question's button or its hint: what nobody can see any more is not confirmed. */
    @Test fun aPopupWhileItIsHeld() {
        size = nova
        open()
        go("carousel", "en") { ask() }
        val button = whole(Tx.s(R.string.common_clear)).minBy { it.top }.center
        for ((name, at) in listOf("hint" to whole(holdWord()).single().center, "button" to button)) {
            val ring = HoldFocus.state!!.progress
            finger(MotionEvent.ACTION_DOWN, at); settle(200)
            assertTrue("$name: it began", ring.value > 0.05f)
            val over = Any()
            rule.runOnUiThread { Layers.push(over) }
            settle(HOLD_MS + 400)
            finger(MotionEvent.ACTION_UP, at); settle(400)
            assertEquals("$name: confirmed under a popup", 0, done); assertNotNull("$name: still asked", Confirm.request)
            assertEquals("$name: the ring is empty again", 0f, ring.value, 0.01f)
            rule.runOnUiThread { Layers.pop(over) }; settle(300)
        }
        // Nor does a hold that begins only after it came.
        run {
            val hold = HoldFocus.state!!
            val over = Any()
            rule.runOnUiThread { Layers.push(over); hold.start() }
            settle(HOLD_MS + 400)
            assertEquals("begun under a popup", 0, done); assertEquals(false, hold.holding)
            rule.runOnUiThread { hold.release(); Layers.pop(over) }; settle(300)
        }
        // And without one it still works.
        finger(MotionEvent.ACTION_DOWN, button); settle(HOLD_MS + 400); finger(MotionEvent.ACTION_UP, button); settle(500)
        assertEquals(1, done)
    }

    /** The question fades away with the words it had, on one screen and on two; the page has its own after it. */
    @Test fun asItLeaves() { size = nova; leaves(1) }
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun asItLeavesBelow() { size = Size(832, 468); other = Size(538, 468); leaves(1) }

    private fun leaves(rows: Int) {
        open()
        go("carousel", "en") { ask() }
        val choose = Tx.s(R.string.common_choose)
        assertEquals(rows, whole(holdWord()).size); assertEquals(0, whole(choose).size)
        key(KeyEvent.ACTION_DOWN)
        val wrong = ArrayList<String>()
        var gone = false
        repeat((HOLD_MS + 900) / 16) {
            rule.mainClock.advanceTimeBy(16); rule.waitForIdle()
            if (whole(choose).isNotEmpty()) wrong += "${it * 16} ms"
            if (done > 0 && whole(holdWord()).isEmpty()) gone = true
        }
        key(KeyEvent.ACTION_UP); settle(700)
        assertEquals(1, done)
        assertEquals("Choose on the way out", emptyList<String>(), wrong)
        assertTrue("and then it is gone", gone); assertEquals(0, whole(holdWord()).size)
    }

    /** On a page, in no popup: whatever popup comes has the buttons. */
    @Test fun aPopupOverAPage() {
        val s = HoldState(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined), { "" }, { "" }, null) {}
        val over = Any()
        assertEquals(false, s.covered)
        try { Layers.push(over); assertEquals(true, s.covered) } finally { Layers.pop(over) }
        assertEquals(false, s.covered)
    }

    private fun menus(lang: String, sheet: String) {
        open()
        val held = mapOf("clear art" to ("clearmedia" to "clear"), "notes menu" to (NotesMenu.ROUTE to "delete"), "session menu" to (null to "delete"))
        for ((page, layout, show) in asks().filter { it.first in held }) {
            go(layout, lang, open = show)
            val (route, item) = held.getValue(page)
            if (route != null) rule.runOnUiThread { FocusMemory.remember(route, item); Nav.focusTick++ }
            else repeat(4) { rule.runOnUiThread { for (a in 0..1) rule.activity.dispatchKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_DPAD_DOWN)) }; settle(200) }
            settle(500)
            shoot(page)
            assertNotNull("$page: nothing to hold", HoldFocus.state)
            assertEquals("$page: Hold", 1, whole(holdWord()).size)
        }
        sheetOut(sheet)
    }

    /** A short press does nothing but is seen: the ring starts, then falls back. A full one does it, on the button or on its hint. */
    @Test fun aShortPressIsSeen() {
        size = nova
        open()
        go("carousel", "en") { ask() }
        val ring = HoldFocus.state!!.progress
        key(KeyEvent.ACTION_DOWN); rule.mainClock.advanceTimeBy(32); key(KeyEvent.ACTION_UP)
        var most = 0f
        repeat(60) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); most = maxOf(most, ring.value); if (it == 10) shoot("short press") }
        assertTrue("the ring got to $most", most in 0.28f..0.4f)
        assertEquals("it stays there", 0f, ring.value, 0.01f)
        assertEquals(0, done); assertNotNull("still asked", Confirm.request)
        // A finger, too short, and then for as long as it takes, on the hint.
        val at = whole(holdWord()).single().center
        finger(MotionEvent.ACTION_DOWN, at); settle(100); finger(MotionEvent.ACTION_UP, at)
        settle(700)
        assertEquals(0, done); assertNotNull("still asked", Confirm.request)
        finger(MotionEvent.ACTION_DOWN, at)
        settle(HOLD_MS + 400)
        finger(MotionEvent.ACTION_UP, at)
        settle(500)
        assertEquals("held on the hint", 1, done); assertNull(Confirm.request)
        assertNull("nothing left to hold", HoldFocus.state)
        sheetOut("hold-short")
    }
}
