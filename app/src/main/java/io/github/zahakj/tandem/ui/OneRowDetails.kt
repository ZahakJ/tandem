package io.github.zahakj.tandem.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.byOnceDescending
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * What goes with the highlighted tile in the one-row view (OneRow.kt), all of it a step behind the highlight
 * (Selection.follow with later): its name, a line of facts and what is inside under the row, and its colour over the
 * wallpaper of both screens. The other screen's banner is in Spotlight.kt.
 */

/** What is inside a tile, for the strip under the row. */
private sealed interface Inside {
    data class Cover(val game: Game) : Inside
    class Picture(val file: File, val open: () -> Unit) : Inside
    class Note(val title: String, val text: String, val open: () -> Unit) : Inside
    data class Try(val look: StarterLook) : Inside
}

/** What stands above the icons and what stands below them, over the whole room of the row; nothing of it is in the way of a finger on the icons. */
@Composable
internal fun OneRowDetails(items: List<GridItem>, card: Game?, r: OneRow, plan: RowPlan, modifier: Modifier) {
    if (r.shows("banner")) BarLines.Keep()
    // Read here, not by the caller, so a step recomposes only these.
    val item = rowsOwn(IconGrid.told(items, LocalContext.current, card)) ?: return
    // Coming here from more rows, the icons still cross this room: the words wait until they are nearly there.
    val zoomed = remember { IconGrid.zooming }
    val covered = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || IconGrid.menu != null ||
        IconGrid.openFolder != null || IconGrid.adding || IconGrid.moving != null || FolderPopup.route != null || StartMenu.open || zoomed && IconGrid.zooming
    val shown = animateFloatAsState(if (covered) 0f else 1f, Motion.fade(if (covered) 90 else 200), label = "one-row-details")
    val seen = modifier.graphicsLayer { alpha = shown.value }
    // An app in the dock has its name at the dock, not under the icon in the middle: it goes there and comes back.
    val docked = item.key.startsWith(IconGrid.DOCKED)
    val way = animateFloatAsState(if (docked) 1f else 0f, Motion.timed(200), label = "one-row-dock")
    val down = Modifier.graphicsLayer { translationY = (plan.dockTop - plan.textTop).toPx() * way.value }
    RowSide(RowSideOf(item, r, plan, false, docked), !covered, Modifier.padding(top = plan.textTop - RowEdge).wordsGlide(r, plan.textTop).then(down).then(seen))
    // In the dock, what stands above stays the row's own, dim as its icons: it is there again on the way back, and a step in
    // the dock builds nothing of it.
    val rows = remember { arrayOfNulls<GridItem>(1) }
    if (!docked) rows[0] = item
    val dim = Modifier.graphicsLayer { alpha = 1f - 0.55f * way.value }
    // Not there at all for a row with nothing above it; once there, what goes from it can go out.
    val had = remember { booleanArrayOf(false) }
    val began = remember { r }
    if (plan.aboveH > 0.dp) had[0] = true
    rows[0]?.takeIf { had[0] }?.let { above -> Box(Modifier.fillMaxWidth().height(plan.top + RowEdge), contentAlignment = Alignment.BottomCenter) {
        RowSide(RowSideOf(above, r, plan, true, false), !covered, Modifier.wordsGlide(r, plan.top).then(seen).then(dim), chosen = r != began)
    } }
}

/** What a side has past its words towards the icons, for the tails of a large letter while it fades. */
private val RowEdge = 6.dp

/** One side of the row, as it was when it was drawn: what goes out keeps its own look. */
private class RowSideOf(val item: GridItem, val r: OneRow, val plan: RowPlan, val above: Boolean, val docked: Boolean) {
    /** The name and the facts are on this side; an app's in the dock always below, alone. */
    val words = (docked || plan.nameAbove == above) && plan.name + plan.facts > 0.dp
    /** How tall the part on this side is, and what it is; "none" where there is no room for it. */
    val room: Dp = plan.part(above)
    val part: String = if (room > 0.dp && !docked) r.part(above) else "none"
    val key: Any = listOf(item.key, words, part)
    /** It is here because a choice was changed, not because of a step: its part waits until the icons are out of its way. */
    var chosen = false
    /** No taller than what is on it: while it fades it is a picture of its own, and that costs by its size. */
    val tall: Dp = RowEdge + if (above) plan.aboveH else (if (words) plan.name + plan.facts else 0.dp) + if (part != "none") RowPlan.SPACE + room else 0.dp
}

