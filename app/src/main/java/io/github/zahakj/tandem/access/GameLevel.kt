package io.github.zahakj.tandem.access

import android.content.ComponentName
import android.media.AudioAttributes
import android.media.AudioPlaybackConfiguration
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.atomic.AtomicReference

/**
 * How loud the game in front is, beside the player's own music: the helper's side. Android gives every player of an app a
 * level of its own, over whatever the app sets itself (it uses it for calls), and only that is used here:
 *  - Only 0 to 1, only for one app at a time, one somebody installed, alone under its number, and only while it is in front.
 *    Behind something else it is at 1 again, and back at its level once it is in front again.
 *  - Only what plays as a game, as media or as sounds of its buttons ([TURNED]), or doesn't say. An alarm, a ringtone, a
 *    notification or a call of the same app is at 1.
 *  - Nothing is written down anywhere, neither by Android nor here: a player that ends takes its level along.
 *  - Given back (1) when the game closes, when the Tandem that asked is gone ([gone]) and before the helper ends ([now]).
 *    What a killed helper left, Tandem asks the next one to give back (GameSound.kt).
 *  - New players of the game get the level as they come ([Device.listen], and every second). While the handheld rings or
 *    is in a call Android silences games by this very level: then nothing is touched, and all is set again after.
 *
 * It doesn't reach Android's SoundPool (short effects in some Android games), which ignores that level. Thread-safe.
 */
internal class GameLevel(private val device: Device) {
    /** One player of an app; [key] tells it from another, [usage] is what it says it plays for. [set] throws when it didn't get there. */
    class Player(val key: Int, val usage: Int, val set: (Float) -> Unit)
    enum class Place { Front, Behind, /** No task of its own. */ Gone }

    interface Device {
        /** [pkg]'s number, when it is an app somebody installed and nobody else has that number. */
        fun number(pkg: String): Int?
        fun players(number: Int): List<Player>
        /** Whether Android says whose the players are: without that nothing can be done here. */
        fun tells(): Boolean
        /** Android's audio mode: [NORMAL], [RINGS], [CALL], or 3 for an app that talks. */
        fun mode(): Int
        fun awake(): Boolean
        fun place(pkg: String): Place
        /** Tells [news] when any app's players change; null: no more. */
        fun listen(news: (() -> Unit)?)
    }

    private class Held(val pkg: String, val number: Int, val by: Any, var level: Float) {
        var place = Place.Front
        var idle = 0
        var seconds = 0
        var leaving = false
        val said = HashMap<Int, Float>()
    }

    @Volatile private var held: Held? = null
    /** The helper ends: nothing is turned down any more. */
    private var over = false
    /** A game has a level, or is still to get its own back. */
    val holds: Boolean get() = held != null
    /** Told of new players while [holds]. */
    var news: () -> Unit = {}

    /** The level of [pkg] as it is kept now. */
    fun of(pkg: String): Float = held?.takeIf { it.pkg == pkg && !it.leaving }?.level ?: 1f

    /** [pkg] at [level] for [who]; false when it mustn't be or didn't work. 1 gives back, also what an earlier helper left. */
    @Synchronized fun ask(who: Any, pkg: String, level: Float): Boolean {
        if (!(level >= 0f && level <= 1f) || !Rules.watched(pkg)) return false
        if (level == 1f) {
            if (held?.pkg == pkg) return back()
            // An app that was removed took its players along.
            val number = device.number(pkg) ?: return true
            if (busy()) return false
            return own(number)
        }
        if (over) return false
        val number = device.number(pkg) ?: return false
        if (runCatching { device.place(pkg) }.getOrNull() != Place.Front) return false
        if (!runCatching { device.tells() }.getOrDefault(false)) return false
        val h = held?.takeIf { it.pkg == pkg && it.number == number }
        if (h != null) { h.level = level; h.leaving = false } else {
            if (!back()) return false
            held = Held(pkg, number, who, level)
            runCatching { device.listen { news() } }
        }
        val now = held!!
        // The latest to ask is the one it goes with.
        if (now.by != who) held = Held(pkg, number, who, level).also { it.said += now.said }
        if (runCatching { put(held!!, level, again = true) }.isSuccess) return true
        back()
        return false
    }

    /** What is new since: every second ([second]) and at each news of players. Only while [holds]. */
    @Synchronized fun look(second: Boolean) {
        val h = held ?: return
        // A number is not given to another app that fast; asking Android for it is the dearest of these looks.
        if (h.leaving || second && ++h.seconds % 10 == 0 && device.number(h.pkg) != h.number) { back(); return }
        // Asleep nothing is in front; the game stays as it was.
        val awake = device.awake()
        if (awake) h.place = runCatching { device.place(h.pkg) }.getOrDefault(Place.Behind)
        val there = runCatching { put(h, if (h.place == Place.Front) h.level else 1f, again = awake) }.getOrNull()
        if (there == null || there > 0 || h.place == Place.Front) h.idle = 0
        else if (second && ++h.idle >= if (h.place == Place.Gone) CLOSED_S else AWAY_S) back()
    }

    /** [who] is gone: what it asked for is given back, now or by the next [look]. */
    @Synchronized fun gone(who: Any) { if (held?.by == who) back() }

