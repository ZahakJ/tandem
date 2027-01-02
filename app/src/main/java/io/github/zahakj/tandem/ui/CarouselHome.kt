package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.byOnceDescending
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.launch

/*
 * Carousel, the cinema: one game at a time. Its key art fills the screen, its box stands in the middle of a turning
 * reel of boxes, its logo and facts under it. The reel is games, never folders: L1 / R1 spin it to the next reel
 * (Recent, All games, each system, each collection), named on the strip above. X turns the box round to its back:
 * the story, the facts, two screenshots and what you've played of it; X or B turns it back. A plays.
 */

object CarouselMode {
    /** The reel on show, by key; null for the first (Recent when there is one). */
    var reel by mutableStateOf<String?>(null)
    /** The box in the middle shows its back (X). */
    var turned by mutableStateOf(false)
}

/** One reel of games: what L1 / R1 spin between. */
private data class Reel(val key: String, val label: String, val color: Color, val games: List<Game>, val apps: List<BuiltInApp> = emptyList()) {
    /** Its boxes' keys on the home. */
    val keys: List<String> = games.map { "g:${it.key}" } + apps.map { it.key }
}

private fun reels(libs: List<PlatformLibrary>, apps: List<BuiltInApp>): List<Reel> {
    val all = Collections.visibleGames()
    val recent = all.filter { it.meta.lastPlayed > 0 }.byOnceDescending { it.meta.lastPlayed }.take(30)
    return buildList {
        add(Reel("recent", Tx.s(R.string.home_world_recent), Palette.Mint, recent))
        add(Reel("all", Tx.s(R.string.home_world_all), Palette.Sky, all.sortedBy { it.title.lowercase() }))
        libs.forEach { lib ->
            val games = Collections.visible(lib.games).sortedBy { it.title.lowercase() }
            add(Reel("s:${lib.platform.id}", lib.platform.shortName, Palette.forName(lib.platform.id), games))
        }
        Collections.home().forEach { c -> add(Reel("col:${c.id}", c.title, c.color, c.games.filter { io.github.zahakj.tandem.Privacy.canShow(it) })) }
        // The last reel: Tandem's own apps that stand on the home (OwnApps.kt).
        add(Reel("apps", sectionName(GroupPaging.APPS), sectionColor(GroupPaging.APPS), emptyList(), apps))
    }.filter { it.keys.isNotEmpty() }
}

