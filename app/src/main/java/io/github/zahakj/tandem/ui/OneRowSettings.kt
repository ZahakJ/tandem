package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import kotlin.math.abs

/*
 * The one-row view's settings: presets first, then every part of it. Each picture is worked out by the same plan the
 * row itself is (RowPlan), so what an option shows is what the home does.
 */

/** The view [this] look gives, or null: more rows, up and down, or Classic ([oneRowOf] for a look that isn't live). */
internal fun Look.rowView(): OneRow? = oneRow?.takeIf { !it.classic && gridRows == 1 && gridScroll != "vertical" }?.known()

/** The rows of the "Icon grid" group for one row of icons: none with more, the preset alone in Classic. */
internal fun oneRowSettingRows(look: Look): List<SettingRow> {
    if (look.gridRows != 1 || look.gridScroll == "vertical") return emptyList()
    val now = (look.oneRow ?: OneRow.CLASSIC).known()
    fun set(r: OneRow) = updateLook { it.copy(oneRow = r) }
    val names = mapOf("showcase" to R.string.look_row_showcase, "lineup" to R.string.look_row_lineup, "marquee" to R.string.look_row_marquee, "panorama" to R.string.look_row_panorama, "classic" to R.string.look_row_classic)
    val preset = now.presetId
    // A row of one's own has a card too, so the presets never look like what is on.
    val presets = names.map { (id, n) -> id to Tx.s(n) } + listOfNotNull(("own" to Tx.s(R.string.look_row_own)).takeIf { preset == null })
    val sizes = listOf("s" to Tx.s(R.string.home_stage_covers_s), "m" to Tx.s(R.string.home_stage_covers_m), "l" to Tx.s(R.string.home_stage_covers_l))
    val glows = listOf("off" to Tx.s(R.string.common_off), "soft" to Tx.s(R.string.look_row_glow_soft), "full" to Tx.s(R.string.look_row_glow_full))
    fun row(
        en: String, label: Int, help: Int, options: List<Pair<String, String>>, current: String, words: String, other: Boolean = false, game: Boolean = false, change: OneRow.(String) -> OneRow,
    ): SettingRow? = if (other && ScreenRoles.oneScreen) null else choice(
        Tx.s(label), Glyph.Rows, Palette.Sky, Tx.s(help), options, current,
        look = { v -> OneRowPicture(now.change(v), look, other, game) }, en = en,
    ) { v -> set(now.change(v)) }.copy(keywords = "one row single $words")
    val first = choice(
        Tx.s(R.string.look_row), Glyph.Rows, Palette.Sky, Tx.s(R.string.look_row_help), presets, preset ?: "own",
        look = { v -> OneRowPicture(OneRow.PRESETS[v] ?: now, look, null) }, en = "One row",
    ) { v -> OneRow.PRESETS[v]?.let(::set) }.copy(keywords = "single line showcase lineup marquee panorama classic preset")
    if (now.classic) return listOf(first)
    return listOfNotNull(
        first,
        row("Chosen icon", R.string.look_row_place, R.string.look_row_place_help, listOf("middle" to Tx.s(R.string.look_row_place_middle), "start" to Tx.s(R.string.look_row_place_start)), now.place, "middle centre start place") { copy(place = it) },
        row("Chosen icon size", R.string.look_row_size, R.string.look_row_size_help, sizes, now.size, "bigger smaller") { copy(size = it) },
        row(
            "Icons beside it", R.string.look_row_beside, R.string.look_row_beside_help,
            listOf("same" to Tx.s(R.string.look_row_beside_same), "smaller" to Tx.s(R.string.look_row_beside_smaller), "dimmed" to Tx.s(R.string.look_row_beside_dimmed)), now.neighbours, "neighbours dim shrink",
        ) { copy(neighbours = it) },
        row(
            "Row spacing", R.string.look_row_gap, R.string.look_row_gap_help,
            listOf("close" to Tx.s(R.string.look_row_gap_close), "normal" to Tx.s(R.string.look_row_gap_normal), "wide" to Tx.s(R.string.look_row_gap_wide)), now.gap, "gap",
        ) { copy(gap = it) },
        row(
            "Row name", R.string.look_row_name, R.string.look_row_name_help,
            listOf("large" to Tx.s(R.string.look_row_name_large), "small" to Tx.s(R.string.look_row_name_small), "logo" to Tx.s(R.string.look_row_name_logo), "none" to Tx.s(R.string.look_row_none)), now.name, "title logo label",
        ) { copy(name = it) },
        if (now.name == "none" && (!now.facts || now.shows("facts"))) null else row(
            "Name position", R.string.look_row_name_at, R.string.look_row_name_at_help,
            listOf("above" to Tx.s(R.string.look_row_above), "below" to Tx.s(R.string.look_row_under)), now.nameAt, "title above below top",
        ) { copy(nameAt = it) },
        if (now.shows("facts")) null else row("Row facts", R.string.look_row_facts, R.string.look_row_facts_help, listOf("on" to Tx.s(R.string.common_on), "off" to Tx.s(R.string.common_off)), if (now.facts) "on" else "off", "played time last") { copy(facts = it == "on") },
        row("Above the icons", R.string.look_row_above, R.string.look_row_above_help, partsFor(now, true), now.above, "over top games covers screenshots list banner facts") { with(true, it) },
        row("Below the icons", R.string.look_row_under, R.string.look_row_under_help, partsFor(now, false), now.under, "under covers screenshots inside list banner facts") { with(false, it) },
        if (!now.shows("inside")) null else row("Row covers", R.string.look_row_covers, R.string.look_row_covers_help, sizes, now.covers, "cover size") { copy(covers = it) },
        // A game's banner is its art already.
        if (now.shows("banner")) null else row(
            "Art behind the row", R.string.look_row_art, R.string.look_row_art_help, listOf("on" to Tx.s(R.string.common_on), "off" to Tx.s(R.string.common_off)),
            if (now.art) "on" else "off", "game art hero background video", game = true,
        ) { copy(art = it == "on") },
        row("Color on the grid's screen", R.string.look_row_glow_here, R.string.look_row_glow_here_help, glows, now.glowTop, "color glow light backdrop") { copy(glowTop = it) },
        row("Color on the other screen", R.string.look_row_glow_other, R.string.look_row_glow_other_help, glows, now.glowBottom, "color glow light backdrop", other = true) { copy(glowBottom = it) },
        if (look.gridDetails != "spotlight") null else row(
            "Beside one row", R.string.look_row_other, R.string.look_row_other_help,
            listOf("continue" to Tx.s(R.string.look_row_other_continue), "banner" to Tx.s(R.string.look_row_other_banner), "details" to Tx.s(R.string.look_row_other_details)), now.bottom, "banner continue details", other = true,
        ) { copy(bottom = it) },
    )
}

