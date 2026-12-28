package io.github.zahakj.tandem.ui

import android.os.Environment
import android.os.storage.StorageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.FolderWatch
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.LibraryRoots
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtHome
import io.github.zahakj.tandem.data.ArtMove
import io.github.zahakj.tandem.data.ArtMover
import io.github.zahakj.tandem.data.EsDe
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Settings › Library & art › Save art to ([ArtHome]), and moving there what is downloaded already ([ArtMove]). */
internal object ArtPlaceUi {
    /** Bumped when what there is to move may have changed. */
    private var tick by mutableIntStateOf(0)
    private var seen: Pair<Any, ArtMove.State?>? by mutableStateOf(null)
    /** How the last move went, on its row while Settings is open: the row stays under the highlight when nothing is left. */
    internal var moved: String? by mutableStateOf(null)
        private set

    /** The tops of the cards and drives that are in ("/storage/1234-ABCD"). */
    @Volatile internal var cards: () -> List<File> = {
        runCatching {
            Tx.context.getSystemService(StorageManager::class.java).storageVolumes
                .filter { !it.isPrimary && it.state == Environment.MEDIA_MOUNTED }.mapNotNull { it.directory }
        }.getOrDefault(emptyList())
    }

    /** One storage art can be on: its name, its room, and whether art goes there with the choice made. */
    private class Storage(val name: String, val free: Long?, val used: Boolean, val card: Boolean)

    private val internal: String get() = Environment.getExternalStorageDirectory().path

    /** A place as people read it: "ROMs", "1234-ABCD/Art". */
    fun short(f: File): String = if (f == Library.romsDir) "ROMs" else LibraryRoots.shortPath(f.path, internal) // tx-ok: a folder's name

    /** Tandem's own folder on a card, the place offered for it: people read it as the card. */
    private fun onCard(top: String) = "$top/Tandem"
    private fun isCard(id: String) = LibraryRoots.volume(id)?.let { id == onCard(it) } == true

    private fun name(id: String): String = when {
        id.isEmpty() -> Tx.s(R.string.shop_place_tandem)
        id == ArtHome.WITH_GAMES -> Tx.s(R.string.artplace_games)
        isCard(id) -> Tx.s(R.string.widgets_volume_sd)
        else -> LibraryRoots.label(id, internal)
    }

    /** [name] as its card in the picker has room for it: the card says where a folder is on its second line. */
    private fun card(id: String): String = when {
        id.isEmpty() -> Library.romsDir.name
        id == ArtHome.WITH_GAMES || isCard(id) -> name(id)
        else -> File(id).name
    }