/** The Carousel home (see the top of this file). Composed by [HomeLayout] when there are games. */
@Composable
internal fun CarouselHome(libs: List<PlatformLibrary>) {
    val ctx = LocalContext.current
    val route = Route.Home.key
    val apps = OwnApps.home()
    val reels = fromLibrary(libs, io.github.zahakj.tandem.Privacy.view, Lang.revision.intValue, apps, carry = { old, new -> carried(old, new, key = { it.key }) }) { reels(libs, apps) }
    val reel = reels.firstOrNull { it.key == CarouselMode.reel } ?: reels.firstOrNull() ?: return
    // The home's remembered item is always one of this reel's boxes while the Carousel is the layout on. Put on from
    // another layout, the item remembered is that layout's (a grid tile, a collection): no box has that key, so a
    // request for the highlight found nothing, the first box only looked chosen, and the other screen kept showing
    // what the old layout had selected. Now the request lands on the reel's first box.
    // From the dock it lands on the box still in the middle.
    val keys = reel.keys
    fun middle(): String? = GroupPaging.middle(keys, FocusMemory.get(route), GroupPaging.last)
    val layer = LocalLayer.current
    if (Store.settings.look.homeLayout == "carousel") androidx.compose.runtime.SideEffect {
        // On a dock tile it stays there: what that tile opened gives the highlight back to it.
        val on = FocusMemory.get(route)
        if (on == null || on in keys || !on.startsWith("app:") || !PageFocus.stands(route, on, layer)) middle()?.let { FocusMemory.remember(route, it) }
    }
    val items = fromLibrary(reel, carry = { old, new -> carried(old, new, { a, b -> a.copy(open = b.open) == b }) { it.key } }) {
        reel.games.map { g ->
            val m = g.meta
            FlowItem(
                "g:${g.key}", g.title, listOfNotNull(g.platform.shortName, m.year?.toString(), m.genres.firstOrNull()?.let(Collections::tidyGenre)).joinParts(),
                Palette.forName(g.platform.id), Selected.GameItem(g), game = g,
            ) { NewWrap.press(ctx, g) }
        } + reel.apps.map { a -> FlowItem(a.key, a.title, a.blurb, a.color, a.onHomeSelected(), app = a) { a.open(ctx) } }
    }
    // The box in the middle: the one the reel's highlight is on, or was on before it went to the dock.
    val sel = Selection.current
    val current = (sel as? Selected.GameItem)?.game?.takeIf { g -> reel.games.any { it.key == g.key } }
        ?: reel.games.getOrNull(keys.indexOf(middle()))
    val app = if (current != null) null else reel.apps.firstOrNull { it.key == (sel as? Selected.App)?.pkg } ?: reel.apps.firstOrNull { it.key == middle() }
    var turned by CarouselMode::turned
    val turn = animateFloatAsState(if (turned) 1f else 0f, tween(if (Motion.style == AnimationStyle.Off) 0 else 420), label = "box-turn")
    val firstKey = remember { current?.key }
    LaunchedEffect(current?.key) { if (current?.key != firstKey) turned = false }

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /** Onto [to]'s first game. The old reel's boxes leave with the highlight on one of them, and the window hands it to
     * the dock meanwhile (seen on the Thor): ask again once the new reel is laid out. */
    fun land(to: Reel) {
        val first = to.keys.first()
        FocusMemory.remember(route, first)
        Nav.focusTick++
        scope.launch {
            repeat(3) {
                kotlinx.coroutines.delay(90)
                FocusMemory.remember(route, first)
                Nav.focusTick++
            }
        }
    }
    fun spin(by: Int) {
        val i = reels.indexOfFirst { it.key == reel.key }
        val to = reels[Math.floorMod(i + by, reels.size)]
        CarouselMode.reel = to.key
        turned = false
        Sounds.page()
        land(to)
    }
    InterceptButtons(true) { b ->
        val free = Nav.route == Route.Home && !Nav.overlayOpen && FolderPopup.route == null && Layers.top == null
        if (!free || !GroupPaging.free) return@InterceptButtons false
        when (b) {
            Button.L1, Button.R1 -> { spin(if (b == Button.R1) 1 else -1); true }
            Button.X -> {
                // An app has no back to its box.
                if (Store.settings.look.xButton == "swap" || app != null) return@InterceptButtons false
                // Nor a present, until it is opened.
                if (NewWrap.hides(current)) return@InterceptButtons true
                turned = !turned
                Sounds.page()
                true
            }
            else -> false
        }
    }
    BackHandler(enabled = turned && Nav.route == Route.Home && !Nav.overlayOpen) { turned = false }

    Box(Modifier.fillMaxSize()) {
        if (current != null) StudioStill { CarouselBackdrop(current) }
        Column(Modifier.fillMaxSize()) {
            if (Store.settings.look.dockTop) DockBar()
            val now = if (Store.settings.look.nowPlaying) nowPlaying() else null
            // Slim: the full card left the boxes a strip to stand in.
            NowPlayingSlot(now, slim = true)
            GroupStrip(
                reels.map { StripGroup(it.key, it.label, it.color) }, reel.key, Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp), chips = 6,
            ) { key ->
                CarouselMode.reel = key
                turned = false
                reels.firstOrNull { it.key == key }?.let(::land)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // Boxes as tall as the room leaves, at a box's shape; the back opens out wider than the front.
                val cardH = (maxHeight - FocusRoom * 2).coerceIn(40.dp, 250.dp)
                val cardW = cardH * 0.72f
                androidx.compose.runtime.key(reel.key) {
                    Coverflow(route, items, cardW, cardH, Modifier.fillMaxSize(), turn = turn)
                }
                val sign = startSign
                if (turn.value > 0.5f && current != null) {
                    BoxBack(
                        current,
                        Modifier.align(Alignment.Center).size((cardH * 2f).coerceIn(360.dp, maxWidth - 40.dp), (maxHeight - 8.dp).coerceAtLeast(cardH)).graphicsLayer {
                            // Turns in from edge-on as the front turns away.
                            rotationY = 180f * (1f - turn.value) * sign
                            cameraDistance = 14f * density
                        },
                    )
                }
            }
            if (current != null) CarouselCaption(current, turned)
            else if (app != null) Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FlowCaption(app.title, app.blurb, Palette.Text.copy(alpha = 0.85f))
                if (!ScreenRoles.alone) {
                    if (hintsHere()) { HomeHints.SaysA(); Spacer(Modifier.height(6.dp)) }
                    FitHints(Modifier.awayWhileTrying()) { CarouselHints(null, false) }
                }
            }
            if (!Store.settings.look.dockTop) DockBar() else if (!ScreenRoles.alone) Spacer(Modifier.height(18.dp))
            HomeFoot({ sel == Selected.Home || (if (app != null) (sel as? Selected.App)?.pkg == app.key else (sel as? Selected.GameItem)?.game?.key == current?.key) }) { CarouselHints(current, turned) }
        }
    }
}

