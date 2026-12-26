package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.FeatView
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.playStatus
import io.github.zahakj.tandem.Collections
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.Spacer
import io.github.zahakj.tandem.data.Feats
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TrophyList
import io.github.zahakj.tandem.data.TrophyTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Trophies: one thing to earn at a time on the top screen, the closest first, and the list with its two filters on
 * the other. Tandem's own trophies and the achievements RetroAchievements and Steam have told of are one list
 * (data/Feats.kt orders it and owns every number). Like Play next it is a page over the home, driven by its own
 * state, with no highlight of Compose's to wait for.
 *
 * The finished games are a view of the list. The accounts and what was earned lately are under Y, on the list's
 * screen (TrophiesMore.kt). What a trophy looks like, and the light it stands in, is in TrophySymbols.kt.
 */

/** Everything there is to earn, gathered off the main thread: nothing here asks the network. */
object TrophyFeats {
    var all by mutableStateOf<List<Feat>>(emptyList())
        private set
    @Volatile private var ready = false

    /** Achievements from elsewhere, counted in with what is gathered: the picture tests' made-up ones. */
    internal var extra: List<Feat> = emptyList()

    private fun tandem(): List<Feat> = Feats.tandem(TrophyList.withMaster, Trophies.facts(), ExtrasStore.trophies.unlocked) + finished()

    /** The games marked finished or completed, each with its day when one was noted. */
    private fun finished(): List<Feat> = Collections.visibleGames().filter { !Privacy.isHidden(it) && it.meta.playStatus?.beaten == true }.map { g ->
        val s = g.meta.playStatus
        Feats.finished(g.key, g.title, s?.label.orEmpty(), g.meta.finishedAt, s == GameStatus.Completed)
    }

    /** What is known now; Tandem's own at least, worked out on the spot when nothing was gathered yet. */
    fun now(): List<Feat> {
        if (!ready) runCatching { all = tandem() + extra }
        return all
    }

    suspend fun load() {
        val made = ArrayList<Feat>()
        runCatching { made += tandem() }
        if (RetroAchievements.enabled) for (g in Libraries.games) {
            if (Privacy.isHidden(g) || (RetroAchievements.knownMatch(g) ?: 0) <= 0) continue
            val p = runCatching { RetroAchievements.stored(g) }.getOrNull()?.takeIf { it.total > 0 } ?: continue
            made += Feats.ofGame(FeatFrom.Retro, g.key, g.title, p.players, p.achievements.map {
                FeatItem("${it.id}-${it.order}", it.title, it.description, it.earned, raDateMs(it.earnedAt), it.awarded, it.type == "missable", it.badgeUrl) // tx-ok: the service's word
            })
        }
        runCatching {
            for (e in steamGameEntries()) {
                val g = e.game ?: continue
                made += Feats.ofGame(FeatFrom.Steam, g.key, e.title, 0, e.record.achievements.map {
                    FeatItem(it.id, it.name, it.description, it.unlocked, it.unlockedAt, badge = if (it.unlocked) it.icon else it.iconGray.ifBlank { it.icon })
                })
            }
        }
        made += extra
        withContext(Dispatchers.Main) { all = made; ready = true; TrophiesUi.gathered() }
    }
}

object TrophiesUi {
    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    val showing: Boolean get() = open && !away
    private var origin: Route? = null

    var view by mutableStateOf(FeatView.Closest)
        private set
    var from by mutableStateOf<FeatFrom?>(null)
        private set
    var list by mutableStateOf<List<Feat>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set

    /** Where the highlight is: the two filters, then the list. */
    var row by mutableIntStateOf(ROW_LIST)
        private set
    /** On one screen: the filters and the list are up over the lower part. */
    var deck by mutableStateOf(false)
        private set

    const val ROW_VIEW = 0
    const val ROW_FROM = 1
    const val ROW_LIST = 2

