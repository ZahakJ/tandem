package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import io.github.zahakj.tandem.Libraries
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.RunningGame
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Store

/*
 * Two things around the icon grid, in place of the old Now playing and Recently played tiles:
 * - The Resume page, left of the first column: shown while a game is running, the
 *   game's moving art with its logo floating over it, play time this session and what A / Y / X do. Coming Home from
 *   a running game lands on it (Motion & home settings).
 * - The Recently played strip: the last games along the top of the grid, on demand (L2) or always.
 */

object HomeExtras {
    /** The strip is showing because L2 asked for it (the "always" setting shows it regardless). */
    var recentOpen by mutableStateOf(false)

    /** The resume count the Resume page last landed for, so it lands once per return to Tandem. */
    var landedFor by mutableIntStateOf(-1)

    const val RESUME = "resume"
    fun recentKey(g: Game) = "recent:${g.key}"

    /** The game the wide first card shows, chosen with L2 / R2 (null: the first, a running game when there is one). */
    var cardKey by mutableStateOf<String?>(null)

    /**
     * The card holds the highlight right now. The grid's buttons ask this rather than the remembered item, which can
     * name something else while the card keeps the focus (a layout tried and put back remembers where it was), and
     * then R2 on the card opened the side panel.
     */
    var cardFocused by mutableStateOf(false)

    /** What [game], highlighted on the icon grid's home, stands on there. */
    internal fun under(game: Game): StudioPlan.On = when {
        cardFocused -> if (runningOf(game) != null) StudioPlan.On.Resume else StudioPlan.On.Card
        FocusMemory.get(Route.Home.key) == recentKey(game) -> StudioPlan.On.Strip
        else -> StudioPlan.On.Game
    }

    /** The home comes back and the card had the highlight, which is on its way to it: what the hints say goes by that already. */
    var cardWaits by mutableStateOf(false)

    /** X there goes to another running game. */
    val xSwitches: Boolean get() = (cardFocused || cardWaits) && Nav.route == Route.Home && RunningGames.list.size > 1 && RunningGames.list.any { it.game?.key == (Selection.current as? Selected.GameItem)?.game?.key }

    /** The strip came with L2, which puts it away again. */
    val recentUp: Boolean get() = recentOpen && ExtrasStore.settings.recentStrip == "button" && IconGrid.enabled

    /** L2 (-1) / R2 (+1) on the card: the game before or after in [deck]. */
    fun stepCard(deck: List<Game>, by: Int) {
        if (deck.size < 2) return
        val at = ContinueDeck.shown(deck.map { it.key }, cardKey)
        cardKey = deck[ContinueDeck.step(at, by, deck.size)].key
        cardTurn = by
        Sounds.move()
    }

    /** Which way the card last turned (+1 R2, -1 L2), for its slide. */
    var cardTurn = 1
        private set

    val recentShown: Boolean
        get() = when (ExtrasStore.settings.recentStrip) {
            "always" -> true
            "off" -> false
            else -> recentOpen
        }

    /** L2 on the icon grid: show or hide the strip, and land on its first game when it opens. */
    fun toggleRecent() {
        when (ExtrasStore.settings.recentStrip) {
            "off" -> { Toasts.show(Tx.s(R.string.home_recent_off)); return }
            "always" -> {
                Collections.continuePlaying().firstOrNull()?.let { FocusMemory.remember(Route.Home.key, recentKey(it)); Nav.focusTick++ }
                return
            }
        }
        recentOpen = !recentOpen
        if (recentOpen) Collections.continuePlaying().firstOrNull()?.let { FocusMemory.remember(Route.Home.key, recentKey(it)) }
        Nav.focusTick++
    }
}

/** The running game the Resume page shows, if any. */
fun resumable(): RunningGame? = nowPlaying()?.takeIf { it.game != null && IconGrid.enabled }

