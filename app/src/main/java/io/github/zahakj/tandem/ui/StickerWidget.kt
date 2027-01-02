package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtUpload
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A sticker on the home: a cut-out picture (or one of Tandem's drawings) straight on the wallpaper, with no tile under it. */
internal object Stickers {
    const val ID = "sticker"
    /** Option: the uploaded picture's file. It goes before the drawing while the file is there. */
    const val FILE = "file"
    const val SHAPE = "shape"
    const val TILT = "tilt"

    /** The drawings to begin with, each with its own colour. */
    val drawings = listOf(
        "star" to R.string.bottom_shape_star, "heart" to R.string.bottom_shape_heart, "flower" to R.string.bottom_shape_flower,
        "leaf" to R.string.bottom_shape_leaf, "cloud" to R.string.bottom_shape_cloud, "pip" to R.string.bottom_shape_pip,
    )
    val tilts = listOf("left" to R.string.widgets_sticker_tilt_left, "none" to R.string.widgets_sticker_tilt_none, "right" to R.string.widgets_sticker_tilt_right)

    fun degrees(tilt: String): Float = when (tilt) { "left" -> -12f; "right" -> 12f; else -> 0f }

    fun color(shape: String): Color = when (shape) {
        "heart" -> Palette.Peach
        "flower" -> Palette.Lavender
        "leaf" -> Palette.Mint
        "cloud" -> Palette.Sky
        else -> Palette.Butter
    }

    val kind = WidgetKind(
        ID, R.string.bottom_make_sticker, R.string.widgets_sticker_blurb, "★", Palette.Butter,
        listOf(WidgetSize.Small, WidgetSize.Medium, WidgetSize.Wide, WidgetSize.Tall), WidgetSize.Small,
        options = listOf(
            WidgetOption(TILT, R.string.widgets_sticker_tilt, tilts, "none"),
        ),
        actions = { w ->
            buildList {
                add(WidgetAction(Tx.s(R.string.widgets_sticker_choose), color = Palette.Butter) { choose(w.id) })
                if (w.options[FILE] != null) add(WidgetAction(Tx.s(R.string.widgets_sticker_use_drawing), color = Palette.Lavender) { Widgets.dropOption(w.id, FILE) })
            }
        },
        content = { s, m -> StickerWidget(s, m) },
        // Its drawings are its styles: picked as pictures, like any widget's.
        styles = drawings.map { (id, name) -> WidgetStyle(id, name, tint = false) },
        styleKey = SHAPE,
    )

    /** The picture browser, then the picture checked, scaled down and copied like a tile's own (AnimatedArt.import). */
    private fun choose(id: String) = PictureAsk.choose(Tx.s(R.string.widgets_sticker_choose)) { uri ->
        CoroutineScope(Dispatchers.Main).launch {
            val r = withContext(Dispatchers.IO) { AnimatedArt.import(Tx.context, uri, ID, "icon") }
            val file = r.file
            if (file != null) { Widgets.setOption(id, FILE, file.path); return@launch }
            Sounds.error()
            Toasts.show(
                Tx.s(when (r.problem) {
                    ArtUpload.Problem.TooBig -> R.string.grid_design_upload_too_big
                    ArtUpload.Problem.TooLarge -> R.string.grid_design_upload_too_large
                    ArtUpload.Problem.NotAPicture -> R.string.grid_design_upload_not_picture
                    else -> R.string.grid_design_picture_failed
                }),
                5000,
            )
        }
    }
}

/** A sticker's picture and nothing else. A makes it hop. */
@Composable
private fun StickerWidget(s: WidgetScope, m: Modifier) {
    val hop = remember { Animatable(0f) }
    var hops by remember { mutableIntStateOf(0) }
    LaunchedEffect(hops) {
        if (hops == 0) return@LaunchedEffect
        hop.snapTo(0f)
        hop.animateTo(1f, tween(140)); hop.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
    }
    val path = s.widget.options[Stickers.FILE]
    // Looked for off the main thread: a card that was taken out leaves the drawing.
    val there by produceState<Boolean?>(null, path) { value = path != null && withContext(Dispatchers.IO) { File(path).isFile } }
    val tilt = Stickers.degrees(s.opt(Stickers.TILT))
    WidgetCard(s, m, surface = false, bare = true, onClick = { hops++ }) { _, _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = min(maxWidth, maxHeight)
            val large = max(maxWidth, maxHeight)
            Box(
                // Turned, its corners stay inside: a little smaller then.
                Modifier.fillMaxSize().padding(side * (if (tilt == 0f) 0.04f else 0.1f))
                    // Smaller as it goes up: the card clips what leaves it, and its ring lies over its edge.
                    .graphicsLayer {
                        val s = 1f - hop.value * 0.14f
                        rotationZ = tilt; scaleX = s; scaleY = s; translationY = -hop.value * side.toPx() * 0.06f
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    path == null || there == false -> Drawing(s.style, side * 0.8f)
                    there == true -> Picture(File(path), large)
                }
            }
        }
    }
}

@Composable
private fun Picture(file: File, size: Dp) {
    if (remember(file.path) { AnimatedArt.isAnimated(file) }) AnimatedTileArt(file, Color.Transparent, size, whole = true)
    else AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
}

@Composable
private fun Drawing(shape: String, side: Dp) {
    val color = Stickers.color(shape)
    if (shape == "pip") Pip(side) else Canvas(Modifier.size(side)) { sticker(shape, color, Offset.Zero, size.minDimension) }
}
