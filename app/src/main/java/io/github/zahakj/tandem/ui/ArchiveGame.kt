package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.FilePlan
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArchiveFiles
import io.github.zahakj.tandem.data.ArchiveStore
import io.github.zahakj.tandem.data.Archived
import io.github.zahakj.tandem.remote.ArchiveJob
import io.github.zahakj.tandem.remote.Archiving
import io.github.zahakj.tandem.remote.DownloadService
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.Stays
import io.github.zahakj.tandem.remote.Twins
import java.io.File

/**
 * Archive a game: its files go, its place in Tandem stays, greyed with a small box, and A gets it back. With a PC that
 * has the game Tandem compares the two copies first (remote/Archiving.kt); without one the player says that they have a
 * copy of their own and holds the button.
 */
object ArchiveGame {
    const val ROUTE = "archivegame"
    const val BACK = "archiveback"

    /** [files] is null while they are looked at; [pc]: the PC lists the game, which says nothing yet of its contents. */
    class Asked(val game: Game, val files: FilePlan? = null, val pc: Boolean = false)

    /** Getting [game] back without a PC: what is still missing, and a file that may be it under another name. */
    class Back(val game: Game, val entry: Archived, val missing: List<File>, val found: File?, val looked: Boolean = false)

    var asked by mutableStateOf<Asked?>(null)
        private set
    var back by mutableStateOf<Back?>(null)
        private set
    /** "I have my own copy" is ticked. */
    var mine by mutableStateOf(false)
    var busy by mutableStateOf(false)
        private set

    val open: Boolean get() = asked != null || back != null

    /** A game that is one or more files of its own on this device: no app, no shortcut to one and no folder. */
    fun offered(g: Game): Boolean = g.remote == null && !g.platform.isApps && !g.unpacked && !io.github.zahakj.tandem.AppLibraries.owns(g) && !g.file.isDirectory && !DeleteGame.isShortcut(g)

    /** The row for the game's menu; null for a game that can't be archived. */
    fun action(ctx: Context, g: Game): MenuAction? {
        Archiving.jobOf(g)?.let { j -> return MenuAction("archive", Tx.s(R.string.archive_stop), Glyph.Box, Palette.Butter, value = ShopWords.percent(Archiving.progressOf(j))) { Archiving.stop(j) } }
        if (!offered(g)) return null
        return MenuAction("archive", Tx.s(R.string.archive_menu), Glyph.Box, Palette.Butter, sub = Tx.s(R.string.archive_menu_sub)) { ask(ctx, g) }
    }

    /** The rows for an archived game's own menu (Y). */
    fun menuActions(g: Game, close: () -> Unit): List<MenuAction> = listOf(
        MenuAction("play", Tx.s(R.string.archive_back), Glyph.Download, Palette.Mint, value = g.remote?.size?.takeIf { it > 0 }?.let(ShopWords::size)) { close(); ShopGet.ask(g) },
        MenuAction("forget", Tx.s(R.string.archive_forget), Glyph.Trash, Palette.Peach) {
            close()
            Confirm.hold({ Tx.s(R.string.archive_forget_ask, g.title) }, { Tx.s(R.string.archive_forget_detail) }, { Tx.s(R.string.archive_forget_yes) }) {
                inBackground({ ArchiveStore.remove(setOf(g.key)) }) {
                    DeleteGame.forget(g, keepStats = false)
                    Archiving.scan()
                }
            }
        },
    )

    fun ask(ctx: Context, g: Game) {
        Nav.closeMenus()
        if (RunningGames.list.any { it.game?.key == g.key }) { Toasts.show(say(Stays.Open, name(g.key, g.title))); return }
        mine = false
        FocusMemory.forget(ROUTE)
        FocusMemory.remember(ROUTE, "no")
        asked = Asked(g)
        var next: Asked? = null
        inBackground({ next = Asked(g, DeleteGame.filesOf(g), PcGames.on && PcGames.onPc(g)?.let { it.remote?.unpack == false && it.file.name == g.file.name } == true) }) {
            if (asked?.game === g) { asked = next; Nav.focusTick++ }
        }
    }

    fun close() { if (busy) return; asked = null; back = null; Nav.focusTick++ }

    /** Archive, with the PC: closes, and the comparing begins. */
    internal fun compare(ctx: Context) {
        val r = asked?.takeIf { it.pc && it.files?.ok == true } ?: return
        asked = null
        leaveEditor(r.game.key)
        Nav.focusTick++
        Archiving.add(ctx, r.game, r.files!!.bytes)
        Toasts.show(Tx.s(R.string.archive_started, name(r.game.key, r.game.title)))
    }

    /** Archive held until its ring filled, without a PC. */
    internal fun own(ctx: Context) {
        val r = asked?.takeIf { it.files?.ok == true && !it.pc } ?: return
        if (!mine || busy) return
        busy = true
        Archiving.own(ctx, r.game) { why ->
            busy = false
            close()
            if (why != null) Toasts.show(say(why, name(r.game.key, r.game.title)))
        }
    }

