package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.zahakj.tandem.ui.setup.HomeTravel
import io.github.zahakj.tandem.ui.setup.travels
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** What a square icon on the icon grid shows. */
sealed interface TileArt {
    /** A picture from an icon pack (or anything square), cropped to the tile. */
    data class Picture(val file: File) : TileArt
    /** Tandem's own system icon: the system's colour and its short name. */
    data class Monogram(val text: String, val color: Color) : TileArt
    /** The system's drawing (its machine, or what [subject] says) on its colour, with its short name under it when [text] is given. */
    data class Machine(val text: String?, val platformId: String, val color: Color, val subject: ArtSubject = ArtSubject.Machine) : TileArt
    /** A system drawn in the look's icon style (Icon art), when the look names one. */
    data class Drawn(val label: String, val platformId: String, val subject: ArtSubject = ArtSubject.Machine) : TileArt
    /** A drawn symbol on a colour tile, for collections, genres and the like. */
    data class Symbol(val glyph: Glyph, val color: Color) : TileArt
    data class App(val pkg: String) : TileArt
    data class GameBox(val game: Game) : TileArt
    /** A folder: its colour, and a peek at up to four things inside. */
    data class Folder(val color: Color, val glyph: Glyph, val inside: List<TileArt>, val letter: String? = null) : TileArt
    /** One of Tandem's own drawn icons (TandemIcons.kt). */
    data class Tandem(val icon: TIcon, val color: Color) : TileArt
    /** Art Tandem draws once into a cached bitmap: designed and built-in folders (FolderLooks.kt). */
    data class Rendered(val spec: ArtSpec) : TileArt
    /** [base] with a live count in its corner: a folder's games ([GameCounts]). */
    data class Counted(val base: TileArt, val count: Int) : TileArt
    /** A picture that moves (a GIF or animated WebP the user uploaded), played on the tile (AnimatedArt.kt). */
    data class Animated(val file: File, val color: Color) : TileArt
}

/**
 * A system with no picture of its own, as the icon grid and the Spotlight draw it: in the look's icon style ([drawn])
 * when it names one, else its drawing or its letters on a tile of its colour ([tiles]). [style]: the tile's own; a
 * system whose own style says what is drawn of it is never letters.
 */
fun plainSystemArt(
    platformId: String, short: String, color: Color, drawn: String? = Store.settings.look.iconStyle, tiles: String? = Store.settings.look.tileArt,
    subject: String? = Store.settings.look.artSubject, style: FolderStyle? = null,
): TileArt {
    val shown = ArtSubjects.of(platformId, style, subject)
    val face = tiles ?: "named".takeIf { ArtSubject.of((style ?: IconGridStore.config.styles["s:$platformId"])?.subject) != null } // tx-ok: an option id
    return when {
        IconStyle.of(drawn) != null -> TileArt.Drawn(short, platformId, shown)
        face != null && ConsoleArt.of(platformId) != null -> TileArt.Machine(short.takeIf { face == "named" }, platformId, color, shown)
        else -> TileArt.Monogram(short, color)
    }
}

/** A system's art on the icon grid and the Spotlight: its picture (ThemePacks.systemIcon), else [plainSystemArt]. */
fun systemTileArt(platformId: String, short: String, color: Color, style: FolderStyle? = null): TileArt =
    ThemePacks.systemIcon(platformId, style)?.let { TileArt.Picture(it) } ?: plainSystemArt(platformId, short, color, style = style)

/** The art without a count on it. */
val TileArt.bare: TileArt get() = if (this is TileArt.Counted) base else this

/** Colours for well-known systems (close to their own branding, a touch softer), so each icon is recognisable. */
object SystemColors {
    private val known: Map<String, Long> = mapOf(
        "n3ds" to 0xE8475A, "nds" to 0x7C8CF0, "switch" to 0xE8463C, "switch2" to 0xC2182B, "wiiu" to 0x16A3D4, "wii" to 0x47B8EA, "gc" to 0x6F5BD8,
        "n64" to 0x2FA25A, "snes" to 0x8061C2, "nes" to 0xD2453C, "fds" to 0xE0663A, "gba" to 0x5B45D6, "gbc" to 0xF0B42A,
        "gb" to 0x86B04E, "virtualboy" to 0xC93A3A, "pokemini" to 0xF2C230, "gameandwatch" to 0xD9A23A,
        "psx" to 0x7F8FD8, "ps2" to 0x2F5FD0, "ps3" to 0x4F6BC4, "ps4" to 0x2F6FD6, "psp" to 0x4C70B8, "psvita" to 0x2A7CD6,
        "genesis" to 0x2B78D0, "mastersystem" to 0xD94848, "gamegear" to 0x4458C8, "sg1000" to 0x4C8ED8, "sega32x" to 0xE8A33A,
        "segacd" to 0x2A9AA8, "saturn" to 0x5865C9, "dreamcast" to 0xF07F2E, "naomi" to 0xE88A3C, "atomiswave" to 0x3A9AD9,
        "xbox" to 0x2E9E3E, "xbox360" to 0x63BF3A, "windows" to 0x2B8BE6, "dos" to 0x3E9C6A, "arcade" to 0xF2803A,
        "neogeo" to 0xE0A72E, "neogeocd" to 0xD6922E, "ngp" to 0x2DB2C6, "ngpc" to 0x2BA6D8, "pcengine" to 0xEF7A30,
        "pcenginecd" to 0xE9673A, "supergrafx" to 0xC95ED8, "atari2600" to 0xD9583A, "atari5200" to 0xC4503C,
        "atari7800" to 0xB9483A, "atarijaguar" to 0xD23A3A, "atarilynx" to 0xE6A23A, "3do" to 0xD24A4A,
        "amiga" to 0xE2533F, "c64" to 0x8A6BD0, "msx" to 0x3A86D9, "zxspectrum" to 0xEC6A3A, "wonderswan" to 0x9A5AD0,
        "wonderswancolor" to 0x7E5AD8, "android" to 0x3DBF7C, "colecovision" to 0x5A7AD0, "intellivision" to 0xC79A3A,
        "vectrex" to 0x3A9AD0, "amstradcpc" to 0x3AB0A0, "pcfx" to 0xB04AD0,
    )

