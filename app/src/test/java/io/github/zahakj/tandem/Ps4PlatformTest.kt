package io.github.zahakj.tandem

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The PS4 system: each game is a shortcut file, and its kind of file picks the app that plays it. */
class Ps4PlatformTest {
    private val ps4: JsonObject by lazy {
        val root = Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject
        root.getValue("platforms").jsonArray.map { it.jsonObject }.single { it.getValue("id").jsonPrimitive.content == "ps4" }
    }

    private fun strings(o: JsonObject, key: String) = (o[key] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()

    /** The players as Platforms.parseSpec reads the fields that matter here. */
    private val players: List<LaunchSpec> by lazy {
        ps4.getValue("players").jsonArray.map { it.jsonObject }.map { p ->
            val exts = strings(p, "extensions")
            LaunchSpec(
                name = p.getValue("name").jsonPrimitive.content,
                component = p.getValue("component").jsonPrimitive.content,
                action = p["action"]?.jsonPrimitive?.content,
                game = p.getValue("game").jsonPrimitive.content,
                extras = emptyMap(),
                accept = Regex(".*\\.(" + exts.joinToString("|") { Regex.escape(it) } + ")", RegexOption.IGNORE_CASE),
                owns = p["own"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }
    }

    private val platform by lazy {
        Platform(
            id = "ps4", title = "PlayStation 4", shortName = "PS4", folders = strings(ps4, "folders"),
            extensions = strings(ps4, "extensions").toSet(), skipDirs = emptySet(), artIds = listOf("ps4"), allPlayers = players,
        )
    }

    private fun namesFor(file: String) = platform.playersFor(file, players).map { it.name }

    @Test fun theSystemTakesEveryKindOfShortcut() {
        assertEquals(listOf("ps4"), strings(ps4, "folders"))
        assertEquals(setOf("ps4", "gr2port", "bbport"), strings(ps4, "extensions").toSet())
    }

    @Test fun aGravityRush2ShortcutOpensOnlyGr2port() {
        assertEquals(listOf("GR2port"), namesFor("Gravity Rush 2.gr2port"))
    }

    @Test fun aBloodborneShortcutOpensOnlyThePort() {
        assertEquals(listOf("Bloodborne"), namesFor("Bloodborne.bbport"))
    }

    @Test fun anyOtherPs4GameGoesToBachata() {
        assertEquals(listOf("Bachata S4"), namesFor("Bloodborne.ps4"))
    }

    @Test fun bachataGetsTheTitleIdFromTheShortcut() {
        val bachata = ps4.getValue("players").jsonArray.map { it.jsonObject }.single { it.getValue("name").jsonPrimitive.content == "Bachata S4" }
        assertEquals("{file.id}", bachata.getValue("extras").jsonObject.getValue("game_id").jsonPrimitive.content)
        assertEquals("CUSA03173", GameFiles.idIn("[ps4_title_id] CUSA03173"))
    }

    @Test fun gr2portStartsTheGameNotItsLauncher() {
        val gr2 = players.single { it.name == "GR2port" }
        assertEquals("org.gr2port.android.PLAY", gr2.action)
        assertTrue(gr2.owns)
    }
}
