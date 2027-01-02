package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Region
import io.github.zahakj.tandem.data.shownStatus

/*
 * The Case view of a folder: a carrying case lined with foam, each game sitting in its own cut-out as the real thing
 * for its system (a Switch card, a Game Boy cartridge, an N64 cartridge, a disc in its tray: CartBodies.kt) with its
 * cover as the label. The highlighted one lifts out of the foam and catches the light. A folder inside gets a strip of
 * label tape and its own rows.
 */

@Composable
fun CartCaseView(
    route: String,
    sections: List<ShelfSection>,
    target: String?,
    onFocus: (GridItem) -> Unit,
    onOpen: (GridItem) -> Unit,
    onLong: (GridItem) -> Unit,
) {
    val grid = rememberLazyGridState()
    androidx.compose.runtime.DisposableEffect(Unit) { CaseShells.hold(); onDispose { CaseShells.release() } }
    // Every cell's colour looked up in one background pass as the case opens, not one start per cartridge.
    val ctx = LocalContext.current
    remember(sections) { CoverColors.warm(ctx, sections.flatMap { s -> s.items.mapNotNull { it.game } }); Unit }
    // Every cell's index in the grid (section tapes take a row each), for keeping the highlighted one in view.
    val index = remember(sections) {
        val m = HashMap<String, Int>()
        var i = 0
        for (s in sections) { if (sections.size > 1) i++; for (it in s.items) m[it.key] = i++ }
        m
    }
    val region = io.github.zahakj.tandem.data.ScrapeConfig.settings.regionPref
    KeepInView(grid, target?.let { index[it] } ?: -1)
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp).caseShell()) {
        // Seven tall cartridges across, or five wide ones, sized for the shape most of the folder's games come in.
        val wide = remember(sections) {
            val kinds = sections.flatMap { s -> s.items.mapNotNull { it.game?.let { g -> CartLook.of(g, region).kind } } }
            kinds.count { it.aspect > 1.2f } * 2 > kinds.size
        }
        val cell = ((maxWidth - 44.dp - 14.dp * (if (wide) 4 else 6)) / (if (wide) 5 else 7)).coerceAtLeast(80.dp)
        LazyVerticalGrid(
            GridCells.Adaptive(cell),
            Modifier.fillMaxSize().fadingEdges(grid),
            state = grid,
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = FocusRoom),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (s in sections) {
                if (sections.size > 1) item(key = "tape:" + s.key, span = { GridItemSpan(maxLineSpan) }) { Tape(s.title, s.items.size) }
                items(s.items, key = { it.key }) { item -> Slot(route, item, region, item.key == target, if (wide) 1.35f else 0.82f, onFocus, onOpen, onLong) }
            }
        }
    }
}

/**
 * The case: a hard shell rim around grey egg-crate foam, drawn once into a picture per size and then just shown. The
 * picture (some two thousand shaded dimples, drawn in software) was made on the main thread in the frame the Case view
 * opened, every time; now it is made in the background and kept a minute after the view goes ([CaseShells]). Until it
 * is ready, the first time, the same drawing goes straight to the screen.
 */
private fun Modifier.caseShell(): Modifier = clip(RoundedCornerShape(26.dp)).drawWithCache {
    val w = size.width.toInt().coerceAtLeast(1)
    val h = size.height.toInt().coerceAtLeast(1)
    // Read here, so a picture finished in the background replaces the direct drawing.
    CaseShells.made
    val picture = CaseShells.get(w, h, androidx.compose.ui.unit.Density(density, fontScale), layoutDirection)
    if (picture != null) onDrawBehind { drawImage(picture) } else onDrawBehind { drawShell() }
}