    /** The colour for a system id: its own when known, otherwise a pleasant hue picked from the name. */
    fun of(id: String): Color {
        known[id]?.let { return Color(0xFF000000 or it) }
        val h = ((id.hashCode() and 0x7fffffff) % 360).toFloat()
        return Color.hsv(h, 0.52f, 0.86f)
    }
}

/** Size of an image request for a tile [size] on screen: rounded up so nearby sizes share the cache. */
@Composable
fun tilePx(size: Dp): Int {
    val px = with(LocalDensity.current) { size.toPx() }
    return ((px / 64f).toInt() + 1) * 64
}

/** Pictures in here are there at once as they are read, with no fade of their own: for a place that takes its old ground away in the same frame. */
internal val LocalArtAtOnce = androidx.compose.runtime.staticCompositionLocalOf { false }

/** A sized, remembered image request (decoded at the size it is shown, not the file's full size). */
@Composable
fun rememberSizedRequest(file: File, px: Int): ImageRequest {
    val ctx = LocalContext.current
    // A new picture saved over this path (Images.forget) makes a new request, so the screen loads it.
    val stamp = Images.stampOf(file.path)
    val atOnce = LocalArtAtOnce.current
    return remember(file, px, stamp, atOnce) { sizedRequest(ctx, file, px).let { if (atOnce) it.newBuilder().crossfade(0).build() else it } }
}

/**
 * Tandem's one image loader. Its memory cache is 15 % of the app's memory class (Coil's default is 25 %), which still
 * holds every tile of a big grid at its drawn size plus a few heroes; anything else decodes again from the disk
 * cache. Installed before anything loads a picture, by whichever of Tandem's screens starts first.
 */
object Images {
    @Volatile private var installed = false
    @Volatile private var app: android.content.Context? = null

    /**
     * How many times a new picture was saved over each path this session ([forget]). Every way a screen shows a
     * picture by its path asks it ([fresh], [rememberSizedRequest], covers, Ken Burns, logos): the request changes
     * with it, so a hero or box saved over the old one's path shows at once everywhere, not after a restart.
     */
    private val stamps = io.github.zahakj.tandem.data.mutableStateMapOf<String, Int>()

    /** The save count of [path] (state: a composable reading it loads the picture again after [forget]). */
    fun stampOf(path: String): Int = stamps[path] ?: 0

    /**
     * [file] as an image model that changes when the picture at that path does: AsyncImage(file) keeps the old
     * picture when a new one is saved over the same path (Find art, a picked box art), as the model stays equal.
     */
    @androidx.compose.runtime.Composable
    fun fresh(file: File): Any {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val stamp = stampOf(file.path)
        return androidx.compose.runtime.remember(file.path, stamp) {
            coil.request.ImageRequest.Builder(ctx).data(file).memoryCacheKey(file.path + "@" + stamp).build()
        }
    }

    /**
     * Forgets the picture at [file] (a new one was just saved there for the game [gameKey], by a scrape or Find art):
     * its sized cache entries ([sizedKey]), what ArtPick worked out for it and that game's cover
     * list, so the screens show the new one, not the old.
     */
    fun forget(file: File, gameKey: String) {
        runCatching {
            app?.let { coil.Coil.imageLoader(it).memoryCache }?.let { cache ->
                val sized = sizedKeys(file.path)
                cache.keys.filter { it.key.startsWith(sized) }.forEach { cache.remove(it) }
                // Covers are kept per block size (GameCover).
                cache.keys.filter { it.key.startsWith("cover:" + file.path + ":") }.forEach { cache.remove(it) }
            }
        }
        ArtPick.forget(file.path)
        CoverArts.forget(gameKey, file.path)
        android.os.Handler(android.os.Looper.getMainLooper()).post { stamps[file.path] = stampOf(file.path) + 1 }
    }

    /**
     * The same pictures are at other paths now ([to], by the old ones): what is known of each and what is in memory
     * counts there too, so a picture on the screen stays where it is instead of going and coming back.
     */
    fun moved(to: Map<String, String>) {
        ArtPick.moved(to)
        val cache = runCatching { app?.let { coil.Coil.imageLoader(it).memoryCache } }.getOrNull() ?: return
        val saves = HashMap<String, Int>()
        for (key in cache.keys) {
            val (before, path, after) = pathIn(key.key, to) ?: continue
            val new = to.getValue(path)
            val was = stampOf(path)
            // Saved over a different number of times: a count neither has had yet.
            val now = saves.getOrPut(new) { if (was == stampOf(new)) was else maxOf(was, stampOf(new)) + 1 }
            val said = STAMP.find(after) ?: continue
            if (said.groupValues[2] != "$was") continue
            val tail = after.replaceRange(said.groups[2]!!.range, "$now")
            cache[key]?.let { cache[coil.memory.MemoryCache.Key(before + new + tail, key.extras)] = it }
        }
        saves.filter { stampOf(it.key) != it.value }.takeIf { it.isNotEmpty() }?.let(stamps::putAll)
    }

