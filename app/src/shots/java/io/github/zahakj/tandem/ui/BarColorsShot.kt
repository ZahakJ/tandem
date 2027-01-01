package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import org.junit.Test
import org.robolectric.annotation.Config

/** The top bar's icons in their colours: as it comes, and with every one that fits; Start › Tools; the same apps as tiles. */
class BarColorsShot : OneScreenPages() {
    private val asItComes = listOf("plaza", "achievements", "journal", "gallery")
    private val full = listOf("shop", "plaza", "achievements", "journal", "gallery", "upnext", "settings")
    private val tools = listOf("music", "files", "notes", "pad", "themes", "handbook", "system")

    private fun bars(s: Size, second: Size?, name: String) {
        size = s; other = second
        open()
        for (theme in listOf(Themes.all.first { it.dark }.id, "paper")) {
            for ((what, ids) in listOf("own" to asItComes, "full" to full, "tools" to tools)) for (layout in if (what == "own") listOf("carousel", "grid") else listOf("carousel")) {
                go(layout, "en", then = { look(theme, layout, ids) }) {}
                settle(1500)
                shoot("$what $layout $theme")
            }
            go("carousel", "en", then = { look(theme, "carousel", asItComes) }) { StartMenu.show(); StartMenu.page = "tools" }
            settle(1500)
            shoot("start tools $theme")
            go("carousel", "en", then = { look(theme, "carousel", asItComes) }) { Selection.current = Selected.Bar("journal"); TopBarFocus.returnTo = "journal"; Nav.focusTick++ }
            settle(1500)
            shoot("journal chosen $theme")
        }
        sheetOut("bar-colors-$name")
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark }.id, barIcons = null)) } }
    }

    private fun look(theme: String, layout: String, ids: List<String>) {
        ScreenRoles.bottomShowing = other != null
        Store.updateSettings { it.copy(look = it.look.copy(theme = theme, homeLayout = layout, barIcons = ids)) }
    }

    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() = bars(Size(832, 468), Size(538, 468), "two")
    @Test fun oneScreen() = bars(Size(640, 480), null, "one")
}
