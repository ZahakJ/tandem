package io.github.zahakj.tandem

import android.app.Service
import android.content.Intent
import android.os.IBinder
import io.github.zahakj.tandem.monitor.GameFeed

/**
 * A service for a game to bind to: Peanuts' game process binds it with BIND_AUTO_CREATE | BIND_IMPORTANT (component
 * io.github.zahakj.tandem/io.github.zahakj.tandem.GameKeepAlive), so while the game is the top app (oom_adj 0)
 * Tandem's process is ranked with it. Under memory pressure lmkd then no longer kills Tandem in the middle of a game,
 * and Tandem restarting on the bottom screen can't take the focus from the game (SecondaryHome.handBack).
 *
 * The binder it hands back also takes the game's frame figures (monitor/GameFeed.kt), so Tandem Monitor times the game
 * without Shizuku. Exported without a permission on purpose: binding only keeps Tandem alive as long as the binder is,
 * and a push is kept under the pushing app's own package, read only for that app. A plain start stops at once.
 */
class GameKeepAlive : Service() {
    private val binder by lazy { GameFeed.Feed(applicationContext) }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
