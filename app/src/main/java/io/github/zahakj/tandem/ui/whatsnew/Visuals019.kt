package io.github.zahakj.tandem.ui.whatsnew

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Gift
import io.github.zahakj.tandem.ui.GiftMotion
import io.github.zahakj.tandem.ui.GiftParts
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Pip
import io.github.zahakj.tandem.ui.StandIn
import io.github.zahakj.tandem.ui.Themes
import io.github.zahakj.tandem.ui.formatPlayLong
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.mirroredInRtl
import io.github.zahakj.tandem.ui.showcaseStill
import io.github.zahakj.tandem.ui.toolLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The 0.19 deck's pictures, with made-up games. The presents are the real ones; the rest is drawn after its place. Each is on
 * a loop of its own; Reduce motion holds it on its most telling moment.
 */

private val Shell = Color(0xFF15131D)
private val OnArt = Color(0xFFF7F4FF)

private fun ease(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Which of [n] equal turns of the loop it is. */
@Composable
private fun turn(t: State<Float>, n: Int): Int {
    val at by remember(t, n) { derivedStateOf { (t.value * n).toInt().coerceIn(0, n - 1) } }
    return at
}

@Composable
private fun Label(text: String, color: Color, modifier: Modifier = Modifier, strong: Boolean = true, big: Boolean = false) = FitText(
    text, (if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium).copy(fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold), modifier, color = color, minScale = 0.55f,
)

/** What the slides are drawn from, read once off the main thread as the first of them opens, and let go with the last. */
private class Pictures019(val game: ImageBitmap?, val covers: List<ImageBitmap>)

private var read: Pictures019? = null
private var readers = 0

@Composable
private fun pictures(ctx: Context): Pictures019? {
    val p by produceState(read) {
        if (value == null) value = withContext(Dispatchers.IO) {
            Pictures019(
                StandIn.info(ctx).hero?.let(BitmapFactory::decodeFile)?.asImageBitmap(),
                sampleGames(ctx).mapNotNull { g -> g.cover?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap() },
            )
        }.also { if (readers > 0) read = it }
    }
    DisposableEffect(Unit) { readers++; onDispose { if (--readers == 0) read = null } }
    return p
}

@Composable
private fun Cover(p: Pictures019?, i: Int, modifier: Modifier) {
    p?.covers?.getOrNull(i)?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}

/** A button's letter in its round; [down]: how far it is pressed. */
@Composable
private fun Key(letter: String, color: Color, down: () -> Float) = Box(
    Modifier.size(24.dp).graphicsLayer { val s = 1f - 0.16f * down(); scaleX = s; scaleY = s }.clip(CircleShape).background(color), contentAlignment = Alignment.Center,
) { Label(letter, Palette.OnAccent) }

// --- 1. New games as presents -----------------------------------------------------------------------------------

private const val GiftsMs = 13_000
/** When each of the three comes off, in parts of the loop: the middle one by itself, then the others together. */
private val Opens019 = listOf(0.47f, 0.1f, 0.485f)

/** Three new games in their paper. One is opened, then all that are left. */
@Composable
internal fun GiftsVisual() {
    val t = rememberLoop(GiftsMs, still = 0.3f)
    val p = pictures(LocalContext.current)
    val look = Themes.live
    val gifts = remember(look) { Gift.papers(look.lavender, look.accent, look.dark) }
    val w = 102.dp; val h = 138.dp
    val px = with(LocalDensity.current) { w.roundToPx() to h.roundToPx() }
    val parts by produceState<List<GiftParts>?>(null, gifts, px) { value = withContext(Dispatchers.Default) { List(3) { GiftParts(px.first, px.second, gifts[it]) } } }
    val all by remember { derivedStateOf { t.value in 0.4f..0.93f } }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            for (i in 0..2) Box(Modifier.size(w, h).arrive(i)) {
                val motion = remember { GiftMotion() }
                fun ms() = if (t.value > 0.95f) 0f else ((t.value - Opens019[i]) * GiftsMs).coerceAtLeast(0f)
                val ready = parts
                if (ready != null && p != null) Box(Modifier.size(w, h).graphicsLayer {
                    // Away and back in their paper, for the next time round.
                    alpha = 1f - ease(t.value, 0.91f, 0.945f) + ease(t.value, 0.96f, 0.995f)
                    val s = 1f + 0.055f * GiftMotion.rise(ms()); scaleX = s; scaleY = s
                }.clip(RoundedCornerShape(11.dp))) {
                    Cover(p, listOf(4, 1, 6)[i], Modifier.fillMaxSize())
                    Spacer(Modifier.fillMaxSize().clipToBounds().drawBehind {
                        drawIntoCanvas { c -> motion.draw(c.nativeCanvas, ready[i], size.width, size.height, ms()) }
                    })
                }
                if (i == 1 && ready != null && p != null) Box(Modifier.align(Alignment.Center).requiredSize(w + 10.dp, h + 10.dp).graphicsLayer { alpha = 1f - ease(t.value, 0.38f, 0.42f) + ease(t.value, 0.97f, 1f) }.border(2.5.dp, Palette.readable(Palette.Accent), RoundedCornerShape(16.dp)))
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.arrive(3).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            Key("A", Palette.Mint) { ease(t.value, 0.07f, 0.09f) * (1f - ease(t.value, 0.1f, 0.13f)) }
            Spacer(Modifier.width(8.dp))
            Label(Tx.s(R.string.tune_wrap_hint), if (all) Palette.Muted else Palette.Text)
            Spacer(Modifier.width(30.dp))
            Key("Y", Palette.Butter) { ease(t.value, 0.43f, 0.45f) * (1f - ease(t.value, 0.46f, 0.49f)) }
            Spacer(Modifier.width(8.dp))
            Label(Tx.s(R.string.tune_wrap_all), if (all) Palette.Text else Palette.Muted)
        }
    }
}

