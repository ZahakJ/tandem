package io.github.zahakj.tandem.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatOrder
import io.github.zahakj.tandem.data.FeatView
import kotlinx.coroutines.launch

/*
 * The in-game achievements page on the bottom screen (CompanionScreen.kt), for a game with a RetroAchievements set:
 * the achievements still to get first, with their descriptions; a tap on one opens it, and that tap (and only that
 * one) fetches players' comments on it from RetroAchievements, blurred until a second tap. The controller stays with
 * the game; this page is touch only.
 *
 * Network: the set is shown from what was kept on disk; only if nothing was kept is it asked for, once, when the page
 * opens ("Look up again" asks again). Comments only on a tap. Never polled while playing, never for hidden games,
 * never in private mode, never while signed out.
 */

object CompanionAchievements {
    var open by mutableStateOf(false)
        private set
    private var forKey: String? = null

    fun show(key: String) { forKey = key; open = true }
    fun hide() { open = false }

    /** The companion now shows [key]'s game: the page stays open only for the game it was opened for. */
    fun follow(key: String) { if (forKey != key) hide() }

    /** Whether the page is offered for [info]'s game: signed in, a system with achievements, not hidden, not known to have none. */
    fun offered(info: CompanionInfo): Boolean = offered(info.key, info.systemId)

    fun offered(key: String, systemId: String): Boolean {
        if (!RetroAchievements.enabled || RetroAchievements.consoleId(systemId) == null) return false
        val game = Libraries.byKey(key) ?: return false
        return !Privacy.isHidden(game) && RetroAchievements.knownMatch(game) != 0
    }
}

/** The chip on the companion's faces that opens the page. */
@Composable
internal fun AchievementsChip(info: CompanionInfo, chip: @Composable (String, Color, () -> Unit) -> Unit) {
    val offered = remember(info.key, RetroAchievements.enabled) { CompanionAchievements.offered(info) }
    if (offered) chip(Tx.s(R.string.screens_comp_achievements), RaColor) { CompanionAchievements.show(info.key) }
}

