package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import io.github.zahakj.tandem.data.Store
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.music.Playing
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MenuGame
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RaList
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomGrid
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.FitRows
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.OpenStyle
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Squares
import java.io.File
import java.util.Date
import kotlin.math.asin
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The game's page on the lower screen, one of Tandem's ready-made bottom screens (BuiltIn.play): the game's art across
 * the top, what there is to do under it, and beside that the player's own latest pictures or the achievement nearest.
 * It is made of the parts of the menu over the game (InGameLook.kt) in the game's own colours. Its highlight is the
 * companion's (CompanionNav), so nothing here takes Compose's own focus and the box it draws.
 *
 * GamePage draws what it is given. GamePageFace gathers it for the companion: the pictures and the achievements once
 * as the page opens, the time once a minute, and nothing at all while the page isn't there.
 */

/*
 * The page's one grid. Everything starts at PageEdge and ends at it on the other side: the switch, the name, the
 * highlight of every row, the levels. What can be pressed has its sign CellInset inside its own box. Two columns are
 * PageGap apart. Three sizes of words: the name, a row (PageRowWords), and everything small (PageSmallWords).
 */
internal val PageEdge = 24.dp
private val CellInset = 14.dp
private val PageGap = 16.dp
/** The header's line: the switch (drawn over the page by the companion) and the Monitor, the battery and the clock. */
internal val PageHeadTop = 10.dp
internal val PageHeadHigh = 36.dp
/** What the header takes of the page, with the air under it. */
private val HeadRoom = PageHeadTop + PageHeadHigh + 4.dp
private val RowHigh = 40.dp
private val FootHigh = 40.dp
/** Under the levels, and between them and what is over them. */
private val FootBelow = 14.dp
/** The music's line over them. */
private val MusicHigh = 48.dp
private val FootAbove = 8.dp
/** The page's one gap between things that lie on it: the captures, the pictures, the rows that lead away from the game. */
private val ApartGap = 12.dp
private val LeadGap = ApartGap
/** The least of the art: the header and the name with its line of time. */
private val LeastPageArt = 132.dp
/** One of the few apps, with the room to touch it. */
private val AppPlace = 36.dp
private val AppIconSize = 26.dp
/** Between the lit All apps and the first of them, which has some of that room inside its own place. */
private val AppsBefore = ApartGap - (AppPlace - AppIconSize) / 2

/** Arabic falls back to Android's own letters, smaller at the same size (SheetType): a step larger. */
private fun wordsUp() = if (io.github.zahakj.tandem.Lang.locale.language == "ar") 1.1f else 1f
@Composable private fun pageRowWords() = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp * wordsUp(), lineHeight = 20.sp * wordsUp())
@Composable internal fun pageSmallWords() = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp * wordsUp(), lineHeight = 17.sp * wordsUp())

/** One of the levels at the foot; without a [level] only its sign and word (Wi-Fi). */
class PageLevel(val item: CompanionItem, val glyph: Glyph, val level: Float?, val figure: String)

/** The achievement still to get that most players have: its name, what it asks for, how many have it, its picture. */
class PageNearest(val name: String, val what: String, val share: String?, val badge: String?)

/** Something to press in a row. [note] at its end in few characters, [part] a thin line of how far before that. */
class PageCell(val item: CompanionItem, val label: String, val glyph: Glyph, val note: String? = null, val part: Float? = null)

/**
 * A row of the page. [lead]: the first thing to do (the captures side by side, Continue), as buttons the whole width of
 * the page. [apart]: a little air before it. [quiet]: said low (Close game).
 */
class PageRow(val cells: List<PageCell>, val apart: Boolean = false, val quiet: Boolean = false, val lead: Boolean = false) {
    val items: List<CompanionItem> get() = cells.map { it.item }
}

/** A game played lately, for the page with no game running. */
class PageGame(val item: CompanionItem, val name: String, val art: ImageBitmap?)

/** Where everything that can be highlighted lies on the page, and what a finger is on. */
private class PageLight {
    var root: LayoutCoordinates? = null
    val places = mutableStateMapOf<CompanionItem, Rect>()
    var held by mutableStateOf<CompanionItem?>(null)
    /** What the button is down on. */
    var button by mutableStateOf<CompanionItem?>(null)
    fun down(item: CompanionItem) = held == item || button == item
}

/** A part of the page that settles as the page opens ([settling]): where it comes to rest, and what is in it. */
private class PageRest { var outer: LayoutCoordinates? = null; var inner: LayoutCoordinates? = null }
private val LocalPageRest = staticCompositionLocalOf<PageRest?> { null }

private val SettleBy = 8.dp

/** Rises the last of its way as the page opens. What lies in it is known by where it comes to rest ([place]), so the highlight can rise with it. */
private fun Modifier.settling(rest: PageRest, shown: () -> Float): Modifier =
    onPlaced { rest.outer = it }.graphicsLayer { alpha = shown(); translationY = (1f - shown()) * SettleBy.toPx() }.onPlaced { rest.inner = it }

private val LocalPageLight = staticCompositionLocalOf<PageLight?> { null }

/** Where [item] lies, for the highlight. */
@Composable
internal fun Modifier.place(item: CompanionItem): Modifier {
    val light = LocalPageLight.current ?: return this
    val rest = LocalPageRest.current
    DisposableEffect(item) { onDispose { light.places.remove(item) } }
    return onGloballyPositioned { c ->
        val root = light.root?.takeIf { it.isAttached } ?: return@onGloballyPositioned
        val outer = rest?.outer?.takeIf { it.isAttached }; val inner = rest?.inner?.takeIf { it.isAttached }
        val b = if (outer == null || inner == null) root.localBoundingBoxOf(c, clipBounds = false)
            else inner.localBoundingBoxOf(c, clipBounds = false).translate(root.localPositionOf(outer, Offset.Zero))
        if (light.places[item] != b) light.places[item] = b
    }
}

/** A tap on [item]; while a finger is on it the page knows. */
@Composable
internal fun Modifier.press(item: CompanionItem, label: String? = null, role: Role? = null, tap: (CompanionItem) -> Unit): Modifier {
    val light = LocalPageLight.current
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    if (light != null) LaunchedEffect(down) { if (down) light.held = item else if (light.held == item) light.held = null }
    return onlyTouched().clickable(source, indication = null, onClickLabel = label, role = role) { tap(item) }
}

/**
 * A finger along a level: from where the level stands, by as much as the finger goes, so neither a tap nor where it
 * lands moves it. [level] 0 to 1; [slide] is told where it should be.
 */
@Composable
private fun Modifier.dragged(item: CompanionItem, level: Float, track: () -> Float, slide: (CompanionItem, Float) -> Unit): Modifier {
    val light = LocalPageLight.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val now by rememberUpdatedState(level)
    val to by rememberUpdatedState(slide)
    return pointerInput(item, rtl) {
        var at = 0f
        detectHorizontalDragGestures(
            onDragStart = { at = now; light?.held = item },
            onDragEnd = { if (light?.held == item) light.held = null }, onDragCancel = { if (light?.held == item) light.held = null },
        ) { change, by ->
            change.consume()
            // The press lets go as the drag begins: the level stays held under the finger.
            light?.held = item
            at = (at + (if (rtl) -by else by) / track().coerceAtLeast(1f)).coerceIn(0f, 1f)
            to(item, at)
        }
    }
}

/** How far [item] is pressed in, 0 to 1: a finger on it, or the button on the highlighted one. */
@Composable
internal fun given(item: CompanionItem, still: Boolean): State<Float> {
    val light = LocalPageLight.current
    val down = light?.down(item) == true
    return animateFloatAsState(if (down) 1f else 0f, if (still) snap() else tween(if (down) PlayMotion.PRESS_IN_MS else PlayMotion.PRESS_OUT_MS), label = "give")
}

/** A sign that gives a little while it is pressed. */
@Composable
internal fun PageSign(glyph: Glyph, color: Color, give: State<Float>, size: Dp = 18.dp) =
    GlyphIcon(glyph, color, Modifier.size(size).graphicsLayer { val s = 1f - 0.16f * give.value; scaleX = s; scaleY = s })

/**
 * The page. [at]: what the highlight is on, null with touch alone. [say]: a line in place of the time (no game).
 * [notice]: for a moment in place of the levels, so it never covers anything. [alone]: the menu is open on the screen above
 * and has everything there is to do, so the page is what there is to know: the art larger, the latest pictures, the
 * achievement nearest. [recent]: with no game running, the games played lately in one line over the levels.
 * [pieces]: the art's own colours, for what the words need on it; [headed] is told the colour of the header's words there.
 * [pressed]: the button is down on [at]. [note]: the last game's latest note, told with
 * [nearest] where the games played lately leave room. [slide]: a level drawn along to a part of its whole.
 */
