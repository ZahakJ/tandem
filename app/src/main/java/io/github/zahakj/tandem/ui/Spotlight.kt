package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.playStatus
import kotlinx.coroutines.launch
import java.io.File
import java.util.Date

/*
 * Spotlight: the other screen in icon grid mode. The highlighted thing big and centred
 * over a sweep of its own colour (or its icon pack hero), with a rounded name card under it; a game fills the
 * screen with its art and logo. A small status pill sits top right and the buttons bottom right. Changes
 * cross-fade, with the background sliding a little further than the front for a touch of depth.
 */

object Spotlight {
    /**
     * Spotlight is used in icon grid mode (unless the classic details were chosen) for games, systems and folders. On
     * every other layout (and inside a system) it shows systems, folders, collections and apps the same way: the
     * hero across the whole screen, the logo, the name card and the button pill, never half art and half wallpaper.
     * Games there keep the layout's own details (ArtDetails, which already fill the screen).
     */
    fun wanted(s: Selected): Boolean = if (IconGrid.enabled) {
        when (Store.settings.look.gridDetails) {
            "spotlight" -> s is Selected.GameItem || s is Selected.System || s is Selected.Group || s is Selected.App
            // A widget says nothing of its own: it is the home's.
            BigPicture.ID -> s is Selected.GameItem || s is Selected.System || s is Selected.Group || s is Selected.App || (s is Selected.Home && Nav.route == Route.Home)
            else -> false
        }
    } else {
        !Nav.inSettings && (s is Selected.System || s is Selected.Group || s is Selected.App)
    }
}

/** What the spotlight shows. */
internal data class Spot(
    val key: String,
    val title: String,
    val type: String,
    val detail: String,
    val color: Color,
    val art: TileArt?,
    val hero: File?,
    val logo: File?,
    val game: Game? = null,
    val games: List<Game> = emptyList(),
    /** A folder of games without an icon of its own: shown as a card with a fan of covers. */
    val coverCard: Boolean = false,
    /** A line about it under the name ("Games you've hearted"). */
    val blurb: String = "",
    /** An app in the dock (its package, or "tandem:…"), shown by AppDetails. */
    val app: String? = null,
    /** An empty spot on the icon grid: a calm card saying what A and Y do. */
    val empty: Boolean = false,
    /** A widget on the grid. */
    val widget: Boolean = false,
    /** Y has a menu for it. */
    val menu: Boolean = true,
    /** A designed folder's look (FolderLooks.kt): its shape and text title. */
    val style: io.github.zahakj.tandem.data.FolderStyle? = null,
    /** Drawn big and faint in the colour sweep when there is no hero (built-in and glyph folders). */
    val glyph: TIcon? = null,
    /** The background is a wall of the covers inside ([CoverWall]) instead of a hero or the colour sweep. */
    val wall: Boolean = false,
    /**
     * The hero is a console photo (or another cut-out) on a wash of its colour, not a backdrop: this is the cut-out
     * alone (WebArt.subjectBehind), and the screen is composed round it (SubjectSpot) instead of stacking the logo and
     * the name card over the device.
     */
    val subject: File? = null,
    /** The name card under the logo: Look & feel's Name card, or a tile's own (Edit › Look › Name card). */
    val nameCard: Boolean = io.github.zahakj.tandem.data.Store.settings.look.nameCard,
)

private fun spotFor(s: Selected, spot: GridItem?): Spot? {
    // A tile from the icon grid knows what it is and its own art. Matched by value as well as identity (the grid is
    // rebuilt when the library or arrangement changes), and looked up in the grid's catalog when the last focused
    // tile isn't it, so a built-in app or an app never falls through to the generic folder look below.
    val tile = spot?.takeIf { it.selected === s || it.selected == s } ?: IconGrid.menuData?.first?.find(s)
    tile?.let { item ->
        if (item.kind == TileKind.Empty) return Spot(item.key, item.title, "", "", item.color, null, null, null, blurb = item.blurb, empty = true)
        val g = item.game
        if (g != null) return Spot(item.key, NewWrap.name(g), item.type, g.platform.name, item.color, item.art, null, null, game = g)
        // The designed look decides the hero and logo; built-in folders get their designed sweep, never an app's art.
        // A cover wall says what kind of games are inside: a few of their names under the folder's.
        val wall = item.style?.hero == io.github.zahakj.tandem.data.FolderStyle.HERO_WALL && NewWrap.told(item.games).isNotEmpty()
        // A system's time is counted now: the tile may be the grid's from before another home was put on.
        val blurb = (if (item.kind == TileKind.System) systemPlayed(item.games) else item.blurb).ifBlank { if (wall) FolderLooks.strongGames(item.games).take(3).map { it.title }.joinParts() else "" }
        val hero = FolderLooks.hero(item)
        return Spot(
            item.key, item.title, item.type, item.detail, item.color, item.art, hero, FolderLooks.logo(item),
            games = item.games, blurb = blurb, style = item.style, glyph = FolderLooks.sweepGlyph(item), wall = wall,
            subject = if (wall) null else WebArt.subjectBehind(item.platformId, item.style, hero),
            widget = item.kind == TileKind.Widget,
            nameCard = item.style?.nameCard ?: io.github.zahakj.tandem.data.Store.settings.look.nameCard,
        )
    }
    return when (s) {
        is Selected.GameItem -> Spot("g:${s.game.key}", NewWrap.name(s.game), Tx.s(R.string.home_spot_game), s.game.platform.name, SystemColors.of(s.game.platform.id), null, null, null, game = s.game)
        is Selected.System -> {
            val p = s.library.platform
            val color = SystemColors.of(p.id)
            val games = Collections.visible(s.library.games)
            val hero = IconPacks.systemHero(p.id)
            Spot(
                "s:${p.id}", p.name, Tx.s(R.string.home_spot_system), Tx.p(R.plurals.home_games_count, games.size), color,
                GameCounts.on(systemTileArt(p.id, p.shortName, color), TileKind.System, smart = false, games = games.size),
                hero, IconPacks.systemLogo(p.id), games = games, blurb = systemPlayed(games), subject = WebArt.subjectBehind(p.id, null, hero),
                nameCard = io.github.zahakj.tandem.data.IconGridStore.config.styles["s:${p.id}"]?.nameCard ?: io.github.zahakj.tandem.data.Store.settings.look.nameCard,
            )
        }
        // Anything else that is a group (a subfolder, a genre, an app in the drawer): named for what it is.
        is Selected.Group -> {
            val type = when (val t = s.target) {
                is io.github.zahakj.tandem.GroupTarget.System -> Tx.s(if (t.folder == null) R.string.home_spot_system else R.string.home_spot_folder)
                is io.github.zahakj.tandem.GroupTarget.Collection -> Tx.s(if (t.id.startsWith("genre:")) R.string.home_spot_genre else R.string.home_spot_collection)
                io.github.zahakj.tandem.GroupTarget.Genres -> Tx.s(R.string.home_spot_collection)
                null -> if (s.games.isNotEmpty()) Tx.s(R.string.home_spot_folder) else ""
            }
            Spot(
                // A genre's own line says what it is already.
                "grp:${s.title}:${s.subtitle}", s.title, if (s.subtitle.startsWith(type)) "" else type, s.subtitle, s.color, null, null, null, games = s.games, coverCard = true,
                // Systems without games are only offered there.
                menu = s.target != null || Nav.route != Route.Systems,
            )
        }
        is Selected.App -> Spot("app:${s.pkg}", s.pkg, Tx.s(R.string.home_spot_app), "", appTint(s.pkg), null, null, null, app = s.pkg)
        else -> null
    }
}