    /** The save count in what follows the path in a key: "#2", "@2", ":600x900#2", ":2:small". */
    private val STAMP = Regex("""([#@:])(\d+)(?::small)?$""")
    private val KINDS = listOf("sized:", "cover:", "blur:", "framed:", "")

    /** [key] as what comes before the one of [paths] in it, that path, and what comes after; null when it names none. */
    internal fun pathIn(key: String, paths: Map<String, *>): Triple<String, String, String>? {
        val before = KINDS.first(key::startsWith)
        var end = key.length
        while (end > before.length) {
            end = key.lastIndexOfAny(charArrayOf('#', '@', ':'), end - 1)
            if (end <= before.length) return null
            val path = key.substring(before.length, end)
            if (path in paths) return Triple(before, path, key.substring(end))
        }
        return null
    }

    private fun sizedKeys(path: String) = "sized:$path#"

    /** What [sizedRequest] keeps the picture at [path] under: another key once a new picture is saved there. */
    fun sizedKey(path: String): coil.memory.MemoryCache.Key = coil.memory.MemoryCache.Key(sizedKeys(path) + stampOf(path))

    /** [forget] for a picture another app saved over, whichever game's it is. */
    fun forget(file: File) = forget(file, CoverArts.gameOf(file.path).orEmpty())

    fun install(ctx: android.content.Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        this.app = app
        coil.Coil.setImageLoader {
            coil.ImageLoader.Builder(app)
                .memoryCache { coil.memory.MemoryCache.Builder(app).maxSizePercent(0.15).build() }
                // Private mode: pictures from the web come from the disk cache only (Offline.kt).
                .eventListener(object : coil.EventListener {
                    override fun onSuccess(request: ImageRequest, result: coil.request.SuccessResult) {
                        if (result.dataSource == coil.decode.DataSource.MEMORY_CACHE) return
                        (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let { io.github.zahakj.tandem.MemoryRest.picture(it.allocationByteCount.toLong()) }
                    }
                })
                .components { add(OfflineImages); add(io.github.zahakj.tandem.data.CardLeaving.Pictures); add(coil.decode.VideoFrameDecoder.Factory()) }
                .build()
        }
    }
}

/** In private mode, remote pictures are never fetched: only what is already in the disk cache shows. */
private object OfflineImages : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult {
        val r = chain.request
        // Addresses as text, Uri or HttpUrl all read as "http…".
        val remote = r.data.let { it !is java.io.File && it.toString().startsWith("http", ignoreCase = true) }
        if (!remote || !io.github.zahakj.tandem.NetGate.closed) return chain.proceed(r)
        return chain.proceed(r.newBuilder().networkCachePolicy(coil.request.CachePolicy.DISABLED).build())
    }
}

/**
 * A request for [file] at [px]. Every size of one file shares one memory-cache entry: a larger decode serves a
 * smaller tile at once, and while a larger one decodes (L1 / R1 zooming in) the smaller one stands in instead of a
 * blank tile, so a zoom never blanks the grid. Also used to decode tiles ahead (IconGrid), so those hits match.
 * A new picture at the same path is another request (Coil loads again only for one that isn't equal to the last).
 */
fun sizedRequest(ctx: android.content.Context, file: File, px: Int): ImageRequest {
    val key = Images.sizedKey(file.path)
    return ImageRequest.Builder(ctx).data(file).size(px).precision(coil.size.Precision.INEXACT)
        .memoryCacheKey(key).placeholderMemoryCacheKey(key).crossfade(160).build()
}

/**
 * Draws [art] filling its box (the caller clips it to the tile shape). [size] is the tile's size on screen, [corner]
 * how round the caller clips it, as a share of [size]: a count in the corner stands clear of the curve. [free]: a
 * picture shows whole, with nothing behind it ([TileFaces]).
 */
