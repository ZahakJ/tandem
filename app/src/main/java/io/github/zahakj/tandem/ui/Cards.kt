package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.ui.setup.travels
import io.github.zahakj.tandem.Privacy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.inside.GamePictures
import java.io.File

/** The game's cover filling the space ([GameCover]), or a soft gradient with the title when it has no art yet. */
@Composable
fun GameArt(game: Game, modifier: Modifier = Modifier, fill: Boolean = false, only: CoverArts.Art? = null, least: Float = 0f, still: Boolean = false, wraps: Boolean = false, told: Boolean = false, onShown: (() -> Unit)? = null) {
    val art = Libraries.of(game)?.box(game)
    Box(modifier.travels("g:${game.key}", game = true).fillMaxSize()) {
        GameCover(game, fill = fill, only = only, least = least, still = still, wraps = wraps, told = told, onShown = onShown)
        // The icon out of the game's own file has no title on it, as box art has.
        if (art != null && (only == null || only.file == art) && GamePictures.isTile(art)) TileName(if (told) game.title else nameOf(game))
        // A theme pack's cover frame for this system (Cocoon icon overlays), when switched on in Theme packs.
        if (art != null) ThemePacks.coverFrame(game.platform.id)?.let { (_, frame) ->
            AsyncImage(frame, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        val meta = game.meta
        if (meta.favorite) Badge("♥", Palette.Peach, Modifier.align(Alignment.TopEnd))
        if (Privacy.isHidden(game)) Badge(HiddenMark, Palette.Muted, Modifier.align(Alignment.TopStart))
        PcGameMark(game)
        SaveMark(game, Modifier.align(Alignment.BottomStart).padding(6.dp))
    }
}

/** The game's name under the icon on its tile, where there is room: never on a wide or a tiny cover. */
@Composable
private fun TileName(name: String) = BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth < PlainWords || maxWidth > maxHeight * 1.1f) return@BoxWithConstraints
    // The tile fills the cover's height, and its icon ends at 72 % of that.
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight * 0.26f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        val style = MaterialTheme.typography.labelLarge.forNames()
        val line = with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.toDp() }
        Text(
            name, style = style.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 8f)), color = Color.White,
            textAlign = TextAlign.Center, maxLines = if (this@BoxWithConstraints.maxHeight * 0.26f >= line * 2) 2 else 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A game with no art yet: its system's colour and device, with its title under it. The title shrinks until its longest
 * word fits, so no word is ever cut in two. One that needs more room than that, or lies on a wide cover, has all of it,
 * over a faint device; a cover too small for words shows the device alone.
 */
