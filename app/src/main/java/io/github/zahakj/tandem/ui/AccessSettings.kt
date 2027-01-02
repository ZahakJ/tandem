package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Access.Way
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.access.OneYes
import io.github.zahakj.tandem.ui.whatsnew.Tint
import io.github.zahakj.tandem.ui.whatsnew.color
import rikka.shizuku.Shizuku

/**
 * Device access in Settings and setup (access/Access.kt): the ways there are on this handheld, and what choosing one
 * asks first. The handheld's own is only ever turned on by the question here ([askHandheld]).
 */
@Composable
internal fun accessRow(): SettingRow {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Handheld.look() }
    // Follows the helper and Shizuku coming and going and the permission answer, not just coming back to Tandem.
    val now = remember(ShizukuWatch.version) { shown(ctx) }
    val options = buildList {
        if (Handheld.offered == true || now == Way.Handheld) add(Way.Handheld.id to Tx.s(R.string.settings_access_handheld))
        add(Way.Shizuku.id to "Shizuku")
        add(Way.Off.id to Tx.s(R.string.common_off))
    }
    val state = remember(ShizukuWatch.version) { Handheld.state }
    val value = if (now != Way.Handheld) options.first { it.first == now.id }.second else standing(state)?.let { Tx.s(it) } ?: options.first().second
    val trouble = trouble(state).takeIf { now == Way.Handheld }
    // What is on for Tandem, whoever switched it on: with device access that may have been Tandem, without a word. It stays
    // on with access turned off again, so it is said then too.
    val given = remember(ShizukuWatch.version, OneYes.changed, settingsResumes(), Lang.revision.intValue) { OneYesAsk.line(ctx) }
    lateinit var row: SettingRow
    row = SettingRow(
        Tx.s(R.string.settings_access), value, Palette.Lavender, icon = Glyph.Gamepad,
        help = trouble?.let { Tx.s(it) } ?: listOfNotNull(Tx.s(R.string.settings_access_help), given).joinToString("\n"),
        keywords = "resume running games continue suspend shizuku root permission privileged adb",
        options = options, selected = now.id,
        optionDetails = mapOf(
            Way.Handheld.id to Tx.s(R.string.settings_access_handheld_detail),
            Way.Shizuku.id to Tx.s(R.string.settings_access_shizuku_detail),
            Way.Off.id to Tx.s(R.string.settings_access_off_detail),
        ),
        pick = { id -> pick(ctx, Way.entries.first { it.id == id }) },
        en = "Device access", said = now == Way.Handheld && value != options.first().second,
    ) { ChoicePicker.open(row) }
    return row
}

/** The way in use, or the one that would be: without a choice, Shizuku where it allows Tandem. */
private fun shown(ctx: Context): Way = Access.leaving ?: Access.way(ctx) ?: if (Shell.shizuku()) Way.Shizuku else Way.Off

/** What the row says while the handheld's own is chosen but not up. */
internal fun standing(state: Handheld.State): Int? = when (state) {
    Handheld.State.Starting -> R.string.settings_access_starting
    Handheld.State.Silent -> R.string.settings_access_silent
    Handheld.State.Refused -> R.string.settings_access_refused
    else -> null
}

/** What went wrong, and what works instead. */
internal fun trouble(state: Handheld.State): Int? = when (state) {
    Handheld.State.Silent -> R.string.settings_access_silent_said
    Handheld.State.Refused -> R.string.settings_access_refused_said
    else -> null
}

private fun pick(ctx: Context, way: Way) = when (way) {
    Way.Handheld -> if (Access.leaving == null && Access.handheld(ctx) && Handheld.state == Handheld.State.On) Unit else askHandheld(ctx)
    Way.Shizuku -> Access.leave(ctx, way) { askShizuku() }
    Way.Off -> Access.leave(ctx, way)
}

