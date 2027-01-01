package io.github.zahakj.tandem.data

/** What an app is for, as far as Android says so itself (its category, or that it is a browser). */
enum class AppUse { Media, Web, Other }

/** One installed app as All apps sorts it. */
data class ShelfApp(
    val pkg: String,
    val label: String,
    val use: AppUse = AppUse.Other,
    /** Came with the device, and nothing Android knows as video, music or the web. */
    val system: Boolean = false,
    val emulator: Boolean = false,
    /** When Tandem last opened it, 0 for never. */
    val opened: Long = 0,
)

/** [All]: the one shelf of somebody with few apps. */
enum class ShelfKind { All, Pinned, Lately, Media, Web, More, Emulators, System }

data class AppShelf(val kind: ShelfKind, val apps: List<ShelfApp>)

/**
 * All apps in the order it shows them: the player's pinned apps in their own order, those opened lately, then by what
 * they are for, then the rest; emulators and the device's own tools last. An app stands in one place only, so the
 * highlight always knows where it is.
 */
object AppShelves {
    /** Apps under "Lately" where nothing says how many make a row. */
    const val LATELY = 4

    /** A shelf of fewer is no shelf: its apps join the rest. */
    const val LEAST = 3

    /** So few apps are one shelf without a name: all of them are in view anyway. */
    const val FEW = 8

    /** [row]: how many stand side by side; "Lately" is one full row, never a second begun. */
    fun of(apps: List<ShelfApp>, pinned: List<String>, hidden: Set<String>, row: Int = LATELY): List<AppShelf> {
        val left = apps.filter { it.pkg !in hidden }.distinctBy { it.pkg }.associateByTo(LinkedHashMap()) { it.pkg }
        val few = left.size <= FEW
        fun take(of: List<ShelfApp>) = of.onEach { left.remove(it.pkg) }
        val pins = take(pinned.distinct().mapNotNull { left[it] })
        if (few) {
            val rest = left.values.sortedWith(compareBy({ it.system }, { it.emulator }, { it.label.lowercase() }, { it.pkg }))
            return listOf(AppShelf(ShelfKind.All, pins + rest)).filter { it.apps.isNotEmpty() }
        }
        val lately = take(left.values.filter { it.opened > 0 }.sortedByDescending { it.opened }.take(row))
        val emulators = take(named(left.values.filter { it.emulator }))
        val system = take(named(left.values.filter { it.system }))
        val media = named(left.values.filter { it.use == AppUse.Media })
        val web = named(left.values.filter { it.use == AppUse.Web })
        if (media.size >= LEAST) take(media)
        if (web.size >= LEAST) take(web)
        return listOf(
            AppShelf(ShelfKind.Pinned, pins),
            AppShelf(ShelfKind.Lately, lately),
            AppShelf(ShelfKind.Media, media.takeIf { it.size >= LEAST }.orEmpty()),
            AppShelf(ShelfKind.Web, web.takeIf { it.size >= LEAST }.orEmpty()),
            AppShelf(ShelfKind.More, named(left.values)),
            AppShelf(ShelfKind.Emulators, emulators),
            AppShelf(ShelfKind.System, system),
        ).filter { it.apps.isNotEmpty() }
    }

    /** The apps whose name has [query] in it, those that begin with it first. Hidden ones stay hidden. */
    fun search(apps: List<ShelfApp>, query: String, hidden: Set<String>): List<ShelfApp> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return named(apps.filter { it.pkg !in hidden && it.label.lowercase().contains(q) }).sortedBy { !it.label.lowercase().startsWith(q) }
    }

    private fun named(of: Collection<ShelfApp>) = of.sortedWith(compareBy({ it.label.lowercase() }, { it.pkg }))
}
