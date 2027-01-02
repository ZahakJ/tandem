package io.github.zahakj.tandem.data

import java.text.Normalizer

/*
 * The Handbook's pages as a model (Handbook.kt loads them, HandbookScreen.kt draws them): the user guide's Markdown,
 * read the way scripts/build-docs.mjs reads it for the website, so the same source gives the same page in both. It
 * covers what the guide uses: headings (with GitHub's ids, so `page.md#anchor` lands in both places), paragraphs,
 * lists and task lists, quotes, GitHub's callouts (> [!NOTE], or a quote opening with **Tip:**), tables, fenced code,
 * <details> folds, a paragraph of screenshots, and inline bold, italic, strike, `code`, links, <kbd>A</kbd> and
 * :btn[A] keys. Pure Kotlin, so HandbookDocTest checks it on the JVM.
 */

/** Where a link in a page goes: another page of the handbook (and a heading or setting in it), or the web. */
sealed interface HbLink {
    /** [anchor] is a heading id, or "row:<setting>" for a row of a settings table; null for the page's top. */
    data class Page(val slug: String, val anchor: String? = null) : HbLink
    data class Web(val url: String) : HbLink
}

/** Inline styles, as bits. */
object HbStyle {
    const val BOLD = 1
    const val ITALIC = 2
    const val CODE = 4
    const val STRIKE = 8
}

/** A run of a line. [link] is an index into [HbPage.links], or -1. */
sealed interface Inl {
    data class Text(val text: String, val style: Int = 0, val link: Int = -1) : Inl
    /** A key or controller button (<kbd>A</kbd>, :btn[L1], <kbd>◀</kbd>), drawn as the button. */
    data class Key(val name: String, val link: Int = -1) : Inl
    data object Break : Inl
    /** A picture inside a line; paragraphs move these into a [HbBlock.Shots] of their own. */
    data class Pic(val image: HbImage) : Inl
}

/** A screenshot: [asset] is its path in the APK's assets (null when it isn't one of the guide's own pictures). */
data class HbImage(val id: Int, val asset: String?, val alt: String, val caption: String?)

sealed interface HbBlock {
    data class Heading(val level: Int, val id: String, val text: List<Inl>) : HbBlock
    data class Para(val text: List<Inl>) : HbBlock
    data class Items(val ordered: Boolean, val start: Int, val items: List<Item>) : HbBlock
    data class Quote(val blocks: List<HbBlock>) : HbBlock
    /** NOTE, TIP, IMPORTANT, WARNING or CAUTION, lower case. */
    data class Callout(val kind: String, val blocks: List<HbBlock>) : HbBlock
    data class Code(val text: String, val lang: String) : HbBlock
    /**
     * [align] per column: -1 start, 0 none, 1 centre, 2 end. [ids]: each row's ids from its `<!-- row: … -->` note
     * (empty without one): the Settings rows it is about, where its words don't name them (HbPage.findRow).
     */
    data class Table(val head: List<List<Inl>>, val align: List<Int>, val rows: List<List<List<Inl>>>, val ids: List<List<String>> = emptyList()) : HbBlock
    data class Shots(val images: List<HbImage>) : HbBlock
    data class Fold(val id: Int, val summary: List<Inl>, val blocks: List<HbBlock>) : HbBlock
    data object Rule : HbBlock
}

/** One item of a list; [task] is null for a plain item, else whether its box is ticked. */
data class Item(val blocks: List<HbBlock>, val task: Boolean? = null)

data class HbHeading(val level: Int, val id: String, val text: String)

/** One page: its title, the paragraph under it, its blocks, every heading (level 2 and 3) and every link. */
class HbPage(
    val slug: String,
    /** The language the page is written in ("en", "ar"…). */
    val lang: String,
    val title: String,
    val lede: List<Inl>,
    val blocks: List<HbBlock>,
    val headings: List<HbHeading>,
    val links: List<HbLink>,
    val minutes: Int,
    /** Every heading id on the page, folds included. */
    val ids: Set<String>,
) {
    val rtl: Boolean get() = lang == "ar"

    /**
     * [anchor] on this page, a translation of [english]: links and Learn more name headings by their English ids, so
     * one of those is the heading in the same place here. Any other anchor (this page's own, a row) stays as it is.
     */
    fun localAnchor(anchor: String, english: HbPage): String {
        if (anchor in ids) return anchor
        val at = english.ids.indexOf(anchor)
        return if (at < 0) anchor else ids.elementAtOrNull(at) ?: anchor
    }

    /** The heading [id] is under, or null. */
    fun heading(id: String): HbHeading? = headings.firstOrNull { it.id == id }
}

object HandbookMd {
    const val REPO = "https://github.com/ZahakJ/tandem"

    /** A heading's id, the way GitHub (and build-docs.mjs) makes it. */
    fun slugify(text: String): String =
        text.lowercase().replace(NOT_IN_ID, "").replace(' ', '-')

    /** The words of [inls], with keys by name. */
    fun plain(inls: List<Inl>): String = buildString {
        for (i in inls) when (i) {
            is Inl.Text -> append(i.text)
            is Inl.Key -> append(i.name)
            Inl.Break -> append(' ')
            is Inl.Pic -> Unit
        }
    }.replace(GAPS, " ").trim()

    /** The words of [blocks], for search. */
    @JvmName("plainBlocks")
    fun plain(blocks: List<HbBlock>): String = buildString { for (b in blocks) appendPlain(b) }.replace(GAPS, " ").trim()

