package io.github.zahakj.tandem.data

import androidx.annotation.StringRes
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.inside.GamePictures
import java.io.File

/*
 * The art picker's side that isn't drawing (ui/ScreenArtPage.kt): every picture Tandem has for a game, what kind
 * each is, its size and where it came from, and the pins that put one behind the game on the top or the bottom
 * screen in place of ArtPick's own choice. The rules (kinds, order, where from) are plain Kotlin, tested in
 * ScreenArtTest.
 */

/** What a picture is, from the folder it is in (and its shape, for a hero that is really a banner). */
enum class ArtKind(@StringRes val label: Int) {
    Hero(R.string.library_art_kind_hero),
    /** A hero wider than 2.4 : 1 (SteamGridDB's 1920 x 620 and 3840 x 1240). */
    Banner(R.string.library_art_kind_banner),
    Fanart(R.string.library_art_kind_fanart),
    Title(R.string.library_art_kind_title),
    Shot(R.string.library_art_kind_shot),
    Box(R.string.library_art_kind_box),
    Front(R.string.library_art_kind_front),
    Spine(R.string.library_art_kind_spine),
    Logo(R.string.library_art_kind_logo),
    /** The icon in the game's own file, on its tile. */
    Icon(R.string.library_art_kind_icon),
    Yours(R.string.library_art_kind_yours),
    Other(R.string.library_art_kind_other);

    /** How ArtPick weighs this kind when choosing (Backdrop.Kind), for showing which one Auto would take. */
    val backdrop: Backdrop.Kind
        get() = when (this) {
            Hero, Banner, Fanart, Yours -> Backdrop.Kind.Key
            Title -> Backdrop.Kind.Title
            Shot, Other -> Backdrop.Kind.Play
            Box, Front, Spine, Logo, Icon -> Backdrop.Kind.Box
        }
}

/** Where a picture came from: a source Tandem fetched it from, the user's own file, an older download, or an art folder. */
sealed class ArtOrigin {
    /** A source by name ("SteamGridDB", "ScreenScraper", a [ScrapeSource]'s id, "Steam"). */
    data class Source(val name: String) : ArtOrigin()
    data object Yours : ArtOrigin()
    /** Downloaded by a Tandem from before it noted the source. */
    data object Download : ArtOrigin()
    /** Put in ROMs/downloaded_media by the user or another front end (Skraper), or in ES-DE's own folder. */
    data object Folder : ArtOrigin()
    /** Out of the game's own file (inside/GamePictures.kt). */
    data object Game : ArtOrigin()
}

/** One picture the game has: the file, its kind, its size in px (0 when unreadable) and where it came from. */
data class ArtOption(val file: File, val kind: ArtKind, val width: Int, val height: Int, val origin: ArtOrigin) {
    val readable: Boolean get() = width > 0 && height > 0
}

/** The two screens a picture can be pinned to. */
enum class ArtScreen { Top, Bottom }

object ScreenArt {
    /** Pictures the user added through the picker live here, under ROMs. */
    const val DIR = "tandem/art/games"

    /** Where [game]'s added pictures go. */
    fun userDir(game: Game): File =
        File(Library.romsDir, "$DIR/${game.platform.artIds.firstOrNull() ?: game.platform.id}")

    /** The pictures the user added for [game] (newest first). Reads the disk. */
    fun userFiles(game: Game): List<File> {
        val prefix = game.stem.lowercase() + "__"
        return userDir(game).listFiles { f -> f.isFile && !f.name.startsWith(".") && f.name.lowercase().startsWith(prefix) }
            .orEmpty().sortedByDescending { it.lastModified() }
    }

    /**
     * The art folder a picture among the added ones came from ("hero"), when Tandem put it there itself: a copy kept for
     * a screen as the game got another, or one taken from the sources for a screen ("<file name>__<time>-hero.jpg").
     * Null for the player's own.
     */
    fun keptFrom(f: File): String? = if ("/$DIR/" !in f.path) null else KEPT.find(f.nameWithoutExtension)?.groupValues?.get(1)

    private val KEPT = Regex("""__\d+-([a-z0-9_]+)$""")

    /** The kind of a picture in a folder named [dir] (an art folder's, or Tandem's own), [aspect] its width over height. */
    fun kindOf(dir: String, aspect: Float?, yours: Boolean = false): ArtKind {
        if (yours) return ArtKind.Yours
        return when (dir.lowercase()) {
            "hero" -> if (aspect != null && aspect > 2.4f) ArtKind.Banner else ArtKind.Hero
            "fanart" -> ArtKind.Fanart
            "screenshot_title", "titlescreens" -> ArtKind.Title
            "screenshot_gameplay", "screenshots", "snap", "snaps" -> ArtKind.Shot
            "icon", "covers", "boxart", "3dboxes", "backcovers" -> ArtKind.Box
            "box2dfront" -> ArtKind.Front
            "box2dside" -> ArtKind.Spine
            "logo", "marquees", "wheel" -> ArtKind.Logo
            else -> ArtKind.Other
        }
    }

