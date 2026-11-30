package io.github.zahakj.tandem.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.zahakj.tandem.FocusGuard
import io.github.zahakj.tandem.GameResume
import io.github.zahakj.tandem.Processes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.MonitorHub
import io.github.zahakj.tandem.ui.FpsPill
import io.github.zahakj.tandem.ui.MonitorTheme
import rikka.shizuku.ShizukuProvider
import java.util.concurrent.Executors

/**
 * Tandem's panel, in a process of its own (`:monitor`): a small service that draws the panel (Hub.kt, ui/MonitorHub.kt)
 * as an overlay window on the bottom screen, samples only while that window shows ([Sampler]), and answers the Thor's
 * middle button.
 *
 * It is apart from Tandem's process on purpose: a crash in Tandem's screens can't take the panel down, and one here
 * can't take Tandem down. It loads none of Tandem's stores; its settings are MonitorPrefs' small file. A crash is
 * written down ([MonitorPrefs.writeCrash], shown in System › Monitor) and the process comes back by itself.
 *
 * While the middle button is Tandem's, the service is always up, in the foreground with a silent notification:
 * started with Tandem, at boot and after an update (MonitorStarter), kept by Tandem's binding (MonitorLink) and
 * brought back by Android if it is ever killed (START_STICKY). Up but hidden, it costs next to nothing: no thread, no
 * timer, no sampling; it sleeps in its looper until a broadcast (the middle button, the screen going on or off) or a
 * message from Tandem wakes it.
 */
