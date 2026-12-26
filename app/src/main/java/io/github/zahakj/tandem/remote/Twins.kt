package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder
import io.github.zahakj.tandem.NupFiles
import io.github.zahakj.tandem.PlatformLibrary
import java.text.Normalizer

/**
 * Which games are one and the same though their files are named or packed differently: "Some_Game_[0100…].nup" on the
 * PC is the "Some Game" on this device. Within a system, the same title ID says so, or the same name once tags and
 * punctuation are gone. A name alone isn't enough when the tags say it is another game: another region, another disc, a
 * demo or a hack. Pure.
 */
object Twins {
    private val TAG = Regex("""[(\[]([^)\]]*)[)\]]""")
    private val MARKS = Regex("\\p{M}+")
    private val NOT_WORDS = Regex("[^\\p{L}\\p{N}]+")
    private val REGIONS = setOf("usa", "us", "europe", "eu", "japan", "jp", "world", "australia", "asia", "korea", "china", "taiwan", "brazil", "france", "germany", "spain", "italy", "uk", "canada", "netherlands", "sweden", "russia")
    private val APART = Regex("""\b(disc|disk|cd|side|part|demo|kiosk|beta|proto(type)?|sample|preview|hack|translat\w*|unl|pirate|aftermarket)\b.*""")

    /** What a game answers to. */
    private class Name(stem: String, titleId: String?) {
        constructor(g: Game) : this(g.stem, g.titleId?.takeIf { it.isNotBlank() } ?: NupFiles.idInName(g.file.name))
        val id: String? = titleId?.uppercase()
        val key: String = fold(GameFinder.cleanTitle(stem))
        private val tags = TAG.findAll(stem).flatMap { it.groupValues[1].lowercase().split(',') }.map { it.trim() }.toList()
        private val regions = tags.filterTo(HashSet()) { it in REGIONS }
        private val apart = tags.mapNotNullTo(HashSet()) { APART.find(it)?.value }

        fun same(o: Name): Boolean {
            if (id != null && o.id != null) return id == o.id
            return key.isNotEmpty() && key == o.key && apart == o.apart && (regions.isEmpty() || o.regions.isEmpty() || "world" in regions || "world" in o.regions || regions.any { it in o.regions })
        }
    }

    /** Whether two file names without their endings name the same game. */
    fun alike(a: String, b: String): Boolean = Name(a, null).same(Name(b, null))

    private fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase().replace(NOT_WORDS, " ").trim()

    /** The PC's games that are one of [here]'s: the PC's path to the key here. A game of the same key needs no telling. */
    fun of(here: List<PlatformLibrary>, pc: Map<String, List<Game>>): Map<String, String> {
        val out = HashMap<String, String>()
        for (lib in here) {
            val there = pc[lib.platform.id].orEmpty()
            val mine = lib.games.filter { it.remote == null }
            if (there.isEmpty() || mine.isEmpty()) continue
            val keys = mine.mapTo(HashSet()) { it.key }
            val names = mine.map { it to Name(it) }
            val byKey = names.groupBy { it.second.key }
            val byId = names.filter { it.second.id != null }.associateBy { it.second.id }
            for (g in there) {
                if (g.key in keys) continue
                val n = Name(g)
                val twin = byId[n.id].takeIf { n.id != null } ?: byKey[n.key]?.firstOrNull { it.second.same(n) } ?: continue
                out[g.remote!!.path] = twin.first.key
            }
        }
        return out
    }

    /**
     * [games] of one system without second copies of a file: the same game at the same size, kept in two places on the
     * PC. The one named for the game itself is kept, not the one with a tag. Copies of different sizes may be different
     * versions, so both stay.
     */
    fun once(games: List<Game>): List<Game> {
        val sizes = games.groupBy { it.remote?.size ?: -1L }
        val gone = HashSet<String>()
        for ((size, l) in sizes) {
            if (size <= 0 || l.size < 2) continue
            val kept = ArrayList<Name>()
            for (g in l.sortedBy { it.stem.length }) { val n = Name(g); if (kept.any { it.same(n) }) gone += g.key else kept += n }
        }
        return if (gone.isEmpty()) games else games.filter { it.key !in gone }
    }
}
