package io.github.zahakj.tandem.music

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.MusicPlace
import io.github.zahakj.tandem.data.MusicStore
import kotlin.math.abs
import kotlin.math.roundToInt

/** The song the player put on, for whoever shows it. */
data class Playing(
    val title: String, val artist: String, val album: String,
    /** The song's file, or null for one of Tandem's own soundtracks ([own]). */
    val tune: Tune?, val own: String?,
    val playing: Boolean, val ms: Long,
)

/**
 * The player's own music: what they put on in the music app plays until they stop it. [now] is Compose state for the
 * screens; everything here is called on the main thread.
 *
 * Whether it sounds is worked out in one place ([sync]): the player wants it ([wanted]) and nothing holds it back
 * ([Around.holds]). While it is on, Tandem's menu music (ui/Sound.kt) is silent. Nothing of this exists before a song is
 * put on; [REST_MS] after the last sound the player, the session and the notification are gone again, the place is kept.
 */
object Album : Deck.Heard {
    private const val TAG = "Tandem"
    /** How long a paused song stays at hand (the headset's button, Android's controls) before everything is let go. */
    const val REST_MS = 5 * 60_000L
    /** So long a hold may last with the service kept: past it, the music waits without one. */
    private const val HELD_MS = 10 * 60_000L
    /** The place is written this often while a song plays, in case Tandem ends without a word. */
    private const val KEEP_MS = 60_000L
    private const val TICK_MS = 40L

    var now by mutableStateOf<Playing?>(null)
        private set
    /** What the songs come from, for the page to mark. */
    var from: From? by mutableStateOf(null)
        private set
    var timer: Sleepy? by mutableStateOf(null)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var deck: Deck? = null
    private var pieces: List<Piece> = emptyList()
    private var line = Line(0)
    private var wanted = false
    private var running = false
    /** Compose state: the screens show the level that counts now ([loud]). */
    private var around by mutableStateOf(Around())
    /** A game has the handheld. Any thread. */
    val inGame: Boolean get() = around.game
    private var fails = 0

    /** What holds it back now, by the player's two switches as they stand. */
    internal fun holds(): Set<Hold> = MusicStore.prefs.let { around.copy(inGames = it.inGames, screenOff = it.screenOff) }.holds()

    /** A stand-in for tests. */
    internal var deckOf: (Context, Boolean) -> Deck = { ctx, own -> if (own) OwnDeck(ctx) else FileDeck(ctx, main, this) }
    /** Whether nobody can hear it; a stand-in for tests, too. */
    internal var unheardOf: () -> Boolean = { io.github.zahakj.tandem.ui.Music.unheardAt(loud) }
    private var deckOwn = false

    /** A song is put on (it plays, or waits for something to be over): the menu music keeps out of the way. */
    val on: Boolean get() = now != null
    /** It has the synthesizer, so the menu music must not touch it. */
    val synth: Boolean get() = on && deckOwn
    /** It should have Android's audio focus ([Around.focus]). */
    val focus: Boolean get() = wanted && around.focus() && (holds() - Hold.Focus).isEmpty()
    /** The player means it to be heard now, also while a call or the screen off holds it back: not paused, not turned down to nothing, and not silent for a game. */
    val beside: Boolean get() = on && wanted && holds().none { it == Hold.Game || it == Hold.Unheard }

    // --- What the player does ------------------------------------------------------------------------------------

    /** Puts on [list], from song [at]. [ms]: how far into it. */
    fun play(ctx: Context, from: From, list: List<Piece>, at: Int = 0, ms: Long = 0, shuffle: Boolean = MusicStore.prefs.shuffle) {
        if (list.isEmpty()) return
        around = around.copy(tied = around.game)
        stopped -= from
        io.github.zahakj.tandem.ui.Music.playsAgain()
        start(ctx, from, list, at, ms, shuffle)
        tie = null
    }

