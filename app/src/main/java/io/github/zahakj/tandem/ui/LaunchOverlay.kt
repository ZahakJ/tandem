package io.github.zahakj.tandem.ui

import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.Context
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.LaunchProblem
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.PlayerChoices
import io.github.zahakj.tandem.RetroArchCores
import io.github.zahakj.tandem.Processes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The launch animation and Pip's launch problems. Shown above everything by [LaunchOverlay]. */
object LaunchFx {
    /** [look]: what runs is still being looked at; it says what comes instead of the game, if anything. [held]: the zoom waits for that. */
    class Launch(
        val ctx: Context, val plan: Launcher.Plan, val id: Int, val quick: Boolean = false,
        val look: kotlinx.coroutines.Deferred<(() -> Unit)?>? = null, val held: Boolean = false,
        /** How the launch is called off until the game opens. */
        val wait: io.github.zahakj.tandem.LaunchWait? = null,
    ) {
        /** Set once the emulator has been asked to start: a launch is never started twice. */
        @Volatile var started = false
    }

    /** The game being launched right now, while its art zooms. */
    var playing by mutableStateOf<Launch?>(null)
        private set

    /** The launch that B still calls off, if any (with motion off too). */
    internal var waiting by mutableStateOf<io.github.zahakj.tandem.LaunchWait?>(null)
    internal fun ended(w: io.github.zahakj.tandem.LaunchWait) { if (waiting === w) waiting = null }

    /** [w] was called off in the handheld's sleep: nothing of it is left on the screen. Main thread. */
    internal fun gone(w: io.github.zahakj.tandem.LaunchWait) { if (playing?.wait === w) done() }

    /** Something that stopped the last launch, explained by Pip. */
    var problem: LaunchProblem?
        get() = stopped
        set(p) {
            // Asked anew each time: never with "Start anyway" highlighted because it was the answer last time.
            if (p is LaunchProblem.HalfSave) FocusMemory.forget(spot(p))
            stopped = p.takeIf { it !is LaunchProblem.Left }
        }
    /** Where the highlight of [p]'s panel is kept. A second question starts on its first answer, not where the first one was pressed. */
    internal fun spot(p: LaunchProblem): String = "problem:${p.game.key}" + if ((p as? LaunchProblem.HalfSave)?.sure == true) ":sure" else ""
    private var stopped by mutableStateOf<LaunchProblem?>(null)

    private var serial = 0
    private var hosts = 0

    /** True while a launch is under way; a second press waits for it instead of starting twice. */
    val busy: Boolean get() = playing != null

    /** Whether the overlay is there to show something while a game starts. */
    val shown: Boolean get() = hosts > 0

    /** Animate only when the overlay is on screen and the user hasn't turned motion down. */
    fun canAnimate(): Boolean = hosts > 0 && !Store.settings.reduceMotion && SystemPrefs.data.launchAnimation

    /** [quick]: a game that is already running comes back with a short zoom, not the whole launch. */
    fun play(ctx: Context, plan: Launcher.Plan, quick: Boolean = false, look: kotlinx.coroutines.Deferred<(() -> Unit)?>? = null, held: Boolean = false, wait: io.github.zahakj.tandem.LaunchWait? = io.github.zahakj.tandem.LaunchWait(ctx)) {
        playing = Launch(ctx, plan, ++serial, quick, look, held, wait); PipMind.cheer()
    }

    /** The steps of a launch as they are drawn. */
    internal interface Stage {
        /** The card comes forward; doesn't wait for it. */
        fun lift()
        /** It zooms past the screen, which stays dark after it. */
        suspend fun zoom()
        /** It goes back to its place, and the home is there again. */
        suspend fun back()
        suspend fun start()
    }

    /**
     * [l], step by step. Nothing starts before [Launch.look] has answered: until then the zoom's last, dark picture stays.
     * When something else comes instead of the game, the card first goes back. A [Launch.held] one zooms only after the
     * answer, and comes forward meanwhile unless that is there in a moment. Called off ([Launch.wait]), the card goes back
     * from wherever it is, and nothing starts.
     */
    internal suspend fun run(l: Launch, s: Stage) {
        val wait = l.wait ?: return steps(l, s)
        wait.until { steps(l, s) }
        if (!wait.dropped.isCompleted) return
        if (!wait.asleep) s.back()
        if (playing === l) done()
    }

