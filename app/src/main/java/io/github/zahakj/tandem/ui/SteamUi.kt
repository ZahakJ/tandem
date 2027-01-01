package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.SteamApi
import io.github.zahakj.tandem.SteamGameAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Net
import io.github.zahakj.tandem.data.SteamStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Steam achievements on screen: the Steam group in Settings (key, account, look up, sign out), Pip's unlock toasts
 * after a session, the strip under a Steam game on the bottom screen, the full list of a game's achievements (Y ›
 * Achievements), and the Steam parts of Stats › Achievements. The client is SteamAchievements.kt.
 */

/** Bumped after signing in or out, so the achievements tab loads again. */
var steamVersion by mutableIntStateOf(0)

/** Steam's blue, for the Steam pill and everything Steam here. */
private val SteamColor get() = Palette.Sky

/** "3 Nov 2026", in Tandem's language and calendar. */
private fun dateOf(ms: Long): String = Dates.text(ms, DateKind.Date)

/** Pip's toasts for new unlocks, one after another, with the achievement's icon beside Pip. */
object SteamUnlocks {
    private const val SHOW_MS = 4200L
    private var job: Job? = null

    fun show(toasts: List<SteamApi.Toast>) {
        if (toasts.isEmpty()) return
        job?.cancel()
        job = MainScope().launch {
            Sounds.goodNews()
            toasts.forEachIndexed { i, t ->
                if (i > 0) delay(SHOW_MS + 400)
                Toasts.show(t.text, SHOW_MS, icon = t.icon)
            }
        }
    }
}

// --- Settings ----------------------------------------------------------------------------------------------------

@Composable
fun steamSettings(): SettingSection {
    val acc = SteamStore.account
    val known = SteamAchievements.games.size
    return SettingSection(
        "Steam", // tx-ok: a name
        buildList {
            add(
                SettingRow(
                    Tx.s(R.string.accounts_steam_key), Tx.s(if (acc.key.isNotBlank()) R.string.accounts_steam_key_set else R.string.accounts_steam_key_not_set), SteamColor, Glyph.Key,
                    Tx.s(R.string.accounts_steam_key_help),
                    keywords = "steam web api key achievements token", en = "Steam Web API key",
                ) { steamAskKey() },
            )
            add(
                SettingRow(
                    Tx.s(R.string.accounts_steam_account), if (acc.id.isNotBlank()) acc.name.ifBlank { acc.id } else Tx.s(R.string.accounts_ra_sign_in), SteamColor, Glyph.Trophy,
                    Tx.s(R.string.accounts_steam_account_help),
                    keywords = "steam account steamid vanity profile achievements sign in login", en = "Steam account",
                ) { steamSignIn() },
            )
            if (acc.signedIn) {
                add(
                    SettingRow(
                        Tx.s(R.string.accounts_steam_look_up),
                        if (SteamAchievements.refreshing) Tx.s(R.string.accounts_steam_looking) else Tx.p(R.plurals.accounts_steam_games_count, known), SteamColor, Glyph.Refresh,
                        Tx.s(R.string.accounts_steam_look_up_help),
                        keywords = "steam refresh achievements look up", en = "Look up achievements",
                    ) { steamLookUp() },
                )
                add(
                    SettingRow(
                        Tx.s(R.string.accounts_ra_sign_out), "", Palette.Peach, Glyph.Key, Tx.s(R.string.accounts_steam_sign_out_help),
                        keywords = "steam logout", en = "Sign out",
                    ) {
                        SteamAchievements.signOut()
                        steamVersion++
                        Toasts.show(Tx.s(R.string.accounts_steam_signed_out))
                    },
                )
            }
        },
    )
}

/** Asks for the key; [then] runs once it is saved (the sign-in continues), else a toast says what's next. */
fun steamAskKey(then: (() -> Unit)? = null) {
    TextEntry.ask({ Tx.s(R.string.accounts_steam_key_ask) }, "", secret = true, note = { Tx.s(R.string.accounts_steam_key_note) }) { k ->
        val key = k.trim()
        if (key.isEmpty()) return@ask
        SteamStore.update { it.copy(key = key) }
        steamVersion++
        if (then != null) then()
        else Toasts.show(Tx.s(if (SteamStore.account.id.isBlank()) R.string.accounts_steam_key_saved_next else R.string.accounts_steam_key_saved))
    }
}

/** Asks for the account (after the key, when there is none yet), checks it with Steam, then looks everything up. */
fun steamSignIn() {
    if (NetGate.closed) { Toasts.show(Tx.s(R.string.accounts_ra_offline)); return }
    val acc = SteamStore.account
    if (acc.key.isBlank()) { steamAskKey(then = ::steamSignIn); return }
    TextEntry.ask({ Tx.s(R.string.accounts_steam_account_ask) }, acc.id, note = { Tx.s(R.string.accounts_steam_account_note) }) { typed ->
        val input = SteamApi.parseAccount(typed)
        if (input == null) { Toasts.show(Tx.s(R.string.accounts_steam_not_account)); return@ask }
        Toasts.show(Tx.s(R.string.accounts_steam_asking))
        MainScope().launch {
            val key = SteamStore.account.key
            val id = withContext(Dispatchers.IO) {
                runCatching { input.steamId ?: input.vanity?.let { SteamApi.parseVanity(Net.text(SteamApi.vanityUrl(key, it))) } }.getOrNull()
            }
            if (id == null) {
                Sounds.error()
                Toasts.show(input.vanity?.let { Tx.s(R.string.accounts_steam_no_profile, it) } ?: Tx.s(R.string.accounts_steam_unreachable_key))
                return@launch
            }
            val p = withContext(Dispatchers.IO) { runCatching { SteamApi.parseSummaries(Net.text(SteamApi.summariesUrl(key, id))) }.getOrNull() }
            if (p == null) {
                Sounds.error()
                Toasts.show(Tx.s(R.string.accounts_steam_refused))
                return@launch
            }
            SteamStore.update { it.copy(id = p.steamId, name = p.name, avatar = p.avatar) }
            steamVersion++
            Sounds.achievement()
            Toasts.show(Tx.s(R.string.accounts_steam_signed_in, p.name.ifBlank { p.steamId }))
            steamLookUp(quiet = true)
        }
    }
}

