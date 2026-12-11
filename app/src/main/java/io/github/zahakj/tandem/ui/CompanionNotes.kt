package io.github.zahakj.tandem.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameShot
import io.github.zahakj.tandem.NoteStore
import io.github.zahakj.tandem.OpenNote
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.NoteDoc
import io.github.zahakj.tandem.data.NoteDoc.Block
import io.github.zahakj.tandem.data.NoteEntry
import io.github.zahakj.tandem.data.NoteFiles
import io.github.zahakj.tandem.data.Notebook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Notes on the bottom screen while a game plays (the companion, GameCompanion.kt): the game's notebook, by touch, so
 * the controller stays with the game. Write (Android's keyboard takes the controller only while it is up), tick,
 * fill in a glossary, draw, and take a screenshot of the game straight into a note. The same files as the Notes app.
 */

object CompanionNotes {
    var open by mutableStateOf(false)
    /** The game the panel was opened for; another game starts it afresh. */
    private var forKey: String? = null
    var note by mutableStateOf<OpenNote?>(null)

    /** Text being typed, what it is for, and what happens with it. */
    class Typing(val title: String, val initial: String, val multiLine: Boolean, val onDone: (String) -> Unit)

    var typing by mutableStateOf<Typing?>(null)

    fun show(key: String) {
        if (forKey != key) {
            note = null; typing = null; forKey = key
            if (SketchPad.session?.owner == OWNER) SketchPad.close()
        }
        open = true
    }

    fun hide() { open = false; typing = null }

    /** B (or Back): one level up. Typing → the note, a sketch → done, a note → the list, the list → the companion. */
    fun back() {
        when {
            typing != null -> typing = null
            SketchPad.session?.owner == OWNER -> SketchPad.done()
            note != null -> note = null
            else -> hide()
        }
    }

    /** The companion now shows [key]'s game: the panel stays open only for the game it was opened for. */
    fun follow(key: String) { if (forKey != key) hide() }

    fun type(title: String, initial: String = "", multiLine: Boolean = false, onDone: (String) -> Unit) {
        typing = Typing(title, initial, multiLine, onDone)
    }
}

@Composable
fun CompanionNotesPanel(info: CompanionInfo, activity: CompanionActivity) {
    val ctx = LocalContext.current
    val say: (String) -> Unit = { Toast.makeText(ctx.applicationContext, it, Toast.LENGTH_SHORT).show() }
    val book by produceState<Notebook?>(null, info.key) { value = withContext(Dispatchers.IO) { NoteStore.bookFor(info.key, info.title, info.system) } }
    val typing = CompanionNotes.typing
    val sketch = SketchPad.session?.takeIf { it.owner == OWNER }
    val note = CompanionNotes.note
    // The keyboard needs the window's focus: taken while typing, given back to the game after.
    DisposableEffect(typing != null) {
        val on = typing != null
        if (on) activity.typing(true)
        onDispose { if (on) activity.typing(false) }
    }
    // While typing this window has the controller, and B arrives as Back: one step back here, never closing the
    // companion.
    androidx.activity.compose.BackHandler { CompanionNotes.back() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            typing != null -> TypingPage(typing)
            sketch != null -> SketchPage(sketch)
            note != null -> NotePage(note, activity, say)
            else -> ListPage(info, book, activity, say)
        }
    }
}

private const val OWNER = "companion"

@Composable
private fun Header(title: String, back: String, onBack: () -> Unit, onTitle: (() -> Unit)? = null, right: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val chevron = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "›" else "‹"
        PanelChip("$chevron ${back.removePrefix("‹").trim()}", Palette.Lavender, onTap = onBack)
        Text(
            title, Modifier.weight(1f).then(if (onTitle != null) Modifier.clickable(onClick = onTitle) else Modifier),
            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        right()
    }
}

