package io.github.zahakj.tandem.music

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import io.github.zahakj.tandem.audio.Song
import io.github.zahakj.tandem.ui.SynthEngine
import java.io.File

/** One thing that plays: a song's file, or one of Tandem's own soundtracks, which never ends. */
class Piece(val tune: Tune? = null, val own: Song? = null) {
    val endless: Boolean get() = own != null
    fun same(o: Piece): Boolean = tune?.path == o.tune?.path && own?.id == o.own?.id
}

/** What makes the sound. Main thread only. [Album] says what plays and when; a deck only does it. */
interface Deck {
    interface Heard {
        /** The song ended and the next one, given before, plays on without a gap. */
        fun moved()
        /** The song ended and there was no next one. */
        fun ended()
        /** The song can't be played (its file is gone or damaged). */
        fun failed()
    }

    fun load(now: Piece, next: Piece?, ms: Long)
    /** What follows the song playing: known early, so that there is no gap. */
    fun next(next: Piece?)
    fun run()
    fun pause()
    fun seek(ms: Long)
    fun volume(v: Float)
    /** Stops at the end of this song, though a next one is known. */
    fun stopAtEnd(on: Boolean) {}
    val ms: Long
    /** How long the song is once its file has said so, or 0. */
    val length: Long
    fun release()
}

/** Files, through ExoPlayer: one song and the one after it, whatever the album's length, so a long list costs nothing. */
@OptIn(UnstableApi::class)
class FileDeck(ctx: Context, main: Handler, private val heard: Deck.Heard) : Deck {
    // Sound only: no video, text or picture part is ever made.
    private val exo = ExoPlayer.Builder(ctx, RenderersFactory { h, _, audio, _, _ -> arrayOf<Renderer>(MediaCodecAudioRenderer(ctx, MediaCodecSelector.DEFAULT, h, audio)) })
        .setLooper(main.looper).build().apply {
            // The focus is Tandem's own (ui/Sound.kt). Not to be captured: a clip of a game has the game's sound only.
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_NONE).build(), false,
            )
            addListener(object : Player.Listener {
                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
                    if (currentMediaItemIndex > 0) removeMediaItems(0, currentMediaItemIndex)
                    heard.moved()
                }
                override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) heard.ended() }
                override fun onPlayWhenReadyChanged(on: Boolean, reason: Int) { if (!on && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) heard.ended() }
                override fun onPlayerError(e: PlaybackException) {
                    android.util.Log.w("Tandem", "Music: a song can't be played: ${e.errorCodeName}")
                    heard.failed()
                }
            })
        }

    private fun item(p: Piece) = MediaItem.fromUri(android.net.Uri.fromFile(File(p.tune!!.path)))

    override fun load(now: Piece, next: Piece?, ms: Long) {
        exo.setMediaItems(listOfNotNull(now, next?.takeIf { it.tune != null }).map(::item), 0, ms)
        exo.prepare()
    }

    override fun next(next: Piece?) {
        val at = exo.currentMediaItemIndex
        if (exo.mediaItemCount > at + 1) exo.removeMediaItems(at + 1, exo.mediaItemCount)
        if (next?.tune != null) exo.addMediaItem(item(next))
    }

    override fun run() { exo.playWhenReady = true }
    override fun pause() { exo.playWhenReady = false }
    override fun seek(ms: Long) = exo.seekTo(ms)
    override fun volume(v: Float) { exo.volume = v }
    override fun stopAtEnd(on: Boolean) { exo.pauseAtEndOfMediaItems = on }
    override val ms: Long get() = exo.currentPosition
    override val length: Long get() = exo.duration.takeIf { it != C.TIME_UNSET } ?: 0
    override fun release() = exo.release()
}

/** Tandem's own soundtracks, through the synthesizer that also plays them on the home. They go on until another is picked. */
class OwnDeck(private val ctx: Context) : Deck {
    private var song: Song? = null
    override fun load(now: Piece, next: Piece?, ms: Long) { song = now.own }
    override fun next(next: Piece?) {}
    override fun run() { SynthEngine.onLooped = null; SynthEngine.rest(false); song?.let { SynthEngine.play(ctx, it) } }
    override fun pause() = SynthEngine.stop()
    override fun seek(ms: Long) {}
    override fun volume(v: Float) { SynthEngine.volume = v }
    override val ms: Long get() = 0
    override val length: Long get() = 0
    override fun release() = SynthEngine.stop()
}
