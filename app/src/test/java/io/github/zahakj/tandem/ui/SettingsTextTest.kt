package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every Settings row says something: a label, and a line of help, in every language. Rows are built in Compose, so this
 * reads the files that build them, as SettingsPlanTest does.
 */
class SettingsTextTest {
    private val ui = listOf("src/main/java/io/github/zahakj/tandem/ui", "app/src/main/java/io/github/zahakj/tandem/ui").map(::File).first { it.isDirectory }
    private val res = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    private val features = listOf(
        "AchievementsUi", "Appearance", "AynRamSettings", "CocoonSetup", "CompanionAppsSettings", "ControllerSettings", "DeckPanel", "DiscordSettings", "Flair",
        "FineTune", "GameFoldersScreen", "HomeMode", "LanguageSettings", "MonitorSettingsRows", "PassSettings", "Perf", "PerformanceSettings", "ScrapeScreen",
        "ScreenOffSettings", "Settings", "SettingsCatalog", "SoundSettings", "SteamUi", "SystemsScreen", "TakingSettings", "WeekBoardUi", "whatsnew/WhatsNew",
    )

    /** The arguments of each call of a row builder in [src] that names its row in English, without its lambda. */
    private fun rowsIn(src: String): List<String> =
        Regex("""\b(?:toggle|choice|number|card|SettingRow)\(""").findAll(src).mapNotNull { m ->
            var depth = 0
            var i = m.range.last
            while (i < src.length) {
                if (src[i] == '(') depth++
                if (src[i] == ')' && --depth == 0) break
                i++
            }
            src.substring(m.range.first, i.coerceAtMost(src.length)).takeIf { Regex("""\ben = """").containsMatchIn(it) }
        }.toList()

    private val rows by lazy { features.flatMap { f -> rowsIn(File(ui, "$f.kt").readText()) } }

    private val strings by lazy {
        res.listFiles().orEmpty().filter { it.name in setOf("values", "values-ar", "values-es", "values-fr", "values-ja", "values-pt-rBR", "values-zh-rCN") }.associate { dir ->
            val all = dir.listFiles().orEmpty().filter { it.name.startsWith("strings") }.joinToString("\n") { it.readText() }
            dir.name to Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).findAll(all).associate { it.groupValues[1] to it.groupValues[2] }
        }
    }

    private fun name(row: String) = Regex("""\ben = "([^"]+)"""").find(row)!!.groupValues[1]

    @Test fun everyWordOfARowIsThereInEveryLanguage() {
        assertEquals(7, strings.size)
        assertTrue("Rows found: ${rows.size}", rows.size > 100)
        val problems = ArrayList<String>()
        for (row in rows) for (id in Regex("""R\.string\.(\w+)""").findAll(row).map { it.groupValues[1] }) for ((lang, words) in strings) {
            // A string left out of a translation shows in English; an empty one shows nothing.
            val text = words[id] ?: strings.getValue("values")[id]
            if (text.isNullOrBlank()) problems += "${name(row)}: $id in $lang"
        }
        assertTrue("Rows with an empty text:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun everyRowHasHelp() {
        // The one row whose panel shows it all without a line: the song playing now. (whyNot: a row saying why it is off; blurb: the line an app of Tandem has wherever it stands.)
        val without = setOf("Next song")
        val silent = rows.filter { row -> !Regex("""help|whyNot|_blurb\b""", RegexOption.IGNORE_CASE).containsMatchIn(row) }.map(::name).toSet() - without
        assertTrue("Rows with no help: $silent", silent.isEmpty())
        val emptied = features.filter { f -> Regex("""help = (null|"")\s*[,)]""").containsMatchIn(File(ui, "$f.kt").readText()) }
        assertTrue("Help taken away or left empty in $emptied", emptied.isEmpty())
    }

    @Test fun theMonitorsCardsEachSayWhatTheyShow() {
        val cards = rowsIn(File(ui, "MonitorSettingsRows.kt").readText()).filter { it.startsWith("card(") }
        assertEquals(6, cards.size)
        for ((lang, words) in strings) {
            val help = cards.map { c -> words[Regex("""R\.string\.(\w+_help)""").find(c)!!.groupValues[1]] }
            assertTrue(lang, help.none { it.isNullOrBlank() })
            assertEquals(lang, 6, help.toSet().size)
        }
    }
}