@Composable
internal fun PlainGameArt(game: Game, modifier: Modifier = Modifier, name: String = game.title) {
    val style = MaterialTheme.typography.titleSmall.forNames()
    val longest = remember(name) { name.split(' ').maxBy { it.length } }
    // Lighter than the ground on a dark theme, darker on a light one.
    val ink = lerp(SystemColors.of(game.platform.id).copy(alpha = 1f), Palette.Text, 0.5f)
    val ground = Palette.Night
    val device = Devices.of(game.platform.id)
    val shown = ArtSubjects.of(game.platform.id)
    val art = remember(game.platform.id, shown) { ConsoleArt.of(game.platform.id, shown) }
    val hold = remember { SketchHold() }
    var over by remember(game.key) { mutableStateOf(false) }
    Layout(
        {
            Text(name, style = style, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
            // Measured, never placed: how wide a long word is.
            if (longest.length > 5) Text(longest, Modifier.clearAndSetSemantics {}, style = style, maxLines = 1, softWrap = false)
        },
        modifier.background(coverGround(game)).drawBehind {
            val wide = over
            val alone = size.width < PlainWords.toPx()
            val side = if (alone) size.width * 0.62f else if (wide) size.minDimension * 0.8f else size.width * 0.4f
            val y = if (wide || alone) size.height / 2 else size.height * 0.25f
            if (art != null) drawKeptSketch(hold, art, (size.width - side) / 2, y - side / 2, side, side, ink to ground, alpha = if (wide && !alone) 0.16f else 0.7f) {
                SketchLook.Tones({ p -> lerp(ink, ground, when (p) { Stuff.Body -> 0f; Stuff.Second -> 0.3f; Stuff.Light -> 0.12f; Stuff.Screen -> 0.6f; Stuff.Dark -> 0.78f }) })
            } else drawDeviceShape(device, (size.width - side) / 2, y - side / 2, side, side, SolidColor(ink.copy(alpha = if (wide && !alone) 0.14f else 0.6f)), ground.copy(alpha = if (wide && !alone) 0.1f else 0.55f))
        },
    ) { texts, c ->
        val w = if (c.hasBoundedWidth) c.maxWidth else c.minWidth; val h = if (c.hasBoundedHeight) c.maxHeight else c.minHeight
        if (w < PlainWords.roundToPx()) return@Layout layout(w, h) {}
        val room = w - 20.dp.roundToPx()
        val scale = texts.getOrNull(1)?.measure(Constraints())?.let { (room.toFloat() / it.width.coerceAtLeast(1)).coerceIn(0.6f, 1f) } ?: 1f
        val across = (room / scale).toInt() + 2
        val wide = w > h * 1.1f
        over = wide || texts[0].maxIntrinsicHeight(across) * scale > h * 0.35f
        // Clear of the marks in the corners below.
        val top = if (wide) 0f else if (over) 0.05f else 0.42f
        val high = h * (if (wide) 1f else if (over) 0.72f else 0.35f)
        val t = texts[0].measure(Constraints(maxWidth = across, maxHeight = (high / scale).toInt()))
        layout(w, h) {
            t.placeWithLayer(((w - t.width * scale) / 2).toInt(), (h * top + (high - t.height * scale) / 2).toInt()) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
        }
    }
}

/** A cover narrower than this has no room for a title. */
private val PlainWords = 64.dp

/** The mark on hidden games and folders while they are revealed, and how far a hidden folder fades. */
const val HiddenMark = "⦸"
const val HiddenAlpha = 0.55f

/** The hidden mark, for tiles drawn elsewhere (the icon grid). */
@Composable
fun HiddenBadge(modifier: Modifier) = Badge(HiddenMark, Palette.Muted, modifier)

@Composable
private fun Badge(symbol: String, color: Color, modifier: Modifier) {
    Box(
        modifier.padding(6.dp).size(20.dp).clip(CircleShape).background(Palette.NightDeep.copy(alpha = 0.75f)),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = color, fontSize = 12.sp) }
}