    private fun StringBuilder.appendPlain(b: HbBlock) {
        when (b) {
            is HbBlock.Heading -> append(plain(b.text))
            is HbBlock.Para -> append(plain(b.text))
            is HbBlock.Items -> for (it in b.items) for (x in it.blocks) appendPlain(x)
            is HbBlock.Quote -> for (x in b.blocks) appendPlain(x)
            is HbBlock.Callout -> for (x in b.blocks) appendPlain(x)
            is HbBlock.Code -> append(b.text)
            // The rows, not the header ("Setting Default What it does" says nothing a search wants).
            is HbBlock.Table -> b.rows.forEach { r -> r.forEach { append(plain(it)).append(' ') } }
            is HbBlock.Shots -> b.images.forEach { append(it.caption ?: "").append(' ') }
            is HbBlock.Fold -> { append(plain(b.summary)).append(' '); for (x in b.blocks) appendPlain(x) }
            HbBlock.Rule -> Unit
        }
        append(' ')
    }

    /**
     * Reads one page. [slug] is its name ("controls"), [dir] the repository folder it is in ("docs/guide"), [pages]
     * every page of the handbook, so a link to one of them stays in the app (any other file goes to GitHub).
     * [picture] turns each picture's asset into the one to show (the Handbook: the picture taken in [lang], see
     * [localPicture]); the paths in the Markdown stay the English page's.
     */
    fun parse(src: String, slug: String, lang: String = "en", dir: String = "docs/guide", pages: Set<String> = emptySet(), picture: (String) -> String = { it }): HbPage {
        // HTML comments (notes to editors) stay hidden, as on GitHub and the website.
        // A table row's `<!-- row: … -->` (its ids) is kept, marked, until the table is read.
        var text = src.replace("\r\n", "\n").replace(ROW_ID) { ROW_ON + it.groupValues[1] + ROW_OFF }.replace(COMMENT_LINE, "").replace(COMMENT, "")
        val front = HashMap<String, String>()
        FRONT.find(text)?.let { fm ->
            for (line in fm.groupValues[1].split('\n')) {
                val kv = FRONT_LINE.find(line) ?: continue
                front[kv.groupValues[1]] = kv.groupValues[2].trim().removeSurrounding("\"").removeSurrounding("'")
            }
            text = text.substring(fm.value.length)
        }
        val ctx = Ctx(slug, dir, pages, picture)
        val blocks = ctx.blocks(text.split('\n')).toMutableList()
        var title = slug
        if (blocks.firstOrNull().let { it is HbBlock.Heading && it.level == 1 }) title = plain((blocks.removeAt(0) as HbBlock.Heading).text)
        var lede: List<Inl> = emptyList()
        if (blocks.firstOrNull() is HbBlock.Para) lede = (blocks.removeAt(0) as HbBlock.Para).text
        front["title"]?.let { title = it }
        front["summary"]?.let { lede = listOf(Inl.Text(it)) }
        val words = plain(blocks.filter { it !is HbBlock.Code }).split(' ').size
        return HbPage(slug, lang, title, lede, blocks, ctx.toc, ctx.links, maxOf(1, Math.round(words / 220f)), ctx.all)
    }

    /** A page's place in the handbook's index: the README's tables, by section. */
    data class Entry(val slug: String, val title: String, val summary: String)
    data class Section(val title: String, val entries: List<Entry>)

    /**
     * The index: docs/guide/README.md read as sections (its ## headings) of pages (its tables' rows, each starting
     * with a link to a page). Pages outside [pages] (the reference documents outside the guide) are left out.
     */
    fun index(readme: String, pages: Set<String>, dir: String = "docs/guide"): List<Section> {
        val ctx = Ctx("README", dir, pages) { it }
        val out = ArrayList<Section>()
        var title: String? = null
        var entries = ArrayList<Entry>()
        fun flush() { title?.let { t -> if (entries.isNotEmpty()) out += Section(t, entries) }; entries = ArrayList() }
        for (b in ctx.blocks(readme.replace("\r\n", "\n").split('\n'))) when (b) {
            is HbBlock.Heading -> if (b.level == 2) { flush(); title = plain(b.text) }
            is HbBlock.Table -> for (row in b.rows) {
                val first = row.firstOrNull() ?: continue
                val link = first.firstNotNullOfOrNull { (it as? Inl.Text)?.link?.takeIf { l -> l >= 0 } } ?: continue
                val target = ctx.links[link] as? HbLink.Page ?: continue
                if (target.slug !in pages || entries.any { it.slug == target.slug }) continue
                entries += Entry(target.slug, plain(first), row.getOrNull(1)?.let(::plain).orEmpty())
            }
            else -> Unit
        }
        flush()
        return out
    }

