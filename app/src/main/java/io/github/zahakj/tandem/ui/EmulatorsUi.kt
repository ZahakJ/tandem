package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.EmulatorApp
import io.github.zahakj.tandem.EmulatorFiles
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.GetVia
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Fit
import io.github.zahakj.tandem.Handheld
import io.github.zahakj.tandem.LaunchSpec
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Pick
import io.github.zahakj.tandem.PickPlan
import io.github.zahakj.tandem.PickSystem
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroArchCores
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.VitaPorts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * "Get your emulators", a step of the first setup: a card for each emulator to get, with the systems it is for, ticked
 * already when nothing installed plays them. A on a card shows the others that could, each with a line on what it is
 * good for. What to suggest is EmulatorPicks' business; this only shows it.
 */

/** What the person has changed about the suggestions, for as long as Tandem runs. */
internal object EmulatorSetup {
    /** The emulator picked for a system instead of the suggested one. */
    var chosen by mutableStateOf<Map<String, String>>(emptyMap())
    /** Emulators ticked or not by hand. */
    var ticks by mutableStateOf<Map<String, Boolean>>(emptyMap())
    /** The systems picked to play, where there are no games yet. */
    var systems by mutableStateOf<Set<String>>(emptySet())
    /** The systems whose choices are open. */
    var asking by mutableStateOf<List<String>?>(null)
    /** The one system it is all about: a game of it had nothing to play it. */
    var just by mutableStateOf<Platform?>(null)
    /** One emulator was asked for by name, so its list is the first thing on the page. */
    var direct = false

    fun pick(systems: List<String>, app: EmulatorApp) {
        chosen = chosen + systems.associateWith { app.id }
        ticks = ticks + (app.id to true)
        asking = null
    }

    /** Another handheld to suggest for (the pictures and tests). */
    internal var like: Handheld? = null

    fun reset() { chosen = emptyMap(); ticks = emptyMap(); systems = emptySet(); asking = null; just = null; direct = false }
}

/** The plan and what it was made from. [mine]: for games the person has; else the popular systems to pick from. */
internal class EmulatorView(val picks: EmulatorPicks, val on: Handheld, val systems: List<PickSystem>, val platforms: Map<String, Platform>, val mine: Boolean, val plan: PickPlan) {
    fun ticked(a: EmulatorApp): Boolean = EmulatorSetup.ticks[a.id] ?: (picks.fit(a, on) != Fit.Heavy)
    val wanted: List<Pick> get() =
        if (mine) plan.gets.filter { ticked(it.app) }
        else plan.gets.mapNotNull { p -> p.systems.filter { it in EmulatorSetup.systems }.takeIf { it.isNotEmpty() }?.let { Pick(p.app, it) } }
}

internal fun handheld(ctx: android.content.Context): Handheld = EmulatorSetup.like ?: Handheld.of(ctx, ScreenRoles.gamesHaveSecond)

internal fun seen(p: Platform): PickSystem? {
    val all = p.allPlayers.filter { !VitaPorts.isPort(it.packageName) }
    // Android's own apps, films and books need no emulator.
    if (p.isApps || all.isEmpty() || all.all { it.component == LaunchSpec.ANY_APP }) return null
    return PickSystem(p.id, p.players.any { !VitaPorts.isPort(it.packageName) }, all.any { RetroArchCores.core(it) != null })
}

/** Null until the systems are known. */
@Composable
internal fun rememberEmulatorView(): EmulatorView? {
    val ctx = LocalContext.current
    val libs = Libraries.all ?: return null
    val installed = Emulators.installed
    val two = ScreenRoles.gamesHaveSecond
    val mine = remember(libs) { libs.filter { it.games.isNotEmpty() }.map { it.platform }.filter { seen(it) != null } }
    // Some are being got for a system without games yet: it is shown all the same.
    val coming = (EmulatorGets.offer.orEmpty() + EmulatorGets.others).flatMap { it.systems } + EmulatorGets.jobs.flatMap { it.systems }
    val all = mine.isEmpty() || coming.any { id -> mine.none { it.id == id } }
    val popular by produceState<List<Platform>?>(null, all) {
        if (all) value = withContext(Dispatchers.IO) { Platforms.all(ctx) }
    }
    val just = EmulatorSetup.just
    val from = if (mine.isNotEmpty()) mine else popular ?: return null
    return remember(from, installed, two, EmulatorSetup.chosen, just, popular) {
        val picks = EmulatorPicks.load(ctx)
        val shown = (if (mine.isNotEmpty()) from else picks.popular.mapNotNull { id -> from.firstOrNull { it.id == id } }).let { all -> if (just == null || all.any { it.id == just.id }) all else all + just }
        val systems = shown.mapNotNull(::seen)
        val on = handheld(ctx)
        EmulatorView(picks, on, systems, (popular.orEmpty() + shown).associateBy { it.id }, mine.isNotEmpty(), picks.plan(systems, on, EmulatorSetup.chosen))
    }
}

