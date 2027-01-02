package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.OwnData
import io.github.zahakj.tandem.data.OwnStore
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/*
 * The player's own rating of a game: half stars, in big stars to press, tap or drag, with a small party on the other
 * screen when it is saved. Not the downloaded rating (GameMeta.rating), which keeps its place and is never changed here.
 */
object RatingUi {
    const val ROUTE = "myrating"
    /** How long the other screen celebrates a new rating. */
    const val PARTY_MS = 2200L

    /** The game being rated and the half stars shown so far (0: none); saved only with A. */
    class Edit(val game: Game, val before: Int, val back: (() -> Unit)? = null)

    /** A rating just saved. */
    class Party(val game: Game, val halves: Int)

    var edit by mutableStateOf<Edit?>(null)
        private set
    var halves by mutableStateOf(0)
        private set
    var party by mutableStateOf<Party?>(null)
        internal set

    /** [back]: what B goes back to (the menu it was opened from); none, the page behind. */
    fun open(g: Game, back: (() -> Unit)? = null) {
        party = null
        halves = g.myRating ?: 0
        edit = Edit(g, halves, back)
        FocusMemory.forget(ROUTE)
        Nav.focusTick++
    }

    /** Shows [n] half stars, felt and heard when it is a change. */
    fun show(n: Int, sound: Boolean = true) {
        val to = n.coerceIn(0, OwnData.MAX_HALVES)
        if (edit == null || to == halves) return
        halves = to
        Feel.move()
        if (sound) Sounds.key()
    }

    /** B: the rating stays as it was. */
    fun cancel() { val back = edit?.back; edit = null; Nav.focusTick++; back?.invoke() }

    fun save() {
        val e = edit ?: return
        val now = halves
        edit = null
        Nav.focusTick++
        if (now == e.before) return
        OwnStore.rate(e.game.key, now)
        val said = if (now == 0) Tx.s(R.string.screens_rating_cleared) else Tx.s(R.string.screens_rating_said, e.game.title, stars(now))
        Undo.offer(said) { OwnStore.rate(e.game.key, e.before) }
        if (now == 0) { Sounds.toggle(false); return }
        party = Party(e.game, now)
        Feel.thump()
        if (now >= 8) Sounds.achievement() else Sounds.favorite()
    }

    /** "4.5" or "4", in the language's own numerals. */
    fun stars(halves: Int): String =
        if (halves % 2 == 0) String.format(Lang.locale, "%d", halves / 2) else String.format(Lang.locale, "%.1f", halves / 2f)

    /** What the stars say in words, once there are any. */
    fun words(halves: Int): String? = when ((halves + 1) / 2) {
        1 -> R.string.screens_rating_words_1
        2 -> R.string.screens_rating_words_2
        3 -> R.string.screens_rating_words_3
        4 -> R.string.screens_rating_words_4
        5 -> R.string.screens_rating_words_5
        else -> null
    }?.let { Tx.s(it) }

    /** The Your rating row of a Y menu; [close] closes the menu first, and [back] opens it again when B leaves the stars. */
    fun action(g: Game, back: (() -> Unit)? = null, close: () -> Unit): MenuAction = MenuAction(
        "myrating", Tx.s(R.string.screens_rating), Glyph.Star, Palette.Butter,
        value = g.myRating?.let { "★ ${stars(it)}" } ?: Tx.s(R.string.screens_rating_none), opens = true,
    ) {
        val place = ActionMenu.place()
        close()
        open(g, back?.let { { place(); it() } })
    }

    /** "Your rating ★ 4.5" for a game's line of facts; null for a game not rated. */
    fun chip(g: Game): String? = g.myRating?.let { Tx.s(R.string.screens_rating_chip, stars(it)) }
}

/** Which half star a touch at [x] of [width] is on: 1..10, from the start side. Pure, so it is unit tested. */
internal fun halvesAt(x: Float, width: Float, rtl: Boolean): Int {
    if (width <= 0f) return 1
    val from = if (rtl) width - x else x
    return ceil(from / width * OwnData.MAX_HALVES).toInt().coerceIn(1, OwnData.MAX_HALVES)
}

