package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import java.io.File

/**
 * A whole home saved under a name, to come back to with one press (Look & feel › Setups): the layout and the theme
 * with every look setting, the wallpapers, the icons (system art and the app icon pack), the other screen's style,
 * the dock (its apps and whether it shows) and the widgets. What isn't how the home looks stays as it is when a
 * setup comes back: buttons and their swaps, the screens' roles, sounds and music ([SetupRules.restore]).
 */
@Serializable
data class SavedSetup(
    val id: String,
    val name: String,
    /** When it was saved (ms since 1970). */
    val saved: Long = 0,
    val look: Look = Look(),
    /** [Settings.bottomMode]. */
    val bottomMode: String = "details",
    val showTitles: Boolean = false,
    val keepCoverRatio: Boolean = false,
    /** [HomeSettings.dock]: null for the starting set. */
    val dock: List<String>? = null,
    val showDock: Boolean = true,
    /** [WidgetConfig.widgets]: null for the starting set. */
    val widgets: List<Widget>? = null,
    val widgetsOnHome: Boolean = true,
    val widgetRows: Int = 0,
)

/** Saving and wearing a setup, as plain functions of the stores' data (SetupsTest). */
object SetupRules {
    /** The home as it is now, as a setup named [name]. */
    fun capture(id: String, name: String, now: Long, settings: Settings, home: HomeSettings, widgets: WidgetConfig) = SavedSetup(
        id = id, name = name, saved = now, look = settings.look,
        bottomMode = settings.bottomMode, showTitles = settings.showTitles, keepCoverRatio = settings.keepCoverRatio,
        dock = home.dock, showDock = home.showDock,
        widgets = widgets.widgets, widgetsOnHome = widgets.homeEnabled, widgetRows = widgets.homeRows,
    )

    /**
     * [settings], [home] and [widgets] with [setup] put on: its look, except what is about buttons, screens and sound,
     * which stays as it is now; its dock and widgets, the Up next list and everything else kept.
     */
    fun restore(setup: SavedSetup, settings: Settings, home: HomeSettings, widgets: WidgetConfig): Triple<Settings, HomeSettings, WidgetConfig> {
        val now = settings.look
        val look = setup.look.copy(
            prompts = now.prompts, hintStyle = now.hintStyle, hintsAt = now.hintsAt, zoomHintAt = now.zoomHintAt, cornerHints = now.cornerHints, swapAB = now.swapAB, swapXY = now.swapXY, xButton = now.xButton,
            singleScreen = now.singleScreen, swapScreens = now.swapScreens,
            sounds = now.sounds, soundVolume = now.soundVolume, soundPack = now.soundPack, soundFiles = now.soundFiles,
            music = now.music, musicVolume = now.musicVolume, myMusic = now.myMusic, soundtrack = now.soundtrack,
            soundtrackPicked = now.soundtrackPicked, musicShuffle = now.musicShuffle, placeMusic = now.placeMusic, pipVoice = now.pipVoice,
            gameSoundbites = now.gameSoundbites, gameSoundbiteVolume = now.gameSoundbiteVolume, gameSoundbiteDelayMs = now.gameSoundbiteDelayMs,
        )
        return Triple(
            settings.copy(look = look, bottomMode = setup.bottomMode, showTitles = setup.showTitles, keepCoverRatio = setup.keepCoverRatio),
            home.copy(dock = setup.dock, showDock = setup.showDock),
            widgets.copy(widgets = setup.widgets, homeEnabled = setup.widgetsOnHome, homeRows = setup.widgetRows),
        )
    }

    /** True when the home now looks as [setup] does (what [restore] would change is already so). */
    fun matches(setup: SavedSetup, settings: Settings, home: HomeSettings, widgets: WidgetConfig): Boolean =
        restore(setup, settings, home, widgets) == Triple(settings, home, widgets)

