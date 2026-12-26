package io.github.zahakj.tandem.saves

import java.io.ByteArrayInputStream
import java.io.IOException

/**
 * One kept save on the PC says so with a claim: a small file whose name tells its order number, its own id, the
 * device that made it, the hash of the save and the ids of the claims it was made from ([after]). The id is the
 * start of the SHA-256 of the claim's body, so a claim cut short, emptied or edited is told apart and left out.
 * [order] only sorts the history for pruning and showing; nothing is decided with it. The body also names the
 * claims further back that this one comes from (its line, [MOST_LINE] at most): since the id is a hash of the body,
 * a claim that names another was certainly made after it, whatever has been pruned in between.
 */
data class Claim(val order: Int, val id: String, val device: String, val hash: String, val after: List<String>) {
    val name: String get() = (listOf("%08d".format(order), id, device, hash) + after).joinToString("-")
    val folder: String get() = "$id-$device"

    companion object {
        const val MOST_AFTER = 8
        const val MOST_LINE = 240

        fun body(device: String, hash: String, after: List<String>, nonce: String, line: List<String> = emptyList()) =
            "tandem-claim 1\nsave $hash\ndevice $device\nnonce $nonce\nafter ${after.joinToString(" ")}\nline ${line.joinToString(" ")}\n"

        /** The claims [body] says it comes from, nearest first: the ones it was made from, then its line. */
        fun line(body: String): List<String> = body.split('\n').filter { it.startsWith("after ") || it.startsWith("line ") }
            .flatMap { it.substringAfter(' ').split(' ') }.filter { it.isNotEmpty() }

        fun id(body: String) = Hashes.sha(body).take(16)

        fun device(d: String) = d.length in 8..16 && Hashes.isHex(d)

        /** The claim a file name tells, or null when it isn't one (an unfinished or foreign file). */
        fun parse(name: String): Claim? {
            val p = name.split('-')
            if (p.size < 4 || p.size > 4 + MOST_AFTER) return null
            val order = p[0].takeIf { it.length == 8 && it.all(Char::isDigit) }?.toInt() ?: return null
            if (p[1].length != 16 || !Hashes.isHex(p[1]) || !device(p[2]) || !Hashes.isSha(p[3])) return null
            val after = p.drop(4)
            if (after.any { it.length != 16 || !Hashes.isHex(it) }) return null
            return Claim(order, p[1], p[2], p[3], after)
        }

        /** Whether [body] is this claim's own: it hashes to the id and says what the name says. */
        fun checks(c: Claim, body: String): Boolean {
            if (id(body) != c.id) return false
            val l = body.split('\n')
            return l.size == 7 && l[0] == "tandem-claim 1" && l[1] == "save ${c.hash}" && l[2] == "device ${c.device}" &&
                l[3].startsWith("nonce ") && l[4] == "after ${c.after.joinToString(" ")}" && l[5].startsWith("line") && l[6].isEmpty() &&
                l[5].removePrefix("line").split(' ').filter { it.isNotEmpty() }.let { ids -> ids.size <= MOST_LINE && ids.all { it.length == 16 && Hashes.isHex(it) } }
        }
    }
}

/** The claims in one place and the ones nothing was made from: one head is the current save, several are a question. */
class View(val claims: List<Claim>) {
    val heads: List<Claim> = claims.filter { c -> claims.none { c.id in it.after } }.sortedWith(compareBy({ -it.order }, { it.id }))
    fun claim(id: String) = claims.firstOrNull { it.id == id }
}

/**
 * The saves of one game in one lane of the PC's folder ([dir]): "<game>/shared" for every device, or
 * "<game>/only-<device>" for saves only their own device can use.
 *
 *   claims/<claim name>            written last; the save exists from then on
 *   saves/<id>-<device>/manifest   the snapshot ([Version])
 *   saves/<id>-<device>/<n>        its files, numbered in the manifest's order
 *   gone/<id>-<device>             a kept save being pruned; whoever sees it finishes the job
 *
 * Every kept save has its own folder and nothing in it is ever written twice, so no device can remove or change
 * what another is about to rely on. Two devices publishing at once make two claims; both stay, and both are heads.
 */
