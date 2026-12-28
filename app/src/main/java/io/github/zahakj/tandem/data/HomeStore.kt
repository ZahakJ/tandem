package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.PerfProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/** Settings for running games, Home-screen mode, the screensaver and privacy. Kept apart from the library settings. */
@Serializable
data class HomeSettings(
    /** Close the previous emulator when a different game starts. null means "on" (it needs Shizuku either way). */
    val closePrevious: Boolean? = null,
    /** Ask first when starting a game would close one still running (ui/CloseAsk.kt). Needs Shizuku to see them. */
    val askBeforeClosing: Boolean = true,
    /** Package names pinned to the dock, in order. null until the user changes it, so a sensible default shows. */
    val dock: List<String>? = null,
    val showDock: Boolean = true,
    /** Minutes of no input before the screensaver; 0 = off. */
    val screensaverMinutes: Int = 0,
    /** The minutes it goes back to when it is switched on again. */
    val saverMinutesOn: Int = 2,
    /** Which one: a [io.github.zahakj.tandem.ui.Saver]'s id, "shuffle", or "dark" for a black screen. */
    val saver: String = "covers",
    /** Minutes it plays before the screen goes dark. */
    val saverRun: Int = 10,
    /** Hidden games can only be revealed with L1 + R1 + Select, and the Settings toggle is ignored. */
    val privateMode: Boolean = false,
    /** Games still open are frozen a minute after the screen goes off, so the handheld can really sleep (SleepFreeze.kt). */
    val freezeAsleep: Boolean = true,
    /** Do Not Disturb while a game plays (Immersion.kt). Needs Do Not Disturb access, which Shizuku can grant. */
    val immersion: Boolean = true,
    /** In private mode, airplane mode goes on while a hidden game plays (Offline.kt). Needs Shizuku. */
    val offlineHidden: Boolean = false,
    /** With [offlineHidden], the handheld stays offline until the hidden game's app has closed, not just left (Offline.kt). */
    val offlineUntilClosed: Boolean = true,
    /** The performance mode, fan mode and refresh rate while any game plays, on an AYN device (Performance.kt). Null fields keep what is set. */
    val perf: PerfProfile = PerfProfile(),
    /**
     * The bottom screen while a game plays, for every system and game without a choice of its own: "art", "tandem",
     * "dark" (Screen off) or "off" (GameCompanion). null is game art; dual-screen emulators still get the screen.
     */
    val companion: String? = null,
    /** Minutes without a touch on the bottom screen before it goes dark while a game plays (ScreenOff.kt); 0 is never. */
    val companionOffAfter: Int = 0,
    /**
     * The apps on the companion's app row (CompanionShelf.kt), in order: the few the player picked. null until changed,
     * so a starting set shows (the browser and Discord, when installed).
     */
    val companionApps: List<String>? = null,
    /** The Deck (ui/DeckPanel.kt): how far the game's pointer goes for a finger's movement (1 = as far). */
    val deckSensitivity: Float = 1.5f,
    /** A click sound and a haptic tick for each key on the Deck. */
    val deckSounds: Boolean = true,
    val deckHaptics: Boolean = true,
    /** The keyboard the Deck opens with: DeckLayouts.FULL or GAME. */
    val deckLayout: String = "full",
)

/** One stretch of play: game key, start time (ms) and length in seconds. Short names keep the file small. */
@Serializable
data class PlaySession(val k: String, val s: Long, val d: Long) {
    val end: Long get() = s + d * 1000
}

/** Game [k] was started at [s]. */
@Serializable
data class PlayStart(val k: String, val s: Long)

/** RetroAchievements sign-in and which RetroAchievements game each Tandem game matched (0 = no match). */
@Serializable
data class RaAccount(
    val user: String = "",
    val key: String = "",
    val enabled: Boolean = false,
    val matches: Map<String, Int> = emptyMap(),
    /** The disc-hashing revision (RaDisc.REVISION) the matches were made with: older "no match"es of disc games are looked up again. */
    val discHashes: Int = 0,
)

/**
 * Play history, home settings and the RetroAchievements account, as JSON in the app's files folder, the same way
 * [Store] keeps the library: Compose state in memory, written atomically on a background thread.
 */
object HomeStore {
    private const val MAX_SESSIONS = 5000
    /** Two stints of the same game this close together (popping out to Tandem and back) count as one session. */
    private const val MERGE_GAP_MS = 5 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor()
    private var dir: File? = null

