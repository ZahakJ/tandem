package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.ToolPlans
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * The Journal's pages. The big screen has the span in view: its name, its time in one large figure, one line against the
 * time before and the games it went to, with the week, the month or the year as art. The other screen has what is
 * highlighted there (JournalDayPane.kt). One screen has both, side by side or one over the other.
 */

/** The big screen, or the only one. */
@Composable
internal fun JournalPage() {
    DisposableEffect(Unit) { JournalUi.shown(1); onDispose { JournalUi.shown(-1) } }
    Box(Modifier.fillMaxSize().clipToBounds().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("journal")) {
        LayoutTurn(StatsLook.layout) {
            when {
                ScreenRoles.alone -> OnePlace { OneJournal() }
                ScreenRoles.libraryOnBottom -> JournalList(Modifier.fillMaxSize().background(rowInk.ground), rowInk, ArtForm.Wide)
                else -> SpanSide(Modifier.fillMaxSize(), ArtForm.Wide)
            }
        }
        ToolMenuCard(JournalUi.MENU, page = true)
        if (JournalUi.sheet) SheetOf()
    }
}

/** The page in one layout: how much of it there is once another one is on. */
private class LaidOut(val id: Int, val layout: String) { val left = Animatable(1f) }

/** From one layout to another, in milliseconds. */
private const val LAYOUT_MS = 340

/**
 * Another layout comes up under the one before it, which fades as the picture it was last. Changed again before it is
 * gone, every picture goes on from where it is. With less motion it is one change.
 */
@Composable
private fun LayoutTurn(layout: String, content: @Composable () -> Unit) {
    val pages = remember { mutableStateListOf(LaidOut(0, layout)) }
    if (pages.last().layout != layout) {
        val next = LaidOut(pages.last().id + 1, layout)
        if (Motion.still) pages.clear()
        pages.add(next)
    }
    val now = pages.last()
    // The newest lowest: what is over it is on its way out.
    for (p in pages.asReversed().toList()) key(p.id) {
        val on = p === now
        val picture = rememberGraphicsLayer()
        if (!on) LaunchedEffect(Unit) { p.left.animateTo(0f, tween(LAYOUT_MS, easing = Softly)); pages.remove(p) }
        Box(
            Modifier.fillMaxSize().drawWithContent {
                if (on) picture.record { this@drawWithContent.drawContent() }
                picture.alpha = p.left.value
                drawLayer(picture)
            },
        ) { if (on) content() }
    }
}

/** The other screen. */
@Composable
fun JournalDeck(modifier: Modifier = Modifier) {
    if (ToolChange.plan == JournalUi.plan) { ToolChangeDeck(modifier); return }
    Box(modifier.clipToBounds().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("journal-deck")) {
        if (ScreenRoles.libraryOnBottom) SpanSide(Modifier.fillMaxSize(), ArtForm.Wide) else JournalList(Modifier.fillMaxSize(), rowInk, ArtForm.Wide)
        ToolMenuCard(JournalUi.MENU, page = false)
    }
}

/** The picture to save, laid out beside the page: the hills of what is in view. */
@Composable
private fun SheetOf() {
    val scene = JournalUi.scene
    val keys = remember(scene) { pictured(scene) }
    val arts = rememberArts(keys)
    // Read here: one that can't be read is not waited for.
    StatsArt.misses
    StatsSheet(scene, inksOf(scene), arts, ready = keys.all { it in arts || StatsArt.bare(it) }, JournalUi::sheetDone)
}

/** The span or the list in view, made again when what it is made of changes. */
@Composable
internal fun journalScene(): StatView {
    // Read here, so the page is drawn again with them.
    StatsData.version; Lang.revision.intValue; Dates.choice; StatsLook.before
    return JournalUi.scene
}

// ------------------------------------------------------------------------------------------------ the span

/** What a span had behind its words last: a list, or all time, comes onto that, not onto the dark. */
internal class PageLeft {
    var scene: StatView? = null
    var wash: String? = null

