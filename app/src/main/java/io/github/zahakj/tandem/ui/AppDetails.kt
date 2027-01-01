package io.github.zahakj.tandem.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.rememberUpdatedState
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.AndroidApps
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.everPlayed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The other screen for a highlighted app, as a game has it: its tile stands large in its own light, on a ground of its
 * own colour, with its name and when it was last opened. For an emulator the games played with it too. Built once per
 * app off the main thread and kept, so moving along only cross-fades ready pictures.
 */

/** The ground an app stands on: its icon's colour, never glaring and never muddy, and one calm blue for white icons. */
internal object AppStageTone {
    val Calm = Color(0xFF55617F)

    fun of(c: Color?): Color {
        if (c == null) return Calm
        val hi = maxOf(c.red, c.green, c.blue); val lo = minOf(c.red, c.green, c.blue)
        if (hi <= 0.02f || (hi - lo) / hi < 0.12f) return Calm
        val d = hi - lo
        var h = 60f * when (hi) { c.red -> ((c.green - c.blue) / d + 6f) % 6f; c.green -> (c.blue - c.red) / d + 2f; else -> (c.red - c.green) / d + 4f }
        h %= 360f
        // A dark yellow is mud: it goes to amber or to leaf green, whichever is nearer, and stays rich.
        val yellow = (1f - maxOf(36f - h, h - 72f, 0f) / 16f).coerceIn(0f, 1f)
        if (h in 34f..72f) h += (if (h < 56f) 32f - h else 84f - h) * 0.55f
        val s = (d / hi).coerceIn(0.42f + 0.28f * yellow, 0.74f)
        var v = hi.coerceIn(0.42f, 0.72f)
        // Yellow and green look brighter than blue at the same value: as light as reads under white words, no more.
        while (v > 0.3f && Color.hsv(h, s, v).luminance() > 0.24f) v -= 0.02f
        return Color.hsv(h, s, v)
    }
}

/** What the details show for one app, read from the package manager. */
class AppLook(
    val label: String,
    /** Its tile as the home draws it, large ([AppLooks.FACE] px). */
    val face: ImageBitmap?,
    /** The icon's main colour, or null for a grey icon. */
    val color: Color?,
    val category: String?,
)

object AppLooks {
    private val cache = LruCache<String, AppLook>(10)

    const val FACE = 512

    fun cached(pkg: String): AppLook? = cache.get("$pkg#${AppIconPacks.stamp}")

    /** The apps All apps begins with, as last read. */
    @Volatile var allApps: List<AppEntry>? = null
        private set

    /** Blocking; call off the main thread. */
    fun loadAllApps(ctx: Context): List<AppEntry> {
        io.github.zahakj.tandem.data.AppsOpened.init(ctx)
        val at = io.github.zahakj.tandem.data.AppsOpened.at
        val hidden = io.github.zahakj.tandem.data.AppPrefs.data.apps.filterValues { it.hidden }.keys
        val shelves = io.github.zahakj.tandem.data.AppShelves.of(AppsRead.load(ctx).map { it.copy(opened = at[it.pkg] ?: 0) }, Dock.pinned(ctx), hidden)
        return shelves.flatMap { s -> s.apps.map { AppEntry(it.pkg, it.label) } }.also { allApps = it }
    }

    /** Blocking; call off the main thread. Null for Tandem's own apps and for apps that are gone. */
    fun load(ctx: Context, pkg: String): AppLook? {
        val key = "$pkg#${AppIconPacks.stamp}"
        cache.get(key)?.let { return it }
        if (Dock.builtIn(pkg) != null) return null
        val pm = ctx.packageManager
        val info = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull() ?: return null
        val app = info.applicationInfo
        val drawable = AppIconPacks.icon(ctx, pkg)
        // A tiny copy of the artwork, an adaptive icon's layers unmasked: enough for its colour.
        val wash = drawable?.let { d ->
            if (d is AdaptiveIconDrawable) layers(d, 40) else render(d, 40)
        }
        val look = AppLook(
            label = RunningGames.appLabel(ctx, pkg),
            face = AppTileIcons.draw(ctx, pkg, FACE),
            color = wash?.let { keyColor(it) },
            category = app?.let { a ->
                ApplicationInfo.getCategoryTitle(ctx, a.category)?.toString()?.takeIf { a.category != ApplicationInfo.CATEGORY_UNDEFINED }
            },
        )
        cache.put(key, look)
        return look
    }

