package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Command
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.BoxScope
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.data.Importer
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import java.io.File

/**
 * One row on a settings screen: a label, its current value, and what pressing A does.
 *
 * Rows come in five kinds, drawn the same way everywhere (see [kind]): a switch ([toggle]), a choice or a slider
 * the D-pad steps through ([onLeft]/[onRight]; [slider] adds a small gauge), a link to another screen ([opens]),
 * and an action (anything else). [help] is shown in the side panel next to the live [preview]; [keywords] are extra
 * words Settings search matches (synonyms, the old name of a setting).
 */
data class SettingRow(
    val label: String,
    val value: String,
    val color: Color = Palette.Mint,
    val icon: Glyph? = null,
    val help: String? = null,
    val toggle: Boolean? = null,
    val opens: Boolean = false,
    val onLeft: (() -> Unit)? = null,
    val onRight: (() -> Unit)? = null,
    val preview: (@Composable () -> Unit)? = null,
    val keywords: String = "",
    /** For number rows: where the value sits between its minimum and maximum (0..1), drawn as a small gauge. */
    val slider: Float? = null,
    /** What A does, when the row kind doesn't say it well ("Show", "Hide"). */
    val action: String? = null,
    /** For choice rows: every option (id to label), so the row can show them all (see Choices.kt), and the one in use. */
    val options: List<Pair<String, String>>? = null,
    val selected: String? = null,
    /** Chooses an option by id: from the segmented control, the picker, or a tap. */
    val pick: ((String) -> Unit)? = null,
    /** The picker hands the option already in use to [pick] too: choosing it does something of its own (it plays). */
    val pickAgain: Boolean = false,
    /** A miniature of one option, for the picker's cards. */
    val optionLook: (@Composable (String) -> Unit)? = null,
    /**
     * A small picture of each option (by id), drawn in the ink it is given, shown on the row in place of its name:
     * the options are then always a track on the row, however many ([SegmentTrack]), never a picker.
     */
    val optionArt: (@Composable (id: String, ink: Color) -> Unit)? = null,
    /** A line on some options (by id), under their names on the picker's cards. */
    val optionDetails: Map<String, String>? = null,
    /** One more card at the end of the picker that does something else (Custom colour…), and what it does. */
    val pickerExtra: Pair<String, () -> Unit>? = null,
    /** For pictures that fill a screen: what R2 adjusts for an option (by id), or null where there is nothing to adjust. */
    val adjust: ((String) -> Adjustable?)? = null,
    /** For number rows the theme can decide: whether it does now. Null for rows without a "Theme" value. */
    val themed: Boolean? = null,
    /**
     * What the row is, in every language: its English label, which SettingsPlan places it by, focus and search jumps
     * remember it by, and English search finds it by. Pass it whenever [label] comes from the string resources
     * (docs/TRANSLATING.md); it never shows.
     */
    val en: String = label,
    /** For rows that open a page: what is on it, each thing with its value, for the side panel. Asked for as it is drawn. */
    val inside: (() -> List<Pair<String, String>>)? = null,
    /** Only says what is used: there is nothing to choose, so it offers no button either. */
    val fixed: Boolean = false,
    /** For choice rows: [value] says something else than the option chosen (it isn't working, say), so it shows. */
    val said: Boolean = false,
    /** A value that moves by itself (how far a scrape is), asked for where it is drawn: the pages are not made again for it. */
    val live: (() -> String?)? = null,
    val onClick: () -> Unit,
) {
    val kind: RowKind get() = when {
        toggle != null -> RowKind.Toggle
        slider != null -> RowKind.Slider
        options != null || onLeft != null || onRight != null -> RowKind.Choice
        opens -> RowKind.Link
        else -> RowKind.Action
    }

    /** A choice whose options all fit on the row, as a segmented control. One with a card more (Pick a folder…) has that only in the picker. */
    val segmented: Boolean get() = options != null && !said && pickerExtra == null && (optionArt != null || fitsOnRow(options))

    /** A choice with too many options (or too long) for the row: A opens [ChoicePicker]. */
    val picker: Boolean get() = options != null && !segmented

    /** What A does, for the hints. */
    val aLabel: String get() = action ?: when (kind) {
        RowKind.Toggle -> Tx.s(R.string.settings_a_switch)
        RowKind.Choice -> Tx.s(if (picker) R.string.common_choose else R.string.settings_a_next)
        RowKind.Slider -> Tx.s(R.string.settings_a_next)
        RowKind.Link -> Tx.s(R.string.settings_a_open)
        RowKind.Action -> Tx.s(R.string.settings_a_do)
    }

    /** The value as words (switches read On/Off). */
    val shownValue: String get() = if (toggle != null) onOff(toggle) else value
}

enum class RowKind { Toggle, Choice, Slider, Link, Action }

/**
 * A titled group of rows, every one of them shown: Settings folds nothing away (rarer rows get a short page of their
 * own instead, see SettingsPlan). [note] is a short aside shown next to the title ("For the icon grid").
 */
data class SettingSection(
    val title: String,
    val rows: List<SettingRow>,
    val icon: Glyph? = null,
    val note: String? = null,
    /** The group's English title, never shown: what SettingsPlan picks rows by (see [SettingRow.en]). */
    val en: String = title,
)

/**
 * The open Settings page's summary, which the details screen explains while nothing on the page has published a
 * row (the first frames after it opens, a gallery without a row, the selection reset when a screen opens).
 */
object SettingsIdle {
    private var last by mutableStateOf<Selected.Setting?>(null)

    /**
     * The summary to show: the page last opened, kept for screens reached from it (the sound tester, say), and
     * none on the page tiles, where the top bar shows Pip's greeting.
     */
    val page: Selected.Setting? get() = last.takeIf { Nav.inSettings && Nav.route != Route.Settings }

    /** Publishes [summary] from its page at [route], from the first frame it composes (not while it fades out). */
    @Composable
    fun Publish(summary: Selected.Setting, route: Route) {
        androidx.compose.runtime.SideEffect { if (Nav.route == route) last = summary }
    }
}

