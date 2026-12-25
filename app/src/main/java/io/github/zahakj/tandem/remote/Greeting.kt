package io.github.zahakj.tandem.remote

/**
 * How a machine answers someone it doesn't know: an OPTIONS request without a name or a password. It tells a shared
 * folder from a router ([PcFinder]), and the PC that was connected from another machine that got its address
 * ([Wire.known]). It is no proof of who answers, so a new address is never used without asking.
 *
 * What rclone answers with a password set was read off its own versions: 1.53.3 to 1.75.1 say what they are (a DAV
 * header) before any password; 1.76 asks for the password at once, as nobody, and so did 1.45, as "rclone". A router or a camera gives its own name there. No version number is kept: an update changes nothing.
 */
object Greeting {
    /** A shared folder. */
    const val SHARE = "share"
    private val NAMELESS = Regex("""basic\s+realm="(rclone)?"\s*(,\s*charset="utf-8"\s*)?""", RegexOption.IGNORE_CASE)

    fun of(r: Wire.Reply): String {
        val asks = r.header("www-authenticate").orEmpty().trim()
        val dav = r.header("dav") != null
        return if ((r.status in 200..204 && dav) || (r.status == 401 && NAMELESS.matches(asks))) SHARE
        else "${r.status} ${if (dav) "dav " else ""}$asks".trim().take(200)
    }
}
