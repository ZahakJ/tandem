package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.OwnFace
import io.github.zahakj.tandem.bottom.OwnKinds
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnSeg
import io.github.zahakj.tandem.bottom.OwnSticker
import io.github.zahakj.tandem.bottom.OwnValues
import io.github.zahakj.tandem.bottom.PageEdit
import androidx.compose.foundation.verticalScroll
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Whole

/** One thing to change about a piece being made: its name, what it is now, and what A does. */
private class MakerRow(val label: String, val value: String, val glyph: Glyph, val swatch: Color? = null, val act: () -> Unit)

private fun <T> next(all: List<T>, now: T): T = all[(all.indexOf(now) + 1).mod(all.size)]

/** Y in the words editor: the part under the highlight leaves its line; false when the highlight is on no part. */
internal fun makerRemove(): Boolean {
    val key = FocusMemory.get(InGameStudio.ROUTE)?.split(":") ?: return false
    if (key.size != 4 || key[0] != "line" || key[2] != "part") return false
    val i = key[1].toIntOrNull() ?: return false
    val j = key[3].toIntOrNull() ?: return false
    InGameStudio.editOwn { o ->
        val lines = OwnMake.lines(o)
        val segs = lines.getOrNull(i)?.let(OwnMake::segs) ?: return@editOwn o
        OwnMake.words(o, lines.mapIndexed { n, l -> if (n == i) OwnMake.line(segs.filterIndexed { x, _ -> x != j }) else l })
    }
    return true
}

