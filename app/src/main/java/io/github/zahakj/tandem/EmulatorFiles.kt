package io.github.zahakj.tandem

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An emulator's file at its own maker's: [version] to show, [size] in bytes (0: not said), [sha256] in hex where the maker gives one. */
@Serializable
data class EmulatorFile(val version: String, val name: String, val url: String, val size: Long = 0, val sha256: String? = null)

/**
 * Reads what GitHub and libretro's server answer, and picks the file for this handheld. An address is never taken as
 * it comes: only the emulator's own releases ([own]) and, from there, GitHub's file servers ([trusted]).
 */
object EmulatorFiles {
    private const val LIBRETRO = "https://buildbot.libretro.com/stable/"
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable private class Asset(val name: String = "", @SerialName("browser_download_url") val url: String = "", val size: Long = 0, val digest: String? = null)
    @Serializable private class Release(
        @SerialName("tag_name") val tag: String = "", val draft: Boolean = false, val prerelease: Boolean = false,
        val assets: List<Asset> = emptyList(), @SerialName("published_at") val published: String? = null,
    )

    /** Where to ask what is newest, in turn: the latest release, then the last few, where the latest is for something else. */
    fun questions(from: EmulatorSource): List<String> = when {
        from.github != null -> "https://api.github.com/repos/${from.github}/releases".let { if (from.tag != null) listOf("$it/tags/${from.tag}") else listOf("$it/latest", "$it?per_page=15") }
        from.libretro != null -> listOf(LIBRETRO)
        else -> emptyList()
    }

    /** The host a file comes from, to show. */
    fun site(from: EmulatorSource): String? = when { from.github != null -> "github.com"; from.libretro != null -> "libretro.com"; else -> null }

    /** The newest finished release's file for [h] in [answer]; null when there is none. */
    fun newest(from: EmulatorSource, answer: String, h: Handheld): EmulatorFile? = runCatching {
        if (from.libretro != null) return@runCatching libretro(from, answer)
        val all = answer.trimStart().let { if (it.startsWith("[")) json.decodeFromString<List<Release>>(it) else listOf(json.decodeFromString<Release>(it)) }
        all.filter { !it.draft && !it.prerelease }.firstNotNullOfOrNull { r ->
            val a = pick(from, h) { p -> r.assets.firstOrNull { p.name.matches(it.name) && own(from, it.url) } } ?: return@firstNotNullOfOrNull null
            // A release that is always the newest build has no number: its day says which it is.
            val version = if (from.tag != null) r.published.orEmpty().take(10) else version(r.tag)
            EmulatorFile(version, a.name, a.url, a.size.coerceAtLeast(0), a.digest?.removePrefix("sha256:")?.lowercase()?.takeIf { it.matches(SHA) })
        }
    }.getOrNull()

    /** The release that was looked at when the list was made. */
    fun checked(from: EmulatorSource, h: Handheld): EmulatorFile? = when {
        from.checked == null -> null
        from.libretro != null -> EmulatorFile(from.checked, from.libretro, "$LIBRETRO${from.checked}/android/${from.libretro}", from.size)
        else -> pick(from, h) { it.takeIf { a -> a.file != null } }?.let { a ->
            EmulatorFile(if (from.tag != null) "" else version(from.checked), a.file!!, "https://github.com/${from.github}/releases/download/${from.checked}/${a.file}", a.size, a.sha256)
        }
    }

    private fun <T : Any> pick(from: EmulatorSource, h: Handheld, of: (ApkAsset) -> T?): T? =
        from.assets.filter { it.sdk <= h.sdk && (it.cpu != "armv8.2" || h.v82) }.firstNotNullOfOrNull(of)

    private fun libretro(from: EmulatorSource, page: String): EmulatorFile? =
        Regex("""href="(?:/stable/)?(\d+(?:\.\d+)+)/"""").findAll(page).map { it.groupValues[1] }.maxWithOrNull(Releases::compare)?.let { v ->
            // The size is known for the one that was looked at; else the download says it.
            EmulatorFile(v, from.libretro!!, "$LIBRETRO$v/android/${from.libretro}", if (v == from.checked) from.size else 0)
        }

    private fun version(tag: String): String = tag.trim().removePrefix("v")

    fun own(from: EmulatorSource, url: String): Boolean = from.github != null && url.startsWith("https://github.com/${from.github}/releases/download/", ignoreCase = true) && ".." !in url

    /** Where a download may lead: https, at the makers' own hosts. */
    fun trusted(url: String): Boolean = runCatching {
        val u = java.net.URI(url)
        val host = u.host.orEmpty().lowercase()
        u.scheme.equals("https", true) && u.userInfo == null && (host == "github.com" || host == "api.github.com" || host.endsWith(".githubusercontent.com") || host == "buildbot.libretro.com")
    }.getOrDefault(false)

    private val SHA = Regex("[0-9a-f]{64}")
}

/** What an APK says it is: its package, the certificates it is signed with (SHA-256 in hex) and the least Android it runs on. */
data class ApkFacts(val pkg: String, val certs: Set<String>, val sdk: Int = 0)
