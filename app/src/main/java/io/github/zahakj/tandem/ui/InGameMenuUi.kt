package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MenuGame
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.music.GameMix
import io.github.zahakj.tandem.MenuState
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RaList
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameMarks
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Date
import kotlin.math.roundToInt

/*
 * The menu over the game (InGameMenu.kt): GameSheet (InGameLook.kt) with what it says, and the achievements in the same
 * sheet. The window is as large as the sheet, so nothing of Tandem is drawn over the rest of the game.
 */

/** The sheet's width on a screen [screen] wide; wider for the achievements, whose lines are whole sentences. */
fun inGameMenuWidth(page: MenuState.Page, screen: Dp, fontScale: Float, look: String = Store.settings.look.overGame.worn): Dp {
    if (look == OverGame.BAR) return screen
    val menu = GameSheetWidth(screen, fontScale)
    return if (page != MenuState.Page.Achievements) menu else (screen * 0.62f).coerceIn(menu, maxOf(menu, 420.dp))
}

private val CardFrame = RoundedCornerShape(26.dp)

/** The longest the sheet waits for the game's picture before it moves; without it, a colour of its own and the picture when it comes. */
private const val INK_WAIT_MS = 60L

/** [marquee]: the game's picture and name on top; not while the companion shows them on the other screen. [width]: how wide each page is; [mark]: one of Progress's was chosen. */
@Composable
fun InGameMenuSheet(state: MenuState, game: MenuGame, marquee: Boolean, press: (MenuItem) -> Unit, back: () -> Unit, mark: (Int) -> Unit = {}, tune: (Int) -> Unit = {}, width: (MenuState.Page) -> Dp) = SheetType {
    val still = Themes.still || Store.settings.reduceMotion
    val list = state.page == MenuState.Page.Achievements
    val page = @Composable { p: MenuState.Page, content: @Composable () -> Unit -> Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(width(p)).fillMaxHeight()) { content() } }
    val shown = remember { Animatable(0f) }
    val (art, tone, ready) = gameLook(game, marquee)
    val chosen = Store.settings.look.overGame
    val plain = chosen.worn == OverGame.PLAIN
    val bar = chosen.worn == OverGame.BAR
    val card = chosen.worn == OverGame.CARD
    val theme = Themes.live
    val colors = remember(tone, chosen.colors, theme) { MenuInk.of(tone, chosen.colors) }
    val ink = remember(colors, plain) { if (plain && chosen.colors == OverGame.GAME) PlayInk.of(tone.hue, tone.strength) else colors.play }
    LaunchedEffect(state.closing, ready) {
        if (state.closing) shown.animateTo(0f, tween(PlayMotion.CLOSE_MS, easing = PlayMotion.leave))
        else if (ready) shown.animateTo(1f, tween(PlayMotion.OPEN_MS, easing = PlayMotion.arrive))
    }
    val known = progressOf(game, list)
    val count = known.count
    // The sheet grows or shrinks to the next page's width and the pages fade into one another; at rest nothing of this draws.
    val wide = animateDpAsState(width(state.page), if (still) snap() else tween(PlayMotion.PAGE_MS, easing = PlayMotion.arrive), label = "page")
    val moving by remember { derivedStateOf { wide.value != width(state.page) } }
    // The marks stand in the menu's own sheet: only its rows change.
    val marks = state.page == MenuState.Page.Marks
    // So do the music's; put away from elsewhere, the menu's own rows are back.
    val song = io.github.zahakj.tandem.music.Album.now
    val music = state.page == MenuState.Page.Music
    LaunchedEffect(music, song == null) { if (music && song == null) state.open(MenuState.Page.Items) }
    val opened = remember { booleanArrayOf(false) }
    val rowsIn = remember(marks, music) { Animatable(if (still || !opened[0]) 1f else 0f) }
    LaunchedEffect(rowsIn) { opened[0] = true; rowsIn.animateTo(1f, tween(PlayMotion.PAGE_MS)) }
    val own = game.key?.let(GameMarks::now)
    val facts = gameFacts(game, art, count)
    val rows = if (marks) state.marks.mapIndexed { n, c -> PlayRow(n, c.label, if (c.mark == null) Glyph.Close else if (n == 0 && own != null) Glyph.Tick else Glyph.Forward) }
        else if (music && song != null) state.tunes.map { d ->
            when (d) {
                MusicDo.Toggle -> PlayRow(d, song.title, if (song.playing) Glyph.Pause else Glyph.Play)
                MusicDo.Next -> PlayRow(d, Tx.s(R.string.music_next), Glyph.Skip)
                MusicDo.Previous -> PlayRow(d, Tx.s(R.string.music_previous), Glyph.SkipBack)
                MusicDo.Game -> if (GameMix.refused) PlayRow(d, Tx.s(R.string.music_game_not), Glyph.Volume) else PlayRow(d, Tx.s(R.string.music_game), Glyph.Volume, pct((GameMix.level * 100).roundToInt()))
                MusicDo.Only -> PlayRow(d, Tx.s(R.string.music_only), Glyph.Headphones, on = GameMix.only)
                else -> PlayRow(d, Tx.s(R.string.music_title), Glyph.Music, pct((io.github.zahakj.tandem.music.Album.loud * 100).roundToInt()))
            }
        }
        else state.items.map { i ->
            // The song itself is the row while one is on.
            if (i == MenuItem.Music) return@map PlayRow(i, song?.title ?: Tx.s(R.string.music_start), Glyph.Music)
            val (label, glyph) = look(i, state.closeAsk.armed != null)
            PlayRow(i, label, glyph, when (i) { MenuItem.Achievements -> count?.let { ltr("${it.first} / ${it.second}") }; MenuItem.Progress -> own; else -> null })
        }
    val at = if (marks || music) state.row else state.at
    val hints = listOf(
        SheetHint("A", Tx.s(R.string.common_choose), Glyph.Tick),
        if (marks || music) SheetHint("B", Tx.s(R.string.common_back), Glyph.Back) else SheetHint("B", Tx.s(R.string.common_close), Glyph.Close),
    )
    val onRow: (Int) -> Unit = { if (marks) mark(it) else if (music) tune(it) else press(state.items[it]) }
    val onHint: (String) -> Unit = { if (it == "B") back() else if (marks) mark(state.row) else if (music) tune(state.row) else press(state.item) }
    val night = remember { menuHour() }
    val mine = remember { ownPip() }
    val pip = if (chosen.pip && !plain) PipSeen(state.item, song?.playing == true, state.closing, night, mine) else null
    val body: (Float, Float) -> Unit = { top, foot -> state.top = top; state.foot = foot }
    if (bar) {
        val p = known.found
        val line = remember(p) { p?.let(::achievementLine).orEmpty() }
        LaunchedEffect(list, line) { if (list) state.count = line.size }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
            BarSheet(
                facts, colors, rows, at, if (list) listOf(SheetHint("B", Tx.s(R.string.common_back), Glyph.Back)) else hints, pip, marquee = marquee, shown = shown.value, still = still, pressed = state.pressed,
                rowsIn = { rowsIn.value }, levels = music, body = body, onRow = onRow, onHint = { if (list) back() else onHint(it) },
                instead = if (!list) null else { { if (line.isEmpty()) NoAchievements(known, ink) else BarAchievements(line, state.row, colors, still) } },
            )
        }
        return@SheetType
    }
    Box(Modifier.fillMaxSize()) { AnimatedContent(
        if (list) state.page else MenuState.Page.Items,
        Modifier.fillMaxHeight().layout { m, c ->
            val w = if (moving) wide.value.roundToPx() else width(state.page).roundToPx()
            val p = m.measure(c.copy(minWidth = w, maxWidth = w))
            layout(minOf(w, c.maxWidth), p.height) { p.placeRelative(0, 0) }
        }.then(if (moving && !card) Modifier.graphicsLayer { alpha = shown.value }.clip(GameSheetShape).background(ink.ground) else Modifier),
        transitionSpec = {
            if (still) (fadeIn(snap()) togetherWith fadeOut(snap())).using(null)
            else (fadeIn(tween(PlayMotion.PAGE_MS)) togetherWith fadeOut(tween(PlayMotion.PAGE_MS / 2))).using(null)
        },
        contentAlignment = Alignment.TopStart, label = "pages",
    ) { p -> page(p) {
    if (p == MenuState.Page.Achievements) AchievementsSheet(
        state, known, ink, shown.value, if (card) CardFrame else GameSheetShape,
        if (card) Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp).onPlaced { state.top = 0f; state.foot = Float.MAX_VALUE } else Modifier, back,
    )
    else if (card) CardSheet(facts, colors, rows, at, hints, pip, Modifier.fillMaxSize(), marquee, shown.value, still, state.pressed, state.items.size, { rowsIn.value }, body, onRow, onHint)
    else if (!plain) SideSheet(facts, colors, rows, at, hints, pip, Modifier.fillMaxSize(), marquee, shown.value, still, state.pressed, state.items.size, { rowsIn.value }, onRow, onHint)
    else GameSheet(
        facts, ink, rows, at, hints,
        Modifier.fillMaxSize(), marquee = marquee, shown = shown.value, still = still, pressed = state.pressed,
        room = state.items.size, rowsIn = { rowsIn.value },
        onRow = onRow, onHint = onHint,
    )
    } } }
}

