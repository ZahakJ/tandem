package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.SteamStore
import io.github.zahakj.tandem.data.TrophyTier

/*
 * Trophies, under Y: where they come from and what came in lately, in place of the list. Three accounts (Tandem's
 * own count, RetroAchievements, Steam: each signs in or looks again on A) and what was earned in the last 30 days
 * from all three, newest first. An unlock the list knows shows on the page as it is highlighted, and A goes to it.
 */
object TrophyMore {
    var open by mutableStateOf(false)
        private set
    var at by mutableIntStateOf(0)
        private set

    var profile by mutableStateOf<RetroAchievements.Profile?>(null)
        private set
    var profileDone by mutableStateOf(false)
        private set
    var recent by mutableStateOf<List<RecentUnlock>>(emptyList())
        private set
    /** RetroAchievements was asked for the latest and has answered, or could not be reached ([failed]). */
    var asked by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    /** The highlighted unlock as the list knows it; null on an account, and for an unlock of a game not looked up yet. */
    var shown by mutableStateOf<Feat?>(null)
        private set

    /** Unlocks from elsewhere, counted in: the picture tests' made-up ones. */
    internal var extraRecent: List<RecentUnlock> = emptyList()

    const val ACCOUNTS = 3
    private const val DAYS = 30
    val count: Int get() = ACCOUNTS + recent.size

    /** Changes when an account does: the latest is asked for again. */
    val version: Int get() = raVersion + steamVersion

    private var fromRa: List<RetroAchievements.Earned> = emptyList()

    fun show() {
        at = 0; shown = null
        open = true
        gather()
        Sounds.select()
    }

    fun close() { open = false; shown = null }

    /** Asks RetroAchievements for the profile and the latest; what the device holds is listed meanwhile. */
    suspend fun load() {
        val ra = RetroAchievements.enabled
        asked = false; failed = false; profile = null; profileDone = false
        if (!ra) fromRa = emptyList()
        gather()
        profile = if (ra) runCatching { RetroAchievements.profile() }.getOrNull() else null
        profileDone = true
        val got = if (ra) runCatching { RetroAchievements.recent() }.getOrNull() else emptyList()
        failed = got == null
        if (got != null) fromRa = got
        asked = true
        gather()
    }

    /** One list of the last 30 days: Tandem's own trophies with their day, RetroAchievements' answer, Steam's kept unlocks. */
    fun gather() {
        val since = System.currentTimeMillis() - DAYS * 24L * 60 * 60 * 1000
        val own = TrophyFeats.all.filter { it.from == FeatFrom.Tandem && !it.finished && it.earned && it.earnedAt >= since }.map {
            RecentUnlock(it.key, it.title, "Tandem", Dates.main(it.earnedAt, DateKind.Date), "", it.earnedAt, false, it.detail) // tx-ok: a name
        }
        recent = (mergedRecent(fromRa, steamRecentUnlocks(steamGameEntries())) + own + extraRecent).sortedByDescending { it.at }
        at = at.coerceIn(0, count - 1)
        shown = featAt(at)
    }

    fun featOf(u: RecentUnlock): Feat? {
        val all = TrophyFeats.all
        return all.firstOrNull { it.key == u.key } ?: all.firstOrNull { it.earned && it.game != null && !it.finished && it.title == u.title && it.gameTitle == u.game }
    }

    private fun featAt(i: Int): Feat? = recent.getOrNull(i - ACCOUNTS)?.let { featOf(it) }

    fun pad(dy: Int) {
        val to = at + dy
        if (dy == 0 || to !in 0 until count) return
        at = to
        shown = featAt(to)
        Sounds.move()
    }

    fun goTo(i: Int) { if (i in 0 until count) { if (i == at) act() else { at = i; shown = featAt(i); Sounds.move() } } }

    fun act() {
        Sounds.select()
        when (at) {
            0 -> Toasts.show(Tx.s(R.string.stats_trophies_about))
            1 -> when {
                RetroAchievements.enabled -> raVersion++
                HomeStore.ra.key.isNotBlank() -> { HomeStore.updateRa { it.copy(enabled = true) }; raVersion++ }
                else -> raSignIn()
            }
            2 -> if (SteamAchievements.enabled) steamLookUp() else steamSignIn()
            else -> {
                val u = recent.getOrNull(at - ACCOUNTS) ?: return
                val f = featOf(u)
                if (f != null) { close(); if (TrophiesUi.deck) TrophiesUi.deckUp(false); TrophiesUi.jump(f.key) } else u.open?.invoke() ?: Toasts.show(u.detail)
            }
        }
    }
}

