package io.github.zahakj.tandem.audio

import io.github.zahakj.tandem.R

/**
 * The calm, airy soundtracks: slow, wide chords in a long hall, with hardly a rhythm and no tune. Cloud is the music a
 * new setup starts with ([Tracks.DEFAULT]).
 *
 * Each is one loop of a little over a minute that comes round without a seam. Every note is written here and played by
 * Tandem's own synthesizer, like [Plaza].
 *
 * - [cloud]: soft pads that swell into each other, nothing else. D, no beat at all.
 * - [lamp]: an electric piano, one low chord and a small answer every two bars, over a round bass. Ab.
 * - [shore]: long glassy notes that rise and fade like breath, and a distant sea. E, in three.
 */
object Air {
    val all: List<Song> by lazy { listOf(cloud(), lamp(), shore()) }

    /** The warm floor under everything: comes up over seconds and lets go as slowly, so one chord melts into the next. */
    internal fun pad(gain: Float, pan: Float = 0f, attack: Double = 2.4, release: Double = 3.6, bright: Double = 0.45, octave: Int = 0) =
        Patch(Osc.Warm, gain = gain, pan = pan, attack = attack, decay = 6.0, sustain = 0.8f, release = release, unison = 3, detune = 7.0,
            octave = octave, bright = bright, vibRate = 0.23, vibDepth = 0.03, vibDelay = 0.0, velSens = 0.4f, reverb = 0.5f, chorus = 0.45f)

    /** A bass that is felt more than heard: a sine with a soft edge, so small speakers still have some of it. */
    internal fun deep(gain: Float, attack: Double = 0.25, release: Double = 2.5) =
        Patch(Osc.Triangle, gain = gain, attack = attack, decay = 4.0, sustain = 0.7f, release = release, cutoff = 320.0, keyTrack = 0.5,
            resonance = 0.55, velSens = 0.3f, reverb = 0.12f)

    /** An electric piano played softly with the lid down: warm, hardly any tine, a slow chorus. */
    internal fun keys(gain: Float, pan: Float = 0f) =
        Patch(Osc.EPiano, gain = gain, pan = pan, attack = 0.012, decay = 5.0, sustain = 0.12f, release = 1.8, fmIndex = 1.1, fmDecay = 1.2,
            cutoff = 2400.0, keyTrack = 0.4, resonance = 0.55, velSens = 0.6f, reverb = 0.42f, chorus = 0.55f)

    /** A glass rubbed rather than struck: the note grows out of nothing and rings on. */
    internal fun glass(gain: Float, pan: Float = 0f, attack: Double = 1.1) =
        Patch(Osc.Fm, gain = gain, pan = pan, attack = attack, decay = 5.0, sustain = 0.35f, release = 4.5, fmRatio = 2.0, fmIndex = 0.5, vibRate = 3.4,
            vibDepth = 0.05, vibDelay = 1.0, velSens = 0.5f, reverb = 0.7f, chorus = 0.3f)

    /** The sea, a long way off: dark noise that takes seconds to come in and longer to draw back. */
    private fun sea(gain: Float, pan: Float) =
        Patch(Osc.Noise, gain = gain, pan = pan, attack = 3.6, decay = 3.0, sustain = 0.25f, release = 7.0, cutoff = 300.0, envMod = 420.0, filterDecay = 5.0,
            resonance = 0.45, velSens = 0.5f, reverb = 0.35f)

    /** A long, dark hall. [decay] is how many seconds a sound hangs in it. */
    private fun hall(master: Float, decay: Double, ret: Float = 0.75f, damp: Double = 0.75) = Mix(
        reverbSize = 0.85, reverbDamp = damp, reverbReturn = ret, echoReturn = 0f, chorusRate = 0.17, chorusDepth = 3.2, chorusReturn = 0.55f,
        glue = 0.25f, humanize = 18.0, velJitter = 0.06f, master = master, hall = true, hallDecay = decay, preDelayMs = 38.0,
    )

    // --- Cloud: D major, 60 BPM, two bars (8 s) a chord ---------------------------------------------------------
    //
    // Two layers of the same pad a bar apart, left and right: while one lets go the other is still coming up, so
    // there is no moment at which a chord begins.

