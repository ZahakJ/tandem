package io.github.zahakj.tandem.ui

import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.bottom.LookDials
import io.github.zahakj.tandem.bottom.Offer
import io.github.zahakj.tandem.bottom.PageEdit
import io.github.zahakj.tandem.bottom.BottomStore
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.widthIn
import coil.compose.AsyncImage
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NoteStore
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.OpenStyle
import io.github.zahakj.tandem.bottom.NoSets
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Squares
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.data.BarFacts
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.NoteFiles
import io.github.zahakj.tandem.monitor.HubItem
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.monitor.Readout
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.ZoneKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.wrapContentWidth
import android.content.Context
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import java.io.File
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * A page of squares on the bottom screen during a game (bottom/Bottom.kt): six across, five down, every piece in the
 * squares its data names, mirrored whole in a right-to-left language. It wears the setup's own theme, not the home's,
 * so nothing here reads Palette. A piece is drawn again only when what it shows changes: the time once a second, a
 * reading once a sample, the rest never.
 */

/** The room round the grid and between two pieces. */
private val Edge = 12.dp
private val Gap = 7.dp

/** The corners of what is pressed on the strip (the tabs, Close game): a button's, not a pill's. */
internal val StripCorner = AnswerCorner

/** The theme a setup wears, and how see-through its cards are over a picture. */
internal class BottomLook(
    val t: ThemeSpec, val glass: Float,
    /** A card's edge: "none", "line", "glow" or "pop". */
    val edge: String = "none",
    /** The type, when not the theme's own. */
    val font: androidx.compose.ui.text.font.FontFamily? = null,
    /** How every gauge is drawn ("arc", "ring", "needle", "blocks"); null: each piece's usual. */
    val dials: String? = null,
    /** How the frames graph is drawn ("bars", "line", "dots"); null: the piece's own. */
    val graph: String? = null,
    /** The colour of a card's edge; null: the accent (the words' colour, faint, for a line). */
    val edgeColour: Color? = null,
    /** What words lie on, when the look's colours were picked anew: small coloured words are corrected against it. */
    val under: Color? = null,
) {
    /** [c] for small words: as it is where it reads on the cards, else drawn towards the words' colour until it does. */
    fun ink(c: Color): Color {
        val on = under ?: return c
        var out = c
        repeat(6) { if (contrast(out, on) >= 4.5f) return out; out = lerp(out, t.text, 0.3f) }
        return t.text
    }

    val card: Color get() = t.card.copy(alpha = glass)
    val shape: RoundedCornerShape get() = RoundedCornerShape(t.corner.coerceIn(0f, 60f).dp)

    fun with(edge: String = this.edge, glass: Float = this.glass, font: androidx.compose.ui.text.font.FontFamily? = this.font, dials: String? = this.dials, graph: String? = this.graph, t: ThemeSpec = this.t) =
        BottomLook(t, glass, edge, font, dials, graph, edgeColour, under)

    companion object {
        /** The built-in theme a look begins from. */
        fun base(id: String): ThemeSpec = when {
            id == BottomIds.THEME_HOME -> Themes.live
            id == BottomIds.THEME_NIGHT -> Themes.byId("pastel-night")
            id.startsWith("tandem/") -> Themes.byId(id.removePrefix("tandem/"))
            else -> null
        } ?: Themes.live

        fun family(type: String?): androidx.compose.ui.text.font.FontFamily? = when (type) {
            "rounded" -> Nunito; "mono" -> androidx.compose.ui.text.font.FontFamily.Monospace; "serif" -> androidx.compose.ui.text.font.FontFamily.Serif
            else -> null
        }

        /** Words that read on [on]: [wanted] when it does, else the light or the dark that reads best. */
        fun readable(wanted: Color, on: Color): Color = if (contrast(wanted, on) >= 4.5f) wanted else readableOn(on).let { if (it == Color.White) Color(0xFFF6F3FF) else it }

        /**
         * The look of [whole]: its theme (one of Tandem's, or the player's own over the theme it began from) with what
         * the setup changes over it. Words are corrected to read on the cards, or on the background where cards are
         * see-through, whatever colours were picked.
         */
        fun of(whole: Whole): BottomLook {
            val ref = whole.look
            val own = BottomStore.theme(ref.theme)
            val v = LookDials.values(own, ref.over)
            val from = base(v[LookDials.BASE] ?: ref.theme)
            fun c(key: String): Color? = LookDials.colour(v[key])?.let { Color(it) }
            val glass = LookDials.glass(v[LookDials.GLASS]) ?: 1f
            val background = c("background") ?: from.background
            val card = c("card") ?: from.card
            // What the words lie on: the card, or mostly the background when the card is see-through.
            val under = if (glass >= 0.75f) card else lerp(background, card, glass)
            val picked = c("text")
            val text = readable(picked ?: from.text, under)
            val changed = picked != null || c("background") != null || c("card") != null || text != from.text
            val muted = if (!changed) from.muted else listOf(0.36f, 0.24f, 0.12f).map { lerp(text, under, it) }.firstOrNull { contrast(it, under) >= 4.5f } ?: text
            // A colour that words and gauges are drawn in must stand out from what it lies on: where the surfaces were
            // picked anew, it is drawn towards the words' colour until it does.
            val surfaces = c("background") != null || c("card") != null
            fun seen(colour: Color): Color {
                if (!surfaces && picked == null) return colour
                var out = colour
                repeat(5) { if (contrast(out, under) >= 2.6f) return out; out = lerp(out, text, 0.28f) }
                return out
            }
            val accent = seen(c("accent") ?: from.accent)
            val t = from.copy(
                background = background, backgroundDeep = if (c("background") == null) from.backgroundDeep else lerp(background, Color.Black, 0.3f),
                card = card, cardHigh = if (c("card") == null) from.cardHigh else lerp(card, text, 0.1f),
                text = text, muted = muted, accent = accent, onAccent = if (c("accent") == null) from.onAccent else readableOn(accent),
                mint = seen(c("mint") ?: from.mint), peach = seen(c("peach") ?: from.peach), lavender = seen(c("lavender") ?: from.lavender), sky = seen(c("sky") ?: from.sky), butter = seen(c("butter") ?: from.butter),
                corner = v[LookDials.CORNER]?.toFloatOrNull()?.coerceIn(0f, 60f) ?: from.corner, dark = background.luminance() < 0.45f,
            )
            return BottomLook(t, glass, v[LookDials.EDGE]?.takeIf { it in LookDials.EDGES } ?: "none", family(v[LookDials.TYPE]), v[LookDials.DIALS]?.takeIf { it in LookDials.DIAL_KINDS }, v[LookDials.GRAPH]?.takeIf { it in LookDials.GRAPHS }, c(LookDials.EDGE_COLOUR), under.takeIf { surfaces || picked != null })
        }
    }
}

/** The look's own type over what is drawn inside, where it has one. */
@Composable
internal fun LookScope(look: BottomLook, content: @Composable () -> Unit) {
    val family = look.font
    if (family == null) { content(); return }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val locale = io.github.zahakj.tandem.Lang.locale
    val type = remember(family, rtl, locale) { tandemTypography(androidx.compose.ui.text.intl.LocaleList(locale.toLanguageTag()), rtl, family) }
    MaterialTheme(typography = type, content = content)
}

/** What a piece is called. */
internal fun pieceTitle(p: Piece): String = when {
    p.kind == Kinds.STICKER -> Tx.s(R.string.bottom_make_sticker)
    else -> io.github.zahakj.tandem.bottom.OwnMake.idOf(p.kind)?.let { BottomStore.piece(it) }?.let(::ownTitle) ?: PageEdit.offer(p)?.let(::offerTitle) ?: p.kind.substringAfterLast('/')
}

/** What a piece of the player's is called: its name, or what it is. */
internal fun ownTitle(p: io.github.zahakj.tandem.bottom.OwnPiece): String = p.name ?: Tx.s(when (io.github.zahakj.tandem.bottom.OwnMake.kind(p)) {
    io.github.zahakj.tandem.bottom.OwnKinds.WORDS -> R.string.bottom_make_words; io.github.zahakj.tandem.bottom.OwnKinds.PICTURE -> R.string.bottom_piece_picture
    io.github.zahakj.tandem.bottom.OwnKinds.GROUP -> R.string.bottom_make_group
    else -> if (io.github.zahakj.tandem.bottom.OwnMake.face(p)?.face == "bar") R.string.bottom_make_bar else R.string.bottom_make_dial
})

internal fun offerTitle(o: Offer): String = Tx.s(when (o.id) {
    "captures" -> R.string.bottom_piece_captures; "latest" -> R.string.bottom_piece_latest; "bar" -> R.string.monitor_hub_controls
    "title" -> R.string.bottom_piece_title; "frames" -> R.string.bottom_piece_frames; "graph" -> R.string.bottom_piece_graph; "readings" -> R.string.bottom_piece_readings
    "clock" -> R.string.bottom_piece_clock; "battery" -> R.string.bottom_piece_battery; "playtime" -> R.string.bottom_piece_playtime; "notes" -> R.string.screens_comp_notes
    "picture" -> R.string.bottom_piece_picture; "trophies" -> R.string.apps_achievements_title; "pip" -> R.string.bottom_piece_pip; "logo" -> R.string.bottom_piece_logo
    "game" -> R.string.bottom_piece_game; "apps" -> R.string.bottom_piece_apps; "levels" -> R.string.bottom_piece_levels; "chips" -> R.string.bottom_piece_chips
    else -> R.string.bottom_piece_music
})

/** A gauge in the look's way: a three-quarter arc, a whole ring, a needle over a scale, or blocks. [share] null: the track alone. */
internal fun DrawScope.gauge(kind: String, share: Float?, color: Color, t: ThemeSpec, at: Offset, box: Size, w: Float) {
    val track = t.text.copy(alpha = 0.08f)
    when (kind) {
        "ring" -> {
            drawArc(track, -90f, 360f, false, at, box, style = Stroke(w))
            share?.let { drawArc(color, -90f, 360f * it, false, at, box, style = Stroke(w, cap = StrokeCap.Round)) }
        }
        // A scale over the upper half, lit as far as the needle from its hub points; the figure stands under the hub ([NeedleHub]).
        "needle" -> {
            val c = Offset(at.x + box.width / 2, at.y + box.height * NeedleHub)
            val r = box.width / 2
            val arc = Size(r * 2, r * 2)
            drawArc(track, 180f, 180f, false, Offset(c.x - r, c.y - r), arc, style = Stroke(w, cap = StrokeCap.Round))
            share?.coerceIn(0f, 1f)?.let {
                drawArc(color, 180f, 180f * it, false, Offset(c.x - r, c.y - r), arc, style = Stroke(w, cap = StrokeCap.Round))
                val a = Math.toRadians(180.0 + 180.0 * it)
                val along = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                val across = Offset(-along.y, along.x)
                val tip = c + along * (r - w * 1.3f)
                val foot = c - along * (w * 0.9f)
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    val wide = across * (w * 0.42f)
                    val thin = across * (w * 0.1f)
                    moveTo((foot + wide).x, (foot + wide).y); lineTo((tip + thin).x, (tip + thin).y)
                    lineTo((tip - thin).x, (tip - thin).y); lineTo((foot - wide).x, (foot - wide).y); close()
                }, t.text)
            }
            drawCircle(t.text, w * 0.62f, c)
        }
        "blocks" -> {
            val n = 12
            val sweep = 270f / n
            val lit = share?.let { (it * n).roundToInt() } ?: 0
            for (i in 0 until n) drawArc(if (i < lit) color else track, 135f + i * sweep + 3f, sweep - 6f, false, at, box, style = Stroke(w * 1.2f))
        }
        else -> {
            drawArc(track, 135f, 270f, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
            share?.takeIf { it > 0f }?.let { drawArc(color, 135f, 270f * it, false, at, box, style = Stroke(w, cap = StrokeCap.Round)) }
        }
    }
}

/** How far down its square a needle's hub is: the half circle over it, the figure under it. */
internal const val NeedleHub = 0.56f

/** A dial's colour: the look's accent, and a warm one only while its value means trouble. */
internal fun dialColour(t: ThemeSpec, trouble: Boolean): Color = if (trouble) t.peach else t.accent

/** A gradient's direction, as one of the three it is drawn in: across, slanted, down. */
internal fun groundTurn(angle: Int): Int = if (angle < 23) 0 else if (angle < 68) 45 else 90

/** The colours of a gradient: those picked, else a strong pair from the look's own. */
internal fun groundColours(b: Background, t: ThemeSpec): List<Color> =
    b.colours?.mapNotNull { LookDials.colour(it)?.let { c -> Color(c) } }?.takeIf { it.size >= 2 }
        ?: listOf(lerp(t.background, t.lavender, 0.5f), lerp(t.background, t.peach, 0.78f))

