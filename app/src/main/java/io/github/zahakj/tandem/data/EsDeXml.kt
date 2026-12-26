package io.github.zahakj.tandem.data

import java.io.File
import java.nio.charset.Charset

/**
 * ES-DE's own lists of systems and of where emulators are (custom_systems/es_systems.xml and es_find_rules.xml),
 * read for their elements and nothing else. The files are other people's and may be half written, so this is a small
 * reader of its own rather than a full XML parser: it opens no other file, defines no entities (a file that declares
 * any is refused), never expands anything but the five named and the numbered characters, and keeps only elements
 * that are closed. Strictly for reading.
 */
object EsDeXml {
    /** Far more than the whole of ES-DE's own list; a file past that isn't one. */
    const val MAX_BYTES = 4L shl 20
    private const val MAX_DEPTH = 24
    private const val MAX_NODES = 200_000

    class Node(val name: String, val attrs: Map<String, String>) {
        val children = ArrayList<Node>()
        val text = StringBuilder()
        /** Something inside it wasn't closed: what it says can't be trusted. */
        var broken = false

        fun all(name: String): List<Node> = children.filter { it.name.equals(name, ignoreCase = true) }
        fun first(name: String): String? = all(name).firstOrNull()?.text?.toString()?.trim()
    }

    /** The closed elements directly inside the root, and whether the file was [whole] (closed to its end). */
    class Doc(val nodes: List<Node>, val whole: Boolean)

    /** A command as the file gives it. */
    data class Command(val label: String, val text: String)

    /** A system as the file gives it. [extensions] without their dot, lowercase; an empty one is a file with none. */
    data class SystemDef(val name: String, val fullName: String, val path: String, val extensions: List<String>, val commands: List<Command>)

    /** What one file said. [ok] is false for one that couldn't be read to its end. */
    class Contents(val rules: Map<String, List<String>>, val systems: List<SystemDef>, val ok: Boolean)

    private val NOTHING = Contents(emptyMap(), emptyList(), false)

    /** What the lists say in the bytes of one; null for one that isn't such a file at all. */
    fun contents(bytes: ByteArray): Contents {
        if (bytes.size > MAX_BYTES) return NOTHING
        val doc = parse(decode(bytes)) ?: return NOTHING
        val rules = LinkedHashMap<String, MutableList<String>>()
        val systems = ArrayList<SystemDef>()
        for (n in doc.nodes) when {
            n.broken -> Unit
            n.name.equals("emulator", ignoreCase = true) -> {
                val name = n.attrs["name"]?.trim().orEmpty()
                val entries = n.all("rule").filter { it.attrs["type"]?.trim().equals("androidpackage", ignoreCase = true) }
                    .flatMap { it.all("entry") }.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
                if (name.isNotEmpty() && entries.isNotEmpty()) rules.getOrPut(name) { ArrayList() }.let { l -> entries.forEach { if (it !in l) l += it } }
            }
            n.name.equals("system", ignoreCase = true) -> {
                val name = n.first("name").orEmpty()
                if (name.isNotEmpty()) systems += SystemDef(
                    name, n.first("fullname").orEmpty().ifEmpty { name }, n.first("path").orEmpty(),
                    extensions(n.first("extension").orEmpty()),
                    n.all("command").map { Command(it.attrs["label"]?.trim().orEmpty(), it.text.toString().trim()) }.filter { it.text.isNotEmpty() },
                )
            }
        }
        return Contents(rules, systems, doc.whole)
    }

    private fun extensions(text: String): List<String> =
        text.split(' ', '\t', '\r', '\n', ',').filter { it.startsWith(".") && '/' !in it }.map { it.drop(1).lowercase() }.distinct()

    /** The bytes as text: by their byte order mark, else what the first line says, else UTF-8. */
    fun decode(b: ByteArray): String {
        fun at(i: Int) = b.getOrNull(i)?.toInt()?.and(0xFF) ?: -1
        val marked = when {
            at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> 3 to Charsets.UTF_8
            at(0) == 0xFF && at(1) == 0xFE -> 2 to Charsets.UTF_16LE
            at(0) == 0xFE && at(1) == 0xFF -> 2 to Charsets.UTF_16BE
            at(0) == '<'.code && at(1) == 0 -> 0 to Charsets.UTF_16LE
            at(0) == 0 && at(1) == '<'.code -> 0 to Charsets.UTF_16BE
            else -> null
        }
        if (marked != null) return String(b, marked.first, b.size - marked.first, marked.second)
        val head = String(b, 0, minOf(b.size, 200), Charsets.ISO_8859_1)
        val named = ENCODING.find(head)?.groupValues?.get(1)?.let { n -> runCatching { Charset.forName(n) }.getOrNull() }
        // One that says UTF-16 but starts like this is not: it is plain text whose first line is out of date.
        return String(b, named?.takeIf { !it.name().startsWith("UTF-16") && !it.name().startsWith("UTF-32") } ?: Charsets.UTF_8)
    }

