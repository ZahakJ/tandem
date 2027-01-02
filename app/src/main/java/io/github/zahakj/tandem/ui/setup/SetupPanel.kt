package io.github.zahakj.tandem.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.access.OneYes
import io.github.zahakj.tandem.ui.OneYesAsk
import io.github.zahakj.tandem.EmulatorApp
import io.github.zahakj.tandem.Fit
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.LaunchBoxDb
import io.github.zahakj.tandem.monitor.Maker
import io.github.zahakj.tandem.monitor.PanelChoice
import io.github.zahakj.tandem.ui.KeyedContent
import io.github.zahakj.tandem.ui.Answer
import io.github.zahakj.tandem.ui.AnswerInk
import io.github.zahakj.tandem.ui.AnswerRows
import io.github.zahakj.tandem.ui.AccessWin
import io.github.zahakj.tandem.ui.CocoonSetup
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.allows
import io.github.zahakj.tandem.ui.LayoutPreview
import io.github.zahakj.tandem.ui.PanelScene
import io.github.zahakj.tandem.ui.Prompts
import io.github.zahakj.tandem.ui.SystemsIcon
import io.github.zahakj.tandem.ui.emulatorAnswer
import io.github.zahakj.tandem.ui.emulatorWhy
import io.github.zahakj.tandem.ui.ThemeSpec
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.panelName
import io.github.zahakj.tandem.ui.whatsnew.Tint
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.testTag

/*
 * The question: on the lower screen, or beside the home on one. A picture under the light of the hinge, the question
 * in plain words, its answers as rows the whole width, and what the other buttons do. All of it is drawn from one
 * [Asked], so the question that leaves keeps its words while the next one comes in.
 */

/** The setup has one look of its own, whatever theme is being tried on. */
internal val SetupInk = AnswerInk(Color(0xFFF6F3FF), Color(0xFFAEA9C9), Color(0xFF3E3B49), Color(0xFF8EECC8), Color(0xFFB8A8FF))
private val Night = Color(0xFF13121C)

private enum class Shown(val top: Long, val low: Long) {
    Games(0xFF2B2466, 0xFF17152E), Cocoon(0xFF5E4430, 0xFF241812), Plain(0xFF24213A, 0xFF17152A), Covers(0xFF5E2444, 0xFF24101F),
    Sleepers(0xFF5A3F1E, 0xFF241812), Emulators(0xFF5A3F1E, 0xFF1C1620), Pausing(0xFF14564E, 0xFF0A2422), Panel(0xFF1F4C82, 0xFF102238), HomeScreen(0xFF6A3A52, 0xFF2A1A30);

    /** Nothing stands over the words: the rows need the room. */
    val bare: Boolean get() = this == Plain || this == Emulators || this == Pausing
}

private class Asked(
    /** Another question comes in as a page; the same one changes in place. */
    val key: String,
    val shown: Shown, val title: String, val line: String?, val answers: List<Answer>, val at: Int, val pressed: Boolean,
    /** The last answer stands under the list by itself (Download). */
    val apart: Boolean = false, val skip: Boolean = false, val home: HomeAsked? = null,
    /** What a yes is good for, under the words; those not [Won.given] by the highlighted answer stand back. */
    val wins: List<Won> = emptyList(),
    /** What else a yes allows, in a line under them, by the highlighted answer; the tallest keeps the room. */
    val also: List<String> = emptyList(),
    /** The whole list in place of the answers, read down to this row. */
    val reading: Int? = null,
    /** Where its answers ask for more room ([Tight]); null: it has none to give. */
    val fit: String? = null,
    /** The last of its steps: a smaller title, and everything over the answers closer. */
    val close: Boolean = false,
) {
    /** The part of a small screen that stays free over it. */
    val band = SetupSplit.bandOf(Setup.step)
}

private class Won(val win: AccessWin, val given: Boolean)

private class HomeAsked(val row: Int, val layout: Int, val theme: Int)

/**
 * How far the question of device access draws together, for each place, language and size of words: every answer stands
 * whole, the no as well as the yes. First it goes without its lead and with its rows closer, then without the answers'
 * second lines, which the words over them say too, then with a smaller title and less air. The answers keep their size.
 * What is still too long scrolls, and says so. The words wait until it is [known] how far: nobody sees them draw together.
 */
internal object Tight {
    const val MOST = 3
    val of = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    val known = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
}

