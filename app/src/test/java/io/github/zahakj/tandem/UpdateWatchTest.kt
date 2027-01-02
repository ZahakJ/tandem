package io.github.zahakj.tandem

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.HttpError
import io.github.zahakj.tandem.data.Net
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetAddress
import java.net.ServerSocket
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** When Tandem looks for a new version by itself and what it makes of the answer (UpdateWatch.kt), with made-up hours. */
@RunWith(RobolectricTestRunner::class)
class UpdateWatchTest {
    private val sec = 1_000L
    private val min = 60 * sec
    private val hour = 60 * min

    private var wall = 1_800_000_000_000L
    private var up = 5 * hour
    private lateinit var prefs: SharedPreferences

    @Before fun fresh() {
        prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("updates-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    private fun later(ms: Long) { wall += ms; up += ms }

    /** Tandem started: what was kept is read, and nothing else is known. */
    private fun start(version: String = "0.18.0") = UpdateLook(prefs, version, UpdateTimes({ wall }, { up }))

    private fun answer(version: String, etag: String? = "W/\"$version\"") = Result.success<UpdateLook.Answer?>(UpdateLook.read(Net.Marked("""
        {"tag_name":"v$version","assets":[{"name":"tandem-$version.apk","browser_download_url":"https://example.org/a"},
        {"name":"SHA256SUMS","browser_download_url":"https://example.org/s"}]}""".toByteArray(), etag)))
    private val same = Result.success<UpdateLook.Answer?>(null)
    private val offline = Result.failure<UpdateLook.Answer?>(UnknownHostException("api.github.com"))
    private fun refused(code: Int, after: String? = null) = Result.failure<UpdateLook.Answer?>(HttpError(code, "", after))

    @Test fun aNewVersionIsFoundKeptAndToldOnce() {
        val look = start()
        assertEquals(0, look.times.wait())
        assertNull(look.take(answer("0.19.0")))
        assertEquals("0.19.0", look.untold)
        // Nobody saw it before Tandem was started again: it is still to be said, until it was.
        val again = start()
        assertEquals("0.19.0", again.untold)
        again.told("0.19.0")
        assertNull(again.untold)
        assertEquals("0.19.0", start().found?.version)
        assertNull(start().untold)
        assertNull("installed", start("0.19.0").found)
    }

    @Test fun theNextLookIsThreeHoursAfterAGoodOneAlsoAcrossAStart() {
        val look = start()
        look.take(answer("0.18.0"))
        assertNull(look.found)
        assertEquals(3 * hour, look.times.wait())
        later(2 * hour)
        assertEquals(1 * hour, look.times.wait())
        assertEquals(1 * hour, start().times.wait())
        later(1 * hour)
        assertEquals(0, look.times.wait())
        assertEquals(0, start().times.wait())
    }

    @Test fun anUnchangedAnswerCountsAsALookAndKeepsWhatWasFound() {
        start().take(answer("0.19.0"))
        later(4 * hour)
        val look = start()
        assertEquals("W/\"0.19.0\"", look.etag)
        assertNull(look.take(same))
        assertEquals("0.19.0", look.found?.version)
        assertEquals(3 * hour, look.times.wait())
    }

    /** "Nothing new" to another version of Tandem, or without the release it stood for, would hide an update for good. */
    @Test fun theMarkIsOnlySentWhileItsAnswerStillHolds() {
        start("0.19.0").take(answer("0.19.0"))
        assertNotNull(start("0.19.0").etag)
        assertNull(start("0.18.0").etag)
        start("0.18.0").take(answer("0.19.0"))
        prefs.edit().putString("found", "{").commit()
        assertNull(start("0.18.0").etag)
        start().take(answer("0.19.0", etag = null))
        assertNull(start().etag)
        start().take(answer("0.19.0", etag = "x".repeat(5_000)))
        assertNull(start().etag)
    }

    @Test fun aFailedLookIsNoLookAndThePausesGrow() {
        val look = start()
        val pauses = List(7) { assertNotNull(look.take(offline)); look.times.wait().also(::later) }
        assertEquals(listOf(20 * sec, 1 * min, 5 * min, 15 * min, 1 * hour, 1 * hour, 1 * hour), pauses)
        assertEquals(0, look.times.checkedAt)
        assertEquals(0, start().times.wait())
        look.take(answer("0.18.0"))
        later(3 * hour)
        look.take(offline)
        assertEquals("the pauses begin again after an answer", 20 * sec, look.times.wait())
    }

    @Test fun wakingCutsALongPauseShortButNotGitHubsLimit() {
        val look = start()
        repeat(5) { look.take(offline) }
        assertEquals(1 * hour, look.times.wait())
        look.times.back()
        assertEquals(20 * sec, look.times.wait())

        look.take(refused(403))
        look.times.back()
        assertEquals(1 * hour, look.times.wait())
        look.take(refused(429, "5400"))
        look.times.back()
        assertEquals(90 * min, look.times.wait())
        // However long GitHub says, and whatever it says, it ends.
        look.take(refused(429, "99999999999"))
        assertEquals(3 * hour, look.times.wait())
        look.take(refused(429, "Fri, 01 Jan 2027 20:00:00 GMT"))
        assertEquals(1 * hour, look.times.wait())
    }

    @Test fun anAnswerThatIsNoReleaseKeepsWhatWasFoundAndIsAskedAgainSoon() {
        val look = start()
        look.take(answer("0.19.0"))
        later(3 * hour)
        for (text in listOf("<html>Sign in to this Wi-Fi</html>", """{"tag_name":"v0.20.0","assets":[]}""")) {
            assertNotNull(look.take(Result.success(UpdateLook.read(Net.Marked(text.toByteArray(), "\"y\"")))))
            assertEquals("0.19.0", look.found?.version)
            assertTrue(look.times.wait() <= 1 * hour)
            assertEquals("W/\"0.19.0\"", look.etag)
        }
    }

    @Test fun aWrongClockNeverStopsTheLooks() {
        val look = start()
        // Years ahead, then put right: the look from the future is as good as none.
        wall += 3_000L * 24 * hour
        look.take(answer("0.18.0"))
        wall -= 3_000L * 24 * hour
        assertEquals("within one run the clock doesn't count", 3 * hour, look.times.wait())
        later(3 * hour)
        assertEquals(0, look.times.wait())
        assertEquals(0, start().times.wait())
        // Put back a little, which would have made the last look seem younger than it is.
        look.take(answer("0.18.0"))
        up += 3 * hour; wall += 1 * hour
        assertEquals(0, look.times.wait())
        // Back to 1970, as after an empty battery.
        wall = 0
        assertEquals(0, start().times.wait())
        start().also { it.take(answer("0.18.0")); assertEquals(3 * hour, it.times.wait()) }
    }

    // ---- the looks while Tandem is in front

    private class Over : CancellationException("the day is over")

    /** Runs a day of looks until [until], with time made up. Returns how often it waited. */
    private fun day(until: Long, times: UpdateTimes, touched: (Long) -> Long, press: (Long) -> Long?, look: () -> Unit, tell: () -> Unit = {}, free: Boolean = true): Int {
        val from = up
        var waits = 0
        fun go(ms: Long) { waits++; if (up - from + ms >= until) throw Over(); assertTrue("a wait of nothing", ms > 0); later(ms) }
        try {
            runBlocking {
                withTimeout(20_000) {
                    UpdateWatch(
                        free, times, { up }, { touched(up - from) + from },
                        press = { at -> val p = press(at - from) ?: throw Over(); go((p - (up - from)).coerceAtLeast(1)) },
                        sleep = ::go, look = look, tell = tell,
                    ).run()
                }
            }
        } catch (_: Over) {}
        return waits
    }

    @Test fun inUseItLooksEveryThreeHours() {
        val look = start()
        val at = ArrayList<Long>(); val from = up
        var out = "0.18.0"
        val told = ArrayList<String>()
        day(10 * hour, look.times, { it }, { it }, look = {
            at += (up - from) / min
            if (at.size == 3) out = "0.19.0"
            look.take(answer(out))
        }, tell = { look.untold?.let { told += it; look.told(it) } })
        assertEquals(listOf(0L, 180L, 360L, 540L), at)
        assertEquals(listOf("0.19.0"), told)
    }

    @Test fun offlineWhenItWakesItTriesAgainSoon() {
        start().take(answer("0.18.0"))
        later(9 * hour)
        val look = start(); val from = up; val at = ArrayList<Long>()
        day(5 * min, look.times, { it }, { it }, look = { at += (up - from) / sec; look.take(if (at.size < 2) offline else answer("0.19.0")) })
        assertEquals(listOf(6L, 26L), at)
        assertEquals("0.19.0", look.found?.version)
    }

    @Test fun withNobodyThereNothingIsAskedUntilTheFirstPress() {
        val look = start(); look.take(answer("0.18.0"))
        val from = up; val at = ArrayList<Long>()
        val waits = day(12 * hour, look.times, { t -> if (t >= 9 * hour) t else 0 }, { 9 * hour }, look = { at += (up - from) / min; look.take(same) })
        assertEquals(listOf(540L), at)
        assertTrue("$waits waits in twelve hours", waits <= 6)
    }

    /** What Tandem believes about the other screen may be wrong: it holds the looks back for a day, never for good. */
    @Test fun aGameBesideItHoldsTheLooksBackForADayAtMost() {
        val look = start(); look.take(answer("0.18.0"))
        later(1 * hour)
        val from = up; val at = ArrayList<Long>(); val told = ArrayList<Long>()
        val waits = day(60 * hour, look.times, { it }, { it }, free = false, look = {
            at += (up - from) / min
            look.take(when (at.size) { 1 -> offline; 2 -> answer("0.19.0"); else -> same })
        }, tell = { look.untold?.let { told += (up - from) / min; look.told(it) } })
        assertEquals("a day after the last answer, again after the failed one, then a day later", listOf(23 * 60L, 23 * 60L, 47 * 60L), at)
        assertEquals("said at once, not a day later", listOf(23 * 60L), told)
        assertTrue("$waits waits", waits <= 12)
    }

    @Test fun aGameBesideItOnTheFirstDayHoldsNothingBackThatWasNeverLooked() = assertEquals(0, start().times.overdue())

    @Test fun aLookThatCouldNotBeMadeDoesNotSpin() {
        val waits = day(1 * min, start().times, { it }, { it }, look = {})
        assertTrue("$waits waits in a minute", waits <= 21)
    }

    /** Found on a sleeping screen, under another message or just before a game came: it is said again until it was seen. */
    @Test fun aMessageNobodyCouldSeeIsSaidAgain() {
        val look = start(); look.take(answer("0.19.0"))
        var shows = 0; var up = 0; var on = false
        fun say(during: () -> Unit = {}) = runBlocking { withTimeout(10_000) {
            look.say(clear = {}, awake = { on }, show = { assertEquals("0.19.0", it); shows++; ++up }, shown = { up }, sleep = { during() })
        } }
        say()
        assertEquals("the screen is dark", 0, shows)
        on = true
        say { on = false }
        on = true
        say { up++ }
        runCatching { say { throw Over() } }
        assertEquals(3, shows)
        assertEquals("0.19.0", look.untold)
        say(); say()
        assertEquals(4, shows)
        assertNull(look.untold)
    }

    // ---- the request itself

    /** One answer from a server on this machine; what was asked. Every step has its time limit. */
    private fun ask(reply: String, etag: String?, max: Int = 1 shl 20): Pair<Result<Net.Marked?>, String> {
        val asked = AtomicReference("")
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 10_000
            val t = thread(isDaemon = true) {
                runCatching {
                    server.accept().use { s ->
                        s.soTimeout = 10_000
                        val r = s.getInputStream().bufferedReader()
                        asked.set(generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.joinToString("\n"))
                        s.getOutputStream().apply { write(reply.toByteArray()); flush() }
                    }
                }
            }
            val got = runCatching { Net.changed("http://127.0.0.1:${server.localPort}/latest", etag, mapOf("Accept" to "application/vnd.github+json"), max) }
            t.join(10_000)
            return got to asked.get()
        }
    }

    @Test fun theRequestCarriesTheMarkAndNothingAboutThePlayer() {
        val (got, asked) = ask("HTTP/1.1 304 Not Modified\r\nConnection: close\r\n\r\n", "W/\"abc\"")
        assertTrue(got.isSuccess)
        assertNull(got.getOrThrow())
        val names = asked.lines().drop(1).map { it.substringBefore(':').lowercase() }.toSet()
        assertTrue(asked, asked.contains("If-None-Match: W/\"abc\""))
        assertTrue("$names", names.all { it in setOf("user-agent", "accept", "if-none-match", "host", "connection", "accept-encoding") })
    }

    @Test fun aChangedAnswerBringsItsMarkAndIsBounded() {
        val (got, asked) = ask("HTTP/1.1 200 OK\r\nETag: \"n\"\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi", null)
        assertEquals("hi", String(got.getOrThrow()!!.bytes))
        assertEquals("\"n\"", got.getOrThrow()!!.etag)
        assertFalse(asked, asked.contains("If-None-Match"))
        assertTrue(ask("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n${"x".repeat(300)}", null, max = 100).first.isFailure)
        val limited = ask("HTTP/1.1 429 Too Many Requests\r\nRetry-After: 60\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", "\"n\"").first.exceptionOrNull() as HttpError
        assertEquals("60", limited.retryAfter)
    }
}
