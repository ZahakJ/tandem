package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableLongStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.audio.Tracks
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.music.Again
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.MusicCovers
import io.github.zahakj.tandem.music.MusicLib
import io.github.zahakj.tandem.music.Piece
import io.github.zahakj.tandem.music.Playing
import io.github.zahakj.tandem.music.Record
import io.github.zahakj.tandem.music.Shelf
import io.github.zahakj.tandem.music.Sleepy
import io.github.zahakj.tandem.music.Tune
import io.github.zahakj.tandem.music.TuneRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File

/*
 * The music app (Route.Tool("music")): a wall of covers, and the room a song plays in (MusicScene.kt). In the room the
 * controller moves through the songs whichever screen they are on: up and down choose, A plays, left and right are the song
 * before and after, L2 and R2 go back and on within it. With two screens the songs and the controls are on the lower one.
 */

/** Something on the wall: what it holds, and which of its songs it stands for (one of Tandem's own). */
data class Chosen(val from: From, val at: Int = -1)

object MusicUi {
    const val ID = "music"
    const val MENU = "music"
    val route: Route get() = Route.Tool(ID)

    /** What the room shows; null: the wall. */
    var from by mutableStateOf<From?>(null)
        private set
    var pieces by mutableStateOf<List<Piece>>(emptyList())
        private set
    /** The song the controller is on. */
    var cursor by mutableIntStateOf(0)

    /** What the controller is on among the covers, for the lower screen and the light on the wall. */
    var chosen by mutableStateOf<Chosen?>(null)

    val active: Boolean get() = Nav.route == route
    /** The room shows what is playing (rather than an album only looked at): that very list, as songs come and go in Favorites. */
    val here: Boolean get() = Album.on && Album.from == from && Album.list() === pieces

    fun open(ctx: Context) {
        MusicLib.open(ctx)
        if (Album.on) enter(Album.from!!, Album.list(), Album.index) else from = null
        if (!active) Nav.go(route)
    }

    fun enter(f: From, list: List<Piece>, at: Int = 0) {
        val on = Album.list()
        pieces = if (Album.on && Album.from == f && on.size == list.size && on.indices.all { on[it].same(list[it]) }) on else list
        cursor = at.coerceIn(0, maxOf(0, list.size - 1)); from = f
    }

    /** A tap on song [i] of [list], what [f] holds now; the one playing may come from the list as it was. */
    fun tap(ctx: Context, f: From, list: List<Piece>, i: Int) {
        val at = if (Album.on && Album.from == f) Album.list().indexOfFirst { it.same(list[i]) } else -1
        if (at >= 0) { enter(f, Album.list(), at); press(ctx, at) } else { enter(f, list, i); press(ctx, i) }
    }

    /** Nobody looks and nothing plays. */
    fun letGo() { from = null; pieces = emptyList() }

    /** Back to the wall, onto the cover whose room this was. */
    fun leave() {
        hung(from, pieces.getOrNull(cursor)?.own?.id)?.let { FocusMemory.remember(route.key, it) }
        from = null; pieces = emptyList(); Nav.focusTick++
    }

    /** The key on the wall of what [f] holds; Tandem's own songs hang there one by one. */
    private fun hung(f: From?, own: String?): String? = when (f) {
        From.Songs -> "songs"
        From.Loved -> "loved"
        is From.Album -> f.key
        From.Own -> own?.let { "own:$it" }
        null -> null
    }

    fun move(by: Int): Boolean {
        val to = (cursor + by).coerceIn(0, maxOf(0, pieces.size - 1))
        if (to == cursor) return false
        cursor = to
        Sounds.move()
        return true
    }

    /** A or a tap on song [i]: it plays, or pauses when it is the one playing. */
    fun press(ctx: Context, i: Int) {
        cursor = i
        when {
            here && Album.index == i -> Album.playPause()
            here -> Album.jump(i)
            else -> from?.let { Album.play(ctx, it, pieces, i) }
        }
    }

    /** Play and pause for the whole room, whatever song the controller is on. */
    fun playPause(ctx: Context) { if (here) Album.playPause() else press(ctx, cursor) }

    fun go(by: Int) { if (!here) return; if (by > 0) Album.next() else Album.previous(); cursor = Album.index }

    fun love(p: Piece) {
        val t = p.tune ?: return
        val on = !loved(p)
        MusicStore.update { m -> m.copy(loved = if (on) m.loved + TuneRef.of(t) else m.loved.filter { it.path != t.path }) }
        if (on) Sounds.favorite() else Sounds.toggle(false)
    }

    fun loved(p: Piece): Boolean = p.tune?.let { t -> MusicStore.prefs.loved.any { it.path == t.path } } == true

    fun title(f: From, shelf: Shelf): String = when (f) {
        is From.Album -> shelf.record(f.key)?.title.orEmpty()
        From.Songs -> Tx.s(R.string.music_all)
        From.Loved -> Tx.s(R.string.music_loved)
        From.Own -> "Tandem"
    }

