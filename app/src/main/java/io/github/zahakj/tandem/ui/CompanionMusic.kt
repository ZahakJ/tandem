package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.monitor.Pad
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.MusicLib

/**
 * The music app beside a running game: a page of the companion, as Notes and the manual are. It opens on the songs that are
 * on, with the controls and the music's level; from there to the albums. The game keeps the screen and the controller it has;
 * with the companion held up the pad goes through the page: up and down through the songs and on to the levels, A plays, L1
 * and R1 are the song before and after, left and right the level, Y the albums, B back.
 */
object CompanionMusic {
    var open by mutableStateOf(false)
        private set
    /** The albums show, not the songs of one. */
    var albums by mutableStateOf(false)
        private set
    var at by mutableIntStateOf(0)
        private set

    /** The level the controller is on, under the songs; null on a song. */
    var low by mutableStateOf<MusicDo?>(null)
        private set

    /** The rows under the songs. */
    val lows: List<MusicDo> get() {
        val mix = io.github.zahakj.tandem.music.GameMix
        val levels = CompanionNav.levels(4, mix.offered)
        return if (Album.on && mix.game != null && AccessOffer.volume(Tx.context, mix.offered)) levels + MusicDo.Access else levels
    }

    /** The question whether the handheld's own access may be used, in place of the page; null while it isn't asked. */
    var question by mutableStateOf<ConfirmRequest?>(null)
        private set
    /** The answer the controller is on: 0 is Not now, so that a stray A changes nothing. */
    var answer by mutableIntStateOf(0)
        private set

    /** How far the question's rows are read, where they are more than fit: down goes to their end before the answers. */
    internal val read = androidx.compose.foundation.ScrollState(0)
    internal var toEnd by mutableStateOf(false)
        private set

    fun ask(ctx: android.content.Context) { Sounds.select(); answer = 0; toEnd = false; question = handheldQuestion(ctx) }

    fun answer(yes: Boolean) {
        val q = question ?: return
        question = null
        if (yes) { Sounds.confirm(); low = MusicDo.Level; q.action() } else Sounds.back()
    }

    const val COLUMNS = 4

    fun show(ctx: android.content.Context) {
        MusicLib.open(ctx)
        io.github.zahakj.tandem.music.GameMix.look(ctx)
        albums = !Album.on
        if (Album.on) MusicUi.enter(Album.from!!, Album.list(), Album.index)
        at = 0; low = null
        open = true
    }

    fun hide() { question = null; if (open) { open = false; MusicLib.rest() } }

    /** One step back: from the albums to the songs that are on, from those to the companion. */
    fun back() { Sounds.back(); if (albums && Album.on) { MusicUi.enter(Album.from!!, Album.list(), Album.index); albums = false } else hide() }

    fun toAlbums() { Sounds.select(); at = shelf().indexOf(Album.from).coerceAtLeast(0); low = null; albums = true }

    /** What there is to put on: Tandem's own last, as for somebody without any song it is all there is. */
    fun shelf(): List<From> = buildList {
        val s = MusicLib.shelf
        if (s.tunes.isNotEmpty()) add(From.Songs)
        if (MusicStore.prefs.loved.isNotEmpty()) add(From.Loved)
        for (r in s.records) add(From.Album(r.key))
        add(From.Own)
    }

    /** Opens [f]'s songs: from its first one, or where it is if it is on. */
    fun pick(f: From) {
        Sounds.select()
        val list = From.pieces(f, MusicLib.shelf, MusicStore.prefs.loved)
        MusicUi.enter(f, list, if (Album.on && Album.from == f) Album.index else 0)
        albums = false
    }

    fun onPad(ctx: android.content.Context, p: Pad, rtl: Boolean) {
        if (question != null) {
            when (p) {
                Pad.B -> answer(false)
                Pad.A -> answer(answer == 1)
                Pad.Up, Pad.Down -> {
                    val down = p == Pad.Down
                    when {
                        down && !toEnd && read.value < read.maxValue -> { toEnd = true; Sounds.move() }
                        !down && toEnd && answer == 0 -> { toEnd = false; Sounds.move() }
                        down != (answer == 1) -> { answer = if (down) 1 else 0; Sounds.move() }
                    }
                }
                else -> Unit
            }
            return
        }
        when (p) {
            Pad.B -> back()
            Pad.Y -> if (!albums) toAlbums()
            Pad.X -> { Sounds.select(); if (Album.on) Album.playPause() else MusicUi.carryOn(ctx) }
            Pad.L1 -> { Album.previous(); follow() }
            Pad.R1 -> { Album.next(); follow() }
            Pad.A -> if (albums) shelf().getOrNull(at)?.let(::pick) else if (low != null) { low?.takeIf { it == MusicDo.Only || it == MusicDo.Access }?.let { MusicControl.press(ctx, it) {} } } else { Sounds.select(); MusicUi.press(ctx, MusicUi.cursor) }
            Pad.Up, Pad.Down, Pad.Left, Pad.Right -> {
                val on = (p == Pad.Right) != rtl
                if (!albums) { if (p == Pad.Up || p == Pad.Down) go(if (p == Pad.Down) 1 else -1) else MusicControl.step(low ?: MusicDo.Level, if (on) 1 else -1) }
                else {
                    val to = at + when (p) { Pad.Up -> -COLUMNS; Pad.Down -> COLUMNS; else -> if (on) 1 else -1 }
                    if (to in shelf().indices) { at = to; Sounds.move() }
                }
            }
            else -> Unit
        }
    }

