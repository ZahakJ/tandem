package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** What a system's picture shows. */
enum class ArtSubject(val id: String, @androidx.annotation.StringRes private val nameRes: Int) {
    Machine("machine", R.string.look_drawings_machine), Games("games", R.string.look_drawings_games), Controller("controller", R.string.look_drawings_controller),
    /** The plain shape of its kind of device (Devices), as a silhouette. */
    Simple("simple", R.string.look_drawings_simple);

    val label: String get() = Tx.s(nameRes)

    companion object { fun of(id: String?): ArtSubject? = entries.firstOrNull { it.id == id } }
}

/**
 * The drawings: a machine for each system, what its games come on, and its controller where it has a famous one
 * (ConsoleSketch.kt says how they are drawn). Made once, when first asked for.
 */
object ConsoleArt {
    private val made = java.util.concurrent.ConcurrentHashMap<String, Sketch>()

    /** [id]'s drawing of [subject]: the machine when there is no such drawing, null for a system Tandem doesn't know. */
    fun of(id: String, subject: ArtSubject = ArtSubject.Machine): Sketch? {
        if (subject == ArtSubject.Simple) return null
        val key = id.lowercase()
        val own = subject.takeIf { has(key, it) } ?: ArtSubject.Machine
        val from = drawings(own)[key] ?: return null
        return made.getOrPut("$key:${own.id}") { from() }
    }

    fun has(id: String, subject: ArtSubject): Boolean = id.lowercase() in drawings(subject)

    /** Every system with a drawing. */
    val ids: Set<String> get() = everyMachine.keys

    private val everyMachine by lazy { machines + ConsoleArtHome.machines + ConsoleArtRare.machines + ConsoleArtDesk.machines }
    private val everyGame by lazy { games + ConsoleArtMedia.games }
    private val everyController by lazy { controllers + ConsoleArtPads.controllers }

    private fun drawings(subject: ArtSubject): Map<String, () -> Sketch> = when (subject) {
        ArtSubject.Machine -> everyMachine; ArtSubject.Games -> everyGame; ArtSubject.Controller -> everyController; ArtSubject.Simple -> emptyMap()
    }

    private val red = Color(0xFFE0342B)
    private val lamp = Color(0xFFFF5A46)
    private val green = Color(0xFF55D66B)
    private val black = Color(0xFF16161B)

    // ---- Machines ----