/** Settings screen state that outlives a screen: the row search jumped to. */
object SettingsUi {
    /** The row to pulse once (after a search jump), and a counter so the same row can pulse again. */
    var flashKey by mutableStateOf<String?>(null)
        private set
    var flashSerial by mutableIntStateOf(0)
        private set
    private var flashAt = 0L
    fun flash(key: String) { flashKey = key; flashSerial++; flashAt = android.os.SystemClock.uptimeMillis() }

    /** True for a short while after a jump to [key], so a row scrolled back into view later doesn't pulse again. */
    fun shouldFlash(key: String?) = key != null && key == flashKey && android.os.SystemClock.uptimeMillis() - flashAt < 2500
}

/** The focus key of a row: its group's and its own English names ([SettingRow.en]). Search uses the same keys. */
fun rowKey(section: String, label: String) = "$section/$label"

/**
 * [LibraryScan.scanning] as Settings sees it. Settings stays composed while hidden (KeptScreen), and Tandem rescans
 * every time you come back to it: read directly, the flag rebuilt every row of the hidden Settings twice per return
 * (about 10 ms of the main thread each). Here it only follows while Settings is open.
 */
@Composable
private fun settingsScanning(): Boolean {
    val seen = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { Nav.inSettings && LibraryScan.scanning }.collect { seen.value = it }
    }
    return seen.value
}

@Composable
fun librarySettings(onRescan: () -> Unit): SettingSection {
    val s = Store.settings
    val scanning = settingsScanning()
    // Recomposes only when the number changes, not on every change to a game's details (a scrape makes many).
    val gameCount by remember { androidx.compose.runtime.derivedStateOf { io.github.zahakj.tandem.Collections.visibleGames().size } }
    val manuals = io.github.zahakj.tandem.Manuals.count
    return SettingSection(Tx.s(R.string.settings_library), en = "Library", rows = listOf(
        choice(
            Tx.s(R.string.settings_library_sort), Glyph.Sort, Palette.Mint, Tx.s(R.string.settings_library_sort_help),
            SortOrder.entries.map { it.name to it.label }, s.sort.name,
            en = "Sort games by",
        ) { v -> Store.updateSettings { it.copy(sort = SortOrder.valueOf(v)) } }.copy(keywords = "order alphabetical recent system console platform"),
        toggle(
            Tx.s(R.string.settings_library_favs_first), Glyph.Heart, Palette.Peach, Tx.s(R.string.settings_library_favs_first_help), s.favoritesFirst,
            en = "Favorites first",
        ) { v -> Store.updateSettings { it.copy(favoritesFirst = v) } }.copy(keywords = "favorites favourites top pinned first sort order hearts"),
        toggle(
            Tx.s(R.string.settings_library_articles), Glyph.Text, Palette.Mint, Tx.s(R.string.settings_library_articles_help), s.ignoreArticles,
            en = "Ignore The and A",
        ) { v -> Store.updateSettings { it.copy(ignoreArticles = v) } }.copy(keywords = "articles the a an le la les der die das el los las sort name alphabetical"),
        SettingRow(
            Tx.s(R.string.settings_library_hidden),
            if (io.github.zahakj.tandem.Privacy.enabled) Tx.s(R.string.settings_library_hidden_private) else onOff(s.showHidden), Palette.Lavender, Glyph.Eye,
            toggle = if (io.github.zahakj.tandem.Privacy.enabled) null else s.showHidden,
            help = Tx.s(R.string.settings_library_hidden_help),
            keywords = "unhide hidden folders systems tuck away list",
            en = "Show hidden games",
        ) { toggleShowHidden() },
        SettingRow(
            Tx.s(R.string.settings_library_rescan),
            when {
                scanning -> Tx.s(R.string.settings_library_rescan_looking)
                manuals == 0 -> Tx.p(R.plurals.settings_library_games, gameCount)
                else -> Tx.s(R.string.settings_library_games_manuals, Tx.p(R.plurals.settings_library_games, gameCount), Tx.p(R.plurals.settings_library_manuals, manuals))
            },
            Palette.Mint, Glyph.Refresh,
            help = Tx.s(R.string.settings_library_rescan_help),
            keywords = "refresh scan reload find new games manual guide pdf cbz walkthrough instructions booklet faq book read",
            en = "Rescan games",
            onClick = onRescan,
        ),
        playlistsRow(androidx.compose.ui.platform.LocalContext.current),
    ))
}


/** What a status row says for an app's library ([io.github.zahakj.tandem.AppLibraries.Status]): its value and help. */
private class AppLibraryTexts(
    val found: Int, val shared: Int, val root: Int, val notInstalled: Int, val notInstalledHelp: Int,
    val needsRoot: Int, val needsRootHelp: Int, val off: Int, val checking: Int,
)

private fun appLibraryStatus(status: io.github.zahakj.tandem.AppLibraries.Status, t: AppLibraryTexts): Pair<String, String> = when (status) {
    is io.github.zahakj.tandem.AppLibraries.Status.Found -> Tx.p(t.found, status.count) to Tx.s(if (status.shared) t.shared else t.root)
    io.github.zahakj.tandem.AppLibraries.Status.NotInstalled -> Tx.s(t.notInstalled) to Tx.s(t.notInstalledHelp)
    io.github.zahakj.tandem.AppLibraries.Status.NeedsRoot -> Tx.s(t.needsRoot) to Tx.s(t.needsRootHelp)
    io.github.zahakj.tandem.AppLibraries.Status.Off -> onOff(false) to Tx.s(t.off)
    io.github.zahakj.tandem.AppLibraries.Status.Checking -> Tx.s(R.string.settings_library_rescan_looking) to Tx.s(t.checking)
}

/**
 * DroidDeck's installed games in the Windows system (AppLibraries.kt): what Tandem found there, every store counted,
 * and the switch. A on the status looks again (a rescan).
 */