class RemoteSaves(private val store: SaveStore, private val dir: String, private val device: String, private val nonce: () -> String) {

    /**
     * What is there now. A head whose body doesn't check ([trusted] ones were checked before) is left out as if it
     * had never been written, and the heads are worked out again.
     */
    fun view(trusted: Set<String> = emptySet()): View {
        var claims = store.list("$dir/claims").filter { !it.folder }.mapNotNull { Claim.parse(it.name) }.distinctBy { it.id }
        while (true) {
            val v = View(claims)
            val bad = v.heads.filter { it.id !in trusted && !bodyChecks(it) }
            if (bad.isEmpty()) return v
            claims = claims - bad.toSet()
        }
    }

    /** Read twice before it is given up on: one read that ended early must not make a save look unwritten. */
    private fun bodyChecks(c: Claim): Boolean = body(c) != null

    private fun body(c: Claim): String? {
        for (i in 0 until 2) {
            val text = try { String(store.read("$dir/claims/${c.name}").use { it.upTo(8192) }, Charsets.UTF_8) } catch (e: SaveMissing) { return null }
            if (Claim.checks(c, text)) return text
        }
        return null
    }

    /** The claims [c] comes from, as its own body says; empty when the body can't be read whole. */
    fun line(c: Claim): List<String> = body(c)?.let(Claim::line).orEmpty()

    /** The snapshot [c] keeps. Throws [SaveDamaged] when it can't be read whole (pruned under us, or not ours). */
    fun version(c: Claim): Version {
        val bytes = try { store.read("$dir/saves/${c.folder}/manifest").use { it.upTo(Version.LONGEST + 1) } } catch (e: SaveMissing) { throw SaveDamaged("that save is no longer kept") }
        if (bytes.size > Version.LONGEST) throw SaveDamaged("description too long")
        return Version.parse(String(bytes, Charsets.UTF_8), c.hash)
    }

    /** [c]'s files, each read from the PC as asked for. The reader checks what it gets against the snapshot. */
    fun content(c: Claim, v: Version = version(c)): Content {
        val at = v.snapshot.files.withIndex().associate { (i, f) -> f.path to i }
        return Content(v.snapshot, v.time) { f ->
            try { store.read("$dir/saves/${c.folder}/${at.getValue(f.path)}") } catch (e: SaveMissing) { throw SaveDamaged("that save is no longer kept") }
        }
    }

    /** Whether [c]'s save can be read from the PC whole right now: every file, its length and its hash. */
    fun whole(c: Claim): Boolean = try {
        val v = version(c)
        val all = content(c, v)
        v.snapshot.hash == c.hash && v.snapshot.files.all { f -> all.open(f).use { Hashes.of(it) } == (f.sha to f.size) }
    } catch (e: SaveDamaged) { false } catch (e: SaveMissing) { false }

