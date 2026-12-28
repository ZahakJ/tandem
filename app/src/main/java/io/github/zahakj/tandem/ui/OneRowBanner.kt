package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TimeToBeat
import io.github.zahakj.tandem.data.WeekStore
import io.github.zahakj.tandem.data.playStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/*
 * A game's banner above or below one row (OneRow.PARTS): of a system, folder or collection one of its games, of
 * anything else one of the whole library, and of a game that game itself.
 */

/**
 * Which game stands on a tile's banner. It stays while the tile is highlighted and for [AWAY] ms after, so a step
 * aside and back changes nothing; who comes back later finds another. Safe on any thread.
 */
internal class BannerPicks(private val random: Random = Random.Default) {
    /** [left]: when its tile was left, 0 while it is shown. */
    private class Kept(val game: String, var left: Long)

    private val kept = LinkedHashMap<String, Kept>()

    /** The game [tile] shows if it is shown again at [now], without choosing: null when another is due. */
    @Synchronized fun still(tile: String, now: Long): String? = kept[tile]?.takeIf { it.left == 0L || now - it.left < AWAY }?.game

    /** The game for [tile] out of [games]: the one it has, or any other that is [ok], one with art of its own ([art]) if a few tries find one. */
    @Synchronized fun <G> of(tile: String, games: List<G>, now: Long, key: (G) -> String, ok: (G) -> Boolean, art: (G) -> Boolean): G? {
        val had = kept[tile]
        still(tile, now)?.let { k -> games.firstOrNull { key(it) == k && ok(it) } }?.let { had!!.left = 0L; return it }
        val some = games.filter(ok)
        val others = some.filter { key(it) != had?.game }.ifEmpty { some }
        if (others.isEmpty()) { kept.remove(tile); return null }
        val tries = List(TRIES) { others[random.nextInt(others.size)] }
        val pick = tries.firstOrNull(art) ?: tries.first()
        kept.remove(tile); kept[tile] = Kept(key(pick), 0L)
        if (kept.size > 200) kept.remove(kept.keys.first())
        return pick
    }

    @Synchronized fun left(tile: String, now: Long) { kept[tile]?.left = now }

    companion object {
        const val AWAY = 30_000L
        private const val TRIES = 8
        val shown = BannerPicks()
    }
}

/** The game on [item]'s banner, chosen off the main thread; null until then, or when there is none to show. [here]: the home is in front. */
@Composable
private fun rememberBannerGame(item: GridItem, here: Boolean): Game? {
    var picked by remember(item.key) { mutableStateOf(BannerPicks.shown.still(item.key, System.currentTimeMillis())) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val all = Libraries.all
    val view = Privacy.view
    if (here) LaunchedEffect(item.key, item.games, all, view) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                picked = withContext(Dispatchers.Default) {
                    val no = WeekStore.state.notForMe
                    val pool = item.games.ifEmpty { Libraries.games }
                    // A game still on the PC can't be played at once: only where there is no other.
                    val local = pool.filter { it.remote == null }.ifEmpty { pool }
                    BannerPicks.shown.of(item.key, local, System.currentTimeMillis(), { it.key }, { !Privacy.isHidden(it) && it.key !in no }, { g -> Libraries.of(g)?.keyArt(g) != null })?.key
                }
                awaitCancellation()
            } finally {
                BannerPicks.shown.left(item.key, System.currentTimeMillis())
            }
        }
    }
    // Hidden just now, it is gone at once, also where hidden games are being shown.
    return picked?.let(Libraries::byKey)?.takeIf { !Privacy.isHidden(it) }
}

/** One short line on why this game: what is left of it, that it is new to you, or when it was last played. */
internal fun bannerLine(game: Game): String {
    val m = game.meta
    val last = PlayFacts.lastPlayed(game)
    if (m.playSeconds < 60 && last == 0L && m.playCount == 0) return Tx.s(R.string.home_spotlight_not_played)
    val s = m.playStatus
    val left = (m.timeToBeat?.main ?: 0) - m.playSeconds
    return when {
        m.playSeconds >= 60 && left >= 900 && s?.beaten != true && s != GameStatus.Endless -> Tx.s(R.string.week_chip_left, TimeToBeat.hours(left.toInt()))
        last > 0L -> Tx.s(R.string.grid_row_last_played, Dates.relative(last))
        else -> Tx.s(R.string.grid_played_for, formatPlayLong(m.playSeconds))
    }
}

/** The banner of [item], [h] tall: as wide as reads as one picture. A tap opens the game, as on a cover. */
@Composable
internal fun RowBanner(item: GridItem, h: Dp, r: OneRow, named: Boolean, here: Boolean) {
    if (item.kind == TileKind.Empty) return
    val own = item.game
    val game = own ?: rememberBannerGame(item, here) ?: return
    val start = r.place == "start"
    BoxWithConstraints(Modifier.fillMaxWidth().height(h).padding(horizontal = 30.dp), contentAlignment = if (start) Alignment.CenterStart else Alignment.Center) {
        val w = minOf(maxWidth, h * WIDE)
        key(game.key) { BannerCard(game, own != null, own != null && named, r, item.color, w, h) }
    }
}

