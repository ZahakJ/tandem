package io.github.zahakj.tandem.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import io.github.zahakj.tandem.data.SourceWord
import io.github.zahakj.tandem.data.Heard
import io.github.zahakj.tandem.data.systemIds
import androidx.compose.foundation.lazy.grid.GridItemSpan
import io.github.zahakj.tandem.Privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Candidate
import io.github.zahakj.tandem.data.Gallery
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.MetaField
import io.github.zahakj.tandem.data.ScrapeSource
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.zahakj.tandem.inside.GamePictures
import java.io.File

/**
 * One game's edit screen (GameEdit.kt), its artwork chooser, and the "clear downloaded media" confirmation.
 */
object GameEditor {
    /** The game whose edit screen is open (Y › Edit…), or null. */
    var editing by mutableStateOf<Game?>(null)
        private set
    /** The home-grid tile it was opened from (Y › Edit on the icon grid), for the tile's own rows; null elsewhere. */
    var tile by mutableStateOf<TileMenuTarget?>(null)
        private set
    /** The section shown, L1 / R1 stepping between them. */
    var section by mutableStateOf(GameEditSection.Art)
    /** A page shown in place of the section's rows ("slot:Box", "status", "logofit", "manual", "ra", "app"), or null. */
    var page by mutableStateOf<String?>(null)
    /** The highlighted row's id, for X (lock) and Pip's face. */
    internal var focusedRow by mutableStateOf<String?>(null)

    var artFor by mutableStateOf<Game?>(null)
        private set
    /** The kind the artwork chooser opens on. */
    var artKind by mutableStateOf(MediaKind.Box)
        private set

    /** The screen the chooser picks for (from that screen's page): the picture goes there alone. Null: it is the game's. */
    var artScreen by mutableStateOf<io.github.zahakj.tandem.data.ArtScreen?>(null)
        private set

    /** The chooser moved to [kind]. */
    internal fun kindShown(kind: MediaKind) { artKind = kind }
    var clearing by mutableStateOf<Pair<Int, Long>?>(null)
        private set
    /** Bumped after media is cleared, so sizes shown elsewhere refresh. */
    var clearCount by mutableIntStateOf(0)

    val isOpen get() = editing != null || artFor != null || clearing != null

    fun routeOf(g: Game, s: GameEditSection) = "gedit:${g.key}:${s.name}"

    /**
     * Opens [g]'s edit screen, always on Art: Find art highlighted while it lacks box art, a hero or a logo (a game
     * just added), else its box art. [from] is the home-grid tile it was opened from.
     */
    fun edit(g: Game, from: TileMenuTarget? = null) {
        artFor = null; page = null; focusedRow = null
        ActionMenu.choosing = null
        IconGrid.choosingFolder = false; IconGrid.folderPage = null
        tile = from
        val present = quickArt(g)
        section = GameEditSection.Art
        for (s in GameEditSection.entries) FocusMemory.forget(routeOf(g, s) + ":section")
        FocusMemory.remember(routeOf(g, GameEditSection.Art) + ":section", GameEditPlan.artFocus(present, searching(g)))
        editing = g
    }

    /** The artwork chooser for [g], on [kind], for one [screen] or for the game; over the edit screen when that is open (B goes back to it). */
    fun chooseArt(g: Game, kind: MediaKind = MediaKind.Box, screen: io.github.zahakj.tandem.data.ArtScreen? = null) {
        if (Privacy.isHidden(g)) { Toasts.show(Tx.s(R.string.library_edit_hidden_art)); return }
        artKind = kind; artScreen = screen; artFor = g
    }

    fun confirmClear(size: Pair<Int, Long>?) { FocusMemory.forget("clearmedia"); clearing = size ?: (0 to 0L) }

    /** Closes the chooser, back to the edit screen if it was opened from there. */
    fun closeChooser() {
        if (editing == null) { close(); return }
        Sounds.hushLanding()
        artFor = null
        Nav.focusTick++
    }

    fun close() {
        if (!isOpen) return
        editing = null; tile = null; page = null; artFor = null; clearing = null
        ActionMenu.choosing = null
        IconGrid.choosingFolder = false; IconGrid.folderPage = null
        FileChecks.clear()
        Nav.focusTick++
    }

