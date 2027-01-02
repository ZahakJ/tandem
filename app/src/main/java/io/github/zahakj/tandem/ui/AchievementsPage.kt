package io.github.zahakj.tandem.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.FeatView
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.ui.AchievementsUi.Zone
import kotlinx.coroutines.delay

/*
 * Achievements on screen. One side has the art of the game in view and says, large, what the highlight is on; the other
 * is the list (AchievementRows.kt). On two screens the list is always on the lower one, where the thumbs are. On one
 * they stand side by side, or on a small square one the art is a band over the list.
 */

/** The page over the home. */
@Composable
internal fun AchievementsPage() {
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }.background(Palette.NightDeep).testTag("achievements")) {
        if (GameFeats.ready) when {
            ScreenRoles.alone -> OnePlace { OneScreen() }
            ScreenRoles.libraryOnBottom -> ListSide(Modifier.fillMaxSize(), ArtForm.Wide)
            else -> ArtSide(Modifier.fillMaxSize(), ArtForm.Wide)
        }
        // Beside the list the art has no buttons at its foot.
        ToolMenuCard(AchievementsUi.MENU, page = true, unlit = if (ScreenRoles.alone) AchievementsUi.artPart else 0f)
    }
}

/** The other screen. */
@Composable
fun AchievementsDeck(modifier: Modifier = Modifier) {
    if (ToolChange.plan == AchievementChoices.plan) { ToolChangeDeck(modifier); return }
    Box(modifier.pointerInput(Unit) { detectTapGestures { } }.background(Palette.NightDeep).testTag("achievements-deck")) {
        if (GameFeats.ready) { if (ScreenRoles.libraryOnBottom) ArtSide(Modifier.fillMaxSize(), ArtForm.Wide) else ListSide(Modifier.fillMaxSize(), ArtForm.Wide) }
        ToolMenuCard(AchievementsUi.MENU, page = false)
    }
}

/** What the art has: a screen of its own, the reading side of the only one, or a band over the list. */
internal enum class ArtForm { Wide, Side, Band }

@Composable
private fun OneScreen() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val across = maxWidth
    val down = maxHeight
    val low = oneNarrow && across < down * 1.5f
    val part = if (across > down * 1.5f) 0.44f else 0.4f
    // No room for the wall beside a list: it is the page, and A opens the list.
    SideEffect { AchievementsUi.wallIsPage = low; AchievementsUi.artPart = if (low) 0f else part }
    if (low && AchievementsUi.wall && AchievementsUi.zone == Zone.Games && AchievementsUi.shelf != null) WallPage()
    else if (low) Column(Modifier.fillMaxSize()) {
        ArtSide(Modifier.fillMaxWidth().height(down * 0.35f), ArtForm.Band)
        ListSide(Modifier.fillMaxWidth().weight(1f), ArtForm.Band)
    } else Row(Modifier.fillMaxSize()) {
        ArtSide(Modifier.width(across * part).fillMaxHeight(), ArtForm.Side)
        ListSide(Modifier.weight(1f).fillMaxHeight(), ArtForm.Side)
    }
}

// ------------------------------------------------------------------------------------------------ the art

/** Dark whatever the look: white words stand on it. */
internal val ArtDark = Color(0xFF0D0C10)

/** A game whose art never says it is in lets go of the one before it after this long. */
private const val ART_WAIT_MS = 1500L

/** Games passed by quicker than this keep the art still: it is that of the game the highlight stops on. */
private const val PASSING_MS = 220L
private const val REST_MS = 130L

/**
 * [g]'s art over the whole place. The one before it stays until the new one is in: never a dark screen between two.
 * [onIn]: the first one is really there. One that never comes is never said to be: what is behind it stays.
 */
