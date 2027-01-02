package io.github.zahakj.tandem.ui

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.CompanionShelf
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.DeckGames
import io.github.zahakj.tandem.GameClip
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.GameScreens
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Performance
import io.github.zahakj.tandem.PerformancePlan
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.ScreenOff
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import java.io.File
import java.util.Date
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/*
 * The bottom screen while a game plays on the top one (GameCompanion.kt): the game's art, or Tandem's companion.
 *
 * It must cost next to nothing while the game runs. Nothing here uses an infinite transition: the entrance is one
 * short animation, and all the motion while bright (the art's slow pan and zoom, the logo's sway and shine, Pip's
 * groove and its notes) reads one [SteadyClock] in graphics-layer and draw lambdas (no recomposition), ticking at a
 * steady 30 fps. It is not the shared Ambient clock: that one calms down when nobody touches Tandem, and here the
 * player is busy with the game, so it froze and stuttered (docs/PERFORMANCE.md, "The in-game companion"). The timer
 * recomposes one Text once a second. After a minute without a touch the screen dims and the motion eases into its
 * rest pose over the fade, then stops: only the minute timer and a burn-in drift of a pixel or two every 40 seconds remain (well
 * under 1 fps). A touch wakes it all again (easing back in); while dimmed, the first touch only wakes.
 *
 * Dark (ScreenOff.kt: the Screen off mode, or the Off after timer running out) goes further: the faces fade out and
 * leave the composition, and what remains is one black box that never redraws. The panel is an OLED, so black pixels
 * are off pixels. A touch, or Home bringing the game back, lights it again; that first touch only wakes.
 */

/** How long the dim fades, and the motion eases to rest. */
private const val DIM_FADE_MS = 1_800

/** The longest the entrance waits for Tandem's bottom-screen window to go (it normally goes within a second). */
private const val COVERED_MAX_MS = 3_000L

@Composable
fun CompanionScreen(info: CompanionInfo, activity: CompanionActivity, held: Boolean = false) {
    // Arabic falls back to Android's own Arabic font, whose letters sit smaller than Nunito's at the same size: here,
    // where Latin game names stand beside Arabic words in every line, the Arabic is set a step larger so both read
    // at one size and weight.
    if (io.github.zahakj.tandem.Lang.locale.language == "ar") {
        val t = MaterialTheme.typography
        fun androidx.compose.ui.text.TextStyle.up() = copy(fontSize = fontSize * 1.08f)
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = t.copy(
                titleLarge = t.titleLarge.up(), titleMedium = t.titleMedium.up(), titleSmall = t.titleSmall.up(),
                labelLarge = t.labelLarge.up(), labelMedium = t.labelMedium.up(), labelSmall = t.labelSmall.up(),
                bodyLarge = t.bodyLarge.up(), bodyMedium = t.bodyMedium.up(),
            ),
        ) { Held(held) { CompanionScreenBody(info, activity, held) } }
    } else Held(held) { CompanionScreenBody(info, activity, held) }
}

/** This companion is the held-up one (CompanionPanel), not the one under it. */
private val LocalHeldUp = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun Held(held: Boolean, content: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(LocalHeldUp provides held, content = content)

@Composable
private fun CompanionScreenBody(info: CompanionInfo, activity: CompanionActivity, held: Boolean) {
    val resumed = rememberResumed()
    val motion = !Themes.still && !Store.settings.reduceMotion
    // Notes (CompanionNotes.kt) never dim: reading one, or typing on the keyboard, isn't a touch here. Another game
    // starts on its own face, not on the last game's notes.
    LaunchedEffect(info.key) { CompanionNotes.follow(info.key); CompanionManual.follow(info.key); CompanionAchievements.follow(info.key) }
    // The music page is of no game: it goes with the companion.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { CompanionMusic.hide() } }
    // A manual being read (ManualReader.kt) doesn't dim either: a page is read for minutes without a touch.
    val notes = CompanionNotes.open
    // Bright, dimmed or dark (ScreenOff.kt), from the mode, the Off after setting and when the panel was last touched
    // (the activity keeps that, since Home bringing the game back counts too). The next change is one delay away; a
    // dark panel has none coming, so nothing runs until it is touched. Starts in the right state: a Screen off panel
    // is black from its first frame, never the art fading out.
    val manual = CompanionManual.open
    // Nor does the Deck (DeckPanel.kt): a dimmed keyboard would swallow its first key to wake up.
    val deck = activity.face.value == GameCompanion.DECK
    // Nor the achievements page (RaCompanion.kt): a hint is read, not touched.
    val achievements = CompanionAchievements.open
    // Nor the monitor (SystemMonitor.kt): it is read, not touched.
    val monitor = activity.face.value == GameCompanion.MONITOR
    // Nor the app picker (CompanionAppPicker.kt), nor while it is held up with the controller (CompanionPanel): the
    // player is in it.
    val picker = activity.picker.mode != null
    // Nor the music page (CompanionMusic.kt).
    val music = CompanionMusic.open
    val busy = notes || manual || deck || achievements || monitor || picker || music
    val reading = busy || held
    val darkMode = info.mode == GameCompanion.DARK
    val offAfterMs = HomeStore.settings.companionOffAfter * 60_000L
    val touched = activity.touchedAt.value
    var show by remember(info.key) { mutableStateOf(ScreenOff.show(darkMode, offAfterMs, null, 0L, reading)) }
    LaunchedEffect(info.key, touched, resumed, reading, darkMode, offAfterMs) {
        while (true) {
            val now = SystemClock.uptimeMillis()
            val sinceTouch = touched?.let { now - it }
            val sinceShown = now - activity.shownAt
            show = ScreenOff.show(darkMode, offAfterMs, sinceTouch, sinceShown, reading)
            // Stopped (the handheld asleep, an app over it): no timer; coming back counts as a touch (onStart).
            if (!resumed) return@LaunchedEffect
            delay(ScreenOff.nextChangeMs(darkMode, offAfterMs, sinceTouch, sinceShown, reading) ?: return@LaunchedEffect)
        }
    }
    val dim = show == ScreenOff.Show.Dim
    val dark = show == ScreenOff.Show.Dark
    val wake = { activity.wake() }
    // The companion opens underneath Tandem's own bottom-screen window (GameCompanion.tandemBelow): its entrance
    // waits until that window goes, so it plays where it can be seen instead of finishing unseen and popping in.
    var uncovered by remember(info.key) { mutableStateOf(!GameCompanion.tandemBelow) }
    LaunchedEffect(info.key) {
        withTimeoutOrNull(COVERED_MAX_MS) { snapshotFlow { GameCompanion.tandemBelow }.first { !it } }
        uncovered = true
    }
    // A soft fade in for Tandem's companion, again for each new game; the art has its own, staged entrance.
    val enter = remember(info.key) { Animatable(if (motion && !held && activity.backFor != info.key) 0f else 1f) }
    LaunchedEffect(info.key, uncovered) { if (uncovered) enter.animateTo(1f, tween(1100)) }
    // A large picture is there with its page, never an empty card first: what the setup's pages show of the game's
    // art is read ahead, at the size it is shown, while the companion is lit and in front. Dark or covered, it is let
    // go again: the game has that memory. Today's companion shows no such picture and reads nothing ahead.
    val ahead = remember(info.systemId, info.key, info.hero, info.box, BottomStore.revision) {
        val whole = BottomStore.whole(info.systemId, info.key)
        val m = activity.resources.displayMetrics
        buildList {
            if (whole.faces.all { it.classic }) return@buildList
            if (whole.background.kind == "art") (info.hero ?: info.box)?.let { add(Triple(it, m.widthPixels, m.heightPixels)) }
            for (p in whole.faces.filter { !it.classic }.flatMap { it.pieces }) if (p.kind == Kinds.PICTURE && (p.dial("of") ?: "art") in setOf("art", "box")) {
                (if (p.dial("of") == "box") info.box ?: info.hero else info.hero ?: info.box)?.let { add(Triple(it, m.widthPixels * p.w / 6, m.heightPixels * p.h / 5)) }
            }
        }.distinctBy { it.first }
    }
    LaunchedEffect(ahead, dark, resumed) {
        if (ahead.isEmpty() || dark || !resumed) return@LaunchedEffect
        val loader = coil.Coil.imageLoader(activity)
        val keys = ArrayList<coil.memory.MemoryCache.Key>()
        try {
            for ((path, w, h) in ahead) {
                val r = loader.execute(coil.request.ImageRequest.Builder(activity).data(File(path)).size(w, h).scale(coil.size.Scale.FILL).build())
                (r as? coil.request.SuccessResult)?.memoryCacheKey?.let(keys::add)
            }
            kotlinx.coroutines.awaitCancellation()
        } finally { for (k in keys) loader.memoryCache?.remove(k) }
    }
    val dimLevel = animateFloatAsState(
        when (show) { ScreenOff.Show.Bright -> 1f; ScreenOff.Show.Dim -> 0.3f; ScreenOff.Show.Dark -> 0f },
        tween(if (show == ScreenOff.Show.Bright) 300 else DIM_FADE_MS), label = "companion-dim",
    )
    // Once the fade to black is over, the faces leave the composition: no clocks, no pictures, nothing drawn.
    // Tandem Monitor's own window covers the whole panel (monitor/MonitorService.kt): nothing is drawn under it either.
    // The setup's own moves for going dark and waking (bottom/Moves.kt); with the classic ones nothing here changes.
    val ownMotion = remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key).motion }
    val animates = remember(resumed) { androidAnimates(activity) }
    val offMove = remember(ownMotion, animates, motion) { ownMotion.moves["off"]?.let { moveToDraw(it, animates, !motion) } }
    val wakeMove = remember(ownMotion, animates, motion) { ownMotion.moves["wake"]?.let { moveToDraw(it, animates, !motion) } }
    val offT = remember { Animatable(0f) }
    val wakeT = remember { Animatable(1f) }
    var wasDark by remember { mutableStateOf(dark) }
    LaunchedEffect(dark) {
        if (dark) {
            wasDark = true
            // Waking starts from nothing: set now, so the page is never seen whole for a frame before its move.
            if (wakeMove != null) wakeT.snapTo(0f)
            if (offMove != null) { if (ownMotion.soundInGame) moveSound(offMove); offT.snapTo(0f); offT.animateTo(1f, tween(io.github.zahakj.tandem.bottom.Moves.ms(offMove), easing = LinearEasing)) }
        } else {
            offT.snapTo(0f)
            if (wasDark && wakeMove != null) {
                if (ownMotion.soundInGame) moveSound(wakeMove)
                wakeT.snapTo(0f)
                if (wakeMove.pieces != "together") WakeArrival.now = MoveArrival(wakeMove) { io.github.zahakj.tandem.bottom.Moves.arrived(wakeMove, wakeT.value) }
                try { wakeT.animateTo(1f, tween(io.github.zahakj.tandem.bottom.Moves.ms(wakeMove), easing = LinearEasing)) } finally { WakeArrival.now = null }
            }
            wasDark = false
        }
    }
    val black = (dark && dimLevel.value <= 0.002f) || (!held && io.github.zahakj.tandem.monitor.MonitorLink.shown)
    val face = activity.face.value
    // The frame rate, when the player turned it on: a tag in this screen's own chrome (FpsTag), sampled only while it
    // shows; and Pip's mood on the companion (the Monitor's held face) while Pip is bright there.
    // The game's own page has no Pip: nothing on it moves by itself, so nothing is read or drawn for one.
    val playPage = face == GameCompanion.TANDEM && remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key) }.face(activity.bottomPage.intValue).fits
    val pipShows = face == GameCompanion.TANDEM && !playPage && !busy && resumed && !black && show == ScreenOff.Show.Bright
    val readings = rememberCompanionReadings(
        info.pkg, fps = io.github.zahakj.tandem.monitor.MonitorLink.settings.fpsPill && resumed && !black && !busy, mood = pipShows,
    )
    val fps = readings.readout
    val openMonitor = { activity.setMode(GameCompanion.MONITOR) }
    // The motion clock: steady while bright, whatever the input (held up with the controller too: Pip lives there); it
    // eases to rest with the dim and stops at once in the background, under a page being read, or when motion is off
    // (reduce motion, animations Off, battery saver). Nor does it run with nothing on the screen to move: under Tandem
    // Monitor's own window, or on a game's art that stands still (ArtFace).
    var artMoves by remember(info.key) { mutableStateOf(true) }
    val moves = !black && !playPage && (face == GameCompanion.TANDEM || artMoves)
    val steady = rememberSteadyClock(on = resumed && show == ScreenOff.Show.Bright && motion && !busy && moves, ease = resumed && motion, easeOutMs = DIM_FADE_MS)
    val shift = rememberBurnInShift(dim && resumed)
    val tint = Palette.forName(info.systemId)
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val onlyWakes = ScreenOff.touchOnlyWakes(show)
                    wake()
                    if (onlyWakes) {
                        // Dimmed or dark: this touch only wakes the screen; it never presses a button by accident.
                        down.consume()
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                    }
                }
            },
    ) {
        if (!black) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = (if (face != GameCompanion.ART) enter.value else 1f) * dimLevel.value
                    translationX = shift.value.x
                    translationY = shift.value.y
                }
                    .then(if (dark && offMove != null) Modifier.moveLeaves(offMove, false) { offT.value } else if (!dark && wakeMove != null && wakeT.value < 1f) Modifier.moveArrives(wakeMove, false, null) { wakeT.value } else Modifier)
                    .background(Palette.Night)
                    .background(Brush.radialGradient(listOf(tint.copy(alpha = 0.22f), Color.Transparent), radius = 900f)),
            ) {
                val which = when {
                    picker -> 7
                    monitor -> 6
                    music -> 8
                    achievements -> 5
                    notes -> 2
                    manual -> 3
                    deck -> 4
                    face == GameCompanion.TANDEM -> 1
                    else -> 0
                }
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    Box(Modifier.fillMaxSize()) {
                val artSeen = remember(info.key) { mutableStateOf(false) }
                // A setup of pieces: its companion page and the Game face each cover the whole screen.
                val pieces = !remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key) }.faces.all { it.classic }
                val views: @Composable (Int) -> Unit = { w ->
                    when (w) {
                        8 -> CompanionMusicPanel()
                        7 -> CompanionAppPicker(activity)
                        6 -> CompanionMonitorFace(info, activity, resumed)
                        5 -> CompanionAchievementsPanel(info)
                        4 -> DeckPanel(info, activity)
                        3 -> CompanionManualPanel(info)
                        2 -> CompanionNotesPanel(info, activity)
                        1 -> CompanionFace(info, activity, dim, resumed, motion, steady, wake, if (playPage) fps else readings.tile ?: fps, openMonitor, readings.face ?: readings.held ?: restingFace(info))
                        // Beside a page of squares the Game face is one swipe away from it, with the same dots.
                        else -> {
                            val whole = remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key) }
                            if (whole.faces.all { it.classic }) ArtFace(info, activity, dim, resumed, motion, uncovered, steady, fps, openMonitor, again = activity.backFor == info.key) { artMoves = it }
                            else Box(Modifier.fillMaxSize().pageSwipe { d -> if (d > 0) { activity.bottomPage.intValue = 0; activity.showCompanion() } }) {
                                // Beside pages the art makes its entrance once; coming back to it, it is there whole.
                                androidx.compose.runtime.DisposableEffect(info.key) { onDispose { artSeen.value = true } }
                                ArtFace(info, activity, dim, resumed, motion, uncovered, steady, fps, openMonitor, again = artSeen.value || activity.backFor == info.key) { artMoves = it }
                                if (!dim) StopDots(BottomLook.of(whole), whole.faces.size + 1, 0, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp))
                            }
                        }
                    }
                }
                // A setup with a move of its own between the game and the companion, or for the Monitor (bottom/Moves.kt):
                // the two views are moved as drawn layers. Any other setup changes as it always has.
                val moving = ownMotion.moves.keys.any { it == "game" || it == "monitor" }
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                if (moving) MoveHost(
                    which, spec = { from, to ->
                        val moment = if (from == 6 || to == 6) "monitor" else if ((from == 0 && to == 1) || (from == 1 && to == 0)) "game" else null
                        moveToDraw(moment?.let(ownMotion::moveFor) ?: BottomIds.MOVE_CLASSIC, animates, !motion)
                    },
                    back = { from, to -> (to < from) != rtl }, onStart = { if (ownMotion.soundInGame) moveSound(it) },
                    covers = { to -> to == 0 || (to == 1 && BottomStore.whole(info.systemId, info.key).face(activity.bottomPage.intValue).let { !it.classic && !it.fits }) },
                ) { w -> Staged { views(w) } }
                // A view changing (the companion ⇄ the Monitor, a page): a short fade with a slight settle.
                else androidx.compose.animation.AnimatedContent(
                    which, label = "companion-mode",
                    transitionSpec = {
                        // Between the Game face and a page of pieces: the new one comes over the old one, which stays whole
                        // until it is covered. The screen never dips towards the dark between them.
                        if (pieces && targetState <= 1 && initialState <= 1) androidx.compose.animation.fadeIn(tween(if (motion) 200 else 90)) togetherWith androidx.compose.animation.fadeOut(tween(1, delayMillis = if (motion) 200 else 90))
                        else if (motion) (androidx.compose.animation.fadeIn(tween(130, delayMillis = 90)) + androidx.compose.animation.scaleIn(tween(130, delayMillis = 90), initialScale = 0.985f)) togetherWith
                            androidx.compose.animation.fadeOut(tween(90))
                        else androidx.compose.animation.fadeIn(tween(90, delayMillis = 70)) togetherWith androidx.compose.animation.fadeOut(tween(70))
                    },
                ) { w -> Staged { views(w) } }
                    }
                    // Game ⇄ Companion, on both of their faces (never over the Monitor, notes, the manual or the Deck: they have
                    // their own way back). Hidden while dimmed, like every button on the art.
                    // One switch, in the same place on the Game face and on every page; a page of squares gives it its
                    // look's colours and keeps its own Close game beside it.
                    val wholeNow = remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key) }
                    val squares = which == 1 && wholeNow.face(activity.bottomPage.intValue).let { !it.classic && !it.fits }
                    if ((which <= 1 || which == 6) && !dim) {
                        // A page that has nothing on it to close the game with gets a small Close game from its frame, in
                        // the tabs' own line. The built-in pages are as they have always been: the companion closes from
                        // its title, the Monitor is one step inside it.
                        val framed = if (which == 0) null else remember(info.systemId, info.key, which, BottomStore.revision) {
                            BottomStore.whole(info.systemId, info.key)
                                .page(if (which == 6) BottomIds.PAGE_MONITOR else BottomIds.PAGE_COMPANION)
                        }
                        val frameClose = !squares && !(which == 1 && playPage) && framed != null && !framed.classic && framed.pieces.none(Kinds::closesGame)
                        PlayTabs(
                            activity, companion = which != 0, Modifier.align(Alignment.TopStart), monitor = which == 6, close = frameClose,
                            tabs = if (!wholeNow.faces.all { it.classic } && !(wholeNow.faces.size == 1 && wholeNow.faces[0].fits) && which <= 1) faceTabs(wholeNow.faces, activity.bottomPage.intValue.coerceIn(0, wholeNow.faces.size - 1)) else null,
                            look = if (squares) remember(wholeNow, Themes.live) { BottomLook.of(wholeNow) } else null, bare = squares || (which == 1 && playPage),
                            ink = if (which == 1 && playPage) PageColours.now else null,
                        )
                    }
                }
            }
        }
        // A controller offering itself, or a note about the one in use (PadLink.kt); above the dim, so it is seen.
        PadLinkCard(Modifier.align(Alignment.BottomCenter))
    }
}