    /** Told in every frame; a list changes nothing. */
    @Composable
    fun see(scene: StatView) {
        if (JournalUi.step != null) return
        this.scene = scene
        wash = if (JournalUi.logged) logLead() else scene.hills.firstOrNull { it.game != null }?.key
    }
}

/** How far a game's art is in over the page it comes onto; begins anew with each [page] that has one. */
@Composable
internal fun rememberArtIn(page: String?): CoverIn = remember(page) { CoverIn().apply { drawn = !Motion.still } }

/** What stays behind until a game's art is wholly in ([seen]), and is all there is where no art comes. Under the art it is not drawn, but ready for the way back. */
@Composable
internal fun PageGround(left: PageLeft, form: ArtForm, over: CoverIn?, seen: () -> Float = { over?.come ?: 0f }) {
    val scene = left.scene
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (over != null && seen() >= 1f) 0f else 1f }) {
        if (StatsLook.hills && scene != null) Sky(scene, inksOf(scene), form) else JournalWash(left.wash)
    }
}

/**
 * [g]'s art over the whole place, coming in over what is behind it. The picture has a short fade of its own as it is
 * read, so the dark under it comes last: before, it showed through and the page went dark on the way.
 */
@Composable
internal fun PageArt(g: Game, form: ArtForm, over: CoverIn, seen: () -> Float = { over.come }) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen() }.drawBehind { drawRect(ArtDark, alpha = soft((seen() - 0.7f) / 0.3f)) }) {
        HeldArt(g) { over.shown(scope) }
        ArtShade(form)
    }
}

@Composable
private fun Sky(scene: StatView, inks: Map<String, Color>, form: ArtForm) =
    StatsSky(leadOf(scene, inks), Modifier.fillMaxSize(), side = form == ArtForm.Wide, bare = { x, y -> if (form == ArtForm.Wide) x < 0.34f && y < 0.62f else y < 0.34f })

// ------------------------------------------------------------------------------------------------ a span and a list

/** From a span into a list and back, in milliseconds: the time the hills take from one span to the next. */
private const val LIST_MS = 460

/** How far the span in this place is gone for a list, 0 to 1. Read while drawing. */
internal val LocalGone = staticCompositionLocalOf<() -> Float> { { 0f } }

