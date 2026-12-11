package io.github.zahakj.tandem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    }
}
