package io.github.zahakj.tandem.saves

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/** Where one part of a game's save is on this device: a folder that is all save, or one file. */
data class SavePart(val name: String, val path: String, val folder: Boolean)

/**
 * One game's save on this device. [id] is its folder on the PC; [kind] is how this device's app keeps it and
 * [shared] the kind the PC keeps for every device (the same unless the save has to be converted to travel). [parts]
 * are where it lives here ("user", "device": the account's id is in [SavePart.path], not in the save). [home] is a
 * folder of Tandem's own on the same storage, for the copy being brought in, the saves replaced and what was agreed.
 */
class GameSave(
    val id: String, val kind: String, val parts: List<SavePart>, val home: String,
    val shared: String = kind, val accounts: AccountMap = AccountMap(),
) {
    init {
        require(Snapshot.kind(kind) && Snapshot.kind(shared)) { "bad kind" }
        require(parts.isNotEmpty() && parts.map { it.name }.toSet().size == parts.size && parts.all { PART.matches(it.name) }) { "bad parts" }
    }
    private companion object { val PART = Regex("[a-z][a-z0-9]{0,15}") }
}

/** What this device last agreed on with the PC in one lane: its own save's hash, the PC's, and the PC's claim. */
/**
 * How much a save holds, without knowing its format: how many files, and how many bytes that are not filler (0x00
 * or 0xFF, which is what unused space in a card or a save file is made of).
 */
data class Holds(val files: Int, val solid: Long) {
    /**
     * Whether a save holding [now] has lost most of what this one held: under a quarter of the bytes that aren't
     * filler, or under a third of the files of a save of several. Ordinary play, one slot deleted of several, and a
     * game that rewrites or packs its save stay well inside this; a card just formatted, or a folder made anew, doesn't.
     */
    fun mostlyGoneIn(now: Holds): Boolean = (solid >= LEAST && now.solid * 4 < solid) || (files >= 4 && now.files * 3 < files)

    companion object {
        /** Under this many bytes that aren't filler there is too little to compare with. */
        const val LEAST = 256L

        fun of(c: Content): Holds {
            var solid = 0L
            val buf = ByteArray(64 * 1024)
            for (f in c.snapshot.files) c.open(f).use { s ->
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    for (i in 0 until n) { val b = buf[i].toInt(); if (b != 0 && b != -1) solid++ }
                }
            }
            return Holds(c.snapshot.files.size, solid)
        }
    }
}

/** What both sides held when they last agreed; [held] is how much the save here held then, when that was measured. */
data class Agreed(val local: String, val remote: String, val claim: String, val held: Holds? = null)

/**
 * A save of this device as it was last seen whole on the PC: in which lane, under which hash there, by which claim,
 * and the claims since shown to come from that one ([after], the newest [MOST] of them). Each of those names its
 * way back to the claim, so it was made after this save whatever the PC has been through.
 */
data class Sent(val lane: String, val remote: String, val claim: String, val after: List<String> = emptyList()) {
    companion object { const val MOST = 64 }
}

/**
 * What is remembered between runs. [safe] are saves of this device that were whole on the PC once. That is never
 * taken as their being there now: it only says where to look, and what came after them.
 */
data class Memory(val agreed: Map<String, Agreed> = emptyMap(), val safe: Map<String, Sent> = emptyMap())

/**
 * The device's side: reading the save as a snapshot, and putting another in its place so that a stop at any step
 * leaves a whole save and the next run finishes or undoes the swap. Under [GameSave.home]:
 *
 *   memory                 what was agreed ([Memory])
 *   stage/<part>...        the save being brought in, checked file by file before anything moves
 *   backups/<n>-<hash>/    every save that was replaced, whole, newest [KEEP] (and any not yet on the PC)
 *   journal                written once stage and backup are whole; while it is there a swap is under way
 *   old/<part>             the folders moved out during the swap, until it is done
 *
 * A part that is one file is never moved out: the new one takes its place in one step ([LocalStore.swap]), so there is
 * a whole save there at every moment. A folder can't be replaced in one step; between its two moves nothing is there,
 * and [recover] ends the swap before the game may start and when Tandem starts.
 */
class LocalSave(private val store: LocalStore, private val game: GameSave, private val nonce: () -> String) {
    private val home = game.home

    /** A file of the save: its place in the snapshot, and where it is here. */
    private class Found(val file: SaveFile, val at: String, val modified: Long)

