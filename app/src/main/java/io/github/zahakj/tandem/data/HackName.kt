package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder

/**
 * The name of a hack or mod of another game, read from its file's name, so its own pictures are looked for before the
 * original's: "Star Drift (Night Tracks)" and "Star Drift - Night Tracks" are both Night Tracks, made from Star Drift.
 * A name says this only sometimes: what isn't sure is asked for beside the usual names, and never replaces them.
 */
internal class HackName private constructor(
    /** Names to ask for before the usual ones, best first: the original's title says nothing about this game. */
    val first: List<String>,
    /** Names to ask for when the usual ones find a game that has none of [words]: a subtitle is mostly part of the title. */
    val later: List<String>,
    /** What tells it from its original. */
    val words: Set<String>,
    private val base: Set<String>,
    /** True when a game called only by [words] is this one. */
    private val alone: Boolean,
) {
    /** False once a source is known to have nothing by these names: only the usual ones are asked for. */
    private var asks = true

    fun askedBefore() = HackName(first, later, words, base, alone).also { it.asks = false }

    /** The names that come before the usual ones, and after them, that are still to be asked for. */
    val before: List<String> get() = if (asks) first else emptyList()
    val after: List<String> get() = if (asks) later else emptyList()

    /** True when [found] is this hack's name and not its original's. */
    fun fits(found: String): Boolean {
        val f = Match.tokens(found).toSet()
        if (!f.containsAll(words)) return false
        if (alone && f == words) return true
        return f.any { it in base } && dice(f, base + words) >= 0.75f
    }

    /**
     * True when a source found the original: its picture is taken only when no source has the hack's. [found] is null
     * for a source that doesn't say what it found.
     */
    fun isOriginal(found: String?): Boolean = when {
        first.isEmpty() -> found != null && Match.tokens(found).let { f -> f.isNotEmpty() && f.none { it in words } }
        else -> found == null || !fits(found)
    }

    /** What [ask] finds: this hack by its own names when it is there, else what [usual] finds. */
    inline fun <T : Any> seek(name: (T) -> String?, ask: (String) -> T?, usual: () -> T?): T? {
        for (n in before) ask(n)?.takeIf { t -> name(t)?.let(::fits) == true }?.let { return it }
        val found = usual()
        if (after.isEmpty() || (found != null && !isOriginal(name(found)))) return found
        for (n in after) ask(n)?.takeIf { t -> name(t)?.let(::fits) == true }?.let { return it }
        return found
    }

    companion object {
        /** [g]'s, or null for a game that isn't a hack, or whose title the player set. */
        fun of(g: Game): HackName? =
            if ((MetaField.TITLE in g.meta.lockedFields && g.meta.title != null) || ArcadeNames.of(g) != null) null else of(g.stem)

        fun of(stem: String): HackName? {
            val name = if (' ' in stem) stem else stem.replace('_', ' ')
            val title = GameFinder.cleanTitle(name)
            val tags = round.findAll(name).map { it.groupValues[1].trim() }.toList()
            // A dump's release is named by its region, a hack's hardly ever.
            val released = tags.any { t -> t.split(',').any { p -> isRegion(p.trim()) } }
            for (t in tags + square.findAll(name).map { it.groupValues[1].trim() }.filter { label.containsMatchIn(it) }) {
                val called = label.containsMatchIn(t)
                val own = plain(t)
                if (own.isEmpty() || release(own)) continue
                val words = Match.tokens(own).toSet()
                val base = Match.tokens(title).toSet() - words
                if (base.isEmpty() || words.none { w -> w.any(Char::isLetter) } || (released && !called && words.size < 2)) continue
                // "(Star Drift Hack)" may name the original instead, and a released game's tag the collection it is from.
                val alone = !released && !called && words.size > 1
                return HackName(listOfNotNull("$title $own", own.takeIf { alone }), emptyList(), words, base, alone)
            }
            val at = title.lastIndexOf(" - ")
            val called = at > 0 && label.containsMatchIn(title.substring(at))
            if (at <= 0 || (released && !called)) return null
            val own = plain(title.substring(at + 3))
            val words = Match.tokens(own).toSet()
            val base = Match.tokens(title.substring(0, at)).toSet() - words
            if (words.size < 2 || base.isEmpty() || release(own)) return null
            return HackName(emptyList(), listOf("${title.substring(0, at)} - $own", own), words, base, alone = true)
        }

        private val round = Regex("""\(([^)]*)\)""")
        private val square = Regex("""\[([^\]]*)]""")
        private val label = Regex("""\b(rom ?hack|hack|mod)\b""", RegexOption.IGNORE_CASE)
        private val by = Regex("""\bby\b.*$""", RegexOption.IGNORE_CASE)
        private val gaps = Regex(" +")
        private val version = Regex("""\bv(er(sion)?)?\.? ?\d[\w.]*""", RegexOption.IGNORE_CASE)

        /** [tag] without what only says that it is a hack, whose, and which version. */
        private fun plain(tag: String) = tag.replace(by, "").replace(label, " ").replace(version, " ").replace(gaps, " ").trim(' ', '-', ',')

        private val places = setOf(
            "usa", "europe", "asia", "australia", "austria", "belgium", "canada", "china", "denmark", "finland", "france", "germany",
            "greece", "hong kong", "india", "ireland", "israel", "italy", "korea", "latin america", "mexico", "netherlands",
            "new zealand", "norway", "poland", "portugal", "russia", "scandinavia", "south africa", "spain", "sweden", "switzerland",
            "taiwan", "turkey", "uk", "united kingdom", "united states", "unknown",
            // GoodTools' short ones.
            "u", "e", "j", "w", "ju", "ue", "je", "jue", "k", "f", "g", "s", "i",
        )

        private fun isRegion(part: String) = part.lowercase() in places || Region.entries.any { it.named(part) }

        /** Words that say how a game was released, dumped or touched up: a tag with one of them names no other game. */
        private val said = setOf(
            "rev", "revision", "version", "update", "dlc", "disc", "disk", "cd", "dvd", "side", "tape", "cart", "cartridge", "track", "part",
            "beta", "proto", "prototype", "demo", "sample", "kiosk", "preview", "promo", "test", "debug", "alpha", "build", "program",
            "pirate", "unl", "unlicensed", "aftermarket", "homebrew", "pd", "alt", "alternate", "reprint", "rerelease", "release", "dump", "trimmed",
            "decrypted", "encrypted", "redump", "intro", "virtual", "console", "online", "switch", "wii", "gamecube", "steam", "gog", "evercade",
            "collection", "compilation", "archives", "museum", "anniversary", "classic", "classics", "mini", "edition", "limited", "special",
            "deluxe", "enhanced", "compatible", "rumble", "sgb", "gbc", "dsi", "ndsi", "ntsc", "pal", "msu", "msu1", "sa1", "fastrom",
            "translation", "translated", "patch", "patched", "fix", "fixed", "bugfix", "undub", "uncensored", "restored", "restoration", "decensored",
            "color", "colour", "colorized", "music", "sound", "widescreen", "fps", "hd", "hq", "improvement", "improved", "optimized", "rebalanced",
            "hard", "easy", "normal", "mode", "difficulty", "cheat", "cheats", "trainer", "practice", "randomizer", "save", "qol", "english",
            "french", "german", "spanish", "italian", "portuguese", "japanese", "chinese", "korean", "arabic", "russian", "dutch", "brazilian",
            // Sold again: "(Greatest Hits)", "(Player's Choice)", "(The Best)", and who by.
            "hits", "greatest", "choice", "best", "essentials", "selects", "budget", "bonus", "reissue", "playstation", "xbox", "arcade", "piko", "interactive",
            "qubyte", "strictly", "iam8bit", "retrobit",
            "multi", "nintendo", "sega", "sony", "namco", "capcom", "konami", "taito", "atari", "retro",
        )
        private val translated = Regex("""(?i)t[-+]\w+.*|m\d+""")
        private val language = Regex("""[A-Za-z]{2}(-[A-Za-z]{2,4})?|[A-Za-z]{2}-?Eng?""")

        private fun release(tag: String): Boolean {
            val parts = tag.split(',', '+').map(String::trim)
            // "T-En", "T+Eng1.0": a translation. "M5": five languages.
            if (translated.matches(tag) || parts.all { language.matches(it) } || parts.any(::isRegion)) return true
            return Match.tokens(tag).any { it in said || it.trimEnd { c -> c.isDigit() } in said }
        }

        private fun dice(a: Set<String>, b: Set<String>): Float = if (a.isEmpty() || b.isEmpty()) 0f else 2f * a.count { it in b } / (a.size + b.size)
    }
}
