package io.github.zahakj.tandem.data

/**
 * What the art sources' keys look like, so a key copied in the browser can be offered on its source's card in one
 * press. Pure: the clipboard is read in ArtSetup.kt and TextEntry.kt; nothing here logs or keeps a key.
 */
object KeyShapes {
    /** SteamGridDB's API keys: 32 hex digits. */
    private val SGDB = Regex("[0-9a-fA-F]{32}")
    /** A Twitch application's Client ID and Client Secret: 30 letters and digits each (lowercase, as Twitch shows them). */
    private val TWITCH = Regex("[a-zA-Z0-9]{30}")

    /** Zero-width spaces and joiners, the word joiner and the byte-order mark: a web page's copy brings them along. */
    private val INVISIBLE = setOf(0x200B, 0x200C, 0x200D, 0x2060, 0xFEFF).map { Char(it) }.toSet()
    private val NBSP = Char(0x00A0)
    /** Quotes a copy may wrap a key in: straight, backtick and curly. */
    private val QUOTES = charArrayOf('"', '\'', '`', Char(0x201C), Char(0x201D), Char(0x2018), Char(0x2019))

    /**
     * Copied text as one line for the keyboard's Paste: the first line that isn't blank, without the spaces and
     * invisible characters around it. Null when nothing is left. Quotes stay (a password may have them).
     */
    fun oneLine(text: String?): String? = text.orEmpty().lineSequence().map { clean(it) }.firstOrNull { it.isNotEmpty() }

    /** Copied text as a key: [oneLine] without quotes around it too (keys never have any). */
    fun keyText(text: String?): String? = oneLine(text)?.trim(*QUOTES)?.trim()?.takeIf { it.isNotEmpty() }

    private fun clean(s: String): String = s.filterNot { it in INVISIBLE }.replace(NBSP, ' ').trim()

    fun looksLikeSgdbKey(s: String): Boolean = SGDB.matches(s)
    fun looksLikeTwitchKey(s: String): Boolean = TWITCH.matches(s)

    /** Which key field of [source] a copied [clip] fits, given what is [saved] in each field (by its key); null for none. */
    fun fieldFor(source: ScrapeSource, clip: String?, saved: Map<String, String>): String? {
        val text = keyText(clip) ?: return null
        // Already in one of the fields: nothing to offer.
        if (saved.values.any { it.isNotBlank() && it == text }) return null
        return when (source) {
            ScrapeSource.SteamGridDb -> "key".takeIf { looksLikeSgdbKey(text) }
            // The Client ID and the secret look alike: the copied one goes in the first that is still empty.
            ScrapeSource.Igdb -> if (!looksLikeTwitchKey(text)) null else listOf("id", "secret").firstOrNull { saved[it].isNullOrBlank() }
            else -> null
        }
    }

    /** The most of a key that may show: its first three characters and an ellipsis. */
    fun preview(key: String): String = key.take(3) + Char(0x2026)
}