@Composable
fun droidDeckSettings(onRescan: () -> Unit): SettingSection {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val on = io.github.zahakj.tandem.data.SystemPrefs.data.droidDeck
    val scanning = settingsScanning()
    val (value, help) = appLibraryStatus(io.github.zahakj.tandem.AppLibraries.droidDeck, AppLibraryTexts(
        R.plurals.library_droiddeck_found, R.string.library_droiddeck_help_shared, R.string.library_droiddeck_help_shared,
        R.string.library_droiddeck_not_installed, R.string.library_droiddeck_help_not_installed,
        needsRoot(R.string.library_droiddeck_needs_root), needsRoot(R.string.library_droiddeck_help_needs_root, help = true),
        R.string.library_droiddeck_help_off, R.string.library_droiddeck_help_checking,
    ))
    return SettingSection("DroidDeck", rows = listOf( // tx-ok: an app's name
        SettingRow(
            Tx.s(R.string.library_droiddeck_status), if (scanning) Tx.s(R.string.settings_library_rescan_looking) else value, Palette.Sky, Glyph.Refresh,
            help = help,
            keywords = "droiddeck steam epic gog amazon xbox ubisoft ea rockstar battlenet itch gamejolt proton pc windows games installed import root library store",
            en = "DroidDeck library",
            onClick = onRescan,
        ),
        toggle(
            Tx.s(R.string.library_droiddeck_show), Glyph.Cartridge, Palette.Sky, Tx.s(R.string.library_droiddeck_show_help), on,
            en = "Show DroidDeck games",
        ) { v ->
            io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(droidDeck = v) }
            LibraryScan.request(ctx, announce = false, onlyIfChanged = false)
        }.copy(keywords = "droiddeck steam epic gog amazon store pc windows games import automatic"),
    ))
}

/**
 * GameNative's downloaded games in the Windows system (AppLibraries.kt): what Tandem found there, every store counted,
 * and the switch. A on the status looks again (a rescan).
 */
@Composable
fun gameNativeSettings(onRescan: () -> Unit): SettingSection {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val on = io.github.zahakj.tandem.data.SystemPrefs.data.gameNative
    val scanning = settingsScanning()
    // GameNative has no provider: it is always read with root.
    val (value, help) = appLibraryStatus(io.github.zahakj.tandem.AppLibraries.gameNative, AppLibraryTexts(
        R.plurals.library_gamenative_found, R.string.library_gamenative_help_root, R.string.library_gamenative_help_root,
        R.string.library_gamenative_not_installed, R.string.library_gamenative_help_not_installed,
        needsRoot(R.string.library_gamenative_needs_root), needsRoot(R.string.library_gamenative_help_needs_root, help = true),
        R.string.library_gamenative_help_off, R.string.library_gamenative_help_checking,
    ))
    return SettingSection("GameNative", rows = listOf( // tx-ok: an app's name
        SettingRow(
            Tx.s(R.string.library_gamenative_status), if (scanning) Tx.s(R.string.settings_library_rescan_looking) else value, Palette.Sky, Glyph.Refresh,
            help = help,
            keywords = "gamenative steam epic gog amazon pc windows games downloaded installed import root library store",
            en = "GameNative library",
            onClick = onRescan,
        ),
        toggle(
            Tx.s(R.string.library_gamenative_show), Glyph.Cartridge, Palette.Sky, Tx.s(R.string.library_gamenative_show_help), on,
            en = "Show GameNative games",
        ) { v ->
            io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(gameNative = v) }
            LibraryScan.request(ctx, announce = false, onlyIfChanged = false)
        }.copy(keywords = "gamenative steam epic gog amazon store pc windows games import automatic"),
    ))
}


@Composable
fun dataSettings(): SettingSection {
    return SettingSection(Tx.s(R.string.settings_data), en = "Your data", rows = listOf(
        SettingRow(
            Tx.s(R.string.settings_data_import),
            if (DataJobs.busy == "import") Tx.s(R.string.settings_data_importing) else listOfNotNull(
                "Cocoon".takeIf { SystemPrefs.data.cocoonDetails }, "ES-DE".takeIf { SystemPrefs.data.esDeDetails }, // tx-ok: app names
            ).joinToString(" · ").ifEmpty { Tx.s(R.string.common_off) },
            Palette.Sky, icon = Glyph.Download,
            help = Tx.s(R.string.settings_data_import_help),
            keywords = "gamelist xml es-de emulationstation metadata",
            en = "Import details",
        ) {
            if (!SystemPrefs.data.cocoonDetails && !SystemPrefs.data.esDeDetails) Toasts.show(Tx.s(R.string.library_take_import_off))
            else DataJobs.run("import", Tx.s(R.string.settings_data_importing_details), { Importer.importAll(Libraries.all.orEmpty()).games }) { n ->
                if (n > 0) Tx.p(R.plurals.settings_data_imported, n) else Tx.s(R.string.settings_data_import_none)
            }
        },
        SettingRow(
            Tx.s(R.string.settings_data_back_up),
            if (DataJobs.busy == "backup") Tx.s(R.string.settings_data_saving) else "ROMs/tandem/backup", // tx-ok: a folder
            Palette.Sky, icon = Glyph.Save,
            help = Tx.s(R.string.settings_data_back_up_help),
            keywords = "back up tandem backup export save copy snapshot layout folders",
            opens = true,
            en = "Back up",
        ) { BackupUi.openBackUp() },
        SettingRow(
            Tx.s(R.string.settings_data_restore),
            Tx.s(if (DataJobs.busy == "restore") R.string.settings_data_restoring else R.string.settings_data_restore_pick),
            Palette.Sky, icon = Glyph.Restore,
            help = Tx.s(R.string.settings_data_restore_help),
            keywords = "restore backup import load snapshot undo",
            opens = true,
            en = "Restore",
        ) { BackupUi.openRestore() },
    ))
}