    private fun start(ctx: Context, from: From, list: List<Piece>, at: Int, ms: Long, shuffle: Boolean, again: Again = MusicStore.prefs.again, plays: Boolean = true) {
        leave()
        app = ctx.applicationContext
        hearCalls(true)
        if (running) keep()
        this.from = from
        pieces = list
        line = Line(list.size, at, shuffle, again)
        fails = 0
        around = around.copy(focusLost = false, unheard = unheardOf())
        wanted = plays
        // It only waits at its place: what the one before it sounds with must not carry over to it.
        if (!plays && running) { fader?.let(main::removeCallbacks); fader = null; fade = 0f; deck?.pause(); running = false; awake(false) }
        open(ms)
        sync()
    }

    /** Play and pause, from any button there is. In a game it is the player's word: it plays there too. */
    fun playPause() { if (running) pause() else resume() }

    fun resume() {
        if (!on) return
        if (around.game) around = around.copy(tied = true)
        around = around.copy(focusLost = false)
        io.github.zahakj.tandem.ui.Music.playsAgain()
        wanted = true
        sync()
    }

    fun pause() {
        if (!on) return
        wanted = false
        sync()
        keep()
    }

    fun next() {
        if (!on) return
        if (!line.next(skipped = true)) return
        fails = 0
        open(0)
        sync()
    }

    /** The song before; a few seconds into one, its start. */
    fun previous() {
        if (!on) return
        if (position() < 4_000 && line.back()) open(0) else seek(0)
        sync()
    }

    /** Plays song [i] of the list that is on. */
    fun jump(i: Int) { if (on) { line.jump(i); wanted = true; fails = 0; open(0); sync() } }

    fun seek(ms: Long) { deck?.seek(ms.coerceAtLeast(0)); moves++; AlbumService.tell(app) }

    /** Counts up when the song is moved by hand: whoever shows its place looks again. */
    var moves by mutableIntStateOf(0)
        private set

    /** What follows, at most [n] of them. Reads what decides about it, so a screen asks again when that changes. */
    fun coming(n: Int): List<Piece> {
        now; MusicStore.prefs.shuffle; MusicStore.prefs.again
        return line.ahead(n).mapNotNull(pieces::getOrNull)
    }

    fun shuffle(on: Boolean) { MusicStore.update { it.copy(shuffle = on) }; line.shuffle(on); follow() }
    fun again(a: Again) { MusicStore.update { it.copy(again = a) }; line.again = a; follow() }

    /** Albums the player stopped: a game that is only gone back to doesn't start its one again. */
    private val stopped = HashSet<From>()

    /** Stops for good. [byPlayer]: with Stop music ([io.github.zahakj.tandem.ui.Music.stopMusic]), which keeps the menu music silent too; else that comes back. */
    fun stop(byPlayer: Boolean = false) {
        if (!on) return
        if (byPlayer) from?.let(stopped::add)
        wanted = false
        keep()
        sync()
        letGo()
    }

    /** The music's own level, 0 to 1: the one kept for games while a game is in front, else the usual one. */
    val loud: Float get() = MusicStore.prefs.let { if (around.game) it.gameLevel else it.level }

    /** Sets [loud]. At nothing the music rests, and goes on once it can be heard. */
    fun loud(v: Float) {
        val to = (v.coerceIn(0f, 1f) * 100).roundToInt() / 100f
        MusicStore.update { if (around.game) it.copy(gameLevel = to) else it.copy(level = to) }
        listen()
        applyVolume()
    }

    /** The settings that decide about it changed. */
    fun settings() { sync(); applyVolume(); listen() }

    fun sleepIn(ms: Long?) = time(ms?.let { Sleepy.At(SystemClock.elapsedRealtime() + it) })
    fun sleepAfterSong() = time(Sleepy.EndOfSong)

    private fun time(s: Sleepy?) {
        timer = s
        deck?.stopAtEnd(s == Sleepy.EndOfSong)
        main.removeCallbacks(clock)
        applyVolume()
        if (s is Sleepy.At) clock.run()
    }

