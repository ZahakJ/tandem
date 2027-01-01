package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.byOnceDescending
import io.github.zahakj.tandem.ui.setup.Setup
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.HiddenItem
import io.github.zahakj.tandem.HiddenItems
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Screensaver
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Date

/*
 * Start: a panel that folds open from the left, instead of the whole of Settings. Pip sits big on
 * the blurred screen beside it (blinking, glancing about), so the menu keeps its whole height; the rows unfold one after another like a folded strip of paper; New and Sort
 * open their own page inside the panel. Start is for going places and acting on the home screen, short enough to
 * fit without scrolling; device switches (brightness, radios, Battery saver, the screensaver) are the quick
 * settings' (QuickPanel.kt), and Settings opens Settings. B goes back a page or folds it all away again (rows fold up
 * in reverse, then the panel slides out). The screen behind blurs and dims. D-pad only, focus stays inside. Works in
 * every home layout and on every screen outside Settings (where Start still goes back out).
 */

object StartMenu {
    /** The id of the main page's first row, Make it yours. */
    const val STUDIO = "studio"
    /** The id of the song that is on, over everything else while there is one. */
    const val MUSIC = "music"
    var open by mutableStateOf(false)
        private set
    /**
     * True once the panel has finished sliding in and unfolding its rows. Work that the open leads to (its other
     * pages, Settings composed ahead, a fresh memory line) waits for it: composed mid-slide it dropped frames there.
     */
    var settled by mutableStateOf(false)
        internal set

    /**
     * Drawing the panel once ahead, invisibly, a part at a time (0 not; see [PrimeStage]): the GPU compiles its shaders
     * then rather than on the first open after an install or update, when that took 50 ms frames mid-slide. A part a
     * frame, to spread the compiling over several while Tandem sits idle; the GPU's cache keeps them after.
     */
    val priming: Int get() = if (changed) 0 else stage
    private var stage by androidx.compose.runtime.mutableIntStateOf(0)
    internal var primed = false
        private set

    /**
     * The home isn't drawn as its screens were recorded: Make it yours and the layout try-on draw it smaller, with things
     * of their own over it. The cover would put the plain home back over the panel's strip, cut straight down its edge.
     * Read wherever [priming] is, so the panel and its cover go in the very frame either opens.
     */
    internal val changed: Boolean get() = Studio.open || LayoutSwitch.open

    /**
     * Whether the panel drawn ahead on [slot] can be hidden whole: the screens and the wallpaper are recorded (Android 12
     * and up, menuBackdrop and recordWallpaper), and the wallpaper is drawn by Tandem itself. A video wallpaper plays on
     * a surface of its own under the window, which no cover drawn in the window can put back: not drawn ahead then, and
     * the first open is only slower.
     */
    private fun coverable(slot: ScreenSlot): Boolean {
        if (ActionMenu.screens == null || ActionMenu.wallpapers[slot] == null) return false
        val look = Store.settings.look
        val key = wallpaperKey(slot, look.wallTop, look.wallBottom, Themes.live)
        return !(key.startsWith("file:") && isVideoKey(key))
    }

    /** The step to go on from after a press stopped it. */
    private var reached = 0

    /**
     * Draws the panel ahead once per process (see [priming]), and Settings with it when [settings]. False when a press
     * stopped it, to go on once Tandem is idle again; true when there is nothing more to draw. Cancelled by Start.
     */
    internal suspend fun prime(still: Boolean, slot: ScreenSlot, settings: Boolean): Boolean {
        if (primed || changed || !coverable(slot)) return true
        val since = io.github.zahakj.tandem.Idle.last
        try {
            while (reached < PrimeStage.entries.size) {
                val part = PrimeStage.entries[reached]
                // The wallpaper turned into one the cover can't hide meanwhile: left for the first open instead.
                if (changed || !coverable(slot)) return true
                if (part == PrimeStage.Turning && still || part.settings >= 0 && !settings) { reached++; continue }
                stage = part.ordinal + 1
                // The blur behind it and the dim, just past where they start to show (menuBackdrop draws from 0.02), the
                // panel left out (nothing covers it then).
                if (part == PrimeStage.Behind) ActionMenu.panelDepth.floatValue = 0.021f
                repeat(2) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (io.github.zahakj.tandem.Idle.last != since) return false
                }
                reached++
            }
            primed = true
            return true
        } finally {
            stage = 0
            if (!open) ActionMenu.panelDepth.floatValue = 0f
        }
    }

    /** The page inside the panel: null for the main one, "new", "sort" or "hidden". */
    var page by mutableStateOf<String?>(null)

    /** The highlighted row on the Hidden page, for Y and the hints. */
    var hiddenFocus by mutableStateOf<String?>(null)
    /** What the details screen showed before the Hidden page took it over, to give back when the page goes. */
    private var selectionBefore: Selected? = null

    fun openHidden() {
        FocusMemory.forget("$ROUTE:hidden")
        selectionBefore = Selection.current
        hiddenFocus = null
        page = "hidden"
    }

    fun leftHidden() {
        selectionBefore?.let { Selection.current = it }
        selectionBefore = null
    }

    fun show() {
        if (open) { close(); return }
        page = null
        leftFor = false
        // While music is on, Start opens on it: one more press has its controls.
        if (io.github.zahakj.tandem.music.Album.on) FocusMemory.remember("$ROUTE:main", MUSIC)
        open = true
        Sounds.select()
    }

    fun close() {
        if (!open) return
        open = false
        Nav.focusTick++
    }

    /**
     * Closed by [go]: something opens in its place. Pip and the time beside the panel go at once then, not with the
     * rows folding up, which drew them over the page just opened for a moment.
     */
    var leftFor by mutableStateOf(false)
        private set

    /** Closes the panel and then does [then] (opening another popup or screen). */
    fun go(then: () -> Unit) { leftFor = true; open = false; then() }

    /**
     * A tool opened from Start › Tools ([go]), with where it was opened from: B back from it opens Start there again,
     * on that tool, so the next one is a move away (StartPanel watches for the way back).
     */
    var toolReturn by mutableStateOf<Pair<Route, String>?>(null)
        internal set

    fun goTool(id: String, then: () -> Unit) { toolReturn = Nav.route to id; go(then) }

    /** Home was pressed or a game started: whoever left the tool that way did not go back, and wants the home. */
    fun forgetTool() { toolReturn = null }

    /** Back from tool [id]: Start opens on its Tools page with [id] highlighted, and B from there lands on Tools. */
    internal fun backToTool(id: String) {
        leftFor = false
        FocusMemory.remember("$ROUTE:tools", id)
        FocusMemory.remember("$ROUTE:main", "tools")
        page = "tools"
        open = true
    }

    const val ROUTE = "start"
}

