package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtKind
import io.github.zahakj.tandem.data.ArtOption
import io.github.zahakj.tandem.data.ArtOrigin
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeSource
import io.github.zahakj.tandem.data.ScreenArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/*
 * The art picker (the game's edit screen, Art › Screen backgrounds): every picture Tandem has for the game, each a
 * thumbnail with its kind, size and where it came from, and the two screens as they would look with the highlighted
 * one (the bottom screen's crop shown, or the picture whole and small when it is too small to fill it). A pins a
 * picture to the top screen, the bottom one or both, over ArtPick's own choice; Auto (the default) gives the choice
 * back. Under the pictures, the ways to get more: Find art, the sources' results (SteamGridDB with your key, and the
 * others set up), and a picture from a file. The page is GameEditor.page "screenart"; choosing a picture's screens is
 * "screenart:pick".
 */
object ScreenArtUi {
    /** The picture whose screens are being chosen ("screenart:pick"). */
    var chosen by mutableStateOf<ArtOption?>(null)
    /** The highlighted picture, previewed on both screens. */
    var hovered by mutableStateOf<ArtOption?>(null)
    /** Bumped when a picture is added, so the list is read again. */
    var revision by mutableIntStateOf(0)

    const val PAGE = "screenart"
    const val PICK = "screenart:pick"

    /** The picker for [g], straight from its Y menu or its Art section. */
    fun open(g: Game, from: TileMenuTarget? = null) {
        GameEditor.edit(g, from)
        GameEditor.section = GameEditSection.Art
        GameEditor.page = PAGE
        hovered = null
    }

    fun choose(o: ArtOption) {
        chosen = o
        FocusMemory.forget(GameEditor.routeOf(GameEditor.editing ?: return, GameEditSection.Art) + ":page:" + PICK)
        GameEditor.page = PICK
    }

    fun pin(g: Game, o: ArtOption, screens: Set<ArtScreen>) {
        val before = Libraries.byKey(g.key)?.meta ?: g.meta
        ScreenArt.pin(g, screens, o.file.path)
        Sounds.confirm()
        Undo.offer(Tx.s(R.string.library_screenart_pinned_toast, screensLabel(screens))) {
            io.github.zahakj.tandem.data.Store.update(g.key) { it.copy(topArt = before.topArt, bottomArt = before.bottomArt) }
        }
        GameEditor.page = PAGE
        Nav.focusTick++
    }

    fun auto(g: Game, screen: ArtScreen) {
        val before = ScreenArt.pinOf(g.meta, screen) ?: return
        ScreenArt.pin(g, setOf(screen), null)
        Sounds.toggle(false)
        Undo.offer(Tx.s(R.string.library_screenart_auto_toast, screensLabel(setOf(screen)))) { ScreenArt.pin(g, setOf(screen), before) }
    }

    fun screensLabel(s: Set<ArtScreen>): String = when {
        s.size == 2 -> Tx.s(R.string.library_screenart_both)
        ArtScreen.Top in s -> Tx.s(R.string.library_screenart_top)
        else -> Tx.s(R.string.library_screenart_bottom)
    }
}

/** A kind's name ("Hero", "Banner", "Screenshot"). */
internal fun artKindLabel(k: ArtKind): String = Tx.s(k.label)

/** Where a picture came from, as the picker says it ("SteamGridDB", "Your file", "Art folder"). */
internal fun artOriginLabel(o: ArtOrigin): String = when (o) {
    is ArtOrigin.Source -> ScreenArt.sourceName(o.name)
    ArtOrigin.Yours -> Tx.s(R.string.library_art_origin_yours)
    ArtOrigin.Download -> Tx.s(R.string.library_art_origin_download)
    ArtOrigin.Folder -> Tx.s(R.string.library_art_origin_folder)
}

/** The screens' shapes and sizes, in px, as ArtPick sees them. */
private const val TOP_W = 1920
private const val TOP_H = 1080
private const val BOTTOM_W = 1240
private const val BOTTOM_H = 1080

