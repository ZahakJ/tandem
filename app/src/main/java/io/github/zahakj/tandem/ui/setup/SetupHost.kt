package io.github.zahakj.tandem.ui.setup

import android.provider.DocumentsContract
import android.view.ViewTreeObserver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.GetStage
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.FocusCard
import io.github.zahakj.tandem.ui.InterceptButtons
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.ScreenRoles
import io.github.zahakj.tandem.ui.ScreenSlot
import io.github.zahakj.tandem.ui.TandemTheme
import io.github.zahakj.tandem.ui.ThemeFade
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.rememberFocusTarget
import io.github.zahakj.tandem.ui.rememberGameFolderPicker
import io.github.zahakj.tandem.ui.takesFocus

/*
 * Where the setup lies: its question on the screen without the home, or beside the home on one screen (above each
 * other on a small one). The home itself stays composed under all of it, so nothing has to be built when the setup ends.
 */

/**
 * How one screen is shared: the question's part of the width, or, [under] the home's band, all of it. The band stands
 * over the questions it says something about ([bandOf]); the others have the whole of a small screen.
 */
internal class SetupSplit(val under: Boolean, val part: Float) {
    companion object {
        const val HOME_BAND = 0.42f
        const val SHELF_BAND = 0.3f
        /** How much of a small screen stays free over the question. */
        fun bandOf(step: Setup.Step?): Float = when (step) { Setup.Step.Files, Setup.Step.Folder -> SHELF_BAND; Setup.Step.Home -> HOME_BAND; else -> 0f }
        /** The home in its band, everything on it this much smaller, so a layout is seen whole. */
        const val SMALLER = 0.6f
        fun of(w: Float, h: Float, dense: Float): SetupSplit = when {
            h < 600f && h / dense < 420f || w / h < 1.2f -> SetupSplit(true, 1f - HOME_BAND)
            w / h > 1.5f -> SetupSplit(false, 0.46f)
            else -> SetupSplit(false, 0.52f)
        }
    }
}

@Composable
private fun split(): SetupSplit {
    val c = LocalConfiguration.current
    val d = c.densityDpi / 160f
    return SetupSplit.of(c.screenWidthDp * d, c.screenHeightDp * d, d)
}

/** The screen the home is on. */
internal val homeSlot: ScreenSlot get() = if (ScreenRoles.libraryOnBottom) ScreenSlot.Bottom else ScreenSlot.Top

/** The home's part of the only screen while a question stands beside it; everywhere else, all of the screen. */
@Composable
internal fun Modifier.besideSetup(slot: ScreenSlot): Modifier {
    if (!Setup.open || !ScreenRoles.oneScreen || slot != homeSlot) return this
    val s = split()
    return if (s.under) fillMaxWidth().fillMaxHeight(1f - s.part) else fillMaxHeight().fillMaxWidth(1f - s.part)
}

/** The home in a small screen's band is laid out as on a larger one. */
@Composable
internal fun BesideSetup(slot: ScreenSlot, content: @Composable () -> Unit) {
    val small = Setup.open && ScreenRoles.oneScreen && slot == homeSlot && split().under
    val d = LocalDensity.current
    // The same call either way: the home is kept, whatever its scale.
    CompositionLocalProvider(LocalDensity provides if (small) Density(d.density * SetupSplit.SMALLER, d.fontScale) else d) { Box(Modifier.besideSetup(slot)) { content() } }
}