@Composable
private fun asked(): Asked? {
    val s = Setup
    val step = s.step ?: return null
    val at = s.at
    val p = s.pressed
    val notNow = Answer(Tx.s(R.string.start_not_now))
    fun ask(shown: Shown, title: Int, line: String?, vararg yes: String, key: String = step.name) = Asked(key, shown, Tx.s(title), line, yes.map { Answer(it) } + notNow, at, p)
    return when (step) {
        Setup.Step.Files -> ask(Shown.Games, R.string.start_files, Tx.s(R.string.start_files_line), Tx.s(R.string.start_allow))
        Setup.Step.Folder ->
            if (s.hasRoms) Asked(step.name, Shown.Games, Tx.s(R.string.start_folder, "ROMs"), Tx.s(R.string.start_folder_line), listOf(Answer(Tx.s(R.string.start_folder_use)), Answer(Tx.s(R.string.start_folder_other))), at, p, skip = true) // tx-ok: a folder's name
            else Asked(step.name, Shown.Games, Tx.s(R.string.start_folder_none), Tx.s(R.string.start_folder_none_line), listOf(Answer(Tx.s(R.string.start_folder_choose))), at, p, skip = true)
        Setup.Step.Cocoon -> {
            val c = s.cocoon
            val also = Tx.s(R.string.start_cocoon_also)
            val no = Answer(Tx.s(R.string.start_no_thanks))
            if (c?.backup != null) Asked(step.name, Shown.Cocoon, Tx.s(R.string.start_cocoon), Tx.s(R.string.start_cocoon_line, CocoonSetup.backupDate(c.backup)) + " " + also, listOf(Answer(Tx.s(if (CocoonSetup.busy) R.string.start_cocoon_busy else R.string.start_cocoon_yes)), no), at, p)
            else Asked(step.name, Shown.Cocoon, Tx.s(R.string.start_cocoon_theme), also, listOf(Answer(Tx.s(R.string.start_cocoon_wear, c?.pack?.name.orEmpty())), no), at, p)
        }
        Setup.Step.Home -> Asked(step.name, Shown.Plain, Tx.s(R.string.start_home), null, emptyList(), 0, p, home = HomeAsked(s.row, s.layout, s.theme))
        Setup.Step.Covers -> ask(Shown.Covers, R.string.start_covers, Tx.s(R.string.start_covers_line, Tx.size(LaunchBoxDb.APPROX_MB * 1_000_000L)), Tx.s(R.string.start_download))
        Setup.Step.Emulators -> askedEmulators(at, p)
        Setup.Step.Resume -> if (s.reading != null) Asked("full", Shown.Pausing, Tx.s(R.string.settings_access_offer_title), Tx.s(R.string.settings_access_ask_off), emptyList(), 0, false, reading = s.reading) else {
            val shizuku = if (s.shizukuToo) listOf(Answer(Tx.s(R.string.start_use_shizuku), detail = Tx.s(R.string.start_resume_more_shizuku))) else emptyList()
            val allow = Answer(Tx.s(R.string.start_allow), detail = Tx.s(if (s.ownAccess) R.string.start_resume_more else R.string.start_resume_more_shizuku))
            val ayn = s.maker == Maker.Ayn
            // The rows stay where they are as the highlight goes on to Shizuku: what it hasn't got is only dimmed.
            val now = AccessWin.of(s.ownAccess && !(s.shizukuToo && at == 1), ayn)
            val wins = AccessWin.of(s.ownAccess, ayn).map { w -> val it = if (w == AccessWin.Pause && w !in now) AccessWin.Resume else w; Won(it, it in now) }
            val more = Tx.s(R.string.start_resume_also); val moreShizuku = Tx.s(R.string.start_resume_also_shizuku)
            val also = if (!s.ownAccess) listOf(moreShizuku) else if (!s.shizukuToo) listOf(more) else if (at == 1) listOf(moreShizuku, more) else listOf(more, moreShizuku)
            val here = androidx.compose.ui.platform.LocalConfiguration.current; val d = LocalDensity.current
            val fit = listOf(here.screenWidthDp, here.screenHeightDp, d.density, d.fontScale, io.github.zahakj.tandem.Lang.revision.intValue, s.ownAccess, s.shizukuToo, ayn).joinToString()
            // With three answers it begins there.
            val drawn = Tight.of[fit] ?: if (s.shizukuToo) 1 else 0
            val answers = (listOf(allow) + shizuku + notNow).map { if (drawn < 2) it else Answer(it.label) }
            Asked(step.name, Shown.Pausing, Tx.s(R.string.start_resume), if (drawn > 0) null else Tx.s(R.string.start_resume_line), answers, at, p, wins = wins, also = also, fit = fit, close = drawn == Tight.MOST)
        }
        Setup.Step.Panel -> Asked(
            step.name, Shown.Panel, Tx.s(R.string.start_panel), OneYesAsk.said(OneYes.Need.Keys, OneYes.Need.Overlay) ?: Tx.s(if (s.maker == Maker.Ayn) R.string.start_panel_line_ayn else R.string.start_panel_line),
            s.panels().map { Answer(panelName(it, s.maker)) }, at, p, skip = true,
        )
        Setup.Step.HomeScreen -> ask(Shown.HomeScreen, R.string.start_homescreen, Tx.s(R.string.start_homescreen_line), Tx.s(R.string.start_homescreen_yes))
    }
}

private fun askedEmulators(at: Int, pressed: Boolean): Asked {
    val s = Setup
    val rows = s.rows()
    if (s.allowing) return Asked("allow", Shown.Emulators, Tx.s(R.string.start_apps_allow), Tx.s(R.string.start_apps_allow_line), listOf(Answer(Tx.s(R.string.start_allow)), Answer(Tx.s(R.string.start_not_now))), at, pressed)
    val open = s.choosing
    if (open != null) {
        val r = rows.getOrNull(open)
        val now = s.placeOf(open)
        val list = r?.options.orEmpty().mapIndexed { i, a -> Answer(a.name, note = sizeOf(a), detail = emulatorWhy(a, s.fit(a)), ticked = i == now) } +
            Answer(Tx.s(R.string.start_none), detail = Tx.s(R.string.start_none_line), ticked = now == r?.options?.size)
        return Asked("which", Shown.Emulators, r?.systems.orEmpty().let { l -> Tx.list(l) { it.name } }, Tx.s(R.string.start_which), list, at, pressed)
    }
    if (s.others.isNotEmpty()) return Asked(
        "others", Shown.Emulators, Tx.s(R.string.start_others), Tx.s(R.string.start_others_line),
        s.others.map { Answer(it.app.name, note = Tx.s(R.string.start_page)) } + Answer(Tx.s(R.string.start_go_on)), at, pressed,
    )
    if (rows.isEmpty()) return Asked("Emulators", Shown.Games, Tx.s(R.string.start_emus), Tx.s(R.string.start_emus_wait), listOf(Answer(Tx.s(R.string.start_not_now))), at, pressed)
    val seen = HashSet<String>()
    val list = rows.map { r ->
        val a = s.chosenFor(r)
        val first = a == null || seen.add(a.id)
        emulatorAnswer(r, a, a?.let(s::fit) ?: Fit.Good, first, a?.let(::sizeOf))
    }
    val want = s.wanted()
    val bytes = want.sumOf { s.bytes(it.app) }
    val size = bytes.takeIf { it > 0 }?.let { Tx.size(it) }
    val line = when {
        want.isEmpty() -> Tx.s(R.string.start_none_line)
        want.size == 1 && size != null -> Tx.s(R.string.start_emus_one, want[0].app.name, size)
        size == null -> Tx.s(R.string.start_emus_makers)
        else -> Tx.s(R.string.start_emus_many, size)
    }
    val last = if (want.isEmpty()) Answer(Tx.s(R.string.start_go_on)) else Answer(Tx.s(R.string.start_download), Tx.p(R.plurals.start_apps, want.size), quiet = true)
    val shown = if (rows.size == 1 && rows[0].systems.size <= 3) Shown.Sleepers else Shown.Emulators
    return Asked("Emulators", shown, Tx.s(R.string.start_emus), line, list + last, at, pressed, apart = true, skip = true)
}

