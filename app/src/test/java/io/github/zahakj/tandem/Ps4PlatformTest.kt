package io.github.zahakj.tandem

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The PS4 system: each game is a shortcut file opened in Bachata S4. An app that plays one game from a shortcut file
 * of its own kind is the user's to add, with a platform file in ROMs/platforms; it then gets those files alone.
 */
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

    /** A user's platform file adding an app that plays its one game from a `.moonhop` shortcut. */
    private val moonHop = CocoonPlatforms.parseAmStart("Moon Hop", "-n org.example.moonhop/.PlayActivity -a org.example.moonhop.PLAY")!!
        .copy(accept = Regex("^(.*)\\.(?:moonhop)$", RegexOption.IGNORE_CASE))

    private val withMoonHop by lazy {
        CocoonPlatforms.merge(listOf(platform), listOf(CocoonPlatforms.Imported("ps4", "PS4", "ps4", listOf(moonHop), null))).single()
    }

    @Test fun theSystemIsBachataAlone() {
        assertEquals(listOf("ps4"), strings(ps4, "folders"))
        assertEquals(setOf("ps4"), strings(ps4, "extensions").toSet())
        assertEquals(listOf("Bachata S4"), players.map { it.name })
        assertEquals(listOf("Bachata S4"), platform.playersFor("Moon Hop.ps4", players).map { it.name })
    }

    @Test fun bachataGetsTheTitleIdFromTheShortcut() {
        val bachata = ps4.getValue("players").jsonArray.map { it.jsonObject }.single { it.getValue("name").jsonPrimitive.content == "Bachata S4" }
        assertEquals("{file.id}", bachata.getValue("extras").jsonObject.getValue("game_id").jsonPrimitive.content)
        assertEquals("CUSA03173", GameFiles.idIn("[ps4_title_id] CUSA03173"))
    }

    @Test fun aShortcutOfItsOwnKindIsNotAGameUntilAnAppTakesIt() {
        assertFalse(platform.matches("Moon Hop.moonhop"))
        assertTrue(withMoonHop.matches("Moon Hop.moonhop"))
        assertTrue(withMoonHop.matches("Moon Hop.ps4"))
    }

    @Test fun theAppThatTakesItsOwnKindOfFileGetsItAlone() {
        val all = withMoonHop.allPlayers
        assertEquals(listOf("Moon Hop"), withMoonHop.playersFor("Moon Hop.moonhop", all).map { it.name })
        assertEquals(listOf("Bachata S4"), withMoonHop.playersFor("Moon Hop.ps4", all).map { it.name })
        assertTrue(all.single { it.name == "Moon Hop" }.owns)
        assertEquals("org.example.moonhop.PLAY", all.single { it.name == "Moon Hop" }.action)
    }

    @Test fun aPlatformFileWithTwoSingleGameAppsGivesEachItsOwnFiles() {
        // Written as a Cocoon file does: the am start line over two lines, a regex per player.
        val first = CocoonPlatforms.parseAmStart("First", "-n org.example.first/org.example.first.SetupActivity\n -a org.example.first.PLAY")!!
            .copy(accept = Regex("^(.*)\\.(?:firstport)$", RegexOption.IGNORE_CASE))
        val second = CocoonPlatforms.parseAmStart("Second", "-n org.example.second/org.example.second.MainActivity\n -a android.intent.action.MAIN")!!
            .copy(accept = Regex("^(.*)\\.(?:secondport)$", RegexOption.IGNORE_CASE))
        val merged = CocoonPlatforms.merge(listOf(platform), listOf(CocoonPlatforms.Imported("ps4", "PS4", "ps4", listOf(first, second), null))).single()
        assertEquals(setOf("ps4", "firstport", "secondport"), merged.extensions)
        assertEquals(listOf("First"), merged.playersFor("A Game.firstport", merged.allPlayers).map { it.name })
        assertEquals(listOf("Second"), merged.playersFor("Another Game.secondport", merged.allPlayers).map { it.name })
        assertEquals("org.example.first/org.example.first.SetupActivity", merged.allPlayers.single { it.name == "First" }.component)
        assertEquals("org.example.first.PLAY", merged.allPlayers.single { it.name == "First" }.action)
        assertEquals("none", merged.allPlayers.single { it.name == "Second" }.game)
    }

    @Test fun anImportedEmulatorForKnownFilesIsShared() {
        val other = moonHop.copy(name = "Other", component = "org.example.other/.Main", accept = Regex("^(.*)\\.(?:ps4|moonhop)$"))
        val merged = CocoonPlatforms.merge(listOf(platform), listOf(CocoonPlatforms.Imported("ps4", "PS4", "ps4", listOf(other), null))).single()
        assertFalse(merged.allPlayers.single { it.name == "Other" }.owns)
        assertFalse(merged.matches("Moon Hop.moonhop"))
    }
}
