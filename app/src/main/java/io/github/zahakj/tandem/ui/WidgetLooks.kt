package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import kotlin.math.min
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.WidgetSize

/*
 * The other styles of the widgets (WidgetStyles.kt): one set of pieces shared by all of them, so a battery's big number
 * and today's play time are the same number, and a game's picture is the same picture wherever it stands.
 */

// ---------------------------------------------------------------- how full something is

/** One thing that is so and so full: [big] is its value, [label] what it is, [line] what is said about it. */
internal class FullOf(val share: Float, val color: Color, val big: String, val label: String, val line: String)

internal val GaugeStyles = listOf(
    WidgetStyle("ring", R.string.widgets_style_ring, words = true, tint = false),
    WidgetStyle("bar", R.string.widgets_style_bar, words = true),
    WidgetStyle("number", R.string.widgets_style_number, words = true),
    WidgetStyle("level", R.string.widgets_style_level, words = true),
)

/** The storage's rings say which is which, and have lists of their own: their words stay. */
internal val StorageStyles = listOf(WidgetStyle("ring", R.string.widgets_style_ring, tint = false)) + GaugeStyles.drop(1)

/** [gauges] (two at most, the second where the tile is long) as bars, numbers or a tile that fills up. */
@Composable
internal fun GaugeLook(s: WidgetScope, m: Modifier, gauges: List<FullOf>, onClick: (Int) -> Unit) {
    WidgetCard(s, m, onClick = onClick) { _, _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth; val h = maxHeight
            val two = gauges.size > 1 && max(w, h) > min(w, h) * 1.5f
            val part = @Composable { g: FullOf, gw: Dp, gh: Dp ->
                val own = if (WidgetStyles.color(s.widget) != null) s.tint() else s.tint(g.color)
                when (s.style) {
                    "level" -> Level(g, own, s.worded, two, gw, gh)
                    "number" -> NumberPart(g.big, g.line, own, s.quiet(), s.worded, gw, gh)
                    else -> BarPart(g, own, s.quiet(), s.worded, gw, gh)
                }
            }
            when {
                !two -> gauges.firstOrNull()?.let { part(it, w, h) }
                w > h -> Row { for (g in gauges.take(2)) part(g, w / 2, h) }
                else -> Column { for (g in gauges.take(2)) part(g, w, h / 2) }
            }
        }
    }
}

/** A large value with one quiet line under it. */
@Composable
internal fun NumberPart(big: String, line: String, color: Color, quiet: Color, worded: Boolean, w: Dp, h: Dp) {
    val pad = (min(w, h) * 0.1f).coerceIn(5.dp, 14.dp)
    val iw = w - pad * 2; val ih = h - pad * 2
    val lh = if (worded && ih >= 34.dp) (ih * 0.24f).coerceIn(12.dp, 20.dp) else 0.dp
    // Large digits need more air under them than small ones: a share of the tile.
    val air = if (lh > 0.dp) (min(w, h) * 0.07f).coerceIn(3.dp, 10.dp) else 0.dp
    Column(Modifier.size(w, h).padding(pad), Arrangement.Center, Alignment.CenterHorizontally) {
        BigLine(big, iw, (ih - lh - air) * 0.92f, color, FontWeight.Black, Modifier.width(iw), most = 120.dp, hug = true)
        if (lh > 0.dp) Spacer(Modifier.height(air))
        if (lh > 0.dp) BigLine(line, iw, lh * 0.8f, quiet, FontWeight.Bold, Modifier.size(iw, lh))
    }
}