    fun menu() {
        val p = MusicStore.prefs
        val s = Album.timer
        val now = pieces.getOrNull(cursor)
        fun onOff(id: String, label: Int, glyph: Glyph, on: Boolean, set: (Boolean) -> Unit) =
            MenuAction(id, Tx.s(label), glyph, Palette.Lavender, value = Tx.s(if (on) R.string.common_on else R.string.common_off)) { set(!on); Sounds.toggle(!on); Album.settings() }
        ToolMenu.open(MENU, buildList {
            if (now?.tune != null) add(MenuAction("love", Tx.s(if (loved(now)) R.string.music_unlove else R.string.music_love), Glyph.Heart, Palette.Peach, sub = now.tune.title) { love(now) })
            if (from != null && from != From.Own) {
                add(onOff("shuffle", R.string.music_shuffle, Glyph.Shuffle, p.shuffle) { Album.shuffle(it) })
                add(MenuAction("again", Tx.s(R.string.music_again), Glyph.Refresh, Palette.Mint, value = Tx.s(again(p.again)), choices = Again.entries.map { a -> MenuChoice(Tx.s(again(a)), a == p.again) { Album.again(a) } }) {})
            }
            if (Album.on) add(MenuAction("timer", Tx.s(R.string.music_timer), Glyph.Timer, Palette.Sky, value = when (s) { null -> Tx.s(R.string.common_off); Sleepy.EndOfSong -> Tx.s(R.string.music_timer_song); is Sleepy.At -> minutes(((s.at - android.os.SystemClock.elapsedRealtime()) / 60_000 + 1).toInt()) },
                choices = listOf(MenuChoice(Tx.s(R.string.common_off), s == null) { Album.sleepIn(null) }) +
                    listOf(15, 30, 60).map { m -> MenuChoice(minutes(m), false) { Album.sleepIn(m * 60_000L) } } +
                    listOfNotNull(MenuChoice(Tx.s(R.string.music_timer_song), s == Sleepy.EndOfSong) { Album.sleepAfterSong() }.takeIf { Album.now?.own == null })) {})
            from?.takeIf { it != From.Own }?.let { f -> games(f)?.let(::add) }
            add(onOff("games", R.string.music_in_games, Glyph.Gamepad, p.inGames) { on -> MusicStore.update { it.copy(inGames = on) } })
            add(onOff("off", R.string.music_screen_off, Glyph.Moon, p.screenOff) { on -> MusicStore.update { it.copy(screenOff = on) } })
            add(onOff("sign", R.string.music_sign, Glyph.Eye, p.sign) { on -> MusicStore.update { it.copy(sign = on) } })
            // Whatever plays, Tandem's own menu music too.
            if (Album.on || Store.settings.look.music && !Music.stopped) add(MenuAction("stop", Tx.s(R.string.music_stop), Glyph.Close, Palette.Peach) { Music.stopMusic() })
            add(MenuAction("folders", Tx.s(R.string.music_folders), Glyph.Folder, Palette.Butter, opens = true) { folders() })
        })
    }

    /** The folders with songs, in the menu's place: another one, or one of the player's taken out. */
    private fun folders() {
        val own = MusicStore.prefs.folders
        ToolMenu.open(MENU, listOf(MenuAction("add", Tx.s(R.string.music_folder_add), Glyph.Plus, Palette.Mint) { picking = true }) + own.mapIndexed { i, path ->
            MenuAction("f:$i", path.substringAfterLast('/'), Glyph.Folder, Palette.Butter, sub = path.substringBeforeLast('/'), choices = listOf(MenuChoice(Tx.s(R.string.music_folder_out), false, glyph = Glyph.Close) { folder(path, false) })) {}
        }, about = Tx.s(R.string.music_folders))
    }

    /** The system's folder picker is asked for. */
    var picking by mutableStateOf(false)

    fun folder(path: String, on: Boolean) {
        MusicStore.update { it.copy(folders = if (on) (it.folders + path).distinct() else it.folders - path) }
        io.github.zahakj.tandem.data.Stores.app?.let { MusicLib.open(it) }
    }

    /** The games the player played last, and the ones this album starts with already: a choice puts it on or takes it off. */
    private fun games(f: From): MenuAction? {
        val tied = MusicStore.prefs.games
        val last = io.github.zahakj.tandem.Collections.continuePlaying()
        val mine = io.github.zahakj.tandem.Collections.visibleGames().filter { tied[it.key] == f.id }
        val list = (mine + last).distinctBy { it.key }.take(12)
        if (list.isEmpty()) return null
        return MenuAction("tie", Tx.s(R.string.music_with_game), Glyph.Gamepad, Palette.Peach, value = when (mine.size) { 0 -> Tx.s(R.string.common_off); 1 -> mine[0].title; else -> Tx.numbers(mine.size.toString()) }, choices = list.map { g ->
            MenuChoice(g.title, tied[g.key] == f.id, art = { GameArt(g, told = true) }) { MusicStore.update { m -> m.copy(games = if (m.games[g.key] == f.id) m.games - g.key else m.games + (g.key to f.id)) } }
        }) {}
    }

    /** What the player listened to last, where they were in it; null when it is gone. */
    fun carryOn(ctx: Context) {
        val p = MusicStore.prefs.place ?: return
        val f = From.of(p.from) ?: return
        MusicLib.pieces(ctx, f) { list ->
            val at = list.indexOfFirst { if (p.own != null) it.own?.id == p.own else it.tune != null && it.tune.path == p.tune?.path }
            if (at >= 0) { Album.play(ctx, f, list, at, p.ms); if (active) enter(f, list, at) } else if (list.isNotEmpty()) { Album.play(ctx, f, list); if (active) enter(f, list) }
        }
    }

    /** Every key while the menu is open ([ToolMenu.onKey]). */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean = active && !Nav.overlayOpen && ToolMenu.onKey(code, down, repeat)

    private fun again(a: Again) = when (a) { Again.Off -> R.string.common_off; Again.All -> R.string.music_again_all; Again.One -> R.string.music_again_one }
    private fun minutes(n: Int) = Tx.p(R.plurals.music_minutes, n)

    /** "3:07", "1:02:45". */
    fun time(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(java.util.Locale.ROOT, s / 60, s % 60)
    }
}

// --- Covers ----------------------------------------------------------------------------------------------------------

/** The cover file of an album, or of one of Tandem's soundtracks. */
@Composable
private fun coverFile(ctx: Context, key: String, title: String, first: io.github.zahakj.tandem.music.Tune?): File? =
    // One that hung here before is there in the first frame: coming back from a room, every cover went blank for a moment.
    produceState(WallCovers.known["$key@${first?.changed}"], key, first?.changed) {
        value = withContext(MusicCovers.lane) { MusicCovers.file(ctx.applicationContext, key, title, first) }?.also { WallCovers.known["$key@${first?.changed}"] = it }
    }.value

/** The picture in [f]; what is in memory of it shows at once. [small]: in a pane or a line, kept apart from the wall's. */
@Composable
private fun CoverPicture(f: File, modifier: Modifier, small: Boolean = false) {
    val ctx = LocalContext.current
    coil.compose.AsyncImage(remember(f, small) { WallCovers.ask(ctx, f, small).build() }, null, WallCovers.loader(ctx), modifier, contentScale = ContentScale.Crop)
}

