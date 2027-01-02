package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.PlayFit
import io.github.zahakj.tandem.data.PlayIdea
import io.github.zahakj.tandem.data.PlayKind
import io.github.zahakj.tandem.data.PlayNote
import io.github.zahakj.tandem.data.PlaySay
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore

/*
 * Play next, drawn. Three layouts share every part: what leads (three windows, one idea over its art, or your list
 * side by side) and the side (the lengths, your list, the ideas). With two screens the side has the other one; with
 * one it stands beside what leads, or under it where the screen is about as high as it is wide.
 */

private val Gap = 12.dp
private val Edge = 20.dp
private val WindowShape = RoundedCornerShape(20.dp)
private val RowShape = RoundedCornerShape(14.dp)
/** The corners of small things on a tile: a button, a number, a choice. */
internal val SmallShape = RoundedCornerShape(9.dp)

/** The page on the main screen: everything there is with one screen, what leads with two. */
@Composable
internal fun PlayNextPage() {
    val turn = PlayNextUi.turn
    LaunchedEffect(turn) { withFrameNanos { }; PlayNextUi.drawn() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).swallowTaps().testTag("playnext")) {
        val single = ScreenRoles.alone
        val beside = maxWidth > maxHeight * 1.5f
        if (PlayNextUi.layout == ToolPlans.ONE) WholeArt(PlayNextUi.game(PlayNextUi.shown(PlayNextUi.span)), single) else ToolGround(PlayNextUi.current?.game)
        if (!single) Column(Modifier.fillMaxSize()) {
            Lead(Modifier.weight(1f).fillMaxWidth(), low = false)
            // The screens swapped: this one is the bottom one, where the buttons are named.
            if (ScreenRoles.libraryOnBottom && !Studio.showing) Foot(Modifier.padding(start = Edge, end = Edge, bottom = 10.dp))
        }
        else Column(Modifier.fillMaxSize()) {
            if (beside) Row(Modifier.weight(1f).fillMaxWidth()) {
                Lead(Modifier.weight(0.62f).fillMaxHeight(), low = this@BoxWithConstraints.maxHeight < 420.dp)
                SideRows(Modifier.weight(0.38f).fillMaxHeight().padding(top = Edge, end = Edge), split = false)
            } else {
                Lead(Modifier.weight(0.54f).fillMaxWidth(), low = true)
                SideRows(Modifier.weight(0.46f).fillMaxWidth().padding(horizontal = Edge), split = true)
            }
            Foot(Modifier.padding(horizontal = Edge, vertical = 8.dp))
        }
        ToolMenuCard(PlayNextUi.MENU, page = true)
    }
}

/** The other screen: the lengths, your list and the ideas. */
@Composable
fun PlayNextDeck(modifier: Modifier = Modifier) {
    if (ToolChange.inTool) { ToolChangeDeck(modifier); return }
    Box(modifier.background(Palette.NightDeep).swallowTaps().testTag("playnext-deck")) {
        ToolGround(PlayNextUi.current?.game, veil = 0.62f)
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            SideRows(Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp), split = false)
            if (ScreenRoles.libraryOnBottom) Spacer(Modifier.height(14.dp)) else Foot(Modifier.padding(vertical = 10.dp))
        }
        ToolMenuCard(PlayNextUi.MENU, page = false)
    }
}

/** A tile over the art behind a tool: the art shows through a little, the words stay easy to read. */
internal val ToolTile: Color get() = Palette.Card.copy(alpha = 0.8f)
internal val ToolTileHigh: Color get() = Palette.CardHigh.copy(alpha = 0.9f)

/**
 * The chosen game's art over the whole screen behind a tool, soft and shaded: more so on a light look, where an art's dark parts turn grey under the words. The soft copy is a tiny picture made once
 * and kept ([Stills]), so nothing is blurred while it is drawn; it follows the highlight a moment later, and fades.
 */
@Composable
internal fun ToolGround(game: Game?, veil: Float = 0.45f) {
    val deep = Palette.NightDeep
    val top = if (Themes.live.dark) veil else veil + 0.2f
    val foot = if (Themes.live.dark) (veil + 0.22f).coerceAtMost(1f) else 0.88f
    val strict = LocalScreenSlot.current == ScreenSlot.Bottom
    val hides = NewWrap.hides(game)
    val file = remember(game?.key, game?.meta, Libraries.all, strict, hides) { game?.takeUnless { hides }?.let { g -> Libraries.of(g)?.let { it.keyArt(g, strict) ?: it.box(g) } } }
    var shown by remember { mutableStateOf(file?.takeIf { Stills.cached(it, true) != null }) }
    LaunchedEffect(file) {
        // Passing over a game asks for nothing; the last art stays until the new one can be drawn whole.
        if (shown != null) kotlinx.coroutines.delay(140)
        if (file != null && Stills.cached(file, true) == null) Stills.load(file, true)
        shown = file
    }
    androidx.compose.animation.Crossfade(shown, Modifier.fillMaxSize(), animationSpec = Motion.fade(480), label = "tool-ground") { f ->
        // Its shade goes with it: a window without a game took it off at once, and the art stood bare while it faded.
        if (f != null) WallpaperStill(f, soft = true, Modifier.fillMaxSize().drawWithContent { drawContent(); drawRect(Brush.verticalGradient(listOf(deep.copy(alpha = top), deep.copy(alpha = foot)))) }) else Spacer(Modifier.fillMaxSize())
    }
}

