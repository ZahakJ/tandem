package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SystemPrefs
import kotlin.math.abs

/** A key: what it is ([id]: the character it types, or one of [Keys]' names) and where it lies in its row, in key widths. */
internal class PadKey(val id: String, val x: Float, val w: Float) {
    val mid: Float get() = x + w / 2
}

/** The keys that do something other than type themselves; their ids are their focus keys too. */
internal object Keys {
    const val SHIFT = "⇧"
    const val SYMBOLS = "#+="
    const val SPACE = "Space"
    const val DELETE = "⌫"
    const val PASTE = "Paste"
    const val DONE = "Done"
    const val CLEAR = "Clear"

    /** [label], or on the symbols key what a press brings: the letters while the symbols show ([on]). */
    fun face(id: String, on: Boolean): String = when {
        id == SYMBOLS && on -> "abc" // tx-ok: what the keys turn to
        // Kept in its order in a right-to-left line too.
        id == SYMBOLS -> ltr(id)
        else -> label(id)
    }

    /** What key [id] shows: itself, or its name in Tandem's language. */
    fun label(id: String): String = when (id) {
        SPACE -> Tx.s(R.string.menus_keyboard_space)
        DONE -> Tx.s(R.string.menus_keyboard_done)
        PASTE -> Tx.s(R.string.menus_keyboard_paste)
        CLEAR -> Tx.s(R.string.common_clear)
        else -> id
    }
}

/**
 * The keys of a keyboard, row by row, staggered as on a real one: numbers on top, the letters in the order the
 * language's keyboards have them (AZERTY in French, QWERTY elsewhere). Plain data with the D-pad's moves, so a test can
 * walk it (KeyLayoutTest).
 */
internal class KeyLayout(val rows: List<List<PadKey>>) {
    enum class Move { Left, Right, Up, Down }

    /** How wide the widest row is, in key widths. */
    val width: Float = rows.maxOf { it.last().let { k -> k.x + k.w } }

    /** The keys' focus keys, the one a keyboard opens on (the middle of the letters) first. */
    val focusKeys: List<String> = rows[2].let { it[it.size / 2 - 1].id }.let { first -> listOf(first) + rows.flatten().map { it.id }.filter { it != first } }.map { "key:$it" }

    fun rowOf(id: String): Int = rows.indexOfFirst { r -> r.any { it.id == id } }

    fun key(id: String): PadKey? = rows.firstNotNullOfOrNull { r -> r.firstOrNull { it.id == id } }

    /**
     * The key [move] goes to from [from]. Left and Right go along the row and round its ends; Up and Down go to the
     * nearest key of the next row, and from the last row round to the first. [at] is the place they aim for: where the
     * walk up or down began, so going through the wide Space keeps the column.
     */
    fun next(from: String, move: Move, at: Float? = null): String {
        val r = rowOf(from)
        if (r < 0) return from
        val row = rows[r]
        val i = row.indexOfFirst { it.id == from }
        fun wrap(n: Int, size: Int) = Math.floorMod(n, size)
        return when (move) {
            Move.Left -> row[wrap(i - 1, row.size)].id
            Move.Right -> row[wrap(i + 1, row.size)].id
            Move.Up, Move.Down -> {
                val aim = at ?: row[i].mid
                nearest(rows[wrap(r + if (move == Move.Up) -1 else 1, rows.size)], aim).id
            }
        }
    }

    /** Whether [move] from [from] goes round an edge. */
    fun atEdge(from: String, move: Move): Boolean {
        val r = rowOf(from)
        if (r < 0) return false
        return when (move) {
            Move.Left -> rows[r].first().id == from
            Move.Right -> rows[r].last().id == from
            Move.Up -> r == 0
            Move.Down -> r == rows.size - 1
        }
    }

    /** The key of [row] over or under [x]; between two, the one whose middle is closer. */
    private fun nearest(row: List<PadKey>, x: Float): PadKey =
        row.firstOrNull { x > it.x && x < it.x + it.w } ?: row.minBy { abs(it.mid - x) }

