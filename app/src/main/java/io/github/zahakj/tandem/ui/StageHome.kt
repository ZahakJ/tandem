package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Stage, a home layout that is horizontal at both levels ("stage"). Each group is a page of its own: Continue (the
 * game running and the last played), each system with games, each collection, then the apps. L1 / R1 slide the whole
 * page out the way the press went and the next one in; on a page, Left / Right move along one row of covers, the
 * highlight held a third of the way along once the row scrolls, and the highlighted game takes over the backdrop,
 * its logo, facts, story and play time standing above-left of the row. The group strip runs along the top (Up reaches
 * it; Left / Right there flip pages live), the group's name and the buttons along the bottom, and on the other screen
 * a flip shows the group's own card for a moment before the game.
 *
 * Cheap by design: the row's glide is one Animatable read only in placement, only the covers near the view are
 * composed, and the backdrop and the words follow the highlight once it rests (Selection.follow).
 */

object StageMode {
    /** Stage is the home layout. */
    val enabled: Boolean get() = Store.settings.look.homeLayout == "stage"

    /** The focus route remembering the page; each page remembers its game under [itemRoute]. */
    const val ROUTE = "home:stage"
    /** Focus keys on the home route: the stage, or the empty library's note. */
    const val STAGE = "stage"
    const val EMPTY = "stage:empty"
    /** The keys of the Continue and apps pages. */
    const val CONTINUE = "c:continue"
    const val APPS = "apps"
    internal const val SEE_ALL = "stage:all"

    private fun itemRoute(page: String) = "home:stage:$page"

    val Covers: List<Pair<String, String>>
        get() = listOf("s" to Tx.s(R.string.home_stage_covers_s), "m" to Tx.s(R.string.home_stage_covers_m), "l" to Tx.s(R.string.home_stage_covers_l))

    internal fun rememberSpot(page: String, item: String?) {
        FocusMemory.remember(ROUTE, page)
        if (item != null) FocusMemory.remember(itemRoute(page), item)
    }

    internal fun remembered(page: String): String? = FocusMemory.get(itemRoute(page))
    internal val rememberedPage: String? get() = FocusMemory.get(ROUTE)
}

/** One cover on a page: a game, an app (or one of Tandem's), or the "See all" card at the end of a system's row. */
private class StageEntry(val key: String, val title: String, val game: Game? = null, val item: GridItem? = null, val all: Route? = null) {
    val pkg: String? get() = item?.builtIn?.key ?: item?.pkg?.takeIf { item.kind == TileKind.App }
    val selected: Selected? get() = game?.let { Selected.GameItem(it) } ?: pkg?.let { Selected.App(it) } ?: item?.selected
}

/** A page: its key (GroupPaging's), the strip's short name, its name, colour, covers and what the other screen shows for it. */
private class StagePage(
    val key: String, val label: String, val title: String, val color: Color, val entries: List<StageEntry>, val games: Int,
    val selected: Selected, val recent: String?,
)

private fun buildPages(catalog: GridCatalog, pinned: List<String>, holds: String, running: List<Game>): List<StagePage> {
    val out = ArrayList<StagePage>()
    fun recentOf(games: List<Game>) = games.filter { it.meta.lastPlayed > 0 }.maxByOrNull { it.meta.lastPlayed }?.key
    val deck = ContinueDeck.pick(running, Collections.continuePlaying(), { it.key }, { Privacy.canShow(it) }, max = 15)
    if (deck.isNotEmpty()) {
        val title = Tx.s(R.string.home_shelves_continue)
        out += StagePage(
            StageMode.CONTINUE, Tx.s(R.string.home_strip_continue), title, Palette.Mint, deck.map { StageEntry(it.key, it.title, game = it) }, deck.size,
            Selected.Group(title, Tx.p(R.plurals.home_games_count, deck.size), deck, Palette.Mint), deck.first().key,
        )
    }
    // This week comes right after Continue, ahead of the systems: it is what to play next.
    fun collectionPage(key: String) {
        val item = catalog.item(key)?.takeIf { it.games.isNotEmpty() } ?: return
        val entries = item.games.map { StageEntry(it.key, it.title, game = it) } +
            listOfNotNull(item.collectionId?.let { StageEntry(StageMode.SEE_ALL, Tx.s(R.string.home_stage_see_all), all = Route.Collection(it)) })
        out += StagePage(key, item.title, item.title, item.color, entries, item.games.size, item.selected, recentOf(item.games))
    }
    val week = "col:${io.github.zahakj.tandem.ThisWeek.ID}"
    if (holds != "systems" && week in catalog.defaults) collectionPage(week)
    for (key in catalog.defaults) {
        if (!key.startsWith("s:")) continue
        val item = catalog.item(key)?.takeIf { it.games.isNotEmpty() } ?: continue
        val id = item.platformId
        val short = id?.let { Libraries.byId(it)?.platform?.shortName }?.ifBlank { null } ?: item.title
        val entries = item.games.map { StageEntry(it.key, it.title, game = it) } +
            listOfNotNull(id?.let { StageEntry(StageMode.SEE_ALL, Tx.s(R.string.home_stage_see_all), all = Route.System(it)) })
        out += StagePage(key, short, item.title, item.color, entries, item.games.size, item.selected, recentOf(item.games))
    }
    if (holds != "systems") for (key in catalog.defaults) {
        if (key.startsWith("col:") && key != week) collectionPage(key)
    }
    if (holds == "all") {
        val appKeys = catalog.own + "allapps" + pinned.map { "app:$it" }
        val seen = HashSet<Any>()
        val apps = appKeys.mapNotNull { k ->
            val item = catalog.item(k) ?: return@mapNotNull null
            // A Tandem app pinned to the dock is the same app as its own tile.
            if (!seen.add(item.builtIn ?: item.pkg ?: k)) return@mapNotNull null
            StageEntry(k, item.title, item = item)
        }
        if (apps.isNotEmpty()) {
            val title = Tx.s(R.string.home_spotlight_apps)
            out += StagePage(StageMode.APPS, title, title, Palette.Sky, apps, 0, Selected.App(Dock.ALL_APPS), null)
        }
    }
    return out
}

