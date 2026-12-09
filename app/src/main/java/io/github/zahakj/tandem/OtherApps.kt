package io.github.zahakj.tandem

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * "Other app…": a game, or a whole system, can play in any installed app, not only in the emulators platforms.json
 * names: a port of the game, or an emulator Tandem doesn't know. The choice is kept where an emulator's is (the
 * game's meta.emulator, the system's SystemPrefs player) as "app:<package>", so a Tandem without this finds no
 * player by that name and falls back to the default.
 *
 * The chosen app joins the system's players as one more [LaunchSpec] ([spec]), so the order, the default and
 * everything that asks which app plays a game treat it as any emulator. When the game starts, the app gets the
 * game's file if it says it opens files (an ACTION_VIEW filter, [viewer]); otherwise it opens from its icon, as a
 * port brings its own data.
 */
object OtherApps {
    /** The [LaunchSpec.origin] of a player made from an app the user picked. */
    const val ORIGIN = "other-app"
    private const val PREFIX = "app:"
    private const val BYTES = "application/octet-stream"

    private var app: Context? = null
    private val labels = ConcurrentHashMap<String, String>()
    private val opens = ConcurrentHashMap<String, Boolean>()

    fun init(ctx: Context) { if (app == null) app = ctx.applicationContext }

    /** The value kept for [pkg]. */
    fun id(pkg: String): String = PREFIX + pkg

    /** The package [choice] names, or null when it is an emulator's name (or nothing). */
    fun packageOf(choice: String?): String? = choice?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.trim()?.takeIf { it.isNotEmpty() }

    fun isOther(spec: LaunchSpec): Boolean = spec.origin == ORIGIN

    /** The player for [pkg]. Its component is the bare package: [Launcher] builds its intent, not [LaunchIntents]. */
    fun spec(pkg: String): LaunchSpec = LaunchSpec(id(pkg), pkg, null, "none", emptyMap(), origin = ORIGIN)

    /**
     * [players] with the app [choice] names added at the end, when it names one that is [installed] and not already
     * there. Anything else (an emulator's name, nothing, an app since removed) leaves [players] as they are.
     */
    fun with(players: List<LaunchSpec>, choice: String?, installed: (String) -> Boolean = Emulators::isInstalled): List<LaunchSpec> {
        val pkg = packageOf(choice) ?: return players
        if (!installed(pkg) || players.any { it.name == choice }) return players
        return players + spec(pkg)
    }

    /** [pkg]'s name as its icon shows it; the package itself when it can't be read (or in tests). */
    fun label(pkg: String): String = labels[pkg] ?: run {
        val pm = app?.packageManager ?: return pkg
        val name = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return pkg
        labels[pkg] = name
        name
    }

    /** Remembers [pkg]'s [name] when the app list already read it, so showing it never asks the package manager. */
    fun know(pkg: String, name: String) { if (name.isNotBlank()) labels[pkg] = name }

    /** Whether [pkg] opens [game]'s file when it starts, for the picker's description. Kept per app and extension. */
    fun takesFile(pkg: String, game: Game): Boolean {
        val ctx = app ?: return false
        return opens.getOrPut("$pkg|${game.file.extension.lowercase()}") {
            viewer(ctx.packageManager, pkg, Launcher.documentUri(ctx, game.file) ?: Uri.fromFile(game.file), game.file) != null
        }
    }

    /**
     * The intent that starts [pkg] for [file]: the file handed over with ACTION_VIEW when the app opens it at [uri],
     * else the app's own launcher entry. Null when the app has neither (it was removed).
     */
    fun intent(ctx: Context, pkg: String, uri: Uri, file: File): Intent? {
        val pm = ctx.packageManager
        viewer(pm, pkg, uri, file)?.let { (component, type) ->
            return Intent(Intent.ACTION_VIEW).setComponent(component).apply { if (type == null) data = uri else setDataAndType(uri, type) }
        }
        return pm.getLaunchIntentForPackage(pkg) ?: pm.getLeanbackLaunchIntentForPackage(pkg)
    }

    /**
     * The activity of [pkg] that opens [uri] and the MIME type to send it with, or null when the app opens no such file.
     * Apps declare files by the file's own type, by any bytes with a name pattern, or by a scheme with no type. An app
     * that only names a type of its own (a DS ROM) is never asked with any type: it would answer for a file it doesn't
     * open (a 3DS game), which it then refuses.
     */
    private fun viewer(pm: PackageManager, pkg: String, uri: Uri, file: File): Pair<ComponentName, String?>? {
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
        for (type in listOf(mime, BYTES, null).distinct()) {
            val probe = Intent(Intent.ACTION_VIEW).setPackage(pkg).apply { if (type == null) data = uri else setDataAndType(uri, type) }
            val hit = runCatching { pm.queryIntentActivities(probe, 0) }.getOrNull()?.firstOrNull() ?: continue
            return ComponentName(hit.activityInfo.packageName, hit.activityInfo.name) to type
        }
        return null
    }
}
