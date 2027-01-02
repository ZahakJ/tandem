package io.github.zahakj.tandem.ui

import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.audio.Tracks
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.GameMix
import io.github.zahakj.tandem.music.Playing
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * The player's music while they play: the lower screen's music piece at its sizes, and the parts it shares with the game
 * page's line, the menu over the game and the companion's music page. All of them show [Album] and steer it, so what one of
 * them does is seen in all the others, and in Android's own controls. A song change fades once; at rest nothing is drawn
 * but the line of the song's place, when it has moved by a point.
 */

/** How a music piece is laid out, by the squares it has. CompanionNav.music says what can be pressed on each. */
enum class MusicSize {
    /** The cover, play and pause. */ Tile,
    /** One line: the cover, the song, play and next. */ Row,
    /** With the song's place and the song before. */ Middle,
    /** With what comes next, and the music's own level. */ Large;

    companion object { fun of(w: Int, h: Int): MusicSize = when { w < 3 -> Tile; h < 2 -> Row; h < 3 -> Middle; else -> Large } }
}

/** The colours the music's parts are drawn in: the look's, the game's or the theme's. */
internal class MusicInk(val text: Color, val quiet: Color, val mark: Color) {
    companion object {
        fun of(ink: PlayInk) = MusicInk(ink.ink, ink.quiet, ink.mark)
        @Composable fun theme() = MusicInk(Palette.Text, Palette.Muted, Palette.readable(Palette.Accent))
    }
}

internal object MusicControl {
    /** The last album, by the song it stopped at; null for somebody who never put one on. */
    val last: String? get() = MusicStore.prefs.place?.let { p -> p.tune?.title?.ifBlank { null } ?: p.own?.let { id -> Tracks.songs.firstOrNull { it.id == id }?.title } }

    const val STEP = 0.05f

    /** Does [what]; [open]: goes to the music app on the screen it was asked on. */
    fun press(ctx: android.content.Context, what: MusicDo, open: () -> Unit) {
        when (what) {
            MusicDo.Open -> { Sounds.select(); open() }
            MusicDo.Previous -> { Sounds.select(); Album.previous() }
            MusicDo.Toggle -> { Sounds.select(); Album.playPause() }
            MusicDo.Next -> { Sounds.select(); Album.next() }
            MusicDo.Start -> { Sounds.select(); if (last != null) MusicUi.carryOn(ctx) else open() }
            MusicDo.Only -> { Sounds.select(); GameMix.only(!GameMix.only) }
            MusicDo.Level, MusicDo.Game -> Unit
            MusicDo.Access -> CompanionMusic.ask(ctx)
        }
    }

    /** One press left or right on a level: the music's, or the game's beside it. */
    fun step(what: MusicDo, by: Int) = when (what) {
        MusicDo.Level -> { val was = Album.loud; Album.loud(was + by * STEP); if (Album.loud != was) Sounds.move() else Unit }
        MusicDo.Game -> { val was = GameMix.level; GameMix.level(was + by * STEP); if (GameMix.level != was) Sounds.move() else Unit }
        else -> Unit
    }
}

private val Playing.song: Any? get() = own ?: tune?.path

/** A player's buttons and the line of the song's place stand the same way round in every language, as on any player. */
@Composable
internal fun PlayerWay(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row { content() } }

/** The highlight of something that stands flush with what is above and below it: drawn round it, [out] past its sides. */
internal fun Modifier.ringed(lit: Boolean, ink: MusicInk, out: Dp, fill: Boolean = true) = if (!lit) this else drawBehind {
    val o = out.toPx(); val w = 2.5.dp.toPx(); val r = CornerRadius(12.dp.toPx())
    if (fill) drawRoundRect(ink.mark.copy(alpha = 0.14f), Offset(-o, 0f), Size(size.width + 2 * o, size.height), r)
    drawRoundRect(ink.mark, Offset(w / 2 - o, w / 2), Size(size.width + 2 * o - w, size.height - w), r, Stroke(w))
}

/**
 * What belongs to one song: it fades to the next one's once, and only then. A title of one line after one of two takes
 * its height along evenly, so nothing round it jumps. [stand]: where the shorter one stands meanwhile.
 */