    /**
     * Where a picture came from: the source Tandem noted when it saved it ([noted]: a source's name, or
     * [Media.FROM_DEVICE]); else the user's own when it is in Tandem's folder ([yours]); else an older download
     * ([downloaded]); else an art folder.
     */
    fun originOf(noted: String?, yours: Boolean, downloaded: Boolean): ArtOrigin = when {
        noted == Media.FROM_DEVICE || yours -> ArtOrigin.Yours
        !noted.isNullOrBlank() -> ArtOrigin.Source(noted)
        downloaded -> ArtOrigin.Download
        else -> ArtOrigin.Folder
    }

    /** A source's name as people know it: a [ScrapeSource] by its own label, any other as noted. */
    fun sourceName(name: String): String =
        ScrapeSource.named(name)?.label ?: name

    /**
     * The order the picker lists pictures in: the ones that can fill a screen first (hero and fan art, banners, title
     * screens, screenshots, your own), then boxes, scans and logos; inside a kind the biggest first, so the sharpest
     * of several versions leads.
     */
    fun sorted(options: List<ArtOption>): List<ArtOption> {
        val order = listOf(ArtKind.Yours, ArtKind.Hero, ArtKind.Fanart, ArtKind.Banner, ArtKind.Title, ArtKind.Shot, ArtKind.Other,
            ArtKind.Box, ArtKind.Front, ArtKind.Icon, ArtKind.Logo, ArtKind.Spine)
        return options.sortedWith(compareBy<ArtOption> { order.indexOf(it.kind) }.thenByDescending { it.width.toLong() * it.height })
    }

    /** "1920×620", or null when the size isn't known. */
    fun sizeLabel(o: ArtOption): String? = if (o.readable) "${o.width}×${o.height}" else null

    /**
     * Every picture Tandem has for [game], with its kind, size and origin, in [sorted] order. Reads the disk (file
     * headers and the download list): call it off the main thread.
     */
    fun options(game: Game): List<ArtOption> {
        val lib = Libraries.of(game)
        val files = LinkedHashSet<File>()
        files += userFiles(game)
        GamePictures.lookNow(game)
        lib?.everyPicture(game)?.let(files::addAll)
        val downloaded = Media.downloaded().map { it.path }.toHashSet()
        val mine = userDir(game).path
        val m = game.meta
        val out = files.filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() in PICTURES }.map { f ->
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching { android.graphics.BitmapFactory.decodeFile(f.path, o) }
            val w = o.outWidth.coerceAtLeast(0)
            val h = o.outHeight.coerceAtLeast(0)
            val kept = keptFrom(f)
            val yours = kept == null && f.parentFile?.path == mine
            // A picture the details point at with no folder of its own (a pick from an older Tandem) is named by the field.
            val dir = kept ?: EsDe.artFolder(f)
            val kind = kindOf(dir, if (h > 0) w.toFloat() / h else null, yours).let { k ->
                if (k != ArtKind.Other) k else when (f.path) {
                    m.hero -> ArtKind.Hero; m.titleScreen -> ArtKind.Title; m.screenshot -> ArtKind.Shot; m.box -> ArtKind.Box; m.logo -> ArtKind.Logo
                    else -> k
                }
            }
            GamePictures.isWide(f)?.let { wide -> return@map ArtOption(f, if (wide) ArtKind.Hero else ArtKind.Icon, w, h, ArtOrigin.Game) }
            ArtOption(f, kind, w, h, originOf(Media.sourceOf(f.path), yours, f.path in downloaded))
        }
        return sorted(out)
    }

    private val PICTURES = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

    /** The path pinned for [screen], or null (Auto). */
    fun pinOf(m: GameMeta, screen: ArtScreen): String? = if (screen == ArtScreen.Top) m.topArt else m.bottomArt

    /** Pins [path] behind [game] on [screens] (null [path]: back to Auto there). */
    fun pin(game: Game, screens: Set<ArtScreen>, path: String?) {
        // One kept for the screen alone goes a while after it is let go of, not at once: Undo may want it back (Media.sweep).
        val now = Store.get(game.key)
        for (s in screens) pinOf(now, s)?.takeIf { it != path }?.let(::File)?.takeIf { keptFrom(it) != null }?.setLastModified(System.currentTimeMillis())
        Store.update(game.key) { m ->
            m.copy(
                topArt = if (ArtScreen.Top in screens) path else m.topArt,
                bottomArt = if (ArtScreen.Bottom in screens) path else m.bottomArt,
            )
        }
    }

    /** The frames chosen for [m]'s pictures on [screen] (ArtFrame.kt), by path. */
    fun framesOf(m: GameMeta, screen: ArtScreen): Map<String, ArtFrame> = (if (screen == ArtScreen.Top) m.topFrames else m.bottomFrames).orEmpty()

    /** [m] with [path] shown through [frame] on [screen]; null: Tandem's own crop. */
    fun framed(m: GameMeta, screen: ArtScreen, path: String, frame: ArtFrame?): GameMeta {
        val now = framesOf(m, screen)
        val next = (if (frame == null) now - path else now + (path to frame)).ifEmpty { null }
        return if (screen == ArtScreen.Top) m.copy(topFrames = next) else m.copy(bottomFrames = next)
    }

    /** [m] with every frame of the picture at [from] at [to] as well: the picture was copied there. */
    fun reframed(m: GameMeta, from: String, to: String): GameMeta {
        var out = m
        for (s in ArtScreen.entries) framesOf(m, s)[from]?.let { out = framed(out, s, to, it) }
        return out
    }
}
