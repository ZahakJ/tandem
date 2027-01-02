package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.launch

/*
 * The icon grid's dock in the screen's upper edge (Dock style "edge" with Dock on top): search and the favorites in its
 * corners, and between them the home, the tools, all apps and what is pinned. It takes the place of everything that else
 * stands above the grid. What the highlight is on is coloured with a short line under it; with the highlight on the grid
 * that is the home. At the foot one line says the buttons.
 */

/** The line of hints at the foot. */
internal val EdgeFootHeight = 34.dp

private val RestWide = 58.dp
private val CellLeast = 32.dp
private val CellMost = 42.dp

@Composable
internal fun EdgeTop(pins: List<String>, away: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth().height(EdgeBar.StripDepth)) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val px = LocalDensity.current.density
    val tools = if (SystemBar.shownIn()) SystemBar.shownIds() else emptyList()
    val room = maxWidth - RestWide * 2 - EdgeBar.StripEase * 6.5f
    // Room on both sides of the tray for the dip to its corners. What is pinned stands in it as far as that goes; all apps has the rest.
    val kept = pins.take(((room / CellLeast).toInt() - tools.size - 2).coerceAtLeast(0))
    val cell = (room / (tools.size + kept.size + 2)).coerceIn(CellLeast, CellMost)
    val wide = cell * (tools.size + kept.size + 2)
    val now = remember { EdgeBar.Now() }
    val out = animateFloatAsState(if (away) 0f else 1f, Motion.move(), label = "edge-top")
    SideEffect {
        now.tray = wide.value * px; now.left = RestWide.value * px; now.right = now.left
        now.rests = { out.value }
        IconGrid.dockKeys = emptyList()
    }
    EdgeGround(now, false, whole = true) { out.value }
    // What the highlight is on here; nothing: it is on the grid.
    var at by remember { mutableStateOf<String?>(null) }
    val live = rememberBarLive()
    // Search and the home say nothing of their own: the other screen has the grid's tile again, not the bar's icon left behind.
    val onHome = { Panels.focusedApp = null; IconGrid.spot?.let { Selection.current = it.selected }; Unit }
    @Composable fun Thing(id: String, label: String, glyph: Glyph?, modifier: Modifier, on: Boolean = at == id, onFocus: () -> Unit = {}, onClick: () -> Unit) =
        HeaderItem(id) { requester, keys ->
            val lit by animateFloatAsState(if (on) 1f else 0f, Motion.lit(on, Motion.fade(160)), label = "edge-lit")
            Box(modifier.fillMaxHeight().semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                val held = remember { mutableStateOf(false) }
                // Solid: see-through lines are darker where they cross.
                val ink = lerp(lerp(Palette.Card.copy(alpha = 1f), Palette.Text, 0.62f), Palette.Accent, lit)
                Box(Modifier.size(24.dp).graphicsLayer { val s = 1f + 0.12f * lit - 0.08f * (if (held.value) 1f else 0f); scaleX = s; scaleY = s }, contentAlignment = Alignment.Center) {
                    val own = id in tools && Store.settings.look.barButtons != "line"
                    if (own) BarButton(id, 24.dp)
                    else if (glyph != null) GlyphIcon(glyph, ink, Modifier.fillMaxSize())
                    else AppIcon(id.removePrefix("app:"), Modifier.fillMaxSize())
                }
                Box(Modifier.align(Alignment.Center).offset(y = 18.dp).size(16.dp, 3.dp).graphicsLayer { alpha = lit; scaleX = 0.4f + 0.6f * lit }.background(Palette.Accent, CircleShape))
                if (live[id]?.let { it.badge > 0 || it.dot } == true) Box(Modifier.align(Alignment.Center).offset(x = 11.dp, y = (-10).dp).size(6.dp).background(Palette.Accent, CircleShape))
                // The look is drawn above: this only takes the highlight, keys and taps.
                FocusCard(
                    keys.fillMaxSize().focusRequester(requester).testTag("edge:$id").onFocusChanged {
                        if (it.isFocused) at = id else if (at == id) at = null
                    },
                    glow = Palette.Accent, shape = CircleShape, entry = true, lifts = false, held = held, onLongPress = {},
                    onFocus = onFocus, onClick = onClick,
                ) { }
            }
        }
    Box(Modifier.fillMaxSize().awayWhileTrying().graphicsLayer { alpha = out.value; translationY = -12.dp.toPx() * (1f - out.value) }) {
        androidx.compose.runtime.CompositionLocalProvider(LocalTopBar provides true) {
            Row(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Box(Modifier.width(RestWide).fillMaxHeight()) {
                    Thing("edge:search", Tx.s(R.string.screens_hint_search), Glyph.Search, Modifier.fillMaxSize(), onFocus = onHome) { Nav.search = true }
                    if (!HomeHints.off && !PageAlong.atHome(ScreenRoles.xSwaps())) Box(Modifier.align(Alignment.Center).offset(x = 15.dp, y = 11.dp).graphicsLayer { scaleX = 0.72f; scaleY = 0.72f }) {
                        ButtonHint("X", "", Palette.Muted, tappable = false)
                    }
                }
                Row(Modifier.width(wide).fillMaxHeight().studioAnchor("sysbar")) {
                    Thing("edge:home", Tx.s(R.string.grid_trail_home), Glyph.Gamepad, Modifier.width(cell), on = at == null || at == "edge:home", onFocus = onHome) {
                        scope.launch { TopBarFocus.returnTo = null; TopBarFocus.down(focus, view.rootView) }
                    }
                    for (id in tools) androidx.compose.runtime.key(id) {
                        Thing(id, SystemBar.item(id)?.title.orEmpty(), SystemBar.glyph(id), Modifier.width(cell), onFocus = { Panels.focusedApp = "tandem:$id"; Selection.current = Selected.Bar(id) }) {
                            TopBarFocus.returnTo = id; SystemBar.open(ctx, id)
                        }
                    }
                    Thing("edge:apps", Tx.s(R.string.grid_all_apps), Glyph.Grid, Modifier.width(cell), onFocus = { Panels.focusedApp = null; Selection.current = IconGrid.menuData?.first?.item("allapps")?.selected ?: Selected.App(Dock.ALL_APPS) }) { Panels.openApps() }
                    for (pkg in kept) androidx.compose.runtime.key(pkg) {
                        val own = pkg.takeIf { it.startsWith("tandem:") }?.removePrefix("tandem:")?.let(SystemBar::item)
                        Thing("app:$pkg", own?.title ?: remember(pkg) { io.github.zahakj.tandem.RunningGames.appLabel(ctx, pkg) }, own?.let { SystemBar.glyph(pkg.removePrefix("tandem:")) }, Modifier.width(cell), onFocus = { Panels.focusedApp = pkg; Selection.current = Selected.App(pkg) }) {
                            TopBarFocus.returnTo = "app:$pkg"; Dock.open(ctx, pkg)
                        }
                    }
                }
                Thing("edge:fav", Tx.s(R.string.home_collection_favorites), Glyph.Heart, Modifier.width(RestWide), onFocus = {
                    Panels.focusedApp = null
                    io.github.zahakj.tandem.Collections.home().firstOrNull { it.id == "fav" }?.let { Selection.current = IconGrid.menuData?.first?.item("col:fav")?.selected ?: Selected.Group(it.title, Tx.p(R.plurals.home_games_count, it.games.size), it.games, it.color) } ?: onHome()
                }) {
                    TopBarFocus.returnTo = "edge:fav"; Nav.go(Route.Collection("fav"))
                }
            }
        }
    }
}

