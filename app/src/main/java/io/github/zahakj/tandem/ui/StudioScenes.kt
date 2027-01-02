package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store

/** What the pictures of options are drawn with: the owner's own games and systems, the last played first. */
internal object SceneGames {
    @Composable
    fun list(): List<Game> {
        val all = Libraries.all
        return fromLibrary(all) { (runCatching { Collections.continuePlaying() }.getOrDefault(emptyList()) + NewWrap.told(Libraries.games)).distinctBy { it.key }.take(18) }
    }

    @Composable
    fun systems(): List<Platform> {
        val all = Libraries.all
        return remember(all) { all.orEmpty().filter { it.games.isNotEmpty() }.map { it.platform }.take(6) }
    }
}

/** A cover-shaped card: the game's own art, or a tint while there is no library. */
@Composable
private fun SceneCover(game: Game?, at: Int, modifier: Modifier) {
    val colors = Palette.accents
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(colors[at % colors.size], Palette.CardHigh)))) {
        if (game != null && hasArt(game)) GameArt(game, fill = true)
    }
}

/** Whether [game] has a picture of its own: without one a small picture shows the tint, not the name a cover would spell out. */
private fun hasArt(game: Game): Boolean = Libraries.of(game)?.box(game) != null

/** The grid with the art of the icon under the highlight above it, [share] of the screen tall; none at 0. */
@Composable
internal fun HeroSplitScene(share: Float) {
    MiniScreen { t, u ->
        val top = if (share <= 0f) 0f else size.height * share.coerceIn(0.15f, 0.55f)
        if (top > 0f) {
            miniArt(t, 0f, 0f, size.width, top)
            miniBar(6 * u, top - 9 * u, size.width * 0.3f, 5 * u, Color.White)
        }
        val room = size.height - top
        val rows = if (room > size.height * 0.7f) 3 else 2
        val tall = (room - 6 * u * (rows + 1)) / rows
        for (r in 0 until rows) miniTiles(t, u, top + 6 * u + r * (tall + 6 * u), tall, n = 6, focus = if (r == 0) 0 else -1)
    }
}

/** The row of games to carry on with: as many cards as the setting says, each thinner; all of them run off the edge. */
@Composable
internal fun ContinueRowScene(count: Int) {
    val accents = Themes.live.accents
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().background(Palette.NightDeep).padding(horizontal = 8.dp, vertical = 10.dp).mirroredInRtl()) {
        val all = count <= 0
        val n = if (all) 16 else count
        val gap = (if (n > 30) 1.dp else 2.5.dp).toPx()
        // Every game of a counted row is in the picture; a row of all of them has no end to show.
        val w = if (all) size.width / 11.5f else (size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val x = i * (w + gap)
            if (x >= size.width) break
            val fade = if (all) (1f - x / size.width * 0.9f).coerceIn(0.1f, 1f) else 1f
            drawRoundRect(accents[i % accents.size].copy(alpha = fade), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(minOf(w, size.width - x), size.height), androidx.compose.ui.geometry.CornerRadius(minOf(w / 3f, 5.dp.toPx())))
        }
    }
}

/** The grid's first tiles with the wide card of the last game played, or without it; [lands]: the highlight starts on it. */
@Composable
internal fun ContinueCardScene(on: Boolean, lands: Boolean = false) {
    val game = SceneGames.list().firstOrNull()
    val systems = SceneGames.systems()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.NightDeep).padding(10.dp), contentAlignment = Alignment.Center) {
        // As tall as leaves the whole row in the picture: the card (2.1 tiles wide) and two tiles, or four tiles.
        val tall = minOf(maxHeight * 0.62f, if (on) (maxWidth - 12.dp) / 4.1f else (maxWidth - 18.dp) / 4f)
        Row(Modifier.height(tall), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (on) Box(Modifier.fillMaxHeight().aspectRatio(2.1f).border(2.dp, if (lands) Palette.Accent else Color.Transparent, RoundedCornerShape(8.dp)).padding(3.dp)) {
                SceneCover(game, 0, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomStart).padding(4.dp).size(16.dp).clip(CircleShape).background(Palette.Accent), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Play, Palette.OnAccent, Modifier.size(9.dp))
                }
            }
            repeat(if (on) 2 else 4) { i -> SceneTile(systems.getOrNull(i), i, Modifier.fillMaxHeight().aspectRatio(1f)) }
        }
    }
}

