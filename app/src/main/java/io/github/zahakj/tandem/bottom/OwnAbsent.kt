package io.github.zahakj.tandem.bottom

/**
 * When a piece of one's own is left out of a page in a game. A piece keeps its place while its first reading is on
 * the way and through a gap in it (frames between two timings, power while charging): a page never moves its pieces
 * about in the middle of a game. It is left out only when the device or the game can't give what it shows at all.
 */
object OwnAbsent {
    /**
     * Whether [value], which is not there now, will not come: the device or the game has none. [sampled]: the page has
     * its first reading of the device; [access]: the device gives frames; [power]: it gives the power drawn;
     * [asked]: what is kept of the game's trophies has been read.
     */
    fun never(value: String, sampled: Boolean, access: Boolean, power: Boolean, asked: Boolean): Boolean = when (value) {
        OwnValues.FRAMES -> sampled && !access
        OwnValues.HEAT, OwnValues.FAN, OwnValues.GPU -> sampled
        OwnValues.POWER -> sampled && !power
        OwnValues.TROPHIES -> asked
        // A game without a name stays without one.
        OwnValues.GAME -> true
        // The battery is asked for again each minute; the time, the date and the play times are always there.
        else -> false
    }

    /** The values the Monitor reads: a page with a piece showing one of them samples the device, as for Tandem's own pieces. */
    val monitor = setOf(OwnValues.FRAMES, OwnValues.HEAT, OwnValues.FAN, OwnValues.GPU, OwnValues.POWER)

    /** Whether [own] shows a value the Monitor reads. */
    fun sampled(own: OwnPiece): Boolean = when (OwnMake.kind(own)) {
        OwnKinds.WORDS -> OwnMake.values(own).any { it in monitor }
        OwnKinds.FACE -> OwnMake.face(own)?.value in monitor
        else -> false
    }

    /**
     * Whether the piece is left out: it shows nothing now, it has shown nothing since the page came up ([shown]), and
     * none of the values it misses is still to come ([waiting] is empty).
     */
    fun leftOut(nothing: Boolean, shown: Boolean, waiting: Collection<String>): Boolean = nothing && !shown && waiting.isEmpty()
}
