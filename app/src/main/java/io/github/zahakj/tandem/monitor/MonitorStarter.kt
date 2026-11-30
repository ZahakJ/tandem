package io.github.zahakj.tandem.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Starts Tandem's panel service when the handheld boots and after Tandem is updated, so the middle button works before
 * Tandem is ever opened. It runs in the monitor's own process (the manifest says so): Tandem's process isn't started
 * for it. Nothing happens when the middle button is AYN's.
 *
 * Boot: LOCKED_BOOT_COMPLETED comes before the first unlock, when Tandem's files can't be read yet; the panel then
 * waits for BOOT_COMPLETED, which follows the unlock (at once on a handheld without a screen lock).
 */
class MonitorStarter : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> MonitorService.start(ctx)
        }
    }
}
