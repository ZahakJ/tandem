package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp

/*
 * The Y menus (game, view, icon grid tile, dock app, Storage, Gallery, radios), all one popup: what Y was pressed on
 * stays where it is, lit and sharp, over a blurred, dimmed screen, and a small card of actions opens beside it
 * (LiftMenu.kt draws both). A row stays a row; a cover or tile grows a little with its name under it. What few need
 * is a group of its own, "More…". B steps back (a group, then closed).
 */

/** One action in a Y menu. */
class MenuAction(
    val id: String,
    val label: String,
    val glyph: Glyph? = null,
    val color: Color = Palette.Mint,
    /** A short value shown on the right ("On", "Bottom screen"). */
    val value: String? = null,
    /** Listed under More… instead of the main list. */
    val more: Boolean = false,
    val icon: TIcon? = null,
    /** A second, quieter line under the label ("System · 12 games"). */
    val sub: String? = null,
    /** A picture in place of the glyph (a cover, a system icon), clipped to the icon's rounded square. */
    val art: (@Composable () -> Unit)? = null,
    /** Called when the row is highlighted. */
    val onFocus: (() -> Unit)? = null,
    /** What [value] means, shown when the row is long-pressed (touch has no other way to ask). */
    val help: String? = null,
    /** Can't be undone: the row acts only when A (or a finger) is held until its ring fills (HoldConfirm.kt). */
    val hold: Boolean = false,
    /** A choice: Left and Right step back and forward through it (-1, 1), and its value shows ◂ ▸. */
    val step: ((Int) -> Unit)? = null,
    /**
     * Every option of a choice: A opens them as a page of the menu (the chosen one ticked) instead of running
     * [onClick], so the options are in sight rather than stepped through blind. Left and Right still [step].
     */
    val choices: List<MenuChoice>? = null,
    /**
     * A group (New ›, Sort › in a compact menu): A opens these as the menu's second level, sliding in where the list
     * is, instead of running [onClick].
     */
    val children: List<MenuAction>? = null,
    /**
     * A small picture of the value in place of [value]'s chip (the edit screen's Look rows: the artwork, a colour
     * swatch, the hero, the logo), drawn in the given height. Lists other than the lift's and the edit screen's show
     * [value] instead.
     */
    val preview: (@Composable (Dp) -> Unit)? = null,
    /** A opens a place of its own to choose [value] in, so the row shows ›, as one with [choices] or [children] does. */
    val opens: Boolean = false,
    val onClick: () -> Unit,
) {
    /** The same action doing [click] on A. */
    fun withClick(click: () -> Unit) = MenuAction(id, label, glyph, color, value, more, icon, sub, art, onFocus, help, hold, step, choices, children, preview, opens, click)
}

/** One option of a choice in a Y menu ([MenuAction.choices]): picking it runs [pick] and goes back to the list. */
class MenuChoice(
    val label: String,
    val selected: Boolean,
    val sub: String? = null,
    val glyph: Glyph? = null,
    val art: (@Composable () -> Unit)? = null,
    val pick: () -> Unit,
)

/** A page shown in place of the actions (picking a folder), with its own Back. */
class MenuPage(val title: String, val actions: List<MenuAction>, val onBack: () -> Unit)

/** What a Y menu shows. [art] draws the lifted item (it is clipped to a rounded shape). */
class MenuSpec(
    val routeKey: String,
    val title: String,
    val subtitle: String?,
    val color: Color,
    val actions: List<MenuAction>,
    val page: MenuPage? = null,
    /** The lifted item's shape: square tiles, tall boxes, wide cards. */
    val aspect: Float = 1f,
    /**
     * The icon grid's own lift (LiftMenu.kt): the item is drawn afresh by [art], with Pip sitting on the card. False:
     * the item is the screen's own picture of it, whole and sharp where it stands.
     */
    val compact: Boolean = false,
    /** How Pip shows on a compact menu: sitting on the card's top edge, smaller on an item, bigger on an empty spot. */
    val pip: PipPeek = PipPeek.None,
    /** A line under a compact menu's first level, after the Options button's hint ("Hold to move"). */
    val footer: String? = null,
    /** A compact menu lifts the item and names it; false for an empty spot, where only the card (and Pip) shows. */
    val showItem: Boolean = true,
    /** The item says its own name (an app with its label, a system on All systems): none is put under it. */
    val named: Boolean = false,
    val art: @Composable () -> Unit,
)

