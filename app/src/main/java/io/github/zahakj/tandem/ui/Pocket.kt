package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.PocketTiles
import io.github.zahakj.tandem.data.TileFrame
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.GridShown
import io.github.zahakj.tandem.data.GridSlots
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import java.io.File

/**
 * The ready-made setup "Pocket": the icon grid with its bars in the screen's edge, framed tiles and one big picture. Every
 * part is a setting of Make it yours or of a tile, so this only says which values go together.
 */
internal object Pocket {
    const val ID = "pocket"

    /** [wide]: the one screen is wide enough for the picture beside the grid. With two screens the grid is below and the picture above; with one the picture stands over the grid. */
    fun look(l: Look, one: Boolean, wide: Boolean, rows: Int = if (one && !wide) 2 else 3): Look = l.copy(
        homeLayout = "grid", gridScroll = "horizontal", gridAcross = 5, gridRoundness = 0.28f, gridGap = 0.14f, gridLabels = false, oneRow = null,
        tileFrame = TileFrame.THICK, barStyle = EdgeBar.EDGE, dockStyle = EdgeBar.EDGE, dockTop = true, dockAutoHide = false, hintStyle = "words", xButton = "search", barButtons = "line", gridDetails = BigPicture.ID,
        gridRows = rows, gridRowsBelow = maxOf(3, rows), gridHeroSplit = if (one) 0.28f else l.gridHeroSplit,
        swapScreens = if (one) l.swapScreens else true,
        wallTop = if (one) BackdropStyle.Dots.id else l.wallTop, wallBottom = if (one) l.wallBottom else BackdropStyle.Dots.id,
    )

    fun worn(l: Look): Boolean = l.homeLayout == "grid" && l.tileFrame == TileFrame.THICK && l.barStyle == EdgeBar.EDGE && l.dockStyle == EdgeBar.EDGE && l.gridDetails == BigPicture.ID && l.dockTop

    /** [now] with every value that is still as Pocket [left] it as it [was] before. */
    fun lookBack(now: Look, was: Look, left: Look): Look {
        val j = kotlinx.serialization.json.Json { encodeDefaults = true; ignoreUnknownKeys = true }
        fun parts(l: Look) = j.encodeToJsonElement(Look.serializer(), l) as kotlinx.serialization.json.JsonObject
        val (n, w, p) = Triple(parts(now), parts(was), parts(left))
        return j.decodeFromJsonElement(Look.serializer(), kotlinx.serialization.json.JsonObject(n.mapValues { (k, v) -> if (v == p[k] && w[k] != p[k]) w[k] ?: v else v }))
    }

    /** Another setup after this one: what this one put on goes, the tiles, the screens and the rest of the look. */
    fun off() {
        val d = IconGridStore.config.dressed ?: return
        val was = d.lookWas
        val left = d.lookLeft
        if (was != null && left != null) Store.updateSettings { it.copy(look = lookBack(it.look, was, left)) }
        if (d.continueCard) ExtrasStore.update { if (it.continueCard) it else it.copy(continueCard = true) }
        IconGridStore.update(PocketTiles::undress)
    }

    /** The game played last changed: its tile follows. */
    fun played() {
        if (IconGridStore.config.dressed?.lead == null || io.github.zahakj.tandem.data.Draft.on) return
        val key = last() ?: return
        if (PocketTiles.follow(IconGridStore.config, key) !== IconGridStore.config) IconGridStore.update { PocketTiles.follow(it, key) }
    }

    /** The game played last that the home may name: none that is hidden, even while those show, and no present. */
    private fun last(): String? = Collections.byLastPlayed().firstOrNull { !Privacy.isHidden(it) && !NewWrap.hides(it) }?.let { "game:" + it.key }

    /** [item] is the wide tile of the game played last. */
    fun isLast(item: GridItem): Boolean = IconGridStore.config.dressed?.let { it.front?.key ?: it.lead } == item.key

