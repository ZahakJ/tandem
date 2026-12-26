package io.github.zahakj.tandem.ui

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.Reach
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Settings › Library & art › PC games: the two ways to connect, or, once connected, the Shop and what goes where. */
@Composable
fun pcGamesSettings(): SettingSection {
    androidx.compose.runtime.LaunchedEffect(Unit) { PcGames.wake() }
    val c = PcStore.config
    val words = "pc computer shop store download server webdav rclone nas romm stream remote network wifi"
    val rows = if (!c.on) listOf(
        SettingRow(Tx.s(R.string.shop_settings_connect), "", Palette.Mint, Glyph.Link, help = Tx.s(R.string.shop_settings_connect_help), opens = true, keywords = words, en = "Connect your PC") { ShopConnect.open() },
    ) else {
        // The rooms' free space is read off the main thread, and only while this page (or search) asks.
        val places by produceState(emptyList<Pair<String, String>>(), SystemPrefs.data.roots, io.github.zahakj.tandem.Lang.revision.intValue) {
            value = withContext(Dispatchers.IO) { places().map { (id, f) -> id to Tx.s(R.string.shop_free, ShopWords.size((f.takeIf { it.isDirectory } ?: f.parentFile ?: f).usableSpace)) } }
        }
        listOf(
            SettingRow(Tx.s(R.string.shop_open), ShopUi.line().orEmpty(), Palette.Mint, Glyph.Shop, help = Tx.s(R.string.shop_settings_open_help), opens = true, keywords = words, en = "Open the Shop") { ShopUi.open() },
            SettingRow(Tx.s(R.string.shop_settings_pc), if (!PcGames.looking && PcGames.reach == Reach.Here) c.name else pcState(), Palette.Sky, Glyph.Monitor, help = pcHelp(), action = Tx.s(R.string.shop_try_again), keywords = "$words sync refresh rescan", en = "Your PC") { PcGames.look(force = true) },
            SettingRow(Tx.s(R.string.shop_fix_connect), "", Palette.Lavender, Glyph.Swap, help = Tx.s(R.string.shop_settings_again_help), opens = true, keywords = "$words password address moved", en = "Connect again") { ShopConnect.reopen() },
            toggle(Tx.s(R.string.shop_settings_show), Glyph.Cloud, Palette.Sky, Tx.s(R.string.shop_settings_show_help), !c.shopOnly, en = "PC games in the library") { on -> PcGames.update { it.copy(shopOnly = !on) } }.copy(keywords = words),
            toggle(Tx.s(R.string.shop_covers), Glyph.Image, Palette.Lavender, Tx.s(R.string.shop_covers_help), c.lookUp == true, en = "Find covers") { on -> PcGames.update { it.copy(lookUp = on) } }.copy(keywords = "$words artwork art box scrape"),
            choice(
                Tx.s(R.string.shop_settings_place), Glyph.FileIn, Palette.Butter, Tx.s(R.string.shop_settings_place_help),
                options = places().map { (id, f) -> id to if (id.isEmpty()) Tx.s(R.string.shop_place_tandem) else shortName(f) },
                current = c.saveTo.takeIf { s -> places().any { it.first == s } }.orEmpty(), details = places.toMap(), en = "Save games to",
            ) { id -> PcGames.update { it.copy(saveTo = id) } }.copy(keywords = "$words sd card storage folder"),
            SettingRow(Tx.s(R.string.saves_settings), SaveUi.settingsValue(), Palette.Sky, Glyph.Save, help = Tx.s(R.string.saves_settings_help), opens = !SaveUi.desk.on, keywords = "$words saves save data cloud sync backup", en = "Saves on your PC") {
                if (!SaveUi.desk.on) SaveUi.openTurnOn()
                else Confirm.ask({ Tx.s(R.string.saves_off_ask) }, { Tx.s(R.string.saves_off_detail) }, { Tx.s(R.string.saves_turn_off) }) { SaveUi.desk.turnOff() }
            },
            SettingRow(Tx.s(R.string.shop_settings_disconnect), "", Palette.Peach, Glyph.Unlink, help = Tx.s(R.string.shop_settings_disconnect_help), keywords = words, en = "Disconnect your PC") {
                Confirm.ask({ Tx.s(R.string.shop_disconnect_ask) }, { Tx.s(R.string.shop_disconnect_detail) }, { Tx.s(R.string.shop_disconnect) }) { PcGames.disconnect() }
            },
        )
    }
    return SettingSection(en = "PC games", title = Tx.s(R.string.shop_settings_title), rows = rows)
}

/** The row on Library & art that opens the page: the connection in a word or two. */
internal fun pcGamesSummary(): String = if (PcStore.on) pcState() else Tx.s(R.string.shop_settings_off)

private fun places(): List<Pair<String, File>> = listOf("" to Library.romsDir) + SystemPrefs.data.roots.map { it to File(it) }

private fun shortName(f: File): String = f.path.removePrefix("/storage/emulated/0/").removePrefix("/storage/")

private fun pcState(): String = when {
    PcGames.looking -> if (PcGames.found > 0) Tx.p(R.plurals.shop_found, PcGames.found) else Tx.s(R.string.shop_looking)
    PcGames.reach == Reach.Private -> Tx.s(R.string.shop_private_title)
    PcGames.reach == Reach.Away -> Tx.s(R.string.shop_away_title)
    PcGames.lost > 0 -> Tx.s(R.string.shop_lost_title)
    else -> Tx.p(R.plurals.shop_games, PcGames.games.values.sumOf { it.size })
}

/** Which PC, when it was last looked at, and what is wrong or was left out, if anything. */
private fun pcHelp(): String {
    val c = PcStore.config
    val why = PcGames.problem
    val seen = PcGames.syncedAt.takeIf { it > 0 }?.let { DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString() }
    val name = listOf(c.name, c.version).filter { it.isNotEmpty() }.joinToString(" ")
    return listOfNotNull(
        listOfNotNull(name.takeIf { it.isNotEmpty() }, seen).joinParts().ifEmpty { null },
        why?.let { ShopWords.error(it, c.kind) } ?: Tx.s(R.string.shop_settings_pc_help),
        PcGames.skipped.takeIf { it > 0 }?.let { Tx.p(R.plurals.shop_skipped, it) },
    ).joinToString("\n")
}
