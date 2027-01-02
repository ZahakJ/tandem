package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.Updates
import io.github.zahakj.tandem.data.BarColors
import io.github.zahakj.tandem.data.BarFacts
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlazaStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.pass.PassBook
import io.github.zahakj.tandem.pass.TandemPass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

/*
 * The system bar: Tandem's own things (the Plaza, Achievements, Journal, Gallery, Up next, Settings) as small
 * drawn glyphs in the top bar, beside the clock, on the home screen of every layout, instead of app tiles among the
 * games. Up from the page reaches them, Down goes back. A glyph shows only whether something is new; highlighted it
 * opens out to its name and live line, and the other screen becomes a preview of it (SystemBarPreview). Which ones, and
 * in what order, is the player's: each app stands in the bar, on the home, in the dock or only in Start (OwnApps.kt).
 */
object SystemBar {
    /** What the bar can hold from Tandem itself, as Start › Tools lists it: built-in app ids (BuiltInApps.kt). */
    val ids = listOf(ShopUi.ID, PlazaUi.ID, "achievements", "journal", "gallery", "upnext", "settings")

    /** Tandem's tools: after them in Start › Tools (StartPanel.kt), and in the bar only when put there. */
    val tools = listOf(MusicUi.ID, "files", "notes", "pad", "themes", HandbookUi.ID)

    /** Each button's drawn glyph: one stroke, one 24-unit grid (Glyphs.kt). */
    fun glyph(id: String): Glyph = when (id) {
        PlazaUi.ID -> Glyph.Fountain
        ShopUi.ID -> Glyph.Shop
        "achievements" -> Glyph.Trophy
        "journal" -> Glyph.Journal
        "gallery" -> Glyph.Image
        "upnext" -> Glyph.UpNext
        "files" -> Glyph.Folder
        "notes" -> Glyph.Pencil
        "pad" -> Glyph.Gamepad
        "themes" -> Glyph.Theme
        HandbookUi.ID -> Glyph.Handbook
        MusicUi.ID -> Glyph.Music
        SystemUi.ID -> Glyph.Memory
        else -> Glyph.Gear
    }

    /**
     * Each app's own colour, by its name in [BarColors]. One family in depth and softness, and icons that stand side by
     * side are far apart in hue and, for eyes that don't tell red from green, in depth too (BarColorsTest).
     */
    private val original = mapOf(
        ShopUi.ID to "teal", PlazaUi.ID to "rose", "achievements" to "gold", "journal" to "green", "gallery" to "violet", "upnext" to "blue",
        MusicUi.ID to "red", "files" to "sand", "notes" to "amber", "pad" to "moss", "themes" to "orchid", HandbookUi.ID to "indigo", SystemUi.ID to "sky",
    )

    private val colors = mapOf(
        "teal" to Color(0xFF33AA9A), "rose" to Color(0xFFC24A80), "gold" to Color(0xFFD69E1C), "green" to Color(0xFF3F9440),
        "violet" to Color(0xFFA278DC), "blue" to Color(0xFF3170D6), "red" to Color(0xFFD74C37), "sand" to Color(0xFFA39070),
        "amber" to Color(0xFFB4651C), "moss" to Color(0xFF84A045), "orchid" to Color(0xFFAF5CB7), "indigo" to Color(0xFF5453BD),
        "sky" to Color(0xFF2595BF), "slate" to Color(0xFF68728A),
    )

    /** The colours to choose from, each as deep as its light glyph needs; the lime yellower than moss, which as deep as that would look like the green. */
    private val picks = (colors + ("moss" to Color(0xFF85901F))).mapValues { deep(it.value) }

    /** The colour [id] comes with. */
    fun own(id: String): Color = colors.getValue(original[id] ?: "slate")

    /** One of [BarColors.ALL] as a button has it; the theme's own is its accent, as deep as the glyph needs. Null for a name from a newer Tandem. */
    fun pick(name: String, accent: Color = Palette.Accent): Color? = if (name == BarColors.THEME) deep(accent) else picks[name]

