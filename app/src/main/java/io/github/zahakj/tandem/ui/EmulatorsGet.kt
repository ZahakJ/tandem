package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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

    fun open() { EmulatorGets.visited(); fresh(); Nav.go(Route.Tool(ID)) }

    /** Nothing of an earlier visit is in the way; what is being got stays. */
    private fun fresh() {
        FocusMemory.forget("welcome:emulators")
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

    /** The emulator [pkg] on Tandem's list, if this handheld can have it. */
    private fun listed(ctx: Context, pkg: String): EmulatorApp? = EmulatorPicks.load(ctx).let { p -> p.apps.firstOrNull { it.pkg == pkg && p.fit(it, handheld(ctx)) != io.github.zahakj.tandem.Fit.No } }

    /** Whether Tandem can get [pkg] itself. */
    fun gets(ctx: Context, pkg: String): Boolean = listed(ctx, pkg) != null

    /** What can be done about an installed emulator that is too old. */
    enum class Newer { /** Tandem brings the newer one. */ Here, /** It came from somewhere else, which updates it. */ There, /** It isn't an emulator that is installed. */ None }

    fun newer(ctx: Context, spec: io.github.zahakj.tandem.LaunchSpec): Newer {
        if (spec.component == io.github.zahakj.tandem.LaunchSpec.ANY_APP || !Emulators.isInstalled(spec.packageName)) return Newer.None
        val app = listed(ctx, spec.packageName) ?: return Newer.There
        return if (EmulatorGets.via(app) == GetVia.Tandem && EmulatorGets.sameMaker(ctx, app)) Newer.Here else Newer.There
    }

    /** [pkg] itself for [system], or a newer one ([update]); false when it isn't on Tandem's list. */
    fun get(ctx: Context, pkg: String, system: String, update: Boolean = false): Boolean {
        val app = listed(ctx, pkg) ?: return false
        fresh()
        from = system
        EmulatorSetup.direct = true
        EmulatorGets.look(ctx, listOf(Pick(app, listOf(system))), update)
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
    Box(Modifier.fillMaxSize().padding(horizontal = if (oneNarrow) 20.dp else 34.dp, vertical = if (oneNarrow) 4.dp else 10.dp), contentAlignment = if (oneNarrow) Alignment.TopStart else Alignment.Center) {
        Column(Modifier.fillMaxWidth()) { EmulatorsStep({ t, d -> StepTitle(t, d) }, page = true, back = back) { EmulatorsUi.leave() } }
    }
}

/** The page's title, with Pip beside it. */
@Composable
private fun StepTitle(title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pip(if (oneNarrow) 46.dp else 56.dp, mood = 1)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(if (oneNarrow) 6.dp else 14.dp))
}

/** A step of the page: on a small handheld's one screen its buttons stand at the foot, and the list has the rest. */
@Composable
internal fun StepColumn(page: Boolean, content: @Composable ColumnScope.() -> Unit) = Column(if (page && oneNarrow) Modifier.fillMaxHeight() else Modifier, content = content)

/** In one piece in right to left. */
internal fun iso(s: String): String = if (io.github.zahakj.tandem.Lang.layoutDirection == LayoutDirection.Rtl) Tx.isolate(s) else s

