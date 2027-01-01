package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/*
 * The picture Stats saves: a sheet of its own, the same size from every screen, without a button on it. It is laid out
 * beside the page for the few frames it takes and never shown.
 */

private const val WIDE = 1920
private const val HIGH = 1080

/** The longest the sheet waits for its pictures, in milliseconds. */
private const val PATIENCE = 4000L

/** Lays the sheet out for [scene] and hands its picture to [done] once its [arts] are [ready]; null when it could not be taken. */
@Composable
internal fun StatsSheet(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>, ready: Boolean, done: (Bitmap?) -> Unit) {
    val layer = rememberGraphicsLayer()
    val there by rememberUpdatedState(ready)
    LaunchedEffect(Unit) {
        withTimeoutOrNull(PATIENCE) { snapshotFlow { there }.first { it } }
        repeat(3) { withFrameNanos { } }
        // No GIF is ever on this sheet, so not through picture() (MovingPictures.kt).
        done(runCatching { layer.toImageBitmap().asAndroidBitmap() }.onFailure { android.util.Log.w("Tandem", "stats picture", it) }.getOrNull())
    }
    CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
        Box(
            Modifier.clearAndSetSemantics { }.layout { m, _ ->
                val p = m.measure(Constraints.fixed(WIDE, HIGH))
                layout(0, 0) { p.place(0, 0) }
            }.drawWithContent { layer.record(size = IntSize(WIDE, HIGH)) { this@drawWithContent.drawContent() } },
        ) { Sheet(scene, inks, arts) }
    }
}

@Composable
private fun Sheet(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>) {
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val base = LocalTextStyle.current
    Box(Modifier.fillMaxSize().clipToBounds().background(deep)) { StatsSky(leadOf(scene, inks), Modifier.fillMaxSize(), side = false, bare = { x, y -> y < 0.22f && (x < 0.36f || x > 0.68f) }) }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) {
                Text(scene.title, color = Palette.Text, fontSize = 38.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (scene.dates.isNotEmpty() && scene.dates != scene.title) Text(scene.dates, color = Palette.Muted, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(scene.figure, color = StatsInks.words(Palette.Mint), fontSize = 38.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black, maxLines = 1)
                Text(scene.line, color = Palette.Text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                scene.change?.let { Text(it, color = Palette.Muted, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        StatsPicture(scene, inks, arts, small = false, Land(44.dp, 44.dp, 80.dp, 56.dp), Modifier.fillMaxWidth().weight(1f), sheet = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                for (h in scene.hills.take(4)) Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.size(10.dp).background(inks[h.key] ?: h.color ?: Palette.Muted, CircleShape))
                    Text(h.name, Modifier.weight(1f, fill = false), color = Palette.Text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = base.forNames())
                    Text(h.value, color = Palette.Muted, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Text("Tandem", color = Palette.Muted, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black) // tx-ok: the app's name
        }
    }
}