    val views = FeatView.entries
    val sources: List<FeatFrom?> = listOf(null, FeatFrom.Tandem, FeatFrom.Retro, FeatFrom.Steam)

    /** The one on the page: the one in view, or under Y the highlighted unlock when the list knows it. */
    val feat: Feat? get() = TrophyMore.shown ?: list.getOrNull(index)
    val game: Game? get() = feat?.game?.let { k -> Libraries.games.firstOrNull { it.key == k } }

    internal var ctx: Context? = null

    /** A trophy to open on, by its key: where a tile or a panel that showed one leads. */
    fun want(key: String?) {
        wanted = key
        if (open && key != null) { wanted = null; jump(key) }
    }
    private var wanted: String? = null

    fun show() {
        if (open) { away = false; return }
        view = FeatView.Closest; from = null; row = ROW_LIST; deck = false
        TrophyMore.close()
        remake(null)
        wanted?.let { wanted = null; jump(it) }
        origin = Nav.route
        away = false
        open = true
        Sounds.page()
    }

    fun close() {
        if (!open) return
        open = false; away = false; origin = null
    }

    internal fun routeIs(route: Route) {
        if (open && away && route == origin) { away = false; remake(feat?.key) }
    }

    /** The gathering finished: the list is made again, on the same trophy when it is still there. */
    internal fun gathered() { if (open) remake(feat?.key) }

    private fun remake(keep: String?) {
        val made = Feats.list(TrophyFeats.now(), view, from)
        list = made
        index = keep?.let { k -> made.indexOfFirst { it.key == k } }?.takeIf { it >= 0 } ?: 0
    }

    private fun rtl() = io.github.zahakj.tandem.Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    fun step(by: Int) {
        val to = index + by
        if (to !in list.indices) return
        index = to
        Sounds.move()
    }

    fun goTo(i: Int) { if (i in list.indices && i != index) { row = ROW_LIST; index = i; Sounds.move() } }

    /** Straight to one trophy, wherever the filters were: everything from everywhere, or the finished games. */
    fun jump(key: String) {
        val all = TrophyFeats.now()
        if (all.none { it.key == key }) return
        view = if (key.startsWith("f:")) FeatView.Finished else FeatView.All
        from = null; row = ROW_LIST
        if (!TrophyMore.open) deck = false
        remake(key)
    }

    internal fun deckUp(on: Boolean) { deck = on; if (!on) row = ROW_LIST }

    fun pickView(v: FeatView) { if (v != view) { view = v; remake(null); Sounds.select() } }

    fun pickFrom(f: FeatFrom?) { if (f != from && view != FeatView.Finished) { from = f; remake(null); Sounds.select() } }

    /** A: a game's achievement starts its game; one of Tandem's says how far along it is. */
    fun act() {
        val f = feat ?: run { Sounds.error(); return }
        val g = game
        if (g != null) {
            val c = ctx ?: return
            close(); PlayNextUi.close()
            Launcher.launch(Host.activity ?: c, g)
        } else {
            Sounds.select()
            Toasts.show(listOfNotNull(f.detail, TrophyText.right(f).takeIf { it.isNotBlank() }).joinToString("  ·  "))
        }
    }

    /** The places along the strip: Play next, the Journal, this one, Stats. */
    fun goPlace(i: Int) {
        when (i) {
            0 -> { Sounds.select(); close(); PlayNextUi.show() }
            1 -> { close(); JournalUi.show() }
            3 -> { close(); StatsUi.show() }
        }
    }

