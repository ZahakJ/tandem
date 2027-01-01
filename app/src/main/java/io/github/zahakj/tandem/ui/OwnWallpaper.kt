package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream


/*
 * A wallpaper of your own: a picture, a GIF or a video chosen in the picture browser (or the Files app, or Photos) is
 * copied into ROMs/tandem/wallpapers, where the wallpaper rows list it, and put on one screen. Only kinds Tandem can
 * show are offered or taken (the ones wallpaperFiles lists). The copy goes through a hidden part file beside its
 * place, so a copy that fails leaves nothing behind.
 */

/** What a copy came to. */
internal sealed class WallpaperCopy {
    class Done(val file: File) : WallpaperCopy()
    /** A kind of file Tandem can't show as a wallpaper. */
    object Unplayable : WallpaperCopy()
    /** The storage has no room for it. */
    object NoRoom : WallpaperCopy()
    object Failed : WallpaperCopy()
}

internal object OwnWallpaper {
    /** The kinds a wallpaper can be: the ones the wallpaper rows list and play. */
    val extensions: Set<String> get() = ThemePacks.imageExtensions + ThemePacks.videoExtensions

    /** Room kept free past the file itself. */
    const val SPARE = 16L * 1024 * 1024

    /** From this size up, a toast says the copy has begun. */
    const val LARGE = 24L * 1024 * 1024

    /**
     * The name [name] is kept under: unsafe characters out, and an extension Tandem can show. A name with none (or
     * another) takes the one its [mime] type stands for; null when neither is a kind Tandem can show.
     */
    fun safeName(name: String, mime: String?, extensionOf: (String) -> String? = { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }): String? {
        val safe = name.replace(Regex("""[\\/:*?"<>|]"""), "_").trimStart('.').ifEmpty { "wallpaper" }
        if (safe.substringAfterLast('.', "").lowercase() in extensions) return safe
        val ext = mime?.let(extensionOf)?.lowercase()?.takeIf { it in extensions } ?: return null
        return "$safe.$ext"
    }

    /** A free place for [name] in [dir]: a number is added when the name is taken. */
    fun place(dir: File, name: String): File {
        var out = File(dir, name)
        var n = 2
        while (out.exists()) { out = File(dir, "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.')}"); n++ }
        return out
    }

    /**
     * Copies what [open] gives into [dir] as [name], a buffer at a time. [size] is its length when known (null when
     * not) and [free] the room in [dir]. Blocking. Nothing is left in [dir] unless the whole file arrived.
     */
    fun copy(dir: File, name: String, size: Long?, free: () -> Long, open: () -> InputStream?): WallpaperCopy {
        dir.mkdirs()
        if (size != null && size + SPARE > free()) return WallpaperCopy.NoRoom
        val out = place(dir, name)
        val part = File(dir, ".${out.name}.part")
        return try {
            val input = open() ?: return WallpaperCopy.Failed
            input.use { i -> part.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
            if (size != null && part.length() != size) throw java.io.IOException("short copy")
            if (!part.renameTo(out)) throw java.io.IOException("no rename")
            WallpaperCopy.Done(out)
        } catch (e: Exception) {
            part.delete()
            // A full disk shows as a write that fails: told apart by the room left.
            if (free() < SPARE) WallpaperCopy.NoRoom else WallpaperCopy.Failed
        }
    }

    /** [uri]'s name and length, as far as its provider tells. */
    fun facts(ctx: Context, uri: Uri): Pair<String?, Long?> {
        if (uri.scheme == "file") return uri.path?.let { File(it) }.let { it?.name to it?.length()?.takeIf { n -> n > 0 } }
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst()) null else c.getString(0) to (if (c.isNull(1)) null else c.getLong(1).takeIf { it > 0 })
            }
        }.getOrNull() ?: (null to null)
    }

    /** Copies [uri] into the wallpapers folder. Blocking: call off the main thread. [began] hears of a large one. */
    fun copy(ctx: Context, uri: Uri, began: (String) -> Unit = {}): WallpaperCopy {
        val (given, size) = facts(ctx, uri)
        val mime = if (uri.scheme == "file") null else runCatching { ctx.contentResolver.getType(uri) }.getOrNull()
        val name = safeName(given ?: "wallpaper", mime) ?: return WallpaperCopy.Unplayable
        if (size != null && size >= LARGE) began(name)
        return copy(wallpaperDir, name, size, free = { wallpaperDir.usableSpace }) { ctx.contentResolver.openInputStream(uri) }
    }

    /**
     * [file] is a picture that moves: a GIF, or a WebP with its animation flag set. (A GIF of one frame is found
     * out when it is read, and shown as the picture it is.)
     */
    fun moves(file: File): Boolean = when (file.extension.lowercase()) {
        "gif" -> true
        "webp" -> runCatching {
            file.inputStream().use { s ->
                val h = ByteArray(21)
                s.read(h) == 21 && String(h, 12, 4, Charsets.US_ASCII) == "VP8X" && (h[20].toInt() and 0x02) != 0
            }
        }.getOrDefault(false)
        else -> false
    }
}

/** [uri] copied into the wallpapers folder, for a picture Tandem made itself (a capture). Blocking; throws when it can't. */
internal fun copyWallpaper(ctx: Context, uri: Uri): File =
    (OwnWallpaper.copy(ctx, uri) as? WallpaperCopy.Done)?.file ?: throw java.io.IOException("not copied")