/** A system's tile as the home has it, or a tint while there is no library. */
@Composable
private fun SceneTile(platform: Platform?, at: Int, modifier: Modifier) {
    val colors = Palette.accents
    // The icon is drawn at the tile's own size, so its name is whole however small the picture.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.clip(RoundedCornerShape(8.dp)).background(colors[at % colors.size].copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        if (platform != null) SystemIcon(platform, minOf(maxWidth, maxHeight))
    }
}

/**
 * Which tiles play their GIF: all of them, the highlighted one (the middle tile, ringed), or none. A tile that plays
 * is in full colour with its ball in the air, the path it came by trailing behind it; one that rests is grey, its
 * ball on the ground under a pause mark. So the three choices are three different pictures at a glance.
 */
@Composable
internal fun AnimatedIconsScene(mode: String) {
    val inks = listOf(Palette.Peach, Palette.Mint, Palette.Sky)
    val ring = Palette.Accent
    val night = Palette.NightDeep
    val rest = Palette.Muted
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(night).padding(10.dp), contentAlignment = Alignment.Center) {
        // Three whole tiles whatever the box: as tall as it allows, no wider than a third of it with the gaps.
        val side = minOf(maxHeight * 0.62f, maxWidth / 3.7f)
        Row(horizontalArrangement = Arrangement.spacedBy(side * 0.2f), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val lit = i == 1
                val plays = mode == AnimatedArt.ALWAYS || (mode == AnimatedArt.FOCUSED && lit)
                androidx.compose.foundation.Canvas(Modifier.size(side)) {
                    val w = size.width
                    val corner = androidx.compose.ui.geometry.CornerRadius(w * 0.22f)
                    val ink = inks[i]
                    val body = if (plays) ink else androidx.compose.ui.graphics.lerp(rest, night, 0.55f)
                    drawRoundRect(Brush.verticalGradient(listOf(body, androidx.compose.ui.graphics.lerp(body, night, 0.35f))), cornerRadius = corner)
                    val ball = w * 0.13f
                    val ground = w * 0.78f
                    val mark = if (plays) Color.White else androidx.compose.ui.graphics.lerp(rest, Color.White, 0.25f)
                    if (plays) {
                        // The ball in the air, and where it was a moment ago, fainter the longer ago.
                        val path = listOf(0.24f to 0.74f, 0.37f to 0.50f, 0.52f to 0.36f, 0.68f to 0.34f)
                        path.forEachIndexed { k, (x, y) ->
                            val last = k == path.lastIndex
                            drawCircle(mark.copy(alpha = if (last) 1f else 0.16f + 0.14f * k), if (last) ball else ball * (0.55f + 0.12f * k), androidx.compose.ui.geometry.Offset(w * x, w * y))
                        }
                        drawLine(mark.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(w * 0.2f, ground + ball * 0.5f), androidx.compose.ui.geometry.Offset(w * 0.8f, ground + ball * 0.5f), w * 0.03f, androidx.compose.ui.graphics.StrokeCap.Round)
                    } else {
                        // At rest: the ball on the ground, and a pause mark over it.
                        drawCircle(mark, ball, androidx.compose.ui.geometry.Offset(w * 0.5f, ground - ball * 0.5f))
                        drawLine(mark.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(w * 0.2f, ground + ball * 0.5f), androidx.compose.ui.geometry.Offset(w * 0.8f, ground + ball * 0.5f), w * 0.03f, androidx.compose.ui.graphics.StrokeCap.Round)
                        val bar = androidx.compose.ui.geometry.Size(w * 0.07f, w * 0.22f)
                        for (x in listOf(0.405f, 0.525f)) drawRoundRect(mark, androidx.compose.ui.geometry.Offset(w * x, w * 0.2f), bar, androidx.compose.ui.geometry.CornerRadius(w * 0.025f))
                    }
                    // The highlight: the ring the grid draws, a little way out from the tile.
                    if (lit) {
                        val out = w * 0.07f
                        drawRoundRect(
                            ring, androidx.compose.ui.geometry.Offset(-out, -out), androidx.compose.ui.geometry.Size(w + 2 * out, w + 2 * out),
                            androidx.compose.ui.geometry.CornerRadius(w * 0.22f + out), style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.045f),
                        )
                    }
                }
            }
        }
    }
}