@Composable
internal fun Song(p: Playing, modifier: Modifier = Modifier, stand: Alignment = Alignment.CenterStart, content: @Composable (Playing) -> Unit) {
    val still = Themes.still || io.github.zahakj.tandem.data.Store.settings.reduceMotion
    KeyedContent(
        p, modifier, label = "song", contentKey = { it.song }, contentAlignment = stand,
        transitionSpec = {
            if (still) (fadeIn(snap()) togetherWith fadeOut(snap())).using(null)
            else (fadeIn(tween(260)) togetherWith fadeOut(tween(200))).using(SizeTransform(clip = false) { _, _ -> tween(260) })
        },
    ) { content(it) }
}

/** The song and who made it. */
@Composable
internal fun SongWords(p: Playing, ink: MusicInk, modifier: Modifier = Modifier, big: Boolean = false, album: Boolean = false) = Column(modifier) {
    val by = listOfNotNull(p.artist.ifEmpty { null }, p.album.takeIf { album && it.isNotEmpty() && it != p.artist }).joinToString(", ")
    Text(p.title, style = (if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall).copy(fontWeight = FontWeight.Bold), color = ink.text, maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis)
    if (by.isNotEmpty()) Text(by, style = MaterialTheme.typography.labelMedium, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Previous, play and pause, or next: its picture and nothing round it but the highlight. */
@Composable
internal fun MusicButton(what: MusicDo, playing: Boolean, ink: MusicInk, lit: Boolean, modifier: Modifier = Modifier, sign: Dp = 22.dp, tap: (MusicDo) -> Unit) {
    val words = Tx.s(when (what) { MusicDo.Previous -> R.string.music_previous; MusicDo.Next -> R.string.music_next; else -> if (playing) R.string.music_pause else R.string.music_play })
    val glyph = when (what) { MusicDo.Previous -> Glyph.SkipBack; MusicDo.Next -> Glyph.Skip; else -> if (playing) Glyph.Pause else Glyph.Play }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.size(48.dp).clip(shape).then(if (lit) Modifier.background(ink.mark.copy(alpha = 0.14f)).border(2.5.dp, ink.mark, shape) else Modifier)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { tap(what) }.semantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(sign)) { GlyphIcon(glyph, ink.text) } }
}

/** How often the song's place is looked at: when it has moved by a point of a line [wide] points long, and no more than once a second. */
internal fun placeEvery(length: Long, wide: Int): Long = (length / wide.coerceAtLeast(1)).coerceIn(1_000L, 10_000L)

