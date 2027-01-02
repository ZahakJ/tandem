package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.mutableFloatStateOf
import io.github.zahakj.tandem.data.mutableStateMapOf
import io.github.zahakj.tandem.data.mutableStateOf

/**
 * New games come wrapped (Look.wrapNew): a game that was not in the library before has paper and a ribbon over its cover
 * (GiftWrap.kt) until the player opens it, once and for good. The first A opens it and starts nothing, the next one plays
 * ([press]): that holds wherever its cover stands wrapped. Where it doesn't (search, a widget, Play in its menu) the game
 * simply starts, and is a present no more.
 */
internal object NewWrap {
    /** More than this, at once or waiting to be opened, is a library being copied over, not presents. */
    const val MOST = 24
    private const val PREFS = "new_wrap"
    private const val KEYS = "keys"

    /** The games still wrapped, by key. */
    var wrapped by mutableStateOf<Set<String>>(emptySet())
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Reads what was left wrapped last time. Blocking. One opened while it reads stays open. */
    fun load(ctx: Context) {
        val was = wrapped
        val kept = prefs(ctx).getStringSet(KEYS, null).orEmpty().toSet()
        if (wrapped === was) wrapped = kept
    }

    /**
     * The games in [now] that are new: on this device, in no library Tandem had shown ([had]), and never heard of before
     * ([known]: a card put back in brings no new games). None for a first library, or for a whole pile at once.
     */
    fun fresh(now: List<Game>, had: Set<String>, known: Set<String>): Set<String> {
        if (had.isEmpty()) return emptySet()
        val new = now.asSequence().filter { it.remote == null && it.key !in had && it.key !in known }.map { it.key }.take(MOST + 1).toSet()
        return if (new.size > MOST) emptySet() else new
    }

    /**
     * A scan ended: its new games are wrapped, when they should be. Never with the [first] library: during the setup, or
     * when only Android's own games were there, which nobody put in a folder.
     */
    fun arrived(ctx: Context, libs: List<PlatformLibrary>, had: Set<String>, known: Set<String>, first: Boolean = false) {
        if (!Store.settings.look.wrapNew) { if (wrapped.isNotEmpty()) keep(ctx, emptySet()); return }
        if (first) return
        val now = libs.flatMap { it.games }
        // Played before its paper came off: it is no present any more.
        val played = now.filterTo(HashSet()) { it.key in wrapped && it.meta.playCount > 0 }.mapTo(HashSet()) { it.key }
        // Files copied slowly come a few to a scan: the ones waiting count too. Not one that is gone, whose card may come back.
        val waiting = now.count { it.key in wrapped && it.key !in played }
        val new = fresh(now, had, known).takeIf { waiting + it.size <= MOST }.orEmpty()
        if (new.isNotEmpty() || played.isNotEmpty()) keep(ctx, wrapped - played + new)
    }

    /** The ones on their way open, by key. They are open for good already: only the picture is still at it. */
    private val opening = mutableStateMapOf<String, Opening>()

    /** The covers and spines that stand wrapped somewhere now: where, for the order [all] goes in. Asked for only then, not as they move. */
    internal class Face(val key: String) {
        var place: LayoutCoordinates? = null
        val at: Rect get() = place?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
    }
    internal val faces = ArrayList<Face>()
    private val standing = mutableStateMapOf<String, Int>()

    internal fun stands(f: Face) { faces += f; standing[f.key] = (standing[f.key] ?: 0) + 1 }

    internal fun gone(f: Face) {
        faces -= f
        val n = (standing[f.key] ?: 1) - 1
        if (n > 0) standing[f.key] = n else {
            standing -= f.key
            // Left while it opened, nothing shows it any more: it is open.
            opening -= f.key
        }
        tidy()
    }

    /** How many presents stand where a press opens nothing (a widget, a folder's icon, a menu). */
    internal var quiet = 0

    /** No present in sight: their pictures go. */
    internal fun tidy() { if (faces.isEmpty() && quiet == 0) GiftPictures.clear() }

    /** [game] waits in its paper. */
    fun has(game: Game): Boolean = game.key in wrapped && game.meta.playCount == 0 && Store.settings.look.wrapNew