/** What is drawn at each step of [StartMenu.prime]. [settings]: the step of [SettingsAhead], -1 for the panel's own. */
internal enum class PrimeStage(val settings: Int = -1) {
    /** The card, its shadow, Pip and the time, the hints. */
    Card,
    /** The rows, unfolded. */
    Rows,
    /** The highlighted row's glow and ring. */
    Glow,
    /** The rows halfway through unfolding, turned in 3D. */
    Turning,
    /** The first Settings screen (SettingsAhead.kt): a part at a time, under the same cover, once per install. */
    Settings0(0), Settings1(1), Settings2(2), Settings3(3), Settings4(4), Settings5(5), Settings6(6), Settings7(7),
    /** The blur and the dim behind the panel. */
    Behind,
}

private val primeStage: PrimeStage? get() = StartMenu.priming.takeIf { it > 0 }?.let { PrimeStage.entries[it - 1] }

/** An eighth wider since Pip moved beside it; rows, icons and words scale to match ([RowScale]). */
private val PanelWidth = 312.dp

/** Room around the panel's rows for a focused row's halo (4 dp) and growth (2%). */
private val RowRoom = 12.dp

/** A row's height: roomy when there is space, never under the compact one (StartPage). */
private val RowMax = 45.dp
private val RowMin = 33.dp
private val RowGap = 1.dp
/** The hairline between groups, with its space above and below. */
private val HairlineHeight = 7.dp

