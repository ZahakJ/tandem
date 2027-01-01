package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Privacy

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/** Game details from one source; anything may be missing. */
data class Details(
    val name: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val developer: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val players: String? = null,
    val rating: Float? = null,
    val time: TimeToBeat? = null,
) {
    fun has(t: MetaType): Boolean = when (t) {
        MetaType.Name -> name != null
        MetaType.Description -> !description.isNullOrBlank()
        MetaType.Genres -> genres.isNotEmpty()
        MetaType.Credits -> developer != null || publisher != null
        MetaType.Year -> year != null
        MetaType.Players -> players != null
        MetaType.Rating -> rating != null
        MetaType.TimeToBeat -> time?.any == true
    }

    /** These details with [t] taken from [other]. */
    fun with(t: MetaType, other: Details): Details = when (t) {
        MetaType.Name -> copy(name = other.name)
        MetaType.Description -> copy(description = other.description)
        MetaType.Genres -> copy(genres = other.genres)
        MetaType.Credits -> copy(developer = other.developer, publisher = other.publisher)
        MetaType.Year -> copy(year = other.year)
        MetaType.Players -> copy(players = other.players)
        MetaType.Rating -> copy(rating = other.rating)
        MetaType.TimeToBeat -> copy(time = other.time)
    }
}

/** What one source found for one game: its details, and picture/clip addresses per kind (best first). */
class Hit(
    val details: Details,
    val soundbites: List<String> = emptyList(),
    val soundbiteMissing: Boolean = false,
    /** The covers to look through for one of a shape, best first; the ordinary ones unless the source can ask for more. */
    val covers: (suspend (CoverShape) -> List<RankedUrl>)? = null,
    /** What the source calls the game it found; null when it doesn't say. */
    val title: String? = details.name,
    /** The game's number at IGDB, for its times ([RunSources.times]); 0 for none. */
    val igdbId: Int = 0,
    val media: suspend (MediaKind) -> List<RankedUrl>,
) {
    suspend fun covers(shape: CoverShape): List<RankedUrl> = covers?.invoke(shape) ?: media(MediaKind.Box)
}

/**
 * [types] from the sources in [order], each from the first that has it. For a hack ([own]) the sources that have the
 * hack itself come first; those that know its original then say what the two share, which is never the name nor the
 * text. When no source has the hack, all of it comes as for any other game.
 */
internal suspend fun detailsFrom(order: List<ScrapeSource>, types: Collection<MetaType>, own: HackName?, took: (MetaType, ScrapeSource) -> Unit = { _, _ -> }, hitOf: suspend (ScrapeSource) -> Hit?): Details {
    var details = Details()
    val filled = HashSet<MetaType>()
    var hackKnown = false
    suspend fun fill(hack: HackName?, types: Collection<MetaType>) {
        for (s in order) {
            if (types.all { it in filled }) break
            val want = types.filter { it !in filled && it in s.details }
            if (want.isEmpty()) continue
            val h = hitOf(s) ?: continue
            if (hack != null) {
                // A source that doesn't say what it found hasn't said that it has the hack.
                if (h.title == null || hack.isOriginal(h.title)) continue
                hackKnown = true
            }
            for (t in want) if (h.details.has(t)) { details = details.with(t, h.details); filled += t; took(t, s) }
        }
    }
    own?.let { fill(it, types) }
    fill(null, if (hackKnown) types.filter { it != MetaType.Name && it != MetaType.Description } else types)
    return details
}

fun SsGame.toDetails() = Details(name, description, genres, developer, publisher, year, players, rating)

fun LbGame.toDetails() = Details(name, overview, genres.take(3), developer, publisher, year, players, rating)

fun IgdbGame.toDetails() = Details(name, summary, genres, developer, publisher, year, players, rating)