/** Pip on a compact menu. */
enum class PipPeek { None, Small, Big }

object ActionMenu {
    /** Where the highlighted item is on screen (set by cards and tiles as they take focus). */
    var origin: LayoutCoordinates? by Loosely()
    /** The highlighted item's corner radius as a share of its width, for the lift. */
    var originRound: Float = 0.16f

    /** The highlighted item's own shape, when it has one to say (a card's); null: [originRound]. */
    var originShape: androidx.compose.ui.graphics.Shape? = null

    /**
     * A screen or panel that blurs behind menus ([menuBackdrop]): its sharp picture as last drawn, and where it is. A menu
     * draws the item it is about from this, so the row or cover pressed stays exactly as it was.
     */
    class Backdrop(val picture: androidx.compose.ui.graphics.layer.GraphicsLayer) {
        var at: LayoutCoordinates? = null

        /** [r] of the root as a place in [picture], which keeps its own size while the screen steps back for the Studio. */
        fun inPicture(r: Rect): Rect = scaled { o, k -> Rect((r.topLeft - o) / k, r.size / k) } ?: r

        /** Where [r] of [picture] is in the root now. */
        fun inRoot(r: Rect): Rect = scaled { o, k -> Rect(o + r.topLeft * k, r.size * k) } ?: r

        private inline fun scaled(of: (Offset, Float) -> Rect): Rect? {
            val c = at?.takeIf { it.isAttached && it.size.width > 0 } ?: return null
            val o = c.localToRoot(Offset.Zero)
            val k = (c.localToRoot(Offset(c.size.width.toFloat(), 0f)).x - o.x) / c.size.width
            return if (k > 0.01f) of(o, k) else null
        }
    }

    internal val backdrops = ArrayList<Backdrop>()

    /** The backdrop [item] is drawn in: the innermost one round it, or null when none keeps a picture. */
    internal fun behind(item: LayoutCoordinates?): Backdrop? {
        if (item?.isAttached != true) return null
        val round = generateSequence(item) { it.parentCoordinates }.toList()
        return backdrops.filter { b -> b.at?.isAttached == true && round.any { it === b.at } }.minByOrNull { b -> round.indexOfFirst { it === b.at } }
    }

    /** Whoever holds the look of [origin]'s highlight ([rememberLit]), and how far that look reaches out of its place. */
    internal var originLit: Any? = null
    internal var originSeen: ((Rect) -> Rect)? = null

    /** The [originLit] of the item an open Y menu is about, until the menu has gone away whole. */
    internal var about by mutableStateOf<Any?>(null)

    /** Counts up whenever the item an open Y menu is about has gone elsewhere on screen (Move left, Move right). */
    internal val moves = androidx.compose.runtime.mutableIntStateOf(0)

    /** Where an open compact menu holds the item it lifted, in the root (the ring of a hold runs round it). */
    var lifted by mutableStateOf<Rect?>(null)

    /** How blurred the screen behind a Y menu is (0..1). Each source owns its own value; [menuBackdrop] uses the largest. */
    val depth = mutableFloatStateOf(0f)
    /** The Start panel's share of the blur, kept apart so one closing popup can never leave the other's blur behind. */
    val panelDepth = mutableFloatStateOf(0f)

    /** What [menuBackdrop] recorded of the app's screens (Android 12 and up), drawn again over the Start panel drawn ahead. */
    var screens: androidx.compose.ui.graphics.layer.GraphicsLayer? = null