@Composable
internal fun HeldArt(g: Game?, onIn: () -> Unit = {}) {
    var at by remember { mutableStateOf(g) }
    val came = remember { longArrayOf(0L) }
    LaunchedEffect(g?.key) {
        val now = SystemClock.uptimeMillis()
        val passing = now - came[0] < PASSING_MS
        came[0] = now
        if (passing) delay(REST_MS)
        at = g
    }
    val here = at ?: return
    val arts = remember { mutableStateListOf(here) }
    var whole by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(false) }
    if (arts.last().key != here.key) SideEffect {
        // Passed by before it was in: it never shows.
        if (arts.size > 1) arts.removeAt(arts.lastIndex)
        if (arts.last().key != here.key) arts.add(here)
    }
    LaunchedEffect(whole, here.key) {
        if (whole != here.key) return@LaunchedEffect
        if (!Motion.still) delay(320)
        while (arts.size > 1) arts.removeAt(0)
    }
    LaunchedEffect(here.key) { delay(ART_WAIT_MS); whole = here.key }
    LaunchedEffect(shown) { if (shown) onIn() }
    CompositionLocalProvider(LocalArtAtOnce provides Motion.still) {
        for (a in arts) key(a.key) { HeroArt(a, Modifier.fillMaxSize(), video = false, onShown = { whole = a.key; shown = true }) }
    }
}

/** The game played last, for a page that has none of its own to show. */
@Composable
private fun lastGame(): Game? = remember(Libraries.all, Privacy.view) { Libraries.games.filter { !Privacy.isHidden(it) }.maxByOrNull { PlayFacts.lastPlayed(it) } }

/** Dark where the words over a game's art stand. */
@Composable
internal fun ArtShade(form: ArtForm) {
    val rtl = isRtl
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val w = size.width; val h = size.height
        fun c(a: Float) = ArtDark.copy(alpha = a)
        val across = if (form != ArtForm.Wide) null else Brush.horizontalGradient(0f to c(0.88f), 0.34f to c(0.62f), 0.7f to c(0f), startX = if (rtl) w else 0f, endX = if (rtl) 0f else w)
        val up = when (form) {
            ArtForm.Wide -> Brush.verticalGradient(0.42f to c(0f), 1f to c(0.72f))
            ArtForm.Side -> Brush.verticalGradient(0f to c(0.55f), 0.26f to c(0.12f), 0.44f to c(0.24f), 1f to c(0.92f))
            ArtForm.Band -> Brush.verticalGradient(0f to c(0.25f), 1f to c(0.88f))
        }
        val corner = if (form == ArtForm.Band) null else Brush.radialGradient(listOf(c(0.78f), c(0f)), Offset(if (rtl) w else 0f, h), w * if (form == ArtForm.Wide) 0.5f else 1f)
        onDrawBehind { across?.let { drawRect(it) }; drawRect(up); corner?.let { drawRect(it) } }
    })
}

/** The words over the art: white, and until the art is there in the color the look has for its own ground. */
private val LocalArtInk = compositionLocalOf { Color.White }

@Composable
private fun ArtSide(modifier: Modifier, form: ArtForm) = BoxWithConstraints(modifier.clipToBounds().testTag("achievements-art")) {
    val ui = AchievementsUi
    val unlock = if (ui.accounts && !ui.bare) AchievementAccounts.recent.getOrNull(AchievementAccounts.at - AchievementAccounts.ACCOUNTS) else null
    val far = unlock?.let { u -> remember(u.key, GameFeats.all) { AchievementAccounts.featOf(u) } }
    val of = (if (unlock != null) far?.let { Libraries.byKey(it.game) } else ui.game) ?: lastGame()
    // The page opens on the breath of the game's own color, and its art comes in over that: never a dark page first.
    val over = rememberArtIn(if (of == null) null else "art")
    val full by remember(over) { derivedStateOf { over.come >= 1f } }
    if (of == null) { Spacer(Modifier.fillMaxSize().background(ArtDark)); ArtShade(form) }
    else { if (!full) JournalWash(of.key); PageArt(of, form, over) }
    val own = washInk.ink
    val ink = if (of == null) Color.White else lerp(own, Color.White, (over.come * 1.8f).coerceAtMost(1f))
    CompositionLocalProvider(LocalArtInk provides ink) { ArtWords(form, unlock, over, dark = of == null) }
}

