package io.github.zahakj.tandem

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.data.ArchiveStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.remote.Archiving
import io.github.zahakj.tandem.remote.Stays
import io.github.zahakj.tandem.ui.ArchiveGame
import io.github.zahakj.tandem.ui.Confirm
import io.github.zahakj.tandem.ui.DeleteGame
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.StorageEntry
import io.github.zahakj.tandem.ui.StoragePage
import io.github.zahakj.tandem.ui.Toasts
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

/**
 * A game's files are not archived or deleted while it may be open: a look that fails doesn't say that it isn't
 * ([RunningGames.mayRunNow]). Made-up files in the test's own folder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenBeforeMoveTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var game: Game
    private val retro get() = game.platform.allPlayers.first { it.packageName.startsWith("com.retroarch") }.packageName
    @Volatile private var runs: String? = null

    @Before fun start() {
        // The games folder is read once for the whole run, the storage it is on for each test: another class may have been first.
        org.robolectric.shadows.ShadowEnvironment.setExternalStorageDirectory(Library.romsDir.parentFile!!.apply { mkdirs() }.toPath())
        Lang.init(ctx); SystemPrefs.init(ctx); Store.init(ctx); HomeStore.init(ctx); ArchiveStore.init(ctx); Archiving.init(ctx)
        val snes = Platforms.all(ctx).first { it.id == "snes" }
        game = Game(snes, File(Library.romsDir, "snes/Set/Made Up.sfc").apply { parentFile!!.mkdirs(); writeText("made up") }, "Made Up", null)
        Libraries.all = listOf(PlatformLibrary(snes, listOf(game), ArtIndex(listOf("snes"), true, emptyList())))
        shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = retro; applicationInfo = ApplicationInfo().apply { packageName = retro; name = retro } })
        unread(); Emulators.refresh(ctx)
        ctx.getSharedPreferences("last_played", Context.MODE_PRIVATE).edit().putString(retro, "$retro|${game.file.path}").commit()
        standIn(ctx, Handheld.State.On)
        Processes.ask = { runs }
        RunningGames.onStarted(ctx, retro)
        sees(open); assertEquals(listOf(game.key), RunningGames.list.map { it.game?.key })
        Toasts.message = null
    }

    /** The installed apps are read once for the whole run: another test may have been first. */
    private fun unread() = Emulators::class.java.getDeclaredField("ready").apply { isAccessible = true }.setBoolean(Emulators, false)
    private fun later(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms))

    @After fun over() {
        unread()
        sees(none); Processes.ask = Processes::asked; Processes.forget(); RunningGames.lookedAt = 0
        Confirm.request = null; DeleteGame.close(); Toasts.message = null
        ArchiveStore.remove(setOf(game.key))
        Handheld.reset(); Access.reset(); File(ctx.noBackupFilesDir, "device-access").delete()
        Libraries.all = emptyList(); Library.romsDir.deleteRecursively()
    }

    private val none = "00:05 init\n${Processes.SPLIT}\nACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)\nDisplay #0 (activities from top to bottom):\n"
    private val open get() = none.replace("init\n", "init\n00:05 $retro\n") +
        "  * Task{8a1c20 #20 type=standard A=10180:$retro U=0 visible=false visibleRequested=false mode=fullscreen translucent=false sz=1}\n" +
        "    * Hist  #0: ActivityRecord{51f9a0 u0 $retro/com.retroarch.browser.retroactivity.RetroActivityFuture t20}\n"
    private fun sees(what: String?) { runs = what; Processes.forget(); RunningGames.refresh(ctx, 0) }
    /** Looks fail from now on, the list on the screen is empty. */
    private fun fails() { sees(null); sees(null); assertTrue(RunningGames.list.isEmpty()) }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!done()) { assertTrue("never: $what; ${Toasts.message}", System.nanoTime() < end); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
    }
    private val running get() = Tx.s(R.string.system_disk_running)
    private fun entry(f: File, g: Game? = null) = StorageEntry("e", f.name, null, 7L, Color.Red, Glyph.Trash, rel = StorageProbe.rel(f)!!, isDir = f.isDirectory, game = g)

    @Test(timeout = 60_000) fun whatMayBeOpen() {
        fails(); assertEquals(listOf(game.key), RunningGames.mayRunNow(ctx).map { it.game?.key })
        runs = none; assertTrue(RunningGames.mayRunNow(ctx).isEmpty())
        fails(); assertTrue("seen to have ended", RunningGames.mayRunNow(ctx).isEmpty())
        // It runs out, and without access there is no doubt, as ever.
        sees(open); fails(); later(RunningGames.UNSURE_MS); assertTrue(RunningGames.mayRunNow(ctx).isEmpty())
        sees(open); fails(); standIn(ctx, Handheld.State.Refused); assertTrue(RunningGames.mayRun().isEmpty())
        // What moves or deletes files holds back as long there too.
        assertEquals(listOf(game.key), RunningGames.mayRunNow(ctx).map { it.game?.key })
        later(RunningGames.UNSURE_MS); assertTrue(RunningGames.mayRunNow(ctx).isEmpty())
    }

    /** Device access turned off, or gone, with the game open: no delete at once. */
    @Test(timeout = 60_000) fun withAccessGoneItStaysToo() {
        for (s in listOf(Handheld.State.Off, Handheld.State.Refused)) {
            standIn(ctx, Handheld.State.On); later(1_000); RunningGames.onStarted(ctx, retro); sees(open); runs = null; standIn(ctx, s); Processes.forget(); Toasts.message = null
            StoragePage.askDelete(ctx, entry(game.file.parentFile!!)); until("an answer") { Toasts.message != null || Confirm.request != null }
            assertEquals("$s", running, Toasts.message); assertNull(Confirm.request)
            assertEquals(Stays.Open, archive()); assertTrue(game.file.exists())
        }
    }

    /** Without access nothing is ever seen: a game played and closed again is no reason to keep its files. */
    @Test(timeout = 60_000) fun withoutAccessOneOnlyStartedDoesntStay() {
        sees(none); later(1_000); RunningGames.onStarted(ctx, retro); runs = null; Processes.forget()
        // With access it may be open.
        assertEquals(listOf(game.key), RunningGames.mayRunNow(ctx).map { it.game?.key })
        standIn(ctx, Handheld.State.Off); assertTrue(RunningGames.mayRunNow(ctx).isEmpty())
        assertNull(archive()); assertFalse(game.file.exists())
    }

    /** A look that takes long: the popup is there at once, and B closes it, before and after Delete is held. */
    @Test(timeout = 60_000) fun aSlowLookIsSeenAndCanBeLeft() {
        fun slow(then: () -> Unit) {
            val gate = java.util.concurrent.CountDownLatch(1); val seen = java.util.concurrent.CountDownLatch(1)
            Processes.forget(); Processes.ask = { gate.await(10, java.util.concurrent.TimeUnit.SECONDS); seen.countDown(); none }
            try { then() } finally { gate.countDown() }
            until("the look is over") { seen.count == 0L }
            repeat(30) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
            Processes.ask = { runs }
            assertNull(DeleteGame.request); assertFalse(DeleteGame.busy); assertNull(Confirm.request); assertNull(Toasts.message); assertTrue(game.file.exists())
        }
        slow { DeleteGame.ask(ctx, game); assertNotNull("nothing to see", DeleteGame.request); assertNull(DeleteGame.request!!.files); DeleteGame.close(); assertNull(DeleteGame.request) }
        sees(none); DeleteGame.ask(ctx, game); until("the popup") { DeleteGame.request?.files?.ok == true }
        slow { DeleteGame.run(ctx); assertTrue(DeleteGame.looking); DeleteGame.close(); assertNull("B doesn't close it", DeleteGame.request) }
    }

    /** Delete in the game's own menu, which goes by nothing old either. */
    @Test(timeout = 60_000) fun theGameMenuStaysOut() {
        val stays = Tx.s(R.string.archive_stays_open, "Made Up")
        fails(); DeleteGame.ask(ctx, game); until("an answer") { Toasts.message != null }
        assertEquals(stays, Toasts.message); assertNull(DeleteGame.request); assertNull(Confirm.request)
        // Listed, but ended since: the popup, and no question whether to close it.
        sees(open); runs = none; Processes.forget(); DeleteGame.ask(ctx, game); until("the popup") { DeleteGame.request?.files?.ok == true }; assertNull(Confirm.request)
        // Opened while the popup was there, and then nothing can be seen.
        later(1_000); RunningGames.onStarted(ctx, retro); fails(); Toasts.message = null
        DeleteGame.run(ctx); until("an answer") { Toasts.message != null }
        assertEquals(stays, Toasts.message); assertTrue(game.file.exists())
        // Not listed yet, but open: seen under the popup, which makes way for the offer to close it.
        sees(none); runs = open; Processes.forget(); DeleteGame.ask(ctx, game); until("the offer") { Confirm.request != null }; assertNull(DeleteGame.request); Confirm.request = null
        // Seen to have ended, it goes.
        sees(none); DeleteGame.ask(ctx, game); until("the popup") { DeleteGame.request?.files?.ok == true }
        DeleteGame.run(ctx); until("it is gone") { !game.file.exists() && !DeleteGame.busy }
    }

    private fun archive(): Stays? { var over = false; var why: Stays? = null; Archiving.own(ctx, game) { why = it; over = true }; until("the archiving") { over }; return why }
    @Test(timeout = 60_000) fun archivingStaysOut() {
        fails(); assertEquals(Stays.Open, archive()); assertEquals("made up", game.file.readText())
        assertTrue(ArchiveStore.data.games.isEmpty())
        // Asked for from the menu: said at once.
        ArchiveGame.ask(ctx, game); assertFalse(ArchiveGame.open); assertEquals(ArchiveGame.say(Stays.Open, "Made Up"), Toasts.message)
        // Seen to have ended, it goes.
        sees(none); assertNull(archive()); assertFalse(game.file.exists())
    }

    /** Its folder, the file itself, and something beside it. */
    @Test(timeout = 60_000) fun theStoragePageStaysOut() {
        fails()
        for (e in listOf(entry(game.file.parentFile!!), entry(game.file, game), entry(game.file))) {
            Toasts.message = null; StoragePage.askDelete(ctx, e)
            until("an answer") { Toasts.message != null || Confirm.request != null || DeleteGame.request != null }
            assertEquals(running, Toasts.message); assertNull(Confirm.request); assertNull(DeleteGame.request)
        }
        assertTrue(game.file.exists())
    }

    @Test(timeout = 60_000) fun theStoragePageLooksOnceMoreBeforeItDeletes() {
        sees(none); StoragePage.askDelete(ctx, entry(game.file.parentFile!!)); until("the question") { Confirm.request != null }
        // Opened while the question was there, and then nothing can be seen.
        later(1_000); RunningGames.onStarted(ctx, retro); fails()
        Confirm.request!!.action(); until("an answer") { Toasts.message != null }
        assertEquals(running, Toasts.message); assertTrue(game.file.exists())
        // Seen to have ended, it goes.
        sees(none); Toasts.message = null; Confirm.request!!.action(); until("an answer") { Toasts.message != null }
        assertFalse(game.file.exists())
    }

    /** Seen to be open, the game's own popup still offers to close it. */
    @Test(timeout = 60_000) fun seenOpenItCanBeClosed() {
        StoragePage.askDelete(ctx, entry(game.file, game)); until("the question") { Confirm.request != null }
        assertNotNull(Confirm.request); assertNull(DeleteGame.request); assertTrue(game.file.exists())
    }
}
