package io.github.zahakj.tandem

import android.content.SharedPreferences
import io.github.zahakj.tandem.data.HttpError
import io.github.zahakj.tandem.data.Net
import io.github.zahakj.tandem.data.Store
import kotlinx.serialization.encodeToString

/*
 * When Tandem looks for a new version by itself (Updates.kt) and what it keeps of the answer. Nothing here reads a
 * clock, waits or goes online by itself, so all of it is tried with made-up hours and answers (UpdateWatchTest).
 */

/**
 * When the next look is due. [wall] is the handheld's clock, which may be wrong or be set back; [up] only ever runs
 * forward. So within one run of Tandem only [up] counts, and the clock only for a look an earlier run made.
 */
class UpdateTimes(private val wall: () -> Long, private val up: () -> Long) {
    /** When GitHub last answered, by the handheld's clock (0: never). */
    var checkedAt = 0L
    private var goodAt: Long? = null
    private var failures = 0
    private var notBefore = 0L
    private var limited = false

    /** How long ago GitHub last answered; null when it never did. A look in the future was made with a wrong clock: as good as none. */
    private fun age(): Long? = goodAt?.let { up() - it } ?: if (checkedAt > 0) (wall() - checkedAt).takeIf { it >= 0 } else null

    private fun left(every: Long): Long = age()?.let { (every - it).coerceAtLeast(0) } ?: 0

    /** Milliseconds until the next look; 0 when it is due. */
    fun wait(): Long = maxOf(left(EVERY), notBefore - up())

    /** Milliseconds until there was no look for a day; 0 from then on. */
    fun overdue(): Long = left(DAY)

    fun good() {
        goodAt = up(); checkedAt = wall().coerceAtLeast(1)
        failures = 0; notBefore = 0; limited = false
    }

    /** No answer: tried again after a pause that grows, or when GitHub's limit is over ([limit] ms, null for no limit). */
    fun failed(limit: Long? = null) {
        val pause = PAUSES[failures.coerceAtMost(PAUSES.lastIndex)]
        failures++
        limited = limit != null
        notBefore = up() + maxOf(pause, limit ?: 0).coerceAtMost(EVERY)
    }

    /** Tandem is in front again, perhaps with Wi-Fi this time: a long pause is cut short. GitHub's limit is kept to. */
    fun back() { if (!limited) notBefore = minOf(notBefore, up() + PAUSES[0]) }

    companion object {
        const val EVERY = 3 * 60 * 60_000L
        const val DAY = 24 * 60 * 60_000L
        val PAUSES = longArrayOf(20_000, 60_000, 5 * 60_000, 15 * 60_000, 60 * 60_000)
    }
}

/** What the looks found, kept in [prefs]; [current] is this Tandem's version. */
class UpdateLook(private val prefs: SharedPreferences, private val current: String, val times: UpdateTimes) {
    /** A release newer than this build. */
    var found: Release? = null
        private set

    init {
        times.checkedAt = prefs.getLong(CHECKED, 0L)
        prefs.getString(FOUND, null)?.let { text ->
            val kept = runCatching { Store.json.decodeFromString<Release>(text) }.getOrNull()
            if (kept != null && Releases.compare(kept.version, current) > 0) found = kept
            // Without what it stood for, the mark would only ever bring "nothing new".
            else prefs.edit().remove(FOUND).remove(ETAG).apply()
        }
    }

    /** The last answer's mark, to ask only for a changed one; none from another version of Tandem, which read it its own way. */
    val etag: String? get() = prefs.getString(ETAG, null)?.takeIf { prefs.getString(ETAG_FOR, null) == current }

    /** The found version while nobody has been told of it. */
    val untold: String? get() = found?.version?.takeIf { it != prefs.getString(TOLD, null) }

    fun told(version: String) = prefs.edit().putString(TOLD, version).apply()

    /**
     * Says once that the found version is out, when the screen is [clear]. [show] puts the message up and gives its
     * number, [shown] the number of the one up now: cut short by another or by leaving, or on a dark screen, it wasn't
     * said, and is said again the next time.
     */
    suspend fun say(clear: suspend () -> Unit, awake: () -> Boolean, show: (String) -> Int, shown: () -> Int, sleep: suspend (Long) -> Unit) {
        if (untold == null) return
        clear()
        val version = untold ?: return
        if (!awake()) return
        val id = show(version)
        sleep(SAID_MS)
        if (shown() == id && awake()) told(version)
    }

    /** Keeps GitHub's [answer] (null: nothing changed since the last). Returns what went wrong, or null. */
    fun take(answer: Result<Answer?>): Throwable? {
        val got = answer.getOrElse { t ->
            times.failed(if (t is HttpError && (t.code == 403 || t.code == 429)) t.retryAfter?.trim()?.toLongOrNull()?.coerceIn(0, 86_400)?.times(1000) ?: LIMIT_MS else null)
            return t
        }
        if (got != null) {
            // Not a release, or one whose files are still being put up: looked at again soon, and what was found stays.
            val rel = got.release ?: run { times.failed(); return Unfinished() }
            found = rel.takeIf { Releases.compare(it.version, current) > 0 }
            prefs.edit().apply {
                found?.let { putString(FOUND, Store.json.encodeToString(it)) } ?: remove(FOUND)
                got.etag?.takeIf { it.length <= 256 }?.let { putString(ETAG, it) } ?: remove(ETAG)
                putString(ETAG_FOR, current)
            }.apply()
        }
        times.good()
        prefs.edit().putLong(CHECKED, times.checkedAt).apply()
        return null
    }

    class Unfinished : Exception()

    /** GitHub's answer read ([read], off the main thread): its release, null when it holds none that can be installed. */
    class Answer(val release: Release?, val etag: String?)

    companion object {
        fun read(got: Net.Marked) = Answer(Releases.parse(String(got.bytes)), got.etag)

        private const val CHECKED = "checked_at"
        private const val FOUND = "found"
        private const val TOLD = "told"
        private const val ETAG = "etag"
        private const val ETAG_FOR = "etag_for"
        /** How long the message has to have been up, undisturbed, to count as said. */
        private const val SAID_MS = 2_500L
        /** GitHub counts requests by the hour. */
        private const val LIMIT_MS = 60 * 60_000L
    }
}

/**
 * The looks while Tandem is in front: one wait until the next is due, never a tick in between. With nobody there
 * ([touched] long ago) a due look waits for the next [press], so a handheld left on the home is not woken for it and
 * the message isn't shown to an empty room. Not [free], a game seems to have the other screen: then only after a whole
 * day without a look, so that nothing Tandem believes about that screen can keep updates away for good.
 */
class UpdateWatch(
    private val free: Boolean,
    private val times: UpdateTimes,
    private val up: () -> Long,
    private val touched: () -> Long,
    private val press: suspend (Long) -> Unit,
    private val sleep: suspend (Long) -> Unit,
    private val look: suspend () -> Unit,
    private val tell: suspend () -> Unit,
) {
    /** Never returns; cancelled when Tandem leaves the front. */
    suspend fun run() {
        times.back()
        // Coming back settles first: Wi-Fi needs a moment after waking, and Home may only be passing through to a game.
        sleep(SETTLE)
        while (true) {
            val held = if (free) 0 else times.overdue()
            if (held > 0) { sleep(held); continue }
            tell()
            sleep(times.wait().coerceAtLeast(SETTLE))
            val now = up()
            if (now - touched() > AWAY) press(now)
            if (times.wait() == 0L) { look(); tell() }
        }
    }

    companion object {
        const val SETTLE = 3_000L
        const val AWAY = 2 * 60_000L
    }
}