internal fun groundBrush(colours: List<Color>, angle: Int, size: Size): androidx.compose.ui.graphics.Brush {
    val end = when (groundTurn(angle)) { 0 -> Offset(size.width, 0f); 45 -> Offset(size.width, size.height); else -> Offset(0f, size.height) }
    return androidx.compose.ui.graphics.Brush.linearGradient(colours, Offset.Zero, end)
}

/** A GIF behind the page, small and at twelve pictures a second at most; still on its first picture when [plays] is off. */
@Composable
internal fun GifGround(file: File, frame: io.github.zahakj.tandem.data.ArtFrame?, plays: Boolean) {
    val read by androidx.compose.runtime.produceState<Pair<android.graphics.drawable.Drawable?, android.graphics.Bitmap?>?>(null, file, file.lastModified()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            fun small(d: android.graphics.ImageDecoder, info: android.graphics.ImageDecoder.ImageInfo) {
                val k = BottomPictures.GIF_SIDE / maxOf(info.size.width, info.size.height).toFloat()
                if (k < 1f) d.setTargetSize(maxOf(1, (info.size.width * k).toInt()), maxOf(1, (info.size.height * k).toInt()))
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val moving = runCatching { android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(file)) { d, info, _ -> small(d, info) } }.getOrNull()
            val first = runCatching { android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(file)) { d, info, _ -> small(d, info) } }.getOrNull()
            moving to first
        }
    }
    val moving = read?.first as? android.graphics.drawable.AnimatedImageDrawable
    val first = read?.second
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(moving, plays) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var last = 0L
        moving?.callback = object : android.graphics.drawable.Drawable.Callback {
            override fun invalidateDrawable(who: android.graphics.drawable.Drawable) {
                val now = android.os.SystemClock.uptimeMillis()
                if (now - last >= 80) { last = now; tick++ }
            }
            override fun scheduleDrawable(who: android.graphics.drawable.Drawable, what: Runnable, at: Long) { handler.postAtTime(what, who, at) }
            override fun unscheduleDrawable(who: android.graphics.drawable.Drawable, what: Runnable) { handler.removeCallbacks(what, who) }
        }
        if (plays) { moving?.let(MovingPictures::play); BottomPictures.playing.incrementAndGet() } else moving?.let(MovingPictures::rest)
        onDispose { if (plays) BottomPictures.playing.decrementAndGet(); moving?.let(MovingPictures::rest); moving?.callback = null; handler.removeCallbacksAndMessages(null) }
    }
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        tick
        val pw = (moving?.intrinsicWidth ?: first?.width ?: return@Canvas).toFloat()
        val ph = (moving?.intrinsicHeight ?: first?.height ?: return@Canvas).toFloat()
        val p = io.github.zahakj.tandem.data.Framing.place(frame ?: io.github.zahakj.tandem.data.ArtFrame(), pw, ph, size.width, size.height)
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save(); n.translate(p.left, p.top); n.scale(p.width / pw, p.height / ph)
            if (plays && moving != null) { moving.setBounds(0, 0, pw.toInt(), ph.toInt()); moving.draw(n) }
            else first?.let { n.drawBitmap(it, 0f, 0f, null) }
            n.restore()
        }
    }
}

/**
 * Where a piece of today's companion lies on the classic face, in the grid's own space ([top]: how far the grid starts
 * below the top of the page): where it glides from on its first change. Null for a piece the classic face has not.
 */
private fun classicPlace(p: Piece, wide: Dp, high: Dp, top: Dp): List<Dp>? = when {
    p.kind == Kinds.TITLE -> listOf(0.dp, 56.dp - top, wide, 64.dp)
    p.kind == Kinds.BUTTONS && p.dial("set") == "game" -> listOf(0.dp, 132.dp - top, wide, 118.dp)
    p.kind == Kinds.BUTTONS && p.dial("set") == "apps" -> listOf(0.dp, 252.dp - top, wide, 108.dp)
    p.kind == Kinds.BUTTONS && p.dial("set") == "levels" -> listOf(0.dp, high - 58.dp, wide, 56.dp)
    else -> null
}

/** One of the device's switches as a page shows it: its place among the Monitor's chips, its name and what it is set to. */
internal class ChipLook(val index: Int, val name: String, val word: String, val glyph: Glyph = Glyph.Chart)

/** What a drawing of a page shows where no game is there to ask: made-up notes, trophies, days and readings over time. */
internal class PieceSample(val notes: List<String>, val trophies: RetroAchievements.Progress?, val days: LongArray, val history: List<Pair<Float?, Float?>>, /** The track the music piece shows; null: the one that plays now. */ val track: String? = null)

/** What the pieces of a page draw from, gathered once by the face that holds the page. */
internal class PieceEnv(
    val info: CompanionInfo, val ctx: Context, val look: BottomLook, val now: Long,
    val snap: Snapshot?, val readout: Readout?, val face: PipFace?, val steady: SteadyClock,
    val tools: List<CompanionTool>, val apps: List<String>, val canClose: Boolean, val levels: CompanionLevels,
    val lit: (CompanionItem) -> Boolean, val tap: (CompanionItem) -> Unit,
    /** The piece that says what is missing when the device gives no frames: the first that would show them. */
    val says: String?,
    val armed: Boolean = false, val labels: Map<String, String> = emptyMap(), val chips: List<ChipLook> = emptyList(),
    val sample: PieceSample? = null,
    /** The piece the editor is on: a line is drawn round it. Not null (if only "") while a page is being arranged. */
    val marked: String? = null,
    /** A piece is in hand: the squares show as faint guides. */
    val held: Boolean = false,
    /** A finger on the page while it is arranged. */
    val touch: PieceTouch? = null,
    /** Drawn over each piece, in its place (the editor's highlight). */
    val over: (@Composable androidx.compose.foundation.layout.BoxScope.(Piece) -> Unit)? = null,
    /** The page was today's companion a moment ago: its pieces glide in from where they lay there. */
    val fromClassic: Boolean = false,
    /** A drawing in the editor that should move though no game runs (a GIF behind the page). */
    val lively: Boolean = false,
    /** Which screens show the game, in a word; null where the device can't change that. */
    val screens: String? = null,
) {
    /** The same, in another look (a fixed preview of one dial, a page in the colours of the game's art). */
    fun with(look: BottomLook) = PieceEnv(info, ctx, look, now, snap, readout, face, steady, tools, apps, canClose, levels, lit, tap, says, armed, labels, chips, sample, marked, held, touch, over, fromClassic, lively, screens)

    /** Changes when the clock or anything the device reports does: the second, the frames, the levels. */
    val readings: Long get() = now xor (System.identityHashCode(snap).toLong() shl 16) xor (System.identityHashCode(readout).toLong() shl 32) xor (System.identityHashCode(levels).toLong() shl 8)

    /** Frames are being counted for the game in front. */
    val timed: Boolean get() = readout != null && snap != null && snap.at != 0L && snap.timed
}

/** The name of a page that came with one of Tandem's setups, among other pages: the setup's ("Tuner", "Trophies"). */
private fun tandemPage(id: String): String? = id.removePrefix("tandem/").substringBefore('/').takeIf { id.startsWith("tandem/") && it in setOf("tuner", "desk", "night", "frame", "trophies", "cosy", "play") }
    ?.let { InGameStudio.name(io.github.zahakj.tandem.bottom.Setup(id = "tandem/$it")) }

/** The tabs' names for [faces]: a page's own, else Companion, numbered from the second on. */
internal fun faceNames(faces: List<Page>): List<String> {
    // A page keeps one name whatever is on it: the player's, the name it came with from Tandem, or its number; today's
    // companion and a page alone are the Companion.
    val names = faces.mapIndexed { i, p ->
        p.name?.takeIf { it.isNotBlank() } ?: if (p.id == BottomIds.PAGE_OPEN_MONITOR) Tx.s(R.string.screens_panel_monitor) else if (p.classic || p.id == BottomIds.PAGE_PLAY || faces.size == 1) Tx.s(R.string.screens_tab_companion) else tandemPage(p.id) ?: Tx.s(R.string.bottom_ingame_page_n, i + 1)
    }
    // No two tabs read the same: a name met again takes its page's number.
    val seen = HashSet<String>().apply { add(Tx.s(R.string.screens_panel_game)) }
    return names.mapIndexed { i, n -> if (seen.add(n)) n else (n + " " + (i + 1)).also { seen.add(it) } }
}

/**
 * The strip's tabs for [faces] with page [at] in view: the Game, then a tab a page when every page has a name (the
 * player's, or the one it came with); else one tab for them all, and the dots say which. Never "Page 2" in a game.
 * With each tab, the page it opens (-1: the game).
 */
internal class FaceTabs(val names: List<String>, val at: Int, val opens: List<Int>)

internal fun faceTabs(faces: List<Page>, at: Int): FaceTabs {
    val game = Tx.s(R.string.screens_panel_game)
    val named = faces.size > 1 && faces.all { !it.name.isNullOrBlank() || it.classic || it.id == BottomIds.PAGE_OPEN_MONITOR || tandemPage(it.id) != null }
    // The switch keeps to a width that leaves Close game whole: at most three tabs. With more pages than that, the
    // page in view is named beside the Game and the dots say where it lies among the others.
    return if (named && faces.size <= 2) FaceTabs(listOf(game) + faceNames(faces), at + 1, listOf(-1) + faces.indices)
    else if (named) FaceTabs(listOf(game, faceNames(faces).getOrElse(at) { Tx.s(R.string.screens_tab_companion) }), 1, listOf(-1, at))
    else FaceTabs(listOf(game, Tx.s(R.string.screens_tab_companion)), 1, listOf(-1, at))
}

/** A finger arranging a page: a tap and a drag, by squares (x from the start of the line). */
internal class PieceTouch(val tap: (Int, Int) -> Unit, val grab: (Int, Int) -> Unit, val drag: (Int, Int) -> Unit, val release: () -> Unit)

/**
 * One piece alone, small: drawn at the size its squares give on a real page and scaled to fit, so it is the piece
 * itself made small (the editor's offers).
 */
@Composable
internal fun PieceThumb(p: Piece, env: PieceEnv, modifier: Modifier = Modifier, own: io.github.zahakj.tandem.bottom.OwnPiece? = null) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = 84f * p.w + Gap.value * (p.w - 1)
        val h = 84f * p.h + Gap.value * (p.h - 1)
        val scale = minOf(maxWidth.value / w, maxHeight.value / h)
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(d.density * scale, d.fontScale), LocalContentColor provides env.look.t.text) {
            Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true).requiredSize(w.dp, h.dp)) { LookScope(env.look) { if (own != null) OwnPieceView(own, p, env) else PieceView(p, env) } }
        }
    }
}

/** A group's pieces as they sit together, small: the pieces themselves, scaled to fit. */
@Composable
internal fun GroupThumb(pieces: List<Piece>, env: PieceEnv, modifier: Modifier = Modifier) {
    val (gw, gh) = io.github.zahakj.tandem.bottom.OwnMake.span(pieces)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = 84f * gw + Gap.value * (gw - 1)
        val h = 84f * gh + Gap.value * (gh - 1)
        val scale = minOf(maxWidth.value / w, maxHeight.value / h)
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(d.density * scale, d.fontScale), LocalContentColor provides env.look.t.text) {
            Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true).requiredSize(w.dp, h.dp)) {
                LookScope(env.look) {
                    pieces.forEachIndexed { i, p ->
                        Box(Modifier.offset((p.x * (84f + Gap.value)).dp, (p.y * (84f + Gap.value)).dp).requiredSize((84f * p.w + Gap.value * (p.w - 1)).dp, (84f * p.h + Gap.value * (p.h - 1)).dp)) { PieceView(p.copy(id = "g$i"), env) }
                    }
                }
            }
        }
    }
}

