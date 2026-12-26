package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.NameTrouble
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore

/*
 * The player's own statuses: making one, changing it and deleting it. Opened from the Status page of a game
 * (StatusUi.page), and drawn once in the app root under the keyboard and the confirm popup, which it uses.
 */
object StatusEditor {
    const val ROUTE = "statuseditor"

    /** The status being made or changed, kept here until it is saved; null while no editor is open. */
    var draft by mutableStateOf<OwnStatus?>(null)
        private set

    /** The list of the player's statuses, to pick one to change (behind the editor when it was opened from there). */
    var list by mutableStateOf(false)
        private set

    /** The game a new status is for: it gets it once saved. */
    private var game: String? = null

    val open: Boolean get() = draft != null || list

    /** Whether [draft] is a new one. */
    val fresh: Boolean get() = draft.let { d -> d != null && OwnStore.data.status(d.id) == null }

    /** Makes a new status, for [g]: its name first. */
    fun create(g: Game?) {
        val mine = OwnStore.data.statuses
        if (mine.size >= OwnStatus.MAX) { Sounds.error(); Toasts.show(Tx.s(R.string.screens_status_full, OwnStatus.MAX)); return }
        game = g?.key
        list = false
        // An icon and a colour none of theirs has yet, while there are any.
        val icon = OwnStatus.ICONS.map { it.first }.let { all -> all.firstOrNull { i -> mine.none { it.icon == i } } ?: all.first() }
        val color = OwnStatus.COLORS.let { all -> all.firstOrNull { c -> mine.none { it.tint == c } } ?: all.first() }
        show(OwnStatus(OwnStatus.newId(), "", icon, color))
        askName()
    }

    /** Custom colour: the picker on the status's colour, shown as its mark and name will be. */
    fun askColour() {
        val d = draft ?: return
        ColourPicker.open(
            Tx.s(R.string.screens_status_own_color), d.color,
            preview = { c ->
                val now = d.copy(tint = c.toHex())
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.size(84.dp).clip(CircleShape)) { StatusMarkArt(now, big = true) }
                    androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
                    Text(now.name.ifEmpty { Tx.s(R.string.screens_status_own_name) }, style = MaterialTheme.typography.titleMedium, color = now.color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
        ) { c -> change { it.copy(tint = c.toHex()) } }
    }

    /** The player's statuses, to change or delete one. */
    fun manage() {
        game = null
        FocusMemory.forget(LIST)
        list = true
        Nav.focusTick++
    }

    fun edit(s: OwnStatus) { game = null; show(s) }

    private fun show(s: OwnStatus) {
        FocusMemory.forget(ROUTE)
        FocusMemory.remember(ROUTE, "name")
        draft = s
        Nav.focusTick++
    }

    fun change(f: (OwnStatus) -> OwnStatus) { draft = draft?.let(f) }

    fun askName() {
        val d = draft ?: return
        TextEntry.ask({ Tx.s(R.string.screens_status_own_name) }, d.name) { t -> change { it.copy(name = OwnStatus.tidy(t)) } }
    }

    fun save() {
        val d = draft ?: return
        val data = OwnStore.data
        when (data.trouble(d.name, d.id, GameStatus.entries.map { it.label })) {
            NameTrouble.Empty -> { Sounds.error(); Toasts.show(Tx.s(R.string.screens_status_own_name_first)); return }
            NameTrouble.Taken -> { Sounds.error(); Toasts.show(Tx.s(R.string.screens_status_own_taken)); return }
            null -> Unit
        }
        val new = fresh
        val s = d.copy(name = OwnStatus.tidy(d.name))
        OwnStore.update { it.with(s) }
        val g = game?.let { Libraries.byKey(it) }
        draft = null
        game = null
        Nav.focusTick++
        if (new && g != null) StatusUi.set(g, s) else Sounds.confirm()
    }

    /** Asks once, with how many games lose it. */
    fun askDelete() {
        val d = draft ?: return
        val n = OwnStore.gamesWith(d.id)
        Confirm.ask(
            Tx.s(R.string.screens_status_own_delete_ask, d.name),
            if (n == 0) Tx.s(R.string.screens_status_own_delete_none) else Tx.p(R.plurals.screens_status_own_delete_games, n),
            Tx.s(R.string.screens_status_own_delete),
        ) {
            OwnStore.deleteStatus(d.id)
            draft = null
            if (OwnStore.data.statuses.isEmpty()) list = false
            Nav.focusTick++
            Toasts.show(Tx.s(R.string.screens_status_own_deleted, d.name))
        }
    }

    /** B: out of the editor without saving, then out of the list. */
    fun back() {
        if (draft != null) draft = null else list = false
        game = null
        Nav.focusTick++
    }

    const val LIST = "statuseditor:list"
}

@Composable
fun StatusEditorOverlay() {
    val d = StatusEditor.draft
    val open = StatusEditor.open
    val asking = TextEntry.request != null || Confirm.request != null
    PanelGuard(open)
    InterceptButtons(open && !asking) { b ->
        if (b == Button.Start && StatusEditor.draft != null) StatusEditor.save()
        true
    }
    val shown = rememberLatest(d)
    // Which of the two it is, kept while the popup closes.
    val editing = rememberLatest(if (open) d != null else null) ?: false
    OverlayPanel(open, onClose = { StatusEditor.back() }) {
        PopupWithHints(open && !asking, hints = {
            ButtonHint("A", Tx.s(R.string.screens_status_own_choose), Palette.Mint)
            if (d != null) ButtonHint("Start", Tx.s(R.string.screens_status_own_save), Palette.Butter)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { StatusEditor.back() })
        }) { if (editing) shown?.let { Editor(it) } else StatusList() }
    }
}

