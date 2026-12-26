package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.IconWear
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.icons
import java.io.File

/*
 * The theme galleries at the top of Appearance: built-in themes and theme packs, each card a live miniature of the
 * theme (its own backdrop, real system tiles in its icon style, its colours). The highlighted card's backdrop
 * moves; the others hold still so a row of them stays cheap.
 */

private val LocalGalleryRow = compositionLocalOf<RowFocus?> { null }

/** Joins the gallery row's focus memory (see [GalleryRow]). */
@Composable
fun Modifier.galleryItem(key: String): Modifier = LocalGalleryRow.current?.let { rowItem(it, key) } ?: this

const val MANAGE_PACKS_KEY = "packs:manage"

/** [look] wearing theme [id], as [applyTheme] puts it on: for trying a theme on before it is kept (the Studio). */
fun themeWorn(look: io.github.zahakj.tandem.data.Look, id: String): io.github.zahakj.tandem.data.Look {
    val pack = ThemePacks.byId(id)
    var l = look.copy(theme = id)
    if (pack != null) {
        if (pack.spec.wallpaperTop != null) l = l.copy(wallTop = "theme")
        if (pack.spec.wallpaperBottom != null) l = l.copy(wallBottom = "theme")
        if (!pack.art.isEmpty) l = l.copy(iconPack = "auto")
    } else BuiltInThemes.list.firstOrNull { it.id == id }?.let { t ->
        // A built-in theme with pictures of its own is those pictures: they go on, as a pack's do.
        if (t.wallpaperTop != null) l = l.copy(wallTop = "theme")
        if (t.wallpaperBottom != null) l = l.copy(wallBottom = "theme")
    }
    return l
}

/**
 * Uses theme [id]. A pack comes in whole, like in the app it was made for: its wallpapers go on both screens and its
 * own icons, heroes and logos are used (its switches in Theme packs still apply).
 */
fun applyTheme(id: String) {
    Store.updateSettings { s -> s.copy(look = themeWorn(s.look, id)) }
    // A pack with music or sounds of its own plays them from now; switching away goes back.
    Music.refresh()
    Sounds.refreshFiles()
}

/**
 * A row of gallery cards that keeps the focus target composed and in view (a target scrolled off the row could
 * never take focus, which left nothing highlighted), remembers its scroll position, and fades at its edges.
 */