/**
 * How long a leaving item takes to go, and an arriving one's logo, icon and words wait: they start as the last of the
 * old one fades, so nothing overlaps and the screen is never empty in between.
 */
internal const val FrontOutMs = 70
internal const val FrontGapMs = 55
internal const val FrontInMs = 160

/** What an app is called, for a big picture of it ([BigPicture]). */
private fun appName(ctx: android.content.Context, pkg: String): String =
    if (pkg == Dock.ALL_APPS) Tx.s(R.string.library_app_all_apps) else RunningGames.appLabel(ctx, pkg)

/** [onStatusPill] hears how far down the status pill reaches, so the now-playing banner can sit below it. */
@Composable
fun SpotlightView(selected: Selected, showNameWithIcon: Boolean = false, onStatusPill: (Dp) -> Unit = {}) {
    val pack = IconPacks.version
    val ctx = LocalContext.current
    // Its own tile: the highlight is on the next one a frame before the details are ([skimSettled]).
    val tile by remember(selected) {
        var kept: GridItem? = null
        androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.referentialEqualityPolicy()) { IconGrid.spot?.takeIf { it.selected == selected }?.also { kept = it } ?: kept }
    }
    val spot = fromLibrary(selected, tile, pack, Privacy.view, Lang.revision.intValue) { spotFor(selected, tile)?.let { if (it.app != null && it.title == it.app) it.copy(title = appName(ctx, it.app)) else it } }
    if (BigPicture.on) return BigPictureView(spot, onStatusPill)
    if (spot == null) return
    val along = LocalAlongPage.current
    val rowBottom = oneRowOf()?.bottom?.takeIf { it != "details" && PageAlong.kept(Nav.route == Route.Home) }
    // No backdrop of its own: the wallpaper shows wherever the item's picture leaves room, and through the dip.
    Box(Modifier.fillMaxSize().clipToBounds()) {
        PassedBy { KeyedContent(
            spot, Modifier.fillMaxSize(), contentKey = { it.key },
            // The new picture comes in over the old one, which only goes once it is nearly covered: with a gap between
            // them the screen dipped to dark at every step. The words still take turns (front, below).
            transitionSpec = {
                if (Motion.style == AnimationStyle.Off || along && PageAlong.brings || Selection.caught) fadeIn(snap()) togetherWith fadeOut(snap())
                // A game's picture and an app's tile are two scenes: over each other they were a double exposure.
                else if ((initialState.value.app == null) != (targetState.value.app == null)) Motion.turn()
                else Motion.over()
            },
            label = "spotlight",
        ) { s ->
            val still = remember(transition.targetState) { Motion.style == AnimationStyle.Off || along && PageAlong.brings || Selection.caught }
            val back = remember(transition.targetState) { along && Selection.returning }
            // A game in a folder over the row: the row does not say its name, so its whole page shows here. As it came, so
            // that it does not change while it goes.
            val inFolder = remember { FolderPopup.route != null || IconGrid.openFolder != null }
            // 1 arriving (from the end side), 0 shown, -1 leaving: the background moves further than the front. The
            // end side is the left in right to left.
            val toEnd = startSign
            val shift = transition.animateFloat({ if (still) snap() else tween(300) }, label = "parallax") { st ->
                if (still || back) 0f else when (st) { EnterExitState.PreEnter -> toEnd; EnterExitState.Visible -> 0f; EnterExitState.PostExit -> -toEnd }
            }
            // Logos, icons and words never overlap: the leaving item's go first and the arriving item's only
            // come in once they're gone, while the two backgrounds crossfade underneath.
            val front = transition.animateFloat(
                {
                    when {
                        still -> snap()
                        back -> if (targetState == EnterExitState.Visible) tween(Motion.turnInMs, Motion.turnOutMs / 3) else tween(Motion.turnOutMs)
                        targetState == EnterExitState.Visible -> tween(FrontInMs, FrontGapMs, LinearOutSlowInEasing)
                        else -> tween(FrontOutMs, easing = LinearEasing)
                    }
                },
                label = "front",
            ) { st -> if (st == EnterExitState.Visible) 1f else 0f }
            when {
                // One row its own way: the banner, and what to go on with (OneRow.kt). Apps keep their page.
                rowBottom != null && s.game != null && !inFolder -> GameFactsSpot(s.game, s.color, shift::value, front::value)
                rowBottom != null && s.game == null && !s.empty && s.app == null -> BannerSpot(s, rowBottom == "continue", shift::value, front::value)
                s.game != null -> GameSpot(s, s.game, shift::value, front::value)
                s.empty -> EmptySpotCard(front::value)
                // Below the status pill (and the now-playing banner under it), like the icon in ItemSpot.
                s.app != null -> AppDetails(s.app, chrome = false, shift = shift::value, topClear = 14.dp + 34.dp + 6.dp + bannerClear() - 22.dp, front = front::value)
                else -> ItemSpot(s, shift::value, front::value, stagger = if (showNameWithIcon) 0 else 1)
            }
        } }
        val slot = LocalScreenSlot.current
        val density = LocalDensity.current
        val px = density.density
        // The battery and the clock only while the top bar (which has them) is away: the icon grid, a fullscreen
        // folder, Prism's bare bar. Otherwise the now-playing banner takes the corner.
        if (PageAlong.kept(topBarShowsStatus())) {
            androidx.compose.runtime.SideEffect { onStatusPill(0.dp) }
        } else StatusPill(
            readouts = !PageAlong.kept(gridShowsStatus()),
            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).onSizeChanged { with(density) { onStatusPill(14.dp + it.height.toDp()) } }
                .swapArrive(slot, 250f, 0f, -SwapFx.flow(slot) * 14f * px),
        )
        SpotHints(spot, Modifier.align(Alignment.BottomCenter).padding(16.dp).swapArrive(slot, 280f, 0f, 14f * px).awayUnderMenus())
    }
}

/**
 * The other screen in the one-row view: the item's art and logo as a large banner, the wallpaper and its colour round
 * it, and with [goOn] the game to go on with under it (the one inside played last).
 */