/** The stage's live state: the page, the highlighted cover and its glide, what the words and backdrop show. */
private class StageState(page: Int, index: Int, private val scope: CoroutineScope) {
    /** Heard by the strip and the row: they redraw when the pages are made again, whatever else stays the same. */
    var pages by mutableStateOf<List<StagePage>>(emptyList(), referentialEqualityPolicy())
    var page by mutableIntStateOf(page)
    var index by mutableIntStateOf(index)
    val offset = Animatable(index.toFloat())
    /** The cover whose words and backdrop show: the highlighted one once the highlight rests. */
    var spot by mutableStateOf<String?>(null)
    var focused by mutableStateOf(false)
    /** Up took the highlight onto the group strip: Left / Right flip pages there. */
    var onStrip by mutableStateOf(false)
    /** The way the last flip went (+1 R1, -1 L1), for the slide. */
    var turn = 1
    /** Bumped on every flip: the other screen shows the group's card for a moment. */
    var flips by mutableIntStateOf(0)
    /** A on the highlighted cover, which gives way to it. */
    val press = TilePress()

    val current: StagePage? get() = pages.getOrNull(page)
    val entries: List<StageEntry> get() = current?.entries.orEmpty()
    val entry: StageEntry? get() = entries.getOrNull(index)
    private val still: Boolean get() = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion

    fun select(e: StageEntry) {
        Panels.focusedApp = e.pkg
        e.selected?.let { Selection.current = it }
    }

    /** The highlight reached [entry]: remember it, and once it rests the words, the backdrop and the other screen follow. */
    private fun arrived() {
        val p = current ?: return
        val e = entry ?: return
        StageMode.rememberSpot(p.key, e.key)
        Selection.follow {
            spot = e.key
            if (focused) select(e)
        }
    }

    fun goTo(i: Int) {
        if (i < 0 || i >= entries.size) return
        if (i != index) Sounds.move()
        index = i
        arrived()
        scope.launch { if (still) offset.snapTo(i.toFloat()) else offset.animateTo(i.toFloat(), Motion.move()) }
    }

    fun step(by: Int) = goTo(StageLayout.step(index, by, entries.size))

    /** L1 / R1: the page before or after, wrapping round. */
    fun flip(by: Int) {
        val to = GroupPaging.step(pages.map { it.key }, current?.key, by) ?: return
        show(pages.indexOfFirst { it.key == to }, by)
    }

    /** Page [p], on the cover it remembers (else its last played, else its first), coming in from the side of [dir]. */
    fun show(p: Int, dir: Int) {
        val pg = pages.getOrNull(p) ?: return
        if (p == page) return
        turn = dir
        page = p
        val keys = pg.entries.map { it.key }
        val i = StageLayout.landing(keys, StageMode.remembered(pg.key), pg.recent).coerceAtLeast(0)
        index = i
        spot = keys.getOrNull(i)
        StageMode.rememberSpot(pg.key, spot)
        scope.launch { offset.snapTo(i.toFloat()) }
        flips++
        Sounds.page()
    }

    fun open(ctx: android.content.Context) {
        val e = entry ?: return
        when {
            e.game != null -> NewWrap.press(ctx, e.game)
            e.all != null -> openFolder(e.all)
            else -> e.item?.open?.invoke()
        }
    }
}

