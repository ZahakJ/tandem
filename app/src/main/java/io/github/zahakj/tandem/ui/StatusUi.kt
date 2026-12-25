package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlayStatus
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.everyStatus
import io.github.zahakj.tandem.data.playStatus
import io.github.zahakj.tandem.data.shownStatus

/*
 * A game's status on screen: its colour and mark, the Status page of the Y menus, and setting it with Undo.
 */

val PlayStatus.color: Color
    get() = when (this) {
        is OwnStatus -> ownColor(tint)
        GameStatus.Backlog -> Palette.Sky
        GameStatus.Playing -> Palette.Mint
        GameStatus.Finished -> Palette.Butter
        GameStatus.Completed -> Palette.Peach
        GameStatus.Shelved -> Palette.Muted
        GameStatus.Endless -> Palette.Lavender
    }

/**
 * A colour a player's own status can have: one of [OwnStatus.COLORS] in the theme's shade of it, or their own
 * (#RRGGBB), moved toward the theme's text just as far as it must to be read on its cards. Anything else is the first.
 */
fun ownColor(id: String): Color = OwnStatus.custom(id)?.let { parseColor(it) }?.let { Palette.readable(it) } ?: when (id) {
    "butter" -> Palette.Butter
    "mint" -> Palette.Mint
    "sky" -> Palette.Sky
    "lavender" -> Palette.Lavender
    "muted" -> Palette.Muted
    else -> Palette.Peach
}

/** A one-character mark for chips and tile badges. */
val PlayStatus.mark: String
    get() = when (this) {
        is OwnStatus -> OwnStatus.ICONS.let { all -> (all.firstOrNull { it.first == icon } ?: all.first()).second }
        GameStatus.Backlog -> "☰"
        GameStatus.Playing -> "▶"
        GameStatus.Finished -> "✓"
        GameStatus.Completed -> "★"
        GameStatus.Shelved -> "❚❚"
        GameStatus.Endless -> "∞"
    }

/** "✓ Finished". */
val PlayStatus.chip: String get() = "$mark $label"

object StatusUi {
    /** The Status page's title, which is also its name in the menu. */
    private val page: String get() = Tx.s(R.string.screens_status)

    /** Opens the Status page of the Y menu at [routeKey] with the highlight on [g]'s status. */
    fun focusPage(routeKey: String, g: Game) = FocusMemory.remember("$routeKey:page:$page", "st:" + currentRow(g))

    /** The Status page's row for what [g] has now: a status's id, "unknown" for one Tandem doesn't know, or "none". */
    fun currentRow(g: Game): String = g.meta.shownStatus?.id ?: if (g.meta.status != null) "unknown" else "none"

    /** The game whose Status page is open in the game menu (Overlays.kt), or null. */
    var pageFor by mutableStateOf<String?>(null)

    /** Sets [g]'s status to [to] (null: none), says so, and offers Undo. */
    fun set(g: Game, to: PlayStatus?) {
        val before = g.meta
        if (before.status == to?.id) return
        Store.update(g.key) { GameStatus.set(it, to, System.currentTimeMillis()) }
        if (to?.beaten == true) Sounds.favorite() else Sounds.toggle(to != null)
        val said = when (to) {
            null -> Tx.s(R.string.screens_status_cleared)
            GameStatus.Finished -> Tx.s(R.string.screens_status_finished, g.title)
            GameStatus.Completed -> Tx.s(R.string.screens_status_completed, g.title)
            else -> Tx.s(R.string.screens_status_set, g.title, to.label)
        }
        // Undo puts back exactly what was there, the first-finished date included.
        Undo.offer(said) { Store.update(g.key) { it.copy(status = before.status, statusAt = before.statusAt, finishedAt = before.finishedAt) } }
        Trophies.check()
    }

    /** The Status row of a Y menu: the current status as its value; [open] shows the page. */
    fun action(g: Game, open: () -> Unit): MenuAction {
        val s = g.meta.shownStatus
        return MenuAction(
            "status", Tx.s(R.string.screens_status), Glyph.Trophy, s?.color ?: Palette.Sky, value = s?.chip ?: Tx.s(R.string.screens_status_none),
            help = Tx.s(R.string.screens_status_help),
        ) { open() }
    }

