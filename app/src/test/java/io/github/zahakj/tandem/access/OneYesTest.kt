package io.github.zahakj.tandem.access

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.LocalContext
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.A11yHeal
import io.github.zahakj.tandem.ControllerHomeService
import io.github.zahakj.tandem.audio.VolumeKeys
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorPrefs
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.ui.Confirm
import io.github.zahakj.tandem.ui.OneYesAsk
import io.github.zahakj.tandem.ui.Toasts
import io.github.zahakj.tandem.ui.accessRow
import io.github.zahakj.tandem.ui.chooseMove
import io.github.zahakj.tandem.ui.controllerSettings
import io.github.zahakj.tandem.ui.panelNeeds
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

/** One yes to device access (access/OneYes.kt, A11yHeal.kt) with a stand-in for Android's list of accessibility services. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneYesTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val me = ComponentName(ctx, ControllerHomeService::class.java).flattenToString()
    private val picked = MonitorSettings(shortcut = "key", shortcutKey = 109)

    /** Android's list. [before] happens just before the shell's write lands, [after] right after it. */
    private inner class Fake(@Volatile var list: String? = null) : A11yHeal.Lists {
        var before: () -> Unit = {}
        var after: () -> Unit = {}
        var refuses = false
        /** Android keeps the entry but doesn't start the service (restricted settings). */
        var restricted = false
        @Volatile var enabled = false
        val writes = ArrayList<String>()
        override fun read() = list
        override fun write(list: String) {
            before().also { before = {} }; Thread.sleep(30)
            writes += list
            assertTrue("the helper lets it through: $list", Rules.shell(listOf("settings", "put", "secure", "enabled_accessibility_services", list)))
            if (!refuses) this.list = list
            after().also { after = {} }
        }
        override fun on() = enabled
        override fun turnOn() { enabled = true }
        override fun runs() = !restricted && has(me)
        override fun leave(): Boolean { if (!runs()) return false; list = list.orEmpty().split(':').filter { it != me }.joinToString(":"); return true }
    }

    private lateinit var fake: Fake

    @Before fun start() {
        Handheld.reset(); Access.reset(); OneYes.reset(ctx); A11yHeal.reset(); A11yHeal.home = { true }; Confirm.request = null
        java.io.File(ctx.noBackupFilesDir, "device-access").delete()
        ctx.getSharedPreferences("controller-home", 0).edit().clear().commit()
        fake = Fake(); A11yHeal.lists = { fake }; A11yHeal.runsMs = 200; OneYesAsk.allMs = 30_000L
        settings(MonitorSettings())
    }
    @After fun stop() { start(); A11yHeal.home = io.github.zahakj.tandem.ui.HomeMode::isDefault; ShadowSettings.setCanDrawOverlays(false) }

    private fun settings(s: MonitorSettings) { MonitorPrefs.save(ctx, s); MonitorLink.settings = s }
    /** The handheld's own access, up. */
    private fun access() { Access.choose(ctx, Access.Way.Handheld); Handheld.state = Handheld.State.On }
    /** As the app does it, off the main thread. */
    private fun on(want: String? = null): Boolean = OneYes.within(10_000) { A11yHeal.turnOn(ctx, want) }
    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!what() && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertTrue(what())
    }

    @Test(timeout = 20_000) fun aPickedButtonSwitchesItOnAndTakenBackItGoes() {
        access(); fake.list = "a.b/.Other"; settings(picked)
        assertTrue(on())
        assertEquals("a.b/.Other:$me", fake.list); assertTrue(fake.enabled); assertTrue(A11yHeal.mine(ctx))
        A11yHeal.settle(ctx)
        assertTrue("still needed", fake.has(me))
        settings(MonitorSettings()); A11yHeal.settle(ctx)
        assertEquals("a.b/.Other", fake.list); assertFalse(A11yHeal.mine(ctx))
    }

    @Test(timeout = 20_000) fun oneSwitchedOnByHandStays() {
        access(); fake.list = "$me:a.b/.Other"; settings(picked)
        assertTrue(on()); assertFalse(A11yHeal.mine(ctx)); assertEquals(0, fake.writes.size)
        settings(MonitorSettings()); A11yHeal.settle(ctx); Access.choose(ctx, Access.Way.Off)
        assertEquals("$me:a.b/.Other", fake.list)
    }

    @Test(timeout = 20_000) fun switchedOffByHandItIsNoLongerTandems() {
        access(); settings(picked); assertTrue(on())
        fake.list = "a.b/.Other"; A11yHeal.gone(ctx)
        fake.list = "a.b/.Other:$me"
        settings(MonitorSettings()); A11yHeal.settle(ctx)
        assertTrue(fake.has(me))
    }

    @Test(timeout = 20_000) fun anotherAppsServiceWrittenMeanwhileIsKept() {
        access(); fake.list = "a.b/.Other"
        fake.before = { fake.list = "a.b/.Other:c.d/.New" }
        assertTrue(on(A11yHeal.HOME))
        assertEquals("a.b/.Other:c.d/.New:$me", fake.list)
    }

    @Test(timeout = 20_000) fun oneSwitchedOffMeanwhileIsNotBroughtBack() {
        access(); fake.list = "a.b/.Other:c.d/.Old"
        fake.before = { fake.list = "a.b/.Other" }
        assertTrue(on(A11yHeal.HOME))
        assertEquals("a.b/.Other:$me", fake.list)
    }

    @Test(timeout = 20_000) fun writtenOverByAnotherAppItIsPutBack() {
        access(); fake.list = "a.b/.Other"
        fake.after = { fake.list = "a.b/.Other:c.d/.New" }
        assertTrue(on(A11yHeal.HOME))
        assertEquals("a.b/.Other:c.d/.New:$me", fake.list)
    }

    @Test(timeout = 20_000) fun twoOthersInARowAreBothKept() {
        access(); fake.list = "a.b/.Other:c.d/.Old"
        // One writes before ours lands, switching its old one off; another adds its own to ours right after.
        fake.before = { fake.list = "a.b/.Other:e.f/.New" }
        fake.after = { fake.list += ":g.h/.Late" }
        assertTrue(on(A11yHeal.HOME))
        assertEquals(setOf("a.b/.Other", "e.f/.New", "g.h/.Late", me), fake.list!!.split(':').toSet())
    }

    @Test(timeout = 20_000) fun nothingIsTouchedWithoutAccess() {
        fake.list = "a.b/.Other"; settings(picked)
        assertFalse(on())
        assertFalse(OneYes.within(5_000) { OneYes.Need.entries.any { OneYes.allow(ctx, it) } })
        assertEquals("a.b/.Other", fake.list); assertEquals(0, fake.writes.size); assertFalse(A11yHeal.mine(ctx))
    }

    @Test(timeout = 20_000) fun refusedOrRestrictedAndroidsPageOpens() {
        access(); settings(picked); fake.refuses = true
        var page = 0; var done = 0
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ }) { done++ }
        until { page == 1 }
        assertFalse(A11yHeal.mine(ctx)); assertNull("no question: access is on", Confirm.request)
        fake.refuses = false; fake.restricted = true
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ }) { done++ }
        until { page == 2 }
        assertEquals(0, done)
    }

    @Test(timeout = 20_000) fun accessGoneMidwayAndroidsPageOpens() {
        access(); settings(picked)
        fake.refuses = true; fake.before = { Handheld.state = Handheld.State.Refused }
        var page = 0
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ })
        until { page == 1 }
        assertFalse(fake.has(me))
    }

    @Test(timeout = 20_000) fun withAccessItGoesStraightOn() {
        access(); settings(picked)
        var page = 0; var done = 0
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ }) { done++ }
        until { done == 1 }
        assertEquals(0, page); assertNull(Confirm.request); assertTrue(fake.has(me))
    }

    @Test(timeout = 20_000) fun theHandheldsOwnIsOfferedFirstAndOnlyWhereThereIsOne() {
        var page = 0
        Handheld.offered = true
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ })
        until { Confirm.request != null }
        val q = Confirm.request!!
        assertEquals(0, page); assertNotNull(q.alt); assertNotNull("says what it covers", q.body)
        q.altAction(); assertEquals(1, page)
        Confirm.request = null
        // Who chose Shizuku, or has no such handheld, gets Android's page as before.
        Access.choose(ctx, Access.Way.Shizuku)
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ }); until { page == 2 }
        Access.choose(ctx, Access.Way.Off); Handheld.offered = false
        OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ }); until { page == 3 }
        assertNull(Confirm.request)
    }

    @Test(timeout = 20_000) fun accessTurnedOffTheServiceGoesUnlessAButtonNeedsIt() {
        access(); settings(picked); assertTrue(on())
        Access.choose(ctx, Access.Way.Off)
        assertTrue("the picked button still works", fake.has(me))
        access(); MonitorPrefs.save(ctx, MonitorSettings())
        Access.choose(ctx, Access.Way.Off)
        assertFalse(fake.has(me))
    }

    @Test(timeout = 20_000) fun theHomeButtonTakenBackLeavesItForAPickedButton() {
        access(); settings(picked)
        assertTrue(on(A11yHeal.HOME))
        assertTrue(A11yHeal.unwant(ctx, A11yHeal.HOME)); assertTrue(fake.has(me))
        settings(MonitorSettings()); assertFalse(A11yHeal.unwant(ctx, A11yHeal.HOME)); assertFalse(fake.has(me))
    }

    @Test(timeout = 20_000) fun theMainThreadNeverWaits() {
        access(); settings(picked)
        assertFalse(A11yHeal.turnOn(ctx)); assertEquals(0, fake.writes.size)
    }

    @Test(timeout = 20_000) fun aServiceThatNeverStartsHoldsNobodyUp() {
        access(); settings(picked); fake.restricted = true; A11yHeal.runsMs = 5_000
        val stuck = kotlin.concurrent.thread { A11yHeal.turnOn(ctx) }
        until { fake.has(me) }
        fake.restricted = false
        assertTrue("another asks meanwhile", on(A11yHeal.HOME))
        stuck.join(6_000); assertFalse(stuck.isAlive)
    }

    @Test(timeout = 20_000) fun aButtonFromARestoredBackupKeepsIt() {
        access(); settings(picked); assertTrue(on())
        // Written without the rows, and not in memory yet.
        MonitorLink.settings = MonitorSettings()
        MonitorPrefs.save(ctx, MonitorSettings(shortcut = "off", menu = true, menuKey = 110)); A11yHeal.settle(ctx)
        assertTrue(fake.has(me))
        assertTrue(A11yHeal.needed(MonitorSettings(home = true, shortcut = "device"), DeviceKind.Thor, emptySet()))
        assertFalse(A11yHeal.needed(MonitorSettings(shortcut = "off"), DeviceKind.Thor, emptySet()))
    }

    @Test(timeout = 20_000) fun onlyWhatTheChoiceNeeds() {
        fun needs(s: MonitorSettings, k: DeviceKind = DeviceKind.Other) = panelNeeds(s, k).toList()
        assertEquals(emptyList<OneYes.Need>(), needs(MonitorSettings(shortcut = "off")))
        assertEquals(listOf(OneYes.Need.Keys, OneYes.Need.Overlay), needs(picked))
        assertEquals(listOf(OneYes.Need.Overlay), needs(MonitorSettings(ownButton = true, shortcut = "device"), DeviceKind.Retroid))
        assertEquals(listOf(OneYes.Need.Keys, OneYes.Need.Overlay), needs(MonitorSettings(shortcut = "off", menu = true, menuKey = 110)))
    }

    /** The service, its callbacks asked by hand. */
    private fun off() { fake.list = "a.b/.Other"; A11yHeal.gone(ctx) }
    private fun check() { A11yHeal.reset(); OneYes.within(10_000) { A11yHeal.check(ctx); true } }

    @Test(timeout = 20_000) fun switchedOffByHandItStaysOffThoughTandemIsHome() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx)
        val wrote = fake.writes.size
        off(); check()
        assertEquals("a.b/.Other", fake.list); assertEquals(wrote, fake.writes.size); assertTrue(A11yHeal.off(ctx))
        // And one the player had switched on.
        fake.list = me; A11yHeal.connected(ctx); off(); check()
        assertEquals(wrote, fake.writes.size)
    }

    @Test(timeout = 20_000) fun lostWithTheWholeProcessItComesBack() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx)
        fake.list = "a.b/.Other"; check()
        assertTrue(fake.has(me)); assertTrue(A11yHeal.mine(ctx))
    }

    @Test(timeout = 20_000) fun oneSwitchedOnByHandAndDroppedByAndroidStaysThePlayers() {
        access(); fake.list = me; A11yHeal.connected(ctx)
        fake.list = "a.b/.Other"; settings(picked)
        // A try that fails changes nothing either.
        fake.refuses = true; assertFalse(on()); assertFalse(A11yHeal.mine(ctx)); assertFalse(A11yHeal.off(ctx))
        fake.refuses = false; assertTrue(on())
        assertEquals("a.b/.Other:$me", fake.list); assertFalse(A11yHeal.mine(ctx))
        assertTrue(A11yHeal.serves(ctx, A11yHeal.MOVE)); assertTrue(A11yHeal.serves(ctx, A11yHeal.HOME))
        settings(MonitorSettings()); A11yHeal.settle(ctx); assertTrue(fake.has(me))
    }

    @Test(timeout = 20_000) fun tandemsOwnDroppedByAndroidStaysTandems() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx)
        fake.list = "a.b/.Other"; fake.refuses = true
        assertFalse(on()); assertTrue(A11yHeal.mine(ctx))
        fake.refuses = false; assertTrue(on()); assertTrue(A11yHeal.mine(ctx))
        settings(MonitorSettings()); A11yHeal.settle(ctx); assertFalse(fake.has(me))
    }

    @Test(timeout = 20_000) fun aFirstLookThatNeverEndsOpensAndroidsPage() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx); off()
        val hold = java.util.concurrent.CountDownLatch(1)
        A11yHeal.lists = { hold.await(15, java.util.concurrent.TimeUnit.SECONDS); fake }
        OneYesAsk.allMs = 200
        var page = 0; var done = 0
        try {
            OneYesAsk.go(ctx, OneYes.Need.Keys, page = { page++ }) { done++ }
            assertNotNull(OneYesAsk.said(OneYes.Need.Keys))
            until { page == 1 }
            assertNull(OneYesAsk.said(OneYes.Need.Keys)); assertFalse(OneYesAsk.waits()); assertEquals(0, done)
        } finally { hold.countDown() }
    }

    @Test(timeout = 20_000) fun theVolumeKeysAreFollowedWhoeverSwitchedItOn() {
        val service = Robolectric.buildService(ControllerHomeService::class.java).get()
        val onKey = ControllerHomeService::class.java.getDeclaredMethod("onKeyEvent", KeyEvent::class.java).apply { isAccessible = true }
        fun heard(at: Long): Boolean {
            assertEquals("Android gets the key", false, onKey.invoke(service, KeyEvent(at, at, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0)))
            onKey.invoke(service, KeyEvent(at, at + 10, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_UP, 0))
            return !VolumeKeys.once.first(KeyEvent.KEYCODE_VOLUME_UP, at, 0)
        }
        try {
            assertFalse(A11yHeal.mine(ctx)); assertTrue("the player's", heard(701_000L))
            access(); settings(picked); assertTrue(on())
            assertTrue(A11yHeal.mine(ctx)); assertTrue("Tandem's", heard(702_000L))
        } finally { service.mainLooper.quitSafely() }
    }

    @Test(timeout = 20_000) fun aBackupDoesNotBringBackWhatWasSwitchedOff() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx); off()
        val wrote = fake.writes.size
        OneYesAsk.quiet(ctx, OneYes.Need.Keys)
        until { OneYesAsk.said(OneYes.Need.Keys) == null }
        assertEquals(wrote, fake.writes.size)
    }

    @Test(timeout = 20_000) fun chosenAgainItIsAskedAboutFirst() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx); off()
        OneYesAsk.chosen(ctx, OneYes.Need.Keys)
        until { Confirm.request != null }
        assertFalse(fake.has(me))
        Confirm.request!!.action()
        until { fake.has(me) && OneYesAsk.said(OneYes.Need.Keys) == null }
        assertFalse(A11yHeal.off(ctx))
    }

    @Test(timeout = 20_000) fun aFailedTryLeavesItSwitchedOffByThePlayer() {
        access(); settings(picked); assertTrue(on()); A11yHeal.connected(ctx); off()
        fake.refuses = true; assertFalse(on())
        assertTrue(A11yHeal.off(ctx))
    }

    @Test(timeout = 20_000) fun forAPickedButtonItDoesNothingElse() {
        access(); settings(picked); assertTrue(on())
        assertFalse(A11yHeal.serves(ctx, A11yHeal.MOVE)); assertFalse(A11yHeal.serves(ctx, A11yHeal.HOME))
        chooseMove(ctx, "apps")
        assertTrue(A11yHeal.serves(ctx, A11yHeal.MOVE)); assertFalse(A11yHeal.serves(ctx, A11yHeal.HOME))
        chooseMove(ctx, "off"); assertFalse(A11yHeal.serves(ctx, A11yHeal.MOVE)); assertTrue(fake.has(me))
    }

    @Test(timeout = 20_000) fun switchedOnByHandItDoesAllAsBefore() {
        access(); fake.list = me; settings(picked); assertTrue(on())
        assertTrue(A11yHeal.serves(ctx, A11yHeal.MOVE)); assertTrue(A11yHeal.serves(ctx, A11yHeal.HOME))
    }

    @Test(timeout = 20_000) fun holdingBackChosenLaterOutlivesThePickedButton() {
        for (v in listOf("apps", "games")) {
            access(); settings(picked); assertTrue(on())
            chooseMove(ctx, v)
            settings(MonitorSettings()); A11yHeal.settle(ctx)
            assertTrue(v, fake.has(me))
            chooseMove(ctx, "off"); assertFalse(v, fake.has(me))
        }
    }

    @Test(timeout = 20_000) fun theHomeButtonChosenLaterOutlivesThePickedButton() {
        access(); settings(picked); assertTrue(on())
        A11yHeal.want(ctx, A11yHeal.HOME)
        settings(MonitorSettings()); A11yHeal.settle(ctx)
        assertTrue(fake.has(me))
        A11yHeal.unwant(ctx, A11yHeal.HOME); assertFalse(fake.has(me))
    }

    @Test(timeout = 20_000) fun aFailedTryIsTriedAgainAtTheNextPress() {
        ShadowSettings.setCanDrawOverlays(false)
        repeat(2) { n ->
            // Without an answer from its helper the access counts as gone: there again.
            access(); var went = 0; var inside = true
            assertTrue("press ${n + 1}", OneYes.overlayFirst(ctx) { went++; inside = OneYes.overlayFirst(ctx) {} })
            until { went == 1 }
            assertFalse("not round and round", inside)
        }
    }

    @Test(timeout = 20_000) fun showingOverGamesTakenAwayIsNotQuietlyAllowed() {
        access(); ShadowSettings.setCanDrawOverlays(true); assertTrue(OneYes.has(ctx, OneYes.Need.Overlay))
        ShadowSettings.setCanDrawOverlays(false)
        assertFalse(OneYes.overlayFirst(ctx) {})
        var page = 0; var done = 0
        OneYesAsk.go(ctx, OneYes.Need.Overlay, page = { page++ }) { done++ }
        until { Confirm.request != null }
        assertEquals(0, page + done)
        // Allowed by hand since, there is nothing to ask.
        Confirm.request = null; ShadowSettings.setCanDrawOverlays(true)
        OneYesAsk.go(ctx, OneYes.Need.Overlay, page = { page++ }) { done++ }
        until { done == 1 }
        assertNull(Confirm.request)
    }

    @Test(timeout = 20_000) fun itSaysThatItIsSwitchingOnAndASecondPressIsAnswered() {
        access(); settings(picked)
        val hold = java.util.concurrent.CountDownLatch(1)
        fake.before = { hold.await(10, java.util.concurrent.TimeUnit.SECONDS) }
        var done = 0; var second = 0
        try {
            OneYesAsk.go(ctx, OneYes.Need.Keys, page = {}) { done++ }
            assertNotNull(OneYesAsk.said(OneYes.Need.Keys)); assertNull(OneYesAsk.said(OneYes.Need.Quiet))
            Toasts.message = null
            OneYesAsk.go(ctx, OneYes.Need.Keys, page = { second++ }) { second++ }
            assertEquals(OneYesAsk.said(OneYes.Need.Keys), Toasts.message)
        } finally { hold.countDown() }
        until { done == 1 }
        assertNull(OneYesAsk.said(OneYes.Need.Keys)); assertEquals(0, second)
    }

    /** What [row] is, composed once. */
    private fun <T> composed(row: @Composable () -> T): T {
        var out: T? = null
        val nothing = object : AbstractApplier<Unit>(Unit) {
            override fun insertTopDown(index: Int, instance: Unit) = Unit
            override fun insertBottomUp(index: Int, instance: Unit) = Unit
            override fun remove(index: Int, count: Int) = Unit
            override fun move(from: Int, to: Int, count: Int) = Unit
            override fun onClear() = Unit
        }
        val recomposer = Recomposer(Dispatchers.Unconfined)
        val page = Composition(nothing, recomposer)
        page.setContent { CompositionLocalProvider(LocalContext provides ctx) { out = row() } }
        page.dispose(); recomposer.cancel()
        return out!!
    }

    @Test(timeout = 20_000) fun whatIsOnIsSaidWithAccessOffToo() {
        ShadowSettings.setCanDrawOverlays(true); Access.choose(ctx, Access.Way.Off)
        val line = OneYesAsk.line(ctx)!!
        assertTrue(composed { accessRow() }.help!!.contains(line))
    }

    @Test(timeout = 20_000) fun theHomeButtonsRowIsOffUntilItIsChosen() {
        access(); settings(picked); assertTrue(on())
        Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, me)
        try {
            fun row() = composed { controllerSettings() }.flatMap { it.rows }.first { it.en == "Controller Home button" }
            assertEquals(false, row().toggle)
            row().onClick()
            assertEquals(true, row().toggle); assertTrue(A11yHeal.serves(ctx, A11yHeal.HOME))
        } finally { Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, null) }
    }
}