/** How far the song is, to look at. Tandem's own songs have no end and so no line. */
@Composable
internal fun SongPlace(ink: MusicInk, modifier: Modifier = Modifier) {
    val p = Album.now ?: return
    if (p.own != null) { Spacer(modifier.height(5.dp)); return }
    val at = remember { mutableFloatStateOf(0f) }
    val wide = remember { mutableIntStateOf(0) }
    val seen = rememberResumed()
    LaunchedEffect(p, Album.moves, seen, wide.intValue) {
        while (true) {
            val n = Album.length()
            at.floatValue = if (n > 0) (Album.position().toFloat() / n).coerceIn(0f, 1f) else 0f
            if (!seen || !p.playing) break
            delay(if (n > 0) placeEvery(n, wide.intValue) else 1_000L)
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { MusicLine(at::floatValue, ink, modifier.height(5.dp).onSizeChanged { wide.intValue = it.width }) }
}

@Composable
private fun MusicLine(part: () -> Float, ink: MusicInk, modifier: Modifier, knob: Boolean = false) = Canvas(modifier) {
    val h = 5.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2)
    drawRoundRect(ink.text.copy(alpha = 0.16f), Offset(0f, y), Size(size.width, h), r)
    val f = part().coerceIn(0f, 1f)
    val w = if (f > 0f) (size.width * f).coerceAtLeast(h) else 0f
    val rtl = layoutDirection == LayoutDirection.Rtl
    if (w > 0f) drawRoundRect(ink.mark, Offset(if (rtl) size.width - w else 0f, y), Size(w, h), r)
    if (knob) { val k = 8.dp.toPx(); val x = (size.width * f).coerceIn(k, maxOf(k, size.width - k)); drawCircle(ink.text, k, Offset(if (rtl) size.width - x else x, size.height / 2)) }
}

/** The levels in their order, [which] of them: CompanionNav.levels says so for the screen and for the controller. */
@Composable
internal fun MusicLevels(which: List<MusicDo>, ink: MusicInk, modifier: Modifier = Modifier, lit: (MusicDo) -> Boolean) = Column(modifier.fillMaxWidth()) {
    for (d in which) when (d) {
        MusicDo.Level -> LevelLine(Tx.s(R.string.music_title), Album.loud, ink, lit(d)) { Album.loud(it) }
        MusicDo.Game ->
            if (GameMix.refused) Text(Tx.s(R.string.music_game_not), Modifier.fillMaxWidth().ringed(lit(d), ink, 8.dp).padding(vertical = 13.dp), style = MaterialTheme.typography.labelLarge, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else LevelLine(Tx.s(R.string.music_game), GameMix.level, ink, lit(d), rests = GameMix.only) { GameMix.level(it) }
        MusicDo.Only -> Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).ringed(lit(d), ink, 8.dp)
                .toggleable(GameMix.only, remember { MutableInteractionSource() }, null, role = Role.Switch) { Sounds.select(); GameMix.only(it) },
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Text(Tx.s(R.string.music_only), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RowSwitch(GameMix.only, ink.mark, ink.quiet)
        }
        MusicDo.Access -> AccessLine(ink, lit(d))
        else -> Unit
    }
}

/** In place of the game's level: what it needs, or why that didn't work. Opens the question. */
@Composable
private fun AccessLine(ink: MusicInk, lit: Boolean) {
    val ctx = LocalContext.current
    val trouble = trouble(io.github.zahakj.tandem.access.Handheld.state).takeIf { io.github.zahakj.tandem.access.Access.handheld(ctx) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).ringed(lit, ink, 8.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { CompanionMusic.ask(ctx) },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Text(Tx.s(R.string.music_game), Modifier.widthIn(min = 60.dp * LocalDensity.current.fontScale), style = MaterialTheme.typography.titleSmall, color = ink.quiet, maxLines = 1)
        Text(Tx.s(trouble ?: R.string.music_game_access), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = ink.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Chevron, ink.quiet) }
    }
}

