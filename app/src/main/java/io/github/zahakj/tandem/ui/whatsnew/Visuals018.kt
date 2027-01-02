package io.github.zahakj.tandem.ui.whatsnew

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.data.HowFar
import io.github.zahakj.tandem.data.ShelfKind
import io.github.zahakj.tandem.ui.CoverLight
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.GameSheet
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.MoveHost
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.PlayInk
import io.github.zahakj.tandem.ui.PlayRow
import io.github.zahakj.tandem.ui.RoomPlan
import io.github.zahakj.tandem.ui.SetupDrawing
import io.github.zahakj.tandem.ui.SheetFacts
import io.github.zahakj.tandem.ui.SheetHint
import io.github.zahakj.tandem.ui.SheetType
import io.github.zahakj.tandem.ui.StandIn
import io.github.zahakj.tandem.ui.SystemBar
import io.github.zahakj.tandem.ui.WindowRoom
import io.github.zahakj.tandem.ui.formatPlayLong
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.ltr
import io.github.zahakj.tandem.ui.mirroredInRtl
import io.github.zahakj.tandem.ui.sheetTime
import io.github.zahakj.tandem.ui.shelfName
import io.github.zahakj.tandem.ui.showcaseStill
import io.github.zahakj.tandem.ui.toolLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/*
 * The 0.18 deck's pictures: the menu over a game, the music's room, the Game page and the Monitor are the real ones made
 * small, with made-up games and songs. The rest is drawn after its place. Each is on a loop of its own; Reduce motion
 * holds it on its most telling moment.
 */

/** The game's own volume beside the music. False takes it out of the music's slide, picture and words alike. */
internal const val GAME_VOLUME = true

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

private class StandInGame(val art: ImageBitmap, val ink: PlayInk)

private fun standInGame(ctx: Context): StandInGame? = StandIn.info(ctx).hero?.let(BitmapFactory::decodeFile)?.let { StandInGame(it.asImageBitmap(), PlayInk.of(it)) }

private fun light(ctx: Context, i: Int): CoverLight? = sampleGames(ctx).getOrNull(i)?.cover?.let { BitmapFactory.decodeFile(it.path) }?.let { b ->
    val s = minOf(b.width, b.height)
    CoverLight.of(Bitmap.createBitmap(b, 0, (b.height - s) / 2, s, s))
}

/** What several slides are drawn from, read once off the main thread, as the first of them opens, and let go with the last. */
private class Pictures018(val game: StandInGame?, val lights: List<CoverLight?>)

private var read: Pictures018? = null
private var readers = 0

@Composable
private fun pictures(ctx: Context): Pictures018? {
    val p by produceState(read) {
        if (value == null) value = withContext(Dispatchers.IO) { Pictures018(standInGame(ctx), listOf(light(ctx, 1), light(ctx, 5))) }.also { if (readers > 0) read = it }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { readers++; onDispose { if (--readers == 0) read = null } }
    return p
}

// --- 1. A menu over the game ------------------------------------------------------------------------------------

/** The game goes by behind; the menu comes in over it, the highlight goes down its rows, and it leaves again. */
@Composable
internal fun MenuVisual() {
    val t = rememberLoop(12_000, still = 0.32f)
    val ctx = LocalContext.current
    val rtl = isRtl
    val game = pictures(ctx)?.game
    val at by remember { derivedStateOf { ((t.value - 0.2f) / 0.13f).toInt().coerceIn(0, 4) } }
    Box(Modifier.fillMaxSize().arrive(0).clip(RoundedCornerShape(18.dp)).background(Shell).padding(5.dp).clip(RoundedCornerShape(13.dp))) {
        val g = game ?: return@Box
        Image(g.art, null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1.14f; scaleY = 1.14f
            translationX = size.width * 0.05f * sin(t.value * 2 * PI.toFloat())
            translationY = size.height * 0.03f * sin(t.value * 4 * PI.toFloat())
        }, contentScale = ContentScale.Crop)
        // The sheet at three quarters of its size, as on a screen 460 dp wide.
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density * 0.75f, d.fontScale.coerceAtMost(1.1f))) {
            SheetType {
                val rows = listOf(
                    PlayRow(0, Tx.s(R.string.home_running_hint_resume), Glyph.Play),
                    PlayRow(1, toolLook(CompanionTool.Achievements).first, toolLook(CompanionTool.Achievements).third, ltr("23 / 48")),
                    PlayRow(2, toolLook(CompanionTool.Screenshot).first, toolLook(CompanionTool.Screenshot).third),
                    PlayRow(3, toolLook(CompanionTool.Clip).first, toolLook(CompanionTool.Clip).third),
                    PlayRow(4, Tx.s(R.string.screens_row_close_game), Glyph.CloseWindow),
                )
                GameSheet(
                    SheetFacts(StandIn.TITLE, sheetTime(47 * 60_000L), art = g.art), g.ink, rows, at,
                    listOf(SheetHint("A", Tx.s(R.string.common_choose), Glyph.Tick), SheetHint("B", Tx.s(R.string.common_close), Glyph.Close)),
                    Modifier.width(236.dp).graphicsLayer {
                        val p = ease(t.value, 0.1f, 0.15f) * (1f - ease(t.value, 0.9f, 0.94f))
                        alpha = p
                        translationX = (1f - p) * -40.dp.toPx() * (if (rtl) -1 else 1)
                    },
                )
            }
        }
    }
}

