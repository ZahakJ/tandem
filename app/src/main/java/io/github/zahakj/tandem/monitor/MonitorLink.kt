package io.github.zahakj.tandem.monitor

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.zahakj.tandem.Shell

/**
 * Tandem's side of Tandem Monitor (MonitorService runs in its own process): a binding to it, which keeps it up and
 * brings it back if its process dies, commands through that binding (they work while Tandem is in the background,
 * where starting a service wouldn't), and whether it shows now ([shown]), so the companion underneath can stop
 * drawing.
 */
object MonitorLink {
    var shown by mutableStateOf(false)
        private set

    /** Tandem's own copy of the monitor settings, for its Settings rows. */
    var settings by mutableStateOf(MonitorSettings())
        internal set

    @Volatile private var messenger: Messenger? = null
    @Volatile private var binder: IBinder? = null
    private var bound = false
    private var app: Context? = null
    private val waiting = ArrayList<Message>()

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder = service
            messenger = service?.let(::Messenger)
            hello()
            synchronized(waiting) { waiting.toList().also { waiting.clear() } }.forEach(::deliver)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            // Its process died: Android starts it again for this binding. Until then it isn't healthy.
            Log.w(MonitorPrefs.TAG, "Monitor process gone; Android brings it back")
            binder = null
            messenger = null
            shown = false
            // Until it answers again the button is AYN's (it takes it back itself once it is up). Not when it is
            // already back: AYN's panel would then stay on over Tandem's.
            app?.takeIf { MonitorDevice.kind(it) == DeviceKind.Thor }?.let { a ->
                Thread({ if (!healthy()) AynPanel.restore(a) }, "tandem-ayn-back").start()
            }
        }

        override fun onBindingDied(name: ComponentName?) {
            binder = null
            messenger = null
            val ctx = app ?: return
            bound = false
            runCatching { ctx.unbindService(this) }
            connect(ctx)
        }
    }

    /**
     * Once, in Tandem's process: the settings, the shown state, and, when the middle button is Tandem's, the panel's
     * service started in the foreground and bound, so it is up for the first press.
     */
    fun init(ctx: Context) {
        if (app != null) return
        val a = ctx.applicationContext
        app = a
        settings = MonitorPrefs.load(a)
        Brightness.start(a)
        io.github.zahakj.tandem.ShizukuPeers.ask = { if (messenger != null) hello() }
        ContextCompat.registerReceiver(a, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                shown = i.getBooleanExtra(MonitorService.X_SHOWN, false)
            }
        }, IntentFilter(MonitorService.ACTION_SHOWN), ContextCompat.RECEIVER_NOT_EXPORTED)
        // The panel's Tandem button: leave the game for Tandem, the way the companion's Back does.
        ContextCompat.registerReceiver(a, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                io.github.zahakj.tandem.GameCompanion.backToTandem(io.github.zahakj.tandem.GameCompanion.current() ?: c)
            }
        }, IntentFilter(MonitorService.ACTION_TO_TANDEM), ContextCompat.RECEIVER_NOT_EXPORTED)
        // A press for the panel: the game's companion holds itself up on its Monitor view (CompanionPanel) when it can.
        ContextCompat.registerReceiver(a, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                // Too late: the monitor has already shown its own window (it waits COMPANION_WAIT_MS); two would cover each other.
                val sent = i.getLongExtra(MonitorService.X_AT, 0L)
                if (sent > 0 && SystemClock.uptimeMillis() - sent > MonitorService.COMPANION_WAIT_MS - 100) { Log.w(MonitorPrefs.TAG, "Middle button reached Tandem too late for the companion"); return }
                if (runCatching { io.github.zahakj.tandem.GameCompanion.panelPress(c) }.getOrDefault(false)) resultCode = MonitorService.PANEL_HELD
            }
        }, IntentFilter(MonitorService.ACTION_PANEL), ContextCompat.RECEIVER_NOT_EXPORTED)
        if (MonitorDevice.maker(a) == Maker.Retroid) hearOwnButton(a)
        if (Shortcuts.needsService(settings, MonitorDevice.kind(a))) {
            MonitorService.start(a)
            connect(a)
        }
    }

    /** Settings waits for a button (Pick a button…): called when the handheld's own monitor button is the one pressed. */
    var ownPressed: (() -> Unit)? = null

    /** When the handheld's own monitor button last said anything (uptime, ms). */
    @Volatile var ownAt = -1L
        private set

    /**
     * A Retroid's monitor button (RetroidPanel.kt), heard while Tandem runs: the first press that arrives says the button can be
     * given to Tandem's panel. Nothing is done with the press itself; only the system may send it.
     */
    private fun hearOwnButton(a: Context) {
        ContextCompat.registerReceiver(a, object : BroadcastReceiver() {
            private val press = MiddlePress()
            override fun onReceive(c: Context, i: Intent) {
                val extras = i.extras
                val map = extras?.keySet()?.associateWith { @Suppress("DEPRECATION") extras.get(it) }.orEmpty()
                ownAt = SystemClock.uptimeMillis()
                if (press.event(MiddleExtras.action(map), ownAt) != Press.Tap) return
                if (!settings.ownButton) update(a) { it.copy(ownButton = true) }
                val waiting = ownPressed ?: return
                ownPressed = null
                waiting()
                // The press that picked it opened Retroid's panel as well.
                Thread({ RetroidPanel.close() }, "tandem-retroid-panel").start()
            }
        }, IntentFilter(MonitorService.MIDDLE_ACTION), MonitorService.middlePermission(a), null, ContextCompat.RECEIVER_EXPORTED)
    }

    // ---- Shizuku's binder, shared with the monitor's process (ShizukuPeers) ----

    private val replies by lazy {
        Messenger(android.os.Handler(android.os.Looper.getMainLooper()) { m ->
            when (m.what) {
                MonitorService.MSG_SHIZUKU -> app?.let { io.github.zahakj.tandem.ShizukuPeers.take(m.data?.getBinder(io.github.zahakj.tandem.ShizukuPeers.X_BINDER), it.packageName) }
                MonitorService.MSG_ASK -> hello()
            }
            true
        })
    }

    /** Tells the monitor's process where to answer, with this process's Shizuku binder when it has one. */
    private fun hello() {
        val m = Message.obtain(null, MonitorService.MSG_HELLO).apply {
            replyTo = replies
            data = Bundle().apply { io.github.zahakj.tandem.ShizukuPeers.own()?.let { putBinder(io.github.zahakj.tandem.ShizukuPeers.X_BINDER, it) } }
        }
        deliver(m)
    }

    fun connect(ctx: Context) {
        if (bound) return
        val a = ctx.applicationContext
        app = a
        bound = runCatching { a.bindService(Intent(a, MonitorService::class.java), conn, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!bound) Log.w(MonitorPrefs.TAG, "Monitor service not bound")
    }

    /** The monitor's process is up and answers: only then is the middle button kept from AYN's panel. */
    fun healthy(): Boolean = binder?.let { it.isBinderAlive && it.pingBinder() } == true

    private fun send(ctx: Context, what: Int, data: Bundle = Bundle()) {
        val m = Message.obtain(null, what).apply { this.data = data }
        if (messenger == null) {
            synchronized(waiting) { waiting += m }
            connect(ctx)
        } else deliver(m)
    }

    private fun deliver(m: Message) {
        runCatching { messenger?.send(m) }.onFailure { Log.w(MonitorPrefs.TAG, "Monitor didn't answer", it) }
    }

    /** Whether Tandem may draw over apps now (the monitor is an overlay window). */
    fun canShow(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    /** Android's "Display over other apps" screen for Tandem, where drawing over apps is allowed by hand. */
    fun overlaySettings(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Allows drawing over apps with device access (the shell may set the app op); true once it's allowed. Blocking: call
     * off the main thread.
     */
    fun grantOverlay(ctx: Context): Boolean {
        if (canShow(ctx)) return true
        Shell.run("appops", "set", ctx.packageName, "SYSTEM_ALERT_WINDOW", "allow")
        return canShow(ctx)
    }

    /** Shows the monitor on display [display] (the bottom screen when -1), timing [pkg]'s frames (null: the app in front). */
    fun show(ctx: Context, display: Int = -1, pkg: String? = null) =
        send(ctx, MonitorService.MSG_SHOW, Bundle().apply { putInt(MonitorService.X_DISPLAY, display); putString(MonitorService.X_PKG, pkg) })

    /** Shows the monitor over the game on the one screen, with the controller (the in-game menu's Monitor). */
    fun showWithKeys(ctx: Context) = send(ctx, MonitorService.MSG_SHOW, Bundle().apply {
        putInt(MonitorService.X_DISPLAY, android.view.Display.DEFAULT_DISPLAY); putBoolean(MonitorService.X_CONTROLLER, true)
    })

    fun hide(ctx: Context) = send(ctx, MonitorService.MSG_HIDE)

    fun toggle(ctx: Context, display: Int = -1, pkg: String? = null) =
        send(ctx, MonitorService.MSG_TOGGLE, Bundle().apply { putInt(MonitorService.X_DISPLAY, display); putString(MonitorService.X_PKG, pkg) })

    fun update(ctx: Context, change: (MonitorSettings) -> MonitorSettings) {
        val a = ctx.applicationContext
        val was = MonitorPrefs.load(a)
        val s = change(was)
        if (s.turnsOnSince(was)) RootShell.askAgain(a)
        MonitorPrefs.save(a, s)
        settings = s
        val kind = MonitorDevice.kind(a)
        val needed = Shortcuts.needsService(s, kind)
        if (needed) MonitorService.start(a)
        // AYN's panel back on at once when Tandem may no longer keep it off (the button given back, Home elsewhere, the
        // player's agreement withdrawn), whether or not the monitor's process is there to do it.
        if (kind == DeviceKind.Thor && AynPanel.action(a, s) == AynAction.Restore) Thread({ AynPanel.sync(a, s) }, "tandem-ayn-back").start()
        if (needed || bound) send(a, MonitorService.MSG_PREFS)
        // No button picked any more: the service Tandem switched on for one goes off again.
        io.github.zahakj.tandem.A11yHeal.settle(a)
    }

    /** A backup was put back: the Monitor's part of it came as one file ([MonitorBackup]). Blocking; the settings change on the main thread, as the rows change them. False when they couldn't be saved. */
    fun restored(ctx: Context, held: java.io.File): Boolean {
        val a = ctx.applicationContext
        val back = if (held.isFile) runCatching { MonitorBackup.read(held.readText()) }.getOrNull() else null
        held.delete()
        if (back == null) return true
        val kind = MonitorDevice.kind(a)
        // With device access the service comes on for a button put back, as it does for one picked.
        val keys = io.github.zahakj.tandem.ControllerHomeService.enabled(a) || io.github.zahakj.tandem.access.OneYes.ready(a)
        val learned = MonitorPrefs.learnedKey(a)
        val change = java.util.concurrent.FutureTask {
            update(a) { MonitorBackup.merge(back, it, kind, MonitorDevice.name, keys, learned) }
            if (Shortcuts.needsService(settings, kind)) connect(a)
            io.github.zahakj.tandem.ui.OneYesAsk.quiet(a, *io.github.zahakj.tandem.ui.panelNeeds(kind))
            MonitorPrefs.saved(a)?.let(MonitorPrefs::encode) == MonitorPrefs.encode(settings)
        }
        val main = android.os.Looper.getMainLooper()
        if (main.isCurrentThread) change.run() else android.os.Handler(main).post(change)
        return runCatching { change.get(10, java.util.concurrent.TimeUnit.SECONDS) }.getOrElse { change.cancel(false); false }
    }

    /**
     * Tandem came to the front: when it became Home or stopped being Home since the settings were read, the middle
     * button changes hands now (the monitor started or told, AYN's panel given back), as a change in Settings would.
     * AYN's panel left off when it shouldn't be (an older build, a boot without Shizuku) is switched back on too.
     */
    fun recheck(ctx: Context) {
        if (app == null) return
        val a = ctx.applicationContext
        Thread({
            val home = MonitorPrefs.isHome(a)
            if (home != settings.home) android.os.Handler(android.os.Looper.getMainLooper()).post { update(a) { it.copy(home = home) } }
            else if (MonitorDevice.kind(a) == DeviceKind.Thor && AynPanel.action(a, MonitorPrefs.load(a)) == AynAction.Restore) AynPanel.restore(a)
        }, "tandem-home-check").start()
    }

    // ---- the middle button, from the accessibility service ----

    private var learned: Int? = null
    private var learnedRead = 0L
    private var downAt = -1L
    /** Until when the middle key goes through untouched (Tandem handing a hold on to AYN's panel). */
    private var passUntil = 0L

    /**
     * A key the accessibility service sees (on its key thread). Returns true to keep it. The middle button is kept only
     * when it is known (learned), the player gave it to the monitor, and the monitor answers; anything else goes on as
     * if Tandem weren't there.
     */
    fun onKey(ctx: Context, e: KeyEvent): Boolean {
        val now = SystemClock.uptimeMillis()
        val learned = middleKey(ctx)
        val code = e.keyCode
        if (code != learned) {
            // Unknown keys might be the middle button: the monitor matches them with AYN's broadcast to learn it.
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && MiddleLearn.candidate(code) && bound && MonitorDevice.kind(ctx) == DeviceKind.Thor) {
                send(ctx, MonitorService.MSG_KEY_SEEN, Bundle().apply { putInt(MonitorService.X_CODE, code); putLong(MonitorService.X_AT, now) })
            }
            return false
        }
        if (now < passUntil) return false
        // Home read fresh: AYN's launcher may have been picked since Tandem last looked (issue #73).
        val mode = Shortcuts.middle(settings.copy(home = MonitorPrefs.isHome(ctx)), MonitorDevice.kind(ctx))
        if (mode == MiddleMode.Ayn || !healthy()) return false
        when (e.action) {
            KeyEvent.ACTION_DOWN -> { if (e.repeatCount == 0) downAt = now; return true }
            KeyEvent.ACTION_UP -> {
                // How long this press was held, from the release itself (its down time): a press whose down this
                // service never saw (it was reconnecting, 2026-12-05 20:37) is never taken for a hold of minutes.
                val held = e.eventTime - e.downTime >= HOLD_MS && e.eventTime - e.downTime < MiddlePress.STALE_MS
                downAt = -1
                val p = if (held) Press.Hold else Press.Tap
                if (mode.ours(p)) {
                    // The panel decides what the press does (open, close, or the screens for a hold).
                    send(ctx, MonitorService.MSG_PRESS, Bundle().apply {
                        putBoolean(MonitorService.X_HOLD, held); putLong(MonitorService.X_AT, now)
                        putString(MonitorService.X_PKG, io.github.zahakj.tandem.GameCompanion.current()?.gamePackage)
                    })
                } else {
                    // A hold for AYN (it turns the bottom screen off): the press is handed on as if it had never been kept.
                    passUntil = now + 2_000
                    Thread({ Shell.run("input", "keyevent", "--longpress", code.toString()) }, "tandem-middle-pass").start()
                }
                return true
            }
        }
        return true
    }

    /** The middle button's key code, once learned (read again every ten seconds at most). */
    fun middleKey(ctx: Context): Int? {
        val now = SystemClock.uptimeMillis()
        if (now - learnedRead > 10_000) { learned = MonitorPrefs.learnedKey(ctx); learnedRead = now }
        return learned
    }

    /** A hold (the bottom screen off) is a deliberate press: well past a quick tap's length. */
    const val HOLD_MS = MiddlePress.HOLD_MS

    // ---- a picked button (Open the Monitor with › Pick a button…), from the accessibility service ----

    /** One picked button and its gesture; [run] when it is made. On the key thread. */
    private class Watch(private val run: (Context, Long) -> Unit) {
        private var gestures: GestureKeys? = null
        private var gesturesFor: Pair<Int, Gesture>? = null
        private var keyHandler: android.os.Handler? = null
        private val holdCheck = Runnable { checkHold() }
        @Volatile private var holdCtx: Context? = null

        fun on(ctx: Context, e: KeyEvent, sc: Shortcut): Boolean {
            val g = gestures.takeIf { gesturesFor == sc.key!! to sc.gesture } ?: GestureKeys(sc.gesture).also { gestures = it; gesturesFor = sc.key!! to sc.gesture }
            val now = SystemClock.uptimeMillis()
            val verdict = when (e.action) {
                KeyEvent.ACTION_DOWN -> g.down(now, e.repeatCount)
                KeyEvent.ACTION_UP -> g.up(now)
                else -> KeyVerdict.PASS
            }
            if (verdict.open) run(ctx, now)
            // Hold: look again once it has been held long enough (the key may send no repeats meanwhile).
            val due = g.holdDue()
            val h = keyHandler ?: android.os.Looper.myLooper()?.let { android.os.Handler(it) }?.also { keyHandler = it }
            h?.removeCallbacks(holdCheck)
            if (due >= 0 && h != null) { holdCtx = ctx.applicationContext; h.postAtTime(holdCheck, due) }
            return verdict.keep
        }

        private fun checkHold() {
            val ctx = holdCtx ?: return
            if (gestures?.held(SystemClock.uptimeMillis()) == true) run(ctx, SystemClock.uptimeMillis())
        }
    }

    private val panelKey = Watch(::openFromKey)
    /** The menu over the game with two screens (InGameMenu.kt): in this process, so nothing else has to be up for it. */
    private val menuKey = Watch { ctx, _ -> android.os.Handler(android.os.Looper.getMainLooper()).post { io.github.zahakj.tandem.InGameMenu.pressOwn(ctx) } }

    /**
     * Any key the accessibility service sees, before anything else of Tandem's (on its key thread). When it is a
     * picked button, its gesture decides (Shortcut.kt, [GestureKeys]): true keeps the event from the app in front. A key
     * that isn't a picked button, or any key while no button is picked, goes on untouched (false).
     */
    fun onShortcutKey(ctx: Context, e: KeyEvent): Boolean {
        // The panel's button is always the panel's.
        val sc = Shortcuts.resolve(settings, MonitorDevice.kind(ctx))
        if (sc.keyActive && e.keyCode == sc.key) return panelKey.on(ctx, e, sc)
        val m = Shortcuts.menu(settings)
        return m.keyActive && e.keyCode == m.key && io.github.zahakj.tandem.LaunchDisplay.secondary(ctx) != null && menuKey.on(ctx, e, m)
    }

    /** The picked button's gesture: the panel opens or closes, over the game in front. */
    private fun openFromKey(ctx: Context, now: Long) {
        send(ctx, MonitorService.MSG_SHORTCUT, Bundle().apply {
            putLong(MonitorService.X_AT, now)
            putString(MonitorService.X_PKG, io.github.zahakj.tandem.GameCompanion.current()?.gamePackage)
        })
    }
}