@Composable
internal fun GamePage(
    facts: SheetFacts, ink: PlayInk, rows: List<PageRow>, at: CompanionItem?, levels: List<PageLevel>, modifier: Modifier = Modifier,
    apps: List<String> = emptyList(), nearest: PageNearest? = null, say: String? = null, still: Boolean = false, alone: Boolean = false,
    notice: (@Composable () -> Unit)? = null, recent: List<PageGame> = emptyList(), idle: Boolean = false, pieces: ArtPieces? = null, headed: (Color) -> Unit = {}, pressed: Boolean = false,
    note: String? = null, music: Playing? = null, slide: (CompanionItem, Float) -> Unit = { _, _ -> }, page: Page = BuiltIn.openGame,
    /** What the pieces that show the device, and those in a box, are drawn from; its look has the page's colours. */
    env: PieceEnv? = null,
    /** The setup's own ground where that isn't the game's art: then the page has no art along its top. */
    ground: (@Composable () -> Unit)? = null,
    /** Nothing in the setup closes the game: the header does, in place of the battery and the clock. */
    close: String? = null,
    /** The tabs, in a drawing of the page (in a game the companion draws them over it), in the header's colours. */
    tabs: (@Composable (PlayInk) -> Unit)? = null, tap: (CompanionItem) -> Unit = {},
) {
    val light = remember { PageLight() }
    SideEffect { light.button = at.takeIf { pressed } }
    CompositionLocalProvider(LocalPageLight provides light) {
        BoxWithConstraints(modifier.fillMaxSize().background(ink.ground).onPlaced { light.root = it }) {
            val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)
            // The music's line stands over the levels and goes where they go: only while there is music.
            val song = music.takeIf { !alone && CompanionNav.sings(page) }
            val songHigh = if (song != null) with(LocalDensity.current) { MusicHigh.roundToPx().toDp() } else 0.dp
            val least = LeastPageArt + 40.dp * (scale - 1f)
            val line = if (scale > 1.15f) 46.dp else RowHigh
            val shots = facts.shots
            // How far through the set is said once: in the row of the achievements where that is there.
            val count = facts.trophies.takeIf { rows.none { r -> r.cells.any { it.part != null } } }
            val lead = rows.firstOrNull()?.takeIf { it.lead }
            val rest = if (lead != null) rows.drop(1) else rows
            // The games played lately need their pictures and a line of names.
            val leastStrip = if (alone) 0.dp else if (recent.isNotEmpty()) 80.dp + 20.dp * scale else if (idle && (nearest != null || note != null)) 80.dp * scale else 0.dp
            // Alone the page needs a line of pictures and the nearest under its art; with neither, the art has the room.
            val told = shots.isNotEmpty() || nearest != null
            fun listed(p: Piece): List<PageRow> = CompanionNav.part(p, rows, lead) { it.cells.firstOrNull()?.item }
            val sized = env?.chips?.size ?: 0
            /** The strip of games played lately lies under the page's own list. */
            fun strips(p: Piece) = leastStrip > 0.dp && p.dial("part") == "rest"
            /** The rows as they are while the page is alone ([only]) or not. */
            fun laid(only: Boolean): PageLaid {
                val gone = page.pieces.filter { p -> when {
                    env?.marked != null -> false
                    p.kind == Kinds.TROPHIES && p.style == OpenStyle.OPEN -> nearest == null
                    p.kind == Kinds.BUTTONS && p.dial("set") == "chips" -> sized == 0
                    p.kind == Kinds.BUTTONS && p.dial("set") in setOf("game", "apps", "close") -> only || (listed(p).isEmpty() && !strips(p))
                    isLatest(p) -> if (only) !told else idle || !told || rest.size < 3
                    else -> false
                } }.map { it.id }.toSet()
                val there = Squares.settled(page.pieces, gone).filter { it.id !in gone }
                val most = if (if (only) !told else idle && leastStrip == 0.dp) 1f else FitRows.MOST_TITLE
                return PageLaid(there, FitRows.of(there, maxHeight.value, line.value, most, HeadRoom.value) { p -> when {
                    p.kind == Kinds.TITLE && p.style == OpenStyle.OPEN -> FitRows.Need(fixed = (if (p.y == 0) least else least - PageHeadTop - PageHeadHigh).value, grows = true)
                    p.kind == Kinds.BUTTONS && p.style == OpenStyle.LINES -> FitRows.Need(fixed = (FootHigh + songHigh).value)
                    p.kind == Kinds.BUTTONS && p.style == OpenStyle.WIDE && p.dial("set") != "chips" -> FitRows.Need(units = wideLines(listed(p), p.w).size)
                    p.kind == Kinds.BUTTONS && p.style == OpenStyle.ROWS && p.dial("set") != "bar" -> {
                        val mine = listed(p); val air = ApartGap * mine.count { it.apart }
                        // With no game running the art is as tall as while one runs (five rows), so nothing that stays moves.
                        val five = line * (5 - mine.size) + ApartGap + LeadGap - (if (lead != null) line + LeadGap else 0.dp)
                        FitRows.Need(units = mine.size, fixed = (if (strips(p)) maxOf(air + leastStrip, five) else air).value)
                    }
                    isLatest(p) -> if (only) FitRows.Need(fixed = AloneRoom.value * scale) else FitRows.Need(fixed = 40f)
                    else -> openNeed(p, sized, scale)
                } })
            }
            val shape = laid(alone)
            val title = shape.pieces.firstOrNull { it.kind == Kinds.TITLE && it.style == OpenStyle.OPEN }
            // The art ends with the title on it; with the title elsewhere, or none, it is the page's top.
            val onArt = title != null && title.y <= 1
            val artTo = if (onArt) (shape.rows.top(title!!) + shape.rows.height(title)).dp else maxHeight * 0.4f
            val artH by animateDpAsState(artTo, if (still) snap() else tween(PlayMotion.OPEN_MS, easing = PlayMotion.arrive), label = "art")
            // From one whole pixel to another, so what ends a line ends where the page does and not a pixel before it.
            val edge = with(LocalDensity.current) { PageEdge.roundToPx().toDp() }
            val inside = maxWidth - edge * 2
            val square = (inside - PageGap * (BottomGrid.COLUMNS - 1)) / BottomGrid.COLUMNS
            fun left(p: Piece) = (square + PageGap) * p.x
            fun wide(p: Piece) = square * p.w + PageGap * (p.w - 1)
            // Opening: the words settle into place once, a short way.
            val shown = remember { Animatable(if (still) 1f else 0f) }
            LaunchedEffect(Unit) { shown.animateTo(1f, tween(PlayMotion.OPEN_MS, easing = PlayMotion.arrive)) }
            val nameRest = remember { PageRest() }; val bodyRest = remember { PageRest() }; val footRest = remember { PageRest() }
            val nameWide = title?.let(::wide) ?: inside
            /** The name's room is the art's, or its own place and the header's where it stands lower. */
            fun nameRoom(art: Dp) = if (onArt) art else (title?.let { shape.rows.height(it) } ?: 0f).dp + PageHeadTop + PageHeadHigh
            val fit = pageNameFit(facts, nameRoom(artH), nameWide)
            // What the words need on this art, where the art comes to rest.
            val restFit = if (artH == artTo) fit else pageNameFit(facts, nameRoom(artTo), nameWide)
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val along = title?.let(::left) ?: 0.dp
            val figure = title != null && shape.pieces.any { it.kind == Kinds.FRAMES && it.y < title.y + title.h && title.y < it.y + it.h }
            val look = remember(pieces, ink, artTo, maxWidth, restFit.high, restFit.wide, restFit.time, rtl, onArt, along, figure, ground != null) {
                if (ground != null) PageLook(ink.ink, 0f, 1f, 0f)
                // The frame rate beside the title stands on the same art, taller than most names.
                else if (onArt && figure) pageLook(pieces, ink, maxWidth.value, artTo.value, (artTo - maxOf(restFit.high, 72.dp)).value, inside.value, restFit.time.value, rtl)
                else if (onArt) pageLook(pieces, ink, maxWidth.value, artTo.value, (artTo - restFit.high).value, (along + restFit.wide).value, restFit.time.value, rtl)
                else pageLook(pieces, ink, maxWidth.value, artTo.value, artTo.value, 0f, 0f, rtl)
            }
            val head = look.head
            SideEffect { headed(head) }
            if (ground != null) ground() else PageArt(facts, ink, artH, look, still)
            PageHighlight(light, at, ink, still) { if (at == CompanionItem.Monitor) 1f else shown.value }
            val big = LocalDensity.current.fontScale > 1.15f
            /**
             * Where [p] begins across the page, and how wide it is: its squares. But two pictures as wide as a screen is, one over
             * the other, are as tall as the rows: both columns end on one line, and what the pictures don't need of their squares
             * goes to the piece beside them.
             */
            fun across(p: Piece, on: PageLaid, only: Boolean): Pair<Dp, Dp> {
                fun sideWide(q: Piece) = ((on.rows.height(q).dp - ApartGap) / 2 * 16 / 9).coerceIn(inside * 0.28f, inside * (if (big) 0.3f else 0.4f))
                val beside = on.pieces.firstOrNull { q -> !only && isLatest(q) && q.w == 2 && q.x == 4 && on.pieces.none { it.id != q.id && it.x < 4 && it.x + it.w > 4 && it.y < q.y + q.h && q.y < it.y + it.h } }
                val lean = beside != null && p.x + p.w == beside.x && p.y >= beside.y && p.y + p.h <= beside.y + beside.h
                return if (p == beside) sideWide(p).let { inside - it to it } else left(p) to if (lean) inside - sideWide(beside!!) - PageGap - left(p) else wide(p)
            }
            val footTall = with(LocalDensity.current) { FootHigh.roundToPx().toDp() } + songHigh
            val footOver = with(LocalDensity.current) { FootAbove.roundToPx().toDp() }
            val footAt = maxHeight - with(LocalDensity.current) { FootBelow.roundToPx().toDp() } - footTall
            /** Where [p] begins: beside the title too it leaves the header its line. */
            fun below(p: Piece, on: PageLaid): Dp = maxOf(on.rows.top(p).dp, HeadRoom)
            /** [p]'s place: its squares across, and down where the rows lie; what is under the title goes along while the art grows. */
            fun Modifier.at(p: Piece, on: PageLaid, x: Dp = left(p), w: Dp = wide(p)): Modifier {
                val along = if (title != null && p.y > title.y && p.style != OpenStyle.LINES) artH - artTo else 0.dp
                val top = below(p, on)
                val end = (on.rows.top(p) + on.rows.height(p)).dp
                // Levels whose row is the page's foot stand there by whole pixels, and what is over them ends as far above.
                val levels = FitRows.onFoot(on.pieces, on.rows, footAt.value, footTall.value)
                if (p == levels) return offset(x = edge + x, y = footAt).size(w, footTall)
                val met = levels != null && kotlin.math.abs(on.rows.top(levels) - FitRows.GAP_LEVELS - end.value) < 0.1f
                return offset(x = edge + x, y = top + along).size(w, (if (met) footAt - footOver else end) - top)
            }
            Box(Modifier.fillMaxSize()) {
                PageStatus(facts, ink, head, at, still, battery = scale <= 1.15f, Modifier.align(Alignment.TopEnd), monitor = !CompanionNav.measures(page), close, tap)
                tabs?.let { Box(Modifier.padding(start = PageEdge - 8.dp, top = PageHeadTop)) { it(headInk(ink, head)) } }
                // The nearest's own block has the way through the set; where there is none the line of time has it.
                val inTime = if (alone && !(nearest != null && shots.size < 3)) facts.trophies else null
                if (title != null) Box(Modifier.offset(x = left(title), y = if (onArt) 0.dp else shape.rows.top(title).dp).size(wide(title) + edge * 2, if (onArt) artH else shape.rows.height(title).dp).testTag("piece")) {
                    // On a page that shows how the game runs, the line under its name says it in words.
                    val verdict = if (!CompanionNav.measures(page) || env?.timed != true) null else env.snap?.let { verdictText(verdictSeen(it)) }
                    PageName(facts, verdict?.first ?: say, ink, fit, Modifier.align(Alignment.BottomStart).settling(nameRest) { shown.value }, count = inTime, dot = verdict?.second)
                }
                androidx.compose.animation.AnimatedContent(
                    alone, Modifier.fillMaxSize().settling(bodyRest) { shown.value }, label = "page",
                    transitionSpec = {
                        val ms = if (still) 0 else PlayMotion.OPEN_MS
                        (androidx.compose.animation.fadeIn(tween(ms)) togetherWith androidx.compose.animation.fadeOut(tween(ms))).using(null)
                    },
                ) { only ->
                    val on = if (only == alone) shape else laid(only)
                    val lay = on.rows
                    CompositionLocalProvider(LocalPageRest provides bodyRest) { Box(Modifier.fillMaxSize()) {
                        for (p in on.pieces) if (p.id != title?.id && p.style != OpenStyle.LINES) androidx.compose.runtime.key(p.id) {
                            val (x, w) = across(p, on, only)
                            Box(Modifier.at(p, on, x, w).testTag("piece")) {
                                when {
                                    p.kind == Kinds.BUTTONS && p.style == OpenStyle.WIDE && p.dial("set") != "chips" -> PageWide(wideLines(listed(p), p.w), ink, lay.unit.dp, still, tap)
                                    p.kind == Kinds.BUTTONS && p.style == OpenStyle.ROWS && p.dial("set") != "bar" -> Column(Modifier.fillMaxSize()) {
                                        PageList(listed(p), ink, if (p.w >= CompanionNav.APPS_WIDE) apps else emptyList(), lay.unit.dp, w, still, tap, ends = x + w >= inside - 1.dp)
                                        if (strips(p)) PageRecent(recent, nearest, note, count, ink, still, Modifier.weight(1f), tap)
                                    }
                                    isLatest(p) -> if (only) PageKnown(facts, nearest, ink, Modifier) else {
                                        // As a screen is wide, but never taller than its share of the rows: on a low screen or beside few rows it is cut instead of standing over what is next to it.
                                        val tall = lay.height(p).dp
                                        PageSide(shots, nearest, count, ink, minOf(w * 9 / 16, if (shots.size > 1 || nearest != null) (tall - ApartGap) / 2 else tall))
                                    }
                                    p.kind == Kinds.TROPHIES && p.style == OpenStyle.OPEN -> nearest?.let { PageNext(it, count, ink, brief = p.h == 1) }
                                    else -> env?.let { PieceView(p, it) }
                                }
                            }
                        }
                    } }
                }
                Box(Modifier.fillMaxSize().settling(footRest) { shown.value }) {
                    for (p in shape.pieces) if (p.kind == Kinds.BUTTONS && p.style == OpenStyle.LINES) Box(Modifier.at(p, shape)) {
                        CompositionLocalProvider(LocalPageRest provides footRest) { Column(Modifier.fillMaxSize()) {
                            if (song != null) PageMusic(song, ink, still, Modifier.height(songHigh).past(CellInset, CellInset), tap)
                            // For a moment a capture's notice has the levels' place; it never covers anything.
                            Box(Modifier.fillMaxWidth().weight(1f)) { if (notice != null) notice() else PageLevels(levels, ink, still, Modifier.past(CellInset, CellInset), slide, tap) }
                        } }
                    }
                }
                // A page without levels as lines: the notice has its foot, over the last row, or a capture that failed would say nothing.
                if (notice != null && shape.pieces.none { it.kind == Kinds.BUTTONS && it.style == OpenStyle.LINES }) Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(ink.ground).padding(start = PageEdge, end = PageEdge, bottom = FootBelow).height(FootHigh),
                ) { notice() }
                // Being arranged: the line round the piece, what the editor draws over each, and the finger.
                if (env != null && (env.marked != null || env.over != null)) for (p in shape.pieces) androidx.compose.runtime.key(p.id) {
                    // The title ends right where the next row begins, so its line stays above that; elsewhere there is a gap to stand in.
                    val top = below(p, shape)
                    val foot = (shape.rows.top(p) + shape.rows.height(p)).dp + if (p == title) (-5).dp else 4.dp
                    val (x, w) = across(p, shape, alone)
                    Box(Modifier.offset(x = edge + x - 8.dp, y = top - 4.dp).size(w + 16.dp, foot - top + 4.dp)) {
                        if (env.marked == p.id) Box(Modifier.fillMaxSize().border(if (env.held) 4.dp else 3.dp, Palette.Mint, RoundedCornerShape(12.dp)).background(Palette.Mint.copy(alpha = if (env.held) 0.16f else 0.05f), RoundedCornerShape(12.dp)))
                        env.over?.invoke(this, p)
                    }
                }
                env?.touch?.let { touch ->
                    val d = LocalDensity.current
                    val step = with(d) { (square + PageGap).toPx() }; val from = with(d) { edge.toPx() }
                    Box(Modifier.fillMaxSize().arranged(touch, PageCells(shape.rows, from, step, rtl, d.density)))
                }
            }
        }
    }
}

