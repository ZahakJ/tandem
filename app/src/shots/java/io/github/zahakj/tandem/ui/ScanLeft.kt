package io.github.zahakj.tandem.ui

import org.robolectric.util.ReflectionHelpers

/**
 * Lets go of a library scan that a test before left behind, with all it had in line. The scan belongs to the whole process,
 * and it waits on a main loop that went with its own test: it never ends, the next test's scan gets in line behind it, and
 * its games never come. Only a test does that: the app's main loop lasts as long as the app.
 */
internal fun forgetScan() {
    val runner = ReflectionHelpers.getField<Any>(LibraryScan, "runner")
    ReflectionHelpers.getField<kotlinx.coroutines.Job?>(runner, "job")?.cancel()
    ReflectionHelpers.setField(runner, "job", null)
    ReflectionHelpers.setField(runner, "again", false)
    ReflectionHelpers.setField(runner, "againAnnounce", false)
    ReflectionHelpers.setField(runner, "limit", ReflectionHelpers.getField<Long>(runner, "stuckMs"))
    // What the start of that test's Tandem read ahead.
    for (f in listOf("early", "adopted")) ReflectionHelpers.setField(LibraryScan, f, null)
}