@Composable
fun aboutSettings(): SettingSection {
    return SettingSection(Tx.s(R.string.settings_about), en = "About", rows = listOf(
        accessRow(),
    ) + updateRows().ifEmpty {
        listOf(
            SettingRow(
                Tx.s(R.string.settings_about_tandem), Tx.s(R.string.settings_about_version, io.github.zahakj.tandem.BuildConfig.VERSION_NAME),
                Palette.Lavender, icon = Glyph.Heart,
                help = Tx.s(R.string.settings_about_help), keywords = "version license open source credits",
                en = "About Tandem",
            ) { Toasts.show(Tx.s(R.string.settings_about_hi)) },
        )
    } + io.github.zahakj.tandem.ui.whatsnew.whatsNewRows() + setupRow() + reportRow() + handbookRow())
}

/** The first setup once more (ui/setup/Setup.kt). */
@Composable
private fun setupRow(): SettingRow {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return SettingRow(
        Tx.s(R.string.start_again), "", Palette.Mint, icon = Glyph.Restore,
        help = Tx.s(R.string.start_again_line),
        keywords = "setup first run welcome wizard start over", opens = true, en = "Run setup again",
    ) { io.github.zahakj.tandem.ui.setup.Setup.runAgain(ctx) }
}

/** The Handbook (HandbookScreen.kt): the guide, read on the handheld. */
@Composable
private fun handbookRow(): SettingRow = SettingRow(
    Tx.s(R.string.handbook_title), "", Palette.Mint, Glyph.Handbook,
    help = Tx.s(R.string.handbook_row_help),
    keywords = "handbook help manual guide docs documentation instructions how to faq tutorial explain learn",
    opens = true, action = Tx.s(R.string.handbook_read),
    en = "Handbook",
) { HandbookUi.open() }

/** Send a bug report (BugReport.kt): a redacted zip in ROMs/tandem/reports, shared only if asked. */
@Composable
private fun reportRow(): SettingRow {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return SettingRow(
        Tx.s(R.string.settings_report), Tx.s(R.string.settings_report_value), Palette.Peach, Glyph.Info,
        help = Tx.s(R.string.settings_report_help),
        keywords = "bug report log logcat crash problem issue github send share debug help support adb",
        action = Tx.s(R.string.settings_report_action),
        en = "Send a bug report",
    ) { io.github.zahakj.tandem.BugReport.make(ctx) }
}

/**
 * Updates (this version, where an update stands, and A to check) and Check automatically (Updates.kt), standing in
 * for About Tandem; none in a build without the updater (F-Droid), which shows About Tandem instead.
 */
@Composable
private fun updateRows(): List<SettingRow> {
    if (!io.github.zahakj.tandem.BuildConfig.SELF_UPDATE) return emptyList()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val updates = io.github.zahakj.tandem.Updates
    val found = updates.found
    return listOf(
        SettingRow(
            Tx.s(R.string.settings_updates), updates.statusLine(), Palette.Lavender, icon = Glyph.Download,
            help = Tx.s(R.string.settings_updates_help, io.github.zahakj.tandem.BuildConfig.VERSION_NAME),
            keywords = "update upgrade new version release download install github check now about license open source credits",
            action = Tx.s(if (found != null) R.string.settings_updates_see else R.string.settings_updates_check),
            en = "Updates",
        ) { if (found != null) UpdatePopup.show() else updates.check(ctx) },
        toggle(
            Tx.s(R.string.settings_updates_auto), Glyph.Refresh, Palette.Lavender, Tx.s(R.string.settings_updates_auto_help),
            Store.settings.checkUpdates,
            en = "Check automatically",
        ) { on -> Store.updateSettings { it.copy(checkUpdates = on) } }.copy(keywords = "check for updates automatic daily hours github notification notify"),
    )
}

/** On or Off, in Tandem's language. */
fun onOff(b: Boolean) = Tx.s(if (b) R.string.common_on else R.string.common_off)

/**
 * Slow data work from Settings (import, backup, restore): runs off the main thread with a toast when it starts and
 * when it's done, one at a time, so the screen never freezes and a second press can't start it twice.
 */
object DataJobs {
    var busy by mutableStateOf<String?>(null)
        private set

    fun <T> run(id: String, starting: String, work: () -> T, done: (T) -> String) {
        if (busy != null) { Toasts.show(Tx.s(R.string.settings_job_busy)); return }
        busy = id
        Toasts.show(starting)
        kotlinx.coroutines.MainScope().launch {
            val result = runCatching { withContext(Dispatchers.IO) { work() } }
            busy = null
            Toasts.show(result.fold(done) { Tx.s(R.string.settings_job_failed, it.message ?: Tx.s(R.string.settings_job_unknown)) })
        }
    }
}

/**
 * One row of the settings list. The first row of a group carries the group's [heading], drawn above it in the same
 * list item, so highlighting the row brings its heading into view in the same scroll (see [showsFromTop]).
 */
private class SettingsLine(val section: SettingSection, val row: SettingRow, val heading: SettingSection?) {
    val key = rowKey(section.en, row.en)
}

/**
 * The measures every Settings screen is laid out with (the home, its pages, search, game folders, button rebinding),
 * so icons, names, values and panels line up from one to the next. Change them here, never on one screen.
 */
object SettingsGrid {
    /** From the screen's edges to the list and to the panel. */
    val Start = 14.dp
    val End = 22.dp

    /** Between the list and the panel, and how they share the width. */
    val Gutter = 8.dp
    const val List = 1.4f
    const val Panel = 0.8f

    /** Under the list's last row, and under the panel. */
    val ListBottom = 22.dp
    val PanelBottom = 22.dp

    /** A row: its height, its padding (the start is [rowIconInset]), the gap after its icon and between rows. */
    val RowHeight = 50.dp
    val RowEnd = 14.dp
    val RowPadding = 9.dp
    val IconGap = 12.dp
    val RowGap = 8.dp
    val RowShape = RoundedCornerShape(16.dp)

    /** The column at a row's end for its mark (a grid, a chevron), so the values before the marks end together. */
    val Mark = 14.dp
    val MarkGap = 6.dp

