package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** The rest of the machines most people have (ConsoleArt.kt has the first of them). */
/**
 * Where a system's hero plays: a place from its time and its way of being played (a wood-panelled den, an arcade, a
 * train window, a desk with a tape deck), 160 wide and 90 high, its ground at 66. Each art set paints them its own way
 * (SetArt.kt): Second is far off, Body nearer, Dark the nearest, Screen and Light are what shines.
 */
internal object SceneArt {
    /** Which place, by system. */
    internal val where: Map<String, String> = buildMap {
        fun seat(place: String, ids: String) = ids.split(' ').forEach { put(it, place) }
        seat("den", "atari2600 channelf odyssey2 intellivision vc4000 arcadia colecovision atari5200")
        seat("shapes", "nes mastersystem atari7800 sg1000 fds vectrex pcengine supergrafx")
        seat("hills", "snes genesis neogeo sega32x segacd pcenginecd neogeocd uzebox")
        seat("polygons", "psx n64 saturn 3do atarijaguar pcfx cdimono1 virtualboy")
        seat("city", "ps2 gc xbox dreamcast")
        seat("room", "wii wiiu xbox360 pico")
        seat("waves", "ps3 ps4 windows android")
        seat("glass", "gb gameandwatch ngp pokemini supervision megaduck wonderswan arduboy")
        seat("train", "gba nds psp psvita gamegear atarilynx ngpc wonderswancolor")
        seat("park", "switch switch2 n3ds gbc")
        seat("hall", "arcade naomi atomiswave model3 stv")
        seat("desk", "c64 msx amiga atarist zxspectrum zx81 amstradcpc bbcmicro apple2 pet plus4 vic20 x1 ports")
        seat("office", "dos pc88 pc98 x68000 palm j2me ngage")
        seat("code", "pico8 tic80 wasm4 lowresnx chip8")
        seat("ridge", "doom"); seat("castle", "quake"); seat("works", "quake2"); seat("cave", "cavestory"); seat("road", "cannonball"); seat("jungle", "flashback")
        seat("village", "easyrpg"); seat("harbour", "scummvm"); seat("frames", "flash"); seat("night", "moonlight"); seat("cinema", "videos"); seat("shelves", "books")
    }

    private val made = java.util.concurrent.ConcurrentHashMap<String, Sketch>()
    fun placeOf(id: String): String = where[id.lowercase()] ?: "shapes"
    fun of(id: String): Sketch = placeOf(id).let { p -> made.getOrPut(p) { places.getValue(p)() } }

    private fun SketchPen.ground(top: Float = 66f) {
        box(Body, 0f, top, 160f, 90f)
    }
    private fun SketchPen.tree(x: Float, y: Float, k: Float) {
        box(Dark, x - k * 1.2f, y - k * 9f, x + k * 1.2f, y); dot(Body, x, y - k * 14f, k * 7f); dot(Body, x - k * 5f, y - k * 10f, k * 5f); dot(Body, x + k * 5f, y - k * 10f, k * 5f); dot(Second, x + k * 2f, y - k * 16f, k * 2.6f)
    }
    private fun SketchPen.cloud(x: Float, y: Float, k: Float) {
        path(Second, "M ${x - k * 9f},$y Q ${x - k * 12f},${y - k * 5f} ${x - k * 6f},${y - k * 5f} Q ${x - k * 4f},${y - k * 10f} ${x + k},${y - k * 8f} Q ${x + k * 6f},${y - k * 10f} ${x + k * 7f},${y - k * 5f} Q ${x + k * 12f},${y - k * 4f} ${x + k * 10f},$y Z")
    }
    private fun SketchPen.cube(x: Float, y: Float, k: Float) {
        poly(Second, x, y - k, x + k, y - k * 0.5f, x, y, x - k, y - k * 0.5f); poly(Body, x - k, y - k * 0.5f, x, y, x, y + k, x - k, y + k * 0.5f); poly(Dark, x + k, y - k * 0.5f, x, y, x, y + k, x + k, y + k * 0.5f)
    }