    /**
     * Each app's colour, the player's ([io.github.zahakj.tandem.data.Look.barColors]) or its own, the same wherever it
     * stands: its round button here, its tile ([tile]), Start › Tools and its panel on the other screen.
     */
    fun tone(id: String): Color = Store.settings.look.barColors[id]?.let { pick(it) } ?: own(id)

    /** [c] deep enough that its light glyph stands out 3 to 1, and no deeper than a button that still shows on a dark home. */
    internal fun deep(c: Color): Color {
        var d = c.copy(alpha = 1f)
        for (i in 0 until 40) if (glyphContrast(d) < 3f) d = androidx.compose.ui.graphics.lerp(d, Color.Black, 0.04f) else break
        // From where it began each time: a step from black alone is too small to be a colour of its own.
        val dark = d
        for (i in 1..40) if (glyphContrast(d) > 9f) d = androidx.compose.ui.graphics.lerp(dark, Color.White, 0.02f * i) else break
        return d
    }

    /** How far the glyph stands out from a button of [c]. */
    internal fun glyphContrast(c: Color): Float = contrast(ink(c), c)

    /** The same colour for a tile and for marks on a card, a touch lighter: as the round button is at its top. */
    fun tile(id: String): Color = androidx.compose.ui.graphics.lerp(tone(id), Color.White, 0.12f)

    /** The glyph on its button: a very light shade of the button's own hue, softer than plain white. */
    fun ink(tone: Color): Color = androidx.compose.ui.graphics.lerp(tone, Color.White, 0.9f)
    fun ink(id: String): Color = ink(tone(id))

    /** On in Settings: every home layout has it, and Tandem's tiles leave the grid. */
    fun shownIn(@Suppress("UNUSED_PARAMETER") layout: String = Store.settings.look.homeLayout): Boolean = Store.settings.look.systemBar

    /** The buttons shown, in their order (OwnApps.kt; Start has every app there is). */
    fun shownIds(): List<String> = OwnApps.bar()

    fun item(id: String): BuiltInApp? = BuiltInApps.byId(id)

    /** A button's focus key on the home route. */
    fun key(id: String) = "bar:$id"

    /** The button [id] opens its screen, and what it called new is seen. */
    fun open(ctx: Context, id: String) {
        seen(id)
        item(id)?.open(ctx)
    }

    fun seen(id: String) {
        ExtrasStore.seen(id, System.currentTimeMillis())
    }
}

/** A cover or a screenshot a button shows instead of its glyph. */
sealed interface BarPicture {
    data class Cover(val game: Game) : BarPicture
    data class Shot(val file: File) : BarPicture
}

/** What a button says about itself now: a short line, a count of new things, a dot, a picture. Only what is true. */
data class BarLive(
    val line: String? = null,
    val badge: Int = 0,
    val dot: Boolean = false,
    val picture: BarPicture? = null,
)

/** The Gallery's newest pictures, looked up in the background now and then (the bar must never wait on storage). */
object BarGallery {
    private var found by mutableStateOf<List<Shot>>(emptyList())
    /** The games [found] was matched against; null: none were known yet. */
    private var known by mutableStateOf<Set<String>?>(null)

    /**
     * Only what may be shown now, whatever changed since they were looked for: a game tucked away is gone at once. One that
     * is no game's may be one's that wasn't known then, so it waits for the next look.
     */
    val shots: List<Shot> by derivedStateOf {
        val told = known.let { k -> k != null && Libraries.all != null && Libraries.games.all { it.key in k } }
        found.filter { s -> s.game?.let { Privacy.canShow(it) } ?: told }
    }

    private class State(val version: Int, val view: Any, val libs: Any?) {
        fun same(o: State?) = o != null && version == o.version && libs === o.libs && view == o.view
    }
    private fun state() = State(Gallery.version, Privacy.view, Libraries.all)
    private var seen: State? = null
    private var at = 0L
    private var running = false