@Composable
fun RatingOverlay() {
    val e = RatingUi.edit
    val shown = rememberLatest(e)
    PanelGuard(e != null)
    InterceptButtons(e != null) { b ->
        if (b == Button.X && RatingUi.halves > 0) RatingUi.show(0)
        true
    }
    // Here, not on the other screen: with one screen there is no other to put it away.
    val party = RatingUi.party
    LaunchedEffect(party) {
        if (party == null) return@LaunchedEffect
        kotlinx.coroutines.delay(RatingUi.PARTY_MS)
        if (RatingUi.party === party) RatingUi.party = null
    }
    OverlayPanel(e != null, onClose = { RatingUi.cancel() }) {
        val r = shown ?: return@OverlayPanel
        PopupWithHints(e != null, hints = {
            ButtonHint("◀▶", Tx.s(R.string.screens_rating_change), Palette.Sky, tappable = false)
            ButtonHint("A", Tx.s(R.string.screens_rating_save), Palette.Mint, onClick = { RatingUi.save() })
            ButtonHint("X", Tx.s(R.string.screens_rating_clear), Palette.Peach, onClick = { RatingUi.show(0) })
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { RatingUi.cancel() })
        }) {
            PanelSurface(Modifier.width(520.dp)) {
                Column(Modifier.align(Alignment.CenterHorizontally), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Tx.s(R.string.screens_rating), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(r.game.title, style = MaterialTheme.typography.bodyMedium.forNames(), color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FocusCard(
                        Modifier.takesFocus(RatingUi.ROUTE, "stars", true).sideSteps { by -> RatingUi.show(RatingUi.halves + by, sound = false) },
                        glow = Palette.Butter, shape = RoundedCornerShape(26.dp), lifts = false, onClick = { RatingUi.save() },
                    ) { Stars(RatingUi.halves, 72.dp, Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) { RatingUi.show(it) } }
                    Text(
                        if (RatingUi.halves == 0) Tx.s(R.string.screens_rating_none) else "★ ${RatingUi.stars(RatingUi.halves)}",
                        style = MaterialTheme.typography.headlineSmall, color = if (RatingUi.halves == 0) Palette.Muted else Palette.Butter, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Five stars with [halves] half stars lit, filling from the start side. With [onPick] a tap or a drag along them picks. */
@Composable
internal fun Stars(halves: Int, size: Dp, modifier: Modifier = Modifier, onPick: ((Int) -> Unit)? = null) {
    val rtl = isRtl
    val pick by rememberUpdatedState(onPick)
    val said = Tx.s(R.string.screens_rating_out_of, RatingUi.stars(halves))
    Row(
        modifier.semantics { contentDescription = said }.then(
            if (onPick == null) Modifier else Modifier.pointerInput(rtl) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pick?.invoke(halvesAt(down.position.x, this.size.width.toFloat(), rtl))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) pick?.invoke(halvesAt(change.position.x, this.size.width.toFloat(), rtl))
                        change.consume()
                        if (!change.pressed) break
                    }
                }
            },
        ),
    ) {
        for (i in 0 until 5) {
            val lit = (halves - i * 2).coerceIn(0, 2) / 2f
            // A star that lights up grows a touch and settles.
            val grown by animateFloatAsState(if (lit > 0f) 1f else 0.86f, if (Motion.still) snap() else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "star")
            val on = Palette.Butter
            val off = Palette.Muted.copy(alpha = 0.28f)
            Canvas(Modifier.size(size).padding(size * 0.05f).graphicsLayer { scaleX = grown; scaleY = grown }) {
                val star = starPath(this.size.width)
                drawPath(star, off)
                if (lit > 0f) {
                    val w = this.size.width * lit
                    clipRect(left = if (rtl) this.size.width - w else 0f, right = if (rtl) this.size.width else w) { drawPath(star, on) }
                }
            }
        }
    }
}

/** A plump five-pointed star in a square [w] across. */
private fun starPath(w: Float): Path = Path().apply {
    val c = w / 2f
    for (k in 0 until 10) {
        val r = if (k % 2 == 0) c else c * 0.54f
        val a = -PI / 2 + k * PI / 5
        val x = c + r * cos(a).toFloat()
        val y = c * 1.05f + r * sin(a).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** The other screen while a game is rated: its cover and the stars, large (touch works here too), then a small party. */
@Composable
fun RatingBottom() {
    val e = RatingUi.edit
    val party = RatingUi.party
    val game = rememberLatest(e?.game ?: party?.game)
    val halves = rememberLatest(if (e != null) RatingUi.halves else party?.halves) ?: 0
    AnimatedVisibility(e != null || party != null, Modifier.fillMaxSize(), enter = fadeIn(Motion.fade(180)), exit = fadeOut(Motion.fade(260))) {
        val g = game ?: return@AnimatedVisibility
        // Nothing of the page behind it; a warm light behind the stars that grows with them.
        val light by animateFloatAsState(halves / OwnData.MAX_HALVES.toFloat(), if (Motion.still) snap() else tween(320), label = "light")
        val warm = Palette.Butter
        Box(
            Modifier.fillMaxSize().background(Palette.NightDeep).drawBehind {
                val at = Offset(size.width / 2f, size.height * 0.56f)
                val far = size.minDimension * 0.9f
                if (light > 0f) drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.26f * light), Color.Transparent), at, far), far, at)
            }.swallowTaps(),
            contentAlignment = Alignment.Center,
        ) {
            if (party != null && !Motion.still) Burst(party, party.game.key.hashCode() + party.halves, big = party.halves >= 8)
            Column(Modifier.padding(24.dp).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(132.dp).clip(RoundedCornerShape(24.dp))) { GameArt(g, told = true) }
                Text(
                    g.title, Modifier.widthIn(max = 520.dp), style = MaterialTheme.typography.titleLarge.forNames(), textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Stars(halves, 64.dp, onPick = if (e != null) { n -> RatingUi.show(n) } else null)
                Text(
                    RatingUi.words(halves) ?: Tx.s(R.string.screens_rating_none), style = MaterialTheme.typography.titleMedium,
                    color = if (halves == 0) Palette.Muted else Palette.Butter, maxLines = 1,
                )
            }
        }
    }
}