    private fun find(): List<Found> = game.parts.flatMap { p ->
        if (p.folder) store.walk(p.path).map { (rel, e) -> Triple("${p.name}/${game.accounts.out(rel)}", "${p.path}/$rel", e) }
        else listOfNotNull(store.entry(p.path)?.takeIf { !it.folder }?.let { Triple(p.name, p.path, it) })
    }.map { (path, at, e) ->
        val (sha, n) = try { Hashes.of(store.read(at)) } catch (e: SaveMissing) { throw SaveBusy() }
        // Not the length it was listed with: it is being written, or the read ended early. Never taken for the save.
        if (n != e.size) throw SaveBusy()
        Found(SaveFile(path, n, sha), at, e.modified)
    }

    /** The save as it is now, or null when there is none or nothing in it. Throws [SaveRefusal] for names that can't be kept. */
    fun read(): Content? {
        val found = find()
        val snap = try { Snapshot(game.kind, found.map { it.file }) } catch (e: SaveDamaged) { throw SaveRefusal(Refusal.UnsafeNames, e.message.orEmpty()) }
        if (snap.empty) return null
        val at = found.associate { it.file.path to it.at }
        return Content(snap, found.maxOf { it.modified }) { f -> store.read(at.getValue(f.path)) }
    }

    /** Where [path] of a snapshot goes under [root] ("" for its real place). Throws [SaveRefusal]. */
    private fun place(path: String, root: String?): String {
        val part = game.parts.firstOrNull { it.name == path.substringBefore('/') } ?: throw SaveRefusal(Refusal.UnknownPart, path.substringBefore('/'))
        val base = if (root == null) part.path else "$root/${part.name}"
        if (!part.folder) { if ('/' in path) throw SaveRefusal(Refusal.UnknownPart, path); return base }
        if ('/' !in path) throw SaveRefusal(Refusal.UnknownPart, path)
        return "$base/${game.accounts.back(path.substringAfter('/'))}"
    }

    /** A file of Tandem's own, whole: its last line is the hash of the rest. Read twice before it is given up on. */
    private fun sealed(path: String): String? {
        for (i in 0 until 2) {
            val text = try { String(store.read(path).use { it.readBytes() }, Charsets.UTF_8) } catch (e: SaveMissing) { return null }
            val body = text.substringBeforeLast("sum ", "")
            if (text == body + "sum ${Hashes.sha(body)}\n") return body
        }
        throw SaveDamaged("${path.substringAfterLast('/')} can't be read")
    }

    private fun seal(body: String) = (body + "sum ${Hashes.sha(body)}\n").toByteArray(Charsets.UTF_8)

    /** Whether a swap was begun and not finished: [recover] finishes it. */
    fun swapping(): Boolean = store.has("$home/journal")

    fun memory(): Memory {
        val text = sealed("$home/memory") ?: beside("$home/memory") ?: return Memory()
        val agreed = HashMap<String, Agreed>(); val safe = HashMap<String, Sent>()
        for (l in text.split('\n')) {
            val p = l.split(' ')
            if (p[0] == "agreed" && p.size == 5) agreed[p[1]] = Agreed(p[2], p[3], p[4])
            if (p[0] == "agreed" && p.size == 7) agreed[p[1]] = Agreed(p[2], p[3], p[4], p[5].toIntOrNull()?.let { n -> p[6].toLongOrNull()?.let { Holds(n, it) } })
            if (p[0] == "safe" && p.size >= 5) safe[p[1]] = Sent(p[2], p[3], p[4], p.drop(5))
        }
        return Memory(agreed, safe)
    }

    /** Remembers [m], keeping of [Memory.safe] only what is still here (the save in place and the ones replaced). */
    fun remember(m: Memory, current: String?) {
        val here = backups().map { it.second }.toSet() + listOfNotNull(current)
        val text = buildString {
            for ((lane, a) in m.agreed.toSortedMap()) append("agreed $lane ${a.local} ${a.remote} ${a.claim}" + (a.held?.let { " ${it.files} ${it.solid}" } ?: "") + "\n")
            for ((h, s) in m.safe.filterKeys { it in here }.toSortedMap()) append((listOf("safe", h, s.lane, s.remote, s.claim) + s.after).joinToString(" ") + "\n")
        }
        replace("$home/memory", seal(text))
    }