    /** How many rows a home arranged by hand keeps, so that nothing on it moves; null: Pocket's own number. */
    private fun rowsKept(): Int? = (live()?.lanes ?: IconGridStore.config.lanes).takeIf { arranged() && it in 2..4 && Store.allSettings.look.gridScroll != "vertical" }
    private fun live(): GridShown? = IconGrid.home.takeIf { Store.settings.look.homeLayout == "grid" }
    private fun arranged() = IconGridStore.config.order.any { it.isNotEmpty() }

    /** What Pocket does to a home arranged by hand that can't stay as it stands; null: nothing moves. */
    fun moves(): String? = Tx.s(R.string.look_preset_pocket_moves).takeIf { arranged() && IconGridStore.config.dressed == null && rowsKept() == null }

    /** What the tiles become, and the first of them. */
    private class Plan(val from: IconGridConfig, val to: IconGridConfig, val first: GridItem?)
    private var planned: Plan? = null

    /**
     * Puts it on with [then], once every cover it may set free was looked at, which isn't done on the main thread: the home
     * goes once and comes once, with all of it there.
     */
    fun whenReady(ctx: Context, then: () -> Unit) {
        val rows = rows(ctx)
        // What the grid shows is asked here: it belongs to this thread.
        val live = live()
        MainScope().launch(AndroidUiDispatcher.Main) {
            val found = withContext(Dispatchers.Default) { find(ctx.applicationContext, rows, live) }
            // Which pictures there are is asked here too; only reading them is not.
            val pictures = found.pictures()
            val plan = withContext(Dispatchers.Default) { plan(found, pictures.firstOrNull { (_, f) -> CutOuts.look(f).free }?.first) }
            val put = { planned = plan; try { then() } finally { planned = null } }
            if (Motion.still || !ThemeFade.run(put, 360, art = true, through = true)) put()
        }
    }

    private fun wide(ctx: Context) = IconGrid.wide ?: ctx.resources.configuration.run { screenWidthDp > screenHeightDp * 1.5f }
    private fun rows(ctx: Context) = rowsKept() ?: if (ScreenRoles.oneScreen && !wide(ctx)) 2 else 3

    /** All of it, in one go. */
    fun put(ctx: Context) {
        val rows = rows(ctx)
        val was = Store.allSettings.look
        val card = ExtrasStore.settings.continueCard
        val again = IconGridStore.config.dressed
        if (again == null) {
            val p = planned?.takeIf { it.from == IconGridStore.config } ?: find(ctx, rows, live()).let { found -> plan(found, found.pictures().firstOrNull { (_, f) -> CutOuts.seen(f)?.free == true }?.first) }
            tiles(p)
        } else IconGridStore.config.order.firstOrNull { it.isNotEmpty() }?.let { GridCatalog(ctx, Libraries.all.orEmpty()).item(it) }?.let(::start)
        val left = look(was, ScreenRoles.oneScreen, wide(ctx), rows)
        ExtrasStore.update { it.copy(continueCard = false) }
        Store.updateSettings { it.copy(look = left) }
        IconGridStore.update { c -> c.copy(dressed = c.dressed?.copy(lookWas = again?.lookWas ?: was, lookLeft = left, continueCard = again?.continueCard ?: card)) }
    }

    /** What there is to dress. [boxes]: the games whose picture may stand free, the first choice first. */
    private class Found(
        val config: IconGridConfig, val catalog: GridCatalog, val shown: GridShown, val rows: Int, val played: String?,
        val games: List<String>, val some: List<String>, val folder: String?, val made: HomeFolder?, val boxes: List<GridItem>,
    ) {
        /** The box of each, as far as it has one. Main thread only, as the covers are. */
        fun pictures(): List<Pair<String, File>> = boxes.mapNotNull { b -> TileFaces.picture(b)?.let { b.key to it } }
    }