    private val machines: Map<String, () -> Sketch> = mapOf(
        // The front loader: a wide two-tone box, its flap, the ribbed strip over the top, two sockets.
        "nes" to { sketch(0xFFD8D5CE, 0xFF8D8A8C, 0xFF2C2B30, light = 0xFFF3F1EC) {
            poly(Light, 5f, 0f, 95f, 0f, 100f, 11f, 0f, 11f)
            poly(Dark, 69f, 0f, 78f, 0f, 81f, 11f, 71f, 11f)
            box(Body, 0f, 11f, 100f, 31f, 1.5f)
            box(Dark, 71f, 11f, 81f, 31f)
            slats(Second, 72.5f, 14f, 79.5f, 28f, 5, 1.1f)
            box(Light, 5f, 13.5f, 67f, 29f, 1f)
            box(Dark, 26f, 24f, 46f, 29f, 0.8f)
            box(Second, 2.5f, 31f, 97.5f, 49f, 1f)
            box(Dark, 2.5f, 31f, 97.5f, 32.4f)
            dot(Light, 9f, 41f, 1.6f, lamp)
            box(Body, 14f, 38f, 25f, 44.5f, 1f); box(Body, 28f, 38f, 39f, 44.5f, 1f)
            box(Dark, 60f, 35.5f, 73f, 46.5f, 1.2f); box(Dark, 78f, 35.5f, 91f, 46.5f, 1.2f)
            for (x in listOf(66.5f, 84.5f)) { dot(Second, x, 39f, 1.1f); dot(Second, x, 43f, 1.1f) }
            box(Dark, 6f, 49f, 18f, 51.5f); box(Dark, 82f, 49f, 94f, 51.5f)
        } },
        // The American one: a raised deck with the slot, two purple slides either side, four pill sockets in front.
        "snes" to { sketch(0xFFCFCCD6, 0xFFB4B0BF, 0xFF3A3742, light = 0xFFE9E7EF) {
            poly(Body, 9f, 6f, 91f, 6f, 100f, 34f, 0f, 34f)
            poly(Light, 28f, 0f, 72f, 0f, 76f, 27f, 24f, 27f)
            box(Second, 31f, 2.5f, 69f, 12f, 1f); box(Dark, 34f, 4.5f, 66f, 9.5f, 1f)
            box(Second, 41f, 16f, 59f, 23f, 2f, Color(0xFF8E7FC0))
            box(Second, 11.5f, 13f, 21f, 27f, 2f, Color(0xFF6D5BB0)); box(Second, 79f, 13f, 88.5f, 27f, 2f, Color(0xFF6D5BB0))
            slats(Dark, 13.5f, 16.5f, 19f, 23.5f, 3, 0.9f, Color(0xFF4A3C86)); slats(Dark, 81f, 16.5f, 86.5f, 23.5f, 3, 0.9f, Color(0xFF4A3C86))
            corners(Body, 0f, 34f, 100f, 58f, 0f, 0f, 5f, 5f)
            box(Second, 0f, 34f, 100f, 37f)
            for (x in listOf(10f, 58f)) { box(Dark, x, 42f, x + 32f, 53f, 5.5f); for (k in 0..6) dot(Light, x + 5f + k * 3.7f, 47.5f, 1.15f) }
            dot(Light, 50f, 47.5f, 1.8f, lamp)
        } },
        // Dark and curved, on four feet, a slot across its hump and four sockets in a row.
        "n64" to { sketch(0xFF50535E, 0xFF6C707C, 0xFF1D1E24, light = 0xFFB9BDC6) {
            // The game standing in its slot.
            path(Light, "M 28,8 L 28,-22 C 28,-28 38,-30 50,-30 C 62,-30 72,-28 72,-22 L 72,8 Z", c = Color(0xFF9EA0A8)); scene(33f, -24f, 67f, -4f, Color(0xFF3FA66B)); slats(Second, 34f, 0f, 66f, 3f, 2, 1.2f, Color(0xFF7C7F88))
            // The deck, high in the middle, running out over its four feet.
            path(Body, "M 16,5 Q 50,-3 84,5 C 92,7 97,18 100,33 Q 75,24 50,24 Q 25,24 0,33 C 3,18 8,7 16,5 Z")
            path(Dark, "M 24,5.4 Q 50,0 76,5.4 L 76.6,9.4 Q 50,4 23.4,9.4 Z")
            path(Second, "M 35,11 Q 50,9 65,11 L 68,22 Q 50,20 32,22 Z"); dot(Light, 50f, 15.6f, 3.6f, Color(0xFF8A8F9C)); oval(Second, 20f, 17f, 5.4f, 3.6f); oval(Second, 80f, 17f, 5.4f, 3.6f)
            path(Dark, "M 14,46 L 86,46 L 84,55 Q 50,58 16,55 Z", c = Color(0xFF2A2C34)); path(Second, "M 0,33 Q 25,24 50,24 Q 75,24 100,33 L 100,56 C 100,63 84,63 82,56 Q 80,49 72,49 L 28,49 Q 20,49 18,56 C 16,63 0,63 0,56 Z", c = Color(0xFF454853))
            for ((x, y) in listOf(20f to 40.6f, 40f to 38.4f, 60f to 38.4f, 80f to 40.6f)) { path(Dark, "M ${x - 7},${y + 1.4f} C ${x - 7},${y - 7} ${x + 7},${y - 7} ${x + 7},${y + 1.4f} L ${x + 5},${y + 5.4f} L ${x - 5},${y + 5.4f} Z"); line(Second, x - 2.6f, y + 0.6f, x + 2.6f, y + 0.6f, 1.5f) }
            dot(Light, 50f, 28.6f, 1.4f, lamp)

        } },
        // The cube, with the handle behind its lid.
        "gc" to { sketch(0xFF6A5BB5, 0xFF574A9C, 0xFF26213F, light = 0xFFC9C5DD) {
            path(Second, "M 20,13 L 20,5 Q 20,1.5 24,1.5 L 56,1.5 Q 60,1.5 60,5 L 60,13", 5f)
            path(Body, "M 13,9 L 67,9 Q 70,9 71,12 L 78,30 L 2,30 L 9,12 Q 10,9 13,9 Z")
            oval(Dark, 40f, 19.5f, 21.5f, 8.6f); oval(Light, 40f, 19f, 20f, 7.6f); oval(Body, 40f, 19f, 17f, 6f); oval(Dark, 40f, 19f, 5f, 1.9f)
            oval(Light, 13.5f, 25f, 3.2f, 1.6f); oval(Light, 66.5f, 25f, 3.2f, 1.6f)
            box(Body, 2f, 30f, 78f, 80f, 3f)
            box(Second, 6f, 40f, 74f, 73f, 3f)
            for (x in listOf(15f, 31.5f, 48.5f, 65f)) { dot(Light, x, 50f, 6f); dot(Dark, x, 50f, 4.6f); box(Light, x - 1.7f, 48.9f, x + 1.7f, 51.1f, 0.8f) }
            box(Dark, 12f, 61f, 35f, 68f, 1.5f); box(Dark, 45f, 61f, 68f, 68f, 1.5f)
            line(Light, 15f, 64.5f, 32f, 64.5f, 0.9f); line(Light, 48f, 64.5f, 65f, 64.5f, 0.9f)
            box(Dark, 9f, 80f, 71f, 83f, 1f)
            dot(Light, 40f, 35.3f, 1.4f, Color(0xFFFFB04A))
        } },
        // A slim screen between a blue and a red half.
        "switch" to { sketch(0xFF34363D, 0xFF00B4DA, 0xFF17181C, screen = 0xFF2F6E9C, light = 0xFFF1F2F5) {
            corners(Second, 0f, 0f, 16f, 43f, 9f, 0f, 0f, 9f); corners(Second, 84f, 0f, 100f, 43f, 0f, 9f, 9f, 0f, Color(0xFFFF4B45))
            box(Body, 16f, 0f, 84f, 43f, 0.8f)
            box(Dark, 18.5f, 2.6f, 81.5f, 40.4f, 1.5f); box(Screen, 22f, 4.8f, 78f, 38.2f, 0.5f)
            dot(Dark, 8.2f, 12.5f, 4.7f); dot(Body, 8.2f, 12.5f, 3f)
            diamond(8.2f, 25.5f, 3.4f, 1.55f, Dark)
            line(Dark, 10.4f, 4.6f, 13f, 4.6f, 1f); box(Dark, 9.2f, 33.6f, 12.2f, 36.6f, 0.7f)
            dot(Dark, 91.8f, 25.5f, 4.7f); dot(Body, 91.8f, 25.5f, 3f)
            diamond(91.8f, 12.5f, 3.4f, 1.55f, Dark)
            dpad(88f, 4.6f, 1.5f); dot(Dark, 89.4f, 35f, 1.9f); dot(Light, 89.4f, 35f, 1f)
        } },
        // The grey brick: a green screen in its frame, two wine-red buttons, a grille cut into one corner.
        "gb" to { sketch(0xFFCBC8C0, 0xFF6F6D7C, 0xFF2B2A33, screen = 0xFF97A82C, light = 0xFFE9E7E1) {
            corners(Body, 0f, 0f, 61f, 100f, 4f, 4f, 17f, 4f)
            line(Second, 0f, 6.5f, 61f, 6.5f, 0.9f, Color(0xFF9F9C95)); line(Second, 7f, 0f, 7f, 6f, 0.9f, Color(0xFF9F9C95)); line(Second, 54f, 0f, 54f, 6f, 0.9f, Color(0xFF9F9C95))
            corners(Second, 5.5f, 11f, 55.5f, 50f, 3f, 3f, 9f, 3f)
            line(Light, 9f, 14.3f, 52f, 14.3f, 0.8f, Color(0xFF8E2A5C)); line(Light, 9f, 16.3f, 52f, 16.3f, 0.8f, Color(0xFF34358A))
            box(Screen, 14.5f, 19f, 46.5f, 46f, 0.6f)
            dot(Light, 9.8f, 28f, 1.5f, lamp)
            dpad(14f, 65f, 8f)
            dot(Second, 40.5f, 67.5f, 4.6f, Color(0xFFA02860)); dot(Second, 51f, 62.5f, 4.6f, Color(0xFFA02860))
            line(Second, 19.5f, 84f, 25.5f, 81.2f, 2.6f); line(Second, 29.5f, 84f, 35.5f, 81.2f, 2.6f)
            for (k in 0..4) line(Second, 40f + k * 4f, 94.5f - k * 0.4f, 45f + k * 3.6f, 84.5f + k * 0.6f, 1.5f, Color(0xFF8F8C86))
        } },
        // Wide and indigo, round shoulders, the screen in a dark frame.
        "gba" to { sketch(0xFF5D55A8, 0xFF9C9CC4, 0xFF20202A, screen = 0xFF8FD0CF, light = 0xFFDADAEA) {
            path(Second, "M 7,8 Q 9,1 19,1 L 27,1 L 27,9 L 7,12 Z"); path(Second, "M 93,8 Q 91,1 81,1 L 73,1 L 73,9 L 93,12 Z")
            path(Body, "M 23,2 L 77,2 Q 80,2 82,4 C 92,4 99,9 99.5,19 C 100.5,31 98,43 91,50 Q 88,53 83,52.6 L 72,51.5 Q 50,55 28,51.5 L 17,52.6 Q 12,53 9,50 C 2,43 -0.5,31 0.5,19 C 1,9 8,4 18,4 Q 20,2 23,2 Z")
            path(Dark, "M 26,7 L 74,7 Q 77,7 77,10 L 77,40 Q 50,45.5 23,40 L 23,10 Q 23,7 26,7 Z")
            box(Screen, 30f, 11f, 70f, 37f, 0.6f)
            dpad(12.3f, 21f, 5.6f, Light)
            dot(Light, 84f, 24f, 3.9f); dot(Light, 92f, 19.5f, 3.9f)
            dot(Light, 18f, 35f, 1.6f); dot(Light, 18f, 41f, 1.6f)
            for (k in 0..3) line(Dark, 82f + k * 2.6f, 43f - k * 1.2f, 85f + k * 2.6f, 37f - k * 1.2f, 1.1f)
            dot(Light, 91.5f, 11.5f, 1f, green)
        } },
        // Two halves on a hinge, the upper screen the wider one, a slide pad over the plus.
        "n3ds" to { sketch(0xFF17A2B8, 0xFF0F7F92, 0xFF1B1D24, screen = 0xFF7FC7E8, light = 0xFFE6EDF0) {
            box(Body, 0f, 0f, 100f, 53f, 6f); box(Dark, 3f, 2.6f, 97f, 50f, 4f)
            box(Screen, 17f, 6f, 83f, 45.6f, 0.8f)
            dot(Second, 50f, 3.9f, 0.9f)
            for (k in 0..2) { dot(Second, 9.5f, 20f + k * 4f, 1.1f); dot(Second, 90.5f, 20f + k * 4f, 1.1f) }
            box(Second, 6f, 52f, 26f, 58f, 2f); box(Second, 74f, 52f, 94f, 58f, 2f); box(Second, 28f, 52.5f, 72f, 57.5f, 2f)
            box(Body, 0f, 56f, 100f, 109f, 6f); box(Dark, 3f, 59f, 97f, 106f, 4f, Color(0xFF23262E))
            box(Screen, 25f, 61.5f, 75f, 97.5f, 0.8f, Color(0xFF9AD8C8))
            dot(Light, 13.8f, 71f, 6.4f, Color(0xFFA9B4BA)); dot(Second, 13.8f, 71f, 4.3f, Color(0xFF6D777D))
            dpad(13.8f, 89f, 5f, Light)
            diamond(86.2f, 73.5f, 5f, 2.7f, Light)
            box(Light, 38f, 100.6f, 47f, 103f, 0.8f, Color(0xFF8B959B)); box(Light, 49f, 100.6f, 58f, 103f, 0.8f, Color(0xFF8B959B)); box(Light, 60f, 100.6f, 69f, 103f, 0.8f, Color(0xFF8B959B))
        } },
        // Pale grey, a big round lid between two round buttons, a card slot over each socket.
        "psx" to { sketch(0xFFC6C5C6, 0xFFAFAEB2, 0xFF3B3B42, light = 0xFFE4E3E4) {
            poly(Body, 9f, 0f, 91f, 0f, 100f, 42f, 0f, 42f)
            oval(Second, 50f, 20f, 29.5f, 18.5f); oval(Light, 50f, 19.2f, 27.5f, 17f); oval(Body, 50f, 19.2f, 22f, 13.2f)
            box(Second, 44f, 33.5f, 56f, 37.5f, 1f)
            for (x in listOf(13f, 87f)) { oval(Second, x, 31f, 6.6f, 5f); oval(Light, x, 30.3f, 5.2f, 3.8f) }
            ribs(Second, 13.5f, 5f, 23f, 14f, 5, 0.9f); ribs(Second, 77f, 5f, 86.5f, 14f, 5, 0.9f)
            corners(Body, 0f, 42f, 100f, 65f, 0f, 0f, 3f, 3f)
            box(Second, 0f, 42f, 100f, 44f)
            for (x in listOf(11f, 57f)) { box(Dark, x, 46.6f, x + 32f, 49.6f, 0.8f); box(Second, x, 52f, x + 32f, 62f, 3f); box(Dark, x + 2.5f, 54f, x + 29.5f, 60f, 2f); ribs(Light, x + 6f, 56.5f, x + 26f, 57.5f, 8, 0.9f) }
            dot(Light, 21f, 38.5f, 1f, green)
        } },
        // The black tower: ribbed side, two stacked slabs in front, on its blue stand.
        "ps2" to { sketch(0xFF2F323F, 0xFF1F212C, 0xFF0D0E13, light = 0xFF7F8596) {
            poly(Second, 0f, 10f, 42f, 0f, 42f, 100f, 0f, 91f)
            for (k in 0..8) line(Dark, 5f, 17f + k * 8.4f, 37f, 10.5f + k * 9.6f, 2.6f)
            box(Body, 42f, 0f, 64f, 100f, 0.8f); box(Dark, 64f, 1f, 66.5f, 99f); box(Body, 66.5f, 4f, 82f, 96f, 0.8f)
            box(Dark, 47f, 5f, 59f, 64f, 0.8f); line(Light, 53f, 8f, 53f, 61f, 1f, Color(0xFF3F6FE0))
            box(Dark, 47.5f, 69f, 58.5f, 76f, 1f); box(Dark, 47.5f, 79f, 58.5f, 86f, 1f)
            dot(Light, 53f, 91.5f, 1.8f, Color(0xFF4C8DFF)); dot(Light, 53f, 96f, 1.2f, green)
            for (y in listOf(8f, 50f)) { box(Dark, 69.5f, y, 72.5f, y + 17f, 0.6f); box(Dark, 69.5f, y + 20f, 79f, y + 38f, 2.5f); slats(Light, 73.5f, y + 24f, 75f, y + 34f, 5, 1f) }
            poly(Second, -4f, 97f, 40f, 101f, 86f, 99f, 90f, 105f, 42f, 109f, -8f, 103f, c = Color(0xFF3355C9))

        } },
        // Long and glossy, almost all screen, a row of small buttons under it.
        "psp" to { sketch(0xFF24252D, 0xFF3C3E49, 0xFF0C0C10, screen = 0xFF4E8FD0, light = 0xFFC4C8D2) {
            path(Second, "M 11,3 L 25,0 L 25,5 L 9,7 Z"); path(Second, "M 89,3 L 75,0 L 75,5 L 91,7 Z")
            box(Body, 0f, 1f, 100f, 44f, 21.5f)
            path(Second, "M 21,2.5 L 79,2.5 L 79,42.5 L 21,42.5 Z")
            box(Dark, 21.6f, 3f, 78.4f, 36.6f, 1f); box(Screen, 23.6f, 5f, 76.4f, 35f, 0.4f)
            dpad(11f, 17f, 6f, Light, Color(0xFF8B909D)); dot(Dark, 11f, 31.5f, 3.9f); dot(Light, 11f, 31.5f, 2.6f, Color(0xFF7C818E))
            dot(Dark, 89f, 17f, 9f); diamond(89f, 17f, 4.9f, 2.4f, Light)
            for (k in 0..6) box(Light, 25f + k * 7.3f, 38.3f, 30f + k * 7.3f, 40.8f, 1.2f, Color(0xFF8B909D))
            dot(Light, 90f, 32f, 0.9f, green)
        } },
        // White and square, one great round lid, an orange light in front and four sockets.
        "dreamcast" to { sketch(0xFFECE9E3, 0xFFD2CEC6, 0xFF55534F, light = 0xFFFBFAF7) {
            path(Body, "M 13,0 L 87,0 Q 90,0 91,3 L 100,46 L 0,46 L 9,3 Q 10,0 13,0 Z")
            oval(Second, 50f, 22f, 36f, 20.5f); oval(Light, 50f, 21f, 34f, 19f)
            path(Second, "M 20,28 Q 50,46 80,28", 1f)
            oval(Second, 50f, 18f, 4.5f, 2.4f)
            box(Second, 12f, 39.5f, 22f, 43f, 1.7f); box(Second, 78f, 39.5f, 88f, 43f, 1.7f)
            path(Light, "M 50,40 L 53.6,45 L 46.4,45 Z", c = Color(0xFFFF8A2A))
            corners(Body, 0f, 46f, 100f, 67f, 0f, 0f, 5f, 5f)
            box(Second, 0f, 46f, 100f, 48f)
            for (x in listOf(17f, 39f, 61f, 83f)) { box(Second, x - 9f, 50.5f, x + 9f, 63.5f, 3f); path(Dark, "M ${x - 6},53 L ${x + 6},53 L ${x + 6},58.5 L ${x + 3.4f},61.2 L ${x - 3.4f},61.2 L ${x - 6},58.5 Z"); line(Light, x - 3f, 56.6f, x + 3f, 56.6f, 0.9f) }
        } },
    )

