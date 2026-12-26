package io.github.zahakj.tandem.saves

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/** This device among the others: [id] is 8 to 16 lower-case hex digits made once per install; [name] is shown to the player. */
data class Device(val id: String, val name: String) {
    init { require(Claim.device(id)) { "a device id is 8 to 16 hex digits" } }
}

/** One side of a question: a save, who made it and when (for showing only), and whether its files could be read. */
data class Side(val claim: String?, val hash: String, val device: String, val time: Long, val bytes: Long, val files: Int, val readable: Boolean, /** The [Device.id] that made it. */ val by: String = "")

/**
 * An earlier save to show and bring back ([SaveEngine.history], [SaveEngine.restore]): kept on the PC, or only among
 * the saves replaced on this device. Who made it and when are for showing only.
 */
data class Kept(val id: String, val hash: String, val device: String, val time: Long, val bytes: Long, val onPc: Boolean, /** The [Device.id] that made it. */ val by: String = "")

sealed class Outcome {
    /** No save here and none on the PC. */
    object Nothing : Outcome()
    /** Both hold the same save. */
    data class Same(val hash: String) : Outcome()
    /** This device's save is now the PC's current one. */
    data class Uploaded(val hash: String) : Outcome()
    /** The PC's save is now in place here; [replaced] is the save it took the place of, kept in the backups. */
    data class Downloaded(val hash: String, val replaced: String?) : Outcome() {
        /** From [SaveEngine.look]: about how many bytes the PC will send to bring it in. */
        var coming = 0L
            internal set
    }
    /**
     * Both changed, or they meet for the first time and differ, or the PC holds more than one current save. Nothing
     * was changed. Ask the player and call again with [Answer.KeepMine] or [Answer.KeepOther]; [id] ties the answer
     * to exactly this question.
     */
    data class Conflict(val id: String, val mine: Side?, val others: List<Side>) : Outcome()
    /**
     * This device knows of saves for the game on the PC, and now there are none. Nothing was changed; the save here
     * goes up again only on [Answer.PublishAgain].
     */
    data class HistoryMissing(val id: String) : Outcome()
    /**
     * The save here can't be used on other devices, or the PC's can't be used here ([why]). Neither was changed.
     * [stored] says the save here is kept on the PC all the same, as versions for this device alone.
     */
    data class KeptForThisDevice(val why: Refusal, val stored: Boolean) : Outcome()
    /** The save here can't be kept on the PC at all ([why]); nothing was changed. */
    data class Refused(val why: Refusal) : Outcome()
    /** The PC's saves couldn't be trusted to be there ([why]). Nothing was read into place, written, pruned or decided. */
    data class Unavailable(val why: Why) : Outcome()
    /** No room left, on the PC or here. Nothing was changed. */
    data class Full(val onPc: Boolean) : Outcome()

    enum class Why {
        /** The saves folder has no marker: not set up, or the drive behind it is gone. */
        NoMarker,
        /** The marker is another folder's: not the saves this device was set up with. */
        OtherMarker,
        /** The PC didn't answer, or stopped answering part way. */
        Offline,
        /** The save to bring in is named but its files are missing or cut short. */
        VersionMissing,
        /** The save here kept changing while it was read. */
        Busy,
    }
}

sealed class Answer {
    data class KeepMine(val conflict: String) : Answer()
    /** [claim] is the [Side.claim] chosen. */
    data class KeepOther(val conflict: String, val claim: String) : Answer()
    data class PublishAgain(val id: String) : Answer()
}

sealed class SetUp {
    /** The folder was empty and is now this player's saves folder. Remember [id] on the device. */
    data class Created(val id: String) : SetUp()
    /** It already is a saves folder. Remember [id] only once the player agreed to join it. */
    data class Existing(val id: String) : SetUp()
    /** There are files but no marker: not made into a saves folder, since it may be a drive that lost its marker. */
    object NotEmpty : SetUp()
}

/** Any trouble reaching the PC, told apart from trouble on the device. */
private class PcDown(cause: IOException) : IOException(cause)

