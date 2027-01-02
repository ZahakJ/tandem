package io.github.zahakj.tandem.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Four made-up games to look at the menu over: bright, dark, busy and one with depth. Our own drawings. */
internal object MenuScenes {
    val names = listOf("bright", "dark", "busy", "deep")
    private fun p(c: Long) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.toInt() }
    private fun fade(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, a: Long, b: Long) = c.drawRect(x0, y0, x1, y1, Paint().apply { shader = LinearGradient(0f, y0, 0f, y1, a.toInt(), b.toInt(), Shader.TileMode.CLAMP) })

    fun draw(c: Canvas, scene: Int, w: Float, h: Float) {
        val u = h / 100f
        when (scene) {
            0 -> {
                fade(c, 0f, 0f, w, h, 0xFFBDE8FF, 0xFFFFF6DC)
                c.drawCircle(w * 0.74f, 24 * u, 12 * u, p(0xFFFFF0A0))
                for (n in 0..3) for (k in 0..2) c.drawCircle(w * (0.1f + n * 0.27f) + k * 7 * u, (17 + n % 2 * 9 - k % 2 * 3) * u, 6 * u, p(0xFFFFFFFF))
                for (n in 0..5) c.drawOval(w * n / 5f - 38 * u, (56 + n % 2 * 8) * u, w * n / 5f + 38 * u, 130 * u, p(if (n % 2 == 0) 0xFF8ED081 else 0xFF6FBE78))
                c.drawRect(0f, 86 * u, w, h, p(0xFF4F9D62))
                for (n in 0..4) c.drawCircle(w * (0.44f + n * 0.07f), (52 - (n % 3) * 4) * u, 2.2f * u, p(0xFFFFC93C))
                c.drawRoundRect(w * 0.5f, 68 * u, w * 0.5f + 9 * u, 86 * u, 4 * u, 4 * u, p(0xFFF2694B)); c.drawCircle(w * 0.5f + 4.5f * u, 64 * u, 6 * u, p(0xFFFFE0C2))
            }
            1 -> {
                fade(c, 0f, 0f, w, h, 0xFF0B0A1C, 0xFF231838)
                for (n in 0..7) { val q = Path(); val x = w * n / 7f; q.moveTo(x - 14 * u, 0f); q.lineTo(x + 14 * u, 0f); q.lineTo(x + n % 3 * 2 * u, (18 + n % 3 * 12) * u); q.close(); c.drawPath(q, p(0xFF07060F)) }
                for (n in 0..3) { val x = w * (0.16f + n * 0.24f); val y = (52 - n % 2 * 9) * u
                    c.drawCircle(x, y, 20 * u, p(0x22FFB347)); c.drawCircle(x, y, 11 * u, p(0x44FFB347)); c.drawCircle(x, y, 3 * u, p(0xFFFFD98A)) }
                c.drawRect(0f, 82 * u, w, h, p(0xFF0A0814)); for (n in 0..9) c.drawOval(w * n / 9f - 11 * u, 77 * u, w * n / 9f + 11 * u, 92 * u, p(0xFF120E22))
                c.drawRoundRect(w * 0.55f, 66 * u, w * 0.55f + 8 * u, 80 * u, 3 * u, 3 * u, p(0xFF6E5BD0))
            }
            2 -> {
                val k = longArrayOf(0xFFE94F64, 0xFFF7B32B, 0xFF2EC4B6, 0xFF3A86FF, 0xFF8338EC, 0xFFFFF3D6, 0xFF1D3557, 0xFFF77F00)
                val s = 10 * u; var y = 0f; var r = 0
                while (y < h) { var x = 0f; var n = 0; while (x < w) { c.drawRect(x, y, x + s, y + s, p(k[(n * 5 + r * 3 + n * r) % 8])); c.drawCircle(x + s / 2, y + s / 2, s * 0.28f, p(k[(n * 3 + r * 7 + 2) % 8])); if ((n + r) % 3 == 0) c.drawRect(x + s * 0.1f, y + s * 0.42f, x + s * 0.9f, y + s * 0.58f, p(k[(n + r * 5 + 4) % 8])); x += s; n++ }; y += s; r++ }
            }
            else -> {
                fade(c, 0f, 0f, w, 46 * u, 0xFF3E6A9E, 0xFFE9C9A9); fade(c, 0f, 46 * u, w, h, 0xFFA58A6C, 0xFF54432F)
                val cx = w * 0.56f
                for (n in -14..14) c.drawLine(cx, 46 * u, cx + n * 24 * u, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55342517; strokeWidth = 0.5f * u })
                var d = 2f; var y = 46 * u; while (y < h) { y += d * u; d *= 1.5f; c.drawLine(0f, y, w, y, Paint().apply { color = 0x55342517; strokeWidth = 0.5f * u }) }
                fun cube(x: Float, foot: Float, s: Float, lit: Long, mid: Long, low: Long) {
                    val a = Path().apply { moveTo(x, foot); lineTo(x - s, foot - s * 0.35f); lineTo(x - s, foot - s * 1.4f); lineTo(x, foot - s * 1.05f); close() }
                    val b = Path().apply { moveTo(x, foot); lineTo(x + s, foot - s * 0.35f); lineTo(x + s, foot - s * 1.4f); lineTo(x, foot - s * 1.05f); close() }
                    val t = Path().apply { moveTo(x, foot - s * 1.05f); lineTo(x - s, foot - s * 1.4f); lineTo(x, foot - s * 1.75f); lineTo(x + s, foot - s * 1.4f); close() }
                    c.drawOval(x - s * 1.2f, foot - s * 0.5f, x + s * 1.5f, foot + s * 0.2f, p(0x33000000)); c.drawPath(a, p(mid)); c.drawPath(b, p(low)); c.drawPath(t, p(lit))
                }
                cube(w * 0.42f, 58 * u, 9 * u, 0xFFBFD0A0, 0xFF8EA372, 0xFF64784E); cube(w * 0.68f, 64 * u, 13 * u, 0xFFF0B58A, 0xFFCB8256, 0xFF975A38)
                cube(w * 0.86f, 84 * u, 20 * u, 0xFFB7CBE6, 0xFF7F9AC0, 0xFF566F94); cube(w * 0.2f, 88 * u, 21 * u, 0xFFF0B58A, 0xFFCB8256, 0xFF975A38)
            }
        }
    }
}
