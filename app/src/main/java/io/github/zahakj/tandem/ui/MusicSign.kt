package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.data.derivedStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.Playing
import kotlinx.coroutines.delay
import kotlin.math.sin

/*
 * The player's music outside the music app: while an album is on, its cover stands small and round in a corner of the lower
 * screen, or beside the clock where there is one screen, and Start has the song on top. Either opens one small panel with the
 * controls and Stop music. Nothing of it is there when no album is on, in the music app, or while a game runs (the game's
 * page and the menu over it have the music themselves).
 */

/** The panel: what it is on, and what each button does there, by touch and by the controller alike. */
object MusicPanel {
    enum class Item(val what: MusicDo? = null) { Previous(MusicDo.Previous), Toggle(MusicDo.Toggle), Next(MusicDo.Next), Level(MusicDo.Level), Open, Stop }

    private var open by mutableStateOf(false)
    /** It was opened with a finger on the details' screen, and shows there. */
    private var touched by mutableStateOf(false)
    var at by mutableStateOf(Item.Toggle)
        private set

    val showing: Boolean get() = open && Album.on
    val below: Boolean get() = touched && !ScreenRoles.alone

    fun show(below: Boolean = false) {
        if (!Album.on) return
        touched = below
        at = Item.Toggle
        open = true
        Nav.focusTick++
    }

    fun close() { if (open) { open = false; Nav.focusTick++ } }

    /** Where a direction leads from [from]; null where there is nothing that way. The three buttons stand the same way round in every language. */
    internal fun way(from: Item, key: Key): Item? = when (key) {
        Key.DirectionUp -> when (from) { Item.Level -> Item.Toggle; Item.Open -> Item.Level; Item.Stop -> Item.Open; else -> null }
        Key.DirectionDown -> when (from) { Item.Level -> Item.Open; Item.Open -> Item.Stop; Item.Stop -> null; else -> Item.Level }
        Key.DirectionLeft -> when (from) { Item.Next -> Item.Toggle; Item.Toggle -> Item.Previous; else -> null }
        Key.DirectionRight -> when (from) { Item.Previous -> Item.Toggle; Item.Toggle -> Item.Next; else -> null }
        else -> null
    }

    internal fun go(key: Key, again: Boolean, rtl: Boolean) {
        val side = key == Key.DirectionLeft || key == Key.DirectionRight
        if (side && at == Item.Level) return MusicControl.step(MusicDo.Level, if ((key == Key.DirectionRight) != rtl) 1 else -1)
        if (side && again) return
        way(at, key)?.let { at = it; Sounds.move() }
    }

    fun press(ctx: android.content.Context, i: Item) {
        if (!showing) return
        when (i) {
            Item.Open -> { Sounds.select(); close(); MusicUi.open(ctx) }
            Item.Stop -> { Sounds.select(); close(); Music.stopMusic() }
            Item.Level -> Unit
            else -> MusicControl.press(ctx, i.what!!) {}
        }
    }
}

/** The small cover: where it may be, and the room it takes. */
internal object MusicSign {
    /** An album is on and nothing else on the screen has its controls. */
    val wanted: Boolean get() = want.value
    /** Only its answer is listened to: the music's settings are written every minute and with each step of its level. */
    private val want = derivedStateOf { Album.on && !Album.inGame && MusicStore.prefs.sign && !MusicUi.active }

    /** Its side in the details' corner and beside the clock, and the room a finger has for it. */
    val Corner = 44.dp
    val Edge = 14.dp
    val Bar = 30.dp
    val BarRoom = 42.dp

    /** How far down it reaches in the details' corner, for what would stand there ([clearOfNowPlaying]); 0 when it is not there. */
    var foot by mutableStateOf(0)
}

/** On one screen it stands beside the clock; what a bar keeps free for it. */
@Composable
internal fun barSignWidth(): Dp = if (ScreenRoles.alone && MusicSign.wanted) MusicSign.BarRoom + 8.dp else 0.dp