    /** Looks again unless it did within [maxAgeMs] and nothing has changed since: the pictures, the games, or which may be shown. */
    fun refresh(maxAgeMs: Long = 30_000) {
        val now = android.os.SystemClock.elapsedRealtime()
        val state = state()
        if (running || (at > 0 && now - at < maxAgeMs && state.same(seen))) return
        running = true
        val games = if (state.libs == null) null else Libraries.games.mapTo(HashSet()) { it.key }
        var shots: List<Shot> = emptyList()
        inBackground({ shots = runCatching { Gallery.scan(12) }.getOrDefault(emptyList()) }) {
            found = shots
            known = games
            seen = state
            at = android.os.SystemClock.elapsedRealtime()
            running = false
            // Something changed while it looked.
            if (!state().same(state)) refresh()
        }
    }

    /** Keeps them up to date where they are shown. */
    @Composable
    fun Keep(resumes: Int = 0) = LaunchedEffect(resumes, Gallery.version, Privacy.view, Libraries.all) { refresh(if (Gallery.version > 0) 0 else 30_000) }
}

/** Sessions that may be shown: hidden games' only while they are revealed. */
private fun shownSessions(): List<PlaySession> = HomeStore.sessions.filter { Privacy.canShowKey(it.k) }

/** Every button's live state, worked out once per change of what it reads. */
/** What the buttons say instead, for pictures of the bar. */
internal var barSample by mutableStateOf<Map<String, BarLive>?>(null)

@Composable
fun rememberBarLive(): Map<String, BarLive> {
    barSample?.let { return it }
    val ctx = LocalContext.current
    val resumes = (ctx as? MainActivity)?.resumeCount?.intValue ?: 0
    BarGallery.Keep(resumes)
    val minute by rememberMinute()
    val day = remember(minute) { LocalDate.now() }
    val sessions = HomeStore.sessions
    val trophies = GameFeats.all
    val seen = ExtrasStore.barSeen
    val plaza = PlazaStore.data
    val upNext = PlayNextStore.list
    val libs = Libraries.all
    val shots = BarGallery.shots
    val update = Updates.found?.takeIf { Updates.enabled }
    val private = Privacy.enabled
    val view = Privacy.view
    val lang = Lang.revision.intValue
    val shopOpen = io.github.zahakj.tandem.remote.PcGames.jobs.any { it.open }
    val shop = if (shopOpen) ShopUi.line() else null
    return fromLibrary(shop, shopOpen, day, sessions, trophies, seen, plaza, upNext, libs, shots, update, private, view, lang) { barLiveOn(day) }
}

/** What every button says on [day]. It goes through the whole play history: on the main thread only where the bar itself needs it at once. */
internal fun barLiveOn(day: LocalDate): Map<String, BarLive> {
    val trophies = GameFeats.all
    val seen = ExtrasStore.barSeen
    val plaza = PlazaStore.data
    val shots = BarGallery.shots
    val update = Updates.found?.takeIf { Updates.enabled }
    val private = Privacy.enabled
    val shopOpen = io.github.zahakj.tandem.remote.PcGames.jobs.any { it.open }
    val shop = if (shopOpen) ShopUi.line() else null
    Lang.revision.intValue
    return run {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val shown = shownSessions()
        buildMap {
            // The Plaza: people new there, else everyone met (nothing at all in private mode, or with Bump never used).
            put(PlazaUi.ID, run {
                if (private || !plaza.made) return@run BarLive()
                val fresh = PassBook.newCount(plaza)
                val met = plaza.visitors.count { !it.hidden }
                when {
                    fresh > 0 -> BarLive(Tx.p(R.plurals.bar_new, fresh), badge = fresh)
                    met > 0 -> BarLive(Tx.p(R.plurals.plaza_met_count, met))
                    else -> BarLive()
                }
            })
            // Achievements: new since you last looked, else how many of all.
            put("achievements", run {
                val unlocked = trophies.filter { it.earned }.associate { it.key to it.earnedAt }
                val fresh = BarFacts.newSince(unlocked, seen["achievements"], now)
                when {
                    fresh.isNotEmpty() -> BarLive(Tx.p(R.plurals.bar_new, fresh.size), badge = fresh.size)
                    unlocked.isNotEmpty() -> BarLive(Tx.s(R.string.bar_trophies_count, unlocked.size, trophies.size))
                    else -> BarLive()
                }
            })
            // Journal: today's play, else the streak that's running, else when you last played.
            put("journal", run {
                val today = BarFacts.daySeconds(shown, day, zone)
                val streak = BarFacts.streak(shown, day, zone)
                val last = shown.maxOfOrNull { it.end }
                when {
                    today >= 60 -> BarLive(Tx.s(R.string.bar_stats_today, formatPlayLong(today)))
                    streak >= 2 -> BarLive(Tx.p(R.plurals.bar_stats_streak, streak))
                    last != null -> BarLive(playedAgo(last))
                    else -> BarLive()
                }
            })
            // Gallery: the newest picture itself, and how many came since you last looked.
            put("gallery", run {
                val latest = shots.firstOrNull() ?: return@run BarLive()
                val since = seen["gallery"] ?: (now - BarFacts.FIRST_LOOK_MS)
                val fresh = shots.count { it.time > since }
                BarLive(if (fresh > 0) Tx.p(R.plurals.bar_new, fresh) else playedAgo(latest.time), badge = fresh, picture = BarPicture.Shot(latest.file))
            })
            // Up next: the next game's cover and name (a note's words when it is a note).
            put("upnext", run {
                val list = UpNext.shown()
                val next = list.firstOrNull { (e, g) -> !UpNext.played(e, g) } ?: list.firstOrNull() ?: return@run BarLive()
                val (e, g) = next
                BarLive(g?.let { NewWrap.name(it) } ?: e.note?.trim()?.ifEmpty { null }, picture = g?.let { BarPicture.Cover(it) })
            })
            // The Shop: what is on its way, else how many games the PC has.
            put(ShopUi.ID, BarLive(shop, dot = shopOpen))
            // Settings: a new Tandem waiting.
            put("settings", if (update != null) BarLive(Tx.s(R.string.bar_settings_update), dot = true) else BarLive())
        }
    }
}

