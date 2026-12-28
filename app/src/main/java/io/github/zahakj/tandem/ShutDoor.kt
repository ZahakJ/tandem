package io.github.zahakj.tandem

import android.content.Intent
import android.util.Log

/**
 * The test app with the made-up library runs on handhelds people play on: whatever button is pressed in it, it never opens
 * one of their own apps. Always open in every other build.
 */
internal object ShutDoor {
    /** A test of getting emulators may see Android's question whether to install one, and nothing else. */
    @Volatile var question = false

    fun stops(intent: Intent?): Boolean = BuildConfig.PICTURES && intent != null && !(question && intent.action == ASKS) && leaves(intent.component?.packageName ?: intent.`package`)

    private const val ASKS = "android.content.pm.action.CONFIRM_INSTALL"

    fun leaves(pkg: String?): Boolean = (pkg != null && pkg != BuildConfig.APPLICATION_ID).also { if (it) Log.i("Tandem", "Not opened: the made-up library's door is shut") }
}