/** Its size as the maker's file was checked; nothing where it isn't known. */
private fun sizeOf(a: EmulatorApp): String? = Setup.bytes(a).takeIf { it > 0 }?.let { Tx.size(it) }

/** How the question lies on its place. */
internal enum class Lie { Screen, Beside, Whole }

/** The question over the whole of this place. */
@Composable
internal fun SetupPanel(lie: Lie, modifier: Modifier = Modifier) {
    // Once the setup is over, its last question stays for its way out.
    val last = remember { arrayOfNulls<Asked>(1) }
    val now = asked()?.also { last[0] = it } ?: last[0] ?: return
    val step = lastStep()
    val ctx = LocalContext.current
    val still = Opening.still
    val hue = tween<Color>(if (still) 0 else 320, easing = Travel)
    val top = animateColorAsState(Color(now.shown.top), hue, label = "hue")
    val low = animateColorAsState(Color(now.shown.low), hue, label = "hue-low")
    val light = animateFloatAsState(if (now.shown == Shown.Games && step == Setup.Step.Folder) 0.8f else 0.5f, tween(if (still) 0 else 400), label = "hinge")
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds().pointerInput(Unit) { detectTapGestures { } }) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        // A design unit: a 1080th of the height; on a small screen the words are larger for it.
        val u = when (lie) {
            Lie.Screen -> minOf(w / 1240f, h / 1080f)
            Lie.Beside -> h / 1080f
            Lie.Whole -> minOf(h / 1080f * 0.9f, w / 1100f)
        }
        val scene = when (lie) { Lie.Screen -> SCENE_H * u; Lie.Beside -> SCENE_H * w / SCENE_W; Lie.Whole -> h * 0.33f }
        // On a small screen the question starts under the band of the home, or at the top.
        fun bandOf(step: Setup.Step?) = if (lie == Lie.Whole) SetupSplit.bandOf(step) * h else 0f
        val band = animateFloatAsState(bandOf(step), tween(if (still) 0 else 320, easing = Travel), label = "band")
        // Three answers stand whole, under a smaller picture.
        fun sceneOf(of: Shown) = if (of == Shown.Panel) scene * (if (lie == Lie.Screen) 0.72f else 0.84f) else scene
        fun d(px: Float): Dp = with(density) { (px * u).toDp() }
        fun px(px: Float): Dp = with(density) { px.toDp() }
        Box(Modifier.fillMaxSize().drawBehind { val b = band.value; drawRect(Brush.verticalGradient(0f to top.value, ((scene + 40 * u) / h).coerceIn(0.05f, 0.9f) to low.value, ((scene + 240 * u) / h).coerceIn(0.1f, 1f) to Night, startY = b, endY = b + h), Offset(0f, b), Size(size.width, size.height - b)) })
        // The pictures: each stands under the light of the hinge. Left to right in every language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // A frame after the words: neither then has the other's work in its frame.
            var shown by remember { mutableStateOf(now.shown) }
            LaunchedEffect(now.shown) { withFrameNanos { }; shown = now.shown }
            AnimatedContent(
                shown, Modifier.fillMaxWidth().height(px(scene)), label = "picture",
                transitionSpec = {
                    val by = (24 * u).toInt()
                    if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                    else if (targetState.bare) EnterTransition.None togetherWith (fadeOut(tween(130, easing = Go)) + slideOutVertically(tween(130, easing = Go)) { -by })
                    else (fadeIn(tween(280, 120, Arrive)) + slideInVertically(tween(280, 120, Arrive)) { -by }) togetherWith (fadeOut(tween(160, easing = Go)) + slideOutVertically(tween(160, easing = Go)) { by })
                },
            ) { if (it != Shown.Games || lie != Lie.Whole) Box(Modifier.fillMaxWidth().height(px(sceneOf(it)))) { Picture(it, sceneOf(it), w) } }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = band.value }) { Hinge(lie) { light.value } }
        val side = when (lie) { Lie.Screen -> 64f; Lie.Beside -> 44f; Lie.Whole -> 30f }
        KeyedContent(
            now, Modifier.fillMaxSize(), label = "question", contentKey = { it.key },
            transitionSpec = { (if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120)) else fadeIn(tween(60, 100)) togetherWith fadeOut(tween(100, easing = Go))) },
        ) { q ->
            val over = if (lie == Lie.Whole && (q.shown.bare || q.shown == Shown.Games)) q.band * h + 26f * u else if (q.shown.bare) 44f * u else sceneOf(q.shown) + (if (lie == Lie.Screen) 0f else 6f) * u
            val current = q.key == now.key
            // The room at the sides is inside what fades, or a fade would cut the ring that reaches into it.
            Column(Modifier.fillMaxSize().padding(horizontal = d(side)).padding(top = px(over), bottom = d(if (lie == Lie.Whole) 22f else if (q.close) 28f else 40f)), verticalArrangement = Arrangement.SpaceBetween) {
                // Without a picture the words stand where the last one was: they wait until it is gone.
                val wait = if (q.shown.bare) 200f else 120f
                val all = 360f + wait
                val arrive = remember { Animatable(if (still || Setup.pressed) 1f else 0f) }
                val sized = q.fit == null || q.reading != null || Tight.known[q.fit] == true
                val shown by androidx.compose.runtime.rememberUpdatedState(sized)
                LaunchedEffect(Unit) { Opening.uncovers(arrive); if (!shown) androidx.compose.runtime.snapshotFlow { shown }.first { it }; if (arrive.value < 1f) arrive.animateTo(1f, tween(all.toInt(), easing = LinearEasing)) }
                // Whatever happens, the question is there to be read.
                if (!sized) LaunchedEffect(q.fit) { kotlinx.coroutines.delay(500); q.fit?.let { Tight.known[it] = true } }
                fun up(i: Int) = Modifier.roomFor(d(22f)).graphicsLayer {
                    val e = Arrive.transform(((arrive.value * all - wait - i * 40f) / 220f).coerceIn(0f, 1f))
                    alpha = if (shown) e else 0f; translationY = (1f - e) * 16f * u * (if (Setup.way < 0) -1 else 1)
                }.padding(d(22f))
                Column {
                    Words(q, lie, u, ::up)
                    if (q.wins.isNotEmpty()) Wins(q.wins, q.line == null, q.close, lie, u, w / u - 2 * side, up(1))
                    if (q.also.isNotEmpty()) Also(q.also, q.line == null, q.close, lie, u, up(1))
                }
                var more by remember { mutableStateOf(Setup.pressed || still) }
                if (!more) LaunchedEffect(Unit) { repeat(2) { withFrameNanos { } }; more = true }
                if (!more) Spacer(Modifier.weight(1f))
                else if (q.home != null) HomeRows(q.home, lie, u, w - 2 * side * u, Modifier.weight(1f).then(up(2)))
                else if (q.reading != null) Full(q.reading, lie, u, Modifier.weight(1f).padding(top = d(14f)).then(up(2)))
                else Answers(q, lie, u, Modifier.weight(1f, fill = false).padding(vertical = d(if (q.close) 2f else 14f)).then(up(2))) { if (current) Setup.take(ctx, it) }
                Hints(q, u, lie, up(3))
            }
        }
    }
}