    companion object {
        private val QWERTY = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        private val AZERTY = listOf("azertyuiop", "qsdfghjklm", "wxcvbn")
        private const val DIGITS = "1234567890"

        /** Everything a Wi-Fi password may hold that isn't beside the letters already. */
        private const val SIGNS = "!?&()+=#%*,;~$^\"<>|€[]{}\\`"

        private fun letters(tag: String) = if (tag.startsWith("fr")) AZERTY else QWERTY

        /** [ids] laid side by side from [x], each a key wide unless [wide] says otherwise. */
        private fun row(x: Float, ids: List<String>, wide: Map<String, Float> = emptyMap()): List<PadKey> {
            var at = x
            return ids.map { id -> PadKey(id, at, wide[id] ?: 1f).also { at += it.w } }
        }

        private fun chars(s: String) = s.map { it.toString() }

        /**
         * The whole keyboard. What a login or an address needs (@ . - _ / :) stays beside the letters, and in the same
         * places with the [symbols] in the letters' stead.
         */
        fun full(tag: String, upper: Boolean = false, symbols: Boolean = false): KeyLayout {
            val abc = letters(tag)
            val main = if (!symbols) abc.map { r -> chars(if (upper) r.uppercase() else r) } else {
                var from = 0
                abc.map { r -> chars(SIGNS.substring(from, from + r.length)).also { from += r.length } }
            }
            // AZERTY has a letter more on its middle row and one less under it: the slash changes rows with it.
            val slashLow = abc[2].length < 7
            return KeyLayout(listOf(
                row(0f, chars(DIGITS) + "-" + Keys.DELETE),
                row(0.5f, main[0] + "@", mapOf("@" to 1.5f)),
                row(0.75f, main[1] + if (slashLow) listOf(":") else listOf(":", "/"), mapOf((if (slashLow) ":" else "/") to 1.25f)),
                row(0f, listOf(Keys.SHIFT) + main[2] + (if (slashLow) listOf("/") else emptyList()) + listOf(".", "_", "'"), mapOf(Keys.SHIFT to 1.25f, "'" to 1.75f)),
                row(0f, listOf(Keys.SYMBOLS, Keys.PASTE, Keys.SPACE, Keys.DONE), mapOf(Keys.SYMBOLS to 2f, Keys.PASTE to 2f, Keys.SPACE to 5f, Keys.DONE to 3f)),
            ))
        }

        /** The search keyboard: letters and numbers, Clear, Space and delete. */
        fun search(tag: String): KeyLayout {
            val abc = letters(tag).map { chars(it.uppercase()) }
            return KeyLayout(listOf(
                row(0f, chars(DIGITS)),
                row(0.25f, abc[0]),
                row(0.5f, abc[1]),
                row(1f, abc[2] + Keys.DELETE, mapOf(Keys.DELETE to 9.5f - abc[2].size)),
                row(0.25f, listOf(Keys.CLEAR, Keys.SPACE), mapOf(Keys.CLEAR to 3f, Keys.SPACE to 7.25f)),
            ))
        }

    }
}

/**
 * Buttons held on a keyboard. Android repeats a held button about every 50 ms, too fast for keys this small: the
 * highlight takes every other repeat, always at that pace, and stops at the edge (a new press goes round it); X deletes
 * at the same pace, then twice as fast.
 */
internal object KeyHold {
    /** The repeats deleted slowly before it speeds up: about a second and a half. */
    private const val SLOW = 24

    private var pad: Any? = null
    private var place: (() -> Pair<KeyLayout, String>?)? = null
    private var typing = 0

    /** Whether a keyboard's key has the highlight. */
    val onKeys: Boolean get() = place != null

    /** The highlight is on [pad]'s key [at]. */
    fun on(pad: Any, at: () -> Pair<KeyLayout, String>?) { this.pad = pad; place = at }

    /** It left [pad]'s keys. */
    fun off(pad: Any) { if (this.pad === pad) { this.pad = null; place = null } }

    /** Whether [repeat] (1, 2, ...) of the D-pad held towards [move] moves nothing: between two steps, or at the edge. */
    fun rests(move: KeyLayout.Move, repeat: Int): Boolean {
        val (layout, id) = place?.invoke() ?: return false
        return repeat % 2 == 0 || layout.atEdge(id, move)
    }

    /** Whether X deletes while a keyboard is open ([Deletes]). */
    val deleting: Boolean get() = typing > 0

    /** Whether [repeat] of a held X deletes one more letter. */
    fun deletes(repeat: Int): Boolean = repeat > SLOW || repeat % 2 == 1