@Composable
private fun StatusList() {
    val mine = OwnStore.data.statuses
    val target = rememberFocusTarget(StatusEditor.LIST, mine.map { it.id })
    PanelSurface(Modifier.width(460.dp)) {
        Text(Tx.s(R.string.screens_status_edit), Modifier.padding(start = 6.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        val scroll = rememberScrollState()
        Column(Modifier.heightIn(max = 330.dp).fadingEdges(scroll).verticalScroll(scroll).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in mine) FocusCard(
                Modifier.fillMaxWidth().height(46.dp).takesFocus(StatusEditor.LIST, s.id, s.id == target), glow = s.color, shape = RoundedCornerShape(23.dp),
                onFocus = { FocusMemory.remember(StatusEditor.LIST, s.id) }, onClick = { StatusEditor.edit(s) },
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape)) { StatusMarkArt(s) }
                    Spacer(Modifier.width(12.dp))
                    Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(endChevron, style = MaterialTheme.typography.titleMedium, color = Palette.Muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Editor(d: OwnStatus) {
    val route = StatusEditor.ROUTE
    val isNew = OwnStore.data.status(d.id) == null
    val icons = OwnStatus.ICONS
    val colors = OwnStatus.COLORS
    val keys = listOf("name") + icons.map { "i:${it.first}" } + colors.map { "c:$it" } + "c:custom" + listOfNotNull("delete".takeIf { !isNew }, "save")
    val target = rememberFocusTarget(route, keys)
    PanelSurface(Modifier.width(660.dp)) {
        Text(
            Tx.s(if (isNew) R.string.screens_status_new else R.string.screens_status_edit_one), Modifier.padding(start = 6.dp, bottom = 2.dp),
            style = MaterialTheme.typography.titleLarge, maxLines = 1,
        )
        // On a short screen the choices scroll; Save stays.
        val scroll = rememberScrollState()
        Row(Modifier.weight(1f, fill = false).fadingEdges(scroll).verticalScroll(scroll).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // How it will look, as large as it gets.
            Column(Modifier.width(168.dp).padding(end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(104.dp).clip(CircleShape)) { StatusMarkArt(d, big = true) }
                Text(
                    d.name.ifEmpty { Tx.s(R.string.screens_status_own_name) }, style = MaterialTheme.typography.titleMedium,
                    color = if (d.name.isEmpty()) Palette.Muted else d.color, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusCard(
                    Modifier.fillMaxWidth().height(48.dp).takesFocus(route, "name", target == "name"), glow = Palette.Mint, shape = RoundedCornerShape(16.dp),
                    onFocus = { FocusMemory.remember(route, "name") }, onClick = { StatusEditor.askName() },
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Tx.s(R.string.screens_status_own_name), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            d.name.ifEmpty { Tx.s(R.string.screens_status_own_hint) }, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                            color = if (d.name.isEmpty()) Palette.Muted.copy(alpha = 0.6f) else Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Label(Tx.s(R.string.screens_status_own_icon))
                icons.chunked(6).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for ((id, mark) in line) Pick("i:$id", target, d.icon == id, d.color, { StatusEditor.change { it.copy(icon = id) } }) {
                            Text(mark, style = MaterialTheme.typography.titleLarge, color = if (d.icon == id) d.color else Palette.Text, maxLines = 1)
                        }
                    }
                }
                Label(Tx.s(R.string.screens_status_own_color))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (c in colors) Pick("c:$c", target, d.tint == c, ownColor(c), { StatusEditor.change { it.copy(tint = c) } }) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(ownColor(c)))
                    }
                    // Any other colour: the picker, on the one it has.
                    val own = OwnStatus.custom(d.tint)
                    Pick("c:custom", target, own != null, if (own != null) d.color else Palette.Text, { StatusEditor.askColour() }) {
                        if (own != null) Box(Modifier.size(24.dp).clip(CircleShape).background(d.color)) else AnyColourMark(Modifier.size(24.dp))
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.End).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!isNew) PillButton(Tx.s(R.string.screens_status_own_delete), Palette.Peach, Modifier.takesFocus(route, "delete", target == "delete")) { StatusEditor.askDelete() }
            PillButton(Tx.s(R.string.screens_status_own_save), Palette.Mint, Modifier.takesFocus(route, "save", target == "save"), filled = true) { StatusEditor.save() }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)

/** One icon or colour to pick, ringed while it is the one. */
@Composable
private fun Pick(key: String, target: String?, on: Boolean, color: Color, pick: () -> Unit, content: @Composable () -> Unit) {
    FocusCard(
        Modifier.size(44.dp).takesFocus(StatusEditor.ROUTE, key, key == target), glow = color, shape = CircleShape,
        onFocus = { FocusMemory.remember(StatusEditor.ROUTE, key) }, onClick = { pick(); Sounds.toggle(true) },
    ) {
        Box(
            Modifier.fillMaxSize().then(if (on) Modifier.background(color.copy(alpha = 0.18f)).border(2.dp, color, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}