/** The Stage home. Composed by [HomeLayout]. */
@Composable
fun StageHome(libs: List<PlatformLibrary>) {
    IconPacksDriver()
    val ctx = LocalContext.current
    val look = Store.settings.look
    val route = Route.Home.key
    val catalog = rememberCatalog(libs)
    // Package changes, not every return: each check asks the package manager about every pinned app.
    val packages = io.github.zahakj.tandem.Emulators.changes
    val pinned = remember(HomeStore.settings.dock, packages) { Dock.pinned(ctx) }
    val running = RunningGames.list
    val pages = rememberMade(catalog, pinned, look.stageGroups, running, Privacy.view, Lang.revision.intValue) {
        buildPages(catalog, pinned, look.stageGroups, running.mapNotNull { it.game })
    }
    val noGames = fromLibrary { Collections.visibleGames().isEmpty() }

    val scope = rememberCoroutineScope()
    val st = remember {
        val p = pages.indexOfFirst { it.key == StageMode.rememberedPage }.coerceAtLeast(0)
        val i = pages.getOrNull(p)?.let { pg -> StageLayout.landing(pg.entries.map { it.key }, StageMode.remembered(pg.key), pg.recent) }?.coerceAtLeast(0) ?: 0
        StageState(p, i, scope).also { it.pages = pages; it.spot = it.entry?.key }
    }
    st.pages = pages
    // The pages changed (a rescan, a game started, something hidden): the same page and game where they still are.
    LaunchedEffect(pages) {
        val p = pages.indexOfFirst { it.key == StageMode.rememberedPage }.takeIf { it >= 0 } ?: st.page.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        st.page = p
        val i = StageLayout.stay(st.entries.map { it.key }, st.current?.key?.let(StageMode::remembered), st.spot, st.index)
        st.index = i
        if (st.offset.value != i.toFloat() && !st.offset.isRunning) st.offset.snapTo(i.toFloat())
        if (st.entries.none { it.key == st.spot }) st.spot = st.entry?.key
    }
    // A flip shows the group's own card on the other screen for a moment, then the game again.
    LaunchedEffect(st.flips) {
        if (st.flips == 0 || !st.focused) return@LaunchedEffect
        st.current?.let { Selection.current = it.selected }
        delay(1200)
        if (st.focused) st.entry?.let { st.select(it) }
    }

    val keys = if (noGames || pages.isEmpty()) listOf(StageMode.EMPTY) else listOf(StageMode.STAGE)
    // Coming from another layout, the home's remembered item (a grid tile, a shelf card) means nothing here.
    remember(keys) {
        if (FocusMemory.get(route).let { it == null || it !in keys }) FocusMemory.remember(route, keys.first())
        0
    }
    val target = rememberFocusTarget(route, keys)
    val stageReq = remember { FocusRequester() }
    fun focusStage() {
        if (pages.isEmpty()) return
        FocusMemory.remember(route, StageMode.STAGE)
        if (runCatching { stageReq.requestFocus() }.isFailure) Nav.focusTick++
    }

    InterceptButtons(true) { b ->
        if (!GroupPaging.free || st.pages.isEmpty() || noGames) return@InterceptButtons false
        when (b) {
            // L1 / R1: the page before or after, from anywhere on the home (the dock too).
            Button.L1, Button.R1 -> {
                st.onStrip = false
                st.flip(if (b == Button.R1) 1 else -1)
                if (!st.focused) focusStage()
                true
            }
            // L2 / R2 on the row: the letter before or after (or its ends, on a short row). Off it R2 is the side panel.
            Button.L2, Button.R2 -> {
                if (!st.focused) return@InterceptButtons false
                val titles = st.entries.map { it.title }
                st.goTo(StageLayout.letterJump(titles, st.index, if (b == Button.R2) 1 else -1, page = 8))
                true
            }
            // X: Find on this page, its games only; A on a result lands on it here (Overlays.kt, SearchState.find).
            Button.X -> {
                if (Store.settings.look.xButton == "swap") return@InterceptButtons false
                val page = st.current ?: return@InterceptButtons false
                val games = page.entries.mapNotNull { it.game }
                if (games.isEmpty()) return@InterceptButtons false
                SearchState.find(page.title, games) { g ->
                    st.onStrip = false
                    st.goTo(st.entries.indexOfFirst { it.key == g.key }.coerceAtLeast(0))
                    if (!st.focused) focusStage()
                }
                true
            }
            // Y and its friends act on the game, never on the group card still showing after a flip.
            Button.Y, Button.Grab -> { if (st.focused) st.entry?.let { st.select(it) }; false }
            // Select: Play next, as everywhere (PlayNextUi.kt).
            Button.Select -> { PlayNextUi.show(); true }
            else -> false
        }
    }
    // B, one step at a time: off the strip, the row's first cover, then the Continue page. Home never leaves Tandem.
    BackHandler(enabled = Nav.route == Route.Home && !Nav.overlayOpen && FolderPopup.route == null && pages.isNotEmpty() && !noGames) {
        if (st.onStrip) { st.onStrip = false; return@BackHandler }
        when (StageLayout.back(st.index, st.page, 0)) {
            StageLayout.Back.Top -> st.goTo(0)
            StageLayout.Back.Home -> st.show(0, -1)
            StageLayout.Back.Nothing -> if (!st.focused) focusStage() else HomeBump.bump()
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (noGames || pages.isEmpty()) {
            val hidden = libs.any { it.games.isNotEmpty() }
            val pick = rememberGameFolderPicker()
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                EmptyNote(
                    Tx.s(if (hidden) R.string.home_spotlight_hidden else R.string.home_spotlight_none),
                    Tx.s(if (hidden) R.string.home_spotlight_show_hidden else R.string.home_spotlight_pick),
                    Modifier.takesFocus(route, StageMode.EMPTY, target == StageMode.EMPTY),
                ) { if (hidden) openSetting("play/privacy", ShowHiddenKey) else pick() }
            }
        } else {
            val swipe = with(LocalDensity.current) { 80.dp.toPx() }
            val rtl = isRtl
            BoxWithConstraints(
                Modifier.fillMaxWidth().weight(1f)
                    // With no dock under it the page ends on the screen's edge: its buttons keep clear of it.
                    .padding(bottom = if (HomeStore.settings.showDock || ScreenRoles.alone) 0.dp else 10.dp)
                    .focusRequester(stageReq)
                    .takesFocus(route, StageMode.STAGE, target == StageMode.STAGE)
                    .stageKeys(st, ctx)
                    .focusable(interactionSource = remember { MutableInteractionSource() })
                    // A sideways drag flips the page, the way the finger went.
                    .pointerInput(rtl) {
                        var dx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f },
                            onDragEnd = { if (abs(dx) > swipe) st.flip((if (dx < 0) 1 else -1) * (if (rtl) -1 else 1)) },
                        ) { _, d -> dx += d }
                    },
            ) {
                val h = maxHeight
                val w = maxWidth
                val stripH = 40.dp
                val share = when (look.stageCovers) { "s" -> 0.21f; "l" -> 0.33f; else -> 0.25f }
                val coverH = h * share
                val coverW = coverH * when (look.cardShape) { "portrait" -> 0.72f; "landscape" -> 1.45f; else -> 1f }
                val rowH = coverH * 1.18f + 18.dp
                // On a low single screen the group's name goes before the game's own words do: the strip says it too.
                val footH = if (ScreenRoles.alone && h - rowH - stripH - 40.dp < StageLeast * textRoom) 8.dp else 30.dp
                val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
                val sign = startSign
                // As tall as the art, which reaches past the page: moving, what is outside these bounds is cut off.
                AnimatedContent(
                    st.page, Modifier.fillMaxSize().artRoom(), label = "stage-page",
                    transitionSpec = {
                        val dir = st.turn * sign.toInt()
                        if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                        else (slideInHorizontally(tween(280, easing = Motion.EmphasizedDecelerate)) { it * dir } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(280, easing = Motion.EmphasizedDecelerate)) { -it * dir } + fadeOut(tween(220)))
                    },
                ) { p ->
                    Box(Modifier.padding(top = TopBarHeight, bottom = DockRoom)) { StagePageView(st, p, look.stageBackdrop, w, h, stripH, footH, rowH, coverW, coverH) }
                }
                // The group strip: where L1 / R1 go, lit while Up has the highlight on it.
                val groups = remember(pages) { pages.map { StripGroup(it.key, it.label, it.color) } }
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 6.dp).height(stripH - 6.dp)
                        .then(if (st.onStrip && st.focused) Modifier.border(2.dp, ringFor(Palette.highlightFor(st.current?.color ?: Palette.Accent), Themes.live), BarShape) else Modifier)
                        .darkChip().padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GroupStrip(groups, st.current?.key, chips = 9) { key ->
                        val i = pages.indexOfFirst { it.key == key }
                        if (i >= 0) st.show(i, if (i > st.page) 1 else -1)
                        focusStage()
                    }
                }
            }
        }
        DockBar()
        val none = noGames || pages.isEmpty()
        HomeFoot({ !none && (st.focused || Selection.current == Selected.Home || st.entry?.game?.key.let { it != null && it == (Selection.current as? Selected.GameItem)?.game?.key }) }) {
            st.current?.let { StageHints(it, st.entry) }
        }
    }
}

