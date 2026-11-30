package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.monitor.MiddleMode
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorSettings

/**
 * Settings › Two screens › Tandem Monitor: what the Thor's middle button does, the monitor's size and which of its
 * cards show (monitor/MonitorPrefs.kt; the monitor's own process reads them each time it shows).
 */
@Composable
fun monitorSettings(): SettingSection {
    val ctx = LocalContext.current
    val s = MonitorLink.settings
    fun set(change: (MonitorSettings) -> MonitorSettings) {
        MonitorLink.update(ctx, change)
        // The middle button needs the monitor's process up from now on.
        if (MonitorLink.settings.middleMode != MiddleMode.Ayn) MonitorLink.connect(ctx)
    }
    fun card(label: Int, icon: Glyph, on: Boolean, keywords: String, en: String, change: (MonitorSettings, Boolean) -> MonitorSettings) =
        toggle(Tx.s(label), icon, Palette.Sky, Tx.s(R.string.monitor_card_help), on, en = en) { v -> set { change(it, v) } }.copy(keywords = keywords)
    return SettingSection(Tx.s(R.string.monitor_title), en = "Tandem Monitor", rows = listOf(
        choice(
            Tx.s(R.string.monitor_middle), Glyph.HomeButton, Palette.Sky, Tx.s(R.string.monitor_middle_help),
            MiddleMode.entries.map { it.id to middleLabel(it) }, s.middle, en = "Middle button",
        ) { id -> set { it.copy(middle = id) } }.copy(keywords = "middle button ayn panel assistant monitor fps performance overlay"),
        toggle(Tx.s(R.string.monitor_size), Glyph.Gauge, Palette.Sky, Tx.s(R.string.monitor_size_help), s.mini, en = "Frame rate while playing") { v -> set { it.copy(mini = v) } }
            .copy(keywords = "monitor overlay mini small pill corner readout fps frame rate"),
        card(R.string.monitor_show_graph, Glyph.Chart, s.graph, "frame time graph judder stutter", en = "Frame-time graph") { m, v -> m.copy(graph = v) },
        card(R.string.monitor_show_gpu, Glyph.Gauge, s.gpu, "gpu busy clock mhz adreno", en = "GPU card") { m, v -> m.copy(gpu = v) },
        card(R.string.monitor_show_cpu, Glyph.Bolt, s.cpu, "cpu cores load clock ghz", en = "CPU card") { m, v -> m.copy(cpu = v) },
        card(R.string.monitor_show_temps, Glyph.Fan, s.temps, "temperature heat thermal throttling fan", en = "Heat card") { m, v -> m.copy(temps = v) },
        card(R.string.monitor_show_power, Glyph.Battery, s.power, "power watts battery drain", en = "Power card") { m, v -> m.copy(power = v) },
        card(R.string.monitor_show_memory, Glyph.Memory, s.memory, "memory ram swap pressure", en = "Memory card") { m, v -> m.copy(memory = v) },
        toggle(Tx.s(R.string.monitor_show_debug), Glyph.Bug, Palette.Sky, Tx.s(R.string.monitor_show_debug_help), s.debug, en = "Monitor's own cost") { v -> set { it.copy(debug = v) } }
            .copy(keywords = "debug cost cpu self check middle button broadcast"),
    ))
}