/** The cover beside the clock, with one screen. Start leads the controller to the same panel, so the bar's buttons stay as they are. */
@Composable
internal fun BarMusicSign(modifier: Modifier = Modifier, size: Dp = MusicSign.Bar, live: Boolean = true) {
    if (!ScreenRoles.alone || LocalBarAway.current) return
    val p = rememberLatest(Album.now)
    AnimatedVisibility(MusicSign.wanted, modifier, enter = fadeIn(Motion.fade(180)), exit = fadeOut(Motion.fade(120))) {
        if (p != null) Row { RoundCover(p, size, MusicSign.BarRoom, live) { MusicPanel.show() }; Spacer(Modifier.size(8.dp)) }
    }
}

/** The cover in the corner of the details' screen; [free]: nothing else has that screen. */
@Composable
internal fun BottomMusicSign(free: Boolean) {
    val show = free && MusicSign.wanted
    val p = rememberLatest(Album.now)
    val reach = with(LocalDensity.current) { (MusicSign.Edge + MusicSign.Corner).roundToPx() }
    val foot by animateIntAsState(if (show) reach else 0, Motion.fade(200), label = "music-foot")
    LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { foot }.collect { MusicSign.foot = it } }
    DisposableEffect(Unit) { onDispose { MusicSign.foot = 0 } }
    Box(Modifier.fillMaxSize()) {
        // Its panel opens over its place: it steps aside, and its room stays.
        AnimatedVisibility(
            show && !(MusicPanel.showing && MusicPanel.below), Modifier.align(Alignment.TopStart),
            enter = fadeIn(Motion.fade(200)) + scaleIn(Motion.move(), initialScale = 0.8f), exit = fadeOut(Motion.fade(140)) + scaleOut(Motion.fade(140), targetScale = 0.8f),
        ) { if (p != null) Box(Modifier.padding(4.dp)) { RoundCover(p, MusicSign.Corner, MusicSign.Corner + 20.dp, true) { MusicPanel.show(below = true) } } }
    }
}

/**
 * The song's cover, round, with a thin ring that fills as the song goes on and a small mark that says whether it plays. The
 * ring is looked at every other second at most; the mark moves only while somebody is using Tandem, in its own drawing.
 */