@Composable
fun StartPanelHost() {
    val ctx = LocalContext.current
    val slot = LocalScreenSlot.current
    val open = StartMenu.open
    var visible by remember { mutableStateOf(false) }
    val slide = remember { Animatable(0f) }
    val unfold = remember { Animatable(0f) }
    val still = !Flair.entering
    // Composed ahead (below), and kept composed once it has been open: closing used to throw the panel away unless
    // Tandem had sat idle 4 s first, so opening it again soon after built it all over in the frame Start was pressed.
    var warm by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) {
            visible = true
            if (!LayoutSwitch.open) warm = true
            val s = launch { slide.animateTo(1f, if (still) tween(0) else spring(0.8f, 420f)) }
            val u = launch { unfold.animateTo(1f, if (still) tween(0) else tween(620, easing = LinearEasing)) }
            s.join(); u.join()
            StartMenu.settled = true
        } else if (visible) {
            StartMenu.settled = false
            // Fold the rows away (last first), then slide the panel out.
            launch { unfold.animateTo(0f, if (still) tween(0) else tween(230, easing = LinearEasing)) }
            // No pause before it moves: the panel starts leaving on the next frame, folding as it goes.
            slide.animateTo(0f, if (still) tween(0) else tween(200, easing = FastOutLinearInEasing))
            visible = false
        }
    }
    LaunchedEffect(Unit) { StartTool.follow() }
    // The screen behind blurs with the panel (menuBackdrop reads this).
    LaunchedEffect(Unit) { snapshotFlow { slide.value }.collect { ActionMenu.panelDepth.floatValue = it } }
    // Never leave blur behind if the panel goes away mid-animation (a launch, Home, the activity stopping).
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { ActionMenu.panelDepth.floatValue = 0f; StartMenu.settled = false } }
    PanelGuard(open)
    InterceptButtons(open) { b ->
        when {
            b == Button.Start -> StartMenu.close()
            b == Button.Y && StartMenu.page == "hidden" -> peekFocused()
        }
        true
    }
    // The Hidden page goes the moment it may no longer be offered (tucked away, the private-mode combo, nothing left).
    val hiddenOffered = fromLibrary { HiddenItems.offered() }
    LaunchedEffect(open, StartMenu.page, hiddenOffered) {
        if (StartMenu.page == "hidden" && !hiddenOffered) StartMenu.page = null
        if (!open || StartMenu.page != "hidden") StartMenu.leftHidden()
    }
    // First while open: a folder's popup adds its own handler as it opens, later than this host was composed, so B
    // closed the folder under the panel and left the panel up.
    PriorityBack(open) { if (StartMenu.page != null) StartMenu.page = null else StartMenu.close() }
    // B back from a tool opened from Start › Tools: Start opens there again, on that tool. Only once the tool has
    // really covered where it was opened from (a screen or a popup), and only when that place shows again with
    // nothing over it; a tool that never showed lets the return go.
    LaunchedEffect(StartMenu.toolReturn) {
        val way = StartMenu.toolReturn ?: return@LaunchedEffect
        val (from, id) = way
        // Start's own layer is let go a frame or two after it closes: not counted as the tool covering the screen.
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        // The Journal, Achievements and Play next fill the screen without being a page or a popup, and so does Make it yours.
        // Open, not covering: one that hands over to the next, or waits under the Gallery, is still where the player is.
        val away = { Nav.route != from || Nav.overlayOpen || Layers.top != null || Places.open || Studio.open }
        val left = kotlinx.coroutines.withTimeoutOrNull(1500) { snapshotFlow { away() }.first { it } }
        if (left != null) snapshotFlow { away() }.first { !it }
        // Home, or a game started from the tool, let the way back go in the same moment ([StartMenu.forgetTool]).
        if (StartMenu.toolReturn !== way) return@LaunchedEffect
        StartMenu.toolReturn = null
        if (left != null && !StartMenu.open) StartMenu.backToTool(id)
    }
    // Composed ahead once Tandem has been idle 4 s, kept hidden (measured, never placed, so it is neither drawn
    // nor reachable by focus): the press that opens it only slides it in. Composing the panel in that frame took 25 to
    // 30 ms, two frames dropped at the start of its slide. Let go while layouts are tried on (each one put on is a new
    // look its rows name) and composed again once that is over and Tandem is idle.
    val trying = LayoutSwitch.open
    if (!LocalLibraryGuest.current) LaunchedEffect(trying) {
        if (trying) { warm = false; return@LaunchedEffect }
        // Later than Settings (1.5 s), so the two are never built in the same frame.
        do delay(1000) while (android.os.SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last <= 4000 || Nav.overlayOpen)
        warm = true
    }
    // Once composed ahead, drawn once (invisibly) so its shaders are compiled before the first open: after its other
    // pages, and only while nobody is using Tandem; Start pressed meanwhile cancels it. So does
    // Make it yours, and it waits until that has closed.
    val changed = StartMenu.changed
    if (!LocalLibraryGuest.current) LaunchedEffect(warm, open, changed) {
        if (!warm || open || changed) return@LaunchedEffect
        delay(800)
        val mark = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AheadMark(ctx) }
        do {
            while (android.os.SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last < 1500 || Nav.overlayOpen) delay(500)
        } while (!StartMenu.prime(still, slot, mark.due))
        // Android writes the shader cache a few seconds later: closed before that, they are drawn again next time.
        if (mark.due && StartMenu.primed) { delay(10_000); mark.done() }
    }
    // Memory and storage, read on a background thread when the panel is composed ahead or opens. With a line
    // already showing, a fresh one waits until the rows have unfolded: arriving mid-unfold it recomposed every row.
    LaunchedEffect(open, warm) {
        if (!open && !warm) return@LaunchedEffect
        if (open && SystemUi.startLineShown != null) snapshotFlow { StartMenu.settled }.first { it }
        SystemUi.refreshStartLine()
    }
    // Otherwise composed in the same frame as the press (not a frame later, after the effect above runs).
    if (!visible && !open && !warm) return
    val hidden = !visible && !open
    val layer = rememberLayer(open)
    // Open and unfolded with nothing highlighted, whatever the reason: asked once more, as the first press would, which was lost to it.
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        snapshotFlow { StartMenu.settled }.first { it }
        androidx.compose.runtime.withFrameNanos { }
        if (!Layers.holds(layer)) Nav.focusTick++
    }
    val sign = startSign
    val hintsHere = ScreenRoles.alone || slot == ScreenSlot.Bottom
    if (!hintsHere) KeyHints.Show(open = open) { StartButtons() }
    androidx.compose.ui.layout.Layout(content = { ProvideLayer(layer) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = if (primeStage == PrimeStage.Behind) 0.004f else slide.value.coerceIn(0f, 1f) }
                    .background(Palette.NightDeep.copy(alpha = 0.42f)).swallowTaps { StartMenu.close() },
            )
            Column(
                Modifier.fillMaxHeight().width(PanelWidth)
                    .graphicsLayer {
                        // From the start side: the left, or the right in right to left.
                        // Drawn ahead (StartMenu.priming): in place, under the cover below. Not for the blur behind.
                        val s = if (StartMenu.priming != 0) 1f else slide.value
                        alpha = if (primeStage == PrimeStage.Behind) 0f else 1f
                        translationX = -(1f - s) * (size.width + 24f * density) * sign
                        shadowElevation = 24f * density * s.coerceIn(0f, 1f)
                        shape = RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp)
                        clip = true
                    }
                    .background(Palette.Card.copy(alpha = 0.97f))
                    .onFocusChanged { Layers.focusIn(layer, it.hasFocus) }
                    .onPreviewKeyEvent { !StartMenu.open && it.isNavKey() }
                    .trapFocus()
                    .swallowTaps()
                    .padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 10.dp),
            ) {
                val progress = { primedUnfold(unfold.value) }
                // Something opens in its place: the rows are gone before that has any words of its own to read.
                val rows = { if (StartMenu.leftFor && !StartMenu.open) ((slide.value - 0.84f) / 0.16f).coerceIn(0f, 1f) else 1f }
                // Drawn ahead, the hints show whole, and halfway faded in while the rows turn (as they open).
                val hintsAhead = { when (primeStage) { null -> unfold.value; PrimeStage.Turning -> 0.8f; else -> 1f } }
                // Every page of the panel stays composed while it is open: the main page at once, the others (New,
                // Sort, Hidden, Tools) a few frames later, so opening one is only a slide in their layers, never a page
                // composed in the frame A is pressed. Hidden pages are measured but not placed (no focus, no drawing).
                // One page per frame, and never while the panel slides in and unfolds (each page took 10 to 30 ms
                // there, a visible stall in the slide); composed ahead while closed, at once.
                var warmPages by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                LaunchedEffect(Unit) {
                    delay(180)
                    repeat(StartPages.size - 1) {
                        snapshotFlow { !StartMenu.open || StartMenu.settled }.first { it }
                        androidx.compose.runtime.withFrameNanos { }
                        warmPages++
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f).graphicsLayer { alpha = rows() }) {
                    StartPages.forEachIndexed { i, page ->
                        val shown = StartMenu.page == page
                        if (shown || i <= warmPages) androidx.compose.runtime.key(page) { StartPage(ctx, page, shown, still, progress) }
                    }
                }
                // With two screens the bottom one says them; here they have a place where there is none, or this is it.
                if (hintsHere) StartHints { hintsAhead() * rows() }
            }
            // Pip and the time sit on the blurred screen beside the panel, not over its rows: the menu keeps its whole
            // height. Mirrored in right to left (the start padding). Never while drawn ahead: only the panel's strip is
            // covered then.
            Box(Modifier.fillMaxSize().padding(start = PanelWidth + 24.dp, end = 24.dp), contentAlignment = Alignment.Center) {
                StartHeader {
                    if (StartMenu.priming != 0 || (StartMenu.leftFor && !StartMenu.open)) 0f
                    else if (primeStage != null) 1f
                    // Closing, they are gone before the home behind is sharp again: never over its tiles.
                    else if (!StartMenu.open) minOf(unfold.value, HEADER_IN * (slide.value * 2f - 1f).coerceIn(0f, 1f))
                    // B back from a tool: they wait until it has gone.
                    else if (PageAlong.leaving) 0f
                    else minOf(unfold.value, PageAlong.fade, 1f - (Sheet.leaving.maxOfOrNull { it() } ?: 0f))
                }
            }
            primeStage?.settings?.takeIf { it >= 0 }?.let { SettingsAhead(it) }
            // Drawn ahead, the panel is covered with the screens behind it drawn again on top, so nothing shows. It
            // has to be drawn whole and straight onto the screen: faded, or through a layer of its own, the GPU
            // compiled other shaders than an open needs. The strip takes in its shadow; hints sit at the other end.
            // What the window shows there is put back whole: its background, the wallpaper, then the screens (alone they
            // are see-through where a layout draws straight on the wallpaper, the icon grid between its tiles). Never
            // with a video wallpaper (StartMenu.coverable).
            val screens = ActionMenu.screens
            val wall = ActionMenu.wallpapers[slot]
            if (StartMenu.priming != 0 && primeStage != PrimeStage.Behind && screens != null) Box(
                Modifier.fillMaxSize().drawBehind {
                    val w = (PanelWidth + 48.dp).toPx()
                    val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val left = if (rtl) size.width - w else 0f
                    val right = if (rtl) size.width else w
                    clipRect(left = left, right = right) {
                        drawRect(Themes.live.background.copy(alpha = 1f))
                        if (wall != null) drawLayer(wall)
                        drawLayer(screens)
                    }
                },
            )
        }
    } }) { measurables, c ->
        // Hidden (composed ahead, closed): measured but not placed, so it is not drawn and focus search can't reach it.
        val placeables = measurables.map { it.measure(c) }
        layout(c.maxWidth, c.maxHeight) { if (!hidden || StartMenu.priming != 0) placeables.forEach { it.place(0, 0) } }
    }
}

/**
 * The tools under the panel, whose layout its first row changes. The panel is composed while it is closed too, and a row coming
 * or going then was made in the very frame a tool opens or closes. So closed, it follows when nobody has pressed anything for a
 * moment; open, or as it opens, it is always what is there.
 */
internal enum class StartTool(private val showing: () -> Boolean) {
    PlayNext({ PlayNextUi.showing });

