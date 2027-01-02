package io.github.zahakj.tandem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.zahakj.tandem.ui.Sounds
import io.github.zahakj.tandem.data.GameMarks
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.ui.MusicControl
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.OwnMark
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.MonitorDevice
import io.github.zahakj.tandem.access.OneYes
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.OverlayOwner
import io.github.zahakj.tandem.monitor.Pad
import io.github.zahakj.tandem.ui.CompanionAchievements
import io.github.zahakj.tandem.ui.InGameMenuSheet
import io.github.zahakj.tandem.ui.TandemTheme

/** What the menu offers, in its order. */
enum class MenuItem { Resume, Achievements, Progress, Music, Screenshot, Clip, Monitor, Home, Close }

/** The game the menu is about; no title for a hidden game or one Tandem didn't start. */
data class MenuGame(val key: String?, val title: String?, val systemId: String?, val start: Long, /** The app it plays in. */ val pkg: String? = null) {
    companion object { val NONE = MenuGame(null, null, null, 0L) }
}

/** Where the highlight is and which page shows. Plain but for its Compose state, for tests (InGameMenuTest). */
class MenuState(val items: List<MenuItem>, val rtl: Boolean = false, /** The rows stand side by side: Left and Right go along them, and Up and Down set a level. */ val across: Boolean = false) {
    enum class Page { Items, Achievements, Marks, Music }

    var page by mutableStateOf(Page.Items)
        private set
    /** On Resume at first, wherever the player has put it: a press from habit never leaves the game or closes it. */
    var at by mutableIntStateOf(items.indexOf(MenuItem.Resume).coerceAtLeast(0))
        private set
    /** A is down on the highlighted row. */
    var pressed by mutableStateOf(false)
    /** Close was pressed once: the next press on it closes the game. */
    val closeAsk: io.github.zahakj.tandem.ui.PressTwice get() = ask.value
    private val ask = lazy { io.github.zahakj.tandem.ui.PressTwice() }
    /** On its way out: it fades, and nothing in it answers any more. */
    var closing by mutableStateOf(false)
    /** What can be chosen for Progress: the mark there is, then what GameMarks offers. */
    var marks by mutableStateOf<List<GameMarks.Choice>>(emptyList())
        private set
    /** The achievement or mark highlighted, of [count]. */
    var row by mutableIntStateOf(0)
        private set
    var count = 0
        set(v) { field = v; row = row.coerceIn(0, (v - 1).coerceAtLeast(0)) }

    val item: MenuItem get() = items[at]

    /** Where what is drawn of the menu begins and ends in its window, from above: a touch over or under it is beside it. */
    var top = 0f
    var foot = Float.MAX_VALUE

    fun put(i: MenuItem) { items.indexOf(i).takeIf { it >= 0 }?.let { at = it } }

    /** Left, the list keeps its place while it fades. */
    fun open(p: Page) { if (p == Page.Achievements) row = 0; page = p }

    /** What the music's own rows do, in their order. */
    var tunes by mutableStateOf(MUSIC)
        private set

    /** The player's music: [tunes] in the rows' place. [game]: the game's sound can be set, too. */
    fun openMusic(game: Boolean = false) { tunes = if (game) MUSIC + listOf(MusicDo.Game, MusicDo.Only) else MUSIC; count = tunes.size; row = 0; page = Page.Music }

    /** The mark there is stands first; the highlight is on the next one, when one is offered: a second press sets it. */
    fun openMarks(has: OwnMark?, choices: List<GameMarks.Choice>) {
        marks = listOfNotNull(has?.let { GameMarks.Choice(it.words, it) }) + choices
        count = marks.size
        row = if (has != null && choices.firstOrNull()?.mark != null) 1 else 0
        page = Page.Marks
    }

    companion object {
        /** The music's own rows. */
        val MUSIC = listOf(MusicDo.Toggle, MusicDo.Next, MusicDo.Previous, MusicDo.Level)
    }

    /** Left or right on a level of the music page: by how much, else null. */
    fun slides(p: Pad): Int? = when {
        page != Page.Music || !tunes[row].slides -> null
        across -> when (p) { Pad.Up -> 1; Pad.Down -> -1; else -> null }
        p == Pad.Left || p == Pad.Right -> if ((p == Pad.Right) != rtl) 1 else -1
        else -> null
    }

    /** One row on (1) or back (-1) for this direction; null for a button that doesn't go along the rows. */
    private fun way(p: Pad): Int? = when {
        across -> when (p) { Pad.Left -> if (rtl) 1 else -1; Pad.Right -> if (rtl) -1 else 1; else -> null }
        else -> when (p) { Pad.Up -> -1; Pad.Down -> 1; else -> null }
    }