    /** Y: the accounts and what was earned lately, in place of the list; Y again brings the list back. */
    fun more() {
        if (TrophyMore.open) { Sounds.back(); TrophyMore.close(); if (ScreenRoles.alone) deckUp(false) } else { TrophyMore.show(); if (ScreenRoles.alone) deck = true }
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null

    private var aDown = false
    private var spent = 0

    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press, repeats and release, belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; return false }
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) { if (TrophyMore.open) TrophyMore.pad(dy) else pad(if (rtl()) -dx else dx, dy) }; return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else when (role) {
            TryOnKeys.Role.Keep -> if (aDown) { aDown = false; if (TrophyMore.open) TrophyMore.act() else if (row == ROW_LIST) act() else Sounds.select() }
            TryOnKeys.Role.Cancel -> Unit
        }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        when (row) {
            ROW_LIST -> when {
                dx != 0 -> step(dx)
                dy > 0 -> step(1)
                index > 0 -> step(-1)
                else -> { row = if (view == FeatView.Finished) ROW_VIEW else ROW_FROM; deck = true; Sounds.move() }
            }
            ROW_FROM -> when {
                dx != 0 -> (sources.indexOf(from) + dx).let { i -> if (i in sources.indices) pickFrom(sources[i]) }
                dy < 0 -> { row = ROW_VIEW; Sounds.move() }
                else -> { row = ROW_LIST; Sounds.move() }
            }
            else -> when {
                dx != 0 -> views.getOrNull(views.indexOf(view) + dx)?.let { pickView(it) } ?: Unit
                dy > 0 -> { row = if (view == FeatView.Finished) ROW_LIST else ROW_FROM; Sounds.move() }
                else -> Unit
            }
        }
    }

    fun back() {
        Sounds.back()
        if (TrophyMore.open) { TrophyMore.close(); if (ScreenRoles.alone) deckUp(false) }
        else if (deck && ScreenRoles.alone) deckUp(false) else close()
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        when (b) {
            Button.R1 -> goPlace(3)
            Button.L1 -> goPlace(1)
            Button.Y -> more()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }
}

/** Trophies in words. Every number comes from data/Feats.kt. */
object TrophyText {
    fun view(v: FeatView): String = Tx.s(
        when (v) {
            FeatView.Closest -> R.string.trophies_view_closest
            FeatView.All -> R.string.trophies_view_all
            FeatView.Locked -> R.string.trophies_view_locked
            FeatView.Missable -> R.string.trophies_view_missable
            FeatView.Finished -> R.string.trophies_view_finished
        },
    )

    fun source(f: FeatFrom?): String = when (f) {
        null -> Tx.s(R.string.trophies_from_everywhere)
        FeatFrom.Tandem -> "Tandem" // tx-ok: a name
        FeatFrom.Retro -> "RetroAchievements" // tx-ok: a name
        FeatFrom.Steam -> "Steam" // tx-ok: a name
    }

    /** Where it is from, for the line under its name: the game, or Tandem. */
    fun home(f: Feat): String = if (f.finished) "" else f.gameTitle.ifBlank { source(f.from) }

    /** Its metal, light and shade: its tier's for one of Tandem's, a cool silver for RetroAchievements', a warm copper for Steam's. */
    fun metal(f: Feat): Pair<Color, Color> = f.tier?.metal() ?: if (f.from == FeatFrom.Steam) Color(0xFFFFB98A) to Color(0xFF9A5A36) else Color(0xFFD6E6FA) to Color(0xFF7E93B5)

    fun color(f: Feat): Color = metal(f).first

    fun kicker(f: Feat): String = when {
        f.finished -> f.detail
        f.earned -> Tx.s(R.string.trophies_earned)
        Feats.near(f) -> Tx.s(R.string.trophies_near)
        else -> Tx.s(R.string.trophies_locked)
    }

    private fun amount(f: Feat, n: Long): String = if (f.seconds) formatPlayLong(n) else n.toString()

    fun soFar(f: Feat): String = Tx.s(R.string.trophies_so_far, amount(f, f.have))
    fun goal(f: Feat): String = amount(f, f.goal)

    private fun held(f: Feat, long: Boolean): String? = Feats.percent(f)?.let { p ->
        if (p < 1) Tx.s(if (long) R.string.trophies_players_under else R.string.trophies_have_it_under)
        else Tx.s(if (long) R.string.trophies_players_have else R.string.trophies_have_it, p)
    }