    /**
     * Each screen's wallpaper as last drawn ([recordWallpaper]), drawn under [screens] over the Start panel drawn ahead:
     * the screens alone are see-through wherever a layout draws straight on the wallpaper (the icon grid between its
     * tiles), and the panel showed there.
     */
    val wallpapers = mutableMapOf<ScreenSlot, androidx.compose.ui.graphics.layer.GraphicsLayer>()

    /** The choice whose options the open Y menu shows ([MenuAction.choices]), by action id; null on its lists. */
    var choosing by mutableStateOf<String?>(null)

    /** The group open in a compact menu ([MenuAction.children]), by action id; null on its first level. */
    var group by mutableStateOf<String?>(null)

    /** With one screen: the open menu says its buttons at the foot, where the page's own were. */
    var atFoot by mutableStateOf(false)
        internal set

    /** Closes every Y menu (Home pressed, a launch). */
    fun dismiss() {
        Nav.menuFor = null; Nav.groupMenu = false; choosing = null; group = null
        IconGrid.menu = null; IconGrid.choosingFolder = false
        Panels.appMenu = null
    }

    /** Remembers [coords] as the place a Y menu lifts the item from. */
    fun focusAt(coords: LayoutCoordinates?, round: Float = 0.16f, shape: androidx.compose.ui.graphics.Shape? = null, lit: Any? = null, seen: ((Rect) -> Rect)? = null) {
        if (coords != null) { origin = coords; originRound = round; originShape = shape; originLit = lit; originSeen = seen }
    }

    /**
     * The place as it is now, to put back later: a page opened from a menu has rows of its own that take the highlight,
     * and the menu opened again from there would lift one of those.
     */
    fun place(): () -> Unit {
        val at = origin
        val round = originRound
        val shape = originShape
        val lit = originLit
        val seen = originSeen
        return { if (at?.isAttached == true) focusAt(at, round, shape, lit, seen) }
    }
}

/**
 * True inside what [menuBackdrop] blurs (the screens in App.kt, popups that blur behind menus). A Y menu composed
 * there blurs along with it: the dim shows and the menu is a smear. [ActionMenuHost] refuses it.
 */
val LocalBehindMenus = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * For screen content behind Y menus: blurs it (Android 12+) while a menu or the Start panel is open. Provide
 * [LocalBehindMenus] inside.
 *
 * The blur is made at a quarter of the size and drawn back enlarged, over the sharp picture fading out: the content is
 * recorded into a layer of its own once, a small copy of it is blurred once (the GPU keeps the result until the content
 * changes, and nothing behind a menu moves), and opening or closing only changes two alphas. Growing a full-size blur's
 * radius blurred the whole screen again on every frame of the slide (about 20 ms of GPU a frame on the Thor).
 *
 * [start]: only for the Start panel, for a page that has the whole screen to itself (the Journal, Achievements, Play next):
 * its own menus lift what they are for out of it, and it stays as it is under them.
 */