@Composable
fun TileArtView(art: TileArt, size: Dp, modifier: Modifier = Modifier, corner: Float = 0.2f, wraps: Boolean = false, free: Boolean = false, told: Boolean = false) {
    // While the first setup tries layouts, a tile that is on both travels between them.
    val mark = if (!HomeTravel.watching) Modifier else when (art) {
        is TileArt.Drawn -> Modifier.travels("s:${art.platformId}")
        is TileArt.Machine -> Modifier.travels("s:${art.platformId}")
        is TileArt.GameBox -> Modifier.travels("g:${art.game.key}", game = true)
        is TileArt.Tandem -> Modifier.travels("t:${art.icon}")
        is TileArt.App -> Modifier.travels("a:${art.pkg}")
        else -> Modifier
    }
    Box(modifier.then(mark).fillMaxSize()) {
        when (art) {
            is TileArt.Picture -> {
                val load = rememberArtLoad()
                AsyncImage(
                    rememberSizedRequest(art.file, tilePx(size)), null, Modifier.fillMaxSize(), contentScale = if (free) ContentScale.Fit else ContentScale.Crop,
                    onLoading = { load.begin() }, onSuccess = { load.end() }, onError = { load.end() },
                )
            }
            is TileArt.Monogram -> Monogram(art.text, art.color, size)
            is TileArt.Drawn -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                DrawnIcon(art.label, Devices.of(art.platformId), Palette.forName(art.platformId), minOf(maxWidth, maxHeight), system = art.platformId, subject = art.subject)
            }
            is TileArt.Machine -> MachineTile(art.text, art.platformId, art.color, size, art.subject)
            is TileArt.Symbol -> SymbolTile(art.glyph, art.color, size)
            is TileArt.App -> AppTileIcon(art.pkg, size)
            is TileArt.GameBox -> if (free && (told || !NewWrap.hides(art.game))) FreeBox(art.game, size) else GameBoxArt(art.game, size, wraps = wraps, told = told)
            is TileArt.Folder -> FolderArt(art, size)
            is TileArt.Tandem -> {
                TandemIconTile(art.icon, art.color)
                // The Plaza's tile shows how many people are new there (PlazaScreen.kt).
                if (art.icon == TIcon.Plaza && size >= 40.dp) PlazaBadge(size, Modifier.align(Alignment.TopEnd))
            }
            is TileArt.Rendered -> RenderedArt(art.spec, size)
            is TileArt.Animated -> AnimatedTileArt(art.file, art.color, size)
            is TileArt.Counted -> {
                TileArtView(art.base, size, wraps = wraps, free = free, told = told)
                if (size >= 40.dp) CountChip(art.count, size, corner, Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}

/** A small count in a tile's corner, sized with the tile. */
@Composable
internal fun CountChip(count: Int, size: Dp, corner: Float, modifier: Modifier) {
    val sp = with(LocalDensity.current) { (size.value * 0.15f).coerceAtLeast(9f).dp.toSp() }
    Text(
        if (count > 999) "999+" else count.toString(),
        modifier.padding(size * GameCounts.inset(corner)).darkChip().padding(horizontal = size * 0.07f, vertical = size * 0.015f),
        color = Color.White, maxLines = 1,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = sp, lineHeight = sp, fontWeight = FontWeight.Black),
    )
}

/** A colour tile with a soft light in one corner and a glossy edge; the base for Tandem's own icons. */
private fun Modifier.tileGradient(color: Color): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val base = Brush.linearGradient(
        listOf(lerp(color, Color.White, 0.16f), color, lerp(color, Color.Black, 0.26f)),
        start = Offset(0f, 0f), end = Offset(w, h),
    )
    val glow = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), center = Offset(w * 0.18f, h * 0.1f), radius = w * 0.75f)
    val rim = Color.White.copy(alpha = 0.16f)
    val stroke = Stroke(max(1f, w * 0.012f))
    onDrawBehind {
        drawRect(base)
        drawRect(glow)
        val s = stroke.width
        drawRoundRect(rim, Offset(s / 2, s / 2), Size(w - s, h - s), CornerRadius(w * 0.2f), style = stroke)
    }
}

/** What [subject] says of the system, in its own colours on the system's tile, [text] (its short name) under it. */
@Composable
fun MachineTile(text: String?, platformId: String, color: Color, size: Dp, subject: ArtSubject = ArtSubject.Machine) {
    val art = remember(platformId, subject) { ConsoleArt.of(platformId, subject) }
    val hold = remember { SketchHold() }
    val device = Devices.of(platformId)
    val fontSp = with(LocalDensity.current) { min(size.value * 0.2f, size.value * 0.86f / (0.62f * (text?.length ?: 1).coerceAtLeast(3))).dp.toSp() }
    Box(
        Modifier.fillMaxSize().tileGradient(color).drawBehind {
            val w = this.size.width; val h = this.size.height
            val top = if (text != null) h * 0.1f else h * 0.14f
            val tall = if (text != null) h * 0.56f else h * 0.7f
            if (art == null) { drawDeviceShape(device, (w - tall) / 2f, top, tall, tall, SolidColor(Color.White), lerp(color, Color.Black, 0.3f)); return@drawBehind }
            drawKeptSketch(hold, art, w * 0.12f, top, w * 0.76f, tall, color) {
                SketchLook.Real(shadow = lerp(color, Color.Black, 0.6f).copy(alpha = 0.4f), rim = rimFor(art.body, color), rimWidth = 2f, depth = lerp(art.body, Color.Black, 0.45f))
            }
        },
    ) {
        if (text != null) Text(
            text, Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.07f),
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = fontSp, lineHeight = fontSp, fontWeight = FontWeight.Black, letterSpacing = (-0.3).sp,
                shadow = Shadow(lerp(color, Color.Black, 0.6f).copy(alpha = 0.7f), Offset(0f, 2f), 5f),
            ),
            color = Color.White, maxLines = 1, softWrap = false,
        )
    }
}

/** Tandem's own system icon: the short name in big rounded letters on the system's colour. */
@Composable
fun Monogram(text: String, color: Color, size: Dp) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    // The letters go by the room the tile really has: asked to be larger than its place, it kept the larger type and
    // the name broke in the middle ("2600" as a "2" over a slice of the "6").
    @Suppress("NAME_SHADOWING") val size = minOf(size, maxWidth, maxHeight)
    val words = text.trim().split(' ').filter { it.isNotEmpty() }
    // Long names with a space go on two lines, so they can stay big.
    val lines = if (text.length > 6 && words.size >= 2) listOf(words.dropLast(1).joinToString(" "), words.last()) else listOf(text)
    val longest = lines.maxOf { it.length }.coerceAtLeast(2)
    val density = LocalDensity.current
    val guess = min(size.value * 0.36f, size.value * 0.84f / (0.64f * longest)) * if (lines.size > 1) 0.92f else 1f
    // Measured, so no name is wider than its tile at any size (wide letters, small tiles).
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = MaterialTheme.typography.displaySmall
    val fontDp = androidx.compose.runtime.remember(text, size, density, base) {
        val room = with(density) { (size * 0.86f).toPx() }
        val wide = lines.maxOf { measurer.measure(it, base.copy(fontSize = with(density) { guess.dp.toSp() }, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp), maxLines = 1, softWrap = false).size.width }
        if (wide > room && wide > 0) guess * room / wide else guess
    }
    val fontSp = with(density) { fontDp.dp.toSp() }
    val ink = Color.White
    Box(Modifier.fillMaxSize().tileGradient(color), contentAlignment = Alignment.Center) {
        // A big faint letter behind, for depth.
        Text(
            text.take(1), Modifier.align(Alignment.BottomEnd).padding(end = size * 0.04f),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = with(density) { (size.value * 0.95f).dp.toSp() }, fontWeight = FontWeight.Black, lineHeight = with(density) { (size.value * 0.95f).dp.toSp() }),
            color = Color.White.copy(alpha = 0.10f), maxLines = 1,
        )
        Text(
            lines.joinToString("\n"), Modifier.testTag("monogram").padding(horizontal = size * 0.06f),
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = fontSp, lineHeight = fontSp * 1.02f, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp,
                shadow = Shadow(lerp(color, Color.Black, 0.55f).copy(alpha = 0.55f), Offset(0f, fontDp * 0.12f * density.density), fontDp * 0.25f * density.density),
            ),
            color = ink, textAlign = TextAlign.Center, maxLines = lines.size, softWrap = false, overflow = TextOverflow.Clip,
        )
    }
}