// --- 2. The menu over a game, with Pip --------------------------------------------------------------------------

/** The menu is dark in every theme, so its colors are its own. */

private data class MenuRow(val name: String, val glyph: Glyph, val mood: Int)

/** The menu's sheet over a game. Pip sits on its edge and looks at the row the highlight is on. */
@Composable
internal fun MenuPipVisual() {
    val t = rememberLoop(13_000, still = 0.34f)
    val p = pictures(LocalContext.current)
    val still = showcaseStill()
    val sign = if (isRtl) -1 else 1
    val rows = listOf(
        MenuRow(Tx.s(R.string.home_running_hint_resume), Glyph.Play, 1),
        MenuRow(toolLook(CompanionTool.Achievements).first, Glyph.Trophy, 1),
        MenuRow(toolLook(CompanionTool.Screenshot).first, toolLook(CompanionTool.Screenshot).third, 0),
        MenuRow(toolLook(CompanionTool.Clip).first, toolLook(CompanionTool.Clip).third, 0),
        MenuRow(Tx.s(R.string.screens_row_close_game), Glyph.CloseWindow, 0),
    )
    val at by remember { derivedStateOf { ((t.value - 0.16f) / 0.145f).toInt().coerceIn(0, rows.size - 1) } }
    val ground = lerp(Shell, Color(0xFF2B5B78), 0.45f)
    Box(Modifier.fillMaxSize().arrive(0).clip(RoundedCornerShape(18.dp)).background(Shell).padding(5.dp).clip(RoundedCornerShape(13.dp))) {
        val game = p?.game ?: return@Box
        Image(game, null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1.14f; scaleY = 1.14f
            translationX = size.width * 0.05f * sin(t.value * 2 * PI.toFloat())
            translationY = size.height * 0.03f * sin(t.value * 4 * PI.toFloat())
        }, contentScale = ContentScale.Crop)
        Box(Modifier.width(178.dp).fillMaxHeight().graphicsLayer {
            val q = ease(t.value, 0.05f, 0.1f) * (1f - ease(t.value, 0.92f, 0.96f))
            alpha = q; translationX = (1f - q) * -40.dp.toPx() * sign
        }) {
            val high = 50.dp
            Column(Modifier.fillMaxSize().clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)).background(Brush.verticalGradient(listOf(ground, lerp(ground, Shell, 0.75f))))) {
                Image(game, null, Modifier.fillMaxWidth().height(high), contentScale = ContentScale.Crop)
            }
            // Cut off inside the hill, so nothing of Pip shows below it while it climbs.
            Box(Modifier.fillMaxWidth().height(high + 6.dp).clipToBounds()) {
                Pip019(rows[at], at.toFloat() / (rows.size - 1), still, sign, Modifier.align(Alignment.TopEnd).offset((-12).dp, 8.dp)) {
                    ease(t.value, 0.1f, 0.15f) * (1f - ease(t.value, 0.9f, 0.93f))
                }
            }
            // The edge the picture ends in, over Pip's feet.
            Canvas(Modifier.padding(top = high - 9.dp).fillMaxWidth().height(20.dp).mirroredInRtl()) {
                drawPath(Path().apply {
                    moveTo(0f, size.height * 0.62f)
                    cubicTo(size.width * 0.3f, size.height * 0.1f, size.width * 0.62f, size.height * 0.02f, size.width, size.height * 0.34f)
                    lineTo(size.width, size.height); lineTo(0f, size.height); close()
                }, ground)
            }
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = high + 2.dp)) {
                Label(StandIn.TITLE, OnArt, Modifier.padding(start = 6.dp), big = true)
                Spacer(Modifier.height(4.dp))
                Box {
                    val y by animateFloatAsState(at.toFloat(), tween(if (still) 0 else 220), label = "wn-row")
                    Box(Modifier.fillMaxWidth().height(25.dp).graphicsLayer { translationY = y * 27.dp.toPx() }.clip(RoundedCornerShape(8.dp)).background(OnArt))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        rows.forEachIndexed { i, r ->
                            val on by animateFloatAsState(if (i == at) 1f else 0f, tween(if (still) 0 else 200), label = "wn-on")
                            Row(Modifier.fillMaxWidth().height(25.dp).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(15.dp)) { GlyphIcon(r.glyph, lerp(OnArt, Shell, on)) }
                                Spacer(Modifier.width(9.dp))
                                Label(r.name, lerp(OnArt, Shell, on), Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pip019(row: MenuRow, down: Float, still: Boolean, sign: Int, modifier: Modifier, up: () -> Float) {
    val look by animateFloatAsState(down, tween(if (still) 0 else 260), label = "wn-look")
    Box(modifier.graphicsLayer {
        translationY = (1f - up()) * 40.dp.toPx()
        // Turned a little towards the rows, more the further down they are.
        rotationZ = -sign * (3f + 7f * look)
    }) {
        Pip(42.dp, mood = row.mood, bounce = false, alive = false)
    }
}

// --- 3. A game's missing pictures -------------------------------------------------------------------------------

private val Sources019 = listOf("LaunchBox" to 12, "SteamGridDB" to 8, "ScreenScraper" to 0) // tx-ok: names of sources

/** A game without pictures. Find art is pressed, each source says what it has, and the pictures come in. */
@Composable
internal fun MissingArtVisual() {
    val t = rememberLoop(12_000, still = 0.6f)
    val p = pictures(LocalContext.current)
    fun there(from: Float) = ease(t.value, from, from + 0.07f) * (1f - ease(t.value, 0.94f, 0.98f))
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(150.dp).height(200.dp).arrive(0)) {
            Slot(RoundedCornerShape(12.dp), Modifier.fillMaxWidth().height(92.dp)) {
                p?.game?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = there(0.46f) }, contentScale = ContentScale.Crop) }
            }
            Slot(RoundedCornerShape(12.dp), Modifier.align(Alignment.BottomCenter).size(98.dp, 130.dp)) {
                Cover(p, 3, Modifier.fillMaxSize().graphicsLayer { alpha = there(0.38f) })
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(end = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val lit = Palette.readable(Palette.Accent)
            Row(
                Modifier.fillMaxWidth().height(48.dp).arrive(1).graphicsLayer { val s = 1f - 0.04f * ease(t.value, 0.08f, 0.1f) * (1f - ease(t.value, 0.11f, 0.15f)); scaleX = s; scaleY = s }
                    .clip(RoundedCornerShape(14.dp)).background(Palette.CardHigh).border(2.5.dp, lit, RoundedCornerShape(14.dp)).padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphChip(Glyph.FetchArt, Palette.readable(Palette.Peach), size = 28.dp)
                Spacer(Modifier.width(10.dp))
                Label(Tx.s(R.string.library_gedit_find), Palette.Text, Modifier.weight(1f), big = true)
            }
            Sources019.forEachIndexed { i, (name, n) ->
                Column(Modifier.fillMaxWidth().height(40.dp).arrive(2 + i).clip(RoundedCornerShape(12.dp)).background(Palette.Card).padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
                    Label(name, Palette.Text)
                    Label(if (n == 0) Tx.s(R.string.library_art_src_nothing) else Tx.p(R.plurals.library_art_found, n), if (n == 0) Palette.Muted else Palette.readable(Palette.Mint), Modifier.graphicsLayer { alpha = there(0.2f + i * 0.09f) }, strong = false)
                }
            }
        }
    }
}

/** A picture's place, empty until [content] is there. */
@Composable
private fun Slot(shape: RoundedCornerShape, modifier: Modifier, content: @Composable () -> Unit) = Box(modifier.clip(shape).background(Palette.Card), contentAlignment = Alignment.Center) {
    val line = Palette.Muted.copy(alpha = 0.6f)
    Canvas(Modifier.fillMaxSize()) {
        drawRoundRect(line, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))))
    }
    Box(Modifier.size(26.dp)) { GlyphIcon(Glyph.Image, line) }
    content()
}