    /** X held deletes on while this is composed and [open]. */
    @Composable
    fun Deletes(open: Boolean) {
        DisposableEffect(open) {
            if (open) typing++
            onDispose { if (open) typing-- }
        }
    }
}

/** The language Tandem shows, for [KeyLayout]. */
internal val keyTag: String get() = Lang.locale.language

/**
 * The buttons of the keyboard in use, for the details screen, which draws them along its lower edge (BottomContent) as
 * it does every screen's hints. The newest keyboard's win (one asked for over a search).
 */
internal object KeyHints {
    private class Said(val token: Any, val level: Int, val hints: @Composable RowScope.() -> Unit)
    private val shown = mutableStateListOf<Said>()

    /** The row to show: the one said nearest the player (a popup over an overlay over a page), the latest of those. */
    val row: (@Composable RowScope.() -> Unit)? get() = shown.lastOrNull { s -> shown.none { it.level > s.level } }?.hints

    /** The height, in pixels, of the lower screen's row with its margins, as last drawn ([KeysFoot]). */
    var foot by mutableIntStateOf(0)

    /** How far up, in pixels, a row taller than one line has pushed what stands over it by now ([aboveTheButtons]). */
    var raised by androidx.compose.runtime.mutableFloatStateOf(0f)

    /** How near the player a row was said. A keyboard or a popup that says its own row is always in front. */
    const val PAGE = 0
    const val OVERLAY = 1
    const val POPUP = 2
    private const val OWN = 3

    /** The library's own screen keeps its hints: it has no other screen for them, or it is the lower screen itself. */
    val here: Boolean get() = ScreenRoles.alone || ScreenRoles.libraryOnBottom

    /**
     * Everything in [content] is on the library's screen, with the details on the lower one: a button hint written in
     * it ([ButtonHint], [HintPill]) is not drawn there. The lower screen says them all in its one row, in the order
     * they were written, for as long as [open]. Nothing written: [fallback], if any. With [quiet] (the home)
     * they stand where the setting has them: here, or in the details' own row ([HomeHints]). A page's [fallback] waits
     * for the details of what is highlighted, which say more ([Details]).
     *
     * With the screens swapped the library is the lower one and draws its hints itself. Not [withDetails] (a home, a
     * system, a folder): the details above have a row for those, and the hints go there, so it is one row then too.
     * [front]: a menu or an edit page over them says its own there, in their place.
     */
    @Composable
    fun Scope(level: Int, open: Boolean = true, quiet: Boolean = false, withDetails: Boolean = quiet, front: Boolean = false, fallback: (@Composable RowScope.() -> Unit)? = null, content: @Composable () -> Unit) {
        val sink = remember(quiet) { HintSink(quiet) }
        val here = ScreenRoles.alone || !withDetails && !front && ScreenRoles.libraryOnBottom
        // The same tree either way: an app coming or going on the other screen starts nothing afresh in the page.
        androidx.compose.runtime.CompositionLocalProvider(LocalHintSink provides sink.takeUnless { if (quiet) HomeHints.withHome else here }) { content() }
        if (here || !open || quiet) return
        // What opens over it with the screens swapped says its own where it is.
        if (!front && ScreenRoles.libraryOnBottom && detailsCovered()) return
        val any = sink.said.isNotEmpty()
        if (!any && fallback == null) return
        if (!any && level == PAGE) {
            if (details > 0) return
            // The details of a page just opened come a moment after it: no other row flashes by before theirs.
            var due by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(DETAILS_MS); due = true }
            if (!due) return
        }
        val live by rememberUpdatedState(fallback)
        // What only adds a button ("Hold to move it" under a tile's menu, a tab of the System app) still says A and B.
        val whole = remember { HintSink() }
        if (fallback != null && any && sink.said.none { it.button == null || it.button == "A" || it.button == "B" }) {
            androidx.compose.runtime.CompositionLocalProvider(LocalHintSink provides whole) { HintScope.fallback() }
        }
        // As it was last said: as the popup leaves, [whole] says nothing any more while the row still fades.
        val row = if (any) sink.row(whole.said) else null
        say(level) { if (row != null) row.forEach { androidx.compose.runtime.key(it) { it.hint(this) } } else live?.invoke(this) }
    }

    /** How many details on the lower screen say the buttons themselves right now. */
    private var details by mutableIntStateOf(0)
    private const val DETAILS_MS = 300L

    /** What the lower screen shows of the highlighted item has its own row of buttons, for as long as this is there. */
    @Composable
    fun Details() = DisposableEffect(Unit) { details++; onDispose { details-- } }

    @Composable
    private fun say(level: Int, hints: @Composable RowScope.() -> Unit) {
        val token = remember { Any() }
        val live by rememberUpdatedState(hints)
        DisposableEffect(token, level) {
            shown.add(Said(token, level) { live() })
            onDispose { shown.removeAll { it.token === token } }
        }
    }

    /** [hints] on the details screen while the popup they are for is [open]; with one screen right here. */
    @Composable
    fun Show(modifier: Modifier = Modifier, open: Boolean = true, hints: @Composable RowScope.() -> Unit) {
        if (ScreenRoles.alone) {
            FitHints(modifier, hints)
            return
        }
        val token = remember { Any() }
        val live by rememberUpdatedState(hints)
        // Not while the popup animates away: its hints go as it begins to.
        if (open) DisposableEffect(token) {
            shown.add(Said(token, OWN) { live() })
            onDispose { shown.removeAll { it.token === token } }
        }
    }
}