    // --- What came of it ----------------------------------------------------------------------------------------------

    private fun name(key: String, title: String): String = if (io.github.zahakj.tandem.Privacy.canShowKey(key)) title else Tx.s(R.string.library_delete_hidden_name)

    /** Edit game goes once the game does: its rows are for a game that is here, and the tile shows how far it is. */
    private fun leaveEditor(key: String) { if (GameEditor.editing?.key == key) GameEditor.close() }

    internal fun archived(ctx: Context, a: Archived) {
        leaveEditor(a.key)
        DownloadService.say(ctx, a.key, Tx.s(R.string.archive_done, Libraries.byKey(a.key)?.title ?: a.title, Tx.size(a.bytes)), null)
    }

    /** [j] stays on this device: why, in one sentence, and once more where that may help. */
    internal fun stayed(ctx: Context, j: ArchiveJob, why: Stays) =
        DownloadService.say(ctx, j.key, say(why, j.title), if (why != Stays.Away) null else Toasts.Action(Tx.s(R.string.shop_try_again)) { Libraries.byKey(j.key)?.takeIf { it.remote == null }?.let { Archiving.add(ctx, it, j.bytes) } })

    fun say(why: Stays, title: String): String = Tx.s(
        when (why) {
            Stays.Away -> R.string.archive_stays_away
            Stays.Private -> R.string.archive_stays_private
            Stays.Denied -> R.string.archive_stays_denied
            Stays.Missing -> R.string.archive_stays_missing
            Stays.Different -> R.string.archive_stays_different
            Stays.Changed -> R.string.archive_stays_changed
            Stays.Open -> R.string.archive_stays_open
            Stays.Same -> R.string.archive_stays_same
            Stays.Stuck -> R.string.archive_stays_stuck
            Stays.Unsaved -> R.string.archive_stays_unsaved
        },
        title,
    )

    // --- Back ---------------------------------------------------------------------------------------------------------

    /** Get back, for a game the PC doesn't have, or with no PC. True when this took it. */
    fun getBack(g: Game, looked: Boolean = false): Boolean {
        val a = g.remote?.archived ?: return false
        if (PcGames.there(g.key) != null) return false
        FocusMemory.forget(BACK)
        FocusMemory.remember(BACK, "look")
        if (back == null) back = Back(g, a, a.files.map { File(it.path) }, null)
        var next: Back? = null
        inBackground({
            val away = ArchiveFiles.away(a)
            val here = if (away.isEmpty()) emptyList() else Libraries.byId(a.system)?.games.orEmpty().filter { it.remote == null }.map { it.file }
            next = Back(g, a, away, ArchiveFiles.renamed(a, here, Twins::alike), looked)
        }) {
            if (back?.game?.key != g.key) return@inBackground
            val n = next ?: return@inBackground
            if (n.missing.isEmpty()) here(n) else { back = n; FocusMemory.remember(BACK, if (n.found != null) "yes" else "look"); Nav.focusTick++ }
        }
        return true
    }

    private fun here(b: Back) {
        back = null
        Nav.focusTick++
        b.entry.files.forEach { io.github.zahakj.tandem.FileChecks.forget(it.path) }
        Toasts.show(Tx.s(R.string.archive_back_done, b.game.title))
        Archiving.scan()
    }

    /** The player says that the file with another name is the game. */
    internal fun use(b: Back) {
        val f = b.found ?: return
        var ok = false
        inBackground({ ok = ArchiveFiles.rename(f, b.entry) }) { if (ok) here(b) else getBack(b.game, looked = true) }
    }
}

/** Rendered once in the app root, beside the other popups. */
@Composable
fun ArchiveOverlays() { ArchiveOverlay(); ArchiveBackOverlay() }