/** Lands on the Resume page once each time Tandem comes back while a game runs. */
@Composable
fun ResumeLanding(running: RunningGame?) {
    val ctx = LocalContext.current
    // Counted a few frames after each return (MainActivity.returnCount), not with the later re-checks.
    val resumes = (ctx as? MainActivity)?.returnCount?.intValue ?: 0
    val key = running?.game?.key
    LaunchedEffect(resumes, key) {
        if (key == null || !ExtrasStore.settings.resumeLanding || HomeExtras.landedFor == resumes || resumes < 1) return@LaunchedEffect
        HomeExtras.landedFor = resumes
        // The card shows the running game again, whichever L2 / R2 had picked before.
        HomeExtras.cardKey = null
        if (Nav.route == Route.Home && !Nav.overlayOpen) {
            FocusMemory.remember(Route.Home.key, HomeExtras.RESUME)
            Nav.focusTick++
        }
    }
}

/**
 * The wide card leading the icon grid ([HomeExtras.RESUME]). While [game] runs ([running]) it is the Resume page: its
 * art drifting, its logo floating, play time this session; A resumes it, Y closes it (twice), X switches games. With
 * Continue card on it shows the last games played the rest of the time: A plays, Y opens the game's options. L2 / R2
 * step through [deck] while it has the highlight, the card sliding the way they went, its dots saying where.
 * [routeKey] / [target] hook it into the grid's focus like a tile.
 */
@Composable
fun ResumePage(game: Game, running: RunningGame?, deck: List<Game>, routeKey: String, target: String?, modifier: Modifier) {
    val ctx = LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { HomeExtras.cardFocused = false; HomeExtras.cardWaits = false } }
    FocusCard(
        modifier.onFocusChanged { HomeExtras.cardFocused = it.hasFocus }.takesFocus(routeKey, HomeExtras.RESUME, target == HomeExtras.RESUME), glow = SystemColors.of(game.platform.id), shape = RoundedCornerShape(28.dp),
        onFocus = { Panels.focusedApp = null; Selection.followNext { Selection.current = Selected.GameItem(game); IconGrid.spot = null } },
        entry = true, going = running != null && RunningClose.leaving == running.pkg,
        // Y here may start closing the game, so a long press (which is Y elsewhere) opens the game's options instead.
        onLongPress = { Nav.openMenu(game) },
        onClick = { if (running != null) RunningGames.resume(ctx, running) else Launcher.launch(ctx, game) },
    ) { focused ->
        // The card can keep the highlight while the game in it changes (one closed, another started, L2 / R2), and
        // onFocus only runs when the highlight arrives: say the new game, or the name above and the bottom screen
        // show the old one. Only a change: said as the highlight arrives too, it took the place of onFocus's own words,
        // which wait for the next frame, and the tile the highlight came from stayed the one told about.
        val said = remember { arrayOf(game.key) }
        LaunchedEffect(game.key) { if (said[0] != game.key) { said[0] = game.key; if (focused) { Selection.current = Selected.GameItem(game); IconGrid.spot = null } } }
        val lit = litWithPage(focused)
        androidx.compose.runtime.SideEffect { HomeExtras.cardWaits = lit && !focused }
        // While the Resume page has the highlight, A or Y is likely next: the audio output is kept awake, so their
        // sound starts at once instead of late or clipped while the output wakes (Sounds.prime).
        val live = running != null
        LaunchedEffect(focused, live) {
            while (focused && live) { Sounds.prime(4_000); kotlinx.coroutines.delay(3_000) }
        }
        val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
        val sign = startSign
        KeyedContent(
            game to running, Modifier.fillMaxSize(), label = "continue-card",
            contentKey = { it.first.key },
            transitionSpec = {
                val dir = HomeExtras.cardTurn * sign.toInt()
                if (still) fadeIn(Motion.fade(120)) togetherWith fadeOut(Motion.fade(80))
                else (slideInHorizontally(Motion.move()) { it / 3 * dir } + fadeIn(Motion.fade(200))) togetherWith
                    (slideOutHorizontally(Motion.move()) { -it / 3 * dir } + fadeOut(Motion.fade(120)))
            },
        ) { (g, r) -> ArtCard { CardFace(g, r, lit, deck) } }
    }
}

