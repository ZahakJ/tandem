package io.github.zahakj.tandem.data

import android.net.Uri
import android.os.Environment
import android.util.Xml
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Imports game details from gamelist.xml files, the format ES-DE uses and Cocoon exports. Looks in:
 * - ROMs/<system>/gamelist.xml
 * - ES-DE/gamelists/<system>/gamelist.xml, on internal storage and on cards
 * - the newest Cocoon backup in ROMs/backups
 *
 * Existing Tandem data wins for text fields the user may have edited; play counts and times take the larger value.
 */
object Importer {
    private val storage = Environment.getExternalStorageDirectory()

    data class Result(val games: Int, val sources: List<String>)

    /**
     * With [firstTime] everything is brought over, favorites, hidden games and play history included. Later
     * (Settings › Play & system › Your data › Import details) only blanks are filled, so nothing the user changed in Tandem since is undone: an
     * unfavorited game stays unfavorited, a reset play history stays reset, a field typed by hand stays.
     */
    fun importAll(libraries: List<PlatformLibrary>, firstTime: Boolean = false): Result = synchronized(Taking.lock) {
        val changes = HashMap<String, (GameMeta) -> GameMeta>()
        val used = mutableListOf<String>()
        each(libraries, Taking::details) { list, from, games ->
            for ((game, entry) in games) {
                val previous = changes[game.key]
                changes[game.key] = { m -> merge(previous?.invoke(m) ?: m, entry.taken(from), firstTime) }
            }
            used += "${list.parentFile?.name}/${list.name} (${games.size})"
        }
        Store.updateAll(changes)
        Result(changes.size, used)
    }

    /** Hands [use] every game list of a [wanted] source with the library's games in it. A list is read only when its turn comes. */
    private fun each(libraries: List<PlatformLibrary>, wanted: (Taking.From) -> Boolean, use: (File, Taking.From, List<Pair<Game, Entry>>) -> Unit) {
        if (Taking.From.entries.none(wanted)) return
        val cocoonBackup = if (!wanted(Taking.From.Cocoon)) null else File(Library.romsDir, "backups").listFiles { f -> f.isDirectory && f.name.startsWith("cocoon_backup_") }
            ?.maxByOrNull { it.name }
        for (lib in libraries) {
            val files = lib.games.associateBy { it.file.name }
            val ids = (lib.platform.artIds + lib.platform.id).distinct()
            val beside = buildList {
                // Next to the games, in the ROMs folder and every other game folder tree (LibraryRoots).
                for (root in Library.roots()) lib.platform.folders.forEach { add(File(Library.folder(it, root), "gamelist.xml")) }
                lib.folders.forEach { add(File(it, "gamelist.xml")) }
            }.distinct().filter { it.isFile }.map { it to if (isCocoons(it)) Taking.From.Cocoon else Taking.From.EsDe }
            val theirs = EsDe.homes().flatMap { home -> ids.map { File(home, "gamelists/$it/gamelist.xml") to Taking.From.EsDe } }
            val backup = if (cocoonBackup == null) emptyList() else ids.map { File(cocoonBackup, "categories/metadata/$it/gamelist.xml") to Taking.From.Cocoon }
            for ((list, from) in (beside + theirs + backup).distinctBy { it.first }) {
                if (!wanted(from) || !list.isFile) continue
                val games = parse(list).mapNotNull { e -> files[e.fileName]?.let { it to e } }
                if (games.isNotEmpty()) use(list, from, games)
            }
        }
    }

    /** A list next to the games is ES-DE's kind unless it has Cocoon's own fields. */
    private fun isCocoons(list: File): Boolean = runCatching {
        list.bufferedReader().use { r -> val b = CharArray(1 shl 16); val n = r.read(b); n > 0 && "<cocoon:" in String(b, 0, n) }
    }.getOrDefault(false)

    /** One detail of a game: how to read it from a list and from Tandem's, and how to put one in Tandem's (null takes it out). */
    private class Field(val name: String, val theirs: (Entry) -> Any?, val ours: (GameMeta) -> Any?, val put: (GameMeta, Entry?) -> GameMeta)

    private val fields = listOf(
        Field(MetaField.TITLE, { it.title }, { it.title }) { m, e -> m.copy(title = e?.title) },
        Field(MetaField.DESCRIPTION, { it.description }, { it.description }) { m, e -> m.copy(description = e?.description) },
        Field(MetaField.DEVELOPER, { it.developer }, { it.developer }) { m, e -> m.copy(developer = e?.developer) },
        Field(MetaField.PUBLISHER, { it.publisher }, { it.publisher }) { m, e -> m.copy(publisher = e?.publisher) },
        Field(MetaField.YEAR, { it.year }, { it.year }) { m, e -> m.copy(year = e?.year) },
        Field(MetaField.PLAYERS, { it.players }, { it.players }) { m, e -> m.copy(players = e?.players) },
        Field(MetaField.RATING, { it.rating }, { it.rating }) { m, e -> m.copy(rating = e?.rating) },
        Field(MetaField.GENRES, { e -> e.genres.ifEmpty { null } }, { m -> m.genres.ifEmpty { null } }) { m, e -> m.copy(genres = e?.genres.orEmpty()) },
    )

