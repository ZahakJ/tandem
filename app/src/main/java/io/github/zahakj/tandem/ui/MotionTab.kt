package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.MoveSpec
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Whole
import kotlinx.coroutines.delay

/**
 * Motion, a tab of In game: five moments along the top, and for the one chosen the moves that can be put on it, each
 * a small film of two pages that plays while it is under the highlight. The bottom screen plays the same move at its
 * real size, again and again. "Your own" opens seven dials.
 */

internal fun momentName(moment: String): String = Tx.s(when (moment) {
    "game" -> R.string.bottom_motion_moment_game; "monitor" -> R.string.bottom_motion_moment_monitor
    "off" -> R.string.bottom_motion_moment_off; "wake" -> R.string.bottom_motion_moment_wake
    else -> R.string.bottom_motion_moment_pages
})

private fun aboutMove(id: String, spec: MoveSpec?): String = when (id) {
    BottomIds.MOVE_CLASSIC -> Tx.s(R.string.bottom_move_classic_about); Moves.GLIDE -> Tx.s(R.string.bottom_move_glide_about)
    Moves.CLAMSHELL -> Tx.s(R.string.bottom_move_clamshell_about); Moves.BLOOM -> Tx.s(R.string.bottom_move_bloom_about)
    Moves.DEAL -> Tx.s(R.string.bottom_move_deal_about); Moves.SHUTTER -> Tx.s(R.string.bottom_move_shutter_about)
    Moves.LIGHTS_OUT -> Tx.s(R.string.bottom_move_lightsout_about); Moves.NONE -> Tx.s(R.string.bottom_move_none_about)
    else -> spec?.let { listOf(dialWord(it.leaves), dialWord(it.arrives), dialWord(it.speed)).joinToString(" · ") }.orEmpty()
}

/** A dial's value in words. "middle" is the direction; the pieces' "from the middle" is asked for by [pieces]. */
internal fun dialWord(value: String, pieces: Boolean = false): String = Tx.s(when (value) {
    "slide" -> R.string.bottom_mv_slide; "fold" -> R.string.bottom_mv_fold; "shrink" -> R.string.bottom_mv_shrink; "blinds" -> R.string.bottom_mv_blinds
    "fade" -> R.string.bottom_mv_fade; "grow" -> R.string.bottom_mv_grow; "rise" -> R.string.bottom_mv_rise; "together" -> R.string.bottom_mv_together
    "onebyone" -> R.string.bottom_mv_onebyone; "middle" -> if (pieces) R.string.bottom_mv_middle_out else R.string.bottom_mv_middle
    "left" -> R.string.bottom_mv_left; "right" -> R.string.bottom_mv_right; "up" -> R.string.bottom_mv_up; "down" -> R.string.bottom_mv_down
    "tile" -> R.string.bottom_mv_tile; "snap" -> R.string.bottom_mv_snap; "quick" -> R.string.bottom_mv_quick; "calm" -> R.string.bottom_mv_calm
    "soft" -> R.string.bottom_mv_soft; "springy" -> R.string.bottom_mv_springy; "crisp" -> R.string.bottom_mv_crisp; "tick" -> R.string.bottom_mv_tick
    "click" -> R.string.bottom_mv_click; "swish" -> R.string.bottom_mv_swish; "chime" -> R.string.bottom_mv_chime; "hum" -> R.string.bottom_mv_hum
    else -> R.string.bottom_move_none
})

/** The move's clock, played again and again while [playing]: the move, a rest, and from the start. Else it rests at [still]. */
@Composable
internal fun rememberMoveClock(spec: MoveSpec?, playing: Boolean, still: Float): () -> Float {
    val t = remember { Animatable(still) }
    LaunchedEffect(spec, playing, still) {
        if (!playing || spec == null) { t.snapTo(still); return@LaunchedEffect }
        while (true) {
            t.snapTo(0f)
            delay(250)
            t.animateTo(1f, tween(Moves.ms(spec), easing = LinearEasing))
            delay(650)
        }
    }
    return { t.value }
}

