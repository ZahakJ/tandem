package io.github.zahakj.tandem

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An emulator's file at its own maker's: [version] to show, [size] in bytes (0: not said), [sha256] in hex where the maker gives one. */
@Serializable
data class EmulatorFile(val version: String, val name: String, val url: String, val size: Long = 0, val sha256: String? = null)

/**
 * Reads what GitHub, GitLab, a maker's own server and libretro's answer, and picks the file for this handheld. An address is never taken as
 * it comes: only the emulator's own releases ([own]) and, from there, the makers' file servers ([trusted]).
 */
object EmulatorFiles {
    private const val LIBRETRO = "https://buildbot.libretro.com/stable/"
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable private class Asset(val name: String = "", @SerialName("browser_download_url") val url: String = "", val size: Long = 0, val digest: String? = null)
    @Serializable private class Release(
        @SerialName("tag_name") val tag: String = "", val draft: Boolean = false, val prerelease: Boolean = false,
        val assets: List<Asset> = emptyList(), @SerialName("published_at") val published: String? = null,
    )

    /** GitLab's: no size or checksum, and a file can be a link to anywhere: [target] is where it really leads. */
    @Serializable private class LabLink(val name: String = "", @SerialName("direct_asset_url") val url: String = "", @SerialName("url") val target: String = "")
    @Serializable private class LabLinks(val links: List<LabLink> = emptyList())
    @Serializable private class LabRelease(@SerialName("tag_name") val tag: String = "", @SerialName("upcoming_release") val upcoming: Boolean = false, val assets: LabLinks = LabLinks())

    /** Where to ask what is newest, in turn: the latest release, then the last few, where the latest is for something else. */
    fun questions(from: EmulatorSource): List<String> = when {
        from.github != null -> "https://api.github.com/repos/${from.github}/releases".let { if (from.tag != null) listOf("$it/tags/${from.tag}") else listOf("$it/latest", "$it?per_page=15") }
        from.gitlab != null -> listOf("https://gitlab.com/api/v4/projects/${from.gitlab.replace("/", "%2F")}/releases?per_page=15")
        from.forge != null -> "https://${from.forge.host}/api/v1/repos/${from.forge.repo}/releases".let { listOf("$it/latest", "$it?limit=15") }
        from.site != null -> listOf(from.site.page)
        from.libretro != null -> listOf(LIBRETRO)
        else -> emptyList()
    }

    /** The host a file comes from, to show. */
    fun site(from: EmulatorSource): String? = when { from.github != null -> "github.com"; from.gitlab != null -> "gitlab.com"; from.libretro != null -> "libretro.com"; from.forge != null -> from.forge.host; from.site != null -> java.net.URI(from.site.page).host.removePrefix("www.").removePrefix("downloads."); else -> null }

    /** The newest finished release's file for [h] in [answer], which [at] gave; null when there is none. */
    fun newest(from: EmulatorSource, answer: String, h: Handheld, at: String = ""): EmulatorFile? = runCatching {
        if (from.libretro != null) return@runCatching libretro(from, answer)
        if (from.site != null) return@runCatching site(from, answer, h, at)
        val all = if (from.gitlab != null) gitlab(from, answer) else answer.trimStart().let { if (it.startsWith("[")) json.decodeFromString<List<Release>>(it) else listOf(json.decodeFromString<Release>(it)) }
        val found = all.filter { !it.draft && !it.prerelease }.mapNotNull { r ->
            val a = pick(from, h) { p -> r.assets.firstOrNull { p.name.matches(it.name) && own(from, it.url) } } ?: return@mapNotNull null
            // A release that is always the newest build has no number: its day says which it is.
            val version = if (from.tag != null) r.published.orEmpty().take(10) else version(r.tag)
            // A server that says neither size nor checksum: the ones of the release that was looked at hold for that release.
            val seen = if ((from.forge != null || from.gitlab != null) && r.tag == from.checked) from.assets.firstOrNull { it.file == a.name } else null
            EmulatorFile(version, a.name, a.url, a.size.coerceAtLeast(0).takeIf { it > 0 } ?: seen?.size ?: 0, a.digest?.removePrefix("sha256:")?.lowercase()?.takeIf { it.matches(SHA) } ?: seen?.sha256)
        }
        // GitLab lists by day, where an old version mended later stands first; GitHub and the others name their latest themselves.
        if (from.gitlab != null) found.maxWithOrNull { a, b -> Releases.compare(a.version, b.version) } else found.firstOrNull()
    }.getOrNull()