    /** A name not taken yet: [base] alone, else "[base] 2", "[base] 3"... ([numbered] writes it in the language). */
    fun freeName(base: String, taken: Collection<String>, numbered: (Int) -> String): String {
        if (base !in taken) return base
        var n = 2
        while (numbered(n) in taken) n++
        return numbered(n)
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun encode(list: List<SavedSetup>): String = json.encodeToString(list)

    /** The most setups one file may hold, and its size: far more than anybody saves by hand. */
    const val MOST = 500
    const val BYTES = 4L * 1024 * 1024
    private const val NAME = 1000
    private const val ID = 100
    private const val ITEMS = 1000

    /** What a file holds, and how many in it this Tandem can't read (one saved by a newer one). */
    class Read(val setups: List<SavedSetup>, val unread: Int)

    /** Each setup of [text] on its own, null for one that can't be read; null when it is no list at all. */
    private fun each(text: String): List<SavedSetup?>? =
        runCatching { json.parseToJsonElement(text).jsonArray.map { e -> runCatching { json.decodeFromJsonElement<SavedSetup>(e) }.getOrNull() } }.getOrNull()

    /** The setups of a backup's [text]; throws when it isn't a list as Tandem writes it. One that is not as Tandem saves it stays out. */
    fun read(text: String): Read {
        require(text.length <= BYTES) { "too large" }
        val list = requireNotNull(each(text)) { "not a list" }
        require(list.size <= MOST) { "too many" }
        val good = list.filterNotNull().filter { s ->
            s.id.isNotBlank() && s.id.length <= ID && s.name.isNotBlank() && s.name.length <= NAME && (s.dock?.size ?: 0) <= ITEMS && (s.widgets?.size ?: 0) <= ITEMS
        }
        return Read(good.distinct(), list.size - good.size)
    }

    /** Where [keepUnread] keeps what couldn't be read. */
    const val UNREAD = ".unread"

    /**
     * Before [file] is written over: when something in it can't be read, it is kept as it is beside it, the last such
     * file only. Throws when it couldn't be, and then it must not be written over.
     */
    fun keepUnread(file: File) {
        if (!file.isFile) return
        val text = file.readText()
        if (text.all { it.isWhitespace() || it.code == 0 } || each(text)?.all { it != null } == true) return
        val copy = File(file.path + UNREAD)
        // Larger than Tandem ever writes: no second one of it.
        if (file.length() > BYTES) { if (!file.renameTo(copy)) throw java.io.IOException("${file.name}: not kept") }
        else SafeSave.whole(copy) { file.copyTo(it, overwrite = true) }
    }

    /**
     * [now] with the setups of a backup added. Every one the player has stays as it is; one of the backup that is there
     * already is not added again, and one with a name or id that is taken gets a number. Throws when it would be too many.
     */
    fun join(now: List<SavedSetup>, backup: List<SavedSetup>): List<SavedSetup> {
        val more = backup.filter { b -> now.none { same(it, b) } }
        require(now.size + more.size <= MOST) { "too many" }
        val names = now.mapTo(HashSet()) { it.name }
        val ids = now.mapTo(HashSet()) { it.id }
        // One that gets a number keeps clear of those still to come, too.
        val allNames = names + more.map { it.name }
        val allIds = ids + more.map { it.id }
        return now + more.map { b ->
            val name = if (b.name in names) b.name.take(NAME - 10).let { base -> freeName(b.name, allNames + names) { "$base $it" } } else b.name
            val id = if (b.id in ids) b.id.take(ID - 10).let { base -> freeName(b.id, allIds + ids) { "$base-$it" } } else b.id
            names += name; ids += id
            b.copy(id = id, name = name)
        }
    }

    /** [mine] is [theirs], maybe under the number [join] gave it. */
    private fun same(mine: SavedSetup, theirs: SavedSetup): Boolean =
        mine.copy(id = "", name = "") == theirs.copy(id = "", name = "") &&
            (mine.name == theirs.name || mine.name.startsWith(theirs.name.take(NAME - 10) + " ") && mine.name.substringAfterLast(' ').toIntOrNull() != null)

    /** The saved setups in [text] that can be read. */
    fun decode(text: String): List<SavedSetup> = each(text)?.filterNotNull().orEmpty()
}

/** The saved setups, as `setups.json` in the app's files folder, kept the way [WidgetStore] keeps its own. */
object SetupStore {
    const val FILE = "setups.json"
    private val writer = SafeSave.writer()
    private var dir: File? = null

    var setups by mutableStateOf<List<SavedSetup>>(emptyList())
        private set

    /** Safe to call any number of times; reads the file once. */
    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        dir = ctx.applicationContext.filesDir
        reload()
    }

    fun reload() {
        val d = dir ?: return
        val list = File(d, FILE).takeIf { it.isFile }?.let { runCatching { SetupRules.decode(it.readText()) }.getOrNull() }.orEmpty()
        synchronized(this) { setups = list }
    }

    fun update(change: (List<SavedSetup>) -> List<SavedSetup>) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { change(setups).also { setups = it } }
        val d = dir ?: return
        val text = SetupRules.encode(snapshot)
        val f = File(d, FILE)
        writer.execute { SafeSave.text(f, writer) { SetupRules.keepUnread(f); text } }
    }

    fun newId(): String = "setup-" + java.lang.Long.toString(System.currentTimeMillis(), 36)
}