/** How often the dimmed picture drifts to its next spot, and how long one drift takes. */
private const val BURN_IN_EVERY_MS = 40_000L
private const val BURN_IN_DRIFT_MS = 6_000f

/** The dimmed picture's spots, in pixels: a slow loop around where it belongs, never more than 2 px away. */
private val BurnInPath = listOf(
    Offset(0f, 0f), Offset(1f, 0f), Offset(2f, 1f), Offset(1f, 2f), Offset(0f, 1f),
    Offset(-1f, 0f), Offset(-2f, -1f), Offset(-1f, -2f), Offset(0f, -1f),
)

/**
 * Burn-in care for a dimmed screen ([on]): the whole picture drifts by a pixel or two every [BURN_IN_EVERY_MS], too
 * little and too slowly to notice. Off, it sits still where it belongs. Read it in a graphics layer, in pixels.
 */
@Composable
fun rememberBurnInShift(on: Boolean): State<Offset> {
    val shift = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(on) {
        if (!on) {
            shift.value = Offset.Zero
            return@LaunchedEffect
        }
        var step = 0
        while (true) {
            delay(BURN_IN_EVERY_MS)
            step = (step + 1) % BurnInPath.size
            driftTo(shift, BurnInPath[step])
        }
    }
    return shift
}

/** Eases [shift] to [to] over [BURN_IN_DRIFT_MS] at about 10 fps (the main thread sleeps in between). */
private suspend fun driftTo(shift: androidx.compose.runtime.MutableState<Offset>, to: Offset) {
    val from = shift.value
    val start = SystemClock.uptimeMillis()
    while (true) {
        delay(100)
        val p = ((SystemClock.uptimeMillis() - start) / BURN_IN_DRIFT_MS).coerceAtMost(1f)
        val e = FastOutSlowInEasing.transform(p)
        shift.value = Offset(from.x + (to.x - from.x) * e, from.y + (to.y - from.y) * e)
        if (p >= 1f) return
    }
}

/** Now, ticking once a second while bright and every 30 seconds while dimmed; still while the screen is off. */
@Composable
private fun rememberTick(dim: Boolean): State<Long> {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    return produceState(WallClock.now(), dim, owner) {
        owner.everyWhileShown({ if (dim) 30_000L else 1_000L - WallClock.now() % 1_000L }, now = true) { value = WallClock.now() }
    }
}

