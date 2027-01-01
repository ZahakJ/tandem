package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GalleryTimeline
import java.io.File

/**
 * The player's own captures of each game, newest first, for the pile on its details ([CapturePile]). Looked for off the
 * main thread, only while the pile is on and only when something may have changed: back from a game, a picture deleted,
 * games shown or hidden. Going from game to game reads nothing again.
 */
object OwnCaptures {
    /** How many prints a pile has. */
    const val PRINTS = 3

    var byGame by mutableStateOf<Map<String, List<File>>>(emptyMap())
        private set
    private var asked = 0
    private var seen: Any? = null
    private var running = false

    /** [resumes]: how often Tandem came back to the front; captures are taken in games. */
    fun refresh(resumes: Int) {
        val state = listOf(resumes, Gallery.version, Privacy.view, Libraries.all)
        asked = resumes
        if (running || state == seen) return
        running = true
        var found: Map<String, List<File>>? = null
        inBackground({ found = runCatching { of(Gallery.scan()) }.getOrNull() }) {
            found?.let { if (it != byGame) byGame = it }
            seen = state
            running = false
            // Something changed while it looked.
            if (state != listOf(asked, Gallery.version, Privacy.view, Libraries.all)) refresh(asked)
        }
    }

    /** The newest [PRINTS] pictures of every game in [shots] (newest first); clips are left to the Gallery. */
    internal fun of(shots: List<Shot>): Map<String, List<File>> =
        shots.filter { !it.video && it.game != null }.groupBy({ it.game!!.key }, { it.file }).mapValues { it.value.take(PRINTS) }
}

private val Print = RoundedCornerShape(7.dp)

/** What the pile takes up as it is drawn, its turned prints whole: the pages give it their own margin round this. */
internal val CapturePileWidth = 155.dp

/** How each print lies: its turn in degrees and its shift in dp; the newest on top, nearly straight. */
private val Lies = listOf(Triple(-3f, 0f, 0f), Triple(6f, 10f, -5f), Triple(-10f, -11f, -3f))

/** The player's own captures of [game] as a small pile of prints; nothing while there are none. A tap opens their album. */
@Composable
internal fun CapturePile(game: Game, modifier: Modifier = Modifier) {
    val resumes = (androidx.compose.ui.platform.LocalContext.current as? io.github.zahakj.tandem.MainActivity)?.resumeCount?.intValue ?: 0
    LaunchedEffect(game.key, resumes, Gallery.version, Privacy.view) { OwnCaptures.refresh(resumes) }
    val prints = OwnCaptures.byGame[game.key].orEmpty()
    if (prints.isEmpty()) return
    val name = Tx.s(R.string.tune_captures)
    Box(
        modifier.testTag("capture-pile").semantics { contentDescription = name }.swallowTaps { openCaptures(game) }
            .absolutePadding(left = 17.dp, right = 14.dp, top = 14.dp, bottom = 9.dp).size(124.dp, 70.dp),
        contentAlignment = Alignment.Center,
    ) {
        for (i in prints.indices.reversed()) {
            val (turn, x, y) = Lies[i]
            Box(
                Modifier.fillMaxSize().graphicsLayer { rotationZ = turn; translationX = x.dp.toPx(); translationY = y.dp.toPx() }
                    .shadow(5.dp, Print).background(Color.White).padding(3.dp).clip(RoundedCornerShape(5.dp)).background(Palette.NightDeep),
            ) { AsyncImage(rememberSizedRequest(prints[i], GalleryUi.THUMB_PX), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
}

/** [game] has a pile to show: a page leaves the corner to it. */
internal fun hasCapturePile(game: Game): Boolean = io.github.zahakj.tandem.data.Store.settings.look.capturePile && !OwnCaptures.byGame[game.key].isNullOrEmpty()

/** The Gallery on [game]'s own album. */
internal fun openCaptures(game: Game) {
    Sounds.select()
    GalleryUi.landAlbum = GalleryTimeline.gameAlbum(game.key)
    Nav.go(Route.Tool(GalleryUi.ID))
}

/** The other screen in small, with the pile on it or without: what the setting changes. */
@Composable
internal fun CapturePileScene(on: Boolean) = MiniScreen { t, u ->
    drawRect(t.accents[1 % t.accents.size].copy(alpha = 0.42f), size = Size(size.width, u * 62f))
    miniBar(size.width * 0.3f, u * 52f, size.width * 0.4f, u * 11f, t.text)
    miniBar(size.width * 0.12f, u * 73f, size.width * 0.76f, u * 4f, t.text, 0.5f)
    miniBar(size.width * 0.12f, u * 82f, size.width * 0.6f, u * 4f, t.text, 0.5f)
    if (on) for ((i, turn) in listOf(-10f, 7f, -3f).withIndex()) miniPrint(t, u, turn, i)
}

private fun DrawScope.miniPrint(t: ThemeSpec, u: Float, turn: Float, i: Int) {
    val w = u * 42f
    val h = u * 25f
    val at = Offset(size.width - w - u * 14f, u * 12f)
    rotate(turn, at + Offset(w / 2, h / 2)) {
        drawRoundRect(Color.White, at, Size(w, h), CornerRadius(u * 3f))
        drawRoundRect(t.accents[(i + 2) % t.accents.size], at + Offset(u * 2f, u * 2f), Size(w - u * 4f, h - u * 4f), CornerRadius(u * 2f))
    }
}