    /** One step; true when the highlight moved. */
    fun move(p: Pad): Boolean {
        if (page != Page.Items) {
            val to = when (p) { Pad.L1 -> row - 5; Pad.R1 -> row + 5; else -> row + (way(p) ?: return false) }.coerceIn(0, (count - 1).coerceAtLeast(0))
            return (to != row).also { row = to }
        }
        val to = at + (way(p) ?: return false)
        if (to !in items.indices) return false
        if (ask.isInitialized()) closeAsk.cancel()
        at = to
        return true
    }
}

/**
 * The menu over a running game on a handheld with one screen: a sheet along one side, on the button that opens
 * the Monitor (Settings › Playing › Monitor panel), once the player has it there. With two screens the companion does all
 * this beside the game: there the menu is a choice, off at first, on a button of its own ([pressOwn]), and every other
 * button stays as it is, the Thor's middle one among them.
 *
 * It is one window over the game, made at the press and gone at the close: nothing of it exists in between. The window takes
 * the keys while it is up, and Android gives them back to the game's own window when it goes; the game's activity is never
 * paused by it. All on the main thread.
 */
object InGameMenu {
    private const val TAG = "Tandem"
    /** The sheet's way out; and how long the empty window waits for a button or stick it no longer hears of. */
    const val OUT_MS = 110L
    private const val HELD_MS = 600L
    /** From the menu's going to the picture: a few frames, so it is never in it. */
    private const val CLEAR_MS = 160L
    /** How long "Recording" shows before a clip starts, so it isn't in the clip. */
    private const val SAY_MS = 1_400L

    /**
     * How long the unseen window waits for a stick still pushed at the close: until it is back in its middle, which it
     * always says. This is only for a controller that went away with it pushed.
     */
    private const val STICK_MS = 4_000L
    /** A stick nearer to its middle than this is let go. */
    private const val STICK_REST = 0.3f
    /** So long after the menu the game may still be told that its sticks are in the middle. */
    private const val TELL_MS = 500L
    /** A press waits no longer than this for the settings: a menu that comes later comes by surprise. */
    private const val READ_MS = 2_000L
    /** When the window should have the keys by itself. */
    private const val FOCUS_MS = 150L
    private const val KEYLESS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    /** The recorder's own start, after the wait. */
    private const val CLIP_STARTS_MS = 700L

    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var up: Window? = null

    /** A press that waits for the settings to be read; null when none does. Main thread. */
    private var waiting: Any? = null

    /** A clip was asked for and hasn't begun. */
    @Volatile private var clipSoon = false

    val shown: Boolean get() = up != null

    /** Up over the game with another screen beside it, from its coming until it starts to go: the companion there leaves what there is to do to it. */
    var beside by mutableStateOf(false)
        internal set

    /** The pictures build has no device access, but shows the menu as with it; never set in the app. */
    internal var asWithAccess = false

    /**
     * What is offered: [shell] reads the screen for pictures; without it Android's own screenshot ([own]), and no clip.
     * [progress]: the player has marked how far they are; nobody is asked to. [music]: some is on, or there is an album to go on with. [close]: the game's app is known and can be closed; Home leaves the game running. Plain.
     */
    fun items(shell: Boolean, own: Boolean, achievements: Boolean, progress: Boolean = false, close: Boolean = false, music: Boolean = false): List<MenuItem> = buildList {
        add(MenuItem.Resume)
        if (achievements) add(MenuItem.Achievements)
        if (progress) add(MenuItem.Progress)
        if (music) add(MenuItem.Music)
        if (shell || own) add(MenuItem.Screenshot)
        if (shell) add(MenuItem.Clip)
        add(MenuItem.Monitor)
        // The two that leave the game, last.
        add(MenuItem.Home)
        if (close) add(MenuItem.Close)
    }

    /** Whether the Monitor's button can open the menu here: one screen, and not the Thor. Plain. */
    fun offered(second: Boolean, kind: DeviceKind): Boolean = !second && kind != DeviceKind.Thor

    fun offered(ctx: Context): Boolean = offered(LaunchDisplay.secondary(ctx) != null, MonitorDevice.kind(ctx))