internal fun soft(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

private val Softly = Easing(::soft)

/** The words of a span make room first. */
@Composable
private fun Modifier.goesFirst(): Modifier { val gone = LocalGone.current; return graphicsLayer { alpha = 1f - soft(gone() / 0.4f) } }

/**
 * What is in here stays as the picture it was last, once it is not [live] any more and has left: what it was can fade,
 * and is never gone in one frame. Live again before that is over, and [what] it shows is the same, that picture lies
 * over it a moment longer: a list made anew is bare for a frame as its edges begin to fade.
 */
@Composable
private fun Modifier.kept(live: Boolean, what: () -> Any?): Modifier {
    val one = rememberGraphicsLayer()
    val other = rememberGraphicsLayer()
    val held = remember { Kept() }
    val covered = remember(live) {
        val same = live && held.what != null && held.what == Snapshot.withoutReadObservation(what)
        if (same) held.turned = !held.turned
        mutableStateOf(same)
    }
    LaunchedEffect(live) { if (covered.value) { repeat(6) { withFrameNanos { } }; covered.value = false } }
    return drawWithContent {
        val (now, before) = if (held.turned) other to one else one to other
        if (live) { now.record { this@drawWithContent.drawContent() }; held.what = what() }
        drawLayer(now)
        if (covered.value) drawLayer(before)
    }
}

/** What the last picture is of, and which of the two it is in. */
private class Kept { var what: Any? = null; var turned = false }

/** The list in view, or the one just left: it goes as it came. */
private class ListHeld {
    var scene: StatView? = null
    var hill: Hill? = null
    var art: Game? = null
}

/**
 * A span and a list in one place, and the way from one to the other: the hills sink into the ground, the words make
 * room, and the list's words and art come in over them; back again the same way round. Whichever is leaving is only a
 * picture. With less motion the page before stays until the art is there, and then it is the list.
 * [span] gets what it shows, and whether it is the page; [list] what it says, and how far its art and its words are there.
 */
@Composable
private fun SpanOrList(
    scene: StatView, left: PageLeft, form: ArtForm,
    span: @Composable (StatView, Boolean) -> Unit,
    list: @Composable (StatView, Hill?, Game?, CoverIn, () -> Float, () -> Float) -> Unit,
) {
    val inList = JournalUi.step != null
    val held = remember { ListHeld() }
    if (inList) { held.scene = scene; held.hill = JournalUi.hill; held.art = pageArt() }
    val turn = remember { Animatable(if (inList) 1f else 0f) }
    val gone by remember { derivedStateOf { turn.value >= 1f } }
    val back by remember { derivedStateOf { turn.value <= 0f } }
    val listed = held.scene.takeIf { inList || !back }
    val over = if (listed != null) rememberArtIn(if (held.art == null) null else "list") else null
    val ready by rememberUpdatedState { over == null || held.art == null || over.come >= 1f }
    LaunchedEffect(inList) {
        val to = if (inList) 1f else 0f
        if (turn.value == to) return@LaunchedEffect
        if (Motion.still) {
            if (inList) withTimeoutOrNull(300) { snapshotFlow { ready() }.first { it } }
            turn.snapTo(to)
        } else {
            // On its way in the first frame after the press.
            turn.snapTo((turn.value + if (inList) 0.04f else -0.04f).coerceIn(0f, 1f))
            turn.animateTo(to, tween(LIST_MS, easing = LinearEasing))
        }
    }
    val art = { (over?.come ?: 0f) * soft((turn.value - 0.08f) / 0.8f) }
    PageGround(left, form, over, art)
    val spanned = (if (inList) left.scene else scene).takeIf { !inList || !gone }
    if (spanned != null) Box(Modifier.fillMaxSize().then(if (inList) Modifier.clearAndSetSemantics { } else Modifier)) {
        CompositionLocalProvider(LocalGone provides { turn.value }) { span(spanned, !inList) }
    }
    if (listed != null && over != null) Box(
        Modifier.fillMaxSize().then(
            // What is under it takes no finger on its way out.
            if (inList) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier.clearAndSetSemantics { },
        ),
    ) { CompositionLocalProvider(LocalGone provides { turn.value }) { list(listed, held.hill, held.art, over, art) { soft((turn.value - 0.3f) / 0.5f) } } }
}

/** The game whose art the page is: of a list the one the highlight is on, or one of its system or status; of all time the chosen one. */
@Composable
private fun pageArt(): Game? = if (JournalUi.step != null) JournalUi.hill.let { it?.game ?: it?.face } else if (JournalUi.far == LogFar.All) logLead()?.let { JournalData.game(it) } else null

@Composable
private fun SpanSide(modifier: Modifier, form: ArtForm) = BoxWithConstraints(modifier.clipToBounds()) {
    val scene = journalScene()
    val left = remember { PageLeft() }
    left.see(scene)
    if (StatsLook.log) {
        val art = pageArt()
        val over = rememberArtIn(if (art == null) null else if (JournalUi.step != null) "list" else "all")
        // One ground for all of them: what a span stands on is still there when a list comes.
        PageGround(left, form, over)
        if (JournalUi.step != null) ListArt(scene, form, JournalUi.hill, art, over) else LogBars(scene, form, art, over)
        return@BoxWithConstraints
    }
    val u = (maxHeight / 540.dp).coerceIn(0.7f, 1.3f)
    SpanOrList(
        scene, left, form,
        span = { s, _ -> Box(Modifier.fillMaxSize().padding(horizontal = 48.dp * u).padding(top = 40.dp * u, bottom = 24.dp * u)) { Span(s, form, u) } },
        list = { s, h, art, over, seen, words -> ListArt(s, form, h, art, over, seen, words) },
    )
}

@Composable
private fun Span(scene: StatView, form: ArtForm, u: Float) {
    val ink = washInk
    if (StatsLook.hills) { Hilly(scene, ink, u); return }
    when (JournalUi.span) {
        StatSpan.Week -> Column(Modifier.fillMaxSize().goesFirst()) {
            PageName(ink, u)
            Spacer(Modifier.height(26.dp * u))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                SpanWords(scene, ink, u, Modifier.weight(1f))
                if (form == ArtForm.Wide) GameLines(scene, ink, u, Modifier.width(262.dp * u))
            }
            WeekArt(ink, Modifier.fillMaxWidth().height(238.dp * u))
        }
        else -> Row(Modifier.fillMaxSize().goesFirst(), horizontalArrangement = Arrangement.spacedBy(46.dp * u)) {
            Column(Modifier.width(236.dp * u).fillMaxHeight()) {
                PageName(ink, u)
                Spacer(Modifier.height(54.dp * u))
                SpanWords(scene, ink, u, Modifier.fillMaxWidth())
                Spacer(Modifier.height(26.dp * u))
                GameLines(scene, ink, u, Modifier.fillMaxWidth())
            }
            if (JournalUi.span == StatSpan.Month) JournalCalendar(Modifier.weight(1f).fillMaxHeight().padding(top = 6.dp * u), gap = 8.dp)
            else YearArt(ink, Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp * u))
        }
    }
}

