package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.mutableIntStateOf
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import io.github.zahakj.tandem.data.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.LaunchDisplay
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.HiddenFolders
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.everPlayed
import java.text.Normalizer

/**
 * A centred panel over a dimmed screen; closes on tap outside or B. Use for any popup. The panel gets the screen
 * less [PanelMargin] on every side, so it can never run off the screen; a taller panel scrolls its middle part.
 */
@Composable
fun OverlayPanel(
    visible: Boolean, onClose: () -> Unit, morph: PanelMorph? = null, blursBehindMenus: Boolean = false,
    /** The whole screen, edge to edge, with nothing showing round it (a folder opened Full page, FolderOpen). */
    fullscreen: Boolean = false,
    /** A touch beside the panel, where that isn't simply closing it. */
    onBeside: () -> Unit = onClose,
    /** A folder: the details go on saying what the buttons do for what is highlighted in it ([KeyHints.Scope]). */
    withDetails: Boolean = false,
    /** Not over the home but in its place: the home's things go, its background and movement stay ([HomeAway]). */
    place: Boolean = false,
    /** An edit page: with the screens swapped its buttons are said over the details, as a menu's are. */
    front: Boolean = false,
    content: @Composable () -> Unit,
) = Scrim(visible, onClose, morph, blursBehindMenus = blursBehindMenus, opaque = fullscreen || place, onBeside = onBeside, withDetails = withDetails, place = place, front = front) { progress ->
    val inner: @Composable () -> Unit = { if (morph != null && progress != null) MorphBox(morph, progress) { if (rememberNextFrame(morph)) content() } else content() }
    if (fullscreen || place) Box(Modifier.fillMaxSize()) { inner() } else PopupRoom {
        val sheet = LocalSheet.current
        Box(Modifier.onSizeChanged { sheet?.panel = it }, contentAlignment = Alignment.Center) { inner() }
    }
}

/**
 * A panel that slides in from the right edge over a dimmed screen, the full height of it; closes on tap outside or
 * B, like [OverlayPanel]. [content] lays out the panel itself (its width, its rounded inner edge).
 */
@Composable
fun SidePanel(visible: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) = Scrim(visible, onClose, side = true) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { content() }
}

/**
 * Dims the screen and closes on tap or B. While open, the popup is the top focus layer: only its items may take
 * focus, and the D-pad can't leave it. While it animates away it ignores the D-pad and A, so a quick press after
 * closing goes to the screen, not to the fading popup. With a [morph] the popup grows out of a tile (PanelMorph.kt)
 * and its content gets the progress; otherwise it pops in.
 */
@Composable
private fun Scrim(
    visible: Boolean, onClose: () -> Unit, morph: PanelMorph? = null, side: Boolean = false,
    // A popup a Y menu opens over (search results): it blurs behind the menu as the screen does, so the lifted card
    // doesn't sit on sharp results. Off for popups a menu opens itself, which must stay sharp above it.
    blursBehindMenus: Boolean = false,
    // Full page: the screen behind is covered, not dimmed.
    opaque: Boolean = false,
    // The panel fills the screen but for its margin (told by one that doesn't use OverlayPanel, which measures it).
    whole: Boolean = false,
    onBeside: () -> Unit = onClose,
    withDetails: Boolean = false,
    place: Boolean = false,
    front: Boolean = false,
    content: @Composable (progress: (() -> Float)?) -> Unit,
) {
    val layer = rememberLayer(visible)
    val open by rememberUpdatedState(visible)
    if (visible) BackHandler(onBack = onClose)
    // Reduce motion: no growing out of the tile, just a short fade.
    val moving = morph != null && Flair.entering
    // Known once the panel is laid out, before it is first drawn.
    val sheet = remember { Sheet() }
    sheet.whole = when { side || moving -> false; opaque || whole -> true; else -> null }
    if (visible && !side && (opaque || whole || sheet.large)) DisposableEffect(Unit) { Sheet.open++; onDispose { Sheet.open-- } }
    val low = with(androidx.compose.ui.platform.LocalDensity.current) { Sheet.FOOT.toPx() }
    if (visible && !side && !place && (opaque || whole || sheet.reaches(low))) DisposableEffect(Unit) { Sheet.low++; onDispose { Sheet.low-- } }
    // Going needn't take as long as coming did: what is under it is there already. All of it is quicker by the same amount,
    // so one closed while it is still opening turns round without a jump.
    val out = if (visible) Motion.turnOutMs else Motion.turnOutMs * 3 / 5
    val into = (if (visible) Motion.turnInMs else Motion.turnInMs * 3 / 5).let { if (place) it * 3 / 2 else it }
    // Tiles over tiles would be read through each other: a place comes once the home has gone. What stays is the background.
    val lead = if (place) out else Sheet.lead(out)
    val screen = Modifier.overFoot()
    AnimatedVisibility(
        visible, screen,
        enter = fadeIn(if (opaque) Motion.timed(out, easing = LinearEasing) else if (moving) Motion.timed(120, easing = Motion.Prompt) else Motion.timed(180)),
        exit = fadeOut(if (sheet.on) Motion.timed(out, (Sheet.ms(out, into, lead) - out).coerceAtLeast(0), LinearEasing) else Motion.timed(120, easing = Motion.Prompt)),
    ) {
        if (place) Box(Modifier.fillMaxSize().swallowTaps())
        else Box(Modifier.fillMaxSize().background(Palette.NightDeep.copy(alpha = if (opaque) 1f else 0.72f)).clickable(onClick = onBeside))
    }
    val rtl = isRtl
    // One growing out of a tile is made in the frame after the press: the dim answers the press alone, and in time.
    val next = rememberNextFrame(visible)
    AnimatedVisibility(
        visible && (next || !moving), screen,
        enter = if (side) sideIn(rtl) else EnterTransition.None,
        exit = if (side) sideOut(rtl) else ExitTransition.None,
    ) {
        val progress = if (moving) {
            val p = transition.animateFloat({
                if (targetState == EnterExitState.Visible) spring(dampingRatio = 0.86f, stiffness = 900f, visibilityThreshold = 0.002f) else Motion.timed(130, easing = Motion.Prompt)
            }, label = "panel-morph") {
                if (it == EnterExitState.Visible) 1f else 0f
            }
            ({ Motion.ahead(p.value, visible) })
        } else null
        val still = Motion.still
        // A small panel pops in over the screen.
        val fade = transition.animateFloat({ if (targetState == EnterExitState.Visible) Motion.timed(if (still) 100 else 150) else Motion.fade(90) }, label = "panel-fade") {
            if (it == EnterExitState.Visible) 1f else 0f
        }
        val pop = transition.animateFloat({
            if (still) snap() else if (targetState == EnterExitState.Visible) spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium) else Motion.timed(100)
        }, label = "panel-pop") { if (still) 1f else when (it) { EnterExitState.PreEnter -> 0.85f; EnterExitState.Visible -> 1f; EnterExitState.PostExit -> 0.95f } }
        // One that fills the screen changes places with it, as a page does ([Sheet]).
        val turning = transition.animateFloat({ if (targetState == EnterExitState.Visible || sheet.on) Motion.timed(Sheet.ms(out, into, lead), easing = Motion.Begun) else snap() }, label = "panel-turn") {
            if (it == EnterExitState.Visible) 1f else 0f
        }
        val turn = { Motion.ahead(turning.value, visible) }
        val away = HomeAway.here
        if (place) DisposableEffect(away) {
            val gone = { Sheet.cover(turn(), out, into, lead) }
            val come = { Sheet.content(turn(), out, into, lead) }
            away.by = gone; away.into = come
            onDispose { if (away.by === gone) away.by = null; if (away.into === come) away.into = null }
        }
        if (!visible && sheet.on) DisposableEffect(Unit) {
            val shown = { Sheet.content(turn(), out, into, lead) }
            Sheet.leaving += shown
            onDispose { Sheet.leaving -= shown }
        }
        val card = if (opaque) Palette.NightDeep else Palette.Card
        ProvideLayer(layer) {
            Box(
                Modifier.fillMaxSize()
                    .onFocusChanged { Layers.focusIn(layer, it.hasFocus) }
                    .onPreviewKeyEvent { !open && it.isNavKey() }
                    .trapFocus()
                    .menuBackdrop(blursBehindMenus)
                    .onSizeChanged { sheet.screen = it }
                    .drawBehind {
                        if (sheet.on && !place && turn() < 1f) sheet.plate(this, turn(), out, into, card, opaque)
                    },
            ) {
                Box(
                    if (side || moving) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer {
                        // A place's own tiles do the moving.
                        val s = if (place) 1f else if (sheet.on) Sheet.scale(turn(), out, into, lead) else pop.value
                        scaleX = s
                        scaleY = s
                        alpha = if (sheet.on) Sheet.content(turn(), out, into, lead) else Motion.ahead(fade.value, visible)
                    },
                ) {
                    CompositionLocalProvider(LocalBehindMenus provides blursBehindMenus, LocalSheet provides sheet) {
                        // Its buttons are the lower screen's, in front of the page's. One that writes none has the two
                        // every popup has, unless the details below still say what the buttons do (a folder).
                        KeyHints.Scope(KeyHints.OVERLAY, open = visible, withDetails = withDetails, front = front, fallback = if (!place && detailsCovered()) ({ AskHints() }) else null) { content(progress) }
                    }
                }
            }
        }
    }
}