/** What can stand [above] the icons or below them, as far as there is room for it on the grid's screen; the one that does always. */
private fun partsFor(now: OneRow, above: Boolean): List<Pair<String, String>> {
    val (w, h) = IconGrid.rowRoom ?: (W.dp to H.dp)
    // With the name on this side, nothing more is still the name.
    val words = (now.nameAt == "above") == above
    val alone = when {
        !words || now.name == "none" && !now.facts -> R.string.look_row_none
        now.name == "none" -> R.string.look_row_facts
        now.facts -> R.string.look_row_words
        else -> R.string.look_row_words_name
    }
    return listOf("none" to alone, "inside" to R.string.look_row_under_inside, "facts" to R.string.look_row_under_facts, "banner" to R.string.look_row_banner)
        .filter { (v, _) -> v == "none" || v == now.part(above) || RowPlan.of(w, h, now.with(above, v)).part(above) > 0.dp }
        .map { (v, name) -> v to Tx.s(name) }
}

/** The grid's screen with [r], the other one ([other] true), or both (null). */
@Composable
internal fun OneRowPicture(r: OneRow, look: Look, other: Boolean?, game: Boolean = false) {
    val t = Themes.live
    Canvas(Modifier.fillMaxSize().clipToBounds().mirroredInRtl()) {
        drawRect(t.backgroundDeep)
        val gap = 4.dp.toPx()
        if (r.classic) {
            val w = if (other == null) (size.width - gap) * 0.62f else size.width
            drawClassicRow(look, t, Rect(0f, 0f, w, size.height))
            if (other == null) drawRowOther(OneRow(glowBottom = "off", bottom = "details"), t, look.gridRoundness, Rect(w + gap, 0f, size.width, size.height))
            return@Canvas
        }
        when (other) {
            false -> drawOneRow(r, t, look.gridRoundness, Rect(Offset.Zero, size), art = game && r.art)
            true -> drawRowOther(r, t, look.gridRoundness, Rect(Offset.Zero, size))
            null -> {
                val w = (size.width - gap) * 0.62f
                drawOneRow(r, t, look.gridRoundness, Rect(0f, 0f, w, size.height))
                drawRowOther(r, t, look.gridRoundness, Rect(w + gap, 0f, size.width, size.height))
            }
        }
    }
}

