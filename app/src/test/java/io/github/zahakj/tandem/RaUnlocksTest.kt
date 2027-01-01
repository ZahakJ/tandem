package io.github.zahakj.tandem

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.RaAccount
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Toasts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Back from a game, with a made-up RetroAchievements on this machine: what was earned in it is said once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RaUnlocksTest {
    private val real = RetroAchievements.api
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    @Volatile private var earned: Map<Int, Long> = emptyMap()

    @After fun away() { server.close(); RetroAchievements.api = real; Toasts.message = null }

    private fun utc(ms: Long) = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(ms))
    private fun answer(): String = (1..4).joinToString(",", """{"Title":"Coral Quest","NumAchievements":4,"NumDistinctPlayers":100,"Achievements":{""", "}}") { i ->
        val at = earned[i]?.let { ""","DateEarned":"${utc(it)}"""" }.orEmpty()
        """"$i":{"ID":$i,"Title":"Shell $i","Description":"","Points":5,"BadgeName":"0$i","DisplayOrder":$i,"NumAwarded":10$at}"""
    }

    private fun pass(ms: Long) { var left = ms; while (left > 0) { ShadowLooper.idleMainLooper(250, TimeUnit.MILLISECONDS); Thread.sleep(25); left -= 250 } }

    @Test fun saysWhatWasEarnedInTheGameAndOnlyOnce() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Lang.init(ctx); Store.init(ctx); HomeStore.init(ctx); RetroAchievements.init(ctx)
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { s ->
                    val r = s.getInputStream().bufferedReader()
                    while (r.readLine().orEmpty().isNotEmpty()) Unit
                    val body = answer().toByteArray()
                    s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(body); flush() }
                }
            }
        }
        RetroAchievements.api = "http://127.0.0.1:${server.localPort}/"
        val p = Platforms.all(ctx).first { it.id == "snes" }
        val g = Game(p, File("/sdcard/ROMs/snes/Coral Quest.sfc"), "Coral Quest", null)
        Libraries.all = listOf(PlatformLibrary(p, listOf(g), ArtIndex(listOf("snes"), false, emptyList(), File("/none"))))
        HomeStore.updateRa { RaAccount(user = "made-up", key = "none", enabled = true, matches = mapOf(g.key to 7)) }
        val now = System.currentTimeMillis()

        earned = mapOf(1 to now - 86_400_000L)
        Toasts.message = null
        RaUnlocks.afterSession(ctx, g.key, now - 600_000)
        pass(6_000)
        assertNull("nothing new: nothing said", Toasts.message)
        // It comes late: the second look has it.
        earned = earned + (2 to now - 60_000)
        pass(42_000)
        assertEquals(Tx.s(R.string.achievements_new, "Shell 2"), Toasts.message)
        assertTrue(Toasts.icon.orEmpty().endsWith("/Badge/02.png"))

        Toasts.message = null
        earned = earned + (3 to now - 30_000) + (4 to now - 20_000)
        RaUnlocks.afterSession(ctx, g.key, now - 600_000)
        pass(6_000)
        assertEquals("the first of them was said already", Tx.p(R.plurals.achievements_new_many, 2, 2, "Coral Quest"), Toasts.message)
    }
}