    /**
     * Keeps [content] as a new save made from [after]: its files, then its manifest, each read back, then (once
     * [still] says the save on the device is still the one being sent) its claim. Stopped anywhere before the claim,
     * nothing on the PC has changed for anyone; a folder left behind is swept by this device's next publish.
     * Returns null when [still] said no. [newerThan] is the highest order seen on the PC: a save kept beside the
     * current one is new to the PC whatever it was made from, and must not be the first to be pruned. [earlier] are
     * claims of saves this device itself held before this one: it knows they came first, and says so in the line.
     */
    fun publish(content: Content, deviceName: String, after: List<Claim>, newerThan: Int = 0, earlier: List<String> = emptyList(), still: () -> Boolean = { true }): Claim? {
        sweep()
        val parents = after.sortedWith(compareBy({ -it.order }, { it.id })).take(Claim.MOST_AFTER).map { it.id }
        // The line is each parent's own line, taken in turns so that neither side of a meeting is cut off first.
        val lines = after.sortedWith(compareBy({ -it.order }, { it.id })).take(Claim.MOST_AFTER).map { line(it) }
        val further = (0 until (lines.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lines.mapNotNull { it.getOrNull(i) } }
        val body = Claim.body(device, content.snapshot.hash, parents, nonce(), (earlier + further).distinct().filter { it !in parents }.take(Claim.MOST_LINE))
        val claim = Claim(maxOf(after.maxOfOrNull { it.order } ?: 0, newerThan) + 1, Claim.id(body), device, content.snapshot.hash, parents)
        val folder = "$dir/saves/${claim.folder}"
        try {
            // First of all the folder says which claim it is for, so a folder left behind can be told from a kept save.
            val says = claim.name.toByteArray(Charsets.UTF_8)
            store.put("$folder/claim", Hashes.sha(says)) { ByteArrayInputStream(says) }
            content.snapshot.files.forEachIndexed { i, f -> store.put("$folder/$i", f.sha) { content.open(f) } }
            val manifest = Version(content.snapshot, device, deviceName, content.time).text().toByteArray(Charsets.UTF_8)
            store.put("$folder/manifest", Hashes.sha(manifest)) { ByteArrayInputStream(manifest) }
            if (!still()) { store.delete(folder); return null }
        } catch (e: IOException) {
            runCatching { store.delete(folder) }
            throw e
        }
        val b = body.toByteArray(Charsets.UTF_8)
        // From here the claim may be there even if we are told it failed: the next look finds it and reads as the same save.
        store.put("$dir/claims/${claim.name}", Hashes.sha(b)) { ByteArrayInputStream(b) }
        return claim
    }

    /**
     * Folders this device began and never claimed. Another device's are left alone: it may be writing one now. A
     * listing may be a change late, so a folder goes only when its claim, asked for by name, isn't there.
     */
    private fun sweep() {
        val mine = store.list("$dir/saves").filter { it.folder && it.name.endsWith("-$device") }
        if (mine.isEmpty()) return
        val claimed = store.list("$dir/claims").mapNotNull { Claim.parse(it.name)?.folder }.toSet()
        for (f in mine) {
            if (f.name in claimed) continue
            val name = try { String(store.read("$dir/saves/${f.name}/claim").use { it.upTo(1024) }, Charsets.UTF_8) } catch (e: SaveMissing) { null }
            val c = name?.let(Claim::parse)?.takeIf { it.folder == f.name }
            val there = c != null && try { store.read("$dir/claims/${c.name}").close(); true } catch (e: SaveMissing) { false }
            if (there) continue
            store.delete("$dir/saves/${f.name}")
        }
    }

    /**
     * Keeps the heads (never pruned: an unanswered question keeps every side) and the newest others up to [keep] in
     * all, and removes the rest, oldest first, so a claim never outlives one made from it. A removal is marked first
     * (gone/), then the claim goes, then the folder; stopped anywhere, the next prune by any device finishes it.
     */
    fun prune(keep: Int) {
        for (g in store.list("$dir/gone")) finish(g.name)
        val v = view()
        val others = (v.claims - v.heads.toSet()).sortedWith(compareBy({ -it.order }, { it.id }))
        val drop = others.drop((keep - v.heads.size).coerceAtLeast(0)).sortedBy { it.order }
        for (c in drop) {
            val mark = c.name.toByteArray(Charsets.UTF_8)
            store.put("$dir/gone/${c.folder}", Hashes.sha(mark)) { ByteArrayInputStream(mark) }
            finish(c.folder)
        }
    }

    private fun finish(folder: String) {
        val name = try { String(store.read("$dir/gone/$folder").use { it.upTo(1024) }, Charsets.UTF_8) } catch (e: SaveMissing) { return }
        val c = Claim.parse(name)
        // A mark that isn't whole names nothing: it is removed and the save it was for stays.
        if (c != null && c.folder == folder) {
            store.delete("$dir/claims/${c.name}")
            store.delete("$dir/saves/$folder")
        }
        store.delete("$dir/gone/$folder")
    }
}
