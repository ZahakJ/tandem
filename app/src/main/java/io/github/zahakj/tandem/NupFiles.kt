package io.github.zahakj.tandem

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * Peanuts Native's `.nup` packages: one file holding a Switch game's base, updates and add-ons (the NUP format,
 * format 1). A game Peanuts keeps only as a .nup sits in a folder named after it, with the folder it builds in beside
 * it: `switch/Some Game/Some Game.nup` and `switch/Some Game/<title ID>-work/`.
 */
object NupFiles {
    const val EXT = "nup"

    /** `0100ABCD12340000-work`: the folder Peanuts builds a game in, named for its title ID. */
    private val WORK = Regex("([0-9A-Fa-f]{16})-work")

    fun isNup(name: String): Boolean = name.substringAfterLast('.', "").equals(EXT, ignoreCase = true)

    /** The title ID a build folder's name gives, upper case; null for any other folder. */
    fun workId(dirName: String): String? = WORK.matchEntire(dirName)?.groupValues?.get(1)?.uppercase()

    /** A Switch 2 game (its title ID starts 04): only the custom Peanuts Native build plays those. */
    fun switch2(titleId: String?): Boolean = titleId?.startsWith("04") == true

    /** A title ID in a dump's name, as dumping tools write it: "Game [0100ABCD12340000][v0].nsp". */
    private val NAME_ID = Regex("""\[([0-9A-Fa-f]{16})]""")

    /**
     * The base game's title ID in a file name, upper case, or null when it has none. An update's (…800) or an
     * add-on's (…1xxx above it) stands for its base game, so its low 13 bits are cleared.
     */
    fun idInName(name: String): String? {
        val id = NAME_ID.find(name)?.groupValues?.get(1)?.toULong(16) ?: return null
        return "%016X".format((id and 0x1FFFUL.inv()).toLong())
    }

    private val switch2Known =ConcurrentHashMap<String, Boolean>()
    @Volatile private var switch2Libs: Any? = null

    /**
     * Whether [game] is a Switch 2 game, for its case and cartridge: by its own title ID (a Peanuts package's), else by
     * the row Peanuts Native keeps for it (an unpacked dump has no ID of its own). Only what is in memory is read, and
     * the answer is kept until Peanuts' library is read again.
     */
    fun isSwitch2(game: Game): Boolean {
        if (game.platform.id != "switch") return false
        val libs = PeanutsNative.libraries
        if (switch2Libs !== libs) { switch2Known.clear(); switch2Libs = libs }
        return switch2Known.getOrPut(game.key) { isSwitch2(game.platform.id, game.titleId, game.file.path, game.title, libs) }
    }

    /**
     * The rule behind [isSwitch2]: a game is a Switch 2 game only when its title ID starts 04. The ID is the game's
     * own (a Peanuts package's, from its build folder or header), else a `[04…]` tag in its file's name, else the one
     * Peanuts Native lists for it ([libs], by its file, its imported folder or its name). With none of those (a plain
     * dump, Peanuts unread) it is a Switch game. A package (.nup) is no sign either way: Switch games are packed too.
     */
    internal fun isSwitch2(platformId: String, titleId: String?, path: String, title: String, libs: Map<String, Map<String, PeanutsNative.Entry>>): Boolean {
        if (platformId != "switch") return false
        titleId?.takeIf { it.isNotBlank() }?.let { return switch2(it) }
        idInName(path.substringAfterLast('/'))?.let { return switch2(it) }
        // The row a game's own file or folder has decides, in whichever app lists it; a match by name alone only
        // counts when no app lists the file itself.
        val row = libs.values.firstNotNullOfOrNull { lib -> PeanutsNative.match(lib, path, title, byName = false) }
            ?: libs.values.firstNotNullOfOrNull { lib -> PeanutsNative.match(lib, path, title) }
        return switch2(row?.titleId)
    }

    /** An update or add-on tag in a dump's name: "[UPD1.41]", "[UPD]", "[DLC Extra Pack]". */
    private val ADD_ON_TAG = Regex("""\[(?:UPD|DLC)""", RegexOption.IGNORE_CASE)

    /** A Switch title ID anywhere in a name, however a dump tool sets it off: "[0100ABCD12340800]", ".0100ABCD12340800.v1048576". */
    private val ANY_ID = Regex("""(?<![0-9A-Fa-f])(0[14][0-9A-Fa-f]{14})(?![0-9A-Fa-f])""")

    /**
     * Whether a dump's file name says it is a game's update or add-on, not a game: an update or add-on tag, or a title
     * ID whose low 13 bits aren't zero (a base game's are; an update's is the base's plus 0x800, an add-on's the base's
     * plus 0x1000 and its number). A name that says neither is a game.
     */
    fun isAddOn(name: String): Boolean {
        if (ADD_ON_TAG.containsMatchIn(name)) return true
        val id = ANY_ID.find(name)?.groupValues?.get(1)?.toULong(16) ?: return false
        return id and 0x1FFFUL != 0UL
    }

    private val read = ConcurrentHashMap<String, Pair<Long, String?>>()

    /** [file]'s title ID from its header, read once per file and size (two small reads). Null if it isn't a NUP file. */
    fun titleId(file: File): String? {
        val size = file.length()
        read[file.path]?.takeIf { it.first == size }?.let { return it.second }
        val id = runCatching { RandomAccessFile(file, "r").use { f -> titleId { off, n -> ByteArray(n).also { f.seek(off); f.readFully(it) } } } }.getOrNull()
        read[file.path] = size to id
        return id
    }

    /**
     * The title ID in a NUP file read through [at] (offset, length): the base package's, else the first package's.
     * The superblock (0x80 bytes) gives the TOC's offset and the package count; the package records follow the TOC's
     * 0x30-byte header, 0x40 bytes each, the title ID first and the kind (0 base) at 0x18.
     */
    internal fun titleId(at: (Long, Int) -> ByteArray): String? {
        val sb = ByteBuffer.wrap(at(0, 0x80)).order(ByteOrder.LITTLE_ENDIAN)
        if (sb.get(0) != 'N'.code.toByte() || sb.get(1) != 'U'.code.toByte() || sb.get(2) != 'P'.code.toByte() || sb.get(3) != 1.toByte()) return null
        val toc = sb.getLong(8)
        val packages = sb.getInt(72).coerceIn(0, 16)
        if (toc < 0x80 || packages == 0) return null
        val recs = ByteBuffer.wrap(at(toc + 0x30, 0x40 * packages)).order(ByteOrder.LITTLE_ENDIAN)
        val base = (0 until packages).firstOrNull { recs.get(it * 0x40 + 0x18).toInt() == 0 } ?: 0
        return "%016X".format(recs.getLong(base * 0x40))
    }
}