    /** True while a scrape of [g] alone is under way (Find art). */
    fun searching(g: Game): Boolean {
        val r = Scraper.run ?: return false
        return !r.finished && (r.scope as? io.github.zahakj.tandem.data.ScrapeScope.One)?.key == g.key
    }

    /** Which of box art, hero and logo [g] has, from what is already known (a quick look, no picture decoded). */
    private fun quickArt(g: Game): Set<MediaKind> {
        val lib = Libraries.of(g) ?: return emptySet()
        return buildSet {
            if (lib.ownBox(g) != null) add(MediaKind.Box)
            if (lib.ownHero(g) != null) add(MediaKind.Hero)
            if (FileChecks.file(g.meta.logo) != null || lib.art.find(io.github.zahakj.tandem.ArtIndex.Kind.Logo, g) != null) add(MediaKind.Logo)
        }
    }
}

/** Rendered once in the app root, below the keyboard so text entry opens on top. */
@Composable
fun GameEditorOverlays() {
    GameEditHost()
    ArtChooserPanel()
    ClearMediaPanel()
}

// ---------------------------------------------------------------------------------------------------------------
// Edit details

/** A field to edit. Its words are resource ids, read when shown (FIELDS lives as long as the app). */
internal class Field(
    val id: String,
    @androidx.annotation.StringRes private val labelRes: Int,
    val show: (GameMeta, Game) -> String?,
    @androidx.annotation.StringRes private val promptRes: Int,
    val initial: (GameMeta, Game) -> String,
    /** Applies typed text; null text means "cleared". Returns null when the text isn't valid. */
    val apply: (GameMeta, String?) -> GameMeta?,
) {
    val label: String get() = Tx.s(labelRes)
    val prompt: String get() = Tx.s(promptRes)
}

internal val FIELDS = listOf(
    Field(MetaField.TITLE, R.string.library_edit_title_field, { m, g -> m.title ?: g.fileTitle }, R.string.library_edit_title_field, { _, g -> g.title }, { m, v -> m.copy(title = v) }),
    Field(MetaField.YEAR, R.string.library_edit_year, { m, _ -> m.year?.toString() }, R.string.library_edit_year_ask, { m, _ -> m.year?.toString().orEmpty() }) { m, v ->
        if (v == null) m.copy(year = null) else v.toIntOrNull()?.takeIf { it in 1950..2100 }?.let { m.copy(year = it) }
    },
    Field(MetaField.GENRES, R.string.library_edit_genres, { m, _ -> Tx.list(m.genres).ifEmpty { null } }, R.string.library_edit_genres_ask, { m, _ -> m.genres.joinToString(", ") }) { m, v ->
        m.copy(genres = v?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty())
    },
    Field(MetaField.DEVELOPER, R.string.library_edit_developer, { m, _ -> m.developer }, R.string.library_edit_developer, { m, _ -> m.developer.orEmpty() }, { m, v -> m.copy(developer = v) }),
    Field(MetaField.PUBLISHER, R.string.library_edit_publisher, { m, _ -> m.publisher }, R.string.library_edit_publisher, { m, _ -> m.publisher.orEmpty() }, { m, v -> m.copy(publisher = v) }),
    Field(MetaField.PLAYERS, R.string.library_edit_players, { m, _ -> m.players }, R.string.library_edit_players_ask, { m, _ -> m.players.orEmpty() }, { m, v -> m.copy(players = v) }),
    Field(MetaField.RATING, R.string.library_gedit_rating, { m, _ -> m.rating?.let { "★ " + String.format(Lang.locale, "%.1f", it * 5) } }, R.string.library_gedit_rating_ask,
        { m, _ -> m.rating?.let { String.format(java.util.Locale.ROOT, "%.1f", it * 5) }.orEmpty() }) { m, v ->
        if (v == null) m.copy(rating = null)
        else v.replace(',', '.').removeSuffix("/5").trim().toFloatOrNull()?.takeIf { it in 0f..5f }?.let { m.copy(rating = it / 5f) }
    },
    Field(MetaField.DESCRIPTION, R.string.library_edit_description, { m, _ -> m.description }, R.string.library_edit_description, { m, _ -> m.description.orEmpty() }, { m, v -> m.copy(description = v) }),
)