/** The name and the facts next to the icons, and past them the part of that side. */
@Composable
private fun RowSide(side: RowSideOf, here: Boolean, modifier: Modifier, chosen: Boolean = false) {
    val rtl = startSign < 0f
    val before = remember { arrayOfNulls<RowSideOf>(1) }
    side.chosen = before[0].let { b -> if (b == null) chosen else if (b.key == side.key) b.chosen else b.item.key == side.item.key }
    before[0] = side
    Box(modifier.fillMaxWidth(), contentAlignment = if (side.above) Alignment.BottomCenter else Alignment.TopCenter) {
    KeyedContent(
        side, Modifier.fillMaxWidth(), contentKey = { it.key },
        // One name at a time: the old one is gone before the new one reads.
        // After a choice the name is the same one, and stays.
        transitionSpec = {
            (if (targetState.value.chosen) fadeIn(Motion.fade(50)) togetherWith fadeOut(Motion.fade(90))
            else fadeIn(Motion.timed(170, 50)) togetherWith fadeOut(Motion.fade(70))) using null
        },
        contentAlignment = if (side.above) Alignment.BottomCenter else Alignment.TopCenter, label = "one-row",
    ) { s ->
        val it = s.item
        val r = s.r
        val plan = s.plan
        // The dock is in the middle, wherever the chosen icon is.
        val start = r.place == "start" && !s.docked
        // A game with nothing to show beside its name: the name and the facts take that room, larger.
        val shots = it.game?.takeIf { s.part == "inside" }?.let { g -> picturesOf(g) }
        val none = shots != null && shots.isEmpty()
        val tight = none && s.words
        // Set in as much less room as they are drawn larger, so that a long name still ends on the screen.
        val wide = Modifier.fillMaxWidth(if (tight) 1f / ALONE else 1f)
        val pad = if (tight) 30.dp / ALONE else 30.dp
        val alone = animateFloatAsState(if (tight) 1f else 0f, Motion.timed(160), label = "one-row-alone")
        val come = remember { if (s.chosen && !Motion.still) Animatable(0f) else null }
        if (come != null) LaunchedEffect(Unit) { come.animateTo(1f, Motion.timed(130, 100)) }
        // While the highlight runs along the row nothing but the names is built; the themes drawn small, which are much at
        // once, always wait until it rests. The banner has its own way from one to the next (BannerHold).
        var rests by remember { mutableStateOf(s.part == "none" || s.chosen || !(Snapshot.withoutReadObservation { Buttons.repeat } || it.builtIn?.id == "themes")) }
        if (!rests) LaunchedEffect(Unit) { delay(REST); rests = true }
        val part: @Composable () -> Unit = {
            if (s.part != "none" && s.part != "banner" && it.kind != TileKind.Empty && rests) {
                if (!s.above) Spacer(Modifier.height(RowPlan.SPACE))
                when {
                    // With its name on the other side, a game without pictures says here how far you are.
                    s.part == "facts" || none && !s.words -> BigFacts(it, s.room, start)
                    else -> InsideStrip(it, s.room, start, shots.orEmpty())
                }
                if (s.above) Spacer(Modifier.height(RowPlan.SPACE))
            } else if (s.above && s.part != "none") Spacer(Modifier.height(s.room + RowPlan.SPACE))
        }
        Column(
            Modifier.fillMaxWidth().height(s.tall).padding(top = if (s.above) 0.dp else RowEdge, bottom = if (s.above) RowEdge else 0.dp).graphicsLayer {
                scaleX = 1f + (ALONE - 1f) * alone.value; scaleY = scaleX
                translationY = s.room.toPx() * 0.16f * alone.value * if (s.above) -1f else 1f
                transformOrigin = TransformOrigin(if (!start) 0.5f else if (rtl) 1f else 0f, if (s.above) 1f else 0f)
            },
            horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            val parted: @Composable () -> Unit = { if (come == null) part() else Column(Modifier.graphicsLayer { fadeWhole(come.value) }, horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) { part() } }
            if (s.above) parted()
            // A game whose playing the other screen shows says what it is instead: its system, year and kind.
            val line = if (!s.words || plan.facts <= 0.dp) "" else if (it.game != null && r.bottom != "details" && Store.settings.look.gridDetails == "spotlight") gameFactsLine(it.game)
            else fromLibrary(it.key, it.games, Lang.revision.intValue) { factsLine(it) }
            // Right over the dock, with a line of facts or without.
            val noFacts = s.docked && line.isEmpty()
            if (noFacts) Spacer(Modifier.height(plan.facts))
            if (s.words) Column(wide.underTheRest().padding(horizontal = pad), horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) {
                // The words on whatever is behind the row, one soft ground round them; a pale one never round a white logo.
                val spot = rememberArtSpot(every = true)
                val all = Themes.live.dark || r.name != "logo"
                val side = if (start) Alignment.CenterStart else Alignment.Center
                ArtWords(spot = spot, on = all, horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) {
                    if (plan.name > 0.dp) Box(Modifier.height(plan.name), contentAlignment = side) { RowName(it, r.name, plan.name, if (start) TextAlign.Start else TextAlign.Center) }
                    if (plan.facts > 0.dp && !noFacts) Box(Modifier.height(plan.facts), contentAlignment = side) {
                        if (line.isNotEmpty()) ArtWords(spot = spot, on = !all) { SignText(line, MaterialTheme.typography.titleSmall.overArt(), artInk(lerp(it.color, Palette.Text, 0.62f))) }
                    }
                }
            }
            if (!s.above) parted()
        }
    }
    BannerHold(if (side.part == "banner" && side.item.kind != TileKind.Empty) BannerOf(side.item, side.r, side.room, side.tall, side.above, side.plan.name > 0.dp) else null, here, side.chosen)
    }
}

