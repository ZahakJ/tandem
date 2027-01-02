package io.github.zahakj.tandem

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import io.github.zahakj.tandem.access.OneYes
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.MiddleMode
import io.github.zahakj.tandem.monitor.MonitorDevice
import io.github.zahakj.tandem.monitor.MonitorPrefs
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.ShortcutSource
import io.github.zahakj.tandem.monitor.Shortcuts

/**
 * Keeps the Controller Home button working (ControllerHomeService.kt). Android sometimes switches an accessibility
 * service off by itself (after an update of Tandem, a crash, or a reboot on some builds). If the user had switched
 * it on before (remembered each time it connects) and Tandem is the default Home, Tandem switches it back on with
 * device access, keeping every other service in the list as it was.
 *
 * With device access on, Tandem also switches it on itself the moment something chosen needs it ([turnOn]), and off again
 * once nothing does ([settle]). One the player switched on by hand is never switched off: [MINE] says whose it is.
 *
 * It never does that after the player switched it off on purpose, until they want it on again: seen going while Tandem runs
 * ([gone]: what Android takes away by itself goes with Tandem's whole process), or off after Tandem opened Android's page for it.
 */
object A11yHeal {
    private const val PREFS = "controller-home"
    private const val EVER = "ever_enabled"
    private const val USER_OFF = "user_off"
    /** Tandem switched it on, not the player. */
    private const val MINE = "by_tandem"
    /** What the player asked it for besides a picked button: [HOME], [MOVE]. */
    private const val WANTS = "wants"
    /** A controller's Home button, and holding Back to move an app. */
    const val HOME = "home"
    const val MOVE = "move"
    private const val MIN_GAP_MS = 60_000L

    @Volatile private var lastCheck = 0L
    @Volatile private var logged = false
    /** Tandem opened Android's Accessibility settings while the service was on. */
    @Volatile private var openedWhileOn = false

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The service connected: the user wants it, so forget any earlier "turned off on purpose". */
    fun connected(ctx: Context) {
        val p = prefs(ctx)
        if (!p.getBoolean(EVER, false) || p.getBoolean(USER_OFF, false)) p.edit().putBoolean(EVER, true).putBoolean(USER_OFF, false).apply()
        // Taken back while it wasn't there to be switched off.
        settle(ctx)
        OneYes.bump()
    }

    /** The service ended and isn't in Android's list: the player switched it off there. It stays off, and is no longer Tandem's. */
    fun gone(ctx: Context) {
        if (working.get() == 0 && (mine(ctx) || prefs(ctx).getBoolean(EVER, false)) && !lists(ctx).has(me(ctx)))
            prefs(ctx).edit().putBoolean(USER_OFF, true).remove(MINE).remove(WANTS).apply()
        OneYes.bump()
    }

    /** Tandem switched the service on, so Tandem may switch it off. */
    fun mine(ctx: Context): Boolean = prefs(ctx).getBoolean(MINE, false)

    /** The player switched it off in Android's settings, and it still is. */
    fun off(ctx: Context): Boolean = prefs(ctx).getBoolean(USER_OFF, false) && !lists(ctx).has(me(ctx))

    /**
     * Whether the service does [what] ([HOME], [MOVE]). One the player switched on does all it can. One Tandem switched on, for
     * a picked button say, does nothing else by itself: only what was chosen too. The volume keys are followed either way.
     * Quick: asked at a key press.
     */
    fun serves(ctx: Context, what: String): Boolean = !mine(ctx) || what in wants(ctx)

    /** [what] was chosen with the service there already: it stays on for it, whatever else is taken back. */
    fun want(ctx: Context, what: String) {
        prefs(ctx).edit().putStringSet(WANTS, wants(ctx) + what).apply()
        OneYes.bump()
    }

    private fun wants(ctx: Context): Set<String> = prefs(ctx).getStringSet(WANTS, null).orEmpty().toSet()

    /** Whether the service serves anything chosen: a picked button, however it was set (a restored backup too), or [wants]. Plain. */
    internal fun needed(s: MonitorSettings, kind: DeviceKind, wants: Set<String>): Boolean =
        wants.isNotEmpty() || Shortcuts.resolve(s, kind).let { it.source == ShortcutSource.Key && it.key != null } || s.menu && s.menuKey != null ||
            // The Thor's middle button is heard by it as well, once it is there.
            kind == DeviceKind.Thor && Shortcuts.middle(s, kind) != MiddleMode.Ayn

    // While Android can't say yet which app is Home, the middle button counts as Tandem's: nothing is taken away on a guess.
    private fun needed(ctx: Context) =
        needed(MonitorPrefs.load(ctx).let { if (MonitorPrefs.homeKnown(ctx) == null) it.copy(home = true) else it }, MonitorDevice.kind(ctx), wants(ctx))

