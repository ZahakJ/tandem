package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.annotation.Config

/** Achievements, Journal, Stats and Play next with large text in a light look, on two screens and on the small one. */
class ToolsLargeShot : OneScreenPages() {
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() = tools(Size(832, 468, LARGE), Size(538, 468, LARGE), "tools-large-two")
    @Test fun oneSmall() = tools(Size(640, 480, LARGE), null, "tools-large-640")

    private fun tools(s: Size, second: Size?, sheet: String) {
        size = s; other = second
        open()
        val shown = pages().filter { it.first in listOf("achievements played", "journal Month evening", "journal Year evening", "play next") }
        check(shown.size == 4) { shown.map { it.first } }
        for ((name, layout, what) in shown) {
            go(layout, "en", then = { ScreenRoles.bottomShowing = second != null; Store.updateSettings { it.copy(look = it.look.copy(theme = "paper", homeLayout = layout)) } }, open = what)
            settle(1500)
            assertFalse(name, Themes.live.dark)
            shoot(name.removeSuffix(" played"))
        }
        sheetOut(sheet)
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark }.id)) } }
    }

    private companion object { const val LARGE = 1.3f }
}
