package io.github.zahakj.tandem.data

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * What earlier scrapes learned about a game's pictures, so Fill in what's missing doesn't ask again every run:
 * a kind no source had ([missed], for a while: sources gain art), and a picture already fetched again at today's
 * sizes ([checked]: one that comes back the same size isn't asked for again). Redo everything ignores both.
 * And a picture chosen while a source that might have had a better one couldn't be reached ([unsure]): looked for again,
 * so what a game ends with doesn't hang on which source answered that day.
 * One file per game and kind; the file's time is when it was learned.
 */
internal object ScrapeMarks {
    private val missLifetime = TimeUnit.DAYS.toMillis(14)
    @Volatile private var dir: File? = null

    fun init(filesDir: File) { dir = File(filesDir, "scrape-marks") }

    /**
     * What a game's marks go by: its key, and for an arcade game the names it is looked up by, so what no source had
     * under a set's short name is asked for again under its title.
     */
    fun key(g: io.github.zahakj.tandem.Game): String = ArcadeNames.of(g)?.let { n -> g.key + "\n" + (n.names + n.parents).joinToString("\n") } ?: g.key

    private fun file(gameKey: String, kind: MediaKind, what: String): File? = dir?.let { File(it, "${digest(gameKey)}.${kind.name}.$what") }

    /** No source had [kind] for [gameKey] lately. */
    fun missed(gameKey: String, kind: MediaKind): Boolean {
        return fresh(file(gameKey, kind, "miss"))
    }

    private fun fresh(f: File?): Boolean = f != null && f.isFile && System.currentTimeMillis() - f.lastModified() in 0 until missLifetime

    fun miss(gameKey: String, kind: MediaKind) = touch(file(gameKey, kind, "miss"))

    /** [source] had nothing by a hack's own name ([HackName]) lately: only the usual names are asked for again. */
    fun hackMissed(gameKey: String, source: ScrapeSource): Boolean = fresh(hackFile(gameKey, source))

    fun missHack(gameKey: String, source: ScrapeSource) = touch(hackFile(gameKey, source))

    private fun hackFile(gameKey: String, source: ScrapeSource): File? = dir?.let { File(it, "${digest(gameKey)}.${source.name}.hackmiss") }

    fun found(gameKey: String, kind: MediaKind) { file(gameKey, kind, "miss")?.delete() }

    /** [picture] (the game's [kind]) was fetched again since it was saved: it's as sharp as the sources have it. */
    fun checked(gameKey: String, kind: MediaKind, picture: File): Boolean {
        val f = file(gameKey, kind, "sharp") ?: return false
        return f.isFile && f.lastModified() >= picture.lastModified()
    }

    fun check(gameKey: String, kind: MediaKind) = touch(file(gameKey, kind, "sharp"))

    /**
     * [picture] (the game's [kind]) was chosen without an answer from every source asked for it. Not for a picture that
     * came later, nor after [UNSURE_TRIES] scrapes: a source that never answers doesn't keep a library scraping.
     */
    fun unsure(gameKey: String, kind: MediaKind, picture: File): Boolean {
        val f = file(gameKey, kind, "unsure") ?: return false
        // Memory cards keep times in steps of two seconds.
        return f.isFile && f.lastModified() >= picture.lastModified() - 2_000 && tries(f) < UNSURE_TRIES
    }

    fun doubt(gameKey: String, kind: MediaKind) {
        val f = file(gameKey, kind, "unsure") ?: return
        touch(f, (if (f.isFile) tries(f) + 1 else 0).toString())
    }

    /**
     * [picture] (the game's [kind]) is what the sources gave under [choices] (an order, a style: [ScrapeOptions.choices]):
     * Redo covers leaves it alone until the choices change or another picture is there.
     */
    fun chosen(gameKey: String, kind: MediaKind, picture: File, choices: String): Boolean {
        val f = file(gameKey, kind, "choice") ?: return false
        return f.isFile && f.lastModified() >= picture.lastModified() - 2_000 && runCatching { f.readText() }.getOrNull() == choices
    }

    fun choose(gameKey: String, kind: MediaKind, choices: String) = touch(file(gameKey, kind, "choice"), choices)

    /** Every source answered. */
    fun settle(gameKey: String, kind: MediaKind) { file(gameKey, kind, "unsure")?.delete() }

    private fun tries(f: File): Int = runCatching { f.readText().trim().toInt() }.getOrDefault(0)

    private const val UNSURE_TRIES = 3

    private fun touch(f: File?, text: String = "") {
        if (f == null) return
        // A failed write only means asking again next time.
        runCatching {
            f.parentFile?.mkdirs()
            f.writeText(text)
            f.setLastModified(System.currentTimeMillis())
        }
    }

    private fun digest(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