/** The slim line over a page of squares: the pages as tabs and, where no piece closes the game, Close game. */
@Composable
internal fun BottomStrip(look: BottomLook, tabs: List<String>, at: Int, close: (@Composable () -> Unit)?, switch: Boolean = true, onTab: (Int) -> Unit) {
    val t = look.t
    Row(Modifier.fillMaxWidth().height(StripRoom).padding(start = 14.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // In a game the switch is drawn once over every page and the Game face (CompanionScreen.kt): here only its room.
        if (switch) SwitchTabs(tabs, at, look.card, t.accent, t.muted, onTab = onTab)
        Spacer(Modifier.weight(1f))
        close?.invoke()
    }
}

/** The room a page leaves at its top for the Game and Companion switch: the switch's own height and the air above it. */
internal val StripRoom = 50.dp

/**
 * The Game and Companion switch: the same place, size and icons on the Game face and on every page. Only the
 * highlight moves, sliding from the tab it was on. Laid out left to right in every language, as L1 and R1 are.
 */
@Composable
internal fun SwitchTabs(
    tabs: List<String>, at: Int, track: Color, on: Color, off: Color, first: Glyph = Glyph.Gamepad,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, onTab: (Int) -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val ground by androidx.compose.animation.animateColorAsState(track, androidx.compose.animation.core.tween(180), label = "switch-ground")
        val lit by androidx.compose.animation.animateColorAsState(on, androidx.compose.animation.core.tween(180), label = "switch-lit")
        // Where each tab lies in the row, as laid out; the highlight slides between them. Only a change of tab moves it: with the
        // row itself (L1 beside it comes or goes) and the first time it is simply there.
        val left = remember { androidx.compose.runtime.mutableStateMapOf<Int, Float>() }
        val wide = remember { androidx.compose.runtime.mutableStateMapOf<Int, Float>() }
        val spot by androidx.compose.animation.core.animateFloatAsState(at.toFloat(), androidx.compose.animation.core.tween<Float>(180), label = "switch-at")
        fun between(of: Map<Int, Float>): Float {
            val a = spot.toInt()
            val from = of[a] ?: return of[at] ?: 0f
            return from + ((of[a + 1] ?: from) - from) * (spot - a)
        }
        Row(
            Modifier.clip(RoundedCornerShape(StripCorner + 3.dp)).background(ground).padding(3.dp)
                .drawBehind {
                    val w = between(wide)
                    if (w > 0f) drawRoundRect(
                        lit.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(between(left), 0f), androidx.compose.ui.geometry.Size(w, size.height),
                        androidx.compose.ui.geometry.CornerRadius(StripCorner.toPx()),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lead?.invoke()
            tabs.forEachIndexed { i, name ->
                val here = i == at
                Row(
                    Modifier.onGloballyPositioned { c -> left[i] = c.positionInParent().x; wide[i] = c.size.width.toFloat() }
                        .clip(RoundedCornerShape(StripCorner)).onlyTouched().clickable { onTab(i) }.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(16.dp)) { GlyphIcon(if (i == 0) first else Glyph.Pip, if (here) lit else off) }
                    Spacer(Modifier.width(6.dp))
                    // A long name of the player's ends in dots; the switch never grows past its share of the line (two tabs have more of it).
                    Text(name, Modifier.widthIn(max = if (tabs.size <= 2) 176.dp else 104.dp), style = MaterialTheme.typography.labelLarge, color = if (here) lit else off, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            trail?.invoke()
        }
    }
}

/**
 * A sideways swipe between the stops of the bottom screen (the Game face, then the setup's pages): [step] gets -1
 * towards the Game face and +1 away from it, whichever way the language reads.
 */
@Composable
internal fun Modifier.pageSwipe(step: (Int) -> Unit): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val go = rememberUpdatedState(step)
    return pointerInput(rtl) {
        var moved = 0f
        detectHorizontalDragGestures(onDragStart = { moved = 0f }, onHorizontalDrag = { _, d -> moved += d }, onDragEnd = {
            val far = 56.dp.toPx()
            if (moved > far) go.value(if (rtl) 1 else -1) else if (moved < -far) go.value(if (rtl) -1 else 1)
        })
    }
}

/** The stops as small dots at the foot, the one in view lit. */
@Composable
internal fun StopDots(look: BottomLook, stops: Int, at: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until stops) Box(Modifier.padding(horizontal = 3.dp).size(if (i == at) 6.dp else 4.dp).clip(CircleShape).background(if (i == at) look.t.text.copy(alpha = 0.85f) else look.t.text.copy(alpha = 0.28f)))
    }
}

/** What lies behind a setup's pages: its picture, GIF, grid or colors over the look's own background. One for all its pages. */
@Composable
internal fun SquaresGround(background: Background, env: PieceEnv, modifier: Modifier = Modifier) {
    val t = env.look.t
    Box(modifier.fillMaxSize().background(t.background)) {
        val moves = background.kind == "gif"
        val art = when (background.kind) {
            "art" -> (env.info.hero ?: env.info.box)?.let { File(it) }
            "picture", "gif" -> background.picture?.let { BottomPictures.file(env.ctx, it, moves) }?.takeIf { it.isFile }
            else -> null
        }
        if (art != null) {
            val frame = background.frame?.takeIf { it.size == 3 }?.let { io.github.zahakj.tandem.data.ArtFrame(it[0], it[1], it[2]).tidy() }
            if (moves) {
                // It moves while the game keeps its pace: three rough seconds still it, ten smooth ones bring it back.
                val low = env.snap?.lowFps
                val aim = env.readout?.target ?: env.snap?.refreshHz
                val rough = env.timed && low != null && aim != null && aim > 0f && low < aim * 0.8f
                var smooth by remember { mutableStateOf(true) }
                LaunchedEffect(rough) { if (rough) { kotlinx.coroutines.delay(3_000); smooth = false } else { if (!smooth) kotlinx.coroutines.delay(10_000); smooth = true } }
                // And only while the companion itself is awake: not dimmed, off, covered or in the background (its motion clock).
                val awake by remember(env.steady, env.lively) { androidx.compose.runtime.derivedStateOf { env.lively || env.steady.energy > 0.01f } }
                GifGround(art, frame, BottomPictures.plays(smooth, awake))
            } else if (frame != null) BoxWithConstraints(Modifier.fillMaxSize()) { FramedPicture(art, frame, constraints.maxWidth, constraints.maxHeight, Modifier.fillMaxSize()) }
            else AsyncImage(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // Dimmed towards the look's own background, so its words read; more where cards are see-through.
            val least = if (env.look.glass < 0.3f) 0.6f else if (env.look.glass < 0.75f) 0.5f else 0f
            Box(Modifier.fillMaxSize().background(t.background.copy(alpha = maxOf(background.dim ?: 0.25f, least).coerceIn(0f, 0.9f))))
        } else if (background.kind == "art") {
            // A game without art: the same wash of the accent as a picture's card without one, never a bare page.
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(t.accent.copy(alpha = 0.30f), t.accent.copy(alpha = 0.05f)))))
        } else if (background.kind == "grid") {
            // Faint lines, as on drawing paper: twelve squares across.
            val line = background.colours?.firstOrNull()?.let { LookDials.colour(it) }?.let { Color(it) } ?: lerp(t.background, t.text, 0.2f)
            Box(Modifier.fillMaxSize().drawBehind {
                val step = size.width / 12f
                var x = step
                while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()); x += step }
                var y = step
                while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += step }
            })
        } else if (background.kind == "gradient") {
            val all = groundColours(background, t)
            val angle = background.angle ?: 90
            Box(Modifier.fillMaxSize().drawBehind { drawRect(groundBrush(all, angle, size)) })
        }
    }
}

/**
 * A page of squares. [stops] is the Game face and the setup's pages, [at] the one in view (1 is the first page):
 * dots at the foot show them, and a swipe steps through them ([step]).
 */
@Composable
internal fun SquaresPage(
    page: Page, background: Background, env: PieceEnv, modifier: Modifier = Modifier, stops: Int = 0, at: Int = 1, step: ((Int) -> Unit)? = null,
    strip: (@Composable () -> Unit)? = null,
    /** False where the ground is drawn once behind all the pages (the companion): the page is then its pieces alone. */
    ground: Boolean = true,
) {
    val t = env.look.t
    Box(modifier.fillMaxSize().then(if (step != null) Modifier.pageSwipe(step) else Modifier)) {
        if (ground) SquaresGround(background, env)
        CompositionLocalProvider(LocalContentColor provides t.text) { LookScope(env.look) {
            Column(Modifier.fillMaxSize()) {
                strip?.invoke()
                val dots = stops > 1
                // The rows share whatever height the strip and the dots leave.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = Edge, end = Edge, bottom = if (dots) 3.dp else Edge, top = if (strip == null) Edge else 6.dp)) {
                    val cw = (maxWidth - Gap * 5) / 6
                    val ch = (maxHeight - Gap * 4) / 5
                    // A game without a set of trophies: the trophies' place shows its art, so the box beside it leaves
                    // (the same picture is not on a page three times). Asked once per game and remembered; until the first
                    // answer the pieces whose place hangs on it wait, then fade in once.
                    val covered = page.pieces.any { it.kind == Kinds.TROPHIES && it.w > 1 } && page.pieces.any { it.kind == Kinds.PICTURE && it.dial("of") == "box" }
                    // The answer hangs on the sign-in and on the game being hidden too: with either changed it is asked afresh.
                    val asked = env.info.key + "|" + RetroAchievements.enabled + "|" + remember(env.info.key) { io.github.zahakj.tandem.Privacy.isHiddenKey(env.info.key) }
                    var noSet by remember(asked, covered) { mutableStateOf(if (!covered) false else env.sample?.let { s -> (s.trophies?.total ?: 0) <= 0 } ?: NoSets.known(asked)) }
                    val waited = remember(asked, covered) { noSet == null }
                    LaunchedEffect(asked, covered) {
                        if (!covered || env.sample != null) return@LaunchedEffect
                        val none = (Libraries.byKey(env.info.key)?.let { g -> runCatching { RetroAchievements.stored(g) }.getOrNull() }?.total ?: 0) <= 0
                        NoSets.learn(asked, none); noSet = none
                    }
                    val boxes = if (covered) page.pieces.filter { it.kind == Kinds.PICTURE && it.dial("of") == "box" }.map { it.id }.toSet() else emptySet()
                    // A piece with nothing to show now gives its room to the one above it.
                    val out = if (env.marked != null) emptySet() else run {
                        val tools = CompanionTool.Notes in env.tools && page.pieces.any { it.kind == Kinds.BUTTONS && it.dial("set") == "game" }
                        val away = page.pieces.filter { gone(it, env, tools) }.map { it.id }.toMutableSet()
                        // The picture of a game that has none: a larger piece along its whole side takes the room
                        // (the notes beside it). With none there it stays, and says the game's name.
                        if (env.info.hero == null && env.info.box == null) for (q in page.pieces) {
                            if (q.kind == Kinds.PICTURE && (q.dial("of") ?: "art") == "art" && page.pieces.any { it.id !in away && it.h > 1 && it.kind != Kinds.STICKER && it.y == q.y && it.h == q.h && (it.x + it.w == q.x || q.x + q.w == it.x) }) away += q.id
                        }
                        away
                    }
                    val shown = if (env.marked != null) page.pieces else Squares.drawn(page.pieces, out, boxes, noSet)
                    val late = if (waited && env.marked == null) Squares.unsure(page.pieces, out, out + boxes) else emptySet()
                    // In hand: the squares, faintly.
                    if (env.held) for (y in 0 until 5) for (x in 0 until 6) {
                        Box(Modifier.offset(x = (cw + Gap) * x, y = (ch + Gap) * y).size(cw, ch).border(1.dp, t.text.copy(alpha = 0.16f), env.look.shape))
                    }
                    // A move may bring the pieces one by one (BottomMoves.kt): each has its turn, by reading order or from the middle.
                    val arrival = LocalArrival.current ?: WakeArrival.now
                    val order = if (arrival == null) emptyMap() else remember(shown) { shown.sortedWith(compareBy({ it.y }, { it.x })).mapIndexed { i, q -> q.id to i }.toMap() }
                    // A page being got ready out of sight has its pieces put in a few at a time (BottomMoves.kt).
                    val warm = LocalWarm.current
                    // Out of sight or leaving, its pieces keep the readings they had: nothing is worked out for a page
                    // nobody sees. Turned to, they take today's a few pieces a frame, from the top (BottomMoves.kt).
                    val live = LocalLive.current
                    val kept = remember { arrayOf(env) }
                    // In view, a new second or new readings are taken the same way: a few pieces a frame. A press
                    // or anything else reaches every piece at once.
                    val spread = remember { Spread(env.readings) }
                    var took by remember { androidx.compose.runtime.mutableIntStateOf(Int.MAX_VALUE) }
                    took = spread.next(live, took, LocalSpread.current, env.readings)
                    if (spread.settled) kept[0] = env
                    val taking = took != Int.MAX_VALUE
                    LaunchedEffect(taking) {
                        if (!taking) return@LaunchedEffect
                        while (took < shown.size) { androidx.compose.runtime.withFrameNanos { }; if (took == Int.MAX_VALUE) return@LaunchedEffect; took += LIVE_STEP }
                        took = Int.MAX_VALUE
                    }
                    val have = minOf(live, took)
                    val main = remember(shown) { shown.filter { it.kind != Kinds.STICKER }.maxByOrNull { it.w * it.h }?.id }
                    val named = remember(shown) { shown.any { it.kind == Kinds.TITLE } }
                    for (p in if (warm >= shown.size) shown else shown.take(warm)) key(p.id) {
                        val mine = if (have == Int.MAX_VALUE || shown.indexOf(p) < have) env else kept[0]
                        // Being arranged, a piece glides to its new squares; in a game it is simply there.
                        val gx = (cw + Gap) * p.x
                        val gy = (ch + Gap) * p.y
                        val gw = cw * p.w + Gap * (p.w - 1)
                        val gh = ch * p.h + Gap * (p.h - 1)
                        val place = if (env.marked == null) Modifier.offset(x = gx, y = gy).size(gw, gh) else {
                            val glide = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.82f, stiffness = if (env.fromClassic) 180f else 420f)
                            // Today's companion put on the grid: each piece starts where it lay on the classic face.
                            val first = remember { if (env.fromClassic) classicPlace(p, maxWidth, maxHeight, if (strip == null) Edge else StripRoom + 6.dp) else null }
                            var there by remember { mutableStateOf(first == null) }
                            LaunchedEffect(Unit) { there = true }
                            val now = if (there || first == null) listOf(gx, gy, gw, gh) else first
                            val ax by androidx.compose.animation.core.animateDpAsState(now[0], glide, label = "piece-x")
                            val ay by androidx.compose.animation.core.animateDpAsState(now[1], glide, label = "piece-y")
                            val aw by androidx.compose.animation.core.animateDpAsState(now[2], glide, label = "piece-w")
                            val ah by androidx.compose.animation.core.animateDpAsState(now[3], glide, label = "piece-h")
                            Modifier.offset(x = ax, y = ay).size(aw, ah)
                        }
                        // The piece in hand passes over the others.
                        // The piece in hand passes over the others; stickers lie over all of them.
                        val far = if (arrival == null) 0f else (kotlin.math.hypot(p.x + p.w / 2f - 3f, p.y + p.h / 2f - 2.5f) / 3.9f).coerceIn(0f, 1f)
                        val fade = if (p.id in late) { val a = remember { androidx.compose.animation.core.Animatable(0f) }; LaunchedEffect(Unit) { a.animateTo(1f, androidx.compose.animation.core.tween(180)) }; Modifier.alpha(a.value) } else Modifier
                        Box(place.then(fade).then(if (env.marked == p.id) Modifier.zIndex(3f) else if (p.kind == Kinds.STICKER) Modifier.zIndex(2f) else Modifier).pieceArrives(arrival, order[p.id] ?: 0, shown.size, far).testTag("piece")) {
                            androidx.compose.runtime.CompositionLocalProvider(LocalCardGround provides (if (background.kind == "grid") t.background else null), LocalMain provides (p.id == main), LocalNamed provides named) { PieceView(p, mine) }
                            // The editor's highlight: a clear line round the whole piece; in hand, the look's own colour.
                            if (env.marked == p.id) Box(Modifier.fillMaxSize().border(if (env.held) 4.dp else 3.dp, Palette.Mint, env.look.shape).background(Palette.Mint.copy(alpha = if (env.held) 0.16f else 0.05f), env.look.shape))
                            env.over?.invoke(this, p)
                        }
                    }
                    env.touch?.let { touch ->
                        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                        val sx = with(LocalDensity.current) { (cw + Gap).toPx() }
                        val sy = with(LocalDensity.current) { (ch + Gap).toPx() }
                        fun cell(o: Offset): Pair<Int, Int> = (o.x / sx).toInt().coerceIn(0, 5).let { if (rtl) 5 - it else it } to (o.y / sy).toInt().coerceIn(0, 4)
                        Box(
                            Modifier.fillMaxSize()
                                .pointerInput(touch, sx, sy, rtl) { detectTapGestures { o -> cell(o).let { touch.tap(it.first, it.second) } } }
                                .pointerInput(touch, sx, sy, rtl) {
                                    var last: Pair<Int, Int>? = null
                                    detectDragGestures(
                                        onDragStart = { o -> last = cell(o).also { touch.grab(it.first, it.second) } },
                                        onDragEnd = { touch.release() }, onDragCancel = { touch.release() },
                                    ) { change, _ ->
                                        change.consume()
                                        val c = cell(change.position)
                                        if (c != last) { last = c; touch.drag(c.first, c.second) }
                                    }
                                },
                        )
                    }
                }
                if (dots) { StopDots(env.look, stops, at); Spacer(Modifier.height(3.dp)) }
            }
        } }
    }
}