/** Its place stays as it is, but what follows is [by] larger on every side: a layer that fades cuts whatever reaches over its edge. */
private fun Modifier.roomFor(by: Dp): Modifier = layout { m, c ->
    val o = by.roundToPx()
    fun Int.more() = if (this == Constraints.Infinity) this else this + 2 * o
    val p = m.measure(Constraints(c.minWidth.more(), c.maxWidth.more(), c.minHeight.more(), c.maxHeight.more()))
    layout(p.width - 2 * o, p.height - 2 * o) { p.place(-o, -o) }
}

/** The step, and the last one once the setup is over. */
@Composable
private fun lastStep(): Setup.Step? {
    val last = remember { arrayOfNulls<Setup.Step>(1) }
    Setup.step?.let { last[0] = it }
    return last[0]
}

@Composable
private fun Picture(shown: Shown, h: Float, w: Float) {
    if (shown.bare) return
    val density = LocalDensity.current
    val u = minOf(w / SCENE_W, h / SCENE_H)
    val shelf = if (shown == Shown.Games) rememberShelf() else null
    val open = lastStep() != Setup.Step.Files
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(with(density) { Modifier.requiredSize((SCENE_W * u).toDp(), (SCENE_H * u).toDp()) }) {
            when (shown) {
                Shown.Games -> FolderPicture(u, open, shelf?.reading == true, shelf?.items.orEmpty().filter { it.count > 0 }.map { it.system })
                Shown.Cocoon -> HomePicture(u)
                Shown.Covers -> CoversPicture(u)
                Shown.Sleepers -> SleepersPicture(u, Setup.rows().firstOrNull()?.systems.orEmpty().take(3))
                // On its way out it keeps the one it showed: the highlight is the next question's by then.
                Shown.Panel -> rememberPanel()?.let { c ->
                    AnimatedContent(c, Modifier.align(Alignment.TopCenter).offset(y = with(density) { (24 * u).toDp() }), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) }, label = "panel") {
                        Box(with(density) { Modifier.size((620 * u).toDp(), (280 * u).toDp()) }.clip(RoundedCornerShape(with(density) { (30 * u).toDp() }))) {
                            // Drawn at the picture's own scale, so its words are whole at any size.
                            CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(2.9f * u, 1f)) { PanelScene(it, Setup.maker?.label.orEmpty()) }
                        }
                    }
                }
                Shown.HomeScreen -> HandheldPicture(u, !io.github.zahakj.tandem.ui.ScreenRoles.oneScreen)
                else -> Unit
            }
        }
    }
}

@Composable
private fun rememberPanel(): PanelChoice? {
    val last = remember { mutableStateOf(Setup.panels().getOrNull(Setup.at)) }
    if (Setup.step == Setup.Step.Panel) Setup.panels().getOrNull(Setup.at)?.let { if (last.value != it) last.value = it }
    return last.value
}