/** One at a time: the game's art sharp over the whole screen, shaded where words and rows stand. */
@Composable
private fun WholeArt(game: Game?, single: Boolean) {
    if (game == null) return
    KeyedContent(game, Modifier.fillMaxSize(), transitionSpec = { fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(220)) }, contentKey = { it.key }, label = "playnext-art") { g -> HeroArt(g, Modifier.fillMaxSize()) }
    // The words stand on the start side; with one screen the rows on the other are shaded too.
    val ink = Palette.NightDeep
    val mid = if (Themes.live.dark) 0.5f else 0.72f
    val shade = if (single) arrayOf(0f to ink.copy(alpha = 0.9f), 0.45f to ink.copy(alpha = mid), 0.6f to ink.copy(alpha = mid), 1f to ink.copy(alpha = if (Themes.live.dark) 0.78f else 0.86f))
    else arrayOf(0f to ink.copy(alpha = 0.94f), 0.5f to ink.copy(alpha = 0.6f), 1f to Color.Transparent)
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(*(if (isRtl) shade.map { (at, c) -> 1f - at to c }.reversed().toTypedArray() else shade))))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ink.copy(alpha = 0.6f), 0.25f to Color.Transparent, 0.5f to Color.Transparent, 1f to ink.copy(alpha = 0.88f))))
}

// ---------------------------------------------------------------------------------------------------- what leads

@Composable
private fun Lead(modifier: Modifier, low: Boolean) {
    val layout = PlayNextUi.layout
    KeyedContent(layout, modifier, transitionSpec = { fadeIn(Motion.fade(160)) togetherWith fadeOut(Motion.fade(120)) }, contentKey = { it }, label = "playnext-layout") {
        when (it) {
            ToolPlans.ONE -> OneAtATime(low)
            ToolPlans.LIST -> ListLeads(low)
            else -> Windows(low)
        }
    }
}

/** The tool's own mark and name, what it asks, and that something is not saved yet. */
@Composable
private fun Head(sub: String?, end: String? = null) {
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(24.dp).background(Palette.Mint.copy(alpha = 0.2f), RoundedCornerShape(7.dp)).padding(5.dp)) { TIconGlyph(TIcon.UpNext, Palette.Mint) }
        Text(Tx.s(R.string.playnext_title), color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        if (sub != null) FitText(sub, LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), Modifier.weight(1f), color = Palette.Muted, minScale = 0.7f) else Spacer(Modifier.weight(1f))
        DraftMark()
        if (end != null) Text(end, color = Palette.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** "Draft": what shows was tried in the change panel and is not saved. */
@Composable
internal fun DraftMark() {
    if (ToolsStore.dirty) Text(
        Tx.s(R.string.tools_draft), color = Palette.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
        modifier = Modifier.background(Palette.Butter, SmallShape).padding(horizontal = 10.dp, vertical = 3.dp).testTag("tool-draft"),
    )
}

@Composable
private fun Windows(low: Boolean) {
    val board = PlayNextUi.board
    val leads = PlayNextUi.area == PlayNextUi.Area.Lead
    Column(Modifier.fillMaxSize().padding(horizontal = Edge).padding(top = if (low) 10.dp else 16.dp, bottom = if (low) 8.dp else Edge), verticalArrangement = Arrangement.spacedBy(if (low) 8.dp else Gap)) {
        Head(Tx.s(if (board.learning && board.listed.isEmpty() && board.any.all { it.kind == PlayKind.Fresh } && board.any.isNotEmpty()) R.string.playnext_learning else R.string.playnext_ask_time))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val across = maxWidth
            val high = maxHeight
            // The one chosen is wider. Both widths are known, so what is in a window is laid out for the one it ends up
            // with, once; while it opens only its edges move, and nothing is composed or measured again.
            val slim = (across - Gap * 2) / (WIDE + 2)
            val spans = PlayNextUi.spans
            val opens = spans.map { s -> animateFloatAsState(if (PlayNextUi.span == s) 1f else 0f, Motion.move(), label = "window") }
            Layout(
                {
                    spans.forEachIndexed { i, s ->
                        val idea = PlayNextUi.shown(s)
                        Window(s, idea, PlayNextUi.game(idea), { opens[i].value }, PlayNextUi.span == s, leads && PlayNextUi.at == i, slim, high, low, Modifier.testTag("playnext-window-$i")) { PlayNextUi.tapWindow(i) }
                    }
                },
                Modifier.fillMaxSize(),
            ) { parts, c ->
                val gap = Gap.roundToPx()
                val parted = opens.map { 1f + (WIDE - 1f) * it.value.coerceIn(0f, 1.2f) }
                val each = (c.maxWidth - gap * 2) / parted.sum()
                var x = 0f
                val placed = parts.mapIndexed { i, m ->
                    val from = x.toInt()
                    x += parted[i] * each
                    (from + gap * i) to m.measure(Constraints.fixed((x.toInt() - from).coerceAtLeast(0), c.maxHeight))
                }
                layout(c.maxWidth, c.maxHeight) { for ((at, p) in placed) p.placeRelative(at, 0) }
            }
        }
    }
}

