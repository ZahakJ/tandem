package io.github.zahakj.tandem.ui

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.CalendarChoice
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** The date on the lower screen follows a change of language or calendar at once, in the same minute. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DateLinesTest {
    private object Nothing : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    @Test(timeout = 60_000) fun theDateFollowsTheLanguageAtOnce() = runBlocking {
        Lang.init(ApplicationProvider.getApplicationContext())
        Dates.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        val now = LocalDate.of(2026, 12, 26).atTime(13, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val running = launch(clock, CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
        val composition = Composition(Nothing, recomposer)
        var shown: Pair<String, String?>? = null
        suspend fun settle() {
            Snapshot.sendApplyNotifications()
            repeat(20) { yield(); clock.sendFrame(it * 16_000_000L) }
        }
        try {
            composition.setContent { shown = rememberDateLines(now, DateKind.Today) }
            assertEquals("Saturday, December 26", shown?.first)
            Lang.choose("fr")
            settle()
            assertEquals("samedi 26 décembre", shown?.first)
            assertNull(shown?.second)
            Dates.choose(CalendarChoice.GregorianHijri)
            settle()
            assertNotNull("the second calendar", shown?.second)
        } finally {
            Dates.choose(CalendarChoice.Gregorian)
            Lang.choose(Lang.SYSTEM)
            composition.dispose()
            recomposer.cancel()
            running.join()
        }
    }
}