/** The light of the hinge along the question's edge: the top, or on one screen the side the home is on. */
@Composable
private fun Hinge(lie: Lie, k: () -> Float) = Box(
    Modifier.fillMaxSize().drawBehind {
        val a = k()
        val mint = Color(0xFFBFF5E2)
        fun DrawScope.line(from: Offset, to: Offset, wide: Float) = drawLine(
            Brush.linearGradient(listOf(Color.Transparent, Color(0xFFB8A8FF), Color.White, Color(0xFF9AD8FF), Color.Transparent), from, to), from, to, wide, alpha = (a * 1.5f).coerceAtMost(1f),
        )
        if (lie == Lie.Beside) {
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width else 0f
            val wide = size.height * 0.09f
            drawRect(Brush.horizontalGradient(listOf(mint.copy(alpha = 0.16f * a), Color.Transparent), x, if (x > 0) x - wide else wide), Offset(if (x > 0) x - wide else 0f, 0f), Size(wide, size.height), blendMode = BlendMode.Screen)
            line(Offset(x, 0f), Offset(x, size.height), 5f)
        } else {
            val c = Offset(size.width / 2, 0f)
            val r = size.width * 0.5f
            drawContext.canvas.save()
            drawContext.transform.scale(1f, 0.26f, Offset.Zero)
            drawCircle(Brush.radialGradient(listOf(mint.copy(alpha = 0.42f * a), Color(0xFF9AD8FF).copy(alpha = 0.14f * a), Color.Transparent), c, r), r, c, blendMode = BlendMode.Screen)
            drawContext.canvas.restore()
            line(Offset(0f, 1f), Offset(size.width, 1f), 4f)
        }
    },
)

@Composable
private fun Words(q: Asked, lie: Lie, u: Float, up: (Int) -> Modifier) {
    val density = LocalDensity.current
    fun d(px: Float): Dp = with(density) { (px * u).toDp() }
    Column {
        if (q.key != "which" && q.key != "others" && q.key != "allow" && q.key != "full") Dashes(u) else if (q.key == "which") remember { Setup.choosing?.let { Setup.rows().getOrNull(it) } }?.let { SystemsIcon(it.systems, d(96f)) }
        Spacer(Modifier.height(d(if (q.close) 10f else 18f)))
        Text(q.title, up(0).semantics { heading() }, style = words(u, if (q.close) (if (lie == Lie.Screen) 50f else 44f) else if (lie == Lie.Screen) 62f else if (lie == Lie.Beside) 58f else 52f, FontWeight.Black), color = SetupInk.text)
        if (q.line != null) Text(q.line, up(1).padding(top = d(10f)), style = words(u, if (lie == Lie.Screen) 38f else 34f, FontWeight.SemiBold).let { it.copy(lineHeight = it.fontSize * 1.3f) }, color = SetupInk.muted)
    }
}

/** In the setup's own look, whatever theme is being tried on. */
private fun light(t: Tint) = when (t) { Tint.Peach -> Color(0xFFFFB59A); Tint.Mint -> SetupInk.mint; Tint.Lavender -> SetupInk.lead; Tint.Sky -> Color(0xFF9AD8FF); Tint.Butter -> Color(0xFFFFDD8A) }