    /** The Status row of a compact menu, its statuses a group that opens in place; [done] closes the menu. */
    fun group(g: Game, done: () -> Unit): MenuAction {
        val s = g.meta.shownStatus
        return MenuAction(
            "status", Tx.s(R.string.screens_status), Glyph.Trophy, s?.color ?: Palette.Sky, value = s?.chip ?: Tx.s(R.string.screens_status_none),
            help = Tx.s(R.string.screens_status_help), children = rows(g, done),
        ) {}
    }

    /**
     * The Status page: every status, the current one ticked, and None; then New status, and Edit statuses once the
     * player has some of their own. [done] closes the menu.
     */
    fun page(g: Game, onBack: () -> Unit, done: () -> Unit): MenuPage = MenuPage(page, rows(g, done), onBack)

    private fun rows(g: Game, done: () -> Unit): List<MenuAction> {
        val now = currentRow(g)
        return everyStatus().map { s ->
            MenuAction("st:${s.id}", s.label, color = s.color, value = if (s.id == now) "✓" else null, sub = (s as? GameStatus)?.blurb, art = { StatusMarkArt(s) }) { set(g, s); done() }
        } + listOfNotNull(
            // One a newer Tandem or another backup knows: it stays until another is picked.
            if (now == "unknown") MenuAction("st:unknown", Tx.s(R.string.screens_status_unknown), Glyph.Info, Palette.Muted, value = "✓", sub = Tx.s(R.string.screens_status_unknown_sub)) { done() } else null,
            MenuAction("st:none", Tx.s(R.string.screens_status_no_status), Glyph.Close, Palette.Lavender, value = if (now == "none") "✓" else null) { set(g, null); done() },
            MenuAction("st:new", Tx.s(R.string.screens_status_new), Glyph.Plus, Palette.Mint) { done(); StatusEditor.create(g) },
            if (OwnStore.data.statuses.isNotEmpty()) MenuAction("st:edit", Tx.s(R.string.screens_status_edit), Glyph.Pencil, Palette.Butter) { done(); StatusEditor.manage() } else null,
        )
    }
}

/** A status's mark on a soft disc of its colour, filling the space it is given (menu rows, badges; [big]: its editor). */
@Composable
fun StatusMarkArt(s: PlayStatus, big: Boolean = false) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(s.color.copy(alpha = 0.95f), s.color.copy(alpha = 0.6f)))), contentAlignment = Alignment.Center) {
        Text(s.mark, style = if (big) MaterialTheme.typography.displayMedium else MaterialTheme.typography.titleMedium, color = if (s is OwnStatus && OwnStatus.custom(s.tint) != null) readableOn(s.color) else Palette.NightDeep, maxLines = 1)
    }
}

/**
 * Play time for a chip: "12 h of ~40 h" while a game with a known HowLongToBeat main story is under way, else just
 * the time ("12 h"); null under a minute.
 */
fun playProgress(m: io.github.zahakj.tandem.data.GameMeta): String? {
    if (m.playSeconds < 60) return null
    val s = m.playStatus
    val main = m.timeToBeat?.main?.takeIf { it > 0 && s != GameStatus.Endless && s?.beaten != true }
    val played = formatPlayTime(m.playSeconds)
    return main?.let { Tx.s(R.string.screens_status_progress, played, io.github.zahakj.tandem.data.TimeToBeat.hours(it)) } ?: played
}

/**
 * "🏆 23/60" from achievement progress already fetched for [g] (never fetches); null when there is none. A Steam
 * game counts its Steam achievements, every other its RetroAchievements: a game never has both.
 */
fun trophyChip(g: Game): String? {
    if (io.github.zahakj.tandem.Privacy.isHidden(g)) return null
    io.github.zahakj.tandem.SteamAchievements.cached(g)?.takeIf { it.total > 0 }?.let { return "🏆 ${it.unlocked}/${it.total}" }
    if (!io.github.zahakj.tandem.RetroAchievements.enabled) return null
    val p = io.github.zahakj.tandem.RetroAchievements.cachedProgress(g)?.takeIf { it.total > 0 } ?: return null
    return "🏆 ${p.earned}/${p.total}"
}

/** "12 h of ~40 h played": [playProgress] as a plain fact for the end of a game's line of facts; null under a minute. */
fun playedFact(m: io.github.zahakj.tandem.data.GameMeta): String? = playProgress(m)?.let { Tx.s(R.string.screens_played_fact, it) }