/** The setup's layer on [slot]'s screen, over the home and under the opening. */
@Composable
internal fun BoxScope.SetupStage(slot: ScreenSlot) {
    val one = ScreenRoles.oneScreen
    val open = Setup.open
    if (open && slot == ScreenSlot.Top) Buttons()
    if (open) EveryPressCounts()
    val s = if (one) split() else null
    // What the shelf stood for comes up through it, the systems first.
    if (slot == homeSlot) {
        val part = if (s == null) Modifier.fillMaxSize() else if (s.under) Modifier.fillMaxWidth().fillMaxHeight(1f - s.part) else Modifier.fillMaxHeight().fillMaxWidth(1f - s.part)
        // A few frames after the question itself, so no frame has both to compose.
        val next = Setup.above
        var later by remember { mutableStateOf(next) }
        LaunchedEffect(next) { if (later != next) { repeat(3) { withFrameNanos { } }; later = next } }
        val above = if (open) later else Setup.Above.None
        TandemTheme(bare = true) {
            if (open && Setup.step == Setup.Step.Covers && s?.under != true && !Opening.still) CoversComing(Modifier.fillMaxSize())
            Leaving(open, 300) { out -> HomeGlow(part.graphicsLayer { alpha = 1f - out() }.pointerInput(Unit) { detectTapGestures { } }, side = s != null && !s.under) }
            for (of in listOf(Setup.Above.Shelf, Setup.Above.Consoles)) key(of) {
                // On a small screen the shelf goes with the band it stands in.
                Leaving(above == of && (s?.under != true || of == Setup.Above.Shelf), 420) { out -> Coming { come -> Box((if (s?.under == true) Modifier.fillMaxWidth().fillMaxHeight(SetupSplit.SHELF_BAND) else part).graphicsLayer { alpha = (1f - out()) * come() }) { SetupShelf(seam = s != null && !s.under, band = s?.under == true, consoles = of == Setup.Above.Consoles) } } }
            }
            Leaving(above == Setup.Above.HomeButton && s?.under != true && !Opening.still, 220) { out -> Coming { come -> HomeKeyAbove(part.graphicsLayer { alpha = (1f - out()) * come() }) } }
            for (of in listOf(Setup.Above.Paused, Setup.Above.Playing)) key(of) {
                Leaving(above == of && s?.under != true, 300) { out -> Coming { come -> GameAbove(of == Setup.Above.Paused, part.graphicsLayer { alpha = (1f - out()) * come() }) } }
            }
        }
        TandemTheme(bare = true) { SetupNow(s) }
    }
    if (one) {
        // The home takes the whole screen again in one fade (Setup.leave); the question goes off to its own side of it.
        if (slot == homeSlot) Leaving(open, 300) { out ->
            val end = if (isRtl) -1f else 1f
            TandemTheme(bare = true) {
                if (s!!.under) SetupPanel(Lie.Whole, Modifier.fillMaxSize().graphicsLayer { alpha = 1f - out() })
                else SetupPanel(Lie.Beside, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(s.part).graphicsLayer { val v = out(); alpha = 1f - v; translationX = end * v * 28.dp.toPx() })
            }
        }
    } else if (slot != homeSlot) Leaving(open, 260) { out ->
        TandemTheme(bare = true) { SetupPanel(Lie.Screen, Modifier.graphicsLayer { val v = out(); alpha = 1f - v; translationY = v * 40.dp.toPx() * 0.5f }) }
    }
}

/**
 * After a touch, Android takes the first press of the D-pad for itself when nothing in the window has the focus. The
 * setup always shows what is highlighted, so that press would be missed: Down and A would answer yes for "Not now".
 * The window leaves touch mode as soon as it came into it.
 */
@Composable
internal fun EveryPressCounts() {
    val view = LocalView.current
    DisposableEffect(view) {
        val out = Runnable { if (view.isAttachedToWindow && view.isInTouchMode) view.requestFocusFromTouch() }
        val touched = ViewTreeObserver.OnTouchModeChangeListener { if (it) view.post(out) }
        val tree = view.viewTreeObserver
        tree.addOnTouchModeChangeListener(touched)
        view.post(out)
        onDispose { view.removeCallbacks(out); (if (tree.isAlive) tree else view.viewTreeObserver).removeOnTouchModeChangeListener(touched) }
    }
}

/** Composes [content] while [on], and for its way out after that. */
@Composable
private fun Leaving(on: Boolean, millis: Int, content: @Composable (out: () -> Float) -> Unit) {
    var here by remember { mutableStateOf(on) }
    val out = remember { Animatable(0f) }
    LaunchedEffect(on) {
        if (on) { here = true; out.snapTo(0f) } else if (here) {
            if (!Opening.still) out.animateTo(1f, tween(millis, easing = Go))
            here = false
        }
    }
    if (on || here) content { out.value }
}

/** Fades in what comes over the home; the first thing the setup shows is simply there. */
@Composable
private fun Coming(content: @Composable (come: () -> Float) -> Unit) {
    val come = remember { Animatable(if (Opening.still || Opening.on || Setup.way == 0) 1f else 0f) }
    LaunchedEffect(Unit) { if (come.value < 1f) come.animateTo(1f, tween(320, 60, Arrive)) }
    content { come.value }
}