/** What each screen shows now: its pin, or Auto's choice. */
private class Showing(val top: Pair<File, IntArray>?, val bottom: Pair<File, IntArray>?)

@Composable
private fun rememberShowing(g: Game): Showing {
    val meta = g.meta
    val state by produceState(Showing(null, null), g.key, meta) {
        value = withContext(Dispatchers.IO) {
            val lib = Libraries.of(g) ?: return@withContext Showing(null, null)
            fun of(bottom: Boolean): Pair<File, IntArray>? {
                val cands = lib.screenBackdrops(g, bottom)
                val c = ArtPick.choose(cands, if (bottom) BOTTOM_W else TOP_W, if (bottom) BOTTOM_H else TOP_H, strict = bottom) ?: return null
                return c.file to intArrayOf(c.width, c.height)
            }
            Showing(of(false), of(true))
        }
    }
    return state
}

/** The picker's page: the two screens previewed, every picture, Auto for each screen, and the ways to get more. */
@Composable
internal fun ScreenArtPage(g: Game, route: String, color: Color, onBack: () -> Unit, addFromFile: () -> Unit) {
    val options by produceState<List<ArtOption>?>(null, g.key, g.meta, ScreenArtUi.revision, FindArt.results[g.key]) {
        value = withContext(Dispatchers.IO) { ScreenArt.options(g) }
    }
    val showing = rememberShowing(g)
    val list = options.orEmpty()
    val topPin = ScreenArt.pinOf(g.meta, ArtScreen.Top)?.takeIf { io.github.zahakj.tandem.FileChecks.file(it) != null }
    val bottomPin = ScreenArt.pinOf(g.meta, ArtScreen.Bottom)?.takeIf { io.github.zahakj.tandem.FileChecks.file(it) != null }
    // Box pictures show on the game's case when its system has one (a Switch or Switch 2 case for those).
    val more = moreRows(g, addFromFile)
    val ids = listOf("auto-top", "auto-bottom") + list.map { "pic:" + it.file.path } + more.map { it.id }
    val target = rememberFocusTarget(route, ids)
    val hovered = ScreenArtUi.hovered?.takeIf { h -> list.any { it.file == h.file } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tx.s(R.string.library_screenart_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = onBack)
        }
        // The two screens: the highlighted picture on both, else what each shows now.
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            val topShown = hovered?.let { it.file to intArrayOf(it.width, it.height) } ?: showing.top
            val bottomShown = hovered?.let { it.file to intArrayOf(it.width, it.height) } ?: showing.bottom
            ScreenPreview(Tx.s(R.string.library_screenart_top), topShown, TOP_W, TOP_H, strict = false, pinned = topPin != null, previewing = hovered != null, height = 96.dp)
            ScreenPreview(Tx.s(R.string.library_screenart_bottom), bottomShown, BOTTOM_W, BOTTOM_H, strict = true, pinned = bottomPin != null, previewing = hovered != null, height = 96.dp)
        }
        val state = rememberScrollState()
        Box(Modifier.fillMaxWidth().weight(1f).fadingEdges(state).verticalScroll(state)) {
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = FocusRoom / 2, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AutoButton(Tx.s(R.string.library_screenart_auto_top), topPin == null, Modifier.weight(1f).takesFocus(route, "auto-top", target == "auto-top")) {
                        ScreenArtUi.hovered = null; ScreenArtUi.auto(g, ArtScreen.Top)
                    }
                    AutoButton(Tx.s(R.string.library_screenart_auto_bottom), bottomPin == null, Modifier.weight(1f).takesFocus(route, "auto-bottom", target == "auto-bottom")) {
                        ScreenArtUi.hovered = null; ScreenArtUi.auto(g, ArtScreen.Bottom)
                    }
                }
                SectionTitle(if (options == null) Tx.s(R.string.library_screenart_all_loading) else Tx.s(R.string.library_screenart_all, list.size), Palette.Mint, Modifier.padding(top = 4.dp))
                if (options != null && list.isEmpty()) Text(
                    Tx.s(R.string.library_screenart_none), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                for (line in list.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (o in line) {
                        val id = "pic:" + o.file.path
                        OptionTile(
                            g, o, top = o.file.path == topPin, bottom = o.file.path == bottomPin,
                            auto = (topPin == null && showing.top?.first == o.file) to (bottomPin == null && showing.bottom?.first == o.file),
                            modifier = Modifier.weight(1f).takesFocus(route, id, target == id),
                            onFocus = { ScreenArtUi.hovered = o; GameEditor.focusedRow = id },
                        ) { ScreenArtUi.choose(o) }
                    }
                    repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                }
                SectionTitle(Tx.s(R.string.library_screenart_more), Palette.Sky, Modifier.padding(top = 6.dp))
                Text(
                    Tx.s(R.string.library_screenart_folder_note, Sides.ltr("ROMs/downloaded_media/${g.platform.artIds.firstOrNull() ?: g.platform.id}/fanart")),
                    Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                LiftRows(route, more, { a -> ScreenArtUi.hovered = null; GameEditor.focusedRow = a.id }, target)
            }
        }
    }
}

