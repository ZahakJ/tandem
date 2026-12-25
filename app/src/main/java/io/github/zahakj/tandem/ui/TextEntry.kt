package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.KeyShapes
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Lang

/** A request for the user to type something with the controller. */
data class TextRequest(
    /** Asked for as it is drawn, so it follows a change of language. */
    val title: () -> String,
    val initial: String,
    val secret: Boolean,
    val onDone: (String) -> Unit,
    /** Gets the text after every key, for a search that narrows as you type (and the first text again on Cancel). */
    val onChange: ((String) -> Unit)? = null,
    /** Said under the title: where what is typed goes. */
    val note: (() -> String)? = null,
)

object TextEntry {
    var request by mutableStateOf<TextRequest?>(null)

    /** Opens the on-screen keyboard; [onDone] gets the text when the user presses Done, [onChange] after every key. */
    fun ask(title: () -> String, initial: String = "", secret: Boolean = false, onChange: ((String) -> Unit)? = null, note: (() -> String)? = null, start: String? = null, onDone: (String) -> Unit) {
        // Every keyboard opens on the middle of its letters, or on [start], the key most likely wanted first.
        if (start != null) FocusMemory.remember(ROUTE, "key:$start") else FocusMemory.forget(ROUTE)
        request = TextRequest(title, initial, secret, onDone, onChange, note)
    }
}

/**
 * A keyboard key's face: its label, tinted while [on] (Shift held, symbols switched in) and faded when [off] (a key
 * that does nothing right now). Shared by the controller keyboard here and the Deck (DeckPanel.kt).
 */
