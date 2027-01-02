package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store

/** Which of a home's buttons stand in this corner: at the start what moves about the home (X, search, L1 and R1), at the end what is done with the game (A, Y). */
internal enum class Corner {
    Start, End;

    fun says(button: String): Boolean = (button in Around) == (this == Start)

    private companion object { val Around = setOf("X", "Search", "L1", "R1", "L1 R1", "L2", "R2") }
}

/** A running game's Close here gives way to one the home has with the game itself ([CloseHint]). */
internal val LocalSpareClose = compositionLocalOf { false }

/** The corner a row of hints is drawn in, which leaves out those of the other one; null for a row that has them all. */
internal val LocalCorner = compositionLocalOf<Corner?> { null }

/**
 * The homes' buttons in the two lower corners of the screen, the middle left to the game and the dock: one piece over
 * every layout, so they stay where they are from game to game. Beside the dock where it leaves them the room
 * ([HomeDock]), else in a strip of their own at the foot.
 */
internal object HomeCorners {
    /** The layouts whose buttons stand here. */
    private val Layouts = setOf("carousel", "stage", "spotlight", "console", "orbit", "prism", "shelves", "list")
    /** Those that have their dock at the foot of the page ([HomeDock], the Orbit's own). */
    private val Docked = setOf("carousel", "stage", "console", "orbit")

    private class Says(
        val layout: String, val together: () -> Boolean, val left: () -> Dp, val right: () -> Dp,
        val away: () -> Boolean, val own: () -> Boolean, val past: () -> Boolean, val hints: @Composable RowScope.() -> Unit,
    )

    private val said = mutableStateListOf<Says>()

    /** In the strip at the foot, not beside the dock. */
    private var low by mutableStateOf(false)
    /** The most room one corner has beside the dock. */
    private var most by mutableStateOf(Dp.Infinity)

    val on: Boolean get() = HomeHints.withHome && Store.settings.look.homeLayout in Layouts

    /** The strip's height: a hint and a little room under it, more with large text. */
    val strip: Dp @Composable get() = 34.dp + 10.dp * LocalDensity.current.fontScale

    /** A strip's line: a button's badge, or its words where they are higher. */
    @Composable
    private fun line(): Dp {
        // Measured: the line height said in the style grows otherwise with the text size than the line that is drawn.
        val high = rememberTextMeasurer().measure(Tx.s(R.string.screens_hint_play), MaterialTheme.typography.labelLarge, maxLines = 1).size.height
        return maxOf(with(LocalDensity.current) { high.toDp() }, 20.dp)
    }

    /** With two screens the strip at the end stands over the page: where a card under it ends, a little over the strip; [usual] without one. */
    @Composable
    fun clear(usual: Dp): Dp = if (on && !ScreenRoles.alone) Low + line() + 10.dp + 8.dp else usual

    /** From the screen's lower edge to a strip beside the dock or over the page. */
    private val Low = 14.dp
    private val Edge = 18.dp
    private val Clear = 12.dp

    /**
     * [layout]'s own words for its buttons while the highlight is on it ([own]); elsewhere (the dock) they are those of
     * what is highlighted. [together]: only the end corner is free, and has them all. [left], [right]: what the layout
     * has at the screen's sides. [past]: with [together], what moves about the home stands in the screen's own end corner, under what is at that side. [away]: it shows nothing but its picture now.
     */
    @Composable
    fun Say(layout: String, own: () -> Boolean, together: Boolean = false, left: Dp = 0.dp, right: Dp = 0.dp, past: Boolean = false, away: () -> Boolean = { false }, hints: @Composable RowScope.() -> Unit) {
        val one by rememberUpdatedState(together)
        val l by rememberUpdatedState(left)
        val r by rememberUpdatedState(right)
        val out by rememberUpdatedState(past)
        val gone by rememberUpdatedState(away)
        val mine by rememberUpdatedState(own)
        val words by rememberUpdatedState(hints)
        val me = remember(layout) { Says(layout, { one }, { l }, { r }, { gone() }, { mine() }, { out }) { words() } }
        DisposableEffect(me) { said += me; onDispose { said -= me } }
        if (on && !ScreenRoles.alone && Store.settings.look.homeLayout == layout) HomeHints.SaysA()
    }