    /** Lower case, accents and Arabic marks gone: what search compares. */
    fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "").replace('ـ', ' ')

    // --- Reading ------------------------------------------------------------------------------------------------------

    // Made once: each pattern holds up to some tens of KB outside the Java heap, until a collection comes by.
    private val NOT_IN_ID = Regex("""[^\p{L}\p{M}\p{Nd}\p{Pc}\- ]""")
    internal val GAPS = Regex("\\s+")
    private val FRONT = Regex("^---\n([\\s\\S]*?)\n---\n")
    private val FRONT_LINE = Regex("""^(\w+):\s*(.*)$""")
    private val ACCENTS = Regex("\\p{Mn}+")
    private val LIST_START = Regex("""^ {0,3}([-*+]|1[.)])[ \t]+\S""")
    private val ALERT = Regex("""^\s*\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*$""", RegexOption.IGNORE_CASE)
    private val ALERT_BOLD = Regex("""^\s*\*\*(Note|Tip|Important|Warning|Caution)(?::\*\*|\*\*:?)\s*""", RegexOption.IGNORE_CASE)
    private val MIDDLE = Regex("^:-+:$")
    private val AT_END = Regex("-+:$")
    private val INDENT = Regex("^( {4}|\t)")
    private val UNDERLINE_1 = Regex("""^ {0,3}=+\s*$""")
    private val UNDERLINE = Regex("""^ {0,3}(=+|-+)\s*$""")
    private val TASK = Regex("""^\[([ xX])][ \t]+""")
    private val PADDED = Regex("^ .*[^ ].* $")
    internal val BETWEEN_IDS = Regex(",\\s*|\\s+/\\s+")
    private val ESCAPABLE = Regex("""[\\`*_{}\[\]()#+\-.!|~<>"'$&:;,/=?@^]""")
    private val FENCE = Regex("""^( {0,3})(`{3,}|~{3,})\s*([\w+#.-]*)[^`]*$""")
    private val HEADING = Regex("""^ {0,3}(#{1,6})(?:[ \t]+(.*?))?(?:[ \t]+#+)?[ \t]*$""")
    private val HR = Regex("""^ {0,3}([-*_])(?:[ \t]*\1){2,}[ \t]*$""")
    private val QUOTE = Regex("""^ {0,3}> ?""")
    private val ITEM = Regex("""^( {0,12})([-*+]|\d{1,9}[.)])([ \t]+|$)(.*)$""")
    private val TABLE_DELIM = Regex("""^ {0,3}\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?\s*$""")
    private val HTML = Regex("""^ {0,3}</?(details|summary|div|p|picture|source|img|table|br|hr|sup|sub|a)\b""", RegexOption.IGNORE_CASE)
    private val BLANK = Regex("""^\s*$""")
    private val DETAILS = Regex("""^ {0,3}<details( open)?>\s*$""", RegexOption.IGNORE_CASE)
    private val DETAILS_END = Regex("""^ {0,3}</details>\s*$""", RegexOption.IGNORE_CASE)
    private val SUMMARY = Regex("""^ {0,3}<summary>(.*)</summary>\s*$""", RegexOption.IGNORE_CASE)

    private val COMMENT_LINE = Regex("""(?m)^[ \t]*<!--[\s\S]*?-->[ \t]*\n?""")
    private val COMMENT = Regex("""<!--[\s\S]*?-->""")
    private val ROW_ID = Regex("""<!--[ \t]*row:[ \t]*([^\n]*?)[ \t]*-->""")
    private const val ROW_ON = ''; private const val ROW_OFF = ''
    private val ROW_MARK = Regex("([^]*)")
    private val KBD = Regex("""^(?:<kbd>([^<>\n]{1,24})</kbd>|:btn\[([^\]\n]{1,24})])""")
    private val AUTOLINK = Regex("""^<(https?://[^\s>]+|mailto:[^\s>]+)>""")
    private val HTTP = Regex("^https?://")
    private val BARE_URL = Regex("""^https?://[^\s<]+""")
    private val TRAILING = Regex("""[.,:;!?'")\]*_]$""")
    private val STRIKE = Regex("""~~(?=\S)([\s\S]*?\S)~~""")
    private val BOLD = Regex("""\*\*(?=\S)([\s\S]*?\S)\*\*""")
    private val BOLD_UNDER = Regex("""(^|[^\p{L}\p{Nd}_])__(?=\S)([\s\S]*?\S)__(?![\p{L}\p{Nd}_])""")
    private val ITALIC = Regex("""(^|[^*])\*(?=[^\s*])([^*]*?[^\s*])\*(?!\*)""")
    private val ITALIC_UNDER = Regex("""(^|[^\p{L}\p{Nd}_])_(?=[^\s_])([\s\S]*?[^\s_])_(?![\p{L}\p{Nd}_])""")
    private val DEST = Regex("""^\s*<?([^\s>]*)>?(?:\s+"([^"]*)")?\s*$""")

    // Markers while emphasis is found: private-use characters that never occur in the guide.
    private const val SLOT = ''
    private const val B_ON = ''; private const val B_OFF = ''
    private const val I_ON = ''; private const val I_OFF = ''
    private const val S_ON = ''; private const val S_OFF = ''

    private fun splitRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
        val cells = ArrayList<String>()
        val cur = StringBuilder()
        var inCode = false
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && s.getOrNull(i + 1) == '|') { cur.append('|'); i += 2; continue }
            if (s[i] == '`') inCode = !inCode
            if (s[i] == '|' && !inCode) { cells += cur.toString().trim(); cur.clear(); i++; continue }
            cur.append(s[i]); i++
        }
        cells += cur.toString().trim()
        return cells
    }

    private fun interrupts(line: String): Boolean =
        FENCE.containsMatchIn(line) || HEADING.containsMatchIn(line) || HR.containsMatchIn(line) || QUOTE.containsMatchIn(line) ||
            LIST_START.containsMatchIn(line) || HTML.containsMatchIn(line)

    /** Normalizes a repository path: "docs/guide/../../site/x" → "site/x". */
    /**
     * The picture [asset] ("handbook/img/guide/x.webp") as taken with Tandem in [lang] ("handbook/img/ar/guide/x.webp",
     * packed from site/assets/screenshots/ar/guide/x.webp) when [has] says there is one; else the English picture.
     */
    fun localPicture(asset: String, lang: String, has: (String) -> Boolean): String {
        if (lang == "en" || !asset.startsWith("handbook/img/")) return asset
        val local = "handbook/img/$lang/" + asset.removePrefix("handbook/img/")
        return if (has(local)) local else asset
    }

    internal fun normalize(path: String): String {
        val out = ArrayList<String>()
        for (p in path.split('/')) when (p) {
            "", "." -> Unit
            ".." -> if (out.isNotEmpty() && out.last() != "..") out.removeAt(out.lastIndex) else out += ".."
            else -> out += p
        }
        return out.joinToString("/")
    }

    private class Ctx(val slug: String, val dir: String, val pages: Set<String>, val picture: (String) -> String) {
        val links = ArrayList<HbLink>()
        val toc = ArrayList<HbHeading>()
        val ids = LinkedHashMap<String, Int>()
        val all = LinkedHashSet<String>()
        var images = 0
        var folds = 0

        fun heading(level: Int, text: List<Inl>): HbBlock.Heading {
            var id = slugify(plain(text))
            val n = ids[id] ?: 0
            ids[id] = n + 1
            if (n > 0) id = "$id-$n"
            all += id
            if (level in 2..3) toc += HbHeading(level, id, plain(text))
            return HbBlock.Heading(level, id, text)
        }

        fun link(href: String): Int {
            links += target(href)
            return links.lastIndex
        }

        fun target(href: String): HbLink {
            if (href.startsWith("http:") || href.startsWith("https:") || href.startsWith("mailto:")) return HbLink.Web(href)
            if (href.startsWith("#")) return HbLink.Page(slug, href.substring(1).ifEmpty { null })
            val path = href.substringBefore('#')
            val hash = href.substringAfter('#', "").ifEmpty { null }
            val target = normalize("$dir/$path").trimEnd('/')
            val name = target.substringAfterLast('/')
            val folder = target.substringBeforeLast('/', "")
            if (name.endsWith(".md") && (folder == dir || folder == "docs/guide") && name.removeSuffix(".md") in pages) {
                return HbLink.Page(name.removeSuffix(".md"), hash)
            }
            return HbLink.Web("$REPO/blob/main/$target" + (hash?.let { "#$it" } ?: ""))
        }

        fun image(href: String, alt: String, title: String?): HbImage {
            val path = href.substringBefore('#')
            // From the page's own folder, or (a translated page that kept the English page's paths) from the guide's.
            val target = normalize("$dir/$path").takeIf { it.startsWith("site/") || dir == "docs/guide" } ?: normalize("docs/guide/$path")
            val asset = when {
                path.startsWith("http:") || path.startsWith("https:") -> null
                target.startsWith("site/assets/screenshots/") -> picture("handbook/img/" + target.removePrefix("site/assets/screenshots/"))
                else -> null
            }
            return HbImage(images++, asset, alt, title?.takeIf { it.isNotBlank() })
        }

        // --- Blocks ---

        fun blocks(lines: List<String>): List<HbBlock> {
            val out = ArrayList<HbBlock>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (BLANK.matches(line)) { i++; continue }
                FENCE.find(line)?.let { m ->
                    val indent = m.groupValues[1].length
                    val fence = m.groupValues[2]
                    val close = Regex("^ {0,3}${if (fence[0] == '`') "`" else "~"}{${fence.length},}\\s*$")
                    val body = ArrayList<String>()
                    i++
                    while (i < lines.size && !close.containsMatchIn(lines[i])) {
                        body += lines[i].replace(Regex("^ {0,$indent}"), "")
                        i++
                    }
                    i++
                    out += HbBlock.Code(body.joinToString("\n"), m.groupValues[3])
                    continue
                }
                HEADING.find(line)?.let { m ->
                    out += heading(m.groupValues[1].length, inline(m.groupValues[2]))
                    i++
                    continue
                }
                if (HR.containsMatchIn(line)) { out += HbBlock.Rule; i++; continue }
                if (QUOTE.containsMatchIn(line)) {
                    val body = ArrayList<String>()
                    while (i < lines.size && !BLANK.matches(lines[i]) && (QUOTE.containsMatchIn(lines[i]) || !interrupts(lines[i]))) {
                        body += lines[i].replaceFirst(QUOTE, "")
                        i++
                    }
                    val alert = ALERT.find(body.firstOrNull() ?: "")
                    val bold = if (alert == null) ALERT_BOLD.find(body.firstOrNull() ?: "") else null
                    out += when {
                        alert != null -> HbBlock.Callout(alert.groupValues[1].lowercase(), blocks(body.drop(1)))
                        bold != null -> HbBlock.Callout(bold.groupValues[1].lowercase(), blocks(listOf(body[0].substring(bold.value.length)) + body.drop(1)))
                        else -> HbBlock.Quote(blocks(body))
                    }
                    continue
                }
                if (line.contains('|') && i + 1 < lines.size && TABLE_DELIM.matches(lines[i + 1]) && lines[i + 1].contains('-')) {
                    val head = splitRow(line)
                    val align = splitRow(lines[i + 1]).map {
                        when {
                            MIDDLE.matches(it) -> 1
                            AT_END.containsMatchIn(it) -> 2
                            it.startsWith(":-") -> -1
                            else -> 0
                        }
                    }
                    i += 2
                    val rows = ArrayList<List<String>>()
                    val ids = ArrayList<List<String>>()
                    while (i < lines.size && !BLANK.matches(lines[i]) && lines[i].contains('|') && !interrupts(lines[i])) {
                        val row = lines[i++]
                        ids += ROW_MARK.findAll(row).flatMap { m -> m.groupValues[1].split(',').map { it.trim() } }.filter { it.isNotEmpty() }.toList()
                        rows += splitRow(row.replace(ROW_MARK, ""))
                    }
                    out += HbBlock.Table(head.map { inline(it) }, align, rows.map { r -> head.indices.map { k -> inline(r.getOrNull(k) ?: "") } }, ids)
                    continue
                }
                val item = ITEM.find(line)
                if (item != null && item.groupValues[1].length < 4) {
                    val (block, next) = list(lines, i, item)
                    out += block
                    i = next
                    continue
                }
                if (INDENT.containsMatchIn(line)) {
                    val body = ArrayList<String>()
                    while (i < lines.size && (INDENT.containsMatchIn(lines[i]) || BLANK.matches(lines[i]))) body += lines[i++].replaceFirst(INDENT, "")
                    while (body.isNotEmpty() && BLANK.matches(body.last())) body.removeAt(body.lastIndex)
                    out += HbBlock.Code(body.joinToString("\n"), "")
                    continue
                }
                if (DETAILS.matches(line)) {
                    // A fold: <details>, a <summary>…</summary> line, Markdown, </details>. Folds nest.
                    i++
                    while (i < lines.size && BLANK.matches(lines[i])) i++
                    var summary = "More"
                    SUMMARY.find(lines.getOrNull(i) ?: "")?.let { summary = it.groupValues[1]; i++ }
                    val body = ArrayList<String>()
                    var depth = 1
                    while (i < lines.size) {
                        if (DETAILS.matches(lines[i])) depth++
                        else if (DETAILS_END.matches(lines[i]) && --depth == 0) break
                        body += lines[i++]
                    }
                    i++
                    val id = folds++
                    out += HbBlock.Fold(id, inline(summary), blocks(body))
                    continue
                }
                if (HTML.containsMatchIn(line)) {
                    // Raw HTML isn't rendered (the guide is plain Markdown): shown as text, as on the website.
                    val body = ArrayList<String>()
                    while (i < lines.size && !BLANK.matches(lines[i])) body += lines[i++]
                    out += HbBlock.Code(body.joinToString("\n"), "")
                    continue
                }
                val para = arrayListOf(line.trim())
                i++
                while (i < lines.size && !BLANK.matches(lines[i]) && !interrupts(lines[i]) &&
                    !(lines[i].contains('|') && TABLE_DELIM.matches(lines.getOrNull(i + 1) ?: ""))
                ) {
                    if (UNDERLINE_1.matches(lines[i])) break
                    para += lines[i].trimStart()
                    i++
                }
                if (i < lines.size && UNDERLINE.matches(lines[i]) && !BLANK.matches(lines[i])) {
                    out += heading(if (lines[i].trim()[0] == '=') 1 else 2, inline(para.joinToString("\n")))
                    i++
                    continue
                }
                paragraph(inline(para.joinToString("\n")), out)
            }
            return out
        }

        /** A paragraph; its pictures become a row of screenshots after it (alone, they are the whole block). */
        private fun paragraph(inls: List<Inl>, out: MutableList<HbBlock>) {
            val pics = inls.filterIsInstance<Inl.Pic>().map { it.image }
            val rest = inls.filter { it !is Inl.Pic }
            if (plain(rest).isNotEmpty() || rest.any { it is Inl.Key }) out += HbBlock.Para(trimRuns(rest))
            if (pics.isNotEmpty()) out += HbBlock.Shots(pics)
        }

        private fun trimRuns(inls: List<Inl>): List<Inl> {
            val l = inls.toMutableList()
            (l.firstOrNull() as? Inl.Text)?.let { l[0] = it.copy(text = it.text.trimStart()) }
            (l.lastOrNull() as? Inl.Text)?.let { l[l.lastIndex] = it.copy(text = it.text.trimEnd()) }
            return l.filter { it !is Inl.Text || it.text.isNotEmpty() }
        }

        private fun list(lines: List<String>, from: Int, m: MatchResult): Pair<HbBlock, Int> {
            var i = from
            val indent0 = m.groupValues[1].length
            val ordered = m.groupValues[2][0].isDigit()
            val start = if (ordered) m.groupValues[2].dropLast(1).toInt() else 1
            fun marker(s: String) = if (s[0].isDigit()) s.takeLast(1) else s
            val type = marker(m.groupValues[2])
            val items = ArrayList<List<String>>()
            while (i < lines.size) {
                val im = ITEM.find(lines[i]) ?: break
                if (marker(im.groupValues[2]) != type || im.groupValues[1].length >= indent0 + 4) break
                val contentIndent = im.groupValues[1].length + im.groupValues[2].length + im.groupValues[3].length.coerceIn(1, 4)
                val body = arrayListOf(im.groupValues[4])
                i++
                var sawBlank = false
                while (i < lines.size) {
                    val l = lines[i]
                    if (BLANK.matches(l)) { body += ""; sawBlank = true; i++; continue }
                    val ind = l.length - l.trimStart(' ').length
                    if (ind >= contentIndent) { body += l.substring(contentIndent); sawBlank = false; i++; continue }
                    if (!sawBlank && !interrupts(l) && !ITEM.containsMatchIn(l)) { body += l.trim(); i++; continue }
                    break
                }
                while (body.isNotEmpty() && body.last().isEmpty()) body.removeAt(body.lastIndex)
                items += body
                if (sawBlank && i < lines.size) {
                    val next = ITEM.find(lines[i])
                    if (next == null || next.groupValues[1].length >= indent0 + 4) break
                }
            }
            val built = items.map { body ->
                val task = TASK.find(body.firstOrNull() ?: "")
                val lines2 = if (task != null) listOf(body[0].substring(task.value.length)) + body.drop(1) else body
                Item(blocks(lines2), task?.let { it.groupValues[1] != " " })
            }
            return HbBlock.Items(ordered, start, built) to i
        }

        // --- Inline ---

        fun inline(marked: String): List<Inl> {
            // A row's ids belong to its table only (a note anywhere else is just a comment).
            val src = marked.replace(ROW_MARK, "")
            val slots = ArrayList<List<Inl>>()
            fun hold(x: List<Inl>): Char { slots += x; return (SLOT + slots.lastIndex) }
            val out = StringBuilder()
            var i = 0
            while (i < src.length) {
                val c = src[i]
                if (c == '\\' && i + 1 < src.length) {
                    if (src[i + 1] == '\n') { out.append(hold(listOf(Inl.Break))); i += 2; continue }
                    if (ESCAPABLE.matches(src[i + 1].toString())) { out.append(hold(listOf(Inl.Text(src[i + 1].toString())))); i += 2; continue }
                }
                if (c == '`') {
                    var n = 1
                    while (src.getOrNull(i + n) == '`') n++
                    val fence = "`".repeat(n)
                    var j = i + n
                    var end = -1
                    while (true) {
                        j = src.indexOf(fence, j)
                        if (j == -1) break
                        if (src.getOrNull(j + n) != '`' && src.getOrNull(j - 1) != '`') { end = j; break }
                        while (src.getOrNull(j) == '`') j++
                    }
                    if (end != -1) {
                        var code = src.substring(i + n, end).replace('\n', ' ')
                        if (PADDED.matches(code)) code = code.substring(1, code.length - 1)
                        out.append(hold(listOf(Inl.Text(code, HbStyle.CODE))))
                        i = end + n
                        continue
                    }
                    out.append(fence)
                    i += n
                    continue
                }
                if ((c == '!' && src.getOrNull(i + 1) == '[') || c == '[') {
                    val img = c == '!'
                    val open = if (img) i + 1 else i
                    val close = matchBracket(src, open, '[', ']')
                    if (close != -1 && src.getOrNull(close + 1) == '(') {
                        val end = matchBracket(src, close + 1, '(', ')')
                        if (end != -1) {
                            val label = src.substring(open + 1, close)
                            val dest = DEST.find(src.substring(close + 2, end))
                            if (dest != null) {
                                val href = dest.groupValues[1]
                                val title = dest.groupValues[2].ifEmpty { null }
                                if (img) out.append(hold(listOf(Inl.Pic(image(href, plain(inline(label)), title)))))
                                else {
                                    val at = link(href)
                                    out.append(hold(inline(label).map { withLink(it, at) }))
                                }
                                i = end + 1
                                continue
                            }
                        }
                    }
                }
                if (c == '<' || (c == ':' && src.startsWith(":btn[", i))) {
                    val m = KBD.find(src.substring(i))
                    if (m != null) {
                        out.append(hold(listOf(Inl.Key(m.groupValues[1].ifEmpty { m.groupValues[2] }))))
                        i += m.value.length
                        continue
                    }
                }
                if (c == '<') {
                    val m = AUTOLINK.find(src.substring(i))
                    if (m != null) {
                        val at = link(m.groupValues[1])
                        out.append(hold(listOf(Inl.Text(m.groupValues[1].removePrefix("mailto:"), 0, at))))
                        i += m.value.length
                        continue
                    }
                }
                if (c == 'h' && HTTP.containsMatchIn(src.substring(i, minOf(src.length, i + 8))) &&
                    !(src.getOrNull(i - 1)?.let { it.isLetterOrDigit() || it == '_' || it == '/' } ?: false)
                ) {
                    var url = BARE_URL.find(src.substring(i))!!.value
                    while (TRAILING.containsMatchIn(url) &&
                        !(url.endsWith(")") && url.count { it == '(' } >= url.count { it == ')' })
                    ) url = url.dropLast(1)
                    val at = link(url)
                    out.append(hold(listOf(Inl.Text(url, 0, at))))
                    i += url.length
                    continue
                }
                if (c == ' ' && src.startsWith("  \n", i)) {
                    var j = i
                    while (src.getOrNull(j) == ' ') j++
                    if (src.getOrNull(j) == '\n') { out.append(hold(listOf(Inl.Break))); i = j + 1; continue }
                }
                out.append(c)
                i++
            }
            var s = out.toString()
            s = STRIKE.replace(s) { "$S_ON${it.groupValues[1]}$S_OFF" }
            s = BOLD.replace(s) { "$B_ON${it.groupValues[1]}$B_OFF" }
            s = BOLD_UNDER.replace(s) { "${it.groupValues[1]}$B_ON${it.groupValues[2]}$B_OFF" }
            s = ITALIC.replace(s) { "${it.groupValues[1]}$I_ON${it.groupValues[2]}$I_OFF" }
            s = ITALIC_UNDER.replace(s) { "${it.groupValues[1]}$I_ON${it.groupValues[2]}$I_OFF" }
            val runs = ArrayList<Inl>()
            val buf = StringBuilder()
            var style = 0
            fun flush() { if (buf.isNotEmpty()) { runs += Inl.Text(buf.toString(), style); buf.clear() } }
            for (ch in s) when {
                ch == B_ON -> { flush(); style = style or HbStyle.BOLD }
                ch == B_OFF -> { flush(); style = style and HbStyle.BOLD.inv() }
                ch == I_ON -> { flush(); style = style or HbStyle.ITALIC }
                ch == I_OFF -> { flush(); style = style and HbStyle.ITALIC.inv() }
                ch == S_ON -> { flush(); style = style or HbStyle.STRIKE }
                ch == S_OFF -> { flush(); style = style and HbStyle.STRIKE.inv() }
                ch >= SLOT && ch.code < SLOT.code + slots.size -> {
                    flush()
                    for (x in slots[ch.code - SLOT.code]) runs += if (x is Inl.Text) x.copy(style = x.style or style) else x
                }
                ch == '\n' -> buf.append(' ')
                else -> buf.append(ch)
            }
            flush()
            return merge(runs)
        }

        private fun withLink(i: Inl, at: Int): Inl = when (i) {
            is Inl.Text -> if (i.link < 0) i.copy(link = at) else i
            is Inl.Key -> if (i.link < 0) i.copy(link = at) else i
            else -> i
        }

        private fun merge(runs: List<Inl>): List<Inl> {
            val out = ArrayList<Inl>()
            for (r in runs) {
                val last = out.lastOrNull()
                if (r is Inl.Text && last is Inl.Text && last.style == r.style && last.link == r.link) out[out.lastIndex] = last.copy(text = last.text + r.text)
                else if (r !is Inl.Text || r.text.isNotEmpty()) out += r
            }
            return out
        }

        private fun matchBracket(s: String, at: Int, open: Char, close: Char): Int {
            var depth = 0
            var j = at
            while (j < s.length) {
                if (s[j] == '\\') { j += 2; continue }
                if (s[j] == '`' && open == '[') {
                    val k = s.indexOf('`', j + 1)
                    if (k != -1) { j = k + 1; continue }
                }
                if (s[j] == open) depth++
                else if (s[j] == close && --depth == 0) return j
                j++
            }
            return -1
        }
    }
}

