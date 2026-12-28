package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import kotlin.random.Random

/**
 * Made-up game art for the screenshots that reads like the real thing at a glance: key art (a night sky over ridges,
 * a ringed planet and a small ship), a box with its title band, a title screen, a gameplay frame with its HUD, and a
 * cut-out logo. Drawn here, so no one's art is shipped in the repository.
 */
object ShotArt {
    enum class Kind { Key, Box, Title, Play, Logo }

    /** Two colours a game's art is painted in: its sky and its glow. */
    class Tint(val sky: Int, val glow: Int)

    fun draw(file: File, w: Int, h: Int, kind: Kind, tint: Tint, title: String = "STAR DRIFT", seed: Int = 7): String {
        file.parentFile!!.mkdirs()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        when (kind) {
            Kind.Key -> scene(c, w.toFloat(), h.toFloat(), tint, seed)
            Kind.Box -> box(c, w.toFloat(), h.toFloat(), tint, title, seed)
            Kind.Title -> titleScreen(c, w.toFloat(), h.toFloat(), tint, title, seed)
            Kind.Play -> gameplay(c, w.toFloat(), h.toFloat(), tint, seed)
            Kind.Logo -> logo(c, w.toFloat(), h.toFloat(), tint, title)
        }
        // Several test processes draw the same picture into one folder: it is put in place whole, never read half written.
        val part = File.createTempFile("art", ".part", file.parentFile)
        part.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        return file.path
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1 - t) + ((b shr s) and 0xFF) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun alpha(c: Int, a: Int) = (a shl 24) or (c and 0xFFFFFF)

