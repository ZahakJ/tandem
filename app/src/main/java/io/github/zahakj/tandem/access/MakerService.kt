package io.github.zahakj.tandem.access

import android.os.IBinder
import android.os.Parcel
import android.util.Log
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The service AYN and Retroid put on their handhelds, which runs a command as root for an app (docs/DEVICE-ACCESS.md).
 * Tandem uses it for one thing, starting its own helper ([Helper]), and never for work: it answers with the first line
 * only, keeps no session, and can stop answering until the handheld restarts.
 *
 * Found by asking for it, never by the handheld's name. One call at a time, never on the main thread, and none is
 * waited for longer than [ANSWER_MS]; after one that hung it isn't asked again while Tandem runs ([stuck]). A call is
 * never repeated: it may have been done.
 */
class MakerService(private val find: () -> IBinder? = ::system, private val answerMs: Long = ANSWER_MS) {
    enum class Said { Done, Absent, Refused, Silent }

    /** A call hung: the service answers again only once the handheld has restarted, or was just slow (it is said if so). */
    @Volatile var stuck = false
        private set

    /** Whether this handheld has it. Off the main thread. */
    fun there(): Boolean = !stuck && limited { find()?.isBinderAlive == true } == true

    /** Runs [line], which must put itself in the background. Blocking, for [answerMs] at most. */
    @Synchronized
    fun start(line: String): Said {
        if (stuck) return Said.Silent
        require(line.toByteArray().size <= LONGEST && '\u0000' !in line)
        return try {
            limited {
                val b = find() ?: return@limited Said.Absent
                val data = Parcel.obtain(); val reply = Parcel.obtain()
                try {
                    data.writeStringArray(arrayOf(line, "0"))
                    // What it answers says nothing about the helper, which tells for itself (AccessProvider).
                    if (b.transact(0, data, reply, 0)) Said.Done else Said.Refused
                } finally { data.recycle(); reply.recycle() }
            } ?: Said.Silent.also { Log.w(Go.TAG, "The handheld's service doesn't answer") }
        } catch (e: Exception) {
            Log.w(Go.TAG, "The handheld's service refused", e)
            Said.Refused
        }
    }

    /** [f], on a thread of its own that is left behind when it hangs; null then. */
    private fun <T : Any> limited(f: () -> T): T? {
        val left = java.util.concurrent.atomic.AtomicBoolean()
        // One that answers after all, while the handheld was still busy starting, say: it may be asked again.
        val task = object : FutureTask<T>(f) { override fun done() { if (!left.compareAndSet(false, true)) stuck = false } }
        Thread(task, "tandem-maker").apply { isDaemon = true; start() }
        return try { task.get(answerMs, TimeUnit.MILLISECONDS) } catch (e: TimeoutException) {
            stuck = true
            if (left.compareAndSet(false, true)) null else { stuck = false; task.get() }
        } catch (e: ExecutionException) { throw (e.cause as? Exception) ?: e }
    }

    companion object {
        /** It answers in about 12 ms on a Thor and a Pocket Duo. */
        const val ANSWER_MS = 3_000L
        /** The longest line it takes, in bytes. */
        const val LONGEST = 255

        private fun system(): IBinder? = runCatching { Helper.raw("PServerBinder") }.getOrNull()

        /** The program that starts the helper, where Android unpacks an app's own programs. */
        const val PROGRAM = "libaccess.so"
        private val installed = Regex("""/data/app/[A-Za-z0-9_=~./-]+/lib/arm64""")

        /**
         * The line that starts the helper out of the installed app, whose programs are in [programs]; null when that
         * isn't where Android keeps them. Nothing in it comes from anywhere but Android and [token].
         */
        fun line(programs: String, shell: Boolean, user: Int, token: String): String? {
            if (!installed.matches(programs) || "/../" in programs || !token.matches(Regex("[0-9a-f]{16,32}"))) return null
            return "$programs/$PROGRAM ${if (shell) Wire.SHELL else Wire.ROOT} $user $token >/dev/null 2>&1 </dev/null &"
        }
    }
}
