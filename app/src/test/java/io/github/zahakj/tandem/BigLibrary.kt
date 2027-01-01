package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TimeToBeat
import java.io.File

/** A made-up library as large as the largest: 16,000 games in 62 systems, with pictures of every kind and their details. */
internal object BigLibrary {
    private val a = listOf("Moon", "Harbour", "Lantern", "Kite", "Glass", "Echo", "Paper", "Signal", "Velvet", "Marble", "Drift", "Orchard", "Comet", "Willow")
    private val kinds = listOf("covers" to "png", "fanart" to "jpg", "marquees" to "png", "screenshots" to "png", "titlescreens" to "png", "videos" to "mp4")

    fun name(n: Int) = "${a[n % 14]} ${a[n / 14 % 14]} $n - The ${a[n * 5 % 14]} of ${a[n * 3 % 14]} (USA)"

    /** Writes the files (empty but for their names, or [picture] by ending, the same file under every name) under the ROMs folder and says which systems have how many. */
    fun write(platforms: List<Platform>, games: Int = 16_000, picture: Map<String, File> = emptyMap()): Map<Platform, Int> {
        val some = platforms.filter { it.source == null && it.extensions.isNotEmpty() && it.folders.any { f -> !f.startsWith("/") } }.take(62)
        // A few hold most of it, many hold a handful.
        val weights = some.indices.map { 1.0 / (it + 2) }
        val counts = weights.map { maxOf(5, (games * it / weights.sum()).toInt()) }
        val out = LinkedHashMap<Platform, Int>()
        some.forEachIndexed { i, p ->
            out[p] = counts[i]
            val dir = File(Library.romsDir, p.folders.first { !it.startsWith("/") }).apply { mkdirs() }
            val art = kinds.map { (k, x) -> File(Library.romsDir, "downloaded_media/${p.artIds.first()}/$k").apply { mkdirs() } to x }
            repeat(counts[i]) { n ->
                File(dir, "${name(n)}.${ext(p)}").createNewFile()
                for ((d, x) in art) File(d, "${name(n)}.$x").let { f -> picture[x]?.let { java.nio.file.Files.createLink(f.toPath(), it.toPath()) } ?: f.createNewFile() }
            }
        }
        return out
    }

    private fun ext(p: Platform) = p.extensions.first()

    private val story = "The harbour has been dark since the lantern went out, and only the kite maker's youngest remembers the way through the drift. "

    /** The details a scrape with every source leaves, read from a file as a start reads them: no two share a word. */
    fun details(libs: List<PlatformLibrary>) {
        Store.updateAll(libs.flatMap { l -> l.games }.mapIndexed { i, g ->
            fun art(k: String, x: String) = "${Library.romsDir.path}/downloaded_media/${g.platform.artIds.first()}/$k/${g.stem}.$x"
            g.key to { m: GameMeta -> m.copy(
                title = "${g.fileTitle} ", description = (story.repeat(5) + i).take(500 + i % 300), genres = listOf(String(charArrayOf('A', 'c', 't')) + i % 9),
                developer = "Maker ${i % 400}", publisher = "House ${i % 200}", year = 1980 + i % 40, players = "1-${i % 4}", rating = i % 10 / 10f,
                box = art("covers", "png"), hero = art("fanart", "jpg"), logo = art("marquees", "png"), screenshot = art("screenshots", "png"),
                titleScreen = art("titlescreens", "png"), video = art("videos", "mp4"), timeToBeat = TimeToBeat(3600, 7200, 9000), firstSeen = 1_700_000_000_000 + i,
                coverUrl = "https://example.com/covers/${g.platform.id}/$i.png",
            ) }
        }.toMap())
    }
}