    private fun cloud() = song("cloud", "Cloud", R.string.sound_mood_cloud, bpm = 60.0) {
        openVoicing = true
        part("low", pad(0.12f, pan = -0.35f))
        part("high", pad(0.085f, pan = 0.4f, attack = 3.0, bright = 0.6))
        part("bass", deep(0.15f, attack = 1.6, release = 4.0))
        part("glass", glass(0.035f, pan = 0.1f, attack = 1.8))
        mix = hall(master = 0.65f, decay = 5.5)

        section("A", 20, "Dmaj9 | Dmaj9 | Gmaj9 | Gmaj9 | Bm7 | Bm7 | Gmaj7#11 | Gmaj7#11 | Em7 | Em7 | " +
            "Dmaj9/F# | Dmaj9/F# | Bm7 | Bm7 | Cmaj9 | Cmaj9 | Gmaj9 | Gmaj9 | Em7/A | Em7/A") {
            stabs("low", "x-------------------------------", lo = 50, hi = 71, vel = 0.6f)
            stabs("high", "................x---------------", lo = 62, hi = 78, vel = 0.55f, maxNotes = 3)
            bass("bass", "R-------------------------------", lo = 36, vel = 0.6f)
            broken("glass", ". . . 2 - - . . | . . . . . 1 - - |", unit = 4.0, lo = 69, hi = 83, vel = 0.45f, chance = 0.6f)
        }
        form("A", loopFrom = 0)
    }

    // --- Lamp: Ab major, 63 BPM, two bars a chord -----------------------------------------------------------------
    //
    // A chord low on the electric piano, left to ring, and two notes higher up that answer it, a little late.

    private fun lamp() = song("lamp", "Lamp", R.string.sound_mood_lamp, bpm = 63.0) {
        openVoicing = true
        part("keys", keys(0.12f, pan = -0.1f))
        part("answer", keys(0.075f, pan = 0.28f))
        part("bass", deep(0.14f))
        part("pad", pad(0.05f, attack = 3.0))
        mix = hall(master = 1f, decay = 3.4, ret = 0.6f)

        section("A", 20, "Abmaj9 | Abmaj9 | Fm9 | Fm9 | Dbmaj9 | Dbmaj9 | Bbm7 | Eb7sus4 | Abmaj9/C | Abmaj9/C | " +
            "Dbmaj9 | Dbmaj9 | Fm7 | Fm7 | Gbmaj9 | Gbmaj9 | Bbm7 | Bbm7 | Dbmaj7/Eb | Dbmaj7/Eb") {
            stabs("keys", "x---------------" + "........x-------", lo = 53, hi = 73, vel = 0.5f, strum = 0.12)
            broken("answer", ". . . . . . 2+3 - | - - . . . . . . |", unit = 2.0, lo = 63, hi = 78, vel = 0.42f)
            bass("bass", "R-----------....R---------......", lo = 36, vel = 0.6f)
            stabs("pad", "x-------------------------------", lo = 53, hi = 70, vel = 0.5f, maxNotes = 3)
        }
        form("A", loopFrom = 0)
    }

    // --- Shore: E major, 3/4 at 66, four bars (11 s) a chord --------------------------------------------------------
    //
    // Glassy notes from the chord, each growing as the last one fades, a low pad, and a wave every four bars that
    // comes in from one side and draws back on the other.

    private fun shore() = song("shore", "Shore", R.string.sound_mood_shore, bpm = 66.0) {
        beats = 3
        openVoicing = true
        part("glass", glass(0.1f, pan = -0.25f))
        part("glass2", glass(0.075f, pan = 0.35f, attack = 1.6))
        part("pad", pad(0.062f, attack = 3.5, release = 5.0, bright = 0.35))
        part("bass", deep(0.14f, attack = 1.2, release = 4.0))
        part("seaL", sea(0.62f, pan = -0.55f))
        part("seaR", sea(0.56f, pan = 0.6f))
        mix = hall(master = 0.81f, decay = 6.0, ret = 0.8f)

        val four = { c: String -> List(4) { c }.joinToString(" | ") }
        section("A", 28, listOf("Emaj9", "Amaj9", "C#m7", "Amaj7#11", "F#m7", "Emaj9/G#", "F#m7/B").joinToString(" | ") { four(it) }) {
            // Both read the same voicing, so the two never land on one note.
            broken("glass", "0 - - | - . . | 2 - - | - . . |", unit = 4.0, lo = 64, hi = 81, vel = 0.5f)
            broken("glass2", ". . . | 1 - - | - . . | 3 - - |", unit = 4.0, lo = 64, hi = 81, vel = 0.45f)
            stabs("pad", "x" + "-".repeat(47), lo = 50, hi = 70, vel = 0.55f, maxNotes = 3)
            bass("bass", "R" + "-".repeat(47), lo = 36, vel = 0.55f)
            // The note is nothing: noise has no pitch. Where it falls in the bars is what counts.
            melody("seaL", "C4 - - . . . . . ".repeat(3) + "C4 - - .", unit = 12.0, vel = 0.7f)
            melody("seaR", ". . . . C4 - - . ".repeat(3), unit = 12.0, vel = 0.7f)
        }
        form("A", loopFrom = 0)
    }
}
