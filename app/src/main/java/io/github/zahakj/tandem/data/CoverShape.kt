package io.github.zahakj.tandem.data

import androidx.annotation.StringRes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import java.io.File

/**
 * The shape of cover the player likes ([ScrapeSettings.coverShape], and a system's own [SystemConfig.coverShape]).
 * With [Square] or [Tall] every source is asked for that shape first, in the player's order ([ShapeSearch]); only when
 * none has it is the cover chosen as with [Box]. A picture is never stretched or cut to a shape.
 */
enum class CoverShape(@StringRes private val labelRes: Int, private val from: Float, private val to: Float) {
    /** Whatever shape the game's box has. */
    Box(R.string.scrape_shape_box, 0f, Float.MAX_VALUE),
    /** 1:1, with room for a scan a little off. */
    Square(R.string.scrape_shape_square, 0.93f, 1.075f),
    /** From a slim 1:2 to 4:5: DVD and Switch cases, 2:3 grids. */
    Tall(R.string.scrape_shape_tall, 0.5f, 0.8f);

    val label: String get() = Tx.s(labelRes)

    /** True when a picture of [w] x [h] px has this shape; false when its size isn't known. */
    fun fits(w: Int, h: Int): Boolean = w > 0 && h > 0 && w.toFloat() / h in from..to

    companion object {
        /** A name as saved, or null for none (or one from a newer Tandem). */
        fun of(name: String?): CoverShape? = entries.firstOrNull { it.name == name }

        /** The shape in use for [platformId]: its own, else the one for every system. */
        fun forSystem(platformId: String): CoverShape = of(SystemPrefs.config(platformId).coverShape) ?: ScrapeConfig.settings.coverShape

        /** The choices systems made for themselves, by system. */
        fun ofSystems(data: SystemsData = SystemPrefs.data): Map<String, CoverShape> =
            data.systems.mapNotNull { (id, c) -> of(c.coverShape)?.let { id to it } }.toMap()
    }
}

/**
 * Finds a game's cover in one [shape]: each source in the player's order offers its covers ([offer]), and the first of
 * that shape is saved. The region doesn't decide between sources here (few square covers name one); inside a source its
 * own order, region and language first, stands. A picture whose size its source doesn't tell is opened to see
 * ([open]), at most [PER_SOURCE] of each.
 */
internal class ShapeSearch<P : Any>(
    private val sources: List<ScrapeSource>,
    private val shape: CoverShape,
    private val offer: suspend (ScrapeSource) -> List<RankedUrl>,
    /** Downloads a picture; null when it didn't come. */
    private val open: suspend (ScrapeSource, RankedUrl) -> P?,
    private val sizeOf: (P) -> Pair<Int, Int>?,
    private val save: suspend (ScrapeSource, RankedUrl, P) -> File?,
    private val trace: ScrapeTrace = NoScrapeTrace,
    private val label: String = "",
) {
    /** The sources asked. */
    val asked = LinkedHashSet<ScrapeSource>()

    /** True once any source listed a cover, whatever its shape. */
    var offered = false
        private set

    suspend fun run(): ArtSearch.Found? {
        for (s in sources) {
            asked += s
            val arts = offer(s)
            if (arts.isNotEmpty()) offered = true
            for (art in arts.distinctBy { it.url }.filter { it.width == 0 || shape.fits(it.width, it.height) }.take(PER_SOURCE)) {
                val picture = open(s, art) ?: continue
                val (w, h) = sizeOf(picture) ?: continue
                if (!shape.fits(w, h)) { trace.line("$label: ${s.name} ${TraceUrl.of(art.url)} is $w x $h, not ${shape.name}"); continue }
                save(s, art, picture)?.let {
                    trace.line("$label: chose ${s.name} ${TraceUrl.of(art.url)}: the first ${shape.name} cover, the sources after it are not asked")
                    return ArtSearch.Found(s, art, it)
                }
            }
        }
        trace.line("$label: no ${shape.name} cover")
        return null
    }

    companion object {
        const val PER_SOURCE = 4
    }
}
