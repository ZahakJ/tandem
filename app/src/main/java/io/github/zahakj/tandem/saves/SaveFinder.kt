package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.AcnhSave
import java.io.File

/** Where a game's save is on this device, or why Tandem can't keep it safe. */
sealed class Found {
    /** [save] is the emulator's own, in [store]. */
    class Save(val save: GameSave, val store: LocalStore) : Found()
    data class Not(val why: Why) : Found()

    enum class Why {
        /** Tandem doesn't know how this emulator keeps its saves, or this game's. */
        Emulator,
        /** The save is in the emulator's own storage, which only root can open. */
        Root,
        /** Where it goes is only sure once the game has saved here. */
        PlayFirst,
        /** The same, because the emulator's own settings can't be read: with Shizuku they can. */
        Settings,
        /** Which of the apps that could plays the game isn't known yet. */
        App,
    }
}

/**
 * Finds saves that are plain files Tandem can read by itself: RetroArch's, and a .sav kept beside the game. Only the
 * cores and apps named here are followed, each keeping a game's whole save in one or two files named after it;
 * anything else is [Found.Why.Emulator], never a guess. Save states are left out.
 */
class PlainSaves(
    private val storage: File,
    /** RetroArch's own settings file for an app, or null when it can't be read. */
    private val config: (String) -> String?,
    private val store: LocalStore = PlainStore(),
) {
    /** [rom] is the file handed to the emulator; [root] the games folder it is in (its storage holds what is replaced). */
    fun retroArch(system: String, pkg: String, core: String, rom: File, root: File): Found {
        val name = CORES[core] ?: return Found.Not(Found.Why.Emulator)
        // On a disc system these cores keep more than one file, or one shared by every game.
        if (system in DISCS && core != "pcsx_rearmed") return Found.Not(Found.Why.Emulator)
        val base = rom.nameWithoutExtension
        val at = config(pkg)?.let { c -> dir(settings(c), pkg, name, rom) ?: return Found.Not(Found.Why.Emulator) }
        // Without its settings, only a save that is there tells where they go; two in different places tell nothing.
        val dir = (if (at != null && rom.extension.lowercase() !in PACKED) at else null)
            ?: (if (at != null) listOf(at) else places(name, rom)).filter { File(it, "$base.srm").isFile }.singleOrNull()
            ?: return Found.Not(if (at == null) Found.Why.Settings else Found.Why.PlayFirst)
        return found(system, base, "retroarch." + core.replace('_', '-'), listOf(SavePart("srm", File(dir, "$base.srm").path, false), SavePart("rtc", File(dir, "$base.rtc").path, false)), dir, root, pkg)
    }

    /** A .sav beside the game, as melonDS keeps it unless told otherwise: only one that is there is followed. */
    fun beside(system: String, pkg: String, rom: File, root: File): Found {
        val sav = File(rom.parentFile, rom.nameWithoutExtension + ".sav")
        if (!sav.isFile) return Found.Not(Found.Why.PlayFirst)
        return found(system, rom.nameWithoutExtension, "$system.sav", listOf(SavePart("sav", sav.path, false)), rom.parentFile!!, root, pkg)
    }

    private fun found(system: String, base: String, kind: String, parts: List<SavePart>, dir: File, root: File, pkg: String): Found {
        // What is replaced is kept on the same storage as the save, or it couldn't be swapped in one step.
        val main = File(storage, "ROMs")
        val top = if (dir.startsWith(storage)) main else root.takeIf { dir.startsWith(it) } ?: return Found.Not(Found.Why.Emulator)
        val id = id(system, base)
        return Found.Save(GameSave(id, kind, parts, File(top, "tandem/saves/$id/$pkg").path), store)
    }

    private fun places(core: String, rom: File): List<File> {
        val saves = File(storage, "RetroArch/saves"); val content = rom.parentFile!!.name
        return listOf(File(saves, core), saves, File(saves, content), File(saves, "$content/$core"), rom.parentFile!!)
    }

    /** RetroArch's own rule (runloop's savefile paths). Null for a place Tandem can't read by itself. */
    private fun dir(c: Map<String, String>, pkg: String, core: String, rom: File): File? {
        fun on(k: String, default: Boolean) = c[k]?.let { it == "true" || it == "1" } ?: default
        val content = rom.parentFile!!
        if (on("savefiles_in_content_dir", false)) return content
        val said = c["savefile_directory"].orEmpty()
        var d = when {
            said.isEmpty() || said == "default" -> return if ("savefile_directory" in c) content else null
            !said.startsWith("/") || said.split('/').any { it == ".." } -> return null
            else -> File(said.replaceFirst(Regex("^/sdcard(?=/|$)"), storage.path.replace("\\", "/")))
        }
        // Another app's own folder.
        if (d.path.contains("/Android/data/") || d.path.startsWith("/data/")) return null
        if (on("sort_savefiles_by_content_enable", false)) d = File(d, content.name)
        if (on("sort_savefiles_enable", true)) d = File(d, core)
        return d
    }

    companion object {
        /** The cores followed, with the name RetroArch gives each one's folder. */
        val CORES = mapOf(
            "mgba" to "mGBA", "gambatte" to "Gambatte", "gearboy" to "Gearboy", "sameboy" to "SameBoy", "gpsp" to "gpSP", "vbam" to "VBA-M",
            "snes9x" to "Snes9x", "bsnes" to "bsnes", "fceumm" to "FCEUmm", "nestopia" to "Nestopia", "mesen" to "Mesen", "mesen-s" to "Mesen-S",
            "genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive", "mupen64plus_next_gles3" to "Mupen64Plus-Next", "parallel_n64" to "ParaLLEl N64",
            "pcsx_rearmed" to "PCSX-ReARMed",
        )
        /** A PlayStation core formats a memory card for a game before it is ever saved: that card holds nothing. */
        fun blanks() = Blanks(mapOf("retroarch.pcsx-rearmed" to { _, bytes -> Ps1Card.blank(bytes) }))
        val DISCS = setOf("segacd", "megacd", "neogeocd", "pcenginecd", "saturn", "dreamcast", "sega32x", "psx")
        private val PACKED = setOf("zip", "7z")

        /** The apps whose saves are kept beside the games ([beside]): melonDS, and melonDS Dual, which does it the same way. */
        fun isBeside(pkg: String) = pkg.startsWith("me.magnum.melonds") || pkg.startsWith("me.magnum.melondualds")

        /** `key = "value"` lines. */
        fun settings(text: String): Map<String, String> =
            text.lineSequence().mapNotNull { l -> Regex("""\s*([a-z0-9_]+)\s*=\s*"?([^"]*)"?\s*""").matchEntire(l)?.let { it.groupValues[1] to it.groupValues[2].trim() } }.toMap()

        /** A game's folder on the PC: the same for the same file name on every device, and plain letters whatever the name. */
        fun id(system: String, base: String): String {
            fun plain(s: String) = s.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }.joinToString("").replace(Regex("-+"), "-").trim('-')
            val name = java.text.Normalizer.normalize(base, java.text.Normalizer.Form.NFC)
            return listOf(plain(system).take(20), plain(name).take(32).trim('-'), Hashes.sha("$system\n${name.lowercase()}").take(10)).filter { it.isNotEmpty() }.joinToString("-")
        }
    }
}

