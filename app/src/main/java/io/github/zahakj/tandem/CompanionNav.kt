package io.github.zahakj.tandem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.OpenStyle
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
    /** With no game running: the last game again. */
    data object Continue : CompanionItem
    /** Under a Monitor of one's own: Controls, and which screens show the game. */
    data object Controls : CompanionItem
    data object Screens : CompanionItem
    /** With no game running: one of the games played lately, by its key. */
    data class Game(val key: String) : CompanionItem

    /** The player's own music: what to do with it (ui/MusicPiece.kt). */
    data class Music(val what: MusicDo) : CompanionItem

    /** On the app row (Y chooses its apps there). */
    val onAppRow: Boolean get() = this is App || this == AllApps || this == EditApps
}

/**
 * What the music line and the music piece can be pressed for. [Start]: nothing is on, the last album goes on. [Game] is the
 * game's own level beside the music, [Only] "Only my music": both only where a game's sound can be set (music/GameMix.kt).
 * [Access]: in their place on the music page, that they need the handheld's own device access (ui/AccessWins.kt).
 */
enum class MusicDo {
    Open, Previous, Toggle, Next, Level, Game, Only, Access, Start;

    /** Set with left and right. */
    val slides: Boolean get() = this == Level || this == Game
}

class CompanionNav {
    /** What the companion shows, row by row (set by the screen as it draws). */
    var rows by mutableStateOf<List<List<CompanionItem>>>(emptyList())
        private set
    var spot by mutableStateOf(Spot(0, 0))
        private set

    /** The rows are a list (the game's page): up and down land on a row's first item, and the highlight starts on the first thing to do. */
    private var listed = false

    private var onPage: String? = null

    /** The screen's rows changed (an app added, the manual found): the highlight stays on its item when it can. */
    fun show(next: List<List<CompanionItem>>, list: Boolean = false, page: String? = null) {
        listed = list
        // Another page without boxes: from its first thing to do, not from wherever the last one's row falls on it.
        val turned = list && page != onPage && onPage != null
        onPage = page
        if (next == rows) return
        val was = at().takeUnless { homing }
        rows = next
        if (homing || turned) { home(); return }
        spot = was?.let(::locate) ?: Grid(next.map { it.size }).clamp(spot)
    }

    /** [home] was asked before there was anything to show: it lands once there is. */
    private var homing = false

    fun at(): CompanionItem? = rows.getOrNull(spot.row)?.getOrNull(spot.col)

    /** Where the highlight starts: the Monitor, first of this game's tiles (the middle of the screen). */
    fun home() {
        homing = rows.isEmpty()
        // The header's own (the Monitor, or Close game where no page has it) is never where it starts.
        if (listed && rows.size > 1) { spot = Spot(rows.indexOfFirst { it != HEAD_MONITOR && it != HEAD_CLOSE }.coerceAtLeast(0), 0); return }
        spot = rows.indexOfFirst { r -> r.any { it == CompanionItem.Monitor } }.takeIf { it >= 0 }?.let { Spot(it, 0) }
            ?: Grid(rows.map { it.size }).clamp(Spot(0, 0))
    }

    /** Every row is filled edge to edge, so up and down land on the tile whose middle is nearest (the Grid's way). */
    fun move(p: Pad, rtl: Boolean) {
        val to = Grid(rows.map { it.size }).move(spot, p, rtl)
        spot = if (listed && to.row != spot.row) to.copy(col = 0) else to
    }

    /** Left or right on a level of the game's page sets it: by how much, or null where the press moves the highlight. */
    fun slides(p: Pad, rtl: Boolean): Int? {
        val level = listed && at() is CompanionItem.Level || (at() as? CompanionItem.Music)?.what?.slides == true
        if (!level || (p != Pad.Left && p != Pad.Right)) return null
        return if ((p == Pad.Right) != rtl) 1 else -1
    }