    /** Sleeps until the fade is due, then counts it down. */
    private val clock = object : Runnable {
        override fun run() {
            val s = timer as? Sleepy.At ?: return
            val left = s.at - SystemClock.elapsedRealtime()
            applyVolume()
            if (left <= 0) { pause(); time(null) } else main.postDelayed(this, if (left > Sleepy.FADE_MS) left - Sleepy.FADE_MS else 200)
        }
    }

    /** Where the song is. Read it when drawing; nothing here ticks. */
    fun position(): Long = deck?.ms ?: 0
    fun length(): Long = deck?.length?.takeIf { it > 0 } ?: now?.ms ?: 0
    val index: Int get() = line.now
    fun list(): List<Piece> = pieces

    // --- What happens around it ----------------------------------------------------------------------------------

    /** The album of a game, with what was on before it: that comes back, as it was, when the game is over. */
    private class Tie(val from: From?, val pieces: List<Piece>, val at: Int, val ms: Long, var wanted: Boolean, val shuffle: Boolean)
    private var tie: Tie? = null

    /** A game is starting. */
    fun gameStarting() { if (!around.game) { around = around.copy(game = true, tied = false); listen(); sync(); applyVolume() } }

    /** The game [key] started: the album tied to it, if any, plays; not when the player stopped the music and only goes back to the game (not [newPlay]). [load] finds its songs (it may read the index first). */
    fun gameStarted(ctx: Context, key: String, newPlay: Boolean = true, load: (From, (List<Piece>) -> Unit) -> Unit) {
        val to = MusicStore.prefs.games[key]?.let(From::of) ?: return
        gameStarting()
        // Back in a game that was only left for a moment: its album goes on where it was.
        if (tie != null && from == to) { around = around.copy(tied = true); sync(); return }
        if (newPlay) stopped -= to else if (to in stopped || io.github.zahakj.tandem.ui.Music.stopped) return
        load(to) { list ->
            if (!around.game || list.isEmpty()) return@load
            val before = tie ?: Tie(from.takeIf { on }, pieces, line.now, position(), wanted, line.shuffled)
            around = around.copy(tied = true)
            // It lasts as long as the game does.
            start(ctx, to, list, 0, 0, MusicStore.prefs.shuffle, MusicStore.prefs.again.takeIf { it != Again.Off } ?: Again.All)
            tie = before
        }
    }

    /** Tandem is in front again. [open]: the game is still there behind it, as far as the last look at the open ones knows: it may be older than the game. */
    fun back(open: Boolean) {
        if (!around.game) return
        around = around.copy(game = false, tied = false)
        GameMix.unsure()
        if (!open) musicBack() else { listen(); sync(); applyVolume() }
    }

    /** No game runs any more, or the one starting didn't. */
    fun gameOver() { GameMix.over(); musicBack() }

    /** What was on before the game's own album is on again. */
    private fun musicBack() {
        around = around.copy(game = false, tied = false)
        val t = tie
        val ctx = app
        if (t != null && ctx != null) {
            if (t.from == null) { wanted = false; sync(); letGo() } else {
                start(ctx, t.from, t.pieces, t.at, t.ms, t.shuffle, plays = t.wanted)
                tie = null
            }
        }
        // The level that counts is another one now: what was at nothing may be heard again.
        listen()
        sync()
        applyVolume()
    }

    fun asleep(yes: Boolean) { if (around.asleep != yes) { around = around.copy(asleep = yes); if (on) { if (yes) keep(); sync() } } }

    /** The volume or where the sound goes changed: at zero the music rests. */
    fun listen() {
        if (!on) return
        val quiet = unheardOf()
        if (quiet != around.unheard) { around = around.copy(unheard = quiet); sync() }
    }

    /** The headphones were unplugged. Also while something holds the music back: it must not come out of the speaker afterwards. */
    fun unplugged() { tie?.wanted = false; if (wanted) pause() }
    fun call(yes: Boolean) { if (around.call != yes) { around = around.copy(call = yes); if (on) sync() } }