/** The hints written inside a [KeyHints.Scope], each with the place it was written in. */
/** [quiet]: nobody reads it out (a home whose buttons the details say, or nobody). [foot]: said at the foot of the same screen, not on the lower one. */
internal class HintSink(val quiet: Boolean = false, val foot: Boolean = false) {
    class Said(val button: String?, val at: Int, val hint: @Composable RowScope.() -> Unit)

    val said = mutableStateListOf<Said>()
    private var next = 0

    /**
     * One order on every page, whenever a hint came: A, the directions, Y, X, the shoulders and sticks, B. A button said
     * twice is said once, as said last. [more]: buttons nothing here names.
     */
    fun row(more: List<Said> = emptyList()): List<Said> = (said.filter { s -> s.button == null || said.none { it.button == s.button && it.at > s.at } } + more)
        .sortedWith(compareBy({ ORDER.indexOf(it.button).let { i -> if (i >= 0) i else ORDER.size } }, { it.button == "B" }, { it.at }))

    /** [hint] goes to the lower screen's row for as long as this is on the page. [button]: the one it names, null for a whole row. */
    @Composable
    fun Say(button: String?, hint: @Composable RowScope.() -> Unit) {
        val at = remember { next++ }
        val live by rememberUpdatedState(hint)
        DisposableEffect(at, button) {
            val mine = Said(button, at) { androidx.compose.runtime.CompositionLocalProvider(LocalHintSink provides null) { live() } }
            said.add(mine)
            onDispose { said.remove(mine) }
        }
    }
}

/** What comes first in the lower screen's row; anything else follows as it was written, B at the very end. A whole row said at once (null) keeps its own order. */
private val ORDER = listOf("A", null, "✥", "◀▶", "▲▼", "L R", "Y", "X")

/** Where a button hint written here goes when it isn't drawn here ([KeyHints.Scope]); null: it is drawn where it stands. */
internal val LocalHintSink = androidx.compose.runtime.compositionLocalOf<HintSink?> { null }

