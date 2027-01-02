package io.github.zahakj.tandem.ui.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.AccessWin
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.Palette

/** What the handheld's own access has over Shizuku. Its words have the picture's size: large text is for the words beside it. */
@Composable
internal fun AccessVisual() = CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
        AccessWin.over().forEachIndexed { i, w ->
            Row(Modifier.fillMaxWidth().arrive(i * 2), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                GlyphChip(w.glyph, w.tint.color(), 46.dp)
                Text(Tx.s(w.words), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
