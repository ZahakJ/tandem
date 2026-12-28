package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/*
 * The icon grid is drawn twice while an app has the top screen: the home on top, stopped, and the library on the bottom
 * screen (LibraryGuest.kt). Both say in one place how large their icons are and what they hold (IconGrid, GridScale).
 * The one in front has the word, and one that goes takes its own back: the stopped home isn't composed again when it
 * returns, so L1 / R1 and new widgets went by the bottom screen's sizes.
 */
internal class HomeCopy { var says: () -> Unit = {} }

/** Main thread. */
internal object HomeCopies {
    /** The one that spoke last at the end. */
    private val up = ArrayList<HomeCopy>()

    fun speak(c: HomeCopy) { up.remove(c); up.add(c); c.says() }

    fun gone(c: HomeCopy) {
        val had = up.lastOrNull() === c
        up.remove(c)
        if (had) up.lastOrNull()?.says?.invoke()
    }
}

/** This copy of the grid [says] what it shows: each time it is composed, as it comes to the front, and when a newer one goes. */
@Composable
internal fun HomeSays(says: () -> Unit) {
    val me = remember { HomeCopy() }
    SideEffect { me.says = says; HomeCopies.speak(me) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val back = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) HomeCopies.speak(me) }
        owner.lifecycle.addObserver(back)
        onDispose { owner.lifecycle.removeObserver(back); HomeCopies.gone(me) }
    }
}