/** LaunchBox pictures for a kind, best first, each with how close its region is to [region]. */
fun LbGame.ranked(k: MediaKind, region: Region): List<RankedUrl> = when (k) {
    MediaKind.Box -> LbIndex.ranked(this, listOf(LbArt.BoxFront, LbArt.BoxRebuilt, LbArt.BoxFanart), region)
    MediaKind.Hero -> LbIndex.ranked(this, listOf(LbArt.Background), region)
    MediaKind.Logo -> LbIndex.ranked(this, listOf(LbArt.Logo), region)
    MediaKind.Title -> LbIndex.ranked(this, listOf(LbArt.Title), region)
    MediaKind.Gameplay -> LbIndex.ranked(this, listOf(LbArt.Gameplay), region)
    MediaKind.Video -> emptyList()
    // Only scans of the real box ("Box - Front"), not rebuilt or fan-made fronts, and its spine.
    MediaKind.Front -> LbIndex.ranked(this, listOf(LbArt.BoxFront), region)
    MediaKind.Spine -> LbIndex.ranked(this, listOf(LbArt.BoxSpine), region)
}.map { (img, rank) -> RankedUrl(img.url, rank, img.region) } +
    if (k == MediaKind.Video) listOfNotNull(video?.replace("movie_max.", "movie480.")?.let { RankedUrl(it, RegionChain.of(region).neutral, "video") }) else emptyList()

/** LaunchBox's covers to look through for one of a shape: the two nearest regions' fronts, a rebuilt one and a fan-made one. */
fun LbGame.shaped(region: Region): List<RankedUrl> = listOf(LbArt.BoxFront to 2, LbArt.BoxRebuilt to 1, LbArt.BoxFanart to 1)
    .flatMap { (art, n) -> LbIndex.ranked(this, listOf(art), region).take(n) }.map { (img, rank) -> RankedUrl(img.url, rank, img.region) }

/** LaunchBox picture addresses for a kind, best first. */
fun LbGame.urls(k: MediaKind, region: Region): List<String> = ranked(k, region).map { it.url }

fun IgdbGame.urls(k: MediaKind): List<String> = when (k) {
    MediaKind.Box -> listOfNotNull(cover?.let { IgdbGame.image(it, IgdbGame.COVER) })
    MediaKind.Hero -> artworks.take(3).map { IgdbGame.image(it, "1080p") }
    MediaKind.Gameplay -> screenshots.take(3).map { IgdbGame.image(it, "1080p") }
    else -> emptyList()
}

/**
 * The sources of one scrape run, each with its own pace, and switched off for the rest of the run when it says
 * so ([SourceDown]). [note] tells the user why.
 */