    var settings by mutableStateOf(HomeSettings())
        private set
    var sessions by mutableStateOf<List<PlaySession>>(emptyList())
        private set
    var ra by mutableStateOf(RaAccount())
        private set
    /** The game started last and when, kept until another is: its sitting may still be open ([PlayHistory.lastStarted]). */
    var started by mutableStateOf<PlayStart?>(null)
        private set
    /** The RetroAchievements key is kept sealed in achievements.json ([SecretSeal]). */
    private val raSeal = SealedFields("achievements.json", setOf("key"))

    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        val d = ctx.applicationContext.filesDir
        dir = d
        reload()
    }

    /** Reads home.json, sessions.json and achievements.json again (after a restore). Blocking. */
    fun reload() {
        val d = dir ?: return
        val h = SafeJson.read<HomeSettings>(File(d, "home.json"), json) { HomeSettings() }
        val s = SafeJson.read<List<PlaySession>>(File(d, "sessions.json"), json) { emptyList() }
        val st = File(d, "started.json").takeIf { it.exists() }?.let { f -> SafeJson.read<PlayStart?>(f, json) { null } }
        val opened = runCatching { raSeal.open(File(d, "achievements.json").readText()) }.getOrNull()
        val r = opened?.let { SafeJson.decode<RaAccount>(it.text, json) } ?: RaAccount()
        synchronized(this) { settings = h; sessions = s; ra = r; started = st }
        // A key from before it was sealed is sealed now, from what was just read.
        if (opened?.migrate == true) write("achievements.json") { raSeal.seal(json.encodeToString(r)) }
    }

    fun updateSettings(change: (HomeSettings) -> HomeSettings) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { change(settings).also { settings = it } }
        if (Draft.on) return
        write("home.json", json.encodeToString(snapshot))
    }

    fun updateRa(change: (RaAccount) -> RaAccount) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { change(ra).also { ra = it } }
        write("achievements.json") { raSeal.seal(json.encodeToString(snapshot)) }
    }

    /** [key] was started at [at] (Sessions.start). */
    fun start(key: String, at: Long) = keepStart(PlayStart(key, at))

    private fun keepStart(s: PlayStart?) {
        Stores.app?.let(::init)
        synchronized(this) { started = s }
        write("started.json") { json.encodeToString(s) }
    }

    fun addSession(key: String, start: Long, seconds: Long) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) {
            val last = sessions.lastOrNull()
            val next = if (last != null && last.k == key && start - last.end in 0..MERGE_GAP_MS) {
                sessions.dropLast(1) + last.copy(d = last.d + seconds)
            } else {
                sessions + PlaySession(key, start, seconds)
            }
            next.takeLast(MAX_SESSIONS).also { sessions = it }
        }
        write("sessions.json", json.encodeToString(snapshot))
    }

    /**
     * Gives the sessions and the RetroAchievements match of the games in [moves] (old key to new) to their new keys:
     * discs that became one multi-disc game (Discs.kt). A match the new key already has stays.
     */
    fun rekey(moves: Map<String, String>) {
        Stores.app?.let(::init)
        if (moves.isEmpty()) return
        val snapshot = synchronized(this) {
            if (sessions.none { it.k in moves }) null
            else sessions.map { s -> moves[s.k]?.let { s.copy(k = it) } ?: s }.also { sessions = it }
        }
        if (snapshot != null) write("sessions.json", json.encodeToString(snapshot))
        started?.let { st -> moves[st.k]?.let { keepStart(st.copy(k = it)) } }
        if (ra.matches.keys.any { it in moves }) updateRa { r ->
            val kept = r.matches.filterKeys { it !in moves }.toMutableMap()
            for ((old, id) in r.matches) moves[old]?.let { kept.putIfAbsent(it, id) }
            r.copy(matches = kept)
        }
    }

    /** Forgets a game's sessions, when its play history is reset. */
    fun forgetGame(key: String) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { sessions.filter { it.k != key }.also { sessions = it } }
        write("sessions.json", json.encodeToString(snapshot))
        if (started?.k == key) keepStart(null)
        Store.forgetKept()
    }

    /**
     * Changes the play history by hand (Stats › Sessions): [change] gets every session, oldest first. Each game whose
     * sessions changed gets its play time, play count and last played worked out again ([PlayHistory.recompute]).
     * A game Tandem no longer keeps a record of (deleted without its stats) is left without one.
     */
    fun editSessions(change: (List<PlaySession>) -> List<PlaySession>) {
        Stores.app?.let(::init)
        val (before, after) = synchronized(this) {
            val old = sessions
            old to PlayHistory.ordered(change(PlayHistory.ordered(old))).takeLast(MAX_SESSIONS).also { sessions = it }
        }
        write("sessions.json", json.encodeToString(after))
        val keys = PlayHistory.changedKeys(before, after).filter { it in Store.meta }
        val old = before.groupBy { it.k }
        val now = after.groupBy { it.k }
        Store.updateAll(keys.associateWith { k -> { m: GameMeta -> PlayHistory.recompute(m, old[k].orEmpty(), now[k].orEmpty()) } })
        Store.forgetKept()
    }

    /** Waits for every write asked for so far (tests). */
    internal fun flush() { writer.submit {}.get() }

    private fun write(name: String, text: String) = write(name) { text }

    /** [text] is worked out on the writer thread (sealing a key is not for the main thread). */
    private fun write(name: String, text: () -> String) {
        val d = dir ?: return
        writer.execute {
            val file = File(d, name)
            val tmp = File(d, "$name.tmp")
            tmp.writeText(text())
            tmp.renameTo(file)
        }
    }
}
