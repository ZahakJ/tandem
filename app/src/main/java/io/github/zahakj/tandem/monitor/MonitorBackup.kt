package io.github.zahakj.tandem.monitor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * The Monitor's settings in a backup (data/Backup.kt), plain and tested in MonitorBackupTest. What it shows goes to any
 * handheld. What its buttons are goes back only to the same model: a button's code, and whether the handheld has one of
 * its own, mean nothing on another. What was seen or agreed to on one handheld (its own button heard, AYN's panel
 * switched off, a focus to put back) is never in a backup.
 */
object MonitorBackup {
    /** Far more than the settings ever take. */
    const val BYTES = 64L * 1024
    private val json = Json

    class Held(/** The model it was made on ([MonitorDevice.name]). */ val handheld: String, val settings: MonitorSettings)

    fun write(s: MonitorSettings, handheld: String): String {
        val goes = s.copy(ownButton = false, savedFocus = null, savedFocusKeys = null, aynOff = false, aynChecked = false, debug = false)
        return JsonObject(mapOf("handheld" to JsonPrimitive(handheld), "settings" to json.parseToJsonElement(MonitorPrefs.encode(goes)))).toString()
    }

    /** Throws when [text] isn't the Monitor's part of a backup. One value that can't be read is its default. */
    fun read(text: String): Held {
        require(text.length <= BYTES) { "too large" }
        val o = json.parseToJsonElement(text).jsonObject
        return Held((o["handheld"] as? JsonPrimitive)?.contentOrNull.orEmpty(), MonitorPrefs.decode(o.getValue("settings").jsonObject.toString()))
    }

    /**
     * [now] with a backup's choices. [keys]: picked buttons reach Tandem now (its accessibility service is on).
     * [learned]: the middle button's own code ([MonitorPrefs.learnedKey]).
     */
    fun merge(back: Held, now: MonitorSettings, kind: DeviceKind, handheld: String, keys: Boolean, learned: Int? = null): MonitorSettings {
        val b = back.settings
        val s = now.copy(
            opens = b.opens.takeIf { it == MonitorSettings.OPENS_COMPANION || it == MonitorSettings.OPENS_MONITOR } ?: now.opens,
            screen = b.screen.takeIf { it == MonitorSettings.SCREEN_BOTTOM || it == MonitorSettings.SCREEN_TOP } ?: now.screen,
            fpsPill = b.fpsPill, brightTogether = b.brightTogether, brightStep = b.brightStep.takeIf { it in Brightness.STEPS } ?: now.brightStep,
            graph = b.graph, gpu = b.gpu, cpu = b.cpu, temps = b.temps, power = b.power, memory = b.memory,
        )
        if (handheld.isBlank() || back.handheld != handheld) return s
        return menu(b, panel(b, s, kind, keys), kind, learned)
    }

    /** What opens the panel, from the backup; [s]'s own where the backup's would open nothing and it opens something. */
    private fun panel(b: MonitorSettings, s: MonitorSettings, kind: DeviceKind, keys: Boolean): MonitorSettings {
        val theirs = s.copy(
            shortcut = ShortcutSource.of(b.shortcut)?.id, shortcutKey = key(b.shortcutKey), shortcutGesture = Gesture.entries.firstOrNull { it.id == b.shortcutGesture }?.id,
            middle = MiddleMode.entries.firstOrNull { it.id == b.middle }?.id ?: s.middle, middleAway = b.middleAway,
            oneOpens = b.oneOpens.takeIf { it == MonitorSettings.OPENS_MENU || it == MonitorSettings.OPENS_MONITOR },
        )
        fun picked(x: MonitorSettings) = Shortcuts.resolve(x, kind).let { it.source == ShortcutSource.Device || it.keyActive }
        // The handheld's own button opens Tandem's panel only while Tandem is Home or keeps it; the maker's panel on it is a choice.
        fun works(x: MonitorSettings) = picked(x) &&
            if (Shortcuts.resolve(x, kind).keyActive) keys else x.middle == MiddleMode.Ayn.id || Shortcuts.middle(x, kind) != MiddleMode.Ayn
        return when {
            // Off is a choice too, as long as the player made it.
            theirs.shortcut == ShortcutSource.Off.id || works(theirs) || !picked(s) || picked(theirs) && !works(s) -> theirs
            // The button that can't be heard yet is there to choose in Settings.
            !Shortcuts.resolve(s, kind).keyActive && theirs.shortcutKey != null -> s.copy(shortcutKey = theirs.shortcutKey, shortcutGesture = theirs.shortcutGesture)
            else -> s
        }
    }

    /** The menu over the game on its own button, which is never the panel's. */
    private fun menu(b: MonitorSettings, s: MonitorSettings, kind: DeviceKind, learned: Int?): MonitorSettings {
        val key = key(b.menuKey)
        val m = if (b.menu && key == null) s else s.copy(menu = b.menu, menuKey = key ?: s.menuKey, menuGesture = Gesture.entries.firstOrNull { it.id == b.menuGesture }?.id)
        fun taken(code: Int) = Shortcuts.panelHas(m, kind, code, learned)
        return when {
            m.menuKey?.let(::taken) != true -> m
            // The backup's is the panel's here: this handheld's own stays, when it is free.
            s.menuKey?.let(::taken) == false -> m.copy(menu = b.menu && s.menu, menuKey = s.menuKey, menuGesture = s.menuGesture)
            else -> m.copy(menu = false, menuKey = null)
        }
    }

    /** A button a player can pick (KeyCapture): never the power button. */
    private fun key(code: Int?): Int? = code?.takeIf { it > 0 && it != KeyCapture.POWER }
}