/**
 * The words of a piece as their parts: each line a row of words and values with a gap before, between and after.
 * Left and right pick a part or a gap; A changes the part or puts something in the gap; Y takes the part away.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WordsEditor(route: String, own: OwnPiece, have: Map<String, OwnRead?>, keep: MakerRow, modifier: Modifier) {
    val studio = InGameStudio
    val lines = OwnMake.lines(own)
    val all = (0 until minOf(lines.size + 1, OwnMake.LINES)).map { lines.getOrNull(it)?.let(OwnMake::segs).orEmpty() }
    val keys = all.flatMapIndexed { i, s -> (0..s.size).flatMap { j -> listOfNotNull("line:$i:gap:$j", if (j < s.size) "line:$i:part:$j" else null) } } + "made:size" + "made:keep"
    val target = rememberFocusTarget(route, keys)
    fun set(i: Int, segs: List<OwnSeg>) = studio.editOwn { o -> OwnMake.words(o, (OwnMake.lines(o) + List(OwnMake.LINES) { "" }).take(OwnMake.LINES).mapIndexed { n, l -> if (n == i) OwnMake.line(segs) else l }) }
    // What goes at [j] of line [i]: in place of the part there, or into the gap before it.
    fun ask(i: Int, j: Int, replace: Boolean) {
        val segs = all[i]
        val old = if (replace) segs.getOrNull(j) else null
        fun put(seg: OwnSeg?) = set(i, segs.take(j) + listOfNotNull(seg) + segs.drop(if (replace) j + 1 else j))
        val options = listOf("words" to Tx.s(R.string.bottom_make_type)) + OwnValues.all.filter { have[it] != null }.map { it to ownValueName(it) }
        ChoicePicker.open(SettingRow(Tx.s(R.string.bottom_make_line, i + 1), "", Palette.Mint, Glyph.Text, null, options = options, selected = null, pick = { what ->
            if (what == "words") android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                TextEntry.ask({ Tx.s(R.string.bottom_make_type) }, (old as? OwnSeg.Words)?.text.orEmpty()) { text -> if (text.isNotEmpty()) put(OwnSeg.Words(text)) else if (replace) put(null) }
            }, 350) else put(OwnSeg.Value(what))
        }) {})
    }
    Column(modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = FocusRoomSide, vertical = FocusRoom), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        all.forEachIndexed { i, segs ->
            Text(Tx.s(R.string.bottom_make_line, i + 1), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (j in 0..segs.size) {
                    val gap = "line:$i:gap:$j"
                    // A gap: narrow between parts, wide with its word where the line is empty.
                    FocusCard(
                        Modifier.height(34.dp).then(if (segs.isEmpty()) Modifier else Modifier.width(20.dp)).takesFocus(route, gap, target == gap), glow = Palette.Mint, shape = RoundedCornerShape(9.dp), lifts = false,
                        onFocus = { FocusMemory.remember(route, gap) }, onClick = { ask(i, j, false); Sounds.select() },
                    ) {
                        Row(Modifier.fillMaxHeight().padding(horizontal = if (segs.isEmpty()) 10.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp)) { GlyphIcon(Glyph.Plus, Palette.Mint) }
                            if (segs.isEmpty()) { Spacer(Modifier.width(6.dp)); Text(Tx.s(R.string.bottom_make_add_here), style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                        }
                    }
                    val seg = segs.getOrNull(j) ?: continue
                    val part = "line:$i:part:$j"
                    val value = seg is OwnSeg.Value
                    FocusCard(
                        Modifier.height(34.dp).takesFocus(route, part, target == part), glow = Palette.Mint, shape = RoundedCornerShape(9.dp), lifts = false,
                        onFocus = { FocusMemory.remember(route, part) }, onClick = { ask(i, j, true); Sounds.select() },
                    ) {
                        // A value is a filled chip with its name; words read as typed, spaces shown.
                        Box(Modifier.fillMaxHeight().background(if (value) Palette.Mint.copy(alpha = 0.22f) else Color.Transparent).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text(if (value) ownValueName((seg as OwnSeg.Value).name) else (seg as OwnSeg.Words).text.replace(' ', '\u00B7'), style = MaterialTheme.typography.labelLarge, color = if (value) Palette.Mint else Palette.Text, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val size = MakerRow(Tx.s(R.string.bottom_make_size), Tx.s(listOf(R.string.bottom_make_small, R.string.bottom_make_usual, R.string.bottom_make_large)[OwnMake.size(own)]), Glyph.Text) {
                studio.editOwn { o -> OwnMake.words(o, OwnMake.lines(o), (OwnMake.size(o) + 1) % 3) }
            }
            MakerCard(route, "made:size", target, size, Modifier.weight(1f))
            MakerCard(route, "made:keep", target, keep, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MakerCard(route: String, key: String, target: String?, row: MakerRow, modifier: Modifier) {
    FocusCard(
        modifier.height(52.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(12.dp), lifts = false,
        onFocus = { FocusMemory.remember(route, key) }, onClick = { row.act(); Sounds.select() },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(16.dp)) { GlyphIcon(row.glyph, Palette.Mint) }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(row.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.value.isNotEmpty()) Text(row.value, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            row.swatch?.let { Box(Modifier.size(18.dp).clip(CircleShape).background(it)) }
        }
    }
}

/** A shipped sticker's name. */
private fun shapeName(shape: String): String = Tx.s(when (shape) {
    "heart" -> R.string.bottom_shape_heart; "bolt" -> R.string.bottom_shape_bolt; "moon" -> R.string.bottom_shape_moon
    "flag" -> R.string.bottom_shape_flag; "pip" -> R.string.bottom_shape_pip; "sun" -> R.string.bottom_shape_sun; "cloud" -> R.string.bottom_shape_cloud
    "drop" -> R.string.bottom_shape_drop; "leaf" -> R.string.bottom_shape_leaf; "flame" -> R.string.bottom_shape_flame; "note" -> R.string.bottom_shape_note
    "crown" -> R.string.bottom_shape_crown; "gem" -> R.string.bottom_shape_gem; "spark" -> R.string.bottom_shape_spark; "flower" -> R.string.bottom_shape_flower
    "circle" -> R.string.bottom_shape_circle; "ring" -> R.string.bottom_shape_ring; "square" -> R.string.bottom_shape_square; "triangle" -> R.string.bottom_shape_triangle
    "arrow" -> R.string.bottom_shape_arrow; "check" -> R.string.bottom_shape_check; "cross" -> R.string.bottom_shape_cross; "plus" -> R.string.bottom_shape_plus
    else -> R.string.bottom_shape_star
})

private fun faceName(face: String): String = Tx.s(when (face) { "bar" -> R.string.bottom_make_bar; "stars" -> R.string.bottom_make_stars; "ring" -> R.string.bottom_make_ring; else -> R.string.bottom_make_gauge })

