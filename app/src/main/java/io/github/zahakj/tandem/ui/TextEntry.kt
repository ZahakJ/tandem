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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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

/** A request for the user to type something with the controller. */
data class TextRequest(
    val title: String,
    val initial: String,
    val secret: Boolean,
    val onDone: (String) -> Unit,
    /** Gets the text after every key, for a search that narrows as you type (and the first text again on Cancel). */
    val onChange: ((String) -> Unit)? = null,
)

object TextEntry {
    var request by mutableStateOf<TextRequest?>(null)

    /** Opens the on-screen keyboard; [onDone] gets the text when the user presses Done, [onChange] after every key. */
    fun ask(title: String, initial: String = "", secret: Boolean = false, onChange: ((String) -> Unit)? = null, onDone: (String) -> Unit) {
        // Every keyboard opens on its first letter.
        FocusMemory.forget(ROUTE)
        request = TextRequest(title, initial, secret, onDone, onChange)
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
        Text(label, style = style, color = if (off) Palette.Muted.copy(alpha = 0.5f) else Palette.Text, maxLines = 1)
    }
}

private const val ROUTE = "textentry"
private val LOWER = "abcdefghijklmnopqrstuvwxyz1234567890".map { it.toString() }
// Wi-Fi passwords use the rest of the keyboard's symbols too.
private val SYMBOLS = "-_.@:/!?&'()+=#%*,;~\$^\"<>[]{}|\\`".map { it.toString() }
// The keys' names are their focus keys too; Space and Done show in the language (keyLabel).
private val CONTROLS = listOf("⇧", "#+=", "Space", "⌫", "Paste", "Done")

private fun keyLabel(k: String): String = when (k) {
    "Space" -> Tx.s(R.string.menus_keyboard_space)
    "Done" -> Tx.s(R.string.menus_keyboard_done)
    "Paste" -> Tx.s(R.string.menus_keyboard_paste)
    else -> k
}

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
 * The on-screen keyboard used anywhere text is needed (API keys, names). Shift toggles capitals, "#+=" shows
 * symbols; focus stays on the key you pressed. X deletes, R1 (or the Paste key) adds what was copied as one line,
 * Start is Done, B cancels. Rendered once in the app root, above everything else.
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
    InterceptButtons(req != null) { b ->
        when (b) {
            Button.X -> text = text.dropLast(1)
            Button.R1 -> paste()
            Button.Start -> done()
            Button.Y -> if (req?.secret == true) { reveal = !reveal; Sounds.toggle(reveal) }
            else -> Unit
        }
        true
    }
    val shown = rememberLatest(req)
    OverlayPanel(req != null, onClose = cancel) {
        val r = shown ?: return@OverlayPanel
        val letters = if (symbols) SYMBOLS else LOWER.map { if (upper) it.uppercase() else it }
        val keys = letters + CONTROLS
        // Keys are named by what they type, so after Shift the letters are new keys; focus stays on Shift.
        val target = rememberFocusTarget(ROUTE, keys.map { "key:$it" })
        Column(
            Modifier.width(620.dp).clip(RoundedCornerShape(26.dp)).background(Palette.Card).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(r.title, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 2)
            Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.NightDeep).padding(12.dp)) {
                val visible = if (r.secret && !reveal && text.isNotEmpty()) "•".repeat(text.length - 1) + text.last() else text
                // Long text shows its end, where you're typing.
                TailText(visible, Palette.Text)
            }
            // A–Z in their usual order in every language (LeftToRight).
            LeftToRight { LazyVerticalGrid(GridCells.Fixed(10), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(keys, key = { it }, span = { k -> GridItemSpan(if (k.length > 1 && k != "⇧" && k != "⌫") 2 else 1) }) { k ->
                    // Shift does nothing for symbols, so it looks switched off there.
                    val off = k == "⇧" && symbols
                    val on = (k == "⇧" && upper && !symbols) || (k == "#+=" && symbols)
                    FocusCard(
                        Modifier.height(34.dp).takesFocus(ROUTE, "key:$k", target == "key:$k"),
                        glow = if (k == "Done") Palette.Mint else Palette.Lavender, shape = RoundedCornerShape(10.dp), lifts = false,
                        onClick = {
                            if (k != "Paste") Sounds.key()
                            when (k) {
                                "Paste" -> paste()
                                "⇧" -> if (!symbols) upper = !upper
                                "#+=" -> symbols = !symbols
                                "Space" -> text += " "
                                "⌫" -> text = text.dropLast(1)
                                "Done" -> done()
                                else -> text += k
                            }
                        },
                    ) { KeyFace(keyLabel(k), on, off) }
                }
            } }
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ButtonHint("A", Tx.s(R.string.menus_keyboard_type), Palette.Mint)
                ButtonHint("X", Tx.s(R.string.menus_keyboard_delete), Palette.Peach)
                ButtonHint("R1", Tx.s(R.string.menus_keyboard_paste), Palette.Butter)
                ButtonHint("Start", Tx.s(R.string.menus_keyboard_done), Palette.Sky)
                if (r.secret) ButtonHint("Y", Tx.s(if (reveal) R.string.menus_keyboard_hide else R.string.menus_keyboard_show), Palette.Butter)
                ButtonHint("B", Tx.s(R.string.menus_keyboard_cancel), Palette.Lavender)
            }
        }
    }
}
