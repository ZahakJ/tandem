package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.LayoutIdParentData
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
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
import kotlinx.coroutines.launch

/**
 * The foot of a page when the library has only this screen ([ScreenRoles.alone]): the button hints the other screen
 * would show, in a room of their own so they never lie over the page. A page that shows its buttons itself has none.
 */
internal object OneFoot {
    /** Built-in apps that leave their buttons to the other screen. */
    private val tools = setOf(GalleryUi.ID, ShopUi.ID, ShopUi.DOWNLOADS, EmulatorsUi.ID)

    fun hasOwn(route: Route): Boolean = when (route) {
        is Route.Tool -> route.id !in tools
        is Route.Manual, Route.Widgets -> true
        else -> false
    }

    /** The room it takes: a pill's height, a little more with large text. */
    val room: Dp @Composable get() = 36.dp + 6.dp * LocalDensity.current.fontScale
}

/**
 * The only screen the library has is a small one (a 4.5" one is about 570dp wide): the side by side pages made for 960dp
 * need other shares. Also while something else has the other screen ([ScreenRoles.alone]): the room is the same.
 */
internal val oneNarrow: Boolean
    @Composable get() = ScreenRoles.alone && LocalConfiguration.current.screenWidthDp < 700

/** The most lines words may take: [two], where the other screen or a longer page says the rest; with one screen all there are. */
internal fun linesOf(two: Int): Int = if (ScreenRoles.alone) two * 4 else two

/** One line of [text], cut with an ellipsis; with one screen it shrinks to fit first, since nothing else says the rest. */
@Composable
internal fun OneLine(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, textAlign: TextAlign? = null) {
    if (ScreenRoles.alone) FitText(text, style, modifier, color, minScale = 0.6f)
    else Text(text, modifier, style = style, color = color, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** How much taller a line of fixed height must be for large text; 1 at the usual size. */
internal val textRoom: Float
    @Composable get() = LocalDensity.current.fontScale.coerceAtLeast(1f)

/**
 * A page drawn for a 960 by 540 screen (Play next, the Journal, Achievements), on a small handheld's one screen: a
 * little smaller, so it has the room it was made for, and large text only as large as its fixed places hold.
 */
@Composable
internal fun OnePlace(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides if (oneNarrow) Density(d.density * 0.86f, d.fontScale.coerceAtMost(1.2f)) else d, content)
}

/** How far the screen goes on under the page this is in: the foot's room, which a popup opened by the page covers too. */
internal val LocalFootRoom = compositionLocalOf { 0.dp }

/** As much taller than the page as the foot under it, so a popup and its dim have the whole screen. */
@Composable
internal fun Modifier.overFoot(): Modifier {
    val room = LocalFootRoom.current
    if (room == 0.dp) return this
    return layout { m, c ->
        val p = m.measure(if (c.hasBoundedHeight) c.copy(maxHeight = c.maxHeight + room.roundToPx()) else c)
        layout(p.width, p.height.coerceAtMost(c.maxHeight)) { p.place(0, 0) }
    }
}

/** [content], and under it the foot while there is one. [active]: this page is the one open (not leaving, not asleep). */
@Composable
internal fun OneFootPage(own: Boolean, active: () -> Boolean, content: @Composable () -> Unit) {
    val foot = ScreenRoles.alone && !own
    val room = if (foot) OneFoot.room else 0.dp
    Box(Modifier.fillMaxSize()) {
        // The same tree with and without it, so an app coming or going on the other screen starts nothing afresh here.
        Box(Modifier.fillMaxSize().padding(bottom = room)) { CompositionLocalProvider(LocalFootRoom provides room, content) }
        if (foot) OneFootRow(active(), Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(room).awayUnderPanels().awayWhileTrying().awayUnderFolder())
    }
}

/** The foot of a page that says its buttons itself ([hints], B among them), under its content and never over it. */
@Composable
internal fun OwnFoot(modifier: Modifier = Modifier, hints: @Composable RowScope.() -> Unit) {
    Box(modifier.fillMaxWidth().height(OneFoot.room).awayUnderPanels().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        HintPill { FitHints(content = hints) }
    }
}

/** What the buttons do for what is highlighted ([own]: a panel's own, and B), on one line however narrow the screen. */
@Composable
internal fun OneFootRow(active: Boolean, modifier: Modifier = Modifier, own: (@Composable RowScope.() -> Unit)? = null) {
    // A page on its way out keeps its own; the next one's come with it.
    val last = remember { arrayOf<FootSays?>(null) }
    if (active || last[0] == null) last[0] = FootSays(Selection.current, Nav.route, HintsBelow.ownsA, HintsBelow.content)
    val says = last[0]!!
    Box(modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        HintPill {
            FitHints {
                if (own == null) FootHints(says) else { own(); ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender) }
            }
        }
    }
}