// --- 2. Your own music ------------------------------------------------------------------------------------------

private val Songs018 = listOf("Paper Boats", "Window Seat") // tx-ok: made-up songs
private val Singers018 = listOf("The Lanterns", "Ada Moss") // tx-ok: made-up singers

/** The room a song plays in, its light going over the floor; under it a game, and how loud each of the two is. */
@Composable
internal fun OwnMusicVisual() {
    val t = rememberLoop(16_000, still = 0.3f)
    val at = turn(t, 2)
    val still = showcaseStill()
    val ctx = LocalContext.current
    val rtl = isRtl
    val lights = pictures(ctx)?.lights.orEmpty()
    val game = pictures(ctx)?.game
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).arrive(0).clip(RoundedCornerShape(18.dp)).background(Palette.Night)) {
            Crossfade(at, animationSpec = tween(if (still) 0 else 700), label = "wn-song") { i ->
                Box(Modifier.fillMaxSize()) {
                    lights.getOrNull(i)?.let { l ->
                        val plan = remember(rtl) { { s: Size, _: Density ->
                            val side = s.height * 0.52f
                            val left = s.width * 0.07f
                            RoomPlan(s, androidx.compose.ui.geometry.Rect(Offset(if (rtl) s.width - left - side else left, s.height * 0.1f), Size(side, side)), s.height * 0.74f)
                        } }
                        WindowRoom(l, plan, { (t.value * 2 - i).coerceIn(0f, 1f) }, Modifier.fillMaxSize())
                    }
                    Column(Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 18.dp).fillMaxWidth(0.5f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Label(Songs018[i], Palette.Text, big = true)
                        Label(Singers018[i], Palette.Text.copy(alpha = 0.75f), strong = false)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(66.dp).arrive(2).clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(Shell)) {
                game?.let { Image(it.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Level(Glyph.Music, Tx.s(R.string.music_title), Palette.Lavender) { 0.72f }
                if (GAME_VOLUME) Level(Glyph.Gamepad, Tx.s(R.string.music_game), Palette.Mint) { 0.85f - 0.6f * ease(t.value, 0.12f, 0.24f) * (1f - ease(t.value, 0.84f, 0.96f)) }
            }
        }
    }
}

@Composable
private fun Level(glyph: Glyph, name: String, color: Color, part: () -> Float) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(15.dp)) { GlyphIcon(glyph, Palette.readable(color)) }
    Spacer(Modifier.width(7.dp))
    Label(name, Palette.Text, Modifier.width(58.dp))
    Spacer(Modifier.width(8.dp))
    Canvas(Modifier.weight(1f).height(12.dp).mirroredInRtl()) {
        val h = 6.dp.toPx(); val y = (size.height - h) / 2; val w = size.width * part()
        drawRoundRect(Palette.Text.copy(alpha = 0.15f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(color, Offset(0f, y), Size(w, h), CornerRadius(h / 2))
        drawCircle(color, size.height / 2, Offset(w.coerceIn(size.height / 2, size.width - size.height / 2), center.y))
    }
}

// --- 3. The Game page and the Monitor ---------------------------------------------------------------------------

/** The Game page with its pictures on the other side: a page somebody changed. */
private val changed: Setup by lazy {
    BuiltIn.native.copy(id = "whatsnew/changed", pages = listOf(BuiltIn.openGame.copy(pieces = BuiltIn.openGame.pieces.map { p ->
        when (p.id) { "plgame" -> p.copy(x = 2); "plpict" -> p.copy(x = 0); else -> p }
    }), BuiltIn.openMonitor))
}

/** The lower screen: the Game page, the Monitor, the page changed, and as it came. */
@Composable
internal fun GamePageVisual() {
    val at = turn(rememberLoop(14_000, still = 0.1f), 4)
    val still = showcaseStill()
    val ctx = LocalContext.current
    val game = pictures(ctx)?.game
    val move = remember { Moves.builtIn[Moves.GLIDE] }
    // The next page is made ready once this slide has come to rest, not while it slides in.
    val ready by produceState(false) { delay(1200); value = true }
    val names = listOf(R.string.bottom_ingame_setup_play, R.string.screens_panel_monitor, R.string.bottom_ingame_tab_pieces, R.string.bottom_ingame_original)
    val tints = listOf(Palette.Peach, Palette.Mint, Palette.Lavender, Palette.Butter)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(212.dp).fillMaxHeight().arrive(0)) {
            // The foot of the top screen, with the game on it.
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 11.dp, bottomEnd = 11.dp)).background(Shell).padding(start = 5.dp, end = 5.dp, bottom = 5.dp)) {
                game?.let { Image(it.art, null, Modifier.fillMaxSize().clip(RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)), contentScale = ContentScale.Crop) }
            }
            Box(Modifier.align(Alignment.CenterHorizontally).width(150.dp).height(5.dp).background(lerp(Shell, Color.White, 0.12f)))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Shell).padding(5.dp)) {
                MoveHost(at, Modifier.fillMaxWidth().aspectRatio(1240f / 1080f).clip(RoundedCornerShape(10.dp)), keep = if (still || !ready) emptyList() else listOf((at + 1) % 4), spec = { _, _ -> if (still) null else move }, covers = { true }) { i ->
                    SetupDrawing(if (i == 2) changed else BuiltIn.native, Modifier.fillMaxSize(), at = if (i == 1) 1 else 0, stranger = true)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            names.forEachIndexed { i, n ->
                val on by animateFloatAsState(if (i == at) 1f else 0f, tween(if (still) 0 else 260), label = "wn-page")
                Row(Modifier.fillMaxWidth().arrive(1 + i), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(4.dp, 24.dp)) { drawRoundRect(lerp(Palette.Muted.copy(alpha = 0.25f), tints[i], on), cornerRadius = CornerRadius(size.width / 2)) }
                    Spacer(Modifier.width(9.dp))
                    Label(Tx.s(n), if (i == at) Palette.Text else Palette.Muted, Modifier.weight(1f))
                }
            }
        }
    }
}