/** One page: the backdrop, the highlighted game's words, the row of covers and the footer. */
@Composable
private fun StagePageView(
    st: StageState, p: Int, backdrop: String, w: Dp, h: Dp, stripH: Dp, footH: Dp, rowH: Dp, coverW: Dp, coverH: Dp,
) {
    val page = st.pages.getOrNull(p) ?: return
    val live = p == st.page
    // A page sliding out keeps showing what it showed last.
    val last = remember(p) { intArrayOf(st.index) }
    if (live) last[0] = st.index
    val at = last[0]
    val shown = (if (live) page.entries.firstOrNull { it.key == st.spot } else null) ?: page.entries.getOrNull(at)
    Box(Modifier.fillMaxSize()) {
        StudioStill { StageBackdrop(shown?.game, backdrop) }
        val rowTop = h - footH - rowH
        Box(
            Modifier.padding(start = 28.dp, end = 28.dp, top = stripH + 6.dp).fillMaxWidth().height((rowTop - stripH - 10.dp).coerceAtLeast(40.dp)),
            contentAlignment = Alignment.BottomStart,
        ) { StageWords(shown, page, wide = w > 600.dp) }
        StageRow(st, page, live, at, Modifier.offset(y = rowTop).fillMaxWidth().height(rowH), w, coverW, coverH)
        if (footH >= 30.dp) StageFooter(page, page.entries.getOrNull(at), onDock = !st.focused && HomeHints.onDock, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(footH).padding(horizontal = 28.dp))
    }
}

/** What the highlighted game's logo, facts and play line need above the row. */
private val StageLeast = 84.dp

/** About the dock's height under the stage: the backdrop reaches behind it. */
private val DockRoom = 96.dp

/** The page's own place, drawn up under the top bar (which lies over the screen) and down behind the dock. */
private fun Modifier.artRoom(): Modifier = layout { m, c ->
    val extra = TopBarHeight.roundToPx()
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, c.maxHeight + extra + DockRoom.roundToPx()))
    layout(c.maxWidth, c.maxHeight) { p.place(0, -extra) }
}

