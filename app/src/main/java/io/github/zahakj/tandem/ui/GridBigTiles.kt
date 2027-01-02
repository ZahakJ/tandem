package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.inside.GamePictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/*
 * A tile two cells wide or tall on the icon grid (GridSizes): a console wears its wide art (the theme or icon pack's hero
 * for it, fetched console art, or what the user designed for the tile), its logo over the foot of it and its game count,
 * like a system's card in the Console and Stage layouts. With no wide art it is the tile's own picture big on the
 * system's colour. Its pictures are found off the main thread once per tile and pack change, kept, and decoded ahead
 * with the grid's other pictures (BigArt.warm), so a big tile scrolling back in draws its art in its first frame.
 */

object BigArt {
    /** A big tile's pictures: its wide art and the logo over it (either may be missing). */
    class Art(val hero: File?, val logo: File?, internal val at: Int = 0)

    private val found = mutableStateMapOf<String, Art>()

    /** Changes with the tile, its design and the packs in use, so a new theme or design looks again. */
    fun key(item: GridItem): String = item.key + "|" + IconPacks.version + "|" + (item.style?.hashCode() ?: 0) + presents(item)

    /** A folder with presents in it looks again as one is opened. */
    private fun presents(item: GridItem): String = if (item.game != null || NewWrap.waits.isEmpty()) "" else item.games.count(NewWrap::has).let { if (it == 0) "" else "|w$it" }

    fun get(item: GridItem): Art? = found[key(item)]

    /** The games' pictures are others by now. It shows until it is looked up again, so nothing goes blank meanwhile. */
    internal fun old(art: Art): Boolean = art.at != GamePictures.revision

    /** Finds [item]'s pictures (reads the disk: off the main thread). */
    private fun look(item: GridItem, at: Int): Art = Art(
        runCatching { heroFor(item) }.getOrNull(),
        runCatching { FolderLooks.logo(item) ?: gameLogo(item) }.getOrNull()?.takeIf { it.isFile },
        at,
    )

    /** A game's own logo, unless its name is to be written or it is still a present. */
    private fun gameLogo(item: GridItem): File? =
        item.game?.takeIf { item.style?.logo != FolderStyle.LOGO_TEXT && !NewWrap.hides(it) }?.let { g -> Libraries.of(g)?.logo(g) }

    suspend fun load(item: GridItem): Art {
        val k = key(item)
        found[k]?.let { if (!old(it)) return it }
        val at = GamePictures.revision
        val a = withContext(Dispatchers.IO) { look(item, at) }
        found[k] = a
        return a
    }

    /** Finds the pictures of [items] and decodes them ahead at the sizes they draw ([px] per cell, [spans] by key). */
    suspend fun warm(ctx: Context, items: List<GridItem>, spans: Map<String, GridSpan>, px: Int) {
        val loader = coil.Coil.imageLoader(ctx)
        for (item in items) {
            val span = spans[item.key] ?: continue
            val a = load(item)
            a.hero?.let { loader.enqueue(sizedRequest(ctx, it, px * maxOf(span.w, span.h))) }
            a.logo?.let { loader.enqueue(sizedRequest(ctx, it, px * span.w)) }
        }
    }
}

/** What a big tile says in its corner: when the last played game was played; any other with its [logo] on it says no more. */
private fun cornerWord(item: GridItem, logo: Boolean): String {
    val g: Game = item.game ?: return item.detail
    if (g.meta.lastPlayed > 0 && Collections.byLastPlayed().firstOrNull()?.key == g.key) return playedAgo(g.meta.lastPlayed)
    return if (logo) "" else item.detail
}

/** True when [item] at [span] is drawn as a big tile (a widget draws itself). */
internal fun bigTile(item: GridItem, span: GridSpan): Boolean = span != GridSpan.ONE && item.kind != TileKind.Widget

/**
 * A big tile's face, filling the box it is given ([w] by [h]): the wide art cropped to it, a fall into the system's
 * colour at the foot, the logo (or the name) over it and the number of games.
 */
@Composable
internal fun BigTileArt(item: GridItem, w: Dp, h: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val art = BigArt.get(item)
    if (art == null || BigArt.old(art)) LaunchedEffect(BigArt.key(item), GamePictures.revision) { BigArt.load(item) }
    val deep = lerp(item.color, Palette.Night.copy(alpha = 1f), 0.6f)
    Box(modifier.fillMaxSize().background(Brush.linearGradient(listOf(item.color, deep)))) {
        val hero = art?.hero
        val px = tilePx(maxOf(w, h))
        if (hero != null) {
            AsyncImage(sizedRequest(ctx, hero, px), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (art != null) {
            // No wide art: the tile's own picture, big, on its colour. Its number of games is written out below.
            val s = min(w, h) * 0.78f
            Box(Modifier.align(Alignment.Center).size(s).clip(rounded(s * 0.18f))) { TileArtView(item.art.bare, s) }
        }
        // The words sit on a fall into the tile's own deep colour, never a grey band.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.55f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, deep.copy(alpha = if (hero != null) 0.9f else 0.55f)))),
        )
        BoxWithConstraints(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            val room = maxWidth
            val logo = art?.logo?.takeIf { hero != null }
            // Its name written out only when names show on the grid (Game titles, Icon names): a logo is its art.
            // Pocket's wide tile of the game played last is the one that says when, so it always says which.
            val last = logo == null && art != null && Pocket.isLast(item)
            val named = last || logo == null && Titles.under(TitleSpot.IconGridHome)
            val word = if (art == null) "" else cornerWord(item, logo != null)
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomStart) {
                    if (logo != null) AsyncImage(
                        sizedRequest(ctx, logo, tilePx(w)), nameOf(item.game, item.title),
                        // With nothing beside it, as on a tall tile, it has the whole width.
                        Modifier.widthIn(max = if (word.isEmpty()) room else w * 0.62f).heightIn(max = (h * 0.3f).coerceAtMost(72.dp)),
                        contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    ) else if (named) Text(
                        nameOf(item.game, item.title), style = MaterialTheme.typography.titleMedium.forNames().let { if (last) it.artText() else it.overArt() }, color = Color.White,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                // Whole, beside the words, or not at all.
                if (word.isNotEmpty()) FirstThatFits(
                    Modifier.widthIn(max = if (logo != null || named) room * 0.5f else room),
                    { Text(word, Modifier.darkChip().padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = Palette.OnChip, maxLines = 1, softWrap = false) },
                    { },
                )
            }
        }
    }
}

/**
 * The second column (or row) of a big tile whose first cell has scrolled out of the lazy grid: it draws the tile from
 * here, shifted back by one cell ([dx], [dy]), as GridWidgetStandIn does for a widget.
 */
@Composable
internal fun GridBigStandIn(item: GridItem, span: GridSpan, tile: Dp, cell: Dp, gap: Dp, label: Dp, corner: Dp, dx: Dp, dy: Dp) {
    val w = tile * span.w + gap * (span.w - 1)
    val h = cell * span.h + gap * (span.h - 1) - label
    Box(Modifier.spill(tile, cell, w, h, -dx, -dy)) {
        TileFace(item, w, h, tile, corner, big = true)
    }
}
