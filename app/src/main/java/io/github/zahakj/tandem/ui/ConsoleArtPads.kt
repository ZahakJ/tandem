package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.Stuff.Body
import io.github.zahakj.tandem.ui.Stuff.Dark
import io.github.zahakj.tandem.ui.Stuff.Light
import io.github.zahakj.tandem.ui.Stuff.Screen
import io.github.zahakj.tandem.ui.Stuff.Second

/** The rest of the machines most people have (ConsoleArt.kt has the first of them). */
/** The controllers people remember. A system without a famous one shows its machine instead. */
internal object ConsoleArtPads {
    private val red = Color(0xFFE0342B)
    private val lamp = Color(0xFFFF5A46)
    private val green = Color(0xFF3FAE62)
    private val blue = Color(0xFF3F7BFF)
    private val yellow = Color(0xFFF2C230)

    /** The pad of today: two grips, a stick high on the left and one low on the right, or both low ([level]). */
    private fun modern(body: Long, second: Long, dark: Long, level: Boolean, c1: Long, c2: Long, c3: Long, c4: Long, lit: Long) = sketch(body, second, dark, screen = lit, light = 0xFFE9EBF0) {
        path(Second, "M 16,8 Q 22,0 34,2 L 34,10 L 14,14 Z"); path(Second, "M 84,8 Q 78,0 66,2 L 66,10 L 86,14 Z")
        path(Body, "M 24,5 C 32,4 34,8 40,8 L 60,8 C 66,8 68,4 76,5 C 88,7 93,18 96,34 L 100,58 C 101,73 88,77 81,66 L 73,54 Q 70,51 65,51 L 35,51 Q 30,51 27,54 L 19,66 C 12,77 -1,73 0,58 L 4,34 C 7,18 12,7 24,5 Z")
        val lx = if (level) 35f else 22f; val ly = if (level) 41f else 23f; val px = if (level) 21f else 36f; val py = if (level) 24f else 41f
        dot(Dark, lx, ly, 8.4f); dot(Second, lx, ly, 6f); dot(Dark, lx, ly, 3.2f); dot(Dark, if (level) 65f else 64f, 41f, 8.4f); dot(Second, if (level) 65f else 64f, 41f, 6f); dot(Dark, if (level) 65f else 64f, 41f, 3.2f)
        dpad(px, py, 7f); diamond(79f, 24f, 7f, 3.3f, Light, listOf(Color(c1), Color(c2), Color(c3), Color(c4)))
    }

    /** One stick, one button: the box everybody had. */
    private fun stick(body: Long, second: Long, dark: Long, fire: Long) = sketch(body, second, dark, light = fire) {
        path(Dark, "M 45,48 L 47,10 Q 47,2 55,2 Q 63,2 63,10 L 65,48 Z"); ring(Dark, 55f, 50f, 16f, 6f, 3f); poly(Body, 12f, 40f, 88f, 40f, 98f, 74f, 2f, 74f); oval(Second, 55f, 54f, 20f, 9f); oval(Dark, 55f, 53f, 14f, 6f); path(Dark, "M 48,54 L 49,16 L 61,16 L 62,54 Q 55,58 48,54 Z"); path(Second, "M 47,8 Q 47,0 55,0 Q 63,0 63,8 L 62.6,20 L 47.4,20 Z"); oval(Light, 23f, 50f, 7f, 4.4f); box(Body, 2f, 74f, 98f, 86f, 1.4f)
    }

    /** A two-button mouse. */
    private fun mouse(body: Long, second: Long, dark: Long) = sketch(body, second, dark) {
        path(Dark, "M 34,2 Q 34,-14 48,-14 Q 60,-14 60,-24", 3f); path(Body, "M 8,0 L 60,0 Q 68,0 68,10 L 70,86 Q 70,102 52,102 L 16,102 Q -2,102 -2,86 L 0,10 Q 0,0 8,0 Z"); box(Second, 5f, 5f, 32f, 38f, 3f); box(Second, 36f, 5f, 63f, 38f, 3f); line(Second, 6f, 46f, 62f, 46f, 1.4f); line(Dark, 24f, 86f, 44f, 86f, 2f)
    }

    /** Keys to dial and a knob to steer with. */
    private fun dial(body: Long, second: Long, dark: Long, pad: Long, knob: Long, low: Boolean) = sketch(body, second, dark, light = pad) {
        box(Body, 0f, 0f, 46f, 104f, 5f); box(Second, 4f, 4f, 42f, 100f, 3f); val ky = if (low) 12f else 46f; val sy = if (low) 80f else 24f
        keys(Light, 7f, ky, 39f, ky + 46f, 4, 3); dot(Dark, 23f, sy, 15f); dot(Light, 23f, sy, 12.4f, Color(knob)); dot(Dark, 23f, sy, 7f); dot(Light, 23f, sy, 4.6f, Color(knob)); box(Dark, -3f, sy - 7f, 1f, sy + 7f, 1f); box(Dark, 45f, sy - 7f, 49f, sy + 7f, 1f)
    }

