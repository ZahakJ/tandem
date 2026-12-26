package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** The rest of the machines most people have (ConsoleArt.kt has the first of them). */
/** Computers and phones, and the systems that never were one machine: each as the thing people know it by. */
internal object ConsoleArtDesk {
    private val red = Color(0xFFE0342B)
    private val lamp = Color(0xFFFF5A46)
    private val green = Color(0xFF55D66B)
    private val blue = Color(0xFF3F7BFF)

    val machines: Map<String, () -> Sketch> = mapOf(
        // Cream and brown: keyboard with its deck at the back, the monitor's controls down one side.
        "pc88" to { sketch(0xFFE3DCC8, 0xFFC4BCA5, 0xFF3F3A33, screen = 0xFF223330, light = 0xFFF6F2E6) {
            box(Body, 12f, 0f, 88f, 52f, 3f); box(Dark, 16f, 4f, 71f, 47f, 3f); path(Screen, "M 20,8 Q 43,5.6 67,8 L 66.4,43 Q 43,45 20.6,43 Z"); line(Light, 26f, 15f, 44f, 15f, 1.8f, green); line(Light, 26f, 20f, 52f, 20f, 1.8f, Color(0xFFF2C64A)); line(Light, 26f, 25f, 38f, 25f, 1.8f, Color(0xFF6FD0FF))
            box(Second, 74f, 5f, 85f, 46f, 1.4f); for (k in 0..3) dot(Dark, 79.5f, 12f + k * 7f, 2f); box(Light, 76.6f, 38f, 82.4f, 43f, 1f, red); box(Second, 34f, 52f, 66f, 56f)
            poly(Body, 4f, 56f, 96f, 56f, 100f, 92f, 0f, 92f); poly(Dark, 8f, 58f, 92f, 58f, 92.8f, 64f, 7.4f, 64f); keys(Second, 5f, 66f, 74f, 84f, 4, 14, Color(0xFF5B544A)); box(Second, 20f, 84.4f, 58f, 89f, 0.8f, Color(0xFF5B544A)); keys(Second, 78f, 66f, 95f, 89f, 4, 3, Color(0xFF5B544A)); dot(Light, 88f, 61f, 1.2f, lamp); corners(Second, 0f, 92f, 100f, 97f, 0f, 0f, 2f, 2f)
        } },
        // The office box: a long flat unit, twin drives on end beside it, dark keys before them.
        "pc98" to { sketch(0xFFD9DAD6, 0xFFBDBFBA, 0xFF45463F, screen = 0xFF1B2430, light = 0xFFF1F2EF) {
            poly(Body, 3f, 6f, 60f, 6f, 62f, 18f, 0f, 18f); box(Body, 0f, 18f, 62f, 46f, 1.4f); box(Dark, 4f, 22f, 58f, 25f, 0.6f); slats(Second, 5f, 31f, 30f, 41f, 4, 1.4f); box(Second, 44f, 33f, 56f, 41f, 1f); dot(Light, 50f, 37f, 2.2f, lamp)
            poly(Second, 66f, 0f, 97f, 0f, 100f, 5f, 66f, 5f); box(Body, 66f, 5f, 100f, 50f, 1.4f, Color(0xFFCFC9B5)); for (x in listOf(69f, 84f)) { box(Second, x, 9f, x + 13f, 46f, 1f, Color(0xFFE3DEC9)); line(Dark, x + 6.5f, 13f, x + 6.5f, 42f, 1.8f); box(Dark, x + 4f, 23f, x + 9f, 32f, 0.8f) }
            poly(Body, 2f, 54f, 98f, 54f, 102f, 88f, -2f, 88f); poly(Dark, 5f, 57f, 95f, 57f, 97.6f, 83f, 2.4f, 83f, c = Color(0xFF6A6A60)); keys(Light, 5f, 58f, 70f, 77f, 4, 15, Color(0xFFD6D2BE), slant = 0.6f); keys(Light, 74f, 58f, 94.6f, 81f, 4, 4, Color(0xFFD6D2BE)); box(Light, 18f, 77f, 54f, 81.6f, 0.8f, Color(0xFFD6D2BE)); corners(Second, -2f, 88f, 102f, 93f, 0f, 0f, 2f, 2f)
        } },
        // Grey, with slanting vents and slanting function keys behind a full keyboard.
        "atarist" to { sketch(0xFFC9CACB, 0xFFABADAF, 0xFF4B4D52, light = 0xFFEDEEEE) {
            poly(Body, 4f, 0f, 96f, 0f, 100f, 56f, 0f, 56f); for (k in 0..18) line(Dark, 12f + k * 4.2f, 2.4f, 8f + k * 4.2f, 12f, 1.3f, Color(0xFF85878B))
            for (k in 0..9) { val x = 8f + k * 6.6f; path(Second, "M ${x + 2},15 L ${x + 7.6f},15 L ${x + 5.6f},21 L $x,21 Z", c = Color(0xFF8E9196)) }
            keys(Light, 4f, 24f, 68f, 45f, 4, 14, Color(0xFFF0F0EE), slant = 0.8f); box(Light, 17f, 45.4f, 54f, 50.4f, 0.8f, Color(0xFFF0F0EE)); keys(Second, 71f, 24f, 80f, 40f, 3, 2, Color(0xFFA2A5AA)); keys(Light, 83f, 24f, 96f, 50.4f, 5, 3, Color(0xFFF0F0EE)); corners(Second, 0f, 56f, 100f, 64f, 0f, 0f, 2f, 2f); line(Dark, 68f, 60f, 86f, 60f, 1.6f); dot(Light, 7f, 60f, 1.4f, green)
        } },
        // One white block from screen to keys, the tube in a tapering hood, a tape deck by the little keys.
        "pet" to { sketch(0xFFECE9DF, 0xFFD3CFC2, 0xFF2A2A2C, screen = 0xFF16302C, light = 0xFFFBFAF5) {
            path(Body, "M 26,0 L 74,0 L 82,46 L 18,46 Z"); path(Dark, "M 27,4 L 73,4 L 78,42 L 22,42 Z"); path(Screen, "M 32,9 Q 50,7 68,9 L 71,37 Q 50,39 29,37 Z"); line(Light, 36f, 16f, 50f, 16f, 1.6f, Color(0xFF6FE8C8)); line(Light, 36f, 21f, 44f, 21f, 1.6f, Color(0xFF6FE8C8)); box(Light, 36f, 25f, 39f, 28.6f, c = Color(0xFF6FE8C8))
            path(Second, "M 34,46 L 66,46 L 68,50 L 32,50 Z"); poly(Body, 10f, 50f, 90f, 50f, 93f, 62f, 7f, 62f); poly(Dark, 11f, 52f, 89f, 52f, 91f, 60f, 9f, 60f); line(Light, 16f, 56f, 30f, 56f, 1.4f); line(Light, 46f, 56f, 56f, 56f, 1.8f)
            poly(Body, 7f, 62f, 93f, 62f, 100f, 96f, 0f, 96f); poly(Dark, 10f, 68f, 31f, 68f, 30f, 88f, 7f, 88f); box(Second, 13f, 71f, 27f, 79f, 0.8f, Color(0xFF4A4B50)); for (k in 0..4) box(Light, 10f + k * 3.9f, 82f, 13f + k * 3.9f, 86f, 0.4f, Color(0xFF9A9CA2)); keys(Second, 35f, 68f, 68f, 88f, 4, 10, Color(0xFF6A8FC0)); keys(Second, 72f, 68f, 90f, 88f, 4, 4, Color(0xFFC96A5A)); corners(Second, 0f, 96f, 100f, 102f, 0f, 0f, 3f, 3f)
        } },
        // Charcoal with white keys, four arrow keys meeting in a diamond.
        "plus4" to { sketch(0xFF3A3B40, 0xFF4E5057, 0xFF1A1B1E, light = 0xFFE9EAEC) {
            poly(Body, 6f, 0f, 94f, 0f, 100f, 54f, 0f, 54f); ribs(Dark, 10f, 3f, 90f, 9f, 27, 1.2f); keys(Second, 8f, 13f, 60f, 18f, 1, 8, Color(0xFF9EA1A9)); keys(Light, 5f, 20.6f, 74f, 41f, 4, 14, Color(0xFFE9EAEC), slant = 1f); box(Light, 20f, 42f, 58f, 47f, 0.8f)
            for (d in listOf("M 87,18 L 92.6,26 L 81.4,26 Z", "M 87,46 L 92.6,38 L 81.4,38 Z", "M 77,32 L 84,27 L 84,37 Z", "M 97,32 L 90,27 L 90,37 Z")) path(Light, d); corners(Second, 0f, 54f, 100f, 61f, 0f, 0f, 3f, 3f, Color(0xFF26272B)); box(Light, 78f, 11.6f, 90f, 14.4f, 0.6f, Color(0xFF9EA1A9)); dot(Light, 93f, 13f, 1.3f, lamp)
        } },
        // The off-white loaf before the beige one: dark brown keys, four orange-brown ones.
        "vic20" to { sketch(0xFFEDE8DA, 0xFFD2CBB8, 0xFF38302B, light = 0xFFFAF7EE) {
            path(Body, "M 7,0 L 93,0 Q 95,0 95.6,2 L 100,45 L 0,45 L 4.4,2 Q 5,0 7,0 Z"); box(Second, 8f, 3f, 48f, 10f, 1f); line(Dark, 12f, 6.6f, 34f, 6.6f, 1.6f, Color(0xFF3F7BB8)); ribs(Second, 58f, 3.6f, 90f, 9.6f, 11, 1.3f); dot(Light, 52.6f, 6.6f, 1.5f, lamp)
            poly(Dark, 6f, 13f, 80f, 13f, 82f, 41f, 3.6f, 41f); keys(Dark, 5f, 14f, 80.6f, 34f, 4, 15, Color(0xFF5B4B41), slant = 1.4f); box(Dark, 21f, 34.8f, 62f, 39.6f, 0.8f, Color(0xFF5B4B41)); poly(Dark, 84f, 13f, 93f, 13f, 95f, 41f, 85f, 41f); keys(Light, 85.6f, 14f, 93.4f, 40f, 4, 1, Color(0xFFD08A3C)); corners(Second, 0f, 45f, 100f, 54f, 0f, 0f, 4f, 4f); line(Light, 1f, 46f, 99f, 46f, 1f)
        } },
        // Dark, with a blue screen above and green, red and blue among the keys, its deck built in.
        "amstradcpc" to { sketch(0xFF36383D, 0xFF4B4D54, 0xFF17181B, screen = 0xFF2348D8, light = 0xFFF2D24B) {
            path(Body, "M 21,0 L 79,0 L 82,56 L 18,56 Z"); path(Dark, "M 25,4 L 75,4 L 77.4,51 L 22.6,51 Z"); path(Screen, "M 29,9 Q 50,7 71,9 L 72.4,46 Q 50,48 27.6,46 Z"); line(Light, 34f, 15f, 56f, 15f, 1.6f); line(Light, 34f, 20f, 50f, 20f, 1.6f); line(Light, 34f, 28f, 42f, 28f, 1.6f); box(Light, 34f, 32f, 37f, 35.6f); box(Second, 32f, 56f, 68f, 60f)
            poly(Body, 2f, 60f, 98f, 60f, 100f, 86f, 0f, 86f); keys(Dark, 10f, 65f, 56f, 79f, 3, 11, Color(0xFF15161A)); for (y in listOf(65f, 70f)) box(Light, 4f, y, 9.4f, y + 4f, 0.6f, Color(0xFF3FAE62)); box(Light, 4f, 75f, 9.4f, 79f, 0.6f, Color(0xFF3FAE62)); box(Light, 18f, 79.6f, 48f, 83.4f, 0.6f, Color(0xFF8E929D)); keys(Second, 59f, 65f, 70f, 79f, 3, 3, Color(0xFF3F6FD8)); box(Light, 50f, 79.6f, 56f, 83.4f, 0.6f, blue)
            box(Dark, 74f, 63f, 96f, 76f, 1f); box(Second, 78f, 66f, 92f, 73f, 0.8f, Color(0xFF7E2B2B)); for (k in 0..5) box(Light, 74f + k * 3.7f, 78f, 77f + k * 3.7f, 83f, 0.4f, if (k == 0) red else Color(0xFFB9BDC8)); corners(Second, 0f, 86f, 100f, 92f, 0f, 0f, 2f, 2f, Color(0xFF26272B))
        } },
        // Tiny and black, soft grey keys, four bright stripes cut across one corner.
        "zxspectrum" to { sketch(0xFF26262A, 0xFF38393F, 0xFF101013, light = 0xFFA9ADB8) {
            box(Body, 0f, 0f, 100f, 61f, 4f); poly(Second, 3f, 2f, 97f, 2f, 97f, 9f, 3f, 9f); line(Light, 7f, 5.6f, 24f, 5.6f, 1.6f, Color(0xFFE8E9EE)); keys(Light, 5f, 12f, 95f, 53f, 4, 10, Color(0xFF9AA0AD), gap = 0.34f)
            for ((k, c) in listOf(0xFFE0342B, 0xFFF2D24B, 0xFF3FAE62, 0xFF35B7D9).withIndex()) { val x = 83f + k * 4.2f; path(Light, "M $x,61 L 100,${61 - (100 - x) * 1.25f} L 100,${61 - (95.8f - x) * 1.25f} L ${x + 4.2f},61 Z", c = Color(c)) }
        } },
        // A black wedge with a flat, printed keyboard: hardly more than a doorstop.
        "zx81" to { sketch(0xFF1F1F22, 0xFF33343A, 0xFF0C0C0E, light = 0xFFD9DBE1) {
            path(Body, "M 10,0 L 90,0 Q 93,0 93.4,3 L 100,74 Q 100,78 96,78 L 4,78 Q 0,78 0,74 L 6.6,3 Q 7,0 10,0 Z"); path(Second, "M 11,3 L 89,3 L 90.6,20 L 9.4,20 Z"); line(Light, 60f, 14f, 84f, 14f, 1.8f, red); slats(Dark, 14f, 7f, 44f, 15f, 4, 1.4f)
            path(Dark, "M 8,26 L 92,26 L 96,70 L 4,70 Z"); keys(Light, 7f, 28f, 93f, 68f, 4, 10, Color(0xFF4B4D55), gap = 0.18f, slant = 2f); for (y in 0..3) for (x in 0..9) line(Light, 11f + x * 8.6f, 34f + y * 10f, 13f + x * 8.6f, 34f + y * 10f, 1.4f)
        } },
        // The red one: a monitor and machine of one colour, built to match.
        "x1" to { sketch(0xFFC2323A, 0xFF9A222B, 0xFF221A1C, screen = 0xFF1E2B45, light = 0xFFF2E9E6) {
            box(Body, 13f, 0f, 87f, 50f, 3f); box(Dark, 17f, 4f, 72f, 46f, 2.6f); path(Screen, "M 21,8 Q 44,6 68,8 L 67.4,42 Q 44,44 21.6,42 Z"); path(Light, "M 21.6,42 L 36,26 L 46,34 L 56,22 L 67.4,42 Z", c = Color(0xFFE85BA8)); dot(Light, 31f, 16f, 3.4f, Color(0xFFFFE08A)); for (k in 0..3) box(Dark, 76f, 8f + k * 6f, 83f, 12f + k * 6f, 0.8f); dot(Light, 79.6f, 38f, 3f)
            box(Second, 5f, 50f, 95f, 66f, 1.6f); box(Dark, 9f, 53.6f, 38f, 62.4f, 0.8f); line(Light, 13f, 58f, 34f, 58f, 1.4f); for (k in 0..4) box(Light, 44f + k * 6f, 55f, 48.6f + k * 6f, 61f, 0.6f); dot(Light, 86f, 58f, 1.8f, green)
            poly(Body, 4f, 69f, 96f, 69f, 100f, 92f, 0f, 92f); keys(Light, 5f, 71f, 73f, 87f, 4, 14, slant = 0.6f); keys(Light, 77f, 71f, 95f, 87f, 4, 4); corners(Second, 0f, 92f, 100f, 97f, 0f, 0f, 2f, 2f)
        } },
        // Two slim towers side by side, joined at the top by a handle.
        "x68000" to { sketch(0xFF4A4C52, 0xFF35373C, 0xFF141518, light = 0xFFD9DBE1) {
            path(Second, "M 4,4 L 12,0 L 92,0 L 96,4 Z", c = Color(0xFF6A6D75)); box(Body, 0f, 4f, 42f, 96f, 1.6f); box(Second, 42f, 7f, 54f, 94f); box(Body, 54f, 4f, 96f, 96f, 1.6f); box(Dark, 30f, 1f, 66f, 6f, 1.6f)
            box(Second, 5f, 9f, 37f, 26f, 1f); line(Light, 10f, 15f, 24f, 15f, 1.8f); line(Light, 10f, 20f, 18f, 20f, 1.4f, lamp); for (x in listOf(13f, 28f)) { line(Dark, x, 34f, x, 72f, 2.8f); box(Second, x - 3.6f, 46f, x + 3.6f, 60f, 1.2f, Color(0xFF7C8089)) }; dot(Light, 9f, 86f, 2f, green); dot(Light, 16f, 86f, 2f, lamp); box(Dark, 24f, 82f, 36f, 90f, 1f)
            for (k in 0..11) line(Second, 60f, 16f + k * 5f, 90f, 16f + k * 5f, 1.8f); box(Dark, 60f, 80f, 90f, 90f, 1.4f); dot(Light, 67f, 85f, 2f, Color(0xFF9A9EA9)); dot(Light, 75f, 85f, 2f, Color(0xFF9A9EA9)); dot(Light, 83f, 85f, 2f, Color(0xFF9A9EA9)); box(Dark, -3f, 96f, 99f, 101f, 1.4f)
        } },
        // The cream schoolroom machine: black keys, a line of red-orange ones above.
        "bbcmicro" to { sketch(0xFFE9E1C6, 0xFFCFC5A5, 0xFF26262A, light = 0xFFFAF6E8) {
            poly(Body, 4f, 0f, 96f, 0f, 100f, 62f, 0f, 62f); slats(Second, 8f, 4f, 92f, 15f, 5, 1.5f, Color(0xFFB9AE8B)); poly(Dark, 5f, 20f, 95f, 20f, 97.6f, 57f, 2.4f, 57f); keys(Light, 14f, 22f, 86f, 28f, 1, 10, Color(0xFFE2542E)); line(Light, 8f, 25f, 11f, 25f, 1.8f, lamp)
            keys(Second, 6f, 30f, 94f, 50f, 4, 14, Color(0xFF4A4B52), slant = 0.8f); box(Second, 24f, 50.4f, 70f, 55f, 0.8f, Color(0xFF4A4B52)); keys(Light, 82f, 30f, 93f, 34.8f, 1, 2, Color(0xFFB08A4A)); corners(Second, 0f, 62f, 100f, 72f, 0f, 0f, 2f, 2f)
        } },
        // Beige, a sloping front with the keys, a drive on the lid and a green screen on top.
        "apple2" to { sketch(0xFFD9CDB4, 0xFFBFB296, 0xFF433B31, screen = 0xFF12241A, light = 0xFFF0E8D6) {
            path(Body, "M 24,0 L 76,0 Q 79,0 79,3 L 79,42 L 21,42 L 21,3 Q 21,0 24,0 Z"); box(Dark, 25f, 4f, 66f, 38f, 3f); path(Screen, "M 28,7.6 Q 45,5.6 63,7.6 L 62.4,34 Q 45,36 28.6,34 Z"); line(Light, 33f, 13f, 48f, 13f, 1.7f, green); line(Light, 33f, 18f, 42f, 18f, 1.7f, green); box(Light, 33f, 22.6f, 36f, 26f, c = green); dot(Dark, 72.6f, 12f, 2.2f); dot(Dark, 72.6f, 20f, 2.2f); slats(Second, 70f, 28f, 75.4f, 36f, 3, 1.2f)
            box(Second, 25f, 42f, 75f, 53f, 1f); line(Dark, 30f, 47f, 70f, 47f, 2f); box(Dark, 46f, 45f, 54f, 50f, 0.8f); poly(Body, 6f, 53f, 94f, 53f, 98f, 68f, 2f, 68f); slats(Second, 10f, 57f, 24f, 64f, 3, 1.3f); slats(Second, 76f, 57f, 90f, 64f, 3, 1.3f)
            poly(Body, 2f, 68f, 98f, 68f, 104f, 94f, -4f, 94f); poly(Dark, 18f, 72f, 82f, 72f, 85f, 90f, 15f, 90f); keys(Second, 18f, 73f, 82f, 85f, 3, 13, Color(0xFF7A6A55), slant = 0.8f); box(Second, 32f, 85f, 68f, 88.6f, 0.6f, Color(0xFF7A6A55)); corners(Second, -4f, 94f, 104f, 100f, 0f, 0f, 2f, 2f)
        } },
        // The pocket organiser: a pale screen to write on, four round buttons under it and the pen beside.
        "palm" to { sketch(0xFF5B5F68, 0xFF787D88, 0xFF24262B, screen = 0xFFB9C6A0, light = 0xFFE4E6EA) {
            path(Body, "M 8,0 L 60,0 Q 68,0 68,8 L 70,88 Q 70,104 54,104 L 14,104 Q -2,104 -2,88 L 0,8 Q 0,0 8,0 Z"); box(Second, 5f, 6f, 63f, 80f, 2f); box(Screen, 8f, 9f, 60f, 60f, 0.6f); box(Dark, 8f, 9f, 60f, 15f, c = Color(0xFF5C6A48)); for (k in 0..2) for (j in 0..2) box(Dark, 14f + k * 15f, 20f + j * 13f, 23f + k * 15f, 28f + j * 13f, 1.4f, Color(0xFF5C6A48))
            box(Screen, 8f, 62f, 60f, 77f, 0.6f, Color(0xFFCBD5B4)); line(Dark, 20f, 62f, 20f, 77f, 0.9f); line(Dark, 48f, 62f, 48f, 77f, 0.9f); path(Dark, "M 27,73 L 32,65 L 37,73", 1.6f); dot(Dark, 10f, 91f, 5.4f); dot(Dark, 58f, 91f, 5.4f); dot(Dark, 23f, 94f, 4.6f); dot(Dark, 45f, 94f, 4.6f); box(Dark, 30f, 88f, 38f, 92f, 1.8f); box(Dark, 30f, 95f, 38f, 99f, 1.8f)
            line(Dark, 77f, 14f, 77f, 88f, 5.4f); line(Light, 77f, 14f, 77f, 70f, 2.4f); path(Dark, "M 74.4,90 L 79.6,90 L 77,98 Z")
        } },
        // The phone before the smart ones: a small screen, a ring of keys and twelve more.
        "j2me" to { sketch(0xFF2F4E8F, 0xFFAFB6C6, 0xFF171B26, screen = 0xFF7ED0E8, light = 0xFFECEFF6) {
            path(Body, "M 10,0 L 42,0 Q 52,0 52,12 L 54,96 Q 54,110 40,110 L 12,110 Q -2,110 -2,96 L 0,12 Q 0,0 10,0 Z"); path(Second, "M 6,6 L 46,6 L 48,52 Q 26,60 4,52 Z"); box(Dark, 8f, 10f, 44f, 48f, 1.6f); box(Screen, 10.6f, 12.6f, 41.4f, 45.4f, 0.6f); box(Dark, 10.6f, 12.6f, 41.4f, 17f, c = Color(0xFF23507A)); line(Light, 20f, 4f, 32f, 4f, 1.8f, Color(0xFF17305F))
            path(Light, "M 14,38 L 14,41 L 28,41 L 28,30 L 36,30", 3f, Color(0xFF2E7D4F)); dot(Light, 20f, 25f, 2f, red); dot(Second, 26f, 61f, 6.6f); dot(Body, 26f, 61f, 3.4f); box(Light, 6f, 57f, 16f, 61f, 1.8f, green); box(Light, 36f, 57f, 46f, 61f, 1.8f, red); keys(Light, 4f, 71f, 48f, 102f, 4, 3, gap = 0.26f)
        } },
        // The game phone, shaped like a taco: screen in the middle, a pad one side and number keys the other.
        "ngage" to { sketch(0xFF4D5563, 0xFF6D7788, 0xFF1B1E25, screen = 0xFF7FC3E8, light = 0xFFE3E6EC) {
            path(Body, "M 26,2 Q 50,-3 74,2 C 92,4 100,14 100,27 C 100,42 90,52 74,54 L 66,58 L 34,58 L 26,54 C 10,52 0,42 0,27 C 0,14 8,4 26,2 Z"); path(Second, "M 34,3 L 66,3 L 69,54 L 31,54 Z", c = Color(0xFFB9C0CC)); box(Dark, 36f, 6f, 64f, 44f, 1.4f); box(Screen, 38f, 8f, 62f, 41.6f, 0.4f); path(Dark, "M 38,41.6 L 45,30 L 50,35 L 55,28 L 62,41.6 Z", c = Color(0xFF2E6A4F)); dot(Light, 55f, 17f, 2.4f, Color(0xFFFFE08A))
            dot(Dark, 16f, 25f, 9.6f); dpad(16f, 25f, 7.4f, Light, Color(0xFF9AA2B1)); dot(Light, 8f, 43f, 2.6f, green); dot(Light, 22f, 45.6f, 2.6f, Color(0xFF9AA2B1)); keys(Light, 73f, 12f, 94f, 42f, 4, 3, gap = 0.28f); dot(Light, 80f, 47f, 2.4f, red); line(Dark, 44f, 49f, 56f, 49f, 2f)
        } },
        // A console that is only imagined: sixteen colours on a tiny screen in a small friendly shell.
        "pico8" to { sketch(0xFF29366F, 0xFFFF77A8, 0xFF141A3A, screen = 0xFF1D2B53, light = 0xFFFFF1E8) {
            box(Body, 0f, 0f, 80f, 98f, 9f); box(Dark, 7f, 7f, 73f, 69f, 3f); box(Screen, 10f, 10f, 70f, 66f)
            for ((k, c) in listOf(0xFFFF004D, 0xFFFFA300, 0xFFFFEC27, 0xFF00E436, 0xFF29ADFF, 0xFF83769C, 0xFFFF77A8).withIndex()) box(Light, 15f + k * 7.2f, 14.6f, 21f + k * 7.2f, 20.6f, c = Color(c))
            box(Light, 26f, 29f, 37f, 35f, c = Color(0xFFFF004D)); box(Light, 43f, 29f, 54f, 35f, c = Color(0xFFFF004D)); box(Light, 20.4f, 34.6f, 59.6f, 46f, c = Color(0xFFFF004D)); box(Light, 26f, 45.6f, 54f, 51.6f, c = Color(0xFFFF004D)); box(Light, 31.6f, 51.2f, 48.4f, 57.2f, c = Color(0xFFFF004D)); box(Light, 37.2f, 56.8f, 42.8f, 62.6f, c = Color(0xFFFF004D)); box(Light, 26f, 34.6f, 31.6f, 40.2f, c = Color(0xFFFFCCAA))
            dpad(17f, 83f, 8f, Second); dot(Second, 53f, 86f, 4.6f); dot(Second, 67f, 80f, 4.6f, Color(0xFF29ADFF))
        } },
        // A tiny computer to make games on: code on the left of its screen, the picture on the right.
        "tic80" to { sketch(0xFFE8E4DA, 0xFFC5BFB0, 0xFF2B2D42, screen = 0xFF1A1C2C, light = 0xFF73EFF7) {
            box(Body, 8f, 0f, 92f, 58f, 7f); box(Dark, 14f, 6f, 86f, 50f, 4f); box(Screen, 17f, 9f, 83f, 47f, 1.4f); for ((k, c) in listOf(0xFFEF7D57, 0xFFFFCD75, 0xFFA7F070, 0xFF41A6F6, 0xFFEF7D57).withIndex()) line(Light, 21f + (k % 2) * 3f, 15f + k * 6.4f, 38f + (k % 3) * 4f, 15f + k * 6.4f, 2.2f, Color(c))
            box(Light, 53f, 13f, 79f, 43f, c = Color(0xFF3B5DC9)); box(Light, 53f, 35f, 79f, 43f, c = Color(0xFF38B764)); box(Light, 60f, 27f, 68f, 35f, c = Color(0xFFFFCD75)); box(Light, 71f, 17f, 75f, 21f, c = Color(0xFFF4F4F4)); path(Second, "M 38,58 L 62,58 L 66,66 L 34,66 Z"); poly(Body, 2f, 66f, 98f, 66f, 102f, 88f, -2f, 88f); keys(Dark, 4f, 69f, 96f, 85f, 3, 12, Color(0xFF566C86), slant = 1f)
        } },
        // Four shades and nothing more: a cartridge that is its own little console.
        "wasm4" to { sketch(0xFF654FF0, 0xFF4B37C4, 0xFF071821, screen = 0xFFE0F8CF, light = 0xFF86C06C) {
            path(Body, "M 6,0 L 84,0 Q 90,0 90,6 L 90,94 Q 90,100 84,100 L 6,100 Q 0,100 0,94 L 0,6 Q 0,0 6,0 Z"); path(Dark, "M 31,-1 L 59,-1 L 59,3 Q 59,12 45,12 Q 31,12 31,3 Z"); box(Second, 9f, 17f, 81f, 70f, 3f); box(Dark, 12f, 20f, 78f, 67f, 1f); box(Screen, 15f, 23f, 75f, 64f)
            box(Dark, 15f, 54f, 75f, 64f, c = Color(0xFF306850)); box(Light, 24f, 44f, 34f, 54f); box(Light, 34f, 34f, 44f, 54f); box(Dark, 52f, 44f, 60f, 54f); box(Dark, 54f, 38f, 58f, 44f); box(Light, 64f, 27f, 70f, 33f); dpad(20f, 85f, 8f, Light, Color(0xFFE0DAFF)); dot(Light, 58f, 88f, 5f, Color(0xFFE0DAFF)); dot(Light, 73f, 82f, 5f, Color(0xFFE0DAFF))
        } },
        // The one you write in on a tablet: lines of a program, a cursor, a finger's pad drawn on the glass.
        "lowresnx" to { sketch(0xFFE6E8ED, 0xFFC4C8D1, 0xFF23252E, screen = 0xFF2B2F77, light = 0xFFFFFFFF) {
            box(Body, 0f, 0f, 100f, 72f, 6f); box(Dark, 5f, 4f, 95f, 68f, 2.6f); box(Screen, 7f, 6f, 93f, 66f, 1f); for ((k, w) in listOf(34f, 22f, 44f, 28f).withIndex()) { line(Light, 13f, 14f + k * 7f, 17f, 14f + k * 7f, 2.2f, Color(0xFFF2C64A)); line(Light, 23f, 14f + k * 7f, 23f + w, 14f + k * 7f, 2.2f, if (k % 2 == 0) Color(0xFFE8E9FF) else Color(0xFF7ED0E8)) }
            box(Light, 13f, 39f, 17f, 44f); dpad(23f, 55f, 7f, Second, Color(0xFF7A80D8)); dot(Second, 72f, 57f, 4.6f, Color(0xFFE86AA0)); dot(Second, 84f, 52f, 4.6f, Color(0xFFE86AA0)); dot(Second, 97.4f, 36f, 1.4f)
        } },
        // As big as a bank card: white, a tiny black screen, a pad and two buttons.
        "arduboy" to { sketch(0xFFF1F2F4, 0xFFC3C7CF, 0xFF1E2026, screen = 0xFF060709, light = 0xFFFFFFFF) {
            box(Body, 0f, 0f, 62f, 100f, 6f); box(Second, 5f, 6f, 57f, 44f, 2f, Color(0xFF2C2F37)); box(Screen, 8f, 9f, 54f, 41f, 0.6f); box(Light, 12f, 32f, 50f, 34f); box(Light, 19f, 25f, 25f, 32f); box(Light, 35f, 21f, 38f, 32f); box(Light, 32f, 24f, 41f, 27f); box(Light, 44f, 14f, 47f, 17f); box(Light, 14f, 15f, 17f, 18f)
            dpad(18f, 67f, 10f); dot(Dark, 40f, 72f, 5f); dot(Dark, 53f, 63f, 5f); for ((x, y) in listOf(4f to 4f, 58f to 4f, 4f to 96f, 58f to 96f)) dot(Second, x, y, 1.6f); box(Second, 24f, 94f, 38f, 101f, 1f, Color(0xFF9A9FAB)); line(Second, 12f, 86f, 50f, 86f, 1f)
        } },
        // Sixteen keys and a row of red numerals: the kit board it was first typed into.
        "chip8" to { sketch(0xFF2E6B4A, 0xFFE4E0D2, 0xFF16181B, screen = 0xFFFF4B3E, light = 0xFFE9C65A) {
            box(Body, 0f, 0f, 84f, 100f, 2.6f); box(Dark, 6f, 6f, 78f, 28f, 1.4f)
            for (k in 0..3) { val x = 12f + k * 17f; for (d in listOf("M $x,10 L ${x + 8},10", "M $x,17 L ${x + 8},17", "M $x,24 L ${x + 8},24", "M ${x + 9},11 L ${x + 9},16", "M ${x - 1},18 L ${x - 1},23")) path(Screen, d, 1.9f) }
            keys(Second, 6f, 33f, 60f, 94f, 4, 4, gap = 0.2f); for (y in 0..3) for (x in 0..3) line(Dark, 11.4f + x * 13.5f, 40.6f + y * 15.2f, 14.6f + x * 13.5f, 40.6f + y * 15.2f, 2.2f); box(Dark, 65f, 34f, 78f, 60f, 0.8f); ribs(Light, 63.6f, 37f, 63.6f, 57f, 1, 1.4f); box(Dark, 65f, 66f, 78f, 80f, 0.8f); dot(Light, 68f, 89f, 2.4f, lamp); dot(Light, 76f, 89f, 2.4f)
        } },
        // A corridor, a gun barrel in the middle of it, a red sky at the far end.
        "doom" to { sketch(0xFF6A4A36, 0xFF8F6A4C, 0xFF1C1412, screen = 0xFFD8401F, light = 0xFFFFC24A) {
            box(Dark, 0f, 0f, 100f, 76f, 3f); path(Second, "M 3,3 L 97,3 L 66,24 L 34,24 Z", c = Color(0xFF4A3327)); path(Body, "M 3,3 L 34,24 L 34,46 L 3,64 Z"); path(Body, "M 97,3 L 66,24 L 66,46 L 97,64 Z"); path(Second, "M 3,64 L 34,46 L 66,46 L 97,64 Z", c = Color(0xFF55585A)); box(Screen, 34f, 24f, 66f, 46f); path(Dark, "M 34,46 L 34,40 L 42,32 L 48,40 L 56,30 L 66,42 L 66,46 Z")
            for ((x, y) in listOf(12f to 20f, 88f to 20f)) box(Light, x - 3f, y, x + 3f, y + 10f, 0.6f); line(Second, 20f, 14.6f, 20f, 54f, 1.4f); line(Second, 80f, 14.6f, 80f, 54f, 1.4f); path(Second, "M 43,70 L 46,44 L 54,44 L 57,70 Z", c = Color(0xFF9A9EA6)); line(Dark, 50f, 45f, 50f, 68f, 1.6f); path(Second, "M 39,70 L 42,56 L 58,56 L 61,70 Z", c = Color(0xFF7A4A28)); dot(Dark, 48f, 45.6f, 1.5f); dot(Dark, 52f, 45.6f, 1.5f)
            box(Second, 3f, 64f, 97f, 73f, c = Color(0xFF8E9196)); box(Dark, 7f, 66f, 25f, 71f); box(Dark, 43f, 65.4f, 57f, 71.8f); box(Dark, 75f, 66f, 93f, 71f); line(Screen, 11f, 68.6f, 21f, 68.6f, 2f); line(Screen, 79f, 68.6f, 89f, 68.6f, 2f); dot(Light, 50f, 68.6f, 1.9f, green)
        } },
        // A stone gate with a doorway of light in it.
        "quake" to { sketch(0xFF6E5A45, 0xFF8C7458, 0xFF241B14, screen = 0xFF7A5BE0, light = 0xFFE6B25A) {
            path(Body, "M 4,100 L 4,30 C 4,10 24,0 45,0 C 66,0 86,10 86,30 L 86,100 Z"); path(Dark, "M 19,100 L 19,36 C 19,22 32,14 45,14 C 58,14 71,22 71,36 L 71,100 Z"); path(Screen, "M 23,92 L 23,37 C 23,25 34,18 45,18 C 56,18 67,25 67,37 L 67,92 Z"); path(Light, "M 45,30 C 60,30 62,50 50,56 C 40,60 34,50 42,46", 3f, Color(0xFFC9B8FF)); path(Light, "M 45,78 C 30,80 27,58 36,46", 2.4f, Color(0xFFA48FF2)); dot(Light, 58f, 72f, 1.6f, Color(0xFFE3DAFF)); dot(Light, 31f, 34f, 1.4f, Color(0xFFE3DAFF))
            for ((x, y) in listOf(5f to 48f, 5f to 66f, 5f to 84f, 73f to 48f, 73f to 66f, 73f to 84f)) box(Second, x, y, x + 12f, y + 13f, 1f); path(Second, "M 39,1 L 51,1 L 49,13 L 41,13 Z"); path(Second, "M 11,20 L 20,10 L 27,18 L 19,28 Z"); path(Second, "M 79,20 L 70,10 L 63,18 L 71,28 Z"); box(Body, -3f, 92f, 93f, 104f, 1.6f); for (x in listOf(3f, 87f)) { line(Dark, x, 91f, x, 78f, 3f); path(Light, "M ${x - 4},76 Q $x,60 ${x + 4},76 Q $x,82 ${x - 4},76 Z", c = Color(0xFFFF9A3C)) }
        } },
        // A blast door half open on orange light, a blue spiral shot through the gap.
        "quake2" to { sketch(0xFF5C6257, 0xFF7C836F, 0xFF1D201C, screen = 0xFFE8862A, light = 0xFF6FD0FF) {
            box(Body, 0f, 0f, 100f, 78f, 4f); box(Dark, 8f, 8f, 92f, 78f, 1f); box(Screen, 33f, 10f, 67f, 78f); path(Second, "M 8,8 L 38,8 L 30,26 L 38,42 L 30,60 L 38,78 L 8,78 Z"); path(Second, "M 92,8 L 62,8 L 70,26 L 62,42 L 70,60 L 62,78 L 92,78 Z"); for (x in listOf(17f, 83f)) { box(Dark, x - 5f, 15f, x + 5f, 34f, 1f, Color(0xFF3D4239)); box(Dark, x - 5f, 50f, x + 5f, 70f, 1f, Color(0xFF3D4239)); line(Light, x, 20f, x, 29f, 2f, Color(0xFFF2C230)) }
            for (k in 0..6) { val x = 2f + k * 14f; path(Light, "M $x,46 Q ${x + 3.5f},34 ${x + 7},42 Q ${x + 10.5f},50 ${x + 14},42", 1.8f) }; line(Light, 0f, 42f, 100f, 42f, 1.4f, Color(0xFFFFFFFF)); for ((x, y) in listOf(4f to 4f, 96f to 4f, 4f to 74f, 96f to 74f)) dot(Dark, x, y, 1.6f)
        } },
        // A cave's mouth: a small door, a lamp over it, water under the ledge.
        "cavestory" to { sketch(0xFF4A5A86, 0xFF6E80B4, 0xFF1A2038, screen = 0xFF2E8FC9, light = 0xFFFFD98A) {
            box(Dark, 0f, 0f, 100f, 80f, 4f); path(Body, "M 0,4 Q 0,0 4,0 L 96,0 Q 100,0 100,4 L 100,30 L 90,22 L 84,34 L 74,16 L 62,22 L 52,12 L 40,24 L 30,14 L 20,30 L 10,22 L 0,36 Z"); path(Body, "M 0,80 L 0,48 L 12,54 L 24,54 L 24,60 L 74,60 L 78,54 L 90,54 L 100,46 L 100,76 Q 100,80 96,80 Z"); path(Second, "M 0,48 L 12,54 L 24,54 L 24,60 L 74,60 L 78,54 L 90,54 L 100,46", 2.4f, Color(0xFF6CBF6A))
            box(Second, 42f, 36f, 58f, 60f, 1.6f, Color(0xFFB9895A)); box(Dark, 45f, 40f, 55f, 48f, 0.6f, Color(0xFF6E4A2C)); dot(Light, 54.6f, 52f, 1.4f); dot(Light, 50f, 31f, 3f); path(Screen, "M 26,80 L 26,70 Q 50,64 72,70 L 72,80 Z"); line(Light, 34f, 73f, 44f, 73f, 1.4f, Color(0xFFBFE8FF)); line(Light, 54f, 76f, 62f, 76f, 1.4f, Color(0xFFBFE8FF)); for ((x, y) in listOf(16f to 44f, 84f to 42f, 30f to 32f, 70f to 34f)) dot(Light, x, y, 1.2f, Color(0xFF9FE8FF))
        } },
        // An open red car on a road by the sea, seen from behind.
        "cannonball" to { sketch(0xFFE0342B, 0xFFB3231F, 0xFF1B1B20, screen = 0xFF58C0EE, light = 0xFFFFD98A) {
            box(Screen, 0f, 0f, 100f, 80f, 4f); box(Light, 0f, 34f, 100f, 42f, c = Color(0xFF2F8FD0)); path(Second, "M 0,42 L 100,42 L 100,76 Q 100,80 96,80 L 4,80 Q 0,80 0,76 Z", c = Color(0xFFE9CE92)); path(Dark, "M 44,42 L 56,42 L 100,74 L 100,80 L 0,80 L 0,74 Z", c = Color(0xFF6B6E77)); line(Light, 50f, 43f, 50f, 48f, 1.4f, Color(0xFFFFFFFF)); dot(Light, 24f, 14f, 5f, Color(0xFFFFF2C4))
            path(Second, "M 84,46 Q 82,28 86,15", 3f, Color(0xFF8A5A33)); for (d in listOf("M 86,15 Q 76,6 68,14 Q 78,11 86,15 Z", "M 86,15 Q 92,4 101,10 Q 92,10 86,15 Z", "M 86,15 Q 74,16 71,27 Q 77,18 86,15 Z", "M 86,15 Q 97,16 99,27 Q 94,18 86,15 Z", "M 86,15 Q 82,3 88,-1 Q 89,8 86,15 Z")) path(Second, d, c = Color(0xFF2E9E57))
            path(Dark, "M 30,46 L 35,37 L 65,37 L 70,46 Z", c = Color(0xFF3C4048)); path(Screen, "M 34,45 L 37.4,39 L 62.6,39 L 66,45 Z", c = Color(0xFF9ED9F2)); box(Dark, 38f, 41.6f, 47f, 48f, 2f, Color(0xFF6E4A2C)); box(Dark, 53f, 41.6f, 62f, 48f, 2f, Color(0xFF6E4A2C)); path(Body, "M 24,48 Q 26,45 30,45 L 70,45 Q 74,45 76,48 L 80,56 L 80,66 L 20,66 L 20,56 Z"); box(Dark, 22f, 62f, 32f, 73f, 1.6f); box(Dark, 68f, 62f, 78f, 73f, 1.6f); box(Dark, 27f, 53f, 73f, 60f, 1.4f)
            box(Light, 29f, 54.6f, 38f, 58.4f, 0.8f, Color(0xFFFF8A6A)); box(Light, 62f, 54.6f, 71f, 58.4f, 0.8f, Color(0xFFFF8A6A)); box(Light, 44f, 54.6f, 56f, 58.4f, 0.6f, Color(0xFFF4F4F6)); box(Second, 20f, 62f, 80f, 66f, 1f)
        } },
        // A cube of light in the undergrowth, its message still playing.
        "flashback" to { sketch(0xFF1F5B45, 0xFF2F7F5C, 0xFF0E241E, screen = 0xFF58E0E8, light = 0xFFD9FFFF) {
            box(Dark, 0f, 0f, 100f, 80f, 4f); for (d in listOf("M 0,80 Q 4,40 0,14 Q 18,34 14,80 Z", "M 100,80 Q 96,38 100,10 Q 82,34 86,80 Z", "M 12,0 Q 22,20 14,42 Q 8,20 4,0 Z", "M 88,0 Q 78,20 86,42 Q 92,20 96,0 Z", "M 30,0 Q 34,12 28,24 Q 24,12 24,0 Z")) path(Body, d); path(Second, "M 0,80 L 0,66 Q 24,58 50,66 Q 78,58 100,66 L 100,76 Q 100,80 96,80 Z")
            path(Screen, "M 50,58 L 22,6 L 78,6 Z", c = Color(0x3358E0E8)); path(Screen, "M 50,36 L 66,44 L 66,60 L 50,69 L 34,60 L 34,44 Z", c = Color(0xFF2AA9BE)); path(Light, "M 50,36 L 66,44 L 50,52 L 34,44 Z", c = Color(0xFFA6F6F8)); path(Screen, "M 50,52 L 66,44 L 66,60 L 50,69 Z"); dot(Light, 50f, 14f, 4.4f); path(Light, "M 41,29 Q 41,20 50,20 Q 59,20 59,29 Z"); line(Screen, 38f, 32.4f, 62f, 32.4f, 1.2f)
        } },
        // A treasure chest, open.
        "easyrpg" to { sketch(0xFF9A5B2C, 0xFFE3B65A, 0xFF3A2213, screen = 0xFFB93A34, light = 0xFFFFE9A0) {
            path(Body, "M 4,36 C 4,10 20,0 34,0 L 66,0 C 80,0 96,10 96,36 Z"); path(Dark, "M 12,36 C 12,16 24,8 36,8 L 64,8 C 76,8 88,16 88,36 Z"); path(Second, "M 24,3 L 32,0 L 32,36 L 24,36 Z"); path(Second, "M 76,3 L 68,0 L 68,36 L 76,36 Z")
            path(Light, "M 14,40 Q 20,28 30,32 Q 38,20 50,27 Q 62,20 70,32 Q 80,28 86,40 Z", c = Color(0xFFF2C230)); for ((x, y) in listOf(28f to 36f, 44f to 31f, 60f to 35f, 74f to 37f)) dot(Light, x, y, 3.6f); path(Screen, "M 50,20 L 56,27 L 50,34 L 44,27 Z")
            box(Body, 0f, 40f, 100f, 80f, 3f); box(Second, 0f, 40f, 100f, 46f, 1f); box(Second, 20f, 40f, 29f, 80f); box(Second, 71f, 40f, 80f, 80f); box(Second, 0f, 74f, 100f, 80f, 1f); box(Second, 42f, 42f, 58f, 60f, 2f); dot(Dark, 50f, 49f, 2.8f); path(Dark, "M 48.6,50 L 51.4,50 L 52.6,56 L 47.4,56 Z"); line(Dark, 33f, 60f, 40f, 60f, 1f); line(Dark, 60f, 66f, 67f, 66f, 1f)
        } },
        // A treasure map and the arrow you point at it with.
        "scummvm" to { sketch(0xFFE3C88F, 0xFFC7A463, 0xFF5B3F20, screen = 0xFF4FA6C9, light = 0xFFFFFFFF) {
            path(Body, "M 4,6 L 32,0 L 64,8 L 96,2 L 98,70 L 66,77 L 34,69 L 2,75 Z"); path(Second, "M 32,0 L 64,8 L 66,77 L 34,69 Z", c = Color(0xFFD4B473)); path(Screen, "M 6,40 Q 16,34 20,46 Q 24,58 34,56 L 34,69 L 3,74 Z"); path(Screen, "M 70,7 L 96,2 L 96.6,24 Q 82,28 78,18 Q 76,10 70,7 Z"); path(Light, "M 14,16 L 20,26 L 26,14 L 30,26 L 10,28 Z", c = Color(0xFF6E9A4E)); path(Light, "M 74,52 L 80,40 L 86,52 Z", c = Color(0xFF6E9A4E)); path(Light, "M 82,54 L 88,44 L 94,54 Z", c = Color(0xFF6E9A4E))
            for ((x, y) in listOf(28f to 36f, 35f to 40f, 42f to 38f, 48f to 32f)) line(Dark, x, y, x + 3f, y + 0.6f, 2f); line(Screen, 54f, 21f, 64f, 31f, 3.6f, red); line(Screen, 64f, 21f, 54f, 31f, 3.6f, red); path(Dark, "M 55,38 L 55,80 L 65,71 L 72,86 L 80,82 L 73,68 L 86,67 Z"); path(Light, "M 58,45 L 58,73.4 L 66,66 L 73.6,82 L 76,80.8 L 68.6,65 L 79,64.4 Z")
        } },
        // A browser window with a cartoon playing in it.
        "flash" to { sketch(0xFFE9EBF0, 0xFFC4C9D4, 0xFF2C303B, screen = 0xFF7ED0F2, light = 0xFFFFFFFF) {
            box(Body, 0f, 0f, 100f, 78f, 4f); box(Second, 0f, 0f, 100f, 13f, 4f); dot(Light, 7f, 6.6f, 2.4f, lamp); dot(Light, 14f, 6.6f, 2.4f, Color(0xFFF2C230)); dot(Light, 21f, 6.6f, 2.4f, green); box(Light, 30f, 3.4f, 92f, 9.8f, 3f); box(Screen, 5f, 17f, 95f, 64f, 1f); path(Second, "M 5,52 Q 28,40 52,52 Q 74,42 95,50 L 95,64 L 5,64 Z", c = Color(0xFF6CC76A)); dot(Light, 80f, 27f, 5f, Color(0xFFFFE08A))
            dot(Second, 36f, 42f, 11f, Color(0xFFFF8A3C)); dot(Light, 32.6f, 39.6f, 3f); dot(Light, 41f, 39.6f, 3f); dot(Dark, 33.4f, 40f, 1.4f); dot(Dark, 41.6f, 40f, 1.4f); path(Dark, "M 31,46 Q 36.6,51 42,46", 1.6f); path(Dark, "M 58,29 L 74,39 L 58,49 Z"); path(Light, "M 60.4,33 L 70,39 L 60.4,45 Z"); box(Second, 5f, 68f, 95f, 73f, 2f); box(Dark, 5f, 68f, 42f, 73f, 2f, Color(0xFFE8463C)); dot(Light, 42f, 70.5f, 3.4f)
        } },
        // An open crate with a pad on its way out of it.
        "ports" to { sketch(0xFFC58A4E, 0xFFA66E38, 0xFF4A2F19, screen = 0xFF4F6FD8, light = 0xFFF3E3C8) {
            path(Screen, "M 32,8 C 38,8 40,11 44,11 L 58,11 C 62,11 64,8 70,8 C 80,8 86,18 87,32 L 88,48 L 14,48 L 15,32 C 16,18 22,8 32,8 Z", c = Color(0xFF3B4A7A)); dpad(31f, 25f, 6.6f, Light); diamond(71f, 25f, 5.4f, 2.7f, Light, listOf(Color(0xFFF2C230), red, green, Color(0xFF6FD0FF))); dot(Dark, 43f, 34f, 4.6f); dot(Dark, 59f, 34f, 4.6f)
            path(Second, "M 8,42 L -4,30 L 12,24 L 22,42 Z"); path(Second, "M 94,42 L 106,30 L 90,24 L 80,42 Z"); box(Body, 6f, 42f, 96f, 92f, 1.6f); box(Second, 6f, 42f, 96f, 48f, 1f); box(Light, 44f, 42f, 58f, 60f, c = Color(0xFFE3C88F)); path(Dark, "M 22,84 L 22,72 L 17,72 L 25,63 L 33,72 L 28,72 L 28,84 Z"); line(Dark, 64f, 78f, 84f, 78f, 2f); line(Dark, 64f, 84f, 76f, 84f, 2f)
        } },
        // The moon on a screen, waves of it reaching the handheld in front.
        "moonlight" to { sketch(0xFF2C3040, 0xFF454B62, 0xFF10131E, screen = 0xFF27366E, light = 0xFFFFF0C2) {
            box(Body, 0f, 0f, 96f, 58f, 3f); box(Screen, 3f, 3f, 93f, 54f, 1f); path(Light, "M 36,12 C 26,16 22,28 28,37 C 34,46 47,47 54,40 C 42,42 33,28 36,12 Z"); for ((x, y) in listOf(14f to 14f, 64f to 12f, 82f to 22f, 12f to 42f, 72f to 32f)) dot(Light, x, y, 1.2f, Color(0xFFDCE3FF)); path(Second, "M 40,58 L 56,58 L 58,66 L 38,66 Z"); box(Second, 26f, 66f, 60f, 69.6f, 1.4f)
            for (r in listOf(8f, 14f, 20f)) path(Light, "M ${76 - r},${50 - r * 0.2f} Q 76,${50 - r * 1.3f} ${76 + r},${50 - r * 0.2f}", 2.2f, Color(0xFF8FB3FF)); box(Second, 50f, 52f, 104f, 80f, 11f, Color(0xFFE6E8F0)); box(Dark, 62f, 55f, 92f, 77f, 1.4f); box(Screen, 64f, 57f, 90f, 75f, 0.6f); path(Light, "M 75,60 C 71,62 70,67 73,70 C 76,73 81,72 83,69 C 78,70 74,66 75,60 Z"); dpad(56f, 66f, 3.4f); dot(Dark, 98f, 63f, 1.8f); dot(Dark, 98f, 69f, 1.8f)
        } },
        // The clapper board.
        "videos" to { sketch(0xFF2C2F39, 0xFFF2F3F6, 0xFF14161C, screen = 0xFF5B6CE0, light = 0xFFFFFFFF) {
            path(Dark, "M 2,22 L 94,-4 L 97,8 L 5,34 Z"); for (k in 0..3) { val x = 10f + k * 22f; path(Second, "M $x,${19.8f - k * 6.2f} L ${x + 11},${16.7f - k * 6.2f} L ${x + 18},${26.8f - k * 6.2f} L ${x + 7},${29.9f - k * 6.2f} Z") }; box(Body, 0f, 34f, 100f, 96f, 3f); box(Dark, 0f, 34f, 100f, 46f, 1f)
            for (k in 0..4) { val x = 3f + k * 20f; path(Second, "M ${x + 5},34 L ${x + 15},34 L ${x + 10},46 L $x,46 Z") }; dot(Dark, 7f, 30f, 3f); dot(Second, 7f, 30f, 1.4f); path(Screen, "M 8,52 L 92,52 L 92,90 L 8,90 Z"); path(Light, "M 42,60 L 62,71 L 42,82 Z")
        } },
        // A book lying open, a ribbon down its page.
        "books" to { sketch(0xFF8A4FC0, 0xFFF7F1E2, 0xFF4A3B5E, screen = 0xFFE8705A, light = 0xFFFFFFFF) {
            path(Body, "M 0,10 Q 24,2 50,10 Q 76,2 100,10 L 100,76 Q 76,68 50,76 Q 24,68 0,76 Z"); path(Second, "M 4,6 Q 28,-3 50,7 L 50,70 Q 28,61 4,69 Z"); path(Second, "M 96,6 Q 72,-3 50,7 L 50,70 Q 72,61 96,69 Z", c = Color(0xFFEDE5D0)); line(Dark, 50f, 8f, 50f, 70f, 1.2f, Color(0xFFB5A98E))
            for (k in 0..4) { path(Dark, "M 12,${16 + k * 9} Q 28,${11 + k * 9} 42,${17 + k * 9}", 1.8f, Color(0xFF9A8F7A)); if (k > 2) path(Dark, "M 58,${17 + k * 9} Q 72,${11 + k * 9} 88,${16 + k * 9}", 1.8f, Color(0xFF9A8F7A)) }; path(Light, "M 58,14 Q 72,8 88,13 L 88,35 Q 72,30 58,36 Z", c = Color(0xFF7EC4D8)); path(Dark, "M 58,36 L 68,22 L 75,29 L 81,20 L 88,35 Q 72,30 58,36 Z", c = Color(0xFF3F7F6A)); path(Screen, "M 74,64 L 82,65 L 82,86 L 78,81 L 74,86 Z")
        } },
    )
}
