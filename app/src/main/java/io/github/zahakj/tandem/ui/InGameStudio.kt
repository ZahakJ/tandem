package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.ui.text.style.TextAlign
import io.github.zahakj.tandem.bottom.BottomGrid
import io.github.zahakj.tandem.bottom.OwnFace
import io.github.zahakj.tandem.bottom.OwnKinds
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnSticker
import io.github.zahakj.tandem.bottom.Offer
import io.github.zahakj.tandem.bottom.PageEdit
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.LookDials
import io.github.zahakj.tandem.bottom.LookRef
import androidx.compose.ui.graphics.toArgb
import io.github.zahakj.tandem.bottom.BuiltInLooks
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomLimits
import io.github.zahakj.tandem.bottom.Motion
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.OwnMove
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Original
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Squares
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.MonitorDevice
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.monitor.Power
import io.github.zahakj.tandem.monitor.ReadoutHold
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.Verdicts
import io.github.zahakj.tandem.monitor.ZoneKind

/*
 * In game: what the bottom screen shows while a game plays, chosen and made here (bottom/Bottom.kt for what a setup
 * is, ui/BottomSquares.kt for how it is drawn). The top screen holds the picker and the editor; the bottom screen
 * shows the setup under the highlight at its real size, drawn from the setup's own data with the last game played and
 * steady numbers, and takes a finger while a page is arranged.
 *
 * All of it is a draft: the highlight only shows a setup, A uses it, and nothing reaches a file until X saves. B
 * leaves; it asks only when what is used differs from what is saved. Copying, renaming and deleting one of the
 * player's stored setups are about the files themselves and happen at once (deleting with Undo).
 */
object InGameStudio {
    const val ROUTE = "ingame"

    /** The route is up: the bottom screen shows [shown]. */
    var open by mutableStateOf(false)
        internal set
    /** What is saved, and what is used now (the draft). */
    var saved by mutableStateOf<Setup>(BuiltIn.classic)
        private set
    var worn by mutableStateOf<Setup>(BuiltIn.classic)
        private set
    /** The setup under the highlight: what both drawings show. */
    var shown by mutableStateOf<Setup>(BuiltIn.classic)
        internal set
    var tab by mutableIntStateOf(0)
        internal set
    /** The page being arranged, among the setup's faces. */
    var pageAt by mutableIntStateOf(0)
        internal set
    /** The Y menu that is open: "setup", "piece", "page" or (a piece in hand) "more". */
    var menu by mutableStateOf<String?>(null)
        internal set

    /** My things: the kind in sight ("all", "setups", "looks"), and the look its menu is about. */
    var shelf by mutableStateOf("all")
        internal set
    /** My things shows nothing: there is nothing to use, change or save. */
    var bareShelf by mutableStateOf(false)
        internal set
    internal var lookAt: String? = null
    /** The game the drawings are about: what "this game" and "this system" mean here. */
    internal var game: CompanionInfo? = null

    val changed: Boolean get() = worn != saved || BottomStore.drafts.isNotEmpty() || BottomStore.moveDrafts.isNotEmpty()

    // ---- mix: four parts, each from where the player likes ----

    /** The four slots (pieces, look, background, motion) as places in their lists of sources; null: no mix is open. */
    internal var mix by mutableStateOf<IntArray?>(null)
        private set
    internal var mixSetups: List<Setup> = emptyList()
        private set
    private var mixLooks: List<Pair<String, LookRef>> = emptyList()
    private var mixGrounds: List<Pair<String, Background>> = emptyList()
    private var mixId = ""
    private var mixFrom: String? = null
    private var mixStart = IntArray(4)
    private var mixMotions: List<Pair<String, Motion>> = emptyList()

    /** Whether a slot of the mix holds something else than it opened with. */
    internal val mixChanged: Boolean get() = mix?.let { !it.contentEquals(mixStart) } == true

    /** Opens the mix with all four parts of [s]. Pieces and motion come from setups; a look also from any theme; a background also from Tandem's finished looks. */
    internal fun openMix(s: Setup) {
        mixSetups = listed()
        val i = mixSetups.indexOfFirst { it.id == s.id }.coerceAtLeast(0)
        mixLooks = mixSetups.map { name(it) to Whole.of(it).look } + BuiltInThemes.list.map { it.name to LookRef("tandem/" + it.id) } +
            BuiltInLooks.list.map { lookName(it.theme.id) to LookRef(it.theme.id) } + BottomStore.themes().map { (it.name ?: Tx.s(R.string.bottom_look_mine)) to LookRef(it.id) }
        mixGrounds = mixSetups.map { name(it) to Whole.of(it).background } + BuiltInLooks.list.map { lookName(it.theme.id) to it.background }
        mixId = "my" + BottomIds.newPieceId()
        mixFrom = FocusMemory.get(ROUTE)
        // Motion: today's, Tandem's six each on its moment, and what any setup has that is neither.
        val all = Motion(moves = Moves.madeFor.entries.filter { it.key != Moves.SHUTTER }.associate { it.value to it.key })
        mixMotions = (listOf(Tx.s(R.string.bottom_move_classic) to Motion(), Tx.s(R.string.bottom_mix_all_moves) to all) + mixSetups.map { name(it) to Whole.of(it).motion }).distinctBy { it.second }
        val moves = mixMotions.indexOfFirst { it.second == Whole.of(mixSetups[i]).motion }.coerceAtLeast(0)
        mixStart = intArrayOf(i, i, i, moves)
        mix = mixStart.clone()
        shown = mixed()
        FocusMemory.remember(ROUTE, "mix:0"); Nav.focusTick++
    }

    /** The setup the four slots make. Today's companion goes on the grid when it takes another look or background, which only show there. */
    internal fun mixed(): Setup {
        val m = mix ?: return worn
        val from = Whole.of(mixSetups[m[0]])
        val look = mixLooks[m[1]].second
        val ground = mixGrounds[m[2]].second
        val plain = look == from.look && ground == from.background
        return Setup(id = mixId, pages = if (plain) from.pages else from.pages.map { if (it.classic) Squares.of(it) else it }, look = look, background = ground, motion = mixMotions[m[3]].second)
    }

    internal fun mixName(slot: Int): String {
        val m = mix ?: return ""
        return when (slot) { 0 -> name(mixSetups[m[0]]); 1 -> mixLooks[m[1]].first; 2 -> mixGrounds[m[2]].first; else -> mixMotions[m[3]].first }
    }

    internal fun mixStep(slot: Int, by: Int) {
        val m = mix ?: return
        val n = when (slot) { 0 -> mixSetups.size; 1 -> mixLooks.size; 2 -> mixGrounds.size; else -> mixMotions.size }
        mix = m.clone().also { it[slot] = (it[slot] + by + n) % n }
        shown = mixed()
    }

    /** Leaves the mix; nothing of it stays. */
    internal fun closeMix() {
        mix = null; shown = worn
        mixFrom?.let { FocusMemory.remember(ROUTE, it) }; Nav.focusTick++
    }

    /** The mix becomes a setup of the player's own, used and written; false when it couldn't be written (the mix stays open). */
    internal fun keepMix(): Boolean {
        val made = mixed()
        val was = worn
        worn = made
        if (!save()) { worn = was; return false }
        mix = null; shown = worn; pageAt = 0
        FocusMemory.remember(ROUTE, "setup:" + worn.id); Nav.focusTick++
        return true
    }

    // ---- used for: every game, one system, one game ----

    /** What a scope is called: the system's or the game's own name. */
    internal fun scopeName(scope: String): String {
        val id = scope.substringAfter('/')
        return if (scope.startsWith("system/")) Libraries.all.orEmpty().firstOrNull { it.platform.id == id }?.platform?.name ?: id
        else Libraries.byKey(id)?.takeIf { io.github.zahakj.tandem.Privacy.canShow(it) }?.title ?: Tx.s(R.string.bottom_scope_a_game)
    }

    /** "For SNES · Coral Quest" when [s] is used for a system or a game of its own; else null. */
    fun usedFor(s: Setup): String? = BottomStore.scopes().filterValues { it == s.id }.keys.sorted().map(::scopeName).takeIf { it.isNotEmpty() }?.let { Tx.s(R.string.bottom_scope_note, it.take(3).joinParts()) }

