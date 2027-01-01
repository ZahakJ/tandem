package io.github.zahakj.tandem

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * RetroAchievements' line about a game while it was played ("In the Lower Harbour, 3 lamps lit"), the last one of each
 * game. It comes with the profile and is only about the game played last, so it is kept here by RetroAchievements' id of
 * the game. Only on the device, and gone with signing out.
 */
object RaSeen {
    const val FILE = "seen.json"
    private const val MOST = 300

    /** [at] is epoch ms; 0 when RetroAchievements didn't say. */
    @Serializable
    data class Line(val text: String, val at: Long = 0)

    private val json = Json { ignoreUnknownKeys = true }

    /** What [p] says of the game played last, or null: nothing, or only that it was played, which the page shows better. */
    fun of(p: RetroAchievements.Profile): Pair<Int, Line>? {
        val text = p.richPresence
        if (p.lastGame <= 0 || text.isBlank() || text.startsWith("Playing ") || text.equals("Unknown", ignoreCase = true)) return null
        val at = runCatching { java.time.LocalDateTime.parse(p.presenceAt.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrDefault(0L)
        return p.lastGame to Line(text.take(200), at)
    }

    @Synchronized fun read(filesDir: File): Map<String, Line> =
        runCatching { json.decodeFromString<Map<String, Line>>(File(filesDir, "ra/$FILE").readText()) }.getOrDefault(emptyMap())

    @Synchronized fun forget(filesDir: File) { File(filesDir, "ra/$FILE").delete() }

    /** Keeps what [p] says, unless it is no longer [wanted]: the answer may come after signing out. */
    @Synchronized fun keep(filesDir: File, p: RetroAchievements.Profile, wanted: () -> Boolean = { true }) {
        val (id, line) = of(p) ?: return
        if (!wanted()) return
        val had = read(filesDir)
        if (had["$id"] == line) return
        // The one just seen goes last; past [MOST] the oldest go.
        val now = (had - "$id" + ("$id" to line)).entries.toList().takeLast(MOST).associate { it.key to it.value }
        runCatching {
            val f = File(filesDir, "ra/$FILE"); f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp"); tmp.writeText(json.encodeToString(now)); if (!tmp.renameTo(f)) tmp.delete()
        }
    }
}
