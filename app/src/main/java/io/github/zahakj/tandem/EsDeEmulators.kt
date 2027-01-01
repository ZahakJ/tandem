package io.github.zahakj.tandem

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.EsDeCommands.Why
import io.github.zahakj.tandem.data.EsDe
import io.github.zahakj.tandem.data.EsDeXml
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.data.SystemPrefs
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The emulators and systems in the person's own ES-DE lists (ES-DE/custom_systems/es_systems.xml and
 * es_find_rules.xml, on internal storage or a card), offered beside Tandem's. People keep these files current from sets
 * others maintain, so they are looked at (size and time) whenever the library is, and only ever read.
 *
 * - An emulator is offered only while it is installed and lets other apps open it. Tandem's own entry for the same app
 *   and activity (for RetroArch, the same core) wins. The others come after every one of Tandem's, so no default moves.
 * - A system Tandem doesn't have becomes one, with its folder and kinds of file. Tandem's own systems keep theirs.
 * - A choice is kept as "esde:<app>/<activity>[#<core>]|<label>" ([LaunchSpec.name]), so it names the app itself and a
 *   change of the files can't turn it into another. One that is no longer there falls back like any other ([gone]).
 */
object EsDeEmulators {
    /** The [LaunchSpec.origin] and [Platform.origin] of what comes from here. */
    const val ORIGIN = "ES-DE"
    private const val PREFIX = "esde:"
    private const val FOLDER = "custom_systems"
    private const val MAX_ID = 64

    /** RetroArch's builds, as ES-DE's documentation lists them. */
    private val RETROARCH = listOf("com.retroarch.aarch64", "com.retroarch.ra32", "com.retroarch").map { "$it/${Platforms.RETROARCH_ACTIVITY}" }

    /** One ES-DE folder's lists. */
    class Lists(val rules: Map<String, List<String>>, val systems: List<EsDeXml.SystemDef>, /** ES-DE's ROMs folder, when its settings name one. */ val roms: String? = null)

    /** A command that gave no emulator, and why. */
    data class Left(val label: String, val why: Why, val what: String = "")

    /**
     * What the lists came to: [found] when there are any, how many [emulators] they add, the systems' commands that were
     * [left] out, and the file that couldn't be read to its end ([broken]).
     */
    data class Report(val found: Boolean = false, val emulators: Int = 0, val left: Map<String, List<Left>> = emptyMap(), val broken: String? = null)

    class Merged(val platforms: List<Platform>, val report: Report)

    /** What the last look came to. */
    var report by mutableStateOf(Report())
        private set

    /** What the package manager says of the installed apps; tests have their own. */
    interface Apps {
        fun installed(pkg: String): Boolean
        /** Whether other apps may open [cls] of [pkg]; null when it has no such activity. */
        fun open(pkg: String, cls: String): Boolean?
        /** The activity [pkg]'s icon opens. */
        fun main(pkg: String): String?
        fun label(pkg: String): String
        /** The find rules inside the ES-DE that is installed, for the names its own lists don't explain. */
        fun rules(): Map<String, List<String>> = emptyMap()
    }

    /** [platforms] with what the lists add; the very same list with the switch off or no lists. Off the main thread. */
    fun merge(ctx: Context, platforms: List<Platform>): List<Platform> {
        if (!SystemPrefs.data.esDeEmulators) { report = Report(); return platforms }
        var broken: String? = null
        val lists = EsDe.homes().mapNotNull { home ->
            val dir = File(home, FOLDER)
            fun read(name: String) = EsDeXml.read(File(dir, name))?.also { if (!it.ok && broken == null) broken = name }
            val systems = read("es_systems.xml")
            val rules = read("es_find_rules.xml")
            if (systems == null && rules == null) return@mapNotNull null
            Lists(rules?.rules.orEmpty(), systems?.systems.orEmpty(), EsDe.romsOf(home))
        }
        if (lists.isEmpty()) { report = Report(); return platforms }
        val m = merge(platforms, lists, Installed(ctx.applicationContext ?: ctx))
        report = m.report.copy(broken = broken)
        return m.platforms
    }

    /** Has the next look read the files again, whatever their size and time say. */
    fun readAgain() { EsDeXml.forget(); Installed.forget() }