@Composable
private fun PanelChip(text: String, color: Color, strong: Boolean = false, focus: androidx.compose.ui.focus.FocusRequester? = null, onTap: () -> Unit) {
    Box(
        Modifier.height(40.dp).then(if (focus != null) Modifier.focusRequester(focus) else Modifier).padFocus(RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(color.copy(alpha = if (strong) 0.32f else 0.18f)).clickable(onClick = onTap)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (strong) Palette.Text else color, maxLines = 1) }
}

/** The buttons along the bottom: what can be added. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRow(vararg buttons: Pair<String, () -> Unit>, first: androidx.compose.ui.focus.FocusRequester? = null) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val colors = listOf(Palette.Mint, Palette.Sky, Palette.Butter, Palette.Lavender, Palette.Peach)
        buttons.forEachIndexed { i, (label, act) -> PanelChip(label, colors[i % colors.size], focus = first.takeIf { i == 0 }, onTap = act) }
    }
}

// --- The game's notes -----------------------------------------------------------------------------------------------

@Composable
private fun ColumnScope.ListPage(info: CompanionInfo, book: Notebook?, activity: CompanionActivity, say: (String) -> Unit) {
    val notes by produceState<List<NoteEntry>?>(null, book, NoteStore.version) {
        value = book?.let { b -> withContext(Dispatchers.IO) { NoteFiles.notes(b) } }
    }
    Header(Tx.s(R.string.apps_cnotes_title, info.title), Tx.s(R.string.screens_back_companion), { CompanionNotes.hide() })
    val list = notes
    // With the controller, the highlight starts somewhere: the first note, or "+ Note" when there are none yet.
    val firstNote = remember { androidx.compose.ui.focus.FocusRequester() }
    val addNote = remember { androidx.compose.ui.focus.FocusRequester() }
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(list == null, list?.isEmpty()) {
        if (list == null || !activity.panel.keys) return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        // Out of touch mode first: in it, nothing but a text field can hold the focus.
        if (view.isInTouchMode) runCatching { view.requestFocusFromTouch() }
        kotlinx.coroutines.delay(30)
        runCatching { (if (list.isEmpty()) addNote else firstNote).requestFocus() }
    }
    Box(Modifier.fillMaxWidth().weight(1f)) {
        if (list != null && list.isEmpty()) {
            Text(
                Tx.s(R.string.apps_cnotes_empty, book?.name.orEmpty()),
                Modifier.align(Alignment.Center).padding(16.dp), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted, maxLines = 4,
            )
        } else if (list != null) {
            val state = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize().fadingEdges(state), state = state, contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.file.path }) { e ->
                    Column(
                        Modifier.fillMaxWidth().then(if (e === list.first()) Modifier.focusRequester(firstNote) else Modifier).padFocus(RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Palette.Card).clickable { CompanionNotes.note = OpenNote(e.file) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(noteLine(e), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    val b = book ?: return
    fun make(kind: NotesUi.Kind) = newNote(b, kind, say)
    AddRow(
        plusLabel(NotesUi.Kind.Note.label) to { make(NotesUi.Kind.Note) }, plusLabel(NotesUi.Kind.Checklist.label) to { make(NotesUi.Kind.Checklist) },
        plusLabel(NotesUi.Kind.Glossary.label) to { make(NotesUi.Kind.Glossary) },
        plusLabel(NotesUi.Kind.Sketch.label) to { make(NotesUi.Kind.Sketch) }, plusLabel(Tx.s(R.string.apps_cnotes_screenshot)) to { shotNote(b, activity, say) },
        first = addNote,
    )
}

private fun newNote(book: Notebook, kind: NotesUi.Kind, say: (String) -> Unit) {
    // A note or a checklist is written first and made only on Done: Cancel leaves nothing behind.
    when (kind) {
        NotesUi.Kind.Note -> {
            CompanionNotes.type(Tx.s(R.string.apps_note_write), multiLine = true) { t ->
                if (t.isNotBlank()) makeWith(book, kind, listOf(Block.Text(t.trimEnd())), say)
            }
            return
        }
        NotesUi.Kind.Checklist -> {
            CompanionNotes.type(Tx.s(R.string.apps_note_new_item)) { t ->
                if (t.isNotBlank()) makeWith(book, kind, listOf(Block.Task(t.trim(), false)), say) { typeTasks(it) }
            }
            return
        }
        else -> Unit
    }
    val text = NotesUi.newText(kind)
    NoteStore.later({ NoteStore.create(book, NotesUi.newName(kind.label), text) }) { file ->
        file ?: run { say(Tx.s(R.string.apps_notes_make_failed)); return@later }
        val note = OpenNote(file, NoteDoc.parse(text))
        CompanionNotes.note = note
        when (kind) {
            NotesUi.Kind.Note -> CompanionNotes.type(Tx.s(R.string.apps_note_write), multiLine = true) { t -> if (t.isNotBlank()) note.edit { it + Block.Text(t.trimEnd()) } }
            NotesUi.Kind.Checklist -> typeTasks(note)
            NotesUi.Kind.Glossary -> Unit
            NotesUi.Kind.Sketch -> SketchPad.open(file, null, square = false, title = Tx.s(R.string.apps_note_sketch), owner = OWNER, say = say, onDiscard = { dropIfEmpty(note) }) { png ->
                note.edit { it + Block.Picture(relPath(file, png), "") }
            }
        }
    }
}

/** Makes a note of [kind] holding [blocks] (typed before it existed), opens it, then [then]. */
private fun makeWith(book: Notebook, kind: NotesUi.Kind, blocks: List<Block>, say: (String) -> Unit, then: (OpenNote) -> Unit = {}) {
    val text = NoteDoc.write(blocks)
    NoteStore.later({ NoteStore.create(book, NotesUi.newName(kind.label), text) }) { file ->
        file ?: run { say(Tx.s(R.string.apps_notes_make_failed)); return@later }
        val note = OpenNote(file, blocks)
        CompanionNotes.note = note
        then(note)
    }
}

