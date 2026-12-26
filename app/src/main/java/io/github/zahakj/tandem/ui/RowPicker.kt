package io.github.zahakj.tandem.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.ThisWeek
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeRows
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.RowSpec
import io.github.zahakj.tandem.data.SmartRule
import io.github.zahakj.tandem.data.Store

/**
 * Home rows, in the Studio: the rows as they stand on the home, then the hidden ones, then +. L1 and R1 move the one
 * under the highlight, A hides it or shows it, Y changes one of the player's own, + adds one. Each press changes the
 * home at once and is part of the draft like any other option; a row the highlight only passes in + is on the home
 * but never in the draft ([trial]).
 */
internal object RowPicker {
    /** The row this is, by its English label. */
    const val ROW = "Home rows"
    const val ADD = "+"

    enum class Page { Rows, Add, Systems, Collections, Change }

    var page by mutableStateOf(Page.Rows)
        private set

    /** The row under the highlight, by id, or [ADD]. */
    var at by mutableStateOf(ADD)
        private set

    /** The place on a page of picks, or on Change. */
    var pick by mutableIntStateOf(0)
        private set

    /** The row the highlight rests on in + : on the home, after the others, and nowhere else. */
    var trial by mutableStateOf<RowSpec?>(null)
        private set

    /** What the deck is about while a page of this is open; null on the rows themselves. */
    fun heading(): String? = when (page) {
        Page.Rows -> null
        Page.Change -> row()?.let(OwnRows::title)
        else -> Tx.s(R.string.look_homerow_add)
    }

    fun rows(): List<RowSpec> = HomeRows.all(Store.settings.look)

    /** What the home shows: its rows, and the one tried while the Studio has them in hand. */
    fun onHome(): List<RowSpec> {
        val shown = HomeRows.shown(Store.settings.look)
        return if (Studio.rowsHeld) trial?.let { shown + it } ?: shown else shown
    }

    /** The row the home has in view. */
    val shownId: String get() = trial?.id ?: at

    /** The row under the highlight; null on +. */
    fun row(): RowSpec? = rows().firstOrNull { it.id == at }

    fun start() { page = Page.Rows; trial = null; pick = 0; at = rows().first().id }

    /** Let go: whatever was only tried is gone. */
    fun stop() { page = Page.Rows; trial = null }

    private fun put(rows: List<RowSpec>): Boolean {
        val before = rows()
        if (rows == before) return false
        Store.updateSettings { it.copy(look = HomeRows.put(it.look, rows)) }
        return true
    }

    fun go(id: String) { page = Page.Rows; trial = null; at = id }

    // --- What can be added ---------------------------------------------------------------------------------------

    /** A tile of +: a row to add, or a page or the rule form to open. */
    class Pick(val key: String, val title: String, val glyph: Glyph, val color: Color, val of: String? = null, val count: Int? = null, val opens: Page? = null)

    private val Ready = listOf(Collections.BACKLOG, Collections.PLAYING, Collections.BEATEN, "added", "unplayed", "fav")
    const val RULE = "rule"

    private fun collection(id: String): Pick? = Collections.byId(id)?.let { c -> Pick(id, c.title, OwnRows.glyph(id), c.color, of = id, count = c.games.count { Privacy.canShow(it) }) }

    fun picks(): List<Pick> = when (page) {
        Page.Add -> Ready.mapNotNull(::collection) + listOf(
            Pick("systems", Tx.s(R.string.look_homerow_system), Glyph.Gamepad, Palette.Peach, opens = Page.Systems),
            Pick("collections", Tx.s(R.string.look_homerow_collection), Glyph.Layers, Palette.Sky, opens = Page.Collections),
            Pick(RULE, Tx.s(R.string.look_homerow_rule), Glyph.Sliders, Palette.Mint),
        )
        Page.Systems -> Libraries.all.orEmpty().mapNotNull { lib ->
            val id = lib.platform.id
            val n = if (Privacy.canShowFolder(id, null)) Collections.visible(lib.games).size else 0
            if (n == 0) null else Pick("s:$id", lib.platform.name, Glyph.Gamepad, SystemColors.of(id), of = "s:$id", count = n)
        }
        Page.Collections -> {
            val own = OwnStore.data.statuses.map { it.id }
            val folders = IconGridStore.config.folders.filter { it.rule != null && Privacy.canShowHomeFolder(it) }.map { Collections.SMART + it.id }
            val genres = Collections.genres().keys.map { "genre:$it" }
            (listOf("most") + listOfNotNull(ThisWeek.ID.takeIf { ThisWeek.collection() != null }) + own + folders + genres).mapNotNull(::collection)
        }
        else -> emptyList()
    }

