package io.github.zahakj.tandem.bottom

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A move: how the bottom screen changes at a moment (between pages, between the game and the companion, when the
 * Monitor opens, when the screen goes off, when it wakes). Seven dials by name; an unknown value reads as the first
 * of its list, so a file from a newer Tandem still plays.
 */
data class MoveSpec(
    val leaves: String = "fade", val arrives: String = "fade", val pieces: String = "together", val direction: String = "middle",
    val speed: String = "quick", val feel: String = "soft", val sound: String = "none",
)

object Moves {
    val LEAVES = listOf("slide", "fold", "shrink", "blinds", "fade")
    val ARRIVES = listOf("slide", "fold", "grow", "rise", "blinds", "fade")
    val PIECES = listOf("together", "onebyone", "middle")
    val DIRECTIONS = listOf("left", "right", "up", "down", "middle", "tile")
    val SPEEDS = listOf("snap", "quick", "calm")
    val FEELS = listOf("soft", "springy", "crisp")
    val SOUNDS = listOf("none", "tick", "click", "swish", "chime", "hum")

    /** No move lasts longer than this, whatever its file says. */
    const val MAX_MS = 400

    const val GLIDE = "tandem/glide"
    const val CLAMSHELL = "tandem/clamshell"
    const val BLOOM = "tandem/bloom"
    const val DEAL = "tandem/deal"
    const val SHUTTER = "tandem/shutter"
    const val LIGHTS_OUT = "tandem/lightsout"
    /** Pages just change. */
    const val NONE = "tandem/none"

    /** Tandem's six moves, in the order they are offered. */
    val builtIn: Map<String, MoveSpec> = linkedMapOf(
        GLIDE to MoveSpec("slide", "slide", "together", "left", "calm", "soft", "swish"),
        CLAMSHELL to MoveSpec("fold", "fold", "together", "middle", "quick", "springy", "click"),
        BLOOM to MoveSpec("fade", "grow", "together", "tile", "quick", "soft", "chime"),
        DEAL to MoveSpec("fade", "rise", "onebyone", "up", "calm", "springy", "tick"),
        SHUTTER to MoveSpec("blinds", "blinds", "together", "down", "quick", "crisp", "click"),
        LIGHTS_OUT to MoveSpec("shrink", "fade", "together", "middle", "calm", "soft", "hum"),
    )

    /** The moment each of Tandem's moves was made for; any move may be put on any moment. */
    val madeFor: Map<String, String> = mapOf(GLIDE to "pages", CLAMSHELL to "game", BLOOM to "monitor", DEAL to "wake", SHUTTER to "pages", LIGHTS_OUT to "off")

    fun ms(spec: MoveSpec): Int = when (spec.speed) { "snap" -> 150; "calm" -> MAX_MS; else -> 250 }

    fun ownId(id: String): String = "own/$id"

    /**
     * The move behind [id]: one of Tandem's, or the player's through [own]. Null for the classic move (today's short
     * fade), for None, and for an id nothing answers to: those are not drawn by the move's own layers.
     */
    fun spec(id: String, own: (String) -> OwnMove?): MoveSpec? = builtIn[id] ?: BottomIds.ownId(id)?.let(own)?.let(::of)

    private fun JsonObject.dial(name: String, among: List<String>): String = ((this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content).takeIf { it in among } ?: among[0]

    /** A move of the player's as its seven dials. */
    fun of(m: OwnMove): MoveSpec {
        val d = m.dials ?: JsonObject(emptyMap())
        return MoveSpec(d.dial("leaves", LEAVES), d.dial("arrives", ARRIVES), d.dial("pieces", PIECES), d.dial("direction", DIRECTIONS), d.dial("speed", SPEEDS), d.dial("feel", FEELS), d.dial("sound", SOUNDS))
    }

    /** [m] with the dials of [spec]. */
    fun own(m: OwnMove, spec: MoveSpec): OwnMove = m.copy(dials = JsonObject(mapOf(
        "leaves" to JsonPrimitive(spec.leaves), "arrives" to JsonPrimitive(spec.arrives), "pieces" to JsonPrimitive(spec.pieces), "direction" to JsonPrimitive(spec.direction),
        "speed" to JsonPrimitive(spec.speed), "feel" to JsonPrimitive(spec.feel), "sound" to JsonPrimitive(spec.sound),
    )))

    /** The motion block with [move] at [moment]; the classic move takes the moment out of the block. */
    fun put(m: Motion, moment: String, move: String): Motion =
        if (moment !in BottomIds.MOMENTS) m else m.copy(moves = if (move == BottomIds.MOVE_CLASSIC) m.moves - moment else m.moves + (moment to move))

    /** The own moves a motion block names, by id. */
    fun owned(m: Motion): List<String> = m.moves.values.mapNotNull(BottomIds::ownId).distinct()

    // ---- how far each layer is, from the move's clock (0 at the start, 1 at rest) ----

    /** Whether the page leaves before the next arrives (a fold, a shrink, blinds), or both move at once. */
    fun inTurn(spec: MoveSpec): Boolean = spec.leaves in setOf("fold", "shrink", "blinds")

    /** How far the leaving page has gone at [t]: 0 still there, 1 gone. */
    fun left(spec: MoveSpec, t: Float): Float = when {
        inTurn(spec) -> t / 0.5f
        spec.arrives == "slide" || spec.arrives == "fade" -> t
        else -> t / 0.6f
    }.coerceIn(0f, 1f)

    /** How far the arriving page has come at [t]: 0 not there, 1 at rest. */
    fun arrived(spec: MoveSpec, t: Float): Float = when {
        inTurn(spec) -> (t - 0.5f) / 0.5f
        spec.arrives == "slide" || spec.arrives == "fade" -> t
        else -> t
    }.coerceIn(0f, 1f)

    /**
     * When the piece [index] of [count] starts and how long it takes, as shares of the arrival: all together, one by
     * one in reading order, or from the middle outwards ([far]: its distance from the page's middle, 0 to 1).
     */
    fun turn(spec: MoveSpec, index: Int, count: Int, far: Float): Pair<Float, Float> = when (spec.pieces) {
        "onebyone" -> if (count <= 1) 0f to 1f else (0.6f * index / (count - 1)) to 0.4f
        "middle" -> (0.6f * far.coerceIn(0f, 1f)) to 0.4f
        else -> 0f to 1f
    }
}