    /** How wide a corner gets with its usual words, its room from the screen's edge and to what is beside it: the same for every game. */
    @Composable
    fun side(): Dp {
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.labelLarge
        val px = LocalDensity.current
        val words = Store.settings.look.hintStyle == "words"
        fun wide(vararg ids: Int): Dp = with(px) { ids.maxOf { measurer.measure(Tx.s(it), style, maxLines = 1).size.width }.toDp() } + 25.dp
        val sign = 43.dp
        val a = wide(R.string.screens_hint_play, R.string.home_resume_hint_resume, R.string.screens_hint_open)
        val y = if (words) wide(R.string.screens_hint_options) else sign
        val end = a + 14.dp + y
        val x = if (words) wide(R.string.screens_hint_search, R.string.home_carousel_back, R.string.home_carousel_front) else sign
        val start = if (ScreenRoles.alone) x + 14.dp + (if (words) wide(R.string.screens_hint_search) else sign) + 4.dp else x
        return Edge + maxOf(start, end) + 20.dp + Clear
    }

    /** [tiles] of the dock with its names in [width] and a corner either side of it. Called as the home's foot is laid out. */
    @Composable
    fun beside(width: Dp, dock: Dp?, side: Dp): Boolean {
        val fits = dock != null && dock + side * 2 <= width
        val room = if (fits) (width - dock!!) / 2 - Edge - Clear else (width - Edge * 2 - Clear) / 2
        val asleep = LocalSlotAsleep.current
        if (on) SideEffect { if (!asleep()) { low = !fits; most = room } }
        return fits
    }

    /**
     * The room [layout] leaves under it for the strip, where its own foot doesn't ([HomeDock], Spotlight): with one
     * screen always, as what scrolls there would lie under the buttons; on two their corner is over it.
     */
    @Composable
    fun foot(layout: String): Dp = when {
        !on -> 0.dp
        layout == "orbit" -> {
            val ctx = LocalContext.current
            val look = Store.settings.look
            val packages = io.github.zahakj.tandem.Emulators.changes
            // With All apps counted whether it is there or not.
            val tiles = remember(HomeStore.settings.dock, packages, look.dockCount) { Dock.pinned(ctx).take(look.dockCount.coerceIn(1, 8)).size + 1 }
            val dock = if (HomeStore.settings.showDock) (tiles * 50 + 12).dp else 0.dp
            if (beside(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp, dock, side())) 0.dp else strip
        }
        // (Prism has a number at the end of every line, down to the last: on two screens too the buttons stand under them.)
        (ScreenRoles.alone || layout == "prism") && layout !in Docked && layout in Layouts && layout != "spotlight" -> strip
        else -> 0.dp
    }