private fun from(i: GetItem): String = if (i.via == GetVia.Tandem) io.github.zahakj.tandem.EmulatorFiles.site(i.app.from).orEmpty() else Tx.s(R.string.getemu_page)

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
    // Nothing to say yes to: the one asked about is as new as it gets, or there is no file for this handheld.
    if (items.all { it.current }) {
        title(items.firstOrNull()?.app?.name ?: Tx.s(R.string.getemu_list), Tx.s(when {
            items.isEmpty() -> R.string.getemu_none
            items.none { it.unsure } -> R.string.getemu_current
            // Its maker said nothing: then nobody knows whether there is a newer one.
            else -> when (EmulatorGets.holdNow(ctx)) { GetHold.Private -> R.string.getemu_private; GetHold.Offline -> R.string.getemu_offline
                // It did answer, and the file it names is not there.
                else -> if (items.all { it.gone || !it.unsure }) R.string.getemu_no_gone else R.string.getemu_no_away }
        }))
        val target = rememberFocusTarget("emulators:current", listOf("back"))
        Row(Modifier.padding(top = 10.dp).focusRow()) { PillButton(Tx.s(R.string.common_back), Palette.Lavender, Modifier.takesFocus("emulators:current", "back", target == "back"), onClick = back) }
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
    title(Tx.s(if (items.size == 1) R.string.getemu_list_one else R.string.getemu_list), if (may && hold == GetHold.Wifi) listOf(Tx.s(R.string.getemu_mobile), iso(Tx.size(bytes))).joinParts() else Tx.s(R.string.getemu_list_detail))
    RowList(items, fill = page && oneNarrow) { i, m, high ->
        val on = i.app.id !in without
        // Its version only where a newer one was asked for.
        val file = i.file?.takeIf { i.via == GetVia.Tandem }?.let { f -> listOfNotNull(f.version.takeIf { i.update && it.isNotEmpty() }?.let(::iso), f.size.takeIf { it > 0 }?.let { iso(Tx.size(it)) }).joinParts() }?.takeIf { it.isNotEmpty() }
        val ps = i.systems.mapNotNull { v.platforms[it] }
        RowButton(
            Answer(i.app.name, from(i), file, ticked = on, quiet = true, icon = { SystemsIcon(ps, it) }),
            m.takesFocus(route, i.app.id, target == i.app.id), rowColor(ps), wide = true, high = high, narrow = rowNarrow,
        ) {
            Sounds.toggle(!on); without = if (on) without + i.app.id else without - i.app.id
        }
    }
    Spacer(Modifier.height(if (oneNarrow) 8.dp else 12.dp))
    // On a second line where they would be cut (French, large text): the cards give way.
    FlowRow(Modifier.focusRow(), horizontalArrangement = Arrangement.spacedBy(if (oneNarrow) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fun go(anyway: Boolean) { Sounds.confirm(); EmulatorSetup.asking = null; EmulatorSetup.just = null; EmulatorSetup.direct = false; EmulatorGets.start(ctx, anyway, without); Nav.focusTick++ }
        if (may) PillButton(
            if (files.isEmpty()) Tx.s(R.string.getemu_go) else if (hold == GetHold.Wifi) Tx.s(R.string.getemu_wait_wifi) else Tx.s(R.string.getemu_download, iso(Tx.size(bytes))),
            Palette.Mint, Modifier.takesFocus(route, "yes", target == "yes"), filled = true,
        ) { go(false) }
        if (may && hold == GetHold.Wifi) PillButton(Tx.s(R.string.getemu_mobile_yes), Palette.Butter, Modifier.takesFocus(route, "mobile", target == "mobile")) { go(true) }
        PillButton(Tx.s(R.string.common_back), Palette.Lavender, Modifier.takesFocus(route, "back", target == "back"), onClick = back)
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
    GetTrouble.Elsewhere -> R.string.getemu_elsewhere
})

/** The names of the cores RetroArch needs for [systems]: it downloads them itself, from its own menu. */
internal fun cores(systems: List<Platform>, pkg: String): List<String> =
    systems.mapNotNull { p -> p.allPlayers.firstOrNull { it.packageName == pkg && RetroArchCores.core(it) != null }?.let(RetroArchCores::coreName) }.distinct()

/** The same with the systems each is for: "GB, GBA" to "mGBA". */
internal fun coresBySystem(systems: List<Platform>, pkg: String): List<Pair<String, String>> =
    systems.mapNotNull { p -> cores(listOf(p), pkg).firstOrNull()?.let { p.shortName.ifBlank { p.name } to it } }
        .groupBy({ it.second }, { it.first }).map { (core, of) -> Tx.list(of) { it } to core }

/** How to get them in RetroArch, up to their names (CoreList). */
internal val coreSteps: String get() = Tx.s(R.string.getemu_cores, "").trim { it.isWhitespace() || it in '\u2066'..'\u2069' }

/** How much of [all] has come: "0 MB of 51 MB", in one unit from the start. */
private fun soFar(got: Long, all: Long): String = if (got >= 1_000_000 || all < 1_000_000) Tx.size(got) else Tx.size(5_000_000).replace(Regex("\\p{Nd}[\\p{Nd}.,]*"), "0")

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
    val retro = (jobs.filter { it.stage == GetStage.Done }.map { it.id to it.systems } + others.filter { it.app.id in EmulatorGets.landed }.map { it.app.id to it.systems }).firstOrNull { it.first == EmulatorPicks.RETROARCH }
    val cores = retro?.let { (id, s) -> coresBySystem(s.mapNotNull { v.platforms[it] }, v.picks.app(id)!!.pkg) }.orEmpty()
    val first = when {
        EmulatorGets.needsAllow -> "allow"
        held == GetHold.Wifi -> "mobile"
        jobs.any { it.stage == GetStage.Paused } && !open -> "resume"
        jobs.none { it.stage != GetStage.Done && it.stage != GetStage.Failed } && waiting.isNotEmpty() -> "place"
        open -> "pause"
        over && jobs.any { it.trouble?.again == true } -> "again"
        over && cores.isNotEmpty() -> "cores"
        else -> null
    }
    val again = jobs.filter { it.trouble?.again == true }.map { it.id }
    // What there is to do now is under the thumb, as soon as there is something.
    LaunchedEffect(first, over, again.isEmpty()) {
        getFocus(first, over, again, FocusMemory.get(route))?.let { FocusMemory.remember(route, it); Nav.focusTick++ }
    }
    val target = rememberFocusTarget(route, listOfNotNull(first?.takeIf { it != "pause" }, "next") + jobs.map { it.id } + others.map { it.app.id })
    val some = jobs.any { it.stage == GetStage.Failed }
    // What is left to do in RetroArch, instead of the cards of those that are in.
    val steps = first == "cores"
    title(Tx.s(if (over && some) R.string.getemu_over_some else if (steps) R.string.getemu_over_cores else if (over) R.string.getemu_over else R.string.getemu_coming), when {
        EmulatorGets.needsAllow -> Tx.s(R.string.getemu_allow)
        held == GetHold.Wifi -> Tx.s(R.string.getemu_waits_wifi)
        held == GetHold.Offline -> Tx.s(R.string.getemu_waits_net)
        held == GetHold.Private -> Tx.s(R.string.getemu_private)
        over && again.isNotEmpty() -> Tx.s(R.string.getemu_over_some_detail)
        steps -> Tx.s(R.string.getemu_cores_why)
        over -> Tx.s(R.string.getemu_files)
        else -> Tx.s(R.string.getemu_coming_detail)
    })
    // Those that didn't come first, each with what to do.
    val failed = over && some
    val cards = (jobs + others).let { all -> if (steps) jobs.filter { it.stage == GetStage.Failed } else if (failed) all.sortedBy { (it as? GetJob)?.stage != GetStage.Failed } else all }
    if (cards.isNotEmpty()) RowList<Any>(cards, fill = page && oneNarrow && !steps, told = failed) { one, m, high ->
        if (one is GetJob) JobRow(one, v, m.takesFocus(route, one.id, target == one.id), high, told = failed)
        else if (one is GetItem) {
            val here = one.app.id in EmulatorGets.landed
            val ps = one.systems.mapNotNull { v.platforms[it] }
            RowButton(
                Answer(one.app.name, if (here) Tx.s(R.string.getemu_st_done) else from(one), quiet = !here, icon = { SystemsIcon(ps, it) }, end = if (here) ({ Tick(true, 22.dp) }) else null),
                m.takesFocus(route, one.app.id, target == one.app.id), rowColor(ps), wide = true, high = high, narrow = rowNarrow,
            ) { if (here) Emulators.openApp(ctx, one.app.pkg) else place(ctx, one) }
        }
    }
    if (steps) LaunchedEffect(io.github.zahakj.tandem.CoreSteps.state.systems) { io.github.zahakj.tandem.CoreSteps.told(ctx) }
    // As the panel says them (CoreStepsPanel.kt).
    val said = rememberCardWords()
    if (steps) Box(Modifier.weight(1f, fill = cards.isEmpty() && page && oneNarrow)) {
        WholeWords(said, Modifier.padding(top = 8.dp).widthIn(max = 640.dp)) {
            val style = MaterialTheme.typography.bodyLarge
            Text(coreSteps, style = style)
            CoreList(cores, style)
            Text(Tx.s(R.string.getemu_cores_back), style = style)
        }
    }
    Spacer(Modifier.height(if (oneNarrow) 8.dp else 12.dp))
    Row((if (steps) said.keys(true, true) else Modifier).focusRow(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun pill(key: String, text: String, color: Color, filled: Boolean = false, act: () -> Unit) = PillButton(text, color, Modifier.takesFocus(route, key, target == key), filled = filled, onClick = act)
        when (first) {
            "allow" -> pill("allow", Tx.s(R.string.getemu_allow_yes), Palette.Mint, true) { EmulatorGets.allow(ctx) }
            "mobile" -> pill("mobile", Tx.s(R.string.getemu_mobile_yes), Palette.Butter) { EmulatorGets.useAnyNetwork(); Nav.focusTick++ }
            "resume" -> pill("resume", Tx.s(R.string.shop_resume), Palette.Mint, true) { EmulatorGets.resume(ctx); Nav.focusTick++ }
            "place" -> waiting.first().let { i -> pill("place", Tx.s(R.string.getemu_open_page), Palette.Mint, true) { place(ctx, i) } }
            "again" -> pill("again", Tx.s(R.string.shop_try_again), Palette.Mint, true) { EmulatorGets.againAll(); Nav.focusTick++ }
            "cores" -> pill("cores", Tx.s(R.string.play_problem_open_retroarch), Palette.Mint, true) { io.github.zahakj.tandem.CoreSteps.opened(ctx); Emulators.openApp(ctx, v.picks.app(EmulatorPicks.RETROARCH)!!.pkg) }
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
    val button = at == null || at in setOf("allow", "mobile", "resume", "place", "again", "cores", "next", "pause")
    return when {
        first == "allow" -> first
        over -> if (at in again) null else if (again.isNotEmpty()) "again" else if (first == "cores") first else "next"
        first != null && first != "pause" && button -> first
        else -> null
    }
}

private fun rowColor(ps: List<Platform>): Color = ps.firstOrNull()?.let { Palette.forName(it.id) } ?: Palette.Mint

/** How much of a file is here. */
@Composable
private fun Filling(part: () -> Float) = Canvas(Modifier.width(if (oneNarrow) 56.dp else 120.dp).height(5.dp)) {
    val r = CornerRadius(size.height / 2)
    drawRoundRect(Palette.Text.copy(alpha = 0.16f), cornerRadius = r)
    val w = size.width * part()
    if (w > 0) drawRoundRect(Palette.Mint, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), Size(w, size.height), r)
}

private fun place(ctx: Context, i: GetItem) { if (!EmulatorGets.openPlace(ctx, i)) Toasts.show(Tx.s(R.string.getemu_cant_open, i.app.name)) }

@Composable
private fun JobRow(j: GetJob, v: EmulatorView, modifier: Modifier, high: Dp, told: Boolean) {
    val ctx = LocalContext.current
    val app: EmulatorApp = v.picks.app(j.id) ?: return
    val line = when (j.stage) {
        GetStage.Waiting -> Tx.s(R.string.getemu_st_waiting)
        GetStage.Loading -> if (j.file.size > 0) Tx.s(R.string.shop_of, iso(soFar(EmulatorGets.gotOf(j), j.file.size)), iso(Tx.size(j.file.size))) else Tx.size(EmulatorGets.gotOf(j))
        GetStage.Paused -> Tx.s(R.string.getemu_st_paused)
        GetStage.Checking -> Tx.s(R.string.getemu_st_checking)
        GetStage.Ready -> Tx.s(R.string.getemu_st_ready)
        GetStage.Asking -> Tx.s(R.string.getemu_st_asking)
        GetStage.Done -> Tx.s(R.string.getemu_st_done)
        // While others still come only what is the matter, in the row's one line; what to do about it once they are all through.
        GetStage.Failed -> trouble(j.trouble).let { t -> if (told) t else t.split('.', '。').first() }
    }
    val ps = j.systems.mapNotNull { v.platforms[it] }
    val bad = j.stage == GetStage.Failed
    val end: (@Composable () -> Unit)? = when (j.stage) {
        GetStage.Done -> ({ Tick(true, 22.dp) })
        GetStage.Loading, GetStage.Paused -> ({ Filling { EmulatorGets.progressOf(j) } })
        else -> null
    }
    RowButton(
        Answer(app.name, line.takeIf { !told || !bad }, detail = line.takeIf { told && bad }, open = told, quiet = j.stage != GetStage.Done, icon = { SystemsIcon(ps, it) }, end = end),
        modifier, rowColor(ps), wide = true, high = high, narrow = rowNarrow,
    ) {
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
