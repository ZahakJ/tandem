package io.github.zahakj.tandem

import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryProbeTest {
    /** Tandem's own size is asked for without Shizuku; with no answer it is left out, never a crash. */
    @Test fun ownSizeMayBeUnknown() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        MemoryProbe.pss(ctx, ctx.packageName)
    }
}