/** A game's art filling its box, or a tint while there is no library. */
@Composable
internal fun SceneArt(game: Game?) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Palette.Lavender, Palette.Peach, Palette.Sky)))) {
        // The cover alone: a favourite's heart or a pack's frame is a card's, not the art's.
        if (game != null && hasArt(game)) GameCover(game, fill = true)
    }
}

/** A game's name as short as a small picture needs it: without its subtitle or what follows in brackets. */
internal fun sceneTitle(title: String): String {
    val cut = listOf(": ", " - ", " – ", " (", " [").map { title.indexOf(it) }.filter { it > 2 }.minOrNull() ?: return title.trim()
    return title.substring(0, cut).trim()
}

/** A game's name in small letters, short enough to show whole, or a bar in its place while there is no library. */
@Composable
internal fun SceneName(game: Game?, modifier: Modifier, color: Color, lines: Int = 2) {
    if (game == null) Box(modifier.width(70.dp).height(8.dp).clip(CircleShape).background(color.copy(alpha = 0.6f)))
    else ShrinkText(sceneTitle(game.fileTitle), MaterialTheme.typography.labelSmall, modifier, maxLines = lines, minScale = 0.5f, color = color)
}

/**
 * A folder open, with the owner's own games in it: a card over the home, a page under the top bar and inside the
 * screen's edges, or the whole screen edge to edge with no bar.
 */
@Composable
internal fun FolderScene(mode: String) {
    val games = SceneGames.list()
    val systems = SceneGames.systems()
    val name = systems.firstOrNull()?.name
    val over = mode == "popup"
    val whole = mode == "fullscreen"
    @Composable
    fun Covers(across: Int, lines: Int, gap: androidx.compose.ui.unit.Dp) {
        repeat(lines) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(across) { i -> SceneCover(games.getOrNull(r * across + i), r + i, Modifier.weight(1f).aspectRatio(0.75f)) }
            }
        }
    }
    @Composable
    fun Name() {
        if (name != null) ShrinkText(name, MaterialTheme.typography.labelSmall, maxLines = 1, minScale = 0.6f, color = Palette.Text)
        else Box(Modifier.width(60.dp).height(7.dp).clip(CircleShape).background(Palette.Text))
    }
    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        when {
            over -> {
                // The home behind, dimmed.
                Row(Modifier.fillMaxWidth().padding(8.dp).height(34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(5) { i -> SceneTile(systems.getOrNull(i), i, Modifier.fillMaxHeight().aspectRatio(1f)) }
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                Column(Modifier.align(Alignment.Center).fillMaxWidth(0.76f).clip(RoundedCornerShape(10.dp)).background(Palette.Card).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Name()
                    Covers(4, 1, 5.dp)
                }
            }
            // The whole screen: no bar, no margin, the covers from edge to edge.
            whole -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) { Covers(5, 3, 3.dp) }
            // A page: the top bar stays, and the folder's name and covers sit inside the page's margins.
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(18.dp).background(Palette.Card).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Accent))
                    Box(Modifier.width(34.dp).height(5.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.8f)))
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.width(20.dp).height(5.dp).clip(CircleShape).background(Palette.Muted))
                }
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Name()
                    // A page runs on past the picture: covers taller than the room left go under its end, never up over the name.
                    Column(Modifier.weight(1f).clipToBounds().wrapContentHeight(Alignment.Top, unbounded = true), verticalArrangement = Arrangement.spacedBy(5.dp)) { Covers(6, 2, 5.dp) }
                }
            }
        }
    }
}

