package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Cabinet
import io.github.zahakj.tandem.data.CabinetData
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.ShelfTab
import io.github.zahakj.tandem.data.TrophyShelf
import io.github.zahakj.tandem.data.TrophyTier
import io.github.zahakj.tandem.ui.TrophiesUi.Zone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The cabinet: a shelf for each game with its trophies standing on it. The game in view has the tall shelf with its
 * cover and two rows; the ones before and after it stand small around it, so going down the cabinet changes what is on
 * the shelves and nothing about where they are. Above them all, while there is any, what is within reach.
 */

/** The share of a single screen the cabinet has; the list has the rest. */
private const val ONE_SHARE = 0.57f

/** The page: a layout, and on a single screen the list beside it. */
@Composable
internal fun TrophiesPage() {
    val single = ScreenRoles.alone
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }.testTag("trophies")) {
        // A picture of its own: painted once, not at every frame of what moves in front of it.
        Spacer(Modifier.fillMaxSize().kept().trophyRoom(ShelfLight.gold))
        if (!TrophyFeats.ready) return@Box
        if (!single) { TrophyMain(false); ToolMenuCard(TrophiesUi.MENU, page = true); return@Box }
        // On one screen the art is behind the list as well: no edge down the middle of it.
        if (TrophiesUi.layout == TrophyLayout.Closest) TrophiesUi.line.getOrNull(TrophiesUi.lineAt)?.let { ClosestGround(it, true) }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.weight(ONE_SHARE).fillMaxHeight()) { TrophyMain(true) }
                TrophyDeckBody(Modifier.weight(1f - ONE_SHARE).fillMaxHeight().padding(end = 16.dp, top = 16.dp), compact = true)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 10.dp), contentAlignment = Alignment.Center) { KeyHintBar { TrophyHints() } }
        }
        ToolMenuCard(TrophiesUi.MENU, page = true)
    }
}

@Composable
private fun TrophyMain(single: Boolean) {
    if (TrophyFeats.cabinet.shelves.isEmpty()) { NoShelves(single); return }
    when (TrophiesUi.layout) {
        TrophyLayout.Cabinet -> CabinetPage(single)
        TrophyLayout.Closest -> ClosestPage(single)
        TrophyLayout.Latest -> LatestPage(single)
    }
}

/** The colors of a shelf: its wall and board in the main color of the game's cover, the light on them always a trophy's gold. */
internal object ShelfLight {
    private val known = java.util.concurrent.ConcurrentHashMap<String, Color>()
    val gold: Color get() = TrophyTier.Gold.metal().first

    /** Tandem's own shelf: amber, as gold laid thin over a dark card turns grey. */
    val own = Color(0xFFC4781C)

    /** The cover's color. It is read once for a game, off the main thread; gold until then, and where a cover has none. */
    @Composable
    fun of(s: TrophyShelf?): Color {
        val key = s?.game ?: return if (s?.from == FeatFrom.Tandem) own else gold
        known[key]?.let { return it }
        val ctx = LocalContext.current.applicationContext
        val got by produceState(gold, key) {
            value = withContext(Dispatchers.IO) {
                // No cover yet: gold for now, and asked again the next time.
                val box = runCatching { Libraries.games.firstOrNull { it.key == key }?.let { g -> Libraries.of(g)?.box(g) } }.getOrNull() ?: return@withContext gold
                known.getOrPut(key) { runCatching { FolderArtCache.dominant(ctx, box.path) }.getOrNull()?.let { Color(it) } ?: gold }
            }
        }
        return got
    }
}

/** Painted once and kept as a picture until it changes. */
internal fun Modifier.kept(): Modifier = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }

/** The room the shelves stand in: the look's own ground, a light from above in [warm], and in a dark look a few still stars. */
internal fun Modifier.trophyRoom(warm: Color): Modifier = composed {
    val deep = Palette.NightDeep
    val dark = Themes.live.text.luminance() > 0.5f
    drawWithCache {
        val w = size.width
        val h = size.height
        val sky = Brush.verticalGradient(0f to lerp(deep, warm, 0.2f), 0.45f to lerp(deep, warm, 0.08f), 1f to deep)
        val lamp = Brush.radialGradient(0f to warm.copy(alpha = if (dark) 0.5f else 0.3f), 0.5f to warm.copy(alpha = 0.16f), 1f to warm.copy(alpha = 0f), center = Offset(w / 2, -h * 0.12f), radius = w * 0.62f)
        // The same few every time: a count of steps, no chance in it.
        val stars = if (!dark) emptyList() else (0 until 46).map { i ->
            Triple(Offset(((i * 7919 + 13) % 1000) / 1000f * w, ((i * 5519 + 311) % 1000) / 1000f * h), (0.7f + (i % 3) * 0.45f) * density, 0.16f + (i % 5) * 0.08f)
        }
        onDrawBehind {
            drawRect(sky)
            drawRect(lamp)
            for ((at, r, a) in stars) drawCircle(Color.White.copy(alpha = a), r, at)
        }
    }
}

/** The page's name, with how many of all are earned and in how many games. A shelf by itself says its own count, so it isn't said here too. */
@Composable
internal fun TrophyHead(data: CabinetData, modifier: Modifier = Modifier, short: Boolean = false) {
    // Large text on one screen, or something else at the end of the line: how many games is said by the shelves too.
    val brief = short || ScreenRoles.alone && LocalDensity.current.fontScale > 1.15f
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).background(Palette.Butter, rounded(9.dp)), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.Trophy, Palette.NightDeep, Modifier.size(17.dp), cut = Palette.Butter) }
        Text(Tx.s(R.string.apps_achievements_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1)
        if (data.total > 0 && !(data.shelves.size == 1 && TrophyFeats.source == null)) BoxWithConstraints(Modifier.weight(1f, fill = false).padding(start = 4.dp)) {
            val count = Tx.s(R.string.bar_trophies_count, data.earned, data.total)
            val style = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            val measurer = rememberTextMeasurer(2)
            // In how many games only where all of it fits, and nothing where the count itself doesn't: a number is never cut.
            fun fits(it: String) = measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth
            // Kept to one source, that comes before how many games: it is why the numbers are smaller.
            val from = TrophyFeats.source?.let { "  ·  " + TrophyText.source(it) }.orEmpty()
            val games = if (brief || data.games == 0) "" else "  ·  " + Tx.p(R.plurals.trophies_games, data.games, data.games)
            val whole = listOf(count + games + from, count + from, count).firstOrNull(::fits)
            if (whole != null) Text(whole, color = Palette.Muted, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("trophies-count"))
        }
    }
}

private val REACH_ROOM = 72.dp
private val SMALL = 52.dp
private val GAP = 9.dp