    private suspend fun steps(l: Launch, s: Stage) {
        suspend fun stopped(): Boolean {
            val other = l.look?.await() ?: return false
            if (l.wait?.claim() == false) return true
            s.back(); done(); other()
            return true
        }
        if (l.held && l.look != null) {
            val quick = withTimeoutOrNull(LIFT_MS) { l.look.join(); true } == true
            if (!quick) s.lift()
            if (stopped()) return
            Launcher.cue()
            if (quick) s.lift()
        } else s.lift()
        s.zoom()
        if (stopped()) return
        l.started = true
        s.start()
    }

    private const val LIFT_MS = 100L

    /** A launch waiting for an answer: starting it would close the games in it (CloseAsk.kt). */
    var closeAsk by mutableStateOf<CloseAsk?>(null)
        private set

    fun askToClose(ctx: Context, plan: Launcher.Plan, closing: List<io.github.zahakj.tandem.RunningGame>) {
        FocusMemory.forget(CloseAsk.ROUTE)
        closeAsk = CloseAsk(ctx, plan, closing, ++serial)
    }

    fun endCloseAsk() { closeAsk = null; Nav.focusTick++ }

    /** A launch waiting for the user to say yes to a player from a platform file in ROMs/ (PlayerAsk.kt). */
    var playerAsk by mutableStateOf<PlayerAsk?>(null)
        private set

    fun askPlayer(ctx: Context, game: io.github.zahakj.tandem.Game, bottom: Boolean?, spec: io.github.zahakj.tandem.LaunchSpec) {
        FocusMemory.forget(PlayerAsk.ROUTE)
        playerAsk = PlayerAsk(ctx, game, bottom, spec, ++serial)
    }

    fun endPlayerAsk() { playerAsk = null; Nav.focusTick++ }

    internal fun done() { playing = null; Nav.focusTick++ }
    internal fun attach() { hosts++ }
    internal fun detach() { hosts-- }
}

/** Counts popups owned by features, so the app's own button handling stays out of their way. */
@Composable
fun PanelGuard(visible: Boolean) {
    if (!visible) return
    DisposableEffect(Unit) {
        Nav.openPanels++
        onDispose { Nav.openPanels-- }
    }
}

/** Place once in the app root, above the screens. */
@Composable
fun LaunchOverlay() {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        LaunchFx.attach()
        onDispose { LaunchFx.detach() }
    }
    // Newly installed or removed apps show up in Android Games, but only once Tandem is in front again, so nothing
    // runs while a game is playing.
    val lifecycle = (ctx as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    val changes = Emulators.changes
    LaunchedEffect(changes) {
        if (changes == 0 || lifecycle == null) return@LaunchedEffect
        delay(800)
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        reloadLibrary(ctx)
    }
    LaunchFx.playing?.let { LaunchAnimation(it) }
    val w = LaunchFx.waiting
    var long by remember(w) { mutableStateOf(false) }
    LaunchedEffect(w) { if (w != null) { delay(NOTE_MS); long = true } }
    // A save on its way says so itself.
    val noted = w != null && long && io.github.zahakj.tandem.saves.SaveLink.hold == null
    WaitBack(noted)
    WaitNote(noted)
    SaveHoldPanel()
    CloseAskPanel()
    PlayerAskPanel()
    ProblemPanel()
}

/**
 * The game's art comes forward from the card it was opened on, in that card's own shape, then zooms past the screen
 * while everything fades to night; the emulator opens on the last frame. Games going to the bottom screen drop downwards instead.
 */