    /**
     * A press of the button, asked by the Monitor's process (GameCompanion.panelPress). True: the menu opened or closed, or
     * a clip ended.
     * False: the press is the Monitor's (Tandem itself is in front, or the player wants the Monitor first).
     */
    fun press(ctx: Context): Boolean {
        if (busy()) return true
        if (!MonitorLink.settings.oneMenu || tandemInFront()) return false
        // Not allowed to show over the game yet: with device access it is now, and the press goes on.
        val app = ctx.applicationContext
        if (OneYes.overlayFirst(app) { if (!press(app)) MonitorLink.show(app, Display.DEFAULT_DISPLAY) }) return true
        if (!android.provider.Settings.canDrawOverlays(ctx)) return false
        return open(ctx.applicationContext, playing(ctx))
    }

    /**
     * With two screens: Tandem isn't in front of the game. A game on the bottom screen ([below]) leaves Tandem resumed on
     * the top one ([tandem]), unless Tandem's own bottom screen has taken its place ([covered]). Plain.
     */
    internal fun overGame(tandem: Boolean, below: Boolean, covered: Boolean): Boolean = !tandem || below && !covered

    /**
     * Whether the game started on the bottom screen is there still. [alive] is null without device access: then it is while
     * an app has that screen ([taken]) and Tandem's own home there ([home]) isn't seen. Plain.
     */
    internal fun below(alive: Boolean?, taken: Boolean, home: Boolean): Boolean = alive ?: (taken && !home)

    /** A touch at [x], [y] in a window [w] by [h] is beside the sheet, [sheet] wide at the side the language begins. Plain. */
    internal fun pastSheet(x: Float, y: Float, w: Int, h: Int, sheet: Int, rtl: Boolean, top: Float = 0f, foot: Float = Float.MAX_VALUE): Boolean =
        y < maxOf(0f, top) || y >= minOf(h.toFloat(), foot) || if (rtl) x < w - sheet || x >= w else x < 0 || x >= minOf(sheet, w)

    /** A press of the menu's own button, with two screens. */
    fun pressOwn(ctx: Context) {
        if (busy() || !overGame(tandemInFront(), GameCompanion.gameBelow(), GameCompanion.tandemBelow)) return
        val app = ctx.applicationContext
        // The Monitor's side says what is missing, and where to allow it.
        fun say() = MonitorLink.show(app, Display.DEFAULT_DISPLAY)
        if (OneYes.overlayFirst(app) { if (android.provider.Settings.canDrawOverlays(app)) pressOwn(app) else say() }) return
        if (!android.provider.Settings.canDrawOverlays(ctx)) { if (OneYes.off(app, OneYes.Need.Overlay)) say(); return }
        open(ctx.applicationContext, playing(ctx))
    }

    /** The press was for what is there already. */
    private fun busy(): Boolean {
        up?.let { it.close(); return true }
        // Pressed again before it came: it stays away.
        if (waiting != null) { waiting = null; return true }
        // A clip on its way or being recorded: the menu would be in it. The button ends the clip instead.
        if (GameClip.endsAt != 0L) { Thread({ GameClip.stop() }, "tandem-clip-stop").start(); return true }
        return clipSoon
    }

    /** Tandem came back, the screen went off: gone at once. */
    fun dismiss() { waiting = null; up?.remove() }

    /** A button that reached the menu's window; for tests. */
    internal fun key(e: KeyEvent): Boolean = up?.key(e) == true
    internal fun motion(e: android.view.MotionEvent) { up?.motion(e) }
    /** Whether something was pushed as the menu came, and whether something is now; for tests. */
    internal val sticks: Pair<Boolean, Boolean> get() = up?.sticks ?: (false to false)
    internal val at: MenuItem? get() = up?.state?.item