/** What the buttons do for the box in the middle. */
@Composable
private fun RowScope.CarouselHints(game: Game?, turned: Boolean) {
    if (game == null) {
        ButtonHint("A", Tx.s(R.string.library_app_hint_open), Palette.Mint)
        ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, glyph = Glyph.Menu)
        return
    }
    val running = runningOf(game)
    ButtonHint("A", ShopWords.press(game) ?: Tx.s(if (running != null) R.string.home_resume_hint_resume else R.string.screens_hint_play), Palette.Mint)
    if (Store.settings.look.xButton != "swap" && !NewWrap.hides(game)) ButtonHint("X", Tx.s(if (turned) R.string.home_carousel_front else R.string.home_carousel_back), Palette.Sky)
    if (running != null) CloseHint(running, Tx.s(R.string.common_close))
    else ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, glyph = Glyph.Menu)
}

/** The highlighted game's key art across the whole screen, up under the top bar, fading into the night at the bottom. */
@Composable
private fun CarouselBackdrop(game: Game) {
    val slot = LocalScreenSlot.current
    val hero = remember(game.key, slot, game.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.keyArt(game, slot == ScreenSlot.Bottom) }.takeUnless { NewWrap.hides(game) }
    AnimatedContent(
        hero, Modifier.fillMaxSize().underTopBar(), transitionSpec = { fadeIn(Motion.fade(420)) togetherWith fadeOut(Motion.fade(300)) }, label = "carousel-bg",
    ) { art ->
        if (art != null) Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
            Box(Modifier.fillMaxSize().fadeMask(0f to 0.75f, 0.2f to 0.95f, 0.55f to 0.7f, 0.85f to 0.3f, 1f to 0.15f)) {
                KenBurns(art, Modifier.fillMaxSize(), moving = Store.settings.look.kenBurns, screen = LocalScreenSlot.current.art)
            }
        }
    }
}

/** The logo and facts in the caption: its middle, above the buttons. */
private val CaptionRegion = androidx.compose.ui.geometry.Rect(0.2f, 0f, 0.8f, 0.72f)

