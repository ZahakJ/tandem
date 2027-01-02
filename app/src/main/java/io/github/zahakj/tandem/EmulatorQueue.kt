package io.github.zahakj.tandem

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** [Ready]: here, checked, and waiting for Android's question; [Asking]: Android asks it now. */
enum class GetStage { Waiting, Loading, Paused, Checking, Ready, Asking, Done, Failed }

/** Why an emulator didn't come. */
enum class GetTrouble {
    /** Its maker's server doesn't answer, or not any more. */ Away,
    /** The file isn't there. */ Gone,
    /** Not enough room. */ Room,
    /** Shorter than it should be, or not what the maker's checksum says. */ Damaged,
    /** Signed by somebody else. */ Key,
    /** Another app than it should be. */ Other,
    /** This Android is too old for it. */ Android,
    /** The person said no to Android's question. */ Declined,
    /** Android didn't install it. */ Refused,
    /** The installed one is of another origin, with another signature: it is left as it is. */ Elsewhere;

    /** Whether trying again can help: another signature, app or Android stays what it is. */
    val again: Boolean get() = this != Key && this != Other && this != Android && this != Elsewhere
}

/** Why nothing is being fetched although something waits. */
enum class GetHold { Offline, Wifi, Private }

/** An emulator on its way. */
@Serializable
data class GetJob(
    val id: String, val systems: List<String>, val file: EmulatorFile,
    val stage: GetStage = GetStage.Waiting, val trouble: GetTrouble? = null,
    /** The server's mark for the file a part is of: a part of another file is never added to. */
    val mark: String? = null,
    /** A newer one for an emulator that is installed. */
    val update: Boolean = false,
) {
    /** Still to be fetched. */
    val open: Boolean get() = stage == GetStage.Waiting || stage == GetStage.Loading || stage == GetStage.Checking
}

/** A server's answer: [code], the bytes from [from] on, [length] of them still to come (-1: not said). */
class GetAnswer(val code: Int, val from: Long, val length: Long, val mark: String?, val body: InputStream?, private val end: () -> Unit = {}) : java.io.Closeable {
    override fun close() = end()
}

/**
 * Fetches emulators one after another into [dir] and checks each: whole, what its maker says it is, the right app and
 * signed by its maker. Only then it is [GetStage.Ready]; one that fails is deleted and the next goes on. The list is kept
 * in [state], so a stop in the middle goes on where it was. Plain Java but for what it is handed, so tests run it whole.
 */
