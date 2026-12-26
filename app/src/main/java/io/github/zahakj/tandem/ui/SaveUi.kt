package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.saves.SaveCard
import io.github.zahakj.tandem.saves.SaveDesk
import io.github.zahakj.tandem.saves.SaveHold
import io.github.zahakj.tandem.saves.SaveLink
import io.github.zahakj.tandem.saves.SaveSetUp
import io.github.zahakj.tandem.saves.SaveState
import io.github.zahakj.tandem.saves.SaveStatus
import io.github.zahakj.tandem.saves.TurnedOn

/*
 * Saves kept on the player's own PC, as the player meets them: the page that turns them on, the Saves row of a
 * game's Y menu and its small sheet, the question when both sides changed, and the mark on a game that needs an
 * answer. All of it reads and calls one [SaveDesk]; nothing here knows how saves travel.
 */

/** No PC and nothing kept: what the screens see until the connection gives them a desk. */
private object NoDesk : SaveDesk {
    override val on = false
    override val place: String? = null
    override val setUp: SaveSetUp? = null
    override fun state(gameKey: String) = SaveState(SaveStatus.Off)
    override fun turnOn(join: Boolean, done: (TurnedOn) -> Unit) = done(TurnedOn.NoPc)
    override fun turnOff() {}
    override fun syncNow(gameKey: String) {}
    override fun choose(gameKey: String, keep: String?) {}
    override fun versions(gameKey: String, done: (List<SaveCard>) -> Unit) = done(emptyList())
    override fun restore(gameKey: String, id: String) {}
}

object SaveUi {
    const val ROUTE = "saves"

    /** The desk the screens read; set by the connection once it is there. */
    var desk: SaveDesk by mutableStateOf(NoDesk)

    /** Whether a game's menu has a Saves row: once a PC is connected, or saves are on. */
    val offered: Boolean get() = desk.on || desk.setUp != null

    enum class Page { Sheet, Earlier, Question, TurnOn }

    var game by mutableStateOf<Game?>(null)
        private set
    private var shown by mutableStateOf<Page?>(null)
    /** The page open. While it is about a game the other screen shows that game: the wrong save is easily kept otherwise. */
    var page: Page?
        get() = shown
        private set(value) { shown = value; Selection.about = game?.takeIf { value != null }?.let { Selected.GameItem(it) } }
    var earlier by mutableStateOf<List<SaveCard>?>(null)
        private set
    /** What turning on came to, while it is shown; null before and while asking. */
    var turned by mutableStateOf<TurnedOn?>(null)
        private set
    var asking by mutableStateOf(false)
        private set

    fun open(g: Game) {
        game = g
        FocusMemory.forget(ROUTE)
        page = when {
            !desk.on -> Page.TurnOn
            desk.state(g.key).status == SaveStatus.NeedsChoice -> Page.Question
            else -> Page.Sheet
        }
        turned = null
    }

    /** The page that turns saves on, from Settings. */
    fun openTurnOn() { game = null; turned = null; FocusMemory.forget(ROUTE); page = Page.TurnOn }

    fun close() { page = null; earlier = null; asking = false; Nav.focusTick++ }

    /** B: a page back, or out. */
    fun back() {
        when (page) {
            Page.Earlier -> show(Page.Sheet)
            Page.Question -> if (game != null && desk.on) show(Page.Sheet) else close()
            else -> close()
        }
    }

    fun show(p: Page) {
        FocusMemory.forget(ROUTE)
        if (p == Page.Earlier) { earlier = null; game?.let { g -> desk.versions(g.key) { earlier = it } } }
        page = p
        Nav.focusTick++
    }

    fun turnOn(join: Boolean = false) {
        asking = true
        desk.turnOn(join) { t ->
            asking = false
            turned = t
            if (t == TurnedOn.Ready) { Toasts.show(Tx.s(R.string.saves_on_ready)); val g = game; if (g != null) show(Page.Sheet) else close() }
            Nav.focusTick++
        }
    }

    fun choose(keep: String?) { game?.let { desk.choose(it.key, keep) }; if (page == Page.Question) show(Page.Sheet) }

    fun restore(c: SaveCard) {
        val g = game ?: return
        Confirm.ask({ Tx.s(R.string.saves_restore_ask) }, { Tx.s(R.string.saves_restore_detail) }, { Tx.s(R.string.saves_restore) }) { desk.restore(g.key, c.id); show(Page.Sheet) }
    }