/** Which games have a note, as far as a page has asked: so an empty Notes piece is left out without being drawn first. */
private val hasNotes = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

/** Whether this game has no note yet (not known yet counts as none; read once, and again when a note is saved or removed). */
@Composable
private fun noNotes(env: PieceEnv): Boolean {
    env.sample?.let { return it.notes.isEmpty() }
    val info = env.info
    LaunchedEffect(info.key, io.github.zahakj.tandem.NoteStore.version) {
        hasNotes[info.key] = withContext(Dispatchers.IO) { runCatching { NoteFiles.notes(NoteStore.bookFor(info.key, info.title, info.system)).isNotEmpty() }.getOrDefault(false) }
    }
    return hasNotes[info.key] != true
}

/** Whether [p] has nothing to show now: a tag without frames, switches the device lacks. */
@Composable
private fun gone(p: Piece, env: PieceEnv, tools: Boolean): Boolean = when (p.kind) {
    // No note yet, and the game's buttons on the page open Notes: the empty card gives its room away.
    Kinds.NOTES -> tools && noNotes(env)
    // The box beside the screen art: with no box of its own it would be the same picture twice.
    Kinds.PICTURE -> p.dial("of") == "box" && (env.info.box == null || env.info.hero == null || env.info.box == env.info.hero)
    // Frames the device doesn't give: the piece is left out (the editor still shows it, and says what it needs).
    Kinds.FRAMES -> !env.timed && env.snap?.let { it.at != 0L && (p.style == "tag" || !it.access) } == true
    Kinds.GRAPH -> p.w == 1 && !env.timed && env.snap?.let { it.at != 0L && !it.access } == true
    Kinds.BUTTONS -> when (p.dial("set")) { "chips" -> env.chips.isEmpty(); "close" -> !env.canClose; else -> false }
    // One of the player's own that was deleted, or that has nothing to show now: no empty square in a game.
    else -> io.github.zahakj.tandem.bottom.OwnMake.idOf(p.kind)?.let { id -> BottomStore.piece(id)?.takeIf { io.github.zahakj.tandem.bottom.OwnMake.kind(it) != null }?.let { ownHasNothing(it, env) } ?: true } ?: false
}

@Composable
internal fun PieceView(p: Piece, env: PieceEnv) {
    if (isReading(p)) { OpenReading(p, env, still = !env.lively && env.sample != null); return }
    if (OpenStyle.has(p) && p.kind != Kinds.PIP) { OpenAlone(p, env); return }
    when (p.kind) {
        Kinds.TITLE -> TitlePiece(p, env)
        Kinds.LOGO -> LogoPiece(p, env)
        Kinds.BUTTONS -> ButtonsPiece(p, env)
        Kinds.FRAMES -> FramesPiece(p, env)
        Kinds.GRAPH -> GraphPiece(p, env)
        Kinds.READINGS -> ReadingsPiece(p, env)
        Kinds.PIP -> PipPiece(env, bare = p.style == OpenStyle.OPEN)
        Kinds.CLOCK -> ClockPiece(p, env)
        Kinds.BATTERY -> BatteryPiece(env)
        Kinds.PLAYTIME -> PlayTimePiece(p, env)
        Kinds.NOTES -> NotesPiece(p, env)
        Kinds.PICTURE -> PicturePiece(p, env)
        Kinds.TROPHIES -> TrophiesPiece(p, env)
        Kinds.MUSIC -> MusicPiece(p, env)
        Kinds.STICKER -> StickerPiece(p, env)
        // One of the player's own, when Tandem has it; a piece this Tandem can't draw keeps its place.
        else -> io.github.zahakj.tandem.bottom.OwnMake.idOf(p.kind)?.let { BottomStore.piece(it) }?.takeIf { io.github.zahakj.tandem.bottom.OwnMake.kind(it) != null }?.let { OwnPieceView(it, p, env) } ?: Box(Modifier.fillMaxSize().border(1.dp, env.look.t.text.copy(alpha = 0.14f), env.look.shape), contentAlignment = Alignment.Center) {
            // One of the player's own that was deleted: its place says so.
            if (io.github.zahakj.tandem.bottom.OwnMake.idOf(p.kind) != null && p.w > 1) ShrinkText(Tx.s(R.string.bottom_own_gone), MaterialTheme.typography.labelSmall, Modifier.padding(6.dp), maxLines = 2, minScale = 0.6f, color = env.look.t.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** A piece's card: the theme's card and corners, the highlight when the controller is on [item], a press when there is one. */
/** The page's own colour under every card when lines are drawn behind the page (a grid): they stay between the cards. */
private val LocalCardGround = androidx.compose.runtime.compositionLocalOf<Color?> { null }

/** The page's main piece, its largest: where a look draws an edge, it is whole on this one and faint on the others. */
private val LocalMain = androidx.compose.runtime.compositionLocalOf { true }

/** The page has the game's title on it: art that stands in for a piece carries no name of its own. */
private val LocalNamed = androidx.compose.runtime.compositionLocalOf { false }

/** Inside one ground shared by several small things (readings, switches, buttons): each is drawn without one of its own. */
private val LocalShared = androidx.compose.runtime.compositionLocalOf { false }

/** Small things side by side on one ground: one card for the lot, so a row of six reads as one piece, not six boxes. */
@Composable
private fun Together(env: PieceEnv, content: @Composable () -> Unit) {
    Card(env, pad = 3.dp) { CompositionLocalProvider(LocalShared provides true, content = content) }
}

/** What the picture tests ask of the drawing, off in the app: a figure wider than the room inside its ring is listed, and small texts laid out are counted. */
internal object BottomChecks {
    var on = false
    var laid = 0; private set

    fun laid() { if (on) laid++ }
    val tight = java.util.Collections.synchronizedList(mutableListOf<String>())
}

/**
 * Small words under or beside a figure, never smaller than they are read: the first of [words] that has room, or none.
 * What they name is said by the figure and its picture then.
 */
@Composable
internal fun SmallWords(words: List<String>, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelSmall, color: Color = Color.Unspecified, maxLines: Int = 1, textAlign: TextAlign = TextAlign.Start, modifier: Modifier = Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 4)
    val drawn = androidx.compose.material3.LocalTextStyle.current.merge(style)
    BoxWithConstraints(modifier) {
        val c = constraints
        val fits = remember(words, drawn, c.maxWidth, c.maxHeight, maxLines) {
            words.firstOrNull { said ->
                BottomChecks.laid()
                val whole = measurer.measure(said, drawn, maxLines = maxLines, constraints = androidx.compose.ui.unit.Constraints(maxWidth = c.maxWidth))
                // Broken between words only: each has the room by itself.
                !whole.hasVisualOverflow && whole.size.height <= c.maxHeight && (maxLines == 1 || said.split(' ').all { measurer.measure(it, drawn, maxLines = 1, softWrap = false).size.width <= c.maxWidth })
            }
        }
        if (fits != null) Text(fits, style = style, color = color, maxLines = maxLines, textAlign = textAlign, onTextLayout = { BottomChecks.laid() })
    }
}

/**
 * A figure inside a ring or under a needle: as large as [style] says, smaller when [room] across is less than it needs, or
 * than the widest of [like] needs: dials side by side write their figures in one size.
 */
@Composable
internal fun RingFigure(text: String, room: Dp, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified, like: List<String> = emptyList(), modifier: Modifier = Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val px = with(density) { room.toPx() }
    // Measured as it will be drawn: in the look's own type.
    val drawn = androidx.compose.material3.LocalTextStyle.current.merge(style)
    // Every digit is as wide as another ([Figures]), so only a longer or shorter value can change the size: with each new
    // reading a dial lays out its own figure and nothing else, as a game is running meanwhile.
    val shapes = (like + text).map { v -> v.map { if (it.isDigit()) '0' else it }.joinToString("") }.distinct().sorted()
    val size = remember(shapes, px, drawn, density) {
        RingSizes.of(listOf(shapes, px, drawn, density)) {
            fun wide(with: androidx.compose.ui.text.TextStyle) = shapes.maxOf { BottomChecks.laid(); measurer.measure(it, with, maxLines = 1, softWrap = false).size.width }
            val w = wide(drawn)
            if (w <= px || w == 0) null else {
                // Made smaller by what it is too wide, and once more if the smaller size still comes out a little over.
                val to = drawn.fontSize.value * px / w * 0.98f
                val again = wide(drawn.copy(fontSize = to.sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified))
                if (again > px) to * px / again * 0.96f else to
            }
        }
    }
    val fitted = if (size == null) style else style.copy(fontSize = size.sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
    Text(text, modifier, style = fitted, color = color, maxLines = 1, softWrap = false, onTextLayout = { BottomChecks.laid(); if (BottomChecks.on && it.size.width > px + 1f) BottomChecks.tight += text })
}

/** The sizes found for figures in dials, kept for the dials beside them as well; null where the style's own size fits. */
private object RingSizes {
    private const val MOST = 24
    private val kept = LinkedHashMap<Any, Float?>()

    @Synchronized fun of(key: Any, find: () -> Float?): Float? {
        if (key in kept) return kept[key]
        if (kept.size >= MOST) kept.remove(kept.keys.first())
        return find().also { kept[key] = it }
    }
}

@Composable
internal fun Card(env: PieceEnv, item: CompanionItem? = null, bare: Boolean = false, pad: Dp = 10.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = env.look.shape
    val ground = LocalCardGround.current
    val t = env.look.t
    val shared = LocalShared.current
    val main = LocalMain.current
    val edge = if (bare || shared) "none" else env.look.edge
    val rim = (env.look.edgeColour ?: t.accent).let { if (main) it else it.copy(alpha = it.alpha * 0.3f) }
    if (shared) {
        // On a shared ground: no card of its own, only the highlight and a press, a step in from the ground's corner.
        val inner = RoundedCornerShape(maxOf(t.corner.coerceIn(0f, 60f) - 3f, 0f).dp)
        Box(
            modifier.fillMaxSize().clip(inner)
                .then(if (item != null && env.lit(item)) Modifier.background(t.accent.copy(alpha = 0.12f)).border(2.5.dp, t.accent, inner) else Modifier)
                .then(if (item != null) Modifier.clickable { env.tap(item) } else Modifier).padding(maxOf(pad - 3.dp, 3.dp)),
        ) { content() }
        return
    }
    Box(
        modifier.fillMaxSize()
            // Pop: a hard shadow a step down and to the side, the card a step smaller to leave it room.
            .then(if (edge != "pop") Modifier else Modifier.drawBehind {
                val o = 4.dp.toPx()
                val r = minOf(t.corner.coerceIn(0f, 60f).dp.toPx(), (size.minDimension - o) / 2)
                drawRoundRect(rim, Offset(o, o), Size(size.width - o, size.height - o), androidx.compose.ui.geometry.CornerRadius(r))
            }.absolutePadding(right = 4.dp, bottom = 4.dp))
            .clip(shape).then(if (bare || ground == null) Modifier else Modifier.background(ground)).then(if (bare) Modifier else Modifier.background(if (edge == "pop") t.card.copy(alpha = maxOf(env.look.glass, 0.9f)) else env.look.card))
            .then(when (edge) {
                "line" -> Modifier.border(1.dp, (env.look.edgeColour?.copy(alpha = 0.85f) ?: t.text.copy(alpha = 0.3f)).let { if (main) it else it.copy(alpha = it.alpha * 0.4f) }, shape)
                "pop" -> Modifier.border(if (main) 2.dp else 1.dp, rim, shape)
                // Glow: the accent on the rim, fading inwards; drawn as lines, no blur. Only the main piece glows.
                "glow" -> Modifier.border(if (main) 1.5.dp else 1.dp, rim, shape).drawBehind {
                    if (!main) return@drawBehind
                    val r = t.corner.coerceIn(0f, 60f).dp.toPx()
                    for (i in 1..5) {
                        val inset = i * 1.5.dp.toPx()
                        if (size.minDimension <= inset * 2) break
                        drawRoundRect(rim.copy(alpha = 0.26f / i), Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), androidx.compose.ui.geometry.CornerRadius(maxOf(r - inset, 0f)), style = Stroke(1.5.dp.toPx()))
                    }
                }
                else -> Modifier
            })
            .then(if (item != null && env.lit(item)) Modifier.border(2.5.dp, env.look.t.accent, shape) else Modifier)
                        .then(if (item != null) Modifier.clickable { env.tap(item) } else Modifier).padding(pad)
            // Very round cards keep what lies in their corners clear of the curve: room at the sides, less on a small card.
            .then(if (t.corner <= 26f) Modifier else Modifier.layout { m, c ->
                val e = minOf((t.corner - 26f).coerceAtMost(34f) * 0.5f * density, c.maxWidth * 0.08f).roundToInt()
                val p = m.measure(c.offset(-2 * e, 0))
                layout(p.width + 2 * e, p.height) { p.place(e, 0) }
            }),
    ) { content() }
}

internal val Figures = "tnum"

/** Under words that lie on the art itself, so they read on a bright picture too. */
private val OnArt = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1.5f), 10f)

/** Under large digits that lie on the art itself: dark enough that they read on its brightest part (a sun, a sky). */
private val OnArtLarge = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 2f), 26f)