/** How deep [RowArt]'s veil is from top to bottom. */
private val VeilFoot = arrayOf(0f to 0.3f, 0.2f to 0.26f, 0.5f to 0.5f, 0.68f to 0.8f, 1f to 0.9f)

/** The main colour of the art seen before, by file ([RowArt]'s veil). */
private val VeilColors = android.util.LruCache<String, Int>(128)

/** Which pictures [picturesOf] found, by game, so the ones seen before are there at once. */
private val PicturesSeen = android.util.LruCache<String, List<File>>(64)

/** [game]'s own screenshots and scraped ones, or none at all where there would be only one: null until they are looked up. */
@Composable
private fun picturesOf(game: Game): List<File>? {
    if (NewWrap.hides(game)) return emptyList()
    val bottom = LocalScreenSlot.current == ScreenSlot.Bottom
    val shots = BarGallery.shots
    val found by produceState(PicturesSeen[game.key], game.key, shots, game.meta, io.github.zahakj.tandem.inside.GamePictures.revision) {
        value = withContext(Dispatchers.IO) {
            val lib = Libraries.of(game)
            // What fills the screen behind the row is not shown twice.
            val behind = lib?.keyArt(game, bottom)
            val own = shots.filter { it.game?.key == game.key && !it.video }.map { it.file }
            (own + lib?.backdrops(game).orEmpty().filter { it.kind == Backdrop.Kind.Play || it.kind == Backdrop.Kind.Title }.map { it.file })
                .distinct().filter { it != behind }.take(6).let { if (it.size < 2) emptyList() else it }
        }.also { PicturesSeen.put(game.key, it) }
    }
    return found
}

@Composable
private fun RowName(item: GridItem, how: String, room: Dp, align: TextAlign) {
    val logo = if (how != "logo") null else remember(item.key, item.game?.meta, IconPacks.version, io.github.zahakj.tandem.inside.GamePictures.revision, if (item.game == null) NewWrap.waits else null) {
        item.game?.let { g -> Libraries.of(g)?.logo(g) } ?: FolderLooks.logo(item)
    }.takeUnless { NewWrap.hides(item.game) }
    if (logo != null) AsyncImage(
        rememberSizedRequest(logo, 700), item.title, Modifier.fillMaxHeight().padding(vertical = 5.dp).widthIn(max = 340.dp), contentScale = ContentScale.Fit,
    ) else {
        val large = room >= 40.dp
        val style = (if (large) MaterialTheme.typography.headlineSmall.copy(fontSize = 27.sp, lineHeight = 32.sp) else MaterialTheme.typography.titleLarge).forNames().overArt()
        val name: @Composable (Float, Int) -> Unit = { size, lines ->
            Text(nameOf(item.game, item.title), style = if (size == 0f) style else style.copy(fontSize = size.sp, lineHeight = (size * 1.18f).sp), color = Palette.Text, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align)
        }
        // A long one is smaller before it is on two lines, and there before it is cut.
        val free = Modifier.wrapContentHeight(unbounded = true)
        if (large) FirstThatFits(free, { name(0f, 1) }, { name(21f, 1) }, { name(16.5f, 2) }) else FirstThatFits(free, { name(0f, 1) }, { name(16f, 1) }, { name(13.5f, 2) })
    }
}