/** A new note holding a screenshot of the game, taken now. */
private fun shotNote(book: Notebook, activity: CompanionActivity, say: (String) -> Unit) {
    val onTop = activity.gameOnTop
    NoteStore.later({
        val file = NoteStore.create(book, NotesUi.newName(Tx.s(R.string.apps_cnotes_screenshot)))
        val r = NoteStore.screenshot(file, onTop)
        if (r is GameShot.Result.Failed) NoteFiles.delete(file)
        file to r
    }) { r ->
        val (file, shot) = r ?: return@later
        if (shot !is GameShot.Result.Saved) { NoteStore.changed(); say((shot as? GameShot.Result.Failed)?.why ?: Tx.s(R.string.apps_cnotes_shot_failed)); return@later }
        val blocks = listOf(Block.Picture(relPath(file, shot.file), ""))
        NoteStore.save(file, blocks)
        CompanionNotes.note = OpenNote(file, blocks)
    }
}

private fun dropIfEmpty(note: OpenNote) {
    val f = note.file
    NoteStore.later({ f.length() == 0L && NoteFiles.delete(f) }) { gone ->
        if (gone == true) { CompanionNotes.note = null; NoteStore.changed() }
    }
}

private fun typeTasks(note: OpenNote) {
    CompanionNotes.type(Tx.s(R.string.apps_note_new_item)) { t ->
        if (t.isNotBlank()) {
            note.edit { it + Block.Task(t.trim(), false) }
            typeTasks(note)
        }
    }
}

