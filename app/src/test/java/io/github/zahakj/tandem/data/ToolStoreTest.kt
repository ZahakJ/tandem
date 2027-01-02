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

    /** Up to 0.17 the achievements were "trophies", with three layouts: each leads to the nearest one here. */
    @Test fun theTrophiesOfBeforeAreTheAchievements() {
        val a = ToolPlans.Achievements
        fun old(what: String) = of("""{"format":"tandem-tools","version":2,"trophies":{$what}}""").state.of(a)
        assertEquals(ToolLook(values = mapOf(ToolPlans.SORT_BY to "nearest")), old(""""layout":"tandem/closest"""")) // tx-ok: ids
        val newest = old(""""layout":"tandem/latest","shelvesBy":"earned"""")
        assertEquals(ToolPlans.LATEST to "earned", newest.layout(a) to newest.value(a, ToolPlans.SORT_BY))
        assertEquals(ToolLook(), old(""""layout":"tandem/cabinet""""))
        val kept = old(""""layout":"tandem/cabinet","shelvesBy":"earned","goals":true,"secrets":true,"source":"steam"""")
        assertEquals(listOf("earned", "on", "steam"), listOf(ToolPlans.SORT_BY, ToolPlans.SECRETS, ToolPlans.SOURCE).map { kept.value(a, it) })
        val both = of("""{"format":"tandem-tools","trophies":{"shelvesBy":"earned"},"achievements":{"sortBy":"latest"}}""").state
        assertEquals("what is chosen since wins", "latest", both.of(a).value(a, ToolPlans.SORT_BY))
        val again = ToolsJson.encode(ToolsState().with(a, kept))
        assertFalse(again, again.contains("trophies") || again.contains("goals"))
        assertEquals(kept, of(again).state.of(a))
    }

    @Test fun theJournalKeepsItsWeekToItself() {
        val plan = ToolPlans.Journal
        assertNull(ToolPlans.weekStart(ToolsState()))
        val s = ToolsState().with(plan, ToolLook().withValue(plan, ToolPlans.WEEK, "sunday").withValue(plan, ToolPlans.NOTE_MARKS, ToolChoice.OFF).withLayout(plan, ToolPlans.HILLS))
        assertEquals(java.time.DayOfWeek.SUNDAY, ToolPlans.weekStart(s))
        for (p in ToolPlans.all) if (p.choice(ToolPlans.WEEK) != null) assertEquals("sunday", s.of(p).value(p, ToolPlans.WEEK))
        assertEquals("written and read back", s, ToolsJson.decode(ToolsJson.encode(s))!!.state)
        assertTrue(ToolsJson.encode(s).contains("\"noteMarks\": false"))
        val shared = ToolsJson.decode(ToolsJson.encode(s, share = true), share = true)!!.state
        assertEquals(ToolPlans.HILLS, shared.of(plan).layout(plan))
        assertEquals(ToolChoice.OFF, shared.of(plan).value(plan, ToolPlans.NOTE_MARKS))
        assertNull("the week does not travel", ToolPlans.weekStart(shared))
        assertEquals("nor is mine changed by a look", java.time.DayOfWeek.SUNDAY, ToolPlans.weekStart(s.wear(ToolsJson.decode(ToolsJson.encode(ToolsState(), share = true), share = true)!!.state)))
    }

    /** The month for whoever never chose, though the week is first in the menu; the week and the year stay for whoever chose them. */
    @Test fun theJournalOpensOnTheMonth() {
        val j = ToolPlans.Journal
        fun opens(l: ToolLook) = l.value(j, ToolPlans.OPENS)
        assertEquals(listOf("week", "month", "year"), j.choice(ToolPlans.OPENS)!!.values)
        assertEquals("month", opens(ToolLook()))
        for (v in listOf("week", "year")) {
            val s = ToolsState().with(j, ToolLook().withValue(j, ToolPlans.OPENS, v))
            assertEquals("kept in the file", v, opens(of(ToolsJson.encode(s)).state.of(j)))
            assertEquals("and in a shared look", v, opens(ToolsJson.decode(ToolsJson.encode(s, share = true), share = true)!!.state.of(j)))
        }
        assertEquals("the month again leaves nothing to keep", ToolLook(), ToolLook().withValue(j, ToolPlans.OPENS, "week").withValue(j, ToolPlans.OPENS, "month"))
    }

    /** Up to 0.17 Stats was a tool of its own: what was chosen there is the Journal's now, unless the Journal had its own word. */
    @Test fun theStatsOfBeforeAreInTheJournal() {
        val j = ToolPlans.Journal
        fun old(what: String) = of("""{"format":"tandem-tools","version":2,$what}""").state.of(j)
        val was = old(""""journal":{"layout":"tandem/played","dayShows":"all","noteMarks":false},"stats":{"layout":"tandem/hills","opensOn":"year","before":false,"weekStarts":"sunday"}""")
        assertEquals(ToolPlans.HILLS, was.layout(j))
        assertEquals(listOf("year", ToolChoice.OFF, "sunday", ToolPlans.EVERY, ToolChoice.OFF), listOf(ToolPlans.OPENS, ToolPlans.BEFORE, ToolPlans.WEEK, ToolPlans.DAY_SHOWS, ToolPlans.NOTE_MARKS).map { was.value(j, it) })
        assertEquals(ToolPlans.LOG, old(""""journal":{"layout":"tandem/day"},"stats":{"layout":"tandem/hours"}""").layout(j))
        for (gone in listOf(""""stats":{"layout":"tandem/range"}""", """"journal":{"layout":"tandem/day"}""", """"journal":{"layout":"tandem/played"},"stats":{"layout":"tandem/range"}""")) assertEquals(gone, ToolLook(), old(gone))
        assertEquals("a shared look that names the month opens on it", "month", old(""""journal":{"layout":"tandem/month"}""").value(j, ToolPlans.OPENS))
        assertEquals("unless Stats said what to open on", "year", old(""""journal":{"layout":"tandem/month"},"stats":{"opensOn":"year"}""").value(j, ToolPlans.OPENS))
        val shared = ToolsJson.decode("""{"format":"tandem-tools","version":1,"journal":{"layout":"tandem/month","dayShows":"main","noteMarks":true},"stats":{"layout":"tandem/range","opensOn":"week","before":true}}""", share = true)!!.state
        assertEquals("a look shared by 0.17 says every choice: its week was nobody's", ToolLook(), shared.of(j))
        assertEquals("and worn it leaves the month", "month", ToolsState().wear(shared).of(j).value(j, ToolPlans.OPENS))
        assertEquals("one chosen since stands", ToolPlans.LOG, old(""""journal":{"layout":"tandem/hours"},"stats":{"layout":"tandem/hills"}""").layout(j))
        val all = of("""{"format":"tandem-tools","version":2,"journal":{"layout":"tandem/hours","opensOn":"year","weekStarts":"sunday","before":false,"dayShows":"all","noteMarks":false},"achievements":{"layout":"tandem/wall"}}""").state
        assertEquals("every other choice of who had the hours stays", ToolLook(ToolPlans.LOG, mapOf(ToolPlans.OPENS to "year", ToolPlans.WEEK to "sunday", ToolPlans.BEFORE to ToolChoice.OFF, ToolPlans.DAY_SHOWS to ToolPlans.EVERY, ToolPlans.NOTE_MARKS to ToolChoice.OFF)), all.of(j))
        assertEquals("and so do the other tools", "tandem/wall", all.of(ToolPlans.Achievements).layout(ToolPlans.Achievements))
        for (share in listOf(false, true)) {
            val hours = ToolsJson.decode("""{"format":"tandem-tools","version":1,"journal":{"layout":"tandem/hours","opensOn":"week"}}""", share)!!
            assertEquals("the hours of 0.18 are the log now", listOf(ToolPlans.LOG, "week"), hours.state.of(j).let { listOf(it.layout(j), it.value(j, ToolPlans.OPENS)) })
            assertTrue("and nothing is said to be left out", hours.leftOut.isEmpty())
        }
        assertEquals("the Journal's own week wins", "monday", old(""""journal":{"weekStarts":"monday"},"stats":{"weekStarts":"sunday"}""").value(j, ToolPlans.WEEK))
        assertEquals("a second time changes nothing", was, of(ToolsJson.encode(ToolsState().with(j, was))).state.of(j))
    }
}