    /** The grid may never have been on the screen ([live] null): its tiles are worked out as it would. On any thread. */
    private fun find(ctx: Context, rows: Int, live: GridShown?): Found {
        val c = IconGridStore.config
        val catalog = GridCatalog(ctx, Libraries.all.orEmpty())
        val shown = live ?: catalog.present().let { here -> GridShown(GridSlots.shown(catalog.slots(here), c.lanes, c.lanes.takeIf { it > 0 } ?: rows, here), here.toHashSet(), c.lanes.takeIf { it > 0 } ?: rows) }
        // A widget that says what was played last is enough.
        val played = last()?.takeIf { WidgetStore.widgets.none { w -> w.type == RECENT && w.place == WidgetPlace.Grid } }
        val games = shown.slots.filter { it.startsWith("game:") }
        // A home with hardly a game on it gets the ones the player would look for first: played, favorites, then the rest.
        val loose = c.order.all { it.isEmpty() }
        val some = if (games.size >= PocketTiles.ENOUGH && !loose) emptyList() else
            (Collections.byLastPlayed() + Collections.favorites() + Collections.visible(Libraries.games)).asSequence().map { "game:" + it.key }.plus(games).distinct()
                .filter { it != played && (loose || it !in shown.present) && catalog.item(it) != null }.take(PocketTiles.GAMES).toList()
        // One folder among them: the player's own, else one of the favorites.
        val fav = Collections.favorites().map { "game:" + it.key }.filter { catalog.item(it) != null }
        val own = shown.slots.firstOrNull { it.startsWith("folder:") }
        val made = if (loose && some.isNotEmpty() && own == null && fav.size >= 2) HomeFolder("pocket-" + System.currentTimeMillis().toString(36), Tx.s(R.string.home_collection_favorites), fav) else null
        val folder = made?.let { "folder:" + it.id } ?: if (loose) own ?: shown.slots.firstOrNull { it.startsWith("col:") } else null
        val boxes = some.ifEmpty { games }.take(PocketTiles.GAMES).filter { it != played }.mapNotNull(catalog::item).filter { it.art.bare is TileArt.GameBox }
        return Found(c, catalog, shown, rows, played, games, some, folder, made, boxes)
    }

    /**
     * The last played game wide, one tall and one cut out, where the home has room for it. [free]: the game whose picture has
     * an outline of its own; a plain box cover keeps its frame.
     */
    private fun plan(f: Found, free: String?): Plan {
        val dressed = PocketTiles.dress(
            f.config, f.shown, PocketTiles.Parts(f.played, f.some.ifEmpty { f.games }, listOfNotNull(free), f.some, f.folder, f.rows), f.made,
        )
        // The highlight goes to the front with the games.
        return Plan(f.config, dressed, dressed.order.firstOrNull { it.isNotEmpty() }?.let(f.catalog::item))
    }

    private fun tiles(p: Plan) {
        IconGridStore.update { p.to }
        p.first?.let(::start)
    }

    /** It starts on [first], the game played last, the row at its beginning: whatever was lit before, and once the Studio has closed too. */
    private fun start(first: GridItem) {
        FocusMemory.remember(Route.Home.key, first.key); Nav.focusTick++
        Studio.landOn(first.key) { IconGridStore.config.dressed != null && Store.settings.look.homeLayout == "grid" }
        // The picture above has that game at once, not the tile left behind.
        Selection.current = first.selected
        BigPicture.due(first.key)
    }

    private const val RECENT = "continue"
}

