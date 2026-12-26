package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** The rest of the machines most people have (ConsoleArt.kt has the first of them). */
internal object ConsoleArtHome {
    private val red = Color(0xFFE0342B)
    private val lamp = Color(0xFFFF5A46)
    private val green = Color(0xFF55D66B)
    private val blue = Color(0xFF3F7BFF)

    val machines: Map<String, () -> Sketch> = mapOf(
        // A slim white box standing in a grey cradle, the slot down its front lit blue.
        "wii" to { sketch(0xFFF1F2F5, 0xFFD9DCE2, 0xFF3A3D45, light = 0xFFFFFFFF) {
            poly(Second, 0f, 9f, 42f, 0f, 42f, 98f, 0f, 90f); slats(Body, 6f, 74f, 20f, 82f, 4, 1.4f, Color(0xFFB9BDC6))
            box(Body, 42f, 0f, 72f, 98f, 1f)
            box(Second, 45.5f, 4f, 68.5f, 94f, 1.5f, Color(0xFFE6E8ED))
            line(Light, 57f, 9f, 57f, 57f, 4.6f, Color(0xFF8FD8FF)); line(Dark, 57f, 9f, 57f, 57f, 1.8f)
            box(Body, 53f, 62f, 61f, 67f, 1.4f); dot(Light, 57f, 73f, 1.5f, green); box(Second, 51f, 77f, 63f, 90f, 1.2f, Color(0xFFCDD1D9)); dot(Body, 57f, 83.5f, 2.2f)
            poly(Dark, -4f, 88f, 42f, 97f, 78f, 95f, 82f, 107f, 42f, 111f, -7f, 100f, c = Color(0xFFA3A8B2)); line(Light, 42f, 104f, 80f, 101.6f, 1.2f)
        } },
        // The pad with a screen in its middle, before the low black console it belongs to.
        "wiiu" to { sketch(0xFF23252D, 0xFF343742, 0xFF0E0F13, screen = 0xFF3AA6DA, light = 0xFFC9CCD5) {
            path(Second, "M 17,2 Q 18,0 21,0 L 79,0 Q 82,0 83,2 L 88,18 L 12,18 Z"); line(Light, 58f, 9f, 78f, 9f, 1.4f); dot(Light, 22f, 9f, 1.4f, Color(0xFF6FD0FF))
            path(Body, "M 10,14 L 90,14 C 97,14 100,19 100,28 L 100,58 C 100,66 96,70 89,70 L 11,70 C 4,70 0,66 0,58 L 0,28 C 0,19 3,14 10,14 Z")
            box(Dark, 21f, 19f, 79f, 58f, 1.6f); box(Screen, 24.5f, 22f, 75.5f, 53.5f, 0.8f)
            for (x in listOf(10.5f, 89.5f)) { dot(Dark, x, 27f, 6.4f); dot(Second, x, 27f, 4.6f); dot(Light, x, 27f, 1.8f, Color(0xFF5A5E6C)) }
            dpad(10.5f, 45f, 6f, Light, Color(0xFF7C818F)); diamond(89.5f, 45f, 4.9f, 2.4f, Light)
            dot(Light, 50f, 63.6f, 2.4f, Color(0xFF7FD6FF)); dot(Second, 84f, 60f, 1.7f, Color(0xFF7C818F)); dot(Second, 84f, 65f, 1.7f, Color(0xFF7C818F))
        } },
        // The larger, darker one: black halves, colour only where they meet the screen and round the sticks.
        "switch2" to { sketch(0xFF2A2C32, 0xFF383B43, 0xFF111216, screen = 0xFF4A5FA8, light = 0xFFE9EAEE) {
            val l = Color(0xFF39B7E6); val r = Color(0xFFFF6A4D)
            corners(Second, 0f, 0f, 14f, 44f, 8f, 0f, 0f, 8f); corners(Second, 86f, 0f, 100f, 44f, 0f, 8f, 8f, 0f)
            box(Light, 13f, 0f, 15.4f, 44f, c = l); box(Light, 84.6f, 0f, 87f, 44f, c = r)
            box(Body, 15.4f, 0f, 84.6f, 44f, 0.8f); box(Dark, 17f, 1.8f, 83f, 42.2f, 1.6f); box(Screen, 19.4f, 3.8f, 80.6f, 40.2f, 0.6f)
            dot(Light, 7f, 12f, 4.9f, l); dot(Dark, 7f, 12f, 3.8f); dot(Body, 7f, 12f, 2.4f, Color(0xFF50535D)); diamond(7f, 25f, 3.2f, 1.5f, Dark)
            dot(Light, 93f, 26f, 4.9f, r); dot(Dark, 93f, 26f, 3.8f); dot(Body, 93f, 26f, 2.4f, Color(0xFF50535D)); diamond(93f, 13f, 3.2f, 1.5f, Dark)
            line(Dark, 8.6f, 4f, 11.6f, 4f, 1.1f); box(Dark, 8.6f, 33f, 11.4f, 35.8f, 0.7f); dot(Dark, 90f, 35f, 1.7f); box(Dark, 88.8f, 38.4f, 91.2f, 40.6f, 0.6f, Color(0xFF8A8E99))
        } },
        // The small coloured one: teal, its dark window round at the foot, a lamp beside the screen.
        "gbc" to { sketch(0xFF12A39A, 0xFF0C7F79, 0xFF23232B, screen = 0xFFB7D65A, light = 0xFFE8F3F1) {
            path(Second, "M 20,0 L 36,0 L 38,4 L 18,4 Z", c = Color(0xFF3B2140))
            path(Body, "M 6,3 L 50,3 Q 56,3 56,9 L 57,88 C 57,97 44,101 28,101 C 12,101 -1,97 -1,88 L 0,9 Q 0,3 6,3 Z")
            path(Dark, "M 6,8 L 50,8 Q 52,8 52,10 L 52,48 Q 40,55 28,55 Q 16,55 4,48 L 4,10 Q 4,8 6,8 Z")
            box(Screen, 12f, 12.5f, 44f, 41f, 0.6f); dot(Light, 8f, 22f, 1.4f, lamp)
            for ((k, c) in listOf(0xFFE8475A, 0xFFF2B53A, 0xFF7FCB4D, 0xFF4DA6E8, 0xFF9B6BE0).withIndex()) dot(Light, 21f + k * 3.6f, 47.5f, 1.2f, Color(c))
            dpad(14f, 67.5f, 7.6f); dot(Dark, 35.5f, 70.5f, 4.3f); dot(Dark, 46.5f, 65.5f, 4.3f)
            box(Dark, 17f, 83f, 25f, 86f, 1.5f); box(Dark, 30f, 83f, 38f, 86f, 1.5f)
            for (k in 0..2) for (j in 0..2) dot(Second, 41f + k * 3.7f, 86f + j * 3.3f - k * 0.7f, 1f)
        } },
        // Silver white, two screens of one size on a hinge, a plus and four buttons beside the lower one.
        "nds" to { sketch(0xFFE9EBEF, 0xFFC3C7CF, 0xFF33363F, screen = 0xFF6CB5E0, light = 0xFFFFFFFF) {
            box(Body, 0f, 0f, 100f, 53f, 5f); box(Second, 18f, 4f, 82f, 49f, 2f, Color(0xFFD5D8DE)); box(Dark, 21f, 5.5f, 79f, 47.5f, 1.2f); box(Screen, 23f, 7.5f, 77f, 45.5f, 0.4f)
            for (x in listOf(9f, 91f)) for (k in 0..1) for (j in 0..2) dot(Second, x - 2f + k * 4f, 23f + j * 4f, 1f, Color(0xFF9CA1AC))
            box(Second, 4f, 51f, 24f, 58.5f, 2.5f); box(Second, 76f, 51f, 96f, 58.5f, 2.5f); box(Body, 24f, 51.5f, 76f, 58f, 2.5f); dot(Dark, 50f, 54.7f, 1f)
            box(Body, 0f, 56f, 100f, 110f, 5f); box(Dark, 21f, 60f, 79f, 102f, 1.2f); box(Screen, 23f, 62f, 77f, 100f, 0.4f, Color(0xFFB8DDA6))
            dpad(11f, 77f, 7f, Second, Color(0xFFA9AEB9)); diamond(89f, 77f, 5.4f, 2.7f, Second, List(4) { Color(0xFFA9AEB9) })
            box(Second, 84f, 92f, 90f, 94.6f, 1.2f, Color(0xFFA9AEB9)); box(Second, 84f, 97f, 90f, 99.6f, 1.2f, Color(0xFFA9AEB9)); dot(Light, 7f, 97f, 1.3f, green)
        } },
        // The red visor on its two legs, eyes to a black hood.
        "virtualboy" to { sketch(0xFFC92B33, 0xFF9C1D26, 0xFF17171C, screen = 0xFFFF3B3B, light = 0xFFE8E8EC) {
            path(Second, "M 46,58 L 54,58 L 57,72 L 43,72 Z", c = Color(0xFF2B2C34))
            line(Second, 45f, 72f, 14f, 100f, 5f, Color(0xFF2B2C34)); line(Second, 55f, 72f, 86f, 100f, 5f, Color(0xFF2B2C34)); line(Second, 32f, 88f, 68f, 88f, 3.4f, Color(0xFF3C3E49))
            path(Body, "M 10,10 Q 12,2 22,1 L 78,1 Q 88,2 90,10 L 98,40 Q 100,52 92,56 L 70,62 L 30,62 L 8,56 Q 0,52 2,40 Z")
            path(Second, "M 20,5 L 80,5 L 82,13 L 18,13 Z")
            path(Dark, "M 14,20 Q 50,12 86,20 L 92,44 C 90,54 70,55 61,49 Q 50,41 39,49 C 30,55 10,54 8,44 Z")
            path(Dark, "M 20,26 L 43,24 L 44,41 L 22,45 Z", c = Color(0xFF000000)); path(Dark, "M 80,26 L 57,24 L 56,41 L 78,45 Z", c = Color(0xFF000000))
            box(Screen, 24f, 30f, 40f, 38f, 1f); box(Screen, 60f, 30f, 76f, 38f, 1f)
            line(Light, 44f, 8.6f, 56f, 8.6f, 2f)
        } },
        // Gloss black under one long curve, a bright line along its brow and the slot below.
        "ps3" to { sketch(0xFF202127, 0xFF2E3039, 0xFF0A0A0D, light = 0xFFCBD0DA) {
            path(Body, "M 0,34 L 0,28 C 4,10 28,1 58,1 C 84,1 97,7 100,20 L 100,34 Z")
            path(Second, "M 8,24 C 18,11 38,6 60,6 C 80,6 91,10 95,18 Q 60,13 8,24 Z", c = Color(0xFF454955))
            path(Light, "M 0,33 C 20,22 70,17 100,25 L 100,28.4 C 70,21 22,25 0,37 Z")
            box(Second, 0f, 36f, 100f, 57f, 1.5f); path(Body, "M 0,36 C 24,25.5 70,21.6 100,28.8 L 100,40 L 0,40 Z")
            line(Dark, 40f, 34f, 90f, 32f, 2.2f); dot(Light, 9f, 35.8f, 1.5f, lamp); dot(Light, 15f, 34.8f, 1.5f, blue)
            for (k in 0..3) box(Dark, 9f + k * 9f, 44.5f, 15f + k * 9f, 48f, 0.6f); box(Dark, 56f, 43.5f, 92f, 52f, 1.2f)
            box(Dark, 8f, 57f, 22f, 60f); box(Dark, 78f, 57f, 92f, 60f)
        } },
        // Two slanted slabs, one half of the lid matt and one glossy, a thread of light between them.
        "ps4" to { sketch(0xFF2C2E35, 0xFF3C3F49, 0xFF0B0B0E, light = 0xFF6FB6FF) {
            poly(Second, 17f, 0f, 100f, 0f, 92f, 27f, 0f, 27f); poly(Dark, 17f, 0f, 47f, 0f, 34f, 27f, 0f, 27f, c = Color(0xFF16171B)); line(Light, 47f, 0.6f, 34f, 27f, 1.5f)
            poly(Body, 0f, 27f, 92f, 27f, 89f, 38f, 4f, 38f); poly(Dark, 5f, 38f, 88f, 38f, 87.4f, 41f, 6f, 41f); poly(Body, 6f, 41f, 88f, 41f, 84.5f, 53f, 11f, 53f)
            poly(Second, 92f, 27f, 100f, 0f, 97f, 14f, 84.5f, 53f, c = Color(0xFF1C1D22))
            line(Dark, 12f, 32.5f, 40f, 32.5f, 1.8f); line(Light, 34.2f, 28.5f, 34.2f, 37f, 1.6f)
            box(Dark, 56f, 37f, 62f, 42f, 0.8f); box(Dark, 66f, 37f, 72f, 42f, 0.8f)
        } },
        // One wide oval, a stick on each side and glass right across.
        "psvita" to { sketch(0xFF1D1E25, 0xFFB6BBC6, 0xFF08080B, screen = 0xFF6A55D8, light = 0xFFD5D8E0) {
            box(Second, 0f, 1f, 100f, 46f, 22.5f); path(Second, "M 12,3 L 28,-1 L 30,3 Z", c = Color(0xFF8D93A0)); path(Second, "M 88,3 L 72,-1 L 70,3 Z", c = Color(0xFF8D93A0))
            box(Body, 1.6f, 2.4f, 98.4f, 44.6f, 21f); box(Dark, 20f, 4f, 80f, 43f, 1.6f); box(Screen, 22f, 6f, 78f, 38.6f, 0.4f)
            for ((k, c) in listOf(0xFFF27BA5, 0xFF6FD1F0, 0xFFF2C14E, 0xFF7FD68A).withIndex()) dot(Light, 33f + k * 11.3f, 22f, 4.2f, Color(c))
            dpad(10f, 15.5f, 5.6f, Light, Color(0xFF9197A4)); dot(Second, 12.6f, 30f, 4.6f, Color(0xFF4B4F5C)); dot(Dark, 12.6f, 30f, 3f)
            diamond(90f, 15.5f, 4.4f, 2.1f, Light, List(4) { Color(0xFF9197A4) }); dot(Second, 87.4f, 30f, 4.6f, Color(0xFF4B4F5C)); dot(Dark, 87.4f, 30f, 3f)
        } },
        // Black, the great ring round its slot, a slider for the headphones to one side.
        "genesis" to { sketch(0xFF26272D, 0xFF3A3C45, 0xFF0D0D11, light = 0xFFD5D7DE) {
            path(Body, "M 10,2 L 90,2 Q 93,2 94,5 L 100,44 L 0,44 L 6,5 Q 7,2 10,2 Z")
            oval(Second, 57f, 23f, 32f, 19.5f); oval(Dark, 57f, 23f, 29f, 17f); oval(Body, 57f, 22.4f, 27.4f, 15.8f)
            box(Second, 39f, 12f, 75f, 22f, 2f); box(Dark, 41.5f, 14f, 72.5f, 20f, 1f)
            path(Light, "M 41,30.5 Q 57,36 73,30.5", 1.6f, red)
            box(Dark, 12f, 11f, 17.4f, 33f, 1.6f); box(Light, 11f, 17f, 18.4f, 22f, 0.8f); dot(Light, 21.5f, 36f, 1.3f, lamp)
            box(Second, 9f, 36f, 18f, 40.4f, 1.2f, Color(0xFF6D7180)); box(Second, 89f, 28f, 95.4f, 38f, 1.4f, Color(0xFF6D7180))
            corners(Body, 0f, 44f, 100f, 60f, 0f, 0f, 4f, 4f); box(Dark, 0f, 44f, 100f, 45.6f)
            for (x in listOf(12f, 34f)) { box(Dark, x, 48.5f, x + 17f, 56.5f, 2.4f); box(Second, x + 2f, 50f, x + 15f, 55f, 1.6f) }
            dot(Dark, 6f, 52.5f, 2f); slats(Second, 60f, 50f, 93f, 56f, 3, 1.2f)
        } },
        // Low and sharp, a red grid over the black, the slot on its deck.
        "mastersystem" to { sketch(0xFF1F2025, 0xFF30323A, 0xFF08080A, light = 0xFFE7E8EC) {
            poly(Body, 14f, 0f, 86f, 0f, 100f, 36f, 0f, 36f)
            poly(Second, 27f, 3f, 73f, 3f, 78f, 23f, 22f, 23f); box(Dark, 32f, 8f, 68f, 14f, 0.8f); box(Second, 32f, 16.5f, 68f, 18.2f, c = Color(0xFF565A66))
            for (k in 0..3) line(Light, 9f - k * 2.1f, 14f + k * 5.6f, 19.5f - k * 1.2f, 14f + k * 5.6f, 1.2f, red)
            for (k in 0..3) line(Light, 80.5f + k * 1.2f, 14f + k * 5.6f, 91f + k * 2.1f, 14f + k * 5.6f, 1.2f, red)
            poly(Light, 5.4f, 26f, 94.6f, 26f, 97f, 31.4f, 3f, 31.4f, c = red); box(Light, 38f, 27.4f, 62f, 30f, 0.4f)
            poly(Body, 0f, 36f, 100f, 36f, 95f, 52f, 5f, 52f); line(Dark, 2f, 38.6f, 98f, 38.6f, 1.2f)
            for (x in listOf(13f, 33f)) box(Dark, x, 42f, x + 15f, 49f, 2f); box(Light, 60f, 43f, 70f, 47.6f, 1f, Color(0xFFB9BDC8)); box(Light, 74f, 43f, 84f, 47.6f, 1f, Color(0xFFB9BDC8)); dot(Light, 90f, 45.3f, 1.3f, lamp)
        } },
        // The wide black handheld, a lit colour screen in a big frame, one blue button.
        "gamegear" to { sketch(0xFF2A2B31, 0xFF3B3D46, 0xFF0B0B0E, screen = 0xFF4FB8C8, light = 0xFFC7CAD3) {
            path(Body, "M 14,1 L 86,1 C 95,1 100,8 100,20 L 100,38 C 100,50 95,56 86,56 Q 72,53 50,53 Q 28,53 14,56 C 5,56 0,50 0,38 L 0,20 C 0,8 5,1 14,1 Z")
            path(Second, "M 25,4 L 75,4 Q 79,4 79,8 L 77,46 Q 77,49 73,49 L 27,49 Q 23,49 23,46 L 21,8 Q 21,4 25,4 Z"); box(Dark, 26f, 8f, 74f, 43f, 2f); box(Screen, 30f, 11f, 70f, 40.4f, 0.6f)
            for ((k, c) in listOf(0xFFE0342B, 0xFF3FAE62, 0xFF3F7BFF).withIndex()) box(Light, 45f + k * 3.6f, 44.8f, 47.6f + k * 3.6f, 47f, 0.3f, Color(c))
            dot(Dark, 11f, 25f, 9f); dpad(11f, 25f, 7f, Light, Color(0xFF9DA1AD)); dot(Light, 85f, 31f, 4f, Color(0xFF9DA1AD)); dot(Light, 93f, 24f, 4f, Color(0xFF9DA1AD))
            box(Light, 84f, 11.6f, 93f, 15f, 1.6f, blue); dot(Light, 8f, 10.6f, 1.3f, lamp); slats(Dark, 5f, 42f, 15f, 49f, 4, 1.2f)
        } },
        // Black and wide, a domed lid set back, two oval buttons in front, a slot behind for more.
        "saturn" to { sketch(0xFF34363E, 0xFF464955, 0xFF101116, light = 0xFFCDD0D9) {
            path(Body, "M 12,0 L 88,0 Q 91,0 92,3 L 100,40 L 0,40 L 8,3 Q 9,0 12,0 Z")
            box(Dark, 34f, 1.6f, 66f, 4.6f, 0.8f)
            path(Second, "M 24,8 L 76,8 Q 80,8 81,11 L 86,31 Q 50,41 14,31 L 19,11 Q 20,8 24,8 Z"); oval(Body, 50f, 21f, 25f, 11f, Color(0xFF3B3E48)); oval(Second, 50f, 20.4f, 7f, 3f, Color(0xFF6A6F7E))
            oval(Light, 9.5f, 35.6f, 4.6f, 2.2f, Color(0xFF8FB3E8)); oval(Light, 90.5f, 35.6f, 4.6f, 2.2f, Color(0xFF9CA2B0))
            path(Body, "M 0,40 L 100,40 L 100,54 Q 100,60 94,60 L 6,60 Q 0,60 0,54 Z"); box(Second, 0f, 40f, 100f, 42.4f)
            for (x in listOf(20f, 54f)) { box(Dark, x, 46f, x + 26f, 56f, 2.4f); ribs(Light, x + 5f, 51f, x + 21f, 51.8f, 7, 1f) }
            dot(Light, 9f, 50f, 1.6f, green); dot(Light, 14f, 50f, 1.6f, Color(0xFFFFB04A))
        } },
        // The disc drive for the black console: the console sits on its left, the lid stays free on the right.
        "segacd" to { sketch(0xFF25262C, 0xFF3A3C45, 0xFF0C0C10, light = 0xFFD0D3DB) {
            poly(Body, 6f, 8f, 97f, 8f, 100f, 40f, 0f, 40f)
            oval(Second, 78f, 21.5f, 19f, 12.6f); oval(Body, 78f, 20.8f, 17f, 11f, Color(0xFF30323A)); oval(Second, 78f, 20.6f, 5f, 2.6f, Color(0xFF7C8190))
            path(Second, "M 10,0 L 51,0 Q 54,0 54.4,2 L 57,28 L 3,28 L 7,2 Q 7.6,0 10,0 Z"); path(Dark, "M 3,28 L 57,28 L 57,34 L 3,34 Z", c = Color(0xFF17181C)); oval(Dark, 30f, 13.5f, 18f, 9.4f); oval(Second, 30f, 13f, 16f, 8f); box(Dark, 20f, 9f, 40f, 13.6f, 0.8f)
            path(Light, "M 20,18 Q 30,21.6 40,18", 1.2f, red)
            corners(Body, 0f, 40f, 100f, 58f, 0f, 0f, 3f, 3f); box(Dark, 0f, 40f, 100f, 41.6f); box(Dark, 8f, 45f, 38f, 53f, 1.6f); slats(Second, 11f, 47f, 35f, 51f, 2, 1.2f)
            box(Second, 60f, 45f, 92f, 53f, 1.4f); dot(Light, 66f, 49f, 1.6f, lamp); dot(Light, 72f, 49f, 1.6f, green)
        } },
        // The add-on that sits on the console like a mushroom, its own slot on top.
        "sega32x" to { sketch(0xFF2C2D34, 0xFF41434D, 0xFF0C0C10, light = 0xFFD0D3DB) {
            path(Second, "M 10,40 L 90,40 L 100,72 L 0,72 Z", c = Color(0xFF1F2025)); corners(Second, 0f, 72f, 100f, 88f, 0f, 0f, 4f, 4f, Color(0xFF26272D)); box(Dark, 0f, 72f, 100f, 73.6f)
            for (x in listOf(10f, 31f)) { box(Dark, x, 77f, x + 16f, 84.6f, 2.2f) }; box(Dark, 9f, 47f, 14f, 63f, 1.4f); box(Light, 8f, 52f, 15f, 56f, 0.8f); dot(Light, 90f, 66f, 1.4f, lamp)
            path(Dark, "M 32,40 L 74,40 L 77,54 L 29,54 Z")
            path(Body, "M 20,30 C 19,14 32,4 53,4 C 74,4 87,14 86,30 C 86,41 74,47 53,47 C 32,47 20,41 20,30 Z")
            path(Second, "M 28,24 C 29,14 39,9 53,9 C 67,9 77,14 78,24 C 78,32 68,36 53,36 C 38,36 28,32 28,24 Z"); box(Dark, 35f, 15f, 71f, 22f, 1.4f); path(Light, "M 38,29 Q 53,33 68,29", 1.6f, Color(0xFFF2C230))
        } },
        // Heavy and black, its lid pressed into a great cross with a green eye.
        "xbox" to { sketch(0xFF2A2C2B, 0xFF3D403E, 0xFF0C0D0C, light = 0xFF8EE04E) {
            poly(Body, 8f, 0f, 92f, 0f, 100f, 40f, 0f, 40f)
            path(Second, "M 8,0 L 30,0 Q 50,16 70,0 L 92,0 L 94,8 Q 70,18 70,21 Q 74,30 98,32 L 100,40 L 74,40 Q 50,26 26,40 L 0,40 L 2,32 Q 26,30 30,21 Q 30,18 6,8 Z")
            oval(Dark, 50f, 20f, 13f, 9f); oval(Light, 50f, 19.6f, 11f, 7.4f, Color(0xFF6CC22E)); oval(Light, 47f, 17.4f, 4.4f, 2.2f, Color(0xFFC8F59A))
            box(Body, 0f, 40f, 100f, 66f, 2f); box(Dark, 0f, 40f, 100f, 42f); box(Second, 5f, 45.6f, 59f, 53f, 1f); line(Dark, 8f, 51f, 56f, 51f, 0.9f)
            for (k in 0..3) { val x = 11f + k * 13.6f; box(Dark, x - 4.6f, 56f, x + 4.6f, 62.6f, 1.6f); line(Light, x - 2f, 59.4f, x + 2f, 59.4f, 1f, Color(0xFF6D726F)) }
            dot(Second, 80f, 53f, 9f); dot(Light, 80f, 53f, 6.6f, Color(0xFF6CC22E)); dot(Dark, 80f, 53f, 4.4f); dot(Light, 94f, 53f, 1.8f, Color(0xFF8A908C))
        } },
        // White, standing, drawn in at the waist, a grey tray across it and the ring of light below.
        "xbox360" to { sketch(0xFFECEDEA, 0xFFD5D7D2, 0xFF3A3C3B, light = 0xFF8EDB3E) {
            path(Second, "M 0,8 Q 14,48 0,88 L 40,98 Q 33,48 40,0 Z"); for (k in 0..5) for (j in 0..2) dot(Dark, 11f + j * 6.4f, 22f + k * 5f, 1.4f, Color(0xFF9DA19B))
            path(Body, "M 40,0 L 82,2 Q 72,48 82,96 L 40,98 Q 33,48 40,0 Z")
            path(Second, "M 57,1 L 65,1.4 Q 59,48 65,96.8 L 57,97.4 Q 51,48 57,1 Z", c = Color(0xFFB9BDB8))
            line(Dark, 48f, 9f, 46f, 40f, 1.4f, Color(0xFF9DA19B)); dot(Second, 68f, 72f, 7.4f, Color(0xFFC3C7C1)); ring(Light, 68f, 72f, 5.6f, 5.6f, 2.2f); dot(Body, 68f, 72f, 3.2f)
            path(Dark, "M 67,14 Q 64.6,30 64.8,40 L 68.4,40 Q 68.4,28 71,14 Z", c = Color(0xFF8D918C)); box(Dark, 44f, 78f, 50f, 88f, 1f, Color(0xFF9DA19B))
        } },
        // The cabinet: lit marquee, screen in its hood, sticks and buttons on the shelf, the coin door below.
        "arcade" to { sketch(0xFF2D3A86, 0xFFE8433F, 0xFF14141B, screen = 0xFF47C6E0, light = 0xFFFFD24D) {
            path(Body, "M 8,0 L 60,0 L 62,18 L 56,24 L 56,50 L 68,60 L 68,68 L 60,72 L 60,122 L 8,122 Z"); path(Second, "M 0,3 L 8,0 L 8,122 L 0,117 Z", c = Color(0xFF1F2A66))
            box(Light, 11f, 3f, 57.5f, 16f, 1f); box(Second, 15f, 6.6f, 53f, 12.4f, 0.8f); path(Dark, "M 12,20 L 55,20 L 53,50 L 12,50 Z"); path(Screen, "M 16,24 L 51,24 L 49.6,47 L 16,47 Z")
            box(Light, 22f, 29f, 27f, 32f, c = Color(0xFFFFE08A)); box(Light, 32f, 29f, 37f, 32f, c = Color(0xFFFFE08A)); box(Light, 42f, 29f, 47f, 32f, c = Color(0xFFFFE08A)); path(Light, "M 29,44 L 32,39 L 35,44 Z", c = Color(0xFFFFFFFF))
            path(Second, "M 11,53 L 55,53 L 66,62 L 11,62 Z"); path(Dark, "M 11,62 L 66,62 L 66,67 L 11,69 Z")
            line(Dark, 22f, 59f, 22f, 50.6f, 2f); dot(Light, 22f, 49.4f, 3.3f, Color(0xFFFFFFFF)); for ((x, y) in listOf(35f to 58.6f, 42f to 56.6f, 49f to 57.8f)) oval(Light, x, y, 2.7f, 1.7f)
            box(Dark, 20f, 80f, 48f, 110f, 1.4f); box(Second, 24f, 85f, 32f, 95f, 1f); box(Second, 36f, 85f, 44f, 95f, 1f); line(Light, 28f, 88f, 28f, 92f, 1.2f); line(Light, 40f, 88f, 40f, 92f, 1.2f); box(Second, 27f, 101f, 41f, 107f, 0.8f, Color(0xFF3A3A46))
        } },
        // The home machine of the arcade: wide and black, a cartridge like a book standing in it.
        "neogeo" to { sketch(0xFF202126, 0xFF33353D, 0xFF08080A, screen = 0xFF3D6FD1, light = 0xFFD9B45A) {
            path(Second, "M 25,0 L 75,0 L 77,25 L 23,25 Z", c = Color(0xFF4A4D58)); scene(30f, 3.4f, 70f, 21f)
            poly(Body, 9f, 22f, 91f, 22f, 100f, 56f, 0f, 56f); poly(Dark, 21f, 24.4f, 79f, 24.4f, 80.4f, 30f, 19.6f, 30f); poly(Second, 18f, 33f, 82f, 33f, 86f, 50f, 14f, 50f)
            line(Light, 22f, 38f, 78f, 38f, 2.4f); line(Light, 21f, 43f, 48f, 43f, 1.4f, Color(0xFF9A9EA9))
            corners(Body, 0f, 56f, 100f, 72f, 0f, 0f, 2.6f, 2.6f); box(Dark, 0f, 56f, 100f, 57.6f)
            for (x in listOf(24f, 56f)) { box(Dark, x, 60.6f, x + 20f, 68.6f, 1.6f); ribs(Light, x + 4f, 64f, x + 16f, 65f, 6, 1f, Color(0xFF9A9EA9)) }
            box(Light, 6f, 62f, 15f, 67f, 1f, Color(0xFF9A9EA9)); dot(Light, 90f, 64.4f, 1.8f, lamp)
        } },
        // Tiny and white, no wider than a hand, a card pushed into its front.
        "pcengine" to { sketch(0xFFF0EFEB, 0xFFD6D4CD, 0xFF4A4A50, light = 0xFFFFFFFF) {
            poly(Body, 10f, 0f, 90f, 0f, 98f, 44f, 2f, 44f); poly(Second, 24f, 5f, 76f, 5f, 79f, 27f, 21f, 27f, c = Color(0xFFE2E0DA))
            for (k in 0..2) line(Second, 25f - k, 10f + k * 5.6f, 75f + k, 10f + k * 5.6f, 1.4f, Color(0xFFBDBAB2))
            poly(Dark, 29f, 31f, 71f, 31f, 72.4f, 44f, 27.6f, 44f); poly(Light, 32f, 33.6f, 68f, 33.6f, 70f, 52f, 30f, 52f, c = Color(0xFFF7F7F9)); box(Screen, 34f, 38f, 66f, 47f, 0.6f, Color(0xFFE8743C))
            box(Body, 2f, 44f, 27.6f, 66f, 1.4f); box(Body, 72.4f, 44f, 98f, 66f, 1.4f); box(Body, 2f, 53f, 98f, 66f, 1.4f); box(Second, 2f, 62f, 98f, 66f, 1.4f)
            dot(Dark, 15f, 53.6f, 4.8f); dot(Second, 15f, 53.6f, 2f); box(Second, 80f, 50f, 92f, 56f, 1f, Color(0xFFE8743C))
        } },
        // Black ribs, a wooden front and six metal switches.
        "atari2600" to { sketch(0xFF2A2725, 0xFF9A5B2C, 0xFF121110, light = 0xFFD9DADE) {
            poly(Body, 10f, 0f, 90f, 0f, 97f, 22f, 3f, 22f); for (k in 0..4) line(Dark, 9.5f - k * 1.2f, 3.4f + k * 4f, 90.5f + k * 1.2f, 3.4f + k * 4f, 1.4f)
            poly(Second, 3f, 22f, 97f, 22f, 99f, 28f, 1f, 28f, c = Color(0xFF3A3633)); poly(Body, 1f, 28f, 99f, 28f, 100f, 42f, 0f, 42f, c = Color(0xFF1C1A19))
            box(Dark, 34f, 28.6f, 66f, 36.4f, 1f); box(Light, 36.5f, 30.6f, 63.5f, 34f, 0.6f, Color(0xFF5E5A57))
            for (x in listOf(8f, 16.6f, 25.2f, 74.8f, 83.4f, 92f)) { box(Dark, x - 2.6f, 30f, x + 2.6f, 40f, 1f); line(Light, x, 36.6f, x, 32f, 2.6f) }
            box(Second, 0f, 42f, 100f, 60f, 1.4f); for (k in 0..3) line(Second, 1.6f, 45.6f + k * 3.7f, 98.4f, 45.2f + k * 3.7f + (k % 2) * 0.9f, 0.9f, Color(0xFF6E3C1A)); box(Dark, 4f, 60f, 96f, 63f, 1f)
            box(Light, 40f, 48.4f, 60f, 53.6f, 0.6f, Color(0xFFE8B04A))
        } },
        // Held flat or on end: two groups of four keys, one over the other, and two buttons.
        "wonderswan" to { sketch(0xFFD9DCE4, 0xFFB4B9C6, 0xFF2D2F38, screen = 0xFFA9B89A, light = 0xFFF6F7FA) {
            path(Body, "M 6,2 L 88,2 C 96,2 100,8 100,18 L 100,42 C 100,53 94,58 84,58 L 6,58 Q 0,58 0,52 L 0,8 Q 0,2 6,2 Z")
            box(Second, 23f, 6f, 78f, 50f, 3f); box(Dark, 26f, 9f, 75f, 45.6f, 1.6f); box(Screen, 29.6f, 12f, 71.4f, 42.6f, 0.4f)
            diamond(11.5f, 18f, 6f, 2.7f, Dark); diamond(11.5f, 41f, 6f, 2.7f, Dark)
            dot(Dark, 84f, 40f, 3.6f); dot(Dark, 92f, 33f, 3.6f); box(Dark, 84f, 11f, 92f, 14f, 1.4f); for (k in 0..2) line(Second, 83f, 20f + k * 3f, 93f, 20f + k * 3f, 1.2f, Color(0xFF8F95A3)); dot(Light, 30f, 53.6f, 1.2f, lamp); box(Second, 44f, 52f, 57f, 55f, 1.2f, Color(0xFF8F95A3))
        } },
        // Short and wide with a clicking stick, blue metal round a colour screen.
        "ngpc" to { sketch(0xFF3E5FA8, 0xFF2C4785, 0xFF17181E, screen = 0xFF93CFC0, light = 0xFFD6DAE4) {
            path(Body, "M 10,2 L 90,2 C 97,2 100,7 100,15 L 100,45 C 100,54 95,59 88,59 L 12,59 C 5,59 0,54 0,45 L 0,15 C 0,7 3,2 10,2 Z")
            path(Dark, "M 28,2 L 74,2 L 77,30 L 74,59 L 28,59 L 25,30 Z", c = Color(0xFF22252F)); box(Second, 30f, 7f, 72f, 47f, 2f, Color(0xFFAEB4C2)); box(Dark, 32.6f, 9.4f, 69.4f, 44.6f, 1f); box(Screen, 35.4f, 12f, 66.6f, 42f, 0.4f)
            dot(Dark, 13f, 28f, 9.6f); dot(Second, 13f, 28f, 7.6f, Color(0xFF8E94A3)); dot(Dark, 13f, 28f, 4f, Color(0xFF3B3E49))
            dot(Light, 83f, 33f, 4.4f, Color(0xFFE8E9EE)); dot(Light, 92f, 26f, 4.4f, Color(0xFFE8E9EE)); box(Light, 82f, 12f, 92f, 15f, 1.4f, Color(0xFF8E94A3)); dot(Light, 9f, 12f, 1.4f, lamp); box(Light, 44f, 51f, 58f, 54f, 1.2f, Color(0xFF7E879C))
        } },
        // The beige loaf: brown keys, four pale ones at the side, a lamp in the corner.
        "c64" to { sketch(0xFFCFC3A9, 0xFFB5A78B, 0xFF4B3B32, light = 0xFFE9E0CC) {
            path(Body, "M 7,0 L 93,0 Q 95,0 95.6,2 L 100,46 L 0,46 L 4.4,2 Q 5,0 7,0 Z"); poly(Second, 6f, 3.4f, 94f, 3.4f, 94.8f, 10.4f, 5.2f, 10.4f); ribs(Body, 10f, 5f, 38f, 9f, 9, 1f, Color(0xFF8F8268)); box(Dark, 72f, 5f, 90f, 9f, 0.6f, Color(0xFF6B5C4A)); dot(Light, 87f, 7f, 1.1f, lamp)
            poly(Dark, 7f, 13f, 80f, 13f, 82f, 42f, 4f, 42f, c = Color(0xFF3A2D26)); keys(Dark, 5.4f, 14f, 80.6f, 35f, 4, 15, Color(0xFF6B564A), slant = 1.6f); box(Dark, 21f, 35.6f, 62f, 40.6f, 0.8f, Color(0xFF6B564A))
            poly(Dark, 84f, 13f, 92f, 13f, 94f, 42f, 85f, 42f, c = Color(0xFF3A2D26)); keys(Light, 85.4f, 14f, 92.6f, 41f, 4, 1, Color(0xFFA9977E))
            corners(Second, 0f, 46f, 100f, 55f, 0f, 0f, 4f, 4f, Color(0xFFA99B7E)); line(Light, 1f, 46.6f, 99f, 46.6f, 0.9f)
        } },
        // Black with a pad of blue arrows, a cartridge in the slot above the keys.
        "msx" to { sketch(0xFF2D2E34, 0xFF43454F, 0xFF111115, screen = 0xFFE86A5A, light = 0xFFE4E5EA) {
            box(Second, 62f, -9f, 86f, 6f, 1.4f, Color(0xFF50535F)); box(Screen, 65f, -6f, 83f, 1f, 0.6f)
            poly(Body, 5f, 0f, 95f, 0f, 100f, 50f, 0f, 50f); poly(Second, 7f, 3f, 93f, 3f, 93.8f, 11f, 6.2f, 11f); box(Dark, 59f, 3.6f, 89f, 7.4f, 0.8f); line(Light, 10f, 7f, 34f, 7f, 1.6f)
            keys(Light, 6f, 14f, 74f, 19f, 1, 5, Color(0xFF9CA0AC)); keys(Light, 5f, 20.6f, 75f, 41f, 4, 14, Color(0xFFDFE1E7), slant = 1f); box(Light, 19f, 41.6f, 58f, 46.4f, 0.8f, Color(0xFFDFE1E7))
            dot(Dark, 87f, 31f, 10f); for ((x, y) in listOf(87f to 25f, 87f to 37f, 81f to 31f, 93f to 31f)) box(Light, x - 2.6f, y - 2.6f, x + 2.6f, y + 2.6f, 0.8f, Color(0xFF4F8FE0))
            corners(Body, 0f, 50f, 100f, 57f, 0f, 0f, 2.6f, 2.6f, Color(0xFF1C1D22)); dot(Light, 8f, 53.4f, 1.2f, green)
        } },
        // The cream wedge: two greys of keys, ribs along its back, the drive in its side.
        "amiga" to { sketch(0xFFE3DECF, 0xFFC7C1B0, 0xFF4B4A48, light = 0xFFF5F2E9) {
            poly(Body, 4f, 0f, 96f, 0f, 100f, 54f, 0f, 54f); ribs(Second, 8f, 2.6f, 74f, 12f, 23, 1.2f, Color(0xFFA9A392)); box(Light, 80f, 4f, 92f, 6.4f, 0.6f, red); box(Light, 80f, 8.4f, 92f, 10.8f, 0.6f, green)
            keys(Second, 4.6f, 16f, 72f, 21.4f, 1, 12, Color(0xFFA8A6A2)); keys(Light, 4f, 22.6f, 72.6f, 45f, 4, 14, Color(0xFFF4F1E8), slant = 0.8f); box(Light, 17f, 45.4f, 56f, 50.4f, 0.8f, Color(0xFFF4F1E8))
            keys(Second, 75f, 22.6f, 81.4f, 39f, 3, 1, Color(0xFFA8A6A2)); keys(Light, 83.4f, 22.6f, 95.6f, 50.4f, 5, 3, Color(0xFFF4F1E8))
            corners(Second, 0f, 54f, 100f, 62f, 0f, 0f, 2.4f, 2.4f); line(Dark, 66f, 57.6f, 90f, 57.6f, 1.8f); box(Dark, 92f, 56f, 96f, 59.4f, 0.6f, Color(0xFF8B8676))
        } },
        // The beige desktop: tube on top with a prompt waiting, two drives below.
        "dos" to { sketch(0xFFD8D0BC, 0xFFBDB49D, 0xFF4A463C, screen = 0xFF12161A, light = 0xFFF1ECDE) {
            path(Body, "M 18,0 L 82,0 Q 86,0 86,4 L 84,52 Q 84,56 80,56 L 20,56 Q 16,56 16,52 L 14,4 Q 14,0 18,0 Z"); path(Dark, "M 23,6 L 77,6 L 75,46 L 25,46 Z", c = Color(0xFF6D6757)); path(Screen, "M 27,9 Q 50,6.6 73,9 L 71.6,43 Q 50,45 28.4,43 Z")
            line(Light, 32f, 16f, 36f, 19f, 1.8f, green); line(Light, 36f, 19f, 32f, 22f, 1.8f, green); box(Light, 40f, 20.4f, 47f, 23f, c = green); line(Light, 32f, 28f, 58f, 28f, 1.6f, Color(0xFF2E8C46)); line(Light, 32f, 33f, 50f, 33f, 1.6f, Color(0xFF2E8C46)); dot(Light, 77f, 51f, 1.4f, green)
            path(Second, "M 36,56 L 64,56 L 68,61 L 32,61 Z"); box(Body, 0f, 61f, 100f, 88f, 2f); box(Second, 54f, 64f, 95f, 73.6f, 0.8f); line(Dark, 58f, 69f, 91f, 69f, 2f); box(Second, 54f, 75.6f, 95f, 85f, 0.8f); line(Dark, 58f, 80.4f, 91f, 80.4f, 2f)
            slats(Second, 5f, 66f, 34f, 82f, 5, 1.4f, Color(0xFF9F967E)); dot(Light, 41f, 68f, 1.5f, green); box(Light, 38.4f, 74f, 46f, 83f, 1f, red)
        } },
        // The gaming PC: a thin wide screen, a tower beside it with light behind the glass.
        "windows" to { sketch(0xFF23252D, 0xFF363945, 0xFF0D0E12, screen = 0xFF2D7BD8, light = 0xFFE7EAF1) {
            box(Body, 0f, 6f, 72f, 50f, 2f); box(Screen, 2.4f, 8.4f, 69.6f, 46f, 0.8f)
            box(Light, 9f, 14f, 39f, 35f, 1.2f); box(Second, 9f, 14f, 39f, 18f, 1.2f, Color(0xFFB9C6DA)); box(Light, 30f, 22f, 60f, 41f, 1.2f, Color(0xFFF7F8FB)); box(Second, 30f, 22f, 60f, 26f, 1.2f, Color(0xFF9FB2CE)); slats(Second, 34f, 30f, 52f, 37f, 3, 1.3f, Color(0xFFB9C6DA)); box(Dark, 2.4f, 43f, 69.6f, 46f)
            path(Second, "M 31,50 L 41,50 L 43,62 L 29,62 Z"); box(Second, 21f, 62f, 51f, 65f, 1.4f)
            box(Body, 76f, 0f, 104f, 65f, 2f); box(Dark, 78.6f, 3f, 101.4f, 57f, 1.2f, Color(0xFF14161F)); for ((y, c) in listOf(13f to 0xFF38D1F2, 30f to 0xFF9B6BF2, 47f to 0xFFF25BB5)) { ring(Light, 90f, y, 6.6f, 6.6f, 1.9f, Color(c)); dot(Second, 90f, y, 2.2f) }; dot(Light, 90f, 61f, 1.4f, Color(0xFF38D1F2))
        } },
        // A phone in a clip-on pad.
        "android" to { sketch(0xFF24262C, 0xFF3DAE6A, 0xFF0C0D10, screen = 0xFF1E8E7A, light = 0xFFEFF2F1) {
            path(Second, "M 20,1 L 20,49 L 10,49 C 3,49 0,44 0,36 L 0,14 C 0,6 3,1 10,1 Z"); path(Second, "M 80,1 L 80,49 L 90,49 C 97,49 100,44 100,36 L 100,14 C 100,6 97,1 90,1 Z")
            box(Body, 15f, 3f, 85f, 47f, 5f); box(Dark, 17f, 5f, 83f, 45f, 3.6f); box(Screen, 18f, 6f, 82f, 44f, 3f); dot(Dark, 22f, 25f, 1.4f)
            for (k in 0..4) for (j in 0..2) box(Light, 28f + k * 10.4f, 10.4f + j * 10.6f, 35f + k * 10.4f, 17.4f + j * 10.6f, 2f, listOf(Color(0xFFFFD166), Color(0xFFEF6F6C), Color(0xFF8FD3FF), Color(0xFFF2F2F2), Color(0xFFB79CFF))[(k + j * 2) % 5])
            dot(Dark, 8f, 14f, 4.8f); dot(Light, 8f, 14f, 3f, Color(0xFFBFE8CF)); dpad(8f, 32f, 4.8f); diamond(92f, 14f, 3.9f, 1.8f, Dark); dot(Dark, 92f, 32f, 4.8f); dot(Light, 92f, 32f, 3f, Color(0xFFBFE8CF))
        } },
    )
}