/** "0:12:34" while bright; "12 min" while dimmed, when it only changes once a minute. */
internal fun sessionText(ms: Long, seconds: Boolean): String {
    val s = (ms / 1000).coerceAtLeast(0)
    if (!seconds) return formatPlayLong(s).let { if (s < 60) Tx.s(R.string.screens_comp_just_started) else it }
    // Latin figures, kept left to right, as every other figure on the companion (an Arabic line would turn them round).
    return ltr("%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, (s / 60) % 60, s % 60))
}

/** "Playing 21 min". In the first minute "Just started" by itself: in no language does that go into the sentence. */
internal fun playingText(ms: Long, seconds: Boolean): String = playingWords(sessionText(ms, seconds))

/** The same for a [session] already in words ([sessionText]). */
internal fun playingWords(session: String): String =
    if (session == Tx.s(R.string.screens_comp_just_started)) session.replaceFirstChar { it.titlecase(java.util.Locale.ROOT) } else Tx.s(R.string.screens_comp_playing, session)

internal fun totalSeconds(info: CompanionInfo, now: Long): Long =
    (Store.meta[info.key]?.playSeconds ?: 0L) + ((now - info.start) / 1000).coerceAtLeast(0)

// ---- Game art ----

/*
 * The same title card as Spotlight's (Spotlight.kt), for every game whatever art it has: the best picture for this
 * screen ([ArtPick]: key art, else a title screen or gameplay shot, else the box) covering the whole screen, cropped
 * on its busy part and fading into the system's deepened colour towards the lower left; there the animated logo (or
 * the title) and the pills and play time, always the same lines.
 *
 * The entrance, once the screen is uncovered and the picture is in: the art fades up while it settles from a slight
 * zoom, the logo pops in with its shine, then the pills follow. After that, on the [SteadyClock], the art keeps panning
 * and zooming slowly, the logo sways and bobs gently and its shine passes now and then. The pan and the zoom are waves
 * of different lengths, so they never all turn at once and the picture never seems to stop; while dimmed the clock
 * stands still, so a dimmed screen costs nothing.
 */

@Composable
private fun ArtFace(
    info: CompanionInfo, activity: CompanionActivity, dim: Boolean, resumed: Boolean, motion: Boolean, uncovered: Boolean,
    steady: SteadyClock, fps: io.github.zahakj.tandem.monitor.Readout? = null, openMonitor: () -> Unit = {},
    /** Come back to (from a page beside it): the art is there whole at once, and only the logo makes its entrance. */
    again: Boolean = false,
    onMoves: (Boolean) -> Unit = {},
) = androidx.compose.runtime.CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Bottom) {
    val seed = info.key.hashCode() and 0x7fffffff
    val turn = (seed % 1000) / 1000f
    val dirX = if (seed % 2 == 0) 1f else -1f
    val dirY = if ((seed / 2) % 2 == 0) 1f else -1f
    val game = remember(info.key) { Libraries.byKey(info.key) }
    // The game's pictures from the library; the ones in the intent if the library isn't loaded in this process yet.
    // Looked up again when its details change: a picture chosen for this screen while it is up shows at once.
    val cands = remember(info.key, Store.meta, Libraries.all) {
        game?.let { g -> Libraries.of(g)?.screenBackdrops(g, bottom = true) }?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(info.hero?.let { Backdrop(File(it), Backdrop.Kind.Key) }, info.box?.let { Backdrop(File(it), Backdrop.Kind.Box) })
    }
    val tint = Palette.forName(info.systemId)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth
        val hPx = constraints.maxHeight
        val wide = maxWidth > maxHeight * 1.3f
        val logoW = minOf(maxWidth * 0.7f, 380.dp)
        // Strict: the sharpest fit for this screen, and a picture too small to cover it shown whole (ContainedArt).
        val choice = rememberArtChoice(cands, wPx, hPx, strict = true)
        var artReady by remember(info.key) { mutableStateOf(cands.isEmpty()) }
        var logoIn by remember(info.key) { mutableStateOf(!motion) }
        val intro = remember(info.key) { Animatable(if (motion && !again) 0f else 1f) }
        LaunchedEffect(info.key, uncovered) {
            if (!uncovered) return@LaunchedEffect
            // The pictures are local files and load at once; a slow one doesn't hold the entrance for long.
            withTimeoutOrNull(700) { snapshotFlow { artReady }.first { it } }
            launch { delay(if (again) 160 else 380); logoIn = true }
            intro.animateTo(1f, tween(1700, easing = LinearEasing))
        }
        // What the art fades into: the system's colour, deepened.
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.lerp(tint, Palette.Night, 0.84f)))
        val frame = rememberArtFrame(choice?.file, io.github.zahakj.tandem.data.ArtScreen.Bottom)
        // Whether anything here reads the clock: the title sways, or the picture covers the screen and pans.
        val pans = choice != null && !(frame != null && frame.zoom < 1f) && !(frame == null && choice.soft(wPx, hPx))
        val moves = pans || Flair.floating
        androidx.compose.runtime.SideEffect { onMoves(moves) }
        val rtl = isRtl
        val aspect = wPx.toFloat() / hPx.coerceAtLeast(1)
        val ground = androidx.compose.ui.graphics.lerp(tint, Palette.Night, 0.84f)
        // Measured once like every backdrop; on art too bright for the words below its own fade goes deeper there.
        val shade = rememberWordShade(info.key, CardFade(ground, wide, aspect, rtl))
        androidx.compose.runtime.SideEffect { if (artReady) shade.shown = true }
        val artIn = { stage(intro.value, 0f, 0.45f) }
        androidx.compose.runtime.CompositionLocalProvider(LocalWordShade provides shade) {
        if (choice != null && frame != null && frame.zoom < 1f) {
            Box(Modifier.fillMaxSize().introFade(wide, shade, artIn).graphicsLayer { alpha = stage(intro.value, 0f, 0.45f) }) {
                FramedWhole(choice.file, frame, tint, wPx, hPx, Modifier.fillMaxSize().then(rememberArtReport(choice.file, remember(frame) { FrameAlign(frame) })), onShown = { artReady = true }, onError = { artReady = true })
            }
        } else if (choice != null && frame == null && choice.soft(wPx, hPx)) {
            // Whole and still (the pan and zoom would blow it up again), fading in like any other.
            Box(Modifier.fillMaxSize().introFade(wide, shade, artIn).graphicsLayer { alpha = stage(intro.value, 0f, 0.45f) }) {
                ContainedArt(choice, wPx, hPx, tint, moving = false, place = Alignment.TopCenter, onShown = { artReady = true })
            }
        } else if (choice != null) {
            AsyncImage(
                if (frame != null) rememberFramedRequest(choice.file, wPx, hPx, frame) else rememberSizedRequest(choice.file, maxOf(wPx, hPx)), null,
                Modifier.fillMaxSize().introFade(wide, shade, artIn).then(rememberArtReport(choice.file, remember(frame, choice.align) { frame?.let { FrameAlign(it) } ?: choice.align })).graphicsLayer {
                    alpha = stage(intro.value, 0f, 0.45f)
                    // Settles from a slight zoom as it fades in, then the slow pan and zoom. The pan never goes further
                    // than the zoom leaves room for, so no edge ever shows.
                    val s = (1.08f + 0.04f * steady.wave(61_000, turn)) * (1f + 0.06f * (1f - stage(intro.value, 0f, 0.75f)))
                    scaleX = s; scaleY = s
                    val room = (s - 1f) / 2f * 0.8f
                    translationX = room * size.width * steady.wave(50_000, turn + 0.3f) * dirX
                    translationY = room * size.height * steady.wave(37_000, turn + 0.6f) * dirY * 0.5f
                },
                alignment = frame?.let { FrameAlign(it) } ?: choice.align, contentScale = frame?.let { FrameScale(it) } ?: ContentScale.Crop,
                onSuccess = { artReady = true }, onError = { artReady = true },
            )
        } else if (cands.isNotEmpty()) {
            LaunchedEffect(Unit) { delay(500); artReady = true }
        }
        }
        // Where the words rest: the lines at the foot, and the name over them where it is in letters.
        val lettered = game == null || !hasLogo(game)
        var nameSize by remember(info.key) { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        var lineSize by remember(info.key) { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        var blockHeight by remember(info.key) { mutableStateOf(0) }
        val dens = androidx.compose.ui.platform.LocalDensity.current
        LaunchedEffect(shade, lettered, wPx, hPx, rtl, dens) {
            snapshotFlow { if (lettered && nameSize.width > 0) androidx.compose.ui.unit.IntSize(maxOf(nameSize.width, lineSize.width), blockHeight) else lineSize }.collect { size ->
                if (size.width > 0) shade.rest(with(dens) { restingAt(size, androidx.compose.ui.unit.IntSize(wPx, hPx), 24.dp.toPx(), 20.dp.toPx(), rtl) })
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalArtScrimmed provides true, LocalArtGround provides remember(shade) { { shade.ground } }) { Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp).onSizeChanged { blockHeight = it.height },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.heightIn(min = 60.dp).onSizeChanged { nameSize = it }, contentAlignment = Alignment.BottomStart) {
                if (logoIn && game != null) {
                    AnimatedLogo(game, maxWidth = logoW, maxHeight = 110.dp, entranceDelayMs = 0, steady = steady)
                } else if (logoIn) {
                    Text(
                        info.title, style = MaterialTheme.typography.displaySmall.artText(), color = Color.White,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.logoLife(info.key, 0, steady = steady, letters = true),
                    )
                }
            }
            Column(
                Modifier.padding(top = 6.dp).graphicsLayer {
                    val s = stage(intro.value, 0.5f, 1f)
                    // Whole: a layer of its own would cut the words' shadow off at its edges.
                    fadeWhole(s)
                    translationY = (1f - s) * 10f * density
                },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val now by rememberTick(dim)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (info.system.isNotEmpty()) Pill(info.system, Contrast.readable(androidx.compose.ui.graphics.lerp(tint, Color.White, 0.35f), Palette.Chip, Palette.OnChip, Contrast.LARGE), Modifier.darkChip())
                    Pill(playingText(now - info.start + info.earlier, seconds = !dim), Palette.Mint, Modifier.darkChip())
                    fps?.let { FpsTag(it, Modifier.darkChip(), onTap = openMonitor) }
                }
                // Always a line here, so every game's screen has the same shape.
                val total = totalSeconds(info, now)
                Column(Modifier.onSizeChanged { lineSize = it }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (total >= 60) Tx.s(R.string.screens_comp_in_total, formatPlayLong(total)) else Tx.s(R.string.screens_comp_first_time),
                    style = MaterialTheme.typography.labelLarge.artText(), color = artWhite(0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                // The AYN modes this game plays with (Performance.kt), when a profile set any.
                PerformancePlan.label(Performance.active)?.let {
                    Text(it, style = MaterialTheme.typography.labelLarge.artText(), color = artWhite(0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                }
            }
        } }
    }
}

/** The Deck (DeckPanel.kt), for PC games and streams: a keyboard and trackpad for the game. */
@Composable
private fun DeckChip(info: CompanionInfo, activity: CompanionActivity) {
    if (!DeckGames.suits(info.systemId, info.pkg)) return
    SmallChip(Tx.s(R.string.controls_deck), Palette.Sky) { activity.setMode(GameCompanion.DECK) }
}

/** [t]'s progress through the part of the entrance from [from] to [to], eased. */
private fun stage(t: Float, from: Float, to: Float): Float = FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

@Composable
private fun SmallChip(text: String, color: Color, onTap: () -> Unit) {
    Box(Modifier.darkChip().clickable(onClick = onTap).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    }
}

/** Records a clip of the game; while one records, it counts down and a tap stops it. */
@Composable
private fun GameScreenChip(activity: CompanionActivity, modifier: Modifier = Modifier) {
    // The game's own second screen (GameScreens.kt): offered while it is ready and not already up.
    if (!GameScreens.available || GameScreens.shown) return
    Box(modifier) { SmallChip(Tx.s(R.string.screens_comp_game_screen), Palette.Mint) { GameScreens.show(activity) } }
}

/** The game's manual (Manuals.kt), read here on the bottom screen; offered only when the game has one. */
@Composable
private fun ManualChip(info: CompanionInfo, modifier: Modifier = Modifier) {
    val has = remember(info.key, info.manual) { info.manual != null || io.github.zahakj.tandem.Manuals.forKey(info.key) != null }
    if (!has) return
    Box(modifier) { SmallChip(Tx.s(R.string.screens_comp_manual), Palette.Butter) { CompanionManual.show(info.key) } }
}

@Composable
private fun ClipChip(activity: CompanionActivity) {
    val ends = GameClip.endsAt
    val left by produceState(0L, ends) {
        while (ends != 0L) {
            value = ((ends - android.os.SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
            delay(250)
        }
        value = 0
    }
    if (ends == 0L) SmallChip(Tx.s(R.string.screens_comp_clip), Palette.Peach) { activity.clip() }
    else SmallChip(Tx.s(R.string.screens_comp_stop_clip, left.toInt()), Palette.Peach) { activity.clip() }
}

// ---- Tandem companion ----

/** Session milestones Pip cheers for, in minutes, with what it says. */
private fun milestoneLine(minutes: Long): String? = when {
    minutes >= 240 -> (minutes / 60).toInt().let { Tx.p(R.plurals.screens_comp_legendary, it) }
    minutes >= 120 -> (minutes / 60).toInt().let { Tx.p(R.plurals.screens_comp_stretch, it) }
    minutes >= 60 -> Tx.s(R.string.screens_comp_hour)
    minutes >= 30 -> Tx.s(R.string.screens_comp_half_hour)
    else -> null
}

private fun milestoneOf(minutes: Long): Int = when {
    minutes >= 60 -> (minutes / 60).toInt() + 1
    minutes >= 30 -> 1
    else -> 0
}

/** Room the play tabs (PlayTabs) take at the top of the faces they float over. */
private val TabsRoom = 56.dp

/*
 * The companion's grid: one column count ([CompanionNav.TOOLS_PER_ROW]) for the tools and the app row, every tile the
 * same width (the row's width shared out), the same height and the same insides, so both rows line up edge to edge
 * under the header. Spacing from LAYOUTS.md's steps: 10 between tiles and inside them, 14 between blocks and at the
 * screen's edges.
 */
private val TileH = 82.dp
/** The foot's height: the quick buttons, or a capture's notice in their place. */
private val SlotH = 56.dp
private val TileGap = 10.dp
private val Edge = 14.dp

/** The companion's highlight (with the controller): a soft fill and a thin ring in the accent, as the Monitor's. */
internal fun Modifier.companionLit(on: Boolean, shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (on) border(2.5.dp, Palette.Accent, shape).background(Palette.Text.copy(alpha = 0.10f), shape) else this

/**
 * Tandem's companion: the game's own header (Pip playing along, its name, how long, and Close game), the Monitor one
 * press away, the tools for the game (captures, notes, the manual and achievements, the Deck, the game's own screen),
 * the app row (the few apps the player chose, CompanionShelf.kt, then All apps; they open here, on the bottom screen),
 * and brightness, volume and Wi-Fi at the foot. With the controller (held up by the middle button) a highlight moves
 * over it all (CompanionNav.kt): A presses, Y is the highlighted thing's options (Close game on the header, Choose apps
 * on the app row).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CompanionFace(
    info: CompanionInfo, activity: CompanionActivity, dim: Boolean, resumed: Boolean, motion: Boolean, steady: SteadyClock,
    wake: () -> Unit, fps: io.github.zahakj.tandem.monitor.Readout? = null, openMonitor: () -> Unit = {},
    mood: io.github.zahakj.tandem.monitor.PipFace? = null,
) {
    val play = remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key) }.face(activity.bottomPage.intValue).quiet
    // The game's own page counts no seconds; only a clip being recorded does.
    val now by rememberTick(dim || (play && io.github.zahakj.tandem.GameClip.endsAt == 0L))
    val minutes = (now - info.start + info.earlier) / 60_000
    // Pip lives on the steady clock (a bob, a breath, a blink now and then) and cheers (with a hop and sparkles) at
    // each milestone, waking the screen for it.
    val cheer = remember { Animatable(0f) }
    val milestone = milestoneOf(minutes)
    val firstMilestone = remember(info.key) { milestone }
    LaunchedEffect(milestone) {
        if (milestone == firstMilestone || milestone == 0 || play) return@LaunchedEffect
        wake()
        if (!motion) return@LaunchedEffect
        cheer.snapTo(0f); cheer.animateTo(1f, tween(2600, easing = LinearEasing)); cheer.snapTo(0f)
    }
    val scope = rememberCoroutineScope()
    val nav = activity.nav
    val keys = activity.panel.keys
    // The app row as last read (kept by the activity), so coming back from a picker the rows never flicker without it
    // and the highlight stays on its app.
    val shelf by produceState(activity.shelf, HomeStore.settings.companionApps) {
        value = withContext(Dispatchers.IO) { runCatching { CompanionShelf.apps(activity) }.getOrDefault(emptyList()) }.also { activity.shelf = it }
    }
    val apps = shelf.orEmpty()
    val manual = remember(info.key, info.manual) { info.manual != null || io.github.zahakj.tandem.Manuals.forKey(info.key) != null }
    val achievements = remember(info.key, io.github.zahakj.tandem.RetroAchievements.enabled) { CompanionAchievements.offered(info) }
    val shellReady by produceState(activity.closeable, info.pkg) { value = info.pkg != null && withContext(Dispatchers.IO) { RunningGames.canClose() }.also { activity.closeable = it } }
    val canClose = shellReady || (activity.closeDemo && info.pkg != null)
    // No game: the Monitor alone in the first row (nothing to capture or take notes for).
    val tools = if (info.noGame) emptyList() else buildList {
        add(CompanionTool.Screenshot); add(CompanionTool.Clip); add(CompanionTool.Notes)
        if (manual) add(CompanionTool.Manual)
        if (achievements) add(CompanionTool.Achievements)
        if (DeckGames.suits(info.systemId, info.pkg)) add(CompanionTool.Deck)
        if (GameScreens.available && !GameScreens.shown) add(CompanionTool.GameScreen)
    }
    val levels = activity.levels
    LaunchedEffect(Unit) { levels.read(activity) }
    // The page this face is: its pieces, top to bottom (bottom/Bottom.kt). Untouched, it is the built-in companion.
    val whole = remember(info.systemId, info.key, BottomStore.revision) { BottomStore.whole(info.systemId, info.key) }
    val page = whole.face(activity.bottomPage.intValue)
    // A page of squares may hold the device's switches (the Monitor's chips): read once, as the Monitor does.
    val chips = if (page.classic) 0 else activity.hub.chips().size
    if (!page.classic) LaunchedEffect(Unit) { activity.hub.refresh() }
    // The game's page with no game running: the last game to go on with, and the ones before it.
    val lately = if (page.fits && info.noGame) remember(io.github.zahakj.tandem.Libraries.all, Store.meta) {
        io.github.zahakj.tandem.Collections.continuePlaying().filter { !io.github.zahakj.tandem.Privacy.isHidden(it) }.take(CompanionNav.IDLE_GAMES + 1)
    } else emptyList()
    // Nothing played yet: the newest in the library, to begin with.
    val fresh = if (page.fits && info.noGame && lately.isEmpty()) remember(io.github.zahakj.tandem.Libraries.all, NewWrap.waits) {
        NewWrap.told(io.github.zahakj.tandem.Collections.recentlyAdded()).filter { !it.platform.isApps && !io.github.zahakj.tandem.Privacy.isHidden(it) }.take(CompanionNav.IDLE_GAMES)
    } else emptyList()
    val shelfGames = lately.drop(1).ifEmpty { fresh }
    // The game's own level beside the music: what is so, as the companion comes and with each game.
    LaunchedEffect(info.key, info.pkg) { io.github.zahakj.tandem.music.GameMix.look(activity) }
    val music = if (page.fits && CompanionNav.sings(page)) CompanionNav.musicLine(io.github.zahakj.tandem.music.Album.on, MusicControl.last != null) else emptyList()
    // A page without boxes: all there is to do, and of that what its pieces hold. Nothing closes the game from any page of the setup: its header does.
    val todo = if (info.noGame) CompanionNav.idle(lately.isNotEmpty(), false, apps, shelfGames.map { it.key }, music) else CompanionNav.list(canClose, tools, apps, music)
    val headClose = canClose && !info.noGame && page.fits && whole.faces.none { f -> f.pieces.any(Kinds::closesGame) }
    val screens = activity.hub.device.screens?.takeIf { page.fits }?.let(activity.hub::screensName)
    val rows = if (page.fits) CompanionNav.open(page, todo, canClose, tools, apps, chips, screens != null, headClose).let { all ->
        // As a line it isn't drawn then; in a box it says how bright it is and opens the sliders, as on every page of squares.
        if (levels.noBright && page.pieces.none { it.dial("set") == "levels" && !io.github.zahakj.tandem.bottom.OpenStyle.has(it) }) all.map { r -> r.filter { it != CompanionItem.Level(0) } }.filter { it.isNotEmpty() } else all
    } else CompanionNav.rows(page, canClose, tools, apps, chips)
    // Only once the app row is known: rows without it would move the highlight off an app.
    androidx.compose.runtime.SideEffect { if (shelf != null) nav.show(rows, list = page.fits, page = page.id) }
    // What A (or a tap) does on each item; Y on the header and the app row.
    fun press(i: CompanionItem) {
        activity.panel.touched()
        when (i) {
            CompanionItem.CloseGame -> {
                val pkg = info.pkg ?: return
                if (!activity.closeAsk.press(pkg)) { Sounds.move(); return }
                scope.launch {
                    withContext(Dispatchers.IO) { RunningGames.close(activity, pkg) }
                    GameCompanion.backToTandem(activity)
                }
            }
            // With a Monitor among the setup's own pages the way there is a step to that page.
            CompanionItem.Monitor -> whole.faces.indexOfFirst { it.fits && it.id != page.id && CompanionNav.measures(it) }.let { if (it >= 0) { Sounds.move(); activity.bottomPage.intValue = it } else openMonitor() }
            CompanionItem.Controls -> activity.showControls(volume = false)
            CompanionItem.Screens -> activity.hub.tap(io.github.zahakj.tandem.monitor.HubItem.CycleScreens)
            is CompanionItem.Tool -> when (i.tool) {
                CompanionTool.Screenshot -> activity.screenshot()
                CompanionTool.Clip -> activity.clip()
                CompanionTool.Notes -> CompanionNotes.show(info.key)
                CompanionTool.Manual -> CompanionManual.show(info.key)
                CompanionTool.Achievements -> CompanionAchievements.show(info.key)
                CompanionTool.Deck -> activity.setMode(GameCompanion.DECK)
                CompanionTool.GameScreen -> GameScreens.show(activity)
            }
            is CompanionItem.App -> activity.openOnBottom(i.pkg)
            CompanionItem.AllApps -> activity.picker.open(CompanionPicker.Mode.Open, pencil = page.fits)
            CompanionItem.EditApps -> activity.picker.open(CompanionPicker.Mode.Edit)
            // Brightness and volume, both screens' and with sliders: the Monitor's Controls, one step in.
            is CompanionItem.Level -> activity.showControls(volume = i.what == 1)
            is CompanionItem.Chip -> activity.hub.chips().getOrNull(i.n)?.let(activity.hub::tap)
            CompanionItem.Wifi -> scope.launch { levels.toggleWifi(activity) }
            CompanionItem.Continue -> lately.firstOrNull()?.let(activity::startGame)
            is CompanionItem.Music -> MusicControl.press(activity, i.what) { CompanionMusic.show(activity) }
            is CompanionItem.Game -> (lately + fresh).firstOrNull { it.key == i.key }?.let(activity::startGame)
        }
    }
    // The controller's A and Y (CompanionActivity.panelKey), with this composition's rows and state.
    // While one companion fades over the other both are here: the held-up one's count, and the one that goes takes only its own.
    val heldUp = LocalHeldUp.current
    val counts = heldUp || !activity.panel.up
    val mine = remember { arrayOfNulls<Any>(1) }
    androidx.compose.runtime.SideEffect {
        if (!counts) return@SideEffect
        val act = { i: CompanionItem, y: Boolean ->
            when {
                !y -> press(i)
                i == CompanionItem.CloseGame && canClose -> press(CompanionItem.CloseGame)
                i.onAppRow -> { Sounds.select(); activity.picker.open(CompanionPicker.Mode.Edit) }
                else -> Unit
            }
        }
        mine[0] = act
        activity.companionPress = act
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (activity.companionPress === mine[0]) activity.companionPress = null } }
    fun lit(i: CompanionItem) = keys && nav.at() == i
    fun tap(i: CompanionItem) { nav.put(i); press(i) }
    /** A page without boxes, in the art's colours: the page in view, or one kept ready beside it. */
    val openFace: @Composable (io.github.zahakj.tandem.bottom.Page, PieceEnv) -> Unit = { shown, env ->
        val front = shown.id == page.id
        // A page for each game: nothing of the last one's (its pictures, its achievements) is there for even a moment.
        val shownInfo = if (info.noGame) remember(lately.firstOrNull()?.key) { lately.firstOrNull()?.let(::pageInfoOf) } ?: info else info
        androidx.compose.runtime.key(shownInfo.key) {
            GamePageFace(
                shownInfo, resumed, still = !motion, todo, apps, armed = info.pkg != null && activity.closeAsk.armed == info.pkg, activity.clipStarting.value,
                levels, fps, at = if (keys && front) nav.at() else null, activity.notice.value, idle = info.noGame, recent = shelfGames,
                pressed = keys && activity.pressedOn.value == nav.at(),
                slide = { i, part -> nav.put(i); activity.panel.touched(); if (i is CompanionItem.Level) levels.slide(activity, i.what, part) },
                page = shown, whole = whole, front = front, env = env, close = headClose, tap = ::tap,
            )
        }
    }
    val onHeader = keys && nav.spot.row == 0
    val onApps = keys && nav.at()?.onAppRow == true
    val notice = activity.notice.value
    // The game's own header, one line of things: Pip, its name and time, and Close game at the end.
    val title: @Composable (Piece) -> Unit = { piece ->
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            PipCompanion(60.dp, steady, cheer = { cheer.value }, face = mood)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(info.title, style = MaterialTheme.typography.titleLarge.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val total = totalSeconds(info, now).takeIf { it >= 60 }?.let { Tx.s(R.string.screens_comp_in_total, formatPlayLong(it)) }
                val milestone = milestoneLine(minutes)
                if (info.noGame) Text(Tx.s(R.string.screens_comp_no_game), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                else Text(
                    listOfNotNull(info.system.takeIf { it.isNotEmpty() }, playingText(now - info.start + info.earlier, seconds = !dim), milestone ?: total).joinParts(),
                    style = MaterialTheme.typography.labelLarge, color = if (milestone != null) Palette.Butter else Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (canClose && Kinds.closesGame(piece)) {
                Spacer(Modifier.width(12.dp))
                CompanionCloseHint(armed = activity.closeAsk.armed == info.pkg, lit = lit(CompanionItem.CloseGame), yHint = onHeader) { tap(CompanionItem.CloseGame) }
            }
        }
    }
    // This game: the Monitor first, then the tools; every row filled edge to edge with equal tiles.
    val game: @Composable () -> Unit = {
        SectionLabel(if (info.noGame) Tx.s(R.string.screens_panel_monitor) else Tx.s(R.string.screens_comp_tools))
        for (line in CompanionNav.toolLines(tools)) {
            GridRow(line.map { item ->
                val cell: @Composable (Modifier) -> Unit = { m ->
                    if (item == CompanionItem.Monitor) MonitorTile(fps, lit(item), m) { tap(item) }
                    else {
                        val t = (item as CompanionItem.Tool).tool
                        val (label, color, glyph) = toolLook(t, activity.clipStarting.value)
                        Tile(label, color, glyph, lit = lit(item), saved = activity.flash.value?.takeIf { it.first == t } != null, modifier = m) { tap(item) }
                    }
                }
                cell
            })
            Spacer(Modifier.height(TileGap))
        }
    }
    // The app row: the few apps chosen, All apps, and Choose (Y on the row does the same).
    val appRow: @Composable () -> Unit = {
        SectionLabel(Tx.s(R.string.screens_comp_apps), hint = if (onApps) Tx.s(R.string.screens_comp_choose_apps) else null)
        GridRow(
            apps.map { pkg ->
                val item = CompanionItem.App(pkg)
                val cell: @Composable (Modifier) -> Unit = { m ->
                    val label by produceState(activity.labels[pkg] ?: "", pkg) {
                        value = withContext(Dispatchers.IO) { RunningGames.appLabel(activity, pkg) }.also { activity.labels[pkg] = it }
                    }
                    Tile(label, Palette.Text, app = pkg, lit = lit(item), modifier = m) { tap(item) }
                }
                cell
            } + listOf<@Composable (Modifier) -> Unit>(
                { m -> Tile(Tx.s(R.string.home_apps_title), Palette.Sky, Glyph.Grid, lit = lit(CompanionItem.AllApps), modifier = m) { tap(CompanionItem.AllApps) } },
                { m -> Tile(Tx.s(R.string.screens_comp_choose), Palette.Muted, Glyph.Pencil, lit = lit(CompanionItem.EditApps), quiet = true, modifier = m) { tap(CompanionItem.EditApps) } },
            ),
        )
    }
    // The foot: the quick buttons, or for a moment a capture's notice in their place (it never covers anything).
    val foot: @Composable (Boolean) -> Unit = { levelsShown ->
        Box(Modifier.fillMaxWidth().height(SlotH)) {
            androidx.compose.animation.AnimatedContent(
                notice, label = "companion-notice",
                transitionSpec = {
                    if (motion) (androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.slideInVertically(tween(260)) { it / 2 }) togetherWith
                        (androidx.compose.animation.fadeOut(tween(160)) + androidx.compose.animation.slideOutVertically(tween(200)) { -it / 3 })
                    else androidx.compose.animation.fadeIn(tween(150)) togetherWith androidx.compose.animation.fadeOut(tween(150))
                },
            ) { n ->
                if (n != null) io.github.zahakj.tandem.NoticeCard(n, Modifier.fillMaxSize())
                else if (levelsShown) QuickStrip(levels, ::lit, ::tap)
            }
        }
    }
    // A page of squares: every piece in its squares, in the setup's own look (BottomSquares.kt). The Monitor is read
    // only while a piece showing it is on the page and the screen is lit.
    if (!page.classic) {
        // One of the player's own that shows a reading of the device counts like Tandem's own.
        val sampled = remember(page, BottomStore.revision) {
            page.pieces.any { p -> Kinds.sampled(p.kind) || io.github.zahakj.tandem.bottom.OwnMake.idOf(p.kind)?.let { BottomStore.piece(it) }?.let(io.github.zahakj.tandem.bottom.OwnAbsent::sampled) == true }
        }
        val snap = rememberMonitor(info.pkg, resumed && !dim && sampled)
        val hold = remember { io.github.zahakj.tandem.monitor.ReadoutHold() }
        val readout = remember(snap) { hold.next(snap) }
        val look = remember(whole, Themes.live) { BottomLook.of(whole) }
        val hub = activity.hub
        val env = PieceEnv(
            info, activity, look, now, snap.takeIf { sampled }, readout.takeIf { sampled && snap.timed }, snap.face.takeIf { sampled && snap.timed } ?: mood, steady,
            tools, apps, canClose, levels, ::lit, ::tap, says = page.pieces.firstOrNull { it.kind == Kinds.GRAPH }?.id,
            armed = activity.closeAsk.armed == info.pkg, labels = activity.labels,
            chips = hub.chips().mapIndexedNotNull { i, item ->
                val word = when (item) {
                    io.github.zahakj.tandem.monitor.HubItem.Perf, io.github.zahakj.tandem.monitor.HubItem.Fan -> hub.choices(item).firstOrNull { it.first == hub.value(item) }?.second
                    else -> hub.value(item)?.let { Tx.s(R.string.monitor_hz, it) }
                } ?: return@mapIndexedNotNull null
                ChipLook(i, Tx.s(when (item) { io.github.zahakj.tandem.monitor.HubItem.Perf -> R.string.monitor_hub_perf; io.github.zahakj.tandem.monitor.HubItem.Fan -> R.string.monitor_hub_fan; else -> R.string.monitor_hub_refresh }), word,
                    when (item) { io.github.zahakj.tandem.monitor.HubItem.Perf -> Glyph.Bolt; io.github.zahakj.tandem.monitor.HubItem.Fan -> Glyph.Fan; else -> Glyph.Chart })
            },
            screens = screens,
        )
        // The strip: for a game that uses this screen itself, a setup of several pages, or a page nothing on which
        // closes the game.
        val faces = whole.faces
        // Sideways: the Game face before the first page, then the pages.
        val at = activity.bottomPage.intValue.coerceIn(0, faces.size - 1)
        val step = { d: Int -> if (at + d < 0) activity.showGame() else if (at + d < faces.size) activity.bottomPage.intValue = at + d }
        val drawn: @Composable (Int) -> Unit = { i ->
            val closes = whole.face(i).pieces.any(Kinds::closesGame)
            if (whole.face(i).fits) Box(Modifier.fillMaxSize().then(if (faces.size > 1) Modifier.pageSwipe(step) else Modifier)) { openFace(whole.face(i), env) } else
            // Every page leaves the switch its room; the switch itself is drawn once, over the pages and the Game face.
            SquaresPage(whole.face(i), whole.background, env, ground = false, stops = faces.size + 1, at = i + 1, step = step, strip = ({
                BottomStrip(look, emptyList(), 0, close = if (!closes && canClose) ({ CloseChip(env) }) else null, switch = false) {}
            }))
        }
        // The ground once, behind all the pages; over it the page in view, and the pages a swipe away kept ready out of
        // sight. Between pages: the setup's own move, both pages as drawn layers; with today's the page is simply there.
        val between = whole.motion.moves["pages"]
        val animates = remember { androidAnimates(activity) }
        // The next page lies where reading goes on: to the left in Arabic, so the move turns round with it.
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Box(Modifier.fillMaxSize()) {
            if (faces.any { !it.fits }) SquaresGround(whole.background, env)
            MoveHost(
                at, keep = listOf(at - 1, at + 1).filter { it in faces.indices && !whole.face(it).classic },
                spec = { from, to -> if (between == null || whole.face(from).classic || whole.face(to).classic) null else moveToDraw(between, animates, !motion) },
                back = { from, to -> (to < from) != rtl }, onStart = { if (whole.motion.soundInGame) moveSound(it) },
            ) { i -> drawn(i) }
        }
        return
    }
    // The page, its pieces from the top, each as tall as it has always been (the built-in page's own measure). The
    // levels sit at the foot whatever is above them; a capture's notice has that place even on a page without them.
    Column(Modifier.fillMaxSize().padding(start = Edge, end = Edge, top = TabsRoom, bottom = Edge)) {
        val pieces = page.rows().flatten()
        fun set(p: Piece) = p.dial("set").takeIf { p.kind == Kinds.BUTTONS }
        for (p in pieces) when {
            p.kind == Kinds.TITLE -> { title(p); Spacer(Modifier.height(12.dp)) }
            set(p) == "game" -> { game(); Spacer(Modifier.height(2.dp)) }
            set(p) == "apps" -> appRow()
            set(p) == "levels" -> Unit
            else -> { EmptyPlace(Modifier.fillMaxWidth().height(TileH)); Spacer(Modifier.height(TileGap)) }
        }
        Spacer(Modifier.weight(1f))
        foot(pieces.any { set(it) == "levels" })
    }
}

/** The place of a piece this Tandem can't draw (from a newer one, or one of the player's whose file is gone): kept, outlined, empty. */
@Composable
internal fun EmptyPlace(modifier: Modifier = Modifier) {
    Box(modifier.border(1.dp, Palette.Text.copy(alpha = 0.12f), RoundedCornerShape(18.dp)))
}

/** A block's quiet name over it, with what Y does there while the highlight is in it. */
@Composable
private fun SectionLabel(text: String, hint: String? = null) {
    Row(Modifier.fillMaxWidth().height(20.dp).padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, modifier = Modifier.weight(1f))
        hint?.let { ButtonHint("Y", it, Palette.Muted, tappable = false) }
    }
    Spacer(Modifier.height(6.dp))
}

/** [cells] on one line of the companion's grid: equal tiles filling the line edge to edge, never a hole. */
@Composable
private fun GridRow(cells: List<@Composable (Modifier) -> Unit>) {
    Row(Modifier.fillMaxWidth().height(TileH), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        for (cell in cells) cell(Modifier.weight(1f).fillMaxHeight())
    }
}

/**
 * Pip's face before any reading: with no game nothing is timed, so it rests (sleepy, as the first reading would say)
 * from the first frame instead of starting happy and nodding off a moment later; with a game, happy until read.
 */
internal fun restingFace(info: CompanionInfo): io.github.zahakj.tandem.monitor.PipFace? =
    if (info.noGame) io.github.zahakj.tandem.monitor.PipFace.Sleepy else null

/** The Monitor as the first of this game's tiles: its chart, its name, and the frame rate on it when it is timed. */
@Composable
private fun MonitorTile(fps: io.github.zahakj.tandem.monitor.Readout?, lit: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val target = fps?.let { r -> if (r.stale) Palette.Muted else if (r.target?.let { r.fps >= it * 0.95f } != false) Palette.Mint else Palette.Peach } ?: Palette.Sky
    // The figure eases in and its colour and digits fade from one reading to the next: no pop when the first reading
    // lands, none at each change (FigureText).
    val color by androidx.compose.animation.animateColorAsState(target, tween(300), label = "monitor-tile-colour")
    // The last figure, kept while the pill fades out.
    val last = remember { IntArray(1) }
    fps?.let { last[0] = it.fps.roundToInt() }
    Box(modifier) {
        Tile(Tx.s(R.string.screens_panel_monitor), Palette.Sky, Glyph.Chart, lit = lit, modifier = Modifier.fillMaxSize(), onTap = onTap)
        androidx.compose.animation.AnimatedVisibility(
            fps != null, Modifier.align(Alignment.TopEnd),
            enter = androidx.compose.animation.fadeIn(tween(250)), exit = androidx.compose.animation.fadeOut(tween(200)),
        ) {
            Box(Modifier.padding(8.dp).clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 7.dp, vertical = 1.dp)) {
                FigureText(last[0], color)
            }
        }
    }
}

/** A whole figure that crossfades to its next value in place (the old one out as the new one comes in). */
@Composable
internal fun FigureText(n: Int, color: Color, modifier: Modifier = Modifier) {
    androidx.compose.animation.AnimatedContent(
        n, modifier, label = "figure",
        transitionSpec = { androidx.compose.animation.fadeIn(tween(220)) togetherWith androidx.compose.animation.fadeOut(tween(160)) using androidx.compose.animation.SizeTransform(clip = false) },
        contentAlignment = Alignment.Center,
    ) { v -> Text(ltr(v.toString()), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1) }
}

/** A tool's name, colour and glyph. */
internal fun toolLook(t: CompanionTool, clipStarting: Boolean = false): Triple<String, Color, Glyph> = when (t) {
    CompanionTool.Screenshot -> Triple(Tx.s(R.string.screens_comp_screenshot), Palette.Butter, Glyph.Image)
    CompanionTool.Clip -> Triple(
        when {
            GameClip.endsAt != 0L -> Tx.s(R.string.screens_comp_stop_clip, ((GameClip.endsAt - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0).toInt())
            clipStarting -> Tx.s(R.string.play_capture_clip_starting)
            else -> Tx.s(R.string.screens_comp_clip)
        },
        Palette.Peach, Glyph.Video,
    )
    CompanionTool.Notes -> Triple(Tx.s(R.string.screens_comp_notes), Palette.Sky, Glyph.Pencil)
    CompanionTool.Manual -> Triple(Tx.s(R.string.screens_comp_manual), Palette.Butter, Glyph.Text)
    CompanionTool.Achievements -> Triple(Tx.s(R.string.screens_comp_achievements), RaColor, Glyph.Trophy)
    CompanionTool.Deck -> Triple(Tx.s(R.string.controls_deck), Palette.Sky, Glyph.Keyboard)
    CompanionTool.GameScreen -> Triple(Tx.s(R.string.screens_comp_game_screen), Palette.Mint, Glyph.BottomScreen)
}

/**
 * Close game, in the game's header: Tandem's two-press close (as the Console's hero and the Resume page have it). Once
 * pressed it asks, "Again to close", on the peach of closing, with the time left to answer in its outline ([closingPill]).
 * With the controller on the header it shows Y, the button that does it.
 */
@Composable
private fun CompanionCloseHint(armed: Boolean, lit: Boolean, yHint: Boolean, onTap: () -> Unit) {
    val peach = Palette.Peach
    val shape = RoundedCornerShape(StripCorner)
    val label = Tx.s(if (armed) R.string.home_live_close_armed else R.string.screens_comp_close_game)
    Row(
        Modifier.height(32.dp).clip(shape)
            .background(peach.copy(alpha = if (armed) 0f else 0.1f))
            .companionLit(lit && !armed, shape)
            .closingPill(armed)
            // Room for the longer words of "again to close" (Arabic, French).
            .clickable(onClick = onTap).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (yHint) ButtonHint("Y", label, peach, tappable = false)
        else {
            Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.CloseWindow, peach) }
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = peach, maxLines = 1)
        }
    }
}

/** One tile: a glyph (or an app's icon) over its name, with room all round. [quiet]: an action on the row (Choose), outlined. */
@Composable
private fun Tile(
    label: String, color: Color, glyph: Glyph? = null, app: String? = null, lit: Boolean = false, quiet: Boolean = false,
    saved: Boolean = false, modifier: Modifier = Modifier, onTap: () -> Unit,
) {
    val shape = ButtonShape
    Column(
        modifier.clip(shape)
            .then(if (quiet) Modifier.border(1.dp, Palette.Text.copy(alpha = 0.12f), shape) else Modifier.background(Palette.Card))
            .companionLit(lit, shape).clickable(onClick = onTap)
            .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (app != null) AppIcon(app, Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)))
        else if (saved) Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Palette.Mint.copy(alpha = 0.22f)).padding(9.dp)) { TickMark(Palette.Mint) }
        else Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = if (quiet) 0.1f else 0.18f)).padding(8.dp)) { GlyphIcon(glyph ?: Glyph.More, color) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ShrinkText(
                if (saved) Tx.s(R.string.play_capture_saved_short) else label, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.8f,
                color = if (saved) Palette.Mint else if (quiet) Palette.Muted else Palette.Text, textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * The two places of the bottom screen during play, always at its top: **Game** (the emulator's own bottom screen where
 * it draws one, else the game's art and details) and **Companion** (Pip and the tools, with the Monitor inside). L1 /
 * R1 switch them while the companion has the controller, B goes to the game.
 */
@Composable
private fun PlayTabs(
    activity: CompanionActivity, companion: Boolean, modifier: Modifier = Modifier, monitor: Boolean = false, close: Boolean = false,
    /** A setup of pieces: its own tabs (the Game, then the companion or each named page). */
    tabs: FaceTabs? = null,
    /** On a page of pieces: the page's look for the switch. */
    look: BottomLook? = null,
    /** On a page of pieces: the switch alone; the battery, the clock and B belong to the Game face and Tandem's own pages. */
    bare: Boolean = false,
    /** On the game's own page: the game's colours for the switch. */
    ink: PlayInk? = null,
) {
    val keys = activity.panel.keys
    // The tabs between their shoulders (L1 Game, R1 Companion), as Tandem's tabs are everywhere; B, closing the panel,
    // on the other side. With touch alone, the tabs.
    Row(
        // On the game's own page the switch is the page's header: on its grid, in its line.
        if (ink != null) modifier.fillMaxWidth().padding(start = PageEdge - (if (keys) 0.dp else 8.dp), top = PageHeadTop) else modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Laid out left to right in every language: L1 is the left shoulder and picks the left tab, R1 the right one.
        val noGame = activity.info.value?.noGame == true
        // No game: the left tab is Tandem's own bottom screen.
        val names = tabs?.names?.let { if (noGame && ink != null) listOf("Tandem") + it.drop(1) else it } ?: listOf(if (noGame) "Tandem" else Tx.s(R.string.screens_panel_game), Tx.s(R.string.screens_tab_companion))
        val open: (Int) -> Unit = { n ->
            val to = tabs?.opens?.getOrNull(n) ?: (n - 1)
            if (to < 0) activity.showGame() else { if (tabs != null) activity.bottomPage.intValue = to; activity.showCompanion() }
        }
        if (ink != null) PageSwitch(names, if (!companion) 0 else tabs?.at ?: 1, ink, keys, open)
        else SwitchTabs(
            names, if (!companion) 0 else tabs?.at ?: 1, look?.card ?: ink?.ground ?: Palette.Chip, look?.t?.accent ?: ink?.mark ?: Palette.Mint, look?.t?.muted ?: ink?.quiet ?: Palette.Muted,
            first = if (noGame) Glyph.Grid else Glyph.Gamepad,
            lead = if (keys) ({ Box(Modifier.padding(horizontal = 6.dp)) { ButtonHint("L1", "", Palette.Muted, tappable = false) } }) else null,
            trail = if (keys) ({ Box(Modifier.padding(horizontal = 6.dp)) { ButtonHint("R1", "", Palette.Muted, tappable = false) } }) else null,
        ) { n ->
            val to = tabs?.opens?.getOrNull(n) ?: (n - 1)
            if (to < 0) activity.showGame() else { if (tabs != null) activity.bottomPage.intValue = to; activity.showCompanion() }
        }
        // The frame's own Close game, for a page without one (the same two presses as everywhere).
        val pkg = activity.info.value?.pkg
        if (close && pkg != null && activity.closeable) {
            val scope = rememberCoroutineScope()
            Spacer(Modifier.width(8.dp))
            CompanionCloseHint(armed = activity.closeAsk.armed == pkg, lit = false, yHint = false) {
                activity.panel.touched()
                if (!activity.closeAsk.press(pkg)) Sounds.move()
                else scope.launch {
                    withContext(Dispatchers.IO) { RunningGames.close(activity, pkg) }
                    GameCompanion.backToTandem(activity)
                }
            }
        }
        // The battery and the clock, as much as there is room for; the Monitor has a battery of its own.
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) {
            androidx.compose.animation.AnimatedVisibility(!bare, enter = androidx.compose.animation.fadeIn(tween(220)), exit = androidx.compose.animation.fadeOut(tween(120))) {
                FirstThatFits(Modifier, { StatusChip(battery = !monitor) }, { StatusChip(battery = !monitor, clock = false) }, { StatusChip(battery = !monitor, clock = false, icon = true) })
            }
        }
        if (keys && !bare) Box(Modifier.darkChip().padding(horizontal = 12.dp, vertical = 6.dp)) {
            // On the Monitor, B goes back to the companion; on the companion it closes the panel.
            if (monitor) ButtonHint("B", Tx.s(R.string.common_back), Palette.Text, onClick = { activity.monitorBack() })
            else ButtonHint("B", Tx.s(R.string.common_close), Palette.Text, onClick = { activity.putBack() })
        }
    }
}

/** The battery and the clock on a chip, so they read on any art. */
@Composable
private fun StatusChip(battery: Boolean, clock: Boolean = true, icon: Boolean = false) {
    if (statusWanted(battery, clock)) StatusReadout(Modifier.darkChip().padding(horizontal = 14.dp, vertical = 6.dp), battery = battery, clock = clock, icon = icon)
}

@Composable
private fun PlayTab(text: String, glyph: Glyph, on: Boolean, onTap: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(StripCorner)).background(if (on) Palette.Mint.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onTap).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(16.dp)) { GlyphIcon(glyph, if (on) Palette.Mint else Palette.Muted) }
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Mint else Palette.Muted, maxLines = 1)
    }
}