/** The buttons, Android's own questions, and coming back from them. */
@Composable
private fun Buttons() {
    val ctx = LocalContext.current
    InterceptButtons(true, front = true) { b ->
        if (Setup.aside) return@InterceptButtons false
        when (b) {
            Button.Y -> if (Setup.canSkip) Setup.skip() else Setup.read()
            Button.Start -> Setup.later()
            else -> Unit
        }
        true
    }
    val roms = remember(Setup.step) { if (Setup.hasRoms) DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:ROMs") else null } // tx-ok: an address
    val pick = rememberGameFolderPicker(roms) { Setup.folderIn(ctx) }
    val home = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { Setup.homeAnswered() }
    DisposableEffect(pick, home) {
        Setup.pickFolder = { pick() }
        Setup.askHome = { home.launch(it) }
        onDispose { Setup.pickFolder = null; Setup.askHome = null }
    }
    val resumes = (ctx as? MainActivity)?.resumeCount?.intValue ?: 0
    LaunchedEffect(resumes) { if (resumes > 0) Setup.resumed(ctx) }
    LaunchedEffect(Unit) { Setup.follow() }
    val rows = Setup.count
    val had = remember { intArrayOf(rows) }
    LaunchedEffect(rows) { Setup.grown(had[0], rows); had[0] = rows }
    // The games came in while it was asked, and everything that plays them is here: there is nothing to ask.
    LaunchedEffect(Setup.step, Setup.nothingToGet) { if (Setup.step == Setup.Step.Emulators && Setup.nothingToGet) { delay(400); if (Setup.step == Setup.Step.Emulators) Setup.next() } }
    // Android's question for a file that is here comes as a question of the setup's ends, never while one is being read.
    val owner = LocalLifecycleOwner.current
    val stages = EmulatorGets.jobs.map { it.stage }
    DisposableEffect(Unit) { EmulatorGets.watched = true; onDispose { EmulatorGets.left(ctx) } }
    // Downloads that were cut short with Tandem go on with the setup.
    LaunchedEffect(Unit) { if (!Store.settings.welcomeDone) { snapshotFlow { EmulatorGets.jobs }.first { it.isNotEmpty() }; EmulatorGets.resume(ctx) } }
    LaunchedEffect(stages, Setup.installs, owner) {
        if (!Setup.installs) return@LaunchedEffect
        if (EmulatorGets.jobs.none { it.stage == GetStage.Ready || it.stage == GetStage.Asking }) { Setup.installs = false; return@LaunchedEffect }
        owner.lifecycle.currentStateFlow.collect { if (it == Lifecycle.State.RESUMED && !Setup.aside && ctx.packageManager.canRequestPackageInstalls()) EmulatorGets.installNext(ctx) }
    }
}

/** What goes on behind the questions, in one line at the top of the home. */
@Composable
private fun BoxScope.SetupNow(split: SetupSplit?) {
    val now = if (Setup.open && !Setup.shelf && split?.under != true) doing() else null
    var last by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    if (now != null) last = now
    AnimatedVisibility(
        now != null, Modifier.align(Alignment.TopStart).fillMaxWidth(if (split == null) 1f else 1f - split.part),
        enter = fadeIn(tween(160)), exit = fadeOut(tween(200)),
    ) {
        val (text, runs) = last ?: return@AnimatedVisibility
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 9.dp), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier.widthIn(max = maxWidth * (if (split == null) 0.5f else 0.94f)).clip(RoundedCornerShape(10.dp)).drawBehind { drawRect(Color(0xF0191724)) }.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Turning(runs, 14.dp)
                Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = SetupInk.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Covers first, then the emulators; the second is whether it still runs. */
@Composable
private fun doing(): Pair<String, Boolean>? {
    val run = Scraper.run
    if (Setup.coversDue || run != null && !run.finished && run.prep != null) return Tx.s(R.string.start_now_covers_soon) to true
    if (run != null && !run.finished) return Tx.s(R.string.start_now_covers, run.done, run.total) to true
    val jobs = EmulatorGets.jobs
    fun name(id: String) = Setup.nameOf(id)
    jobs.firstOrNull { it.stage == GetStage.Loading }?.let { return Tx.s(R.string.start_now_app, name(it.id), Tx.isolate("${(EmulatorGets.progressOf(it) * 100).toInt()}%")) to true }
    jobs.firstOrNull { it.stage == GetStage.Ready }?.let { return Tx.s(R.string.start_now_ready, name(it.id)) to false }
    return null
}

/** In the home's place until Tandem may read the games: only the way back to the setup. */
@Composable
internal fun NoGamesYet() {
    val ctx = LocalContext.current
    val target = rememberFocusTarget("setup", listOf("go"))
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Tx.s(R.string.start_no_games), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(18.dp))
        FocusCard(Modifier.widthIn(max = 420.dp).fillMaxWidth().takesFocus("setup", "go", "go" == target), glow = Palette.Mint, onClick = { Setup.goOn(ctx) }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(Tx.s(R.string.start_finish), style = MaterialTheme.typography.titleMedium)
                Text(Setup.left(ctx).let { Tx.p(R.plurals.start_left, it) }, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
        }
    }
}
