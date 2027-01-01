package io.github.zahakj.tandem.monitor

/*
 * What opens Tandem Monitor (pure, tested in ShortcutTest): Settings › Two screens › Tandem Monitor › Open the Monitor
 * with. The handheld's own button where it has one (the Thor's middle button, MiddleButton.kt), a button the player
 * picks with a gesture, or nothing.
 *
 * A picked button is caught by Tandem's accessibility service (ControllerHomeService, which filters key events: the
 * only way an app sees a key while a game is in front) and handed to MonitorLink.onShortcutKey, which runs it through
 * [GestureKeys]. Tandem never holds a key back to decide later: an accessibility service can keep a key or let it go,
 * but can't send a kept one on afterwards (only the shell can, through Shizuku, and that lands as a keyboard key from
 * no controller, which many emulators ignore, a third of a second late). So:
 *
 * - Press: every press is the Monitor's; the game never sees that button.
 * - Double press: the first press goes to the game at once, untouched, as it always would; a second press soon after
 *   is kept (its down, repeats and release) and opens the Monitor. The game sees one ordinary press, never a late one.
 * - Hold: the press goes to the game; held long enough, the Monitor opens and the key's repeats from then on are kept.
 *   The release still goes through, so the game never has a button stuck down.
 */

/** Where the shortcut comes from. Null in the settings: the device's default ([Shortcuts.default]). */
enum class ShortcutSource(val id: String) {
    /** The handheld's own button: the Thor's middle button, a Retroid's monitor button. */
    Device("device"),
    /** A button the player picked, with a [Gesture]. */
    Key("key"),
    Off("off");

    companion object {
        fun of(id: String?): ShortcutSource? = entries.firstOrNull { it.id == id }
    }
}

enum class Gesture(val id: String) {
    Press("press"), Double("double"), Hold("hold");

    companion object {
        /** Double press unless the player chose otherwise: the button's own press still reaches the game. */
        fun of(id: String?): Gesture = entries.firstOrNull { it.id == id } ?: Double
    }
}

/** The handhelds the shortcut knows about. */
enum class DeviceKind {
    /** An AYN handheld with the middle button (AYN's dual-screen assistant is there to answer it). */
    Thor,
    /** A Retroid Pocket (the Duo, the 5, the Mini…): the Duo's monitor button works as the Thor's does (RetroidPanel.kt). */
    Retroid,
    Other;

    companion object {
        /** From Android's Build.MANUFACTURER and Build.MODEL, and whether AYN's dual-screen assistant is installed. */
        fun of(manufacturer: String?, model: String?, aynAssistant: Boolean): DeviceKind {
            val maker = manufacturer.orEmpty().trim().lowercase()
            val name = model.orEmpty().trim().lowercase()
            return when {
                aynAssistant || (maker == "ayn" && "thor" in name) -> Thor
                maker == "moorechip" || maker == "retroid" || name.startsWith("retroid") -> Retroid
                else -> Other
            }
        }
    }
}

/** The shortcut in force: where from, and for a picked button its key code and gesture. */
data class Shortcut(val source: ShortcutSource, val key: Int?, val gesture: Gesture) {
    /** A picked button is set and in use. */
    val keyActive: Boolean get() = source == ShortcutSource.Key && key != null && key > 0
}

object Shortcuts {
    /** The Thor keeps its middle button; anything else has no shortcut until the player picks one. */
    fun default(kind: DeviceKind): ShortcutSource = if (kind == DeviceKind.Thor) ShortcutSource.Device else ShortcutSource.Off

    /** Whether [kind] has a button of its own that Tandem can answer: the Thor's, or a Retroid's once it was seen to arrive. */
    fun ownButton(s: MonitorSettings, kind: DeviceKind): Boolean = kind == DeviceKind.Thor || kind == DeviceKind.Retroid && s.ownButton

    /** What [s] says on [kind]: the device's button where there is none is no shortcut. */
    fun resolve(s: MonitorSettings, kind: DeviceKind): Shortcut {
        val chosen = ShortcutSource.of(s.shortcut) ?: default(kind)
        val source = if (chosen == ShortcutSource.Device && !ownButton(s, kind)) ShortcutSource.Off else chosen
        return Shortcut(source, s.shortcutKey?.takeIf { it > 0 }, Gesture.of(s.shortcutGesture))
    }

    /**
     * What the middle button does: its own setting while it is the shortcut and Tandem is Home (or the player keeps the
     * button for Tandem away from Home); AYN's panel otherwise. A Retroid's own button is Tandem's only when the player
     * said so, so there it doesn't matter which app is Home; its panel is what [MiddleMode.Ayn] stands for.
     */
    fun middle(s: MonitorSettings, kind: DeviceKind): MiddleMode =
        if (resolve(s, kind).source == ShortcutSource.Device && (s.home || s.middleAway || kind == DeviceKind.Retroid)) s.middleMode else MiddleMode.Ayn

    /** The button of the menu over the game with two screens ([MonitorSettings.menu]); its own, never the handheld's. */
    fun menu(s: MonitorSettings): Shortcut =
        Shortcut(if (s.menu) ShortcutSource.Key else ShortcutSource.Off, s.menuKey?.takeIf { it > 0 }, Gesture.of(s.menuGesture))

    /** Whether [key] opens the panel already, so it can't be the menu's: the picked button, or the middle one ([learned]). Plain. */
    fun panelHas(s: MonitorSettings, kind: DeviceKind, key: Int, learned: Int?): Boolean =
        key == learned || resolve(s, kind).let { it.keyActive && it.key == key }

