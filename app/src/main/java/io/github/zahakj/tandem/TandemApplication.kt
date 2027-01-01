package io.github.zahakj.tandem

import android.app.Application

/**
 * Tandem's process. Only what every part of it needs before anything shows: the language (Tx.kt) and the calendar
 * (Dates.kt), so a service, a receiver or the screensaver started on its own speaks it too. Everything else stays
 * in the activities. Tandem Monitor's own process (`:monitor`, monitor/MonitorService.kt) starts here too and needs
 * no more than that; Tandem's own process also links to it (MonitorLink).
 */
class TandemApplication : Application() {
    override fun startActivity(intent: android.content.Intent?) { if (!ShutDoor.stops(intent)) super.startActivity(intent) }
    override fun startActivity(intent: android.content.Intent?, options: android.os.Bundle?) { if (!ShutDoor.stops(intent)) super.startActivity(intent, options) }

    override fun onCreate() {
        super.onCreate()
        val main = getProcessName() == packageName
        // First of all, so a start that goes wrong is noted too.
        Crashes.watch(this, main)
        Lang.init(this)
        Dates.init(this)
        io.github.zahakj.tandem.data.SecretSeal.init(this)
        // Whatever starts first, a save reads what is kept before it writes (data/Stores.kt).
        if (main) io.github.zahakj.tandem.data.Stores.app = this
        // Made here, before anything is drawn: made by the library scan while the first screen is being composed, its state is too new for that screen to read.
        if (main) io.github.zahakj.tandem.data.Taking.make()
        if (main) io.github.zahakj.tandem.ui.BuiltInWallpapers.init(this)
        // Shizuku's binder reaches the process holding its provider (this one); with this, that process passes it on
        // to `:monitor` as soon as it has it (ShizukuPeers covers the other way round).
        runCatching { rikka.shizuku.ShizukuProvider.enableMultiProcessSupport(main) }
        if (main) io.github.zahakj.tandem.monitor.MonitorLink.init(this)
        // The handheld's own device access, back by itself where the player turned it on (access/Access.kt).
        if (main) io.github.zahakj.tandem.access.Access.init(this)
        // A game an earlier process left paused goes on (SleepFreeze.kt).
        if (main) SleepFreeze.start(this)
        // And a game whose sound was turned down gets it back.
        if (main) GameSound.start(this)
        // AYN's panel left switched off when Tandem may not keep it so (issue #73): back on as soon as Shizuku is up.
        // Shizuku hands its binder to this process when it starts, even with Tandem closed, so a player who never opens
        // Tandem gets AYN's panel back too.
        if (main) io.github.zahakj.tandem.monitor.AynPanel.watchShizuku(this)
        if (main) SelfCompile.schedule(this)
    }
}
