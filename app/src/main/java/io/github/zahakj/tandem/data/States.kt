package io.github.zahakj.tandem.data

import android.os.Looper
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.structuralEqualityPolicy

/*
 * Compose's states, for an object or a cache that any thread may be the first to need. A screen being composed reads
 * from a snapshot taken as it began; a state another thread makes after that is unknown to it, and reading it stops
 * Tandem ("Reading a state that was created after the snapshot was taken"). A state made while somebody observes also
 * keeps its first value for everybody who began earlier: they read that one, and hear of what is written after they read it. The main thread makes its states as ever: no screen is halfway there while it makes them, or it is that
 * screen's own thread. Files import these in place of Compose's functions of the same names.
 */

/** The main thread; asked once, as a state is made often. Null in a test without Android, where every thread is another. */
private val main: Thread? = runCatching { Looper.getMainLooper()?.thread }.getOrNull()

/**
 * What [make] makes can be read by a screen already begun, whichever thread this is. [make] only makes states, empty ones
 * where they are lists. Observed, and not in a snapshot that is then applied: that would call whoever waits for changes,
 * here and now, under whatever lock the state is being made.
 */
fun <T> forEveryScreen(make: () -> T): T =
    if (Thread.currentThread() === main) make() else Snapshot.observe({}, null, make)

fun <T> mutableStateOf(value: T, policy: SnapshotMutationPolicy<T> = structuralEqualityPolicy()): MutableState<T> =
    forEveryScreen { androidx.compose.runtime.mutableStateOf(value, policy) }

fun mutableIntStateOf(value: Int): MutableIntState = forEveryScreen { androidx.compose.runtime.mutableIntStateOf(value) }
fun mutableLongStateOf(value: Long): MutableLongState = forEveryScreen { androidx.compose.runtime.mutableLongStateOf(value) }
fun mutableFloatStateOf(value: Float): MutableFloatState = forEveryScreen { androidx.compose.runtime.mutableFloatStateOf(value) }
fun <T> mutableStateListOf(): SnapshotStateList<T> = forEveryScreen { androidx.compose.runtime.mutableStateListOf() }
/**
 * A derived state keeps no value for those who began earlier: they, and anybody outside a composition while another thread
 * changes something, can find what it kept gone. What it is worked out from can always be read.
 * (An error of [read]'s own comes again from the second reading.)
 */
fun <T> derivedStateOf(policy: SnapshotMutationPolicy<T>, read: () -> T): State<T> = Derived(androidx.compose.runtime.derivedStateOf(policy, read), read)
fun <T> derivedStateOf(read: () -> T): State<T> = Derived(androidx.compose.runtime.derivedStateOf(read), read)

private class Derived<T>(private val kept: State<T>, private val read: () -> T) : State<T> {
    override val value: T get() = try { kept.value } catch (_: IllegalStateException) { read() }
}

fun <K, V> mutableStateMapOf(): SnapshotStateMap<K, V> = forEveryScreen { androidx.compose.runtime.mutableStateMapOf() }