private fun strength(how: String) = when (how) { "full" -> 0.72f; "soft" -> 0.32f; else -> 0f }

private fun DrawScope.glow(color: Color, how: String, room: Rect, x: Float) {
    val a = strength(how)
    if (a > 0f) drawRect(
        Brush.radialGradient(listOf(color.copy(alpha = a), color.copy(alpha = a * 0.1f)), Offset(room.left + room.width * x, room.top + room.height * 0.4f), room.width * 0.62f), room.topLeft, room.size,
    )
}

private const val W = 832f
private const val H = 358f

/** The row in [room], as [RowPlan] shares out the top screen of a Thor between the strip and the dock; [art]: a game's scene behind it. */
internal fun DrawScope.drawOneRow(r: OneRow, t: ThemeSpec, roundness: Float, room: Rect, art: Boolean = false) = clipRect(room.left, room.top, room.right, room.bottom) {
    val p = RowPlan.of(W.dp, H.dp, r)
    val dock = room.height * 0.13f
    val k = minOf(room.width / W, (room.height - dock) / H)
    val left = room.left + (room.width - W * k) / 2
    val top = room.top + (room.height - dock - H * k) / 2
    val accents = t.accents
    val start = r.place == "start"
    val main = accents[1 % accents.size]
    drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep), room.top, room.bottom), room.topLeft, room.size)
    if (art) drawScene(accents, t, room) else glow(main, r.glowTop, room, if (start) 0.18f else 0.5f)
    val slot = p.slot.value
    val s0 = p.chosen.value / slot
    val y = top + (p.top + p.pad + p.chosen / 2).value * k
    val chosenX = p.lead.value + slot / 2
    for (d in -9..9) {
        if (start && d < 0) continue
        val far = abs(d).toFloat()
        val size = RowMath.size(far, s0, p.near) * slot * k
        val x = left + (chosenX + d * (slot + p.gap.value) + (if (d < 0) -1 else 1) * RowMath.aside(far, s0, p.near, p.room.value / slot) * slot) * k
        if (x + size / 2 < room.left || x - size / 2 > room.right) continue
        val a = accents[Math.floorMod(d + 1, accents.size)]
        val at = Offset(x - size / 2, y - size / 2)
        val corner = CornerRadius(size * roundness.coerceIn(0f, 0.5f))
        drawRoundRect(Brush.linearGradient(listOf(a, lerp(a, t.background, 0.35f)), at, at + Offset(size, size)), at, Size(size, size), corner, alpha = if (p.dims) RowMath.light(far) else 1f)
        if (d == 0) { val o = 5f * k; drawRoundRect(t.text, at - Offset(o, o), Size(size + 2 * o, size + 2 * o), CornerRadius(corner.x + o), style = Stroke(4f * k)) }
    }
    fun line(yy: Float, w: Float, h: Float, c: Color) = drawRoundRect(c, Offset(if (start) left + 30f * k else room.center.x - w * k / 2, yy), Size(w * k, h * k), CornerRadius(h * k / 2))
    var at = 0f
    fun words() {
        if (p.name.value > 0f) {
            val h = p.name.value
            when (r.name) {
                "logo" -> {
                    // A logo: letters of its own colours on a slab.
                    val x0 = if (start) left + 30f * k else room.center.x - 105f * k
                    for (i in 0 until 6) drawRoundRect(accents[(i + 2) % accents.size], Offset(x0 + i * 36f * k, at + (6f + (i % 2) * 5f) * k), Size(30f * k, (h - 18f) * k), CornerRadius(7f * k))
                }
                "small" -> line(at + h * 0.3f * k, 120f, 11f, t.text)
                else -> line(at + h * 0.22f * k, 230f, 23f, t.text)
            }
            at += h * k
        }
        if (p.facts.value > 0f) { line(at + 6f * k, 310f, 9f, lerp(main, t.text, 0.5f)); at += p.facts.value * k }
    }
    fun part(above: Boolean) {
        val h = p.part(above).value
        if (h <= 0f) return
        when (r.part(above)) {
            "inside" -> {
                val w = h * 0.76f
                val n = ((W - 60f + 12f) / (w + 12f)).toInt().coerceIn(1, 7)
                val x0 = if (start) left + 30f * k else room.center.x - (n * w + (n - 1) * 12f) * k / 2
                for (i in 0 until n) {
                    val a = accents[(i * 2 + 3) % accents.size]
                    val o = Offset(x0 + i * (w + 12f) * k, at)
                    drawRoundRect(Brush.linearGradient(listOf(a, t.cardHigh), o, o + Offset(w * k, h * k)), o, Size(w * k, h * k), CornerRadius(7f * k))
                }
            }
            "banner" -> {
                // One wide picture: a game's scene, its name and a line on it.
                val w = minOf(W - 60f, h * 4.4f)
                val box = Rect(Offset(if (start) left + 30f * k else room.center.x - w * k / 2, at), Size(w * k, h * k))
                clipPath(Path().apply { addRoundRect(RoundRect(box, CornerRadius(h * 0.14f * k))) }) { drawScene(accents, t, box, veil = 0.25f) }
                drawRoundRect(Color.White, box.topLeft + Offset(h * 0.2f * k, h * 0.32f * k), Size(w * 0.3f * k, h * 0.2f * k), CornerRadius(h * 0.1f * k))
                drawRoundRect(Color.White.copy(alpha = 0.75f), box.topLeft + Offset(h * 0.2f * k, h * 0.62f * k), Size(w * 0.2f * k, h * 0.09f * k), CornerRadius(h * 0.045f * k))
            }
            else -> for (i in 0 until 3) {
                val x = if (start) left + (30f + i * 140f) * k else room.center.x + ((i - 1) * 140f - 50f) * k
                drawRoundRect(t.text, Offset(x, at + 8f * k), Size(84f * k, 18f * k), CornerRadius(9f * k))
                drawRoundRect(t.muted, Offset(x, at + 36f * k), Size(100f * k, 8f * k), CornerRadius(4f * k))
            }
        }
        at += h * k
    }
    val gap = RowPlan.SPACE.value * k
    at = top + p.aboveTop.value * k
    if (p.above.value > 0f) { part(true); at += gap }
    if (p.nameAbove) words()
    at = top + p.textTop.value * k
    if (!p.nameAbove) words()
    at += gap
    part(false)
    drawDock(t, room, dock)
}