class EmulatorQueue(
    private val dir: File, private val state: File, private val picks: (String) -> EmulatorApp?, private val sdk: Int,
    /** Opens a file from a byte on; [GetAnswer.mark] given again makes the server send the whole of a changed one. */
    private val open: (url: String, from: Long, mark: String?) -> GetAnswer,
    private val hold: () -> GetHold?, private val room: () -> Long, private val facts: (File) -> ApkFacts?,
    private val rest: (Long) -> Unit = { Thread.sleep(it) }, private val changed: (List<GetJob>) -> Unit = {},
) {
    private var list: List<GetJob> = read()

    val jobs: List<GetJob> get() = synchronized(this) { list }
    val pending: Boolean get() = jobs.any { it.open }
    @Volatile var held: GetHold? = null
        private set
    /** Bytes here of the one being fetched. */
    @Volatile var got = 0L
        private set

    fun file(id: String): File = File(dir, "$id.apk")
    private fun part(id: String): File = File(dir, "$id.part")
    fun gotOf(j: GetJob): Long = if (j.stage == GetStage.Loading) got else part(j.id).length()

    private fun read(): List<GetJob> = runCatching { Json.decodeFromString<List<GetJob>>(state.readText()) }.getOrDefault(emptyList()).mapNotNull { j ->
        when (j.stage) {
            // Cut off by Tandem's end: it goes on when asked to.
            GetStage.Loading, GetStage.Waiting, GetStage.Checking -> j.copy(stage = GetStage.Paused)
            GetStage.Asking, GetStage.Ready -> if (file(j.id).isFile) j.copy(stage = GetStage.Ready) else j.copy(stage = GetStage.Paused)
            GetStage.Done -> null
            else -> j
        }
    }

    private fun set(to: List<GetJob>) {
        val now = synchronized(this) {
            if (to == list) return
            list = to
            runCatching { if (to.isEmpty()) state.delete() else { val t = File(state.path + ".tmp"); t.writeText(Json.encodeToString(to)); t.renameTo(state) } }
            to
        }
        changed(now)
    }

    private fun change(id: String, with: (GetJob) -> GetJob) = synchronized(this) { set(list.map { if (it.id == id) with(it) else it }) }

    fun add(more: List<GetJob>) = synchronized(this) { set(list.filter { j -> more.none { it.id == j.id } } + more) }

    fun pause() = synchronized(this) { set(list.map { if (it.stage == GetStage.Waiting || it.stage == GetStage.Loading) it.copy(stage = GetStage.Paused) else it }) }
    fun resume() = synchronized(this) { set(list.map { if (it.stage == GetStage.Paused) it.copy(stage = GetStage.Waiting) else it }) }
    fun again(id: String) = change(id) { if (it.stage == GetStage.Failed) it.copy(stage = if (file(id).isFile) GetStage.Ready else GetStage.Waiting, trouble = null) else it }

    /** Android's part: it asks, it did it, or it didn't. An installed one leaves no file. */
    fun asking(id: String) = change(id) { it.copy(stage = GetStage.Asking, trouble = null) }
    fun ready(id: String) = change(id) { if (it.stage == GetStage.Asking) it.copy(stage = GetStage.Ready) else it }
    fun done(id: String) { change(id) { it.copy(stage = GetStage.Done, trouble = null) }; drop(id) }
    fun failed(id: String, why: GetTrouble) = change(id) { it.copy(stage = GetStage.Failed, trouble = why) }

    fun remove(id: String) { synchronized(this) { set(list.filter { it.id != id }) }; drop(id) }

    /** What is over goes from the list, and its files with it; so does any file nothing is asked for. */
    fun tidy() {
        val kept = synchronized(this) { set(list.filter { it.stage != GetStage.Done && it.stage != GetStage.Failed }); list }
        val names = kept.flatMap { listOf(file(it.id).name, part(it.id).name) }
        dir.listFiles()?.forEach { if (it.name !in names) it.delete() }
        if (kept.isEmpty()) dir.delete()
    }

    /** What was paused days ago goes, with the part of it that is here: that part would lie there for good. */
    fun forget(now: Long = System.currentTimeMillis()) = synchronized(this) {
        val old = list.filter { j -> j.stage == GetStage.Paused && part(j.id).let { it.isFile && now - it.lastModified() > KEPT_MS } }
        if (old.isNotEmpty()) { set(list - old.toSet()); old.forEach { drop(it.id) } }
    }

    private fun drop(id: String) { file(id).delete(); part(id).delete() }

    /** Fetches what waits until nothing does or nothing may. Blocking: its own thread, one at a time. */
    fun work() {
        while (true) {
            held = hold()
            if (held != null) { synchronized(this) { set(list.map { if (it.stage == GetStage.Loading) it.copy(stage = GetStage.Waiting) else it }) }; return }
            val j = synchronized(this) { list.firstOrNull { it.stage == GetStage.Waiting }?.also { j -> got = part(j.id).length(); change(j.id) { it.copy(stage = GetStage.Loading) } } } ?: return
            val why = try { fetch(j) } catch (_: Stopped) { continue } catch (e: Trouble) { e.why }
            if (why != null) { drop(j.id); change(j.id) { it.copy(stage = GetStage.Failed, trouble = why) } }
        }
    }

    private class Stopped : IOException()
    private class Trouble(val why: GetTrouble) : IOException()

    private fun live(id: String): Boolean = jobs.any { it.id == id && it.stage == GetStage.Loading }

    /** Null when [j] is here and right, else why not. */
    private fun fetch(j: GetJob): GetTrouble? {
        dir.mkdirs()
        val part = part(j.id)
        var tries = 0
        while (true) {
            val before = part.length()
            try { load(j, part); break } catch (e: Stopped) { throw e } catch (e: Trouble) { throw e } catch (_: IOException) {
                // Room can run out in the middle: that reads as a failed write.
                if (room() < MARGIN / 4) return GetTrouble.Room
                if (part.length() > before) tries = 0
                if (tries >= WAITS.size) return GetTrouble.Away
                rest(WAITS[tries++])
                if (!live(j.id)) throw Stopped()
                if (hold() != null) { change(j.id) { it.copy(stage = GetStage.Waiting) }; throw Stopped() }
            }
        }
        synchronized(this) { if (!live(j.id)) throw Stopped(); change(j.id) { it.copy(stage = GetStage.Checking) } }
        val why = check(j, part)
        if (why != null) return why
        if (!part.renameTo(file(j.id))) return GetTrouble.Room
        // Taken off the list while it was being checked.
        if (jobs.none { it.id == j.id }) { drop(j.id); return null }
        change(j.id) { it.copy(stage = GetStage.Ready) }
        return null
    }

    private fun load(j: GetJob, part: File) {
        val size = j.file.size
        if (size > MOST) throw Trouble(GetTrouble.Damaged)
        if (size > 0 && part.length() == size) return
        if (part.length() > size && size > 0) part.delete()
        val mark = jobs.firstOrNull { it.id == j.id }?.mark
        // Without a mark a part could be of another file.
        if (mark == null) part.delete()
        val have = part.length()
        // Twice: Android copies the file as it installs.
        if (room() < (size - have).coerceAtLeast(0) + size + MARGIN) throw Trouble(GetTrouble.Room)
        open(j.file.url, have, mark).use { a ->
            when {
                a.code in GONE -> throw Trouble(GetTrouble.Gone)
                a.code == 416 -> { part.delete(); throw IOException("range") }
                a.code !in 200..299 || a.body == null -> throw IOException("HTTP ${a.code}")
            }
            val go = if (a.code == 206 && a.from == have) have else 0L
            if (a.code == 206 && a.from != have) { part.delete(); throw IOException("range") }
            if (a.mark != mark) change(j.id) { it.copy(mark = a.mark) }
            val whole = if (size > 0) size else if (a.length >= 0) go + a.length else 0
            if (whole > MOST) throw Trouble(GetTrouble.Damaged)
            if (size == 0L && whole > 0) { change(j.id) { it.copy(file = it.file.copy(size = whole)) }; if (room() < whole * 2 + MARGIN) throw Trouble(GetTrouble.Room) }
            var at = go
            got = at
            java.io.FileOutputStream(part, go > 0).use { out ->
                val buf = ByteArray(64 * 1024)
                var looked = 0L
                while (true) {
                    if (!live(j.id)) throw Stopped()
                    // A second look now and then: Wi-Fi may have given way to mobile data.
                    if (at - looked > LOOK) { looked = at; if (hold() != null) throw IOException("held") }
                    val n = a.body!!.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    at += n
                    got = at
                    if (at > (if (whole > 0) whole else MOST)) throw Trouble(GetTrouble.Damaged)
                }
            }
            if (whole > 0 && at < whole) throw IOException("cut short")
        }
    }

    private fun check(j: GetJob, f: File): GetTrouble? {
        val want = j.file.sha256
        if (f.length() == 0L || (j.file.size > 0 && f.length() != j.file.size) || (want != null && sha(f) != want)) return GetTrouble.Damaged
        val app = picks(j.id) ?: return GetTrouble.Other
        return verdict(app, facts(f), sdk)
    }

    private fun sha(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Always left free. */
        const val MARGIN = 200L * 1024 * 1024
        /** A server's way of saying that there is no such file, or not any more. */
        internal val GONE = setOf(404, 410, 451)
        /** No emulator is larger, whatever its maker's page or server says. */
        internal const val MOST = 2L * 1024 * 1024 * 1024
        private const val KEPT_MS = 3 * 86_400_000L
        private const val LOOK = 4L * 1024 * 1024
        private val WAITS = longArrayOf(1_000, 3_000, 8_000, 15_000)

        /** Null when a file that says [f] is [app] by its own maker. */
        fun verdict(app: EmulatorApp, f: ApkFacts?, sdk: Int): GetTrouble? = when {
            f == null -> GetTrouble.Damaged
            f.pkg != app.pkg -> GetTrouble.Other
            app.certs.isEmpty() || f.certs != app.certs -> GetTrouble.Key
            f.sdk > sdk -> GetTrouble.Android
            else -> null
        }

        /** The room a list of files needs: each one's own and what Android makes of it, and the biggest once more while it installs. */
        fun need(sizes: List<Long>): Long = if (sizes.isEmpty()) 0 else sizes.sum() * 2 + sizes.max() + MARGIN
    }
}
