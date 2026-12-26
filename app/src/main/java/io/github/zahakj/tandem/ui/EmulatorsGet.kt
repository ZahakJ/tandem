package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.zahakj.tandem.EmulatorApp
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.GetHold
import io.github.zahakj.tandem.GetItem
import io.github.zahakj.tandem.GetJob
import io.github.zahakj.tandem.GetStage
import io.github.zahakj.tandem.GetTrouble
import io.github.zahakj.tandem.GetVia
import io.github.zahakj.tandem.Pick
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroArchCores
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx

/*
 * After the choosing (EmulatorsUi.kt): the list with versions and sizes to say yes to, then the same cards filling as
 * the files come, and Android's question for each. The same in the first setup and as a page from Settings.
 */

/** The page of its own, from Settings and from a game that nothing can play. */
object EmulatorsUi {
    const val ID = "emulators"

    fun crumb(id: String): String? = if (id == ID) Tx.s(R.string.getemu_row) else null

    /** The system whose page asked for one: that page is up again after Back. */
    private var from: String? = null

    fun open() { fresh(); Nav.go(Route.Tool(ID)) }

    /** Nothing of an earlier visit is in the way; what is being got stays. */
    private fun fresh() {
        EmulatorGets.withdraw()
        EmulatorSetup.asking = null
        EmulatorSetup.just = null
        EmulatorSetup.direct = false
        from = null
    }

    /** Back to where it was opened. */
    fun leave() {
        val page = from
        fresh()
        if (!Nav.back()) Nav.go(Route.Home)
        if (Nav.route == Route.Systems) SystemsReturn.open = page
    }

    /** Whether Tandem's list has one for [system]; [open] then shows the choices. */
    fun has(ctx: Context, system: Platform): Boolean = seen(system)?.let { EmulatorPicks.load(ctx).options(it, handheld(ctx)).isNotEmpty() } == true

    /** The one of [players] that Tandem suggests for [system]. */
    internal fun suggested(ctx: Context, system: Platform, players: List<io.github.zahakj.tandem.LaunchSpec>) = seen(system)?.let { EmulatorPicks.load(ctx).suggested(it, handheld(ctx), players) }

    fun open(ctx: Context, system: Platform) {
        fresh()
        EmulatorSetup.just = system
        EmulatorSetup.asking = listOf(system.id)
        Nav.go(Route.Tool(ID))
    }

    /** [pkg] itself for [system]; false when it isn't on Tandem's list. */
    fun get(ctx: Context, pkg: String, system: String): Boolean {
        val app = EmulatorPicks.load(ctx).apps.firstOrNull { it.pkg == pkg && it.from.direct } ?: return false
        fresh()
        from = system
        EmulatorSetup.direct = true
        EmulatorGets.look(ctx, listOf(Pick(app, listOf(system))))
        Nav.go(Route.Tool(ID))
        return true
    }
}

/** One step back inside the flow; false where it began. */
internal fun emulatorsBack(): Boolean = when {
    // Asked for by name from somewhere else: there is nothing of its own under the list.
    EmulatorSetup.direct && !EmulatorGets.active -> false
    EmulatorGets.offer != null || EmulatorGets.looking -> { EmulatorGets.withdraw(); Nav.focusTick++; true }
    EmulatorSetup.asking != null && EmulatorSetup.just == null -> { EmulatorSetup.asking = null; Nav.focusTick++; true }
    else -> false
}

@Composable
internal fun EmulatorsScreen() {
    val back = { if (!emulatorsBack()) EmulatorsUi.leave() }
    BackHandler { back() }
    LaunchedEffect(Unit) { Selection.current = Selected.Setting(Tx.s(R.string.getemu_row), "", Tx.s(R.string.getemu_row_help), Palette.Mint, Tx.s(R.string.common_choose)) }
    Box(Modifier.fillMaxSize().padding(horizontal = if (oneNarrow) 20.dp else 34.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth()) { EmulatorsStep({ t, d -> StepTitle(t, d) }, page = true, back = back) { EmulatorsUi.leave() } }
    }
}