@Composable
fun CompanionAchievementsPanel(info: CompanionInfo) {
    val game = remember(info.key) { Libraries.byKey(info.key)?.takeIf { !Privacy.isHidden(it) } }
    var progress by remember(info.key) { mutableStateOf<RetroAchievements.Progress?>(null) }
    var done by remember(info.key) { mutableStateOf(false) }
    var again by remember(info.key) { mutableIntStateOf(0) }
    LaunchedEffect(info.key, again) {
        val g = game ?: run { done = true; return@LaunchedEffect }
        if (again == 0) progress = RetroAchievements.stored(g)
        // Asked only when nothing was kept, or when "Look up again" was tapped.
        if (progress == null || again > 0) RetroAchievements.progress(g, maxAgeMs = if (again > 0) 0L else 10 * 60 * 1000L)?.let { progress = it }
        done = true
    }
    val set = remember(progress, game) { val g = game; val p = progress; if (g != null && p != null) GameFeats.one(g, p) else null }
    var view by remember(info.key) { mutableStateOf(FeatView.Closest) }
    var opened by remember(info.key) { mutableStateOf<String?>(null) }
    val p = progress
    val ink = rowInk
    Column(Modifier.fillMaxSize().background(ink.ground).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TapButton(Tx.s(R.string.screens_back_companion)) { CompanionAchievements.hide() }
            Text(set?.title ?: info.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.forNames(), color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (game != null) TapButton(Tx.s(R.string.accounts_steam_look_again)) { again++ }
        }
        // The page is for what is still to get, so that comes first; all of them earned, it shows those.
        val at = if (set == null || view in set.views) view else FeatView.All
        if (set != null) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FeatViews(set.views, at, ink, Modifier.weight(1f)) { view = it; opened = null }
            Spacer(Modifier.width(16.dp))
            HowFar(set, ink, 0.dp)
        }
        val list = remember(set, at) { set?.view(at, FeatOrder.Likeliest).orEmpty() }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                game == null -> PipNote(Tx.s(R.string.accounts_steam_nothing), Tx.s(R.string.screens_comp_ach_no_game), mood = 2)
                p == null && !done -> PipNote(Tx.s(R.string.accounts_steam_fetching), Tx.s(R.string.accounts_achievements_loading_text))
                p == null -> PipNote(Tx.s(R.string.accounts_achievements_failed), Tx.s(if (NetGate.closed) R.string.accounts_ra_list_private else R.string.accounts_ra_list_failed_text), mood = 2)
                set == null -> PipNote(Tx.s(R.string.accounts_steam_nothing), Tx.s(R.string.accounts_ra_list_none_text), mood = 2)
                list.isEmpty() -> PipNote(FeatText.none(at), "", mood = 1)
                else -> {
                    val state = rememberLazyListState()
                    LazyColumn(Modifier.fillMaxSize().fadingEdges(state), state = state, contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(list, key = { it.key }) { f ->
                            CompanionAchievement(f, p, at, ink, opened == f.key) { opened = if (opened == f.key) null else f.key }
                        }
                    }
                }
            }
        }
        if (list.isNotEmpty() && opened == null) {
            Text(Tx.s(R.string.screens_comp_ach_tap), style = MaterialTheme.typography.labelMedium, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val NotOn = mutableStateOf(false)

/** One achievement; opened, its whole description, what is known of it and players' hints, fetched by the tap that opened it. */
@Composable
private fun CompanionAchievement(f: Feat, p: RetroAchievements.Progress, view: FeatView, ink: RowInk, open: Boolean, onTap: () -> Unit) {
    val id = remember(f.key, p) { GameFeats.retro(f, p)?.id } ?: return
    val scope = rememberCoroutineScope()
    var page by remember(id) { mutableStateOf(RetroAchievements.hints.cached(id)) }
    var asking by remember(id) { mutableStateOf(false) }
    var failed by remember(id) { mutableStateOf(false) }
    var shown by remember(id) { mutableStateOf(RaHintsPopup.isRevealed(id)) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (open) ink.chip else Color.Transparent).animateContentSize()
            .clickable {
                onTap()
                // The tap that opens it is the only thing that fetches its hints.
                if (!open && page == null && !asking) {
                    asking = true
                    failed = false
                    scope.launch {
                        page = RetroAchievements.hints.load(id)
                        failed = page == null
                        asking = false
                    }
                }
            }
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        QuietRow(FeatText.title(f), if (open) "" else FeatText.detail(f), ink, NotOn, 60.dp, end = FeatText.end(f), warm = f.missable && !f.earned, tick = f.earned && view == FeatView.All, names = true) {
            FeatBadge(f.badge, f.earned, it, plate = if (open) ink.ground else ink.chip, mark = ink.quiet)
        }
        if (open) Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (f.detail.isNotBlank()) Text(FeatText.detail(f), style = MaterialTheme.typography.bodyLarge.forNames(), color = ink.ink)
            Text(FeatText.facts(f).joinParts(), style = MaterialTheme.typography.labelLarge, color = ink.quiet)
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            val pg = page
            when {
                asking || (pg == null && !failed) -> Text(Tx.s(R.string.accounts_ra_hints_asking), style = MaterialTheme.typography.labelLarge, color = ink.quiet)
                pg == null -> Text(Tx.s(if (NetGate.closed) R.string.accounts_ra_hints_private else R.string.accounts_ra_hints_failed_text), style = MaterialTheme.typography.labelLarge, color = Palette.Peach)
                pg.comments.isEmpty() -> Text(Tx.s(R.string.accounts_ra_hints_none_text), style = MaterialTheme.typography.labelLarge, color = ink.quiet)
                else -> Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ink.ground)
                        .clickable { shown = true; RaHintsPopup.reveal(id) },
                ) {
                    if (!shown) Text(
                        Tx.s(R.string.accounts_ra_hints_spoilers_tap), Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
                        style = MaterialTheme.typography.labelLarge, color = Palette.Peach,
                    )
                    // A few at a time on this small screen; More fetches the next page (another tap).
                    for (c in pg.comments) RaComment(c, shown)
                    if (pg.more) Box(
                        Modifier.fillMaxWidth().height(44.dp).clickable { scope.launch { RetroAchievements.hints.more(id)?.let { page = it } } },
                        contentAlignment = Alignment.Center,
                    ) { Text(Tx.s(R.string.accounts_ra_hints_more, pg.comments.size, pg.total), style = MaterialTheme.typography.titleSmall, color = RaColor) }
                }
            }
        }
    }
}
