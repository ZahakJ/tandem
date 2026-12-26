package io.github.zahakj.tandem.inside

import io.github.zahakj.tandem.RaDisc
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipFile

/** A picture out of a game file: pixels, or a .png or .jpg as it was. */
sealed class Pic {
    class Pixels(val raster: Raster) : Pic()
    class Packed(val data: ByteArray) : Pic()
}

/** What a game file holds: its [icon], a [wide] picture meant to fill a screen, and its name by language ("en", "ja"…). */
class InsideFound(val icon: Pic?, val wide: Pic?, val titles: Map<String, String> = emptyMap()) {
    val empty: Boolean get() = icon == null && wide == null && titles.isEmpty()

    /** The name to look a game up by: English when there is one, as the art sources go by. */
    val title: String? get() = titles["en"] ?: titles.values.firstOrNull()
}

/**
 * The pictures and names games carry in their own files, read without the internet, and only where they lie open: a
 * file that is encrypted is left alone (no keys are used, looked for or needed anywhere here). What each system holds:
 *
 * - DS and DSi: a 32 x 32 icon and a name in six to eight languages (also inside a .zip).
 * - 3DS: a 48 x 48 icon and names, from cartridge dumps and .cxi that aren't encrypted, nearly every .cia (which keeps
 *   a copy in the open at its end) and homebrew's .3dsx.
 * - PSP, and PlayStation games in a .pbp: ICON0, PIC1 (or PIC0) and the name in PARAM.SFO. PlayStation 3: the same,
 *   from a game's folder or an .iso.
 * - GameCube: the 96 x 32 banner, from .iso, .gcm, .ciso, .gcz and .rvz.
 * - Dreamcast: the disc's own picture, on the discs that have one.
 * - Wii U: a game kept as files has its icon and its start picture beside it.
 * - Switch homebrew (.nro), Java phone games (.jar) and PICO-8 cartridges.
 *
 * Pure: files in, pixels out. Every size a file gives is checked ([Bytes]), and a file that is broken or something
 * else is simply one with nothing in it. Formats as described in GBATEK, 3dbrew, YAGCD, Dolphin's WIA and RVZ notes,
 * SwitchBrew and the PlayStation developer wikis.
 */
object InsideGame {
    private const val PICTURE = Bytes.MOST.toLong()
    private val DS = setOf("nds", "dsi", "ids", "srl")

    /** The systems with something to read, by Tandem's ids. */
    val SYSTEMS = setOf("nds", "n3ds", "psp", "psx", "ps3", "gc", "dreamcast", "wiiu", "switch", "j2me", "pico8")

    /** The kinds of file worth opening for [system]. */
    fun reads(system: String, file: File): Boolean {
        val ext = file.extension.lowercase()
        return when (system) {
            "nds" -> ext in DS || ext == "zip"
            "n3ds" -> ext in setOf("3ds", "cci", "cxi", "app", "cia", "3dsx")
            "psp" -> ext in setOf("iso", "cso", "pbp")
            "psx" -> ext == "pbp"
            "ps3" -> ext == "ps3" || ext == "iso"
            "gc" -> ext in setOf("iso", "gcm", "ciso", "gcz", "rvz")
            "dreamcast" -> ext == "gdi" || ext == "cue"
            "wiiu" -> ext == "rpx"
            "switch" -> ext == "nro"
            "j2me" -> ext == "jar"
            "pico8" -> ext == "p8" || file.name.lowercase().endsWith(".p8.png")
            else -> false
        }
    }

