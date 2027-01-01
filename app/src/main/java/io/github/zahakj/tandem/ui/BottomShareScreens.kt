package io.github.zahakj.tandem.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomShare
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltInLooks
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.OwnKinds
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.data.GalleryUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Passing on what the bottom screen shows during a game, and looking at what somebody passed on: the Share panel over
 * In game (Y on a setup, a look or a piece), and the card Get a look shows for such a file. The work is in
 * BottomSharing.kt.
 */

/** A piece alone, in the look it is worn with: large, in the middle. */
@Composable
private fun PieceAlone(own: OwnPiece, on: Setup, stranger: Boolean, modifier: Modifier) {
    val whole = remember(on) { Whole.of(on) }
    val env = drawnEnv(whole, whole.face(0), stranger = stranger, lively = !stranger)
    val group = OwnMake.kind(own) == OwnKinds.GROUP
    if (group) GroupThumb(OwnMake.group(own), env, modifier)
    else (OwnMake.kind(own)?.let { OwnMake.squares(it) } ?: (2 to 1)).let { (w, h) -> PieceThumb(Piece("shared", OwnMake.kindId(own.id), 0, 0, w, h), env, modifier, own) }
}

/**
 * The picture that goes with a file: the thing itself drawn from its data, with a made-up game (StandIn.kt). Sixteen
 * by nine, as every card in the gallery. Never a picture of the player's screen.
 */
@Composable
internal fun ShareCard(setup: Setup, piece: OwnPiece?, modifier: Modifier = Modifier, move: String? = null, playing: Boolean = false, from: Int = 0) {
    val drawn = remember(setup) { BottomSharing.drawn(setup) }
    val look = remember(drawn, Themes.live, BottomStore.revision) { BottomLook.of(Whole.of(drawn)) }
    BoxWithConstraints(modifier.aspectRatio(16f / 9f).background(Brush.linearGradient(listOf(look.t.background, look.t.backgroundDeep))), contentAlignment = Alignment.Center) {
        if (piece != null) PieceAlone(piece, setup, true, Modifier.size(maxWidth * 0.72f, maxHeight * 0.62f))
        else if (move != null) {
            // A film of it: the start, the middle and the end, or the move itself where nothing is recorded.
            val high = maxHeight * if (playing) 0.8f else 0.4f
            Row(horizontalArrangement = Arrangement.spacedBy(maxWidth * 0.025f)) {
                for (t in if (playing) listOf(0.4f) else listOf(0.18f, 0.45f, 0.75f)) MovePreview(move, BottomSharing.PAGES, playing, Modifier.width(high * (1240f / 1080f)).height(high), still = t)
            }
        } else {
            // Two pages at a time, from page [from]; one alone at the end of an odd number.
            val all = Whole.of(drawn).faces.size
            val shown = (from until minOf(from + 2, all)).toList()
            val high = maxHeight * if (shown.size > 1) 0.72f else 0.88f
            Row(horizontalArrangement = Arrangement.spacedBy(maxWidth * 0.03f), verticalAlignment = Alignment.CenterVertically) {
                for (i in shown) androidx.compose.runtime.key(i) { SetupDrawing(drawn, Modifier.width(high * (1240f / 1080f)), at = i, stranger = true) }
            }
        }
    }
}

/** One line of what goes, stays, is inside or was left out. */
private class ShareLine(val glyph: Glyph, val color: Color, val text: String)

@Composable
private fun ShareLines(title: String?, facts: List<ShareLine>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (LocalLow.current) 2.dp else 4.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        for (f in facts) Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(f.glyph, f.color, size = 18.dp, round = true)
            Spacer(Modifier.width(7.dp))
            ShrinkText(f.text, MaterialTheme.typography.labelMedium, Modifier.weight(1f), maxLines = 2, minScale = 0.8f)
        }
    }
}

/** The player's own names and words that go, word for word: across the whole panel, and every one of them, however many. */
@Composable
private fun Typed(words: List<String>) {
    if (words.isNotEmpty()) Row {
        GlyphChip(Glyph.Pencil, Palette.Butter, size = 18.dp, round = true)
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(Tx.s(R.string.bottom_share_typed), style = MaterialTheme.typography.labelMedium)
            Text(words.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
        }
    }
}