/** The accounts and the latest, where the list was. */
@Composable
internal fun TrophyMoreDeck(modifier: Modifier, compact: Boolean) {
    val at = TrophyMore.at
    val all = TrophyFeats.all
    Column(
        modifier.background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp).testTag("trophies-more"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
    ) {
        if (!compact) PlacesStrip(2) { TrophiesUi.goPlace(it) }
        // Tandem's own: how many, in which metals, and the finished games.
        val own = remember(all) { all.filter { it.from == FeatFrom.Tandem && !it.finished } }
        val finished = remember(all) { all.count { it.finished } }
        val master = own.firstOrNull { it.key == "t:master" }
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
        MoreRow(
            at == 0, compact, 0, Modifier.weight(1f),
            lead = { if (master != null) Medal(master.copy(earned = true), 34.dp, 3.dp) },
            title = "Tandem", // tx-ok: a name
            line = listOf(Tx.p(R.plurals.stats_trophies_earned, own.size, own.count { it.earned }, own.size), Tx.p(R.plurals.stats_trophies_finished, finished, finished)).joinToString("  ·  "),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (tier in TrophyTier.entries) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(11.dp).background(tier.metal().first, CircleShape))
                    Text(own.count { it.tier == tier && it.earned }.toString(), color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        val ra = RetroAchievements.enabled
        val p = TrophyMore.profile
        MoreRow(
            at == 1, compact, 1, Modifier.weight(1f),
            lead = { Avatar(p?.picUrl.orEmpty(), TrophyTier.Silver.metal().first) },
            title = if (ra) p?.user ?: HomeStore.ra.user else "RetroAchievements", // tx-ok: a name
            line = when {
                !ra -> Tx.s(if (HomeStore.ra.key.isNotBlank()) R.string.accounts_ra_turn_on else R.string.accounts_ra_sign_in)
                p == null && TrophyMore.profileDone -> Tx.s(R.string.accounts_ra_unreachable)
                p == null -> Tx.s(R.string.accounts_ra_loading)
                p.richPresence.isNotBlank() -> p.richPresence
                p.motto.isNotBlank() -> p.motto
                else -> Tx.s(R.string.accounts_ra_member_since, p.memberSince)
            },
        ) {
            if (ra && p != null) Text(listOfNotNull(Tx.p(R.plurals.trophies_points, p.points, p.points), p.softPoints.takeIf { it > 0 }?.let { Tx.s(R.string.trophies_softcore, it) }).joinToString("  ·  "), color = TrophyTier.Gold.metal().first, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        val steam = SteamAchievements.enabled
        val acc = SteamStore.account
        val records = SteamAchievements.games.values.toList()
        val entries = remember(records, all, steam) { steamGameEntries() }
        MoreRow(
            at == 2, compact, 2, Modifier.weight(1f),
            lead = { Avatar(if (steam) acc.avatar else "", Color(0xFFFFB98A)) },
            title = if (steam) acc.name.ifBlank { acc.id } else "Steam", // tx-ok: a name
            line = when {
                !steam -> Tx.s(R.string.accounts_steam_connect)
                SteamAchievements.refreshing -> Tx.s(R.string.accounts_steam_looking_games)
                SteamAchievements.problem != null -> SteamAchievements.problem!!
                entries.isEmpty() -> Tx.s(R.string.accounts_steam_no_achievements)
                else -> Tx.s(R.string.accounts_steam_across, entries.sumOf { it.record.unlocked }, entries.sumOf { it.record.total }, Tx.p(R.plurals.accounts_steam_games_count, entries.size))
            },
        ) {}
        Text(
            Tx.s(R.string.accounts_achievements_recent), color = Palette.Butter, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 6.dp),
        )
        val list = TrophyMore.recent
        val rows = if (compact) 2 else 3
        val on = at - TrophyMore.ACCOUNTS
        val start = (on - 1).coerceAtMost(list.size - rows).coerceAtLeast(0)
            if (list.isEmpty()) Box(Modifier.fillMaxWidth().weight(rows.toFloat()), contentAlignment = Alignment.Center) {
                Text(
                    Tx.s(if (TrophyMore.failed) R.string.accounts_achievements_failed else if (ra && !TrophyMore.asked) R.string.accounts_achievements_loading else R.string.accounts_achievements_none),
                    color = Palette.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.testTag("trophies-recent-none"),
                )
            }
            for (i in start until minOf(list.size, start + rows)) {
                val u = list[i]
                val f = remember(u.key, all) { TrophyMore.featOf(u) }
                MoreRow(
                    i == on, compact, i + TrophyMore.ACCOUNTS, Modifier.weight(1f),
                    lead = {
                        if (f != null) Medal(f, 34.dp, 3.dp)
                        else AsyncImage(u.badge, null, Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Palette.CardHigh), contentScale = ContentScale.Crop)
                    },
                    title = u.title, line = u.game,
                ) { Text(u.line, color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)) }
            }
            if (list.isNotEmpty()) repeat((rows - (minOf(list.size, start + rows) - start)).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { TrophyHints() } }
    }
}

@Composable
private fun Avatar(url: String, ink: Color) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(ink.copy(alpha = 0.22f)).border(2.dp, ink.copy(alpha = 0.7f), CircleShape), contentAlignment = Alignment.Center) {
        if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else GlyphIcon(Glyph.Trophy, ink, Modifier.size(18.dp))
    }
}

/** One row under Y: an account or an unlock, ringed while the highlight is on it. */
@Composable
private fun MoreRow(focused: Boolean, compact: Boolean, index: Int, modifier: Modifier = Modifier, lead: @Composable () -> Unit, title: String, line: String, right: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (focused) Palette.CardHigh else Palette.Card).border(2.dp, if (focused) Palette.Text else Color.Transparent, shape).clickable { TrophyMore.goTo(index) }
            .padding(horizontal = 12.dp, vertical = 2.dp).testTag("trophies-more-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        lead()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = Palette.Text, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            Text(line, color = Palette.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
        }
        right()
    }
}
