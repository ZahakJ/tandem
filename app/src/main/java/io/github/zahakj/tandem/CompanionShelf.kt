package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.ui.Dock

/**
 * The companion's app row: the few Android apps the player wants beside a game (a browser, Discord), opened on the
 * bottom screen. Chosen in the companion (Y on the row, or Y on an app in All apps) and in Settings › Two screens ›
 * While playing; until then a starting set: the browser and Discord, when installed. Kept short on purpose ([MAX]):
 * every other app is one press away in All apps. The rules are plain functions (CompanionShelfTest).
 */
object CompanionShelf {
    /** The most apps the row holds: one line of the companion's grid with All apps and Choose. */
    const val MAX = 3

    const val DISCORD = "com.discord"

    /** The starting row: the browser, then Discord when it is installed. */
    fun defaults(browser: String?, installed: (String) -> Boolean): List<String> =
        listOfNotNull(browser?.takeIf { it.isNotBlank() && it != "android" }, DISCORD.takeIf(installed)).distinct()

    /** The row with [pkg] added at the end or taken out; null when it is full and [pkg] isn't on it. */
    fun toggle(row: List<String>, pkg: String): List<String>? = when {
        pkg in row -> row - pkg
        row.size >= MAX -> null
        else -> row + pkg
    }

    /** The row now: the player's choice, else the starting set; apps no longer installed drop out. Blocking (PackageManager). */
    fun apps(ctx: Context): List<String> {
        val chosen = HomeStore.settings.companionApps ?: defaults(browser(ctx)) { installed(ctx, it) }
        return chosen.filter { !it.startsWith("tandem:") && Dock.launchIntent(ctx, it) != null }
    }

    /** Adds or removes [pkg] (from the companion or Settings). False when the row is full. */
    fun toggle(ctx: Context, pkg: String): Boolean {
        val next = toggle(apps(ctx), pkg) ?: return false
        HomeStore.updateSettings { it.copy(companionApps = next) }
        return true
    }

    /** The browser web links open in, or the first that can. */
    fun browser(ctx: Context): String? {
        val pm = ctx.packageManager
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org"))
        return pm.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }
            ?: pm.queryIntentActivities(web, 0).firstOrNull()?.activityInfo?.packageName
    }

    private fun installed(ctx: Context, pkg: String): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
}