/** Brightness, volume and Wi-Fi as the quick strip shows them: read once, and again after Wi-Fi changes. */
internal class CompanionLevels {
    private companion object { const val SETTLES_MS = 400L; val setter: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "companion-levels").apply { isDaemon = true } } }

    var bright by mutableStateOf(-1)
    /** Read, and Tandem may not change the brightness here. */
    var noBright by mutableStateOf(false)
        private set
    /** The brightness as read, also where Tandem may not change it. */
    var shown by mutableStateOf(-1)
    var volume by mutableStateOf(-1)
    var maxVolume by mutableStateOf(15)
    var wifi by mutableStateOf(false)

    /** When a level was last set here: what is read before that has arrived would push the slider back. */
    @Volatile private var setAt = 0L

    /** Something else changed a level (the volume buttons, Android's own slider): read again, once nothing was set here for a moment. */
    suspend fun follow(a: Activity) {
        do { val left = setAt + SETTLES_MS - android.os.SystemClock.uptimeMillis(); if (left > 0) delay(left) } while (left > 0)
        read(a)
    }

    suspend fun read(a: Activity) {
        val from = setAt
        val r = withContext(Dispatchers.IO) {
            runCatching {
                listOf(
                    if (SystemControls.canSetBrightness(a)) SystemControls.brightnessLevel(a) else -1, SystemControls.volume(a),
                    a.getSystemService(android.media.AudioManager::class.java).getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC),
                    runCatching { SystemControls.brightnessLevel(a) }.getOrDefault(-1),
                ) to SystemControls.wifiOn(a)
            }.getOrNull()
        } ?: return
        // Set while it was being read: the newer one stays.
        if (from != setAt) return
        bright = r.first[0]; noBright = bright < 0; volume = r.first[1]; shown = r.first.getOrElse(3) { -1 }; maxVolume = r.first[2].coerceAtLeast(1); wifi = r.second
    }

    /** Brightness (0) or volume (1) by one step, or to a [part] of its whole. Shown at once, then set. */
    fun step(a: Activity, what: Int, by: Int) = set(a, what, (if (what == 0) bright else volume) + by)
    fun slide(a: Activity, what: Int, part: Float) = set(a, what, (part * (if (what == 0) SystemControls.BRIGHT_STEPS else maxVolume)).roundToInt())

    private fun set(a: Activity, what: Int, to: Int) {
        val was = if (what == 0) bright else volume
        // Not read yet, or not ours to change.
        if (was < 0) return
        val v = to.coerceIn(0, if (what == 0) SystemControls.BRIGHT_STEPS else maxVolume)
        if (v == was) return
        val app = a.applicationContext
        setAt = android.os.SystemClock.uptimeMillis()
        if (what == 0) { bright = v; shown = v } else volume = v
        // Off the main thread, in turn; of a quick run only the last is worth setting.
        setter.execute {
            if (v != (if (what == 0) bright else volume)) return@execute
            runCatching { if (what == 0) SystemControls.setBrightnessLevel(app, v) else SystemControls.setVolume(app, v) }
        }
    }

    suspend fun toggleWifi(a: Activity) {
        val want = !wifi
        val set = withContext(Dispatchers.IO) {
            runCatching {
                if (SystemControls.setWifi(want)) true else {
                    val intent = Intent(android.provider.Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val d = a.display?.displayId
                    a.runOnUiThread { runCatching { a.startActivity(intent, d?.let { ActivityOptions.makeBasic().setLaunchDisplayId(it).toBundle() }) } }
                    false
                }
            }.getOrDefault(false)
        }
        // Android takes a moment to switch: the chip says the new state at once, and is read again once it has.
        if (set) wifi = want
        delay(1_500)
        read(a)
    }
}