/** The shell's drawing, over the whole of this scope. */
private fun DrawScope.drawShell() {
    val rim = 7.dp.toPx()
    val foam = Color(0xFF2B2C31)
    val dimple = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.22f)), radius = 7.dp.toPx())
    val step = 16.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3C3E46), Color(0xFF24252B))))
    drawRoundRect(foam, Offset(rim, rim), Size(size.width - rim * 2, size.height - rim * 2), CornerRadius(20.dp.toPx()))
    var y = rim + step / 2
    var odd = false
    while (y < size.height - rim) {
        var x = rim + (if (odd) step else step / 2)
        while (x < size.width - rim) {
            translateTo(x, y) { drawCircle(dimple, 6.dp.toPx(), Offset.Zero) }
            x += step
        }
        y += step * 0.87f
        odd = !odd
    }
    // The rim's light edge and the foam's shade under it.
    drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(1f, 1f), Size(size.width - 2f, size.height - 2f), CornerRadius(26.dp.toPx()), style = Stroke(1.5f))
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.4f), Color.Transparent), startY = rim, endY = rim + 22.dp.toPx()))
}

/**
 * The shell's picture for the size the Case view has, made in the background and kept while a Case view shows and a
 * minute after the last one goes (it is a screen-sized bitmap). Main thread only.
 */
private object CaseShells {
    private data class Key(val w: Int, val h: Int, val density: Float, val fontScale: Float, val dir: androidx.compose.ui.unit.LayoutDirection)

    private var kept: Pair<Key, androidx.compose.ui.graphics.ImageBitmap>? = null
    private var making: Key? = null
    private var users = 0
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val drop = Runnable { kept = null; CartPictures.clear() }

    /** Counts up as each picture is ready. */
    var made by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** The picture for this size, or null while it is being made (its making is started here). */
    fun get(w: Int, h: Int, density: androidx.compose.ui.unit.Density, dir: androidx.compose.ui.unit.LayoutDirection): androidx.compose.ui.graphics.ImageBitmap? {
        val key = Key(w, h, density.density, density.fontScale, dir)
        kept?.let { (k, picture) -> if (k == key) return picture }
        if (making == key) return null
        making = key
        var picture: androidx.compose.ui.graphics.ImageBitmap? = null
        inBackground({
            val bitmap = androidx.compose.ui.graphics.ImageBitmap(w, h)
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(density, dir, androidx.compose.ui.graphics.Canvas(bitmap), Size(w.toFloat(), h.toFloat())) { drawShell() }
            picture = bitmap
        }) {
            if (making == key) making = null
            val done = picture
            if (done != null) {
                kept = key to done
                if (users == 0) { main.removeCallbacks(drop); main.postDelayed(drop, 60_000) }
                made++
            }
        }
        return null
    }

    fun hold() { users++; main.removeCallbacks(drop) }

    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) { main.removeCallbacks(drop); main.postDelayed(drop, 60_000) }
    }
}

private inline fun DrawScope.translateTo(x: Float, y: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(x, y); block(); drawContext.transform.translate(-x, -y)
}