// --- 4. One brightness slider -----------------------------------------------------------------------------------

/** Both screens go darker and brighter together, with one slider. */
@Composable
internal fun OneSliderVisual() {
    val t = rememberLoop(11_000, still = 0.02f)
    val p = pictures(LocalContext.current)
    fun level() = 0.8f - 0.6f * ease(t.value, 0.1f, 0.34f) + 0.6f * ease(t.value, 0.55f, 0.82f)
    @Composable fun Lit(modifier: Modifier, content: @Composable () -> Unit) = Box(modifier.clip(RoundedCornerShape(13.dp)).background(Shell).padding(5.dp).clip(RoundedCornerShape(9.dp))) {
        content()
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black.copy(alpha = (0.85f - level()).coerceIn(0f, 1f) * 0.95f)) }
    }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(186.dp).arrive(0), horizontalAlignment = Alignment.CenterHorizontally) {
            Lit(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) { p?.game?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
            Box(Modifier.width(112.dp).height(5.dp).background(lerp(Shell, Color.White, 0.12f)))
            Lit(Modifier.size(124.dp, 108.dp)) {
                Column(Modifier.fillMaxSize().background(Palette.Night).padding(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0..1) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0..2) Cover(p, 1 + r * 3 + c, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)))
                    }
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).arrive(1).clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(13.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val color = Palette.readable(Palette.Butter)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(20.dp)) {
                    val r = size.minDimension / 2
                    drawCircle(color, r * 0.42f)
                    for (k in 0..7) { val a = k * PI.toFloat() / 4; val d = Offset(cos(a), sin(a)); drawLine(color, center + d * (r * 0.66f), center + d * (r * (0.72f + 0.26f * level())), 2.dp.toPx(), StrokeCap.Round) }
                }
                Spacer(Modifier.width(8.dp))
                Label(Tx.s(R.string.panels_quick_brightness), Palette.Text, Modifier.weight(1f))
            }
            Canvas(Modifier.fillMaxWidth().height(20.dp).mirroredInRtl()) {
                val high = 9.dp.toPx(); val y = (size.height - high) / 2; val w = size.width * level()
                drawRoundRect(Palette.Text.copy(alpha = 0.15f), Offset(0f, y), Size(size.width, high), CornerRadius(high / 2))
                drawRoundRect(color, Offset(0f, y), Size(w, high), CornerRadius(high / 2))
                drawCircle(Palette.Card, size.height / 2 + 2.dp.toPx(), Offset(w, center.y)); drawCircle(color, size.height / 2, Offset(w, center.y))
            }
            Label(Tx.s(R.string.widgets_place_both), Palette.Muted, strong = false)
        }
    }
}