/**
 * The quick buttons at the foot: brightness, volume and Wi-Fi, three equal buttons, each its icon and its value, muted
 * when off (Wi-Fi off, the sound at nothing). Brightness and volume open the Monitor's Controls on that level (both
 * screens, with sliders); Wi-Fi switches.
 */
@Composable
private fun QuickStrip(levels: CompanionLevels, lit: (CompanionItem) -> Boolean, tap: (CompanionItem) -> Unit) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        val b = levels.bright
        QuickButton(Glyph.Dim, Palette.Butter, if (b >= 0) pct(b * 100 / SystemControls.BRIGHT_STEPS) else "–", on = b > 0, lit(CompanionItem.Level(0)), Modifier.weight(1f)) { tap(CompanionItem.Level(0)) }
        val v = levels.volume
        QuickButton(Glyph.Volume, Palette.Sky, if (v >= 0) pct(v * 100 / levels.maxVolume) else "–", on = v > 0, lit(CompanionItem.Level(1)), Modifier.weight(1f)) { tap(CompanionItem.Level(1)) }
        QuickButton(Glyph.Wifi, Palette.Mint, Tx.s(if (levels.wifi) R.string.common_on else R.string.common_off), on = levels.wifi, lit(CompanionItem.Wifi), Modifier.weight(1f)) { tap(CompanionItem.Wifi) }
    }
}

