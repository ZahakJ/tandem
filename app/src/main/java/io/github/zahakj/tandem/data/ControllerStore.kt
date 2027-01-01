package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.Binding
import io.github.zahakj.tandem.Bindings
import io.github.zahakj.tandem.Command
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Per-controller choices and the controller Home button (see Gamepads.kt and ControllerHomeService.kt). */
@Serializable
data class ControllerSettings(
    /** Controllers (by [android.view.InputDevice.getDescriptor]) whose A/B and X/Y are swapped inside Tandem. */
    val nintendo: Set<String> = emptySet(),
    /**
     * Names of those controllers, so Settings can still say which ones they are while they are away. The handheld's own
     * keeps its name here once its swap is off again, so its row stays.
     */
    val names: Map<String, String> = emptyMap(),
    /** Holding a controller's Home (guide) button: "recents" (Android's recent apps) or "switcher" (Tandem's). */
    val holdHome: String = "switcher",
    /** Controller passthrough (PadLink.kt): a connected controller plays as the built-in one without asking. */
    val usePads: Boolean = false,
    /** Passthrough ran through root once, because the player asked for it: a pad may be offered through root again. */
    val rootPads: Boolean = false,
    /**
     * Rebound commands (Bindings.kt): command name to its binding ("L1+R1+Select", "hold:Select", "" for no button).
     * Only the commands that differ from their default are here (see [io.github.zahakj.tandem.Bindings.stored]).
     */
    val bindings: Map<String, String> = emptyMap(),
    /** Whether Favorite's default button was settled for this setup ([ControllerStore.keepFavourite]). */
    val favouriteSettled: Boolean = false,
) {
    /** Favorite got a button in a new setup; in one from before it stays without, unless the player gave it one. */
    fun settled(first: Boolean): ControllerSettings = when {
        favouriteSettled -> this
        first || Command.Favourite.name in bindings -> copy(favouriteSettled = true)
        else -> copy(favouriteSettled = true, bindings = bindings + (Command.Favourite.name to ""))
    }

    /*
     * The handheld's own controller is known by its name: a Retroid's shares its numbers with a mouse of the maker's, and
     * Android then tells the two apart by which it found first, so its descriptor may be the other's after a restart.
     */

    /** The player once saved a swap for the handheld's own controller, called [name]. */
    fun remembers(descriptor: String, name: String?): Boolean = swapsOwn(descriptor, name) || names.values.any { it == name }

    /** The handheld's own controller, called [name], has A/B and X/Y swapped. */
    fun swapsOwn(descriptor: String, name: String?): Boolean = nintendo.any { k -> names[k]?.let { it == name } ?: (k == descriptor) }

    /** The swap of the handheld's own controller, on or off; its name stays, so Settings goes on listing it. */
    fun swapOwn(descriptor: String, name: String, on: Boolean): ControllerSettings {
        val mine = names.filterValues { it == name }.keys + descriptor
        return copy(nintendo = if (on) nintendo - mine + descriptor else nintendo - mine, names = names - mine + (descriptor to name))
    }
}

/** `controllers.json` in the app's files folder, written like [ExtrasStore]. Safe to init from the service too. */
object ControllerStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = SafeSave.writer()
    private var dir: File? = null

    var settings by mutableStateOf(ControllerSettings())
        private set

    /** Read on the main thread for every key, so kept as a plain set too. */
    @Volatile
    var nintendo: Set<String> = emptySet()
        private set

    /** What every command is bound to, read for every key (and from the service's key thread), so a plain field. */
    @Volatile
    var bindings: Map<Command, Binding?> = Bindings.defaults
        private set

    /** The same map as Compose state, so hints and the rebind page redraw when a binding changes. */
    var live by mutableStateOf(Bindings.defaults)
        private set

    fun binding(c: Command): Binding? = live[c]

    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        val d = ctx.applicationContext.filesDir
        dir = d
        val s = read(d)
        synchronized(this) { apply(s) }
    }

    private fun read(d: File): ControllerSettings {
        val file = File(d, "controllers.json")
        val s = SafeJson.read<ControllerSettings>(file, json) { ControllerSettings() }
        // A file, also one put back from a backup, is a setup from before.
        return if (file.exists()) s.settled(first = false) else s
    }

    /** Reads controllers.json again after a restore. Blocking. Root was given on the handheld the backup is from, maybe not on this one. */
    fun reload() {
        val s = read(dir ?: return)
        if (s.rootPads) update { s.copy(rootPads = false) } else synchronized(this) { apply(s) }
    }

    private fun apply(s: ControllerSettings) {
        settings = s
        nintendo = s.nintendo
        val map = Bindings.resolve(s.bindings)
        bindings = map
        live = map
    }

    /** Once at start: [first] for a new setup, where Favorite has its default button. */
    fun keepFavourite(first: Boolean) {
        if (settings.settled(first) != settings) update { it.settled(first) }
    }

    /** Stores [map] (Bindings.kt) as the live bindings. */
    fun setBindings(map: Map<Command, Binding?>) = update { it.copy(bindings = Bindings.stored(map)) }

    fun update(change: (ControllerSettings) -> ControllerSettings) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { change(settings).also { apply(it) } }
        val d = dir ?: return
        val text = json.encodeToString(snapshot)
        writer.execute { SafeSave.text(File(d, "controllers.json"), writer) { text } }
    }
}