/** What [c] holds, a line each. [theirs]: it is somebody else's, so its own pieces aren't the player's. */
private fun inside(c: BottomShare.Content, theirs: Boolean): List<ShareLine> = buildList {
    fun fact(text: String) = add(ShareLine(Glyph.Plus, Palette.Mint, text))
    c.setup?.pages?.let { pages ->
        val pieces = c.placed
        fact(listOf(Tx.p(R.plurals.bottom_share_page, pages.size, pages.size), Tx.p(R.plurals.bottom_share_piece, pieces, pieces)).joinParts())
    }
    c.setup?.look?.let { l ->
        val name = c.theme?.let { it.name ?: Tx.s(R.string.bottom_look_mine) } ?: if (BuiltInLooks.of(l.theme) != null) lookName(l.theme) else BuiltInThemes.list.firstOrNull { "tandem/" + it.id == l.theme }?.name ?: Tx.s(R.string.bottom_look_home)
        fact(Tx.s(R.string.bottom_share_look, name))
    }
    if (c.pieces.isNotEmpty()) fact(Tx.p(if (!theirs) R.plurals.bottom_share_own else if (c.setup == null) R.plurals.bottom_share_piece else R.plurals.bottom_get_own, c.pieces.size, c.pieces.size))
    val moving = c.pictures.count { it.value }
    val still = c.pictures.size - moving
    if (still > 0) fact(Tx.p(R.plurals.bottom_share_picture, still, still))
    if (moving > 0) fact(Tx.p(R.plurals.bottom_share_gif, moving, moving))
    if (c.moves.isNotEmpty()) fact(Tx.p(R.plurals.bottom_share_move, c.moves.size, c.moves.size))
}

internal fun kindName(holds: String): String = Tx.s(when (holds) {
    BottomShare.HOLDS_SETUP -> R.string.bottom_share_kind_setup; BottomShare.HOLDS_LOOK -> R.string.bottom_share_kind_look
    BottomShare.HOLDS_PIECE -> R.string.bottom_share_kind_piece; else -> R.string.bottom_share_kind_move
})

/** A thing to do: its mark, its name and a word under it. */
@Composable
private fun RowScope.Tile(key: String, route: String, target: String?, glyph: Glyph, color: Color, label: String, detail: String?, onClick: () -> Unit) {
    val low = LocalLow.current
    FocusCard(Modifier.weight(1f).height(if (low) 46.dp else 54.dp).takesFocus(route, key, target == key), glow = color, shape = ButtonShape, lifts = false, onFocus = { FocusMemory.remember(route, key) }, onClick = onClick) {
        Row(Modifier.fillMaxSize().background(color.copy(alpha = 0.08f)).padding(horizontal = if (low) 7.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(glyph, color, size = if (low) 22.dp else 28.dp, round = true)
            Spacer(Modifier.width(if (low) 6.dp else 8.dp))
            Column(Modifier.weight(1f)) {
                ShrinkText(label, if (low) MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp) else MaterialTheme.typography.titleSmall, Modifier.fillMaxWidth(), maxLines = if (detail == null || low) 2 else 1, minScale = 0.62f)
                if (detail != null && !low) ShrinkText(detail, MaterialTheme.typography.labelSmall, Modifier.fillMaxWidth(), maxLines = 1, minScale = 0.62f, color = Palette.Muted)
            }
        }
    }
}

/** How the ways to send are written: one size for all of them. */
private val LocalSendText = androidx.compose.runtime.compositionLocalOf<androidx.compose.ui.text.TextStyle?> { null }

/** One size for all of [labels], one word to a tile of a single row: what the longest of them has room for. */
@Composable
private fun SameSize(labels: List<String>, content: @Composable () -> Unit) = BoxWithConstraints {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    // As Tiles lays them out, less SendTile's own edges.
    val room = with(androidx.compose.ui.platform.LocalDensity.current) { ((maxWidth - GROWS * 2 - GROWS * 2 * (labels.size - 1)) / labels.size - 11.dp).toPx() }
    val scale = remember(labels, style, room) { (room / labels.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.coerceAtLeast(1)).coerceIn(0.6f, 1f) }
    androidx.compose.runtime.CompositionLocalProvider(LocalSendText provides style.copy(fontSize = style.fontSize * scale), content = content)
}