    /** Up or down: through the songs, and past the last one through the levels. */
    private fun go(by: Int) {
        val rows = lows
        val n = rows.indexOf(low)
        when {
            n < 0 -> { low = null; if (!MusicUi.move(by) && by > 0 && Album.on) { low = rows.first(); Sounds.move() } }
            n + by < 0 -> { low = null; Sounds.move() }
            n + by < rows.size -> { low = rows[n + by]; Sounds.move() }
        }
    }

    private fun follow() { if (!albums && MusicUi.here) MusicUi.cursor = Album.index }
}

@Composable
internal fun CompanionMusicPanel() {
    val ctx = LocalContext.current
    val ink = MusicInk.theme()
    // Access came or went: the game's level with it.
    val access = ShizukuWatch.version
    val opened = remember { access }
    LaunchedEffect(access) { if (access != opened) io.github.zahakj.tandem.music.GameMix.look(ctx) }
    CompanionMusic.question?.let { AccessQuestion(it); return }
    Column(Modifier.fillMaxSize().background(Palette.Night).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            TapButton(Tx.s(R.string.screens_back_companion)) { Sounds.back(); CompanionMusic.hide() }
            Text(if (CompanionMusic.albums) Tx.s(R.string.music_title) else MusicUi.from?.let { MusicUi.title(it, MusicLib.shelf) }.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!CompanionMusic.albums) TapButton(Tx.s(R.string.music_albums)) { CompanionMusic.toAlbums() }
        }
        if (CompanionMusic.albums) Albums(Modifier.weight(1f).fillMaxWidth())
        else {
            RoomSongs(Modifier.weight(1f).fillMaxWidth(), lit = CompanionMusic.low == null)
            RoomControls(ctx)
            MusicLevels(CompanionMusic.lows, ink) { it == CompanionMusic.low }
        }
    }
}

/** The popup's question as a page of the companion: the game keeps the other screen. */
@Composable
private fun AccessQuestion(q: ConfirmRequest) = Column(Modifier.fillMaxSize().background(Palette.Night).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
    val scroll = CompanionMusic.read
    LaunchedEffect(CompanionMusic.toEnd) { val to = if (CompanionMusic.toEnd) scroll.maxValue else 0; if (Themes.still) scroll.scrollTo(to) else scroll.animateScrollTo(to) }
    Text(q.title(), style = MaterialTheme.typography.titleLarge, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Column(Modifier.weight(1f).fadingEdges(scroll).verticalScroll(scroll), Arrangement.spacedBy(10.dp)) {
        q.body?.invoke()
        Text(q.detail(), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
    AnswerRows(listOf(Answer(Tx.s(R.string.start_not_now)), Answer(q.yes())), CompanionMusic.answer, still = Themes.still || io.github.zahakj.tandem.data.Store.settings.reduceMotion) { CompanionMusic.answer(it == 1) }
}

@Composable
private fun Albums(modifier: Modifier) {
    val shelf = CompanionMusic.shelf()
    val state = rememberLazyGridState()
    LaunchedEffect(CompanionMusic.at) {
        val seen = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == CompanionMusic.at }
        val v = state.layoutInfo
        if (seen == null || seen.offset.y < v.viewportStartOffset || seen.offset.y + seen.size.height > v.viewportEndOffset) state.animateScrollToItem(CompanionMusic.at / CompanionMusic.COLUMNS * CompanionMusic.COLUMNS)
    }
    LazyVerticalGrid(GridCells.Fixed(CompanionMusic.COLUMNS), modifier, state, PaddingValues(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(shelf, key = { _, f -> f.id }) { i, f ->
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier.clip(shape).then(if (i == CompanionMusic.at) Modifier.background(Palette.Text.copy(alpha = 0.10f)).border(2.dp, Palette.readable(Palette.Accent), shape) else Modifier)
                    .clickable { CompanionMusic.pick(f) }.padding(8.dp),
                Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) { FromCover(f, Modifier.fillMaxSize()) }
                Text(MusicUi.title(f, MusicLib.shelf), style = MaterialTheme.typography.labelMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