    /** The short say at the end of its row: how far, or when. */
    fun right(f: Feat): String = when {
        f.finished -> if (f.earnedAt > 0) Dates.main(f.earnedAt, DateKind.MonthYear) else ""
        f.earned -> if (f.earnedAt > 0) Dates.main(f.earnedAt, DateKind.Date) else Tx.s(R.string.trophies_earned)
        f.game != null -> listOfNotNull(Tx.p(R.plurals.trophies_left, f.left, f.left), if (f.missable) Tx.s(R.string.trophies_view_missable) else held(f, false)).joinToString("  ·  ")
        f.goal <= 1 -> ""
        f.best && f.have > 0 -> Tx.s(R.string.trophies_best, amount(f, f.have))
        f.seconds -> Tx.s(R.string.trophies_to_go, formatPlayLong(Feats.toGo(f)))
        else -> Feats.toGo(f).toInt().let { Tx.p(R.plurals.trophies_count_to_go, it, it) }
    }

    /** The line of facts on the top screen for a game's achievement. */
    fun facts(f: Feat): String = when {
        f.game == null || f.finished -> ""
        f.earned -> listOfNotNull(f.gameTitle, f.earnedAt.takeIf { it > 0 }?.let { Tx.s(R.string.trophies_earned_on, Dates.main(it, DateKind.Date)) }, held(f, true)).joinToString("  ·  ")
        else -> listOfNotNull(Tx.p(R.plurals.trophies_left_in, f.left, f.left, f.gameTitle), held(f, true), if (f.missable) Tx.s(R.string.trophies_view_missable) else null).joinToString("  ·  ")
    }

    fun none(v: FeatView): String = Tx.s(
        when (v) {
            FeatView.Missable -> R.string.trophies_none_missable
            FeatView.Closest, FeatView.Locked -> R.string.trophies_none_locked
            FeatView.All -> R.string.trophies_none
            FeatView.Finished -> R.string.trophies_none_finished
        },
    )
}

// ---------------------------------------------------------------------------------------------------- the page

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun TrophiesHost() {
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        TrophiesUi.ctx = ctx
        onDispose { if (TrophiesUi.ctx === ctx) TrophiesUi.ctx = null }
    }
    val libs = Libraries.all
    val meta = Store.meta
    val view = Privacy.view
    val sessions = HomeStore.sessions
    val record = ExtrasStore.trophies
    val showing = TrophiesUi.showing
    LaunchedEffect(libs, meta, view, sessions, record, TrophiesUi.open) {
        if (libs == null) return@LaunchedEffect
        withContext(Dispatchers.Default) { runCatching { TrophyFeats.load() } }
    }
    BackHandler(showing && !Nav.overlayOpen) { TrophiesUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> TrophiesUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { TrophiesUi.routeIs(route) }
    val more = TrophyMore.open
    LaunchedEffect(more, TrophyMore.version) { if (more) TrophyMore.load() }
    val feats = TrophyFeats.all
    LaunchedEffect(more, feats) { if (more) TrophyMore.gather() }
    PlaceTurn(showing, Modifier.fillMaxSize()) {
        TrophiesPage()
    }
}

private val MedalSize = 150.dp

