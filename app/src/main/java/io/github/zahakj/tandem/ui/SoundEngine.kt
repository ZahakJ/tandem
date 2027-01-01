package io.github.zahakj.tandem.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import io.github.zahakj.tandem.audio.Fade
import io.github.zahakj.tandem.audio.Over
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
    /** A short tune made ready to ring over the song it was written for; the audio thread picks it up. */
    @Volatile private var tune: Pair<Player, Player>? = null
    /** Good news whose tune isn't made yet: how it is written for a song. */
    @Volatile private var news: ((Song) -> Song?)? = null
    /** How many tunes have rung out, every note of them. */
    @Volatile var rung = 0
        private set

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

    /** Starts (or switches to) [song]. Switching fades the old song out and the new one in. */
    @Synchronized
    fun play(ctx: Context, song: Song) {
        stopping = false
        // The latest wish wins: asking for what is already playing calls off a switch still waiting.
        pending = if (player?.song?.id != song.id) song else null
        if (thread == null) start(outputRate(ctx)) else restart = true
    }

    /**
     * Lays [written]'s short tune for the song that plays over it: the song goes on and only steps back a little
     * ([Over]). While another song is on its way in, the tune waits for that one; a song that changes before the tune
     * has come to its end has it again, in its own key. False when the song has no tune.
     */
    fun over(written: (Song) -> Song?): Boolean {
        if (written(pending ?: player?.song ?: return false) == null) return false
        news = written
        return true
    }

    /** Sets the tune's instruments up on a thread of their own, so the audio thread never waits for them. */
    private fun ready(under: Player, written: (Song) -> Song?) {
        Thread({
            val made = runCatching { written(under.song)?.let { Player(it, under.rate, seed = (System.nanoTime() and 0xFFFF).toInt()) } }.getOrNull()
            // The music may have ended meanwhile: then it is old news, not to ring when the song starts next.
            if (made != null) synchronized(this) { if (thread != null) tune = under to made }
        }, "tandem-tune").start()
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
        val over = Over(rate, FRAMES)
        // How the tune that is being made, or rings, was written.
        var told: ((Song) -> Song?)? = null
        var lastLoop = 0
        var faded = false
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
                        // A tune is news of the moment: it doesn't wait for somebody to turn the sound up.
                        over.clear()
                        tune = null
                        news = null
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
                    if (over.cut) news = told
                    over.clear()
                }
                val p = player ?: break
                val want = if (stopping || resting || pending != null) 0f else volume
                if (pending == null && !stopping) news?.let { news = null; told = it; ready(p, it) }
                tune?.let { (under, made) -> tune = null; if (under === p) over.start(made, Over.lead(p)) else news = told }
                val rings = over.rings
                p.render(buf, FRAMES)
                over.mix(buf, FRAMES)
                if (rings && !over.rings) rung++
                fade.apply(buf, FRAMES, want, if (stopping) fadeOut else FADE_SECONDS, rate)
                track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
                if (p.loops != lastLoop) { lastLoop = p.loops; onLooped?.invoke() }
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
                // What nobody heard by now is old news, unless the music is only starting again.
                if (!restart) { tune = null; news = null }
                // A play() that came in while we were stopping starts a fresh thread.
                if (restart) { restart = false; stopping = false; start(rate) }
            }
        }
    }
}