private class Pc(private val to: SaveStore) : SaveStore {
    /** Not called `run`: in the stream below that would be Kotlin's own, and a line cut short would get out as it is. */
    private inline fun <T> asked(f: () -> T): T = try { f() } catch (e: SaveMissing) { throw e } catch (e: SaveStoreFull) { throw PcFull() } catch (e: SaveDamaged) { throw e } catch (e: SaveBusy) { throw e } catch (e: IOException) { throw PcDown(e) }
    override fun list(dir: String) = asked { to.list(dir) }
    override fun read(path: String): InputStream {
        val s = asked { to.read(path) }
        return object : java.io.FilterInputStream(s) {
            override fun read(): Int = asked { super.read() }
            override fun read(b: ByteArray, off: Int, len: Int): Int = asked { super.read(b, off, len) }
        }
    }
    override fun write(path: String, data: InputStream) = asked { to.write(path, data) }
    override fun delete(path: String) = asked { to.delete(path) }
}

private class PcFull : IOException("no room on the PC")

/**
 * Keeps one game's save the same on this device and on the player's PC, by content and never by clock.
 *
 * With L the save here, H the PC's current one and B what the two last agreed on:
 *
 *   no L, no H                     Nothing
 *   no L (or empty), H             Download; an absent save never removes the PC's
 *   L, no H, no B                  Upload
 *   L, no H, B                     HistoryMissing: the PC had saves and has none; asks
 *   L same as H                    Same
 *   no B, L differs from H         Conflict (first meeting)
 *   B's claim gone from the PC     Conflict (the PC's history isn't the one agreed on: an older copy, or long pruned)
 *   L is B's, H isn't              Download, the save here backed up first
 *   L isn't B's, H is              Upload
 *   neither is B's                 Conflict
 *   several current saves on PC    Conflict
 *
 * A conflict is only ever answered by the player. The save not chosen stays a version on the PC and in the backups
 * here. Every run starts by reading the folder's marker ([setUp]) and reads it again before a claim is written: a
 * drive that is gone, empty or another one changes nothing anywhere.
 *
 * [sync] and [look] answer with an [Outcome] for everything to do with the PC; trouble on the device's own storage
 * comes out as an IOException, with the save in place whole and the next run finishing what was begun.
 */