/**
 * A popup that takes up (nearly) the whole screen is read as a page, so it comes and goes as one (PageTurn.kt): its
 * empty card first covers what is there, then what is on it appears; closing runs it backwards. The two are never
 * read over each other.
 */
@Stable
internal class Sheet {
    var screen by mutableStateOf(IntSize.Zero)
    /** The panel's own size, in the middle of the screen. */
    var panel by mutableStateOf(IntSize.Zero)
    /** Told rather than measured. */
    var whole by mutableStateOf<Boolean?>(null)

    val on: Boolean get() = whole ?: large

    /** It leaves next to nothing of the screen, however it came. */
    val large: Boolean get() = screen.width > 0 && panel.width >= screen.width * 0.8f && panel.height >= screen.height * 0.7f

    /** Its lower edge comes to within [foot] of the screen's. */
    fun reaches(foot: Float): Boolean = screen.height > 0 && panel.height > screen.height - foot * 2

    fun plate(scope: DrawScope, turn: Float, out: Int, into: Int, color: Color, edge: Boolean): Unit = with(scope) {
        val a = cover(turn, out, into)
        if (edge) { drawRect(color, alpha = a); return }
        val margin = PanelMargin.toPx() * 2
        val full = Size(size.width - margin, size.height - margin)
        val s = scale(turn, out, into)
        val box = (if (panel == IntSize.Zero) full else Size(panel.width.toFloat(), panel.height.toFloat())) * s
        drawRoundRect(color, Offset((size.width - box.width) / 2, (size.height - box.height) / 2), box, CornerRadius(30.dp.toPx() * s), alpha = a)
    }

    companion object {
        /** Sheets on their way out, by how much of each still shows: what opens in their place waits for it. */
        val leaving = mutableStateListOf<() -> Float>()

        /** How many are open: the top bar steps aside for them, or its icons show cut over the panel's edge. */
        var open by mutableIntStateOf(0)

        /** How many of any width come down to the home's dock: it steps aside, or it looks out from under their lower edge. */
        var low by mutableIntStateOf(0)
        val FOOT = 76.dp

        /** The panel's words start while the screen's still fade, both faint, so an empty card is never all there is to see. */
        fun lead(out: Int) = out / 3

        fun ms(out: Int, into: Int, lead: Int = lead(out)) = lead + into
        // Without motion (both lengths 0) a panel is there or it isn't.
        fun cover(turn: Float, out: Int, into: Int, lead: Int = lead(out)) = if (ms(out, into, lead) == 0) turn else (turn * ms(out, into, lead) / out.coerceAtLeast(1)).coerceIn(0f, 1f)
        fun content(turn: Float, out: Int, into: Int, lead: Int = lead(out)) = if (ms(out, into, lead) == 0) turn else ((turn * ms(out, into, lead) - lead) / into.coerceAtLeast(1)).coerceIn(0f, 1f)
        fun scale(turn: Float, out: Int, into: Int, lead: Int = lead(out)) = if (Motion.still) 1f else 1f - 0.03f * (1f - LinearOutSlowInEasing.transform(cover(turn, out, into, lead)))
    }
}

/**
 * How far the home's own things have gone while a place stands where they were (All apps): the background stays. The library
 * on the lower screen, there while an app has the upper one ([LocalLibraryGuest]), has its own: it comes and goes without the other.
 */
internal class HomeAway private constructor() {
    var by by mutableStateOf<(() -> Float)?>(null)
    /** How far the place's own things have come. */
    var into by mutableStateOf<(() -> Float)?>(null)

    companion object {
        private val own = HomeAway()
        private val guest = HomeAway()
        fun of(isGuest: Boolean) = if (isGuest) guest else own
        val here: HomeAway @Composable get() = of(LocalLibraryGuest.current)

        /** The middle of what the place was opened from, in the window. */
        var from: androidx.compose.ui.geometry.Offset? = null
    }
}

/** The screen a place can stand in for: gone all the way, it isn't drawn. */
@Composable
internal fun Modifier.awayForPlace(): Modifier {
    val away = HomeAway.here
    return graphicsLayer { alpha = 1f - (away.by?.invoke() ?: 0f) }
}

/** A home's dock: out of sight while a panel that comes down to it is open, and back as that closes. It keeps its place. */
@Composable
internal fun Modifier.underPanels(): Modifier {
    val a = androidx.compose.animation.core.animateFloatAsState(if (Sheet.low > 0) 0f else 1f, Motion.fade(if (Sheet.low > 0) 90 else 220), label = "dock-under-panel")
    return graphicsLayer { alpha = a.value }
}

/** The popup this is in, to tell it the panel's size. */
private val LocalSheet = staticCompositionLocalOf<Sheet?> { null }

/**
 * A popup row. Takes focus when its key was the last used, or [first] when nothing was. [glyph] puts an icon chip in
 * front; [onSide] makes its value a choice that Left and Right step back and forward through (A is [onClick]).
 * Give such a choice its [choices] (a few short words, [value] among them) and they all show, as a segmented track
 * with the value lit, instead of the value alone between arrows.
 */
@Composable
fun MenuRow(
    label: String, value: String?, key: String, first: Boolean, routeKey: String, color: Color = Palette.Mint,
    glyph: Glyph? = null, onSide: ((Int) -> Unit)? = null, choices: List<String>? = null, onClick: () -> Unit,
) {
    MenuItem(label, value, Modifier.remembersFocus(routeKey, key, first), color, glyph, onSide, choices, onClick)
}

/** A popup row that takes focus when [key] is the popup's focus [target]. */
@Composable
fun MenuRow(
    label: String, value: String?, key: String, routeKey: String, target: String?, color: Color = Palette.Mint,
    glyph: Glyph? = null, onSide: ((Int) -> Unit)? = null, choices: List<String>? = null, onClick: () -> Unit,
) {
    MenuItem(label, value, Modifier.takesFocus(routeKey, key, key == target), color, glyph, onSide, choices, onClick)
}