    /** Three buttons in a row and a round pad, six with the second row. */
    private fun kidney(body: Long, second: Long, dark: Long, six: Boolean, top: Long, low: Long) = sketch(body, second, dark, light = 0xFFD5D7DE) {
        path(Second, "M 14,8 Q 20,0 34,2 L 34,9 L 14,14 Z"); path(Second, "M 86,8 Q 80,0 66,2 L 66,9 L 86,14 Z")
        path(Body, "M 22,4 Q 50,9 78,4 C 92,4 100,16 100,32 C 100,50 92,62 83,60 C 74,58 72,46 60,46 L 40,46 C 28,46 26,58 17,60 C 8,62 0,50 0,32 C 0,16 8,4 22,4 Z"); dot(Dark, 22f, 27f, 14f); dot(Second, 22f, 27f, 11f); dpad(22f, 27f, 9f)
        path(Second, "M 60,31 Q 76,14 94,14 Q 98,24 96,34 Q 82,36 70,46 Q 62,42 60,31 Z"); for (k in 0..2) dot(Light, 69f + k * 9f, 37f - k * 5f, 4.4f, Color(low)); if (six) for (k in 0..2) dot(Light, 66f + k * 9f, 28f - k * 5f, 3f, Color(top)); box(Light, 45f, 20f, 55f, 23.6f, 1.6f)
    }