// ---- the game ----

@Composable
private fun TitlePiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val info = env.info
    Card(env) {
        val thumb = info.box ?: info.hero
        // A game without a picture shows the icon of its system, never a stand-in of Tandem's own.
        val system = if (thumb == null) Libraries.byId(info.systemId)?.platform else null
        // One square: the game's picture alone, no words to cut.
        if (p.w == 1) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (thumb != null) AsyncImage(File(thumb), null, Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                // No picture: the system's own icon; with none known, the name as small as it must be.
                else if (system != null) PlainSystemIcon(system, 40.dp)
                else ShrinkText(info.title, MaterialTheme.typography.labelLarge.forNames(), Modifier.padding(4.dp), maxLines = 4, minScale = 0.6f)
            }
            return@Card
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (thumb != null) AsyncImage(File(thumb), null, Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
            else if (system != null) PlainSystemIcon(system, 44.dp)
            if (thumb != null || system != null) Spacer(Modifier.width(10.dp))
            BoxWithConstraints(Modifier.weight(1f)) {
                // A long name takes two lines, smaller, before it is cut; a narrow piece says how long, not on what.
                val long = info.title.length * 9.5f > maxWidth.value
                val playing = Tx.s(R.string.screens_comp_playing, sessionText(env.now - info.start + info.earlier, seconds = true))
                fun wide(s: String) = s.sumOf { if (it.code >= 0x2E80) 12.0 else 6.6 }
                // Beside Close game there may be room for the time alone: whole, never cut in the middle.
                val under = when {
                    info.system.isNotEmpty() && wide(info.system + " · " + playing) <= maxWidth.value -> info.system + " · " + playing
                    wide(playing) <= maxWidth.value -> playing
                    else -> sessionText(env.now - info.start + info.earlier, seconds = true)
                }
                Column {
                    Text(
                        info.title, maxLines = if (long) 2 else 1, overflow = TextOverflow.Ellipsis,
                        style = (if (long) MaterialTheme.typography.titleSmall.copy(lineHeight = 17.sp) else MaterialTheme.typography.titleMedium).forNames(),
                    )
                    Text(under, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = Figures), color = env.look.ink(t.accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (env.canClose && Kinds.closesGame(p)) { Spacer(Modifier.width(8.dp)); CloseChip(env) }
        }
    }
}

/**
 * Close game, the same two presses as everywhere. On a page of squares, in every look: quiet in the look's own words
 * until it is pressed, then the look's color of closing behind "Again to close".
 */
@Composable
internal fun CloseChip(env: PieceEnv) {
    val t = env.look.t
    val shape = RoundedCornerShape(StripCorner)
    val armed = env.armed
    Text(
        Tx.s(if (armed) R.string.home_live_close_armed else R.string.screens_comp_close_game),
        Modifier.clip(shape).background(if (armed) t.peach.copy(alpha = 0.34f) else t.text.copy(alpha = 0.10f))
            .then(if (env.lit(CompanionItem.CloseGame)) Modifier.border(2.5.dp, t.accent, shape) else Modifier)
            .clickable { env.tap(CompanionItem.CloseGame) }.padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelMedium, color = if (armed) t.text else t.text.copy(alpha = 0.82f), maxLines = 1,
    )
}

@Composable
private fun LogoPiece(p: Piece, env: PieceEnv) {
    val logo = env.info.logo
    // The name starts where the page starts, whatever script it is in: at the right in a right-to-left language.
    val side = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        if (logo != null) AsyncImage(File(logo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
        // A small piece: the name as small as it must be to stay whole.
        else if (p.w == 1 || p.h == 1) ShrinkText(
            env.info.title, MaterialTheme.typography.titleMedium.forNames().copy(fontWeight = FontWeight.Black, shadow = OnArt), Modifier.padding(horizontal = 6.dp),
            maxLines = if (p.h == 1) 4 else 6, minScale = 0.5f, textAlign = side,
        )
        // On one line for as long as it can be, a little smaller before it breaks; large where the piece is.
        else ShrinkText(
            env.info.title, (if (p.w >= 4 && p.h >= 2) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineMedium).forNames().copy(fontWeight = FontWeight.Black, shadow = OnArt), Modifier.padding(horizontal = 10.dp),
            maxLines = 2, minScale = 0.7f, textAlign = side,
        )
    }
}

@Composable
private fun PicturePiece(p: Piece, env: PieceEnv) {
    // A picture of one's own lives in Tandem's files under its id; without one, the game's art.
    val own = p.dial("of")?.takeIf { it != "art" && BottomIds.fileSafe(it) }?.let { BottomPictures.file(env.ctx, it, false) }?.takeIf { it.isFile }
    val file = own ?: (if (p.dial("of") == "box") env.info.box ?: env.info.hero else env.info.hero ?: env.info.box)?.let(::File)
    // A game without art: its name and time played, never an empty card.
    if (file == null) { ArtCard(env); return }
    // A cover is shown whole, never cut through its name; the game's art fills its squares.
    // Its own shape with the look's corners, at the top of its room and in line with the cards beside and below.
    if (own == null && p.dial("of") == "box" && env.info.box != null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { AsyncImage(file, null, Modifier.clip(env.look.shape), contentScale = ContentScale.Fit) }; return }
    Box(Modifier.fillMaxSize().clip(env.look.shape).background(env.look.card)) { AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

// ---- the Monitor's ----

/** The game's art with the time played on it: what a piece shows when it has nothing of its own for this game. */
@Composable
internal fun ArtCard(env: PieceEnv, item: CompanionItem? = null, narrow: Boolean = false) {
    val t = env.look.t
    val info = env.info
    val file = (info.hero ?: info.box)?.let(::File)
    // The name stands once on a page: with the title beside it, the art is shown alone.
    val alone = file != null && LocalNamed.current
    Card(env, item, pad = 0.dp) {
        if (file != null) {
            AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (alone) return@Card
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))))
        }
        // No picture: a wash of the look's accent, so the card reads as the game's place and not as an empty box.
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(t.accent.copy(alpha = 0.30f), t.accent.copy(alpha = 0.05f)))))
        // One square wide: the picture alone; without one, the name as small as it must be.
        if (narrow) {
            if (file == null) ShrinkText(info.title, MaterialTheme.typography.labelLarge.forNames(), Modifier.padding(8.dp), maxLines = 4, minScale = 0.6f)
            return@Card
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
        // One square high: the name on one line, alone.
        val low = maxHeight < 110.dp
        // Under a picture the name lies along its foot; with no picture it is the card's middle, larger: no empty box.
        val plain = file == null && !low
        val roomy = plain && maxHeight > 300.dp && maxWidth > 300.dp
        Column(Modifier.fillMaxSize().padding(if (low) 8.dp else 12.dp), verticalArrangement = if (plain) Arrangement.Center else Arrangement.Bottom, horizontalAlignment = if (plain) Alignment.CenterHorizontally else Alignment.Start) {
            val on = if (file != null) Color.White else t.text
            Text(
                info.title, style = (if (roomy) MaterialTheme.typography.headlineLarge else if (plain) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).forNames().copy(fontWeight = FontWeight.Bold), color = on,
                maxLines = if (low) 1 else if (plain) 3 else 2, overflow = TextOverflow.Ellipsis, textAlign = if (plain) TextAlign.Center else TextAlign.Start,
            )
            val total = totalSeconds(info, env.now)
            if (!low) Text(
                if (total >= 60) Tx.s(R.string.screens_comp_in_total, formatPlayLong(total)) else Tx.s(R.string.screens_comp_playing, sessionText(env.now - info.start + info.earlier, seconds = true)),
                style = MaterialTheme.typography.labelMedium, color = on.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        }
    }
}