@Composable
private fun QuickButton(glyph: Glyph, color: Color, value: String, on: Boolean, lit: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val shape = ButtonShape
    Row(
        modifier.fillMaxHeight().clip(shape).background(if (on) color.copy(alpha = 0.14f) else Palette.Card).companionLit(lit, shape).clickable(onClick = onTap),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(20.dp)) { GlyphIcon(glyph, if (on) color else Palette.Muted) }
        Spacer(Modifier.width(10.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Text else Palette.Muted, maxLines = 1)
    }
}

/** A tick, drawn: saved. */
@Composable
internal fun TickMark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val path = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.12f, w * 0.52f); lineTo(w * 0.4f, w * 0.8f); lineTo(w * 0.9f, w * 0.22f) }
        drawPath(path, color, style = Stroke(w * 0.16f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** [s] kept left to right inside a right-to-left line (a time, a figure): never reordered by the words around it. */
internal fun ltr(s: String): String = "\u2066$s\u2069"

/** A figure with its unit, kept whole beside other words and read the way its unit is: "60 fps", and in Arabic "60 إطار/ث". */
internal fun asOne(s: String): String {
    val first = s.firstOrNull { it.isLetter() }?.let { Character.getDirectionality(it) }
    return if (first == Character.DIRECTIONALITY_RIGHT_TO_LEFT || first == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) s else ltr(s)
}

/** A percentage as Tandem writes it everywhere, the figure kept whole in any direction. */
internal fun pct(n: Int): String = ltr(Tx.s(R.string.common_percent, n))

// ---- Pip, on the companion ----

/**
 * Pip on the companion, alive beside the game: a tiny controller in its hands, a gentle bob and breath, a blink now and
 * then, and its face the Monitor's held mood ([face], MoodHold: happy on pace, focused a little behind, worried well
 * behind, shaky when it hitches, warm and sweating when hot; null before a reading, happy). Happy, music notes float up
 * around it; worried or warm, a drop of sweat; Sleepy (the game paused), a slow "z". All of it reads [steady] in the
 * graphics layer and the draw (no recomposition, a few shapes 30 times a second on the bottom screen), eases to a
 * still picture with the dim, and stands still with Reduce motion. [cheer] (0..1) hops three times with sparkles, for
 * session milestones.
 */
@Composable
fun PipCompanion(size: Dp, steady: SteadyClock, cheer: () -> Float, modifier: Modifier = Modifier, face: io.github.zahakj.tandem.monitor.PipFace? = null) {
    val f = face ?: io.github.zahakj.tandem.monitor.PipFace.Happy
    // A new mood fades in over the old one (the face and what floats round it), never a cut from one frame to the next.
    val faces = remember { PipFaceFade(f) }
    LaunchedEffect(f) { faces.to(f) }
    Canvas(
        modifier.size(size).graphicsLayer {
            val e = steady.energy; val c = cheer()
            val calm = faces.now == io.github.zahakj.tandem.monitor.PipFace.Sleepy
            val bob = (0.5f + 0.5f * steady.wave(if (calm) 3_200 else 1_400)) * e
            translationY = -abs(sin(c * PI.toFloat() * 3f)) * this.size.height * 0.14f - bob * this.size.height * 0.025f
            // A slow breath, from the feet.
            val breath = steady.wave(3_600, 0.1f) * 0.018f * e
            scaleY = 1f + breath; scaleX = 1f - breath * 0.5f
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            rotationZ = steady.wave(2_800, 0.25f) * 3f * e +
                (if (faces.now == io.github.zahakj.tandem.monitor.PipFace.Shaky) steady.wave(160) * 1.6f * e * faces.t.value else 0f)
        },
    ) { drawPipCompanion(steady, cheer(), faces.was, faces.now, faces.t.value) }
}

/** The face Pip shows ([now]) and the one fading out under it ([was]), [t] 0..1 of the way. */
private class PipFaceFade(start: io.github.zahakj.tandem.monitor.PipFace) {
    var was by mutableStateOf(start)
    var now by mutableStateOf(start)
    val t = Animatable(1f)

    suspend fun to(f: io.github.zahakj.tandem.monitor.PipFace) {
        if (f == now) return
        // Mid-fade, the one more visible is the one that leaves.
        was = if (t.value >= 0.5f) now else was
        now = f
        t.snapTo(0f)
        t.animateTo(1f, tween(PIP_FADE_MS, easing = FastOutSlowInEasing))
    }
}

private const val PIP_FADE_MS = 420

private fun DrawScope.drawPipCompanion(
    steady: SteadyClock, c: Float, was: io.github.zahakj.tandem.monitor.PipFace, face: io.github.zahakj.tandem.monitor.PipFace, t: Float,
) {
    val e = steady.energy
    val w = size.width
    val h = size.height
    val dark = Themes.live.dark
    val screen = if (dark) Palette.NightDeep else Palette.Text
    val screen2 = if (dark) Palette.Night else Palette.Text.copy(alpha = 0.85f)
    val ink = if (dark) Palette.Text else Palette.Night
    val r = CornerRadius(w * 0.14f)
    val top = Size(w * 0.76f, h * 0.42f)
    val bottom = Size(w * 0.66f, h * 0.34f)
    val topAt = Offset((w - top.width) / 2, h * 0.08f)
    val bottomAt = Offset((w - bottom.width) / 2, h * 0.56f)
    // Body, as the everyday Pip.
    drawRoundRect(Palette.Lavender.copy(alpha = 0.7f), Offset(w * 0.32f, h * 0.48f), Size(w * 0.36f, h * 0.1f), CornerRadius(w * 0.05f))
    drawRoundRect(Palette.Mint, topAt, top, r)
    drawRoundRect(Palette.Sky, bottomAt, bottom, r)
    val inset = w * 0.065f
    drawRoundRect(screen, topAt + Offset(inset, inset), Size(top.width - 2 * inset, top.height - 2 * inset), CornerRadius(w * 0.08f))
    drawRoundRect(screen2, bottomAt + Offset(inset, inset * 0.8f), Size(bottom.width - 2 * inset, bottom.height - 1.6f * inset), CornerRadius(w * 0.07f))
    // The face: a blink every few seconds (a quick close and open), only while moving.
    val p = steady.loop(4_300, 0.37f)
    val blink = if (p > 0.955f) sin((p - 0.955f) / 0.045f * PI.toFloat()) * e else 0f
    val screenAt = topAt + Offset(inset, inset)
    val screenSize = Size(top.width - 2 * inset, top.height - 2 * inset)
    if (t >= 1f) drawPipFace(face, topAt, top, inset, ink, screen, blink)
    else {
        drawPipFace(was, topAt, top, inset, ink, screen, blink)
        // The new face on a fresh screen, faded in over the old one.
        faded(t) {
            drawRoundRect(screen, screenAt, screenSize, CornerRadius(w * 0.08f))
            drawPipFace(face, topAt, top, inset, ink, screen, blink)
        }
    }
    // The tiny controller, held in front of the lower half; it tilts to the beat.
    val pad = Size(w * 0.62f, h * 0.17f)
    val padAt = Offset((w - pad.width) / 2, h * 0.7f)
    val padC = padAt + Offset(pad.width / 2, pad.height / 2)
    rotate(steady.wave(1_400, 0.5f) * 5f * e, padC) {
        val grip = pad.height * 0.62f
        drawCircle(Palette.Lavender, grip, Offset(padAt.x + grip * 0.7f, padC.y + pad.height * 0.12f))
        drawCircle(Palette.Lavender, grip, Offset(padAt.x + pad.width - grip * 0.7f, padC.y + pad.height * 0.12f))
        drawRoundRect(Palette.Lavender, padAt, pad, CornerRadius(pad.height * 0.5f))
        val arm = pad.height * 0.16f
        val dp = Offset(padAt.x + pad.width * 0.27f, padC.y)
        drawRoundRect(screen, dp - Offset(arm * 1.5f, arm / 2), Size(arm * 3, arm), CornerRadius(arm / 3))
        drawRoundRect(screen, dp - Offset(arm / 2, arm * 1.5f), Size(arm, arm * 3), CornerRadius(arm / 3))
        drawCircle(Palette.Peach, arm * 0.75f, Offset(padAt.x + pad.width * 0.7f, padC.y + arm * 0.6f))
        drawCircle(Palette.Butter, arm * 0.75f, Offset(padAt.x + pad.width * 0.8f, padC.y - arm * 0.6f))
        drawCircle(Palette.Mint, grip * 0.5f, Offset(padAt.x + grip * 0.4f, padC.y + pad.height * 0.05f))
        drawCircle(Palette.Mint, grip * 0.5f, Offset(padAt.x + pad.width - grip * 0.4f, padC.y + pad.height * 0.05f))
    }
    if (t >= 1f) drawPipExtras(steady, face)
    else {
        if (was != face) faded(1f - t) { drawPipExtras(steady, was) }
        faded(t) { drawPipExtras(steady, face) }
    }
    // Milestone sparkles.
    if (c > 0f) {
        val a = sin(c * PI.toFloat()).coerceIn(0f, 1f)
        for ((i, at) in listOf(Offset(w * 0.12f, h * 0.06f), Offset(w * 0.88f, h * 0.08f), Offset(w * 0.04f, h * 0.55f), Offset(w * 0.5f, h * 0.0f)).withIndex()) {
            val s = w * (0.035f + 0.02f * sin((c * 6f + i) * PI.toFloat()).coerceAtLeast(0f))
            drawSparkle(at, s, Palette.Butter.copy(alpha = a))
        }
    }
}

/** [block] drawn at [alpha] as one layer (overlapping strokes don't add up). */
private inline fun DrawScope.faded(alpha: Float, block: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    val paint = androidx.compose.ui.graphics.Paint().apply { this.alpha = alpha.coerceAtMost(1f) }
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), paint)
    block()
    drawContext.canvas.restore()
}