    /** GitLab's [answer] as GitHub would put it, newest first; only files that lie in the project's own release and lead nowhere but to GitLab. */
    private fun gitlab(from: EmulatorSource, answer: String): List<Release> = json.decodeFromString<List<LabRelease>>(answer).map { r ->
        Release(r.tag, draft = r.upcoming, assets = r.assets.links.filter { it.url == address(from, r.tag, it.name) && trusted(it.target) && java.net.URI(it.target).host.equals("gitlab.com", true) }.map { Asset(it.name, it.url) })
    }

    /** Whole addresses of files a page names, and names alone, which lie beside a list. */
    private val NAMED = Regex("""["'>]([^"'<>\s]+\.apk)(?=["'<])""")
    private val FOLDER = Regex("""href="(\d+(?:\.\d+)+)/"""")

    private fun site(from: EmulatorSource, page: String, h: Handheld, at: String): EmulatorFile? {
        val home = from.site!!.files
        val all = NAMED.findAll(page).map { it.groupValues[1] }.map { if ("/" in it) it else at + it }.filter { own(from, it) }.map { it to it.substring(home.length).split('/') }.filter { it.second.size == 2 }.toList()
        return pick(from, h) { p ->
            all.mapNotNull { (url, way) -> p.name.matchEntire(way[1])?.let { m -> EmulatorFile(version(way[0], m), way[1], url).let { f -> if (way[0] == from.checked && way[1] == p.file) f.copy(size = p.size, sha256 = p.sha256) else f } } }
                .maxWithOrNull { a, b -> Releases.compare(a.version, b.version).takeIf { it != 0 } ?: a.version.compareTo(b.version) }
        }
    }

    /** What the file's own name says ("scummvm-2026.4.1-…"), else its release's folder ("2_0_2"). */
    private fun version(folder: String, name: MatchResult): String = name.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: version(folder.replace('_', '.'))

    /** What [question] leads to: [get] answers an address. A list of folders is asked once more. */
    fun ask(from: EmulatorSource, question: String, h: Handheld, get: (String) -> String): EmulatorFile? {
        val answer = get(question)
        return newest(from, answer, h, question) ?: further(from, answer)?.let { newest(from, get(it), h, it) }
    }

    /** Where to look next when [answer] is a list of releases' folders and no files: into the newest. */
    fun further(from: EmulatorSource, answer: String): String? =
        if (from.site == null || from.site.page != from.site.files) null else FOLDER.findAll(answer).map { it.groupValues[1] }.maxWithOrNull(Releases::compare)?.let { "${from.site.files}$it/" }

    /** The release that was looked at when the list was made. */
    fun checked(from: EmulatorSource, h: Handheld): EmulatorFile? = when {
        from.checked == null -> null
        from.libretro != null -> EmulatorFile(from.checked, from.libretro, "$LIBRETRO${from.checked}/android/${from.libretro}", from.size)
        else -> pick(from, h) { it.takeIf { a -> a.file != null } }?.let { a ->
            EmulatorFile(if (from.tag != null) "" else if (from.site != null) version(from.checked, a.name.matchEntire(a.file!!)!!) else version(from.checked), a.file!!, address(from, from.checked, a.file), a.size, a.sha256)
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

    /** Where the files of its releases lie, a folder for each. */
    private fun home(from: EmulatorSource): String? = from.github?.let { "https://github.com/$it/releases/download/" } ?: from.gitlab?.let { "https://gitlab.com/$it/-/releases/" } ?: from.forge?.files ?: from.site?.files

    private fun address(from: EmulatorSource, tag: String, name: String): String = "${home(from)}$tag/${if (from.gitlab != null) "downloads/" else ""}$name"

    fun own(from: EmulatorSource, url: String): Boolean = home(from)?.let { url.startsWith(it, ignoreCase = true) && ".." !in url } == true

    /** The makers' servers, GitHub's file servers aside: named here, so the list of emulators can't add one. */
    private val HOSTS = setOf("github.com", "api.github.com", "gitlab.com", "buildbot.libretro.com", "git.eden-emu.dev", "stable.eden-emu.dev", "dolphin-emu.org", "dl.dolphin-emu.org", "www.ppsspp.org", "downloads.scummvm.org", "easyrpg.org")

    /** Where a download may lead: https, at the makers' own hosts. */
    fun trusted(url: String): Boolean = runCatching {
        val u = java.net.URI(url)
        val host = u.host.orEmpty().lowercase()
        u.scheme.equals("https", true) && u.userInfo == null && (host in HOSTS || host.endsWith(".githubusercontent.com"))
    }.getOrDefault(false)

    private val SHA = Regex("[0-9a-f]{64}")
}

/** What an APK says it is: its package, the certificates it is signed with (SHA-256 in hex) and the least Android it runs on. */
data class ApkFacts(val pkg: String, val certs: Set<String>, val sdk: Int = 0)