/** The widest a banner is, in its heights: key art is seldom wider, and a wider crop is only a strip of it. */
private const val WIDE = 4.4f

/** [named]: its name stands beside the icon already. */
@Composable
private fun BannerCard(game: Game, own: Boolean, named: Boolean, r: OneRow, color: Color, w: Dp, h: Dp) {
    val bottom = LocalScreenSlot.current == ScreenSlot.Bottom
    val meta = Store.meta
    val cands = rememberBackdrops(game, bottom)
    // A box is no banner: a game with nothing wide has its cover on its colour.
    val wide = remember(cands) { cands.filter { it.kind != Backdrop.Kind.Box } }
    val logo = remember(game.key, meta) { Libraries.of(game)?.logo(game) }.takeIf { !named || r.name != "logo" }
    val line = remember(game.key, meta, Lang.revision.intValue) {
        // Of a game that is highlighted itself, the line by its name says the one thing and this the other.
        if (own && r.facts && r.bottom != "details" && Store.settings.look.gridDetails == "spotlight") {
            listOfNotNull(game.meta.playSeconds.takeIf { it >= 60 }?.let { Tx.s(R.string.grid_played_for, formatPlayLong(it)) }, bannerLine(game)).distinct().joinParts()
        } else if (own) null else bannerLine(game)
    }
    val says = line ?: gameFactsLine(game)
    val tint = if (own) SystemColors.of(game.platform.id) else color
    val rtl = startSign < 0f
    Box(
        Modifier.size(w, h).clip(rounded(h * 0.14f)).background(lerp(tint, Palette.Night, 0.5f))
            .pointerInput(game.key) { detectTapGestures { Sounds.select(); Nav.openMenu(game) } },
    ) {
        if (wide.isEmpty()) {
            ColorSweep(lerp(tint, Palette.Night, 0.25f), Modifier.fillMaxSize().mirroredInRtl())
            Box(Modifier.align(Alignment.CenterEnd).padding(end = h * 0.24f).size(h * 0.62f, h * 0.82f).clip(rounded(h * 0.07f))) { GameCover(game, h * 0.62f) }
        } else {
            val px = tilePx(w)
            val choice = rememberArtChoice(wide, px, (px * (h / w)).toInt(), bottom)
            val scope = rememberCoroutineScope()
            val up = remember { Animatable(0f) }
            // It holds still: the row is what moves here.
            if (choice != null) KenBurns(
                rememberSizedRequest(choice.file, px), Modifier.fillMaxSize().graphicsLayer { alpha = up.value }, moving = false, alignment = choice.align,
                onShown = { scope.launch { up.animateTo(1f, Motion.timed(160)) } },
            )
            // Under the words only, out to nothing past the middle.
            Box(Modifier.fillMaxSize().drawBehind {
                val shade = listOf(0f to Color.Black.copy(alpha = 0.66f), 0.34f to Color.Black.copy(alpha = 0.46f), 0.66f to Color.Transparent)
                val x = if (rtl) size.width else 0f
                drawRect(Brush.horizontalGradient(*shade.toTypedArray(), startX = x, endX = size.width - x))
            })
        }
        Column(
            Modifier.fillMaxHeight().width(w * 0.56f).padding(start = h * 0.18f, top = h * 0.1f, bottom = h * 0.1f),
            verticalArrangement = Arrangement.spacedBy(h * 0.05f, Alignment.CenterVertically), horizontalAlignment = Alignment.Start,
        ) {
            if (logo != null) AsyncImage(
                rememberSizedRequest(logo, tilePx(w * 0.44f)), game.title, Modifier.width(w * 0.42f).height(h * 0.46f),
                contentScale = ContentScale.Fit, alignment = if (rtl) Alignment.CenterEnd else Alignment.CenterStart,
            ) else if (!named) {
                val style = MaterialTheme.typography.titleLarge.forNames().onArt()
                val title: @Composable (Float, Int) -> Unit = { size, lines ->
                    Text(game.title, style = style.copy(fontSize = size.sp, lineHeight = (size * 1.18f).sp), color = Color.White, maxLines = lines, overflow = TextOverflow.Ellipsis)
                }
                FirstThatFits(Modifier, { title(24f, 1) }, { title(19f, 1) }, { title(16f, 2) })
            }
            val words: @Composable (String) -> Unit = { Text(it, style = MaterialTheme.typography.titleSmall.onArt(), color = Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            // Two facts of a game of its own, or where the banner is small the one.
            if (own && line != null) FirstThatFits(Modifier, { words(says) }, { words(bannerLine(game)) }) else words(says)
        }
    }
}