@Composable
private fun LaunchAnimation(launch: LaunchFx.Launch) {
    val plan = launch.plan
    val game = plan.game
    val pop = remember(launch.id) { Animatable(0f) }
    val zoom = remember(launch.id) { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // With the screens swapped this overlay lives in the bottom-screen window, which is closed as the game takes
    // over: the effect below is cancelled mid-wait. The launch must still end there, or the next time that window is
    // composed (Home, say) it would start the game all over again.
    DisposableEffect(launch.id) { onDispose { if (launch.started && LaunchFx.playing === launch) LaunchFx.done() } }
    LaunchedEffect(launch.id) {
        if (launch.started) { LaunchFx.done(); return@LaunchedEffect }
        // Take focus so the D-pad can't move the grid underneath mid-launch.
        runCatching { focus.requestFocus() }
        // Ask Shizuku which apps are running while the art animates, so starting is instant at the end.
        if (launch.look == null) launch(Dispatchers.IO) { Processes.names(maxAgeMs = 0) }
        val scope = this
        LaunchFx.run(launch, object : LaunchFx.Stage {
            private var lifting: kotlinx.coroutines.Job? = null
            private var liftedAt = 0L
            override fun lift() {
                liftedAt = android.os.SystemClock.uptimeMillis()
                lifting = scope.launch { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
            }
            override suspend fun zoom() {
                // One that waited has been forward long enough.
                if (!launch.quick) delay((240 - if (launch.held) android.os.SystemClock.uptimeMillis() - liftedAt else 0).coerceAtLeast(0))
                zoom.animateTo(1f, tween(if (launch.quick) 160 else 360, easing = FastOutSlowInEasing))
            }
            override suspend fun back() {
                lifting?.cancel()
                if (pop.value == 0f && zoom.value == 0f) return
                val away = scope.launch { zoom.animateTo(0f, tween(BACK_MS, easing = FastOutSlowInEasing)) }
                pop.animateTo(0f, tween(BACK_MS, easing = FastOutSlowInEasing))
                away.join()
            }
            override suspend fun start() {
                // Not waited for once the launch is called off: what it still does then opens nothing.
                val problem = scope.async(Dispatchers.IO) { Launcher.start(launch.ctx, plan, launch.wait) }.await()
                if (launch.wait?.dropped?.isCompleted == true) return
                if (problem != null) {
                    LaunchFx.done()
                    LaunchFx.problem = problem
                    return
                }
                // Stay dark while the emulator comes up, then clear so Tandem looks normal when the player returns. A cold
                // start (Eden, say) can take longer than that: until Tandem is actually covered, a few seconds at most, or
                // the library would flash back between the launch and the game.
                delay(1200)
                if (!plan.bottom) withTimeoutOrNull(3_800) { lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) } }
                LaunchFx.done()
            }
        })
    }
    val p = pop.value
    val z = zoom.value
    // The card the game was opened on: its shape and, in this window, its place. From anything that is no cover (a Play
    // button, a list row) the art has its cover's own shape and comes forward in the middle.
    val card = remember(launch.id) { ActionMenu.origin?.takeIf { it.isAttached } }
    val from = remember(launch.id) { card?.boundsInRoot()?.takeIf { coverLike(it.width / density.density, it.height / density.density) } }
    val shape = remember(launch.id) {
        from?.let { it.width / it.height } ?: CoverArts.of(launch.ctx, game)?.firstOrNull()?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 1f
    }.coerceIn(0.5f, 2.2f)
    val artH = minOf(ART_HEIGHT, ART_WIDTH / shape)
    var self by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val bottom = remember(launch.id) { plan.bottom && io.github.zahakj.tandem.LaunchDisplay.optionsFor(launch.ctx, true) != null }
    Box(
        Modifier.fillMaxSize()
            .onPlaced { self = it }
            .focusRequester(focus).focusable().onKeyEvent { true }
            .background(Palette.NightDeep.copy(alpha = (LAUNCH_DIM * p.coerceAtMost(1f) + (1f - LAUNCH_DIM) * z).coerceIn(0f, 1f)))
            .drawBehind {
                // Its place on the home goes dark as the card leaves it, ring and all, so there is one card, not two.
                val here = self?.takeIf { it.isAttached } ?: return@drawBehind
                if (from == null || card?.isAttached != true || here.findRootCoordinates() !== card.findRootCoordinates()) return@drawBehind
                val at = from.translate(-here.boundsInRoot().topLeft).inflate(8.dp.toPx())
                drawRoundRect(
                    Palette.NightDeep, at.topLeft, at.size, androidx.compose.ui.geometry.CornerRadius(at.minDimension * ActionMenu.originRound),
                    alpha = (p * 3f).coerceIn(0f, 1f) * 0.92f,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // The art sits at the very centre of the screen and the name hangs below it without moving it: the zoom grows
        // from the middle and covers the screen evenly, never pushed up and cut off at the top (the bottom screen is
        // short), and nothing shifts as the name fades.
        Box(
            Modifier.size(artH * shape, artH)
                .graphicsLayer {
                    val here = self?.takeIf { it.isAttached }
                    val start = from?.takeIf { here != null && card?.isAttached == true && here.findRootCoordinates() === card.findRootCoordinates() }
                    val s0 = if (start != null) start.height / size.height else 0.55f
                    val s = (s0 + (1f - s0) * p) * (if (bottom) 1f - 0.4f * z else 1f + 3.2f * z * z)
                    scaleX = s; scaleY = s
                    // Not there yet while it waits on its tile; from no tile, it fades in and, going back, out.
                    val there = if (launch.look == null) 1f else if (start == null) (p * 4f).coerceIn(0f, 1f) else if (p == 0f) 0f else 1f
                    alpha = (1f - z * z).coerceIn(0f, 1f) * there
                    val way = if (start != null && here != null) start.center - here.boundsInRoot().center else androidx.compose.ui.geometry.Offset.Zero
                    translationX = way.x * (1f - p)
                    translationY = way.y * (1f - p) + if (bottom) z * size.height * 3f else 0f
                }
                .shadow(28.dp, RoundedCornerShape(18.dp), ambientColor = Palette.forName(game.platform.id), spotColor = Palette.forName(game.platform.id))
                .clip(RoundedCornerShape(18.dp)),
        ) { GameArt(game, told = true) }
        Column(
            Modifier
                .layout { m, c ->
                    // Reports its own size to the centring Box, then draws a gap below the art's bottom edge.
                    val placed = m.measure(c)
                    layout(placed.width, placed.height) { placed.place(0, (artH / 2 + 18.dp).roundToPx() + placed.height / 2) }
                }
                .graphicsLayer { alpha = ((2f * p - 1f) * (1f - 2f * z)).coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(game.title, style = MaterialTheme.typography.headlineSmall.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(if (game.platform.isApps) "Android" else PlayerChoices.label(plan.spec), Palette.forName(game.platform.id)) // tx-ok: a name
                if (bottom) Pill(Tx.s(R.string.play_launch_bottom), Palette.Sky)
            }
        }
    }
}

/**
 * B calls a waiting start off where the player sees one: its card is there, or the note ([noted]), or nothing else is.
 * With motion off there is no card, and B is for the folder, menu or page that is open until the note says otherwise.
 */
@Composable
internal fun WaitBack(noted: Boolean) {
    val w = LaunchFx.waiting ?: return
    // Composed anew as the note comes: then it goes before whatever was opened meanwhile.
    if (noted || LaunchFx.playing != null || Host.bare) androidx.compose.runtime.key(noted) { androidx.activity.compose.BackHandler { w.drop() } }
}

/** A start that waits longer than a moment says so, and that B goes back. */
@Composable
private fun WaitNote(noted: Boolean) {
    Box(Modifier.fillMaxSize().padding(bottom = 28.dp), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.animation.AnimatedVisibility(noted, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Palette.Card).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(Tx.s(R.string.play_wait), color = Palette.Text, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                // Here, wherever the other hints are: nothing else on the screen says it.
                CompositionLocalProvider(LocalHintSink provides null, LocalHintsAway provides emptySet()) {
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { LaunchFx.waiting?.drop() })
                }
            }
        }
    }
}
private const val NOTE_MS = 1_500L

/** How long the card takes to go back when something else comes instead of the game. */
private const val BACK_MS = 200

/** How dark the home goes behind the card before it zooms: enough that the name under it reads alone. */
private const val LAUNCH_DIM = 0.84f

/** The most room the art takes before it zooms: a tall cover is as high as this, a wide one as wide. */
private val ART_HEIGHT = 190.dp
private val ART_WIDTH = 260.dp

/** Whether a card of [w] by [h] dp can be a cover: a button or a list row is lower than any, a page wider. */
internal fun coverLike(w: Float, h: Float): Boolean = h >= 60f && w >= 44f && w / h in 0.45f..2.4f

/** Pip explains why a game didn't start, and offers the fix. */
@Composable
private fun ProblemPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = LaunchFx.problem
    val shown = rememberLatest(current)
    val close: () -> Unit = { LaunchFx.problem = null; Nav.focusTick++ }
    PanelGuard(current != null)
    OverlayPanel(current != null, onClose = close) {
        val p = shown ?: return@OverlayPanel
        val game = p.game
        val text = if (p.getOne(ctx)) Tx.s(R.string.play_problem_no_emulator, game.platform.name) to Tx.s(R.string.getemu_problem_text, game.title)
            else if (p is LaunchProblem.NoEmulator && p.suggested?.let { !RetroArchCores.needsDownload(it) && !it.gettable(ctx) } == true) {
                if (game.platform.players.isEmpty()) Tx.s(R.string.play_problem_no_emulator, game.platform.name) to Tx.s(R.string.play_problem_no_emulator_text)
                else Tx.s(R.string.play_problem_not_installed, PlayerChoices.label(p.suggested)) to Tx.s(R.string.getemu_pick_other)
            }
            else describe(p)
        val newer = remember(p, Emulators.installed) { (p as? LaunchProblem.WontOpen)?.let { EmulatorsUi.newer(ctx, it.spec) } }
        ProblemCard(text.first, text.second, Tx.s(R.string.getemu_elsewhere).takeIf { newer == EmulatorsUi.Newer.There }) {
            val spot = LaunchFx.spot(p)
            // Each with a key for focus (never the label, which is in the language of the moment).
            val actions = buildList<Triple<String, String, () -> Unit>> {
                fun add(key: String, label: String, action: () -> Unit) = add(Triple(key, label, action))
                when (p) {
                    is LaunchProblem.NoEmulator -> {
                        val s = p.suggested
                        if (s != null && RetroArchCores.needsDownload(s)) {
                            add("open", Tx.s(R.string.play_problem_open_retroarch)) {
                                close(); if (!Emulators.openApp(ctx, s.packageName)) Toasts.show(Tx.s(R.string.getemu_cant_open, s.name))
                            }
                        } else if (p.getOne(ctx)) {
                            add("emulators", Tx.s(R.string.getemu_problem)) { close(); EmulatorsUi.open(ctx, game.platform) }
                        } else if (s != null && s.gettable(ctx)) {
                            add("get", Tx.s(R.string.play_problem_get, s.name)) {
                                close(); if (!EmulatorsUi.get(ctx, s.packageName, game.platform.id) && !Emulators.openOwnPlace(ctx, s)) Toasts.show(Tx.s(R.string.getemu_cant_open, s.name))
                            }
                        }
                        add("systems", Tx.s(R.string.play_problem_systems)) { close(); Nav.go(Route.Systems) }
                    }
                    is LaunchProblem.WontOpen -> {
                        if (game.platform.players.size > 1) add("pick", Tx.s(R.string.play_problem_pick_other)) { close(); Nav.go(Route.Systems) }
                        else add("systems", Tx.s(R.string.play_problem_systems)) { close(); Nav.go(Route.Systems) }
                        if (newer == EmulatorsUi.Newer.Here) add("update", Tx.s(R.string.play_problem_update, PlayerChoices.label(p.spec))) { close(); EmulatorsUi.get(ctx, p.spec.packageName, game.platform.id, update = true) }
                    }
                    is LaunchProblem.FileMissing -> add("rescan", Tx.s(R.string.play_problem_rescan)) { close(); scope.launch { reloadLibrary(ctx, announce = true) } }
                    is LaunchProblem.AppMissing -> add("hide", Tx.s(R.string.play_problem_hide)) {
                        close(); Store.update(game.key) { it.copy(hidden = true) }; Toasts.show(Tx.s(R.string.play_problem_hidden))
                    }
                    is LaunchProblem.BadShortcut, is LaunchProblem.Left -> {}
                    is LaunchProblem.NotOffline -> add("anyway", Tx.s(R.string.play_problem_start_anyway)) {
                        close(); io.github.zahakj.tandem.Offline.allowOnce(game); LaunchFx.play(ctx, p.plan)
                    }
                    is LaunchProblem.HalfSave -> if (p.sure) {
                        add("not", Tx.s(R.string.home_explainer_not_now), close)
                        add("start", Tx.s(R.string.play_problem_start_anyway)) { close(); LaunchFx.play(ctx, p.plan.onHalfSave()) }
                    } else {
                        if (p.access) add("access", Tx.s(R.string.settings_access)) { close(); openSetting("play", rowKey("Playing", "Device access")) }
                        else add("again", Tx.s(R.string.shop_try_again)) { close(); LaunchFx.play(ctx, p.plan) }
                        add("anyway", Tx.s(R.string.play_problem_start_anyway)) { LaunchFx.problem = p.copy(sure = true) }
                    }
                }
                if ((p as? LaunchProblem.HalfSave)?.sure != true) add("ok", Tx.s(R.string.play_problem_ok), close)
            }
            RowButtons {
                actions.forEachIndexed { i, (key, label, action) -> RowButton(Answer(label), LocalWordKeys.current(i == 0, i == actions.lastIndex).takesFocus(spot, key, i == 0), if (i == 0) Palette.Mint else Palette.Lavender, onClick = action) }
            }
        }
    }
}