/**
 * The keys of [layout], drawn and walked: the D-pad goes to the nearest key across the staggered rows and round the
 * edges, touch presses them. [target] takes the focus handed back (its id under [route], "key:g"). With [leaves] the
 * side towards what lies beside the keyboard (search results) isn't wrapped: the focus goes there. [mark] tints a key
 * that is switched on, [off] fades one that does nothing now.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun KeyPad(
    layout: KeyLayout, route: String, target: String?, modifier: Modifier = Modifier, keyHeight: Dp = 34.dp, gap: Dp = 5.dp, glow: Color = Palette.Lavender,
    leaves: Boolean = false, mark: (String) -> Boolean = { false }, off: (String) -> Boolean = { false }, onKey: (String) -> Unit,
) {
    // What lies beside the keyboard is on its right, or its left in right to left; the keys never mirror.
    val toLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val spots = remember { HashMap<String, FocusRequester>() }
    fun spot(row: Int, i: Int) = spots.getOrPut("$row:$i") { FocusRequester() }
    fun spot(id: String): FocusRequester { val r = layout.rowOf(id); return spot(r, layout.rows[r].indexOfFirst { it.id == id }) }
    // Where a walk up or down began, and the key it is on now: any other key begins a new one.
    val walk = remember { Walk() }
    val live by rememberUpdatedState(layout)
    // Asked as it is now: a key you only passed on the way out went on asking as if the keyboard still had the highlight,
    // and took it when a popup over what is beside it closed.
    val wants by rememberUpdatedState(target != null)
    DisposableEffect(walk) { onDispose { KeyHold.off(walk) } }
    LeftToRight {
        BoxWithConstraints(modifier.fillMaxWidth().onFocusChanged { if (!it.hasFocus) KeyHold.off(walk) }) {
            val unit = (maxWidth + gap) / layout.width
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                layout.rows.forEachIndexed { r, row ->
                    Box(Modifier.fillMaxWidth().height(keyHeight)) {
                        row.forEachIndexed { i, k ->
                            fun to(move: KeyLayout.Move) = spot(layout.next(k.id, move, walk.aim(layout, k.id)))
                            FocusCard(
                                Modifier.offset(x = unit * k.x).width(unit * k.w - gap).height(keyHeight)
                                    .focusProperties {
                                        val out = if (toLeft) i == 0 else i == row.size - 1
                                        if (!(leaves && toLeft && out)) left = to(KeyLayout.Move.Left)
                                        if (!(leaves && !toLeft && out)) right = to(KeyLayout.Move.Right)
                                        up = to(KeyLayout.Move.Up)
                                        down = to(KeyLayout.Move.Down)
                                    }
                                    .focusRequester(spot(r, i))
                                    .takesFocus(route, "key:${k.id}", target == "key:${k.id}") { wants },
                                glow = if (k.id == Keys.DONE) Palette.Mint else glow, shape = RoundedCornerShape(10.dp), lifts = false,
                                onFocus = {
                                    walk.on(layout, k.id)
                                    KeyHold.on(walk) { live.rows.getOrNull(r)?.getOrNull(i)?.let { live to it.id } }
                                },
                                onClick = { onKey(k.id) },
                            ) { KeyFace(Keys.face(k.id, mark(k.id)), mark(k.id), off(k.id)) }
                        }
                    }
                }
            }
        }
    }
}

/** The column a walk up or down the keys keeps, from the key it began on. */
internal class Walk {
    private var key: String? = null
    private var x: Float = 0f

    /** The place to aim for from [id]. */
    fun aim(layout: KeyLayout, id: String): Float? = if (key == id) x else layout.key(id)?.mid

    /** The highlight came to [id]: still the same walk when it is the key the column leads to. */
    fun on(layout: KeyLayout, id: String) {
        val before = key
        val keeps = before != null && layout.rowOf(before) != layout.rowOf(id) && layout.rowOf(before) >= 0 &&
            (layout.next(before, KeyLayout.Move.Up, x) == id || layout.next(before, KeyLayout.Move.Down, x) == id)
        if (!keeps) x = layout.key(id)?.mid ?: 0f
        key = id
    }
}

/** The search keyboards' width: keys a finger can hit, and room for the results beside them. */
internal val SearchKeysWidth: Dp
    @Composable get() = if (oneNarrow) 282.dp else 350.dp

/** [query] with a space after it: never a leading or a second one, they'd only make "no matches" look odd. */
internal fun spaced(query: String) = if (query.isBlank() || query.endsWith(" ")) query else "$query "

/** The keys of a search ([KeyLayout.search]) over [query], which [onQuery] gets changed; the results lie beside them. */
@Composable
internal fun SearchKeys(layout: KeyLayout, route: String, target: String?, glow: Color, query: String, leaves: Boolean = true, onQuery: (String) -> Unit) =
    KeyPad(layout, route, target, Modifier.padding(horizontal = 8.dp, vertical = 12.dp), gap = 4.dp, glow = glow, leaves = leaves) { k ->
        onQuery(when (k) {
            Keys.DELETE -> query.dropLast(1)
            Keys.CLEAR -> ""
            Keys.SPACE -> spaced(query)
            else -> query + k.lowercase()
        })
    }