/** What stands on the art: the words, and the wall of badges. */
@Composable
private fun ArtWords(form: ArtForm, unlock: RecentUnlock?, over: CoverIn, dark: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val ui = AchievementsUi
    val white = LocalArtInk.current
    val u = when (form) { ArtForm.Wide -> maxHeight / 540.dp; ArtForm.Side -> minOf(maxHeight / 540.dp, maxWidth / 420.dp); ArtForm.Band -> maxHeight / 170.dp }.coerceIn(0.62f, 1.5f)
    val side = when (form) { ArtForm.Wide -> 48.dp * u; ArtForm.Side -> 32.dp * u; ArtForm.Band -> 24.dp }
    val big = when (form) { ArtForm.Wide -> 56f; ArtForm.Side -> 42f; ArtForm.Band -> 36f } * u
    val shelf = ui.shelf
    val feat = ui.feat
    // The wall is only there once a game's badges are: until then the page is as it is without it.
    val wall = ui.wall && form != ArtForm.Band && shelf != null && !ui.bare
    val most = if (form == ArtForm.Wide) maxWidth * (if (wall) 0.36f else 0.66f) else Dp.Infinity
    val whole = maxHeight
    val across = maxWidth
    if (wall) {
        // The art stays behind the badges, quiet.
        Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = if (dark) 1f else over.come }.background(ArtDark.copy(alpha = 0.5f)))
        if (form == ArtForm.Wide) Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = side - 6.dp, top = 40.dp * u, bottom = 40.dp * u).width(across * 0.52f), contentAlignment = Alignment.Center) { BadgeWall(shelf!!, ui.wallAt, most = 74.dp * u) }
        else BadgeWall(shelf!!, ui.wallAt, Modifier.padding(horizontal = side - 6.dp).padding(top = 82.dp * u).fillMaxWidth().height(whole * 0.5f), most = 60.dp * u)
    }
    Box(Modifier.fillMaxSize().padding(horizontal = side).padding(top = (if (form == ArtForm.Band) 10.dp else 42.dp) * u, bottom = (if (form == ArtForm.Band) 10.dp else 44.dp) * u)) {
        val words = Modifier.align(Alignment.BottomStart).widthIn(max = most)
        when {
            unlock != null -> {
                if (form != ArtForm.Band) Over(unlock.game, u, true)
                OneFeat(unlock.title, unlock.detail, listOf(unlock.line), unlock.badge, true, false, form, big, u, words)
            }
            ui.accounts && !ui.bare -> Words(AchievementAccounts.name(AchievementAccounts.at), big, form, words, false) {
                ArtLine(AchievementAccounts.line(AchievementAccounts.at), 20f * u, 2)
                if (AchievementAccounts.at == 0) AchievementAccounts.points?.let { ArtLine(it, 17f * u, 1, 0.7f) }
            }
            ui.bare || shelf == null && ui.only == null -> Words(Tx.s(R.string.apps_achievements_title), big, form, words, false) {
                ArtLine(
                    Tx.s(
                        when {
                            !RetroAchievements.enabled && !SteamAchievements.enabled -> R.string.achievements_sign_in
                            AchievementLookUp.running -> R.string.achievements_looking
                            else -> R.string.achievements_empty_how
                        },
                    ),
                    (if (form == ArtForm.Band) 17f else 21f) * u, 3,
                )
            }
            ui.zone == Zone.List && feat != null -> {
                if (form != ArtForm.Band) Over(feat.gameTitle, u, true)
                OneFeat(FeatText.title(feat), FeatText.detail(feat), FeatText.facts(feat), feat.badge, feat.earned, FeatText.secret(feat), form, big, u, words, pictured = !wall)
            }
            // Day by day it says what the highlight is on, and whose it is.
            ui.latest && feat != null -> {
                if (form != ArtForm.Band) Over(Tx.s(R.string.apps_achievements_title), u, false)
                OneFeat(FeatText.title(feat), feat.gameTitle, FeatText.facts(feat), feat.badge, true, false, form, big, u, words)
            }
            else -> {
                if (ui.only == null && form != ArtForm.Band) Over(Tx.s(R.string.apps_achievements_title), u, false)
                Words(shelf?.title ?: ui.game?.title.orEmpty(), big, form, words, true) {
                    if (shelf != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(FeatText.count(shelf), color = white, fontSize = (if (form == ArtForm.Wide) 23f else 20f).times(u).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Spacer(Modifier.width(18.dp * u))
                            PartLine(shelf.part, Modifier.widthIn(max = 210.dp * u).fillMaxWidth().height(4.dp * u), { white.copy(alpha = 0.28f) }) { white }
                        }
                        val next = shelf.next
                        if (form != ArtForm.Band && next != null) Row(Modifier.padding(top = 6.dp * u), horizontalArrangement = Arrangement.spacedBy(11.dp * u)) {
                            ArtLine(Tx.s(R.string.achievements_next), 17f * u, 1, 0.66f)
                            ArtLine(FeatText.title(next), 17f * u, 1, 0.96f, name = true)
                        }
                    }
                }
            }
        }
    }
}