@Composable
fun GameCard(
    game: Game,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    /** Where it sits, for whether its name shows under it (Titles). */
    titles: TitleSpot = TitleSpot.GameList,
    /** Every cover fills the card, however small its picture (CoverRule.choose's maxFill): cards of one size in a row. */
    fill: Boolean = false,
    /** Instead of Y on a long press (a running game's card, whose Y closes it). */
    onLongPress: (() -> Unit)? = null,
    /** The picture its place was already shaped to (the carousel), drawn as it is. */
    only: CoverArts.Art? = null,
    /** Drawn over the art, inside the card (it grows with it): a running game's badge. */
    badge: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    /** A line under the name: why it is among what was looked for ("About 8 hours"). */
    note: String? = null,
) {
    Column(modifier) {
        val keep = Store.settings.keepCoverRatio
        // By the settings alone, so a card is never made anew (losing the highlight) once its pictures are read.
        if (keep || only != null || (!Grid.fixedShape && CoverShape.forSystem(game.platform.id) != CoverShape.Box)) {
            // The card itself takes its cover's shape, centred in the room the layout gives it: a cover in the shape the
            // player chose (CoverShape), or with Keep cover proportions every cover.
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val ctx = LocalContext.current
                val chosen = only ?: if (Grid.fixedShape) null else CoverArts.chosen(ctx, game)
                val arts = if (keep && chosen == null) CoverArts.of(ctx, game) else null
                val shape = chosen ?: remember(arts) { arts?.let { CoverArts.shapeOf(it) } }
                val fitted = (if (chosen != null) chosen.within(maxWidth, maxHeight) else shape?.fit(maxWidth, maxHeight))?.let { Modifier.size(it) } ?: Modifier.fillMaxSize()
                FocusCard(
                    fitted, shape = Grid.gameShape,
                    glow = Palette.forName(game.platform.id), onFocus = onFocus, entry = true, onLongPress = onLongPress, onClick = onClick,
                ) { GameArt(game, fill = fill, only = shape, wraps = true); badge?.invoke(this) }
            }
        } else FocusCard(
            Modifier.fillMaxWidth().weight(1f), shape = Grid.gameShape,
            glow = Palette.forName(game.platform.id), onFocus = onFocus, entry = true, onLongPress = onLongPress, onClick = onClick,
        ) { GameArt(game, fill = fill, wraps = true); badge?.invoke(this) }
        if (Titles.under(titles)) {
            Text(
                nameOf(game), Modifier.fillMaxWidth().padding(top = 5.dp), style = MaterialTheme.typography.labelMedium.forNames(),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, color = Palette.Muted,
            )
        }
        if (note != null) Text(note, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/**
 * A folder or collection: a pastel tile in its own colour, with a little fan of the covers inside and its name
 * in big friendly letters, so each one is easy to tell apart.
 */
@Composable
fun GroupCard(
    title: String,
    games: List<Game>,
    color: Color,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    /** The line under the name; the number of games when not given. */
    subtitle: String? = null,
    /** A theme pack's icon for this group (it carries its own name): shown instead of the drawn tile. */
    art: File? = null,
    /** A hidden folder, showing while hidden games are revealed: dimmed, with the hidden mark. */
    hidden: Boolean = false,
) {
    val faded = if (hidden) modifier.dimWhole(HiddenAlpha) else modifier
    if (art != null) {
        FocusCard(faded, glow = color, onFocus = onFocus, entry = true, onClick = onClick) {
            AsyncImage(art, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // The count as words in the corner, as on the drawn tiles beside it (not a pill), over a soft shade.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.34f).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))))
            Text(
                subtitle ?: Tx.p(R.plurals.library_games, games.size), Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 9.dp),
                style = MaterialTheme.typography.labelMedium.onArt(), color = Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (hidden) Badge(HiddenMark, Palette.Muted, Modifier.align(Alignment.TopStart))
        }
        return
    }
    // The tile is one piece of colour from top to bottom: a bright pastel wash behind the covers, deepening into a
    // richer shade of the same colour where the name sits. The covers keep to the top ~55% and the name sits under
    // them on the tile's own colour (never over the art): two lines at most, shrinking a little before it ellipsizes.
    val deep = androidx.compose.ui.graphics.lerp(color, Palette.Night, 0.62f)
    // The name and the count sit on that shade: white and a pale tint of the colour where they read (a dark theme),
    // the theme's ink where the shade is pale (a light one).
    val ink = inkOn(deep, Color.White, Themes.live)
    val quiet = inkOn(deep, androidx.compose.ui.graphics.lerp(color, Color.White, 0.6f), Themes.live)
    // Only the first three covers are needed; don't look up art for every game in a big collection.
    val covers = fromLibrary(games) { coversOf(games, 3) }
    FocusCard(faded, glow = color, onFocus = onFocus, entry = true, onClick = onClick) { focused ->
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to color.copy(alpha = 0.95f), 0.45f to androidx.compose.ui.graphics.lerp(color, deep, 0.45f),
                    0.6f to deep, 1f to deep,
                ),
            ),
        )
        // A soft highlight in the top-left corner gives the tile some depth.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(0f, 0f), radius = 420f)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val inset = (w * 0.085f).coerceIn(8.dp, 16.dp)
            val titleSize = (w.value * 0.12f).coerceIn(13f, 21f)
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxWidth().weight(0.55f).padding(top = inset * 0.9f, start = inset, end = inset, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (covers.isEmpty()) {
                        GlyphIcon(Glyph.Folder, ink.copy(alpha = 0.85f), Modifier.fillMaxHeight(0.7f).aspectRatio(1f))
                    } else {
                        CoverFan(covers, spread = if (focused) 1.2f else 0.95f, modifier = Modifier.fillMaxSize())
                    }
                }
                Column(
                    Modifier.fillMaxWidth().weight(0.45f).padding(start = inset, end = inset * 0.7f, bottom = inset * 0.75f),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    ShrinkText(
                        title, MaterialTheme.typography.titleMedium.forNames().copy(fontSize = titleSize.sp, lineHeight = (titleSize * 1.18f).sp),
                        Modifier.fillMaxWidth().weight(1f, fill = false), maxLines = 2, minScale = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f) 0.5f else 0.78f, color = ink,
                    )
                    Text(
                        subtitle ?: Tx.p(R.plurals.library_games, games.size), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = if (w < 150.dp) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                        color = quiet,
                    )
                }
            }
        }
        if (hidden) Badge(HiddenMark, Palette.Muted, Modifier.align(Alignment.TopStart))
    }
}