    /** Uses [s] for [scope] alone, written at once (a draft is kept first); the toast's Undo puts back what was there. */
    internal fun useFor(s: Setup, scope: String) {
        val it0 = if (s.id == worn.id) worn else s
        if (!tandems(it0) && !BottomStore.keep(it0)) { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)); return }
        val before = BottomStore.scopes()[scope]
        if (!BottomStore.scope(scope, it0.id)) { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)); return }
        Sounds.confirm()
        Toasts.show(Tx.s(R.string.bottom_scope_set, name(it0), scopeName(scope)), action = Toasts.Action(Tx.s(R.string.bottom_ingame_undo)) { BottomStore.scope(scope, before) })
    }

    /** [scope] goes back to what every game uses. */
    internal fun clearScope(scope: String) {
        val before = BottomStore.scopes()[scope] ?: return
        if (!BottomStore.scope(scope, null)) { Sounds.error(); return }
        Toasts.show(Tx.s(R.string.bottom_scope_cleared, scopeName(scope)), action = Toasts.Action(Tx.s(R.string.bottom_ingame_undo)) { BottomStore.scope(scope, before) })
    }

    // ---- looks of one's own on the shelf ----

    internal fun copyLook(id: String) {
        val t = BottomStore.theme(id) ?: return
        if (!BottomStore.keep(t.copy(id = "my" + BottomIds.newPieceId(), name = Tx.s(R.string.bottom_ingame_copy_of, t.name ?: Tx.s(R.string.bottom_look_mine)).take(40)))) Toasts.show(Tx.s(R.string.bottom_ingame_not_saved))
    }

    internal fun renameLook(id: String, to: String) {
        val t = BottomStore.theme(id) ?: return
        BottomStore.keep(t.copy(name = to.trim().take(40).ifEmpty { return }))
    }

    /** The tab to open on next: My things, after getting something from there. */
    internal var backAt = 0

    internal fun start() { BottomStore.drafts.clear(); BottomStore.moveDrafts.clear(); moveMaking = null; moveAt = null; moment = BottomIds.MOMENTS[0]; maker = null; making = null; ticking = null; told.clear(); saved = BottomStore.on(); worn = saved; shown = saved; tab = backAt; backAt = 0; pageAt = 0; held = null; mark = null; menu = null; open = true }

    /** Whether something the player changed would be lost with another setup on. Only trying one after the other changes nothing. */
    internal val edited: Boolean get() = BottomStore.drafts.isNotEmpty() || BottomStore.moveDrafts.isNotEmpty() || !tandems(worn) && BottomStore.all().none { it == worn }

    /** Uses [s]; with changes to another one that are not saved, asks about those first (B: nothing happens). */
    internal fun use(s: Setup, then: () -> Unit = {}) = askFirst(s.id) { wear(s); then() }

    /** [go] at once, or after asking about unsaved changes to a setup other than [to]. */
    internal fun askFirst(to: String, go: () -> Unit) {
        if (to == worn.id || !edited) { go(); return }
        Confirm.ask(
            { Tx.s(R.string.studio_leave_title) }, { Tx.s(R.string.bottom_ingame_leave_detail, name(worn)) }, { Tx.s(R.string.studio_hint_save) },
            alt = { Tx.s(R.string.studio_leave_discard) }, altAction = { drop(); go() },
        ) { if (save()) go() else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) } }
    }

    internal fun wear(s: Setup) { worn = s; shown = s; pageAt = 0; held = null; mark = null }

    /** Writes what is used; false when it couldn't be written (the old file stays). */
    internal fun save(): Boolean {
        if (!changed) return true
        // The pieces made first: a setup never names one that is not written.
        for (p in BottomStore.drafts.values.toList()) if (!BottomStore.keep(p)) return false
        BottomStore.drafts.clear()
        for (m in BottomStore.moveDrafts.values.toList()) if (!BottomStore.keep(m)) return false
        BottomStore.moveDrafts.clear()
        if (worn != saved && !BottomStore.put(worn)) return false
        saved = BottomStore.on(); worn = saved; shown = saved
        // A piece that was made, never named and is on no setup any more goes.
        val used = BottomStore.all().flatMapTo(HashSet()) { s -> Whole.of(s).pages.flatMap { it.pieces }.mapNotNull { OwnMake.idOf(it.kind) } }
        // And one inside a named group is that group's.
        for (p in BottomStore.pieces()) if (p.name != null) OwnMake.group(p).mapNotNullTo(used) { OwnMake.idOf(it.kind) }
        for (p in BottomStore.pieces()) if (p.name == null && p.id !in used) BottomStore.removePiece(p.id)
        // And so does a move.
        val moved = BottomStore.all().flatMapTo(HashSet()) { s -> Moves.owned(Whole.of(s).motion) }
        for (m in BottomStore.moves()) if (m.name == null && m.id !in moved) BottomStore.removeMove(m.id)
        sweep()
        return true
    }

    internal fun drop() { BottomStore.drafts.clear(); BottomStore.moveDrafts.clear(); moveMaking = null; moveAt = null; maker = null; making = null; ticking = null; worn = saved; shown = saved; pageAt = 0; held = null; mark = null; sweep() }

    // ---- motion ----

    /** The moment whose move is being chosen (BottomIds.MOMENTS). */
    internal var moment by mutableStateOf(BottomIds.MOMENTS[0])
    /** The move under the highlight: the bottom screen plays it. Null: the one that is on. */
    internal var moveAt by mutableStateOf<String?>(null)
    /** The move of one's own being changed on the top screen, by its file id. */
    internal var moveMaking by mutableStateOf<String?>(null)
        private set
    private var moveFrom: String? = null

    internal val motion: Motion get() = Whole.of(worn).motion

    /** Puts the move [id] on the moment being chosen. */
    internal fun putMove(id: String) {
        if (motion.moveFor(moment) == id) return
        val mine = own()
        worn = mine.copy(motion = Moves.put(mine.motion ?: Motion(), moment, id)); shown = worn
    }

    internal fun soundInGame(on: Boolean) {
        val mine = own()
        worn = mine.copy(motion = (mine.motion ?: Motion()).copy(soundInGame = on)); shown = worn
    }

    /** A move's name; one of the player's that is gone plays, and reads, as today's. */
    internal fun moveName(id: String): String = when (id) {
        BottomIds.MOVE_CLASSIC -> Tx.s(R.string.bottom_move_classic); Moves.GLIDE -> Tx.s(R.string.bottom_move_glide); Moves.CLAMSHELL -> Tx.s(R.string.bottom_move_clamshell)
        Moves.BLOOM -> Tx.s(R.string.bottom_move_bloom); Moves.DEAL -> Tx.s(R.string.bottom_move_deal); Moves.SHUTTER -> Tx.s(R.string.bottom_move_shutter)
        Moves.LIGHTS_OUT -> Tx.s(R.string.bottom_move_lightsout); Moves.NONE -> Tx.s(R.string.bottom_move_none)
        else -> BottomIds.ownId(id)?.let(BottomStore::move)?.let { it.name ?: Tx.s(R.string.bottom_move_mine) } ?: Tx.s(R.string.bottom_move_classic)
    }

    /** The player's moves: those kept, as they are being changed, and those just made. */
    internal fun ownMoves(): List<OwnMove> = (BottomStore.moves().map { BottomStore.move(it.id) ?: it } + BottomStore.moveDrafts.values).distinctBy { it.id }

    /** Opens the dials on the move [id], or on a new one that starts as the move now on; false when there is no room for one more. */
    internal fun openMoveMaker(id: String?): Boolean {
        val m = id?.let(BottomStore::move) ?: run {
            if (ownMoves().size >= BottomLimits.SHARED_MOVES) return false
            val from = Moves.spec(motion.moveFor(moment)) { BottomStore.move(it) } ?: Moves.builtIn.getValue(Moves.GLIDE)
            Moves.own(OwnMove(id = BottomIds.newPieceId()), from).also { BottomStore.moveDrafts[it.id] = it }
        }
        moveFrom = FocusMemory.get(ROUTE)
        tab = 3; moveMaking = m.id; moveAt = Moves.ownId(m.id)
        if (id == null) putMove(Moves.ownId(m.id))
        FocusMemory.remember(ROUTE, "move:dial:leaves"); Nav.focusTick++
        return true
    }

    internal fun closeMoveMaker() {
        val id = moveMaking ?: return
        moveMaking = null
        FocusMemory.remember(ROUTE, "move:" + Moves.ownId(id)); Nav.focusTick++
    }

    /** Sets one dial of the move being changed. */
    internal fun moveDial(name: String, value: String) {
        val m = moveMaking?.let(BottomStore::move) ?: return
        val s = Moves.of(m)
        BottomStore.moveDrafts[m.id] = Moves.own(m, when (name) {
            "leaves" -> s.copy(leaves = value); "arrives" -> s.copy(arrives = value); "pieces" -> s.copy(pieces = value); "direction" -> s.copy(direction = value)
            "speed" -> s.copy(speed = value); "feel" -> s.copy(feel = value); else -> s.copy(sound = value)
        })
        if (name == "sound") moveSound(Moves.of(BottomStore.moveDrafts.getValue(m.id)))
    }

    internal fun renameMove(id: String, to: String) {
        val m = BottomStore.move(id) ?: return
        BottomStore.moveDrafts[id] = m.copy(name = to.trim().take(40).ifEmpty { return })
    }

    /** Deletes a move of one's own at once; a setup that names it plays today's move there. */
    internal fun deleteMove(id: String) {
        BottomStore.moveDrafts.remove(id)
        BottomStore.removeMove(id)
        if (moveAt == Moves.ownId(id)) moveAt = null
        FocusMemory.remember(ROUTE, "move:" + BottomIds.MOVE_CLASSIC); Nav.focusTick++
    }

    // ---- pieces of one's own ----

    /** The maker on the top screen: null, "kinds" (what to make) or "edit" (the piece [making] being changed). */
    internal var maker by mutableStateOf<String?>(null)
        private set
    /** The placed piece being changed, by its id on the page. */
    internal var making by mutableStateOf<String?>(null)
        private set
    private var makerFrom: String? = null

    internal val madePiece: Piece? get() = making?.let { id -> page.pieces.firstOrNull { it.id == id } }
    internal val madeOwn: OwnPiece? get() = madePiece?.let { OwnMake.idOf(it.kind) }?.let { BottomStore.piece(it) }

    internal fun openMaker() {
        makerFrom = FocusMemory.get(ROUTE)
        if (held != null) letGo()
        maker = "kinds"; making = null
        FocusMemory.remember(ROUTE, "make:0"); Nav.focusTick++
    }

    internal fun closeMaker() {
        maker = null; making = null
        makerFrom?.let { FocusMemory.remember(ROUTE, it) }; Nav.focusTick++
    }

    /** Opens the placed piece [id] to change it: one of the player's own, or a sticker. */
    internal fun changeMade(id: String) {
        val own = page.pieces.firstOrNull { it.id == id }?.let { OwnMake.idOf(it.kind) }
        // A kept piece other setups use: said once, with a copy for here alone as the other way.
        if (own != null && told.add(own) && BottomStore.pieces().any { it.id == own } && BottomStore.all().any { s -> s.id != worn.id && Whole.of(s).pages.any { p -> p.pieces.any { OwnMake.idOf(it.kind) == own } } }) {
            Confirm.ask({ Tx.s(R.string.bottom_make_shared) }, { Tx.s(R.string.bottom_make_shared_detail) }, { Tx.s(R.string.bottom_make_everywhere) }, alt = { Tx.s(R.string.bottom_make_only_here) }, altAction = { copyHere(id); changeMade(id) }) { changeMade(id) }
            return
        }
        makerFrom = FocusMemory.get(ROUTE)
        if (held != null) letGo()
        making = id; mark = id; maker = "edit"
        FocusMemory.remember(ROUTE, "made:0"); Nav.focusTick++
    }

    private val told = HashSet<String>()

    /** The placed piece [id] becomes a copy of its own piece, for this setup alone. */
    internal fun copyHere(id: String) {
        val p = page.pieces.firstOrNull { it.id == id } ?: return
        val own = OwnMake.idOf(p.kind)?.let { BottomStore.piece(it) } ?: return
        val copy = own.copy(id = "p" + BottomIds.newPieceId(), name = null)
        BottomStore.drafts[copy.id] = copy
        put(page.let { now -> now.copy(measure = now.onGrid, pieces = now.pieces.map { if (it.id == id) it.copy(kind = OwnMake.kindId(copy.id)) else it }) })
    }

    /** A kept piece's new name. */
    internal fun renameOwn(id: String, to: String) {
        val p = BottomStore.piece(id) ?: return
        BottomStore.drafts[id] = p.copy(name = to.trim().take(40).ifEmpty { return })
    }

    /** The words of the piece being made, a size smaller or larger; false at the ends or when it has no words. */
    internal fun sizeStep(by: Int): Boolean {
        val own = madeOwn?.takeIf { OwnMake.kind(it) == OwnKinds.WORDS } ?: return false
        val to = (OwnMake.size(own) + by).coerceIn(0, 2)
        if (to == OwnMake.size(own)) return false
        editOwn { o -> OwnMake.words(o, OwnMake.lines(o), to) }
        return true
    }

    // ---- making a group on the page: A ticks pieces, then Make group ----

    /** The pieces ticked for a group, while they are being chosen on the page; null otherwise. */
    internal var ticking by mutableStateOf<Set<String>?>(null)
        private set

    /** Goes to the page to tick pieces; false when it has fewer than two to group. */
    internal fun startTicking(): Boolean {
        val can = page.pieces.filter { it.kind != Kinds.STICKER }
        if (can.size < 2) return false
        maker = null; making = null; held = null; before = null; base = null
        tab = 1; ticking = emptySet(); mark = can[0].id
        FocusMemory.remember(ROUTE, "piece:" + can[0].id); Nav.focusTick++
        return true
    }

    internal fun tick(id: String) {
        val t = ticking ?: return
        if (page.pieces.none { it.id == id && it.kind != Kinds.STICKER }) return
        ticking = if (id in t) t - id else if (t.size < OwnMake.GROUP_PIECES) t + id else t
    }

    internal fun stopTicking() { ticking = null }

    /** The ticked pieces become one group; null (and nothing changed) with fewer than two. */
    internal fun makeGroup(): String? {
        val t = ticking?.takeIf { it.size >= 2 } ?: return null
        val tag = "g" + BottomIds.newPieceId()
        val now = page
        put(now.copy(measure = now.onGrid, pieces = now.pieces.map { if (it.id in t) it.copy(group = tag) else it }))
        ticking = null
        return now.pieces.first { it.id in t }.id
    }

    /** Whether the placed piece [p] can be changed in the maker. */
    internal fun makes(p: Piece): Boolean = p.kind == Kinds.STICKER || OwnMake.idOf(p.kind)?.let { BottomStore.piece(it) }?.let { OwnMake.kind(it) }.let { it != null && it != OwnKinds.GROUP }

    /** A new piece of [what] ("picture", "words", "dial", "bar" or "sticker") on the page, opened to change; false when the page has no room for it. */
    internal fun make(what: String): Boolean {
        val now = page
        val placed: Piece = if (what == "sticker") {
            if (now.pieces.count { it.kind == Kinds.STICKER } >= BottomGrid.MAX_STICKERS) return false
            val at = PageEdit.free(now.pieces, 1, 1) ?: (0 to 0)
            OwnMake.sticker(Piece(BottomIds.newPieceId(), Kinds.STICKER, at.first, at.second), OwnSticker()).also { put(now.copy(measure = now.onGrid, pieces = now.pieces + it)) }
        } else {
            val id = "p" + BottomIds.newPieceId()
            val kind = if (what == "dial" || what == "bar") OwnKinds.FACE else what
            var own = OwnMake.start(kind, id, "")
            if (what == "bar") own = OwnMake.face(own, OwnFace(face = "bar", steps = 8, colour = "sky"))
            val (w, h) = if (what == "dial") 2 to 2 else OwnMake.squares(kind)
            val (next, pid) = PageEdit.add(now, Offer("own:$id", OwnMake.kindId(id), w, h)) ?: return false
            BottomStore.drafts[id] = (OwnMake.tidy(own) ?: return false).copy(name = null)
            put(next)
            next.pieces.first { it.id == pid }
        }
        makerFrom = "piece:" + placed.id
        mark = placed.id; making = placed.id; maker = "edit"
        FocusMemory.remember(ROUTE, "made:0"); Nav.focusTick++
        return true
    }

    /** Changes the own piece being made; it stays a draft until Save. */
    internal fun editOwn(change: (OwnPiece) -> OwnPiece) {
        val own = madeOwn ?: return
        OwnMake.tidy(change(own))?.let { BottomStore.drafts[own.id] = it.copy(name = own.name) }
    }

    internal fun editSticker(change: (OwnSticker) -> OwnSticker) {
        val p = madePiece?.takeIf { it.kind == Kinds.STICKER } ?: return
        put(page.let { now -> now.copy(measure = now.onGrid, pieces = now.pieces.map { if (it.id == p.id) OwnMake.sticker(it, change(OwnMake.sticker(it))) else it }) })
    }

    /** Names the own piece being made: named, it stays in My things to use again. */
    internal fun keepOwnAs(name: String) {
        val own = madeOwn ?: return
        BottomStore.drafts[own.id] = own.copy(name = name.trim().take(40).ifEmpty { null })
    }

    /** The player's named pieces, as offers beside Tandem's. */
    internal fun ownOffers(): List<Offer> = (BottomStore.drafts.values + BottomStore.pieces()).distinctBy { it.id }.filter { it.name != null && OwnMake.kind(it) != null }.map { p ->
        val (w, h) = if (OwnMake.kind(p) == OwnKinds.GROUP) OwnMake.span(OwnMake.group(p)) else OwnMake.squares(OwnMake.kind(p)!!)
        Offer("own:" + p.id, OwnMake.kindId(p.id), w, h)
    }

    /** Puts the player's piece behind [offer] on the page: a group as its pieces, sharing a tag; false when there is no room. */
    internal fun addOwn(offer: Offer): Piece? {
        val own = OwnMake.idOf(offer.kind)?.let { BottomStore.piece(it) } ?: return null
        if (OwnMake.kind(own) != OwnKinds.GROUP) return add(offer)
        val tag = "g" + BottomIds.newPieceId()
        val next = OwnMake.place(page, OwnMake.group(own), tag) { BottomIds.newPieceId() } ?: return null
        put(next)
        return next.pieces.first { it.group == tag }.also { mark = it.id }
    }

    /** The piece [id] joins the page's group in the making, or leaves the group it is in. */
    internal fun group(id: String) {
        val now = page
        val p = now.pieces.firstOrNull { it.id == id } ?: return
        val tag = if (p.group != null) null else now.pieces.firstNotNullOfOrNull { it.group } ?: ("g" + BottomIds.newPieceId())
        put(now.copy(measure = now.onGrid, pieces = now.pieces.map { if (it.id == id) it.copy(group = tag) else it }))
    }

    /** Keeps the group the piece [id] is in under [name], to place again as one. */
    internal fun keepGroup(id: String, name: String): Boolean {
        val tag = page.pieces.firstOrNull { it.id == id }?.group ?: return false
        val all = page.pieces.filter { it.group == tag }
        val made = OwnMake.group(OwnPiece(id = "p" + BottomIds.newPieceId(), name = name.trim().take(40).ifEmpty { return false }), all)
        BottomStore.drafts[made.id] = made
        return true
    }

    /** Takes the player's piece [id] off the shelf; pages that hold it keep its place, empty. */
    internal fun deleteOwn(id: String) { BottomStore.drafts.remove(id); BottomStore.removePiece(id) }

    internal fun ownName(p: OwnPiece): String = ownTitle(p)

    /** Pictures brought in while arranging, by id: Tandem's own copies, taken away again when nothing kept uses them. */
    private val brought = HashSet<String>()
    private var files: java.io.File? = null

    /** Every picture a setup refers to: behind its page, or in a Picture piece. */
    internal fun pictures(s: Setup): Set<String> = Whole.of(s).let { w ->
        (listOfNotNull(w.background.picture) + w.pages.flatMap { p -> p.pieces.mapNotNull { it.dial("of") ?: OwnMake.idOf(it.kind)?.let { id -> BottomStore.piece(id) }?.let { own -> OwnMake.picture(own)?.first } } }).toSet()
    }

    private fun sweep() {
        val dir = files ?: return
        if (brought.isEmpty()) return
        val used = (BottomStore.all() + saved + worn).flatMapTo(HashSet()) { pictures(it) }
        used += io.github.zahakj.tandem.bottom.BottomShare.pictures(null, BottomStore.pieces() + BottomStore.drafts.values)
        BottomStore.themes().mapNotNullTo(used) { it.background?.picture }
        val keep = brought.toSet()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { BottomPictures.sweep(dir, keep, used) } }
        brought.retainAll(used)
    }

    /** Whether [s] is one of the player's own, in a file. */
    private fun stored(s: Setup) = BuiltIn.setup(s.id) == null && BottomStore.all().any { it.id == s.id }

    fun tandems(s: Setup) = BuiltIn.setup(s.id) != null

    /** Every setup as the picker lists it: Tandem's, the player's, and the draft in place of its stored self. */
    fun listed(): List<Setup> {
        val all = BottomStore.all().map { if (it.id == worn.id) worn else it }
        return if (all.any { it.id == worn.id }) all else all + worn
    }

    // ---- own setups: copy, rename, delete ----

    /** A copy of [s] among the player's own, written at once; null when it couldn't be. */
    internal fun copy(s: Setup): Setup? {
        val w = Whole.of(s)
        val c = Setup(id = "my" + BottomIds.newPieceId(), name = Tx.s(R.string.bottom_ingame_copy_of, name(s)).take(40), pages = w.pages, look = w.look, background = w.background, motion = w.motion)
        return c.takeIf { BottomStore.keep(it) }
    }

    internal fun rename(s: Setup, to: String) {
        val n = to.trim().take(40).ifEmpty { return }
        // The draft keeps its other changes for X; a stored one that is not in use is written now.
        if (s.id == worn.id) { worn = worn.copy(name = n); shown = worn }
        else if (stored(s)) { BottomStore.keep(s.copy(name = n)); if (shown.id == s.id) shown = s.copy(name = n) }
    }

    /** Takes [s] away. A stored one can come back: the toast's Undo writes it again, and puts it on if it was. */
    internal fun delete(s: Setup) {
        if (tandems(s)) return
        val label = name(s)
        if (!stored(s)) { drop(); return }
        val wasOn = saved.id == s.id
        val kept = BottomStore.all().firstOrNull { it.id == s.id } ?: s
        if (!BottomStore.remove(s.id)) { Sounds.error(); return }
        if (wasOn) saved = BottomStore.on()
        if (worn.id == s.id) { worn = saved; pageAt = 0; held = null; mark = null }
        shown = worn
        Toasts.show(Tx.s(R.string.bottom_ingame_deleted, label), action = Toasts.Action(Tx.s(R.string.bottom_ingame_undo)) {
            if (BottomStore.keep(kept) && wasOn && BottomStore.choose(kept.id)) { saved = BottomStore.on(); worn = saved; shown = saved }
        })
    }

    // ---- the editor: one page of what is used ----

    /** The piece in hand, and the piece under the highlight. */
    var held by mutableStateOf<String?>(null)
        private set
    var mark by mutableStateOf<String?>(null)
        internal set
    /** The page when the piece was picked up (without it, if it was only just added): where B puts things back to. */
    private var before: Page? = null
    /** The page the piece in hand is placed on: as picked up, in the piece's style of now. */
    private var base: Page? = null
    private var heldW = 1
    private var heldH = 1

    /** The faces of what is used. */
    val pages: List<Page> get() = Whole.of(worn).faces

    /** The page being arranged: today's built-in one on the squares it would take. */
    val page: Page get() = pages.let { it[pageAt.coerceIn(0, it.size - 1)] }.let { if (it.classic) Squares.of(it) else it }

    /** What is used as one of the player's own: one of Tandem's becomes a copy. */
    private fun own(): Setup {
        val w = Whole.of(worn)
        return Setup(id = if (tandems(worn)) "my" + BottomIds.newPieceId() else worn.id, name = if (tandems(worn)) null else worn.name, pages = w.pages, look = w.look, background = w.background, motion = w.motion)
    }

    /**
     * Puts [next] in place of the page being arranged. The first change to today's companion puts its pieces on the
     * grid: said once, with Undo.
     */
    private fun put(next: Page) {
        val was = worn
        val at = pages.let { it[pageAt.coerceIn(0, it.size - 1)] }
        val mine = own()
        worn = mine.copy(pages = mine.pages!!.map { if (it.id == at.id) next else it })
        shown = worn
        if (at.classic) Toasts.show(Tx.s(R.string.bottom_ingame_on_grid, name(was)), action = Toasts.Action(Tx.s(R.string.bottom_ingame_undo)) {
            worn = was; shown = was; held = null; mark = null; before = null; base = null
        })
    }

    /** A adds [offer] in the first free place and takes it in hand; null when the page has no room. */
    internal fun add(offer: Offer): Piece? {
        val was = page
        val (next, id) = PageEdit.add(was, offer) ?: return null
        put(next)
        before = was; base = next; held = id; mark = id
        return next.pieces.last().also { heldW = it.w; heldH = it.h }
    }

    internal fun pickUp(id: String) {
        val p = page.pieces.firstOrNull { it.id == id } ?: return
        before = page; base = page; held = id; mark = id; heldW = p.w; heldH = p.h
    }

    /** The piece in hand goes to [x], [y] (its top corner at the start of the line); false when the others find no room. */
    internal fun moveTo(x: Int, y: Int): Boolean {
        val id = held ?: return false
        val from = base ?: return false
        val p = from.pieces.firstOrNull { it.id == id } ?: return false
        // One of a group: the whole group goes, or none of it.
        if (p.group != null) {
            val now = page.pieces.firstOrNull { it.id == id } ?: return false
            put(OwnMake.moveGroup(page, id, x - now.x, y - now.y) ?: return false)
            return true
        }
        val next = PageEdit.place(from, id, x, y, heldW, heldH) ?: return false
        put(next)
        return true
    }

    /** The piece in hand, [dw] squares wider and [dh] taller; false at the grid's ends or when the others find no room. */
    internal fun resize(dw: Int, dh: Int): Boolean {
        val id = held ?: return false
        val now = page.pieces.firstOrNull { it.id == id } ?: return false
        val w = heldW + dw
        val h = heldH + dh
        if (w !in 1..BottomGrid.COLUMNS || h !in 1..BottomGrid.ROWS) return false
        val next = PageEdit.place(base ?: return false, id, now.x, now.y, w, h) ?: return false
        heldW = w; heldH = h
        put(next)
        return true
    }

    /** The piece [id] in its next style ([to] null) or in [to]. */
    internal fun restyle(id: String, to: String? = null) {
        fun change(p: Page) = if (to == null) PageEdit.restyle(p, id) else p.copy(measure = p.onGrid, pieces = p.pieces.map { if (it.id == id) it.copy(style = to) else it })
        if (held == id) base = base?.let(::change)
        put(change(page))
    }

    internal fun remove(id: String) {
        put(PageEdit.remove(if (held == id) base ?: page else page, id))
        held = null; mark = null; before = null; base = null
    }

    internal fun letGo() { held = null; before = null; base = null }

    internal fun putBack() {
        before?.let(::put)
        held = null; before = null; base = null
    }

    /** The D-pad while a piece is in hand: a square at a time. True: the key is taken. */
    fun onKey(code: Int, down: Boolean): Boolean {
        if (!open || menu != null || Nav.overlayOpen) return false
        val rtl = io.github.zahakj.tandem.Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        // In the mix the four slots sit side by side: up and down change the one under the highlight.
        if (mix != null) {
            val by = when (code) { android.view.KeyEvent.KEYCODE_DPAD_UP -> -1; android.view.KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> return false }
            val slot = FocusMemory.get(ROUTE)?.removePrefix("mix:")?.toIntOrNull() ?: return false
            if (down) { mixStep(slot, by); Sounds.move() }
            return true
        }
        if (tab != 1 || held == null) return false
        val (dx, dy) = when (code) {
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> (if (rtl) 1 else -1) to 0
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> (if (rtl) -1 else 1) to 0
            android.view.KeyEvent.KEYCODE_DPAD_UP -> 0 to -1
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
            else -> return false
        }
        if (down) {
            val p = page.pieces.firstOrNull { it.id == held } ?: return true
            val nx = (p.x + dx).coerceIn(0, BottomGrid.COLUMNS - p.w)
            val ny = (p.y + dy).coerceIn(0, BottomGrid.ROWS - p.h)
            if ((nx != p.x || ny != p.y) && moveTo(nx, ny)) Sounds.move() else Sounds.error()
        }
        return true
    }

    // ---- a finger on the bottom screen ----

    private var grabX = 0
    private var grabY = 0
    private var dragging = false

    internal val touch = PieceTouch(
        tap = { x, y ->
            val p = PageEdit.at(page, x, y)
            when {
                held != null && p?.id == held -> letGo()
                held == null && p != null && p.id == mark -> pickUp(p.id)
                else -> { if (held != null) letGo(); mark = p?.id; p?.let { FocusMemory.remember(ROUTE, "piece:" + it.id); Nav.focusTick++ } }
            }
        },
        grab = { x, y ->
            PageEdit.at(page, x, y)?.let { p ->
                if (held != p.id) { letGo(); pickUp(p.id) }
                grabX = x - p.x; grabY = y - p.y; dragging = true
                FocusMemory.remember(ROUTE, "piece:" + p.id); Nav.focusTick++
            }
        },
        drag = { x, y -> if (dragging) moveTo(x - grabX, y - grabY) },
        release = { if (dragging) { dragging = false; letGo() } },
    )

    // ---- pages ----

    internal fun addPage(): Boolean {
        val mine = own()
        if (mine.pages!!.size >= BottomGrid.MAX_PAGES) return false
        worn = mine.copy(pages = mine.pages + BottomIds.newPieceId().let { if (page.fits) PageEdit.openStarter(it) else PageEdit.starter(it) })
        shown = worn; pageAt = pages.size - 1; held = null; mark = null
        return true
    }

    /** Lines the page up in one press: no gaps, nothing moved out of its order. False when it was tidy already. */
    internal fun tidy(): Boolean {
        val was = page
        val next = PageEdit.tidy(was)
        if (next == was) return false
        put(next); held = null; before = null; base = null
        return true
    }

    /** The page holds as many pieces as one page takes. */
    internal val full: Boolean get() = PageEdit.full(page)

    /** Whether the page in view came from Tandem and was changed since. */
    internal val pageChanged: Boolean get() = pages.getOrNull(pageAt.coerceIn(0, pages.size - 1))?.let { p -> Original.page(p) != null && !Original.untouched(p) } == true

    /** Whether the piece [id] came with its page and was changed since. */
    internal fun pieceChanged(id: String): Boolean = held == null && Original.back(page, id) != null

    /** The page in view as Tandem made it, with the look and the background it came with. What was there is one press away, and the stored setup stays. */
    internal fun pageBack() {
        val was = worn; val at = pageAt
        val id = pages[at.coerceIn(0, pages.size - 1)].id
        val name = faceNames(pages).getOrElse(at) { "" }
        worn = Original.back(worn, id, "my" + BottomIds.newPieceId()) ?: return
        shown = worn; pageAt = pages.indexOfFirst { it.id == id }.coerceAtLeast(0); letGo(); mark = null
        Toasts.show(Tx.s(R.string.bottom_ingame_original_done, name), action = undo(was, at))
    }

    /** Only the piece [id] as Tandem made it, in its first place; the others make room. */
    internal fun pieceBack(id: String) {
        val was = worn; val at = pageAt
        val name = page.pieces.firstOrNull { it.id == id }?.let(::pieceName) ?: return
        put(Original.back(page, id) ?: return); letGo(); mark = id
        Toasts.show(Tx.s(R.string.bottom_ingame_original_done, name), action = undo(was, at, id))
    }

    /** [on]: the piece the highlight is on, which stays the one picked. */
    private fun undo(was: Setup, at: Int, on: String? = null) = Toasts.Action(Tx.s(R.string.bottom_ingame_undo)) { worn = was; shown = was; pageAt = at; letGo(); mark = on }

    internal fun removePage() {
        val all = pages
        if (all.size < 2) return
        val gone = all[pageAt.coerceIn(0, all.size - 1)]
        val mine = own()
        worn = mine.copy(pages = mine.pages!!.filter { it.id != gone.id })
        shown = worn; pageAt = pageAt.coerceIn(0, pages.size - 1); held = null; mark = null
    }

    internal fun namePage(to: String) {
        val all = pages
        val it0 = all[pageAt.coerceIn(0, all.size - 1)]
        val mine = own()
        worn = mine.copy(pages = mine.pages!!.map { if (it.id == it0.id) it.copy(name = to.trim().take(24).ifEmpty { null }) else it })
        shown = worn
    }

    // ---- the look ----

    val look: LookRef get() = Whole.of(worn).look

    /** A look shows on a page of squares: today's companion goes on the grid first, said once with Undo. */
    private fun onSquares() {
        val first = pages.first()
        if (!first.classic) return
        val at = pageAt
        pageAt = 0; put(Squares.of(first)); pageAt = at
    }

    /** The dial [key] set to [value], or left to the theme when null. */
    internal fun setDial(key: String, value: String?) {
        onSquares()
        val mine = own()
        worn = mine.copy(look = LookDials.set(mine.look ?: LookRef(), key, value)); shown = worn
    }

    /** Starts over from the theme [id]: what was changed over the last one goes. A look that was kept with a background brings it. */
    internal fun setTheme(id: String) {
        onSquares()
        val mine = own()
        worn = mine.copy(look = LookRef(id), background = if (id == BottomIds.THEME_ART) Background("top") else LookGrounds.of(id) ?: mine.background); shown = worn
    }

    /** [ground] as a gradient of [shades] with the colour at [i] set to [to]. */
    internal fun shade(ground: Background, shades: List<Color>, i: Int, to: Color): Background =
        ground.copy(colours = shades.mapIndexed { n, c -> LookDials.hex((if (n == i) to else c).toArgb()) })

    /** Three colours from two (one between them), or two from three (its ends). */
    internal fun shadeCount(ground: Background, shades: List<Color>): Background = ground.copy(
        colours = (if (shades.size >= 3) listOf(shades.first(), shades.last()) else listOf(shades[0], androidx.compose.ui.graphics.lerp(shades[0], shades[1], 0.5f), shades[1])).map { LookDials.hex(it.toArgb()) },
    )

    /** A picture or a GIF of the player's own behind the page: picked as everywhere, brought in small, then put on. */
    internal fun pickGround(gif: Boolean, ctx: android.content.Context) {
        val app = ctx.applicationContext
        PictureAsk.choose(Tx.s(if (gif) R.string.bottom_look_gif else R.string.bottom_look_picture)) { uri ->
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val id = BottomPictures.take(app, uri, gif)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (id == null) { Sounds.error(); Toasts.show(Tx.s(if (gif) R.string.bottom_look_gif_bad else R.string.bottom_look_picture_bad)) }
                    else { brought += id; files = BottomPictures.folder(app); setGround(Background(kind = if (gif) "gif" else "picture", picture = id, dim = Whole.of(worn).background.dim)) }
                }
            }
        }
    }

    /** A picture or a GIF of the player's for the own piece being made. */
    internal fun pickOwnPicture(gif: Boolean, ctx: android.content.Context) {
        val app = ctx.applicationContext
        PictureAsk.choose(Tx.s(if (gif) R.string.bottom_look_gif else R.string.bottom_look_picture)) { uri ->
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val id = BottomPictures.take(app, uri, gif)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (id == null) { Sounds.error(); Toasts.show(Tx.s(if (gif) R.string.bottom_look_gif_bad else R.string.bottom_look_picture_bad)) }
                    else { brought += id; files = BottomPictures.folder(app); editOwn { OwnMake.picture(it, id, gif) } }
                }
            }
        }
    }

    /** Frames the still picture of the own piece being made, in Tandem's framing editor. */
    internal fun frameOwnPicture(ctx: android.content.Context) {
        val (of, gif, frame) = madeOwn?.let { OwnMake.picture(it) } ?: return
        val file = of?.let { BottomPictures.file(ctx, it, gif) }?.takeIf { it.isFile } ?: return
        val saved = frame?.let { io.github.zahakj.tandem.data.ArtFrame(it[0], it[1], it[2]).tidy() }
        ArtFraming.open(ScreenSlot.Bottom, file, saved, busiest = false, veil = 0f) { f -> editOwn { OwnMake.picture(it, of, gif, f?.let { v -> listOf(v.x, v.y, v.zoom) }) } }
    }

    /** The own picture behind the page, or null. */
    internal fun groundFile(ctx: android.content.Context): java.io.File? {
        val b = Whole.of(worn).background
        if (b.kind != "picture" && b.kind != "gif") return null
        return b.picture?.let { BottomPictures.file(ctx, it, b.kind == "gif") }?.takeIf { it.isFile }
    }

    /** Adjust framing, as for every picture on a screen. */
    internal fun frameGround(ctx: android.content.Context) {
        val b = Whole.of(worn).background
        val file = groundFile(ctx) ?: return
        val saved = b.frame?.takeIf { it.size == 3 }?.let { io.github.zahakj.tandem.data.ArtFrame(it[0], it[1], it[2]).tidy() }
        ArtFraming.open(ScreenSlot.Bottom, file, saved, busiest = false, veil = (b.dim ?: 0.25f).coerceIn(0f, 0.9f)) { f -> setGround(b.copy(frame = f?.let { listOf(it.x, it.y, it.zoom) })) }
    }

    internal fun setGround(b: Background) {
        onSquares()
        worn = own().copy(background = b); shown = worn
    }

    /** Keeps the look as it stands as a theme of the player's own, written at once, and puts the setup on it. */
    internal fun keepLook(name: String): Boolean {
        val now = look
        val t = LookDials.own("my" + BottomIds.newPieceId(), name.trim().take(40).ifEmpty { return false }, now, BottomStore.theme(now.theme)).copy(background = Whole.of(worn).background)
        if (!BottomStore.keep(t)) return false
        worn = own().copy(look = LookRef(t.id)); shown = worn
        return true
    }

    /** Takes a theme of the player's own away, with Undo; a setup that used it shows Tandem's default until then. */
    internal fun deleteLook(id: String) {
        val t = BottomStore.theme(id) ?: return
        if (!BottomStore.removeTheme(id)) { Sounds.error(); return }
        Toasts.show(Tx.s(R.string.bottom_ingame_deleted, t.name ?: Tx.s(R.string.bottom_look_mine)), action = Toasts.Action(Tx.s(R.string.bottom_ingame_undo)) { BottomStore.keep(t) })
    }

    // ---- names ----

    /** What a piece is called. */
    fun pieceName(p: Piece): String = pieceTitle(p)

    fun offerName(o: Offer): String = if (o.id == "make") Tx.s(R.string.bottom_make) else OwnMake.idOf(o.kind)?.let { BottomStore.piece(it) }?.let(::ownName) ?: offerTitle(o)

    /** A setup's name: Tandem's own by their ids, a player's as they named it. */
    fun name(s: Setup): String = when (s.id) {
        BottomIds.SETUP_CLASSIC -> Tx.s(R.string.bottom_ingame_setup_classic)
        "tandem/tuner" -> Tx.s(R.string.bottom_ingame_setup_tuner)
        "tandem/desk" -> Tx.s(R.string.bottom_ingame_setup_desk)
        "tandem/night" -> Tx.s(R.string.bottom_ingame_setup_night)
        "tandem/frame" -> Tx.s(R.string.bottom_ingame_setup_frame)
        "tandem/trophies" -> Tx.s(R.string.bottom_ingame_setup_trophies)
        "tandem/cosy" -> Tx.s(R.string.bottom_ingame_setup_cosy)
        "tandem/play" -> Tx.s(R.string.bottom_ingame_setup_play)
        BottomIds.SETUP_NATIVE -> Tx.s(R.string.bottom_ingame_setup_native)
        else -> s.name?.takeIf { it.isNotBlank() } ?: Tx.s(R.string.bottom_ingame_setup_mine)
    }

    /** What is in a setup: its three largest pieces by name; today's companion says so. */
    fun blurb(s: Setup): String {
        val first = Whole.of(s).faces.first()
        if (first.id == BottomIds.PAGE_PLAY && Whole.of(s).faces.size > 1) return Tx.s(R.string.bottom_ingame_blurb_native)
        if (first == BuiltIn.openGame) return Tx.s(R.string.bottom_ingame_blurb_play)
        if (first.classic) return Tx.s(R.string.bottom_ingame_blurb_classic)
        return first.pieces.sortedByDescending { it.w * it.h }.map(::pieceName).distinct().take(3).joinParts()
    }
}