/** One of the page's own pieces by itself: how the studio offers it. */
@Composable
internal fun OpenAlone(p: Piece, env: PieceEnv) {
    val ink = inkOf(env.look)
    val rows = pageRows(CompanionNav.list(true, env.tools, env.apps), armed = false, clipStarting = false, count = null)
    val mine = CompanionNav.part(p, rows, rows.firstOrNull { it.lead }) { it.cells.firstOrNull()?.item }
    val next = drawnNearest(env)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        val high = maxHeight; val wide = maxWidth
        when {
            p.kind == Kinds.TITLE -> Column {
                Text(env.info.title, style = MaterialTheme.typography.titleLarge.forNames().copy(fontWeight = FontWeight.ExtraBold), color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playingWords(sheetTime(env.now - env.info.start)), style = pageSmallWords(), color = ink.ink, maxLines = 1)
            }
            p.style == OpenStyle.LINES -> Box(Modifier.height(FootHigh)) { PageLevels(pageLevels(env.levels), ink, true, Modifier.past(CellInset, CellInset), { _, _ -> }, env.tap) }
            p.style == OpenStyle.WIDE -> PageWide(wideLines(mine, p.w).take((high / RowHigh).toInt().coerceAtLeast(1)), ink, RowHigh, true, env.tap)
            p.kind == Kinds.BUTTONS -> PageList(mine.take((high / RowHigh).toInt().coerceAtLeast(1)), ink, env.apps.take(CompanionNav.LIST_APPS), RowHigh, wide, true, env.tap)
            p.kind == Kinds.TROPHIES -> next?.let { PageNext(it, null, ink, brief = p.h == 1) }
            // Two pictures as they lie on the page: the game's own art stands for them.
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) { repeat(2) { Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp))) { ArtCard(env) } } }
        }
    }
}

/** A finger on the page while it is arranged: a tap picks, a drag takes the piece along, square by square. */
@Composable
internal fun Modifier.arranged(touch: PieceTouch, now: PageCells): Modifier {
    val lie by rememberUpdatedState(now)
    return this.pointerInput(touch) { detectTapGestures { o -> lie.at(o).let { touch.tap(it.first, it.second) } } }
    .pointerInput(touch) {
        var last: Pair<Int, Int>? = null
        // The rows as they lie when the finger comes down, until it lifts: they shift under it while the piece moves.
        var cell = lie
        detectDragGestures(
            onDragStart = { o -> cell = lie; last = cell.at(o).also { touch.grab(it.first, it.second) } }, onDragEnd = { touch.release() }, onDragCancel = { touch.release() },
        ) { change, _ ->
            change.consume()
            val c = cell.at(change.position)
            if (c != last) { last = c; touch.drag(c.first, c.second) }
        }
    }
}

/** Where the squares lie under a finger: the rows as they are now, the first square's edge [from] and from one to the next [step] pixels. A thing of its own, never equal to the one before: two references to one local function are, whatever they hold. */
internal class PageCells(private val rows: FitRows.Laid, private val from: Float, private val step: Float, private val rtl: Boolean, private val density: Float) {
    fun at(o: Offset): Pair<Int, Int> = ((o.x - from) / step).toInt().coerceIn(0, BottomGrid.COLUMNS - 1).let { if (rtl) BottomGrid.COLUMNS - 1 - it else it } to rows.row(o.y / density)
}

/** The pieces that are there now, on the room the ones with nothing to show leave, and how tall their rows are. */
private class PageLaid(val pieces: List<Piece>, val rows: FitRows.Laid)

private fun isLatest(p: Piece) = p.kind == Kinds.PICTURE && p.style == OpenStyle.OPEN && p.dial("of") == "latest"

/** What stands side by side in a piece [w] squares wide: a button has at least two squares, so its word is whole. */
private fun wideLines(rows: List<PageRow>, w: Int): List<List<PageCell>> = rows.flatMap { it.cells }.chunked((w / 2).coerceAtLeast(1))

/** As wide as its place and past it by [start] and [end]: signs and figures stand on the page's edges, and the highlight reaches round them. */
internal fun Modifier.past(start: Dp, end: Dp = 0.dp) = layout { m, c ->
    val out = start.roundToPx()
    val w = c.maxWidth + out + end.roundToPx()
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.placeRelative(-out, 0) }
}

/**
 * The one highlight, Tandem's own (AnswerRow.kt): a raised shape with a light on its leading edge, which slides from
 * what it was on to what it is on. A picture (an app, a game) gets the same light as a frame round it. [shown]: how far
 * what it is on has settled as the page opens; the light comes and rises with it.
 */
@Composable
private fun PageHighlight(light: PageLight, at: CompanionItem?, ink: PlayInk, still: Boolean, shown: () -> Float) {
    val target = at?.let { light.places[it] }
    val box = remember { Animatable(target ?: Rect.Zero, Rect.VectorConverter) }
    var there by remember { mutableStateOf(false) }
    LaunchedEffect(target, still) {
        if (target == null) { there = false; return@LaunchedEffect }
        if (!there || still) { box.snapTo(target); there = true } else box.animateTo(target, tween(PlayMotion.STEP_MS, easing = PlayMotion.arrive))
    }
    val down = at != null && light.down(at)
    val give by animateFloatAsState(if (down) 1f else 0f, if (still) snap() else tween(if (down) PlayMotion.PRESS_IN_MS else PlayMotion.PRESS_OUT_MS), label = "light-give")
    val framed = at is CompanionItem.App || at is CompanionItem.Game
    val lit = remember(ink) { AnswerInk(ink.ink, ink.quiet, lerp(ink.ground, ink.ink, 0.14f), ink.mark, lerp(ink.mark, ink.ink, 0.35f)) }
    val path = remember { Path() }
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = shown(); translationY = (1f - shown()) * SettleBy.toPx() }.drawBehind {
        if (!there || target == null) return@drawBehind
        val r = box.value
        if (!framed) translate(r.left, r.top) { answerLight(lit, r.width, r.height, 1f, give, path) }
        else {
            val out = 3.dp.toPx() * (1f - 0.4f * give)
            val round = CornerRadius(8.dp.toPx() + out)
            for (i in 1..3) {
                val o = out + i * 1.6f.dp.toPx()
                drawRoundRect(ink.mark.copy(alpha = 0.07f), Offset(r.left - o, r.top - o), Size(r.width + 2 * o, r.height + 2 * o), CornerRadius(8.dp.toPx() + o))
            }
            drawRoundRect(ink.mark, Offset(r.left - out, r.top - out), Size(r.width + 2 * out, r.height + 2 * out), round, Stroke(2.dp.toPx()))
        }
    })
}