    /**
     * The details, by game, that are word for word what [from]'s lists say, but none the player locked. Favorites,
     * hidden games and play history aren't among them: they are the player's own.
     */
    internal fun given(libraries: List<PlatformLibrary>, from: Taking.From): Map<String, Set<String>> {
        val out = HashMap<String, Set<String>>()
        val meta = Store.meta
        each(libraries, { it == from }) { _, _, games ->
            for ((game, e) in games) {
                val m = meta[game.key] ?: continue
                val same = fields.filter { f -> f.name !in m.lockedFields && f.ours(m).let { it != null && it == f.theirs(e) } }
                if (same.isNotEmpty()) out[game.key] = out[game.key].orEmpty() + same.map { it.name }
            }
        }
        return out
    }

    /** The pictures, by game and [MediaKind.field], that games have from [from]'s lists and that aren't to be taken now. */
    internal fun pictures(libraries: List<PlatformLibrary>, from: Taking.From): Map<String, Map<String, String>> {
        val out = HashMap<String, Map<String, String>>()
        val meta = Store.meta
        each(libraries, { it == from }) { _, _, games ->
            for ((game, e) in games) {
                val m = meta[game.key] ?: continue
                val named = listOf(MediaKind.Box to e.box, MediaKind.Hero to e.hero, MediaKind.Logo to e.logo, MediaKind.Gameplay to e.screenshot)
                    .filter { (k, p) -> p != null && k.field !in m.lockedFields && k.get(m) == p && !Taking.takes(p, from) }.associate { (k, p) -> k.field to p!! }
                if (named.isNotEmpty()) out[game.key] = out[game.key].orEmpty() + named
            }
        }
        return out
    }

    /** [m] without the details called [names], where they are still as in [old]. */
    internal fun without(m: GameMeta, names: Set<String>, old: GameMeta): GameMeta =
        fields.filter { it.name in names && it.name !in m.lockedFields && it.ours(m) == it.ours(old) }.fold(m) { acc, f -> f.put(acc, null) }

    /**
     * Puts the [noted] details back from their lists, over what stood in for them, but none the player locked. Each
     * comes from the first list that has it, as in an import. Returns what is done with, by game: a detail no list
     * has now keeps its note.
     */
    internal fun giveBack(libraries: List<PlatformLibrary>, noted: Map<Taking.From, Map<String, Set<String>>>): Map<Taking.From, Map<String, Set<String>>> {
        val changes = HashMap<String, (GameMeta) -> GameMeta>()
        val done = HashMap<Taking.From, HashMap<String, Set<String>>>()
        val concerned = libraries.filter { l -> l.games.any { g -> noted.values.any { g.key in it } } }
        each(concerned, { it in noted }) { _, from, games ->
            for ((game, e) in games) {
                val names = noted[from]?.get(game.key) ?: continue
                val given = done.getOrPut(from) { HashMap() }
                val here = fields.filter { it.name in names && it.name !in given[game.key].orEmpty() && it.theirs(e) != null }
                if (here.isEmpty()) continue
                given[game.key] = given[game.key].orEmpty() + here.map { it.name }
                val before = changes[game.key]
                changes[game.key] = { m -> here.filter { it.name !in m.lockedFields }.fold(before?.invoke(m) ?: m) { acc, f -> f.put(acc, e) } }
            }
        }
        Store.updateAll(changes)
        return done
    }

    private data class Entry(
        val fileName: String,
        val title: String?, val description: String?, val genres: List<String>, val developer: String?,
        val publisher: String?, val year: Int?, val players: String?, val rating: Float?, val favorite: Boolean,
        val hidden: Boolean, val playCount: Int, val playSeconds: Long, val lastPlayed: Long,
        val box: String?, val hero: String?, val logo: String?, val screenshot: String?,
    ) {
        /** Without the pictures the switches leave out ([Taking]). */
        fun taken(from: Taking.From): Entry {
            fun String?.wanted() = this?.takeIf { Taking.takes(it, from) }
            return copy(box = box.wanted(), hero = hero.wanted(), logo = logo.wanted(), screenshot = screenshot.wanted())
        }
    }

