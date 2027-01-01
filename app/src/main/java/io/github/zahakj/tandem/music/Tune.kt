package io.github.zahakj.tandem.music

import kotlinx.serialization.Serializable

/** What a song's file says about itself. Null or 0: it doesn't say. */
data class Tags(
    val title: String? = null, val artist: String? = null, val album: String? = null, val albumArtist: String? = null,
    val track: Int = 0, val disc: Int = 0, val year: Int = 0, val ms: Long = 0,
)

/** One song on the handheld: the file [name] in the folder [dir], and what it says about itself. */
class Tune(val dir: String, val name: String, val size: Long, val changed: Long, val tags: Tags) {
    val path: String get() = "$dir/$name"
    val title: String get() = tags.title ?: name.substringBeforeLast('.')
    val artist: String get() = tags.artist ?: tags.albumArtist.orEmpty()
    val ms: Long get() = tags.ms
}

/**
 * A song as favorites, the place and later lists remember it: by its file, and by what it is called for when the file
 * was moved or renamed ([Shelf.find]).
 */
@Serializable
data class TuneRef(val path: String, val title: String = "", val artist: String = "", val album: String = "", val ms: Long = 0) {
    companion object { fun of(t: Tune) = TuneRef(t.path, t.title, t.artist, t.tags.album.orEmpty(), t.ms) }
}

/** An album: its songs in order. [key] stays the same as long as its name and artist (or its folder) do. */
class Record(val key: String, val title: String, val artist: String, val year: Int, val tunes: List<Tune>) {
    val ms: Long get() = tunes.sumOf { it.ms }
}

/** Every song and album, worked out once from the index. Immutable, so any thread may read it. */
class Shelf(tunes: List<Tune>) {
    /** The one album of each folder that has just one: a song there that names no album belongs to it. */
    private val only: Map<String, String> = HashMap<String, String?>().apply {
        for (t in tunes) if (!t.tags.album.isNullOrEmpty()) { val k = keyOf(t); val h = home(t.dir); this[h] = if (h !in this || this[h] == k) k else null }
    }.mapNotNull { (h, k) -> k?.let { h to it } }.toMap()
    val records: List<Record> = tunes.groupBy(::albumOf).map { (key, list) -> record(key, list) }
        .sortedWith(compareBy<Record, String>(Names) { sortName(it.title) }.thenBy { sortName(it.artist) }.thenBy { it.key })
    val tunes: List<Tune> = tunes.sortedWith(compareBy<Tune, String>(Names) { sortName(it.title) }.thenBy { sortName(it.artist) }.thenBy { it.path })
    private val byKey = records.associateBy { it.key }
    private val byPath = HashMap<String, Tune>(tunes.size * 2).apply { for (t in tunes) put(t.path, t) }
    private val byName by lazy { tunes.groupBy { it.title.lowercase() } }

    fun record(key: String): Record? = byKey[key]
    fun tune(path: String): Tune? = byPath[path]
    fun recordOf(t: Tune): Record? = byKey[albumOf(t)]
    private fun albumOf(t: Tune): String = (if (t.tags.album.isNullOrEmpty()) only[home(t.dir)] else null) ?: keyOf(t)

    /** The song [ref] means: its file, or the one song that is called the same and lasts as long. */
    fun find(ref: TuneRef): Tune? = byPath[ref.path] ?: byName[ref.title.lowercase()].orEmpty().filter {
        it.artist.equals(ref.artist, true) && it.tags.album.orEmpty().equals(ref.album, true) && kotlin.math.abs(it.ms - ref.ms) < 2_000
    }.singleOrNull()

    companion object {
        val EMPTY = Shelf(emptyList())
        /**
         * "CD 1", "disc-02": a folder that is one disc of an album. Asked twice for every song, and by hand: Android's Regex
         * keeps some 4 KB outside the Java heap for each question until the next collection, 30 MB for 5,000 songs, in
         * pieces so small that much of it never went back.
         */
        internal fun isDisc(name: String): Boolean {
            val word = DISCS.firstOrNull { name.startsWith(it, ignoreCase = true) } ?: return false
            var i = word.length
            while (i < name.length && name[i] in " _.-") i++
            return name.length - i in 1..2 && (i until name.length).all { name[it].isDigit() }
        }
        private val DISCS = listOf("cd", "disc", "disk")

        /** The folder an album lies in: discs kept apart ("CD 1", "Disc 2") are one album. */
        fun home(dir: String): String = if (isDisc(dir.substringAfterLast('/'))) dir.substringBeforeLast('/') else dir

        /**
         * Songs of one album: the same album by the same album artist, wherever they lie. Without an album artist, the
         * same album in the same folder, so a collection of many artists stays whole and two "Greatest Hits" stay two.
         */
        fun keyOf(t: Tune): String {
            val album = t.tags.album?.lowercase().orEmpty()
            val by = t.tags.albumArtist?.lowercase()
            return if (by != null && album.isNotEmpty()) "a:$by\n$album" else "f:${home(t.dir)}\n$album"
        }

        private fun record(key: String, list: List<Tune>): Record {
            val first = list.firstOrNull { !it.tags.album.isNullOrEmpty() } ?: list.first()
            val artists = list.mapTo(LinkedHashSet()) { it.artist }.filter { it.isNotEmpty() }
            return Record(
                key, first.tags.album ?: home(first.dir).substringAfterLast('/'),
                // Many artists and nobody named for the whole: no name rather than a wrong one.
                list.firstNotNullOfOrNull { it.tags.albumArtist } ?: artists.singleOrNull().orEmpty(),
                list.maxOf { it.tags.year },
                list.sortedWith(compareBy<Tune> { discOf(it) }.thenBy { if (it.tags.track > 0) it.tags.track else Int.MAX_VALUE }.thenComparing({ it.name }, Names)),
            )
        }

        private fun discOf(t: Tune): Int = t.tags.disc.takeIf { it > 0 }
            ?: t.dir.substringAfterLast('/').takeIf { isDisc(it) }?.takeLastWhile { it.isDigit() }?.toIntOrNull() ?: 1

        /** "The Lanterns" stands under L. */
        fun sortName(s: String): String = s.lowercase().removePrefix("the ").trim()
    }
}

/**
 * Names as people number them: "2 Rain" before "10 Snow". Only 0 to 9 count as numbers: other digits stand elsewhere among
 * the letters, and taking both for numbers made an order that went in a circle, which sorting answers with a crash.
 */
object Names : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0; var j = 0
        while (i < a.length && j < b.length) {
            if (a[i] in '0'..'9' && b[j] in '0'..'9') {
                val x = a.drop(i).takeWhile { it in '0'..'9' }; val y = b.drop(j).takeWhile { it in '0'..'9' }
                val m = x.trimStart('0'); val n = y.trimStart('0')
                val c = if (m.length != n.length) m.length - n.length else m.compareTo(n)
                if (c != 0) return c
                i += x.length; j += y.length
            } else {
                val c = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (c != 0) return c
                i++; j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