    companion object {
        private const val REST_MS = 1500L
        private var rested by mutableStateOf<List<StartTool>>(emptyList())
        private val live: List<StartTool> get() = entries.filter { it.showing() }
        private val state = androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) { if (StartMenu.open) live else rested }
        val shown: List<StartTool> get() = state.value

        suspend fun follow() = snapshotFlow { live to StartMenu.open }.collectLatest { (now, open) ->
            // Closing, the panel keeps the rows it was open with.
            if (!open && now != rested) do delay(REST_MS) while (android.os.SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last < REST_MS)
            rested = now
        }
    }
}

private val StartPages = listOf(null, "new", "sort", "hidden", "tools")

/** How far the rows have unfolded: the panel's own, or a fixed point while it is drawn ahead ([StartMenu.priming]). */
private fun primedUnfold(v: Float): Float = when (primeStage) {
    null -> v
    PrimeStage.Card -> 0f
    PrimeStage.Turning -> 0.45f
    else -> 1f
}

/**
 * One page of the panel. Shown, it slides in from the side it was opened towards and its rows unfold; hidden, it
 * slides away and stops being placed once the slide ends.
 */
@Composable
private fun StartPage(
    ctx: android.content.Context, page: String?, shown: Boolean, still: Boolean,
    unfold: () -> Float,
) {
    val rows = startRows(ctx, page)
    val routeKey = StartMenu.ROUTE + ":" + (page ?: "main")
    val ids = rows.map { it.id }
    val tick = Nav.focusTick
    // Worked out again each time the page shows (opening a page forgets its last row, so it starts on the first).
    val target = remember(routeKey, ids, tick, shown) {
        // The song ended under the highlight: on to the row the page opens on, not the one that moved up.
        if (page == null && StartMenu.MUSIC !in ids && FocusMemory.get(routeKey) == StartMenu.MUSIC) FocusMemory.forget(routeKey)
        val wanted = FocusMemory.resolve(routeKey, ids)
        // The main page opens on the row under Make it yours, unless that is the row it was left on.
        if (page == null && wanted == StartMenu.STUDIO && FocusMemory.get(routeKey) != StartMenu.STUDIO) ids.getOrNull(1) ?: wanted else wanted
    }
    // 1 shown, 0 hidden; sub-pages come from the end side, the main page from the start side.
    val enter = remember { Animatable(if (shown) 1f else 0f) }
    var drawn by remember { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        // One list is gone before the next comes: never two to read at once.
        if (shown) { drawn = true; if (enter.value < 1f && !still) delay(PAGE_OUT_MS.toLong()); enter.animateTo(1f, if (still) tween(0) else spring(0.85f, 500f)) }
        else { enter.animateTo(0f, if (still) tween(0) else tween(PAGE_OUT_MS, easing = LinearEasing)); drawn = false }
    }
    val side = (if (page == null) -1f else 1f) * startSign
    // A page opened inside the panel unfolds its own rows.
    val pageUnfold = remember { Animatable(if (page == null || still) 1f else 0f) }
    LaunchedEffect(shown) {
        if (page == null) return@LaunchedEffect
        if (shown) { pageUnfold.snapTo(if (still) 1f else 0f); if (!still) delay(PAGE_OUT_MS.toLong()); pageUnfold.animateTo(1f, tween(if (still) 0 else 420, easing = LinearEasing)) }
    }
    val scroll = rememberScrollState()
    androidx.compose.ui.layout.Layout(
        content = { androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // The rows share the height there is, from roomy down to compact, so the main page fits whole even with
            // Switch games, Undo and an update showing; only a page that can't fit at the compact height (a long
            // Hidden list) keeps roomy rows and scrolls.
            val lines = rows.drop(1).count { it.id in StartGroupStarts }
            val room = maxHeight - RowRoom * 2 - HairlineHeight * lines - RowGap * (rows.size - 1).coerceAtLeast(0)
            val fit = room / rows.size.coerceAtLeast(1)
            val rowHeight = if (fit < RowMin) RowMax else fit.coerceAtMost(RowMax)
            // Room inside the faded, clipped list for the focused row's ring, halo and growth on every side
            // (about 7 dp), so the first, last and every row's ends show whole (docs/UI-RULES.md).
            Column(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val v = enter.value
                        alpha = (if (shown) v / 0.4f else v).coerceIn(0f, 1f)
                        translationX = (1f - v) * size.width * (if (shown) 0.2f else 0.12f) * side
                    }
                    .fadingEdges(scroll).verticalScroll(scroll).padding(horizontal = RowRoom, vertical = RowRoom),
                verticalArrangement = Arrangement.spacedBy(RowGap),
            ) {
                val progress = { if (page == null) unfold() else pageUnfold.value * unfold().coerceAtLeast(0f) }
                // By name, not by place: with a row come in on top, each one went on asking for the highlight as the row that had
                // been there before it, so the song's never took it, and an open panel's highlight slid to the row beside it.
                rows.forEachIndexed { i, a -> androidx.compose.runtime.key(a.id) {
                    // A hairline between the main page's groups (go places · the home screen · an update).
                    if (i > 0 && a.id in StartGroupStarts) Box(
                        Modifier.fillMaxWidth().height(HairlineHeight).padding(horizontal = 16.dp, vertical = 3.dp)
                            .graphicsLayer { alpha = ((progress() - i * 0.055f) * 2f).coerceIn(0f, 1f) }
                            .background(Palette.Text.copy(alpha = 0.09f)),
                    )
                    StartRow(a, routeKey, shown && a.id == target, rowHeight, Modifier.unfoldRow(i, rows.size, progress))
                } }
            }
        } },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, c ->
        val placeables = measurables.map { it.measure(c) }
        layout(c.maxWidth, c.maxHeight) { if (drawn || shown) placeables.forEach { it.place(0, 0) } }
    }
}

/** How long a page of the panel takes to go when another opens. */
private const val PAGE_OUT_MS = 90

/** How far the rows have unfolded when Pip and the time are all there. */
private const val HEADER_IN = 0.3f

/** Big Pip and the time, popping in first, on the blurred screen beside the panel. */
@Composable
internal fun StartHeader(progress: () -> Float) {
    val now by rememberMinute()
    Column(
        Modifier.graphicsLayer {
            val p = (progress() / HEADER_IN).coerceIn(0f, 1f)
            val s = 0.6f + 0.4f * backOut(p)
            scaleX = s; scaleY = s
            alpha = p
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Tandem's logo, big: Pip blinks and glances the way you move.
        Pip(96.dp)
        Spacer(Modifier.height(10.dp))
        // Over the blurred home behind the panel, veiled in the theme's ground: white on a dark theme; a light theme's
        // text, which [overArt] rings with a halo of that ground.
        val beside = if (Themes.live.dark) Color.White else Palette.Text
        Text(Tx.s(R.string.app_name), style = MaterialTheme.typography.headlineSmall.overArt(), color = beside, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val words = MaterialTheme.typography.titleSmall.overArt()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OwnBattery(words, ink = beside.copy(alpha = 0.82f))
            Clock.format(now)?.let { Text(it, style = words, color = beside.copy(alpha = 0.82f), maxLines = 1) }
        }
    }
}

@Composable
private fun StartHints(progress: () -> Float) {
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp).graphicsLayer { alpha = ((progress() - 0.6f) / 0.4f).coerceIn(0f, 1f) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) { StartButtons() }
}