/** Lays this out [width] wide whatever room there is, from the start side: the rest is cut by who holds it. */
private fun Modifier.laidOut(width: Dp): Modifier = layout { m, c ->
    val p = m.measure(Constraints.fixed(width.roundToPx(), c.maxHeight))
    layout(c.maxWidth, c.maxHeight) { p.placeRelative(0, 0) }
}

/**
 * A game's picture in a window or card that opens from [slim] to [wide]: one picture, always as large as in the open
 * window, of which a slim one shows the part most worth seeing ([ArtPick.slide]). Opening moves the window's edges and
 * slides the picture to its place; nothing takes another's place on the way. A game that only has its cover shows all of
 * it, open or not, over a soft copy of itself: cropped as wide as the open window, a slim one had a quarter of it.
 */
@Composable
private fun OpeningArt(g: Game, open: () -> Float, slim: Dp, wide: Dp, high: Dp) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val strict = LocalScreenSlot.current == ScreenSlot.Bottom
    val (w, h) = with(LocalDensity.current) { wide.roundToPx() to high.roundToPx() }
    val cands = rememberBackdrops(g, strict)
    val choice = rememberArtChoice(cands, w, h, strict)
    val file = choice?.file
    val part = slim / wide
    // A lively opening goes a little past its end: the picture stretches with it, so no edge ever shows.
    fun stretch() = 1f + (open() - 1f).coerceIn(0f, 0.2f) * (1f / part - 1f)
    if (choice != null && (choice.width < choice.height * WHOLE_UNDER || strict && choice.soft(w, h))) {
        Box(Modifier.requiredSize(wide, high).graphicsLayer { val k = stretch(); scaleX = k; scaleY = k }) {
            ContainedArt(choice, with(LocalDensity.current) { slim.roundToPx() }, h, Palette.forName(g.platform.id), moving = Store.settings.look.kenBurns)
        }
        return@Box
    }
    // None of its pictures can be read: the cover's own stand-in, rather than a box that stays empty.
    var none by remember(cands, w, h, strict) { mutableStateOf(false) }
    LaunchedEffect(cands, w, h, strict) {
        if (cands.isNotEmpty()) none = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ArtPick.choose(cands, w, h, strict) == null }
    }
    if (none) { GameCover(g, high, fill = true); return@Box }
    // Known at once when it was worked out before. Until it is, the picture waits rather than jumping inside its window.
    var slide by remember(file, w, h, part) { mutableStateOf(if (cands.isEmpty()) 0f else file?.let { ArtPick.knownSlide(it, w.toFloat() / h, part) }) }
    LaunchedEffect(file, w, h, part) {
        if (slide == null && file != null) slide = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ArtPick.slide(file, w.toFloat() / h, part) }
    }
    HeroArt(
        g, Modifier.requiredSize(wide, high).graphicsLayer {
            val o = open()
            alpha = if (slide == null) 0f else 1f
            translationX = (slide ?: 0f) * (size.width * (1f - part) / 2f) * (1f - o.coerceIn(0f, 1f))
            val k = stretch()
            scaleX = k; scaleY = k
        }, video = false,
    )
}

/** A picture less wide than this against its height is a cover, shown whole. */
private const val WHOLE_UNDER = 1.2f

/** The wide window against the others. */
private const val WIDE = 1.55f

/** A length's window. [open] 0..1: how far it is the wide one. */
@Composable
private fun Window(span: PlaySpan, idea: PlayIdea?, game: Game?, open: () -> Float, chosen: Boolean, lit: Boolean, slim: Dp, high: Dp, low: Boolean, modifier: Modifier, tap: () -> Unit) {
    val pad = if (low) 10.dp else 13.dp
    val gap = if (low) 6.dp else 8.dp
    // How far off a game is that only comes closest is said even where reasons aren't.
    val reasons = PlayNextUi.reasons || PlayNextUi.spans.any { s -> PlayNextUi.shown(s)?.says?.any { it is PlaySay.Closest } == true }
    val single = ScreenRoles.alone
    // The words have the same room in all three, so the pictures are of one height.
    val words = (if (low) (if (reasons) 62.dp else 40.dp) else if (reasons) (if (single) 150.dp else 166.dp) else 90.dp) * textRoom
    val art = (high - pad * 2 - 22.dp - gap * 2 - words).coerceAtLeast(if (low) 34.dp else 60.dp)
    // The others that fit are made a few frames into the opening, long before they show.
    val opened = aFrameLater(4) { chosen }
    Box(
        modifier.clip(WindowShape).background(if (chosen) ToolTileHigh else ToolTile).border(3.dp, if (lit) chosenInk else Color.Transparent, WindowShape).swallowTaps(tap),
    ) {
        if (idea != null && game != null) KeyedContent(
            game, Modifier.padding(start = pad, end = pad, top = pad + 22.dp + gap).fillMaxWidth().height(art).clip(RoundedCornerShape(13.dp)).testTag("playnext-art-${span.name}"),
            transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(200)) }, contentKey = { it.key }, label = "window-art",
        ) { g -> OpeningArt(g, open, slim - pad * 2, slim * WIDE - pad * 2, art) }
        Column(Modifier.laidOut(if (chosen) slim * WIDE else slim).padding(pad), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpanRing(span, if (chosen) Palette.Mint else Palette.Muted)
                FitText(PlayText.span(span), LocalTextStyle.current.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold), color = if (chosen) Palette.Text else Palette.Muted, minScale = 0.7f)
            }
            if (idea == null || game == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ShrinkText(
                        PlayText.note(PlayNextUi.board.note(span) ?: PlayNote.NothingFits), LocalTextStyle.current.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                        maxLines = 5, minScale = 0.7f, color = Palette.Muted, modifier = Modifier.testTag("playnext-note"),
                    )
                }
                return@Column
            }
            Spacer(Modifier.height(art))
            // The same word on all three says nothing, and with one screen the names and reasons need its room.
            val tagged = !single && PlayNextUi.spans.mapNotNull { PlayNextUi.shown(it)?.kind }.distinct().size > 1
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(if (low) 3.dp else 5.dp)) {
                    ShrinkText(nameOf(game), LocalTextStyle.current.forNames().copy(fontSize = if (low) 15.sp else if (single) 17.sp else 19.sp, lineHeight = if (low) 18.sp else if (single) 21.sp else 23.sp, fontWeight = FontWeight.Black), maxLines = 2, minScale = 0.66f, color = Palette.Text, modifier = if (chosen) Modifier.testTag("playnext-title") else Modifier)
                    if (!low) Text(game.platform.name, color = Palette.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (tagged) KindTag(idea.kind)
                    if (reasons) Reasons(idea, if (low) 1 else 2, low || single)
                    if (!low && reasons && idea.whole > 0 && chosen) PlayedBar(idea, Modifier.fillMaxWidth().padding(top = 2.dp).graphicsLayer { alpha = open().coerceIn(0f, 1f) })
                }
                // Seen once there is room for it. With one screen there is none, and Ideas stands right beside.
                if (chosen && opened && !low && !single) AlsoFits(span, Modifier.graphicsLayer { alpha = ((open() - 0.7f) / 0.3f).coerceIn(0f, 1f) })
            }
        }
    }
}