/** A kind of art on the chooser's tabs, short ("Hero", not "Hero / fanart"). */
private fun chooserLabel(k: MediaKind): String = if (k == MediaKind.Hero) Tx.s(R.string.scrape_tile_hero) else k.label

// ---------------------------------------------------------------------------------------------------------------
// Choose artwork

/** Whom the chooser picks for, kept while it slides away. */
private class ScreenPick(val screen: io.github.zahakj.tandem.data.ArtScreen?)

private val CHOOSER_KINDS = listOf(MediaKind.Box, MediaKind.Hero, MediaKind.Logo)

/** Box art is shown whole, not cropped to the tile, when the player keeps cover proportions. */
private fun wholeBox(kind: MediaKind) = kind == MediaKind.Box && Store.settings.keepCoverRatio

private fun aspect(kind: MediaKind) = when (kind) { MediaKind.Hero -> 16f / 9f; MediaKind.Logo -> 2f; else -> 1f }

/** The least the chooser's title has beside its picture before the kinds move to a line of their own. */
private val ArtChooserTitleRoom = 300.dp

/**
 * The chooser's header: the title (first) and the kinds to switch between (second). Side by side with a clear gap
 * where the title has its room; else the kinds stand under it, at the end.
 */
@Composable
private fun ArtChooserHeader(modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { ms, c ->
        val gap = 16.dp.roundToPx()
        val kinds = ms[1].measure(c.copy(minWidth = 0, minHeight = 0))
        val beside = c.maxWidth - kinds.width - gap >= ArtChooserTitleRoom.roundToPx()
        val title = ms[0].measure(androidx.compose.ui.unit.Constraints.fixedWidth(if (beside) c.maxWidth - kinds.width - gap else c.maxWidth))
        if (beside) {
            val h = maxOf(title.height, kinds.height)
            layout(c.maxWidth, h) { title.placeRelative(0, (h - title.height) / 2); kinds.placeRelative(c.maxWidth - kinds.width, (h - kinds.height) / 2) }
        } else {
            val under = 10.dp.roundToPx()
            layout(c.maxWidth, title.height + under + kinds.height) { title.placeRelative(0, 0); kinds.placeRelative(c.maxWidth - kinds.width, title.height + under) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ArtChooserPanel() {
    val game = GameEditor.artFor
    val shown = rememberLatest(game)
    var kind by remember(game) { mutableStateOf(GameEditor.artKind.takeIf { it in CHOOSER_KINDS } ?: MediaKind.Box) }
    var gallery by remember(game) { mutableStateOf<Gallery?>(null) }
    /** The name [gallery] was looked for under. */
    var under by remember(game) { mutableStateOf<String?>(null) }
    var saving by remember(game) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Network only now: the user asked for art for this game. Asked again when there is someone new to ask (an account
    // added or changed from here, LaunchBox's database ready), under another name, or with the connection back; what was
    // found before stays on the page until then, and under the same name also where a source fails now. A source that
    // didn't answer is asked again alone.
    var looking by remember(game) { mutableStateOf(true) }
    var asking by remember(game) { mutableStateOf(emptySet<ScrapeSource>()) }
    val once = remember(game) { kotlinx.coroutines.flow.MutableSharedFlow<ScrapeSource>(extraBufferCapacity = ScrapeSource.entries.size) }
    var again by remember(game) { mutableStateOf(0) }
    val sources = io.github.zahakj.tandem.data.ScrapeConfig.settings
    val typed = game?.let { FindArt.names[it.key] }
    // Not while a source's card is open: a login goes in one half after the other.
    val accountsNow = sources.active.associateWith { sources.account(it) }
    var accounts by remember(game) { mutableStateOf(accountsNow) }
    LaunchedEffect(game, accountsNow, ArtSetup.sheet) { if (ArtSetup.sheet == null) accounts = accountsNow }
    LaunchedEffect(game, typed, again, accounts, io.github.zahakj.tandem.data.LaunchBoxDb.info?.built, io.github.zahakj.tandem.NetGate.closed) {
        if (game == null) return@LaunchedEffect
        looking = true
        asking = accounts.keys
        val all = Scraper.gallery(game, typed)
        gallery = gallery?.takeIf { under == typed }?.let { Scraper.joined(game, it, null, all) } ?: all
        under = typed
        looking = false
        asking = emptySet()
        once.collect { s ->
            launch {
                val now = Scraper.gallery(game, typed, s)
                gallery = gallery?.let { Scraper.joined(game, it, s, now) } ?: now
                asking = asking - s
            }
        }
    }
    // Opened without a connection: looks by itself once there is one.
    if (gallery?.offline == true) DisposableEffect(game) {
        val stop = io.github.zahakj.tandem.EmulatorGets.onNetwork(ctx) { if (!looking && io.github.zahakj.tandem.data.LaunchBoxDb.online(ctx)) again++ }
        onDispose { stop() }
    }
    val busy = looking || asking.isNotEmpty()
    // A search that is over in a blink says nothing of itself.
    var slow by remember(game) { mutableStateOf(false) }
    LaunchedEffect(game, busy) { slow = false; if (busy) { kotlinx.coroutines.delay(250); slow = true } }
    // Find art for this one game, started here or on its page.
    val run = Scraper.run
    val finding = run != null && !run.finished && (run.scope as? io.github.zahakj.tandem.data.ScrapeScope.One)?.key == game?.key
    // The kind shown is the one it opens on next time.
    LaunchedEffect(kind) { if (game != null) GameEditor.kindShown(kind) }
    // For a screen: only the pictures that fill one, and a choice goes to that screen alone.
    val screen = rememberLatest(game?.let { ScreenPick(GameEditor.artScreen) })?.screen
    LaunchedEffect(game) {
        if (game == null || GameEditor.artScreen != null) return@LaunchedEffect
        Buttons.events.collect { b ->
            // Not under a card that was opened from here.
            if (ArtSetup.sheet != null || Confirm.request != null || TextEntry.request != null) return@collect
            val i = CHOOSER_KINDS.indexOf(kind)
            when (b) {
                Button.L1 -> { kind = CHOOSER_KINDS[(i + CHOOSER_KINDS.size - 1) % CHOOSER_KINDS.size]; Sounds.page() }
                Button.R1 -> { kind = CHOOSER_KINDS[(i + 1) % CHOOSER_KINDS.size]; Sounds.page() }
                else -> Unit
            }
        }
    }
    val pick = rememberPictureChooser { uri ->
        val g = GameEditor.artFor ?: return@rememberPictureChooser
        val k = kind
        saving = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.takeIf { it.size <= 40 shl 20 } }.getOrNull()
            }
            val s = GameEditor.artScreen
            if (s != null) {
                val ok = ScreenArtUi.put(g, s, withContext(Dispatchers.IO) { bytes?.let { runCatching { io.github.zahakj.tandem.data.Media.saveYours(g, it) }.getOrNull() } })
                saving = false
                if (!ok) Toasts.show(Tx.s(R.string.library_art_bad_picture))
                return@launch
            }
            val used = bytes?.let { runCatching { Scraper.useLocal(g, k, it) }.getOrNull() }
            saving = false
            if (used != null) ScreenArtUi.saved(g, k, Tx.s(R.string.library_art_from_picture, k.label), used) else Toasts.show(Tx.s(R.string.library_art_bad_picture))
        }
    }

    OverlayPanel(game != null, onClose = { GameEditor.closeChooser() }) {
        val g = shown ?: return@OverlayPanel
        fun route(k: MediaKind) = "art:${g.key}:${k.name}" + (screen?.let { ":" + it.name } ?: "")
        fun locked(k: MediaKind) = screen == null && k.field in g.meta.lockedFields
        val lib = Libraries.of(g)
        val current: File? = when (kind) {
            MediaKind.Box -> lib?.box(g)
            MediaKind.Hero -> if (screen == null) lib?.hero(g) else lib?.pinned(g, screen == io.github.zahakj.tandem.data.ArtScreen.Bottom) ?: lib?.hero(g)
            else -> lib?.logo(g)
        }
        // As wide as the picture of this kind is: it grows and shrinks with the pages below.
        val wide by animateFloatAsState(aspect(kind), glideSpec()?.takeIf { !Motion.still } ?: snap(), label = "art-now")
        Column(Modifier.fillMaxSize().background(Palette.Card, RoundedCornerShape(26.dp)).padding(top = 14.dp)) {
            // The title and the kinds share a line where both fit whole; on a narrower screen the kinds go under it.
            ArtChooserHeader(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.height(52.dp).aspectRatio(wide).clip(RoundedCornerShape(10.dp)).background(Palette.NightDeep),
                    contentAlignment = Alignment.Center,
                ) {
                    if (current != null) AsyncImage(Images.fresh(current), null, Modifier.fillMaxSize(), contentScale = if (kind == MediaKind.Logo || wholeBox(kind)) ContentScale.Fit else ContentScale.Crop)
                    else Text(Tx.s(R.string.library_art_none), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(Tx.s(R.string.library_art_title), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (locked(kind)) Tx.s(R.string.library_art_locked, g.title) else listOfNotNull(screen?.let(ScreenArtUi::screenName), g.title).joinParts(), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (saving) Pill(Tx.s(R.string.library_art_saving), Palette.Butter, Modifier.padding(end = 10.dp))
                if (screen == null) ButtonHint("L1", "", Palette.Lavender)
                if (screen == null) Spacer(Modifier.width(6.dp))
                if (screen == null) GlideTabs(CHOOSER_KINDS, kind, ::chooserLabel, { Palette.Lavender }, 14.dp) { k -> if (k != kind) { kind = k; Sounds.page() } }
                if (screen == null) Spacer(Modifier.width(6.dp))
                if (screen == null) ButtonHint("R1", "", Palette.Lavender)
              }
            }
            // Each kind has its own pictures, and goes with them as the next comes in.
            PaneGlide(kind, { it }, { a, b -> glideWay(CHOOSER_KINDS.indexOf(a), CHOOSER_KINDS.indexOf(b), CHOOSER_KINDS.size) }, Modifier.weight(1f).fillMaxWidth()) { kind -> Column(Modifier.fillMaxSize()) {
            val routeKey = route(kind)
            val locked = locked(kind)
            val gal = gallery
            val candidates = gal?.byKind?.get(kind).orEmpty()
            val minSize = when (kind) { MediaKind.Hero -> 200.dp; MediaKind.Logo -> 170.dp; else -> 112.dp }
            val tiles = rememberPaneGrid()
            // The picture in the game's own file, whatever art it has now.
            val inside by androidx.compose.runtime.produceState<File?>(null, g.key, kind, Libraries.all) {
                value = withContext(Dispatchers.IO) {
                    GamePictures.lookNow(g)
                    when (kind) { MediaKind.Box -> GamePictures.cover(g); MediaKind.Hero -> GamePictures.wide(g); else -> null }
                }
            }
            // The same game's pictures under another system or name.
            val near by androidx.compose.runtime.produceState(emptyList<Candidate>(), g.key, kind, typed, Libraries.all) {
                value = withContext(Dispatchers.IO) {
                    val systems = io.github.zahakj.tandem.Platforms.all(ctx)
                    runCatching { io.github.zahakj.tandem.data.NearArt.of(g, kind, typed) }.getOrDefault(emptyList()).map { p ->
                        val system = systems.firstOrNull { p.system in it.artIds }?.name ?: p.system
                        Candidate(kind, system, p.file.path, p.file.path)
                    }
                }
            }
            val words = gal?.let { io.github.zahakj.tandem.data.SourceWords.of(sources, kind, g.systemIds, it, io.github.zahakj.tandem.data.LaunchBoxDb.platformOf(g)?.let { p -> !io.github.zahakj.tandem.data.LaunchBoxDb.missing(setOf(p)) } ?: false) }.orEmpty()
            // A picture of the device, kept as the player's own.
            fun keep(f: File) {
                if (saving) return
                saving = true
                scope.launch {
                    if (screen != null) {
                        val ok = ScreenArtUi.put(g, screen, withContext(Dispatchers.IO) { runCatching { io.github.zahakj.tandem.data.Media.saveYours(g, f.readBytes()) }.getOrNull() })
                        saving = false
                        if (!ok) Toasts.show(Tx.s(R.string.library_art_bad_picture))
                        return@launch
                    }
                    val used = runCatching { Scraper.useLocal(g, kind, withContext(Dispatchers.IO) { f.readBytes() }) }.getOrNull()
                    saving = false
                    if (used != null) ScreenArtUi.saved(g, kind, Tx.s(R.string.library_art_updated, kind.label), used) else Toasts.show(Tx.s(R.string.library_art_bad_picture))
                }
            }
            // The highlighted row stands clear of the fading edges.
            val pad = with(LocalDensity.current) { 30.dp.toPx() }
            CompositionLocalProvider(LocalBringIntoViewSpec provides remember(pad) { PaddedBringIntoView(pad) }) {
            LazyVerticalGrid(
                GridCells.Adaptive(minSize),
                Modifier.weight(1f).fillMaxWidth().fadingEdges(tiles),
                state = tiles,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = FocusRoom),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "device:${kind.name}") {
                    ActionTile("＋", Tx.s(R.string.library_art_from_device), kind, Palette.Mint, Modifier.remembersFocus(routeKey, "device", true)) {
                        if (!saving) pick.launch(Tx.s(R.string.library_pictures_title_art, kind.label, g.title))
                    }
                }
                if (locked) item(key = "auto:${kind.name}") {
                    // Tandem chooses again (Pip's mark, as wherever Tandem picks for you).
                    ActionTile("", Tx.s(R.string.library_art_automatic), kind, Palette.Mint, Modifier.remembersFocus(routeKey, "auto", false), glyph = Glyph.Pip) {
                        // This tile goes away with it: the highlight on the one beside it.
                        FocusMemory.remember(routeKey, "device")
                        val before = g.meta
                        val back = Scraper.resetArt(g, kind)
                        Undo.offer(Tx.s(R.string.library_art_automatic_again, kind.label)) { Scraper.putBack(g, kind, before, back) }
                    }
                }
                // On a screen's page it is among the pictures already.
                if (screen == null) inside?.let { f ->
                    item(key = "game:${kind.name}") {
                        CandidateTile(Candidate(kind, Tx.s(R.string.library_art_origin_game), f.path, f.path), Modifier.remembersFocus(routeKey, "game", false)) {
                            keep(f)
                        }
                    }
                }
                items(near, key = { "near:${kind.name}:${it.url}" }) { c ->
                    CandidateTile(c, Modifier.remembersFocus(routeKey, c.url, false)) { keep(File(c.url)) }
                }
                items(candidates, key = { "${kind.name}:${it.url}" }) { c ->
                    // Every tile is on the route, so the device tile scrolling back in leaves the focus where it is
                    // (FocusMemory.movedOn).
                    CandidateTile(c, Modifier.remembersFocus(routeKey, c.url, false)) {
                        if (saving) return@CandidateTile
                        saving = true
                        scope.launch {
                            if (screen != null) {
                                val ok = ScreenArtUi.put(g, screen, Scraper.forScreen(g, c))
                                saving = false
                                if (!ok) Toasts.show(Tx.s(R.string.library_art_download_failed))
                                return@launch
                            }
                            val used = Scraper.use(g, c)
                            saving = false
                            if (used != null) ScreenArtUi.saved(g, c.kind, Tx.s(R.string.library_art_updated, c.kind.label), used) else Toasts.show(Tx.s(R.string.library_art_download_failed))
                        }
                    }
                }
                // What else can be done about it, right here; then what came of every source.
                if (!Privacy.isHidden(g) && !io.github.zahakj.tandem.NetGate.closed) {
                    item(key = "name:${kind.name}", span = { GridItemSpan(maxLineSpan) }) {
                        ArtRow(Tx.s(R.string.library_art_another_name), typed, Modifier.remembersFocus(routeKey, "name", false), { GlyphChip(Glyph.Pencil, Palette.Sky, size = 34.dp, round = true) }) {
                            TextEntry.ask({ Tx.s(R.string.library_gedit_find_rename_ask) }, typed ?: g.title) { FindArt.rename(g, it) }
                        }
                    }
                    item(key = "find:${kind.name}", span = { GridItemSpan(maxLineSpan) }) {
                        val at = when {
                            !finding -> Tx.s(R.string.library_gedit_find_sub)
                            else -> run?.prep?.let { Tx.s(R.string.library_gedit_find_preparing, (it * 100).toInt()) }
                                ?: run?.source?.takeIf { it.isNotBlank() }?.let { Tx.s(R.string.library_gedit_find_asking, it) } ?: Tx.s(R.string.library_gedit_find_looking)
                        }
                        ArtRow(Tx.s(R.string.library_gedit_find), at, Modifier.remembersFocus(routeKey, "find", false), { GlyphChip(Glyph.FetchArt, Palette.Mint, size = 34.dp, round = true) }) {
                            if (!finding) FindArt.search(g)
                        }
                    }
                }
                items(words, key = { "source:${kind.name}:${it.source.name}" }, span = { GridItemSpan(maxLineSpan) }) { w ->
                    ArtRow(w.source.label, if (slow && w.source in asking && w.heard in ANEW) Tx.s(R.string.library_gedit_find_looking) else sourceSays(w, g), Modifier.remembersFocus(routeKey, "source:${w.source.name}", false), { SourceChip(w.source, 34.dp, w.heard != Heard.Off && w.heard != Heard.OtherSystems) }) {
                        // A limit that is over by now is as good as no answer.
                        val over = w.heard == Heard.Spent && io.github.zahakj.tandem.data.SourceLimits.of(w.source, sources.account(w.source)) == null
                        when (if (over) Heard.Failed else w.heard) {
                            Heard.NeedsDownload -> ArtSetup.downloadLaunchBox(ctx)
                            // That one alone, and not while it is being asked.
                            Heard.Failed -> if (w.source !in asking) { asking = asking + w.source; once.tryEmit(w.source) }
                            // Its card, over this page: the account goes in there, and the page asks again by itself. Also
                            // for one that refused its key, or whose limit is used up: asking the same again is no use.
                            else -> ArtSetup.open(w.source)
                        }
                    }
                }
            }
            }
            // How the search went, under the pictures.
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                when {
                    gal == null || busy -> if (slow) Row(verticalAlignment = Alignment.CenterVertically) {
                        Pip(30.dp, mood = 1)
                        Spacer(Modifier.width(8.dp))
                        Text(Tx.s(R.string.library_art_looking), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                    } else Spacer(Modifier.height(30.dp))
                    candidates.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Pip(30.dp, mood = 2)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                gal.offline -> Tx.s(R.string.library_art_offline)
                                gal.unasked -> gal.notes.firstOrNull().orEmpty()
                                words.none { it.heard in ASKED } -> Tx.s(R.string.library_art_nobody)
                                else -> gal.notes.firstOrNull { it.isNotBlank() }?.let { Tx.s(R.string.library_art_nothing_note, it) } ?: Tx.s(R.string.library_art_nothing)
                            },
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 3,
                        )
                    }
                    else -> Text(
                        Tx.s(R.string.library_art_found_line, Tx.p(R.plurals.library_art_found, candidates.size) + (gal.notes.takeIf { it.isNotEmpty() }?.joinToString(prefix = " · ") ?: "")),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            } }
            if (ScreenRoles.alone) FitHints(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp)) {
                ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
                ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { GameEditor.closeChooser() })
            }
        }
    }
}

