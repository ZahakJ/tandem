package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateMapOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.flow.first

/*
 * Y in Play next, the Journal and Achievements: the rows of a game's Y menu on the home (LiftMenu.kt) on a card at
 * the foot of the end side, over the dimmed page. On two screens it is on the bottom one. The page has no Compose
 * focus of its own, so the highlight is kept here and the page hands its keys on.
 */

/** The ring round what is chosen in the four tools: the look's own accent, plain to see in light looks too. */
internal val chosenInk: Color get() = ringFor(Palette.Accent, Themes.live)

object ToolMenu {
    /** [of]: whose menu it is ("trophies"). [about]: what all of its rows are about, over them. */
    class Shown(val of: String, val about: String?, val actions: List<MenuAction>)

    var shown by mutableStateOf<Shown?>(null)
        private set

    /** The row whose choices are in the rows' place. */
    var choosing by mutableStateOf<String?>(null)
        private set
    var at by mutableIntStateOf(0)
        private set
    private var from = 0

    fun isOf(of: String): Boolean = shown?.of == of

    /** What is listed now: the menu, or a row's choices under the way back. */
    val rows: List<MenuAction> get() {
        val s = shown ?: return emptyList()
        val c = s.actions.firstOrNull { it.id == choosing } ?: return s.actions
        return listOf(MenuAction("back", c.label, Glyph.Back, Palette.Lavender) { leave() }) + c.choices.orEmpty().mapIndexed { i, o ->
            MenuAction("ch:$i", o.label, o.glyph ?: c.glyph, c.color, value = if (o.selected) "✓" else null, sub = o.sub, art = o.art) { shown = null; choosing = null; o.pick() }
        }
    }

    fun open(of: String, actions: List<MenuAction>, about: String? = null) {
        if (actions.isEmpty()) return
        choosing = null; at = 0; aDown = false
        shown = Shown(of, about, actions)
        Sounds.select()
    }

    fun close() { if (shown != null) { shown = null; choosing = null; Sounds.back() } }

    /** Away without a sound: the page it is on goes. */
    fun drop(of: String) { if (isOf(of)) { shown = null; choosing = null } }

    private fun leave() { choosing = null; at = from }

    /** B: out of the choices, or away. */
    fun back() { if (choosing != null) { leave(); Sounds.back() } else close() }

    fun pick(i: Int) {
        val row = rows.getOrNull(i) ?: return
        Sounds.select()
        when {
            // On the one chosen now.
            choosing == null && row.choices != null -> { from = i; choosing = row.id; at = 1 + row.choices.indexOfFirst { it.selected }.coerceAtLeast(0) }
            choosing != null -> row.onClick()
            // Gone before the row acts: it may open another.
            else -> { shown = null; row.onClick() }
        }
    }

    /** The row [id] is picked, as with A. */
    fun pick(id: String) = pick(rows.indexOfFirst { it.id == id })

    private var aDown = false
    private var spent = 0

    /** Every key while it is open, and what is left of the press that closed it. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // A new press is not what is left of the old one, whose end may have gone elsewhere.
        if (code == spent) { val fresh = down && repeat == 0; if (!down || fresh) spent = 0; if (!fresh) return true }
        if (shown == null) return false
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> return true
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (!down) return true
                val n = rows.size
                val to = at + if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                // It goes round, as on the home; a held button stops at the end.
                val next = if (to in 0 until n) to else if (repeat == 0 && n > 2) (to + n) % n else at
                if (next != at) { at = next; Sounds.move() }
                return true
            }
        }
        val role = TryOnKeys.of(code) ?: return false
        if (down) { if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } } }
        else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; pick(at) }
        return true
    }

    /** Every other button while it is open: Y and Start put it away. */
    fun onButton(b: Button): Boolean {
        if (shown == null || b == Button.Screenshot || b == Button.Clip) return false
        if (b == Button.Y || b == Button.Start) close()
        return true
    }
}

