package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
    /** The emulator picked for a system instead of the suggested one ([EmulatorPicks.NONE]: none). */
    var chosen by mutableStateOf<Map<String, String>>(emptyMap())
    /** The systems picked to play, where there are no games yet. */
    var systems by mutableStateOf<Set<String>>(emptySet())
    /** The systems whose choices are open. */
    var asking by mutableStateOf<List<String>?>(null)
    /** The one system it is all about: a game of it had nothing to play it. */
    var just by mutableStateOf<Platform?>(null)
    /** One emulator was asked for by name, so its list is the first thing on the page. */
    var direct = false

    /** [app] for [systems], or none. */
    fun pick(systems: List<String>, app: EmulatorApp?) { chosen = chosen + systems.associateWith { app?.id ?: EmulatorPicks.NONE } }

    /** Another handheld to suggest for (the pictures and tests). */
    internal var like: Handheld? = null

    fun reset() { chosen = emptyMap(); systems = emptySet(); asking = null; just = null; direct = false }
}

/** The plan and what it was made from. [mine]: for games the person has; else the popular systems to pick from. */
internal class EmulatorView(val picks: EmulatorPicks, val on: Handheld, val systems: List<PickSystem>, val platforms: Map<String, Platform>, val mine: Boolean, val plan: PickPlan) {
    /** A row for each emulator to choose; where there are no games yet, for each system. */
    val rows: List<EmulatorChoice> = systems.filter { !it.ready }.mapNotNull { s -> platforms[s.id]?.let { it to picks.options(s, on) } }
        .let { by -> if (mine) emulatorChoices(by) else by.filter { it.second.isNotEmpty() }.map { (p, o) -> EmulatorChoice(listOf(p), o) } }

    /** What [r] gets now; null for none. One too heavy for the handheld is never chosen for the player. */
    fun chosenFor(r: EmulatorChoice): EmulatorApp? {
        val id = EmulatorSetup.chosen[r.systems[0].id]
        return if (id == null) r.options.firstOrNull { picks.fit(it, on) != Fit.Heavy } else r.options.firstOrNull { it.id == id }
    }

    /** One entry for each emulator to get, with the systems it is for. */
    val wanted: List<Pick> get() = rows.filter { mine || it.systems[0].id in EmulatorSetup.systems }
        .mapNotNull { r -> chosenFor(r)?.let { it to r.systems.map { s -> s.id } } }.groupBy({ it.first }, { it.second }).map { (a, ids) -> Pick(a, ids.flatten()) }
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
    return remember(from, installed, two, just, popular) {
        val picks = EmulatorPicks.load(ctx)
        val shown = (if (mine.isNotEmpty()) from else picks.popular.mapNotNull { id -> from.firstOrNull { it.id == id } }).let { all -> if (just == null || all.any { it.id == just.id }) all else all + just }
        val systems = shown.mapNotNull(::seen)
        val on = handheld(ctx)
        EmulatorView(picks, on, systems, (popular.orEmpty() + shown).associateBy { it.id }, mine.isNotEmpty(), picks.plan(systems, on))
    }
}

/** How big [a]'s file was when it was looked at: the newest one's own size comes with the list to say yes to. */
private fun bytesOf(a: EmulatorApp, v: EmulatorView): Long = EmulatorFiles.checked(a.from, v.on)?.size ?: 0

private fun inSize(bytes: Long): String = iso(Tx.size(bytes))