/** A strip of label-maker tape naming a folder inside, stuck on a little crooked. */
@Composable
private fun Tape(title: String, count: Int) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.rotate(-1.5f).clip(RoundedCornerShape(2.dp)).background(Color(0xFFF1EBDD)).padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            Text(
                title.uppercase() + "  ·  $count", style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                color = Color(0xFF1C1C1C), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A cut-out in the foam with a game sitting in it; anything else sits in its cut-out as a small tile. */
@Composable
private fun Slot(route: String, item: GridItem, region: Region, wanted: Boolean, aspect: Float, onFocus: (GridItem) -> Unit, onOpen: (GridItem) -> Unit, onLong: (GridItem) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val press = remember { TilePress() }
    val me = remember { Any() }
    val raised = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.toPx() }
    val liftState = animateFloatAsState(if (staysLit(rememberLit(me, focused))) 1f else 0f, Motion.lift(), label = "cart-lift")
    val sink = press.sink()
    // A glint that sweeps across the label once each time it is picked up.
    val glint = remember { Animatable(0f) }
    LaunchedEffect(focused) { if (focused) { glint.snapTo(0f); glint.animateTo(1f, tween(650)) } else glint.snapTo(1f) }
    val game = item.game
    val look = remember(game?.key, region) { game?.let { CartLook.of(it, region) } }
    Box(
        Modifier.fillMaxWidth().aspectRatio(aspect)
            .takesFocus(route, item.key, wanted)
            .liftOrigin(0.1f, lit = me, seen = { it.translate(0f, -raised) })
            .touchEntry()
            .onFocusChanged { if (it.isFocused) { onFocus(item); Sounds.landed() } else press.pressed = false }
            .focusable(interactionSource = interaction)
            .onKeyEvent { e -> tileKey(e, press, { onOpen(item) }, { onLong(item) }) }
            .pointerInput(item.key) { detectTapGestures(onTap = { onOpen(item); Sounds.select() }) },
        contentAlignment = Alignment.Center,
    ) {
        // Sits in a cut-out of its own shape, a little bigger than it and shaded deep inside.
        Box(Modifier.fillMaxSize(0.84f), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(look?.kind?.aspect ?: 1f)) {
                val sit = Modifier.matchParentSize().graphicsLayer {
                    val lift = liftState.value
                    translationY = -16.dp.toPx() * lift * (1f - 0.35f * sink.value)
                    scaleX = (1f + 0.14f * lift) * dip(sink.value); scaleY = scaleX
                    rotationX = 8f * lift
                }
                if (game == null || look == null) {
                    Box(
                        Modifier.matchParentSize().graphicsLayer { scaleX = 1.07f; scaleY = 1.05f }.clip(RoundedCornerShape(9.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF0E0E11), Color(0xFF1A1B1F), Color(0xFF23242A)))),
                    )
                    Box(sit.clip(RoundedCornerShape(12.dp))) { TileArtView(item.art, 96.dp) }
                } else {
                    Box(Modifier.matchParentSize().cartLayer(look, CartLayer.Hole))
                    // Its shadow falls further down as it is lifted.
                    Box(
                        Modifier.matchParentSize().graphicsLayer {
                            val lift = liftState.value
                            alpha = lift; translationY = 6.dp.toPx() * lift
                            scaleX = 1f + 0.12f * lift; scaleY = scaleX
                        }.cartLayer(look, CartLayer.Shadow),
                    )
                    Box(sit) { Cart(game, look, { glint.value }, { liftState.value }) }
                }
            }
        }
    }
}

/** A cartridge (or a card, or a disc in its tray) for [game], its cover on the label. */
@Composable
private fun Cart(game: Game, look: CartLook, glint: () -> Float, lift: () -> Float) {
    val ctx = LocalContext.current
    val box = remember(game.key, game.meta.box, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.box(game) }
    val tint = CoverColors.of(ctx, game)
    val status = game.meta.shownStatus
    val kind = look.kind
    Box(Modifier.aspectRatio(kind.aspect)) {
        Box(Modifier.fillMaxSize().cartLayer(look, CartLayer.Body))
        // The label, where the real one sits and in its shape; its coloured strip on top, when the real one has one.
        val l = kind.label
        Box(Modifier.fillMaxSize().insetBy(l[0], l[1], l[2], l[3]).clip(LabelShapes.of(kind)).background(if (kind.head > 0f) Color(kind.strip) else tint ?: Palette.CardHigh)) {
            Box(Modifier.fillMaxSize().insetBy(0f, kind.head, 0f, 0f).background(tint ?: Palette.CardHigh)) {
                if (box != null) Box(Modifier.wideCrop(wideCover(game, kind))) { GameCover(game, 60.dp, wraps = true) }
                else LabelName(game, tint ?: Palette.CardHigh)
            }
            Canvas(Modifier.fillMaxSize()) {
                val g = glint()
                if (g <= 0f || g >= 1f) return@Canvas
                val x = size.width * (g * 1.8f - 0.4f)
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent), Offset(x - size.width * 0.3f, 0f), Offset(x, size.height)))
            }
        }
        if (hasOver(kind)) Box(Modifier.fillMaxSize().cartLayer(look, CartLayer.Over))
        // On the label's corners, so they never hang off a shape that has none.
        Box(if (kind.disc) Modifier.fillMaxSize() else if (kind.round) Modifier.fillMaxSize().insetBy(0.12f, 0.1f, 0.12f, 0.12f) else Modifier.fillMaxSize().insetBy(l[0], l[1], l[2], l[3])) {
            PcGameMark(game)
            if (status != null) Box(
                Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).graphicsLayer { alpha = 0.75f + 0.25f * lift() }.clip(CircleShape).background(status.color),
                contentAlignment = Alignment.Center,
            ) { Text(status.mark, style = MaterialTheme.typography.labelSmall, color = Palette.NightDeep, maxLines = 1) }
        }
    }
}