/** Wallpaper › Your own picture or video…: the browser offers what Tandem can show, and the choice goes on [slot] at once. */
fun pickWallpaper(ctx: Context, slot: ScreenSlot) = PictureAsk.choose(Tx.s(R.string.look_wall_own_title), wallpaper = true) { uri ->
    val app = ctx.applicationContext
    kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
        val made = withContext(Dispatchers.IO) {
            OwnWallpaper.copy(app, uri) { name -> launch(Dispatchers.Main) { Toasts.show(Tx.s(R.string.look_wall_own_copying, name)) } }
        }
        when (made) {
            is WallpaperCopy.Done -> {
                Facts.refresh(app)
                val key = "file:${made.file.path}"
                updateLook { if (slot == ScreenSlot.Top) it.copy(wallTop = key) else it.copy(wallBottom = key) }
                Toasts.show(Tx.s(R.string.look_wall_own_done, made.file.name))
            }
            else -> {
                Toasts.show(Tx.s(when (made) {
                    WallpaperCopy.Unplayable -> R.string.look_wall_own_type
                    WallpaperCopy.NoRoom -> R.string.look_wall_own_room
                    else -> R.string.look_wall_own_failed
                }))
                Sounds.error()
            }
        }
    }
}

/**
 * A GIF (or animated WebP) as a wallpaper, cropped to fill. It is read a frame at a time by Android's own decoder, at
 * most at the screen's size, and stands still while [paused]; hidden, nothing draws it and it waits. Either way it goes
 * on from the frame it was at ([MovingView]). Nothing is drawn until it is read, nor for a file of one frame: the
 * caller keeps the plain picture underneath.
 */
@Composable
internal fun MovingPicture(file: File, paused: Boolean, modifier: Modifier = Modifier, frame: io.github.zahakj.tandem.data.ArtFrame? = null) {
    val moving by produceState<AnimatedImageDrawable?>(null, file) { value = withContext(Dispatchers.IO) { readMoving(file) } }
    val d = moving ?: return
    val view = remember(d) { arrayOfNulls<MovingView>(1) }
    DisposableEffect(d) { onDispose { MovingPictures.rest(d) } }
    LaunchedEffect(d, paused) {
        if (!paused) { view[0]?.held = null; MovingPictures.play(d) }
        else if (d.isRunning) {
            // Not in the first moments of what comes over it: taking the picture would cost that a frame.
            delay(HOLD_AFTER_MS)
            val still = MovingPictures.still(d)
            if (still != null) view[0]?.held = still else MovingPictures.rest(d)
        }
    }
    key(d) {
        AndroidView(
            factory = { c -> MovingView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageDrawable(d); view[0] = this } },
            modifier = modifier,
            update = { v -> v.place(d, frame) },
        )
    }
}

/** How long a moving picture still moves under what comes over it. */
internal const val HOLD_AFTER_MS = 450L

/**
 * Shows a moving picture, or, while there is one, the picture [held] of the frame it was at. Android starts a stopped GIF
 * from its first frame, so it is never stopped here: one that nothing draws doesn't go on, and costs nothing.
 */
internal class MovingView(context: Context) : ImageView(context) {
    var held: Bitmap? = null
        set(value) { if (field !== value) { field = value; invalidate() } }
    private val all = android.graphics.Rect()

    override fun onDraw(canvas: android.graphics.Canvas) {
        val still = held ?: return super.onDraw(canvas)
        val d = drawable ?: return
        all.set(0, 0, d.intrinsicWidth, d.intrinsicHeight)
        canvas.save()
        canvas.concat(imageMatrix)
        canvas.drawBitmap(still, null, all, null)
        canvas.restore()
    }
}

/** [d] through [frame] (the still under it is drawn the same way), or cropped to fill. */
private fun ImageView.place(d: AnimatedImageDrawable, frame: io.github.zahakj.tandem.data.ArtFrame?) {
    if (frame == null) { scaleType = ImageView.ScaleType.CENTER_CROP; setTag(null); return }
    if (tag == frame) return
    tag = frame
    fun lay() {
        val f = tag as? io.github.zahakj.tandem.data.ArtFrame ?: return
        if (width <= 0 || height <= 0) return
        val p = io.github.zahakj.tandem.data.Framing.place(f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat(), width.toFloat(), height.toFloat())
        scaleType = ImageView.ScaleType.MATRIX
        imageMatrix = android.graphics.Matrix().apply { setScale(p.width / d.intrinsicWidth, p.height / d.intrinsicHeight); postTranslate(p.left, p.top) }
    }
    lay()
    addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) lay() }
}

/** [file] as a drawable that plays its frames in a loop; null for one frame, or a file that can't be read. Blocking. */
internal fun readMoving(file: File): AnimatedImageDrawable? = runCatching {
    (ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { d, info, _ ->
        val w = info.size.width; val h = info.size.height
        val k = maxOf(w, h) / MAX_SIDE.toFloat()
        if (k > 1f) d.setTargetSize((w / k).toInt().coerceAtLeast(1), (h / k).toInt().coerceAtLeast(1))
    } as? AnimatedImageDrawable)?.apply { repeatCount = AnimatedImageDrawable.REPEAT_INFINITE }
}.getOrNull()

/** The longest side a moving picture is read at. */
private const val MAX_SIDE = 1920