    val controllers: Map<String, () -> Sketch> = mapOf(
        // One white stick to point with, the smaller one on its lead.
        "wii" to { sketch(0xFFF3F4F7, 0xFFD5D9E0, 0xFF3A3D45, light = 0xFF8E95A3) {
            path(Dark, "M 17,100 Q 18,116 36,114 Q 56,112 58,96", 2f, Color(0xFFB9BEC8)); box(Body, 0f, 0f, 34f, 102f, 6f); dot(Light, 7f, 6f, 1.8f, lamp); dpad(17f, 17f, 8f, Second, Color(0xFFB9BEC8)); dot(Second, 17f, 36f, 7f, Color(0xFFC3C8D2)); dot(Body, 17f, 36f, 5f); for (k in 0..2) dot(Light, 8f + k * 9f, 51f, 2.4f); slats(Dark, 12f, 59f, 22f, 65f, 3, 1.2f, Color(0xFFB9BEC8)); dot(Second, 17f, 74f, 3.6f); dot(Second, 17f, 84f, 3.6f); for (k in 0..3) dot(Light, 8f + k * 6f, 94f, 1.4f, if (k == 0) blue else Color(0xFFC3C8D2))
            path(Body, "M 44,30 C 44,16 76,16 76,30 C 78,56 72,98 60,98 C 48,98 42,56 44,30 Z"); dot(Second, 60f, 32f, 12f); dot(Body, 60f, 32f, 8.6f); dot(Second, 60f, 32f, 4.6f, Color(0xFFB9BEC8))
        } },
        // The pad on its own, a screen in both hands.
        "wiiu" to { sketch(0xFF23252D, 0xFF3A3D48, 0xFF0E0F13, screen = 0xFF3AA6DA, light = 0xFFC9CCD5) {
            path(Second, "M 8,2 L 30,-1 L 30,6 L 4,10 Z"); path(Second, "M 92,2 L 70,-1 L 70,6 L 96,10 Z"); path(Body, "M 10,1 L 90,1 C 97,1 100,6 100,15 L 100,44 C 100,53 96,57 89,57 L 11,57 C 4,57 0,53 0,44 L 0,15 C 0,6 3,1 10,1 Z"); box(Dark, 21f, 6f, 79f, 46f, 1.6f); box(Screen, 24.5f, 9f, 75.5f, 41.5f, 0.8f); path(Light, "M 34,33 L 46,20 L 53,28 L 58,23 L 66,33 Z")
            for (x in listOf(10.5f, 89.5f)) { dot(Dark, x, 14f, 6.4f); dot(Second, x, 14f, 4.6f); dot(Dark, x, 14f, 2.4f) }; dpad(10.5f, 32f, 6f, Light, Color(0xFF7C818F)); diamond(89.5f, 32f, 4.9f, 2.4f, Light); dot(Light, 50f, 51f, 2.4f, Color(0xFF7FD6FF)); for (k in 0..4) dot(Dark, 7f + k * 2.4f, 48f, 0.8f)
        } },
        // Two dark halves, a ring of colour round each stick.
        "switch2" to { sketch(0xFF50535D, 0xFF2A2C32, 0xFF111216, light = 0xFFE9EAEE) {
            for (x in listOf(0f, 52f)) { val left = x == 0f; val c = if (left) Color(0xFF39B7E6) else Color(0xFFFF6A4D); box(Light, if (left) 34f else 49f, 4f, if (left) 39f else 54f, 96f, 1f, c); corners(Second, x, 0f, x + 36f, 100f, if (left) 17f else 2f, if (left) 2f else 17f, if (left) 2f else 17f, if (left) 17f else 2f); val m = x + 18f; val s = if (left) 28f else 58f; val f = if (left) 58f else 28f; dot(Light, m, s, 11.4f, c); dot(Dark, m, s, 9.4f); dot(Body, m, s, 6f); diamond(m, f, 8.4f, 3.9f, Body); if (left) { line(Body, m + 6f, 10f, m + 13f, 10f, 2.4f) } else { dpad(m - 9f, 10f, 3.6f, Body); box(Body, m - 11f, 86f, m - 5f, 92f, 1.4f) }; box(Body, m - 3f, 75f, m + 3f, 81f, 1.4f) }
        } },
        "virtualboy" to { sketch(0xFFB9BBC2, 0xFF8E919B, 0xFF26272E, light = 0xFFE0342B) {
            path(Body, "M 20,4 Q 34,0 40,10 L 60,10 Q 66,0 80,4 C 94,8 100,24 98,44 L 94,66 C 92,76 80,76 78,66 L 72,46 Q 50,40 28,46 L 22,66 C 20,76 8,76 6,66 L 2,44 C 0,24 6,8 20,4 Z"); dpad(21f, 24f, 9f); dpad(79f, 24f, 9f); box(Dark, 38f, 15f, 62f, 38f, 2f);
            dot(Dark, 31f, 38f, 3.4f, Color(0xFFC92B33)); dot(Dark, 69f, 38f, 3.4f, Color(0xFFC92B33)); box(Second, 43f, 20f, 57f, 33f, 1f); box(Dark, 47f, 24f, 53f, 26.6f, 0.6f, Color(0xFFC92B33))
        } },
        "ps3" to { modern(0xFF26272D, 0xFF3C3F49, 0xFF0D0D11, true, 0xFF8E939F, 0xFF8E939F, 0xFF8E939F, 0xFF8E939F, 0xFFE0342B) },
        // A pad to touch in the middle, a bar of light above.
        "ps4" to { sketch(0xFF2A2C33, 0xFF3F424D, 0xFF101115, screen = 0xFF4C8DFF, light = 0xFF8E939F) {
            line(Second, 16f, 5f, 28f, 3f, 6f); line(Second, 72f, 3f, 84f, 5f, 6f); path(Body, "M 22,4 C 28,3 31,5 34,5 L 66,5 C 69,5 72,3 78,4 C 90,6 94,18 97,36 L 100,60 C 101,74 89,77 83,66 L 74,52 L 26,52 L 17,66 C 11,77 -1,74 0,60 L 3,36 C 6,18 10,6 22,4 Z"); line(Screen, 38f, 5.4f, 62f, 5.4f, 3f); path(Second, "M 32,8 L 68,8 L 66,30 Q 66,32 64,32 L 36,32 Q 34,32 34,30 Z"); dot(Dark, 20f, 25f, 11f); dpad(20f, 25f, 7.6f, Light); dot(Dark, 80f, 25f, 11f); diamond(80f, 25f, 6.8f, 3.2f, Light)
            for (x in listOf(36f, 64f)) { dot(Dark, x, 43f, 8.6f); dot(Second, x, 43f, 6.4f); dot(Dark, x, 43f, 4f) }; dot(Light, 50f, 42f, 2.2f)
        } },
        "genesis" to { kidney(0xFF26272D, 0xFF3A3C45, 0xFF0D0D11, false, 0xFF6D7180, 0xFF6D7180) },
        "segacd" to { kidney(0xFF26272D, 0xFF3A3C45, 0xFF0D0D11, true, 0xFF9A9EAB, 0xFF6D7180) },
        "sega32x" to { kidney(0xFF26272D, 0xFF3A3C45, 0xFF0D0D11, true, 0xFFF2C230, 0xFF8E929D) },
        "saturn" to { kidney(0xFF34363E, 0xFF4B4E5A, 0xFF101116, true, 0xFF8FB3E8, 0xFFB9BDC8) },
        // A flat black slab, a square pad and two buttons.
        "mastersystem" to { sketch(0xFF26272C, 0xFF3C3E47, 0xFF0A0A0C, light = 0xFFD5D7DE) { path(Dark, "M 50,0 Q 50,-10 62,-10", 3f); box(Body, 0f, 0f, 100f, 48f, 4f); box(Dark, 9f, 9f, 41f, 41f, 4f); box(Second, 12f, 12f, 38f, 38f, 8f); dot(Dark, 25f, 25f, 3.6f); dot(Second, 64f, 28f, 8.4f); dot(Dark, 64f, 28f, 6.6f); dot(Second, 85f, 28f, 8.4f); dot(Dark, 85f, 28f, 6.6f); line(Light, 47f, 8f, 47f, 40f, 1.4f, red); line(Light, 56f, 12f, 92f, 12f, 1.8f) } },
        "sg1000" to { sketch(0xFF7F8084, 0xFF9A9BA0, 0xFF26272B, light = 0xFFE0342B) { box(Body, 0f, 0f, 44f, 104f, 4f); box(Second, 4f, 4f, 40f, 20f, 1.6f, Color(0xFF35B7D9)); dot(Dark, 22f, 50f, 15f); path(Dark, "M 17,50 L 18.6,30 Q 22,26 25.4,30 L 27,50 Z", c = Color(0xFF3A3B40)); dot(Second, 22f, 30f, 6f, Color(0xFF55565C)); for (x in listOf(-4f, 40f)) box(Dark, x, 26f, x + 8f, 42f, 2f, Color(0xFFD9442F)); slats(Second, 8f, 76f, 36f, 94f, 4, 2f) } },
        // Wide at the shoulders, a great round badge, six coloured buttons.
        "xbox" to { sketch(0xFF2A2C2B, 0xFF434644, 0xFF0D0E0D, screen = 0xFF6CC22E, light = 0xFFE9EBEA) {
            path(Body, "M 24,3 Q 50,-3 76,3 C 92,6 99,22 100,44 L 98,62 C 96,76 84,76 79,65 L 73,54 Q 50,60 27,54 L 21,65 C 16,76 4,76 2,62 L 0,44 C 1,22 8,6 24,3 Z"); dot(Dark, 50f, 22f, 12f); dot(Screen, 50f, 22f, 9.4f); oval(Light, 47.6f, 19f, 3.6f, 2f, Color(0xFFC8F59A)); dot(Dark, 20f, 24f, 9f); dot(Second, 20f, 24f, 6.6f); dot(Dark, 20f, 24f, 3.4f); dot(Dark, 64f, 44f, 9f); dot(Second, 64f, 44f, 6.6f); dot(Dark, 64f, 44f, 3.4f); dot(Second, 36f, 43f, 9f); dpad(36f, 43f, 7f)
            diamond(80f, 26f, 6.6f, 3.4f, Light, listOf(yellow, red, green, blue)); dot(Dark, 91f, 13f, 2.6f); dot(Light, 84f, 10f, 2.6f)
        } },
        "xbox360" to { modern(0xFFECEDEA, 0xFFCDD0CB, 0xFF4A4D4B, false, 0xFFF2C230, 0xFFE0342B, 0xFF3FAE62, 0xFF3F7BFF, 0xFF8EDB3E) },
        "windows" to { modern(0xFF23252D, 0xFF3B3F4D, 0xFF0D0E12, false, 0xFF38D1F2, 0xFFF25BB5, 0xFF9B6BF2, 0xFF55D66B, 0xFF38D1F2) },
        // The shelf itself: a ball-top stick and six buttons.
        "arcade" to { sketch(0xFF2D3A86, 0xFFE8433F, 0xFF14141B, screen = 0xFF47C6E0, light = 0xFFFFD24D) {
            poly(Body, 6f, 14f, 94f, 14f, 104f, 60f, -4f, 60f); poly(Second, 7f, 17f, 93f, 17f, 94f, 22f, 6f, 22f); oval(Dark, 25f, 42f, 11f, 6f); line(Light, 25f, 41f, 25f, 12f, 4f, Color(0xFFC9CCD5)); dot(Second, 25f, 7f, 10f); oval(Light, 22f, 4f, 3f, 2.2f, Color(0xFFFFB9AE)); for ((x, y) in listOf(48f to 35f, 62f to 31f, 77f to 31f, 48f to 50f, 63f to 46f, 79f to 46f)) { oval(Dark, x, y + 1.4f, 6.6f, 4.4f); oval(Light, x, y, 5.6f, 3.6f) }; corners(Body, -4f, 60f, 104f, 72f, 0f, 0f, 4f, 4f, Color(0xFF1F2A66))
        } },
        // The big black board with one stick and four coloured buttons in a curve.
        "neogeo" to { sketch(0xFF26272C, 0xFF3A3C44, 0xFF0B0B0D, light = 0xFFD9B45A) {
            path(Body, "M 8,14 L 92,14 Q 96,14 97,18 L 104,60 L -4,60 L 3,18 Q 4,14 8,14 Z"); path(Second, "M 10,18 L 90,18 L 95,54 L 5,54 Z"); oval(Dark, 25f, 42f, 11f, 6f); line(Dark, 25f, 41f, 25f, 14f, 4f, Color(0xFF8E929D)); dot(Dark, 25f, 8f, 10f, Color(0xFF15161A)); oval(Second, 22f, 5f, 3f, 2.2f, Color(0xFF6D717C)); for ((k, c) in listOf(0xFFE0342B, 0xFFF2C230, 0xFF3FAE62, 0xFF3F7BFF).withIndex()) { val x = 49f + k * 12.6f; val y = 45f - k * 4.4f + k * k * 0.5f; oval(Dark, x, y + 1.4f, 6f, 4.2f); oval(Light, x, y, 5f, 3.4f, Color(c)) }; line(Light, 46f, 23f, 84f, 23f, 1.8f); corners(Body, -4f, 60f, 104f, 72f, 0f, 0f, 4f, 4f, Color(0xFF17181C))
        } },
        "neogeocd" to { sketch(0xFF27282D, 0xFF3E404A, 0xFF0B0B0E, light = 0xFFD5D7DE) { path(Body, "M 24,2 L 76,2 C 92,2 100,14 100,27 C 100,41 90,50 78,49 Q 64,46 50,46 Q 36,46 22,49 C 10,50 0,41 0,27 C 0,14 8,2 24,2 Z"); dot(Dark, 23f, 25f, 14f); dot(Second, 23f, 25f, 11f); dot(Dark, 23f, 25f, 6f); for ((k, c) in listOf(0xFFE0342B, 0xFFF2C230, 0xFF3FAE62, 0xFF3F7BFF).withIndex()) dot(Light, 64f + k * 8.8f, listOf(35f, 28f, 23f, 22f)[k], 4f, Color(c)); box(Second, 42f, 14f, 48f, 17f, 1f); box(Second, 51f, 14f, 57f, 17f, 1f) } },
        // Small and white, a rapid-fire switch over each button.
        "pcengine" to { sketch(0xFFF0EFEB, 0xFFD6D4CD, 0xFF3A3A40, light = 0xFFE8743C) { box(Body, 0f, 0f, 100f, 48f, 3f); box(Second, 4f, 4f, 96f, 44f, 2f); dot(Body, 21f, 25f, 15f); dpad(21f, 25f, 11f); box(Dark, 41f, 32f, 48f, 35.4f, 1.6f); box(Dark, 51f, 32f, 58f, 35.4f, 1.6f); for (x in listOf(69f, 86f)) { dot(Body, x, 29f, 8f); dot(Dark, x, 29f, 6f); box(Dark, x - 4f, 9f, x + 4f, 14f, 1f); box(Light, x - 3.4f, 9.6f, x, 13.4f, 0.8f) }; line(Light, 39f, 12f, 58f, 12f, 2f) } },
        "pcenginecd" to { sketch(0xFFE6E4DC, 0xFFC3C1B7, 0xFF33363E, light = 0xFF2E9E57) { box(Body, 0f, 0f, 100f, 48f, 5f); box(Second, 36f, 0f, 64f, 48f); dot(Second, 19f, 25f, 14f); dpad(19f, 25f, 11f); box(Dark, 41f, 30f, 48f, 33.4f, 1.6f); box(Dark, 52f, 30f, 59f, 33.4f, 1.6f); for (x in listOf(73f, 89f)) { dot(Second, x, 29f, 7.6f); dot(Dark, x, 29f, 5.8f); box(Dark, x - 4f, 9f, x + 4f, 14f, 1f); box(Light, x, 9.6f, x + 3.4f, 13.4f, 0.8f) } } },
        "supergrafx" to { sketch(0xFF4C505A, 0xFF666B77, 0xFF1D1F25, light = 0xFF35B7C9) { box(Body, 0f, 0f, 100f, 48f, 4f); path(Second, "M 0,38 L 100,30 L 100,44 Q 100,48 96,48 L 4,48 Q 0,48 0,44 Z"); dot(Dark, 21f, 24f, 14f); dpad(21f, 24f, 11f, Second); box(Dark, 41f, 22f, 48f, 25.4f, 1.6f); box(Dark, 52f, 22f, 59f, 25.4f, 1.6f); for (x in listOf(70f, 87f)) { dot(Dark, x, 25f, 7.4f); dot(Light, x, 25f, 5.4f); box(Dark, x - 4f, 7f, x + 4f, 12f, 1f) } } },
        "pcfx" to { sketch(0xFFDADCE0, 0xFFB9BDC6, 0xFF4A4D57, light = 0xFFF4F5F7) { path(Body, "M 22,3 L 78,3 C 92,3 100,14 100,29 C 100,44 91,52 80,51 C 72,50 68,44 60,44 L 40,44 C 32,44 28,50 20,51 C 9,52 0,44 0,29 C 0,14 8,3 22,3 Z"); dot(Second, 22f, 26f, 13f); dpad(22f, 26f, 9.6f); for (k in 0..2) { dot(Dark, 68f + k * 9.4f, 33f - k * 4f, 3.8f); dot(Dark, 66f + k * 9.4f, 22f - k * 4f, 3.8f) }; box(Second, 41f, 30f, 48f, 33f, 1.4f); box(Second, 52f, 30f, 59f, 33f, 1.4f); box(Second, 44f, 11f, 48f, 19f, 1f); box(Second, 52f, 11f, 56f, 19f, 1f) } },
        // The one stick everybody knows, one red button in its corner.
        "atari2600" to { stick(0xFF2A2A2E, 0xFF45464D, 0xFF111114, 0xFFE0342B) },
        "atari7800" to { sketch(0xFF2B2B30, 0xFFCDD0D7, 0xFF101013, light = 0xFFE8632F) { path(Body, "M 8,20 L 40,20 L 48,100 Q 48,104 44,104 L 4,104 Q 0,104 0,100 Z"); path(Second, "M 5,66 L 43,66 L 46,98 L 2,98 Z"); oval(Dark, 24f, 44f, 14f, 10f); path(Dark, "M 19,44 L 21,14 L 27,14 L 29,44 Z", c = Color(0xFF45464E)); dot(Dark, 24f, 9f, 10f); box(Light, -5f, 28f, 6f, 48f, 2f); box(Light, 42f, 28f, 53f, 48f, 2f); line(Light, 10f, 78f, 38f, 78f, 1.6f); line(Light, 10f, 84f, 38f, 84f, 1.6f, blue) } },
        "atari5200" to { sketch(0xFF242428, 0xFF3B3C43, 0xFF0D0D10, light = 0xFFF2C230) { path(Body, "M 4,0 L 42,0 L 46,104 Q 46,108 42,108 L 4,108 Q 0,108 0,104 Z"); box(Dark, 5f, 5f, 41f, 48f, 1.6f); keys(Second, 6f, 6f, 40f, 47f, 4, 3); for (y in 0..3) for (x in 0..2) line(Light, 10f + x * 11.4f, 11f + y * 10.4f, 13f + x * 11.4f, 11f + y * 10.4f, 1.6f); dot(Second, 23f, 72f, 17f); dot(Dark, 23f, 72f, 13f); dot(Second, 23f, 72f, 8.6f); dot(Dark, 23f, 72f, 5f); for ((k, c) in listOf(0xFFE0342B, 0xFFF2C230, 0xFF3FAE62).withIndex()) box(Light, 7f + k * 11.4f, 95f, 16f + k * 11.4f, 100f, 1f, Color(c)); box(Light, -4f, 62f, 2f, 82f, 1.4f, Color(0xFFE2542E)); box(Light, 44f, 62f, 50f, 82f, 1.4f, Color(0xFFE2542E)) } },
        // Two hands wide, a telephone's keys between them.
        "atarijaguar" to { sketch(0xFF2C2D31, 0xFF45474E, 0xFF0F1013, light = 0xFFE23B33) { path(Body, "M 24,2 L 76,2 C 90,2 98,12 99,28 L 100,60 C 100,78 84,80 78,72 L 22,72 C 16,80 0,78 0,60 L 1,28 C 2,12 10,2 24,2 Z"); dot(Dark, 22f, 24f, 13f); dot(Second, 22f, 24f, 10f); dpad(22f, 24f, 8f); for (k in 0..2) { dot(Dark, 70f + k * 9f, 31f - k * 8f, 5f); dot(Light, 70f + k * 9f, 31f - k * 8f, 3.9f) }; box(Second, 40f, 14f, 46f, 20f, 1.4f); box(Second, 50f, 14f, 56f, 20f, 1.4f); box(Dark, 26f, 40f, 74f, 68f, 2f); keys(Second, 28f, 41f, 72f, 67f, 4, 3) } },
        "3do" to { sketch(0xFF3A3A3D, 0xFF55555B, 0xFF131315, light = 0xFFD9C27A) { path(Second, "M 12,6 Q 20,0 34,2 L 34,8 L 12,12 Z"); path(Second, "M 88,6 Q 80,0 66,2 L 66,8 L 88,12 Z"); path(Body, "M 18,4 L 82,4 C 94,4 100,12 100,25 L 98,44 C 96,54 82,54 78,46 L 72,40 L 28,40 L 22,46 C 18,54 4,54 2,44 L 0,25 C 0,12 6,4 18,4 Z"); dot(Dark, 21f, 24f, 12f); dpad(21f, 24f, 9f, Second); for (k in 0..2) dot(Light, 68f + k * 10f, 29f - k * 4f, 4.2f); box(Dark, 41f, 28f, 48f, 32f, 1.4f); box(Dark, 52f, 28f, 59f, 32f, 1.4f); line(Light, 44f, 14f, 56f, 14f, 2f) } },
        // A spoon of a remote with a thumb stick.
        "cdimono1" to { sketch(0xFF2C2D31, 0xFF45474E, 0xFF0C0C0E, light = 0xFFC9CCD4) { path(Body, "M 26,0 C 44,0 52,12 50,30 L 42,96 Q 40,106 26,106 Q 12,106 10,96 L 2,30 C 0,12 8,0 26,0 Z"); dot(Dark, 26f, 24f, 14f); dot(Second, 26f, 24f, 8f); dot(Light, 26f, 24f, 4f, blue); dot(Light, 15f, 46f, 4.6f); dot(Light, 37f, 46f, 4.6f); for (y in 0..2) for (x in 0..1) box(Second, 15f + x * 12f, 60f + y * 9f, 24f + x * 12f, 65f + y * 9f, 1.6f); line(Light, 20f, 95f, 32f, 95f, 1.8f) } },
        "colecovision" to { dial(0xFF232327, 0xFF35363C, 0xFF09090B, 0xFFE6E8ED, 0xFF55575F, false) },
        "intellivision" to { dial(0xFF3B2F2A, 0xFF54443C, 0xFF1C1715, 0xFFD9BE8C, 0xFFE3B65A, true) },
        "arcadia" to { dial(0xFF29241F, 0xFF3A3430, 0xFF171412, 0xFFD9BE6E, 0xFFD9BE6E, true) },
        "vc4000" to { dial(0xFF2C2C30, 0xFF3D3E44, 0xFF101013, 0xFF9A9DA7, 0xFF6D7078, false) },
        // A small stick at one end, four buttons in a line.
        "vectrex" to { sketch(0xFF2A2B30, 0xFF3D3F47, 0xFF0A0B0D, light = 0xFFE8E9EE) { box(Body, 0f, 0f, 100f, 36f, 3f); box(Second, 4f, 4f, 96f, 32f, 2f); dot(Dark, 20f, 18f, 11f); dot(Light, 20f, 18f, 5.4f, Color(0xFF8E929D)); for (k in 0..3) { dot(Dark, 45f + k * 14f, 19f, 5.6f); dot(Light, 45f + k * 14f, 19f, 4.4f) }; line(Light, 40f, 8.6f, 92f, 8.6f, 1.2f, Color(0xFF8E929D)) } },
        // A handle with a cap that twists, pulls and pushes.
        "channelf" to { sketch(0xFF2D2926, 0xFF6A625B, 0xFF121010, light = 0xFFE7E2D6) { box(Body, 6f, 34f, 38f, 118f, 9f); for (k in 0..5) line(Dark, 8f, 50f + k * 11f, 36f, 50f + k * 11f, 2f); box(Second, 13f, 22f, 31f, 36f, 2f); path(Light, "M 4,22 L 40,22 L 22,-6 Z"); path(Second, "M 13,18 L 31,18 L 22,4 Z", c = Color(0xFFC9C2B4)); box(Dark, 12f, 116f, 32f, 122f, 2f) } },
        "odyssey2" to { stick(0xFF3A3B41, 0xFF55575F, 0xFF1A1A1E, 0xFFD9372F) },
        "c64" to { sketch(0xFF26262A, 0xFFE0342B, 0xFF101013, light = 0xFFF2C230) { path(Dark, "M 36,52 L 40,18 L 60,18 L 64,52 Z"); path(Second, "M 38,34 C 32,10 38,-6 50,-6 C 62,-6 68,10 62,34 Z", c = Color(0xFF35363C)); oval(Second, 50f, 0f, 7f, 5f); box(Second, 34f, 8f, 41f, 22f, 2f); path(Body, "M 22,44 Q 50,36 78,44 L 92,72 Q 94,78 88,80 L 12,80 Q 6,78 8,72 Z"); oval(Dark, 50f, 50f, 20f, 6f); oval(Second, 22f, 64f, 7f, 5f); oval(Second, 78f, 64f, 7f, 5f); for (x in listOf(16f, 84f)) oval(Dark, x, 82f, 8f, 4f); line(Light, 40f, 68f, 60f, 68f, 2f) } },
        "msx" to { stick(0xFF2D2E34, 0xFF4F8FE0, 0xFF111115, 0xFFE4E5EA) },
        "amiga" to { mouse(0xFFE3DECF, 0xFFF5F2E9, 0xFF6B675C) },
        "atarist" to { mouse(0xFFC9CACB, 0xFFDFE0E0, 0xFF55575C) },
        // Two buttons and a stick with little wheels to trim it.
        "dos" to { sketch(0xFFD8D0BC, 0xFFBDB49D, 0xFF3A362E, light = 0xFFE0342B) { box(Body, 0f, 26f, 84f, 98f, 4f); box(Second, 6f, 32f, 78f, 92f, 3f); dot(Dark, 42f, 68f, 17f); path(Dark, "M 36,68 L 38,14 L 46,14 L 48,68 Z", c = Color(0xFF55503F)); box(Dark, 34f, 0f, 50f, 26f, 6f); oval(Light, 17f, 43f, 6.4f, 6.4f, Color(0xFFD9372F)); oval(Light, 67f, 43f, 6.4f, 6.4f, Color(0xFFD9372F)); box(Dark, 24f, 94f, 60f, 98f, 1f); box(Dark, 80f, 56f, 85f, 78f, 1f) } },
        // Gold and dark red: the pad wired to the machine itself.
        "fds" to { sketch(0xFFA32A35, 0xFFD9B45A, 0xFF1F1D20, light = 0xFFF2E3B8) { box(Body, 0f, 0f, 100f, 42f, 4f); box(Second, 4f, 4f, 96f, 38f, 2.4f); dpad(19f, 22f, 9.4f); box(Body, 36f, 17f, 62f, 30f, 5f); line(Dark, 41f, 23.5f, 46f, 23.5f, 3f); line(Dark, 52f, 23.5f, 57f, 23.5f, 3f); dot(Body, 72f, 24f, 7f); dot(Dark, 72f, 24f, 5f); dot(Body, 88f, 24f, 7f); dot(Dark, 88f, 24f, 5f); line(Body, 36f, 9f, 92f, 9f, 2.4f) } },
        "naomi" to { sketch(0xFFEDEEF1, 0xFF3A6FD0, 0xFF1D2028, light = 0xFFF2C230) { poly(Body, 6f, 14f, 94f, 14f, 104f, 60f, -4f, 60f); poly(Second, 0f, 44f, 100f, 28f, 104f, 60f, -4f, 60f); oval(Dark, 25f, 42f, 11f, 6f); line(Dark, 25f, 41f, 25f, 12f, 4f, Color(0xFF8E929D)); dot(Light, 25f, 7f, 10f, red); oval(Light, 22f, 4f, 3f, 2.2f, Color(0xFFFFC2B8)); for ((x, y) in listOf(48f to 33f, 62f to 29f, 77f to 29f)) { oval(Dark, x, y + 1.4f, 6.6f, 4.4f); oval(Light, x, y, 5.6f, 3.6f, Color(0xFFFFFFFF)) }; for ((x, y) in listOf(48f to 49f, 63f to 45f, 79f to 45f)) { oval(Dark, x, y + 1.4f, 6.6f, 4.4f); oval(Light, x, y, 5.6f, 3.6f) }; corners(Body, -4f, 60f, 104f, 72f, 0f, 0f, 4f, 4f, Color(0xFFC9CDD6)) } },
        // The light gun out of its holster.
        "atomiswave" to { sketch(0xFFEB6A22, 0xFF26272E, 0xFF0D0D11, screen = 0xFF8A4FE0, light = 0xFFFFD166) { path(Body, "M 2,8 L 70,4 L 98,10 L 98,26 L 60,32 L 0,28 Z"); box(Second, -4f, 10f, 6f, 26f, 1.6f); path(Second, "M 60,30 L 94,24 L 104,70 Q 104,76 98,76 L 82,78 Q 77,78 76,73 Z"); path(Second, "M 46,31 Q 44,48 58,50 L 68,48", 4f); line(Dark, 57f, 32f, 54f, 42f, 4f); line(Dark, 14f, 13f, 62f, 10f, 3f); box(Light, 22f, 18f, 48f, 23f, 1.4f); slats(Dark, 78f, 44f, 92f, 64f, 5, 2f); box(Dark, 8f, 2f, 14f, 9f, 1f); box(Dark, 84f, 1f, 92f, 8f, 1f) } },
        // A wheel, a gear stick, two pedals.
        "model3" to { sketch(0xFF26272C, 0xFFD23A33, 0xFF101115, light = 0xFFF2C230) { ring(Body, 44f, 42f, 36f, 36f, 11f); path(Body, "M 10,40 L 78,40 L 74,52 L 54,56 L 50,78 L 38,78 L 34,56 L 14,52 Z"); dot(Second, 44f, 46f, 10f); dot(Light, 24f, 46f, 3.4f); dot(Light, 64f, 46f, 3.4f); path(Second, "M 30,8.6 Q 44,4 58,8.6 L 56,12 Q 44,8 32,12 Z"); line(Dark, 94f, 76f, 94f, 40f, 4f, Color(0xFF8E929D)); dot(Second, 94f, 34f, 8f); box(Dark, 84f, 74f, 104f, 82f, 2f) } },
        "ports" to { modern(0xFF3B4A7A, 0xFF566AA8, 0xFF1A2240, true, 0xFFF2C230, 0xFFE0342B, 0xFF55D66B, 0xFF6FD0FF, 0xFFF3E3C8) },
        "android" to { modern(0xFF2B3A34, 0xFF3DAE6A, 0xFF101613, false, 0xFFFFD166, 0xFFEF6F6C, 0xFF8FD3FF, 0xFFB79CFF, 0xFF3DAE6A) },
        "moonlight" to { modern(0xFFE6E8F0, 0xFFB9C1DA, 0xFF343A52, true, 0xFF5B6CE0, 0xFF5B6CE0, 0xFF5B6CE0, 0xFF5B6CE0, 0xFF8FB3FF) },
        "uzebox" to { sketch(0xFFD4D2DB, 0xFF5E6170, 0xFF33343C, light = 0xFFE9C65A) { path(Body, "M 22,2 L 78,2 C 92,2 100,12 100,24 C 100,37 91,46 79,46 C 71,46 66,41 61,40 L 39,40 C 34,41 29,46 21,46 C 9,46 0,37 0,24 C 0,12 8,2 22,2 Z"); dot(Second, 78f, 24f, 16f); dpad(22f, 24f, 9f); diamond(78f, 24f, 8.4f, 3.8f, Light, listOf(blue, red, yellow, green)); box(Dark, 40f, 24f, 47f, 27.4f, 1.4f); box(Dark, 52f, 24f, 59f, 27.4f, 1.4f) } },
    )
}
