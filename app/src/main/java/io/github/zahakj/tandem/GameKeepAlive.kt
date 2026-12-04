package io.github.zahakj.tandem

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder

/**
 * A service that does nothing, for a game to bind to: Peanuts' game process binds it with BIND_AUTO_CREATE |
 * BIND_IMPORTANT (component io.github.zahakj.tandem/io.github.zahakj.tandem.GameKeepAlive), so while the game is the
 * top app (oom_adj 0) Tandem's process is ranked with it. Under memory pressure lmkd then no longer kills Tandem in the
 * middle of a game, and Tandem restarting on the bottom screen can't take the focus from the game (SecondaryHome.handBack).
 *
 * Exported without a permission on purpose: binding it only keeps Tandem alive as long as the binder is. It reads no
 * extras, holds no data and does no work; a plain start stops at once.
 */
class GameKeepAlive : Service() {
    private val binder = Binder()

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
