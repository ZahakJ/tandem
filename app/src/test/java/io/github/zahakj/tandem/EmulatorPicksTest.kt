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
        val all = listOf(sys("snes"), sys("psx"))
        assertEquals(listOf("retroarch", "duckstation"), ids(picks.plan(all, strong)).map { it.first })
        assertEquals(listOf("retroarch" to listOf("snes", "psx")), ids(picks.plan(all, strong, mapOf("psx" to "retroarch"))))
        // One that isn't for the system is no choice.
        assertEquals(listOf("retroarch", "duckstation"), ids(picks.plan(all, strong, mapOf("psx" to "azahar"))).map { it.first })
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
        assertTrue(picks.options(sys("switch"), strong.copy(sdk = 32)).isEmpty())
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
            assertTrue(a.name, a.from.direct || a.from.play != null)
            if (a.from.direct) { assertTrue(a.name, a.certs.isNotEmpty() && a.certs.all { it.matches(Regex("[0-9a-f]{64}")) }); val f = EmulatorFiles.checked(a.from, strong)!!; assertTrue(a.name, f.size > 0 && EmulatorFiles.trusted(f.url)) }
            if (a.from.github != null) assertTrue(a.name, a.from.assets.isNotEmpty() && a.from.github.matches(Regex("[\\w.-]+/[\\w.-]+")))
            a.page?.let { assertTrue(it, it.startsWith("https://")) }
        }
    }
}