/** Under the reel: the game's logo (or name), its facts, and the buttons. */
@Composable
private fun CarouselCaption(game: Game, turned: Boolean) {
    // Over bright art a soft scrim of the art's own dark colour gathers behind the logo and facts (ArtSpot).
    // In a light look the words are dark and the scrim light; a white logo, faint on that, has a dark shade of its own.
    val dark = Themes.live.dark
    val spot = rememberArtSpot(if (dark) CaptionRegion else WholeRegion)
    val ink = if (dark) Color.White else Palette.Text
    Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp).let { if (dark) it.artScrim(spot, ArtScrim.Soft) else it }, horizontalAlignment = Alignment.CenterHorizontally) {
      val body: @Composable () -> Unit = {
        // Each caption draws its own game, so the one fading out keeps showing the game it was for.
        KeyedContent(
            game, transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(120)) }, label = "carousel-caption", room = PaneReach, contentKey = { it.key },
        ) { g ->
            val m = g.meta
            LogoAndLines(spot, own = hasLogo(g), align = Alignment.CenterHorizontally, logo = {
                // On a small screen the boxes need the room more than the name does.
                HeroLogo(g, Modifier.widthIn(max = 360.dp).lightLogoShade(g), maxHeight = if (oneNarrow) 34 else 46, textColor = ink, oneLine = oneNarrow)
            }) {
                val facts = listOfNotNull(
                    g.platform.shortName, m.year?.toString(), m.developer?.trim()?.ifEmpty { null },
                    m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) },
                )
                // Beside the setup's question, in large letters, there is no room for who made it.
                EitherText(facts.joinParts(), facts.filter { it != m.developer?.trim() }.joinParts(), MaterialTheme.typography.titleSmall.overArt(), ink.copy(alpha = 0.92f))
            }
        }
        // With one screen they stand at its foot, under the dock ([HomeFoot]).
        if (!ScreenRoles.alone) {
            if (hintsHere()) { HomeHints.SaysA(); Spacer(Modifier.height(6.dp)) }
            FitHints(Modifier.awayWhileTrying()) { CarouselHints(game.takeUnless { HomeHints.onDock }, turned) }
        }
      }
      if (dark) ProvideArtNeed(spot, body) else body()
    }
}

/**
 * The back of the box: the story, the facts, up to two screenshots and the play stats, on a card of the theme's own
 * colour made just opaque enough to read over any art (Legible.kt).
 */
@Composable
private fun BoxBack(game: Game, modifier: Modifier) {
    val m = game.meta
    val shots by produceState(emptyList<java.io.File>(), game.key, m, io.github.zahakj.tandem.inside.GamePictures.revision) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { gameShots(game).take(2) }
    }
    val t = Themes.live
    val l = remember(t.card, t.text, t.muted) { Legible.of(t, floor = 0.95f) }
    CompositionLocalProvider(LocalLegible provides l) {
        Row(modifier.clip(RoundedCornerShape(18.dp)).background(l.surface).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text(game.title, style = MaterialTheme.typography.titleMedium.forNames().copy(fontWeight = FontWeight.Bold), color = l.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val facts = listOfNotNull(
                    m.year?.toString(), m.developer?.trim()?.ifEmpty { null },
                    m.genres.map(Collections::tidyGenre).distinct().take(2).joinToString(", ").ifEmpty { null },
                    m.players?.trim()?.ifEmpty { null }?.let(::playersLine),
                )
                if (facts.isNotEmpty()) Text(facts.joinParts(), style = MaterialTheme.typography.labelMedium, color = l.accent(Palette.forName(game.platform.id)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                val story = storyLine(m.description)
                val body = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
                // Whole lines; the rest scrolls by itself while the back is up, and R3 or a tap reads it all.
                if (story != null) ClippedStory(story, body, l.text, Modifier.weight(1f), game = game)
                else Text(Tx.s(R.string.home_spotlight_no_story), Modifier.weight(1f), style = body, color = l.text)
                Spacer(Modifier.height(6.dp))
                val played = listOfNotNull(
                    m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) },
                    m.playCount.takeIf { it > 0 }?.let { Tx.p(R.plurals.home_spotlight_sessions, it).let { s -> "$it ${s.lowercase(Lang.locale)}" } },
                    m.lastPlayed.takeIf { it > 0 }?.let { playedAgo(it) },
                ).ifEmpty { listOf(Tx.s(R.string.home_spotlight_not_played)) }
                Text(played.joinParts(), style = MaterialTheme.typography.labelLarge, color = l.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (shots.isNotEmpty()) Column(Modifier.width(150.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in shots) Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(10.dp)).background(Palette.NightDeep)) {
                    AsyncImage(Images.fresh(f), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
    }
}

/** "1 player", "1–4 players": how many play, for a line of facts. */
internal fun playersLine(players: String): String =
    if (players == "1") Tx.s(R.string.home_carousel_one_player) else Tx.s(R.string.home_carousel_players, players.replace('-', '–'))