    /** A row like this one is on the list already. */
    fun has(p: Pick): Boolean = p.of != null && rows().any { it.of == p.of }

    /** The highlight has rested on a pick: it stands on the home. */
    fun tryPick() {
        val p = picks().getOrNull(pick)
        val rows = rows()
        trial = if (p?.of == null || has(p) || rows.size >= HomeRows.MAX) null else RowSpec(HomeRows.newId(rows), of = p.of)
    }

    // --- Changing one of the player's own ------------------------------------------------------------------------

    enum class Field { Name, Rules, Sort, Most, Remove }

    /** What this row has to change: a rule row its rules, any other its order. */
    fun fields(): List<Field> = row()?.takeIf { it.own }?.let { r -> Field.entries - (if (r.rule != null) Field.Sort else Field.Rules) }.orEmpty()

    fun title(f: Field): String = Tx.s(
        when (f) {
            Field.Name -> R.string.look_homerow_name
            Field.Rules -> R.string.look_homerow_rules
            Field.Sort -> R.string.look_homerow_sort
            Field.Most -> R.string.look_homerow_most
            Field.Remove -> R.string.look_homerow_remove
        },
    )

    fun value(f: Field): String {
        val r = row() ?: return ""
        return when (f) {
            Field.Name -> OwnRows.title(r)
            Field.Rules -> r.rule?.let(SmartFolders::describe).orEmpty()
            Field.Sort -> if (r.sort.isEmpty()) Tx.s(R.string.look_homerow_sort_own) else SmartRule.sortLabel(r.sort)
            Field.Most -> Tx.p(R.plurals.home_games_count, r.most)
            Field.Remove -> ""
        }
    }

    /** Left and Right on Sort and How many; false at an end, or where there is nothing to turn. */
    private fun turn(by: Int): Boolean {
        val r = row() ?: return false
        fun <T> next(list: List<T>, now: T): T = list[(list.indexOf(now).coerceAtLeast(0) + by).coerceIn(0, list.lastIndex)]
        return when (fields().getOrNull(pick)) {
            Field.Sort -> put(HomeRows.changed(rows(), r.id) { it.copy(sort = next(listOf("") + SmartRule.SORTS, it.sort)) })
            Field.Most -> put(HomeRows.changed(rows(), r.id) { it.copy(most = next(HomeRows.MOSTS, it.most)) })
            else -> false
        }
    }

    /** Whether the field under the highlight turns with Left and Right rather than opening with A. */
    val turns: Boolean get() = page == Page.Change && fields().getOrNull(pick).let { it == Field.Sort || it == Field.Most }

    private fun pressField() {
        val r = row() ?: return
        when (fields().getOrNull(pick)) {
            Field.Name -> TextEntry.ask({ Tx.s(R.string.look_homerow_name) }, r.name.ifEmpty { OwnRows.title(r).take(HomeRows.NAME_MAX) }) { typed ->
                // Left as it was offered, the row goes on being called what it holds.
                val name = OwnStatus.tidy(typed).take(HomeRows.NAME_MAX).takeIf { it != OwnRows.title(r.copy(name = "")) }.orEmpty()
                if (put(HomeRows.changed(rows(), r.id) { it.copy(name = name) })) Studio.noteRows()
            }
            Field.Rules -> r.rule?.let { rule ->
                SmartFolderForm.openRow(r.id, OwnRows.title(r), rule) { name, now ->
                    val own = name.takeIf { it != SmartFolders.describe(now) && it != SmartFolders.describe(rule) }.orEmpty().take(HomeRows.NAME_MAX)
                    if (put(HomeRows.changed(rows(), r.id) { it.copy(rule = now, name = own) })) Studio.noteRows()
                }
            }
            Field.Remove -> {
                val rows = rows()
                val next = HomeRows.removed(rows, r.id)
                if (!put(next)) { Sounds.error(); return }
                at = next[rows.indexOf(r).coerceIn(0, next.lastIndex)].id
                page = Page.Rows
            }
            else -> { if (!turn(1)) Sounds.error() else Sounds.toggle(); return }
        }
        Sounds.select()
    }

