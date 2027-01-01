package io.github.zahakj.tandem.music

/** What can hold the player's music back although they started it: it goes on by itself once that is over. */
enum class Hold { Game, Asleep, Unheard, Focus, Call }

/** What is going on around the music. Pure: [holds] says what follows, and is tested. */
data class Around(
    /** A game is in front (it was started, and Tandem hasn't been back since). */
    val game: Boolean = false,
    /** This album is tied to that game: the player's own choice, whatever [inGames] says. */
    val tied: Boolean = false,
    val asleep: Boolean = false,
    /** Nobody can hear it ([io.github.zahakj.tandem.audio.Heard]). */
    val unheard: Boolean = false,
    /** Another app has the sound for now. */
    val focusLost: Boolean = false,
    val call: Boolean = false,
    /** The player's switches: "Play on in games", "Play on with the screen off". */
    val inGames: Boolean = false,
    val screenOff: Boolean = false,
) {
    fun holds(): Set<Hold> = buildSet {
        if (game && !inGames && !tied) add(Hold.Game)
        if (asleep && !screenOff) add(Hold.Asleep)
        if (unheard) add(Hold.Unheard)
        // Behind a game the music mixes with it and asks for nothing ([focus]), so there is nothing to lose.
        if (focusLost && focus()) add(Hold.Focus)
        if (call) add(Hold.Call)
    }

    /** Whether the music asks Android for the sound. In a game it doesn't: the game could be hushed or paused by it. */
    fun focus(): Boolean = !game
}

/** When the music stops by itself. */
sealed interface Sleepy {
    /** At [at] on the clock that also counts while the device sleeps. */
    data class At(val at: Long) : Sleepy
    data object EndOfSong : Sleepy

    companion object {
        const val FADE_MS = 20_000L
        /** How loud at [now], 1 to 0: the last [FADE_MS] go down gently. */
        fun level(s: Sleepy?, now: Long): Float = if (s is At) ((s.at - now) / FADE_MS.toFloat()).coerceIn(0f, 1f) else 1f
    }
}
