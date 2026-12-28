package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.State
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Screensaver
import io.github.zahakj.tandem.data.Store
import java.text.DateFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2 * PI).toFloat()

/**
 * After a while with no input: covers drift slowly across the night sky while Pip naps. Everything keeps moving
 * so nothing burns into the screen. Any button or touch wakes it, and that press does nothing else.
 */
@Composable
fun ScreensaverOverlay() {
    AnimatedVisibility(Screensaver.active, enter = SaverIn, exit = SaverOut) {
        SaverScreen(bottom = false, alone = ScreenRoles.alone, leaving = !Screensaver.active)
    }
}

// By way of black, both ways: words of the home and of the scene never stand over each other.
private const val SAVER_BLACK_MS = 600
private const val SAVER_GONE_MS = 130
private val SaverIn = fadeIn(tween(SAVER_BLACK_MS))
private val SaverOut = fadeOut(tween(220, delayMillis = SAVER_GONE_MS))

/**
 * One screen of the screensaver that runs now: its scene, or black once it has played its time and before its pictures
 * are there. [leaving]: somebody is back, so the scene goes first and the black after it.
 */
@Composable
fun SaverScreen(bottom: Boolean, alone: Boolean, modifier: Modifier = Modifier, leaving: Boolean = false) {
    val run = SaverRun.now
    val dark = Screensaver.active && Screensaver.dark
    val on = run != null && !dark && !leaving
    // From nothing every time: a scene whose pictures are there at once must not skip the black.
    val light = remember { Animatable(0f) }
    LaunchedEffect(on, leaving) {
        light.animateTo(if (on) 1f else 0f, if (on) tween(1_400, SAVER_BLACK_MS) else tween(if (leaving) SAVER_GONE_MS else 1_600))
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        // Gone altogether once it is dark, so nothing draws.
        if (run != null && (!dark || light.value > 0f)) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = light.value }) {
                CompositionLocalProvider(LocalInScreensaver provides true) { SaverStage(run, bottom, alone) }
            }
        }
    }
}

/** Covers drifting slowly round the clock on the night sky while Pip naps. Colors, type and backdrop come from the theme. */
@Composable
internal fun CoversScene(run: SaverRun, t: State<Long>) {
    val period = if (Store.settings.reduceMotion) 600_000 else 300_000
    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        // The theme's sky holds still: one clock moves all of the scene, so each screen draws once a step.
        CompositionLocalProvider(LocalInScreensaver provides false) { AnimatedBackdrop(MaterialTheme.colorScheme.primary, Modifier.graphicsLayer { alpha = 0.6f }) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val ring = remember(maxWidth, maxHeight) { CoverRing(maxWidth.value, maxHeight.value) }
            val n = minOf(run.covers.size, 9)
            for (i in 0 until n) RingCover(run.covers[i], i, n, ring, t, period, Modifier.align(Alignment.Center))
            Clock(ring, Modifier.align(Alignment.Center), t)
            // The room around him is for the z's: a layer that is half seen cuts off what stands outside it.
            SleepyPip(Modifier.align(Alignment.Center).graphicsLayer { translationX = ring.pipX(t.value).dp.toPx(); translationY = ring.pipY(t.value).dp.toPx(); alpha = ring.pipSeen(t.value) }.padding((ring.pip * 0.7f).dp), ring.pip.dp, t) { ring.pipX(t.value) < 0f }
        }
    }
}