/** The sources that were really asked. */
private val ASKED = setOf(Heard.Found, Heard.Nothing, Heard.Failed, Heard.Refused, Heard.Spent)

/** What a source said last time, which goes for "looking" while it is asked again. */
private val ANEW = setOf(Heard.Nothing, Heard.Failed, Heard.Refused, Heard.Spent, Heard.NotAsked)

/** What came of a source for this game, in a few words. */
private fun sourceSays(w: SourceWord, g: Game): String = when (w.heard) {
    Heard.Found -> Tx.p(R.plurals.library_art_found, w.count)
    Heard.Nothing -> Tx.s(R.string.library_art_src_nothing)
    Heard.Failed, Heard.Refused, Heard.Spent -> w.why.ifBlank { Tx.s(R.string.library_art_src_failed) }
    Heard.OtherSystems -> Tx.s(R.string.library_art_src_system, g.platform.name)
    Heard.NotAsked -> listOfNotNull(Tx.s(R.string.library_art_src_not_asked), if (io.github.zahakj.tandem.NetGate.closed) Tx.s(R.string.panels_quick_private) else null).joinParts()
    Heard.NeedsAccount -> listOf(Tx.s(R.string.library_art_src_not_asked), needs(w.source)).joinParts()
    Heard.NeedsDownload -> io.github.zahakj.tandem.data.LaunchBoxDb.progress?.let { Tx.s(R.string.scrape_status_downloading, (it * 100).toInt()) }
        ?: listOf(Tx.s(R.string.library_art_src_not_asked), Tx.s(R.string.library_art_src_download, io.github.zahakj.tandem.data.LaunchBoxDb.APPROX_MB)).joinParts()
    Heard.Off -> listOf(Tx.s(R.string.library_art_src_not_asked), Tx.s(R.string.scrape_status_off)).joinParts()
}