/** A game with no picture has its name on the label, clear of the marks in the corners; none on a label too small for words. */
@Composable
private fun LabelName(game: Game, ground: Color) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth < 44.dp || maxHeight < 30.dp) return@BoxWithConstraints
    val lines = if (maxHeight * 0.7f > 25.dp) 2 else 1
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.7f).padding(horizontal = 6.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
        ShrinkText(nameOf(game), MaterialTheme.typography.labelMedium.forNames(), maxLines = lines, minScale = 0.64f, color = readableOn(ground), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/**
 * For a wide label and a game with nothing but its box to put on it: the box's own width over height, else null. The
 * box fills the label across and is cropped ([wideCrop]) rather than shown whole and tiny between blurred sides.
 */
@Composable
private fun wideCover(game: Game, kind: CartKind): Float? {
    val l = kind.label
    val aspect = kind.aspect * (1f - l[0] - l[2]) / ((1f - l[1] - l[3]) * (1f - kind.head))
    val arts = if (aspect > 1.3f) CoverArts.of(LocalContext.current, game) else null
    if (arts == null || arts.any { !it.source.boxLike }) return null
    return CoverArts.shapeOf(arts)?.let { it.width.toFloat() / it.height }?.takeIf { it < aspect }
}

/** Lays the content out as wide as this and [shape] in proportion, hanging out below: its top, where a title is, shows. */
private fun Modifier.wideCrop(shape: Float?): Modifier = if (shape == null) this else layout { m, c ->
    val tall = (c.maxWidth / shape).toInt().coerceAtLeast(c.maxHeight)
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, tall))
    layout(c.maxWidth, c.maxHeight) { p.place(0, -((tall - c.maxHeight) * 0.07f).toInt()) }
}

/** Each kind's label shape. */
private object LabelShapes {
    private val made = CartKind.entries.map { k -> GenericShape { size, _ -> addPath(labelOutline(k, size)) } }
    fun of(kind: CartKind) = made[kind.ordinal]
}

private enum class CartLayer { Hole, Shadow, Body, Over }

/** How far a cut-out reaches past the cartridge in it. */
private val HoleGap = 3.dp

/**
 * One layer of [look]'s drawing, from its picture ([CartPictures]); until that is ready, the first time a kind shows at
 * a size, drawn straight to the screen.
 */
private fun Modifier.cartLayer(look: CartLook, layer: CartLayer): Modifier = drawWithCache {
    val w = size.width.toInt()
    val h = size.height.toInt()
    // Read here, so a picture finished in the background replaces the direct drawing.
    CartPictures.made
    val gap = HoleGap.toPx()
    val set = if (w > 0 && h > 0) CartPictures.get(look, w, h, gap) else null
    if (set != null) {
        val picture = when (layer) { CartLayer.Hole -> set.hole; CartLayer.Shadow -> set.shadow; CartLayer.Body -> set.body; CartLayer.Over -> set.over }
        val at = IntOffset(-set.pad, -set.pad)
        val full = IntSize(w + set.pad * 2, h + set.pad * 2)
        onDrawBehind { if (picture != null) drawImage(picture, dstOffset = at, dstSize = full) }
    } else onDrawBehind {
        when (layer) {
            CartLayer.Hole -> cartHole(look.kind, gap)
            CartLayer.Body -> cartBody(look)
            CartLayer.Over -> cartOver(look)
            CartLayer.Shadow -> cartShadow(look.kind, gap)
        }
    }
}