    /** The home says nothing of its own for what is highlighted: with one screen all there is to say, else X and Y; the details have the rest. */
    @Composable
    private fun RowScope.Plain() {
        // What the layout says beside the game already (a running one's Resume) isn't said twice.
        if (ScreenRoles.alone) return CompositionLocalProvider(LocalHintsAway provides if (HomeHints.says) setOf("A") else emptySet()) {
            HomeFootHints()
            // On a system or a group the foot has no X of its own; it searches there all the same.
            if (PageAlong.atHome(Selection.current).let { it is Selected.System || it is Selected.Group } && !PageAlong.atHome(ScreenRoles.xSwaps())) ButtonHint("X", Tx.s(R.string.screens_hint_search), Palette.Sky, glyph = Glyph.Search)
        }
        val s = PageAlong.atHome(Selection.current)
        if (PageAlong.atHome(ScreenRoles.xSwaps())) ButtonHint("X", Tx.s(R.string.home_spot_hint_swap), Palette.Sky, glyph = Glyph.SwapScreens)
        else ButtonHint("X", Tx.s(R.string.screens_hint_search), Palette.Sky, glyph = Glyph.Search)
        val running = RunningClose.byY((s as? Selected.GameItem)?.game)
        val menu = when (s) {
            is Selected.GameItem, is Selected.System -> true
            is Selected.Group -> s.target != null
            is Selected.App -> Dock.builtIn(s.pkg) == null && s.pkg != Dock.ALL_APPS
            else -> false
        }
        if (running != null) CloseHint(running, Tx.s(R.string.common_close))
        else if (menu) ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, glyph = Glyph.Menu)
    }

    /** Over the page, under everything that opens over it. */
    @Composable
    fun Draw() {
        val layout = Store.settings.look.homeLayout
        val says = said.lastOrNull { it.layout == layout }
        val show = on && Nav.route == Route.Home && FolderPopup.route == null && !detailsCovered() && !Nav.search && !LayoutSwitch.open && !Studio.open && (Layers.top == null || RowOffer.open) && says?.away?.invoke() != true
        val a = animateFloatAsState(if (show) 1f else 0f, Motion.fade(if (show) 220 else 90), label = "home-corners")
        val there by remember { androidx.compose.runtime.derivedStateOf { a.value > 0f } }
        if (!there) return
        val own = says != null && litWithPage(PageAlong.atHome(says.own()))
        // The shelves and the list go on down into the start corner: with two screens only the end one is free.
        val together = says?.together?.invoke() ?: (!ScreenRoles.alone && (layout == "shelves" || layout == "list"))
        val past = together && says?.past?.invoke() == true
        val docked = layout in Docked
        val strip = if (docked) low else ScreenRoles.alone || layout == "prism"
        BoxWithConstraints(
            Modifier.fillMaxSize().graphicsLayer { alpha = a.value }.awayUnderKeys()
                .absolutePadding(left = says?.left?.invoke() ?: 0.dp, right = says?.right?.invoke() ?: 0.dp)
                .padding(start = Edge, end = if (says != null && together) 0.dp else Edge, bottom = if (strip) 10.dp else Low),
        ) {
            val room = if (docked) most else if (together) maxWidth else maxWidth / 2 - Clear
            // The dock has nothing for the start corner: what it said goes, and comes back as it was.
            if (!together) Strip(Corner.Start, Modifier.align(Alignment.BottomStart).widthIn(max = room).fades(says != null && !own, "home-corner-start")) { if (says != null) says.hints(this) else Plain() }
            val scope = rememberCoroutineScope()
            Strip(Corner.End.takeUnless { together && !past }, Modifier.align(Alignment.BottomEnd).widthIn(max = room), remember { HintGlide(scope) }) { if (own) says!!.hints(this) else if (says != null) HomeFootHints() else Plain() }
        }
        if (past) Box(Modifier.fillMaxSize().graphicsLayer { alpha = a.value }.awayUnderKeys().padding(end = Edge, bottom = Low)) {
            Strip(Corner.Start, Modifier.align(Alignment.BottomEnd).widthIn(max = maxOf(says!!.left(), says.right()) - Edge - Clear).fades(!own, "home-corner-start")) { says.hints(this) }
        }
    }

    @Composable
    private fun Strip(corner: Corner?, modifier: Modifier, glide: HintGlide? = null, hints: @Composable RowScope.() -> Unit) {
        // As high as one with words in it, signs or not, and no higher for a close: both corners are of one height with large text too.
        val line = line()
        CompositionLocalProvider(LocalCorner provides corner, LocalSpareClose provides true) {
            GlidingHints(modifier.testTag("hint-pill").goneWhenEmpty(10.dp).background(Palette.Card.copy(alpha = 0.7f), BarShape).padding(horizontal = 10.dp, vertical = 5.dp).height(line), glide, hints)
        }
    }
}

/** The foot of a home's column: its dock, unless that is at the top, with the buttons either side of it or in a strip under it. */
@Composable
internal fun HomeDock(top: Boolean = Store.settings.look.dockTop) {
    val look = Store.settings.look
    val there = !top && HomeStore.settings.showDock
    BoxWithConstraints(Modifier.fillMaxWidth().underPanels()) {
        val ctx = LocalContext.current
        val resumes = (ctx as? io.github.zahakj.tandem.MainActivity)?.resumeCount?.intValue ?: 0
        val tiles = remember(HomeStore.settings.dock, resumes, look.dockCount) { Dock.pinned(ctx).take(look.dockCount.coerceIn(1, 8)).size + 1 }
        val side = HomeCorners.side()
        val dock = DockFit.whole(tiles, look.dockStyle != "minimal", LocalDensity.current.fontScale).dp
        val beside = HomeCorners.beside(maxWidth, dock.takeIf { there }, side) && HomeCorners.on
        Column(Modifier.fillMaxWidth()) {
            if (there) DockBar(side = if (beside) side else 22.dp)
            if (HomeCorners.on && !beside) Spacer(Modifier.height(HomeCorners.strip))
            else if (!there && look.dockTop && !ScreenRoles.alone) Spacer(Modifier.height(18.dp))
        }
    }
}
