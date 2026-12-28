package io.github.zahakj.tandem

import android.view.Choreographer
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlin.coroutines.ContinuationInterceptor
import org.junit.rules.ExternalResource

/**
 * Before the Compose rule, for a class with several tests. Robolectric empties the main looper between two tests. When a
 * coroutine of the last one wakes just then, Compose's dispatcher has noted that its turn is posted and the post is gone:
 * it never asks again, no state change is told any more, and every test after it waits a minute and fails ("Compose did
 * not get idle"). So each test begins by giving it that turn. In the app the main looper is never emptied.
 */
class MainAwake : ExternalResource() {
    override fun before() {
        val ui = AndroidUiDispatcher.Main[ContinuationInterceptor]!!
        val turn = ui.javaClass.getDeclaredField("dispatchCallback").apply { isAccessible = true }.get(ui) as Choreographer.FrameCallback
        turn.doFrame(System.nanoTime())
    }
}