@Composable
private fun StartButtons() {
    val onItem = StartMenu.page == "hidden" && StartMenu.hiddenFocus.let { it != null && it != "back" && it != "toggle" }
    ButtonHint("A", Tx.s(if (onItem) R.string.panels_start_hint_unhide else R.string.common_choose), Palette.Mint)
    // Y shows one thing on its own, which means nothing while everything hidden is showing.
    if (onItem && !io.github.zahakj.tandem.Privacy.showHidden) {
        val peeking = HiddenItems.all().firstOrNull { it.id == StartMenu.hiddenFocus }?.let { HiddenItems.peeking(it) } == true
        ButtonHint("Y", Tx.s(if (peeking) R.string.panels_start_hint_hide_again else R.string.panels_start_hint_show_here), Palette.Sky)
    }
    ButtonHint("B", Tx.s(if (StartMenu.page != null) R.string.common_back else R.string.common_close), Palette.Lavender)
}

private fun backOut(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val t = x - 1f
    return 1f + c3 * t * t * t + c1 * t * t
}

/**
 * Unfolds row [i] of [n] as [progress] runs 0 → 1: each in its own slice of the time, so they open one after
 * another, hinged at the top like a strip of paper, with a touch of overshoot. Running backwards folds them up last
 * first. Drawn in a layer only.
 */
private fun Modifier.unfoldRow(i: Int, n: Int, progress: () -> Float): Modifier = graphicsLayer {
    val stagger = 0.055f
    val window = (1f - stagger * (n - 1).coerceAtLeast(0)).coerceAtLeast(0.3f)
    val local = ((progress() - i * stagger) / window).coerceIn(0f, 1f)
    val e = backOut(local)
    rotationX = -78f * (1f - e)
    cameraDistance = 14f * density
    transformOrigin = TransformOrigin(0.5f, 0f)
    fadeWhole((local * 2.2f).coerceIn(0f, 1f))
    translationY = -6f * density * (1f - e)
}