/** A white symbol on a colour tile with a faint grid pattern, like an app icon. */
@Composable
fun SymbolTile(glyph: Glyph, color: Color, size: Dp) {
    Box(
        Modifier.fillMaxSize().tileGradient(color).drawBehind {
            // A soft 3x3 pattern of lighter squares.
            val cell = this.size.width / 3f
            val c = Color.White.copy(alpha = 0.07f)
            for (i in 0 until 3) for (j in 0 until 3) if ((i + j) % 2 == 0) drawRect(c, Offset(i * cell, j * cell), Size(cell, cell))
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size * 0.62f).clip(rounded(size * 0.18f)).background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(glyph, Color.White, Modifier.padding(size * 0.1f))
        }
    }
}

/**
 * A game's cover filling its tile ([GameCover]: the best of its pictures for the tile's shape, cropped to it), or its
 * name on its system's colour. [scale] Fit shows the box art whole instead (Spotlight, until the cover's shape is known).
 * [only]: the picture its place was shaped to.
 */
@Composable
fun GameBoxArt(game: Game, size: Dp, scale: ContentScale = ContentScale.Crop, only: CoverArts.Art? = null, wraps: Boolean = false, told: Boolean = false) {
    // A present has its paper, whatever its cover's shape.
    if (scale != ContentScale.Fit || !told && NewWrap.hides(game)) {
        // A game on the PC wears its mark (ShopMark.kt).
        if (game.remote == null && io.github.zahakj.tandem.remote.Archiving.jobOf(game) == null) GameCover(game, size, only = only, wraps = wraps, told = told) else Box(Modifier.fillMaxSize()) { GameCover(game, size, only = only, wraps = wraps, told = told); PcGameMark(game) }
        return
    }
    val box = remember(game.key, game.meta.box, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.box(game) }
    if (box != null) {
        AsyncImage(rememberSizedRequest(box, tilePx(size)), if (told) game.title else nameOf(game), Modifier.fillMaxSize(), contentScale = scale)
    } else {
        Box(Modifier.fillMaxSize().tileGradient(SystemColors.of(game.platform.id)), contentAlignment = Alignment.Center) {
            Text(
                if (told) game.title else nameOf(game), Modifier.padding(size * 0.08f), color = Color.White, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = with(LocalDensity.current) { (size.value * 0.13f).coerceAtLeast(9f).dp.toSp() }),
                maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A folder Tandem draws (when the icon pack has no art for it): a full-bleed tile in the folder's colour with a
 * light, a folder tab peeking over a glassy pocket, and a 2x2 mosaic of what's inside. It lives a little: with more
 * than four things inside, one cell at a time cross-fades to the next thing, and now and then a soft sheen sweeps
 * across. Both hold still with Reduce motion, animations Off or battery saver, and while the screen isn't showing.
 * An empty folder shows its initial over empty slots, never a bare folder symbol.
 */
@Composable
fun FolderArt(art: TileArt.Folder, size: Dp) {
    val color = art.color
    val live = Flair.floating && rememberResumed() && size >= 40.dp
    val seed = ((color.hashCode() xor art.inside.size * 7919) and 0x7fffffff) % 1000 / 1000f
    // The sheen runs on the ambient clock's lively time (Ambient.kt), read only while drawing; it rests when idle.
    val sheening = rememberAmbient(live, livelyOnly = true)
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val w = this.size.width
            val h = this.size.height
            val base = Brush.linearGradient(
                listOf(lerp(color, Color.White, 0.2f), color, lerp(color, Color.Black, 0.36f)),
                start = Offset(0f, 0f), end = Offset(w * 0.75f, h),
            )
            val light = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.3f), Color.Transparent), center = Offset(w * 0.18f, h * 0.04f), radius = w * 0.85f)
            val tabColor = lerp(color, Color.White, 0.42f).copy(alpha = 0.6f)
            val pocketTop = h * 0.19f
            val pocket = Brush.verticalGradient(
                listOf(lerp(color, Color.White, 0.34f).copy(alpha = 0.5f), lerp(color, Color.White, 0.08f).copy(alpha = 0.26f)),
                startY = pocketTop, endY = h,
            )
            val rim = Color.White.copy(alpha = 0.42f)
            val pr = w * 0.13f
            onDrawWithContent {
                drawRect(base)
                drawRect(light)
                drawRoundRect(tabColor, Offset(w * 0.09f, h * 0.075f), Size(w * 0.4f, h * 0.2f), CornerRadius(w * 0.06f))
                drawRoundRect(pocket, Offset(w * 0.06f, pocketTop), Size(w * 0.88f, h * 0.75f), CornerRadius(pr))
                drawRoundRect(rim, Offset(w * 0.06f + pr * 0.6f, pocketTop), Size(w * 0.88f - pr * 1.2f, max(1f, h * 0.012f)), CornerRadius(h * 0.01f))
                drawContent()
                // The sheen: a soft diagonal band, crossing in the first fifth of each turn, then resting.
                if (sheening && Ambient.lively) {
                    val t = Ambient.loop(7000, seed, lively = true)
                    if (t < 0.2f) {
                        val x = -w * 0.6f + (w * 2.2f) * (t / 0.2f)
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                                start = Offset(x - w * 0.28f, 0f), end = Offset(x + w * 0.28f, h * 0.55f),
                            ),
                        )
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().padding(top = size * 0.26f, bottom = size * 0.1f, start = size * 0.12f, end = size * 0.12f), contentAlignment = Alignment.Center) {
            val cell = size * 0.3f
            val gap = size * 0.045f
            val shown = rememberMosaic(art.inside, live, seed)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (col in 0 until 2) {
                        val a = shown.getOrNull(row * 2 + col)
                        Box(
                            Modifier.size(cell).graphicsLayer {
                                shape = rounded(cell * 0.26f); clip = true
                                if (a != null && size >= 64.dp) shadowElevation = 3f * density
                            }.background(Color.White.copy(alpha = if (a != null) 0.2f else 0.13f)),
                        ) {
                            if (a != null) {
                                androidx.compose.animation.Crossfade(a, label = "folder-cell", animationSpec = Motion.timed(520)) { x -> TileArtView(x, cell) }
                            }
                        }
                    }
                }
            }
            if (art.inside.isEmpty() && art.letter != null) {
                // An empty folder shows its initial, so two empty folders never look the same.
                Text(
                    art.letter, color = Color.White, maxLines = 1,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = with(LocalDensity.current) { (size.value * 0.4f).dp.toSp() }, fontWeight = FontWeight.Black,
                        shadow = Shadow(lerp(color, Color.Black, 0.5f).copy(alpha = 0.5f), Offset(0f, with(LocalDensity.current) { (size * 0.02f).toPx() }), with(LocalDensity.current) { (size * 0.06f).toPx() }),
                    ),
                )
            }
        }
    }
}

