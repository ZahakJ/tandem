package io.github.zahakj.tandem

import android.app.Application
import android.view.Choreographer
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.AndroidUiDispatcher
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.ContinuationInterceptor
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowApplication

/**
 * Says why a test that fails never got idle: a turn that never came, or a state written over and over, and where. The
 * cure itself is [AwakeApp], for every test.
 */
class MainAwake : TestWatcher() {
    private val ui = AndroidUiDispatcher.Main[ContinuationInterceptor]!!
    private class Wrote(val where: String) { val times = AtomicInteger() }
    private val wrote = ConcurrentHashMap<Int, Wrote>()
    private var watch: ObserverHandle? = null

    override fun starting(d: Description) {
        watch = Snapshot.registerGlobalWriteObserver { state ->
            wrote.getOrPut(System.identityHashCode(state)) {
                Wrote("${state.javaClass.simpleName} on ${Thread.currentThread().name}: " + Throwable().stackTrace.filter { it.className.startsWith("io.github.zahakj") && "MainAwake" !in it.className }.take(4).joinToString(" < "))
            }.times.incrementAndGet()
        }
    }

    override fun failed(e: Throwable, d: Description) {
        fun waits(of: Any, name: String) = runCatching { of.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(of) }.getOrElse { "?" }
        val said = buildString {
            appendLine("${d.testClass?.simpleName}.${d.methodName}: changes not told ${Snapshot.current.hasPendingChanges()}, a turn posted ${waits(ui, "scheduledTrampolineDispatch")}, a frame posted ${waits(ui, "scheduledFrameDispatch")}, waiting for it ${(waits(ui, "toRunTrampolined") as? Collection<*>)?.size}")
            wrote.values.sortedByDescending { it.times.get() }.take(8).forEach { appendLine("  written ${it.times} times: ${it.where}") }
        }
        println(said)
        // Beside the pictures, which come back from wherever the tests ran.
        System.getProperty("tandem.shots")?.let { File(it).mkdirs(); File(it, "why-${d.testClass?.simpleName}-${d.methodName}.txt").writeText(said) }
    }

    override fun finished(d: Description) { watch?.dispose(); watch = null; wrote.clear() }
}

private fun wake(ui: ContinuationInterceptor) {
    val turn = ui.javaClass.getDeclaredField("dispatchCallback").apply { isAccessible = true }.get(ui) as Choreographer.FrameCallback
    turn.doFrame(System.nanoTime())
    // What the class before wrote and nobody was told of: Compose counts as busy for as long as that waits.
    Snapshot.sendApplyNotifications()
}

/**
 * Before every test, as the app starts (shadows= in robolectric.properties). Robolectric empties the main looper between
 * two tests. When a coroutine of the last one wakes just then, Compose's dispatcher has noted that its turn is posted and
 * the post is gone: it never asks again, no state change is told any more, and every test after it waits a minute and
 * fails ("Compose did not get idle"). So each test begins by giving it that turn, and by telling what was left untold. In
 * the app the main looper is never emptied.
 */
@Implements(Application::class)
class AwakeApp : ShadowApplication() {
    @Implementation protected fun onCreate() {
        if (ran) wake(AndroidUiDispatcher.Main[ContinuationInterceptor]!!)
        ran = true
    }

    // The first test of a process has nobody before it.
    private companion object { var ran = false }
}