    /** Android's list of switched-on services: read at once, written by the shell. Replaced by tests. */
    internal interface Lists {
        fun read(): String?
        /** Blocking. */
        fun write(list: String)
        /** Accessibility as a whole is on. */
        fun on(): Boolean
        fun turnOn()
        /** The service runs: Android really started it. */
        fun runs(): Boolean
        /** The service takes itself out of the list; Android leaves every other entry alone. False when it isn't there to. */
        fun leave(): Boolean
        fun has(me: String) = has(read().orEmpty(), me)
    }

    private fun has(list: String, me: String) = list.split(':').any { full(it.trim()) == full(me) }

    internal var lists: (Context) -> Lists = ::Real
    internal var runsMs = 4_000L
    /** Tandem is the Home app. */
    internal var home: (Context) -> Boolean = io.github.zahakj.tandem.ui.HomeMode::isDefault
    /** The next [check] looks at once, between tests. */
    internal fun reset() { lastCheck = 0L; openedWhileOn = false }

    private class Real(val ctx: Context) : Lists {
        override fun read(): String? = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        override fun write(list: String) { Shell.runUnasked("settings", "put", "secure", "enabled_accessibility_services", list) }
        override fun on() = Settings.Secure.getInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        override fun turnOn() { Shell.runUnasked("settings", "put", "secure", "accessibility_enabled", "1") }
        override fun runs() = ControllerHomeService.instance != null
        override fun leave() = ControllerHomeService.instance?.let { runCatching { it.disableSelf() }.isSuccess } == true
    }

    private fun me(ctx: Context) = ComponentName(ctx, ControllerHomeService::class.java).flattenToString()

    /**
     * How many of Tandem's threads are writing. Nobody waits for another: two of ours that meet are settled by [put] like
     * any other writer, and both want the same entry in.
     */
    private val working = java.util.concurrent.atomic.AtomicInteger()

    /**
     * Puts [me] in the list, every other entry kept. The list can't be changed in one step, so while the shell writes it is
     * watched: another app that wrote just before is put back in, one that wrote over ours has ours added again. Blocking.
     */
    internal fun put(l: Lists, me: String): Boolean {
        /** What should be there beside ours, and what this wrote last, which is nobody else's word. */
        var from = l.read().orEmpty()
        var ours: String? = null
        repeat(TRIES) {
            val start = l.read().orEmpty()
            if (start != from && start != ours) from = onto(start, ours, from, me)
            val want = withService(from, me)
            // Somebody else's word before ours landed: neither what was there at the start nor ours, nor built on ours.
            var other: String? = null
            val had = has(start, me)
            if (start != want) {
                val t = Thread({ runCatching { l.write(want) } }, "tandem-a11y-write").apply { isDaemon = true; start() }
                OneYes.waitFor(WRITE_MS, every = 1) { l.read().orEmpty().let { if (it != want && it != start && (had || !has(it, me))) other = it }; !t.isAlive }
            }
            val now = l.read().orEmpty()
            if (now == want && other == null) { whole(l); return l.has(me) }
            when {
                // Written over by ours: again, from theirs.
                now == want -> { from = onto(other!!, ours, from, me); ours = want }
                // Another went on from ours: theirs, with what ours had written over.
                !had && has(now, me) -> { from = onto(now, want, other?.let { onto(it, ours, from, me) } ?: from, me); ours = want }
                // Written over by another that hadn't seen ours; or refused, and nothing changed.
                now != start -> from = onto(now, ours, from, me)
            }
        }
        return l.has(me)
    }

    /**
     * Another app's [theirs], with what [ours] had still got wrong about [from] put right: the entries it lacked added, those
     * it brought back taken out. Before anything of ours was written, theirs as it is. Plain.
     */
    private fun onto(theirs: String, ours: String?, from: String, me: String): String {
        fun entries(s: String) = s.split(':').map { it.trim() }.filter { it.isNotEmpty() && full(it) != full(me) }
        if (ours == null) return theirs
        val lacked = entries(from) - entries(ours).toSet()
        val back = entries(ours).toSet() - entries(from).toSet()
        return (entries(theirs).filter { it !in back } + lacked).distinct().joinToString(":")
    }

    private fun whole(l: Lists) { if (!l.on()) OneYes.within(WRITE_MS) { l.turnOn(); true } }