    // ---- What the games come on ----

    private val games: Map<String, () -> Sketch> = mapOf(
        // Tall and grey, five grooves over the label.
        "nes" to { sketch(0xFF9A989B, 0xFF7E7C80, 0xFF3A393E, screen = 0xFFD9553F, light = 0xFFE9E6DF) {
            path(Body, "M 4,0 L 82,0 L 86,4 L 86,92 L 74,92 L 74,100 L 12,100 L 12,92 L 0,92 L 0,4 Z")
            slats(Second, 4f, 6f, 20f, 26f, 5, 2.2f)
            box(Light, 24f, 3f, 81f, 72f, 1f); box(Screen, 27f, 6f, 78f, 58f, 0.6f); poly(Dark, 27f, 58f, 50f, 30f, 62f, 46f, 68f, 40f, 78f, 58f); dot(Light, 66f, 19f, 6f, Color(0xFFFFD76A))
            path(Second, "M 40,84 L 46,92 L 34,92 Z")
        } },
        // The American cartridge: square shoulders, a wide label over its raised middle.
        "snes" to { sketch(0xFFB7B5BD, 0xFF97959F, 0xFF3A3742, screen = 0xFF6D5BB0, light = 0xFFEDEBF2) {
            path(Body, "M 18,0 L 82,0 L 84,8 L 100,8 L 100,64 L 90,64 L 90,68 L 10,68 L 10,64 L 0,64 L 0,8 L 16,8 Z")
            ribs(Second, 4.5f, 14f, 11.5f, 58f, 3, 2f); ribs(Second, 88.5f, 14f, 95.5f, 58f, 3, 2f)
            box(Light, 17f, 6f, 83f, 42f, 2f); box(Screen, 19.5f, 8.5f, 80.5f, 39.5f, 1.4f); path(Dark, "M 19.5,39.5 L 40,20 L 52,32 L 62,24 L 80.5,39.5 Z"); dot(Light, 67f, 16f, 4f, Color(0xFFFFE08A))
            box(Second, 30f, 50f, 70f, 62f, 2f)
        } },
        // Rounded over the top, a curved grip under the label.
        "n64" to { sketch(0xFF85878F, 0xFF6B6D75, 0xFF33343B, screen = 0xFF2F9E62, light = 0xFFECEDF0) {
            path(Body, "M 0,64 L 0,22 C 0,8 14,0 50,0 C 86,0 100,8 100,22 L 100,64 L 90,64 L 90,70 L 10,70 L 10,64 Z")
            path(Light, "M 14,50 L 14,20 C 14,12 26,8 50,8 C 74,8 86,12 86,20 L 86,50 Z"); path(Screen, "M 17,47 L 17,21 C 17,15 28,11 50,11 C 72,11 83,15 83,21 L 83,47 Z")
            path(Dark, "M 17,47 L 36,26 L 47,38 L 60,24 L 83,47 Z"); dot(Light, 70f, 20f, 4f, Color(0xFFFFE08A))
            path(Second, "M 26,56 Q 50,62 74,56 L 74,60 Q 50,66 26,60 Z")
        } },
        "gc" to { ConsoleArtMedia.disc(0xFFC9CCDA, 0xFF9B8FE0, 40f) },
        // The little card with its clipped corner and grip.
        "switch" to { sketch(0xFF2B2C33, 0xFF43454F, 0xFF17181C, screen = 0xFFE8463C, light = 0xFFF3F3F6) {
            corners(Body, 0f, 0f, 68f, 100f, 6f, 6f, 9f, 9f); box(Light, 7f, 14f, 61f, 82f, 2f); box(Screen, 9.5f, 25f, 58.5f, 79.5f, 1f)
            line(Dark, 13f, 19.5f, 40f, 19.5f, 2.4f); path(Dark, "M 9.5,79.5 L 27,52 L 37,66 L 46,56 L 58.5,79.5 Z"); dot(Light, 45f, 38f, 6f, Color(0xFFFFD76A))
            path(Second, "M 26,92 L 42,92 L 34,97 Z"); line(Second, 22f, 6.5f, 46f, 6.5f, 2.6f)
        } },
        // The grey square cartridge: an oval hollow at its head, a notch in one corner.
        "gb" to { sketch(0xFFB4B1AA, 0xFF98958E, 0xFF3B3A40, screen = 0xFF86B04E, light = 0xFFEFEDE6) {
            path(Body, "M 4,0 L 78,0 L 78,8 L 86,8 L 86,96 Q 86,100 82,100 L 4,100 Q 0,100 0,96 L 0,4 Q 0,0 4,0 Z")
            box(Second, 12f, 6f, 72f, 20f, 7f); slats(Second, 2f, 6f, 9f, 20f, 4, 1.6f)
            box(Light, 12f, 28f, 74f, 86f, 3f); box(Screen, 15f, 31f, 71f, 83f, 2f); path(Dark, "M 15,83 L 34,56 L 47,70 L 56,60 L 71,83 Z"); dot(Light, 57f, 44f, 6f)
            path(Second, "M 37,90 L 49,90 L 43,96 Z")
        } },
        // Half as tall as it is wide, a lip along the top.
        "gba" to { sketch(0xFF4B4B57, 0xFF62626F, 0xFF22222A, screen = 0xFF6C5CE0, light = 0xFFEFEFF4) {
            path(Body, "M 0,3 Q 0,0 3,0 L 97,0 Q 100,0 100,3 L 100,12 L 95,16 L 95,57 L 88,60 L 12,60 L 5,57 L 5,16 L 0,12 Z")
            box(Second, 20f, 2.5f, 80f, 9f, 3f); box(Light, 12f, 14f, 88f, 50f, 3f); box(Screen, 15f, 17f, 85f, 47f, 2f)
            path(Dark, "M 15,47 L 36,26 L 50,38 L 62,28 L 85,47 Z"); dot(Light, 72f, 25f, 4.4f, Color(0xFFFFD76A)); path(Second, "M 46,53 L 54,53 L 50,57.5 Z")
        } },
        // A small white card, its tab to one side.
        "n3ds" to { sketch(0xFFE4E6EA, 0xFFC5C9D0, 0xFF3A3D46, screen = 0xFFE8475A, light = 0xFFFFFFFF) {
            path(Body, "M 4,0 L 78,0 Q 82,0 82,4 L 82,14 L 90,14 L 90,24 L 82,24 L 82,92 Q 82,96 78,96 L 4,96 Q 0,96 0,92 L 0,4 Q 0,0 4,0 Z")
            box(Second, 6f, 5f, 76f, 88f, 2f); box(Screen, 8f, 18f, 74f, 86f, 1f); line(Dark, 12f, 11.5f, 44f, 11.5f, 2.6f)
            path(Dark, "M 8,86 L 30,54 L 44,70 L 56,58 L 74,86 Z"); dot(Light, 58f, 36f, 7f)
        } },
        // The disc with the black underside.
        "psx" to { ConsoleArtMedia.disc(0xFF2B2C3A, 0xFF565A86, rim = 0xFFB9BDD2) },
        "ps2" to { ConsoleArtMedia.disc(0xFF6F8FDB, 0xFFA9C2FF) },
        // A small disc in its own clear shell.
        "psp" to { sketch(0xFFDADDE5, 0xFFB9BECB, 0xFF2A2B33, screen = 0xFF4C70B8, light = 0xFFF6F7FA) {
            path(Body, "M 6,24 C 12,8 28,0 48,0 C 76,0 96,20 96,46 L 96,92 Q 96,98 90,98 L 6,98 Q 0,98 0,92 L 0,46 Q 0,34 6,24 Z")
            dot(Second, 48f, 48f, 41f); dot(Screen, 48f, 48f, 37.5f); path(Light, "M 48,48 L 24,20 Q 40,6 60,13 Z", c = Color(0xFF8FB0E8))
            dot(Light, 48f, 48f, 13f); dot(Dark, 48f, 48f, 6f); box(Second, 8f, 86f, 26f, 93f, 1.5f); box(Second, 70f, 86f, 88f, 93f, 1.5f)
        } },
        // Two zones on one disc, a ring between them.
        "dreamcast" to { sketch(0xFFD9DCE4, 0xFFFFB27A, 0xFF24252D, light = 0xFFF6F7FA) {
            dot(Body, 50f, 50f, 48f); wedge(Second, 50f, 50f, 48f, 228f, 50f); wedge(Second, 50f, 50f, 48f, 48f, 50f)
            ring(Dark, 50f, 50f, 26f, 26f, 2.6f, Color(0xFF8C909E)); dot(Body, 50f, 50f, 24f, Color(0xFFB9BECB)); dot(Light, 50f, 50f, 15f); dot(Body, 50f, 50f, 10f); dot(Dark, 50f, 50f, 6.4f)
        } },
    )

