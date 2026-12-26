package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.AcnhSave
import java.io.File
import java.nio.file.Files

/**
 * Animal Crossing: New Horizons holds its island owner's account inside main.dat, so its save can't simply be
 * copied to a device with another account. On the PC it is kept with [NEUTRAL] in the account's place (kind
 * [PORTABLE]); each device puts its own account in on the way down and takes it out on the way up, with
 * [AcnhSave.swapUser], which refuses anything but a 3.0.x save whose hashes check and which holds the account once.
 *
 * Only an island with one resident is converted: each resident has an account of their own and only one would be
 * rewritten, so a save with more than one Villager folder is refused whole (and kept for its own device). The
 * neutral form is a kind no device plays, made in memory and written only to the PC, so a conversion stopped part
 * way never leaves it where a game would load it.
 */
class AcnhPortable(private val local: String, private val toPc: Boolean, private val token: String = "account") : SaveConverter {
    override val from: String get() = if (toPc) local else PORTABLE
    override val to: String get() = if (toPc) PORTABLE else local

    override fun convert(files: Map<String, ByteArray>, accounts: AccountMap): Map<String, ByteArray> {
        val own = accounts.ids[token]?.takeIf { it.length == 32 && Hashes.isHex(it.lowercase()) } ?: throw SaveRefusal(Refusal.NoAccount)
        val mains = files.keys.filter { it.substringAfterLast('/') == "main.dat" }
        val main = mains.singleOrNull() ?: throw SaveRefusal(Refusal.NotConvertible, "no single main.dat")
        val dir = main.substringBeforeLast('/', "")
        fun beside(name: String) = if (dir.isEmpty()) name else "$dir/$name"
        val header = files[beside("mainHeader.dat")] ?: throw SaveRefusal(Refusal.NotConvertible, "no mainHeader.dat")
        val residents = files.keys.filter { it.startsWith(beside("Villager")) }.map { it.removePrefix(beside("")).substringBefore('/') }.toSet()
        if (residents.size != 1) throw SaveRefusal(Refusal.NotConvertible, "${residents.size} residents")
        val (old, new) = if (toPc) own to NEUTRAL else NEUTRAL to own
        if (header.size < 0x300) throw SaveRefusal(Refusal.NotConvertible, "header too short")
        // The id going in must not be there already: afterwards it is there exactly once, and the other not at all.
        if (holds(AcnhSave.crypt(header, files.getValue(main)), AcnhSave.uid(new))) throw SaveRefusal(Refusal.NotConvertible, "already holds the other id")
        val tmp = Files.createTempDirectory("tandem-acnh").toFile()
        try {
            File(tmp, "mainHeader.dat").writeBytes(header)
            File(tmp, "main.dat").writeBytes(files.getValue(main))
            try { AcnhSave.swapUser(tmp, old, new) } catch (e: IllegalArgumentException) { throw SaveRefusal(Refusal.NotConvertible, e.message.orEmpty()) }
            return files + (main to File(tmp, "main.dat").readBytes())
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun holds(hay: ByteArray, needle: ByteArray): Boolean {
        outer@ for (i in 0..hay.size - needle.size) {
            for (j in needle.indices) if (hay[i + j] != needle[j]) continue@outer
            return true
        }
        return false
    }

    companion object {
        const val PORTABLE = "switch.acnh.portable"
        /** "TANDEM-PORTABLE!" in ASCII: text where an account's number is, which no console or emulator hands out. */
        const val NEUTRAL = "54414E44454D2D504F525441424C4521"
    }
}