    /** Puts the highlight on [i] (a tap does that too). */
    fun put(i: CompanionItem) { locate(i)?.let { spot = it } }

    private fun locate(i: CompanionItem): Spot? {
        rows.forEachIndexed { r, row -> row.indexOf(i).takeIf { it >= 0 }?.let { return Spot(r, it) } }
        return null
    }

    companion object {
        const val TOOLS_PER_ROW = 5
        private val HEAD_MONITOR = listOf(CompanionItem.Monitor)
        private val HEAD_CLOSE = listOf(CompanionItem.CloseGame)
        /** The apps of one's own beside All apps on the game's page. */
        const val LIST_APPS = 3
        /** How many squares wide a list is that has them. */
        const val APPS_WIDE = 4
        /** The games played lately on the page with no game running. */
        const val IDLE_GAMES = 4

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
            Kinds.MUSIC -> music(p.w, p.h).map { CompanionItem.Music(it) }
            Kinds.TROPHIES -> if (CompanionTool.Achievements in tools) listOf(CompanionItem.Tool(CompanionTool.Achievements)) else emptyList()
            else -> emptyList()
        }

        /**
         * The rows of a page of squares: its pieces by their top square, each row from the start. Something a page
         * offers twice (the Monitor from the graph and from the dial) is one stop, at the first.
         */
        fun squares(page: Page, canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, chips: Int): List<List<CompanionItem>> {
            val seen = HashSet<CompanionItem>()
            return page.rows().flatMap { row -> steps(row.flatMap { items(it, canClose, tools, apps, chips) }.filter(seen::add)) }.filter { it.isNotEmpty() }
        }