// --- 4. All apps ------------------------------------------------------------------------------------------------

private class SomeApp(val name: String, val glyph: Glyph, val tint: Int)

private val AppShelves018 = listOf(
    ShelfKind.Pinned to listOf(SomeApp("Lantern", Glyph.Star, 0), SomeApp("Tidepool", Glyph.Globe, 3), SomeApp("Paper Radio", Glyph.Music, 2), SomeApp("Nook", Glyph.Journal, 4)), // tx-ok: made-up apps
    ShelfKind.Lately to listOf(SomeApp("Snapbox", Glyph.Image, 1), SomeApp("Orchard", Glyph.Heart, 0), SomeApp("Pocket Film", Glyph.Film, 4), SomeApp("Signal Hill", Glyph.Chart, 3)), // tx-ok: made-up apps
)

/** Two shelves of apps with the highlight going over them, and the app it is on large beside them. */
@Composable
internal fun AllAppsVisual() {
    val stops = remember { listOf(0, 1, 2, 6, 5, 4) }
    val at = stops[turn(rememberLoop(12_000, still = 0.4f), stops.size)]
    val still = showcaseStill()
    val tile = 43.dp
    val step = tile + 9.dp
    Row(Modifier.fillMaxSize().arrive(0).clip(RoundedCornerShape(18.dp)).background(Palette.Card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(step * 4 - 9.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            AppShelves018.forEachIndexed { r, (kind, apps) ->
                Column(Modifier.arrive(1 + r)) {
                    Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) { Label(shelfName(kind), Palette.Muted) }
                    Spacer(Modifier.height(8.dp))
                    Box {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (a in apps) AppTile(a, tile) }
                        val here = at / 4 == r
                        val x by animateFloatAsState((at % 4).toFloat(), tween(if (still) 0 else 200), label = "wn-app")
                        val seen by animateFloatAsState(if (here) 1f else 0f, tween(if (still) 0 else 140), label = "wn-seen")
                        val sign = if (isRtl) -1 else 1
                        Box(Modifier.offset((-4).dp, (-4).dp).size(tile + 8.dp).graphicsLayer { translationX = x * step.toPx() * sign; alpha = seen }.border(2.5.dp, Palette.readable(Palette.Accent), RoundedCornerShape(15.dp)))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        Spacer(Modifier.width(18.dp))
        Crossfade(at, Modifier.weight(1f).arrive(3), animationSpec = tween(if (still) 0 else 260), label = "wn-large") { i ->
            val a = AppShelves018[i / 4].second[i % 4]
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AppTile(a, 84.dp)
                Spacer(Modifier.height(12.dp))
                Label(a.name, Palette.Text, big = true)
                Spacer(Modifier.height(2.dp))
                Label(Tx.s(if (i < 6) R.string.appsplace_opened_today else R.string.appsplace_opened_yesterday), Palette.Muted, strong = false)
            }
        }
    }
}

@Composable
private fun AppTile(a: SomeApp, size: Dp) {
    val c = Palette.accents[a.tint % Palette.accents.size]
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Brush.verticalGradient(listOf(lerp(c, Color.White, 0.2f), lerp(c, Color.Black, 0.14f)))), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.5f)) { GlyphIcon(a.glyph, Palette.OnAccent) }
    }
}