/** The days of the week as their art, or a month's days or a year's months in one row: what stands under the hills. */
@Composable
private fun UnderHills(ink: RowInk, modifier: Modifier) = if (JournalUi.span == StatSpan.Week) WeekArt(ink, modifier) else SpanRow(ink, modifier)

/** The span as a hill for each game, over its days or months. */
@Composable
private fun Hilly(scene: StatView, ink: RowInk, u: Float) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.width(270.dp * u).padding(end = 10.dp).goesFirst()) {
            PageName(ink, u)
            Spacer(Modifier.height(26.dp * u))
            SpanWords(scene, ink, u, Modifier.fillMaxWidth())
        }
        HillsOf(scene, Modifier.weight(1f).fillMaxHeight(), small = false, Land(330.dp * u, 48.dp * u, 160.dp * u, 26.dp * u))
    }
    UnderHills(ink, Modifier.goesFirst().fillMaxWidth().padding(top = 14.dp * u).height((if (JournalUi.span == StatSpan.Week) 118.dp else 92.dp) * u))
}

@Composable
private fun HillsOf(scene: StatView, modifier: Modifier, small: Boolean, land: Land) {
    val inks = inksOf(scene)
    val arts = rememberArts(remember(scene) { pictured(scene) })
    val ctx = LocalContext.current
    LaunchedEffect(scene) { StatsAhead.arts(ctx, scene, ::pictured) }
    StatsPicture(scene, inks, arts, small, land, modifier, focus = JournalUi.today?.main) { i -> scene.hills.getOrNull(i)?.let { JournalUi.keepOne(it.key) } }
}

/** The page's name; of one game alone, that game's. */
@Composable
internal fun PageName(ink: RowInk, u: Float, modifier: Modifier = Modifier) {
    val only = JournalUi.only
    Text(
        if (only != null) JournalData.title(only) else Tx.s(R.string.apps_journal_title), modifier.testTag("journal-name"), color = ink.ink.copy(alpha = 0.86f),
        fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        style = if (only != null) LocalTextStyle.current.forNames() else LocalTextStyle.current,
    )
}

