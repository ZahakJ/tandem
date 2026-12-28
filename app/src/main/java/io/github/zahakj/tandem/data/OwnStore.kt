package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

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

/** What is wrong with a status's name. */
enum class NameTrouble { Empty, Taken }

/**
 * What the player says about their games in their own words: their statuses, and their rating of each game by its key,
 * in half stars (1..10). Kept apart from library.json: a Tandem that doesn't know them leaves this file alone, while it
 * would drop an unknown field of a game's details the next time it writes them.
 */
@Serializable
data class OwnData(val statuses: List<OwnStatus> = emptyList(), val ratings: Map<String, Int> = emptyMap()) {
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

    /** Games that became one ([to], old key to new): the game's own rating wins, else the first of its parts'. */
    fun rekeyed(to: Map<String, String>): OwnData {
        if (to.keys.none { it in ratings }) return this
        val out = LinkedHashMap(ratings)
        for ((old, new) in to) out.remove(old)?.let { if (new !in out) out[new] = it }
        return copy(ratings = out)
    }

    companion object {
        const val MAX_HALVES = 10
    }
}

/** `own.json` in the app's files folder ([OwnData]); in Tandem's backups with the game data, and nowhere else. */
object OwnStore {
    const val FILE = "own.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor()
    private var dir: File? = null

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
        val read = SafeJson.read<OwnData>(File(d, FILE), json) { OwnData() }
        synchronized(this) { data = read }
    }

    fun update(change: (OwnData) -> OwnData) {
        Stores.app?.let(::init)
        val (before, now) = synchronized(this) { data.let { b -> b to change(b).also { data = it } } }
        if (now == before) return
        val d = dir ?: return
        writer.execute { save(d, encode(now)) }
    }

    /** A write that fails (a full card) keeps the old file; the next change tries again. */
    private fun save(d: File, text: String) {
        val tmp = File(d, "$FILE.tmp")
        runCatching {
            tmp.writeText(text)
            if (!tmp.renameTo(File(d, FILE))) tmp.delete()
        }.onFailure { e ->
            runCatching { tmp.delete() }
            runCatching { android.util.Log.w("Tandem", "Could not save $FILE", e) }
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
}