    /** The state in a word or two. */
    fun word(s: SaveStatus): String = Tx.s(
        when (s) {
            SaveStatus.Off -> R.string.saves_off
            SaveStatus.NoSave -> R.string.saves_none
            SaveStatus.UpToDate -> R.string.saves_fine
            SaveStatus.Sending -> R.string.saves_sending
            SaveStatus.Waiting -> R.string.saves_waiting
            SaveStatus.NeedsChoice -> R.string.saves_choice
            SaveStatus.ThisDeviceOnly -> R.string.saves_here_only
            SaveStatus.NotCovered -> R.string.saves_not_covered
        },
    )

    /** Only a state that wants the player gets a colour; waiting is grey, never an error. */
    fun color(s: SaveStatus): Color = when (s) {
        SaveStatus.UpToDate -> Palette.Mint
        SaveStatus.Sending -> Palette.Sky
        SaveStatus.NeedsChoice -> Palette.Butter
        else -> Palette.Muted
    }

    /** Day and time with the month in words, in the player's language and clock habits; to the [second] where minutes don't tell. */
    fun time(ms: Long, second: Boolean = false): String {
        val locale = Lang.locale
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, if (second) "dMMMyjms" else "dMMMyjm")
        return java.text.SimpleDateFormat(pattern, locale).format(java.util.Date(ms))
    }

    /** "2 minutes later": how much newer a save is than the other, when that is under a day; null when the days tell. */
    fun later(ms: Long): String? {
        val (n, unit) = when {
            ms < 1_000 -> return null
            ms < 60_000 -> ms / 1_000 to android.icu.util.MeasureUnit.SECOND
            ms < 3_600_000 -> ms / 60_000 to android.icu.util.MeasureUnit.MINUTE
            ms < 86_400_000 -> ms / 3_600_000 to android.icu.util.MeasureUnit.HOUR
            else -> return null
        }
        return Tx.s(R.string.saves_q_later, android.icu.text.MeasureFormat.getInstance(Lang.locale, android.icu.text.MeasureFormat.FormatWidth.WIDE).format(android.icu.util.Measure(n, unit)))
    }

    /** The name of the device that made [c]; with its code when another of [all] has the same name. */
    fun device(c: SaveCard, all: List<SaveCard>): String =
        if (c.code.isEmpty() || all.none { it.device == c.device && it.code.isNotEmpty() && it.code != c.code }) c.device else "${c.device} · ${c.code}"

    /** The Saves row of a Y menu; [close] closes the menu first. */
    fun action(g: Game, close: () -> Unit): MenuAction {
        val s = desk.state(g.key).status
        return MenuAction("saves", Tx.s(R.string.saves_title), Glyph.Cloud, color(s).takeIf { s != SaveStatus.Off } ?: Palette.Sky, value = word(s), help = Tx.s(R.string.saves_help)) { close(); open(g) }
    }

    /** Settings: on or off, and where saves are kept. */
    fun settingsValue(): String = if (!desk.on) Tx.s(R.string.saves_off) else desk.place?.let { Tx.s(R.string.saves_on_at, it) } ?: Tx.s(R.string.saves_on)
}

@Composable
fun SaveOverlay() {
    val page = SaveUi.page
    val shown = rememberLatest(page)
    PanelGuard(page != null)
    OverlayPanel(page != null, onClose = { SaveUi.back() }) {
        val now = shown ?: return@OverlayPanel
        PopupWithHints(page != null, hints = {
            ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint, tappable = false)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { SaveUi.back() })
        }) {
            when (now) {
                SaveUi.Page.Sheet -> SaveSheet()
                SaveUi.Page.Earlier -> SaveEarlier()
                SaveUi.Page.Question -> SaveQuestion()
                SaveUi.Page.TurnOn -> SaveTurnOn()
            }
        }
    }
}

