package io.github.zahakj.tandem.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.BatteryShow
import io.github.zahakj.tandem.data.Store

/*
 * The battery and the clock as every screen of Tandem shows them: the top bar, the icon grid's caption strip, the
 * bottom screen's status pill and its Clock, the Start panel, the bottom-screen home, and the companion's top row while
 * a game runs. What shows is Settings › Make it yours ›
 * Battery and Clock.
 */

/** The handheld's battery: how full, and whether it is on the charger. */
data class Charge(val level: Int, val charging: Boolean) {
    val low: Boolean get() = level <= LOW

    companion object {
        /** At this much and under the battery takes the warning colour. */
        const val LOW = 20

        /** A battery for the pictures' tests, in place of the handheld's. */
        internal var sample: Charge? by mutableStateOf(null)

        /** What the system's battery broadcast says; null when it says nothing. */
        fun of(i: Intent?): Charge? {
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: return null
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return null
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            return Charge((level * 100 / scale).coerceIn(0, 100), status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
        }

        /** The system keeps its last battery broadcast, so there is an answer at once. */
        internal fun now(ctx: Context): Charge? = runCatching { of(ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))) }.getOrNull()
    }
}

/**
 * The battery while [on] and this screen is in front: told by the system when it changes, never asked. There from the
 * first frame; null while off, or on a device without one.
 */
@Composable
internal fun rememberCharge(on: Boolean = true): Charge? {
    val ctx = LocalContext.current.applicationContext
    var charge by remember { mutableStateOf(if (on) Charge.now(ctx) else null) }
    WhileShown(ctx, on) {
        if (!on) return@WhileShown { }
        val heard = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { Charge.of(i)?.let { charge = it } }
        }
        Charge.of(ctx.registerReceiver(heard, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))?.let { charge = it }
        ({ ctx.unregisterReceiver(heard) })
    }
    return if (on) Charge.sample ?: charge else null
}

/** The battery as [show] says ([BatteryShow]): the icon filled to its level, the percentage, or both. */
@Composable
internal fun BatteryReadout(
    charge: Charge, show: String, style: TextStyle, modifier: Modifier = Modifier, icon: Dp = 20.dp, ink: Color = Palette.Text, shadow: Shadow? = null, low: Color = Palette.Peach,
) {
    if (show == BatteryShow.OFF) return
    val color = if (charge.low) low else ink
    val said = listOfNotNull(Tx.s(R.string.monitor_battery, charge.level), Tx.s(R.string.widgets_battery_charging).takeIf { charge.charging }).joinToString(", ")
    Row(modifier.clearAndSetSemantics { contentDescription = said }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(icon * 0.2f)) {
        if (show != BatteryShow.PERCENT) BatteryIcon(charge.level, color, Modifier.size(icon), charging = charge.charging, shade = (shadow ?: style.shadow)?.color)
        if (show != BatteryShow.ICON) Text(Tx.s(R.string.common_percent, charge.level), style = if (shadow != null) style.copy(shadow = shadow) else style, color = color, maxLines = 1, softWrap = false)
    }
}

/** The battery on its own, as the settings say, where a clock or a date is beside it already; nothing while it is off. */
@Composable
internal fun OwnBattery(style: TextStyle, modifier: Modifier = Modifier, icon: Dp = 18.dp, ink: Color = Palette.Text) {
    val show = Store.settings.look.batteryShow
    rememberCharge(show != BatteryShow.OFF)?.let { BatteryReadout(it, show, style, modifier, icon, ink) }
}

/** Whether the battery or the clock is switched on at all. */
internal fun statusWanted(battery: Boolean = true, clock: Boolean = true): Boolean =
    Store.settings.look.let { (clock && it.clock != "off") || (battery && it.batteryShow != BatteryShow.OFF) }

/**
 * The battery and the clock, side by side, as the settings say; nothing at all while both are off. [battery]: false
 * where another battery is on the screen already. [clock]: false where there is no room for it, [icon]: the battery's
 * picture alone where there isn't for its words either.
 */
@Composable
internal fun StatusReadout(modifier: Modifier = Modifier, shadow: Shadow? = null, battery: Boolean = true, clock: Boolean = true, icon: Boolean = false, ink: Color = Palette.Text) {
    if (!statusWanted(battery, clock)) return
    val now by rememberMinute()
    val show = Store.settings.look.batteryShow.let { if (icon && it != BatteryShow.OFF) BatteryShow.ICON else it }
    StatusRow(now, rememberCharge(battery && show != BatteryShow.OFF), show, clock, ink, shadow, modifier)
}

