package io.github.zahakj.tandem

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log

/**
 * [FocusCatcher] without a shell to touch with: Android moves the keys to a screen when an activity starts there, so
 * this one, invisible, starts on the screen that should have them and finishes as soon as it is in front. The app
 * under it (the game, or the companion on the bottom screen) is in front again, on the screen that now has the keys.
 */
class FocusTrampoline : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
    }

    override fun onResume() {
        super.onResume()
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        fun start(ctx: Context, displayId: Int) {
            val i = Intent(ctx, FocusTrampoline::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            runCatching { ctx.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle()) }
                .onFailure { Log.w("Tandem", "Couldn't bring display $displayId up", it) }
        }
    }
}