    /** [merge] with the lists and the apps handed in. */
    fun merge(platforms: List<Platform>, lists: List<Lists>, apps: Apps): Merged {
        val out = platforms.toMutableList()
        val left = LinkedHashMap<String, LinkedHashSet<Left>>()
        val named = out.flatMapIndexed { i, p -> namesOf(p).map { it to i } }.reversed().toMap(HashMap())
        val ownFolders = out.flatMapIndexed { i, p -> p.folders.filter { !it.startsWith("/") }.map { it.lowercase() to i } }.reversed().toMap()
        // Tandem's own emulators by name, for a command whose find rule is only in ES-DE itself.
        val ours by lazy {
            HashMap<String, List<String>>().also { m ->
                for (s in platforms.flatMap { it.allPlayers }) if (s.origin == null && '/' in s.component && s.packageName != Platforms.RETROARCH) m.merge(plainName(s.name), listOf(s.component)) { a, b -> (a + b).distinct() }
            }
        }
        val inside by lazy { apps.rules() }
        fun entries(emulator: String, own: Lists): List<String>? =
            own.rules[emulator] ?: lists.firstNotNullOfOrNull { it.rules[emulator] } ?: inside[emulator]
                ?: if (emulator == "RETROARCH") RETROARCH else ours[plainName(emulator)]

        for (l in lists) for (sys in l.systems) {
            val id = idOf(sys.name)
            val folder = folderOf(sys.path)
            val at = named[key(sys.name)] ?: folder?.let { ownFolders[it.lowercase()] } ?: -1
            // A name or a place Tandem can't use: nothing to offer.
            if (at < 0 && (id == null || folder == null || id == AndroidApps.PLATFORM_ID)) continue
            val old = out.getOrNull(at)
            if (old != null && (old.isApps || old.source != null)) continue
            val system = old ?: newSystem(id!!, sys, folder!!)
            val players = system.allPlayers.toMutableList()
            val takes = accept(sys.extensions)
            for (c in sys.commands) {
                val label = clean(c.label)
                try {
                    val parsed = EsDeCommands.parse(c.text, l.roms ?: "{roms}")
                    val rule = entries(parsed.emulator, l) ?: throw EsDeCommands.Bad(Why.NoRule, parsed.emulator)
                    for (s in found(parsed.spec, label, rule, apps)) add(players, s.copy(accept = takes))
                } catch (b: EsDeCommands.Bad) {
                    // Nothing to say about an emulator that isn't here anyway.
                    if (b.why != Why.NoRule && b.emulator != null && entries(b.emulator, l)?.none { apps.installed(it.substringBefore('/').trim()) } == true) continue
                    left.getOrPut(system.id) { LinkedHashSet() } += Left(label.ifEmpty { b.emulator ?: b.what }, b.why, b.what)
                }
            }
            val now = when {
                system.origin != ORIGIN -> if (players.size == system.allPlayers.size && players == system.allPlayers) system else system.copy(allPlayers = players)
                // Another list with the same new system adds to it.
                else -> system.copy(allPlayers = players, extensions = system.extensions + simple(sys.extensions), accept = join(system.accept, odd(sys.extensions)))
            }
            if (old != null) out[at] = now else {
                out += now
                for (n in namesOf(now)) named.putIfAbsent(n, out.size - 1)
            }
        }
        val count = out.flatMap { p -> p.allPlayers.filter { it.origin == ORIGIN } }.distinctBy { it.component to core(it) }.size
        return Merged(out, Report(found = true, emulators = count, left = left.mapValues { it.value.toList() }))
    }

    /** The launches [spec] gives with the installed apps its find [rule] names: each one, as a person may have several builds. */
    private fun found(spec: LaunchSpec, label: String, rule: List<String>, apps: Apps): List<LaunchSpec> {
        val there = rule.map { it.trim() }.filter { apps.installed(it.substringBefore('/')) }
        if (there.isEmpty()) return emptyList()
        var closed = false
        val ok = there.mapNotNull { entry ->
            val pkg = entry.substringBefore('/')
            val cls = entry.substringAfter('/', "").trim().let { if (it.startsWith(".")) pkg + it else it }.ifEmpty { apps.main(pkg) } ?: return@mapNotNull null
            when (apps.open(pkg, cls)) { true -> "$pkg/$cls"; false -> { closed = true; null }; null -> null }
        }.distinctBy { it.substringBefore('/') }
        if (ok.isEmpty()) {
            // Some rules list builds that wear another app's name: with several, one that lacks the activity is that app.
            if (closed) throw EsDeCommands.Bad(Why.Closed)
            if (rule.size == 1) throw EsDeCommands.Bad(Why.NoScreen)
            return emptyList()
        }
        val core = core(spec)
        // RetroArch's builds share a name and differ in nothing a person picks by: ES-DE's first.
        val use = if (core != null) ok.take(1) else ok
        return use.map { component ->
            val pkg = component.substringBefore('/')
            val base = label.ifEmpty { apps.label(pkg) }
            val title = when {
                core != null -> if (base.contains("RetroArch", ignoreCase = true)) base else "RetroArch · $base"
                use.size > 1 && apps.label(pkg).let { it != base } -> "$base · ${apps.label(pkg)}"
                else -> base
            }
            spec.copy(name = PREFIX + component + (core?.let { "#$it" } ?: "") + "|" + base, component = component, title = title)
        }
    }

