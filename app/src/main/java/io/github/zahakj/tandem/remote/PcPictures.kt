package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.data.MediaKind
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import javax.xml.parsers.SAXParserFactory

/**
 * The pictures kept with the games in a shared folder, where people and other frontends put them: beside the game
 * ("Some Game.png", or "cover.jpg" in a game's own folder), in ES-DE's downloaded_media/<system>/, in a media, images
 * or covers folder of the system, or named by its gamelist.xml. Only files of the list are ever named, so nothing here
 * can point outside the shared folder. Pure, but for [read], which fetches a gamelist.xml.
 */
class PcPictures(private val index: RemoteIndex, private val read: (RemoteFile) -> ByteArray?) {
    private val dirs: Map<String, String> = index.folders().associateBy { it.lowercase() }
    /** A folder's pictures by their name in lowercase, without the ending. */
    private val byDir = HashMap<String, Map<String, RemoteFile>>()
    private val lists = HashMap<String, Map<String, Said>>()
    private class Said(val box: String?, val wide: String?)

    /** The picture of [kind] (Box or Hero) for the game at [g], or null. */
    @Synchronized fun of(g: RemoteGame, kind: MediaKind): RemoteFile? {
        val name = g.path.substringAfterLast('/')
        val stem = (if (g.folder) name else name.substringBeforeLast('.')).lowercase()
        val dir = g.path.substringBeforeLast('/', "")
        val system = if (g.path.endsWith("/" + g.home)) g.path.removeSuffix("/" + g.home) else dir
        val under = g.home.substringBeforeLast('/', "")
        val base = system.substringBeforeLast('/', "")
        val id = system.substringAfterLast('/')
        val box = kind == MediaKind.Box
        val folders = if (box) BOX else WIDE
        val names = listOf(stem) + (if (box) BOX_ENDS else WIDE_ENDS).map { stem + it }
        for (media in listOf(at(base, "downloaded_media/$id"), at(base, "ES-DE/downloaded_media/$id"), at(system, "downloaded_media"), at(system, "media"), at(base, "media/$id"), system)) {
            for (f in folders) for (d in listOf(at(at(media, f), under), at(media, f)).distinct()) find(d, names)?.let { return it }
        }
        if (box) {
            find(dir, names)?.let { return it }
            // A folder of the game's own may hold a picture named for what it is.
            val own = if (g.folder) g.path else dir.takeIf { it != system && it.substringAfterLast('/').lowercase() == stem }
            if (own != null) find(own, listOf(stem) + PLAIN)?.let { return it }
        }
        return listed(system, base, id, g, box)
    }

    private fun at(dir: String, sub: String) = if (sub.isEmpty()) dir else if (dir.isEmpty()) sub else "$dir/$sub"

    private fun find(dir: String, names: List<String>): RemoteFile? {
        val real = dirs[dir.lowercase()] ?: return null
        val here = byDir.getOrPut(real) {
            val m = HashMap<String, RemoteFile>()
            for (n in index.inFolder(real)) if (n.substringAfterLast('.', "").lowercase() in PICTURES) index.file(at(real, n))?.let { m.putIfAbsent(n.substringBeforeLast('.').lowercase(), it) }
            m
        }
        return names.firstNotNullOfOrNull { here[it] }?.takeIf(::usable)
    }

    private fun usable(f: RemoteFile) = f.size in 1..MOST

    /** What the system's gamelist.xml names for the game. */
    private fun listed(system: String, base: String, id: String, g: RemoteGame, box: Boolean): RemoteFile? {
        for (dir in listOf(system, at(base, "gamelists/$id"), at(base, "ES-DE/gamelists/$id"))) {
            val file = index.file(at(dirs[dir.lowercase()] ?: continue, "gamelist.xml"))?.takeIf { it.size in 1..LIST } ?: continue
            val said = lists.getOrPut(file.path) { runCatching { read(file)?.let(::parse) }.getOrNull().orEmpty() }[g.home.lowercase()] ?: continue
            val to = (if (box) said.box else said.wide) ?: continue
            // Its paths stand for the system's folder, wherever the list itself is.
            SafePath.beside(at(system, "gamelist.xml"), to)?.let(index::file)?.takeIf { usable(it) && it.name.substringAfterLast('.', "").lowercase() in PICTURES }?.let { return it }
        }
        return null
    }

    companion object {
        /** The biggest picture worth fetching. */
        const val MOST = 12L * 1024 * 1024
        private const val LIST = 8L * 1024 * 1024
        private const val GAMES = 50_000
        private val PICTURES = setOf("png", "jpg", "jpeg", "webp")
        private val BOX = listOf("covers", "box2dfront", "boxfront", "boxart", "Named_Boxarts", "icon", "box", "3dboxes", "images")
        private val WIDE = listOf("fanart", "hero", "titlescreens", "screenshots", "Named_Titles", "Named_Snaps")
        private val BOX_ENDS = listOf("-box", "-boxart", "-cover", "-thumb", "-image")
        private val WIDE_ENDS = listOf("-fanart")
        private val PLAIN = listOf("cover", "folder", "front", "box", "boxart", "poster", "icon")

        /** A gamelist.xml's pictures, by the game's path in the system's folder in lowercase. */
        private fun parse(xml: ByteArray): Map<String, Said> {
            // No document type means no entities to expand.
            if (String(xml, Charsets.ISO_8859_1).contains("<!DOCTYPE", true)) return emptyMap()
            val out = HashMap<String, Said>()
            SAXParserFactory.newInstance().newSAXParser().parse(ByteArrayInputStream(xml), object : DefaultHandler() {
                private val text = StringBuilder()
                private val said = HashMap<String, String>()
                private var depth = 0
                override fun startElement(uri: String?, local: String?, q: String?, a: Attributes?) {
                    if (++depth > 40) throw org.xml.sax.SAXException("too deep")
                    text.setLength(0)
                    if (name(local, q) == "game") said.clear()
                }
                override fun characters(c: CharArray, s: Int, n: Int) { if (text.length + n < 2_000) text.append(c, s, n) }
                override fun endElement(uri: String?, local: String?, q: String?) {
                    depth--
                    val n = name(local, q)
                    if (n != "game") { said.putIfAbsent(n, text.toString().trim()); text.setLength(0); return }
                    fun of(vararg k: String) = k.firstNotNullOfOrNull { said[it]?.ifEmpty { null } }
                    val path = of("path")?.replace('\\', '/')?.removePrefix("./")?.lowercase()
                    if (path != null && out.size < GAMES) out[path] = Said(of("boxart", "box2dfront", "thumbnail", "image"), of("fanart", "image"))
                }
                private fun name(local: String?, q: String?) = (local?.ifEmpty { null } ?: q.orEmpty()).lowercase()
            })
            return out
        }
    }
}
