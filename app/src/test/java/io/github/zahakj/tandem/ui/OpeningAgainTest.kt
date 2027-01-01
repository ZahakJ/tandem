package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ui.setup.Opening
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The opening begun anew while something of the time before is still being drawn: the count the night waits for comes out at none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpeningAgainTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private fun drawing(): Int = Opening::class.java.getDeclaredMethod("getDrawing").apply { isAccessible = true }.invoke(Opening) as Int

    @After fun over() = Opening.off()

    @Test fun nothingIsCountedOffTwice() = runBlocking {
        Opening.off(); Opening.begin(ctx)
        val before = launch(BroadcastFrameClock(), CoroutineStart.UNDISPATCHED) { Opening.uncovers(Animatable(0f)) }
        assertEquals(1, drawing())
        Opening.off(); Opening.begin(ctx)
        before.cancelAndJoin()
        assertEquals(0, drawing())
    }
}