/** The rows of a page of the panel. */
private fun startRows(ctx: android.content.Context, page: String?): List<MenuAction> {
    // "Edit grid" (and the grid's New and Sort rows) whenever the icon grid is the home layout or on screen.
    val grid = IconGrid.isHome
    val back = MenuAction("back", Tx.s(R.string.common_back), Glyph.Back, Palette.Lavender) { StartMenu.page = null }
    // On the icon grid: every kind of widget, in its sizes, straight onto the grid (issue #68); elsewhere the widget row's screen.
    val widget = MenuAction("widget", Tx.s(R.string.panels_start_new_widget), Glyph.Layers, Palette.Sky) {
        StartMenu.go {
            if (!grid) { Nav.go(Route.Widgets); return@go }
            FocusMemory.forget(IconGrid.ADD_ROUTE + ":widgets")
            if (Nav.route != Route.Home) Nav.replace(Route.Home)
            IconGrid.addAt = null; IconGrid.addFrom = 0; IconGrid.addFilter = WIDGETS; IconGrid.adding = true
        }
    }
    return when (page) {
        "hidden" -> hiddenRows()
        // The one place for every one of Tandem's own apps, also with the system bar off: the bar's (the Plaza with
        // its news, Achievements, Journal...) then the tools. Settings has its own row.
        "tools" -> listOf(back) + SystemBar.ids.filter { it != "settings" }.mapNotNull { id ->
            when (id) {
                PlazaUi.ID -> plazaStartRow()
                else -> BuiltInApps.byId(id)?.let { app -> MenuAction(app.id, app.title, null, app.color, icon = app.icon) { StartMenu.goTool(app.id) { app.open(ctx) } } }
            }
        } + SystemBar.tools.mapNotNull { id -> BuiltInApps.byId(id) }.map { app ->
            MenuAction(app.id, app.title, null, app.color, icon = app.icon) { StartMenu.goTool(app.id) { app.open(ctx) } }
        }
        "new" -> listOf(back) + if (grid) listOf(
            MenuAction("folder", Tx.s(R.string.panels_start_new_folder), Glyph.Folder, Palette.Butter) {
                StartMenu.go {
                    TextEntry.ask({ Tx.s(R.string.panels_start_name_folder) }, Tx.s(R.string.panels_start_folder_default)) { name ->
                        val n = name.trim().ifEmpty { Tx.s(R.string.panels_start_folder_unnamed) }
                        IconGridStore.createFolder(n, null, homeShown(), IconGridStore.config.folders.size)
                        Toasts.show(Tx.s(R.string.panels_start_folder_made, n))
                    }
                }
            },
            MenuAction("smart", Tx.s(R.string.panels_start_new_smart_folder), Glyph.Sparkle, Palette.Lavender) { StartMenu.go { SmartFolderForm.openNew() } },
            MenuAction("add", Tx.s(R.string.panels_start_new_add_home), Glyph.Plus, Palette.Mint) {
                StartMenu.go { FocusMemory.forget(IconGrid.ADD_ROUTE); if (Nav.route != Route.Home) Nav.replace(Route.Home); IconGrid.addAt = null; IconGrid.addFilter = null; IconGrid.adding = true }
            },
            widget,
        ) else listOf(widget)
        "sort" -> listOf(back) + (if (grid) listOf(
            // Packs every tile to the front, closing the gaps (the grid otherwise keeps them).
            MenuAction("tidy", Tx.s(R.string.panels_start_sort_tidy), Glyph.Sparkle, Palette.Mint) { StartMenu.go { tidyHome() } },
            MenuAction("home-name", Tx.s(R.string.panels_start_sort_home_name), Glyph.Sort, Palette.Sky) { sortHome("name") },
            MenuAction("home-recent", Tx.s(R.string.panels_start_sort_home_recent), Glyph.Clock, Palette.Sky) { sortHome("recent") },
            MenuAction("home-most", Tx.s(R.string.panels_start_sort_home_most), Glyph.Chart, Palette.Sky) { sortHome("most") },
            MenuAction("home-kind", Tx.s(R.string.panels_start_sort_home_kind), Glyph.Cartridge, Palette.Sky) { sortHome("kind") },
        ) else emptyList()) + SortOrder.entries.map { o ->
            MenuAction("games-${o.name}", Tx.s(R.string.panels_start_sort_games, o.label), Glyph.Sort, Palette.Mint, value = if (Store.settings.sort == o) "✓" else null) {
                Store.updateSettings { it.copy(sort = o) }
                Toasts.show(Tx.s(R.string.panels_start_sorted_games, o.label))
            }
        } + MenuAction(
            "games-favs", Tx.s(R.string.panels_start_sort_favs_first), Glyph.Heart, Palette.Peach, value = if (Store.settings.favoritesFirst) "✓" else null,
        ) { Store.updateSettings { it.copy(favoritesFirst = !it.favoritesFirst) } }
        // Groups, each thing in one place: going places (Settings among them, straight to its home: its tiles and search
        // lead to every page), the home screen, then a new Tandem when there is one. A row that only
        // sometimes means something (Switch games, Undo, Hidden, an update) shows only then.
        else -> buildList {
            // The music that is on: its controls, and Stop (MusicSign.kt).
            io.github.zahakj.tandem.music.Album.now?.let { p ->
                add(MenuAction(StartMenu.MUSIC, p.title, null, Palette.Lavender, sub = p.artist.ifEmpty { Tx.s(R.string.music_title) }, art = { AlbumCover(p, Modifier.fillMaxSize()) }) { StartMenu.go { MusicPanel.show() } })
            }
            if (Setup.waiting) add(MenuAction("setup", Tx.s(R.string.start_finish), Glyph.Sparkle, Palette.Mint, sub = Tx.p(R.plurals.start_left, Setup.left(ctx))) { StartMenu.go { Setup.goOn(ctx) } })
            if (CoreStepsPanel.due) add(MenuAction("cores", Tx.s(R.string.getemu_over_cores), Glyph.Download, Palette.Butter) { StartMenu.go { CoreStepsPanel.show() } })
            // Make it yours, above the row the panel opens on: Start, Up, A from the home (StartPage keeps the first press where it was).
            // Over a tool that has layouts: changing this one's, first of all.
            val tools = StartTool.shown
            if (StartTool.PlayNext in tools) add(MenuAction("toollayout", Tx.s(R.string.tools_change), Glyph.Sliders, Palette.Butter, value = ToolText.layout(PlayNextUi.layout)) { StartMenu.go { PlayNextUi.changeLayout() } })
            add(MenuAction(StartMenu.STUDIO, Tx.s(R.string.studio_title), Glyph.Sparkle, Palette.Accent) { StartMenu.go { Studio.show() } })
            if (RunningGames.list.isNotEmpty()) add(
                MenuAction("switch", Tx.s(R.string.panels_start_switch_games), Glyph.Swap, Palette.Mint, value = "${RunningGames.list.size}") { StartMenu.go { Panels.openSwitcher() } },
            )
            add(MenuAction("apps", Tx.s(R.string.panels_start_all_apps), null, Palette.Sky, icon = TIcon.AllApps) { StartMenu.go { Panels.openApps() } })
            // Settings right under All apps: Start, Down, A from the home (it was the last row, eight presses away).
            add(MenuAction("settings", Tx.s(R.string.panels_start_settings), null, Palette.Accent, icon = TIcon.Gear) { StartMenu.go { Nav.go(Route.Settings) } })
            add(MenuAction("search", Tx.s(R.string.panels_start_search), Glyph.Search, Palette.Sky) { StartMenu.go { Nav.search = true } })

            // Memory and storage: what runs, what fills the handheld (SystemApp.kt).
            add(MenuAction("system", Tx.s(R.string.system_start_row), null, Palette.Sky, icon = TIcon.System, sub = SystemUi.startLineShown) {
                StartMenu.go { SystemUi.open(SystemUi.tab) }
            })
            // Stats, the Plaza and the rest of Tandem's own apps: in the system bar, and all of them under Tools.
            add(MenuAction("tools", Tx.s(R.string.panels_start_tools), Glyph.Layers, Palette.Lavender, value = "▸") { FocusMemory.forget(StartMenu.ROUTE + ":tools"); StartMenu.page = "tools" })
            add(MenuAction("new", Tx.s(R.string.panels_start_new), Glyph.Plus, Palette.Mint, value = "▸") { FocusMemory.forget(StartMenu.ROUTE + ":new"); StartMenu.page = "new" })
            add(MenuAction("sort", Tx.s(R.string.panels_start_sort), Glyph.Sort, Palette.Sky, value = "▸") { FocusMemory.forget(StartMenu.ROUTE + ":sort"); StartMenu.page = "sort" })
            // Try-on mode for every home layout (or, among a system's or collection's games, every games view): the panel
            // closes and L1 / R1 put each on live (LayoutSwitch.kt). The one in use is named beside it.
            val look = Store.settings.look
            val r = Nav.route
            if (r is Route.System || r is Route.Collection) add(
                MenuAction("gameview", Tx.s(R.string.look_games_view), Glyph.Grid, Palette.Butter, value = GameViews.firstOrNull { it.first == look.openView }?.second) {
                    StartMenu.go { LayoutSwitch.show(LayoutSwitch.Kind.Games) }
                },
            ) else add(
                MenuAction("layout", Tx.s(R.string.panels_start_layout), Glyph.Home, Palette.Butter, value = HomeLayouts.firstOrNull { it.first == look.homeLayout }?.second?.substringBefore(" (")) {
                    StartMenu.go { LayoutSwitch.show(LayoutSwitch.Kind.Home) }
                },
            )
            if (grid) {
                // No "Edit grid" row: the grid is edited where you are, Y lifts a tile and holding Y moves it.
                // Only for a while after a change on the grid: an undo kept from days ago (they are saved) would
                // only be a puzzle here. Older ones are still in Y › More › Undo last change on the grid.
                IconGridStore.undoLabel?.takeIf { IconGridStore.undoAt > 0 && System.currentTimeMillis() - IconGridStore.undoAt < UNDO_FRESH_MS }?.let { label ->
                    add(MenuAction("undo", Tx.s(R.string.panels_start_undo), Glyph.Refresh, Palette.Butter, value = label) { StartMenu.go { GridUndoUi.undo() } })
                }
            }
            // No "Edit widgets" row: widgets are edited where they are (Y on one, or touch), and Settings leads to them.
            // Only when something is hidden, and in private mode only while revealed (HiddenAccess.startRow).
            if (HiddenItems.offered()) add(
                MenuAction("hidden", Tx.s(R.string.panels_start_hidden), Glyph.Eye, Palette.Lavender, value = "${HiddenItems.count()}") { StartMenu.openHidden() },
            )
            // A new Tandem is out (Updates.kt): one quiet row, A shows its notes and Update.
            io.github.zahakj.tandem.Updates.found?.takeIf { io.github.zahakj.tandem.Updates.enabled }?.let { rel ->
                add(MenuAction("update", Tx.s(R.string.panels_start_update, rel.version), Glyph.Download, Palette.Mint) { StartMenu.go { UpdatePopup.show() } })
            }
        }
    }
}

