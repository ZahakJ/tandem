package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** The rest of the machines most people have (ConsoleArt.kt has the first of them). */
/** What the rest of the systems' games come on. */
internal object ConsoleArtMedia {
    private val sun = Color(0xFFFFD76A)
    private val metal = Color(0xFFC9A64A)

    /** A label with a game's picture on it. */
    private fun SketchPen.label(l: Float, t: Float, r: Float, b: Float, sky: Color, edge: Float = 3f) {
        box(Light, l, t, r, b, 2f); scene(l + edge, t + edge, r - edge, b - edge, sky)
    }

    /** A disc: [side] is what is seen of it, 0 light caught on the bare side, 1 a printed band, 2 a printed picture. */
    fun disc(shine: Long, tint: Long, r: Float = 48f, rim: Long = 0xFFE9ECF3, side: Int = 0) = sketch(shine, tint, 0xFF1A1B22, light = rim) {
        dot(Body, 50f, 50f, r)
        if (side == 0) { wedge(Second, 50f, 50f, r, 228f, 50f); wedge(Second, 50f, 50f, r, 48f, 50f) }
        if (side == 1) { ring(Second, 50f, 50f, r * 0.72f, r * 0.72f, r * 0.3f); wedge(Light, 50f, 50f, r * 0.87f, 250f, 26f) }
        if (side == 2) { wedge(Second, 50f, 50f, r * 0.96f, 0f, 180f); dot(Light, 50f + r * 0.5f, 50f - r * 0.52f, r * 0.13f, Color(0xFFFFD76A)); path(Dark, "M ${50 - r * 0.93f},50 L ${50 - r * 0.55f},${50 - r * 0.5f} L ${50 - r * 0.2f},50 Z") }
        ring(Light, 50f, 50f, r * 0.42f, r * 0.42f, 0.9f)
        dot(Light, 50f, 50f, r * 0.32f); dot(Body, 50f, 50f, r * 0.22f); dot(Dark, 50f, 50f, r * 0.13f)
    }

    /** The bendy disk in its black sleeve. */
    private fun floppy5(body: Long, second: Long, sky: Long) = sketch(body, second, 0xFF0E0E11, screen = sky, light = 0xFFF1EEE4) {
        box(Body, 0f, 0f, 96f, 96f, 2f); box(Light, 8f, 5f, 62f, 27f, 1f); box(Screen, 8f, 5f, 62f, 11f); line(Dark, 13f, 16f, 50f, 16f, 1.4f, Color(0xFF9A9588)); line(Dark, 13f, 21.4f, 40f, 21.4f, 1.4f, Color(0xFF9A9588))
        dot(Second, 48f, 50f, 15f); dot(Dark, 48f, 50f, 11.6f); dot(Second, 48f, 50f, 9f, Color(0xFF6A5648)); box(Second, 43f, 70f, 53f, 91f, 5f, Color(0xFF6A5648)); box(Dark, 92f, 16f, 97f, 24f); dot(Dark, 66f, 46f, 2f); line(Second, 3f, 3f, 93f, 3f, 1f)
    }

    /** The stiff one with the metal door. */
    private fun floppy3(body: Long, second: Long, sky: Long) = sketch(body, second, 0xFF1B1C22, screen = sky, light = 0xFFF4F4F6) {
        path(Body, "M 4,0 L 86,0 L 94,8 L 94,92 Q 94,96 90,96 L 4,96 Q 0,96 0,92 L 0,4 Q 0,0 4,0 Z"); box(Second, 22f, 0f, 74f, 32f, 1.6f, Color(0xFFC6CAD3)); box(Dark, 54f, 4f, 66f, 27f, 1f); box(Light, 12f, 42f, 82f, 96f, 2f); box(Screen, 12f, 42f, 82f, 54f, 1f); line(Dark, 19f, 63f, 74f, 63f, 1.6f, Color(0xFF9A9FAB)); line(Dark, 19f, 72f, 62f, 72f, 1.6f, Color(0xFF9A9FAB)); line(Dark, 19f, 81f, 68f, 81f, 1.6f, Color(0xFF9A9FAB)); box(Dark, 4f, 86f, 9f, 91f, 0.6f)
    }

    /** A tape: two reels behind a window, the label around it. */
    private fun tape(body: Long, second: Long, sky: Long, paper: Long) = sketch(body, second, 0xFF17181D, screen = sky, light = paper) {
        box(Body, 0f, 0f, 100f, 64f, 4f); box(Light, 7f, 6f, 93f, 46f, 2.6f); box(Screen, 7f, 6f, 93f, 15f, 1.6f); line(Dark, 14f, 10.6f, 54f, 10.6f, 1.6f, Color(0xFFFFFFFF)); box(Second, 7f, 38f, 93f, 42f)
        box(Dark, 24f, 20f, 76f, 36f, 8f); for (x in listOf(33f, 67f)) { dot(Light, x, 28f, 6f); dot(Dark, x, 28f, 3.4f); for (d in listOf("M ${x - 3.6f},28 L ${x + 3.6f},28", "M $x,24.4 L $x,31.6")) path(Light, d, 1.2f) }; box(Second, 43f, 24f, 57f, 32f, 1f, Color(0xFF6A5648)); path(Second, "M 22,64 L 26,50 L 74,50 L 78,64 Z"); dot(Dark, 33f, 58f, 2f); dot(Dark, 67f, 58f, 2f); for ((x, y) in listOf(4f to 4f, 96f to 4f, 4f to 60f, 96f to 60f)) dot(Second, x, y, 1.4f)
    }

    /** A disc in its case, the cover in front. */
    private fun cased(cover: Long, second: Long, sky: Long, spine: Long) = sketch(cover, second, 0xFF15161B, screen = sky, light = 0xFFE6E9F0) {
        dot(Light, 70f, 48f, 38f, Color(0xFFCBD0DC)); wedge(Second, 70f, 48f, 38f, 300f, 46f); dot(Dark, 70f, 48f, 5f); box(Body, 0f, 0f, 84f, 96f, 2f); path(Light, "M 0,2 Q 0,0 2,0 L 9,0 L 9,96 L 2,96 Q 0,96 0,94 Z", c = Color(spine)); box(Second, 14f, 6f, 79f, 20f, 1f); scene(14f, 24f, 79f, 90f)
    }

