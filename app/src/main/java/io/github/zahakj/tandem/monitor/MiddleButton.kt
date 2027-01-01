package io.github.zahakj.tandem.monitor

/*
 * The Thor's middle button (pure, tested in MiddleButtonTest).
 *
 * AYN's framework keeps the button: PhoneWindowManager sends the broadcast "action.tcc.button.key.event" on its press
 * and its release, with two Boolean extras, `key_action_down` (true on the press, false on the release) and
 * `key_isLongPress` (true on a press held long). AYN's dual-screen assistant toggles its panel on the release; a long
 * press turns the bottom screen off instead, and that press's release is then ignored. Tandem listens to the same
 * broadcast (MonitorService): [MiddleExtras] reads those two names first and anything that looks like a down/up after
 * that, and [MiddlePress] falls back to "the first of a pair is the press" when nothing says.
 *
 * Tandem's accessibility service sees the key itself too. The first time key and broadcast come together, the key's
 * code is learned ([MiddleLearn]); after that the service keeps the key while the monitor answers
 * (MonitorLink.healthy), so AYN's panel shouldn't open. When keeping it doesn't stop the broadcast, the press arrives
 * twice and [PressGate] drops the second sighting, and AYN's panel, opened by the broadcast, is closed again
 * (AynPanel.kt). Either way the first press already works, learned or not.
 */

/**
 * What the middle button does: Tandem's panel, AYN's panel (untouched), or a press for Tandem and a hold for AYN. On a
 * Retroid, whose panel hears every press: Tandem's, Retroid's, or a press for Retroid's and a double press for Tandem's.
 */
enum class MiddleMode(val id: String) {
    Monitor("monitor"), Ayn("ayn"), Split("split");

    /** Whether Tandem answers [press]. */
    fun ours(press: Press): Boolean = when (this) {
        Monitor -> true
        Ayn -> false
        Split -> press == Press.Tap
    }

    companion object {
        /** Tandem's panel unless the player chose otherwise: the middle button is Tandem's out of the box. */
        fun of(id: String?): MiddleMode = entries.firstOrNull { it.id == id } ?: Monitor
    }
}

enum class Press { Tap, Hold }

/*
 * The middle button's contract, as the owner put it: "holding it can turn off the screen, clicking it will swap between
 * the game view and companion". As a small machine over what the bottom screen shows ([Bottom]):
 *
 *   Base (the game's own bottom view, or Tandem's bottom home with no game) --click--> Companion
 *   Companion                                                               --click--> Base
 *   Base or Companion                                                       --hold---> Off (the companion goes)
 *   Off                                                                     --click or hold--> Base
 *
 * Off is entered only by a hold: never a click, two clicks, or a click whose down was lost (MiddlePress, MonitorLink).
 * Every press is decided from what the screen shows now, not from a remembered state, so a press during the panel's
 * way in or out, or two in a row, can never leave the screen black, stuck, or out of step. Plain, tested in
 * MiddleMachineTest.
 */

/** What the bottom screen shows, as far as the middle button is concerned. */
enum class Bottom { Base, Companion, Off }

/** What a press does to it. */
enum class BottomAct { OpenCompanion, CloseCompanion, ScreenOff, ScreenOn }

object MiddleMachine {
    fun act(p: Press, now: Bottom): BottomAct = when {
        now == Bottom.Off -> BottomAct.ScreenOn
        p == Press.Hold -> BottomAct.ScreenOff
        now == Bottom.Companion -> BottomAct.CloseCompanion
        else -> BottomAct.OpenCompanion
    }

    /** Where [act] leaves the screen. */
    fun after(act: BottomAct): Bottom = when (act) {
        BottomAct.OpenCompanion -> Bottom.Companion
        BottomAct.CloseCompanion, BottomAct.ScreenOn -> Bottom.Base
        BottomAct.ScreenOff -> Bottom.Off
    }
}

/**
 * The bottom screen while it is being turned off or on, which takes a moment: its setting still says the old thing.
 * A press meanwhile counts as one with the screen off (it brings it back), and only the last turn asked for decides.
 */
class ScreenTurn {
    private var last = 0
    var busy = false
        private set

    fun begin(): Int { busy = true; return ++last }
    /** [turn] is through; false when another was asked for since. */
    fun done(turn: Int): Boolean { if (turn != last) return false; busy = false; return true }
}

/**
 * The bottom screen's backlight under Tandem's black window: down while it is covered, back to what it was after. The
 * window comes and goes at once, the backlight takes its turn on another thread: [settle] goes by how it is by then,
 * not by how it was when it was asked for, or a tap right after a hold would leave a dark screen with nothing over it.
 */
class CoverLight(private val read: () -> Int?, private val write: (Int) -> Unit) {
    /** Whether the window is there; said by whoever puts it up or takes it away, before asking for [settle]. */
    @Volatile var covered = false
    /** Only [settle]'s thread. */
    private var before: Int? = null

    fun settle() {
        val was = before
        if (covered && was == null) read()?.let { before = it; write(0) }
        else if (!covered && was != null) { before = null; write(was) }
    }
}