/** One line of the chooser under its pictures: something to do, or a source and what came of it. */
@Composable
private fun ArtRow(name: String, says: String?, modifier: Modifier, mark: @Composable () -> Unit, onClick: () -> Unit) {
    FocusCard(modifier.fillMaxWidth(), glow = Palette.Sky, shape = RoundedCornerShape(16.dp), onClick = onClick) {
        Row(Modifier.fillMaxWidth().background(Palette.CardHigh).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            mark()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!says.isNullOrBlank()) Text(says, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ActionTile(symbol: String, label: String, kind: MediaKind, color: androidx.compose.ui.graphics.Color, modifier: Modifier, glyph: Glyph? = null, onClick: () -> Unit) {
    FocusCard(modifier.aspectRatio(aspect(kind)), glow = color, shape = RoundedCornerShape(16.dp), onClick = onClick) {
        Column(
            Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color.copy(alpha = 0.35f), Palette.CardHigh))).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            if (glyph != null) GlyphIcon(glyph, color, Modifier.size(28.dp)) else Text(symbol, style = MaterialTheme.typography.headlineSmall, color = color)
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun CandidateTile(c: Candidate, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(modifier.aspectRatio(aspect(c.kind)), glow = Palette.Sky, shape = RoundedCornerShape(16.dp), onClick = onClick) {
        Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
            AsyncImage(
                c.thumb, null, Modifier.fillMaxSize().padding(if (c.kind == MediaKind.Logo) 8.dp else 0.dp),
                contentScale = if ((c.kind == MediaKind.Box && !wholeBox(c.kind)) || c.kind == MediaKind.Hero) ContentScale.Crop else ContentScale.Fit,
            )
            // A fade into black behind the text, which a shadow alone can't keep readable over a bright, busy cover.
            val label = MaterialTheme.typography.labelSmall
            Text(
                listOf(c.source, c.note).filter { it.isNotBlank() }.joinParts(),
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.85f))))
                    .padding(start = 7.dp, end = 7.dp, top = 16.dp, bottom = 5.dp),
                style = label.copy(
                    lineHeight = label.lineHeight * 0.75f,
                    shadow = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.geometry.Offset(0f, 1.5f), 6f),
                ),
                color = androidx.compose.ui.graphics.Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Clear downloaded media

@Composable
private fun ClearMediaPanel() {
    val info = GameEditor.clearing
    val shown = rememberLatest(info)
    var busy by remember(info) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    OverlayPanel(info != null, onClose = { if (!busy) GameEditor.close() }) {
        val (n, bytes) = shown ?: return@OverlayPanel
        PopupWithHints(info != null, hints = { AskHints() }) { PanelSurface(Modifier.width(470.dp)) { Column(
            Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pip(64.dp, mood = 2)
            Text(Tx.s(R.string.library_clear_title), style = MaterialTheme.typography.titleLarge)
            Text(
                Tx.p(R.plurals.library_clear_text, n, n, String.format(Lang.locale, "%.1f", bytes / 1048576.0)),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            RowButtons(Modifier.padding(top = 8.dp)) {
                PillButton(Tx.s(R.string.library_clear_keep), Palette.Mint, Modifier.remembersFocus("clearmedia", "keep", true)) { if (!busy) GameEditor.close() }
                HoldButton(Tx.s(if (busy) R.string.library_clear_clearing else R.string.library_clear_clear), Palette.Peach, Modifier.remembersFocus("clearmedia", "clear", false), hint = holdHint(Tx.s(R.string.library_clear_hold))) {
                    if (busy) return@HoldButton
                    busy = true
                    scope.launch {
                        val (count, freed) = withContext(Dispatchers.IO) { Scraper.clearDownloaded() }
                        busy = false
                        GameEditor.clearCount++
                        GameEditor.close()
                        Toasts.show(Tx.p(R.plurals.library_clear_done, count, count, String.format(Lang.locale, "%.1f", freed / 1048576.0)))
                    }
                }
            }
        } } }
    }
}
