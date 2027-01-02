package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.annotation.StringRes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Access.Way
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.whatsnew.GAME_VOLUME
import io.github.zahakj.tandem.ui.whatsnew.Tint
import java.io.File

/** One thing device access is good for, as setup and What's new show it. What each way gives is in docs/guide/resume.md. */
internal enum class AccessWin(val glyph: Glyph, val tint: Tint, @StringRes val words: Int) {
    Pause(Glyph.Pause, Tint.Mint, R.string.settings_access_win_pause),
    /** Shizuku's: pausing in sleep takes the handheld's own. */
    Resume(Glyph.Resume, Tint.Mint, R.string.settings_access_win_resume),
    Capture(Glyph.Image, Tint.Sky, R.string.settings_access_win_capture),
    Volume(Glyph.Headphones, Tint.Lavender, R.string.settings_access_win_volume),
    Wireless(Glyph.Wifi, Tint.Peach, R.string.settings_access_win_wireless),
    Speed(Glyph.Gauge, Tint.Butter, R.string.settings_access_win_speed),
    Restart(Glyph.Refresh, Tint.Mint, R.string.settings_access_win_restart),
    Sleep(Glyph.Moon, Tint.Sky, R.string.home_play_freeze);

    companion object {
        /** What a new player gets. [own]: with the handheld's own access, else Shizuku's. [ayn]: a handheld with AYN's performance modes. */
        fun of(own: Boolean, ayn: Boolean, volume: Boolean = GAME_VOLUME): List<AccessWin> =
            listOfNotNull(if (own) Pause else Resume, Capture, Volume.takeIf { own && volume }, Wireless, Speed.takeIf { ayn })

        /** What somebody who has Shizuku gets on top with the handheld's own. */
        fun over(volume: Boolean = GAME_VOLUME): List<AccessWin> = listOfNotNull(Restart, Volume.takeIf { volume }, Sleep)
    }
}

/**
 * That this handheld has an access of its own, for somebody who uses Shizuku on it and was never asked: the last slide of
 * What's new says so, once. Whoever chose in Settings or answered setup has seen both and is not told.
 */
internal object AccessOffer {
    /** Stands in for it in tests. */
    internal var shizuku: () -> Boolean = Shell::shizuku

    /** [own]: the handheld has it. [way]: what the player chose, null before any choice. */
    fun due(own: Boolean, shizuku: Boolean, way: Way?, told: Boolean): Boolean = own && shizuku && way == null && !told

    fun due(ctx: Context): Boolean = due(Handheld.offered == true, shizuku(), Access.way(ctx), told(ctx))

    /** In the settings it comes along to another handheld and out of a backup; the file outlasts a backup from before it was told. */
    fun told(ctx: Context): Boolean = Store.allSettings.accessTold || mark(ctx).isFile

    fun done(ctx: Context) {
        if (!Store.allSettings.accessTold) Store.updateSettings { it.copy(accessTold = true) }
        runCatching { mark(ctx).createNewFile() }
    }

    private fun mark(ctx: Context) = File(ctx.applicationContext.noBackupFilesDir, "access-told")

    /**
     * Where the game's volume would stand beside the music: whether a row there says what it needs. [can]: it can be set.
     * [trouble]: the handheld's own was chosen and didn't start, which the row then says.
     */
    fun volume(own: Boolean, way: Way?, can: Boolean, trouble: Boolean = false, on: Boolean = GAME_VOLUME): Boolean = on && own && !can && (way != Way.Handheld || trouble)

    fun volume(ctx: Context, can: Boolean): Boolean {
        ShizukuWatch.version
        return Access.leaving == null && volume(Handheld.offered == true, Access.way(ctx), can, trouble(Handheld.state) != null)
    }
}