/** What a yes is good for: a picture and a few words each, beside each other in twos where a line has the room ([wide], in design units). */
@Composable
private fun Wins(wins: List<Won>, tight: Boolean, close: Boolean, lie: Lie, u: Float, wide: Float, modifier: Modifier) {
    val density = LocalDensity.current
    fun d(px: Float): Dp = with(density) { (px * u).toDp() }
    val two = wide >= 860f
    val large = lie == Lie.Screen && !tight
    val chip = if (large) 68f else if (close) (if (two) 44f else 34f) else if (two) (if (tight) 52f else 58f) else if (tight) 40f else 46f
    Column(modifier.padding(top = d(if (large) 24f else if (close) 10f else 14f)), Arrangement.spacedBy(d(if (large) 20f else if (close) 5f else if (tight) 7f else 10f))) {
        for (line in wins.chunked(if (two) 2 else 1)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(d(24f)), Alignment.CenterVertically) {
            for (w in line) Row(Modifier.weight(1f).graphicsLayer { alpha = if (w.given) 1f else 0.32f }, Arrangement.spacedBy(d(18f)), Alignment.CenterVertically) {
                GlyphChip(w.win.glyph, light(w.win.tint), d(chip))
                Text(Tx.s(w.win.words), Modifier.weight(1f), style = words(u, if (large) 34f else if (tight) 28f else 31f, FontWeight.Bold), color = SetupInk.text)
            }
            if (two && line.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** The first of [lines], in the room the longest of them takes: the answers under it stay where they are. */
@Composable
private fun Also(lines: List<String>, tight: Boolean, close: Boolean, lie: Lie, u: Float, modifier: Modifier) {
    val density = LocalDensity.current
    val style = words(u, if (lie == Lie.Screen && !tight) 30f else 27f, FontWeight.SemiBold).let { it.copy(lineHeight = it.fontSize * if (close) 1.16f else 1.25f) }
    Box(modifier.padding(top = with(density) { ((if (close) 7f else if (tight) 10f else 16f) * u).toDp() })) {
        lines.forEachIndexed { i, s -> Text(s, if (i == 0) Modifier else Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { }, style = style, color = SetupInk.muted) }
    }
}

/** Everything the handheld's own access allows, as the question in Settings has it; up and down read on where it is longer than the screen. */
@Composable
private fun Full(at: Int, lie: Lie, u: Float, modifier: Modifier) {
    val density = LocalDensity.current
    fun d(px: Float): Dp = with(density) { (px * u).toDp() }
    val large = lie == Lie.Screen
    val scroll = rememberScrollState()
    Follow(scroll, at, allows.size)
    Column(modifier.fillMaxWidth().fading(scroll).verticalScroll(scroll), Arrangement.spacedBy(d(if (large) 22f else 16f))) {
        for ((glyph, tint, said) in allows) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(d(22f)), Alignment.CenterVertically) {
            GlyphChip(glyph, light(tint), d(if (large) 68f else 56f))
            Column(Modifier.weight(1f)) {
                Text(Tx.s(said.first), style = words(u, if (large) 34f else 30f, FontWeight.Bold), color = SetupInk.text)
                Text(Tx.s(said.second), style = words(u, if (large) 29f else 27f, FontWeight.SemiBold).let { it.copy(lineHeight = it.fontSize * 1.25f) }, color = SetupInk.muted)
            }
        }
    }
}

/** A dash for each question, a long one for this: it slides on with them. */
@Composable
private fun Dashes(u: Float) {
    val density = LocalDensity.current
    val last = remember { arrayOf(Setup.dots) }
    if (Setup.step != null) last[0] = Setup.dots
    val dots = last[0]
    val at = dots.indexOf(lastStep()?.dot)
    val said = Tx.s(R.string.start_step, at + 1, dots.size)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(with(density) { (12 * u).toDp() })) {
        dots.forEachIndexed { i, _ ->
            val wide by animateDpAsState(with(density) { ((if (i == at) 58 else 22) * u).toDp() }, tween(if (Opening.still) 0 else 200, easing = Travel), label = "dash")
            Box(Modifier.size(wide, with(density) { (8 * u).toDp() }).drawBehind { drawRoundRect(Color.White.copy(alpha = if (i <= at) 1f else 0.35f), cornerRadius = CornerRadius(size.height / 2)) })
        }
    }
}

@Composable
private fun Answers(q: Asked, lie: Lie, u: Float, modifier: Modifier, onPick: (Int) -> Unit) {
    val density = LocalDensity.current
    // A row is 128 high on a screen of its own, less on a shared one.
    val scale = 128f * u / 49f / density.density
    val high = if (lie == Lie.Screen) 49.dp else if (lie == Lie.Beside) 43.dp else 40.dp
    val narrow = lie == Lie.Beside && q.apart
    if (!q.apart) {
        val scroll = rememberScrollState()
        Follow(scroll, q.at, q.answers.size)
        // An answer that puts its second line away leaves the room there: the rows stay where they are, and the highlight on its way is not cut off.
        val drawn = if (q.fit == null) 0 else Tight.of[q.fit] ?: if (q.line == null) 1 else 0
        val room = remember(q.key, u, lie, drawn) { intArrayOf(0) }
        if (q.fit != null) LaunchedEffect(q.fit, drawn) {
            withFrameNanos { }
            val over = androidx.compose.runtime.snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
            if (drawn == Tight.MOST || over == 0) Tight.known[q.fit] = true
            if (drawn == Tight.MOST) return@LaunchedEffect
            androidx.compose.runtime.snapshotFlow { scroll.maxValue }.first { it in 1 until Int.MAX_VALUE }
            Tight.of[q.fit] = drawn + 1
        }
        Column(modifier) {
            Box(Modifier.weight(1f, fill = false).fading(scroll)) { AnswerRows(q.answers, q.at, Modifier.keeps(room).verticalScroll(scroll).padding(4.dp), q.pressed, scale, high, ink = SetupInk, still = Opening.still, onPick = onPick) }
            if (drawn == Tight.MOST && scroll.maxValue in 1 until Int.MAX_VALUE) {
                val under = if (scroll.value >= scroll.maxValue) 0 else (q.answers.size - 1 - q.at).coerceAtLeast(1)
                Text(
                    if (under > 0) Tx.p(R.plurals.start_more_below, under) else "", Modifier.fillMaxWidth().testTag("setup-more"),
                    style = words(u, 30f, FontWeight.Bold).copy(textAlign = TextAlign.Center), color = SetupInk.muted, maxLines = 1,
                )
            }
        }
        return
    }
    val rows = q.answers.dropLast(1)
    val scroll = rememberScrollState()
    // On the button under it the list stays as it is: it starts at its top.
    if (q.at < rows.size) Follow(scroll, q.at, rows.size, whole = true)
    // How high all rows are together: where they don't all fit, as many as fit whole are seen.
    val all = remember(q.key) { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(with(density) { (6 * u).toDp() })) {
        Box(Modifier.weight(1f, fill = false).layout { m, c ->
            val one = all.intValue / rows.size.coerceAtLeast(1)
            val high = if (c.hasBoundedHeight && one > 0 && all.intValue > c.maxHeight) (c.maxHeight / one).coerceAtLeast(1) * one else c.maxHeight
            val p = m.measure(c.copy(minHeight = 0, maxHeight = high.coerceAtMost(c.maxHeight)))
            layout(p.width, p.height) { p.place(0, 0) }
        }) {
            AnswerRows(rows, if (q.at < rows.size) q.at else -1, Modifier.verticalScroll(scroll).onSizeChanged { all.intValue = it.height }.padding(4.dp), q.pressed, scale, high * 0.88f, narrow, SetupInk, Opening.still, onPick = onPick)
        }
        val under = if (scroll.maxValue <= 0) 0 else ((scroll.maxValue - scroll.value).toFloat() / (scroll.maxValue + scroll.viewportSize) * rows.size + 0.6f).toInt()
        if (scroll.maxValue > 0) Text(
            if (under > 0) Tx.p(R.plurals.start_more_below, under) else "", Modifier.fillMaxWidth(),
            style = words(u, 30f, FontWeight.Bold).copy(textAlign = TextAlign.Center), color = SetupInk.muted, maxLines = 1,
        )
        // Half a screen has no room for how many, and the rows above show which.
        AnswerRows(listOf(q.answers.last().let { if (narrow) Answer(it.label) else it }), if (q.at >= rows.size) 0 else -1, Modifier.padding(horizontal = 4.dp), q.pressed, scale, high, false, SetupInk, Opening.still) { onPick(rows.size) }
    }
}

/** As high as it has ever been ([room]), as far as there is place. */
private fun Modifier.keeps(room: IntArray): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = room[0].coerceIn(c.minHeight, c.maxHeight)))
    room[0] = maxOf(room[0], p.height)
    layout(p.width, p.height) { p.place(0, 0) }
}