/**
 * What the tools say, kept ready in the background while one row has a banner ([Keep]), so a step onto a tool works nothing
 * out. Null until it was worked out the first time.
 */
internal object BarLines {
    private var made by mutableStateOf<Pair<Any, Map<String, BarLive>>?>(null)
    /** Never what was said while more could be shown than now. */
    val now: Map<String, BarLive>? get() = made?.takeIf { it.first == Privacy.view }?.second

    @Composable
    fun Keep() {
        BarGallery.Keep((LocalContext.current as? MainActivity)?.resumeCount?.intValue ?: 0)
        val minute by rememberMinute()
        val day = remember(minute) { LocalDate.now() }
        LaunchedEffect(day) {
            withContext(fromLibraryOn) {
                // Not for every game a scrape fills in: the changes of half a second are one.
                snapshotFlow { Privacy.view to runCatching { barLiveOn(day) }.onFailure { android.util.Log.w("Tandem", "the tools' lines failed", it) }.getOrNull() }
                    .collect { (view, lines) -> if (lines != null) made = view to lines; kotlinx.coroutines.delay(500) }
            }
        }
    }
}

// --- The buttons ---------------------------------------------------------------------------------------------------

/**
 * The bar's measures: a button, the square it stands in, and the room between two.
 */
private val BarDiscSize = 31.dp
private val BarItemSize = 34.dp
private val BarStep = 8.dp

/** Where a count of new things begins, from the button's middle: past the glyph, which is [BarLight.GLYPH] of the disc. */
private val BarCountAt = 8.dp

/** The most the highlighted button grows in the top bar, which has room all round it. */
private const val BarMost = 1.2f

/** The one marker colour: new things waiting. */
private val BarNew = Color(0xFFFF5A6E)

/**
 * What is new on a button, always in the same spot: a dot, or beside the glyph's top corner, clear of its strokes, a count
 * when there is one. Ringed in the night colour where it lies over the disc.
 */
