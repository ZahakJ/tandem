package io.github.zahakj.tandem

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.InputDevice
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.ui.Toasts
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Controller passthrough: an external controller plays as the handheld's built-in one. Emulators bind player 1 to
 * the built-in controller (Eden by its GUID, RetroArch by its port), so instead of asking each of them to switch,
 * Tandem's small helper (src/padlink/padlink.c) grabs the external pad's input node, so nothing else sees it, and
 * writes its buttons and sticks, translated by [PadMap], into the built-in controller's node. Every game then gets
 * them from the device it already listens to, at once and mid-game; the built-in controls keep working alongside.
 *
 * Writing to an input node needs the `input` group: the helper runs through Shizuku (the shell user has it) or root
 * (`su`). Android's own SELinux policy lets the shell neither run a file from an app's library folder nor write to an
 * input node, so Shizuku works only where SELinux is permissive (the AYN Thor's firmware); anywhere else the helper
 * fails to start that way and root takes over. Without either, or a build without the helper, the feature stays
 * hidden.
 *
 * Which pad is in use is [PadPlan]'s state; this object carries it out. Helper work (dumpsys, starting and stopping
 * it) runs on one background thread; the state lives on the main thread.
 */
object PadLink {
    private const val TAG = "TandemPad"
    /** How long after a launch the game is taken to be in front (Tandem no longer on top). */
    private const val GAME_SETTLE_MS = 2_000L
    private const val HELPER = "libpadlink.so"
    /** How long a "Play with <name>" offer waits for A or Start. */
    const val OFFER_MS = 12_000L

    var state by mutableStateOf(PadPlan.State())
        private set

    /** The pad whose A and Start the helper hears: only then is it offered, for elsewhere the offer would lead nowhere. */
    private var heard by mutableStateOf<String?>(null)

    /** The pad on offer, for the companion's card (null: none). */
    val offer: PadPlan.Pad? get() = state.pad(state.offer)?.takeIf { it.descriptor == heard }

    /** The pad in use, or null for the built-in controls. */
    val linked: PadPlan.Pad? get() = state.pad(state.linked)