/** Steady, made-up readings for a drawing: a game running well. Figures only, no words of a game. */
internal val drawnSnap: Snapshot by lazy {
    val mb = 1024L * 1024
    val ms = FloatArray(120) { if (it % 31 == 11) 33.333f else 16.6667f + (it % 5) * 0.2f }
    val stats = FrameMath.stats(ms, 16.6667f)!!
    val cores = List(8) { CoreNow(it, if (it == 7) 0.6f else 0.3f, 2_016_000, null, 2_496_000) }
    Snapshot(
        at = 1L, access = true, pkg = null, frames = stats, low1 = 52f, graph = ms, refreshHz = 60f, gpuBusy = 41, gpuMhz = 615, gpuMaxMhz = 719, cores = cores,
        temps = mapOf(ZoneKind.Cpu to 53f, ZoneKind.Gpu to 51f), power = Power(2.6f, false), battery = null, mem = MemInfo(11_800 * mb, 6_200 * mb, 900 * mb), fanPct = null,
        verdict = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 41, gpuMhz = 615, gpuMaxMhz = 719, cores = cores)),
    )
}

/** The game a drawing is about: the last one played that is still in the library, with its own art; else none. */
@Composable
private fun drawnGame(): CompanionInfo {
    val libs = Libraries.all
    val sessions = HomeStore.sessions
    return remember(libs, sessions.size) {
        val game = sessions.asReversed().asSequence().take(40).mapNotNull { s -> Libraries.byKey(s.k)?.takeIf { io.github.zahakj.tandem.Privacy.canShow(it) } }.firstOrNull()
        val lib = game?.let { Libraries.of(it) }
        val now = WallClock.now()
        if (game == null || lib == null) CompanionInfo("", Tx.s(R.string.app_name), "", "", null, null, null, GameCompanion.ART, "tandem.drawn", now - 2_530_000)
        else CompanionInfo(
            game.key, game.title, game.platform.shortName, game.platform.id, (lib.hero(game) ?: lib.screenshot(game))?.path, lib.box(game)?.path, lib.logo(game)?.path,
            GameCompanion.ART, "tandem.drawn", now - 2_530_000,
        )
    }
}


