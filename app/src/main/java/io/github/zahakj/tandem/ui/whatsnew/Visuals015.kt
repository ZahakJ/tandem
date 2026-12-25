package io.github.zahakj.tandem.ui.whatsnew

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.AnyColourMark
import io.github.zahakj.tandem.ui.ButtonHint
import io.github.zahakj.tandem.ui.CartKind
import io.github.zahakj.tandem.ui.CartLook
import io.github.zahakj.tandem.ui.ColourMath
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.KeyLayout
import io.github.zahakj.tandem.ui.LeftToRight
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Stars
import io.github.zahakj.tandem.ui.cartBody
import io.github.zahakj.tandem.ui.cartHole
import io.github.zahakj.tandem.ui.cartOver
import io.github.zahakj.tandem.ui.formatPlayTime
import io.github.zahakj.tandem.ui.hasOver
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.keyTag
import io.github.zahakj.tandem.ui.labelOutline
import io.github.zahakj.tandem.ui.toHex
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The 0.15 deck's pictures, made the way the earlier ones are (Visuals09.kt to Visuals014.kt): pieces of Tandem drawn
 * with sample data at the design size from the start side, arriving part by part and then playing on a loop; Reduce
 * motion holds each on its most telling moment. The games are made up; the words are Tandem's own strings, so every
 * language gets its own.
 */

private const val HOUR = 3600L

/** A rounded card in the theme's card colour, with a soft shadow. */
private fun Modifier.panel(corner: Dp = 16.dp, shadow: Float = 8f): Modifier =
    graphicsLayer { shape = RoundedCornerShape(corner); clip = true; shadowElevation = shadow * density }.background(Palette.Card)

/** A small pill with a word in it. */
@Composable
private fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (filled) color else color.copy(alpha = 0.2f)).padding(horizontal = 9.dp, vertical = 2.dp),
    ) { FitText(text, MaterialTheme.typography.labelMedium, color = if (filled) Palette.OnAccent else color, minScale = 0.6f) }
}

/** A handheld with two screens, its frame round what [top] and [bottom] draw. */
@Composable
private fun TwoScreens(modifier: Modifier, corner: Dp = 14.dp, inset: Dp = 6.dp, top: @Composable BoxScope.() -> Unit, bottom: @Composable BoxScope.() -> Unit) {
    Column(modifier.panel(corner).background(Palette.CardHigh).padding(inset), verticalArrangement = Arrangement.spacedBy(inset), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(corner / 2)), content = top)
        Box(Modifier.fillMaxWidth(0.78f).weight(1f).clip(RoundedCornerShape(corner / 2)), content = bottom)
    }
}

// --- 1. The Shop ------------------------------------------------------------------------------------------------

/** The Shop's page: the games on your PC. A press on Get, its ring fills, and the game is ready to play. */
@Composable
internal fun ShopVisual() {
    val t = rememberLoop(7600, still = 0.9f)
    val step by remember { derivedStateOf { when { t.value < 0.24f -> 0; t.value < 0.7f -> 1; else -> 2 } } }
    Column(Modifier.fillMaxSize().arrive(0).panel(18.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(Glyph.Monitor, Palette.Peach, size = 28.dp, round = true)
            Spacer(Modifier.width(9.dp))
            Column {
                FitText(Tx.s(R.string.shop_title), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.7f)
                FitText(Tx.s(R.string.shop_blurb), MaterialTheme.typography.labelMedium, color = Palette.Muted, minScale = 0.6f)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 0 until 4) Box(Modifier.weight(1f).aspectRatio(0.72f).arrive(1 + i)) {
                val mine = i == 1
                SampleCover(i + 1, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)))
                if (mine) {
                    // Dim until it is here, with the ring that fills as it comes.
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (step == 1) 0.5f else 0f }.clip(RoundedCornerShape(10.dp)).background(Palette.NightDeep))
                    Canvas(Modifier.align(Alignment.Center).size(38.dp).graphicsLayer { alpha = if (step == 1) 1f else 0f }) {
                        val w = Stroke(5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawCircle(Color.White.copy(alpha = 0.3f), size.minDimension / 2 - w.width / 2, style = w)
                        val at = Offset(w.width / 2, w.width / 2)
                        drawArc(Color.White, -90f, 360f * seg(t.value, 0.25f, 0.68f), false, at, androidx.compose.ui.geometry.Size(size.width - w.width, size.height - w.width), style = w)
                    }
                    Box(Modifier.fillMaxSize().border(3.dp, Palette.Peach, RoundedCornerShape(10.dp)))
                }
                if (mine && step == 2 || i == 3) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(Palette.Mint), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(11.dp)) { GlyphIcon(Glyph.Play, Palette.OnAccent) }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().arrive(5), verticalAlignment = Alignment.CenterVertically) {
            Text("Moss Garden", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1) // tx-ok: a made-up game
            Turning(step, Modifier.height(24.dp)) { s ->
                when (s) {
                    0 -> ButtonHint("A", Tx.s(R.string.shop_get), Palette.Peach, tappable = false)
                    1 -> Pill(Tx.s(R.string.shop_state_coming, "1.2 GB"), Palette.Sky) // tx-ok: a made-up size
                    else -> Pill(Tx.s(R.string.shop_state_done), Palette.Mint, filled = true)
                }
            }
        }
    }
}

