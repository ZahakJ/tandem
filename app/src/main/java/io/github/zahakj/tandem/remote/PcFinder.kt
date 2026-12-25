package io.github.zahakj.tandem.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.github.zahakj.tandem.NetGate
import java.io.Closeable
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/** The Wi-Fi this device is on: its own address there, and sockets that go out over it and nothing else. */
class HomeWifi(val own: InetAddress, val prefix: Int, val socket: () -> Socket) {
    companion object {
        /**
         * The Wi-Fi as Android has it, or null: none, or not a home network's address. Its sockets are bound to it, so
         * a VPN or mobile data never carries the search.
         */
        @Suppress("DEPRECATION")
        fun of(ctx: Context): HomeWifi? = runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            val net = cm.allNetworks.firstOrNull { n ->
                val c = cm.getNetworkCapabilities(n)
                c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            } ?: return null
            val a = cm.getLinkProperties(net)?.linkAddresses?.firstOrNull { it.address.let { i -> i is Inet4Address && i.isSiteLocalAddress } } ?: return null
            HomeWifi(a.address, a.prefixLength) { Socket().also(net::bindSocket) }
        }.getOrNull()
    }
}

/**
 * Looks for the PC that shares its games, for as long as the page that asks for it is open. It asks the addresses next
 * to this device's own, at most the 254 of its /24 on a home network, on the one [port] of the command, [AT_ONCE] at a
 * time and for [LONGEST_MS] at most. What it sends is one OPTIONS request that names nobody: no name, no password. A
 * shared folder is known by its answer ([Greeting]). Private mode ends it at the next address.
 *
 * With [pin], the certificate of a PC that shares over https, only the machine that holds it is found: it has proven
 * itself before anything was sent.
 */
class PcFinder(
    private val wifi: HomeWifi, private val port: Int, private val gate: () -> Unit = NetGate::check,
    private val connectMs: Int = 700, private val longestMs: Long = LONGEST_MS, private val pin: String? = null,
    /** An address that shares a folder, and the end (not after [close]). Both come from the search's own threads. */
    private val found: (String) -> Unit, private val over: () -> Unit,
) : Closeable {
    @Volatile private var closed = false
    private val open: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
    private val pool = Executors.newFixedThreadPool(AT_ONCE) { r -> Thread(r, "tandem-pc-find").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 } }
    private val clock = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "tandem-pc-find-end").apply { isDaemon = true } }

    fun start() {
        val all = candidates(wifi.own, wifi.prefix)
        if (all.isEmpty()) { end(); return }
        val left = AtomicInteger(all.size)
        clock.schedule(::end, longestMs, TimeUnit.MILLISECONDS)
        for (host in all) pool.execute {
            if (!closed && shares(host) && !closed) found(host)
            if (left.decrementAndGet() == 0) end()
        }
    }

    /** Whether a shared folder answers at [host]. */
    private fun shares(host: String): Boolean {
        val mine = HashSet<Socket>()
        val wire = runCatching {
            Wire(Address.parse("${if (pin == null) "http" else "https"}://$host:$port"), auth = null, pin = pin, gate = { if (closed) throw SourceError(SourceError.Kind.Gone) else gate() }, connectMs = connectMs, readMs = 2_000,
                socket = { wifi.socket().also { s -> mine += s; open += s; if (closed) s.close() } })
        }.getOrNull() ?: return false
        return try { wire.greeting().let { pin != null || it == Greeting.SHARE } } catch (_: Exception) { false } finally { wire.close(); mine.forEach { s -> open -= s; runCatching { s.close() } } }
    }

    @Synchronized private fun end() { if (!closed) { close(); over() } }

    /** Ends the search at once, the connections it has open included. */
    @Synchronized override fun close() {
        closed = true
        pool.shutdownNow(); clock.shutdownNow()
        open.forEach { s -> runCatching { s.close() } }
    }

    companion object {
        const val AT_ONCE = 12
        const val LONGEST_MS = 25_000L

        /**
         * The addresses worth asking: this device's own network, never more than its /24, without itself; those next to
         * it first, as a router hands them out in order. None outside a home network's ranges.
         */
        fun candidates(own: InetAddress, prefix: Int): List<String> {
            if (own !is Inet4Address || !own.isSiteLocalAddress || prefix !in 8..30) return emptyList()
            val b = own.address
            val me = b[3].toInt() and 0xff
            val size = 1 shl (32 - prefix.coerceAtLeast(24))
            val first = me and (size - 1).inv()
            val start = b.take(3).joinToString(".") { (it.toInt() and 0xff).toString() }
            return (first + 1 until first + size - 1).filter { it != me }.sortedBy { abs(it - me) }.map { "$start.$it" }
        }
    }
}