@Composable
fun Modifier.menuBackdrop(enabled: Boolean = true, root: Boolean = false, start: Boolean = false): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < if (start) 31 else 29) return this
    val content = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val behind = remember(content) { ActionMenu.Backdrop(content) }
    if (!start) androidx.compose.runtime.DisposableEffect(behind) {
        ActionMenu.backdrops += behind
        onDispose { ActionMenu.backdrops -= behind }
    }
    val placed = onGloballyPositioned { behind.at = it }
    // Android 10 and 11 have no blur: only the picture is kept, for the item a menu lifts.
    if (Build.VERSION.SDK_INT < 31) return placed.drawWithContent {
        content.record { this@drawWithContent.drawContent() }
        drawLayer(content)
    }
    // The app's screens (App.kt), for the Start panel drawn ahead (StartMenu.prime), which covers itself with them.
    if (root) androidx.compose.runtime.DisposableEffect(content) {
        ActionMenu.screens = content
        onDispose { if (ActionMenu.screens === content) ActionMenu.screens = null }
    }
    val small = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val depth: () -> Float = if (start) ({ ActionMenu.panelDepth.floatValue }) else ::backdropDepth
    return placed.drawWithCache {
        val w = (size.width / BlurScale).toInt().coerceAtLeast(1)
        val h = (size.height / BlurScale).toInt().coerceAtLeast(1)
        val r = 18f * density / BlurScale
        small.renderEffect = BlurEffect(r, r, if (start) TileMode.Clamp else TileMode.Decal)
        small.record(size = androidx.compose.ui.unit.IntSize(w, h)) {
            scale(1f / BlurScale, 1f / BlurScale, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawLayer(content) }
        }
        onDrawWithContent {
            drawContent()
            val d = depth()
            if (d > 0.02f) {
                small.alpha = d
                scale(BlurScale, BlurScale, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawLayer(small) }
            }
        }
    }.graphicsLayer {
        // The sharp picture fades out under the blurred one (kept as a layer while it fades: nothing behind moves).
        val d = depth()
        alpha = if (d > 0.98f) 0f else 1f - (if (d > 0.02f) d else 0f)
    }.drawWithContent {
        content.record { this@drawWithContent.drawContent() }
        drawLayer(content)
    }
}

/** Keeps what the wallpaper draws as a layer (Android 12 and up), for [ActionMenu.wallpapers]. */
@Composable
fun Modifier.recordWallpaper(slot: ScreenSlot): Modifier {
    if (Build.VERSION.SDK_INT < 31) return this
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    androidx.compose.runtime.DisposableEffect(slot, layer) {
        ActionMenu.wallpapers[slot] = layer
        onDispose { if (ActionMenu.wallpapers[slot] === layer) ActionMenu.wallpapers.remove(slot) }
    }
    return drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}

/**
 * False for the first frame only. A menu answers the press with the dim and the item rising at once, and makes its rows
 * in the frame after: together they took longer than a frame, and the press waited for all of it.
 */
@Composable
internal fun rememberNextFrame(key: Any?): Boolean {
    var on by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { androidx.compose.runtime.withFrameNanos {}; on = true }
    return on
}

/**
 * When row [index] of a menu comes in: one after another, but all within a few frames, and the [wanted] one (the row the
 * highlight lands on) at once, so there is never a highlight without its row nor a menu without its highlight.
 */
internal fun menuRowDelay(index: Int, wanted: Boolean): Long = if (wanted) 0L else minOf(index * 10L, 60L)

/** How much smaller the blur behind menus is made than the screen (see [menuBackdrop]). */
private const val BlurScale = 4f

private fun backdropDepth(): Float = maxOf(ActionMenu.depth.floatValue, ActionMenu.panelDepth.floatValue)

/**
 * Records this item's place on screen while it has focus, so a Y menu can lift it from there. Cheap: only a field
 * write per layout, nothing recomposes.
 */