@Composable
private fun FramesPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val s = env.snap
    val r = env.readout.takeIf { env.timed }
    // Without frames the same room shows what the device does give: how busy the GPU is, or the screen's rate.
    val aim: Float?
    val color: Color
    val figure: String
    val under: String?
    val label: String
    val share: Float
    if (r != null) {
        aim = r.target ?: s?.refreshHz?.takeIf { it > 0f }
        color = if (r.stale) t.muted else dialColour(t, aim != null && r.fps < aim * 0.8f)
        figure = r.fps.roundToInt().toString()
        under = aim?.let { Tx.s(R.string.monitor_target, it.roundToInt().toString()) }
        label = Tx.s(if (r.game) R.string.monitor_game_fps else R.string.monitor_display_fps)
        share = if (aim != null && aim > 0f) (r.fps / aim).coerceIn(0f, 1f) else 0f
    } else {
        // A tag has no room for anything else: left out.
        if (p.style == "tag") return
        val gpu = s?.gpuBusy
        val hz = s?.refreshHz?.takeIf { it > 0f }
        when {
            gpu != null -> { figure = pct(gpu); under = null; label = Tx.s(R.string.monitor_gpu); share = gpu / 100f; color = t.accent }
            hz != null -> { figure = hz.roundToInt().toString(); under = null; label = Tx.s(R.string.monitor_hz, hz.roundToInt()).substringAfter(' ', Tx.s(R.string.monitor_hub_refresh)).trimEnd('\u2069'); share = 1f; color = t.accent }
            s == null || s.at == 0L -> { figure = ""; under = null; label = ""; share = 0f; color = t.muted }
            else -> { ArtCard(env, CompanionItem.Monitor); return }
        }
        aim = null
    }
    if (p.style == "tag") {
        // Inside its own squares: in one square the words are as small as they must be.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Row(Modifier.clip(RoundedCornerShape(StripCorner)).background(env.look.card).clickable { env.tap(CompanionItem.Monitor) }.padding(horizontal = if (p.w == 1) 7.dp else 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(if (p.w == 1) 5.dp else 7.dp))
                if (p.w == 1) ShrinkText(asOne(Tx.s(R.string.monitor_hub_target_fps, figure)), MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = Figures), maxLines = 1, minScale = 0.5f)
                else Text(asOne(Tx.s(R.string.monitor_hub_target_fps, figure)), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = Figures), maxLines = 1)
            }
        }
        return
    }
    Card(env, CompanionItem.Monitor) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (p.style == "dial") BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val d = minOf(maxWidth, maxHeight).value
                Canvas(Modifier.size(d.dp).padding(4.dp)) {
                    val w = size.minDimension * 0.085f
                    val box = Size(size.minDimension - w, size.minDimension - w)
                    val at = Offset((size.width - box.width) / 2, (size.height - box.height) / 2)
                    gauge(env.look.dials ?: "arc", share, color, t, at, box, w)
                }
                val needle = env.look.dials == "needle"
                Column(if (needle) Modifier.align(Alignment.BottomCenter) else Modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    val big = (d * (if (needle) 0.3f else 0.36f)).coerceIn(12f, 64f)
                    val figures = MaterialTheme.typography.displaySmall.copy(fontSize = big.sp, lineHeight = (big * 1.05f).sp, fontWeight = FontWeight.Bold, fontFeatureSettings = Figures)
                    RingFigure(asOne(figure), (d * 0.6f).dp, figures, like = listOf("00"))
                    // A small dial holds the figure alone, and one with a needle has the room under its hub for no more.
                    if (under != null && d >= 72f && !needle) SmallWords(listOf(under), color = t.muted)
                }
            // The words under it have their room first.
            } else if (p.w == 1) ShrinkText(asOne(figure), MaterialTheme.typography.displaySmall.copy(lineHeight = MaterialTheme.typography.displaySmall.fontSize * 1.05f, fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), Modifier.weight(1f, fill = false), maxLines = 1, minScale = 0.45f, color = env.look.ink(color))
            else Text(asOne(figure), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), color = env.look.ink(color), maxLines = 1)
            SmallWords(if (r != null) listOf(label, Tx.s(R.string.monitor_mini_display)) else listOf(label), color = t.muted)
        }
    }
}

/** GPU and heat as they were over the last minutes, kept while the page is up. */
@Composable
private fun history(env: PieceEnv): List<Pair<Float?, Float?>> {
    env.sample?.let { return it.history }
    val kept = remember { androidx.compose.runtime.mutableStateListOf<Pair<Float?, Float?>>() }
    val s = env.snap
    LaunchedEffect(s?.at) {
        if (s == null || s.at == 0L) return@LaunchedEffect
        kept.add(s.gpuBusy?.toFloat() to heat(s))
        if (kept.size > 90) kept.removeAt(0)
    }
    return kept
}

internal fun heat(s: Snapshot): Float? = listOfNotNull(s.temps[ZoneKind.Cpu], s.temps[ZoneKind.Gpu]).maxOrNull() ?: s.temps.values.maxOrNull()

@Composable
private fun GraphPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val s = env.snap
    if (s == null || s.at == 0L) { Card(env, CompanionItem.Monitor) {}; return }
    val ms = s.graph
    if (!env.timed || ms.isEmpty()) {
        // No frames to draw: GPU and heat over time, which need no Device access. With neither, the game's art.
        val past = history(env)
        val gpu = s.gpuBusy
        val hot = heat(s)
        if (gpu == null && hot == null) { ArtCard(env, CompanionItem.Monitor, narrow = p.w == 1); return }
        // The heat's line is quiet beside the GPU's until it is hot.
        val warmth = if (hot != null && hot >= HOT) t.peach else t.muted
        Card(env, CompanionItem.Monitor) {
            // One square, and this is where the page says what is missing: the sentence whole, and nothing else.
            if (p.w == 1 && env.marked != null && env.says == p.id && !s.access) {
                ShrinkText(Tx.s(R.string.bottom_needs_access), MaterialTheme.typography.labelMedium, maxLines = 5, minScale = 0.55f, color = t.muted)
                return@Card
            }
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (gpu != null) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(t.accent))
                        Spacer(Modifier.width(6.dp))
                        Text(Tx.s(R.string.monitor_gpu) + " " + asOne(pct(gpu)), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = Figures), maxLines = 1)
                        Spacer(Modifier.width(14.dp))
                    }
                    if (hot != null && (gpu == null || p.w > 1)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(warmth))
                        Spacer(Modifier.width(6.dp))
                        Text(Tx.s(R.string.monitor_heat) + " " + asOne(Tx.s(R.string.monitor_celsius, hot.roundToInt().toString())), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = Figures), maxLines = 1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    for (i in 1..3) drawLine(t.text.copy(alpha = 0.06f), Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1f)
                    fun line(of: (Pair<Float?, Float?>) -> Float?, color: Color, fill: Boolean) {
                        val pts = past.mapNotNull(of)
                        if (pts.isEmpty()) return
                        val n = maxOf(pts.size, 2)
                        val path = androidx.compose.ui.graphics.Path()
                        pts.forEachIndexed { i, v ->
                            val x = size.width * i / (n - 1)
                            val y = size.height * (1f - (v / 100f).coerceIn(0.02f, 1f))
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        if (pts.size == 1) path.lineTo(size.width, size.height * (1f - (pts[0] / 100f).coerceIn(0.02f, 1f)))
                        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                        if (fill) {
                            val last = if (pts.size == 1) size.width else size.width * (pts.size - 1) / (n - 1)
                            path.lineTo(last, size.height); path.lineTo(0f, size.height); path.close()
                            drawPath(path, color.copy(alpha = 0.12f))
                        }
                    }
                    line({ it.first }, t.accent, true)
                    line({ it.second }, warmth, false)
                }
                // What is missing, once on the page and small: frames need Device access. One quiet line under what the device does give.
                if (env.says == p.id && !s.access) {
                    Spacer(Modifier.height(4.dp))
                    Text(Tx.s(R.string.bottom_needs_access), style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        return
    }
    Card(env, CompanionItem.Monitor) {
        Column(Modifier.fillMaxSize()) {
            val aim = (env.readout?.target ?: s.target)?.takeIf { it > 0f }
            val beat = aim?.let { 1000f / it } ?: ms.average().toFloat()
            fun slow(i: Int) = ms[i] > beat * 1.5f
            // The word says what the graph shows: with late frames in it the pace is not called smooth, and where it is, a
            // single late one raises no alarm.
            val said = graphVerdict(s.verdict, ms.indices.count(::slow))
            val (words, _) = verdictText(said)
            val late = if (said.kind == io.github.zahakj.tandem.monitor.VerdictKind.Smooth) t.accent else t.peach
            // One square: the bars, and under them the verdict's colour beside the pace aimed at.
            val narrow = p.w == 1
            val r0 = env.readout
            // The frames as the piece's one large figure, the verdict quiet beside it: frames and graph as one thing.
            if (!narrow && p.dial("figure") == "on" && r0 != null) Row(verticalAlignment = Alignment.CenterVertically) {
                val pace = aim ?: s.refreshHz.takeIf { it > 0f }
                val color = if (r0.stale) t.muted else dialColour(t, pace != null && r0.fps < pace * 0.8f)
                Text(asOne(r0.fps.roundToInt().toString()), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), color = env.look.ink(color), maxLines = 1)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(Tx.s(if (r0.game) R.string.monitor_game_fps else R.string.monitor_display_fps), style = MaterialTheme.typography.labelMedium, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pace != null) Text(Tx.s(R.string.monitor_target, pace.roundToInt().toString()), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = Figures), color = t.muted, maxLines = 1)
                }
                Box(Modifier.size(7.dp).clip(CircleShape).background(verdictColor(said, t)))
                Spacer(Modifier.width(7.dp))
                Text(words, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            else if (!narrow) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(verdictColor(said, t)))
                Spacer(Modifier.width(7.dp))
                Text(words, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val r = env.readout
                if (r != null && aim != null && r.fps >= aim * 0.95f) Text(Tx.s(R.string.monitor_hub_on_pace), style = MaterialTheme.typography.labelMedium, color = env.look.ink(t.accent), maxLines = 1)
            }
            if (!narrow) Spacer(Modifier.height(6.dp))
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                // A frame on the beat fills half the height; one twice as long, all of it.
                val n = ms.size
                val step = size.width / n
                val bar = (step * 0.7f).coerceAtLeast(1f)
                drawLine(t.text.copy(alpha = 0.16f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                fun share(i: Int) = (ms[i] / (beat * 2f)).coerceIn(0.04f, 1f)
                when (env.look.graph ?: p.style) {
                    "line" -> {
                        val path = androidx.compose.ui.graphics.Path()
                        for (i in 0 until n) { val x = i * step + step / 2; val y = size.height * (1f - share(i)); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                        drawPath(path, t.accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                        for (i in 0 until n) if (slow(i)) drawCircle(late, 2.6.dp.toPx(), Offset(i * step + step / 2, size.height * (1f - share(i))))
                    }
                    "dots" -> {
                        // About forty dots across, each the slowest frame of its stretch, so a hitch is never skipped.
                        val by = maxOf(1, (n + 39) / 40)
                        val r = minOf(step * by * 0.34f, 3.2.dp.toPx())
                        for (from in 0 until n step by) {
                            val worst = (from until minOf(from + by, n)).maxByOrNull { ms[it] } ?: from
                            drawCircle(if (slow(worst)) late else t.accent, r, Offset((from + by / 2f) * step, Squares.dotY(size.height, r, share(worst))))
                        }
                    }
                    else -> for (i in 0 until n) drawRect(if (slow(i)) late else t.accent, Offset(i * step, size.height * (1f - share(i))), Size(bar, size.height * share(i)))
                }
            }
            if (narrow) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(verdictColor(said, t)))
                    Spacer(Modifier.width(6.dp))
                    val word = aim?.let { asOne(Tx.s(R.string.monitor_hub_target_fps, it.roundToInt().toString())) } ?: s.frames?.let { asOne(Tx.s(R.string.monitor_ms, String.format(Locale.ROOT, "%.1f", it.stdev))) }
                    if (word != null) SmallWords(listOf(word), MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = Figures), t.muted)
                }
            } else s.frames?.let { f ->
                Spacer(Modifier.height(4.dp))
                Row {
                    if (aim != null) Text(asOne(Tx.s(R.string.monitor_hub_target_fps, aim.roundToInt().toString())), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = Figures), color = t.muted, maxLines = 1)
                    else Spacer(Modifier.weight(1f))
                    Text(asOne(Tx.s(R.string.monitor_ms, String.format(Locale.ROOT, "%.1f", f.stdev))), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = Figures), color = t.muted, maxLines = 1)
                }
            }
        }
    }
}