class SaveEngine(
    remote: SaveStore, private val local: LocalStore, private val device: Device,
    /** The marker id this device was set up with, or null when it wasn't. */
    private val marker: String?,
    private val converters: Converters = Converters(),
    private val nonce: () -> String = { java.util.UUID.randomUUID().toString().replace("-", "").take(16) },
    private val keep: Int = 20,
    /** How a save that holds nothing yet is told ([Blanks]). */
    private val blanks: Blanks = Blanks(),
    /** Whether a run also clears away saves past the newest [keep]. Not while a game waits: that can mean reading whole saves back. */
    private val tidies: Boolean = true,
) {
    private val pc: SaveStore = Pc(remote)

    companion object {
        const val MARKER = "tandem-saves"
        private fun body(id: String) = "tandem-saves 1\nid $id\n"

        /** The id of the saves folder [remote] is, or null when it has no marker that reads whole. */
        fun marker(remote: SaveStore): String? {
            val text = try { String(remote.read(MARKER).use { it.upTo(256) }, Charsets.UTF_8) } catch (e: SaveMissing) { return null }
            val id = text.removePrefix("tandem-saves 1\nid ").removeSuffix("\n")
            return id.takeIf { it.length == 32 && Hashes.isHex(it) && text == body(it) }
        }

        /** Makes [remote] the player's saves folder. The only call that ever writes a marker, and never over another. */
        fun setUp(remote: SaveStore, id: String): SetUp {
            require(id.length == 32 && Hashes.isHex(id)) { "a marker id is 32 hex digits" }
            marker(remote)?.let { return SetUp.Existing(it) }
            if (remote.list("").isNotEmpty()) return SetUp.NotEmpty
            val b = body(id).toByteArray(Charsets.UTF_8)
            remote.put(MARKER, Hashes.sha(b)) { ByteArrayInputStream(b) }
            return SetUp.Created(id)
        }
    }

    /**
     * Finishes a swap of [game]'s save that was stopped part way. Needs no PC. Call it (or [sync]) before the game
     * starts, and don't start the game if it throws: a game must never run on a save that is half moved.
     */
    fun recover(game: GameSave) = LocalSave(local, game, nonce).recover()

    /** What a run would do, without doing it: the same answer [sync] gives when it has nothing to act on. */
    fun look(game: GameSave): Outcome = guarded { Run(game, null, act = false).once() ?: Outcome.Unavailable(Outcome.Why.Busy) }

    /** Brings [game]'s save up to date both ways, or says why not. [answer] is the player's, to an earlier question. */
    fun sync(game: GameSave, answer: Answer? = null): Outcome = guarded {
        var out: Outcome? = null
        // The save here may change under us (its game still writing): then decide again, a few times at most.
        for (i in 0 until 3) { out = Run(game, answer, act = true).once(); if (out != null) break }
        out ?: Outcome.Unavailable(Outcome.Why.Busy)
    }

    /**
     * The earlier saves of [game], newest first: the ones the PC keeps (without the current one), then the ones
     * replaced on this device that the PC doesn't have. Changes nothing. Without the PC, only this device's.
     */
    fun history(game: GameSave): List<Kept> {
        val here = LocalSave(local, game, nonce)
        val onPc = try {
            if (marker == null || markerOk() != null) emptyList() else {
                val lane = RemoteSaves(pc, "${game.id}/shared", device.id, nonce)
                val view = lane.view()
                val current = view.heads.singleOrNull()?.hash
                view.claims.sortedWith(compareBy({ -it.order }, { it.id })).filter { it.hash != current }.distinctBy { it.hash }.mapNotNull { c ->
                    try { lane.version(c).let { v -> Kept(c.id, c.hash, v.deviceName, v.time, v.snapshot.bytes, true, v.device) } } catch (e: SaveDamaged) { null }
                }
            }
        } catch (e: IOException) { SaveTrouble.saw("Earlier saves on the PC not read", e); emptyList() }
        val there = onPc.map { it.hash }.toSet()
        val now = try { here.read()?.snapshot?.hash } catch (e: SaveRefusal) { null }
        val mine = here.backups().reversed().map { it.second }.distinct().filter { it !in there && it != now }.mapNotNull { h ->
            try { here.backup(h)?.let { Kept("here-$h", h, device.name, it.time, it.snapshot.bytes, false, device.id) } } catch (e: IOException) { SaveTrouble.saw("An earlier save here not read", e); null }
        }
        return onPc + mine
    }

    /**
     * Brings an earlier save back ([Kept.id]). The save in place now is kept first, here and on the PC, and the one
     * brought back becomes the current save for every device. Answers as [sync] does; [Outcome.Downloaded] when done.
     */
    fun restore(game: GameSave, id: String): Outcome = guarded {
        var out: Outcome? = null
        for (i in 0 until 3) { out = Run(game, null, act = true).restore(id); if (out != null) break }
        out ?: Outcome.Unavailable(Outcome.Why.Busy)
    }

    private fun guarded(f: () -> Outcome): Outcome = try { try { f() } catch (e: IOException) { SaveTrouble.saw("A run stopped", e); throw e } }
        catch (e: PcDown) { Outcome.Unavailable(Outcome.Why.Offline) }
        catch (e: PcFull) { Outcome.Full(onPc = true) }
        catch (e: SaveStoreFull) { Outcome.Full(onPc = false) }
        catch (e: SaveBusy) { Outcome.Unavailable(Outcome.Why.Busy) }
        catch (e: Gone) { Outcome.Unavailable(e.why) }
        catch (e: SaveDamaged) { Outcome.Unavailable(Outcome.Why.VersionMissing) }

    private class Gone(val why: Outcome.Why) : Exception()

    private fun markerOk(): Outcome.Why? = when (marker(pc)) {
        null -> Outcome.Why.NoMarker
        marker -> null
        else -> Outcome.Why.OtherMarker
    }

    private enum class Proof { There, Sent, Changed }

    private inner class Run(val game: GameSave, val answer: Answer?, val act: Boolean) {
        val here = LocalSave(local, game, nonce)
        val shared = RemoteSaves(pc, "${game.id}/shared", device.id, nonce)
        val own = RemoteSaves(pc, "${game.id}/only-${device.id}", device.id, nonce)
        lateinit var mem: Memory
        var mine: Content? = null

        /** Null means the save here changed under us: decide again. */
        fun once(): Outcome? {
            // A swap begun earlier is finished first, PC or no PC: the save in place must be whole before anything else.
            if (act) here.recover() else if (here.swapping()) return Outcome.Unavailable(Outcome.Why.Busy)
            if (marker == null) return Outcome.Unavailable(Outcome.Why.NoMarker)
            markerOk()?.let { return Outcome.Unavailable(it) }
            mem = here.memory()
            mine = try { here.read() } catch (e: SaveRefusal) { return Outcome.Refused(e.why) }
            val l = mine
            val b = mem.agreed["shared"]
            val view = shared.view(setOfNotNull(b?.claim))
            val heads = view.heads
            val hashes = heads.map { it.hash }.distinct()

            if (heads.isEmpty()) {
                if (l == null) return Outcome.Nothing
                // A card the emulator has only just made is nothing to keep.
                if (b == null && blanks.blank(l)) return Outcome.Nothing
                if (b != null) {
                    // An empty folder where saves were: first make sure it is still the saves folder at all.
                    markerOk()?.let { return Outcome.Unavailable(it) }
                    val id = Hashes.sha("missing ${b.claim} ${l.snapshot.hash}")
                    if ((answer as? Answer.PublishAgain)?.id != id) return Outcome.HistoryMissing(id)
                }
                val p = portable(l, game.shared) ?: return private(l)
                return upload(l, p, emptyList())
            }
            // The claim agreed on isn't there: the PC's history is not the one this device knew. Never taken as news.
            val lostBase = b != null && view.claim(b.claim) == null
            if (hashes.size == 1 && !lostBase) {
                val h = hashes[0]
                val localChanged = b == null || l?.snapshot?.hash != b.local
                val remoteChanged = b == null || h != b.remote
                if (l == null) return download(heads[0], null)
                if (!localChanged && !remoteChanged) return Outcome.Same(h)
                // A save that holds nothing yet never takes the place of one that does, here or on the PC, unasked.
                val nothingHere = blanks.blank(l)
                val nothingThere by lazy { blankOnPc(heads[0]) }
                // A device that never agreed on anything and has only what its emulator made for itself: the PC's save comes in.
                if (b == null && nothingHere && !nothingThere) return download(heads[0], l)
                val p = portable(l, kindOf(heads[0])) ?: return private(l)
                if (!localChanged) {
                    if (!nothingHere && nothingThere) return conflict(l, p, view)
                    // The save here is read back from the PC as well, before it is replaced.
                    if (!act) return download(heads[0], l).also { if (it is Outcome.Downloaded) it.coming += l.snapshot.bytes }
                    // The save here was agreed on once. That is memory: before it is replaced, the PC shows it whole now.
                    when (keptOnPc(l, p, view)) {
                        Proof.Changed -> return null
                        Proof.There -> return download(heads[0], l)
                        Proof.Sent -> {
                            val got = download(heads[0], l, settle = true)
                            return if (got is Outcome.Downloaded) current(got, kindOf(heads[0])) else got
                        }
                    }
                }
                if (p.snapshot.hash == h) return agree(l, heads[0])
                // The save here became a blank one since it was agreed on (the emulator was reset, or the player wiped it):
                // that is not sent as if it were progress. The player is asked.
                // So is a save that has lost most of what the agreed one held: a card or folder the emulator made anew, in
                // a format nobody here can read. Asking wrongly costs one answer; both saves are kept either way.
                if (!remoteChanged) return if ((nothingHere && !nothingThere) || b?.held?.mostlyGoneIn(holds(l)) == true) conflict(l, p, view) else upload(l, p, heads)
                return conflict(l, p, view)
            }
            if (l == null && hashes.size == 1) return download(heads[0], null)
            val p = if (l == null) null else (portable(l, kindOf(heads[0])) ?: return private(l))
            if (p != null && hashes.size == 1 && p.snapshot.hash == hashes[0]) return agree(l!!, heads[0])
            // The player already chose this save; only the claim that says so was stopped. It is made now.
            val s = mem.agreed["settle"]
            if (act && s != null && l != null && p != null && s.local == l.snapshot.hash && heads.any { it.id == s.claim }) return upload(l, p, heads)
            return conflict(l, p, view)
        }

        var refusal = Refusal.NoConverter

        private val measured = HashMap<String, Holds>()
        fun holds(l: Content): Holds = measured.getOrPut(l.snapshot.hash) { Holds.of(l) }

        fun blankOnPc(c: Claim): Boolean = try { blanks.blank(shared.content(c, shared.version(c))) } catch (e: SaveDamaged) { false }

        /** The save here as the PC keeps it for every device, or null when it can't be made so ([refusal] says why). */
        fun portable(l: Content, kind: String): Content? = try { converters.convert(l, kind, game.accounts) } catch (e: SaveRefusal) { refusal = e.why; null }

        fun kindOf(c: Claim): String = try { shared.version(c).snapshot.kind } catch (e: SaveDamaged) { game.shared }

        fun side(c: Claim): Side = try {
            val v = shared.version(c)
            Side(c.id, c.hash, v.deviceName, v.time, v.snapshot.bytes, v.snapshot.files.size, true, v.device)
        } catch (e: SaveDamaged) { Side(c.id, c.hash, "", 0, 0, 0, false) }

        /**
         * The marker is read once more after a claim: if the drive went away between the last check and the write,
         * the claim landed beside it, and nothing may be remembered of it.
         */
        fun landed() { markerOk()?.let { throw Gone(it) } }

        fun still(l: Content): Boolean = markerOk()?.let { throw Gone(it) } ?: (here.read()?.snapshot?.hash == l.snapshot.hash)

        fun remember(m: Memory) { mem = m; here.remember(m, try { here.read()?.snapshot?.hash } catch (e: SaveRefusal) { null }) }

        /** Both hold the same save without having said so yet (a first meeting, or a claim whose answer was lost). */
        fun agree(l: Content, head: Claim): Outcome {
            if (act) remember(mem.copy(agreed = mem.agreed - "settle" + ("shared" to Agreed(l.snapshot.hash, head.hash, head.id, holds(l))), safe = mem.safe + sent(l, head)))
            return Outcome.Same(head.hash)
        }

        fun upload(l: Content, p: Content, after: List<Claim>): Outcome? {
            if (!act) return Outcome.Uploaded(p.snapshot.hash)
            val claim = shared.publish(p, device.name, after, earlier = earlier(l)) { still(l) } ?: return null
            landed()
            // Only a fresh look that shows this claim alone as current makes it the agreed one.
            val view = shared.view(setOf(claim.id))
            // A listing that doesn't show the claim just written is a listing running late: nothing is concluded from it.
            if (view.claim(claim.id) == null) return Outcome.Unavailable(Outcome.Why.Offline)
            if (view.heads.map { it.id } != listOf(claim.id)) {
                remember(mem.copy(safe = mem.safe + sent(l, claim)))
                return conflict(l, p, view)
            }
            remember(mem.copy(agreed = mem.agreed - "settle" + ("shared" to Agreed(l.snapshot.hash, claim.hash, claim.id, holds(l))), safe = mem.safe + sent(l, claim)))
            tidy(shared, "shared")
            return Outcome.Uploaded(claim.hash)
        }

        /** Pruning is tidying: it never undoes what was just done, and waits for another run if the PC is gone. */
        /**
         * The claims of the saves this device has replaced. It held them before the save it sends now, so the new claim
         * may say it came after them; that is what lets them go once the PC has a full history from here on.
         */
        fun earlier(l: Content): List<String> = mem.safe.filter { (h, s) -> s.lane == "shared" && h != l.snapshot.hash }.values.map { it.claim }.distinct().take(2 * keep)

        fun sent(l: Content, c: Claim, lane: String = "shared") = l.snapshot.hash to (mem.safe[l.snapshot.hash]?.takeIf { it.lane == lane && it.claim == c.id } ?: Sent(lane, c.hash, c.id))

        fun tidy(lane: RemoteSaves, name: String) {
            if (!tidies) return
            try {
                if (markerOk() != null) return
                lane.prune(keep)
                // A save replaced here goes, past the newest [keep], only when the PC, read now, either shows it whole
                // or holds a full history of saves that all came after it: the one case in which the PC itself would
                // have pruned it. A PC put back to an older copy shows neither, and the save stays on the device.
                // "Came after" is not taken from order numbers, which a drive put back twice can repeat: a claim counts
                // only if it names its way back to the save's own claim, and its id is the hash of what it names.
                val claims = lane.view().claims.sortedWith(compareBy({ it.order }, { it.id }))
                val lines = HashMap<String, List<String>>()
                fun came(s: Sent, deep: Boolean): List<String> {
                    val known = s.after.toSet() + s.claim
                    val out = LinkedHashSet<String>()
                    for (c in claims) {
                        if (c.id == s.claim) continue
                        if (c.id in known || c.after.any { it in known || it in out } || (deep && lines.getOrPut(c.id) { lane.line(c) }.any { it in known || it in out })) out += c.id
                    }
                    return out.toList()
                }
                here.prune(keep) { h ->
                    val s = mem.safe[h]?.takeIf { it.lane == name } ?: return@prune false
                    claims.any { it.hash == s.remote && lane.whole(it) } ||
                        came(s, deep = true).let { later -> later.size >= keep && claims.count { c -> c.id in later && try { lane.version(c); true } catch (e: SaveDamaged) { false } } >= keep }
                }
                // What was shown this time is kept, so that it still counts once the claims in between are pruned.
                val safe = mem.safe.mapValues { (_, s) ->
                    if (s.lane != name) s else came(s, deep = false).let { now -> if (now.isEmpty()) s else s.copy(after = (s.after.filter { it !in now } + now).takeLast(Sent.MOST)) }
                }
                if (safe != mem.safe) remember(mem.copy(safe = safe))
            } catch (e: IOException) { SaveTrouble.saw("Old saves not tidied away", e) }
        }

        /** Brings [head]'s save in. Null: the save here changed since the decision. */
        fun download(head: Claim, l: Content?, settle: Boolean = false): Outcome? {
            val v = try { shared.version(head) } catch (e: SaveDamaged) { return Outcome.Unavailable(Outcome.Why.VersionMissing) }
            // An empty save is never put in place of anything.
            if (v.snapshot.empty) return Outcome.Unavailable(Outcome.Why.VersionMissing)
            val new = try { converters.convert(shared.content(head, v), game.kind, game.accounts) }
                catch (e: SaveRefusal) { refusal = e.why; return if (l == null) Outcome.KeptForThisDevice(e.why, false) else private(l) }
                catch (e: SaveBusy) { return Outcome.Unavailable(Outcome.Why.VersionMissing) }
                catch (e: SaveDamaged) { return Outcome.Unavailable(Outcome.Why.VersionMissing) }
            if (!act) return Outcome.Downloaded(head.hash, l?.snapshot?.hash).apply { coming = v.snapshot.bytes }
            val done = try { here.install(new, l?.snapshot?.hash) }
                catch (e: SaveRefusal) { refusal = e.why; return if (l == null) Outcome.KeptForThisDevice(e.why, false) else private(l) }
                catch (e: SaveDamaged) { return Outcome.Unavailable(Outcome.Why.VersionMissing) }
            if (!done) return null
            val m = mem.copy(safe = mem.safe + (new.snapshot.hash to Sent("shared", head.hash, head.id)))
            // After a question, the choice becomes current only by a claim made from every side (see [conflict]).
            // How much the save now in place holds is measured from the device, not asked of the PC again.
            val a = Agreed(new.snapshot.hash, head.hash, head.id, here.read()?.takeIf { it.snapshot.hash == new.snapshot.hash }?.let(::holds))
            remember(m.copy(agreed = if (settle) m.agreed + ("settle" to a) else m.agreed - "settle" + ("shared" to a)))
            tidy(shared, "shared")
            return Outcome.Downloaded(head.hash, l?.snapshot?.hash)
        }

        fun conflict(l: Content?, p: Content?, view: View): Outcome? {
            val others = view.heads.filter { it.hash != p?.snapshot?.hash }
            val mineClaim = view.heads.firstOrNull { it.hash == p?.snapshot?.hash }
            val id = Hashes.sha("conflict ${p?.snapshot?.hash} " + view.heads.map { it.id }.sorted().joinToString(" "))
            val asked = Outcome.Conflict(
                id, l?.let { Side(mineClaim?.id, p!!.snapshot.hash, device.name, it.time, it.snapshot.bytes, it.snapshot.files.size, true, device.id) }, others.map(::side),
            )
            if (!act) return asked
            when (answer) {
                is Answer.KeepMine -> {
                    if (answer.conflict != id || l == null || p == null) return asked
                    return upload(l, p, view.heads)
                }
                is Answer.KeepOther -> {
                    val chosen = others.firstOrNull { it.id == answer.claim }
                    if (answer.conflict != id || chosen == null) return asked
                    // This device's save goes to the PC as a version first, so the one not chosen is kept on both sides.
                    if (keptOnPc(l, p, view) == Proof.Changed) return null
                    val got = download(chosen, l, settle = true)
                    if (got !is Outcome.Downloaded) return got
                    return current(got, kindOf(chosen))
                }
                else -> return asked
            }
        }

        /**
         * Makes sure the save here is a version on the PC before it is replaced, by reading it back from the PC now:
         * a claim listed without its files, or the memory of having sent it, proves nothing. If the PC doesn't have
         * it whole it is sent again, as new as anything there, and read back. [Proof.Changed]: it changed under us.
         */
        fun keptOnPc(l: Content?, p: Content?, view: View): Proof {
            if (l == null || p == null) return Proof.There
            view.claims.filter { it.hash == p.snapshot.hash }.sortedByDescending { it.order }.firstOrNull { shared.whole(it) }?.let {
                remember(mem.copy(safe = mem.safe + sent(l, it)))
                return Proof.There
            }
            val base = mem.agreed["shared"]?.claim?.let(view::claim)
            val c = shared.publish(p, device.name, listOfNotNull(base), view.claims.maxOfOrNull { it.order } ?: 0, earlier(l)) { still(l) } ?: return Proof.Changed
            landed()
            val seen = shared.view(setOf(c.id)).claim(c.id) ?: throw PcDown(IOException("claim not kept"))
            if (!shared.whole(seen)) throw PcDown(IOException("save not kept"))
            remember(mem.copy(safe = mem.safe + sent(l, seen)))
            return Proof.Sent
        }

        /** The save just put in place is made the current one by a claim made from every head, so no device is asked again. */
        fun current(got: Outcome, kind: String): Outcome? {
            val now = here.read() ?: return null
            val np = portable(now, kind) ?: return got
            val up = upload(now, np, shared.view().heads)
            return if (up is Outcome.Uploaded) got else up
        }

        /** Brings back the earlier save [id]: a claim on the PC, or "here-<hash>" among the saves replaced here. */
        fun restore(id: String): Outcome? {
            here.recover()
            if (marker == null) return Outcome.Unavailable(Outcome.Why.NoMarker)
            markerOk()?.let { return Outcome.Unavailable(it) }
            mem = here.memory()
            val l = try { here.read() } catch (e: SaveRefusal) { return Outcome.Refused(e.why) }
            mine = l
            val view = shared.view()
            val kind = view.heads.firstOrNull()?.let(::kindOf) ?: game.shared
            val p = if (l == null) null else (portable(l, kind) ?: return private(l))
            if (id.startsWith("here-")) {
                val old = try { here.backup(id.removePrefix("here-")) } catch (e: SaveDamaged) { null } ?: return Outcome.Unavailable(Outcome.Why.VersionMissing)
                if (old.snapshot.hash == l?.snapshot?.hash) return Outcome.Same(old.snapshot.hash)
                if (keptOnPc(l, p, view) == Proof.Changed) return null
                if (!here.install(old, l?.snapshot?.hash)) return null
                return current(Outcome.Downloaded(old.snapshot.hash, l?.snapshot?.hash), kind)
            }
            val claim = view.claim(id) ?: return Outcome.Unavailable(Outcome.Why.VersionMissing)
            if (p != null && claim.hash == p.snapshot.hash) return Outcome.Same(claim.hash)
            if (keptOnPc(l, p, view) == Proof.Changed) return null
            val got = download(claim, l, settle = true)
            if (got !is Outcome.Downloaded) return got
            return current(got, kindOf(claim))
        }

        /**
         * The save here can't travel. It is still kept on the PC, in this device's own lane, so that it is never
         * the only copy; nothing of the shared saves is touched.
         */
        fun private(l: Content): Outcome? {
            if (!act) return Outcome.KeptForThisDevice(refusal, false)
            val lane = "only"
            val view = own.view(setOfNotNull(mem.agreed[lane]?.claim))
            val head = view.heads.singleOrNull()
            if (head == null || head.hash != l.snapshot.hash) {
                val c = own.publish(l, device.name, view.heads) { still(l) } ?: return null
                landed()
                if (own.view(setOf(c.id)).claim(c.id) == null) throw PcDown(IOException("claim not kept"))
                remember(mem.copy(agreed = mem.agreed + (lane to Agreed(l.snapshot.hash, c.hash, c.id, holds(l))), safe = mem.safe + sent(l, c, lane)))
                tidy(own, lane)
            }
            return Outcome.KeptForThisDevice(refusal, true)
        }
    }
}