    private fun render(d: Drawable, px: Int): Bitmap? = runCatching {
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            d.setBounds(0, 0, px, px)
            d.draw(Canvas(b))
        }
    }.getOrNull()

    /** An adaptive icon's background and foreground, unmasked, so the backdrop has colour right to its edges. */
    private fun layers(d: AdaptiveIconDrawable, px: Int): Bitmap? = runCatching {
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            for (layer in listOfNotNull(d.background, d.foreground)) {
                layer.setBounds(0, 0, px, px)
                layer.draw(c)
            }
        }
    }.getOrNull()

    /**
     * The icon's main colour: the busiest of twelve hue bands, each pixel counted by how vivid it is, averaged
     * within that band (so a two-colour icon gives one of its colours, not the mud between them). Null when the
     * icon is mostly grey.
     */
    internal fun keyColor(b: Bitmap): Color? {
        val small = if (b.width > 48) Bitmap.createScaledBitmap(b, 40, 40, true) else b
        val weight = DoubleArray(12)
        val sums = Array(12) { DoubleArray(3) }
        val hsv = FloatArray(3)
        var vivid = 0.0
        var all = 0.0
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val c = small.getPixel(x, y)
            if (android.graphics.Color.alpha(c) < 160) continue
            android.graphics.Color.colorToHSV(c, hsv)
            all += 1.0
            val w = (hsv[1] * hsv[2]).toDouble().let { it * it }
            if (w < 0.04) continue
            vivid += 1.0
            val bin = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            weight[bin] += w
            sums[bin][0] += android.graphics.Color.red(c) * w
            sums[bin][1] += android.graphics.Color.green(c) * w
            sums[bin][2] += android.graphics.Color.blue(c) * w
        }
        if (all == 0.0 || vivid / all < 0.06) return null
        val best = weight.indices.maxBy { weight[it] }
        val w = weight[best]
        return Color((sums[best][0] / w / 255).toFloat(), (sums[best][1] / w / 255).toFloat(), (sums[best][2] / w / 255).toFloat())
    }
}

/** Builds the looks of [pkgs] in the background, so the first highlight of each already has its picture. */
@Composable
fun PrefetchAppLooks(pkgs: List<String>) {
    val ctx = LocalContext.current
    LaunchedEffect(pkgs) { withContext(Dispatchers.IO) { pkgs.forEach { AppLooks.load(ctx, it) } } }
}

/** The colour an app's details take: its icon's, or (grey icon, still loading) the theme's sky. */
fun appTint(pkg: String): Color = Dock.builtIn(pkg)?.color ?: AppLooks.cached(pkg)?.color ?: Palette.Sky

/** "Last opened today", by the calendar; "" for never. */
internal fun lastOpened(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0) return ""
    val days = java.time.temporal.ChronoUnit.DAYS.between(Dates.at(at).toLocalDate(), Dates.at(now).toLocalDate()).toInt()
    return when {
        days <= 0 -> Tx.s(R.string.appsplace_opened_today)
        days == 1 -> Tx.s(R.string.appsplace_opened_yesterday)
        days < 14 -> Tx.p(R.plurals.appsplace_opened_days, days, days)
        else -> Tx.s(R.string.appsplace_opened_on, Dates.text(at, DateKind.Installed))
    }
}

/** The height of the button hints, so the content stays clear of them. */
private val AppHintsHeight = 36.dp

/**
 * The highlighted app [pkg] on its own screen. With [chrome] it draws its button hints (the classic details screen);
 * without, the spotlight around it does, and [topClear] keeps the content below its status pill. [shift] (-1..1) moves
 * the large sign while one app takes over from another, as a game's art drifts. [band]: a low strip of a shared screen.
 */
