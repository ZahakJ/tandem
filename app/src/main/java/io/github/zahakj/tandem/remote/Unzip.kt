package io.github.zahakj.tandem.remote

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Unpacks a .zip that came from a PC, trusting nothing in it: names go through [SafePath], the sizes it promises are
 * added up first and must fit, and no entry may grow past what it promised (zip bombs). Nothing already there is
 * replaced. Pure.
 */
object Unzip {
    class TooMuch : IOException("too much inside")
    class NoRoom : IOException("no room")
    private const val MOST_ENTRIES = 3_000
    /** A real disc image shrinks at most this much; beyond it, and beyond [SMALL], it isn't a game. */
    private const val RATIO = 250L
    private const val SMALL = 512L * 1024 * 1024

    /** The files unpacked, relative to [into], which must be empty. [step] may throw to stop. */
    fun unpack(zip: File, into: File, room: Long, step: () -> Unit = {}): List<String> {
        val out = ArrayList<String>()
        ZipFile(zip).use { z ->
            if (z.size() > MOST_ENTRIES) throw TooMuch()
            val entries = z.entries().asSequence().filter { !it.isDirectory }.toList()
            var total = 0L
            for (e in entries) {
                if (!SafePath.path(e.name)) throw IOException("unsafe name")
                if (e.size < 0) throw IOException("no size")
                total += e.size
                if (total < 0 || (total > SMALL && total > zip.length() * RATIO)) throw TooMuch()
            }
            if (total > room) throw NoRoom()
            val seen = HashSet<String>()
            val buf = ByteArray(256 * 1024)
            for (e in entries) {
                val parts = e.name.split('/')
                if (parts.any { it.startsWith(".") } || parts.first() == "__MACOSX") continue
                if (!seen.add(e.name.lowercase())) throw IOException("the same name twice")
                val to = SafePath.inside(into, e.name)
                to.parentFile?.mkdirs()
                if (!to.createNewFile()) throw IOException("already there")
                var left = e.size
                z.getInputStream(e).use { i ->
                    to.outputStream().use { o ->
                        while (true) {
                            step()
                            val n = i.read(buf)
                            if (n < 0) break
                            left -= n
                            if (left < 0) throw TooMuch()
                            o.write(buf, 0, n)
                        }
                        o.fd.sync()
                    }
                }
                if (left != 0L) throw IOException("cut short")
                out += e.name
            }
        }
        if (out.isEmpty()) throw IOException("nothing inside")
        return out
    }
}
