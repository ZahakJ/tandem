package io.github.zahakj.tandem

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/*
 * Which emulator to get for which system. The suggestions are data (assets/emulators.json, its comment says every field):
 * each names the emulator's own official place, never a copy of it. What a person needs is worked out from their
 * systems, what is installed and what the handheld can run; nothing here reaches the internet.
 */

/** One file of a release: its whole [name] as a pattern, and what the handheld must have for it; [file], [size] and [sha256] are those of the release that was looked at. */
data class ApkAsset(val name: Regex, val sdk: Int = 0, val cpu: String = "", val file: String? = null, val size: Long = 0, val sha256: String? = null)

/** A maker's own release server of Gitea's kind: the project [repo] on [host], whose files lie under [files], a folder for each release. */
data class EmulatorForge(val host: String, val repo: String, val files: String)

/** A maker's own website: [page] names its files, which lie under [files], a folder for each release. A list of those folders alone is looked into once more ([EmulatorFiles.further]). */
data class EmulatorSite(val page: String, val files: String)

/** An emulator's official place: a GitHub or GitLab release, its maker's own server or website, or libretro's. */
data class EmulatorSource(val github: String? = null, val tag: String? = null, val assets: List<ApkAsset> = emptyList(), val libretro: String? = null,
    /** The release that was looked at when the list was made, and its [size] where there is one file. */
    val checked: String? = null, val size: Long = 0, val forge: EmulatorForge? = null, val site: EmulatorSite? = null, val gitlab: String? = null,
)

data class EmulatorApp(
    val id: String, val name: String, val pkg: String, val from: EmulatorSource,
    /** Which line says what it is good for (EmulatorsUi.kt). */
    val why: String = "",
    /** The certificates its file may be signed with, SHA-256 in hex. */
    val certs: Set<String> = emptySet(),
    val page: String? = null, val sdk: Int = 0, val ram: Int = 0, val ramGood: Int = 0, val snapdragon: Boolean = false, val screens: Int = 1,
    /** Its maker has one file for recent chips ("new") and another for the rest ("old"): this is the one for those. */
    val chips: String = "",
)

/** The entry of a system's [players] (platforms.json) that starts it: RetroArch's first core for the system. */
fun EmulatorApp.playerIn(players: List<LaunchSpec>): LaunchSpec? = players.firstOrNull { it.packageName == pkg && !VitaPorts.isPort(it.packageName) }

/** What an emulator needs to know of the handheld. */
data class Handheld(val sdk: Int, val ram: Int, val snapdragon: Boolean, val twoScreens: Boolean, val v82: Boolean = true, val recent: Boolean = true) {
    companion object {
        @Volatile private var kept: Handheld? = null

        fun of(ctx: Context, twoScreens: Boolean): Handheld = (kept ?: read(ctx).also { kept = it }).copy(twoScreens = twoScreens)

        private fun read(ctx: Context): Handheld {
            val mem = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
            val maker = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER else Build.HARDWARE
            val cpu = runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("")
            // Some handhelds put their own maker there: then the graphics driver tells.
            val snapdragon = maker.startsWith("Q", true) || Build.HARDWARE.startsWith("qcom", true) || File("/dev/kgsl-3d0").exists()
            return Handheld(Build.VERSION.SDK_INT, gb(mem.totalMem), snapdragon, false, "atomics" in cpu && "asimdhp" in cpu, snapdragon && recent(if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else ""))
        }

        /** A Snapdragon 8 newer than the 865, by the chip's [model] (SM8550, SG8275P): what emulators' "legacy" files are not for. */
        fun recent(model: String): Boolean = Regex("8\\d{3}").find(model)?.value?.toInt()?.let { it >= 8275 } == true

        /** Android counts less than is built in: 7.4 of 8. */
        fun gb(bytes: Long): Int = Math.ceil(bytes / 1e9 * 0.98).toInt().let { n -> listOf(2, 3, 4, 6, 8, 12, 16, 18, 24, 32).firstOrNull { it >= n } ?: n }
    }
}

/** How an emulator is likely to run on this handheld. */
enum class Fit { Good, Slow, Heavy, No }

/** A system as the suggestions see it: [ready], something installed plays it; [core], RetroArch has a core for it. */
data class PickSystem(val id: String, val ready: Boolean, val core: Boolean)

/** An emulator to get and the systems it is for. */
data class Pick(val app: EmulatorApp, val systems: List<String>)

/** [gets]: what there is to get; [ready]: systems that play already; [none]: those nothing can be suggested for. */
data class PickPlan(val gets: List<Pick>, val ready: List<String>, val none: List<String>)

