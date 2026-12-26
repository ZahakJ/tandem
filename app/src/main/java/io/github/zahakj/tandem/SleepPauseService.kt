package io.github.zahakj.tandem

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Keeps Tandem's process there while a game is open, so that the game is paused in sleep and goes on after
 * (SleepFreeze.kt). It does nothing itself: it waits for the screen, and asks for no wake lock. Started as Tandem starts
 * a game, or sees one open; gone once none is. Not there while the controller's Home button service is on, which keeps
 * the process too.
 */
class SleepPauseService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(NOTE, note())
        }.onFailure { android.util.Log.w("Tandem", "Pause in sleep: ${it.javaClass.simpleName}") }.isSuccess
        // Without its notification Android wouldn't keep the process: then no game is paused.
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        // Android takes it badly when one is stopped before it is up: asked to go meanwhile, it does so now.
        if (!on && intent != null) { stopSelf(); return START_NOT_STICKY }
        on = true; here = this
        SleepFreeze.hold(this, this)
        return START_STICKY
    }

    override fun onDestroy() {
        on = false; here = null
        SleepFreeze.release(this)
        super.onDestroy()
    }

    private fun note(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, Tx.s(R.string.home_play_freeze), NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(Tx.s(R.string.home_play_freeze)).setContentText(Tx.s(R.string.home_play_freeze_help))
            .setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        private const val CHANNEL = "sleep-pause"
        private const val NOTE = 7312

        /** Started, or about to be. */
        @Volatile var on = false
            private set
        @Volatile private var here: SleepPauseService? = null

        fun start(ctx: Context) {
            on = true
            runCatching { ctx.applicationContext.startForegroundService(Intent(ctx, SleepPauseService::class.java)) }
                .onFailure { on = false; android.util.Log.w("Tandem", "Pause in sleep: ${it.javaClass.simpleName}") }
        }

        fun stop() {
            on = false
            here?.stopSelf()
        }
    }
}