private fun DrawScope.drawDock(t: ThemeSpec, room: Rect, dock: Float) {
    val accents = t.accents
    val dw = room.width * 0.4f
    val dy = room.bottom - dock
    drawRoundRect(t.card.copy(alpha = 0.9f), Offset(room.center.x - dw / 2, dy), Size(dw, dock * 0.72f), CornerRadius(dock * 0.36f))
    for (i in 0 until 5) drawCircle(accents[(i + 2) % accents.size], dock * 0.2f, Offset(room.center.x - dw / 2 + dw * (i + 0.5f) / 5, dy + dock * 0.36f))
}

/** Classic in [room], as the grid shares out the top screen: icons of one size, the chosen one's name and facts and a strip of its art above them. */
private fun DrawScope.drawClassicRow(look: Look, t: ThemeSpec, room: Rect) = clipRect(room.left, room.top, room.right, room.bottom) {
    val m = gridMetrics(W.dp, H.dp, look.gridScroll, look.gridAcross, look.gridGap, false, rows = 1)
    val dock = room.height * 0.13f
    val k = minOf(room.width / W, (room.height - dock) / H)
    val left = room.left + (room.width - W * k) / 2
    val top = room.top + (room.height - dock - H * k) / 2
    val accents = t.accents
    drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep), room.top, room.bottom), room.topLeft, room.size)
    val tile = m.tile.value
    val y = (H - tile) / 2
    val main = accents[1 % accents.size]
    drawRoundRect(t.text, Offset(left + 30f * k, top + (y * 0.24f) * k), Size(170f * k, 18f * k), CornerRadius(9f * k))
    drawRoundRect(t.muted, Offset(left + 30f * k, top + (y * 0.24f + 30f) * k), Size(210f * k, 9f * k), CornerRadius(5f * k))
    val strip = Rect(left + W * 0.58f * k, top + y * 0.1f * k, room.right, top + (y - 22f) * k)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, main.copy(alpha = 0.55f), main.copy(alpha = 0.3f)), strip.left, strip.right), strip.topLeft, strip.size)
    var x = 30f
    var i = 0
    while (x < W) {
        val a = accents[(i + 1) % accents.size]
        val at = Offset(left + x * k, top + y * k)
        val s = tile * k
        val corner = CornerRadius(s * look.gridRoundness.coerceIn(0f, 0.5f))
        drawRoundRect(Brush.linearGradient(listOf(a, lerp(a, t.background, 0.35f)), at, at + Offset(s, s)), at, Size(s, s), corner)
        if (i == 0) { val o = 5f * k; drawRoundRect(t.text, at - Offset(o, o), Size(s + 2 * o, s + 2 * o), CornerRadius(corner.x + o), style = Stroke(4f * k)) }
        x += tile + m.gap.value; i++
    }
    drawDock(t, room, dock)
}