/** The grid's other screen for the game under the highlight: its art over the whole screen, or its cover beside the facts. */
@Composable
internal fun OtherScreenScene(value: String) {
    val game = SceneGames.list().firstOrNull()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Night), contentAlignment = Alignment.Center) {
        // A small picture is that screen itself, as wide as the picture; a big one has it whole.
        val whole = if (maxHeight < 100.dp) Modifier.fillMaxSize() else Modifier.fillMaxHeight().padding(vertical = 8.dp).aspectRatio(1.15f).clip(RoundedCornerShape(10.dp))
        Box(whole.background(Palette.NightDeep)) {
            if (value == BigPicture.ID) {
                // All of it picture: the name and one short line.
                SceneArt(game)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
                Column(Modifier.align(Alignment.BottomStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SceneName(game, Modifier, Color.White, lines = 1)
                    Box(Modifier.fillMaxWidth(0.24f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.8f)))
                }
            } else if (value == "spotlight") {
                SceneArt(game)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.15f to Color.Transparent, 0.6f to Color.Black.copy(alpha = 0.7f), 1f to Color.Black.copy(alpha = 0.85f))))
                // Its facts, its story and its buttons.
                Column(Modifier.align(Alignment.BottomStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SceneName(game, Modifier, Color.White, lines = 1)
                    for (wide in listOf(0.5f, 0.8f, 0.7f)) Box(Modifier.fillMaxWidth(wide).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
                    Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f))) } }
                }
            } else Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SceneCover(game, 0, Modifier.fillMaxHeight(0.8f).aspectRatio(0.72f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SceneName(game, Modifier, Palette.Text)
                    repeat(3) { i -> Box(Modifier.fillMaxWidth(if (i == 2) 0.5f else 0.9f).height(4.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.7f))) }
                }
            }
        }
    }
}

/** A system's own hero with its logo over it at [scale] of the width: the pack's or the set's art, as the bottom screen has it. */
@Composable
internal fun FolderLogoScene(scale: Float) {
    val systems = SceneGames.systems()
    val platform = remember(systems) { systems.firstOrNull { ThemePacks.systemLogo(it.id) != null } ?: systems.firstOrNull() }
    val hero = remember(platform) { platform?.let { ThemePacks.systemHero(it.id) } }
    val logo = remember(platform) { platform?.let { ThemePacks.systemLogo(it.id) } }
    val wide = 0.8f * scale.coerceIn(0.2f, 1f)
    Box(Modifier.fillMaxSize().background(Palette.NightDeep), contentAlignment = Alignment.Center) {
        // Without a hero of its own, the system's colour: nothing else is written under the logo.
        if (hero != null) AsyncImage(rememberSizedRequest(hero, 480), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(SystemColors.of(platform?.id ?: "").let { listOf(it, androidx.compose.ui.graphics.lerp(it, Color.Black, 0.5f)) })))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        when {
            logo != null -> AsyncImage(rememberSizedRequest(logo, 480), null, Modifier.fillMaxWidth(wide).aspectRatio(2.4f), contentScale = ContentScale.Fit)
            // No system yet: a plain bar stands for the logo, at its size.
            platform == null -> Box(Modifier.fillMaxWidth(wide).aspectRatio(5f).clip(CircleShape).background(Color.White))
            // No logo: the system's short name, as wide as the logo would be.
            else -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(wide), contentAlignment = Alignment.Center) {
                val size = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth / maxOf(3, platform.shortName.length) * 1.45f).toSp() }
                Text(platform.shortName, style = MaterialTheme.typography.titleLarge.copy(fontSize = size, lineHeight = size, fontWeight = androidx.compose.ui.text.font.FontWeight.Black), color = Color.White, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A picture or a video wallpaper as one still frame filling its box (Stills): a video never shows as an empty box. */
@Composable
internal fun StillFrame(file: java.io.File, part: io.github.zahakj.tandem.data.ArtFrame? = null) {
    val frame by produceState(Stills.cached(file, false), file) { value = Stills.load(file, false) ?: value }
    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        if (part != null && part.zoom < 1f) FramedPicture(file, part, 480, 270, Modifier.fillMaxSize())
        else frame?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), alignment = part?.let(::FrameAlign) ?: Alignment.Center, contentScale = part?.let(::FrameScale) ?: ContentScale.Crop) }
    }
}

