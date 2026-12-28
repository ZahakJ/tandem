package io.github.zahakj.tandem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.monitor.Grid
import io.github.zahakj.tandem.monitor.Pad
import io.github.zahakj.tandem.monitor.Spot

/*
 * The companion with the controller (held up by the middle button, CompanionPanel): a highlight that moves over what
 * the companion shows, as the Monitor's does (monitor/HubNav.kt). Its rows, top to bottom: the game's header (Close
 * game), this game's tiles (the Monitor first), the app row (with All apps and Choose at its end), the quick strip at the foot. D-pad
 * one item, A
 * presses it, Y the highlighted thing's options (the game's header: Close game; the app row: choose its apps). Pure, so
 * the moves are tested (CompanionNavTest); what a press does is the activity's.
 */

/** A tool on the companion. */
enum class CompanionTool { Screenshot, Clip, Notes, Manual, Achievements, Deck, GameScreen }

/** Something the companion's highlight can be on. */
sealed interface CompanionItem {
    data object CloseGame : CompanionItem
    data object Monitor : CompanionItem
    data class Tool(val tool: CompanionTool) : CompanionItem
    data class App(val pkg: String) : CompanionItem
    data object AllApps : CompanionItem
    /** Choose the app row's apps. */
    data object EditApps : CompanionItem
    /** The quick strip's levels: [what] 0 brightness, 1 volume (they open the Monitor's Controls). */
    data class Level(val what: Int) : CompanionItem
    data object Wifi : CompanionItem
    /** One of the device's switches on a page of squares (the Monitor's chips: refresh rate, performance, fan), by its place. */
    data class Chip(val n: Int) : CompanionItem

    /** On the app row (Y chooses its apps there). */
    val onAppRow: Boolean get() = this is App || this == AllApps || this == EditApps
}

class CompanionNav {
    /** What the companion shows, row by row (set by the screen as it draws). */
    var rows by mutableStateOf<List<List<CompanionItem>>>(emptyList())
        private set
    var spot by mutableStateOf(Spot(0, 0))
        private set

    /** The screen's rows changed (an app added, the manual found): the highlight stays on its item when it can. */
    fun show(next: List<List<CompanionItem>>) {
        if (next == rows) return
        val was = at().takeUnless { homing }
        rows = next
        if (homing) { home(); return }
        spot = was?.let(::locate) ?: Grid(next.map { it.size }).clamp(spot)
    }

    /** [home] was asked before there was anything to show: it lands once there is. */
    private var homing = false

    fun at(): CompanionItem? = rows.getOrNull(spot.row)?.getOrNull(spot.col)

    /** Where the highlight starts: the Monitor, first of this game's tiles (the middle of the screen). */
    fun home() {
        homing = rows.isEmpty()
        spot = rows.indexOfFirst { r -> r.any { it == CompanionItem.Monitor } }.takeIf { it >= 0 }?.let { Spot(it, 0) }
            ?: Grid(rows.map { it.size }).clamp(Spot(0, 0))
    }

    /** Every row is filled edge to edge, so up and down land on the tile whose middle is nearest (the Grid's way). */
    fun move(p: Pad, rtl: Boolean) { spot = Grid(rows.map { it.size }).move(spot, p, rtl) }

    /** Puts the highlight on [i] (a tap does that too). */
    fun put(i: CompanionItem) { locate(i)?.let { spot = it } }

    private fun locate(i: CompanionItem): Spot? {
        rows.forEachIndexed { r, row -> row.indexOf(i).takeIf { it >= 0 }?.let { return Spot(r, it) } }
        return null
    }