/** The highlighted game's key art (or its cover blurred, or nothing but the theme), fading into the theme below and at the start. */
@Composable
private fun StageBackdrop(game: Game?, mode: String) {
    if (mode == "dim") return
    val rtl = isRtl
    // The art reaches up under the top bar (which lies over the screen) and down behind the dock, fading out at the
    // screen's foot, so it never stops on a hard edge against the wallpaper.
    val under = Modifier.fillMaxSize().artRoom()
    // The masks sit outside the crossfade, on one layer kept for the whole page: inside it, every game shown made a
    // new screen-sized offscreen layer on the GPU (and freed the last one), which was what made browsing stutter.
    if (mode == "blur") {
        Box(under.fadeMask(0f to 0.3f, 0.2f to 1f, 0.7f to 0.5f, 1f to 0f)) {
            KeyedContent(game, Modifier.fillMaxSize(), contentKey = { it?.key }, transitionSpec = { fadeIn(Motion.fade(420)) togetherWith fadeOut(Motion.fade(300)) }, label = "stage-art") { g ->
                // A picture chosen for this screen is blurred in the cover's place.
                val slot = LocalScreenSlot.current
                val cover = remember(g?.key, slot, g?.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { g?.let { Libraries.of(it)?.run { pinned(it, slot == ScreenSlot.Bottom) ?: box(it) } } }
                if (cover != null) AsyncImage(Images.fresh(cover), null, Modifier.fillMaxSize().blur(34.dp).graphicsLayer { alpha = 0.55f }, contentScale = ContentScale.Crop)
            }
        }
        return
    }
    val slot = LocalScreenSlot.current
    val art = if (NewWrap.hides(game)) null else remember(game?.key, slot, game?.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { game?.let { g -> Libraries.of(g)?.let { it.keyArt(g, slot == ScreenSlot.Bottom) ?: it.ownBox(g) } } }
    // On the theme's night, opaque: the key art never mixes with the wallpaper, it fades into its own ground.
    // (The ground itself eases out just above the dock, so the page never ends on an edge.) It is a gradient of the
    // night, with no layer, and it only comes and goes with art, not with each game.
    androidx.compose.animation.AnimatedVisibility(art != null, under, enter = fadeIn(Motion.fade(420)), exit = fadeOut(Motion.fade(300)), label = "stage-ground") {
        Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f).let { n -> Brush.verticalGradient(0f to n, 0.86f to n, 1f to n.copy(alpha = 0f)) }))
    }
    Box(under.fadeMask(listOf(0f to 0.6f, 0.2f to 1f, 0.55f to 0.7f, 0.88f to 0.2f, 1f to 0f), if (rtl) listOf(0f to 1f, 0.5f to 1f, 1f to 0.4f) else listOf(0f to 0.4f, 0.5f to 1f))) {
        KeyedContent(art, Modifier.fillMaxSize(), contentKey = { it?.path }, transitionSpec = { fadeIn(Motion.fade(420)) togetherWith fadeOut(Motion.fade(300)) }, label = "stage-art") { a ->
            if (a != null) KenBurns(a, Modifier.fillMaxSize(), moving = Store.settings.look.kenBurns, screen = LocalScreenSlot.current.art)
        }
    }
}

/**
 * The logo (or the name), a line of facts and the play line, rising in on a change, with the game's story beside
 * them, plain on the art (PlainStory), on a wide screen, as tall as the room, or under them in up to two lines on a
 * narrow one. It always fits the room above the row: the story gives way first, then the logo shrinks, so the play
 * line (how long, how lately) is never the line that gets cut. While the bottom screen shows the game's details it
 * tells the story there ([storyBelow]) and the top shows none.
 */