/** What a lifted cartridge throws on the foam: its own outline, softened. */
private fun DrawScope.cartShadow(kind: CartKind, gap: Float) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(190, 0, 0, 0)
        maskFilter = android.graphics.BlurMaskFilter(gap * 1.6f, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    drawContext.canvas.nativeCanvas.drawPath(cartOutline(kind, size).asAndroidPath(), paint)
}

/**
 * The drawn cartridges, one set of pictures for each look and size: a folder has dozens of games and a look or two, and
 * a body's ridges and grooves are far too much to draw again for each game in every frame of a scroll. Made in the
 * background, let go with the case itself ([CaseShells]). Main thread only.
 */
private object CartPictures {
    class Set(val pad: Int, val hole: ImageBitmap, val shadow: ImageBitmap, val body: ImageBitmap, val over: ImageBitmap?) {
        val bytes: Int get() = listOfNotNull(hole, shadow, body, over).sumOf { it.width * it.height * 4 }
    }

    private data class Key(val look: CartLook, val w: Int, val h: Int)

    private val kept = object : android.util.LruCache<Key, Set>(24 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Set) = value.bytes
    }
    private val making = HashSet<Key>()

    /** Counts up as each set is ready. */
    var made by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun get(look: CartLook, w: Int, h: Int, gap: Float): Set? {
        val key = Key(look, w, h)
        kept.get(key)?.let { return it }
        if (!making.add(key)) return null
        var set: Set? = null
        inBackground({ set = make(look, w, h, gap) }) {
            making -= key
            set?.let { kept.put(key, it); made++ }
        }
        return null
    }

    fun clear() = kept.evictAll()

    private fun make(look: CartLook, w: Int, h: Int, gap: Float): Set {
        val pad = kotlin.math.ceil(gap * 2.5f).toInt()
        fun draw(block: DrawScope.() -> Unit): ImageBitmap {
            val bitmap = ImageBitmap(w + pad * 2, h + pad * 2)
            val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
            canvas.translate(pad.toFloat(), pad.toFloat())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat()), block)
            return bitmap
        }
        // Soft, so a quarter of the size is plenty.
        val shadow = ImageBitmap((w + pad * 2) / 4 + 1, (h + pad * 2) / 4 + 1).also { b ->
            val c = androidx.compose.ui.graphics.Canvas(b)
            c.scale(b.width / (w + pad * 2f), b.height / (h + pad * 2f))
            c.translate(pad.toFloat(), pad.toFloat())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, c, Size(w.toFloat(), h.toFloat())) { cartShadow(look.kind, gap) }
        }
        return Set(pad, draw { cartHole(look.kind, gap) }, shadow, draw { cartBody(look) }, if (hasOver(look.kind)) draw { cartOver(look) } else null)
    }
}

/** Insets the content by fractions of its own size from each side (a label sitting where the real one does). */
private fun Modifier.insetBy(l: Float, t: Float, r: Float, b: Float): Modifier = layout { m, c ->
    val w = c.maxWidth
    val h = c.maxHeight
    val left = (w * l).toInt(); val top = (h * t).toInt()
    val iw = (w - left - (w * r).toInt()).coerceAtLeast(0)
    val ih = (h - top - (h * b).toInt()).coerceAtLeast(0)
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(iw, ih))
    layout(w, h) { p.place(left, top) }
}
