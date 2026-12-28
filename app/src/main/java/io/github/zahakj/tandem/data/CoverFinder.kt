package io.github.zahakj.tandem.data

import android.content.Context
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Privacy
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * One picture of one game from the artwork sources the player uses, by the rules a scrape goes by: their order, region
 * and accounts, a pace each is fine with, and nothing asked about a hidden game. Nothing is written but the note that
 * no source had it ([ScrapeMarks]). For games on the PC (remote/PcCovers.kt), once the player said yes to that.
 */
internal object CoverFinder {
    private class Set(val settings: ScrapeSettings, val sources: RunSources, val found: MutableMap<String, LbGame>, val at: Long)

    @Volatile private var set: Set? = null

    /** The sources that would be asked, in order: the ones that are on, set up and have covers. */
    fun sources(): List<ScrapeSource> = ScrapeConfig.settings.active.filter { MediaKind.Box in it.kinds && (it != ScrapeSource.LaunchBox || LaunchBoxDb.info != null) }

    /** Not while there is no network, or only one that is paid for by its size. */
    fun ready(ctx: Context): Boolean = sources().isNotEmpty() && LaunchBoxDb.online(ctx) && !LaunchBoxDb.metered(ctx)

    /** [game]'s picture as a source sent it, or null when none has one. Blocking. */
    fun find(ctx: Context, game: Game, kind: MediaKind): ByteArray? {
        if (Privacy.isHidden(game) || ScrapeMarks.missed(ScrapeMarks.key(game), kind)) return null
        val s = current(ctx)
        if (ScrapeSource.LaunchBox in s.sources.order && game.key !in s.found) runCatching { LaunchBoxDb.index()?.find(RunSources.launchBoxQueries(listOf(game)))?.let(s.found::putAll) }
        return find(game, kind, s.settings.coverStyle, s.sources) { LaunchBoxDb.online(ctx) }
    }

    /** The same from [sources]; that none has one is remembered when the handheld is [online]. */
    internal fun find(game: Game, kind: MediaKind, style: CoverStyle, sources: RunSources, online: () -> Boolean): ByteArray? {
        // A Switch game is known by its case, as elsewhere in the library.
        val kinds = if (kind == MediaKind.Box && style == CoverStyle.Any && !sources.inOrder(kind) && Packaging.casesFirst(game.platform.id)) listOf(MediaKind.Front, MediaKind.Box) else listOf(kind)
        var data: ByteArray? = null
        var offered = false
        var unsure = false
        runBlocking {
            val hits = HashMap<ScrapeSource, Hit?>()
            suspend fun hit(src: ScrapeSource) = if (src in hits) hits[src] else sources.lookup(src, game, kinds, soundbite = false).also { hits[src] = it }
            for (k in kinds) {
                // A hack's own picture from any source before its original's.
                suspend fun look(own: HackName?): Boolean {
                    fun ofHack(h: Hit?) = h?.takeIf { own?.isOriginal(it.title) != true }
                    // The style asked for comes before the order, as in a scrape.
                    if (k == MediaKind.Box && style != CoverStyle.Any && ScrapeSource.SteamGridDb in sources.order) {
                        data = ofHack(hit(ScrapeSource.SteamGridDb))?.media?.invoke(k).orEmpty().filter { it.styled }.take(2)
                            .firstNotNullOfOrNull { art -> runCatching { Net.bytes(art.url, maxBytes = 16 shl 20) }.getOrNull() }
                        if (data != null) return true
                    }
                    val search = ArtSearch(
                        sources.orderFor(k, game),
                        offer = { src -> ofHack(hit(src))?.media?.invoke(k).orEmpty() },
                        fetch = { _, art -> runCatching { Net.bytes(art.url, maxBytes = 16 shl 20) }.getOrNull()?.let { b -> data = b; HERE } },
                        preferred = sources.promoted(k, game),
                        inOrder = sources.inOrder(k),
                    )
                    val got = search.run()
                    offered = offered || search.offered
                    unsure = unsure || sources.unsure(search.asked, game, k)
                    return got != null
                }
                if (sources.hackOf(game)?.let { look(it) } == true || look(null)) break
            }
        }
        if (data == null && !offered && !unsure && online()) ScrapeMarks.miss(ScrapeMarks.key(game), kind)
        return data
    }

    /** The sources, signed in once and again when their settings change or after an hour. */
    @Synchronized private fun current(ctx: Context): Set {
        val cfg = ScrapeConfig.settings
        val now = android.os.SystemClock.elapsedRealtime()
        set?.let { if (it.settings == cfg && now - it.at < 3_600_000) return it }
        val order = sources()
        val o = ScrapeOptions(setOf(MediaKind.Box, MediaKind.Front, MediaKind.Hero), false, ScrapeMode.Missing, cfg.regionPref, cfg.languageChain, sources = order, orders = cfg.chosenOrders, coverStyle = if (ScrapeSource.SteamGridDb in order) cfg.coverStyle else CoverStyle.Any)
        var threads = 1
        val ss = if (ScrapeSource.ScreenScraper !in order) null else runCatching { ScreenScraper(cfg).also { threads = it.signIn() } }.getOrNull()
        val igdb = if (ScrapeSource.Igdb !in order) null else runCatching { Igdb(cfg.igdbClientId, cfg.igdbSecret).also { it.signIn() } }.getOrNull()
        val found = ConcurrentHashMap<String, LbGame>()
        val s = RunSources(
            order, o, Libretro(ctx.cacheDir, o.languages), ss, threads, found,
            iidb = if (ScrapeSource.Iidb in order) runCatching { IidbKey.client() }.getOrNull() else null,
            igdb = igdb, sgdb = if (ScrapeSource.SteamGridDb in order) SteamGridDb(cfg.sgdbKey) else null, hltb = null, note = {},
        )
        return Set(cfg, s, found, now).also { set = it }
    }

    /** [ArtSearch] wants a file for what it got; the picture itself stays in memory. */
    private val HERE = File("")
}
