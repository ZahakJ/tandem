package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.PlayerChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every emulator Tandem knows, named on a tile as narrow as a system page's (the default's, with its tick): no name
 * breaks inside a word and none is cut. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class EmulatorNameShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun wholeWords() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        val names = Platforms.all(ApplicationProvider.getApplicationContext()).flatMap { it.allPlayers }
            // An app that is not installed and has no name in the list goes by its package: not a name to fit.
            .filter { PlayerChoices.label(it) != it.packageName }.map { PlayerChoices.label(it) }.distinct()
        assertTrue("the list of emulators: ${names.size}", names.size > 40)
        val laid = mutableMapOf<String, TextLayoutResult>()
        rule.setContent {
            TandemTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { for (n in names) NameText(n, MaterialTheme.typography.titleSmall, Modifier.width(TILE), onTextLayout = { laid[n] = it }) }
            }
        }
        rule.waitForIdle()
        val wrong = names.mapNotNull { n ->
            val l = laid[n] ?: return@mapNotNull "$n: not laid out"
            val split = (0 until l.lineCount - 1).any { val end = l.getLineEnd(it); end < n.length && !n[end - 1].isWhitespace() && !n[end].isWhitespace() }
            when {
                split -> "$n: breaks inside a word"
                l.hasVisualOverflow || (0 until l.lineCount).any { l.isLineEllipsized(it) } -> "$n: cut"
                else -> null
            }
        }
        println("EMULATOR-NAMES ${names.size} " + names.filter { (laid[it]?.lineCount ?: 0) > 1 })
        assertEquals("names that do not fit their tile", emptyList<String>(), wrong)
    }

    private companion object {
        /** The room a name has on the Thor's system page, four tiles to a row, on the default's tile. */
        val TILE = 90.dp
    }
}