/** The game's picture ([marquee] only), the colours made of it, and whether both are there or have been waited for. */
internal data class GameLook(val art: ImageBitmap?, val tone: PlayInk.Tone, val ready: Boolean)

/** [px]: how wide the picture is wanted at least, when the file has it. */
@Composable
internal fun gameLook(game: MenuGame, marquee: Boolean, px: Int = 640): GameLook {
    val look by produceState(GameLook(null, SheetArt.known(game.key) ?: PlayInk.tone(nameOf(game)), false), game.key, marquee, px) {
        val picture = async(Dispatchers.IO) { SheetArt.look(game.key, px) }
        val soon = if (marquee || SheetArt.known(game.key) == null) withTimeoutOrNull(INK_WAIT_MS) { picture.await() } else null
        // Never another colour while it is in sight: a late one is for the next time.
        val ink = SheetArt.known(game.key) ?: PlayInk.tone(nameOf(game))
        value = GameLook(soon?.takeIf { marquee }?.asImageBitmap(), ink, true)
        if (marquee && soon == null) picture.await()?.let { value = GameLook(it.asImageBitmap(), ink, true) }
    }
    return look
}

private fun nameOf(game: MenuGame): String = game.title ?: Tx.s(R.string.screens_menu)

/** The achievements earned and all there are, as kept on disk; nobody is asked. Null without a set. */
@Composable
internal fun gameTrophies(game: MenuGame): Pair<Int, Int>? = progressOf(game, false).count