/** How long after a change on the grid Start offers to undo it. */
private const val UNDO_FRESH_MS = 15 * 60_000L

/** The rows that open a group on the main page, with a hairline above them. */
private val StartGroupStarts = setOf("new", "update")

/** Sort › Home: puts the home grid in a new order (Y › Move still works after). */
internal fun sortHome(by: String) {
    val (catalog, arranged) = IconGrid.menuData ?: return
    val items = arranged.mapNotNull { catalog.item(it) }
    val sorted = when (by) {
        "name" -> items.sortedBy { it.title.lowercase() }
        "recent" -> items.byOnceDescending { it.games.maxOfOrNull { g -> g.meta.lastPlayed } ?: 0L }
        "most" -> items.byOnceDescending { it.games.sumOf { g -> g.meta.playSeconds } }
        else -> items.sortedBy { it.kind.ordinal }
    }
    val said = when (by) {
        "name" -> R.string.panels_start_sorted_home_name
        "recent" -> R.string.panels_start_sorted_home_recent
        "most" -> R.string.panels_start_sorted_home_most
        else -> R.string.panels_start_sorted_home_kind
    }
    // The label is kept with the undo (saved), so it stays in the language it was made in.
    GridUndoUi.run(Tx.s(said)) { IconGridStore.setOrder(sorted.map { it.key }) }
}

/**
 * Start › Hidden: everything hidden, each with A to unhide it and Y to show just it until hidden games are next
 * tucked away, under a row that shows or tucks away all of them. Empty (so never drawn) whenever it may not be
 * offered: names of hidden things never reach the panel while private mode keeps them tucked away.
 */
private fun hiddenRows(): List<MenuAction> {
    if (!HiddenItems.offered()) return emptyList()
    val items = HiddenItems.all()
    val showing = Privacy.showHidden
    val peeks = HiddenItems.peeks
    val back = MenuAction("back", Tx.s(R.string.common_back), Glyph.Back, Palette.Lavender, onFocus = { StartMenu.hiddenFocus = "back" }) { StartMenu.page = null }
    val tuck = showing || !peeks.isEmpty
    val showingWord = Tx.s(R.string.panels_start_hidden_showing)
    val toggle = MenuAction(
        "toggle", Tx.s(if (tuck) R.string.panels_start_hidden_tuck else R.string.panels_start_hidden_show_all), Glyph.Eye, Palette.Sky,
        value = if (showing) showingWord else if (!peeks.isEmpty) Tx.s(R.string.panels_start_hidden_some_showing) else null,
        onFocus = { StartMenu.hiddenFocus = "toggle" },
    ) {
        if (tuck) {
            // In private mode this is the combo's own tuck-away (with its toast), and the page closes behind it.
            Privacy.tuckAway()
            if (!Privacy.enabled) Toasts.show(Tx.s(R.string.panels_start_hidden_tucked))
        } else {
            toggleShowHidden()
            Toasts.show(Tx.s(R.string.panels_start_hidden_shown))
        }
    }
    return listOf(back, toggle) + items.map { item ->
        MenuAction(
            item.id, hiddenName(item), hiddenGlyph(item), Palette.Lavender,
            value = if (!showing && HiddenItems.peeking(item)) showingWord else null,
            sub = HiddenItems.kind(item),
            art = hiddenArt(item),
            onFocus = { StartMenu.hiddenFocus = item.id; showDetails(item) },
        ) { unhideFromStart(item) }
    }
}

private fun hiddenName(item: HiddenItem): String = when (item) {
    is HiddenItem.Folder -> item.name
    is HiddenItem.HomeFolderItem -> item.folder.name
    is HiddenItem.GameItem -> item.name
}

private fun hiddenGlyph(item: HiddenItem): Glyph = when (item) {
    is HiddenItem.Folder -> if (item.isSystem) Glyph.Cartridge else Glyph.Folder
    is HiddenItem.HomeFolderItem -> Glyph.Folder
    is HiddenItem.GameItem -> Glyph.Gamepad
}

/** A game's cover or a system's icon; folders keep their glyph. */
private fun hiddenArt(item: HiddenItem): (@Composable () -> Unit)? = when {
    item is HiddenItem.GameItem -> ({
        val box = remember(item.game.key, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(item.game)?.box(item.game) }
        if (box != null) GameCover(item.game, 40.dp)
        else Box(Modifier.size(20.dp)) { GlyphIcon(Glyph.Gamepad, Palette.Lavender) }
    })
    item is HiddenItem.Folder && item.isSystem && item.lib != null -> ({ SystemIcon(item.lib.platform, 32.dp) })
    else -> null
}

/** The details screen follows the highlight, through the usual rules (BottomContent asks canShow for a game). */
private fun showDetails(item: HiddenItem) {
    Selection.current = when {
        item is HiddenItem.GameItem -> Selected.GameItem(item.game)
        item is HiddenItem.Folder && item.isSystem && item.lib != null && Privacy.canShowFolder(item.entry.system, null) -> Selected.System(item.lib)
        else -> Selected.Home
    }
}

/** A: unhides the highlighted thing; the highlight moves to the next one (or the one before). Toasts name nothing. */
private fun unhideFromStart(item: HiddenItem) {
    val items = HiddenItems.all()
    val at = items.indexOfFirst { it.id == item.id }
    val next = items.getOrNull(at + 1) ?: items.getOrNull(at - 1)
    val said = HiddenItems.unhide(item)
    Sounds.toggle(true)
    // Undo hides it again and the highlight goes back to it.
    val undo = { HiddenItems.rehide(item); FocusMemory.remember("${StartMenu.ROUTE}:hidden", item.id) }
    if (next == null) {
        StartMenu.page = null
        Undo.offer(Tx.s(R.string.panels_start_hidden_none_left, said), undo)
    } else {
        FocusMemory.remember("${StartMenu.ROUTE}:hidden", next.id)
        Undo.offer(said, undo)
    }
}

/** Y on the Hidden page: shows the highlighted thing on its own, or hides it again. */
private fun peekFocused() {
    val item = HiddenItems.all().firstOrNull { it.id == StartMenu.hiddenFocus } ?: return
    if (Privacy.showHidden) { Toasts.show(Tx.s(R.string.panels_start_hidden_all_showing)); return }
    HiddenItems.togglePeek(item)
    Sounds.select()
    Toasts.show(Tx.s(if (HiddenItems.peeking(item)) R.string.panels_start_hidden_peek else R.string.panels_start_hidden_again))
}

/**
 * One row of the panel, on one line at any height from compact to roomy: an icon chip, the label, and on the right a
 * quiet word for its value or detail ("3", "Moved Emulators"), a ✓ for the chosen one, or a › for a row that opens a
 * page. Highlighted, it glows like a Y menu's row (ActionRow), whose look it shares.
 */
