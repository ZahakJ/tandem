package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx

/**
 * The foot of a page when the library has only this screen ([ScreenRoles.alone]): the button hints the other screen
 * would show, in a room of their own so they never lie over the page. A page that shows its buttons itself has none.
 */
internal object OneFoot {
    /** Homes that say their own buttons on the page. */
    private val homes = setOf("carousel", "stage", "spotlight", "grid")

    /** Built-in apps that leave their buttons to the other screen. */
    private val tools = setOf(GalleryUi.ID, ShopUi.ID, ShopUi.DOWNLOADS, EmulatorsUi.ID)

    fun homeHasOwn(layout: String): Boolean = layout in homes

    fun hasOwn(route: Route): Boolean = when (route) {
        is Route.Tool -> route.id !in tools
        is Route.Manual, Route.Widgets -> true
        else -> false
    }

    /** The room it takes: a pill's height, a little more with large text. */
    val room: Dp @Composable get() = 36.dp + 6.dp * LocalDensity.current.fontScale
}

/** A small handheld's one screen (a 4.5" one is about 570dp wide): the side by side pages made for 960dp need other shares. */
internal val oneNarrow: Boolean
    @Composable get() = ScreenRoles.oneScreen && LocalConfiguration.current.screenWidthDp < 700

/** The most lines words may take: [two], where the other screen or a longer page says the rest; with one screen all there are. */
internal fun linesOf(two: Int): Int = if (ScreenRoles.oneScreen) two * 4 else two

/** One line of [text], cut with an ellipsis; with one screen it shrinks to fit first, since nothing else says the rest. */
@Composable
internal fun OneLine(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, textAlign: TextAlign? = null) {
    if (ScreenRoles.oneScreen) FitText(text, style, modifier, color, minScale = 0.6f)
    else Text(text, modifier, style = style, color = color, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** How much taller a line of fixed height must be for large text; 1 at the usual size. */
internal val textRoom: Float
    @Composable get() = LocalDensity.current.fontScale.coerceAtLeast(1f)

/**
 * A page drawn for a 960 by 540 screen (Play next, the Journal, Trophies, Stats), on a small handheld's one screen: a
 * little smaller, so it has the room it was made for, and large text only as large as its fixed places hold.
 */
@Composable
internal fun OnePlace(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides if (oneNarrow) Density(d.density * 0.86f, d.fontScale.coerceAtMost(1.2f)) else d, content)
}

/** [content], and under it the foot while there is one. [active]: this page is the one open (not leaving, not asleep). */
@Composable
internal fun OneFootPage(own: Boolean, active: () -> Boolean, content: @Composable () -> Unit) {
    val foot = ScreenRoles.alone && !own
    val room = if (foot) OneFoot.room else 0.dp
    Box(Modifier.fillMaxSize()) {
        // The same tree with and without it, so an app coming or going on the other screen starts nothing afresh here.
        Box(Modifier.fillMaxSize().padding(bottom = room)) { content() }
        if (foot) OneFootRow(active(), Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(room).awayUnderMenus().awayWhileTrying().awayUnderFolder())
    }
}

/** What the buttons do for what is highlighted, on one line however narrow the screen. */
@Composable
internal fun OneFootRow(active: Boolean, modifier: Modifier = Modifier) {
    // A page on its way out keeps its own; the next one's come with it.
    val last = remember { arrayOf<Pair<Selected, (@Composable RowScope.() -> Unit)?>?>(null) }
    if (active || last[0] == null) last[0] = Selection.current to HintsBelow.content
    val (now, below) = last[0]!!
    Box(modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        HintPill { FitHints { FootHints(now, below) } }
    }
}

@Composable
private fun RowScope.FootHints(s: Selected, below: (@Composable RowScope.() -> Unit)?) {
    if (below != null) {
        if (!HintsBelow.ownsA && s != Selected.Home) PressHint(s)
        below()
        return
    }
    val route = Nav.route
    val inside = route != Route.Home
    when {
        route is Route.Tool && route.id == GalleryUi.ID -> { GalleryHints(); return }
        s is Selected.GameItem -> GameHints(s.game, RunningGames.list.any { it.game?.key == s.game.key })
        s is Selected.App -> AppHints(s.pkg)
        s is Selected.System || s is Selected.Group -> {
            PressHint(s)
            if (s is Selected.System || (s as Selected.Group).target != null) ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, glyph = Glyph.Menu)
            ListSwitchHint()
        }
        s != Selected.Home || !inside -> PressHint(s)
        // Nothing the other screen would tell about, a button all the same (Connect, Look again).
        else -> ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
    }
    if (inside || FolderPopup.route != null) ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

@Composable
private fun PressHint(s: Selected) = when (s) {
    is Selected.GameItem -> ButtonHint(
        "A", ShopWords.press(s.game) ?: Tx.s(if (RunningGames.list.any { it.game?.key == s.game.key }) R.string.screens_hint_resume else R.string.screens_hint_play), Palette.Mint,
    )
    is Selected.Setting -> ButtonHint("A", s.action, s.color)
    else -> ButtonHint("A", Tx.s(R.string.screens_hint_open), Palette.Mint)
}

/** The page's hints stand aside for a folder open over it, which has its own. */
@Composable
private fun Modifier.awayUnderFolder(): Modifier {
    val away = FolderPopup.route != null || IconGrid.openFolder != null
    val a by animateFloatAsState(if (away) 0f else 1f, Motion.fade(if (away) 90 else 220), label = "foot-folder")
    return graphicsLayer { alpha = a }
}

/** A home's own button row, with one screen: away under a popup, which has its own buttons, keeping its room. */
@Composable
internal fun Modifier.awayUnderPopup(): Modifier {
    val away = ScreenRoles.alone && (StartMenu.open || Nav.overlayOpen)
    val a by animateFloatAsState(if (away) 0f else 1f, Motion.fade(if (away) 90 else 220), label = "home-hints-popup")
    return graphicsLayer { alpha = a }
}

/** A row of hints whole on one line: closer together, then smaller, however little room there is. */
@Composable
internal fun FitHints(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val density = LocalDensity.current
    SubcomposeLayout(modifier) { room ->
        fun row(id: Any, gap: Dp, by: Float): Placeable = subcompose(id) {
            CompositionLocalProvider(LocalDensity provides Density(density.density * by, density.fontScale)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically, content = content)
            }
        // Wide, not endless: a hint's word has a weight, and an endless row leaves a weight no width at all.
        }.first().measure(Constraints(maxWidth = room.maxWidth * 4, maxHeight = room.maxHeight))
        var bar = row(0, 14.dp, 1f)
        if (bar.width > room.maxWidth) bar = row(1, 9.dp, 1f)
        if (bar.width > room.maxWidth) bar = row(2, 9.dp, (room.maxWidth.toFloat() / bar.width * 0.985f).coerceIn(0.55f, 1f))
        layout(minOf(bar.width, room.maxWidth), bar.height) { bar.place(0, 0) }
    }
}

/** The buttons a popup's card has along its foot ([PanelSurface]): on the card itself, so nothing behind it shows through them. */
internal val LocalCardFoot = compositionLocalOf<(@Composable RowScope.() -> Unit)?> { null }

/** A small popup whose buttons the other screen says ([KeyHints]), or its own card where there is none. */
@Composable
internal fun PopupWithHints(open: Boolean, hints: @Composable RowScope.() -> Unit, content: @Composable () -> Unit) {
    val here = ScreenRoles.alone
    CompositionLocalProvider(LocalCardFoot provides hints.takeIf { here }) { content() }
    if (open && !here) KeyHints.Show(hints = hints)
}
