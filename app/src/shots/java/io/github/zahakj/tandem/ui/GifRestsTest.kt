package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.monitor.MonitorLink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

/** A GIF behind a page moves beside a game only while the companion is bright, in front and uncovered, on that page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class GifRestsTest {
    private val info = CompanionInfo(
        key = "switch:puddle-hop", title = "Puddle Hop: Lily Pad Rally", system = "Switch", systemId = "switch",
        hero = null, box = null, logo = null, mode = GameCompanion.ART, pkg = "dev.eden.eden_emulator", start = CompanionStage.start,
    )

    private fun intent(): Intent {
        Lang.choose("en")
        CompanionStage.set()
        return info.putInto(Intent(ApplicationProvider.getApplicationContext<Context>(), CompanionActivity::class.java))
    }

    @get:Rule val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }

    private fun monitorOver(on: Boolean) {
        ReflectionHelpers.callInstanceMethod<Unit>(MonitorLink, "setShown", ReflectionHelpers.ClassParameter.from(java.lang.Boolean.TYPE, on))
    }

    /** One frame of one dot. */
    private val gif = "GIF89a".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 0, 1, 0, 0, 0, 0, 0x21, 0xF9.toByte(), 4, 0, 20, 0, 0, 0, 0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0, 0x3B)

    @After fun tidy() {
        monitorOver(false)
        BottomStore.choose(BuiltIn.setups.first().id); BottomStore.remove("mygif")
        BottomPictures.file(ApplicationProvider.getApplicationContext(), "ptest", true)?.delete()
        CompanionStage.tidy()
    }

    @Test fun rests() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        BottomPictures.file(ctx, "ptest", true)!!.apply { parentFile!!.mkdirs(); writeBytes(gif) }
        val setup = Setup(id = "mygif", pages = listOf(Page("p1", pieces = listOf(Piece("c1", Kinds.CLOCK, 0, 0, 2, 1, "digital")))), background = Background(kind = "gif", picture = "ptest"))
        assertTrue(BottomStore.keep(setup) && BottomStore.choose("mygif"))
        val a = rule.activity
        fun moving(change: () -> Unit): Int {
            rule.runOnUiThread { change() }
            // Past the easing to rest.
            CompanionStage.settle(rule, 24)
            return BottomPictures.playing.get()
        }
        CompanionStage.onTestClock(rule, info)
        val bright = moving { a.wake(); a.showCompanion() }
        val covered = moving { monitorOver(true) }
        val uncovered = moving { monitorOver(false); a.wake() }
        val dimmed = moving { a.touchedAt.value = android.os.SystemClock.uptimeMillis() - io.github.zahakj.tandem.ScreenOff.DIM_AFTER_MS - 1_000 }
        val woken = moving { a.wake() }
        val onGame = moving { a.face.value = GameCompanion.ART }
        val onPage = moving { a.showCompanion(); a.wake() }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        val behind = moving { }
        val all = "bright $bright, under the Monitor $covered, uncovered $uncovered, dimmed $dimmed, woken $woken, on the Game face $onGame, on its page $onPage, in the background $behind"
        println("GIFs moving: $all")
        assertEquals(all, listOf(1, 1, 1, 1), listOf(bright, uncovered, woken, onPage))
        assertEquals(all, 0, covered + dimmed + onGame + behind)
    }
}