// --- A note -------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.NotePage(note: OpenNote, activity: CompanionActivity, say: (String) -> Unit) {
    val blocks = note.blocks
    var picked by remember(note) { mutableIntStateOf(-1) }
    Header(note.title, Tx.s(R.string.apps_cnotes_back_notes), { CompanionNotes.note = null }, onTitle = {
        CompanionNotes.type(Tx.s(R.string.apps_notes_rename_note), note.title) { name -> note.rename(name) { } }
    })
    val state = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f).fadingEdges(state), state = state,
        contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (blocks != null && blocks.isEmpty()) item("empty") {
            Text(Tx.s(R.string.apps_cnotes_note_empty), Modifier.padding(8.dp), style = MaterialTheme.typography.bodyLarge, color = Palette.Muted)
        }
        itemsIndexed(blocks.orEmpty(), key = { i, _ -> i }) { i, b ->
            Column(
                Modifier.fillMaxWidth().padFocus(RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(if (picked == i) Palette.CardHigh else Palette.Card)
                    .then(if (b is Block.Table) Modifier else Modifier.combinedClickable(onLongClick = { picked = if (picked == i) -1 else i }) { tapBlock(note, i, say) })
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (b) {
                    is Block.Text -> MdText(b.text, maxLines = 30)
                    is Block.Task -> TaskLine(b.text, b.done)
                    is Block.Picture -> {
                        val file = remember(b.path, NoteStore.version) { NoteStore.picture(note.file, b.path) }
                        NotePicture(file, 1000, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)))
                        if (b.caption.isNotEmpty()) Text(b.caption, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 2)
                    }
                    is Block.Table -> Glossary(note, i, b, say, onHold = { picked = if (picked == i) -1 else i })
                }
                if (picked == i) BlockActions(note, i, b) { picked = -1 }
            }
        }
    }
    AddRow(
        plusLabel(Tx.s(R.string.apps_cnotes_text)) to { CompanionNotes.type(Tx.s(R.string.apps_note_new_text), multiLine = true) { t -> if (t.isNotBlank()) note.edit { it + Block.Text(t.trimEnd()) } } },
        plusLabel(Tx.s(R.string.apps_cnotes_item)) to { typeTasks(note) },
        plusLabel(Tx.s(R.string.apps_cnotes_entry)) to { note.edit { NoteDoc.addRow(it, it.size - 1, NotesUi.glossaryHeader()).first } },
        plusLabel(NotesUi.Kind.Sketch.label) to {
            SketchPad.open(note.file, null, square = false, title = Tx.s(R.string.apps_note_sketch), owner = OWNER, say = say) { png -> note.edit { it + Block.Picture(relPath(note.file, png), "") } }
        },
        plusLabel(Tx.s(R.string.apps_cnotes_screenshot)) to {
            val onTop = activity.gameOnTop
            val f = note.file
            NoteStore.later({ NoteStore.screenshot(f, onTop) }) { r ->
                when (r) {
                    is GameShot.Result.Saved -> note.edit { it + Block.Picture(relPath(f, r.file), "") }
                    is GameShot.Result.Failed -> say(r.why)
                    null -> say(Tx.s(R.string.apps_cnotes_shot_failed))
                }
            }
        },
    )
}

/** A tap on a block: type its text, tick it, or draw on the picture. */
private fun tapBlock(note: OpenNote, i: Int, say: (String) -> Unit) {
    when (val b = note.blocks?.getOrNull(i)) {
        is Block.Text -> CompanionNotes.type(Tx.s(R.string.apps_note_edit_text), b.text, multiLine = true) { t ->
            note.edit { l -> l.toMutableList().apply { if (t.isBlank()) removeAt(i) else set(i, Block.Text(t.trimEnd())) } }
        }
        is Block.Task -> note.edit { l -> l.toMutableList().apply { set(i, b.copy(done = !b.done)) } }
        is Block.Picture -> {
            val file = NoteStore.picture(note.file, b.path) ?: run { say(Tx.s(R.string.apps_note_picture_gone)); return }
            SketchPad.open(note.file, file, square = false, title = Tx.s(R.string.apps_cnotes_draw_on), owner = OWNER, say = say) { png ->
                if (png != file) note.edit { l -> l.toMutableList().apply { set(i, b.copy(path = relPath(note.file, png))) } }
            }
        }
        else -> Unit
    }
}