    /** The helper ends: whatever else is going on. */
    @Synchronized fun now() { over = true; val h = held ?: return; device.players(h.number).forEach { runCatching { it.set(1f) } }; held = null }

    private fun back(): Boolean {
        val h = held ?: return true
        h.leaving = true
        // Setting it now would have the game heard in a call; Android sets those it silenced to 1 itself, the rest wait.
        if (busy() || !own(h.number)) return false
        held = null
        runCatching { device.listen(null) }
        return true
    }

    /** Every player under [number] at 1. One that couldn't be set counts only while it is still there. */
    private fun own(number: Int): Boolean = runCatching {
        val missed = device.players(number).filter { runCatching { it.set(1f) }.isFailure }.map { it.key }
        missed.isEmpty() || device.players(number).none { it.key in missed }
    }.getOrDefault(false)

    private fun busy() = runCatching { device.mode() }.getOrDefault(NORMAL).let { it == RINGS || it == CALL }

    /**
     * How many players there are, each at [level] now, or at 1 when it is none of [TURNED]. [again]: also those that have it
     * already, as something else may have set them since. Never while the handheld sleeps: the game may be paused then, and what is sent to it would pile up.
     */
    private fun put(h: Held, level: Float, again: Boolean): Int {
        val all = device.players(h.number)
        val mode = runCatching { device.mode() }.getOrDefault(NORMAL)
        if (mode == RINGS || mode == CALL) { h.said.clear(); return all.size }
        for (p in all) {
            val to = if (p.usage in TURNED) level else 1f
            if (h.said[p.key] != to || again && to < 1f && mode == NORMAL) if (runCatching { p.set(to) }.isSuccess) h.said[p.key] = to
        }
        h.said.keys.retainAll(all.map { it.key }.toSet())
        return all.size
    }

    companion object {
        const val NORMAL = 0
        const val RINGS = 1
        const val CALL = 2
        /** What is turned down; any other use, also one a later Android brings, is not. */
        val TURNED = setOf(AudioAttributes.USAGE_UNKNOWN, AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME, AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        /** So many seconds without a player: a game without a task has closed, one behind something else is forgotten. */
        const val CLOSED_S = 5
        const val AWAY_S = 600
    }

    /** Android itself, asked as this program. */
    class Android(private val number: (String) -> Int?) : Device {
        private val audio by lazy { Helper.service("audio", "android.media.IAudioService") }
        private val power by lazy { Helper.service("power", "android.os.IPowerManager") }
        private val tasks by lazy { Helper.service("activity_task", "android.app.IActivityTaskManager") }
        private val heard = AtomicReference<(() -> Unit)?>(null)

        /** Android's news that something plays or stopped. What it says is not read: [players] asks again. */
        private val ear = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
                heard.get()?.invoke()
                return true
            }
        }

        override fun number(pkg: String) = number.invoke(pkg)

        override fun players(number: Int): List<Player> =
            all().filter { told(it, "getClientUid") == number }
                .mapNotNull { c ->
                    val to = told(c, "getPlayerProxy") ?: return@mapNotNull null
                    val set = to.javaClass.getMethod("setVolume", Float::class.javaPrimitiveType)
                    Player(told(c, "getPlayerInterfaceId") as Int, c.audioAttributes.usage) { v -> set.invoke(to, v) }
                }

        /** Without the right to see whose they are, it says -1 for each. */
        override fun tells() = all().none { told(it, "getClientUid") == -1 }

        private fun all() = (audio.javaClass.getMethod("getActivePlaybackConfigurations").invoke(audio) as List<*>).filterIsInstance<AudioPlaybackConfiguration>()

        private fun told(c: AudioPlaybackConfiguration, what: String): Any? =
            AudioPlaybackConfiguration::class.java.getDeclaredMethod(what).apply { isAccessible = true }.invoke(c)

        override fun mode() = audio.javaClass.getMethod("getMode").invoke(audio) as Int
        override fun awake() = runCatching { power.javaClass.getMethod("isInteractive").invoke(power) as Boolean }.getOrDefault(true)

        /** In front: seen on a screen, also under a window such as Tandem's menu. Android 11 calls a root task a stack. */
        override fun place(pkg: String): Place {
            val all = tasks.javaClass.methods.first { it.name in setOf("getAllRootTaskInfos", "getAllStackInfos") && it.parameterCount == 0 }.invoke(tasks) as List<*>
            val its = all.filterNotNull().filter { (field(it, "topActivity") as? ComponentName)?.packageName == pkg }
            return if (its.isEmpty()) Place.Gone else if (its.any { field(it, "visible") == true }) Place.Front else Place.Behind
        }

        private fun field(o: Any, name: String): Any? = o.javaClass.getField(name).get(o)

        override fun listen(news: (() -> Unit)?) {
            val had = heard.getAndSet(news) != null
            if (had == (news != null)) return
            val face = Class.forName("android.media.IPlaybackConfigDispatcher")
            val me = Class.forName("android.media.IPlaybackConfigDispatcher\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, ear)
            audio.javaClass.getMethod(if (news != null) "registerPlaybackCallback" else "unregisterPlaybackCallback", face).invoke(audio, me)
        }
    }
}