@Composable
private fun StageWords(e: StageEntry?, page: StagePage, wide: Boolean) {
    // Over bright art a soft scrim of the art's own dark colour gathers behind the words (ArtSpot), their shadows grow.
    // In a light look the art fades into a light ground: dark words on a light scrim, and a white logo has its own shade.
    val dark = Themes.live.dark
    val spot = rememberArtSpot(if (!dark) WholeRegion else if (wide) StageWordsWide else StageWordsNarrow)
    val ink = if (dark) Color.White else Palette.Text
    val words = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(if (dark) Modifier.fillMaxSize().artScrim(spot, ArtScrim.Soft) else Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
      val body: @Composable () -> Unit = {
        val room = maxHeight
        // Facts and play line about 22 dp each with 5 dp between the lines, a story line about 21; the logo keeps 34 dp
        // before a story line is given up. Beside the words (wide), the story takes none of their room.
        val below = storyBelow
        val storyLines = if (wide || below) 0 else ((room.value - 54f - 34f) / 21f).toInt().coerceIn(0, 2)
        val logoMax = (room.value - 54f - storyLines * 21f).toInt().coerceIn(26, 72)
        KeyedContent(e, contentKey = { it?.key }, transitionSpec = { fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(120)) }, label = "stage-words", room = PaneReach) { entry ->
            val g = entry?.game
            val story = if (below || NewWrap.hides(g)) null else g?.let { storyLine(it.meta.description) }
            // A story of one line stands with the other lines: beside them it hung alone in the middle of the screen.
            val plain = MaterialTheme.typography.bodyMedium.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content)
            val line = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth * 0.5f).roundToPx() }
            val short = wide && story != null && remember(story, line, plain) {
                !words.measure(story, plain, maxLines = 1, constraints = androidx.compose.ui.unit.Constraints(maxWidth = line)).hasVisualOverflow
            }
            // Without the room for one line more it is left to the details.
            val brief = short && room.value >= 54f + 26f + 26f
            Row(verticalAlignment = Alignment.Bottom) {
                LogoAndLines(spot, own = g != null && hasLogo(g), Modifier.fillMaxWidth(if (wide) 0.5f else 0.92f), gap = 5.dp, logo = {
                    if (g != null) HeroLogo(g, Modifier.riseIn(g.key, 0).widthIn(max = 380.dp).lightLogoShade(g), maxHeight = if (brief) (logoMax - 26).coerceAtLeast(26) else logoMax, textColor = ink, start = true)
                }) {
                    when {
                        g != null -> {
                            val m = g.meta
                            val facts = listOfNotNull(m.year?.toString(), m.developer, m.genres.firstOrNull()?.let { Collections.tidyGenre(it) }, g.platform.shortName)
                            if (facts.isNotEmpty()) Text(
                                facts.joinParts(), Modifier.riseIn(g.key, 1, 12.dp), style = MaterialTheme.typography.labelLarge.overArt(),
                                color = if (Themes.live.dark) lerp(page.color, Color.White, 0.55f) else ink.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val lines = (storyLines > 0 || brief) && story != null
                            if (lines && story != null) {
                                ClippedStory(story, MaterialTheme.typography.bodyMedium.overArt().copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content), ink.copy(alpha = 0.9f), Modifier.riseIn(g.key, 2, 12.dp), game = g, lines = if (brief) 1 else storyLines)
                            }
                            val runs = RunningGames.list.any { it.game?.key == g.key }
                            // Whole or not at all: never the tops of its letters.
                            val play = if (room < 36.dp + 40.dp * textRoom) emptyList() else listOfNotNull(
                                Tx.s(R.string.screens_running).takeIf { runs },
                                m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) },
                                m.lastPlayed.takeIf { it > 0 }?.let { playedAgo(it) },
                            )
                            // After the lines over it, as they come: there from the start, they slid in over it.
                            if (play.isNotEmpty()) Text(play.joinParts(), Modifier.riseIn(g.key, if (lines) 3 else 2, 12.dp), style = MaterialTheme.typography.titleSmall.overArt(), color = ink.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        entry?.all != null -> {
                            Text(page.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold).overArt(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (page.games == 1) Tx.p(R.plurals.home_games_count, 1) else Tx.p(R.plurals.home_stage_see_all_games, page.games, page.games), style = MaterialTheme.typography.titleSmall.overArt(), color = if (Themes.live.dark) page.color else Contrast.readable(page.color, Palette.Night.copy(alpha = 1f), Palette.Text), maxLines = 1)
                        }
                        entry != null -> {
                            Text(entry.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold).overArt(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(entry.item?.type?.ifBlank { null } ?: Tx.s(R.string.home_orbit_app), style = MaterialTheme.typography.titleSmall.overArt(), color = if (Themes.live.dark) page.color else Contrast.readable(page.color, Palette.Night.copy(alpha = 1f), Palette.Text), maxLines = 1)
                        }
                    }
                }
                if (wide && !short && g != null && story != null) PlainStory(story, g, Modifier.weight(1f).padding(start = 24.dp).riseIn(g.key, 2, 12.dp), white = dark)
            }
        }
      }
      // In a light look only the lines lie on the pane, and the story has one of its own.
      if (dark) ProvideArtNeed(spot, body) else body()
    }
}

/** Where Stage's words sit in their room: the start half (wide) or nearly all of it, the lower part. */
private val StageWordsWide = androidx.compose.ui.geometry.Rect(0f, 0.35f, 0.5f, 1f)
private val StageWordsNarrow = androidx.compose.ui.geometry.Rect(0f, 0.35f, 0.92f, 1f)

/**
 * The row of covers. Each is placed from the glide (one Animatable) in the layout phase only; the highlighted one is
 * bigger and ringed in the highlight's colour, a running game carries a mint dot, and the row scrolls once the
 * highlight is a third of the way along.
 */