@Composable
private fun SaveHead(title: String, sub: String?) {
    Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (sub != null) Text(sub, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium.forNames(), color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun SaveChoice(id: String, target: String?, label: String, color: Color, value: String? = null, center: Boolean = false, onClick: () -> Unit) {
    FocusCard(Modifier.fillMaxWidth().height(52.dp).takesFocus(SaveUi.ROUTE, id, id == target), glow = color, shape = RoundedCornerShape(16.dp), onClick = onClick) {
        Row(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = if (center) TextAlign.Center else TextAlign.Start, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1)
        }
    }
}

/** The small sheet: how the save stands, when it last travelled, and the two things to do. */
@Composable
private fun SaveSheet() {
    val g = SaveUi.game ?: return
    val s = SaveUi.desk.state(g.key)
    val rows = buildList {
        if (s.status == SaveStatus.NeedsChoice) add("choose")
        if (s.status != SaveStatus.NotCovered) { add("sync"); add("earlier") }
    }
    val target = rememberFocusTarget(SaveUi.ROUTE, rows)
    PanelSurface(Modifier.width(460.dp)) {
        SaveHead(Tx.s(R.string.saves_title), g.title)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.CardHigh).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(SaveUi.color(s.status)))
            Column(Modifier.weight(1f)) {
                Text(SaveUi.word(s.status), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = s.why ?: if (s.lastSync > 0) Tx.s(R.string.saves_last, SaveUi.time(s.lastSync)) else Tx.s(R.string.saves_never)
                Text(line, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if ("choose" in rows) SaveChoice("choose", target, Tx.s(R.string.saves_choose), Palette.Butter) { SaveUi.show(SaveUi.Page.Question) }
            if ("sync" in rows) SaveChoice("sync", target, Tx.s(R.string.saves_sync_now), Palette.Mint) { SaveUi.desk.syncNow(g.key) }
            if ("earlier" in rows) SaveChoice("earlier", target, Tx.s(R.string.saves_earlier), Palette.Sky) { SaveUi.show(SaveUi.Page.Earlier) }
        }
    }
}

@Composable
private fun SaveEarlier() {
    val g = SaveUi.game ?: return
    val all = SaveUi.earlier
    val ids = all.orEmpty().take(6).map { it.id }
    val target = rememberFocusTarget(SaveUi.ROUTE, ids)
    PanelSurface(Modifier.width(460.dp)) {
        SaveHead(Tx.s(R.string.saves_earlier), g.title)
        if (all != null && all.isEmpty()) Text(Tx.s(R.string.saves_earlier_none), Modifier.fillMaxWidth().padding(vertical = 18.dp), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted, textAlign = TextAlign.Center)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in all.orEmpty().take(6)) SaveChoice(c.id, target, SaveUi.time(c.time), Palette.Sky, value = listOf(SaveUi.device(c, all.orEmpty()), ShopWords.size(c.bytes)).joinParts()) { SaveUi.restore(c) }
        }
    }
}

/** A window with little height, as with Android's bars round it: the question's cards sit closer. */
@Composable
private fun lowWindow() = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 440

/** One side of the question: whose save, from when, whether it is the newer one, how large; A keeps it. */
@Composable
private fun SaveSide(id: String, target: String?, modifier: Modifier, whose: String, c: SaveCard, than: SaveCard?, keep: String, onClick: () -> Unit) {
    val both = listOfNotNull(c, than)
    // By the devices' own clocks, so a help for the eye and nothing more.
    val newer = than != null && c.time / 1000 > than.time / 1000
    val same = than != null && SaveUi.time(c.time) == SaveUi.time(than.time)
    val low = lowWindow()
    FocusCard(modifier.takesFocus(SaveUi.ROUTE, id, id == target), glow = Palette.Sky, shape = RoundedCornerShape(20.dp), onClick = onClick) { lit ->
        // At rest the card is outlined like something to go to, and what A does is written on a button, not a label.
        if (!lit) Box(Modifier.matchParentSize().border(1.5.dp, Palette.Sky.copy(alpha = 0.35f), RoundedCornerShape(20.dp)))
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (low) 8.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 1.dp else 5.dp)) {
            Row(Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(whose, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (newer) Pill(Tx.s(R.string.saves_q_newer), Palette.Mint)
            }
            Text(SaveUi.device(c, both), style = MaterialTheme.typography.titleLarge.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(SaveUi.time(c.time, second = same), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(if (newer) SaveUi.later(c.time - than.time) else null, ShopWords.size(c.bytes)).joinParts(), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(top = if (low) 2.dp else 5.dp).clip(CircleShape).background(if (lit) Palette.Sky else Palette.Sky.copy(alpha = 0.22f)).padding(horizontal = 18.dp, vertical = 7.dp)) {
                Text(keep, style = MaterialTheme.typography.labelLarge, color = if (lit) Palette.NightDeep else Palette.Text, maxLines = 1)
            }
        }
    }
}