    /** A chevron fills only the middle of its square: moved out this much, its tip ends where a switch does. */
    val ChevronOut = 4.dp

    /** The panel: its corners and padding, its header's height and icon, and the gap between its bands. */
    val PanelShape = RoundedCornerShape(24.dp)
    val PanelPadding = 18.dp
    val PanelHeader = 52.dp
    val PanelIcon = 44.dp
    val PanelGap = 12.dp

    /** The lines of help a panel keeps room for, always, so the picture below never moves. */
    const val HELP_LINES = 3
}

/** The row holding a Settings screen's list and its panel ([SettingsPanel]). */
val settingsPane = Modifier.fillMaxSize().padding(start = SettingsGrid.Start, end = SettingsGrid.End)

/** The rounded panel beside a Settings list, the same place and size on every screen, with the gap before it. */
@Composable
fun RowScope.SettingsPanel(content: @Composable BoxScope.() -> Unit) {
    Spacer(Modifier.width(SettingsGrid.Gutter))
    Box(
        Modifier.weight(SettingsGrid.Panel).fillMaxHeight().padding(top = FocusRoom, bottom = SettingsGrid.PanelBottom)
            .clip(SettingsGrid.PanelShape).background(Palette.Card.copy(alpha = 0.72f)).padding(SettingsGrid.PanelPadding),
        content = content,
    )
}

/** The top of a panel: icon, name and value. Names are all one size; one too long for its line takes a second, and the header grows by it. */
@Composable
fun PanelHeader(glyph: Glyph?, color: Color, title: String, value: String = "", valueColor: Color = color) {
    Row(Modifier.fillMaxWidth().heightIn(min = SettingsGrid.PanelHeader), verticalAlignment = Alignment.CenterVertically) {
        if (glyph != null) { GlyphChip(glyph, color, SettingsGrid.PanelIcon); Spacer(Modifier.width(SettingsGrid.IconGap)) }
        Column(Modifier.weight(1f)) {
            ShrinkText(title, MaterialTheme.typography.titleLarge, maxLines = 2, minScale = if (oneNarrow) 0.62f else 0.78f)
            if (value.isNotBlank()) ShrinkText(value, MaterialTheme.typography.titleSmall, color = valueColor, maxLines = if (oneNarrow) 2 else 1, minScale = if (oneNarrow) 0.8f else 0.6f)
        }
    }
}

/**
 * A panel's content for [key]. A new key replaces the old content in one frame, with no fade: two texts are never drawn
 * over each other, and walking down a list never dims the panel.
 */
@Composable
fun PanelSwap(key: Any?, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) { androidx.compose.runtime.key(key) { content() } }
}

/** The help under a panel's name: a band of a fixed height, the text a size down before any of it is cut. */
@Composable
fun PanelHelp(text: String?) {
    val style = MaterialTheme.typography.bodyMedium
    val line = if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * 1.4f
    val height = with(LocalDensity.current) { line.toDp() * SettingsGrid.HELP_LINES }
    Box(Modifier.fillMaxWidth().height(height)) {
        if (!text.isNullOrBlank()) ShrinkText(text, style, color = Palette.Muted, maxLines = SettingsGrid.HELP_LINES + 1)
    }
}

/**
 * The place L2 ([by] -1) or R2 (+1) takes the highlight to in a list of [size] rows whose groups begin at [starts]:
 * the group's first row, then the group before it, or the next group's first row. The groups go round, as the pages do
 * with L1 and R1; a list of one group goes to its ends.
 */
internal fun groupJump(starts: List<Int>, at: Int, size: Int, by: Int): Int =
    when {
        by > 0 -> starts.firstOrNull { it > at } ?: if (starts.size > 1) 0 else size - 1
        at > 0 -> starts.lastOrNull { it < at } ?: 0
        else -> starts.lastOrNull() ?: 0
    }

/**
 * How much room focus scrolling keeps around the highlighted settings row: two rows with their gaps and the edge fade.
 * The highlight moves in one frame and the list glides after it, so with room for one row the ring sat half off the
 * edge until the list caught up (a held D-pad, a row under a heading). With two, the row it lands on is always whole.
 */
val SettingsScrollRoom = (SettingsGrid.RowHeight + SettingsGrid.RowGap) * 2 + FadeEdge

/**
 * The two-pane settings layout: grouped rows on the left, every one of them shown, and on the right a panel that
 * explains the highlighted setting (with a live preview where one helps). [header] adds extra items above the
 * sections (the theme gallery on Look & feel) and may report focus through its callback to change the side panel.
 */