/** Keeps the highlighted row of [n] in sight: as far down the list as it is in it. */
@Composable
private fun Follow(scroll: ScrollState, at: Int, n: Int, whole: Boolean = false) {
    LaunchedEffect(at, scroll.maxValue) {
        if (scroll.maxValue <= 0 || scroll.maxValue == Int.MAX_VALUE || n < 2) return@LaunchedEffect
        val i = at.coerceIn(0, n - 1)
        // Rows as high as each other, and room for some of them: it stops where one begins.
        val out = if (whole) n - (scroll.viewportSize.toFloat() * n / (scroll.maxValue + scroll.viewportSize)).roundToInt() else 0
        val to = if (out > 0) scroll.maxValue * (i.toFloat() * out / (n - 1)).roundToInt() / out else scroll.maxValue * i / (n - 1)
        if (Opening.still) scroll.scrollTo(to) else scroll.animateScrollTo(to, tween(180, easing = Arrive))
    }
}

/** What goes on past the edge fades out there. */
private fun Modifier.fading(scroll: ScrollState): Modifier = graphicsLayer { compositingStrategy = if (scroll.maxValue in 1 until Int.MAX_VALUE) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
    drawContent()
    if (scroll.maxValue <= 0 || scroll.maxValue == Int.MAX_VALUE) return@drawWithContent
    val f = size.height * 0.12f
    if (scroll.value < scroll.maxValue) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - f, size.height), Offset(0f, size.height - f), Size(size.width, f), blendMode = BlendMode.DstIn)
    if (scroll.value > 0) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, f), size = Size(size.width, f), blendMode = BlendMode.DstIn)
}

// ---- layout and theme

/** The layouts and the themes, as large as the room under the title allows: beside the home on one screen in blocks. */
@Composable
private fun HomeRows(q: HomeAsked, lie: Lie, u: Float, w: Float, modifier: Modifier) {
    val density = LocalDensity.current
    fun d(px: Float): Dp = with(density) { (px * u).toDp() }
    val layouts = Setup.layouts
    val themes = Setup.themes
    val acrossL = if (lie == Lie.Beside) 2 else layouts.size
    val acrossT = if (lie == Lie.Beside) 3 else themes.size
    SideEffect { Setup.acrossLayouts = acrossL.coerceAtLeast(1); Setup.acrossThemes = acrossT.coerceAtLeast(1) }
    val named = lie != Lie.Whole
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val linesL = lines(layouts.size, acrossL)
        val linesT = lines(themes.size, acrossT)
        val gap = GAP * u
        val room = with(density) { maxHeight.toPx() } - (if (named) 2 * 58f * u else 0f) - gap * (linesL + linesT - 2) - (if (named) 74f else 100f) * u
        // A layout is drawn half as high again as a theme, and neither grows past what suits it.
        val part = room / (linesL * 1.45f + linesT)
        val highL = minOf(part * 1.45f, (w - gap * (acrossL - 1)) / acrossL / 1.12f)
        val highT = minOf(part, (w - gap * (acrossT - 1)) / acrossT / 0.86f)
        Column(Modifier.fillMaxSize().padding(top = d(26f), bottom = d(8f)), verticalArrangement = Arrangement.SpaceEvenly) {
            Block(Tx.s(R.string.start_layout).takeIf { named }, layouts.map { shortName(it) }, q.layout, q.row == 0, acrossL, highL, u, w, if (named) 30f else 42f, { Setup.pick(0, it) }) { i ->
                LayoutPreview(layouts[i].layout, Modifier.fillMaxSize(), rounded = false, sketch = true, theme = themes.getOrNull(q.theme))
            }
            Block(Tx.s(R.string.start_theme).takeIf { named }, themes.map { it.name }, q.theme, q.row == 1, acrossT, highT, u, w, if (!named) 34f else if (acrossT > 5) 25f else 28f, { Setup.pick(1, it) }) { i -> Swatch(themes[i]) }
        }
    }
}

/** What the kind of home is called, short enough for its card in every language. */
private fun shortName(p: io.github.zahakj.tandem.ui.LookPreset): String = when (p.layout) { "grid" -> Tx.s(R.string.start_layout_grid); "shelves" -> Tx.s(R.string.start_layout_shelves); else -> p.title }

private const val GAP = 16f
private fun lines(n: Int, across: Int) = ((n + across - 1) / across.coerceAtLeast(1)).coerceAtLeast(1)