// --- 5. One yes -------------------------------------------------------------------------------------------------

/** Device access is switched on, and what features need follows by itself. */
@Composable
internal fun OneYesVisual() {
    val t = rememberLoop(12_000, still = 0.6f)
    fun on(from: Float) = ease(t.value, from, from + 0.05f) * (1f - ease(t.value, 0.93f, 0.97f))
    val needs = listOf(Glyph.Layers to R.string.whatsnew_0190_yes_over, Glyph.Buttons to R.string.whatsnew_0190_yes_button, Glyph.Moon to R.string.whatsnew_0190_yes_quiet)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth().height(62.dp).arrive(0).clip(RoundedCornerShape(16.dp)).background(Palette.CardHigh).border(2.5.dp, Palette.readable(Palette.Accent), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(Glyph.Key, Palette.readable(Palette.Mint), size = 34.dp)
            Spacer(Modifier.width(12.dp))
            Label(Tx.s(R.string.settings_access), Palette.Text, Modifier.weight(1f), big = true)
            Spacer(Modifier.width(10.dp))
            val green = Palette.readable(Palette.Mint); val off = Palette.Muted.copy(alpha = 0.45f)
            Canvas(Modifier.size(46.dp, 26.dp).mirroredInRtl()) {
                val k = on(0.1f); val r = size.height / 2
                drawRoundRect(lerp(off, green, k), cornerRadius = CornerRadius(r)); drawCircle(Palette.Card, r - 3.dp.toPx(), Offset(r + (size.width - 2 * r) * k, r))
            }
        }
        val line = Palette.readable(Palette.Mint)
        val rtl = isRtl
        needs.forEachIndexed { i, (glyph, name) ->
            Row(Modifier.fillMaxWidth().height(50.dp).arrive(1 + i), verticalAlignment = Alignment.CenterVertically) {
                // The way from the one above, filled as it goes on.
                Canvas(Modifier.width(62.dp).fillMaxHeight()) {
                    val x = if (rtl) size.width - 31.dp.toPx() else 31.dp.toPx(); val rest = Palette.Muted.copy(alpha = 0.3f); val k = on(0.2f + i * 0.11f)
                    drawLine(rest, Offset(x, 0f), Offset(x, center.y), 3.dp.toPx()); drawLine(line, Offset(x, 0f), Offset(x, center.y * k), 3.dp.toPx())
                    if (i < 2) { val n = on(0.25f + i * 0.11f); drawLine(rest, Offset(x, center.y), Offset(x, size.height), 3.dp.toPx()); drawLine(line, Offset(x, center.y), Offset(x, center.y + center.y * n), 3.dp.toPx()) }
                    val r = 11.dp.toPx(); drawCircle(lerp(lerp(Palette.Night, Palette.Muted, 0.35f), line, k), r, Offset(x, center.y))
                    drawPath(Path().apply { moveTo(x - r * 0.45f, center.y); lineTo(x - r * 0.1f, center.y + r * 0.36f); lineTo(x + r * 0.5f, center.y - r * 0.34f) }, Palette.Night.copy(alpha = k), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
                }
                Row(Modifier.weight(1f).graphicsLayer { alpha = 0.55f + 0.45f * on(0.2f + i * 0.11f) }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(19.dp)) { GlyphIcon(glyph, Palette.Text) }
                    Spacer(Modifier.width(10.dp))
                    Label(Tx.s(name), Palette.Text, Modifier.weight(1f))
                }
            }
        }
    }
}

