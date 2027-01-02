package io.github.zahakj.tandem

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Which emulator is suggested for what (EmulatorPicks.kt, assets/emulators.json). */
class EmulatorPicksTest {
    private val asset = File("src/main/assets/emulators.json").readText()
    private val picks = EmulatorPicks.parse(asset)
    private val platforms = Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject.getValue("platforms").jsonArray.map { it.jsonObject }
    private val strong = Handheld(34, 16, snapdragon = true, twoScreens = true)
    private val one = strong.copy(twoScreens = false)

    private fun JsonObject.text(k: String) = this[k]?.jsonPrimitive?.content.orEmpty()
    private fun players(id: String) = platforms.first { it.text("id") == id }.getValue("players").jsonArray.map { it.jsonObject }
    private fun sys(id: String, ready: Boolean = false) = PickSystem(id, ready, players(id).any { "core" in it })
    private fun ids(p: PickPlan) = p.gets.map { it.app.id to it.systems }

    @Test fun oneEmulatorForManySystemsIsOneEntry() {
        val p = picks.plan(listOf("snes", "n3ds", "gba", "wii", "gc", "genesis").map { sys(it) }, strong)
        assertEquals(listOf("retroarch" to listOf("snes", "gba", "genesis"), "azahar" to listOf("n3ds"), "dolphin" to listOf("wii", "gc")), ids(p))
    }

    @Test fun whatPlaysAlreadyIsReadyAndWhatHasNothingGoodIsSaid() {
        val p = picks.plan(listOf(sys("snes", ready = true), sys("xbox"), sys("psp")), strong)
        assertEquals(listOf("snes"), p.ready); assertEquals(listOf("xbox"), p.none); assertTrue(picks.plan(listOf(sys("ports")), strong).none.isEmpty()); assertEquals(listOf("ppsspp" to listOf("psp")), ids(p))
    }

    @Test fun aChoiceMovesTheSystemToTheOtherEmulator() {
        val all = listOf(sys("snes"), sys("nds"))
        assertEquals(listOf("retroarch", "watermelon"), ids(picks.plan(all, strong)).map { it.first })
        assertEquals(listOf("retroarch" to listOf("snes"), "melonds" to listOf("nds")), ids(picks.plan(all, strong, mapOf("nds" to "melonds"))))
        // One that isn't for the system is no choice.
        assertEquals(listOf("retroarch", "watermelon"), ids(picks.plan(all, strong, mapOf("nds" to "azahar"))).map { it.first })
    }

    @Test fun oneMadeForTwoScreensLeadsOnlyThere() {
        assertEquals(listOf("watermelon", "melonds"), picks.options(sys("nds"), strong).map { it.id })
        assertEquals(listOf("melonds", "watermelon"), picks.options(sys("nds"), one).map { it.id })
    }

    @Test fun whatTheHandheldCannotRunIsLeftOutOrSaid() {
        val p = picks.app("peanuts")!!
        assertEquals(Fit.Good, picks.fit(p, strong))
        assertEquals(Fit.Slow, picks.fit(p, strong.copy(ram = 8)))
        assertEquals(Fit.Heavy, picks.fit(p, strong.copy(ram = 4)))
        assertEquals(Fit.Heavy, picks.fit(p, strong.copy(snapdragon = false)))
        assertEquals(Fit.No, picks.fit(p, strong.copy(sdk = 32)))
        assertEquals(listOf("eden"), picks.options(sys("switch"), strong.copy(sdk = 32)).map { it.id })
    }

    /** Eden's maker has a file for recent chips and another for the rest: each handheld is offered the one for it. */
    @Test fun theFileForTheChip() {
        assertEquals(listOf("edenduo", "eden", "peanuts"), picks.options(sys("switch"), strong).map { it.id })
        assertEquals(listOf("edenduo", "edenlegacy", "peanuts"), picks.options(sys("switch"), strong.copy(recent = false)).map { it.id })
        for (m in listOf("SM8350", "SM8550", "SG8275P", "SM8750", "QCS8550", "CQ8725S")) assertTrue(m, Handheld.recent(m))
        for (m in listOf("SM8250", "SM8150", "SDM845", "SM7325", "SM6115", "T820", "MT6893", "")) assertEquals(m, false, Handheld.recent(m))
    }

    /** Eden Duo leads on two screens and Eden on one, for a player with nothing installed. */
    @Test fun switchBeginsWithEden() {
        assertEquals("edenduo", picks.plan(listOf(sys("switch")), strong).gets.single().app.id)
        assertEquals(listOf("eden", "peanuts", "edenduo"), picks.options(sys("switch"), one).map { it.id })
        assertEquals("Eden", PlayerChoices.label(picks.suggested(sys("switch"), one, specs("switch"))!!).substringBefore(" · "))
    }

    /** Whoever has one, or has chosen one, sees no change by the new order. */
    @Test fun switchStaysAsItIsForWhoeverHasOne() {
        assertEquals(listOf("peanuts", "edenduo", "eden"), picks.options(sys("switch", ready = true), strong).map { it.id })
        val p = picks.plan(listOf(sys("switch", ready = true)), strong)
        assertEquals(listOf("switch"), p.ready); assertTrue(p.gets.isEmpty())
        assertEquals("peanuts", picks.plan(listOf(sys("switch")), strong, mapOf("switch" to "peanuts")).gets.single().app.id)
    }

    @Test fun noneIsAChoice() {
        val p = picks.plan(listOf(sys("snes"), sys("psp")), strong, mapOf("psp" to EmulatorPicks.NONE))
        assertEquals(listOf("retroarch"), ids(p).map { it.first }); assertTrue(p.none.isEmpty())
    }