/** A popup row for something that can't be undone: it acts only when held until its ring fills (HoldConfirm.kt). */
@Composable
fun HoldMenuRow(label: String, key: String, routeKey: String, target: String?, color: Color = Palette.Peach, onConfirm: () -> Unit) {
    HoldButton(label, color, Modifier.fillMaxWidth().takesFocus(routeKey, key, key == target), onConfirm = onConfirm)
}

@Composable
private fun MenuItem(label: String, value: String?, focus: Modifier, color: Color, glyph: Glyph?, onSide: ((Int) -> Unit)?, choices: List<String>?, onClick: () -> Unit) {
    val at = choices?.indexOf(value) ?: -1
    // A few short words show as a track; a tap on one steps there.
    val track: (@Composable () -> Unit)? = if (choices == null || at < 0) null else ({
        SegmentTrack(choices, at, color, Modifier.width((choices.size * 84).dp.coerceAtMost(280.dp)), onPick = { i -> if (i != at) onSide?.invoke(i - at) })
    })
    RowButton(
        Answer(label, value.takeIf { track == null }, arrows = onSide != null, quiet = true, icon = glyph?.let { g -> { GlyphChip(g, color, size = it) } }, end = track),
        focus.sideSteps(onSide), color, wide = true, onClick = onClick,
    )
}

/**
 * A row's value in plain coloured words; with [cycles] it shows ◂ ▸, for a choice that Left and Right step through
 * ([sideSteps]).
 */