// --- 2. Make it yours -------------------------------------------------------------------------------------------

/** A home whose icons, colour and corners change as they are tried; then it asks before anything stays. */
@Composable
internal fun StudioVisual() {
    val t = rememberLoop(9000, still = 0.85f)
    val look by remember { derivedStateOf { when { t.value < 0.2f -> 0; t.value < 0.4f -> 1; else -> 2 } } }
    val asks by remember { derivedStateOf { t.value in 0.64f..0.97f } }
    val tint = listOf(Palette.Peach, Palette.Sky, Palette.Mint)[look]
    val corner = listOf(16.dp, 6.dp, 27.dp)[look]
    Box(Modifier.fillMaxSize().arrive(0).panel(18.dp)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.32f), Color.Transparent))).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FitText(Tx.s(R.string.studio_title), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), Modifier.weight(1f), color = Palette.Text, minScale = 0.6f)
                if (look > 0) Pill(Tx.s(R.string.studio_unsaved, look), tint)
            }
            Spacer(Modifier.height(12.dp))
            for (row in 0..1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (k in 0..4) Box(Modifier.arrive(1 + k)) {
                        SampleTile(row * 5 + k, 54.dp, corner = corner)
                        if (row == 0 && k == 1) Box(Modifier.size(54.dp).border(3.dp, tint, RoundedCornerShape(corner)))
                    }
                }
                Spacer(Modifier.height(11.dp))
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().arrive(6), horizontalArrangement = Arrangement.Center) {
                Row(Modifier.clip(RoundedCornerShape(50)).background(Palette.CardHigh).padding(horizontal = 10.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf(Glyph.Theme, Glyph.Grid, Glyph.Corners, Glyph.Text).forEachIndexed { i, g -> GlyphChip(g, if (i == look) tint else Palette.Muted, size = 22.dp, round = true) }
                }
            }
        }
        // Leaving with changes: they stay only when you say so.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (asks) 1f else 0f }.background(Palette.NightDeep.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            Column(Modifier.width(226.dp).panel(16.dp, shadow = 12f).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                FitText(Tx.s(R.string.studio_leave_title), MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.6f)
                listOf(R.string.studio_hint_save, R.string.studio_leave_discard, R.string.studio_leave_stay).forEachIndexed { i, s ->
                    Box(
                        Modifier.fillMaxWidth().height(29.dp).clip(RoundedCornerShape(50)).background(if (i == 0) Palette.Mint else Palette.CardHigh).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { FitText(Tx.s(s), MaterialTheme.typography.labelLarge, color = if (i == 0) Palette.OnAccent else Palette.Text, minScale = 0.6f) }
                }
            }
        }
    }
}

// --- 3. Wallpapers ----------------------------------------------------------------------------------------------

