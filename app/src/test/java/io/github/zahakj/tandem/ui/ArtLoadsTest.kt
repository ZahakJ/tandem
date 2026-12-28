package io.github.zahakj.tandem.ui

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures being read (ArtLoads): one that leaves the screen before it is in must not count for good. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ArtLoadsTest {
    private object Nothing : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    @Before fun fresh() = ArtLoads.watch()

    @Test fun aPictureThatLeavesWhileItIsReadIsNotWaitedFor() = runBlocking {
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val running = launch(clock, CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
        val composition = Composition(Nothing, recomposer)
        var here by mutableStateOf(true)
        lateinit var load: ArtLoads.One
        try {
            composition.setContent { if (here) load = rememberArtLoad() }
            load.begin(); load.begin()
            assertFalse(ArtLoads.idle)
            here = false
            Snapshot.sendApplyNotifications()
            repeat(20) { yield(); clock.sendFrame(it * 16_000_000L) }
            assertTrue("gone, so at rest again", ArtLoads.idle)
        } finally { composition.dispose(); recomposer.cancel(); running.cancel() }
    }

    @Test fun startedTwiceItEndsOnce() {
        val a = ArtLoads.One(); val b = ArtLoads.One()
        a.begin(); a.begin(); b.begin()
        a.end(); a.end()
        assertFalse("the other is still being read", ArtLoads.idle)
        b.end()
        assertTrue(ArtLoads.idle)
    }
}
