package io.github.zahakj.tandem.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.monitor.MiddleMode
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorPrefs
import io.github.zahakj.tandem.monitor.Sampler
import io.github.zahakj.tandem.monitor.Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Tandem Monitor inside Tandem's own process: System's Monitor tab (the top screen, timing Tandem's own frames and the
 * handheld's numbers while it is open) and the companion's face when the monitor can't have its own window (no
 * permission to draw over apps). Both sample only while they show, through the same Sampler the monitor's process uses.
 */

/** Made-up numbers for the screenshots (app/src/shots, MonitorShot): shown instead of sampling when set. */
internal object MonitorDemo {
    var snap: Snapshot? = null
}

/** A [Sampler] for as long as this is composed and [on]: its newest snapshot. */
@Composable
fun rememberMonitor(target: String?, on: Boolean): Snapshot {
    MonitorDemo.snap?.let { return it }
    val ctx = LocalContext.current
    var snap by remember { mutableStateOf(Snapshot()) }
    val sampler = remember { Sampler(ctx) { snap = it } }
    DisposableEffect(on, target) {
        sampler.target = target
        if (on) sampler.start() else sampler.stop()
        onDispose { sampler.stop() }
    }
    DisposableEffect(Unit) { onDispose { sampler.shutdown() } }
    return snap
}

/** System's Monitor tab. */
@Composable
internal fun MonitorTab() {
    val ctx = LocalContext.current
    val resumed = rememberResumed()
    val snap = rememberMonitor(ctx.packageName, resumed)
    val settings = MonitorLink.settings
    Row(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        SystemPanel(Modifier.weight(1f).fillMaxHeight(), Palette.Sky) {
            MonitorPanel(snap, settings.copy(debug = true), Modifier.fillMaxSize())
        }
        Column(Modifier.width(230.dp).fillMaxHeight().padding(vertical = FocusRoom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val route = "system-monitor"
            val target = rememberFocusTarget(route, listOf("show", "size"))
            MonitorAction(Tx.s(R.string.monitor_show_bottom), Palette.Mint, Modifier.takesFocus(route, "show", target == "show")) { showOnBottom(ctx as Activity, null) }
            MonitorAction(Tx.s(R.string.monitor_size) + " · " + Tx.s(if (settings.mini) R.string.common_on else R.string.common_off), Palette.Sky, Modifier.takesFocus(route, "size", target == "size")) {
                MonitorLink.update(ctx) { it.copy(mini = !it.mini) }
                Sounds.toggle(!settings.mini)
            }
            MonitorFacts()
        }
    }
}

@Composable
private fun MonitorAction(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(modifier.fillMaxWidth().height(46.dp), glow = color, shape = RoundedCornerShape(50), lifts = false, onClick = onClick) {
        Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.16f)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = Palette.readable(color), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The middle button's state and the monitor process's last crash. */
@Composable
private fun MonitorFacts() {
    val ctx = LocalContext.current
    val facts by produceState<Pair<String?, Int?>>(null to null) {
        value = withContext(Dispatchers.IO) { MonitorPrefs.lastCrash(ctx) to MonitorPrefs.learnedKey(ctx) }
    }
    val (crash, key) = facts
    val mode = MonitorLink.settings.middleMode
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(Tx.s(R.string.monitor_middle), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
        Text(middleLabel(mode), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (mode != MiddleMode.Ayn) {
            Text(
                Tx.s(if (MonitorLink.healthy()) R.string.monitor_process_ok else R.string.monitor_process_down),
                style = MaterialTheme.typography.labelMedium, color = if (MonitorLink.healthy()) Palette.Mint else Palette.Peach, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (key != null) Tx.s(R.string.monitor_key_learned, key) else Tx.s(R.string.monitor_key_unknown),
                style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        val crashLine = crash?.let { c ->
            val at = c.lineSequence().firstOrNull()?.toLongOrNull()
            val what = c.lineSequence().drop(1).firstOrNull().orEmpty().substringAfterLast('.').take(60)
            Tx.s(R.string.monitor_last_crash, at?.let { Dates.main(it, DateKind.Added) } ?: "?", what)
        } ?: Tx.s(R.string.monitor_no_crash)
        Text(crashLine, style = MaterialTheme.typography.labelMedium, color = if (crash != null) Palette.Butter else Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

internal fun middleLabel(m: MiddleMode): String = Tx.s(
    when (m) {
        MiddleMode.Monitor -> R.string.monitor_middle_monitor
        MiddleMode.Ayn -> R.string.monitor_middle_ayn
        MiddleMode.Split -> R.string.monitor_middle_split
    },
)

/**
 * Shows the monitor's own window on the bottom screen ([display], -1 for the second screen), timing [pkg]. Without the
 * permission to draw over apps it asks Shizuku for it; without Shizuku it says so and [fallback] runs instead.
 */
fun showOnBottom(activity: Activity, pkg: String?, display: Int = -1, fallback: (() -> Unit)? = null) {
    val app = activity.applicationContext
    Thread({
        val ok = MonitorLink.grantOverlay(app)
        activity.runOnUiThread {
            if (ok) MonitorLink.show(app, display, pkg)
            else if (fallback != null) fallback()
            else { Sounds.error(); Toasts.show(Tx.s(R.string.monitor_no_overlay)) }
        }
    }, "tandem-monitor-show").start()
}

/** What the bottom screen shows while System's Monitor tab is open: what the numbers mean. */
@Composable
internal fun MonitorBottom() {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Tx.s(R.string.monitor_title), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        for ((title, text) in listOf(
            R.string.monitor_display_fps to R.string.monitor_explain_display,
            R.string.monitor_game_fps to R.string.monitor_explain_game,
            R.string.monitor_pacing to R.string.monitor_explain_pacing,
            R.string.monitor_verdict to R.string.monitor_explain_verdict,
        )) {
            Column(Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(Tx.s(title), style = MaterialTheme.typography.titleSmall, color = Palette.Sky, maxLines = 1)
                Text(Tx.s(text), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The companion's Monitor face (GameCompanion.MONITOR): the monitor drawn in the companion, timing [pkg]. */
@Composable
internal fun CompanionMonitorFace(pkg: String?, activity: io.github.zahakj.tandem.CompanionActivity, resumed: Boolean) {
    val snap = rememberMonitor(pkg, resumed)
    MonitorPanel(snap, MonitorLink.settings, Modifier.fillMaxSize(), onClose = { activity.setMode(io.github.zahakj.tandem.GameCompanion.ART) })
}
