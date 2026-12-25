package io.github.zahakj.tandem.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.OffsetDateTime

/**
 * A RomM server (rommapp/romm), 4.8 or later: the first with keys of their own for apps, so no password is ever asked
 * for. Reads the list page by page, later only what changed since; a game's files are opened one by one, so discs and
 * folders come as they are, never as RomM's zip. Games are filed under Tandem's own folder names ([folderOf]) and
 * then found by the same scanner as any folder's.
 */
class RommSource(
    private val wire: Wire,
    /** The folder Tandem knows a system by, from the names a server gives it; null when it knows none of them. */
    private val folderOf: (List<String>) -> String? = { it.firstOrNull() },
) : Source {
    override fun check(): SourceInfo {
        val v = version(wire)
        me()
        return SourceInfo(NAME, v)
    }

    /** The key works and may read games. */
    private fun me() = get("/api/roms?limit=1&offset=0&$LEAN", 4 * 1024 * 1024)

    private fun get(path: String, max: Int): JsonElement = wire.request("GET", path, JSON) { r ->
        if (r.status != 200) throw refused(r.status)
        parse(r.text(max))
    }

    override fun list(previous: RemoteListing?, soFar: (RemoteListing) -> Unit, progress: (Int) -> Unit): RemoteListing {
        val began = System.currentTimeMillis()
        val since = previous?.folders?.get(AFTER)
        val ids = if (since == null) null else runCatching { ids() }.getOrElse { if (it is SourceError && it.kind == SourceError.Kind.Gone) null else throw it }
        val files = LinkedHashMap<String, RemoteFile>()
        val details = LinkedHashMap<String, RemoteDetails>()
        var skipped = 0
        val changed = HashSet<String>()
        val fresh = ArrayList<Pair<List<RemoteFile>, Pair<String, RemoteDetails>>>()
        var offset = 0
        // An hour's overlap, for clocks that disagree.
        val after = if (since != null && ids != null) "&updated_after=" + Percent.encode(Instant.ofEpochMilli(since - 3_600_000).toString()) else ""
        while (true) {
            val page = get("/api/roms?limit=$PAGE&offset=$offset&order_by=id&order_dir=asc&$LEAN$after", 48 * 1024 * 1024) as? JsonObject ?: throw SourceError(SourceError.Kind.Server)
            val items = page["items"] as? JsonArray ?: throw SourceError(SourceError.Kind.Server)
            for (it in items) {
                val o = it as? JsonObject ?: continue
                val id = o.int("id")?.toString() ?: continue
                changed += id
                val (own, bad, d) = rom(o, id)
                skipped += bad
                if (own.isNotEmpty()) fresh += own to d
            }
            offset += items.size
            progress(offset)
            if (items.isEmpty() || items.size < PAGE && offset >= (page.int("total") ?: 0L)) break
            if (offset > MOST_GAMES) throw SourceError(SourceError.Kind.TooBig)
        }
        if (previous != null && ids != null) {
            skipped += previous.skipped
            for (f in previous.files) { val id = f.ref?.substringBefore('/'); if (id != null && id in ids && id !in changed) files[f.path] = f }
            for ((p, d) in previous.details) if (d.id in ids && d.id !in changed) details[p] = d
        }
        for ((own, d) in fresh) {
            own.forEach { files[it.path] = it }
            details[d.first] = d.second
        }
        val before = previous?.files.orEmpty().filter { it.name.endsWith(".m3u", true) }.associateBy { it.path }
        val playlists = LinkedHashMap<String, List<String>>()
        for (f in files.values) {
            if (!f.name.endsWith(".m3u", true) || f.size !in 1..65_536) continue
            val known = previous?.playlists?.get(f.path)
            playlists[f.path] = if (known != null && before[f.path] == f) known
            else open(f).use { s -> io.github.zahakj.tandem.Discs.entries(String(s.stream.readNBytesOf(65_536), Charsets.UTF_8)) }
        }
        return RemoteListing(files.values.toList(), mapOf(AFTER to began), playlists, details, skipped)
    }

    private fun ids(): Set<String> = (get("/api/roms/identifiers", 16 * 1024 * 1024) as? JsonArray ?: throw SourceError(SourceError.Kind.Server)).mapNotNullTo(HashSet()) { (it as? JsonPrimitive)?.content }

    /** One game: its files under Tandem's folders, how many had names that can't be kept, and what is said about it. */
    private fun rom(o: JsonObject, id: String): Triple<List<RemoteFile>, Int, Pair<String, RemoteDetails>> {
        val slug = o.text("platform_fs_slug").orEmpty()
        val base = o.text("fs_path").orEmpty().trim('/')
        val out = ArrayList<RemoteFile>()
        var bad = 0
        val system = folderOf(listOfNotNull(slug, o.text("platform_slug"), o.text("platform_display_name")).filter { it.isNotEmpty() })
        if (system != null && SafePath.name(system) && o.flag("missing_from_fs") != true) for (e in (o["files"] as? JsonArray).orEmpty()) {
            val f = e as? JsonObject ?: continue
            if (f.flag("missing_from_fs") == true) continue
            if (f.text("category")?.lowercase() in NOT_GAMES) continue
            val name = f.text("file_name") ?: continue
            val dir = f.text("file_path").orEmpty().trim('/')
            val under = if (dir == base) "" else if (dir.startsWith("$base/")) dir.removePrefix("$base/") + "/" else { bad++; continue }
            val path = "$system/$under$name"
            if (name.startsWith(".") && SafePath.name(name)) continue
            if (!SafePath.path(path)) { bad++; continue }
            val ext = name.substringAfterLast('.', "").lowercase()
            out += RemoteFile(
                path, f.int("file_size_bytes") ?: -1, time(o.text("created_at")),
                // RomM's hash of an archive is of what is inside it, so it says nothing about the file itself.
                if (ext in PACKED) null else f.text("md5_hash")?.lowercase()?.takeIf { h -> h.length == 32 && h.all { it in "0123456789abcdef" } },
                "$id/${f.int("id") ?: continue}",
            )
        }
        val m = o["metadatum"] as? JsonObject
        val d = RemoteDetails(
            id, o.text("name")?.take(300), o.text("summary")?.take(6_000), m.texts("genres").take(8),
            (m.texts("developers").ifEmpty { m.texts("companies") }).firstOrNull()?.take(200), m.texts("publishers").firstOrNull()?.take(200),
            m?.int("first_release_date")?.let { runCatching { Instant.ofEpochMilli(it).atOffset(java.time.ZoneOffset.UTC).year }.getOrNull() }?.takeIf { it in 1950..2100 },
            m?.text("player_count")?.takeIf { it.length < 20 }, m?.number("average_rating")?.let { (it / 100f).coerceIn(0f, 1f) }?.takeIf { it > 0 },
            // Only a picture of the server's own; an address elsewhere is never fetched.
            (o.text("path_cover_large") ?: o.text("path_cover_small"))?.takeIf { it.startsWith("/assets/") && ".." !in it && it.length < 1_000 },
        )
        // A game that is one file goes by that file, one that is a folder by the folder.
        val key = if (out.size == 1) out[0].path else "$system/" + o.text("fs_name").orEmpty()
        return Triple(out, bad, key to d)
    }

    override fun open(file: RemoteFile, from: Long, validator: String?): RemoteStream {
        val (rom, id) = file.ref?.split('/')?.takeIf { p -> p.size == 2 && p.all { s -> s.isNotEmpty() && s.all(Char::isDigit) } } ?: throw SourceError(SourceError.Kind.Gone)
        val headers = LinkedHashMap<String, String>()
        if (from > 0 && validator != null) { headers["Range"] = "bytes=$from-"; headers["If-Range"] = validator }
        val (r, end) = wire.open("GET", "/api/roms/$rom/content/${Percent.encode(file.name)}?file_ids=$id", headers)
        return FolderSource.answered(r, end, from)
    }

    override fun art(details: RemoteDetails, max: Int): ByteArray? {
        val at = details.art ?: return null
        val path = at.substringBefore('?').split('/').joinToString("/") { Percent.encode(Percent.decode(it) ?: it) }
        return wire.request("GET", path, mapOf("Accept" to "image/*")) { r -> if (r.status == 200) r.bytes(max) else if (r.status == 404) null else throw refused(r.status) }
    }

    override fun close() = wire.close()

    /** A code shown here, for the person to approve on the server's own page. */
    class Pairing(val device: String, val code: String, val path: String, val everyMs: Long, val untilMs: Long, /** [path] with the code filled in, for the picture a phone scans. */ val full: String = path)

    companion object {
        const val NAME = "RomM"
        /** The first version with keys for apps. */
        val OLDEST = 4 to 8
        private const val AFTER = "@after"
        private const val PAGE = 250
        private const val MOST_GAMES = 300_000
        private const val LEAN = "with_char_index=false&with_rom_id_index=false&with_filter_values=false&with_provider_metadata=false&with_files=true"
        private val JSON = mapOf("Accept" to "application/json")
        private val NOT_GAMES = setOf("manual", "soundtrack", "cheat", "patch", "update", "dlc", "screenshot", "video")
        private val PACKED = setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz", "chd", "rvz", "cso", "zso", "wbfs")
        /** Reading games and their pictures, and nothing more. */
        val READ = listOf("me.read", "roms.read", "platforms.read", "collections.read")

        private val json = Json { isLenient = false }
        private fun parse(t: String): JsonElement = try { json.parseToJsonElement(t) } catch (e: Exception) { throw SourceError(SourceError.Kind.NotIt, cause = e) } catch (e: StackOverflowError) { throw SourceError(SourceError.Kind.NotIt) }
        private fun JsonObject.prim(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }
        private fun JsonObject.text(k: String): String? = prim(k)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        private fun JsonObject.int(k: String): Long? = prim(k)?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.toLong()
        private fun JsonObject.number(k: String): Float? = prim(k)?.content?.toFloatOrNull()
        private fun JsonObject.flag(k: String): Boolean? = prim(k)?.content?.toBooleanStrictOrNull()
        private fun JsonObject?.texts(k: String): List<String> = (this?.get(k) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { s -> s.isNotBlank() } }.orEmpty()
        private fun time(t: String?): Long = t?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

        private fun refused(status: Int) = SourceError(
            when (status) { 401 -> SourceError.Kind.Denied; 403 -> SourceError.Kind.Scope; 404, 410 -> SourceError.Kind.Gone; else -> SourceError.Kind.Server }, status,
        )

        private fun java.io.InputStream.readNBytesOf(max: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream(); val b = ByteArray(8192)
            while (true) { val n = read(b); if (n < 0) return out.toByteArray(); out.write(b, 0, n); if (out.size() > max) throw SourceError(SourceError.Kind.TooBig) }
        }

        /** The version at [wire], without a key; NotIt when no RomM answers, TooOld when Tandem can't use it. */
        fun version(wire: Wire): String {
            val o = wire.request("GET", "/api/heartbeat", JSON) { r -> if (r.status != 200) throw SourceError(SourceError.Kind.NotIt, r.status) else parse(r.text(512 * 1024)) } as? JsonObject
            val v = (o?.get("SYSTEM") as? JsonObject)?.text("VERSION") ?: throw SourceError(SourceError.Kind.NotIt)
            val n = Regex("""^v?(\d{1,4})\.(\d{1,4})""").find(v)
            // A development build says no number: it is newer than any.
            if (n != null) { val (a, b) = n.destructured; if (a.toInt() < OLDEST.first || (a.toInt() == OLDEST.first && b.toInt() < OLDEST.second)) throw SourceError(SourceError.Kind.TooOld, detail = v.take(20)) }
            return v.take(30)
        }

        /** Asks for a code to show; null when this RomM can't (before 5.4), and the person types one from it instead. */
        fun startPairing(wire: Wire, device: String, name: String, app: String, scopes: List<String> = READ): Pairing? {
            val body = buildJsonObject {
                put("client_device_identifier", device); put("name", name); put("client", "Tandem"); put("platform", "android"); put("client_version", app)
                putJsonArray("requested_scopes") { scopes.forEach { add(it) } }
            }.toString().toByteArray()
            return wire.request("POST", "/api/auth/device/init", JSON, body) { r ->
                if (r.status == 404 || r.status == 405) return@request null
                if (r.status !in 200..201) throw refused(r.status)
                val o = parse(r.text(64 * 1024)) as? JsonObject ?: throw SourceError(SourceError.Kind.Server)
                val code = o.text("user_code")?.takeIf { c -> c.length in 4..16 && c.all { it.isLetterOrDigit() || it == '-' } } ?: throw SourceError(SourceError.Kind.Server)
                fun page(key: String) = o.text(key)?.takeIf { it.startsWith("/") && !it.startsWith("//") && it.length < 200 && it.all { c -> c in '!'..'~' } }
                val path = page("verification_path") ?: "/pair/device"
                Pairing(
                    o.text("device_code") ?: throw SourceError(SourceError.Kind.Server), code, path,
                    (o.int("interval") ?: 5L).coerceIn(2, 60) * 1000, System.currentTimeMillis() + (o.int("expires_in") ?: 600L).coerceIn(30, 1800) * 1000,
                    page("verification_path_complete") ?: path,
                )
            }
        }

        /** What came of asking whether the code was approved: a key and the server's name for this device, or nothing yet. */
        class Approved(val token: String, val device: String)
        class PairingOver(val refused: Boolean) : java.io.IOException()

        fun askPairing(wire: Wire, p: Pairing): Approved? =
            wire.request("POST", "/api/auth/device/token", JSON, buildJsonObject { put("device_code", p.device) }.toString().toByteArray()) { r ->
                val o = runCatching { parse(r.text(64 * 1024)) as? JsonObject }.getOrNull()
                if (r.status in 200..201) return@request Approved(o?.text("access_token")?.takeIf(::keyLike) ?: throw SourceError(SourceError.Kind.Server), o.text("device_id").orEmpty().take(100))
                val why = o?.text("detail") ?: (o?.get("detail") as? JsonObject)?.text("error") ?: o?.text("error")
                when {
                    r.status == 429 || why == "authorization_pending" || why == "slow_down" -> null
                    why == "access_denied" -> throw PairingOver(refused = true)
                    why == "expired_token" || r.status == 404 -> throw PairingOver(refused = false)
                    else -> throw refused(r.status)
                }
            }

        /** Trades the short code a RomM shows under Client API Tokens for a key. */
        fun exchange(wire: Wire, code: String): String {
            val clean = code.filter { it.isLetterOrDigit() }.uppercase()
            return wire.request("POST", "/api/client-tokens/exchange", JSON, buildJsonObject { put("code", clean) }.toString().toByteArray()) { r ->
                if (r.status !in 200..201) throw SourceError(if (r.status >= 500) SourceError.Kind.Server else SourceError.Kind.Denied, r.status)
                (parse(r.text(64 * 1024)) as? JsonObject)?.text("raw_token")?.takeIf(::keyLike) ?: throw SourceError(SourceError.Kind.Server)
            }
        }

        fun keyLike(t: String): Boolean = t.length in 16..4_000 && t.all { it in '!'..'~' }
    }
}