/**
 * Search across every page: each page is split at its ## and ### headings, and a query (every word of it, accents
 * and case aside) is looked for in the page's title, the heading and the words under it.
 */
class HbSearch(pages: List<HbPage>) {
    class Entry(val page: HbPage, val anchor: String?, val heading: String, val text: String) {
        internal val title = HandbookMd.fold(page.title)
        internal val head = HandbookMd.fold(heading)
        internal val body = HandbookMd.fold(text)
    }

    /** A match: where it goes, and a snippet of the words around it with the matched spans ([start], [end) pairs). */
    class Hit(val entry: Entry, val snippet: String, val marks: List<IntRange>)

    val entries: List<Entry> = pages.flatMap { p ->
        val out = ArrayList<Entry>()
        var anchor: String? = null
        var heading = ""
        val buf = ArrayList<HbBlock>()
        fun flush() { out += Entry(p, anchor, heading, (if (anchor == null) HandbookMd.plain(p.lede) + " " else "") + HandbookMd.plain(buf)); buf.clear() }
        for (b in p.blocks) {
            if (b is HbBlock.Heading && b.level in 2..3) { flush(); anchor = b.id; heading = HandbookMd.plain(b.text) } else buf += b
        }
        flush()
        out
    }

    fun find(query: String, limit: Int = 60): List<Hit> {
        val phrase = HandbookMd.fold(query).trim().replace(HandbookMd.GAPS, " ")
        val words = phrase.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return entries.mapNotNull { e ->
            if (!words.all { w -> w in e.title || w in e.head || w in e.body }) return@mapNotNull null
            var score = 0
            // The words together, as typed, count most.
            if (words.size > 1) {
                if (phrase in e.head) score += 120
                if (phrase in e.title) score += 80
                if (phrase in e.body) score += 50
            }
            for (w in words) {
                if (w in e.head) score += 40
                if (e.head.startsWith(w)) score += 20
                if (w in e.title) score += if (e.anchor == null) 60 else 12
                score += minOf(10, count(e.body, w))
            }
            score to e
        }.sortedByDescending { it.first }.take(limit).map { (_, e) -> snippet(e, words, phrase) }
    }