/**
 * Where a label in Japanese or Chinese, which has no spaces, may break onto a second line without splitting a word
 * (「見た目と / 雰囲気」, not 「見た目と雰囲 / 気」). Android breaks such text between any two characters; [split] picks a
 * place a reader would. Pure (CjkBreaksTest).
 */
object CjkBreaks {
    fun isCjk(c: Char): Boolean =
        c in '぀'..'ヿ' || c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿' || c in '＀'..'ﾟ'

    private fun isHan(c: Char) = c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿'
    private fun isKatakana(c: Char) = c in '゠'..'ヿ'

    /** Ends a phrase: a particle (と, の…), a middle dot, a comma, a colon, a slash. */
    private val PhraseEnd = setOf('と', 'の', 'や', 'に', 'で', 'を', 'は', '・', '、', '，', '：', ':', '／', '/', '和', '与', '及', '的')

    /**
     * Where to cut [text] into two lines (the index the second line starts at), at a phrase end nearest the middle,
     * else between a run of katakana and one of kanji or kana, else (all Chinese characters) after an even number
     * of them, Chinese words being mostly two characters. Each line keeps at least two characters. Null for text that
     * isn't Japanese or Chinese, has spaces, or has no good place.
     */
    fun split(text: String): Int? {
        val t = text.trim()
        if (t.length < 4 || ' ' in t || t.count(::isCjk) * 2 < t.length) return null
        val inside = 2..t.length - 2
        // Nearest the middle; of two as near, the later one (a longer first line reads better).
        fun nearest(c: List<Int>) = c.sortedDescending().minByOrNull { kotlin.math.abs(t.length / 2f - it) }
        nearest(inside.filter { t[it - 1] in PhraseEnd && t[it] !in PhraseEnd })?.let { return it }
        nearest(inside.filter { isKatakana(t[it - 1]) != isKatakana(t[it]) && t[it] != 'ー' })?.let { return it }
        if (t.all(::isHan)) return nearest(inside.filter { it % 2 == 0 })
        return null
    }
}

/**
 * Text that shrinks a little (down to [minScale] of [style]'s size) to fit [maxLines] lines and the height it is
 * given before it ellipsizes, and doesn't break a word in the middle while a smaller size would avoid it. Japanese
 * and Chinese, which have no spaces, stay on one line or break at a phrase ([CjkBreaks]), never one character off.
 */
@Composable
fun ShrinkText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    minScale: Float = 0.78f,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    val measurer = rememberTextMeasurer()
    IntrinsicText(text, style, maxLines, modifier) { BoxWithConstraints {
        val maxW = constraints.maxWidth
        val maxH = constraints.maxHeight
        val fitted = remember(text, style, maxW, maxH, maxLines) {
            if (maxW == Constraints.Infinity) return@remember text to style
            val words = text.split(' ').filter { it.isNotBlank() }
            // Japanese and Chinese: the whole label is one "word" (it may not wrap anywhere it likes), and its
            // phrase break is the other way to fit.
            val cut = if (maxLines >= 2) CjkBreaks.split(text) else null
            val broken = cut?.let { text.trim().let { t -> t.substring(0, it) + "\n" + t.substring(it) } }
            var scale = 1f
            var chosen = text to style
            while (true) {
                val st = style.copy(
                    fontSize = style.fontSize * scale,
                    lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight,
                )
                fun fits(s: String, units: List<String>): Boolean {
                    val r = measurer.measure(s, st, overflow = TextOverflow.Ellipsis, maxLines = maxLines, constraints = Constraints(maxWidth = maxW))
                    // Whole on one line: no word of it is wider than the line, so none is measured by itself.
                    return !r.hasVisualOverflow && r.size.height <= maxH && (r.lineCount == 1 || units.all { measurer.measure(it, st, maxLines = 1).size.width <= maxW })
                }
                chosen = text to st
                if (fits(text, words)) break
                if (broken != null && fits(broken, broken.lines())) { chosen = broken to st; break }
                if (scale <= minScale) break
                scale = (scale - 0.06f).coerceAtLeast(minScale)
            }
            chosen
        }
        Text(fitted.first, style = fitted.second, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = textAlign)
    } }
}