/** Both changed: the two saves side by side, the newer one marked but neither chosen, and a way to leave it for later. */
@Composable
private fun SaveQuestion() {
    val g = SaveUi.game ?: return
    val s = SaveUi.desk.state(g.key)
    val other = s.others.firstOrNull()
    // Only the state is remembered across a restart: until the two saves are read again there is nothing to choose between.
    val bare = s.mine == null && other == null
    val ids = listOfNotNull("later", "mine".takeIf { s.mine != null }, "other".takeIf { other != null }, "look".takeIf { bare })
    val target = rememberFocusTarget(SaveUi.ROUTE, ids)
    PanelSurface(Modifier.width(660.dp)) {
        SaveHead(Tx.s(R.string.saves_q_title), g.title)
        // Where even so there is no room, this part gives way, never the button under it.
        Column(Modifier.weight(1f, fill = false)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                s.mine?.let { SaveSide("mine", target, Modifier.weight(1f), Tx.s(R.string.saves_q_here), it, other, Tx.s(R.string.saves_keep_this)) { SaveUi.choose(null) } }
                other?.let {
                    // A save this very device made earlier is not another device's.
                    val own = it.code.isNotEmpty() && it.code == s.mine?.code
                    SaveSide("other", target, Modifier.weight(1f), Tx.s(if (own) R.string.saves_q_own else R.string.saves_q_other), it, s.mine, Tx.s(R.string.saves_keep_other)) { SaveUi.choose(it.id) }
                }
            }
            if (bare) SaveChoice("look", target, Tx.s(R.string.saves_look_again), Palette.Sky, center = true) { SaveUi.desk.syncNow(g.key) }
            else Text(Tx.s(R.string.saves_q_kept), Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2)
        }
        Spacer(Modifier.height(if (bare) 8.dp else 12.dp))
        Box(Modifier.align(Alignment.CenterHorizontally).then(if (bare) Modifier.fillMaxWidth() else Modifier.width(300.dp))) {
            SaveChoice("later", target, Tx.s(R.string.saves_later), Palette.Lavender, center = true) { SaveUi.close() }
        }
    }
}

/**
 * Over the launch: a newer save is on its way and takes long. How far it is, and A to play without it; the game starts
 * by itself once the save is here ([SaveHold]). B goes back, and so does leaving Tandem: no game opens over something else.
 */