/** A thick bar with its value over it, or upright beside nothing else in a narrow tile. */
@Composable
private fun BarPart(g: FullOf, color: Color, quiet: Color, worded: Boolean, w: Dp, h: Dp) {
    val pad = (min(w, h) * 0.12f).coerceIn(6.dp, 16.dp)
    val iw = w - pad * 2; val ih = h - pad * 2
    val upright = h > w * 1.25f
    val rest = Palette.Text.copy(alpha = 0.16f)
    val bar = @Composable { m: Modifier ->
        Canvas(if (upright) m else m.mirroredInRtl()) {
            val r = CornerRadius(size.minDimension * 0.32f)
            drawRoundRect(rest, cornerRadius = r)
            val share = g.share.coerceIn(0f, 1f)
            if (share > 0f) if (upright) { val f = (size.height * share).coerceAtLeast(size.width * 0.64f); drawRoundRect(color, Offset(0f, size.height - f), Size(size.width, f), r) }
            else drawRoundRect(color, size = Size((size.width * share).coerceAtLeast(size.height * 0.64f), size.height), cornerRadius = r)
        }
    }
    val value = if (worded) (ih * (if (upright) 0.17f else 0.36f)).coerceIn(14.dp, 40.dp) else 0.dp
    val line = if (worded && ih >= 62.dp) (ih * 0.18f).coerceIn(12.dp, 20.dp) else 0.dp
    Column(Modifier.size(w, h).padding(pad), Arrangement.Center, if (upright) Alignment.CenterHorizontally else Alignment.Start) {
        val at = if (upright) Alignment.Center else Alignment.CenterStart
        if (value > 0.dp) BigLine(g.big, iw, value * 0.86f, Palette.Text, FontWeight.Black, Modifier.size(iw, value), alignment = at)
        if (value > 0.dp) Spacer(Modifier.height(pad * 0.4f))
        val room = ih - value - line - if (value > 0.dp) pad * 0.9f else 0.dp
        bar(if (upright) Modifier.size(min(iw * 0.6f, 44.dp), room) else Modifier.size(iw, min(room, if (worded) 34.dp else 56.dp)))
        if (line > 0.dp) { Spacer(Modifier.height(pad * 0.5f)); BigLine(g.line, iw, line * 0.8f, quiet, FontWeight.Bold, Modifier.size(iw, line), alignment = at) }
    }
}

/** The tile itself filled up from its foot. */
@Composable
private fun Level(g: FullOf, color: Color, worded: Boolean, parted: Boolean, w: Dp, h: Dp) {
    // One fills the tile from edge to edge; two stand in it side by side.
    Box(Modifier.size(w, h).padding(if (parted) 4.dp else 0.dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape((min(w, h) * 0.16f).coerceIn(8.dp, 22.dp))
        Canvas(if (parted) Modifier.fillMaxSize().clip(shape).background(Palette.Text.copy(alpha = 0.07f)) else Modifier.fillMaxSize()) {
            val top = size.height * (1f - g.share.coerceIn(0f, 1f))
            drawRect(color.copy(alpha = 0.34f), Offset(0f, top), Size(size.width, size.height - top))
        }
        val iw = w - 20.dp; val ih = h - 20.dp
        val lh = if (worded && ih >= 44.dp) (ih * 0.2f).coerceIn(12.dp, 20.dp) else 0.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val bh = min((ih - lh) * 0.7f, 64.dp)
            BigLine(g.big, iw, bh, Palette.Text, FontWeight.Black, Modifier.width(iw), hug = true)
            if (lh > 0.dp) BigLine(g.line, iw, lh * 0.8f, Palette.Text, FontWeight.Bold, Modifier.size(iw, lh))
        }
    }
}

// ---------------------------------------------------------------- games

internal val StripStyles = listOf(
    WidgetStyle("strip", R.string.widgets_style_strip, words = true, tint = false),
    WidgetStyle("picture", R.string.widgets_style_picture, words = true, tint = false),
    WidgetStyle("covers", R.string.widgets_style_cover, tint = false),
    WidgetStyle("lines", R.string.widgets_style_lines),
)

internal val GameStyles = listOf(
    WidgetStyle("tile", R.string.widgets_style_strip, tint = false),
    WidgetStyle("picture", R.string.widgets_style_picture, words = true, tint = false),
    WidgetStyle("covers", R.string.widgets_style_cover, tint = false, sizes = listOf(WidgetSize.Small, WidgetSize.Tall)),
    WidgetStyle("lines", R.string.widgets_style_lines),
)

/** A game (or a note of the list) as these styles show it. */
internal class LookGame(val game: Game?, val title: String, val sub: String?)

/**
 * [games] in the widget's style: one as a wide picture, covers standing side by side, or plain lines. Left and right
 * (up and down in lines) go through them; A runs [onGame]. [corner] is one more stop after them, at the top end.
 */