    /** Adds [new] to [players] unless Tandem has that app and activity, or the lists gave the same launch already. */
    private fun add(players: MutableList<LaunchSpec>, new: LaunchSpec) {
        val same = players.filter { it.component == new.component && core(it) == core(new) }
        if (same.any { it.origin != ORIGIN }) return
        val twin = same.firstOrNull { shape(it) == shape(new) }
        if (twin != null) {
            players[players.indexOf(twin)] = twin.copy(accept = if (twin.accept == null || new.accept == null) null else join(twin.accept, new.accept))
            return
        }
        // Two ways to start one app under one name: the second is known by how it starts it.
        val clash = players.any { it.name == new.name }
        players += if (clash) new.copy(name = "${new.name}~${Integer.toHexString(shape(new).hashCode())}", title = "${new.title} (2)") else new
    }

    private fun shape(s: LaunchSpec): String =
        listOf(s.component, s.action, s.game, s.data, s.type, s.categories, s.flags, s.extras.toSortedMap().map { (k, e) -> Triple(k, e.type, e.values) }).toString()

    private fun core(s: LaunchSpec): String? = RetroArchCores.core(s)?.file

    // Choices.

    /**
     * The player of [players] that [choice] names: the very same, else the one there is for the same app and activity
     * (a list gave it another label, or Tandem has one of its own now). Null when that could mean several.
     */
    fun match(players: List<LaunchSpec>, choice: String?): LaunchSpec? {
        if (choice == null) return null
        players.firstOrNull { it.name == choice }?.let { return it }
        if (!choice.startsWith(PREFIX)) return null
        val app = choice.removePrefix(PREFIX).substringBefore('|')
        return players.filter { it.component == app.substringBefore('#') && core(it).orEmpty() == app.substringAfter('#', "") }.singleOrNull()
    }

    /** The name [choice] went by, when it is one of ES-DE's that [players] no longer has. */
    fun gone(players: List<LaunchSpec>, choice: String?): String? =
        if (choice == null || !choice.startsWith(PREFIX) || match(players, choice) != null) null else labelOf(choice)

    /** The name in a choice. */
    fun labelOf(choice: String): String = choice.substringAfter('|', "").substringBeforeLast('~').ifEmpty { choice.removePrefix(PREFIX).substringBefore('/') }

    fun isFrom(spec: LaunchSpec): Boolean = spec.origin == ORIGIN

    // The library.

    private var shown: Int? = null

    /** A scan is starting with [platforms]: when what the lists add changed since the last, the library is new. */
    @Synchronized
    fun follow(platforms: List<Platform>) {
        val now = platforms.flatMap { p ->
            val players = p.allPlayers.filter(::isFrom).map { listOf(p.id, it.name, it.title, shape(it), it.accept?.pattern) }
            if (p.origin == ORIGIN) players + listOf(listOf(p.id, p.title, p.folders.toString(), p.extensions.toString(), p.accept?.pattern)) else players
        }.hashCode()
        if (shown != null && shown != now) ScanCache.bump()
        shown = now
    }

    // Systems.

    private fun newSystem(id: String, sys: EsDeXml.SystemDef, folder: String): Platform {
        val full = clean(sys.fullName).ifEmpty { sys.name }
        // A folder in another writing isn't found by the names' letters: said by its whole path then.
        val place = if (folder.startsWith("/") || ('/' !in folder && SystemNames.squash(folder).isNotEmpty())) folder else File(Library.romsDir, folder).path
        return Platform(
            id = id, title = full, shortName = if (full.length <= 24) full else sys.name.uppercase(), folders = listOf(place),
            extensions = simple(sys.extensions), skipDirs = emptySet(), artIds = listOf(id), allPlayers = emptyList(), accept = odd(sys.extensions), origin = ORIGIN,
        )
    }

    /** A system's id is its folder for art too, so only a plain name will do. */
    private fun idOf(name: String): String? = name.trim().lowercase().takeIf { n ->
        n.isNotEmpty() && n.length <= MAX_ID && !n.startsWith(".") && n.all { it.isLetterOrDigit() || Character.getType(it) == Character.NON_SPACING_MARK.toInt() || it in "-_.+& " }
    }