fun Modifier.liftOrigin(round: Float = 0.16f, shape: androidx.compose.ui.graphics.Shape? = null, lit: Any? = null, seen: ((Rect) -> Rect)? = null): Modifier {
    val holder = arrayOfNulls<LayoutCoordinates>(1)
    var focused = false
    return onGloballyPositioned {
        holder[0] = it
        if (focused) ActionMenu.focusAt(it, round, shape, lit, seen)
        else if (lit != null && ActionMenu.about === lit) {
            ActionMenu.moves.intValue++
            // Told at once: the menu draws the item in this very frame, and a frame later its neighbour had flashed up there.
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
    }
        .onFocusChanged { focused = it.isFocused || it.hasFocus; if (focused) ActionMenu.focusAt(holder[0], round, shape, lit, seen) }
}

/**
 * [liftOrigin] for a layout that holds the focus itself and moves its own highlight (Orbit, Prism, Stage): while [on],
 * this is the highlighted item. Goes after the layer that moves it, so its place is where it is seen.
 */
@Composable
internal fun Modifier.menuOrigin(on: Boolean, round: Float = 0.16f, shape: androidx.compose.ui.graphics.Shape? = null): Modifier {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(on) { if (on) ActionMenu.focusAt(at[0], round, shape) }
    return onGloballyPositioned { at[0] = it; if (on) ActionMenu.focusAt(it, round, shape) }
}

/**
 * Whether to draw the item [me] (its [liftOrigin]'s `lit`) as the highlighted one: while it has the focus, and on while a
 * Y menu is about it. The menu takes the focus, but the item stays as it was, in plain sight beside the menu.
 */
@Composable
internal fun rememberLit(me: Any, focused: Boolean): Boolean {
    // Derived, so a menu opening wakes the one item and not every card of the screen.
    val about by remember(me) { androidx.compose.runtime.derivedStateOf { ActionMenu.about === me } }
    return focused || about
}

/** Asks whether the page this is on is no longer the one open, and still fades: false again once it has gone. Reads state. */
@Composable
internal fun rememberPageLeaves(): () -> Boolean {
    val layer = LocalLayer.current
    val screen = LocalScreenLeaving.current
    return remember(layer, screen) { { PageAlong.leaving && ((layer as? KeptLayer)?.away == true || screen()) } }
}

/**
 * [lit], and still so while its page [leaves]: the next page has the focus from the first frame, and the highlighted item
 * sank back while it could still be seen. Turned round, the page has it again before the item has the focus back: until
 * then too, or it sank for a frame or two and came up again. Only for its look: what it says and does goes by [lit].
 */
@Composable
internal fun staysLit(lit: Boolean, leaves: () -> Boolean = rememberPageLeaves()): Boolean {
    val was = remember { booleanArrayOf(false) }
    val back = remember { mutableStateOf(false) }
    // Only the one that had it asks for the page.
    val going = was[0] && leaves()
    val on = lit || going || was[0] && back.value
    was[0] = on
    if (on) LaunchedEffect(lit, going) {
        if (going) back.value = true
        else if (back.value) { if (!lit) kotlinx.coroutines.delay(HANDED_BACK_MS); back.value = false }
    }
    return on
}

/**
 * A Y menu. While [visible] it is the top focus layer; [spec] is read every composition (keep its data with
 * [rememberLatest] so it can animate away). [onClose] runs for B on the main page and taps outside.
 */
@Composable
fun ActionMenuHost(visible: Boolean, onClose: () -> Unit, spec: @Composable () -> MenuSpec?) {
    // Inside the blurred screen the menu would blur with it (Storage's Y did): compose it in the app root, App.kt.
    if (LocalBehindMenus.current) {
        val why = "ActionMenuHost inside the blurred screen: compose it in the app root (App.kt)"
        if (io.github.zahakj.tandem.BuildConfig.DEBUG) error(why) else android.util.Log.e("Tandem", why)
    }
    KeyHints.Scope(KeyHints.POPUP, open = visible, front = true, fallback = {
        ChooseHint()
        ButtonHint("B", Tx.s(if (ActionMenu.group != null || ActionMenu.choosing != null) R.string.common_back else R.string.common_close), Palette.Lavender)
    }) { ActionMenuBody(visible, onClose, spec) }
}

@Composable
private fun ActionMenuBody(visible: Boolean, onClose: () -> Unit, spec: @Composable () -> MenuSpec?) {
    val layer = rememberLayer(visible)
    val open by rememberUpdatedState(visible)
    val said = spec()?.let { SmartFolders.extendMenu(it).withMore() }
    // Closing, it keeps what it said: what was chosen may have changed its rows, or taken the highlighted one away, and the highlight with it.
    val kept = remember { arrayOfNulls<MenuSpec>(1) }
    if (visible) kept[0] = said
    val s = if (visible) said else kept[0] ?: said
    LaunchedEffect(visible) { if (visible) { ActionMenu.choosing = null; ActionMenu.group = null } }
    // The screen behind blurs in as the menu opens and clears as it closes.
    val depth = remember { Animatable(0f) }
    // Its first step in the same frame as the press ([Motion.ahead]).
    val was = remember { booleanArrayOf(false) }
    if (was[0] != visible) androidx.compose.runtime.SideEffect { was[0] = visible; ActionMenu.depth.floatValue = Motion.ahead(depth.value, visible) }
    LaunchedEffect(visible) {
        depth.animateTo(if (visible) 1f else 0f, if (Motion.style == AnimationStyle.Off) tween(0) else tween(if (visible) 150 else 90, easing = Motion.Prompt))
    }
    LaunchedEffect(Unit) { snapshotDepth(depth) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { ActionMenu.depth.floatValue = 0f } }
    if (visible) BackHandler {
        when {
            ActionMenu.choosing != null -> ActionMenu.choosing = null
            s?.page != null -> s.page.onBack()
            ActionMenu.group != null -> ActionMenu.group = null
            else -> onClose()
        }
    }
    AnimatedVisibility(visible, enter = fadeIn(Motion.timed(120, easing = Motion.Prompt)), exit = fadeOut(Motion.timed(90, easing = Motion.Prompt))) {
        Box(Modifier.fillMaxSize().background(Palette.NightDeep.copy(alpha = if (Build.VERSION.SDK_INT >= 31) 0.42f else 0.66f)).clickable(onClick = onClose))
    }
    // No fade in, not even of a frame: the dim is over the tile by then, and it would darken for that frame.
    // Nor a fade out: the card and the name go with [lift], and the item stays whole until it is back in its place, for
    // the dim is still over the one under it.
    val landing = !io.github.zahakj.tandem.data.Store.settings.reduceMotion
    AnimatedVisibility(
        visible, enter = androidx.compose.animation.EnterTransition.None,
        exit = if (landing) androidx.compose.animation.ExitTransition.None else fadeOut(Motion.timed(90, easing = Motion.Prompt)),
    ) {
        // Reduce motion (or animations off): the item and its card are simply there, nothing springs up.
        val still = Motion.style == AnimationStyle.Off || io.github.zahakj.tandem.data.Store.settings.reduceMotion
        val lift = transition.animateFloat(
            { if (still) tween(0) else if (targetState == EnterExitState.Visible) spring(0.76f, 900f) else tween(90, easing = Motion.Prompt) },
            label = "lift",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        val m = s ?: return@AnimatedVisibility
        ProvideLayer(layer) {
            Box(
                Modifier.fillMaxSize()
                    .onFocusChanged { Layers.focusIn(layer, it.hasFocus) }
                    .onPreviewKeyEvent { !open && it.isNavKey() }
                    .trapFocus()
                    // A tap outside the item and the list closes the menu, like the dim behind it.
                    .swallowTaps(onClose),
            ) { val up = { Motion.ahead(lift.value, visible) }; LiftLayout(m, up) }
        }
    }
}

/** The actions marked [MenuAction.more] as one row, More…, that opens them in place; the menu as it is when there are none. */
@Composable
private fun MenuSpec.withMore(): MenuSpec {
    val (later, first) = actions.partition { it.more }
    if (later.isEmpty()) return this
    val row = MenuAction("more", Tx.s(R.string.menus_action_more), Glyph.More, Palette.Sky, value = "${later.size}", children = later) {}
    return MenuSpec(routeKey, title, subtitle, color, first + row, page, aspect, compact, pip, footer, showItem, named, art)
}

private suspend fun snapshotDepth(depth: Animatable<Float, *>) {
    androidx.compose.runtime.snapshotFlow { depth.value }.collect { ActionMenu.depth.floatValue = it }
}
