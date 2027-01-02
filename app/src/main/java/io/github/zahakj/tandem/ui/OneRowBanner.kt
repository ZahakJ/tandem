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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.Buttons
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

/*
 * The banner above or below one row (OneRow.PARTS), always about what is highlighted: of a system, folder or collection
 * one of its games, of a game that game itself, and of anything without games its own (OneRowStage.kt).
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

/** The one of its games on [item]'s banner, chosen off the main thread; null until then, or when there is none to show. [here]: the home is in front. */
@Composable
private fun rememberBannerGame(item: GridItem, here: Boolean, looked: () -> Unit): Game? {
    var picked by remember(item.key) { mutableStateOf(BannerPicks.shown.still(item.key, System.currentTimeMillis())) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val all = Libraries.all
    val view = Privacy.view
    if (here) LaunchedEffect(item.key, item.games, all, view, NewWrap.waits) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                picked = withContext(Dispatchers.Default) {
                    val no = WeekStore.state.notForMe
                    // Never a present: another game, or the folder's own look where there is no other.
                    val pool = NewWrap.told(item.games)
                    // A game still on the PC can't be played at once: only where there is no other.
                    val local = pool.filter { it.remote == null }.ifEmpty { pool }
                    BannerPicks.shown.of(item.key, local, System.currentTimeMillis(), { it.key }, { !Privacy.isHidden(it) && it.key !in no }, { g -> Libraries.of(g)?.keyArt(g) != null })?.key
                }
                looked()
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

/** The banner due on one side of the row: [room] tall, in a side [tall] over all, away from the icons. */
internal class BannerOf(val item: GridItem, val r: OneRow, val room: Dp, val tall: Dp, val above: Boolean, val named: Boolean)

/** One tile's banner in [BannerHold]: [there] is something of it, [drawn] its pictures too. */
internal class BannerLayer(var item: GridItem, start: Float) {
    val alpha = Animatable(start)
    var there by mutableStateOf(false)
    var drawn by mutableStateOf(false)
}

/** The layer a banner is made in, which hears when it is drawn; null anywhere else. */
internal val LocalBannerLayer = compositionLocalOf<BannerLayer?> { null }

/** Which [BannerLayer] a picture on the screen is, for the tests that count them. */
internal val BannerLayerKey = androidx.compose.ui.semantics.SemanticsPropertyKey<BannerLayer>("BannerLayer")

/** The longest a banner waits for its own pictures (ms), behind the one before. */
private const val BANNER_WAIT = 500L

private fun heavy(item: GridItem) = item.game != null || item.games.isNotEmpty()

/**
 * The banner from tile to tile: the one before stays whole until the next one is drawn behind it, and that one comes in
 * softly over it, so no frame is without one. There are never more than these two: one still waiting makes way for a
 * newer one, and one that is coming in is all there before the next is made. While the highlight runs along the row none is built. [late]: a choice put
 * it here, and the icons go out of its way first.
 */
@Composable
internal fun BannerHold(of: BannerOf?, here: Boolean, late: Boolean) {
    val layers = remember { mutableStateListOf<BannerLayer>().apply { if (of != null && !late && !heavy(of.item)) add(BannerLayer(of.item, 1f)) } }
    val last = remember { arrayOfNulls<BannerOf>(1) }
    if (of != null) { last[0] = of; layers.firstOrNull { it.item.key == of.item.key }?.item = of.item }
    val due = rememberUpdatedState(of)
    val after = rememberUpdatedState(late)
    LaunchedEffect(Unit) {
        // One thing after the other, never started over by a step: what has begun to come in comes in to its end.
        while (true) {
            val shown = layers.firstOrNull()
            snapshotFlow { due.value?.item?.key }.first { it != shown?.item?.key }
            val to = due.value
            if (to == null) {
                shown?.alpha?.animateTo(0f, Motion.fade(90))
                layers.clear()
                continue
            }
            val key = to.item.key
            /** Waits for [ok], [ms] at the most; true when something else is highlighted by then. */
            suspend fun passed(ms: Long, ok: () -> Boolean): Boolean {
                withTimeoutOrNull(ms) { snapshotFlow { due.value?.item?.key != key || ok() }.first { it } }
                return due.value?.item?.key != key
            }
            val rest = if (after.value && shown == null) 100L else if (Buttons.repeat || heavy(to.item)) REST else 0L
            if (rest > 0L && passed(rest) { false }) continue
            val next = BannerLayer(due.value?.item ?: to.item, 0f)
            layers += next
            if (passed(Long.MAX_VALUE) { next.there } || passed(BANNER_WAIT) { next.drawn }) { layers.remove(next); continue }
            next.alpha.animateTo(1f, Motion.timed(170))
            layers.removeAll { it !== next }
        }
    }
    val o = last[0] ?: return
    if (layers.isNotEmpty()) Box(Modifier.fillMaxWidth().height(o.tall).padding(top = if (o.above) 0.dp else o.tall - o.room)) {
        for (l in layers) key(l.item.key) {
            Box(Modifier.semantics { this[BannerLayerKey] = l }.graphicsLayer { alpha = l.alpha.value }) {
                CompositionLocalProvider(LocalBannerLayer provides l) { RowBanner(l.item, o.room, o.r, o.named, here && l.item.key == of?.item?.key) }
            }
        }
    }
}

/** The banner of [item], [h] tall: as wide as reads as one picture. A tap opens the game, as on a cover. */
@Composable
internal fun RowBanner(item: GridItem, h: Dp, r: OneRow, named: Boolean, here: Boolean) {
    if (item.kind == TileKind.Empty) return
    val own = item.game
    val none = own == null && item.games.isEmpty()
    var looked by remember(item.key) { mutableStateOf(false) }
    val game = if (none) null else own ?: rememberBannerGame(item, here) { looked = true }
    if (!none && game == null && !looked) return
    LocalBannerLayer.current?.let { l -> SideEffect { l.there = true } }
    val start = r.place == "start"
    BoxWithConstraints(Modifier.fillMaxWidth().height(h).padding(horizontal = 30.dp), contentAlignment = if (start) Alignment.CenterStart else Alignment.Center) {
        val w = minOf(maxWidth, h * WIDE)
        if (game == null) OwnBanner(item, r, named, w, h)
        else key(game.key) { ArtCard { BannerCard(game, own != null, own != null && named, r, item.color, w, h) } }
    }
}

/** The widest a banner is, in its heights: key art is seldom wider, and a wider crop is only a strip of it. */
private const val WIDE = 4.4f

/** The shade under a banner's words, from their side on: place to depth. */
private val BannerShade = arrayOf(0f to 0.66f, 0.34f to 0.46f, 0.66f to 0f)

/** [named]: its name stands beside the icon already. */
@Composable
internal fun BannerCard(game: Game, own: Boolean, named: Boolean, r: OneRow, color: Color, w: Dp, h: Dp) {
    // Hidden while it is here, nothing of it stays, not even while it makes way: its card is empty from the next frame on.
    if (!Privacy.canShow(game)) {
        LocalBannerLayer.current?.let { l -> SideEffect { l.drawn = true } }
        Box(Modifier.size(w, h).clip(rounded(h * 0.14f)).background(lerp(color, Palette.Night, 0.5f)))
        return
    }
    val bottom = LocalScreenSlot.current == ScreenSlot.Bottom
    val hides = NewWrap.hides(game)
    val found = rememberBackdrops(game, bottom)
    val cands = if (hides) emptyList() else found
    // A box is no banner: a game with nothing wide has its cover on its colour.
    val wide = remember(cands) { cands.filter { it.kind != Backdrop.Kind.Box } }
    val logo = remember(game.key, game.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.logo(game) }.takeIf { !hides && (!named || r.name != "logo") }
    val line = if (hides) null else remember(game.key, game.meta, Lang.revision.intValue) {
        // Of a game that is highlighted itself, the line by its name says the one thing and this the other.
        if (own && r.facts && r.bottom != "details" && Store.settings.look.gridDetails == "spotlight") {
            listOfNotNull(game.meta.playSeconds.takeIf { it >= 60 }?.let { Tx.s(R.string.grid_played_for, formatPlayLong(it)) }, bannerLine(game)).distinct().joinParts()
        } else if (own) null else bannerLine(game)
    }
    val says = line ?: gameFactsLine(game)
    val tint = if (own) SystemColors.of(game.platform.id) else color
    val rtl = startSign < 0f
    // All of its pictures, or as many as there are: then it may be shown (BannerHold).
    val layer = LocalBannerLayer.current
    var artIn by remember(wide.isEmpty()) { mutableStateOf(wide.isEmpty()) }
    var logoIn by remember(logo) { mutableStateOf(logo == null) }
    if (layer != null && artIn && logoIn) SideEffect { layer.drawn = true }
    Box(
        Modifier.size(w, h).clip(rounded(h * 0.14f)).background(lerp(tint, Palette.Night, 0.5f))
            .pointerInput(game.key) { detectTapGestures { Sounds.select(); Nav.openMenu(game) } },
    ) {
        val spot = rememberArtSpot(white = true, every = true)
        if (wide.isEmpty()) {
            val sweep = lerp(tint, Palette.Night, 0.25f)
            ColorSweep(sweep, Modifier.fillMaxSize().artGround(remember(sweep, tint, rtl) { sweepLight(sweep, lerp(tint, Palette.Night, 0.5f), rtl) }).mirroredInRtl())
            Box(Modifier.fillMaxSize().sideShade(spot))
            Box(Modifier.align(Alignment.CenterEnd).padding(end = h * 0.24f).size(h * 0.62f, h * 0.82f).clip(rounded(h * 0.07f))) { GameCover(game, h * 0.62f) }
        } else {
            val px = tilePx(w)
            val choice = rememberArtChoice(wide, px, (px * (h / w)).toInt(), bottom)
            val scope = rememberCoroutineScope()
            val up = remember { Animatable(0f) }
            // It holds still: the row is what moves here.
            val fade = remember(rtl) { ArtFade(Color.Black) { x, _ -> 1f - ArtFade.along(if (rtl) 1f - x else x, *BannerShade) } }
            if (choice != null) androidx.compose.runtime.CompositionLocalProvider(LocalArtFade provides fade) { KenBurns(
                rememberSizedRequest(choice.file, px), Modifier.fillMaxSize().graphicsLayer { alpha = up.value }, moving = false, alignment = choice.align,
                onShown = { scope.launch { if (layer != null && layer.alpha.value == 0f) up.snapTo(1f); artIn = true; up.animateTo(1f, Motion.timed(160)) } },
            ) }
            // Under the words only, out to nothing past the middle.
            Box(Modifier.fillMaxSize().drawBehind {
                val x = if (rtl) size.width else 0f
                drawRect(Brush.horizontalGradient(*BannerShade.map { (at, a) -> at to Color.Black.copy(alpha = a) }.toTypedArray(), startX = x, endX = size.width - x))
            }.sideShade(spot))
        }
        Column(
            Modifier.fillMaxHeight().width(w * 0.56f).padding(start = h * 0.18f, top = h * 0.1f, bottom = h * 0.1f),
            verticalArrangement = Arrangement.spacedBy(h * 0.05f, Alignment.CenterVertically), horizontalAlignment = Alignment.Start,
        ) {
            // The line under it is measured first and always whole; the logo or the name has what is left.
            if (logo != null) AsyncImage(
                rememberSizedRequest(logo, tilePx(w * 0.44f)), game.title, Modifier.weight(1f, fill = false).width(w * 0.42f).height(h * 0.46f),
                contentScale = ContentScale.Fit, alignment = if (rtl) Alignment.CenterEnd else Alignment.CenterStart,
                onSuccess = { logoIn = true }, onError = { logoIn = true },
            )
            ArtWords(spot = spot, pane = false, verticalArrangement = Arrangement.spacedBy(h * 0.05f)) {
            if (logo == null && !named) {
                val style = MaterialTheme.typography.titleLarge.forNames().artText()
                val title: @Composable (Float, Int) -> Unit = { size, lines ->
                    Text(nameOf(game), style = style.copy(fontSize = size.sp, lineHeight = (size * 1.18f).sp), color = Color.White, maxLines = lines, overflow = TextOverflow.Ellipsis)
                }
                // Smaller before shorter: one line has dots only in the smallest letters, so along a row a longer name is never the larger one.
                NameThatFits(
                    Modifier.weight(1f, fill = false),
                    true to { title(24f, 1) }, true to { title(19f, 1) }, false to { title(16f, 2) }, false to { title(14f, 2) },
                    true to { title(16f, 1) }, true to { title(14f, 1) }, false to { title(12f, 1) },
                )
            }
            // With large text a low banner keeps the line near its normal size: never larger than the smallest name, and with room for its words.
            val plain = MaterialTheme.typography.titleSmall.artText()
            val small = with(LocalDensity.current) {
                val full = plain.fontSize.toDp()
                val dp = minOf(full, maxOf(plain.fontSize.value.dp, minOf(12.sp.toDp(), h * 0.18f)))
                if (dp < full) plain.copy(fontSize = dp.toSp(), lineHeight = plain.lineHeight * (dp / full)) else plain
            }
            val words: @Composable (String) -> Unit = { SignText(it, small, artWhite(0.92f)) }
            // Two facts of a game of its own, or where the banner is small the one.
            if (own && line != null) FirstThatFits(Modifier, { words(says) }, { words(bannerLine(game)) }) else words(says)
            }
        }
    }
}

/** The first of [choices] that is no taller than there is room, and, where it is marked, has all of the name on its line; else the last one. */
@Composable
private fun NameThatFits(modifier: Modifier, vararg choices: Pair<Boolean, @Composable () -> Unit>) {
    Layout(content = { for ((_, name) in choices) Box { name() } }, modifier = modifier) { all, c ->
        val at = all.indices.firstOrNull { i ->
            (!choices[i].first || all[i].maxIntrinsicWidth(c.maxHeight) <= c.maxWidth) && all[i].minIntrinsicHeight(c.maxWidth) <= c.maxHeight
        } ?: all.lastIndex
        val name = all[at].measure(c.copy(minWidth = 0, minHeight = 0))
        layout(name.width.coerceIn(c.minWidth, c.maxWidth), name.height.coerceIn(c.minHeight, c.maxHeight)) { name.placeRelative(0, 0) }
    }
}