/** What the buttons do for what is highlighted on the home, whatever it is. */
@Composable
internal fun RowScope.HomeFootHints() = FootHints(FootSays(PageAlong.atHome(Selection.current), Route.Home, HintsBelow.ownsA, HintsBelow.content))

/** What the foot's buttons are for: all of one page. */
private class FootSays(val on: Selected, val route: Route, val ownsA: Boolean, val below: (@Composable RowScope.() -> Unit)?)

@Composable
private fun RowScope.FootHints(says: FootSays) {
    val s = says.on
    val below = says.below
    if (below != null) {
        if (!says.ownsA && s != Selected.Home) PressHint(s)
        below()
        return
    }
    val route = says.route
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
    if (inside || FolderPopup.said != null) ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

@Composable
private fun PressHint(s: Selected) = when (s) {
    is Selected.GameItem -> ButtonHint(
        "A", ShopWords.press(s.game) ?: Tx.s(if (RunningGames.list.any { it.game?.key == s.game.key }) R.string.screens_hint_resume else R.string.screens_hint_play), Palette.Mint,
    )
    is Selected.Setting -> ButtonHint("A", s.action, Palette.Mint)
    else -> ButtonHint("A", Tx.s(R.string.screens_hint_open), Palette.Mint)
}

/** Fades out while [away], and once it is gone it is really gone: a button nobody sees must not take a finger meant for what lies there. */
@Composable
internal fun Modifier.fades(away: Boolean, label: String): Modifier {
    val a = animateFloatAsState(if (away) 0f else 1f, Motion.fade(if (away) 90 else 220), label = label)
    val there by remember(a) { derivedStateOf { a.value > 0f } }
    return layout { m, c -> m.measure(c).let { p -> layout(p.width, p.height) { if (there) p.place(0, 0) } } }.graphicsLayer { alpha = a.value }
}

/** The page's hints stand aside for a folder open over it, which has its own. */
@Composable
private fun Modifier.awayUnderFolder(): Modifier {
    val away = FolderPopup.route != null || IconGrid.folderStands
    return fades(away, "foot-folder")
}

/** The page's hints stand aside for everything that opens over it, which says its own; the one row's offer hands its down. */
@Composable
internal fun Modifier.awayUnderPanels(): Modifier {
    val away = StartMenu.open || IconGrid.menu != null || (Nav.overlayOpen || Layers.top != null) && !RowOffer.open
    return fades(away, "foot-panels")
}

/** A panel's own buttons, whose popup is [own]: away under one opened over it. The panel itself is none of those. */
@Composable
internal fun Modifier.awayUnderOthers(own: Any?): Modifier {
    val away = StartMenu.open || IconGrid.menu != null || own != null && Layers.isOpen(own) && Layers.top !== own
    return fades(away, "foot-others")
}

/** A home's own button row, with one screen: away under a popup, which has its own buttons, keeping its room. */
@Composable
internal fun Modifier.awayUnderPopup(): Modifier {
    val away = ScreenRoles.alone && (StartMenu.open || Nav.overlayOpen)
    return fades(away, "home-hints-popup")
}

/** What a [ButtonHint] is in a row that has to give way: a button with no words of its own goes with the next one; B is the way out, and closing a game asks its question here. */
internal enum class HintPart { Leads, Stays }

/** A hint in its row: its [button], by which it is known again when the row changes, and its [part] there. */
internal data class HintId(val button: String, val part: HintPart?)

/** The one that closes a running game and asks first (CloseHintPill). */
private val CLOSE = HintId("Y", HintPart.Stays)

private val Any?.hint: HintId? get() = (this as? LayoutIdParentData)?.layoutId as? HintId

/** How small a row of hints may get before one of them goes. */
private const val SMALL_HINTS = 0.84f

/** For hints measured one by one: they stand in no Row, so its modifiers do nothing. */
internal object HintScope : RowScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this
    override fun Modifier.align(alignment: Alignment.Vertical): Modifier = this
    override fun Modifier.alignBy(alignmentLine: HorizontalAlignmentLine): Modifier = this
    override fun Modifier.alignByBaseline(): Modifier = this
    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int): Modifier = this
}