/** Box art for up to [n] of [games], stopping as soon as it has enough; never a present's. */
fun coversOf(games: List<Game>, n: Int): List<File> =
    NewWrap.told(games).asSequence().mapNotNull { g -> Libraries.of(g)?.box(g) }.take(n).toList()

/** Up to three covers fanned out like a hand of cards. Fans out further while the card is highlighted. */
@Composable
fun CoverFan(covers: List<File>, spread: Float, modifier: Modifier = Modifier) {
    val angle by animateFloatAsState(spread, spring(dampingRatio = 0.5f), label = "fan")
    Box(modifier, contentAlignment = Alignment.Center) {
        val n = covers.size
        covers.forEachIndexed { i, cover ->
            val pos = i - (n - 1) / 2f
            AsyncImage(
                cover, null,
                Modifier.fillMaxHeight().aspectRatio(1f)
                    .offset(x = (pos * 22 * angle).dp, y = (kotlin.math.abs(pos) * 4).dp)
                    .rotate(pos * 9f * angle)
                    .shadow(6.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** A system on the home screen: its colour, its name and a fan of its games. */
@Composable
fun SystemCard(
    lib: PlatformLibrary,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    /** The games that may be shown (hidden ones left out). */
    games: List<Game> = fromLibrary(lib) { Collections.visible(lib.games) },
) {
    val color = Palette.forName(lib.platform.id)
    val covers = fromLibrary(lib, games) { NewWrap.told(games).asSequence().mapNotNull { lib.box(it) }.take(3).toList() }
    // Tile style from Appearance: pastel gradient (the original), flat colour, glass with a colour stripe, or minimal.
    val tiles = Store.settings.look.systemTiles
    // The pastel wash deepens into the card where the name sits, so the name is light with a shadow (as on art); a
    // solid tile keeps the dark ink its colour needs.
    val ink = if (tiles == "solid") Palette.OnAccent else Palette.Text
    val named = if (tiles == "solid") MaterialTheme.typography.titleMedium.forNames() else MaterialTheme.typography.titleMedium.forNames().overArt()
    // A hidden system, showing while hidden games are revealed: dimmed, with the hidden mark.
    val hidden = io.github.zahakj.tandem.HiddenFolders.isHidden(lib.platform.id, null)
    FocusCard(if (hidden) modifier.dimWhole(HiddenAlpha) else modifier, glow = color, onFocus = onFocus, entry = true, onClick = onClick) { focused ->
        when (tiles) {
            "solid" -> Box(Modifier.fillMaxSize().background(color))
            "glass" -> {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color.copy(alpha = 0.32f), Palette.Card.copy(alpha = 0.55f)))))
                Box(Modifier.fillMaxHeight().width(6.dp).background(color))
            }
            "mono" -> {}
            else -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.35f), Palette.Card))))
        }
        // The system's own icon (the theme pack's, or drawn in the theme's icon style), never a game's or app's icon.
        // Without a pack, a little fan of the system's covers sits beside the name.
        val fan = ThemePacks.systemIcon(lib.platform.id) == null && !lib.platform.isApps && covers.isNotEmpty()
        Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.fillMaxHeight().aspectRatio(1f)) { SystemIcon(lib.platform, maxHeight) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(lib.platform.name, style = named, color = if (tiles == "mono") color else ink, maxLines = if (fan) 1 else 2, overflow = TextOverflow.Ellipsis)
                Text(Tx.p(R.plurals.library_games, games.size), style = if (tiles == "solid") MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelMedium.overArt(), color = ink.copy(alpha = 0.8f), maxLines = 1)
                if (fan) {
                    CoverFan(covers, spread = if (focused) 1.2f else 0.8f, modifier = Modifier.fillMaxWidth().height(44.dp).padding(top = 4.dp))
                }
            }
        }
        if (hidden) Badge(HiddenMark, Palette.Muted, Modifier.align(Alignment.TopEnd))
    }
}

/** A small rounded section heading, e.g. "Continue playing". */
@Composable
fun SectionTitle(text: String, color: Color = Palette.Text, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Row(modifier.padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, Modifier.padding(start = 7.dp), style = MaterialTheme.typography.titleMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}
