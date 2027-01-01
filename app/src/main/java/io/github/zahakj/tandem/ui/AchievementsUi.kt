package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Privacy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bumped to reload the achievements tab after signing in or out. */
internal var raVersion by mutableStateOf(0)

/** Asks for the username, then the Web API key, checks them, and turns achievements on. */
fun raSignIn() {
    if (io.github.zahakj.tandem.NetGate.closed) { Toasts.show(Tx.s(R.string.accounts_ra_offline)); return }
    TextEntry.ask({ Tx.s(R.string.accounts_ra_username) }, HomeStore.ra.user) { name ->
        val user = name.trim()
        if (user.isEmpty()) return@ask
        TextEntry.ask({ Tx.s(R.string.accounts_ra_key) }, "", secret = true, note = { Tx.s(R.string.accounts_ra_key_note) }) { k ->
            val key = k.trim()
            if (key.isEmpty()) return@ask
            Toasts.show(Tx.s(R.string.accounts_ra_checking))
            kotlinx.coroutines.MainScope().launch {
                val p = RetroAchievements.verify(user, key)
                if (p == null) {
                    Toasts.show(Tx.s(R.string.accounts_ra_sign_in_failed))
                } else {
                    val other = !HomeStore.ra.user.equals(p.user, ignoreCase = true)
                    HomeStore.updateRa { it.copy(user = p.user, key = key, enabled = true, matches = emptyMap()) }
                    // Somebody else's progress and last places are not this player's.
                    if (other) RetroAchievements.forgetProgress() else RetroAchievements.invalidate()
                    raVersion++
                    Toasts.show(Tx.s(R.string.accounts_ra_signed_in, p.user))
                    Sounds.achievement()
                }
            }
        }
    }
}

@Composable
fun achievementsSettings(): SettingSection {
    val ra = HomeStore.ra
    val signedIn = ra.user.isNotBlank() && ra.key.isNotBlank()
    return SettingSection(
        "RetroAchievements", // tx-ok: a name
        buildList {
            add(
                SettingRow(
                    Tx.s(R.string.accounts_ra_account), if (signedIn) ra.user else Tx.s(R.string.accounts_ra_sign_in), Palette.Butter, Glyph.Trophy,
                    Tx.s(R.string.accounts_ra_account_help),
                    keywords = "retroachievements ra trophies login sign in cheevos", en = "Account",
                ) { raSignIn() },
            )
            if (signedIn) {
                add(
                    SettingRow(
                        Tx.s(R.string.accounts_ra_show), onOff(ra.enabled), Palette.Butter, Glyph.Trophy, toggle = ra.enabled,
                        help = Tx.s(R.string.accounts_ra_show_help),
                        keywords = "retroachievements trophies", en = "Show achievements",
                    ) {
                        HomeStore.updateRa { it.copy(enabled = !it.enabled) }
                        raVersion++
                    },
                )
                add(
                    SettingRow(
                        Tx.s(R.string.accounts_ra_rematch), Tx.p(R.plurals.accounts_ra_matched, ra.matches.count { it.value > 0 }), Palette.Butter, Glyph.Refresh,
                        Tx.s(R.string.accounts_ra_rematch_help),
                        keywords = "retroachievements rematch hash", en = "Look up games again",
                    ) {
                        RetroAchievements.forgetMatches()
                        Toasts.show(Tx.s(R.string.accounts_ra_rematch_toast))
                    },
                )
                add(
                    SettingRow(
                        Tx.s(R.string.accounts_ra_sign_out), "", Palette.Peach, Glyph.Key, Tx.s(R.string.accounts_ra_sign_out_help),
                        keywords = "retroachievements logout", en = "Sign out",
                    ) {
                        HomeStore.updateRa { RaAccountSignedOut }
                        RetroAchievements.forgetProgress()
                        raVersion++
                        Toasts.show(Tx.s(R.string.accounts_ra_signed_out))
                    },
                )
            }
        },
    )
}

private val RaAccountSignedOut = io.github.zahakj.tandem.data.RaAccount()

/**
 * One unlock on the achievements tab's recent list, from RetroAchievements or Steam, so both sort into one list.
 * [at] is when it was earned (ms); 0 when the service didn't say, which puts it last.
 */
class RecentUnlock(
    val key: String,
    val title: String,
    val game: String,
    val line: String,
    val badge: String,
    val at: Long,
    val steam: Boolean,
    val detail: String,
    /** What A does besides saying [detail]: a Steam unlock opens its game's list. */
    val open: (() -> Unit)? = null,
) {
    fun withKey(k: String) = if (k == key) this else RecentUnlock(k, title, game, line, badge, at, steam, detail, open)
}

/**
 * RetroAchievements' and Steam's unlocks in one list, newest first, every key unique: the tab's grid throws on a
 * repeated key, and one did crash it (issue 63: two unlocks with the same title at the same second).
 */
internal fun mergedRecent(ra: List<RetroAchievements.Earned>, steam: List<RecentUnlock>): List<RecentUnlock> {
    val all = (ra.map { it.recent() } + steam).sortedByDescending { it.at }
    val keys = io.github.zahakj.tandem.RaList.distinctKeys(all.map { it.key })
    return all.mapIndexed { i, u -> u.withKey(keys[i]) }
}

/** RetroAchievements' "2024-05-01 12:00:00" (UTC) as ms; 0 when it doesn't read. */
internal fun raDateMs(date: String): Long = runCatching {
    java.time.LocalDateTime.parse(date.trim().replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
}.getOrDefault(0L)

internal fun RetroAchievements.Earned.recent(): RecentUnlock = RecentUnlock(
    key = io.github.zahakj.tandem.RaList.recentKey(this),
    title = title,
    game = game,
    line = Tx.p(if (hardcore) R.plurals.accounts_ra_unlock_line_hardcore else R.plurals.accounts_ra_unlock_line, points, points, date.substringBefore(' ')),
    badge = badgeUrl,
    at = raDateMs(date),
    steam = false,
    detail = description.ifBlank { title },
)

/** Achievements earned of [total] in a game, and the colour they are counted in (RetroAchievements' butter, Steam's sky). */
data class TrophyCount(val earned: Int, val total: Int, val color: Color) {
    /** "🏆 12/40". */
    val text: String get() = "🏆 $earned/$total"
}

/**
 * Achievement progress for the highlighted game, for the details' one line of trophies (TrophyStatusLine); null until
 * known, or when there is none. Looked up after a short pause on the game, so scrolling past games doesn't send a
 * request for each one.
 */
@Composable
fun trophies(game: Game): TrophyCount? {
    if (Privacy.isHidden(game)) return null
    // A Steam game (a .steam shortcut) has Steam's achievements, never RetroAchievements'.
    if (SteamUi.applies(game)) return steamTrophies(game)
    if (!RetroAchievements.enabled || RetroAchievements.consoleId(game.platform.id) == null) return null
    val progress by produceState(RetroAchievements.cachedProgress(game), game.key) {
        // The value carries over from the game shown before: start from this one's.
        value = RetroAchievements.cachedProgress(game)
        if (value == null) delay(700)
        value = runCatching { RetroAchievements.progress(game) }.getOrNull()
    }
    return progress?.takeIf { it.total > 0 }?.let { TrophyCount(it.earned, it.total, Palette.Butter) }
}