@Composable
private fun StageRow(st: StageState, page: StagePage, live: Boolean, at: Int, modifier: Modifier, w: Dp, coverW: Dp, coverH: Dp) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val gap = 14.dp
    val margin = 30.dp
    val pitchPx = with(density) { (coverW + gap).toPx() }
    val marginPx = with(density) { margin.toPx() }
    val slot = StageLayout.slot(with(density) { (w - margin * 2).toPx() }, pitchPx)
    val shown = ((w - margin) / (coverW + gap)).toInt() + 1
    val count = page.entries.size
    val glide: () -> Float = { if (live) st.offset.value else at.toFloat() }
    val window by remember(page, live, slot, shown) { derivedStateOf { StageLayout.window(StageLayout.scroll(glide(), slot), shown, count) } }
    val running = RunningGames.list.mapNotNull { it.game?.key }.toHashSet()
    val ringColor = ringFor(Palette.highlightFor(page.color), Themes.live)
    val ringW = with(density) { (Themes.live.highlightThickness * 0.75f).coerceIn(1.2f, 6f).dp.toPx() }
    // Every cover is laid out at the highlight's size and drawn smaller when it is not the highlight, so its picture is
    // decoded for the big size and only ever shrunk: growing a small layer blurred the cover and stepped its corners.
    val big = 1.18f
    val bigW = coverW * big
    val bigH = coverH * big
    val growPx = with(density) { (bigW - coverW).toPx() / 2f }
    // The covers either side of the highlight step aside by what it grew (and its ring), so it never lies over them.
    val pushPx = growPx + ringW + with(density) { 6.dp.toPx() }
    // At its own size the row runs off the screen's edge. Beside the Studio the home stands smaller in the screen,
    // and the row fades out where it would have run on.
    val ends = if (StudioStep.of[LocalScreenSlot.current.ordinal].moving) Modifier.edgeFade(
        true, StudioRowFade,
        { if (StageLayout.scroll(glide(), slot) > 0.01f) 1f else 0f },
        { if (marginPx + (count - StageLayout.scroll(glide(), slot)) * pitchPx > with(density) { w.toPx() }) 1f else 0f },
    ) else Modifier
    val sink = st.press.sink()
    Box(modifier.then(ends)) {
        for (i in window) {
            val e = page.entries[i]
            key(e.key) {
                val on by remember(i, live) { derivedStateOf { live && st.index == i } }
                val side by remember(i, live) { derivedStateOf { if (!live) 0 else (i - st.index).coerceIn(-1, 1) } }
                val grow by animateFloatAsState(if (on) 1f else 1f / big, Motion.focus(), label = "stage-cover")
                val push by animateFloatAsState(side * pushPx, Motion.focus(), label = "stage-push")
                val ring by animateFloatAsState(if (on && st.focused && !st.onStrip) 1f else 0f, Motion.lift(), label = "stage-ring")
                // A cover in the shape the player chose (CoverShape) stands in it, on the row's floor in the middle of its place.
                val own = if (Grid.fixedShape) null else e.game?.let { CoverArts.chosen(ctx, it) }
                val stand = own?.within(bigW, bigH) ?: DpSize(bigW, bigH)
                val inPx = with(density) { (bigW - stand.width).toPx() / 2f }
                Box(
                    Modifier.align(Alignment.BottomStart).padding(bottom = 12.dp)
                        .zIndex(if (on) 1f else 0f)
                        .offset { IntOffset((marginPx - growPx + inPx + (i - StageLayout.scroll(glide(), slot)) * pitchPx + push).roundToInt(), 0) }
                        .size(stand)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            scaleX = if (on) grow * dip(sink.value) else grow; scaleY = scaleX
                            if (on) RowEnd.lean(this.density).let { translationX = it.x; translationY = it.y }
                        }
                        .menuOrigin(on && st.focused, shape = RoundedCornerShape(14.dp))
                        .drawWithContent {
                            drawContent()
                            if (ring > 0.01f) {
                                val inset = 4.dp.toPx() + ringW / 2f
                                drawRoundRect(
                                    ringColor, Offset(-inset, -inset), Size(size.width + inset * 2, size.height + inset * 2),
                                    CornerRadius(14.dp.toPx() + inset), alpha = ring, style = Stroke(ringW),
                                )
                            }
                        }
                        .pointerInput(e.key, live) {
                            detectTapGestures {
                                if (!live) return@detectTapGestures
                                if (st.index == i && st.focused) st.open(ctx) else st.goTo(i)
                            }
                        },
                ) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            shape = RoundedCornerShape(14.dp); clip = true
                            shadowElevation = (if (on) 18f else 8f) * this.density
                            ambientShadowColor = ringColor; spotShadowColor = Color.Black
                        },
                    ) {
                        StageCover(e, page, bigW, own)
                        // The covers beside the highlight step back under a veil of the theme's night, never by turning
                        // see-through: the wallpaper never shows through a cover.
                        val veil by animateFloatAsState(if (on || !st.focused) 0f else 0.22f, Motion.lift(), label = "stage-veil")
                        if (veil > 0.005f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Palette.Night.copy(alpha = 1f)))
                    }
                    if (e.game != null && e.game.key in running) {
                        Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(11.dp).clip(CircleShape).background(Palette.Mint).border(2.dp, Palette.NightDeep, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun StageCover(e: StageEntry, page: StagePage, coverW: Dp, own: CoverArts.Art?) {
    val g = e.game
    when {
        g != null -> GameArt(g, only = own, wraps = true)
        e.all != null -> Box(Modifier.fillMaxSize().background(lerp(page.color, Palette.Night, 0.45f)), contentAlignment = Alignment.Center) {
            val ink = inkOn(lerp(page.color, Palette.Night, 0.45f), Color.White, Themes.live)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.Forward, ink, Modifier.size(coverW * 0.26f))
                Spacer(Modifier.height(6.dp))
                Text(e.title, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        e.item != null -> TileArtView(e.item.art, coverW)
    }
}

/** The group's name and size on the left; what A and Y do on the right, for the dock's tile while the highlight is there ([onDock]). */
@Composable
private fun StageFooter(page: StagePage, e: StageEntry?, onDock: Boolean, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(page.color))
        Spacer(Modifier.width(8.dp))
        Text(
            listOfNotNull(page.title, page.games.takeIf { it > 0 }?.let { Tx.p(R.plurals.home_games_count, it) }).joinParts(),
            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge.overArt(), color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        // Trying layouts A keeps the layout instead (the try-on pill says so). With one screen they stand at its foot ([HomeFoot]).
        if (!ScreenRoles.alone) {
            // Said by the lower screen they are three of its row; here they are one that gives way together.
            val here = hintsHere()
            if (here && e != null) HomeHints.SaysA()
            HintPill(Modifier.awayWhileTrying()) { if (here) FitHints { StageHints(page, e, onDock) } else StageHints(page, e, onDock) }
        }
    }
}

/** What the buttons do for the highlighted cover. A turned page shows its group on the other screen first: that is not the dock. */
@Composable
private fun RowScope.StageHints(page: StagePage, e: StageEntry?, onDock: Boolean = false) {
    val g = e?.game
    if (onDock && g != null) {
        ButtonHint("A", Tx.s(R.string.screens_hint_open), Palette.Mint)
        ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, glyph = Glyph.Menu)
        return
    }
    val running = runningOf(g)
    ButtonHint(
        "A", ShopWords.press(g) ?: Tx.s(if (g == null) R.string.screens_hint_open else if (running != null) R.string.home_resume_hint_resume else R.string.screens_hint_play),
        Palette.Mint,
    )
    if (running != null) CloseHint(running, Tx.s(R.string.common_close))
    else if (g != null) ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, glyph = Glyph.Menu)
    if (page.games > 1) ButtonHint("X", Tx.s(R.string.screens_hint_search), Palette.Sky, glyph = Glyph.Search)
}