/** What a held block offers: move it, change it, delete it. */
@Composable
private fun BlockActions(note: OpenNote, i: Int, b: Block, done: () -> Unit) {
    AddRow(
        *listOfNotNull(
            (Tx.s(R.string.apps_cnotes_edit) to {
                CompanionNotes.type(Tx.s(R.string.apps_note_edit_item), b.text()) { t ->
                    note.edit { l -> l.toMutableList().apply { if (t.isBlank()) removeAt(i) else set(i, (b as Block.Task).copy(text = t.trim())) } }
                }
                done()
            }).takeIf { b is Block.Task },
            (Tx.s(R.string.apps_note_caption) to {
                CompanionNotes.type(Tx.s(R.string.apps_note_caption), (b as Block.Picture).caption) { t -> note.edit { l -> l.toMutableList().apply { set(i, b.copy(caption = t.trim())) } } }
                done()
            }).takeIf { b is Block.Picture },
            Tx.s(R.string.apps_cnotes_up) to { note.edit { NoteDoc.move(it, i, -1) }; done() },
            Tx.s(R.string.apps_cnotes_down) to { note.edit { NoteDoc.move(it, i, 1) }; done() },
            Tx.s(R.string.apps_cnotes_delete) to { note.edit { it.toMutableList().apply { removeAt(i) } }; done() },
        ).toTypedArray(),
    )
}

/** A button that adds something: "+ Note". */
private fun plusLabel(what: String) = Tx.s(R.string.apps_cnotes_add, what)

private fun Block.text(): String = (this as? Block.Task)?.text ?: (this as? Block.Text)?.text.orEmpty()

/** A glossary: tap the symbol to draw it and a meaning to type it; hold a cell for the other. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Glossary(note: OpenNote, i: Int, t: Block.Table, say: (String) -> Unit, onHold: () -> Unit) {
    val cols = maxOf(1, t.header.size)
    fun weight(k: Int) = if (k == 0) 0.5f else 1f
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = onHold) {}) {
        for (k in 0 until cols) GlossaryCell(note.file, t.header.getOrElse(k) { "" }, Modifier.weight(weight(k)), header = true)
    }
    t.rows.forEachIndexed { r, cells ->
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            for (k in 0 until cols) {
                val cell = cells.getOrElse(k) { "" }
                val draw = { drawCell(note, i, r, k, say) }
                val type = { typeCell(note, i, r, k, t.header.getOrElse(k) { "" }) }
                Box(
                    Modifier.weight(weight(k)).heightIn(min = 52.dp).padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                        .background(Palette.NightDeep.copy(alpha = 0.5f))
                        .combinedClickable(onLongClick = if (k == 0) type else draw, onClick = if (k == 0) draw else type).padding(6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (cell.isEmpty()) Text(if (k == 0) Tx.s(R.string.apps_cnotes_draw) else Tx.s(R.string.apps_cnotes_type), style = MaterialTheme.typography.labelLarge, color = Palette.Muted.copy(alpha = 0.6f))
                    else GlossaryCell(note.file, cell, pictureSize = 56.dp)
                }
            }
        }
    }
}

private fun setCell(note: OpenNote, i: Int, r: Int, k: Int, value: String) = note.edit { blocks ->
    val t = blocks.getOrNull(i) as? Block.Table ?: return@edit blocks
    blocks.toMutableList().apply {
        set(i, t.copy(rows = t.rows.mapIndexed { j, cells -> if (j != r) cells else List(maxOf(cells.size, k + 1)) { c -> if (c == k) value else cells.getOrElse(c) { "" } } }))
    }
}

private fun typeCell(note: OpenNote, i: Int, r: Int, k: Int, heading: String) {
    val cell = ((note.blocks?.getOrNull(i) as? Block.Table)?.rows?.getOrNull(r)?.getOrNull(k)).orEmpty()
    CompanionNotes.type(heading.ifEmpty { Tx.s(R.string.apps_note_column_n, k + 1) }, if (NoteDoc.cellPicture(cell) != null) "" else cell) { v -> setCell(note, i, r, k, v.trim()) }
}

private fun drawCell(note: OpenNote, i: Int, r: Int, k: Int, say: (String) -> Unit) {
    val cell = ((note.blocks?.getOrNull(i) as? Block.Table)?.rows?.getOrNull(r)?.getOrNull(k)).orEmpty()
    val existing: File? = NoteDoc.cellPicture(cell)?.let { NoteStore.picture(note.file, it) }
    SketchPad.open(note.file, existing, square = true, title = Tx.s(R.string.apps_cnotes_draw_symbol), owner = OWNER, say = say) { png ->
        setCell(note, i, r, k, NoteDoc.pictureCell(relPath(note.file, png)))
    }
}

// --- Typing and drawing -------------------------------------------------------------------------------------------------

@Composable
private fun ColumnScope.TypingPage(t: CompanionNotes.Typing) {
    val text = remember(t) { mutableStateOf(TextFieldValue(t.initial, TextRange(t.initial.length))) }
    val done = { CompanionNotes.typing = null; t.onDone(text.value.text) }
    Header(t.title, Tx.s(R.string.apps_note_cancel), { CompanionNotes.typing = null }) { PanelChip(Tx.s(R.string.apps_note_done), Palette.Mint, strong = true, onTap = done) }
    Column(Modifier.fillMaxWidth().weight(1f).imePadding()) {
        InlineTextField(text, t.multiLine, Modifier.fillMaxWidth().then(if (t.multiLine) Modifier.weight(1f) else Modifier), onDone = done)
    }
}

@Composable
private fun ColumnScope.SketchPage(s: SketchSession) {
    Header(s.title, Tx.s(R.string.apps_cnotes_discard), { SketchPad.discard() }) { PanelChip(Tx.s(R.string.apps_note_done), Palette.Mint, strong = true) { SketchPad.done() } }
    SketchTools(s.state, Modifier.fillMaxWidth())
    SketchCanvas(s.state, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)))
}

/**
 * A page's own D-pad focus, shown: the companion's highlight (a soft fill and the accent's thin ring) on whatever has the
 * focus inside. Put it before the clickable it rings.
 */