// --- 6. Names over pictures, and the Play log -------------------------------------------------------------------

/** One name over a picture by night and by day, clear on both; then the Journal's Play log. */
@Composable
internal fun ReadVisual() {
    val t = rememberLoop(14_000, still = 0.35f)
    val at = turn(t, 2)
    val tabs = listOf(Glyph.Text to Tx.s(R.string.whatsnew_0190_read_short), Glyph.Journal to Tx.s(R.string.tools_layout_log))
    Column(Modifier.fillMaxSize()) {
        Turning(at, Modifier.fillMaxWidth().weight(1f).arrive(0).clip(RoundedCornerShape(18.dp)).background(Palette.Card)) { k ->
            val q = remember(k) { derivedStateOf { val v = t.value * 2 - k; if (v < -0.5f) 1f else v.coerceIn(0f, 1f) } }
            if (k == 0) Name019(q) else Log019(q)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            tabs.forEachIndexed { i, (glyph, name) ->
                if (i > 0) Spacer(Modifier.width(26.dp))
                Row(Modifier.height(24.dp).arrive(1 + i), verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(glyph, if (i == at) Palette.readable(if (i == 0) Palette.Sky else Palette.Butter) else Palette.Muted, size = 22.dp, round = true)
                    Spacer(Modifier.width(7.dp))
                    Label(name, if (i == at) Palette.Text else Palette.Muted)
                }
            }
        }
    }
}