/** A page in small: a few blocks, [second] another arrangement in another color, so the two pages of a move read apart. */
@Composable
private fun MiniPage(second: Boolean, ground: Color, ink: Color) {
    BoxWithConstraints(Modifier.fillMaxSize().background(ground).padding(5.dp)) {
        // Blocks on a 6 by 4 field: x, y, w, h.
        val blocks = if (second) listOf(intArrayOf(0, 0, 2, 2), intArrayOf(2, 0, 4, 1), intArrayOf(2, 1, 2, 1), intArrayOf(4, 1, 2, 1), intArrayOf(0, 2, 3, 2), intArrayOf(3, 2, 3, 2))
        else listOf(intArrayOf(0, 0, 6, 1), intArrayOf(0, 1, 3, 2), intArrayOf(3, 1, 3, 1), intArrayOf(3, 2, 3, 1), intArrayOf(0, 3, 2, 1), intArrayOf(2, 3, 4, 1))
        val cw = maxWidth / 6
        val ch = maxHeight / 4
        val arrival = LocalArrival.current
        blocks.forEachIndexed { i, b ->
            val far = (kotlin.math.hypot(b[0] + b[2] / 2f - 3f, b[1] + b[3] / 2f - 2f) / 3.6f).coerceIn(0f, 1f)
            Box(Modifier.offset(x = cw * b[0], y = ch * b[1]).size(cw * b[2], ch * b[3]).padding(1.5.dp).pieceArrives(arrival, i, blocks.size, far).clip(RoundedCornerShape(3.dp)).background(ink.copy(alpha = if (i % 3 == 0) 0.95f else 0.6f)))
        }
    }
}

/** What a moment goes from and to, in small: a page, the game (a dark picture), the Monitor (a graph's color), or the dark screen. */
@Composable
private fun MiniSide(what: String) {
    when (what) {
        "dark" -> Box(Modifier.fillMaxSize().background(Color.Black))
        "game" -> Box(Modifier.fillMaxSize().background(Color(0xFF20283A)), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxHeight(0.42f).aspectRatio(1f)) { GlyphIcon(Glyph.Gamepad, Palette.Sky) } }
        "monitor" -> MiniPage(true, Color(0xFF14201C), Palette.Mint)
        "next" -> MiniPage(true, Palette.NightDeep, Palette.Butter)
        else -> MiniPage(false, Palette.NightDeep, Palette.Lavender)
    }
}

/** The two sides of [moment]: what leaves, what arrives. */
internal fun momentSides(moment: String): Pair<String, String> = when (moment) {
    "game" -> "game" to "page"; "monitor" -> "page" to "monitor"; "off" -> "page" to "dark"; "wake" -> "dark" to "page"
    else -> "page" to "next"
}

/**
 * A move in small, for [moment]; it turns round where reading goes from right to left, as it does in a game.
 * [id]: the move; resting it shows the move part way, where the moves differ most;
 * [playing] it plays again and again. [still]: how far along it rests, when that is asked for.
 */
@Composable
internal fun MovePreview(id: String, moment: String, playing: Boolean, modifier: Modifier = Modifier, still: Float? = null) {
    val ctx = LocalContext.current
    val spec = remember(id, BottomStore.revision, BottomStore.moveDrafts[BottomIds.ownId(id).orEmpty()]) { if (id == Moves.NONE) null else moveToDraw(id, true, false) }
    // At rest: part way, where each move is most itself (a page half shut, half slid, half its blinds).
    val clock = rememberMoveClock(spec, playing && remember { androidAnimates(ctx) }, still ?: if (spec != null && Moves.inTurn(spec)) 0.32f else 0.4f)
    val (from, to) = momentSides(moment)
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black).testTag("move-preview")) {
        if (spec == null) MiniSide(to)
        else MoveStage(spec, clock, Modifier.fillMaxSize(), back = LocalLayoutDirection.current == LayoutDirection.Rtl, tile = TransformOrigin(0.8f, 0.2f), leaving = { MiniSide(from) }, arriving = { MiniSide(to) })
    }
}

