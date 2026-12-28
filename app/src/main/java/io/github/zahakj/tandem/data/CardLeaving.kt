package io.github.zahakj.tandem.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import okio.Buffer
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Source
import java.io.File

/**
 * Cards Android is letting go of. It says so first and gives the apps about five seconds; whoever still has a file of the
 * card open after that is closed by it. A home that reads its covers from a slow card always has one open, so nothing
 * more is opened there from the moment it is said: what is in memory still shows, a video or a tune of the card stops.
 */
object CardLeaving {
    /** The tops of the cards being let go of, or out. */
    var tops by mutableStateOf(emptySet<String>())
        private set

    fun leaves(top: String) { tops = tops + top.trimEnd('/') }

    /** Those that can be used (again): put back, or never let go of after all. */
    fun look() { val out = tops.filterNot { ArtHome.inPlace(File(it)) }.toSet(); if (out != tops) tops = out }

    fun has(f: File): Boolean = has(f.path)
    private fun has(path: String): Boolean = tops.let { t -> t.isNotEmpty() && t.any { path.startsWith("$it/") } }

    /** The most of one picture held in memory; a larger one is read as it is decoded. */
    private const val WHOLE = 16L shl 20

    /**
     * Files, but none of a card that is leaving. Asked as each is opened: many pictures wait their turn, asked for long
     * before. One of a card is read whole and closed before anything is decoded, as Android closes an app the moment a
     * card goes with a file of it open. Coil opens it only when its turn to decode has come, so no more are in memory at
     * once than are decoded at once.
     */
    internal val files: FileSystem = object : ForwardingFileSystem(FileSystem.SYSTEM) {
        override fun source(file: Path): Source {
            if (has(file.toString())) throw java.io.IOException("the card is leaving")
            if (ArtHome.volumeOf(file.toString()) == null) return super.source(file)
            val size = metadataOrNull(file)?.size ?: return super.source(file)
            if (size > WHOLE) return super.source(file)
            return Buffer().also { b -> super.source(file).use { from -> while (from.read(b, 1L shl 18) != -1L) if (b.size > WHOLE + (1L shl 18)) throw java.io.IOException("grows as it is read") } }
        }
    }

    /** Pictures from files, opened through [files]. */
    internal object Pictures : Fetcher.Factory<File> {
        override fun create(data: File, options: Options, imageLoader: ImageLoader): Fetcher = object : Fetcher {
            override suspend fun fetch(): FetchResult = SourceResult(
                ImageSource(data.toOkioPath(), files),
                android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(data.extension.lowercase()), DataSource.DISK,
            )
        }
    }
}