@Composable
private fun Name019(q: State<Float>) {
    val p = pictures(LocalContext.current)
    Box(Modifier.fillMaxSize().background(Shell)) {
        p?.game?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        // The same picture by night and by day, the shade under the name as deep as it asks for.
        Canvas(Modifier.fillMaxSize()) {
            val day = ease(q.value, 0.3f, 0.52f)
            drawRect(Color(0xFF14143A).copy(alpha = 0.72f * (1f - day)))
            drawRect(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Shell.copy(alpha = 0.3f + 0.52f * day)))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp).fillMaxWidth(0.8f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            FitText(StandIn.TITLE, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = OnArt, minScale = 0.55f)
            Label(formatPlayLong(3 * 3600L + 20 * 60), OnArt.copy(alpha = 0.9f), strong = false)
        }
    }
}

/** Minutes of four games on each day of a week, the most played first. */
private val Days019 = listOf(listOf(40, 20, 0, 0), listOf(70, 0, 25, 0), listOf(0, 30, 0, 0), listOf(55, 0, 0, 20), listOf(35, 45, 0, 0), listOf(110, 0, 30, 0), listOf(80, 25, 0, 25))

@Composable
private fun Log019(q: State<Float>) {
    val p = pictures(LocalContext.current)
    val on by remember { derivedStateOf { (q.value * 4).toInt().coerceIn(0, 3) } }
    val still = showcaseStill()
    val inks = listOf(Palette.Sky, Palette.Peach, Palette.Mint, Palette.Lavender)
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Label(Tx.s(R.string.story_tab_week), Palette.Muted)
        Spacer(Modifier.height(6.dp))
        val rest = Palette.Text.copy(alpha = 0.14f)
        Canvas(Modifier.fillMaxWidth().weight(1f).mirroredInRtl()) {
            val step = size.width / 7; val wide = step * 0.58f; val most = Days019.maxOf { it.sum() }
            drawLine(rest, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx())
            Days019.forEachIndexed { d, day ->
                val grow = ease(q.value, 0.04f + d * 0.018f, 0.14f + d * 0.018f)
                var y = size.height - 3.dp.toPx()
                day.forEachIndexed { g, m -> if (m > 0) {
                    val h = (size.height - 3.dp.toPx()) * m / most * grow
                    drawRoundRect(inks[g].copy(alpha = if (g == on) 1f else 0.45f), Offset(d * step + (step - wide) / 2, y - h), Size(wide, (h - 2.dp.toPx()).coerceAtLeast(0f)), CornerRadius(4.dp.toPx()))
                    y -= h
                } }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            for (g in 0..3) {
                val lit by animateFloatAsState(if (g == on) 1f else 0f, tween(if (still) 0 else 220), label = "wn-log")
                Box(Modifier.size(44.dp).border(2.5.dp, inks[g].copy(alpha = lit), RoundedCornerShape(12.dp)).padding(4.dp).clip(RoundedCornerShape(8.dp))) { Cover(p, listOf(1, 5, 4, 7)[g], Modifier.fillMaxSize()) }
            }
            Label(formatPlayLong(Days019.sumOf { it[on] } * 60L), Palette.Text, Modifier.weight(1f), big = true)
        }
    }
}