object MiddleExtras {
    const val DOWN = 0
    const val UP = 1
    const val LONG = 2

    /** AYN's own extras, as its framework sends them. */
    const val X_DOWN = "key_action_down"
    const val X_LONG = "key_isLongPress"

    private val keyHints = listOf("action", "state", "down", "press", "event", "type", "status", "value", "key")

    /** Down, up or a long press from the broadcast's extras, or null when nothing in them says. */
    fun action(extras: Map<String, Any?>): Int? {
        (extras[X_DOWN] as? Boolean)?.let { down ->
            return when {
                !down -> UP
                extras[X_LONG] == true -> LONG
                else -> DOWN
            }
        }
        val entries = extras.entries.sortedBy { (k, _) -> keyHints.indexOfFirst { it in k.lowercase() }.let { if (it < 0) 99 else it } }
        for ((k, v) in entries) {
            val key = k.lowercase()
            if (keyHints.none { it in key }) continue
            if ("long" in key && v == true) return LONG
            when (v) {
                is String -> word(v)?.let { return it }
                is Boolean -> if ("down" in key || "press" in key) return if (v) DOWN else UP
                is Int, is Long -> {
                    val n = (v as Number).toInt()
                    // KeyEvent.ACTION_DOWN 0 and ACTION_UP 1, under a name that says it is an action.
                    if (("action" in key || "state" in key || "event" in key) && (n == 0 || n == 1)) return n
                    if (("down" in key || "press" in key) && (n == 0 || n == 1)) return if (n == 1) DOWN else UP
                }
            }
        }
        return null
    }

    private fun word(s: String): Int? {
        val w = s.trim().lowercase()
        return when {
            "long" in w -> LONG
            w == "down" || w.endsWith("_down") || w == "press" || w == "pressed" || w == "keydown" -> DOWN
            w == "up" || w.endsWith("_up") || w == "release" || w == "released" || w == "keyup" -> UP
            else -> null
        }
    }
}

/**
 * One press from its down and up broadcasts: a tap, or a hold of [holdMs] or more. A long press the framework reports
 * itself is a hold at once, and the release that ends it is used up, as AYN's panel does.
 */
class MiddlePress(private val holdMs: Long = HOLD_MS, private val pairMs: Long = 3_000) {
    companion object {
        /** A hold: past this, a press turns the bottom screen off (never a quick tap's length). */
        const val HOLD_MS = 800L
        /** A down this long before its release is a lost one, not a hold: the release is a tap. */
        const val STALE_MS = 5_000L
    }

    private var downAt = -1L
    private var longSeen = false

    /** The next broadcast, at [now] (ms): the press it finished, or null. [action] null: the extras didn't say. */
    fun event(action: Int?, now: Long): Press? {
        when (action) {
            MiddleExtras.LONG -> {
                downAt = -1
                if (longSeen) return null
                longSeen = true
                return Press.Hold
            }
            MiddleExtras.DOWN -> { downAt = now; longSeen = false; return null }
            MiddleExtras.UP -> {
                val d = downAt
                downAt = -1
                if (longSeen) { longSeen = false; return null }
                return if (d < 0 || now - d >= STALE_MS) Press.Tap else if (now - d >= holdMs) Press.Hold else Press.Tap
            }
        }
        // Unknown: the first of a pair is the down, unless the last down is long gone (its up was never seen).
        return if (downAt < 0 || now - downAt > pairMs) { downAt = now; null } else event(MiddleExtras.UP, now)
    }
}

/** Where a press was seen: the accessibility service's key, or AYN's broadcast. */
enum class PressSource { Key, Broadcast }

/**
 * One physical press can reach the monitor twice, as the key (Tandem's accessibility service) and as AYN's broadcast,
 * when keeping the key doesn't stop the framework from sending it. A sighting from the other source within [windowMs]
 * of the last one is that same press and is dropped. Two presses from one source are never merged.
 */
class PressGate(private val windowMs: Long = 400) {
    private var last: PressSource? = null
    private var lastAt = 0L

    /** Whether a press seen from [source] at [now] (ms) is a new one. */
    fun accept(source: PressSource, now: Long): Boolean {
        val l = last
        if (l != null && l != source && now - lastAt in 0..windowMs) { last = null; return false }
        last = source
        lastAt = now
        return true
    }
}

object MiddleLearn {
    /** How close the key and the broadcast must be to be the same press. */
    const val WINDOW_MS = 400L

    /** Keys a controller and the handheld use for themselves: never the middle button. */
    private val known = setOf(3, 4, 24, 25, 26, 82, 96, 97, 99, 100, 102, 103, 104, 105, 106, 107, 108, 109, 19, 20, 21, 22, 23, 66, 111, 164, 187)

    /** The key code to learn from an unusual key seen at [keyAt] and the broadcast at [broadcastAt], or null. */
    fun learn(code: Int, keyAt: Long, broadcastAt: Long): Int? =
        code.takeIf { it > 0 && it !in known && broadcastAt - keyAt in 0..WINDOW_MS }

    /** Whether [code] could be the middle button (worth remembering until a broadcast says). */
    fun candidate(code: Int): Boolean = code > 0 && code !in known
}