@Composable
private fun RingCover(g: SaverGame, i: Int, n: Int, ring: CoverRing, t: State<Long>, period: Int, modifier: Modifier) {
    val side = ring.side(i).dp
    val root = kotlin.math.sqrt(g.tall)
    AsyncImage(
        rememberSizedRequest(g.cover!!, tilePx(side * 1.3f)), null,
        modifier
            .size(side / root, side * root)
            .graphicsLayer {
                val (x, y) = ring.at(i, n, (t.value % period).toFloat() / period)
                translationX = x.dp.toPx()
                translationY = y.dp.toPx()
                rotationZ = 6f * sin((t.value % 26_000) / 26_000f * TWO_PI + i * 1.7f)
                alpha = 0.72f + 0.16f * sin((t.value % 34_000) / 34_000f * TWO_PI + i * 2.3f)
            }
            .shadow(10.dp, RoundedCornerShape(side * 0.12f))
            .clip(RoundedCornerShape(side * 0.12f)),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun Clock(ring: CoverRing, modifier: Modifier, t: State<Long>) {
    val u = ring.u
    val now = saverNow()
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier.graphicsLayer {
            translationX = ring.clockX(t.value).dp.toPx()
            translationY = ring.clockY(t.value).dp.toPx()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            DateFormat.getTimeInstance(DateFormat.SHORT, io.github.zahakj.tandem.Lang.locale).format(now),
            style = MaterialTheme.typography.displayLarge.copy(fontSize = with(LocalDensity.current) { (62 * u).dp.toSp() }, lineHeight = with(LocalDensity.current) { (67 * u).dp.toSp() }).asWritten(),
            color = Palette.Text, maxLines = 1, softWrap = false,
        )
        Text(
            io.github.zahakj.tandem.Dates.text(now.time, io.github.zahakj.tandem.DateKind.Today),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = with(LocalDensity.current) { (17 * u).dp.toSp() }, lineHeight = with(LocalDensity.current) { (22 * u).dp.toSp() }).asWritten(),
            color = accent, maxLines = 1, softWrap = false,
        )
    }
}

/** Pip asleep; the z's rise to its right, or with [left] to its left. */
@Composable
private fun SleepyPip(modifier: Modifier, size: Dp, t: State<Long>, left: () -> Boolean = { false }) {
    Box(modifier) {
        // He breathes on the scene's own clock.
        Box(Modifier.graphicsLayer { scaleY = 1f + 0.018f * sin((t.value % 4_200) / 4_200f * TWO_PI); transformOrigin = TransformOrigin(0.5f, 1f) }) { Pip(size, mood = 2, bounce = false) }
        for (k in 0 until 3) {
            Text(
                "z", Modifier.align(Alignment.TopEnd).graphicsLayer { // tx-ok: a sleeping z, a picture
                    val p = ((t.value % 3_200) / 3_200f + k / 3f) % 1f
                    val out = size.toPx() * (0.05f + p * 0.2f)
                    translationX = if (left()) this.size.width - size.toPx() - out else out
                    translationY = -p * size.toPx() * 0.45f
                    alpha = 1f - p
                    scaleX = 0.6f + 0.6f * p; scaleY = scaleX
                },
                style = MaterialTheme.typography.titleLarge, color = Palette.Lavender,
            )
        }
    }
}

/**
 * On the bottom screen: the now-playing banner, and a dim, sleepy screen while the screensaver runs. [bannerTop] is
 * what the banner keeps clear of at the top (Spotlight's status pill).
 */
@Composable
fun BottomExtras(bannerTop: Dp = 0.dp) {
    Box(Modifier.fillMaxSize()) {
        // Under the pill, 6 dp clear of it (the banner brings its own margin, so that much less padding).
        val below = if (bannerTop > 0.dp) (bannerTop + 6.dp - NowPlayingBannerMargin).coerceAtLeast(0.dp) else 0.dp
        // Its height (with the gap above it) is the room the details leave at the top (clearOfNowPlaying).
        val belowPx = with(LocalDensity.current) { below.roundToPx() }
        NowPlayingBanner(Modifier.align(Alignment.TopCenter).padding(top = below).onSizeChanged { NowPlayingRoom.height = if (it.height > 0) it.height + belowPx else 0 })
        DisposableEffect(Unit) { onDispose { NowPlayingRoom.height = 0 } }
        AnimatedVisibility(Screensaver.active, enter = SaverIn, exit = SaverOut) {
            SaverScreen(bottom = true, alone = false, Modifier.swallowTaps { Screensaver.wake() }, leaving = !Screensaver.active)
        }
    }
}

/** The bottom screen beside the drifting covers: a dim night, and Pip napping as the wind takes them about. */
@Composable
internal fun PipScene(t: State<Long>) {
    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        Box(
            Modifier.align(Alignment.Center).graphicsLayer {
                val p = (t.value % 120_000) / 120_000f * TWO_PI
                translationX = 100.dp.toPx() * sin(p)
                translationY = 110.dp.toPx() * cos(p * 2)
            },
        ) { SleepyPip(Modifier, 84.dp, t) }
    }
}
