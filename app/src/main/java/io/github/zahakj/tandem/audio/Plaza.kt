package io.github.zahakj.tandem.audio

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.audio.Drum.HatClosed
import io.github.zahakj.tandem.audio.Drum.Kick
import io.github.zahakj.tandem.audio.Drum.Rim
import io.github.zahakj.tandem.audio.Drum.Shaker
import io.github.zahakj.tandem.audio.Drum.Snare

/**
 * Tandem's built-in music: two rhythm beds, like the calm idle loop of a console's system menu. Nothing in them is
 * a tune: each is one chord instrument playing the same small rhythm every bar (or every two bars), a bass on the
 * downbeats, and one or two soft percussion layers that never change pattern. The only movement is the chords, a
 * handful held for bars at a time and voiced to share notes, and the little unevenness of a person playing. No
 * melody, no ornaments, no fills, no pickups, nothing that only sometimes plays: you barely notice it, it just feels
 * warm and moving. Every note is written here (original) and played by Tandem's own synthesizer.
 *
 * - [plaza]: marimba chords on a Charleston "took took" figure, plucked bass, brushes. Bb, 104 BPM, swung.
 * - [terrace]: a nylon guitar picking each chord in even quarter notes and letting it ring, a round bass, a shaker
 *   and a soft rim. G, 100 BPM.
 *
 * The chosen groove plays everywhere (home, Settings, the screensaver, where it is only quieter).
 * Each loop is 16 bars and ends on the chord that leads into its first, so it comes round without a seam.
 */
object Plaza {
    /** The two grooves, in the order Next song goes through them. */
    val all: List<Song> by lazy { listOf(plaza(), terrace()) }

    // --- The instruments: small, clean and close ----------------------------------------------------------------

    private fun marimba(gain: Float = 0.17f, pan: Float = -0.2f) =
        Patch(Osc.Marimba, gain = gain, pan = pan, attack = 0.001, sustain = 1f, release = 0.22, velSens = 0.65f, reverb = 0.22f)

    /** Upright bass, plucked: round, short and woody. */
    private fun bass(gain: Float = 0.19f) =
        Patch(Osc.Plucked, gain = gain, pan = 0f, bright = 0.26, ring = 0.42, attack = 0.001, sustain = 1f, release = 0.12, velSens = 0.55f, reverb = 0.08f)

    /** A round, soft bass: a triangle with a gentle fall, warm enough to carry on small speakers. */
    private fun roundBass(gain: Float = 0.2f) =
        Patch(Osc.Triangle, gain = gain, pan = 0f, attack = 0.004, decay = 0.32, sustain = 0.45f, release = 0.08, cutoff = 900.0, keyTrack = 0.4,
            resonance = 0.6, velSens = 0.5f, reverb = 0.04f)

    /** A kalimba, for the good news ([GoodNews]). */
    internal fun kalimba(gain: Float = 0.16f, pan: Float = -0.12f) =
        Patch(Osc.Kalimba, gain = gain, pan = pan, attack = 0.001, sustain = 1f, release = 0.6, velSens = 0.6f, reverb = 0.38f, chorus = 0.08f)

    /**
     * A fingerpicked nylon guitar: warm, a soft thumb, a touch of chorus, and the notes of a chord left ringing until
     * the harmony moves (the pedal), as a player holding the shape would.
     */
    internal fun nylon(gain: Float = 0.13f, pan: Float = -0.15f) =
        Patch(Osc.Plucked, gain = gain, pan = pan, bright = 0.4, ring = 0.7, attack = 0.001, sustain = 1f, release = 0.35, velSens = 0.45f,
            reverb = 0.26f, chorus = 0.25f, pedal = true)

    private fun brushes(gain: Float = 0.3f) = Kit(KitStyle.Orchestra, gain = gain, reverb = 0.18f, trims = mapOf(Kick to 0.45f))

    /** A small, bright room: present and clean, no tape, no hall; played evenly, with only a person's small unevenness. */
    private fun room(master: Float, size: Double = 0.42, ret: Float = 0.32f) = Mix(
        reverbSize = size, reverbDamp = 0.55, reverbReturn = ret, echoReturn = 0f, chorusRate = 0.3, chorusDepth = 2.0, chorusReturn = 0.4f,
        glue = 0.35f, tape = 0f, wow = 0.0, humanize = 5.0, velJitter = 0.04f, master = master,
    )

    // --- Plaza: Bb major, 4/4, a light swing ------------------------------------------------------
    //
    // The soft "took took" of marimba chords on a Charleston-ish two-bar figure, a plucked bass on one and three and
    // brushes ticking on the hi-hat, and nothing else. The chords sway between Bb and a suspended F, then lean to Eb
    // and Gm for a while, two bars each.

    private fun plaza() = song("plaza", "Plaza", R.string.sound_mood_plaza, bpm = 104.0, swing = 0.24) {
        part("marimba", marimba(gain = 0.16f))
        part("bass", bass(gain = 0.17f))
        drums("drums", brushes(0.22f))
        mix = room(master = 1.29f)

        section("A", 16, "Bbmaj7 | Bbmaj7 | F7sus4 | F7sus4 | Bbmaj7 | Bbmaj7 | F7sus4 | F7sus4 | " +
            "Ebmaj7 | Ebmaj7 | Gm7 | Gm7 | Ebmaj7 | Ebmaj7 | F7sus4 | F7sus4") {
            stabs("marimba", "x-....x-........" + "....x-....x-..x-", lo = 58, hi = 72, vel = 0.52f)
            bass("bass", "R.......5.......", lo = 34, vel = 0.72f)
            drums("drums", lines = mapOf(HatClosed to "x...x.o.x...x.o.", Snare to "....g.......g...", Kick to "g..............."))
        }
        form("A", loopFrom = 0)
    }

    // --- Terrace: a sunny morning. G major, 4/4, a fingerpicked guitar -----------------------------------------
    //
    // A nylon guitar picks each chord in even quarter notes and lets the notes ring until the chord changes, like a
    // player holding the shape; a round bass on one and three, a shaker on the eighths and a soft rim on two and four.
    // Four chords, four bars each, sharing notes from one to the next (G and C run through all of them).

    private fun terrace() = song("terrace", "Terrace", R.string.sound_mood_terrace, bpm = 100.0, swing = 0.1) {
        part("guitar", nylon(gain = 0.13f))
        part("bass", roundBass(gain = 0.19f))
        drums("hands", Kit(KitStyle.Light, gain = 0.2f, reverb = 0.16f, trims = mapOf(Kick to 0.5f, Shaker to 0.4f, Rim to 0.3f)))
        mix = room(master = 1.32f, size = 0.4, ret = 0.3f)

        section("A", 16, "Gmaj7 | Gmaj7 | Gmaj7 | Gmaj7 | Cmaj7 | Cmaj7 | Cmaj7 | Cmaj7 | " +
            "Am7 | Am7 | Am7 | Am7 | D7sus4 | D7sus4 | D7sus4 | D7sus4") {
            broken("guitar", "0 - 2 - 1 - 2 - |", lo = 52, hi = 67, vel = 0.5f)
            bass("bass", "R-------5-------", lo = 43, vel = 0.65f)
            drums("hands", lines = mapOf(Shaker to "g.g.g.g.g.g.g.g.", Rim to "....g.......g...", Kick to "g.......g......."))
        }
        form("A", loopFrom = 0)
    }
}
