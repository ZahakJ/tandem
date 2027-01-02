package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What the art chooser says of each source, and what it finds on the device itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceWordsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val fresh = ScrapeSettings()
    private fun heard(found: Gallery, cfg: ScrapeSettings = fresh, system: String = "switch", lb: Boolean = false, kind: MediaKind = MediaKind.Box) =
        SourceWords.of(cfg, kind, listOf(system), found, lb).associate { it.source to it.heard }

    private val nothing = Gallery(emptyMap(), emptyList())

    /** A Switch game on a fresh device: LaunchBox alone needs no account, and it is a download away. */
    @Test(timeout = 20_000) fun freshSwitch() {
        val h = heard(nothing)
        assertEquals(Heard.NeedsDownload, h[ScrapeSource.LaunchBox])
        assertEquals(Heard.OtherSystems, h[ScrapeSource.Libretro])
        for (s in listOf(ScrapeSource.SteamGridDb, ScrapeSource.Igdb, ScrapeSource.ScreenScraper)) assertEquals(s.label, Heard.NeedsAccount, h[s])
        assertTrue("it has no pictures at all", ScrapeSource.Hltb !in h)
    }

    @Test(timeout = 20_000) fun whatCameOfIt() {
        val one = Gallery(mapOf(MediaKind.Box to listOf(Candidate(MediaKind.Box, "LaunchBox", "a", "a"))), emptyList(), trouble = mapOf(ScrapeSource.Libretro to ""))
        assertEquals(Heard.Found, heard(one, lb = true, system = "snes")[ScrapeSource.LaunchBox])
        assertEquals("of another kind", Heard.Nothing, heard(one, lb = true, system = "snes", kind = MediaKind.Hero)[ScrapeSource.LaunchBox])
        assertEquals(Heard.Failed, heard(one, lb = true, system = "snes")[ScrapeSource.Libretro])
        assertEquals(Heard.Nothing, heard(nothing, lb = true, system = "snes")[ScrapeSource.Libretro])
        assertEquals(Heard.NotAsked, heard(Gallery(emptyMap(), emptyList(), unasked = true, offline = true), lb = true, system = "snes")[ScrapeSource.Libretro])
        assertEquals(Heard.Off, heard(nothing, fresh.copy(off = setOf(ScrapeSource.Libretro)), "snes")[ScrapeSource.Libretro])
        assertEquals("what was found comes first", ScrapeSource.LaunchBox, SourceWords.of(fresh, MediaKind.Box, listOf("snes"), one, true).first().source)
    }

    /** A refusal and a used-up limit are told from no answer, and a search that stayed here offers no download. */
    @Test(timeout = 20_000) fun whatToDoAboutIt() {
        val s = ScrapeSource.SteamGridDb
        val cfg = fresh.copy(sgdbKey = "a")
        val no = nothing.copy(trouble = mapOf(s to "why"))
        assertEquals(Heard.Failed, heard(no, cfg)[s])
        assertEquals(Heard.Refused, heard(no.copy(refused = setOf(s)), cfg)[s])
        assertEquals(Heard.Spent, heard(no.copy(limits = mapOf(s to 9L)), cfg)[s])
        assertEquals(Heard.NotAsked, heard(nothing.copy(unasked = true))[ScrapeSource.LaunchBox])
    }

    private val game = io.github.zahakj.tandem.Game(io.github.zahakj.tandem.Platform("snes", "SNES", "SNES", listOf("snes"), setOf("sfc"), emptySet(), listOf("snes"), emptyList()), File("/r/snes/A.sfc"), "A", null)
    private fun pics(s: ScrapeSource, vararg n: String, kind: MediaKind = MediaKind.Box) = kind to n.map { Candidate(kind, s.label, it, it) }
    private fun urls(g: Gallery, kind: MediaKind = MediaKind.Box) = g.byKind[kind].orEmpty().map { it.url }.toSet()

    /** A source that only fails now keeps what it had found, and its row says what went wrong. */
    @Test(timeout = 20_000) fun aFailureTakesNothing() {
        val a = ScrapeSource.SteamGridDb; val b = ScrapeSource.Igdb
        val cfg = fresh.copy(sgdbKey = "a", igdbClientId = "a", igdbSecret = "a")
        val old = Gallery(mapOf(MediaKind.Box to pics(a, "a1", "a2").second + pics(b, "b1").second), emptyList())
        val fails = nothing.copy(notes = listOf("why"), trouble = mapOf(a to "why"))
        // That one alone.
        val one = Scraper.joined(game, old, a, fails)
        assertEquals(setOf("a1", "a2", "b1"), urls(one))
        heard(one, cfg, "snes").let { assertEquals(Heard.Failed, it[a]); assertEquals(Heard.Found, it[b]) }
        assertEquals("still, when another is asked", Heard.Failed, heard(Scraper.joined(game, one, b, Gallery(mapOf(pics(b, "b2")), emptyList())), cfg, "snes")[a])
        // It answers again: what it says now is all there is of it.
        val back = Scraper.joined(game, one, a, Gallery(mapOf(pics(a, "a3")), emptyList()))
        assertEquals(setOf("a3", "b1"), urls(back)); assertEquals(Heard.Found, heard(back, cfg, "snes")[a]); assertTrue(back.notes.isEmpty())
        assertEquals("an answer without pictures is an answer", setOf("b1"), urls(Scraper.joined(game, one, a, nothing)))
        // All of them, after a changed login.
        val all = Scraper.joined(game, old, null, Gallery(mapOf(pics(b, "b2")), listOf("why"), trouble = mapOf(a to "why"), refused = setOf(a)))
        assertEquals(setOf("a1", "a2", "b2"), urls(all))
        heard(all, cfg, "snes").let { assertEquals(Heard.Refused, it[a]); assertEquals(Heard.Found, it[b]) }
        assertEquals("one that is not asked any more goes", setOf("a1", "a2"), urls(Scraper.joined(game, old, null, fails)))
    }

    /** Gone offline meanwhile: every picture stays, and nobody is said to have been asked. One that answers in part keeps the other kinds. */
    @Test(timeout = 20_000) fun offlineAndInPart() {
        val a = ScrapeSource.Libretro
        val old = Gallery(mapOf(pics(a, "box"), pics(a, "hero", kind = MediaKind.Hero)), emptyList())
        for (s in listOf(a, null)) {
            val off = Scraper.joined(game, old, s, nothing.copy(unasked = true, offline = true))
            assertEquals(setOf("box"), urls(off)); assertTrue(off.offline)
            assertEquals(Heard.NotAsked, heard(off, system = "snes")[a])
            val part = Scraper.joined(game, old, s, Gallery(mapOf(pics(a, "box2")), emptyList(), trouble = mapOf(a to "")))
            assertEquals(setOf("box2"), urls(part)); assertEquals(setOf("hero"), urls(part, MediaKind.Hero))
            assertEquals(Heard.Found, heard(part, system = "snes")[a]); assertEquals(Heard.Failed, heard(part, system = "snes", kind = MediaKind.Hero)[a])
        }
    }

    /** A limit holds for the account it was said to, until it is over. */
    @Test(timeout = 20_000) fun limits() {
        val s = ScrapeSource.ScreenScraper
        SourceLimits.reached(s, listOf("a"), 100, "used up")
        assertEquals("used up", SourceLimits.of(s, listOf("a"), 99)?.why)
        assertEquals(null, SourceLimits.of(s, listOf("a"), 100))
        assertEquals(null, SourceLimits.of(s, listOf("b"), 99))
        SourceLimits.clear()
    }

    /** A source's words go into "%1$s. Nothing found…", so they bring no full stop of their own, in any language. */
    @Test(timeout = 20_000) fun oneFullStop() {
        val said = Regex("<string name=\"(scrape_(?:iidb_(?:denied|limited|unavailable)|down_\\w+|note_\\w+_short))\">([^<]*)</string>")
        val files = File("src/main/res").listFiles { f -> f.name.startsWith("values") }!!.map { File(it, "strings_scrape.xml") }.filter { it.isFile }
        assertEquals(7, files.size)
        for (f in files) {
            val all = said.findAll(f.readText()).toList()
            assertTrue("${f.parentFile!!.name}: ${all.size}", all.size >= 15)
            for (m in all) assertTrue("${f.parentFile!!.name} ${m.groupValues[1]}", m.groupValues[2].trim().last() !in ".。")
        }
    }

    /** The same game's pictures under another system and another spelling, without its own and a hidden game's. */
    @Test(timeout = 20_000) fun onTheDevice() {
        fun pic(path: String) = File(tmp.root, path).apply { parentFile!!.mkdirs(); writeText("x") }
        val pc = pic("windows/covers/Star Drift- Deep (USA).png")
        val own = pic("switch/icon/Star Drift Deep.png")
        pic("windows/covers/Star Drift 2.png"); pic("windows/hero/Star Drift Deep.jpg"); pic("windows/covers/Star Drift Deep.txt")
        fun found(hidden: Set<String> = emptySet()) = NearArt.among(listOf(tmp.root), listOf("Star Drift: Deep"), MediaKind.Box, setOf(own.path), hidden)
        assertEquals(listOf(pc.path), found().map { it.file.path })
        assertEquals("windows", found().single().system)
        assertTrue(found(setOf(NearArt.plain("Star Drift Deep"))).isEmpty())
    }
}