    /** The presents by key, as they may be looked at now: what is made out of many games is made again as this changes. */
    val waits: Set<String> get() = wrapped.let { if (it.isEmpty() || Store.settings.look.wrapNew) it else emptySet() }

    /**
     * [games] without the presents among them: for anything that shows some of many games by itself (a folder's picture
     * and icon, a screensaver, a pick of the week, a random one). It shows another game, or what it has for none.
     */
    fun told(games: List<Game>): List<Game> = if (waits.isEmpty()) games else games.filterNot(::has)

    fun openingOf(key: String): Opening? = opening[key]

    /** What is inside is not to be given away yet: wrapped, or the paper is just coming off. */
    fun hides(game: Game?): Boolean = game != null && (has(game) || opening[game.key] != null)

    /** What to call [game]: a present doesn't say its name. [nameOf] where there are many. */
    fun name(game: Game?, title: String = game?.title.orEmpty()): String = if (hides(game)) Tx.s(R.string.tune_wrap_waits) else title

    /**
     * One name for another: a present's words and a game's never stand over each other, the one is gone before the other
     * comes ([turns]). From present to present the words stay as they are, and games cross as they always did.
     */
    fun names(turns: Boolean): androidx.compose.animation.ContentTransform =
        fadeIn(if (turns) Motion.timed(200, 120) else Motion.fade(200)) togetherWith fadeOut(Motion.fade(if (turns && Motion.style == AnimationStyle.Minimal) 60 else 120))

    /** What A does on [game] where covers stand wrapped; null once it plays. In a fast run its own may not stand there yet. */
    fun word(game: Game?): String? =
        if (game == null || !hides(game) || standing.isEmpty() || Nav.search) null else Tx.s(R.string.tune_wrap_hint)

    /** When each cover came to lie open. */
    private val doneAt = HashMap<String, Long>()
    /** What [all] opened last, and when. */
    private var together = emptySet<String>()
    private var togetherAt = 0L
    /** An A that came a moment early, waiting for its turn. */
    private val hand by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var early: Runnable? = null

    /**
     * A, or a tap, on [game]'s own place: opens it while it is wrapped, else starts it. Pressed again while the paper comes
     * off it only goes quicker; nothing starts before the cover has been seen for a moment: an A before that waits until then. The second
     * of two quick ones on "Unwrap all" falls on a game too, and is none of its business.
     */
    fun press(ctx: Context, game: Game) {
        val now = opening[game.key]
        val t = android.os.SystemClock.uptimeMillis()
        val seen = t - (doneAt[game.key] ?: -SEEN_MS)
        early?.let { hand.removeCallbacks(it) }; early = null
        when {
            now != null -> now.hurry()
            has(game) && standing[game.key] != null -> { open(ctx, game.key); Sounds.unwrap() }
            // Run past so fast that its cover isn't there yet: open all the same, as the button says, with nothing to see.
            has(game) && word(game) != null -> { keep(ctx, wrapped - game.key); doneAt[game.key] = t; Sounds.unwrap() }
            game.key in together && t - togetherAt in 0 until TWICE_MS -> Unit
            seen in 0 until SEEN_MS -> {
                val page = Nav.route
                // Not once the player has gone on.
                early = Runnable { early = null; if (Nav.route == page && lit(game.key)) Launcher.launch(ctx, game) }.also { hand.postDelayed(it, SEEN_MS - seen) }
            }
            else -> Launcher.launch(ctx, game)
        }
    }

    private fun lit(key: String) = (Selection.current as? Selected.GameItem)?.game?.key == key

    private fun open(ctx: Context, key: String) {
        opening[key] = Opening(felt = true)
        // Opened by itself, whatever was opened together before.
        together = together - key
        keep(ctx, wrapped - key)
    }

    /** The games that wait, those the player can see. */
    fun waiting(): List<Game> {
        val keys = wrapped
        if (keys.isEmpty()) return emptyList()
        return Libraries.all.orEmpty().flatMap { l -> l.games.filter { it.key in keys && has(it) && Privacy.canShow(it) } }.distinctBy { it.key }
    }