/**
 * The game's art under the whole top of the page: as it is for its upper part, then one soft curve into the page's ground,
 * which has the art's own tone, as low down as the name on it allows ([look]). Without art the ground carries it: two soft rounds of the page's mark.
 */
@Composable
private fun PageArt(facts: SheetFacts, ink: PlayInk, height: Dp, look: PageLook, still: Boolean) {
    // The curve hangs from the art's foot, so it goes along while the art grows; another need moves it, never by a jump.
    val move = if (still) snap<Float>() else tween(PlayMotion.OPEN_MS, easing = PlayMotion.arrive)
    val movedFrom by animateFloatAsState(look.from, move, label = "fade-from")
    val movedTo by animateFloatAsState(look.to, move, label = "fade-to")
    val movedShade by animateFloatAsState(look.shade, move, label = "head-shade")
    // A snap still comes a frame late: standing still, the art would be seen bright for that frame.
    val from = if (still) look.from else movedFrom; val to = if (still) look.to else movedTo; val shade = if (still) look.shade else movedShade
    val fade = remember(ink.ground, height, from, to) { pageFade(ink.ground, height.value, from, to) }
    if (facts.art != null) Image(
        facts.art, null,
        Modifier.fillMaxWidth().height(height).drawWithContent {
            drawContent()
            drawRect(fade)
            // Behind the header only as much as its words need on this art: nothing at all on most.
            val head = (PageHeadTop + PageHeadHigh).toPx() * HEAD_TAIL
            if (shade > 0f) drawRect(
                Brush.verticalGradient(0f to ink.ground.copy(alpha = shade), 1f / HEAD_TAIL to ink.ground.copy(alpha = shade), 0.7f to ink.ground.copy(alpha = shade * 0.5f), 1f to ink.ground.copy(alpha = 0f), endY = head),
                size = Size(size.width, head),
            )
        },
        contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
    ) else Canvas(Modifier.fillMaxWidth().height(height)) {
        drawRect(Brush.verticalGradient(listOf(lerp(ink.ground, ink.mark, 0.2f), ink.ground)))
        val c = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width * 0.22f else size.width * 0.78f, 0f)
        drawCircle(Brush.radialGradient(listOf(ink.mark.copy(alpha = 0.22f), ink.mark.copy(alpha = 0f)), c, size.height * 0.95f), size.height * 0.95f, c)
    }
}

/** The game's logo where it has one, else its name, always whole when it can be; under it the line of time. */
@Composable
private fun PageName(facts: SheetFacts, say: String?, ink: PlayInk, fit: NameFit, modifier: Modifier, count: Pair<Int, Int>?, dot: Color? = null) = Column(modifier.fillMaxWidth().padding(horizontal = PageEdge)) {
    if (facts.logo != null) Image(
        facts.logo, facts.title, Modifier.height(fit.logo).padding(bottom = 6.dp).fillMaxWidth(0.56f), contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
    ) else Text(facts.title, style = fit.style, color = ink.ink, maxLines = fit.lines, overflow = TextOverflow.Ellipsis)
    if (dot == null) PageTime(facts, say, ink, Modifier.padding(top = 4.dp, bottom = 12.dp), count)
    else Row(Modifier.padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(onGround(dot, ink), androidx.compose.foundation.shape.CircleShape))
        Text(say.orEmpty(), Modifier.padding(start = 7.dp), style = pageSmallWords(), color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How the name stands: its style and lines, or its [logo]'s height, how [wide] it is, and how [high] with the line of [time] under it. */
private class NameFit(val style: androidx.compose.ui.text.TextStyle, val lines: Int, val logo: Dp, val wide: Dp, val high: Dp, val time: Dp)

@Composable
private fun pageNameFit(facts: SheetFacts, height: Dp, width: Dp): NameFit {
    val measure = rememberTextMeasurer()
    val d = LocalDensity.current
    val base = MaterialTheme.typography.titleLarge.forNames().copy(fontWeight = FontWeight.ExtraBold)
    val wide = with(d) { width.roundToPx() }
    val scale = d.fontScale.coerceIn(1f, 1.3f)
    // What the header and the line of time leave of the art.
    val room = with(d) { (height - PageHeadTop - PageHeadHigh - 8.dp - 34.dp * scale).toPx() }
    // The largest that stands whole: smaller steps and more lines before it is ever cut.
    val (style, lines) = remember(facts.title, wide, room, d, base) {
        val steps = listOf(28 to 1, 24 to 1, 24 to 2, 20 to 1, 20 to 2, 16 to 2, 16 to 3).map { (size, n) -> base.copy(fontSize = size.sp, lineHeight = (size + 5).sp) to n }
        fun high(s: androidx.compose.ui.text.TextStyle, n: Int) = with(d) { s.lineHeight.toPx() } * n
        steps.firstOrNull { (s, n) ->
            high(s, n) <= room && !measure.measure(facts.title, s, TextOverflow.Clip, maxLines = n, constraints = Constraints(maxWidth = wide)).hasVisualOverflow
        } ?: steps.last { (s, n) -> high(s, n) <= room || n == 1 }
    }
    val logo = with(d) { room.toDp() }.coerceIn(28.dp, 64.dp)
    val time = with(d) { pageSmallWords().lineHeight.toDp() } + 16.dp
    val drawn = remember(facts.title, style, lines, wide, d) { measure.measure(facts.title, style, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = wide)).size }
    return with(d) { if (facts.logo != null) NameFit(style, lines, logo, width * 0.56f, time + logo, time) else NameFit(style, lines, logo, drawn.width.toDp(), time + drawn.height.toDp(), time) }
}

/** The Monitor (its figure while it measures, else its sign), the battery and the clock: words on the art, in the switch's line. */
@Composable
private fun PageStatus(
    facts: SheetFacts, ink: PlayInk, head: Color, at: CompanionItem?, still: Boolean, battery: Boolean, modifier: Modifier, monitor: Boolean, close: String?, tap: (CompanionItem) -> Unit,
) {
    val on = at == CompanionItem.Monitor
    val words = pageSmallWords()
    Row(modifier.padding(top = PageHeadTop, end = PageEdge).height(PageHeadHigh), verticalAlignment = Alignment.CenterVertically) {
        val give = given(CompanionItem.Monitor, still)
        if (monitor) Box(
            Modifier.fillMaxHeight().padding(vertical = 3.dp).place(CompanionItem.Monitor).press(CompanionItem.Monitor, Tx.s(R.string.screens_panel_monitor), tap = tap).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            // On the art these are the header's colour; the Monitor alone changes with the highlight on it.
            val lit = if (on) ink.ink else head
            if (facts.pace != null) Text(asOne(facts.pace), style = words, color = lit, maxLines = 1) else PageSign(Glyph.Monitor, lit, give, 17.dp)
        }
        if (close != null) {
            Row(
                Modifier.fillMaxHeight().padding(vertical = 3.dp).place(CompanionItem.CloseGame).press(CompanionItem.CloseGame, role = Role.Button, tap = tap).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val lit = if (at == CompanionItem.CloseGame) ink.ink else head
                PageSign(Glyph.CloseWindow, lit, given(CompanionItem.CloseGame, still), 15.dp)
                Text(close, Modifier.padding(start = 8.dp), style = words, color = lit, maxLines = 1)
            }
            return@Row
        }
        if (battery && facts.battery != null) SheetBattery(facts, head.copy(alpha = HEAD_QUIET), Modifier.padding(start = 10.dp), words)
        facts.clock?.let { Text(it, Modifier.padding(start = if (battery && facts.battery != null) 12.dp else 10.dp), style = words, color = head, maxLines = 1) }
    }
}

/** "Playing 21 min", then all the sittings together; or [say]. Its height is the same with nothing to tell. [count]: the way through the set at its end. */
@Composable
private fun PageTime(facts: SheetFacts, say: String?, ink: PlayInk, modifier: Modifier, count: Pair<Int, Int>? = null) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val small = pageSmallWords()
    val first = say ?: facts.now?.let(::playingWords)
    // The words have all the room the count leaves: sharing it with an empty space cut "Playing 21 min" in large text.
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        Text(first.orEmpty(), Modifier.weight(1f, fill = false), style = small, color = if (say == null) ink.ink else ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (first != null) facts.total?.let {
            Text("  ·  ", style = small, color = ink.quiet)
            Text(it, style = small, color = ink.quiet, maxLines = 1)
        }
    }
    if (count != null && count.second > 0) {
        Spacer(Modifier.width(20.dp))
        GlyphIcon(Glyph.Trophy, ink.quiet, Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        PageTrack(count.first.toFloat() / count.second, ink, Modifier.width(84.dp), 4.dp)
        Spacer(Modifier.width(8.dp))
        Text(ltr("${count.first} / ${count.second}"), style = small, color = ink.quiet, maxLines = 1)
    }
}

/** Buttons side by side, each as wide as the others on its line. */
@Composable
private fun PageWide(lines: List<List<PageCell>>, ink: PlayInk, rowH: Dp, still: Boolean, tap: (CompanionItem) -> Unit) = Column(Modifier.fillMaxWidth()) {
    for (line in lines) Row(Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(LeadGap)) {
        for (c in line) PageCellFace(c, ink, quiet = false, button = true, part = true, still, Modifier.weight(1f).fillMaxHeight(), tap)
    }
}

/** What there is to do, a row each; the player's few apps stand beside All apps, as many as [wide] has room for. */
@Composable
private fun PageList(rows: List<PageRow>, ink: PlayInk, apps: List<String>, rowH: Dp, wide: Dp, still: Boolean, tap: (CompanionItem) -> Unit, /** They end where the page does. */ ends: Boolean = false) {
    val big = LocalDensity.current.fontScale > 1.15f
    for (row in rows) {
        if (row.apart) Spacer(Modifier.height(ApartGap))
        Row(Modifier.fillMaxWidth().height(rowH)) {
            val shelf = row.cells.size == 1 && row.cells[0].item == CompanionItem.AllApps && apps.isNotEmpty()
            for (c in row.cells) PageCellFace(c, ink, row.quiet, button = false, part = !big, still, Modifier.weight(1f).fillMaxHeight(), tap, ends = ends && !shelf && c === row.cells.last())
            if (shelf) PageApps(appsBeside(row.cells[0].label, apps, wide), tap)
        }
    }
}

/** One thing to press: its sign, its word, and at its end how far (the achievements). As a [button] it stands on a little ground of its own. */
@Composable
internal fun PageCellFace(c: PageCell, ink: PlayInk, quiet: Boolean, button: Boolean, part: Boolean, still: Boolean, modifier: Modifier, tap: (CompanionItem) -> Unit, ends: Boolean = false) {
    val give = given(c.item, still)
    Row(
        modifier.then(if (button) Modifier.background(ink.ink.copy(alpha = 0.06f), RoundedCornerShape(AnswerCorner)) else Modifier.past(CellInset, if (ends) CellInset else 0.dp))
            .place(c.item).press(c.item, role = Role.Button, tap = tap).padding(horizontal = CellInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageSign(c.glyph, if (button) ink.mark else ink.quiet, give)
        Spacer(Modifier.width(12.dp))
        Text(c.label, Modifier.weight(1f), style = pageRowWords(), color = if (quiet) ink.quiet else ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (part) c.part?.let { PageTrack(it, ink, Modifier.padding(start = 10.dp).width(48.dp), 4.dp) }
        c.note?.let { Text(ltr(it), Modifier.padding(start = 10.dp), style = pageSmallWords(), color = ink.quiet, maxLines = 1) }
    }
}

/** As many of the row's [apps] as stand clear of its [label] in [width]. */
@Composable
private fun appsBeside(label: String, apps: List<String>, width: Dp): List<String> {
    val measure = rememberTextMeasurer()
    val style = pageRowWords()
    val words = with(LocalDensity.current) { remember(label, style, this) { measure.measure(label, style, maxLines = 1).size.width }.toDp() }
    // The row's inside before its words is its edge, its sign and the space after it.
    val n = ((width - CellInset - 30.dp - words - AppsBefore) / AppPlace).toInt().coerceIn(1, apps.size)
    return apps.take(n)
}

/** What the page needs under its art while it stands alone. */
private val AloneRoom = 182.dp

/** The player's music, quiet, in the page's own line: the cover and the song open the music app, play and next stand at its end. */
@Composable
private fun PageMusic(p: Playing, ink: PlayInk, still: Boolean, modifier: Modifier, tap: (CompanionItem) -> Unit) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val open = CompanionItem.Music(MusicDo.Open)
    val lines = MusicInk.of(ink)
    Song(p, Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp).place(open).press(open, Tx.s(R.string.music_title), Role.Button, tap).padding(horizontal = CellInset)) { s ->
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            AlbumCover(s, Modifier.size(34.dp))
            Spacer(Modifier.width(12.dp))
            SongWords(s, lines, Modifier.weight(1f))
        }
    }
    PlayerWay { for (what in listOf(MusicDo.Toggle, MusicDo.Next)) {
        val item = CompanionItem.Music(what)
        val give = given(item, still)
        val glyph = if (what == MusicDo.Next) Glyph.Skip else if (p.playing) Glyph.Pause else Glyph.Play
        val words = Tx.s(if (what == MusicDo.Next) R.string.music_next else if (p.playing) R.string.music_pause else R.string.music_play)
        Box(
            Modifier.width(52.dp).fillMaxHeight().padding(vertical = 3.dp).place(item).press(item, words, Role.Button, tap).semantics { contentDescription = words },
            contentAlignment = Alignment.Center,
        ) { PageSign(glyph, ink.ink, give, 19.dp) }
    } }
}