class MonitorService : Service(), HubHost {
    private val main = Handler(Looper.getMainLooper())
    /** Shell work after a press (AYN's panel, the focus): one at a time, off the main thread. */
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "tandem-monitor-press") }
    private var overlay: Overlay? = null
    private var sampler: Sampler? = null
    private var settings = MonitorSettings()
    private val press = MiddlePress()
    private val gate = PressGate()
    private var screenOn = true
    private var lastKey: Pair<Int, Long>? = null
    /** When AYN's broadcast last carried a release: then AYN's panel toggled too. */
    @Volatile private var broadcastAt = 0L
    private val hub by lazy { Hub(this, this) }

    /** What the overlay shows. */
    private var snap by mutableStateOf(Snapshot())
    private var mini by mutableStateOf(false)
    private var lastPress by mutableStateOf<String?>(null)
    /** The game on the companion, read each time the panel opens. */
    private var playing by mutableStateOf<NowPlaying?>(null)
    /** The frame rate held steady across gaps (Readout.kt). */
    private val hold = ReadoutHold()
    private var readout by mutableStateOf<Readout?>(null)
    /** The small frame-rate pill is wanted while a game plays (the setting, and a game's companion is up). */
    private var pillWanted = false
    private var pillDisplay = -1
    /** One screen off: our own black window over it (display id to view). */
    private val covers = HashMap<Int, android.view.View>()
    private var coveredLevel: Int? = null

    private val messenger = Messenger(Handler(Looper.getMainLooper()) { m -> handle(m); true })

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onCreate() {
        super.onCreate()
        val crashed = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { MonitorPrefs.writeCrash(this, e) }
            Log.e(MonitorPrefs.TAG, "Monitor crashed", e)
            // The button goes back to AYN until the panel is up again.
            runCatching { AynPanel.set(this, true) }
            crashed?.uncaughtException(t, e)
        }
        // Shizuku's binder arrives by itself only in the process that holds its provider: ask for it here.
        runCatching { ShizukuProvider.requestBinderForNonProviderProcess(this) }
        settings = MonitorPrefs.load(this)
        ContextCompat.registerReceiver(this, middle, IntentFilter().apply { addAction(MIDDLE_ACTION) }, ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(this, screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }, ContextCompat.RECEIVER_NOT_EXPORTED)
        runCatching { contentResolver.registerContentObserver(Settings.System.getUriFor(AynKeys.SCREENS), false, screensChanged) }
        applyScreens()
        arm()
        Log.i(MonitorPrefs.TAG, "Monitor process up, middle button ${settings.middleMode}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW -> show(intent.getIntExtra(X_DISPLAY, -1), intent.getStringExtra(X_PKG), controller = false)
            ACTION_HIDE -> hide()
            ACTION_TOGGLE -> toggle(intent.getIntExtra(X_DISPLAY, -1), intent.getStringExtra(X_PKG), controller = false)
            else -> {
                // Started (Tandem, boot, an update, or Android bringing it back): a start in the foreground must show
                // its notification at once, even when the button turned out to be AYN's; arm() takes it away then.
                if (intent?.getBooleanExtra(X_FOREGROUND, false) == true) foreground()
                settings = MonitorPrefs.load(this)
                arm()
            }
        }
        return START_STICKY
    }

    private fun handle(m: Message) {
        val data: Bundle = m.data ?: Bundle()
        when (m.what) {
            MSG_SHOW -> show(data.getInt(X_DISPLAY, -1), data.getString(X_PKG), controller = false)
            MSG_HIDE -> hide()
            MSG_TOGGLE -> toggle(data.getInt(X_DISPLAY, -1), data.getString(X_PKG), controller = false)
            MSG_PREFS -> { settings = MonitorPrefs.load(this); cantShow = false; mini = settings.mini; sampler?.mini = mini; overlay?.relayout(); arm() }
            MSG_KEY_SEEN -> lastKey = data.getInt(X_CODE) to data.getLong(X_AT)
            MSG_PILL -> pill(data.getBoolean(X_SHOWN), data.getInt(X_DISPLAY, -1), data.getString(X_PKG))
            MSG_PRESS -> {
                val p = if (data.getBoolean(X_HOLD)) Press.Hold else Press.Tap
                pressed(p, PressSource.Key, data.getLong(X_AT, SystemClock.uptimeMillis()), data.getString(X_PKG))
            }
        }
    }

    // ---- the middle button ----

    private val middle = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val now = SystemClock.uptimeMillis()
            val extras = intent.extras
            val map = extras?.keySet()?.associateWith { @Suppress("DEPRECATION") extras.get(it) }.orEmpty()
            val text = "${intent.action} ${map.entries.joinToString { "${it.key}=${it.value} (${it.value?.javaClass?.simpleName})" }}"
            Log.i(MonitorPrefs.TAG, "Middle button: $text")
            MonitorPrefs.writeLastPress(this@MonitorService, "${System.currentTimeMillis()} $text")
            lastPress = text
            // The key the accessibility service saw just before is the button: learn it once.
            lastKey?.let { (code, at) ->
                MiddleLearn.learn(code, at, now)?.let { k ->
                    if (MonitorPrefs.learnedKey(this@MonitorService) != k) { MonitorPrefs.learnKey(this@MonitorService, k); Log.i(MonitorPrefs.TAG, "Middle button is key $k") }
                }
                lastKey = null
            }
            val action = MiddleExtras.action(map)
            // A release reached AYN's panel too: it toggled.
            if (action == MiddleExtras.UP) broadcastAt = now
            val p = press.event(action, now) ?: return
            pressed(p, PressSource.Broadcast, now, null)
        }
    }

    /**
     * One press of the middle button, from the key (Tandem's accessibility service) or AYN's broadcast. A tap opens or
     * closes the panel; a hold turns the bottom screen off, as AYN's own hold does. While the bottom screen is off,
     * a tap brings it back instead (the panel would be hidden under AYN's cover).
     */
    private fun pressed(p: Press, source: PressSource, at: Long, pkg: String?) {
        if (!gate.accept(source, at)) return
        settings = MonitorPrefs.load(this)
        val mode = settings.middleMode
        if (!mode.ours(p)) return
        val screens = runCatching { Settings.System.getInt(contentResolver, AynKeys.SCREENS, 0) }.getOrDefault(0)
        when {
            p == Press.Hold -> {
                if (overlay != null) hide()
                if (screens != 1) worker.execute { DeviceLink.setScreens(this, 1) }
            }
            screens == 1 -> worker.execute { DeviceLink.setScreens(this, 0) }
            else -> {
                toggle(-1, pkg, controller = true)
                settle(at)
            }
        }
    }

    /**
     * After a press that showed or hid the panel: if AYN's broadcast went out with it, AYN's panel toggled as well,
     * above Tandem's (its window layer is higher than any app's overlay), so it is closed again once AYN would listen
     * ([AynPanel.DEBOUNCE_MS]); then, the panel shown with the controller but without the keys, it is given them.
     */
    private fun settle(at: Long) {
        worker.execute {
            val wait = at + AynPanel.DEBOUNCE_MS + 60 - SystemClock.uptimeMillis()
            if (wait > 0) Thread.sleep(wait)
            if (broadcastAt >= at - 1_000) AynPanel.closeIfOpen(this)
            Thread.sleep(150)
            main.post { overlay?.takeKeys() }
        }
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            screenOn = intent.action == Intent.ACTION_SCREEN_ON
            // Screen off: nothing samples, nothing draws. Back on: carry on where it was.
            if (!screenOn) sampler?.stop() else if (overlay != null) sampler?.start()
        }
    }

    /** In the foreground while the middle button is Tandem's (so Android keeps the receiver), else in the background. */
    private fun arm() {
        syncAyn()
        val wanted = settings.middleMode != MiddleMode.Ayn || overlay != null
        if (!wanted) { runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }; return }
        foreground()
    }

    /** The panel couldn't show its window: the button goes back to AYN until the settings change. */
    @Volatile private var cantShow = false

    /**
     * AYN's panel service on only when AYN should have the button (AynPanel.kt): the player chose AYN, or Tandem's
     * panel can't show.
     */
    private fun syncAyn() {
        val mode = settings.middleMode
        worker.execute { AynPanel.set(this, AynPanel.aynWanted(mode, !cantShow)) }
    }

    /** One screen went off or came back (the Screens chip, a held middle button). */
    private val screensChanged = object : android.database.ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = applyScreens()
    }

    private fun foreground() {
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTE, note())
        }
        ok.onFailure { Log.w(MonitorPrefs.TAG, "Monitor stays in the background: ${it.javaClass.simpleName}") }
    }

    private fun note(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, Tx.s(R.string.monitor_note_channel), NotificationManager.IMPORTANCE_MIN))
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(Tx.s(R.string.monitor_title)).setContentText(Tx.s(R.string.monitor_note_text)).setOngoing(true).build()
    }

    // ---- the overlay ----

    /** The panel goes if it is up; else it opens (over the pill, if that is showing). */
    private fun toggle(display: Int, pkg: String?, controller: Boolean) = if (overlay != null && !mini) hide() else show(display, pkg, controller)

    /** The panel shrinks back to the pill. */
    private fun toPill() {
        mini = true
        hub.controller = false
        sampler?.mini = true
        overlay?.relayout()
        announce(true)
    }

    private fun show(display: Int, pkg: String?, controller: Boolean, asked: Boolean = false, pill: Boolean = false) {
        if (!Settings.canDrawOverlays(this)) {
            if (asked) { Log.w(MonitorPrefs.TAG, "Monitor can't show: no permission to draw over apps"); cantShow = true; syncAyn(); return }
            // The shell may allow it (the middle button can come before anything in Tandem asked): once, off this thread.
            Thread({
                Shell.waitReady(2_000)
                Shell.run("appops", "set", packageName, "SYSTEM_ALERT_WINDOW", "allow")
                main.post { show(display, pkg, controller, asked = true, pill = pill) }
            }, "tandem-monitor-allow").start()
            return
        }
        settings = MonitorPrefs.load(this)
        val wasPill = overlay != null && mini
        mini = pill
        val s = sampler ?: Sampler(this) { taken(it) }.also { sampler = it }
        s.target = pkg
        s.mini = mini
        if (overlay == null) {
            playing = NowPlaying.read(this)
            hub.opened(controller)
            val d = displayFor(display) ?: return
            overlay = runCatching { Overlay(this, d).also { it.open() } }.onFailure { Log.w(MonitorPrefs.TAG, "Monitor window refused", it) }.getOrNull() ?: return
            announce(true)
        } else if (wasPill && !pill) {
            // From the pill to the whole panel.
            playing = NowPlaying.read(this)
            hub.opened(controller)
            overlay?.relayout()
            announce(true)
        } else {
            // Shown again: come back on top.
            overlay?.raise()
        }
        if (screenOn) s.start()
        arm()
    }

    /** A new sample: shown as it is, and the frame rate through the hold, so a gap never blanks it. */
    private fun taken(it: Snapshot) {
        snap = it
        val k = it.verdict.kind
        val live = it.access && !it.stale && k != VerdictKind.Waiting && k != VerdictKind.NoAccess && k != VerdictKind.Paused
        readout = hold.next(live, it.peanuts?.gameFps, it.frames?.fps, it.peanuts?.targetFps ?: it.frames?.target?.takeIf { t -> t > 0f } ?: it.refreshHz.takeIf { r -> r > 0f }, it.pkg, it.at)
    }

    private fun hide() {
        val o = overlay ?: return
        // The pill was up before the panel opened: closing the panel goes back to it.
        if (pillWanted && !mini) { toPill(); return }
        val hadKeys = o.focusable
        val front = snap.pkg
        sampler?.stop()
        o.close()
        overlay = null
        snap = Snapshot()
        hold.reset()
        readout = null
        announce(false)
        arm()
        if (hadKeys && o.displayId != Display.DEFAULT_DISPLAY) worker.execute { handBack(front) }
    }

    /**
     * The panel had the controller and is gone: the keys should go back to the game on the top screen by themselves.
     * When Android left them on the bottom screen instead, the game's window is brought back to the front, which
     * takes them (as the companion does when AYN's panel closes over a game).
     */
    private fun handBack(pkg: String?) {
        Thread.sleep(120)
        val focus = FocusGuard.parse(Shell.run("sh", "-c", FocusGuard.COMMAND)) ?: return
        if (focus.top == null || focus.top == Display.DEFAULT_DISPLAY) return
        val front = pkg ?: focus.byDisplay[Display.DEFAULT_DISPLAY] ?: return
        GameResume.target(Processes.snapshot(maxAgeMs = 0)?.tasks, front)?.let { GameResume.bringBack(this, it) }
    }

    /** Tells Tandem's companion whether the monitor covers it, so it can stop drawing underneath. */
    private fun announce(shown: Boolean) {
        sendBroadcast(Intent(ACTION_SHOWN).setPackage(packageName).putExtra(X_SHOWN, shown).putExtra(X_MINI, mini))
    }

    /** The bottom screen ([id] when given): a presentation display, else any that isn't the default one. */
    private fun displayFor(id: Int): Display? {
        val dm = getSystemService(DisplayManager::class.java) ?: return null
        if (id >= 0) dm.getDisplay(id)?.let { return it }
        return dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()
            ?: dm.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY } ?: dm.getDisplay(Display.DEFAULT_DISPLAY)
    }

    // ---- HubHost: what the panel asks ----

    override fun close() = hide()

    override fun mini() = switchMini(true)

    override fun watch() {
        hub.controller = false
        hub.open(HubSection.Home)
        overlay?.relayout()
    }

    /** The window holding the panel: it drops a key it doesn't use, and hands the rest to the panel. */
    private inner class KeyFrame(ctx: Context) : FrameLayout(ctx) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            val pad = Pad.of(event.keyCode) ?: return super.dispatchKeyEvent(event)
            if (!hub.controller || mini) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_DOWN) hub.onPad(pad)
            return true
        }

        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            this@MonitorService.overlay?.let { it.focused = hasWindowFocus; if (hasWindowFocus) it.hideBars() }
        }
    }

    /** One overlay window on [display], holding the panel's Compose content. */
    private inner class Overlay(ctx: Context, display: Display) {
        val displayId = display.displayId
        private val wctx = ctx.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        private val wm = wctx.getSystemService(WindowManager::class.java)
        private val owner = OverlayOwner()
        @Volatile var focused = false
        /** The window takes the keys: the panel has the controller and isn't the mini readout. */
        val focusable: Boolean get() = hub.controller && !mini
        private val compose = ComposeView(wctx).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MonitorTheme {
                    if (mini) FpsPill(readout, onTap = { show(-1, null, controller = false) })
                    else MonitorHub(hub, snap, settings, lastPress, playing = playing, readout = readout)
                }
            }
        }
        // Compose looks its owners up from the window's root view, which is this frame, not the ComposeView.
        private val view = KeyFrame(wctx).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(compose)
        }

        private fun params(): WindowManager.LayoutParams {
            val m = mini
            // Never the controller's unless the panel was opened with it: the game keeps it. Touch outside the mini
            // readout goes to what is under it.
            var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            return WindowManager.LayoutParams(
                if (m) WindowManager.LayoutParams.WRAP_CONTENT else WindowManager.LayoutParams.MATCH_PARENT,
                if (m) WindowManager.LayoutParams.WRAP_CONTENT else WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags,
                if (m) PixelFormat.TRANSLUCENT else PixelFormat.OPAQUE,
            ).apply {
                // The pill sits at the top middle, clear of the companion's buttons in its corners.
                gravity = if (m) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.TOP or Gravity.END
                title = "Tandem Monitor"
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                // Laid out over the whole screen, the bars' room included.
                fitInsetsTypes = 0
            }
        }

        fun open() {
            owner.start()
            wm.addView(view, params())
            hideBars()
        }

        /**
         * Taking the keys makes the panel the bottom screen's focused window, and Android shows its navigation bar for
         * it: the panel asks for the bars hidden (a swipe still brings them for a moment).
         */
        fun hideBars() {
            runCatching {
                view.windowInsetsController?.let {
                    it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    it.hide(android.view.WindowInsets.Type.systemBars())
                }
            }
        }

        fun relayout() { runCatching { wm.updateViewLayout(view, params()) }; hideBars() }

        fun raise() {
            runCatching { wm.removeViewImmediate(view); wm.addView(view, params()) }
        }

        /**
         * The window may take the keys, but Android gives them to the screen touched last: the top one, while a game
         * plays. A touch on the panel's top corner (an empty spot) through the shell moves them here, as a finger would.
         */
        fun takeKeys() {
            if (!focusable || focused) return
            val id = displayId
            worker.execute { Shell.run("input", "-d", id.toString(), "tap", "4", "4") }
        }

        fun close() {
            runCatching { wm.removeViewImmediate(view) }
            owner.stop()
        }
    }

    private fun switchMini(on: Boolean) {
        mini = on
        if (on) hub.controller = false
        sampler?.mini = on
        overlay?.relayout()
        announce(true)
    }

    /** The pill while a game plays (Tandem's process asks when a game's companion opens and closes). */
    private fun pill(on: Boolean, display: Int, pkg: String?) {
        pillWanted = on && MonitorPrefs.load(this).mini
        pillDisplay = display
        if (pillWanted) { if (overlay == null) show(display, pkg, controller = false, pill = true) }
        else if (overlay != null && mini) { pillWanted = false; hide() }
    }

    // ---- one screen off ----

    /**
     * The screens as `dual_screen_display_mode` says (0 both, 1 top only, 2 bottom only): the screen that is off gets a
     * black window of Tandem's that takes its touches, and the bottom screen's backlight goes down while it is
     * covered (put back after). AYN's own panel service stays off: it drew these covers before, but turning it back
     * on restarted AYN's assistant, which flickered the screen and could bring the keyboard up.
     */
    private fun applyScreens() {
        val mode = runCatching { Settings.System.getInt(contentResolver, AynKeys.SCREENS, 0) }.getOrDefault(0)
        val bottom = displayFor(-1)?.displayId?.takeIf { it != Display.DEFAULT_DISPLAY }
        val want = when (mode) { 1 -> bottom; 2 -> Display.DEFAULT_DISPLAY; else -> null }
        for (id in covers.keys.toList()) if (id != want) {
            covers.remove(id)?.let { v -> runCatching { (v.context.getSystemService(WindowManager::class.java)).removeViewImmediate(v) } }
            if (id == bottom) coveredLevel?.let { l -> coveredLevel = null; worker.execute { DeviceLink.setBottomBrightness(this, l) } }
        }
        if (want == null || want in covers) return
        if (mode == 1 && overlay != null) hide()
        val dm = getSystemService(DisplayManager::class.java) ?: return
        val d = dm.getDisplay(want) ?: return
        val wctx = createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val v = android.view.View(wctx).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Takes the touches on that screen (so nothing under it reacts), never the keys.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply { title = "Tandem screen off"; fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        if (runCatching { wctx.getSystemService(WindowManager::class.java).addView(v, p) }.isSuccess) {
            covers[want] = v
            if (want == bottom) worker.execute { DeviceLink.bottomBrightness(this)?.let { l -> coveredLevel = l; DeviceLink.setBottomBrightness(this, 0) } }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(middle) }
        runCatching { unregisterReceiver(screen) }
        runCatching { contentResolver.unregisterContentObserver(screensChanged) }
        // Gone: the button is AYN's again until the panel comes back.
        Thread({ runCatching { AynPanel.set(this, true) } }, "tandem-ayn-back").apply { start(); join(2_000) }
        sampler?.shutdown()
        sampler = null
        overlay?.close()
        overlay = null
        announce(false)
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        /** AYN's middle-button broadcast (its framework sends it on the press and on the release). */
        const val MIDDLE_ACTION = "action.tcc.button.key.event"

        const val ACTION_SHOW = "io.github.zahakj.tandem.monitor.SHOW"
        const val ACTION_HIDE = "io.github.zahakj.tandem.monitor.HIDE"
        const val ACTION_TOGGLE = "io.github.zahakj.tandem.monitor.TOGGLE"
        /** Sent to Tandem's own process when the monitor shows or goes. */
        const val ACTION_SHOWN = "io.github.zahakj.tandem.monitor.SHOWN"

        const val X_DISPLAY = "display"
        const val X_PKG = "pkg"
        const val X_SHOWN = "shown"
        const val X_MINI = "mini"
        const val X_CODE = "code"
        const val X_AT = "at"
        const val X_HOLD = "hold"
        const val X_FOREGROUND = "foreground"

        const val MSG_SHOW = 1
        const val MSG_HIDE = 2
        const val MSG_TOGGLE = 3
        const val MSG_PREFS = 4
        const val MSG_KEY_SEEN = 5
        const val MSG_PRESS = 6
        const val MSG_PILL = 7
        /** Sent to Tandem's process: leave the game for Tandem (the panel's Tandem button). */
        const val ACTION_TO_TANDEM = "io.github.zahakj.tandem.monitor.TO_TANDEM"

        private const val CHANNEL = "tandem-monitor"
        private const val NOTE = 7312

        /**
         * Starts the service in the foreground, so its process stays up for the middle button (Tandem's start, boot, an
         * update). Does nothing when the button is AYN's. Android allows it from those moments; a refusal is logged.
         */
        fun start(ctx: Context) {
            if (MonitorPrefs.load(ctx).middleMode == MiddleMode.Ayn) return
            val i = Intent(ctx, MonitorService::class.java).putExtra(X_FOREGROUND, true)
            runCatching { ContextCompat.startForegroundService(ctx, i) }.onFailure { Log.w(MonitorPrefs.TAG, "Monitor not started: ${it.javaClass.simpleName}") }
        }
    }
}

/** A lifecycle for a window that belongs to no activity: started while it shows. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        if (registry.currentState == Lifecycle.State.INITIALIZED) saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.DESTROYED
    }
}