    /** A short message for the bottom screen during a game ([notice] then clears itself, so its language can't go stale). */
    var notice by mutableStateOf<String?>(null)
        private set

    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "tandem-padlink") }

    /** Whether this build has the helper and the device has a built-in controller to drive. */
    fun supported(ctx: Context): Boolean =
        File(ctx.applicationInfo.nativeLibraryDir, HELPER).isFile && builtIn() != null

    /** Supported, and Shizuku or root is there to run the helper. Cheap: no command is run. */
    fun available(ctx: Context): Boolean = supported(ctx) && (Shell.ready() || Root.present())

    /** Why it isn't available, in one line (Settings shows it). */
    fun whyNot(ctx: Context): String = when {
        !File(ctx.applicationInfo.nativeLibraryDir, HELPER).isFile -> Tx.s(R.string.controls_padlink_no_helper)
        builtIn() == null -> Tx.s(R.string.controls_padlink_no_builtin)
        else -> Tx.s(R.string.controls_padlink_needs_shizuku)
    }

    /** One Android itself calls built in; by its name only where there is none, as a pad may carry any name. */
    private fun builtIn(): InputDevice? = builtIns().firstOrNull()
    private fun builtIns(): List<InputDevice> = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }
        .filter { Gamepads.isPad(it) && Gamepads.isBuiltIn(it) }.sortedBy { it.isExternal }

    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        devicesChanged()
    }

    /** Controllers came or went (Gamepads), or the auto setting changed. */
    fun devicesChanged() {
        val ctx = app ?: return
        if (!available(ctx)) {
            if (state.linked != null || state.offer != null) dispatch(PadPlan.Event.Choose(null))
            return
        }
        val pads = Gamepads.connected().map { PadPlan.Pad(it.descriptor, it.name.orEmpty().ifBlank { Tx.s(R.string.controls_pad_unnamed) }) }
        dispatch(PadPlan.Event.Devices(pads, inGame(ctx), ControllerStore.settings.usePads))
    }

    /** The user picked a pad, or null for the built-in controls. */
    fun choose(descriptor: String?) {
        if (descriptor != null) askAgain()
        devicesChanged()
        dispatch(PadPlan.Event.Choose(descriptor))
    }

    /** The next choice, for the Controller tile: Built-in, then each connected pad. */
    fun cycle() {
        askAgain()
        devicesChanged()
        if (state.pads.isEmpty()) { show(Tx.s(R.string.controls_padlink_no_pads)); return }
        dispatch(PadPlan.Event.Choose(PadPlan.next(state)))
    }

    /** A game just started (Sessions): a pad connected before it is offered once the game is in front. */
    fun gameStarted() {
        main.postDelayed({ devicesChanged() }, GAME_SETTLE_MS)
    }

    fun accept() { askAgain(); dispatch(PadPlan.Event.Accept) }

    /** The player turned this on: root may be asked for again, if it was refused before. */
    fun askAgain() { app?.let(io.github.zahakj.tandem.monitor.RootShell::askAgain) }
    fun decline() = dispatch(PadPlan.Event.Decline)

    /** A game is in front: Tandem isn't, and a play session or the bottom-screen companion is open. */
    private fun inGame(ctx: Context): Boolean =
        !Gamepads.tandemTop && (GameCompanion.up() || Sessions.openKey(ctx) != null)

    private val expire = Runnable { if (state.offer != null) decline() }

    private fun dispatch(e: PadPlan.Event) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { dispatch(e) }; return }
        val before = state
        val step = PadPlan.reduce(before, e)
        state = step.state
        if (state.linked != before.linked || state.offer != before.offer) Log.i(TAG, "${e::class.simpleName}: linked ${before.linked?.take(6)} -> ${state.linked?.take(6)}, offer ${before.offer?.take(6)} -> ${state.offer?.take(6)}")
        step.notice?.let { show(it.text) }
        if (state.offer != before.offer) {
            main.removeCallbacks(expire)
            heard = null
        }
        val want = state.linked?.let { Want(it, link = true) } ?: state.offer?.let { Want(it, link = false) }
        if (want != wanted) {
            wanted = want
            worker.execute { reconcile() }
        }
    }

    /** The helper listens to [pad]: now it is offered. */
    private fun hears(pad: String) {
        if (state.offer != pad || heard == pad) return
        heard = pad
        main.removeCallbacks(expire)
        main.postDelayed(expire, OFFER_MS)
        offer?.let { if (GameCompanion.up()) notice = null else systemToast(Tx.s(R.string.controls_padlink_offer_toast, it.name)) }
    }

    // --- Messages -------------------------------------------------------------------------------------------------

    private val clearNotice = Runnable { notice = null }

    private fun show(text: String) {
        when {
            Gamepads.tandemTop -> Toasts.show(text)
            GameCompanion.up() -> {
                notice = text
                main.removeCallbacks(clearNotice)
                main.postDelayed(clearNotice, Toasts.DEFAULT_MS)
            }
            else -> systemToast(text)
        }
    }

    /** No Tandem window to show it in (the game has both screens): Android's own toast, over the game. */
    private fun systemToast(text: String) {
        val ctx = app ?: return
        runCatching { android.widget.Toast.makeText(ctx, text, android.widget.Toast.LENGTH_LONG).show() }
    }

    // --- The helper (worker thread only) --------------------------------------------------------------------------

    private data class Want(val pad: String, val link: Boolean)

    @Volatile private var wanted: Want? = null
    private var running: Helper? = null

    /** Makes the running helper match [wanted]: nothing, watching a pad, or linking it. */
    private fun reconcile() {
        val want = wanted
        val have = running
        if (have != null && have.alive() && want != null && have.pad == want.pad) {
            if (want.link && !have.link) { have.send('l'); have.link = true }
            else if (!want.link && have.link) { have.send('w'); have.link = false }
            if (!want.link) main.post { hears(want.pad) }
            return
        }
        if (have != null) Log.i(TAG, "Helper restart: alive=${have.alive()} same=${have.pad == want?.pad} want=$want")
        have?.stop()
        running = null
        if (want == null) return
        val h = start(want)
        if (h == null) {
            // Root taken back since: it isn't asked for again on the next offer. A pad pulled out meanwhile says nothing about root.
            if (io.github.zahakj.tandem.monitor.RootShell.wasRefused()) rootPads(false)
            main.post { if (wanted == want) { wanted = null; dispatch(PadPlan.Event.Failed(want.pad)) } }
            return
        }
        running = h
        if (!want.link) main.post { hears(want.pad) }
    }

    /** Runs a short command through Shizuku, else through root where [root] says it may be asked for (each argument quoted); its output or null. */
    internal fun command(root: Boolean, vararg cmd: String): String? = Shell.runUnasked(*cmd) ?: if (root) Root.run(cmd.asList()) else null

    /**
     * Whether root may be used for [want]. A pad the player chose, or lets play whenever it connects: yes. One only to
     * be offered: where root was given before, never so that the root app asks by itself because a pad was plugged in.
     */
    private fun mayRoot(want: Want): Boolean =
        want.link || io.github.zahakj.tandem.monitor.RootShell.granted || ControllerStore.settings.rootPads

    private fun readLayout(path: String?, root: Boolean): KeyLayout {
        // Only a plain .kl path from dumpsys: it goes to `cat` through root.
        if (path == null || !PadArgs.layout(path)) return KeyLayout(emptyMap(), emptyMap())
        val text = runCatching { File(path).readText() }.getOrNull() ?: command(root, "cat", path).orEmpty()
        return KeyLayout.parse(text)
    }

    private fun start(want: Want): Helper? {
        val ctx = app ?: return null
        val own = builtIns().ifEmpty { return null }
        val root = mayRoot(want)
        val nodes = InputNodes.parse(command(root, "dumpsys", "input") ?: return null)
        val from = nodes.firstOrNull { it.descriptor == want.pad } ?: return null.also { Log.w(TAG, "No input node for the pad") }
        // The handheld's own is never a Bluetooth one, whatever it is called.
        val to = own.firstNotNullOfOrNull { t -> InputNodes.find(nodes, t.descriptor, t.name)?.takeIf { !it.bluetooth } } ?: return null.also { Log.w(TAG, "No input node for ${own.first().name}") }
        // The helper runs as root on these: only /dev/input/eventN (a pad's name, which it chooses itself, never goes there).
        if (!PadArgs.node(from.path) || !PadArgs.node(to.path)) return null.also { Log.w(TAG, "Unexpected input node path") }
        val nintendo = want.pad in ControllerStore.nintendo
        val source = readLayout(from.keyLayout ?: "/system/usr/keylayout/Generic.kl", root)
        val rules = PadMap.build(source, readLayout(to.keyLayout, root), nintendo).map { it.arg }
        val accept = PadMap.acceptKeys(source, nintendo).joinToString(",")
        val exe = File(ctx.applicationInfo.nativeLibraryDir, HELPER).path
        val args = listOf(exe, from.path, to.path, if (want.link) "link" else "watch") + rules + listOfNotNull(accept.ifEmpty { null }?.let { "A$it" })
        // Shizuku first (allowed already, no prompt), root when Shizuku can't (or isn't there).
        for (via in listOfNotNull("shizuku", "root".takeIf { root })) {
            val p = (if (via == "shizuku") Shell.spawn(args) else Root.spawn(args)) ?: continue
            val h = Helper(want.pad, p, want.link)
            // The first time, the root app asks the user: give them time to answer.
            if (h.awaitReady(if (via == "root") 30 else 3)) {
                if (via == "root") rootPads(true)
                Log.i(TAG, "Helper up through $via: ${from.name} to ${to.name}, ${if (want.link) "linked" else "watching"}")
                return h
            }
            h.stop()
        }
        return null
    }

    private fun rootPads(on: Boolean) { if (ControllerStore.settings.rootPads != on) ControllerStore.update { it.copy(rootPads = on) } }

    /** One running helper and the thread that reads what it says. */
    private class Helper(val pad: String, val process: Process, @Volatile var link: Boolean) {
        private val input = process.outputStream
        private val ready = java.util.concurrent.CountDownLatch(1)
        @Volatile private var stopping = false
        @Volatile private var failed = false
        /** It said "ready": from then on its errors and its end are the pad's (before, start() tries the next way). */
        @Volatile private var up = false

        init {
            Thread({ read() }, "tandem-padlink-out").start()
        }

        fun awaitReady(seconds: Long): Boolean = ready.await(seconds, TimeUnit.SECONDS) && !failed

        fun alive(): Boolean = Shell.alive(process)

        fun send(c: Char) {
            runCatching { input.write(c.code); input.flush() }
        }

        /** Asks it to let go (it puts every button and stick back first), then makes sure it is gone. */
        fun stop() {
            stopping = true
            if (!letGoOfPad(process)) Log.w(TAG, "The helper didn't end by itself")
        }

        private fun read() {
            runCatching {
                process.inputStream.bufferedReader().forEachLine { line ->
                    if (line != "ready") Log.i(TAG, "Helper said: $line")
                    when {
                        line == "ready" -> { up = true; ready.countDown() }
                        line == "accept" -> main.post { if (wanted?.pad == pad) accept() }
                        line == "gone" -> main.post { if (wanted?.pad == pad) { wanted = null; dispatch(PadPlan.Event.Gone(pad)) } }
                        line.startsWith("error") -> {
                            Log.w(TAG, "Helper: $line")
                            failed = true
                            ready.countDown()
                            if (up) main.post { if (wanted?.pad == pad) { wanted = null; dispatch(PadPlan.Event.Failed(pad)) } }
                        }
                    }
                }
            }
            Log.i(TAG, "Helper ended (${if (stopping) "asked to stop" else "by itself"})")
            ready.countDown()
            // Ended without saying why (killed, or it couldn't run at all): the pad is free again.
            if (up && !stopping && !failed) {
                failed = true
                main.post { if (wanted?.pad == pad && link) { wanted = null; dispatch(PadPlan.Event.Failed(pad)) } }
            }
        }
    }
}

/** Asks a helper to let go, gives it the time to put every button and stick back, and only then ends it. False when it had to be ended. */
internal fun letGoOfPad(p: Process, ms: Long = 800): Boolean {
    runCatching { p.outputStream.apply { write('q'.code); flush() } }
    runCatching { p.outputStream.close() }
    return Shell.ends(p, ms).also { Shell.release(p) }
}

/** Root through `su` (Magisk and the like), for when Shizuku isn't running. Asks the root app the first time (RootShell). */
object Root {
    fun present(): Boolean = io.github.zahakj.tandem.monitor.RootShell.present()

    fun spawn(cmd: List<String>): Process? = if (!io.github.zahakj.tandem.monitor.RootShell.allowed()) null else runCatching {
        // One line for `su -c`, each argument quoted (ShellCalls.kt), so the shell reads none of it.
        ProcessBuilder("su", "-c", shellLine(cmd)).start()
    }.getOrNull()

    fun run(cmd: List<String>): String? {
        val p = spawn(cmd) ?: return null
        return runCatching {
            p.outputStream.close()
            val out = p.inputStream.bufferedReader().readText()
            if (p.waitFor() == 0) out else null
        }.getOrNull()
    }
}
