package io.github.zahakj.tandem.saves

/**
 * Everything the screens know of saves kept on the PC, and everything they can ask for. The connection implements it
 * over [SaveEngine]; the screens never see a store or an engine. Every call comes from the main thread and returns
 * at once; what it leads to shows in [state] (read while drawing, so it must be backed by snapshot state), and
 * callbacks come back on the main thread.
 */
interface SaveDesk {
    /** Whether saves are kept on the PC. Off until the player turns it on. */
    val on: Boolean
    /** Where saves are kept, as the player would say it ("Living room PC"); null when no PC is connected. */
    val place: String?
    /** The command to run on the PC before turning on, or null when no PC is connected. */
    val setUp: SaveSetUp?

    fun state(gameKey: String): SaveState

    /** Ends in the marker's set-up. [join]: the player agreed to use saves that are already there. */
    fun turnOn(join: Boolean = false, done: (TurnedOn) -> Unit)
    fun turnOff()
    fun syncNow(gameKey: String)
    /** The player's answer: null keeps this device's save, else the [SaveCard.id] of the other. Decide later calls nothing. */
    fun choose(gameKey: String, keep: String?)
    /** Earlier saves, newest first. */
    fun versions(gameKey: String, done: (List<SaveCard>) -> Unit)
    /** Brings an earlier save back; the current one is kept first. */
    fun restore(gameKey: String, id: String)
}

/** Shown as [before], the folder's place, [after]: the one line to run on the PC. */
data class SaveSetUp(val before: String, val after: String, val port: Int)

enum class SaveStatus {
    /** Saves are off. */
    Off,
    /** Nothing to keep yet. */
    NoSave,
    UpToDate,
    Sending,
    /** The PC isn't there right now. Calm: it goes on by itself. */
    Waiting,
    /** Both changed: [SaveState.mine] and [SaveState.others] are the two sides. */
    NeedsChoice,
    /** A save Tandem has, kept on the PC for this device alone ([SaveState.why]). */
    ThisDeviceOnly,
    /** Tandem can't find or read this game's save ([SaveState.why]). */
    NotCovered,
}

/** [lastSync] is a time to show, 0 for never. [why] is one short sentence in the player's language. */
data class SaveState(
    val status: SaveStatus, val lastSync: Long = 0, val mine: SaveCard? = null, val others: List<SaveCard> = emptyList(), val why: String? = null,
)

/** One save to show: which device made it, when (for showing only) and how large it is. [code] tells devices of one name apart. */
data class SaveCard(val id: String, val device: String, val time: Long, val bytes: Long, val code: String = "")

enum class TurnedOn {
    Ready,
    /** Saves are already there: ask the player, then [SaveDesk.turnOn] with join. */
    Existing,
    /** The folder has other files in it. */
    NotEmpty,
    /** Nothing answers there. */
    NoPc,
    /** Something answers with another password: the command has to be run again. */
    Denied,
    /** The folder can't be written to. */
    ReadOnly,
}