/** What the wide card shows of [game]: its art, its logo, a line about it and the buttons. */
@Composable
private fun CardFace(game: Game, running: RunningGame?, focused: Boolean, deck: List<Game>) {
    val color = SystemColors.of(game.platform.id)
    val others = if (running == null) 0 else RunningGames.list.count { it.pkg != running.pkg }
    // Only a cut-out logo floats over the art (Library.logo skips opaque title cards); without one the name below
    // says it, rather than the name twice.
    val logo = remember(game.key, game.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.logo(game) }
    BoxWithConstraints(Modifier.fillMaxSize().background(lerp(color, Palette.Night, 0.55f))) {
        // Short cards (a hero banner above the grid, say) drop the button hints before anything gets cut.
        val roomy = maxHeight >= 168.dp
        // A soft blur of the art fills the card behind the text; the art itself sits crisp on the right and fades
        // in from the left, so any hard edge in the picture (scraped art is often a composite of box, device
        // and logo) or around it melts into the blur instead of showing as a seam.
        val slot = LocalScreenSlot.current
        val still = remember(game.key, slot, game.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.let { it.keyArt(game, slot == ScreenSlot.Bottom) ?: it.box(game) } }
        if (still != null) {
            AsyncImage(
                Images.fresh(still), null, Modifier.fillMaxSize().blur(26.dp).graphicsLayer { alpha = 0.5f },
                contentScale = ContentScale.Crop,
            )
        }
        Box(Modifier.fillMaxSize().fadeMaskHorizontal(0f to 0f, 0.32f to 0.15f, 0.55f to 0.95f, 0.85f to 0.9f, 1f to 0.3f)) {
            // At the words' side little of the sharp picture is left, and half of its blur.
            val ground = lerp(color, Palette.Night, 0.55f)
            val fade = remember(ground) { ArtFade(ground) { x, _ -> 0.5f + 0.5f * ArtFade.along(x, 0f to 0f, 0.32f to 0.15f, 0.55f to 0.95f, 0.85f to 0.9f, 1f to 0.3f) } }
            androidx.compose.runtime.CompositionLocalProvider(LocalArtFade provides fade) { HeroArt(game, Modifier.fillMaxSize()) }
        }
        val spot = rememberArtSpot(white = true, every = true)
        val said = rememberArtSpot(white = true, every = true)
        // Its own: what is light behind the name alone takes no color from the line under it.
        val facts = rememberArtSpot(white = true, every = true)
        Box(Modifier.fillMaxSize().sideShade(spot, said, facts))
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The breathing dot: this game is running now.
                if (running != null) {
                    LiveDot(size = 9.dp)
                    Spacer(Modifier.width(7.dp))
                }
                val words = Tx.s(if (running != null) R.string.home_resume_continue else R.string.home_continue_last)
                val style = MaterialTheme.typography.labelLarge.onArt(spot.textNeed, with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() })
                // Many rows of icons leave a narrow card: L2 and R2 beside the dots make room for its words, and only
                // then do the words get smaller.
                androidx.compose.ui.layout.SubcomposeLayout(Modifier.weight(1f)) { c ->
                    val loose = c.copy(minWidth = 0, minHeight = 0)
                    val gap = 6.dp.roundToPx()
                    val natural = subcompose("natural") { Text(words, style = style, maxLines = 1, softWrap = false) }.first().measure(androidx.compose.ui.unit.Constraints())
                    fun dots(buttons: Boolean) = subcompose(buttons) { if (deck.size > 1) DeckDots(deck, game.key, focused, buttons) }.firstOrNull()?.measure(loose)
                    val dots = dots(true)?.let { if (natural.width + gap + it.width > c.maxWidth) dots(false) else it }
                    val room = (c.maxWidth - (dots?.let { it.width + gap } ?: 0)).coerceAtLeast(0)
                    val said = subcompose("words") { Box(Modifier.placeArtSpot(spot)) { FitText(words, style, color = Color.White, minScale = 0.6f) } }.first().measure(loose.copy(maxWidth = room))
                    val h = maxOf(said.height, dots?.height ?: 0)
                    layout(c.maxWidth, h) {
                        said.placeRelative(0, (h - said.height) / 2)
                        dots?.placeRelative(c.maxWidth - dots.width, (h - dots.height) / 2)
                    }
                }
            }
            // The logo takes whatever height is left, so the text and buttons below always fit the card.
            Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                if (logo != null) {
                    HeroLogo(game, Modifier.fillMaxWidth(0.66f).riseIn(game.key, 0).floating(game.key.hashCode(), bob = 4.dp, restsWhenIdle = true), maxHeight = 96, textFallback = false)
                }
            }
            Column(Modifier.riseIn(game.key, 1, 14.dp)) {
                ArtWords(spot = said, pane = false) {
                Text(game.title, style = MaterialTheme.typography.titleLarge.forNames().artText(), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val m = game.meta
                val line = if (running != null) listOfNotNull(
                    game.platform.name,
                    rememberRunClock(running)?.let { Tx.s(R.string.home_resume_session, it) },
                    running.appName,
                ) else listOfNotNull(
                    game.platform.name,
                    m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) },
                    m.lastPlayed.takeIf { it > 0 }?.let { io.github.zahakj.tandem.Dates.relative(it) },
                )
                ArtWords(spot = facts, pane = false) { PartsText(line.joinParts(), MaterialTheme.typography.labelLarge.artText(), color = artInk(lerp(color, Color.White, 0.6f))) }
                }
                if (roomy && hintsHere()) {
                    if (focused) HomeHints.SaysA()
                    Spacer(Modifier.height(8.dp))
                    FitHints(Modifier.graphicsLayer { alpha = if (focused) 1f else 0.75f }.darkChip().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        if (running != null) {
                            ButtonHint("A", Tx.s(R.string.home_resume_hint_resume), Palette.Mint)
                            CloseHint(running, Tx.s(R.string.common_close), lit = focused)
                            if (others > 0) ButtonHint("X", Tx.s(R.string.home_resume_hint_switch), Palette.Sky)
                        } else {
                            ButtonHint("A", ShopWords.press(game) ?: Tx.s(R.string.home_continue_hint_play), Palette.Mint)
                            ButtonHint("Y", Tx.s(R.string.home_continue_hint_options), Palette.Butter, glyph = Glyph.Menu)
                        }
                    }
                }
            }
        }
    }
}

