package io.github.zahakj.tandem.access

import android.os.Bundle

/** What Tandem and its helper say to each other: the names and numbers both sides use (HelperLink.kt, Helper.kt). */
internal object Wire {
    const val HELPER = "io.github.zahakj.tandem.access.helper"
    const val PROCESS = "io.github.zahakj.tandem.access.process"

    // To the helper.
    /** One of Tandem's processes says it is there, with a binder of its own: the helper ends once none is left. */
    const val HELLO = 1
    /** Starts a program: the caller's binder, the words. Answers [OK], its process and its three pipes; or [NO] and why. */
    const val START = 2
    /** Starts one of Tandem's own scripts as root: the caller's binder, its name, its words. Answers as [START]. */
    const val SCRIPT = 3
    /** A call to one of Android's services: its name, the call's number, the flags, then the call as it is. */
    const val CALL = 4
    /** Device access was turned off: ends at once. */
    const val END = 5
    /**
     * Starts the small program that says when something may have happened to a game (src/access/watch.c): the game's
     * package. Answers [OK] and the end of a pipe to read, or [NO]. It outlives the helper and ends with that pipe.
     */
    const val WATCH = 6
    /**
     * How loud the game in front is (GameLevel.kt): the caller's binder, the game's package, 0 to 1. 1 gives it back, also
     * to one no longer in front. Answers [OK] when that is so now, or [NO].
     */
    const val LEVEL = 7
    /** The level a game's package has now: 1 unless it was set. */
    const val LEVEL_OF = 8

    // To a program it started.
    /** Waits so many milliseconds; answers whether it ended, and its code. */
    const val WAIT = 1
    const val KILL = 2

    const val OK = 0
    const val NO = 1

    // To Tandem's provider (AccessProvider.kt).
    const val HERE = "here"
    const val FAILED = "failed"
    const val GET = "get"
    const val X_TOKEN = "token"
    const val X_BINDER = "binder"
    const val X_WHY = "why"

    /** The helper's two kinds: with the shell's rights, and the root part. */
    const val SHELL = "s"
    const val ROOT = "r"

    fun bundle(f: Bundle.() -> Unit) = Bundle().apply(f)
}