/** What the sheet says of the game: its name, the time, the clock. It looks again once a minute, for as long as it is shown. */
@Composable
internal fun gameFacts(game: MenuGame, art: ImageBitmap?, trophies: Pair<Int, Int>?): SheetFacts {
    val ctx = LocalContext.current
    val now by produceState(WallClock.now()) {
        while (true) { kotlinx.coroutines.delay(60_000L - WallClock.now() % 60_000L); value = WallClock.now() }
    }
    val power by produceState<Pair<Int, Boolean>?>(null, now) { value = withContext(Dispatchers.IO) { SystemControls.battery(ctx) } }
    val sitting = if (game.title != null && game.start > 0) now - game.start else -1L
    return SheetFacts(
        title = nameOf(game),
        now = sitting.takeIf { it >= 0 }?.let(::sheetTime),
        // Not on the first sitting, when it would say the same again.
        total = game.key?.takeIf { sitting >= 0 }?.let { Store.meta[it]?.playSeconds ?: 0L }?.takeIf { it >= 60 }?.let { Tx.s(R.string.screens_comp_in_total, sheetTime(it * 1000 + sitting)) },
        art = art, trophies = trophies, clock = Clock.format(Date(now)),
        battery = power?.let { batteryText(it.first, false) }?.ifEmpty { null }, charging = power?.second == true,
    )
}