/**
 * A row of hints on one line, however little room there is: closer together first, then a menu's sign for its word, then a little smaller, then without
 * the last of them, the least important. The first, B and closing a game always stay, and no word is ever cut. It spaces them itself:
 * empty gaps between them count for nothing.
 */
@Composable
internal fun FitHints(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = GlidingHints(modifier, null, content)

/** [FitHints] that comes to another width as [glide] has it, if any. */
@Composable
internal fun GlidingHints(modifier: Modifier, glide: HintGlide?, content: @Composable RowScope.() -> Unit) {
    // The lower screen says them: nothing is left here.
    if (!hintsHere()) return HintScope.content()
    val density = LocalDensity.current
    SubcomposeLayout(modifier) { room ->
        val most = room.maxWidth
        // How much wider the row is about to be: the close's words grow to their full length, and the size is right for them from the start.
        var grows = 0
        // Each hint, those that go together as one.
        fun hints(by: Float, tight: Boolean = true): List<List<Placeable>> {
            val parts = subcompose(by to tight) {
                CompositionLocalProvider(LocalDensity provides Density(density.density * by, density.fontScale), LocalTightHints provides tight) { HintScope.content() }
            }
            val all = ArrayList<MutableList<Placeable>>()
            var joins = false
            grows = 0
            for (m in parts) {
                // Wide, not endless: a hint's word has a weight, and an endless row leaves a weight no width at all.
                val p = m.measure(Constraints(maxWidth = if (room.hasBoundedWidth) most * 4 else Constraints.Infinity, maxHeight = room.maxHeight))
                if (p.width == 0 || p.height == 0) continue
                if (glide != null && p.parentData.hint == CLOSE) grows += (m.maxIntrinsicWidth(room.maxHeight) - p.width).coerceAtLeast(0)
                if (joins) all.last() += p else all += mutableListOf(p)
                joins = p.parentData.hint?.part == HintPart.Leads
            }
            return all
        }
        val pair = 4.dp.roundToPx()
        fun wide(row: List<List<Placeable>>, gap: Int) = row.sumOf { g -> g.sumOf { it.width } + pair * (g.size - 1) } + gap * (row.size - 1).coerceAtLeast(0)
        var gap = 14.dp.roundToPx()
        var row = hints(1f, tight = false)
        if (wide(row, gap) + grows > most) gap = 9.dp.roundToPx()
        if (wide(row, gap) + grows > most) row = hints(1f)
        if (wide(row, gap) + grows > most) {
            row = hints((most.toFloat() / (wide(row, gap) + grows) * 0.985f).coerceIn(SMALL_HINTS, 1f))
            val stays = row.indices.filter { i -> i == 0 || row[i].any { it.parentData.hint?.part == HintPart.Stays } }
            val all = row
            var kept = row.indices.toList()
            while (wide(row, gap) + grows > most) {
                kept = kept - (kept.lastOrNull { it !in stays } ?: break)
                row = kept.map { all[it] }
            }
            // What has to stay has only its size to give.
            val over = wide(row, gap) + grows
            if (over > most) {
                val small = hints((SMALL_HINTS * most / over * 0.985f).coerceIn(0.5f, 1f))
                row = kept.map { small[it] }
            }
        }
        val high = row.maxOfOrNull { g -> g.maxOf { it.height } } ?: 0
        val whole = minOf(wide(row, gap), most)
        if (glide == null) return@SubcomposeLayout layout(whole, high) {
            var x = 0
            for (g in row) {
                for (p in g) { p.placeRelative(x, (high - p.height) / 2); x += p.width + pair }
                x += gap - pair
            }
        }
        val names = ArrayList<String>()
        for ((i, g) in row.withIndex()) names += g.joinToString("+") { it.parentData.hint?.button ?: "$i" }.let { if (it in names) "$it$i" else it }
        val wides = IntArray(row.size) { i -> row[i].sumOf { it.width } + pair * (row[i].size - 1) }
        val lefts = glide.lefts(names, wides, gap, pair, grows > 0)
        val seen = glide.seen
        val now = -(names.indices.filter { !glide.isNew(names[it]) || seen > 0f }.minOfOrNull { lefts[it] } ?: 0)
        layout(now.coerceIn(0, most), high) {
            for ((i, g) in row.withIndex()) {
                val new = glide.isNew(names[i])
                // Not there at all while another still stands on its place.
                if (new && seen == 0f) continue
                var x = now.coerceIn(0, most) + lefts[i]
                for (p in g) {
                    if (!new || seen == 1f) p.placeRelative(x, (high - p.height) / 2) else p.placeRelativeWithLayer(x, (high - p.height) / 2) { alpha = seen }
                    x += p.width + pair
                }
            }
        }
    }
}

/**
 * A row of hints in the end corner that changes without a jump: a hint that was there slides to its new place, never
 * nearer to the next than a small gap, and one that wasn't fades in once its place is free. All of it is asked while
 * measuring. Places are counted from the row's end, which stays where it is: 0 there, less and less towards its start.
 */
internal class HintGlide(private val scope: kotlinx.coroutines.CoroutineScope) {
    /** How much of the way is left: 1 at the start, 0 there. */
    private var left = androidx.compose.animation.core.Animatable(0f)
    private var move: kotlinx.coroutines.Job? = null
    private var names = emptyList<String>()
    private var wides = IntArray(0)
    private var grows = false
    private var reach = 1
    /** How far each hint that was there stood from its place as the change came. */
    private var off = emptyMap<String, Float>()
    /** Where each stands now. */
    private var stands = emptyMap<String, Int>()
    private var new = emptySet<String>()

    fun isNew(name: String): Boolean = name in new

    /** How much there is of the new ones: nothing until the others are nearly where they belong. */
    val seen: Float get() = if (new.isEmpty()) 1f else (1f - left.value * (off.values.maxOfOrNull { kotlin.math.abs(it) } ?: 0f) / reach).coerceIn(0f, 1f)

    /** Where each of [names] starts now, [wides] wide each, [gap] apart once they are there and never nearer than [least]. [grows]: the close's words are on their way to their full length. */
    fun lefts(names: List<String>, wides: IntArray, gap: Int, least: Int, grows: Boolean): IntArray {
        reach = (gap - least).coerceAtLeast(1)
        val ends = IntArray(names.size)
        var x = 0
        for (i in names.indices.reversed()) { x -= wides[i]; ends[i] = x; x -= gap }
        if (names != this.names || !wides.contentEquals(this.wides)) {
            // The close's own words grow by themselves as it asks, and the row with them.
            val itself = (grows || this.grows) && names == this.names && names.indices.all { "Y" in names[it] || wides[it] == this.wides[it] }
            if (!itself) {
                val going = left.value > 0f
                new = names.filterTo(HashSet()) { it !in stands || going && it in new }
                off = names.withIndex().filter { it.value !in new }.associate { (i, n) -> n to (stands.getValue(n) - ends[i]).toFloat() }
                move?.cancel()
                // From nothing it is simply there.
                val far = off.values.any { it != 0f }
                if (!far) new = emptySet()
                val a = androidx.compose.animation.core.Animatable(if (far) 1f else 0f).also { left = it }
                if (far) move = scope.launch { a.animateTo(0f, Motion.timed(160)); new = emptySet() }
            }
            this.names = names; this.wides = wides
        }
        this.grows = grows
        val part = left.value
        var limit = least
        for (i in names.indices.reversed()) {
            if (names[i] in new) continue
            ends[i] = minOf(ends[i] + Math.round((off[names[i]] ?: 0f) * part), limit - least - wides[i])
            limit = ends[i]
        }
        stands = names.withIndex().associate { (i, n) -> n to ends[i] }
        return ends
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
