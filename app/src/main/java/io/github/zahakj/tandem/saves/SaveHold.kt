package io.github.zahakj.tandem.saves

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.InputStream

private fun clockMs() = System.nanoTime() / 1_000_000

/** Passes everything on to the PC and keeps the time: how long was spent waiting for it, and how much it has sent. */
internal class PcClock(private val to: SaveStore, private val now: () -> Long = ::clockMs) : SaveStore {
    private var past = 0L
    private var since = -1L
    /** What had been spent when it first answered; -1 until then. */
    @get:Synchronized var heardAt = -1L
        private set
    @get:Synchronized var got = 0L
        private set

    /** All the time spent waiting for the PC, the wait under way too. Reading the save on this device isn't in it. */
    @Synchronized fun spent(): Long = past + if (since < 0) 0 else now() - since
    /** How long the PC has said nothing to what it was last asked. */
    @Synchronized fun quiet(): Long = if (since < 0) 0 else now() - since

    @Synchronized private fun begin() { since = now() }
    @Synchronized private fun end(answered: Boolean, bytes: Int = 0) {
        if (since >= 0) past += now() - since
        since = -1
        if (answered && heardAt < 0) heardAt = past
        if (bytes > 0) got += bytes
    }
    private inline fun <T> timed(bytes: (T) -> Int = { 0 }, f: () -> T): T {
        begin()
        val r = try { f() } catch (e: Throwable) { end(e is SaveMissing); throw e }
        end(true, bytes(r))
        return r
    }

    override fun list(dir: String) = timed { to.list(dir) }
    override fun read(path: String): InputStream {
        val s = timed { to.read(path) }
        return object : java.io.FilterInputStream(s) {
            override fun read(): Int = timed({ if (it < 0) 0 else 1 }) { `in`.read() }
            override fun read(b: ByteArray, off: Int, len: Int): Int = timed({ it }) { `in`.read(b, off, len) }
        }
    }
    override fun write(path: String, data: InputStream) = timed { to.write(path, data) }
    override fun delete(path: String) = timed { to.delete(path) }
}

/**
 * How the PC did a moment ago, for [KEEP_MS]: one that kept a game waiting for nothing is given [Patience.ANSWER_AGAIN]
 * the next time, not the whole wait again, until it has answered in good time once more.
 */
internal class PcPace(private val now: () -> Long = ::clockMs) {
    @Volatile private var tiredAt = Long.MIN_VALUE
    @Volatile private var rateAt = Long.MIN_VALUE
    @Volatile private var measured = 0.0

    private fun fresh(at: Long) = at != Long.MIN_VALUE && now() - at < KEEP_MS
    val tired: Boolean get() = fresh(tiredAt)
    /** Bytes a millisecond, as the last save of some size came; 0 when that isn't known. */
    val rate: Double get() = if (fresh(rateAt)) measured else 0.0

    fun late() { tiredAt = now() }
    fun answered() { tiredAt = Long.MIN_VALUE }
    /** [bytes] came in [ms]; a few say nothing about how fast a large save comes. */
    fun came(bytes: Long, ms: Long) { if (bytes >= ENOUGH && ms > 0) { measured = bytes.toDouble() / ms; rateAt = now() } }
    fun forget() { answered(); rateAt = Long.MIN_VALUE }

    companion object {
        const val KEEP_MS = 5 * 60_000L
        const val ENOUGH = 128 * 1024L
    }
}

/** How long a game waits for the PC before it starts, in milliseconds. */
internal object Patience {
    /**
     * For a first answer. A handheld's Wi-Fi may lose the first packet after a rest; the system sends it again after
     * a second, so anything under that would give up on a PC that is there.
     */
    const val ANSWER = 1_500L
    /** From asking to knowing whether something is newer. */
    const val CHECK = 1_000L
    /** What a PC that was slow to say its first word still gets for the rest of the check. */
    const val REST = 600L
    /** The same for a PC that was late a moment ago. */
    const val ANSWER_AGAIN = 300L
    const val CHECK_AGAIN = 500L
    /** The most a game waits unasked. */
    const val MOST = 3_000L
    /** How long a download is watched before it is judged. */
    const val JUDGE = 1_000L
    /** A PC that sends nothing for this long in the middle of a save is gone. */
    const val GONE = 3_000L

    /** Whether the check has gone on long enough; [spent] and [heardAt] are the PC's own time ([PcClock]). */
    fun enough(spent: Long, heardAt: Long, tired: Boolean): Boolean = when {
        heardAt < 0 -> spent >= if (tired) ANSWER_AGAIN else ANSWER
        tired -> spent >= CHECK_AGAIN
        else -> spent >= maxOf(CHECK, heardAt + REST)
    }

    /**
     * Whether to ask the player now: a newer save is on its way ([got] of [all] in [coming]) and won't be here within
     * [MOST] of the start, [waited] ago. [rate] is how fast the last one came, 0 when unknown.
     */
    fun ask(waited: Long, coming: Long, got: Long, all: Long, rate: Double): Boolean {
        if (waited >= MOST) return true
        val speed = if (coming >= JUDGE) got.toDouble() / coming else rate
        if (coming < JUDGE && rate <= 0) return false
        if (speed <= 0) return true
        return waited + (all - got).coerceAtLeast(0) / speed > MOST
    }
}

/** A game held because its newer save is still on its way: how far it is, and what the player wants. */
class SaveHold internal constructor(private val now: () -> Long = ::clockMs) {
    enum class Answer {
        /** Start with the save that is here. */
        Play,
        /** Don't start. */
        Back,
    }

    var progress by mutableStateOf(0f)
        internal set
    @Volatile internal var answer: Answer? = null
        private set
    private val from = now()

    /** The A that started the game, pressed once too often, is no answer to a question that has only just appeared. */
    fun answer(a: Answer) { if (answer == null && (a == Answer.Back || now() - from >= SETTLE)) answer = a }

    private companion object { const val SETTLE = 400L }
}