private fun whyLine(a: EmulatorApp): String? = when (a.why) {
    "most" -> R.string.getemu_why_most
    "one_app" -> R.string.getemu_why_one_app
    "two_screens" -> R.string.getemu_why_two_screens
    "steady" -> R.string.getemu_why_steady
    "early" -> R.string.getemu_why_early
    "native" -> R.string.getemu_why_native
    "pc_stores" -> R.string.getemu_why_pc_stores
    "pc_files" -> R.string.getemu_why_pc_files
    else -> null
}?.let { Tx.s(it) }

/** Why it may not run well here, else null. */
private fun fitLine(a: EmulatorApp, v: EmulatorView): String? = when (v.picks.fit(a, v.on)) {
    Fit.Heavy -> Tx.s(R.string.getemu_heavy)
    Fit.Slow -> Tx.s(R.string.getemu_slow, a.ramGood)
    else -> null
}

/** How big [a]'s file was when it was looked at: the newest one's own size comes with the list to say yes to. */
private fun bytesOf(a: EmulatorApp, v: EmulatorView): Long = EmulatorFiles.checked(a.from, v.on)?.size ?: 0

private fun inSize(bytes: Long): String = iso(Tx.size(bytes))

/** The systems' icon, or up to three, each partly over the one before: those too small for a name, which would be cut. */
@Composable
internal fun SystemStack(ps: List<Platform>, modifier: Modifier = Modifier) {
    val shown = ps.take(3)
    val size = if (shown.size > 1) 38.dp else 48.dp
    val step = size * 0.5f
    Box(modifier.size(size + step * (shown.size - 1).coerceAtLeast(0), size)) {
        shown.forEachIndexed { i, p -> SystemIcon(p, size, Modifier.offset(x = step * i)) }
    }
}

/** A circle, filled with a tick once chosen. */
@Composable
internal fun Tick(on: Boolean, size: Dp = 26.dp) {
    if (on) Box(Modifier.size(size).clip(CircleShape).background(Palette.Mint), contentAlignment = Alignment.Center) { TickMark(Palette.OnAccent, Modifier.size(size * 0.54f)) }
    else Box(Modifier.size(size).border(2.dp, Palette.Muted.copy(alpha = 0.6f), CircleShape))
}

@Composable
private fun GetCard(pick: Pick, on: Boolean, v: EmulatorView, modifier: Modifier, onClick: () -> Unit) {
    // As many names as there is room for, then how many more.
    val names = if (oneNarrow || listOf("ja", "zh").any { io.github.zahakj.tandem.Lang.locale.language == it }) 2 else 3 // tx-ok: their comma is a whole letter wide
    val ps = pick.systems.mapNotNull { v.platforms[it] }
    val color = Palette.forName(ps.first().id)
    FocusCard(modifier, glow = color, shape = RoundedCornerShape(18.dp), lifts = false, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().background(lerp(color, Palette.Night, if (on) 0.74f else 0.88f)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SystemStack(ps)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                FitText(if (ps.size == 1) ps[0].name else if (ps.size <= names) Tx.list(ps) { it.shortName } else Tx.list(ps.take(names)) { it.shortName } + " " + iso("+${ps.size - names}"), MaterialTheme.typography.titleMedium, minScale = 0.65f)
                FitText(pick.app.name, MaterialTheme.typography.bodyMedium, color = lerp(color, Palette.Text, 0.55f))
                fitLine(pick.app, v)?.let { FitText(it, MaterialTheme.typography.labelMedium, color = Palette.Butter, minScale = 0.6f) }
            }
            Spacer(Modifier.width(10.dp))
            Tick(on)
        }
    }
}