@Composable
private fun RoundCover(p: Playing, side: Dp, finger: Dp, live: Boolean, tap: () -> Unit) {
    val words = Tx.s(R.string.music_title) + ", " + p.title
    val mark = Palette.readable(Palette.Accent)
    val ground = Palette.NightDeep.copy(alpha = 0.72f)
    val rest = Palette.Text.copy(alpha = 0.26f)
    Box(
        Modifier.size(finger).testTag("music-sign").pointerInput(live) { if (live) detectTapGestures { Sounds.select(); tap() } }
            .semantics { role = Role.Button; contentDescription = words; if (live) onClick { tap(); true } },
        contentAlignment = Alignment.Center,
    ) {
        val at = songPart(p, side)
        Box(Modifier.size(side)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = side.toPx() * 0.062f
                drawCircle(ground)
                val r = Size(size.width - w, size.height - w); val o = Offset(w / 2, w / 2)
                drawArc(rest, 0f, 360f, false, o, r, style = Stroke(w))
                val f = at()
                if (f > 0f) drawArc(mark, -90f, 360f * f, false, o, r, style = Stroke(w, cap = StrokeCap.Round))
            }
            Song(p, Modifier.fillMaxSize().padding(side * 0.1f).clip(CircleShape)) { AlbumCover(it, Modifier.fillMaxSize().clip(CircleShape)) }
            PlayMark(p.playing, side * 0.42f, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** How far the song is, 0 to 1, for a drawing of it; Tandem's own have no end, and their ring is whole. */
@Composable
private fun songPart(p: Playing, side: Dp): () -> Float {
    if (p.own != null) return { 1f }
    val at = remember { mutableFloatStateOf(0f) }
    val seen = rememberResumed()
    val round = with(LocalDensity.current) { (side.toPx() * 3.14f).toInt() }
    LaunchedEffect(p, seen, Album.moves) {
        while (true) {
            val n = Album.length()
            at.floatValue = if (n > 0) (Album.position().toFloat() / n).coerceIn(0f, 1f) else 0f
            if (!seen || !p.playing) break
            delay(placeEvery(n, round).coerceAtLeast(2_000L))
        }
    }
    return at::floatValue
}

/** Three small bars while it plays, the sign for pause while it doesn't. */
@Composable
private fun PlayMark(playing: Boolean, side: Dp, modifier: Modifier) {
    val ink = Palette.readable(Palette.Accent)
    val moves = playing && !Motion.still && rememberResumed()
    // The clock that stands still as soon as nobody is using Tandem.
    if (moves) DisposableEffect(Unit) { val stop = Ambient.watch(livelyOnly = true); onDispose { stop() } }
    Canvas(modifier.size(side).clip(CircleShape).background(Palette.Card).graphicsLayer { }) {
        val w = size.width * 0.12f
        val r = CornerRadius(w / 2)
        if (!playing) {
            val h = size.height * 0.4f
            for (k in 0..1) drawRoundRect(ink, Offset(size.width * (if (k == 0) 0.34f else 0.54f), (size.height - h) / 2), Size(w, h), r)
        } else for (k in 0..2) {
            val t = if (moves) Ambient.livelyMs else 0L
            val h = size.height * (0.34f + 0.15f * sin(t / (380f + 70f * k) + k * 2.1f))
            drawRoundRect(ink, Offset(size.width * (0.24f + 0.2f * k), size.height * 0.72f - h), Size(w, h), r)
        }
    }
}

/**
 * The panel and its buttons. On the library's own screen it is a popup like any other. Opened on the details' screen it
 * shows there ([MusicPanelBelow]) and only its keys are here, where the controller is.
 */
@Composable
internal fun MusicPanelHost() {
    val ctx = LocalContext.current
    val open = MusicPanel.showing
    val below = MusicPanel.below
    // The album ended by itself: the panel goes with it.
    LaunchedEffect(Album.on) { if (!Album.on) MusicPanel.close() }
    PanelGuard(open)
    InterceptButtons(open) { b ->
        when (b) {
            Button.L1 -> MusicPanel.press(ctx, MusicPanel.Item.Previous)
            Button.R1 -> MusicPanel.press(ctx, MusicPanel.Item.Next)
            Button.Start -> MusicPanel.close()
            else -> Unit
        }
        true
    }
    val close = { Sounds.back(); MusicPanel.close() }
    val p = rememberLatest(Album.now)
    val hints: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
        ButtonHint("B", Tx.s(R.string.common_close), Palette.Lavender, onClick = close)
    }
    OverlayPanel(open && !below, onClose = close) {
        if (p != null) PopupWithHints(open && !below, hints) {
            PanelSurface(Modifier.widthIn(max = PanelWide)) { PanelKeys { PanelFace(p) } }
        }
    }
    if (open && below) {
        val layer = rememberLayer(true)
        PriorityBack(true, close)
        KeyHints.Show(hints = hints)
        // A page or a game that opens means this screen, as a finger on it does ([closesMusicPanel]).
        val page = Nav.route
        LaunchedEffect(Unit) { snapshotFlow { Nav.route != page || Album.inGame }.collect { if (it) MusicPanel.close() } }
        ProvideLayer(layer) { PanelKeys { Spacer(Modifier.size(1.dp)) } }
    }
}

private val PanelWide = 460.dp

/**
 * For the whole library's screen: a finger there means that screen, so a panel open on the other one lets go of the
 * controller, and the touch does what it does. (A see-through layer over the screen kept the touch from it.)
 */
internal fun Modifier.closesMusicPanel(): Modifier = then(Touched)

private object Touched : ModifierNodeElement<TouchedNode>() {
    override fun create() = TouchedNode()
    override fun update(node: TouchedNode) = Unit
    override fun hashCode() = 7
    override fun equals(other: Any?) = other === this
}

private class TouchedNode : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass == PointerEventPass.Initial && pointerEvent.type == PointerEventType.Press && MusicPanel.below) MusicPanel.close()
    }
    override fun onCancelPointerInput() = Unit
    override fun sharePointerInputWithSiblings() = true
}

