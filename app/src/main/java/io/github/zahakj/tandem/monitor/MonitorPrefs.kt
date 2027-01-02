package io.github.zahakj.tandem.monitor

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * Tandem Monitor's settings, in their own small file (`files/monitor/prefs.json`) because two processes read them:
 * Tandem's, whose Settings rows write it, and the monitor's own (MonitorService, `:monitor`), which reads it again each
 * time it shows. No Tandem store is loaded for that.
 */
@Serializable
data class MonitorSettings(
    /** MiddleMode's id. Tandem's panel unless the player picks AYN's, or the split, in Settings. */
    val middle: String = MiddleMode.Monitor.id,
    /**
     * Where the middle button (or the Monitor shortcut) opens during a game with a companion: "companion" (Pip and the
     * tools, the Monitor one step inside) or "monitor" (straight on the Monitor view). Out of a game it is the Monitor.
     */
    val opens: String = OPENS_COMPANION,
    /**
     * What opens the monitor (Shortcut.kt): ShortcutSource's id, or null for the device's default (the middle button on
     * the Thor, nothing elsewhere).
     */
    val shortcut: String? = null,
    /** The picked button's key code, kept while another source is chosen, so it comes back as it was. */
    val shortcutKey: Int? = null,
    /** Gesture's id for the picked button (double press when unset). */
    val shortcutGesture: String? = null,
    /** A Retroid's own monitor button was pressed and reached Tandem: only then can it be given to Tandem. */
    val ownButton: Boolean = false,
    /**
     * With one screen, what the panel's button opens in a game: "menu" (InGameMenu.kt) or "monitor". Null: the Monitor, as
     * for everybody whose button was picked before there was a menu; a first button picked since then says "menu".
     */
    val oneOpens: String? = null,
    /**
     * With two screens: the menu over the game on its own picked button, beside whatever opens the panel. Off until the
     * player wants it.
     */
    val menu: Boolean = false,
    val menuKey: Int? = null,
    val menuGesture: String? = null,
    /** Where Tandem's panel opens: "bottom", or "top" over the game's own screen. */
    val screen: String = SCREEN_BOTTOM,
    /**
     * The frame rate while a game plays, as a small tag in the game's bottom-screen companion (beside its clock, or with
     * the art's pills). Off unless turned on here: an older build's `mini` key is not read for it.
     */
    val fpsPill: Boolean = false,
    /** Both screens' brightness is one level (Brightness.kt), and what a press changes it by, in percent. */
    val brightTogether: Boolean = false,
    val brightStep: Int = 5,
    val graph: Boolean = true,
    val gpu: Boolean = true,
    val cpu: Boolean = true,
    val temps: Boolean = true,
    val power: Boolean = true,
    val memory: Boolean = true,
    /** The monitor's own cost, the middle button's last broadcast: for checking it on the device. */
    val debug: Boolean = false,
    /** While one screen is off (the panel's Screens, or a held middle button): the focus lock to put back after. */
    val savedFocus: Int? = null,
    val savedFocusKeys: Int? = null,
    /**
     * The middle button is Tandem's even while another app is Home. Off by default: a player who keeps AYN's launcher
     * gets AYN's own panel on the button, as if Tandem weren't installed (issue #73).
     */
    val middleAway: Boolean = false,
    /**
     * The player agreed to switch AYN's own panel off while Tandem is Home and answers the middle button (AynPanel.kt),
     * so it never flashes up with Tandem's. Off by default: without it AYN's panel is never disabled.
     */
    val aynOff: Boolean = false,
    /**
     * [AynPanel.migrate] has run once for this install: a player who had Tandem as Home with its panel on the middle
     * button and AYN's panel already off (every older build did that) keeps it off, as agreed.
     */
    val aynChecked: Boolean = false,
    /** Whether Tandem is the Home app, read by [MonitorPrefs.load] each time; never stored. */
    @kotlinx.serialization.Transient val home: Boolean = true,
) {
    val middleMode: MiddleMode get() = MiddleMode.of(middle)

    /** The middle button opens the companion's Monitor view rather than the companion. */
    val opensMonitor: Boolean get() = opens == OPENS_MONITOR

    /** With one screen, the panel's button opens the menu over the game. */
    val oneMenu: Boolean get() = oneOpens == OPENS_MENU

    /** Tandem's panel opens over the top screen. */
    val onTop: Boolean get() = screen == SCREEN_TOP

    /** Something of the Monitor is on now that was off in [was]: what it needs may be asked for again (RootShell). */
    fun turnsOnSince(was: MonitorSettings): Boolean {
        fun parts(s: MonitorSettings) = listOf(s.fpsPill, s.graph, s.gpu, s.cpu, s.temps, s.power, s.memory, s.debug, s.middleAway, s.aynOff)
        return parts(this).zip(parts(was)).any { (now, before) -> now && !before } || (shortcut != was.shortcut && shortcut != ShortcutSource.Off.id)
    }

    companion object {
        const val OPENS_COMPANION = "companion"
        const val OPENS_MONITOR = "monitor"
        const val OPENS_MENU = "menu"
        const val SCREEN_BOTTOM = "bottom"
        const val SCREEN_TOP = "top"
    }
}