@Composable
internal fun GamesLook(s: WidgetScope, m: Modifier, games: List<LookGame>, empty: String, onEmpty: () -> Unit, corner: (@Composable BoxScope.(Boolean, Dp) -> Unit)? = null, onCorner: () -> Unit = {}, onGame: (Int) -> Unit) {
    BoxWithConstraints(m) {
        val w = maxWidth; val h = maxHeight
        val pad = (min(w, h) * 0.08f).coerceIn(5.dp, 12.dp)
        val iw = w - pad * 2; val ih = h - pad * 2
        val gap = pad * 0.8f
        // Covers as tall as the tile, one at least; a tall tile stands them one over the other.
        val deep = if (h > w * 1.6f || (h > w * 0.8f && ih >= 150.dp && games.size >= 4)) 2 else 1
        val coverH = min((ih - gap * (deep - 1)) / deep, iw / 0.72f)
        val across = ((iw + gap) / (coverH * 0.72f + gap)).toInt().coerceAtLeast(1)
        val row = (ih / (ih / 30.dp).toInt().coerceAtLeast(1)).coerceAtMost(44.dp)
        val room = when (s.style) {
            "picture" -> 6
            "covers" -> across * deep
            else -> if (games.size == 1 || w < 70.dp) 1 else (ih / row).toInt().coerceAtLeast(1)
        }
        val shown = games.take(room)
        // Its smallest tile has room for the game alone, and on a whole cover it would lie over the title and the heart:
        // there only where it has room beside or above it. The widget's own menu picks another as well.
        val clear = s.style != "covers" || (w - coverH * 0.72f) / 2 >= 33.dp || (h - coverH) / 2 >= 33.dp
        val cornered = corner != null && shown.isNotEmpty() && w >= 70.dp && h >= 70.dp && clear
        val stops = shown.size + if (cornered) 1 else 0
        WidgetCard(s, Modifier.fillMaxSize(), cursorCount = stops, vertical = s.style == "lines", onClick = { i ->
            when { shown.isEmpty() -> onEmpty(); i < shown.size -> onGame(i); else -> onCorner() }
        }) { focused, cursor ->
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { ShrinkText(empty, MaterialTheme.typography.titleSmall, maxLines = 3, minScale = 0.7f, textAlign = TextAlign.Center) }
                return@WidgetCard
            }
            when (s.style) {
                "picture" -> GamePicture(shown[if (focused) cursor.coerceIn(0, shown.lastIndex) else 0], s.worded, pad, w, h)
                "covers" -> Column(Modifier.fillMaxSize().padding(pad), Arrangement.spacedBy(gap, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    shown.chunked(across).forEachIndexed { r, line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            line.forEachIndexed { c, g ->
                                val shape = RoundedCornerShape((coverH * 0.09f).coerceIn(5.dp, 12.dp))
                                val i = r * across + c
                                Box(Modifier.size(coverH * 0.72f, coverH).picked(focused && cursor == i && stops > 1, Palette.Butter, shape).clip(shape).widgetTap(s) { onGame(i) }) { GameCoverOrNote(g) }
                            }
                        }
                    }
                }
                else -> if (shown.size == 1) OneLine(shown[0], s.tint(), iw, ih, pad) else Column(Modifier.fillMaxSize().padding(pad), Arrangement.Center) {
                    shown.forEachIndexed { i, g ->
                        val on = focused && cursor == i && stops > 1
                        Row(Modifier.fillMaxWidth().height(row).clip(RoundedCornerShape(8.dp)).background(if (on) s.tint().copy(alpha = 0.24f) else Color.Transparent).widgetTap(s) { onGame(i) }.padding(horizontal = if (w < 110.dp) 3.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(g.title, Modifier.weight(1f), style = (if (w < 110.dp) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall).forNames(), color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (g.sub != null && iw >= 180.dp) Text(g.sub, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium, color = s.tint(), maxLines = 1)
                        }
                    }
                }
            }
            // On a cover that stands whole, clear of the title at its head.
            val down = if (s.style == "picture" && s.worded) standingCover(w, h)?.let { it - 40.dp } ?: 0.dp else 0.dp
            if (cornered) corner?.invoke(this, focused && cursor == shown.size, down)
        }
    }
}

@Composable
private fun GameCoverOrNote(g: LookGame) {
    if (g.game != null) GameArt(g.game, fill = true)
    else Box(Modifier.fillMaxSize().background(Palette.CardHigh).padding(6.dp), contentAlignment = Alignment.Center) {
        ShrinkText(g.title, MaterialTheme.typography.titleSmall, maxLines = 4, minScale = 0.6f, textAlign = TextAlign.Center)
    }
}

/** How high a whole cover stands in a tile much taller than one; null where it fills the tile. Cut to such a tile, its title would lose both ends. */
internal fun standingCover(w: Dp, h: Dp): Dp? = (w / 0.72f).takeIf { h > it * 1.15f }

/** A game's wide picture from edge to edge, its name on it. A game with none shows its cover. */
@Composable
private fun BoxScope.GamePicture(g: LookGame, worded: Boolean, pad: Dp, w: Dp, h: Dp) {
    val lib = g.game?.let { Libraries.of(it) }
    val wide = g.game?.takeUnless(NewWrap::hides)?.let { lib?.hero(it) ?: lib?.screenshot(it) }?.takeIf { w > h * 0.8f }
    val named = worded && g.game != null && w >= 64.dp && h >= 44.dp
    val cover = if (wide == null && g.game != null) standingCover(w, h) else null
    if (cover != null) Box(Modifier.align(if (named) Alignment.TopCenter else Alignment.Center).fillMaxWidth().height(cover).then(if (named) Modifier.fadeMask(0f to 1f, 0.8f to 1f, 1f to 0f) else Modifier)) { GameCoverOrNote(g) }
    else Box(Modifier.fillMaxSize().then(if (named) Modifier.fadeMask(0f to 1f, 0.45f to 1f, 1f to 0.3f) else Modifier)) {
        if (wide != null) AsyncImage(Images.fresh(wide), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else GameCoverOrNote(g)
    }
    if (named) ShrinkText(g.title, (if (h >= 130.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall).forNames().onArtInk(), Modifier.align(Alignment.BottomStart).padding(pad), maxLines = 2, minScale = 0.7f)
}

/** One game in words alone. */
@Composable
private fun OneLine(g: LookGame, tint: Color, w: Dp, h: Dp, pad: Dp) {
    Column(Modifier.fillMaxSize().padding(pad), Arrangement.Center) {
        if (g.sub != null && h >= 44.dp) Text(g.sub, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        ShrinkText(g.title, (if (w >= 200.dp && h >= 70.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).forNames(), maxLines = if (h >= 90.dp) 3 else 2, minScale = 0.6f)
    }
}

// ---------------------------------------------------------------- play time

internal val StatsStyles = listOf(
    WidgetStyle("numbers", R.string.widgets_style_strip, tint = false),
    WidgetStyle("number", R.string.widgets_style_number, words = true),
    WidgetStyle("bars", R.string.widgets_style_bars, words = true, tint = false),
    WidgetStyle("days", R.string.widgets_style_days, words = true),
)

@Composable
internal fun StatsLook(s: WidgetScope, m: Modifier) {
    val st = rememberMiniStats()
    WidgetCard(s, m, onClick = { JournalUi.show() }) { _, _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth; val h = maxHeight
            val pad = (min(w, h) * 0.1f).coerceIn(6.dp, 14.dp)
            when (s.style) {
                "number" -> NumberPart(shortPlay(st.today), Tx.s(R.string.widgets_stats_today), s.tint(), s.quiet(), s.worded, w, h)
                "bars" -> WeekBars(st.days, Modifier.fillMaxSize().padding(pad), labels = s.worded && w >= 84.dp * LocalDensity.current.fontScale && h >= 64.dp)
                else -> {
                    val line = if (s.worded && h >= 50.dp) ((h - pad * 2) * 0.3f).coerceIn(14.dp, 30.dp) else 0.dp
                    val tint = s.tint()
                    val rest = Palette.Text.copy(alpha = 0.16f)
                    val ink = Palette.Text
                    Column(Modifier.fillMaxSize().padding(pad), Arrangement.Center, Alignment.CenterHorizontally) {
                        val iw = w - pad * 2; val ih = h - pad * 2 - line
                        // Seven in a row, or two lines of them in a narrow tile; today has the rim.
                        val rows = if (min(iw / 4, ih / 2) > iw / 7 * 1.3f) 2 else 1
                        Canvas(Modifier.size(iw, min(ih, iw / (if (rows == 2) 2f else 5f))).mirroredInRtl()) {
                            val per = if (rows == 2) 4 else 7
                            val cell = min(size.width / per, size.height / rows)
                            val x0 = (size.width - cell * per) / 2
                            val y0 = (size.height - cell * rows) / 2
                            st.days.forEachIndexed { i, v ->
                                val row = i / per
                                val inset = if (rows == 2 && row == 1) cell / 2 else 0f
                                val at = Offset(x0 + inset + cell * (i % per + 0.5f), y0 + cell * (row + 0.5f))
                                drawCircle(if (v > 0) tint else rest, cell * 0.36f, at)
                                if (i == 6) drawCircle(ink, cell * 0.44f, at, style = Stroke((cell * 0.05f).coerceAtLeast(1.dp.toPx())))
                            }
                        }
                        if (line > 0.dp) BigLine(if (st.streak == 0) Tx.s(R.string.widgets_stats_no_streak) else Tx.p(R.plurals.widgets_stats_streak, st.streak), iw, line * 0.66f, ink, FontWeight.Bold, Modifier.size(iw, line), alignment = Alignment.BottomCenter)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- achievements

internal val BadgeStyles = listOf(
    WidgetStyle("list", R.string.widgets_style_strip, tint = false),
    WidgetStyle("badge", R.string.widgets_style_badge, words = true, tint = false),
    WidgetStyle("wall", R.string.widgets_style_wall, tint = false),
)

/** The newest badge large, or as many as the tile holds. [badges]: picture and name, newest first. */
@Composable
internal fun BadgeLook(s: WidgetScope, badges: List<Pair<Any?, String>>) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        val pad = (min(w, h) * 0.09f).coerceIn(5.dp, 12.dp)
        val iw = w - pad * 2; val ih = h - pad * 2
        if (s.style == "badge") {
            val (pic, name) = badges.first()
            val words = s.worded && ih >= 70.dp
            val side = min(iw, ih - if (words) 26.dp else 0.dp)
            Column(Modifier.fillMaxSize().padding(pad), Arrangement.Center, Alignment.CenterHorizontally) {
                AsyncImage(pic, null, Modifier.size(side).clip(RoundedCornerShape(side * 0.16f)))
                if (words) { Spacer(Modifier.height(4.dp)); ShrinkText(name, MaterialTheme.typography.titleSmall, maxLines = 1, minScale = 0.7f, textAlign = TextAlign.Center) }
            }
        } else {
            val gap = 6.dp
            val across = ((iw + gap) / (46.dp + gap)).toInt().coerceAtLeast(1)
            val cell = min((iw - gap * (across - 1)) / across, ih)
            val deep = ((ih + gap) / (cell + gap)).toInt().coerceAtLeast(1)
            Column(Modifier.fillMaxSize().padding(pad), Arrangement.spacedBy(gap, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                for (line in badges.take(across * deep).chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for ((pic, _) in line) AsyncImage(pic, null, Modifier.size(cell).clip(RoundedCornerShape(cell * 0.18f)))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Pip, apps, greeting, music

internal val PipStyles = listOf(
    WidgetStyle("bubble", R.string.widgets_style_strip, tint = false),
    WidgetStyle("large", R.string.widgets_style_large, tint = false),
    WidgetStyle("peek", R.string.widgets_style_peek, tint = false),
)

/** Pip as large as the tile, or looking over its lower edge. [pip] draws it at a size. */
@Composable
internal fun PipLook(s: WidgetScope, pip: @Composable (Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        if (s.style == "large") pip(min(maxWidth, maxHeight) * 0.88f)
        else {
            val tall = maxHeight
            val side = min(maxWidth * 0.94f, tall * 1.35f)
            Box(Modifier.align(Alignment.TopCenter).offset(y = tall - side * 0.66f).wrapContentSize(Alignment.TopCenter, unbounded = true).size(side)) { pip(side) }
        }
    }
}

internal val AppStyles = listOf(
    WidgetStyle("row", R.string.widgets_style_strip, tint = false),
    WidgetStyle("icons", R.string.widgets_style_icons, tint = false),
    WidgetStyle("names", R.string.widgets_style_lines, tint = false),
)

internal val GreetingStyles = listOf(
    WidgetStyle("clock", R.string.widgets_style_strip, tint = false),
    WidgetStyle("hello", R.string.widgets_style_hello),
    WidgetStyle("day", R.string.widgets_style_day),
)

internal val MusicStyles = listOf(
    WidgetStyle("player", R.string.widgets_style_strip, tint = false),
    WidgetStyle("cover", R.string.widgets_style_cover, tint = false, sizes = listOf(WidgetSize.Small, WidgetSize.Wide, WidgetSize.Tall)),
    WidgetStyle("line", R.string.widgets_style_lines),
)

/** Two lines of large words, straight on the picture: a greeting, or the day. */
@Composable
internal fun WordsLook(s: WidgetScope, m: Modifier, first: String, second: String?, onClick: (Int) -> Unit) {
    WidgetCard(s, m, surface = false, bare = true, onClick = onClick) { _, _ ->
        OnThePicture {
            BoxWithConstraints(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
                val h1 = min(maxHeight * (if (second != null) 0.56f else 0.8f), 84.dp)
                val h2 = h1 * 0.5f
                val wide = maxWidth
                // Two words in a narrow tile: one over the other, twice as large.
                val cut = first.indexOf(' ').takeIf { second == null && it > 0 && it < first.length - 3 && maxHeight > maxWidth * 1.2f }
                val parts = if (cut != null) listOf(first.substring(0, cut), first.substring(cut + 1)) else listOf(first)
                val longest = parts.maxByOrNull { it.length }.orEmpty()
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    for (p in parts) BigLine(p, wide, h1 * 0.86f / parts.size, s.tint(Palette.Text), FontWeight.Black, model = longest)
                    if (second != null) BigLine(second, wide * 0.72f, h2 * 0.8f, Palette.Text, FontWeight.Bold, model = if (second.length > first.length) second else first)
                }
            }
        }
    }
}