@Composable
private fun StatusRow(now: java.util.Date, charge: Charge?, show: String, clock: Boolean, ink: Color, shadow: Shadow?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        charge?.let { BatteryReadout(it, show, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), ink = ink, shadow = shadow) }
        if (clock) Clock.format(now)?.let { Text(it, style = MaterialTheme.typography.titleLarge.copy(shadow = shadow), color = ink, maxLines = 1, softWrap = false) }
    }
}

/** The battery and the clock, whole in the room there is where the library has only this screen: a little smaller first, then the clock alone. */
@Composable
internal fun StatusThatFits(modifier: Modifier = Modifier, shadow: Shadow? = null, ink: Color = Palette.Text) {
    if (!ScreenRoles.alone) return StatusReadout(modifier, shadow = shadow, ink = ink)
    if (!statusWanted(battery = true, clock = true)) return
    val d = LocalDensity.current
    // Read once for the three of them.
    val now by rememberMinute()
    val show = Store.settings.look.batteryShow
    val charge = rememberCharge(show != BatteryShow.OFF)
    @Composable fun at(by: Float, battery: Boolean) = CompositionLocalProvider(LocalDensity provides Density(d.density * by, d.fontScale)) { StatusRow(now, charge.takeIf { battery }, show, true, ink, shadow) }
    FirstThatFits(modifier, { at(1f, true) }, { at(0.8f, true) }, { at(0.8f, false) })
}

/** The first of [choices] that fits the width there is, whole; when none does, the last, in the room there is. */
@Composable
internal fun FirstThatFits(modifier: Modifier = Modifier, vararg choices: @Composable () -> Unit) {
    Layout(content = { for (c in choices) Box { c() } }, modifier = modifier) { all, c ->
        val fits = (all.dropLast(1).firstOrNull { it.maxIntrinsicWidth(c.maxHeight) <= c.maxWidth } ?: all.lastOrNull())?.measure(c.copy(minWidth = 0, minHeight = 0))
        layout((fits?.width ?: 0).coerceIn(c.minWidth, c.maxWidth), (fits?.height ?: 0).coerceIn(c.minHeight, c.maxHeight)) { fits?.placeRelative(0, 0) }
    }
}

/**
 * The picture for Battery and for Clock: the home above, the companion below, each with its readout where it really
 * is. A small picture is the corner of the home with the one the row is about ([clocks]: the clock), large.
 */
@Composable
internal fun StatusScene(clock: String, battery: String, clocks: Boolean) {
    val time = remember(clock) { Clock.format(SampleTime.date, clock) }
    // Plainly part full: at 100 the icon would read as a plain box.
    val charge = Charge(64, false)
    val layout = Store.settings.look.homeLayout
    @Composable
    fun Readout(small: Boolean) {
        val words = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!small || !clocks) BatteryReadout(charge, battery, words, icon = if (small) 26.dp else 18.dp)
            if (time != null && (!small || clocks)) Text(time, style = words.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1, softWrap = false)
        }
    }
    val any = battery != BatteryShow.OFF || time != null
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        if (maxHeight < 100.dp) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.4f }) { LayoutPreview(layout, Modifier.fillMaxSize(), rounded = false) }
            if (if (clocks) time != null else battery != BatteryShow.OFF) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).darkChip().padding(horizontal = 9.dp, vertical = 3.dp)) { Readout(true) }
            return@BoxWithConstraints
        }
        Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1.15f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Palette.Night.copy(alpha = 1f))) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.4f }) { LayoutPreview(layout, Modifier.fillMaxSize(), rounded = false) }
                if (any) ShrinkToFit(Modifier.align(Alignment.TopEnd).padding(5.dp)) { Box(Modifier.darkChip().padding(horizontal = 9.dp, vertical = 4.dp)) { Readout(false) } }
            }
            Box(Modifier.weight(1f).fillMaxWidth(0.8f).clip(RoundedCornerShape(8.dp)).background(Palette.Night.copy(alpha = 1f))) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f }) { SceneArt(SceneGames.list().firstOrNull()) }
                // The companion's tabs, then the readout at the row's other end.
                Row(Modifier.fillMaxWidth().padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.darkChip().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (c in listOf(Palette.Mint, Palette.Muted)) Box(Modifier.size(22.dp, 8.dp).clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.7f)))
                    }
                    // Smaller where the picture is small, never cut.
                    Box(Modifier.weight(1f).padding(start = 6.dp), contentAlignment = Alignment.CenterEnd) {
                        if (any) ShrinkToFit(alignment = Alignment.CenterEnd) { Box(Modifier.darkChip().padding(horizontal = 9.dp, vertical = 4.dp)) { Readout(false) } }
                    }
                }
            }
        }
    }
}