/** The page alone: the latest three in one line and the nearest in words under them; with fewer pictures the nearest beside them. */
@Composable
private fun PageKnown(facts: SheetFacts, nearest: PageNearest?, ink: PlayInk, modifier: Modifier) {
    val small = pageSmallWords()
    val shots = facts.shots
    if (shots.size < 3) {
        Row(modifier.fillMaxSize().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(PageGap)) {
            for (s in shots) if (nearest == null) PageShot(s, Modifier.weight(1f).fillMaxHeight())
            if (nearest != null) {
                if (shots.isNotEmpty()) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (s in shots) PageShot(s, Modifier.fillMaxWidth().weight(1f)) }
                Box(Modifier.weight(1f)) { PageNext(nearest, facts.trophies, ink) }
            }
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val tall = (maxWidth - 20.dp) / 3 * 9 / 16
        Column(Modifier.fillMaxSize()) {
            Text(Tx.s(R.string.screens_comp_latest), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // As wide as they are on a screen, or lower where there isn't the room; the words under them are always whole.
            Row(Modifier.padding(top = 8.dp).weight(1f, fill = false).heightIn(max = tall).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (s in shots.take(3)) PageShot(s, Modifier.weight(1f).fillMaxHeight())
            }
            if (nearest != null) {
                Text(Tx.s(R.string.screens_comp_nearest), Modifier.padding(top = 10.dp), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(nearest.name, Modifier.padding(top = 2.dp), style = pageRowWords(), color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PageShot(s: ImageBitmap, modifier: Modifier) = Image(s, null, modifier.testTag("shot").clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)

/** The player's own few apps at the end of their row, each one to open. */
@Composable
private fun PageApps(apps: List<String>, tap: (CompanionItem) -> Unit) {
    // The last one ends where the page does, on the line of everything else.
    Row(Modifier.fillMaxHeight().padding(start = AppsBefore).offset(x = (AppPlace - AppIconSize) / 2), verticalAlignment = Alignment.CenterVertically) {
        for (pkg in apps) {
            val item = CompanionItem.App(pkg)
            Box(Modifier.fillMaxHeight().press(item, tap = tap).width(AppPlace), contentAlignment = Alignment.Center) {
                AppIcon(pkg, Modifier.size(AppIconSize).place(item).clip(RoundedCornerShape(7.dp)))
            }
        }
    }
}

/**
 * Beside the rows, calm: the latest picture, or the latest two, each whole and as wide as a screen is, one over the
 * other; with one or none the achievement nearest takes the rest.
 */
@Composable
private fun PageSide(shots: List<ImageBitmap>, nearest: PageNearest?, count: Pair<Int, Int>?, ink: PlayInk, tall: Dp) = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(ApartGap)) {
    for (s in shots.take(2)) PageShot(s, Modifier.fillMaxWidth().height(tall))
    if (nearest != null && shots.size < 2) Box(Modifier.fillMaxWidth().weight(1f).padding(top = if (shots.isEmpty()) 10.dp else 0.dp)) { PageNext(nearest, count, ink, brief = shots.isNotEmpty()) }
}

/** The achievement nearest, in words on the page's own ground: no box. [brief]: under a picture, its name and what it asks for, or the way through the set where no row says that. */
@Composable
private fun PageNext(next: PageNearest, count: Pair<Int, Int>?, ink: PlayInk, brief: Boolean = false) {
    val small = pageSmallWords()
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Its sign stands where the picture comes, and stays when there is none to be had.
            if (!brief) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(ink.raised), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Trophy, ink.quiet, Modifier.size(18.dp))
                    if (next.badge != null) AsyncImage(next.badge, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.width(12.dp))
            }
            Text(Tx.s(R.string.screens_comp_nearest), Modifier.weight(1f), style = small, color = ink.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(if (brief) 2.dp else 10.dp))
        Text(next.name, style = pageRowWords(), color = ink.ink, maxLines = if (brief) 1 else 2, overflow = TextOverflow.Ellipsis)
        if (!brief) {
            Spacer(Modifier.height(4.dp))
            // As many lines as there is room for.
            Text(next.what, Modifier.weight(1f, fill = false), style = small, color = ink.quiet, overflow = TextOverflow.Ellipsis)
            next.share?.let { Text(it, Modifier.padding(top = 6.dp), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        else if (count == null) Text(next.what, Modifier.padding(top = 2.dp).weight(1f, fill = false), style = small, color = ink.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (count != null && count.second > 0) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PageTrack(count.first.toFloat() / count.second, ink, Modifier.weight(1f), 4.dp)
            Text(ltr("${count.first} / ${count.second}"), Modifier.padding(start = 10.dp), style = small, color = ink.quiet, maxLines = 1)
        }
    }
}

/**
 * With no game running: the games played lately in one line, their pictures all one shape, each to start. Where they
 * leave half of it or more, the last game's nearest achievement is told there, or else its latest note.
 */
@Composable
private fun PageRecent(games: List<PageGame>, nearest: PageNearest?, note: String?, count: Pair<Int, Int>?, ink: PlayInk, still: Boolean, modifier: Modifier, tap: (CompanionItem) -> Unit) {
    val small = pageSmallWords()
    Row(modifier.fillMaxWidth().padding(top = ApartGap), horizontalArrangement = Arrangement.spacedBy(ApartGap)) {
        for (g in games.take(CompanionNav.IDLE_GAMES)) {
            val give = given(g.item, still)
            Column(Modifier.weight(1f).fillMaxHeight().press(g.item, g.name, tap = tap)) {
                Box(
                    Modifier.fillMaxWidth().weight(1f).place(g.item).graphicsLayer { val s = 1f - 0.04f * give.value; scaleX = s; scaleY = s }.clip(RoundedCornerShape(8.dp)).background(ink.raised),
                    contentAlignment = Alignment.Center,
                ) {
                    if (g.art != null) Image(g.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else GlyphIcon(Glyph.Gamepad, ink.quiet, Modifier.size(20.dp))
                }
                Text(g.name, Modifier.padding(top = 5.dp), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val free = CompanionNav.IDLE_GAMES - games.size
        if (free >= 2 && (nearest != null || note != null)) {
            if (games.isNotEmpty()) Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(free.toFloat()).fillMaxHeight()) {
                Text(Tx.s(if (nearest != null) R.string.screens_comp_nearest else R.string.screens_comp_notes), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(nearest?.name ?: note.orEmpty(), Modifier.padding(top = 2.dp), style = pageRowWords(), color = ink.ink, maxLines = if (nearest != null) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (nearest != null) {
                    Text(nearest.what, Modifier.padding(top = 2.dp).weight(1f, fill = false), style = small, color = ink.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (count != null && count.second > 0) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        PageTrack(count.first.toFloat() / count.second, ink, Modifier.width(84.dp), 4.dp)
                        Text(ltr("${count.first} / ${count.second}"), Modifier.padding(start = 10.dp), style = small, color = ink.quiet, maxLines = 1)
                    }
                }
            }
        } else repeat(free) { Spacer(Modifier.weight(1f)) }
    }
}

/** A level as a line thick enough to see at a glance, in the page's mark. */
@Composable
private fun PageTrack(part: Float, ink: PlayInk, modifier: Modifier, high: Dp = 6.dp) {
    Canvas(modifier.height(high)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(ink.ink.copy(alpha = 0.14f), size = size, cornerRadius = r)
        val w = (size.width * part.coerceIn(0f, 1f)).let { if (it > 0f) it.coerceAtLeast(size.height) else 0f }
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
        if (w > 0f) drawRoundRect(ink.mark, Offset(x, 0f), Size(w, size.height), r)
    }
}

/** Brightness and volume as lines with their figure, and Wi-Fi as its sign and word: in the rows' own line, each large enough for a finger. */
@Composable
private fun PageLevels(levels: List<PageLevel>, ink: PlayInk, still: Boolean, modifier: Modifier, slide: (CompanionItem, Float) -> Unit, tap: (CompanionItem) -> Unit) {
    val small = pageSmallWords()
    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (l in levels) {
            val give = given(l.item, still)
            val track = remember { floatArrayOf(0f) }
            Row(
                (if (l.level != null) Modifier.weight(1f) else Modifier).fillMaxHeight().place(l.item)
                    .then(if (l.level != null) Modifier.dragged(l.item, l.level, { track[0] }, slide) else Modifier).press(l.item, tap = tap).padding(horizontal = CellInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PageSign(l.glyph, ink.quiet, give)
                Spacer(Modifier.width(12.dp))
                if (l.level != null) {
                    PageTrack(l.level, ink, Modifier.weight(1f).onSizeChanged { track[0] = it.width.toFloat() })
                    Spacer(Modifier.width(12.dp))
                }
                Text(l.figure, style = small, color = ink.ink, maxLines = 1)
            }
        }
    }
}

/**
 * The Game and Companion switch as the page's own header: words on the art, a short line of the page's mark under the
 * one in sight, sliding from one to the other; L1 and R1 as small keys at its ends. Left to right in every language,
 * as the shoulders are.
 */
@Composable
internal fun PageSwitch(tabs: List<String>, at: Int, ink: PlayInk, keys: Boolean, onTab: (Int) -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val small = pageSmallWords()
        val left = remember { mutableStateMapOf<Int, Float>() }
        val wide = remember { mutableStateMapOf<Int, Float>() }
        val spot by animateFloatAsState(at.toFloat(), tween(180), label = "page-switch")
        fun between(of: Map<Int, Float>): Float {
            val a = spot.toInt()
            val from = of[a] ?: return of[at] ?: 0f
            return from + ((of[a + 1] ?: from) - from) * (spot - a)
        }
        Row(
            Modifier.height(PageHeadHigh).drawBehind {
                val w = between(wide)
                val line = 2.5f.dp.toPx()
                if (w > 0f) drawRoundRect(ink.mark, Offset(between(left), size.height - line - 3.dp.toPx()), Size(w, line), CornerRadius(line / 2))
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (keys) { PageKey("L1", ink); Spacer(Modifier.width(4.dp)) }
            tabs.forEachIndexed { i, name ->
                Box(Modifier.fillMaxHeight().onlyTouched().clickable(remember { MutableInteractionSource() }, indication = null) { onTab(i) }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        name, Modifier.widthIn(max = if (tabs.size <= 2) 150.dp else 96.dp).onGloballyPositioned { c -> left[i] = c.positionInParent().x + (c.parentLayoutCoordinates?.positionInParent()?.x ?: 0f); wide[i] = c.size.width.toFloat() },
                        style = small, color = if (i == at) ink.ink else ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (keys) { Spacer(Modifier.width(4.dp)); PageKey("R1", ink) }
        }
    }
}

/** A shoulder button as a small key: its outline and its name, quiet. */
@Composable
private fun PageKey(button: String, ink: PlayInk) {
    val look = io.github.zahakj.tandem.data.Store.settings.look
    Box(Modifier.height(18.dp).widthIn(min = 24.dp).border(1.dp, ink.ink.copy(alpha = 0.34f), RoundedCornerShape(5.dp)).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(Prompts.physical(button, look.prompts).glyph, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 12.sp), color = ink.quiet, maxLines = 1)
    }
}

// ---- What the page is given ----

/** The game's art and logo, the tone made of the art and its colours in pieces: all of it together, before the page is seen. */
internal class PageArtwork(val art: ImageBitmap?, val logo: ImageBitmap?, val tone: PlayInk.Tone, val pieces: ArtPieces?, val shots: List<ImageBitmap> = emptyList())

/** The same one for as long as its colours are the same, so what is measured with it is measured once. */
@Composable
private fun steadyInk(ink: PlayInk): PlayInk = remember(ink.ground, ink.raised, ink.ink, ink.quiet, ink.mark, ink.onMark) { ink }

/** The page's colours with its header's words in [head], the colour they need on this art. */
private fun headInk(ink: PlayInk, head: Color) = PlayInk(ink.ground, ink.raised, head, head.copy(alpha = HEAD_QUIET), if (head == ink.ink) ink.mark else head, ink.onMark)

/** The colours of the page in sight, for the switch that is drawn over it. */
internal object PageColours { var now by mutableStateOf<PlayInk?>(null) }

/** The game's pictures for the page. Which files and which tone is remembered; a picture never outlives the page. */
internal object PagePictures {
    private val tones = android.util.LruCache<String, PlayInk.Tone>(16)
    private val drawings = android.util.LruCache<String, PageArtwork>(2)

    /** What a drawing of [info]'s page has of its art, if that was made before: then the page is whole from its first frame. */
    fun drawn(info: CompanionInfo): PageArtwork? = artOf(info)?.let(drawings::get)

    /** The same, made now if need be. Blocking; several cards asking at once make it once. */
    @Synchronized fun drawing(info: CompanionInfo): PageArtwork = drawn(info) ?: art(info, 640).let { b ->
        PageArtwork(b?.asImageBitmap(), null, tone(info), b?.let(ArtPieces::of), b?.let(::artShots).orEmpty()).also { made -> if (b != null) artOf(info)?.let { drawings.put(it, made) } }
    }

    /** The tone as made before from [info]'s art, or the one its name gives. */
    fun tone(info: CompanionInfo): PlayInk.Tone = artOf(info)?.let { tones[it] } ?: PlayInk.tone(info.title)

    /** A hidden game shows no art. */
    fun artOf(info: CompanionInfo): String? = if (Privacy.isHiddenKey(info.key)) null else info.hero ?: info.box

    /** Blocking. */
    fun art(info: CompanionInfo, px: Int): Bitmap? = artOf(info)?.let { path ->
        runCatching { SheetArt.small(File(path), px) }.getOrNull()?.also { b -> if (tones[path] == null) tones.put(path, PlayInk.tone(b)) }
    }

    /** The game's logo, where it has one and isn't hidden. Blocking. */
    fun logo(info: CompanionInfo, px: Int): Bitmap? = info.logo?.takeIf { !Privacy.isHiddenKey(info.key) }?.let { runCatching { SheetArt.small(File(it), px) }.getOrNull() }

    /** The player's own latest two of this game, newest first; none for a hidden game. Blocking. */
    fun shots(key: String): List<File> {
        val game = Libraries.byKey(key)?.takeIf { !Privacy.isHidden(it) } ?: return emptyList()
        return runCatching { Gallery.scan().asSequence().filter { !it.video && it.game?.key == game.key }.map { it.file }.take(3).toList() }.getOrDefault(emptyList())
    }
}

/**
 * A picture's own colours in small pieces, about the size of a letter where the picture is as wide as the page: [across]
 * by [down] of them, row by row. [aspect]: the picture's width for its height.
 */
internal class ArtPieces(val across: Int, val down: Int, val aspect: Float, private val colours: IntArray) {
    val size get() = colours.size

    /** Which piece lies at [x], [y], both 0 to 1 of the picture. */
    fun at(x: Float, y: Float): Int = (y * down).toInt().coerceIn(0, down - 1) * across + (x * across).toInt().coerceIn(0, across - 1)

    operator fun get(piece: Int) = Color(colours[piece])

    companion object {
        private const val ACROSS = 64

        /** Blocking. Halved step by step, so each piece is the whole of what lies in it and not one point of it. */
        fun of(art: Bitmap): ArtPieces? = runCatching {
            val down = (ACROSS * art.height / art.width).coerceIn(4, 128)
            var b = art
            fun to(w: Int, h: Int) { val n = Bitmap.createScaledBitmap(b, w, h, true); if (n !== b && b !== art) b.recycle(); b = n }
            while (b.width >= ACROSS * 2 && b.height >= down * 2) to(b.width / 2, b.height / 2)
            to(ACROSS, down)
            val px = IntArray(ACROSS * down).also { b.getPixels(it, 0, ACROSS, 0, 0, ACROSS, down) }
            if (b !== art) b.recycle()
            ArtPieces(ACROSS, down, art.width.toFloat() / art.height, px)
        }.getOrNull()
    }
}

/**
 * How the page's words stand on its art: the header's colour ([head]) and how much of the ground lies behind it ([shade]),
 * and between which heights the art goes over into the ground, both measured in dp up from the art's foot ([from] over [to]).
 */
internal class PageLook(val head: Color, val shade: Float, val from: Float, val to: Float)

/** What words are asked for (4.5 is the least) with a little over it for what a small piece doesn't tell. */
private const val WORDS_WANT = 4.7f
/** How strong the tab not in sight and the battery are said. */
private const val HEAD_QUIET = 0.8f
/** The header's shade ends this many times as far down as the header does. */
private const val HEAD_TAIL = 2.4f
/** The art's last few dp are all ground, so its edge never shows. */
private const val ART_FOOT = 14f

/** The ground's share at [y] dp down an art [height] high: one curve without a corner. */
internal fun fadeAt(y: Float, height: Float, from: Float, to: Float): Float {
    val t = ((y - (height - from)) / (from - to).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun pageFade(ground: Color, height: Float, from: Float, to: Float): Brush =
    Brush.verticalGradient(*Array(49) { i -> (i / 48f).let { it to ground.copy(alpha = fadeAt(it * height, height, from, to)) } })

/** [ground] over [art] by [share], as it is drawn. */
private fun under(art: Color, ground: Color, share: Float) = ground.copy(alpha = share).compositeOver(art)

/** The least share of [ground] over [art] on which [word] reads: 0 where the art carries it by itself, 1 where only the ground does. */
internal fun needed(art: Color, word: Color, ground: Color): Float {
    // Where the ground itself gives them less than that little over, what it gives is enough.
    val want = (contrast(word.compositeOver(ground), ground) - 0.05f).coerceIn(4.5f, WORDS_WANT)
    fun reads(share: Float) = under(art, ground, share).let { contrast(word.compositeOver(it), it) } >= want
    if (reads(0f)) return 0f
    if (!reads(1f)) return 1f
    var low = 0f; var high = 1f
    repeat(7) { val m = (low + high) / 2; if (reads(m)) high = m else low = m }
    return high
}

/**
 * What the words need on the art there is, and no more (PageInkTest). The page is [wide], its art [high]; the name begins at
 * [clear] and is [named] wide, the line of time is the art's last [time]. All in dp.
 *
 * The art keeps its own colours down to where the curve begins. That is as low as the name and the line of time let it on
 * what lies under them: on a dark cave the curve lies at the foot, on snow a little higher. Between an art and a ground far
 * apart it is longer, so no line shows there.
 */
internal fun pageLook(art: ArtPieces?, ink: PlayInk, wide: Float, high: Float, clear: Float, named: Float, time: Float, rtl: Boolean): PageLook {
    val edge = PageEdge.value
    // Drawn as wide as the page, or as tall as its place where it is lower than that; from its top, in the middle.
    val drawn = if (art == null) wide else maxOf(wide, high * art.aspect)
    fun at(x: Float, y: Float): Int = art!!.at((x + (drawn - wide) / 2) / drawn, y * art.aspect / drawn)
    fun each(from: Float, to: Float, step: Float, tell: (Float) -> Unit) { var v = from; while (v < to) { tell(v); v += step }; tell(to) }

    val headTop = PageHeadTop.value; val headFoot = headTop + PageHeadHigh.value
    var apart = 0f; var n = 0
    if (art != null) each(headFoot, maxOf(clear, headFoot), 8f) { y -> each(0f, wide, 16f) { x -> apart += contrast(art[at(x, y)], ink.ground); n++ } }
    val far = if (n == 0) 0f else ((apart / n - 7f) / 7f).coerceIn(0f, 1f)
    val long = (high * (0.46f + 0.08f * far)).coerceAtLeast(80f)
    // Each piece is asked once for each word on it, however often it is come across.
    fun asking(word: Color): (Float, Float) -> Float {
        val known = FloatArray(art?.size ?: 0) { -1f }
        return { x, y -> val p = at(x, y); if (known[p] < 0f) known[p] = needed(art!![p], word, ink.ground); known[p] }
    }
    // By the line of time the art is gone, on a ground of its own tone too: a faint piece of it beside the words looks like a stain.
    var end = high - maxOf(ART_FOOT, time - 9f)
    /** The curve has at least the share [need] at [y]. */
    fun hold(y: Float, need: Float) { if (need > 0f) end = minOf(end, y + long * (0.5f + sin(asin(1f - 2f * need) / 3f))) }
    if (art != null) {
        val left = if (rtl) wide - edge - named else edge
        val name = asking(ink.ink); val line = asking(ink.quiet)
        // A line's letters begin a little under its top.
        each(clear + 4f, maxOf(clear + 4f, high - time), 3f) { y -> var most = 0f; each(left, left + named, 6f) { x -> most = maxOf(most, name(x, y)) }; hold(y, most) }
        each(high - time + 4f, high - 12f, 3f) { y -> var most = 0f; each(edge, wide - edge, 6f) { x -> most = maxOf(most, line(x, y)) }; hold(y, most) }
    }
    val from = high - end + long; val to = high - end
    if (art == null) return PageLook(ink.ink, 0f, from, to)

    // The header, on what of the art and the ground really lies there: the page's own words where they read, the other ink
    // where that does (a pale sky or a dusk under a dark theme), else the page's own on as much of the ground as they need.
    val other = if (ink.ink.luminance() > 0.5f) Color(0xFF15171C) else Color(0xFFF7F5F9)
    val tab = asking(ink.ink.copy(alpha = HEAD_QUIET))
    var shade = 0f; var otherReads = true
    each(headTop + 6f, headFoot - 4f, 4f) { y ->
        val share = fadeAt(y, high, from, to)
        each(edge, wide - edge, 6f) { x ->
            val need = tab(x, y)
            if (need > share) shade = maxOf(shade, 1f - (1f - need) / (1f - share).coerceAtLeast(0.001f))
            if (otherReads) otherReads = under(art[at(x, y)], ink.ground, share).let { contrast(other.copy(alpha = HEAD_QUIET).compositeOver(it), it) } >= WORDS_WANT
        }
    }
    return if (shade > 0f && otherReads) PageLook(other, 0f, from, to) else PageLook(ink.ink, shade, from, to)
}

/** The achievement still to get that most players have, for the page's words. */
internal fun nearestOf(p: RetroAchievements.Progress): PageNearest? = RaList.nearest(p.achievements)?.let { a ->
    PageNearest(a.title, a.description, raRarity(a, p.players)?.let { Tx.s(R.string.accounts_steam_of_players, it) }, a.badgeUrl.takeIf { it.startsWith("http") })
}

/** The rows as they read, from what the buttons find in each ([CompanionNav.list], [CompanionNav.idle]). */
@Composable
internal fun pageRows(nav: List<List<CompanionItem>>, armed: Boolean, clipStarting: Boolean, count: Pair<Int, Int>?): List<PageRow> {
    var first = true
    return nav.mapNotNull { items ->
        // The Monitor is in the corner, the levels are at the foot, the row's own apps and the games played lately have their pictures.
        val cells = items.mapNotNull { i ->
            when (i) {
                is CompanionItem.Tool -> toolLook(i.tool, clipStarting).let { (label, _, glyph) ->
                    val set = count?.takeIf { i.tool == CompanionTool.Achievements && it.second > 0 }
                    PageCell(i, label, glyph, set?.let { ltr("${it.first} / ${it.second}") }, set?.let { it.first.toFloat() / it.second })
                }
                CompanionItem.AllApps -> PageCell(i, Tx.s(R.string.home_apps_title), Glyph.Grid)
                CompanionItem.CloseGame -> PageCell(i, Tx.s(if (armed) R.string.home_live_close_armed else R.string.screens_row_close_game), Glyph.CloseWindow)
                CompanionItem.Continue -> PageCell(i, Tx.s(R.string.home_orbit_continue), Glyph.Play)
                CompanionItem.Music(MusicDo.Start) -> PageCell(i, Tx.s(R.string.music_start), Glyph.Music)
                else -> null
            }
        }
        if (cells.isEmpty()) return@mapNotNull null
        val lead = first && (cells[0].item == CompanionItem.Continue || cells.all { (it.item as? CompanionItem.Tool)?.tool.let { t -> t == CompanionTool.Screenshot || t == CompanionTool.Clip } })
        PageRow(cells, apart = !first && cells[0].item == CompanionItem.AllApps, quiet = cells[0].item == CompanionItem.CloseGame || cells[0].item is CompanionItem.Music, lead = lead).also { first = false }
    }
}

private fun pageLevels(levels: CompanionLevels): List<PageLevel> {
    val b = levels.bright
    val v = levels.volume
    return listOfNotNull(
        // Not Tandem's to change: a line that does nothing isn't there. Before that is known its place is kept.
        PageLevel(CompanionItem.Level(0), Glyph.Dim, (b.toFloat() / SystemControls.BRIGHT_STEPS).coerceAtLeast(0f), if (b >= 0) pct(b * 100 / SystemControls.BRIGHT_STEPS) else " ").takeIf { !levels.noBright },
        PageLevel(CompanionItem.Level(1), Glyph.Volume, (v.toFloat() / levels.maxVolume).coerceAtLeast(0f), if (v >= 0) pct(v * 100 / levels.maxVolume) else "–"),
        PageLevel(CompanionItem.Wifi, Glyph.Wifi, null, Tx.s(if (levels.wifi) R.string.common_on else R.string.common_off)),
    )
}

private fun paceText(r: io.github.zahakj.tandem.monitor.Readout?): String? = r?.takeIf { !it.stale }?.let { Tx.s(R.string.monitor_hub_target_fps, it.fps.roundToInt().toString()) }

/** How long the page waits for the player's pictures before it shows itself without them. */
private const val PICTURES_WAIT_MS = 400L

/** [g] as the page is told of a game: its pictures as the companion gets them when the game starts. */
internal fun pageInfoOf(g: io.github.zahakj.tandem.Game): CompanionInfo {
    val lib = Libraries.of(g)
    return CompanionInfo(
        g.key, g.title, g.platform.shortName, g.platform.id, (lib?.pinned(g, bottom = true) ?: lib?.hero(g) ?: lib?.screenshot(g))?.path, lib?.box(g)?.path, lib?.logo(g)?.path,
        io.github.zahakj.tandem.GameCompanion.ART, null, 0L,
    )
}

/**
 * The page on the companion. Its pictures and its achievements are looked up once as it opens (the pictures again after
 * a capture); the time and the battery once a minute while the screen is awake. The Monitor's figure is only there when
 * the player has it on. Leaving the page (another view, a dark screen) lets go of all of it.
 *
 * [idle]: no game is running. [info] is then the last game played (or nobody, with nothing played yet) and [recent]
 * the ones before it; the page is the same page, with Continue where the captures are. [pressed]: the button is down on
 * [at]. [slide]: a level drawn along.
 */
@Composable
internal fun GamePageFace(
    info: CompanionInfo, resumed: Boolean, still: Boolean, rows: List<List<CompanionItem>>, apps: List<String>, armed: Boolean, clipStarting: Boolean,
    levels: CompanionLevels, fps: io.github.zahakj.tandem.monitor.Readout?, at: CompanionItem?, notice: io.github.zahakj.tandem.CaptureNotice.Card?,
    idle: Boolean = false, recent: List<io.github.zahakj.tandem.Game> = emptyList(), pressed: Boolean = false, slide: (CompanionItem, Float) -> Unit = { _, _ -> },
    /** The page and the setup it is of. [front]: it is the one in view, and the header drawn over it has its colours. */
    page: Page = BuiltIn.openGame, whole: io.github.zahakj.tandem.bottom.Whole = io.github.zahakj.tandem.bottom.Whole.of(BuiltIn.play), front: Boolean = true, env: PieceEnv? = null, close: Boolean = false, tap: (CompanionItem) -> Unit,
) {
    val hidden = remember(info.key) { Privacy.isHiddenKey(info.key) }
    val px = LocalContext.current.resources.displayMetrics.widthPixels
    // The art, small enough for this screen, and the tone made of it: both there before the page is seen.
    val art by produceState<PageArtwork?>(null, info.key, info.hero, info.box, info.logo) {
        value = withContext(Dispatchers.IO) {
            val b = PagePictures.art(info, px)
            PageArtwork(b?.asImageBitmap(), PagePictures.logo(info, px / 2)?.let(::trimmed)?.asImageBitmap(), PagePictures.tone(info), b?.let(ArtPieces::of))
        }
    }
    var taken by remember { mutableIntStateOf(0) }
    LaunchedEffect(notice) { if (notice != null) taken++ }
    val shots by produceState<List<ImageBitmap>?>(null, info.key, taken, idle) {
        value = if (idle) emptyList() else withContext(Dispatchers.IO) {
            coroutineScope { PagePictures.shots(info.key).map { f -> async { runCatching { SheetArt.small(f, px / 2)?.asImageBitmap() }.getOrNull() } }.awaitAll().filterNotNull() }
        }
    }
    val lately by produceState<List<PageGame>?>(null, recent) {
        value = withContext(Dispatchers.IO) {
            recent.map { g ->
                val i = pageInfoOf(g)
                PageGame(CompanionItem.Game(g.key), g.title, PagePictures.artOf(i)?.let { runCatching { SheetArt.small(File(it), px / 4)?.asImageBitmap() }.getOrNull() })
            }
        }
    }
    val progress by produceState<RetroAchievements.Progress?>(null, info.key) {
        value = Libraries.byKey(info.key)?.takeIf { !Privacy.isHidden(it) }?.let { RetroAchievements.stored(it) }?.takeIf { it.total > 0 }
    }
    val note by produceState<String?>(null, info.key, idle) {
        value = if (!idle || hidden || info.key.isEmpty()) null else withContext(Dispatchers.IO) {
            runCatching { io.github.zahakj.tandem.data.NoteFiles.notes(io.github.zahakj.tandem.NoteStore.bookFor(info.key, info.title, info.system)).firstOrNull()?.let { it.summary.firstLine.ifBlank { it.title } } }.getOrNull()
        }
    }
    var waited by remember(info.key) { mutableStateOf(false) }
    LaunchedEffect(info.key) { delay(PICTURES_WAIT_MS); waited = true }
    // The player's theme and accent, the ground leaning to the game's own tone.
    val tone = art?.tone ?: PagePictures.tone(info)
    val ink = steadyInk(pageInk(page, whole, tone))
    // The switch is the header's other half: the same words on the same art.
    val headed = remember(ink, front) { { head: Color -> if (front) PageColours.now.let { was ->
        if (was == null || was.ground != ink.ground || was.ink != head || was.onMark != ink.onMark || (head == ink.ink && was.mark != ink.mark))
            PageColours.now = headInk(ink, head)
    } } }
    if (art == null || ((shots == null || lately == null) && !waited)) { SideEffect { headed(ink.ink) }; Box(Modifier.fillMaxSize().background(ink.ground)); return }
    val count = progress?.let { it.earned to it.total }
    // A hidden game says nothing of its past; asleep, the last words stay and no clock runs.
    val kept = remember(info.key) { arrayOfNulls<SheetFacts>(1) }
    val told = if (resumed || kept[0] == null) gameFacts(MenuGame(info.key.takeIf { !hidden && it.isNotEmpty() }, info.title, info.systemId, if (idle) 0L else info.start - info.earlier), art?.art, count).also { kept[0] = it } else kept[0]!!
    // With no game running: when the last one was played, and for how long in all.
    val last = remember(info.key, idle) { if (idle && info.key.isNotEmpty() && !hidden) Libraries.byKey(info.key) else null }
    val total = if (!idle) told.total else last?.let { Store.meta[it.key]?.playSeconds }?.takeIf { it >= 60 }?.let { Tx.s(R.string.screens_comp_in_total, sheetTime(it * 1000)) }
    val say = when {
        !idle -> null
        last == null -> Tx.s(R.string.screens_comp_never_hint)
        else -> PlayFacts.lastPlayed(last).takeIf { it > 0 }?.let { Tx.s(R.string.home_spotlight_last_played) + "  ·  " + playedAgo(it) } ?: Tx.s(R.string.screens_comp_no_game)
    }
    val facts = SheetFacts(if (idle && last == null && !hidden) Tx.s(R.string.screens_comp_never) else told.title, told.now, total, art?.art, art?.logo, count, shots.orEmpty(), told.clock, told.battery, paceText(fps), told.charging)
    GamePage(
        facts, ink, pageRows(rows, armed, clipStarting, count), if (io.github.zahakj.tandem.InGameMenu.beside) null else at, pageLevels(levels), apps = apps.take(CompanionNav.LIST_APPS),
        nearest = remember(progress) { progress?.let(::nearestOf) }, say = say, still = still, alone = io.github.zahakj.tandem.InGameMenu.beside && !idle,
        notice = notice?.let { n -> { io.github.zahakj.tandem.NoticeCard(n, Modifier.fillMaxSize()) } }, recent = lately.orEmpty(), idle = idle, pieces = art?.pieces, headed = headed,
        pressed = pressed, note = note, music = io.github.zahakj.tandem.music.Album.now, slide = slide, page = page, env = env?.with(lookOf(ink, env.look)), ground = pageGround(page, whole, env),
        close = if (close) Tx.s(if (armed) R.string.home_live_close_armed else R.string.screens_row_close_game) else null, tap = tap,
    )
}

/** [b] without the clear border many logos have, so the drawing itself stands on the page's edge. */
internal fun trimmed(b: Bitmap): Bitmap {
    val w = b.width; val h = b.height
    if (!b.hasAlpha() || w == 0 || h == 0) return b
    val line = IntArray(w)
    var left = w; var top = -1; var right = -1; var bottom = -1
    for (y in 0 until h) {
        b.getPixels(line, 0, w, 0, y, w, 1)
        val a = line.indexOfFirst { it ushr 24 > 24 }
        if (a < 0) continue
        if (top < 0) top = y
        bottom = y; left = minOf(left, a); right = maxOf(right, line.indexOfLast { it ushr 24 > 24 })
    }
    if (top < 0 || (left == 0 && top == 0 && right == w - 1 && bottom == h - 1)) return b
    return Bitmap.createBitmap(b, left, top, right - left + 1, bottom - top + 1)
}

/** A signal's colour, moved towards the page's words only as far as it takes to read on this page's ground, whatever look that is. */
internal fun onGround(c: Color, ink: PlayInk): Color = Contrast.readable(c, ink.ground, ink.ink, Contrast.LARGE)

/** Whether [page] stands on the game's art: the setup's own background says so, or the page itself. */
private fun onItsArt(page: Page, whole: io.github.zahakj.tandem.bottom.Whole) = page.ground == Page.GROUND_ART || whole.background.kind == "top"

/** The page's colours: made from the art, or the setup's look where it has another. */
internal fun pageInk(page: Page, whole: io.github.zahakj.tandem.bottom.Whole, tone: PlayInk.Tone): PlayInk {
    if (page.ground != Page.GROUND_ART && whole.look.theme != io.github.zahakj.tandem.bottom.BottomIds.THEME_ART) return inkOf(BottomLook.of(whole))
    val made = PlayInk.themed(tone)
    // What the player changed over it is theirs.
    val over = whole.look.over?.takeIf { it.isNotEmpty() && page.ground != Page.GROUND_ART } ?: return made
    val v = io.github.zahakj.tandem.bottom.LookDials.values(null, over)
    fun c(key: String) = io.github.zahakj.tandem.bottom.LookDials.colour(v[key])?.let { Color(it) }
    val ground = c("background") ?: made.ground
    val words = BottomLook.readable(c("text") ?: made.ink, ground)
    return PlayInk(ground, c("card") ?: lerp(ground, words, 0.1f), words, lerp(ground, words, 0.66f), c("accent") ?: made.mark, made.onMark)
}

/** The setup's own background behind the page, or null where the page has the game's art along its top. */
private fun pageGround(page: Page, whole: io.github.zahakj.tandem.bottom.Whole, env: PieceEnv?): (@Composable () -> Unit)? =
    if (env == null || onItsArt(page, whole)) null else ({ SquaresGround(whole.background, env) })

/** The achievement a drawing shows: the made-up set's nearest, so the piece is seen before it is chosen. A page in a game makes nothing up. */
private fun drawnNearest(env: PieceEnv): PageNearest? = (env.sample ?: StandIn.sample.takeIf { env.info.pkg == DRAWN })?.trophies?.let(::nearestOf)

/** What a drawing's game is called where a running one has its package. */
internal const val DRAWN = "tandem.drawn"

/** Two parts of the game's art, as wide as a screen is: they stand for the player's pictures in a drawing. */
private fun artShots(b: Bitmap): List<ImageBitmap> = runCatching {
    val w = b.width * 11 / 20; val h = minOf(b.height, w * 9 / 16)
    listOf(Bitmap.createBitmap(b, 0, 0, w, h), Bitmap.createBitmap(b, b.width - w, b.height - h, w, h)).map { it.asImageBitmap() }
}.getOrDefault(emptyList())

/** The page as a drawing for the studio's cards: the same page on what it is given, nothing looked up but the art, nothing to press. */
@Composable
internal fun GamePageDrawing(env: PieceEnv, info: CompanionInfo, page: Page = BuiltIn.openGame, whole: io.github.zahakj.tandem.bottom.Whole = io.github.zahakj.tandem.bottom.Whole.of(BuiltIn.play), tabs: FaceTabs? = null) {
    val now = remember { WallClock.now() }
    val art by produceState(PagePictures.drawn(info), info.hero, info.box) { value = PagePictures.drawn(info) ?: withContext(Dispatchers.IO) { PagePictures.drawing(info) } }
    val nearest = remember(info.key, env.sample) { drawnNearest(env) }
    val ink = steadyInk(pageInk(page, whole, art?.tone ?: PagePictures.tone(info)))
    val total = totalSeconds(info, now).takeIf { it >= 60 && info.key.isNotEmpty() && !Privacy.isHiddenKey(info.key) }?.let { Tx.s(R.string.screens_comp_in_total, sheetTime(it * 1000)) }
    val facts = SheetFacts(info.title, sheetTime(now - info.start), total, art?.art, shots = art?.shots.orEmpty(), clock = Clock.format(Date(now)), pace = paceText(env.readout))
    Box(Modifier.fillMaxSize().alpha(if (art == null) 0f else 1f)) {
        GamePage(facts, ink, pageRows(CompanionNav.list(true, env.tools, env.apps), armed = false, clipStarting = false, count = null), null, pageLevels(env.levels), apps = env.apps.take(CompanionNav.LIST_APPS), still = true, pieces = art?.pieces, page = page,
            env = env.with(lookOf(ink, env.look)), ground = pageGround(page, whole, env), nearest = nearest,
            tabs = tabs?.let { t -> { of -> PageSwitch(t.names, t.at, of, keys = false) {} } })
    }
}