/** A handheld with a video on one screen and a picture on the other, and the three kinds beside it. */
@Composable
internal fun WallpapersVisual() {
    val t = rememberLoop(8000, still = 0.4f)
    Box(Modifier.fillMaxSize()) {
        TwoScreens(
            Modifier.offset(12.dp, 6.dp).size(212.dp, 220.dp).arrive(0), corner = 20.dp, inset = 9.dp,
            top = {
                // It moves: the sun crosses and the hills roll by.
                val sun = Palette.Butter; val sky = Palette.Lavender; val far = Palette.Peach; val near = lerp(Palette.Lavender, Palette.NightDeep, 0.55f)
                Canvas(Modifier.fillMaxSize()) {
                    val turn = t.value * 2f * PI.toFloat()
                    drawRect(Brush.verticalGradient(listOf(lerp(sky, Color.Black, 0.35f), far)))
                    drawCircle(sun, size.height * 0.17f, Offset(size.width * (0.5f + 0.3f * cos(turn)), size.height * (0.42f - 0.12f * sin(turn))))
                    for (k in 0..3) {
                        val x = size.width * ((k / 3f + t.value) % 1.34f - 0.17f)
                        drawCircle(lerp(far, near, 0.55f), size.height * 0.42f, Offset(x, size.height * 1.08f))
                    }
                    for (k in 0..2) drawCircle(near, size.height * 0.5f, Offset(size.width * k / 2f, size.height * 1.32f))
                }
                Corner(Glyph.Video)
            },
            bottom = { SampleCover(6, Modifier.fillMaxSize()); Corner(Glyph.Image) },
        )
        Column(Modifier.offset(238.dp, 6.dp).size(112.dp, 220.dp), verticalArrangement = Arrangement.spacedBy(11.dp, Alignment.CenterVertically)) {
            listOf(Glyph.Image to Palette.Sky, Glyph.AnimIcon to Palette.Butter, Glyph.Video to Palette.Peach).forEachIndexed { i, (g, c) ->
                val word = when (i) { 0 -> Tx.s(R.string.whatsnew_0150_wall_picture); 1 -> "GIF"; else -> Tx.s(R.string.whatsnew_0150_wall_video) } // tx-ok: a file format
                Row(Modifier.fillMaxWidth().height(50.dp).arrive(2 + i).panel(14.dp, shadow = 5f).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(g, c, size = 30.dp, round = true)
                    Spacer(Modifier.width(7.dp))
                    FitText(word, MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.55f)
                }
            }
        }
    }
}

/** The kind of wallpaper a screen has, in its corner. */
@Composable
private fun BoxScope.Corner(glyph: Glyph) {
    Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(Palette.Card.copy(alpha = 0.9f)).padding(5.dp)) { GlyphIcon(glyph, Palette.Text) }
}

// --- 4. Statuses and stars --------------------------------------------------------------------------------------

/** A game rated star by star, and its status picked, two of them the player's own. */
@Composable
internal fun StatusVisual() {
    val t = rememberLoop(8000, still = 0.8f)
    val halves by remember { derivedStateOf { (9 * seg(t.value, 0.1f, 0.42f)).toInt() } }
    val picked by remember { derivedStateOf { when { t.value < 0.5f -> 0; t.value < 0.62f -> 1; t.value < 0.74f -> 2; else -> 3 } } }
    val rows = listOf(
        Triple("▶", Tx.s(R.string.data_status_playing), Palette.Mint), Triple("☰", Tx.s(R.string.data_status_backlog), Palette.Sky),
        Triple("✕", Tx.s(R.string.whatsnew_0150_status_dropped), Palette.Peach), Triple("♛", Tx.s(R.string.whatsnew_0150_status_best), Palette.Butter),
    )
    Row(Modifier.fillMaxSize().arrive(0).panel(18.dp).padding(14.dp)) {
        Column(Modifier.width(150.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(104.dp, 128.dp).arrive(1)) {
                SampleCover(4, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)))
                val (mark, _, color) = rows[picked]
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Text(mark, style = MaterialTheme.typography.labelLarge, color = Palette.OnAccent, maxLines = 1)
                }
            }
            Spacer(Modifier.height(9.dp))
            Box(Modifier.arrive(2)) { Stars(halves, 27.dp) }
            Spacer(Modifier.height(3.dp))
            FitText(Tx.s(R.string.screens_rating), MaterialTheme.typography.labelMedium, color = Palette.Muted, minScale = 0.6f)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
            rows.forEachIndexed { i, (mark, label, color) ->
                Row(
                    Modifier.fillMaxWidth().height(42.dp).arrive(2 + i).clip(RoundedCornerShape(50)).background(if (i == picked) color.copy(alpha = 0.24f) else Palette.CardHigh)
                        .then(if (i == picked) Modifier.border(2.dp, color, RoundedCornerShape(50)) else Modifier).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) { Text(mark, style = MaterialTheme.typography.labelLarge, color = Palette.OnAccent, maxLines = 1) }
                    Spacer(Modifier.width(9.dp))
                    FitText(label, MaterialTheme.typography.titleSmall, Modifier.weight(1f), color = Palette.Text, minScale = 0.55f)
                }
            }
        }
    }
}

// --- 5. Cartridges ----------------------------------------------------------------------------------------------

private val Carts = listOf("n3ds", "gb", "psvita", "psp", "n64", "gba", "switch", "snes")

