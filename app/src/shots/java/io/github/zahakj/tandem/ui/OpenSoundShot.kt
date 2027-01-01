package io.github.zahakj.tandem.ui

import android.view.KeyEvent.KEYCODE_BUTTON_A
import android.view.KeyEvent.KEYCODE_BUTTON_B
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.audio.Sfx
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Every page a button opens makes one sound as it opens (after the soft tick of A going down) and one as it goes, and the first move on it ticks. Counted, never heard. */
@Config(qualifiers = "w2740dp-h1100dp-land-mdpi")
class OpenSoundShot : OneScreenPages() {
    private val heard = ArrayList<Sfx>()
    private val wrong = ArrayList<String>()
    private val said = ArrayList<String>()

    /** As MainActivity hands a key on: what it is for the ticks, the pages that take keys themselves, then the window. */
    private fun press(key: Int, ms: Int = 1800) {
        for (a in 0..1) rule.runOnUiThread {
            val down = a == 0
            if (down) Sounds.pressed(key)
            val taken = Studio.onKey(key, down, 0) || MusicUi.onKey(key, down, 0) || PlayNextUi.onKey(key, down, 0) || AchievementsUi.onKey(key, down, 0) || JournalUi.onKey(key, down, 0)
            if (!taken) when (key) {
                KEYCODE_BUTTON_B -> if (down) { Sounds.back(); Sounds.hushLanding(); rule.activity.onBackPressedDispatcher.onBackPressed() }
                else -> {
                    if (down && key != KEYCODE_BUTTON_A) Sounds.onDirection(if (key == KEYCODE_DPAD_LEFT) -1 else if (key == KEYCODE_DPAD_RIGHT) 1 else 0, if (key == KEYCODE_DPAD_DOWN) 1 else if (key == KEYCODE_DPAD_UP) -1 else 0, 0)
                    rule.activity.dispatchKeyEvent(android.view.KeyEvent(a, key))
                }
            }
        }
        settle(ms)
    }

    private fun sounds(what: () -> Unit): List<Sfx> { heard.clear(); what(); return heard.toList() }

    /** What A's release brought: the soft tick of its going down ([Sounds.press]) comes before it, and is no news here. */
    private fun opens(): List<Sfx> = sounds { press(KEYCODE_BUTTON_A) }.let { if (it.firstOrNull() == Sfx.Move) it.drop(1) else it }

    @After fun deaf() { Sounds.heard = null }

    private companion object { var begun = 0L }

    private fun begin(two: Boolean) {
        // Each test's clock starts at nothing, and Sounds still knows when the last one before played: later than all of them.
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofDays(++begun))
        size = if (two) Size(832, 468) else Size(960, 540); other = if (two) Size(538, 468) else null
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        open()
        Sounds.heard = { heard += it }
    }

    /** In [name]'s page now, by one press that made [came]. */
    private fun visit(name: String, came: List<Sfx>, moves: Boolean) {
        val where = { "${Nav.route.key} on ${FocusMemory.holder(Nav.route.key)}, place ${Places.open}, studio ${Studio.open}, layer ${Layers.top != null}, bar ${TopBarFocus.held}" }
        said += "$name: ${where()}"
        if (Nav.route == Route.Home && !Places.open && !Studio.open) wrong += "$name: nothing opened"
        if (came.size != 1 || came[0] == Sfx.Move) wrong += "$name opens with $came"
        if (moves) { val m = sounds { press(KEYCODE_DPAD_DOWN) } + sounds { press(KEYCODE_DPAD_RIGHT) } + sounds { press(KEYCODE_DPAD_LEFT) }; said += "$name after moves: ${where()}"; if (Sfx.Move !in m) wrong += "$name: no tick for a move, $m" }
    }

    private fun every(two: Boolean) {
        begin(two)
        // From the bar, with every app in it, as many as it holds at a time.
        for (ids in BuiltInApps.all.map { it.id }.chunked(5)) for (id in ids) {
            go("carousel", "en") { Store.updateSettings { it.copy(look = it.look.copy(barIcons = ids)) } }
            if (id !in OwnApps.bar()) { said += ("$id has no place in the bar"); continue }
            // The button asks for the highlight itself, as it does after B from its app.
            rule.runOnUiThread { TopBarFocus.returnTo = id }; settle(1500)
            if (Selection.current != Selected.Bar(id)) { wrong += "bar $id: never reached, on ${Selection.current}"; continue }
            val came = opens()
            said += ("bar $id $came")
            visit("bar $id", came, moves = false)
            val left = sounds { press(KEYCODE_BUTTON_B) }
            said += ("bar $id goes $left")
            if (left.size != 1 || left[0] == Sfx.Move) wrong += "bar $id goes with $left"
        }
        // From Start's Tools, with a move where there is somewhere to go. Settings and System have rows of their own.
        for (app in BuiltInApps.all.filter { it.id != "settings" && it.id != SystemUi.ID }) {
            StartMenu.forgetTool()
            go("carousel", "en") {}
            rule.runOnUiThread { StartMenu.show(); StartMenu.page = "tools" }; settle(1500)
            for (k in listOf(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_UP)) for (i in 0 until 16) { if (FocusMemory.holder("start:tools") == app.id) break; press(k, 400) }
            if (FocusMemory.holder("start:tools") != app.id) { wrong += "start ${app.id}: never reached"; continue }
            val came = opens()
            said += ("start ${app.id} $came")
            visit("start ${app.id}", came, moves = app.id in setOf("journal", "upnext", "music", "achievements", "handbook"))
        }
        note("open-sound-${if (two) "two" else "one"}", said + wrong.map { "WRONG $it" })
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun onTwoScreens() = every(true)
    @Test fun onOne() = every(false)

    /** Whatever page there is ([pages]): the highlight that finds its place on it after A is silent. */
    @Test fun noPageTicksByItself() {
        begin(true)
        for ((name, layout, open) in pages()) {
            go(layout, "en") {}
            val came = sounds { rule.runOnUiThread { Sounds.pressed(KEYCODE_BUTTON_A); open() }; settle(1800) }
            if (Sfx.Move in came) wrong += "$name: $came"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