/** [installed]: another order of a system's list for someone who has one of its emulators already. */
class EmulatorPicks(
    val apps: List<EmulatorApp>, private val systems: Map<String, List<String>>, val popular: List<String>, private val installed: Map<String, List<String>> = emptyMap(),
) {
    private val byId = apps.associateBy { it.id }

    fun app(id: String): EmulatorApp? = byId[id]

    /** The emulators for [s], the suggested one first: those made for two screens come after the others on one, and one this Android can't install is left out. */
    fun options(s: PickSystem, h: Handheld): List<EmulatorApp> {
        val named = installed[s.id].takeIf { s.ready } ?: systems[s.id] ?: if (s.core) listOf(RETROARCH) else emptyList()
        return named.mapNotNull(byId::get).filter { fit(it, h) != Fit.No }.let { all -> if (h.twoScreens) all else all.sortedBy { it.screens > 1 } }
    }

    /** The one of [players] that is the suggested emulator for [s]; null when nothing is suggested, or it is too much for the handheld. */
    fun suggested(s: PickSystem, h: Handheld, players: List<LaunchSpec>): LaunchSpec? =
        options(s, h).firstOrNull()?.takeIf { fit(it, h) != Fit.Heavy }?.playerIn(players)

    fun fit(a: EmulatorApp, h: Handheld): Fit = when {
        a.sdk > h.sdk || (a.chips == "new" && !h.recent) || (a.chips == "old" && h.recent) -> Fit.No
        a.ram > h.ram || (a.snapdragon && !h.snapdragon) -> Fit.Heavy
        a.ramGood > h.ram -> Fit.Slow
        else -> Fit.Good
    }

    /** [chosen]: the emulator picked for a system instead of the suggested one, by system. One emulator is one entry, wherever it is wanted first. */
    fun plan(all: List<PickSystem>, h: Handheld, chosen: Map<String, String> = emptyMap()): PickPlan {
        val gets = LinkedHashMap<EmulatorApp, MutableList<String>>()
        val none = ArrayList<String>()
        for (s in all) {
            if (s.ready || chosen[s.id] == NONE) continue
            val from = options(s, h)
            val app = from.firstOrNull { it.id == chosen[s.id] } ?: from.firstOrNull()
            // One the list knows nothing of (a ports folder, films) is not said to lack anything.
            if (app == null) { if (s.id in systems) none += s.id } else gets.getOrPut(app) { ArrayList() } += s.id
        }
        return PickPlan(gets.map { (a, s) -> Pick(a, s) }, all.filter { it.ready }.map { it.id }, none)
    }

    companion object {
        const val RETROARCH = "retroarch"
        /** Chosen for a system that is to get no emulator. */
        const val NONE = "none"
        private var kept: EmulatorPicks? = null

        fun load(ctx: Context): EmulatorPicks = kept ?: parse(ctx.assets.open("emulators.json").bufferedReader().use { it.readText() }).also { kept = it }

        fun parse(text: String): EmulatorPicks {
            val o = Json.parseToJsonElement(text).jsonObject
            val apps = o.getValue("apps").each().map { it.jsonObject }.map { a ->
                val f = a.getValue("from").jsonObject
                EmulatorApp(
                    a.text("id")!!, a.text("name")!!, a.text("package")!!,
                    EmulatorSource(
                        f.text("github"), f.text("tag"), f["assets"].each().map { it.jsonObject }.map { ApkAsset(Regex(it.text("name")!!), it.int("sdk"), it.text("cpu").orEmpty(), it.text("file"), it.int("size").toLong(), it.text("sha256")) },
                        f.text("libretro"), f.text("checked"), f.int("size").toLong(),
                        f.text("forge")?.let { EmulatorForge(it, f.text("repo")!!, f.text("files")!!) }, f.text("site")?.let { EmulatorSite(it, f.text("files")!!) }, f.text("gitlab"),
                    ),
                    a.text("why").orEmpty(), setOfNotNull(a.text("cert")), a.text("page"), a.int("sdk"), a.int("ram"), a.int("ramGood"),
                    a["snapdragon"]?.jsonPrimitive?.booleanOrNull == true, a.int("screens", 1), a.text("chips").orEmpty(),
                )
            }
            return EmulatorPicks(apps, o.getValue("systems").jsonObject.mapValues { it.value.words() }, o["popular"].words(), o["installed"]?.jsonObject.orEmpty().mapValues { it.value.words() })
        }

        private fun JsonElement?.each(): List<JsonElement> = (this as? JsonArray).orEmpty()
        private fun JsonElement?.words(): List<String> = each().mapNotNull { it.jsonPrimitive.contentOrNull }
        private fun JsonObject.text(k: String): String? = this[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }
        private fun JsonObject.int(k: String, or: Int = 0): Int = this[k]?.jsonPrimitive?.intOrNull ?: or
    }
}