/** One quiet line at the end of the foot: what the buttons do. With one screen the clock stands at its start ([clock]). */
@Composable
internal fun EdgeFoot(away: Boolean, clock: Boolean, modifier: Modifier) {
    val seen = animateFloatAsState(if (away) 0f else 1f, Motion.fade(120), label = "edge-foot")
    Row(modifier.testTag("edge-foot").padding(horizontal = 20.dp).graphicsLayer { alpha = seen.value }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        if (clock) StatusThatFits(ink = Palette.Text.copy(alpha = 0.7f))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (!HomeHints.off) FitHints {
                // In the bar A opens what is lit there, whatever tile was lit before.
                val plays = IconGrid.spot?.game != null && !TopBarFocus.held
                ButtonHint("A", Tx.s(if (plays) R.string.home_spot_hint_play else R.string.home_spot_hint_open), Palette.Muted, tappable = false)
                ButtonHint("Y", Tx.s(R.string.home_spot_hint_options), Palette.Muted, tappable = false, glyph = Glyph.Menu)
                if (PageAlong.atHome(ScreenRoles.xSwaps())) ButtonHint("X", Tx.s(R.string.home_spot_hint_swap), Palette.Muted, tappable = false, glyph = Glyph.SwapScreens)
                if (HomeHints.zoomWithHome) { if (LocalTightHints.current || Store.settings.look.hintStyle != "words") ZoomGlyphHint(tappable = false, buttons = Palette.Muted) else PairHint("L1", "R1", Tx.s(R.string.screens_switch_zoom), Palette.Muted) }
            }
        }
    }
}

/** What is highlighted, on the one screen's own picture: its logo and one line, as the other screen has them. [narrow]: the picture is at the side. */
@Composable
internal fun EdgeWords(item: GridItem, narrow: Boolean, modifier: Modifier) {
    val g = item.game
    val hides = NewWrap.hides(g)
    val logo = remember(item.key, io.github.zahakj.tandem.inside.GamePictures.revision, hides) { g?.takeUnless { hides }?.let { Libraries.of(it)?.logo(it) } }
    Column(modifier.padding(start = 26.dp, bottom = if (narrow) 24.dp else 12.dp, end = 26.dp), Arrangement.spacedBy(6.dp)) {
        if (logo != null) coil.compose.AsyncImage(
            rememberSizedRequest(logo, 700), item.title, Modifier.height(if (narrow) 64.dp else 52.dp).widthIn(max = 220.dp),
            contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
        ) else Text(nameOf(g, item.title), style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp, lineHeight = 34.sp).forNames(), color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val line = if (g != null && !hides) quietLine(g) else listOf(item.detail.ifBlank { item.type }).joinParts()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(item.color, RoundedCornerShape(2.5.dp)))
            Text(line, style = MaterialTheme.typography.titleSmall, color = Palette.Text.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