private fun warnName(at: Int?, below: Boolean): String = if (at == null) Tx.s(R.string.bottom_make_never) else Tx.s(if (below) R.string.bottom_make_under else R.string.bottom_make_over, pct(at))

/**
 * Making a piece of one's own, in place of the tabs' content. First what it is: six kinds, each a piece that already
 * works. Then the piece on its page beside what can be changed about it; every change shows at once on both screens
 * and is a draft until X.
 */
@Composable
internal fun ColumnScope.MakerView(route: String) {
    val studio = InGameStudio
    val whole = remember(studio.worn, BottomStore.revision) { Whole.of(studio.worn) }
    val env = drawnEnv(whole, studio.page)
    val t = env.look.t
    if (studio.maker == "kinds") {
        val m = OwnMake
        fun own(id: String) = OwnPiece(id = id)
        // What each kind starts as, drawn as itself.
        val kinds = remember {
            listOf(
                Triple("picture", R.string.bottom_piece_picture, null as OwnPiece?), Triple("words", R.string.bottom_make_words, m.words(own("k-words"), listOf("{game}", "{run}"))),
                Triple("dial", R.string.bottom_make_dial, m.face(own("k-dial"), OwnFace())), Triple("bar", R.string.bottom_make_bar, m.face(own("k-bar"), OwnFace(face = "bar", steps = 8, colour = "sky"))),
                Triple("sticker", R.string.bottom_make_sticker, null), Triple("group", R.string.bottom_make_group, null),
            )
        }
        // A group as an example: a clock, the battery under it and a sticker beside them.
        val group = remember {
            val clock = PageEdit.offers.first { it.id == "clock" }
            val battery = PageEdit.offers.first { it.id == "battery" }
            listOf(
                Piece("a", clock.kind, 0, 0, clock.w, clock.h, clock.style), Piece("b", battery.kind, 0, clock.h, battery.w, battery.h, battery.style),
                m.sticker(Piece("c", Kinds.STICKER, battery.w, clock.h), OwnSticker("star", "butter", 15)),
            )
        }
        val keys = kinds.indices.map { "make:$it" }
        val target = rememberFocusTarget(route, keys)
        Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text(Tx.s(R.string.bottom_make), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            Spacer(Modifier.width(12.dp))
            Text(Tx.s(if (target == "make:5") R.string.bottom_group_tick else R.string.bottom_make_sub), Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = FocusRoomSide, vertical = FocusRoom), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            kinds.forEachIndexed { i, (what, title, sample) ->
                val key = "make:$i"
                FocusCard(
                    Modifier.weight(1f).fillMaxHeight(0.82f).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), lifts = false,
                    onFocus = { FocusMemory.remember(route, key) },
                    onClick = {
                        if (what == "group") { if (studio.startTicking()) Sounds.confirm() else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_group_none)) } }
                        else if (studio.make(what)) Sounds.confirm()
                        else { Sounds.error(); Toasts.show(Tx.s(if (what == "sticker") R.string.bottom_make_stickers_full else R.string.bottom_ingame_page_full)) }
                    },
                ) {
                    Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(t.background), contentAlignment = Alignment.Center) {
                            when {
                                sample != null -> PieceThumb(Piece("kind", m.kindId(sample.id), 0, 0, 2, if (what == "dial") 2 else 1), env, Modifier.fillMaxSize().padding(6.dp), own = sample)
                                what == "sticker" -> Canvas(Modifier.fillMaxWidth(0.6f).aspectRatio(1f)) { sticker("star", t.butter, Offset.Zero, size.minDimension) }
                                what == "group" -> GroupThumb(group, env, Modifier.fillMaxSize().padding(8.dp))
                                // A picture as an example: an evening sky, the sun and two hills.
                                else -> Canvas(Modifier.fillMaxWidth(0.78f).aspectRatio(1.25f).clip(RoundedCornerShape(8.dp))) {
                                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF35518F), Color(0xFFF2B48A))))
                                    drawCircle(Color(0xFFFFE08A), size.minDimension * 0.13f, Offset(size.width * 0.7f, size.height * 0.36f))
                                    val far = androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height); lineTo(size.width * 0.3f, size.height * 0.5f); lineTo(size.width * 0.62f, size.height); close() }
                                    val near = androidx.compose.ui.graphics.Path().apply { moveTo(size.width * 0.3f, size.height); lineTo(size.width * 0.68f, size.height * 0.62f); lineTo(size.width, size.height * 0.9f); lineTo(size.width, size.height); close() }
                                    drawPath(far, Color(0xFF2B4A6B)); drawPath(near, Color(0xFF1E3550))
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        ShrinkText(Tx.s(title), MaterialTheme.typography.labelLarge, maxLines = 2, minScale = 0.7f, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        return
    }

    val ctx = LocalContext.current
    val p = studio.madePiece
    if (p == null) { androidx.compose.runtime.LaunchedEffect(Unit) { studio.closeMaker() }; return }
    val own = studio.madeOwn
    fun colour(name: String) = ownColour(name, t)
    // Only what this device and this game give a reading for is offered (and what the piece already names).
    val have = ownValues(OwnValues.all, env)
    val rows: List<MakerRow> = if (p.kind == Kinds.STICKER) {
        val st = OwnMake.sticker(p)
        listOf(
            MakerRow(Tx.s(R.string.bottom_make_shape), shapeName(st.shape), Glyph.Star) {
                ChoicePicker.open(SettingRow(Tx.s(R.string.bottom_make_shape), "", Palette.Mint, Glyph.Star, null,
                    options = OwnMake.SHAPES.map { it to shapeName(it) }, selected = st.shape,
                    optionLook = { s -> Box(Modifier.fillMaxSize().background(t.background), contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxHeight(0.7f).aspectRatio(1f)) { if (s != "pip") sticker(s, colour(st.colour), Offset.Zero, size.minDimension) }; if (s == "pip") PipCompanion(34.dp, env.steady, cheer = { 0f }, face = env.face) } },
                    pick = { s -> studio.editSticker { it.copy(shape = s) } }) {})
            },
            MakerRow(Tx.s(R.string.bottom_make_color), "", Glyph.Theme, colour(st.colour)) { studio.editSticker { it.copy(colour = next(OwnMake.COLOURS, it.colour)) } },
            MakerRow(Tx.s(R.string.bottom_make_turn), ltr(st.turn.toString() + "°"), Glyph.Refresh) { studio.editSticker { it.copy(turn = (it.turn + 15) % 360) } },
        )
    } else when (own?.let { OwnMake.kind(it) }) {
        OwnKinds.WORDS -> emptyList()
        OwnKinds.FACE -> {
            val f = OwnMake.face(own) ?: OwnFace()
            fun set(change: (OwnFace) -> OwnFace) = studio.editOwn { o -> OwnMake.face(o, change(OwnMake.face(o) ?: OwnFace())) }
            listOfNotNull(
                MakerRow(Tx.s(R.string.bottom_make_value), ownValueName(f.value), Glyph.Chart) {
                    ChoicePicker.open(SettingRow(Tx.s(R.string.bottom_make_value), "", Palette.Mint, Glyph.Chart, null, options = OwnValues.measured.filter { have[it] != null || it == f.value }.map { it to ownValueName(it) }, selected = f.value, pick = { v -> set { it.copy(value = v) } }) {})
                },
                MakerRow(Tx.s(R.string.bottom_make_face), faceName(f.face), Glyph.Theme) { set { it.copy(face = next(OwnMake.FACES, it.face)) } },
                if (f.face == "bar" || f.face == "stars") MakerRow(Tx.s(R.string.bottom_make_steps), if (f.steps == 0) Tx.s(R.string.bottom_make_smooth) else ltr(f.steps.toString()), Glyph.Grid) { set { it.copy(steps = next(OwnMake.STEPS, it.steps.takeIf { s -> s in OwnMake.STEPS } ?: 0)) } } else null,
                MakerRow(Tx.s(R.string.bottom_make_color), "", Glyph.Theme, colour(f.colour)) { set { it.copy(colour = next(OwnMake.COLOURS, it.colour)) } },
                MakerRow(Tx.s(R.string.bottom_make_warn), warnName(f.warnAt, f.warnBelow), Glyph.Bell) {
                    set { val now = OwnMake.WARNINGS.firstOrNull { w -> w?.first == it.warnAt && (w == null || w.second == it.warnBelow) }; val to = next(OwnMake.WARNINGS, now); it.copy(warnAt = to?.first, warnBelow = to?.second ?: true) }
                },
                if (f.warnAt != null) MakerRow(Tx.s(R.string.bottom_make_warn_color), "", Glyph.Theme, colour(f.warnColour)) { set { it.copy(warnColour = next(OwnMake.COLOURS, it.warnColour)) } } else null,
                MakerRow(Tx.s(R.string.bottom_make_label), f.label ?: ownValueName(f.value), Glyph.Pencil) {
                    TextEntry.ask({ Tx.s(R.string.bottom_make_label) }, f.label ?: ownValueName(f.value)) { text -> set { it.copy(label = text) } }
                },
                if (f.face == "bar" || f.face == "stars") MakerRow(Tx.s(R.string.bottom_make_fills), Tx.s(if (f.fromEnd) R.string.bottom_make_from_end else R.string.bottom_make_from_start), Glyph.Swap) { set { it.copy(fromEnd = !it.fromEnd) } } else null,
            )
        }
        OwnKinds.PICTURE -> {
            val (of, gif, _) = OwnMake.picture(own) ?: Triple(null, false, null)
            listOfNotNull(
                MakerRow(Tx.s(R.string.bottom_look_picture), "", Glyph.Image) { studio.pickOwnPicture(false, ctx) },
                MakerRow(Tx.s(R.string.bottom_look_gif), "", Glyph.Play) { studio.pickOwnPicture(true, ctx) },
                if (of != null) MakerRow(Tx.s(R.string.frame_adjust), "", Glyph.Move) { studio.frameOwnPicture(ctx) } else null,
            )
        }
        else -> emptyList()
    } + (if (own != null) listOf(MakerRow(Tx.s(R.string.bottom_make_keep), own.name.orEmpty(), Glyph.Save) {
        TextEntry.ask({ Tx.s(R.string.bottom_make_keep) }, own.name ?: studio.ownName(own)) { name -> studio.keepOwnAs(name) }
    }) else emptyList())

    val keys = rows.indices.map { "made:$it" }
    val target = rememberFocusTarget(route, keys)
    Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(studio.pieceName(p), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        Text(Tx.s(R.string.bottom_ingame_size, p.w, p.h), Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Mint, maxLines = 1)
    }
    Row(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // The page, the piece marked on it.
        Box(Modifier.weight(0.47f).fillMaxHeight().padding(horizontal = FocusRoomSide, vertical = 6.dp), contentAlignment = Alignment.Center) {
            SetupDrawing(studio.worn, at = studio.pageAt, mark = p.id)
        }
        val grid = rememberLazyGridState()
        if (own != null && OwnMake.kind(own) == OwnKinds.WORDS) { WordsEditor(route, own, have, rows.last(), Modifier.weight(0.53f).fillMaxHeight()); return@Row }
        KeepInView(grid, keys.indexOf(target))
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.weight(0.53f).fillMaxHeight().fadingEdges(grid), state = grid,
            contentPadding = PaddingValues(top = FocusRoom, bottom = FocusRoom, start = FocusRoomSide, end = FocusRoomSide),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(rows, key = { i, _ -> i }) { i, row ->
                val key = "made:$i"
                FocusCard(
                    Modifier.fillMaxWidth().height(52.dp).takesFocus(route, key, target == key), glow = Palette.Mint, shape = RoundedCornerShape(12.dp), lifts = false,
                    onFocus = { FocusMemory.remember(route, key) }, onClick = { row.act(); Sounds.select() },
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(16.dp)) { GlyphIcon(row.glyph, Palette.Mint) }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (row.value.isNotEmpty()) Text(row.value, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        row.swatch?.let { Box(Modifier.size(18.dp).clip(CircleShape).background(it)) }
                    }
                }
            }
        }
    }
}