/** The cards of a list, two or three across, a part of the next line showing when there is more. */
@Composable
internal fun <T> ColumnScope.CardRows(all: List<T>, page: Boolean, card: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.weight(1f, fill = false)) {
        val columns = if (maxWidth >= 660.dp) 3 else 2
        val scroll = rememberScrollState()
        val high = CardHeight
        val gap = 10.dp
        val lines = (all.size + columns - 1) / columns
        // Whole lines when they all fit; else two (on a page as many as there is room for) and half of the next.
        val room = ((maxHeight - 16.dp - high * 0.5f) / (high + gap)).toInt().coerceAtLeast(1)
        // All of a short list where it fits to the point, without room for half a line more.
        val whole = 16.dp + high * lines + gap * (lines - 1) <= maxHeight && lines <= (if (page) room + 1 else 2)
        val most = if (whole) lines else if (page) room else minOf(2, room)
        val shown = if (lines <= most) lines.toFloat() else most + 0.5f
        Column(
            Modifier.heightIn(max = 16.dp + high * shown + gap * (if (lines <= most) lines - 1 else most))
                // A little wider than its place: while its edges fade it is a picture of its own, which would cut the highlight round the outer cards.
                .layout { m, c ->
                    val out = 8.dp.roundToPx()
                    val p = m.measure(c.copy(maxWidth = c.maxWidth + out * 2))
                    layout(p.width - out * 2, p.height) { p.place(-out, 0) }
                }
                .fadingEdges(scroll, length = 18.dp).verticalScroll(scroll).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            all.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth().focusRow(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    line.forEach { card(it, Modifier.weight(1f).height(high)) }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

internal val CardHeight: Dp @Composable get() = (if (oneNarrow) 64.dp else 70.dp) * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

/** In one piece in right to left. */
internal fun iso(s: String): String = if (io.github.zahakj.tandem.Lang.layoutDirection == LayoutDirection.Rtl) Tx.isolate(s) else s

private fun from(i: GetItem): String = when (i.via) {
    GetVia.Tandem -> io.github.zahakj.tandem.EmulatorFiles.site(i.app.from).orEmpty()
    GetVia.Play -> Tx.s(R.string.getemu_play)
    GetVia.Obtainium -> "Obtainium" // tx-ok: a name
    GetVia.Page -> Tx.s(R.string.getemu_page)
}

private fun openLabel(v: GetVia): String = Tx.s(when (v) { GetVia.Play -> R.string.getemu_open_play; GetVia.Obtainium -> R.string.getemu_open_obtainium; else -> R.string.getemu_open_page })

/** One emulator: its systems' tile, its name, a line about it and [more] in another, and [fill] of a bar under them (null: none). */
@Composable
private fun AppCard(name: String, systems: List<Platform>, line: String, lineColor: Color, on: Boolean, modifier: Modifier, fill: (() -> Float)? = null, tick: Boolean? = null, more: String? = null, onClick: () -> Unit) {
    val color = systems.firstOrNull()?.let { Palette.forName(it.id) } ?: Palette.Mint
    FocusCard(modifier, glow = color, shape = RoundedCornerShape(18.dp), lifts = false, onClick = onClick) {
        Row(Modifier.fillMaxSize().background(lerp(color, Palette.Night, if (on) 0.74f else 0.88f)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (systems.isNotEmpty()) SystemStack(systems.take(2))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                FitText(name, MaterialTheme.typography.titleMedium, minScale = 0.65f)
                FitText(line, MaterialTheme.typography.bodyMedium, color = lineColor, minScale = 0.6f)
                if (more != null) FitText(more, MaterialTheme.typography.bodyMedium, color = lineColor, minScale = 0.6f)
                if (fill != null) Canvas(Modifier.padding(top = 4.dp).fillMaxWidth().height(4.dp)) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(Palette.Text.copy(alpha = 0.16f), cornerRadius = r)
                    val w = size.width * fill()
                    if (w > 0) drawRoundRect(Palette.Mint, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), Size(w, size.height), r)
                }
            }
            if (tick != null) { Spacer(Modifier.width(10.dp)); Tick(tick) }
        }
    }
}

/** The list to say yes to: what comes, which version, how big, and from where. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.OfferStep(v: EmulatorView, title: @Composable (String, String) -> Unit, page: Boolean, back: () -> Unit) {
    val ctx = LocalContext.current
    val items = EmulatorGets.offer
    if (items == null) {
        title(Tx.s(R.string.getemu_list), Tx.s(R.string.getemu_looking))
        val target = rememberFocusTarget("emulators:look", listOf("back"))
        Row(Modifier.padding(top = 10.dp).focusRow()) { PillButton(Tx.s(R.string.common_back), Palette.Lavender, Modifier.takesFocus("emulators:look", "back", target == "back"), onClick = back) }
        return
    }
    val route = "emulators:offer"
    // Each list opens on its yes, whatever was pressed on the one before.
    remember { FocusMemory.forget(route) }
    var without by remember(items.size) { mutableStateOf(emptySet<String>()) }
    val wanted = items.filter { it.app.id !in without }
    val files = wanted.filter { it.via == GetVia.Tandem }
    val bytes = files.sumOf { it.file?.size ?: 0 }
    // Follows the network while the list is up.
    var now by remember(items) { mutableStateOf(EmulatorGets.holdNow(ctx)) }
    DisposableEffect(items) {
        val stop = EmulatorGets.onNetwork(ctx) { now = EmulatorGets.holdNow(ctx) }
        onDispose(stop)
    }
    val hold = now.takeIf { files.isNotEmpty() }
    val missing = remember(wanted) { EmulatorGets.missing(ctx, wanted) }
    val may = wanted.isNotEmpty() && missing == 0L && hold != GetHold.Private && hold != GetHold.Offline
    val target = rememberFocusTarget(route, listOfNotNull("yes".takeIf { may }, "mobile".takeIf { may && hold == GetHold.Wifi }, "back") + items.map { it.app.id })
    title(Tx.s(R.string.getemu_list), if (may && hold == GetHold.Wifi) listOf(Tx.s(R.string.getemu_mobile), iso(Tx.size(bytes))).joinParts() else Tx.s(R.string.getemu_list_detail))
    CardRows(items, page) { i, m ->
        val on = i.app.id !in without
        val file = i.file?.takeIf { i.via == GetVia.Tandem }?.let { f -> listOfNotNull(f.version.takeIf { it.isNotEmpty() }?.let(::iso), f.size.takeIf { it > 0 }?.let { iso(Tx.size(it)) }).joinParts() }
        AppCard(i.app.name, i.systems.mapNotNull { v.platforms[it] }, file ?: from(i), Palette.Muted, on, m.takesFocus(route, i.app.id, target == i.app.id), tick = on, more = from(i).takeIf { file != null }) {
            Sounds.toggle(!on); without = if (on) without + i.app.id else without - i.app.id
        }
    }
    Spacer(Modifier.height(if (oneNarrow) 8.dp else 12.dp))
    // On a second line where they would be cut (French, large text): the cards give way.
    FlowRow(Modifier.focusRow(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fun go(anyway: Boolean) { Sounds.confirm(); EmulatorSetup.asking = null; EmulatorSetup.just = null; EmulatorSetup.direct = false; EmulatorGets.start(ctx, anyway, without); Nav.focusTick++ }
        if (may) PillButton(
            if (files.isEmpty()) Tx.s(R.string.getemu_go) else if (hold == GetHold.Wifi) Tx.s(R.string.getemu_wait_wifi) else Tx.s(R.string.getemu_download, iso(Tx.size(bytes))),
            Palette.Mint, Modifier.takesFocus(route, "yes", target == "yes"), filled = true,
        ) { go(false) }
        if (may && hold == GetHold.Wifi) PillButton(Tx.s(R.string.getemu_mobile_yes), Palette.Butter, Modifier.takesFocus(route, "mobile", target == "mobile")) { go(true) }
        PillButton(Tx.s(R.string.common_back), Palette.Lavender, Modifier.takesFocus(route, "back", target == "back"), onClick = back)
        if (EmulatorGets.hasObtainium() && items.any { it.via == GetVia.Tandem || it.via == GetVia.Obtainium }) {
            val by = items.any { it.via == GetVia.Obtainium }
            PillButton(Tx.s(if (by) R.string.getemu_use_here else R.string.getemu_use_obtainium), Palette.Sky, Modifier.takesFocus(route, "obtainium", target == "obtainium")) { EmulatorGets.byObtainium(!by) }
        }
        val note = when {
            missing > 0 -> Tx.s(R.string.getemu_room, iso(Tx.size(missing)))
            hold == GetHold.Private -> Tx.s(R.string.getemu_private)
            hold == GetHold.Offline -> Tx.s(R.string.getemu_offline)
            else -> null
        }
        if (note != null) ShrinkText(note, MaterialTheme.typography.labelLarge, Modifier.weight(1f).align(Alignment.CenterVertically), color = Palette.Butter, maxLines = 2)
    }
}

private fun trouble(t: GetTrouble?): String = Tx.s(when (t) {
    GetTrouble.Away, null -> R.string.getemu_no_away
    GetTrouble.Gone -> R.string.getemu_no_gone
    GetTrouble.Room -> R.string.getemu_no_room
    GetTrouble.Damaged -> R.string.getemu_no_damaged
    GetTrouble.Key -> R.string.getemu_no_key
    GetTrouble.Other -> R.string.getemu_no_other
    GetTrouble.Android -> R.string.getemu_no_android
    GetTrouble.Declined -> R.string.getemu_no_declined
    GetTrouble.Refused -> R.string.getemu_no_refused
})

/** The names of the cores RetroArch needs for [systems]: it downloads them itself, from its own menu. */
private fun cores(systems: List<Platform>, pkg: String): List<String> =
    systems.mapNotNull { p -> p.allPlayers.firstOrNull { it.packageName == pkg && RetroArchCores.core(it) != null }?.let(RetroArchCores::coreName) }.distinct()

/** The emulators on their way, each on its own card, and the one thing to do now. */
@Composable
internal fun ColumnScope.GettingStep(v: EmulatorView, title: @Composable (String, String) -> Unit, page: Boolean, next: () -> Unit) {
    val ctx = LocalContext.current
    val route = "emulators:get"
    val jobs = EmulatorGets.jobs
    val others = EmulatorGets.others
    val owner = LocalLifecycleOwner.current
    // Android's questions come up only over this page, one after another.
    DisposableEffect(Unit) { EmulatorGets.watched = true; onDispose { EmulatorGets.watched = false; if (EmulatorGets.over) EmulatorGets.clear() } }
    remember { FocusMemory.forget(route) }
    val stages = jobs.map { it.stage }
    LaunchedEffect(stages, EmulatorGets.needsAllow, owner) {
        owner.lifecycle.currentStateFlow.collect { if (it == androidx.lifecycle.Lifecycle.State.RESUMED && !EmulatorGets.needsAllow) EmulatorGets.installNext(ctx) }
    }
    val waiting = others.filter { it.app.id !in EmulatorGets.landed }
    val open = jobs.any { it.open }
    val held = EmulatorGets.held.takeIf { open }
    val over = EmulatorGets.over
    val first = when {
        EmulatorGets.needsAllow -> "allow"
        held == GetHold.Wifi -> "mobile"
        jobs.any { it.stage == GetStage.Paused } && !open -> "resume"
        jobs.none { it.stage != GetStage.Done && it.stage != GetStage.Failed } && waiting.isNotEmpty() -> "place"
        open -> "pause"
        else -> null
    }
    val again = jobs.filter { it.trouble?.again == true }.map { it.id }
    // What there is to do now is under the thumb, as soon as there is something.
    LaunchedEffect(first, over, again.isEmpty()) {
        getFocus(first, over, again, FocusMemory.get(route))?.let { FocusMemory.remember(route, it); Nav.focusTick++ }
    }
    val target = rememberFocusTarget(route, listOfNotNull(first?.takeIf { it != "pause" }, "next") + jobs.map { it.id } + others.map { it.app.id })
    val some = jobs.any { it.stage == GetStage.Failed }
    title(Tx.s(if (over && some) R.string.getemu_over_some else if (over) R.string.getemu_over else R.string.getemu_coming), when {
        EmulatorGets.needsAllow -> Tx.s(R.string.getemu_allow)
        held == GetHold.Wifi -> Tx.s(R.string.getemu_waits_wifi)
        held == GetHold.Offline -> Tx.s(R.string.getemu_waits_net)
        held == GetHold.Private -> Tx.s(R.string.getemu_private)
        over && again.isNotEmpty() -> Tx.s(R.string.getemu_over_some_detail)
        over -> Tx.s(R.string.getemu_files)
        else -> Tx.s(R.string.getemu_coming_detail)
    })
    CardRows<Any>(jobs + others, page) { one, m ->
        if (one is GetJob) JobCard(one, v, m.takesFocus(route, one.id, target == one.id))
        else if (one is GetItem) {
            val here = one.app.id in EmulatorGets.landed
            AppCard(
                one.app.name, one.systems.mapNotNull { v.platforms[it] }, if (here) Tx.s(R.string.getemu_st_done) else from(one), if (here) Palette.Mint else Palette.Muted, true,
                m.takesFocus(route, one.app.id, target == one.app.id), tick = true.takeIf { here },
            ) { if (here) Emulators.openApp(ctx, one.app.pkg) else place(ctx, one) }
        }
    }
    val retro = (jobs.filter { it.stage == GetStage.Done }.map { it.id to it.systems } + others.filter { it.app.id in EmulatorGets.landed }.map { it.app.id to it.systems }).firstOrNull { it.first == EmulatorPicks.RETROARCH }
    val cores = retro?.let { (id, s) -> cores(s.mapNotNull { v.platforms[it] }, v.picks.app(id)!!.pkg) }.orEmpty()
    if (cores.isNotEmpty()) Text(Tx.s(R.string.getemu_cores, Tx.list(cores) { it }), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Butter, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(if (oneNarrow) 8.dp else 12.dp))
    Row(Modifier.focusRow(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun pill(key: String, text: String, color: Color, filled: Boolean = false, act: () -> Unit) = PillButton(text, color, Modifier.takesFocus(route, key, target == key), filled = filled, onClick = act)
        when (first) {
            "allow" -> pill("allow", Tx.s(R.string.getemu_allow_yes), Palette.Mint, true) { EmulatorGets.allow(ctx) }
            "mobile" -> pill("mobile", Tx.s(R.string.getemu_mobile_yes), Palette.Butter) { EmulatorGets.useAnyNetwork(); Nav.focusTick++ }
            "resume" -> pill("resume", Tx.s(R.string.shop_resume), Palette.Mint, true) { EmulatorGets.resume(ctx); Nav.focusTick++ }
            "place" -> waiting.first().let { i -> pill("place", openLabel(i.via), Palette.Mint, true) { place(ctx, i) } }
        }
        pill("next", Tx.s(if (page) R.string.common_back else R.string.look_welcome_next), if (first == null || first == "pause") Palette.Mint else Palette.Lavender, first == null) { next() }
        if (first == "pause") pill("pause", Tx.s(R.string.shop_pause), Palette.Butter) { EmulatorGets.pause(); Nav.focusTick++ }
    }
}

/**
 * Where the highlight goes when the thing to do is [first] now, or the list is [over] with some that can be tried
 * [again]; null: it stays [at] its place. Android's permission comes before everything; the rest only takes it from the
 * buttons, never from a card somebody went to, unless that card has nothing more to give.
 */
internal fun getFocus(first: String?, over: Boolean, again: List<String>, at: String?): String? {
    val button = at == null || at in setOf("allow", "mobile", "resume", "place", "next", "pause")
    return when {
        first == "allow" -> first
        over -> if (at in again) null else again.firstOrNull() ?: "next"
        first != null && first != "pause" && button -> first
        else -> null
    }
}

private fun place(ctx: Context, i: GetItem) { if (!EmulatorGets.openPlace(ctx, i)) Toasts.show(Tx.s(R.string.library_system_no_store, i.app.name)) }

@Composable
private fun JobCard(j: GetJob, v: EmulatorView, modifier: Modifier) {
    val ctx = LocalContext.current
    val app: EmulatorApp = v.picks.app(j.id) ?: return
    val held = EmulatorGets.held != null && j.open
    val color = when (j.stage) { GetStage.Failed -> Palette.Peach; GetStage.Done, GetStage.Ready, GetStage.Asking -> Palette.Mint; GetStage.Paused -> Palette.Butter; else -> Palette.Muted }
    val line = when (j.stage) {
        GetStage.Waiting -> Tx.s(R.string.getemu_st_waiting)
        GetStage.Loading -> if (j.file.size > 0) Tx.s(R.string.shop_of, iso(Tx.size(EmulatorGets.gotOf(j))), iso(Tx.size(j.file.size))) else Tx.size(EmulatorGets.gotOf(j))
        GetStage.Paused -> Tx.s(R.string.getemu_st_paused)
        GetStage.Checking -> Tx.s(R.string.getemu_st_checking)
        GetStage.Ready -> Tx.s(R.string.getemu_st_ready)
        GetStage.Asking -> Tx.s(R.string.getemu_st_asking)
        GetStage.Done -> Tx.s(R.string.getemu_st_done)
        GetStage.Failed -> trouble(j.trouble)
    }
    val bar = (j.stage == GetStage.Loading || j.stage == GetStage.Paused || held)
    AppCard(app.name, j.systems.mapNotNull { v.platforms[it] }, line, color, j.stage != GetStage.Failed, modifier, fill = if (bar) ({ EmulatorGets.progressOf(j) }) else null, tick = true.takeIf { j.stage == GetStage.Done }) {
        when (j.stage) {
            GetStage.Failed -> EmulatorGets.again(j.id)
            GetStage.Ready, GetStage.Asking -> EmulatorGets.install(ctx, j.id)
            GetStage.Paused -> EmulatorGets.resume(ctx)
            GetStage.Waiting, GetStage.Loading -> EmulatorGets.pause()
            GetStage.Done -> Emulators.openApp(ctx, app.pkg)
            GetStage.Checking -> Unit
        }
    }
}