    @Composable
    fun placeRow(): SettingRow {
        val d = SystemPrefs.data
        val pick = rememberFolderPicker()
        val storages by produceState(emptyList<Storage>(), d.artPlace, d.roots, FolderWatch.cards, ArtMove.running, Lang.revision.intValue) { value = withContext(Dispatchers.IO) { storages() } }
        val folders = (listOf(d.artPlace) + d.artPlaces).filter { it.startsWith("/") }.distinct()
        // A card that is in can be chosen as it is, without looking for it in Android's folder picker.
        val offered by produceState(emptyList<String>(), d.artPlace, d.roots, FolderWatch.cards) { value = withContext(Dispatchers.IO) { cards().map { onCard(it.path) } } }
        val ids = placesOffered(folders, offered)
        val free by produceState(emptyMap<String, String>(), ids, FolderWatch.cards, ArtMove.running, Lang.revision.intValue) {
            value = withContext(Dispatchers.IO) { ids.filter { it != ArtHome.WITH_GAMES }.associateWith { listOfNotNull(LibraryRoots.where(it, internal).takeIf { _ -> it.isNotEmpty() && !isCard(it) }, room(if (it.isEmpty()) Library.romsDir else File(it))).joinToString("\n") } }
        }
        return choice(
            Tx.s(R.string.artplace_title), Glyph.Drive, Palette.Sky, Tx.s(R.string.artplace_help),
            options = ids.map { it to card(it) }, current = d.artPlace, details = free + (ArtHome.WITH_GAMES to Tx.s(R.string.artplace_games_detail)),
            preview = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.9f).clip(RoundedCornerShape(16.dp))) { ArtPlaceScene(d.artPlace, card = LibraryRoots.volume(d.artPlace) != null) }
                    Storages(storages)
                }
            }, extra = Tx.s(R.string.artplace_pick) to pick, en = "Save art to",
        ) { id -> if (id.startsWith("/") && id !in folders) chooseNew(id) else choose(id) }.copy(keywords = "sd card storage location folder path move internal space downloaded media art artwork covers videos clips", value = name(d.artPlace), onLeft = null, onRight = null)
    }

    /** Every choice: the two of Tandem's own, the folders used so far, and the [cards] with none of those on them. */
    internal fun placesOffered(folders: List<String>, cards: List<String>): List<String> {
        val used = folders.mapNotNull(LibraryRoots::volume)
        return listOf("", ArtHome.WITH_GAMES) + folders + cards.filter { LibraryRoots.volume(it) !in used }
    }

    /** The row that moves what is in another place, while there is any. [key]: what else may have changed it. */
    @Composable
    fun look(key: Any): SettingRow? {
        val d = SystemPrefs.data
        val now = listOf(key, tick, d.artPlace, d.artPlaces, d.roots, Libraries.all)
        DisposableEffect(Unit) { onDispose { moved = null } }
        // Every Settings page composes this row, so what is there is looked at once per change.
        val waiting by produceState(seen?.takeIf { it.first == now }?.second, now) {
            // While it moves the row keeps what it says: gone for a moment, it would lose the highlight to another row.
            if (ArtMove.running) return@produceState
            if (seen?.first != now) seen = now to withContext(Dispatchers.IO) { ArtMove.waiting() }
            value = seen?.second
        }
        moved?.takeIf { !ArtMove.running }?.let { return SettingRow(Tx.s(R.string.artplace_move), it, Palette.Sky, Glyph.Swap, Tx.s(R.string.artplace_move_help), en = "Move downloaded art", fixed = true) {} }
        // How far it is shows beside the row (Progress) and isn't read here: that would build all of Settings again at
        // every step, also with the home on screen.
        if (ArtMove.running) return SettingRow(
            Tx.s(R.string.artplace_move), Tx.s(R.string.artplace_now), Palette.Sky, Glyph.Swap, Tx.s(R.string.artplace_move_help), action = Tx.s(R.string.artplace_stop),
            preview = { Progress() }, en = "Move downloaded art",
        ) { ArtMove.stop() }
        val s = waiting ?: return null
        val value = Tx.p(R.plurals.scrape_settings_clear_files, s.files, s.files, formatBytes(s.bytes))
        return SettingRow(
            Tx.s(R.string.artplace_move), value, Palette.Sky, Glyph.Swap, Tx.s(R.string.artplace_move_help),
            action = Tx.s(R.string.artplace_move_yes), keywords = "sd card storage downloaded media", en = "Move downloaded art",
        ) { move() }
    }

    fun choose(id: String) {
        val was = SystemPrefs.data.artPlace
        if (id == was) return
        ArtMove.stop()
        moved = null
        SystemPrefs.update { it.copy(artPlace = id, artPlaces = (it.artPlaces + listOf(was).filter(String::isNotEmpty)).distinct() - id) }
        io.github.zahakj.tandem.data.Media.forgetFolders()
        var waiting: ArtMove.State? = null
        inBackground({ waiting = ArtMove.waiting() }) {
            tick++
            if (SystemPrefs.data.artPlace != id || ArtMove.running) return@inBackground
            val w = waiting ?: run {
                ArtMove.near?.let { Toasts.show(Tx.s(if (it == ArtMover.Near.Same) R.string.artplace_same else R.string.artplace_nested)) }
                return@inBackground
            }
            Confirm.ask(
                { Tx.s(R.string.artplace_ask) }, { Tx.p(R.plurals.artplace_ask_detail, w.files, w.files, formatBytes(w.bytes)) },
                { Tx.s(R.string.artplace_move_yes) }, calm = true, action = ::move,
            )
        }
    }

    private fun move() {
        if (io.github.zahakj.tandem.data.Scraper.running) { Toasts.show(Tx.s(R.string.scrape_settings_wait)); return }
        ArtMove.start { end, s, missing ->
            tick++
            val files = s.done - s.stayed
            if (end == ArtMover.End.Done) moved = Tx.p(R.plurals.artplace_done, files, files)
            Toasts.show(
                when {
                    missing > 0 -> Tx.s(R.string.artplace_no_room, formatBytes(missing))
                    end == ArtMover.End.CardOut -> Tx.s(R.string.artplace_card_out)
                    end == ArtMover.End.Full -> Tx.s(R.string.artplace_full)
                    end == ArtMover.End.Stopped -> Tx.s(R.string.artplace_stopped)
                    s.stayed > 0 -> Tx.s(R.string.artplace_done_some, files, s.stayed)
                    else -> Tx.p(R.plurals.artplace_done, files, files)
                },
            )
            if (end != ArtMover.End.Done) Sounds.error() else Sounds.confirm()
            if (files > 0) runCatching { Tx.context }.getOrNull()?.let { LibraryScan.request(it, announce = false, onlyIfChanged = true) }
        }
    }

    /** Chooses a folder not used before, once Tandem has seen that it can write there. */
    internal fun chooseNew(path: String?) {
        var ok = false
        var known = path.orEmpty()
        inBackground({ if (path != null) known = ArtHome.known(File(path)).path; ok = path != null && !EsDe.holds("$path/") && usable(File(path)) }) {
            if (path != null && ArtHome.away(File(path))) { Toasts.show(Tx.s(R.string.artplace_card_gone)); Sounds.error(); return@inBackground }
            if (path == null || !ok) { Toasts.show(Tx.s(R.string.library_folder_unusable)); Sounds.error(); return@inBackground }
            Sounds.confirm()
            // The folder in use, maybe by another name: Android's storage doesn't tell "Roms" from "ROMs".
            val id = if (known == Library.romsDir.path) "" else known
            if (id == SystemPrefs.data.artPlace) Toasts.show(Tx.s(R.string.artplace_same)) else choose(id)
        }
    }

    /** Opens Android's folder picker; the folder has to be on the device or a card, and Tandem able to write there. */
    @Composable
    private fun rememberFolderPicker(): () -> Unit {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            // A downloaded_media folder itself: the one that holds it is the place.
            chooseNew(treePath(uri)?.removeSuffix("/" + ArtHome.FOLDER))
        }
        return { runCatching { launcher.launch(null) }.onFailure { Toasts.show(Tx.s(R.string.library_folders_no_picker)) } }
    }

    /** True when files can be made in [f]: tried with an empty one, which goes again. */
    internal fun usable(f: File): Boolean = runCatching {
        val dir = File(f, ArtHome.FOLDER)
        val made = !dir.exists() && dir.mkdirs()
        val t = File(dir, ".tandem-${System.nanoTime()}")
        val ok = t.createNewFile() && t.delete()
        if (made) dir.delete()
        ok
    }.getOrDefault(false)

    private fun room(f: File): String =
        if (ArtHome.away(f)) Tx.s(R.string.library_folders_not_there) else Tx.s(R.string.shop_free, formatBytes(freeAt(f)))

    private fun freeAt(f: File): Long = generateSequence(f) { it.parentFile }.firstOrNull(File::exists)?.usableSpace ?: 0

    private fun storages(): List<Storage> {
        val roots = Library.roots()
        val cards = (roots + ArtHome.shared()).mapNotNull { LibraryRoots.volume(it.path) }.plus(cards().map { it.path }).distinct()
        val used = if (ArtHome.withGames) roots else listOf(ArtHome.shared().first())
        return listOf(Storage(Tx.s(R.string.library_roots_internal), freeAt(File(internal)), used.any { LibraryRoots.volume(it.path) == null }, false)) + cards.map { c ->
            val f = File(c)
            Storage(LibraryRoots.where(c, internal) ?: f.name, if (ArtHome.away(f)) null else freeAt(f), used.any { LibraryRoots.volume(it.path) == c }, true)
        }
    }

    /** How far the move is. */
    @Composable
    private fun Progress() {
        val s = ArtMove.state ?: return
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tx.s(R.string.artplace_moving, s.done, s.files), style = MaterialTheme.typography.titleMedium, color = Palette.Text)
            ProgressBar(if (s.files == 0) 0f else s.done / s.files.toFloat(), Modifier.fillMaxWidth())
        }
    }

    /** The device's storage and its cards, the ones art goes to lit and marked. */
    @Composable
    private fun Storages(all: List<Storage>) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in all) {
                val color = if (s.used) Palette.Sky else Palette.Muted
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = if (s.used) 0.18f else 0.07f)).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(if (s.card) Glyph.Cartridge else Glyph.Drive, color, Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall, color = if (s.used) Palette.Text else Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            s.free?.let { Tx.s(R.string.shop_free, formatBytes(it)) } ?: Tx.s(R.string.library_folders_not_there),
                            style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (s.used) GlyphIcon(Glyph.Image, Palette.Sky, Modifier.size(22.dp))
                }
            }
        }
    }
}