internal class RunSources(
    val order: List<ScrapeSource>,
    private val options: ScrapeOptions,
    private val libretro: Libretro,
    ss: ScreenScraper?,
    ssThreads: Int,
    private val launchBox: Map<String, LbGame>,
    private val iidb: IidbClient?,
    igdb: Igdb?,
    sgdb: SteamGridDb?,
    hltb: Hltb?,
    private val note: (String) -> Unit,
    /** Sources that are set up but couldn't be reached when the run began. */
    unreachable: Set<ScrapeSource> = emptySet(),
    private val retryAfter: Long = 1_000,
) {
    /** False for a source that has nothing of [game]'s system anyway. */
    private fun known(src: ScrapeSource, game: Game): Boolean = when (src) {
        ScrapeSource.ScreenScraper -> ScrapeSystems.screenScraper(game) != null
        ScrapeSource.LaunchBox -> ScrapeSystems.launchBox(game) != null
        else -> true
    }

    @Volatile private var ss = ss
    @Volatile private var igdb = igdb
    @Volatile private var sgdb = sgdb
    @Volatile private var hltb = hltb
    private val iidbGate = Semaphore(1)
    private val ssGate = Semaphore(ssThreads.coerceAtLeast(1))
    private val igdbGate = Semaphore(2)
    private val sgdbGate = Semaphore(2)
    private val hltbGate = Semaphore(1)
    private val down = ConcurrentHashMap.newKeySet<ScrapeSource>()

    /** Sources that stopped (or never began) answering for a reason that passes ([passing]). */
    private val away = ConcurrentHashMap.newKeySet<ScrapeSource>().apply { addAll(unreachable) }
    private val failures = ConcurrentHashMap.newKeySet<Triple<ScrapeSource, String, MediaKind?>>()

    /** [src] didn't answer about [game]'s [kind] (null: about the game at all) for a reason that passes. */
    fun failed(src: ScrapeSource, game: Game, kind: MediaKind?) { failures += Triple(src, game.key, kind) }

    /**
     * True when one of [asked] couldn't be asked about [game]'s [kind] just now, so another picture may have won: what
     * is found is kept but looked for again, and nothing found isn't remembered as nothing there.
     */
    fun unsure(asked: Collection<ScrapeSource>, game: Game, kind: MediaKind): Boolean = asked.any { s ->
        (s in away && known(s, game)) || Triple(s, game.key, null) in failures || Triple(s, game.key, kind) in failures
    }

    /** True when the player decided the order for [kind]: the first source with a picture wins ([ArtSearch]). */
    fun inOrder(kind: MediaKind): Boolean = kind in options.orders

    /** Sources to try for [kind] on [game]: in the player's own order, else SteamGridDB first for PC and Switch heroes and logos. */
    fun orderFor(kind: MediaKind, game: Game): List<ScrapeSource> {
        options.orders[kind]?.let { return it.filter(order::contains) }
        val list = order.filter { kind in it.kinds }
        val first = promoted(kind, game) ?: return list
        return listOf(first) + (list - first)
    }

    /**
     * The source [orderFor] puts first for [kind] whatever the user's order, because it covers that kind best for the
     * game's system; null when the user's order stands. Its picture is taken as found ([ArtSearch]).
     */
    fun promoted(kind: MediaKind, game: Game): ScrapeSource? = ScrapeSource.SteamGridDb.takeIf {
        kind !in options.orders && (kind == MediaKind.Hero || kind == MediaKind.Logo) && it in order && kind in it.kinds && ScrapeSystems.prefersSteamGridDb(game.systemIds)
    }

    private suspend fun <T> guarded(src: ScrapeSource, gate: Semaphore?, pause: Long, game: Game, kind: MediaKind?, block: () -> T): T? {
        if (src in down) return null
        suspend fun ask(): T = if (gate == null) runInterruptible { block() } else gate.withPermit { runInterruptible { block() }.also { if (pause > 0) delay(pause) } }
        return try {
            try { ask() } catch (e: java.io.IOException) {
                // A hiccup gets a second try. No connection at all doesn't, nor a limit the source's own code waited for.
                if (!passing(e) || e is java.net.UnknownHostException || (e as? HttpError)?.code == 429) throw e
                delay(retryAfter)
                ask()
            }
        } catch (e: SourceDown) {
            if (e.passing) away += src
            if (down.add(src)) note(e.message ?: "${src.label} stopped answering")
            null
        } catch (e: Exception) {
            rethrowCancel(e)
            // One failed lookup isn't worth stopping for; the other sources still get a try.
            if (passing(e)) failed(src, game, kind)
            null
        }
    }

    /** IGDB's times for the games [ids], in one request; empty when it doesn't answer. */
    suspend fun times(ids: List<Int>): Map<Int, TimeToBeat> {
        val i = igdb ?: return emptyMap()
        if (ids.isEmpty() || ScrapeSource.Igdb in down) return emptyMap()
        return try {
            igdbGate.withPermit { runInterruptible { i.times(ids) }.also { delay(260) } }
        } catch (e: SourceDown) {
            if (down.add(ScrapeSource.Igdb)) note(e.message ?: "${ScrapeSource.Igdb.label} stopped answering")
            emptyMap()
        } catch (e: Exception) {
            rethrowCancel(e)
            emptyMap()
        }
    }

    /** The name to search [game] by: the one typed for this run (Search by another name…), else its title. */
    fun nameOf(game: Game): String = options.searchName?.takeIf { it.isNotBlank() } ?: game.searchTitle

    /** [nameOf], and unless one was typed what to try after it ([searchTitles]). */
    private fun namesOf(game: Game, found: String?): List<String> =
        options.searchName?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: game.searchTitles(found)

    /** [game]'s own name when it is a hack, unless a name was typed for this run. */
    fun hackOf(game: Game): HackName? = if (options.searchName.isNullOrBlank()) HackName.of(game) else null

    /**
     * True when [src] is really asked about [game] in this run: it is set up and covers the game's system. Libretro
     * and LaunchBox only know the systems they list; the others search by name.
     */
    fun covers(src: ScrapeSource, game: Game): Boolean = when (src) {
        ScrapeSource.ScreenScraper -> ss != null && ScrapeSystems.screenScraper(game) != null
        ScrapeSource.LaunchBox -> ScrapeSystems.launchBox(game) != null && LaunchBoxDb.info != null
        ScrapeSource.Iidb -> iidb != null
        ScrapeSource.Igdb -> igdb != null
        ScrapeSource.SteamGridDb -> sgdb != null
        ScrapeSource.Libretro -> ScrapeSystems.libretro(game) != null
        ScrapeSource.Hltb -> hltb != null
    }

    /** Looks [game] up in [src]. Null when the source isn't there or doesn't know the game. [found]: the name another source gave it in this run. */
    suspend fun lookup(src: ScrapeSource, game: Game, kinds: List<MediaKind>, soundbite: Boolean, found: String? = null): Hit? {
        if (Privacy.isHidden(game)) return null
        val region = options.region
        val chain = RegionChain.of(region)
        val names = namesOf(game, found)
        val own = hackOf(game)
        val mark = ScrapeMarks.key(game)
        val hack = if (own != null && options.mode != ScrapeMode.Refresh && ScrapeMarks.hackMissed(mark, src)) own.askedBefore() else own
        /* Only an answer says that a source hasn't the hack: a failed one throws before this, and one not asked for it says nothing. */
        fun <T : Any> T?.noted(name: (T) -> String?): T? = also { t -> if (own != null && hack === own && (t == null || own.isOriginal(name(t)))) ScrapeMarks.missHack(mark, src) }
        /* Sources that say nothing about a picture's region rank it as World's. */
        fun neutral(urls: List<String>) = urls.map { RankedUrl(it, chain.neutral, "") }
        return when (src) {
            ScrapeSource.Iidb -> {
                val client = iidb ?: return null
                val slots = IidbClient.supported.filterKeys { it in kinds }
                val requested = slots.values + if (soundbite) listOf(IidbClient.SOUNDBITE_SLOT) else emptyList()
                val result = guarded(src, iidbGate, 0, game, null) {
                    var none: kotlinx.serialization.json.JsonObject? = null
                    byNames(names, { n ->
                        val answer = client.resolve(n, game.platform.title, IidbClient.requestRegion(region), requested)
                        answer.takeIf(IidbClient::matched) ?: null.also { none = none ?: answer }
                    }) ?: none
                } ?: return null
                val art = IidbClient.parseArtwork(result, slots)
                val clips = if (soundbite) IidbClient.assetUrls(result, IidbClient.SOUNDBITE_SLOT) else emptyList()
                val missingClip = soundbite && IidbClient.soundbiteMissing(result)
                if (art.values.none { it.isNotEmpty() } && clips.isEmpty() && !missingClip) return null
                Hit(Details(), clips, missingClip) { kind -> neutral(art[kind].orEmpty()) }
            }
            ScrapeSource.ScreenScraper -> {
                val s = ss ?: return null
                val info = guarded(src, ssGate, 300, game, null) {
                    // Stay polite: ScreenScraper is run by volunteers.
                    s.lookup(game, if (ScrapeSystems.screenScraper(game) != null) Hashes.of(game.file) else null, options.languages, region, names, hack).noted { it.name }
                } ?: return null
                val covers: suspend (CoverShape) -> List<RankedUrl> = { ScreenScraper.candidates(info, MediaKind.Box, region).take(3).map { RankedUrl(it.url, it.rank ?: chain.neutral, it.note) } }
                Hit(info.toDetails(), covers = covers) { k -> listOfNotNull(ScreenScraper.pick(info, k, region)?.let { RankedUrl(it.url, ScreenScraper.rankOf(it.region, chain), it.region) }) }
            }
            ScrapeSource.LaunchBox -> launchBox[game.key]?.let { lb -> Hit(lb.toDetails(), covers = { lb.shaped(region) }) { k -> lb.ranked(k, region) } }
            ScrapeSource.Igdb -> {
                val i = igdb ?: return null
                val g = guarded(src, igdbGate, 260, game, null) { i.find(names, game, hack).noted { it.name } } ?: return null
                Hit(g.toDetails(), igdbId = g.id) { k -> neutral(g.urls(k)) }
            }
            ScrapeSource.SteamGridDb -> {
                val s = sgdb ?: return null
                val (id, title) = guarded(src, sgdbGate, 0, game, null) { s.find(names, hack).noted { it.second } } ?: return null
                // The covers can be asked for more than once: for their style, their shape and then as they come.
                val answers = HashMap<Pair<MediaKind, CoverShape>, List<RankedUrl>>()
                suspend fun pictures(k: MediaKind, only: CoverShape) = answers[k to only]
                    ?: guarded(src, sgdbGate, 0, game, k) { s.candidates(id, k, options.languages, ScrapeSystems.portraitBox(game.systemIds), only, options.coverStyle) }
                        ?.map { RankedUrl(it.url, chain.neutral, "", it.languageRank, it.width, it.height, it.styled) }
                        ?.also { answers[k to only] = it }.orEmpty()
                Hit(Details(), title = title, covers = { pictures(MediaKind.Box, it) }) { k -> pictures(k, CoverShape.Box) }
            }
            ScrapeSource.Libretro -> {
                suspend fun best(k: MediaKind) = listOfNotNull(guarded(src, null, 0, game, k) { libretro.findRanked(game, k, region) })
                    .also { if (libretro.unread(game, k)) failed(src, game, k) }
                val covers: suspend (CoverShape) -> List<RankedUrl> = {
                    guarded(src, null, 0, game, MediaKind.Box) { libretro.candidates(game, MediaKind.Box, region) }.orEmpty().take(3)
                        .map { RankedUrl(it.url, it.rank ?: chain.neutral, it.note, it.languageRank) }.ifEmpty { best(MediaKind.Box) }
                }
                // Its pictures are named after the released games.
                Hit(Details(), title = game.searchTitle, covers = covers) { k -> if (!libretro.supports(k)) emptyList() else best(k) }
            }
            ScrapeSource.Hltb -> {
                val h = hltb ?: return null
                val g = guarded(src, hltbGate, 700, game, null) { h.search(nameOf(game)) } ?: return null
                Hit(Details(time = g.time)) { emptyList() }
            }
        }
    }

    companion object {
        /** LaunchBox queries for [games]: [name] when one was typed, their titles, file titles and cleaned file names. */
        fun launchBoxQueries(games: List<Game>, name: String? = null): List<LbQuery> = games.filter { !Privacy.isHidden(it) }.mapNotNull { g ->
            val typed = name?.takeIf { it.isNotBlank() }
            lbQuery(g, (listOfNotNull(typed) + g.lookupNames).distinct(), hack = if (typed == null) HackName.of(g) else null)
        }
    }
}