@Composable
fun SettingsLayout(
    routeKey: String,
    sections: List<SettingSection>,
    sidePanelFallback: @Composable () -> Unit = { AboutPanel() },
    /**
     * Items above the sections (galleries). [header] must add exactly one list item per entry of [headerKeys], each
     * entry listing the focus keys inside that item; it gets the focus target and a callback for when one of them
     * is focused. Each item brings its own title along when highlighted ([showsFromTop]).
     */
    header: (LazyListScope.(target: String?, onFocusKey: (String) -> Unit) -> Unit)? = null,
    headerKeys: List<List<String>> = emptyList(),
    headerRow: (String) -> SettingRow? = { null },
) {
    // Written as the highlight moves and read only by the side panel, so a move doesn't recompose the list.
    val focusedKey = remember { mutableStateOf(FocusMemory.get(routeKey)) }
    val lines = sections.flatMap { s -> s.rows.mapIndexed { i, r -> SettingsLine(s, r, heading = s.takeIf { i == 0 }) } }
    // Rows come and go (signing in adds some); the remembered item, or its neighbour, gets focus and is scrolled to.
    // Galleries and rows share one target, so focus can never end up nowhere.
    val target = rememberFocusTarget(routeKey, headerKeys.flatten() + lines.map { it.key })
    val state = rememberRouteListState(routeKey)
    run {
        var index = headerKeys.indexOfFirst { target != null && target in it }
        if (index < 0) lines.indexOfFirst { it.key == target }.takeIf { it >= 0 }?.let { index = headerKeys.size + it }
        KeepInView(state, index, room = SettingsScrollRoom)
    }
    val onFocus: (String, SettingRow?) -> Unit = { key, row ->
        FocusMemory.remember(routeKey, key)
        // While the D-pad is held the side panel and the bottom screen wait for the highlight to rest (Selection.follow):
        // a new panel (and its live preview) for every row passed made each frame of the glide down the list late.
        Selection.follow {
            focusedKey.value = key
            // The bottom screen explains the setting too.
            Selection.current = row?.let { Selected.Setting(it.label, it.shownValue, it.help, it.color, it.aLabel) } ?: Selected.Home
        }
    }
    // Y: Learn more, the row in the Handbook (HandbookScreen.kt). A gallery above the rows keeps its own Y.
    InterceptButtons(Nav.route.key == routeKey && !Nav.overlayOpen && Layers.top == null) { b ->
        // L2 / R2: the group before or after. The side panel shares R2, so its button may come in R2's place.
        val down = (b == Button.R2 || b == Button.SidePanel) && Buttons.has(Command.PageDown)
        if ((b == Button.L2 || down) && lines.isNotEmpty()) {
            val at = lines.indexOfFirst { it.key == FocusMemory.get(routeKey) }
            val by = if (down) 1 else -1
            // Up from the first row, or in a gallery above the rows, is an ordinary page up.
            if (by < 0 && at <= 0 && headerKeys.isNotEmpty()) return@InterceptButtons false
            val to = groupJump(lines.indices.filter { lines[it].heading != null }, at, lines.size, by)
            if (to != at) { FocusMemory.remember(routeKey, lines[to].key); Nav.focusTick++; Sounds.move() }
            return@InterceptButtons true
        }
        val line = if (b == Button.Y) lines.firstOrNull { it.key == focusedKey.value } else null
        val row = line?.row
        if (row != null) { HandbookUi.learn(row.en, SettingsCategories.idOf(Nav.route), line.section.en); Sounds.select() }
        row != null
    }
    Row(settingsPane) {
        ListScrolling(state, SettingsScrollRoom) {
            LazyColumn(
                // Rows scrolled under the top bar or off the bottom fade out instead of being cut in half.
                Modifier.weight(SettingsGrid.List).fillMaxHeight().fadingEdges(state),
                state = state,
                // Room on every side for the focused row to grow and glow (the fade mask clips to the list).
                contentPadding = PaddingValues(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom, bottom = SettingsGrid.ListBottom),
                verticalArrangement = Arrangement.spacedBy(SettingsGrid.RowGap),
            ) {
                // A gallery above the rows is explained on the details screen like a row (or, without a row of its own,
                // by the page's summary: see SettingsIdle).
                header?.invoke(this, target) { key -> onFocus(key, headerRow(key)) }
                // contentType lets the list reuse a scrolled-away row's layout for the next row of the same kind.
                itemsIndexed(lines, key = { _, it -> it.key }, contentType = { _, it -> if (it.heading != null) 1 else 0 }) { i, line ->
                    // The first row of the page (with no gallery above) brings the page's very top along.
                    val top = if (i == 0 && headerKeys.isEmpty()) FocusRoom else 0.dp
                    Column(if (line.heading != null || top > 0.dp) Modifier.showsFromTop(top) else Modifier) {
                        line.heading?.let { SettingsHeader(it.title, it.note, first = i == 0 && headerKeys.isEmpty()); Spacer(Modifier.height(SettingsGrid.RowGap)) }
                        SettingRowCard(line.row, Modifier.takesFocus(routeKey, line.key, line.key == target), flashKey = line.key) {
                            onFocus(line.key, line.row)
                        }
                    }
                }
            }
        }
        SettingsPanel {
            SettingsSide(focusedKey, lines, headerRow, sidePanelFallback)
        }
    }
}

/**
 * Whether the other screen, which says [said], goes on to [now], the highlighted row's new words; [was] is what they
 * were. Also when its button changes with them (Move, Stop), as long as it is this row that is spoken of.
 */
internal fun follows(said: Selected.Setting, was: Selected.Setting?, now: Selected.Setting): Boolean =
    said != now && said.title == now.title && (said.action == now.action || said == was)

/** The side panel for the highlighted row; its own scope, so the highlight moving recomposes only the panel. */
@Composable
private fun SettingsSide(focusedKey: androidx.compose.runtime.State<String?>, lines: List<SettingsLine>, headerRow: (String) -> SettingRow?, fallback: @Composable () -> Unit) {
    val key = focusedKey.value
    val grouped = remember(lines) { lines.count { it.heading != null } > 1 }
    val row = key?.let(headerRow) ?: lines.firstOrNull { it.key == key }?.row
    // A row's value changed while it is highlighted: the bottom screen says the new one.
    val now = row?.let { Selected.Setting(it.label, it.shownValue, it.help, it.color, it.aLabel) }
    val last = remember(key) { arrayOf(now) }
    LaunchedEffect(now) {
        val said = Selection.current as? Selected.Setting
        val was = last[0]
        last[0] = now
        if (now != null && said != null && follows(said, was, now)) Selection.current = now
    }
    SidePanel(key, row, grouped, fallback)
}

/** A section heading in a settings list: small and muted with a hairline, and an optional aside. The [first] on a page needs no room above. */
@Composable
fun SettingsHeader(title: String, note: String? = null, first: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 14.dp, bottom = 2.dp, start = rowIconInset, end = SettingsGrid.RowEnd)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Sentence case, muted: a heading, not shouted capitals.
            Text(title, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
            Spacer(Modifier.width(SettingsGrid.IconGap))
            Box(Modifier.weight(1f).height(1.dp).background(Palette.Muted.copy(alpha = 0.22f)))
            // The aside ends the same line, so the rows under it start where they do on every page.
            if (note != null && !oneNarrow) {
                Spacer(Modifier.width(SettingsGrid.IconGap))
                Box(Modifier.widthIn(max = 380.dp)) { ShrinkText(note, MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, minScale = 0.66f, textAlign = TextAlign.End) }
            }
        }
    }
}

