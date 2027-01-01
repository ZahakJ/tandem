package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HintsAt
import io.github.zahakj.tandem.data.Store

/**
 * Where the home says what its buttons do ([io.github.zahakj.tandem.data.Look.hintsAt]) and where L1 and R1 stand for
 * the icon grid's zoom ([io.github.zahakj.tandem.data.Look.zoomHintAt]): the top screen, the bottom one or nowhere. The
 * home is on one of them and the details on the other. What opens over the home says its buttons as ever ([KeyHints]).
 */
internal object HomeHints {
    /** The place for the buttons, as the settings show it. */
    val at: String get() = Store.settings.look.run { HintsAt.hints(hintsAt, ScreenRoles.alone || own(homeLayout, cornerButtons, cornerHints), ScreenRoles.libraryOnBottom) }
    val zoomAt: String get() = Store.settings.look.run { HintsAt.zoom(zoomHintAt, zoomHint) }

    /** Whether the layout has hints of its own without being asked: beside the grid's dock, under a title. */
    private fun own(layout: String, corners: Boolean, asked: Boolean) = when (layout) {
        "grid" -> corners
        "carousel", "stage", "spotlight" -> true
        else -> asked
    }

    private fun withHome(place: String) = place != HintsAt.OFF && (ScreenRoles.alone || (place == HintsAt.TOP) != ScreenRoles.libraryOnBottom)

    val off: Boolean get() = at == HintsAt.OFF

    /** The home says its buttons itself, each where the layout has them. */
    val withHome: Boolean get() = withHome(at)
    val zoomWithHome: Boolean get() = withHome(zoomAt)
    /** The row of the details, or the one screen's foot, says L1 and R1. */
    val zoomInRow: Boolean get() = zoomAt != HintsAt.OFF && (ScreenRoles.alone || !zoomWithHome)

    /** The highlight is on the dock, under a game that keeps its place: the home's own buttons are those of the dock's tile then. */
    val onDock: Boolean get() = Nav.route == Route.Home && Selection.current.let { it !is Selected.GameItem && it != Selected.Home }

    private var saying by mutableIntStateOf(0)

    /** The home says what A does for the highlighted item, for as long as this is there. */
    @Composable
    fun SaysA() = DisposableEffect(Unit) { saying++; onDispose { saying-- } }

    /** The layouts with no place of their own for X and Y: a small strip in the home's lower corner has them. */
    val corner: Boolean get() = !ScreenRoles.alone && withHome && Store.settings.look.homeLayout in setOf("console", "shelves", "list", "orbit", "prism")

    /** The buttons the details of [item] leave out of their row on the home: what the home says already, or all of them. */
    fun saidElsewhere(item: Selected = Selection.current): Set<String> = when {
        off -> All
        !withHome -> emptySet()
        else -> {
            val a = saying > 0 && item !is Selected.App
            // The Resume card too low for its own row: X goes on to the next running game, and only the details say so.
            setOfNotNull("Y", "X".takeUnless { HomeExtras.xSwitches && !a }, "A".takeIf { a })
        }
    }

    private val All = setOf("A", "B", "X", "Y", "Search", "L2", "L1 R1")
}

/** What the details around this are about. They still show it for a moment after the highlight has moved on, and as they fade. */
internal val LocalDetailsOf = compositionLocalOf<Selected?> { null }

/** The buttons a row of hints leaves out ([HomeHints.saidElsewhere]). */
internal val LocalHintsAway = compositionLocalOf { emptySet<String>() }

/** A strip with nothing on it isn't there at all, its ground neither. [sides]: its own room at both ends. */
internal fun Modifier.goneWhenEmpty(sides: Dp): Modifier = layout { m, c ->
    val p = m.measure(c)
    if (p.width <= (sides * 2).roundToPx() + 1) layout(0, 0) {} else layout(p.width, p.height) { p.place(0, 0) }
}