/** The words for something that needs root: on a handheld with its own access, turning that on is enough. */
internal fun needsRoot(@androidx.annotation.StringRes elsewhere: Int, help: Boolean = false): Int = when {
    Handheld.offered != true -> elsewhere
    help -> R.string.home_play_needs_shizuku_toast
    else -> R.string.home_play_needs_shizuku
}

/** Says what the handheld's own access allows, and turns it on when the player says so. */
internal fun askHandheld(ctx: Context) {
    val q = handheldQuestion(ctx)
    Confirm.ask(q.title, q.detail, q.yes, body = q.body, action = q.action)
}

/** That question: for the popup on the home, and for the companion beside a game (CompanionMusic.kt), where no popup is. */
internal fun handheldQuestion(ctx: Context) = ConfirmRequest({ Tx.s(R.string.settings_access_ask) }, { Tx.s(R.string.settings_access_ask_off) }, { Tx.s(R.string.settings_access_turn_on) }, { turnOnHandheld(ctx) }, body = { AccessAllows(gap = 4.dp) })

/**
 * All that the handheld's own access allows, in rows short enough to be read: the question's and setup's. Whatever
 * access/Rules.kt lets through belongs to one of them.
 */
@Composable
internal fun AccessAllows(modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp = 6.dp) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        for ((icon, tint, words) in allows) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(icon, tint.color(), 34.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Tx.s(words.first), style = MaterialTheme.typography.titleSmall)
                Text(Tx.s(words.second), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    }
}

/** What it does, its color, and the words for it. */
internal val allows get() = listOf(
    Triple(Glyph.Gamepad, Tint.Mint, R.string.settings_access_apps to R.string.settings_access_apps_detail),
    Triple(Glyph.Screens, Tint.Sky, R.string.settings_access_screen to R.string.settings_access_screen_detail),
    Triple(Glyph.Wifi, Tint.Lavender, R.string.settings_access_wireless to R.string.settings_access_wireless_detail),
    Triple(Glyph.Save, Tint.Peach, R.string.settings_access_saves to R.string.settings_access_saves_detail),
    Triple(Glyph.Gear, Tint.Mint, R.string.settings_access_system to R.string.settings_access_system_detail),
)

/** Turns it on, off the main thread, and says how it went. Only from a button that said what it allows. */
internal fun turnOnHandheld(ctx: Context) {
    val app = ctx.applicationContext
    Thread({
        val on = Access.turnOn(app)
        val said = if (on) R.string.settings_access_on else trouble(Handheld.state) ?: R.string.settings_access_refused_said
        android.os.Handler(android.os.Looper.getMainLooper()).post { Toasts.show(Tx.s(said)) }
    }, "tandem-access-on").start()
}

/**
 * Something needs device access and hasn't got it: asks for the way this handheld has, or says what to do first. From
 * any page that can't go on without it.
 */
fun askAccess(ctx: Context) {
    val own = Access.handheld(ctx)
    when {
        Shell.ready() -> Toasts.show(Tx.s(R.string.settings_access_on))
        own -> trouble(Handheld.state)?.let { Toasts.show(Tx.s(it)) } ?: turnOnHandheld(ctx)
        Handheld.offered == true && Access.way(ctx) != Way.Shizuku -> askHandheld(ctx)
        // Turned off by the player: only they turn it on again.
        Access.off(ctx) -> Confirm.ask({ Tx.s(R.string.settings_access_shizuku_ask) }, { Tx.s(R.string.settings_access_shizuku_detail) }, { Tx.s(R.string.settings_access_turn_on) }) {
            Access.choose(ctx, Way.Shizuku); askShizuku()
        }
        else -> askShizuku()
    }
}

/** Asks Shizuku for permission, or explains what to do first. */
internal fun askShizuku() {
    val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    when {
        Shell.shizuku() -> Toasts.show(Tx.s(R.string.settings_shizuku_on))
        alive -> Shizuku.requestPermission(1)
        else -> Toasts.show(Tx.s(R.string.settings_shizuku_start))
    }
}