    /** "%ROMPATH%/gbh" is "gbh"; a full path stays one. Null for one that leads nowhere a system's games can be. */
    internal fun folderOf(path: String, games: () -> File = { Library.romsDir }): String? {
        val p = path.trim().trim('"').replace('\\', '/').replace(Regex("/{2,}"), "/").trimEnd('/')
        val rest = if (p.startsWith("%ROMPATH%/")) p.removePrefix("%ROMPATH%/") else p.takeIf { it.startsWith("/storage/") || it.startsWith("/sdcard/") } ?: return null
        val parts = rest.split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty() || '%' in rest || parts.any { it.startsWith(".") }) return null
        if (!rest.startsWith("/")) return parts.joinToString("/")
        // A whole storage, or all the games, is no system's folder.
        val full = File(EsDe.path(p, games().parentFile ?: File("/")) ?: return null, "").path
        val roms = games().path
        if (full == roms || "$roms/".startsWith("$full/") || full.count { it == '/' } < 3) return null
        return full
    }

    private fun key(name: String): String = SystemNames.squash(name).ifEmpty { name.trim().lowercase() }

    private fun namesOf(p: Platform): List<String> =
        (listOf(p.id, p.shortName, p.title) + p.folders.filter { !it.startsWith("/") } + p.aliases + SystemNames.NICKNAMES[p.id].orEmpty()).map(::key).filter { it.isNotEmpty() }

    private fun plainName(s: String): String = s.lowercase().filter { it.isLetterOrDigit() || it == '+' }

    /** The plain kinds of file, and a pattern for the rest: ".p8.png", or files with no ending at all ("."). */
    private fun simple(exts: List<String>): Set<String> = exts.filter { it.isNotEmpty() && '.' !in it }.toSet()
    private fun odd(exts: List<String>): Regex? = accept(exts.filter { it.isEmpty() || '.' in it })

    private fun accept(exts: List<String>): Regex? {
        if (exts.isEmpty()) return null
        val ends = exts.filter { it.isNotEmpty() }.joinToString("|") { Regex.escape(it) }
        val none = if ("" in exts) "[^.]+" else null
        return Regex(listOfNotNull(none, ends.takeIf { it.isNotEmpty() }?.let { ".*\\.(?:$it)" }).joinToString("|"), RegexOption.IGNORE_CASE)
    }

    private fun join(a: Regex?, b: Regex?): Regex? = when {
        a == null -> b
        b == null || a.pattern == b.pattern -> a
        else -> Regex("(?:${a.pattern})|(?:${b.pattern})", RegexOption.IGNORE_CASE)
    }

    /** A label as Tandem shows it: "Lemon (Standalone)" is Lemon; nothing that would bend the text around it. */
    internal fun clean(s: String): String = s.filter { !it.isISOControl() && it !in UNSEEN }.replace(STANDALONE, "").replace(Regex("\\s+"), " ").trim().take(60)

    private const val UNSEEN = "\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069"
    private val STANDALONE = Regex("""\s*\(\s*standalone\s*\)\s*$""", RegexOption.IGNORE_CASE)

    /** The device's own answers, kept until an app is installed, updated or removed. */
    private class Installed(private val ctx: Context) : Apps {
        private val pm: PackageManager = ctx.packageManager

        init { if (at != Emulators.changes) { forget(); at = Emulators.changes } }

        override fun installed(pkg: String) = Emulators.isInstalled(pkg)
        override fun label(pkg: String) = OtherApps.label(pkg)

        override fun open(pkg: String, cls: String): Boolean? = screens.getOrPut("$pkg/$cls") {
            val a = runCatching { pm.getActivityInfo(ComponentName(pkg, cls), 0) }.getOrNull()
            when {
                a == null -> NONE
                a.exported && (a.permission.isNullOrEmpty() || ctx.checkSelfPermission(a.permission) == PackageManager.PERMISSION_GRANTED) -> OPEN
                else -> CLOSED
            }
        }.let { if (it == NONE) null else it == OPEN }

        override fun main(pkg: String): String? = pm.getLaunchIntentForPackage(pkg)?.component?.className

        override fun rules(): Map<String, List<String>> = inside ?: run {
            val app = Emulators.installed.filter { it == ES_DE || it.startsWith("$ES_DE.") }.minOrNull()
            val read = app?.let { runCatching { ctx.createPackageContext(it, 0).assets }.getOrNull() }?.let { assets ->
                val at = PLACES.firstOrNull { p -> runCatching { assets.open(p).close() }.isSuccess }
                at?.let { p -> runCatching { assets.open(p).use { s -> EsDeXml.contents(s.readBytes()).rules } }.getOrNull() }
            }.orEmpty()
            inside = read
            read
        }

        companion object {
            private const val ES_DE = "org.es_de.frontend"
            private val PLACES = listOf("resources/systems/android/es_find_rules.xml", "systems/android/es_find_rules.xml", "es_find_rules.xml")
            private const val NONE = 0
            private const val CLOSED = 1
            private const val OPEN = 2
            private val screens = ConcurrentHashMap<String, Int>()
            @Volatile private var inside: Map<String, List<String>>? = null
            @Volatile private var at = -1

            fun forget() { screens.clear(); inside = null }
        }
    }
}
