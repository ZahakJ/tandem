package io.github.zahakj.tandem.access

import android.os.Binder
import android.os.DeadObjectException
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.os.SystemClock
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/** The helper refused what was asked (Rules.kt), or couldn't start it. */
class HelperRefused : Exception("the helper refused")

/**
 * Tandem's side of its helper ([Helper]): the programs it starts there, as ordinary processes. A helper that ended
 * because nothing needed it is only noticed by the next call: [again] then gives the one to make it to instead, once.
 */
internal class HelperLink(val binder: IBinder, private val again: ((HelperLink) -> HelperLink?)? = null) {
    val alive: Boolean get() = binder.isBinderAlive

    /** Says this process is here, for as long as it is. */
    fun hello() = ask(binder, Wire.HELPER, Wire.HELLO, { writeStrongBinder(me) }) { }

    fun end() { runCatching { ask(binder, Wire.HELPER, Wire.END, { }) { } } }

    fun start(cmd: List<String>): Process = process(Wire.START) { writeStrongBinder(me); writeStringList(cmd) }

    fun script(name: String, args: List<String>): Process = process(Wire.SCRIPT) { writeStrongBinder(me); writeString(name); writeStringList(args) }

    private fun process(code: Int, words: Parcel.() -> Unit): Process = orAgain { it.begin(code, words) }

    /** [f] with this helper, or with the next where this one is gone: it did nothing of [f] then. */
    private fun <T> orAgain(f: (HelperLink) -> T): T = try { f(this) } catch (e: DeadObjectException) { f(again?.invoke(this) ?: throw e) }

    private fun begin(code: Int, words: Parcel.() -> Unit): Process = ask(binder, Wire.HELPER, code, words) {
        if (readInt() != Wire.OK) throw HelperRefused()
        val b = readStrongBinder()
        val pipes = List(3) { ParcelFileDescriptor.CREATOR.createFromParcel(this) }
        HelperProcess(b, ParcelFileDescriptor.AutoCloseOutputStream(pipes[0]), ParcelFileDescriptor.AutoCloseInputStream(pipes[1]), ParcelFileDescriptor.AutoCloseInputStream(pipes[2]))
    }

    /** The end to read of a watch over [game]: a byte comes when something may have happened to it. Closing it ends the watch. */
    fun watch(game: String): ParcelFileDescriptor = orAgain { l ->
        ask(l.binder, Wire.HELPER, Wire.WATCH, { writeString(game) }) {
            if (readInt() != Wire.OK) throw HelperRefused()
            ParcelFileDescriptor.CREATOR.createFromParcel(this)
        }
    }

    /** [game], in front, at [level] from 0 to 1; 1 gives it back. Whether that is so now (GameLevel.kt). */
    fun level(game: String, level: Float): Boolean = orAgain { l ->
        ask(l.binder, Wire.HELPER, Wire.LEVEL, { writeStrongBinder(me); writeString(game); writeFloat(level) }) { readInt() == Wire.OK }
    }

    /** The level [game] has now. */
    fun levelOf(game: String): Float = ask(binder, Wire.HELPER, Wire.LEVEL_OF, { writeString(game) }) { readFloat() }

    /** Android's service [name], whose [Rules.calls] are made by the helper: for its hidden interface's asInterface. */
    fun service(name: String): IBinder? {
        if (name !in Rules.calls) return null
        return object : Binder() {
            @Volatile private var now: HelperLink? = null
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                val pass = Parcel.obtain()
                try {
                    pass.writeInterfaceToken(Wire.HELPER)
                    pass.writeString(name); pass.writeInt(code); pass.writeInt(flags)
                    pass.appendFrom(data, 0, data.dataSize())
                    // Kept by whoever asked for it, longer than the helper it was made with: it goes by the one there now.
                    return (now ?: this@HelperLink).orAgain { now = it; it.binder.transact(Wire.CALL, pass, reply, flags) }
                } finally { pass.recycle() }
            }
        }
    }

    companion object {
        /** This process, to the helper: its programs end with it. */
        private val me = Binder()

        internal fun <T> ask(to: IBinder, face: String, code: Int, words: Parcel.() -> Unit, answer: Parcel.() -> T): T {
            val data = Parcel.obtain(); val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(face); data.words()
                if (!to.transact(code, data, reply, 0)) throw RemoteException("not understood")
                reply.readException()
                return reply.answer()
            } finally { data.recycle(); reply.recycle() }
        }
    }
}

/**
 * A program the helper runs. Unlike one of Shizuku's, it keeps Java's promises: [exitValue] says when it is still
 * running with the exception everything expects, so isAlive() and waitFor(time) are right.
 */
internal class HelperProcess(private val b: IBinder, private val input: OutputStream, private val output: InputStream, private val errors: InputStream) : Process() {
    @Volatile private var code: Int? = null

    /** Its code once it ended, waiting [ms] for it. The helper gone counts as ended: it takes its programs with it. */
    private fun ended(ms: Long): Int? = code ?: try {
        HelperLink.ask(b, Wire.PROCESS, Wire.WAIT, { writeLong(ms) }) { val done = readInt() == 1; val c = readInt(); if (done) c else null }
    } catch (e: DeadObjectException) { GONE }?.also { code = it }

    override fun getOutputStream() = input
    override fun getInputStream() = output
    override fun getErrorStream() = errors
    override fun exitValue(): Int = ended(0) ?: throw IllegalThreadStateException("still running")
    override fun waitFor(): Int { while (true) ended(STEP_MS)?.let { return it }; }
    override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
        val until = SystemClock.elapsedRealtime() + unit.toMillis(timeout)
        while (true) {
            val left = until - SystemClock.elapsedRealtime()
            if (ended(left.coerceIn(0, STEP_MS)) != null) return true
            if (left <= 0) return false
        }
    }
    override fun isAlive() = ended(0) == null
    override fun destroy() {
        if (code == null) runCatching { HelperLink.ask(b, Wire.PROCESS, Wire.KILL, { }) { } }
        for (s in listOf(input, output, errors)) runCatching { s.close() }
    }

    private companion object { const val STEP_MS = 1_000L; const val GONE = 137 }
}