/** What every piece of a drawing draws from: the last game played, steady made-up readings, nothing to press. */
@Composable
internal fun drawnEnv(
    whole: Whole, page: Page, mark: String? = null, held: Boolean = false, touch: PieceTouch? = null,
    over: (@Composable androidx.compose.foundation.layout.BoxScope.(Piece) -> Unit)? = null, fromClassic: Boolean = false, lively: Boolean = false,
    /** For others to see: the made-up game (StandIn.kt), nothing of the player's or the handheld's. */ stranger: Boolean = false,
): PieceEnv {
    val ctx = LocalContext.current
    if (stranger) return standInEnv(ctx, whole, page)
    val info = drawnGame()
    androidx.compose.runtime.SideEffect { InGameStudio.game = info }
    // Ready before a page on the game's art is turned to, so that page never begins black.
    LaunchedEffect(info.hero, info.box) { if (PagePictures.drawn(info) == null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PagePictures.drawing(info) } }
    val levels = remember { CompanionLevels().apply { bright = 11; shown = 11; volume = 9; maxVolume = 15; wifi = true } }
    val thor = remember { MonitorDevice.kind(ctx) == DeviceKind.Thor }
    val chips = if (!thor) emptyList() else listOf(
        ChipLook(0, Tx.s(R.string.monitor_hub_refresh), Tx.s(R.string.monitor_hz, 60)), ChipLook(1, Tx.s(R.string.monitor_hub_perf), Tx.s(R.string.play_perf_standard), Glyph.Bolt),
        ChipLook(2, Tx.s(R.string.monitor_hub_fan), Tx.s(R.string.play_perf_fan_smart), Glyph.Fan),
    )
    val readout = remember { ReadoutHold().next(drawnSnap, true) }
    val steady = rememberSteadyClock(on = false)
    // The player's own app row, as a game shows it: the same on today's companion and on a page of squares.
    val apps by androidx.compose.runtime.produceState(emptyList<String>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { io.github.zahakj.tandem.CompanionShelf.apps(ctx) }.getOrDefault(emptyList()) }
    }
    return PieceEnv(
        info, ctx, remember(whole, Themes.live, BottomStore.revision) { BottomLook.of(whole) }, remember { WallClock.now() }, drawnSnap, readout, PipFace.Happy, steady,
        listOf(CompanionTool.Screenshot, CompanionTool.Clip, CompanionTool.Notes), apps, canClose = true, levels, { false }, {},
        says = page.pieces.firstOrNull { it.kind == Kinds.GRAPH }?.id, chips = chips, marked = mark, held = held, touch = touch, over = over, fromClassic = fromClassic, lively = lively,
    )
}

/**
 * The page [at] of [setup] as a game would show it, drawn from its data and scaled to fit: [width] dp across stands
 * for the whole bottom screen, so a small drawing is the big one made small, not laid out anew. Today's companion is
 * drawn as itself. [mark] not null: the page is being arranged (today's on the squares it would take), with a line
 * round that piece.
 */
@Composable
internal fun SetupDrawing(
    setup: Setup, modifier: Modifier = Modifier, width: Float = 538f, ratio: Float = 1240f / 1080f, at: Int = 0, mark: String? = null, held: Boolean = false,
    touch: PieceTouch? = null, over: (@Composable androidx.compose.foundation.layout.BoxScope.(Piece) -> Unit)? = null,
    /** A GIF behind the page moves here: the bottom screen's own drawing, not every small card. */
    lively: Boolean = false, stranger: Boolean = false,
) {
    val whole = remember(setup) { Whole.of(setup) }
    val face = whole.face(at)
    val real = face.classic && mark == null
    val page: Page = remember(face, real) { if (face.classic) Squares.of(face) else face }
    // The moment today's companion goes on the grid, its pieces glide from where they lay.
    val wasReal = remember { mutableStateOf(real) }
    val fromClassic = wasReal.value && !real && mark != null
    androidx.compose.runtime.SideEffect { wasReal.value = real }
    // The face itself fades away over them meanwhile, so nothing is cut: its parts and the pieces are two drawings.
    val fade = remember { androidx.compose.animation.core.Animatable(if (face.classic && !real) 1f else 0f) }
    LaunchedEffect(real) {
        if (real || !face.classic) fade.snapTo(0f)
        else { fade.snapTo(1f); fade.animateTo(0f, androidx.compose.animation.core.tween(260)) }
    }
    BoxWithConstraints(modifier.aspectRatio(ratio).clip(RoundedCornerShape(10.dp))) {
        val scale = maxWidth.value / width
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density * scale, d.fontScale)) {
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width.dp, (width / ratio).dp)) {
                val env = drawnEnv(whole, page, mark, held, touch, over, fromClassic, lively, stranger)
                if (face.fits) {
                    GamePageDrawing(env, if (stranger) StandIn.info(env.ctx, WallClock.now()) else env.info, face, whole, if (whole.faces.size > 1) faceTabs(whole.faces, at.coerceIn(0, whole.faces.size - 1)) else null)
                }
                else if (real) ClassicDrawing(if (stranger) StandIn.info(env.ctx, WallClock.now()) else env.info, env.tools, env.apps, env.levels, env.steady, env.readout)
                else {
                    val closes = page.pieces.any(Kinds::closesGame)
                    val faces = whole.faces
                    SquaresPage(page, whole.background, env, stops = faces.size + 1, at = at.coerceIn(0, faces.size - 1) + 1, strip = ({
                        val tabs = faceTabs(faces, at.coerceIn(0, faces.size - 1))
                        BottomStrip(env.look, tabs.names, tabs.at, close = if (closes) null else ({ CloseChip(env) })) {}
                    }))
                    val veil = if (fromClassic) 1f else fade.value
                    if (face.classic && veil > 0.01f) Box(Modifier.fillMaxSize().alpha(veil)) { ClassicDrawing(env.info, env.tools, env.apps, env.levels, env.steady, env.readout) }
                }
            }
        }
    }
}

/** The bottom screen while In game is open: the setup under the highlight, whole, with the buttons under it; a finger arranges its page. */
@Composable
internal fun InGameBottom() {
    val studio = InGameStudio
    AboveHints(foot = !ScreenRoles.alone) { width, ratio ->
        val editing = studio.tab == 1
        if (studio.tab == 3 && studio.mix == null && studio.maker == null) MotionBottom(width, ratio)
        else SetupDrawing(
            studio.shown, Modifier.fillMaxSize(), width = width, ratio = ratio, at = if (editing || (studio.tab != 0 && studio.shown.id == studio.worn.id)) studio.pageAt else 0,
            mark = if (editing) studio.mark ?: "" else null, held = editing && studio.held != null, touch = if (editing) studio.touch else null, lively = true,
        )
    }
}

