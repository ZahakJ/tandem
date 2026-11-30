package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RadioGlance
import io.github.zahakj.tandem.RadioLinks
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.WifiText

/*
 * Wi-Fi and Bluetooth at a glance, in the status pills on both screens (Spotlight's on the bottom, the top bar's):
 * lit and in colour when connected (Wi-Fi's arcs showing its signal, Bluetooth with a dot and the battery of a
 * connected controller or headphones), grey when on with nothing connected; Wi-Fi off shows crossed out and
 * Bluetooth off not at all. Read from RadioLinks, which Android keeps up to date: drawing these costs nothing more.
 */

/** The colour of a radio that is connected. */
internal val linkedInk: Color @Composable get() = Palette.Mint

@Composable
fun RadioStatusIcons(size: Dp = 18.dp, modifier: Modifier = Modifier, gap: Dp = 8.dp) {
    val wifi = RadioGlance.wifi(RadioLinks.wifiOn, RadioLinks.wifiLinked)
    val links = RadioLinks.btLinks
    val bt = RadioGlance.bt(RadioLinks.btOn, links)
    val idle = Palette.Muted
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        when (wifi) {
            RadioGlance.State.Linked -> WifiFan(WifiText.bars(RadioLinks.wifiRssi).takeIf { it > 0 } ?: 4, linkedInk, Modifier.size(size))
            RadioGlance.State.Idle -> WifiFan(4, idle.copy(alpha = 0.75f), Modifier.size(size))
            RadioGlance.State.Off -> Box(Modifier.size(size)) { GlyphIcon(Glyph.WifiOff, idle.copy(alpha = 0.6f)) }
        }
        if (bt != RadioGlance.State.Off) {
            val on = bt == RadioGlance.State.Linked
            Box(Modifier.size(size)) {
                GlyphIcon(Glyph.Bluetooth, if (on) linkedInk else idle.copy(alpha = 0.75f))
                // A device connected: a dot at the corner, ringed in the pill's colour so it reads on the glyph.
                if (on) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = size * 0.12f, y = -size * 0.04f).size(size * 0.38f)
                            .background(linkedInk, CircleShape).border(size * 0.08f, Palette.Card, CircleShape),
                    )
                }
            }
            // The battery of a connected controller or headphones, with what it is, so it never reads as the
            // handheld's own.
            if (on) RadioGlance.btLowest(links)?.let { dev ->
                val level = dev.battery ?: return@let
                val ink = if (level <= 20) Palette.Peach else linkedInk
                Row(Modifier.offset(x = -(gap / 2)), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(size * 0.8f)) { GlyphIcon(kindGlyph(dev.kind), ink) }
                    Text(Tx.s(R.string.common_percent, level), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
                }
            }
        }
    }
}
