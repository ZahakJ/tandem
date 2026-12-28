package io.github.zahakj.tandem.audio

/**
 * Whether anybody can hear the music. With the volume at zero it rests: making music nobody hears took most of what
 * Tandem costs while it lies there. In doubt it plays. Pure, so it is unit tested.
 */
object Heard {
    /**
     * @param media Android's media volume for where the sound goes now (speaker, headphones and Bluetooth have one
     *   each), null when it can't be read
     * @param bottom AYN's volume for the apps on the bottom screen, null where there is none. Which of the two counts
     *   for Tandem changes with the window in front ([FocusHold]), so both have to be at zero.
     * @param fixed the output has no volume of its own to turn (a television)
     * @param own Tandem's own music level, 0..1
     */
    fun nobody(media: Int?, muted: Boolean, bottom: Int?, fixed: Boolean, own: Float): Boolean =
        own <= 0f || (!fixed && (muted || media == 0) && (bottom ?: 0) == 0)
}
