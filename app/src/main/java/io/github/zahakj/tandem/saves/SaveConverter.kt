package io.github.zahakj.tandem.saves

import java.io.ByteArrayInputStream

/** Why a save can't go between this device and the others. It is never a reason to lose it: see [Outcome.KeptForThisDevice]. */
enum class Refusal {
    /** The other save is of another kind and nothing tested turns one into the other. */
    NoConverter,
    /** The converter looked at this save and won't touch it (a game version it doesn't know, more than one player in it). */
    NotConvertible,
    /** The save is tied to an account and this device has none to give it. */
    NoAccount,
    /** A file's name can't be kept safely on the PC or on this device. */
    UnsafeNames,
    /** The other save has a part this device has nowhere to put. */
    UnknownPart,
    /** Too large to convert. */
    TooLarge,
}

class SaveRefusal(val why: Refusal, detail: String = "") : Exception("$why $detail".trim())

/**
 * The same game's save lives under a different user or profile id on each device. Where a part of the save sits is
 * the device's own business ([SavePart]) and never enters a snapshot. Where an id is a folder or file name inside the
 * save, it is swapped for "@<token>" on the way to the PC and for this device's own id on the way back, so the save
 * hashes the same everywhere and lands under the right id. [ids] is token to this device's id.
 */
class AccountMap(val ids: Map<String, String> = emptyMap()) {
    init { require(ids.keys.all { TOKEN.matches(it) } && ids.values.all { it.isNotEmpty() }) { "bad account map" } }

    fun out(path: String): String = path.split('/').joinToString("/") { seg ->
        if (seg.startsWith("@")) throw SaveRefusal(Refusal.UnsafeNames, "a name that starts with @")
        ids.entries.firstOrNull { it.value.equals(seg, ignoreCase = true) }?.let { "@${it.key}" } ?: seg
    }

    fun back(path: String): String = path.split('/').joinToString("/") { seg ->
        if (!seg.startsWith("@")) seg else ids[seg.drop(1)] ?: throw SaveRefusal(Refusal.NoAccount, seg)
    }

    companion object { private val TOKEN = Regex("[a-z][a-z0-9]{0,15}") }
}

/**
 * Turns a save of kind [from] into kind [to]. Only a converter here, tested on made-up saves, lets two kinds meet;
 * without one both saves are kept and neither is changed. It works on copies in memory and must give the same
 * result for the same input. It throws [SaveRefusal] for a save it won't touch.
 */
interface SaveConverter {
    val from: String
    val to: String
    fun convert(files: Map<String, ByteArray>, accounts: AccountMap): Map<String, ByteArray>
}

class Converters(private val all: List<SaveConverter> = emptyList()) {
    /** [content] as kind [to]: itself when it already is. Throws [SaveRefusal]. */
    fun convert(content: Content, to: String, accounts: AccountMap): Content {
        val from = content.snapshot.kind
        if (from == to) return content
        val c = all.firstOrNull { it.from == from && it.to == to } ?: throw SaveRefusal(Refusal.NoConverter, "$from to $to")
        if (content.snapshot.bytes > LARGEST) throw SaveRefusal(Refusal.TooLarge)
        val input = content.snapshot.files.associate { f ->
            val b = content.open(f).use { it.readBytes() }
            if (Hashes.sha(b) != f.sha) throw SaveBusy()
            f.path to b
        }
        val out = c.convert(input, accounts)
        val snap = try { Snapshot(to, out.map { (p, b) -> SaveFile(p, b.size.toLong(), Hashes.sha(b)) }) } catch (e: SaveDamaged) { throw SaveRefusal(Refusal.UnsafeNames) }
        return Content(snap, content.time) { f -> ByteArrayInputStream(out.getValue(f.path)) }
    }

    companion object { const val LARGEST = 256L * 1024 * 1024 }
}