/** How a line stands against the time before: more in green, anything else quiet. */
@Composable
internal fun wayColor(way: Int, ink: RowInk): Color = if (way > 0) { val t = Themes.live; remember(t, ink) { Contrast.readable(t.mint, ink.ground, t.text) } } else ink.quiet

/** Which span, its time, and one line about it. */
@Composable
private fun SpanWords(scene: StatView, ink: RowInk, u: Float, modifier: Modifier, one: Boolean = false) = Column(modifier) {
    val base = LocalTextStyle.current
    val big = if (one) 40f else 62f
    FitText(scene.title, base.copy(fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold), Modifier.testTag("journal-span"), color = ink.quiet, minScale = 0.6f)
    if (scene.hills.isEmpty()) {
        Text(scene.none, Modifier.testTag("journal-none"), color = ink.ink, fontSize = (26f * u).sp, lineHeight = (34f * u).sp, fontWeight = FontWeight.ExtraBold, style = balanced())
        // Only the hills have mountains.
        if (StatsLook.hills && scene.noneMore.isNotEmpty()) Text(scene.noneMore, color = ink.quiet, fontSize = (17f * u).sp, lineHeight = (23f * u).sp, fontWeight = FontWeight.SemiBold, style = balanced())
        return@Column
    }
    FitText(scene.figure, base.copy(fontSize = (big * u).sp, lineHeight = (big * 1.2f * u).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-time"), color = ink.ink, minScale = 0.45f)
    ShrinkText(
        scene.change ?: scene.line, base.copy(fontSize = (17f * u).sp, lineHeight = (23f * u).sp, fontWeight = FontWeight.SemiBold), Modifier.testTag("journal-change"),
        maxLines = 2, minScale = 0.8f, color = wayColor(if (scene.change != null) scene.way else 0, ink),
    )
}

/** The games a span went to, the most played first; a tap leads to that game's days. */
@Composable
private fun GameLines(scene: StatView, ink: RowInk, u: Float, modifier: Modifier) {
    if (JournalUi.only != null) return
    val room = textRoom.coerceAtMost(1.4f)
    Column(modifier.testTag("journal-games")) {
        for (h in scene.hills.take(4)) Row(Modifier.fillMaxWidth().height(34.dp * u * room).plainTap { JournalUi.keepOne(h.key) }, verticalAlignment = Alignment.CenterVertically) {
            RowCover(h.key, 24.dp * u, ink)
            Spacer(Modifier.width(10.dp * u))
            Text(h.name, Modifier.weight(1f), color = ink.ink.copy(alpha = 0.9f), fontSize = (16f * u).sp, lineHeight = (21f * u).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            Spacer(Modifier.width(10.dp * u))
            Text(h.short, color = ink.quiet, fontSize = (15f * u).sp, lineHeight = (21f * u).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

/** A game's cover in a row, one that is gone too. */
@Composable
internal fun RowCover(key: String, size: Dp, ink: RowInk) = Box(Modifier.size(size).clip(rounded(size * 0.24f)).background(ink.chip)) {
    val g = JournalData.game(key)
    if (g != null) GameCover(g, size, fill = true, still = true) else SessionArt(key, null)
}

/** A list in view, all time, by system or by status: the art of the game the highlight is on (of a system or a status, one of its games), with its words, and what the list adds up to. */
@Composable
private fun ListArt(scene: StatView, form: ArtForm, h: Hill?, art: Game?, over: CoverIn, seen: () -> Float = { over.come }, words: () -> Float = { 1f }) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val across = maxWidth
    val down = maxHeight
    if (art != null) PageArt(art, form, over, seen)
    val ink = washInk
    // White as soon as the art is dark enough under them: they come in at that time, not in a grey between.
    val white by remember(art != null) { derivedStateOf { if (art != null) (seen() * 1.8f).coerceAtMost(1f) else 0f } }
    val on = lerp(ink.ink, Color.White, white)
    val soft = lerp(ink.quiet, Color.White.copy(alpha = 0.78f), white)
    val comes = Modifier.graphicsLayer { alpha = words() }
    val u = when (form) { ArtForm.Wide -> down / 540.dp; ArtForm.Side -> minOf(down / 540.dp, across / 420.dp); ArtForm.Band -> down / 170.dp }.coerceIn(0.62f, 1.4f)
    val side = when (form) { ArtForm.Wide -> 48.dp * u; ArtForm.Side -> 32.dp * u; ArtForm.Band -> 24.dp }
    val base = LocalTextStyle.current
    Box(Modifier.fillMaxSize().padding(horizontal = side).padding(top = (if (form == ArtForm.Band) 10.dp else 40.dp) * u, bottom = (if (form == ArtForm.Band) 10.dp else 44.dp) * u)) {
        // On a screen of its own the page's name is at the same place on both: it stays.
        if (form != ArtForm.Band) Column(Modifier.fillMaxWidth().then(if (form == ArtForm.Wide) Modifier else comes), verticalArrangement = Arrangement.spacedBy(4.dp * u)) {
            Text(Tx.s(R.string.apps_journal_title), color = on.copy(alpha = 0.88f), fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            // The two things known of it as a whole.
            for ((name, value) in scene.facts) Row(Modifier.fillMaxWidth().then(if (form == ArtForm.Wide) comes else Modifier), horizontalArrangement = Arrangement.spacedBy(9.dp * u)) {
                Text(name, color = soft, fontSize = (15f * u).sp, lineHeight = (20f * u).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(value, Modifier.weight(1f), color = on, fontSize = (15f * u).sp, lineHeight = (20f * u).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).then(comes).widthIn(max = if (form == ArtForm.Wide) across * 0.66f else Dp.Infinity), verticalArrangement = Arrangement.spacedBy(if (form == ArtForm.Band) 2.dp else 6.dp)) {
            val size = when (form) { ArtForm.Wide -> 54f; ArtForm.Side -> 40f; ArtForm.Band -> 34f } * u
            ShrinkText(
                h?.name ?: scene.none.ifEmpty { scene.title }, base.forNames().copy(fontSize = size.sp, lineHeight = (size * 1.12f).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-list-title"),
                maxLines = if (form == ArtForm.Band) 1 else 2, minScale = 0.5f, color = on,
            )
            val said = if (h == null) "" else listOf(h.value, h.sub, h.more).filter { it.isNotBlank() }.joinParts()
            if (said.isNotBlank()) ShrinkText(said, base.copy(fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.SemiBold), maxLines = 2, minScale = 0.8f, color = on.copy(alpha = 0.9f))
        }
    }
}

// ------------------------------------------------------------------------------------------------ one screen

@Composable
private fun OneJournal() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val across = maxWidth
    val down = maxHeight
    val scene = journalScene()
    val low = oneNarrow && across < down * 1.5f
    val list = JournalUi.step != null
    val left = remember { PageLeft() }
    left.see(scene)
    /** A list: its art, and beside it or under it its rows, which come in on their own ground once the span's words have made room; on the way back they fade first and their ground stays a little longer, then it lifts off the day, which is there at once. Each goes on from where it is when the way turns round. */
    @Composable
    fun Listed(rows: Boolean, art: @Composable (ArtForm) -> Unit) {
        val gone = LocalGone.current
        val own = rowInk.ground
        val still = Motion.still
        val there = remember { Animatable(if (gone() >= 1f) 1f else 0f) }
        val words = remember { Animatable(1f) }
        LaunchedEffect(rows) {
            if (still) { there.snapTo(if (rows) 1f else 0f); words.snapTo(1f); return@LaunchedEffect }
            if (rows) {
                val anew = there.value == 0f
                if (anew) words.snapTo(1f) else launch { words.animateTo(1f, tween(110, easing = Softly)) }
                there.animateTo(1f, tween(190, delayMillis = if (anew) 90 else 0))
            } else {
                launch { words.animateTo(0f, tween(110, easing = Softly)) }
                there.animateTo(0f, tween(140, delayMillis = 50, easing = Softly))
            }
        }
        val comes = Modifier.graphicsLayer { alpha = if (still) gone() else there.value }.background(own).graphicsLayer { alpha = if (still) 1f else words.value }.kept(rows) { JournalUi.step to JournalUi.at }
        if (low) Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(down * 0.33f).clipToBounds()) { art(ArtForm.Band) }
            Box(Modifier.fillMaxWidth().weight(1f).then(comes)) { if (rows) JournalList(Modifier.fillMaxSize(), rowInk, ArtForm.Band) }
        } else Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(across * if (across > down * 1.5f) 0.44f else 0.4f).fillMaxHeight().clipToBounds()) { art(ArtForm.Side) }
            Box(Modifier.weight(1f).fillMaxHeight().then(comes)) { if (rows) JournalList(Modifier.fillMaxSize(), rowInk, ArtForm.Side) }
        }
    }
    if (!StatsLook.log) {
        SpanOrList(
            scene, left, ArtForm.Side,
            span = { s, page -> OneSpan(s, page, low, across, down) },
            list = { s, h, art, over, seen, words -> Listed(list) { ListArt(s, it, h, art, over, seen, words) } },
        )
        return@BoxWithConstraints
    }
    when {
        list -> CompositionLocalProvider(LocalGone provides { 1f }) { Listed(true) { ListArt(scene, it, left, Modifier.fillMaxSize()) } }
        // The bars over the icons, or beside them where there is the width.
        JournalUi.logged && low -> Column(Modifier.fillMaxSize()) {
            LogBars(scene, ArtForm.Band, left, Modifier.fillMaxWidth().height(down * 0.56f))
            LogIcons(Modifier.fillMaxWidth().weight(1f), rowInk, ArtForm.Band)
        }
        JournalUi.logged -> Row(Modifier.fillMaxSize()) {
            LogBars(scene, ArtForm.Side, left, Modifier.width(across * 0.56f).fillMaxHeight())
            LogIcons(Modifier.weight(1f).fillMaxHeight(), rowInk, ArtForm.Side)
        }
    }
}

/** A span with its day on the only screen. Where it is not the [page] any more the day is only a picture, and makes room as the words do; turned round halfway it comes back from where it is. */
@Composable
private fun OneSpan(scene: StatView, page: Boolean, low: Boolean, across: Dp, down: Dp) {
    val ink = washInk
    val gone = LocalGone.current
    val still = Motion.still
    val day = remember { Animatable(1f) }
    LaunchedEffect(page) { if (still) day.snapTo(1f) else day.animateTo(if (page) 1f else 0f, tween((LIST_MS * 0.4f).toInt(), easing = Softly)) }
    @Composable
    fun Day(modifier: Modifier, form: ArtForm) = Box(modifier.graphicsLayer { alpha = if (!still) day.value else if (page) 1f else 1f - soft(gone() / 0.4f) }.kept(page) { Triple(JournalUi.span, JournalUi.day, JournalUi.inDay) }) { if (page) JournalList(Modifier.fillMaxSize(), ink, form) }
    when {
        // What runs across has the day under it.
        low && (JournalUi.span == StatSpan.Week || StatsLook.hills) -> Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 14.dp)) {
                OneHead(scene, ink, Modifier.goesFirst())
                Spacer(Modifier.height(10.dp))
                if (StatsLook.hills) HillsOf(scene, Modifier.fillMaxWidth().height(down * 0.3f), small = true, Land(24.dp, 24.dp, down, 8.dp))
                UnderHills(ink, Modifier.goesFirst().fillMaxWidth().height(down * (if (StatsLook.hills) 0.15f else 0.31f)))
            }
            Day(Modifier.fillMaxWidth().weight(1f), ArtForm.Band)
        }
        low -> Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
            OneHead(scene, ink, Modifier.goesFirst().padding(horizontal = 24.dp))
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                Box(Modifier.weight(1.25f).fillMaxHeight().goesFirst().padding(start = if (JournalUi.span == StatSpan.Month) 14.dp else 24.dp)) {
                    if (JournalUi.span == StatSpan.Month) JournalCalendar(Modifier.fillMaxSize(), gap = 5.dp) else YearArt(ink, Modifier.fillMaxSize().padding(top = 8.dp))
                }
                Day(Modifier.weight(1f).fillMaxHeight(), ArtForm.Side)
            }
        }
        else -> Row(Modifier.fillMaxSize()) {
            val u = (down / 540.dp).coerceIn(0.7f, 1.2f)
            Column(Modifier.width(across * 0.56f).fillMaxHeight().padding(start = 36.dp * u, end = 10.dp, top = 30.dp * u, bottom = 14.dp)) {
                PageName(ink, u, Modifier.goesFirst())
                Spacer(Modifier.height((if (JournalUi.span == StatSpan.Week && StatsLook.layout == ToolPlans.ART) 26.dp else 10.dp) * u))
                if (StatsLook.hills) {
                    SpanWords(scene, ink, u, Modifier.goesFirst().fillMaxWidth(), one = true)
                    HillsOf(scene, Modifier.fillMaxWidth().weight(1f), small = true, Land(36.dp * u, across, 150.dp * u, 10.dp))
                    UnderHills(ink, Modifier.goesFirst().fillMaxWidth().height((if (JournalUi.span == StatSpan.Week) 104.dp else 84.dp) * u))
                } else when (JournalUi.span) {
                    StatSpan.Week -> {
                        SpanWords(scene, ink, u, Modifier.goesFirst().fillMaxWidth())
                        Spacer(Modifier.weight(1f))
                        WeekArt(ink, Modifier.goesFirst().fillMaxWidth().height(224.dp * u))
                    }
                    StatSpan.Month -> { OneHead(scene, ink, Modifier.goesFirst()); JournalCalendar(Modifier.goesFirst().fillMaxWidth().weight(1f).padding(top = 8.dp), gap = 6.dp) }
                    StatSpan.Year -> { OneHead(scene, ink, Modifier.goesFirst()); YearArt(ink, Modifier.goesFirst().fillMaxWidth().weight(1f).padding(top = 14.dp)) }
                }
            }
            Day(Modifier.weight(1f).fillMaxHeight(), ArtForm.Side)
        }
    }
}

