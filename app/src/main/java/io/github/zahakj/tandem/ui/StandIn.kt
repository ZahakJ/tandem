package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.RetroAchievements
import java.io.File

/**
 * The made-up game a picture for others is drawn with: nothing in it is the player's or the handheld's. Its art is
 * drawn here, its time is always 17:42, its battery 72%; the same setup gives the same picture on every handheld.
 */
internal object StandIn {
    /** A name, the same in every language. */
    const val TITLE = "Kite Racers" // tx-ok: a made-up game's name
    private const val RUN_MS = 42 * 60_000L + 10_000
    const val BATTERY = 72
    const val FAN = 28

    val now: Long by lazy { java.util.Calendar.getInstance().apply { clear(); set(2026, 5, 13, 17, 42, 0) }.timeInMillis }

    val sample: PieceSample by lazy {
        PieceSample(
            listOf("- [x] Red kite", "- [ ] Lap 3: stay left", "- [ ] Gold cup"), // tx-ok: made-up notes in a drawing
            RetroAchievements.Progress(
                1, TITLE, 48, 23, false,
                listOf("First flight", "Tail wind", "Cloud nine", "Photo finish", "Long string").mapIndexed { i, a -> RetroAchievements.Achievement(a, "", 5, "", false, false, i) }, // tx-ok: made-up trophies in a drawing
            ),
            longArrayOf(2_400, 5_400, 7_800, 1_500, 4_200, 6_900, 0),
            List(60) { i -> (34f + 14f * kotlin.math.sin(i / 6.0).toFloat() + (i % 4)) to (45f + i * 0.12f) },
            track = "Shore", // tx-ok: one of Tandem's tracks, by its name
        )
    }

    /** The game itself. [at]: when the drawing is; today's companion asks the clock itself, and is given its time. */
    fun info(ctx: Context, at: Long = now): CompanionInfo {
        val dir = File(ctx.cacheDir, "stand-in")
        return CompanionInfo("", TITLE, "", "", art(dir, "hero", 640, 360), art(dir, "box", 300, 400), null, GameCompanion.ART, "tandem.drawn", at - RUN_MS)
    }

    private fun art(dir: File, name: String, w: Int, h: Int): String {
        val f = File(dir, "$name-1.webp")
        if (!f.isFile) runCatching {
            dir.mkdirs()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            draw(Canvas(bmp), w.toFloat(), h.toFloat())
            val part = File(dir, "$name.part")
            part.outputStream().use { @Suppress("DEPRECATION") bmp.compress(Bitmap.CompressFormat.WEBP, 92, it) }
            part.renameTo(f)
            bmp.recycle()
        }
        return f.path
    }

    /** Three kites in a clear sky. */
    private fun draw(c: Canvas, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w, h, 0xFF8FD0FF.toInt(), 0xFFB9A6FF.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        val u = minOf(w, h)
        fun cloud(x: Float, y: Float, s: Float) {
            p.color = 0x99FFFFFF.toInt()
            c.drawCircle(x, y, u * 0.07f * s, p); c.drawCircle(x + u * 0.08f * s, y - u * 0.03f * s, u * 0.09f * s, p); c.drawCircle(x + u * 0.17f * s, y, u * 0.07f * s, p)
        }
        cloud(w * 0.12f, h * 0.2f, 1f); cloud(w * 0.7f, h * 0.14f, 1.2f); cloud(w * 0.42f, h * 0.82f, 0.9f)
        fun kite(x: Float, y: Float, s: Float, turn: Float, colour: Int, dark: Int) {
            c.save(); c.translate(x, y); c.rotate(turn)
            val r = u * 0.16f * s
            p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.008f; p.color = 0xAA3A3560.toInt()
            c.drawPath(Path().apply { moveTo(0f, r * 1.5f); cubicTo(r, r * 2.1f, -r, r * 2.6f, r * 0.3f, r * 3.3f) }, p)
            p.style = Paint.Style.FILL
            p.color = colour
            c.drawPath(Path().apply { moveTo(0f, -r); lineTo(r * 0.75f, 0f); lineTo(0f, r * 1.5f); lineTo(-r * 0.75f, 0f); close() }, p)
            p.color = dark
            c.drawPath(Path().apply { moveTo(0f, -r); lineTo(r * 0.75f, 0f); lineTo(0f, 0f); close(); moveTo(0f, 0f); lineTo(0f, r * 1.5f); lineTo(-r * 0.75f, 0f); close() }, p)
            c.restore()
        }
        kite(w * 0.27f, h * 0.36f, 1f, -14f, 0xFFFFB199.toInt(), 0xFFF08B72.toInt())
        kite(w * 0.76f, h * 0.4f, 1.1f, 16f, 0xFFFFE08A.toInt(), 0xFFF0C24E.toInt())
        kite(w * 0.52f, h * 0.55f, 0.9f, 6f, 0xFF8FEDC7.toInt(), 0xFF5CCB9F.toInt())
    }
}

/** What a page draws from for others to see. */
@androidx.compose.runtime.Composable
internal fun standInEnv(ctx: Context, whole: io.github.zahakj.tandem.bottom.Whole, page: io.github.zahakj.tandem.bottom.Page): PieceEnv {
    val info = androidx.compose.runtime.remember { StandIn.info(ctx) }
    val snap = androidx.compose.runtime.remember { drawnSnap.copy(battery = StandIn.BATTERY, fanPct = StandIn.FAN) }
    val chips = listOf(
        ChipLook(0, io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_refresh), io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_hz, 60)),
        ChipLook(1, io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_perf), io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.play_perf_standard), Glyph.Bolt),
        ChipLook(2, io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_fan), io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.play_perf_fan_smart), Glyph.Fan),
    )
    return PieceEnv(
        info, ctx, androidx.compose.runtime.remember(whole, Themes.live, io.github.zahakj.tandem.bottom.BottomStore.revision) { BottomLook.of(whole) }, StandIn.now, snap,
        androidx.compose.runtime.remember { io.github.zahakj.tandem.monitor.ReadoutHold().next(snap, true) }, io.github.zahakj.tandem.monitor.PipFace.Happy, rememberSteadyClock(on = false),
        listOf(io.github.zahakj.tandem.CompanionTool.Screenshot, io.github.zahakj.tandem.CompanionTool.Clip, io.github.zahakj.tandem.CompanionTool.Notes), emptyList(), canClose = true,
        androidx.compose.runtime.remember { CompanionLevels().apply { bright = 11; shown = 11; volume = 9; maxVolume = 15; wifi = true } }, { false }, {},
        says = page.pieces.firstOrNull { it.kind == io.github.zahakj.tandem.bottom.Kinds.GRAPH }?.id, chips = chips, sample = StandIn.sample,
    )
}