/** A game's art: a low sun over hills, veiled towards the foot as the real one is. */
private fun DrawScope.drawScene(accents: List<Color>, t: ThemeSpec, room: Rect, veil: Float = 0.9f) {
    drawRect(Brush.verticalGradient(listOf(accents[2 % accents.size], accents[4 % accents.size]), room.top, room.bottom), room.topLeft, room.size)
    drawCircle(Color.White.copy(alpha = 0.75f), room.height * 0.13f, Offset(room.left + room.width * 0.78f, room.top + room.height * 0.26f))
    for ((i, base) in listOf(0.42f, 0.6f).withIndex()) {
        val hills = Path().apply {
            moveTo(room.left, room.bottom)
            for (n in 0..6) lineTo(room.left + room.width * n / 6f, room.top + room.height * (base + (if ((n + i) % 2 == 0) 0.17f else 0f)))
            lineTo(room.right, room.bottom); close()
        }
        drawPath(hills, lerp(accents[4 % accents.size], Color.Black, 0.35f + 0.3f * i))
    }
    drawRect(Brush.verticalGradient(0f to t.backgroundDeep.copy(alpha = 0.15f), 0.45f to t.backgroundDeep.copy(alpha = minOf(0.3f, veil)), 1f to t.backgroundDeep.copy(alpha = veil), startY = room.top, endY = room.bottom), room.topLeft, room.size)
}