@Composable
fun InGameScreen() {
    val route = InGameStudio.ROUTE
    LaunchedEffect(Unit) { InGameStudio.start() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { InGameStudio.open = false; InGameStudio.menu = null; if (BottomSharing.thing != null) BottomSharing.close() } }
    val studio = InGameStudio

    fun leave() {
        if (!studio.changed) { Nav.back(); return }
        Confirm.ask(
            { Tx.s(R.string.studio_leave_title) }, { Tx.s(R.string.bottom_ingame_leave_detail, studio.name(studio.worn)) }, { Tx.s(R.string.studio_hint_save) },
            alt = { Tx.s(R.string.studio_leave_discard) }, altAction = { studio.drop(); Nav.back() },
        ) { if (studio.save()) { Toasts.show(Tx.s(R.string.studio_saved)); Nav.back() } else Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) }
    }
    fun save() {
        if (!studio.changed) Toasts.show(Tx.s(R.string.studio_all_saved))
        else if (studio.save()) { Sounds.confirm(); Toasts.show(Tx.s(R.string.studio_saved)) } else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) }
    }
    fun turn(to: Int) {
        if (studio.mix != null || studio.maker != null || studio.moveMaking != null) return
        studio.stopTicking()
        if (studio.held != null) studio.putBack()
        studio.tab = to.coerceIn(0, 4); studio.shown = studio.worn; studio.mark = null; studio.moveAt = null
        Nav.focusTick++
    }
    val here = LocalContext.current
    fun refuse() { Sounds.error(); Toasts.show(Tx.s(if (studio.full) R.string.bottom_ingame_page_full else R.string.bottom_ingame_no_room)) }
    fun openMenu(what: String) { studio.menu = what; Sounds.menuOpen() }
    // B: a piece in hand goes back first; then the question, only when something is not saved.
    BackHandler(enabled = (studio.changed || studio.held != null || studio.mix != null || studio.maker != null || studio.moveMaking != null || studio.ticking != null) && studio.menu == null && BottomSharing.thing == null && !Nav.overlayOpen) {
        if (studio.ticking != null) { studio.stopTicking(); Sounds.back() } else if (studio.moveMaking != null) { studio.closeMoveMaker(); Sounds.back() } else if (studio.maker != null) { studio.closeMaker(); Sounds.back() } else if (studio.mix != null) { studio.closeMix(); Sounds.back() } else if (studio.held != null) { studio.putBack(); Sounds.back() } else leave()
    }
    InterceptButtons(studio.menu == null && BottomSharing.thing == null) { b ->
        val held = studio.held
        when (b) {
            // In hand: L2 and R2 are the width, L1 and R1 the height. Otherwise L1 and R1 turn the tabs.
            Button.L1 -> { if (held != null) { if (!studio.resize(0, -1)) refuse() } else turn(studio.tab - 1); true }
            Button.R1 -> { if (held != null) { if (!studio.resize(0, 1)) refuse() } else turn(studio.tab + 1); true }
            Button.L2 -> { if (studio.maker == "edit") { if (studio.sizeStep(-1)) Sounds.move(); true } else { if (held != null && !studio.resize(-1, 0)) refuse(); held != null } }
            Button.R2 -> {
                if (studio.maker == "edit") { if (studio.sizeStep(1)) Sounds.move(); true }
                else if (held != null) { if (!studio.resize(1, 0)) refuse(); true }
                else if (studio.tab == 2 && studio.groundFile(here) != null) { studio.frameGround(here); true } else false
            }
            Button.X -> {
                if (studio.mix != null) { if (studio.keepMix()) { Sounds.confirm(); Toasts.show(Tx.s(R.string.studio_saved)) } else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) } }
                else if (studio.ticking != null) {
                    val first = studio.makeGroup()
                    if (first == null) { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_group_need)) }
                    else { Sounds.confirm(); TextEntry.ask({ Tx.s(R.string.bottom_group_keep) }, Tx.s(R.string.bottom_make_group)) { name -> if (studio.keepGroup(first, name)) Toasts.show(Tx.s(R.string.bottom_group_kept)) } }
                }
                else if (held != null) openMenu("more") else save()
                true
            }
            Button.Y -> {
                when {
                    studio.maker != null -> if (makerRemove()) Sounds.back()
                    studio.mix != null || studio.ticking != null -> Unit
                    held != null -> studio.restyle(held)
                    studio.tab == 0 -> openMenu("setup")
                    studio.tab == 2 -> openMenu("look")
                    studio.tab == 3 -> FocusMemory.get(route).orEmpty().let { k ->
                        if (studio.moveMaking == null && k.startsWith("move:own/")) { studio.lookAt = k.removePrefix("move:own/"); openMenu("ownmove") }
                    }
                    studio.tab == 4 -> FocusMemory.get(route).orEmpty().let { k ->
                        if (k.startsWith("mine:look:")) { studio.lookAt = k.removePrefix("mine:look:"); openMenu("ownlook") } else if (k.startsWith("mine:setup:")) openMenu("setup")
                        else if (k.startsWith("mine:piece:")) { studio.lookAt = k.removePrefix("mine:piece:"); openMenu("ownpiece") }
                        else if (k.startsWith("mine:move:")) { studio.lookAt = k.removePrefix("mine:move:"); openMenu("ownmove") }
                    }
                    FocusMemory.get(route)?.startsWith("page:") == true -> openMenu("page")
                    studio.mark != null -> openMenu("piece")
                }
                true
            }
            else -> false
        }
    }

    Column(settingsPane.padding(bottom = 10.dp)) {
        // The tabs, between L1 and R1.
        Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ButtonHint("L1", "", Palette.Lavender, onClick = { turn(studio.tab - 1) })
            listOf(R.string.setups_title, R.string.bottom_ingame_tab_pieces, R.string.bottom_ingame_tab_looks, R.string.bottom_mix_motion, R.string.bottom_ingame_tab_mine).forEachIndexed { i, title ->
                val on = i == studio.tab
                Box(
                    Modifier.weight(1f).height(30.dp).clip(ButtonShape).background(if (on) Palette.Accent else Palette.Card.copy(alpha = 0.7f)).swallowTaps { turn(i) },
                    contentAlignment = Alignment.Center,
                ) { Text(Tx.s(title), style = MaterialTheme.typography.labelLarge, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1) }
            }
            ButtonHint("R1", "", Palette.Lavender, onClick = { turn(studio.tab + 1) })
        }
        if (studio.maker != null) MakerView(route) else if (studio.mix != null) MixView(route) else when (studio.tab) { 0 -> SetupsTab(route); 1 -> PiecesTab(route); 2 -> LooksTab(route); 3 -> MotionTab(route); else -> MineTab(route) }
        // What is tried and not saved has a line of its own, above the buttons, never over them.
        Text(
            if (studio.mix != null && studio.mixChanged) Tx.s(R.string.bottom_mix_unsaved) else if (studio.changed) Tx.s(R.string.bottom_ingame_trying, studio.name(studio.worn)) else Tx.s(R.string.bottom_ingame_on, studio.name(studio.saved)),
            Modifier.fillMaxWidth().padding(vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = if (studio.changed || studio.mixChanged) Palette.Butter else Palette.Muted,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            HintBar {
                val held = studio.held
                if (studio.ticking != null) {
                    ButtonHint("A", Tx.s(R.string.bottom_group_tick_a), Palette.Mint)
                    ButtonHint("X", Tx.s(R.string.bottom_group_make), Palette.Sky)
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { studio.stopTicking() })
                } else if (studio.maker != null) {
                    val words = studio.maker == "edit" && studio.madeOwn?.let { OwnMake.kind(it) } == OwnKinds.WORDS
                    ButtonHint("A", Tx.s(if (studio.maker == "kinds") R.string.bottom_make_start else R.string.bottom_mix_change), Palette.Mint)
                    if (words) {
                        ButtonHint("Y", Tx.s(R.string.bottom_ingame_remove), Palette.Butter, onClick = { makerRemove() })
                        ButtonHint("L2", Tx.s(R.string.bottom_make_smaller), Palette.Lavender, onClick = { studio.sizeStep(-1) })
                        ButtonHint("R2", Tx.s(R.string.bottom_make_larger), Palette.Lavender, onClick = { studio.sizeStep(1) })
                    }
                    ButtonHint("X", Tx.s(R.string.studio_hint_save), Palette.Sky, onClick = { save() })
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { studio.closeMaker() })
                } else if (studio.tab == 3 && studio.moveMaking != null) {
                    ButtonHint("A", Tx.s(R.string.bottom_mix_change), Palette.Mint)
                    ButtonHint("X", Tx.s(R.string.studio_hint_save), Palette.Sky, onClick = { save() })
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { studio.closeMoveMaker() })
                } else if (studio.mix != null) {
                    ButtonHint("▲▼", Tx.s(R.string.bottom_mix_change), Palette.Lavender)
                    ButtonHint("X", Tx.s(R.string.studio_hint_save), Palette.Sky, onClick = { if (studio.keepMix()) Toasts.show(Tx.s(R.string.studio_saved)) })
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { studio.closeMix() })
                } else if (held != null) {
                    ButtonHint("✥", Tx.s(R.string.bottom_ingame_move), Palette.Lavender)
                    ButtonHint("L R", Tx.s(R.string.bottom_ingame_resize), Palette.Lavender)
                    if (studio.page.pieces.firstOrNull { it.id == held }?.let { PageEdit.styles(studio.page, it).isNotEmpty() } == true) ButtonHint("Y", Tx.s(R.string.bottom_ingame_style), Palette.Butter, onClick = { studio.restyle(held) })
                    ButtonHint("X", Tx.s(R.string.bottom_ingame_more), Palette.Sky, onClick = { openMenu("more") })
                    ButtonHint("A", Tx.s(R.string.bottom_ingame_drop), Palette.Mint, onClick = { studio.letGo() })
                } else if (studio.tab == 4 && studio.bareShelf) {
                    // Nothing on the shelf to use, change or keep.
                    if (studio.changed) ButtonHint("X", Tx.s(R.string.studio_hint_save), Palette.Sky, onClick = { save() })
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { leave() })
                } else {
                    ButtonHint("A", Tx.s(if (studio.tab == 1) R.string.bottom_ingame_move else R.string.bottom_ingame_use), Palette.Mint)
                    if (studio.tab != 3 || FocusMemory.get(route).orEmpty().startsWith("move:own/")) ButtonHint("Y", Tx.s(R.string.bottom_ingame_more), Palette.Butter, glyph = Glyph.Menu)
                    if (studio.tab == 2 && studio.groundFile(here) != null) ButtonHint("R2", Tx.s(R.string.frame_adjust), Palette.Lavender, onClick = { studio.frameGround(here) })
                    ButtonHint("X", Tx.s(R.string.studio_hint_save), Palette.Sky, onClick = { save() })
                    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { leave() })
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SetupsTab(route: String) {
    val studio = InGameStudio
    val setups = remember(BottomStore.revision, studio.worn) { studio.listed() }
    val keys = setups.map { "setup:" + it.id }
    val target = rememberFocusTarget(route, keys)
    // What is under the highlight, by name; its drawing is on the bottom screen at its real size.
    val s = studio.shown
    Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(studio.name(s), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        Text(studio.blurb(s), Modifier.weight(1f).padding(bottom = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(studio.usedFor(s), Tx.s(if (studio.tandems(s)) R.string.bottom_ingame_by_tandem else R.string.bottom_ingame_by_you)).joinParts(), Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // One row of cards as tall as the room: every card whole, the row going on sideways past the edge.
        val ratio = 1240f / 1080f
        val tall = (maxHeight - FocusRoom * 2 - 4.dp).coerceIn(120.dp, 300.dp)
        val wide = (tall - 37.dp) * ratio + 12.dp
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        KeepInView(list, keys.indexOf(target))
        androidx.compose.foundation.lazy.LazyRow(
            Modifier.fillMaxSize().fadingEdges(list, horizontal = true), state = list,
            contentPadding = PaddingValues(top = FocusRoom + 4.dp, bottom = FocusRoom, start = FocusRoomSide, end = FocusRoomSide),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(setups.size, key = { setups[it].id }) { i ->
                val setup = setups[i]
                val key = "setup:" + setup.id
                val on = setup.id == studio.worn.id
                FocusCard(
                    Modifier.width(wide).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), lifts = false,
                    onFocus = { FocusMemory.remember(route, key); studio.shown = setup },
                    onClick = { studio.use(setup) { Sounds.confirm() } },
                ) {
                    Column(Modifier.fillMaxWidth().padding(6.dp)) {
                        Box {
                            SetupDrawing(setup, Modifier.fillMaxWidth(), ratio = ratio)
                            if (on) Box(Modifier.matchParentSize().border(2.dp, Palette.Mint, RoundedCornerShape(10.dp)))
                        }
                        Spacer(Modifier.height(5.dp))
                        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(studio.name(setup), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (on) Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Palette.Mint))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pieces: on the left the page itself, small and live; on the right what can be added, each drawn in the setup's
 * look. The highlight goes from piece to piece. A takes one in hand: the D-pad then moves it a square at a time over
 * the faint grid, L2 and R2 set its width, L1 and R1 its height, Y its style, A is done and B puts it back. Above, the
 * setup's pages and a place to add one. The bottom screen shows the page at its real size all the while.
 */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PiecesTab(route: String) {
    val studio = InGameStudio
    val page = studio.page
    val pages = studio.pages
    // Tandem's pieces, then the player's own that have a name, then the door to making one.
    val offers = PageEdit.offers(studio.page) + studio.ownOffers() + Offer("make", "tandem/make", 1, 1)
    val names = faceNames(pages)
    val keys = page.pieces.map { "piece:" + it.id } + offers.map { "offer:" + it.id } + pages.indices.map { "page:$it" } + "page:add"
    val target = rememberFocusTarget(route, keys)
    val under = studio.mark?.let { id -> page.pieces.firstOrNull { it.id == id } }
    val offered = offers.firstOrNull { "offer:" + it.id == target }.takeIf { under == null }
    Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(studio.ticking?.let { Tx.s(R.string.bottom_group_tick) } ?: under?.let(studio::pieceName) ?: offered?.let(studio::offerName) ?: Tx.s(R.string.bottom_ingame_to_add), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        studio.ticking?.let { Text(Tx.s(R.string.bottom_group_ticked, it.size), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1) }
        (under?.let { it.w to it.h } ?: offered?.let { it.w to it.h })?.takeIf { studio.ticking == null }?.let { (w, h) ->
            Text(Tx.s(R.string.bottom_ingame_size, w, h), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        // The pages, and one more.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in pages.indices) {
                val key = "page:$i"
                val on = i == studio.pageAt
                FocusCard(
                    Modifier.height(28.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = ButtonShape, lifts = false,
                    onFocus = { FocusMemory.remember(route, key); if (studio.held == null) { studio.pageAt = i; studio.mark = null } },
                    onClick = { studio.pageAt = i; Sounds.select() },
                ) {
                    Box(Modifier.fillMaxHeight().background(if (on) Palette.Accent.copy(alpha = 0.9f) else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(if (pages.size > 1) names[i] else Tx.s(R.string.bottom_ingame_page_n, i + 1), style = MaterialTheme.typography.labelMedium, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1)
                    }
                }
            }
            if (pages.size < BottomGrid.MAX_PAGES) FocusCard(
                Modifier.size(28.dp).takesFocus(route, "page:add", target == "page:add"), glow = Palette.Mint, shape = ButtonShape, lifts = false,
                onFocus = { FocusMemory.remember(route, "page:add") },
                onClick = { if (studio.addPage()) { Sounds.confirm(); FocusMemory.remember(route, "page:" + studio.pageAt); Nav.focusTick++ } else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_pages_full)) } },
            ) { Box(Modifier.fillMaxSize().padding(7.dp)) { GlyphIcon(Glyph.Plus, Palette.Mint) } }
        }
    }
    Row(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // The page itself: each piece takes the highlight whole.
        Box(Modifier.weight(0.47f).fillMaxHeight().padding(horizontal = FocusRoomSide, vertical = 6.dp), contentAlignment = Alignment.Center) {
            SetupDrawing(
                studio.worn, at = studio.pageAt, mark = studio.mark ?: "", held = studio.held != null,
                over = { p ->
                    val key = "piece:" + p.id
                    // Ticked for a group: a check in its corner.
                    if (studio.ticking?.contains(p.id) == true) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Palette.Mint).padding(5.dp)) {
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { sticker("check", Palette.OnAccent, androidx.compose.ui.geometry.Offset.Zero, size.minDimension) }
                    }
                    FocusCard(
                        // Unseen itself: the page draws the line round the piece (BottomSquares.kt).
                        Modifier.fillMaxSize().alpha(0f).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(18.dp), lifts = false, bare = true,
                        onFocus = { FocusMemory.remember(route, key); if (studio.held == null) studio.mark = p.id },
                        onClick = { if (studio.ticking != null) { studio.tick(p.id); Sounds.select() } else if (studio.held == p.id) { studio.letGo(); Sounds.confirm() } else if (studio.held == null) { studio.pickUp(p.id); Sounds.select() } },
                    ) { }
                },
            )
        }
        // What can be added: A puts it in the first free place and in hand.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(0.53f).fillMaxHeight()) {
            // Two beside each other where three would leave no room for their names.
            val abreast = if (maxWidth < 360.dp) 2 else 3
            val whole = remember(studio.worn) { Whole.of(studio.worn) }
            val env = drawnEnv(whole, page)
            val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            KeepInView(grid, offers.indexOfFirst { "offer:" + it.id == target })
            LazyVerticalGrid(
                GridCells.Fixed(abreast), Modifier.fillMaxSize().fadingEdges(grid), state = grid,
                contentPadding = PaddingValues(top = FocusRoom, bottom = FocusRoom, start = FocusRoomSide, end = FocusRoomSide),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(offers, key = { _, it -> it.id }) { _, offer ->
                    val key = "offer:" + offer.id
                    FocusCard(
                        Modifier.fillMaxWidth().height(50.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(12.dp), lifts = false,
                        onFocus = { FocusMemory.remember(route, key); if (studio.held == null) studio.mark = null },
                        onClick = {
                            if (studio.held != null) studio.letGo()
                            studio.stopTicking()
                            if (offer.id == "make") { studio.openMaker(); Sounds.select(); return@FocusCard }
                            val p = if (offer.id.startsWith("own:")) studio.addOwn(offer) else studio.add(offer)
                            if (p == null) { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_page_full)) }
                            else { Sounds.confirm(); FocusMemory.remember(route, "piece:" + p.id); Nav.focusTick++ }
                        },
                    ) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            // The piece itself, small, in this setup's look; a wide one shows its first squares.
                            val sample = remember(offer) { Piece("thumb", offer.kind, 0, 0, minOf(offer.w, 3), minOf(offer.h, 2), offer.style, offer.dials) }
                            Box(Modifier.width(50.dp).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(env.look.t.background), contentAlignment = Alignment.Center) {
                                val group = OwnMake.idOf(offer.kind)?.let { BottomStore.piece(it) }?.takeIf { OwnMake.kind(it) == OwnKinds.GROUP }?.let { OwnMake.group(it) }
                                if (offer.id == "make") Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Plus, Palette.Mint) }
                                else if (group != null) GroupThumb(group, env, Modifier.fillMaxSize().padding(2.dp))
                                else PieceThumb(sample, env, Modifier.fillMaxSize().padding(2.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            // One word stays whole (smaller if it must); several may take two lines.
                            studio.offerName(offer).let { n -> if (' ' in n) Text(n, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) else ShrinkText(n, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.6f) }
                        }
                    }
                }
            }
        }
    }
}