/**
 * The way into the picker from the Art section: what each screen shows behind the game (Auto or pinned), with both
 * screens small beside it, so it is plain that this is where the backgrounds are chosen.
 */
@Composable
internal fun ScreenArtCard(g: Game, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    val showing = rememberShowing(g)
    val top = ScreenArt.pinOf(g.meta, ArtScreen.Top) != null
    val bottom = ScreenArt.pinOf(g.meta, ArtScreen.Bottom) != null
    fun state(p: Boolean) = Tx.s(if (p) R.string.library_screenart_pinned else R.string.library_screenart_auto)
    FocusCard(modifier.height(76.dp), glow = Palette.Butter, shape = RoundedCornerShape(18.dp), onFocus = onFocus, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().background(Palette.Butter.copy(alpha = 0.12f)).padding(start = rowIconInset, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(Glyph.Layers, Palette.Butter, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                FitText(Tx.s(R.string.library_screenart_title), MaterialTheme.typography.titleSmall)
                Text(
                    Tx.s(R.string.library_screenart_row_sub, state(top), state(bottom)), style = MaterialTheme.typography.labelMedium, color = Palette.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            for ((shown, strict) in listOf(showing.top to false, showing.bottom to true)) {
                val w = if (strict) BOTTOM_W else TOP_W
                val h = if (strict) BOTTOM_H else TOP_H
                Box(
                    Modifier.padding(start = 6.dp).height(48.dp).aspectRatio(w.toFloat() / h).clip(RoundedCornerShape(7.dp)).background(Palette.NightDeep),
                    contentAlignment = Alignment.Center,
                ) { if (shown != null) ScreenPicture(shown.first, shown.second[0], shown.second[1], w, h, strict) }
            }
        }
    }
}

/** Find art, the sources' results (named, with a way to set up SteamGridDB when it has no key), and a picture from a file. */
private fun moreRows(g: Game, addFromFile: () -> Unit): List<MenuAction> = buildList {
    val offline = io.github.zahakj.tandem.NetGate.closed
    if (!offline) add(MenuAction("more-find", Tx.s(R.string.library_gedit_find), Glyph.FetchArt, Palette.Mint, sub = Tx.s(R.string.library_gedit_find_sub)) {
        if (!GameEditor.searching(g)) FindArt.search(g)
    })
    val cfg = ScrapeConfig.settings
    val asked = cfg.active.filter { MediaKind.Hero in it.kinds }
    if (!offline) add(MenuAction(
        "more-results", Tx.s(R.string.library_screenart_search), Glyph.Search, Palette.Sky,
        sub = if (asked.isEmpty()) Tx.s(R.string.library_screenart_search_none) else Tx.s(R.string.library_screenart_search_sub, Tx.list(asked.map { it.label })),
    ) { GameEditor.chooseArt(g, MediaKind.Hero) })
    if (!offline && !cfg.hasSteamGridDb) add(MenuAction(
        "more-sgdb", Tx.s(R.string.library_gedit_find_setup, ScrapeSource.SteamGridDb.label), Glyph.Key, Palette.Butter, sub = Tx.s(R.string.library_screenart_sgdb_sub),
    ) { ArtSetup.open(ScrapeSource.SteamGridDb) })
    add(MenuAction("more-file", Tx.s(R.string.library_screenart_file), Glyph.Image, Palette.Mint, sub = Tx.s(R.string.library_screenart_file_sub)) { addFromFile() })
}

/** One screen, small: [shown] as it would sit there (cropped on its busy part, or whole when too small for the bottom screen). */
@Composable
private fun ScreenPreview(label: String, shown: Pair<File, IntArray>?, w: Int, h: Int, strict: Boolean, pinned: Boolean, previewing: Boolean, height: Dp) {
    Column {
        Box(
            Modifier.height(height).aspectRatio(w.toFloat() / h).clip(RoundedCornerShape(10.dp)).background(Palette.NightDeep)
                .border(1.dp, Palette.Text.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (shown == null) GlyphIcon(Glyph.Image, Palette.Muted.copy(alpha = 0.5f), Modifier.size(22.dp))
            else ScreenPicture(shown.first, shown.second[0], shown.second[1], w, h, strict)
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(6.dp))
            SmallChip(
                Tx.s(if (previewing) R.string.library_screenart_preview else if (pinned) R.string.library_screenart_pinned else R.string.library_screenart_auto),
                if (previewing) Palette.Sky else if (pinned) Palette.Butter else Palette.Mint,
            )
        }
    }
}

/** A picture as a screen of [w] x [h] px would draw it: cropped on its busy part, or (bottom) whole when it would go soft. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ScreenPicture(file: File, pw: Int, ph: Int, w: Int, h: Int, strict: Boolean) {
    val align by produceState(Alignment.Center as Alignment, file, w, h) {
        value = withContext(Dispatchers.IO) { ArtPick.cropAlignment(file, w.toFloat() / h) }
    }
    val small = strict && ArtFit.coverZoom(pw, ph, w, h) > ArtFit.SOFT
    if (!small) {
        AsyncImage(rememberSizedRequest(file, 480), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = align)
        return
    }
    // Whole and small, over a dim copy of itself (ContainedArt's look), at the size the screen would draw it.
    val (cw, ch) = ArtFit.containSize(pw, ph, w, h)
    AsyncImage(rememberSizedRequest(file, 160), null, Modifier.fillMaxSize().graphicsLayer { alpha = 0.3f }, contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxWidth(cw.toFloat() / w).fillMaxHeight(ch.toFloat() / h).align(Alignment.TopCenter)) {
        AsyncImage(rememberSizedRequest(file, 480), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** Auto for one screen: lit while the screen is on Auto; A gives a pinned screen back to Auto. */
@Composable
private fun AutoButton(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(modifier.height(40.dp), glow = Palette.Mint, shape = RoundedCornerShape(20.dp), lifts = false, onFocus = { ScreenArtUi.hovered = null }, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().background(Palette.Mint.copy(alpha = if (on) 0.26f else 0.1f)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(Glyph.Wand, Palette.Mint, Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            FitText(text, MaterialTheme.typography.labelLarge, Modifier.weight(1f))
            if (on) Text("✓", style = MaterialTheme.typography.labelLarge, color = Palette.Mint, maxLines = 1)
        }
    }
}

/** One picture: the thumbnail, its kind and size, where it came from, and the screens it is pinned to or Auto takes it for. */
@Composable
private fun OptionTile(
    g: Game, o: ArtOption, top: Boolean, bottom: Boolean, auto: Pair<Boolean, Boolean>,
    modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit,
) {
    val small = o.readable && ArtFit.coverZoom(o.width, o.height, BOTTOM_W, BOTTOM_H) > ArtFit.SOFT
    val glow = if (top || bottom) Palette.Butter else Palette.Sky
    FocusCard(modifier.height(104.dp), glow = glow, shape = RoundedCornerShape(14.dp), onFocus = onFocus, onClick = onClick) {
        Column(Modifier.fillMaxSize().background(Palette.CardHigh)) {
            Box(Modifier.fillMaxWidth().weight(1f).background(Palette.NightDeep), contentAlignment = Alignment.Center) {
                val boxy = o.kind == ArtKind.Box || o.kind == ArtKind.Front
                val fit = o.kind == ArtKind.Logo || boxy || o.kind == ArtKind.Spine
                AsyncImage(
                    rememberSizedRequest(o.file, 240), null, Modifier.fillMaxSize().padding(if (fit) 4.dp else 0.dp),
                    contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
                )
                Row(Modifier.align(Alignment.TopStart).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (top) SmallChip(Tx.s(R.string.library_screenart_tag_top), Palette.Butter, dark = true)
                    if (bottom) SmallChip(Tx.s(R.string.library_screenart_tag_bottom), Palette.Butter, dark = true)
                    if (!top && !bottom && (auto.first || auto.second)) SmallChip(Tx.s(R.string.library_screenart_tag_auto), Palette.Mint, dark = true)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FitText(artKindLabel(o.kind), MaterialTheme.typography.labelMedium, Modifier.weight(1f))
                    ScreenArt.sizeLabel(o)?.let { s ->
                        Text(Sides.ltr(s), style = MaterialTheme.typography.labelSmall, color = if (small) Palette.Peach else Palette.Muted, maxLines = 1)
                    }
                }
                Text(artOriginLabel(o.origin), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SmallChip(text: String, color: Color, dark: Boolean = false) {
    Box(
        (if (dark) Modifier.darkChip() else Modifier).background(color.copy(alpha = if (dark) 0.3f else 0.2f), RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 1.dp),
    ) { Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1) }
}

/** A picture chosen: the two screens with it, and where to use it (top, bottom, both). */
@Composable
internal fun ScreenArtPick(g: Game, route: String, color: Color, onBack: () -> Unit) {
    val o = ScreenArtUi.chosen ?: run { onBack(); return }
    val rows = listOf(
        MenuAction("use-top", Tx.s(R.string.library_screenart_use_top), Glyph.Image, Palette.Butter, value = if (g.meta.topArt == o.file.path) "✓" else null) {
            ScreenArtUi.pin(g, o, setOf(ArtScreen.Top))
        },
        MenuAction("use-bottom", Tx.s(R.string.library_screenart_use_bottom), Glyph.Image, Palette.Butter, value = if (g.meta.bottomArt == o.file.path) "✓" else null) {
            ScreenArtUi.pin(g, o, setOf(ArtScreen.Bottom))
        },
        MenuAction("use-both", Tx.s(R.string.library_screenart_use_both), Glyph.Layers, Palette.Mint) {
            ScreenArtUi.pin(g, o, setOf(ArtScreen.Top, ArtScreen.Bottom))
        },
    )
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tx.s(R.string.library_screenart_use_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = onBack)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val shown = o.file to intArrayOf(o.width, o.height)
            ScreenPreview(Tx.s(R.string.library_screenart_top), shown, TOP_W, TOP_H, strict = false, pinned = g.meta.topArt == o.file.path, previewing = true, height = 104.dp)
            ScreenPreview(Tx.s(R.string.library_screenart_bottom), shown, BOTTOM_W, BOTTOM_H, strict = true, pinned = g.meta.bottomArt == o.file.path, previewing = true, height = 104.dp)
        }
        Text(
            listOfNotNull(artKindLabel(o.kind), ScreenArt.sizeLabel(o)?.let { Sides.ltr(it) }, artOriginLabel(o.origin)).joinParts(),
            Modifier.padding(start = 14.dp, end = 12.dp, top = 6.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Muted,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (o.readable && ArtFit.coverZoom(o.width, o.height, BOTTOM_W, BOTTOM_H) > ArtFit.SOFT) Text(
            Tx.s(R.string.library_screenart_small), Modifier.padding(start = 14.dp, end = 12.dp, top = 2.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Peach,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)) { LiftRows(route, rows, { GameEditor.focusedRow = it.id }) }
    }
}
