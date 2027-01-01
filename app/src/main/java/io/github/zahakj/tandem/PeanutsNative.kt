package io.github.zahakj.tandem

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.ui.inBackground
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Peanuts Native (github.com/igawa6/peanuts-native): Switch games rebuilt to run natively on the handheld, each
 * built once on the device from the user's own dump, with Eden Duo's companions on the second screen. A Switch game
 * that Peanuts has built plays there by default ([playerFor]); one it can build offers it in the game's menu
 * ([build]); every other Switch game goes to its emulator as before.
 *
 * What Peanuts knows is read through its control command (peanuts/docs/CONTROL.md): `list` writes the library to
 * its ctl folder, and `build` starts a build. The command is guarded by the DUMP permission, which adb's shell holds,
 * so both go through Shizuku; without Shizuku Tandem knows nothing of Peanuts and plays games as before.
 *
 * There may be two of it: the release, and a build of it with more game profiles beside it under its own package
 * ([PACKAGES]). Each keeps its own library, builds and saves; a game plays in the one that has built it, and is
 * built in the one that can build it, the fuller build first.
 */
object PeanutsNative {
    const val PKG = "dev.nxnative.android.peanuts"
    const val PLUS = "dev.nxnative.android.peanuts.plus"
    /** Every Peanuts app Tandem knows; a game ready in both plays in the later (fuller, newer) one. */
    val PACKAGES = listOf(PKG, PLUS)
    const val PLAYER = "Peanuts Native"
    private const val ANSWER_MS = 10_000L

    private fun ctl(pkg: String) = "$pkg/dev.peanuts.ctl.Command"
    private fun libraryFile(pkg: String) = "/sdcard/Android/data/$pkg/files/ctl/library.json"
    private fun statusFile(pkg: String) = "/sdcard/Android/data/$pkg/files/ctl/status.json"

    fun isPeanuts(pkg: String?): Boolean = pkg in PACKAGES

    /** One game in Peanuts' library. [state]: `ready`, `build`, `building` or `not_in_app` (no profile for it). */
    data class Entry(val titleId: String, val name: String, val state: String, val companion: Boolean)

    /** Each Peanuts app's games by the path of their file in the user's game folder, as last read. */
    var libraries by mutableStateOf<Map<String, Map<String, Entry>>>(emptyMap())
        private set

    /** The game being built, and how far along ("Importing · 31 %"), while one is. */
    var building by mutableStateOf<Pair<String, String>?>(null)
        private set

    /** The Peanuts apps whose library was read, an empty one too, since Tandem started. */
    @Volatile private var read = emptySet<String>()

    /**
     * The installed Peanuts apps whose library isn't read yet: until there is none, which app plays a Switch game isn't
     * certain ([appFor] can only go by what it knows).
     */
    fun unread(): List<String> = unread(Emulators.installed, read)
    internal fun unread(installed: Set<String>, read: Set<String>): List<String> = PACKAGES.filter { (installed.isEmpty() || it in installed) && it !in read }

    /** [pkg]'s library as [text] has it. False when that is no library. */
    internal fun take(pkg: String, text: String?): Boolean {
        val lib = text?.let(::library) ?: return false
        synchronized(this) { read = read + pkg; if (lib.isNotEmpty()) libraries = libraries + (pkg to lib) }
        return true
    }
    /** For tests: as when Tandem has just started. */
    internal fun forget() { read = emptySet(); libraries = emptyMap() }

    private var readAt = 0L

    fun installed(): Boolean = PACKAGES.any(Emulators::isInstalled)

    /** [pkg]'s row for [game]. */
    fun of(game: Game, pkg: String): Entry? =
        if (game.platform.id == GameFinder.SWITCH2) switch2Row(libraries, pkg, game.file.path, game.title)
        else libraries[pkg]?.let { match(it, game.file.path, game.title) }

    /**
     * [pkg]'s row for a game of the Switch 2 system: only the custom build ([PLUS]) plays those, and only a row for
     * the game's own file or folder counts, since a match by name could be the Switch game of the same name.
     */
    internal fun switch2Row(libs: Map<String, Map<String, Entry>>, pkg: String, path: String, title: String): Entry? =
        libs[pkg]?.takeIf { pkg == PLUS }?.let { match(it, path, title, byName = false) }

    /**
     * [game]'s row: in the Peanuts app that has built it, else in the one that can build it, else any. A row is found
     * by the game's file, else by the folder Peanuts imported it into (its `.nup` sits in a folder named after the
     * dump, beside it: `switch/<Name>.nsp` becomes `switch/<Name>/<Name>.nup`), else by its name. A game kept unpacked
     * is listed by its folder (or a folder in it, as base/).
     */
    fun of(game: Game): Entry? = appFor(game)?.let { of(game, it) }