/** The covers of [next] made and read before they come in from below, one after the other; [px] is a cover's side. */
private suspend fun warm(ctx: Context, next: List<Hung>, px: Int) {
    val app = ctx.applicationContext
    for (h in next) {
        if (h.covers.isNotEmpty()) continue
        val first = h.record?.tunes?.firstOrNull()
        val f = withContext(MusicCovers.lane) { MusicCovers.file(app, h.key, h.title, first) } ?: continue
        WallCovers.known["${h.key}@${first?.changed}"] = f
        WallCovers.loader(app).execute(WallCovers.ask(app, f, false).size(px).scale(coil.size.Scale.FILL).build())
    }
}

/**
 * The covers in memory: about two screens of them, apart from the home's own pictures, so running past hundreds of albums
 * neither fills the memory nor pushes the home's out. Dropped with the page.
 */
internal object WallCovers {
    private const val MOST = 12 * 1024 * 1024
    private var made: coil.ImageLoader? = null
    fun loader(ctx: Context): coil.ImageLoader = made ?: coil.Coil.imageLoader(ctx.applicationContext).newBuilder()
        .memoryCache { coil.memory.MemoryCache.Builder(ctx.applicationContext).maxSizeBytes(MOST).build() }.bitmapFactoryMaxParallelism(2).build().also { made = it }
    /** The files found since the page opened, by album. Main thread. */
    val known = HashMap<String, File>()
    fun ask(ctx: Context, f: File, small: Boolean): coil.request.ImageRequest.Builder {
        val key = coil.memory.MemoryCache.Key(if (small) "${f.path}#small" else f.path)
        return coil.request.ImageRequest.Builder(ctx).data(f).memoryCacheKey(key).placeholderMemoryCacheKey(key)
    }
    fun drop() { made?.memoryCache?.clear(); known.clear() }
    val held: Int get() = made?.memoryCache?.size ?: 0
}

/** Two rows of covers. */
private const val WARM = 12

/** The last two rooms' light, so going back and forth shows at once; nothing else keeps a large cover. */
private val lights = android.util.LruCache<String, CoverLight>(2)

@Composable
private fun lightOf(ctx: Context, p: Piece?): CoverLight? {
    if (p == null) return null
    val key = p.own?.let { "own:${it.id}" } ?: MusicCovers.keyOf(p.tune!!)
    return produceState(lights.get(key), key) {
        value = lights.get(key) ?: withContext(Dispatchers.IO) {
            val t = p.tune
            (if (t != null) MusicCovers.file(ctx.applicationContext, t) else MusicCovers.file(ctx.applicationContext, key, p.own!!.title, null))?.let(MusicCovers::large)?.let(CoverLight::of)
        }?.also { lights.put(key, it) }
    }.value
}

// --- The page --------------------------------------------------------------------------------------------------------

@Composable
fun MusicScreen() {
    val ctx = LocalContext.current
    val open = toolActive(MusicUi.ID)
    val active = open && !ToolMenu.isOf(MusicUi.MENU)
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) treePath(uri)?.let { MusicUi.folder(it, true) } ?: Toasts.show(Tx.s(R.string.music_folder_not))
    }
    LaunchedEffect(MusicUi.picking) { if (MusicUi.picking) { MusicUi.picking = false; runCatching { pick.launch(null) } } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { ToolMenu.drop(MusicUi.MENU); lights.evictAll(); WallCovers.drop(); MusicLib.rest(); io.github.zahakj.tandem.MemoryRest.soon() } }
    LaunchedEffect(Unit) { Selection.current = Selected.Home; if (!MusicLib.ready) MusicLib.open(ctx) }
    BackHandler(enabled = active && MusicUi.from != null) { MusicUi.leave() }
    InterceptButtons(open) { b ->
        if (ToolMenu.isOf(MusicUi.MENU)) return@InterceptButtons ToolMenu.onButton(b)
        if (b == Button.Y) { MusicUi.menu(); return@InterceptButtons true }
        if (MusicUi.from == null) { if (b == Button.X) { if (Album.on) Album.playPause() else MusicUi.carryOn(ctx); return@InterceptButtons true }; return@InterceptButtons false }
        when (b) {
            Button.X -> { MusicUi.playPause(ctx); true }
            Button.L1 -> { MusicUi.go(-1); true }
            Button.R1 -> { MusicUi.go(1); true }
            Button.L2 -> { if (MusicUi.here) Album.seek(Album.position() - 10_000); true }
            Button.R2 -> { if (MusicUi.here) Album.seek(Album.position() + 10_000); true }
            Button.Favourite -> { MusicUi.pieces.getOrNull(MusicUi.cursor)?.let(MusicUi::love); true }
            else -> false
        }
    }
    Box(Modifier.fillMaxSize()) {
        Comes(MusicUi.from != null) { if (it) Room() else Wall() }
        ToolMenuCard(MusicUi.MENU, page = true)
    }
}

/** One thing on the wall. */
private class Hung(val key: String, val title: String, val by: String, val from: From, val record: Record? = null, val own: String? = null, /** Songs whose covers make its picture. */ val covers: List<Tune> = emptyList()) {
    val chosen: Chosen get() = Chosen(from, own?.let { Tracks.ids.indexOf(it) } ?: -1)
}

/** The wall and the room take turns: the one that comes does so softly. Half there from its first frame: from nothing, the screen went empty for a blink. */
@Composable
private fun Comes(room: Boolean, content: @Composable (Boolean) -> Unit) {
    val opened = remember { booleanArrayOf(false) }
    androidx.compose.runtime.key(room) {
        val still = showcaseStill()
        val shown = remember { androidx.compose.animation.core.Animatable(if (opened[0] && !still) .5f else 1f) }
        LaunchedEffect(Unit) { opened[0] = true; shown.animateTo(1f, androidx.compose.animation.core.tween(170)) }
        // Each thing drawn paler by itself: a layer for the whole screen would keep some 8 MB of graphics memory for these few frames.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }) { content(room) }
    }
}