@Composable
private fun BannerSpot(s: Spot, goOn: Boolean, shift: () -> Float, front: () -> Float) {
    val slot = LocalScreenSlot.current
    val px = LocalDensity.current.density
    val flow = SwapFx.flow(slot)
    val next = fromLibrary(s.key, s.games, Privacy.view, goOn) {
        if (!goOn) null else s.games.filter { Privacy.canShow(it) && it.meta.lastPlayed > 0 }.maxByOrNull { it.meta.lastPlayed }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top = 14.dp + 34.dp + 10.dp + bannerClear()
        val bottom = 14.dp + SpotHintsHeight + 12.dp
        val room = maxHeight - top - bottom
        val cardH = if (next != null) minOf(room * 0.27f, 96.dp) else 0.dp
        val bannerH = minOf(room - (if (next != null) cardH + 12.dp else 0.dp), (maxWidth - 40.dp) * 0.62f)
        val bannerW = minOf(maxWidth - 40.dp, bannerH * 2.3f)
        Column(
            Modifier.fillMaxSize().padding(top = top, bottom = bottom).graphicsLayer { translationX = shift() * size.width * 0.04f; alpha = front() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            ArtCard { Banner(s, bannerW, bannerH, Modifier.swapArrive(slot, 110f, 0f, -flow * 40f * px, 0.9f, 120f)) }
            if (next != null) GoOnCard(next, Modifier.width(bannerW).height(cardH).swapArrive(slot, 200f, 0f, 36f * px, 0.96f))
        }
    }
}

/**
 * The other screen in the one-row view with a game chosen: what the row's own screen, full of its art, does not say.
 * How far you are in it (played, last played, achievements, status, your rating) and its story, on the wallpaper.
 */
@Composable
private fun GameFactsSpot(game: Game, color: Color, shift: () -> Float, front: () -> Float) {
    val slot = LocalScreenSlot.current
    val px = LocalDensity.current.density
    val ink = Palette.readable(color)
    val trophies = trophies(game)
    val stats = remember(game.key, game.meta, game.myRating, trophies, Lang.revision.intValue) { playStats(game, trophies) }
    val story = remember(game.meta.description) { storyLine(game.meta.description) }
    val top = 14.dp + 34.dp + 10.dp + bannerClear()
    val bottom = 14.dp + SpotHintsHeight + 12.dp
    val panel = Modifier.background(Palette.Card.copy(alpha = 0.9f), RoundedCornerShape(Radius.L))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.Center).width(minOf(maxWidth - 40.dp, 640.dp)).fillMaxHeight().padding(top = top, bottom = bottom)
                .graphicsLayer { translationX = shift() * size.width * 0.04f; alpha = front() }.swapArrive(slot, 110f, 0f, 36f * px, 0.96f),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            // The system, the year and the kind of game are under its name on the row's screen.
            val credits = remember(game.meta, Lang.revision.intValue) { creditsParts(game.meta).let { (studios, players) -> (studios + listOfNotNull(players)).joinParts() } }
            val pile = Store.settings.look.capturePile
            if (credits.isNotEmpty() || pile) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) {
                    if (credits.isNotEmpty()) Text(credits, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall.onArtInk(), color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (pile) CapturePile(game)
            }
            // Three side by side; the last ones share their row whole.
            for (some in stats.chunked(3)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (one in some) Column(Modifier.weight(1f).then(panel).padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Text(one.label, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    if (one.stars > 0) Box(Modifier.height(28.dp), contentAlignment = Alignment.CenterStart) { Stars(one.stars, 18.dp) }
                    else FirstThatFits(
                        Modifier.height(28.dp),
                        { Text(one.value, style = MaterialTheme.typography.titleLarge, color = one.color ?: Palette.Text, maxLines = 1, softWrap = false) },
                        { Text(one.value, style = MaterialTheme.typography.titleSmall, color = one.color ?: Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                    if (one.share >= 0f) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(5.dp).background(Palette.Text.copy(alpha = 0.14f), RoundedCornerShape(3.dp))) {
                        Box(Modifier.fillMaxWidth(one.share).fillMaxHeight().background(one.color ?: ink, RoundedCornerShape(3.dp)))
                    } else if (some.any { it.share >= 0f }) Spacer(Modifier.height(10.dp))
                }
            }
            if (story != null) Box(Modifier.weight(1f, fill = false).fillMaxWidth().then(panel).padding(horizontal = 16.dp, vertical = 13.dp)) {
                ClippedStory(
                    story, MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content), Palette.Text,
                    Modifier.fillMaxWidth(), game = game,
                )
            }
        }
    }
}

@Composable
private fun Banner(s: Spot, w: Dp, h: Dp, modifier: Modifier) {
    val moving = Store.settings.look.kenBurns
    Box(
        modifier.size(w, h).graphicsLayer {
            shape = RoundedCornerShape(Radius.XL); clip = true; shadowElevation = 20f * density; ambientShadowColor = s.color; spotShadowColor = s.color
        }.background(lerp(s.color, Palette.Night, 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            s.subject != null -> SubjectWash(s.color, true, Modifier.fillMaxSize().artGround(lerp(s.color, Color.White, 0.25f)))
            s.hero != null -> KenBurns(rememberSizedRequest(s.hero, 1280), Modifier.fillMaxSize(), moving = moving)
            // The covers turn by under its colour: any of them may be white.
            s.wall -> CoverWall(s.games, s.color, Modifier.fillMaxSize().artGround(lerp(lerp(s.color, Palette.Night, 0.45f), Color.White, 0.45f)), moving = Flair.floating)
            // Its bands are on the side away from the icon, in right to left too.
            else -> {
                val rtl = isRtl
                val light = remember(s.color, rtl) { sweepLight(s.color, lerp(s.color, Palette.Night, 0.45f), rtl) }
                ColorSweep(s.color, Modifier.fillMaxSize().artGround(light).glyphEcho(s.glyph).mirroredInRtl())
            }
        }
        // The name is large and reads sooner than the line under it.
        val title = rememberArtSpot(white = true, every = true, reads = ArtLight.GROUND_LARGE)
        val line = rememberArtSpot(white = true, every = true)
        // A pale color alone (a light theme's) takes dark words and stays as it is: a shade would make mud of it.
        val under = lerp(s.color, Palette.Night, 0.45f)
        val dark = if (s.subject == null && s.hero == null && !s.wall) remember(s.color, under) { sweepInk(s.color, under) } else null
        if (dark == null) Box(Modifier.fillMaxSize().sideShade(title, line))
        val textTitle = s.style?.logo == io.github.zahakj.tandem.data.FolderStyle.LOGO_TEXT
        when {
            textTitle -> ArtWords { FolderTitle(s.title, s.style ?: io.github.zahakj.tandem.data.FolderStyle.DEFAULT, Modifier.widthIn(max = w * 0.8f).heightIn(max = h * 0.6f)) }
            s.subject != null -> Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(rememberSizedRequest(s.subject, 900), null, Modifier.weight(1.1f).fillMaxHeight(), contentScale = ContentScale.Fit)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { BannerName(s, h, title, line, dark) }
            }
            s.logo != null && s.hero != null -> AsyncImage(rememberSizedRequest(s.logo, 900), s.title, Modifier.fillMaxWidth(0.66f).heightIn(max = h * 0.5f), contentScale = ContentScale.Fit)
            else -> Row(Modifier.fillMaxSize().padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.coverCard || s.art == null) CoverCard(s, h * 0.6f) else BigIcon(s.art, s.color, h * 0.54f, s.style)
                Spacer(Modifier.width(22.dp))
                Box(Modifier.weight(1f)) { BannerName(s, h, title, line, dark) }
            }
        }
    }
}