/** A way to send it: its mark over one short word, all of them alike in one row. */
@Composable
private fun RowScope.SendTile(key: String, route: String, target: String?, glyph: Glyph, color: Color, label: String, onClick: () -> Unit) {
    val low = LocalLow.current
    FocusCard(Modifier.weight(1f).height(if (low) 50.dp else 62.dp).takesFocus(route, key, target == key), glow = color, shape = ButtonShape, lifts = false, onFocus = { FocusMemory.remember(route, key) }, onClick = onClick) {
        Column(Modifier.fillMaxSize().background(color.copy(alpha = 0.08f)).padding(horizontal = 5.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphChip(glyph, color, size = if (low) 18.dp else 26.dp, round = true)
            Spacer(Modifier.height(if (low) 1.dp else 4.dp))
            ShrinkText(label, LocalSendText.current ?: MaterialTheme.typography.labelLarge, maxLines = 1, minScale = 0.6f, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** Something that can be changed before it goes: what it is and how it is now, plain, so it isn't taken for a way to send. */
@Composable
private fun RowScope.ChoiceTile(key: String, route: String, target: String?, label: String, value: String, onClick: () -> Unit) {
    FocusCard(Modifier.weight(1f).height(if (LocalLow.current) 38.dp else 44.dp).takesFocus(route, key, target == key), glow = Palette.Butter, shape = ButtonShape, lifts = false, onFocus = { FocusMemory.remember(route, key) }, onClick = onClick) {
        Column(Modifier.fillMaxSize().background(Palette.Text.copy(alpha = 0.07f)).padding(horizontal = 11.dp), verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A small handheld's screen (640 by 480): the panel's picture is small beside its words, and its tiles stand in one row with a name each. */
private val LocalLow = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Room for the words beside the picture, and for four tiles in a row. */
private val SIDE_BY_SIDE = 560.dp

/** What a highlighted tile grows by on each side at most, and a little more: it stays inside the panel's column, and clear of its neighbours. */
private val GROWS = MaxFocusGrowth / 2 + 1.dp

/** The tiles in rows of four, or of two where the screen is narrow; a few of them, or [oneRow], in one row. */
@Composable
private fun Tiles(tiles: List<@Composable RowScope.() -> Unit>, oneRow: Boolean = false) = BoxWithConstraints {
    val across = if (oneRow || LocalLow.current || tiles.size == 3 && maxWidth in SIDE_BY_SIDE..640.dp) tiles.size else if (maxWidth < SIDE_BY_SIDE) 2 else 4
    Column(verticalArrangement = Arrangement.spacedBy(GROWS + 6.dp)) {
    for (line in tiles.chunked(across)) Row(Modifier.fillMaxWidth().padding(horizontal = GROWS).focusRow(), horizontalArrangement = Arrangement.spacedBy(GROWS * 2)) {
        line.forEach { it() }
        repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
    }
    }
}

/** What A and B do, on the other screen, or at the panel's foot where there is one. */
@Composable
internal fun SheetHints(open: Boolean) = KeyHints.Show(Modifier.fillMaxWidth().padding(top = if (LocalLow.current) 6.dp else 10.dp, start = GROWS), open) {
    ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

/**
 * Both panels' own shape: as wide as there is use for, its words scrolling where the screen is low. [foot] stays in
 * view under them, whole. Up from its first row and down from its last move the words. [open]: its button hints show.
 */
@Composable
private fun Sheet(open: Boolean, foot: @Composable ((up: Modifier, down: Modifier) -> Unit), content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val shape = Modifier.widthIn(max = 780.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Palette.Card).swallowTaps()
    BoxWithConstraints {
        val low = maxHeight < LOW
        val edge = if (low) 12.dp else 16.dp
        androidx.compose.runtime.CompositionLocalProvider(LocalLow provides low) {
            val step = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.roundToPx() }
            fun words(key: Key, by: Int, can: () -> Boolean) = Modifier.onPreviewKeyEvent { e ->
                if (e.key != key || !can()) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollTo((scroll.value + by).coerceIn(0, scroll.maxValue)) }
                true
            }
            Column(shape.padding(edge)) {
                Column(Modifier.weight(1f, fill = false).fadingEdges(scroll).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                Spacer(Modifier.height(if (low) 8.dp else 12.dp))
                foot(words(Key.DirectionUp, -step) { scroll.canScrollBackward }, words(Key.DirectionDown, step) { scroll.canScrollForward })
                SheetHints(open)
            }
        }
    }
}

/** Below this a panel has no room for tiles of two lines under everything else. */
internal val LOW = 400.dp

@Composable
private fun Head(kind: String, name: String, by: String?) {
    Column {
        Text(kind, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        ShrinkText(name, MaterialTheme.typography.titleLarge, maxLines = 2, minScale = 0.7f)
        if (by != null) Text(by, style = MaterialTheme.typography.titleSmall, color = Palette.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The picture beside the words, or over them where the screen is narrow. */
@Composable
private fun PictureAnd(picture: @Composable (Modifier) -> Unit, words: @Composable ColumnScope.() -> Unit) = BoxWithConstraints {
    val room = maxWidth
    if (LocalLow.current) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { picture(Modifier.width(room * 0.38f)); Column(Modifier.weight(1f), content = words) }
    else if (maxWidth < SIDE_BY_SIDE) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { picture(Modifier.fillMaxWidth()); Column(content = words) }
    else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { picture(Modifier.width(if (room < 680.dp) 190.dp else 300.dp)); Column(Modifier.weight(1f), content = words) }
}

// ---- out ----

/** The Share panel: what goes into the file and what stays, and the ways to pass it on. */
@Composable
internal fun BottomSharePanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val opened = rememberLatest(BottomSharing.thing)
    OverlayPanel(BottomSharing.thing != null, onClose = { BottomSharing.close() }) {
        val whole = opened ?: return@OverlayPanel
        val route = BottomSharing.ROUTE
        var less by remember(whole) { mutableStateOf(false) }
        val thing = remember(whole, less) { if (less) whole.look else whole }
        var name by remember(thing) { mutableStateOf(thing.name) }
        var draft by remember { mutableStateOf(LookShare.draft(ctx)) }
        var busy by remember { mutableStateOf(false) }
        var saved by remember(thing, name, draft.author) { mutableStateOf<java.io.File?>(null) }
        // Read off the main thread: it asks the disk for each picture. Until then nothing shows, so nothing goes out unsaid.
        val packed by produceState<Triple<BottomSharing.Thing, BottomShare.Content?, Int>?>(null, thing, BottomStore.revision) {
            value = withContext(Dispatchers.IO) {
                Triple(thing, runCatching { BottomSharing.pack(ctx, thing).content }.getOrNull(), runCatching { BottomSharing.cut(ctx, thing).wholes }.getOrDefault(0))
            }
        }
        val galleryId by produceState<String?>(null, thing) { value = withContext(Dispatchers.IO) { BottomSharing.galleryId(ctx, thing) } }
        val layer = rememberGraphicsLayer()
        // The pages in view, two at a time. The picture in the file is always the first two, kept when others are looked at.
        val faces = remember(thing) { if (thing.piece != null || thing.move != null) 1 else Whole.of(BottomSharing.drawn(thing.setup)).faces.size }
        var from by remember(thing) { mutableStateOf(0) }
        var first by remember(thing) { mutableStateOf<ImageBitmap?>(null) }
        suspend fun picture(): ImageBitmap? = if (from > 0) first else layer.takeIf { it.size.width > 0 }?.picture()

        val (_, content, wholes) = packed ?: return@OverlayPanel
        fun exported(then: suspend (LookShare.Exported) -> Unit) {
            // Not before the page says what goes ("Only the look" was just pressed).
            if (busy || packed?.first !== thing) return
            busy = true
            scope.launch {
                val result = runCatching {
                    val card = picture()?.asAndroidBitmap()
                    withContext(Dispatchers.IO) { BottomSharing.export(ctx, thing, name, draft.author, card) }
                }
                busy = false
                result.onSuccess { then(it) }.onFailure { Toasts.show(LookShare.message(it), 4500); Sounds.error() }
            }
        }
        val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) exported { e ->
                val ok = withContext(Dispatchers.IO) { runCatching { LookShare.saveTo(ctx, e, uri) }.isSuccess }
                if (ok) { Toasts.show(Tx.s(R.string.studio_saved)); Sounds.confirm() } else { Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)); Sounds.error() }
            }
        }
        fun openForm() = exported { e ->
            val saved = withContext(Dispatchers.IO) { runCatching { LookShare.saveToLooks(e, forGitHub = true) }.getOrNull() }
            if (saved == null) { Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)); Sounds.error(); return@exported }
            val url = GalleryUrls.shareForm(e.manifest.name, e.manifest.author, "")
            val went = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (went) Toasts.show(Tx.s(R.string.share_form_attach, "ROMs/tandem/looks/${saved.name}"), 6000) // tx-ok: a path
            else { Toasts.show(Tx.s(ScreenRoles.words(R.string.share_no_browser, R.string.share_no_browser_one)), 4500); LookQr.title = Tx.s(R.string.share_form_qr_title); LookQr.link = url }
        }

        val sharesLess = whole.holds == BottomShare.HOLDS_SETUP
        val target = rememberFocusTarget(route, listOf("save", "saveas", "qr", "gallery", "no", "name", "author") + listOfNotNull("less".takeIf { sharesLess }, "pages".takeIf { faces > 2 }))
        val ways = buildList<@Composable RowScope.() -> Unit> {
            add { SendTile("save", route, target, Glyph.Save, Palette.Mint, Tx.s(R.string.bottom_share_save)) {
                // Pressed twice, it is one file.
                if (saved?.exists() == true) { Toasts.show(Tx.s(R.string.share_saved, "ROMs/tandem/looks/${saved?.name}"), 4500); return@SendTile } // tx-ok: a path
                exported { e ->
                    val f = withContext(Dispatchers.IO) { runCatching { LookShare.saveToLooks(e) }.getOrNull() }
                    saved = f
                    if (f != null) { Toasts.show(Tx.s(R.string.share_saved, "ROMs/tandem/looks/${f.name}"), 4500); Sounds.confirm() } // tx-ok: a path
                    else { Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)); Sounds.error() }
                }
            } }
            add { SendTile("saveas", route, target, Glyph.Folder, Palette.Sky, Tx.s(R.string.bottom_share_save_as)) {
                runCatching { saveAs.launch("${PackImport.safeName(name)}.tandem") }.onFailure { Toasts.show(Tx.s(R.string.look_packs_no_picker)) }
            } }
            add { SendTile("qr", route, target, Glyph.Screens, Palette.Lavender, Tx.s(if (LookQr.link != null) R.string.share_qr_hide else R.string.bottom_share_qr)) {
                val id = galleryId
                when {
                    LookQr.link != null -> LookQr.link = null
                    id != null -> { LookQr.title = name; LookQr.link = GalleryUrls.page(id) }
                    else -> Confirm.ask({ Tx.s(R.string.share_qr_no_link) }, { Tx.s(R.string.share_qr_no_link_body) }, { Tx.s(R.string.share_gallery) }) { openForm() }
                }
            } }
            add { SendTile("gallery", route, target, Glyph.Share, Palette.Peach, Tx.s(R.string.bottom_share_gallery)) {
                Confirm.ask({ Tx.s(R.string.share_gallery_ask) }, { Tx.s(R.string.share_gallery_ask_body) }, { Tx.s(R.string.share_gallery_go) }) { openForm() }
            } }
            add { SendTile("no", route, target, Glyph.Close, Palette.Butter, Tx.s(R.string.bottom_get_no)) { BottomSharing.close() } }
        }
        val settings = buildList<@Composable RowScope.() -> Unit> {
            add { ChoiceTile("name", route, target, Tx.s(R.string.share_name), name) {
                TextEntry.ask({ Tx.s(R.string.share_name) }, name) { v -> BottomShare.words(v).trim().take(40).takeIf { it.isNotEmpty() }?.let { name = it } }
            } }
            add { ChoiceTile("author", route, target, Tx.s(R.string.share_author), draft.author.ifBlank { Tx.s(R.string.share_author_none) }) {
                TextEntry.ask({ Tx.s(R.string.share_author_ask) }, draft.author) { v -> draft = draft.copy(author = v.trim().take(40)); LookShare.saveDraft(ctx, draft) }
            } }
            if (sharesLess) add { ChoiceTile("less", route, target, Tx.s(R.string.bottom_share_what), Tx.s(if (less) R.string.bottom_share_less else R.string.bottom_get_use_all)) { less = !less; Sounds.select() } }
            if (faces > 2) add { ChoiceTile("pages", route, target, Tx.s(R.string.bottom_share_pages), Tx.s(R.string.bottom_share_pages_at, if (from + 1 < faces) "${from + 1}–${from + 2}" else "${from + 1}", faces)) { // tx-ok: numbers
                if (!busy) scope.launch { if (from == 0) first = picture(); from = if (from + 2 < faces) from + 2 else 0; Sounds.select() }
            } }
        }
        Sheet(BottomSharing.thing != null, foot = { up, down ->
            // What can still be changed, then the ways to send it and the way out.
            Box(up) { Tiles(settings, oneRow = true) }
            Spacer(Modifier.height(if (LocalLow.current) 7.dp else 10.dp))
            Box(down) { SameSize(listOf(R.string.bottom_share_save, R.string.bottom_share_save_as, if (LookQr.link != null) R.string.share_qr_hide else R.string.bottom_share_qr, R.string.bottom_share_gallery, R.string.bottom_get_no).map { Tx.s(it) }) { Tiles(ways, oneRow = true) } }
        }) {
            PictureAnd({ m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val link = LookQr.link
                    // One screen: the code takes the picture's place.
                    if (link != null && ScreenRoles.oneScreen) BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCode(link, Modifier.size(minOf(170.dp, maxWidth))) }
                    else Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { ShareCard(thing.setup, thing.piece, Modifier.fillMaxWidth(), thing.move?.let { Moves.ownId(it.id) }, from = from) }
                    Text(Tx.s(if (link != null) R.string.bottom_share_scan else R.string.bottom_share_card), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }) {
                Head(listOf(Tx.s(R.string.bottom_share_title), kindName(thing.holds)).joinParts(), name, null)
                Spacer(Modifier.height(8.dp))
                BoxWithConstraints {
                    // Beside each other where a line has room for its words, else one under the other.
                    val both = maxWidth >= 280.dp
                    val goes: @Composable (Modifier) -> Unit = { m -> ShareLines(Tx.s(R.string.bottom_share_in), content?.let { inside(it, false) }.orEmpty() + listOfNotNull(ShareLine(Glyph.Plus, Palette.Mint, Tx.s(R.string.bottom_share_ground)).takeIf { thing.holds == BottomShare.HOLDS_LOOK && thing.setup.background != null && thing.setup.background.kind != "plain" }, ShareLine(Glyph.Info, Palette.Butter, Tx.p(R.plurals.bottom_share_whole, wholes, wholes)).takeIf { wholes > 0 }), m) }
                    val stays: @Composable (Modifier) -> Unit = { m -> ShareLines(
                        Tx.s(R.string.bottom_share_out),
                        listOf(R.string.bottom_share_out_games, R.string.bottom_share_out_notes, R.string.bottom_share_out_apps, R.string.bottom_share_out_accounts, R.string.bottom_share_out_device).map { ShareLine(Glyph.Close, Palette.Peach, Tx.s(it)) },
                        m,
                    ) }
                    if (both) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { goes(Modifier.weight(1f)); stays(Modifier.weight(1f)) }
                    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // The lists run on under the edge here: that these stay is said before them, for whoever never scrolls.
                        ShareLines(null, listOf(ShareLine(Glyph.Close, Palette.Peach, Tx.s(R.string.bottom_share_out_short))), Modifier.fillMaxWidth())
                        goes(Modifier.fillMaxWidth()); stays(Modifier.fillMaxWidth())
                    }
                }
            }
            Typed(remember(content) { content?.let(BottomShare::typed).orEmpty() })
        }
    }
}

// ---- in ----

/** Somebody's setup, look or piece on its card: what is inside, what was left out, and what to do with it. Nothing is kept until then. */
@Composable
internal fun BottomArrivalPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val shown = rememberLatest(LookShare.staged?.takeIf { it.arrival != null })
    OverlayPanel(LookShare.staged?.arrival != null, onClose = { LookShare.discard() }) {
        val s = shown ?: return@OverlayPanel
        val a = s.arrival ?: return@OverlayPanel
        val c = a.content
        val route = ARRIVAL
        val name = s.name.ifBlank { c.name ?: kindName(c.holds) }
        var busy by remember(s) { mutableStateOf(false) }
        fun take(how: BottomSharing.How) {
            if (busy) return
            busy = true
            scope.launch {
                val taken = runCatching { BottomSharing.take(ctx, a, name, how, (s.source as? LookShare.Source.Gallery)?.entry?.id) }
                busy = false
                taken.exceptionOrNull()?.let { Toasts.show(LookShare.message(it), 4500); Sounds.error(); return@launch }
                val t = taken.getOrNull()
                if (t == null) { Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)); Sounds.error(); return@launch }
                BottomSharing.look(null)
                LookShare.tookBottom(t.words, t.undo)
                Sounds.confirm()
                Nav.focusTick++
            }
        }
        val whole = c.holds == BottomShare.HOLDS_SETUP
        val move = c.moves.firstOrNull()?.takeIf { c.holds == BottomShare.HOLDS_MOVE }?.let { Moves.ownId(it.id) }
        // With one screen there is nowhere for it to show: only its colours can be used, on the home.
        val one = ScreenRoles.oneScreen
        val colours = one && c.setup != null
        // Kept for a second screen there is, while Tandem uses one.
        val keeps = !one || ScreenRoles.hasBottom
        val target = rememberFocusTarget(route, listOfNotNull("colours".takeIf { colours }, "use".takeIf { !one }, "look".takeIf { whole && !one }, "keep".takeIf { keeps && a.had == null }, "no"))
        fun paint() {
            if (busy) return
            busy = true
            scope.launch {
                runCatching { LookShare.install(ctx, s) }.onFailure { Toasts.show(LookShare.message(it), 4500); Sounds.error() }.onSuccess { Sounds.confirm() }
                busy = false
                Nav.focusTick++
            }
        }
        // What can't be used here is said first, so a low screen never hides it under the edge.
        val left = buildList {
            if (a.had != null) add(ShareLine(Glyph.Info, Palette.Mint, Tx.s(R.string.bottom_get_had)))
            if (one) add(ShareLine(Glyph.Info, Palette.Butter, Tx.s(R.string.bottom_get_one)))
            // One line for what is missing and why, and one for what to do about it.
            val lost = if (c.lostPieces > 0) Tx.p(R.plurals.bottom_get_lost_piece, c.lostPieces, c.lostPieces) else if (c.lostParts) Tx.s(R.string.bottom_get_lost_part) else null
            if (c.newer || lost != null) add(ShareLine(Glyph.Info, Palette.Butter, listOfNotNull(Tx.s(R.string.bottom_get_newer).takeIf { c.newer }, lost).joinParts()))
            if (c.newer && lost != null) add(ShareLine(Glyph.Download, Palette.Sky, Tx.s(R.string.bottom_get_update)))
        }
        val ground = c.setup?.pages == null && c.setup?.background != null && c.setup.background.kind != "plain"
        Sheet(LookShare.staged?.arrival != null, foot = { up, down ->
            Box(up.then(down)) { Tiles(buildList {
                if (colours) add { Tile("colours", route, target, Glyph.Theme, Palette.Mint, Tx.s(R.string.bottom_get_colours), Tx.s(R.string.bottom_get_colours_detail)) { paint() } }
                if (!one) add { Tile("use", route, target, Glyph.Play, Palette.Mint, Tx.s(R.string.bottom_get_use), Tx.s(when (c.holds) { BottomShare.HOLDS_PIECE -> R.string.bottom_get_use_piece; BottomShare.HOLDS_MOVE -> R.string.bottom_motion_moment_pages; BottomShare.HOLDS_LOOK -> R.string.bottom_get_look_detail; else -> R.string.bottom_get_use_all })) { take(BottomSharing.How.Use) } }
                if (whole && !one) add { Tile("look", route, target, Glyph.Theme, Palette.Lavender, Tx.s(R.string.bottom_get_look), Tx.s(R.string.bottom_get_look_detail)) { take(BottomSharing.How.Look) } }
                if (keeps && a.had == null) add { Tile("keep", route, target, Glyph.Save, Palette.Sky, Tx.s(R.string.bottom_get_keep), Tx.s(R.string.bottom_get_keep_detail)) { take(BottomSharing.How.Keep) } }
                add { Tile("no", route, target, Glyph.Close, Palette.Peach, Tx.s(R.string.bottom_get_no), Tx.s(if (a.had == null) R.string.bottom_get_no_detail else R.string.bottom_get_no_change)) { LookShare.discard() } }
            }) }
        }) {
            PictureAnd({ m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val worn = remember(c) { c.setup ?: BottomStore.on() }
                    ShareCard(worn, if (c.setup == null) c.pieces.firstOrNull() else null, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)), move, playing = true)
                    // Under the picture, where it never makes the words longer than a small screen.
                    Text(Tx.s(R.string.bottom_get_checked), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    // A whole setup comes beside the player's own; a look, a piece or a move changes the one in use, which only undoing brings back.
                    // Nothing can be done with a piece where there is one screen for good, so there is nothing to undo.
                    if (!one || colours || keeps && a.had == null) Text(Tx.s(if (whole && !one) R.string.bottom_get_stays else R.string.bottom_get_undo), style = MaterialTheme.typography.labelSmall, color = Palette.Mint, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }) {
                val from = when (val src = s.source) {
                    LookShare.Source.Picked -> Tx.s(R.string.share_from_a_file)
                    is LookShare.Source.Web -> Tx.s(R.string.share_from_site, src.host)
                    is LookShare.Source.Gallery -> Tx.s(R.string.share_from_gallery)
                }
                Head(listOf(kindName(c.holds), from).joinParts(), name, s.author.ifBlank { null }?.let { Tx.s(R.string.look_packs_by, it) })
                Spacer(Modifier.height(if (LocalLow.current) 4.dp else 8.dp))
                // A small screen has the room for every line of it, not for a heading too.
                ShareLines(Tx.s(R.string.bottom_get_inside).takeIf { !LocalLow.current }, left + inside(c, true) + listOfNotNull(ShareLine(Glyph.Plus, Palette.Mint, Tx.s(R.string.bottom_share_ground)).takeIf { ground }), Modifier.fillMaxWidth())
            }
        }
    }
}

