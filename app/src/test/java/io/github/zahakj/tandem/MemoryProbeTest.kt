package io.github.zahakj.tandem

import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryProbeTest {
    /** Without device access Tandem can see itself only; with no answer its size is left out, never a crash. */
    @Test fun ownSizeMayBeUnknown() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val look = MemoryProbe.sized(ctx)
        org.junit.Assert.assertFalse(look.privileged)
        // Tandem alone, and nothing said of what the rest or the kernel hold.
        org.junit.Assert.assertEquals(listOf(ctx.packageName), look.apps.map { it.pkg })
    }

    /** Select pressed again and again while one measuring is to come: one. Once it is done, it can be asked for again. */
    @Test fun pressesDoNotQueue() {
        val page = io.github.zahakj.tandem.ui.MemoryPage
        val was = page.again
        repeat(5) { page.measureAgain() }
        org.junit.Assert.assertEquals(was + 1, page.again)
        runCatching { page.load(ApplicationProvider.getApplicationContext<android.app.Application>()) }
        page.measureAgain()
        org.junit.Assert.assertEquals(was + 2, page.again)
        runCatching { page.load(ApplicationProvider.getApplicationContext<android.app.Application>()) }
        page.rows = null
    }
}
