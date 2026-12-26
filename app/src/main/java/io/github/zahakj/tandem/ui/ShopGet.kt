package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PrivateOffline
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.Queue
import io.github.zahakj.tandem.remote.Reach
import io.github.zahakj.tandem.remote.SourceError
import io.github.zahakj.tandem.remote.Stage

/**
 * A on a game that is on the PC: one popup with how big it is, how much room is left after it and where it goes, then
 * Get. A game already on its way opens the downloads instead, and one that is here simply plays.
 */
object ShopGet {
    const val ROUTE = "shopget"

    /** [offer] is null while the PC is asked; [problem] says why it can't be got. */
    class Asked(val game: Game, val offer: PcGames.Offer? = null, val problem: Pair<String, String>? = null, val again: Boolean = false)

    var asked by mutableStateOf<Asked?>(null)
        private set

    /** A on a tile of the Shop. */
    fun press(ctx: Context, g: Game) {
        val here = PcGames.here(g)
        if (here != null) Launcher.launch(ctx, here) else ask(g)
    }

    /** A on a game that isn't here, anywhere in Tandem ([Launcher.launch] comes here). */
    fun ask(game: Game) {
        val r = game.remote ?: return
        // An archived one the PC doesn't have comes back another way.
        if (ArchiveGame.getBack(game)) return
        val g = r.archived?.let { a -> PcGames.there(game.key)?.let { pc -> game.copy(discs = pc.discs, remote = pc.remote?.archived(a)) } } ?: game
        val job = PcGames.jobOf(g)
        if (job != null && job.stage != Stage.Done) { FocusMemory.remember(Route.Tool(ShopUi.DOWNLOADS).key, job.id); ShopUi.downloads(); return }
        FocusMemory.forget(ROUTE)
        FocusMemory.remember(ROUTE, "yes")
        look(g)
    }

    private fun look(g: Game) {
        asked = Asked(g)
        var next: Asked? = null
        inBackground({
            next = try {
                Asked(g, PcGames.offer(g))
            } catch (_: PrivateOffline) {
                Asked(g, problem = Tx.s(R.string.shop_private_title) to Tx.s(R.string.shop_private_detail))
            } catch (e: SourceError) {
                if (e.passing) Asked(g, problem = Tx.s(R.string.shop_away_title) to Tx.s(R.string.shop_away_detail), again = true)
                else Asked(g, problem = Tx.s(R.string.shop_away_title) to ShopWords.error(e, PcStore.config.kind), again = true)
            }
        }) {
            if (asked?.game === g) {
                asked = next
                // Only Cancel was there while it asked, and took the highlight; it goes to what the game was opened for.
                FocusMemory.remember(ROUTE, if (next?.again == true) "again" else "yes")
                Nav.focusTick++
            }
        }
    }

    internal fun again(g: Game) { PcGames.look(force = true); look(g) }

    internal fun get(o: PcGames.Offer) {
        asked = null
        Nav.focusTick++
        PcGames.get(o)
        Sounds.confirm()
        Toasts.show(Tx.s(R.string.shop_added, o.game.title), action = Toasts.Action(Tx.s(R.string.shop_downloads)) { ShopUi.downloads() }, quiet = true)
    }

    fun close() { asked = null; Nav.focusTick++ }
}