    /**
     * The service on, for something the player just chose ([want] when that isn't a picked button), and really running.
     * One that is on already stays whose it was, and so does one Android dropped that isn't back yet.
     * Needs device access. Blocking, so never on the main thread: there it does nothing.
     */
    fun turnOn(ctx: Context, want: String? = null): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) return false.also { Log.w("Tandem", "Button service asked for on the main thread") }
        val l = lists(ctx)
        val p = prefs(ctx)
        val there = l.has(me(ctx))
        val wasOff = p.getBoolean(USER_OFF, false)
        // It was on and the player never switched it off: Android dropped it.
        val dropped = !there && !wasOff && p.getBoolean(EVER, false)
        if (want != null) p.edit().putStringSet(WANTS, wants(ctx) + want).apply()
        // Only what was added here goes again: another thread may have added its own.
        fun failed() { if (want != null) p.edit().putStringSet(WANTS, wants(ctx) - want).apply() }
        if (!there) {
            if (!OneYes.ready(ctx)) { failed(); return false }
            // Said first: should Tandem end halfway, it still knows whose it is.
            if (!dropped) p.edit().putBoolean(MINE, true).putBoolean(USER_OFF, false).commit()
            written(ctx, l)
        }
        OneYes.waitFor(runsMs) { l.runs() || !l.has(me(ctx)) }
        val ok = l.has(me(ctx)) && l.runs()
        if (!ok) { failed(); if (!there && !dropped && !l.has(me(ctx))) p.edit().remove(MINE).putBoolean(USER_OFF, wasOff).apply() }
        Log.i("Tandem", if (ok) "Button service is on" else "Button service couldn't be switched on")
        return ok
    }

    private fun written(ctx: Context, l: Lists): Boolean {
        working.incrementAndGet()
        return try { put(l, me(ctx)) } finally { working.decrementAndGet() }
    }

    /** [want] was taken back. True when the service stays for something else. */
    fun unwant(ctx: Context, want: String): Boolean {
        prefs(ctx).edit().putStringSet(WANTS, wants(ctx) - want).apply()
        settle(ctx)
        OneYes.bump()
        return mine(ctx)
    }

    /** Switches the service off when Tandem switched it on and nothing chosen needs it any more. Any thread, quick. */
    fun settle(ctx: Context) {
        if (!mine(ctx) || needed(ctx)) return
        // Ours, not the player's: [gone] may hear of it before this is written down.
        working.incrementAndGet()
        try {
            // Not running now: it does this when Android starts it ([connected]).
            if (!lists(ctx).leave()) return
            prefs(ctx).edit().remove(MINE).remove(WANTS).putBoolean(EVER, false).apply()
        } finally { working.decrementAndGet() }
        Log.i("Tandem", "Button service off again: nothing uses it")
        OneYes.bump()
    }

    /** Tandem's settings row is about to open Android's Accessibility settings. */
    fun openingSettings(ctx: Context) {
        openedWhileOn = ControllerHomeService.enabled(ctx)
    }

    /** Back in Tandem's settings: a service that was on and now is off was switched off by the user. */
    fun backFromSettings(ctx: Context) {
        if (!openedWhileOn) return
        openedWhileOn = false
        if (!ControllerHomeService.enabled(ctx)) {
            prefs(ctx).edit().putBoolean(USER_OFF, true).remove(MINE).remove(WANTS).apply()
            Log.i("Tandem", "Controller Home button switched off in Accessibility settings; leaving it off")
        }
    }

    /** The list of enabled services with [me] (package/class) added once, the others kept in their order. Pure. */
    fun withService(list: String?, me: String): String {
        val mine = full(me)
        val others = list.orEmpty().split(':').map { it.trim() }.filter { it.isNotEmpty() && full(it) != mine }
        return (others + me).joinToString(":")
    }

    /** "pkg/.Cls" written out as "pkg/pkg.Cls", so both forms of one service compare equal. */
    private fun full(name: String): String {
        val pkg = name.substringBefore('/')
        val cls = name.substringAfter('/', "")
        return if (cls.startsWith(".")) "$pkg/$pkg$cls" else name
    }

    /** Checks, and switches the service back on when it should be. Blocking (Shizuku): call off the main thread. */
    fun check(ctx: Context) {
        // What is allowed now is remembered, so that what the player takes away is seen as that.
        for (n in OneYes.Need.entries) OneYes.has(ctx, n)
        val now = SystemClock.elapsedRealtime()
        if (lastCheck != 0L && now - lastCheck < MIN_GAP_MS) return
        lastCheck = now
        val p = prefs(ctx)
        if (!p.getBoolean(EVER, false) || p.getBoolean(USER_OFF, false)) return
        if (ControllerHomeService.enabled(ctx)) return
        // One Tandem switched on is put back while a chosen button needs it, whatever the Home is.
        val own = mine(ctx)
        if (own && !needed(ctx)) return
        if (!own && !runCatching { home(ctx) }.getOrDefault(false)) return
        if (!Shell.waitReady(3000)) return
        val ok = written(ctx, lists(ctx))
        if (!logged) {
            logged = true
            Log.i("Tandem", if (ok) "Controller Home button was switched off; switched it back on" else "Controller Home button is off and couldn't be switched on")
        }
    }

    private const val TRIES = 5
    private const val WRITE_MS = 15_000L
}
