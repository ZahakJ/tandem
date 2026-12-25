package io.github.zahakj.tandem.remote

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption

/**
 * Names from a PC never decide where a file lands. [name] and [path] refuse anything that isn't a plain name on every
 * kind of storage (internal, FAT and exFAT cards): "..", slashes, control and direction marks, reserved names, names
 * that are too long. [inside] is the last word before anything is written: the place must be under the chosen folder,
 * with no link on the way. Pure apart from [inside].
 */
object SafePath {
    private const val LONGEST_NAME = 240
    private const val LONGEST_PATH = 900
    private const val DEEPEST = 12
    private const val FORBIDDEN = "\"*:<>?\\|/"
    private val RESERVED = setOf("con", "prn", "aux", "nul", "conin$", "conout$") + (1..9).flatMap { listOf("com$it", "lpt$it") }

    /** Whether [n] can be a file's or folder's name here. */
    fun name(n: String): Boolean {
        if (n.isEmpty() || n == "." || n == "..") return false
        if (n.toByteArray(Charsets.UTF_8).size > LONGEST_NAME) return false
        if (n.any { it < ' ' || it == '\u007f' || it in FORBIDDEN || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' || it == '\u200e' || it == '\u200f' || it == '\ufffd' }) return false
        // Lone halves of a character can't be written as a name.
        if (n.indices.any { i -> n[i].isSurrogate() && !(n[i].isHighSurrogate() && i + 1 < n.length && n[i + 1].isLowSurrogate()) && !(n[i].isLowSurrogate() && i > 0 && n[i - 1].isHighSurrogate()) }) return false
        if (n.endsWith('.') || n.endsWith(' ') || n.startsWith(' ')) return false
        return n.substringBefore('.').trim().lowercase() !in RESERVED
    }

    /** Whether [p] is a relative path of such names. */
    fun path(p: String): Boolean {
        if (p.isEmpty() || p.length > LONGEST_PATH) return false
        val parts = p.split('/')
        return parts.size <= DEEPEST && parts.all(::name)
    }

    /** What a sheet or playlist beside [sheet] means by [entry]: a path in the shared folder, or null when it leads elsewhere. */
    fun beside(sheet: String, entry: String): String? {
        val e = entry.replace('\\', '/').removePrefix("./")
        if (!path(e)) return null
        val dir = sheet.substringBeforeLast('/', "")
        return if (dir.isEmpty()) e else "$dir/$e"
    }

    /** [relative] under [root], or an [IOException] when it would be anywhere else or goes through a link. */
    fun inside(root: File, relative: String): File {
        if (!path(relative)) throw IOException("unsafe name")
        val top = root.canonicalFile
        var at = top
        for (part in relative.split('/')) {
            at = File(at, part)
            if (Files.isSymbolicLink(at.toPath())) throw IOException("link in the way")
        }
        val real = at.canonicalPath
        if (!real.startsWith(top.path.trimEnd('/') + "/")) throw IOException("outside the folder")
        if (Files.exists(at.toPath(), LinkOption.NOFOLLOW_LINKS) && !at.isFile && !at.isDirectory) throw IOException("not a plain file")
        return at
    }
}