@Composable
internal fun ColumnScope.MotionTab(route: String) {
    val studio = InGameStudio
    val ctx = LocalContext.current
    if (studio.moveMaking != null) { MoveMaker(route); return }
    val motion = studio.motion
    val owns = remember(BottomStore.revision, BottomStore.moveDrafts.toMap()) { studio.ownMoves() }
    val moves = listOf(BottomIds.MOVE_CLASSIC) + Moves.builtIn.keys + Moves.NONE + owns.map { Moves.ownId(it.id) }
    val keys = BottomIds.MOMENTS.map { "motion:moment:$it" } + moves.map { "move:$it" } + "move:make" + "motion:sound"
    val target = rememberFocusTarget(route, keys)
    val on = motion.moveFor(studio.moment)
    val at = studio.moveAt ?: on
    Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(studio.moveName(at), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        Text(
            if (!androidAnimates(ctx)) Tx.s(R.string.bottom_motion_android_off) else aboutMove(at, Moves.spec(at) { BottomStore.move(it) }),
            Modifier.weight(1f).padding(bottom = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    // The five moments, each with the move it has now.
    Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom / 2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in BottomIds.MOMENTS) {
            val key = "motion:moment:$m"
            val here = m == studio.moment
            FocusCard(
                Modifier.weight(1f).height(46.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(10.dp), lifts = false,
                onFocus = { FocusMemory.remember(route, key); studio.moment = m; studio.moveAt = null }, onClick = { studio.moment = m; Sounds.select() },
            ) {
                Column(Modifier.fillMaxSize().then(if (here) Modifier.background(Palette.Mint.copy(alpha = 0.14f)).border(1.5.dp, Palette.Mint, RoundedCornerShape(10.dp)) else Modifier).padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
                    ShrinkText(momentName(m), style = MaterialTheme.typography.labelLarge, color = if (here) Palette.Mint else Palette.Text)
                    Text(studio.moveName(motion.moveFor(m)), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val ratio = 1240f / 1080f
        val tall = (maxHeight - FocusRoom * 2 - 4.dp).coerceIn(96.dp, 240.dp)
        val wide = (tall - 37.dp) * ratio + 12.dp
        val list = rememberLazyListState()
        KeepInView(list, (moves.map { "move:$it" } + "move:make" + "motion:sound").indexOf(target))
        LazyRow(
            Modifier.fillMaxSize().fadingEdges(list, horizontal = true), state = list,
            contentPadding = PaddingValues(top = FocusRoom + 4.dp, bottom = FocusRoom, start = FocusRoomSide, end = FocusRoomSide), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(moves.size, key = { moves[it] }) { i ->
                val id = moves[i]
                val key = "move:$id"
                val worn = id == on
                FocusCard(
                    Modifier.width(wide).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), lifts = false,
                    onFocus = { FocusMemory.remember(route, key); studio.moveAt = id }, onClick = { studio.putMove(id); Sounds.confirm() },
                ) { focused ->
                    Column(Modifier.fillMaxWidth().padding(6.dp)) {
                        Box {
                            MovePreview(id, studio.moment, playing = focused, Modifier.fillMaxWidth().aspectRatio(ratio))
                            if (worn) Box(Modifier.matchParentSize().border(2.dp, Palette.Mint, RoundedCornerShape(8.dp)))
                        }
                        Spacer(Modifier.height(5.dp))
                        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(studio.moveName(id), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (worn) Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Mint))
                        }
                    }
                }
            }
            item(key = "make") {
                FocusCard(
                    Modifier.width(wide).takesFocus(route, "move:make", target == "move:make"), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), lifts = false,
                    onFocus = { FocusMemory.remember(route, "move:make"); studio.moveAt = null }, onClick = { if (studio.openMoveMaker(null)) Sounds.select() else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_no_room)) } },
                ) {
                    Column(Modifier.fillMaxWidth().padding(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f)), contentAlignment = Alignment.Center) { Box(Modifier.size(26.dp)) { GlyphIcon(Glyph.Plus, Palette.Mint) } }
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.height(20.dp), contentAlignment = Alignment.CenterStart) { Text(Tx.s(R.string.bottom_move_own), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
            item(key = "sound") {
                FocusCard(
                    Modifier.width(wide).takesFocus(route, "motion:sound", target == "motion:sound"), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), lifts = false,
                    onFocus = { FocusMemory.remember(route, "motion:sound"); studio.moveAt = null }, onClick = { studio.soundInGame(!motion.soundInGame); Sounds.toggle() },
                ) {
                    Column(Modifier.fillMaxWidth().padding(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f)), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(26.dp)) { GlyphIcon(Glyph.Volume, if (motion.soundInGame) Palette.Mint else Palette.Muted) }
                                Spacer(Modifier.height(4.dp))
                                Text(Tx.s(if (motion.soundInGame) R.string.bottom_motion_on else R.string.bottom_motion_off), style = MaterialTheme.typography.titleSmall, color = if (motion.soundInGame) Palette.Mint else Palette.Muted)
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.height(20.dp), contentAlignment = Alignment.CenterStart) { ShrinkText(Tx.s(R.string.bottom_motion_sound), style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        }
    }
}

/** The seven dials of a move of one's own, beside the move playing; Keep as gives it a name. */
@Composable
private fun ColumnScope.MoveMaker(route: String) {
    val studio = InGameStudio
    val id = studio.moveMaking ?: return
    val own = BottomStore.move(id) ?: return
    val spec = Moves.of(own)
    class Dial(val name: String, val title: Int, val all: List<String>, val now: String, val glyph: Glyph)
    val dials = listOf(
        Dial("leaves", R.string.bottom_dial_leaves, Moves.LEAVES, spec.leaves, Glyph.Back), Dial("arrives", R.string.bottom_dial_arrives, Moves.ARRIVES, spec.arrives, Glyph.Forward),
        Dial("pieces", R.string.bottom_dial_pieces, Moves.PIECES, spec.pieces, Glyph.Grid), Dial("direction", R.string.bottom_dial_direction, Moves.DIRECTIONS, spec.direction, Glyph.Move),
        Dial("speed", R.string.bottom_dial_speed, Moves.SPEEDS, spec.speed, Glyph.Clock), Dial("feel", R.string.bottom_dial_feel, Moves.FEELS, spec.feel, Glyph.Motion),
        Dial("sound", R.string.bottom_dial_sound, Moves.SOUNDS, spec.sound, Glyph.Volume),
    )
    val keys = dials.map { "move:dial:" + it.name } + "move:keep"
    val target = rememberFocusTarget(route, keys)
    Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = FocusRoomSide, vertical = FocusRoom / 2), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(0.4f).fillMaxHeight()) {
            Text(studio.moveName(Moves.ownId(id)), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(momentName(studio.moment), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            MovePreview(Moves.ownId(id), studio.moment, playing = true, Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(1240f / 1080f))
        }
        Column(Modifier.weight(0.6f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            for (pair in (dials.map<Dial, Dial?> { it } + null).chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in pair) {
                    val key = if (d == null) "move:keep" else "move:dial:" + d.name
                    FocusCard(
                        Modifier.weight(1f).height(50.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(12.dp), lifts = false,
                        onFocus = { FocusMemory.remember(route, key) },
                        onClick = {
                            Sounds.select()
                            if (d == null) TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, own.name.orEmpty()) { n -> studio.renameMove(id, n) }
                            else ChoicePicker.open(SettingRow(Tx.s(d.title), "", Palette.Mint, d.glyph, null, options = d.all.map { it to dialWord(it, d.name == "pieces") }, selected = d.now, pick = { v -> studio.moveDial(d.name, v) }) {})
                        },
                    ) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(16.dp)) { GlyphIcon(d?.glyph ?: Glyph.Save, Palette.Mint) }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(Tx.s(d?.title ?: R.string.bottom_make_keep), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val value = if (d == null) own.name.orEmpty() else dialWord(d.now, d.name == "pieces")
                                if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The bottom screen on the Motion tab: the move under the highlight, at its real size, again and again, between this setup's own pages; or the move [id] on [worn], where one is looked at elsewhere. */
@Composable
internal fun MotionBottom(
    width: Float, ratio: Float, id: String = InGameStudio.moveAt ?: InGameStudio.motion.moveFor(InGameStudio.moment), moment: String = InGameStudio.moment,
    worn: Setup = InGameStudio.worn, pageAt: Int = InGameStudio.pageAt,
) {
    val ctx = LocalContext.current
    val spec = remember(id, BottomStore.revision, BottomStore.moveDrafts[BottomIds.ownId(id).orEmpty()]) { if (id == Moves.NONE) null else moveToDraw(id, true, false) }
    val animates = remember { androidAnimates(ctx) }
    val clock = rememberMoveClock(spec, animates, 1f)
    val (from, to) = momentSides(moment)
    val pages = remember(worn) { Whole.of(worn).faces.size }
    val side: @Composable (String) -> Unit = { what ->
        when (what) {
            // The screen off, as a preview: the page still to be made out, so the screen does not look broken.
            "dark" -> Box(Modifier.fillMaxSize()) {
                SetupDrawing(worn, Modifier.fillMaxSize(), width = width, ratio = ratio, at = pageAt.coerceIn(0, pages - 1), lively = false)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.86f)))
            }
            "game" -> Box(Modifier.fillMaxSize().background(Color(0xFF20283A)), contentAlignment = Alignment.Center) { Box(Modifier.size(72.dp)) { GlyphIcon(Glyph.Gamepad, Palette.Sky) } }
            "monitor" -> Box(Modifier.fillMaxSize().background(Color(0xFF14201C)), contentAlignment = Alignment.Center) { Box(Modifier.size(72.dp)) { GlyphIcon(Glyph.Chart, Palette.Mint) } }
            else -> SetupDrawing(worn, Modifier.fillMaxSize(), width = width, ratio = ratio, at = if (what == "next") (pageAt + 1) % pages else pageAt.coerceIn(0, pages - 1), lively = true)
        }
    }
    if (spec == null) side(to)
    else MoveStage(spec, clock, Modifier.fillMaxSize(), back = LocalLayoutDirection.current == LayoutDirection.Rtl, tile = TransformOrigin(0.8f, 0.2f), leaving = { side(from) }, arriving = { side(to) })
}
