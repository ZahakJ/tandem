package io.github.zahakj.tandem

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ui.Badges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Badges from a made-up server on this machine: asked for once, and there without it afterwards. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BadgesTest {
    private val asked = AtomicInteger()
    private val png = ByteArrayOutputStream().also { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!ok()) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); assertTrue(what, System.currentTimeMillis() < end); Thread.sleep(20) }
    }

    @Test fun onceSeenItNeedsNoNetwork() {
        Lang.init(ApplicationProvider.getApplicationContext())
        val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { s ->
                    val lines = s.getInputStream().bufferedReader()
                    while (lines.readLine().orEmpty().isNotEmpty()) Unit
                    asked.incrementAndGet()
                    // As strict as a server can be about keeping a copy: kept all the same.
                    s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nCache-Control: no-store, max-age=0\r\nContent-Length: ${png.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(png); flush() }
                }
            }
        }
        val urls = (1..5).map { "http://127.0.0.1:${server.localPort}/Badge/$it.png" }
        Badges.want(urls); Badges.want(urls)
        until("they never came") { urls.all { Badges.of(it) != null } }
        assertEquals("one request each, however often they are wanted", urls.size, asked.get())
        assertEquals(64, Badges.of(urls[0])!!.w)
        server.close()
        // Another day: nothing in memory, no server, and they are all there.
        Badges.forgetMemory()
        Badges.want(urls)
        until("not kept on the device") { urls.all { Badges.of(it) != null } }
        val never = "http://127.0.0.1:${server.localPort}/Badge/9.png"
        Badges.want(listOf(never))
        until("one that can't be had is said to be missing") { Badges.missing(never) }
        assertNotNull(Badges.of(urls[4]))
        assertTrue(Badges.missing(""))
    }
}