/**
 * The four things a folder's mosaic shows. With more than four inside and [live], every few seconds one cell (in
 * turn) moves on to the next thing not already showing.
 */
@Composable
private fun rememberMosaic(inside: List<TileArt>, live: Boolean, seed: Float): List<TileArt> {
    val shown = remember(inside) { io.github.zahakj.tandem.data.mutableStateListOf<TileArt>().apply { addAll(inside.take(4)) } }
    if (live && inside.size > 4) {
        androidx.compose.runtime.LaunchedEffect(inside) {
            var next = 4
            var cell = 0
            kotlinx.coroutines.delay(1800L + (seed * 2400).toLong())
            while (true) {
                // Rests while Tandem is idle or something covers the grid (a cross-fade is 30 frames of drawing).
                androidx.compose.runtime.snapshotFlow { Ambient.lively && !Nav.overlayOpen && Layers.top == null }.first { it }
                var tries = 0
                while (inside[next % inside.size] in shown && tries < inside.size) { next++; tries++ }
                shown[cell] = inside[next % inside.size]
                next++
                cell = (cell + 1) % 4
                kotlinx.coroutines.delay(2800L)
            }
        }
    }
    return shown
}

/**
 * How an old icon (one picture, no layers) is made, read from a small copy of it: [inset] is the room round it on its
 * tile, as a share of the tile, and [rim] the one colour its edge has all the way round, if it has.
 */
internal class IconMake(val inset: Float, val rim: Int?, private val edge: Int? = null) {
    /** The ground a loose sign stands on, [own] being its own colour: that, or where the sign would sink into it, a deep or a pale one. */
    fun ground(own: Int): Int {
        fun part(c: Int, by: Int) = (c shr by) and 0xff
        val e = edge ?: return own
        if (listOf(16, 8, 0).sumOf { kotlin.math.abs(part(e, it) - part(own, it)) } > 130) return own
        val light = listOf(16, 8, 0).sumOf { part(own, it) } / 3 > 135
        val to = if (light) 0xFF1B2033.toInt() else 0xFFFFFFFF.toInt()
        val much = if (light) 0.76f else 0.86f
        fun mix(by: Int) = (part(own, by) + (part(to, by) - part(own, by)) * much).toInt()
        return android.graphics.Color.rgb(mix(16), mix(8), mix(0))
    }