    /**
     * A small file of Tandem's own, replaced whole: written beside, read back, the old one moved away only then.
     * Stopped between the last two steps, the new one is still there beside, whole, and [beside] finds it.
     */
    private fun replace(path: String, bytes: ByteArray) {
        val dir = path.substringBeforeLast('/'); val name = path.substringAfterLast('/')
        // One left from a run stopped earlier is older than what is in place now, and must never be taken for it.
        if (store.has(path)) for (e in store.list(dir)) if (!e.folder && e.name.startsWith("$name.")) store.delete("$dir/${e.name}")
        val tmp = "$path.${nonce()}"
        store.put(tmp, Hashes.sha(bytes)) { ByteArrayInputStream(bytes) }
        store.delete(path)
        store.rename(tmp, path)
    }

    /** The one whole copy written beside [path] when [path] itself is gone: a replacement stopped before its last step. */
    private fun beside(path: String): String? {
        val dir = path.substringBeforeLast('/'); val name = path.substringAfterLast('/')
        val one = store.list(dir).filter { !it.folder && it.name.startsWith("$name.") }.singleOrNull() ?: return null
        val text = try { sealed("$dir/${one.name}") } catch (e: SaveDamaged) { null } ?: return null
        try { store.rename("$dir/${one.name}", path) } catch (e: IOException) { SaveTrouble.saw("A note not put in its place", e) }
        return text
    }

    /** The saves replaced so far, oldest first: number and hash. */
    fun backups(): List<Pair<Int, String>> = store.list("$home/backups").filter { it.folder }.mapNotNull { e ->
        val n = e.name.substringBefore('-').toIntOrNull() ?: return@mapNotNull null
        val h = e.name.substringAfter('-', "").takeIf(Hashes::isSha) ?: return@mapNotNull null
        n to h
    }.sortedBy { it.first }

    /** A replaced save, to look at or bring back. Each file is checked by whoever reads it. */
    fun backup(hash: String): Content? {
        val (n, h) = backups().lastOrNull { it.second == hash } ?: return null
        val dir = "$home/backups/%06d-$h".format(n)
        val files = store.walk(dir).map { (rel, e) -> val (sha, size) = Hashes.of(store.read("$dir/$rel")); Triple(SaveFile(rel, size, sha), "$dir/$rel", e.modified) }
        val snap = Snapshot(game.kind, files.map { it.first })
        if (snap.hash != hash) throw SaveDamaged("a kept save doesn't check")
        return Content(snap, files.maxOfOrNull { it.third } ?: 0) { f -> store.read("$dir/${f.path}") }
    }

    /** Copies [c] into the backups unless it is there already; whole and checked before it gets its name. */
    private fun keep(c: Content) {
        val all = backups()
        if (all.any { it.second == c.snapshot.hash }) return
        val part = "$home/backups/part-${nonce()}"
        try {
            for (f in c.snapshot.files) store.put("$part/${f.path}", f.sha) { c.open(f) }
        } catch (e: java.io.IOException) { runCatching { store.delete(part) }; throw e }
        store.rename(part, "$home/backups/%06d-${c.snapshot.hash}".format((all.lastOrNull()?.first ?: 0) + 1))
    }

    /**
     * Removes replaced saves older than the newest [keep], and of those only the ones [safe] says may go. The newest
     * [keep] are never touched, whatever [safe] would say of them.
     */
    fun prune(keep: Int = KEEP, safe: (String) -> Boolean) {
        for (e in store.list("$home/backups")) if (e.name.startsWith("part-")) store.delete("$home/backups/${e.name}")
        val all = backups()
        for ((n, h) in all.take((all.size - keep).coerceAtLeast(0))) if (safe(h)) store.delete("$home/backups/%06d-$h".format(n))
    }

    /**
     * Puts [new] (already of this device's kind) in the save's place. [expect] is the hash the decision was made on
     * (null: no save here): the save is hashed again, and if it is something else nothing happens and false comes
     * back, to decide again. The save being replaced is copied to the backups and checked first. False as well when
     * its game wrote while it was being replaced: what the game wrote is in place again then.
     */
    fun install(new: Content, expect: String?): Boolean {
        check(new.snapshot.kind == game.kind) { "not this device's kind of save" }
        recover()
        store.delete("$home/stage")
        var files = emptyList<SaveFile>()
        try {
            for (f in new.snapshot.files) {
                val at = place(f.path, "$home/stage")
                try { store.put(at, f.sha) { new.open(f) } } catch (e: SaveBusy) { throw SaveDamaged("not the save it says it is") }
            }
            val now = read()
            if (now?.snapshot?.hash != expect) { store.delete("$home/stage"); return false }
            // An empty file is no save, but it is what was there.
            files = now?.snapshot?.files ?: find().map { it.file }
            if (now != null) keep(now)
        } catch (e: Exception) {
            runCatching { store.delete("$home/stage") }
            throw e
        }
        val has = new.snapshot.files.map { it.path.substringBefore('/') }.toSet()
        val had = game.parts.filter { store.has(it.path) }.map { it.name }
        val journal = "swap\nnew ${new.snapshot.hash}\nwas ${expect ?: "-"}\n" + has.sorted().joinToString("") { "has $it\n" } + had.sorted().joinToString("") { "had $it\n" } +
            game.parts.joinToString("") { "at ${it.name} ${spot(it)}\n" } +
            game.parts.joinToString("") { "from ${it.name} ${part(files, it)}\n" + "to ${it.name} ${part(new.snapshot.files, it)}\n" }
        replace("$home/journal", seal(journal))
        // Its game wrote since the save was read: nothing has been moved yet, so nothing is.
        if (game.parts.any { p -> !p.folder && fileNow(p) != files.firstOrNull { it.path == p.name }?.sha }) { clear(expect); return false }
        return finish(Journal(new.snapshot.hash, expect, has, had.toSet()))
    }