/** The top screen's wallpaper under [look] in theme [spec], held still: a backdrop, the theme's own, or a file's frame. */
@Composable
internal fun SceneWallpaper(look: io.github.zahakj.tandem.data.Look, spec: ThemeSpec) {
    val choice = look.wallTop
    val own = if (choice.startsWith("file:")) java.io.File(choice.removePrefix("file:")) else if (choice == "theme") spec.wallpaperTop else null
    Box(Modifier.fillMaxSize().background(spec.background)) {
        when {
            own != null -> StillFrame(own, remember(own, look.wallFrames, spec) { ArtFrames.wall(ScreenSlot.Top, own, look, spec).takeIf { ArtFraming.can(own) } })
            choice == "hero" -> Unit
            else -> Backdrop(BackdropStyle.of(choice) ?: spec.backdrop, Palette.Lavender, theme = spec, moving = false)
        }
        if (own != null && look.wallDim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = look.wallDim.coerceIn(0f, 0.8f))))
    }
}

/** Icon size, as its tile's picture: one icon at three sizes. */
@Composable
internal fun IconSizeScene(color: Color) {
    Row(Modifier.testTag(PictureFit.INK), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
        listOf(14, 22, 32).forEachIndexed { i, s ->
            Box(Modifier.size(s.dp).clip(RoundedCornerShape((s * 0.26f).dp)).background(color.copy(alpha = 0.5f + 0.25f * i)))
        }
    }
}

/** Which way the grid scrolls, as its tile's picture: icons running on to the side, in pages, or downwards. */
@Composable
internal fun GridScrollScene(mode: String, color: Color) {
    val ink = Palette.Text
    androidx.compose.foundation.Canvas(Modifier.size(if (mode == "paged") 44.dp else 80.dp, 44.dp).testTag(PictureFit.INK)) {
        val u = size.height / 44f
        fun tile(x: Float, y: Float, a: Float = 0.85f) = drawRoundRect(
            color.copy(alpha = a), androidx.compose.ui.geometry.Offset(x * u, y * u), androidx.compose.ui.geometry.Size(12 * u, 12 * u),
            androidx.compose.ui.geometry.CornerRadius(3 * u),
        )
        fun line(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(
            ink, androidx.compose.ui.geometry.Offset(x0 * u, y0 * u), androidx.compose.ui.geometry.Offset(x1 * u, y1 * u), 2.2f * u,
            androidx.compose.ui.graphics.StrokeCap.Round,
        )
        when (mode) {
            "vertical" -> {
                for (r in 0..2) for (c in 0..2) tile(c * 16f, r * 16f, if (r == 2) 0.35f else 0.85f)
                line(66f, 8f, 66f, 36f); line(59f, 29f, 66f, 36f); line(73f, 29f, 66f, 36f)
            }
            "paged" -> {
                for (r in 0..1) for (c in 0..2) tile(c * 16f, r * 16f)
                for (d in 0..2) drawCircle(if (d == 0) ink else ink.copy(alpha = 0.4f), 2.6f * u, androidx.compose.ui.geometry.Offset((14f + d * 8f) * u, 39f * u))
            }
            else -> {
                for (r in 0..1) for (c in 0..3) tile(c * 16f, 8f + r * 16f, if (c == 3) 0.35f else 0.85f)
                line(52f, 22f, 78f, 22f); line(71f, 15f, 78f, 22f); line(71f, 29f, 78f, 22f)
            }
        }
    }
}