    private fun merge(m: GameMeta, e: Entry, firstTime: Boolean) = m.copy(
        title = m.title ?: e.title.takeIf { MetaField.TITLE !in m.lockedFields },
        description = m.description ?: e.description.takeIf { MetaField.DESCRIPTION !in m.lockedFields },
        genres = if (MetaField.GENRES in m.lockedFields) m.genres else m.genres.ifEmpty { e.genres },
        developer = m.developer ?: e.developer.takeIf { MetaField.DEVELOPER !in m.lockedFields },
        publisher = m.publisher ?: e.publisher.takeIf { MetaField.PUBLISHER !in m.lockedFields },
        year = m.year ?: e.year.takeIf { MetaField.YEAR !in m.lockedFields },
        players = m.players ?: e.players.takeIf { MetaField.PLAYERS !in m.lockedFields },
        rating = m.rating ?: e.rating.takeIf { MetaField.RATING !in m.lockedFields },
        favorite = if (firstTime) m.favorite || e.favorite else m.favorite,
        // Hiding is safe to take from any import; unhiding only ever happens in Tandem.
        hidden = m.hidden || e.hidden,
        playCount = if (firstTime) maxOf(m.playCount, e.playCount) else m.playCount,
        playSeconds = if (firstTime) maxOf(m.playSeconds, e.playSeconds) else m.playSeconds,
        lastPlayed = if (firstTime) maxOf(m.lastPlayed, e.lastPlayed) else m.lastPlayed,
        box = m.box ?: e.box.takeIf { "box" !in m.lockedFields },
        hero = m.hero ?: e.hero.takeIf { "hero" !in m.lockedFields },
        logo = m.logo ?: e.logo.takeIf { "logo" !in m.lockedFields },
        screenshot = m.screenshot ?: e.screenshot.takeIf { "screenshot" !in m.lockedFields },
    )

    private fun parse(file: File): List<Entry> = runCatching {
        val out = mutableListOf<Entry>()
        file.inputStream().use { input ->
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(input, null)
            var fields: MutableMap<String, String>? = null
            var tag: String? = null
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                when (p.eventType) {
                    XmlPullParser.START_TAG -> if (p.name == "game") fields = HashMap() else tag = p.name
                    XmlPullParser.TEXT -> {
                        val f = fields; val t = tag
                        if (f != null && t != null && p.text.isNotBlank()) f[t] = (f[t] ?: "") + p.text
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.name == "game") fields?.let { f -> toEntry(f, file.parentFile!!)?.let(out::add) }.also { fields = null }
                        tag = null
                    }
                }
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun toEntry(f: Map<String, String>, dir: File): Entry? {
        val path = f["path"]?.trim() ?: return null
        fun art(vararg keys: String) = keys.firstNotNullOfOrNull { k -> f[k]?.trim()?.let { resolve(it, dir) } }
        return Entry(
            fileName = path.substringAfterLast('/'),
            title = (f["cocoon:title"] ?: f["name"])?.trim(),
            description = f["desc"]?.trim(),
            genres = f["genre"]?.split(';', ',', '/')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            developer = f["developer"]?.trim(),
            publisher = f["publisher"]?.trim(),
            year = f["releasedate"]?.take(4)?.toIntOrNull(),
            players = f["players"]?.trim(),
            rating = f["rating"]?.toFloatOrNull(),
            favorite = f["favorite"]?.trim() == "true",
            hidden = f["hidden"]?.trim() == "true",
            playCount = f["playcount"]?.trim()?.toIntOrNull() ?: 0,
            // Cocoon stores play time in minutes.
            playSeconds = (f["cocoon:playtime"]?.trim()?.toLongOrNull() ?: 0L) * 60,
            lastPlayed = f["lastplayed"]?.trim()?.let(::esDate) ?: 0L,
            box = art("cocoon:boxartlocal", "image", "thumbnail"),
            hero = art("cocoon:herolocal", "fanart"),
            logo = art("cocoon:logolocal", "marquee"),
            screenshot = art("cocoon:screenshotgameplaylocal", "cocoon:screenshottitlelocal", "screenshot"),
        )
    }

    /** Turns "./media/x.png", "~/x.png", absolute paths and externalstorage document links into existing file paths. */
    private fun resolve(value: String, dir: File): String? {
        val file = when {
            value.startsWith("content://") -> {
                val docId = Uri.parse(value).lastPathSegment ?: return null
                if (!docId.startsWith("primary:")) return null
                File(storage, docId.removePrefix("primary:"))
            }
            value.startsWith("~/") -> File(storage, value.removePrefix("~/"))
            value.startsWith("/") -> File(value)
            else -> File(dir, value.removePrefix("./"))
        }
        return file.takeIf { it.isFile }?.path
    }

    private fun esDate(s: String): Long? =
        runCatching { SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).parse(s)?.time }.getOrNull()
}