    companion object {
        const val TOOLS_PER_ROW = 5

        /** What a buttons piece of [w] by [h] squares holds of [all]: a square each. */
        fun fit(all: List<CompanionItem>, w: Int, h: Int): List<CompanionItem> = all.take(w * h)

        /** The app row in a piece of [n] squares: as many apps as leave room for All apps and Choose. */
        fun appItems(apps: List<String>, n: Int): List<CompanionItem> =
            apps.take((n - 2).coerceAtLeast(0)).map { CompanionItem.App(it) } + listOf(CompanionItem.AllApps, CompanionItem.EditApps).take(n)

        /** What can be pressed in [p] on a page of squares, from its start. */
        fun items(p: io.github.zahakj.tandem.bottom.Piece, canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, chips: Int): List<CompanionItem> = when (p.kind) {
            Kinds.TITLE -> if (canClose && Kinds.closesGame(p)) listOf(CompanionItem.CloseGame) else emptyList()
            Kinds.BUTTONS -> when (p.dial("set")) {
                "game" -> fit(listOf<CompanionItem>(CompanionItem.Monitor) + tools.map { CompanionItem.Tool(it) }, p.w, p.h)
                "apps" -> appItems(apps, p.w * p.h)
                "levels" -> listOf(CompanionItem.Level(0), CompanionItem.Level(1), CompanionItem.Wifi)
                "chips" -> List(chips) { CompanionItem.Chip(it) }
                "close" -> if (canClose) listOf(CompanionItem.CloseGame) else emptyList()
                else -> emptyList()
            }
            Kinds.FRAMES, Kinds.GRAPH, Kinds.READINGS, Kinds.PIP -> listOf(CompanionItem.Monitor)
            Kinds.NOTES -> if (CompanionTool.Notes in tools) listOf(CompanionItem.Tool(CompanionTool.Notes)) else emptyList()
            Kinds.TROPHIES -> if (CompanionTool.Achievements in tools) listOf(CompanionItem.Tool(CompanionTool.Achievements)) else emptyList()
            else -> emptyList()
        }

        /**
         * The rows of a page of squares: its pieces by their top square, each row from the start. Something a page
         * offers twice (the Monitor from the graph and from the dial) is one stop, at the first.
         */
        fun squares(page: Page, canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, chips: Int): List<List<CompanionItem>> {
            val seen = HashSet<CompanionItem>()
            return page.rows().map { row -> row.flatMap { items(it, canClose, tools, apps, chips) }.filter(seen::add) }.filter { it.isNotEmpty() }
        }

        /**
         * This game's tiles, the Monitor first, in lines of at most [TOOLS_PER_ROW], shared out evenly (seven are four
         * and three, never five and two), each line filled edge to edge as it is drawn.
         */
        fun toolLines(tools: List<CompanionTool>): List<List<CompanionItem>> {
            val items = listOf<CompanionItem>(CompanionItem.Monitor) + tools.map { CompanionItem.Tool(it) }
            val lines = (items.size + TOOLS_PER_ROW - 1) / TOOLS_PER_ROW
            val per = (items.size + lines - 1) / lines
            return items.chunked(per)
        }

        /** The rows for what is shown: Close game (when offered), this game's tiles, the app row, the quick buttons. */
        fun rows(canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, levels: Boolean = true): List<List<CompanionItem>> = buildList {
            if (canClose) add(listOf(CompanionItem.CloseGame))
            addAll(toolLines(tools))
            add(apps.map { CompanionItem.App(it) } + CompanionItem.AllApps + CompanionItem.EditApps)
            if (levels) add(listOf(CompanionItem.Level(0), CompanionItem.Level(1), CompanionItem.Wifi))
        }

        /**
         * The rows for [page] as it is drawn, piece by piece from the top: the title's Close game (when offered), this
         * game's tiles, the app row, the levels. A piece that holds nothing to press adds no row.
         */
        fun rows(page: Page, canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, chips: Int = 0): List<List<CompanionItem>> = buildList {
            if (!page.classic) { addAll(squares(page, canClose, tools, apps, chips)); return@buildList }
            for (p in page.rows().flatten()) when (p.kind) {
                Kinds.TITLE -> if (canClose && Kinds.closesGame(p)) add(listOf(CompanionItem.CloseGame))
                Kinds.BUTTONS -> when (p.dial("set")) {
                    "game" -> addAll(toolLines(tools))
                    "apps" -> add(apps.map { CompanionItem.App(it) } + CompanionItem.AllApps + CompanionItem.EditApps)
                    "levels" -> add(listOf(CompanionItem.Level(0), CompanionItem.Level(1), CompanionItem.Wifi))
                }
            }
        }
    }
}
