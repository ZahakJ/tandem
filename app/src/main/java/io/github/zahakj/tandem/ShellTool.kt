package io.github.zahakj.tandem

import android.os.IBinder

/**
 * Run as its own little program by the shell (`CLASSPATH=<Tandem's APK> app_process / io.github.zahakj.tandem.ShellTool
 * …`, through Shizuku or root; ShellCalls.kt): a few calls to Android's services that only the shell may make and
 * that apps can't even reach (Android hides those interfaces from apps, not from a program the shell starts). It
 * prints "ok" when the call was made. Nothing of Tandem runs here: no Context, no Application, framework classes only.
 *
 * - `focus <task>`: that task focused, its screen the one keys go to (IActivityTaskManager.setFocusedTask).
 * - `numbers`: under which numbers this Android takes the two calls for one screen's light (DeviceLink.kt). Only said: it
 *   calls nothing.
 * - `remove <task>…`: those tasks removed (IActivityTaskManager.removeTask).
 * - `clip <label> <uri> <mime>`: a clip of [uri] put on the clipboard as the shell, marked so SystemUI shows no popup.
 * - `content <physical display id> <seconds>`: how often the picture on that screen really changes (ContentRate.kt):
 *   the screen captured very small, a quarter of a second in each second at about the refresh rate, each capture
 *   compared with the last; a line `burst <changes> <ms> <captures>` after each burst. An emulator that shows a frame
 *   twice presents it twice, and only this tells. It runs only while Tandem renews its lease on stdin.
 */