/** L2, a dot for each game on the card (its own lit), R2: they step through them while the card has the highlight. Without [buttons] only the dots. */
@Composable
private fun DeckDots(deck: List<Game>, shown: String, focused: Boolean, buttons: Boolean) {
    Row(
        Modifier.graphicsLayer { alpha = if (focused) 1f else 0.6f }.darkChip().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Trying layouts L2 and R2 change the layout's size instead: the dots stay, the buttons fade.
        if (buttons) Box(Modifier.awayWhileTrying()) { ButtonHint("L2", "", Palette.Lavender, tappable = focused && !LayoutSwitch.open) }
        deck.forEach { g ->
            val on = g.key == shown
            Box(Modifier.size(if (on) 8.dp else 6.dp).clip(CircleShape).background(if (on) Palette.OnChip else Palette.OnChip.copy(alpha = 0.4f)))
        }
        if (buttons) Box(Modifier.awayWhileTrying()) { ButtonHint("R2", "", Palette.Lavender, tappable = focused && !LayoutSwitch.open) }
    }
}

/**
 * The games the wide card steps through: the running ones (Resume page on), then the last played (Continue card on).
 * With flipping off (ExtrasSettings.continueFlip) only the first: no dots, and L2 / R2 keep their home meaning.
 */
@Composable
fun rememberContinueDeck(enabled: Boolean): List<Game> {
    val running = RunningGames.list
    val hidden = Privacy.view
    val look = Store.settings.look
    val extras = ExtrasStore.settings
    return fromLibrary(enabled, running, hidden, Libraries.all, look.nowPlaying, extras.continueCard, extras.continueFlip) {
        if (!enabled) emptyList()
        else ContinueDeck.pick(
            if (look.nowPlaying) running.mapNotNull { it.game } else emptyList(),
            if (extras.continueCard) Collections.continuePlaying() else emptyList(),
            { it.key }, { Privacy.canShow(it) },
        ).let { if (extras.continueFlip) it else it.take(1) }
    }
}


/** Y on a running game on a home (the Resume page, the Console, Now playing): close it, pressed twice (LiveGame.kt). */
fun resumePageClose(ctx: android.content.Context, running: RunningGame) = RunningClose.press(ctx, running)

