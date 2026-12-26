package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** Rarer consoles, handhelds and arcade boards. */
internal object ConsoleArtRare {
    private val red = Color(0xFFE0342B)
    private val lamp = Color(0xFFFF5A46)
    private val green = Color(0xFF55D66B)
    private val blue = Color(0xFF3F7BFF)

    val machines: Map<String, () -> Sketch> = mapOf(
        // The red console from Japan on its black drive, a yellow disk half out.
        "fds" to { sketch(0xFFA32A35, 0xFFE9E3D2, 0xFF1F1D20, light = 0xFFF2C64A) {
            poly(Second, 12f, 0f, 88f, 0f, 92f, 26f, 8f, 26f); poly(Body, 24f, 2f, 76f, 2f, 79f, 22f, 21f, 22f); box(Dark, 31f, 5f, 69f, 10f, 1f); box(Light, 40f, 14f, 60f, 18f, 1f)
            box(Body, 2f, 2f, 12f, 26f, 2f); box(Body, 88f, 2f, 98f, 26f, 2f); box(Light, 4f, 5f, 10f, 23f, 1f, Color(0xFFD9B45A)); box(Light, 90f, 5f, 96f, 23f, 1f, Color(0xFFD9B45A)); dpad(7f, 9.6f, 2.4f); dpad(93f, 9.6f, 2.4f); dot(Dark, 7f, 18f, 1.7f); dot(Dark, 93f, 18f, 1.7f)
            box(Second, 6f, 26f, 94f, 34f, 1.4f); box(Body, 6f, 30f, 94f, 34f, 1f)
            box(Dark, 4f, 34f, 96f, 66f, 2.6f); box(Dark, 10f, 39f, 66f, 49f, 1f, Color(0xFF000000)); box(Light, 14f, 41.6f, 62f, 53f, 1f); box(Second, 26f, 48f, 50f, 53f, 0.6f)
            box(Body, 74f, 39f, 90f, 47f, 1.4f); dot(Light, 82f, 55f, 1.8f, lamp); slats(Second, 10f, 57.6f, 50f, 61f, 2, 1.2f, Color(0xFF55525A))
        } },
        // Small enough for a keyring: a square screen over a plus and two buttons.
        "pokemini" to { sketch(0xFF8E7CC9, 0xFFB7A9E3, 0xFF2C2740, screen = 0xFFB9C79A, light = 0xFFF1EDFB) {
            path(Body, "M 14,0 L 62,0 C 72,0 77,6 76,16 L 74,66 C 73,79 64,86 50,86 L 26,86 C 12,86 3,79 2,66 L 0,16 C -1,6 4,0 14,0 Z"); box(Second, 7f, 6f, 69f, 48f, 6f); box(Dark, 13f, 10f, 63f, 43f, 2f); box(Screen, 16.6f, 13f, 59.4f, 40f, 0.6f)
            dpad(20f, 64f, 9f); dot(Dark, 51f, 69f, 5f); dot(Dark, 63f, 62f, 5f); box(Dark, 32f, 77f, 43f, 80f, 1.5f); box(Light, 30f, -3f, 46f, 1f, 1.6f, Color(0xFF2C2740)); dot(Light, 9.6f, 56f, 1.3f, lamp)
        } },
        // Gold plate round a grey screen, one red button either side.
        "gameandwatch" to { sketch(0xFFB8893B, 0xFFE3C88A, 0xFF2C2620, screen = 0xFFC3C9B4, light = 0xFFF3E6C4) {
            box(Body, 0f, 0f, 100f, 60f, 4.5f); box(Second, 3f, 3.4f, 97f, 56.6f, 3f); box(Body, 21f, 5f, 79f, 55f, 2f, Color(0xFF7C2432)); box(Light, 25f, 9f, 75f, 47f, 1.4f, Color(0xFFD9D3C2)); box(Screen, 28f, 12f, 72f, 44f, 0.6f)
            line(Dark, 33f, 40f, 67f, 40f, 1.2f); box(Dark, 34f, 34f, 44f, 39f, 0.8f); line(Dark, 34f, 31f, 44f, 31f, 1f); dot(Dark, 38f, 24f, 2.2f); dot(Dark, 47f, 17f, 1.9f); dot(Dark, 56f, 20f, 1.9f); dot(Dark, 62f, 27f, 1.9f); box(Dark, 59f, 34f, 66f, 39f, 0.6f); box(Dark, 64f, 14f, 70f, 16.6f, 0.4f)
            dot(Body, 11.6f, 43f, 6.6f); dot(Light, 11.6f, 43f, 5f, red); dot(Body, 88.4f, 43f, 6.6f); dot(Light, 88.4f, 43f, 5f, red); for (k in 0..2) box(Dark, 84f, 9f + k * 6f, 92f, 12f + k * 6f, 1f); line(Light, 34f, 51f, 66f, 51f, 1.4f)
        } },
        // White with a blue band across, grey round the slot, one red key.
        "sg1000" to { sketch(0xFFF0EFEA, 0xFF7F8084, 0xFF33343A, light = 0xFFFFFFFF) {
            poly(Body, 9f, 0f, 91f, 0f, 100f, 48f, 0f, 48f); poly(Second, 33f, 0f, 67f, 0f, 69f, 17f, 31f, 17f); box(Dark, 37f, 4f, 63f, 12f, 1f)
            for (k in 0..3) { line(Second, 12f - k * 0.7f, 5f + k * 3.6f, 26f - k * 0.5f, 5f + k * 3.6f, 1.1f, Color(0xFFC3C2BC)); line(Second, 74f + k * 0.5f, 5f + k * 3.6f, 88f + k * 0.7f, 5f + k * 3.6f, 1.1f, Color(0xFFC3C2BC)) }
            poly(Light, 6f, 20f, 94f, 20f, 96.4f, 34f, 3.6f, 34f, c = Color(0xFF2B4FA8)); poly(Light, 5f, 25f, 95f, 25f, 95.6f, 28.4f, 4.4f, 28.4f, c = Color(0xFFD9643C)); box(Light, 38f, 22f, 62f, 31.6f, 0.8f)
            box(Light, 78f, 38f, 90f, 44f, 1f, red); dot(Dark, 50f, 41f, 1.2f); corners(Body, 0f, 48f, 100f, 58f, 0f, 0f, 3f, 3f); box(Second, 0f, 48f, 100f, 49.4f, c = Color(0xFFC3C2BC))
        } },
        // The one that opens like a picture book: pages above, a pad to draw on below, a pen at its side.
        "pico" to { sketch(0xFFF5C928, 0xFF27348F, 0xFF161E5C, screen = 0xFFBFE8DE, light = 0xFFFFFFFF) {
            path(Second, "M 16,0 L 84,0 Q 92,0 92,8 L 94,46 L 6,46 L 8,8 Q 8,0 16,0 Z"); box(Screen, 15f, 6f, 49f, 40f, 1.6f); box(Screen, 51f, 6f, 85f, 40f, 1.6f, Color(0xFFD9F1EA)); for ((x, y) in listOf(19f to 10f, 34f to 10f, 19f to 25f, 34f to 25f)) box(Light, x, y, x + 11f, y + 11f, 1f)
            dot(Light, 62f, 17f, 5f, Color(0xFFF2913C)); path(Body, "M 54,36 L 66,24 L 80,36 Z", c = Color(0xFF46B06A)); box(Light, 72f, 10f, 81f, 18f, 1f, Color(0xFFEF6F6C))
            path(Body, "M 6,46 L 94,46 L 100,84 C 100,93 92,97 84,97 L 16,97 C 8,97 0,93 0,84 Z"); path(Second, "M 27,54 L 78,54 L 81,86 L 25,86 Z"); for (k in 0..3) for (j in 0..2) dot(Screen, 34f + k * 12.6f, 61f + j * 9f, 0.9f)
            dot(Light, 14f, 60f, 5.4f, red); dot(Light, 9.6f, 75f, 3f, Color(0xFF3FAE62)); dot(Light, 18f, 75f, 3f, Color(0xFFFFFFFF)); dot(Light, 13.8f, 82.6f, 3f, blue); line(Dark, 88f, 56f, 91f, 84f, 4.6f); line(Light, 88f, 56f, 88.6f, 62f, 3f, red)
        } },
        // The white cabinet with the wide bright screen, two players side by side.
        "naomi" to { sketch(0xFFEDEEF1, 0xFF3A6FD0, 0xFF1D2028, screen = 0xFF3FB6E8, light = 0xFFFFFFFF) {
            path(Body, "M 14,0 L 66,0 Q 71,0 71,5 L 72,52 L 8,52 L 9,5 Q 9,0 14,0 Z"); box(Second, 14f, 3f, 66f, 10f, 1.4f); path(Dark, "M 14,13 L 66,13 L 64,47 L 16,47 Z"); path(Screen, "M 18,16 L 62,16 L 60.6,44 L 19.4,44 Z"); path(Light, "M 19,40 L 33,28 L 44,36 L 52,30 L 61,40 L 60.6,44 L 19.4,44 Z", c = Color(0xFF2F8F5E)); dot(Light, 50f, 23f, 3f, Color(0xFFFFE08A))
            path(Body, "M 3,52 L 77,52 L 83,64 L -3,64 Z"); path(Second, "M 6,54 L 74,54 L 78,62 L 2,62 Z", c = Color(0xFFC9CDD6))
            for (x in listOf(13f, 47f)) { line(Dark, x, 59f, x, 52.4f, 1.8f); dot(Light, x, 51.4f, 2.8f, red); for (k in 0..2) { oval(Light, x + 7f + k * 5f, 56.6f, 1.9f, 1.2f, blue); oval(Light, x + 7.6f + k * 5f, 60f, 1.9f, 1.2f, Color(0xFFF2C230)) } }
            path(Body, "M -3,64 L 83,64 L 79,70 L 1,70 Z"); path(Second, "M 10,70 L 70,70 L 67,112 L 13,112 Z", c = Color(0xFFDADDE3)); box(Dark, 24f, 78f, 56f, 100f, 1.6f); box(Second, 29f, 82f, 37f, 92f, 1f); box(Second, 43f, 82f, 51f, 92f, 1f); box(Dark, 8f, 112f, 72f, 116f, 1f)
        } },
        // Black and orange, its screen on end, the game pack locked in at the foot.
        "atomiswave" to { sketch(0xFF26272E, 0xFFEB6A22, 0xFF0D0D11, screen = 0xFF8A4FE0, light = 0xFFFFD166) {
            path(Body, "M 16,0 L 58,0 Q 66,0 66,8 L 66,62 L 8,62 L 8,8 Q 8,0 16,0 Z"); path(Second, "M 8,8 Q 8,0 16,0 L 58,0 Q 66,0 66,8 L 66,13 Q 37,6 8,13 Z"); box(Dark, 15f, 14f, 59f, 60f, 2f); box(Screen, 18f, 17f, 56f, 57f, 1f)
            path(Light, "M 37,24 L 41,33 L 50,34 L 43,40 L 45,49 L 37,44 L 29,49 L 31,40 L 24,34 L 33,33 Z"); path(Second, "M 2,62 L 72,62 L 79,75 L -5,75 Z"); path(Body, "M 5,64 L 69,64 L 74,73 L 0,73 Z")
            for (x in listOf(13f, 44f)) { line(Light, x, 70f, x, 63.6f, 1.8f); dot(Light, x, 62f, 2.8f, Color(0xFFFFFFFF)); for (k in 0..2) oval(Second, x + 7f + k * 5f, 68.6f, 1.9f, 1.4f) }
            path(Body, "M 6,75 L 68,75 L 64,112 L 10,112 Z"); box(Second, 22f, 81f, 52f, 100f, 2f); box(Dark, 25f, 84f, 49f, 97f, 1f); box(Light, 29f, 87f, 45f, 94f, 0.6f); box(Dark, 8f, 112f, 66f, 116f, 1f)
        } },
        // The one you sit in: a wheel before a big screen and a bucket seat.
        "model3" to { sketch(0xFFD23A33, 0xFF23407F, 0xFF16181F, screen = 0xFF5AB9EA, light = 0xFFF4F4F6) {
            path(Body, "M 0,6 Q 0,0 6,0 L 46,0 L 52,12 L 52,98 L 0,98 Z"); path(Light, "M 6,4 L 44,4 L 48,13 L 6,13 Z", c = Color(0xFFFFD24D)); path(Dark, "M 5,17 L 50,17 L 50,53 L 5,53 Z"); path(Screen, "M 8,20 L 47,20 L 47,50 L 8,50 Z")
            path(Second, "M 8,38 L 47,38 L 47,50 L 8,50 Z", c = Color(0xFF3F9E57)); path(Dark, "M 25,38 L 30,38 L 44,50 L 11,50 Z", c = Color(0xFF55585F)); line(Light, 27.5f, 40f, 27.5f, 49f, 1.2f); path(Second, "M 0,60 L 52,60 L 62,68 L 62,75 L 0,75 Z")
            ring(Dark, 61f, 59f, 6.4f, 10.4f, 3f); line(Dark, 52f, 63f, 60f, 60f, 3f); path(Second, "M 0,98 L 0,92 L 118,92 L 118,100 L 0,100 Z")
            path(Dark, "M 78,78 L 104,76 L 108,92 L 76,92 Z"); path(Body, "M 78,70 L 100,68 L 103,30 Q 104,22 111,23 Q 118,24 117,33 L 112,76 Q 111,82 104,82 L 80,82 Q 74,82 74,76 Q 74,70 78,70 Z"); line(Light, 107f, 34f, 104.6f, 68f, 2f); box(Light, 12f, 80f, 30f, 88f, 1f, Color(0xFF8E94A3))
        } },
        // The bare board from inside the cabinet: chips, contacts along one edge, a red game in its slot.
        "stv" to { sketch(0xFF1F7A4C, 0xFFC9A64A, 0xFF17191D, screen = 0xFF2A63B8, light = 0xFFDFE3E8) {
            box(Body, 0f, 18f, 100f, 82f, 2f); for ((x, y) in listOf(4f to 22f, 96f to 22f, 4f to 78f, 96f to 78f)) dot(Second, x, y, 1.8f)
            ribs(Second, 24f, 82f, 76f, 87f, 18, 1.8f); box(Dark, 24f, 20f, 88f, 27f, 1f); path(Second, "M 28,0 L 84,0 L 86,4 L 86,24 L 26,24 L 26,4 Z", c = red); box(Light, 34f, 4f, 78f, 18f, 1f); scene(36f, 5.6f, 76f, 16.6f)
            box(Dark, 9f, 34f, 31f, 56f, 1f); box(Dark, 39f, 34f, 61f, 56f, 1f); box(Dark, 69f, 34f, 91f, 49f, 1f); for ((x, y) in listOf(12.6f to 37.6f, 42.6f to 37.6f, 72.6f to 37.6f)) dot(Light, x, y, 1.1f); for (x in listOf(9f, 39f)) { ribs(Light, x + 2f, 32.6f, x + 20f, 32.6f, 8, 1f); ribs(Light, x + 2f, 57.4f, x + 20f, 57.4f, 8, 1f) }
            for (k in 0..4) box(Dark, 9f + k * 11.6f, 63f, 17.6f + k * 11.6f, 74f, 0.6f, Color(0xFF2B2E35)); dot(Light, 74f, 58f, 3f, Color(0xFF9AA0AC)); dot(Light, 83f, 58f, 3f, Color(0xFF9AA0AC)); box(Light, 72f, 66f, 90f, 76f, 1f, Color(0xFFB9BEC8))
        } },
        // Black, square and heavy, a lid that swells to the front like a bonnet, ribs down its sides.
        "neogeocd" to { sketch(0xFF27282D, 0xFF393B43, 0xFF0B0B0E, light = 0xFFD5D7DE) {
            poly(Body, 10f, 0f, 90f, 0f, 100f, 40f, 0f, 40f); for (k in 0..5) { line(Dark, 10.4f - k * 1.3f, 5f + k * 5.6f, 20f - k * 1f, 5f + k * 5.6f, 1.6f); line(Dark, 80f + k * 1f, 5f + k * 5.6f, 89.6f + k * 1.3f, 5f + k * 5.6f, 1.6f) }
            path(Second, "M 27,3 L 73,3 L 82,30 Q 78,34 70,34 Q 64,44 50,44 Q 36,44 30,34 Q 22,34 18,30 Z"); path(Body, "M 32,8 L 68,8 L 73,25 Q 50,33 27,25 Z", c = Color(0xFF31333A)); line(Light, 42f, 14f, 58f, 14f, 2.2f); line(Light, 45f, 18.6f, 55f, 18.6f, 1.2f, Color(0xFF8E929E))
            path(Body, "M 0,40 L 100,40 L 100,58 Q 100,62 96,62 L 4,62 Q 0,62 0,58 Z"); path(Second, "M 32,40 L 68,40 Q 62,50 50,50 Q 38,50 32,40 Z"); box(Dark, 8f, 48f, 26f, 56f, 1.6f); box(Dark, 74f, 48f, 92f, 56f, 1.6f); oval(Light, 11f, 37f, 3f, 1.6f, Color(0xFFB9BDC8)); dot(Light, 50f, 55.6f, 1.6f, lamp)
        } },
        // The first of the pair: grey stone colour, a screen without colours.
        "ngp" to { sketch(0xFFB7BAC2, 0xFF8C909B, 0xFF24262D, screen = 0xFFB4BCA6, light = 0xFFECEDF1) {
            box(Body, 0f, 0f, 100f, 58f, 7f); box(Second, 24f, 0f, 78f, 58f, 1.4f, Color(0xFFA2A6B1)); box(Dark, 28f, 5f, 74f, 49f, 3f); box(Screen, 33f, 9f, 69f, 45f, 0.4f); path(Dark, "M 40,40 L 46,30 L 50,34 L 55,26 L 62,40 Z", c = Color(0xFF6D7566)); dot(Dark, 60f, 18f, 2.4f, Color(0xFF6D7566))
            dot(Second, 12f, 27f, 9f); dot(Dark, 12f, 27f, 7f); dot(Second, 12f, 27f, 3.6f, Color(0xFF5B5E69)); dot(Dark, 84.6f, 33f, 4.2f); dot(Dark, 93f, 26f, 4.2f); box(Dark, 84f, 9f, 94f, 12f, 1.4f); dot(Light, 8f, 9f, 1.4f, lamp); slats(Second, 5f, 44f, 17f, 52f, 4, 1.3f, Color(0xFF7C808B)); line(Light, 42f, 53.4f, 60f, 53.4f, 1.6f)
        } },
        // The pair in their carrying case: the player on the left, the little console on the right, a handle below.
        "pcenginecd" to { sketch(0xFFE6E4DC, 0xFF4A505C, 0xFF22252C, light = 0xFFFFFFFF) {
            path(Second, "M 32,64 L 32,72 Q 32,75 35,75 L 65,75 Q 68,75 68,72 L 68,64", 4.4f, Color(0xFFB4B2AA))
            box(Second, 2f, 0f, 98f, 14f, 2f); box(Dark, 38f, 3f, 62f, 11f, 1.4f); box(Body, 0f, 12f, 100f, 66f, 2.6f, Color(0xFFC9C7BE))
            box(Body, 3f, 14f, 51f, 57f, 2f); oval(Second, 27f, 38f, 17f, 8.4f); oval(Dark, 27f, 38f, 13.6f, 6f, Color(0xFF25346E)); for (k in 0..2) box(Dark, 38f + k * 4.2f, 50f, 41f + k * 4.2f, 53.4f, 0.8f, Color(0xFF9A988F)); dot(Dark, 7.6f, 48f, 2.4f); line(Dark, 8f, 19f, 24f, 19f, 1.6f, Color(0xFFA5A39A))
            box(Second, 54f, 14f, 97f, 57f, 2f, Color(0xFF3D4350)); box(Second, 60f, 18f, 91f, 34f, 1f); for (k in 0..2) line(Dark, 61f, 21.6f + k * 4.6f, 90f, 21.6f + k * 4.6f, 1.6f); path(Dark, "M 64,38 L 87,38 L 87,57 L 64,57 Z"); box(Light, 67f, 41f, 84f, 60f, 1f); box(Screen, 69f, 46f, 82f, 55f, 0.4f, Color(0xFFE8743C)); dot(Dark, 58.6f, 50f, 2.6f)
            box(Body, 0f, 58f, 100f, 66f, 2f, Color(0xFFB4B2AA)); box(Dark, 46f, 56f, 56f, 61f, 1f, Color(0xFF2E9E57))
        } },
        // Built like an engine: dark, broad, ribbed pipes down both sides.
        "supergrafx" to { sketch(0xFF4C505A, 0xFF666B77, 0xFF1D1F25, light = 0xFFE8E9ED) {
            path(Body, "M 18,2 L 82,2 L 100,16 L 100,50 L 88,60 L 12,60 L 0,50 L 0,16 Z")
            for (k in 0..4) { path(Second, "M 2,${15 + k * 8} L 24,${8 + k * 8.4f} L 24,${13 + k * 8.4f} L 2,${20 + k * 8} Z"); path(Second, "M 98,${15 + k * 8} L 76,${8 + k * 8.4f} L 76,${13 + k * 8.4f} L 98,${20 + k * 8} Z") }
            path(Body, "M 29,0 L 71,0 L 75,38 L 25,38 Z", c = Color(0xFF3B3F48)); slats(Dark, 32f, 5f, 68f, 15f, 3, 1.8f); path(Light, "M 34,24 Q 50,17 66,24 L 66,28 Q 50,21 34,28 Z", c = Color(0xFF35B7C9))
            path(Dark, "M 28,38 L 72,38 L 74,56 L 26,56 Z"); box(Light, 32f, 41f, 68f, 62f, 1.2f); box(Screen, 35f, 47f, 65f, 57f, 0.6f, Color(0xFF35B7C9)); box(Body, 12f, 58f, 88f, 68f, 2f); box(Second, 12f, 58f, 88f, 60f); dot(Dark, 21f, 63.6f, 3f); box(Light, 74f, 62f, 83f, 65.4f, 0.8f, lamp)
        } },
        // A tower like a small computer, a round-topped face with the lid above.
        "pcfx" to { sketch(0xFFDADCE0, 0xFFC1C4CB, 0xFF3F424B, light = 0xFFF4F5F7) {
            poly(Second, 30f, 14f, 84f, 6f, 84f, 98f, 30f, 112f); for (k in 0..5) for (j in 0..7) line(Dark, 41f + k * 7f, 34f + j * 6f - k * 0.9f, 43.6f + k * 7f, 33.7f + j * 6f - k * 0.9f, 1.4f, Color(0xFFA3A7B1)); poly(Body, 2f, 12f, 54f, 0f, 84f, 6f, 30f, 17f); path(Second, "M 22,9.6 Q 40,4 57,3 L 66,7 Q 47,8.6 32,13.6 Z"); line(Dark, 34f, 9.6f, 48f, 6.6f, 1.6f)
            path(Body, "M 0,14 Q 15,10 30,16 L 30,112 L 0,106 Z"); box(Second, 5f, 26f, 25f, 48f, 2f); dot(Light, 15f, 33f, 4f, Color(0xFF5B6FD0)); slats(Dark, 9f, 41f, 21f, 45f, 2, 1.2f, Color(0xFF8D919C)); box(Dark, 9f, 54f, 21f, 59f, 1f, Color(0xFF6D717C)); dot(Light, 15f, 65f, 1.8f, green)
            box(Dark, 8f, 74f, 22f, 86f, 1.4f); box(Dark, 8f, 90f, 22f, 101f, 1.4f); ribs(Light, 11f, 80f, 19f, 80.6f, 4, 1.2f); ribs(Light, 11f, 95.4f, 19f, 96f, 4, 1.2f)
        } },
        // Huge and black: ribs, one silver band, four sockets along the front.
        "atari5200" to { sketch(0xFF26262A, 0xFFB9BCC4, 0xFF0D0D10, light = 0xFFE8EAEE) {
            poly(Body, 8f, 0f, 92f, 0f, 100f, 58f, 0f, 58f); ribs(Dark, 9f, 14f, 36f, 21f, 12, 1.1f); ribs(Dark, 64f, 14f, 91f, 21f, 12, 1.1f); box(Dark, 38f, 11f, 62f, 20f, 1f); box(Second, 40f, 16.6f, 60f, 18f, c = Color(0xFF55585F))
            poly(Second, 4.9f, 23f, 95.1f, 23f, 97.2f, 38f, 2.8f, 38f); for ((k, c) in listOf(0xFFE0342B, 0xFFF2B53A, 0xFF3FAE62, 0xFF3F7BFF).withIndex()) line(Light, 10f, 27f + k * 2f, 22f, 27f + k * 2f, 1.2f, Color(c)); box(Dark, 83f, 41f, 92f, 47f, 1f, Color(0xFF3A3B42))
            box(Body, 0f, 58f, 100f, 72f, 1.6f, Color(0xFF17171B)); for (k in 0..3) { val x = 21f + k * 16f; box(Dark, x, 61.6f, x + 11f, 67.6f, 1.2f); ribs(Second, x + 2.4f, 64f, x + 8.6f, 64.8f, 4, 1f) }
        } },
        // The slim one after it: black, a silver band with a line of colour, soft keys in front.
        "atari7800" to { sketch(0xFF2B2B30, 0xFFCDD0D7, 0xFF0F0F12, light = 0xFFECEDF1) {
            poly(Body, 10f, 0f, 90f, 0f, 100f, 48f, 0f, 48f); ribs(Dark, 14f, 1.6f, 86f, 4f, 24, 1f); path(Dark, "M 36,7 L 64,7 L 65,19 L 35,19 Z"); box(Body, 40f, 9f, 60f, 15f, 0.6f, Color(0xFF45464E))
            poly(Second, 5f, 23f, 95f, 23f, 97f, 34f, 3f, 34f); line(Light, 9f, 29f, 32f, 29f, 1.3f, red); line(Light, 32f, 29f, 50f, 29f, 1.3f, Color(0xFFF2913C)); line(Light, 50f, 29f, 70f, 29f, 1.3f, Color(0xFF3FAE62)); line(Light, 70f, 29f, 91f, 29f, 1.3f, blue)
            for (x in listOf(8f, 20f, 70f, 82f)) box(Second, x, 40f, x + 9f, 43.6f, 1.4f, Color(0xFF4A4B54)); corners(Body, 0f, 48f, 100f, 56f, 0f, 0f, 3f, 3f, Color(0xFF1B1B1F)); dot(Light, 50f, 42f, 1.2f, lamp); box(Dark, 24f, 50f, 34f, 54.4f, 1f); box(Dark, 66f, 50f, 76f, 54.4f, 1f)
        } },
        // Black, a round hollow in a body that spreads towards the front, ribbed shoulders, one red light.
        "atarijaguar" to { sketch(0xFF35363B, 0xFF4A4C53, 0xFF0F1013, light = 0xFFE23B33) {
            path(Body, "M 14,6 L 26,0 L 74,0 L 86,6 L 98,40 Q 101,48 94,53 L 74,64 Q 50,69 26,64 L 6,53 Q -1,48 2,40 Z"); path(Second, "M 14,6 L 26,0 L 29,21 L 9,23 Z"); path(Second, "M 86,6 L 74,0 L 71,21 L 91,23 Z"); for (k in 0..3) { line(Dark, 14f - k, 9f + k * 4f, 26f + k * 0.5f, 5f + k * 4.6f, 1.2f); line(Dark, 86f + k, 9f + k * 4f, 74f - k * 0.5f, 5f + k * 4.6f, 1.2f) }
            box(Dark, 31f, 2f, 69f, 13f, 1.6f); oval(Dark, 50f, 32f, 25f, 16f, Color(0xFF26272B)); oval(Body, 50f, 33f, 22f, 13.6f, Color(0xFF3D3E44)); oval(Light, 50f, 53f, 7f, 3.6f); path(Dark, "M 30,58 Q 50,63 70,58 L 70,61 Q 50,66 30,61 Z")
        } },
        // Long and dark, grips behind, doubled buttons so either hand can hold it.
        "atarilynx" to { sketch(0xFF2E3036, 0xFF45474F, 0xFF0D0E11, screen = 0xFFE39A3B, light = 0xFFB9BCC6) {
            path(Body, "M 8,4 Q 9,0 14,0 L 86,0 Q 91,0 92,4 L 100,16 L 100,32 L 92,44 Q 91,48 86,48 L 14,48 Q 9,48 8,44 L 0,32 L 0,16 Z"); path(Second, "M 25,3 L 71,3 L 74,24 L 71,45 L 25,45 L 22,24 Z"); box(Dark, 28f, 6f, 68f, 42f, 1.4f); box(Screen, 31f, 9f, 65f, 35f, 0.4f); line(Light, 40f, 38.6f, 56f, 38.6f, 1.4f, Color(0xFFE8743C))
            dot(Dark, 12f, 24f, 9f); dpad(12f, 24f, 7f, Second, Color(0xFF6D707B)); for (y in listOf(10f, 38f)) { box(Light, 79f, y - 2.6f, 85f, y + 2.6f, 2.4f, Color(0xFF6D707B)); box(Light, 88f, y - 2.6f, 94f, y + 2.6f, 2.4f, Color(0xFF6D707B)) }; for (y in listOf(19f, 24f, 29f)) box(Dark, 80f, y - 1.4f, 92f, y + 1.4f, 1f); dot(Light, 96f, 24f, 1.2f, lamp)
        } },
        // A stack of hi-fi: broad and dark, its tray in the middle, a long line of light.
        "3do" to { sketch(0xFF3A3A3D, 0xFF505055, 0xFF131315, light = 0xFFD9C27A) {
            poly(Body, 7f, 0f, 93f, 0f, 100f, 26f, 0f, 26f); path(Second, "M 32,2.4 L 68,2.4 L 72,22 L 28,22 Z"); slats(Dark, 9f, 5f, 26f, 18f, 5, 1.4f); slats(Dark, 74f, 5f, 91f, 18f, 5, 1.4f); line(Light, 43f, 10f, 57f, 10f, 2.4f)
            box(Body, 0f, 26f, 100f, 58f, 2f); box(Dark, 0f, 26f, 100f, 27.6f); box(Second, 20f, 31f, 80f, 41f, 1.4f); line(Dark, 23f, 38.6f, 77f, 38.6f, 1.2f); path(Second, "M 0,45 L 100,45 L 100,58 L 0,58 Z", c = Color(0xFF29292C)); line(Light, 3f, 45f, 97f, 45f, 1.2f)
            box(Light, 6f, 33f, 15f, 38.6f, 1f, Color(0xFF8E8E95)); box(Light, 85f, 33f, 94f, 38.6f, 1f, Color(0xFF8E8E95)); box(Dark, 8f, 48.6f, 28f, 54.6f, 2f); ribs(Light, 12f, 51.4f, 24f, 52.2f, 6, 1f, Color(0xFF8E8E95)); dot(Light, 86f, 51.6f, 1.8f, lamp); dot(Light, 92f, 51.6f, 1.8f, green); box(Dark, 8f, 58f, 22f, 61f); box(Dark, 78f, 58f, 92f, 61f)
        } },
        // It belongs under a television: low and very wide, a tray, a green display and a row of keys.
        "cdimono1" to { sketch(0xFF2C2D31, 0xFF3F4147, 0xFF0C0C0E, screen = 0xFF3DDC97, light = 0xFFC9CCD4) {
            poly(Second, 6f, 0f, 94f, 0f, 100f, 17f, 0f, 17f); slats(Dark, 10f, 5f, 34f, 12f, 3, 1.2f); slats(Dark, 66f, 5f, 90f, 12f, 3, 1.2f); box(Body, 0f, 17f, 100f, 46f, 1.4f); box(Second, 24f, 20f, 76f, 28.6f, 1f); line(Dark, 27f, 26.6f, 73f, 26.6f, 1f); line(Light, 44f, 22.8f, 56f, 22.8f, 1.2f)
            box(Dark, 24f, 31.6f, 58f, 41f, 1f); box(Screen, 28f, 34f, 32f, 38.6f, 0.4f); box(Screen, 34f, 34f, 38f, 38.6f, 0.4f); box(Screen, 42f, 34f, 46f, 38.6f, 0.4f); box(Screen, 48f, 34f, 52f, 38.6f, 0.4f); for (k in 0..3) box(Light, 61f + k * 4f, 33.6f, 64f + k * 4f, 39f, 0.8f)
            box(Light, 6f, 22f, 16f, 27f, 1f); dot(Dark, 11f, 36f, 4f); dot(Second, 11f, 36f, 2f); dot(Light, 87f, 31f, 8f, Color(0xFF8E929D)); dot(Second, 87f, 31f, 6f); line(Light, 87f, 27f, 87f, 30f, 1.4f); box(Dark, 6f, 46f, 20f, 49f, 0.8f); box(Dark, 80f, 46f, 94f, 49f, 0.8f)
        } },
        // Black, with a well for its two dialling controllers and a silver line across the front.
        "colecovision" to { sketch(0xFF232327, 0xFF35363C, 0xFF09090B, light = 0xFFD3D6DD) {
            poly(Body, 8f, 0f, 92f, 0f, 100f, 48f, 0f, 48f); poly(Dark, 13f, 6f, 47f, 6f, 46f, 41f, 7f, 41f); slats(Second, 54f, 5f, 88f, 13f, 4, 1.4f); poly(Second, 54f, 17f, 90f, 17f, 93f, 40f, 54f, 40f); box(Dark, 60f, 22f, 86f, 28f, 0.8f); box(Light, 60f, 32f, 84f, 36f, 0.6f)
            for (x in listOf(11f, 29f)) { box(Second, x, 8f, x + 15f, 39f, 2f, Color(0xFF3E3F47)); dot(Light, x + 7.5f, 14f, 4.4f, Color(0xFF8E929D)); dot(Dark, x + 7.5f, 14f, 2.4f); keys(Light, x + 2f, 20f, x + 13f, 37f, 4, 3, Color(0xFFE6E8ED)) }
            corners(Body, 0f, 48f, 100f, 60f, 0f, 0f, 2f, 2f); box(Light, 0f, 49.6f, 100f, 52.6f); for ((k, c) in listOf(0xFFE0342B, 0xFFF2B53A, 0xFF3FAE62, 0xFF3F7BFF).withIndex()) box(Light, 4f + k * 3f, 49.6f, 7f + k * 3f, 52.6f, c = Color(c)); box(Dark, 62f, 55f, 90f, 60f, 0.6f)
        } },
        // Gold plate and brown wood, the two pads lying in their trays with a golden disc each.
        "intellivision" to { sketch(0xFF3B2F2A, 0xFFD9BE8C, 0xFF1C1715, light = 0xFFF1DDB2) {
            poly(Body, 8f, 0f, 92f, 0f, 100f, 47f, 0f, 47f); poly(Second, 8f, 1f, 92f, 1f, 93.4f, 9f, 6.6f, 9f); poly(Second, 3f, 32f, 97f, 32f, 99.6f, 45f, 0.4f, 45f); line(Dark, 8f, 39f, 34f, 39f, 1.4f, Color(0xFF7A6440)); box(Dark, 74f, 36f, 80f, 41.6f, 0.8f); box(Dark, 83f, 36f, 89f, 41.6f, 0.8f)
            for (x in listOf(12f, 54f)) { box(Dark, x, 11f, x + 34f, 30f, 1.4f); box(Body, x + 1.6f, 12.6f, x + 32.4f, 28.6f, 1f, Color(0xFF54443C)); keys(Second, x + 3f, 13.6f, x + 19f, 27.6f, 3, 4); dot(Light, x + 26f, 20.6f, 5.4f, Color(0xFFE3B65A)); dot(Second, x + 26f, 20.6f, 3f) }
            corners(Second, 0f, 47f, 100f, 59f, 0f, 0f, 2f, 2f, Color(0xFF7C4423)); for (k in 0..2) line(Dark, 2f, 49.6f + k * 3.2f, 98f, 49.2f + k * 3.2f + (k % 2), 0.9f, Color(0xFF54290F))
        } },
        // A whole machine with its own upright screen, drawing in light; the pad clips on below.
        "vectrex" to { sketch(0xFF2A2B30, 0xFF3D3F47, 0xFF0A0B0D, screen = 0xFF0E1A20, light = 0xFFD9DCE4) {
            path(Body, "M 10,0 L 68,0 Q 73,0 73.6,5 L 78,84 L 0,84 L 4.4,5 Q 5,0 10,0 Z"); path(Second, "M 13,5 L 65,5 L 69,73 L 9,73 Z"); path(Screen, "M 18,10 Q 39,7 60,10 L 63,67 Q 39,70 15,67 Z")
            path(Light, "M 39,24 L 47,44 L 39,39 L 31,44 Z", 1.6f, Color(0xFF9CF0FF)); path(Light, "M 24,18 L 30,15 L 33,21 L 27,25 Z", 1.2f, Color(0xFF9CF0FF)); path(Light, "M 48,54 L 55,51 L 58,58 L 51,62 Z", 1.2f, Color(0xFF9CF0FF)); line(Light, 39f, 19f, 39f, 13f, 1.4f, Color(0xFF9CF0FF)); line(Light, 58f, 76.6f, 66f, 76.6f, 1.8f)
            box(Body, 2f, 84f, 76f, 106f, 2.4f); box(Second, 5f, 87f, 73f, 103f, 1.4f); line(Dark, 15f, 97f, 15f, 91f, 3f); dot(Light, 15f, 91f, 3.6f, Color(0xFF8E929D)); for (k in 0..3) dot(Light, 32f + k * 11f, 95f, 3.6f, Color(0xFFE8E9EE))
        } },
        // Brown wood and black, a yellow game in its mouth, five keys and two plungers behind.
        "channelf" to { sketch(0xFF2D2926, 0xFF8A5A33, 0xFF121010, light = 0xFFE7E2D6) {
            path(Dark, "M 8,0 L 92,0 L 95,18 L 5,18 Z", c = Color(0xFF3E3833)); for (x in listOf(20f, 62f)) { box(Dark, x, 3f, x + 20f, 13f, 4f); line(Light, x + 3f, 8f, x + 14f, 8f, 4f, Color(0xFF6A625B)); path(Light, "M ${x + 14},4 L ${x + 19},6 L ${x + 19},10 L ${x + 14},12 Z", c = Color(0xFFB9B2A6)) }
            poly(Body, 5f, 18f, 95f, 18f, 100f, 46f, 0f, 46f); poly(Second, 4f, 20f, 9f, 20f, 5f, 44f, 0f, 44f); poly(Second, 91f, 20f, 96f, 20f, 100f, 44f, 95f, 44f); for (k in 0..4) { val x = 46f + k * 9f; box(Light, x, 27f, x + 6.6f, 37f, 1f, if (k == 0) red else Color(0xFFE7E2D6)) }; line(Light, 46f, 23f, 84f, 23f, 1.2f, Color(0xFF9A938A))
            corners(Body, 0f, 46f, 100f, 60f, 0f, 0f, 2f, 2f, Color(0xFF1D1A18)); box(Dark, 9f, 28f, 41f, 52f, 1.4f); path(Light, "M 11,34 L 39,34 L 41,58 L 9,58 Z", c = Color(0xFFF2C230)); path(Light, "M 14,40 L 36,40 L 37,52 L 13,52 Z", c = Color(0xFFE9632F))
        } },
        // The silver one with a whole flat alphabet for a keyboard.
        "odyssey2" to { sketch(0xFFB4B6BC, 0xFF8E9097, 0xFF1D1D21, light = 0xFFF0F1F4) {
            poly(Body, 8f, 0f, 92f, 0f, 100f, 64f, 0f, 64f); poly(Dark, 36f, 3f, 88f, 3f, 89.4f, 14f, 35f, 14f); box(Second, 42f, 5.6f, 68f, 10f, 0.8f, Color(0xFF45464D)); box(Light, 74f, 6f, 81f, 11f, 0.8f, red); line(Light, 11f, 7f, 27f, 7f, 1.8f, Color(0xFF6D7078)); line(Light, 10.6f, 11f, 20f, 11f, 1.2f, red)
            poly(Dark, 12f, 19f, 88f, 19f, 91f, 59f, 9f, 59f); keys(Light, 12f, 21f, 88f, 50f, 4, 11, Color(0xFFD9DBE1), slant = 1.6f); box(Light, 34f, 52f, 66f, 56.4f, 0.8f, Color(0xFFD9DBE1)); box(Light, 78f, 37f, 86f, 42f, 0.8f, red); corners(Dark, 0f, 64f, 100f, 72f, 0f, 0f, 3f, 3f, Color(0xFF35363C)); line(Second, 1f, 65f, 99f, 65f, 1.2f)
        } },
        // Black, two hollows for its keypads and a raised middle with four broad keys.
        "vc4000" to { sketch(0xFF2C2C30, 0xFF3D3E44, 0xFF101013, light = 0xFFE9EAEE) {
            path(Body, "M 8,4 Q 9,0 13,0 L 87,0 Q 91,0 92,4 L 100,50 L 0,50 Z"); path(Dark, "M 11,5 L 31,5 L 30,34 L 6,34 Z"); path(Dark, "M 89,5 L 69,5 L 70,34 L 94,34 Z")
            for (x in listOf(11f, 73f)) { box(Second, x, 7f, x + 16f, 32f, 1.6f, Color(0xFF4A4B53)); line(Dark, x + 8f, 13f, x + 8f, 10f, 3f); keys(Light, x + 2f, 18f, x + 14f, 30f, 3, 3, Color(0xFF9A9DA7)); box(Light, x + 3f, 14f, x + 6f, 16f, 0.6f, red); box(Light, x + 10f, 14f, x + 13f, 16f, 0.6f, red) }
            path(Second, "M 35,-3 L 65,-3 L 67,44 L 33,44 Z"); box(Dark, 38f, 1f, 62f, 6f, 0.8f); box(Light, 37f, 10f, 63f, 23f, 0.8f); slats(Dark, 40f, 13f, 53f, 20f, 3, 1.6f); dot(Dark, 58f, 16.6f, 2.2f); keys(Dark, 36f, 26f, 64f, 41f, 1, 4, Color(0xFF17171A)); corners(Body, 0f, 50f, 100f, 60f, 0f, 0f, 4f, 4f, Color(0xFF1F1F23))
        } },
        // Brown-black with gold keypads, a deck between them with a row of cream buttons.
        "arcadia" to { sketch(0xFF3A3430, 0xFF504842, 0xFF171412, light = 0xFFE8D9A8) {
            poly(Body, 6f, 4f, 94f, 4f, 100f, 48f, 0f, 48f); for (x in listOf(8f, 72f)) { box(Dark, x, 7f, x + 20f, 45f, 1.6f); box(Second, x + 1.4f, 8.6f, x + 18.6f, 43.4f, 1.2f, Color(0xFF29241F)); keys(Light, x + 3f, 11f, x + 17f, 29f, 4, 3, Color(0xFFD9BE6E)); dot(Light, x + 10f, 36.6f, 5.4f, Color(0xFFD9BE6E)); dot(Dark, x + 10f, 36.6f, 2f) }
            path(Second, "M 33,0 L 67,0 L 69,36 L 31,36 Z"); box(Dark, 37f, 3f, 63f, 9f, 0.8f); box(Light, 36f, 13f, 64f, 24f, 0.8f, Color(0xFFDADCE0)); for ((k, c) in listOf(0xFFE0342B, 0xFFF2B53A, 0xFF3F7BFF).withIndex()) line(Light, 39f, 16f + k * 2.4f, 46f, 16f + k * 2.4f, 1.4f, Color(c)); line(Dark, 50f, 18f, 61f, 18f, 1.6f); keys(Light, 35f, 26.4f, 65f, 33f, 1, 5); slats(Dark, 33f, 39f, 67f, 45f, 3, 1.6f)
            corners(Second, 0f, 48f, 100f, 57f, 0f, 0f, 2f, 2f, Color(0xFF6A4128)); line(Dark, 2f, 52f, 98f, 51.6f, 1f, Color(0xFF43260F))
        } },
        // Cream with everything you touch in sea green, a round-topped screen window.
        "megaduck" to { sketch(0xFFEFEBDD, 0xFFD6D0BD, 0xFF2A2F3A, screen = 0xFF8CA63A, light = 0xFF2FB39A) {
            path(Body, "M 8,0 L 56,0 Q 64,0 64,8 L 65,90 Q 65,100 55,100 L 9,100 Q -1,100 -1,90 L 0,8 Q 0,0 8,0 Z"); path(Dark, "M 10,6 L 54,6 Q 59,6 59,11 L 58,46 Q 58,52 50,52 L 14,52 Q 6,52 6,46 L 5,11 Q 5,6 10,6 Z"); box(Screen, 14f, 11f, 50f, 44f, 0.8f); line(Light, 20f, 48.4f, 44f, 48.4f, 1.1f, Color(0xFFB9BDC8)); dot(Light, 9.6f, 22f, 1.3f, lamp)
            dpad(17f, 66f, 9.4f, Light); dot(Light, 41f, 62.6f, 4.9f); dot(Light, 54f, 61f, 4.9f); box(Dark, 38f, 74f, 46f, 77f, 1.4f); box(Dark, 50f, 74f, 58f, 77f, 1.4f); for (k in 0..3) line(Second, 41f + k * 4.4f, 93f, 45f + k * 4.4f, 84f, 2f, Color(0xFFB9B39F)); line(Dark, 8f, 86f, 22f, 86f, 1.8f)
        } },
        // The screen tilts up on a neck, broad as the body; pale green buttons.
        "supervision" to { sketch(0xFFA3A5A8, 0xFF85878B, 0xFF1D2023, screen = 0xFF8FA63E, light = 0xFF67D6B8) {
            path(Body, "M 10,0 L 90,0 Q 97,0 97.4,7 L 100,54 Q 100,61 93,61 L 7,61 Q 0,61 0,54 L 2.6,7 Q 3,0 10,0 Z"); path(Dark, "M 11,6 L 89,6 L 92,54 L 8,54 Z"); path(Screen, "M 25,12 L 75,12 L 77,48 L 23,48 Z"); line(Light, 14f, 9f, 40f, 9f, 1.2f); line(Light, 12f, 50.6f, 21f, 50.6f, 1.6f)
            box(Second, 24f, 60f, 76f, 67f, 1.6f); path(Body, "M 10,66 L 90,66 Q 96,66 96,72 L 94,96 Q 92,114 72,114 L 28,114 Q 8,114 6,96 L 4,72 Q 4,66 10,66 Z")
            dot(Second, 24f, 82f, 12.4f); path(Dark, "M 24,72 L 34,82 L 24,92 L 14,82 Z"); oval(Light, 66f, 86f, 6.4f, 5f); oval(Light, 82f, 81f, 6.4f, 5f); box(Dark, 44f, 71f, 54f, 74.4f, 1.4f); box(Dark, 58f, 71f, 68f, 74.4f, 1.4f); for (k in 0..2) line(Second, 40f, 100f + k * 3.6f, 60f, 100f + k * 3.6f, 1.6f)
        } },
        // The colour one: dark crystal, the same two groups of four, a brighter, larger screen.
        "wonderswancolor" to { sketch(0xFF3B3F8F, 0xFF5B61B8, 0xFF15162B, screen = 0xFF58C7C2, light = 0xFFE6E8F7) {
            path(Body, "M 6,1 L 86,1 C 95,1 100,7 100,17 L 100,43 C 100,54 94,59 83,59 L 6,59 Q 0,59 0,53 L 0,7 Q 0,1 6,1 Z"); path(Dark, "M 26,5 L 74,5 Q 79,5 79,10 L 79,48 Q 79,53 74,53 L 26,53 Q 21,53 21,48 L 21,10 Q 21,5 26,5 Z"); box(Screen, 26f, 10f, 74f, 44f, 0.4f)
            path(Light, "M 26,44 L 40,27 L 50,36 L 60,24 L 74,44 Z", c = Color(0xFFF2913C)); dot(Light, 66f, 17f, 3f, Color(0xFFFFE08A)); line(Second, 40f, 48.6f, 60f, 48.6f, 1.4f)
            diamond(10.6f, 17f, 5.8f, 2.6f, Light, List(4) { Color(0xFFB9BDE8) }); diamond(10.6f, 41f, 5.8f, 2.6f, Light, List(4) { Color(0xFFB9BDE8) }); dot(Light, 85f, 41f, 3.6f, Color(0xFFB9BDE8)); dot(Light, 93f, 34f, 3.6f, Color(0xFFB9BDE8)); slats(Second, 84f, 13f, 94f, 22f, 4, 1.3f); dot(Light, 88f, 50f, 1.1f, green)
        } },
        // Made by hand: a bare green board, one big chip, two ports for old pads.
        "uzebox" to { sketch(0xFF1F6FA0, 0xFFC9CCD4, 0xFF16181C, light = 0xFFE9C65A) {
            box(Body, 0f, 6f, 100f, 74f, 3f); for ((x, y) in listOf(5f to 11f, 95f to 11f, 5f to 69f, 95f to 69f)) { dot(Light, x, y, 3f); dot(Dark, x, y, 1.4f) }
            box(Dark, 24f, 26f, 76f, 42f, 1f); ribs(Second, 27f, 24f, 73f, 24f, 14, 1.4f); ribs(Second, 27f, 44f, 73f, 44f, 14, 1.4f); dot(Second, 29f, 34f, 1.8f, Color(0xFF5B5F69)); line(Light, 38f, 34f, 64f, 34f, 1.4f, Color(0xFF8E929D))
            for (x in listOf(12f, 54f)) { box(Dark, x, 54f, x + 34f, 82f, 4f, Color(0xFF3A3C44)); box(Dark, x + 3f, 66f, x + 31f, 78f, 5f); for (k in 0..6) dot(Second, x + 6.4f + k * 3.6f, 72f, 1.2f) }
            box(Second, 12f, 0f, 26f, 14f, 1f); box(Second, 34f, 0f, 44f, 12f, 1f, Color(0xFFF2C230)); box(Second, 48f, 0f, 58f, 12f, 1f, Color(0xFFE8E9EE)); box(Second, 62f, 0f, 72f, 12f, 1f, red); dot(Light, 88f, 24f, 2.4f, green); box(Second, 82f, 32f, 92f, 38f, 2.6f)
        } },
    )
}