    /**
     * Opens all that wait: the ones in sight one after another in a quick wave from [from]'s, all of it in little over a
     * second however many there are; the rest are simply open.
     */
    fun all(ctx: Context, from: String? = null) {
        val keys = waiting().mapTo(LinkedHashSet()) { it.key }
        if (keys.isEmpty()) return
        val seen = faces.filter { it.key in keys }.map { it.key to it.at }.filter { (_, at) -> at.width > 1f && at.height > 1f }
        val start = (seen.firstOrNull { it.first == from } ?: seen.minByOrNull { it.second.top * 4 + it.second.left })?.second?.center
        val order = if (start == null) emptyList() else seen.sortedBy { (it.second.center - start).getDistanceSquared() }.map { it.first }.distinct()
        // With motion off they go together.
        val step = if (order.size < 2 || calmOnly) 0f else minOf(STEP_MS, WAVE_MS / (order.size - 1))
        order.forEachIndexed { i, k -> if (opening[k] == null) opening[k] = Opening(wait = i * step, rate = WAVE_RATE, felt = i == 0 || i == order.lastIndex) }
        together = keys; togetherAt = android.os.SystemClock.uptimeMillis()
        keep(ctx, wrapped - keys)
        Sounds.unwrapAll()
    }

    internal fun done(key: String, o: Opening) {
        if (opening[key] !== o) return
        opening -= key
        doneAt[key] = android.os.SystemClock.uptimeMillis()
    }

    /** [key] is starting, from wherever: it is no present any more. */
    fun started(ctx: Context, key: String) { if (key in wrapped) keep(ctx, wrapped - key) }

    private const val SEEN_MS = 200L
    private const val TWICE_MS = 600L
    private const val STEP_MS = 75f
    private const val WAVE_MS = 460f
    private const val WAVE_RATE = 1.55f

    private fun keep(ctx: Context, keys: Set<String>) {
        wrapped = keys
        prefs(ctx).edit().putStringSet(KEYS, keys).apply()
    }
}

/** What a page may say of this game: everything, or of a present its system alone, which isn't in here ([NewWrap.hides]). */
internal val Game.said: io.github.zahakj.tandem.data.GameMeta get() = if (!NewWrap.hides(this)) meta else meta.copy(
    description = null, genres = emptyList(), developer = null, publisher = null, year = null, players = null, rating = null, timeToBeat = null,
)

/** [NewWrap.name], by this game alone: opening one leaves every other name as it is. */
@Composable
internal fun nameOf(game: Game?, title: String = game?.title.orEmpty()): String {
    if (game == null) return title
    val hides by remember(game.key) { derivedStateOf { NewWrap.hides(game) } }
    return if (hides) Tx.s(R.string.tune_wrap_waits) else title
}

/**
 * One present being opened: [ms] of its time so far, which every cover of it goes by. It keeps its own time by the frames,
 * so it goes on where it was when the highlight, or the page, moves on. [wait]: how long it lets others go first.
 */
internal class Opening(private var wait: Float = 0f, private var rate: Float = 1f, private val felt: Boolean = false) {
    var ms by mutableFloatStateOf(0f)
        private set
    private var last = 0L

    /** A frame at [now] (ns). The first one moves already, so the press is answered in it. */
    fun tick(now: Long) {
        if (now <= last) return
        var d = if (last == 0L) 8f else ((now - last) / 1e6f).coerceAtMost(50f)
        last = now
        if (wait > 0f) { wait -= d; if (wait > 0f) return; d = -wait; wait = 0f }
        val was = ms
        ms = was + d * rate
        if (!felt) return
        if (was < FALLS && ms >= FALLS) Feel.page()
        if (was < LIES && ms >= LIES) Feel.thump()
    }

    /** Pressed again: the rest goes quicker. */
    fun hurry() { wait = 0f; rate = maxOf(rate, 2.4f) }

    companion object {
        /** All of it, and with motion off. */
        const val LENGTH = 1000f
        const val STILL = 180f
        /** The ribbon lets go; the cover lies open. */
        const val FALLS = 270f
        const val LIES = 800f
    }
}
