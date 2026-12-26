package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.MutableDoubleState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.ExtrasStore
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

/** The companion's motion clock runs beside a game while something on the screen moves with it, and only then. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionRestsTest {
    /** A game without art: its title is all that can move. */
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

    private fun floating(on: Boolean) = ExtrasStore.update { it.copy(floating = on) }

    /** Tandem Monitor's own window over the companion, as its service says it. */
    private fun monitorOver(on: Boolean) {
        ReflectionHelpers.callInstanceMethod<Unit>(MonitorLink, "setShown", ReflectionHelpers.ClassParameter.from(java.lang.Boolean.TYPE, on))
    }

    @After fun tidy() { monitorOver(false); floating(true); CompanionStage.tidy() }

    @Test fun rests() {
        // The clock is the one number of its kind that changes here ([SteadyClock]).
        var ticks = 0
        val watch = Snapshot.registerApplyObserver { changed, _ -> ticks += changed.count { it is MutableDoubleState } }
        fun ticks(change: () -> Unit): Int {
            rule.runOnUiThread { change(); rule.activity.wake() }
            // Past the entrance and the easing to rest.
            CompanionStage.settle(rule, 20)
            ticks = 0
            CompanionStage.settle(rule, 8)
            return ticks
        }
        try {
            CompanionStage.onTestClock(rule, info)
            val title = ticks { floating(true) }
            val still = ticks { floating(false) }
            val pip = ticks { rule.activity.showCompanion() }
            val under = ticks { monitorOver(true) }
            val back = ticks { monitorOver(false) }
            val all = "the title sways $title, nothing moves on the art $still, Pip $pip, under the Monitor $under, Pip again $back"
            println("Ticks in two seconds: $all")
            assertTrue(all, title > 5 && pip > 5 && back > 5)
            assertEquals(all, 0, still + under)
        } finally { watch.dispose() }
    }
}