    /** Stands for the place of [p], so that a swap is only ever finished in the places it was begun in. */
    private fun spot(p: SavePart) = Hashes.sha("${p.folder} ${p.path}")

    /** What [p] holds in a save of [files]; nothing in it and not there at all are the same. */
    private fun part(files: List<SaveFile>, p: SavePart): String =
        files.filter { it.path.substringBefore('/') == p.name }.sortedBy { it.path }.takeIf { it.isNotEmpty() }?.let { l -> Hashes.sha(l.joinToString("\n") { "${it.sha} ${it.path}" }) } ?: "-"

    private class Journal(val new: String, val was: String?, val has: Set<String>, val had: Set<String>)

    /**
     * Finishes a swap that was stopped part way, or undoes it if what came in isn't whole. Does nothing otherwise.
     *
     * If the game was played since, from outside Tandem, the swap is given up instead: the save in place stays as it was
     * played to the last byte, the one before is in the backups, and the one that was coming in is still where it came
     * from. The next sync finds two saves and asks.
     */
    fun recover() {
        // What a stopped run left beside the journal never took effect. Beside the memory it is either older than the
        // memory in place, or, with none in place, the memory itself one step short of being there ([beside]).
        val whole = store.has("$home/memory")
        for (e in store.list(home)) if (!e.folder && (e.name.startsWith("journal.") || (whole && e.name.startsWith("memory.")))) store.delete("$home/${e.name}")
        if (!whole) memory()
        val text = sealed("$home/journal") ?: return
        val l = text.split('\n')
        val new = l.firstOrNull { it.startsWith("new ") }?.removePrefix("new ")?.takeIf(Hashes::isSha)
        val was = l.firstOrNull { it.startsWith("was ") }?.removePrefix("was ")
        if (l.firstOrNull() != "swap" || new == null || was == null) throw SaveDamaged("an unfinished swap can't be read")
        fun named(w: String) = l.filter { it.startsWith("$w ") }.map { it.removePrefix("$w ") }.toSet()
        val at = named("at"); val here = game.parts.map { "${it.name} ${spot(it)}" }.toSet()
        if (at != here) throw SaveDamaged("the save's places aren't the ones an unfinished swap was begun in")
        val from = named("from"); val to = named("to")
        val inPlace = find().map { it.file }
        val played = game.parts.any { p -> part(inPlace, p).let { it != "-" && "${p.name} $it" !in from && "${p.name} $it" !in to } }
        val j = Journal(new, was.takeIf(Hashes::isSha), named("has"), named("had"))
        if (played) { clear(j.was) } else finish(j, later = true)
    }

    /** Whether everything in the parts moved out is in the backup [was] as well, so that nothing is lost with them. */
    private fun kept(was: String?): Boolean {
        val there = was?.let(::backup)?.snapshot?.files?.associate { it.path to it.sha } ?: return false
        return game.parts.flatMap { p ->
            val at = "$home/old/${p.name}"
            if (p.folder) store.walk(at).map { (rel, _) -> "${p.name}/${game.accounts.out(rel)}" to "$at/$rel" }
            else listOfNotNull(store.entry(at)?.let { p.name to at })
        }.all { (path, at) -> there[path] == Hashes.of(store.read(at)).first }
    }

    private fun fileNow(p: SavePart): String? = if (!store.has(p.path)) null else try { Hashes.of(store.read(p.path)).first } catch (e: SaveMissing) { null }