@Composable
private fun BarMark(live: BarLive, modifier: Modifier = Modifier) {
    if (live.badge <= 0 && !live.dot) return
    if (live.badge <= 0) {
        Box(modifier.size(9.dp).border(2.dp, Palette.NightDeep, CircleShape).padding(2.dp).background(BarNew, CircleShape))
        return
    }
    Box(
        modifier.height(15.dp).widthIn(min = 15.dp).border(1.5.dp, Palette.NightDeep, RoundedCornerShape(50))
            .padding(1.5.dp).background(BarNew, RoundedCornerShape(50)).padding(horizontal = if (live.badge > 9) 1.5.dp else 2.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Large text makes it larger as far as the room to the next button goes.
        val large = androidx.compose.ui.platform.LocalDensity.current.fontScale.let { minOf(it, 1.15f) / it }
        Text(
            if (live.badge > 9) Sides.ltr("9+") else "${live.badge}", color = Color.White, maxLines = 1,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold, fontSize = androidx.compose.ui.unit.TextUnit((if (live.badge > 9) 8f else 8.5f) * large, androidx.compose.ui.unit.TextUnitType.Sp),
                lineHeight = androidx.compose.ui.unit.TextUnit(9f * large, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
        )
    }
}

/**
 * One button: a small round button in the tool's own colour with its glyph in a light tint of that colour, all
 * the same size on one line. Highlighted it lights up (BarLight.kt) and grows a little around its centre, and the
 * ones beside it make that room for it ([give]); its name and live line show in the top bar's path beside the title
 * ([barCrumb]), and the other screen shows the rest. Y on it is the app's menu (pin it to the dock or the grid, where
 * the layout has one), as on the dock; with neither, Y does nothing (hasAppMenu).
 */
@Composable
private fun BarItem(
    id: String, live: BarLive, requester: FocusRequester, modifier: Modifier = Modifier,
    give: GiveWay, ids: List<String>,
    onFocused: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    if (SystemBar.item(id) == null) return
    val tone = SystemBar.tone(id)
    var has by remember { mutableStateOf(false) }
    // Its Y menu has the focus then, and it stays lit beside it (ActionMenu.about); and while its page leaves.
    var menu by remember { mutableStateOf(false) }
    val on = staysLit(has || menu)
    val held = remember { mutableStateOf(false) }
    val lit = animateFloatAsState(if (on) 1f else 0f, Motion.lit(on, BarLight.spec(on)), label = "bar-lit")
    val out = animateFloatAsState(if (on) 1f else 0f, Motion.lit(on, Motion.glide()), label = "bar-grown")
    val down = animateFloatAsState(if (held.value && !Motion.still) 1f else 0f, Motion.press(held.value), label = "bar-down")
    val growth = BarLight.growth(Themes.live.focusScale, LocalBarPlace.current?.most ?: BarMost)
    val end = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
    LaunchedEffect(on, give) { if (Motion.still) Unit else if (on) give.rest(id) else give.leave(id) }
    val me = ids.indexOf(id)
    Box(
        Modifier.zIndex(if (on) 1f else 0f).size(BarItemSize).graphicsLayer {
            if (me >= 0) translationX = end * give.at(id, CellBox(me, 0), { k, _ -> ids.indexOf(k) }, { CellBox(it, 0) }).x * ((growth - 1f) * BarDiscSize.toPx() / 2f)
        },
    ) {
        LitBarButton(
            id, BarDiscSize, on, lit,
            Modifier.align(Alignment.Center).graphicsLayer { val s = (1f + (growth - 1f) * out.value) * (1f - 0.09f * down.value); scaleX = s; scaleY = s }.testTag("bar:$id"),
        )
        // Where it takes the highlight, keys and taps: the look is drawn above, free of the card's own edge.
        FocusCard(
            modifier.fillMaxSize().focusRequester(requester)
                .onFocusChanged {
                    has = it.isFocused
                    menu = !has && ActionMenu.about != null
                    if (!it.isFocused && Panels.focusedApp == "tandem:$id") Panels.focusedApp = null
                },
            glow = tone, shape = CircleShape, entry = true, lifts = false, held = held,
            onFocus = {
                Panels.focusedApp = "tandem:$id"
                Selection.current = Selected.Bar(id)
                onFocused(id)
            },
            // B back from the app lands on this button again (HeaderItem).
            onClick = { TopBarFocus.returnTo = id; SystemBar.open(ctx, id) },
        ) { focused ->
            val about = focused && !has && ActionMenu.about != null
            androidx.compose.runtime.SideEffect { if (menu != about) menu = about }
        }
        // It moves out with the disc's edge, never up: the screen's own edge is that close.
        BarMark(
            live,
            (if (live.badge > 0) Modifier.align(Alignment.TopCenter).layout { m, c ->
                // By its start: a wider count reaches further out, never further over the glyph.
                val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity)); layout(0, 0) { p.place(if (end < 0f) -p.width - BarCountAt.roundToPx() else BarCountAt.roundToPx(), 0) }
            } else Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 2.dp)).graphicsLayer { translationX = end * out.value * (growth - 1f) * BarDiscSize.toPx() * 0.3f }.testTag("bar-new:$id"),
        )
    }
}

