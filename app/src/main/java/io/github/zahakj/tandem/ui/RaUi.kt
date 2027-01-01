package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RaList
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.SteamApi
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.launch

/*
 * A RetroAchievements game's achievements (Y › Achievements): the progress in the set, every achievement with its
 * badge, points, rarity and a Missable tag, filters (All · Locked · Unlocked · Missable) and sorts (set order, rarest,
 * most points). A on one opens players' hints for it, fetched then and only then, blurred until asked for again.
 * The pieces (badge, header, hint text) are shared with the in-game page on the bottom screen (RaCompanion.kt).
 *
 * Network: the list is asked for when the popup opens (one call, kept on disk afterwards; what was kept shows at
 * once), X asks again, and an achievement's comments are asked for only on A. Nothing for hidden games, nothing in
 * private mode, nothing while signed out.
 */

/** RetroAchievements' gold, for everything RetroAchievements here, as the progress strip uses it. */
internal val RaColor get() = Palette.Butter

private val greyscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The size badges are decoded at: RetroAchievements' are 64 px, and none is drawn bigger than this. */
private const val BADGE_PX = 96

/** An achievement's badge: coloured once earned, grey and faded while locked. Decoded small, cached by Coil. */
@Composable
internal fun RaBadge(a: RetroAchievements.Achievement, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val request = remember(a.badgeUrl) { ImageRequest.Builder(ctx).data(a.badgeUrl).size(BADGE_PX).build() }
    AsyncImage(
        request, a.title,
        modifier.size(size).clip(rounded(size * 0.2f)).background(Palette.CardHigh).alpha(if (a.earned) 1f else 0.55f),
        colorFilter = if (a.earned) null else greyscale,
    )
}

/** The share of players who have [a], as a label ("2.3 %"), or null when unknown. */
internal fun raRarity(a: RetroAchievements.Achievement, players: Int): String? =
    RaList.share(a, players)?.let { SteamApi.percentLabel(it * 100f) }

/** The line under an achievement: locked, or when it was unlocked and in which mode. */
internal fun raEarnedLine(a: RetroAchievements.Achievement): String {
    if (!a.earned) return Tx.s(R.string.accounts_steam_locked)
    val ms = raDateMs(a.earnedAt)
    return when {
        a.earnedHardcore && ms > 0 -> Tx.s(R.string.accounts_ra_list_hardcore_on, Dates.text(ms, DateKind.Date))
        a.earnedHardcore -> Tx.s(R.string.accounts_ra_list_hardcore_unlocked)
        ms > 0 -> Tx.s(R.string.accounts_steam_unlocked_on, Dates.text(ms, DateKind.Date))
        else -> Tx.s(R.string.accounts_steam_unlocked)
    }
}

/** One comment on an achievement: who and when, then the text, blurred until [revealed]. */
@Composable
internal fun RaComment(c: RaList.Comment, revealed: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        val ms = raDateMs(c.at)
        Text(
            listOfNotNull(c.user.ifBlank { null }, if (ms > 0) Dates.text(ms, DateKind.Date) else null).joinParts(),
            style = MaterialTheme.typography.labelMedium, color = RaColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        // Blurred (and faded, where Android can't blur) until asked for: a hint can give the game away.
        Text(
            c.text, style = MaterialTheme.typography.bodyMedium, color = Palette.Text,
            modifier = if (revealed) Modifier else Modifier.blur(7.dp).alpha(0.35f),
        )
    }
}

object RaUi {
    /**
     * True for a game that can have RetroAchievements: signed in, not hidden, a system with achievements, not a
     * Steam game, and not known to have none (matched to "none" by hand or by an earlier look).
     */
    fun applies(game: Game): Boolean =
        RetroAchievements.enabled && !Privacy.isHidden(game) && !SteamUi.applies(game) &&
            RetroAchievements.consoleId(game.platform.id) != null && RetroAchievements.knownMatch(game) != 0
}

// --- What other players say ----------------------------------------------------------------------------------------

/** Placed in HomeHost, so it opens over any screen. */
@Composable
fun RaCommentsPopup() {
    val about = RaHintsPopup.about
    val shown = rememberLatest(about)
    PanelGuard(about != null)
    InterceptButtons(about != null && TextEntry.request == null) { b ->
        if (b == Button.X) about?.let { RaHintsPopup.more(it) }
        true
    }
    OverlayPanel(about != null, onClose = { RaHintsPopup.close() }) {
        val a = shown ?: return@OverlayPanel
        PanelSurface(Modifier.width(680.dp)) { with(RaHintsPopup) { Body(a) } }
    }
}