    /**
     * The Peanuts app [game] belongs to: the one that has built it (the official app first when both have: it is the
     * one kept up to date), else the one that can build it, else any that lists it. A game only one app has built
     * never goes to the other. Saves follow between the two (SaveSync).
     */
    fun appFor(game: Game): String? =
        if (game.platform.id == GameFinder.SWITCH2) PLUS.takeIf { of(game, it) != null }
        else appFor(libraries, game.file.path, game.title, if (game.nup) titleId(game) else null)

    /**
     * [packed] is the title ID of a game kept only as a Peanuts package (.nup): with no row for it, a Switch 2 game
     * (04…) goes to the custom build ([PLUS]), the only one that plays them, and any other to the official app.
     */
    internal fun appFor(libs: Map<String, Map<String, Entry>>, path: String, title: String, packed: String? = null): String? {
        val rows = PACKAGES.mapNotNull { p -> libs[p]?.let { match(it, path, title) }?.let { p to it } }
        if (NupFiles.switch2(packed ?: rows.firstOrNull()?.second?.titleId)) return PLUS
        return rows.firstOrNull { it.second.state == "ready" }?.first
            ?: rows.firstOrNull { it.second.state in BUILDING }?.first
            ?: rows.firstOrNull()?.first
            ?: packed?.let { PKG }
    }

    /**
     * The title ID Peanuts knows [game] by in [pkg]: its row's, else for a game kept as a package the one its build
     * folder gave, else its header's.
     */
    fun titleId(game: Game, pkg: String): String? = of(game, pkg)?.titleId?.takeIf { it.isNotEmpty() }
        ?: if (game.nup) titleId(game) else NupFiles.idInName(game.file.name)

    /**
     * Whether Peanuts app [pkg] plays [game] as it is: it has built it, keeps it as its own package, or it is a
     * Switch 2 game in the custom build (nothing else plays those). Otherwise it needs preparing in Peanuts first, or
     * Tandem can't tell (no Shizuku, so Peanuts' library unread).
     */
    fun plays(game: Game, pkg: String): Boolean =
        of(game, pkg)?.state == "ready" || (game.nup && game.platform.id == "switch") || (pkg == PLUS && NupFiles.isSwitch2(game))

    private fun titleId(game: Game): String? = game.titleId ?: NupFiles.titleId(game.file)

    private val BUILDING = setOf("build", "building", "queued")

    internal fun match(lib: Map<String, Entry>, path: String, title: String, byName: Boolean = true): Entry? {
        lib[path]?.let { return it }
        val at = plain(path)
        lib.entries.firstOrNull { plain(it.key) == at }?.let { return it.value }
        // An unpacked game's folder: Peanuts lists the dump folder, or a folder in it.
        lib.entries.firstOrNull { plain(it.key).startsWith("$at/") }?.let { return it.value }
        val dir = at.substringBeforeLast('/')
        val stem = at.substringAfterLast('/').substringBeforeLast('.')
        lib.entries.firstOrNull { (p, _) -> plain(p).substringBeforeLast('/') == "$dir/$stem" }?.let { return it.value }
        if (!byName) return null
        val name = simple(title)
        return lib.values.firstOrNull { simple(it.name) == name }
    }

    /** One spelling of a path on shared storage: /sdcard/ROMs and /storage/emulated/0/ROMs are the same folder. */
    private fun plain(path: String): String {
        val p = path.trimEnd('/')
        for (alias in SHARED_ALIASES) if (p == alias || p.startsWith("$alias/")) return SHARED + p.removePrefix(alias)
        return p
    }

    private const val SHARED = "/storage/emulated/0"
    private val SHARED_ALIASES = listOf("/sdcard", "/storage/self/primary", "/mnt/sdcard")

    /** "Fire Emblem: Three Houses" and "Fire Emblem Three Houses" are the same game. */
    private fun simple(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

    /** Built and ready to play natively. */
    fun ready(game: Game): Boolean = of(game)?.state == "ready"

    /** Peanuts can build it (it has a profile for this game and version). */
    fun buildable(game: Game): Boolean = of(game)?.state == "build"

    /**
     * The player for [game] when Peanuts should have it: a built game nobody chose another emulator for, or one whose
     * [chosen] player is Peanuts. Null leaves the choice to the system's emulators.
     */
    fun playerFor(game: Game, players: List<LaunchSpec>, chosen: String? = game.meta.emulator): LaunchSpec? {
        if (game.platform.id !in GameFinder.NATIVE) return null
        val app = appFor(game) ?: return null
        val peanuts = players.firstOrNull { it.packageName == app } ?: return null
        // A game kept only as a package plays nowhere else: in its app even while Tandem hasn't read its library.
        if (game.nup && game.platform.id == "switch") return peanuts
        return when {
            !ready(game) -> null
            chosen == null || chosen == PLAYER -> peanuts
            else -> null
        }
    }

    /** Reads Peanuts' library again, in the background, at most every [minGapMs]. */
    fun refresh(minGapMs: Long = 30_000L) {
        // The installed list may not be read yet at startup: then Peanuts is simply asked (a missing app answers nothing).
        if ((Emulators.installed.isNotEmpty() && !installed()) || !Shell.ready()) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - readAt < minGapMs) return
        readAt = now
        val apps = PACKAGES.filter { Emulators.installed.isEmpty() || Emulators.isInstalled(it) }
        val said = HashMap<String, String?>()
        var job: Pair<String, String>? = null
        inBackground({
            for (pkg in apps) {
                Shell.run("am", "start", "-n", ctl(pkg), "-e", "cmd", "list")
                Thread.sleep(1500)
                said[pkg] = Shell.run("cat", libraryFile(pkg))
                if (job == null) job = Shell.run("cat", statusFile(pkg))?.let(::parseBuild)
            }
        }) {
            for ((pkg, text) in said) take(pkg, text)
            Log.i("Tandem", "Peanuts Native: ${said.keys.sumOf { p -> libraries[p].orEmpty().count { it.value.state == "ready" } }} games built")
            building = job
        }
    }