/** The small line at the top: the page's name, or the game an achievement is of. */
@Composable
private fun Over(text: String, u: Float, name: Boolean) = Text(
    text, color = LocalArtInk.current.copy(alpha = 0.88f), fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    style = LocalTextStyle.current.let { if (name) it.forNames() else it },
)

@Composable
internal fun ArtLine(text: String, size: Float, lines: Int, alpha: Float = 0.9f, name: Boolean = false) {
    if (text.isNotBlank()) ShrinkText(text, LocalTextStyle.current.let { if (name) it.forNames() else it }.copy(fontSize = size.sp, lineHeight = (size * 1.32f).sp, fontWeight = FontWeight.SemiBold), maxLines = lines, minScale = 0.8f, color = LocalArtInk.current.copy(alpha = alpha))
}

/** The facts joined so that a second line begins with a fact, never in the middle of one. */
private fun whole(facts: List<String>): String = facts.map { it.replace(' ', '\u00A0') }.joinParts().replace(" · ", "\u00A0· ")

/** The large words at the foot of the art, whole: a long name gets smaller and takes a second line. */
@Composable
private fun Words(title: String, size: Float, form: ArtForm, modifier: Modifier, name: Boolean, under: @Composable () -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(if (form == ArtForm.Band) 2.dp else 6.dp)) {
    ShrinkText(
        title, LocalTextStyle.current.let { if (name) it.forNames() else it }.copy(fontSize = size.sp, lineHeight = (size * 1.12f).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("achievements-title"),
        maxLines = if (form == ArtForm.Band) 1 else 2, minScale = 0.5f, color = LocalArtInk.current,
    )
    under()
}

/** One achievement, large: its picture, its name, how it is earned and what is known of it. */
@Composable
private fun OneFeat(title: String, how: String, facts: List<String>, badge: String, earned: Boolean, secret: Boolean, form: ArtForm, big: Float, u: Float, modifier: Modifier, pictured: Boolean = true) {
    val picture: @Composable (Dp) -> Unit = { FeatBadge(badge, earned, it, secret = secret, plate = Color(0xFF2A2832), mark = Color.White.copy(alpha = 0.7f)) }
    if (form == ArtForm.Band) Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        picture(72.dp * u)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Words(title, big * 0.78f, form, Modifier, true) { }
            ArtLine(how, 15f * u, 2, name = true)
            ArtLine(whole(facts), 13f * u, 2, 0.72f)
        }
    } else Column(modifier) {
        if (pictured) {
            picture((if (form == ArtForm.Wide) 74.dp else 64.dp) * u)
            Spacer(Modifier.height(14.dp * u))
        }
        Words(title, big * 0.93f, form, Modifier, true) {
            ArtLine(how, (if (form == ArtForm.Wide) 22f else 18f) * u, 3, name = true)
            val small = (if (form == ArtForm.Wide) 17f else 15f) * u
            // In the narrow place three facts never fit one line: the first has a line to itself.
            if (form == ArtForm.Side && facts.size > 2) { ArtLine(facts.first(), small, 1, 0.7f); ArtLine(whole(facts.drop(1)), small, 2, 0.7f) } else ArtLine(whole(facts), small, 2, 0.7f)
        }
    }
}

