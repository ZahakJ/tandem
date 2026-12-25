package io.github.zahakj.tandem.remote

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

/**
 * The PC's address as the person typed it, checked: http or https, a host, a port and maybe a folder. Plain http is
 * only for the home network, this device or Tailscale ([privateAddress]): an address written as numbers is checked
 * here, and a name each time it is connected to ([Wire]), so a name can't lead a password elsewhere later. Pure.
 */
data class Address(val secure: Boolean, val host: String, val port: Int, /** "" or "/folder", encoded, no slash at the end. */ val base: String) {
    val origin: String get() = (if (secure) "https://" else "http://") + bracketed + (if (port == defaultPort) "" else ":$port")
    /** What to show and to keep. */
    val text: String get() = origin + base
    /** The Host header. */
    val hostHeader: String get() = bracketed + (if (port == defaultPort) "" else ":$port")
    private val defaultPort: Int get() = if (secure) 443 else 80
    private val bracketed: String get() = if (':' in host) "[$host]" else host

    companion object {
        private const val LONGEST = 500
        private val HOST = Regex("""[A-Za-z0-9]([A-Za-z0-9._-]*[A-Za-z0-9])?""")
        private val V4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

        /** [typed] as an address; throws [SourceError] (BadAddress, NotPrivate). Without a scheme, a home address is http. */
        fun parse(typed: String): Address {
            val t = typed.trim().trimEnd('/')
            fun bad(): Nothing = throw SourceError(SourceError.Kind.BadAddress)
            if (t.isEmpty() || t.length > LONGEST || t.any { it <= ' ' || it == '\\' }) bad()
            val scheme = t.substringBefore("://", "").lowercase()
            if ("://" in t && scheme != "http" && scheme != "https") bad()
            val uri = runCatching { URI(if (scheme.isEmpty()) "http://$t" else t) }.getOrNull() ?: bad()
            val host = uri.host?.removePrefix("[")?.removeSuffix("]")?.lowercase() ?: bad()
            if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) bad()
            val numbers = literal(host)
            if (numbers == null && (!HOST.matches(host) || V4.matches(host) || ".." in host || host.all { it.isDigit() || it == '.' })) bad()
            val base = uri.rawPath.orEmpty().trimEnd('/')
            if (base.isNotEmpty() && base.split('/').drop(1).any { it.isEmpty() || Percent.decode(it).let { d -> d == null || d == "." || d == ".." || '/' in d } }) bad()
            val home = if (numbers != null) privateAddress(numbers) else homeName(host)
            val secure = if (scheme.isEmpty()) !home else scheme == "https"
            if (!secure && numbers != null && !home) throw SourceError(SourceError.Kind.NotPrivate)
            val port = if (uri.port == -1) (if (secure) 443 else 80) else uri.port.also { if (it !in 1..65535) bad() }
            return Address(secure, host, port, base)
        }

        /** An address written as numbers, without asking any name server; null for a name. */
        private fun literal(host: String): InetAddress? = when {
            V4.matches(host) && host.split('.').all { it.toInt() <= 255 && (it == "0" || !it.startsWith("0")) } -> InetAddress.getByName(host)
            ':' in host && '%' !in host -> runCatching { InetAddress.getByName(host) }.getOrNull()
            else -> null
        }

        /** Names that only mean something at home, so no scheme means http. */
        private fun homeName(host: String): Boolean = '.' !in host || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa") || host.endsWith(".internal")

        /** The home network (10/8, 172.16/12, 192.168/16, fc00::/7), link-local, this device, or Tailscale's 100.64/10. */
        fun privateAddress(a: InetAddress): Boolean {
            if (a.isAnyLocalAddress || a.isMulticastAddress) return false
            if (a.isLoopbackAddress || a.isLinkLocalAddress) return true
            val b = a.address
            return when (a) {
                is Inet4Address -> a.isSiteLocalAddress || (b[0].toInt() and 0xff == 100 && b[1].toInt() and 0xc0 == 64)
                is Inet6Address -> b[0].toInt() and 0xfe == 0xfc
                else -> false
            }
        }
    }
}

/** Percent-encoding for one part of a path. Pure. */
object Percent {
    private const val PLAIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    fun encode(part: String): String = buildString {
        for (b in part.toByteArray(Charsets.UTF_8)) {
            val c = (b.toInt() and 0xff).toChar()
            if (c in PLAIN) append(c) else append('%').append("%02X".format(java.util.Locale.ROOT, b.toInt() and 0xff))
        }
    }

    fun path(path: String): String = path.split('/').joinToString("/", transform = ::encode)

    /** Null when it isn't valid percent-encoded UTF-8. */
    fun decode(part: String): String? {
        val out = java.io.ByteArrayOutputStream(part.length)
        var i = 0
        while (i < part.length) {
            val c = part[i]
            if (c == '%') {
                val n = if (i + 3 <= part.length) part.substring(i + 1, i + 3).takeIf { h -> h.all { it in "0123456789abcdefABCDEF" } }?.toInt(16) else null
                out.write(n ?: return null)
                i += 3
            } else { out.write(c.toString().toByteArray(Charsets.UTF_8)); i++ }
        }
        return runCatching {
            Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString()
        }.getOrNull()
    }
}