object MonitorPrefs {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "monitor").apply { mkdirs() }

    private fun file(ctx: Context) = File(dir(ctx), "prefs.json")

    /** The settings as they are in the file, for a backup; null when it is there and can't be read. */
    fun saved(ctx: Context): MonitorSettings? = saved(file(ctx))

    internal fun saved(f: File): MonitorSettings? =
        if (!f.exists()) MonitorSettings() else runCatching { f.readText().also { json.parseToJsonElement(it).jsonObject } }.getOrNull()?.let(::decode)

    fun load(ctx: Context): MonitorSettings {
        val known = homeKnown(ctx)
        val s = runCatching { decode(file(ctx).readText()) }.getOrDefault(MonitorSettings()).copy(home = known == true)
        if (s.aynChecked) return s
        // Once, before anything decides about AYN's panel: older builds' Home players keep it off (AynPanel.migrate).
        // When Home can't be told for sure yet, nothing is stored and AYN's panel is left alone ([AynPanel.action]):
        // the next load tries again.
        val pkg = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val settling = pkg != null && System.currentTimeMillis() - pkg.lastUpdateTime in 0 until SETTLE_MS
        val upgraded = pkg != null && pkg.lastUpdateTime > pkg.firstInstallTime
        val m = AynPanel.migrate(s, MonitorDevice.kind(ctx), known, settling, upgraded, AynPanel.enabled(ctx)?.not()) ?: return s
        save(ctx, m)
        Log.i(TAG, "AYN's panel: ${if (m.aynOff) "kept off, as an older build had it" else "default"} (Home $known, upgraded $upgraded)")
        return m
    }

    /** How long after Tandem is installed or updated a "not Home" answer isn't trusted for [AynPanel.migrate]. */
    const val SETTLE_MS = 20_000L

    /** Whether Tandem is the default Home app now (none picked yet, another app, or no answer: false). As HomeMode.isDefault. */
    fun isHome(ctx: Context): Boolean = homeKnown(ctx) == true

    /** [isHome], or null when Android gave no answer. */
    fun homeKnown(ctx: Context): Boolean? = runCatching {
        val roles = ctx.getSystemService(android.app.role.RoleManager::class.java)
        if (roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) return@runCatching roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
        ctx.packageManager.resolveActivity(
            android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME),
            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName == ctx.packageName
    }.getOrNull()

    /** The settings from the file's text. Keys no longer used (an older build's `mini`) are ignored. */
    fun decode(text: String): MonitorSettings =
        io.github.zahakj.tandem.data.SafeJson.decode<MonitorSettings>(text, json) ?: MonitorSettings()

    /** The file's text for [s]: only what differs from the defaults. */
    fun encode(s: MonitorSettings): String = json.encodeToString(s)

    fun save(ctx: Context, s: MonitorSettings) {
        val f = file(ctx)
        val tmp = File(f.parentFile, f.name + ".tmp")
        runCatching { tmp.writeText(encode(s)); tmp.renameTo(f) }.onFailure { Log.w(TAG, "Monitor settings not saved", it) }
    }

    /** The middle button's key code once learned (MiddleLearn), or null. */
    fun learnedKey(ctx: Context): Int? = runCatching { File(dir(ctx), "middle-key").readText().trim().toInt() }.getOrNull()

    fun learnKey(ctx: Context, code: Int) {
        runCatching { File(dir(ctx), "middle-key").writeText(code.toString()) }
    }

    /** The monitor process's last crash: when, and what (a few lines), or null. */
    fun lastCrash(ctx: Context): String? = runCatching { File(dir(ctx), "crash.txt").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun writeCrash(ctx: Context, t: Throwable) {
        val head = (listOf(t.toString()) + t.stackTrace.take(12).map { "  at $it" } + listOfNotNull(t.cause?.let { "caused by $it" })).joinToString("\n")
        runCatching { File(dir(ctx), "crash.txt").writeText("${System.currentTimeMillis()}\n$head\n") }
    }

    /** The last middle-button broadcast's extras, for checking on the device (also in the log). */
    fun writeLastPress(ctx: Context, text: String) {
        runCatching { File(dir(ctx), "middle-last.txt").writeText(text) }
    }

    fun lastPress(ctx: Context): String? = runCatching { File(dir(ctx), "middle-last.txt").readText() }.getOrNull()

    const val TAG = "TandemMonitor"
}

/** This handheld's [DeviceKind], read once per process (Build and whether AYN's dual-screen assistant is installed). */
object MonitorDevice {
    /** The answer once somebody asked with a context; null until then. */
    @Volatile var known: DeviceKind? = null
        private set

    fun kind(ctx: Context): DeviceKind = known ?: run {
        val ayn = runCatching { ctx.packageManager.getPackageInfo(AynPanel.PACKAGE, 0); true }.getOrDefault(false)
        DeviceKind.of(android.os.Build.MANUFACTURER, android.os.Build.MODEL, ayn).also { known = it }
    }

    /** The model, as a backup says where it was made. */
    val name: String get() = listOfNotNull(android.os.Build.MANUFACTURER, android.os.Build.MODEL).joinToString(" ").trim()

    /** Whose panel this handheld has besides Tandem's, or null. */
    fun maker(ctx: Context): Maker? = when (kind(ctx)) {
        DeviceKind.Thor -> Maker.Ayn
        DeviceKind.Retroid -> Maker.Retroid.takeIf { RetroidPanel.installed(ctx) }
        DeviceKind.Other -> null
    }
}