    // ---- Controllers ----

    private val controllers: Map<String, () -> Sketch> = mapOf(
        "nes" to { sketch(0xFFD3D0C9, 0xFF26252B, 0xFF17161B, light = 0xFFB9B6AF) {
            box(Body, 0f, 0f, 100f, 43f, 2f); box(Second, 4f, 8f, 96f, 39f, 1.5f)
            slats(Light, 36f, 11.5f, 61f, 36f, 4, 3f, Color(0xFF8D8A8C)); box(Body, 35f, 25f, 62f, 33f, 1.5f)
            line(Dark, 39.5f, 29f, 45f, 29f, 3f); line(Dark, 51.5f, 29f, 57f, 29f, 3f)
            dpad(18f, 23.5f, 9f, Light); dpad(18f, 23.5f, 7.6f)
            box(Body, 65f, 17f, 78f, 30f, 1.5f); box(Body, 80.5f, 17f, 93.5f, 30f, 1.5f); dot(Light, 71.5f, 23.5f, 4.8f, red); dot(Light, 87f, 23.5f, 4.8f, red)
        } },
        "snes" to { sketch(0xFFD4D2DB, 0xFFB3B0BE, 0xFF3F3C48, light = 0xFFEDECF2) {
            line(Second, 16f, 4f, 32f, 2.6f, 5f); line(Second, 68f, 2.6f, 84f, 4f, 5f)
            path(Body, "M 22,2 L 78,2 C 92,2 100,12 100,24 C 100,37 91,46 79,46 C 71,46 66,41 61,40 L 39,40 C 34,41 29,46 21,46 C 9,46 0,37 0,24 C 0,12 8,2 22,2 Z")
            dot(Second, 78f, 24f, 18f); dpad(22f, 24f, 9f)
            line(Dark, 42f, 27f, 46f, 22.5f, 2.8f); line(Dark, 51f, 27f, 55f, 22.5f, 2.8f)
            line(Light, 70f, 20f, 76f, 14f, 9f); line(Light, 80f, 34f, 86f, 28f, 9f)
            diamond(78f, 24f, 9f, 3.8f, Dark, listOf(Color(0xFF9C8FD0), Color(0xFF5B48A6), Color(0xFF5B48A6), Color(0xFF9C8FD0)))
        } },
        "n64" to { sketch(0xFFB9BBC2, 0xFF9A9CA5, 0xFF3A3B43, light = 0xFFE3E4E8) {
            path(Body, "M 22,4 Q 50,-4 78,4 C 92,6 100,18 99,34 L 95,66 C 93,76 83,76 80,67 L 73,46 L 61,46 L 57,84 C 55,95 45,95 43,84 L 39,46 L 27,46 L 20,67 C 17,76 7,76 5,66 L 1,34 C 0,18 8,6 22,4 Z")
            dpad(17f, 24f, 7.5f); dot(Second, 50f, 44f, 9.5f); dot(Dark, 50f, 44f, 6.8f, Color(0xFF5B5D66)); dot(Light, 50f, 44f, 3.6f)
            dot(Light, 50f, 20f, 3.2f, red); dot(Light, 73f, 32f, 4f, Color(0xFF3458C8)); dot(Light, 66f, 24f, 4f, Color(0xFF2E9E57))
            diamond(84f, 20f, 5.4f, 2.7f, Light, listOf(Color(0xFFF2C230), Color(0xFFF2C230), Color(0xFFF2C230), Color(0xFFF2C230)))
        } },
        "gc" to { sketch(0xFF6A5BB5, 0xFF574A9C, 0xFF2B2546, light = 0xFFCFCBE3) {
            line(Second, 16f, 5f, 28f, 3.6f, 6f, Color(0xFFB9B4D0)); line(Second, 72f, 3.6f, 84f, 5f, 6f, Color(0xFFB9B4D0))
            path(Body, "M 23,4 C 34,4 38,9 50,9 C 62,9 66,4 77,4 C 91,4 99,14 100,30 L 98,62 C 97,75 86,76 82,66 L 77,50 L 66,58 C 60,62 56,56 55,50 L 45,50 C 44,56 40,62 34,58 L 23,50 L 18,66 C 14,76 3,75 2,62 L 0,30 C 1,14 9,4 23,4 Z")
            dot(Second, 20f, 24f, 11f); dot(Light, 20f, 24f, 7.6f, Color(0xFFB9BCC6)); dot(Second, 20f, 24f, 4f, Color(0xFF8E919C))
            dpad(36f, 45f, 6f, Light, Color(0xFFB9BCC6)); dot(Light, 64f, 45f, 6.6f, Color(0xFFF2C230))
            dot(Light, 80f, 25f, 6.6f, Color(0xFF36B37E)); dot(Light, 70f, 31f, 3.4f, red); path(Light, "M 74,14 Q 81,10.5 87,15", 4f, Color(0xFFC3C6CF)); path(Light, "M 90.5,20 Q 93,26 90,32", 4f, Color(0xFFC3C6CF)); dot(Light, 50f, 24f, 2.2f)
        } },
        // The pair of halves in their grip.
        "switch" to { sketch(0xFF34363D, 0xFF00B4DA, 0xFF17181C, light = 0xFFF1F2F5) {
            val right = Color(0xFFFF4B45)
            for (x in listOf(0f, 52f)) {
                val left = x == 0f
                box(Dark, if (left) 36f else 48f, 8f, if (left) 40f else 52f, 94f, 1f)
                corners(Second, x, 0f, x + 36f, 100f, if (left) 19f else 2f, if (left) 2f else 19f, if (left) 2f else 19f, if (left) 19f else 2f, if (left) null else right)
                val m = x + 18f; val stick = if (left) 28f else 58f; val four = if (left) 58f else 28f
                dot(Dark, m, stick, 10.5f); dot(Body, m, stick, 7f); diamond(m, four, 8.4f, 3.9f, Dark)
                if (left) { line(Dark, m + 7f, 10f, m + 14f, 10f, 2.4f); box(Dark, m + 5f, 76f, m + 12f, 83f, 1.6f) } else { dpad(m - 10f, 10f, 3.6f); dot(Dark, m - 8f, 79.5f, 4f); dot(Light, m - 8f, 79.5f, 2.2f) }
            }

        } },
        "psx" to { pad(0xFFC6C5C6, 0xFFAFAEB2, 0xFF3B3B42, sticks = false) },
        "ps2" to { pad(0xFF2A2C38, 0xFF3D404F, 0xFF101117, sticks = true) },
        "dreamcast" to { sketch(0xFFECE9E3, 0xFFD2CEC6, 0xFF55534F, screen = 0xFF9DB7A0, light = 0xFFFBFAF7) {
            path(Body, "M 24,6 C 34,0 66,0 76,6 C 92,8 100,20 98,40 L 92,68 C 89,79 78,77 76,66 L 72,54 Q 50,60 28,54 L 24,66 C 22,77 11,79 8,68 L 2,40 C 0,20 8,8 24,6 Z")
            box(Second, 37f, 2f, 63f, 34f, 3f); box(Screen, 40f, 6f, 60f, 22f, 1f); path(Light, "M 50,42 L 53.5,47 L 46.5,47 Z", c = Color(0xFFFF8A2A))
            dot(Second, 18f, 22f, 8f); dot(Light, 18f, 22f, 5.6f, Color(0xFFB9B6AF)); dpad(22f, 41f, 7f)
            diamond(80f, 26f, 6.4f, 3.7f, Light, listOf(Color(0xFF3FAE62), Color(0xFF3B74D8), red, Color(0xFFF2C230)))
        } },
    )

    /** The two-handled pad: with two sticks between the handles, or none. */
    private fun pad(body: Long, second: Long, dark: Long, sticks: Boolean) = sketch(body, second, dark, light = 0xFFC9CBD3) {
        line(Second, 14f, 4f, 28f, 3f, 6f); line(Second, 72f, 3f, 86f, 4f, 6f)
        path(Body, "M 22,4 C 32,4 34,9 40,9 L 60,9 C 66,9 68,4 78,4 C 90,4 95,14 97,28 L 100,58 C 100,71 89,74 84,63 L 75,45 L 25,45 L 16,63 C 11,74 0,71 0,58 L 3,28 C 5,14 10,4 22,4 Z")
        dot(Second, 21f, 24f, 13f); dot(Second, 79f, 24f, 13f)
        dpad(21f, 24f, 8f); diamond(79f, 24f, 7.4f, 3.5f, Dark)
        box(Dark, 41f, 23f, 47f, 26.4f, 1f); path(Dark, "M 53,22.6 L 59,24.7 L 53,26.8 Z")
        if (sticks) for (x in listOf(37f, 63f)) { dot(Dark, x, 41f, 8.4f); dot(Second, x, 41f, 6f); dot(Dark, x, 41f, 3.4f) }
    }
}