/** What the piece says over a graph with [late] frames that missed their beat: more than one is not smooth. */
internal fun graphVerdict(v: io.github.zahakj.tandem.monitor.Verdict, late: Int): io.github.zahakj.tandem.monitor.Verdict =
    if (v.kind == io.github.zahakj.tandem.monitor.VerdictKind.Smooth && late > 1) v.copy(kind = io.github.zahakj.tandem.monitor.VerdictKind.Uneven) else v

private fun verdictColor(v: io.github.zahakj.tandem.monitor.Verdict, t: ThemeSpec): Color = when (v.kind) {
    io.github.zahakj.tandem.monitor.VerdictKind.Smooth -> t.accent
    io.github.zahakj.tandem.monitor.VerdictKind.Waiting, io.github.zahakj.tandem.monitor.VerdictKind.Paused, io.github.zahakj.tandem.monitor.VerdictKind.NoAccess -> t.muted
    else -> t.peach
}

/** From here (°C) a heat reading is drawn warm. */
private const val HOT = 80f

/** One reading as the pieces show it: its figure, its name, and how full its ring is. [widest]: the longest its figure gets, so its size stays as it changes. */
internal class Gauge(val value: String, val name: String, val share: Float, val color: Color, val widest: String = value)

/** The highest clock seen, where the device doesn't say its top one: the CPU ring's scale. */
private var topClock = 0L

/** [what] from [s], or null where this device doesn't give it: such a reading is left out, never drawn empty. */
internal fun reading(what: String, s: Snapshot, t: ThemeSpec): Gauge? {
    // Inside a ring a unit stands close to its figure.
    fun close(v: String) = asOne(v.filterNot { it == ' ' || it == '\u00A0' || it == '\u202F' })
    fun percent(name: Int, of: Int) = Gauge(close(pct(of)), Tx.s(name), of / 100f, t.accent, close(pct(100)))
    return when (what) {
        "gpu" -> s.gpuBusy?.let { percent(R.string.monitor_gpu, it) }
        "cpu" -> s.cores.mapNotNull { it.khz }.maxOrNull()?.let { khz ->
            // Against the top clock: what the device says, or the highest it has run at.
            topClock = maxOf(topClock, khz, s.cores.mapNotNull { it.maxKhz ?: it.capKhz }.maxOrNull() ?: 0L)
            Gauge(asOne(String.format(Locale.ROOT, "%.1f", khz / 1e6f)), Tx.s(R.string.monitor_cpu), khz.toFloat() / topClock, t.accent)
        }
        "heat" -> heat(s)?.let { Gauge(close(Tx.s(R.string.monitor_celsius, it.roundToInt().toString())), Tx.s(R.string.monitor_heat), (it / 100f).coerceIn(0f, 1f), dialColour(t, it >= HOT)) }
        "power" -> s.power?.let {
            // Whole watts from ten up, so the figure stays inside its ring. On the charger it is what comes in, and its name says so.
            fun watts(v: String) = close(Tx.s(R.string.monitor_watts, v))
            // Full on the charger nothing comes in any more: how full it is says more than 0.0 W.
            val level = s.battery
            if (it.charging && it.watts < 0.5f && level != null) percent(R.string.widgets_battery, level) else Gauge(
                watts(String.format(Locale.ROOT, if (it.watts >= 9.95f) "%.0f" else "%.1f", it.watts)), Tx.s(if (it.charging) R.string.widgets_battery_charging else R.string.monitor_power),
                (it.watts / if (it.charging) 30f else 15f).coerceIn(0f, 1f), t.accent, watts("0.0"),
            )
        }
        "memory" -> s.mem?.let { Gauge(close(Tx.size(it.available)), Tx.s(R.string.monitor_memory), it.usedFraction, dialColour(t, it.usedFraction >= 0.93f)) }
        "fan" -> s.fanPct?.let { percent(R.string.monitor_hub_fan, it) }
        else -> null
    }
}

/** The figure of a dial [d] across: inside its ring, or under its needle's hub, in one size with those beside it ([like]). */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DialFigure(env: PieceEnv, value: String, d: Float, like: List<String> = emptyList()) {
    val size = (d * 0.25f).coerceIn(9f, 26f)
    RingFigure(
        value, (d * 0.64f).dp, MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = Figures, fontSize = size.sp, lineHeight = (size * 1.1f).sp),
        like = like, modifier = if (env.look.dials == "needle") Modifier.align(Alignment.BottomCenter).padding(bottom = (d * 0.04f).dp) else Modifier,
    )
}

@Composable
private fun ReadingsPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val s = env.snap
    val shown = remember(s, p, t) { if (s == null || s.at == 0L) emptyList() else Kinds.reads(p).mapNotNull { reading(it, s, t) }.take(maxOf(1, (p.w * 1.2f).toInt())) }
    // What the device has shares the piece's width, as many as have room (one in one square, six in six); a device that gives nothing shows the game instead.
    if (shown.isEmpty()) { if (s == null || s.at == 0L) Card(env, CompanionItem.Monitor) {} else ArtCard(env, CompanionItem.Monitor); return }
    val like = shown.map { it.widest }
    Together(env) { BoxWithConstraints(Modifier.fillMaxSize()) {
        // The name stands right under its dial, the two in the middle of the height. Dials side by side leave each other air:
        // as much between them as past the first and the last.
        val gap = if (maxHeight < 90.dp) 0.dp else 4.dp
        val name = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() } + gap
        val n = shown.size
        val d = minOf((maxHeight - 6.dp - name).value, maxWidth.value / n * (if (n == 1) 0.94f else 0.76f), 104f).coerceAtLeast(0f)
        Row(Modifier.fillMaxSize().padding(horizontal = ((maxWidth.value - n * d) / (n + 1) / 2).coerceAtLeast(0f).dp)) {
            for (r in shown) Card(env, pad = 6.dp, modifier = Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize().clickable { env.tap(CompanionItem.Monitor) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(d.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                            val w = size.minDimension * 0.09f
                            val box = Size(size.minDimension - w, size.minDimension - w)
                            val at = Offset((size.width - box.width) / 2, (size.height - box.height) / 2)
                            gauge(env.look.dials ?: "ring", r.share.coerceIn(0.02f, 1f), r.color, t, at, box, w)
                        }
                        DialFigure(env, r.value, d, like)
                    }
                    SmallWords(listOf(r.name), color = t.muted, modifier = Modifier.padding(top = gap))
                }
            }
        }
    } }
}

@Composable
private fun PipPiece(env: PieceEnv, bare: Boolean = false) {
    val t = env.look.t
    val s = env.snap
    Card(env, CompanionItem.Monitor, bare = bare) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // In one square Pip stands alone: words would be cut.
        if (maxWidth < 104.dp) PipCompanion(minOf(40.dp, maxHeight), env.steady, cheer = { 0f }, face = env.face)
        else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            PipCompanion(40.dp, env.steady, cheer = { 0f }, face = env.face)
            Spacer(Modifier.width(10.dp))
            // How the game runs where frames are counted; else how long it has been played, which is always known.
            if (env.timed && s != null && s.timed) Text(verdictText(verdictSeen(s)).first, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            else Text(
                Tx.s(R.string.screens_comp_playing, sessionText(env.now - env.info.start + env.info.earlier, seconds = true)),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = Figures), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        }
    }
}

// ---- time ----

@Composable
private fun ClockPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val locale = io.github.zahakj.tandem.Lang.locale
    // Once a minute: the text is the same for sixty ticks.
    val minute = env.now / 60_000
    val time = remember(minute, locale) {
        java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(Tx.context)) "H:mm" else "h:mm", locale).format(Date(env.now))
    }
    val bare = p.style == "bare"
    Card(env, bare = bare, pad = if (bare) 0.dp else 10.dp) {
        if (p.style == "hands") {
            val cal = remember(minute) { java.util.Calendar.getInstance().apply { timeInMillis = env.now } }
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val r = size.minDimension / 2
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(t.text.copy(alpha = 0.06f), r, c)
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    drawCircle(t.muted, if (i % 3 == 0) r * 0.035f else r * 0.02f, Offset(c.x + (r * 0.84f * sin(a)).toFloat(), c.y - (r * 0.84f * cos(a)).toFloat()))
                }
                fun hand(turn: Double, len: Float, w: Float, color: Color) {
                    val a = Math.toRadians(turn * 360.0)
                    drawLine(color, c, Offset(c.x + (r * len * sin(a)).toFloat(), c.y - (r * len * cos(a)).toFloat()), w, StrokeCap.Round)
                }
                val m = cal.get(java.util.Calendar.MINUTE)
                hand((cal.get(java.util.Calendar.HOUR) + m / 60.0) / 12.0, 0.5f, r * 0.05f, t.text)
                hand(m / 60.0, 0.74f, r * 0.035f, t.accent)
                drawCircle(t.text, r * 0.045f, c)
            }
            return@Card
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val date = p.dial("date") == "on"
            // As tall as the piece allows, never wider than it.
            val size = minOf(maxHeight.value * (if (date) 0.56f else 0.62f), maxWidth.value / (time.length * 0.56f)).coerceAtLeast(14f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    asOne(time), maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp, fontWeight = if (bare && size > 60f) FontWeight.Light else FontWeight.Bold, fontFeatureSettings = Figures, shadow = if (bare) OnArtLarge else null),
                )
                if (date) Text(
                    remember(env.now / 3_600_000, locale) { java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(Date(env.now)) },
                    style = MaterialTheme.typography.titleSmall.copy(shadow = if (bare) OnArt else null), color = if (bare) t.text.copy(alpha = 0.85f) else t.muted, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayTimePiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val info = env.info
    val run = env.now - info.start + info.earlier
    Card(env) {
        if (p.style == "week") {
            val sessions = HomeStore.sessions
            val day = java.time.LocalDate.now()
            // The days before today from what is kept; today's has this run on top.
            val days = env.sample?.days ?: remember(sessions, day) { BarFacts.lastDays(sessions.filter { io.github.zahakj.tandem.Privacy.canShowKey(it.k) }, day, java.time.ZoneId.systemDefault()) }
            val today = days[6] + run / 1000
            val week = days.sum() + run / 1000
            Column(Modifier.fillMaxSize()) {
                if (p.w == 1) {
                    ShrinkText(formatPlayLong(week), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, minScale = 0.55f)
                    SmallWords(listOf(Tx.s(R.string.bar_stats_week_total)), color = t.muted)
                } else {
                Text(formatPlayLong(week), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                Text(Tx.s(R.string.bar_stats_week_total), style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1)
                }
                Spacer(Modifier.height(6.dp))
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    val top = maxOf(today, days.maxOrNull() ?: 0L, 1L).toFloat()
                    val step = size.width / 7
                    // A wide page keeps them bars: never wider than a finger's nail.
                    val w = minOf(step * 0.5f, 40.dp.toPx())
                    for (i in 0 until 7) {
                        val v = if (i == 6) today else days[i]
                        val h = (size.height * (v / top)).coerceAtLeast(w)
                        // One colour on the page: the look's accent, today a lighter step of it.
                        drawRoundRect(if (i == 6) lerp(t.accent, t.text, 0.55f) else t.accent.copy(alpha = 0.6f), Offset((if (rtl) 6 - i else i) * step + (step - w) / 2, size.height - h), Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2))
                    }
                }
            }
            return@Card
        }
        // One square: no clock mark, and the total on as many lines as it needs.
        if (p.w == 1) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                ShrinkText(sessionText(run, seconds = true), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), maxLines = 1, minScale = 0.6f)
                totalSeconds(info, env.now).takeIf { it >= 60 }?.let { SmallWords(listOf(Tx.s(R.string.screens_comp_in_total, formatPlayLong(it)), formatPlayLong(it)), color = t.muted, maxLines = 2) }
            }
            return@Card
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Clock, t.lavender) }
            Spacer(Modifier.width(9.dp))
            Column {
                Text(sessionText(run, seconds = true), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), maxLines = 1)
                totalSeconds(info, env.now).takeIf { it >= 60 }?.let {
                    Text(Tx.s(R.string.screens_comp_in_total, formatPlayLong(it)), style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BatteryPiece(env: PieceEnv) {
    val t = env.look.t
    // Read once a minute; the Monitor's own reading where the page has one.
    val read by produceState<Pair<Int, Boolean>?>(null, env.now / 60_000) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bm = env.ctx.getSystemService(BatteryManager::class.java)
                bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }?.let { it to bm.isCharging }
            }.getOrNull()
        } ?: value
    }
    val level = env.snap?.battery ?: read?.first
    val charging = env.snap?.power?.charging ?: read?.second ?: false
    // A device that doesn't say how full it is (none known): the clock's own room stays the game's.
    if (level == null) { if (read == null && env.snap == null) Card(env) {} else ArtCard(env); return }
    Card(env) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val d = minOf(maxWidth, maxHeight).value
            Box(Modifier.size(d.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.minDimension * 0.09f
                    val box = Size(size.minDimension - w, size.minDimension - w)
                    gauge(env.look.dials ?: "ring", level / 100f, dialColour(t, level <= 15 && !charging), t, Offset(w / 2, w / 2), box, w)
                }
                DialFigure(env, asOne(pct(level).filterNot { it == ' ' || it == '\u00A0' || it == '\u202F' }), d, listOf("00%"))
                // Its place is in the gap at the foot of the dial, clear of the figure; under a needle, after the figure.
                val place = if (env.look.dials == "needle") Modifier.align(Alignment.BottomEnd).padding(bottom = (d * 0.1f).dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = (d * 0.14f).dp)
                if (charging) Box(place.size((d * 0.16f).dp)) { GlyphIcon(Glyph.Bolt, t.accent) }
            }
        }
    }
}