    /** The new file for [p], waiting in the stage, takes its place in one step. What is there and isn't in the backup [was] is copied aside first. */
    private fun swapFile(p: SavePart, was: String?) {
        val now = fileNow(p)
        if (now != null) {
            val then = was?.let(::backup)?.snapshot?.files?.firstOrNull { it.path == p.name }?.sha
            if (now != then) store.put("$home/stray/${nonce()}/${p.name}", now) { store.read(p.path) }
        }
        store.swap("$home/stage/${p.name}", p.path)
    }

    /** The files of [p] get the time of now ([LocalStore.touch]). Only a time: that it can't be set changes nothing about the save. */
    private fun dated(p: SavePart) { try { store.touch(p.path) } catch (e: Exception) { SaveTrouble.saw("A save's time not set", e) } }

    /** False when the game wrote meanwhile, and what it wrote is back in place. [later]: begun before Tandem was stopped. */
    private fun finish(j: Journal, later: Boolean = false): Boolean {
        for (p in game.parts) {
            val old = "$home/old/${p.name}"
            val stage = "$home/stage/${p.name}"
            val staged = store.has(stage)
            if (staged && !p.folder) { swapFile(p, j.was); continue }
            // Not yet moved out: the part still in place is the old one when its new one waits, or when it has none.
            if (store.has(p.path) && !store.has(old) && (staged || p.name !in j.has)) store.rename(p.path, old)
            if (staged) {
                // Something appeared where the new part goes (the game ran): it is set aside, never removed.
                if (store.has(p.path)) store.rename(p.path, "$home/stray/${nonce()}/${p.name}")
                store.rename(stage, p.path)
            }
        }
        val now = try { read()?.snapshot?.hash } catch (e: SaveRefusal) { null }
        // A folder its game wrote to in the last moment isn't the one that was backed up. A backup that can't be read says nothing.
        val late = store.has("$home/old") && try { j.was != null && !kept(j.was) } catch (e: Exception) { SaveTrouble.saw("The replaced save not read again, so kept aside", e); false }
        if (now != j.new || late) {
            // What came in isn't the save it should be: the old parts go back, and what was put in is set aside.
            val aside = "$home/stray/${nonce()}"
            val before = j.was?.let(::backup)
            for (p in game.parts) {
                val old = "$home/old/${p.name}"
                val file = if (p.folder) null else before?.snapshot?.files?.firstOrNull { it.path == p.name }
                if (file != null && before != null && !store.has(old)) {
                    if (store.has(p.path) && Hashes.of(store.read(p.path)).first == file.sha) continue
                    if (store.has(p.path)) { val (sha, _) = Hashes.of(store.read(p.path)); store.put("$aside/${p.name}", sha) { store.read(p.path) } }
                    store.put("$home/back/${p.name}", file.sha) { before.open(file) }
                    store.swap("$home/back/${p.name}", p.path)
                    dated(p)
                } else if (store.has(old)) {
                    if (store.has(p.path)) store.rename(p.path, "$aside/${p.name}")
                    store.rename(old, p.path)
                } else if (p.name !in j.had && p.name in j.has && store.has(p.path)) store.rename(p.path, "$aside/${p.name}")
            }
            store.delete("$home/stage")
            store.delete("$home/journal")
            if (now == j.new) return false
            throw SaveDamaged("the save brought in didn't check; the one before is back")
        }
        // A folder has its files' own time already, from when they came. Ending its swap later must not make it look newer
        // than what was played in another app since: between Eden and Peanuts that time says which save is copied (SaveSync).
        for (p in game.parts) if (p.name in j.has && !(later && p.folder)) dated(p)
        clear(j.was)
        return true
    }

    /** Ends a swap where things are. The parts moved out go only if they are in the backup [was]; else they are kept too. */
    private fun clear(was: String?) {
        if (store.has("$home/old")) {
            val same = try { kept(was) } catch (e: Exception) { SaveTrouble.saw("The replaced save not read again, so kept aside", e); false }
            if (same) store.delete("$home/old") else store.rename("$home/old", "$home/stray/${nonce()}")
        }
        store.delete("$home/stage")
        store.delete("$home/journal")
    }

    companion object {
        const val KEEP = 20

        /** The names of the saves in [roots] with a swap begun and not finished. */
        fun halfDone(roots: List<File>): Set<String> = roots.distinct().flatMap { File(it, "tandem/saves").listFiles().orEmpty().asList() }
            .filter { id -> id.listFiles().orEmpty().any { File(it, "journal").isFile } }.map { it.name }.toSet()
    }
}