/** How long the highlight is on a tile before the heavier parts of it are built. */
internal const val REST = 130L

/** How much larger a game's name is with nothing under it. */
private const val ALONE = 1.3f

private fun playedOf(item: GridItem): Long = item.game?.meta?.playSeconds ?: item.games.sumOf { it.meta.playSeconds }
private fun lastOf(item: GridItem): Long = item.game?.meta?.lastPlayed ?: item.games.maxOfOrNull { it.meta.lastPlayed } ?: 0L

/** "48 games · Played 212 h · Last played yesterday"; an app or a tool says what it is. */
private fun factsLine(item: GridItem): String {
    val played = playedOf(item)
    val last = lastOf(item)
    val facts = listOfNotNull(
        item.game?.platform?.name ?: item.detail.takeIf { it.isNotBlank() } ?: item.type.takeIf { it.isNotBlank() && item.blurb.isBlank() },
        if (played >= 60) Tx.s(R.string.grid_played_for, formatPlayLong(played)) else null,
        if (last > 0) Tx.s(R.string.grid_row_last_played, Dates.relative(last)) else null,
    )
    return if (facts.size > 1 || item.blurb.isBlank()) facts.joinParts() else (facts + item.blurb).joinParts()
}

/** The facts in large, side by side: how many games, the time played, the last time. */
@Composable
private fun BigFacts(item: GridItem, h: Dp, start: Boolean) {
    val facts = fromLibrary(item.key, item.games, Lang.revision.intValue) {
        val played = playedOf(item)
        val last = lastOf(item)
        listOfNotNull(
            if (item.game == null && item.games.isNotEmpty()) "${item.games.size}" to Tx.s(R.string.apps_journal_games) else null,
            if (played >= 60) formatPlayLong(played) to Tx.s(R.string.screens_fact_play_time) else null,
            item.game?.meta?.playCount?.takeIf { it > 0 }?.let { "$it" to Tx.s(R.string.screens_fact_times_played) },
            if (last > 0) Dates.relative(last) to Tx.s(R.string.screens_fact_last_played) else null,
        )
    }
    Box(Modifier.fillMaxWidth().height(h).padding(horizontal = 30.dp), contentAlignment = if (start) Alignment.CenterStart else Alignment.Center) { ArtWords(spot = rememberArtSpot(every = true)) { Row(
        horizontalArrangement = Arrangement.spacedBy(34.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((value, label) in facts) Column(horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge.overArt(), color = Palette.Text, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium.overArt(), color = artInk(Palette.Muted), maxLines = 1)
        }
    } } }
}

/** The strip of what is inside [item], [h] tall: only as many as fit whole. It is there to look at; a tap opens one. */
@Composable
private fun InsideStrip(item: GridItem, h: Dp, start: Boolean, pictures: List<File>) {
    val builtIn = item.builtIn?.id
    if (builtIn == "gallery") BarGallery.Keep()
    val shots = BarGallery.shots
    val inside = fromLibrary(item, Privacy.view, shots, pictures, ExtrasStore.notes, Lang.revision.intValue) { insideOf(item, builtIn, shots, pictures) }
    val ratio = when (inside.firstOrNull()) { is Inside.Picture, is Inside.Try -> 16f / 9f; is Inside.Note -> 2.5f; else -> 0.76f }
    val space = 12.dp
    val w = h * ratio
    BoxWithConstraints(Modifier.fillMaxWidth().height(h).padding(horizontal = 30.dp), contentAlignment = if (start) Alignment.CenterStart else Alignment.Center) {
        val fit = ((maxWidth + space) / (w + space)).toInt().coerceIn(1, 10)
        Row(horizontalArrangement = Arrangement.spacedBy(space)) {
            for (one in inside.take(fit)) InsideCard(one, w, h)
        }
    }
}