/** Play time with its minutes in the short form throughout: this sitting and all of them stand on one line. */
internal fun sheetTime(ms: Long): String = (ms / 60_000).toInt().let { m -> if (m in 1..59) Tx.s(R.string.screens_row_minutes, m) else sessionText(ms, seconds = false) }

/** A row's name and picture: the companion's for what the companion has too. */
private fun look(i: MenuItem, armed: Boolean = false): Pair<String, Glyph> = when (i) {
    MenuItem.Resume -> Tx.s(R.string.home_running_hint_resume) to Glyph.Play
    MenuItem.Home -> Tx.s(R.string.monitor_hub_home) to Glyph.Home
    MenuItem.Close -> Tx.s(if (armed) R.string.home_live_close_armed else R.string.screens_row_close_game) to Glyph.CloseWindow
    MenuItem.Screenshot -> toolLook(CompanionTool.Screenshot).let { it.first to it.third }
    MenuItem.Clip -> toolLook(CompanionTool.Clip).let { it.first to it.third }
    MenuItem.Achievements -> toolLook(CompanionTool.Achievements).let { it.first to it.third }
    MenuItem.Progress -> Tx.s(R.string.howfar_row) to Glyph.Pin
    MenuItem.Music -> Tx.s(R.string.music_title) to Glyph.Music
    MenuItem.Monitor -> Tx.s(R.string.screens_panel_monitor) to Glyph.Monitor
}

/** The game's picture for the sheet and the colours made of it. The last game's colours are kept, never a picture. */
internal object SheetArt {
    @Volatile private var kept: Pair<String, PlayInk.Tone>? = null

    fun known(key: String?): PlayInk.Tone? = kept?.takeIf { it.first == key }?.second

    /** The picture, small, and its colours remembered. Blocking. Null for a game without one, or a hidden one. */
    fun look(key: String?, px: Int = 640): Bitmap? = runCatching {
        val g = key?.let(Libraries::byKey)?.takeIf { !Privacy.isHidden(it) } ?: return null
        val lib = Libraries.of(g) ?: return null
        val b = (lib.hero(g) ?: lib.box(g))?.let { small(it, px) }
        kept = g.key to (b?.let { PlayInk.tone(it) } ?: PlayInk.tone(g.title))
        b
    }.getOrNull()

    /** No narrower than [px], by halves; 640 is the sheet at its widest on a sharp screen. */
    internal fun small(f: File, px: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= px) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = io.github.zahakj.tandem.data.Shrink.held(o.outWidth, o.outHeight, sample) })
    }
}

/** What is known of the game's set: [found], or nothing yet; [done] once it was looked for. */
private class Known(val found: RetroAchievements.Progress?, val done: Boolean) {
    val count: Pair<Int, Int>? get() = found?.takeIf { it.total > 0 }?.let { it.earned to it.total }
}

/**
 * The set as it was kept on disk. Only with the list open ([ask]) and nothing kept is RetroAchievements asked, once, as on
 * the companion's page (RaCompanion.kt).
 */
@Composable
private fun progressOf(game: MenuGame, ask: Boolean): Known {
    val known by produceState(Known(null, false), game.key, ask) {
        // Left while nothing was found: the page says the same while it fades.
        if (value.found != null || value.done && !ask) return@produceState
        val g = game.key?.let(Libraries::byKey)?.takeIf { !Privacy.isHidden(it) } ?: run { value = Known(null, true); return@produceState }
        val kept = RetroAchievements.stored(g)
        value = Known(kept, kept != null)
        if (kept == null && ask) value = Known(RetroAchievements.progress(g), true)
    }
    return known
}

