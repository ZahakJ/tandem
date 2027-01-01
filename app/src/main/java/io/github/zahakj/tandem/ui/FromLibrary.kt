package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

/*
 * What a screen makes out of the whole library (a home's rows, a collection's games, the first covers of a system).
 * Such a list used to be keyed on every game's details at once, so a scrape filling in one story, or a minute of play,
 * made every list of every screen again on the main thread and redrew all that stood on it. Here a list is made again
 * away from the main thread, when something it really read changes, and only one that came out different is handed over.
 */

/** Where lists are made again; tests may run them in step. */
internal var fromLibraryOn: CoroutineContext = Dispatchers.Default

/**
 * [make]'s answer: made at once the first time and whenever one of [keys] changes, as `remember` does. When anything else
 * [make] read changes, it is made again in the background. [carry] is given the answer shown and the new one and says
 * which to show: by default the one shown while the new one equals it, so nothing that reads it is redrawn.
 *
 * [make] runs on two threads: it works things out, and changes nothing.
 */
@Composable
internal fun <T> fromLibrary(vararg keys: Any?, carry: (T, T) -> T = { old, new -> if (old == new) old else new }, make: () -> T): T {
    val kept = remember(*keys) { FromLibrary(make) }
    val latest = rememberUpdatedState(make)
    LaunchedEffect(kept) {
        // Something changed between the first answer and now.
        if (kept.behind()) kept.stirred.trySend(Unit)
        for (stir in kept.stirred) {
            val again = latest.value
            val shown = kept.value
            // One that fails there is made here, as it was before there was a background: the same answer, or the same fault.
            kept.value = withContext(fromLibraryOn) { runCatching { carry(shown, kept.watched(again)) } }
                .getOrElse { android.util.Log.w("Tandem", "a list failed in the background", it); carry(shown, kept.watched(again)) }
        }
    }
    return kept.value
}

/**
 * `remember` for something worked out of a list [fromLibrary] made (its key): as that list comes anew when what it is made
 * of changes, this isn't made again for anything it reads itself. A plain `remember` reads in the screen's name the
 * first time, and the whole screen was composed once more for the next change to any game.
 */
@Composable
internal fun <T> rememberMade(vararg keys: Any?, make: () -> T): T = remember(*keys) { Snapshot.withoutReadObservation(make) }

/** An answer of [fromLibrary] and all it was made of. */
private class FromLibrary<T>(make: () -> T) : RememberObserver {
    val stirred = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var read: Set<Any> = emptySet()
    /** What the answer being made now has read so far. */
    @Volatile private var reading: Set<Any> = emptySet()
    private val handle: ObserverHandle = Snapshot.registerApplyObserver { changed, _ ->
        // In this order: an answer just finished has moved from the one to the other.
        val b = reading
        val a = read
        if (changed.any { it in a || it in b }) stirred.trySend(Unit)
    }
    private val meta: Any = Snapshot.withoutReadObservation { Store.meta }
    private val own: Any = Snapshot.withoutReadObservation { OwnStore.data }
    // Not the screen's own reads: it hears of a new answer, never of what the answer is made of.
    var value: T by mutableStateOf(Snapshot.withoutReadObservation { watched(make) }, referentialEqualityPolicy())

    fun behind(): Boolean = meta !== Store.meta || own !== OwnStore.data

    fun watched(make: () -> T): T {
        val seen: MutableSet<Any> = ConcurrentHashMap.newKeySet()
        reading = seen
        return Snapshot.observe({ seen += it }, null, make).also { read = seen; reading = emptySet() }
    }

    override fun onRemembered() {}
    override fun onForgotten() = handle.dispose()
    override fun onAbandoned() = handle.dispose()
}

/** [new] with the things of [old] that did not change kept as they were, or [old] itself when none did: a card given the same thing is not redrawn. */
internal fun <T : Any> carried(old: List<T>, new: List<T>, same: (T, T) -> Boolean = { a, b -> a == b }, key: (T) -> Any): List<T> {
    val was = old.associateBy(key)
    val out = new.map { n -> was[key(n)]?.takeIf { same(it, n) } ?: n }
    return if (out.size == old.size && out.indices.all { out[it] === old[it] }) old else out
}

/** [now], or the one before while it equals that: what goes by the list itself is left in peace. */
@Composable
internal fun <T : Any> rememberSame(now: T): T {
    val last = remember { arrayOfNulls<Any>(1) }
    @Suppress("UNCHECKED_CAST") val was = last[0] as T?
    return if (was == now) was else now.also { last[0] = it }
}