/** Holds the highlight for the whole panel: one place for the focus, and [MusicPanel.at] says what it is on. */
@Composable
private fun PanelKeys(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val held = remember { booleanArrayOf(false) }
    Box(
        Modifier.onPreviewKeyEvent { e ->
            val down = e.type == KeyEventType.KeyDown
            when (e.key) {
                Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> { if (down) MusicPanel.go(e.key, e.nativeKeyEvent.repeatCount > 0, rtl); true }
                // As it is let go, like every row; not for the press that opened the panel.
                Key.ButtonA, Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> { if (down) held[0] = true else if (held[0]) { held[0] = false; MusicPanel.press(ctx, MusicPanel.at) }; true }
                else -> false
            }
        }.takesFocus("musicpanel", "panel", true).focusable(),
    ) { Box(Modifier.focusProperties { canFocus = false }) { content() } }
}

/** The panel on the details' screen, out of the corner its cover stands in; a tap beside it closes it. */
@Composable
internal fun MusicPanelBelow() {
    val p = rememberLatest(Album.now)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val show = MusicPanel.showing && MusicPanel.below
    AnimatedVisibility(show, Modifier.fillMaxSize(), enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(120))) {
        Box(Modifier.fillMaxSize().background(Palette.NightDeep.copy(alpha = 0.8f)).swallowTaps { Sounds.back(); MusicPanel.close() }) {
            if (p != null) Column(
                Modifier.align(Alignment.TopStart).padding(MusicSign.Edge)
                    .animateEnterExit(scaleIn(Motion.move(), 0.86f, TransformOrigin(if (rtl) 1f else 0f, 0f)), scaleOut(Motion.fade(120), 0.92f, TransformOrigin(if (rtl) 1f else 0f, 0f)))
                    .widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Palette.Card).swallowTaps().padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 26.dp),
            ) { PanelFace(p) }
        }
    }
}

/** What the panel shows, on either screen. */
@Composable
private fun PanelFace(p: Playing) {
    val ctx = LocalContext.current
    val ink = MusicInk.theme()
    val at = MusicPanel.at
    Column(Modifier.testTag("music-panel"), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Song(p, Modifier.size(124.dp)) { AlbumCover(it, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f)) {
                Song(p, Modifier.fillMaxWidth(), Alignment.BottomStart) { SongWords(it, ink, big = true) }
                if (p.own == null) Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(5.dp)) { SongPlace(ink, Modifier.fillMaxWidth()) }
                // The signs stand where the words do; the room for a finger reaches out past them.
                Box(Modifier.padding(top = 9.dp).offset(x = (-13).dp)) { PlayerWay {
                    for (i in listOf(MusicPanel.Item.Previous, MusicPanel.Item.Toggle, MusicPanel.Item.Next)) MusicButton(i.what!!, p.playing, ink, at == i) { MusicPanel.press(ctx, i) }
                } }
            }
        }
        Column(Modifier.padding(horizontal = 8.dp)) {
            MusicLevels(listOf(MusicDo.Level), ink) { at == MusicPanel.Item.Level }
            PanelRow(MusicPanel.Item.Open, R.string.music_open, ink) { GlyphIcon(Glyph.Music, ink.text) }
            PanelRow(MusicPanel.Item.Stop, R.string.music_stop, ink) { Canvas(Modifier.fillMaxSize()) { val i = size.width * 0.17f; drawRoundRect(ink.text, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(size.width * 0.12f)) } }
        }
    }
}

@Composable
private fun PanelRow(i: MusicPanel.Item, word: Int, ink: MusicInk, sign: @Composable () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).ringed(MusicPanel.at == i, ink, 8.dp)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { MusicPanel.press(ctx, i) },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp)) { sign() }
        Text(Tx.s(word), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