@Composable
private fun ListArt(scene: StatView, form: ArtForm, left: PageLeft, modifier: Modifier) = Box(modifier.clipToBounds()) {
    val art = pageArt()
    val over = rememberArtIn(if (art == null) null else if (JournalUi.step != null) "list" else "all")
    PageGround(left, form, over)
    ListArt(scene, form, JournalUi.hill, art, over)
}

/** A span in the room of two lines: its name over its time, and the line about it at the end. */
@Composable
private fun OneHead(scene: StatView, ink: RowInk, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    val base = LocalTextStyle.current
    Column(Modifier.weight(1f, fill = false)) {
        FitText(scene.title, base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold), Modifier.testTag("journal-span"), color = ink.quiet, minScale = 0.7f)
        FitText(scene.figure.ifEmpty { scene.none }, base.copy(fontSize = if (scene.hills.isEmpty()) 20.sp else 34.sp, lineHeight = if (scene.hills.isEmpty()) 27.sp else 41.sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-time"), color = ink.ink, minScale = 0.6f)
    }
    if (scene.hills.isNotEmpty()) Box(Modifier.weight(1f).padding(bottom = 6.dp), contentAlignment = Alignment.BottomEnd) {
        ShrinkText(scene.change ?: scene.line, base.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End), Modifier.testTag("journal-change"), maxLines = 2, minScale = 0.8f, color = wayColor(if (scene.change != null) scene.way else 0, ink))
    }
}
