package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtSlot
import io.github.zahakj.tandem.data.OFFLINE_NOTE
import io.github.zahakj.tandem.data.RunState
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemArt
import io.github.zahakj.tandem.data.SystemArtFetch
import io.github.zahakj.tandem.data.WebKind
import io.github.zahakj.tandem.data.WebOption

/*
 * Real system art, as the user meets it: fetching it (Icon art's real-art options, the Scrape library screen, a
 * system's artwork studio), and the words for what was fetched.
 * The fetching is SystemArtFetch.kt; the pictures are made by WebArt.kt.
 */
object SystemArtUi {
    fun kindLabel(k: WebKind): String = Tx.s(
        when (k) {
            WebKind.Photo -> R.string.grid_design_web_photo
            WebKind.Logo -> R.string.grid_design_web_logo
            WebKind.Icon -> R.string.grid_design_web_icon
            WebKind.Illustration -> R.string.grid_design_web_illustration
            WebKind.Controller -> R.string.grid_design_web_controller
            WebKind.Fanart -> R.string.grid_design_web_fanart
            WebKind.Background -> R.string.grid_design_web_background
            WebKind.Banner -> R.string.grid_design_web_banner
        },
    )

    /** "Console photo · Wikimedia Commons". */
    fun optionLabel(o: WebOption): String = Tx.s(R.string.grid_design_web_option, kindLabel(o.kind), o.source.label)

    fun styleLabel(id: String?): String = Tx.s(
        when (id) {
            SystemArt.PHOTOS -> R.string.look_real_art_photos
            SystemArt.LOGOS -> R.string.look_real_art_logos
            SystemArt.FANART -> R.string.look_real_art_fanart
            else -> R.string.look_real_art_off
        },
    )

    /**
     * Fetches art for [platformIds] (every system when null), once the user has started it: never in private mode, and
     * on mobile data only after asking. Says when it starts and when it is done.
     */
    fun fetch(platformIds: List<String>? = null, metered: Boolean = Scraper.metered()) {
        when {
            NetGate.closed -> { Toasts.show(OFFLINE_NOTE); Sounds.error(); return }
            SystemArtFetch.running -> { Toasts.show(Tx.s(R.string.scrape_system_art_running)); return }
            metered -> {
                Toasts.show(Tx.s(R.string.scrape_system_art_metered), 8000, Toasts.Action(Tx.s(R.string.scrape_system_art_metered_go)) { fetch(platformIds, metered = false) })
                return
            }
        }
        if (!SystemArtFetch.start(platformIds) { r -> done(r) }) { Toasts.show(Tx.s(R.string.scrape_system_art_nothing)); return }
        val one = platformIds?.singleOrNull()?.let { Libraries.byId(it)?.platform?.name }
        Toasts.show(if (one != null) Tx.s(R.string.scrape_system_art_started_one, one) else Tx.s(R.string.scrape_system_art_started))
    }

    private fun done(r: io.github.zahakj.tandem.data.SystemArtRun) {
        if (r.state == RunState.Cancelled) return
        val text = when {
            r.withArt > 0 -> Tx.p(R.plurals.scrape_system_art_done, r.total, r.withArt, r.total)
            r.notes.isNotEmpty() -> r.notes.first()
            else -> Tx.s(R.string.scrape_system_art_done_none)
        }
        Toasts.show(text, 6000)
        if (r.withArt > 0) Sounds.found()
    }

    /** The Fetch row's value: how far a fetch is, or how many systems have art. */
    fun status(): String {
        SystemArtFetch.run?.takeIf { !it.finished }?.let { return "${it.done}/${it.total}" }
        SystemArtFetch.revision
        val n = Libraries.all.orEmpty().count { SystemArtFetch.options(it.platform.id).isNotEmpty() }
        return if (n == 0) Tx.s(R.string.look_fetch_art_none) else Tx.p(R.plurals.look_fetch_art_have, n, n)
    }
}

/**
 * Before any art is on the handheld: the kind of picture [style] brings, drawn on your systems' colours (a console
 * for photos, the name for logos, a landscape for fanart), so the three can be told apart before one is chosen.
 */
@Composable
private fun WebArtSketch(style: String, modifier: Modifier) {
    val systems = previewSystems(4).take(4).ifEmpty { listOf("switch" to "Switch", "gba" to "GBA", "psx" to "PS1", "snes" to "SNES") }
    @Composable
    fun Tile(id: String, short: String, m: Modifier, wide: Boolean) {
        val color = SystemColors.of(id)
        val hold = remember { SketchHold() }
        Box(m.background(Brush.verticalGradient(listOf(color, lerp(color, Color.Black, 0.4f)))), contentAlignment = Alignment.Center) {
            when (style) {
                "logos" -> ShrinkText(short, MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Black), Modifier.padding(3.dp), maxLines = 1, minScale = 0.4f, color = Color.White)
                "fanart" -> androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Color.White.copy(alpha = 0.85f), size.minDimension * 0.13f, androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 0.3f))
                    val hills = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, size.height); lineTo(0f, size.height * 0.72f)
                        quadraticBezierTo(size.width * 0.28f, size.height * 0.38f, size.width * 0.55f, size.height * 0.7f)
                        quadraticBezierTo(size.width * 0.8f, size.height * 0.5f, size.width, size.height * 0.66f)
                        lineTo(size.width, size.height); close()
                    }
                    drawPath(hills, Color.Black.copy(alpha = 0.45f))
                }
                else -> androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val side = size.minDimension * (if (wide) 0.6f else 0.7f)
                    val art = ConsoleArt.of(id)
                    if (art != null) drawKeptSketch(hold, art, (size.width - side) / 2f, (size.height - side) / 2f, side, side, color) { SketchLook.Real(Color.Black.copy(alpha = 0.35f), rimFor(art.body, color), 2f) }
                    else drawDeviceShape(Devices.of(id), (size.width - side) / 2f, (size.height - side) / 2f, side, side, androidx.compose.ui.graphics.SolidColor(Color.White), lerp(color, Color.Black, 0.35f))
                }
            }
        }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        systems.first().let { (id, short) -> Tile(id, short, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)), wide = true) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((id, short) in systems) Tile(id, short, Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)), wide = false)
            repeat(4 - systems.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** What [style] makes of a few of your systems: the first one's hero over its icons, or a note when there is no art yet. */
@Composable
fun WebArtScene(style: String, modifier: Modifier = Modifier) {
    if (!SystemArt.isStyle(style)) { ArtSetScene(Store.settings.look.artSet ?: "", modifier); return }
    val rev = SystemArtFetch.revision
    val libs = Libraries.all
    val systems = remember(libs, rev) {
        libs.orEmpty().map { it.platform.id }.filter { SystemArtFetch.options(it).isNotEmpty() }.take(4)
    }
    if (systems.isEmpty()) { WebArtSketch(style, modifier); return }
    @Composable
    fun Picture(id: String, slot: ArtSlot, m: Modifier) {
        val option = remember(id, style, rev) { SystemArt.styleChoice(style, slot, WebArt.available(id, slot).keys) }
        val file = option?.let { WebArt.file(id, it, slot) }
        Box(m.background(Brush.verticalGradient(listOf(SystemColors.of(id), lerp(SystemColors.of(id), Color.Black, 0.4f))))) {
            if (file != null) AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Picture(systems.first(), ArtSlot.Hero, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (id in systems) Picture(id, ArtSlot.Icon, Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
            repeat(4 - systems.size) { Box(Modifier.weight(1f)) }
        }
    }
}
