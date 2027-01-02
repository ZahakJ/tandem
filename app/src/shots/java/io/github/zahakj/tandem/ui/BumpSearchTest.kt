package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
/** The settings search finds Bump by plain words. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class BumpSearchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun plainWordsFindBump() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        var hits = emptyList<Hit>()
        rule.setContent { TandemTheme(bare = true) { hits = settingsHits() } }
        rule.waitForIdle()
        val lost = listOf("bump", "passing", "plaza", "nearby", "bluetooth", "meet people", "friends", "wave").filter { q -> matchHits(hits, normalize(q), 12).none { it.title == "Bump" } }
        assertTrue("Bump isn't found by $lost; rows: ${hits.size}", lost.isEmpty())
    }
}