@Composable
fun GalleryRow(
    name: String,
    keys: List<String>,
    target: String?,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val state = rememberRouteListState("${Route.Appearance.key}/$name")
    KeepInView(state, keys.indexOf(target))
    // Left/Right stop at the row's ends instead of jumping to the top bar, and coming back from the rows
    // above or below lands on the card last highlighted here.
    val memory = remember(name) { RowFocus() }
    CompositionLocalProvider(LocalGalleryRow provides memory) {
        LazyRow(
            Modifier.fillMaxWidth().fadingEdges(state, horizontal = true).focusRow(memory),
            state = state,
            contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

/**
 * Systems to show on previews: the user's own, in the order the home of [layout] has them (the icon grid's own
 * arrangement, else the library's), then a few well-known ones.
 */
@Composable
fun previewSystems(n: Int = 3, layout: String = Store.settings.look.homeLayout): List<Pair<String, String>> {
    val libs = Libraries.all
    val grid = if (layout == "grid") io.github.zahakj.tandem.data.IconGridStore.config else null
    return remember(libs, grid?.order, grid?.hidden) {
        val own = libs.orEmpty().filter { !it.platform.isApps }.map { it.platform.id to it.platform.shortName }
        val placed = grid?.order.orEmpty().filter { it.startsWith("s:") }.map { it.removePrefix("s:") }
        val hidden = grid?.hidden.orEmpty().toSet()
        val home = (placed.mapNotNull { id -> own.firstOrNull { it.first == id } } + own).filter { "s:" + it.first !in hidden }
        (home + own + listOf("n3ds" to "3DS", "gba" to "GBA", "psx" to "PS1", "snes" to "SNES", "switch" to "Switch", "psp" to "PSP"))
            .distinctBy { it.first }.take(n.coerceAtLeast(3) + 3)
    }
}

/**
 * The home [look] gives, in miniature: its wallpaper, three of the home's systems wearing what they wear under it
 * (ThemePacks.wear, the lookup the home itself draws from), in its theme's colours, with the theme's screen overlay.
 * Every card of a look, a theme or a pack passes the look that choosing it gives, so the card and the home agree.
 */
@Composable
fun ThemeMiniature(look: Look, modifier: Modifier = Modifier, moving: Boolean = false, tile: Dp = 40.dp, spec: ThemeSpec = remember(look) { Themes.resolve(look) }, low: Boolean = false) {
    val layout = look.homeLayout
    val systems = previewSystems(layout = layout).take(3)
    val icons = remember(look) { look.icons() }
    val wears = systems.map { (id, _) -> ThemePacks.wear(id, null, icons, grid = layout == "grid") }
    // A pack's own picture of itself stands for the card only when the home would be all the pack's.
    val pack = ThemePacks.byId(look.theme)
    val whole = pack?.preview?.takeIf { look.wallTop == "theme" && wears.all { it == IconWear.Pack(pack.id) } }
    Box(modifier.background(spec.backgroundDeep)) {
        if (whole != null) AsyncImage(whole, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else {
            WallpaperArt(look.wallTop, ScreenSlot.Top, moving, spec)
            // [low]: along the bottom, so a wallpaper that is a picture keeps its middle.
            Row(if (low) Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp) else Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                systems.forEachIndexed { i, (id, short) -> SystemFace(id, short, wears[i], icons, look, spec, tile) }
            }
        }
        if (spec.overlay != ScreenOverlay.None) MiniOverlay(spec)
    }
}

/** One system as [wear] has it on the home of [look]: the same painters and files the home uses, in [spec]'s colours. */
@Composable
private fun SystemFace(id: String, short: String, wear: IconWear, icons: io.github.zahakj.tandem.data.IconLook, look: Look, spec: ThemeSpec, tile: Dp) {
    val layout = look.homeLayout
    // The icon grid rounds its tiles by its own setting; the other homes by the theme's corner.
    val shape = rounded(if (layout == "grid") tile * look.gridRoundness.coerceIn(0f, 0.5f) else tile * (spec.corner / 104f).coerceIn(0.05f, 0.3f))
    val color = spec.accents[(id.hashCode() and 0x7fffffff) % spec.accents.size]
    when (wear) {
        is IconWear.Own -> Box(Modifier.size(tile).clip(shape).background(spec.card)) {
            IconGrid.menuData?.first?.item("s:$id")?.art?.let { TileArtView(it.bare, tile) }
        }
        is IconWear.Set -> Box(Modifier.size(tile).clip(shape)) { SetIconPreview(wear.id, id, short, tone = SetTone.of(spec), subject = ArtSubjects.of(id, all = look.artSubject)) }
        // A picture not made yet leaves a calm tile in the theme's card colour, never another style.
        is IconWear.Web, is IconWear.Pack -> Box(Modifier.size(tile).clip(shape).background(spec.card)) {
            ThemePacks.iconFile(id, wear, icons)?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        is IconWear.Drawn -> {
            val style = IconStyle.of(wear.style)
            when {
                // The icon grid and the Spotlight draw a plain system on a tile of its own (Look.tileArt); a named style is drawn everywhere.
                style == null && (layout == "grid" || layout == "spotlight") -> Box(Modifier.size(tile).clip(shape)) { TileArtView(plainSystemArt(id, short, SystemColors.of(id), drawn = null, tiles = look.tileArt, subject = look.artSubject), tile) }
                else -> DrawnIcon(short, Devices.of(id), color, tile, style = style ?: spec.iconStyle, theme = spec, showLabel = tile >= 36.dp, system = id, subject = ArtSubjects.of(id, all = look.artSubject))
            }
        }
    }
}

@Composable
private fun MiniOverlay(t: ThemeSpec) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val step = 3f * density
        var y = 0f
        val ink = if (t.overlay == ScreenOverlay.Scanlines) Color.Black else t.backgroundDeep
        while (y < size.height) { drawRect(ink, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, density * 0.8f), alpha = 0.16f); y += step }
    }
}