    companion object {
        /** Whether a finished tile brings rounded corners of its own, another colour behind them: ours would leave slivers of that. */
        fun ownCorners(n: Int, pixel: (Int, Int) -> Int): Boolean {
            fun far(a: Int, b: Int) = listOf(16, 8, 0).sumOf { kotlin.math.abs(((a shr it) and 0xff) - ((b shr it) and 0xff)) }
            val o = n / 64; val i = n / 8
            val behind = listOf(pixel(o, o), pixel(n - 1 - o, o), pixel(o, n - 1 - o), pixel(n - 1 - o, n - 1 - o))
            val own = listOf(pixel(i, i), pixel(n - 1 - i, i), pixel(i, n - 1 - i), pixel(n - 1 - i, n - 1 - i))
            return behind.all { far(it, behind[0]) < 60 } && behind.indices.all { far(behind[it], own[it]) > 90 }
        }

        fun of(n: Int, pixel: (Int, Int) -> Int): IconMake {
            fun solid(p: Int) = (p ushr 24) >= 230
            val e = n / 16
            val corners = listOf(pixel(e, e), pixel(n - 1 - e, e), pixel(e, n - 1 - e), pixel(n - 1 - e, n - 1 - e))
            if (corners.all(::solid)) return IconMake(0f, corners[0])
            // From the middle of each side and each corner inwards to where the icon begins.
            val m = n / 2
            val rim = ArrayList<Int>()
            // The nearest the edge comes to the middle, straight and across: a round icon is as wide all the way round, a star isn't.
            var straight = m; var across = m
            for (dx in -1..1) for (dy in -1..1) if (dx != 0 || dy != 0) {
                for (k in m - 1 downTo 0) {
                    val p = pixel((m + dx * k).coerceIn(0, n - 1), (m + dy * k).coerceIn(0, n - 1))
                    if (solid(p)) {
                        val q = (k - n / 16).coerceAtLeast(0)
                        rim += pixel(m + dx * q, m + dy * q)
                        if (dx == 0 || dy == 0) straight = minOf(straight, k) else across = minOf(across, k)
                        break
                    }
                }
            }
            val r = rim.map { (it shr 16) and 0xff }; val g = rim.map { (it shr 8) and 0xff }; val b = rim.map { it and 0xff }
            fun even(l: List<Int>) = l.isNotEmpty() && l.max() - l.min() <= 22
            val one = rim.size == 8 && rim.all(::solid) && even(r) && even(g) && even(b) && straight >= m * 0.7f && across >= m * 0.45f
            return if (one) IconMake(0.02f, android.graphics.Color.rgb(r.average().toInt(), g.average().toInt(), b.average().toInt())) else IconMake(0.14f, null, android.graphics.Color.rgb(r.ifEmpty { listOf(128) }.average().toInt(), g.ifEmpty { listOf(128) }.average().toInt(), b.ifEmpty { listOf(128) }.average().toInt()))
        }
    }
}

/**
 * App icons drawn full-bleed at the size they're shown: adaptive icons fill the tile edge to edge (the way
 * launchers show them), older icons sit on a tile of their own main colour.
 */
/** A white plate behind an app's sign, made calm: a light tint of the sign's own colour. The sign, and any white inside it, stays. */
internal object IconPlate {
    private const val FROM = 205

    fun of(sign: Color?): Int {
        val c = sign ?: Color(0xFF55617F)
        val much = if (sign == null) 0.06f else 0.16f
        fun part(v: Float) = 1f - much * (1f - v)
        val top = maxOf(part(c.red), part(c.green), part(c.blue))
        fun out(v: Float) = (part(v) / top * 0.9f * 255).toInt()
        return android.graphics.Color.rgb(out(c.red), out(c.green), out(c.blue))
    }

    /** Whether [px] ([n] by [n]) is near white nearly all the way round. */
    fun white(px: IntArray, n: Int): Boolean {
        var yes = 0
        for (i in 0 until n) for (p in intArrayOf(px[i], px[(n - 1) * n + i], px[i * n], px[i * n + n - 1])) if (least(p) >= 236) yes++
        return yes >= n * 4 * 0.94f
    }

    /** Tints the white that reaches the edge, softly towards the sign's outline. */
    fun calm(px: IntArray, n: Int, plate: Int) {
        val seen = BooleanArray(px.size)
        val open = IntArray(px.size)
        var k = 0
        fun ask(i: Int) { if (!seen[i] && least(px[i]) > FROM) { seen[i] = true; open[k++] = i } }
        for (i in 0 until n) { ask(i); ask((n - 1) * n + i); ask(i * n); ask(i * n + n - 1) }
        while (k > 0) {
            val i = open[--k]
            val x = i % n; val y = i / n
            if (x > 0) ask(i - 1); if (x < n - 1) ask(i + 1); if (y > 0) ask(i - n); if (y < n - 1) ask(i + n)
            val p = px[i]
            val w = ((least(p) - FROM) / 40f).coerceAtMost(1f)
            fun part(by: Int): Int { val v = (p shr by) and 0xff; return (v * (1f - w * (1f - ((plate shr by) and 0xff) / 255f))).toInt() shl by }
            px[i] = (0xff shl 24) or part(16) or part(8) or part(0)
        }
    }

    private fun least(p: Int) = if ((p ushr 24) < 250) 0 else minOf((p shr 16) and 0xff, (p shr 8) and 0xff, p and 0xff)
}

object AppTileIcons {
    private val cache = LruCache<String, ImageBitmap>(80)

    fun cached(pkg: String, px: Int): ImageBitmap? = cache.get("$pkg@$px#${AppIconPacks.stamp}")

    /** Blocking; call off the main thread. */
    fun load(ctx: Context, pkg: String, px: Int): ImageBitmap? {
        val key = "$pkg@$px#${AppIconPacks.stamp}"
        cache.get(key)?.let { return it }
        // For drawing only: with the graphics chip once, not there and beside it.
        return draw(ctx, pkg, px)?.asAndroidBitmap()?.onGpu()?.asImageBitmap()?.also { cache.put(key, it) }
    }