    /** A night sky over three ridges, a ringed planet, stars and a ship with its trail. */
    private fun scene(c: Canvas, w: Float, h: Float, t: Tint, seed: Int) {
        val r = Random(seed)
        val night = mix(t.sky, 0xFF05060F.toInt(), 0.7f)
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(night, t.sky, mix(t.glow, t.sky, 0.4f)), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP) })
        val star = Paint().apply { isAntiAlias = true }
        repeat((w * h / 9000).toInt().coerceIn(40, 600)) {
            star.color = alpha(0xFFFFFF, 90 + r.nextInt(165))
            c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * 0.6f, 0.6f + r.nextFloat() * (w / 900f), star)
        }
        // The planet, lit from the glow side, with its ring.
        val pr = minOf(w, h) * 0.26f
        val px = w * 0.72f; val py = h * 0.34f
        c.drawCircle(px, py, pr * 1.5f, Paint().apply { isAntiAlias = true; shader = RadialGradient(px, py, pr * 1.5f, alpha(t.glow, 90), 0, Shader.TileMode.CLAMP) })
        c.drawCircle(px, py, pr, Paint().apply { isAntiAlias = true; shader = LinearGradient(px - pr, py - pr, px + pr, py + pr, mix(t.glow, 0xFFFFFFFF.toInt(), 0.35f), mix(t.sky, 0xFF000000.toInt(), 0.5f), Shader.TileMode.CLAMP) })
        val ring = Paint().apply { isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = pr * 0.08f; color = alpha(mix(t.glow, 0xFFFFFFFF.toInt(), 0.5f), 200) }
        c.save(); c.rotate(-14f, px, py); c.drawOval(px - pr * 1.75f, py - pr * 0.34f, px + pr * 1.75f, py + pr * 0.34f, ring); c.restore()
        // Three ridges, nearer ones darker.
        for (layer in 0..2) {
            val base = h * (0.66f + layer * 0.1f)
            val p = Path().apply { moveTo(0f, h) }
            var x = 0f
            p.lineTo(0f, base)
            while (x < w) {
                val step = w * (0.06f + r.nextFloat() * 0.08f)
                p.lineTo(x + step / 2, base - h * (0.05f + r.nextFloat() * (0.16f - layer * 0.03f)))
                x += step
                p.lineTo(x, base - h * r.nextFloat() * 0.04f)
            }
            p.lineTo(w, h); p.close()
            c.drawPath(p, Paint().apply { isAntiAlias = true; color = mix(t.sky, 0xFF02030A.toInt(), 0.55f + layer * 0.17f) })
        }
        // The ship: a dart with a glowing trail.
        val sx = w * 0.28f; val sy = h * 0.3f; val s = minOf(w, h) * 0.06f
        c.drawLine(sx - s * 7, sy + s * 2.2f, sx, sy, Paint().apply { isAntiAlias = true; strokeWidth = s * 0.35f; strokeCap = Paint.Cap.ROUND; shader = LinearGradient(sx - s * 7, sy + s * 2.2f, sx, sy, 0, alpha(t.glow, 230), Shader.TileMode.CLAMP) })
        val ship = Path().apply { moveTo(sx + s * 1.6f, sy - s * 0.5f); lineTo(sx - s, sy - s * 0.6f); lineTo(sx - s * 0.4f, sy + s * 0.2f); lineTo(sx - s * 1.2f, sy + s * 0.9f); close() }
        c.drawPath(ship, Paint().apply { isAntiAlias = true; color = 0xFFEDEFF7.toInt() })
        c.drawCircle(sx - s * 0.6f, sy + s * 0.1f, s * 0.45f, Paint().apply { isAntiAlias = true; color = alpha(t.glow, 220); maskFilter = BlurMaskFilter(s * 0.5f, BlurMaskFilter.Blur.NORMAL) })
    }

    /** A box front: the key art with the title in a band at the top and the publisher's mark low in a corner. */
    private fun box(c: Canvas, w: Float, h: Float, t: Tint, title: String, seed: Int) {
        scene(c, w, h, t, seed)
        val band = h * 0.2f
        c.drawRect(0f, 0f, w, band, Paint().apply { shader = LinearGradient(0f, 0f, 0f, band, mix(t.glow, 0xFF000000.toInt(), 0.2f), mix(t.sky, 0xFF000000.toInt(), 0.35f), Shader.TileMode.CLAMP) })
        val p = Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt(); typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = band * 0.5f; textAlign = Paint.Align.CENTER }
        while (p.measureText(title) > w * 0.9f) p.textSize *= 0.92f
        c.drawText(title, w / 2, band * 0.68f, p)
        c.drawRoundRect(w * 0.06f, h * 0.88f, w * 0.26f, h * 0.95f, h * 0.012f, h * 0.012f, Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt() })
        c.drawText("MOONLIT", w * 0.16f, h * 0.93f, Paint().apply { isAntiAlias = true; color = mix(t.sky, 0xFF000000.toInt(), 0.3f); textSize = h * 0.032f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD })
    }

    private fun logoText(c: Canvas, w: Float, h: Float, t: Tint, title: String, cx: Float, base: Float, size: Float) {
        val fill = Paint().apply {
            isAntiAlias = true; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC); textSize = size; textAlign = Paint.Align.CENTER
            shader = LinearGradient(0f, base - size, 0f, base, mix(t.glow, 0xFFFFFFFF.toInt(), 0.55f), t.glow, Shader.TileMode.CLAMP)
        }
        while (fill.measureText(title) > w * 0.92f) fill.textSize *= 0.94f
        val edge = Paint(fill).apply { shader = null; color = mix(t.sky, 0xFF000000.toInt(), 0.55f); style = Paint.Style.STROKE; strokeWidth = fill.textSize * 0.1f; strokeJoin = Paint.Join.ROUND }
        c.drawText(title, cx, base, edge)
        c.drawText(title, cx, base, fill)
    }

    /** The title screen: the game's logo on a dim sky, and the line every title screen has. */
    private fun titleScreen(c: Canvas, w: Float, h: Float, t: Tint, title: String, seed: Int) {
        scene(c, w, h, Tint(mix(t.sky, 0xFF000000.toInt(), 0.5f), t.glow), seed + 3)
        c.drawRect(0f, 0f, w, h, Paint().apply { color = 0x66000000 })
        logoText(c, w, h, t, title, w / 2, h * 0.46f, h * 0.2f)
        c.drawText("PRESS START", w / 2, h * 0.72f, Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt(); textSize = h * 0.06f; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE })
    }

    /** A frame of play: the ship among rocks, with a score and lives along the top. */
    private fun gameplay(c: Canvas, w: Float, h: Float, t: Tint, seed: Int) {
        val r = Random(seed + 11)
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, w, h, mix(t.sky, 0xFF000000.toInt(), 0.75f), mix(t.sky, 0xFF000000.toInt(), 0.45f), Shader.TileMode.CLAMP) })
        val dot = Paint().apply { isAntiAlias = true }
        repeat(120) { dot.color = alpha(0xFFFFFF, 60 + r.nextInt(120)); c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, 1f + r.nextFloat() * 2f, dot) }
        val rock = Paint().apply { isAntiAlias = true; color = mix(t.glow, 0xFF555555.toInt(), 0.7f) }
        repeat(7) { c.drawCircle(w * (0.35f + r.nextFloat() * 0.6f), h * (0.15f + r.nextFloat() * 0.75f), h * (0.03f + r.nextFloat() * 0.07f), rock) }
        val sx = w * 0.2f; val sy = h * 0.55f; val s = h * 0.06f
        val ship = Path().apply { moveTo(sx + s * 1.8f, sy); lineTo(sx - s, sy - s * 0.9f); lineTo(sx - s * 0.4f, sy); lineTo(sx - s, sy + s * 0.9f); close() }
        c.drawPath(ship, Paint().apply { isAntiAlias = true; color = 0xFFEDEFF7.toInt() })
        val shot = Paint().apply { color = t.glow; strokeWidth = s * 0.25f; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
        for (i in 1..3) c.drawLine(sx + s * (2.5f + i * 2.2f), sy, sx + s * (3.5f + i * 2.2f), sy, shot)
        val hud = Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt(); textSize = h * 0.07f; typeface = Typeface.MONOSPACE }
        c.drawText("SCORE 004200", w * 0.04f, h * 0.1f, hud)
        val heart = Paint().apply { isAntiAlias = true; color = 0xFFFF5A7A.toInt() }
        for (i in 0..2) c.drawCircle(w * (0.84f + i * 0.05f), h * 0.075f, h * 0.022f, heart)
    }

    /** The logo alone, cut out on a see-through ground. */
    private fun logo(c: Canvas, w: Float, h: Float, t: Tint, title: String) = logoText(c, w, h, t, title, w / 2, h * 0.7f, h * 0.62f)
}