    /** Whether the monitor's process must be up, waiting for a press. */
    fun needsService(s: MonitorSettings, kind: DeviceKind): Boolean =
        middle(s, kind) != MiddleMode.Ayn || resolve(s, kind).keyActive
}

/** What happens to one event of the shortcut's key: kept from the app in front or not, and whether the Monitor opens. */
data class KeyVerdict(val keep: Boolean, val open: Boolean = false) {
    companion object {
        val PASS = KeyVerdict(keep = false)
        val KEEP = KeyVerdict(keep = true)
        val OPEN = KeyVerdict(keep = true, open = true)
    }
}

/**
 * The gesture on the shortcut's key, from its events (times in ms, uptime). Nothing is ever held back to be sent later
 * (see the top of this file): each event is kept or passed the moment it comes.
 *
 * - [Gesture.Press]: every down opens; the whole press is kept.
 * - [Gesture.Double]: a press is passed; when it was a tap (released within [tapMs]) and the next down comes within
 *   [gapMs] of that release, the next press is kept and opens. A third quick press starts over.
 * - [Gesture.Hold]: the press is passed; [held] (called on a timer [holdMs] after the down, or by a repeat that late)
 *   opens once, and the repeats after it are kept. The release always passes.
 */
class GestureKeys(
    val gesture: Gesture,
    private val holdMs: Long = HOLD_MS,
    private val tapMs: Long = TAP_MS,
    private val gapMs: Long = GAP_MS,
) {
    private var down = false
    private var downAt = -1L
    /** The current press is Tandem's: its repeats and release are kept too. */
    private var kept = false
    /** Hold: it opened during this press. */
    private var fired = false
    /** Double: when the last press that went through as a tap was released, or -1. */
    private var tapUpAt = -1L

    /** A down at [now]; [repeat] is KeyEvent.getRepeatCount. */
    fun down(now: Long, repeat: Int): KeyVerdict {
        if (repeat > 0 && down) {
            if (kept) return KeyVerdict.KEEP
            if (gesture == Gesture.Hold) {
                if (fired) return KeyVerdict.KEEP
                if (held(now)) return KeyVerdict.OPEN
            }
            return KeyVerdict.PASS
        }
        down = true
        downAt = now
        fired = false
        when (gesture) {
            Gesture.Press -> { kept = true; return KeyVerdict.OPEN }
            Gesture.Double -> {
                val second = tapUpAt >= 0 && now - tapUpAt in 0..gapMs
                tapUpAt = -1
                kept = second
                return if (second) KeyVerdict.OPEN else KeyVerdict.PASS
            }
            Gesture.Hold -> { kept = false; return KeyVerdict.PASS }
        }
    }

    /** The release at [now]. */
    fun up(now: Long): KeyVerdict {
        val wasDown = down
        down = false
        if (kept) { kept = false; return KeyVerdict.KEEP }
        if (gesture == Gesture.Double) tapUpAt = if (wasDown && now - downAt in 0..tapMs) now else -1
        fired = false
        return KeyVerdict.PASS
    }

    /** Hold: whether the press still down at [now] has been held long enough, the first time it has. */
    fun held(now: Long): Boolean {
        if (gesture != Gesture.Hold || !down || fired || now - downAt < holdMs) return false
        fired = true
        return true
    }

    /** When the press that began at the last down should be checked by [held], or -1 when nothing waits. */
    fun holdDue(): Long = if (gesture == Gesture.Hold && down && !fired) downAt + holdMs else -1

    companion object {
        const val HOLD_MS = 600L
        const val TAP_MS = 300L
        const val GAP_MS = 300L
    }
}

/** The names printed on a controller's buttons, by key code (they read the same in every language), or null. */
object KeyNames {
    fun printed(code: Int): String? = when (code) {
        96 -> "A"; 97 -> "B"; 99 -> "X"; 100 -> "Y"
        102 -> "L1"; 103 -> "R1"; 104 -> "L2"; 105 -> "R2"; 106 -> "L3"; 107 -> "R3"
        108 -> "Start"; 109 -> "Select"
        98 -> "C"; 101 -> "Z"
        in 188..203 -> "${code - 187}" // KEYCODE_BUTTON_1..16
        else -> null
    }

    /** Android's name for a key without "KEYCODE_" ("F12", "BUTTON_14"); a bare number for one it doesn't know. */
    fun raw(androidName: String?, code: Int): String =
        androidName?.removePrefix("KEYCODE_")?.takeIf { it.isNotBlank() && it != code.toString() } ?: code.toString()
}

/**
 * The next key pressed while Settings waits for one (Pick a button…). Fed by Tandem's accessibility service first and
 * the activity after, so a key Android never gives an app (one the system keeps) is seen too when the service is on.
 * The picked key's release is kept too, so it doesn't also act in Tandem.
 */
object KeyCapture {
    private var waiting: ((Int) -> Unit)? = null
    private var swallowUp = 0

    @get:Synchronized val listening: Boolean get() = waiting != null

    @Synchronized fun start(onKey: (Int) -> Unit) { waiting = onKey }

    @Synchronized fun stop() { waiting = null }

    /** One key event ([down] or up); true to keep it. Calls the waiting callback, on this thread, with the key. */
    fun offer(code: Int, down: Boolean, repeat: Int): Boolean {
        val call: (Int) -> Unit
        synchronized(this) {
            if (!down && code == swallowUp) { swallowUp = 0; return true }
            val w = waiting ?: return false
            if (!down) return false
            if (code <= 0 || code == POWER) return false
            if (repeat > 0) return true
            waiting = null
            swallowUp = code
            call = w
        }
        call(code)
        return true
    }

    private const val POWER = 26
}