    @Test fun memoryIsCountedAsItIsSold() {
        assertEquals(8, Handheld.gb(7_576_264L * 1024)); assertEquals(16, Handheld.gb(15_900_000_000)); assertEquals(4, Handheld.gb(3_800_000_000)); assertEquals(12, Handheld.gb(11_600_000_000))
    }

    /** Every suggestion can start a game from Tandem: platforms.json has the same package for each system it is named for. */
    @Test fun everySuggestionIsAPlayerOfItsSystem() {
        val systems = Json.parseToJsonElement(asset).jsonObject.getValue("systems").jsonObject
        for ((id, named) in systems) for (n in named.jsonArray) {
            val app = picks.app(n.jsonPrimitive.content) ?: error("$id names an unknown emulator")
            assertTrue("$id: ${app.name}", players(id).any { p -> if (app.id == EmulatorPicks.RETROARCH) "core" in p else p.text("component").substringBefore('/') == app.pkg })
        }
        for (id in picks.popular) assertTrue(id, picks.options(sys(id), strong).isNotEmpty())
    }

    /** [id]'s players as its page lists them with nothing installed. */
    private fun specs(id: String) = PlayerChoices.oneEdenDuo(players(id).map { p ->
        LaunchSpec(
            p.text("name"), if ("core" in p) "${p.text("package").ifEmpty { Platforms.RETROARCH }}/${Platforms.RETROARCH_ACTIVITY}" else p.text("component"),
            p.text("action"), if ("core" in p) "extra-path:ROM" else p.text("game"), emptyMap(), p["data"]?.jsonPrimitive?.content, title = p["title"]?.jsonPrimitive?.content,
        )
    }) { false }

    /** Whether the player gets the game: its file, or something of it filled in ("{file…}", "{tags…}"). Peanuts Native is started by Tandem's own code for it (PeanutsNative.kt). */
    private fun handed(id: String, name: String) = players(id).any { p ->
        p.text("name") == name && ("core" in p || PeanutsNative.isPeanuts(p.text("component").substringBefore('/')) || p.text("game").let { it.isNotEmpty() && it != "none" } || listOf("data", "extras").any { k -> p[k]?.let { "{file" in "$it" || "{tags" in "$it" || "{inject" in "$it" } == true })
    }

    /** What the setup suggests for a system is the first emulator on that system's page, by the same name, and one that is handed the game: on any handheld. */
    @Test fun theSuggestedOneLeadsItsSystemsPage() {
        val handhelds = listOf(26, 29, 33, 36).flatMap { sdk -> listOf(3, 6, 16).flatMap { ram -> listOf(true, false).flatMap { q -> listOf(true, false).map { two -> Handheld(sdk, ram, q, two) } } } }
        var seen = 0
        for (id in platforms.map { it.text("id") }) for (h in handhelds) {
            val all = specs(id)
            val from = picks.options(sys(id), h)
            for (a in from) {
                val p = a.playerIn(all) ?: error("$id: ${a.name} can't be started")
                assertEquals(id, a.name, PlayerChoices.label(p).substringBefore(" · "))
                assertTrue("$id: ${a.name} is handed no game", p.component.substringAfter('/', "").isNotEmpty() && handed(id, p.name))
            }
            val first = from.firstOrNull() ?: continue
            val s = picks.suggested(sys(id), h, all)
            if (picks.fit(first, h) == Fit.Heavy) { assertEquals(id, null, s); continue }
            assertEquals(id, first.pkg, s!!.packageName)
            assertTrue(id, PlayerChoices.onPage(all, s) { it !== s }.first() === s)
            seen++
        }
        assertTrue(seen > 1000)
    }

    /** Only official places, each over https, and a file Tandem fetches itself always has the certificate it must be signed with. */
    @Test fun aFileIsOnlyFetchedWithItsCertificateKnown() {
        assertEquals(picks.apps.size, picks.apps.map { it.pkg }.toSet().size)
        for (a in picks.apps) {
            assertEquals(a.name, 1, listOfNotNull(a.from.github, a.from.gitlab, a.from.libretro, a.from.forge, a.from.site).size)
            assertTrue(a.name, a.certs.isNotEmpty() && a.certs.all { it.matches(Regex("[0-9a-f]{64}")) })
            val f = EmulatorFiles.checked(a.from, strong)!!
            assertTrue(a.name, f.size > 0 && EmulatorFiles.trusted(f.url) && EmulatorFiles.questions(a.from).all(EmulatorFiles::trusted) && EmulatorFiles.site(a.from) != null)
            // A release that is always the newest build has no lasting checksum.
            if (a.from.tag == null && a.from.libretro == null) assertTrue(a.name, f.sha256!!.matches(Regex("[0-9a-f]{64}")))
            (a.from.github ?: a.from.gitlab)?.let { assertTrue(a.name, a.from.assets.isNotEmpty() && it.matches(Regex("[\\w.-]+/[\\w.-]+"))) }
            a.page?.let { assertTrue(it, it.startsWith("https://")) }
        }
    }

    /** Only a web address the person wrote is ever opened for an emulator: not one of Tandem's own list, and nothing but the web. */
    @Test fun onlyThePersonsOwnAddressIsOpened() {
        val s = LaunchSpec("Mine", "made.up.mine/.Main", null, "data", emptyMap(), store = "https://example.org/mine")
        assertEquals(null, s.ownPlace)
        assertEquals("https://example.org/mine", s.copy(storeIsTheirs = true).ownPlace)
        for (no in listOf(null, "none", "market" + "://details?id=made.up.mine", "file:///sdcard/x.apk")) assertEquals(null, s.copy(store = no, storeIsTheirs = true).ownPlace)
    }
}