@Composable
private fun CabinetPage(single: Boolean) {
    val data = TrophyFeats.cabinet
    val zone = TrophiesUi.zone
    val at = TrophiesUi.shelfAt
    val side = if (single) 16.dp else 28.dp
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = side, end = side, top = if (single) 16.dp else 20.dp, bottom = if (single) 0.dp else 16.dp).dragSteps()) {
        val narrow = maxWidth < 440.dp
        // Room for the picked trophy to stand large beside its shelf: on one screen the list has it.
        val wide = maxWidth >= 620.dp
        val reach = TrophiesUi.reach.take(if (maxWidth < 560.dp) 2 else TrophiesUi.REACH)
        val reachRoom = REACH_ROOM * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
        val top = 28.dp + 10.dp + if (data.reach.isEmpty()) 0.dp else reachRoom + GAP
        // Room for the tall shelf first, then as many small ones as stand whole.
        val tall = if (wide) 184.dp else if (narrow) 148.dp else 160.dp
        val others = ((maxHeight - top - tall) / (SMALL + GAP)).toInt().coerceIn(0, data.shelves.size - 1)
        // One before the one in view while there is one, the rest after it; at the end the other way round.
        fun firstOf(at: Int) = (at - 1).coerceAtMost(data.shelves.size - 1 - others).coerceAtLeast(0).let { if (others == 0) at else it }
        val first = firstOf(at)
        // A press only moves what stands ready into its place, so all of the cabinet changes in one frame that has little to
        // do. What the next press needs is filled after it, one shelf a frame: the small one that comes into view next
        // ([small]), then the tall ones of the games on either side ([tallAt]).
        var small by remember { mutableIntStateOf(at) }
        var tallAt by remember { mutableIntStateOf(NONE) }
        var way by remember { mutableIntStateOf(1) }
        LaunchedEffect(at, data) {
            val on = if (at < small) -1 else 1
            repeat(4) { withFrameNanos { } } // After the list, which has the third.
            small = at
            repeat(2) { withFrameNanos { } }
            // The way the highlight goes first, the other one a frame later.
            way = on; tallAt = at
            withFrameNanos { }; withFrameNanos { }
            way = 0
            Badges.want(nearest(at, data.shelves.size, AHEAD).flatMap { i -> data.shelves[i].let { n -> n.first(TrophiesUi.cursor(n)) } }.filter { !TrophyText.secret(it) }.map { it.badge })
        }
        val last = data.shelves.size - 1
        val spare = maxHeight - top - (SMALL + GAP) * others - tall
        // A shelf with no other beside it (the first day: Tandem's own) has the height for more of its trophies.
        val grown = tall + spare.coerceIn(0.dp, if (data.shelves.size == 1) 150.dp else if (wide) 60.dp else 28.dp)
        Column(Modifier.fillMaxSize()) {
            TrophyHead(data, Modifier.height(28.dp))
            Spacer(Modifier.height(10.dp))
            if (data.reach.isNotEmpty()) { Reach(reach, zone == Zone.Reach, Modifier.height(reachRoom)); Spacer(Modifier.height(GAP)) }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val step = SMALL + GAP
                val shown = first..(first + others).coerceAtMost(last)
                val full = this@BoxWithConstraints.maxWidth
                // Each shelf has a place it is drawn by, and a place whose game went out of view is filled again with the
                // one that comes next: nothing is built or taken down at a press.
                val places = others + 3
                val from = firstOf(small) - 1
                for (n in 0 until places) key(n) {
                    val i = shown.firstOrNull { it % places == n } ?: (from until from + places).first { it.mod(places) == n }
                    val s = data.shelves.getOrNull(i)
                    // One that is in view when the page opens has its cover fade in; those filled later have it by then.
                    val still = remember { booleanArrayOf(i !in shown || i == at) }
                    SideEffect { still[0] = true }
                    if (s != null) SmallShelf(s, full, narrow, still[0], Modifier.placedAt(if (i in shown && i != at) step * (i - first) + (if (i > at) grown - SMALL else 0.dp) else null).height(SMALL))
                }
                // The tall one, and those of the games on either side.
                for (n in 0..2) key(n) {
                    val held = remember { intArrayOf(NONE) }
                    val i = if (at % 3 == n) at else {
                        val next = (tallAt - 1..tallAt + 1).first { it.mod(3) == n }
                        if (way != 0 && next == tallAt - way) held[0] else next
                    }
                    SideEffect { held[0] = i }
                    val s = data.shelves.getOrNull(i)
                    val here = i == at
                    if (s != null) TallShelf(s, i, data.shelves.size, zone != Zone.Reach, here, narrow, wide, full, grown, Modifier.placedAt(if (here) step * (at - first) else null).then(if (here) Modifier else Modifier.clearAndSetSemantics { }).height(grown))
                }
            }
        }
    }
}

/** No shelf: far enough before the first that its neighbors are none either. */
private const val NONE = -10

/** How many shelves on either side of the one in view have their pictures ready. */
private const val AHEAD = 3

/** The shelves around [at], the closest first. */
internal fun nearest(at: Int, of: Int, far: Int): List<Int> = (1..far).flatMap { listOf(at + it, at - it) }.filter { it in 0 until of }

/** The ones the shelf shows first when it comes into view, on it and in its list. */
private fun TrophyShelf.first(at: Int): List<Feat> = feats.subList((at - 14).coerceAtLeast(0), (at + 14).coerceAtMost(feats.size)) + tab(ShelfTab.Closest).take(6)

/** Stands [y] down from the top; laid out and not there with none. */
internal fun Modifier.placedAt(y: Dp?): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0))
    layout(p.width, p.height) { if (y != null) p.place(0, y.roundToPx()) }
}