@Composable
fun AppDetails(pkg: String, chrome: Boolean, shift: () -> Float = { 0f }, topClear: Dp = 0.dp, front: () -> Float = { 1f }, band: Boolean = false, foot: Boolean = true) {
    val ctx = LocalContext.current
    val builtIn = Dock.builtIn(pkg)
    val drawer = pkg == Dock.ALL_APPS
    val stamp = AppIconPacks.stamp
    val look by produceState(AppLooks.cached(pkg), pkg, stamp) {
        if ((value == null || AppLooks.cached(pkg) == null) && builtIn == null && !drawer) value = withContext(Dispatchers.IO) { AppLooks.load(ctx, pkg) }
    }
    val l = look
    val label = when {
        drawer -> Tx.s(R.string.library_app_all_apps)
        else -> builtIn?.title ?: l?.label ?: remember(pkg) { RunningGames.appLabel(ctx, pkg) }
    }
    val tone = if (drawer) AppStageTone.Calm else AppStageTone.of(builtIn?.color ?: l?.color)
    val libs = Libraries.all
    // As an Android game in the library: its own play history. As an emulator: the games last played with it.
    val asGame = fromLibrary(pkg, libs) {
        Libraries.byId(AndroidApps.PLATFORM_ID)?.games?.firstOrNull { AndroidApps.packageOf(it) == pkg }
    }
    val systems = remember(pkg, libs) {
        libs.orEmpty().filter { lib -> !lib.platform.isApps && lib.platform.allPlayers.any { it.packageName == pkg } }.map { it.platform }
    }
    val played = fromLibrary(pkg, libs, systems) {
        val ids = systems.map { it.id }.toSet()
        if (ids.isEmpty()) emptyList()
        else Collections.visibleGames().filter { g -> g.meta.everPlayed && g.platform.id in ids && g.platform.playerFor(g)?.packageName == pkg }
            .sortedByDescending { it.meta.lastPlayed }
    }
    val at = maxOf(io.github.zahakj.tandem.data.AppsOpened.at[pkg] ?: 0L, asGame?.meta?.lastPlayed ?: 0L, played.firstOrNull()?.meta?.lastPlayed ?: 0L)
    val line = when {
        builtIn != null -> builtIn.blurb
        drawer -> ""
        else -> lastOpened(at).ifEmpty { if (systems.isNotEmpty() || AndroidApps.isEmulator(pkg)) Tx.s(R.string.library_app_kind_emulator) else l?.category.orEmpty() }
    }
    val apps by produceState(AppLooks.allApps, drawer) {
        if (drawer) value = withContext(Dispatchers.IO) { AppLooks.loadAllApps(ctx) }
    }

    val larger = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val bandFace = (maxHeight * 0.56f).coerceIn(44.dp, 104.dp)
        val fade = Modifier.graphicsLayer { translationX = shift() * size.width * 0.04f; alpha = front() }
        // The tile goes a longer way than its words, and its light with it; never further than its stage has room.
        fun drift(room: Dp) = Modifier.graphicsLayer { translationX = shift() * minOf(room, 90.dp).toPx(); alpha = front() }
        if (band) {
            AppBackdrop(tone, { Offset(24.dp.toPx() + bandFace.toPx() / 2f, size.height - 12.dp.toPx() - bandFace.toPx() / 2f) }, bandFace * 2.4f, shift)
            Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AppFace(pkg, l, builtIn, bandFace, drift(24.dp))
                Column(Modifier.padding(start = 18.dp).then(fade)) {
                    ShrinkText(label, MaterialTheme.typography.headlineSmall, maxLines = 1, minScale = 0.6f)
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = StageInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            val narrow = maxWidth < 400.dp
            val side = if (narrow) 20.dp else 32.dp
            val topPad = 22.dp + maxOf(topClear, if (nowPlaying() != null) 56.dp else 0.dp)
            val foot2 = if (foot) 14.dp + AppHintsHeight * larger + 16.dp else 24.dp
            val room = maxHeight - topPad - foot2
            // What stands under the tile: its name, a line, and an emulator's games.
            val under = 92.dp * larger + (if (played.isNotEmpty() && !narrow) 80.dp else 0.dp)
            val face = minOf(room - under - 24.dp, (maxWidth - side * 2) * 0.72f, 232.dp).coerceAtLeast(64.dp)
            val beside = (maxWidth - face) / 2
            // Always there, so the tile and the name stand still from app to app.
            val top = topPad + ((room - under - face) * 0.45f).coerceAtLeast(0.dp)
            // The peek has as many rows as fit under the name, and stands in the middle of its room.
            val peek = if (drawer) ((room - 84.dp * larger + PeekGap) / (PeekIcon + PeekGap)).toInt().coerceIn(1, 4) else 0
            AppBackdrop(tone, { Offset(size.width / 2f, (if (drawer) maxHeight * 0.4f else top + face * 0.5f).toPx()) }, if (drawer) maxHeight * 0.6f else face * 1.7f, shift)
            Column(
                (if (drawer) Modifier.fillMaxWidth().padding(top = topPad).height(room.coerceAtLeast(0.dp)) else Modifier.fillMaxWidth().padding(top = top)).padding(horizontal = side),
                verticalArrangement = if (drawer) Arrangement.Center else Arrangement.Top, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!drawer) AppFace(pkg, l, builtIn, face, drift(beside))
                Column(Modifier.padding(top = if (drawer) 0.dp else 24.dp).then(fade), horizontalAlignment = Alignment.CenterHorizontally) {
                    ShrinkText(label, if (narrow) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall, maxLines = 1, minScale = 0.6f, textAlign = TextAlign.Center)
                    if (!drawer) Text(line, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleMedium, color = StageInk, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (played.isNotEmpty() && !narrow) Box(Modifier.padding(top = 16.dp)) { PlayedWith(played, if (room < 360.dp) 52.dp else 64.dp) }
                    if (drawer) apps?.takeIf { it.isNotEmpty() }?.let { Box(Modifier.padding(top = 20.dp)) { AppPeek(it, peek) } }
                }
            }
        }
        if (chrome) {
            HintBar(Modifier.align(Alignment.BottomCenter).padding(16.dp).awayUnderMenus()) { AppHints(pkg) }
        }
    }
}

