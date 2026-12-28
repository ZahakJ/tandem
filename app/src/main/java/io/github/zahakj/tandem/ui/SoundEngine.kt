package io.github.zahakj.tandem.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import io.github.zahakj.tandem.audio.Fade
import io.github.zahakj.tandem.audio.Player
import io.github.zahakj.tandem.audio.Song

/**
 * Plays Tandem's synthesized soundtrack on its own audio thread through an [AudioTrack].
 *
 * The thread exists only while music plays: [stop] fades out and then ends the thread and releases the track, so
 * Tandem uses no CPU for music while a game runs. Rendering happens in blocks into preallocated buffers; nothing is
 * allocated per block, so the garbage collector never interrupts the UI because of music. While nobody can hear it
 * ([rest]) the thread sleeps with the song kept where it is.
 */
internal object SynthEngine {
    private const val FRAMES = 1024
    const val FADE_SECONDS = 0.6f
    const val QUICK_SECONDS = 0.15f

    @Volatile private var thread: Thread? = null
    @Volatile private var pending: Song? = null
    @Volatile private var stopping = false
    @Volatile private var restart = false
    /** Wanted volume, 0..1, already including ducking. */
    @Volatile var volume = 0.4f
    @Volatile var player: Player? = null
        private set
    /** Called on the audio thread each time a song has played through once (for shuffle). */
    @Volatile var onLooped: (() -> Unit)? = null
    /** Called on the audio thread once a song that plays only once (a jingle) has rung out. */
    @Volatile var onFinished: (() -> Unit)? = null
    /** How long switching songs takes (each way): [FADE_SECONDS], or [QUICK_SECONDS] for a jingle cutting in. */
    @Volatile private var switchSeconds = FADE_SECONDS

    val running: Boolean get() = thread != null

    private val gate = Object()
    @Volatile private var resting = false
    /** The thread sleeps now: nothing is rendered and the track is paused. */
    @Volatile var asleep = false
        private set

    /** Nobody can hear the music ([on]): it fades out and sleeps. Heard again, it swells back in where it was. */
    fun rest(on: Boolean) { if (resting != on) synchronized(gate) { resting = on; gate.notifyAll() } }

    fun outputRate(ctx: Context): Int =
        (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
            .getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.takeIf { it in 22050..96000 } ?: 48000

    /**
     * Starts (or switches to) [song]. Switching fades the old song out and the new one in; [quick] does it in a blink,
     * for a jingle that has news to tell.
     */
    @Synchronized
    fun play(ctx: Context, song: Song, quick: Boolean = false) {
        stopping = false
        switchSeconds = if (quick) QUICK_SECONDS else FADE_SECONDS
        // The latest wish wins: asking for what is already playing calls off a switch still waiting.
        pending = if (player?.song?.id != song.id) song else null
        if (thread == null) start(outputRate(ctx)) else restart = true
    }

    /** How long the current fade-out takes. */
    @Volatile private var fadeOut = FADE_SECONDS

    /** Fades out over [seconds], then stops the thread and releases the audio track. */
    fun stop(seconds: Float = FADE_SECONDS) { fadeOut = seconds; restart = false; synchronized(gate) { stopping = true; gate.notifyAll() } }

    /** Fills [track] with silence, so that what it still holds plays out rather than being cut; [unless] calls it off. */
    private fun runOut(track: AudioTrack, buf: FloatArray, unless: () -> Boolean) {
        buf.fill(0f)
        var left = track.bufferSizeInFrames
        while (left > 0 && !unless()) {
            val n = minOf(left, FRAMES)
            track.write(buf, 0, n * 2, AudioTrack.WRITE_BLOCKING)
            left -= n
        }
    }

    private fun start(rate: Int) {
        val t = Thread({ run(rate) }, "tandem-music")
        thread = t
        t.start()
    }

    private fun run(rate: Int) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val track = try {
            val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                // Music doesn't need low latency: a deep buffer lets the CPU sleep between blocks.
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
                .setBufferSizeInBytes(maxOf(min, FRAMES * 8 * 4))
                .build()
        } catch (e: Exception) {
            Log.w("Tandem", "Couldn't open audio for music", e)
            thread = null
            return
        }
        val buf = FloatArray(FRAMES * 2)
        val fade = Fade()
        var lastLoop = 0
        var faded = false
        // Frames played since a one-shot song ended; its notes ring on a little before it counts as over.
        var after = 0
        try {
            track.play()
            while (true) {
                if (resting && !stopping && fade.gain <= 0f) {
                    if (player != null) runOut(track, buf) { !resting || stopping }
                    if (resting && !stopping) {
                        track.pause()
                        track.flush()
                        synchronized(gate) {
                            asleep = true
                            while (resting && !stopping) gate.wait()
                            asleep = false
                        }
                        // Stopped in its sleep: there is nothing left to play out.
                        if (stopping) break
                        track.play()
                    }
                }
                val next = pending
                if (next != null && (player == null || fade.gain <= 0f)) {
                    pending = null
                    player = Player(next, rate, seed = (System.nanoTime() and 0xFFFF).toInt())
                    lastLoop = 0
                    after = 0
                }
                val p = player ?: break
                val want = if (stopping || resting || pending != null) 0f else volume
                p.render(buf, FRAMES)
                fade.apply(buf, FRAMES, want, if (stopping) fadeOut else switchSeconds, rate)
                track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
                if (p.loops != lastLoop) { lastLoop = p.loops; onLooped?.invoke() }
                if (p.finished && after >= 0) { after += FRAMES; if (after >= rate) { after = -1; onFinished?.invoke() } }
                if (stopping && fade.gain <= 0f) { faded = true; break }
            }
            // The end of the fade is still in the track's buffer.
            if (faded) runOut(track, buf) { restart }
        } catch (e: Exception) {
            Log.w("Tandem", "Music stopped", e)
        } finally {
            asleep = false
            runCatching { track.pause(); track.flush() }
            track.release()
            synchronized(this) {
                thread = null
                // A play() that came in while we were stopping starts a fresh thread.
                if (restart) { restart = false; stopping = false; start(rate) }
            }
        }
    }
}