        /** [all] in one line, but the music's levels a step each under it: left and right are for setting them. */
        private fun steps(all: List<CompanionItem>): List<List<CompanionItem>> {
            val own = listOf(MusicDo.Level, MusicDo.Game, MusicDo.Only).map { CompanionItem.Music(it) }
            return listOf(all - own.toSet()) + own.filter { it in all }.map { listOf(it) }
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
         * The game's page: the Monitor in its corner, the two captures side by side, then a row each for the other tools, the
         * apps (All apps, then the first few) and Close game, and the levels at the foot.
         */
        fun list(canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, music: List<CompanionItem> = emptyList()): List<List<CompanionItem>> = buildList {
            add(listOf(CompanionItem.Monitor))
            val captures = tools.filter { it == CompanionTool.Screenshot || it == CompanionTool.Clip }
            if (captures.isNotEmpty()) add(captures.map { CompanionItem.Tool(it) })
            tools.filter { it !in captures }.mapTo(this) { listOf(CompanionItem.Tool(it)) }
            add(listOf<CompanionItem>(CompanionItem.AllApps) + apps.take(LIST_APPS).map { CompanionItem.App(it) })
            if (canClose) add(listOf(CompanionItem.CloseGame))
            if (music.isNotEmpty()) add(music)
            addAll(LEVEL_ROWS)
        }

        /** What is on a music piece of [w] by [h] squares: as [io.github.zahakj.tandem.ui.MusicSize] draws it. */
        fun music(w: Int, h: Int): List<MusicDo> {
            val album = io.github.zahakj.tandem.music.Album
            if (!album.on) return listOf(MusicDo.Start)
            return when (io.github.zahakj.tandem.ui.MusicSize.of(w, h)) {
                io.github.zahakj.tandem.ui.MusicSize.Tile -> listOf(MusicDo.Open, MusicDo.Toggle)
                io.github.zahakj.tandem.ui.MusicSize.Row -> listOf(MusicDo.Open) + played(MusicDo.Toggle, MusicDo.Next)
                io.github.zahakj.tandem.ui.MusicSize.Middle -> listOf(MusicDo.Open) + played(MusicDo.Previous, MusicDo.Toggle, MusicDo.Next)
                io.github.zahakj.tandem.ui.MusicSize.Large -> listOf(MusicDo.Open) + played(MusicDo.Previous, MusicDo.Toggle, MusicDo.Next) + levels(h, io.github.zahakj.tandem.music.GameMix.offered)
            }
        }

        /** The levels on a music piece [h] squares high; [game]: the game's can be set. Three squares hold the two levels, four also the choice. */
        fun levels(h: Int, game: Boolean): List<MusicDo> = listOfNotNull(MusicDo.Level, MusicDo.Game.takeIf { game }, MusicDo.Only.takeIf { game && h >= 4 })

        /** The player's buttons from the start side on. They stand the same way round in every language, as on any player. */
        private fun played(vararg d: MusicDo, rtl: Boolean = inRtl): List<MusicDo> = if (rtl) d.reversed() else d.toList()
        private val inRtl: Boolean get() = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

        /** The game page's music line, over its levels: none for somebody who never put music on. */
        fun musicLine(on: Boolean, last: Boolean, rtl: Boolean = inRtl): List<CompanionItem> = when {
            on -> listOf(MusicDo.Open) + played(MusicDo.Toggle, MusicDo.Next, rtl = rtl)
            last -> listOf(MusicDo.Start)
            else -> emptyList()
        }.map { CompanionItem.Music(it) }

        /** The levels, a step down each although they are drawn side by side: left and right are for setting them. */
        private val LEVEL_ROWS = listOf(CompanionItem.Level(0), CompanionItem.Level(1), CompanionItem.Wifi).map { listOf(it) }

        /** The same page with no game running: Continue when there is a last game, its achievements, the apps, the games played lately in one line, the levels. */
        fun idle(last: Boolean, achievements: Boolean, apps: List<String>, recent: List<String>, music: List<CompanionItem> = emptyList()): List<List<CompanionItem>> = buildList {
            add(listOf(CompanionItem.Monitor))
            if (last) add(listOf(CompanionItem.Continue))
            if (last && achievements) add(listOf(CompanionItem.Tool(CompanionTool.Achievements)))
            add(listOf<CompanionItem>(CompanionItem.AllApps) + apps.take(LIST_APPS).map { CompanionItem.App(it) })
            if (recent.isNotEmpty()) add(recent.take(IDLE_GAMES).map { CompanionItem.Game(it) })
            if (music.isNotEmpty()) add(music)
            addAll(LEVEL_ROWS)
        }

        /** Under a Monitor of one's own. [screens]: the device can change which screens show the game. */
        fun bar(screens: Boolean): List<CompanionItem> = listOfNotNull(CompanionItem.Controls, CompanionItem.Screens.takeIf { screens })

        /** Whether the music's line stands over the levels of [page]: where they are lines, and no piece of its own has the music. */
        fun sings(page: Page): Boolean = page.pieces.any { it.kind == Kinds.BUTTONS && it.style == OpenStyle.LINES } && page.pieces.none { it.kind == Kinds.MUSIC }

        /** Whether [page] shows how the game runs itself: its header then has no way to the Monitor. */
        fun measures(page: Page): Boolean = page.pieces.any { it.kind == Kinds.FRAMES || it.kind == Kinds.GRAPH }

        /** Which of [all] ([list] or [idle]) the buttons piece [p] of a page without boxes holds. */
        fun <T> part(p: io.github.zahakj.tandem.bottom.Piece, all: List<T>, lead: T?, first: (T) -> CompanionItem?): List<T> = if (p.kind != Kinds.BUTTONS) emptyList() else when (p.dial("set")) {
            "game" -> when (p.dial("part")) { "captures" -> listOfNotNull(lead); "rest" -> all.filter { it != lead }; else -> all }
            "apps" -> all.filter { first(it) == CompanionItem.AllApps }
            "close" -> all.filter { first(it) == CompanionItem.CloseGame }
            else -> emptyList()
        }

        /** Whether [row] is the first thing to do: the captures, or Continue with no game running. */
        fun leads(row: List<CompanionItem>): Boolean = row.isNotEmpty() && (row[0] == CompanionItem.Continue || row.all { (it as? CompanionItem.Tool)?.tool.let { t -> t == CompanionTool.Screenshot || t == CompanionTool.Clip } })

        /**
         * The rows of a page without boxes, piece by piece from the top, out of [all] there is to do ([list], or [idle]
         * with no game running). Pieces side by side are gone through line by line, so left and right lead from one to the
         * other. What two pieces hold alike is one stop, at the first. [close]: Close game is in the header, as nothing else has it.
         */
        fun open(page: Page, all: List<List<CompanionItem>>, canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, chips: Int = 0, screens: Boolean = false, close: Boolean = false): List<List<CompanionItem>> {
            val seen = HashSet<CompanionItem>()
            // What is on has its line with the levels; to put music on is a row like the others.
            val song = all.filter { it.firstOrNull() == CompanionItem.Music(MusicDo.Open) }
            val todo = all.filter { it.firstOrNull() != CompanionItem.Monitor && it !in LEVEL_ROWS && it !in song }
            val lead = todo.firstOrNull()?.takeIf(::leads)
            fun across(p: io.github.zahakj.tandem.bottom.Piece) = (p.w / 2).coerceAtLeast(1)
            fun rowsOf(p: io.github.zahakj.tandem.bottom.Piece): List<List<CompanionItem>> = when {
                !OpenStyle.has(p) -> steps(items(p, canClose, tools, apps, chips))
                p.kind != Kinds.BUTTONS -> emptyList()
                p.dial("set") == "levels" -> if (sings(page)) song + LEVEL_ROWS else LEVEL_ROWS
                p.dial("set") == "chips" -> List(chips) { CompanionItem.Chip(it) }.chunked(across(p))
                p.dial("set") == "bar" -> listOf(bar(screens))
                p.style == OpenStyle.WIDE -> part(p, todo, lead) { it.firstOrNull() }.filterNot { it.firstOrNull() is CompanionItem.Game }.flatMap { r -> r.filterNot { it is CompanionItem.App } }.chunked(across(p))
                // The games played lately stand under the page's own list.
                else -> part(p, todo, lead) { it.firstOrNull() }.filter { p.dial("part") == "rest" || it.firstOrNull() !is CompanionItem.Game }
                    .map { r -> if (p.w < APPS_WIDE) r.filterNot { it is CompanionItem.App } else r }
            }
            return buildList {
                if (!measures(page)) add(listOf(CompanionItem.Monitor))
                if (close) add(listOf(CompanionItem.CloseGame))
                for (row in page.rows()) {
                    val each = row.map(::rowsOf)
                    for (i in 0 until (each.maxOfOrNull { it.size } ?: 0)) add(each.flatMap { it.getOrNull(i).orEmpty() })
                }
            }.map { r -> r.filter(seen::add) }.filter { it.isNotEmpty() }
        }

        /**
         * The rows for [page] as it is drawn, piece by piece from the top: the title's Close game (when offered), this
         * game's tiles, the app row, the levels. A piece that holds nothing to press adds no row.
         */
        fun rows(page: Page, canClose: Boolean, tools: List<CompanionTool>, apps: List<String>, chips: Int = 0, music: List<CompanionItem> = emptyList()): List<List<CompanionItem>> = buildList {
            if (page.fits) { addAll(open(page, list(canClose, tools, apps, music), canClose, tools, apps, chips)); return@buildList }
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

/** Lets one start through and not another within [GAP_MS] of it: two quick presses are one wish. */
class StartOnce {
    private var at: Long? = null
    fun allows(now: Long): Boolean {
        if (at?.let { now - it < GAP_MS } == true) return false
        at = now
        return true
    }
    companion object { const val GAP_MS = 1_500L }
}