/** Others proven to fit [span], small; a tap shows one. Nothing here is a guess. */
@Composable
private fun AlsoFits(span: PlaySpan, modifier: Modifier) {
    val now = PlayNextUi.shown(span)?.key
    val others = PlayNextUi.line(span).withIndex().filter { (_, i) -> i.key != now && i.fit(span) == PlayFit.Yes }.take(2)
    if (others.isEmpty()) return
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(Tx.s(R.string.playnext_also_fits), color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((i, idea) in others) PlayNextUi.game(idea)?.let { g ->
                Box(Modifier.size(42.dp, 32.dp).clip(RoundedCornerShape(8.dp)).swallowTaps { PlayNextUi.goTo(span, i) }) { GameCover(g, 42.dp, fill = true) }
            }
        }
    }
}

@Composable
private fun OneAtATime(low: Boolean) {
    val idea = PlayNextUi.shown(PlayNextUi.span)
    val game = PlayNextUi.game(idea)
    val lit = PlayNextUi.area == PlayNextUi.Area.Lead
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Hardly room for the reasons and the others: the system and the bar give way.
        val tight = maxHeight < 250.dp * textRoom
        Column(Modifier.fillMaxSize().padding(horizontal = if (low) Edge else 28.dp).padding(top = if (low) 10.dp else 16.dp, bottom = if (low) 8.dp else Edge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Head(null)
            Spacer(Modifier.weight(1f))
            if (idea == null || game == null) {
                Text(
                    PlayText.note(PlayNextUi.board.note(PlayNextUi.span) ?: PlayNote.NothingFits), color = Palette.Text, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().testTag("playnext-note"),
                )
            } else Column(Modifier.widthIn(max = 460.dp).fillMaxWidth(if (low) 0.8f else 0.62f), verticalArrangement = Arrangement.spacedBy(if (low) 5.dp else 8.dp)) {
                KindTag(idea.kind)
                ShrinkText(
                    nameOf(game), LocalTextStyle.current.forNames().copy(fontSize = if (low) 26.sp else 40.sp, lineHeight = if (low) 30.sp else 46.sp, fontWeight = FontWeight.Black), maxLines = if (low) 1 else 2, minScale = 0.55f,
                    color = if (lit) Palette.Text else Palette.Text.copy(alpha = 0.8f), modifier = Modifier.testTag("playnext-title"),
                )
                if (!tight) Text(game.platform.name, color = Palette.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Reasons(idea, 2, low, large = !low)
                if (PlayNextUi.reasons) {
                    if (idea.whole > 0 && !tight) PlayedBar(idea, Modifier.width(if (low) 200.dp else 260.dp).padding(top = 2.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Following(low)
        }
    }
}

/** The others of the line, small: what Left and Right bring. */
@Composable
private fun Following(low: Boolean) {
    val span = PlayNextUi.span
    val line = PlayNextUi.line()
    val at = PlayNextUi.index()
    val next = (1 until line.size).map { (at + it) % line.size }
    if (next.isEmpty()) return
    val sure = span != PlaySpan.Any && next.all { line[it].fit(span) == PlayFit.Yes }
    if (!low) Text(Tx.s(if (sure) R.string.playnext_also_fits else R.string.playnext_more_ideas), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // As many as have room for their names, never one cut by the edge.
        val fit = ((maxWidth + 10.dp) / 200.dp).toInt().coerceIn(1, 4)
        val shown = next.take(fit)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in shown) {
                val idea = line[i]
                val g = PlayNextUi.game(idea) ?: continue
                Row(
                    Modifier.weight(1f, fill = false).widthIn(max = 240.dp).clip(RowShape).background(Palette.Card.copy(alpha = 0.88f)).swallowTaps { PlayNextUi.goTo(span, i) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(if (low) 38.dp else 46.dp, if (low) 28.dp else 34.dp).clip(RoundedCornerShape(8.dp))) { GameCover(g, 46.dp, fill = true) }
                    Column(Modifier.weight(1f, fill = false).padding(end = 4.dp)) {
                        ShrinkText(nameOf(g), LocalTextStyle.current.forNames().copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1, minScale = 0.72f, color = Palette.Text)
                        Text(PlayText.kind(idea.kind), color = PlayText.color(idea.kind), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            repeat(fit - shown.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ListLeads(low: Boolean) {
    val list = PlayNextUi.list
    val on = PlayNextUi.area == PlayNextUi.Area.Lead
    val at = PlayNextUi.listAt.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    Column(Modifier.fillMaxSize().padding(top = if (low) 10.dp else 16.dp, bottom = if (low) 8.dp else Edge), verticalArrangement = Arrangement.spacedBy(if (low) 8.dp else Gap)) {
        Box(Modifier.padding(horizontal = Edge)) { Head(Tx.s(R.string.playnext_list), if (list.isEmpty()) null else Tx.p(R.plurals.apps_upnext_entries, list.size, list.size)) }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(horizontal = Edge)) { EmptyList(Modifier.fillMaxSize(), on, leads = true) }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val narrow = ((maxWidth - Edge * 2 - Gap * 3) / 3.4f).coerceIn(124.dp, 190.dp)
            // Closed, a card is about the shape of a box, and no higher.
            val words = listWords(low) + 6.dp
            val tell = tells(list)
            val high = minOf(maxHeight, (narrow - 20.dp) * 1.55f + words + 20.dp)
            val state = rememberLazyListState()
            LaunchedEffect(at, list.size) { if (Motion.still) state.scrollToItem((at - 1).coerceAtLeast(0)) else state.animateScrollToItem((at - 1).coerceAtLeast(0)) }
            LazyRow(
                Modifier.fillMaxSize().fadingEdges(state, horizontal = true, dpad = false), state = state,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(list, key = { _, r -> r.key }) { i, r ->
                    val open = animateFloatAsState(if (i == at) 1f else 0f, Motion.move(), label = "card")
                    // Cards ease to a new place only while one is moved. An opening card pushes the others itself: eased
                    // too, they would be late and lie on it, and a scroll would fade them all in anew.
                    val ease = if (PlayNextUi.moving != null) Modifier.zIndex(if (r.entry == PlayNextUi.moving) 1f else 0f).animateItem(fadeInSpec = null, fadeOutSpec = null) else Modifier
                    // The width is read while measuring: an opening card is not composed again on the way.
                    ListCard(i, r, { open.value }, i == at, on && i == at, narrow, high, low, tell, ease.layout { m, _ ->
                        val w = (narrow.toPx() * (1f + 0.7f * open.value.coerceIn(0f, 1.2f))).toInt()
                        val p = m.measure(Constraints.fixed(w, high.roundToPx()))
                        layout(p.width, p.height) { p.place(0, 0) }
                    })
                }
            }
        }
    }
}

@Composable
private fun ListCard(i: Int, r: PlayNextUi.Row, open: () -> Float, front: Boolean, lit: Boolean, narrow: Dp, high: Dp, low: Boolean, tell: Boolean, modifier: Modifier) {
    val lifted = r.entry != null && PlayNextUi.moving == r.entry
    val pad = 10.dp
    val art = high - pad * 2 - 6.dp - listWords(low)
    Box(
        modifier.graphicsLayer { if (lifted) { translationY = -6.dp.toPx() } }.clip(WindowShape)
            // One carried passes over the others: nothing shows through it.
            .background(if (lifted) Palette.CardHigh else if (front) ToolTileHigh else ToolTile)
            .border(3.dp, if (lifted) Palette.Butter else if (lit) chosenInk else Color.Transparent, WindowShape).swallowTaps { PlayNextUi.tapList(i) }.testTag("playnext-list-$i"),
    ) {
        Box(Modifier.padding(start = pad, end = pad, top = pad).fillMaxWidth().height(art).clip(RoundedCornerShape(13.dp)).testTag("playnext-list-art-$i")) {
            val g = r.game
            if (g == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TandemIconTile(TIcon.Note, Palette.Butter) }
            else OpeningArt(g, open, narrow - pad * 2, narrow * 1.7f - pad * 2, art)
            Text("${i + 1}", color = Palette.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.padding(7.dp).background(Palette.NightDeep.copy(alpha = 0.86f), SmallShape).padding(horizontal = 9.dp, vertical = 4.dp))
        }
        // Every card has the same room for its words, so the pictures are of one height.
        val say = PlayNextUi.reasons
        val length = r.idea?.let { best(it, PlaySpan.Any) }
        // A closing card's length stays by its edge; an opening one's waits where the edge will be, off its name.
        if (length != null && !front) Box(Modifier.align(Alignment.TopEnd).padding(top = pad + art + 6.dp, end = pad)) { SpanRing(length, Palette.Mint) }
        Column(Modifier.laidOut(if (front) narrow * 1.7f else narrow).padding(start = pad, end = pad, top = pad + art + 6.dp, bottom = pad), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val size = if (low) 14.sp else 17.sp
                ShrinkText(r.game?.let { nameOf(it) } ?: r.entry?.note.orEmpty(), LocalTextStyle.current.forNames().copy(fontSize = size, lineHeight = size * 1.22f, fontWeight = FontWeight.Black), Modifier.weight(1f), maxLines = 2, minScale = 0.7f, color = Palette.Text)
                if (length != null) { if (front) SpanRing(length, Palette.Mint) else Spacer(Modifier.size(17.dp)) }
            }
            if (r.idea == null) Text(Tx.s(R.string.apps_upnext_note), color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold) else if (done(r)) PlayedTag() else if (tell && r.idea.kind != PlayKind.Fresh) KindTag(r.idea.kind)
            if (say && front && r.idea != null && r.idea.says.isNotEmpty()) {
                ShrinkText(PlayText.say(r.idea.says.first()), LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, minScale = 0.7f, color = Palette.Text)
                if (!low) Text(fits(r.idea), color = Palette.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The room for the words of a card of your list. */
@Composable
private fun listWords(low: Boolean): Dp = (if (!PlayNextUi.reasons) 60.dp else if (low) 74.dp else 102.dp) * textRoom

/** Whether the kinds tell these rows apart: the same word on every one says nothing. */
private fun tells(rows: List<PlayNextUi.Row>): Boolean = rows.mapNotNull { it.idea?.kind }.distinct().size > 1

/** The length a game fits, said only when it is proven. */
private fun fits(i: PlayIdea): String = best(i, PlaySpan.Any)?.let { Tx.s(R.string.playnext_fits, PlayText.span(it)) } ?: Tx.s(R.string.playnext_unknown)

/** The length to show for a game: the one chosen when it fits it, else the longest it is proven to fit; null when none is known. */
private fun best(i: PlayIdea, span: PlaySpan): PlaySpan? = if (span in i.fits) span else i.fits.maxByOrNull { it.ordinal }

// ---------------------------------------------------------------------------------------------------- the side

/**
 * Your list, then the ideas; [split]: the two side by side. One at a time has the lengths over them; with the three
 * windows those are the lengths, and the heading says which one the rows are measured by.
 */
@Composable
private fun SideRows(modifier: Modifier, split: Boolean) {
    // Another window brings other ideas: made two frames after it, so the press's own frame has only the windows to do.
    // Not while the rows themselves are gone along: there they are what the press is about.
    val (span, ideas) = if (PlayNextUi.area == PlayNextUi.Area.Rows) PlayNextUi.span to PlayNextUi.ideas else aFrameLater(2) { PlayNextUi.span to PlayNextUi.ideas }
    val leads = PlayNextUi.layout == ToolPlans.LIST
    val list = if (leads) emptyList() else PlayNextUi.list
    val at = if (PlayNextUi.area == PlayNextUi.Area.Rows) PlayNextUi.row else -1
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (PlayNextUi.layout == ToolPlans.ONE) Chips(split)
        if (split && !leads) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Rows(Modifier.weight(1f).fillMaxHeight(), at) { yours(list, at, narrow = true, span) }
            Rows(Modifier.weight(1f).fillMaxHeight(), if (at < 0) -1 else at - list.size) { suggested(ideas, list.size, at, narrow = true, span) }
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            // The names come before the tags where a row has no room for both.
            val narrow = maxWidth < 480.dp
            // One list of both, the headings among its items.
            val onto = if (at < 0) -1 else if (leads) at + 1 else if (at < list.size) at + 1 else at + 2 + (if (list.isEmpty()) 1 else 0)
            Rows(Modifier.fillMaxSize(), onto, exact = true) {
                if (!leads) yours(list, at, narrow, span)
                suggested(ideas, list.size, at, narrow, span)
            }
        }
    }
}

@Composable
private fun Rows(modifier: Modifier, at: Int, exact: Boolean = false, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    // The first row shows with its heading.
    val i = if (at < 0) -1 else if (exact) at else at + 1
    KeepInView(state, if (i == 1) 0 else i)
    LazyColumn(modifier.fadingEdges(state, dpad = false), state = state, verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp), content = content)
}

private fun LazyListScope.yours(list: List<PlayNextUi.Row>, at: Int, narrow: Boolean, span: PlaySpan) {
    item("yours") { Heading(Tx.s(R.string.playnext_list), null, span.takeIf { PlayNextUi.layout == ToolPlans.WINDOWS && it != PlaySpan.Any }) }
    if (list.isEmpty()) item("empty") { EmptyList(Modifier.fillMaxWidth(), false, leads = false) }
    val tell = tells(list)
    itemsIndexed(list, key = { _, r -> r.key }, contentType = { _, _ -> "yours" }) { i, r ->
        ListRow(r, i, i == at, narrow || !tell, r.idea?.let { best(it, span) }, Modifier.dragToMove(r, i), number = i + 1)
    }
}

private fun LazyListScope.suggested(ideas: List<PlayNextUi.Row>, from: Int, at: Int, narrow: Boolean, span: PlaySpan) {
    if (ideas.isEmpty()) return
    item("ideas") { Heading(Tx.s(R.string.playnext_ideas), Tx.s(if (PlayNextUi.board.learning) R.string.playnext_ideas_library else R.string.playnext_ideas_play)) }
    val tell = tells(ideas)
    // By place, not by game: other ideas are written into the rows that are there, one row a frame from the top.
    items(ideas.size, key = { "idea-$it" }, contentType = { "idea" }) { i ->
        val now = ideas[i] to ideas[i].idea?.let { best(it, span) }
        val (r, fits) = if (at >= 0) now else aFrameLater(i) { now }
        key(r.key) { ListRow(r, from + i, from + i == at, narrow || !tell, fits, Modifier) }
    }
}

@Composable
private fun Heading(text: String, sub: String?, span: PlaySpan? = null) = Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(text, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    if (sub != null) FitText(sub, LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), Modifier.weight(1f), color = Palette.Muted)
    if (span != null) {
        Spacer(Modifier.weight(1f))
        SpanRing(span, Palette.Mint, 14.dp)
        Text(PlayText.span(span), color = Palette.Mint, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.padding(end = 2.dp))
    }
}

/** A finger held on a row of your list picks it up; it goes where it is let go. */
@Composable
private fun Modifier.dragToMove(r: PlayNextUi.Row, i: Int): Modifier {
    var by by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(i)
    return zIndex(if (held) 1f else 0f).graphicsLayer { translationY = by }.pointerInput(r.key) {
        val step = size.height + 7.dp.toPx()
        detectDragGesturesAfterLongPress(
            onDragStart = { held = true; Sounds.select() },
            onDragEnd = { held = false; by = 0f; Sounds.confirm() },
            onDragCancel = { held = false; by = 0f },
        ) { change, amount ->
            change.consume()
            by += amount.y
            // Past half of the next row it takes that one's place, and stays under the finger.
            val to = now + if (by > step * 0.6f) 1 else if (by < -step * 0.6f) -1 else 0
            if (to != now && to in PlayNextUi.list.indices) {
                by += if (to > now) -step else step
                r.entry?.let { PlayNextUi.moveTo(it, to) }
                Sounds.move()
            }
        }
    }
}

/** A game on one line: [number] in your list, or an idea with its reason and "+ List". */
@Composable
private fun ListRow(r: PlayNextUi.Row, i: Int, lit: Boolean, plain: Boolean, fits: PlaySpan?, modifier: Modifier, number: Int? = null) {
    val lifted = r.entry != null && PlayNextUi.moving == r.entry
    val name = r.game?.let { NewWrap.name(it) } ?: r.entry?.note.orEmpty()
    // A long name takes the second line instead of the reason.
    val long = name.length + name.count { it.code >= 0x2E80 } > 28
    Row(
        modifier.fillMaxWidth().heightIn(min = (if (number == null) 52.dp else 44.dp) * textRoom).clip(RowShape).background(if (lit) ToolTileHigh else ToolTile)
            .border(2.dp, if (lifted) Palette.Butter else if (lit) chosenInk else Color.Transparent, RowShape)
            .swallowTaps { PlayNextUi.tapRow(i) }.padding(horizontal = 10.dp, vertical = 6.dp).testTag("playnext-row-$i"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (number != null) Text("$number", color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 14.dp))
        Box(Modifier.size(43.dp, 32.dp).clip(RoundedCornerShape(8.dp))) { if (r.game != null) GameCover(r.game, 43.dp, fill = true) else TandemIconTile(TIcon.Note, Palette.Butter) }
        Column(Modifier.weight(1f)) {
            ShrinkText(name, LocalTextStyle.current.forNames().copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold), maxLines = if (long) 2 else 1, minScale = 0.68f, color = Palette.Text)
            // Short: how long it runs or how it stands, the tag telling the rest.
            if (number == null && !long && PlayNextUi.reasons) r.idea?.lead?.let { ShrinkText(PlayText.fact(it), LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 2, minScale = 0.8f, color = Palette.Muted) }
        }
        // The length it is proven to fit; nothing when that isn't known, nor on the smallest screen, where the name and its reason need the room.
        if (!oneNarrow && fits != null) SpanRing(fits, Palette.Mint)
        if (done(r)) PlayedTag() else if (r.idea != null && !plain && r.idea.kind != PlayKind.Fresh) KindTag(r.idea.kind)
        if (number == null) Text(
            Tx.s(R.string.playnext_add), color = Palette.Text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            modifier = Modifier.clip(SmallShape).background(if (lit) Palette.Card else Palette.CardHigh).swallowTaps { PlayNextUi.add(r) }.padding(horizontal = 11.dp, vertical = 6.dp).testTag("playnext-add-$i"),
        )
    }
}

@Composable
private fun EmptyList(modifier: Modifier, lit: Boolean, leads: Boolean) = Column(
    modifier.clip(RowShape).background(ToolTile).border(2.dp, if (lit) chosenInk else Color.Transparent, RowShape).padding(horizontal = 14.dp, vertical = 12.dp).testTag("playnext-empty"),
    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = if (leads) Alignment.CenterHorizontally else Alignment.Start,
) {
    Text(Tx.s(R.string.playnext_empty), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    Text(Tx.s(R.string.playnext_empty_how), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

/** The lengths, and any time; the one chosen lit. */
@Composable
private fun Chips(split: Boolean) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
    for (s in listOf(PlaySpan.Any) + PlayNextUi.spans) {
        val on = PlayNextUi.span == s
        Box(
            Modifier.weight(PlayText.span(s).length + 5f, fill = false).height(32.dp * textRoom).clip(SmallShape).background(if (on) Palette.Accent else ToolTile).swallowTaps { PlayNextUi.choose(s) }.padding(horizontal = if (ScreenRoles.alone && !split) 9.dp else 13.dp).testTag("playnext-time-${s.id}"),
            contentAlignment = Alignment.Center,
        ) { FitText(PlayText.span(s), LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold), color = if (on) Palette.OnAccent else Palette.Muted, minScale = 0.6f) }
    }
}

// ---------------------------------------------------------------------------------------------------- small parts

/** What kind of idea it is, as a word in its color. */
@Composable
internal fun KindTag(kind: PlayKind) {
    val ink = PlayText.color(kind)
    FitText(PlayText.kind(kind), LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold), color = ink)
}

/** A game of your list played since it was put there: the bar's card counts the same ones. */
private fun done(r: PlayNextUi.Row): Boolean = r.entry != null && UpNext.played(r.entry, r.game)

@Composable
private fun PlayedTag() = FitText(Tx.s(R.string.apps_upnext_played), LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("playnext-played"), color = Palette.Mint)

/** Why: a line for each reason. Only ever what is known. With reasons switched off only how far off it is. */
@Composable
private fun Reasons(idea: PlayIdea, most: Int, low: Boolean, large: Boolean = false) {
    val size = if (large) 17.sp else if (low) 12.sp else 13.sp
    for (say in idea.says.take(most).filter { PlayNextUi.reasons || it is PlaySay.Closest }) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(top = if (large) 9.dp else 6.dp).size(5.dp).background(PlayText.color(idea.kind), CircleShape))
        ShrinkText(PlayText.say(say), LocalTextStyle.current.copy(fontSize = size, lineHeight = size * 1.3f, fontWeight = FontWeight.SemiBold), maxLines = 2, minScale = 0.8f, color = Palette.Text)
    }
}

/** How far along: played so far against the main story's stored length. Only drawn when both are known. */
@Composable
private fun PlayedBar(idea: PlayIdea, modifier: Modifier) = Box(modifier.height(5.dp).background(Palette.Text.copy(alpha = 0.16f), CircleShape)) {
    Box(Modifier.fillMaxWidth((idea.played.toFloat() / idea.whole).coerceIn(0.02f, 1f)).fillMaxHeight().background(PlayText.color(idea.kind), CircleShape))
}

/** A length as a ring: the longer, the fuller. */
@Composable
internal fun SpanRing(span: PlaySpan, ink: Color, size: Dp = 17.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.minDimension * 0.17f
    val inset = Offset(w / 2, w / 2)
    val room = Size(this.size.width - w, this.size.height - w)
    drawArc(ink.copy(alpha = 0.22f), 0f, 360f, false, inset, room, style = Stroke(w))
    val sweep = when (span) {
        PlaySpan.Ten -> 45f
        PlaySpan.Short, PlaySpan.Half -> 100f
        PlaySpan.Hour -> 180f
        PlaySpan.Hours -> 200f
        PlaySpan.Evening -> 360f
        PlaySpan.Any -> 0f
    }
    drawArc(ink, -90f, if (isRtlNow()) -sweep else sweep, false, inset, room, style = Stroke(w, cap = StrokeCap.Round))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.isRtlNow() = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

/** What the buttons do, at the foot of the page (with one screen) or of the side. */
@Composable
private fun Foot(modifier: Modifier) = Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { if (ToolChange.inTool && !ScreenRoles.alone) ToolChangeHints() else Hints() } }

@Composable
private fun RowScope.Hints() {
    if (toolMenuHints(PlayNextUi.MENU)) return
    if (PlayNextUi.moving != null) {
        ButtonHint("A", Tx.s(R.string.playnext_hint_here), Palette.Mint)
        ButtonHint(if (PlayNextUi.area == PlayNextUi.Area.Rows) "▲▼" else "◀▶", Tx.s(R.string.playnext_hint_move), Palette.Sky, tappable = false)
        ButtonHint("B", Tx.s(R.string.grid_hint_cancel), Palette.Lavender)
        return
    }
    val r = PlayNextUi.current
    if (r?.game != null) ButtonHint("A", Tx.s(R.string.apps_upnext_play), Palette.Mint)
    else if (r?.entry != null) ButtonHint("A", Tx.s(R.string.playnext_menu_note), Palette.Mint)
    if (r?.entry == null && r?.game != null) ButtonHint("X", Tx.s(R.string.playnext_hint_not_now), Palette.Sky)
    else if (r?.entry != null && PlayNextUi.layout == ToolPlans.LIST) ButtonHint("X", Tx.s(R.string.playnext_hint_off), Palette.Sky)
    ButtonHint("Y", Tx.s(R.string.playnext_hint_more), Palette.Butter, glyph = Glyph.Menu)
    if (r?.game != null) ButtonHint("Select", Tx.s(R.string.controls_command_surprise), Palette.Lavender)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}