internal const val ARRIVAL = "bottomarrival"

/** The bottom screen while somebody's thing is looked at: the thing itself, whole, a little smaller than it would be, with the buttons under it. */
@Composable
internal fun ArrivalBottom() {
    val a = rememberLatest(BottomSharing.looking) ?: return
    val worn = remember(a) { BottomSharing.drawn(a.content.setup ?: BottomStore.on()) }
    val piece = if (a.content.setup == null) a.content.pieces.firstOrNull() else null
    val move = a.content.moves.firstOrNull()?.takeIf { a.content.holds == BottomShare.HOLDS_MOVE }
    AboveHints { width, ratio ->
        if (move != null) MotionBottom(width, ratio, Moves.ownId(move.id), BottomSharing.PAGES, worn, 0)
        else if (piece != null) {
            val look = remember(worn, Themes.live, BottomStore.revision) { BottomLook.of(Whole.of(worn)) }
            Box(Modifier.fillMaxSize().background(look.t.background), contentAlignment = Alignment.Center) { PieceAlone(piece, worn, false, Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.6f)) }
        } else SetupDrawing(worn, Modifier.fillMaxSize(), width = width, ratio = ratio, lively = true)
    }
}

/**
 * The bottom screen's own drawing while its page is open on the other: whole, a little smaller than it would be, with
 * the page's buttons under it and never over it. [content] gets the screen's real width in dp and its shape.
 * Without [foot] (the page has its buttons itself, the screens swapped) it has the whole screen.
 */