// ------------------------------------------------------------------------------------------------ the list

@Composable
private fun ListSide(modifier: Modifier, form: ArtForm) {
    val ink = rowInk
    val room = textRoom.coerceAtMost(1.4f)
    // On the lower screen six games stand under the page's name, none of them cut.
    val rowH = if (form == ArtForm.Wide) 10.dp + 42.dp * room else 62.dp * room
    // The highlight reaches a little past the words on both sides.
    val inset = 14.dp
    val side = when (form) { ArtForm.Wide -> 32.dp; ArtForm.Side -> 30.dp; ArtForm.Band -> 22.dp } - inset
    val ui = AchievementsUi
    val games = !ui.accounts && ui.zone == Zone.Games
    Column(modifier.background(ink.ground).padding(top = when (form) { ArtForm.Wide -> 30.dp; ArtForm.Side -> 26.dp; ArtForm.Band -> 6.dp }, bottom = if (form == ArtForm.Band) 8.dp else 16.dp)) {
        // On one screen the art beside it already says the page's name.
        if (form == ArtForm.Wide || form == ArtForm.Side && !games && !ui.bare) { Heading(ink, Modifier.padding(horizontal = side + inset)); Spacer(Modifier.height(16.dp)) }
        val list = Modifier.fillMaxWidth().weight(1f).padding(horizontal = side)
        when {
            ui.accounts -> Accounts(ink, rowH, inset, list)
            ui.latest -> Newest(ink, rowH, inset, list)
            games -> Games(ink, rowH, inset, list)
            else -> OneGame(ink, rowH, inset, list, Modifier.padding(horizontal = side + inset), form)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = side + inset).padding(top = if (form == ArtForm.Band) 6.dp else 10.dp), contentAlignment = Alignment.CenterStart) { FitHints(Modifier.awayUnderFront()) { AchievementHints() } }
    }
}

@Composable
private fun Heading(ink: RowInk, modifier: Modifier) {
    val ui = AchievementsUi
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FitText(Tx.s(if (ui.accounts && !ui.bare) R.string.settings_sub_accounts else R.string.apps_achievements_title), LocalTextStyle.current.copy(fontSize = 27.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold), Modifier.weight(1f), color = ink.ink, minScale = 0.6f)
        if (!ui.accounts && ui.zone == Zone.List) ui.shelf?.let { Spacer(Modifier.width(16.dp)); HowFar(it, ink, 90.dp) }
    }
}

@Composable
internal fun HowFar(s: io.github.zahakj.tandem.data.FeatGame, ink: RowInk, line: Dp) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (line > 0.dp) { PartLine(s.part, Modifier.width(line).height(3.dp), { ink.line }) { ink.part }; Spacer(Modifier.width(14.dp)) }
    Text(FeatText.count(s), color = ink.quiet, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.testTag("achievements-count"))
}

@Composable
private fun Games(ink: RowInk, rowH: Dp, inset: Dp, modifier: Modifier) {
    val games = AchievementsUi.data.games
    // The list of the game the highlight rests on has its badges before A opens it.
    val shelf = AchievementsUi.shelf
    // With large text on one screen the name needs the bar's room; "12 of 30" under it says as much.
    val bars = !ScreenRoles.alone || textRoom < 1.2f
    LaunchedEffect(shelf) { delay(PASSING_MS); Badges.want(AchievementsUi.list.take(AHEAD).filter { !FeatText.secret(it) }.map { it.badge }) }
    QuietList("games", games.size, AchievementsUi.gameAt, rowH, ink, modifier, inset = inset, pressed = AchievementsUi.pressed, tag = "achievements-game", onTap = { AchievementsUi.pickGame(it) }) { i, on ->
        val s = games.getOrNull(i) ?: return@QuietList
        QuietRow(s.title, FeatText.state(s), ink, on, rowH, part = if (bars) s.part else null, partW = if (ScreenRoles.alone) 72.dp else 160.dp, names = true) { size ->
            val g = remember(s.game, Libraries.all) { Libraries.byKey(s.game) }
            Box(Modifier.size(size).clip(rounded(size * 0.24f)).background(ink.chip)) { if (g != null) GameCover(g, size, fill = true, still = true) }
        }
    }
}