/** One achievement and players' comments on it, fetched when it was opened. */
object RaHintsPopup {
    private const val ROUTE = "raach:hints"

    /** The achievement whose comments are up. */
    var about by mutableStateOf<RetroAchievements.Achievement?>(null)
        private set

    /** Comments shown in full: blurred until A (or a tap) asks for them. Per achievement, for the session. */
    private val revealed = mutableStateOf(setOf<Int>())
    /** The comments of the achievement showing, once fetched; null while asking. */
    var page by mutableStateOf<RaList.Page?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    private var forId = 0

    /** A on an achievement: show it, and fetch its comments now (the only time they are fetched). */
    fun open(game: Game, a: RetroAchievements.Achievement) {
        if (Privacy.isHidden(game)) return
        FocusMemory.forget(ROUTE)
        forId = a.id
        page = RetroAchievements.hints.cached(a.id)
        failed = false
        about = a
        Nav.focusTick++
        if (page == null) kotlinx.coroutines.MainScope().launch {
            val p = RetroAchievements.hints.load(a.id)
            if (forId != a.id) return@launch
            page = p
            failed = p == null
        }
    }

    fun close() {
        about = null
        Nav.focusTick++
    }

    /** X, or More: the next page of comments. */
    fun more(a: RetroAchievements.Achievement) {
        if (page?.more != true) return
        kotlinx.coroutines.MainScope().launch {
            val p = RetroAchievements.hints.more(a.id)
            if (forId == a.id && p != null) page = p
        }
    }

    fun isRevealed(id: Int) = id in revealed.value
    fun reveal(id: Int) { revealed.value = revealed.value + id }

    @Composable
    fun ColumnScope.Body(a: RetroAchievements.Achievement) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RaBadge(a, 64.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(a.title, style = MaterialTheme.typography.titleLarge.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (a.description.isNotBlank()) Text(a.description, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(raEarnedLine(a), a.points.takeIf { it > 0 }?.let { Tx.p(R.plurals.achievements_points, it, it) }).joinParts(), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle(Tx.s(R.string.accounts_ra_hints_title), RaColor)
        Spacer(Modifier.height(6.dp))
        val p = page
        val open = isRevealed(a.id)
        val keys = p?.comments?.indices?.map { "h:$it" }.orEmpty() + listOfNotNull("more".takeIf { p?.more == true })
        val target = rememberFocusTarget(ROUTE, keys.ifEmpty { listOf("none") })
        val state = rememberLazyListState()
        KeepInView(state, keys.indexOf(target))
        when {
            p == null && failed -> PipNote(Tx.s(R.string.accounts_ra_hints_failed), Tx.s(if (NetGate.closed) R.string.accounts_ra_hints_private else R.string.accounts_ra_hints_failed_text), mood = 2)
            p == null -> PipNote(Tx.s(R.string.accounts_ra_hints_asking), Tx.s(R.string.accounts_ra_hints_asking_text))
            p.comments.isEmpty() -> PipNote(Tx.s(R.string.accounts_ra_hints_none), Tx.s(R.string.accounts_ra_hints_none_text), mood = 1)
            else -> {
                if (!open) Text(Tx.s(R.string.accounts_ra_hints_spoilers), style = MaterialTheme.typography.labelLarge, color = Palette.Peach, maxLines = 2)
                LazyColumn(
                    Modifier.weight(1f, fill = false).heightIn(max = 520.dp).fadingEdges(state),
                    state = state,
                    contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(p.comments, key = { i, _ -> "h:$i" }) { i, c ->
                        FocusCard(
                            Modifier.fillMaxWidth().takesFocus(ROUTE, "h:$i", target == "h:$i"), glow = RaColor, shape = RoundedCornerShape(14.dp),
                            lifts = false, onFocus = { FocusMemory.remember(ROUTE, "h:$i") }, onClick = { reveal(a.id) },
                        ) { RaComment(c, open) }
                    }
                    if (p.more) item("more") {
                        FocusCard(
                            Modifier.fillMaxWidth().height(48.dp).takesFocus(ROUTE, "more", target == "more"), glow = RaColor, shape = ButtonShape,
                            onFocus = { FocusMemory.remember(ROUTE, "more") }, onClick = { more(a) },
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(Tx.s(R.string.accounts_ra_hints_more, p.comments.size, p.total), style = MaterialTheme.typography.titleSmall, color = RaColor, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        HintRow(0.dp, Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (p != null && p.comments.isNotEmpty() && !open) ButtonHint("A", Tx.s(R.string.accounts_ra_hints_show), Palette.Mint)
            if (p?.more == true) ButtonHint("X", Tx.s(R.string.accounts_ra_hints_more_short), RaColor)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        }
    }
}

