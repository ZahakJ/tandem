package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import io.github.zahakj.tandem.bottom.BottomIds
import java.io.File

/** Pictures of the player's own for the bottom screen, kept small in Tandem's files: a still as WebP, a GIF as it came. */
internal object BottomPictures {
    /** The longest side a still is kept at: the bottom screen's own. */
    const val SIDE = 1280
    /** The longest side a GIF is read at, and the largest file taken. */
    const val GIF_SIDE = 320
    const val GIF_BYTES = 8L * 1024 * 1024
    /** The longest a GIF may run. */
    const val GIF_SECONDS = 8f

    /** GIFs moving right now, on any page. */
    val playing = java.util.concurrent.atomic.AtomicInteger(0)

    /** A GIF moves while the game keeps its pace ([smooth]) and the companion is [awake]: bright, in front, not covered. */
    fun plays(smooth: Boolean, awake: Boolean): Boolean = smooth && awake

    /** How long the GIF in [b] runs, from its own frame delays; null when it is no GIF that can be walked. */
    fun gifSeconds(b: ByteArray): Float? {
        fun u(i: Int) = b[i].toInt() and 0xFF
        if (b.size < 14) return null
        val head = String(b, 0, 6, Charsets.US_ASCII)
        if (head != "GIF87a" && head != "GIF89a") return null
        var i = 13
        if (u(10) and 0x80 != 0) i += 3 * (1 shl ((u(10) and 7) + 1))
        var hundredths = 0L
        // What the next picture is given; ten where nothing is said, as GifFrames has it.
        var next = 10
        fun blocks() { while (i < b.size) { val n = u(i); i += 1 + n; if (n == 0) break } }
        while (i < b.size) {
            when (u(i)) {
                0x21 -> {
                    if (i + 1 >= b.size) return null
                    val label = u(i + 1)
                    i += 2
                    // A delay under two hundredths is shown as ten, as browsers and Android do.
                    if (label == 0xF9 && i + 3 < b.size) { val d = u(i + 2) or (u(i + 3) shl 8); next = if (d < 2) 10 else d }
                    blocks()
                }
                0x2C -> {
                    if (i + 9 >= b.size) return null
                    val flags = u(i + 9)
                    hundredths += next; next = 10
                    i += 10
                    if (flags and 0x80 != 0) i += 3 * (1 shl ((flags and 7) + 1))
                    i += 1
                    blocks()
                }
                0x3B -> return hundredths / 100f
                else -> return null
            }
        }
        return hundredths / 100f
    }

    /**
     * Takes away Tandem's own copies named in [brought] (pictures brought in while arranging) that nothing in [used]
     * refers to any more. Only files in [dir], Tandem's own folder; how many went.
     */
    fun sweep(dir: File, brought: Set<String>, used: Set<String>): Int =
        dir.listFiles().orEmpty().count { f -> f.isFile && f.nameWithoutExtension in brought && f.nameWithoutExtension !in used && f.delete() }

    fun folder(ctx: Context): File = dir(ctx)

    private fun dir(ctx: Context) = File(ctx.filesDir, "bottom/pictures")

    /** Pictures of a file somebody shared while it is looked at, by their new ids (see BottomStore.guests). */
    @Volatile var guests: Map<String, File> = emptyMap()

    fun file(ctx: Context, id: String, gif: Boolean): File? = if (!BottomIds.fileSafe(id)) null else guests[id] ?: own(ctx, id, gif)

    /** Where the picture [id] is kept. */
    fun own(ctx: Context, id: String, gif: Boolean): File = File(dir(ctx), id + if (gif) ".gif" else ".webp")

    /** Brings the picture at [uri] in. Its id, or null when it is not a picture (not a GIF, or one over the limit, when [gif]). Off the main thread. */
    fun take(ctx: Context, uri: Uri, gif: Boolean): String? = runCatching {
        val id = "p" + BottomIds.newPieceId()
        val to = own(ctx, id, gif)
        dir(ctx).mkdirs()
        val part = File(to.path + ".part")
        val ok = if (gif) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { s ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (out.size() <= GIF_BYTES) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                out.toByteArray()
            } ?: return null
            val head = String(bytes, 0, minOf(6, bytes.size), Charsets.US_ASCII)
            val runs = gifSeconds(bytes)
            if (bytes.size > GIF_BYTES || (head != "GIF87a" && head != "GIF89a") || runs == null || runs > GIF_SECONDS + 0.05f) false
            else { part.writeBytes(bytes); true }
        } else {
            val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val k = SIDE / maxOf(info.size.width, info.size.height).toFloat()
                if (k < 1f) d.setTargetSize(maxOf(1, (info.size.width * k).toInt()), maxOf(1, (info.size.height * k).toInt()))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            part.outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
        }
        if (ok && part.renameTo(to)) id else { part.delete(); null }
    }.getOrNull()
}
