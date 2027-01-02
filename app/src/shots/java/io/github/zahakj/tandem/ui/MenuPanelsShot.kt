package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.MonitorLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The panel beside each row of the menu over a game, in every look: a preview without a height of its own ended Tandem. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1200dp-h400dp-land-mdpi")
class MenuPanelsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyRowInEveryLook() {
        SettingsClarityShot.start(rule.activity)
        val was = MonitorLink.settings; val look = Store.settings.look.overGame
        try {
            MonitorLink.settings = was.copy(menu = true)
            var seen = emptyList<SettingRow>()
            rule.setContent {
                TandemTheme {
                    val rows = menuLookSettings().rows
                    seen = rows
                    Row(Modifier.background(Palette.Night)) {
                        for (r in rows) Column(Modifier.padding(4.dp).width(264.dp).height(360.dp).background(Palette.Card).padding(SettingsGrid.PanelPadding)) {
                            PanelHeader(r.icon, r.color, r.label, r.shownValue)
                            Spacer(Modifier.height(SettingsGrid.PanelGap))
                            PanelBody(r)
                        }
                    }
                }
            }
            val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "menu-panels").apply { mkdirs() }
            for (l in OverGame.LOOKS) {
                rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(overGame = it.look.overGame.copy(look = l))) } }
                rule.waitForIdle()
                assertEquals(l, if (l == OverGame.PLAIN) 3 else 4, seen.size)
                assertTrue(l, seen.all { panelKind(it) == PanelKind.Picture })
                File(dir, "$l.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
        } finally {
            MonitorLink.settings = was
            Store.updateSettings { it.copy(look = it.look.copy(overGame = look)) }
        }
    }
}