object ShellTool {
    @JvmStatic
    fun main(args: Array<String>) {
        val ok = runCatching {
            when (args.getOrNull(0)) {
                "focus" -> atm().let { m -> m.javaClass.getMethod("setFocusedTask", Int::class.javaPrimitiveType).invoke(m, args[1].toInt()) }
                "remove" -> atm().let { m -> val r = m.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType); args.drop(1).forEach { r.invoke(m, it.toInt()) } }
                "numbers" -> println(LIGHT_CALLS.joinToString(" ") { "$it=" + number("android.hardware.display.IDisplayManager", it) })
                "clip" -> clip(args[1], args[2], args[3])
                "content" -> content(args[1].toLong(), args.getOrNull(2)?.toIntOrNull() ?: 600)
                else -> error("what?")
            }
        }.onFailure { System.err.println(it.cause ?: it) }.isSuccess
        println(if (ok) "ok" else "failed")
    }

    /**
     * Counts the picture's changes in short bursts: [BURST_MS] of captures every [EVERY_MS], so the screen is captured
     * about a quarter of the time (each capture is a small GPU pass in SurfaceFlinger). Lives only while Tandem holds
     * its lease: a line on stdin at least every [LEASE_MS], and gone at once when stdin closes (Tandem stopped it, or
     * died). One at a time: a second waits for the first to go, which its lease makes quick.
     */
    private fun content(physicalId: Long, seconds: Int) {
        if (!alone()) return
        val lease = java.util.concurrent.atomic.AtomicLong(android.os.SystemClock.uptimeMillis())
        val closed = java.util.concurrent.atomic.AtomicBoolean(false)
        Thread({
            runCatching { val r = System.`in`.bufferedReader(); while (r.readLine() != null) lease.set(android.os.SystemClock.uptimeMillis()) }
            closed.set(true)
        }, "lease").apply { isDaemon = true; start() }
        val sc = Class.forName("android.view.SurfaceControl")
        val token = sc.getMethod("getPhysicalDisplayToken", Long::class.javaPrimitiveType).invoke(null, physicalId) as IBinder
        val builder = Class.forName("android.view.SurfaceControl\$DisplayCaptureArgs\$Builder").getConstructor(IBinder::class.java).newInstance(token)
        builder.javaClass.methods.first { it.name == "setSize" && it.parameterTypes.size == 2 }.invoke(builder, W, H)
        val args = builder.javaClass.getMethod("build").invoke(builder)
        val capture = sc.methods.first { it.name == "captureDisplay" && it.parameterTypes.size == 1 }
        val px = IntArray(W * H)
        val end = android.os.SystemClock.uptimeMillis() + seconds.coerceAtMost(MAX_S) * 1000L
        fun held(): Boolean { val now = android.os.SystemClock.uptimeMillis(); return !closed.get() && now - lease.get() < LEASE_MS && now < end }
        while (held()) {
            val start = android.os.SystemClock.uptimeMillis()
            var last = 0; var fresh = 0; var taken = 0; var first = 0L; var at = 0L
            while (android.os.SystemClock.uptimeMillis() - start < BURST_MS) {
                val t0 = android.os.SystemClock.uptimeMillis()
                val shot = capture.invoke(null, args)
                if (shot != null) {
                    val hb = shot.javaClass.getMethod("getHardwareBuffer").invoke(shot) as android.hardware.HardwareBuffer
                    val bmp = android.graphics.Bitmap.wrapHardwareBuffer(hb, null)?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                    hb.close()
                    if (bmp != null) {
                        bmp.getPixels(px, 0, W, 0, 0, W, H)
                        bmp.recycle()
                        val h = px.contentHashCode()
                        if (taken == 0) first = t0 else if (h != last) fresh++
                        last = h; at = t0; taken++
                    }
                }
                val wait = 8 - (android.os.SystemClock.uptimeMillis() - t0)
                if (wait > 0) Thread.sleep(wait)
            }
            // The changes seen, over how long (from the first capture to the last), and how many captures.
            println("burst $fresh ${at - first} $taken")
            System.out.flush()
            val rest = EVERY_MS - (android.os.SystemClock.uptimeMillis() - start)
            if (rest > 0) Thread.sleep(rest)
        }
    }

    /**
     * Waits for an older counter to go, which its lease makes quick; false when one stays. They are found among the
     * shell's (and root's) own processes: nothing any app can hold, or pretend to be, to keep this one from starting.
     */
    private fun alone(): Boolean {
        val until = android.os.SystemClock.uptimeMillis() + LEASE_MS + 2_000
        val me = started(android.os.Process.myPid()) ?: return false
        while (true) {
            val older = java.io.File("/proc").list().orEmpty().mapNotNull { it.toIntOrNull() }.filter { counts(it) }.mapNotNull(::started)
            if (older.none { it.first < me.first || it.first == me.first && it.second < me.second }) return true
            if (android.os.SystemClock.uptimeMillis() > until) return false
            Thread.sleep(200)
        }
    }

    /** [pid] is a counter the shell or root runs. */
    private fun counts(pid: Int): Boolean = runCatching {
        android.system.Os.stat("/proc/$pid").st_uid.let { it == 0 || it == 2000 } && isCounter(java.io.File("/proc/$pid/cmdline").readText())
    }.getOrDefault(false)

    /** A process's words ([cmdline], as Android keeps them) are a counter's: not those of the shell that starts one. Plain, for tests. */
    internal fun isCounter(cmdline: String): Boolean = cmdline.split('\u0000').windowed(2).any { it == listOf(ShellTool::class.java.name, "content") }

    /** When [pid] started (since the handheld did), and itself, to order those started together; null when it is gone. */
    private fun started(pid: Int): Pair<Long, Int>? = runCatching {
        java.io.File("/proc/$pid/stat").readText().substringAfterLast(')').trim().split(' ')[19].toLong() to pid
    }.getOrNull()

    private const val BURST_MS = 250L
    private const val EVERY_MS = 1_000L
    private const val LEASE_MS = 3_000L
    private const val MAX_S = 600
    private const val W = 48
    private const val H = 27

    /** The calls for one screen's light, as Android's display service names them. */
    val LIGHT_CALLS = listOf("getBrightness", "setBrightness")

    private fun number(face: String, call: String): Int =
        Class.forName("$face\$Stub").getDeclaredField("TRANSACTION_$call").apply { isAccessible = true }.getInt(null)

    private fun service(name: String, stub: String): Any {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder
        return Class.forName("$stub\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }

    private fun atm() = service("activity_task", "android.app.IActivityTaskManager")

    private fun clip(label: String, uri: String, mime: String) {
        val desc = android.content.ClipDescription(label, arrayOf(mime))
        desc.extras = android.os.PersistableBundle().apply { putBoolean(ShellCalls.SUPPRESS_CLIPBOARD_OVERLAY, true) }
        val clip = android.content.ClipData(desc, android.content.ClipData.Item(android.net.Uri.parse(uri)))
        val cb = service("clipboard", "android.content.IClipboard")
        val set = cb.javaClass.methods.first { it.name == "setPrimaryClip" }
        var strings = 0
        val a = set.parameterTypes.map { t ->
            when {
                t == android.content.ClipData::class.java -> clip
                t == String::class.java -> if (strings++ == 0) ShellCalls.SHELL else null
                t == Int::class.javaPrimitiveType -> 0
                else -> null
            }
        }
        set.invoke(cb, *a.toTypedArray())
    }
}