    private fun tandemInFront(): Boolean =
        MainActivity.live?.get()?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) == true

    internal fun playing(ctx: Context): MenuGame {
        val key = Sessions.openKey(ctx) ?: return MenuGame.NONE
        val pkg = Sessions.openApp(ctx)?.takeIf { it != ctx.packageName }
        // Android ended Tandem during the game, and only its service is back: the session itself knows the name.
        if (Libraries.all == null) return Sessions.openName(ctx)?.takeIf { !Privacy.isHiddenKey(key) }?.let { (title, system) -> MenuGame(key, title, system, Sessions.openSince(ctx), pkg) } ?: MenuGame.NONE
        val game = Libraries.byKey(key)?.takeIf { !Privacy.isHidden(it) } ?: return MenuGame.NONE
        return MenuGame(key, game.title, game.platform.id, Sessions.openSince(ctx), pkg)
    }

    /**
     * Android ended Tandem during the game and started it again for its service: the settings are read now, so the next press
     * finds the menu as the player chose it. Only for whoever has the menu.
     */
    fun prepare(ctx: Context) {
        if (!Store.isRead && MonitorLink.settings.let { it.menu || it.oneMenu && offered(ctx) }) read(ctx.applicationContext) {}
    }

    private fun read(app: Context, then: () -> Unit) = Thread({
        runCatching { Store.init(app) }.onFailure { Log.w(TAG, "The menu's settings can't be read", it) }
        main.post(then)
    }, "tandem-menu-settings").start()

    /**
     * In a process that has only just started the press waits until the settings are read: before that the menu would have
     * Tandem's own look and rows, not the player's. It stays away when the game isn't in front any more, or after too long.
     */
    private fun openOnceRead(app: Context): Boolean {
        val mine = Any(); val asked = android.os.SystemClock.uptimeMillis()
        waiting = mine
        read(app) {
            if (waiting !== mine) return@read
            waiting = null
            if (up != null || !overGame(tandemInFront(), GameCompanion.gameBelow(), GameCompanion.tandemBelow) || android.os.SystemClock.uptimeMillis() - asked > READ_MS) return@read
            // With one screen the button is the Monitor's where no menu comes of it.
            if ((!Store.isRead || !open(app, playing(app))) && offered(app)) MonitorLink.showWithKeys(app)
        }
        return true
    }

    private fun open(app: Context, game: MenuGame): Boolean {
        if (!Store.isRead) return openOnceRead(app)
        val other = LaunchDisplay.secondary(app)
        // Over the game, wherever it plays.
        val display = other?.takeIf { GameCompanion.gameBelow() }
            ?: app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return false
        val beside = when { other == null -> null; display.displayId == Display.DEFAULT_DISPLAY -> other.displayId; else -> Display.DEFAULT_DISPLAY }
        io.github.zahakj.tandem.music.GameMix.look(app)
        val achievements = game.key != null && Libraries.all != null && CompanionAchievements.offered(game.key, game.systemId.orEmpty())
        val look = Store.settings.look.overGame
        val state = MenuState(look.arrange(items(asWithAccess || Shell.ready(), ControllerHomeService.instance != null, achievements, progress = game.key?.let(GameMarks::now) != null, music = Album.on || MusicControl.last != null, close = game.pkg != null && RunningGames.canClose())), io.github.zahakj.tandem.ui.rtlNow, across = look.look == OverGame.BAR)
        val w = Window(app, display, beside, state, game)
        if (!w.show()) return false
        up = w
        this.beside = beside != null
        Sounds.menuOpen()
        return true
    }

    private fun run(w: Window, i: MenuItem) {
        val app = w.app
        when (i) {
            MenuItem.Resume -> { Sounds.back(); w.close() }
            MenuItem.Home -> { Sounds.select(); GameCompanion.backToTandem(app); w.close(toGame = false) }
            MenuItem.Screenshot -> { w.close(atOnce = true) { main.postDelayed({ screenshot(app, w.game, w.onTop, w.beside) }, CLEAR_MS) } }
            MenuItem.Clip -> { w.close(atOnce = true) { clip(app, w.game, w.onTop, w.beside) } }
            MenuItem.Close -> w.game.pkg?.let { pkg ->
                if (!w.state.closeAsk.press(pkg)) { Sounds.move(); return }
                io.github.zahakj.tandem.ui.closeCue()
                w.close(toGame = false)
                Thread({ RunningGames.close(app, pkg); main.post { GameCompanion.backToTandem(app) } }, "tandem-close-game").start()
            }
            MenuItem.Achievements -> { Sounds.select(); w.page(MenuState.Page.Achievements) }
            MenuItem.Progress -> w.game.key?.let { Sounds.select(); w.state.openMarks(OwnStore.data.marks[it], GameMarks.choices(it)) }
            // With none on it goes on with the last album, and the menu stays: what plays is said in its row.
            MenuItem.Music -> if (Album.on) { Sounds.select(); w.state.openMusic(io.github.zahakj.tandem.music.GameMix.offered) } else MusicControl.press(app, MusicDo.Start) {}
            MenuItem.Monitor -> { Sounds.select(); monitor(app, w.beside); w.close(toGame = false) }
        }
    }

    /** Tells the game its sticks are in the middle, once it has the controller again. Only device access can. */
    private fun letGo(pad: Int) {
        val gone = android.os.SystemClock.uptimeMillis()
        main.postDelayed({
            Thread({
                if (!Shell.ready() || !ownFirst(pad) || !io.github.zahakj.tandem.access.Access.awake()) return@Thread
                val left = timeLeft(gone, android.os.SystemClock.uptimeMillis())
                if (left > 0 && !shown && !tandemInFront()) Shell.runWithin(left, *MIDDLE)
            }, "tandem-stick").start()
        }, FOCUS_MS)
    }

    private val OTHERS = intArrayOf(
        android.view.MotionEvent.AXIS_Z, android.view.MotionEvent.AXIS_RZ, android.view.MotionEvent.AXIS_LTRIGGER,
        android.view.MotionEvent.AXIS_RTRIGGER, android.view.MotionEvent.AXIS_GAS, android.view.MotionEvent.AXIS_BRAKE,
    )

    /** What is left of the moment in which the line may go out. Late is worse than never: the player is moving again. Plain. */
    internal fun timeLeft(gone: Long, now: Long): Long = (TELL_MS - (now - gone)).coerceAtLeast(0)

    /** One fixed line, as in access/Rules.kt: no other place, no other screen, no other button. */
    internal val MIDDLE = arrayOf("input", "joystick", "-d", "0", "motionevent", "MOVE", "0", "0")

    /**
     * Android's `input` can't be told a controller: it speaks as the first one with a stick. So only when that is the
     * handheld's own, and the one that was pushed.
     */
    private fun ownFirst(pad: Int): Boolean {
        val first = android.view.InputDevice.getDeviceIds().asSequence().mapNotNull(android.view.InputDevice::getDevice).firstOrNull { it.supportsSource(android.view.InputDevice.SOURCE_JOYSTICK) }
        return first != null && first.id == pad && !first.isExternal
    }

    /**
     * Whether the game is told: a stick or trigger was pushed as the menu came ([carried]), and all are let go since (the
     * line speaks for all of them, and one still [held] must reach the game as it is), the menu gave way [toGame] on the main screen, and it is a game Tandem
     * started. Plain.
     */
    internal fun tellsMiddle(carried: Boolean, held: Boolean, toGame: Boolean, onTop: Boolean, game: MenuGame): Boolean =
        carried && !held && toGame && onTop && game.key != null

    /** Beside the game where there is room: on the companion, else in its own window there. The game keeps the controller. */
    private fun monitor(app: Context, beside: Int?) {
        val c = GameCompanion.current()
        when {
            beside == null -> MonitorLink.showWithKeys(app)
            c != null -> c.setMode(GameCompanion.MONITOR)
            else -> MonitorLink.show(app, beside)
        }
    }

    /** For the file's name; nothing for a hidden game or one not known, so the name says only what it is. */
    private fun title(g: MenuGame) = g.title.orEmpty()

    private fun screenshot(app: Context, g: MenuGame, onTop: Boolean, beside: Int?) {
        if (!Shell.ready()) {
            // Android's own, through the service that hears the button. It says so itself.
            ControllerHomeService.instance?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            return
        }
        Thread({ CaptureNotice.shot(app, GameShot.take(app, title(g), onTop), beside ?: Display.DEFAULT_DISPLAY) }, "tandem-shot").start()
    }

    /**
     * The game's sound needs Android's screen-capture grant, which only an activity can take: [ClipAsk], unseen and gone at
     * once, though the game pauses for that blink. A Switch emulator would stay paused, so its clip is the picture alone.
     */
    fun takesSound(systemId: String?): Boolean = systemId != "switch"

    private fun clip(app: Context, g: MenuGame, onTop: Boolean, beside: Int?) {
        if (clipSoon || GameClip.endsAt != 0L) return
        // The companion takes it as its own tile would: its notice, its grant, all on its screen.
        GameCompanion.current()?.let { c -> main.postDelayed({ if (!c.isFinishing) c.clip() }, CLEAR_MS); return }
        clipSoon = true
        val said = SystemPrefs.data.captureNotice
        if (said) CaptureNotice.clipStarting(app, beside ?: Display.DEFAULT_DISPLAY, GameClip.SECONDS, SAY_MS, R.string.play_capture_clip_starting_line_menu)
        val after = android.os.SystemClock.elapsedRealtime() + if (said && beside == null) SAY_MS + CaptureNotice.MOVES_MS + CLEAR_MS else CLEAR_MS
        val voice = SystemPrefs.data.clipVoice
        val name = title(g)
        Thread({
            // Without a companion the grant's activity would take the keys to the other screen: the picture alone there.
            val sound = beside == null && takesSound(g.systemId) && GameClip.grant(app, voice)
            main.post {
                // Until the clip has begun, whichever way it does; never stuck should it fail to.
                main.postDelayed({ clipSoon = false }, (after - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0) + CLIP_STARTS_MS)
                if (!sound || !ClipAsk.start(app, name, voice, after)) silent(app, name, voice, after, onTop, beside ?: Display.DEFAULT_DISPLAY)
            }
        }, "tandem-clip-grant").start()
    }

    /** The clip without the game's sound, begun no sooner than [after] (elapsedRealtime). */
    internal fun silent(app: Context, title: String, voice: Boolean, after: Long, onTop: Boolean = true, notice: Int = Display.DEFAULT_DISPLAY) {
        Thread({
            GameClip.waitUntil(after)
            CaptureNotice.clip(app, GameClip.record(app, title, gameOnTop = onTop, projection = null, voice = voice), notice)
        }, "tandem-clip").start()
    }

    /** The one window, from its press to its close. */
    private class Window(val app: Context, display: Display, /** The screen beside the game's, if there is one. */ val beside: Int?, val state: MenuState, val game: MenuGame) {
        private val screen = display.displayId
        val onTop: Boolean get() = screen == Display.DEFAULT_DISPLAY
        private val wctx = app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        private val wm = wctx.getSystemService(WindowManager::class.java)
        private val owner = OverlayOwner()
        /** Pressed here and still down: until they are let go they are the menu's, never the game's. */
        private val held = HashSet<Int>()
        private var heardAt = 0L
        private val stick = io.github.zahakj.tandem.monitor.StickPad()
        /** The stick was seen at rest here: one pushed since the game does nothing in the menu. */
        private var stickFree = false
        private var stickOut = false
        /** A stick was pushed when the menu came: the game never hears it let go, and would walk on. */
        private var carried = false
        private var pushedPad = 0
        private var toGame = true
        /** The right stick or a trigger is out: nothing here uses them, but the game does. */
        private var othersOut = false
        private var restSeen = false
        val sticks: Pair<Boolean, Boolean> get() = carried to (stickOut || othersOut)
        private val openedAt = android.os.SystemClock.uptimeMillis()
        private var leftAt = 0L
        private var outMs = OUT_MS + 20
        private var after: (() -> Unit)? = null
        private var gone = false
        private val leave = Runnable { goWhenFree() }

        private val frame = object : FrameLayout(wctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean = key(event) || super.dispatchKeyEvent(event)

            // Beside the sheet: closes it. The window takes these touches though it is only as large as the sheet, so the
            // game doesn't get the one that closes the menu.
            override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
                if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) beyond = pastSheet(e.x, e.y, width, height, wide(), state.rtl, state.top, state.foot)
                if (!beyond) return super.dispatchTouchEvent(e)
                if (e.actionMasked == android.view.MotionEvent.ACTION_UP) close()
                return true
            }
            private var beyond = false

            // All of it stays here: unanswered, Android would make D-pad presses of it, those of a stick held in the game too.
            override fun dispatchGenericMotionEvent(e: android.view.MotionEvent): Boolean =
                if (e.isFromSource(android.view.InputDevice.SOURCE_CLASS_JOYSTICK)) { motion(e); true } else super.dispatchGenericMotionEvent(e)

            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus)
                if (hasWindowFocus) keepBars()
            }

            override fun onAttachedToWindow() { super.onAttachedToWindow(); keepBars() }
        }.apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(ComposeView(wctx).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    TandemTheme(bare = true) { InGameMenuSheet(state, game, marquee = beside == null || GameCompanion.current() == null, press = { if (state.page == MenuState.Page.Items) { state.put(it); press() } }, back = ::back, width = ::wide, mark = ::mark, tune = ::music) }
                }
            })
        }

        /** The screen off, a screensaver, Android's Home or Recents: the menu isn't left behind over or under something else. */
        private val leaving = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = remove()
        }

        /**
         * The window is the sheet and nothing more: the rest of the screen stays the game's own. From right to left it is
         * as wide as the widest page from the start: one that grows to the left has to move, and Android slides it there,
         * out of step with what is drawn in it, so the sheet was cut at the screen's edge and stood there faintly after it had gone.
         */
        private fun room(): Int = if (state.rtl && MenuItem.Achievements in state.items) wide(MenuState.Page.Achievements).px() else wide()

        private fun wide(): Int = wide(state.page).px()

        private fun androidx.compose.ui.unit.Dp.px(): Int = (value * wctx.resources.displayMetrics.density).toInt().coerceAtMost(wm.maximumWindowMetrics.bounds.width())

        private fun wide(p: MenuState.Page): androidx.compose.ui.unit.Dp {
            val c = wctx.resources.configuration
            val d = wctx.resources.displayMetrics.density
            val screen = wm.maximumWindowMetrics.bounds.width()
            return io.github.zahakj.tandem.ui.inGameMenuWidth(p, androidx.compose.ui.unit.Dp(screen / d), c.fontScale)
        }

        fun page(p: MenuState.Page) {
            state.open(p)
            // The sheet grows inside a window that is wide at once, and the window is made small again once it has shrunk.
            main.removeCallbacks(fit)
            if (p == MenuState.Page.Items) main.postDelayed(fit, io.github.zahakj.tandem.ui.PlayMotion.PAGE_MS + 50L) else fit.run()
        }

        private val fit = Runnable {
            val params = frame.layoutParams as? WindowManager.LayoutParams ?: return@Runnable
            if (params.width == room()) return@Runnable
            params.width = room()
            if (!gone) runCatching { wm.updateViewLayout(frame, params) }
        }

        fun show(): Boolean {
            owner.start()
            // Before the window is there: Android gives it a say in the buttons' bar as it is added, and it would find the bar
            // showing for itself, over a game that has it hidden.
            runCatching { wm.currentWindowMetrics.windowInsets }.onSuccess { i ->
                hidden = listOf(android.view.WindowInsets.Type.statusBars(), android.view.WindowInsets.Type.navigationBars()).filterNot(i::isVisible).fold(0) { a, b -> a or b }
            }
            val params = WindowManager.LayoutParams(
                room(), if (state.across) io.github.zahakj.tandem.ui.menuBarHeight(wctx.resources.configuration.fontScale).px() else WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or KEYLESS, PixelFormat.TRANSLUCENT,
            ).apply {
                title = "Tandem menu"
                gravity = (if (state.across) android.view.Gravity.BOTTOM else android.view.Gravity.TOP) or if (state.rtl) android.view.Gravity.RIGHT else android.view.Gravity.LEFT
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            if (runCatching { wm.addView(frame, params) }.onFailure { Log.w(TAG, "The in-game menu's window was refused", it) }.isFailure) { owner.stop(); return false }
            takeKeys()
            ContextCompat.registerReceiver(app, leaving, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                addAction(Intent.ACTION_DREAMING_STARTED)
                @Suppress("DEPRECATION") addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            // With two screens the keys may be on the other one (the companion held up, a touch there): brought here.
            if (beside != null) main.postDelayed({ if (!gone && !state.closing && !frame.hasWindowFocus()) FocusCatcher.focus(app, screen) }, FOCUS_MS)
            return true
        }

        /**
         * The window is added without the keys and takes them right after, before its first frame. The one with the keys decides
         * about the system's bars, and a new one can only say that they stay away once it is added: had it the keys by then,
         * the buttons' bar was back for a frame, and the game drew itself smaller and large again.
         */
        private fun takeKeys() {
            keepBars()
            val params = frame.layoutParams as? WindowManager.LayoutParams ?: return
            if (gone || params.flags and KEYLESS == 0) return
            params.flags = params.flags and KEYLESS.inv()
            runCatching { wm.updateViewLayout(frame, params) }
        }

        /** The system's bars the game has hidden; all of them until that is known. */
        private var hidden = android.view.WindowInsets.Type.systemBars()

        /** The bars stay as the game has them while this window has the focus: one coming or going would resize its picture. */
        private fun keepBars() {
            if (hidden == 0) return
            runCatching {
                frame.windowInsetsController?.let {
                    it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    it.hide(hidden)
                }
            }
        }

        private fun press() { if (!state.closing) run(this, state.item) }

        /** Sets the [n]th mark offered, and the rows are back; the one there is stays as it was. */
        private fun mark(n: Int) {
            if (state.closing || state.page != MenuState.Page.Marks) return
            val c = state.marks.getOrNull(n) ?: return
            Sounds.select()
            game.key?.let { if (c.mark != OwnStore.data.marks[it]) GameMarks.choose(it, c) }
            page(MenuState.Page.Items)
        }

        /** The [n]th of the music's rows; the levels are set with left and right. */
        private fun music(n: Int) { if (!state.closing && state.page == MenuState.Page.Music) state.tunes.getOrNull(n)?.let { MusicControl.press(app, it) {} } }

        /** One step of the D-pad or the stick: the music's level, or the highlight. */
        private fun step(p: Pad) { state.slides(p)?.let { MusicControl.step(state.tunes[state.row], it) } ?: run { if (state.move(p)) Sounds.move() } }

        private fun back() {
            if (state.closing) return
            Sounds.back()
            if (state.page != MenuState.Page.Items) page(MenuState.Page.Items) else close()
        }

        /** Every button of the controller stays here; volume and the like go on to Android. */
        fun key(e: KeyEvent): Boolean {
            val pad = Pad.of(e.keyCode)
            if (pad == null && !KeyEvent.isGamepadButton(e.keyCode)) return false
            heardAt = android.os.SystemClock.uptimeMillis()
            if (e.action == KeyEvent.ACTION_UP) {
                if (pad == Pad.A) state.pressed = false
                if (held.remove(e.keyCode) && leftAt != 0L && heardAt - leftAt >= outMs) goWhenFree()
                return true
            }
            if (e.action != KeyEvent.ACTION_DOWN) return true
            if (e.repeatCount == 0) held += e.keyCode
            // Held since before the menu came: the game's press, not one of the menu's.
            if (state.closing || pad == null || e.keyCode !in held) return true
            // Held on: one press, but for the way through the rows.
            if (e.repeatCount > 0 && (pad == Pad.A || pad == Pad.B || pad == Pad.Start)) return true
            when (pad) {
                Pad.A -> when (state.page) {
                    MenuState.Page.Items -> { state.pressed = true; press() }
                    MenuState.Page.Marks -> { state.pressed = true; mark(state.row) }
                    MenuState.Page.Music -> { state.pressed = true; music(state.row) }
                    MenuState.Page.Achievements -> {}
                }
                Pad.B, Pad.Start -> back()
                else -> step(pad)
            }
            return true
        }

        /** The stick, and a D-pad that comes as a hat: one push, one step. */
        fun motion(e: android.view.MotionEvent) {
            val x = e.getAxisValue(android.view.MotionEvent.AXIS_X)
            val y = e.getAxisValue(android.view.MotionEvent.AXIS_Y)
            val hx = e.getAxisValue(android.view.MotionEvent.AXIS_HAT_X)
            val hy = e.getAxisValue(android.view.MotionEvent.AXIS_HAT_Y)
            val now = android.os.SystemClock.uptimeMillis()
            val push = maxOf(kotlin.math.abs(x), kotlin.math.abs(y))
            if (push < STICK_REST) stickFree = true
            othersOut = OTHERS.any { kotlin.math.abs(e.getAxisValue(it)) >= STICK_REST }
            if (!restSeen) {
                if (push < STICK_REST && !othersOut) restSeen = true
                else if (!carried) {
                    carried = true; pushedPad = e.deviceId
                    // Only now is device access wanted for it, and its helper has the menu's time to start.
                    if (game.key != null) io.github.zahakj.tandem.access.Access.ahead()
                }
            }
            val hatFree = now - openedAt > FOCUS_MS
            val steps = stick.feed(if (hatFree) hx else 0f, if (hatFree) hy else 0f, if (stickFree) x else 0f, if (stickFree) y else 0f)
            stickOut = push >= STICK_REST || hx != 0f || hy != 0f
            if (state.closing) { if (!stickOut && now - leftAt >= outMs) goWhenFree(); return }
            for (p in steps) step(p)
        }

        /**
         * Fades ([atOnce]: out of sight now, for a picture) and goes as soon as nothing pressed here is still held; then
         * [then]. A held button repeats, so one not heard of for [HELD_MS] was lost, and keeps nothing up.
         */
        fun close(atOnce: Boolean = false, toGame: Boolean = true, then: (() -> Unit)? = null) {
            if (state.closing) return
            this.toGame = toGame
            state.closing = true
            if (up === this) InGameMenu.beside = false
            after = then
            leftAt = android.os.SystemClock.uptimeMillis()
            if (atOnce) { outMs = 0L; frame.getChildAt(0).visibility = android.view.View.INVISIBLE }
            main.postDelayed(leave, outMs)
        }

        private fun goWhenFree() {
            if (gone) return
            main.removeCallbacks(leave)
            val now = android.os.SystemClock.uptimeMillis()
            if (held.isNotEmpty() && now - maxOf(heardAt, leftAt) < HELD_MS || stickOut && now - leftAt < STICK_MS) { main.postDelayed(leave, 30); return }
            remove()
            if (tellsMiddle(carried, stickOut || othersOut, toGame, onTop, game)) letGo(pushedPad)
            after?.invoke()
        }

        fun remove() {
            if (gone) return
            gone = true
            if (up === this) { up = null; InGameMenu.beside = false }
            runCatching { app.unregisterReceiver(leaving) }
            runCatching { wm.removeViewImmediate(frame) }
            owner.stop()
        }
    }
}