    private fun count(s: String, w: String): Int {
        var n = 0
        var at = s.indexOf(w)
        while (at >= 0) { n++; at = s.indexOf(w, at + w.length) }
        return n
    }

    /** About 150 characters of the text around the first word found, the words marked. */
    private fun snippet(e: Entry, words: List<String>, phrase: String): Hit {
        // The folded text keeps its length only without marks taken out; find the place in the original when it can.
        val text = e.text
        val folded = HandbookMd.fold(text)
        val sameLength = folded.length == text.length
        val first = folded.indexOf(phrase).takeIf { it >= 0 } ?: words.mapNotNull { w -> folded.indexOf(w).takeIf { it >= 0 } }.minOrNull()
        if (first == null || !sameLength) return Hit(e, text.take(150).let { if (text.length > 150) "$it…" else it }, emptyList())
        var from = maxOf(0, first - 40)
        if (from > 0) from = text.indexOf(' ', from).let { if (it in from until first) it + 1 else from }
        val to = minOf(text.length, from + 150)
        val cut = text.substring(from, to)
        val marks = ArrayList<IntRange>()
        val lead = if (from > 0) "…" else ""
        val f = folded.substring(from, to)
        for (w in words) {
            var at = f.indexOf(w)
            while (at >= 0) { marks += (at + lead.length) until (at + lead.length + w.length); at = f.indexOf(w, at + w.length) }
        }
        return Hit(e, lead + cut + if (to < text.length) "…" else "", marks.sortedBy { it.first })
    }
}