/** Pocket's picture: what it puts on, all of it at once and nothing else. In [t]'s colors. */
internal fun DrawScope.drawPocket(t: ThemeSpec) {
    val w = size.width
    val h = size.height
    val u = h / 100f
    // The picture above: a low sun over two ranges, the title and its line.
    val split = h * 0.36f
    drawRect(Brush.verticalGradient(listOf(lerp(t.lavender, t.backgroundDeep, 0.25f), t.peach), endY = split), size = Size(w, split))
    clipRect(0f, 0f, w, split) {
        drawCircle(lerp(t.butter, Color.White, 0.5f), 9 * u, Offset(w * 0.68f, 15 * u))
        fun range(color: Color, vararg at: Float) = drawPath(Path().apply { moveTo(0f, split); for (i in at.indices step 2) lineTo(at[i] * w, at[i + 1] * u); lineTo(w, split); close() }, color)
        range(lerp(t.peach, Color.Black, 0.35f), 0f, 25f, 0.18f, 15f, 0.34f, 27f, 0.52f, 17f, 0.76f, 28f, 0.9f, 20f, 1f, 25f)
        range(lerp(t.lavender, Color.Black, 0.55f), 0f, 31f, 0.3f, 25f, 0.6f, 33f, 1f, 27f)
    }
    drawRoundRect(Color.White, Offset(6 * u, 22 * u), Size(30 * u, 5 * u), CornerRadius(2.5f * u))
    drawRoundRect(Color.White.copy(alpha = 0.75f), Offset(6 * u, 29.5f * u), Size(20 * u, 2.4f * u), CornerRadius(1.2f * u))
    // The ground: small faint dots, far apart.
    drawRect(Brush.verticalGradient(BackdropStyle.Dots.ground(t), split, h), Offset(0f, split), Size(w, h - split))
    val ink = lerp(t.text, t.accent, 0.35f).copy(alpha = if (t.dark) 0.12f else 0.1f)
    clipRect(0f, split, w, h) {
        val s = 7 * u
        for (c in 0..(w / s).toInt()) for (r in 0..((h - split) / s).toInt()) {
            val x = (c + 0.5f) * s
            val y = split + (r + 0.5f) * s
            if ((c + r) % 2 == 0) drawCircle(ink, 0.7f * u, Offset(x, y))
        }
    }
    // The tiles, two rows of them: one wide, one tall, one cut out, one with the highlight.
    val side = 19 * u
    val gap = 4 * u
    val left = 7 * u
    val top = split + 4.5f * u
    fun x(c: Int) = left + c * (side + gap)
    fun tile(c: Int, r: Int, cw: Int, rh: Int, color: Color) {
        val at = Offset(x(c), top + r * (side + gap))
        val s = Size(side * cw + gap * (cw - 1), side * rh + gap * (rh - 1))
        val edge = side * 0.09f
        val corner = side * 0.28f
        drawRoundRect(TileFaces.tone(color, 0f, t.dark, t.background), at, s, CornerRadius(corner))
        drawRoundRect(
            Brush.linearGradient(listOf(lerp(color, Color.White, 0.18f), color, lerp(color, Color.Black, 0.3f)), at, at + Offset(s.width, s.height)),
            at + Offset(edge, edge), Size(s.width - edge * 2, s.height - edge * 2), CornerRadius(TileFrame.inner(corner, edge)),
        )
    }
    tile(0, 0, 2, 1, t.mint)
    tile(0, 1, 1, 1, t.peach)
    tile(1, 1, 1, 1, t.sky)
    tile(2, 0, 1, 2, lerp(t.lavender, t.peach, 0.5f))
    tile(3, 0, 1, 1, t.butter)
    tile(4, 0, 2, 1, t.lavender)
    tile(4, 1, 1, 1, t.mint)
    tile(5, 1, 1, 1, t.peach)
    // A wider picture shows more of the grid.
    val more = listOf(t.sky, t.butter, lerp(t.lavender, t.peach, 0.5f), t.mint, t.lavender, t.peach)
    for (c in 6..((w - left) / (side + gap)).toInt()) for (r in 0..1) tile(c, r, 1, 1, more[(c * 2 + r) % more.size])
    // The ring stands off its frame.
    val off = 1.5f * u
    drawRoundRect(t.accent, Offset(x(0) - off, top + side + gap - off), Size(side + off * 2, side + off * 2), CornerRadius(side * 0.28f + off), style = Stroke(1.2f * u))
    val kite = Rect(Offset(x(3), top + side + gap), Size(side, side))
    fun half(sign: Float, color: Color) = drawPath(
        Path().apply { moveTo(kite.center.x, kite.top + u); lineTo(kite.center.x + sign * 6.5f * u, kite.top + 7.5f * u); lineTo(kite.center.x, kite.bottom - 2 * u); close() }, color,
    )
    half(-1f, lerp(t.lavender, Color.White, 0.25f)); half(1f, lerp(t.lavender, Color.Black, 0.2f))
    // The bar in the edge above, with the marks that stand on it.
    val tray = 52 * u
    miniEdge(t, u * 0.8f, foot = false, tray = tray, whole = true)
    for (i in 0 until 5) drawCircle(if (i == 0) t.accent else t.text.copy(alpha = 0.55f), 2f * u, Offset(w / 2f + (i - 2) * 9.5f * u, 5.5f * u), style = Stroke(1.1f * u))
}
