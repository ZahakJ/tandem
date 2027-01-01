package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * A status the player made ("Dropped"). A game has it by [id] in [GameMeta.status], like a built-in one; the id is
 * random, never shown and never used again. [icon] and [tint] are names from [OwnStatus.ICONS] and
 * [OwnStatus.COLORS], so a theme gives the colour its own shade; one Tandem doesn't know reads as the first. A
 * colour of the player's own is kept in [tint] as #RRGGBB ([OwnStatus.custom]).
 */
@Serializable
data class OwnStatus(override val id: String, val name: String, val icon: String = "", @SerialName("color") val tint: String = "") : PlayStatus {
    override val label: String get() = name

    /** The player's own words, so Tandem can't tell: neither finished nor waiting to be played. */
    override val beaten: Boolean get() = false

    companion object {
        const val PREFIX = "own:"
        const val MAX = 12
        const val NAME_MAX = 24

        /** The icons offered, each a character the fonts draw plainly (never as a coloured emoji). */
        val ICONS: List<Pair<String, String>> = listOf(
            "diamond" to "◆", "cross" to "✕", "crown" to "♛", "heart" to "♡", "flag" to "⚑", "moon" to "☾",
            "note" to "♪", "flower" to "✿", "again" to "↻", "circle" to "●", "triangle" to "▲", "plus" to "✚",
        )
        val COLORS: List<String> = listOf("peach", "butter", "mint", "sky", "lavender", "muted")

        /** [tint] as a colour of the player's own (#RRGGBB, upper case), or null: a named one, or nothing Tandem knows. */
        fun custom(tint: String): String? = tint.takeIf { Regex("#[0-9A-Fa-f]{6}").matches(it) }?.uppercase()

        fun newId(): String = PREFIX + java.util.UUID.randomUUID().toString().replace("-", "")

        /** [text] as a name: one line, no hidden direction marks, single spaces, at most [NAME_MAX] characters. */
        fun tidy(text: String): String {
            val s = text.filterNot { it.category == CharCategory.FORMAT && it != '\u200c' && it != '\u200d' }
                .replace(Regex("""\s+"""), " ").trim()
            return if (s.codePointCount(0, s.length) <= NAME_MAX) s else s.substring(0, s.offsetByCodePoints(0, NAME_MAX)).trim()
        }
    }
}

/**
 * Where in a game the player says they are, in their own [words] ("Chapter 5"); [way] is how far along that is, 0..1, if
 * they placed it, and [at] when they said so.
 */
@Serializable
data class OwnMark(val words: String, val way: Float? = null, val at: Long = 0) {
    val mark: HowFar.Mark get() = HowFar.Mark(words, way)

    /**
     * The mark after this one, "Chapter 6" after "Chapter 5", "6 of 12" after "5 of 12", in the same digits; null when
     * there is no number to count on. A place on the way goes along with the number, once a few chapters say how long one is.
     */
    fun next(): OwnMark? {
        val all = Regex("""\p{Nd}+""").findAll(words).filter { it.value.length <= 4 }.toList()
        val m = all.dropLast(1).lastOrNull()?.takeIf { OF.matches(words.substring(it.range.last + 1, all.last().range.first)) } ?: all.lastOrNull() ?: return null
        val n = m.value.map { Character.digit(it, 10) }.fold(0) { a, d -> a * 10 + d }
        val zero = m.value[0] - Character.digit(m.value[0], 10)
        val more = (n + 1).toString().map { zero + (it - '0') }.joinToString("")
        val said = words.replaceRange(m.range, more)
        if (said.codePointCount(0, said.length) > WORDS_MAX) return null
        return OwnMark(said, way?.let { if (n < 3) it else (it * (n + 1) / n).coerceAtMost(MOST) })
    }

    companion object {
        /** What stands between a number and how many there are: "5/12", "5 of 12". */
        private val OF = Regex("""\s*(/|of|de|sur|von|di|من)\s*""", RegexOption.IGNORE_CASE) // tx-ok: read, never shown

        const val WORDS_MAX = 40
        /** As far as a place goes: the end is for the status Finished to say. */
        const val MOST = 0.95f

        /** [text] as a mark's words: one line, single spaces, at most [WORDS_MAX] characters. */
        fun tidy(text: String): String = text.replace(Regex("""\s+"""), " ").trim().let { if (it.codePointCount(0, it.length) <= WORDS_MAX) it else it.substring(0, it.offsetByCodePoints(0, WORDS_MAX)).trim() }
    }
}

/** What is wrong with a status's name. */
enum class NameTrouble { Empty, Taken }

/**
 * What the player says about their games in their own words: their statuses, and by a game's key their rating of it, in
 * half stars (1..10), and their mark of how far they are ([OwnMark]). Kept apart from library.json: a Tandem that doesn't know them leaves this file alone, while it
 * would drop an unknown field of a game's details the next time it writes them.
 */
