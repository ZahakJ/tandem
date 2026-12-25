package io.github.zahakj.tandem.remote

import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/*
 * Your games on your PC (docs/guide/pc-games.md). Everything the library, the Shop, the queue and the downloads know
 * about where games come from is in this file: a [Source] lists files, gives details and pictures when it has them,
 * and opens a file from any byte. [FolderSource] is a folder shared read-only over WebDAV; [RommSource] is a RomM
 * server. Neither ever changes anything on the PC.
 */

/** One file on the PC. [path] is relative to the shared folder, with "/" and only names [SafePath] accepts. */
data class RemoteFile(
    val path: String,
    /** Bytes, or -1 when the PC didn't say. */
    val size: Long,
    /** When it was last changed or added, in ms; 0 when not known. */
    val modified: Long,
    /** MD5 of the file's own bytes in lowercase hex, when the source knows it. */
    val md5: String? = null,
    /** What the source needs to open it, when that isn't the path (a RomM file's id). */
    val ref: String? = null,
) {
    val name: String get() = path.substringAfterLast('/')
}

/** What a source says about a game, by the path its files are under. All optional. */
data class RemoteDetails(
    val id: String,
    val title: String? = null,
    val summary: String? = null,
    val genres: List<String> = emptyList(),
    val developer: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val players: String? = null,
    /** 0 to 1. */
    val rating: Float? = null,
    /** Where its cover is on the server: a path, never a full address. */
    val art: String? = null,
)

/** Everything a source holds. */
class RemoteListing(
    val files: List<RemoteFile>,
    /** Each folder's time as the source gave it, so the next look can skip folders that didn't change. */
    val folders: Map<String, Long> = emptyMap(),
    /** The text entries of the .m3u playlists found, by path: which discs belong together (Discs.kt). */
    val playlists: Map<String, List<String>> = emptyMap(),
    /** By a file's path, or by the folder a game's files are in. */
    val details: Map<String, RemoteDetails> = emptyMap(),
    /** Files left out because their names can't be kept on this device ([SafePath]). */
    val skipped: Int = 0,
    /** When a file was first seen, for the ones that came after the first look. */
    val added: Map<String, Long> = emptyMap(),
    /** What was found so far; the rest is still being asked for. */
    val partial: Boolean = false,
    /** Files that are only out of reach ([Losses]), and since when. They are among [files]. */
    val away: Map<String, Long> = emptyMap(),
    /** The day each file that isn't there any more was first seen (0: before that was kept), for when it comes back. */
    val gone: Map<String, Long> = emptyMap(),
) {
    fun sameAs(o: RemoteListing): Boolean = files == o.files && away.keys == o.away.keys && playlists == o.playlists && details == o.details && skipped == o.skipped
}

/** What a source says when it is reached: its name and version, and what it can't do. */
data class SourceInfo(val name: String, val version: String? = null)

/** A file being read, from [from]. [validator] is what to send back to go on with the same version of it later. */
class RemoteStream(val stream: InputStream, val from: Long, val total: Long, val validator: String?, private val end: () -> Unit) : Closeable {
    override fun close() = end()
}

interface Source {
    /** Reaches the PC and checks the password or key. Throws [SourceError]. */
    fun check(): SourceInfo

    /**
     * Everything there. [previous] lets it skip what didn't change; [progress] hears how many files were found so far
     * and may throw to stop.
     */
    fun list(previous: RemoteListing?, progress: (Int) -> Unit = {}): RemoteListing = list(previous, {}, progress)

    /** The same; [soFar] is handed what there is already, a few times while the rest comes. A source may never call it. */
    fun list(previous: RemoteListing?, soFar: (RemoteListing) -> Unit, progress: (Int) -> Unit): RemoteListing

    /**
     * Opens [file] from byte [from]. When [validator] no longer matches, or the PC can't start in the middle, the
     * stream starts at 0 ([RemoteStream.from] says).
     */
    fun open(file: RemoteFile, from: Long = 0, validator: String? = null): RemoteStream

    /** A game's cover as [details] name it, at most [max] bytes; null when there is none. */
    fun art(details: RemoteDetails, max: Int): ByteArray? = null

    /** Lets go of connections kept open. */
    fun close() {}
}

/** Why a source couldn't be used. [ui.ShopWords] says each in a sentence that tells what to do. */
class SourceError(
    val kind: Kind, val code: Int = 0, val detail: String? = null, cause: Throwable? = null,
    /** The connection was asked for and nothing said yes or no, as when a firewall drops it. A PC that is off, or has nothing on that port, mostly says so. */
    val silent: Boolean = false,
) :
    IOException("pc games: ${kind.name}" + (if (code != 0) " $code" else ""), cause) {
    enum class Kind {
        /** Nothing answers at that address. */
        Unreachable,
        /** The address isn't one Tandem can use. */
        BadAddress,
        /** Plain http to somewhere that isn't the home network. */
        NotPrivate,
        /** The PC's own certificate isn't known yet; [detail] is its fingerprint. */
        NewCertificate,
        /** The certificate isn't the one accepted before; [detail] is its fingerprint. */
        OtherCertificate,
        /** Wrong name, password or key. */
        Denied,
        /** The key works but may not do this. */
        Scope,
        /** Something else answers there. */
        NotIt,
        /** A RomM older than Tandem can use; [detail] is its version. */
        TooOld,
        /** It sends Tandem to another address. */
        Moved,
        /** The file isn't there any more. */
        Gone,
        /** More than Tandem accepts. */
        TooBig,
        /** An answer that makes no sense, or an error of the server's. */
        Server,
    }

    /** Worth trying again by itself: the PC may just be asleep or the Wi-Fi away for a moment. */
    val passing: Boolean get() = kind == Kind.Unreachable || (kind == Kind.Server && (code == 0 || code >= 500))
}
