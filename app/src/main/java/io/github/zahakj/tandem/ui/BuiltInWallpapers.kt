package io.github.zahakj.tandem.ui

import android.content.Context
import android.util.Log
import java.io.File

/**
 * The pictures a built-in theme brings for the two screens. They ship in the app (assets/wallpapers) and are used as
 * files, like a theme pack's, so everything that shows, frames or fades a wallpaper treats them alike. Copied out
 * once, to a folder that is in no backup; a missing or cut-off copy is simply made again.
 */
internal object BuiltInWallpapers {
    private val names = listOf("coral-top", "coral-bottom")

    @Volatile private var dir: File? = null

    /** At start, before anything is drawn: finds the pictures, and copies them out if they aren't there whole. */
    fun init(ctx: Context) {
        val to = File(ctx.noBackupFilesDir, "wallpapers")
        val all = names.map { copy(ctx, it, to) }
        if (all.all { it }) dir = to
    }

    /** The picture [name], or null (a drawn backdrop then stands in). */
    fun file(name: String): File? = dir?.let { File(it, "$name.webp") }

    private fun copy(ctx: Context, name: String, to: File): Boolean = runCatching {
        // An asset says its whole length up front: nothing is read when the copy is there.
        val size = ctx.assets.open("wallpapers/$name.webp").use { it.available().toLong() }
        val out = File(to, "$name.webp")
        if (out.length() == size) return true
        to.mkdirs()
        val part = File(to, "$name.part")
        ctx.assets.open("wallpapers/$name.webp").use { i -> part.outputStream().use { i.copyTo(it) } }
        part.renameTo(out)
    }.onFailure { Log.w("Tandem", "Couldn't bring out the wallpaper $name", it) }.getOrDefault(false)
}