/** One option of a dial: its name, whether it is the one in use, a fixed drawing that shows what it does, and what A does. */
private class LookOption(val label: String, val on: Boolean, val pick: () -> Unit, val draw: @Composable () -> Unit)

private class LookDial(val key: String, val title: String, val options: List<LookOption>)

/**
 * Looks: the page on the left, the eight dials on the right. Every option is a small fixed drawing of the same piece
 * with only that dial changed, so two options are told apart before either is picked; A puts one on and both screens
 * follow. Y keeps the look as one of the player's own, to start other setups from.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LooksTab(route: String) {
    val studio = InGameStudio
    val ctx = LocalContext.current
    val whole = remember(studio.worn, BottomStore.revision) { Whole.of(studio.worn) }
    val page = studio.page
    val env = drawnEnv(whole, page)
    val look = env.look
    val t = look.t
    val ref = whole.look
    val set = remember(ref, BottomStore.revision) { LookDials.values(BottomStore.theme(ref.theme), ref.over) }
    val clock = remember { Piece("s-clock", Kinds.CLOCK, 0, 0, 2, 1, "digital") }
    val frames = remember { Piece("s-frames", Kinds.FRAMES, 0, 0, 2, 2, "dial") }
    val graph = remember { Piece("s-graph", Kinds.GRAPH, 0, 0, 3, 2, "bars") }
    @Composable fun thumb(p: Piece, l: BottomLook, behind: (@Composable () -> Unit)? = null) {
        Box(Modifier.fillMaxSize().background(l.t.background)) { behind?.invoke(); PieceThumb(p, env.with(l), Modifier.fillMaxSize().padding(3.dp)) }
    }
    fun word(key: String, of: String): Int = when (of) {
        "none" -> R.string.bottom_look_none; "line" -> if (key == LookDials.GRAPH) R.string.bottom_look_graph_line else R.string.bottom_look_line
        "glow" -> R.string.bottom_look_glow; "pop" -> R.string.bottom_look_pop; "solid" -> R.string.bottom_look_solid; "light" -> R.string.bottom_look_light
        "medium" -> R.string.bottom_look_medium; "strong" -> R.string.bottom_look_strong; "rounded" -> R.string.bottom_look_rounded; "mono" -> R.string.bottom_look_mono
        "serif" -> R.string.bottom_look_serif; "arc" -> R.string.bottom_look_arc; "ring" -> R.string.bottom_look_ring; "needle" -> R.string.bottom_look_needle
        "blocks" -> R.string.bottom_look_blocks; "bars" -> R.string.bottom_look_bars; "dots" -> R.string.bottom_look_dots
        else -> R.string.bottom_look_usual
    }
    /** A dial of words: [usual] adds the option that leaves it to the theme or the piece. */
    fun words(key: String, title: Int, all: List<String>, usual: Boolean, now: String?, draw: @Composable (String?) -> Unit) = LookDial(
        key, Tx.s(title),
        (if (usual) listOf<String?>(null) else emptyList()) .plus(all).map { v -> LookOption(Tx.s(word(key, v ?: "")), now == v, { studio.setDial(key, v) }) { draw(v) } },
    )
    // The game's art as the look: where a page is drawn without boxes; one of squares has no such ink.
    val onArt = whole.pages.any { it.fits }
    val themes = remember(BottomStore.revision, onArt) {
        listOfNotNull(BottomIds.THEME_HOME to Tx.s(R.string.bottom_look_home), (BottomIds.THEME_ART to Tx.s(R.string.bottom_look_art)).takeIf { onArt }) + BuiltInThemes.list.map { "tandem/" + it.id to it.name } +
            BuiltInLooks.list.map { it.theme.id to lookName(it.theme.id) } + BottomStore.themes().map { it.id to (it.name ?: Tx.s(R.string.bottom_look_mine)) }
    }
    val stripes: @Composable () -> Unit = {
        // Something behind the card, so how much shows through can be seen.
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width / 6
            for (i in 0 until 6) if (i % 2 == 0) drawRect(t.accent, androidx.compose.ui.geometry.Offset(i * w, 0f), androidx.compose.ui.geometry.Size(w, size.height))
        }
    }
    val ground = whole.background
    val shades = groundColours(ground, t)
    fun swatch(now: Color): @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(t.background), contentAlignment = Alignment.Center) { Box(Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape).background(now).border(1.dp, t.text.copy(alpha = 0.3f), androidx.compose.foundation.shape.CircleShape)) }
    }
    fun gradient(b: Background): @Composable () -> Unit = {
        val all = groundColours(b, t)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawRect(groundBrush(all, b.angle ?: 90, size)) }
    }
    val shapes = listOf(R.string.bottom_look_shape_square, R.string.bottom_look_shape_soft, R.string.bottom_look_shape_round, R.string.bottom_look_shape_rounder, R.string.bottom_look_shape_pill)
    val nearest = LookDials.CORNERS.minByOrNull { kotlin.math.abs(it - t.corner) }
    val dials = buildList {
        add(LookDial("theme", Tx.s(R.string.bottom_look_start), themes.map { (id, name) ->
            LookOption(name, ref.theme == id, { studio.setTheme(id) }) {
                val b = LookGrounds.of(id)
                if (id == BottomIds.THEME_ART) (env.info.hero ?: env.info.box)?.let { coil.compose.AsyncImage(java.io.File(it), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) } ?: thumb(clock, look)
                else thumb(clock, remember(id, BottomStore.revision, Themes.live) { BottomLook.of(whole.copy(look = LookRef(id))) }, b?.let { { LookGrounds.Behind(id, it) } })
            }
        }))
        add(LookDial("colours", Tx.s(R.string.bottom_look_colours), (LookDials.COLOURS + LookDials.EDGE_COLOUR).mapIndexed { i, key ->
            val now = when (key) { "background" -> t.background; "card" -> t.card; "text" -> t.text; "accent" -> t.accent; "mint" -> t.mint; "peach" -> t.peach; "lavender" -> t.lavender; "sky" -> t.sky; "butter" -> t.butter; else -> look.edgeColour ?: t.accent }
            val name = when (key) { "background" -> Tx.s(R.string.bottom_look_col_background); "card" -> Tx.s(R.string.bottom_look_col_card); "text" -> Tx.s(R.string.bottom_look_col_text); "accent" -> Tx.s(R.string.bottom_look_col_accent); LookDials.EDGE_COLOUR -> Tx.s(R.string.bottom_look_edge); else -> Tx.s(R.string.bottom_look_col_n, i - 3) }
            LookOption(name, key in set, {
                ColourPicker.open(name, now, preview = { c -> SetupDrawing(studio.worn.copy(look = LookDials.set(ref, key, LookDials.hex(c.toArgb()))), at = studio.pageAt) }) { c -> studio.setDial(key, LookDials.hex(c.toArgb())) }
            }, swatch(now))
        }))
        add(LookDial(LookDials.CORNER, Tx.s(R.string.bottom_look_shape), LookDials.CORNERS.mapIndexed { i, n ->
            LookOption(Tx.s(shapes[i]), nearest == n, { studio.setDial(LookDials.CORNER, n.toString()) }) { thumb(clock, look.with(t = t.copy(corner = n.toFloat()))) }
        }))
        add(words(LookDials.EDGE, R.string.bottom_look_edge, LookDials.EDGES, false, look.edge) { v -> thumb(clock, look.with(edge = v ?: "none")) })
        add(words(LookDials.GLASS, R.string.bottom_look_glass, LookDials.GLASSES, false, LookDials.GLASSES.minByOrNull { kotlin.math.abs((LookDials.glass(it) ?: 1f) - look.glass) }) { v -> thumb(clock, look.with(glass = LookDials.glass(v) ?: 1f), stripes) })
        add(words(LookDials.TYPE, R.string.bottom_look_type, LookDials.TYPES, true, set[LookDials.TYPE]) { v -> thumb(clock, look.with(font = BottomLook.family(v))) })
        add(LookDial("ground", Tx.s(R.string.bottom_look_ground), listOf(
            Triple(Background(), R.string.bottom_look_plain, ""), Triple(ground.copy(kind = "gradient", angle = 90, picture = null, frame = null), R.string.bottom_look_gradient, " ↓"),
            Triple(ground.copy(kind = "gradient", angle = 45, picture = null, frame = null), R.string.bottom_look_gradient, " ↘"), Triple(ground.copy(kind = "gradient", angle = 0, picture = null, frame = null), R.string.bottom_look_gradient, " →"),
            Triple(Background(kind = "grid"), R.string.bottom_look_grid, ""),
            Triple(Background(kind = "art", dim = ground.dim), R.string.bottom_look_art, ""),
        ).plus(if (onArt) listOf(Triple(Background(kind = "top"), R.string.bottom_look_art, " ↑")) else emptyList()).map { (b, title, arrow) ->
            LookOption(Tx.s(title) + arrow, ground.kind == b.kind && (b.kind != "gradient" || groundTurn(ground.angle ?: 90) == b.angle), { studio.setGround(b) }) {
                when (b.kind) {
                    "gradient" -> gradient(b)()
                    "grid" -> androidx.compose.foundation.Canvas(Modifier.fillMaxSize().background(t.background)) {
                        val line = androidx.compose.ui.graphics.lerp(t.background, t.text, 0.3f)
                        val step = size.width / 6f
                        for (n in 1..5) drawLine(line, androidx.compose.ui.geometry.Offset(n * step, 0f), androidx.compose.ui.geometry.Offset(n * step, size.height), 1f)
                        var y = step
                        while (y < size.height) { drawLine(line, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f); y += step }
                    }
                    "art" -> Box(Modifier.fillMaxSize().background(t.backgroundDeep)) {
                        (env.info.hero ?: env.info.box)?.let { coil.compose.AsyncImage(java.io.File(it), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                    }
                    // Along the top, fading into the ground.
                    "top" -> Box(Modifier.fillMaxSize().background(t.background)) {
                        (env.info.hero ?: env.info.box)?.let { coil.compose.AsyncImage(java.io.File(it), null, Modifier.fillMaxWidth().fillMaxHeight(0.7f), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                        Box(Modifier.fillMaxWidth().fillMaxHeight(0.7f).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(t.background.copy(alpha = 0f), t.background))))
                    }
                    else -> Box(Modifier.fillMaxSize().background(t.background))
                }
            }
        } + listOf(false, true).map { gif ->
            val kind = if (gif) "gif" else "picture"
            val mine = ground.takeIf { it.kind == kind }?.picture?.let { BottomPictures.file(ctx, it, gif) }?.takeIf { it.isFile }
            LookOption(Tx.s(if (gif) R.string.bottom_look_gif else R.string.bottom_look_picture), mine != null, { studio.pickGround(gif, ctx) }) {
                Box(Modifier.fillMaxSize().background(t.backgroundDeep), contentAlignment = Alignment.Center) {
                    if (mine != null) coil.compose.AsyncImage(mine, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    else Box(Modifier.size(22.dp)) { GlyphIcon(if (gif) Glyph.Play else Glyph.Image, t.muted) }
                }
            }
        }))
        if (ground.kind == "gradient") add(LookDial("shades", Tx.s(R.string.bottom_look_ground_colours), shades.mapIndexed { i, c ->
            val name = Tx.s(R.string.bottom_look_col_n, i + 1)
            LookOption(name, false, {
                ColourPicker.open(name, c, preview = { n -> SetupDrawing(studio.worn.copy(background = studio.shade(ground, shades, i, n)), at = studio.pageAt) }) { n -> studio.setGround(studio.shade(ground, shades, i, n)) }
            }, swatch(c))
        } + LookOption(Tx.s(R.string.bottom_look_three), shades.size == 3, { studio.setGround(studio.shadeCount(ground, shades)) }) {
            gradient(studio.shadeCount(ground, shades).let { if (shades.size == 3) ground else it })()
        }))
        if (ground.kind in setOf("art", "picture", "gif")) add(LookDial("dim", Tx.s(R.string.bottom_look_dim), listOf(0f to R.string.bottom_look_none, 0.25f to R.string.bottom_look_light, 0.5f to R.string.bottom_look_medium, 0.75f to R.string.bottom_look_strong).map { (d, title) ->
            LookOption(Tx.s(title), kotlin.math.abs((ground.dim ?: 0.25f) - d) < 0.13f, { studio.setGround(ground.copy(dim = d)) }) {
                Box(Modifier.fillMaxSize().background(t.backgroundDeep)) {
                    val f = if (ground.kind == "art") (env.info.hero ?: env.info.box)?.let { java.io.File(it) } else ground.picture?.let { BottomPictures.file(ctx, it, ground.kind == "gif") }
                    f?.let { coil.compose.AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                    Box(Modifier.fillMaxSize().background(t.background.copy(alpha = d)))
                }
            }
        }))
        add(words(LookDials.DIALS, R.string.bottom_look_dials, LookDials.DIAL_KINDS, true, look.dials) { v -> thumb(frames, look.with(dials = v)) })
        add(words(LookDials.GRAPH, R.string.bottom_look_graph, LookDials.GRAPHS, false, look.graph ?: "bars") { v -> thumb(graph, look.with(graph = v)) })
    }
    val keys = dials.flatMap { d -> d.options.indices.map { "look:" + d.key + ":" + it } }
    val target = rememberFocusTarget(route, keys)
    // Where the highlight is now, for the line above and for keeping it in view.
    var lit by remember { mutableStateOf(target) }
    val at = (lit ?: target)?.split(':')
    Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(themes.firstOrNull { it.first == ref.theme }?.second ?: Tx.s(R.string.bottom_look_missing), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        dials.firstOrNull { it.key == at?.getOrNull(1) }?.let { d ->
            Text(listOfNotNull(d.title, d.options.getOrNull(at?.getOrNull(2)?.toIntOrNull() ?: -1)?.label).joinParts(), Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Row(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.weight(0.4f).fillMaxHeight().padding(horizontal = FocusRoomSide, vertical = 6.dp), contentAlignment = Alignment.Center) { SetupDrawing(studio.worn, at = studio.pageAt) }
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        KeepInView(list, dials.indexOfFirst { it.key == at?.getOrNull(1) })
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(0.6f).fillMaxHeight().fadingEdges(list), state = list, contentPadding = PaddingValues(bottom = FocusRoom)) {
            items(dials.size, key = { dials[it].key }) { n ->
                val d = dials[n]
                Column(Modifier.fillMaxWidth()) {
                    Text(d.title, Modifier.padding(start = FocusRoomSide, top = 2.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
                    // Every choice in sight: a row that is too long goes on to a second line, none hides past an edge.
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom, bottom = FocusRoom),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        d.options.forEachIndexed { i, o ->
                            val key = "look:" + d.key + ":" + i
                            FocusCard(
                                Modifier.width(96.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(10.dp), lifts = false,
                                onFocus = { FocusMemory.remember(route, key); lit = key }, onClick = { o.pick(); Sounds.select() },
                            ) {
                                Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(7.dp)).then(if (o.on) Modifier.border(2.dp, Palette.Mint, RoundedCornerShape(7.dp)) else Modifier)) { o.draw() }
                                    Spacer(Modifier.height(3.dp))
                                    ShrinkText(o.label, MaterialTheme.typography.labelSmall, maxLines = 1, minScale = 0.7f, color = if (o.on) Palette.Mint else Palette.Text)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What one of Tandem's finished looks is called. */
internal fun lookName(id: String): String = Tx.s(
    when (id) {
        "tandem/look-arcade" -> R.string.bottom_look_arcade; "tandem/look-blueprint" -> R.string.bottom_look_blueprint
        "tandem/look-mint" -> R.string.bottom_look_mintpaper; else -> R.string.bottom_look_gum
    },
)

/**
 * My things: what the player made or kept, setups and looks, in one place. The chips at the top show one kind alone.
 * A puts one on; Y copies, renames or takes it away.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.MineTab(route: String) {
    val studio = InGameStudio
    val setups = remember(BottomStore.revision, studio.worn) { studio.listed().filter { !studio.tandems(it) } }
    val looks = remember(BottomStore.revision) { BottomStore.themes() }
    val made = remember(BottomStore.revision, BottomStore.drafts.size) { (BottomStore.drafts.values + BottomStore.pieces()).distinctBy { it.id }.filter { it.name != null && OwnMake.kind(it) != null } }
    val kinds = listOf("all" to R.string.bottom_shelf_all, "setups" to R.string.setups_title, "looks" to R.string.bottom_ingame_tab_looks, "pieces" to R.string.bottom_ingame_tab_pieces, "moves" to R.string.bottom_mix_motion)
    val showSetups = (studio.shelf == "all" || studio.shelf == "setups") && setups.isNotEmpty()
    val showPieces = (studio.shelf == "all" || studio.shelf == "pieces") && made.isNotEmpty()
    // Moves kept under a name.
    val moves = remember(BottomStore.revision, BottomStore.moveDrafts.toMap()) { studio.ownMoves().filter { it.name != null } }
    val showMoves = (studio.shelf == "all" || studio.shelf == "moves") && moves.isNotEmpty()
    val showLooks = ((studio.shelf == "all" || studio.shelf == "looks") && looks.isNotEmpty())
    val keys = kinds.map { "mine:kind:" + it.first } + "mine:more" + (if (showSetups) setups.map { "mine:setup:" + it.id } else emptyList()) + (if (showLooks) looks.map { "mine:look:" + it.id } else emptyList()) + (if (showPieces) made.map { "mine:piece:" + it.id } else emptyList()) + (if (showMoves) moves.map { "mine:move:" + it.id } else emptyList())
    val target = rememberFocusTarget(route, keys)
    val whole = remember(studio.worn, BottomStore.revision) { Whole.of(studio.worn) }
    val env = drawnEnv(whole, studio.page)
    val clock = remember { Piece("s-clock", Kinds.CLOCK, 0, 0, 2, 1, "digital") }
    Row(Modifier.fillMaxWidth().padding(end = FocusRoomSide, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Beside Get more; where the names are long and the screen is small, the row moves along with the highlight.
        Row(Modifier.weight(1f).horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = FocusRoomSide, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((id, title) in kinds) {
            val key = "mine:kind:$id"
            val on = studio.shelf == id
            FocusCard(Modifier.takesFocus(route, key, target == key), glow = Palette.Mint, shape = ButtonShape, lifts = false, onFocus = { FocusMemory.remember(route, key) }, onClick = { studio.shelf = id; Sounds.select() }) {
                Box(Modifier.background(if (on) Palette.Accent else Color.Transparent).padding(horizontal = 14.dp, vertical = 5.dp)) {
                    Text(Tx.s(title), style = MaterialTheme.typography.labelMedium, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1)
                }
            }
        } }
        GetMoreChip(route, target)
    }
    if (!showSetups && !showLooks && !showPieces && !showMoves) {
        DisposableEffect(Unit) { studio.bareShelf = true; onDispose { studio.bareShelf = false } }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(Tx.s(R.string.bottom_shelf_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        return
    }
    // All of it in one grid of equal tiles, each saying what it is while more than one kind shows.
    val several = studio.shelf == "all"
    val onLooks = looks.isNotEmpty() && (studio.shelf == "all" || studio.shelf == "looks")
    val scroll = androidx.compose.foundation.rememberScrollState()
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) {
        val gap = 10.dp
        val room = maxWidth - FocusRoomSide * 2
        val across = ((room + gap) / (150.dp + gap)).toInt().coerceAtLeast(2)
        val wide = (room - gap * (across - 1)) / across - 0.1.dp
        // As high as a setup is at that width; lower where two rows would not stand whole.
        val high = minOf((wide - 10.dp) * (1080f / 1240f), (maxHeight - FocusRoom * 2 - gap) / 2 - (if (several) 51.dp else 37.dp)).coerceAtLeast(54.dp)
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().fadingEdges(scroll).verticalScroll(scroll).padding(horizontal = FocusRoomSide, vertical = FocusRoom),
            horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            if (showSetups) for (s in setups) MineTile("mine:setup:" + s.id, route, target, wide, high, studio.name(s), if (several) Tx.s(R.string.bottom_share_kind_setup) else null, on = s.id == studio.worn.id, used = studio.usedFor(s), onFocus = { studio.shown = s }, onClick = { studio.use(s) { Sounds.confirm() } }) {
                SetupDrawing(s, Modifier.height(high).aspectRatio(1240f / 1080f))
            }
            // The player's pieces: A puts one on the page, Y takes it off the shelf.
            if (showPieces) for (own in made) {
                val group = OwnMake.kind(own) == OwnKinds.GROUP
                val (w, h) = if (group) OwnMake.span(OwnMake.group(own)) else OwnMake.squares(OwnMake.kind(own)!!)
                MineTile("mine:piece:" + own.id, route, target, wide, high, studio.ownName(own), if (several) Tx.s(R.string.bottom_share_kind_piece) else null, onFocus = { studio.shown = studio.worn }, onClick = {
                    if (studio.addOwn(Offer("own:" + own.id, OwnMake.kindId(own.id), w, h)) != null) { Sounds.confirm(); Toasts.show(Tx.s(R.string.bottom_make_added)) } else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_page_full)) }
                }) {
                    Box(Modifier.fillMaxSize().background(env.look.t.background), contentAlignment = Alignment.Center) {
                        if (group) GroupThumb(OwnMake.group(own), env, Modifier.fillMaxSize().padding(6.dp))
                        else PieceThumb(Piece("mine", OwnMake.kindId(own.id), 0, 0, w, h), env, Modifier.fillMaxSize().padding(6.dp))
                    }
                }
            }
            // The player's moves: A puts one on the moment last chosen in Motion, Y renames or deletes it.
            if (showMoves) for (m in moves) {
                val id = Moves.ownId(m.id)
                MineTile("mine:move:" + m.id, route, target, wide, high, studio.moveName(id), if (several) Tx.s(R.string.bottom_share_kind_move) else null, on = studio.motion.moveFor(studio.moment) == id, onFocus = { studio.shown = studio.worn }, onClick = {
                    studio.putMove(id); Sounds.confirm(); Toasts.show(momentName(studio.moment) + ": " + studio.moveName(id))
                }) { focused -> MovePreview(id, studio.moment, playing = focused, Modifier.fillMaxSize()) }
            }
            if (onLooks) for (t in looks) MineTile("mine:look:" + t.id, route, target, wide, high, t.name ?: Tx.s(R.string.bottom_look_mine), if (several) Tx.s(R.string.bottom_share_kind_look) else null, on = whole.look.theme == t.id, onFocus = { studio.shown = studio.worn }, onClick = { studio.setTheme(t.id); Sounds.confirm() }) {
                val l = remember(t, Themes.live) { BottomLook.of(whole.copy(look = LookRef(t.id))) }
                Box(Modifier.fillMaxSize().background(l.t.background), contentAlignment = Alignment.Center) {
                    LookGrounds.Behind(t.id, t.background)
                    PieceThumb(clock, env.with(l), Modifier.fillMaxSize().padding(6.dp))
                }
            }
        }
    }
}

/** One thing of the player's on the shelf: its picture, its name and what it is ([kind]); [on]: it is in use. */
@Composable
private fun MineTile(
    key: String, route: String, target: String?, wide: Dp, high: Dp, name: String, kind: String?, on: Boolean = false, used: String? = null,
    onFocus: () -> Unit, onClick: () -> Unit, picture: @Composable (focused: Boolean) -> Unit,
) = FocusCard(
    Modifier.width(wide).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(12.dp), lifts = false,
    onFocus = { FocusMemory.remember(route, key); onFocus() }, onClick = onClick,
) { focused ->
    // The words keep clear of the highlight round the card.
    Column(Modifier.fillMaxWidth().padding(start = 5.dp, top = 5.dp, end = 5.dp, bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(high).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            picture(focused)
            if (on) Box(Modifier.matchParentSize().border(2.dp, Palette.Mint, RoundedCornerShape(8.dp)))
        }
        Spacer(Modifier.height(4.dp))
        Text(name, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Where a setup is used says more than that it is one.
        (used ?: kind)?.let { Text(it, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelSmall, color = if (used != null) Palette.Mint else Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/**
 * Mix: one setup made of four parts, each from where the player likes. Above, the four parts side by side and what
 * they make; below, a card for each. Up, down and A change the part under the highlight and the result shows at
 * once, here and on the bottom screen. Nothing is kept until X.
 */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.MixView(route: String) {
    val studio = InGameStudio
    val m = studio.mix ?: return
    // Motion joins the slots when there are moves to choose from.
    val slots = 0..3
    val keys = slots.map { "mix:$it" }
    val target = rememberFocusTarget(route, keys)
    val result = remember(m) { studio.mixed() }
    val whole = remember(result) { Whole.of(result) }
    val env = drawnEnv(whole, whole.faces.first())
    val clock = remember { Piece("s-clock", Kinds.CLOCK, 0, 0, 2, 1, "digital") }
    val words = listOf(R.string.bottom_ingame_tab_pieces, R.string.bottom_mix_look, R.string.bottom_look_ground, R.string.bottom_mix_motion)
    @Composable fun part(slot: Int, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(8.dp)).background(env.look.t.background), contentAlignment = Alignment.Center) {
        when (slot) {
            0 -> SetupDrawing(studio.mixSetups[m[0]], Modifier.fillMaxSize())
            1 -> PieceThumb(clock, env, Modifier.fillMaxSize().padding(6.dp))
            2 -> SetupDrawing(result.copy(pages = listOf(Page("mix-empty"))), Modifier.fillMaxSize())
            else -> MovePreview(result.motion?.moveFor("pages") ?: BottomIds.MOVE_CLASSIC, "pages", playing = target == "mix:3", Modifier.fillMaxSize())
        }
    }
    Row(Modifier.weight(0.42f).fillMaxWidth().padding(horizontal = FocusRoomSide).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.04f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        // What the four parts make, as it will show beside a game.
        Box(Modifier.fillMaxHeight().aspectRatio(1240f / 1080f)) { SetupDrawing(result) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(Tx.s(R.string.bottom_mix), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            Text(Tx.s(R.string.bottom_mix_sub), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        // The four parts, small, joined.
        Row(Modifier.fillMaxHeight(0.62f), verticalAlignment = Alignment.CenterVertically) {
            for (slot in slots) {
                if (slot > 0) Text("+", Modifier.padding(horizontal = 5.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Muted)
                part(slot, Modifier.fillMaxHeight().aspectRatio(1240f / 1080f))
            }
        }
    }
    Row(Modifier.weight(0.58f).fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, top = 4.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (slot in slots) {
            val key = "mix:$slot"
            FocusCard(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = FocusRoom / 2).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), lifts = false,
                onFocus = { FocusMemory.remember(route, key) }, onClick = { studio.mixStep(slot, 1); Sounds.select() },
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    part(slot, Modifier.weight(1f).aspectRatio(1240f / 1080f))
                    Spacer(Modifier.height(6.dp))
                    Text(Tx.s(words[slot]), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
                    Text(studio.mixName(slot), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The Y menu of In game, beside what it was opened on: a setup, a piece, a page, or the piece in hand (X). In the app root. */
@Composable
fun InGameMenu() {
    val studio = InGameStudio
    val open = studio.menu != null && studio.open
    val what = rememberLatest(studio.menu)
    PanelGuard(open)
    val close: () -> Unit = { studio.menu = null; Nav.focusTick++ }
    val lines: @Composable () -> MenuSpec? = spec@{
        val kind = what ?: return@spec null
        val route = InGameStudio.ROUTE
        val actions: List<MenuAction>
        val title: String
        val sub: String?
        when (kind) {
            "setup" -> {
                val s = studio.shown
                title = studio.name(s); sub = studio.blurb(s)
                actions = buildList {
                    add(MenuAction("use", Tx.s(R.string.bottom_ingame_use), Glyph.Play, Palette.Mint) { close(); studio.use(s) })
                    add(MenuAction("copy", Tx.s(R.string.bottom_ingame_copy), Glyph.Plus, Palette.Sky) {
                        close()
                        studio.copy(s)?.let { FocusMemory.remember(route, "setup:" + it.id); studio.shown = it; Nav.focusTick++ } ?: Toasts.show(Tx.s(R.string.bottom_ingame_not_saved))
                    })
                    add(MenuAction("for", Tx.s(R.string.bottom_scope_use_for), Glyph.Gamepad, Palette.Lavender) { studio.menu = "scope" })
                    add(MenuAction("mix", Tx.s(R.string.bottom_mix), Glyph.Grid, Palette.Butter) { close(); studio.askFirst("") { studio.openMix(s) } })
                    add(MenuAction("share", Tx.s(R.string.bottom_share_title), Glyph.Share, Palette.Sky) { close(); BottomSharing.open(BottomSharing.setup(s)) })
                    if (!studio.tandems(s)) {
                        add(MenuAction("rename", Tx.s(R.string.bottom_ingame_rename), Glyph.Pencil, Palette.Butter) {
                            close(); TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, studio.name(s)) { t -> studio.rename(s, t) }
                        })
                        add(MenuAction("delete", Tx.s(R.string.bottom_ingame_delete), Glyph.Trash, Palette.Peach) { close(); studio.delete(s) })
                    }
                }
            }
            "scope" -> {
                val s = studio.shown
                title = studio.name(s); sub = Tx.s(R.string.bottom_scope_use_for)
                val info = studio.game
                val scopes = BottomStore.scopes()
                actions = buildList {
                    add(MenuAction("all", Tx.s(R.string.bottom_scope_all), Glyph.Play, Palette.Mint) { close(); studio.use(s) { if (studio.save()) Toasts.show(Tx.s(R.string.studio_saved)) else Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) } })
                    val systems = Libraries.all.orEmpty().filter { l -> l.games.any { io.github.zahakj.tandem.Privacy.canShow(it) } }
                    if (systems.isNotEmpty()) {
                        fun pickSystem(title: String, then: (io.github.zahakj.tandem.PlatformLibrary) -> Unit) = ChoicePicker.open(
                            SettingRow(title, "", Palette.Sky, Glyph.Gamepad, null, options = systems.map { it.platform.id to it.platform.name }, selected = null,
                                pick = { id -> systems.firstOrNull { it.platform.id == id }?.let(then) }) {},
                        )
                        add(MenuAction("system", Tx.s(R.string.bottom_scope_system), Glyph.Gamepad, Palette.Sky) {
                            close(); pickSystem(Tx.s(R.string.bottom_scope_system)) { l -> studio.useFor(s, "system/" + l.platform.id) }
                        })
                        add(MenuAction("game", Tx.s(R.string.bottom_scope_game), Glyph.Play, Palette.Lavender) {
                            close()
                            pickSystem(Tx.s(R.string.bottom_scope_game)) { l ->
                                val games = l.games.filter { io.github.zahakj.tandem.Privacy.canShow(it) }.sortedBy { it.title.lowercase() }
                                // The list of systems closes first; then the games of the one picked.
                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                    ChoicePicker.open(SettingRow(l.platform.name, "", Palette.Lavender, Glyph.Play, null, options = games.map { it.key to it.title }, selected = null, pick = { key -> studio.useFor(s, "game/$key") }) {})
                                }, 350)
                            }
                        })
                    }
                    // What already has a setup of its own can go back to every game's.
                    for (k in scopes.filterValues { it == s.id }.keys.sorted()) add(MenuAction("clear:$k", Tx.s(R.string.bottom_scope_clear, studio.scopeName(k)), Glyph.Back, Palette.Peach) { close(); studio.clearScope(k) })
                }
            }
            "ownmove" -> {
                val id = studio.lookAt.orEmpty()
                val own = BottomStore.move(id)
                title = studio.moveName(Moves.ownId(id)); sub = Tx.s(R.string.bottom_mix_motion)
                actions = if (own == null) emptyList() else listOf(
                    MenuAction("edit", Tx.s(R.string.bottom_mix_change), Glyph.Motion, Palette.Mint) { close(); studio.openMoveMaker(id) },
                    MenuAction("rename", Tx.s(R.string.bottom_ingame_rename), Glyph.Pencil, Palette.Butter) { close(); TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, own.name.orEmpty()) { n -> studio.renameMove(id, n) } },
                    MenuAction("share", Tx.s(R.string.bottom_share_title), Glyph.Share, Palette.Sky) { close(); BottomSharing.open(BottomSharing.move(own, studio.worn)) },
                    MenuAction("delete", Tx.s(R.string.bottom_ingame_delete), Glyph.Trash, Palette.Peach) {
                        close(); Confirm.ask({ Tx.s(R.string.bottom_make_delete, studio.moveName(Moves.ownId(id))) }, { Tx.s(R.string.bottom_move_classic_about) }, { Tx.s(R.string.bottom_ingame_delete) }) { studio.deleteMove(id) }
                    },
                )
            }
            "ownpiece" -> {
                val id = studio.lookAt.orEmpty()
                val own = BottomStore.piece(id)
                title = own?.let(studio::ownName).orEmpty(); sub = Tx.s(R.string.bottom_ingame_tab_pieces)
                actions = if (own == null) emptyList() else listOf(
                    MenuAction("rename", Tx.s(R.string.bottom_ingame_rename), Glyph.Pencil, Palette.Butter) { close(); TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, own.name.orEmpty()) { n -> studio.renameOwn(id, n) } },
                    MenuAction("share", Tx.s(R.string.bottom_share_title), Glyph.Share, Palette.Sky) { close(); BottomSharing.open(BottomSharing.piece(own, studio.worn)) },
                    MenuAction("delete", Tx.s(R.string.bottom_ingame_delete), Glyph.Trash, Palette.Peach) {
                        close(); Confirm.ask({ Tx.s(R.string.bottom_make_delete, studio.ownName(own)) }, { Tx.s(R.string.bottom_make_delete_detail) }, { Tx.s(R.string.bottom_ingame_delete) }) { studio.deleteOwn(id) }
                    },
                )
            }
            "ownlook" -> {
                val id = studio.lookAt.orEmpty()
                val t = BottomStore.theme(id)
                title = t?.name ?: Tx.s(R.string.bottom_look_mine); sub = Tx.s(R.string.bottom_ingame_tab_looks)
                actions = if (t == null) emptyList() else listOf(
                    MenuAction("use", Tx.s(R.string.bottom_ingame_use), Glyph.Play, Palette.Mint) { close(); studio.setTheme(id) },
                    MenuAction("copy", Tx.s(R.string.bottom_ingame_copy), Glyph.Plus, Palette.Sky) { close(); studio.copyLook(id) },
                    MenuAction("rename", Tx.s(R.string.bottom_ingame_rename), Glyph.Pencil, Palette.Butter) { close(); TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, t.name.orEmpty()) { n -> studio.renameLook(id, n) } },
                    MenuAction("share", Tx.s(R.string.bottom_share_title), Glyph.Share, Palette.Sky) { close(); BottomSharing.open(BottomSharing.look(t)) },
                    MenuAction("delete", Tx.s(R.string.bottom_ingame_delete), Glyph.Trash, Palette.Peach) { close(); studio.deleteLook(id) },
                )
            }
            "look" -> {
                val ref = studio.look
                val mine = BottomStore.theme(ref.theme)?.takeIf { BuiltInLooks.of(it.id) == null }
                title = Tx.s(R.string.bottom_ingame_tab_looks); sub = mine?.name
                actions = buildList {
                    add(MenuAction("keep", Tx.s(R.string.bottom_look_keep), Glyph.Save, Palette.Mint) {
                        close(); TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, mine?.name ?: Tx.s(R.string.bottom_look_mine)) { t -> if (!studio.keepLook(t)) Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) }
                    })
                    if (mine != null) add(MenuAction("delete", Tx.s(R.string.bottom_ingame_delete), Glyph.Trash, Palette.Peach) { close(); studio.deleteLook(mine.id) })
                }
            }
            "page" -> {
                title = faceNames(studio.pages).getOrElse(studio.pageAt) { Tx.s(R.string.bottom_ingame_page_n, studio.pageAt + 1) }; sub = Tx.s(R.string.bottom_ingame_page_n, studio.pageAt + 1)
                actions = buildList {
                    add(MenuAction("tidy", Tx.s(R.string.bottom_ingame_tidy), Glyph.Grid, Palette.Mint) { close(); if (studio.tidy()) Sounds.confirm() })
                    if (studio.pageChanged) add(MenuAction("original", Tx.s(R.string.bottom_ingame_original), Glyph.Undo, Palette.Sky) { close(); studio.pageBack(); FocusMemory.remember(route, "page:" + studio.pageAt) })
                    add(MenuAction("rename", Tx.s(R.string.bottom_ingame_rename), Glyph.Pencil, Palette.Butter) {
                        close(); TextEntry.ask({ Tx.s(R.string.bottom_ingame_name_ask) }, studio.pages.getOrNull(studio.pageAt)?.name.orEmpty()) { t -> studio.namePage(t) }
                    })
                    add(MenuAction("add", Tx.s(R.string.bottom_ingame_page_add), Glyph.Plus, Palette.Mint) {
                        close(); if (studio.addPage()) FocusMemory.remember(route, "page:" + studio.pageAt) else Toasts.show(Tx.s(R.string.bottom_ingame_pages_full))
                    })
                    if (studio.pages.size > 1) add(MenuAction("remove", Tx.s(R.string.bottom_ingame_page_remove), Glyph.Trash, Palette.Peach) {
                        close(); studio.removePage(); FocusMemory.remember(route, "page:" + studio.pageAt)
                    })
                }
            }
            else -> {
                val p = (studio.held ?: studio.mark)?.let { id -> studio.page.pieces.firstOrNull { it.id == id } } ?: return@spec null
                title = studio.pieceName(p); sub = Tx.s(R.string.bottom_ingame_size, p.w, p.h)
                actions = buildList {
                    if (studio.held == null) add(MenuAction("move", Tx.s(R.string.bottom_ingame_move), Glyph.Move, Palette.Mint) { close(); studio.pickUp(p.id) })
                    if (studio.makes(p)) add(MenuAction("change", Tx.s(R.string.bottom_mix_change), Glyph.Pencil, Palette.Sky) { close(); studio.changeMade(p.id) })
                    if (PageEdit.styles(studio.page, p).isNotEmpty()) add(MenuAction("style", Tx.s(R.string.bottom_ingame_style), Glyph.Theme, Palette.Butter) { studio.restyle(p.id) })
                    if (studio.pieceChanged(p.id)) add(MenuAction("original", Tx.s(R.string.bottom_ingame_original), Glyph.Undo, Palette.Sky) { close(); studio.pieceBack(p.id) })
                    if (p.kind != Kinds.STICKER) add(MenuAction("group", Tx.s(if (p.group == null) R.string.bottom_group_add else R.string.bottom_group_leave), Glyph.Grid, Palette.Lavender) { close(); studio.group(p.id) })
                    if (p.group != null) add(MenuAction("keepgroup", Tx.s(R.string.bottom_group_keep), Glyph.Save, Palette.Butter) {
                        close()
                        TextEntry.ask({ Tx.s(R.string.bottom_group_keep) }, Tx.s(R.string.bottom_make_group)) { name -> if (studio.keepGroup(p.id, name)) Toasts.show(Tx.s(R.string.bottom_group_kept)) }
                    })
                    add(MenuAction("remove", Tx.s(R.string.bottom_ingame_remove), Glyph.Trash, Palette.Peach) { close(); studio.remove(p.id) })
                    if (studio.held != null) add(MenuAction("cancel", Tx.s(R.string.bottom_ingame_cancel), Glyph.Back, Palette.Muted) { close(); studio.putBack() })
                }
            }
        }
        MenuSpec("ingamemenu:$kind", title, sub, Palette.Mint, actions, aspect = 1240f / 1080f) { }
    }
    // While it goes it keeps the lines it had: what was chosen may have taken one of them away.
    ActionMenuHost(open, onClose = close) { rememberLatest(if (open) lines() else null) }
}

/** The In game row for Settings (Screens, Companion & captures) and Make it yours: what is on, and the door to the picker. */
@Composable
fun inGameRow(): SettingRow {
    val on = remember(BottomStore.revision) { BottomStore.on() }
    return SettingRow(
        Tx.s(R.string.bottom_ingame_title), InGameStudio.name(on), Palette.Mint, Glyph.Grid, Tx.s(R.string.bottom_ingame_row_help), opens = true,
        keywords = "in game bottom screen companion setup pieces tuner monitor clock notes trophies while playing customize layout", en = "In game",
    ) { Nav.go(Route.InGame) }
}