/** A circle, filled with a tick once chosen. */
@Composable
internal fun Tick(on: Boolean, size: Dp = 26.dp) {
    if (on) Box(Modifier.size(size).clip(CircleShape).background(Palette.Mint), contentAlignment = Alignment.Center) { TickMark(Palette.OnAccent, Modifier.size(size * 0.54f)) }
    else Box(Modifier.size(size).border(2.dp, Palette.Muted.copy(alpha = 0.6f), CircleShape))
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
    if (EmulatorGets.offer != null || EmulatorGets.looking) return StepColumn(page) { OfferStep(v, title, page, back) }
    if (asking != null) return Choose(asking, v, title)
    if (EmulatorGets.active) return StepColumn(page) { GettingStep(v, title, page, next) }
    val route = "welcome:emulators"
    val rows = v.rows
    val wanted = v.wanted
    fun key(r: EmulatorChoice) = "sys:${r.systems[0].id}"
    val done = rows.isEmpty()
    val target = rememberFocusTarget(route, (if (wanted.isNotEmpty()) listOf("get") else if (v.mine) listOf("next") else rows.take(1).map(::key)) + rows.map(::key) + "next")
    // The row the highlight is on: what its emulator is good for stands under the list.
    var on by remember { mutableStateOf<String?>(null) }
    StepColumn(page && !done) {
        title(
            Tx.s(if (done) R.string.getemu_title_ready else if (v.mine) R.string.getemu_title else R.string.getemu_title_pick),
            Tx.s(if (done) R.string.getemu_detail_ready else if (v.mine) R.string.getemu_detail else R.string.getemu_detail_pick),
        )
        val told = rows.firstOrNull { key(it) == on }
        val others: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallSystems(Tx.s(R.string.getemu_ready), v.plan.ready, v, Palette.Mint)
                if (v.mine) SmallSystems(Tx.s(R.string.getemu_none), v.plan.none, v, Palette.Muted, name = true)
            }
        }
        if (!done) RowList(rows, fill = page && oneNarrow, line = { if (told != null) v.chosenFor(told).let { a -> UnderLine(if (a == null) Tx.s(R.string.start_none_line) else emulatorWhy(a, v.picks.fit(a, v.on))) } else others() }) { r, m, high ->
            val key = key(r)
            val a = v.chosenFor(r)
            val first = !v.mine || a == null || rows.first { v.chosenFor(it) == a } === r
            val ticked = if (v.mine) null else r.systems[0].id in EmulatorSetup.systems
            RowButton(
                emulatorAnswer(r, a, Fit.Good, first, a?.let { sizeOf(it, v) }, most = if (oneNarrow) 2 else 5, ticked = ticked),
                m.takesFocus(route, key, target == key).sideSteps(if (r.options.size < 2) null else ({ by -> step(r, v, by) })), Palette.forName(r.systems[0].id), wide = true, high = high, narrow = rowNarrow, onFocus = { on = key },
            ) {
                if (v.mine) EmulatorSetup.asking = r.systems.map { it.id }
                else { val id = r.systems[0].id; Sounds.toggle(ticked != true); EmulatorSetup.systems = EmulatorSetup.systems.let { if (ticked == true) it - id else it + id } }
            }
        } else if (v.plan.ready.isNotEmpty()) others()
        Spacer(Modifier.height(if (oneNarrow) 6.dp else 12.dp))
        Row(Modifier.focusRow().onFocusChanged { if (it.hasFocus) on = null }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (wanted.isNotEmpty()) PillButton(
                wanted.sumOf { if (EmulatorGets.via(it.app) == GetVia.Tandem) bytesOf(it.app, v) else 0L }.let { n -> if (n == 0L) Tx.p(R.plurals.getemu_get_store, wanted.size) else Tx.p(R.plurals.getemu_get, wanted.size, wanted.size, inSize(n)) }, Palette.Mint, Modifier.takesFocus(route, "get", target == "get"), filled = true,
            ) { EmulatorGets.look(ctx, wanted); Nav.focusTick++ }
            PillButton(Tx.s(if (page) R.string.common_back else if (done) R.string.look_welcome_next else R.string.look_welcome_skip_now), Palette.Lavender, Modifier.takesFocus(route, "next", target == "next")) { next() }
            if (!done) Column(Modifier.weight(1f)) {
                val style = if (oneNarrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
                // Said before the press, in a build that fetches none itself.
                wanted.count { EmulatorGets.via(it.app) != GetVia.Tandem }.takeIf { it > 0 }?.let { n -> FitText(Tx.p(R.plurals.getemu_on_page, n), style, color = Palette.Butter, minScale = 0.7f) }
                // On a small screen it is said where one is chosen, and at the end.
                if (!oneNarrow) ShrinkText(Tx.s(R.string.getemu_files), style, color = Palette.Muted, maxLines = 2)
            }
        }
    }
}

/** The next emulator for [r], or the one before; none is the last. */
private fun step(r: EmulatorChoice, v: EmulatorView, by: Int) {
    val all = r.options + null
    EmulatorSetup.pick(r.systems.map { it.id }, all[(all.indexOf(v.chosenFor(r)) + by).mod(all.size)])
}

private fun sizeOf(a: EmulatorApp, v: EmulatorView): String? = if (EmulatorGets.via(a) != GetVia.Tandem) null else bytesOf(a, v).takeIf { it > 0 }?.let(::inSize)

/** One line about the highlighted row. */
@Composable
private fun UnderLine(text: String) = FitText(text, MaterialTheme.typography.labelLarge, color = Palette.Muted, minScale = 0.7f)

/** The emulators there are for [systems], and none. */
@Composable
private fun Choose(systems: List<String>, v: EmulatorView, title: @Composable (String, String) -> Unit) {
    val route = "welcome:emulators:${systems.first()}"
    val ctx = LocalContext.current
    BackHandler(EmulatorSetup.just == null) { EmulatorSetup.asking = null }
    val r = v.rows.firstOrNull { c -> c.systems.any { it.id == systems[0] } } ?: return
    val now = v.chosenFor(r)
    val all = r.options + null
    fun key(a: EmulatorApp?) = a?.id ?: EmulatorPicks.NONE
    // It opens on the ticked one, wherever the highlight was the last time.
    remember(route) { FocusMemory.forget(route) }
    val target = rememberFocusTarget(route, listOf(key(now)) + all.map(::key))
    var on by remember { mutableStateOf<EmulatorApp?>(now) }
    val ps = r.systems
    StepColumn(true) {
        title(Tx.s(R.string.getemu_choose, Tx.list(ps.take(3)) { if (ps.size == 1) it.name else it.shortName } + if (ps.size > 3) " +${ps.size - 3}" else ""), Tx.s(R.string.getemu_files))
        RowList(all, fill = false, line = { UnderLine(on.let { a -> if (a == null) Tx.s(R.string.start_none_line) else emulatorWhy(a, v.picks.fit(a, v.on)) }) }) { a, m, high ->
            RowButton(
                Answer(a?.name ?: Tx.s(R.string.start_none), note = a?.let { if (EmulatorGets.via(it) == GetVia.Tandem) sizeOf(it, v) else Tx.s(R.string.getemu_page) }, ticked = a == now),
                m.takesFocus(route, key(a), target == key(a)), Palette.forName(ps[0].id), wide = true, high = high, onFocus = { on = a },
            ) {
                Sounds.confirm()
                val just = EmulatorSetup.just
                EmulatorSetup.pick(ps.map { it.id }, a)
                // It was asked for this one system: straight on to getting it, and Back comes here again.
                if (just == null) EmulatorSetup.asking = null
                else if (a == null) EmulatorsUi.leave()
                else { EmulatorGets.look(ctx, listOf(Pick(a, listOf(just.id)))); Nav.focusTick++ }
            }
        }
    }
}

/** How many of the person's systems have nothing to play them that could be got; null while that isn't known, or without games. */
@Composable
internal fun emulatorsNeeded(): Int? = rememberEmulatorView()?.takeIf { it.mine }?.plan?.gets?.sumOf { it.systems.size }