/**
 * The Recently played strip along the top of the icon grid. Always on, it takes its own room above the grid; shown
 * with L2 ([overlay]), it slides down over the top of the grid on a soft sheet instead, so the grid underneath keeps
 * its rows and every tile stays exactly where it was.
 */
@Composable
fun RecentStrip(routeKey: String, target: String?, games: List<Game>, overlay: Boolean = false, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    AnimatedVisibility(
        HomeExtras.recentShown && games.isNotEmpty(), modifier,
        enter = if (overlay) slideInVertically(Motion.move()) { -it } + fadeIn() else expandVertically(Motion.move()) + fadeIn(),
        exit = if (overlay) slideOutVertically(Motion.move()) { -it } + fadeOut() else shrinkVertically(Motion.move()) + fadeOut(),
    ) {
        val state = rememberLazyListState()
        val running = RunningGames.list.mapNotNull { it.game?.key }.toHashSet()
        val sheet = if (overlay) {
            Modifier.fillMaxWidth()
                .graphicsLayer { shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp); clip = false; shadowElevation = 18f * density }
                .background(Palette.Card.copy(alpha = 0.97f), RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp))
                .padding(bottom = 4.dp)
        } else Modifier
        Column(sheet) {
            Row(Modifier.padding(start = 30.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Clock, Palette.Mint, Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(Tx.s(R.string.home_recent_title), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
                if (ExtrasStore.settings.recentStrip == "button") {
                    Spacer(Modifier.width(10.dp))
                    ButtonHint("L2", Tx.s(R.string.home_recent_hint_hide), Palette.Lavender)
                }
            }
            LazyRow(
                Modifier.fillMaxWidth().height(68.dp + FocusRoom * 2).fadingEdges(state, horizontal = true), state = state,
                contentPadding = PaddingValues(horizontal = 30.dp, vertical = FocusRoom), horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(games, key = { _, g -> g.key }) { _, g ->
                    val k = HomeExtras.recentKey(g)
                    FocusCard(
                        Modifier.width(150.dp).fillMaxHeight().takesFocus(routeKey, k, k == target), glow = SystemColors.of(g.platform.id),
                        shape = RoundedCornerShape(16.dp),
                        onFocus = { Selection.current = Selected.GameItem(g); IconGrid.spot = null; Panels.focusedApp = null },
                        entry = true,
                        onClick = { Launcher.launch(ctx, g) },
                    ) {
                        Row(Modifier.fillMaxSize().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(56.dp).clip(RoundedCornerShape(11.dp))) { GameArt(g) }
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(g.title, style = MaterialTheme.typography.labelLarge.forNames(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (g.key in running) Tx.s(R.string.home_recent_running) else g.platform.shortName, style = MaterialTheme.typography.labelSmall,
                                    color = if (g.key in running) Palette.Mint else Palette.Muted, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The games the strip shows (hidden ones only while revealed). */
@Composable
fun rememberRecentGames(): List<Game> {
    val hidden = Privacy.view
    return fromLibrary(hidden, io.github.zahakj.tandem.Libraries.all) { Collections.continuePlaying().take(10) }
}

/**
 * The buttons of a home that says its own ([hints]), with one screen: at its foot under the dock, where every page has
 * them. While the highlight is elsewhere (not [own]: on the dock) they are those of what is highlighted. Trying
 * layouts, the page around the home keeps the foot's room ([OneFootPage]).
 */
@Composable
internal fun HomeFoot(own: () -> Boolean, hints: @Composable RowScope.() -> Unit) {
    if (!ScreenRoles.alone || LayoutSwitch.open || HomeHints.off) return
    // Leaving, and coming back until the highlight is here again, they are the home's own still.
    // Asked only while the home is the page open: another one that opens has nothing highlighted yet, which read as the home's own.
    if (litWithPage(PageAlong.atHome(own()))) OwnFoot(hints = hints) else OneFootRow(Nav.route == Route.Home, Modifier.fillMaxWidth().height(OneFoot.room).awayUnderPanels())
}

/** In what is left of a column it stands whole or not at all, never cut through. */
internal fun Modifier.wholeOrGone(): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
    if (p.height > c.maxHeight) layout(0, 0) {} else layout(p.width, p.height) { p.place(0, 0) }
}