/** Look up achievements: the whole library, with a toast when it is done. */
fun steamLookUp(quiet: Boolean = false) {
    if (NetGate.closed) { Toasts.show(Tx.s(R.string.accounts_steam_offline)); return }
    if (SteamAchievements.refreshing) { Toasts.show(Tx.s(R.string.accounts_steam_still_looking)); return }
    if (!quiet) Toasts.show(Tx.s(R.string.accounts_steam_looking_up))
    SteamAchievements.refreshAll { looked, unlocked, failed ->
        val text = when {
            looked == 0 && failed == 0 -> Tx.s(R.string.accounts_steam_no_games)
            looked == 0 -> SteamAchievements.problem ?: Tx.s(R.string.accounts_steam_unreachable_key)
            else -> Tx.s(
                R.string.accounts_steam_looked_up,
                Tx.p(R.plurals.accounts_steam_looked_up_games, looked), Tx.p(R.plurals.accounts_steam_looked_up_achievements, unlocked),
            ).let { if (failed > 0) Tx.p(R.plurals.accounts_steam_looked_up_failed, failed, it, failed) else it }
        }
        Toasts.show(text, 4500)
    }
}

// --- The bottom screen ---------------------------------------------------------------------------------------------

/**
 * Progress in a Steam game for the details' one line of trophies (TrophyStatusLine): unlocked and total, null until
 * known. Looked up again after a short pause on the game when the record is old, so scrolling past games sends nothing.
 */
@Composable
internal fun steamTrophies(game: Game): TrophyCount? {
    val record = SteamAchievements.cached(game)
    LaunchedEffect(game.key) {
        if (record == null || SteamAchievements.stale(record, SteamAchievements.BROWSE_MAX_AGE_MS)) {
            delay(700)
            runCatching { SteamAchievements.progress(game) }
        }
    }
    return record?.takeIf { it.total > 0 }?.let { TrophyCount(it.unlocked, it.total, SteamColor) }
}

// --- A game's achievements -----------------------------------------------------------------------------------------

object SteamUi {
    /** True for a game with Steam's achievements: a Steam game, with the account set, not hidden. */
    fun applies(game: Game): Boolean = SteamAchievements.enabled && !Privacy.isHidden(game) && SteamAchievements.appIdOf(game) != null
}

// --- Stats › Achievements --------------------------------------------------------------------------------------------

/** The Steam games with achievements, as Stats lists them: most unlocked first. A record whose file is gone has no game. */
class SteamGameEntry(val game: Game?, val record: SteamGameAchievements) {
    val title: String get() = record.gameName.ifBlank { game?.title ?: Tx.s(R.string.accounts_steam_app, record.appId) }
}

/** Every known Steam game that may be shown, with its library game when there is one. */
fun steamGameEntries(): List<SteamGameEntry> {
    if (!SteamAchievements.enabled) return emptyList()
    val byId = HashMap<Int, Game>()
    for (g in Libraries.games) {
        if (Privacy.isHidden(g)) continue
        val id = SteamAchievements.appIdOf(g) ?: continue
        byId.putIfAbsent(id, g)
    }
    return SteamAchievements.games.values
        .filter { it.total > 0 }
        .map { SteamGameEntry(byId[it.appId], it) }
        // A hidden game's record has no visible game: it stays out, so it gives nothing away.
        .filter { it.game != null }
        .sortedWith(compareByDescending<SteamGameEntry> { it.record.unlocked }.thenBy { it.title.lowercase() })
}

/** Steam unlocks from the last [days] days, newest first, with the game each came from. */
fun steamRecentUnlocks(entries: List<SteamGameEntry>, days: Int = 30, now: Long = System.currentTimeMillis()): List<RecentUnlock> {
    val since = now - days * 24L * 60 * 60 * 1000
    return entries.flatMap { e ->
        e.record.achievements.filter { it.unlocked && it.unlockedAt >= since }.map { a ->
            RecentUnlock(
                key = "steam:${e.record.appId}/${a.id}",
                title = a.name,
                game = e.title,
                line = listOfNotNull(SteamApi.percentLabel(a.percent)?.let { Tx.s(R.string.accounts_steam_of_players, it) }, dateOf(a.unlockedAt)).joinParts(),
                badge = a.icon,
                at = a.unlockedAt,
                steam = true,
                detail = a.description.ifBlank { a.name },
                open = e.game?.let { g -> { AchievementsUi.showGame(g) } },
            )
        }
    }.sortedByDescending { it.at }
}