/** Rendered once in the app root, beside the other popups. */
@Composable
fun ShopGetOverlay() {
    val a = ShopGet.asked
    val shown = rememberLatest(a)
    InterceptButtons(a != null) { true }
    OverlayPanel(a != null, onClose = { ShopGet.close() }) {
        val r = shown ?: return@OverlayPanel
        val o = r.offer
        val away = PcGames.reach == Reach.Away && o != null
        val yes = when { o != null && o.fits -> "yes"; r.again -> "again"; else -> null }
        val target = rememberFocusTarget(ShopGet.ROUTE, listOfNotNull(yes, "no"))
        PanelSurface(Modifier.width(580.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.width(if (oneNarrow) 104.dp else 132.dp).aspectRatio(0.78f).clip(RoundedCornerShape(14.dp))) { GameArt(r.game, fill = true, least = WHOLE) }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Tx.s(R.string.shop_ask, r.game.title), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    when {
                        r.problem != null -> {
                            Text(r.problem.first, style = MaterialTheme.typography.titleSmall, color = Palette.Peach, maxLines = 2)
                            Text(r.problem.second, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = linesOf(3), overflow = TextOverflow.Ellipsis)
                        }
                        o == null -> Text(Tx.s(R.string.shop_connect_checking), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                        else -> {
                            val size = ShopWords.size(if (o.parts.any { it.size < 0 }) -1 else o.bytes)
                            Fact(Tx.s(R.string.shop_ask_size), if (o.parts.size > 1) listOf(size, Tx.p(R.plurals.shop_ask_files, o.parts.size)).joinParts() else size)
                            RoomBar(o)
                            Fact(Tx.s(R.string.shop_ask_free), ShopWords.size((o.room - o.bytes).coerceAtLeast(0)))
                            Fact(Tx.s(R.string.shop_ask_place), placeName(o))
                            when {
                                !o.fits -> Text(Tx.s(R.string.shop_no_room, ShopWords.size(o.bytes + Queue.MARGIN - o.room)), style = MaterialTheme.typography.bodyMedium, color = Palette.Peach, maxLines = 2)
                                o.lost -> Text(Tx.s(R.string.shop_lost_note), style = MaterialTheme.typography.bodyMedium, color = Palette.Peach, maxLines = 2)
                                away -> Text(Tx.s(R.string.shop_away_title), style = MaterialTheme.typography.bodyMedium, color = Palette.Peach, maxLines = 2)
                                r.game.remote?.unpack == true -> Text(Tx.s(R.string.shop_ask_unpack), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End)) {
                PillButton(Tx.s(R.string.menus_confirm_cancel), Palette.Lavender, Modifier.takesFocus(ShopGet.ROUTE, "no", target == "no")) { ShopGet.close() }
                if (yes == "yes" && o != null) PillButton(Tx.s(R.string.shop_get), Palette.Mint, Modifier.takesFocus(ShopGet.ROUTE, "yes", target == "yes"), filled = true) { ShopGet.get(o) }
                if (yes == "again") PillButton(Tx.s(R.string.shop_try_again), Palette.Mint, Modifier.takesFocus(ShopGet.ROUTE, "again", target == "again")) { ShopGet.again(r.game) }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The storage it goes to: what is used now, and in the accent what this game adds. */
@Composable
private fun RoomBar(o: PcGames.Offer) {
    val total = androidx.compose.runtime.remember(o) { (o.root.totalSpace.takeIf { it > 0 } ?: o.root.parentFile?.totalSpace ?: 0L).coerceAtLeast(1L) }
    val rest = Palette.Muted
    val add = if (o.fits) Palette.Accent else Palette.Peach
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2)
        val used = ((total - o.room).toFloat() / total).coerceIn(0f, 1f)
        val then = ((total - o.room + o.bytes).toFloat() / total).coerceIn(0f, 1f)
        val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        fun bar(f: Float, c: androidx.compose.ui.graphics.Color) = drawRoundRect(c, androidx.compose.ui.geometry.Offset(if (rtl) size.width * (1 - f) else 0f, 0f), Size(size.width * f, size.height), r)
        bar(1f, rest.copy(alpha = 0.18f))
        // At least a sliver, so a small game still shows.
        bar(maxOf(then, used + 0.012f).coerceAtMost(1f), add)
        bar(used, rest.copy(alpha = 1f))
    }
}

/** "ROMs/psx", or the card's name and folder. */
private fun placeName(o: PcGames.Offer): String {
    val root = if (o.root == Library.romsDir) o.root.name else o.root.name.ifEmpty { o.root.path }
    return if (o.folder == o.root) root else "$root/" + o.folder.path.removePrefix(o.root.path).trimStart('/')
}