/** What the buttons do while [of]'s menu is open, in the place of the page's own. False: it is not. */
@Composable
internal fun RowScope.toolMenuHints(of: String): Boolean {
    if (!ToolMenu.isOf(of)) return false
    ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint, onClick = { ToolMenu.pick(ToolMenu.at) })
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { ToolMenu.back() })
    return true
}

/**
 * [of]'s menu, over the whole of the screen it is on. Placed on the page and on the deck; it is drawn on the one that
 * is the bottom screen ([page]: this is the page), or on the only one. The buttons at the foot stay in the light;
 * [unlit] of the width, from the reading side, has none and is dark all the way down.
 */
@Composable
internal fun ToolMenuCard(of: String, page: Boolean, unlit: Float = 0f) {
    if (page != (ScreenRoles.alone || ScreenRoles.libraryOnBottom)) return
    // Its words were picked up when it opened: they don't outlive a change of language.
    val spoken = Lang.revision.intValue
    val opened = remember { intArrayOf(spoken) }
    LaunchedEffect(spoken) { if (opened[0] != spoken) { opened[0] = spoken; ToolMenu.drop(of) } }
    val open = ToolMenu.shown?.takeIf { it.of == of }
    val s = rememberLatest(open) ?: return
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    var came by remember(s) { mutableStateOf(still) }
    LaunchedEffect(s) { came = true }
    val lift = animateFloatAsState(if (open != null && came) 1f else 0f, if (still) tween(0) else spring(0.86f, 520f), label = "tool-menu")
    // Once it has faded it is taken off the page: a card nobody sees would still take the taps meant for what is under it.
    var gone by remember(s) { mutableStateOf(false) }
    LaunchedEffect(s, open == null) { if (open == null) { snapshotFlow { lift.value }.first { it <= 0.001f }; gone = true } }
    if (gone) return
    val foot = 54.dp * textRoom
    val dim = Palette.NightDeep
    val rtl = isRtl
    BoxWithConstraints(
        Modifier.fillMaxSize().then(if (open != null) Modifier.pointerInput(s) { detectTapGestures { if (it.y < size.height - foot.toPx()) ToolMenu.close() } } else Modifier)
            .drawBehind {
                val end = ((size.height - foot.toPx() + 14.dp.toPx()) / size.height).coerceIn(0.1f, 1f)
                val c = dim.copy(alpha = 0.62f * lift.value.coerceIn(0f, 1f))
                val dark = size.width * unlit
                val from = if (rtl) 0f else dark
                if (dark > 0f) drawRect(c, Offset(if (rtl) size.width - dark else 0f, 0f), Size(dark, size.height))
                drawRect(Brush.verticalGradient(0f to c, (end - 18.dp.toPx() / size.height).coerceIn(0f, end) to c, end to c.copy(alpha = 0f)), Offset(from, 0f), Size(size.width - dark, size.height))
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        val n = s.actions.size
        val room = maxHeight - foot - Clear - 10.dp - (if (s.about != null) 26.dp * textRoom else 0.dp)
        val px = LocalDensity.current
        // Lower rows before any is out of sight.
        val row = listOf(LiftRowHeight, 40.dp, 38.dp, 35.dp).firstOrNull { LiftFit.tall(it, n, false, 0.dp, 1f, px) <= room } ?: 38.dp
        // When they do go on, the next one stays wholly out of sight, not a sliver of it at the edge.
        val most = LiftFit.whole(room, row, px).let { if (LiftFit.tall(row, n, false, 0.dp, 1f, px) > it) it - 7.dp else it }
        Column(
            Modifier.padding(end = 16.dp, bottom = foot + Clear).width(minOf(LiftCardWidth * minOf(textRoom, 1.2f), maxWidth - 32.dp))
                .graphicsLayer {
                    val p = lift.value.coerceIn(0f, 1f)
                    alpha = p; translationY = (1f - p) * 24f * density
                    val sc = 0.94f + 0.06f * p
                    scaleX = sc; scaleY = sc
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    shape = RoundedCornerShape(Radius.XL); clip = true; shadowElevation = 22f * density
                }
                .background(Palette.Card.copy(alpha = 1f)).then(if (open != null) Modifier.swallowTaps() else Modifier).testTag("$of-menu"),
        ) {
            if (s.about != null) Text(
                s.about, Modifier.padding(start = 18.dp, end = 18.dp, top = 11.dp), color = Palette.Muted, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(),
            )
            val toEnd = if (isRtl) -1 else 1
            AnimatedContent(ToolMenu.choosing.takeIf { open != null }, transitionSpec = { Motion.turn(if (targetState != null) toEnd else -toEnd) }, label = "tool-menu-level") { level ->
                // A level that goes keeps the rows it had.
                val had = remember(s, level) { arrayOf<List<MenuAction>>(s.actions) }
                val here = open != null && level == ToolMenu.choosing
                if (here) had[0] = ToolMenu.rows
                ToolRows(of, had[0], if (here) ToolMenu.at else null, row, most, still)
            }
        }
    }
}

/** Between the card and the buttons under it. */
private val Clear = 6.dp

/** The rows under the home's gliding light. [at]: the row it is on; null while they go. */
@Composable
private fun ToolRows(of: String, rows: List<MenuAction>, at: Int?, tall: Dp, most: Dp, still: Boolean) {
    val last = remember { intArrayOf(0) }
    if (at != null) last[0] = at
    val on = last[0].coerceIn(0, rows.lastIndex.coerceAtLeast(0))
    val tops = remember { mutableStateMapOf<Int, Float>() }
    val talls = remember { mutableStateMapOf<Int, Float>() }
    val glide = remember { Glide() }
    val scroll = rememberScrollState()
    val px = LocalDensity.current
    val top = tops[on]
    LaunchedEffect(on, top) { glide.moveTo(top ?: return@LaunchedEffect, still) }
    LaunchedEffect(glide, glide.shown) { glide.open(still) }
    LaunchedEffect(on, top, scroll.maxValue) {
        if (top == null || scroll.maxValue == 0) return@LaunchedEffect
        val view = with(px) { most.toPx() }
        val edge = with(px) { (LiftListRoom * 2).toPx() }
        val under = top + (talls[on] ?: 0f) + edge
        val to = if (top < scroll.value) top else if (under > scroll.value + view) under - view else return@LaunchedEffect
        if (still) scroll.scrollTo(to.toInt()) else scroll.animateScrollTo(to.toInt())
    }
    // The colour of what is chosen on the page itself; the rows keep theirs in their pictures.
    val color = chosenInk
    val ink = AnswerInk.theme
    val path = remember { Path() }
    val rtl = isRtl
    val low = with(px) { tall.toPx() }
    Box {
        Box(
            Modifier.heightIn(max = most).verticalScroll(scroll).padding(horizontal = 8.dp, vertical = LiftListRoom).drawBehind {
                val pill = glide.pill(size.width, low, rtl) ?: return@drawBehind
                translate(pill.left, pill.top) { answerLight(ink.lit(color), pill.width, maxOf(low, talls[on] ?: low), 1f, 0f, path) }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEachIndexed { i, a ->
                    key(a.id) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = tall).onPlaced { tops[i] = it.positionInParent().y; talls[i] = it.size.height.toFloat() }
                                .then(if (at != null) Modifier.swallowTaps { ToolMenu.pick(i) } else Modifier).padding(start = rowIconInset, end = RowEndRoom).testTag("$of-menu-${a.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) { LiftFace(a, i == on, tall) }
                    }
                }
            }
        }
        // Rows are never cut in half, so a small arrow says there are more.
        if (scroll.canScrollBackward) GlyphIcon(Glyph.Chevron, Palette.Muted, Modifier.align(Alignment.TopCenter).size(9.dp).graphicsLayer { rotationZ = if (rtl) 90f else -90f })
        if (scroll.canScrollForward) GlyphIcon(Glyph.Chevron, Palette.Muted, Modifier.align(Alignment.BottomCenter).size(9.dp).graphicsLayer { rotationZ = if (rtl) -90f else 90f })
    }
}
