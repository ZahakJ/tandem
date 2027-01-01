package io.github.zahakj.tandem.audio

import io.github.zahakj.tandem.R

/**
 * Passby, the short tune for good news: new games found, an achievement, somebody you bump into. It is laid over the
 * soundtrack that plays ([Over]) and belongs to it: in its key, on its beat, and with its own instrument on the last
 * note. Written here and played by Tandem's own synthesizer, like [Air] and [Plaza].
 *
 * A nylon guitar strums twice, softly, and a muted kalimba skips up between the two and settles; the soundtrack's own
 * voice joins on the last note, over a pad that swells with them. It never uses the fourth or the seventh, and the
 * keynote only as the low floor, so it sits well on whichever chord the soundtrack has come to.
 */
object GoodNews {
    /** The keynote of [song], 0 for C up to 11: every soundtrack begins on its home chord. */
    fun key(song: Song): Int = Theory.chord(song.sections.getValue(song.form[song.loopFrom]).chords.trim().substringBefore(' ')).root

    /** How far a tune written in C moves to be in [song]'s key: the short way, at most a fourth down or a tritone up. */
    fun shift(song: Song): Int = key(song).let { if (it > 6) it - 12 else it }

    /** The soundtrack's tempo; a slow one counts double, so the tune never drags. */
    fun tempo(song: Song): Double = if (song.bpm < 80) song.bpm * 2 else song.bpm

    /** Room around it, as long a tail as the calm soundtracks have; played as written, hardly any looseness. */
    private fun space(master: Float, decay: Double) = Mix(
        reverbSize = 0.8, reverbDamp = 0.7, reverbReturn = 0.7f, echoReturn = 0f, chorusRate = 0.2, chorusDepth = 2.8, chorusReturn = 0.5f,
        glue = 0f, humanize = 6.0, velJitter = 0.03f, master = master, hall = true, hallDecay = decay, preDelayMs = 26.0,
    )

    /** The voice of [song] that answers, softened: glass, electric piano or guitar. */
    private fun voice(song: Song, gain: Float): Patch = when (song.id) {
        "cloud", "shore" -> Air.glass(gain * 1.15f, pan = 0.3f, attack = 0.14).copy(release = 3.0)
        "terrace" -> Plaza.nylon(gain * 1.6f, pan = 0.3f).copy(attack = 0.006, release = 1.6, reverb = 0.45f, pedal = false)
        else -> Air.keys(gain, pan = 0.3f).copy(attack = 0.02, release = 2.4)
    }

    /** The tune for [song]; plays once. Two bars of three, about three seconds and its tail. */
    fun over(song: Song): Song = song("passby", "Passby", R.string.sound_mood_passby, bpm = tempo(song), swing = song.swing) {
        val t = shift(song)
        oneShot = true
        beats = 3
        part("guitar", Plaza.nylon(0.2f, pan = -0.2f).copy(attack = 0.006, release = 1.8, reverb = 0.4f, pedal = false))
        part("kalimba", Plaza.kalimba(0.24f, pan = 0.15f).copy(attack = 0.006, cutoff = 2400.0, keyTrack = 0.4, release = 2.2, reverb = 0.5f))
        part("voice", voice(song, 0.07f))
        part("pad", Air.pad(0.06f, attack = 0.8, release = 2.2, bright = 0.35))
        part("floor", Air.deep(0.1f, attack = 0.06, release = 1.8))
        mix = space(master = 0.85f, decay = 2.4)
        section("tune", 2, "C") {
            melody("guitar", "| G3 D4 G4 - - - - - - - - - | G3 D4 E4 - - - - - - - - - |", unit = 1.0, transpose = t, vel = 0.55f)
            melody("kalimba", "| . E5 G5 . A5 G5 | - - - - - - |", transpose = t, vel = 0.6f)
            melody("voice", "| . . . . . . | E5 - - - - - |", transpose = t, vel = 0.45f)
            melody("pad", "| G3+D4+E4 - - - - - | - - - - . . |", transpose = t, vel = 0.5f)
            melody("floor", "| C3 - - - - - | - - - - . . |", transpose = t, vel = 0.5f)
        }
        form("tune", loopFrom = 0)
    }
}
