package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.remote.Job
import io.github.zahakj.tandem.remote.Pace
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.Reach
import io.github.zahakj.tandem.remote.SourceError
import io.github.zahakj.tandem.remote.Stage
import io.github.zahakj.tandem.remote.Trouble
import io.github.zahakj.tandem.remote.Waits

/** What the Shop and PC games say: sizes, a game's state, and every error as one sentence that tells what to do. */
object ShopWords {
    /** "512 KB", "400 MB", "1.2 GB", in the language's own digits. */
    fun size(b: Long): String = if (b < 0) Tx.s(R.string.shop_size_unknown) else Tx.size(b)

    fun percent(f: Float): String = java.text.NumberFormat.getPercentInstance(Lang.locale).format(f.toDouble())

    /** Several names in a row, as the language writes them. */
    fun list(names: List<String>): String = android.icu.text.ListFormatter.getInstance(Lang.locale)
        .format(if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) names.map { Tx.isolate(it) } else names)

    /** Where [g] is and what it is doing, in a few words. */
    fun state(g: Game): String {
        val job = PcGames.jobOf(g)
        return when {
            job != null && job.stage != Stage.Done -> stage(job)
            g.remote?.archived != null -> Tx.s(R.string.archive_state)
            PcGames.here(g) != null -> Tx.s(R.string.shop_state_here)
            PcGames.reach == Reach.Private -> Tx.s(R.string.shop_private_title)
            PcGames.reach == Reach.Away -> Tx.s(R.string.shop_state_away)
            g.remote?.away == true -> Tx.s(R.string.shop_state_lost)
            else -> Tx.s(R.string.shop_state_pc)
        }
    }

    /** What A does on [g] when it comes wrapped (Unwrap), or is on the PC only: Get, or see its download. Null for any other game (it plays). */
    fun press(g: Game?): String? = NewWrap.word(g) ?: if (g?.remote == null || PcGames.here(g) != null) null else {
        val job = PcGames.jobOf(g)
        Tx.s(if (job != null && job.stage != Stage.Done) R.string.shop_downloads else if (g.remote.archived != null) R.string.archive_back else R.string.shop_get)
    }

    /** Whether [j] stands still until something changes: private mode, the PC or the battery. */
    fun held(j: Job): Boolean = j.open && (PcGames.reach == Reach.Private || PcGames.waits(j) != null)

    fun stage(j: Job): String = when (j.stage) {
        Stage.Waiting, Stage.Running -> if (PcGames.reach == Reach.Private) Tx.s(R.string.shop_private_title) else when (PcGames.waits(j)) {
            Waits.Pc -> Tx.s(R.string.shop_state_stalled)
            Waits.Files -> Tx.s(R.string.shop_state_drive)
            Waits.Power -> Tx.s(R.string.shop_state_power)
            null -> if (PcGames.renewing == j.id) Tx.s(R.string.shop_looking) else if (j.stage == Stage.Waiting) Tx.s(R.string.shop_state_waiting) else Tx.s(R.string.shop_state_coming, percent(PcGames.progressOf(j)))
        }
        Stage.Paused -> Tx.s(R.string.shop_state_paused)
        Stage.Failed -> Tx.s(if (PcGames.renewing == j.id) R.string.shop_looking else R.string.shop_state_failed)
        Stage.Done -> Tx.s(if (j.id in PcGames.landing) R.string.shop_state_landing else R.string.shop_state_done)
    }

    /** Why [j] doesn't move and what sets it going, in one sentence; null while it moves, or for one paused by hand. */
    fun why(j: Job): String? = when {
        j.stage == Stage.Failed -> trouble(j.trouble)
        !j.open -> null
        PcGames.reach == Reach.Private -> Tx.s(R.string.shop_private_goes_on)
        else -> when (PcGames.waits(j)) {
            Waits.Pc -> Tx.s(R.string.shop_pc_goes_on)
            Waits.Files -> Tx.s(R.string.shop_drive_goes_on)
            Waits.Power -> Tx.s(R.string.shop_power_detail)
            // One at a time: the game before it says when.
            null -> if (j.stage != Stage.Waiting) null else PcGames.jobs.takeWhile { it.id != j.id }.lastOrNull { it.open }?.takeIf { io.github.zahakj.tandem.Privacy.canShowKey(it.key) }?.let { Tx.s(R.string.shop_after, it.title) }
        }
    }

    /** How fast it comes and how long it still takes, as far as both are steady enough to say. */
    fun pace(): String? {
        val speed = PcGames.speed ?: return null
        val min = PcGames.left ?: return Tx.s(R.string.shop_speed, size(speed))
        return listOf(
            Tx.s(R.string.shop_speed, size(speed)),
            when {
                min < 1 -> Tx.s(R.string.scrape_run_eta_under_minute)
                min == 1 -> Tx.s(R.string.scrape_run_eta_minute)
                min < Pace.HOURS -> Tx.p(R.plurals.scrape_run_eta_minutes, min)
                else -> Tx.p(R.plurals.shop_left_hours, min / 60)
            },
        ).joinParts()
    }

    fun trouble(t: Trouble?): String = Tx.s(
        when (t) {
            Trouble.Denied -> R.string.shop_trouble_denied
            Trouble.Gone -> R.string.shop_trouble_gone
            Trouble.Changed -> R.string.shop_trouble_changed
            Trouble.Damaged -> R.string.shop_trouble_damaged
            Trouble.Exists -> R.string.shop_trouble_exists
            Trouble.NoRoom -> R.string.shop_trouble_room
            Trouble.NoFolder -> R.string.shop_trouble_folder
            Trouble.BadZip -> R.string.shop_trouble_zip
            Trouble.Server, null -> R.string.shop_trouble_server
        },
    )

    fun error(e: SourceError, kind: String): String {
        val romm = kind == PcConfig.ROMM
        return when (e.kind) {
            SourceError.Kind.Unreachable -> Tx.s(R.string.shop_error_unreachable)
            SourceError.Kind.BadAddress -> Tx.s(R.string.shop_error_address)
            SourceError.Kind.NotPrivate -> Tx.s(R.string.shop_error_public)
            SourceError.Kind.NewCertificate, SourceError.Kind.OtherCertificate -> Tx.s(R.string.shop_error_cert)
            SourceError.Kind.Denied -> Tx.s(if (romm) R.string.shop_error_denied_key else R.string.shop_error_denied)
            SourceError.Kind.Scope -> Tx.s(if (romm) R.string.shop_error_scope else R.string.shop_error_denied)
            SourceError.Kind.NotIt, SourceError.Kind.Gone -> Tx.s(if (romm) R.string.shop_error_not_romm else R.string.shop_error_not_folder)
            SourceError.Kind.TooOld -> Tx.s(R.string.shop_error_old, e.detail.orEmpty())
            SourceError.Kind.Moved -> Tx.s(R.string.shop_error_moved)
            SourceError.Kind.TooBig -> Tx.s(R.string.shop_error_big)
            SourceError.Kind.Server -> Tx.s(R.string.shop_error_server)
        }
    }
}