@Composable
private fun TrophiesPage() {
    val f = TrophiesUi.feat
    val single = ScreenRoles.alone
    val all = TrophyFeats.all
    Box(Modifier.fillMaxSize().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("trophies")) {
        val ink = f?.let { TrophyText.color(it) } ?: TrophyTier.Gold.metal().first
        // A game's achievement stands on its game's picture; one of Tandem's on a night of its own. Both in the
        // metal's light, which changes with the medal on the press: nothing fades from one to the next.
        val g = TrophiesUi.game
        if (g != null) key(g.key) { HeroArt(g, Modifier.fillMaxSize(), video = false) }
        Box(Modifier.fillMaxSize().trophyLight(ink, Palette.NightDeep, MedalSize, own = g == null, rtl = isRtl))

        Row(Modifier.align(Alignment.TopStart).padding(start = 48.dp, top = 26.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).background(Palette.Butter, CircleShape), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.Trophy, Palette.NightDeep, Modifier.size(17.dp), cut = Palette.Butter) }
            Text(Tx.s(R.string.apps_achievements_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Black)
            // Tandem's own, counted.
            val own = remember(all) { all.filter { it.from == FeatFrom.Tandem && !it.finished } }
            if (own.isNotEmpty()) Text(Tx.p(R.plurals.stats_trophies_earned, own.size, own.count { it.earned }, own.size), color = Palette.Text.copy(alpha = 0.72f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp).testTag("trophies-count"))
        }
        val covered = single && TrophiesUi.deck
        if (f == null) {
            if (!covered) Column(Modifier.align(Alignment.Center).padding(bottom = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Pip(84.dp, mood = 1)
                Text(TrophyText.none(TrophiesUi.view), color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.testTag("trophies-none"))
            }
        } else if (!covered) {
            Column(Modifier.align(Alignment.CenterStart).padding(start = 56.dp, end = 56.dp, bottom = if (single) 110.dp else 70.dp).widthIn(max = 450.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(9.dp).background(ink, CircleShape))
                    Text(TrophyText.kicker(f), color = ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.testTag("trophies-kicker"))
                    // Which metal one of Tandem's is in, in words too.
                    if (f.game == null) f.tier?.let { Text(it.label, color = Palette.Text.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp)) }
                }
                // The name in the medal's light.
                val long = f.title.length
                Text(
                    f.title, fontSize = if (long > 24) 36.sp else if (long > 14) 44.sp else 56.sp, lineHeight = if (long > 24) 42.sp else if (long > 14) 50.sp else 62.sp,
                    fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("trophies-title"),
                    style = balanced().forNames().copy(brush = Brush.verticalGradient(listOf(lerp(ink, Color.White, 0.72f), lerp(ink, Color.White, 0.18f))), shadow = Shadow(ink.copy(alpha = 0.6f), Offset.Zero, 30f)),
                )
                val words = if (f.finished) f.earnedAt.takeIf { it > 0 }?.let { Dates.main(it, DateKind.Date) }.orEmpty() else f.detail
                if (words.isNotBlank()) Text(words, color = Palette.Text.copy(alpha = 0.96f), fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = balanced().forNames())
                if (f.game == null && f.goal > 1 && !f.earned) {
                    Column(Modifier.width(330.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().height(6.dp).background(Palette.Text.copy(alpha = 0.2f), CircleShape)) {
                            Box(Modifier.fillMaxWidth(f.progress).fillMaxHeight().background(ink, CircleShape))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (f.best) TrophyText.right(f) else TrophyText.soFar(f), color = Palette.Text.copy(alpha = 0.82f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(TrophyText.goal(f), color = Palette.Text.copy(alpha = 0.82f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val facts = if (f.game != null) TrophyText.facts(f) else if (f.earned) TrophyText.right(f).let { d -> if (f.earnedAt > 0) Tx.s(R.string.trophies_earned_on, d) else "" } else ""
                    if (facts.isNotBlank()) Text(facts, color = Palette.Text.copy(alpha = 0.82f), fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(), modifier = Modifier.testTag("trophies-facts"))
                }
            }
            Medal(f, MedalSize, 9.dp, Modifier.align(BiasAlignment(MEDAL_BIAS_X, MEDAL_BIAS_Y)), bright = true)
        }
        if (!covered) Shelf(Modifier.align(Alignment.BottomStart).padding(start = 56.dp, end = 56.dp, bottom = if (single) 62.dp else 28.dp))
        if (single) {
            if (!TrophiesUi.deck) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { TrophyHints() }
            AnimatedVisibility(TrophiesUi.deck, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(120))) {
                TrophiesDeck(Modifier.fillMaxWidth().fillMaxHeight(0.72f), compact = true)
            }
        }
    }
}

/**
 * The shelf: a board. On it the ones in view as they are (a ring while still to earn), a divider, the medals earned
 * lately in their metals, and at the far end the games with every achievement earned, crowned. With nothing earned
 * yet the places for the first medals are marked out.
 */
@Composable
private fun Shelf(modifier: Modifier) {
    val list = TrophiesUi.list
    val at = TrophiesUi.index.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    val start = (at - 1).coerceAtMost(list.size - 4).coerceAtLeast(0)
    val shown = (start until minOf(list.size, start + 4)).toList()
    val all = TrophyFeats.all
    val crowned = remember(all, Libraries.all, Privacy.view) {
        val keys = Feats.crowned(all)
        Libraries.games.filter { it.key in keys && !Privacy.isHidden(it) }.take(2)
    }
    val earned = remember(all) { all.filter { it.earned && !it.finished }.sortedByDescending { it.earnedAt } }
    val rest = earned.filter { e -> shown.none { list[it].key == e.key } }.take(if (crowned.size > 1) 4 else 5)
    Column(modifier.fillMaxWidth().testTag("trophies-shelf")) {
        Row(Modifier.fillMaxWidth().height(72.dp).padding(start = 14.dp, end = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (i in shown) {
                val here = i == at && TrophyMore.shown == null
                Box(
                    Modifier.size(if (here) 62.dp else 46.dp).clip(CircleShape).border(2.dp, if (here) Palette.Text else Color.Transparent, CircleShape).clickable { TrophiesUi.goTo(i) }.padding(if (here) 5.dp else 0.dp),
                    contentAlignment = Alignment.Center,
                ) { Medal(list[i], if (here) 52.dp else 46.dp, 3.dp) }
            }
            if (shown.isNotEmpty() && (rest.isNotEmpty() || earned.isEmpty())) Box(Modifier.padding(bottom = 3.dp).size(2.dp, 40.dp).background(Palette.Text.copy(alpha = 0.3f), CircleShape))
            if (earned.isEmpty()) {
                for (tier in listOf(TrophyTier.Bronze, TrophyTier.Silver, TrophyTier.Gold)) MedalPlace(tier.metal().first, 46.dp)
                Text(Tx.s(R.string.trophies_shelf_first), color = Palette.Text.copy(alpha = 0.86f), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, style = balanced(), modifier = Modifier.align(Alignment.CenterVertically).widthIn(max = 220.dp).testTag("trophies-first"))
            } else for (m in rest) Medal(m, 46.dp, 3.dp, Modifier.clip(CircleShape).clickable { TrophiesUi.jump(m.key) })
            Spacer(Modifier.weight(1f))
            for (g in crowned) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Crown(Modifier.size(22.dp, 13.dp))
                Box(Modifier.size(78.dp, 50.dp).clip(RoundedCornerShape(9.dp))) {
                    GameCover(g, 78.dp, fill = true)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(5.dp).background(Palette.Text.copy(alpha = 0.3f), CircleShape))
    }
}

@Composable
private fun Crown(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, h); lineTo(0f, h * 0.2f); lineTo(w * 0.28f, h * 0.6f); lineTo(w * 0.5f, 0f); lineTo(w * 0.72f, h * 0.6f); lineTo(w, h * 0.2f); lineTo(w, h); close()
        }
        drawPath(p, Palette.Butter)
    }
}

@Composable
internal fun RowScope.TrophyHints() {
    val f = TrophiesUi.feat
    if (TrophyMore.open) {
        ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
    } else if (TrophiesUi.row == TrophiesUi.ROW_LIST) {
        if (f?.game != null) ButtonHint("A", Tx.s(R.string.apps_upnext_play), Palette.Mint)
        if (TrophiesUi.list.size > 1) ButtonHint("◀▶", Tx.s(R.string.trophies_hint_next), Palette.Sky, tappable = false)
    } else {
        ButtonHint("◀▶", Tx.s(R.string.common_choose), Palette.Sky, tappable = false)
    }
    if (!TrophyMore.open) ButtonHint("Y", Tx.s(R.string.trophies_more), Palette.Butter)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

/** One of a filter's choices, lit while it is the one in use; the row is ringed while the highlight is on it. */
@Composable
private fun RowScope.Segment(label: String, on: Boolean, ink: Color, tag: String, pick: () -> Unit) {
    Box(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(13.dp)).background(if (on) ink else Color.Transparent).clickable { pick() }.padding(horizontal = 4.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { FitText(label, androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (on) Palette.NightDeep else Palette.Text, minScale = 0.7f) }
}

@Composable
private fun Segments(row: Int, compact: Boolean, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    Row(
        modifier.fillMaxWidth().height(if (compact) 36.dp else 42.dp).clip(shape).background(Palette.Card).border(2.dp, if (TrophiesUi.row == row) Palette.Text else Color.Transparent, shape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), content = content,
    )
}

/** The other screen: the places, what to show and from where, and the list with the one in view ringed. */
@Composable
fun TrophiesDeck(modifier: Modifier = Modifier, compact: Boolean = false) {
    val list = TrophiesUi.list
    val at = TrophiesUi.index
    if (TrophyMore.open) { TrophyMoreDeck(modifier, compact); return }
    Column(
        modifier.background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp).testTag("trophies-deck"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
    ) {
        if (!compact) PlacesStrip(2) { TrophiesUi.goPlace(it) }
        Segments(TrophiesUi.ROW_VIEW, compact) {
            for (v in TrophiesUi.views) Segment(TrophyText.view(v), TrophiesUi.view == v, Palette.Butter, "trophies-view-${v.name}") { TrophiesUi.pickView(v) }
        }
        // The finished games are from anywhere: the sources rest while they are shown.
        Segments(TrophiesUi.ROW_FROM, compact, Modifier.alpha(if (TrophiesUi.view == FeatView.Finished) 0.35f else 1f)) {
            for (s in TrophiesUi.sources) Segment(TrophyText.source(s), TrophiesUi.from == s, Palette.Lavender, "trophies-from-${s?.name ?: "all"}") { TrophiesUi.pickFrom(s) }
        }
        // As many rows as fit, moving with the one in view.
        val rows = if (compact) 3 else 4
        val start = (at - 1).coerceAtMost(list.size - rows).coerceAtLeast(0)
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
            if (list.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(TrophyText.none(TrophiesUi.view), color = Palette.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            for (i in start until minOf(list.size, start + rows)) FeatRow(list[i], i == at && TrophiesUi.row == TrophiesUi.ROW_LIST, i == at, Modifier.weight(1f)) { TrophiesUi.goTo(i) }
            // Fewer than fit: the rest stays empty, so a row is the same height whatever the list.
            repeat((rows - (minOf(list.size, start + rows) - start)).coerceAtLeast(0).let { if (list.isEmpty()) 0 else it }) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            KeyHintBar { TrophyHints() }
        }
    }
}

@Composable
private fun FeatRow(f: Feat, focused: Boolean, here: Boolean, modifier: Modifier, tap: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val ink = TrophyText.color(f)
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (here) Palette.CardHigh else Palette.Card).border(2.dp, if (focused) Palette.Text else Color.Transparent, shape).clickable { tap() }
            .padding(horizontal = 12.dp, vertical = 4.dp).testTag("trophies-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Medal(f, 38.dp, 3.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(f.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            Text(listOf(f.detail, TrophyText.home(f)).filter { it.isNotBlank() }.joinToString("  ·  "), style = LocalTextStyle.current.forNames(), color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val right = TrophyText.right(f)
        if (right.isNotBlank()) Text(right, color = if (f.earned) Palette.Muted else ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.widthIn(max = 190.dp), overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
    }
}
