package io.github.zahakj.tandem.data

/** What came of a source for one game's pictures of one kind. */
enum class Heard {
    Found, Nothing,
    /** Asked, without an answer. */
    Failed,
    /** It didn't take the key or login. */
    Refused,
    /** The account's limit is used up. */
    Spent,
    /** It has no games of this system. */
    OtherSystems,
    /** Not asked: the whole search stayed on the device (offline, private mode, a hidden game). */
    NotAsked,
    NeedsAccount,
    /** LaunchBox without its database: it needs no account, but is a download the player starts. */
    NeedsDownload,
    Off,
}

/** [source], what came of it, how many pictures, and why when it says so itself. */
data class SourceWord(val source: ScrapeSource, val heard: Heard, val count: Int = 0, val why: String = "")

/**
 * What the art chooser says of each source that has pictures of [kind]: what was asked and what wasn't, and why, so a
 * page without pictures says what to do about it. Those to do something about come first after those that answered.
 */
object SourceWords {
    fun of(cfg: ScrapeSettings, kind: MediaKind, systems: List<String>, found: Gallery, launchBoxReady: Boolean): List<SourceWord> =
        cfg.sourceOrder.filter { kind in it.kinds || (it == ScrapeSource.Libretro && kind == MediaKind.Hero) }.map { s ->
            val n = found.byKind[kind].orEmpty().count { it.source == s.label }
            val heard = when {
                n > 0 && (kind to s) !in found.kept -> Heard.Found
                s == ScrapeSource.LaunchBox && ScrapeSystems.launchBox(systems) == null -> Heard.OtherSystems
                s == ScrapeSource.Libretro && ScrapeSystems.libretroAll(systems).isEmpty() -> Heard.OtherSystems
                !cfg.isOn(s) -> Heard.Off
                !cfg.configured(s) -> Heard.NeedsAccount
                // Before the download, which would be refused just the same.
                found.unasked -> Heard.NotAsked
                s == ScrapeSource.LaunchBox && !launchBoxReady -> Heard.NeedsDownload
                s in found.refused -> Heard.Refused
                s in found.limits -> Heard.Spent
                s in found.trouble -> Heard.Failed
                else -> Heard.Nothing
            }
            SourceWord(s, heard, n, found.trouble[s].orEmpty())
        }.sortedBy { ORDER.indexOf(it.heard) }

    private val ORDER = listOf(Heard.Found, Heard.NeedsDownload, Heard.NeedsAccount, Heard.Refused, Heard.Failed, Heard.Spent, Heard.Nothing, Heard.NotAsked, Heard.Off, Heard.OtherSystems)
}

/** The sources that said their limit is used up, so the art chooser leaves them alone until then. Another account has its own. */
internal object SourceLimits {
    class Limit(val account: List<String>, val until: Long, val why: String)

    private val all = java.util.concurrent.ConcurrentHashMap<ScrapeSource, Limit>()

    fun reached(s: ScrapeSource, account: List<String>, until: Long, why: String) { all[s] = Limit(account, until, why) }

    /** The limit that holds for [s] with [account] now, or null when it can be asked. */
    fun of(s: ScrapeSource, account: List<String>, now: Long = System.currentTimeMillis()): Limit? = all[s]?.takeIf { it.account == account && now < it.until }

    fun clear() = all.clear()
}