/** A level: its word, a line to draw along, its figure. A finger moves it by as much as it goes. [rests]: it doesn't count now. */
@Composable
private fun LevelLine(word: String, level: Float, ink: MusicInk, lit: Boolean, rests: Boolean = false, set: (Float) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val now by rememberUpdatedState(level)
    val to by rememberUpdatedState(set)
    val wide = remember { mutableIntStateOf(1) }
    val drawn = if (rests) MusicInk(ink.text.copy(alpha = 0.38f), ink.quiet, ink.text.copy(alpha = 0.2f)) else ink
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).ringed(lit, ink, 8.dp)
            .pointerInput(rtl) {
                var at = 0f
                detectHorizontalDragGestures(onDragStart = { at = now }) { c, by ->
                    c.consume()
                    at = (at + (if (rtl) -by else by) / wide.intValue.coerceAtLeast(1)).coerceIn(0f, 1f)
                    to(at)
                }
            },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        // The lines of one under the other begin at the same place.
        Text(word, Modifier.widthIn(min = 60.dp * LocalDensity.current.fontScale), style = MaterialTheme.typography.titleSmall, color = ink.text, maxLines = 1)
        MusicLine({ now }, drawn, Modifier.weight(1f).height(20.dp).onSizeChanged { wide.intValue = it.width }, knob = true)
        Text(pct((now * 100).roundToInt()), Modifier.widthIn(min = 44.dp * LocalDensity.current.fontScale), style = MaterialTheme.typography.labelLarge, color = drawn.quiet, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/** Nothing is on: one line that goes on with the last album, or opens the music app for somebody who has none yet. */
@Composable
internal fun MusicStart(ink: MusicInk, lit: Boolean, modifier: Modifier = Modifier, tap: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(shape).then(if (lit) Modifier.background(ink.mark.copy(alpha = 0.14f)).border(2.5.dp, ink.mark, shape) else Modifier)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { tap() }.padding(horizontal = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp)) { GlyphIcon(if (MusicControl.last != null) Glyph.Play else Glyph.Music, ink.quiet) }
        Column(Modifier.weight(1f)) {
            Text(Tx.s(R.string.music_start), style = MaterialTheme.typography.titleSmall, color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MusicControl.last?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The cover, which opens the music app. */
@Composable
private fun CoverButton(p: Playing, env: PieceEnv, ink: MusicInk, modifier: Modifier) {
    val item = CompanionItem.Music(MusicDo.Open)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.then(if (env.lit(item)) Modifier.border(2.5.dp, ink.mark, shape).padding(4.dp) else Modifier)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { env.tap(item) }.semantics { contentDescription = Tx.s(R.string.music_title) },
    ) { Song(p, Modifier.fillMaxSize()) { AlbumCover(it, Modifier.fillMaxSize()) } }
}

/**
 * The music piece. "card": on the look's card. "open": the same with nothing under it. "cover": the cover is the ground,
 * darkened as far as white words need.
 */
@Composable
internal fun MusicPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val now = if (env.sample != null) sampleSong(env.sample.track) else Album.now
    val size = MusicSize.of(p.w, p.h)
    val plain = MusicInk(t.text, t.muted, t.accent)
    if (now == null) { MusicGround(p.style, env) { MusicStart(plain, env.lit(CompanionItem.Music(MusicDo.Start)), Modifier.fillMaxSize()) { env.tap(CompanionItem.Music(MusicDo.Start)) } }; return }
    if (p.style == "cover") {
        val white = MusicInk(Color.White, Color.White.copy(alpha = 0.86f), Color.White)
        Box(Modifier.fillMaxSize().clip(env.look.shape)) {
            Song(now, Modifier.fillMaxSize()) { s ->
                Box(Modifier.fillMaxSize()) {
                    AlbumCover(s, Modifier.fillMaxSize())
                    Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = if (size == MusicSize.Tile || size == MusicSize.Row) 0.6f else 0.45f), 1f to Color.Black.copy(alpha = 0.72f))))
                }
            }
            // Previous reaches out past the words by 17: its highlight stays on the piece.
            val side = if (size == MusicSize.Middle || size == MusicSize.Large) 20.dp else 12.dp
            Box(Modifier.fillMaxSize().padding(side, 12.dp)) { MusicFace(now, size, p.h, env, white, cover = false) }
        }
    } else MusicGround(p.style, env) { MusicFace(now, size, p.h, env, plain, cover = true) }
}

/** The song of a drawing in the studio: one of Tandem's own. */
private fun sampleSong(title: String?): Playing = (Tracks.songs.firstOrNull { it.title == title } ?: Tracks.songs.first()).let { Playing(it.title, "Tandem", "", null, it.id, true, 0) }

@Composable
private fun MusicGround(style: String?, env: PieceEnv, content: @Composable () -> Unit) =
    if (style == "open") Box(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)) { content() } else Card(env) { content() }