/** Cards, [across] beside each other, the chosen one ringed; the ring slides to the next. */
@Composable
private fun Block(label: String?, names: List<String>, at: Int, focused: Boolean, across: Int, high: Float, u: Float, w: Float, text: Float, onPick: (Int) -> Unit, card: @Composable (Int) -> Unit) {
    val density = LocalDensity.current
    val gap = GAP * u
    val wide = (w - gap * (across - 1)) / across
    val slide = animateOffsetAsState(Offset((at % across).toFloat(), (at / across).toFloat()), tween(if (Opening.still) 0 else 120, easing = Arrive), label = "ring")
    val lit = animateFloatAsState(if (focused) 1f else 0.42f, tween(if (Opening.still) 0 else 120), label = "ring-lit")
    val rtl = isRtl
    fun d(px: Float): Dp = with(density) { px.toDp() }
    Column(verticalArrangement = Arrangement.spacedBy(d(12 * u))) {
        if (label != null) Text(label, style = words(u, 34f, FontWeight.ExtraBold), color = if (focused) SetupInk.text else SetupInk.muted)
        Column(
            Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                val x = (wide + gap) * slide.value.x
                val y = (high + gap) * slide.value.y
                val o = 6f * u
                val r = 22f * u
                drawRoundRect(SetupInk.text.copy(alpha = lit.value), Offset((if (rtl) size.width - x - wide else x) - o, y - o), Size(wide + 2 * o, high + 2 * o), CornerRadius(r + o), Stroke(5f * u))
            },
            verticalArrangement = Arrangement.spacedBy(d(gap)),
        ) {
            names.indices.chunked(across).forEach { line ->
                Row(Modifier.fillMaxWidth().height(d(high)), horizontalArrangement = Arrangement.spacedBy(d(gap))) {
                    for (i in line) key(i) {
                        val pick by rememberUpdatedState(onPick)
                        Column(
                            Modifier.width(d(wide)).fillMaxHeight().clip(RoundedCornerShape(d(22 * u))).drawBehind { drawRect(Color(0xFF211F2E)) }
                                .semantics(mergeDescendants = true) { role = Role.Button; selected = i == at; onClick(names[i]) { pick(i); true } }
                                .pointerInput(i) { detectTapGestures { pick(i) } },
                        ) {
                            Box(Modifier.fillMaxWidth().weight(1f)) { card(i) }
                            Text(
                                names[i], Modifier.fillMaxWidth().padding(horizontal = d(8 * u), vertical = d(6 * u)),
                                style = words(u, text, FontWeight.ExtraBold).copy(textAlign = TextAlign.Center), color = SetupInk.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A theme in small: its night and its colours. */
@Composable
private fun Swatch(t: ThemeSpec) = Box(
    Modifier.fillMaxSize().drawBehind {
        drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep)))
        val r = minOf(size.height * 0.15f, size.width * 0.1f)
        t.accents.take(3).forEachIndexed { i, c -> drawCircle(c, r, Offset(size.width / 2 + (i - 1) * r * 2.6f, size.height / 2)) }
    },
)

// ---- the buttons

@Composable
private fun Hints(q: Asked, u: Float, lie: Lie, modifier: Modifier) {
    val list = buildList<Triple<String, String, () -> Unit>> {
        val ctx = LocalContext.current
        if (q.home != null) add(Triple("A", Tx.s(R.string.start_ok)) { Setup.take(ctx) })
        add(Triple("B", Tx.s(R.string.common_back)) { Setup.back() })
        if (q.skip) add(Triple("Y", Tx.s(R.string.start_skip)) { Setup.skip() })
        if (Setup.canRead && q.key == Setup.Step.Resume.name) add(Triple("Y", Tx.s(R.string.start_resume_all)) { Setup.read() })
        if (q.key != "which") add(Triple("Start", Tx.s(R.string.start_later)) { Setup.later() })
    }
    // Shorter keys on a shared screen, where three stand in half the width.
    val s = if (lie == Lie.Screen) 60f else if (list.size > 2) 42f else 48f
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Smaller together where the words are longer or larger than the row: none is cut, none touches the next.
        val measure = androidx.compose.ui.text.rememberTextMeasurer()
        val need = list.sumOf { (key, label, _) ->
            val p = Prompts.of(key)
            val long = p.glyph.length > 1
            val glyph = if (long) measure.measure(p.glyph, words(u, s * LONG, FontWeight.Black)).size.width + s * 0.52f * u else 0f
            (maxOf(s * u, glyph) + s * 0.26f * u + measure.measure(label, words(u, s * 0.64f, FontWeight.ExtraBold), maxLines = 1).size.width).toDouble()
        }.toFloat() + (list.size - 1) * s * 0.5f * u
        val fit = s * (constraints.maxWidth / need).coerceIn(0.7f, 1f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { list.forEach { (key, label, run) -> Hint(key, label, u, fit, run) } }
    }
}

/** The letters of a key with a word on it ("Start"), of the key's height. */
private const val LONG = 0.5f

@Composable
private fun Hint(key: String, label: String, u: Float, s: Float, run: () -> Unit) {
    val density = LocalDensity.current
    fun d(px: Float): Dp = with(density) { (px * u).toDp() }
    val go by rememberUpdatedState(run)
    val p = Prompts.of(key)
    val color = p.color ?: when (key) { "A" -> SetupInk.mint; "Y" -> Color(0xFFFFE49A); else -> SetupInk.lead }
    val long = p.glyph.length > 1
    Row(
        Modifier.semantics(mergeDescendants = true) { role = Role.Button; onClick(label) { go(); true } }.pointerInput(key) { detectTapGestures { go() } }.padding(vertical = d(10f)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(s * 0.26f)),
    ) {
        Box(
            Modifier.height(d(s)).defaultMinSize(minWidth = d(s)).drawBehind { drawRoundRect(color, cornerRadius = CornerRadius(size.height * (if (long) 0.24f else 0.5f))) }.padding(horizontal = d(if (long) s * 0.26f else 0f)),
            contentAlignment = Alignment.Center,
        ) { Text(p.glyph, style = words(u, s * (if (long) LONG else 0.54f), FontWeight.Black), color = p.onColor ?: Night, maxLines = 1, softWrap = false) }
        Text(label, style = words(u, s * 0.64f, FontWeight.ExtraBold), color = SetupInk.text, maxLines = 1)
    }
}