/** Pip, what is the matter, and the [buttons] that help, which are always whole: on a small screen the words give way. [more] stands under the words. */
@Composable
internal fun ProblemCard(title: String, text: String, note: String? = null, mood: Int = 2, more: (@Composable () -> Unit)? = null, buttons: @Composable () -> Unit) = OnePlace {
    val words = rememberCardWords()
    Row(
        Modifier.width(600.dp).clip(RoundedCornerShape(26.dp)).background(Palette.Card).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // On a small screen with large words, the words need the room.
        if (!ScreenRoles.alone || LocalDensity.current.fontScale <= 1.15f) {
            Pip(if (more != null && ScreenRoles.alone) 60.dp else 96.dp, mood = mood)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            // Where the whole card is drawn smaller already (OnePlace), its words may give less.
            WholeWords(words, Modifier.weight(1f, fill = false), if (oneNarrow) 1.04f else 0.9f) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                more?.invoke()
                if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = Palette.Butter)
            }
            Spacer(Modifier.height(4.dp))
            CompositionLocalProvider(LocalWordKeys provides words.keys) { buttons() }
            LocalCardFoot.current?.let { FitHints(Modifier.align(Alignment.CenterHorizontally)) { it() } }
        }
    }
}

/** What moves a card's words where they don't all fit, as on the sharing panels: Up from its first button, Down from its last. */
internal class CardWords(val scroll: ScrollState, private val scope: CoroutineScope) {
    var scrolls = false