    val places: Map<String, () -> Sketch> = mapOf(
        // Wood panels, a sunburst on the wall, a globe lamp and a striped rug.
        "den" to { sketch(0xFF8A5A34, 0xFFA97243, 0xFF4A2E1B, screen = 0xFFE58A2C, light = 0xFFF6D28B) {
            for (k in 0..19) line(Second, 4f + k * 8f, 0f, 4f + k * 8f, 64f, 0.7f)
            for ((r, i) in listOf(34f to 0, 27f to 1, 20f to 2, 13f to 3)) wedge(if (i % 2 == 0) Screen else Light, 38f, 64f, r, 180f, 180f)
            box(Dark, 0f, 63f, 160f, 66f); ground(); oval(Dark, 96f, 78f, 58f, 9f); oval(Screen, 96f, 78f, 48f, 7f); oval(Light, 96f, 78f, 36f, 5f); oval(Body, 96f, 78f, 25f, 3.4f)
            line(Dark, 148f, 66f, 148f, 24f, 1.4f); oval(Dark, 148f, 67f, 7f, 1.6f); dot(Light, 148f, 18f, 9f); box(Dark, 68f, 12f, 96f, 32f, 1f); box(Second, 70f, 14f, 94f, 30f); path(Screen, "M 70,30 Q 76,18 82,24 Q 88,30 94,20 L 94,30 Z")
        } },
        // Big flat shapes, zigzags and squiggles thrown together.
        "shapes" to { sketch(0xFFE0523B, 0xFF4E79C9, 0xFF2A2A3A, screen = 0xFFF2C230, light = 0xFFF7F3E8) {
            dot(Second, 30f, 30f, 22f); dot(Light, 30f, 30f, 15f); poly(Screen, 58f, 8f, 84f, 22f, 60f, 36f); path(Dark, "M 6,72 L 14,62 L 22,72 L 30,62 L 38,72 L 46,62 L 54,72", 2.4f); path(Body, "M 92,10 Q 98,2 104,10 Q 110,18 116,10 Q 122,2 128,10 Q 134,18 140,10", 2.8f)
            box(Body, 132f, 26f, 156f, 50f, 1f); for (k in 0..4) line(Light, 134f, 30f + k * 4f, 154f, 30f + k * 4f, 1f); wedge(Second, 0f, 90f, 24f, 270f, 90f); for (y in 0..3) for (x in 0..5) dot(Dark, 66f + x * 5f, 46f + y * 5f, 0.9f); ring(Screen, 146f, 72f, 12f, 12f, 3f); poly(Second, 40f, 90f, 62f, 74f, 84f, 90f); box(Dark, 100f, 82f, 130f, 85f, 1.5f); box(Dark, 106f, 76f, 130f, 79f, 1.5f)
        } },
        // Hills in steps, three deep, with blocky clouds over a chequered strip.
        "hills" to { sketch(0xFF3FAE62, 0xFF6FB7E8, 0xFF2A6B45, screen = 0xFFF6C95A, light = 0xFFFFFFFF) {
            for ((x, y) in listOf(126f to 8f, 122f to 12f, 122f to 16f, 122f to 20f, 126f to 24f)) box(Screen, x, y, 270f - x, y + 4f)
            for ((x, y) in listOf(16f to 12f, 70f to 20f)) { box(Light, x, y, x + 24f, y + 4f); box(Light, x + 4f, y - 4f, x + 16f, y); box(Light, x - 4f, y + 4f, x + 30f, y + 8f) }
            for (k in 0..15) { val h = listOf(10, 16, 24, 32, 36, 32, 22, 14, 10, 18, 28, 38, 42, 34, 22, 12)[k]; box(Second, k * 10f, 66f - h, k * 10f + 10.2f, 66f) }
            for (k in 0..19) { val h = listOf(4, 8, 14, 18, 18, 14, 8, 4, 2, 4, 10, 16, 20, 20, 16, 10, 6, 4, 8, 12)[k]; box(Body, k * 8f, 66f - h, k * 8f + 8.2f, 66f) }
            ground(); for (k in 0..19) box(Dark, k * 8f, if (k % 2 == 0) 70f else 78f, k * 8f + 8f, if (k % 2 == 0) 78f else 86f); for (x in listOf(8f, 58f, 66f, 150f)) { box(Dark, x, 58f, x + 2f, 66f); box(Screen, x - 2f, 54f, x + 4f, 58f) }
        } },
        // Mountains of flat triangles, a wire globe and cubes adrift.
        "polygons" to { sketch(0xFF6A5FC0, 0xFF9A8EE8, 0xFF3A3478, screen = 0xFF46C7D9, light = 0xFFF2EFFF) {
            for ((x, h, w) in listOf(Triple(22f, 34f, 30f), Triple(66f, 46f, 38f), Triple(118f, 38f, 34f), Triple(152f, 28f, 26f))) { poly(Second, x - w, 66f, x, 66f - h, x - w * 0.1f, 66f); poly(Body, x, 66f - h, x + w * 0.45f, 66f - h * 0.4f, x - w * 0.1f, 66f); poly(Dark, x + w * 0.45f, 66f - h * 0.4f, x + w, 66f, x - w * 0.1f, 66f); poly(Light, x, 66f - h, x + w * 0.14f, 66f - h * 0.8f, x - w * 0.2f, 66f - h * 0.8f) }
            ring(Screen, 36f, 22f, 14f, 14f, 0.8f); ring(Screen, 36f, 22f, 5f, 14f, 0.6f); ring(Screen, 36f, 22f, 10f, 14f, 0.6f); line(Screen, 22f, 22f, 50f, 22f, 0.6f); line(Screen, 24f, 15f, 48f, 15f, 0.6f); line(Screen, 24f, 29f, 48f, 29f, 0.6f)
            cube(92f, 14f, 5f); cube(142f, 20f, 7f); cube(8f, 44f, 4f); ground(); for (k in 0..6) { val x = k * 27f - 6f; poly(Second, x, 90f, x + 13f, 66f, x + 27f, 90f) }
        } },
        // Blocks as tall as the night, their windows lit, streaks of light between them.
        "city" to { sketch(0xFF3A4A80, 0xFF5B70B8, 0xFF1C2444, screen = 0xFF5FD0F2, light = 0xFFFFE6A6) {
            for ((x, h) in listOf(2f to 30f, 20f to 44f, 38f to 26f, 58f to 50f, 78f to 34f, 98f to 56f, 118f to 40f, 138f to 48f)) box(Second, x, 66f - h, x + 15f, 66f)
            for ((x, h) in listOf(-4f to 18f, 14f to 26f, 46f to 32f, 70f to 20f, 108f to 28f, 130f to 22f, 146f to 34f)) { box(Body, x, 66f - h, x + 18f, 66f); poly(Dark, x + 18f, 66f - h, x + 22f, 63f - h, x + 22f, 66f, x + 18f, 66f); poly(Second, x, 66f - h, x + 4f, 63f - h, x + 22f, 63f - h, x + 18f, 66f - h); for (r in 0..4) for (c in 0..2) if (r * 6f < h - 9f && (r * 3 + c) % 4 != 0) box(Light, x + 2.6f + c * 5f, 69f - h + r * 6f, x + 5.4f + c * 5f, 72f - h + r * 6f) }
            box(Dark, 0f, 66f, 160f, 90f); for (y in listOf(70f, 75f, 82f)) { line(Screen, y - 60f, y, y + 30f, y, 0.9f); line(Light, y + 44f, y + 1.6f, y + 74f, y + 1.6f, 0.9f) }; line(Screen, 0f, 14f, 60f, 6f, 0.7f); line(Screen, 90f, 9f, 160f, 2f, 0.7f)
        } },
        // A bright living room: the big window, a plant, the sofa and the low shelf under the screen.
        "room" to { sketch(0xFFC9D3E0, 0xFFE4EBF4, 0xFF7D8CA6, screen = 0xFF7CC8F0, light = 0xFFFFFFFF) {
            box(Light, 14f, 6f, 62f, 46f, 2f); box(Screen, 16f, 8f, 60f, 44f, 1f); cloud(36f, 24f, 1.2f); path(Body, "M 16,44 Q 28,32 40,38 Q 52,42 60,34 L 60,44 Z"); line(Light, 38f, 8f, 38f, 44f, 1.4f); box(Dark, 10f, 46f, 66f, 48f, 1f)
            box(Dark, 88f, 58f, 158f, 66f, 1f); box(Body, 90f, 60f, 122f, 64f); box(Body, 124f, 60f, 156f, 64f); ground(); oval(Second, 70f, 80f, 60f, 7f)
            path(Dark, "M 4,66 L 6,54 L 16,54 L 18,66 Z"); for (d in listOf("M 11,54 Q 2,44 -4,42 Q 4,40 11,50 Z", "M 11,54 Q 12,38 8,28 Q 18,36 13,52 Z", "M 11,54 Q 20,44 26,46 Q 20,52 11,54 Z")) path(Body, d); line(Dark, 146f, 0f, 146f, 12f, 1f); path(Dark, "M 136,20 Q 146,4 156,20 Z"); oval(Light, 146f, 20f, 6f, 1.4f)
            path(Dark, "M -4,90 L -4,76 Q 0,70 6,74 L 6,80 L 46,80 L 46,74 Q 52,70 56,76 L 56,90 Z")
        } },
        // Wide ribbons of light crossing, and lights out of focus.
        "waves" to { sketch(0xFF3D67C9, 0xFF6FA3F2, 0xFF22408C, screen = 0xFF8CE0FF, light = 0xFFFFFFFF) {
            path(Second, "M 0,40 C 40,14 70,64 110,36 C 130,22 146,28 160,20 L 160,44 C 140,48 130,40 108,54 C 72,76 42,34 0,62 Z"); path(Body, "M 0,58 C 34,40 66,80 104,58 C 130,44 148,52 160,46 L 160,66 C 142,70 126,62 102,74 C 66,92 32,58 0,78 Z"); path(Dark, "M 0,76 C 40,62 80,94 120,74 C 140,66 150,70 160,66 L 160,90 L 0,90 Z")
            for ((y, w) in listOf(36f to 0.8f, 40f to 0.4f, 45f to 0.4f)) path(Screen, "M 0,$y C 40,${y - 26} 70,${y + 24} 110,${y - 4} C 130,${y - 18} 146,${y - 12} 160,${y - 20}", w)
            for ((x, y, r) in listOf(Triple(18f, 16f, 7f), Triple(36f, 26f, 4f), Triple(60f, 12f, 9f), Triple(92f, 18f, 5f), Triple(128f, 10f, 7f), Triple(148f, 60f, 5f), Triple(74f, 82f, 4f))) ring(Light, x, y, r, r, 0.6f); for ((x, y) in listOf(26f to 34f, 80f to 8f, 112f to 22f, 144f to 32f, 50f to 56f)) dot(Light, x, y, 1.1f)
        } },
        // Behind the glass of a little screen, everything is dots.
        "glass" to { sketch(0xFF7F8F5E, 0xFFA7B583, 0xFF3C4A2C, screen = 0xFFC3CFA0, light = 0xFFE5ECD0) {
            box(Dark, 6f, 5f, 154f, 85f, 6f); box(Screen, 13f, 11f, 147f, 79f, 1.4f)
            for (k in 0..32) { val h = listOf(2, 3, 5, 6, 6, 5, 4, 3, 2, 2, 3, 4, 6, 8, 9, 9, 8, 6, 5, 3, 2, 2, 3, 5, 7, 7, 6, 4, 3, 2, 2, 3, 4)[k]; for (r in 0 until h) box(if (r == h - 1) Body else Second, 14f + k * 4f, 66f - r * 4f, 17.4f + k * 4f, 69.4f - r * 4f) }
            for (k in 0..32) box(Dark, 14f + k * 4f, 70f, 17.4f + k * 4f, 73.4f); for (k in 0..32) if (k % 3 != 1) box(Body, 14f + k * 4f, 74f, 17.4f + k * 4f, 77.4f)
            for ((x, y) in listOf(5 to 2, 6 to 2, 7 to 2, 4 to 3, 5 to 3, 6 to 3, 7 to 3, 8 to 3, 18 to 4, 19 to 4, 20 to 4, 17 to 5, 18 to 5, 19 to 5, 20 to 5, 21 to 5)) box(Body, 14f + x * 4f, 10f + y * 4f, 17.4f + x * 4f, 13.4f + y * 4f)
            for (k in 0..4) box(Dark, 18f + k * 5f, 14f, 21f + k * 5f, 17f); box(Dark, 124f, 14f, 142f, 17f); path(Light, "M 13,40 L 46,11 L 62,11 L 13,56 Z", 0.5f)
        } },
        // A seat by the window: poles, fields and a far town go by.
        "train" to { sketch(0xFF6FAE7C, 0xFFA8CDE8, 0xFF47505F, screen = 0xFFCBE6F7, light = 0xFFFFFFFF) {
            box(Screen, 6f, 4f, 154f, 62f, 8f); cloud(34f, 20f, 1.3f); cloud(112f, 16f, 1f); path(Second, "M 6,50 Q 30,30 56,40 Q 80,26 104,38 Q 130,28 154,42 L 154,58 L 6,58 Z"); for (k in 0..5) { box(Body, 60f + k * 7f, 38f - (k * 5 % 9), 65f + k * 7f, 50f) }
            path(Body, "M 6,48 Q 50,42 90,48 Q 126,52 154,46 L 154,54 Q 154,62 146,62 L 14,62 Q 6,62 6,54 Z"); for (x in listOf(24f, 78f, 132f)) { line(Dark, x, 10f, x, 60f, 1.2f); line(Dark, x - 6f, 15f, x + 6f, 15f, 1f) }; path(Dark, "M 6,18 Q 16,20 24,15 Q 52,26 78,15 Q 106,26 132,15 Q 144,20 154,18", 0.5f)
            corners(Dark, 0f, 0f, 160f, 4f, 0f, 0f, 0f, 0f); box(Dark, 0f, 62f, 160f, 67f); box(Second, 0f, 67f, 160f, 90f); path(Dark, "M 0,90 L 0,74 Q 0,68 8,68 L 40,68 Q 48,68 48,76 L 48,90 Z"); path(Body, "M 4,90 L 4,78 Q 4,73 10,73 L 38,73 Q 44,73 44,78 L 44,90 Z"); path(Light, "M 22,4 L 40,4 L 14,48 L 6,48 L 6,32 Z", 0.5f); ring(Dark, 104f, 9f, 4f, 5f, 1.2f)
        } },
        // Out on the grass: a tree, a kite, a bench under the clouds.
        "park" to { sketch(0xFF66B56B, 0xFFDDF0FA, 0xFF3A6E55, screen = 0xFFF2685A, light = 0xFFFFE28A) {
            dot(Light, 136f, 16f, 9f); cloud(30f, 20f, 1.4f); cloud(86f, 14f, 1f); cloud(118f, 30f, 0.8f); path(Dark, "M 0,66 Q 26,46 58,58 Q 92,44 124,56 Q 146,48 160,54 L 160,70 L 0,70 Z"); ground(64f); path(Second, "M 60,90 Q 84,76 78,64 L 88,64 Q 104,76 92,90 Z")
            tree(18f, 72f, 2.2f); tree(150f, 66f, 1.5f); poly(Screen, 66f, 10f, 74f, 20f, 66f, 34f, 58f, 20f); line(Light, 66f, 10f, 66f, 34f, 0.6f); line(Light, 58f, 20f, 74f, 20f, 0.6f); path(Dark, "M 66,34 Q 58,44 64,50 Q 70,56 60,64", 0.6f); box(Dark, 34f, 64f, 58f, 66f, 0.6f); box(Dark, 34f, 58f, 58f, 60f, 0.6f); line(Dark, 37f, 58f, 37f, 72f, 1f); line(Dark, 55f, 58f, 55f, 72f, 1f); for ((x, y) in listOf(110f to 80f, 122f to 74f, 134f to 84f, 48f to 84f, 10f to 82f)) { dot(Screen, x, y, 1.3f); dot(Light, x, y, 0.5f) }
        } },
        // The arcade at night: cabinets down both sides, their screens the only light.
        "hall" to { sketch(0xFF3B2C78, 0xFF5B47A8, 0xFF1A1238, screen = 0xFF46D6F2, light = 0xFFFF6FB5) {
            poly(Dark, 0f, 0f, 160f, 0f, 100f, 28f, 60f, 28f); for (k in 0..3) { val y = 4f + k * 6f; val w = 34f - k * 7f; line(Light, 80f - w, y, 80f + w, y, 1.4f - k * 0.3f) }; box(Second, 60f, 28f, 100f, 54f); box(Screen, 66f, 34f, 94f, 40f, 1f)
            for (k in 0..3) for (side in listOf(-1f, 1f)) { val near = k * k * 2.2f + k * 9f; val x = 80f + side * (22f + near); val w = 8f + k * 4f; val top = 26f - k * 6f; val b = 56f + k * 8f; box(if (k % 2 == 0) Body else Second, minOf(x, x + side * w), top, maxOf(x, x + side * w), b, 1f); val a = x + side * w * 0.15f; val z = x + side * w * 0.85f; box(Screen, minOf(a, z), top + (b - top) * 0.2f, maxOf(a, z), top + (b - top) * 0.45f, 0.6f); box(Light, minOf(a, z), top + (b - top) * 0.05f, maxOf(a, z), top + (b - top) * 0.13f, 0.6f); box(Dark, minOf(x, x + side * w), top + (b - top) * 0.53f, maxOf(x, x + side * w), top + (b - top) * 0.6f) }
            poly(Dark, 60f, 54f, 100f, 54f, 170f, 90f, -10f, 90f); for ((x, y, k) in listOf(Triple(70f, 62f, 1f), Triple(88f, 66f, 1.3f), Triple(58f, 72f, 1.6f), Triple(104f, 74f, 1.8f), Triple(78f, 80f, 2f), Triple(40f, 84f, 2f), Triple(126f, 84f, 2f))) { ring(Light, x, y, k * 1.6f, k * 0.8f, 0.5f); poly(Screen, x + k * 3f, y, x + k * 5f, y - k, x + k * 5f, y + k) }
        } },
        // A desk by the window at dusk: the shelf with its boxes, the lamp, tapes in a pile, a wire across.
        "desk" to { sketch(0xFFB08A5E, 0xFF7C93B8, 0xFF5A4530, screen = 0xFFF2B75A, light = 0xFFFFF0C8) {
            box(Second, 58f, 6f, 104f, 46f, 1f); dot(Screen, 88f, 34f, 8f); for (k in 0..7) line(Light, 58f, 9f + k * 4.6f, 104f, 9f + k * 4.6f, 1.2f); box(Dark, 4f, 30f, 48f, 32.4f); for ((k, h) in listOf(14f, 17f, 12f, 16f, 15f, 11f, 17f, 13f).withIndex()) box(if (k % 3 == 0) Screen else if (k % 3 == 1) Body else Second, 7f + k * 4.6f, 30f - h, 11f + k * 4.6f, 30f, 0.4f)
            line(Dark, 146f, 66f, 146f, 36f, 1.4f); line(Dark, 146f, 36f, 134f, 22f, 1.4f); path(Dark, "M 124,26 L 134,14 L 142,24 Z"); path(Light, "M 124,27 L 142,25 L 154,62 L 112,62 Z", 0.4f); oval(Dark, 146f, 66f, 8f, 1.8f); ground(); box(Dark, 0f, 66f, 160f, 68.4f)
            for (k in 0..3) { val y = 60f - k * 5f; val x = 12f + listOf(0f, 2f, -1f, 1.4f)[k]; box(if (k % 2 == 0) Second else Screen, x, y + 1f, x + 22f, y + 5.8f, 0.6f); box(Light, x + 3f, y + 2.2f, x + 14f, y + 4.6f, 0.3f) }; path(Dark, "M 0,80 Q 30,72 52,80 Q 76,88 104,78 Q 132,70 160,80", 1f)
        } },
        // Later, tidier: binders, a wall clock, a city map of notes and the glow of the monitor.
        "office" to { sketch(0xFF7E8CA6, 0xFFB5C0D3, 0xFF3C465C, screen = 0xFF62D0A2, light = 0xFFFFF6D6) {
            for (k in 0..15) line(Second, k * 11f, 0f, k * 11f, 64f, 0.4f); ring(Dark, 132f, 18f, 10f, 10f, 1.6f); line(Dark, 132f, 18f, 132f, 11f, 1.2f); line(Dark, 132f, 18f, 138f, 20f, 1.2f); box(Dark, 8f, 8f, 60f, 40f, 1f); box(Second, 10f, 10f, 58f, 38f)
            for ((x, y, c) in listOf(Triple(14f, 13f, 0), Triple(26f, 16f, 1), Triple(40f, 12f, 0), Triple(18f, 25f, 1), Triple(33f, 26f, 0), Triple(46f, 24f, 1))) { box(if (c == 0) Light else Screen, x, y, x + 9f, y + 8f); line(Dark, x + 1.6f, y + 3f, x + 7f, y + 3f, 0.5f); line(Dark, x + 1.6f, y + 5f, x + 5.4f, y + 5f, 0.5f) }
            box(Dark, 70f, 36f, 116f, 38f); for (k in 0..6) { box(if (k % 2 == 0) Body else Second, 72f + k * 6f, 16f, 77.4f + k * 6f, 36f, 0.4f); box(Light, 73.4f + k * 6f, 20f, 76f + k * 6f, 25f) }; ground(); box(Dark, 0f, 66f, 160f, 68f); path(Light, "M 12,66 L 14,56 L 22,56 L 24,66 Z"); for (x in listOf(16f, 18f, 20f)) line(Dark, x, 57f, x + (x - 18f), 47f, 0.9f)
        } },
        // Sprites, their palette and the code that moves them.
        "code" to { sketch(0xFF2B4A7F, 0xFF3F6BB0, 0xFF16233F, screen = 0xFFFF77A8, light = 0xFFFFEC9E) {
            box(Dark, 6f, 6f, 82f, 84f); for ((k, w) in listOf(20f, 34f, 46f, 28f, 0f, 24f, 50f, 38f, 16f, 0f, 30f, 42f, 22f).withIndex()) if (w > 0f) { val x = 12f + (k % 4) * 4f; box(if (k % 3 == 0) Screen else Second, x, 11f + k * 5.4f, x + w * 0.4f, 13.6f + k * 5.4f); box(Light, x + w * 0.45f, 11f + k * 5.4f, x + w, 13.6f + k * 5.4f) }; box(Screen, 12f, 78f, 15f, 81f)
            box(Dark, 90f, 6f, 154f, 54f); for (y in 0..7) for (x in 0..7) { if (listOf("#......#", "##....##", "########", "#.####.#", "########", "###..###", ".######.", "..####..")[y][x] == '#') box(if ((x + y) % 3 == 0) Light else Body, 102f + x * 5f, 10f + y * 5f, 106.6f + x * 5f, 14.6f + y * 5f) }
            for (k in 0..15) box(listOf(Body, Second, Screen, Light)[(k * 7 + k / 4) % 4], 90f + (k % 8) * 8f, 60f + (k / 8) * 8f, 97f + (k % 8) * 8f, 67f + (k / 8) * 8f); box(Second, 90f, 79f, 154f, 84f)
        } },
        // Red rock under two moons.
        "ridge" to { sketch(0xFF8C2F22, 0xFFC4553A, 0xFF4A1510, screen = 0xFFFFA24A, light = 0xFFFFE0A8) {
            dot(Light, 124f, 16f, 8f); dot(Screen, 104f, 10f, 3f); path(Second, "M 0,66 L 8,40 L 16,46 L 24,26 L 34,44 L 42,38 L 54,56 L 66,32 L 74,42 L 82,30 L 96,54 L 108,40 L 120,50 L 132,34 L 142,46 L 150,38 L 160,52 L 160,66 Z"); path(Body, "M 0,66 L 0,54 L 14,58 L 26,48 L 40,60 L 58,52 L 76,62 L 98,54 L 118,62 L 138,52 L 160,60 L 160,70 L 0,70 Z")
            ground(); for ((x, y, w) in listOf(Triple(18f, 74f, 14f), Triple(66f, 72f, 10f), Triple(108f, 80f, 18f), Triple(146f, 73f, 9f), Triple(40f, 85f, 16f))) { oval(Dark, x, y, w, w * 0.18f); oval(Screen, x, y + 0.4f, w * 0.7f, w * 0.1f) }; for (x in listOf(6f, 88f, 152f)) { path(Dark, "M ${x - 4},66 L ${x - 1},44 L ${x + 3},40 L ${x + 4},66 Z") }
        } },
        // An old keep: arches, a banner each, torches between.
        "castle" to { sketch(0xFF6B5238, 0xFF8E7250, 0xFF2E2216, screen = 0xFFFF9A3A, light = 0xFFFFE0A0) {
            for (y in 0..7) for (x in 0..9) box(Body, x * 17f - (y % 2) * 8f, y * 8.4f, x * 17f + 16f - (y % 2) * 8f, y * 8.4f + 7.6f, 0.6f); for (x in listOf(28f, 80f, 132f)) { path(Dark, "M ${x - 13},66 L ${x - 13},32 Q ${x - 13},14 $x,10 Q ${x + 13},14 ${x + 13},32 L ${x + 13},66 Z"); path(Second, "M ${x - 13},66 L ${x - 13},32 Q ${x - 13},14 $x,10 Q ${x + 13},14 ${x + 13},32 L ${x + 13},66", 2f) }
            for (x in listOf(54f, 106f)) { line(Dark, x, 40f, x, 30f, 1.8f); path(Screen, "M ${x - 3},30 Q ${x - 4},24 $x,18 Q ${x + 4},24 ${x + 3},30 Z"); path(Light, "M ${x - 1.4f},30 Q ${x - 2f},27 $x,23 Q ${x + 2f},27 ${x + 1.4f},30 Z") }; for (x in listOf(3f, 157f)) { box(Screen, x - 5f, 14f, x + 5f, 40f); poly(Screen, x - 5f, 40f, x + 5f, 40f, x, 46f) }; box(Second, 0f, 66f, 160f, 90f); for (k in -4..4) line(Dark, 80f + k * 14f, 66f, 80f + k * 30f, 90f, 0.7f); line(Dark, 0f, 74f, 160f, 74f, 0.7f)
        } },
        // Girders, pipes, a turning fan and a lift.
        "works" to { sketch(0xFF55604E, 0xFF7D8A70, 0xFF272D23, screen = 0xFFE8862A, light = 0xFFFFD08A) {
            for (x in listOf(20f, 70f, 120f)) { box(Second, x, 0f, x + 6f, 66f); for (y in 0..5) { line(Dark, x + 6f, y * 11f, x + 50f, y * 11f + 11f, 0.8f) } }; box(Body, 0f, 10f, 160f, 16f); box(Body, 0f, 20f, 160f, 23f); for (x in listOf(8f, 52f, 104f, 148f)) box(Dark, x, 8f, x + 4f, 25f, 0.6f)
            dot(Dark, 46f, 42f, 15f); for (k in 0..4) wedge(Second, 46f, 42f, 12.6f, k * 72f, 38f); dot(Dark, 46f, 42f, 3f); ring(Screen, 46f, 42f, 15f, 15f, 0.8f); box(Dark, 96f, 30f, 118f, 66f, 0.6f); for (k in 0..4) box(Screen, 98f, 33f + k * 6.6f, 116f, 36f + k * 6.6f); ground(); for (k in 0..13) poly(if (k % 2 == 0) Screen else Dark, k * 12f, 66f, k * 12f + 6f, 66f, k * 12f + 2f, 70f, k * 12f - 4f, 70f); for (x in listOf(30f, 86f, 140f)) dot(Light, x, 5f, 2f)
        } },
        // Under the ground: hanging rock, a pool, plants that glow.
        "cave" to { sketch(0xFF3D4E7C, 0xFF5B74AE, 0xFF1C2542, screen = 0xFF62D9A8, light = 0xFFC6FFE4) {
            path(Second, "M 0,20 Q 40,44 80,24 Q 120,8 160,30 L 160,66 L 0,66 Z"); path(Dark, "M 0,0 L 160,0 L 160,22 L 152,34 L 146,18 L 136,26 L 128,12 L 112,18 L 104,32 L 96,14 L 80,18 L 72,10 L 58,22 L 50,38 L 42,18 L 28,24 L 20,14 L 10,30 L 0,20 Z"); ground(); for ((x, h) in listOf(12f to 16f, 34f to 9f, 100f to 7f, 150f to 14f)) poly(Dark, x - 5f, 66f, x, 66f - h, x + 5f, 66f)
            oval(Screen, 74f, 74f, 28f, 4f); oval(Light, 68f, 73.4f, 12f, 1f); for ((x, h) in listOf(24f to 12f, 48f to 8f, 116f to 13f, 136f to 9f)) { path(Body, "M $x,68 Q ${x - 3},${68 - h * 0.6f} $x,${68 - h}", 1f); oval(Screen, x, 68f - h, 4f, 2.6f); dot(Light, x, 67f - h, 1f) }; for ((x, y) in listOf(30f to 46f, 64f to 42f, 88f to 50f, 122f to 40f, 146f to 48f)) dot(Light, x, y, 0.7f)
        } },
        // The coast road, palms either side, the sun ahead.
        "road" to { sketch(0xFFE8C37A, 0xFF58C0EE, 0xFF3C4250, screen = 0xFFFF6A4D, light = 0xFFFFFFFF) {
            dot(Screen, 80f, 40f, 17f); box(Second, 0f, 44f, 160f, 52f); for (k in 0..4) line(Light, 8f + k * 32f, 48f, 24f + k * 32f, 48f, 0.6f); ground(52f); poly(Dark, 74f, 52f, 86f, 52f, 136f, 90f, 24f, 90f); for ((y, w, h) in listOf(Triple(55f, 0.7f, 3f), Triple(61f, 1.2f, 5f), Triple(70f, 2f, 7f), Triple(82f, 3f, 8f))) poly(Light, 80f - w * 0.7f, y, 80f + w * 0.7f, y, 80f + w, y + h, 80f - w, y + h)
            for ((x, y, k) in listOf(Triple(52f, 54f, 1f), Triple(108f, 54f, 1f), Triple(24f, 66f, 2f), Triple(136f, 66f, 2f))) { path(Dark, "M $x,$y Q ${x + k},${y - k * 9} ${x + k * 2},${y - k * 17}", k * 1.1f); val tx = x + k * 2f; val ty = y - k * 17f; for ((dx, dy) in listOf(-8f to 1f, -6f to -5f, 1f to -7f, 7f to -4f, 8f to 2f)) path(Body, "M $tx,$ty Q ${tx + dx * k * 0.5f},${ty + (dy - 4f) * k * 0.6f} ${tx + dx * k},${ty + dy * k * 0.6f}", k * 1.3f, Color(0xFF3E9A5C)) }
        } },
        // Leaves as large as a door, a ruin of steel behind.
        "jungle" to { sketch(0xFF2E7A55, 0xFF4FA878, 0xFF123A2A, screen = 0xFF58E0E8, light = 0xFFD8FFE6) {
            poly(Second, 90f, 66f, 96f, 14f, 118f, 14f, 126f, 66f); box(Screen, 100f, 22f, 114f, 26f); box(Screen, 99f, 32f, 116f, 36f); line(Dark, 107f, 14f, 107f, 2f, 1f); dot(Screen, 107f, 2f, 1.6f); for ((x, w) in listOf(14f to 5f, 60f to 4f, 146f to 6f)) box(Dark, x, 0f, x + w, 68f); for ((x, l) in listOf(30f to 34f, 76f to 24f, 134f to 40f)) path(Body, "M $x,0 Q ${x + 5},${l * 0.5f} $x,$l", 1f); ground()
            for ((x, y, d) in listOf(Triple(0f, 84f, 1f), Triple(44f, 88f, -1f), Triple(160f, 86f, -1f), Triple(120f, 90f, 1f), Triple(0f, 22f, 1f), Triple(160f, 24f, -1f))) for (k in 0..3) { val a = 0.3f + k * 0.42f; val ex = x + d * 30f * kotlin.math.cos(a); val ey = y - 26f * kotlin.math.sin(a); val nx = 5f * kotlin.math.sin(a); val ny = 5f * kotlin.math.cos(a); path(if (k % 2 == 0) Dark else Second, "M $x,$y Q ${(x + ex) / 2 - d * nx},${(y + ey) / 2 - ny} $ex,$ey Q ${(x + ex) / 2 + d * nx},${(y + ey) / 2 + ny} $x,$y Z") }
        } },
        // A village from above: roofs, a well, a path between the trees.
        "village" to { sketch(0xFF7DB35F, 0xFFA8D084, 0xFF47733A, screen = 0xFFE0654A, light = 0xFFF7E7C0) {
            box(Body, 0f, 0f, 160f, 90f); for (y in 0..5) for (x in 0..9) if ((x * 5 + y * 3) % 4 == 0) box(Second, x * 16f + 4f, y * 16f + 4f, x * 16f + 8f, y * 16f + 6f); path(Light, "M 0,60 L 48,60 L 48,74 L 160,74 L 160,84 L 38,84 L 38,70 L 0,70 Z"); for ((x, y) in listOf(12f to 22f, 60f to 14f, 118f to 8f)) { box(Light, x + 2f, y + 14f, x + 28f, y + 32f); poly(Screen, x, y + 16f, x + 6f, y, x + 24f, y, x + 30f, y + 16f); slats(Dark, x + 5f, y + 5f, x + 25f, y + 11f, 2, 0.6f); box(Dark, x + 12f, y + 22f, x + 18f, y + 32f, 1f); box(Second, x + 21f, y + 20f, x + 26f, y + 25f) }
            for ((x, y) in listOf(50f to 14f, 52f to 34f, 100f to 26f, 104f to 48f, 154f to 40f, 6f to 84f, 152f to 62f)) { box(Dark, x - 1f, y, x + 1f, y + 5f); dot(Dark, x, y - 2f, 5.4f); dot(Second, x - 1.4f, y - 3.4f, 2.4f) }; oval(Dark, 80f, 62f, 6f, 4f); oval(Light, 80f, 60f, 6f, 4f); oval(Second, 80f, 60f, 3.6f, 2.2f)
        } },
        // An island by moonlight, a lantern on the pier, a boat at rest.
        "harbour" to { sketch(0xFF3B6E8F, 0xFF5C93B5, 0xFF16293A, screen = 0xFFFFC65A, light = 0xFFFFF3C4) {
            dot(Light, 44f, 20f, 11f); for ((x, y) in listOf(12f to 10f, 70f to 14f, 92f to 6f, 134f to 12f, 20f to 36f, 152f to 26f)) dot(Light, x, y, 0.7f); path(Second, "M 84,56 Q 96,30 112,34 Q 122,18 134,30 Q 150,36 160,56 Z"); box(Dark, 124f, 38f, 132f, 48f); poly(Dark, 122f, 39f, 128f, 33f, 134f, 39f); box(Screen, 126.4f, 41f, 129.6f, 45f); box(Body, 0f, 56f, 160f, 90f); for ((y, w) in listOf(59f to 9f, 63f to 14f, 68f to 10f, 74f to 16f)) line(Light, 44f - w, y, 44f + w, y, 0.9f)
            path(Dark, "M 60,66 L 100,66 L 94,75 L 66,75 Z"); line(Dark, 80f, 66f, 80f, 38f, 1.2f); path(Second, "M 82,40 L 98,62 L 82,62 Z"); path(Second, "M 78,44 L 78,62 L 66,62 Z"); box(Dark, 0f, 76f, 56f, 80f); for (x in listOf(6f, 28f, 50f)) box(Dark, x, 70f, x + 3f, 90f); line(Dark, 51.6f, 70f, 51.6f, 58f, 1f); dot(Screen, 51.6f, 57f, 2.6f)
        } },
        // Windows opened over one another, a drawing in each.
        "frames" to { sketch(0xFFFFFFFF, 0xFFD5DCE8, 0xFF4A5468, screen = 0xFF7ED0F2, light = 0xFFFF8A3C) {
            for ((x, y, k) in listOf(Triple(8f, 8f, 0), Triple(60f, 20f, 1), Triple(20f, 46f, 2), Triple(104f, 6f, 2), Triple(96f, 50f, 0))) { box(Dark, x, y, x + 50f, y + 36f, 2f); box(Body, x + 1f, y + 6f, x + 49f, y + 35f, 1f); for (c in 0..2) dot(if (c == 0) Light else Second, x + 4f + c * 4f, y + 3f, 1.2f); box(Second, x + 18f, y + 1.6f, x + 46f, y + 4.4f, 1.4f)
                if (k == 0) { box(Screen, x + 4f, y + 9f, x + 46f, y + 32f); dot(Light, x + 16f, y + 22f, 6f); path(Dark, "M ${x + 24},${y + 14} Q ${x + 36},${y + 10} ${x + 42},${y + 26}", 0.8f) } else if (k == 1) { path(Screen, "M ${x + 6},${y + 30} Q ${x + 14},${y + 10} ${x + 24},${y + 20} Q ${x + 34},${y + 30} ${x + 44},${y + 12}", 2f); dot(Light, x + 6f, y + 30f, 2f); dot(Light, x + 44f, y + 12f, 2f) } else { poly(Light, x + 20f, y + 13f, x + 34f, y + 21f, x + 20f, y + 29f); ring(Screen, x + 25f, y + 21f, 11f, 11f, 1.4f) } }
        } },
        // Hills asleep, the moon over them, a beam from the lit window.
        "night" to { sketch(0xFF36427A, 0xFF51609E, 0xFF161C3C, screen = 0xFFB9C8FF, light = 0xFFFFF0C2) {
            dot(Light, 118f, 24f, 14f); dot(Second, 113f, 20f, 3f); dot(Second, 123f, 28f, 2f); for ((x, y) in listOf(10f to 12f, 28f to 26f, 46f to 8f, 66f to 20f, 88f to 10f, 146f to 8f, 152f to 34f, 78f to 36f)) { line(Light, x - 1.4f, y, x + 1.4f, y, 0.4f); line(Light, x, y - 1.4f, x, y + 1.4f, 0.4f) }; path(Second, "M 0,60 Q 30,36 64,52 Q 100,36 130,50 Q 148,46 160,52 L 160,70 L 0,70 Z"); path(Body, "M 0,68 Q 40,50 84,64 Q 126,52 160,66 L 160,90 L 0,90 Z")
            box(Dark, 20f, 50f, 36f, 64f); poly(Dark, 17f, 51f, 28f, 41f, 39f, 51f); box(Light, 25f, 54f, 31f, 59f); for (r in listOf(6f, 11f, 16f)) path(Screen, "M ${33 + r},${56 - r * 0.7f} Q ${33 + r * 1.5f},56 ${33 + r},${56 + r * 0.7f}", 0.9f); path(Dark, "M 0,82 Q 50,68 100,80 Q 136,74 160,82 L 160,90 L 0,90 Z")
        } },
        // The last row: heads of seats, the beam and the big screen.
        "cinema" to { sketch(0xFF7A2230, 0xFFA83445, 0xFF240A12, screen = 0xFFE9EEF8, light = 0xFFFFE6A8) {
            box(Dark, 0f, 0f, 160f, 90f); for (x in listOf(0f, 132f)) for (k in 0..3) box(if (k % 2 == 0) Body else Second, x + k * 7f, 0f, x + k * 7f + 7.2f, 62f); box(Screen, 34f, 8f, 126f, 52f, 1f); path(Second, "M 34,52 L 58,30 L 76,44 L 96,24 L 126,52 Z"); dot(Light, 108f, 18f, 5f); path(Light, "M 34,8 L 80,90 L 126,8", 0.4f)
            for (r in 0..1) for (k in 0..8) { val x = k * 20f - 8f + r * 10f; val y = 64f + r * 11f; corners(if (r == 0) Body else Second, x, y, x + 17f, 92f, 6f, 6f, 0f, 0f); corners(Dark, x + 3f, y + 3f, x + 14f, y + 7f, 2f, 2f, 1f, 1f) }
        } },
        // Shelves to the ceiling and a ladder to reach them.
        "shelves" to { sketch(0xFF8A5F3C, 0xFFB98652, 0xFF3E2817, screen = 0xFF8A4FC0, light = 0xFFF2D28A) {
            box(Dark, 0f, 0f, 160f, 90f); for (r in 0..3) { val y = 20f + r * 22f; for (k in 0..26) { val h = 11f + (k * 7 + r * 5) % 7; val lean = (k + r) % 9 == 4; box(listOf(Body, Screen, Second, Light, Body)[(k * 3 + r) % 5], 2f + k * 6f, y - h, 7f + k * 6f - (if (lean) 1.6f else 0f), y, 0.4f); if (k % 3 == 0) line(Dark, 3.4f + k * 6f, y - h + 3f, 5.6f + k * 6f, y - h + 3f, 0.6f) }; box(Second, 0f, y, 160f, y + 3f) }
            line(Second, 44f, 90f, 62f, 0f, 1.8f); line(Second, 58f, 90f, 76f, 0f, 1.8f); for (k in 0..8) line(Second, 45.6f + k * 2f, 82f - k * 10f, 59.6f + k * 2f, 82f - k * 10f, 1.2f)
        } },
    )
}
