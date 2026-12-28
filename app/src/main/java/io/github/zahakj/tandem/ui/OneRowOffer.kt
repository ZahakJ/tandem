package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay

/**
 * One row from before Showcase stays as it was. The first time its owner is on one row (or zooms to it), Showcase is
 * offered: B or Keep mine leaves everything alone. Either answer is the last; Tandem closing without one is none.
 */
internal object RowOffer {
    var open by mutableStateOf(false)
        private set

    /** Whether to ask someone with these settings. */
    fun due(s: Settings): Boolean = s.welcomeDone && !s.rowOffered && due(s.look)

    private fun due(l: Look) = l.oneRow == null && l.homeLayout == "grid" && l.gridRows == 1 && l.gridScroll != "vertical"

    fun show() {
        FocusMemory.forget(ROUTE)
        open = true
    }

    fun close(take: Boolean) {
        Store.updateSettings { it.copy(rowOffered = true) }
        if (take) updateLook { it.copy(oneRow = OneRow.SHOWCASE) }
        open = false
        Nav.focusTick++
    }

    const val ROUTE = "rowoffer"
}

@Composable
fun RowOfferOverlay() {
    // Never over Make it yours, where one row is only being tried and its look is chosen anyway.
    // Read field by field: any other setting changing composes nothing here.
    val look = Store.settings.look
    val wanted = !Store.settings.rowOffered && look.gridRows == 1 && look.oneRow == null && Store.settings.welcomeDone
    val ready = wanted && Libraries.all != null && Nav.route == Route.Home && !Nav.overlayOpen && !LayoutSwitch.open && !Studio.open && IconGrid.moving == null &&
        IconGrid.menu == null && IconGrid.openFolder == null && FolderPopup.route == null && !StartMenu.open
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // After the row has come to rest, and after What's new has had its turn.
        delay(1600)
        if (RowOffer.due(Store.allSettings)) RowOffer.show()
    }
    InterceptButtons(RowOffer.open) { true }
    OverlayPanel(RowOffer.open, onClose = { RowOffer.close(take = false) }) {
        HintsBelow.Show(ownsA = true) {
            ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
            ButtonHint("B", Tx.s(R.string.look_row_offer_keep), Palette.Lavender)
        }
        val now = Store.allSettings.look
        val target = rememberFocusTarget(RowOffer.ROUTE, listOf("keep", "try"))
        PanelSurface(Modifier.width(600.dp), buttons = {
            ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
            ButtonHint("B", Tx.s(R.string.look_row_offer_keep), Palette.Lavender)
        }) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Tx.s(R.string.look_row_offer_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Tx.s(R.string.look_row_offer_text), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // A little smaller on a small screen, so its buttons have their room.
                Row(Modifier.fillMaxWidth(if (oneNarrow) 0.76f else 1f).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for ((row, name) in listOf(OneRow.CLASSIC to R.string.look_row_classic, OneRow.SHOWCASE to R.string.look_row_showcase)) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(Radius.M))) { OneRowPicture(row, now, other = false) }
                            Text(Tx.s(name), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1)
                        }
                    }
                }
                RowButtons(Modifier.padding(top = 8.dp)) {
                    // It opens on Keep, so a stray A changes nothing.
                    PillButton(Tx.s(R.string.look_row_offer_keep), Palette.Lavender, Modifier.takesFocus(RowOffer.ROUTE, "keep", target == "keep")) { RowOffer.close(take = false) }
                    PillButton(Tx.s(R.string.look_row_offer_try), Palette.Mint, Modifier.takesFocus(RowOffer.ROUTE, "try", target == "try")) { RowOffer.close(take = true) }
                }
            }
        }
    }
}