    private val ENCODING = Regex("""^\s*<\?xml\b[^>]*?\bencoding\s*=\s*["']([A-Za-z0-9._-]+)["']""")
    private val ATTR = Regex("""([^\s=/"'<>]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val ENTITY = Regex("""&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos);""")

    /** [text]'s elements; null when it has no element, or declares things of its own. */
    fun parse(text: String): Doc? {
        val top = ArrayList<Node>()
        val stack = ArrayList<Node>()
        var whole = true
        var root: String? = null
        var closed = false
        var nodes = 0
        var i = 0
        fun close(n: Node) {
            // The root is only walked through: what counts is directly inside it.
            if (stack.isEmpty()) closed = true else if (stack.size == 1) top += n else stack.last().children += n
        }
        while (i < text.length) {
            val lt = text.indexOf('<', i)
            val end = if (lt < 0) text.length else lt
            if (end > i) stack.lastOrNull()?.text?.append(unescape(text.substring(i, end)))
            if (lt < 0) break
            when {
                text.startsWith("<!--", lt) -> {
                    val e = text.indexOf("-->", lt + 4)
                    if (e < 0) { whole = false; break }
                    i = e + 3
                }
                text.startsWith("<![CDATA[", lt) -> {
                    val e = text.indexOf("]]>", lt + 9)
                    if (e < 0) { whole = false; break }
                    stack.lastOrNull()?.text?.append(text, lt + 9, e)
                    i = e + 3
                }
                text.startsWith("<?", lt) -> {
                    val e = text.indexOf("?>", lt + 2)
                    if (e < 0) { whole = false; break }
                    i = e + 2
                }
                text.startsWith("<!", lt) -> {
                    val e = text.indexOf('>', lt)
                    // "<!DOCTYPE systemList>" says nothing; one with a body or another file to read is not for us.
                    if (e < 0 || PLAIN_DOCTYPE.matchEntire(text.substring(lt, e + 1)) == null) return null
                    i = e + 1
                }
                text.startsWith("</", lt) -> {
                    val e = text.indexOf('>', lt)
                    if (e < 0) { whole = false; break }
                    val name = text.substring(lt + 2, e).trim()
                    val at = stack.indexOfLast { it.name == name }
                    if (at < 0) { whole = false; stack.forEach { it.broken = true } } else {
                        while (stack.size > at) {
                            val n = stack.removeAt(stack.size - 1)
                            // Closed by its parent's end, not its own: its parent is not to be trusted either.
                            if (stack.size > at) { whole = false; n.broken = true; stack.last().broken = true }
                            close(n)
                        }
                    }
                    i = e + 1
                }
                lt + 1 < text.length && (text[lt + 1].isLetter() || text[lt + 1] == '_') -> {
                    val e = tagEnd(text, lt + 1)
                    if (e < 0) { whole = false; break }
                    val own = text[e - 1] == '/'
                    val body = text.substring(lt + 1, if (own) e - 1 else e)
                    val name = body.takeWhile { !it.isWhitespace() }
                    if (++nodes > MAX_NODES || stack.size >= MAX_DEPTH) return Doc(top, false)
                    val n = Node(name, ATTR.findAll(body.drop(name.length)).associate { m -> m.groupValues[1] to unescape(m.groups[2]?.value ?: m.groupValues[3]) })
                    if (stack.isEmpty()) {
                        // The files have one root; a <loadExclusive/> or the like may stand beside it.
                        if (!own) root = name
                    }
                    if (own) { if (stack.isNotEmpty()) close(n) } else stack += n
                    i = e + 1
                }
                else -> {
                    // A bare "<" in the text: not quite XML.
                    whole = false
                    stack.lastOrNull()?.text?.append('<')
                    i = lt + 1
                }
            }
        }
        if (root == null) return null
        return Doc(top, whole && closed && stack.isEmpty())
    }

    private val PLAIN_DOCTYPE = Regex("""<!DOCTYPE\s+[\w.-]+\s*>""", RegexOption.IGNORE_CASE)

    /** The ">" that ends the tag from [from], past any in its quoted values; -1 when it never ends. */
    private fun tagEnd(text: String, from: Int): Int {
        var quote = '\u0000'
        for (i in from until text.length) {
            val c = text[i]
            when {
                quote != '\u0000' -> if (c == quote) quote = '\u0000'
                c == '"' || c == '\'' -> quote = c
                c == '>' -> return i
                c == '<' -> return -1
            }
        }
        return -1
    }

    internal fun unescape(s: String): String = if ('&' !in s) s else ENTITY.replace(s) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"
            else -> {
                val code = if (e[1] == 'x') e.drop(2).toInt(16) else e.drop(1).toInt()
                if (code != 0 && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
            }
        }
    }

    private class Kept(val size: Long, val time: Long, val now: Contents, /** The last that was read to its end. */ val good: Contents?)
    private val kept = HashMap<String, Kept>()

    /** Forgets what was read, so the next look reads the files again. */
    fun forget() = synchronized(kept) { kept.clear() }

    /**
     * What [file] says, read again only when its size or time changed; null when it isn't there. One caught while it
     * is being written, or cut off, leaves what it said before in place (with [Contents.ok] false), and failing that
     * the systems that are whole.
     */
    fun read(file: File): Contents? = synchronized(kept) {
        val was = kept[file.path]
        repeat(2) {
            val size = file.length()
            val time = file.lastModified()
            if (!file.isFile) { kept.remove(file.path); return null }
            if (was != null && was.size == size && was.time == time) return shown(was)
            val now = if (size > MAX_BYTES) NOTHING else runCatching { bytes(file)?.let(::contents) }.getOrNull() ?: NOTHING
            if (file.length() == size && file.lastModified() == time) {
                return shown(Kept(size, time, now, if (now.ok) now else was?.good).also { kept[file.path] = it })
            }
        }
        // Still being written: what it said before, and another look at the next scan.
        val good = was?.good
        if (good != null) Contents(good.rules, good.systems, false) else NOTHING
    }

    private fun shown(k: Kept): Contents = if (k.now.ok) k.now else k.good?.let { Contents(it.rules, it.systems, false) } ?: k.now

    /** At most [MAX_BYTES], however much the file has grown since it was measured. */
    private fun bytes(file: File): ByteArray? = file.inputStream().use { s ->
        val out = java.io.ByteArrayOutputStream(file.length().toInt().coerceIn(0, MAX_BYTES.toInt()))
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_BYTES) return null
        }
        out.toByteArray()
    }
}