/**
 * A Switch game's save in Eden or in Peanuts Native, through root. Both keep the same files, each under an account of
 * its own, so one is swapped for the other by its place alone; Animal Crossing holds the account inside and goes
 * through [AcnhPortable]. The parts are "save" and, for a game that also keeps one for the whole console, "device".
 */
class SwitchSaves(
    private val store: RootStore,
    /** Which account's save a game goes on with, once found: it is not to change because another grew larger. */
    private val chosen: MutableMap<String, String>,
    private val roms: String = "/data/media/0/ROMs",
) {
    fun eden(title: String, pkg: String, root: String): Found = found(title, pkg) {
        val users = store.users(root, title).filter { hex(it, 32) }
        val kept = chosen["$pkg/$title"]
        val own = users.filter { it != NOBODY }
        val user = kept?.takeIf { it in own || own.isEmpty() } ?: own.firstOrNull()
        // Its folder may be the very part a stopped swap has moved out: the account it was is remembered.
        val out = kept != null && own.isEmpty() && moving("save", title, pkg)
        val any = user ?: store.users(root, ".").firstOrNull { hex(it, 32) && it != NOBODY }
        when {
            !out && NOBODY in users && own.isEmpty() || users.isEmpty() && title == AcnhSave.TITLE -> listOf(SavePart("save", "$root/$NOBODY/$title", true)) to any
            any == null -> return Found.Not(Found.Why.PlayFirst)
            else -> {
                if (user != null) chosen["$pkg/$title"] = user
                (listOf(SavePart("save", "$root/$any/$title", true)) + listOfNotNull(SavePart("device", "$root/$NOBODY/$title", true).takeIf { NOBODY in users || moving("device", title, pkg) })) to any
            }
        }
    }

    fun peanuts(title: String, pkg: String, root: String, account: String): Found = found(title, pkg) {
        val both = store.has("$root/${title}_device") || moving("device", title, pkg)
        (listOf(SavePart("save", "$root/$title", true)) + listOfNotNull(SavePart("device", "$root/${title}_device", true).takeIf { both })) to account
    }

    private fun home(title: String, pkg: String) = "$roms/tandem/saves/switch-${title.lowercase()}/$pkg"

    /** Whether [part] is on its way in or out in a swap that was stopped: it belongs to the save though nothing is in its place. */
    private fun moving(part: String, title: String, pkg: String): Boolean {
        val home = home(title, pkg)
        return store.has("$home/journal") && (store.has("$home/old/$part") || store.has("$home/stage/$part"))
    }

    private inline fun found(title: String, pkg: String, parts: () -> Pair<List<SavePart>, String?>): Found {
        if (!hex(title, 16)) return Found.Not(Found.Why.Emulator)
        val (at, account) = try { parts() } catch (e: NoRoot) { return Found.Not(Found.Why.Root) }
        val t = title.lowercase()
        val home = home(title, pkg)
        val acnh = title.equals(AcnhSave.TITLE, true)
        return Found.Save(
            if (acnh) GameSave("switch-$t", ACNH, at, home, AcnhPortable.PORTABLE, AccountMap(account?.let { mapOf("account" to it) } ?: emptyMap()))
            else GameSave("switch-$t", "switch", at, home), store,
        )
    }

    companion object {
        const val NOBODY = "00000000000000000000000000000000"
        const val ACNH = "switch.acnh"
        fun converters() = Converters(listOf(AcnhPortable(ACNH, toPc = true), AcnhPortable(ACNH, toPc = false)))
        fun hex(s: String, n: Int) = s.length == n && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }
}