/** What floats round Pip for [face]: notes, a drop of sweat, a "z". */
private fun DrawScope.drawPipExtras(steady: SteadyClock, face: io.github.zahakj.tandem.monitor.PipFace) {
    val e = steady.energy
    val w = size.width
    val h = size.height
    fun lift(q: Float) = Offset(sin(q * PI.toFloat() * 2f) * w * 0.02f, -q * h * 0.22f + h * 0.06f)
    val rest = lift(0.3f)
    when (face) {
        io.github.zahakj.tandem.monitor.PipFace.Happy -> {
            // Music notes: floating up and fading in and out in turn; at rest they sit beside Pip.
            val notes = listOf(
                Triple(Offset(w * 0.9f, h * 0.3f), Palette.Butter, 0f),
                Triple(Offset(w * 0.08f, h * 0.22f), Palette.Peach, 0.33f),
                Triple(Offset(w * 0.94f, h * 0.62f), Palette.Sky, 0.66f),
            )
            for ((at, color, lag) in notes) {
                val q = steady.loop(3_600, lag)
                val alpha = 0.9f + (sin(q * PI.toFloat()) * 0.95f - 0.9f) * e
                drawNote(at + rest + (lift(q) - rest) * e, w * 0.05f, color.copy(alpha = alpha.coerceIn(0f, 1f)))
            }
        }
        io.github.zahakj.tandem.monitor.PipFace.Sleepy -> {
            // A slow "z" drifting up from the corner.
            val q = steady.loop(4_000)
            val at = Offset(w * 0.88f, h * 0.24f) + (lift(q) - rest) * e
            val s = w * 0.07f
            val alpha = (0.85f + (sin(q * PI.toFloat()) - 0.85f) * e).coerceIn(0f, 1f)
            val z = androidx.compose.ui.graphics.Path().apply { moveTo(at.x - s, at.y - s); lineTo(at.x + s, at.y - s); lineTo(at.x - s, at.y + s); lineTo(at.x + s, at.y + s) }
            drawPath(z, Palette.Sky.copy(alpha = alpha), style = Stroke(w * 0.025f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        else -> Unit
    }
}

private fun DrawScope.drawNote(at: Offset, r: Float, color: Color) {
    drawOval(color, at - Offset(r, r * 0.75f), Size(r * 2, r * 1.5f))
    val stemX = at.x + r * 0.9f
    drawLine(color, Offset(stemX, at.y), Offset(stemX, at.y - r * 3.2f), strokeWidth = r * 0.38f, cap = StrokeCap.Round)
    drawLine(color, Offset(stemX, at.y - r * 3.2f), Offset(stemX + r * 1.3f, at.y - r * 2.2f), strokeWidth = r * 0.38f, cap = StrokeCap.Round)
}

private fun DrawScope.drawSparkle(at: Offset, s: Float, color: Color) {
    drawLine(color, at - Offset(s, 0f), at + Offset(s, 0f), strokeWidth = s * 0.35f, cap = StrokeCap.Round)
    drawLine(color, at - Offset(0f, s), at + Offset(0f, s), strokeWidth = s * 0.35f, cap = StrokeCap.Round)
}

/**
 * The companion activity behind [this] context, or null: never a cast that can fail. The held-up companion
 * (CompanionPanel) draws in an overlay whose own context is a WindowContext; a plain cast there crashed Tandem twice
 * on 2026-12-05 (09:00 and 09:18, tapping the art's second face), which the owner saw as the panel freezing.
 */
internal fun android.content.Context.companion(): CompanionActivity? {
    var c: android.content.Context? = this
    while (c != null) {
        if (c is CompanionActivity) return c
        c = (c as? android.content.ContextWrapper)?.baseContext
    }
    return GameCompanion.current()
}

/**
 * The classic companion as a drawing: its own parts in their own places and sizes, with nothing behind them to press
 * (the In game picker's card for it, ui/InGameStudio.kt). [apps]: the app row's packages.
 */
@Composable
internal fun ClassicDrawing(info: CompanionInfo, tools: List<CompanionTool>, apps: List<String>, levels: CompanionLevels, steady: SteadyClock, fps: io.github.zahakj.tandem.monitor.Readout?) {
    val ctx = LocalContext.current
    val now = remember { WallClock.now() }
    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        // The two tabs, as the face has them at its top: left to right in every language.
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Row(Modifier.darkChip().padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayTab(Tx.s(R.string.screens_panel_game), Glyph.Gamepad, false) {}
                    PlayTab(Tx.s(R.string.screens_tab_companion), Glyph.Pip, true) {}
                }
            }
        }
    Column(Modifier.fillMaxSize().padding(start = Edge, end = Edge, top = TabsRoom, bottom = Edge)) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            PipCompanion(60.dp, steady, cheer = { 0f }, face = io.github.zahakj.tandem.monitor.PipFace.Happy)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(info.title, style = MaterialTheme.typography.titleLarge.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val total = totalSeconds(info, now).takeIf { it >= 60 }?.let { Tx.s(R.string.screens_comp_in_total, formatPlayLong(it)) }
                Text(
                    listOfNotNull(info.system.takeIf { it.isNotEmpty() }, playingText(now - info.start + info.earlier, seconds = false), total).joinParts(),
                    style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            CompanionCloseHint(armed = false, lit = false, yHint = false) {}
        }
        Spacer(Modifier.height(12.dp))
        SectionLabel(Tx.s(R.string.screens_comp_tools))
        for (line in CompanionNav.toolLines(tools)) {
            GridRow(line.map { item ->
                val cell: @Composable (Modifier) -> Unit = { m ->
                    if (item == CompanionItem.Monitor) MonitorTile(fps, false, m) {}
                    else toolLook((item as CompanionItem.Tool).tool).let { (label, color, glyph) -> Tile(label, color, glyph, modifier = m) {} }
                }
                cell
            })
            Spacer(Modifier.height(TileGap))
        }
        Spacer(Modifier.height(2.dp))
        SectionLabel(Tx.s(R.string.screens_comp_apps))
        GridRow(
            apps.map { pkg ->
                val cell: @Composable (Modifier) -> Unit = { m ->
                    val label by produceState("", pkg) { value = withContext(Dispatchers.IO) { RunningGames.appLabel(ctx, pkg) } }
                    Tile(label, Palette.Text, app = pkg, modifier = m) {}
                }
                cell
            } + listOf<@Composable (Modifier) -> Unit>(
                { m -> Tile(Tx.s(R.string.home_apps_title), Palette.Sky, Glyph.Grid, modifier = m) {} },
                { m -> Tile(Tx.s(R.string.screens_comp_choose), Palette.Muted, Glyph.Pencil, quiet = true, modifier = m) {} },
            ),
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(SlotH)) { QuickStrip(levels, { false }, {}) }
    }
    }
}