    /**
     * Reads Peanuts' library now, blocking (off the main thread): a game started in the first seconds after Tandem's
     * process started (an update, a restart) found the library unread and was told Peanuts wasn't installed.
     */
    fun refreshNow() {
        if (!Shell.ready()) return
        for (pkg in unread()) {
            Shell.runWithin(ANSWER_MS, "am", "start", "-n", ctl(pkg), "-e", "cmd", "list")
            Thread.sleep(1500)
            // The caller reads it at once (Compose's state may be written from any thread).
            take(pkg, Shell.runWithin(ANSWER_MS, "cat", libraryFile(pkg)))
        }
        readAt = android.os.SystemClock.elapsedRealtime()
    }

    /** Starts building [game] in Peanuts (5 to 40 minutes on the Thor); it shows its progress in its own app. */
    fun build(ctx: Context, game: Game) {
        val pkg = appFor(game) ?: return
        val id = of(game, pkg)?.titleId ?: return
        val token = "tandem${System.currentTimeMillis()}"
        var answer: Pair<Boolean, String>? = null
        inBackground({
            // A restarted Peanuts knows no game until it has looked again.
            Shell.run("am", "start", "-n", ctl(pkg), "-e", "cmd", "scan")
            Thread.sleep(12_000)
            Shell.run("am", "start", "-n", ctl(pkg), "-e", "cmd", "build", "-e", "title_id", id, "-e", "id", token)
            repeat(10) {
                Thread.sleep(500)
                answer = Shell.run("cat", statusFile(pkg))?.let { parseAnswer(it, token) }
                if (answer != null) return@inBackground
            }
        }) {
            val (ok, why) = answer ?: (true to "")
            Log.i("Tandem", "Peanuts build $id: $ok $why")
            io.github.zahakj.tandem.ui.Toasts.show(
                if (ok) Tx.s(R.string.play_peanuts_building, game.title)
                else Tx.s(R.string.play_peanuts_cant, why.substringBefore(':').ifEmpty { Tx.s(R.string.play_peanuts_see_app) }),
                6000,
            )
            readAt = 0L
            refresh()
        }
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    internal fun parseLibrary(text: String): Map<String, Entry> = library(text).orEmpty()

    /** Null when [text] is no library; one without a game is empty. */
    private fun library(text: String): Map<String, Entry>? = runCatching {
        val rows = Json.parseToJsonElement(text).jsonObject["library"]?.jsonArray ?: return null
        buildMap {
            for (row in rows) {
                val r = row.jsonObject
                val path = r.str("game").takeIf { it.isNotEmpty() } ?: continue
                put(path, Entry(r.str("title_id"), r.str("name"), r.str("state"), r["has_companion"]?.jsonPrimitive?.booleanOrNull == true))
            }
        }
    }.getOrNull()

    /** Peanuts' answer to the command sent with [token]: whether it was taken, and why not. Null while it is pending. */
    internal fun parseAnswer(text: String, token: String): Pair<Boolean, String>? = runCatching {
        val r = Json.parseToJsonElement(text).jsonObject["last_result"] as? JsonObject ?: return null
        if (r.str("id") != token || r["pending"]?.jsonPrimitive?.booleanOrNull == true) return null
        (r["ok"]?.jsonPrimitive?.booleanOrNull == true) to r.str("message")
    }.getOrNull()

    internal fun parseBuild(text: String): Pair<String, String>? = runCatching {
        val b = Json.parseToJsonElement(text).jsonObject["build"] as? JsonObject ?: return null
        if (b["running"]?.jsonPrimitive?.booleanOrNull != true) return null
        b.str("name") to "${b.str("step").replaceFirstChar { it.uppercase() }} · ${b["percent"]?.jsonPrimitive?.intOrNull ?: 0} %"
    }.getOrNull()
}