/** The Case view: eight systems' games in their foam, one lifting out after another. */
@Composable
internal fun CartridgesVisual() {
    val t = rememberLoop(9600, still = 0.06f)
    val foam = Color(0xFF2B2C31)
    Box(Modifier.fillMaxSize().arrive(0).panel(18.dp).background(foam)) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 14.dp.toPx()
            var y = step / 2
            var odd = false
            while (y < size.height) {
                var x = if (odd) step else step / 2
                while (x < size.width) { drawCircle(Color.Black.copy(alpha = 0.14f), 5.dp.toPx(), Offset(x, y)); x += step }
                y += step * 0.87f; odd = !odd
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 12.dp)) {
            for (row in 0..1) Row(Modifier.fillMaxWidth().weight(1f)) {
                for (k in 0..3) {
                    val i = row * 4 + k
                    Box(Modifier.weight(1f).fillMaxHeight().arrive(1 + i), contentAlignment = Alignment.Center) {
                        // As large as fits its place: a tall one by its height, a wide one by its width.
                        val look = remember(i) { CartLook.of(Carts[i]) }
                        val tall = look.kind.aspect < 1f
                        val size = if (tall) Modifier.height(82.dp) else Modifier.width(74.dp)
                        Box(size.aspectRatio(look.kind.aspect)) {
                            Canvas(Modifier.fillMaxSize()) { cartHole(look.kind, 3.dp.toPx()) }
                            Box(
                                Modifier.fillMaxSize().graphicsLayer {
                                    val at = (t.value * Carts.size - i)
                                    val lift = if (at in 0f..1f) sin(at * PI.toFloat()) else 0f
                                    translationY = -9.dp.toPx() * lift; scaleX = 1f + 0.1f * lift; scaleY = scaleX
                                },
                            ) { SampleCart(look, i) }
                        }
                    }
                }
            }
        }
    }
}

/** A sample game's cartridge, card or disc, as the Case view draws it. */
@Composable
private fun SampleCart(look: CartLook, k: Int) {
    val kind = look.kind
    val label = remember(kind) { GenericShape { size, _ -> addPath(labelOutline(kind, size)) } }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { cartBody(look) }
        // Placed by the plastic, which is the same way round in every language.
        LeftToRight {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val l = kind.label
                Column(Modifier.offset(maxWidth * l[0], maxHeight * l[1]).size(maxWidth * (1 - l[0] - l[2]), maxHeight * (1 - l[1] - l[3])).clip(label)) {
                    if (kind.head > 0f) Box(Modifier.fillMaxWidth().weight(kind.head).background(Color(kind.strip)))
                    SampleCover(k + 1, Modifier.fillMaxWidth().weight(1f - kind.head))
                }
            }
        }
        if (hasOver(kind)) Canvas(Modifier.fillMaxSize()) { cartOver(look) }
    }
}

// --- 6. Any colour, and the keyboard ----------------------------------------------------------------------------

/** The colour wheel with its point going round, the colour and its code; under it the keyboard, typing a word. */
@Composable
internal fun ColourKeysVisual() {
    val t = rememberLoop(8000, still = 0.3f)
    val word = "moss" // tx-ok: letters being typed
    val typed by remember { derivedStateOf { (t.value * 6f).toInt().coerceAtMost(word.length) } }
    val down by remember { derivedStateOf { if ((t.value * 6f) % 1f < 0.4f && (t.value * 6f).toInt() in 1..word.length) word[(t.value * 6f).toInt() - 1].toString() else null } }
    val color by remember { derivedStateOf { val a = t.value * 2f * PI.toFloat(); ColourMath.color(0.66f * cos(a), 0.66f * sin(a), 1f) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth().height(104.dp).arrive(0).panel(16.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp)) {
                AnyColourMark(Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    val a = t.value * 2f * PI.toFloat()
                    val r = size.minDimension / 2f
                    val at = Offset(center.x + 0.66f * r * cos(a), center.y + 0.66f * r * sin(a))
                    drawCircle(color, 8.dp.toPx(), at)
                    drawCircle(Color.White, 8.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
                }
            }
            Spacer(Modifier.width(18.dp))
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(color))
            Spacer(Modifier.width(14.dp))
            LeftToRight { Text(color.toHex(), style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1) }
        }
        LeftToRight {
            Column(Modifier.fillMaxWidth().weight(1f).arrive(2).panel(16.dp).padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth().height(21.dp).clip(RoundedCornerShape(8.dp)).background(Palette.CardHigh).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(word.take(typed), style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1)
                    Box(Modifier.padding(start = 1.dp).size(1.5.dp, 13.dp).background(Palette.Lavender))
                }
                // The letters, where the real keyboard has them (AZERTY in French).
                val rows = remember(keyTag) { KeyLayout.full(keyTag).rows.subList(1, 4).map { r -> r.filter { it.id.length == 1 && it.id[0].isLetter() } } }
                rows.forEach { r ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                        r.forEach { k ->
                            val on = k.id == down
                            Box(Modifier.width(29.dp).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(if (on) Palette.Lavender else Palette.CardHigh), contentAlignment = Alignment.Center) {
                                Text(k.id, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