// --- 5. Achievements and the Journal ----------------------------------------------------------------------------

/** A game's badges with the one in view named large on its art; then a week of the Journal as one strip of covers. */
@Composable
internal fun NewToolsVisual() {
    val t = rememberLoop(14_000, still = 0.3f)
    val at = turn(t, 2)
    val tools = listOf(Triple(Glyph.Trophy, R.string.apps_achievements_title, Palette.readable(SystemBar.tile("achievements"))), Triple(Glyph.Journal, R.string.apps_journal_title, Palette.readable(SystemBar.tile("journal"))))
    Column(Modifier.fillMaxSize()) {
        Turning(at, Modifier.fillMaxWidth().weight(1f).arrive(0).clip(RoundedCornerShape(18.dp)).background(Palette.Card)) { k ->
            val q = remember(k) { derivedStateOf { val v = t.value * 2 - k; if (v < -0.5f) 1f else v.coerceIn(0f, 1f) } }
            if (k == 0) Badges018(q) else Week018(q)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            tools.forEachIndexed { i, (glyph, name, color) ->
                if (i > 0) Spacer(Modifier.width(26.dp))
                Row(Modifier.height(24.dp).arrive(1 + i), verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(glyph, if (i == at) color else Palette.Muted, size = 22.dp, round = true)
                    Spacer(Modifier.width(7.dp))
                    Label(Tx.s(name), if (i == at) Palette.Text else Palette.Muted)
                }
            }
        }
    }
}

private val Feats018 = listOf("First flight", "Tail wind", "Cloud nine", "Photo finish") // tx-ok: made-up achievements

@Composable
private fun Badges018(q: State<Float>) {
    val ctx = LocalContext.current
    val game = pictures(ctx)?.game
    val on by remember { derivedStateOf { (q.value * 4).toInt().coerceAtMost(3) } }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight().background(Shell)) {
            game?.let { Image(it.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF20D0C10)))))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Label(Feats018[on], OnArt, big = true)
                Label(StandIn.TITLE, OnArt.copy(alpha = 0.8f), strong = false)
            }
        }
        Column(Modifier.weight(1.15f).fillMaxHeight().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0..3) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                for (c in 0..4) {
                    val n = r * 5 + c
                    val got = n < 9
                    val tint = Palette.accents[(n * 2 + r) % Palette.accents.size]
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier.size(31.dp).then(if (n == on * 2) Modifier.border(2.dp, Palette.Text, shape) else Modifier).padding(3.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (got) tint else Palette.CardHigh).padding(5.dp), contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(15.dp)) { GlyphIcon(BadgeGlyphs[n % BadgeGlyphs.size], if (got) Palette.OnAccent else Palette.Muted.copy(alpha = 0.6f)) } }
                }
            }
        }
    }
}

private val BadgeGlyphs = listOf(Glyph.Star, Glyph.Heart, Glyph.Trophy, Glyph.Sparkle, Glyph.Eye, Glyph.Bell, Glyph.Shield)

/** Hours of each day of the week; 0 is a day off, a narrow rest. */
private val WeekHours = listOf(1.4f, 2.2f, 0f, 1.1f, 1.7f, 3.4f, 2.4f)