    /** What [file], a game of [system], holds; null when that is nothing, or it can't be read. */
    fun read(system: String, file: File): InsideFound? = try {
        if (!reads(system, file)) null else when (system) {
            "nds" -> (if (file.extension.equals("zip", true)) ZipBytes.only(file, DS) else FileBytes(file))?.use(::ds)
            "n3ds" -> FileBytes(file).use(::n3ds)
            "psp", "psx" -> if (file.extension.equals("pbp", true)) FileBytes(file).use(::pbp) else disc(file, "PSP_GAME")
            "ps3" -> if (file.isDirectory) folder(file) else disc(file, "PS3_GAME")
            "gc" -> DiscBytes.open(file)?.use(::gameCube)
            "dreamcast" -> DreamcastTracks.open(file)?.use(::dreamcast)
            "wiiu" -> wiiU(file)
            "switch" -> FileBytes(file).use(::nro)
            "j2me" -> jar(file)
            "pico8" -> pico(file)
            else -> null
        }?.takeIf { !it.empty }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun Raster?.pic(): Pic? = this?.takeIf { !it.blank }?.let { Pic.Pixels(it) }

    /** [d] when it starts as a .png or .jpg does. */
    private fun packed(d: ByteArray?): Pic? =
        d?.takeIf { it.says(0, "\u0089PNG\r\n\u001a\n") || it.size > 4 && it.be16(0) == 0xFFD8 && it.u8(2) == 0xFF }?.let { Pic.Packed(it) }

    /** Text up to its first zero, on one line; null when nothing is left. */
    private fun words(s: String): String? = s.substringBefore('\u0000').replace(Regex("[\\s\\p{Cntrl}\u00ad]+"), " ").trim().take(200).ifEmpty { null }

    private fun utf16(d: ByteArray, at: Int, bytes: Int): String = String(d, at, bytes, Charsets.UTF_16LE).substringBefore('\u0000')

    // --- Nintendo DS ---------------------------------------------------------------------------------------------------

    private val DS_LANGUAGES = listOf("ja", "en", "fr", "de", "it", "es", "zh-Hans", "ko")

    private fun ds(f: Bytes): InsideFound? {
        val at = f.read(0x68, 4).le32(0)
        if (at < 0x200) return null
        val version = f.read(at, 2).le16(0)
        val names = when (version) { 1 -> 6; 2 -> 7; 3, 0x103 -> 8; else -> return null }
        val b = f.read(at, 0x240 + names * 0x100)
        val titles = LinkedHashMap<String, String>()
        for (i in 0 until names) {
            // The name on one or two lines, then the maker's on the last.
            val lines = utf16(b, 0x240 + i * 0x100, 0x100).split('\n').mapNotNull(::words)
            words((if (lines.size > 1) lines.dropLast(1) else lines).joinToString(" "))?.let { titles[DS_LANGUAGES[i]] = it }
        }
        return InsideFound(Pixels.ds(b.copyOfRange(0x20, 0x220), b.copyOfRange(0x220, 0x240)).pic(), null, titles)
    }

    // --- Nintendo 3DS --------------------------------------------------------------------------------------------------

    private val N3DS_LANGUAGES = listOf("ja", "en", "fr", "de", "it", "es", "zh-Hans", "ko", "nl", "pt", "ru", "zh-Hant")
    private const val UNIT = 0x200L

    private fun n3ds(f: Bytes): InsideFound? {
        val head = f.read(0, 0x200)
        return when {
            head.says(0x100, "NCSD") -> ncch(f, head.le32(0x120) * UNIT)
            head.says(0x100, "NCCH") -> ncch(f, 0)
            head.says(0, "3DSX") -> if (head.le16(4) < 0x2C || head.le32(0x24) < SMDH) null else smdh(f, head.le32(0x20))
            head.le32(0) == 0x2020L -> cia(f, head)
            else -> null
        }
    }

    private fun up64(n: Long) = (n + 63) / 64 * 64

    /** An installable package: its parts one after another, then a copy of the icon in the open. */
    private fun cia(f: Bytes, head: ByteArray): InsideFound? {
        val content = up64(0x2020) + up64(head.le32(8)) + up64(head.le32(12)) + up64(head.le32(16))
        val size = head.le64(0x18)
        if (size < 0 || size > f.size) return null
        val meta = content + up64(size)
        if (head.le32(0x14) >= 0x400 + SMDH) runCatching { smdh(f, meta + 0x400) }.getOrNull()?.let { return it }
        return if (f.read(content + 0x100, 4).says(0, "NCCH")) ncch(f, content) else null
    }

    /** A program: the list of its parts names the icon. One that is encrypted has nothing readable there, and is left. */
    private fun ncch(f: Bytes, at: Long): InsideFound? {
        val head = f.read(at, 0x200)
        if (!head.says(0x100, "NCCH")) return null
        val parts = at + head.le32(0x1A0) * UNIT
        val list = f.read(parts, 0x200)
        for (i in 0 until 10) if (list.says(i * 16, "icon\u0000") && list.le32(i * 16 + 12) >= SMDH) return smdh(f, parts + 0x200 + list.le32(i * 16 + 8))
        return null
    }

    private const val SMDH = 0x36C0

    private fun smdh(f: Bytes, at: Long): InsideFound? {
        val b = f.read(at, SMDH)
        if (!b.says(0, "SMDH")) return null
        val titles = LinkedHashMap<String, String>()
        N3DS_LANGUAGES.forEachIndexed { i, lang ->
            val o = 8 + i * 0x200
            // The long name says more ("Series: The Game") than the short one.
            (words(utf16(b, o + 0x80, 0x100).replace('\n', ' ')) ?: words(utf16(b, o, 0x80)))?.let { titles[lang] = it }
        }
        return InsideFound(Pixels.tiles565(b, 0x24C0, 48).pic(), null, titles)
    }

    // --- PlayStation ---------------------------------------------------------------------------------------------------

    private val SONY_LANGUAGES = listOf("ja", "en", "fr", "es", "de", "it", "nl", "pt", "ru", "ko", "zh-Hant", "zh-Hans", "fi", "sv", "da", "nb", "pl", "pt-BR", "en-GB", "tr")

    /** The names in a PARAM.SFO: TITLE, and TITLE_00 and on by language. */
    internal fun sfo(d: ByteArray): Map<String, String> {
        if (!d.says(0, "\u0000PSF")) return emptyMap()
        val keys = d.le32(8).toInt()
        val data = d.le32(12).toInt()
        val out = LinkedHashMap<String, String>()
        for (i in 0 until d.le32(16).coerceIn(0, 256).toInt()) {
            val o = 20 + i * 16
            val k = keys + d.le16(o)
            var end = k
            while (d[end].toInt() != 0) end++
            val key = String(d, k, end - k, Charsets.US_ASCII)
            if (!key.startsWith("TITLE") || key == "TITLE_ID") continue
            val at = data + d.le32(o + 12).toInt()
            val n = d.le32(o + 4).coerceIn(0, 512).toInt()
            val name = words(String(d, at, minOf(n, d.size - at), Charsets.UTF_8)) ?: continue
            if (key == "TITLE") out[""] = name else key.removePrefix("TITLE_").toIntOrNull()?.let(SONY_LANGUAGES::getOrNull)?.let { out[it] = name }
        }
        // The plain one says no language: it stands for English when that isn't there.
        out.remove("")?.let { if ("en" !in out) out["en"] = it }
        return out
    }

    private fun sony(sfo: ByteArray?, icon: ByteArray?, back: () -> ByteArray?, front: () -> ByteArray?): InsideFound =
        InsideFound(packed(icon), packed(back()) ?: packed(front()), sfo?.let { runCatching { sfo(it) }.getOrNull() }.orEmpty())

    private fun pbp(f: Bytes): InsideFound? {
        val h = f.read(0, 40)
        if (!h.says(0, "\u0000PBP")) return null
        fun part(i: Int): ByteArray? {
            val at = h.le32(8 + i * 4)
            val n = h.le32(12 + i * 4) - at
            return if (n <= 0 || n > PICTURE) null else runCatching { f.read(at, n) }.getOrNull()
        }
        return sony(part(0), part(1), { part(4) }, { part(3) })
    }

    private fun disc(file: File, dir: String): InsideFound? = RaDisc.open(file, firstData = false)?.use { t ->
        fun part(name: String): ByteArray? = runCatching { onDisc(t, "$dir\\$name") }.getOrNull()
        val sfo = part("PARAM.SFO") ?: return@use null
        sony(sfo, part("ICON0.PNG"), { part("PIC1.PNG") }, { part("PIC0.PNG") })
    }

    /** The file at [path] on a disc, whole; null when it isn't there or is no picture's size. */
    private fun onDisc(t: RaDisc.Track, path: String): ByteArray? {
        val (sector, size) = RaDisc.find(t, path) ?: return null
        if (size <= 0 || size > PICTURE) return null
        val out = ByteArray(size.toInt())
        val buf = ByteArray(2048)
        var n = 0
        while (n < out.size) {
            val want = minOf(2048, out.size - n)
            if (t.read(sector + n / 2048, buf, want) < want) return null
            buf.copyInto(out, n, 0, want)
            n += want
        }
        return out
    }

    private fun small(f: File): ByteArray? = if (f.isFile && f.length() in 1..PICTURE) f.readBytes() else null

    /** A PlayStation 3 game kept as a folder: a disc's (PS3_GAME) or an installed one's. */
    private fun folder(dir: File): InsideFound? {
        val at = File(dir, "PS3_GAME").takeIf { it.isDirectory } ?: dir
        return sony(small(File(at, "PARAM.SFO")), small(File(at, "ICON0.PNG")), { small(File(at, "PIC1.PNG")) }, { small(File(at, "PIC0.PNG")) })
    }

    // --- GameCube ------------------------------------------------------------------------------------------------------

    private val GC_LANGUAGES = listOf("en", "de", "fr", "es", "it", "nl")

    private fun gameCube(d: Bytes): InsideFound? {
        val head = d.read(0, 0x440)
        if (head.be32(0x1C) != 0xC2339F3DL) return null
        val list = d.read(head.be32(0x424), head.be32(0x428))
        val count = minOf(head.be32(0x428) / 12, list.be32(8)).toInt()
        val names = count * 12
        var i = 1
        while (i < count) {
            val o = i * 12
            if (list.u8(o) != 0) { i = maxOf(i + 1, list.be32(o + 8).coerceAtMost(count.toLong()).toInt()); continue }
            val name = names + (list.be32(o) and 0xFFFFFF).toInt()
            if (list.says(name, "opening.bnr\u0000")) return banner(d.read(list.be32(o + 4), minOf(list.be32(o + 8), 0x1FA0L)), japan = head.u8(3) == 'J'.code)
            i++
        }
        return null
    }

    private fun banner(b: ByteArray, japan: Boolean): InsideFound? {
        val many = b.says(0, "BNR2")
        if (!many && !b.says(0, "BNR1") || b.size < 0x1960) return null
        val text: Charset = if (japan) runCatching { Charset.forName("Shift_JIS") }.getOrDefault(Charsets.ISO_8859_1) else Charsets.ISO_8859_1
        val titles = LinkedHashMap<String, String>()
        for (i in 0 until if (many) GC_LANGUAGES.size else 1) {
            val o = 0x1820 + i * 0x140
            if (o + 0x140 > b.size) break
            // The full name, else the short one.
            (words(String(b, o + 0x40, 0x40, text)) ?: words(String(b, o, 0x20, text)))?.let { titles[if (many) GC_LANGUAGES[i] else if (japan) "ja" else "en"] = it }
        }
        return InsideFound(Pixels.tiles5a3(b, 0x20, 96, 32).pic(), null, titles)
    }

    // --- Dreamcast -----------------------------------------------------------------------------------------------------

    private fun dreamcast(t: RaDisc.Track): InsideFound? {
        val head = ByteArray(256)
        if (t.read(t.first, head, 256) < 256 || !head.says(0, "SEGA SEGAKATANA")) return null
        val title = words(String(head, 0x80, 0x80, Charsets.ISO_8859_1))
        val art = onDisc(t, "0GDTEX.PVR")?.let { runCatching { Pixels.pvr(it) }.getOrNull() }
        return InsideFound(art.pic(), null, title?.let { mapOf("en" to it) }.orEmpty())
    }

    // --- Wii U ---------------------------------------------------------------------------------------------------------

    private val WIIU_NAME = Regex("""<longname_([a-z]{2,3})\b[^>]*>([^<]{1,400})</""")
    private val WIIU_LANGUAGES = mapOf("zhs" to "zh-Hans", "zht" to "zh-Hant")

    private fun wiiU(rpx: File): InsideFound? {
        val meta = File(rpx.parentFile?.takeIf { it.name.equals("code", ignoreCase = true) }?.parentFile ?: return null, "meta")
        val titles = LinkedHashMap<String, String>()
        File(meta, "meta.xml").takeIf { it.isFile && it.length() < 512 * 1024 }?.readText()?.let { xml ->
            for (m in WIIU_NAME.findAll(xml)) {
                val name = m.groupValues[2].replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
                words(name.replace('\n', ' '))?.let { titles[WIIU_LANGUAGES[m.groupValues[1]] ?: m.groupValues[1]] = it }
            }
        }
        fun tga(name: String) = small(File(meta, name))?.let { runCatching { Pixels.tga(it) }.getOrNull() }.pic()
        return InsideFound(tga("iconTex.tga"), tga("bootTvTex.tga"), titles)
    }

    // --- Switch homebrew -----------------------------------------------------------------------------------------------

    private val SWITCH_LANGUAGES = listOf("en", "en-GB", "ja", "fr", "de", "es-419", "es", "it", "nl", "fr-CA", "pt", "ru", "ko", "zh-Hant", "zh-Hans", "pt-BR")

    /** Homebrew keeps its picture in the open after the program. Shop and cartridge games are encrypted: never opened. */
    private fun nro(f: Bytes): InsideFound? {
        val h = f.read(0, 0x20)
        if (!h.says(0x10, "NRO0")) return null
        val at = h.le32(0x18)
        val a = f.read(at, 0x38)
        if (!a.says(0, "ASET")) return null
        val icon = if (a.le64(0x10) in 1..PICTURE) packed(runCatching { f.read(at + a.le64(8), a.le64(0x10)) }.getOrNull()) else null
        val titles = LinkedHashMap<String, String>()
        if (a.le64(0x20) >= 0x3000) runCatching { f.read(at + a.le64(0x18), 0x3000) }.getOrNull()?.let { n ->
            SWITCH_LANGUAGES.forEachIndexed { i, lang -> words(String(n, i * 0x300, 0x200, Charsets.UTF_8))?.let { titles[lang] = it } }
        }
        return InsideFound(icon, null, titles)
    }

    // --- Java phones, PICO-8 -------------------------------------------------------------------------------------------

    private fun jar(file: File): InsideFound? = ZipFile(file).use { z ->
        fun entry(name: String, most: Long): ByteArray? {
            val e = z.getEntry(name.trim().removePrefix("/")) ?: return null
            if (e.isDirectory || e.size !in 1..most) return null
            val out = ByteArray(e.size.toInt())
            z.getInputStream(e).use { s -> var n = 0; while (n < out.size) { val r = s.read(out, n, out.size - n); if (r < 0) return null; n += r } }
            return out
        }
        // A long line goes on in the next one, after a space.
        val said = entry("META-INF/MANIFEST.MF", 64 * 1024)?.toString(Charsets.UTF_8)?.replace("\r\n", "\n")?.replace("\n ", "")?.lines().orEmpty()
            .mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it).trim().lowercase() to l.substring(it + 1).trim() } }.toMap()
        val first = said["midlet-1"]?.split(',')?.map { it.trim() }.orEmpty()
        val icon = listOfNotNull(said["midlet-icon"], first.getOrNull(1)).filter { it.isNotEmpty() }.firstNotNullOfOrNull { entry(it, 1024 * 1024) }
        val title = (said["midlet-name"] ?: first.getOrNull(0))?.let(::words)
        InsideFound(packed(icon), null, title?.let { mapOf("en" to it) }.orEmpty())
    }

    private fun pico(file: File): InsideFound? {
        val d = small(file) ?: return null
        // The .png is a picture of the cartridge itself.
        return InsideFound(if (file.extension.equals("png", true)) packed(d) else Pixels.pico(d.toString(Charsets.UTF_8)).pic(), null)
    }
}