@Composable
private fun ArchiveOverlay() {
    val ctx = LocalContext.current
    val a = ArchiveGame.asked
    val shown = rememberLatest(a)
    InterceptButtons(a != null) { true }
    OverlayPanel(a != null, onClose = { ArchiveGame.close() }) {
        val r = shown ?: return@OverlayPanel
        val files = r.files
        val ok = files?.ok == true
        val ownWay = ok && !r.pc
        val target = rememberFocusTarget(ArchiveGame.ROUTE, listOfNotNull("mine".takeIf { ownWay }, "no", "yes".takeIf { ok }))
        PanelSurface(Modifier.width(580.dp).testTag("archive-popup")) {
            // As tall as the screen, what it says gives a little of its size: the warning and the buttons are always whole.
            ShrinkToFit(Modifier.weight(1f, fill = false), Alignment.TopStart, wrap = true) { Row(Modifier.fillMaxWidth()) {
                Cover(r.game)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Tx.s(R.string.archive_ask, r.game.title), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    when {
                        files == null -> Words(Tx.s(R.string.library_delete_looking))
                        !files.ok -> Words(Tx.s(R.string.archive_refused, files.refused.orEmpty()), Palette.Peach)
                        else -> {
                            Line(Tx.s(R.string.archive_frees), Tx.size(files.bytes))
                            Line(Tx.s(R.string.archive_files), names(files.files.map { it.file }))
                            Line(Tx.s(R.string.archive_folder), folder(r.game.file))
                            Words(Tx.s(R.string.archive_stay))
                            if (r.pc) Words(Tx.s(R.string.archive_pc_note), Palette.Mint) else Words(Tx.s(R.string.archive_own_note), Palette.Butter)
                        }
                    }
                }
            } }
            if (ownWay) {
                Spacer(Modifier.padding(top = 6.dp))
                MenuRow(Tx.s(R.string.archive_own_copy), onOff(ArchiveGame.mine), "mine", ArchiveGame.ROUTE, target, Palette.Butter) { ArchiveGame.mine = !ArchiveGame.mine }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End)) {
                PillButton(Tx.s(R.string.menus_confirm_cancel), Palette.Lavender, Modifier.takesFocus(ArchiveGame.ROUTE, "no", target == "no")) { ArchiveGame.close() }
                val yes = Modifier.takesFocus(ArchiveGame.ROUTE, "yes", target == "yes")
                if (ok && r.pc) PillButton(Tx.s(R.string.archive_yes), Palette.Mint, yes, filled = true) { ArchiveGame.compare(ctx) }
                else if (ok) HoldButton(Tx.s(R.string.archive_yes), Palette.Peach, yes.graphicsLayer { alpha = if (ArchiveGame.mine) 1f else 0.35f }, hint = holdHint(Tx.s(R.string.archive_hold))) { ArchiveGame.own(ctx) }
            }
        }
    }
}

@Composable
private fun ArchiveBackOverlay() {
    val b = ArchiveGame.back
    val shown = rememberLatest(b)
    InterceptButtons(b != null) { true }
    OverlayPanel(b != null, onClose = { ArchiveGame.close() }) {
        val r = shown ?: return@OverlayPanel
        val target = rememberFocusTarget(ArchiveGame.BACK, listOfNotNull("yes".takeIf { r.found != null }, "look", "no"))
        PanelSurface(Modifier.width(580.dp).testTag("archive-back")) {
            ShrinkToFit(Modifier.weight(1f, fill = false), Alignment.TopStart, wrap = true) { Row(Modifier.fillMaxWidth()) {
                Cover(r.game)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Tx.s(R.string.archive_back_ask, r.game.title), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (r.found != null) {
                        Words(Tx.s(R.string.archive_back_found), Palette.Mint)
                        Line(Tx.s(R.string.archive_files), r.found.name)
                        Words(Tx.s(R.string.archive_back_rename))
                    } else {
                        Words(Tx.s(if (r.entry.pc != null) R.string.archive_back_pc else R.string.archive_back_copy))
                        Line(Tx.s(R.string.archive_files), names(r.missing))
                        Line(Tx.s(R.string.archive_folder), folder(File(r.entry.path)))
                        Line(Tx.s(R.string.shop_ask_size), Tx.size(r.entry.bytes))
                        if (r.looked) Words(Tx.s(R.string.archive_back_missing), Palette.Peach)
                    }
                }
            } }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End)) {
                PillButton(Tx.s(R.string.menus_confirm_cancel), Palette.Lavender, Modifier.takesFocus(ArchiveGame.BACK, "no", target == "no")) { ArchiveGame.close() }
                PillButton(Tx.s(R.string.archive_back_look), Palette.Mint, Modifier.takesFocus(ArchiveGame.BACK, "look", target == "look"), filled = r.found == null) { ArchiveGame.getBack(r.game, looked = true) }
                if (r.found != null) PillButton(Tx.s(R.string.archive_back_use), Palette.Mint, Modifier.takesFocus(ArchiveGame.BACK, "yes", target == "yes"), filled = true) { ArchiveGame.use(r) }
            }
        }
    }
}

@Composable
private fun Cover(g: Game) {
    Box(Modifier.width(if (oneNarrow) 104.dp else 132.dp).aspectRatio(0.78f).clip(RoundedCornerShape(14.dp))) { GameArt(g, fill = true, least = WHOLE) }
    Spacer(Modifier.width(18.dp))
}

@Composable
private fun Words(text: String, color: androidx.compose.ui.graphics.Color = Palette.Muted) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = linesOf(3), overflow = TextOverflow.Ellipsis)

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.width(100.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.forNames(), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun names(f: List<File>): String = if (f.size <= 2) f.joinToString("\n") { it.name } else f.first().name + "\n" + Tx.p(R.plurals.library_delete_more, f.size - 1)

private fun folder(f: File): String { val dir = f.parentFile ?: return ""; return dir.relativeToOrNull(Library.romsDir.parentFile ?: Library.romsDir)?.path?.takeIf { !it.startsWith("..") } ?: dir.path }