/** The other screen in [room]: the banner, with the game to go on with under it, or the details as on more rows. */
private fun DrawScope.drawRowOther(r: OneRow, t: ThemeSpec, roundness: Float, room: Rect) = clipRect(room.left, room.top, room.right, room.bottom) {
    val accents = t.accents
    val main = accents[1 % accents.size]
    drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep), room.top, room.bottom), room.topLeft, room.size)
    glow(main, r.glowBottom, room, 0.5f)
    val w = minOf(room.width * 0.86f, room.height * 1.25f)
    val x = room.center.x - w / 2
    val h = room.height
    fun box(top: Float, height: Float, brush: Brush, corner: Float) = drawRoundRect(brush, Offset(x, top), Size(w, height), CornerRadius(corner))
    fun icon(cx: Float, cy: Float, s: Float) = drawRoundRect(lerp(main, Color.White, 0.75f), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(s * roundness.coerceIn(0f, 0.5f)))
    if (r.bottom == "details") {
        // The item's icon and name on its colour from edge to edge, its games along the foot.
        drawRect(Brush.linearGradient(listOf(main, lerp(main, t.background, 0.7f)), room.topLeft, room.bottomRight), room.topLeft, room.size)
        icon(room.center.x, room.top + h * 0.33f, h * 0.3f)
        drawRoundRect(Color.White, Offset(room.center.x - w * 0.24f, room.top + h * 0.56f), Size(w * 0.48f, h * 0.05f), CornerRadius(h * 0.025f))
        for (i in 0 until 5) drawRoundRect(accents[(i + 3) % accents.size], Offset(x + i * w * 0.205f, room.top + h * 0.72f), Size(w * 0.18f, h * 0.2f), CornerRadius(h * 0.02f))
        return@clipRect
    }
    val go = r.bottom == "continue"
    val bh = h * (if (go) 0.5f else 0.62f)
    val top = room.top + (h - bh - (if (go) h * 0.25f else 0f)) / 2
    box(top, bh, Brush.linearGradient(listOf(main, lerp(main, Color.Black, 0.55f)), Offset(x, top), Offset(x + w, top + bh)), h * 0.05f)
    icon(x + w * 0.24f, top + bh / 2, minOf(bh * 0.5f, w * 0.34f))
    drawRoundRect(Color.White, Offset(x + w * 0.45f, top + bh * 0.38f), Size(w * 0.42f, bh * 0.13f), CornerRadius(bh * 0.06f))
    drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(x + w * 0.45f, top + bh * 0.58f), Size(w * 0.28f, bh * 0.07f), CornerRadius(bh * 0.03f))
    if (go) {
        val cy = top + bh + h * 0.04f
        val ch = h * 0.21f
        box(cy, ch, Brush.verticalGradient(listOf(t.cardHigh, t.card), cy, cy + ch), h * 0.045f)
        drawRoundRect(accents[4 % accents.size], Offset(x + ch * 0.14f, cy + ch * 0.12f), Size(ch * 0.58f, ch * 0.76f), CornerRadius(ch * 0.08f))
        drawRoundRect(t.mint, Offset(x + ch * 0.95f, cy + ch * 0.24f), Size(w * 0.2f, ch * 0.12f), CornerRadius(ch * 0.06f))
        drawRoundRect(t.text, Offset(x + ch * 0.95f, cy + ch * 0.48f), Size(w * 0.45f, ch * 0.18f), CornerRadius(ch * 0.09f))
    }
}