/** The item's logo, or its name and what it is, on the banner. */
@Composable
private fun BannerName(s: Spot, h: Dp, title: ArtSpot, facts: ArtSpot, /** The words' color on a pale banner. */ dark: Color? = null) {
    if (s.logo != null) return AsyncImage(rememberSizedRequest(s.logo, 900), s.title, Modifier.fillMaxWidth(0.94f).heightIn(max = h * 0.5f), contentScale = ContentScale.Fit)
    Column {
        Text(s.title, Modifier.placeArtSpot(title), style = MaterialTheme.typography.headlineSmall.copy(fontSize = 27.sp, lineHeight = 32.sp).forNames().let { if (dark == null) it.onArt() else it }, color = dark ?: Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val line = listOf(s.type, s.detail).filter { it.isNotBlank() }.joinToString(" · ")
        if (line.isNotEmpty() && dark != null) Text(line, style = MaterialTheme.typography.titleSmall, color = dark.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        else if (line.isNotEmpty()) ArtWords(spot = facts, pane = false) { Text(line, style = MaterialTheme.typography.titleSmall.artText(), color = artWhite(0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** The game to go on with: its cover, its name and how far you are. A tap opens it, as on a cover under the row. */
@Composable
private fun GoOnCard(game: Game, modifier: Modifier) {
    val played = game.meta.playSeconds
    val last = game.meta.lastPlayed
    Row(
        modifier.background(Palette.Card.copy(alpha = 0.9f), RoundedCornerShape(Radius.XL)).pointerInput(game.key) { detectTapGestures { Sounds.select(); Nav.openMenu(game) } }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.fillMaxHeight().aspectRatio(0.76f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(10.dp))) { GameCover(game, 70.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(Tx.s(if (played > 0 || last > 0) R.string.home_strip_continue else R.string.home_spot_hint_play), style = MaterialTheme.typography.labelMedium, color = Palette.Mint, maxLines = 1)
            Text(nameOf(game), style = MaterialTheme.typography.titleMedium.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(
                if (played >= 60) Tx.s(R.string.grid_played_for, formatPlayLong(played)) else null,
                if (last > 0) io.github.zahakj.tandem.Dates.relative(last) else null,
            ).joinParts()
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A system with a hero as the Spotlight shows it, in whatever room it is given (the picture tests give it little). */
@Composable
internal fun HeroSpot(title: String, type: String, detail: String, color: Color, hero: File) =
    ItemSpot(Spot("t:$title", title, type, detail, color, null, hero, null, nameCard = true), { 0f }, { 1f }, 0)

/** A system, folder, collection or app: its colour sweep (or pack hero), the big icon and its name card. */
@Composable
private fun ItemSpot(s: Spot, shift: () -> Float, front: () -> Float, stagger: Int) {
    if (s.subject != null) return SubjectSpot(s, s.subject, shift, front, stagger)
    val slot = LocalScreenSlot.current
    val px = LocalDensity.current.density
    val flow = SwapFx.flow(slot)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = minOf(maxWidth, maxHeight)
        val landscape = maxWidth > maxHeight * 1.2f
        val cardMax = maxWidth * 0.72f
        // A low strip (a card along the bottom has taken part of the screen): the hero whole on one side, clear of the
        // status pill and the hints, and the name beside it, not over what the picture shows.
        if (s.hero != null && landscape && maxHeight < LowSpot) {
            Box(Modifier.fillMaxSize().swapSweep(slot)) { ColorSweep(s.color, Modifier.fillMaxSize()) }
            Row(
                Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp).graphicsLayer { translationX = shift() * size.width * 0.05f; alpha = front() }.testTag("spot-low"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    rememberSizedRequest(s.hero, 1280), s.title, Modifier.weight(1.15f).fillMaxHeight().testTag("spot-low-hero").clip(RoundedCornerShape(20.dp)),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(18.dp))
                Box(Modifier.weight(1f).fillMaxHeight().padding(top = 34.dp + 6.dp + bannerClear(), bottom = SpotHintsHeight + 8.dp), contentAlignment = Alignment.Center) {
                    if (s.nameCard) NameCard(s.title, listOf(s.type, s.detail).filter { it.isNotBlank() }.joinToString(" · "), Modifier.fillMaxWidth().testTag("spot-low-name"), glow = s.color)
                }
            }
            return@BoxWithConstraints
        }
        Box(Modifier.fillMaxSize().swapSweep(slot).parallaxFill(shift, 0.14f)) {
            if (s.hero != null) {
                KenBurns(rememberSizedRequest(s.hero, 1280), Modifier.fillMaxSize(), moving = Store.settings.look.kenBurns)
            } else if (s.wall) {
                CoverWall(s.games, s.color, Modifier.fillMaxSize(), moving = Flair.floating)
            } else {
                ColorSweep(s.color, Modifier.fillMaxSize().drift(s.key.hashCode(), 14.dp).glyphEcho(s.glyph))
            }
        }
        // Clear of the status pill and the now-playing banner under it (top) and the button hints (bottom), with the
        // name card's height taken off first, so the icon shrinks before anything overlaps.
        val top = 14.dp + 34.dp + 6.dp + bannerClear()
        val bottom = 14.dp + SpotHintsHeight + 8.dp
        val nameH = if (!s.nameCard) 0.dp else if (s.blurb.isNotBlank()) 118.dp else 80.dp
        val roomForArt = (maxHeight - top - bottom - nameH - 18.dp).coerceAtLeast(80.dp)
        Column(
            Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = top, bottom = bottom).graphicsLayer { translationX = shift() * size.width * 0.05f },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            val wanted = side * if (landscape) 0.46f else 0.5f
            val big = minOf(wanted, if (s.coverCard || s.art == null) roomForArt / 1.12f else roomForArt)
            // Over a picture that fills the screen the name goes to the bottom, clear of what the picture shows in its
            // middle (many have the logo in it), and the logo or icon keeps the room above it.
            val low = s.hero != null && s.nameCard
            val textTitle = s.style?.logo == io.github.zahakj.tandem.data.FolderStyle.LOGO_TEXT
            // A card with a picture comes over the one before it, as the background does: taking turns, it blinked out at
            // every step. What is read (a logo on a picture, the name) takes turns.
            val card = !textTitle && (s.hero == null || s.logo == null)
            Box((if (low) Modifier.weight(1f).fillMaxWidth() else Modifier).graphicsLayer { if (card) alpha = 1f else fadeWhole(front()) }, contentAlignment = Alignment.Center) { when {
                textTitle -> ArtWords(Modifier.swapArrive(slot, 110f, 0f, -flow * 40f * px, 0.5f, 120f).riseIn(s.key, 0).floating(s.key.hashCode())) {
                    FolderTitle(s.title, s.style ?: io.github.zahakj.tandem.data.FolderStyle.DEFAULT, Modifier.widthIn(max = cardMax).heightIn(max = big))
                }
                s.hero != null && s.logo != null -> AsyncImage(
                    rememberSizedRequest(s.logo, 900), s.title,
                    Modifier.swapArrive(slot, 110f, 0f, -flow * 40f * px, 0.5f, 120f).riseIn(s.key, 0).floating(s.key.hashCode()).fillMaxWidth(Store.settings.look.heroFolderLogoScale.takeIf { it > 0f } ?: 0.72f).heightIn(max = big * 0.7f), contentScale = ContentScale.Fit,
                )
                s.coverCard || s.art == null -> Box(Modifier.swapArrive(slot, 110f, 0f, -flow * 40f * px, 0.5f, 120f).riseIn(s.key, 0, room = ShadowRoom).floating(s.key.hashCode(), bob = 5.dp)) { CoverCard(s, big * 1.12f) }
                else -> Box(Modifier.swapArrive(slot, 110f, 0f, -flow * 40f * px, 0.5f, 120f).riseIn(s.key, 0, room = ShadowRoom).floating(s.key.hashCode())) { BigIcon(s.art, s.color, big, s.style) }
            } }
            if (s.nameCard) {
                Spacer(Modifier.height(if (low) 10.dp else 18.dp))
                val brief = low && s.blurb.length <= 32
                NameCard(s.title, listOf(s.type, s.detail, if (brief) s.blurb else "").filter { it.isNotBlank() }.joinToString(" · "), Modifier.graphicsLayer { alpha = front() }.widthIn(min = 220.dp, max = cardMax).swapArrive(slot, 200f, 0f, 36f * px, 0.96f).riseIn(s.key, stagger, 28.dp, room = ShadowRoom), if (brief) "" else s.blurb, glow = s.color)
            }
        }
    }
}

/** Under this height the Spotlight is a strip: its hero and its name stand side by side. */
internal val LowSpot = 330.dp

/**
 * A system whose hero is its console photo (a cut-out on a wash of its colour): composed instead of stacked, so
 * nothing covers the device. On a screen about as tall as it is wide (the bottom screen) the logo sits small in the
 * status pill's row, the console has the middle and the name card the free space below it; on a wide one the console
 * takes one side and the logo and the name card the other. The wash is the hero's own (its colour, a glow behind the
 * console), drawn here.
 */
@Composable
private fun SubjectSpot(s: Spot, subject: File, shift: () -> Float, front: () -> Float, stagger: Int) {
    val slot = LocalScreenSlot.current
    val px = LocalDensity.current.density
    val flow = SwapFx.flow(slot)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight * 1.45f
        Box(Modifier.fillMaxSize().swapSweep(slot).parallaxFill(shift, 0.14f)) { SubjectWash(s.color, wide, Modifier.fillMaxSize()) }
        val top = 14.dp + 34.dp + 6.dp + bannerClear()
        val bottom = 14.dp + SpotHintsHeight + 8.dp
        val cardMax = if (wide) maxWidth * 0.42f else maxWidth * 0.72f
        val logo = s.logo?.takeIf { s.style?.logo != io.github.zahakj.tandem.data.FolderStyle.LOGO_TEXT }
        val content = Modifier.fillMaxSize().graphicsLayer { translationX = shift() * size.width * 0.05f; alpha = front() }
        @Composable
        fun Console(m: Modifier) = AsyncImage(
            rememberSizedRequest(subject, 1000), null,
            m.swapArrive(slot, 110f, 0f, -flow * 40f * px, 0.5f, 120f).riseIn(s.key, 0).floating(s.key.hashCode(), bob = 5.dp),
            contentScale = ContentScale.Fit,
        )
        @Composable
        fun Card(m: Modifier) = NameCard(
            s.title, listOf(s.type, s.detail).filter { it.isNotBlank() }.joinToString(" · "),
            m.widthIn(min = 200.dp, max = cardMax).swapArrive(slot, 200f, 0f, 36f * px, 0.96f).riseIn(s.key, stagger, 28.dp, room = ShadowRoom), s.blurb, glow = s.color,
        )
        if (wide) {
            Row(content.padding(start = 28.dp, end = 28.dp, top = top, bottom = bottom), verticalAlignment = Alignment.CenterVertically) {
                Console(Modifier.weight(1.1f).fillMaxHeight().padding(end = 18.dp))
                Column(Modifier.weight(0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (logo != null) {
                        AsyncImage(
                            rememberSizedRequest(logo, 900), s.title,
                            Modifier.fillMaxWidth(0.9f).heightIn(max = 110.dp).riseIn(s.key, stagger, 20.dp), contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                    if (s.nameCard) Card(Modifier)
                }
            }
        } else {
            Column(content.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = bottom), horizontalAlignment = Alignment.CenterHorizontally) {
                // In the status pill's row, on the other side of it: small, never over the console.
                Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.CenterStart) {
                    if (logo != null) AsyncImage(
                        rememberSizedRequest(logo, 700), s.title,
                        Modifier.fillMaxWidth(0.5f).fillMaxHeight().riseIn(s.key, stagger, 12.dp), contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                    )
                }
                Spacer(Modifier.height(6.dp + bannerClear()))
                Console(Modifier.fillMaxWidth().weight(1f))
                if (s.nameCard) {
                    Spacer(Modifier.height(10.dp))
                    Card(Modifier)
                }
            }
        }
    }
}

/** The hero's wash, drawn: the colour lighter at the top and deeper at the bottom, a glow where the console sits. */
@Composable
private fun SubjectWash(color: Color, wide: Boolean, modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val top = lerp(color, Color.White, 0.06f)
            val bottomC = lerp(color, Color.Black, 0.6f)
            val glow = lerp(color, Color.White, 0.45f)
            val centre = Offset(size.width * (if (wide) 0.3f else 0.5f), size.height * 0.48f)
            val radius = maxOf(size.width, size.height) * 0.5f
            val wash = Brush.verticalGradient(listOf(top, bottomC))
            val halo = Brush.radialGradient(listOf(glow.copy(alpha = 0.45f), glow.copy(alpha = 0f)), centre, radius)
            onDrawBehind {
                drawRect(wash)
                drawRect(halo)
            }
        },
    )
}

/**
 * An empty spot on the grid: no colour sweep, only the wallpaper, a small soft "+" and a quiet line saying what A
 * does there. The same for every spot, so moving between them changes nothing here.
 */
@Composable
private fun EmptySpotCard(front: () -> Float) {
    val carrying = IconGrid.moving?.carried == true
    val line = Palette.Text
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top = 14.dp + 34.dp + 6.dp + bannerClear()
        val bottom = 14.dp + SpotHintsHeight + 8.dp
        val cardMax = maxWidth * 0.8f
        Column(
            Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = top, bottom = bottom).graphicsLayer { alpha = front() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(44.dp).drawWithCache {
                    val w = 2.dp.toPx()
                    val arm = size.minDimension * 0.32f
                    val c = Offset(size.width / 2f, size.height / 2f)
                    onDrawBehind {
                        drawCircle(line, radius = size.minDimension / 2f, alpha = 0.06f)
                        drawLine(line.copy(alpha = 0.45f), c - Offset(arm, 0f), c + Offset(arm, 0f), w, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(line.copy(alpha = 0.45f), c - Offset(0f, arm), c + Offset(0f, arm), w, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                },
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.widthIn(max = cardMax).background(Palette.Card.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(Tx.s(R.string.home_spot_empty), style = MaterialTheme.typography.titleMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    Tx.s(if (carrying) R.string.home_spot_empty_paste else R.string.home_spot_empty_add),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted.copy(alpha = 0.8f), maxLines = 2,
                    overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}


/**
 * A game, like a title card: its art covering the whole screen (the best picture for this shape, slowly moving),
 * and in the lower left its animated logo (or its name), a row of chips and a few lines introducing it. The art fades
 * into the system's deepened colour towards that corner, so the words read on any picture without a dark band. Each
 * piece arrives in turn: the art, the logo popping in, then the chips and the words rising after it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameSpot(s: Spot, game: Game, shift: () -> Float, front: () -> Float) {
    val slot = LocalScreenSlot.current
    val px = LocalDensity.current.density
    val resumable = RunningGames.list.any { it.game?.key == game.key }
    val meta = game.meta
    val scope = rememberCoroutineScope()
    val along = LocalAlongPage.current
    // What the art fades into: the system's own colour, deepened. It comes up with the picture, so until the picture
    // is in, the last game's art stays in view instead of a block of colour.
    val under = remember(game.key) { Animatable(0f) }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val card = androidx.compose.ui.unit.IntSize(constraints.maxWidth, constraints.maxHeight)
        val wide = maxWidth > maxHeight * 1.3f
        Box(Modifier.fillMaxSize().swapSweep(slot).graphicsLayer { alpha = under.value }.background(lerp(s.color, Palette.Night, 0.84f)))
        // Once the art and the colour under it are in, nothing of the wallpaper shows: a video there holds its frame.
        val opaque by remember(game.key) { androidx.compose.runtime.derivedStateOf { under.value >= 0.999f } }
        WallpaperCover.Cover(slot, opaque)
        val fade = CardFade(lerp(s.color, Palette.Night, 0.84f), wide, maxWidth / maxHeight.coerceAtLeast(1.dp), isRtl)
        val shade = rememberWordShade(game.key, fade)
        androidx.compose.runtime.CompositionLocalProvider(LocalWordShade provides shade) {
            HeroArt(
                game, Modifier.fillMaxSize().swapSweep(slot).parallaxFill(shift, 0.1f).introFade(wide, shade),
                onShown = { shade.shown = true; scope.launch { if (along && PageAlong.settled) under.snapTo(1f) else under.animateTo(1f, Motion.timed(160)) } },
            )
        }
        // What the strip of its play leaves for the logo and the words.
        val maxHeight = maxHeight - playStripRoom(game)
        // Below the status pill (and the now-playing banner under it), above the button hints.
        val top = 14.dp + 34.dp + 6.dp + bannerClear()
        val bottom = 14.dp + SpotHintsHeight + 10.dp
        val textW = if (wide) minOf(maxWidth * 0.58f, 540.dp) else maxWidth - 44.dp
        val logoBox = maxHeight - top - bottom - (if (wide) 150.dp else 190.dp)
        // The status pill's own height (Pip, 30 dp, and 5 dp round).
        val pill = 40.dp
        // Beside the pile, never under it.
        val logoW = if (hasCapturePile(game)) minOf(textW, maxWidth - 66.dp - CapturePileWidth) else textW
        Column(
            Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = top, bottom = bottom)
                .graphicsLayer { translationX = shift() * size.width * 0.04f; fadeWhole(front()) }.gameWords()
                .swapArrive(slot, 200f, 0f, 36f * px, 0.96f),
            verticalArrangement = Arrangement.Bottom,
        ) {
            val logo: @Composable () -> Unit = {
                AnimatedLogo(
                    game, maxWidth = if (wide) minOf(textW * 0.8f, 400.dp, logoW) else minOf(textW * 0.85f, 360.dp, logoW),
                    maxHeight = logoBox.coerceIn(70.dp, if (wide) 150.dp else 130.dp), entranceDelayMs = 70,
                )
                Spacer(Modifier.height(14.dp))
            }
            // A name in letters is a word like the rest; a logo has its own shadow.
            val drawn = hasLogo(game)
            if (drawn) logo()
            // Where the words rest, as shares of the card: they stand on its foot, so their own height says it, and nothing
            // that moves the card does.
            Column(Modifier.onSizeChanged { shade.rest(restingAt(it, card, 22 * px, with(density) { bottom.toPx() }, fade.rtl)) }) {
            if (!drawn) logo()
            // The facts as one quiet line on the art (as on the details screen), not a row of coloured pills, with
            // the studio and players while they fit, and Running (or what you have played of it); its trophies and play
            // status share one short line under it.
            FactsLine(
                game, MaterialTheme.typography.labelLarge.onArt(), Color.White.copy(alpha = 0.9f),
                Modifier.widthIn(max = textW).riseIn(game.key, delayMs = 150, distance = 14.dp, fromScale = 0.96f),
                extra = if (resumable) Tx.s(R.string.home_spot_running) else null,
            )
            // Its colours on what the shade leaves behind them: paler only where one would not read there.
            Box(Modifier.widthIn(max = textW).padding(top = 4.dp)) {
                TrophyStatusLine(
                    game, MaterialTheme.typography.labelLarge.onArt(), onArt = true, lightWords = true, ground = { shade.ground },
                    modifier = Modifier.riseIn(game.key, delayMs = 170, distance = 14.dp, fromScale = 0.96f),
                )
            }
            if (hasPlayStrip(game)) PlayStrip(game, Modifier.padding(top = 10.dp).width(minOf(textW, 420.dp)).height(PlayStripHeight).riseIn(game.key, delayMs = 180, distance = 12.dp, fromScale = 0.97f)) { PlayPageUi.show(game) }
            // On this week's board: why it is there, large, with the facts behind it, in place of the story.
            if (WeekBoardOn.pickOf(game) != null) {
                Column(
                    Modifier.widthIn(max = textW).padding(top = 10.dp).riseIn(game.key, delayMs = 190, distance = 12.dp, fromScale = 0.97f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) { WeekReason(game, onArt = true, large = true, white = true) }
                return@Column
            }
            val intro = remember(meta.description) { storyLine(meta.description) }
            if (intro != null) {
                // A few whole lines; the rest scrolls by itself once the highlight rests, and R3 or a tap reads it all.
                ClippedStory(
                    intro, MaterialTheme.typography.bodyLarge.onArt().copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                    Color.White.copy(alpha = 0.92f),
                    Modifier.widthIn(max = textW).padding(top = 6.dp).riseIn(game.key, delayMs = 210, distance = 12.dp, fromScale = 0.97f),
                    game = game, lines = if (wide) 3 else 4,
                )
            }
            }
        }
        // The player's own pictures of it, on the art's free corner: as far from the status pill as from the edge.
        if (Store.settings.look.capturePile) CapturePile(game, Modifier.align(Alignment.TopEnd).padding(end = 22.dp, top = 14.dp + pill + 22.dp + bannerClear()).graphicsLayer { alpha = front() })
    }
}

private val Spaces = Regex("""\s+""")

/** Where words of [size] rest on [card] (0 to 1): [side] px from the side they start on, [foot] px over its foot. */
internal fun restingAt(size: androidx.compose.ui.unit.IntSize, card: androidx.compose.ui.unit.IntSize, side: Float, foot: Float, rtl: Boolean): androidx.compose.ui.geometry.Rect {
    val w = card.width.coerceAtLeast(1).toFloat(); val h = card.height.coerceAtLeast(1).toFloat()
    val l = if (rtl) w - side - size.width else side
    return androidx.compose.ui.geometry.Rect(l / w, (h - foot - size.height) / h, (l + size.width) / w, (h - foot) / h)
}

/**
 * Fades the art into what is behind it towards the lower side the words start from, where the logo and the words sit: on a
 * wide screen a soft corner (the top and the far side stay bright), on a narrow one along the bottom. On art too bright for
 * the words [shade] makes it deeper there, from the art's own first frame.
 */
internal fun Modifier.introFade(wide: Boolean, shade: WordShade, /** How far the art itself has come in. */ there: () -> Float = { 1f }): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithCache {
        fun of(stops: Array<Pair<Float, Float>>) = Array(stops.size) { i -> stops[i].first to Color.Black.copy(alpha = stops[i].second) }
        val mask = if (wide) Brush.radialGradient(
            *of(CardFade.Corner), center = Offset(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width else 0f, size.height),
            radius = maxOf(size.width * 0.82f, size.height * 1.2f),
        ) else Brush.verticalGradient(*of(CardFade.Foot))
        val deeper = shade.brush(size)
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            if (deeper != null) (shade.alpha() * there()).let { if (it > 0.004f) drawRect(deeper, alpha = it) }
        }
    }

/**
 * The item's colour swept in from the right in three soft bands, with a faint dot grid on the left (drawn once per
 * size and colour; nothing is built per frame).
 */
@Composable
fun ColorSweep(color: Color, modifier: Modifier = Modifier) {
    val dotGap = with(LocalDensity.current) { 16.dp.toPx() }
    val dotR = with(LocalDensity.current) { 1.3.dp.toPx() }
    Box(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            fun band(dx: Float): Path = Path().apply {
                moveTo(w * (0.6f + dx), 0f)
                cubicTo(w * (0.36f + dx), h * 0.3f, w * (0.74f + dx), h * 0.58f, w * (0.5f + dx), h)
                lineTo(w, h); lineTo(w, 0f); close()
            }
            val b1 = band(0f)
            val b2 = band(0.12f)
            val b3 = band(0.24f)
            val c1 = lerp(color, Color.Black, 0.08f)
            val c2 = lerp(color, Color.White, 0.16f)
            val c3 = lerp(color, Color.White, 0.32f)
            val dots = Path()
            var y = dotGap
            while (y < h) {
                var x = dotGap
                while (x < w * 0.5f) {
                    dots.addOval(androidx.compose.ui.geometry.Rect(Offset(x, y), dotR))
                    x += dotGap
                }
                y += dotGap
            }
            val dotBrush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), center = Offset(w * 0.22f, h * 0.35f), radius = w * 0.4f,
            )
            onDrawBehind {
                drawPath(dots, dotBrush)
                drawPath(b1, c1)
                drawPath(b2, c2.copy(alpha = 0.9f))
                drawPath(b3, c3.copy(alpha = 0.85f))
            }
        },
    )
}

/** What [ColorSweep] in [color] over [under] is made of, from the side its words start on. */
private fun sweepBands(color: Color, under: Color): List<Color> {
    val b1 = lerp(color, Color.Black, 0.08f)
    val b2 = lerp(b1, lerp(color, Color.White, 0.16f), 0.9f)
    return listOf(under, b1, b2, lerp(b2, lerp(color, Color.White, 0.32f), 0.85f))
}

/**
 * The dark color for words on [ColorSweep] in [color] over [under]: where its ground is too pale for white ones, and the bands
 * a long name runs into are too. Null: they are white.
 */
internal fun sweepInk(color: Color, under: Color): Color? {
    val dark = readableOn(Color.White)
    fun reads(on: Color) = Contrast.ratio(Contrast.over(dark.copy(alpha = 0.85f), on), on)
    return dark.takeIf { Contrast.ratio(Color.White, under) < Contrast.LARGE && reads(under) >= Contrast.BODY && sweepBands(color, under).all { reads(it) >= Contrast.LARGE } }
}

/** How light [ColorSweep] in [color] over [under] is, place by place: words on it ask only about the bands they reach. */
internal fun sweepLight(color: Color, under: Color, rtl: Boolean): ArtLight {
    val w = ArtLight.COLS * 2; val h = ArtLight.ROWS
    // Where the first band begins at each height, as ColorSweep draws it.
    val edge = FloatArray(h) { y ->
        val at = (y + 0.5f) / h
        var t = 0f
        while (t < 1f) { val u = 1f - t; if (3 * u * u * t * 0.3f + 3 * u * t * t * 0.58f + t * t * t >= at) break; t += 0.01f }
        val u = 1f - t
        u * u * u * 0.6f + 3 * u * u * t * 0.36f + 3 * u * t * t * 0.74f + t * t * t * 0.5f
    }
    val bands = sweepBands(color, under).map { it.toArgb() }
    return ArtLight.of(IntArray(w * h) { i ->
        val x = (i % w + 0.5f) / w
        val past = (if (rtl) 1f - x else x) - edge[i / w]
        bands[if (past < 0f) 0 else if (past < 0.12f) 1 else if (past < 0.24f) 2 else 3]
    }, w, h)
}

/** The icon, big, with a soft shadow in its own colour. */
@Composable
internal fun BigIcon(art: TileArt, color: Color, size: Dp, style: io.github.zahakj.tandem.data.FolderStyle? = null, shadow: Boolean = true) {
    val corner = size * Store.settings.look.gridRoundness.coerceIn(0.08f, 0.5f)
    val shape = FolderLooks.shape(style, size, corner)
    if (TileFaces.isFree(style, art)) { Box(Modifier.size(size)) { TileArtView(art, size, corner = 0f, free = true) }; return }
    Box(
        Modifier.size(size).graphicsLayer {
            this.shape = shape; clip = true; shadowElevation = if (shadow) 22f * density else 0f
            spotShadowColor = Color.Black; ambientShadowColor = color
        },
    ) { TileArtView(art, size, corner = FolderLooks.cornerShare(style, size, corner)) }
}

/** A folder of games: its colour and a fan of covers, as one big rounded card (its name is on the card below). */
@Composable
internal fun CoverCard(s: Spot, size: Dp, shadow: Boolean = true) {
    val covers = fromLibrary(s.key, s.games) { coversOf(s.games, 3) }
    val deep = lerp(s.color, Palette.Night, 0.5f)
    Box(
        Modifier.size(size).graphicsLayer { shape = rounded(size * 0.16f); clip = true; shadowElevation = if (shadow) 20f * density else 0f }
            .background(Brush.verticalGradient(0f to lerp(s.color, Color.White, 0.12f), 1f to lerp(s.color, deep, 0.7f))),
    ) {
        if (covers.isEmpty()) {
            // No covers to fan out: its initials on its colour (never a bare folder symbol).
            val initials = s.title.split(' ', '-', '_').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
            TileArtView(TileArt.Monogram(initials, s.color), size)
        } else {
            // Art only: the name and count are on the name card under it, once.
            CoverFan(covers, spread = 1.3f, modifier = Modifier.fillMaxSize().padding(horizontal = size * 0.16f, vertical = size * 0.2f))
        }
    }
}

/**
 * [content], the details of the highlighted item, or while a held D-pad runs past others a light card of each in its
 * place: its tile's picture, already drawn on the other screen, and its name, where the details have theirs. The
 * details take over as the highlight rests ([Selection.passing]). What isn't the item's (the status pill, the hints, the
 * wallpaper) stays as it is. A page left in passing takes the light card along; turned round, it
 * stays until the page is all back, and only then makes way.
 */
@Composable
internal fun PassedBy(content: @Composable () -> Unit) {
    val along = LocalAlongPage.current
    val p = if (along) PageAlong.untilBack(Selection.passing) else Selection.passing
    val shown = animateFloatAsState(if (p != null) 1f else 0f, if (along && PageAlong.turning) snap() else Motion.timed(if (p != null) 60 else 110, easing = Motion.Prompt), label = "passing")
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - shown.value }) { content() }
    PassingCard(rememberLatest(p)) { shown.value }
}

/** How large the tile's own picture is drawn before the card scales it: as on the grid, so nothing is decoded for a card. */
private val PassingArt = 96.dp

@Composable
private fun PassingCard(p: Selection.Passing?, shown: () -> Float) {
    if (p == null) return
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = shown() }) {
        if (p.art != null) ColorSweep(p.color, Modifier.fillMaxSize())
        val top = 14.dp + 34.dp + 6.dp + bannerClear()
        val bottom = 14.dp + SpotHintsHeight + 8.dp
        val big = minOf(minOf(maxWidth, maxHeight) * if (maxWidth > maxHeight * 1.2f) 0.46f else 0.5f, (maxHeight - top - bottom - 98.dp).coerceAtLeast(80.dp))
        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = top, bottom = bottom), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (p.art != null) {
                Box(Modifier.size(big), contentAlignment = Alignment.Center) {
                    Box(Modifier.requiredSize(PassingArt).graphicsLayer { scaleX = big / PassingArt; scaleY = scaleX }) { BigIcon(p.art, p.color, PassingArt) }
                }
                Spacer(Modifier.height(18.dp))
            }
            NameCard(p.title, p.kind, Modifier.widthIn(min = 220.dp, max = this@BoxWithConstraints.maxWidth * 0.72f), glow = p.color)
        }
    }
}

/** How far the shadow of the big icon and of the name card reaches. */
private val ShadowRoom = 40.dp

/** The rounded name card under the icon. */
@Composable
private fun NameCard(title: String, detail: String, modifier: Modifier, blurb: String = "", glow: Color = Color.Black) {
    Column(
        // A soft glow in the item's own colour round the card, under its shadow.
        modifier.graphicsLayer { shape = RoundedCornerShape(Radius.XL); clip = true; shadowElevation = 16f * density; ambientShadowColor = glow; spotShadowColor = glow }
            .background(Palette.Card.copy(alpha = 0.94f)).padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (blurb.isNotBlank()) Text(blurb, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Text.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Pip, the radios, battery and time, in a small pill. [readouts]: false where the home above shows battery and time. */
@Composable
internal fun StatusPill(modifier: Modifier, readouts: Boolean = true) {
    val now by rememberMinute()
    val show = Store.settings.look.batteryShow
    val charge = rememberCharge(readouts && show != io.github.zahakj.tandem.data.BatteryShow.OFF)
    val time = if (readouts) Clock.format(now) else null
    // Pip always shows, even with no battery or clock.
    Row(
        modifier.background(Palette.Card.copy(alpha = 0.9f), BarShape).padding(start = 9.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Tandem's logo: Pip, blinking and glancing the way you move.
        Pip(30.dp, bounce = false)
        RadioStatusIcons(18.dp)
        charge?.let { BatteryReadout(it, show, MaterialTheme.typography.titleSmall, icon = 18.dp, ink = Palette.Mint) }
        if (time != null) Text(time, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

/** Room under the status pill for the now-playing banner while it shows (it does for anything but a game). */
private fun bannerClear(): Dp = if (nowPlaying() != null) NowPlayingBannerHeight + 6.dp else 0.dp

/** The height of the button hints bar. */
private val SpotHintsHeight = 36.dp

/**
 * Slides a full-screen background layer sideways by [share] of its width while [shift] (-1..1) runs, and zooms it
 * just enough that its edges never come into view.
 */
private fun Modifier.parallaxFill(shift: () -> Float, share: Float): Modifier = graphicsLayer {
    val v = shift()
    translationX = v * size.width * share
    val s = 1f + 2f * share * kotlin.math.abs(v)
    scaleX = s; scaleY = s
}

/**
 * The details' own button hints, in one place and one look whatever is highlighted (a game, a system, an app) and
 * whatever is open ([KeyHintBar]): in the middle of the foot. On a page B goes back.
 */
@Composable
fun HintBar(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    KeyHints.Details()
    // While a page leaves, the row stays as that page had it: another button in it would move everything above.
    // Nor does it get another once the highlight has left what it is about: it goes as it was.
    val item = LocalDetailsOf.current ?: Selection.current
    val still = item == Selection.current
    val back = PageAlong.held(still, PageAlong.kept(!ScreenRoles.alone && (Nav.route != Route.Home || FolderPopup.said != null) && HintsBelow.content == null))
    // On the home itself, only what is said nowhere else; a row with nothing left is not there.
    val home = !ScreenRoles.alone && Nav.route == Route.Home && FolderPopup.said == null && !IconGrid.folderStands && HintsBelow.content == null && IconGrid.moving == null
    val elsewhere = PageAlong.held(still, PageAlong.kept(if (home) HomeHints.saidElsewhere(item) else emptySet()))
    KeyHintBar(modifier.testTag("hint-pill").goneWhenEmpty(14.dp)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalHintsAway provides elsewhere) {
            content()
            if (PageAlong.kept(HomeExtras.recentUp && Nav.route == Route.Home)) ButtonHint("L2", Tx.s(R.string.home_recent_hint_hide), Palette.Lavender)
        }
        if (back) ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
    }
}

/** What the buttons do for [selected], where its page isn't [SpotlightView]'s own (a present's, BottomScreen.kt). */
@Composable
internal fun SpotlightHints(selected: Selected, modifier: Modifier) {
    val spot = fromLibrary(selected, IconGrid.spot, IconPacks.version, Privacy.view, Lang.revision.intValue) { spotFor(selected, IconGrid.spot) } ?: return
    SpotHints(spot, modifier)
}

/** What the buttons do for this item. */
@Composable
internal fun SpotHints(s: Spot, modifier: Modifier) {
    // The top screen has handed its own hints down (a folder open on the icon grid): what A does here, then those.
    val below = PageAlong.kept(HintsBelow.content)
    val ownsA = PageAlong.kept(HintsBelow.ownsA)
    if (below != null) return HintBar(modifier) {
        // A row with its own A (a setting's) gets no second one.
        if (!ownsA && (s.game != null || s.app != null || !s.empty)) {
            val resumable = s.game != null && RunningGames.list.any { it.game?.key == s.game.key }
            ButtonHint("A", ShopWords.press(s.game.takeIf { s.app == null }) ?: Tx.s(if (s.app != null || s.game == null) R.string.home_spot_hint_open else if (resumable) R.string.home_spot_hint_resume else R.string.home_spot_hint_play), Palette.Mint)
        }
        below()
    }
    // A tile in hand: A puts it down and B takes it back, whatever the tile is.
    if (IconGrid.moving != null && !s.empty) return HintBar(modifier) {
        ButtonHint("A", dropWord(), Palette.Mint)
        ButtonHint("B", Tx.s(R.string.grid_hint_cancel), Palette.Lavender)
    }
    HintBar(modifier) {
        if (s.app != null) {
            AppHints(s.app)
        } else if (s.empty) {
            ButtonHint("A", Tx.s(if (IconGrid.moving?.carried == true) R.string.home_spot_hint_paste else R.string.home_spot_hint_add), Palette.Mint)
            ButtonHint("Y", Tx.s(R.string.home_spot_hint_options), Palette.Butter, glyph = Glyph.Menu)
            if (PageAlong.kept(xSwapHint())) ButtonHint("X", Tx.s(R.string.home_spot_hint_swap), Palette.Sky, glyph = Glyph.SwapScreens)
            if (PageAlong.kept(ScreenRoles.xSwaps())) StickSearchHint()
        } else if (s.game != null && WeekBoardOn.pickOf(s.game) != null) {
            // On This week's board: its own buttons (X re-rolls the row there, never swaps the screens).
            val resumable = RunningGames.list.any { it.game?.key == s.game.key }
            ButtonHint("A", ShopWords.press(s.game.takeIf { s.app == null }) ?: Tx.s(if (resumable) R.string.home_spot_hint_resume else R.string.home_spot_hint_play), Palette.Mint)
            ButtonHint("Y", Tx.s(R.string.home_spot_hint_options), Palette.Butter, glyph = Glyph.Menu)
            ButtonHint("X", Tx.s(R.string.week_hint_reroll), Palette.Sky)
            // As a page L1 / R1 still flip to the lists either side; in a popup they do nothing.
            if (!WeekBoardOn.popup) ListSwitchHint()
        } else {
            val resumable = s.game != null && RunningGames.list.any { it.game?.key == s.game.key }
            ButtonHint("A", ShopWords.press(s.game.takeIf { s.app == null }) ?: Tx.s(if (s.game == null) R.string.home_spot_hint_open else if (resumable) R.string.home_spot_hint_resume else R.string.home_spot_hint_play), Palette.Mint)
            // A game still open: Y closes it (twice) where the key does.
            val running = PageAlong.kept(RunningClose.byY(s.game))
            if (running != null) CloseHint(running, Tx.s(R.string.common_close))
            else if (s.menu) ButtonHint("Y", Tx.s(R.string.home_spot_hint_options), Palette.Butter, glyph = Glyph.Menu)
            if (PageAlong.kept(HomeExtras.xSwitches)) ButtonHint("X", Tx.s(R.string.home_resume_hint_switch), Palette.Sky)
            else if (PageAlong.kept(xSwapHint())) ButtonHint("X", Tx.s(R.string.home_spot_hint_swap), Palette.Sky, glyph = Glyph.SwapScreens)
            if (PageAlong.kept(ScreenRoles.xSwaps())) StickSearchHint()
            // What L1 / R1 do here (the groups, the shelves, the zoom, the systems either side), in the same pill.
            ListSwitchHint()
        }
    }
}