@Composable
private fun Wall() {
    val ctx = LocalContext.current
    val shelf = MusicLib.shelf
    val loved = MusicStore.prefs.loved
    val mine = remember(shelf, loved, Tx.s(R.string.music_all)) {
        buildList {
            if (shelf.tunes.isNotEmpty()) add(Hung("songs", Tx.s(R.string.music_all), Tx.p(R.plurals.music_songs, shelf.tunes.size), From.Songs, covers = shelf.records.take(4).map { it.tunes.first() }))
            // Only those that are here: a card taken out takes its songs along, and they come back with it.
            val here = loved.mapNotNull(shelf::find)
            if (here.isNotEmpty()) add(Hung("loved", Tx.s(R.string.music_loved), Tx.p(R.plurals.music_songs, here.size), From.Loved, covers = listOf(here.last())))
            for (r in shelf.records) add(Hung(r.key, r.title, r.artist, From.Album(r.key), record = r))
        }
    }
    val own = remember { Tracks.songs.map { Hung("own:${it.id}", it.title, "Tandem", From.Own, own = it.id) } }
    val all = mine + own
    val route = MusicUi.route.key
    val keys = remember(all) { all.map { it.key } }
    val target = rememberFocusTarget(route, keys)
    val grid = rememberRouteGridState(route)
    // The first songs came in while only Tandem's own hung here: the wall begins with them,
    // wherever the player is by then. They would come in above what shows, and nobody would know.
    var bare by remember { mutableStateOf(mine.isEmpty()) }
    LaunchedEffect(mine.isEmpty()) {
        if (bare && mine.isNotEmpty()) {
            FocusMemory.promise(route, mine.first().key, goes = true)
            FocusMemory.remember(route, mine.first().key); grid.scrollToItem(0); Nav.focusTick++
        }
        bare = mine.isEmpty()
    }
    // What the controller was on may hang further down than the wall shows: it isn't there to be highlighted until it is.
    LaunchedEffect(target, keys) {
        androidx.compose.runtime.withFrameNanos { }
        val at = keys.indexOf(target)
        if (at < 0 || grid.layoutInfo.visibleItemsInfo.any { it.key == target }) return@LaunchedEffect
        val note = if (MusicLib.ready && shelf.tunes.isEmpty()) 1 else 0
        grid.scrollToItem(note + at + if (at >= mine.size) 1 else 0)
    }
    LaunchedEffect(target, keys) { all.firstOrNull { it.key == target }?.let { MusicUi.chosen = it.chosen } }
    // Standing still, the next two rows are made ready, so nothing empty comes in from below.
    LaunchedEffect(grid, all, mine.size) {
        androidx.compose.runtime.snapshotFlow { if (grid.isScrollInProgress) null else grid.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index to it.size.width } }.collectLatest { at ->
            if (at == null) return@collectLatest
            delay(120)
            val from = all.indexOfFirst { it.key == grid.layoutInfo.visibleItemsInfo.lastOrNull()?.key } + 1
            if (from > 0) warm(ctx, all.drop(from).take(WARM), grid.layoutInfo.visibleItemsInfo.minOf { it.size.width })
        }
    }
    val small = ScreenRoles.oneScreen && LocalDensity.current.fontScale > 1.15f
    Box(Modifier.fillMaxSize()) {
    WallLight(chosenLight(ctx), TopBarHeight)
    LazyVerticalGrid(
        GridCells.Adaptive(if (small) 132.dp else 118.dp), Modifier.fillMaxSize().padding(bottom = if (KeyHints.here) OneFoot.room else 0.dp).fadingEdges(grid), grid,
        PaddingValues(start = 28.dp, end = 28.dp, top = FocusRoom, bottom = FocusRoom),
        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (MusicLib.ready && shelf.tunes.isEmpty()) item("none", span = { GridItemSpan(maxLineSpan) }) {
            Text(Tx.s(if (MusicLib.reading) R.string.music_looking else R.string.music_none), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Muted)
        }
        itemsIndexed(mine, key = { _, h -> h.key }) { _, h -> HungCard(ctx, h, route, h.key == target) }
        item("tandem", span = { GridItemSpan(maxLineSpan) }) { Text(Tx.s(R.string.music_tandems), Modifier.padding(start = 6.dp, top = 6.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Muted, maxLines = 1) }
        itemsIndexed(own, key = { _, h -> h.key }) { _, h -> HungCard(ctx, h, route, h.key == target) }
    }
    Hints(Modifier.align(Alignment.BottomCenter)) { WallHints() }
    }
}

/** What the buttons do: at the foot of the page, or said by the lower screen in its own row ([KeyHints]). */
@Composable
private fun Hints(modifier: Modifier, row: @Composable () -> Unit) {
    val said: @Composable () -> Unit = if (ToolMenu.isOf(MusicUi.MENU)) ({ MenuHints() }) else row
    if (KeyHints.here) Box(modifier) { OwnFoot { said() } } else said()
}

