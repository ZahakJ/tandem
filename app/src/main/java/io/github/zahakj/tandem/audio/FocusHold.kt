package io.github.zahakj.tandem.audio

/**
 * How Tandem holds Android's audio focus while it is on screen, and why it must on AYN handhelds.
 *
 * AYN's GameAssistant (MultiDisplayVolumeControl) plays every app with a task on the bottom screen at the bottom
 * screen's own volume, by listing its uid in the `sys.audio.uids` property. Tandem always has a window down there
 * (its bottom-screen home), so it is on that list, and at a bottom-screen volume of zero it is silent: UI sounds and
 * music alike. The one way off the list is to hold the audio focus, asked for while the top screen had the window
 * focus. GameAssistant looks again whenever the top screen's app changes or anyone asks for or gives up the focus,
 * so Tandem holds it the whole time it is in front, music or not, and asks again (as a new client, so the request
 * carries the top screen) whenever its window gets the focus back. Pure, so it is unit tested.
 */
object FocusHold {
    enum class Gain { Music, Sounds }

    /**
     * What to hold: the full focus while the music plays, a gentle duck-others focus for UI sounds alone, nothing
     * while Tandem is away, a game was just started, or someone else's music had the stage first ([yielded]).
     */
    fun want(visible: Boolean, gameUp: Boolean, yielded: Boolean, music: Boolean, sounds: Boolean): Gain? = when {
        !visible || gameUp || yielded -> null
        music -> Gain.Music
        sounds -> Gain.Sounds
        else -> null
    }

    /** Whether [uid] is in AYN's `sys.audio.uids` ([prop], comma separated): it plays at the bottom screen's volume. */
    fun listed(prop: String?, uid: Int): Boolean {
        if (prop.isNullOrBlank()) return false
        val id = uid.toString()
        return prop.split(',').any { it.trim() == id }
    }

    /** At most one fresh request per [gapMs] from the per-sound check, so a bottom-screen focus never makes a storm. */
    class Gate(private val gapMs: Long = 1_500L) {
        private var last = Long.MIN_VALUE / 2

        @Synchronized
        fun allow(now: Long): Boolean {
            if (now - last < gapMs) return false
            last = now
            return true
        }
    }
}
