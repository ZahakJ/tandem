package io.github.zahakj.tandem

import android.view.View
import androidx.compose.ui.focus.FocusRequester
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ui.PageFocus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** The list of what can take the focus, asked on one thread while items come and go on another. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageFocusTest {
    private val root by lazy { View(ApplicationProvider.getApplicationContext()) }
    private val stays = List(100) { Any() }
    private val requester = FocusRequester()

    /** Runs [ask] over and over while items come and go, and hands on what it threw. */
    private fun whileItemsChange(ask: () -> Unit) {
        stays.forEachIndexed { i, token -> PageFocus.add(token, root, null, "page", "item $i", requester) }
        val start = CountDownLatch(1)
        val threw = AtomicReference<Throwable?>()
        val asks = thread {
            start.await()
            try { repeat(3_000) { ask() } } catch (e: Throwable) { threw.set(e) }
        }
        val comes = Any()
        try {
            start.countDown()
            while (asks.isAlive) { PageFocus.add(comes, root, null, "page", "comes and goes", requester); PageFocus.remove(comes) }
            asks.join()
        } finally { stays.forEach { PageFocus.remove(it) }; PageFocus.remove(comes) }
        threw.get()?.let { throw AssertionError("asked while items came and went", it) }
    }

    @Test fun hasWhileItemsChange() = whileItemsChange { assertFalse(PageFocus.has("page", "nowhere")) }
    @Test fun findWhileItemsChange() = whileItemsChange { assertNull(PageFocus.find(root, "page", "nowhere")) }
    @Test fun requestWhileItemsChange() = whileItemsChange { assertFalse(PageFocus.request("page", "nowhere")) }
    @Test fun shownWhileItemsChange() = FocusRequester().let { other -> whileItemsChange { assertFalse(PageFocus.shown(other)) } }
    @Test fun takeAnyWhileItemsChange() = View(ApplicationProvider.getApplicationContext()).let { other ->
        whileItemsChange { runBlocking { assertFalse(PageFocus.takeAny(other, "page") { true }) } }
    }

    @Test fun findsWhatIsThereAndForgetsWhatWent() {
        val token = Any()
        PageFocus.add(token, root, null, "page", "item", requester)
        assertTrue(PageFocus.has("page", "item"))
        assertSame(requester, PageFocus.find(root, "page", "item"))
        assertTrue(PageFocus.shown(requester))
        PageFocus.remove(token)
        assertFalse(PageFocus.has("page", "item"))
        assertNull(PageFocus.find(root, "page", "item"))
        assertFalse(PageFocus.shown(requester))
    }
}