@Composable
internal fun AboveHints(foot: Boolean = true, content: @Composable (width: Float, ratio: Float) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.NightDeep), contentAlignment = Alignment.TopCenter) {
        val part = ((maxHeight - HINTS_FOOT - 10.dp) / maxHeight).coerceIn(0.5f, 1f)
        val real = maxWidth.value; val ratio = maxWidth.value / maxHeight.value
        Box(if (foot) Modifier.padding(top = 10.dp).size(maxWidth * part, maxHeight * part).clip(RoundedCornerShape(14.dp)) else Modifier.fillMaxSize()) { content(real, ratio) }
    }
}

/** The foot the buttons have to themselves under what is looked at ([KeysFoot]). */
internal val HINTS_FOOT = 60.dp

/** The chip at the end of My things' row: to the page that gets things from others. What is tried and not saved is asked about first. */
@Composable
internal fun GetMoreChip(route: String, target: String?) {
    val key = "mine:more"
    val studio = InGameStudio
    fun go() { studio.backAt = studio.tab; Nav.go(Route.GetLook) }
    FocusCard(
        Modifier.takesFocus(route, key, target == key), glow = Palette.Sky, shape = ButtonShape, lifts = false, onFocus = { FocusMemory.remember(route, key) },
        onClick = {
            if (!studio.changed) go()
            else Confirm.ask(
                { Tx.s(R.string.studio_leave_title) }, { Tx.s(R.string.bottom_ingame_leave_detail, studio.name(studio.worn)) }, { Tx.s(R.string.studio_hint_save) },
                alt = { Tx.s(R.string.studio_leave_discard) }, altAction = { studio.drop(); go() },
            ) { if (studio.save()) go() else { Sounds.error(); Toasts.show(Tx.s(R.string.bottom_ingame_not_saved)) } }
        },
    ) {
        Row(Modifier.background(Palette.Sky.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(13.dp)) { GlyphIcon(Glyph.Download, Palette.Sky) }
            Spacer(Modifier.width(6.dp))
            Text(Tx.s(R.string.bottom_get_more), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
