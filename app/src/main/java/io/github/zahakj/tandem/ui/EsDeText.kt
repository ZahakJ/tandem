package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.EsDeCommands.Why
import io.github.zahakj.tandem.EsDeEmulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.LaunchSpec
import io.github.zahakj.tandem.PlayerChoices
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** What Tandem says about the emulators in the person's ES-DE lists (EsDeEmulators.kt). */
internal object EsDeText {
    /** The lines of left out commands a system's page shows before "3 more". */
    const val LINES = 3
    private val told = HashSet<String>()

    /** What reading the lists came to, for the setting's value. */
    fun state(): String {
        val r = EsDeEmulators.report
        return when {
            !r.found -> Tx.s(R.string.library_settings_esde_none)
            r.broken != null -> Tx.s(R.string.library_settings_esde_broken, Sides.ltr(r.broken))
            else -> Tx.p(R.plurals.library_settings_esde_found, r.emulators)
        }
    }

    /** Reads the lists again and shows the library with what they say now; [say] puts the outcome in a toast. */
    fun look(ctx: Context, say: Boolean) {
        val app = ctx.applicationContext
        MainScope().launch {
            EsDeEmulators.readAgain()
            reloadLibrary(app, onlyIfChanged = true)
            if (say) Toasts.show(state())
        }
    }

    fun why(l: EsDeEmulators.Left): String = Tx.s(when (l.why) {
        Why.NoRule -> R.string.library_esde_no_rule
        Why.Unknown -> return Tx.s(R.string.library_esde_unknown, Sides.ltr(l.what))
        Why.NoScreen -> R.string.library_esde_no_screen
        Why.Closed -> R.string.library_esde_closed
        Why.AndroidApp -> R.string.library_esde_android
        Why.Unclear -> R.string.library_esde_unclear
    })

    /** "Lemon is gone from ES-DE. Eden plays instead.", when [choice] was one of its and [players] lacks it; else null. */
    fun gone(players: List<LaunchSpec>, choice: String?, instead: LaunchSpec?): String? {
        val name = EsDeEmulators.gone(players, choice) ?: return null
        return if (instead == null) Tx.s(R.string.library_esde_gone, name) else Tx.s(R.string.library_esde_gone_instead, name, PlayerChoices.label(instead))
    }

    /** [gone] for [game], started in [now], the first time only. */
    fun goneOnce(game: Game, now: LaunchSpec): String? {
        if (game.platform.isApps) return null
        val choice = game.meta.emulator ?: SystemPrefs.config(game.platform.id).player ?: return null
        val said = gone(game.platform.playersFor(game), choice, now) ?: return null
        return said.takeIf { told.add("${game.platform.id}|$choice") }
    }
}

/** Under a system's emulators: a chosen one that is gone, and the commands of ES-DE's that give none, with why. */
@Composable
internal fun EsDeNotes(players: List<LaunchSpec>, choice: String?, default: LaunchSpec?, left: List<EsDeEmulators.Left>) {
    val gone = EsDeText.gone(players, choice, default)
    if (gone == null && left.isEmpty()) return
    Column(Modifier.padding(start = 2.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (gone != null) Text(gone, style = MaterialTheme.typography.labelMedium, color = Palette.Peach, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (left.isNotEmpty()) {
            Text(Tx.s(R.string.library_esde_left), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            left.take(EsDeText.LINES).forEach { l ->
                Text(Tx.s(R.string.library_esde_left_line, l.label, EsDeText.why(l)), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (left.size > EsDeText.LINES) Text(Tx.p(R.plurals.library_esde_left_more, left.size - EsDeText.LINES), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
        }
    }
}