/** The highlighted app on a part of the one screen there is: what the other screen would show. */
@Composable
internal fun AppStage(modifier: Modifier, small: Boolean) {
    val s = Selection.current
    Box(modifier.clipToBounds()) {
        KeyedContent(
            s, Modifier.fillMaxSize(), contentKey = { (it as? Selected.App)?.pkg ?: (it as? Selected.Group)?.title },
            transitionSpec = { if (Motion.style == AnimationStyle.Off || Selection.caught) fadeIn(snap()) togetherWith fadeOut(snap()) else Motion.over() }, label = "app-stage",
        ) { now ->
            val sign = startSign
            val still = Motion.style == AnimationStyle.Off
            val shift = transition.animateFloat({ if (still) snap() else tween(300) }, label = "app-stage-drift") { st ->
                if (still) 0f else when (st) { EnterExitState.PreEnter -> sign; EnterExitState.Visible -> 0f; EnterExitState.PostExit -> -sign }
            }
            // As on a screen of its own (Spotlight.kt): the leaving app's tile and name have gone before the next one's come.
            val quick = still || Selection.caught
            val front = transition.animateFloat({
                if (quick) snap() else if (targetState == EnterExitState.Visible) tween(FrontInMs, FrontGapMs, LinearOutSlowInEasing) else tween(FrontOutMs, easing = LinearEasing)
            }, label = "app-stage-front") { if (it == EnterExitState.Visible) 1f else 0f }
            when (now) {
                is Selected.App -> AppDetails(now.pkg, chrome = false, shift = shift::value, front = front::value, band = small, foot = false)
                is Selected.Group -> Box(Modifier.fillMaxSize()) {
                    AppBackdrop(AppStageTone.Calm, { Offset(size.width / 2f, size.height / 2f) }, 260.dp, shift::value)
                    Text(now.title, Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 16.dp).graphicsLayer { alpha = front.value }, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
                }
                else -> AppBackdrop(AppStageTone.Calm, { Offset(size.width / 2f, size.height / 2f) }, 260.dp, shift::value)
            }
        }
    }
}

/** The app as its tile, large, with the shadow it throws in its own light. */
@Composable
private fun AppFace(pkg: String, look: AppLook?, builtIn: BuiltInApp?, size: Dp, moves: Modifier) {
    val shape = rounded(size * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f))
    val dark = Themes.live.dark
    Box(
        moves.size(size).drawWithCache {
            // Under it and wide, as from a lamp above: it stands somewhere, it doesn't float on a colour.
            val r = this.size.width * 0.62f
            val shade = Brush.radialGradient(listOf(Color.Black.copy(alpha = if (dark) 0.42f else 0.22f), Color.Transparent), Offset(this.size.width / 2f, 0f), r)
            onDrawBehind { withTransform({ translate(0f, this@onDrawBehind.size.height * 1.02f); scale(1f, 0.16f, Offset(this@onDrawBehind.size.width / 2f, 0f)) }) { drawCircle(shade, r, Offset(this@onDrawBehind.size.width / 2f, 0f)) } }
        }.clip(shape),
    ) { if (builtIn != null) TandemIconTile(builtIn.icon, builtIn.color) else LargeAppIcon(pkg, look?.face) }
}

/** The quiet line on the stage: read on any app's colour. */
private val StageInk: Color
    @Composable get() = Palette.Text.copy(alpha = 0.72f)