    // --- Buttons -------------------------------------------------------------------------------------------------

    /** The D-pad: along the rows or down them, it is one line either way; over a page of picks, a grid. */
    /** The highlight on the pick at [i], as a touch on a page mark puts it. */
    fun show(i: Int) { val next = i.coerceIn(0, (picks().size - 1).coerceAtLeast(0)); if (next != pick) { pick = next; trial = null; Sounds.move() } }

    fun pad(dx: Int, dy: Int) {
        when (page) {
            Page.Rows -> {
                val ids = rows().map { it.id } + ADD
                val next = ids[(ids.indexOf(at).coerceAtLeast(0) + (if (dx != 0) dx else dy)).coerceIn(0, ids.lastIndex)]
                if (next != at) { at = next; Sounds.move() }
            }
            Page.Change -> if (dy != 0) {
                val next = (pick + dy).coerceIn(0, (fields().size - 1).coerceAtLeast(0))
                if (next != pick) { pick = next; Sounds.move() }
            } else if (turn(dx)) { Sounds.toggle(); Studio.noteRows() }
            else -> {
                val next = StudioPlan.moveKnob(pick, picks().size, dx, dy)
                if (next != pick) { pick = next; trial = null; Sounds.move() }
            }
        }
    }

    fun move(by: Int) {
        if (page == Page.Rows && put(HomeRows.moved(rows(), at, by))) { Sounds.move(); Studio.noteRows() } else Sounds.error()
    }

    fun a() {
        when (page) {
            Page.Rows -> {
                if (at == ADD) {
                    if (rows().size >= HomeRows.MAX) { Sounds.error(); Toasts.show(Tx.s(R.string.look_homerow_full)); return }
                    openPage(Page.Add); Sounds.select(); return
                }
                if (put(HomeRows.toggled(rows(), at))) Sounds.toggle(row()?.hidden == false) else Sounds.error()
            }
            Page.Change -> pressField()
            else -> pressPick()
        }
        Studio.noteRows()
    }

    private fun openPage(p: Page) { page = p; pick = 0; trial = null }

    private fun pressPick() {
        val p = picks().getOrNull(pick) ?: return
        val rows = rows()
        when {
            p.opens != null -> { openPage(p.opens); Sounds.select() }
            p.key == RULE -> {
                Sounds.select()
                val id = HomeRows.newId(rows)
                val name = Tx.s(R.string.look_homerow_own)
                SmartFolderForm.openRow(id, name, SmartRule()) { typed, rule -> add(RowSpec(id, rule = rule, name = typed.takeIf { it != name }.orEmpty().take(HomeRows.NAME_MAX))) }
            }
            // One like it is there: the highlight goes to it.
            has(p) -> { go(rows.first { it.of == p.of }.id); Sounds.select() }
            else -> add(RowSpec(HomeRows.newId(rows), of = p.of.orEmpty()))
        }
    }

    private fun add(row: RowSpec) {
        if (!put(HomeRows.added(rows(), row))) { Sounds.error(); return }
        go(row.id)
        Sounds.confirm()
        Studio.noteRows()
    }

    /** B: a page back. False on the rows themselves, where B is done. */
    fun back(): Boolean {
        when (page) {
            Page.Rows -> return false
            Page.Systems, Page.Collections -> { val from = page; openPage(Page.Add); pick = picks().indexOfFirst { it.opens == from }.coerceAtLeast(0) }
            Page.Add, Page.Change -> { page = Page.Rows; trial = null }
        }
        Sounds.back()
        return true
    }

    /** Y: the row's own page, for one of the player's. */
    fun change() {
        if (page == Page.Rows && row()?.own == true) { openPage(Page.Change); Sounds.select() } else Sounds.error()
    }

    // --- Touch ---------------------------------------------------------------------------------------------------

    fun tapRow(id: String) { if (at == id && page == Page.Rows) a() else { go(id); if (id == ADD) a() else Sounds.move() } }

    fun tapPick(i: Int) { if (pick == i) a() else { pick = i; trial = null; Sounds.move() } }
}
