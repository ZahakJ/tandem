package io.github.zahakj.tandem.data

import android.content.Context
import android.util.Log
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import java.io.BufferedReader
import java.io.File

/**
 * The real titles of arcade games, whose files carry short set names: "mslug.zip" is Metal Slug - Super Vehicle-001.
 *
 * Two lists give them, each a line per set (set, parent set, title, version):
 * - LaunchBox's, kept beside its games index when that is downloaded (`launchbox/arcade.tsv`, LaunchBoxDb);
 * - Tandem's own small one (`assets/arcade-names.tsv`, made by tools/arcade-names.py), for everyone else and offline.
 * LaunchBox's wins where both know a set. MAME renames sets, and collections made for an older one keep the old names:
 * a set in neither list is looked up by the name it has today (`assets/arcade-old-names.tsv`, tools/arcade-old-names.py),
 * after the name as it is, since some old names mean another game now. A set still unknown keeps its file's name:
 * nothing is guessed. The names only
 * replace what the file's name gave ([Game.fileTitle]): a title the player set, or a gamelist's, always shows instead.
 *
 * Both lists are read line by line and only the library's own sets are kept, in memory and in a small file in the
 * cache folder, so the next start reads neither list.
 */
object ArcadeNames {
    /** What one set is called. */
    class Name(
        val set: String,
        /** The title as shown, without its version ("(World 920513)") and without a second regional name after a slash. */
        val title: String,
        val version: String,
        /** Another set is its parent (a region, a revision, a bootleg of it). */
        val clone: Boolean,
        /** What the game is looked up by, best first: its whole title with the version, without it, each regional name. */
        val names: List<String>,
        /** The parent's names, asked only when none of its own finds anything. */
        val parents: List<String>,
        /** Part of a machine (a sound chip's program), not a game. */
        val part: Boolean,
    )

    /** A line of either list. */
    internal class Row(val parent: String, val title: String, val version: String) {
        val part: Boolean get() = version == PART
    }

    /** What stands in LaunchBox's list instead of a version for a device's set. */
    const val PART = "*"

    /** The systems whose files are arcade sets, by any of the names a system goes by. */
    private val SYSTEMS = setOf(
        "arcade", "mame", "mame-advmame", "mame-mame4all", "hbmame", "fbneo", "fba", "fbn", "cps", "cps1", "cps2", "cps3", "neogeo",
        "naomi", "naomi2", "naomigd", "atomiswave", "model2", "model3", "stv", "cave", "hikaru",
    )

    /** Sets that are a machine's own programs, needed beside its games by the emulator: never games themselves. */
    internal val FIRMWARE = setOf(
        // Neo Geo, PGM, Super Kaneko Nova, DECO Cassette, Konami GX, Jaleco MegaSystem 32 and other boards
        "neogeo", "neocdz", "pgm", "pgm2", "skns", "decocass", "konamigx", "isgsm", "midssio", "nmk004", "ym2608", "ym2413", "cchip",
        "bubsys", "atarisy1", "hng64", "crysbios", "galgbios", "cedmag", "macsbios", "maxaflex", "sfcbox", "shtzone", "nss", "playch10",
        "megaplay", "megatech", "aleck64", "alg_bios", "ar_bios", "gq863", "sys573", "iteagle", "taitofx1", "taitogn", "tps", "psarc95",
        "acpsx", "atpsx", "cpzn1", "cpzn2", "cvs", "k007232", "qsound", "qsound_hle", "namcoc69", "namcoc70", "namcoc75", "namcoc76",
        "coh1000a", "coh1000c", "coh1000t", "coh1000w", "coh1001l", "coh1002e", "coh1002m", "coh1002v", "coh3002c", "coh3002t",
        // Sega's: NAOMI, NAOMI 2 and their GD-ROMs, Atomiswave, Hikaru, ST-V, Model 1's boards, Triforce, Chihiro, Lindbergh
        "naomi", "naomi2", "naomigd", "awbios", "hod2bios", "f355bios", "f355dlx", "airlbios", "segasp", "hikaru", "stvbios", "systemy2",
        "model1io", "model1io2", "triforce", "chihiro", "lindbios",
    )

    private const val LAUNCHBOX = "arcade.tsv"
    private const val FORMAT = "2"

    private var app: Context? = null
    /** The bundled list, and the folders of LaunchBox's and of what was found before; the tests hand their own. */
    internal var bundled: () -> BufferedReader? = { app?.assets?.open("arcade-names.tsv")?.bufferedReader() }
    /** Names sets had in older versions of MAME, each with today's. */
    internal var oldNames: () -> BufferedReader? = { app?.assets?.open("arcade-old-names.tsv")?.bufferedReader() }
    internal var launchBoxDir: File? = null
    internal var cacheDir: File? = null

