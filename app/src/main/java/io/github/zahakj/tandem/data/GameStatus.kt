package io.github.zahakj.tandem.data

import androidx.annotation.StringRes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/** A game's status as it is shown: a built-in one ([GameStatus]) or one the player made ([OwnStatus]). */
sealed interface PlayStatus {
    val id: String
    val label: String
    /** Finished or better: the game counts as beaten. */
    val beaten: Boolean
}

/**
 * Where a game stands with you: in the backlog, being played, finished, completed, set aside, or one that never ends.
 * Kept in [GameMeta.status] with when it was set; null is no status at all. A game in the backlog (or with none)
 * becomes Playing by itself after a real session ([afterSession]); everything else is the user's to say.
 */
enum class GameStatus(override val id: String, @StringRes private val labelRes: Int, @StringRes private val blurbRes: Int) : PlayStatus {
    Backlog("backlog", R.string.data_status_backlog, R.string.data_status_backlog_blurb),
    Playing("playing", R.string.data_status_playing, R.string.data_status_playing_blurb),
    Finished("finished", R.string.data_status_finished, R.string.data_status_finished_blurb),
    Completed("completed", R.string.data_status_completed, R.string.data_status_completed_blurb),
    Shelved("shelved", R.string.data_status_shelved, R.string.data_status_shelved_blurb),
    Endless("endless", R.string.data_status_endless, R.string.data_status_endless_blurb),
    ;

    override val label: String get() = Tx.s(labelRes)
    val blurb: String get() = Tx.s(blurbRes)

    override val beaten: Boolean get() = this == Finished || this == Completed

    companion object {
        fun of(id: String?): GameStatus? = id?.let { s -> entries.firstOrNull { it.id == s } }

        /** A session this long turns a game in the backlog (or with no status) into one being played. */
        const val PLAYING_AFTER_SECONDS = 10 * 60L

        /**
         * What a game's details become after a session of [seconds] ending at [now]: Playing when it had no status
         * or sat in the backlog and the session was long enough; otherwise unchanged. A status that isn't a built-in
         * one (the player's own, or one a newer Tandem knows) is never touched.
         */
        fun afterSession(m: GameMeta, seconds: Long, now: Long): GameMeta {
            if (seconds < PLAYING_AFTER_SECONDS || (m.status != null && m.status != Backlog.id)) return m
            return m.copy(status = Playing.id, statusAt = now)
        }

        /**
         * [m] with status [to] (null: none) set at [now]. The first time a game is beaten is kept in
         * [GameMeta.finishedAt], so going back to Playing for a second run doesn't lose it.
         */
        fun set(m: GameMeta, to: PlayStatus?, now: Long): GameMeta {
            if (m.status == to?.id) return m
            val firstBeat = if (to?.beaten == true && m.finishedAt == 0L) now else m.finishedAt
            return m.copy(status = to?.id, statusAt = if (to == null) 0 else now, finishedAt = firstBeat)
        }
    }
}

/** The game's built-in status, or null (also for one of the player's own: [shownStatus]). */
val GameMeta.playStatus: GameStatus? get() = GameStatus.of(status)

/** The game's status, built in or the player's own; null for none, and for one Tandem doesn't know. */
val GameMeta.shownStatus: PlayStatus? get() = playStatus ?: OwnStore.data.status(status)

/** Every status there is to choose: the built-in ones, then the player's own. */
fun everyStatus(): List<PlayStatus> = GameStatus.entries + OwnStore.data.statuses

/** The status with [id], built in or the player's own. */
fun statusOf(id: String?): PlayStatus? = GameStatus.of(id) ?: OwnStore.data.status(id)
