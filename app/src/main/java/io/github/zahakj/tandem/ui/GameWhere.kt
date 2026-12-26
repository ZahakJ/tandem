package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.AppLibraries
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.LibraryRoots
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/**
 * A game's file and the folder it is in, to tell apart two that have the same title (a rom hack beside its original).
 * [discs] counts the files of a multi-disc game; [folder] is null for one right in the folder shared by the PC.
 * Pure, tested in GameWhereTest.
 */
internal data class GameWhere(val file: String, val folder: String?, val discs: Int = 1, val onPc: Boolean = false) {
    companion object {
        /** A game on this device, at [path]; [whole]: the game is that folder, shown with the "/" a folder's name ends in. */
        fun here(path: String, internal: String, whole: Boolean = false, discs: Int = 1) = GameWhere(
            path.substringAfterLast('/') + if (whole) "/" else "",
            path.substringBeforeLast('/', "").ifEmpty { null }?.let { LibraryRoots.shortPath(it, internal) }, discs.coerceAtLeast(1),
        )

        /** A game in the PC's shared folder, at [path] in it. */
        fun pc(path: String, whole: Boolean = false): GameWhere {
            val p = path.trim('/')
            return GameWhere(p.substringAfterLast('/') + if (whole) "/" else "", p.substringBeforeLast('/', "").ifEmpty { null }, onPc = true)
        }

        /** Null for an app or an app's own game: there is no file of the player's to name. */
        fun of(g: Game, internal: String): GameWhere? {
            val r = g.remote
            return when {
                g.platform.isApps && g.file.path.startsWith("/android/") || AppLibraries.owns(g) -> null
                r != null && r.archived == null -> pc(r.path, r.folder)
                else -> here(g.file.path, internal, g.unpacked, g.discs.size)
            }
        }
    }
}

/** Text too long for its line, with "…" in its middle: a file name keeps its beginning and its ending. */
internal object MiddleCut {
    /** [text] whole when it [fits], else the longest cut of it that does. */
    fun of(text: String, fits: (String) -> Boolean): String {
        if (fits(text)) return text
        var low = 0
        var high = text.length - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (fits(cut(text, mid))) low = mid else high = mid - 1
        }
        return cut(text, low)
    }

    /** [keep] characters of [text], half from each end, never half of a pair. */
    private fun cut(text: String, keep: Int): String {
        var a = (keep + 1) / 2
        var b = text.length - keep / 2
        if (a in 1 until text.length && text[a - 1].isHighSurrogate()) a--
        if (b in 1 until text.length && text[b].isLowSurrogate()) b++
        return text.substring(0, a).trimEnd() + "…" + text.substring(b).trimStart()
    }
}

/** The two quiet lines over a game's details: its file, and the folder it is in. Nothing to press. */
@Composable
internal fun GameWhereLines(g: Game, modifier: Modifier = Modifier) {
    @Suppress("DEPRECATION")
    val internal = remember { android.os.Environment.getExternalStorageDirectory().path }
    val w = remember(g.key, g.remote, g.discs) { GameWhere.of(g, internal) } ?: return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        WhereLine(Tx.s(R.string.screens_fact_file), w.file, if (w.discs > 1) Tx.p(R.plurals.screens_discs, w.discs) else null)
        val pc = if (w.onPc) Tx.s(R.string.shop_state_pc) else null
        if (w.folder != null) WhereLine(Tx.s(R.string.screens_fact_folder), w.folder, pc)
        else if (pc != null) WhereLine(Tx.s(R.string.screens_fact_folder), pc, null, path = false)
    }
}

@Composable
private fun WhereLine(label: String, value: String, note: String?, path: Boolean = true) {
    val style = MaterialTheme.typography.labelMedium
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = listOfNotNull(label, value, note).joinToString(", ") },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = style, color = Palette.Muted, maxLines = 1)
        MiddleText(value, style, path, Modifier.weight(1f, fill = false))
        if (note != null) Text(note, style = style, color = Palette.Muted, maxLines = 1)
    }
}

/** One line of text, cut in the middle when it is too long. A [path] reads left to right in every language. */
@Composable
private fun MiddleText(text: String, style: TextStyle, path: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val shown = remember(text, style, room, density) {
            fun say(s: String) = if (path) ltr(s) else s
            say(MiddleCut.of(text) { measurer.measure(say(it), style, maxLines = 1, softWrap = false).size.width <= room })
        }
        Text(shown, style = style, color = Palette.Text.copy(alpha = 0.86f), maxLines = 1, softWrap = false)
    }
}