// ---- things to do ----

private data class Tool(val item: CompanionItem, val label: String, val glyph: Glyph?, val color: Color, val app: String? = null)

@Composable
private fun ButtonsPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    // One tint for every mark of the piece, where the setup asks for it.
    val one = p.dial("tint") == "one"
    fun tint(c: Color) = if (one) t.accent else c
    when (p.dial("set")) {
        "levels" -> Together(env) { Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            val l = env.levels
            // One square holds one level, and its mark says which.
            if (p.w == 1) { Level(env, CompanionItem.Level(1), Glyph.Volume, "", if (l.volume >= 0) pct(l.volume * 100 / l.maxVolume) else null, if (l.volume >= 0) l.volume.toFloat() / l.maxVolume else null, tint(t.sky), Modifier.weight(1f)); return@Row }
            Level(env, CompanionItem.Level(0), Glyph.Dim, Tx.s(R.string.panels_quick_brightness), if (l.shown >= 0) pct(l.shown * 100 / SystemControls.BRIGHT_STEPS) else null, if (l.shown >= 0) l.shown.toFloat() / SystemControls.BRIGHT_STEPS else null, tint(t.butter), Modifier.weight(1f))
            Level(env, CompanionItem.Level(1), Glyph.Volume, Tx.s(R.string.panels_quick_volume), if (l.volume >= 0) pct(l.volume * 100 / l.maxVolume) else null, if (l.volume >= 0) l.volume.toFloat() / l.maxVolume else null, tint(t.sky), Modifier.weight(1f))
            Level(env, CompanionItem.Wifi, Glyph.Wifi, Tx.s(R.string.panels_quick_wifi), Tx.s(if (l.wifi) R.string.common_on else R.string.common_off), if (l.wifi) 1f else 0f, tint(t.mint), Modifier.weight(1f))
        } }
        "chips" -> {
            // The switches this device has; one that can't be read is left out and the others share its room.
            val chips = env.chips
            if (chips.isEmpty()) { Box(Modifier.fillMaxSize()); return }
            Together(env) { Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                for (chip in if (p.w == 1) chips.take(1) else chips) {
                    val name = chip.name
                    val word = chip.word
                    val i = chip.index
                    Card(env, CompanionItem.Chip(i), modifier = Modifier.weight(1f)) {
                        if (p.w == 1) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                            SmallWords(listOf(name), color = t.muted, maxLines = 2)
                            ShrinkText(asOne(word), MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = Figures), maxLines = 1, minScale = 0.55f)
                        }
                        else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(asOne(word), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = Figures), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Refresh, t.accent) }
                        }
                    }
                }
            } }
        }
        "close" -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (env.canClose) CloseChip(env) }
        "game", "apps" -> {
            val items = CompanionNav.items(p, env.canClose, env.tools, env.apps, 0)
            val tools = items.map { item ->
                when (item) {
                    is CompanionItem.Tool -> toolLook(item.tool).let { (label, _, glyph) ->
                        val color = when (item.tool) { CompanionTool.Screenshot, CompanionTool.Manual, CompanionTool.Achievements -> t.butter; CompanionTool.Clip -> t.peach; CompanionTool.GameScreen -> t.mint; else -> t.sky }
                        Tool(item, label, glyph, tint(color))
                    }
                    is CompanionItem.App -> Tool(item, env.labels[item.pkg] ?: item.pkg.substringAfterLast('.'), null, tint(t.lavender), item.pkg)
                    CompanionItem.AllApps -> Tool(item, Tx.s(R.string.home_dock_all_apps), Glyph.Grid, tint(t.lavender))
                    CompanionItem.EditApps -> Tool(item, Tx.s(R.string.screens_comp_choose), Glyph.Plus, tint(t.mint))
                    else -> Tool(item, Tx.s(R.string.screens_panel_monitor), Glyph.Chart, tint(t.sky))
                }
            }
            // A square each, row by row.
            Together(env) { Column(Modifier.fillMaxSize()) {
                for (line in tools.chunked(p.w.coerceAtLeast(1)).take(p.h)) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    for (tool in line) Card(env, tool.item, pad = 6.dp, modifier = Modifier.weight(1f)) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(tool.color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                                if (tool.app != null) AppIcon(tool.app, Modifier.size(24.dp)) else tool.glyph?.let { Box(Modifier.size(16.dp)) { GlyphIcon(it, tool.color) } }
                            }
                            Spacer(Modifier.height(5.dp))
                            if (p.w == 1) SmallWords(listOf(tool.label))
                            else Text(tool.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    // Several rows keep their columns; one row alone shares the width evenly.
                    if (tools.size > p.w) repeat(p.w - line.size) { Spacer(Modifier.weight(1f)) }
                }
            } }
        }
        else -> Box(Modifier.fillMaxSize().border(1.dp, t.text.copy(alpha = 0.14f), env.look.shape))
    }
}

@Composable
private fun Level(env: PieceEnv, item: CompanionItem, glyph: Glyph, name: String, value: String?, share: Float?, color: Color, modifier: Modifier) {
    val t = env.look.t
    Card(env, item, modifier = modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp)) { GlyphIcon(glyph, color) }
                Spacer(Modifier.width(6.dp))
                if (name.isNotEmpty()) Text(name, style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (value != null) Text(asOne(value), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), maxLines = 1)
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(t.text.copy(alpha = 0.08f))) {
                if (share != null && share > 0f) Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(color))
            }
        }
    }
}

@Composable
private fun NotesPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val info = env.info
    // The newest note of this game: its lines, read when the page opens.
    val lines by produceState(env.sample?.notes, info.key) {
        if (env.sample == null) value = withContext(Dispatchers.IO) {
            runCatching { NoteFiles.notes(NoteStore.bookFor(info.key, info.title, info.system)).firstOrNull()?.text?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("![") }?.take(12) }.getOrNull() ?: emptyList()
        }
    }
    Card(env, CompanionItem.Tool(CompanionTool.Notes)) {
        val l = lines ?: return@Card
        // No note yet: the whole piece is the way to write one.
        if (l.isEmpty() && p.w == 1) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(16.dp)) { GlyphIcon(Glyph.Pencil, t.butter) }
                Spacer(Modifier.height(4.dp))
                ShrinkText(Tx.s(R.string.bottom_notes_add), MaterialTheme.typography.labelMedium, maxLines = 2, minScale = 0.6f, textAlign = TextAlign.Center)
            }
            return@Card
        }
        // One square: the first line of the note, on as many lines as it needs.
        if (p.w == 1) {
            val first = l.first().let { if (it.startsWith("- [")) it.drop(5) else it.removePrefix("- ") }.trim()
            ShrinkText(first, MaterialTheme.typography.labelMedium, maxLines = 4, minScale = 0.6f)
            return@Card
        }
        if (l.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(t.butter.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Pencil, t.butter) } }
                Spacer(Modifier.height(8.dp))
                Text(Tx.s(R.string.bottom_notes_add), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            return@Card
        }
        // From the top, larger where the piece is roomy. A line that needs it goes on to a second line: dots only
        // where even two do not hold it, and no line is begun that the card has no room for.
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = maxHeight.value
        val roomy = high > 30 + l.size * 30
        val body = if (roomy) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall
        val rowHigh = body.lineHeight.value.takeIf { it > 0f && !it.isNaN() } ?: (if (roomy) 20f else 16f)
        val gap = if (roomy) 10f else 5f
        // About how many letters one line of this width holds, to know which notes will take two.
        val letters = ((maxWidth.value - 17f) / (body.fontSize.value * 0.56f)).toInt().coerceAtLeast(6)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap.dp, Alignment.Top)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Pencil, t.butter) }
                Spacer(Modifier.width(6.dp))
                Text(Tx.s(R.string.screens_comp_notes), style = MaterialTheme.typography.labelLarge, color = t.muted, maxLines = 1)
            }
            var left = high - 22f
            for (line in l) {
                val done = line.startsWith("- [x]", ignoreCase = true)
                val task = done || line.startsWith("- [ ]")
                val words = if (task) line.drop(5).trim() else line.removePrefix("- ").trim()
                val rows = if (words.length > letters && left >= gap + rowHigh * 2) 2 else 1
                if (left < gap + rowHigh * rows) break
                left -= gap + rowHigh * rows
                Row(verticalAlignment = Alignment.Top) {
                    if (task) {
                        Box(Modifier.padding(top = ((rowHigh - 11f) / 2f).coerceAtLeast(0f).dp).size(11.dp).clip(RoundedCornerShape(3.dp)).background(if (done) t.mint else Color.Transparent).border(1.dp, if (done) t.mint else t.muted, RoundedCornerShape(3.dp)))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(words, style = body, color = if (done) t.muted else t.text, maxLines = rows, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }
    }
}

@Composable
private fun TrophiesPiece(p: Piece, env: PieceEnv) {
    val t = env.look.t
    val info = env.info
    // What Tandem has kept of this game's set: nothing is asked of the network from a page in a game.
    // Asked again when the sign-in changes: signed out, the list gives way to the art at once, as the page beside it does.
    val progress by produceState(env.sample?.trophies, info.key, RetroAchievements.enabled) {
        if (env.sample == null) value = Libraries.byKey(info.key)?.let { g -> runCatching { RetroAchievements.stored(g) }.getOrNull() }
    }
    val pr = progress
    // A game without a set: its art and the time played, in the same room.
    if (pr == null || pr.total <= 0) { ArtCard(env, CompanionItem.Tool(CompanionTool.Achievements), narrow = p.w == 1); return }
    Card(env, CompanionItem.Tool(CompanionTool.Achievements)) {
        // One square: the ring and its count.
        if (p.w == 1) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) {
                    val w = size.minDimension * 0.09f
                    val box = Size(size.minDimension - w, size.minDimension - w)
                    drawArc(t.text.copy(alpha = 0.08f), -90f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
                    drawArc(t.accent, -90f, 360f * pr.earned / pr.total, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
                }
                Text(asOne(pr.earned.toString() + " / " + pr.total), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), maxLines = 1)
            }
            return@Card
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.minDimension * 0.09f
                        val box = Size(size.minDimension - w, size.minDimension - w)
                        drawArc(t.text.copy(alpha = 0.08f), -90f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
                        drawArc(t.accent, -90f, 360f * pr.earned / pr.total, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Text(asOne(pr.earned.toString() + " / " + pr.total), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), maxLines = 1)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(Tx.s(R.string.apps_achievements_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                    Text(Tx.s(R.string.bottom_trophies_left, pr.total - pr.earned), style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1)
                }
            }
            // The next ones still to win, as many as there is room for.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // As many as fit, sharing the room there is: no empty foot under a short list.
                val left = pr.achievements.filter { !it.earned }.sortedBy { it.order }.take((maxHeight / 46.dp).toInt().coerceAtLeast(0))
                val tall = if (left.isEmpty()) 41.dp else ((maxHeight - 5.dp * (left.size - 1)) / left.size).coerceIn(41.dp, 64.dp)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
                    for (a in left) {
                        Row(Modifier.fillMaxWidth().height(tall).clip(RoundedCornerShape(10.dp)).background(t.text.copy(alpha = 0.05f)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(16.dp)) { GlyphIcon(Glyph.Trophy, t.butter) }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(a.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (a.description.isNotBlank()) Text(a.description, style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