    val games: Map<String, () -> Sketch> = mapOf(
        "wii" to { disc(0xFFF1F3F7, 0xFFBFE3F7, rim = 0xFFFFFFFF) },
        "wiiu" to { disc(0xFF2C5E9E, 0xFF45B8E8, side = 1) },
        // A little red card, its grip along the top.
        "switch2" to { sketch(0xFFD8322B, 0xFFB02620, 0xFF1A1A1E, screen = 0xFF4A5FA8, light = 0xFFF7F3F2) {
            corners(Body, 0f, 0f, 68f, 100f, 6f, 14f, 9f, 9f); slats(Second, 14f, 6f, 48f, 12f, 3, 1.8f); box(Light, 7f, 20f, 61f, 86f, 2f); box(Second, 7f, 20f, 61f, 28f, 1f); scene(9.6f, 30.6f, 58.4f, 83.6f); path(Light, "M 28,90 L 40,90 L 34,95.6 Z")
        } },
        // See-through purple with a swell at its head.
        "gbc" to { sketch(0xFF8E7BD6, 0xFFB3A5EC, 0xFF2C2650, screen = 0xFFF2913C, light = 0xFFF3F0FF) {
            path(Body, "M 4,2 Q 43,-5 82,2 Q 86,3 86,7 L 86,96 Q 86,100 82,100 L 4,100 Q 0,100 0,96 L 0,7 Q 0,3 4,2 Z"); path(Second, "M 16,8 Q 43,2 70,8 L 70,17 Q 43,24 16,17 Z"); box(Dark, 8f, 24f, 78f, 90f, 2f, Color(0xFF4B8F5E)); label(12f, 28f, 74f, 84f, Color(0xFF35B7C9)); path(Second, "M 37,91 L 49,91 L 43,97 Z")
        } },
        // A small dark card, contacts showing at its foot.
        "nds" to { sketch(0xFF3B3E48, 0xFF565A66, 0xFF17181D, screen = 0xFF4FA3D9, light = 0xFFF1F2F5) {
            path(Body, "M 4,0 L 78,0 Q 82,0 82,4 L 82,84 L 77,89 L 77,94 L 5,94 L 5,89 L 0,84 L 0,4 Q 0,0 4,0 Z"); label(7f, 7f, 75f, 72f, Color(0xFF4FA3D9)); ribs(Light, 14f, 81f, 68f, 91f, 9, 3.4f, metal)
        } },
        // Broad and flat, a wide grip at one end.
        "virtualboy" to { sketch(0xFF35363E, 0xFF4E505B, 0xFF121216, screen = 0xFFC92B33, light = 0xFFECECF0) {
            path(Body, "M 6,0 L 94,0 Q 97,0 97,3 L 97,14 L 100,17 L 100,66 Q 100,70 96,70 L 4,70 Q 0,70 0,66 L 0,17 L 3,14 L 3,3 Q 3,0 6,0 Z"); ribs(Second, 14f, 4f, 86f, 11f, 13, 2f); label(10f, 18f, 90f, 60f, Color(0xFFC92B33))
        } },
        "ps3" to { disc(0xFF4C5E9A, 0xFF8FA6E8, rim = 0xFFD5DCEF, side = 0) },
        "ps4" to { disc(0xFFE4E7EE, 0xFF2E6FD6, side = 2) },
        // The smallest of cards, deep blue.
        "psvita" to { sketch(0xFF24324F, 0xFF3A4D78, 0xFF0E1322, screen = 0xFF4C8DE0, light = 0xFFE8EDF8) {
            path(Body, "M 4,0 L 58,0 L 70,12 L 70,96 Q 70,100 66,100 L 4,100 Q 0,100 0,96 L 0,4 Q 0,0 4,0 Z"); label(8f, 18f, 62f, 74f, Color(0xFF4C8DE0)); box(Second, 14f, 6f, 46f, 11f, 2f); ribs(Light, 14f, 84f, 56f, 94f, 7, 4f, metal)
        } },
        // Black with round shoulders, the label over its brow.
        "genesis" to { sketch(0xFF26272D, 0xFF3C3E47, 0xFF0C0C0F, screen = 0xFF3A6FD0, light = 0xFFEDEEF2) {
            path(Body, "M 10,0 L 90,0 Q 100,4 100,16 L 100,52 Q 100,60 92,62 L 92,72 L 8,72 L 8,62 Q 0,60 0,52 L 0,16 Q 0,4 10,0 Z"); path(Light, "M 20,3 L 80,3 Q 84,3 84,7 L 84,54 Q 84,57 81,57 L 19,57 Q 16,57 16,54 L 16,7 Q 16,3 20,3 Z"); box(Second, 16f, 3f, 84f, 12f, 2f, Color(0xFFD9372F)); scene(19f, 15f, 81f, 54f); ribs(Second, 5f, 18f, 11f, 46f, 3, 1.6f); ribs(Second, 89f, 18f, 95f, 46f, 3, 1.6f)
        } },
        // A black slab, a red bar and an arrow down to its edge.
        "mastersystem" to { sketch(0xFF1D1E22, 0xFF33353D, 0xFF08080A, screen = 0xFF46B06A, light = 0xFFF2F2F5) {
            box(Body, 0f, 0f, 90f, 100f, 3f); slats(Second, 6f, 6f, 84f, 14f, 3, 1.8f); box(Second, 8f, 20f, 82f, 28f, 1f, Color(0xFFD9372F)); label(8f, 30f, 82f, 78f, Color(0xFF46B06A)); path(Light, "M 38,84 L 52,84 L 45,93 Z", c = Color(0xFFD9372F))
        } },
        // Stubby, a step cut at each shoulder.
        "gamegear" to { sketch(0xFF2D2E35, 0xFF454752, 0xFF101014, screen = 0xFF35B7C9, light = 0xFFEDEEF2) {
            path(Body, "M 10,0 L 78,0 L 78,10 L 88,10 L 88,84 Q 88,88 84,88 L 4,88 Q 0,88 0,84 L 0,10 L 10,10 Z"); slats(Second, 20f, 4f, 68f, 9f, 2, 2f); label(9f, 16f, 79f, 74f, Color(0xFF35B7C9)); path(Second, "M 38,78 L 50,78 L 44,84 Z")
        } },
        "saturn" to { disc(0xFFBFC4D2, 0xFF6F86C9, rim = 0xFF3A3C45, side = 1) },
        "segacd" to { disc(0xFF2E3038, 0xFF3A6FD0, side = 2) },
        // Black and tapering, a yellow line under the label.
        "sega32x" to { sketch(0xFF2A2B31, 0xFFF2C230, 0xFF0C0C0F, screen = 0xFF8A4FE0, light = 0xFFEDEEF2) {
            path(Body, "M 14,0 L 86,0 Q 92,0 94,6 L 100,52 Q 100,60 90,60 L 90,72 L 10,72 L 10,60 Q 0,60 0,52 L 6,6 Q 8,0 14,0 Z"); path(Light, "M 20,4 L 80,4 L 84,50 L 16,50 Z"); path(Screen, "M 23,7 L 77,7 L 80,47 L 20,47 Z"); path(Dark, "M 20,47 L 40,22 L 52,36 L 62,26 L 80,47 Z"); dot(Light, 68f, 16f, 4f, sun); line(Second, 16f, 55f, 84f, 55f, 2f)
        } },
        "xbox" to { disc(0xFFDDE3DC, 0xFF6CC22E, side = 1) },
        "xbox360" to { disc(0xFFF0F1EE, 0xFF9BD65A, rim = 0xFFB9BDB8, side = 2) },
        // A token for the slot.
        "arcade" to { sketch(0xFFE3B23C, 0xFFF6D77A, 0xFF7A5314, light = 0xFFFFF2C4) {
            dot(Body, 58f, 56f, 42f, Color(0xFFC08F28)); dot(Body, 46f, 46f, 46f); ring(Dark, 46f, 46f, 39f, 39f, 1.6f, Color(0xFFA97A1E)); for (k in 0..15) { val a = k * 0.3927f; dot(Second, 46f + 42.6f * kotlin.math.cos(a), 46f + 42.6f * kotlin.math.sin(a), 1.5f) }
            box(Dark, 27f, 60f, 65f, 68f, 2f); line(Dark, 46f, 58f, 46f, 34f, 4f); dot(Second, 46f, 30f, 9f); dot(Light, 43f, 27f, 2.6f); oval(Dark, 60f, 58f, 5f, 2.6f)
        } },
        // As large as a video cassette.
        "neogeo" to { sketch(0xFF2A2B31, 0xFF42444E, 0xFF0B0B0D, screen = 0xFF3D6FD1, light = 0xFFEFEFF2) {
            path(Body, "M 4,0 L 96,0 Q 100,0 100,4 L 100,70 L 96,74 L 96,86 L 4,86 L 4,74 L 0,70 L 0,4 Q 0,0 4,0 Z"); box(Second, 0f, 6f, 100f, 10f); label(12f, 14f, 88f, 64f, Color(0xFF3D6FD1)); line(Light, 20f, 69f, 80f, 69f, 1.8f, Color(0xFFD9B45A)); ribs(Second, 14f, 76f, 86f, 83f, 18, 1.8f)
        } },
        // A card as thin as a credit card, gold along its foot.
        "pcengine" to { sketch(0xFFF4F3EF, 0xFFE0772F, 0xFF3A3A40, screen = 0xFFE8743C, light = 0xFFFFFFFF) {
            path(Body, "M 5,0 L 57,0 Q 62,0 62,5 L 62,94 Q 62,100 56,100 L 6,100 Q 0,100 0,94 L 0,5 Q 0,0 5,0 Z"); box(Second, 0f, 9f, 62f, 17f); scene(7f, 22f, 55f, 66f); line(Dark, 8f, 73f, 40f, 73f, 2f); path(Dark, "M 26,78 L 36,78 L 31,83.6 Z"); box(Second, 5f, 86f, 57f, 97f, 1f, metal); ribs(Dark, 11f, 87f, 51f, 96f, 9, 0.9f)
        } },
        // Black, square, a picture on its face and a ribbed top.
        "atari2600" to { sketch(0xFF242428, 0xFF3A3B42, 0xFF0C0C0E, screen = 0xFFE88A3C, light = 0xFFE9E3D2) {
            box(Body, 0f, 0f, 84f, 96f, 3f); ribs(Second, 8f, 3f, 76f, 12f, 15, 1.8f); box(Light, 8f, 16f, 76f, 22f, 0.6f, Color(0xFFE2542E)); label(8f, 24f, 76f, 78f, Color(0xFFE88A3C)); box(Dark, 12f, 90f, 72f, 96f)
        } },
        // Half a hand wide, with a shoulder at one side.
        "wonderswan" to { sketch(0xFFC9CDD8, 0xFFA6ACBB, 0xFF2D2F38, screen = 0xFF8DA07E, light = 0xFFF6F7FA) {
            path(Body, "M 5,0 L 95,0 Q 100,0 100,5 L 100,46 L 94,52 L 94,68 L 6,68 L 6,52 L 0,46 L 0,5 Q 0,0 5,0 Z"); label(10f, 6f, 90f, 48f, Color(0xFF8DA07E)); ribs(Second, 16f, 56f, 84f, 64f, 13, 2.2f, metal)
        } },
        // Two fat corners and a lip, in clear blue.
        "ngpc" to { sketch(0xFF5E86C9, 0xFF83A7E2, 0xFF1E2A44, screen = 0xFFF2C64A, light = 0xFFF1F4FB) {
            path(Body, "M 8,0 L 78,0 Q 86,0 86,8 L 86,70 L 80,76 L 80,88 L 6,88 L 6,76 L 0,70 L 0,8 Q 0,0 8,0 Z"); path(Second, "M 22,0 L 64,0 L 60,8 L 26,8 Z"); label(9f, 13f, 77f, 68f, Color(0xFFF2913C)); ribs(Light, 14f, 78f, 72f, 86f, 10, 3f, metal)
        } },
        "c64" to { floppy5(0xFF26262A, 0xFF4B3B32, 0xFF7C70DA) },
        // Black, long-fronted, with a handle's curve.
        "msx" to { sketch(0xFF2B2C32, 0xFF444650, 0xFF0D0D10, screen = 0xFF4F8FE0, light = 0xFFF0F1F4) {
            path(Body, "M 6,0 L 94,0 L 100,10 L 100,60 L 92,60 L 92,70 L 8,70 L 8,60 L 0,60 L 0,10 Z"); path(Second, "M 30,0 L 70,0 L 66,7 L 34,7 Z"); label(8f, 11f, 92f, 54f, Color(0xFF4F8FE0)); box(Light, 8f, 11f, 92f, 18f, 1f, Color(0xFFD9372F))
        } },
        "amiga" to { floppy3(0xFF3B4FA8, 0xFF5B6FD0, 0xFFE8463C) },
        "dos" to { floppy5(0xFF33343B, 0xFF585A64, 0xFF3FAE62) },
        "windows" to { cased(0xFF2B6FC9, 0xFFBFE0FF, 0xFF7ED0F2, 0xFF17457F) },
        // The card you keep them on.
        "android" to { sketch(0xFF24262C, 0xFF3DAE6A, 0xFF0C0D10, screen = 0xFF3DAE6A, light = 0xFFF2F4F3) {
            path(Body, "M 6,0 L 50,0 L 50,16 L 60,24 L 60,30 L 56,34 L 66,42 L 66,94 Q 66,100 60,100 L 6,100 Q 0,100 0,94 L 0,6 Q 0,0 6,0 Z"); ribs(Light, 9f, 6f, 43f, 18f, 6, 4f, metal); box(Second, 7f, 40f, 59f, 92f, 5f); path(Light, "M 24,54 L 46,66 L 24,78 Z")
        } },
        // The yellow disk, a round window near each end.
        "fds" to { sketch(0xFFF2C230, 0xFFD9A51E, 0xFF2B2418, screen = 0xFFD9372F, light = 0xFFFFF4D0) {
            path(Body, "M 4,0 L 74,0 L 80,6 L 80,90 Q 80,94 76,94 L 4,94 Q 0,94 0,90 L 0,4 Q 0,0 4,0 Z"); box(Light, 8f, 6f, 72f, 36f, 1.4f); scene(10f, 8f, 70f, 34f); dot(Second, 40f, 56f, 13f); dot(Dark, 40f, 56f, 9.6f); dot(Light, 40f, 56f, 4.6f, Color(0xFFB9BDC8)); path(Second, "M 30,74 L 50,74 L 50,94 L 30,94 Z"); box(Dark, 34f, 77f, 46f, 94f, 5f, Color(0xFF6A4A30)); box(Dark, 4f, 80f, 16f, 88f, 1f)
        } },
        "pokemini" to { sketch(0xFF4A4660, 0xFF6A6584, 0xFF1B1926, screen = 0xFFF2C230, light = 0xFFF3F1FA) {
            path(Body, "M 8,0 L 62,0 Q 70,0 70,8 L 70,60 Q 70,66 64,66 L 6,66 Q 0,66 0,60 L 0,8 Q 0,0 8,0 Z"); path(Second, "M 24,0 L 46,0 L 44,6 L 26,6 Z"); label(7f, 10f, 63f, 52f, Color(0xFF6CC76A)); ribs(Light, 12f, 57f, 58f, 63f, 8, 3f, metal)
        } },
        // It holds one game for good, and needs only these.
        "gameandwatch" to { sketch(0xFFC9CDD6, 0xFFE9ECF1, 0xFF5B606C, light = 0xFFFFFFFF) {
            for ((x, y) in listOf(64f to 58f, 36f to 36f)) { dot(Second, x + 3f, y + 6f, 34f, Color(0xFF8B909C)); dot(Body, x, y, 34f); ring(Second, x, y, 28f, 28f, 2f); line(Dark, x - 8f, y, x + 8f, y, 3.4f); line(Dark, x, y - 8f, x, y + 8f, 3.4f) }
        } },
        // The flat card that came after its cartridges.
        "sg1000" to { sketch(0xFFF0EFEA, 0xFF2B4FA8, 0xFF33343A, screen = 0xFF58B0D9, light = 0xFFFFFFFF) {
            box(Body, 0f, 0f, 62f, 98f, 4f); box(Second, 0f, 8f, 62f, 18f); box(Second, 0f, 20f, 62f, 23f, c = Color(0xFFD9643C)); scene(6f, 28f, 56f, 70f); line(Dark, 8f, 77f, 40f, 77f, 2f); box(Dark, 6f, 84f, 56f, 95f, 1f, metal); ribs(Second, 12f, 85f, 50f, 94f, 8, 1f, Color(0xFF7A5E1E))
        } },
        // A picture book that plugs in.
        "pico" to { sketch(0xFFF5C928, 0xFFE0772F, 0xFF27348F, screen = 0xFF7ED0E8, light = 0xFFFFFFFF) {
            box(Dark, 6f, 4f, 96f, 80f, 3f); box(Light, 4f, 2f, 92f, 76f, 2f); box(Body, 0f, 0f, 88f, 74f, 3f); box(Second, 0f, 0f, 9f, 74f, 2f); scene(16f, 18f, 82f, 66f); box(Second, 24f, 5f, 74f, 13f, 3f); box(Dark, 24f, 78f, 70f, 92f, 2f); ribs(Light, 30f, 82f, 64f, 89f, 8, 2.4f, metal)
        } },
        "naomi" to { sketch(0xFFD9DCE3, 0xFF3A6FD0, 0xFF1D2028, screen = 0xFF3FB6E8, light = 0xFFFFFFFF) {
            box(Body, 0f, 0f, 100f, 62f, 3f); box(Second, 0f, 0f, 100f, 9f, 2f); box(Dark, 8f, 62f, 92f, 72f, 1f); ribs(Light, 14f, 63f, 86f, 70f, 18, 2f, metal); label(10f, 15f, 66f, 54f, Color(0xFF3FB6E8)); slats(Second, 74f, 20f, 92f, 50f, 6, 2f, Color(0xFFA9AFBC))
        } },
        "atomiswave" to { sketch(0xFF2B2C33, 0xFFEB6A22, 0xFF0D0D11, screen = 0xFF8A4FE0, light = 0xFFF1F1F4) {
            path(Body, "M 8,0 L 92,0 L 100,12 L 100,64 L 0,64 L 0,12 Z"); path(Second, "M 8,0 L 92,0 L 100,12 L 0,12 Z"); label(12f, 18f, 88f, 56f, Color(0xFF8A4FE0)); box(Dark, 16f, 64f, 84f, 72f); ribs(Light, 20f, 65f, 80f, 71f, 16, 1.8f, metal)
        } },
        // The chips themselves, on their own little board.
        "model3" to { sketch(0xFF23407F, 0xFFC9CCD4, 0xFF14161B, light = 0xFFE9C65A) {
            box(Body, 0f, 0f, 100f, 66f, 2f); for (y in listOf(8f, 26f, 44f)) for (x in listOf(8f, 54f)) { box(Dark, x, y, x + 38f, y + 11f, 0.8f); ribs(Second, x + 3f, y - 1.2f, x + 35f, y - 1.2f, 10, 1.3f); ribs(Second, x + 3f, y + 12.2f, x + 35f, y + 12.2f, 10, 1.3f); box(Light, x + 9f, y + 2.6f, x + 29f, y + 8.4f, 0.6f, if (y == 26f) Color(0xFFF2F2F4) else Color(0xFFF2C230)) }; box(Second, 14f, 66f, 86f, 74f, 1f, metal); ribs(Dark, 18f, 67f, 82f, 73f, 16, 0.9f)
        } },
        "stv" to { sketch(0xFFD23A33, 0xFFA82A25, 0xFF1A1A1E, screen = 0xFF2A63B8, light = 0xFFF4F4F6) {
            path(Body, "M 6,0 L 94,0 L 100,8 L 100,62 L 0,62 L 0,8 Z"); ribs(Second, 12f, 3f, 88f, 9f, 16, 1.8f); label(10f, 14f, 90f, 54f, Color(0xFF2A63B8)); box(Dark, 12f, 62f, 88f, 72f, 1f); ribs(Light, 17f, 64f, 83f, 71f, 16, 2f, metal)
        } },
        "neogeocd" to { disc(0xFF22232A, 0xFFD9B45A, side = 1) },
        "ngp" to { sketch(0xFFA9ADB8, 0xFFC9CCD5, 0xFF24262D, screen = 0xFF8D9481, light = 0xFFF1F2F5) {
            path(Body, "M 8,0 L 78,0 Q 86,0 86,8 L 86,70 L 80,76 L 80,88 L 6,88 L 6,76 L 0,70 L 0,8 Q 0,0 8,0 Z"); path(Second, "M 22,0 L 64,0 L 60,8 L 26,8 Z"); label(9f, 13f, 77f, 68f, Color(0xFF9FA892)); ribs(Dark, 14f, 78f, 72f, 86f, 10, 3f, metal)
        } },
        "pcenginecd" to { disc(0xFFE9E7E0, 0xFFE8743C, side = 1) },
        // The same card, dressed for the bigger machine.
        "supergrafx" to { sketch(0xFFF4F3EF, 0xFF35B7C9, 0xFF3A3A40, screen = 0xFF35B7C9, light = 0xFFFFFFFF) {
            path(Body, "M 5,0 L 57,0 Q 62,0 62,5 L 62,94 Q 62,100 56,100 L 6,100 Q 0,100 0,94 L 0,5 Q 0,0 5,0 Z"); path(Second, "M 0,6 L 62,16 L 62,26 L 0,16 Z"); scene(7f, 30f, 55f, 70f); line(Dark, 8f, 76.6f, 34f, 76.6f, 2f); box(Second, 5f, 86f, 57f, 97f, 1f, metal); ribs(Dark, 11f, 87f, 51f, 96f, 9, 0.9f)
        } },
        "pcfx" to { cased(0xFFDADCE0, 0xFF5B6FD0, 0xFFB79CFF, 0xFF8E93A3) },
        // Big and heavy like its console.
        "atari5200" to { sketch(0xFF2A2A2F, 0xFFB9BCC4, 0xFF0D0D10, screen = 0xFF4F6FD8, light = 0xFFE8EAEE) {
            path(Body, "M 4,0 L 100,0 Q 104,0 104,4 L 104,74 L 96,74 L 96,86 L 8,86 L 8,74 L 0,74 L 0,4 Q 0,0 4,0 Z"); box(Second, 0f, 8f, 104f, 20f); label(12f, 24f, 92f, 68f, Color(0xFF4F6FD8)); box(Dark, 20f, 78f, 84f, 86f)
        } },
        "atari7800" to { sketch(0xFF28282D, 0xFFCDD0D7, 0xFF0C0C0E, screen = 0xFF46B06A, light = 0xFFECEDF1) {
            box(Body, 0f, 0f, 84f, 96f, 3f); ribs(Second, 8f, 3f, 76f, 10f, 15, 1.6f, Color(0xFF45464E)); box(Second, 6f, 14f, 78f, 26f, 1f); line(Light, 10f, 20f, 30f, 20f, 2f, Color(0xFFE0342B)); line(Light, 30f, 20f, 52f, 20f, 2f, Color(0xFFF2C230)); line(Light, 52f, 20f, 74f, 20f, 2f, Color(0xFF3F7BFF)); label(6f, 28f, 78f, 80f, Color(0xFF46B06A)); box(Dark, 12f, 90f, 72f, 96f)
        } },
        // A round tube along its head to pull it out by.
        "atarijaguar" to { sketch(0xFF2F3035, 0xFF494B52, 0xFF0E0F12, screen = 0xFFD9372F, light = 0xFFEDEEF1) {
            path(Body, "M 4,14 L 96,14 L 96,64 Q 96,68 92,68 L 88,68 L 88,78 L 12,78 L 12,68 L 8,68 Q 4,68 4,64 Z"); box(Second, 0f, 0f, 100f, 16f, 8f); line(Light, 8f, 5f, 92f, 5f, 1.8f, Color(0xFF7C7F88)); label(12f, 21f, 88f, 62f, Color(0xFFD9372F))
        } },
        // A stiff card with a curled lip.
        "atarilynx" to { sketch(0xFF55575F, 0xFF74767F, 0xFF17181C, screen = 0xFFE39A3B, light = 0xFFF0F0F3) {
            path(Body, "M 4,6 L 80,6 L 80,92 Q 80,96 76,96 L 8,96 Q 4,96 4,92 Z"); box(Second, 0f, 0f, 84f, 10f, 5f); label(10f, 16f, 74f, 78f, Color(0xFFE39A3B)); ribs(Light, 16f, 84f, 68f, 92f, 10, 3f, metal)
        } },
        "3do" to { disc(0xFFD9C27A, 0xFF3A3A3D, side = 1) },
        "cdimono1" to { disc(0xFFE3E6EC, 0xFF3DDC97, side = 2) },
        "colecovision" to { sketch(0xFF232327, 0xFF3B3C43, 0xFF09090B, screen = 0xFFE8463C, light = 0xFFEDEEF1) {
            path(Body, "M 3,0 L 97,0 Q 100,0 100,3 L 100,58 L 90,68 L 90,76 L 10,76 L 10,68 L 0,58 L 0,3 Q 0,0 3,0 Z"); label(8f, 6f, 92f, 52f, Color(0xFFE8463C)); path(Second, "M 40,57 L 60,57 L 50,66 Z"); for ((k, c) in listOf(0xFFE0342B, 0xFFF2B53A, 0xFF3FAE62, 0xFF3F7BFF).withIndex()) box(Light, 8f + k * 21f, 6f, 29f + k * 21f, 10f, c = Color(c))
        } },
        // Small with a pinched end.
        "intellivision" to { sketch(0xFF3F3530, 0xFFD9BE8C, 0xFF1C1715, screen = 0xFF3F7BB8, light = 0xFFF1E6CC) {
            path(Body, "M 4,0 L 76,0 Q 80,0 80,4 L 80,60 L 70,74 L 70,90 L 10,90 L 10,74 L 0,60 L 0,4 Q 0,0 4,0 Z"); label(7f, 7f, 73f, 55f, Color(0xFF3F7BB8)); slats(Second, 20f, 64f, 60f, 70f, 2, 1.8f); box(Dark, 18f, 80f, 62f, 90f)
        } },
        "vectrex" to { sketch(0xFF24252A, 0xFF3D3F47, 0xFF0A0B0D, screen = 0xFF10222A, light = 0xFF9CF0FF) {
            path(Body, "M 4,0 L 80,0 Q 84,0 84,4 L 84,78 L 76,84 L 76,94 L 8,94 L 8,84 L 0,78 L 0,4 Q 0,0 4,0 Z"); box(Second, 8f, 8f, 76f, 70f, 2f, Color(0xFFD9DCE4)); box(Screen, 11f, 11f, 73f, 67f, 1f); path(Light, "M 42,24 L 54,52 L 42,45 L 30,52 Z", 2.4f); path(Light, "M 18,20 L 26,17 L 29,25 L 21,28 Z", 1.6f); path(Second, "M 36,76 L 48,76 L 42,83 Z")
        } },
        // Yellow and as deep as a tape for the car.
        "channelf" to { sketch(0xFFF2C230, 0xFFE9632F, 0xFF4A3510, screen = 0xFFE9632F, light = 0xFFFFF4D0) {
            path(Body, "M 4,0 L 96,0 Q 100,0 100,4 L 100,60 L 94,72 L 94,84 L 6,84 L 6,72 L 0,60 L 0,4 Q 0,0 4,0 Z"); box(Second, 7f, 7f, 93f, 56f, 2f); dot(Light, 30f, 32f, 13f); box(Dark, 52f, 18f, 84f, 24f, 1f); box(Dark, 52f, 30f, 84f, 36f, 1f); box(Dark, 52f, 42f, 72f, 48f, 1f); box(Dark, 16f, 74f, 84f, 84f, 1f)
        } },
        // A handle moulded into its top.
        "odyssey2" to { sketch(0xFF26262B, 0xFF8E9097, 0xFF0D0D10, screen = 0xFF8A4FE0, light = 0xFFF0F1F4) {
            path(Body, "M 18,0 L 66,0 Q 70,0 70,4 L 70,20 L 84,20 L 84,92 L 0,92 L 0,20 L 14,20 L 14,4 Q 14,0 18,0 Z"); box(Dark, 24f, 6f, 60f, 15f, 4f); label(7f, 26f, 77f, 76f, Color(0xFF8A4FE0)); box(Second, 14f, 82f, 70f, 92f, c = Color(0xFF45464D))
        } },
        "vc4000" to { sketch(0xFF2E2E33, 0xFF4A4B53, 0xFF101013, screen = 0xFF3FAE62, light = 0xFFE9EAEE) {
            box(Body, 0f, 6f, 92f, 70f, 2f); poly(Second, 6f, 0f, 86f, 0f, 92f, 8f, 0f, 8f); label(8f, 14f, 60f, 62f, Color(0xFF3FAE62)); slats(Second, 68f, 18f, 84f, 58f, 7, 2.4f); box(Dark, 14f, 70f, 78f, 78f)
        } },
        // Twice as long as it needs to be.
        "arcadia" to { sketch(0xFF3A3430, 0xFFD9BE6E, 0xFF171412, screen = 0xFF3F7BFF, light = 0xFFEDE6D2) {
            box(Body, 0f, 0f, 62f, 104f, 3f); box(Second, 5f, 5f, 57f, 11f, 1f); label(5f, 14f, 57f, 72f, Color(0xFF3F7BFF)); slats(Second, 14f, 80f, 48f, 90f, 3, 2f, Color(0xFF5C534C)); box(Dark, 10f, 97f, 52f, 104f)
        } },
        "megaduck" to { sketch(0xFF2B2E37, 0xFF464A57, 0xFF101218, screen = 0xFF2FB39A, light = 0xFFF1F2F4) {
            path(Body, "M 4,0 L 80,0 Q 84,0 84,4 L 84,74 L 4,74 Q 0,74 0,70 L 0,4 Q 0,0 4,0 Z"); label(6f, 6f, 78f, 64f, Color(0xFF2FB39A)); box(Second, 8f, 74f, 76f, 88f, 1f, Color(0xFF2E7D4F)); ribs(Light, 13f, 77f, 71f, 87f, 13, 2.6f, metal)
        } },
        "supervision" to { sketch(0xFF8E9195, 0xFFABAEB2, 0xFF1D2023, screen = 0xFF67D6B8, light = 0xFFF1F2F2) {
            box(Body, 0f, 0f, 88f, 82f, 5f); path(Second, "M 28,0 L 60,0 Q 58,10 44,10 Q 30,10 28,0 Z"); label(9f, 15f, 79f, 70f, Color(0xFF67D6B8)); ribs(Dark, 16f, 74f, 72f, 79f, 14, 1.8f)
        } },
        "wonderswancolor" to { sketch(0xFF3B3F8F, 0xFF6268C4, 0xFF15162B, screen = 0xFFF2913C, light = 0xFFECEEFA) {
            path(Body, "M 5,0 L 95,0 Q 100,0 100,5 L 100,46 L 94,52 L 94,68 L 6,68 L 6,52 L 0,46 L 0,5 Q 0,0 5,0 Z"); box(Second, 10f, 5f, 90f, 12f, 2f); label(10f, 14f, 90f, 50f, Color(0xFF58C7C2)); ribs(Light, 16f, 56f, 84f, 64f, 13, 2.2f, metal)
        } },
        // The full-size memory card it reads them from.
        "uzebox" to { sketch(0xFF2459A8, 0xFF3B77D0, 0xFF10203C, light = 0xFFF0F3FA) {
            path(Body, "M 4,0 L 58,0 L 74,16 L 74,96 Q 74,100 70,100 L 4,100 Q 0,100 0,96 L 0,4 Q 0,0 4,0 Z"); ribs(Light, 11f, 6f, 53f, 18f, 7, 4.4f, metal); box(Light, 8f, 38f, 66f, 90f, 2f); box(Second, 8f, 38f, 66f, 50f, 1.6f); line(Dark, 15f, 62f, 56f, 62f, 2f); line(Dark, 15f, 71f, 46f, 71f, 2f); box(Light, 0f, 28f, 3.6f, 40f, 0.6f, Color(0xFFFFFFFF))
        } },
        "pet" to { tape(0xFFECE9DF, 0xFFC96A5A, 0xFF3F7BB8, 0xFFFBFAF5) },
        "plus4" to { tape(0xFF3A3B40, 0xFF6FA8FF, 0xFFE8463C, 0xFFEDEEF0) },
        // Wide, brown-black, a gold edge.
        "vic20" to { sketch(0xFFCDBFA2, 0xFFA9977A, 0xFF38302B, screen = 0xFF3F7BB8, light = 0xFFFAF7EE) {
            box(Body, 0f, 0f, 100f, 62f, 3f); slats(Second, 4f, 5f, 96f, 11f, 2, 1.8f); label(10f, 16f, 90f, 54f, Color(0xFF3F7BB8)); box(Dark, 12f, 62f, 88f, 72f, 1f, Color(0xFF2E7D4F)); ribs(Light, 17f, 64f, 83f, 71f, 16, 2.2f, metal)
        } },
        // The thick three-inch disk in its hard shell.
        "amstradcpc" to { sketch(0xFF3C3F48, 0xFF5B5F6B, 0xFF121317, screen = 0xFFD9372F, light = 0xFFF2F2F5) {
            box(Body, 0f, 0f, 76f, 100f, 3f); box(Second, 8f, 0f, 68f, 10f, 1f); box(Light, 7f, 15f, 69f, 48f, 1f); box(Screen, 7f, 15f, 69f, 24f); line(Dark, 13f, 32f, 58f, 32f, 1.8f, Color(0xFF8E929D)); line(Dark, 13f, 40f, 46f, 40f, 1.8f, Color(0xFF8E929D)); dot(Dark, 38f, 68f, 11f); dot(Light, 38f, 68f, 6f, Color(0xFFB9BDC8)); path(Second, "M 26,84 L 50,84 L 46,96 L 30,96 Z"); dot(Dark, 11f, 92f, 2.6f); dot(Dark, 65f, 92f, 2.6f)
        } },
        "zxspectrum" to { tape(0xFF26262A, 0xFFF2D24B, 0xFFE0342B, 0xFFF4F4F6) },
        "zx81" to { tape(0xFF1F1F22, 0xFF55575F, 0xFF33343A, 0xFFD9DBE1) },
        "x1" to { tape(0xFFC2323A, 0xFFFFD166, 0xFF23407F, 0xFFF6F1EF) },
        "x68000" to { floppy5(0xFF3E4046, 0xFF6A6D75, 0xFF35B7C9) },
        "bbcmicro" to { floppy5(0xFF1F1F22, 0xFF4A4B52, 0xFFE2542E) },
        "apple2" to { floppy5(0xFF2A2724, 0xFF5E5448, 0xFF46B06A) },
        "pc88" to { floppy5(0xFF3F3A33, 0xFF6B6356, 0xFFF2C64A) },
        "pc98" to { floppy5(0xFF2B3140, 0xFF515A70, 0xFF6FD0FF) },
        "atarist" to { floppy3(0xFF8E9196, 0xFFABADAF, 0xFF46B06A) },
        // Its own card, a finger's width, gold at one end.
        "palm" to { sketch(0xFF3B4F7A, 0xFF5B72A6, 0xFF141C2E, screen = 0xFFB9C6A0, light = 0xFFF0F2F7) {
            path(Body, "M 4,0 L 46,0 L 58,12 L 58,92 Q 58,96 54,96 L 4,96 Q 0,96 0,92 L 0,4 Q 0,0 4,0 Z"); ribs(Light, 9f, 6f, 41f, 15f, 6, 4f, metal); box(Light, 6f, 26f, 52f, 86f, 2f); box(Screen, 9f, 29f, 49f, 58f, 1f); path(Dark, "M 20,52 L 29,36 L 38,52", 2.6f); line(Dark, 13f, 67f, 44f, 67f, 1.8f, Color(0xFF8E95A6)); line(Dark, 13f, 76f, 34f, 76f, 1.8f, Color(0xFF8E95A6))
        } },
        // The card that made it your phone.
        "j2me" to { sketch(0xFFF2F4F8, 0xFFE3B65A, 0xFF7A5A1E, light = 0xFFFFE9A8) {
            path(Body, "M 5,0 L 48,0 L 66,18 L 66,91 Q 66,96 61,96 L 5,96 Q 0,96 0,91 L 0,5 Q 0,0 5,0 Z"); box(Second, 10f, 36f, 56f, 84f, 7f); line(Dark, 10f, 52f, 26f, 52f, 1.8f); line(Dark, 10f, 68f, 26f, 68f, 1.8f); line(Dark, 40f, 52f, 56f, 52f, 1.8f); line(Dark, 40f, 68f, 56f, 68f, 1.8f); path(Dark, "M 26,36 L 26,84", 1.8f); path(Dark, "M 40,36 L 40,84", 1.8f); line(Second, 10f, 14f, 36f, 14f, 3f, Color(0xFF2F4E8F)); line(Second, 10f, 23f, 28f, 23f, 3f, Color(0xFF9AA2B1))
        } },
        "ngage" to { sketch(0xFF2C323D, 0xFFEB6A22, 0xFF10131A, screen = 0xFF7FC3E8, light = 0xFFF0F2F6) {
            path(Body, "M 4,0 L 60,0 L 72,12 L 72,84 Q 72,88 68,88 L 4,88 Q 0,88 0,84 L 0,4 Q 0,0 4,0 Z"); box(Second, 0f, 10f, 72f, 18f); label(7f, 23f, 65f, 68f, Color(0xFF7FC3E8)); ribs(Light, 11f, 75f, 61f, 84f, 7, 4.4f, metal)
        } },
        // A cartridge made of pixels.
        "pico8" to { sketch(0xFF1D2B53, 0xFFFF77A8, 0xFF0D1530, screen = 0xFF29ADFF, light = 0xFFFFF1E8) {
            path(Body, "M 4,0 L 76,0 L 76,4 L 80,4 L 80,96 L 76,96 L 76,100 L 4,100 L 4,96 L 0,96 L 0,4 L 4,4 Z"); for ((k, c) in listOf(0xFFFF004D, 0xFFFFA300, 0xFFFFEC27, 0xFF00E436, 0xFF29ADFF).withIndex()) box(Light, 8f + k * 7f, 6f, 13.6f + k * 7f, 11.6f, c = Color(c)); box(Light, 8f, 16f, 72f, 74f); box(Screen, 11f, 19f, 69f, 71f); box(Dark, 11f, 59f, 69f, 71f, c = Color(0xFF008751)); box(Second, 33f, 47f, 47f, 59f); box(Light, 53f, 25f, 61f, 33f, c = Color(0xFFFFEC27)); line(Second, 10f, 82f, 46f, 82f, 3f); line(Light, 10f, 90f, 32f, 90f, 3f)
        } },
        "tic80" to { sketch(0xFF333C57, 0xFF566C86, 0xFF1A1C2C, screen = 0xFF41A6F6, light = 0xFFF4F4F4) {
            path(Body, "M 0,0 L 90,0 L 90,70 L 82,70 L 82,84 L 8,84 L 8,70 L 0,70 Z"); box(Second, 0f, 0f, 90f, 8f); box(Light, 8f, 14f, 82f, 62f); box(Screen, 11f, 17f, 79f, 59f); box(Dark, 11f, 49f, 79f, 59f, c = Color(0xFF38B764)); box(Light, 24f, 37f, 36f, 49f, c = Color(0xFFFFCD75)); box(Light, 58f, 31f, 70f, 49f, c = Color(0xFFEF7D57)); ribs(Light, 16f, 74f, 74f, 82f, 9, 3.4f, metal)
        } },
        "wasm4" to { sketch(0xFF86C06C, 0xFF306850, 0xFF071821, screen = 0xFFE0F8CF, light = 0xFFE0F8CF) {
            path(Body, "M 0,0 L 34,0 L 34,4 Q 34,14 44,14 Q 54,14 54,4 L 54,0 L 88,0 L 88,88 L 0,88 Z"); box(Second, 8f, 20f, 80f, 74f); box(Screen, 12f, 24f, 76f, 70f); box(Second, 12f, 60f, 76f, 70f); box(Dark, 24f, 46f, 34f, 60f); box(Body, 50f, 38f, 62f, 60f); box(Dark, 64f, 28f, 70f, 34f); ribs(Second, 14f, 79f, 74f, 84f, 9, 3.4f)
        } },
        "lowresnx" to { floppy3(0xFF2B2F77, 0xFF5A60C8, 0xFFE86AA0) },
        // A bare flash chip: eight legs and everything on it.
        "arduboy" to { sketch(0xFF24262C, 0xFFC9CCD4, 0xFF0C0D10, light = 0xFFEDEEF1) {
            for (y in listOf(12f, 30f, 48f, 66f)) { box(Second, 0f, y, 16f, y + 8f, 1f); box(Second, 72f, y, 88f, y + 8f, 1f) }; box(Body, 12f, 0f, 76f, 86f, 3f); dot(Dark, 23f, 11f, 4f); line(Light, 26f, 34f, 62f, 34f, 3f); line(Light, 26f, 46f, 54f, 46f, 3f); line(Light, 26f, 58f, 44f, 58f, 3f)
        } },
        // Typed in from a page of numbers.
        "chip8" to { sketch(0xFFF3EBD3, 0xFFD9CBA3, 0xFF4A3F2A, light = 0xFFFFFFFF) {
            path(Body, "M 0,0 L 76,0 L 76,92 L 69,98 L 62,92 L 55,98 L 48,92 L 41,98 L 34,92 L 27,98 L 20,92 L 13,98 L 6,92 L 0,96 Z"); for (y in listOf(6f, 20f, 34f, 48f, 62f, 76f)) { box(Second, 0f, y, 76f, y + 7f); dot(Dark, 4.4f, y + 3.5f, 1.6f); dot(Dark, 71.6f, y + 3.5f, 1.6f) }; for (k in 0..11) { val y = 9.5f + k * 6.6f; line(Dark, 12f, y, 24f, y, 2f); line(Dark, 30f, y, 40f, y, 2f); if (k % 4 != 3) line(Dark, 46f, y, 62f, y, 2f) }
        } },
        "doom" to { floppy3(0xFF26272C, 0xFF6A4A36, 0xFFD8401F) },
        "quake" to { cased(0xFF4A3B2B, 0xFFB98A4A, 0xFF7A5BE0, 0xFF2B2118) },
        "quake2" to { cased(0xFF3D4538, 0xFFE8862A, 0xFFE8862A, 0xFF22281F) },
        "cavestory" to { floppy3(0xFF4A5A86, 0xFF6E80B4, 0xFF6CBF6A) },
        "cannonball" to { cased(0xFFE0342B, 0xFFFFD98A, 0xFF58C0EE, 0xFF8E1F1A) },
        "flashback" to { cased(0xFF1F5B45, 0xFF58E0E8, 0xFF2AA9BE, 0xFF0E241E) },
        "easyrpg" to { cased(0xFF9A5B2C, 0xFFF2C230, 0xFF6CC76A, 0xFF5B3418) },
        // A stack of them: disk one of eleven.
        "scummvm" to { sketch(0xFF3B6E8F, 0xFFC6CAD3, 0xFF14202A, screen = 0xFFE3C88F, light = 0xFFF6F3EA) {
            for ((k, c) in listOf(0xFF8A4FC0, 0xFFC96A3C, 0xFF3B6E8F).withIndex()) { val x = 20f - k * 10f; val y = k * 10f; path(Body, "M ${x + 4},$y L ${x + 70},$y L ${x + 78},${y + 8} L ${x + 78},${y + 80} L $x,${y + 80} L $x,${y + 4} Z", c = Color(c)); box(Second, x + 20f, y, x + 60f, y + 8f, 1f) }
            box(Second, 20f, 20f, 60f, 46f, 1.4f); box(Dark, 44f, 24f, 54f, 42f, 1f); box(Light, 9f, 55f, 69f, 100f, 1.6f); box(Screen, 9f, 55f, 69f, 65f, 1f); line(Dark, 15f, 74f, 60f, 74f, 1.8f, Color(0xFF9A9588)); line(Dark, 15f, 83f, 48f, 83f, 1.8f, Color(0xFF9A9588))
        } },
        // A strip of drawings, one a little on from the last.
        "flash" to { sketch(0xFF2C303B, 0xFFE9EBF0, 0xFF14161C, screen = 0xFF7ED0F2, light = 0xFFFF8A3C) {
            box(Body, 0f, 0f, 104f, 64f, 2f); ribs(Second, 6f, 6f, 98f, 7f, 12, 4f); ribs(Second, 6f, 57f, 98f, 58f, 12, 4f); for (k in 0..2) { val x = 4f + k * 33f; box(Screen, x, 13f, x + 30f, 51f, 1f); box(Second, x, 43f, x + 30f, 51f, c = Color(0xFF6CC76A)); dot(Light, x + 9f + k * 6f, 38f - k * 7f, 5.4f) }
        } },
        "ports" to { cased(0xFFC58A4E, 0xFF4F6FD8, 0xFF7ED0E8, 0xFF7C4A22) },
        // They stay on the computer: the tower, and the waves coming off it.
        "moonlight" to { sketch(0xFF2C3040, 0xFF454B62, 0xFF10131E, screen = 0xFF8FB3FF, light = 0xFFFFF0C2) {
            box(Body, 0f, 0f, 46f, 96f, 4f); box(Second, 5f, 6f, 41f, 26f, 2f); line(Dark, 10f, 13f, 36f, 13f, 2.4f); line(Dark, 10f, 20f, 36f, 20f, 2.4f); path(Light, "M 24,42 C 14,45 11,57 17,65 C 23,73 34,72 38,66 C 27,67 20,55 24,42 Z"); dot(Light, 23f, 86f, 2.6f, Color(0xFF55D66B)); for (r in listOf(14f, 26f, 38f)) path(Screen, "M ${54 + r * 0.5f},${48 - r} Q ${54 + r * 1.3f},48 ${54 + r * 0.5f},${48 + r}", 5f)
        } },
        // A reel of film.
        "videos" to { sketch(0xFFB9BEC9, 0xFFDDE1E8, 0xFF22252E, screen = 0xFF5B6CE0, light = 0xFFF4F5F8) {
            path(Dark, "M 48,94 L 104,94 L 104,82 L 60,82 Z"); for (k in 0..4) box(Light, 62f + k * 8.6f, 86f, 67f + k * 8.6f, 90.4f, 0.8f); dot(Dark, 48f, 48f, 46f); dot(Body, 48f, 48f, 44f); for ((x, y) in listOf(48f to 24f, 70.8f to 40.6f, 62.1f to 67.4f, 33.9f to 67.4f, 25.2f to 40.6f)) dot(Dark, x, y, 11f); dot(Second, 48f, 48f, 8f); dot(Dark, 48f, 48f, 3.4f)
        } },
        // A closed book, its pages at the side.
        "books" to { sketch(0xFF8A4FC0, 0xFFF7F1E2, 0xFF4A2A6B, screen = 0xFFF2C230, light = 0xFFFFE9A8) {
            path(Second, "M 8,84 L 74,84 L 78,98 L 12,98 Q 4,98 4,91 Z"); line(Dark, 12f, 89f, 74f, 89f, 1f, Color(0xFFC9BE9F)); line(Dark, 12f, 93f, 75f, 93f, 1f, Color(0xFFC9BE9F)); path(Body, "M 10,0 L 74,0 Q 78,0 78,4 L 78,84 L 12,84 Q 4,84 2,92 L 2,8 Q 2,0 10,0 Z"); path(Dark, "M 10,0 L 14,0 L 14,84 L 12,84 Q 4,84 2,92 L 2,8 Q 2,0 10,0 Z"); box(Screen, 24f, 12f, 68f, 34f, 2f); line(Dark, 31f, 19f, 61f, 19f, 2.2f); line(Dark, 36f, 27f, 56f, 27f, 2.2f); dot(Light, 46f, 58f, 11f); dot(Body, 50f, 55f, 9f)
        } },
    )
}
