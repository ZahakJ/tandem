package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import java.io.File

/**
 * Pictures of a game that are on the device already, under another system or another spelling of its name: the same
 * game on another console, or art that came along with another app's folder. Only looked at when the art chooser is
 * open; nothing is asked of anyone.
 */
object NearArt {
    class Picture(val file: File, /** The art folder's system. */ val system: String)

    private const val MOST = 12
    private val PICTURES = setOf("png", "jpg", "jpeg", "webp")

    /** A name as it is compared: without "(USA)" and the like, signs and spaces. Empty when nothing is left to go by. */
    fun plain(name: String): String = GameFinder.cleanTitle(name).lowercase().filter(Char::isLetterOrDigit)

    private fun dirs(kind: MediaKind): List<String> = when (kind) {
        MediaKind.Box -> ArtIndex.Kind.Box.dirs
        MediaKind.Hero -> ArtIndex.Kind.Hero.dirs
        MediaKind.Logo -> ArtIndex.Kind.Logo.dirs
        else -> listOf(kind.dir)
    }

    /**
     * The pictures of [kind] in the art folders [media] whose name is one of [names], without [own] (what the game shows
     * already) and those of a game in [hidden] (by their files' plain names). Reads folders: never on the main thread.
     */
    fun among(media: List<File>, names: Collection<String>, kind: MediaKind, own: Set<String> = emptySet(), hidden: Set<String> = emptySet()): List<Picture> {
        val wanted = names.map(::plain).filterTo(HashSet()) { it.isNotEmpty() && it !in hidden }
        if (wanted.isEmpty()) return emptyList()
        return media.asSequence().flatMap { m -> m.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }.asSequence() }
            .flatMap { system ->
                dirs(kind).asSequence().map { File(system, it) }.flatMap { dir ->
                    dir.list().orEmpty().asSequence()
                        .filter { n -> n.substringAfterLast('.', "").lowercase() in PICTURES && plain(ArtNames.key(n)) in wanted }
                        .sorted().map { Picture(File(dir, it), system.name) }
                }
            }
            .filter { it.file.path !in own }.distinctBy { it.file.path }.take(MOST).toList()
    }

    /** [among] for [game], by its own names and the [typed] one. */
    fun of(game: Game, kind: MediaKind, typed: String? = null): List<Picture> {
        val own = Libraries.of(game)?.art?.every(game).orEmpty().mapTo(HashSet()) { it.path }
        // A hidden game's pictures stay out of other games' pages.
        val hidden = Libraries.games.filter { it.key != game.key && (it.meta.hidden || Privacy.isHidden(it)) }.flatMapTo(HashSet()) { listOf(plain(it.stem), plain(it.title)) }
        return among(ArtHome.media(), game.searchTitles() + game.title + game.stem + listOfNotNull(typed), kind, own, hidden)
    }
}