/** The menu is open: its buttons, not those of what lies behind it. */
@Composable
private fun MenuHints() {
    ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

@Composable
private fun WallHints() {
    val place = MusicStore.prefs.place
    ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
    if (Album.on) ButtonHint("X", Tx.s(if (Album.now?.playing == true) R.string.music_pause else R.string.music_play), Palette.Sky)
    else if (place != null) ButtonHint("X", Tx.s(R.string.music_carry_on), Palette.Sky)
    ButtonHint("Y", Tx.s(R.string.music_more), Palette.Lavender, glyph = Glyph.Menu)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

@Composable
private fun HungCard(ctx: Context, h: Hung, route: String, wanted: Boolean) = Column(Modifier.fillMaxWidth()) {
    val file = if (h.covers.isEmpty()) coverFile(ctx, h.key, h.title, h.record?.tunes?.firstOrNull()) else null
    val shape = RoundedCornerShape(8.dp)
    FocusCard(Modifier.fillMaxWidth().aspectRatio(1f).takesFocus(route, h.key, wanted), glow = Palette.Lavender, shape = shape, entry = true, onFocus = { FocusMemory.remember(route, h.key); MusicUi.chosen = h.chosen }, onClick = {
        val list = From.pieces(h.from, MusicLib.shelf, MusicStore.prefs.loved)
        if (list.isNotEmpty()) {
            val playing = Album.on && Album.from == h.from
            if (h.own == null && playing) MusicUi.enter(h.from, Album.list(), Album.index)
            else MusicUi.enter(h.from, list, if (h.own != null) Tracks.ids.indexOf(h.own) else 0)
            Sounds.select()
        }
    }) {
        if (h.from == From.Songs) Box(Modifier.fillMaxSize().clip(shape)) { Panes(ctx, h.covers) }
        else if (h.from == From.Loved) Box(Modifier.fillMaxSize().clip(shape)) { HeartWindow(ctx, h.covers.firstOrNull()) }
        else if (file != null) CoverPicture(file, Modifier.fillMaxSize().clip(shape))
    }
    Text(h.title, Modifier.padding(start = 3.dp, end = 3.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(h.by, Modifier.padding(horizontal = 3.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** All songs: one window of four panes, an album in each. With fewer albums they come again, never beside themselves. */
@Composable
private fun Panes(ctx: Context, tunes: List<Tune>) {
    val order = when (tunes.size) { 0 -> emptyList(); 1 -> listOf(0, 0, 0, 0); 2 -> listOf(0, 1, 1, 0); 3 -> listOf(0, 1, 2, 0); else -> listOf(0, 1, 2, 3) }
    Column(Modifier.fillMaxSize().background(Palette.CardHigh).padding(5.dp), Arrangement.spacedBy(4.dp)) {
        for (row in order.chunked(2)) Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { for (i in row) CoverPane(ctx, tunes[i], Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))) }
    }
}

@Composable
private fun CoverPane(ctx: Context, t: Tune, modifier: Modifier) {
    val r = MusicLib.shelf.recordOf(t)
    val f = coverFile(ctx, MusicCovers.keyOf(t), r?.title.orEmpty(), r?.tunes?.first() ?: t)
    Box(modifier.background(Palette.Card)) { if (f != null) CoverPicture(f, Modifier.fillMaxSize(), small = true) }
}

/** Favorites: a window in the shape of a heart, onto the cover of the song loved last, in the dark of that same cover. */
@Composable
private fun HeartWindow(ctx: Context, t: Tune?) = Box(Modifier.fillMaxSize().background(Palette.CardHigh), contentAlignment = Alignment.Center) {
    if (t == null) { Box(Modifier.size(38.dp)) { GlyphIcon(Glyph.Heart, Palette.Text) }; return@Box }
    CoverPane(ctx, t, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .58f)))
    CoverPane(ctx, t, Modifier.fillMaxSize(.66f).clip(HeartShape).border(2.dp, Color.White.copy(alpha = .75f), HeartShape))
}

private val HeartShape = androidx.compose.foundation.shape.GenericShape { s, _ ->
    val w = s.width; val h = s.height
    moveTo(w * .5f, h * .94f)
    cubicTo(w * .16f, h * .70f, 0f, h * .52f, 0f, h * .32f)
    cubicTo(0f, h * .14f, w * .13f, h * .04f, w * .27f, h * .04f)
    cubicTo(w * .37f, h * .04f, w * .46f, h * .10f, w * .5f, h * .19f)
    cubicTo(w * .54f, h * .10f, w * .63f, h * .04f, w * .73f, h * .04f)
    cubicTo(w * .87f, h * .04f, w, h * .14f, w, h * .32f)
    cubicTo(w, h * .52f, w * .84f, h * .70f, w * .5f, h * .94f)
    close()
}

/** The light of the cover the controller stays on; while it runs past the covers, the last one's. */
@Composable
private fun chosenLight(ctx: Context): CoverLight? {
    val c = MusicUi.chosen
    var rests by remember { mutableStateOf(c) }
    LaunchedEffect(c) { if (rests != null) delay(180); rests = c }
    val piece = remember(rests, MusicLib.shelf, MusicStore.prefs.loved) { rests?.let { r ->
        when (r.from) {
            From.Songs -> MusicLib.shelf.records.firstOrNull()?.tunes?.firstOrNull()?.let { Piece(it) }
            From.Loved -> MusicStore.prefs.loved.asReversed().firstNotNullOfOrNull(MusicLib.shelf::find)?.let { Piece(it) }
            From.Own -> Tracks.songs.getOrNull(maxOf(0, r.at))?.let { Piece(own = it) }
            is From.Album -> MusicLib.shelf.record(r.from.key)?.tunes?.firstOrNull()?.let { Piece(it) }
        }
    } }
    return lightOf(ctx, piece)
}

/** The time line's own room on the floor of a small room. */
private val timeRoom: Dp @Composable get() = 30.dp + 18.dp * LocalDensity.current.fontScale

/**
 * Where the cover hangs in a wide room, and in one that shares its wall with the songs ([alone]): there the floor has
 * the room of what stands on it ([foot]), and the light keeps clear of the time at its far end.
 */
internal fun roomPlan(alone: Boolean, rtl: Boolean, foot: Dp): (Size, Density) -> RoomPlan = { s, d ->
    val side = if (alone) minOf(s.width * .34f, s.height * .50f) else s.height * .47f
    val left = if (alone) with(d) { 26.dp.toPx() } else s.width * .11f
    RoomPlan(s, Rect(Offset(if (rtl) s.width - left - side else left, s.height * if (alone) .10f else .13f), Size(side, side)), if (alone) s.height - with(d) { foot.toPx() } else s.height * .70f, if (!alone) 0f..1f else if (rtl) .24f..1f else 0f.. .76f)
}

/** The song's place, 0 to 1, told once a second while it plays and somebody looks. */
@Composable
private fun rememberPlace(): () -> Long {
    val at = remember { mutableLongStateOf(Album.position()) }
    val seen = rememberResumed()
    val p = Album.now
    LaunchedEffect(p, seen, Album.moves) {
        at.longValue = Album.position()
        while (seen && p?.playing == true && p.own == null) { delay(1000 - Album.position() % 1000 + 10); at.longValue = Album.position() }
    }
    return { at.longValue }
}

@Composable
private fun Room() {
    val ctx = LocalContext.current
    val alone = ScreenRoles.alone
    val here = MusicUi.here
    val shown = MusicUi.pieces.getOrNull(if (here) Album.index else MusicUi.cursor)
    val light = lightOf(ctx, shown)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val place = rememberPlace()
    val foot = OneFoot.room + timeRoom
    // One of Tandem's own never ends, and with Reduce motion nothing moves: the light stands in the middle.
    val still = io.github.zahakj.tandem.data.Store.settings.reduceMotion
    val progress: () -> Float = { val n = if (MusicUi.here) Album.length() else 0; val f = if (shown?.endless == true || still) .5f else if (n > 0) place().toFloat() / n else 0f; if (rtl) 1f - f else f }
    Box(
        Modifier.fillMaxSize().takesFocus(MusicUi.route.key, "room", true).onPreviewKeyEvent { e ->
            val by = when (e.key) { Key.DirectionUp -> -1; Key.DirectionDown -> 1; Key.DirectionLeft, Key.DirectionRight -> 0; else -> null } ?: return@onPreviewKeyEvent false
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent by != -1 || MusicUi.cursor > 0
            if (by == 0) { if (e.nativeKeyEvent.repeatCount == 0) MusicUi.go(if (e.key == Key.DirectionRight) 1 else -1); return@onPreviewKeyEvent true }
            // Up from the first song goes to the bar.
            MusicUi.move(by) || by > 0
        }.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { MusicUi.press(ctx, MusicUi.cursor) },
    ) {
        if (light != null) WindowRoom(light, remember(alone, rtl, foot) { roomPlan(alone, rtl, foot) }, progress, Modifier.fillMaxSize(), TopBarHeight)
        if (shown != null) BoxWithConstraints(Modifier.fillMaxSize()) {
            if (!alone) Words(shown, Modifier.padding(start = maxWidth * .11f + maxHeight * .47f + 36.dp, end = 36.dp, top = maxHeight * .13f).height(maxHeight * .47f), big = true)
            else {
                val side = minOf(maxWidth * .34f, maxHeight * .50f)
                Column(Modifier.fillMaxSize().padding(bottom = OneFoot.room)) {
                    Row(Modifier.weight(1f).fillMaxWidth().padding(start = 26.dp + side + 20.dp, end = 10.dp)) {
                        Column(Modifier.fillMaxSize()) {
                            Words(shown, Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp), big = false)
                            RoomSongs(Modifier.weight(1f).fillMaxWidth().padding(bottom = 9.dp))
                            Box(Modifier.fillMaxWidth().height(timeRoom)) { if (here) PlayerWay { TimeLine(place, Modifier.fillMaxWidth().padding(horizontal = 12.dp), small = true) } }
                        }
                    }
                }
            }
        }
        Hints(Modifier.align(Alignment.BottomCenter)) { RoomHints() }
    }
}


@Composable
private fun RoomHints() {
    ButtonHint("A", Tx.s(R.string.music_play), Palette.Mint)
    ButtonHint("Y", Tx.s(R.string.music_more), Palette.Lavender, glyph = Glyph.Menu)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

@Composable
private fun Words(p: Piece, modifier: Modifier, big: Boolean) = Column(modifier, verticalArrangement = Arrangement.spacedBy(if (big) 4.dp else 0.dp, if (big) Alignment.CenterVertically else Alignment.Top)) {
    val t = MaterialTheme.typography
    val album = p.own?.mood ?: p.tune?.let { MusicLib.shelf.recordOf(it)?.title }.orEmpty()
    Text(p.own?.title ?: p.tune!!.title, style = (if (big) t.displaySmall else t.titleLarge).copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis)
    val by = if (p.own != null) "Tandem" else p.tune!!.artist
    if (by.isNotEmpty()) Text(by, style = if (big) t.titleLarge else t.labelLarge, color = Palette.Text.copy(alpha = .82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (big && album.isNotEmpty()) Text(album, style = t.titleMedium, color = Palette.Text.copy(alpha = .66f), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The songs of the room, by touch and by the controller ([MusicUi.cursor]; not [lit] while it is elsewhere). */
@Composable
internal fun RoomSongs(modifier: Modifier, lit: Boolean = true) {
    val ctx = LocalContext.current
    val from = MusicUi.from ?: return
    val state = rememberLazyListState(maxOf(0, MusicUi.cursor - 1))
    LaunchedEffect(MusicUi.cursor) { state.keepInSight(MusicUi.cursor) }
    // The song moved on by itself: the controller goes with it, unless it is somewhere else in the list.
    var last by remember { mutableIntStateOf(Album.index) }
    LaunchedEffect(Album.now?.tune, Album.now?.own) { if (MusicUi.here) { if (MusicUi.cursor == last) MusicUi.cursor = Album.index; last = Album.index } }
    SongList(from, MusicUi.pieces, if (lit) MusicUi.cursor else -1, state, modifier) { MusicUi.press(ctx, it) }
}

/** [list], what [from] holds, with its times; [cursor] is the one the controller is on, -1 for none. */
@Composable
private fun SongList(from: From, list: List<Piece>, cursor: Int, state: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier, onPick: (Int) -> Unit) {
    val here = Album.on && Album.from == from
    LazyColumn(modifier.fadingEdges(state), state, PaddingValues(vertical = 8.dp)) {
        itemsIndexed(list, key = { i, _ -> i }) { i, p ->
            val on = here && Album.now?.let { it.tune?.path == p.tune?.path && it.own == p.own?.id } == true
            val at = i == cursor
            Row(
                Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp)).background(if (at) Palette.Text.copy(alpha = .10f) else Color.Transparent)
                    .clickable { Sounds.select(); onPick(i) }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                    if (on) Box(Modifier.size(15.dp)) { GlyphIcon(if (Album.now?.playing == true) Glyph.Volume else Glyph.Pause, Palette.readable(Palette.Accent)) }
                    else Text(Tx.numbers("${p.tune?.tags?.track?.takeIf { it > 0 && from is From.Album } ?: (i + 1)}"), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
                }
                Column(Modifier.weight(1f)) {
                    Text(p.own?.title ?: p.tune!!.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (on) FontWeight.Bold else null, color = if (on) Palette.readable(Palette.Accent) else Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = p.own?.mood ?: p.tune!!.artist.takeIf { from !is From.Album }
                    if (!sub.isNullOrEmpty()) Text(sub, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (MusicUi.loved(p)) Box(Modifier.size(13.dp)) { GlyphIcon(Glyph.Heart, Palette.readable(Palette.Peach)) }
                if (p.tune != null && p.tune.ms > 0) Text(MusicUi.time(p.tune.ms), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
            }
        }
    }
}

private suspend fun androidx.compose.foundation.lazy.LazyListState.keepInSight(i: Int) {
    val v = layoutInfo.visibleItemsInfo
    val one = v.firstOrNull { it.index == i }
    val room = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
    when {
        v.isEmpty() -> scrollToItem(i)
        one == null -> scrollToItem(maxOf(0, i - 2))
        one.offset < one.size -> animateScrollToItem(maxOf(0, i - 1))
        one.offset + one.size * 2 > room -> animateScrollToItem(maxOf(0, i - maxOf(1, room / one.size - 2)))
    }
}

/** How far the song is, to be moved by a finger. [small]: both times stand together at the end, clear of the light on the floor. */
@Composable
private fun TimeLine(place: () -> Long, modifier: Modifier, small: Boolean = false) {
    val length = Album.length()
    if (Album.now?.own != null || length <= 0) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var drag by remember { mutableStateOf<Float?>(null) }
    val ink = Palette.Text
    val lit = Palette.readable(Palette.Accent)
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(30.dp)
                .pointerInput(rtl) { detectTapGestures { o -> val f = o.x / size.width; Album.seek(((if (rtl) 1 - f else f) * Album.length()).toLong()) } }
                .pointerInput(rtl) {
                    detectHorizontalDragGestures(onDragEnd = { drag?.let { Album.seek((it * Album.length()).toLong()) }; drag = null }, onDragCancel = { drag = null }) { c, _ ->
                        val f = (c.position.x / size.width).coerceIn(0f, 1f); drag = if (rtl) 1 - f else f
                    }
                }.drawBehind {
                    val f = (drag ?: (place().toFloat() / length)).coerceIn(0f, 1f)
                    val h = 4.dp.toPx(); val y = size.height / 2
                    val r = CornerRadius(h / 2)
                    drawRoundRect(ink.copy(alpha = .16f), Offset(0f, y - h / 2), Size(size.width, h), r)
                    val w = size.width * f
                    drawRoundRect(lit, Offset(if (rtl) size.width - w else 0f, y - h / 2), Size(w, h), r)
                    drawCircle(lit, 7.dp.toPx(), Offset((if (rtl) size.width - w else w).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx()), y))
                },
        )
        Row(Modifier.fillMaxWidth(), if (small) Arrangement.spacedBy(5.dp, Alignment.End) else Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.labelMedium
            Text(MusicUi.time(drag?.let { (it * length).toLong() } ?: place()), style = style, color = Palette.Muted, maxLines = 1)
            if (small) Text("/", style = style, color = Palette.Muted.copy(alpha = .6f), maxLines = 1)
            Text(MusicUi.time(length), style = style, color = Palette.Muted, maxLines = 1)
        }
    }
}

/** The lower screen: the songs and the controls of the room, or the songs of the cover the controller is on. */
@Composable
fun MusicBottomView() {
    Box(Modifier.fillMaxSize().background(Palette.Night)) {
        Comes(MusicUi.from != null) { if (it) RoomDeck() else WallDeck() }
        ToolMenuCard(MusicUi.MENU, page = false)
    }
}

/** The chosen cover's songs, laid out as in its room, so nothing jumps when it is opened; below them the song that is on. */
@Composable
private fun WallDeck() = Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = if (KeyHints.here) 10.dp else HINTS_FOOT)) {
    val ctx = LocalContext.current
    val c = MusicUi.chosen
    if (c == null) { Spacer(Modifier.weight(1f)); return@Column }
    val shelf = MusicLib.shelf
    val loved = MusicStore.prefs.loved
    val list = remember(c.from, shelf, loved.takeIf { c.from == From.Loved }) { From.pieces(c.from, shelf, loved) }
    Text(MusicUi.title(c.from, shelf), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.titleLarge, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    androidx.compose.runtime.key(c.from) {
        val state = rememberLazyListState(maxOf(0, c.at - 1))
        LaunchedEffect(c.at) { if (c.at >= 0) state.keepInSight(c.at) }
        SongList(c.from, list, c.at, state, Modifier.weight(1f).fillMaxWidth()) { MusicUi.tap(ctx, c.from, list, it) }
    }
    val p = Album.now ?: return@Column
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(72.dp).clip(RoundedCornerShape(16.dp)).clickable { Sounds.select(); MusicUi.enter(Album.from!!, Album.list(), Album.index) }) { AlbumLine(p, Palette.Muted) }
}

/**
 * The song that is on, in a piece of the companion or on a tile: its cover, its words, and play and pause under a
 * finger. Nothing in it moves by itself.
 */
@Composable
internal fun AlbumLine(p: Playing, muted: Color) = Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    AlbumCover(p, Modifier.fillMaxHeight(0.9f).aspectRatio(1f))
    Column(Modifier.weight(1f)) {
        Text(p.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (p.artist.isNotEmpty()) Text(p.artist, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Knob(if (p.playing) Glyph.Pause else Glyph.Play, if (p.playing) R.string.music_pause else R.string.music_play, 22.dp, Palette.Text) { Album.playPause() }
}

@Composable
internal fun AlbumCover(p: Playing, modifier: Modifier) {
    val r = p.tune?.let { MusicLib.shelf.recordOf(it) }
    val key = p.own?.let { "own:$it" } ?: MusicCovers.keyOf(p.tune!!)
    val f = coverFile(LocalContext.current, key, r?.title ?: if (p.own != null) p.title else p.album, r?.tunes?.first() ?: p.tune)
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Palette.CardHigh)) { if (f != null) CoverPicture(f, Modifier.fillMaxSize(), small = true) }
}

/** The cover of what can be put on, for a list of it. */
@Composable
internal fun FromCover(f: From, modifier: Modifier) {
    val r = (f as? From.Album)?.let { MusicLib.shelf.record(it.key) }
    val own = if (f == From.Own) Tracks.songs.first() else null
    val file = if (r != null || own != null) coverFile(LocalContext.current, r?.key ?: "own:${own!!.id}", r?.title ?: own!!.title, r?.tunes?.first()) else null
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Palette.CardHigh), contentAlignment = Alignment.Center) {
        if (file != null) coil.compose.AsyncImage(file, null, WallCovers.loader(LocalContext.current), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (r == null && own == null) Box(Modifier.size(34.dp)) { GlyphIcon(if (f == From.Loved) Glyph.Heart else Glyph.Music, Palette.readable(if (f == From.Loved) Palette.Peach else Palette.Lavender)) }
    }
}

/** The home's music tile: what is on, or what was last, to go on with. */
@Composable
internal fun MusicWidget(s: WidgetScope, m: Modifier) {
    val ctx = LocalContext.current
    val p = Album.now
    val place = MusicStore.prefs.place
    WidgetCard(s, m, onClick = { if (Album.on) Album.playPause() else if (place != null) MusicUi.carryOn(ctx) else MusicUi.open(ctx) }) { _, _ ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(if (s.style == "cover") 6.dp else 10.dp)) {
            val named = maxHeight > 90.dp
            val broad = maxWidth > 240.dp
            val last = place?.tune?.title ?: place?.own?.let { id -> Tracks.songs.firstOrNull { it.id == id }?.title }
            val title = p?.title ?: last ?: Tx.s(R.string.music_title)
            val by = p?.artist ?: if (last != null) Tx.s(R.string.music_carry_on) else Tx.s(R.string.music_blurb)
            val picture: @Composable (Modifier) -> Unit = { mod -> if (p != null) AlbumCover(p, mod) else Box(mod.clip(RoundedCornerShape(8.dp))) { TandemIconTile(TIcon.Music, BuiltInApps.byId(MusicUi.ID)!!.color) } }
            val words: @Composable (Modifier) -> Unit = { mod ->
                Column(mod) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(by, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val state: @Composable () -> Unit = { if (Album.on || last != null) Box(Modifier.size(20.dp)) { GlyphIcon(if (p?.playing == true) Glyph.Pause else Glyph.Play, Palette.Text) } }
            // Under a finger: the cover goes to the music app, the sign at the end to the next song. The controller has the
            // tile as a whole, and the app is one press away in the bar.
            val into = if (s.interactive) Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { Sounds.select(); MusicUi.open(ctx) }.semantics { contentDescription = Tx.s(R.string.music_title) } else Modifier
            val next: @Composable () -> Unit = { if (p != null) MusicButton(MusicDo.Next, p.playing, MusicInk.theme(), lit = false, sign = 20.dp) { if (s.interactive) MusicControl.press(ctx, it) {} } }
            when {
                s.style == "cover" -> minOf(maxWidth, maxHeight).let { side -> Box(Modifier.fillMaxSize(), Alignment.Center) { picture(Modifier.size(side)) } }
                s.style == "line" -> Column(Modifier.fillMaxSize(), Arrangement.Center) {
                    ShrinkText(title, if (broad && named) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, maxLines = 2, minScale = .7f)
                    Text(by, style = MaterialTheme.typography.labelMedium, color = s.tint(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                s.small || maxWidth < 130.dp -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { picture(Modifier.weight(1f).aspectRatio(1f, true)); if (named) Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                maxHeight > maxWidth * .8f -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) { picture(Modifier.weight(1f).aspectRatio(1f, true)); Row(verticalAlignment = Alignment.CenterVertically) { words(Modifier.weight(1f)); state() } }
                else -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { picture(Modifier.fillMaxHeight().aspectRatio(1f, true).then(into)); Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { words(Modifier); if (p != null && named) SongPlace(MusicInk.theme(), Modifier.fillMaxWidth()) }; state(); if (broad) next() }
            }
        }
    }
}

@Composable
private fun RoomDeck() {
    val ctx = LocalContext.current
    val place = rememberPlace()
    // The buttons' row has the foot to itself.
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = if (KeyHints.here) 10.dp else HINTS_FOOT)) {
        Text(MusicUi.title(MusicUi.from!!, MusicLib.shelf), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.titleLarge, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RoomSongs(Modifier.weight(1f).fillMaxWidth())
        RoomControls(ctx, place)
    }
}

/** The time line and the buttons of the room: the same way round in every language, as on any player. */
@Composable
internal fun RoomControls(ctx: Context, place: () -> Long = rememberPlace()) = PlayerWay {
    Column {
        if (MusicUi.here) TimeLine(place, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            val p = MusicStore.prefs
            val soft = Palette.Text.copy(alpha = .42f)
            val lit = Palette.readable(Palette.Accent)
            val songs = MusicUi.from != From.Own
            if (songs) Knob(Glyph.Shuffle, R.string.music_shuffle, 24.dp, if (p.shuffle) lit else soft) { Album.shuffle(!p.shuffle) }
            Knob(Glyph.Skip, R.string.music_previous, 28.dp, Palette.Text, back = true) { MusicUi.go(-1) }
            val on = MusicUi.here && Album.now?.playing == true
            Knob(if (on) Glyph.Pause else Glyph.Play, if (on) R.string.music_pause else R.string.music_play, 44.dp, Palette.Text) { MusicUi.playPause(ctx) }
            Knob(Glyph.Skip, R.string.music_next, 28.dp, Palette.Text) { MusicUi.go(1) }
            if (songs) Box {
                Knob(Glyph.Refresh, R.string.music_again, 24.dp, if (p.again == Again.Off) soft else lit) { Album.again(Again.entries[(p.again.ordinal + 1) % 3]) }
                if (p.again == Again.One) Text(Tx.numbers("1"), Modifier.align(Alignment.TopEnd).offset((-4).dp, 4.dp), style = MaterialTheme.typography.labelSmall, color = lit)
            }
        }
    }
}

/** A control: its picture and nothing round it, with a whole finger's room. [back] turns the picture round. */
@Composable
private fun Knob(glyph: Glyph, words: Int, size: Dp, color: Color, back: Boolean = false, onTap: () -> Unit) {
    val label = Tx.s(words)
    Box(Modifier.size(maxOf(56.dp, size + 20.dp)).clip(RoundedCornerShape(18.dp)).clickable { Sounds.select(); onTap() }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).graphicsLayer { scaleX = if (back) -1f else 1f }) { GlyphIcon(glyph, color) }
    }
}
