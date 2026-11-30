package io.github.zahakj.tandem.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeSettings
import io.github.zahakj.tandem.data.ScrapeSource
import io.github.zahakj.tandem.data.SourceTests
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TestResult
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A source's setup card (ArtSetup.kt) at the Thor's top screen: SteamGridDB with nothing copied, with a key copied
 * in the browser (Use the copied key), while the key just saved is tried and once it works; IGDB with a Twitch key
 * copied; and the controller keyboard with its Paste key. Made-up keys. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ArtSetupShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    private fun copy(text: String?) {
        val cm = rule.activity.getSystemService(ClipboardManager::class.java)
        if (text == null) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("key", text))
    }

    private fun shoot(tag: String, name: String, source: ScrapeSource?, clip: String? = null, setup: () -> Unit = {}) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        ScrapeConfig.update { ScrapeSettings() }
        // The popups are app-wide state: one shot's keyboard or card mustn't show in the next.
        TextEntry.request = null; ArtSetup.closeSheet(); ArtSetup.wizard = false
        SourceTests.results.clear(); SourceTests.running.clear()
        copy(clip)
        setup()
        if (source != null) ArtSetup.open(source)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { ArtSetupOverlay(); TextEntryOverlay() } }
            }
        }
        repeat(12) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(40)
        }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val sgdbKey = "feedc0de00000000000000000000abcd"
    private val twitchId = "gp762nuuoqcoxypju8c569th9wz7q5"

    @Test fun sgdbEmpty() = shoot("en", "artsetup-sgdb-empty-en", ScrapeSource.SteamGridDb)
    @Test fun sgdbCopied() = shoot("en", "artsetup-sgdb-copied-en", ScrapeSource.SteamGridDb, " $sgdbKey\n")
    @Test fun sgdbCopiedArabic() = shoot("ar", "artsetup-sgdb-copied-ar", ScrapeSource.SteamGridDb, sgdbKey)
    @Test fun sgdbCopiedFrench() = shoot("fr", "artsetup-sgdb-copied-fr", ScrapeSource.SteamGridDb, sgdbKey)
    @Test fun sgdbCopiedJapanese() = shoot("ja", "artsetup-sgdb-copied-ja", ScrapeSource.SteamGridDb, sgdbKey)
    @Test fun sgdbCopiedChinese() = shoot("zh-CN", "artsetup-sgdb-copied-zh", ScrapeSource.SteamGridDb, sgdbKey)
    @Test fun sgdbTesting() = shoot("en", "artsetup-sgdb-testing-en", ScrapeSource.SteamGridDb, setup = {
        ScrapeConfig.update { ScrapeSettings().copy(sgdbKey = sgdbKey) }
        SourceTests.running[ScrapeSource.SteamGridDb] = true
    })
    @Test fun sgdbWorks() = shoot("en", "artsetup-sgdb-works-en", ScrapeSource.SteamGridDb, setup = {
        ScrapeConfig.update { ScrapeSettings().copy(sgdbKey = sgdbKey) }
        SourceTests.results[ScrapeSource.SteamGridDb] = TestResult(true, "Found Super Mario Odyssey with 24 heroes")
    })
    @Test fun igdbCopied() = shoot("en", "artsetup-igdb-copied-en", ScrapeSource.Igdb, twitchId)
    @Test fun igdbCopiedArabic() = shoot("ar", "artsetup-igdb-copied-ar", ScrapeSource.Igdb, twitchId)
    @Test fun keyboard() = shoot("en", "artsetup-keyboard-en", null, setup = { TextEntry.ask("SteamGridDB API key (steamgriddb.com › Preferences › API)", secret = true) {} })
    @Test fun keyboardArabic() = shoot("ar", "artsetup-keyboard-ar", null, setup = { TextEntry.ask("مفتاح API من SteamGridDB", secret = true) {} })
}
