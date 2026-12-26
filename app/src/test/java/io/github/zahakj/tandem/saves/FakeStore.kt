package io.github.zahakj.tandem.saves

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.TreeMap

/**
 * Storage in memory for tests, the PC's or a device's, that can go wrong the ways real storage does: fail at any
 * call ([failAt] with a [mode]), cut a write or a folder removal short, answer a read with only the start of a file,
 * run out of room ([room]), vanish ([gone]), come back as an empty folder ([blank], writes then land beside the real
 * drive), come back as an older copy of itself ([restore]), list one change late ([stale]), and be used by another
 * device in the middle of a call ([during]).
 */
class FakeStore : LocalStore {
    /** [Midway]: a read gives half the file and then the line is cut (any other call fails as [After]). */
    enum class Mode { Before, After, Cut, ShortRead, Midway }

    /** What is really on the drive, whatever the store answers. */
    var drive = TreeMap<String, ByteArray>()
        private set
    private var before = TreeMap<String, ByteArray>()
    /** What was written while the drive was not there. */
    val beside = TreeMap<String, ByteArray>()
    var calls = 0
    var failAt = -1
    /** Nothing answers after this call: Tandem was killed there. */
    var deadAfter = Int.MAX_VALUE
    var mode = Mode.Before
    var room = Long.MAX_VALUE
    var gone = false
    var blank = false
    var stale = false
    var during: ((Int) -> Unit)? = null
    private var busy = false
    val log = ArrayList<String>()

    fun copy(): TreeMap<String, ByteArray> = TreeMap(drive)
    fun restore(old: Map<String, ByteArray>) { drive = TreeMap(old); before = TreeMap(old) }
    /** The same drive with nothing going wrong, for a test to look at. */
    fun calm(): FakeStore = FakeStore().also { it.drive = drive }
    fun put(path: String, bytes: ByteArray) { drive[path] = bytes }
    fun bytes(path: String): ByteArray? = drive[path]

    private fun tick(what: String): Boolean {
        calls++
        log += what
        if (!busy) during?.let { busy = true; try { it(calls) } finally { busy = false } }
        if (gone || calls > deadAfter) throw IOException("fake: not there")
        if (calls == failAt && (mode == Mode.Before)) throw IOException("fake: failed at call $calls ($what)")
        return calls == failAt
    }

    private fun changed() { before = TreeMap(drive) }
    private fun files() = if (blank) beside else drive

    override fun list(dir: String): List<SaveStore.Entry> {
        val hit = tick("list $dir")
        val from = if (blank) beside else if (stale) before else drive
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        val out = LinkedHashMap<String, SaveStore.Entry>()
        for ((k, v) in from.tailMap(prefix)) {
            if (!k.startsWith(prefix)) break
            val rest = k.substring(prefix.length)
            val name = rest.substringBefore('/')
            out[name] = if ('/' in rest) SaveStore.Entry(name, 0, true) else SaveStore.Entry(name, v.size.toLong(), false, 1000)
        }
        if (hit && mode != Mode.ShortRead) throw IOException("fake: answer lost at call $calls")
        return out.values.toList()
    }

    override fun read(path: String): InputStream {
        val hit = tick("read $path")
        val b = files()[path] ?: throw SaveMissing(path)
        if (hit && mode == Mode.ShortRead) return ByteArrayInputStream(b, 0, b.size / 2)
        if (hit && mode == Mode.Midway) return object : ByteArrayInputStream(b, 0, b.size / 2) {
            override fun read(): Int = super.read().also { if (it < 0) throw java.io.EOFException("fake: line cut at call $calls") }
            override fun read(to: ByteArray, off: Int, len: Int): Int = super.read(to, off, len).also { if (it < 0) throw java.io.EOFException("fake: line cut at call $calls") }
        }
        if (hit) throw IOException("fake: answer lost at call $calls")
        return ByteArrayInputStream(b)
    }

    override fun write(path: String, data: InputStream) {
        val hit = tick("write $path")
        val b = data.readBytes()
        val used = files().values.sumOf { it.size.toLong() } - (files()[path]?.size ?: 0)
        if (!blank) changed()
        if (used + b.size > room) {
            files()[path] = b.copyOf((room - used).coerceIn(0, b.size.toLong()).toInt())
            throw SaveStoreFull()
        }
        if (hit && mode == Mode.Cut) { files()[path] = b.copyOf(b.size / 2); throw IOException("fake: write cut short at call $calls") }
        files()[path] = b
        if (hit && mode != Mode.ShortRead) throw IOException("fake: answer lost at call $calls")
    }

    override fun rename(from: String, to: String) {
        val hit = tick("rename $from $to")
        if (hit && mode == Mode.Cut) throw IOException("fake: failed at call $calls")
        val f = files()
        val moved = f.keys.filter { it == from || it.startsWith("$from/") }
        if (moved.isEmpty()) throw SaveMissing(from)
        check(f.keys.none { it == to || it.startsWith("$to/") }) { "rename onto something there: $to" }
        if (!blank) changed()
        for (k in moved) f[to + k.substring(from.length)] = f.remove(k)!!
        if (hit && mode != Mode.ShortRead) throw IOException("fake: answer lost at call $calls")
    }

    override fun swap(from: String, to: String) {
        val hit = tick("swap $from $to")
        if (hit && mode == Mode.Cut) throw IOException("fake: failed at call $calls")
        val f = files()
        if (from !in f) throw SaveMissing(from)
        check(f.keys.none { it.startsWith("$to/") }) { "a folder in the way: $to" }
        if (!blank) changed()
        f[to] = f.remove(from)!!
        if (hit && mode != Mode.ShortRead) throw IOException("fake: answer lost at call $calls")
    }