/**
 * The stage's buttons: Left / Right along the row (faster the longer they are held) or, on the strip, through the
 * pages; Up onto the strip (again: the top bar); Down off it, or on to the dock; A plays or opens.
 */
@Composable
private fun Modifier.stageKeys(st: StageState, ctx: android.content.Context): Modifier {
    val press = st.press
    return onFocusChanged {
        val was = st.focused
        st.focused = it.isFocused
        if (it.isFocused && !was) st.entry?.let { e -> st.select(e) }
        else if (!it.isFocused) { press.pressed = false; st.onStrip = false; if (Panels.focusedApp == st.entry?.pkg) Panels.focusedApp = null }
    }.onKeyEvent { e ->
        val down = e.type == KeyEventType.KeyDown
        val first = e.nativeKeyEvent.repeatCount == 0
        when (e.key) {
            Key.DirectionLeft, Key.DirectionRight -> {
                if (down) {
                    if (st.onStrip) st.flip(e.sideStep())
                    else {
                        val was = st.index
                        st.step(e.sideStep() * SpotlightRail.holdStep(e.nativeKeyEvent.eventTime - e.nativeKeyEvent.downTime))
                        if (st.index == was) RowEnd.hit(e.nativeKeyEvent.keyCode)
                    }
                }
                true
            }
            Key.DirectionUp -> {
                if (down && first) {
                    if (!st.onStrip) { st.onStrip = true; Sounds.move() } else if (TopBarFocus.enter()) st.onStrip = false
                }
                true
            }
            Key.DirectionDown -> if (st.onStrip) { if (down) { st.onStrip = false; Sounds.move() }; true } else false
            else -> if (st.onStrip && (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.ButtonA)) {
                if (!down) { st.onStrip = false; Sounds.move() }
                true
            } else tileKey(e, press, { st.open(ctx) }, null)
        }
    }
}

/** Stage's rows in Home & layout › Home screen (shown while Stage is the layout). */
@Composable
fun stageSettings(): SettingSection {
    val look = RestedLook.look
    return SettingSection(Tx.s(R.string.home_stage_settings), en = "Stage",
        rows = listOf(
            choice(
                Tx.s(R.string.home_stage_holds), Glyph.Home, Palette.Lavender, Tx.s(R.string.home_stage_holds_help),
                Orbit.Groups, look.stageGroups, en = "Stage holds",
            ) { v -> updateLook { it.copy(stageGroups = v) } }.copy(keywords = "stage pages groups systems collections apps"),
            choice(
                Tx.s(R.string.home_stage_covers), Glyph.Grid, Palette.Mint, Tx.s(R.string.home_stage_covers_help),
                StageMode.Covers, look.stageCovers, en = "Stage cover size",
                look = { v -> LayoutPreview("stage", Modifier.fillMaxSize(), rounded = false, look = look.copy(stageCovers = v)) },
            ) { v -> updateLook { it.copy(stageCovers = v) } }.copy(keywords = "stage covers size small medium large bigger smaller"),
            choice(
                Tx.s(R.string.home_stage_backdrop), Glyph.Image, Palette.Peach, Tx.s(R.string.home_stage_backdrop_help),
                SpotlightMode.Backdrops, look.stageBackdrop, en = "Stage backdrop",
                look = { v -> LayoutPreview("stage", Modifier.fillMaxSize(), rounded = false, look = look.copy(stageBackdrop = v)) },
            ) { v -> updateLook { it.copy(stageBackdrop = v) } }.copy(keywords = "stage backdrop background art hero blur cover dim wallpaper"),
        ),
    )
}