/** Little stars in the theme's colours flying out from the middle and falling away, once for each [party]; [big] has more of them. */
@Composable
internal fun Burst(party: Any, seed: Int, big: Boolean) {
    val at = remember(party) { Animatable(0f) }
    LaunchedEffect(party) { at.animateTo(1f, tween(1500, easing = LinearEasing)) }
    val colors: List<Color> = Palette.accents
    val bits = remember(party) {
        val rnd = kotlin.random.Random(seed)
        List(if (big) 56 else 26) { floatArrayOf(rnd.nextFloat() * 2f * PI.toFloat(), 0.35f + rnd.nextFloat() * 0.65f, 7f + rnd.nextFloat() * 11f, rnd.nextFloat() * 360f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = at.value
        if (t <= 0f || t >= 1f) return@Canvas
        val out = 1f - (1f - t) * (1f - t) * (1f - t)
        val from = Offset(size.width / 2f, size.height * 0.45f)
        bits.forEachIndexed { i, b ->
            val far = size.minDimension * 0.75f * b[1] * out
            val x = from.x + cos(b[0]) * far * 1.3f
            val y = from.y + sin(b[0]) * far + size.height * 0.3f * t * t
            val s = b[2] * density
            withTransform({ translate(x - s / 2, y - s / 2); rotate(b[3] + 240f * t, Offset(s / 2, s / 2)) }) {
                drawPath(starPath(s), colors[i % colors.size], alpha = (1f - t) * (1f - t * 0.3f))
            }
        }
    }
}