@Composable
internal fun KeyFace(
    label: String, on: Boolean, off: Boolean = false, modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = Palette.Lavender, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleSmall,
) {
    Box(
        modifier.fillMaxSize().background(if (on) tint.copy(alpha = 0.3f) else androidx.compose.ui.graphics.Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (off) Palette.Muted.copy(alpha = 0.5f) else Palette.Text
        // Drawn, as large as the letters: the fonts' own arrow is small and thin.
        if (label == Keys.SHIFT) GlyphIcon(Glyph.Shift, ink, Modifier.size(20.dp))
        else Text(label, style = style, color = ink, maxLines = 1)
    }
}

private const val ROUTE = "textentry"

/** What was copied, as text: the clipboard's first item, or null. Android tells the user when an app reads it. */
object ClipText {
    fun read(ctx: Context): String? = runCatching {
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return null
        if (!cm.hasPrimaryClip()) return null
        // A copied picture or file isn't read at all.
        val desc = cm.primaryClipDescription
        if (desc != null && !desc.hasMimeType("text/*")) return null
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
    }.getOrNull()
}

/**
 * The on-screen keyboard used anywhere text is needed (API keys, names), its keys those of [KeyLayout.full]. L1 or the
 * Shift key toggles capitals, L2 or "#+=" shows symbols; focus stays on its place. X deletes (and goes on while held), R2 types a space, R1 (or
 * the Paste key) adds what was copied as one line, Start is Done, B cancels. Rendered once in the app root, above
 * everything else.
 */
@Composable
fun TextEntryOverlay() {
    val req = TextEntry.request
    var text by remember(req) { mutableStateOf(req?.initial.orEmpty()) }
    var upper by remember(req) { mutableStateOf(false) }
    var symbols by remember(req) { mutableStateOf(false) }
    // A secret (a password) shows as dots but its last letter; Y shows it all while you check it.
    var reveal by remember(req) { mutableStateOf(false) }
    val close: () -> Unit = { TextEntry.request = null; Nav.focusTick++ }
    val done: () -> Unit = {
        val r = req
        if (r != null) { val t = text; close(); r.onDone(t) }
    }
    val cancel: () -> Unit = { req?.onChange?.invoke(req.initial); close() }
    val ctx = LocalContext.current
    // What was copied (a key from the browser), as one line, after what is typed; never shown in a toast or a log.
    val paste: () -> Unit = {
        val clip = KeyShapes.oneLine(ClipText.read(ctx))
        if (clip == null) { Sounds.error(); Toasts.show(Tx.s(R.string.menus_keyboard_nothing_copied)) }
        else { Sounds.key(); text += clip }
    }
    androidx.compose.runtime.LaunchedEffect(req, text) { req?.onChange?.invoke(text) }
    val shift: () -> Unit = { if (!symbols) { upper = !upper; Sounds.toggle(upper) } }
    val signs: () -> Unit = { symbols = !symbols; Sounds.toggle(symbols) }
    InterceptButtons(req != null) { b ->
        when (b) {
            Button.X -> text = text.dropLast(1)
            Button.L1 -> shift()
            Button.L2 -> signs()
            // R2 comes as the side panel's button where it opens that.
            Button.R2, Button.SidePanel -> { Sounds.key(); text += " " }
            Button.R1 -> paste()
            Button.Start -> done()
            Button.Y -> if (req?.secret == true) { reveal = !reveal; Sounds.toggle(reveal) }
            else -> Unit
        }
        true
    }
    KeyHold.Deletes(req != null)
    // A touch beside the keyboard never loses what was typed: a search keeps it and closes, anything else stays open.
    val beside: () -> Unit = { if (text == req?.initial.orEmpty()) cancel() else if (req?.onChange != null) done() }
    val shown = rememberLatest(req)
    OverlayPanel(req != null, onClose = cancel, onBeside = beside) {
        val r = shown ?: return@OverlayPanel
        val layout = remember(Lang.revision.intValue, upper, symbols) { KeyLayout.full(keyTag, upper, symbols) }
        val target = rememberFocusTarget(ROUTE, layout.focusKeys)
        Column(
            Modifier.width(620.dp).clip(RoundedCornerShape(26.dp)).background(Palette.Card).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(r.title(), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 2)
            if (r.note != null) Text(r.note.invoke(), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.NightDeep).padding(12.dp)) {
                val visible = if (r.secret && !reveal && text.isNotEmpty()) "•".repeat(text.length - 1) + text.last() else text
                // Long text shows its end, where you're typing.
                TailText(visible, Palette.Text)
            }
            KeyPad(
                layout, ROUTE, target, Modifier.padding(horizontal = 8.dp, vertical = 10.dp), keyHeight = 36.dp,
                // Shift does nothing for symbols, so it looks switched off there.
                mark = { it == Keys.SHIFT && upper && !symbols || it == Keys.SYMBOLS && symbols }, off = { it == Keys.SHIFT && symbols },
            ) { k ->
                if (k != Keys.PASTE && k != Keys.SHIFT && k != Keys.SYMBOLS) Sounds.key()
                when (k) {
                    Keys.PASTE -> paste()
                    Keys.SHIFT -> shift()
                    Keys.SYMBOLS -> signs()
                    Keys.SPACE -> text += " "
                    Keys.DELETE -> text = text.dropLast(1)
                    Keys.DONE -> done()
                    else -> text += k
                }
            }
            KeyHints.Show(Modifier.padding(horizontal = 8.dp), req != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ButtonHint("L1", "", Palette.Lavender)
                    GlyphIcon(Glyph.Shift, Palette.Text, Modifier.size(18.dp))
                }
                ButtonHint("L2", Keys.face(Keys.SYMBOLS, symbols), Palette.Lavender)
                ButtonHint("R2", Tx.s(R.string.menus_keyboard_space), Palette.Mint)
                ButtonHint("X", Tx.s(R.string.menus_keyboard_delete), Palette.Peach)
                ButtonHint("R1", Tx.s(R.string.menus_keyboard_paste), Palette.Butter)
                ButtonHint("Start", Tx.s(R.string.menus_keyboard_done), Palette.Sky)
                if (r.secret) ButtonHint("Y", Tx.s(if (reveal) R.string.menus_keyboard_hide else R.string.menus_keyboard_show), Palette.Butter)
                ButtonHint("B", Tx.s(R.string.menus_keyboard_cancel), Palette.Lavender)
            }
        }
    }
}
