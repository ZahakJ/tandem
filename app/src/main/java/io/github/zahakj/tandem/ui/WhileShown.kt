package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/*
 * Work that has to end when the screen goes off. A state such as [rememberResumed] isn't enough to end it: Compose holds
 * its frames from the moment a window stops, so what depends on that state may only be composed again once the window is back,
 * and a player, a sampler or a timer it should have ended can run all through the handheld's sleep (or a game). What costs
 * something hears it from the lifecycle itself, here.
 */

/**
 * [start] runs when this screen gets to [at] and what it returns when it falls below, at once, composed again or not;
 * also when a key changes and when this leaves the composition.
 */
@Composable
fun WhileShown(vararg keys: Any?, at: Lifecycle.State = Lifecycle.State.RESUMED, start: () -> (() -> Unit)) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(start)
    DisposableEffect(owner, at, *keys) {
        var stop: (() -> Unit)? = null
        val obs = LifecycleEventObserver { _, _ ->
            if (owner.lifecycle.currentState.isAtLeast(at)) { if (stop == null) stop = current() } else { stop?.invoke(); stop = null }
        }
        // Told at once of the state the screen is in.
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); stop?.invoke(); stop = null }
    }
}

/**
 * Runs [look] every [wait] milliseconds while [this] is on screen, the first time after a wait unless [now]. Stopped,
 * there is no timer at all; back, it looks at once. A clock looks [now]: its page can be composed long before it is seen.
 */
suspend fun LifecycleOwner.everyWhileShown(wait: () -> Long, now: Boolean = false, look: suspend () -> Unit) {
    var due = now
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        if (due) look()
        due = true
        while (true) { delay(wait().coerceAtLeast(1L)); look() }
    }
}