    val keys: (Boolean, Boolean) -> Modifier = { first, last -> Modifier.onPreviewKeyEvent { e ->
        val by = when {
            !scrolls -> 0
            first && e.key == Key.DirectionUp && scroll.canScrollBackward -> -1
            last && e.key == Key.DirectionDown && scroll.canScrollForward -> 1
            else -> 0
        }
        if (by != 0 && e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollTo((scroll.value + by * scroll.viewportSize * 2 / 3).coerceIn(0, scroll.maxValue)) }
        by != 0
    } }
}

@Composable
internal fun rememberCardWords(): CardWords {
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    return remember(scroll) { CardWords(scroll, scope) }
}

/** For the first and the last button of a card: the keys that move its words ([CardWords]). */
internal val LocalWordKeys = staticCompositionLocalOf<(first: Boolean, last: Boolean) -> Modifier> { { _, _ -> Modifier } }

/** Words one under the other, made a little smaller together until all of them show; never below [least] of the normal size, then they scroll. */
@Composable
internal fun WholeWords(on: CardWords, modifier: Modifier, least: Float = 0.9f, words: @Composable () -> Unit) = SubcomposeLayout(modifier) { room ->
    val sizes = listOf(1f, 0.94f, 0.88f, 0.82f, 0.76f, 0.7f).filter { it == 1f || fontScale * it >= least }
    val free = room.copy(minHeight = 0, maxHeight = Constraints.Infinity)
    @Composable fun All(k: Float, m: Modifier) = CompositionLocalProvider(LocalDensity provides Density(density, fontScale * k)) { Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) { words() } }
    val whole = sizes.firstNotNullOfOrNull { k -> subcompose(k) { All(k, Modifier) }.first().measure(free).takeIf { it.height <= room.maxHeight } }
    on.scrolls = whole == null
    val it = whole
        ?: subcompose("scrolls") { All(sizes.last(), Modifier.fadingEdges(on.scroll).verticalScroll(on.scroll)) }.first().measure(room.copy(minHeight = 0)) // tx-ok: an id
    layout(it.width, it.height) { it.place(0, 0) }
}