    /** Another app took the sound: for a moment, or for good, which is as good as a press on pause. */
    fun focusLost(forGood: Boolean) { if (!on || !around.focus()) return; if (forGood) pause() else { around = around.copy(focusLost = true); sync() } }
    fun focusBack() { duck = 1f; around = around.copy(focusLost = false); if (on) sync(); applyVolume() }
    fun duck(yes: Boolean) { duck = if (yes) 0.25f else 1f; applyVolume() }
    /** The screensaver, or a game's soundbite on the home: the music steps back. */
    fun under(level: Float) { if (under != level) { under = level; applyVolume() } }

    /** Android says when a call comes and goes (from Android 12 on; before that the lost focus does). Only while a song is on. */
    private var calls: Any? = null
    private fun hearCalls(yes: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < 31 || yes == (calls != null)) return
        val am = app?.getSystemService(android.media.AudioManager::class.java) ?: return
        if (yes) {
            val l = android.media.AudioManager.OnModeChangedListener { m -> call(m != android.media.AudioManager.MODE_NORMAL) }
            runCatching { am.addOnModeChangedListener({ main.post(it) }, l) }.onSuccess { calls = l }
        } else {
            runCatching { am.removeOnModeChangedListener(calls as android.media.AudioManager.OnModeChangedListener) }
            calls = null
            around = around.copy(call = false)
        }
    }

    // --- Inside --------------------------------------------------------------------------------------------------

    private fun open(ms: Long) {
        val ctx = app ?: return
        val p = pieces.getOrNull(line.now) ?: return
        val own = p.own != null
        if (deck == null || deckOwn != own) { deck?.release(); deckOwn = own; running = false; deck = deckOf(ctx, own) }
        deck!!.load(p, pieces.getOrNull(line.peek()), ms)
        deck!!.stopAtEnd(timer == Sleepy.EndOfSong)
        if (p.endless && running) deck!!.run()
        applyVolume()
        show()
    }

    /** The order changed, not the song: only what follows is another. */
    private fun follow() { if (on) deck?.next(pieces.getOrNull(line.peek())) }

    override fun moved() {
        // The deck went on by itself to the one it was given.
        line.next()
        fails = 0
        deck?.next(pieces.getOrNull(line.peek()))
        show()
        keep()
    }

    override fun ended() {
        if (timer == Sleepy.EndOfSong) {
            time(null)
            // The next song waits at its start.
            if (line.next()) open(0)
            pause()
            return
        }
        wanted = false
        line = Line(pieces.size, 0, line.shuffled, line.again)
        keep(fresh = true)
        sync()
        letGo()
    }

    override fun failed() {
        // One bad file is passed over; a list of nothing else ends, and the place stays where the first one failed: a card
        // that was taken out comes back.
        if (fails == 0) held = placeNow()
        if (++fails >= pieces.size.coerceAtMost(20) || !line.next(skipped = true)) {
            val at = held?.takeIf { tie == null }
            stop()
            if (at != null) MusicStore.update { it.copy(place = at) }
            return
        }
        open(0)
        if (running) deck?.run()
    }

    /** Starts or stops the sound, after anything that decides about it changed. */
    private fun sync() {
        val music = io.github.zahakj.tandem.ui.Music
        if (on && focus && !music.takeForAlbum()) around = around.copy(focusLost = true)
        val run = on && wanted && holds().isEmpty()
        if (run != running) {
            running = run
            main.removeCallbacks(rest)
            if (run) {
                AlbumService.start(app)
                awake(true)
                deck?.run()
                fadeTo(1f)
                main.removeCallbacks(keeper); main.postDelayed(keeper, KEEP_MS)
            } else {
                main.removeCallbacks(keeper)
                fadeTo(0f) { if (!running) { deck?.pause(); awake(false) } }
                if (wanted) main.postDelayed(rest, HELD_MS) else { AlbumService.quiet(app); main.postDelayed(rest, REST_MS) }
            }
        } else if (on && !run && !wanted) { main.removeCallbacks(rest); main.postDelayed(rest, REST_MS); AlbumService.quiet(app) }
        show()
        GameMix.follow()
        music.albumChanged()
    }

    private val rest = Runnable { if (!running) { if (wanted) AlbumService.quiet(app) else letGo() } }
    private val keeper = object : Runnable { override fun run() { if (running) { keep(); main.postDelayed(this, KEEP_MS) } } }

    /** Everything is let go: no player, no session, no service, no timer. The place is kept on disk. */
    private fun letGo() {
        for (r in listOf(rest, keeper, clock)) main.removeCallbacks(r)
        wanted = false
        running = false
        timer = null
        now = null
        from = null
        tie = null
        held = null
        pieces = emptyList()
        line = Line(0)
        AlbumService.gone(app)
        GameMix.follow()
        MusicLib.rest()
        hearCalls(false)
        // A song still fading out has its player until then ([leave]); the synthesizer fades by itself.
        leaving = deck
        deck = null
        if (deckOwn) leave() else fadeTo(0f) { leave() }
        io.github.zahakj.tandem.ui.Music.albumChanged()
    }

    /** The player of a song that was put away, while its end fades out. */
    private var leaving: Deck? = null

    private fun leave() {
        val d = leaving ?: return
        leaving = null
        fader?.let(main::removeCallbacks)
        fader = null
        fade = 0f
        d.release()
        awake(false)
    }

    private fun show() {
        val p = pieces.getOrNull(line.now) ?: return
        if (from == null) return
        val t = p.tune
        val next = Playing(t?.title ?: p.own!!.title, t?.artist ?: "Tandem", t?.tags?.album ?: "", t, p.own?.id, running, t?.ms ?: 0)
        if (next != now) { now = next; AlbumService.tell(app) }
    }

    private var held: MusicPlace? = null

    /** The place on disk when it is in this very song, as a song that failed no longer says where it was. */
    private fun placeNow(): MusicPlace? {
        val f = from ?: return null
        val p = pieces.getOrNull(line.now) ?: return null
        return MusicStore.prefs.place?.takeIf { it.from == f.id && it.own == p.own?.id && it.tune?.path == p.tune?.path }
            ?: MusicPlace(f.id, p.tune?.let(TuneRef::of), p.own?.id, position())
    }

    private fun keep(fresh: Boolean = false) {
        // The game's album is the game's: the player's own place stays where it was.
        if (tie != null) return
        val f = from ?: return
        val p = pieces.getOrNull(line.now) ?: return
        MusicStore.update { it.copy(place = MusicPlace(f.id, p.tune?.let(TuneRef::of), p.own?.id, if (fresh) 0 else position())) }
    }

    private var lock: PowerManager.WakeLock? = null

    /** With the screen off the handheld would doze off in the middle of a song. Held only while one sounds. */
    private fun awake(yes: Boolean) {
        if (yes && lock == null) lock = runCatching {
            app!!.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tandem:music").apply { setReferenceCounted(false); acquire() }
        }.onFailure { Log.w(TAG, "Music: no wake lock", it) }.getOrNull()
        if (!yes) { lock?.runCatching { if (isHeld) release() }; lock = null }
    }

    // --- How loud ------------------------------------------------------------------------------------------------

    private var fade = 0f
    private var duck = 1f
    private var under = 1f
    private var fader: Runnable? = null

    private fun applyVolume(to: Deck? = deck) {
        to?.volume(loud * duck * under * fade * Sleepy.level(timer, SystemClock.elapsedRealtime()))
    }

    private fun fadeTo(target: Float, then: () -> Unit = {}) {
        fader?.let(main::removeCallbacks)
        val d = deck ?: leaving
        val r = object : Runnable {
            override fun run() {
                fade += (target - fade).coerceIn(-0.12f, 0.12f)
                applyVolume(d)
                if (abs(target - fade) > 0.001f) main.postDelayed(this, TICK_MS) else { fader = null; then() }
            }
        }
        fader = r
        r.run()
    }
}