/** The set, those still to get first, one line of what each asks for. Up and Down go through it, L1 and R1 five at a time. */
@Composable
private fun AchievementsSheet(state: MenuState, known: Known, ink: PlayInk, shown: Float, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier, back: () -> Unit) {
    SheetFrame(ink, shown, shape, modifier) {
        val p = known.found
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(toolLook(CompanionTool.Achievements).first, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p != null && p.total > 0) {
                    SheetLine(p.earned.toFloat() / p.total, ink, Modifier.width(72.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(ltr("${p.earned} / ${p.total}"), style = MaterialTheme.typography.labelLarge, color = ink.mark, maxLines = 1)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (p == null || p.achievements.isEmpty()) {
                    state.count = 0
                    NoAchievements(known, ink, Modifier.align(Alignment.CenterStart))
                } else AchievementRows(state, p, ink)
            }
            SheetHints(listOf(SheetHint("B", Tx.s(R.string.common_back), Glyph.Back)), ink, Modifier.padding(horizontal = 6.dp)) { back() }
        }
    }
}

/** Nothing to show yet, or at all, and why. */
@Composable
private fun NoAchievements(known: Known, ink: PlayInk, modifier: Modifier = Modifier) {
    val p = known.found
    val (title, text) = when {
        !known.done -> R.string.accounts_steam_fetching to R.string.accounts_achievements_loading_text
        p == null -> R.string.accounts_achievements_failed to if (NetGate.closed) R.string.accounts_ra_list_private else R.string.accounts_ra_list_failed_text
        else -> R.string.accounts_steam_nothing to R.string.accounts_ra_list_none_text
    }
    Column(modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Tx.s(title), style = MaterialTheme.typography.titleSmall, color = ink.ink)
        Text(Tx.s(text), style = MaterialTheme.typography.labelLarge, color = ink.quiet)
    }
}

@Composable
private fun AchievementRows(state: MenuState, p: RetroAchievements.Progress, ink: PlayInk) {
    val list = remember(p) { achievementLine(p) }
    LaunchedEffect(list) { state.count = list.size }
    val scroll = rememberLazyListState()
    // Set as close as the words of the home.
    val small = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)
    // The highlighted one stays whole and clear of the fading ends, with a bit of the next in sight.
    val clear = with(LocalDensity.current) { 40.dp.toPx() }
    LaunchedEffect(state.row, list) {
        val info = scroll.layoutInfo
        val seen = info.visibleItemsInfo.firstOrNull { it.index == state.row }
        if (seen == null) { if (info.totalItemsCount > 0) scroll.animateScrollToItem((state.row - 1).coerceAtLeast(0)); return@LaunchedEffect }
        val over = seen.offset - (info.viewportStartOffset + clear)
        val under = seen.offset + seen.size - (info.viewportEndOffset - clear)
        if (under > 0) scroll.animateScrollBy(under) else if (over < 0) scroll.animateScrollBy(over)
    }
    LazyColumn(
        Modifier.fillMaxSize().fadingEdges(scroll), state = scroll,
        contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(list, key = { _, a -> "${a.id}:${a.order}" }) { n, a ->
            val on = state.row == n
            // Earned: bright, its badge in full and a tick. Still to get: quiet, its badge dim.
            val first = if (on) ink.onMark else if (a.earned) ink.ink else ink.quiet
            val second = if (on) ink.onMark else ink.quiet
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (on) Modifier.background(ink.mark) else Modifier)
                    .semantics { selected = on }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RaBadge(a, 36.dp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(a.title, style = MaterialTheme.typography.titleSmall, color = first, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.description, style = small, color = second, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (a.earned) Box(Modifier.size(22.dp).background(if (on) ink.onMark else ink.mark, CircleShape).padding(4.dp)) { TickMark(if (on) ink.mark else ink.onMark) }
                else Text(Tx.p(R.plurals.accounts_ra_list_pts, a.points), style = small, color = second, maxLines = 1)
            }
        }
    }
}

/** A row's name where no game runs, and its line picture. */
internal fun menuLabel(i: MenuItem): String = look(i).first
internal fun menuGlyph(i: MenuItem): Glyph = look(i).second