@Composable
private fun InsideCard(one: Inside, w: Dp, h: Dp) {
    val shape = rounded(h * 0.1f)
    val open: () -> Unit = {
        Sounds.select()
        when (one) {
            is Inside.Cover -> Nav.openMenu(one.game)
            is Inside.Picture -> one.open()
            is Inside.Note -> one.open()
            is Inside.Try -> Nav.go(Route.GetLook)
        }
    }
    Box(Modifier.width(w).height(h).clip(shape).pointerInput(one) { detectTapGestures { open() } }) {
        when (one) {
            is Inside.Cover -> GameCover(one.game, w)
            is Inside.Picture -> AsyncImage(rememberSizedRequest(one.file, tilePx(w)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            is Inside.Note -> Column(Modifier.fillMaxSize().background(Palette.Card.copy(alpha = 0.86f)).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text(one.title, style = MaterialTheme.typography.labelLarge.forNames(), color = Palette.Butter, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(one.text, style = MaterialTheme.typography.bodySmall, color = Palette.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            is Inside.Try -> ThemeMiniature(one.look.change(Store.allSettings.look), Modifier.fillMaxWidth().aspectRatio(16f / 9f), tile = 22.dp, spec = one.look.spec(Store.allSettings.look))
        }
    }
}

/** What to show of [item]: by kind, the newest first. Empty for an app: its name and facts say it. */
private fun insideOf(item: GridItem, builtIn: String?, shots: List<Shot>, pictures: List<File>): List<Inside> = when {
    item.game != null -> pictures.map { f -> Inside.Picture(f) { Nav.openMenu(item.game) } }
    builtIn == "gallery" -> shots.filter { !it.video }.take(8).map { s -> Inside.Picture(s.file) { item.open() } }
    builtIn == "themes" -> StarterLooks.all.take(6).map { Inside.Try(it) }
    builtIn == "journal" -> {
        val games = Libraries.games.associateBy { it.key }
        val notes = ExtrasStore.notes
        fun title(key: String) = games[key]?.takeIf { Privacy.canShow(it) }?.title
        val written = notes.sessions.entries.sortedByDescending { it.key.substringAfterLast('@').toLongOrNull() ?: 0L }
            .mapNotNull { (k, text) -> title(k.substringBeforeLast('@'))?.let { Inside.Note(it, text, item.open) } } +
            notes.games.entries.mapNotNull { (k, text) -> title(k)?.let { Inside.Note(it, text, item.open) } }
        written.take(6).ifEmpty { recent(games.values.filter { Privacy.canShow(it) && it.meta.lastPlayed > 0 }) }
    }
    else -> recent(item.games.filter { Privacy.canShow(it) && !NewWrap.hides(it) })
}

private fun recent(games: List<Game>): List<Inside> = games.byOnceDescending { it.meta.lastPlayed }.take(10).map { Inside.Cover(it) }

// --- The colour ----------------------------------------------------------------------------------------------------

/**
 * The highlighted tile's colour over the wallpaper of screen [slot] (never instead of it), behind the chosen icon on
 * the home's screen and behind the banner on the other. It eases from one colour to the next, read only as it is drawn.
 */
@Composable
internal fun OneRowGlow(slot: ScreenSlot) {
    val r = oneRowOf() ?: return
    if (Nav.route != Route.Home) return
    val how = if (slot == ScreenSlot.Bottom) r.glowBottom else r.glowTop
    if (how == "off") return
    val home = (slot == ScreenSlot.Bottom) == ScreenRoles.swapped
    val item = if (home) rowsOwn(IconGrid.spot) else skimSettled { IconGrid.spot }
    val tint = if (item != null) item.color.takeIf { item.kind != TileKind.Empty } else when (val on = Selection.page) {
        is Selected.GameItem -> SystemColors.of(on.game.platform.id)
        is Selected.App -> appTint(IconGrid.dockApp ?: on.pkg)
        else -> null
    }
    val color = animateColorAsState(tint ?: Color.Transparent, Motion.timed(260), label = "one-row-glow")
    val strength = if (how == "full") 0.62f else 0.3f
    val x = if (home && r.place == "start") 0.16f else 0.5f
    val rtl = startSign < 0f
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val c = color.value
            if (c.alpha < 0.01f) return@drawBehind
            val at = Offset(size.width * (if (rtl) 1f - x else x), size.height * 0.36f)
            drawRect(Brush.radialGradient(0f to c.copy(alpha = c.alpha * strength), 0.45f to c.copy(alpha = c.alpha * strength * 0.5f), 1f to c.copy(alpha = c.alpha * strength * 0.12f), center = at, radius = size.width * 0.62f))
        },
    )
    // A banner on this screen is the game's art already.
    val room = IconGrid.rowRoom
    val banner = r.shows("banner") && remember(room, r) { room == null || RowPlan.of(room.first, room.second, r).let { p -> r.above == "banner" && p.above > 0.dp || r.under == "banner" && p.under > 0.dp } }
    if (home && r.art && !banner) RowArt(slot, item?.game ?: (Selection.current as? Selected.GameItem)?.game?.takeIf { item == null }, r)
}

/** [now], what is highlighted, when that is the row's own. A folder over it highlights its own: the row stays as it was, for when it closes. */
@Composable
private fun rowsOwn(now: GridItem?): GridItem? {
    val on = IconGrid.spot
    val last = remember { arrayOfNulls<GridItem>(1) }
    // What the folder had highlighted: it still is for a moment after it closes, and may be on the row as well.
    val theirs = remember { arrayOfNulls<Any>(1) }
    val at: Any? = on?.key ?: Selection.page
    val open = IconGrid.openFolder != null || FolderPopup.route != null
    if (open) theirs[0] = at else if (at != theirs[0]) theirs[0] = null
    val other = open || theirs[0] != null || on != null && on.kind != TileKind.Empty && IconGrid.home?.slots?.contains(on.key) == false
    if (!other || last[0] == null) last[0] = now
    return last[0]
}

/**
 * The highlighted game's own art over the whole screen of the row (its video too, once you rest there), under a veil of
 * the art's own colour, deepened (its system's when it has none), so a green game stays green to the foot: light where the art is looked at, close round the strip on top and under the words. The
 * last game's art stays until the next one's is in.
 */
@Composable
private fun RowArt(slot: ScreenSlot, game: Game?, r: OneRow) {
    val shown = game?.takeIf { g -> !NewWrap.hides(g) && Libraries.of(g)?.keyArt(g, slot == ScreenSlot.Bottom) != null }
    val inks = rememberStripInks()
    val start = r.place == "start"
    KeyedContent(
        shown, Modifier.fillMaxSize(), contentKey = { it?.key },
        transitionSpec = { (EnterTransition.None togetherWith fadeOut(Motion.timed(240, if (targetState.value == null) 0 else 180))).apply { targetContentZIndex = if (targetState.value == null) 0f else 1f } },
        label = "one-row-art",
    ) { g ->
        // As large as the rest: the art going out shrank towards what takes no room.
        if (g == null) { Spacer(Modifier.fillMaxSize()); return@KeyedContent }
        val scope = rememberCoroutineScope()
        val up = remember { Animatable(0f) }
        val whole by remember { derivedStateOf { up.value >= 0.999f } }
        // Nothing of the wallpaper shows then: a video there holds its frame.
        WallpaperCover.Cover(slot, whole)
        val system = SystemColors.of(g.platform.id)
        var art by remember { mutableStateOf<File?>(null) }
        val ctx = LocalContext.current.applicationContext
        val own by produceState(art?.let { VeilColors[it.path] }, art) {
            val f = art ?: return@produceState
            value = VeilColors[f.path] ?: withContext(Dispatchers.IO) { runCatching { FolderArtCache.dominant(ctx, f.path) }.getOrNull()?.also { VeilColors.put(f.path, it) } }
        }
        val veil by animateColorAsState(lerp(own?.let(::Color) ?: system, Palette.Night, if (own != null) 0.8f else 0.86f), Motion.timed(140), label = "veil")
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = up.value }.background(veil)) {
            val under = lerp(own?.let(::Color) ?: system, Palette.Night, if (own != null) 0.8f else 0.86f)
            val fade = remember(under) { ArtFade(under) { _, y -> 1f - ArtFade.along(y, *VeilFoot) } }
            androidx.compose.runtime.CompositionLocalProvider(LocalArtFade provides fade) {
                HeroArt(g, Modifier.fillMaxSize(), video = r.bottom != "details", onArt = { art = it }, onShown = { scope.launch { up.animateTo(1f, Motion.timed(220)) } })
            }
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val foot = Brush.verticalGradient(*VeilFoot.map { (at, a) -> at to veil.copy(alpha = a) }.toTypedArray())
                // The strip keeps the ink it has on the wallpaper (StripInk): what is behind it here goes the other way.
                val strip = if (inks.start.luminance() > 0.5f) Color.Black else Color.White
                val edge = Brush.verticalGradient(0f to strip.copy(alpha = 0.55f), 1f to strip.copy(alpha = 0f), startY = 0f, endY = 84.dp.toPx())
                onDrawBehind { drawRect(foot); drawRect(edge) }
            })
        }
    }
}