/** What was earned, across the games, under a plain line for each day. */
@Composable
private fun Newest(ink: RowInk, rowH: Dp, inset: Dp, modifier: Modifier) {
    val ui = AchievementsUi
    val all = ui.data.latest
    val firsts = ui.latestDays
    val lineH = 34.dp * textRoom.coerceAtMost(1.4f)
    val overs = remember(all, firsts, lineH) { val f = firsts.toHashSet(); List(all.size) { if (it in f) lineH else 0.dp } }
    QuietList(
        "latest", all.size, ui.latestAt, rowH, ink, modifier, inset = inset, pressed = ui.pressed, tag = "achievements-latest", onTap = { ui.pickLatest(it) }, overs = overs,
        over = { i ->
            val at = all.getOrNull(i)?.earnedAt ?: 0
            Text(
                if (at > 0) JournalText.date(JournalDays.dayOf(at, JournalData.zone)) else Tx.s(R.string.achievements_earned), Modifier.padding(bottom = 5.dp).testTag("achievements-day"),
                color = ink.quiet, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
        },
    ) { i, on ->
        val f = all.getOrNull(i) ?: return@QuietList
        QuietRow(f.title, f.gameTitle, ink, on, rowH, names = true) { FeatBadge(f.badge, true, it, plate = ink.chip, mark = ink.quiet) }
    }
}

/** The wall as the page, where there is no room for it beside a list: the badges, and the one the highlight is on under them. */
@Composable
private fun WallPage() {
    val ui = AchievementsUi
    val s = ui.shelf ?: return
    val ink = rowInk
    val base = LocalTextStyle.current
    val f = ui.feat
    Column(Modifier.fillMaxSize().background(ink.ground).padding(top = 14.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(s.title, base.forNames().copy(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold), Modifier.weight(1f).testTag("achievements-title"), color = ink.ink, minScale = 0.6f)
            Spacer(Modifier.width(16.dp))
            HowFar(s, ink, 0.dp)
        }
        BadgeWall(s, ui.wallAt, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp).padding(top = 4.dp), page = true, plate = ink.chip, mark = ink.quiet, edge = ink.part, most = 64.dp)
        if (f != null) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FitText(FeatText.title(f), base.forNames().copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold), Modifier.weight(1f), color = ink.ink, minScale = 0.7f)
                Spacer(Modifier.width(14.dp))
                Text(FeatText.end(f), color = if (f.missable && !f.earned) ink.warm else ink.quiet, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            // Two lines whatever it says, so the wall never moves as the highlight walks on it.
            Text(FeatText.detail(f), color = ink.quiet, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 6.dp), contentAlignment = Alignment.CenterStart) { FitHints(Modifier.awayUnderFront()) { AchievementHints() } }
    }
}