internal fun Modifier.padFocus(shape: androidx.compose.ui.graphics.Shape): Modifier = composed {
    var on by remember { mutableStateOf(false) }
    onFocusChanged { on = it.hasFocus }.companionLit(on, shape)
}

/**
 * The text being typed, in Android's own field so the keyboard stays a keyboard under it (no full-screen editor on the
 * bottom screen's landscape: no extract UI, no full screen), with Done on the keyboard for a single line.
 */
@Composable
private fun InlineTextField(state: androidx.compose.runtime.MutableState<TextFieldValue>, multiLine: Boolean, modifier: Modifier, onDone: () -> Unit) {
    val textColor = Palette.Text.toArgb()
    val cursor = Palette.Mint.toArgb()
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Palette.NightDeep).padding(12.dp)) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                android.widget.EditText(c).apply {
                    background = null
                    setPadding(0, 0, 0, 0)
                    setTextColor(textColor)
                    setHintTextColor(textColor)
                    textSize = 16f
                    gravity = android.view.Gravity.TOP or android.view.Gravity.START
                    imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN or
                        (if (multiLine) android.view.inputmethod.EditorInfo.IME_ACTION_NONE else android.view.inputmethod.EditorInfo.IME_ACTION_DONE)
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                        (if (multiLine) android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
                    if (!multiLine) isSingleLine = true
                    if (android.os.Build.VERSION.SDK_INT >= 29) textCursorDrawable?.setTint(cursor)
                    setText(state.value.text)
                    setSelection(state.value.text.length)
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) = Unit
                        override fun afterTextChanged(s: android.text.Editable?) { state.value = TextFieldValue(s?.toString().orEmpty()) }
                    })
                    setOnEditorActionListener { _, action, _ -> if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { onDone(); true } else false }
                    // The keyboard as soon as the field is up (the window takes the focus for it).
                    post {
                        requestFocus()
                        c.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.showSoftInput(this, 0)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