/** A row of a top-level table: its (block, row) indexes, the ids it answers to and its Group column, folded. */
data class HbRowIds(val block: Int, val row: Int, val ids: List<String>, val group: String? = null)

/**
 * Every row of the top-level tables in [blocks] with its ids: the ones in its `<!-- row: … -->` note when it has one,
 * else the names in its Setting column (or first column), alone or in a list ("Top screen, Bottom screen"), without
 * their " ›".
 */
fun HbPage.rowIds(blocks: IntRange = this.blocks.indices): List<HbRowIds> {
    val out = ArrayList<HbRowIds>()
    for (bi in blocks) {
        val b = this.blocks[bi] as? HbBlock.Table ?: continue
        val col = b.head.indexOfFirst { HandbookMd.plain(it).equals("Setting", ignoreCase = true) }.takeIf { it >= 0 } ?: 0
        val groupCol = b.head.indexOfFirst { HandbookMd.plain(it).equals("Group", ignoreCase = true) }
        b.rows.forEachIndexed { ri, r ->
            val ids = b.ids.getOrNull(ri).orEmpty().ifEmpty { HandbookMd.plain(r.getOrNull(col).orEmpty()).split(HandbookMd.BETWEEN_IDS) }
            val group = r.getOrNull(groupCol)?.let { HandbookMd.fold(HandbookMd.plain(it)) }
            out += HbRowIds(bi, ri, ids.map { HandbookMd.fold(it.trim().removeSuffix("›").trim()) }, group)
        }
    }
    return out
}