private fun coverWidth(room: Dp, narrow: Boolean): Dp = if (narrow) 104.dp else (room * 0.25f).coerceAtMost(210.dp)

/** A finger along the cabinet: down it from shelf to shelf, across it along the trophies. */
@Composable
private fun Modifier.dragSteps(): Modifier {
    val rtl = isRtl
    return pointerInput(rtl) {
        var x = 0f
        var y = 0f
        var across: Boolean? = null
        detectDragGestures(onDragStart = { x = 0f; y = 0f; across = null }) { change, by ->
            change.consume()
            x += by.x; y += by.y
            val way = across ?: (kotlin.math.abs(x) > kotlin.math.abs(y)).also { across = it }
            val step = (if (way) 34.dp else 56.dp).toPx()
            if (way) while (kotlin.math.abs(x) >= step) { val d = if (x > 0) 1 else -1; x -= d * step; TrophiesUi.step(if (rtl) d else -d) }
            else while (kotlin.math.abs(y) >= step) { val d = if (y > 0) 1 else -1; y -= d * step; TrophiesUi.shelfStep(-d) }
        }
    }
}

@Composable
private fun Reach(list: List<Feat>, on: Boolean, modifier: Modifier) {
    val at = TrophiesUi.reachAt.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    Column(modifier.fillMaxWidth().testTag("trophies-reach"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Tx.s(R.string.trophies_near), color = Palette.Text.copy(alpha = 0.86f), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            list.forEachIndexed { i, f -> ReachCard(f, on && i == at, Modifier.weight(1f).fillMaxHeight()) { TrophiesUi.pickReach(i) } }
            // Few of them stay card-sized, and the rest of the row stays free.
            repeat((if (list.size < 2) 2 - list.size else 0)) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ReachCard(f: Feat, here: Boolean, modifier: Modifier, tap: () -> Unit) {
    val shape = rounded((Themes.live.corner * 0.7f).dp)
    val ring = chosenInk
    Row(
        modifier.clip(shape).background(if (here) Palette.CardHigh else Palette.Card).border(2.dp, if (here) ring else Color.Transparent, shape).plainTap(tap).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Medal(f, 38.dp, 3.dp)
        Column(Modifier.weight(1f)) {
            FitText(TrophyText.title(f), LocalTextStyle.current.forNames().copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.74f)
            FitText(TrophyText.near(f), LocalTextStyle.current.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold), color = Palette.textOn(Palette.Butter), minScale = 0.7f)
        }
    }
}

/** A tap without a ripple: what is tapped answers by coming to the front. */
@Composable
internal fun Modifier.plainTap(tap: () -> Unit): Modifier = clickable(remember { MutableInteractionSource() }, indication = null, onClick = tap)

/** The board the trophies stand on: lit along its front edge by [light], darker below it, with its shadow under it. */
@Composable
internal fun Modifier.board(light: Color, thick: Dp, strong: Boolean): Modifier {
    val card = Palette.CardHigh
    // On paper a black shadow looks like dirt: there it is thin and in the brown of the words.
    val ink = Palette.Text
    val pale = ink.luminance() < 0.5f
    return drawWithCache {
        val h = thick.toPx()
        val y = size.height - h
        val r = CornerRadius(h * 0.34f)
        val wood = lerp(card, light, if (strong) 0.5f else 0.24f)
        val face = Brush.verticalGradient(listOf(wood, if (pale) lerp(wood, ink, 0.24f) else lerp(wood, Color.Black, 0.42f)), y, y + h)
        val under = (if (pale) 5.dp else 8.dp).toPx()
        val shade = if (pale) ink.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.34f)
        val shadow = Brush.verticalGradient(listOf(shade, shade.copy(alpha = 0f)), size.height, size.height + under)
        val edge = lerp(wood, Color.White, if (strong) 0.62f else 0.3f)
        onDrawBehind {
            drawRect(shadow, Offset(h, size.height), Size(size.width - h * 2, under))
            drawRoundRect(face, Offset(0f, y), Size(size.width, h), r)
            drawRoundRect(edge, Offset(0f, y), Size(size.width, 1.2f.dp.toPx()), r)
        }
    }
}

/** The game's cover, or for Tandem's own the cup on its color. */
@Composable
internal fun ShelfCover(s: TrophyShelf, width: Dp, modifier: Modifier, still: Boolean = false) {
    val g = remember(s.game, Libraries.all) { s.game?.let { k -> Libraries.games.firstOrNull { it.key == k } } }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (g != null) GameCover(g, width, fill = true, still = still)
        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ShelfLight.own, lerp(ShelfLight.own, Color(0xFF3A1A08), 0.62f)))), contentAlignment = Alignment.Center) {
            TIconGlyph(TIcon.Trophy, Color(0xFFFFE08A), Modifier.size(width * 0.5f), cut = Color(0xFF7A4412))
        }
    }
}

