package io.github.zahakj.tandem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler

/**
 * Something that rests while the handheld sleeps: [rest] a moment after the screen goes off (a quick press of the power
 * button changes nothing), [back] when it comes on again, only after a [rest]. Main thread.
 */
internal class SleepRest(private val main: Handler, private val afterMs: Long = AFTER_MS, private val rest: () -> Unit, private val back: () -> Unit) {
    var resting = false
        private set
    private var heard: BroadcastReceiver? = null
    private val later = Runnable { resting = true; rest() }

    /** Hears the screen from now on; asked again, nothing changes. */
    fun listen(ctx: Context) {
        if (heard != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) off() else on() }
        }
        val told = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        if (runCatching { ctx.applicationContext.registerReceiver(r, told) }.isSuccess) heard = r
    }

    fun off() {
        main.removeCallbacks(later)
        if (!resting) main.postDelayed(later, afterMs)
    }

    fun on() {
        main.removeCallbacks(later)
        if (!resting) return
        resting = false
        back()
    }

    private companion object { const val AFTER_MS = 10_000L }
}
