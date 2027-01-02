package io.github.zahakj.tandem

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.access.MakerService
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.ui.Nav
import io.github.zahakj.tandem.ui.WaitBack
import io.github.zahakj.tandem.ui.LaunchFx
import io.github.zahakj.tandem.ui.NewWrap
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** What is done because a game is open goes by what runs now, not by a list from before a rest (RunningGames.openNow). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OldListTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val plus = PeanutsNative.PLUS
    private val eden = "io.github.zahakj.edenduo"
    private val title = "0100ABCD12340000"
    private lateinit var coral: Game
    private lateinit var other: Game
    private val retro get() = other.platform.allPlayers.first { it.packageName.startsWith("com.retroarch") }.packageName
    @Volatile private var runs: String? = null
    private var asked = 0

    @Before fun start() {
        Lang.init(ctx); SystemPrefs.init(ctx); Store.init(ctx); HomeStore.init(ctx)
        val all = Platforms.all(ctx)
        fun game(id: String, name: String) = all.first { it.id == id }.let { p -> Game(p, File(Library.romsDir, "$id/$name").apply { parentFile!!.mkdirs(); writeText("g") }, name.substringBefore('.'), null) }
        coral = game("switch", "Coral Quest.nsp"); other = game("snes", "Made Up.sfc")
        Libraries.all = listOf(coral, other).map { PlatformLibrary(it.platform, listOf(it), ArtIndex(listOf(it.platform.id), true, emptyList())) }
        for (p in PeanutsNative.PACKAGES + eden + retro) shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = p; applicationInfo = ApplicationInfo().apply { packageName = p; name = p } })
        unread(); Emulators.refresh(ctx)
        // The last game started in each app, as Launcher keeps it.
        val last = ctx.getSharedPreferences("last_played", Context.MODE_PRIVATE).edit()
        for ((p, g) in listOf(plus to coral, retro to other)) { last.putString(p, "$p|${g.file.path}"); RunningGames.onStarted(ctx, p) }
        last.commit()
        Processes.ask = { asked++; runs }
        Processes.forget()
    }

    /** The installed apps are read once for the whole run: another test may have been first. */
    private fun unread() = Emulators::class.java.getDeclaredField("ready").apply { isAccessible = true }.setBoolean(Emulators, false)

    @After fun over() {
        unread()
        runs = none; Processes.ask = { runs }; Processes.forget(); RunningGames.refresh(ctx, 0)
        LaunchFx.waiting?.drop(); power.setIsInteractive(true)
        Processes.ask = Processes::asked; Processes.forget(); RunningGames.lookedAt = 0
        runs = null; RunningGames.refresh(ctx, 0)
        LaunchFx.endCloseAsk(); LaunchFx.problem = null
        Handheld.reset(); Access.reset(); File(ctx.noBackupFilesDir, "device-access").delete()
        Libraries.all = emptyList(); PeanutsNative.forget(); Library.romsDir.deleteRecursively()
    }

    /** What Android says with these games' activities open. */
    private fun open(vararg at: Pair<String, String>): String =
        "00:05 init\n" + at.joinToString("") { "00:05 ${it.first}\n" } + Processes.SPLIT + "\nACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)\nDisplay #0 (activities from top to bottom):\n" +
            at.withIndex().joinToString("") { (i, a) ->
                "  * Task{8a1c2$i #2$i type=standard A=1018$i:${a.first} U=0 visible=false visibleRequested=false mode=fullscreen translucent=false sz=1}\n" +
                    "    * Hist  #0: ActivityRecord{51f9a$i u0 ${a.first}/${a.second} t2$i}\n"
            }

    private val coralOpen get() = open(plus to "dev.nxnative.android.GameActivity")
    private val otherOpen get() = open(retro to "com.retroarch.browser.retroactivity.RetroActivityFuture")

    /** Seen open, then a long rest in which [now] came to be. */
    private fun rested(now: String?, before: String = coralOpen, listed: List<Game> = listOf(coral)) {
        runs = before; Processes.forget(); RunningGames.refresh(ctx, 0)
        assertEquals(listed.map { it.key }, RunningGames.list.map { it.game?.key })
        runs = now; Processes.forget(); later(60_000); asked = 0
    }

    @Test fun anOldListIsLookedAtAgain() {
        rested(coralOpen); assertTrue(RunningGames.openNow(ctx, coral.key)); assertEquals(1, asked)
        // Just looked: no second one.
        Processes.forget(); assertTrue(RunningGames.openNow(ctx, coral.key)); assertEquals(1, asked)
        rested(otherOpen); assertFalse(RunningGames.openNow(ctx, coral.key))
        // It can't be seen: what was known counts.
        rested(null); assertTrue(RunningGames.openNow(ctx, coral.key))
    }

    private fun press() {
        val spec = coral.platform.allPlayers.first { it.packageName == plus }
        Launcher.begin(ctx, Launcher.Plan(coral, spec, null, null, false), null)
        val until = System.nanoTime() + 5_000_000_000
        while (LaunchFx.closeAsk == null && LaunchFx.problem == null && System.nanoTime() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }
    }

    @Test fun aGameThatEndedMeanwhileDoesntSkipTheQuestion() {
        rested(otherOpen); press()
        assertEquals(listOf(other.key), LaunchFx.closeAsk?.closing?.map { it.game?.key })
    }

    @Test fun oneStillOpenComesBackWithoutAQuestion() {
        rested(open(plus to "dev.nxnative.android.GameActivity", retro to "com.retroarch.browser.retroactivity.RetroActivityFuture")); press()
        assertNull(LaunchFx.closeAsk)
    }

    private val power get() = shadowOf(ctx.getSystemService(android.os.PowerManager::class.java))
    private val all = java.util.Collections.synchronizedList(ArrayList<String>())
    // Every wait here ends within seconds: one without an end holds up everybody's tests.
    private val sec = java.util.concurrent.TimeUnit.SECONDS
    private fun held(gate: java.util.concurrent.CountDownLatch) { gate.await(10, sec) }
    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idleFor(10, java.util.concurrent.TimeUnit.MILLISECONDS)
    private fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!done()) { assertTrue("never: $what, $all", System.nanoTime() < end); idle(); Thread.sleep(10) }
    }

    /** A on the coral game with a look that takes 600 ms: what happens, in order. [during]: done once the zoom is over, or, held, once the card is forward. */
    private fun order(look: () -> Unit = { Thread.sleep(600) }, during: (() -> Unit)? = null): List<String> {
        all.clear()
        Processes.ask = { look(); all += "seen"; runs }
        val main = kotlinx.coroutines.MainScope()
        LaunchFx.attach()
        try {
            Launcher.begin(ctx, Launcher.Plan(coral, coral.platform.allPlayers.first { it.packageName == plus }, null, null, false), null)
            val l = LaunchFx.playing
            assertNotNull("the press is answered at once", l)
            var over = false
            main.launch {
                LaunchFx.run(l!!, object : LaunchFx.Stage {
                    override fun lift() { all += "lift" }
                    override suspend fun zoom() { all += "zoom"; delay(160); all += "dark" }
                    override suspend fun back() { assertNull("asked before the card is back", LaunchFx.closeAsk); all += "back" }
                    override suspend fun start() { assertTrue(l.started); assertTrue(l.wait!!.claim()); all += "start" }
                })
                over = true
            }
            if (during != null) { until("the wait") { "dark" in all || l!!.held && "lift" in all }; during() }
            until("the end") { over }
            if (LaunchFx.closeAsk != null) { assertFalse(LaunchFx.busy); all += "ask" }
            return all.toList()
        } finally { main.cancel(); LaunchFx.done(); LaunchFx.detach() }
    }
    private val none get() = open()

    @Test fun theSameGameStillOpen() { rested(coralOpen); assertEquals(listOf("lift", "zoom", "dark", "seen", "start"), order()) }
    @Test fun theSameGameEnded() { rested(none); assertEquals(listOf("lift", "zoom", "dark", "seen", "start"), order()) }
    @Test fun theSameGameEndedAndAnotherOpen() { rested(otherOpen); assertEquals(listOf("lift", "zoom", "dark", "seen", "back", "ask"), order()) }
    /** Where the question is likely the zoom waits for the answer, and the card comes forward meanwhile. */
    @Test fun anotherStillOpen() { rested(otherOpen, otherOpen, listOf(other)); assertEquals(listOf("lift", "seen", "back", "ask"), order()) }
    @Test fun anotherEnded() { rested(none, otherOpen, listOf(other)); assertEquals(listOf("lift", "seen", "zoom", "dark", "start"), order()) }
    @Test fun nothingWasOpen() { rested(none, none, emptyList()); assertEquals(listOf("lift", "zoom", "dark", "seen", "start"), order()) }

    /** A look that answers only after everything is over: what happened before, and that nothing comes of the answer. */
    private fun stuck(during: (() -> Unit)? = null): List<String> {
        val gate = java.util.concurrent.CountDownLatch(1)
        val asks = LaunchFx.closeAsk
        try {
            val before = order({ held(gate) }, during)
            val question = LaunchFx.closeAsk
            gate.countDown(); until("the late answer") { "seen" in all }
            repeat(30) { idle(); Thread.sleep(5) }
            assertEquals("a late answer does something", before + "seen", all.toList())
            assertEquals(question, LaunchFx.closeAsk); assertFalse(LaunchFx.busy); assertNull(LaunchFx.waiting); assertNull(LaunchFx.problem)
            assertNull("something was opened", shadowOf(ctx as android.app.Application).nextStartedActivity)
            return before
        } finally { gate.countDown(); assertNull(asks) }
    }
    /** The look never answers, and nothing speaks for an open game: on without it. */
    @Test(timeout = 40_000) fun stuckNothingOpen() { rested(otherOpen, none, emptyList()); assertEquals(listOf("lift", "zoom", "dark", "start"), stuck()) }
    private val goesBack = { assertTrue(LaunchFx.waiting!!.drop()) }
    /** B during the wait: the card goes back, and a late answer starts and asks nothing. */
    @Test fun backDuringTheWait() { rested(coralOpen); assertEquals(listOf("lift", "zoom", "dark", "back"), stuck(goesBack)) }
    @Test fun backDuringTheWaitAnotherOpen() { rested(otherOpen, otherOpen, listOf(other)); assertEquals(listOf("lift", "back"), stuck(goesBack)); assertNull(LaunchFx.closeAsk) }
    private val plan get() = Launcher.Plan(coral, coral.platform.allPlayers.first { it.packageName == plus }, android.content.Intent("x").setPackage(plus), null, false)
    /** B in the last moment, with the start already under way (a save being looked at): it opens nothing. After it, B is too late. */
    @Test fun backWhileItStarts() {
        runs = none
        val w = LaunchWait(ctx); assertTrue(w.drop()); assertFalse(w.claim())
        assertTrue(Launcher.start(ctx, plan, w) is LaunchProblem.Left)
        assertNull(shadowOf(ctx as android.app.Application).nextStartedActivity)
        val late = LaunchWait(ctx); assertTrue(late.claim()); assertFalse(late.drop()); assertNull(LaunchFx.waiting)
    }
    /** A new game's paper goes as the game opens, whoever started it; a start called off leaves it on. */
    @Test(timeout = 40_000) fun aPresentUntilItsGameOpens() {
        fun wraps(on: Boolean) { Store.updateSettings { it.copy(look = it.look.copy(wrapNew = on)) }; NewWrap.arrived(ctx, Libraries.all!!, setOf("one that was there"), emptySet()) }
        wraps(true)
        val gate = java.util.concurrent.CountDownLatch(1)
        try {
            assertEquals(setOf(coral.key, other.key), NewWrap.wrapped)
            rested(none, none, emptyList()); Processes.ask = { held(gate); all += "seen"; none }; all.clear()
            Launcher.begin(outside(), real, null); assertTrue(LaunchFx.waiting!!.drop())
            gate.countDown(); until("the late answer") { "seen" in all }; repeat(30) { idle(); Thread.sleep(5) }
            assertEquals("called off, both wait on", setOf(coral.key, other.key), NewWrap.wrapped)
            assertTrue("$opened", opened.isEmpty())
            Processes.forget(); Launcher.begin(outside(), real, null)
            until("its paper goes, ${LaunchFx.problem}") { coral.key !in NewWrap.wrapped }
            assertEquals("the other one waits", setOf(other.key), NewWrap.wrapped); assertTrue("$opened", "the game" in opened)
        } finally { gate.countDown(); Sessions.finish(ctx); wraps(false); Store.remove(coral.key) }
    }
    /** With motion off there is no card: B calls it off all the same. */
    @Test fun backWithMotionOff() {
        rested(otherOpen, otherOpen, listOf(other))
        val gate = java.util.concurrent.CountDownLatch(1); all.clear()
        Processes.ask = { held(gate); all += "seen"; runs }
        Launcher.begin(ctx, plan, null); repeat(5) { idle() }
        goesBack(); gate.countDown(); until("the late answer") { "seen" in all }; repeat(30) { idle(); Thread.sleep(5) }
        assertNull(LaunchFx.closeAsk); assertNull(LaunchFx.problem); assertNull(shadowOf(ctx as android.app.Application).nextStartedActivity)
        // And the next press is taken.
        press(); assertEquals(listOf(other.key), LaunchFx.closeAsk?.closing?.map { it.game?.key })
    }

    /** B once, with a menu open under it if [menu]: whether the menu got it. */
    private fun menuGetsB(menu: Boolean, noted: Boolean): Boolean {
        var got = false
        val owner = object : androidx.activity.OnBackPressedDispatcherOwner {
            override val lifecycle = androidx.lifecycle.LifecycleRegistry.createUnsafe(this).apply { currentState = androidx.lifecycle.Lifecycle.State.RESUMED }
            override val onBackPressedDispatcher = androidx.activity.OnBackPressedDispatcher { }
        }
        val recomposer = androidx.compose.runtime.Recomposer(kotlinx.coroutines.Dispatchers.Unconfined)
        val page = androidx.compose.runtime.Composition(NoPicture, recomposer)
        Nav.groupMenu = menu
        try {
            page.setContent {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides owner, androidx.lifecycle.compose.LocalLifecycleOwner provides owner,
                ) { androidx.activity.compose.BackHandler(menu) { got = true }; WaitBack(noted) }
            }
            owner.onBackPressedDispatcher.onBackPressed()
            return got
        } finally { Nav.groupMenu = false; page.dispose(); recomposer.cancel() }
    }
    private object NoPicture : androidx.compose.runtime.AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
    /** B is for what the player sees: an open menu with motion off, until the note is there; else the start. */
    @Test(timeout = 30_000) fun backGoesToWhatIsSeen() {
        val w = LaunchWait(ctx)
        assertTrue(menuGetsB(menu = true, noted = false)); assertFalse("called off unseen", w.dropped.isCompleted)
        assertFalse(menuGetsB(menu = true, noted = true)); assertTrue("the note says so", w.dropped.isCompleted)
        val bare = LaunchWait(ctx); menuGetsB(menu = false, noted = false); assertTrue("nothing else is open", bare.dropped.isCompleted)
        val card = LaunchWait(ctx); LaunchFx.play(ctx, plan, wait = card)
        try { assertFalse(menuGetsB(menu = true, noted = false)); assertTrue("its card is there", card.dropped.isCompleted) } finally { LaunchFx.done() }
    }

    /** The handheld goes to sleep during the wait: no start, no question, and the home is there on waking. */
    private val sleeps = { power.setIsInteractive(false); ctx.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF)); idle() }
    @Test fun sleepDuringTheWait() { rested(coralOpen); assertEquals(listOf("lift", "zoom", "dark"), stuck(sleeps)) }
    @Test fun sleepDuringTheWaitAnotherOpen() { rested(otherOpen, otherOpen, listOf(other)); assertEquals(listOf("lift"), stuck(sleeps)); assertNull(LaunchFx.closeAsk) }
    /** Asleep and awake again before the answer: it stays called off. */
    @Test fun aShortSleep() { rested(coralOpen); assertEquals(listOf("lift", "zoom", "dark"), stuck { sleeps(); power.setIsInteractive(true) }) }
    /** Nobody has said yet that the screen went off: it is asked in the last moment. */
    @Test fun asleepInTheLastMoment() { val w = LaunchWait(ctx); power.setIsInteractive(false); assertFalse(w.claim()); assertTrue(w.asleep) }

    private fun handheld(s: Handheld.State = Handheld.State.On) = standIn(ctx, s)
    private fun fails(times: Int) = repeat(times) { runs = null; Processes.forget(); RunningGames.refresh(ctx, 0); assertTrue(RunningGames.list.isEmpty()) }
    private fun later(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms))
    /** For files and saves: a failed look leaves in doubt what was open, for a while, with access on, and until a look works. */
    @Test fun aFailedLookLeavesItInDoubtForAWhile() {
        handheld()
        rested(coralOpen); fails(2); assertTrue(RunningGames.mayRun(coral.key)); assertFalse(RunningGames.mayRun(other.key)); assertTrue(RunningGames.openNow(ctx, coral.key))
        // It runs out, however often looks go on failing.
        later(30_000); fails(1); assertTrue(RunningGames.mayRun(coral.key))
        later(16_000); assertFalse(RunningGames.mayRun(coral.key)); fails(2); assertFalse(RunningGames.mayRun(coral.key))
        // A look that works has the last word.
        rested(coralOpen); fails(2); runs = none; Processes.forget(); assertFalse(RunningGames.openNow(ctx, coral.key)); fails(1); assertFalse(RunningGames.mayRun(coral.key))
        // Started since the last look; seen to end.
        RunningGames.onStarted(ctx, plus); RunningGames.lookedAt = 0; runs = null; RunningGames.refresh(ctx, 0); assertTrue(RunningGames.mayRun(coral.key))
        RunningGames.ended(plus); assertFalse(RunningGames.mayRun(coral.key))
        // Without access there is no doubt, as ever.
        for (s in listOf(Handheld.State.Refused, Handheld.State.Silent, Handheld.State.Off)) { rested(coralOpen); fails(2); handheld(s); assertFalse("$s", RunningGames.mayRun(coral.key)); handheld() }
    }
    /** For starting, a failed look means what it always did: nothing is asked, the game starts. */
    @Test fun aFailedLookStartsIt() {
        handheld()
        rested(otherOpen, otherOpen, listOf(other)); fails(2); assertEquals(listOf("lift", "zoom", "dark", "seen", "start"), order().distinct())
        assertNull(LaunchFx.closeAsk)
    }

    /** What the start of the coral game opens, its app having a front door of its own. */
    private val opened = java.util.Collections.synchronizedList(ArrayList<String?>())
    private fun outside(): Context {
        // Tandem's own door is shut in the build with the made-up library (ShutDoor): seen from before it.
        opened.clear()
        val from = object : android.content.ContextWrapper(ctx) {
            override fun startActivity(i: android.content.Intent) { opened += i.action }
            override fun startActivity(i: android.content.Intent, o: android.os.Bundle?) { opened += i.action }
        }
        val pm = shadowOf(ctx.packageManager)
        val front = android.content.ComponentName(plus, "$plus.Front")
        pm.addActivityIfNotPresent(front)
        pm.addIntentFilterForActivity(front, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
        return from
    }
    private val real get() = Launcher.Plan(coral, plan.spec, android.content.Intent("the game").setPackage(plus).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK), null, false)
    private fun opens(): List<String?> { assertNull(Launcher.start(outside(), real)); return opened }

    // --- A slow look: an open game is never started over ---

    private val session get() = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
    /** A, all the way until the game is there, each look doing [look] first: whether it was started, not brought back. */
    private fun startsOver(look: () -> Unit): Boolean {
        session.edit().clear().commit()
        Processes.ask = { look(); runs }
        try {
            Launcher.begin(outside(), real, null)
            val end = System.nanoTime() + 25_000_000_000
            while (!session.contains("key")) { assertTrue("it never opens: ${LaunchFx.problem}, ${LaunchFx.closeAsk}", System.nanoTime() < end); idle(); Thread.sleep(10) }
            assertEquals("$opened", session.getBoolean("new", true), "the game" in opened)
            return "the game" in opened
        } finally { session.edit().clear().commit() }
    }
    private val slowly = { Thread.sleep(3_000) }
    @Test(timeout = 60_000) fun anOpenGameComesBackAfterASlowLook() { handheld(); rested(coralOpen); assertFalse(startsOver(slowly)) }
    /** Seen open by the first look, and by the time it starts a second one fails: it still comes back. */
    @Test(timeout = 60_000) fun seenOpenItComesBackThoughTheNextLookFails() {
        handheld(); rested(coralOpen); LaunchFx.attach()
        try {
            val from = outside()
            Launcher.begin(from, real, null)
            val l = LaunchFx.playing!!; until("the first look") { l.look!!.isCompleted }
            runs = null; later(2_000); asked = 0
            Processes.ask = { asked++; null }
            assertNull(Launcher.start(from, real, l.wait)); idle()
            assertTrue("no second look", asked > 0); assertTrue("$opened", "the game" !in opened); assertFalse("started over", session.getBoolean("new", true))
        } finally { LaunchFx.done(); LaunchFx.detach(); session.edit().clear().commit() }
    }
    /** Seen to be open only a moment ago: the same. */
    @Test(timeout = 60_000) fun soItDoesWhenJustSeen() { handheld(); rested(coralOpen); RunningGames.refresh(ctx, 0); assertFalse(RunningGames.old()); assertFalse(startsOver(slowly)) }
    /** Left a moment ago, and no look since: the list knows nothing of it. */
    @Test(timeout = 60_000) fun soItDoesRightAfterLeaving() {
        handheld(); rested(none, none, emptyList()); RunningGames.onStarted(ctx, plus); later(10_000); RunningGames.stirred()
        runs = coralOpen; assertTrue(RunningGames.list.isEmpty()); assertFalse(startsOver(slowly))
    }
    /** Opened outside Tandem's sight while it was away. */
    @Test fun beingAwaySpeaksForOne() {
        rested(none, none, emptyList()); assertFalse(RunningGames.somethingMayRun())
        RunningGames.stirred(); assertTrue(RunningGames.somethingMayRun()); later(10); RunningGames.refresh(ctx, 0); assertFalse(RunningGames.somethingMayRun())
        // A failed look ends nothing.
        rested(coralOpen); fails(2); assertTrue(RunningGames.somethingMayRun()); later(60_000); assertTrue(RunningGames.somethingMayRun())
    }
    /** No look ever works: once they are over it starts, as it always did. */
    @Test(timeout = 60_000) fun withNoAnswerAtAllItStarts() { handheld(); rested(null); assertTrue(startsOver { Thread.sleep(2_000) }) }
    /** Nothing speaks for an open game: it starts while the look still goes on, and what that saw isn't kept. */
    @Test(timeout = 60_000) fun withNothingOpenItDoesntWait() {
        handheld(); rested(none, none, emptyList())
        val gate = java.util.concurrent.CountDownLatch(1); var seen = false
        try { assertTrue(startsOver { held(gate); seen = true }); assertFalse("it waited", seen) } finally { gate.countDown() }
        until("the look is over") { seen }; Processes.snapshot(0); asked = 0; Processes.forget(); Processes.ask = { asked++; runs }; Processes.snapshot(); assertEquals(1, asked)
    }
    /** Access chosen but refused or silent, the game open once and ended since: A starts it, never the app's own menu. */
    @Test(timeout = 20_000) fun refusedItStartsAnew() = anew(Handheld.State.Refused)
    @Test(timeout = 20_000) fun silentItStartsAnew() = anew(Handheld.State.Silent)
    private fun anew(s: Handheld.State) {
        handheld(); rested(coralOpen); RunningGames.onStarted(ctx, plus); fails(1); handheld(s)
        repeat(2) { opens().let { assertTrue("$it", "the game" in it && android.content.Intent.ACTION_MAIN !in it) } }
    }
    @Test fun noSaveCheckAfterTwoFailedLooks() {
        assertTrue(PeanutsNative.take(plus, """{"library":[{"title_id":"$title","name":"Coral Quest","state":"ready","game":"${coral.file.path}"}]}"""))
        handheld(); rested(coralOpen); fails(2); Handheld.state = Handheld.State.On
        assertNull(SaveSync.beforeLaunch(ctx, coral, plus))
        // Long enough in doubt: the check is made, and says that nothing answers.
        later(46_000); assertNotNull(SaveSync.beforeLaunch(ctx, coral, plus))
        // So it is at once for one that wasn't open when last seen.
        rested(none, none, emptyList()); fails(2); Handheld.state = Handheld.State.On
        assertNotNull(SaveSync.beforeLaunch(ctx, coral, plus))
    }

    @Test fun theSaveCheckGoesByWhatRunsNow() {
        assertTrue(PeanutsNative.take(plus, """{"library":[{"title_id":"$title","name":"Coral Quest","state":"ready","game":"${coral.file.path}"}]}"""))
        // Device access is on, but nothing answers: a check that is begun says that it failed.
        Access.choose(ctx, Access.Way.Handheld); Handheld.maker = MakerService({ null }, answerMs = 200); Handheld.takeMs = 200
        fun check(now: String): String? { Handheld.state = Handheld.State.On; rested(now); return SaveSync.beforeLaunch(ctx, coral, plus) }
        assertNull(check(coralOpen))
        assertNotNull(check(otherOpen))
    }
}
