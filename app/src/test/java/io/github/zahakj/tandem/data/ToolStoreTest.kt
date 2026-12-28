package io.github.zahakj.tandem.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File

/** The tools' layouts (ToolStore.kt): the draft, and tools.json in and out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ToolStoreTest {
    private val plan = ToolPlans.PlayNext
    private fun of(text: String, share: Boolean = false) = ToolsJson.decode(text, share)!!

    @After fun end() { ToolsStore.discard(); Draft.end(); ToolsStore.update { ToolsState() } }

    @Test fun nothingChosenIsTheDefaultOfEverything() {
        val look = ToolsState().of(plan)
        assertEquals("tandem/windows", look.layout(plan))
        assertEquals(listOf("evening", "on", "all"), plan.choices.map { look.value(plan, it.id) })
    }

    @Test fun whatIsSavedComesBack() {
        val s = ToolsState().with(plan, ToolLook().withLayout(plan, ToolPlans.LIST).withValue(plan, ToolPlans.REASONS, "off").withValue(plan, ToolPlans.FROM, "fresh"))
        val text = ToolsJson.encode(s)
        assertEquals(s, of(text).state)
        assertTrue(text, text.contains("\"reasons\": false"))
        assertEquals("back at the default is as if never chosen", ToolsState(), s.with(plan, s.of(plan).withLayout(plan, ToolPlans.WINDOWS).withValue(plan, "reasons", "on").withValue(plan, "from", "all")))
    }

    @Test fun aNameFromANewerTandemShowsAsTheDefaultAndIsKept() {
        val s = of("""{"format":"tandem-tools","version":2,"playNext":{"layout":"tandem/spiral","reasons":false,"depth":"deep"},"diary":{"layout":"tandem/days"}}""").state
        assertEquals(ToolPlans.WINDOWS, s.of(plan).layout(plan))
        assertEquals("off", s.of(plan).value(plan, "reasons"))
        val again = ToolsJson.encode(s)
        assertTrue(again, again.contains("tandem/spiral") && again.contains("tandem/days") && again.contains("depth"))
    }

    @Test fun nothingUnreadableBreaksIt() {
        for (t in listOf("", "[]", "{", "null", """{"format":"other"}""")) assertNull(t, ToolsJson.decode(t))
        val s = of("""{"format":"tandem-tools","playNext":{"layout":7,"lengths":null,"reasons":"maybe","from":["all"]},"x y":{"layout":"a"},"stats":3}""").state
        assertEquals(ToolPlans.WINDOWS, s.of(plan).layout(plan))
        assertEquals("on", s.of(plan).value(plan, "reasons"))
    }

    // ------------------------------------------------------------------------------------------- the draft

    @Test fun theDraftIsKeptOrDropped() {
        ToolsStore.begin()
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.ONE) }
        assertTrue(ToolsStore.dirty)
        assertEquals(ToolsState(), ToolsStore.saved)
        ToolsStore.putBack()
        assertFalse(ToolsStore.dirty)
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.LIST) }
        ToolsStore.discard()
        assertEquals(ToolPlans.WINDOWS, ToolsStore.of(plan).layout(plan))
        ToolsStore.begin()
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.LIST) }
        ToolsStore.save()
        assertEquals(ToolPlans.LIST, ToolsStore.saved.of(plan).layout(plan))
        assertFalse(ToolsStore.dirty)
    }

    @Test fun aBackupHasWhatIsSavedNotWhatIsTried() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        fun inBackup() = of(Backups.capture(ctx).getValue(ToolsStore.FILE)()!!).state.of(plan).layout(plan)
        Backups.capture(ctx)
        ToolsStore.begin()
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.LIST) }
        assertEquals(ToolPlans.WINDOWS, inBackup())
        ToolsStore.save()
        assertEquals(ToolPlans.LIST, inBackup())
        Draft.begin()
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.ONE) }
        assertEquals("in Make it yours too", ToolPlans.LIST, inBackup())
        Draft.discard()
    }

    @Test fun aBrokenFileIsKept() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // As at a fresh start: the tests before had a folder of their own.
        ToolsStore.javaClass.getDeclaredField("dir").apply { isAccessible = true; set(ToolsStore, null) }
        ToolsStore.init(ctx)
        val dir = ctx.filesDir
        fun copies() = dir.listFiles().orEmpty().filter { it.name.startsWith(ToolsStore.FILE + ".broken-") }
        for ((text, layout) in listOf("not json" to ToolPlans.WINDOWS, """{"format":"other","a":1}""" to ToolPlans.WINDOWS, """{"format":"tandem-tools","playNext":{"layout":"tandem/list"},"cut""" to ToolPlans.LIST)) {
            copies().forEach { it.delete() }
            File(dir, ToolsStore.FILE).writeText(text)
            ToolsStore.reload()
            assertEquals(text, layout, ToolsStore.of(plan).layout(plan))
            assertEquals(text, copies().single().readText())
        }
        copies().forEach { it.delete() }
        File(dir, ToolsStore.FILE).writeText(ToolsJson.encode(ToolsState().with(plan, ToolLook().withLayout(plan, ToolPlans.ONE))))
        ToolsStore.reload()
        assertEquals(ToolPlans.ONE, ToolsStore.of(plan).layout(plan))
        assertTrue(copies().isEmpty())
        File(dir, ToolsStore.FILE).delete()
    }

    @Test fun makeItYoursHasItInItsOwnDraft() {
        Draft.begin()
        assertFalse(Draft.dirty)
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.ONE) }
        assertTrue(Draft.dirty)
        Draft.discard()
        assertEquals(ToolsState(), ToolsStore.state)
        ToolsStore.update(plan) { it.withLayout(plan, ToolPlans.ONE) }
        Draft.commit()
        assertFalse(Draft.dirty)
        assertEquals(ToolPlans.ONE, ToolsStore.of(plan).layout(plan))
    }

    @Test fun theJournalKeepsItsWeekToItself() {
        val plan = ToolPlans.Journal
        assertNull(ToolPlans.weekStart(ToolsState()))
        assertEquals(ToolPlans.MONTH, ToolLook("someone/else").layout(plan))
        val s = ToolsState().with(plan, ToolLook().withValue(plan, ToolPlans.WEEK, "sunday").withValue(plan, ToolPlans.NOTE_MARKS, ToolChoice.OFF).withLayout(plan, ToolPlans.PLAYED))
        assertEquals(java.time.DayOfWeek.SUNDAY, ToolPlans.weekStart(s))
        for (p in ToolPlans.all) if (p.choice(ToolPlans.WEEK) != null) assertEquals("sunday", s.of(p).value(p, ToolPlans.WEEK))
        assertEquals("written and read back", s, ToolsJson.decode(ToolsJson.encode(s))!!.state)
        assertTrue(ToolsJson.encode(s).contains("\"noteMarks\": false"))
        val shared = ToolsJson.decode(ToolsJson.encode(s, share = true), share = true)!!.state
        assertEquals(ToolPlans.PLAYED, shared.of(plan).layout(plan))
        assertEquals(ToolChoice.OFF, shared.of(plan).value(plan, ToolPlans.NOTE_MARKS))
        assertNull("the week does not travel", ToolPlans.weekStart(shared))
    }

    @Test fun theWeekIsOneChoiceAndStaysHere() {
        val plan = ToolPlans.Stats
        assertNull(ToolPlans.weekStart(ToolsState()))
        val s = ToolsState().with(plan, ToolLook().withValue(plan, ToolPlans.WEEK, "sunday").withLayout(plan, ToolPlans.HILLS))
        assertEquals(java.time.DayOfWeek.SUNDAY, ToolPlans.weekStart(s))
        for (p in ToolPlans.all) if (p.choice(ToolPlans.WEEK) != null) assertEquals("sunday", s.of(p).value(p, ToolPlans.WEEK))
        val shared = ToolsJson.decode(ToolsJson.encode(s, share = true), share = true)!!.state
        assertEquals(ToolPlans.HILLS, shared.of(plan).layout(plan))
        assertNull("the week does not travel", ToolPlans.weekStart(shared))
        assertEquals("nor is mine changed by a look", java.time.DayOfWeek.SUNDAY, ToolPlans.weekStart(s.wear(ToolsJson.decode(ToolsJson.encode(ToolsState(), share = true), share = true)!!.state)))
    }
}
