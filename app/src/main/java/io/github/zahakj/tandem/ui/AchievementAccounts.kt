package io.github.zahakj.tandem.ui

import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.SteamStore


/*
 * Achievements, Y > Accounts: where they come from and what came in lately, in place of the list. RetroAchievements and
 * Steam (each signs in or looks again on A), and what was earned in the last 30 days, newest first; A on one goes to it
 * in its game's list.
 */
object AchievementAccounts {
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

    /** Unlocks from elsewhere, counted in: the picture tests' made-up ones. */
    internal var extraRecent: List<RecentUnlock> = emptyList()

    const val ACCOUNTS = 2
    val count: Int get() = ACCOUNTS + recent.size

    /** Changes when an account does: the latest is asked for again. */
    val version: Int get() = raVersion + steamVersion

    private var fromRa: List<RetroAchievements.Earned> = emptyList()

    /** [quiet]: it came up by itself, with nothing to list yet. */
    fun show(quiet: Boolean = false) {
        at = 0
        open = true
        gather()
        if (!quiet) Sounds.select()
    }

    fun close() { open = false }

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

    /** One list of the last 30 days: RetroAchievements' answer, Steam's kept unlocks. */
    fun gather() {
        recent = (mergedRecent(fromRa, steamRecentUnlocks(steamGameEntries())) + extraRecent).sortedByDescending { it.at }
        at = at.coerceIn(0, count - 1)
    }

    fun featOf(u: RecentUnlock): Feat? {
        val all = GameFeats.all
        return all.firstOrNull { it.key == u.key } ?: all.firstOrNull { it.earned && it.title == u.title && it.gameTitle == u.game }
    }

    fun pad(dy: Int) {
        val to = at + dy
        if (dy == 0 || to !in 0 until count) return
        at = to
        Sounds.move()
    }

    fun goTo(i: Int) { if (i in 0 until count) { if (i == at) act() else { at = i; Sounds.move() } } }

    fun act() {
        Sounds.select()
        when (at) {
            0 -> when {
                RetroAchievements.enabled -> raVersion++
                HomeStore.ra.key.isNotBlank() -> { HomeStore.updateRa { it.copy(enabled = true) }; raVersion++ }
                else -> raSignIn()
            }
            1 -> if (SteamAchievements.enabled) steamLookUp() else steamSignIn()
            else -> {
                val u = recent.getOrNull(at - ACCOUNTS) ?: return
                val f = featOf(u)
                if (f != null) { close(); AchievementsUi.want(f.key) } else u.open?.invoke() ?: Toasts.show(u.detail)
            }
        }
    }

    /** Nothing is connected and nothing is known: the page says where to sign in. */
    val none: Boolean get() = !RetroAchievements.enabled && !SteamAchievements.enabled && recent.isEmpty()

    fun name(i: Int): String = if (i == 0) (if (RetroAchievements.enabled) profile?.user ?: HomeStore.ra.user else "RetroAchievements") // tx-ok: a name
    else if (SteamAchievements.enabled) SteamStore.account.let { it.name.ifBlank { it.id } } else "Steam" // tx-ok: a name

    fun picture(i: Int): String = if (i == 0) profile?.picUrl.orEmpty() else if (SteamAchievements.enabled) SteamStore.account.avatar else ""

    /** What an account says of itself, or what A does for one that is not connected. */
    fun line(i: Int): String {
        if (i == 0) {
            val p = profile
            return when {
                !RetroAchievements.enabled -> Tx.s(if (HomeStore.ra.key.isNotBlank()) R.string.accounts_ra_turn_on else R.string.accounts_ra_sign_in)
                p == null && profileDone -> Tx.s(R.string.accounts_ra_unreachable)
                p == null -> Tx.s(R.string.accounts_ra_loading)
                p.richPresence.isNotBlank() -> p.richPresence
                p.motto.isNotBlank() -> p.motto
                else -> Tx.s(R.string.accounts_ra_member_since, p.memberSince)
            }
        }
        if (!SteamAchievements.enabled) return Tx.s(R.string.accounts_steam_connect)
        val problem = SteamAchievements.problem
        val entries = steamGameEntries()
        return when {
            SteamAchievements.refreshing -> Tx.s(R.string.accounts_steam_looking_games)
            problem != null -> problem
            entries.isEmpty() -> Tx.s(R.string.accounts_steam_no_achievements)
            else -> Tx.s(R.string.accounts_steam_across, entries.sumOf { it.record.unlocked }, entries.sumOf { it.record.total }, Tx.p(R.plurals.accounts_steam_games_count, entries.size))
        }
    }

    /** "1,204 points · 80 softcore"; null while unknown. */
    val points: String? get() = profile?.let { p -> listOfNotNull(Tx.p(R.plurals.achievements_points, p.points, p.points), p.softPoints.takeIf { it > 0 }?.let { Tx.s(R.string.achievements_softcore, it) }).joinParts() }

    /** What is said in place of the latest while there are none. */
    val noRecent: String get() = Tx.s(if (failed) R.string.accounts_achievements_failed else if (RetroAchievements.enabled && !asked) R.string.accounts_achievements_loading else R.string.accounts_achievements_none)
}
