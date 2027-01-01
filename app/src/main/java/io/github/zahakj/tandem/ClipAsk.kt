package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.util.Log
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Android's screen-capture grant for a clip's sound where no companion is there to take it (InGameMenu.kt): unseen, over the
 * game for a blink. Already allowed through Shizuku ([GameClip.grant]), Android answers without asking.
 */
class ClipAsk : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val title = intent.getStringExtra(X_TITLE)
        val voice = intent.getBooleanExtra(X_VOICE, false)
        val after = intent.getLongExtra(X_AFTER, 0L)
        val grant = r.data
        if (title != null) {
            // While this is still in front: Android lets a recording service start only then.
            if (r.resultCode == RESULT_OK && grant != null) ClipService.start(this, r.resultCode, grant, title, gameOnTop = true, voice = voice, screen = Display.DEFAULT_DISPLAY, after = after)
            else InGameMenu.silent(applicationContext, title, voice, after)
        }
        leave()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
        // Made again (a changed configuration): the answer comes to this one.
        if (savedInstanceState != null) return
        val asked = runCatching { ask.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
        if (asked.isFailure) {
            intent.getStringExtra(X_TITLE)?.let { InGameMenu.silent(applicationContext, it, intent.getBooleanExtra(X_VOICE, false), intent.getLongExtra(X_AFTER, 0L)) }
            leave()
        }
    }

    private fun leave() {
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    companion object {
        private const val X_TITLE = "title"
        private const val X_VOICE = "voice"
        private const val X_AFTER = "after"

        fun start(ctx: Context, title: String, voice: Boolean, after: Long): Boolean = runCatching {
            ctx.startActivity(
                Intent(ctx, ClipAsk::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                    .putExtra(X_TITLE, title).putExtra(X_VOICE, voice).putExtra(X_AFTER, after),
            )
        }.onFailure { Log.w("Tandem", "Couldn't ask for the clip's sound", it) }.isSuccess
    }
}