@Composable
private fun Week018(q: State<Float>) {
    val on by remember { derivedStateOf { listOf(1, 3, 5, 6)[(q.value * 4).toInt().coerceAtMost(3)] } }
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Label(Tx.s(R.string.story_tab_week), Palette.Muted)
        Label(formatPlayLong(12 * 3600L + 12 * 60), Palette.Text, big = true)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WeekHours.forEachIndexed { i, h ->
                val shape = RoundedCornerShape(10.dp)
                if (h == 0f) Box(Modifier.width(9.dp).fillMaxHeight().padding(vertical = 34.dp).clip(CircleShape).background(Palette.CardHigh))
                else Box(Modifier.weight(h).fillMaxHeight().graphicsLayer {
                    val p = ease(q.value, 0.02f + i * 0.02f, 0.1f + i * 0.02f)
                    alpha = p; scaleY = 0.85f + 0.15f * p
                }.then(if (i == on) Modifier.border(2.5.dp, Palette.readable(Palette.Accent), shape) else Modifier).padding(4.dp).clip(RoundedCornerShape(7.dp))) { SampleCover(i * 2 + 1, Modifier.fillMaxSize()) }
            }
        }
    }
}

// --- 6. How far you are -----------------------------------------------------------------------------------------

/** The way up to the end of a game, land as far as it is played; under it the lengths games can be found by. */
@Composable
internal fun ProgressVisual() {
    val t = rememberLoop(13_000, still = 0.45f)
    val lengths = listOf(R.string.length_evening, R.string.length_weekend, R.string.length_weeks, R.string.length_long)
    val at = turn(t, lengths.size)
    val still = showcaseStill()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).arrive(0).clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(lerp(Palette.Card, Palette.Sky, 0.24f), Palette.Card)))) {
            val done = Palette.Mint; val ahead = Palette.Text.copy(alpha = 0.5f); val mark = Palette.Peach
            Canvas(Modifier.fillMaxSize().mirroredInRtl()) {
                val peak = 0.86f
                fun ridge(x: Float) = size.height * (0.9f - 0.62f * ease(x, 0f, peak) + 0.05f * sin(x * 15f) * (1f - x / peak).coerceAtLeast(0f))
                val far = 0.62f * peak * ease(t.value, 0.02f, 0.14f) * (1f - ease(t.value, 0.93f, 0.99f))
                val way = Path().apply { for (i in 0..60) { val x = peak * i / 60f; if (i == 0) moveTo(0f, ridge(0f)) else lineTo(size.width * x, ridge(x)) } }
                val land = Path().apply { addPath(way); lineTo(size.width * peak, size.height); lineTo(0f, size.height); close() }
                clipRect(right = size.width * far) { drawPath(land, Brush.verticalGradient(listOf(done, done.copy(alpha = 0.35f)))) }
                clipRect(left = size.width * far) { drawPath(way, ahead, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 7.dp.toPx())))) }
                if (far > 0f) drawCircle(done, 5.5.dp.toPx(), Offset(size.width * far, ridge(far)))
                // The flag at the end of the story.
                val foot = Offset(size.width * peak, ridge(peak))
                val high = 26.dp.toPx()
                drawLine(mark, foot, foot - Offset(0f, high), 2.5.dp.toPx(), StrokeCap.Round)
                drawPath(Path().apply { moveTo(foot.x, foot.y - high); lineTo(foot.x + 17.dp.toPx(), foot.y - high * 0.76f); lineTo(foot.x, foot.y - high * 0.52f); close() }, mark)
            }
            Column(Modifier.align(Alignment.TopStart).padding(14.dp).fillMaxWidth(0.56f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Label(Tx.s(R.string.howfar_story, 62), Palette.Text, big = true)
                Label(HowFar.aboutLeft(6 * 3600L), Palette.Text.copy(alpha = 0.75f), strong = false)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(82.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            lengths.forEachIndexed { i, n ->
                val on by animateFloatAsState(if (i == at) 1f else 0f, tween(if (still) 0 else 260), label = "wn-length")
                val shape = RoundedCornerShape(13.dp)
                Column(Modifier.weight(1f).fillMaxHeight().arrive(1 + i).clip(shape).background(lerp(Palette.Card, Palette.CardHigh, on)).padding(horizontal = 3.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp).graphicsLayer { alpha = 0.5f + 0.5f * on }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (k in 0..1) SampleCover(i * 3 + k * 2 + 1, Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)))
                    }
                    Spacer(Modifier.height(5.dp))
                    Label(Tx.s(n), if (i == at) Palette.Text else Palette.Muted)
                }
            }
        }
    }
}
