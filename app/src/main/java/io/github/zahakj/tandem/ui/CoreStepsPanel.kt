package io.github.zahakj.tandem.ui

import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.zahakj.tandem.BuildConfig
import io.github.zahakj.tandem.CoreSteps
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroArchCores
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/** How to get RetroArch's cores (CoreSteps.kt), as one small panel wherever it is asked for. */
object CoreStepsPanel {
    /** Where it was asked for: by itself on the home, from Start, or by a game ([plan]) that would have opened without its core. */
    internal class Ask(val start: Boolean = false, val plan: Launcher.Plan? = null, val bottom: Boolean? = null)
    internal var ask by mutableStateOf<Ask?>(null)
        private set

    /** The cores that are left to get, by RetroArch's names for them, each with the systems it is for: "GB, GBA" to "mGBA". */
    internal val names: List<Pair<String, String>> get() = Libraries.all?.let { coresBySystem(CoreSteps.systems(it), Platforms.RETROARCH) }.orEmpty()

    /** Start has a row for it. */
    val due: Boolean get() = CoreSteps.state.systems.isNotEmpty() && names.isNotEmpty()

    fun show() = put(Ask(start = true))
    fun before(plan: Launcher.Plan, bottom: Boolean?) = put(Ask(plan = plan, bottom = bottom))
    internal fun byItself() = put(Ask())

    private fun put(a: Ask) { FocusMemory.forget(SPOT); ask = a }
    fun close() { ask = null; Nav.focusTick++ }
    internal const val SPOT = "cores"

    /** The home stands there alone and nothing else is asked, played or typed. */
    internal val free: Boolean get() = Nav.route == Route.Home && !Nav.overlayOpen && !StartMenu.open && !saverWouldIntrude() &&
        RunningGames.list.isEmpty() && LaunchFx.problem == null && LaunchFx.closeAsk == null && LaunchFx.playerAsk == null
}

/** Over the screens, once in the app's root. */
@Composable
internal fun CoreStepsOverlay() {
    val ctx = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    if (!LocalLibraryGuest.current) LaunchedEffect(life) {
        withContext(Dispatchers.IO) { CoreSteps.load(ctx) }
        // Once, on the home, when it has stood there quietly for a moment.
        combine(snapshotFlow { !CoreSteps.state.told && CoreStepsPanel.due && CoreStepsPanel.free }, life.currentStateFlow) { free, s -> free && s == Lifecycle.State.RESUMED }
            .collectLatest { if (it) { delay(900); CoreSteps.told(ctx); CoreStepsPanel.byItself() } }
    }
    val now = CoreStepsPanel.ask
    val shown = rememberLatest(now)
    PanelGuard(now != null)
    OverlayPanel(now != null, onClose = CoreStepsPanel::close) {
        val a = shown ?: return@OverlayPanel
        val names = remember(a) { CoreStepsPanel.names }
        val game = a.plan
        val core = remember(a) { game?.spec?.let(RetroArchCores::coreName) }
        // Before a game only its own core matters, and how to come back to it; the others stay in Start.
        val steps = if (game != null && core != null) Tx.s(R.string.play_problem_core_missing_text, core, game.game.title) else coreSteps
        val list: (@Composable () -> Unit)? = if (game != null && core != null) null else ({ CoreList(names) })
        PopupWithHints(now != null, hints = {
            ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
            ButtonHint("B", Tx.s(R.string.home_explainer_not_now), Palette.Lavender, onClick = CoreStepsPanel::close)
        }) { ProblemCard(Tx.s(R.string.getemu_over_cores), Tx.s(R.string.getemu_cores_why) + "\n" + steps, mood = 0, more = list) {
            RowButtons {
                @Composable fun row(key: String, words: String, first: Boolean = false, last: Boolean = false, act: () -> Unit) =
                    RowButton(Answer(words), LocalWordKeys.current(first, last).takesFocus(CoreStepsPanel.SPOT, key, first), if (first) Palette.Mint else Palette.Lavender) { CoreStepsPanel.close(); act() }
                row("open", Tx.s(R.string.play_problem_open_retroarch), first = true) {
                    CoreSteps.opened(ctx)
                    if (BuildConfig.PICTURES || !Emulators.openApp(ctx, Platforms.RETROARCH)) Toasts.show(Tx.s(R.string.getemu_cant_open, "RetroArch")) // tx-ok: its name
                }
                if (a.plan != null) row("anyway", Tx.s(R.string.play_problem_start_anyway), last = ScreenRoles.alone) { Launcher.launch(ctx, a.plan.game, a.bottom) }
                else row("have", Tx.s(R.string.cores_have), last = ScreenRoles.alone) { CoreSteps.done(ctx) }
                // On one screen the hint for B under the buttons says it, and the names of the cores need the room.
                if (!ScreenRoles.alone) row("not", Tx.s(R.string.home_explainer_not_now), last = true) {}
            }
        } }
    }
}

/** One core a line with the systems it is for, in two columns once there are many. */
@Composable
internal fun CoreList(names: List<Pair<String, String>>, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val rows = if (names.size > 3) names.chunked((names.size + 1) / 2) else listOf(names)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (part in rows) Column(Modifier.weight(1f)) {
            for ((of, core) in part) Text(Tx.isolate(of) + ": " + Tx.isolate(core), style = style, maxLines = 2)
        }
    }
}