@Composable
private fun OneGame(ink: RowInk, rowH: Dp, inset: Dp, modifier: Modifier, head: Modifier, form: ArtForm) {
    val ui = AchievementsUi
    val s = ui.shelf
    if (s == null) {
        Box(modifier.padding(horizontal = inset)) { if (!ui.answered) Note(Tx.s(R.string.accounts_ra_list_asking), "", ink) else if (ui.failed) Note(Tx.s(R.string.accounts_achievements_failed), Tx.s(R.string.accounts_ra_list_failed_text), ink) else Note(Tx.s(R.string.achievements_none), "", ink) }
        return
    }
    Row(head.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FeatViews(s.views, ui.view, ink, Modifier.weight(1f)) { ui.pickView(it) }
        if (form == ArtForm.Band) { Spacer(Modifier.width(14.dp)); HowFar(s, ink, 0.dp) }
    }
    Spacer(Modifier.height(if (form == ArtForm.Band) 4.dp else 12.dp))
    val list = ui.list
    if (list.isEmpty()) { Box(modifier.padding(horizontal = inset).padding(top = 14.dp)) { Note(FeatText.none(ui.view), "", ink) }; return }
    BadgesAhead(list, ui.listAt)
    QuietList(Triple(s.key, ui.view, ui.order), list.size, ui.listAt, rowH, ink, modifier, inset = inset, pressed = ui.pressed, tag = "achievements-row", onTap = { ui.pickFeat(it) }) { i, on ->
        val f = list.getOrNull(i) ?: return@QuietList
        QuietRow(
            FeatText.title(f), FeatText.detail(f), ink, on, rowH, end = if (sign(f)) null else FeatText.end(f), sign = if (sign(f)) FeatText.end(f) else null, warm = f.missable && !f.earned, tick = f.earned && ui.view == FeatView.All, names = true,
        ) { FeatBadge(f.badge, f.earned, it, secret = FeatText.secret(f), plate = ink.chip, mark = ink.quiet) }
    }
}

/** On the only screen a row has no room for these words beside its own: a small sign says them. */
private fun sign(f: io.github.zahakj.tandem.data.Feat) = ScreenRoles.alone && f.missable && !f.earned

/** The badges of the rows about to come into view, asked for before they do. */
@Composable
private fun BadgesAhead(list: List<io.github.zahakj.tandem.data.Feat>, at: Int) {
    val near = (at.coerceAtLeast(0) / AHEAD) * AHEAD
    LaunchedEffect(list, near) { Badges.want(list.subList((near - AHEAD).coerceIn(0, list.size), (near + 3 * AHEAD).coerceAtMost(list.size)).filter { !FeatText.secret(it) }.map { it.badge }) }
}
private const val AHEAD = 10

@Composable
private fun Note(title: String, text: String, ink: RowInk) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, color = ink.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
    if (text.isNotBlank()) Text(text, color = ink.quiet, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
}