/** Title and friendly explanation for a launch problem. */
private fun describe(p: LaunchProblem): Pair<String, String> {
    val game = p.game
    val system = game.platform.name
    return when (p) {
        is LaunchProblem.NoEmulator -> if (p.suggested != null) {
            if (RetroArchCores.needsDownload(p.suggested)) {
                val core = RetroArchCores.coreName(p.suggested)
                Tx.s(R.string.play_problem_core_missing, core) to Tx.s(R.string.play_problem_core_missing_text, core, game.title)
            } else {
                Tx.s(R.string.play_problem_not_installed, PlayerChoices.label(p.suggested)) to Tx.s(R.string.play_problem_not_installed_text, PlayerChoices.label(p.suggested), system, game.title)
            }
        } else {
            Tx.s(R.string.play_problem_no_emulator, system) to Tx.s(R.string.play_problem_no_emulator_text)
        }
        is LaunchProblem.WontOpen ->
            Tx.s(R.string.play_problem_wont_open, PlayerChoices.label(p.spec)) to
                (p.detail?.let { Tx.s(R.string.play_problem_wont_open_detail, game.title, it) } ?: Tx.s(R.string.play_problem_wont_open_text, game.title))
        is LaunchProblem.FileMissing -> Tx.s(R.string.play_problem_missing) to Tx.s(R.string.play_problem_missing_text, game.file.name)
        is LaunchProblem.BadShortcut -> Tx.s(R.string.play_problem_shortcut) to Tx.s(R.string.play_problem_shortcut_text, game.file.name, p.detail.toString())
        is LaunchProblem.AppMissing -> Tx.s(R.string.play_problem_app_missing, game.title) to Tx.s(R.string.play_problem_app_missing_text)
        // Names nothing: this shows while a hidden game is being started.
        is LaunchProblem.Left -> "" to ""
        is LaunchProblem.HalfSave -> Tx.s(R.string.saves_half_title) to
            Tx.s(if (p.sure) R.string.saves_half_anyway else if (p.access) R.string.saves_half else R.string.saves_half_stuck)
        is LaunchProblem.NotOffline -> Tx.s(R.string.play_problem_not_offline) to Tx.s(R.string.play_problem_not_offline_text)
    }
}

/** Tandem can get it, or the person's own list says where it is. */
private fun io.github.zahakj.tandem.LaunchSpec.gettable(ctx: android.content.Context): Boolean = ownPlace != null || EmulatorsUi.gets(ctx, packageName)

/** Nothing here plays its system, and Tandem can get something that does. */
private fun LaunchProblem.getOne(ctx: android.content.Context): Boolean =
    this is LaunchProblem.NoEmulator && !(suggested != null && RetroArchCores.needsDownload(suggested)) && game.platform.players.isEmpty() && EmulatorsUi.has(ctx, game.platform)