    /** Every set asked for so far, and its name (null: in neither list), for the lists as they were at [stamp]. */
    @Volatile private var known: Map<String, Name?> = emptyMap()
    @Volatile private var stamp: String? = null
    /** The lists the library on show was named by. */
    private var shown: String? = null

    /** Files of the library that are no games ([FIRMWARE]), by key: a PC that has them too is told they are here. */
    @Volatile var left: Map<String, Game> = emptyMap()
        private set

    fun init(ctx: Context) {
        if (app != null) return
        launchBoxDir = File(ctx.filesDir, "launchbox")
        cacheDir = ctx.cacheDir
        app = ctx.applicationContext
    }

    /** Whether the files of [p] are arcade sets. */
    fun applies(p: Platform): Boolean = p.source == null && (p.id.lowercase() in SYSTEMS || p.artIds.any { it.lowercase() in SYSTEMS } || p.aliases.any { it in SYSTEMS })

    /** What [g]'s set is called; null for a game of another system, or a set in neither list. Never reads anything. */
    fun of(g: Game): Name? = if (known.isEmpty() || !applies(g.platform)) null else known[g.stem.lowercase()]

    /** Whether LaunchBox's list is on the device. */
    val fromLaunchBox: Boolean get() = launchBoxDir?.let { File(it, LAUNCHBOX).isFile } == true

    /** Whether the library has sets in neither list, which LaunchBox's may know once it is downloaded. */
    val unnamed: Boolean get() = known.any { it.value == null && it.key !in FIRMWARE && ' ' !in it.key }

    /**
     * [libs] with every arcade game under its title, and without the machines' own programs. Off the main thread. With
     * [quick] this is the library a start shows first, read from what was kept; [again]: the same one, with the PC's games in it.
     */
    fun library(libs: List<PlatformLibrary>, quick: Boolean, again: Boolean = false): List<PlatformLibrary> {
        if (!again) left = emptyMap()
        if (libs.none { applies(it.platform) }) return libs
        prepare(libs.filter { applies(it.platform) }.flatMap { l -> l.games.map { it.stem } })
        // Lists that came since the library on show was named count as a changed folder: the home takes the new names.
        synchronized(this) {
            if (!quick && shown != null && shown != stamp) ScanCache.bump()
            shown = stamp
        }
        val gone = HashMap<String, Game>()
        val out = libs.mapNotNull { lib ->
            if (!applies(lib.platform)) return@mapNotNull lib
            val games = named(lib.games).filter { g -> !(isPart(g) && !touched(g)).also { if (it && g.remote == null) gone[g.key] = g } }
            if (games.isEmpty()) null else PlatformLibrary(lib.platform, games, lib.art, lib.folders)
        }
        left = left + gone
        return out
    }

    /** [games], one system's, under their titles. Two sets of the same title are told apart by their versions. */
    fun titled(games: List<Game>): List<Game> {
        if (games.none { applies(it.platform) }) return games
        prepare(games.map { it.stem })
        return named(games)
    }

    private fun named(games: List<Game>): List<Game> {
        val names = games.map(::of)
        val sharing = names.filterNotNull().distinctBy { it.set }.groupBy { it.title.lowercase() }
        val titles = HashMap<String, String>()
        for (sets in sharing.values) {
            // The original keeps the plain title; its versions say which they are. Two that say the same add the set's name.
            val plain = sets.singleOrNull() ?: sets.singleOrNull { !it.clone }
            val told = sets.associateWith { if (it === plain || it.version.isEmpty()) it.title else "${it.title} ${it.version}" }
            val twice = told.values.groupingBy { it.lowercase() }.eachCount()
            for ((n, t) in told) titles[n.set] = if (n === plain || twice[t.lowercase()] == 1) t else "$t (${n.set})"
        }
        return games.mapIndexed { i, g -> names[i]?.let { n -> titles[n.set] }?.takeIf { it != g.fileTitle }?.let { g.copy(fileTitle = it) } ?: g }
    }

    private fun isPart(g: Game): Boolean = g.stem.lowercase() in FIRMWARE || of(g)?.part == true

    /** The player did something with it: it stays, whatever it is. */
    private fun touched(g: Game): Boolean {
        val m = Store.get(g.key)
        return m.favorite || m.hidden || m.playCount > 0 || m.playSeconds > 0 || m.lastPlayed > 0 || m.lockedFields.isNotEmpty() ||
            m.emulator != null || m.launch != null || m.screen != null || m.companion != null || m.companionApp != null || m.status != null ||
            m.perf != null || m.manual != null || m.topArt != null || m.bottomArt != null || OwnStore.data.rating(g.key) != null
    }