/** What the list shows, as plain words; a line under the one in use goes along with L1 and R1. */
@Composable
internal fun FeatViews(views: List<FeatView>, at: FeatView, ink: RowInk, modifier: Modifier, onPick: (FeatView) -> Unit) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val d = LocalDensity.current
    val base = LocalTextStyle.current.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val names = views.map { FeatText.view(it) }
    val whole = constraints.maxWidth.toFloat()
    // All of them whole on one line: a little smaller where a language is long.
    val gapPx = with(d) { 22.dp.toPx() }
    fun wide(st: TextStyle) = names.map { measurer.measure(it, st.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, softWrap = false).size.width.toFloat() }
    val (style, widths, gap) = remember(names, base, whole, d) {
        var by = 1f
        var w = wide(base)
        // Again until it fits: with large text a smaller size does not shrink by as much as it was asked to.
        var tries = 0
        while (tries++ < 6) {
            val all = w.sum() + gapPx * by * (w.size - 1)
            if (all <= whole || by <= 0.5f) break
            by = (by * whole / all * 0.985f).coerceAtLeast(0.5f)
            w = wide(base.copy(fontSize = base.fontSize * by))
        }
        Triple(if (by < 1f) base.copy(fontSize = base.fontSize * by) else base, w, gapPx * by)
    }
    val n = views.indexOf(at).coerceAtLeast(0)
    val x by animateFloatAsState(widths.take(n).sum() + gap * n, Motion.glide(), label = "view-x")
    val w by animateFloatAsState(widths[n], Motion.glide(), label = "view-w")
    val rtl = isRtl
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val high = 2.5.dp.toPx()
            drawRoundRect(ink.part, Offset(if (rtl) size.width - x - w else x, size.height - high), Size(w, high), CornerRadius(high / 2))
        }.padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(with(d) { gap.toDp() }),
    ) {
        views.forEachIndexed { i, v ->
            Box(Modifier.width(with(d) { widths[i].toDp() }).plainTap { onPick(v) }.testTag("achievements-view-${v.name}")) {
                Text(names[i], style = style, fontWeight = if (v == at) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (v == at) ink.ink else ink.quiet, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun Accounts(ink: RowInk, rowH: Dp, inset: Dp, modifier: Modifier) {
    val a = AchievementAccounts
    val bare = AchievementsUi.bare
    val recent = a.recent
    val room = textRoom.coerceAtMost(1.4f)
    val headH = (if (recent.isEmpty()) 92.dp else 50.dp) * room
    QuietList(
        "accounts", a.count, a.at, rowH, ink, modifier, inset = inset, pressed = AchievementsUi.pressed, tag = "achievements-account", onTap = { a.goTo(it) },
        headAt = a.ACCOUNTS, headH = headH,
        head = {
            Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bare && a.none) Text(Tx.s(R.string.achievements_only_reads), color = ink.quiet, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                else if (!bare || recent.isNotEmpty()) {
                    Text(Tx.s(R.string.accounts_achievements_recent), color = ink.quiet, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (recent.isEmpty()) Text(a.noRecent, color = ink.ink, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("achievements-recent-none"))
                }
            }
        },
    ) { i, on ->
        if (i < a.ACCOUNTS) QuietRow(a.name(i), a.line(i), ink, on, rowH, names = true) { AccountPicture(a.picture(i), it, ink) }
        else recent.getOrNull(i - a.ACCOUNTS)?.let { u ->
            QuietRow(u.title, u.game, ink, on, rowH, end = if (u.at > 0) Dates.main(u.at, DateKind.Added) else "", names = true) { FeatBadge(u.badge, true, it, plate = ink.chip, mark = ink.quiet) }
        }
    }
}

@Composable
private fun AccountPicture(url: String, size: Dp, ink: RowInk) = Box(Modifier.size(size).clip(rounded(size * 0.24f)).background(ink.chip), contentAlignment = Alignment.Center) {
    if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else GlyphIcon(Glyph.Key, ink.quiet, Modifier.size(size * 0.5f))
}

/** The buttons, for where the highlight is. */
@Composable
internal fun RowScope.AchievementHints() {
    if (toolMenuHints(AchievementsUi.MENU)) return
    if (ToolChange.plan == AchievementChoices.plan && !ScreenRoles.alone) { ToolChangeHints(); return }
    val ui = AchievementsUi
    if (ui.accounts) ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint, glyph = if (AchievementAccounts.at < AchievementAccounts.ACCOUNTS && AchievementAccounts.picture(AchievementAccounts.at).isBlank()) Glyph.Key else Glyph.Forward)
    else {
        // A day in Latest, a game on the wall.
        if (ui.latest) ButtonHint("L1 R1", Tx.s(R.string.stats_session_day), Palette.Lavender, glyph = Glyph.Calendar)
        else if (ui.zone == Zone.Games && ui.feat != null) ButtonHint("L1 R1", Tx.s(R.string.home_spot_game), Palette.Lavender, glyph = Glyph.Views)
        if (ui.zone == Zone.Games) ButtonHint("A", Tx.s(R.string.home_view_list), Palette.Mint, glyph = Glyph.Rows)
        else {
            if (ui.shelf != null) ButtonHint("L1 R1", Tx.s(R.string.accounts_ra_list_filter), Palette.Lavender, glyph = Glyph.Views)
            if (ui.hints) ButtonHint("A", Tx.s(R.string.accounts_ra_list_hints), Palette.Mint, glyph = Glyph.AskBubble)
        }
        if (ui.game != null) ButtonHint("X", Tx.s(R.string.apps_upnext_play), Palette.Sky, glyph = Glyph.Play)
        ButtonHint("Y", Tx.s(R.string.achievements_more), Palette.Butter, glyph = Glyph.Menu)
    }
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, glyph = Glyph.Back)
}
