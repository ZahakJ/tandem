package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.monitor.Brightness
import io.github.zahakj.tandem.monitor.MonitorLink

/** Settings › Screens › Tandem Monitor: both screens' brightness together or each on its own, and how much a press changes it (Brightness.kt). */
@Composable
internal fun brightnessRows(): List<SettingRow> {
    val ctx = LocalContext.current
    val s = MonitorLink.settings
    val access = remember(settingsResumes()) { Shell.ready() }
    return listOf(
        choice(
            Tx.s(R.string.monitor_bright), Glyph.Dim, Palette.Butter,
            Tx.s(if (access) R.string.monitor_bright_help else R.string.play_perf_needs_shizuku_toast),
            listOf("each" to Tx.s(R.string.monitor_bright_each), "both" to Tx.s(R.string.monitor_bright_both)),
            if (s.brightTogether) "both" else "each", en = "Screen brightness",
        ) { id -> MonitorLink.update(ctx) { it.copy(brightTogether = id == "both") } },
        choice(
            Tx.s(R.string.monitor_bright_step), Glyph.Sliders, Palette.Butter, Tx.s(R.string.monitor_bright_step_help),
            Brightness.STEPS.map { "$it" to Tx.s(R.string.common_percent, it) }, "${s.brightStep}", en = "Brightness step",
        ) { id -> id.toIntOrNull()?.let { n -> MonitorLink.update(ctx) { it.copy(brightStep = n) } } },
    )
}

/** The two screens, each as light as its level: one level for both, tied together, or two that differ. */
@Composable
internal fun BrightnessScene(together: Boolean) = MiniScreen(mirror = false) { t, u ->
    device(t, Shows.Off, Shows.Off, 1f)
    val (top, bottom) = screens()
    val levels = if (together) listOf(0.65f, 0.65f) else listOf(0.9f, 0.25f)
    val thick = 5 * u
    val bars = listOf(top, bottom).mapIndexed { i, (at, size) ->
        drawRoundRect(Color.White.copy(alpha = 0.06f + 0.5f * levels[i]), at, size, CornerRadius(3 * u))
        val long = bottom.second.width * 0.72f
        val from = Offset(at.x + (size.width - long) / 2, at.y + size.height / 2 - thick / 2)
        drawRoundRect(Color.Black.copy(alpha = 0.55f), from, Size(long, thick), CornerRadius(thick / 2))
        drawRoundRect(t.accent, from, Size(long * levels[i], thick), CornerRadius(thick / 2))
        Offset(from.x + long * levels[i], from.y + thick / 2)
    }
    if (together) drawLine(t.accent, bars[0], bars[1], 1.8f * u)
    for (k in bars) { drawCircle(t.accent, 5.5f * u, k); drawCircle(Color.White, 3 * u, k) }
}

/** One level cut into its steps, twenty or ten, the next press's lit up. */
@Composable
internal fun StepScene(percent: Int) = MiniScreen { t, u ->
    val n = 100 / percent
    val on = n * 6 / 10
    val w = size.width * 0.84f
    val gap = 1.6f * u
    val each = (w - gap * (n - 1)) / n
    for (i in 0 until n) {
        val high = (if (i == on) 46 else 30) * u
        val at = Offset((size.width - w) / 2 + i * (each + gap), (size.height - high) / 2)
        val ink = when { i < on -> t.accent.copy(alpha = 0.55f); i == on -> t.accent; else -> t.text.copy(alpha = 0.14f) }
        drawRoundRect(ink, at, Size(each, high), CornerRadius(minOf(each / 2, 2.5f * u)))
    }
}
