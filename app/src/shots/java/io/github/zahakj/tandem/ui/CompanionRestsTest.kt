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
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomStore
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
        CompanionStage.startStill(ApplicationProvider.getApplicationContext())
        return info.putInto(Intent(ApplicationProvider.getApplicationContext<Context>(), CompanionActivity::class.java))
    }

    private val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }
    @get:Rule val rules: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(io.github.zahakj.tandem.MainAwake()).around(rule)

    /**
     * The game's page: once it has opened nothing on it changes and nothing is drawn, not even with everything that could
     * move switched on, so an open page costs the battery nothing. Without art and with it, where the fade and the header are measured.
     */
    @Test fun theGamesPageStandsStill() {
        val dir = java.io.File(rule.activity.cacheDir, "rests" + System.nanoTime()).apply { mkdirs() }
        BottomStore.init(dir)
        BottomStore.choose("tandem/play")
        val seen = ArrayList<String>()
        var drawn = 0
        val watch = Snapshot.registerApplyObserver { changed, _ -> changed.mapTo(seen) { it.toString() } }
        val draws = android.view.ViewTreeObserver.OnPreDrawListener { drawn++; true }
        val tree = rule.activity.window.decorView.viewTreeObserver
        fun still(i: CompanionInfo): Pair<Int, List<String>> {
            CompanionStage.onTestClock(rule, i)
            rule.runOnUiThread { rule.activity.showCompanion(); rule.activity.wake() }
            // Its pictures come from files, on threads of their own.
            CompanionStage.settle(rule, 60)
            seen.clear(); drawn = 0
            CompanionStage.settle(rule, 16)
            return drawn to seen.toList()
        }
        try {
            floating(true)
            rule.runOnUiThread { tree.addOnPreDrawListener(draws) }
            for (i in listOf(info, info.copy(key = "switch:puddle-hop-art", hero = CompanionStage.hero(dir)))) {
                val (d, changed) = still(i)
                assertEquals("changes in four seconds, art ${i.hero != null}", emptyList<String>(), changed)
                assertEquals("drawn in four seconds, art ${i.hero != null}", 0, d)
            }
            // And drawing is seen here where there is some: today's companion moves.
            BottomStore.choose(BottomIds.SETUP_CLASSIC)
            val (d, changed) = still(info)
            assertTrue("today's companion drawn $d times, ${changed.size} changes", d > 5 && changed.size > 5)
        } finally { watch.dispose(); rule.runOnUiThread { if (tree.isAlive) tree.removeOnPreDrawListener(draws) }; BottomStore.choose(BottomIds.SETUP_CLASSIC) }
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