@Composable
internal fun ValueChip(value: String, color: Color, cycles: Boolean = false, modifier: Modifier = Modifier, maxWidth: Dp = 180.dp) {
    Row(
        modifier.widthIn(max = maxWidth).padding(horizontal = if (cycles) 4.dp else 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val arrow = color.copy(alpha = 0.6f)
        // The arrows point outwards on both sides; the row puts its start on the right in right to left.
        val rtl = isRtl
        if (cycles) Text(if (rtl) "▸" else "◂", Modifier.padding(end = 4.dp), style = MaterialTheme.typography.labelMedium, color = arrow)
        // "▸" and "›" (open a page) point towards the end, the left in right to left.
        val shown = if (!rtl) value else when (value) { "▸" -> "◂"; "›" -> "‹"; else -> value }
        FitText(shown, MaterialTheme.typography.labelMedium, Modifier.weight(1f, fill = false), color = color)
        if (cycles) Text(if (rtl) "◂" else "▸", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = arrow)
    }
}

/** Left and Right call [step] with -1 and 1 (a row whose value is a choice); without one they move the focus as usual. */
internal fun Modifier.sideSteps(step: ((Int) -> Unit)?): Modifier = if (step == null) this else onPreviewKeyEvent { e ->
    // Towards the start or the end, whichever side that is (Rtl.kt).
    val by = e.sideStep()
    if (by == 0) return@onPreviewKeyEvent false
    if (e.type == KeyEventType.KeyDown) { step(by); Sounds.move() }
    true
}

/** What hiding a game (or folder, or system) says, without giving a hidden game away in private mode. */
internal fun hiddenToast(): String = when {
    Privacy.enabled -> Tx.s(R.string.menus_hidden_away)
    Privacy.showHidden -> Tx.s(R.string.menus_hidden_still_shows)
    // It is gone from view, so the way back is Undo (Select, or a tap) or Start › Hidden, never a button on it.
    else -> Tx.s(R.string.menus_hidden_listed)
}

/**
 * Hide or Unhide for a folder or a whole system (under More…). Hiding takes everything inside with it, everywhere,
 * games added later included; while hidden games show, the folder stays, dimmed, with the hidden mark.
 */
fun hideAction(label: String, hidden: Boolean, undo: (() -> Unit)? = null, run: () -> Unit) = MenuAction("hidefolder", label, Glyph.Eye, Palette.Lavender, more = true) {
    run()
    Sounds.toggle(hidden)
    val said = if (hidden) Tx.s(R.string.menus_hidden_back) else hiddenToast()
    if (undo != null) Undo.offer(said, undo) else Toasts.show(said)
    Nav.focusTick++
}

/** Hide this game, or Unhide it: on its Y menu and in its edit screen. [after]: what goes with it (the menu closes, the game may be gone from under it). */
internal fun hideGameAction(g: Game, after: () -> Unit = {}): MenuAction {
    val hidden = Store.get(g.key).hidden
    // A game in a hidden folder stays hidden with it, whatever its own switch says.
    val byFolder = HiddenFolders.hides(g)
    return MenuAction("hide", Tx.s(if (hidden) R.string.menus_game_unhide else R.string.menus_game_hide), Glyph.Eye, Palette.Lavender,
        value = if (byFolder) Tx.s(R.string.menus_game_folder_hidden) else if (hidden) "✓" else null,
        help = if (byFolder) Tx.s(R.string.menus_game_folder_hidden_help) else null) {
        // The highlight goes to a neighbour; taken back, it is on the game again.
        val back = if (hidden) null else FocusMemory.backTo(g.key)
        Store.update(g.key) { it.copy(hidden = !hidden) }
        Sounds.toggle(hidden)
        Undo.offer(if (hidden) Tx.s(R.string.menus_hidden_back) else hiddenToast()) { Store.update(g.key) { it.copy(hidden = hidden) }; back?.invoke() }
        after()
    }
}

/**
 * What Y offers on a game after its first row (Play, Resume, Get), the same in the same order wherever the game is: the
 * icon grid's tile and every list, shelf and search result. [close] closes the menu, [back] opens it again (from the
 * rating), [edit] is Edit there, and [around] is how the games around it are sorted and shown, after all that is about
 * the game itself; null on the icon grid, whose tiles stand where they are put.
 */
@Composable
internal fun gameActions(g: Game, close: () -> Unit, back: () -> Unit, edit: () -> Unit, around: MenuAction?): List<MenuAction> {
    val meta = Store.get(g.key)
    // No box art yet (a game just added): Edit says so, since Find art is the first thing there.
    val noArt = remember(g.key, meta.box, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(g)?.ownBox(g) == null }
    // Only when the game has one (ROMs/manuals, or chosen in its edit screen): a row that opens nothing helps nobody.
    val manual = remember(g.key, io.github.zahakj.tandem.Manuals.version, meta.manual) { io.github.zahakj.tandem.Manuals.forGame(g) }
    /** Closes everything, search too, for a page of its own. */
    fun leaving(open: () -> Unit): () -> Unit = { close(); Nav.closeOverlays(); open() }
    val presents = if (NewWrap.has(g)) remember(NewWrap.wrapped) { NewWrap.waiting().size } else 0
    val ctx = LocalContext.current
    return buildList {
        // Two or more wait: all of them at once.
        if (presents > 1) add(MenuAction("unwrapall", Tx.s(R.string.tune_wrap_all), Glyph.GiftOpen, Palette.Peach, value = Tx.p(R.plurals.home_games_count, presents)) { leaving { NewWrap.all(ctx, g.key) }() })
        add(MenuAction("fav", Tx.s(if (meta.favorite) R.string.menus_game_unfavorite else R.string.menus_game_favorite), Glyph.Heart, Palette.Peach, value = if (meta.favorite) "♥" else favoriteButton()) { toggleFavorite(g) })
        // The statuses open in place, as the card's second level (LiftMenu.kt).
        add(StatusUi.group(g, close))
        add(RatingUi.action(g, back = back, close = close))
        if (SaveUi.offered) add(SaveUi.action(g, close))
        val queued = UpNext.contains(g)
        add(MenuAction("upnext", Tx.s(if (queued) R.string.menus_game_upnext_remove else R.string.menus_game_upnext_add), icon = TIcon.UpNext, color = Palette.Sky, value = if (queued) "✓" else null) { UpNext.toggle(g); close() })
        // On this week's board: other picks for its row, and Don't suggest this (WeekBoardUi.kt).
        addAll(weekMenuActions(g, close))
        add(MenuAction("notes", Tx.s(R.string.menus_game_notes), icon = TIcon.Notes, color = Palette.Mint, help = Tx.s(R.string.menus_game_notes_help), onClick = leaving { NotesUi.openFor(g) }))
        // How it was played, on a page of its own (PlayPageUi.kt).
        if (meta.playSeconds >= 60) add(MenuAction("played", Tx.s(R.string.playstory_open), Glyph.Clock, Palette.Sky, value = PlayPageText.time(meta.playSeconds), onClick = leaving { PlayPageUi.show(g) }))
        if (manual != null) add(MenuAction("manual", Tx.s(R.string.menus_game_manual), icon = TIcon.Book, color = Palette.Butter, value = io.github.zahakj.tandem.Manuals.kindOf(manual)?.label ?: Tx.s(R.string.menus_game_manual_pictures),
            help = Tx.s(R.string.menus_game_manual_help, io.github.zahakj.tandem.Manuals.shortPath(manual)), onClick = leaving { ManualUi.open(g) }))
        // A Steam game's achievements, once the Steam account is set.
        if (SteamUi.applies(g)) {
            val steam = io.github.zahakj.tandem.SteamAchievements.cached(g)
            add(MenuAction("steam", Tx.s(R.string.menus_game_achievements), Glyph.Trophy, Palette.Sky, value = steam?.takeIf { it.total > 0 }?.let { "${it.unlocked} / ${it.total}" },
                help = Tx.s(R.string.menus_game_achievements_help), onClick = leaving { AchievementsUi.showGame(g) }))
        }
        // A RetroAchievements game's list, once signed in; the count from what is already known.
        if (RaUi.applies(g)) {
            val ra = io.github.zahakj.tandem.RetroAchievements.cachedProgress(g)
            add(MenuAction("ra", Tx.s(R.string.menus_game_achievements), Glyph.Trophy, Palette.Butter, value = ra?.takeIf { it.total > 0 }?.let { "${it.earned} / ${it.total}" },
                help = Tx.s(R.string.menus_game_achievements_ra_help), onClick = leaving { AchievementsUi.showGame(g) }))
        }
        // The emulator it plays in, only when there is a choice, and once the game is on this device.
        if (g.remote == null) emulatorAction(g, quick = true)?.let(::add)
        // Over Edit, so that from the top Up is still how things around it look, and Up again Edit.
        add(hideGameAction(g, close))
        // Everything you change about the game, art first: Find art and what each screen shows lead its Art section.
        add(MenuAction("edit", Tx.s(R.string.grid_lift_edit), Glyph.Pencil, Palette.Lavender,
            value = if (noArt) Tx.s(R.string.menus_game_edit_no_art) else if (meta.lockedFields.isNotEmpty()) Tx.p(R.plurals.menus_game_edit_locked, meta.lockedFields.size) else null,
            help = Tx.s(R.string.menus_game_edit_help).takeIf { !ScreenRoles.oneScreen }, onClick = edit))
        around?.let(::add)
    }
}

/**
 * Y on a game: the game lifts out with a short list of what you do with it (play, favourite, status, Up next, its
 * notes, manual and achievements) and Edit game, which opens the game's edit screen (GameEdit.kt) where everything
 * you change about it lives: art (Find art, what each screen shows), details, emulator and screens, folders, hiding,
 * deleting. No More… page.
 */
@Composable
fun GameMenu() {
    val game = Nav.menuFor
    val ctx = LocalContext.current
    // Keep showing the last game while the menu animates away.
    val shown = rememberLatest(game)
    ActionMenuHost(game != null, onClose = { Nav.closeMenus() }) spec@{
        // One that has just come from the PC: the one on this device.
        val g = shown?.let { io.github.zahakj.tandem.remote.PcGames.here(it) ?: it } ?: return@spec null
        val meta = g.meta
        val routeKey = "menu:${g.key}"
        val runningIn = runningOf(g)
        val running = runningIn != null
        val actions = buildList {
            // On the PC and not here (ShopGet.kt): A gets it, or shows how far it is.
            if (g.remote != null) addAll(ShopUi.menuActions(g) { Nav.closeOverlays() })
            else add(MenuAction("play", Tx.s(if (running) R.string.menus_game_resume else R.string.menus_game_play), Glyph.Play, Palette.Mint) { Nav.closeOverlays(); Launcher.launch(ctx, g) })
            // Still open: closing it sits right under Resume, wherever the menu was opened from.
            if (runningIn != null) add(closeGameAction(ctx, runningIn) { Nav.closeMenus() })
            addAll(gameActions(
                g, close = { Nav.closeMenus() }, back = { FocusMemory.remember(routeKey + ":main", "myrating"); Nav.menuFor = g },
                edit = { GameEditor.edit(g); Nav.closeOverlays() },
                around = aroundAction(),
            ))
        }
        MenuSpec(routeKey, NewWrap.name(g), listOfNotNull(g.platform.name, g.said.year?.toString()).joinParts(), SystemColors.of(g.platform.id), actions) { GameArt(g) }
    }
}

/**
 * How the games around the one Y was pressed on are sorted and shown: their own page, or Customize alone where that is
 * all there is to say. None for a game found in Search or in the Journal: the list behind isn't what it stands in.
 */
private fun aroundAction(): MenuAction? {
    if (Nav.search || Places.open) return null
    // In a folder that is open over the home, that one.
    val t = targetOf(FolderPopup.route ?: Nav.route)
    return viewActions(t).singleOrNull()
        ?: MenuAction("view", Tx.s(R.string.menus_game_view), Glyph.Sort, Palette.Sky) { Nav.menuFor = null; Nav.openGroupMenu(t) }
}

/**
 * How the games of [t] (null: of this home) are sorted and shown, only what can be seen there: the order where games are
 * listed by it, the names where they stand under covers. Last, the part of Make it yours these games' look is in.
 */
internal fun viewActions(t: GroupTarget?): List<MenuAction> = buildList {
    val s = Store.settings
    val ordered = t is GroupTarget.Collection && t.id in ORDERED_COLLECTIONS
    // The homes show their own choice of games, but for the Library, which is every game in this order.
    if (if (t == null) s.look.homeLayout == "list" else t != GroupTarget.Genres) add(MenuAction(
        "sort", Tx.s(R.string.menus_group_sort), Glyph.Sort, Palette.Sky, value = if (ordered) Tx.s(R.string.menus_group_own_order) else s.sort.label,
        help = Tx.s(if (ordered) R.string.menus_group_own_order_help else R.string.menus_group_sort_help),
    ) {
        if (ordered) Toasts.show(Tx.s(R.string.menus_group_own_order_toast))
        else Store.updateSettings { it.copy(sort = SortOrder.entries[(it.sort.ordinal + 1) % SortOrder.entries.size]) }
    })
    // With a PC connected: every game, those here, or those on the PC (remote/).
    ShopUi.showAction()?.let(::add)
    if (t != null && t != GroupTarget.Genres && s.look.openView == "grid") add(MenuAction(
        "titles", Tx.s(R.string.menus_group_titles), Glyph.Text, Palette.Sky, value = onOff(s.showTitles), help = Tx.s(R.string.menus_group_titles_help),
    ) { Titles.setGameTitles(!s.showTitles) })
    val (spot, knob) = StudioPlan.looksOf(s.look.homeLayout, onHome = Nav.route == Route.Home && FolderPopup.route == null && ConsoleWorld.system == null, on = if (t != null) StudioPlan.On.Tile else Nav.menuOn)
    add(MenuAction("studio", Tx.s(R.string.studio_customize_this), Glyph.Sparkle, Palette.Accent) { Nav.closeMenus(); Studio.show(spot = spot, knob = knob, here = true) })
}

/** Title for a group menu's target. */
private fun targetTitle(t: GroupTarget?): String = when (t) {
    is GroupTarget.System -> listOfNotNull(Libraries.byId(t.platformId)?.platform?.name ?: Tx.s(R.string.menus_group_games), t.folder).joinToString(" › ")
    is GroupTarget.Collection -> Collections.byId(t.id)?.title ?: Tx.s(R.string.menus_group_collection)
    GroupTarget.Genres -> Tx.s(R.string.menus_group_genres)
    null -> Tx.s(R.string.menus_group_view)
}

private fun targetRoute(t: GroupTarget?): Route? = when (t) {
    is GroupTarget.System -> Route.System(t.platformId, t.folder)
    is GroupTarget.Collection -> Route.Collection(t.id)
    GroupTarget.Genres -> Route.Genres
    null -> null
}

/**
 * Y on a grid or on a system, folder or collection tile: open it, rescan, scrape or hide it, and how its games are
 * sorted and shown. Showing every hidden game is no matter of one of them: Start › Hidden and Settings have that.
 * The tile lifts out like the game menu.
 */
@Composable
fun GroupMenu() {
    val ctx = LocalContext.current
    val open = Nav.groupMenu
    // Remember what the menu was about while it animates away.
    val about = rememberLatest(if (open) listOf(Nav.groupTarget) else null)
    // The tiles of All systems have their name on them.
    val named = rememberLatest(if (open) Nav.route == Route.Systems else null) == true
    ActionMenuHost(open, onClose = { Nav.closeMenus() }) spec@{
        val list = about ?: return@spec null
        val t = list.firstOrNull()
        val route = targetRoute(t)
        val canOpen = route != null && route != Nav.route && route != FolderPopup.route
        val system = t as? GroupTarget.System
        val color = when (t) {
            is GroupTarget.System -> SystemColors.of(t.platformId)
            is GroupTarget.Collection -> Collections.byId(t.id)?.color ?: Palette.Lavender
            GroupTarget.Genres -> Palette.Sky
            null -> Palette.Lavender
        }
        val actions = buildList {
            if (canOpen && route != null) add(MenuAction("open", Tx.s(R.string.menus_group_open), Glyph.Play, Palette.Mint) {
                Nav.closeMenus()
                if (route is Route.System || route is Route.Collection) openFolder(route) else Nav.go(route)
            })
            if (system != null && system.folder == null) add(MenuAction("rescan", Tx.s(R.string.menus_group_rescan), Glyph.Refresh, Palette.Mint, value = if (LibraryScan.scanning) Tx.s(R.string.menus_group_looking) else null) {
                Nav.closeMenus(); LibraryScan.rescan(ctx)
            })
            // A game that is only an am start line, saved as a .launch file in the system's folder (CustomLaunch.kt).
            if (system != null && system.folder == null) add(MenuAction("addlaunch", Tx.s(R.string.menus_group_add_launch), Glyph.Link, Palette.Peach, more = true) {
                Nav.closeMenus(); addLaunchGame(ctx, system.platformId)
            })
            if (system != null) add(MenuAction("scrape", Tx.s(R.string.menus_group_scrape), Glyph.Download, Palette.Butter) {
                Nav.closeMenus()
                ScrapeUi.open(if (system.folder == null) ScrapeScope.System(system.platformId) else ScrapeScope.Folder(system.platformId, system.folder))
            })
            if (system != null && HiddenFolders.canHide(system.platformId, system.folder)) {
                val listed = HiddenFolders.listed(system.platformId, system.folder)
                val undo = { if (listed) HiddenFolders.hide(system.platformId, system.folder) else HiddenFolders.unhide(system.platformId, system.folder) }
                val label = when {
                    system.folder == null -> if (listed) R.string.menus_group_unhide_system else R.string.menus_group_hide_system
                    else -> if (listed) R.string.menus_group_unhide_folder else R.string.menus_group_hide_folder
                }
                add(hideAction(Tx.s(label), listed, undo) {
                    Nav.closeMenus()
                    if (listed) HiddenFolders.unhide(system.platformId, system.folder) else HiddenFolders.hide(system.platformId, system.folder)
                })
            }
            addAll(viewActions(t))
        }
        val art: TileArt = IconGrid.spot?.takeIf { sp ->
            when (t) {
                is GroupTarget.System -> sp.platformId == t.platformId && t.folder == null
                is GroupTarget.Collection -> sp.collectionId == t.id || sp.key == t.id
                GroupTarget.Genres -> sp.kind == TileKind.Genres
                null -> false
            }
        }?.art ?: when (t) {
            is GroupTarget.System -> systemTileArt(t.platformId, Libraries.byId(t.platformId)?.platform?.shortName ?: "?", color)
            GroupTarget.Genres -> TileArt.Tandem(TIcon.Genres, color)
            else -> TileArt.Tandem(TIcon.Star, color)
        }
        MenuSpec("groupmenu", targetTitle(t), Tx.s(R.string.menus_group_subtitle), color, actions, named = named) {
            // As large as the card gives it room, never larger: on a narrow screen the card is smaller than the tile was
            // drawn, and a letter tile showed a slice of its name.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().testTag("group-tile"), contentAlignment = Alignment.Center) {
                TileArtView(art, minOf(maxWidth, maxHeight, 120.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Confirm

data class ConfirmRequest(
    /** The words are asked for as they are drawn, so they follow a change of language. */
    val title: () -> String, val detail: () -> String, val yes: () -> String, val action: () -> Unit,
    /** An optional third choice between Cancel and [yes] ("Skip it this time"). */
    val alt: (() -> String)? = null, val altAction: () -> Unit = {},
    /** Something that can't be undone: [yes] acts only when held (HoldConfirm.kt). */
    val hold: Boolean = false,
    /** B or Cancel. Not called when the popup only goes away (Home, the app closing): then there was no answer. */
    val no: () -> Unit = {},
    /** Drawn between the title and [detail]: a list that is read row by row. */
    val body: (@Composable () -> Unit)? = null,
    /** A plain question with nothing to lose: [yes] isn't in the warning colour, and [no] says "Not now", as nothing is taken back. */
    val calm: Boolean = false,
) {
    val noWords: String get() = Tx.s(if (calm) R.string.start_not_now else R.string.menus_confirm_cancel)
}

/** The button Favorite is on, to learn it where it is chosen from a menu; null when it has none. */
internal fun favoriteButton(): String? =
    io.github.zahakj.tandem.data.ControllerStore.binding(io.github.zahakj.tandem.Command.Favourite)?.let { Prompts.bindingText(it, Store.settings.look.prompts) }

/** Favourites [g], or takes it out again, with its sound and an Undo: the Y menu's row and the Favourite button. */
internal fun toggleFavorite(g: Game) {
    val was = Store.get(g.key).favorite
    Store.update(g.key) { it.copy(favorite = !was) }
    if (was) Sounds.toggle(false) else Sounds.favorite()
    Undo.offer(Tx.s(if (was) R.string.menus_fav_removed else R.string.menus_fav_added)) { Store.update(g.key) { it.copy(favorite = was) } }
}

/** A small "are you sure?" popup for anything that can't be undone. Opens on Cancel, so a stray A is harmless. */
object Confirm {
    var request by mutableStateOf<ConfirmRequest?>(null)

    fun ask(title: () -> String, detail: () -> String, yes: () -> String, alt: (() -> String)? = null, altAction: () -> Unit = {}, no: () -> Unit = {}, body: (@Composable () -> Unit)? = null, calm: Boolean = false, action: () -> Unit) {
        FocusMemory.forget("confirm")
        request = ConfirmRequest(title, detail, yes, action, alt, altAction, no = no, body = body, calm = calm)
    }

    /** [ask] with words that are what they are. */
    fun ask(title: String, detail: String, yes: String, alt: String? = null, altAction: () -> Unit = {}, action: () -> Unit) =
        ask({ title }, { detail }, { yes }, alt?.let { { it } }, altAction, action = action)

    /**
     * For something that can't be undone: the popup opens on [yes], which acts only once A (or a finger) has been
     * held down until its ring fills, so a stray press does nothing. B or Cancel backs out.
     */
    fun hold(title: () -> String, detail: () -> String, yes: () -> String, action: () -> Unit) {
        FocusMemory.forget("confirm")
        FocusMemory.remember("confirm", "yes")
        request = ConfirmRequest(title, detail, yes, action, hold = true)
    }

    fun close() { request = null; Nav.focusTick++ }

    /** B or Cancel. */
    fun back() { val r = request; close(); r?.no?.invoke() }
}

@Composable
fun ConfirmOverlay() {
    val req = Confirm.request
    val shown = rememberLatest(req)
    InterceptButtons(req != null) { true }
    OverlayPanel(req != null, onClose = { Confirm.back() }) {
        val r = shown ?: return@OverlayPanel
        // The other screen has the page's buttons, which do nothing while this asks.
        if (req != null) HintsBelow.Show(ownsA = true) { ConfirmHints(r) }
        val target = rememberFocusTarget("confirm", listOfNotNull("no", "alt".takeIf { r.alt != null }, "yes"))
        // The lower screen's row says Cancel (or Not now) as the popup does, not the Back every popup has.
        PanelSurface(Modifier.width(if (r.body != null) 680.dp else if (r.alt != null) 560.dp else 470.dp), buttons = if (KeyHints.here) null else ({ ConfirmHints(r) })) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (r.body != null) 6.dp else 8.dp)) {
                val body = r.body
                if (body != null) {
                    // A list to be read has the height: Pip stands beside the question, and the words begin where the rows do.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pip(32.dp, mood = 2)
                        Text(r.title(), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    // The answers are always whole: with large text the list scrolls above them.
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        body()
                        Text(r.detail(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Pip(60.dp, mood = 2)
                    Text(r.title(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(r.detail(), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
                @Composable fun answers(each: Modifier) {
                    PillButton(r.noWords, Palette.Mint, each.takesFocus("confirm", "no", target == "no")) { Confirm.back() }
                    if (r.alt != null) PillButton(r.alt.invoke(), Palette.Lavender, each.takesFocus("confirm", "alt", target == "alt")) {
                        Confirm.close()
                        r.altAction()
                    }
                    if (r.hold) HoldButton(r.yes(), Palette.Peach, each.takesFocus("confirm", "yes", target == "yes")) {
                        Confirm.close()
                        r.action()
                    } else PillButton(r.yes(), if (r.calm) Palette.Sky else Palette.Peach, each.takesFocus("confirm", "yes", target == "yes")) {
                        Confirm.close()
                        r.action()
                    }
                }
                if (r.body != null) SideButtons(Modifier.padding(top = 2.dp)) { answers(Modifier.weight(1f)) }
                else RowButtons(Modifier.padding(top = 8.dp)) { answers(Modifier) }
                // Swapped, the other screen has the Journal's or Achievements' art and says no buttons: here too then.
                val here = ScreenRoles.alone || ScreenRoles.libraryOnBottom && (JournalUi.open || AchievementsUi.open)
                if (here && r.body == null) FitHints(Modifier.padding(top = 6.dp)) { ConfirmHints(r) }
            }
        }
    }
}

@Composable
private fun ConfirmHints(r: ConfirmRequest) {
    ChooseHint()
    ButtonHint("B", r.noWords, Palette.Lavender, onClick = { Confirm.back() })
}

// ---------------------------------------------------------------------------------------------------------------
// Search

/** The search text stays between visits; Clear (or X) empties it. */
object SearchState {
    /** What typing finds [g] by: its title, and an arcade set's other names and its file's short one. */
    fun words(g: Game): String = io.github.zahakj.tandem.data.ArcadeNames.of(g)?.let { n -> (listOf(g.title) + n.names + n.set).joinToString(" ") } ?: g.title

    var query by mutableStateOf("")
    /** Whether the results (rather than the keyboard) were used last, so focus goes back to the right side. */
    var inResults by mutableStateOf(false)
    /** The filters (SearchFilters.kt): kept for the session, like the text. */
    var filter by mutableStateOf(io.github.zahakj.tandem.data.SearchFilter())
    /** Whether the filter row holds the focus (it counts as the results' side too). */
    var inFilters by mutableStateOf(false)
    /** The Library was just put on, or a game in it asked for: a row gets the highlight, though a chip may be given it on the way. */
    var toRow = false
    /** The chip whose sheet of values is open. */
    var sheet by mutableStateOf<io.github.zahakj.tandem.data.SearchFilter.Chip?>(null)

    /** Find in a layout's group: only these games (by key), and A goes to the game there instead of playing it. */
    var only by mutableStateOf<Set<String>?>(null)
        private set
    /** The group Find searches, named over the results. */
    var scope by mutableStateOf<String?>(null)
        private set
    private var jump: ((Game) -> Unit)? = null

    /**
     * Opens search as Find for a layout's group ([games], called [name]): fresh letters and filters, the group's games
     * only, and A on a result hands it to [goTo] (the layout highlights it) instead of starting it.
     */
    fun find(name: String, games: List<Game>, goTo: (Game) -> Unit) {
        query = ""
        filter = io.github.zahakj.tandem.data.SearchFilter()
        only = games.mapTo(HashSet()) { it.key }
        scope = name
        jump = goTo
        Nav.search = true
    }

    /** A on a result: Find goes to it, plain search plays it. */
    fun pick(ctx: android.content.Context, g: Game) {
        val to = jump
        Selection.leaveBeneath()
        Nav.closeOverlays()
        if (to != null) { to(g); Sounds.select() } else Launcher.launch(ctx, g)
    }

    /** Search closed: Find's group is forgotten, so X elsewhere searches everything again. */
    fun reset() { only = null; scope = null; jump = null }
}

/** The most results shown at once; the count says how many there are in all. */
private const val SEARCH_SHOWN = 200

/**
 * The results want the highlight only while they are what is used. Without this the one you left upwards took it back from
 * the filters: a popup's item goes by what was highlighted last (takesFocus), and that was still itself.
 */
internal val resultsAsk = { SearchState.inResults && !SearchState.inFilters }

/** One game with its title prepared for matching, and what the filters look at. */
private class Searchable(val game: Game, val text: String, val view: io.github.zahakj.tandem.data.SmartGame)

/** X anywhere: a controller-friendly keyboard on the left, live results on the right. */
@Composable
fun SearchOverlay() {
    val ctx = LocalContext.current
    val open = Nav.search
    // X deletes a letter and Y opens the game menu for the highlighted result, while search is on top.
    val typing = open && Nav.menuFor == null && Nav.groupMenu.not() && TextEntry.request == null && !GameEditor.isOpen && SearchState.sheet == null && ArtSetup.sheet == null
    KeyHold.Deletes(typing)
    InterceptButtons(typing) { b ->
        when (b) {
            Button.X -> SearchState.query = SearchState.query.dropLast(1)
            Button.R2, Button.SidePanel -> if (!SearchState.inResults) SearchState.query = spaced(SearchState.query)
            Button.Y -> (Selection.current as? Selected.GameItem)?.takeIf { SearchState.inResults && !SearchState.inFilters }?.let { Nav.openMenu(it.game) }
            // L1 / R1 move along the filter row while it has the focus.
            Button.L1, Button.R1 -> if (SearchState.inFilters) SearchFilters.move(if (b == Button.R1) 1 else -1)
            else -> if (SearchState.inResults && StoryReader.game == null) itemCommand(b)
        }
        true
    }
    LaunchedEffect(open) { if (open) { SearchState.inResults = false; SearchState.inFilters = false } else SearchState.reset() }
    val showHidden = Privacy.view
    val libs = Libraries.all
    // Asked for while it shows: put away, it is not told of every game that changes.
    val meta = if (open) Store.meta else null
    val only = SearchState.only
    val index = remember(libs, meta, io.github.zahakj.tandem.data.OwnStore.data, showHidden, open, only) {
        if (!open) emptyList() else {
            val tidied = HashMap<String, String>()
            Collections.visibleGames().let { all -> if (only == null) all else all.filter { it.key in only } }.map { Searchable(it, normalize(SearchState.words(it)), Collections.filterView(it, tidied)) }
        }
    }
    // Made once per index, not on every letter typed (the filter row keys its own work on the list it gets).
    val indexGames = remember(index) { index.map { it.game } }
    val indexViews = remember(index) { index.map { it.game to it.view } }
    // A touch beside it closes it only while nothing is typed.
    Scrim(open, onClose = { Nav.closeOverlays() }, blursBehindMenus = true, whole = true, onBeside = { if (SearchState.query.isEmpty()) Nav.closeOverlays() }) {
        val query = SearchState.query
        val q = normalize(query)
        val filter = SearchState.filter
        // The typed text and the filters together; with nothing typed, the filters alone browse the library.
        val finding = SearchState.only != null
        val (results, total) = remember(q, index, filter, finding) {
            // Find in a layout's group with nothing typed shows the whole group, by name, to browse.
            if (finding && q.isEmpty() && !filter.active) index.map { it.game }.sortedBy { it.title.lowercase() }.let { it.take(SEARCH_SHOWN) to it.size }
            else io.github.zahakj.tandem.data.SearchFilter.results(index, q, filter, SEARCH_SHOWN, { it.text }, { it.view }).let { (l, n) -> l.map { it.game } to n }
        }
        // Systems, apps and settings that match too, as chips above the games (QuickFind.kt); not while finding in a group.
        val finds = rememberQuickFinds(q).takeIf { !finding }.orEmpty()
        // Asked for a length: whether times are known, or on their way.
        val times = remember(index) { index.map { it.view } }.let { GameTimes.ask(filter, q, it) }
        val offer = times == GameTimes.Ask.Offer
        // The bottom screen previews the first match while typing.
        LaunchedEffect(results) {
            if (!SearchState.inResults) results.firstOrNull()?.let { Selection.current = Selected.GameItem(it) }
        }
        LaunchedEffect(results.isEmpty() && finds.isEmpty(), offer) { if (results.isEmpty() && finds.isEmpty() && !offer && !SearchState.inFilters) SearchState.inResults = false }
        // B in the results goes back to the keyboard first.
        BackHandler(enabled = open && SearchState.inResults && Nav.menuFor == null) {
            SearchState.inResults = false; SearchState.inFilters = false
            // The highlight goes with it. Before the tick: the results are asked for their target again with it.
            FocusMemory.forget("search:results")
            Nav.focusTick++
        }
        val layout = remember(Lang.revision.intValue) { KeyLayout.search(keyTag) }
        val keyTarget = rememberFocusTarget("search", layout.focusKeys)
        val resultKeys = listOfNotNull(GameTimes.KEY.takeIf { offer }) + finds.map { it.key } + results.map { it.key }
        val resultTarget = rememberFocusTarget("search:results", resultKeys)
        val alone = ScreenRoles.alone
        val keyHints: @Composable RowScope.() -> Unit = {
            ButtonHint("X", Tx.s(R.string.menus_keyboard_delete), Palette.Peach)
            ButtonHint("R2", Tx.s(R.string.menus_keyboard_space), Palette.Mint)
            if (resultKeys.isNotEmpty()) ButtonHint("◀▶", Tx.s(R.string.menus_search_results), Palette.Sky)
            ButtonHint("B", Tx.s(R.string.common_close), Palette.Lavender)
        }
        val resultHints: @Composable RowScope.() -> Unit = {
            if (SearchState.inFilters) {
                ButtonHint("L1 R1", Tx.s(R.string.menus_search_filter_move), Palette.Sky)
                ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
            } else {
                // What is highlighted now says what A does; the target stays where the highlight was when it last came here.
                val lit = Selection.current
                ButtonHint("A", (lit as? Selected.Setting)?.action ?: (lit as? Selected.GameItem)?.game?.let(ShopWords::press) ?: Tx.s(if (SearchState.only != null) R.string.menus_search_go_to else R.string.menus_search_play), Palette.Mint)
                if (lit is Selected.GameItem) ButtonHint("Y", Tx.s(R.string.menus_search_options), Palette.Butter, glyph = Glyph.Menu)
            }
            ButtonHint("B", Tx.s(R.string.menus_search_keys), Palette.Lavender)
        }
        Column(Modifier.fillMaxSize().padding(PanelMargin).clip(RoundedCornerShape(26.dp)).background(Palette.Card).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Row(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.width(SearchKeysWidth).onFocusChanged { if (it.hasFocus) SearchState.inResults = false }) {
                Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.NightDeep).padding(12.dp)) {
                    if (query.isEmpty()) {
                        Text(SearchState.scope?.let { Tx.s(R.string.menus_search_find_in, it) } ?: Tx.s(R.string.menus_search_prompt), style = MaterialTheme.typography.titleLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        TailText("⌕ $query", Palette.Text)
                    }
                }
                Spacer(Modifier.height(4.dp))
                SearchKeys(layout, "search", keyTarget.takeIf { !SearchState.inResults }, Palette.Mint, query) { SearchState.query = it }
                // With the screens swapped the results' too: the results are narrow there, and cut them.
                if (!alone && (!SearchState.inResults || ScreenRoles.libraryOnBottom)) KeyHints.Show(open = open, hints = if (SearchState.inResults) resultHints else keyHints)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                // The filters, above the results; Up from the first row of results reaches them.
                val chips = rememberRowFocus()
                SearchFilterRow(indexGames, SearchState.inFilters, chips, find = true)
                Box(Modifier.weight(1f).fillMaxWidth().testTag("search-found").upToFilters(chips)) {
                val onTimes = Modifier.onFocusChanged { if (it.hasFocus) { SearchState.inResults = true; SearchState.inFilters = false; GameTimes.highlighted() } }
                    .takesFocus("search:results", GameTimes.KEY, SearchState.inResults && !SearchState.inFilters && resultTarget == GameTimes.KEY, resultsAsk)
                if (results.isEmpty() && finds.isEmpty() && times != GameTimes.Ask.None) TimesNote(times, whole = true, Modifier.align(Alignment.Center), onTimes)
                else if (results.isEmpty() && finds.isEmpty()) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Pip(70.dp, mood = if (q.isEmpty() && !filter.active) 0 else 2)
                        Text(
                            when {
                                q.isNotEmpty() -> Tx.s(R.string.menus_search_none, query.trim())
                                filter.active -> Tx.s(R.string.menus_search_filter_none)
                                else -> Tx.s(R.string.menus_search_empty)
                            },
                            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (q.isNotEmpty()) Text(Tx.s(R.string.menus_search_accents), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        if (q.isEmpty() && !filter.active) Text(Tx.s(R.string.menus_search_filter_tip), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center)
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        val grid = rememberLazyGridState()
                        val inGrid = SearchState.inResults && !SearchState.inFilters
                        val byLength = GameTimes.asked(filter, q)
                        // Another question starts at the top: the list held on to what stood first, and "Get the times" came in over it unseen.
                        LaunchedEffect(q, filter, times != GameTimes.Ask.None) { if (!inGrid) grid.scrollToItem(0) }
                        LazyVerticalGrid(
                            GridCells.Adaptive(92.dp), Modifier.weight(1f).fadingEdges(grid).onFocusChanged { if (it.hasFocus) { SearchState.inResults = true; SearchState.inFilters = false } },
                            state = grid,
                            // Room on every side, so the highlighted result (which grows) is never cut off at the top;
                            // rows scrolled past fade out instead of being cut.
                            contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (times != GameTimes.Ask.None) item(GameTimes.KEY, span = { GridItemSpan(maxLineSpan) }) { TimesNote(times, whole = false, focus = onTimes) }
                            if (finds.isNotEmpty()) {
                                item("quickfind", span = { GridItemSpan(maxLineSpan) }) { QuickFindRow(finds, "search:results", inGrid, resultTarget) }
                            }
                            items(results, key = { it.key }) { g ->
                                GameCard(
                                    g, Modifier.aspectRatio(0.8f).takesFocus("search:results", g.key, inGrid && resultTarget == g.key, resultsAsk),
                                    onFocus = { Selection.current = Selected.GameItem(g) },
                                    onClick = { SearchState.pick(ctx, g) }, titles = TitleSpot.Picker,
                                    note = if (byLength) GameTimes.words(g, left = filter.left != null) else null,
                                )
                            }
                        }
                        if (inGrid) {
                            // The chips are one grid item above the games.
                            val at = resultKeys.indexOf(resultTarget)
                            // Over them: what is said of the times, then the chips, one item each.
                            val said = if (times != GameTimes.Ask.None) 1 else 0
                            val i = at - (if (offer) 1 else 0)
                            // On the first of what was found the top shows too: with one small screen the running bar stood just over the edge.
                            KeepInView(grid, if (at < 0) at else if (i <= 0) 0 else if (i < finds.size) said else i - finds.size + said + (if (finds.isEmpty()) 0 else 1))
                        }
                        // How many games match in all (the grid shows the first SEARCH_SHOWN).
                        val count = @Composable { Text(Tx.p(if (total > results.size) R.plurals.menus_search_matches_more else R.plurals.menus_search_matches, total), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1) }
                        // Find: the group it searches and the count, on a line of their own (beside the hints they pushed B out).
                        SearchState.scope?.let {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(it, style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                count()
                            }
                        }
                        // With one screen the buttons stand along the foot of the whole card.
                        if (alone) {
                            if (SearchState.scope == null) Box(Modifier.padding(horizontal = 18.dp)) { CountAndSource(if (byLength) GameTimes.sources(results) else "", count) }
                        } else Row(Modifier.padding(horizontal = 18.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.weight(1f)) { CountAndSource(if (byLength) GameTimes.sources(results) else "") { if (SearchState.scope == null) count() } }
                            if (!ScreenRoles.libraryOnBottom) resultHints()
                        }
                    }
                }
                }
            }
        }
            // What the buttons do where the highlight is: the keys or the results.
            if (alone) FitHints(Modifier.padding(top = 8.dp), if (SearchState.inResults) resultHints else keyHints)
        }
    }
    // A chip's values (SearchFilters.kt), over the search.
    // Library has its own while search is closed (LibraryHome.kt).
    if (open) SearchFilterSheet(indexViews)
}

/**
 * Up out of what was found goes to the filters over it. Left to whatever is nearest, it went to the keyboard's 0 where the
 * keys stand closer than the chips (one screen).
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.upToFilters(row: RowFocus): Modifier =
    focusProperties { exit = { d -> if (d == FocusDirection.Up) SearchFilters.entry(row) else FocusRequester.Default } }.focusGroup()

/** One line of text that always shows its end (the latest letters typed), scrolling the start out of view. */
@Composable
fun TailText(text: String, color: Color, caret: Boolean = true) {
    val scroll = rememberScrollState()
    LaunchedEffect(text, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    // Typed text runs its own way: a login reads left to right in an Arabic Tandem too, with the caret after its last letter.
    val ways = text.map { Character.getDirectionality(it) }
    val way = when (ways.firstOrNull { it == Character.DIRECTIONALITY_LEFT_TO_RIGHT || it == Character.DIRECTIONALITY_RIGHT_TO_LEFT || it == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }) {
        null -> if (text.any { it.isDigit() }) LayoutDirection.Ltr else LocalLayoutDirection.current
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> LayoutDirection.Ltr
        else -> LayoutDirection.Rtl
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        CompositionLocalProvider(LocalLayoutDirection provides way) {
            Row(Modifier.horizontalScroll(scroll, enabled = false), verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1, softWrap = false)
                if (caret) Text("▏", style = MaterialTheme.typography.titleLarge, color = Palette.Mint, maxLines = 1)
            }
        }
    }
}

private val MARKS = Regex("\\p{Mn}+")
private val SPACES = Regex(" +")

/** "Pokémon: Let's Go!" -> "pokemon let s go": accents dropped, punctuation turned into spaces. */
fun normalize(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
        .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").replace(SPACES, " ").trim()

/** Play time, the same everywhere: "1 min", "45 min", "2 h 5 min". */
fun formatPlayLong(seconds: Long): String {
    val m = seconds / 60
    return when {
        m < 1 -> Tx.s(R.string.menus_time_long_under)
        m < 60 -> Tx.p(R.plurals.menus_time_long_minutes, m.toInt())
        m % 60 == 0L -> Tx.p(R.plurals.menus_time_long_hours, (m / 60).toInt())
        else -> (m / 60).toInt().let { h -> Tx.p(R.plurals.menus_time_long_hours_minutes, h, h, (m % 60).toInt()) }
    }
}

/**
 * Adds a game to system [platformId] that is only an am start line (CustomLaunch.kt): asks its name, then the line,
 * checks the line, and saves it as `<name>.launch` in the system's first folder, then looks for games again. For a
 * game installed inside an app (an Azahar title whose ROM is gone), or any app Tandem should start as a game.
 */
fun addLaunchGame(ctx: android.content.Context, platformId: String) {
    val dir = io.github.zahakj.tandem.Libraries.byId(platformId)?.folders?.firstOrNull { it.isDirectory }
    if (dir == null) { Toasts.show(Tx.s(R.string.menus_group_add_launch_no_folder)); return }
    TextEntry.ask({ Tx.s(R.string.menus_group_add_launch_name) }) { typed ->
        val title = typed.trim()
        val name = io.github.zahakj.tandem.CustomLaunch.fileName(title) ?: return@ask
        val file = java.io.File(dir, name)
        if (file.exists()) { Toasts.show(Tx.s(R.string.menus_group_add_launch_exists, title)); return@ask }
        TextEntry.ask({ Tx.s(R.string.menus_group_add_launch_line, title) }) ask2@{ line ->
            val text = line.trim()
            if (text.isEmpty()) return@ask2
            val p = io.github.zahakj.tandem.CustomLaunch.parse(text, ctx.packageName)
            if (p is io.github.zahakj.tandem.CustomLaunch.Parsed.Bad) {
                Toasts.show(io.github.zahakj.tandem.CustomLaunch.explain(p)); Sounds.error(); return@ask2
            }
            val saved = runCatching { file.writeText(text + "\n") }.isSuccess
            if (!saved) { Toasts.show(Tx.s(R.string.menus_group_add_launch_failed, name)); return@ask2 }
            Toasts.show(Tx.s(R.string.menus_group_add_launch_done, title))
            Sounds.confirm()
            LibraryScan.rescan(ctx)
        }
    }
}