/** Small icons after a word: the systems that need nothing; by [name] where nothing else on the screen says which they are. */
@Composable
private fun SmallSystems(word: String, ids: List<String>, v: EmulatorView, color: Color, name: Boolean = false) {
    if (ids.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        val most = if (oneNarrow) 5 else 9
        Text(word, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        if (name) Text(Tx.list(ids.mapNotNull { v.platforms[it] }) { it.shortName }, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { ids.take(most).forEach { id -> v.platforms[id]?.let { SystemIcon(it, 24.dp) } } }
        if (!name && ids.size > most) Text("+${ids.size - most}", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
    }
}

/** The step itself, or as a [page] of its own. [next]: on to the next one, or back from the page; pressed or not. */
@Composable
internal fun EmulatorsStep(title: @Composable (String, String) -> Unit, page: Boolean = false, back: () -> Unit = { emulatorsBack() }, next: () -> Unit) {
    val v = rememberEmulatorView() ?: return Box(Modifier.fillMaxWidth().height(200.dp))
    val asking = EmulatorSetup.asking
    val ctx = LocalContext.current
    if (EmulatorGets.offer != null || EmulatorGets.looking) return Column { OfferStep(v, title, page, back) }
    if (asking != null) return Choose(asking, v, title)
    if (EmulatorGets.active) return Column { GettingStep(v, title, page, next) }
    val route = "welcome:emulators"
    val wanted = v.wanted
    // Games there are: a card for each emulator. None yet: one for each system to play, and a press ticks it.
    val shown = if (v.mine) v.plan.gets else v.plan.gets.flatMap { p -> p.systems.map { Pick(p.app, listOf(it)) } }.sortedBy { p -> v.systems.indexOfFirst { it.id == p.systems[0] } }
    fun key(p: Pick) = if (v.mine) "app:${p.app.id}" else "sys:${p.systems[0]}"
    val cards = shown.map(::key)
    val target = rememberFocusTarget(route, (if (wanted.isEmpty()) if (v.mine) listOf("next") else cards.take(1) else listOf("get", "next")) + cards + "next")
    val done = v.plan.gets.isEmpty()
    Column {
        title(
            Tx.s(if (done) R.string.getemu_title_ready else if (v.mine) R.string.getemu_title else R.string.getemu_title_pick),
            Tx.s(if (done) R.string.getemu_detail_ready else if (v.mine) R.string.getemu_detail else R.string.getemu_detail_pick),
        )
        // The buttons keep their line: it is the cards that give way to large text.
        if (!done) CardRows(shown, page) { p, m ->
            val key = key(p)
            val on = if (v.mine) v.ticked(p.app) else p.systems[0] in EmulatorSetup.systems
            GetCard(p, on, v, m.takesFocus(route, key, target == key)) {
                if (v.mine) EmulatorSetup.asking = p.systems
                else { Sounds.toggle(!on); EmulatorSetup.systems = EmulatorSetup.systems.let { if (on) it - p.systems[0] else it + p.systems[0] } }
            }
        }
        if (v.plan.ready.isNotEmpty() || (v.mine && v.plan.none.isNotEmpty())) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallSystems(Tx.s(R.string.getemu_ready), v.plan.ready, v, Palette.Mint)
            if (v.mine) SmallSystems(Tx.s(R.string.getemu_none), v.plan.none, v, Palette.Muted, name = true)
        }
        Spacer(Modifier.height(if (oneNarrow) 8.dp else 12.dp))
        Row(Modifier.focusRow(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (wanted.isNotEmpty()) PillButton(
                wanted.sumOf { if (EmulatorGets.via(it.app) == GetVia.Tandem) bytesOf(it.app, v) else 0L }.let { n -> if (n == 0L) Tx.p(R.plurals.getemu_get_store, wanted.size) else Tx.p(R.plurals.getemu_get, wanted.size, wanted.size, inSize(n)) }, Palette.Mint, Modifier.takesFocus(route, "get", target == "get"), filled = true,
            ) { EmulatorGets.look(ctx, wanted); Nav.focusTick++ }
            PillButton(Tx.s(if (page) R.string.common_back else if (done) R.string.look_welcome_next else R.string.look_welcome_skip_now), Palette.Lavender, Modifier.takesFocus(route, "next", target == "next")) { next() }
            if (!done) Column(Modifier.weight(1f)) {
                val style = if (oneNarrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
                // Said before the press: not all of them come by themselves.
                wanted.count { EmulatorGets.via(it.app) != GetVia.Tandem }.takeIf { it > 0 }?.let { n ->
                    FitText(Tx.p(if (EmulatorGets.hasPlay()) R.plurals.getemu_in_play else R.plurals.getemu_on_page, n), style, color = Palette.Butter, minScale = 0.7f)
                }
                ShrinkText(Tx.s(R.string.getemu_files), style, color = Palette.Muted, maxLines = 2)
            }
        }
    }
}

/** A choice's card: its name, two lines about it and its size, also in large text. */
private val ChoiceHeight: Dp @Composable get() = 138.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

/** The emulators there are for [systems]; for one that covers several, those with others too are under them. */
@Composable
private fun Choose(systems: List<String>, v: EmulatorView, title: @Composable (String, String) -> Unit) {
    val route = "welcome:emulators:${systems.first()}"
    val ctx = LocalContext.current
    BackHandler(EmulatorSetup.just == null) { EmulatorSetup.asking = null }
    val ps = systems.mapNotNull { v.platforms[it] }
    val first = v.systems.first { it.id == systems[0] }
    val options = v.picks.options(first, v.on).let { all -> if (systems.size == 1) all else all.filter { a -> systems.all { s -> a in v.picks.options(v.systems.first { it.id == s }, v.on) } } }
    val now = v.plan.gets.firstOrNull { systems[0] in it.systems }?.app
    val more = if (systems.size == 1) emptyList() else systems.filter { s -> v.picks.options(v.systems.first { it.id == s }, v.on).size > options.size }
    val on = now != null && v.ticked(now)
    val target = rememberFocusTarget(route, listOfNotNull(now?.takeIf { on }?.id) + options.map { it.id } + "none" + more)
    title(Tx.s(R.string.getemu_choose, Tx.list(ps.take(3)) { if (ps.size == 1) it.name else it.shortName } + if (ps.size > 3) " +${ps.size - 3}" else ""), Tx.s(R.string.getemu_files))
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRow(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        options.forEachIndexed { i, a ->
            val color = Palette.forName(ps.first().id)
            FocusCard(
                Modifier.weight(1f).height(ChoiceHeight).takesFocus(route, a.id, target == a.id), glow = color, shape = RoundedCornerShape(20.dp), lifts = false,
                onClick = {
                    Sounds.confirm()
                    val just = EmulatorSetup.just
                    EmulatorSetup.pick(systems, a)
                    // It was asked for this one system: straight on to getting it, and Back comes here again.
                    if (just != null) { EmulatorSetup.just = just; EmulatorSetup.asking = systems; EmulatorGets.look(ctx, listOf(Pick(a, systems))); Nav.focusTick++ }
                },
            ) {
                Column(Modifier.fillMaxSize().background(lerp(color, Palette.Night, if (on && a == now) 0.72f else 0.86f)).padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FitText(a.name, MaterialTheme.typography.titleLarge, Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Tick(on && a == now)
                    }
                    whyLine(a)?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    Spacer(Modifier.weight(1f))
                    val note = fitLine(a, v)
                    FitText(
                        note ?: listOfNotNull(Tx.s(R.string.getemu_suggested).takeIf { i == 0 && options.size > 1 }, if (EmulatorGets.via(a) == GetVia.Tandem) inSize(bytesOf(a, v)) else Tx.s(if (EmulatorGets.hasPlay()) R.string.getemu_play else R.string.getemu_page)).joinToString(" · "),
                        MaterialTheme.typography.labelLarge, color = if (note != null) Palette.Butter else lerp(color, Palette.Text, 0.5f), minScale = 0.7f,
                    )
                }
            }
        }
        FocusCard(
            Modifier.weight(if (options.size == 1) 0.6f else 0.7f).height(ChoiceHeight).takesFocus(route, "none", target == "none"), glow = Palette.Lavender, shape = RoundedCornerShape(20.dp), lifts = false,
            onClick = { now?.let { EmulatorSetup.ticks = EmulatorSetup.ticks + (it.id to false) }; Sounds.toggle(false); if (EmulatorSetup.just != null) EmulatorsUi.leave() else EmulatorSetup.asking = null },
        ) {
            Box(Modifier.fillMaxSize().background(Palette.NightDeep).padding(12.dp), contentAlignment = Alignment.Center) { ShrinkText(Tx.s(R.string.getemu_skip_one), MaterialTheme.typography.titleMedium, color = Palette.Muted, maxLines = 2, textAlign = TextAlign.Center) }
        }
    }
    if (more.isNotEmpty()) Row(Modifier.padding(top = 6.dp).focusRow(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Tx.s(R.string.getemu_other_for), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        more.forEach { id ->
            FocusCard(Modifier.size(46.dp).takesFocus(route, id, target == id), glow = Palette.forName(id), shape = RoundedCornerShape(12.dp), lifts = false, onClick = { EmulatorSetup.asking = listOf(id) }) {
                v.platforms[id]?.let { SystemIcon(it, 46.dp) }
            }
        }
    }
}

/** How many of the person's systems have nothing to play them that could be got; null while that isn't known, or without games. */
@Composable
internal fun emulatorsNeeded(): Int? = rememberEmulatorView()?.takeIf { it.mine }?.plan?.gets?.sumOf { it.systems.size }