/**
 * The row answering to [id] among [blocks]' tables, as (block, row) indexes, or null. Of two rows with one id (Sign out
 * for RetroAchievements and for Steam), the one whose Group column starts with [group] (the Settings row's group).
 */
fun HbPage.findRow(id: String, blocks: IntRange = this.blocks.indices, group: String? = null): Pair<Int, Int>? {
    val want = HandbookMd.fold(id.trim())
    val mine = group?.let { HandbookMd.fold(it) }
    val found = rowIds(blocks).filter { want in it.ids }
    return (found.firstOrNull { mine != null && it.group?.startsWith(mine) == true } ?: found.firstOrNull())?.let { it.block to it.row }
}

/** The blocks of [page]'s part (its English name): from its heading to the next as high; null when there is none. */
fun HbPage.partBlocks(page: String): IntRange? {
    val h = blocks.indexOfFirst { it is HbBlock.Heading && it.id == HandbookMd.slugify(page) }
    if (h < 0) return null
    val level = (blocks[h] as HbBlock.Heading).level
    return h + 1 until ((h + 1 until blocks.size).firstOrNull { (blocks[it] as? HbBlock.Heading)?.let { n -> n.level <= level } == true } ?: blocks.size)
}

/**
 * The blocks with one Settings page's rows: [page] is its English name ("Play & system"), [sub] one of its short
 * pages ("Bump"), whose tables follow its label ("**Play & system › Bump**") up to the next label. Without [sub], the
 * page's own tables, before its first label. Null when Every setting has no such part.
 */
