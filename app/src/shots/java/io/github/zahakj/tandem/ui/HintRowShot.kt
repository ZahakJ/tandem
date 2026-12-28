package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A row of button hints with far too little room: B is the last that may ever go. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w854dp-h480dp-land-mdpi")
class HintRowShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun backStaysWhereverItStands() = assertEquals(listOf("Choose this one", "Back to the list"), left("A" to "Choose this one", "B" to "Back to the list", "X" to "Something else"))

    /** On a home there is no B: one button said well, not two too small to read. */
    @Test fun withoutBackOnlyTheFirstMustStay() = assertEquals(listOf("Choose this one"), left("A" to "Choose this one", "Y" to "More to choose", "X" to "Something else"))

    /** Closing a game asks in the row itself: the question must be there to read, whatever else goes. */
    @Test fun theQuestionBeforeClosingStays() {
        val asks = ApplicationProvider.getApplicationContext<android.content.Context>().getString(R.string.home_live_close_armed)
        assertEquals(listOf("Go on", asks), left("A" to "Go on", "close" to asks, "X" to "Something else"))
    }

    /** The words still shown of a row with 110 dp for all of them. */
    private fun left(vararg hints: Pair<String, String>): List<String> {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.setContent { TandemTheme { Box { FitHints(Modifier.width(110.dp)) { for ((b, word) in hints) if (b == "close") CloseHintPill(armed = true, "Close") else ButtonHint(b, word) } } } }
        rule.waitForIdle()
        // A row tried at another size stays composed, but only what fits is shown.
        fun shown(word: String) = rule.onAllNodesWithText(word, useUnmergedTree = true).let { all -> all.fetchSemanticsNodes().indices.any { all[it].isDisplayed() } }
        return hints.map { it.second }.filter(::shown)
    }

    @After fun over() = SettingsClarityShot.fresh()
}