/** X and Y in the lower corner of the homes that have no place of their own for them ([HomeHints.corner]). */
@Composable
internal fun HomeCornerHints() {
    val show = HomeHints.corner && Nav.route == Route.Home && FolderPopup.route == null && !detailsCovered() && !Nav.search && !LayoutSwitch.open
    val a by animateFloatAsState(if (show) 1f else 0f, Motion.fade(if (show) 220 else 90), label = "home-corner-hints")
    if (a == 0f) return
    // On their way out they say what they said.
    val s = PageAlong.atHome(Selection.current)
    val swaps = PageAlong.atHome(ScreenRoles.xSwaps())
    val running = RunningClose.byY((s as? Selected.GameItem)?.game)
    val menu = when (s) {
        is Selected.GameItem, is Selected.System -> true
        is Selected.Group -> s.target != null
        is Selected.App -> Dock.builtIn(s.pkg) == null && s.pkg != Dock.ALL_APPS
        else -> false
    }
    Box(Modifier.fillMaxSize().padding(14.dp).graphicsLayer { alpha = a }, contentAlignment = Alignment.BottomEnd) {
        HintPill {
            if (swaps) ButtonHint("X", Tx.s(R.string.home_spot_hint_swap), Palette.Sky, tappable = show, glyph = Glyph.SwapScreens)
            else ButtonHint("X", Tx.s(R.string.screens_hint_search), Palette.Sky, tappable = show, glyph = Glyph.Search)
            // A running game's Close stands with the game where the layout has room for it (Orbit's caption, the hero).
            if (running == null && menu) ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, tappable = show, glyph = Glyph.Menu)
            else if (running != null) CloseHint(running, Tx.s(R.string.common_close), spare = true)
        }
    }
}

/** The two screens, one over the other, with the hints on the one that says them ([place]); with one screen only that. */
@Composable
internal fun HintPlaceScene(place: String, zoom: Boolean) {
    val alone = ScreenRoles.alone
    Box(Modifier.fillMaxSize().background(Palette.Night)) {
        Canvas(Modifier.fillMaxSize().mirroredInRtl()) {
            val t = Themes.live
            val u = size.height / 100f
            fun x(w: Float) = (size.width - w) / 2
            if (alone) {
                val h = 80 * u
                val w = h * 1.6f
                glass(t, Offset(x(w), 10 * u), Size(w, h), u) { tiles(t, x(w), 10 * u, h, u) }
                if (place != HintsAt.OFF) hintPill(t, x(w) + w, 90 * u, u * 1.3f, zoom)
            } else {
                val top = Size(84 * u, 48 * u)
                val low = Size(60 * u, 40 * u)
                glass(t, Offset(x(top.width), 4 * u), top, u) { tiles(t, x(top.width), 4 * u, top.height, u) }
                glass(t, Offset(x(low.width), 56 * u), low, u) {
                    miniBar(x(low.width) + 6 * u, 62 * u, 26 * u, 3 * u, t.muted, 0.7f)
                    miniBar(x(low.width) + 6 * u, 68 * u, 38 * u, 2.4f * u, t.muted, 0.45f)
                }
                if (place == HintsAt.TOP) hintPill(t, x(top.width) + top.width, 52 * u, u, zoom)
                if (place == HintsAt.BOTTOM) hintPill(t, x(low.width) + low.width, 96 * u, u, zoom)
            }
        }
    }
}

private fun DrawScope.tiles(t: ThemeSpec, x: Float, y: Float, h: Float, u: Float) {
    val s = h * 0.34f
    for (c in 0 until 4) miniTile(t, x + 6 * u + c * (s * 1.2f), y + h * 0.14f, s, s, c, s * 0.25f)
}

/** X and Y with their signs, or L1 and R1 about a magnifier, in the corner of a small screen that ends at [right] and [bottom]. */
private fun DrawScope.hintPill(t: ThemeSpec, right: Float, bottom: Float, u: Float, zoom: Boolean) {
    val key = (if (zoom) 13 else 9) * u
    val w = 2 * key + 23 * u
    val h = 14 * u
    val x = right - w - 3 * u
    val y = bottom - h - 3 * u
    val mid = y + h / 2
    drawRoundRect(t.cardHigh, Offset(x, y), Size(w, h), CornerRadius(h / 2))
    fun button(at: Float, c: androidx.compose.ui.graphics.Color) = drawRoundRect(c, Offset(at, mid - 4.5f * u), Size(key, 9 * u), CornerRadius(4.5f * u))
    if (zoom) {
        button(x + 3 * u, t.lavender)
        button(x + w - 3 * u - key, t.lavender)
        drawCircle(t.text, 3 * u, Offset(x + w / 2 - 0.8f * u, mid - 0.8f * u), style = Stroke(1.3f * u))
        drawLine(t.text, Offset(x + w / 2 + 1.5f * u, mid + 1.5f * u), Offset(x + w / 2 + 4 * u, mid + 4 * u), 1.4f * u)
    } else for ((i, c) in listOf(t.sky, t.butter).withIndex()) {
        val at = x + 3 * u + i * (key + 9.5f * u)
        button(at, c)
        for (k in -1..1) drawRoundRect(t.text, Offset(at + key + 1.8f * u, mid + k * 2.4f * u - 0.6f * u), Size(5.4f * u, 1.2f * u), CornerRadius(u))
    }
}