@Serializable
data class OwnData(val statuses: List<OwnStatus> = emptyList(), val ratings: Map<String, Int> = emptyMap(), val marks: Map<String, OwnMark> = emptyMap()) {
    fun status(id: String?): OwnStatus? = if (id == null) null else statuses.firstOrNull { it.id == id }

    /** Half stars (1..10), or null. */
    fun rating(key: String): Int? = ratings[key]?.takeIf { it in 1..MAX_HALVES }

    /** Why [name] can't be [id]'s (null: a new one's) name, or null when it can. [builtIn] are the built-in statuses' names. */
    fun trouble(name: String, id: String?, builtIn: List<String>): NameTrouble? {
        val n = OwnStatus.tidy(name)
        return when {
            n.isEmpty() -> NameTrouble.Empty
            (statuses.filter { it.id != id }.map { it.name } + builtIn).any { it.equals(n, ignoreCase = true) } -> NameTrouble.Taken
            else -> null
        }
    }

    /** With [s] added at the end, or in place of the one with its id; unchanged when there is no room for another. */
    fun with(s: OwnStatus): OwnData = when {
        statuses.any { it.id == s.id } -> copy(statuses = statuses.map { if (it.id == s.id) s else it })
        statuses.size >= OwnStatus.MAX -> this
        else -> copy(statuses = statuses + s)
    }

    fun without(id: String): OwnData = copy(statuses = statuses.filter { it.id != id })

    /** With [key] rated [halves] half stars; null or 0 takes the rating away. */
    fun rated(key: String, halves: Int?): OwnData =
        if (halves == null || halves <= 0) copy(ratings = ratings - key) else copy(ratings = ratings + (key to halves.coerceAtMost(MAX_HALVES)))

    /** With [key] marked; null, or a mark without words, takes it away. */
    fun marked(key: String, mark: OwnMark?): OwnData {
        val words = OwnMark.tidy(mark?.words.orEmpty())
        return if (mark == null || words.isEmpty()) copy(marks = marks - key) else copy(marks = marks + (key to mark.copy(words = words, way = mark.way?.coerceIn(0f, OwnMark.MOST))))
    }

    /** Games that became one ([to], old key to new): the game's own rating and mark win, else the first of its parts'. */
    fun rekeyed(to: Map<String, String>): OwnData {
        fun <T> Map<String, T>.moved(): Map<String, T> {
            if (to.keys.none { it in this }) return this
            val out = LinkedHashMap(this)
            for ((old, new) in to) out.remove(old)?.let { if (new !in out) out[new] = it }
            return out
        }
        val r = ratings.moved(); val m = marks.moved()
        return if (r === ratings && m === marks) this else copy(ratings = r, marks = m)
    }

    companion object {
        const val MAX_HALVES = 10
    }
}

/** `own.json` in the app's files folder ([OwnData]); in Tandem's backups with the game data, and nowhere else. */
object OwnStore {
    const val FILE = "own.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = SafeSave.writer()
    private var dir: File? = null
    /** own.json is there, could not be read and could not be copied either: it is moved aside before anything is written. */
    @Volatile private var owed = false

    var data by mutableStateOf(OwnData())
        private set

    @Synchronized fun init(ctx: Context) {
        if (dir == null) initIn(ctx.applicationContext.filesDir)
    }

    /** [init] with the files folder itself (tests). */
    internal fun initIn(d: File) { dir = d; reload() }

    /** Reads own.json again (after a restore). Blocking. */
    fun reload() {
        val d = dir ?: return
        val read = SafeJson.load<OwnData>(File(d, FILE), json)
        synchronized(this) { data = read.value ?: OwnData(); owed = !read.kept }
    }

    fun update(change: (OwnData) -> OwnData) {
        Stores.app?.let(::init)
        val (before, now) = synchronized(this) { data.let { b -> b to change(b).also { data = it } } }
        if (now == before) return
        val d = dir ?: return
        val file = File(d, FILE)
        writer.execute {
            SafeSave.keep(file, writer) {
                val text = encode(now)
                SafeSave.whole(file, ready = { if (owed) { check(SafeJson.setAside(file)) { "$FILE can't be set aside" }; owed = false } }) { it.writeText(text) }
            }
        }
    }

    /** Waits for every write asked for so far (tests). */
    internal fun flush() { writer.submit {}.get() }

    fun encode(d: OwnData): String = json.encodeToString(d)

    fun decode(text: String): OwnData = json.decodeFromString(text)

    /** How many games have status [id]. */
    fun gamesWith(id: String): Int = Store.meta.values.count { it.status == id }

    /** Deletes the player's status [id]; the games that had it have none after. */
    fun deleteStatus(id: String) {
        val had = Store.meta.filterValues { it.status == id }.keys
        Store.updateAll(had.associateWith { { m: GameMeta -> if (m.status == id) m.copy(status = null, statusAt = 0) else m } })
        update { it.without(id) }
    }

    fun rate(key: String, halves: Int?) = update { it.rated(key, halves) }

    fun mark(key: String, mark: OwnMark?) = update { it.marked(key, mark) }
}
