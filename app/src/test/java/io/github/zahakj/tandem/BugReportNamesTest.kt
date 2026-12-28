package io.github.zahakj.tandem

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A report made right after a crash, the library not read yet: the log from before it still names no hidden game. */
@RunWith(RobolectricTestRunner::class)
class BugReportNamesTest {
    private val key = "android/com.example.moonhop.app"

    @Before fun hide() {
        Store.init(ApplicationProvider.getApplicationContext())
        Libraries.all = null
        Store.update(key) { it.copy(hidden = true, title = "Moon Hop") }
    }

    @After fun over() = Store.update(key) { it.copy(hidden = false, title = null) }

    @Test fun aHiddenGameIsNotNamedBeforeTheLibraryIsRead() {
        val r = BugReport.redactor()
        assertEquals("I Tandem: Resumed <hidden game> on display 0", r.line("I Tandem: Resumed com.example.moonhop on display 0"))
        assertEquals("I Tandem: Monitor follows <hidden game>", r.line("I Tandem: Monitor follows Moon Hop"))
    }
}