@Composable
private fun StartRow(a: MenuAction, routeKey: String, wanted: Boolean, height: Dp, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var pressed by remember { mutableStateOf(false) }
    val glow = remember { Animatable(0f) }
    LaunchedEffect(focused) { glow.animateTo(if (focused) 1f else 0f, if (Motion.style == AnimationStyle.Off) tween(0) else tween(160)) }
    val color = a.color
    val ink = answerInk(color)
    val path = remember { Path() }
    // Never while drawn ahead (StartMenu.priming): it is in place then, a tap could reach it.
    val click = { if (StartMenu.priming == 0) { a.onClick(); Sounds.select() } }
    val requester = remember { FocusRequester() }
    Row(
        modifier.fillMaxWidth().height(height)
            .takesFocus(routeKey, a.id, wanted)
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) { Sounds.landed(); a.onFocus?.invoke() } else pressed = false }
            // Drawn ahead, the row that will be highlighted draws its light too (its gradients' shaders).
            .drawBehind { val g = if (wanted && primeStage == PrimeStage.Glow) 1f else glow.value; if (g > 0.01f) answerLight(ink, size.width, size.height, g, if (pressed) 1f else 0f, path) }
            .focusProperties { canFocus = StartMenu.priming == 0 }
            .focusable(interactionSource = interaction)
            .onKeyEvent { e ->
                val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
                if (!select) return@onKeyEvent false
                val was = pressed
                pressed = e.type == KeyEventType.KeyDown
                if (e.type == KeyEventType.KeyUp && was) click()
                true
            }
            .pointerInput(a) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { runCatching { requester.requestFocus() }; click() },
                )
            }
            .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val chip = (height - 9.dp).coerceIn(24.dp, 32.dp)
        Box(
            Modifier.size(chip).graphicsLayer { shape = RoundedCornerShape(if (a.art != null) chip * 0.3f else chip / 2); clip = true }
                .background(color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                a.art != null -> a.art.invoke()
                a.icon != null -> Box(Modifier.size(chip * 0.74f)) { TIconGlyph(a.icon, color) }
                a.glyph != null -> Box(Modifier.size(chip * 0.66f)) { GlyphIcon(a.glyph, color) }
            }
        }
        Spacer(Modifier.width(11.dp))
        when (val detail = a.value ?: a.sub) {
            null, "▸", "✓" -> {
                ShrinkText(a.label, rowStyle(MaterialTheme.typography.titleSmall), Modifier.weight(1f), maxLines = 1)
                if (detail == "▸") Text(endChevron, style = rowStyle(MaterialTheme.typography.titleLarge), color = if (focused) color else Palette.Muted)
                if (detail == "✓") Text("✓", style = rowStyle(MaterialTheme.typography.titleSmall), color = Palette.Mint)
            }
            else -> if (a.id == StartMenu.MUSIC) SongAndArtist(a.label, detail, Modifier.weight(1f)) else LabelAndDetail(a.label, detail, Modifier.weight(1f))
        }
    }
}

/** The widest a detail gets beside its label. */
private val DetailMax = 146.dp

/** A row's words, scaled with the panel ([PanelWidth]). */
private const val RowScale = 1.12f
private fun rowStyle(s: androidx.compose.ui.text.TextStyle) = s.copy(
    fontSize = if (s.fontSize.isSpecified) s.fontSize * RowScale else s.fontSize,
    lineHeight = if (s.lineHeight.isSpecified) s.lineHeight * RowScale else s.lineHeight,
)

/** The song that is on: its name as large as the other rows' (a long one is cut, never shrunk), its artist under it where the row has the height. */
@Composable
private fun SongAndArtist(song: String, artist: String, modifier: Modifier) {
    val songStyle = rowStyle(MaterialTheme.typography.titleSmall).copy(lineHeight = 18.sp)
    val artistStyle = rowStyle(MaterialTheme.typography.labelMedium).copy(lineHeight = 14.sp)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        // Some letters stand taller than their line: measured, not reckoned.
        val both = remember(song, artist, songStyle, artistStyle, constraints.maxHeight) {
            measurer.measure(song, songStyle, maxLines = 1).size.height + measurer.measure(artist, artistStyle, maxLines = 1).size.height <= constraints.maxHeight
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            Text(song, style = songStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (both) Text(artist, style = artistStyle, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A row's label with its detail ("12 GB · 106 GB") at the end when both fit whole; when they don't (longer words, as
 * in Arabic, or a long value), the detail goes under the label as a quieter second line, so neither is cut short.
 */
@Composable
private fun LabelAndDetail(label: String, detail: String, modifier: Modifier) {
    val labelStyle = rowStyle(MaterialTheme.typography.titleSmall)
    val detailStyle = rowStyle(MaterialTheme.typography.labelLarge)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val inline = remember(label, detail, labelStyle, detailStyle, room) {
            val lw = measurer.measure(label, labelStyle, maxLines = 1).size.width
            val dw = measurer.measure(detail, detailStyle, maxLines = 1).size.width
            with(density) { dw <= DetailMax.roundToPx() && lw + 8.dp.roundToPx() + dw <= room }
        }
        // Two lines need the height for both: with large text in short rows they share the one line instead, smaller.
        // Some letters (Arabic) stand taller than their line, so on the one screen, where rows are shortest, it is measured.
        val tall = with(density) { 32.sp.roundToPx() } > constraints.maxHeight || ScreenRoles.oneScreen && remember(label, detail, labelStyle, room) {
            measurer.measure(label, labelStyle.copy(lineHeight = 18.sp), maxLines = 1).size.height + measurer.measure(detail, detailStyle.copy(lineHeight = 14.sp), maxLines = 1).size.height
        } > constraints.maxHeight
        if (!inline && tall) Row(verticalAlignment = Alignment.CenterVertically) {
            ShrinkText(label, labelStyle, Modifier.weight(1f), maxLines = 1, minScale = 0.6f)
            ShrinkText(detail, detailStyle, Modifier.padding(start = 8.dp).widthIn(max = with(density) { (room * 0.42f).toDp() }), maxLines = 1, minScale = 0.55f, color = Palette.Muted)
        } else if (inline) Row(verticalAlignment = Alignment.CenterVertically) {
            ShrinkText(label, labelStyle, Modifier.weight(1f), maxLines = 1)
            Text(detail, Modifier.padding(start = 8.dp).widthIn(max = DetailMax), style = detailStyle, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            ShrinkText(label, labelStyle.copy(lineHeight = 18.sp), Modifier.fillMaxWidth(), maxLines = 1)
            ShrinkText(detail, rowStyle(MaterialTheme.typography.labelMedium).copy(lineHeight = 14.sp), Modifier.fillMaxWidth(), maxLines = 1, minScale = 0.8f, color = Palette.Muted)
        }
    }
}