    /** LaunchBox's list was downloaded, or deleted: the names are read again, and the library shows them after a scan. */
    fun renewed() {
        prepare(emptyList())
        val ctx = app ?: return
        if (known.isNotEmpty()) android.os.Handler(android.os.Looper.getMainLooper()).post { io.github.zahakj.tandem.ui.LibraryScan.request(ctx, announce = false, onlyIfChanged = true) }
    }

    /** Looks up those of [stems] not known yet, and everything again when a list changed. */
    @Synchronized private fun prepare(stems: List<String>) {
        val now = stampNow()
        if (stamp == null && known.isEmpty()) restore(now)
        val fresh = stems.mapTo(LinkedHashSet()) { it.lowercase() }
        if (stamp == now) { fresh.removeAll(known.keys); if (fresh.isEmpty()) return }
        // Sets asked for before, which this library may not have (the PC's), are kept known.
        val asked = if (stamp == now) fresh else fresh + known.keys
        val found = lookUp(asked)
        known = if (stamp == now) known + found else found
        stamp = now
        keep()
    }

    /** Forgets everything, for a test. */
    @Synchronized internal fun forget() { known = emptyMap(); stamp = null; shown = null; left = emptyMap() }

    /** Which lists there are now; another answer than before means other names. */
    internal fun stampNow(): String {
        val own = listOf(bundled, oldNames).joinToString(" ") { list -> runCatching { list()?.use { it.readLine() } }.getOrNull().orEmpty() }
        val lb = launchBoxDir?.let { File(it, LAUNCHBOX) }?.takeIf { it.isFile }
        return "$FORMAT $own ${lb?.lastModified() ?: 0} ${lb?.length() ?: 0}".replace('\n', ' ')
    }

    private fun lookUp(sets: Set<String>): Map<String, Name?> {
        if (sets.isEmpty()) return emptyMap()
        val lb = rows(sets) { launchBoxDir?.let { File(it, LAUNCHBOX) }?.takeIf { it.isFile }?.bufferedReader() }
        val own = rows(sets, bundled)
        val now = today(sets.filterTo(HashSet()) { it !in lb && it !in own })
        if (now.isEmpty()) return sets.associateWith { name(it, listOf(lb, own)) }
        val again = now.values.toSet()
        val lists = listOf(lb + rows(again) { launchBoxDir?.let { File(it, LAUNCHBOX) }?.takeIf { it.isFile }?.bufferedReader() }, own + rows(again, bundled))
        return sets.associateWith { name(now[it] ?: it, lists, it) }
    }

    /** Today's names of those of [sets] that are old ones. */
    private fun today(sets: Set<String>): Map<String, String> = if (sets.isEmpty()) emptyMap() else try {
        oldNames()?.useLines { lines ->
            lines.mapNotNull { l -> l.indexOf('\t').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.filter { it.first in sets }.toMap()
        }.orEmpty()
    } catch (e: Exception) {
        Log.w("Tandem", "Old arcade names could not be read", e)
        emptyMap()
    }

    /** The lines of a list for [sets] and their parents. A list that can't be read gives nothing. */
    private fun rows(sets: Set<String>, open: () -> BufferedReader?): Map<String, Row> = try {
        val out = open()?.use { rows(it.lineSequence(), sets) }.orEmpty()
        val parents = out.values.mapNotNullTo(HashSet()) { r -> r.parent.takeIf { it.isNotEmpty() && it !in out } }
        if (parents.isEmpty()) out else out + open()?.use { rows(it.lineSequence(), parents) }.orEmpty()
    } catch (e: Exception) {
        Log.w("Tandem", "Arcade names could not be read", e)
        emptyMap()
    }

    internal fun rows(lines: Sequence<String>, sets: Set<String>): Map<String, Row> {
        val out = HashMap<String, Row>()
        for (line in lines) {
            val tab = line.indexOf('\t')
            if (tab <= 0 || line[0] == '#') continue
            val set = line.substring(0, tab)
            if (set !in sets) continue
            val c = Tsv.split(line)
            out[set] = Row(c.getOrElse(1) { "" }, Tsv.unesc(c.getOrElse(2) { "" }), Tsv.unesc(c.getOrElse(3) { "" }))
        }
        return out
    }

    /**
     * [set]'s name by [lists], the first that knows it deciding what is shown; every list's names help find it. [file]:
     * the name the file has, when that is an older one.
     */
    internal fun name(set: String, lists: List<Map<String, Row>>, file: String = set): Name? {
        val first = lists.firstOrNull { set in it }?.getValue(set) ?: return null
        if (first.part) return Name(file, first.title.ifEmpty { file }, "", clone = false, names = emptyList(), parents = emptyList(), part = true)
        fun title(rows: Map<String, Row>, s: String): String? = rows[s]?.let { r -> r.title.ifEmpty { rows[r.parent]?.title.orEmpty() } }?.takeIf { it.isNotBlank() }
        val names = LinkedHashSet<String>()
        val parents = LinkedHashSet<String>()
        for (rows in lists) {
            val row = rows[set] ?: continue
            val whole = title(rows, set) ?: continue
            if (row.version.isNotEmpty()) names += "$whole ${row.version}"
            names += whole
            if (row.parent.isNotEmpty()) title(rows, row.parent)?.let { p -> parents += p; parents += regional(p) }
        }
        val whole = lists.firstNotNullOfOrNull { title(it, set) } ?: return null
        names += names.toList().flatMap { regional(it.replace(TAIL, "")) }
        return Name(file, regional(whole).first(), first.version, clone = first.parent.isNotEmpty(), names = names.toList(), parents = (parents - names).toList(), part = false)
    }

    private val TAIL = Regex("""\s+\(.*\)$""")

    /** "Aero Fighters 2 / Sonic Wings 2" is one game under two names. */
    private fun regional(title: String): List<String> = title.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(title) }

