package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.Feats
import java.io.File
import java.util.Random

/** Made-up achievements with made-up badges, for the pictures and for trying the page on a handheld. No service is asked. */
internal object MadeFeats {
    private const val DAY = 86_400_000L
    private val names = listOf("First light", "Deep water", "No map needed", "Every last shell", "Quiet landing", "Storm chaser", "Old friends", "A full lantern", "The long way round", "Night swimmer", "Perfect tide", "Keeper of the reef", "Without a scratch", "Two at once", "The last page")
    private val hows = listOf("Reach the reef before the lamp goes out.", "Finish a dive without coming up for air.", "Find ten pearls.", "Beat the storm at the third pier.", "Talk to everybody in the harbor.", "Land on the smallest island.")

    /** A badge as a service would give one, 64 by 64: a little figure in blocks on a color of its own. */
    fun badge(ctx: Context, seed: Int): String {
        val file = File(File(ctx.cacheDir, "made-badges").apply { mkdirs() }, "$seed.png")
        if (file.isFile) return file.absolutePath
        val r = Random(seed * 7919L + 13)
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val hue = r.nextInt(360).toFloat()
        fun ink(turn: Int, s: Float, v: Float) = Color.HSVToColor(floatArrayOf((hue + turn) % 360, s, v))
        val p = Paint()
        p.shader = LinearGradient(0f, 0f, 0f, 64f, ink(0, 0.55f, 0.62f), ink(40, 0.7f, 0.24f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 64f, 64f, p)
        p.shader = null
        val inks = listOf(ink(170, 0.35f, 1f), ink(200, 0.7f, 0.85f))
        for (y in 0 until 10) for (x in 0 until 5) if (r.nextFloat() < 0.62f - (4 - x) * 0.07f) {
            p.color = inks[if (r.nextFloat() < 0.7f) 0 else 1]
            c.drawRect(7f + x * 5, 7f + y * 5, 12f + x * 5, 12f + y * 5, p)
            c.drawRect(52f - x * 5, 7f + y * 5, 57f - x * 5, 12f + y * 5, p)
        }
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return file.absolutePath
    }

    /** [earned] of [total] in [g]: some can be missed, Steam's may be secret, one in seventeen has no badge. */
    fun set(ctx: Context, g: Game, earned: Int, total: Int, from: FeatFrom = FeatFrom.Retro, badges: Boolean = true, now: Long = System.currentTimeMillis()): List<Feat> {
        val seed = g.title.hashCode()
        val r = Random(seed.toLong())
        return Feats.ofGame(from, g.key, g.title, 1000, (0 until total).map { i ->
            val left = i >= earned
            val n = i + (seed and 7)
            FeatItem(
                "$i", names[n % names.size] + if (i >= names.size) " ${i / names.size + 1}" else "", hows[n % hows.size], !left,
                if (left) 0 else now - (earned - 1 - i) * DAY * 2 - (seed and 63) * 3_600_000L,
                holders = ((total - i) * 900 / total + r.nextInt(60)).coerceIn(4, 980), missable = from == FeatFrom.Retro && i % 9 == 4,
                badge = if (badges && i % 17 != 5) badge(ctx, (seed and 1023) * 40 + i) else "",
                secret = from == FeatFrom.Steam && left && i % 5 == 0, points = if (from == FeatFrom.Retro) listOf(5, 10, 25)[i % 3] else 0,
            )
        })
    }
}
