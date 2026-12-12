package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.serialization.json.*
import java.net.URI
import java.util.concurrent.TimeUnit

/** Only API requests carry the personal key. Media downloads use the regular scraper. */
internal class IidbClient(private val key: String) {
    private fun request(path: String, body: JsonObject? = null): JsonObject {
        if (System.currentTimeMillis() < retryAt) throw SourceDown(Tx.s(R.string.scrape_iidb_limited))
        val bytes = try {
            Net.bytes(
                "https://iidb-api.iisu.network/api/v1/$path",
                headers = mapOf("X-API-Key" to key, "Content-Type" to "application/json"),
                maxBytes = 1 shl 20, post = body?.toString()?.toByteArray(), followRedirects = false,
            )
        } catch (e: HttpError) {
            when (e.code) {
                401, 403 -> throw SourceDown(Tx.s(R.string.scrape_iidb_denied))
                429 -> {
                    val seconds = e.retryAfter?.toLongOrNull()?.coerceIn(1, Int.MAX_VALUE.toLong()) ?: 60
                    retryAt = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(seconds)
                    throw SourceDown(Tx.s(R.string.scrape_iidb_limited))
                }
                else -> throw e
            }
        }
        return Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
    }

    fun verify() { requireNotNull(request("me/access")["user_id"]?.jsonPrimitive?.contentOrNull) }

    fun artwork(title: String, console: String, region: Region, kinds: Collection<MediaKind>): Map<MediaKind, List<String>> {
        val slots = supported.filterKeys { it in kinds }
        if (slots.isEmpty()) return emptyMap()
        val body = buildJsonObject {
            put("title", title)
            if (console.isNotBlank()) put("preferred_console", console.take(64))
            put("preferred_region", region.tag)
            put("artwork", "recommended")
            putJsonArray("slots") { slots.values.forEach { add(it) } }
            put("candidates_per_slot", 2)
        }
        return parseArtwork(request("resolve", body), slots)
    }

    companion object {
        @Volatile private var retryAt = 0L
        val supported = mapOf(
            MediaKind.Box to "boxart", MediaKind.Hero to "background",
            MediaKind.Logo to "logo", MediaKind.Gameplay to "screenshot",
        )

        internal fun parseArtwork(result: JsonObject, slots: Map<MediaKind, String>): Map<MediaKind, List<String>> {
            if (result["match"]?.jsonObject?.get("status")?.jsonPrimitive?.content != "matched") return emptyMap()
            val art = result["artwork"] as? JsonObject ?: return emptyMap()
            return slots.mapValues { (_, slot) ->
                (art[slot] as? JsonArray).orEmpty().mapNotNull { asset ->
                    val url = (asset as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
                    val uri = url?.let { runCatching { URI(it) }.getOrNull() }
                    url?.takeIf { uri?.scheme == "https" && uri.host != null && uri.userInfo == null }
                }
            }
        }
    }
}