@Composable
internal fun SaveHoldPanel() {
    val hold = SaveLink.hold
    val shown = rememberLatest(hold)
    val back = { SaveLink.hold?.answer(SaveHold.Answer.Back); Unit }
    PanelGuard(hold != null)
    if (hold != null) {
        val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        DisposableEffect(hold) {
            FocusMemory.forget(HOLD_ROUTE)
            val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) hold.answer(SaveHold.Answer.Back) }
            life.addObserver(o); onDispose { life.removeObserver(o) }
        }
    }
    OverlayPanel(hold != null, onClose = back, onBeside = {}) {
        val h = shown ?: return@OverlayPanel
        val target = rememberFocusTarget(HOLD_ROUTE, listOf("play"))
        PopupWithHints(hold != null, hints = {
            ButtonHint("A", Tx.s(R.string.saves_wait_play), Palette.Mint, tappable = false)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = back)
        }) {
            PanelSurface(Modifier.width(420.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(Tx.s(R.string.saves_wait), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(ShopWords.percent(kotlin.math.floor(h.progress * 100) / 100), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted, maxLines = 1)
                }
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Palette.CardHigh)) {
                    Box(Modifier.fillMaxWidth(h.progress.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(Palette.Mint))
                }
                Spacer(Modifier.height(14.dp))
                FocusCard(Modifier.fillMaxWidth().height(52.dp).takesFocus(HOLD_ROUTE, "play", target == "play"), glow = Palette.Mint, shape = RoundedCornerShape(16.dp), onClick = { h.answer(SaveHold.Answer.Play) }) {
                    Text(Tx.s(R.string.saves_wait_play), Modifier.align(Alignment.Center), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
                Text(Tx.s(R.string.saves_wait_play_help), Modifier.fillMaxWidth().padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
private const val HOLD_ROUTE = "saves-hold"

/** Turning saves on: where they go, that earlier ones are kept, that they stay the player's; then the one button. */
@Composable
private fun SaveTurnOn() {
    val desk = SaveUi.desk
    val turned = SaveUi.turned
    val ids = listOf("on")
    val target = rememberFocusTarget(SaveUi.ROUTE, ids)
    PanelSurface(Modifier.width(560.dp)) {
        SaveHead(Tx.s(R.string.saves_on_title), null)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.CardHigh).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (line in listOf(desk.place?.let { Tx.s(R.string.saves_on_where, it) } ?: Tx.s(R.string.saves_on_where_pc), Tx.s(R.string.saves_on_older), Tx.s(R.string.saves_on_private))) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Palette.Mint))
                    Text(line, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // No shared folder to keep them in (no PC, or another kind of connection): said plainly, with nothing to turn on.
        if (desk.setUp == null && desk.place == null) {
            Text(Tx.s(R.string.saves_on_need_folder), Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2)
            Spacer(Modifier.height(12.dp))
            SaveChoice("on", target, Tx.s(R.string.saves_close), Palette.Lavender, center = true) { SaveUi.close() }
            return@PanelSurface
        }
        desk.setUp?.let { c ->
            Text(Tx.s(R.string.saves_on_command), Modifier.padding(top = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                // One part to a line, broken only before an option, so nothing has to be read across a line end.
                val mono = MaterialTheme.typography.bodyLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                val slot = Tx.s(R.string.saves_on_folder)
                val lines = listOf(c.before.trim() + " " + slot) + c.after.trim().split(Regex(" (?=--)")).filter { it.isNotBlank() }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.NightDeep).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lines.forEachIndexed { i, line ->
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                append(if (i == 0) line.removeSuffix(slot) else "  $line")
                                if (i == 0) { pushStyle(androidx.compose.ui.text.SpanStyle(color = Palette.Mint)); append(slot); pop() }
                            },
                            style = mono, color = Palette.Text, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        val said = when (turned) {
            TurnedOn.Existing -> R.string.saves_on_existing
            TurnedOn.NotEmpty -> R.string.saves_on_notempty
            TurnedOn.NoPc -> R.string.saves_on_nopc
            TurnedOn.Denied -> R.string.saves_on_denied
            TurnedOn.ReadOnly -> R.string.saves_on_readonly
            else -> null
        }
        if (said != null) Text(Tx.s(said), Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = if (turned == TurnedOn.Existing) Palette.Text else Palette.Muted, textAlign = TextAlign.Center, maxLines = 2)
        Spacer(Modifier.height(12.dp))
        val label = when { SaveUi.asking -> R.string.saves_on_asking; turned == TurnedOn.Existing -> R.string.saves_on_join; turned != null -> R.string.shop_try_again; else -> R.string.saves_turn_on }
        SaveChoice("on", target, Tx.s(label), Palette.Mint, center = true) { if (!SaveUi.asking) SaveUi.turnOn(join = turned == TurnedOn.Existing) }
    }
}

/** A small mark for a game whose save needs the player's answer. Nothing at all for a game that is fine. */
@Composable
fun SaveMark(g: Game, modifier: Modifier = Modifier) {
    if (!SaveUi.desk.on || SaveUi.desk.state(g.key).status != SaveStatus.NeedsChoice) return
    Box(modifier.size(22.dp).clip(CircleShape).background(Palette.Butter), contentAlignment = Alignment.Center) {
        GlyphIcon(Glyph.Cloud, Palette.NightDeep, Modifier.size(14.dp))
    }
}

/** A desk that answers from memory, for pictures and for trying the screens without a PC. */
class FakeSaveDesk(on: Boolean = true, override val place: String? = "Living room PC") : SaveDesk {
    override var on by mutableStateOf(on)
    override var setUp: SaveSetUp? = SaveSetUp("rclone serve webdav ", " --addr :8091 --user tandem --pass sample-word-42", 8091)
    val states = androidx.compose.runtime.mutableStateMapOf<String, SaveState>()
    var earlier: List<SaveCard> = emptyList()
    var turns: TurnedOn = TurnedOn.Ready
    val calls = ArrayList<String>()
    override fun state(gameKey: String) = if (!on) SaveState(SaveStatus.Off) else states[gameKey] ?: SaveState(SaveStatus.NoSave)
    override fun turnOn(join: Boolean, done: (TurnedOn) -> Unit) { calls += "turnOn $join"; val t = if (join && turns == TurnedOn.Existing) TurnedOn.Ready else turns; if (t == TurnedOn.Ready) on = true; done(t) }
    override fun turnOff() { calls += "turnOff"; on = false }
    override fun syncNow(gameKey: String) { calls += "sync $gameKey" }
    override fun choose(gameKey: String, keep: String?) { calls += "choose $gameKey $keep"; states[gameKey] = SaveState(SaveStatus.UpToDate, System.currentTimeMillis()) }
    override fun versions(gameKey: String, done: (List<SaveCard>) -> Unit) = done(earlier)
    override fun restore(gameKey: String, id: String) { calls += "restore $gameKey $id" }
}
