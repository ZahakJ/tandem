package io.github.zahakj.tandem.ui

import android.content.Intent
import io.github.zahakj.tandem.BatteryState
import io.github.zahakj.tandem.DeviceInfo
import io.github.zahakj.tandem.PrivateMode
import io.github.zahakj.tandem.Screensaver
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store

/** The screensaver tried by hand: `do` "saver" with `what`. */
internal object SaverTrial {
    fun act(intent: Intent): String {
        when (val what = intent.getStringExtra("what")) {
            // Over whatever shows.
            "now" -> Screensaver.start()
            // The one named `id`, at `hour` (a decimal; left out, the time it is).
            "style" -> {
                HomeStore.updateSettings { it.copy(saver = intent.getStringExtra("id") ?: it.saver) }
                val hour = intent.getFloatExtra("hour", -1f)
                if (hour >= 0f) {
                    val at = java.util.GregorianCalendar(2026, java.util.Calendar.DECEMBER, 20, hour.toInt(), (hour % 1 * 60).toInt()).timeInMillis - android.os.SystemClock.elapsedRealtime()
                    WallClock.now = { at + android.os.SystemClock.elapsedRealtime() }
                }
            }
            // After two minutes, its shortest.
            "on" -> HomeStore.updateSettings { it.copy(screensaverMinutes = 2) }
            "pin" -> PrivateMode.turnOn()
            // Tandem's own Reduce motion.
            "still" -> Store.updateSettings { it.copy(reduceMotion = true) }
            "notes" -> Nav.goNow(Route.Tool("notes"))
            // A battery at `level` that isn't charging; without it the device's own.
            "battery" -> DeviceInfo.pretend = intent.getIntExtra("level", -1).takeIf { it >= 0 }
                ?.let { BatteryState(it, charging = false, full = false, plugged = false, tempC = null, minutesLeft = null) }
            else -> error("the screensaver: do what? $what")
        }
        return "ok"
    }
}
