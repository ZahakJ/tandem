package io.github.zahakj.tandem.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Up next's saved list moving to Play next as your list ([PlayNextStore.adopt]), with the files an older Tandem left. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayListMoveTest {
    private val dir: File by lazy { ApplicationProvider.getApplicationContext<Context>().filesDir }
    private fun file(name: String) = File(dir, name)

    /** widgets.json and playnext.json as 0.14 wrote them. */
    private val oldWidgets = """{"widgets":[{"id":"clock-1","type":"clock"}],"homeEnabled":false,"upNext":[{"key":"snes/Kite Racers.sfc","added":300},{"note":"try the demo","added":200},{"key":"gb/Moss Lantern.gb","added":100}]}"""
    private val oldPlayNext = """{"notNow":{"snes/Ember Road.sfc":99999999999999},"view":"three"}"""
    private val list = listOf(UpNextEntry("snes/Kite Racers.sfc", null, 300), UpNextEntry(null, "try the demo", 200), UpNextEntry("gb/Moss Lantern.gb", null, 100))

    /** The stores as at a fresh start over the files there are. */
    private fun start() {
        for (s in listOf(WidgetStore, PlayNextStore)) s.javaClass.getDeclaredField("dir").apply { isAccessible = true; set(s, null) }
        io.github.zahakj.tandem.data.Stores.app = null
        PlayNextStore.javaClass.getDeclaredField("waiting").apply { isAccessible = true; set(PlayNextStore, false) }
        PlayNextStore.update { PlayNextState() }
        PlayNextStore.init(ApplicationProvider.getApplicationContext())
    }

    private fun settle() {
        for (s in listOf(WidgetStore, PlayNextStore)) {
            val w = s.javaClass.getDeclaredField("writer").apply { isAccessible = true }.get(s) as java.util.concurrent.ExecutorService
            w.submit {}.get()
        }
    }

    @Before fun clean() { dir.mkdirs(); for (n in listOf("widgets.json", PlayNextStore.FILE, PlayNextStore.OWN, PlayNextStore.KEPT)) file(n).delete() }
    @After fun after() { clean(); start(); settle() }

    /** An entry carried along is a change at every step: none of them may wait until the one before is on the disk. */
    @Test fun aSlowDiskHoldsNoChangeUp() {
        start(); PlayNextStore.updateList { list }; settle()
        val slow = File(dir, PlayNextStore.FILE + ".tmp")
        assertEquals(0, ProcessBuilder("mkfifo", slow.path).start().waitFor()) // written to, it waits until somebody reads
        PlayNextStore.move(0, 1)
        Thread.sleep(300)
        val step = Thread { PlayNextStore.move(1, 2) }.apply { isDaemon = true; start() }
        step.join(3000)
        val waited = step.isAlive
        val drain = Thread { runCatching { while (slow.exists()) slow.inputStream().use { it.readBytes() } } }.apply { isDaemon = true; start() }
        drain.join(5000)
        assertFalse("the second step waited for the first one's file", waited)
        SafeSave.flush(); settle()
        assertEquals(PlayNextStore.list, PlayNextStore.decode(file(PlayNextStore.FILE).readText()).list)
        assertEquals(listOf(list[1], list[2], list[0]), PlayNextStore.list)
    }

    @Test fun theListItsOrderAndTheOldFileSurvive() {
        file("widgets.json").writeText(oldWidgets); file(PlayNextStore.FILE).writeText(oldPlayNext)
        start(); settle()
        assertEquals(list, PlayNextStore.list)
        assertEquals("what was set aside stays so", setOf("snes/Ember Road.sfc"), PlayNextStore.state.notNow.keys)
        assertEquals("the old file, to the letter", oldWidgets, file(PlayNextStore.KEPT).readText())
        assertEquals(list, PlayNextStore.decode(file(PlayNextStore.FILE).readText()).list)
        assertFalse(file("widgets.json").readText().contains("upNext"))
        assertEquals("the widgets are untouched", "clock-1", WidgetStore.widgets.single().id)
        assertFalse(WidgetStore.config.homeEnabled)
        // The next start finds it where it is now.
        start(); settle()
        assertEquals(list, PlayNextStore.list)
    }

    @Test fun aStopHalfwayLosesNothingAndDoublesNothing() {
        // playnext.json was written, the old list not taken out yet; and the list was changed since.
        val now = list.reversed()
        file("widgets.json").writeText(oldWidgets)
        file(PlayNextStore.FILE).writeText(PlayNextStore.encode(PlayNextState(list = now)))
        start(); settle()
        assertEquals(now, PlayNextStore.list)
        assertTrue(WidgetStore.config.upNext.isEmpty())
    }

    @Test fun aListEmptiedStaysEmpty() {
        file("widgets.json").writeText(oldWidgets)
        start(); PlayNextStore.updateList { emptyList() }; settle()
        start(); settle()
        assertTrue(PlayNextStore.list.isEmpty())
    }

    @Test fun anOlderBackupPutBackBringsItsList() {
        start(); PlayNextStore.updateList { listOf(UpNextEntry("a/b", null, 1)) }; settle()
        file("widgets.json").writeText(oldWidgets); file(PlayNextStore.FILE).writeText(oldPlayNext)
        PlayNextStore.reload(); WidgetStore.reload(); PlayNextStore.adopt(); settle()
        assertEquals(list, PlayNextStore.list)
    }

    @Test fun anOlderBackupOfTheGamesAloneLeavesTheListAsItIs() {
        start(); PlayNextStore.updateList { list }; settle()
        file(PlayNextStore.FILE).writeText(oldPlayNext)
        PlayNextStore.reload(); PlayNextStore.adopt(); settle()
        assertEquals(list, PlayNextStore.list)
        start(); settle()
        assertEquals("and it is in the file again", list, PlayNextStore.list)
    }

    @Test fun whatAnOlderTandemAddedComesAfterTheList() {
        file("widgets.json").writeText(oldWidgets)
        start(); PlayNextStore.updateList { l -> l.drop(1) }; settle()
        // The older one again for a while: it found no list, and two were added there. One of the moved ones is there too.
        val added = listOf(UpNextEntry("gba/Paper Comet.gba", null, 900), UpNextEntry(null, "ask for the cable", 800))
        file("widgets.json").writeText("""{"upNext":[{"key":"gba/Paper Comet.gba","added":900},{"note":"ask for the cable","added":800},{"key":"snes/Kite Racers.sfc","added":300}]}""")
        start(); settle()
        assertEquals("what was taken off stays off", list.drop(1) + added, PlayNextStore.list)
        assertEquals("the first old file is the one kept", oldWidgets, file(PlayNextStore.KEPT).readText())
        assertTrue(WidgetStore.config.upNext.isEmpty())
        start(); settle()
        assertEquals("once", list.drop(1) + added, PlayNextStore.list)
    }

    @Test fun anOlderTandemThatWroteOurFileLosesNoList() {
        file("widgets.json").writeText(oldWidgets)
        start(); settle()
        // Changed here before the older one came back: turned round, one taken off, one new.
        val changed = list.reversed().drop(1) + UpNextEntry("gba/Salt Road.gba", null, 700)
        PlayNextStore.updateList { changed }; settle()
        file(PlayNextStore.FILE).writeText(oldPlayNext)
        // There: one more, one that is on the list already, and the one taken off, wanted again.
        file("widgets.json").writeText("""{"upNext":[{"key":"gba/Paper Comet.gba","added":900},{"key":"snes/Kite Racers.sfc","added":950},{"note":"try the demo","added":960},{"key":"gb/Moss Lantern.gb","added":970}]}""")
        start(); settle()
        val after = changed + UpNextEntry("gba/Paper Comet.gba", null, 900) + UpNextEntry("gb/Moss Lantern.gb", null, 970)
        assertEquals(after, PlayNextStore.list)
        start(); settle()
        assertEquals("once", after, PlayNextStore.list)
        assertEquals(setOf("snes/Ember Road.sfc"), PlayNextStore.state.notNow.keys)
    }

    @Test fun aListEmptiedBeforeTheOlderOneStaysEmpty() {
        file("widgets.json").writeText(oldWidgets)
        start(); PlayNextStore.updateList { emptyList() }; settle()
        file(PlayNextStore.FILE).writeText(oldPlayNext)
        start(); settle()
        assertTrue(PlayNextStore.list.isEmpty())
    }

    @Test fun aListWithoutItsSecondCopyGetsOne() {
        file(PlayNextStore.FILE).writeText(PlayNextStore.encode(PlayNextState(list = list)))
        start(); settle()
        assertEquals(list, PlayNextStore.decode(file(PlayNextStore.OWN).readText()).list)
    }

    @Test fun aWriteThatFailsIsTriedAgainInTheBackground() {
        start(); PlayNextStore.updateList { list }; settle()
        val block = file(PlayNextStore.FILE + ".tmp").apply { delete(); mkdirs() }
        PlayNextStore.updateList { it.reversed() }; settle()
        block.delete()
        SafeSave.flush(); settle()
        assertEquals(list.reversed(), PlayNextStore.decode(file(PlayNextStore.FILE).readText()).list)
        // Written: nothing more to do.
        val at = file(PlayNextStore.FILE).apply { setLastModified(1000) }
        SafeSave.flush(); settle()
        assertEquals(1000, at.lastModified())
    }

    @Test fun aWriteThatFailsKeepsTheOldFileAndTheNextOneTries() {
        start(); PlayNextStore.updateList { list }; settle()
        val before = file(PlayNextStore.FILE).readText()
        // Nothing can be written where a folder is.
        val block = file(PlayNextStore.FILE + ".tmp").apply { delete(); mkdirs() }
        var fell: Throwable? = null
        val was = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> fell = e }
        try { PlayNextStore.updateList { it.reversed() }; settle() } finally { Thread.setDefaultUncaughtExceptionHandler(was) }
        assertEquals(null, fell)
        assertEquals(before, file(PlayNextStore.FILE).readText())
        assertEquals("it stands on the screen", list.reversed(), PlayNextStore.list)
        block.delete()
        PlayNextStore.move(0, 1); settle()
        assertEquals(PlayNextStore.list, PlayNextStore.decode(file(PlayNextStore.FILE).readText()).list)
    }

    @Test fun ideasAtOnceComesToThreeWindows() {
        file(PlayNextStore.FILE).writeText(oldPlayNext)
        start(); settle()
        assertEquals(ToolPlans.WINDOWS, ToolsStore.of(ToolPlans.PlayNext).layout(ToolPlans.PlayNext))
        assertTrue("nothing was broken in it", dir.list().orEmpty().none { it.startsWith(PlayNextStore.FILE + ".broken") })
    }

    @Test fun movingClosesUp() {
        start(); PlayNextStore.updateList { list }
        PlayNextStore.move(2, 0)
        assertEquals(listOf(list[2], list[0], list[1]), PlayNextStore.list)
        PlayNextStore.move(0, 9)
        assertEquals(3, PlayNextStore.list.size)
        settle()
    }
}