/** A bar icon without its disc: a little larger than on one, and a little quieter than the words. */
internal const val BarLineGlyph = 0.68f
internal const val BarLineInk = 0.78f

/** The round button itself, at any size: the tool's colour or [own], lit a touch from above, the glyph in a light tint. */
@Composable
internal fun BarButton(id: String, size: androidx.compose.ui.unit.Dp, own: Color? = null, glyph: Glyph = SystemBar.glyph(id)) {
    // Line: the mark alone, in the ink of the words beside it; the light of the highlight is the only disc it ever has.
    if (own == null && Store.settings.look.barButtons == "line") {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) { GlyphIcon(glyph, (LocalBarPlace.current?.ink ?: Palette.Text).copy(alpha = BarLineInk), Modifier.size(size * BarLineGlyph)) }
        return
    }
    // Bar buttons: muted puts every button in one quiet tone with a light glyph; colourful (the default) gives each its own.
    val muted = own == null && Store.settings.look.barButtons == "muted"
    val tone = if (muted) androidx.compose.ui.graphics.lerp(Palette.Card, Palette.Text, 0.16f) else own ?: SystemBar.tone(id)
    Box(
        Modifier.size(size)
            .shadow(size * 0.12f, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(tone, Color.White, 0.12f), tone)), CircleShape)
            .border(1.dp, Color.Black.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, if (muted) Palette.Text.copy(alpha = 0.9f) else SystemBar.ink(tone), Modifier.size(size * BarLight.GLYPH))
    }
}

/** The highlighted bar button's name alone, for where [barCrumb] is too long. */
@Composable
fun barName(): String? = (Selection.current as? Selected.Bar)?.id?.takeIf { TopBarFocus.held }?.let(SystemBar::item)?.title

/** The highlighted bar button's name and live line, for the top bar's path ("Tandem › Stats · 15m today"). */
@Composable
fun barCrumb(): String? {
    val id = (Selection.current as? Selected.Bar)?.id ?: return null
    if (!TopBarFocus.held) return null
    val app = SystemBar.item(id) ?: return null
    val line = rememberBarLive()[id]?.line
    return if (line != null) "${app.title}  ·  $line" else app.title
}

/**
 * The bar in the top bar, on the home screen of every layout: centred on the screen, whatever the title and the
 * status icons beside it take. Up from the top of the page reaches it, Down goes back to the page
 * (TopBarFocus), Left and Right step along it.
 */
/**
 * True inside the top bar while it is hidden (the icon grid has none): it stays composed there but isn't placed, and
 * a second, invisible system bar in it took the highlight back after B from a bar app. Its button held the focus
 * unseen (no ring, Left and Right dead, the bar's name still showing), and the grid's own bar never got it.
 */
val LocalBarAway = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun HeaderSystemBar(modifier: Modifier = Modifier) {
    // The hidden top bar's copy: nothing at all, not even the returnTo check below (the shown bar does that).
    if (LocalBarAway.current) return
    // Still there while the home leaves (PageTurn).
    val home = Nav.route == Route.Home || frontRoute() == Route.Home
    val ids = if (home && SystemBar.shownIn()) SystemBar.shownIds() else emptyList()
    // Back on the home with that button gone (the bar switched off meanwhile): the page takes the focus as usual.
    if (Nav.route == Route.Home && TopBarFocus.returnTo.let { it != null && it !in ids }) androidx.compose.runtime.SideEffect { TopBarFocus.returnTo = null }
    if (ids.isEmpty()) return
    val live = rememberBarLive()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val give = remember(scope) { GiveWay(scope) }
    androidx.compose.runtime.CompositionLocalProvider(LocalTopBar provides true) {
        Row(modifier.awayWhileTrying().studioAnchor("sysbar"), horizontalArrangement = Arrangement.spacedBy(BarStep), verticalAlignment = Alignment.CenterVertically) {
            for (id in ids) androidx.compose.runtime.key(id) { HeaderItem(id) { r, m -> BarItem(id, live[id] ?: BarLive(), r, m, give, ids) { FocusMemory.hold(Nav.route.key, "topbar", true) } } }
        }
    }
}