/**
 * One settings row as a card: icon chip, label, and on the right what kind of row it is: a switch, every option as a
 * segmented control (or the value and a grid mark when A opens the picker), a slider for numbers, a chevron for
 * links. [flashKey] pulses the row once when search jumps to it.
 */
@Composable
fun SettingRowCard(row: SettingRow, modifier: Modifier = Modifier, flashKey: String? = null, onFocus: () -> Unit) {
    val stepper = row.onLeft != null || row.onRight != null
    // A jump from search pulses the row's outline twice, so the eye finds it.
    val flash = remember { Animatable(0f) }
    val serial = SettingsUi.flashSerial
    LaunchedEffect(serial) {
        if (SettingsUi.shouldFlash(flashKey)) {
            repeat(2) { flash.animateTo(1f, Motion.timed(260)); flash.animateTo(0f, Motion.timed(420)) }
        }
    }
    FocusCard(
        modifier.fillMaxWidth().onPreviewKeyEvent { e ->
            // Left and Right step the way the arrow points: in right to left the options and the slider run leftwards.
            val handler = when (e.sideStep()) { -1 -> row.onLeft; 1 -> row.onRight; else -> null }
            if (handler == null) return@onPreviewKeyEvent false
            if (e.type == KeyEventType.KeyDown) { handler(); Sounds.toggle() }
            true
        },
        glow = row.color, shape = SettingsGrid.RowShape, lifts = false, onFocus = onFocus,
        onClick = { row.onClick(); if (row.toggle != null) Sounds.toggle(!row.toggle) },
    ) { focused ->
        Row(
            Modifier.fillMaxWidth()
                .border(2.dp, row.color.copy(alpha = flash.value * 0.9f), SettingsGrid.RowShape)
                .heightIn(min = SettingsGrid.RowHeight)
                .padding(start = rowIconInset, end = SettingsGrid.RowEnd, top = SettingsGrid.RowPadding, bottom = SettingsGrid.RowPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (row.icon != null) {
                GlyphChip(row.icon, row.color)
                Spacer(Modifier.width(SettingsGrid.IconGap))
            }
            val narrow = oneNarrow
            LabelAndEnd(Modifier.weight(1f), under = narrow && row.kind != RowKind.Toggle) {
                Text(
                    row.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.Text,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                when {
                    row.kind == RowKind.Toggle -> Toggle(row.toggle == true, row.color)
                    row.slider != null -> ValueTrack(row.slider, row.color, value = row.value, themed = row.themed, focused = focused, trackWidth = 132.dp)
                    // On a narrow screen long names shrink past reading side by side: then the value alone, between its arrows.
                    row.segmented && !(narrow && row.optionArt == null && row.options.orEmpty().sumOf { labelWidth(it.second) } > 15) -> {
                        val options = row.options.orEmpty()
                        val art = row.optionArt
                        SegmentTrack(
                            options.map { it.second }, options.indexOfFirst { it.first == row.selected }, row.color, Modifier.widthIn(max = 360.dp),
                            art = art?.let { a -> { i: Int, ink: Color -> a(options[i].first, ink) } },
                        ) { i ->
                            val id = options[i].first
                            if (id != row.selected) { row.pick?.invoke(id); Sounds.toggle() }
                        }
                    }
                    row.picker && narrow -> ValuePill(row.value, row.color)
                    row.picker -> PickValue(row.value, row.color, Modifier.widthIn(max = 240.dp))
                    // A row that steps without saying its options (built outside Settings, like the smart folder form).
                    else -> Row(Modifier.widthIn(max = 220.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (stepper) GlyphIcon(Glyph.Back, if (focused) row.color else Palette.Muted.copy(alpha = 0.35f), Modifier.size(SettingsGrid.Mark))
                        if (stepper) Spacer(Modifier.width(SettingsGrid.MarkGap))
                        val said = row.live?.invoke() ?: row.value
                        if (said.isNotEmpty()) ValuePill(said, row.color, Modifier.weight(1f, fill = false))
                        if (stepper) Spacer(Modifier.width(SettingsGrid.MarkGap))
                        if (stepper) GlyphIcon(Glyph.Chevron, if (focused) row.color else Palette.Muted.copy(alpha = 0.35f), Modifier.offset(x = SettingsGrid.ChevronOut).size(SettingsGrid.Mark))
                        if (row.kind == RowKind.Link && !narrow) {
                            Spacer(Modifier.width(SettingsGrid.MarkGap))
                            GlyphIcon(Glyph.Chevron, Palette.Muted, Modifier.offset(x = SettingsGrid.ChevronOut).size(SettingsGrid.Mark))
                        }
                    }
                }
                // Its mark stays at the row's end when the value goes under the label.
                if (narrow && row.picker) GlyphIcon(Glyph.Grid, row.color.copy(alpha = 0.8f), Modifier.size(SettingsGrid.Mark))
                else if (narrow && row.kind == RowKind.Link) GlyphIcon(Glyph.Chevron, Palette.Muted, Modifier.offset(x = SettingsGrid.ChevronOut).size(SettingsGrid.Mark))
            }
        }
    }
}

/**
 * A row's label and the control at its end. The control is measured first but may not take the room the label
 * needs: the label keeps its own width up to half the row, and the control fits what is left (a segmented control
 * shrinks its options to it). With [under] (a small screen) a control that would have to shrink or break beside the
 * whole label goes under it instead, at its own size. A third part is the row's mark, always at the end.
 */
@Composable
internal fun LabelAndEnd(modifier: Modifier, under: Boolean = false, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = 10.dp.roundToPx()
        val mark = measurables.getOrNull(2)?.measure(Constraints())
        val total = constraints.maxWidth - (mark?.let { it.width + SettingsGrid.MarkGap.roundToPx() } ?: 0)
        val label = measurables[0]
        val end = measurables.getOrNull(1)
        val wants = if (under) end?.maxIntrinsicWidth(Constraints.Infinity) ?: 0 else 0
        if (wants > 0 && end != null && label.maxIntrinsicWidth(Constraints.Infinity) + gap + wants > total) {
            val labelP = label.measure(Constraints(maxWidth = total))
            val endP = end.measure(Constraints(maxWidth = total))
            val h = labelP.height + 4.dp.roundToPx() + endP.height
            return@Layout layout(constraints.maxWidth, h) {
                labelP.placeRelative(0, 0)
                endP.placeRelative(0, h - endP.height)
                mark?.placeRelative(constraints.maxWidth - mark.width, (h - mark.height) / 2)
            }
        }
        val keep = minOf(label.maxIntrinsicWidth(Constraints.Infinity), total / 2)
        val endP = end?.measure(Constraints(maxWidth = (total - keep - gap).coerceAtLeast(0)))
        val endW = endP?.let { it.width + gap } ?: 0
        val labelP = label.measure(Constraints(maxWidth = (total - endW).coerceAtLeast(0)))
        val h = maxOf(labelP.height, endP?.height ?: 0, mark?.height ?: 0)
        layout(constraints.maxWidth, h) {
            // Relative: the label at the start, the control at the end, whichever side that is.
            labelP.placeRelative(0, (h - labelP.height) / 2)
            endP?.placeRelative(total - endP.width, (h - endP.height) / 2)
            mark?.placeRelative(constraints.maxWidth - mark.width, (h - mark.height) / 2)
        }
    }
}

/** A value beside a row's label: a size down, then two lines, before any of it is cut. It ends flush with the row. */
@Composable
fun ValuePill(text: String, color: Color, modifier: Modifier = Modifier) {
    // Plain words now, quiet beside the label (the row's colour is on its icon).
    Box(modifier.padding(vertical = 3.dp)) {
        ShrinkText(text, MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 2, textAlign = TextAlign.End)
    }
}

/** An on/off switch whose knob slides across. */
@Composable
fun Toggle(on: Boolean, color: Color) {
    val x by animateDpAsState(if (on) 18.dp else 0.dp, Motion.focus(), label = "knob")
    val track by animateColorAsState(if (on) color else Palette.Muted.copy(alpha = 0.35f), Motion.fade(180), label = "track")
    Box(Modifier.size(width = 42.dp, height = 24.dp).clip(CircleShape).background(track).padding(3.dp)) {
        Box(Modifier.offset(x = x).size(18.dp).clip(CircleShape).background(if (on) Palette.OnAccent else Palette.Text))
    }
}

/**
 * Explains the highlighted setting. The panel is laid out in fixed bands ([PanelHeader], [PanelHelp], what the row
 * has to show), the same places for every row, and a picture is scaled down to the space it gets, so nothing moves from row to row or spills over. [key] is the row's own (two rows may share a name); [grouped]: L2 / R2 have groups to go between.
 */
@Composable
private fun SidePanel(key: String?, row: SettingRow?, grouped: Boolean, fallback: @Composable () -> Unit) {
    PanelSwap(key.takeIf { row != null }) {
        if (row == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { fallback() } else SidePanelContent(row, grouped)
    }
}

@Composable
private fun SidePanelContent(r: SettingRow, grouped: Boolean) {
    Column(Modifier.fillMaxSize()) {
        PanelHeader(r.icon, r.color, r.label, r.shownValue)
        Spacer(Modifier.height(SettingsGrid.PanelGap))
        PanelBody(r)
        // The hints go to the details screen (HintsBelow), the only screen with button hints.
        HintsBelow.Show(ownsA = true) { SettingsHintItems(r, grouped) }
    }
}

/**
 * The button hints under the side panel: how this kind of row changes (◀▶ along the options on the row or a number's
 * track, else what A does), search and back. One of the two, so the hints keep to one line. A is coral only on a row
 * that takes something away ([SettingsPlan.careful]).
 */
@Composable
fun SettingsHintItems(r: SettingRow?, grouped: Boolean = false) {
    if (r != null) {
        val ink = if (r.en in SettingsPlan.careful) Palette.Peach else Palette.Mint
        val steps = r.onLeft != null || r.onRight != null
        if (r.fixed) Unit
        else if (steps && !r.picker) ButtonHint("◀▶", Tx.s(if (r.kind == RowKind.Slider) R.string.settings_hint_adjust else R.string.settings_hint_change), ink)
        else ButtonHint("A", r.aLabel, ink)
    }
    if (grouped) { PairHint("L2", "R2", Tx.s(R.string.settings_hint_groups), Palette.Lavender) }
    if (r != null) ButtonHint("Y", Tx.s(R.string.handbook_learn_more), Palette.Butter)
    ButtonHint("X", Tx.s(R.string.settings_hint_search), Palette.Sky, glyph = Glyph.Search)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

/**
 * Lays [content] out at the full width and its natural height, then scales it down (keeping its shape) when that
 * height doesn't fit. It keeps to the top of the space, so previews of any size begin at the same line.
 */
@Composable
fun FitInside(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier.clipToBounds()) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else Constraints.Infinity
        val placeables = measurables.map { it.measure(Constraints(maxWidth = width)) }
        val natural = placeables.maxOfOrNull { it.height } ?: 0
        val boxH = if (height == Constraints.Infinity) natural else height
        layout(width, boxH) {
            placeables.forEach { p ->
                val scale = if (p.height > boxH && p.height > 0) boxH.toFloat() / p.height else 1f
                val x = (width - p.width) / 2
                p.placeWithLayer(x, 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0.5f, 0f) }
            }
        }
    }
}

@Composable
private fun AboutPanel() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Pip(104.dp)
        Spacer(Modifier.height(10.dp))
        Text("Tandem", style = MaterialTheme.typography.titleLarge) // tx-ok: the app's name
        Text(Tx.s(R.string.settings_about_panel), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center)
    }
}