/** What the buttons do on a dock app. */
@Composable
fun AppHints(pkg: String) {
    ButtonHint("A", Tx.s(R.string.library_app_hint_open), Palette.Mint)
    // The All apps button has no menu.
    if (pkg != Dock.ALL_APPS) ButtonHint("Y", Tx.s(R.string.library_app_hint_options), Palette.Butter, glyph = Glyph.Menu)
    // In the All apps drawer X searches its apps.
    // Under the button that opened it nothing changes before the page's own row stands there.
    val inside = Panels.apps && pkg != Dock.ALL_APPS
    if (inside) ButtonHint("X", Tx.s(R.string.home_apps_hint_search), Palette.Sky, glyph = Glyph.Search)
    else if (PageAlong.kept(xSwapHint())) ButtonHint("X", Tx.s(R.string.library_app_hint_swap), Palette.Sky, glyph = Glyph.SwapScreens)
    if (PageAlong.kept(!inside && ScreenRoles.xSwaps())) StickSearchHint()
}

/**
 * Search on its own button (the left stick's click unless rebound), beside a screen's other hints: only where X does
 * something else here (it swaps the screens, turns the box, finds in the page), so search is never said twice, and
 * never while the command has no button.
 */
@Composable
fun StickSearchHint() {
    if ("Search" in LocalHintsAway.current || io.github.zahakj.tandem.data.ControllerStore.binding(io.github.zahakj.tandem.Command.Search) == null) return
    Box(Modifier.testTag("search-hint")) { ButtonHint("Search", Tx.s(R.string.screens_hint_search), Palette.Sky, glyph = Glyph.Search) }
}

/**
 * Whether the other screen's hints say X swaps the screens: when it does, except on the icon grid's home, whose
 * corner already shows it (once is enough; as one row it leaves that to these hints).
 */
fun xSwapHint(): Boolean = ScreenRoles.xSwaps() && !(IconGrid.enabled && Nav.route == Route.Home && FolderPopup.said == null && !rowHintsBelow())

/** The ground: the app's colour as a pool of light behind its tile ([at], [reach] wide), falling off to the room's own dark. */
@Composable
private fun AppBackdrop(tone: Color, at: DrawScope.() -> Offset, reach: Dp, shift: () -> Float) {
    val deep = Palette.NightDeep
    val dark = Themes.live.dark
    val ground = if (dark) tone else lerp(tone, Color.White, 0.45f)
    val spot by rememberUpdatedState(at)
    Box(
        Modifier.fillMaxSize().drawBehind {
            val c = spot(this)
            val far = maxOf(size.width, size.height)
            drawRect(lerp(ground, deep, 0.42f))
            // Wide and even, so a hard drop never shows; the light itself goes along with the tile.
            drawRect(Brush.radialGradient(0f to ground, 0.45f to lerp(ground, deep, 0.24f), 1f to lerp(ground, deep, 0.72f), center = c, radius = far * 0.85f))
            val lamp = c.copy(x = c.x + shift() * 60.dp.toPx())
            drawRect(Brush.radialGradient(0f to lerp(ground, Color.White, if (dark) 0.3f else 0.55f).copy(alpha = 0.75f), 0.5f to lerp(ground, Color.White, if (dark) 0.16f else 0.4f).copy(alpha = 0.3f), 1f to Color.Transparent, center = lamp, radius = reach.toPx()))
            drawRect(Brush.verticalGradient(0.5f to Color.Transparent, 1f to deep.copy(alpha = 0.7f)))
        },
    )
}

private val PeekIcon = 60.dp
private val PeekGap = 12.dp

/** A peek into All apps: [rows] of its tiles, as many as fit across. */
@Composable
private fun AppPeek(apps: List<AppEntry>, rows: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val icon = PeekIcon
        val gap = PeekGap
        val across = ((maxWidth + gap) / (icon + gap)).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in apps.take(across * rows).chunked(across)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) { row.forEach { a -> Box(Modifier.size(icon).clip(rounded(icon * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f)))) { AppTileIcon(a.pkg, icon) } } }
        }
    }
}

/** The games last played with an emulator: as many covers as fit across. */
@Composable
private fun PlayedWith(games: List<Game>, cover: Dp) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val gap = 10.dp
    val fit = ((maxWidth + gap) / (cover + gap)).toInt().coerceIn(1, 6)
    val px = tilePx(cover)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
        for (g in games.take(fit)) Box(Modifier.size(cover).graphicsLayer { shape = RoundedCornerShape(10.dp); clip = true }) {
            val box = remember(g.key, g.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(g)?.box(g) }
            if (box != null) AsyncImage(rememberSizedRequest(box, px), g.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else GameArt(g)
        }
    }
}