    /** What was given the time of now, in order. */
    val touched = ArrayList<String>()
    override fun touch(path: String) {
        val hit = tick("touch $path")
        if (files().keys.none { it == path || it.startsWith("$path/") }) throw SaveMissing(path)
        touched += path
        if (hit) throw IOException("fake: answer lost at call $calls")
    }

    override fun delete(path: String) {
        val hit = tick("delete $path")
        val f = files()
        val all = f.keys.filter { it == path || it.startsWith("$path/") }
        if (!blank && all.isNotEmpty()) changed()
        if (hit && mode == Mode.Cut) { all.take(all.size / 2).forEach { f.remove(it) }; throw IOException("fake: removal cut short at call $calls") }
        all.forEach { f.remove(it) }
        if (hit && mode != Mode.ShortRead) throw IOException("fake: answer lost at call $calls")
    }
}

/** Made-up players, devices and saves around one PC folder. */
class World(val keep: Int = 20, seed: Long = 7) {
    val pc = FakeStore()
    val rng = java.util.Random(seed)
    val marker = "0123456789abcdef0123456789abcdef"
    val devices = ArrayList<Dev>()
    /** Every distinct save anyone made, by hash, in the order made. */
    val made = LinkedHashSet<String>()
    private var n = 0

    init { check(SaveEngine.setUp(pc.calm(), marker) is SetUp.Created) }

    inner class Dev(var id: String, val name: String, val account: String) {
        val disk = FakeStore()
        var marker: String? = this@World.marker
        var converters = Converters()
        var kind = "test.plain"
        var shared: String? = null
        val game get() = GameSave(
            "game-one", kind, listOf(SavePart("user", "emu/save/$account/0100", true), SavePart("device", "emu/device-$account.sav", false)),
            "tandem/saves/game-one", shared ?: kind, AccountMap(mapOf("account" to account)),
        )
        private var count = 0
        private val nonce = { Hashes.sha("$id ${count++}").take(16) }
        var blanks = Blanks()
        val engine get() = SaveEngine(pc, disk, Device(id, name), marker, converters, nonce, keep, blanks)

        /** A made-up folder save: [files] files of [size] bytes each, unlike any before. */
        fun folder(files: Int, size: Int): String {
            disk.drive.keys.filter { it.startsWith("emu/save/$account/0100/") }.forEach { disk.drive.remove(it) }
            disk.drive.remove("emu/device-$account.sav")
            val tag = n++
            for (i in 0 until files) disk.put("emu/save/$account/0100/slot$i.dat", ByteArray(size).also { rng.nextBytes(it); it[0] = tag.toByte() })
            return live()!!.also { made += it }
        }

        /** Puts made-up bytes where the game's one save file is, as an emulator or a test would. */
        fun write(bytes: ByteArray): String {
            disk.drive.keys.filter { it.startsWith("emu/save/$account/0100/") }.forEach { disk.drive.remove(it) }
            disk.drive.remove("emu/device-$account.sav")
            disk.put("emu/save/$account/0100/main.bin", bytes)
            return live()!!.also { made += it }
        }
        val calmGame get() = LocalSave(disk.calm(), game) { Hashes.sha("calm ${count++}").take(16) }

        /** The player plays: a new save unlike any before, with the account's id as a folder name inside it. */
        fun play(): String {
            val tag = n++
            fun body(size: Int) = ByteArray(size).also { rng.nextBytes(it); it[0] = tag.toByte() }
            disk.put("emu/save/$account/0100/main.bin", body(300 + rng.nextInt(200)))
            disk.put("emu/save/$account/0100/$account/profile.bin", body(40))
            if (rng.nextBoolean()) disk.put("emu/save/$account/0100/extra/slot.bin", body(64)) else disk.drive.remove("emu/save/$account/0100/extra/slot.bin")
            disk.put("emu/device-$account.sav", body(32))
            return live()!!.also { made += it }
        }

        fun live(): String? = calmGame.read()?.snapshot?.hash
        fun sync(answer: Answer? = null) = engine.sync(game, answer)
        fun history() = engine.history(game)
        fun restore(hash: String): Outcome = engine.restore(game, history().first { it.hash == hash }.id)
        fun backups() = calmGame.backups().map { it.second }
    }

    fun device(name: String) = Dev("%08x".format(0xd0000000L + devices.size * 0x101 + 1), name, "acc%013x".format(devices.size + 1)).also { devices += it }

    fun lanes(): List<String> = pc.calm().list("game-one").filter { it.folder }.map { "game-one/${it.name}" }

    /** The saves that can be read whole from the PC right now, by hash. */
    fun onPc(): Set<String> {
        val out = HashSet<String>()
        for (lane in lanes()) {
            val r = RemoteSaves(pc.calm(), lane, "00000000") { "x" }
            for (c in r.view().claims) {
                val ok = runCatching { val v = r.content(c); v.snapshot.files.all { f -> Hashes.of(v.open(f)) == (f.sha to f.size) } }.getOrDefault(false)
                if (ok) out += c.hash
            }
        }
        return out
    }

    /** Where each save made can be read whole right now: on the PC, in place on a device, or among a device's replaced saves. */
    fun readable(): Set<String> {
        val out = HashSet(onPc())
        for (d in devices) {
            runCatching { d.live() }.getOrNull()?.let { out += it }
            for (h in d.backups()) if (runCatching { d.calmGame.backup(h) }.getOrNull() != null) out += h
        }
        return out
    }
}