fun HbPage.settingBlocks(page: String, sub: String? = null): IntRange? {
    val part = partBlocks(page) ?: return null
    val prefix = "$page ›"
    val labels = part.filter { (blocks[it] as? HbBlock.Para)?.let { p -> HandbookMd.plain(p.text).startsWith(prefix) } == true }
    if (sub == null) return part.first until (labels.firstOrNull() ?: (part.last + 1))
    val names = Regex("""›\s*${Regex.escape(sub)}(?![\p{L}\p{Nd}])""")
    val at = labels.firstOrNull { names.containsMatchIn(HandbookMd.plain((blocks[it] as HbBlock.Para).text)) } ?: return null
    return at + 1 until (labels.firstOrNull { it > at } ?: (part.last + 1))
}

/**
 * Where Learn more goes on Every setting (this page) for the Settings row [id] (SettingRow.en, the row's stable
 * English id, never its shown words) in its [group] on the Settings page [page] (its English name), or its short
 * page [sub]: that row ("row:<block>:<row>") when its part lists it, else the page's heading, else the top (null).
 */
fun HbPage.settingAnchor(id: String, page: String?, sub: String? = null, group: String? = null): String? {
    if (page == null) return null
    val row = settingBlocks(page, sub)?.let { findRow(id, it, group) } ?: partBlocks(page)?.let { findRow(id, it, group) }
    return row?.let { (b, r) -> "row:$b:$r" } ?: HandbookMd.slugify(page).takeIf { it in ids }
}

/** The (block, row) a "row:<block>:<row>" anchor ([settingAnchor]) names, or null. */
fun HbPage.rowOf(anchor: String): Pair<Int, Int>? {
    val (b, r) = anchor.removePrefix("row:").split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return null
    val t = blocks.getOrNull(b) as? HbBlock.Table ?: return null
    return if (r in t.rows.indices) b to r else null
}