/** How wide the bar is now (nothing when it isn't shown), so the top bar can keep its path clear of it. */
@Composable
fun headerSystemBarWidth(): androidx.compose.ui.unit.Dp {
    if (frontRoute() != Route.Home || !SystemBar.shownIn()) return 0.dp
    val n = SystemBar.shownIds().size
    return if (n == 0) 0.dp else BarItemSize * n + BarStep * (n - 1)
}

/** How many times (50 ms apart) a bar button asks for the highlight back after B from its app: about a second. */
private const val RETURN_TRIES = 20

/** So many of them in a row with the highlight on it, and it is back. */
private const val RETURN_STAYED = 6

/** A top-bar button: registered with [TopBarFocus] like Stats and Quick, Down handing the focus back to the page. */
@Composable
internal fun HeaderItem(id: String, item: @Composable (FocusRequester, Modifier) -> Unit) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val mine = remember { booleanArrayOf(false) }
    val requester = remember { FocusRequester() }
    androidx.compose.runtime.DisposableEffect(Unit) {
        TopBarFocus.chip(requester, true)
        onDispose { TopBarFocus.chip(requester, false); mine[0] = false; TopBarFocus.hold(mine, false) }
    }
    // Back here, not to the page (which waits, see takesFocus): B back from the app this button opened (composed
    // again when the home shows), or a popup that opened over it (its Y menu, Start) closing.
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { TopBarFocus.returnTo == id && Nav.route == Route.Home && layerActive(null) }.collectLatest { back ->
            if (!back) return@collectLatest
            // For as long as the home takes to slide back in (a second at most): six tries in 250 ms often ended before the
            // button could take it, and the page, told to wait for it, was left without a highlight too.
            // B so soon that the button had not let go yet: the page still on its way out takes the focus from it after
            // this, so it is back only once it has stayed.
            var stayed = 0; var had = false
            repeat(RETURN_TRIES) { i ->
                if (i == 0) androidx.compose.runtime.withFrameNanos { } else kotlinx.coroutines.delay(50)
                if (mine[0]) { had = true; if (++stayed == RETURN_STAYED) { TopBarFocus.returnTo = null; return@collectLatest }; return@repeat }
                stayed = 0
                // On to the button beside it meanwhile. (This one's own, on the home that is leaving, may hold it a little yet.)
                if (had && TopBarFocus.held && Panels.focusedApp != "tandem:$id") { TopBarFocus.returnTo = null; return@collectLatest }
                if (layerActive(null)) TopBarFocus.ask { runCatching { requester.requestFocus() } }
            }
            // It never took it: the page gets its remembered item instead, so something is always highlighted.
            if (TopBarFocus.returnTo == id) { TopBarFocus.returnTo = null; Nav.focusTick++ }
        }
    }
    item(
        requester,
        Modifier
            .onFocusChanged {
                if (it.hasFocus == mine[0]) return@onFocusChanged
                mine[0] = it.hasFocus
                TopBarFocus.hold(mine, it.hasFocus)
                // Lost to a popup opening over the page: it comes back here when that closes.
                if (!it.hasFocus) TopBarFocus.returnTo = TopBarGate.returnAfterLosing(id, covered = !layerActive(null), was = TopBarFocus.returnTo)
            }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) TopBarFocus.along(view)
                if (e.key != Key.DirectionDown) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown && TopBarFocus.press.leaves(e.nativeKeyEvent.repeatCount)) scope.launch { TopBarFocus.returnTo = null; TopBarFocus.down(focus, view.rootView) }
                true
            },
    )
}

// The other screen's panel for the highlighted button (SystemBarPreview) is in ToolPanels.kt.
