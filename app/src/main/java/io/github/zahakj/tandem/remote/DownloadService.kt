package io.github.zahakj.tandem.remote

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
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.GetStage
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.FocusMemory
import io.github.zahakj.tandem.ui.Route
import io.github.zahakj.tandem.ui.ShopUi
import io.github.zahakj.tandem.ui.ShopWords
import io.github.zahakj.tandem.ui.Toasts

/**
 * Keeps Tandem going while games come from the PC ([PcGames], [Queue]): a data-sync foreground service with a quiet
 * notification, there only while something is being fetched. It does none of the work itself. When Android ended
 * Tandem in the middle, it is started again and the queue goes on from its file; if Android refuses, the queue goes on
 * when Tandem is next opened.
 */
class DownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        if (runCatching { startForeground(NOTE, note(this)) }.recoverCatching { startForeground(NOTE, note(this), type) }.isFailure) { stopSelf(); return START_NOT_STICKY }
        up = true
        // Done before Android got round to starting it.
        if (intent != null && PcGames.jobs.none { it.open } && !Archiving.busy && !EmulatorGets.busy) { stopSelf(); return START_NOT_STICKY }
        // Started by Android itself, with nothing in memory.
        if (intent == null && !PcGames.revive(this)) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() { up = false; super.onDestroy() }

    /** Android 15 ends a data-sync service after six hours; the queue waits for the next time Tandem is opened. */
    override fun onTimeout(startId: Int) { stopSelf() }

    companion object {
        private const val CHANNEL = "tandem-get"
        private const val NOTE = 7342
        private const val SAID = 7343
        private const val SAID_MS = 6_000L
        @Volatile private var up = false
        private var said = 0L

        fun start(ctx: Context) {
            if (up) return
            runCatching { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) }
                .onFailure { android.util.Log.w("Tandem", "downloads: ${it.javaClass.simpleName}") }
        }

        /** Never before it is up: Android ends an app that stops a service it asked to be in the foreground first. */
        fun stop(ctx: Context) { if (up && !Archiving.busy && !EmulatorGets.busy) runCatching { ctx.stopService(Intent(ctx, DownloadService::class.java)) } }

        /** The list changed: nothing left to do, nothing left to run. */
        internal fun changed(ctx: Context, jobs: List<Job>) { if (up && jobs.none { it.open }) stop(ctx) else if (up) progress(ctx, force = true) }

        /** A game is here, as [g] in the library: Play is right in the message. */
        internal fun landed(ctx: Context, j: Job, g: Game?) =
            say(ctx, j, Tx.s(R.string.shop_ready, j.title), if (g == null) null else Toasts.Action(Tx.s(R.string.menus_game_play)) { Launcher.launch(ctx, g) })

        /** A download stopped: why, and what helps, is on its row. */
        internal fun stopped(ctx: Context, j: Job) =
            say(ctx, j, Tx.s(R.string.shop_stopped, j.title), Toasts.Action(Tx.s(R.string.shop_see_why)) { FocusMemory.remember(Route.Tool(ShopUi.DOWNLOADS).key, j.id); ShopUi.downloads() })

        /** A message in Tandem; with Tandem out of sight (the screens off, a game in front) also a notification that stays. */
        private fun say(ctx: Context, j: Job, text: String, action: Toasts.Action?) = say(ctx, j.key, text, action)

        internal fun say(ctx: Context, key: String, text: String, action: Toasts.Action?) {
            if (!Privacy.canShowKey(key)) return
            Toasts.show(text, SAID_MS, action)
            if (MainActivity.live?.get()?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) == true) return
            runCatching { manager(ctx).notify(SAID, Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome).setContentTitle(text).setContentIntent(open(ctx)).setAutoCancel(true).build()) }
        }

        /** Tandem is in front again: the notification has done its work. */
        internal fun seen(ctx: Context) { runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(SAID) } }

        private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

        private fun manager(ctx: Context): NotificationManager = ctx.getSystemService(NotificationManager::class.java).also {
            it.createNotificationChannel(NotificationChannel(CHANNEL, Tx.s(R.string.shop_note_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        }

        /** The notification's bar, at most once a second. */
        internal fun progress(ctx: Context, force: Boolean = false) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (!up || (!force && now - said < 1_000)) return
            said = now
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTE, note(ctx)) }
        }

        private fun note(ctx: Context): Notification {
            manager(ctx)
            val j = PcGames.jobs.firstOrNull { it.stage == Stage.Running } ?: PcGames.jobs.firstOrNull { it.stage == Stage.Waiting }
            val put = Archiving.jobs.firstOrNull().takeIf { j == null }
            if (put != null) return Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(Tx.s(R.string.archive_note)).setContentText(put.takeIf { Privacy.canShowKey(it.key) }?.title.orEmpty())
                .setProgress(100, (Archiving.progressOf(put) * 100).toInt(), false).setContentIntent(open(ctx)).setOngoing(true).setOnlyAlertOnce(true).build()
            val e = EmulatorGets.jobs.firstOrNull { it.stage == GetStage.Loading }.takeIf { j == null }
            if (e != null) return Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(Tx.s(R.string.getemu_note)).setContentText(EmulatorPicks.load(ctx).app(e.id)?.name.orEmpty())
                .setProgress(100, (EmulatorGets.progressOf(e) * 100).toInt(), false).setContentIntent(open(ctx)).setOngoing(true).setOnlyAlertOnce(true).build()
            // A hidden game's name stays out of the notification while private mode hides it.
            return Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(j?.takeIf(ShopWords::held)?.let(ShopWords::stage) ?: Tx.s(R.string.shop_note_title)).setContentText(j?.takeIf { Privacy.canShowKey(it.key) }?.title.orEmpty())
                .setProgress(100, j?.let { (PcGames.progressOf(it) * 100).toInt() } ?: 0, j == null)
                .setContentIntent(open(ctx)).setOngoing(true).setOnlyAlertOnce(true).build()
        }
    }
}