/** "12 of 30 · RetroAchievements"; a finished game says so. */
@Composable
internal fun ShelfLine(s: TrophyShelf, size: Int, modifier: Modifier = Modifier, source: Boolean = true, ground: Color = Palette.Card) {
    // Whose trophies they are stands beside the count where it fits whole, and nowhere cut.
    androidx.compose.ui.layout.Layout({
        Text(if (s.done) Tx.s(R.string.trophies_all_earned) else TrophyText.count(s), color = Contrast.readable(Palette.Butter, ground, Palette.Text), fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        if (source && s.from != FeatFrom.Tandem) Text(TrophyText.source(s.from), color = Contrast.readable(Palette.Muted, ground, Palette.Text), fontSize = (size - 1).sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }, modifier) { m, c ->
        val gap = 8.dp.roundToPx()
        val count = m[0].measure(c.copy(minWidth = 0, minHeight = 0))
        val from = m.getOrNull(1)?.takeIf { it.maxIntrinsicWidth(c.maxHeight) <= c.maxWidth - count.width - gap }?.measure(c.copy(minWidth = 0, minHeight = 0))
        val high = maxOf(count.height, from?.height ?: 0)
        layout((count.width + if (from != null) gap + from.width else 0).coerceIn(c.minWidth, c.maxWidth), high.coerceIn(c.minHeight, c.maxHeight)) {
            count.placeRelative(0, (high - count.height) / 2)
            from?.placeRelative(count.width + gap, (high - from.height) / 2)
        }
    }
}

/**
 * The game in view: its cover running into the shelf, its name, its trophies in two rows on the board, and where there
 * is room ([wide]) the picked one by itself, large under the light.
 */
@Composable
private fun TallShelf(s: TrophyShelf, index: Int, of: Int, lit: Boolean, here: Boolean, narrow: Boolean, wide: Boolean, full: Dp, high: Dp, modifier: Modifier) {
    val corner = Themes.live.corner.dp
    val shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomStart = 3.dp, bottomEnd = 3.dp)
    val warm = ShelfLight.gold
    val tint = ShelfLight.of(s)
    val wallTop = lerp(Palette.CardHigh, tint, if (lit) 0.26f else 0.16f)
    val low = lerp(Palette.Card, tint, if (lit) 0.14f else 0.07f)
    val rtl = isRtl
    val big = 210.dp
    Box(modifier.fillMaxWidth().board(warm, BOARD, true).padding(bottom = BOARD)) {
        Box(
            Modifier.fillMaxSize().clip(shape).drawWithCache {
                val wall = Brush.verticalGradient(listOf(wallTop, low))
                // The lamp hangs over the picked one where that stands large, else over the middle of the trophies.
                val x = if (wide) size.width - big.toPx() / 2 else size.width * 0.66f
                val beam = Brush.radialGradient(0f to warm.copy(alpha = if (lit) 0.62f else 0.34f), 0.45f to warm.copy(alpha = 0.17f), 1f to warm.copy(alpha = 0f), center = Offset(if (rtl) size.width - x else x, -size.height * 0.1f), radius = size.height * 1.35f)
                onDrawBehind { drawRect(wall); drawRect(beam) }
            }.testTag("trophies-shelf"),
        ) {
            val cover = coverWidth(full, narrow)
            ShelfCover(s, cover, Modifier.width(cover).fillMaxHeight().fadeMaskHorizontal(*(if (rtl) arrayOf(0f to 0f, 0.35f to 1f, 1f to 1f) else arrayOf(0f to 1f, 0.65f to 1f, 1f to 0f))))
            val start = cover + 12.dp
            val end = if (wide) big else 14.dp
            val room = full - start - end
            val words = (if (narrow) 42.dp else 50.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f)
            // Two rows in the height that is left, or more where a shelf stands alone; as many across as go in whole.
            val free = high - BOARD - 12.dp - words - 6.dp - 4.dp
            // A handful stands in one row, and larger for it.
            val few = minOf(room / s.total.coerceAtLeast(1), free, 78.dp)
            val rows = if (few >= 54.dp) 1 else if (of == 1) (free / 50.dp).toInt().coerceIn(2, 4) else 2
            val cell = if (rows == 1) few else (free / rows).coerceIn(30.dp, 50.dp)
            val cols = (room / cell).toInt().coerceAtLeast(3)
            if (here) SideEffect { TrophiesUi.across = if (of == 1) cols else 0 }
            val at = TrophiesUi.cursor(s)
            val part = remember(s, at, cols, rows) { Cabinet.part(s.total, at, cols * rows) }
            Column(Modifier.fillMaxHeight().padding(start = start, top = 12.dp, end = end, bottom = 4.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth().height(words), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        FitText(s.title, LocalTextStyle.current.forNames().copy(fontSize = if (narrow) 17.sp else 21.sp, lineHeight = if (narrow) 23.sp else 28.sp, fontWeight = FontWeight.Black), Modifier.testTag("trophies-game"), color = Palette.Text, minScale = 0.7f)
                        ShelfLine(s, if (narrow) 13 else 14, source = !narrow || LocalDensity.current.fontScale <= 1.15f, ground = wallTop)
                    }
                    // Which shelf of how many: the cabinet goes on past what stands here.
                    if (of > 1) Text(Tx.s(R.string.bar_trophies_count, index + 1, of), color = Contrast.readable(Palette.Muted, wallTop, Palette.Text), fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
                }
                MedalStrip(s.feats, part, cols, cell, cell * 0.78f, if (lit) at else -1, Modifier.semantics { contentDescription = TrophyText.count(s) }.testTag("trophies-strip")) { TrophiesUi.pickOn(s, it) }
            }
            if (wide) ((if (here) TrophiesUi.feat else null) ?: s.feats.getOrNull(at))?.let { Picked(it, s, wallTop, high - BOARD - 20.dp, of == 1, Modifier.align(Alignment.CenterEnd).testTag("trophies-picked").width(big).fillMaxHeight().padding(horizontal = 14.dp, vertical = 10.dp)) }
        }
    }
}

/** How thick the board of the game in view is. */
private val BOARD = 8.dp

/** The picked trophy by itself: its picture large in its frame, its name, and what is known of it in a few words. */
@Composable
private fun Picked(f: Feat, s: TrophyShelf, ground: Color, room: Dp, alone: Boolean, modifier: Modifier) {
    val gold = Contrast.readable(Palette.Butter, ground, Palette.Text)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // What the two lines under it (21 and 16 sp) and the gap leave of [room].
        val left = room - 6.dp - with(LocalDensity.current) { 37.sp.toDp() }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Medal(f, minOf(left - 8.dp, if (alone) 160.dp else 124.dp), 1.dp) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(TrophyText.title(f), color = Palette.Text, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = LocalTextStyle.current.forNames(), modifier = Modifier.testTag("trophies-picked-title"))
            // One of another game, from the row within reach: whose it is.
            val line = if (f.game != s.game || f.from != s.from) f.gameTitle else if (f.earned && f.earnedAt > 0) Tx.s(R.string.trophies_earned_on, TrophyText.right(f)) else TrophyText.right(f)
            Text(line, color = gold, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A game before or after the one in view: a small cover, its count, and one row. */
@Composable
private fun SmallShelf(s: TrophyShelf, full: Dp, narrow: Boolean, still: Boolean, modifier: Modifier) {
    val cell = 28.dp
    val warm = ShelfLight.gold
    ShelfLight.of(s) // Known before it is the one in view.
    Box(modifier.fillMaxWidth().board(warm, 5.dp, false).plainTap { TrophiesUi.pickShelf(s) }.padding(bottom = 8.dp)) {
        val names = if (narrow) 112.dp else (full * 0.27f).coerceIn(120.dp, 220.dp)
        val room = full - 80.dp - names - 12.dp
        val cols = (room / cell).toInt().coerceAtLeast(3)
        val at = TrophiesUi.cursor(s)
        val part = remember(s, at, cols) { Cabinet.part(s.total, at, cols) }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            ShelfCover(s, 70.dp, Modifier.size(70.dp, 44.dp).clip(rounded((Themes.live.corner * 0.45f).dp)), still)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.width(names)) {
                FitText(s.title, LocalTextStyle.current.forNames().copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("trophies-other"), color = Palette.Text, minScale = 0.8f)
                ShelfLine(s, 12, source = !narrow)
            }
            Spacer(Modifier.width(12.dp))
            // A tap on the shelf brings it to the front, wherever on it; its own trophies are picked there.
            MedalStrip(s.feats, part, cols, cell, 23.dp, -1) { TrophiesUi.pickShelf(s) }
        }
    }
}

/** Nothing to stand anywhere: what goes here and how, with the shelves still empty. The accounts are on the list's side. */
@Composable
private fun NoShelves(single: Boolean) {
    val any = io.github.zahakj.tandem.RetroAchievements.enabled || io.github.zahakj.tandem.SteamAchievements.enabled
    val (title, words) = when {
        TrophyLookUp.running || io.github.zahakj.tandem.SteamAchievements.refreshing -> R.string.trophies_looking to null
        any -> R.string.trophies_empty to R.string.trophies_empty_how
        else -> R.string.trophies_sign_in to R.string.trophies_sign_in_how
    }
    Box(Modifier.fillMaxSize().padding(horizontal = if (single) 16.dp else 28.dp, vertical = if (single) 16.dp else 20.dp)) {
        TrophyHead(CabinetData.None)
        Column(Modifier.fillMaxSize().padding(top = 44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            SampleMedals(if (single) 5 else 7, Modifier.fillMaxWidth().height(if (single) 104.dp else 150.dp).board(ShelfLight.gold, BOARD, true).padding(bottom = BOARD + 2.dp))
            Spacer(Modifier.height(if (single) 24.dp else 34.dp))
            Text(Tx.s(title), color = Palette.Text, fontSize = if (single) 22.sp else 30.sp, lineHeight = if (single) 28.sp else 38.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.testTag("trophies-none"))
            if (words != null) Text(Tx.s(words), color = Palette.Text.copy(alpha = 0.86f), fontSize = if (single) 14.sp else 18.sp, lineHeight = if (single) 19.sp else 25.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.padding(top = 6.dp).widthIn(max = 520.dp))
        }
    }
}

private val samples = listOf(
    TrophyTier.Bronze to "week", TrophyTier.Silver to "regular", TrophyTier.Bronze to "devoted", TrophyTier.Gold to "master",
    TrophyTier.Silver to "completionist", TrophyTier.Bronze to "travelled", TrophyTier.Silver to "marathon",
)

/** What will stand here: [count] trophies of nobody's on a shelf, the middle one the largest and in the most light. */
@Composable
internal fun SampleMedals(count: Int, modifier: Modifier) {
    val look = medalLook
    val warm = ShelfLight.gold
    androidx.compose.foundation.Canvas(modifier) {
        val mid = count / 2
        val cell = minOf(size.width / count, size.height * 1.02f)
        val lamp = Brush.radialGradient(listOf(warm.copy(alpha = 0.5f), warm.copy(alpha = 0.14f), warm.copy(alpha = 0f)), Offset(size.width / 2, size.height * 0.5f), size.width * 0.42f)
        drawRect(lamp, Offset(0f, -size.height), Size(size.width, size.height * 2))
        for (i in 0 until count) {
            val far = kotlin.math.abs(i - mid)
            val s = cell * (0.82f - far * 0.13f)
            val (tier, symbol) = samples[(i - mid + samples.size / 2)]
            sampleMedal(tier, symbol, look, Offset(size.width / 2 + (i - mid) * cell - s / 2, size.height - s), s)
        }
    }
}