    /** Blocking, and not kept: one large tile for the stage. */
    fun draw(ctx: Context, pkg: String, px: Int): ImageBitmap? {
        val d = AppIconPacks.icon(ctx, pkg) ?: return null
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (d is AdaptiveIconDrawable) {
            // The layers are 108 units with the visible 72 in the middle: draw them half as big again, centred.
            val inset = px / 4
            d.background?.let { it.setBounds(-inset, -inset, px + inset, px + inset); it.draw(c) }
            d.foreground?.let { it.setBounds(-inset, -inset, px + inset, px + inset); it.draw(c) }
        } else {
            val probe = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, 32, 32)
            d.draw(Canvas(probe))
            val make = IconMake.of(32) { x, y -> probe.getPixel(x, y) }
            // One that fills its square is a tile already; a round one becomes one by going on in its rim's colour; a
            // loose sign stands on a calm ground.
            c.drawColor(make.rim ?: make.ground(averageColor(probe)))
            probe.recycle()
            val pad = (px * make.inset).toInt()
            d.setBounds(pad, pad, px - pad, px - pad)
            d.draw(c)
        }
        if (IconMake.ownCorners(px) { x, y -> bmp.getPixel(x, y) }) {
            // A little larger, its corners are outside the tile's.
            val small = bmp.copy(Bitmap.Config.ARGB_8888, false)
            c.scale(1.08f, 1.08f, px / 2f, px / 2f)
            c.drawBitmap(small, 0f, 0f, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            small.recycle()
        }
        val all = IntArray(px * px).also { bmp.getPixels(it, 0, px, 0, 0, px, px) }
        if (IconPlate.white(all, px)) {
            IconPlate.calm(all, px, IconPlate.of(AppLooks.keyColor(bmp)))
            bmp.setPixels(all, 0, px, 0, 0, px, px)
        }
        return bmp.asImageBitmap()
    }

    /** The main colour of an icon (opaque pixels only), softened, for the tile behind an old-style icon. */
    private fun averageColor(b: Bitmap): Int {
        var r = 0L; var g = 0L; var bl = 0L; var n = 0L
        for (y in 0 until b.height) for (x in 0 until b.width) {
            val p = b.getPixel(x, y)
            if ((p ushr 24) < 200) continue
            r += (p shr 16) and 0xff; g += (p shr 8) and 0xff; bl += p and 0xff; n++
        }
        if (n == 0L) return 0xFF3A3F55.toInt()
        val c = Color((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
        // A thin light drawing (line icon packs) would vanish on a tile of its own colour: a dark tile instead.
        if (n * 3 < b.width * b.height && (c.red + c.green + c.blue) / 3f > 0.7f) return 0xFF2A2F45.toInt()
        // Not too dark and not too bright, so the icon stands out on it.
        val soft = if ((c.red + c.green + c.blue) / 3f > 0.75f) lerp(c, Color.Black, 0.18f) else lerp(c, Color.White, 0.12f)
        return android.graphics.Color.argb(255, (soft.red * 255).toInt(), (soft.green * 255).toInt(), (soft.blue * 255).toInt())
    }
}

@Composable
fun AppTileIcon(pkg: String, size: Dp) {
    val px = tilePx(size).coerceAtMost(384)
    val own = io.github.zahakj.tandem.data.AppPrefs.art(pkg)
    if (own != null) CustomAppArt(own, px, Modifier.fillMaxSize()) { DrawnAppTileIcon(pkg, px) } else DrawnAppTileIcon(pkg, px)
}

@Composable
private fun DrawnAppTileIcon(pkg: String, px: Int) {
    val ctx = LocalContext.current
    // Kept per app: produceState's value outlives a change of [pkg], so a reused tile (a list of notifications) kept
    // showing the app it showed before.
    val stamp = AppIconPacks.stamp
    val state = remember(pkg, px) { io.github.zahakj.tandem.data.mutableStateOf(AppTileIcons.cached(pkg, px)) }
    androidx.compose.runtime.LaunchedEffect(pkg, px, stamp) {
        if (state.value == null || AppTileIcons.cached(pkg, px) == null) state.value = withContext(Dispatchers.IO) { AppTileIcons.load(ctx, pkg, px) }
    }
    state.value?.let { Image(it, null, Modifier.fillMaxSize().appLight(), contentScale = ContentScale.Crop) }
}

/** An app's tile at any size, from its large picture ([AppLook.face]) once that is made. */
@Composable
internal fun LargeAppIcon(pkg: String, face: ImageBitmap?) {
    val own = io.github.zahakj.tandem.data.AppPrefs.art(pkg)
    val drawn: @Composable () -> Unit = { face?.let { Image(it, null, Modifier.fillMaxSize().appLight(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) } }
    if (own != null) CustomAppArt(own, AppLooks.FACE, Modifier.fillMaxSize(), drawn) else drawn()
}

/** The light every tile of the home has, over an app's icon: from the upper corner, a fine edge, and white a little dimmed. */
private fun Modifier.appLight(): Modifier = drawWithCache {
    val light = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.14f), 0.42f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.18f),
        start = Offset.Zero, end = Offset(size.width, size.height),
    )
    onDrawWithContent { drawContent(); drawRect(light) }
}

/** The picture the user chose for an app (Choose icon), cropped to fill; [fallback] when it can't be read. */
@Composable
fun CustomAppArt(path: String, px: Int, modifier: Modifier, fallback: @Composable () -> Unit) {
    var failed by remember(path) { io.github.zahakj.tandem.data.mutableStateOf(false) }
    if (failed) { fallback(); return }
    AsyncImage(rememberSizedRequest(java.io.File(path), px), null, modifier, contentScale = ContentScale.Crop, onError = { failed = true })
}