    // --- What was found, kept for the next start ---------------------------------------------------------------------

    private fun file(): File? = cacheDir?.let { File(it, "arcade-titles.tsv") }

    private fun keep() {
        val f = file() ?: return
        runCatching {
            val tmp = File(f.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                w.write(stamp.orEmpty()); w.write("\n")
                for ((set, n) in known) {
                    val cols = if (n == null) listOf(set) else listOf(set, n.title, n.version, if (n.clone) "1" else "", if (n.part) "1" else "", n.names.joinToString("\u001f"), n.parents.joinToString("\u001f"))
                    w.write(cols.joinToString("\t", transform = Tsv::esc)); w.write("\n")
                }
            }
            if (!tmp.renameTo(f)) tmp.delete()
        }
    }

    private fun restore(now: String) {
        val f = file()?.takeIf { it.isFile } ?: return
        runCatching {
            f.useLines { lines ->
                val it = lines.iterator()
                if (!it.hasNext() || it.next() != now) return
                val out = LinkedHashMap<String, Name?>()
                for (line in it) {
                    val c = Tsv.split(line).map(Tsv::unesc)
                    fun list(i: Int) = c[i].split('\u001f').filter { s -> s.isNotEmpty() }
                    if (c.size == 1) out[c[0]] = null
                    else if (c.size == 7) out[c[0]] = Name(c[0], c[1], c[2], c[3] == "1", list(5), list(6), c[4] == "1")
                }
                known = out
                stamp = now
            }
        }
    }

    // --- Reading LaunchBox's list ------------------------------------------------------------------------------------

    /** Turns LaunchBox's Mame.xml into [File] `arcade.tsv` of [dir]. Pinball tables and other mechanical machines are left out. */
    internal fun build(p: org.xmlpull.v1.XmlPullParser, dir: File, tick: () -> Unit = {}): Int {
        var n = 0
        dir.mkdirs()
        File(dir, LAUNCHBOX).bufferedWriter().use { w ->
            val f = HashMap<String, String>()
            var field: String? = null
            val text = StringBuilder()
            var ev = p.eventType
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when (p.depth) {
                        2 -> f.clear()
                        3 -> { field = p.name.takeIf { it in FIELDS }; text.setLength(0) }
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT, org.xmlpull.v1.XmlPullParser.ENTITY_REF, org.xmlpull.v1.XmlPullParser.CDSECT ->
                        if (field != null && p.depth == 3) p.text?.let { text.append(it) }
                    org.xmlpull.v1.XmlPullParser.END_TAG -> when (p.depth) {
                        3 -> { field?.let { f[it] = text.toString().trim() }; field = null }
                        2 -> {
                            val set = f["FileName"].orEmpty()
                            val title = f["Name"].orEmpty()
                            if (set.isNotEmpty() && title.isNotEmpty() && f["IsMechanical"] != "true") {
                                val version = if (f["Genre"]?.startsWith("System /") == true) PART else f["Version"].orEmpty()
                                w.write(listOf(set.lowercase(), f["CloneOf"].orEmpty().lowercase(), title, version).joinToString("\t", transform = Tsv::esc))
                                w.write("\n")
                                n++
                            }
                            if (n % 2000 == 0) tick()
                        }
                    }
                }
                ev = p.next()
            }
        }
        return n
    }

    private val FIELDS = hashSetOf("FileName", "Name", "CloneOf", "Version", "Genre", "IsMechanical")
}
