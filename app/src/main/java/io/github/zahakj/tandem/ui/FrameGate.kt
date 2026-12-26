package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * The frames of one of Tandem's windows: none while nobody can see it. Compose stops a stopped window's animations but
 * goes on composing it, on every frame if anything in it keeps changing, behind a game and with the handheld asleep.
 * Closed, the window asks for no frame at all; opened, it is composed once, with everything that changed meanwhile.
 */
internal class FrameGate(private val frames: MonotonicFrameClock = AndroidUiDispatcher.CurrentThread[MonotonicFrameClock]!!) : MonotonicFrameClock {
    private val open = MutableStateFlow(true)

    var isOpen: Boolean
        get() = open.value
        set(v) { open.value = v }

    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        if (!open.value) open.first { it }
        return frames.withFrameNanos(onFrame)
    }

    /** Open while [lifecycle] is started. */
    fun follow(lifecycle: Lifecycle) = lifecycle.addObserver(LifecycleEventObserver { _, e ->
        if (e == Lifecycle.Event.ON_START) isOpen = true else if (e == Lifecycle.Event.ON_STOP) isOpen = false
    })
}

/** [view] is composed on [gate]'s frames, for as long as [owner] lives or until the recomposer is cancelled. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun gated(view: ComposeView, owner: LifecycleOwner, gate: FrameGate): Recomposer =
    view.createLifecycleAwareWindowRecomposer(AndroidUiDispatcher.CurrentThread + gate, owner.lifecycle).also { view.compositionContext = it }

/** [setContent][androidx.activity.compose.setContent], with frames only while the activity is on screen ([FrameGate]). */
internal fun ComponentActivity.setGatedContent(content: @Composable () -> Unit) {
    val gate = FrameGate().also { it.follow(lifecycle) }
    val recomposer = gated(ComposeView(this), this, gate)
    setContent(recomposer, content)
}