/** What stands on the piece at [size], [high] squares high. [cover]: the cover has a place of its own; else a press on the words opens the app. */
@Composable
private fun MusicFace(p: Playing, size: MusicSize, high: Int, env: PieceEnv, ink: MusicInk, cover: Boolean) {
    val open = CompanionItem.Music(MusicDo.Open)
    val words: @Composable (Modifier, Boolean) -> Unit = { m, big ->
        // The words stand flush with the line and the signs under them; the highlight goes round them.
        Song(p, if (cover) m else m.ringed(env.lit(open), ink, 7.dp, fill = false).clickable(remember { MutableInteractionSource() }, null) { env.tap(open) }.padding(vertical = 6.dp), Alignment.BottomStart) {
            SongWords(it, ink, big = big, album = size == MusicSize.Middle || size == MusicSize.Large)
        }
    }
    val button: @Composable (MusicDo) -> Unit = { d -> CompanionItem.Music(d).let { i -> MusicButton(d, p.playing, ink, env.lit(i)) { env.tap(i) } } }
    when (size) {
        MusicSize.Tile -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val toggle: @Composable (MusicInk) -> Unit = { on -> CompanionItem.Music(MusicDo.Toggle).let { i -> MusicButton(MusicDo.Toggle, p.playing, on, env.lit(i)) { env.tap(i) } } }
            when {
                !cover -> { words(Modifier.align(Alignment.TopStart).fillMaxWidth(), false); Box(Modifier.align(Alignment.BottomEnd)) { toggle(ink) } }
                // Room beside the cover: the button stands there, on the piece itself.
                maxWidth >= maxHeight + 52.dp -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    CoverButton(p, env, ink, Modifier.fillMaxHeight().aspectRatio(1f, true))
                    Box(Modifier.weight(1f), Alignment.Center) { toggle(ink) }
                }
                // On the cover's own corner it needs a ground to be seen on.
                else -> Box(Modifier.align(Alignment.Center).size(minOf(maxWidth, maxHeight))) {
                    CoverButton(p, env, ink, Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.6f))) { toggle(MusicInk(Color.White, Color.White, ink.mark)) }
                }
            }
        }
        MusicSize.Row -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (cover) CoverButton(p, env, ink, Modifier.fillMaxHeight().aspectRatio(1f, true))
            words(Modifier.weight(1f).padding(horizontal = if (cover) 12.dp else 0.dp), false)
            PlayerWay { button(MusicDo.Toggle); button(MusicDo.Next) }
        }
        MusicSize.Middle -> BoxWithConstraints(Modifier.fillMaxSize()) {
            // The cover gives way before a button does.
            val side = minOf(maxHeight, maxWidth - 16.dp - ButtonsWide)
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                if (cover) CoverButton(p, env, ink, Modifier.size(side))
                Beside(p, ink, words, button, big = false, Modifier.weight(1f))
            }
        }
        MusicSize.Large -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { val side = minOf(maxHeight, (maxWidth - 20.dp) * 0.42f); Row(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp), if (cover) Alignment.CenterVertically else Alignment.Bottom) {
                if (cover) CoverButton(p, env, ink, Modifier.size(side))
                BoxWithConstraints(Modifier.weight(1f)) {
                    // As many of the next as there is room for, whole or not at all.
                    val font = LocalDensity.current.fontScale
                    val room = ((maxHeight - 66.dp - 100.dp * font) / (21.dp * font)).toInt().coerceIn(0, 2)
                    Column {
                        Beside(p, ink, words, button, big = true, Modifier.fillMaxWidth())
                        val next = if (env.sample == null && room > 0) Album.coming(room) else emptyList()
                        // The song that goes keeps its own list until it is gone: near an album's end the next one's is shorter.
                        Song(p) { s ->
                            val its = remember { arrayOf(next) }
                            if (s.song == p.song) its[0] = next
                            if (its[0].isNotEmpty()) Column(Modifier.padding(top = 4.dp)) {
                                Text(Tx.s(R.string.music_coming), style = MaterialTheme.typography.labelMedium, color = ink.quiet, maxLines = 1)
                                for (n in its[0]) Text(n.own?.title ?: n.tune!!.title, style = MaterialTheme.typography.labelLarge, color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            } }
            MusicLevels(CompanionNav.levels(high, env.sample == null && GameMix.offered), ink) { env.lit(CompanionItem.Music(it)) }
        }
    }
}

/** Three buttons beside each other. */
private val ButtonsWide = 144.dp

/** The song, its place and the three buttons, one under the other. */
@Composable
private fun Beside(p: Playing, ink: MusicInk, words: @Composable (Modifier, Boolean) -> Unit, button: @Composable (MusicDo) -> Unit, big: Boolean, modifier: Modifier) = Column(modifier) {
    words(Modifier.fillMaxWidth(), big)
    if (p.own == null) SongPlace(ink, Modifier.fillMaxWidth().padding(top = 8.dp))
    // The signs stand where the words do; the room for a finger reaches out past them.
    Box(Modifier.padding(top = 2.dp).offset(x = (-17).dp)) { PlayerWay { button(MusicDo.Previous); button(MusicDo.Toggle); button(MusicDo.Next) } }
}

