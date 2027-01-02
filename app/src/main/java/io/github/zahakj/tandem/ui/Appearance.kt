package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Bindings
import io.github.zahakj.tandem.Command
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HintsAt
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.data.Ids
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.icons
import io.github.zahakj.tandem.data.withIcons
import io.github.zahakj.tandem.data.BatteryShow
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TileFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

internal fun updateLook(change: (Look) -> Look) = Store.updateSettings { it.copy(look = change(it.look)) }

/** The item after (or before, for [step] = -1) [current] in [list], wrapping around. */
private fun <T> stepIn(list: List<T>, current: T, step: Int): T {
    if (list.isEmpty()) return current
    val i = list.indexOf(current).let { if (it < 0) 0 else it }
    return list[((i + step) % list.size + list.size) % list.size]
}

/**
 * A row that picks one of [options] (id to label), showing them all (Choices.kt): a few short ones as a segmented
 * control on the row, where A steps on; more as the value, where A opens the picker. Left and Right move along the
 * options and stop at the ends. [look] draws one option as a miniature and [details] gives some a line: the
 * picker's cards show them; without a [preview] of its own the side panel plays every option in turn
 * ([ChoiceShowcase]). With one option there is nothing to pick: the row says it, with [alone] (or the help) beside it.
 */
internal fun choice(
    label: String, icon: Glyph, color: Color, help: String? = null,
    options: List<Pair<String, String>>, current: String,
    preview: (@Composable () -> Unit)? = null,
    look: (@Composable (String) -> Unit)? = null,
    details: Map<String, String>? = null,
    extra: Pair<String, () -> Unit>? = null,
    adjust: ((String) -> Adjustable?)? = null,
    art: (@Composable (String, Color) -> Unit)? = null,
    en: String = label,
    alone: String? = help,
    set: (String) -> Unit,
): SettingRow {
    if (options.size == 1 && extra == null) return SettingRow(label, options[0].second, color, icon, alone, preview = preview, en = en, fixed = true) { Sounds.error() }
    val ids = options.map { it.first }
    val at = ids.indexOf(current).coerceAtLeast(0)
    fun move(d: Int) { ids.getOrNull(at + d)?.let(set) }
    lateinit var row: SettingRow
    row = SettingRow(
        label, options.firstOrNull { it.first == current }?.second ?: options.first().second, color, icon, help,
        onLeft = { move(-1) }, onRight = { move(1) },
        preview = preview ?: look?.let { l -> { ChoiceShowcase(options, current, color) { l(it) } } },
        options = options, selected = current, pick = set, optionLook = look, optionArt = art, optionDetails = details, pickerExtra = extra, adjust = adjust, en = en,
        onClick = { if (row.picker) ChoicePicker.open(row) else set(stepIn(ids, current, 1)) },
    )
    return row
}

/**
 * The steps of a number row: from [min] up in [step]s, and [max] itself when the last step falls short of it. Plain
 * arithmetic, so a test can walk every dial from end to end (DialTest).
 */
internal class Dial(val min: Float, val max: Float, val step: Float) {
    private val whole: Int = Math.floor(((max - min) / step + 0.001f).toDouble()).toInt().coerceAtLeast(0)
    private val tail: Boolean = min + whole * step < max - step * 0.01f

    /** How many values the dial has. */
    val count: Int = whole + 1 + if (tail) 1 else 0

    /** The value of step [i]: never a float sum's leftovers (0.30000001), always the same number for the same step. */
    fun value(i: Int): Float {
        val at = i.coerceIn(0, count - 1)
        if (tail && at == count - 1) return max
        return Math.round((min + at * step) * 10000f) / 10000f
    }

    private fun place(v: Float): Float = if (tail && v >= max - step * 0.01f) (count - 1).toFloat() else ((v - min) / step).coerceIn(0f, whole.toFloat())

    /** The step nearest [v], for drawing it. */
    fun at(v: Float): Int = Math.round(place(v)).coerceIn(0, count - 1)

    /**
     * The step [d] (-1 or 1) on from [v], or -1 below the first and [count] past the last. A value between two steps
     * (an imported look's) lands on the next real one that way, not one beyond it.
     */
    fun next(v: Float, d: Int): Int {
        val e = place(v)
        val near = Math.round(e)
        val on = Math.abs(e - near) < 0.02f
        return when {
            on -> near + d
            d > 0 -> Math.ceil(e.toDouble()).toInt()
            else -> Math.floor(e.toDouble()).toInt()
        }
    }

    /**
     * What a press makes of [value] (null: the theme decides, the step below the first when [nullable]): the new
     * value in [to], or [moved] false at an end that doesn't go round ([wrap]).
     */
    class Move(val moved: Boolean, val to: Float?)

    fun move(value: Float?, nullable: Boolean, d: Int, wrap: Boolean): Move {
        if (value == null) return when {
            d > 0 -> Move(true, value(0))
            wrap -> Move(true, max)
            else -> Move(false, null)
        }
        val n = next(value, d)
        return when {
            n < 0 -> if (nullable) Move(true, null) else if (wrap) Move(true, value(count - 1)) else Move(false, value)
            n >= count -> if (!wrap) Move(false, value) else Move(true, if (nullable) null else value(0))
            else -> Move(true, value(n))
        }
    }
}

/** Each number row's ladder, by its English label: how many steps it has and the one it is on (the Studio draws them). */
internal object Dials {
    class Steps(val count: Int, val at: Int)

    val of = HashMap<String, Steps>()
}

/** Each switch's picture, by its English label: what it looks like off and on (the Studio shows the one it is on). */
internal object Pictures {
    val toggles = HashMap<String, @Composable (Boolean) -> Unit>()
}

/** A row for a number. `null` means "the theme decides", shown as [themeLabel] and reachable by stepping below [min]. */
internal fun number(
    label: String, icon: Glyph, color: Color, help: String,
    value: Float?, min: Float, max: Float, step: Float, format: (Float) -> String,
    themeValue: Float? = null,
    preview: (@Composable () -> Unit)? = null,
    en: String = label,
    set: (Float?) -> Unit,
): SettingRow {
    val nullable = themeValue != null
    val dial = Dial(min, max, step)
    // Left/right stop at the ends (and step onto "Theme" below the minimum); A keeps going round.
    fun move(d: Int, wrap: Boolean) {
        val m = dial.move(value, nullable, d, wrap)
        if (m.moved) set(m.to)
    }
    val shown = format(value ?: themeValue ?: min)
    val at = ((value ?: themeValue ?: min) - min) / (max - min).coerceAtLeast(0.0001f)
    // "Theme" is the first rung of a ladder that has it.
    val lead = if (nullable) 1 else 0
    Dials.of[en] = Dials.Steps(dial.count + lead, if (value == null && nullable) 0 else dial.at(value ?: min) + lead)
    return SettingRow(
        label, shown, color, icon, help,
        onLeft = { move(-1, wrap = false) }, onRight = { move(1, wrap = false) }, preview = preview, onClick = { move(1, wrap = true) },
        slider = at.coerceIn(0f, 1f), themed = if (nullable) value == null else null, en = en,
    )
}

/**
 * A switch. [look] draws the setting's effect Off and On: without a [preview] of its own, the side panel plays the
 * two in turn ([ToggleShowcase]), and switching shows the new look at once.
 */
internal fun toggle(
    label: String, icon: Glyph, color: Color, help: String? = null, on: Boolean,
    preview: (@Composable () -> Unit)? = null,
    look: (@Composable (Boolean) -> Unit)? = null,
    en: String = label,
    set: (Boolean) -> Unit,
): SettingRow {
    if (look != null) Pictures.toggles[en] = look
    return toggleRow(label, icon, color, help, on, preview, look, en, set)
}

private fun toggleRow(
    label: String, icon: Glyph, color: Color, help: String?, on: Boolean,
    preview: (@Composable () -> Unit)?, look: (@Composable (Boolean) -> Unit)?, en: String, set: (Boolean) -> Unit,
) = SettingRow(
    label, onOff(on), color, icon, help, toggle = on,
    preview = preview ?: look?.let { l -> { ToggleShowcase(on, color) { l(it) } } },
    en = en,
    onClick = { set(!on) },
)

internal fun pct(v: Float) = Tx.s(R.string.common_percent, Math.round(v * 100))

/** Where hints can stand; with one screen they are there or not. */
private fun hintPlaces(): List<Pair<String, String>> =
    if (ScreenRoles.alone) listOf(HintsAt.TOP to Tx.s(R.string.tools_shown), HintsAt.OFF to Tx.s(R.string.common_off))
    else listOf(HintsAt.TOP to Tx.s(R.string.library_top_screen), HintsAt.BOTTOM to Tx.s(R.string.library_bottom_screen), HintsAt.OFF to Tx.s(R.string.common_off))

private fun hintPlace(at: String): String = if (ScreenRoles.alone && at != HintsAt.OFF) HintsAt.TOP else at

/** What a new setup looks like (Look's defaults and the one-row view it gets), keeping [old]'s buttons, screens, sounds and music. */
internal fun resetLook(old: Look): Look = Look().copy(
    oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE, capturePile = true, wrapNew = true,
    prompts = old.prompts, hintStyle = old.hintStyle, hintsAt = old.hintsAt, zoomHintAt = old.zoomHintAt, cornerHints = old.cornerHints, swapAB = old.swapAB, swapXY = old.swapXY, xButton = old.xButton,
    singleScreen = old.singleScreen, swapScreens = old.swapScreens,
    sounds = old.sounds, soundVolume = old.soundVolume, soundPack = old.soundPack, soundFiles = old.soundFiles,
    music = old.music, musicVolume = old.musicVolume, myMusic = old.myMusic, soundtrack = old.soundtrack, soundtrackPicked = old.soundtrackPicked, musicShuffle = old.musicShuffle, placeMusic = old.placeMusic,
    pipVoice = old.pipVoice, packParts = old.packParts,
)

/** The icon grid home's settings (the "grid" layout). */
private fun iconGridSettingRows(look: Look): List<SettingRow> {
    val preview: @Composable () -> Unit = { LayoutPreview("grid", Modifier.fillMaxWidth().aspectRatio(1.6f)) }
    /** The grid with one setting changed, filling a showcase frame or a picker card. */
    val grid: @Composable (Look) -> Unit = { l ->
        LayoutPreview("grid", Modifier.fillMaxSize(), rounded = false, look = l, focusLabel = io.github.zahakj.tandem.data.ExtrasStore.settings.focusLabels)
    }
    return listOfNotNull(
        // The scale L1 / R1 step along: rows of icons, or columns where the grid goes up and down (GridScale).
        choice(
            Tx.s(R.string.look_grid_icon_size), Glyph.Grid, Palette.Sky, Tx.s(R.string.look_grid_icon_size_help),
            GridScale.options(RestedLook.counted(look)),
            GridScale.now(RestedLook.counted(look)).toString(),
            look = { v -> grid(GridScale.with(look, v.toInt())) },
            en = "Icon size",
        ) { v -> updateLook { GridScale.with(it, v.toInt()) } }
            .copy(keywords = "bigger smaller zoom columns across rows of icons ${Tx.s(R.string.look_grid_icon_size_words)}"),
        choice(
            Tx.s(R.string.look_grid_scrolling), Glyph.Motion, Palette.Sky, Tx.s(R.string.look_grid_scrolling_help),
            listOf(
                "horizontal" to Tx.s(R.string.look_grid_scrolling_sideways), "paged" to Tx.s(R.string.look_grid_scrolling_pages),
                "vertical" to Tx.s(R.string.look_grid_scrolling_vertical),
            ),
            look.gridScroll,
            look = { v -> grid(look.copy(gridScroll = v)) },
            en = "Scrolling",
        ) { v -> updateLook { it.copy(gridScroll = v) } },
        // Corners from sharp to round: a slider with a name for each step, and real tiles in the side panel that ease to
        // each new shape (a tile can keep its own corners: Y › Edit › Look).
        number(
            Tx.s(R.string.look_grid_roundness), Glyph.Corners, Palette.Sky, Tx.s(R.string.look_grid_roundness_help),
            look.gridRoundness, 0f, 0.5f, 0.05f, { cornerName(it) },
            // On a stage, the home's own tiles on its wallpaper, as round as this makes them.
            preview = { if (LocalStage.current) RoundTiles(look) else CornerPreview(look.gridRoundness, Modifier.fillMaxWidth().aspectRatio(1.6f)) }, en = "Icon roundness",
        ) { v -> updateLook { it.copy(gridRoundness = v ?: 0.2f) } },
        choice(
            Tx.s(R.string.look_tile_frame), Glyph.Highlight, Palette.Sky, Tx.s(R.string.look_tile_frame_help),
            listOf(
                TileFrame.NONE to Tx.s(R.string.look_tile_frame_none), TileFrame.THIN to Tx.s(R.string.look_tile_frame_thin),
                TileFrame.THICK to Tx.s(R.string.look_tile_frame_thick),
            ),
            TileFrame.of(look.tileFrame),
            look = { v -> TileFrameScene(v, look.gridRoundness) },
            en = "Icon frame",
        ) { v -> updateLook { it.copy(tileFrame = v) } }.copy(keywords = "border edge outline thick thin colored"),
        choice(
            Tx.s(R.string.look_game_counts), Glyph.Dots9, Palette.Sky, Tx.s(R.string.look_game_counts_help),
            listOf(
                GameCounts.OFF to Tx.s(R.string.common_off), GameCounts.SMART to Tx.s(R.string.look_game_counts_smart),
                GameCounts.ALL to Tx.s(R.string.look_game_counts_all),
            ),
            GameCounts.of(look.gameCounts),
            look = { v -> GameCountsScene(v) },
            en = "Game counts",
        ) { v -> updateLook { it.copy(gameCounts = v) } }.copy(keywords = "number badge corner folder system smart how many"),
        // Only with a tile that wears a GIF: without one there is nothing it would change (search says how to get one).
        if (!AnimatedArt.anyTile()) null else choice(
            Tx.s(R.string.look_grid_animated), Glyph.Image, Palette.Sky, Tx.s(R.string.look_grid_animated_help),
            listOf(
                AnimatedArt.ALWAYS to Tx.s(R.string.look_grid_animated_always), AnimatedArt.FOCUSED to Tx.s(R.string.look_grid_animated_focused),
                AnimatedArt.OFF to Tx.s(R.string.look_grid_animated_off),
            ),
            io.github.zahakj.tandem.data.ExtrasStore.settings.animatedArt,
            look = { v -> AnimatedIconsScene(v) },
            en = "Animated icons",
        ) { v -> io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(animatedArt = v) } }.copy(keywords = "gif animated moving webp icons play"),
        number(
            Tx.s(R.string.look_grid_gap), Glyph.Grid, Palette.Sky, Tx.s(R.string.look_grid_gap_help),
            look.gridGap, 0.1f, 0.5f, 0.04f, ::pct, preview = preview, en = "Space between icons",
        ) { v -> updateLook { it.copy(gridGap = v ?: 0.26f) } },
        number(
            Tx.s(R.string.look_grid_hero_split), Glyph.Screens, Palette.Sky, Tx.s(R.string.look_grid_hero_split_help),
            look.gridHeroSplit, 0f, 0.5f, 0.05f, { if (it <= 0f) Tx.s(R.string.look_grid_hero_split_none) else pct(it) }, preview = { HeroSplitScene(look.gridHeroSplit) },
            en = "Hero split",
        ) { v -> updateLook { it.copy(gridHeroSplit = v ?: 0f) } },
        choice(
            Tx.s(R.string.look_grid_other_screen), Glyph.Screens, Palette.Sky, Tx.s(R.string.look_grid_other_screen_help),
            listOf("spotlight" to Tx.s(R.string.look_grid_other_screen_spotlight), BigPicture.ID to Tx.s(R.string.look_grid_other_screen_picture), "classic" to Tx.s(R.string.look_grid_other_screen_classic)), look.gridDetails,
            look = { v -> OtherScreenScene(v) },
            en = "Other screen",
        ) { v -> updateLook { it.copy(gridDetails = v) } },
        choice(
            Tx.s(R.string.look_grid_folders), Glyph.Folder, Palette.Sky, Tx.s(R.string.look_grid_folders_help),
            listOf("popup" to Tx.s(R.string.look_home_open_folders_popup), "fullscreen" to Tx.s(R.string.look_home_open_folders_fullscreen)), look.gridFolders,
            look = { v -> FolderScene(v) },
            en = "Folders open",
        ) { v -> updateLook { it.copy(gridFolders = v) } },
        choice(
            Tx.s(R.string.look_grid_x_button), Glyph.Swap, Palette.Sky, Tx.s(R.string.look_grid_x_button_help),
            listOf(
                "swap-grid" to Tx.s(R.string.look_grid_x_button_swap_grid), "swap" to Tx.s(R.string.look_grid_x_button_swap),
                "search" to Tx.s(R.string.look_grid_x_button_search),
            ),
            look.xButton,
            en = "X button",
        ) { v -> updateLook { it.copy(xButton = v) } },
        choice(
            Tx.s(R.string.look_grid_swap_animation), Glyph.Swap, Palette.Sky, Tx.s(R.string.look_grid_swap_animation_help),
            listOf(
                "scatter" to Tx.s(R.string.look_swap_scatter), "push" to Tx.s(R.string.look_swap_push), "flip" to Tx.s(R.string.look_swap_flip),
                "depth" to Tx.s(R.string.look_swap_depth), "fade" to Tx.s(R.string.look_swap_fade), "instant" to Tx.s(R.string.look_swap_instant),
            ),
            look.swapStyle,
            look = { v -> SwapScene(v) },
            en = "Swap animation",
        ) { v -> updateLook { it.copy(swapStyle = v) } },
    )
}

/** A corner rounding (a share of the side, 0 … 0.5) as a word and its amount: "Rounded · 20%". */
internal fun cornerName(v: Float): String {
    val word = cornerWord(v) ?: return pct(v)
    return listOf(Tx.s(word), pct(v)).joinParts()
}

/** The word a rounding has, on the one step that owns it; the steps between have their number alone, so no two read alike. */
internal fun cornerWord(v: Float): Int? = when (Math.round(v * 100)) {
    0 -> R.string.look_grid_corner_sharp
    5 -> R.string.look_grid_corner_crisp
    10 -> R.string.look_grid_corner_soft
    20 -> R.string.look_grid_corner_rounded
    30 -> R.string.look_grid_corner_round
    40 -> R.string.look_grid_corner_pebble
    50 -> R.string.look_grid_corner_circle
    else -> null
}

/** Three of the home's systems as the icon grid has them now, large. */
@Composable
private fun RoundTiles(look: Look) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) {
        val tile = minOf(maxHeight * 0.66f, (maxWidth - 64.dp) / 3.4f, 150.dp).coerceAtLeast(24.dp)
        ThemeMiniature(look, Modifier.fillMaxSize(), tile = tile)
    }
}

/**
 * Icon roundness, live: a few tiles in the theme's colours (the middle one ringed, as the highlight draws it) whose
 * corners ease to each new value as Left and Right step it, with the name of the shape under them.
 */
@Composable
private fun CornerPreview(value: Float, modifier: Modifier) {
    val share by androidx.compose.animation.core.animateFloatAsState(value.coerceIn(0f, 0.5f), Motion.focus(), label = "corner-preview")
    val t = Themes.live
    val colors = listOf(t.mint, t.accent, t.peach)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val gap = size.width * 0.06f
            val tw = minOf((size.width - gap * 4) / 3f, size.height * 0.8f)
            val left = (size.width - (tw * 3 + gap * 2)) / 2f
            val top = (size.height - tw) / 2f
            for (i in 0 until 3) {
                val x = left + i * (tw + gap)
                val c = colors[i]
                val r = CornerRadius(tw * share)
                drawRoundRect(
                    Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(c, Color.White, 0.18f), c, androidx.compose.ui.graphics.lerp(c, Color.Black, 0.25f)), Offset(x, top), Offset(x + tw, top + tw)),
                    Offset(x, top), Size(tw, tw), r,
                )
                if (i == 1) {
                    val o = tw * 0.06f
                    drawRoundRect(t.text, Offset(x - o, top - o), Size(tw + o * 2, tw + o * 2), CornerRadius(r.x + o), style = Stroke(tw * 0.025f))
                }
            }
        }
        Text(cornerName(value), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
    }
}

/**
 * Every appearance section, as the old Appearance screen listed them. The Studio's parts (StudioPlan.kt) and Settings › Two
 * screens, Controls and Sound pick their groups out of these by title and label (see SettingsCatalog.kt); a row
 * added here that no page picks still shows, under "Not placed" on Play & system (SettingsPlanTest catches it first).
 */
@Composable
fun appearanceSections(): List<SettingSection> {
    val ctx = LocalContext.current
    val activity = ctx as? MainActivity
    val look = RestedLook.look
    val settings = Store.settings
    val bindings = ControllerStore.live
    val rebound = Bindings.changed(bindings)
    val base = Themes.byId(look.theme) ?: BuiltInThemes.PastelNight
    // Read in the background (Facts), never while composing: Settings opens without touching the disk.
    Facts.ensure(ctx)
    val wallFiles = Facts.wallpapers
    val trackCount = Facts.musicTracks

    val wallOptions = buildList {
        add("theme" to Tx.s(R.string.look_wall_theme))
        BackdropStyle.entries.forEach { add(it.id to it.label) }
        add("hero" to Tx.s(R.string.look_wall_hero))
        wallFiles.forEach { add("file:${it.path}" to it.name) }
    }
    val accentOptions = listOf("" to Tx.s(R.string.look_accent_theme)) + AccentSwatches.map { it.second.toHex() to Tx.s(it.first) } +
        (look.accent?.takeIf { a -> AccentSwatches.none { it.second.toHex() == a } }?.let { listOf(it to "\u200E$it") } ?: emptyList())

    return listOf(
        SettingSection(Tx.s(R.string.look_group_colour), en = "Color & highlight", rows = listOf(
            choice(
                Tx.s(R.string.look_accent), Glyph.Sparkle, Palette.Accent, Tx.s(R.string.look_accent_help),
                accentOptions, look.accent ?: "",
                preview = { AccentPreview() },
                look = { id -> AccentScene(Themes.resolve(look.copy(accent = id.ifEmpty { null })).accent) },
                // Any other colour: the picker, with the look in each colour tried. Kept, it goes where a swatch
                // goes (a draft in Make it yours, like every option there).
                extra = Tx.s(R.string.look_colour_custom) to {
                    ColourPicker.open(
                        // From the colour that is on, not the last swatch passed on the way here.
                        Tx.s(R.string.look_accent), Themes.resolve(Studio.lookHeld ?: look).accent,
                        preview = { c -> Box(Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(10.dp))) { AccentScene(Themes.resolve(look.copy(accent = c.toHex())).accent) } },
                    ) { c -> updateLook { it.copy(accent = c.toHex(), highlightColor = "accent") } }
                },
                en = "Accent color",
            ) { id ->
                if (id.isEmpty()) updateLook { it.copy(accent = null, highlightColor = "item") }
                else updateLook { it.copy(accent = id, highlightColor = "accent") }
            },
            choice(
                Tx.s(R.string.look_highlight), Glyph.Highlight, Palette.Lavender, Tx.s(R.string.look_highlight_help),
                listOf("" to Tx.s(R.string.look_theme_decides, base.highlight.label)) + HighlightStyle.entries.map { it.id to it.label }, look.highlight ?: "",
                look = { v -> HighlightScene(HighlightStyle.of(v) ?: base.highlight) },
                en = "Highlight style",
            ) { v -> updateLook { it.copy(highlight = v.ifEmpty { null }, gridHighlight = true) } },
            choice(
                Tx.s(R.string.look_surface), Glyph.Layers, Palette.Sky, Tx.s(R.string.look_surface_help),
                listOf("" to Tx.s(R.string.look_theme_decides, base.material.label)) + SurfaceMaterial.entries.map { it.id to it.label }, look.material ?: "",
                look = { v -> SurfaceScene(SurfaceMaterial.of(v) ?: base.material) },
                en = "Surface",
            ) { v -> updateLook { it.copy(material = v.ifEmpty { null }) } },
        )),
        SettingSection(Tx.s(R.string.look_group_icons), en = "System icons", rows = listOfNotNull(
            IconArt.row(look, base), IconArt.tiles(look, base), IconArt.drawings(look, base),
        )),
        SettingSection(Tx.s(R.string.look_group_app_icons), en = "App icons", rows = listOfNotNull(
            choice(
                Tx.s(R.string.look_app_icon_pack), Glyph.Grid, Palette.Mint, Tx.s(R.string.look_app_icon_pack_help),
                listOf("" to Tx.s(R.string.look_app_icon_pack_none)) + Facts.iconPacks +
                    (look.appIconPack?.takeIf { p -> Facts.iconPacks.none { it.first == p } }?.let { listOf(it to it) } ?: emptyList()),
                look.appIconPack ?: "",
                preview = { AppIconsPreview() },
                details = mapOf("" to Tx.s(R.string.look_app_icon_pack_none_detail)),
                en = "Icon pack", alone = Tx.s(R.string.look_app_icon_pack_none_detail),
            ) { v ->
                updateLook { it.copy(appIconPack = v.ifEmpty { null }) }
                inBackground({ io.github.zahakj.tandem.AndroidApps.refreshIcons(ctx) })
            },
            toggle(
                Tx.s(R.string.look_app_icon_fit), Glyph.Layers, Palette.Mint, Tx.s(R.string.look_app_icon_fit_help),
                look.appIconMask,
                preview = { AppIconsPreview() },
                en = "Fit other apps",
            ) { on ->
                updateLook { it.copy(appIconMask = on) }
                inBackground({ io.github.zahakj.tandem.AndroidApps.refreshIcons(ctx) })
            }.takeIf { look.appIconPack != null },
        )),
        SettingSection(Tx.s(R.string.look_group_motion), en = "Motion", rows = listOf(
            choice(
                Tx.s(R.string.look_animation), Glyph.Motion, Palette.Mint, Tx.s(R.string.look_animation_help),
                listOf("" to Tx.s(R.string.look_theme_decides, base.animation.label)) + AnimationStyle.entries.map { it.id to it.label }, look.motion ?: "",
                look = { v -> MotionStyleScene(AnimationStyle.of(v) ?: base.animation) },
                en = "Animation style",
            ) { v -> updateLook { it.copy(motion = v.ifEmpty { null }) } },
            toggle(
                Tx.s(R.string.look_reduce_motion), Glyph.Motion, Palette.Mint, Tx.s(R.string.look_reduce_motion_help),
                settings.reduceMotion,
                look = { on -> StillnessScene(on) },
                en = "Reduce motion",
            ) { on -> Store.updateSettings { it.copy(reduceMotion = on) } },
            toggle(
                Tx.s(R.string.look_travel), Glyph.Highlight, Palette.Mint, Tx.s(R.string.look_travel_help),
                look.highlightTravel,
                look = { on -> TravelScene(on) },
                en = "Traveling highlight",
            ) { on -> updateLook { it.copy(highlightTravel = on) } }.copy(keywords = "highlight ring cursor focus travel glide spring slide move lift icon grid"),
        )),
        SettingSection(Tx.s(R.string.look_group_wallpaper), en = "Wallpaper", rows = listOf(
            choice(
                Tx.s(ScreenRoles.words(R.string.look_wall_top, R.string.look_group_wallpaper)), Glyph.Image, Palette.Peach, Tx.s(ScreenRoles.words(R.string.look_wall_top_help, R.string.look_wall_one_help)),
                wallOptions, look.wallTop.takeIf { w -> wallOptions.any { it.first == w } } ?: "theme", // tx-ok: an option id
                preview = { WallpaperPreview(look.wallTop, ScreenSlot.Top) },
                look = { v -> WallpaperArt(v, ScreenSlot.Top, moving = false) },
                extra = Tx.s(R.string.look_wall_own) to { pickWallpaper(ctx, ScreenSlot.Top) },
                adjust = { v -> adjustableWall(ScreenSlot.Top, v) },
                en = "Top screen",
            ) { v -> updateLook { it.copy(wallTop = v) } },
            choice(
                Tx.s(R.string.look_wall_bottom), Glyph.Image, Palette.Peach, Tx.s(R.string.look_wall_bottom_help),
                wallOptions, look.wallBottom.takeIf { w -> wallOptions.any { it.first == w } } ?: "theme", // tx-ok: an option id
                preview = { WallpaperPreview(look.wallBottom, ScreenSlot.Bottom) },
                look = { v -> WallpaperArt(v, ScreenSlot.Bottom, moving = false) },
                extra = Tx.s(R.string.look_wall_own) to { pickWallpaper(ctx, ScreenSlot.Bottom) },
                adjust = { v -> adjustableWall(ScreenSlot.Bottom, v) },
                en = "Bottom screen",
            ) { v -> updateLook { it.copy(wallBottom = v) } },
            number(
                Tx.s(R.string.look_wall_dim), Glyph.Image, Palette.Peach, Tx.s(R.string.look_wall_dim_help),
                look.wallDim, 0f, 0.8f, 0.05f, ::pct,
                preview = { Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(16.dp))) { DimScene(look.wallDim) } },
                en = "Picture dimming",
            ) { v -> updateLook { it.copy(wallDim = v ?: 0.35f) } },
        )),
        SettingSection(Tx.s(R.string.look_group_layout), en = "Layout", rows = listOfNotNull(
            choice(
                Tx.s(R.string.look_games_view), Glyph.Grid, Palette.Butter, Tx.s(if (look.homeLayout == "grid") R.string.look_games_view_help_grid else R.string.look_games_view_help),
                GameViews, look.openView,
                look = { v -> LayoutPreview("view-$v", Modifier.fillMaxSize(), rounded = false) },
                en = "Games view",
            ) { v -> updateLook { it.withView(v) } },
            choice(
                Tx.s(R.string.look_world_start), Glyph.Home, Palette.Butter, Tx.s(R.string.look_world_start_help),
                listOf(
                    WorldStart.RECENT to Tx.s(R.string.look_world_start_recent),
                    WorldStart.ALL to Tx.s(R.string.look_world_start_all),
                    WorldStart.LAST to Tx.s(R.string.look_world_start_last),
                ),
                look.worldStart,
                look = { v -> GridPreview(start = v) },
                en = "Systems open on",
            ) { v -> updateLook { it.copy(worldStart = v) } },
            choice(
                Tx.s(R.string.look_console_recent), Glyph.History, Palette.Butter, Tx.s(R.string.look_console_recent_help),
                listOf("0" to Tx.s(R.string.look_console_recent_all)) + listOf(8, 20, 50).map { "$it" to Tx.p(R.plurals.home_games_count, it) },
                look.consoleRecent.toString(),
                look = { v -> ContinueRowScene(v.toIntOrNull() ?: 0) },
                en = "Continue row",
            ) { v -> updateLook { it.copy(consoleRecent = v.toIntOrNull() ?: 0) } }.copy(keywords = "console continue recent row last played games count limit"),
            choice(
                Tx.s(R.string.look_games_grid_size), Glyph.Grid, Palette.Butter, Tx.s(R.string.look_games_grid_size_help),
                Grid.sizes, look.gridSize,
                look = { v -> GridPreview(size = v) },
                en = "Grid size",
            ) { v -> updateLook { it.copy(gridSize = v) } },
            choice(
                Tx.s(R.string.look_games_card_shape), Glyph.Corners, Palette.Butter, Tx.s(R.string.look_games_card_shape_help),
                Grid.shapes, look.cardShape,
                look = { v -> GridPreview(shape = v) },
                en = "Card shape",
            ) { v -> updateLook { it.copy(cardShape = v) } },
            choice(
                Tx.s(R.string.look_games_shelf_look), Glyph.Layers, Palette.Butter, Tx.s(R.string.look_games_shelf_look_help),
                ShelfLooks.choices, ShelfLooks.current(),
                look = { v -> LayoutPreview("view-shelf", Modifier.fillMaxSize(), rounded = false, look = look.copy(shelfLook = v)) },
                en = "Shelf look",
            ) { v -> updateLook { it.copy(shelfLook = v) } },
            choice(
                Tx.s(R.string.look_home_system_tiles), Glyph.Highlight, Palette.Butter, Tx.s(R.string.look_home_system_tiles_help),
                Grid.tileStyles, look.systemTiles,
                look = { v -> SystemTilesScene(v) },
                en = "System tiles",
            ) { v -> updateLook { it.copy(systemTiles = v) } },
            toggle(
                Tx.s(R.string.look_games_titles), Glyph.Text, Palette.Butter, Tx.s(R.string.look_games_titles_help), Titles.gameTitlesShown(look.homeLayout == "grid"),
                look = { on -> GridPreview(titles = on) },
                en = "Game titles",
            ) { on -> Titles.setGameTitles(on) },
            toggle(
                Tx.s(R.string.look_games_keep_ratio), Glyph.Image, Palette.Butter, Tx.s(R.string.look_games_keep_ratio_help), settings.keepCoverRatio,
                look = { on -> GridPreview(whole = on) },
                en = "Keep cover proportions",
            ) { on -> Store.updateSettings { it.copy(keepCoverRatio = on) } },
            // Which rows show and in what order: arranged on the home itself (RowPicker).
            SettingRow(
                Tx.s(R.string.look_home_rows), io.github.zahakj.tandem.data.HomeRows.shown(look).joinToString(" · ") { OwnRows.title(it) },
                Palette.Butter, Glyph.Rows, Tx.s(R.string.look_home_rows_help),
                preview = { HomeRowsScene(io.github.zahakj.tandem.data.HomeRows.shown(look)) },
                opens = true, keywords = "order hide shelves tabs continue systems collections status backlog recently added rule own", en = RowPicker.ROW,
            ) { Studio.show(spot = "tiles", knob = RowPicker.ROW) },
            choice(
                Tx.s(R.string.look_home_open_folders), Glyph.Folder, Palette.Butter, Tx.s(R.string.look_home_open_folders_help),
                listOf(
                    "page" to Tx.s(R.string.look_home_open_folders_page), "fullscreen" to Tx.s(R.string.look_home_open_folders_fullscreen),
                    "popup" to Tx.s(R.string.look_home_open_folders_popup),
                ),
                when { look.folderPopup -> "popup"; look.fullscreenFolders -> "fullscreen"; else -> "page" },
                look = { v -> FolderScene(v) },
                en = "Open folders",
            ) { v -> updateLook { it.copy(folderPopup = v == "popup", fullscreenFolders = v == "fullscreen") } },
            toggle(
                Tx.s(R.string.look_home_now_playing), Glyph.Gamepad, Palette.Butter, Tx.s(R.string.look_home_now_playing_help), look.nowPlaying,
                look = { on -> NowPlayingScene(on) },
                en = "Now playing",
            ) { on -> updateLook { it.copy(nowPlaying = on) } },
        )),
        SettingSection(Tx.s(R.string.look_group_icon_grid), iconGridSettingRows(look) + oneRowSettingRows(look), en = "Icon grid"),
        SettingSection(Tx.s(R.string.look_group_dock), en = "Dock", rows = listOfNotNull(
            toggle(
                Tx.s(R.string.look_dock_apps), Glyph.Grid, Palette.Lavender, Tx.s(R.string.look_dock_apps_help),
                io.github.zahakj.tandem.data.HomeStore.settings.showDock,
                look = { on -> DockScene(on, look.dockStyle, look.dockTop, look.dockAutoHide, look.dockBackground) },
                en = "Apps dock",
            ) { on -> io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(showDock = on) } },
            choice(
                Tx.s(R.string.look_dock_style), Glyph.Layers, Palette.Lavender, Tx.s(R.string.look_dock_style_help),
                // The Library keeps its dock at the end of its list, full width: a shelf is the bar there.
                // One choice for the bar and what lies behind it. A shelf with nothing behind it is only listed while it
                // is the one in use (a look made before the two were one choice keeps its dock).
                DockLooks.all(look).filter { look.homeLayout != "list" || !it.first.startsWith("shelf") || look.dockStyle == "shelf" }, DockLooks.of(look),
                look = { v -> DockScene(true, DockLooks.style(v), look.dockTop, look.dockAutoHide, DockLooks.ground(v)) },
                en = "Dock style",
            ) { v -> updateLook { DockLooks.put(it, v) } }
                .copy(keywords = "dock background bar hide transparent floating behind shelf icons only"),
            toggle(
                Tx.s(R.string.look_dock_top), Glyph.Swap, Palette.Lavender, Tx.s(R.string.look_dock_top_help), look.dockTop,
                look = { on -> DockScene(true, look.dockStyle, on, look.dockAutoHide, look.dockBackground) },
                en = "Dock on top",
            ) { on -> updateLook { it.copy(dockTop = on) } },
            toggle(
                Tx.s(R.string.look_dock_auto_hide), Glyph.Eye, Palette.Lavender, Tx.s(R.string.look_dock_auto_hide_help), look.dockAutoHide,
                look = { on -> DockScene(true, look.dockStyle, look.dockTop, on, look.dockBackground) },
                en = "Auto-hide dock",
            ) { on -> updateLook { it.copy(dockAutoHide = on) } },
            // Tandem's own things as the system bar in the top bar (SystemBar.kt), or as tiles on the icon grid.
            toggle(
                Tx.s(R.string.look_system_bar), Glyph.Sparkle, Palette.Lavender, Tx.s(R.string.look_system_bar_help), look.systemBar,
                en = "System bar",
            ) { on -> updateLook { it.copy(systemBar = on) } },
            // On the icon grid it can be part of the screen's edge instead (EdgeBar.kt).
            choice(
                Tx.s(R.string.look_bar_style), Glyph.BarEdge, Palette.Lavender, Tx.s(R.string.look_bar_style_help),
                listOf(EdgeBar.FLOATING to Tx.s(R.string.home_dock_style_bar), EdgeBar.EDGE to Tx.s(R.string.look_bar_style_edge)), look.barStyle,
                look = { v -> BarStyleScene(v == EdgeBar.EDGE) },
                en = "Bar style",
            ) { v -> updateLook { it.copy(barStyle = v) } }.copy(keywords = "edge floating attached built in top tools").takeIf { look.homeLayout == "grid" && look.systemBar && !EdgeBar.top(look) },
            // Its buttons each in their own colour (as they were), all in one quiet tone with light glyphs, or the marks alone.
            choice(
                Tx.s(R.string.look_bar_buttons), Glyph.Sparkle, Palette.Lavender, Tx.s(R.string.look_bar_buttons_help),
                listOf("colourful" to Tx.s(R.string.look_bar_buttons_colourful), "muted" to Tx.s(R.string.look_bar_buttons_muted), "line" to Tx.s(R.string.home_dock_style_minimal)), look.barButtons,
                look = { v -> BarButtonsScene(v) },
                en = "Bar buttons",
            ) { v -> updateLook { it.copy(barButtons = v) } },
            // Which of them show, and where the others stand: held in the Studio as the bar itself (BarPicker).
            SettingRow(
                Tx.s(R.string.look_bar_icons), Tx.s(R.string.look_bar_icons_count, SystemBar.shownIds().size, OwnApps.count()),
                Palette.Lavender, Glyph.Checklist, Tx.s(R.string.look_bar_icons_help),
                opens = true, preview = { BarButtonsScene(look.barButtons, io.github.zahakj.tandem.data.OwnPlaces.BAR_MOST) }, keywords = "hide remove add order move color colour top icons shop plaza stats trophies journal gallery up next settings files notes controller test themes handbook system", en = BarPicker.ROW,
            ) { Studio.show(spot = "topbar", knob = BarPicker.ROW) }.takeIf { look.systemBar },
            // The icon grid's X and Y beside the dock; on two screens the lower one says them (KeyHints), so not here.
            toggle(
                Tx.s(R.string.look_corner_buttons), Glyph.Buttons, Palette.Lavender, Tx.s(R.string.look_corner_buttons_help), look.cornerButtons,
                en = "X and Y buttons",
            ) { on -> updateLook { it.copy(cornerButtons = on) } }.copy(keywords = "hide remove corner hints swap menu search").takeIf { ScreenRoles.alone },
        )),
        SettingSection(Tx.s(R.string.look_group_bottom), en = "Bottom screen", rows = listOf(
            choice(
                Tx.s(R.string.look_bottom_style), Glyph.Screens, Palette.Sky, Tx.s(R.string.look_bottom_style_help),
                BottomModes, settings.bottomMode,
                look = { v -> BottomPreview(v) },
                en = "Style",
            ) { v -> Store.updateSettings { it.copy(bottomMode = v) } },
            number(
                Tx.s(R.string.look_bottom_logo_size), Glyph.Image, Palette.Sky, Tx.s(R.string.look_bottom_logo_size_help),
                look.heroLogoScale, 0.3f, 1f, 0.1f, ::pct,
                preview = { Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(16.dp))) { LogoScene(look.heroLogoScale) } },
                en = "Logo size",
            ) { v -> updateLook { it.copy(heroLogoScale = v ?: 0.7f) } },
            // A system or folder's name and count under its logo on the other screen; a tile's Edit › Look can differ.
            toggle(
                Tx.s(R.string.look_bottom_name_card), Glyph.WideCard, Palette.Sky, Tx.s(R.string.look_bottom_name_card_help), look.nameCard,
                en = "Name card",
            ) { on -> updateLook { it.copy(nameCard = on) } },
            choice(
                Tx.s(R.string.look_bottom_art_fade), Glyph.Layers, Palette.Sky, Tx.s(R.string.look_bottom_art_fade_help),
                Hero.gradients, look.heroGradient,
                look = { v -> ArtFadeScene(v) },
                en = "Art fade",
            ) { v -> updateLook { it.copy(heroGradient = v) } },
            choice(
                Tx.s(R.string.look_bottom_video_snaps), Glyph.Image, Palette.Sky, Tx.s(R.string.look_bottom_video_snaps_help),
                listOf(
                    "off" to Tx.s(R.string.common_off), "350" to Tx.s(R.string.look_bottom_video_snaps_fast),
                    "650" to Tx.s(R.string.look_bottom_video_snaps_balanced), "1500" to Tx.s(R.string.look_bottom_video_snaps_saver),
                ),
                if (!look.videoSnaps) "off" else look.videoDelayMs.toString().takeIf { it in setOf("350", "650", "1500") } ?: "650", // tx-ok: option ids
                look = { v -> VideoSnapScene(v.toIntOrNull()) },
                en = "Video snaps",
            ) { v -> updateLook { if (v == "off") it.copy(videoSnaps = false) else it.copy(videoSnaps = true, videoDelayMs = v.toInt()) } },
            toggle(
                Tx.s(R.string.look_bottom_moving_art), Glyph.Motion, Palette.Sky, Tx.s(R.string.look_bottom_moving_art_help), look.kenBurns,
                look = { on -> MovingArtScene(on) },
                en = "Moving art",
            ) { on -> updateLook { it.copy(kenBurns = on) } },
        )),
        SettingSection(Tx.s(R.string.look_group_top_bar), en = "Top bar", rows = listOfNotNull(
            choice(
                Tx.s(R.string.look_top_battery), Glyph.Battery, Palette.Mint, Tx.s(R.string.look_top_battery_help),
                listOf(
                    BatteryShow.OFF to Tx.s(R.string.common_off), BatteryShow.ICON to Tx.s(R.string.look_top_battery_icon),
                    BatteryShow.PERCENT to Tx.s(R.string.look_top_battery_percent), BatteryShow.BOTH to Tx.s(R.string.look_top_battery_both),
                ),
                look.batteryShow,
                look = { v -> StatusScene(look.clock, v, clocks = false) },
                en = "Battery",
            ) { v -> updateLook { it.withBattery(v) } },
            choice(
                Tx.s(R.string.look_top_clock), Glyph.Clock, Palette.Mint, Tx.s(R.string.look_top_clock_help),
                listOf(
                    "system" to Tx.s(R.string.look_top_clock_system), "12" to Tx.s(R.string.look_top_clock_12),
                    "24" to Tx.s(R.string.look_top_clock_24), "off" to Tx.s(R.string.look_top_clock_hidden),
                ),
                look.clock,
                look = { v -> StatusScene(v, look.batteryShow, clocks = true) },
                en = "Clock",
            ) { v -> updateLook { it.copy(clock = v) } },
            toggle(
                Tx.s(R.string.look_top_shortcuts), Glyph.Star, Palette.Butter, Tx.s(R.string.look_top_shortcuts_help), look.topShortcuts,
                look = { on -> BarScene(look.clock, look.battery, on) },
                en = "Stats and Quick buttons",
            ) { on -> updateLook { it.copy(topShortcuts = on) } },
            // The icon grid's L1 and R1: at the end of its strip, or with the details.
            choice(
                Tx.s(R.string.look_zoom_hint), Glyph.Zoom, Palette.Butter, Tx.s(R.string.look_zoom_hint_help),
                hintPlaces(), hintPlace(HomeHints.zoomAt),
                look = { v -> HintPlaceScene(v, zoom = true) },
                en = "Zoom hint",
            ) { v -> updateLook { it.copy(zoomHintAt = v, zoomHint = v != HintsAt.OFF) } }.copy(keywords = "hide remove magnifier l1 r1 top bottom icon size"),
        )),
        SettingSection(Tx.s(R.string.look_group_controls), en = "Controls", rows = listOf(
            choice(
                Tx.s(R.string.look_controls_prompts), Glyph.Gamepad, Palette.Lavender, Tx.s(R.string.look_controls_prompts_help),
                Prompts.styles, look.prompts,
                look = { v -> PromptsScene(v) },
                en = "Button prompts",
            ) { v -> updateLook { it.copy(prompts = v) } },
            // What the home's buttons do: on the top screen, on the bottom one, or nowhere.
            choice(
                Tx.s(R.string.look_hints_at), Glyph.TopScreen, Palette.Lavender, Tx.s(R.string.look_hints_at_help),
                hintPlaces(), hintPlace(HomeHints.at),
                look = { v -> HintPlaceScene(v, zoom = false) },
                en = "Button hints",
            ) { v -> updateLook { it.copy(hintsAt = v) } }.copy(keywords = "hide remove corner top bottom screen x y buttons"),
            // A small picture for the everyday hints (search, swap, menu, zoom), or words for all of them.
            choice(
                Tx.s(R.string.look_controls_hints), Glyph.Menu, Palette.Lavender, Tx.s(R.string.look_controls_hints_help),
                listOf("icons" to Tx.s(R.string.look_controls_hints_icons), "words" to Tx.s(R.string.look_controls_hints_words)), look.hintStyle,
                look = { v -> HintStyleScene(v) },
                en = "Hint style",
            ) { v -> updateLook { it.copy(hintStyle = v) } },
            // The swaps are bindings (Bindings.swap): Open on B and Back on A, Options on X and Action on Y.
            toggle(
                Tx.s(R.string.look_controls_swap_ab), Glyph.Swap, Palette.Lavender, Tx.s(R.string.look_controls_swap_ab_help),
                Bindings.swapped(bindings, Command.Open, Command.Back),
                look = { on -> SwapButtonsScene(on, "A", "B", Tx.s(R.string.look_controls_does_open), Tx.s(R.string.common_back)) },
                en = "Swap A and B",
            ) { on -> ControllerStore.setBindings(Bindings.swap(bindings, Command.Open, Command.Back, on)) },
            toggle(
                Tx.s(R.string.look_controls_swap_xy), Glyph.Swap, Palette.Lavender, Tx.s(R.string.look_controls_swap_xy_help),
                Bindings.swapped(bindings, Command.Options, Command.Action),
                look = { on -> SwapButtonsScene(on, "X", "Y", Tx.s(R.string.look_controls_does_search), Tx.s(R.string.look_controls_does_options)) },
                en = "Swap X and Y",
            ) { on -> ControllerStore.setBindings(Bindings.swap(bindings, Command.Options, Command.Action, on)) },
            SettingRow(
                Tx.s(R.string.look_controls_rebind),
                if (rebound == 0) Tx.s(R.string.look_controls_rebind_defaults) else Tx.p(R.plurals.look_controls_rebind_changes, rebound),
                Palette.Lavender, Glyph.Gamepad, Tx.s(R.string.look_controls_rebind_help),
                opens = true, keywords = "remap mapping custom controls chord hold shortcut keys buttons favourite screenshot clip side panel",
                en = "Rebind buttons",
            ) { Nav.go(Route.Rebind) },
            // A light tick from the motor on every highlight move (Feel.kt); picking one plays it once.
            choice(
                Tx.s(R.string.controls_feel), Glyph.Motion, Palette.Lavender, Tx.s(R.string.controls_feel_help),
                Feel.levels, io.github.zahakj.tandem.data.ExtrasStore.settings.feelMoves,
                en = "Feel each move",
            ) { v -> io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(feelMoves = v) }; Feel.sample(v) },
        )),
        SettingSection(Tx.s(R.string.look_group_screens), en = "Screens", rows = listOf(
            toggle(
                Tx.s(R.string.look_screens_swap), Glyph.Swap, Palette.Peach, Tx.s(R.string.look_screens_swap_help),
                ScreenRoles.swapped,
                look = { on -> DeviceScene(if (on) Shows.Details else Shows.Library, if (on) Shows.Library else Shows.Details) },
                en = "Swap screens",
            ) { on -> ScreenRoles.choose(on); activity?.applyScreenRoles() },
            toggle(
                Tx.s(R.string.look_screens_rotation), Glyph.Screens, Palette.Peach, Tx.s(ScreenRoles.words(R.string.look_screens_rotation_help, R.string.look_screens_rotation_help_one)),
                // What is kept is whether Tandem holds it off; the switch reads the way round people ask for it.
                !io.github.zahakj.tandem.data.SystemPrefs.data.keepRotationOff,
                en = "Auto-rotate",
            ) { on -> io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(keepRotationOff = !on) } }
                .copy(keywords = "keep off ${Tx.s(R.string.look_screens_rotation_words)}"),
        )),
        soundSettings(trackCount),
        fineTuneSettings(),
        SettingSection(Tx.s(R.string.share_group), en = "Share looks", rows = listOf(
            SettingRow(
                Tx.s(R.string.share_title), "", Palette.Mint, Glyph.Sparkle, Tx.s(R.string.share_row_help),
                opens = true, keywords = "share export send qr code file theme gallery community upload",
                en = "Share my look",
            ) { Nav.go(Route.ShareLook) },
            // Get a look is a row of the Studio's own (StudioRows.kt).
        )),
        SettingSection(Tx.s(R.string.look_group_extras), en = "Extras", rows = listOf(
            SettingRow(
                Tx.s(R.string.look_reset), BuiltInThemes.PastelNight.name, Palette.Peach, Glyph.Restore, Tx.s(R.string.look_reset_help),
                keywords = "default factory start over appearance",
                en = "Reset look",
            ) {
                // Every look setting at once can't be undone, so it asks first.
                Confirm.hold({ Tx.s(R.string.look_reset_ask) }, { Tx.s(R.string.look_reset_ask_body) }, { Tx.s(R.string.look_reset_ask_do) }) {
                    io.github.zahakj.tandem.data.Backups.auto(ctx, "reset look") // tx-ok: the reason is saved with the backup
                    Store.updateSettings { it.copy(look = resetLook(it.look), reduceMotion = false) }
                    activity?.applyScreenRoles()
                    Music.refresh()
                    Toasts.show(Tx.s(R.string.look_reset_done, BuiltInThemes.PastelNight.name))
                }
            },
        )),
    ) + listOfNotNull(themePackAudioSettings())
}

/**
 * A tiny drawing of Tandem in [t]: its background and glow, a system tile, two game cards (one highlighted in the
 * theme's highlight style, corners and surface), and a couple of text lines. Drawn with a single Canvas.
 */
@Composable
fun ThemePreview(t: ThemeSpec, modifier: Modifier = Modifier, rounded: Boolean = true) {
    Canvas(modifier.clip(if (rounded) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp))) {
        val w = size.width
        val h = size.height
        val u = h / 100f
        drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep)))
        drawCircle(Brush.radialGradient(listOf(t.accent.copy(alpha = 0.32f), Color.Transparent), Offset(w * 0.85f, h * 0.1f), h * 0.75f), h * 0.75f, Offset(w * 0.85f, h * 0.1f))
        drawCircle(Brush.radialGradient(listOf(t.peach.copy(alpha = 0.22f), Color.Transparent), Offset(w * 0.1f, h * 0.95f), h * 0.7f), h * 0.7f, Offset(w * 0.1f, h * 0.95f))
        // Top bar: a dot, a title and a clock.
        drawCircle(t.mint, 3.6f * u, Offset(8 * u, 10 * u))
        drawRoundRect(t.text, Offset(14 * u, 8 * u), Size(w * 0.22f, 4.2f * u), CornerRadius(2 * u))
        drawRoundRect(t.text.copy(alpha = 0.7f), Offset(w - 22 * u, 8 * u), Size(14 * u, 4.2f * u), CornerRadius(2 * u))
        val corner = CornerRadius(t.corner * 0.3f * u)
        val top = 24 * u
        val ch = 44 * u
        // System tile.
        val tileW = w * 0.36f
        drawRoundRect(Brush.linearGradient(listOf(t.peach, t.peach.copy(alpha = 0.35f), t.card), Offset(6 * u, top), Offset(6 * u + tileW, top + ch)), Offset(6 * u, top), Size(tileW, ch), corner)
        drawRoundRect(t.onAccent, Offset(10 * u, top + 8 * u), Size(tileW * 0.4f, 6 * u), CornerRadius(2 * u))
        drawRoundRect(t.onAccent.copy(alpha = 0.6f), Offset(10 * u, top + 17 * u), Size(tileW * 0.55f, 3.2f * u), CornerRadius(2 * u))
        // A plain card and a highlighted one.
        // Both cards always fit inside the preview, whatever its width (they were cut off on the right).
        val cw = minOf(ch, (w - (6 * u + tileW + 6 * u) - 12 * u) / 2f)
        val x1 = 6 * u + tileW + 6 * u
        card(t, Offset(x1, top), Size(cw, ch), corner, t.sky, focused = false, u = u)
        card(t, Offset(x1 + cw + 6 * u, top), Size(cw, ch), corner, t.lavender, focused = true, u = u)
        // Text lines.
        drawRoundRect(t.text.copy(alpha = 0.85f), Offset(6 * u, 80 * u), Size(w * 0.42f, 4.5f * u), CornerRadius(2 * u))
        drawRoundRect(t.muted.copy(alpha = 0.7f), Offset(6 * u, 88 * u), Size(w * 0.6f, 3.5f * u), CornerRadius(2 * u))
    }
}

private fun DrawScope.card(t: ThemeSpec, at: Offset, size: Size, corner: CornerRadius, art: Color, focused: Boolean, u: Float) {
    val s = if (focused) t.focusScale.coerceAtMost(1.12f) else 1f
    val grown = Size(size.width * s, size.height * s)
    val o = Offset(at.x - (grown.width - size.width) / 2, at.y - (grown.height - size.height) / 2 - if (focused) 1.5f * u else 0f)
    if (focused && t.highlight != HighlightStyle.Outline) {
        drawCircle(Brush.radialGradient(listOf(t.glow.copy(alpha = 0.45f), Color.Transparent), o + Offset(grown.width / 2, grown.height / 2), grown.width), grown.width, o + Offset(grown.width / 2, grown.height / 2))
    }
    val fill = when (t.material) {
        SurfaceMaterial.Solid -> t.cardHigh
        SurfaceMaterial.Frosted -> t.cardHigh.copy(alpha = 0.7f)
        SurfaceMaterial.Outlined -> t.cardHigh.copy(alpha = 0.3f)
    }
    drawRoundRect(fill, o, grown, corner)
    drawRoundRect(Brush.linearGradient(listOf(art.copy(alpha = 0.85f), art.copy(alpha = 0.25f)), o, o + Offset(grown.width, grown.height)), o + Offset(3 * u, 3 * u), Size(grown.width - 6 * u, grown.height - 6 * u), corner)
    if (t.material == SurfaceMaterial.Outlined) drawRoundRect(t.muted.copy(alpha = 0.6f), o, grown, corner, style = Stroke(0.8f * u))
    if (focused && t.highlight != HighlightStyle.Lift && t.highlightThickness > 0) {
        val sw = (t.highlightThickness * 0.45f * u).coerceAtLeast(0.8f * u)
        val brush = if (t.highlight == HighlightStyle.Outline) Brush.linearGradient(listOf(t.glow, t.glow)) else Brush.linearGradient(listOf(t.text, t.glow, t.text), o, o + Offset(grown.width, grown.height))
        drawRoundRect(brush, o, grown, corner, style = Stroke(sw))
    }
}

/** The live look (current theme with every override), a bit larger. */
@Composable
private fun LookPreview() = ThemePreview(Themes.target, Modifier.fillMaxWidth().aspectRatio(1.45f))

/** The look in the accent now, over every swatch side by side, the one in use ringed. */
@Composable
private fun AccentPreview() {
    val mine = Store.settings.look.accent
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LookPreview()
        AccentSwatches.chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { (_, c) ->
                    val on = mine == c.toHex()
                    Box(
                        Modifier.size(22.dp).clip(CircleShape)
                            .then(if (on) Modifier.border(2.dp, Palette.Text, CircleShape).padding(3.dp) else Modifier)
                            .clip(CircleShape).background(c),
                    )
                }
            }
        }
    }
}

@Composable
private fun WallpaperPreview(choice: String, slot: ScreenSlot) {
    val aspect = if (slot == ScreenSlot.Top) 16f / 9f else 0.87f
    Box(Modifier.fillMaxWidth(if (slot == ScreenSlot.Top) 1f else 0.6f).aspectRatio(aspect).clip(RoundedCornerShape(16.dp))) {
        WallpaperArt(choice, slot, moving = true)
    }
}

/**
 * Wallpaper [choice] filling its box: a backdrop, the theme's own, game art, or a picture or video of yours. Not
 * [moving] (the picker's many cards), backdrops hold still and a video shows as a play mark.
 */
@Composable
internal fun WallpaperArt(choice: String, slot: ScreenSlot, moving: Boolean, theme: ThemeSpec = Themes.live) {
    val tint = theme.lavender
    val frames = Store.settings.look.wallFrames
    fun frameOf(f: File) = if (frames.isEmpty()) ArtFrames.themes(slot, f, theme) else ArtFrames.wall(slot, f, Store.allSettings.look, theme)
    Box(Modifier.fillMaxSize()) {
        when {
            choice == "theme" -> {
                val f = if (slot == ScreenSlot.Top) theme.wallpaperTop else theme.wallpaperBottom
                if (f != null) MediaThumb(f, moving, frameOf(f)) else Backdrop(theme.backdrop, tint, theme = theme, moving = moving)
            }
            choice == "hero" -> MiniScreen { t, _ -> miniArt(t, 0f, 0f, size.width, size.height); drawRect(Color.Black.copy(alpha = 0.25f)) }
            choice.startsWith("file:") -> File(choice.removePrefix("file:")).let { MediaThumb(it, moving, frameOf(it)) }
            else -> Backdrop(BackdropStyle.of(choice) ?: theme.backdrop, tint, theme = theme, moving = moving)
        }
    }
}

@Composable
private fun MediaThumb(file: File, moving: Boolean = true, frame: io.github.zahakj.tandem.data.ArtFrame? = null) {
    val video = file.extension.lowercase() in ThemePacks.videoExtensions
    when {
        video && moving -> LoopingVideo(file, Modifier.fillMaxSize())
        video -> StillFrame(file)
        frame != null -> FramedPicture(file, frame, 480, 420, Modifier.fillMaxSize())
        else -> AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Six of the user's systems as their icons show now (a pack's art, or drawn). */
@Composable
private fun IconsPreview() {
    val systems = previewSystems(6)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        systems.take(6).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (id, short) ->
                    val lib = io.github.zahakj.tandem.Libraries.byId(id)
                    val pack = if (lib == null) ThemePacks.systemIcon(id) else null
                    when {
                        lib != null -> SystemIcon(lib.platform, 72.dp)
                        pack != null -> AsyncImage(pack, null, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                        else -> DrawnIcon(short, Devices.of(id), Palette.forName(id), 72.dp, system = id)
                    }
                }
            }
        }
    }
}

/** Eight of the user's apps as their icons show now (the icon pack's, or their own). */
@Composable
private fun AppIconsPreview() {
    val apps = remember(AppLooks.allApps) {
        (io.github.zahakj.tandem.data.HomeStore.settings.dock.orEmpty() + AppLooks.allApps?.map { it.pkg }.orEmpty() + "com.android.settings")
            .filter { !it.startsWith("tandem:") }.distinct().take(8)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        apps.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { AppIcon(it, Modifier.size(56.dp)) } }
        }
    }
}

/** The 4 : 5 box art the preview's whole covers are drawn at. */
private const val PreviewCoverRatio = 0.8f

/** A few game cards in a grid [size] and card [shape], with or without [titles] and covers kept [whole] (the settings in use by default). */
@Composable
private fun GridPreview(
    size: String = Store.settings.look.gridSize, shape: String = Store.settings.look.cardShape, titles: Boolean = Store.settings.showTitles,
    whole: Boolean = Store.settings.keepCoverRatio,
    start: String? = null,
) {
    // The owner's own games, the last played first; coloured cards stand in until there is a library.
    val games = SceneGames.list()
    val art = when (shape) { "portrait" -> 0.7f; "landscape" -> 1.45f; else -> 1f }
    // As many columns as the size gives on the page itself.
    val cols = Grid.columns(size).coerceIn(2, 10)
    // A card in the picture is a fraction of a card's size: its corner is the same fraction of the theme's.
    val clip = when (shape) { "circle" -> CircleShape; "square" -> RoundedCornerShape(1.dp); else -> RoundedCornerShape((Themes.live.corner * 1.4f).toInt().coerceIn(14, 38)) }
    val colors = Palette.accents
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.NightDeep), contentAlignment = Alignment.Center) {
    // Two whole rows in the picture: tall cards are narrower, so neither row is cut or laid over the other.
    val rowTall = (maxHeight - 26.dp - (if (titles) 12.dp else 0.dp) - (if (start != null) 23.dp else 0.dp)) / 2
    val wide = minOf(maxWidth - 20.dp, rowTall * art * cols + 6.dp * (cols - 1)).coerceAtLeast(40.dp)
    // Small cards leave room for more rows of them, as the page would show.
    val cardTall = (wide - 6.dp * (cols - 1)) / cols / art + (if (titles) 6.dp else 0.dp)
    val lines = ((maxHeight - 20.dp - (if (start != null) 23.dp else 0.dp) + 6.dp) / (cardTall + 6.dp)).toInt().coerceIn(2, 4)
    Column(Modifier.width(wide + 20.dp).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Where a system's page starts: on the games played lately, on all of them, or on the game left last.
        if (start != null) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((id, glyph) in listOf(WorldStart.RECENT to Glyph.History, WorldStart.ALL to Glyph.Grid)) {
                val lit = start == id
                Box(Modifier.clip(CircleShape).background(if (lit) Palette.Accent else Palette.Card).padding(horizontal = 9.dp, vertical = 3.dp)) {
                    GlyphIcon(glyph, if (lit) Palette.OnAccent else Palette.Muted, Modifier.size(11.dp))
                }
            }
        }
        repeat(lines) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(cols) { i ->
                    Column(Modifier.weight(1f)) {
                        val cover = Brush.linearGradient(listOf(colors[(i + r) % colors.size], Palette.CardHigh))
                        val game = games.getOrNull(r * cols + i)
                        val last = start == WorldStart.LAST && r == 0 && i == 2
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(art).then(if (last) Modifier.border(2.dp, Palette.Accent, clip) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            val shaped = if (!whole) Modifier.fillMaxSize() else if (art >= PreviewCoverRatio) Modifier.fillMaxHeight().aspectRatio(PreviewCoverRatio) else Modifier.fillMaxWidth().aspectRatio(PreviewCoverRatio)
                            Box(shaped.clip(clip).background(cover)) { if (game != null) GameArt(game, fill = !whole) }
                        }
                        if (titles) {
                            Spacer(Modifier.height(3.dp))
                            Box(Modifier.fillMaxWidth(0.7f).height(3.dp).clip(CircleShape).background(Palette.Muted).align(Alignment.CenterHorizontally))
                        }
                    }
                }
            }
        }
    }
    }
}

/** A sketch of the bottom screen in the given style, as tall as the box it gets. */
@Composable
private fun BottomPreview(mode: String) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Night), contentAlignment = Alignment.Center) {
        // A small picture is that screen itself, as wide as the picture; a big one has it whole.
        if (maxHeight < 100.dp) BottomSketch(mode, Modifier.fillMaxSize(), round = false)
        else BottomSketch(mode, Modifier.fillMaxHeight().padding(vertical = 8.dp).aspectRatio(0.87f))
    }
}

@Composable
private fun BottomSketch(mode: String, modifier: Modifier, round: Boolean = true) {
    // The game played last, as the bottom screen shows a game: its own art and name.
    val game = SceneGames.list().firstOrNull()
    Box(modifier.clip(RoundedCornerShape(if (round) 12.dp else 0.dp)).background(Palette.NightDeep)) {
        when (mode) {
            "clock" -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                ShrinkText(Clock.always(SampleTime.date), MaterialTheme.typography.headlineSmall, Modifier.padding(horizontal = 6.dp), maxLines = 1, minScale = 0.5f)
                Box(Modifier.width(60.dp).height(4.dp).clip(CircleShape).background(Palette.Muted))
            }
            "art" -> Box(Modifier.fillMaxSize()) {
                SceneArt(game)
                SceneName(game, Modifier.align(Alignment.BottomCenter).padding(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 2.dp), Color.Black, lines = 1)
            }
            "both" -> Box(Modifier.fillMaxSize()) {
                SceneArt(game)
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(10.dp))
                        .background(Palette.Card.copy(alpha = 0.75f)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { SceneName(game, Modifier, Palette.Text); PreviewLines() }
            }
            // The art fading down into the background, the info on its faded part.
            else -> Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0.3f to Color.Transparent, 0.62f to Palette.NightDeep.copy(alpha = 0.88f), 1f to Palette.NightDeep.copy(alpha = 0.92f)))
                }) { SceneArt(game) }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SceneName(game, Modifier, Palette.Text); PreviewLines()
                }
            }
        }
    }
}

@Composable
private fun PreviewLines() {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Palette.Mint, Palette.Butter, Palette.Lavender).forEach { Box(Modifier.width(18.dp).height(6.dp).clip(CircleShape).background(it)) }
    }
    Box(Modifier.fillMaxWidth(0.9f).height(4.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.7f)))
    Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.7f)))
}


/** What each home layout is like, for the side panel (layout id to string). */
internal val LayoutBlurbs = mapOf(
    "shelves" to R.string.look_layout_shelves_help,
    "grid" to R.string.look_layout_grid_help,
    "carousel" to R.string.look_layout_carousel_help,
    "list" to R.string.look_layout_list_help,
    "console" to R.string.look_layout_console_help,
    "orbit" to R.string.look_layout_orbit_help,
    "spotlight" to R.string.look_layout_spotlight_help,
    "stage" to R.string.look_layout_stage_help,
    "prism" to R.string.look_layout_prism_help,
)

/**
 * A sketch of a layout in the live theme: "shelves", "grid", "carousel", "list", "console", or a games view
 * ("view-grid", "view-list", "view-carousel"). One Canvas, no images. The grid follows the icon grid's own settings;
 * as a [sketch] (the welcome's choices) it is a calm four by two with a plain dock instead.
 *
 * Showcases pass a [look] with one setting changed, and for the icon grid what lives outside [Look]: a name under
 * the highlighted icon only ([focusLabel]), the Recently played strip ([strip]: its opacity, 0 for none) and the
 * Resume page left of the grid ([resumePage]). [drift] (0 to 1) moves Spotlight's art.
 */
@Composable
fun LayoutPreview(
    id: String, modifier: Modifier = Modifier, rounded: Boolean = true, sketch: Boolean = false,
    look: Look = Store.allSettings.look, focusLabel: Boolean = false, strip: Float = 0f, resumePage: Boolean = false,
    drift: androidx.compose.runtime.State<Float>? = null,
    theme: ThemeSpec? = null,
    ownDock: Boolean = true,
) {
    val t = theme ?: Themes.live
    // Shapes only, so in right to left the sketch is the mirror image, as the layouts themselves are; Spotlight's
    // rail keeps the side its setting names (SpotlightHome), so its sketch doesn't.
    Canvas(modifier.clip(RoundedCornerShape(if (rounded) 16.dp else 0.dp)).then(if (id == "spotlight") Modifier else Modifier.mirroredInRtl())) {
        val w = size.width
        val h = size.height
        val u = h / 100f
        val r = CornerRadius(minOf(t.corner * 0.25f, 5f) * u)
        val accents = t.accents
        drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep)))
        fun tile(x: Float, y: Float, tw: Float, th: Float, i: Int, focused: Boolean = false) {
            drawRoundRect(Brush.linearGradient(listOf(accents[i % accents.size], t.cardHigh), Offset(x, y), Offset(x + tw, y + th)), Offset(x, y), Size(tw, th), r)
            if (focused) drawRoundRect(t.text, Offset(x, y), Size(tw, th), r, style = Stroke(1.2f * u))
        }
        fun bar(x: Float, y: Float, bw: Float, c: Color = t.text, hh: Float = 3.5f) = drawRoundRect(c, Offset(x, y), Size(bw, hh * u), CornerRadius(2 * u))
        fun dock(y: Float) {
            if (!ownDock) return
            val dw = w * 0.5f
            drawRoundRect(t.card.copy(alpha = 0.85f), Offset((w - dw) / 2, y), Size(dw, 9 * u), CornerRadius(5 * u))
            for (i in 0 until 5) drawCircle(accents[(i + 2) % accents.size], 2.6f * u, Offset((w - dw) / 2 + dw * (i + 0.5f) / 5, y + 4.5f * u))
        }
        when (id) {
            Pocket.ID -> drawPocket(t)
            "prism" -> {
                for (i in 0..5) drawCircle(accents[i % accents.size], 4 * u, Offset(w - (7 + i * 11) * u, 9 * u))
                val axis = w * 0.228f
                for (i in -1..2) {
                    drawCircle(t.text, (if (i == 0) 6f else 4f) * u, Offset(axis + i * w * 0.18f, 35.5f * u))
                }
                for (y in listOf(7, 18, 62, 81, 92)) {
                    val color = t.text.copy(alpha = if (y == 62) 1f else 0.48f)
                    drawCircle(color, (if (y == 62) 6f else 4f) * u, Offset(axis, y * u))
                    bar(w * 0.35f, (y - 1) * u, w * 0.15f, color, 2f)
                    if (y > 7) bar(w * 0.86f, (y - 1) * u, w * 0.06f, color, 2f)
                }
            }
            "grid" -> if (sketch) {
                // Four by two rounded squares, the first ringed, over a plain pill dock.
                val across = 4
                val gap = w * 0.045f
                val tw = minOf((w * 0.8f - gap * (across - 1)) / across, (h - 34 * u - gap) / 2)
                val left = (w - (tw * across + gap * (across - 1))) / 2
                val top = (h - 20 * u - (tw * 2 + gap)) / 2
                val cr = CornerRadius(tw * 0.26f)
                for (row in 0 until 2) for (c in 0 until across) {
                    val x = left + c * (tw + gap)
                    val y = top + row * (tw + gap)
                    val a = accents[(row * across + c) % accents.size]
                    drawRoundRect(
                        Brush.linearGradient(listOf(a, androidx.compose.ui.graphics.lerp(a, t.background, 0.35f)), Offset(x, y), Offset(x + tw, y + tw)),
                        Offset(x, y), Size(tw, tw), cr,
                    )
                    if (c == 0 && row == 0) {
                        val o = 1.8f * u
                        drawRoundRect(t.text, Offset(x - o, y - o), Size(tw + 2 * o, tw + 2 * o), CornerRadius(cr.x + o), style = Stroke(1.2f * u))
                    }
                }
                val dw = w * 0.3f
                drawRoundRect(t.card.copy(alpha = 0.9f), Offset((w - dw) / 2, h - 17 * u), Size(dw, 10 * u), CornerRadius(5 * u))
                for (i in 0 until 3) drawCircle(accents[(i + 2) % accents.size], 2.8f * u, Offset((w - dw) / 2 + dw * (i + 0.5f) / 3, h - 12 * u))
            } else if (look.rowView() != null) {
                drawOneRow(look.rowView()!!, t, look.gridRoundness, androidx.compose.ui.geometry.Rect(Offset.Zero, size))
            } else {
                // The icon grid as it really lays out: square icons, a peek of the next column, a pill dock.
                val split = if (look.gridHeroSplit <= 0f) 0f else h * look.gridHeroSplit.coerceIn(0.15f, 0.5f)
                if (split > 0) {
                    drawRect(Brush.linearGradient(listOf(t.lavender, t.peach, t.background)), Offset.Zero, Size(w, split))
                    bar(6 * u, split - 10 * u, w * 0.3f, t.text, 5f)
                }
                val across = look.gridAcross.coerceIn(4, 10)
                val g = look.gridGap.coerceIn(0.08f, 0.6f)
                val sideways = look.gridScroll == "horizontal"
                val downward = look.gridScroll == "vertical"
                val peek = if (sideways) 0.42f else 0f
                val dockH = 16 * u
                // The Resume page takes the left of the screen, the grid starting after it.
                val left = if (resumePage) w * 0.27f else 0f
                if (resumePage) {
                    drawRoundRect(t.card, Offset(4 * u, split + 4 * u), Size(left - 8 * u, h - split - dockH - 6 * u), CornerRadius(5 * u))
                    drawRoundRect(Brush.linearGradient(listOf(t.sky, t.lavender, t.peach)), Offset(7 * u, split + 7 * u), Size(left - 14 * u, (h - split - dockH) * 0.5f), CornerRadius(4 * u))
                    bar(7 * u, split + (h - split - dockH) * 0.62f, left * 0.5f, t.text, 4f)
                    drawRoundRect(t.mint, Offset(7 * u, split + (h - split - dockH) * 0.75f), Size(left * 0.35f, 7 * u), CornerRadius(3.5f * u))
                }
                // The Recently played strip along the top: covers in a band, faded while it waits for L2.
                val stripH = if (strip > 0f) 15 * u else 0f
                if (strip > 0f) {
                    drawRoundRect(t.card, Offset(left + 4 * u, split + 3 * u), Size(w - left - 8 * u, stripH - 2 * u), CornerRadius(4 * u), alpha = strip)
                    for (i in 0 until 7) tile(left + 7 * u + i * 11 * u, split + 5 * u, 8 * u, stripH - 6 * u, i + 3)
                    if (strip < 1f) drawRoundRect(t.card, Offset(left + 4 * u, split + 3 * u), Size(w - left - 8 * u, stripH - 2 * u), CornerRadius(4 * u), alpha = 1f - strip)
                }
                val margin = left + w * 0.036f
                val labelShare = if (look.gridLabels) 0.22f else 0f
                val areaTop = split + stripH + 4 * u
                val areaH = h - areaTop - dockH
                var tw = (w - left - w * 0.072f) / (across + (across - 1) * g + if (peek > 0f) g + peek else 0f)
                // A fixed number of rows: the icons grow until the rows fill the height, and the columns follow.
                val fixedRows = if (downward) 0 else look.gridRows.coerceIn(0, GridScale.MAX_ROWS)
                if (fixedRows > 0) tw = areaH / (fixedRows * (1 + labelShare) + (fixedRows - 1) * g)
                val gap = tw * g
                var label = tw * labelShare
                tw = minOf(tw, areaH - label)
                label = tw * labelShare
                val rows = if (fixedRows > 0) fixedRows else maxOf(1, ((areaH + gap) / (tw + label + gap)).toInt())
                val gridH = rows * (tw + label) + (rows - 1) * gap
                val top = if (downward) areaTop + 2 * u else areaTop + (areaH - gridH) / 2
                val cr = CornerRadius(tw * look.gridRoundness.coerceIn(0f, 0.5f))
                val cols = if (fixedRows > 0) ((w - margin) / (tw + gap)).toInt() + 1 else across + if (sideways) 1 else 0
                // Up and down: a peek of the next row under the last one.
                val shownRows = rows + if (downward) 1 else 0
                for (c in 0 until cols) for (row in 0 until shownRows) {
                    val x = margin + c * (tw + gap)
                    val y = top + row * (tw + label + gap)
                    // Only whole icons: one the edge would cut (the peek of the next column or row) is left out, and
                    // an arrow says the grid goes on that way.
                    if (x + tw > w - w * 0.03f || y + tw + label > h - dockH + u) continue
                    val a = accents[(c * rows + row) % accents.size]
                    if (TileFrame.share(look.tileFrame) > 0f) drawFramedTile(Offset(x, y), tw, a, look.tileFrame, look.gridRoundness, t, lit = c == 0 && row == 0)
                    else drawRoundRect(
                        Brush.linearGradient(listOf(a, androidx.compose.ui.graphics.lerp(a, t.background, 0.35f)), Offset(x, y), Offset(x + tw, y + tw)),
                        Offset(x, y), Size(tw, tw), cr,
                    )
                    if (label > 0f) drawRoundRect(t.muted, Offset(x + tw * 0.2f, y + tw + label * 0.35f), Size(tw * 0.6f, label * 0.3f), CornerRadius(label))
                    if (c == 0 && row == 0) {
                        val o = 1.6f * u
                        drawRoundRect(t.text, Offset(x - o, y - o), Size(tw + 2 * o, tw + 2 * o), CornerRadius(cr.x + o), style = Stroke(1.1f * u))
                        // The highlighted icon's name, when only it has one.
                        if (label == 0f && focusLabel) drawRoundRect(t.text, Offset(x + tw * 0.1f, y + tw + 2.4f * u), Size(tw * 0.8f, 2.6f * u), CornerRadius(1.3f * u))
                    }
                }
                fun arrow(a: Offset, b: Offset, c: Offset) = drawPath(
                    androidx.compose.ui.graphics.Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y) }, t.muted, style = Stroke(1.2f * u),
                )
                val mid = top + gridH / 2
                if (sideways || fixedRows > 0) arrow(Offset(w - 5 * u, mid - 4 * u), Offset(w - 2 * u, mid), Offset(w - 5 * u, mid + 4 * u))
                if (downward) arrow(Offset(w / 2 - 4 * u, h - dockH - 3.5f * u), Offset(w / 2, h - dockH - 0.5f * u), Offset(w / 2 + 4 * u, h - dockH - 3.5f * u))
                // Pages: dots for the page you are on.
                if (look.gridScroll == "paged") for (i in 0 until 3) drawCircle(if (i == 0) t.text else t.muted, 1.4f * u, Offset(w / 2 + (i - 1) * 5 * u, h - dockH - 1 * u))
                val dw = w * 0.36f
                val onTop = EdgeBar.top(look)
                if (EdgeBar.tools(look) && !onTop && look.systemBar) miniEdge(t, u * 0.55f, foot = false, tray = w * 0.3f)
                if (ownDock) {
                    val rowY = if (onTop) 6 * u else h - dockH + 8 * u
                    if (EdgeBar.dock(look)) miniEdge(t, u * 0.8f, foot = !onTop, tray = dw + 4 * u, whole = onTop)
                    else drawRoundRect(t.card.copy(alpha = 0.9f), Offset((w - dw) / 2, h - dockH + 3 * u), Size(dw, 10 * u), CornerRadius(5 * u))
                    for (i in 0 until 6) drawCircle(accents[(i + 2) % accents.size], 2.8f * u, Offset((w - dw) / 2 + dw * (i + 0.5f) / 6, rowY))
                }
                drawCircle(t.muted, 2.4f * u, Offset(6 * u, h - dockH + 8 * u))
                drawCircle(t.muted, 2.4f * u, Offset(w - 6 * u, h - dockH + 8 * u))
            }
            "carousel" -> {
                val cw = 40 * u
                val cy = 14 * u
                for (d in listOf(-2, -1, 1, 2)) {
                    val s = 1f - 0.22f * kotlin.math.abs(d)
                    val tw = cw * s
                    val x = w / 2 + d * cw * 0.72f - tw / 2
                    tile(x, cy + (cw - tw) / 2, tw, tw, d + 3)
                }
                tile(w / 2 - cw / 2, cy, cw, cw, 0, focused = true)
                bar(w / 2 - w * 0.15f, 62 * u, w * 0.3f, t.text, 5f)
                bar(w / 2 - w * 0.1f, 70 * u, w * 0.2f, t.muted)
                dock(h - 13 * u)
            }
            "list", "view-list" -> {
                for (i in 0 until 6) {
                    val y = 6 * u + i * 15 * u
                    drawRoundRect(if (i == 1) t.cardHigh else t.card.copy(alpha = 0.7f), Offset(5 * u, y), Size(w * 0.52f, 12 * u), r)
                    tile(7 * u, y + 2 * u, 8 * u, 8 * u, i)
                    bar(18 * u, y + 3 * u, w * 0.26f)
                    bar(18 * u, y + 7.5f * u, w * 0.18f, t.muted, 2.5f)
                }
                drawRoundRect(Brush.verticalGradient(listOf(t.lavender, t.card)), Offset(w * 0.6f, 6 * u), Size(w * 0.36f, h - 12 * u), r)
                bar(w * 0.63f, h - 22 * u, w * 0.25f, t.text, 4.5f)
            }
            "console" -> {
                drawRect(Brush.linearGradient(listOf(t.sky, t.lavender, t.background), Offset(w, 0f), Offset(0f, h)))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, t.background)), Offset(0f, h * 0.4f), Size(w, h * 0.6f))
                bar(8 * u, 44 * u, w * 0.18f, t.peach, 3f)
                bar(8 * u, 50 * u, w * 0.4f, t.text, 7f)
                val tw = 20 * u
                for (i in 0 until 7) tile(8 * u + i * (tw + 4 * u), 64 * u, tw, tw, i, focused = i == 0)
                dock(h - 11 * u)
            }
            "orbit" -> {
                // Drawn with Orbit's own geometry (OrbitLayout, Fan) in its proportions: orbs on a glowing ring seen
                // in perspective, the front one big and ringed with its name under it, the covers standing on a lit
                // floor inside the ring with the Continue card apart to their left, and the quiet dock below.
                val baseY = 62 * u
                val orbit = OrbitLayout(w, baseY, 17 * u, 22 * u, side = 4)
                val lav = t.lavender
                val ringTop = orbit.centreY - orbit.radiusY
                val corner = Offset(orbit.centreX - orbit.radiusX, ringTop)
                val oval = Size(orbit.radiusX * 2, orbit.radiusY * 2)
                drawOval(Brush.verticalGradient(listOf(lav.copy(alpha = 0.02f), lav.copy(alpha = 0.28f)), ringTop, baseY), corner, oval, style = Stroke(2.2f * u))
                drawOval(Brush.verticalGradient(listOf(t.text.copy(alpha = 0.1f), t.text.copy(alpha = 0.8f)), ringTop, baseY), corner, oval, style = Stroke(0.4f * u))
                for (i in listOf(-4, 4, -3, 3, -2, 2, -1, 1, 0)) {
                    val p = orbit.place(i.toFloat())
                    val rr = 11 * u * p.scale
                    val c = accents[(i + 8) % accents.size]
                    val at = Offset(p.x, p.y)
                    if (i == 0) drawCircle(c.copy(alpha = 0.3f), rr * 1.6f, at)
                    drawCircle(Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(c, Color.White, 0.25f), androidx.compose.ui.graphics.lerp(c, t.background, 0.35f)), Offset(p.x - rr, p.y - rr), Offset(p.x + rr, p.y + rr)), rr, at, alpha = p.alpha)
                    if (p.back > 0f) drawCircle(t.backgroundDeep, rr, at, alpha = 0.55f * p.back)
                    if (i == 0) drawCircle(t.text, rr + 1.4f * u, at, style = Stroke(0.9f * u))
                }
                bar(w / 2 - w * 0.1f, baseY + 13.5f * u, w * 0.2f, t.text, 4.5f)
                bar(w / 2 - w * 0.07f, baseY + 20 * u, w * 0.14f, t.muted, 2.5f)
                val floorY = baseY - 16.6f * u
                val cw = minOf((floorY - 2.3f * u) / 1.12f / Fan.ASPECT, (w / 2 - 3.3f * u) / Fan.reach(5, look.orbitContinue))
                val ch = cw * Fan.ASPECT
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, lav.copy(alpha = 0.6f), Color.Transparent), w / 2 - cw * 2.2f, w / 2 + cw * 2.2f),
                    Offset(w / 2 - cw * 2.2f, floorY - 0.2f * u), Size(cw * 4.4f, 0.4f * u),
                )
                for (rank in listOf(4, 3, 2, 1, 0)) {
                    val f = Fan.place(rank, 5, cw)
                    val fw = cw * f.scale
                    val fh = ch * f.scale
                    tile(w / 2 + f.x - fw / 2, floorY - fh, fw, fh, rank + 1, focused = false)
                    if (f.dim > 0f) drawRoundRect(Color.Black, Offset(w / 2 + f.x - fw / 2, floorY - fh), Size(fw, fh), r, alpha = f.dim)
                }
                if (look.orbitContinue) {
                    val kw = cw * Fan.CONTINUE
                    val kh = ch * Fan.CONTINUE
                    val kx = w / 2 + Fan.continueX(5, cw) - kw / 2
                    tile(kx, floorY - kh, kw, kh, 6)
                    drawCircle(t.mint, 2.6f * u, Offset(kx + kw - 4 * u, floorY - 4 * u))
                    bar(kx + kw * 0.2f, floorY - kh - 4.5f * u, kw * 0.6f, t.mint, 2.2f)
                }
                val dw = w * 0.34f
                drawRoundRect(t.card.copy(alpha = 0.5f), Offset((w - dw) / 2, h - 10.5f * u), Size(dw, 8 * u), CornerRadius(4 * u))
                for (i in 0 until 5) drawCircle(accents[(i + 2) % accents.size].copy(alpha = 0.8f), 2.4f * u, Offset((w - dw) / 2 + dw * (i + 0.5f) / 5, h - 6.5f * u))
            }
            "spotlight" -> {
                // The art across the screen fading towards the rail, the rail of covers with the middle one ringed,
                // and the panel's logo, chips, lines of story and buttons on the other side.
                val left = look.spotlightRail != "right"
                fun x(at: Float, bw: Float) = if (left) at else w - at - bw
                // The backdrop: the art (drifting while [drift] runs), the cover blurred to soft colour, or the theme dimmed.
                when (look.spotlightBackdrop) {
                    "dim" -> drawRect(Brush.radialGradient(listOf(t.card, t.backgroundDeep), Offset(w * 0.6f, h * 0.4f), w * 0.7f))
                    "blur" -> drawRect(
                        Brush.linearGradient(
                            listOf(androidx.compose.ui.graphics.lerp(t.sky, t.background, 0.45f), androidx.compose.ui.graphics.lerp(t.lavender, t.background, 0.4f), androidx.compose.ui.graphics.lerp(t.peach, t.background, 0.45f)),
                            Offset(w, 0f), Offset(0f, h),
                        ),
                    )
                    else -> {
                        val dx = kotlin.math.sin((drift?.value ?: 0f) * 2 * Math.PI).toFloat() * w * 0.08f
                        drawRect(Brush.linearGradient(listOf(t.sky, t.lavender, t.peach), Offset(w + dx, 0f), Offset(dx, h)))
                        drawCircle(t.butter.copy(alpha = 0.7f), 16 * u, Offset(w * 0.68f + dx, 30 * u))
                    }
                }
                drawRect(
                    Brush.horizontalGradient(
                        if (left) listOf(t.background, t.background.copy(alpha = 0.2f), t.background.copy(alpha = 0.55f))
                        else listOf(t.background.copy(alpha = 0.55f), t.background.copy(alpha = 0.2f), t.background),
                    ),
                )
                val rw = w * 0.22f
                val tw = rw * 0.5f
                bar(x(rw * 0.2f, rw * 0.6f), 5 * u, rw * 0.6f, t.text, 3f)
                for (i in -2..2) {
                    val s = if (i == 0) 1.25f else 1f
                    val th = tw * 1.3f * s
                    val cy = h * 0.55f + i * 25 * u
                    tile(x((rw - tw * s) / 2, tw * s), cy - th / 2, tw * s, th, i + 3, focused = i == 0)
                }
                val px = w * 0.52f
                val pw = w * 0.42f
                bar(x(px, pw * 0.7f), 26 * u, pw * 0.7f, t.text, 8f)
                for (i in 0 until 3) drawRoundRect(accents[(i + 1) % accents.size], Offset(x(px + i * 13 * u, 11 * u), 40 * u), Size(11 * u, 4 * u), CornerRadius(2 * u))
                for (i in 0 until 4) bar(x(px, pw * (if (i == 3) 0.6f else 1f)), (50 + i * 6) * u, pw * (if (i == 3) 0.6f else 1f), t.muted, 2.5f)
                for (i in 0 until 3) bar(x(px + i * 16 * u, 12 * u), 78 * u, 12 * u, t.text, 3f)
                for (i in 0 until 4) drawCircle(accents[i % accents.size], 2.4f * u, Offset(x(px + 2.4f * u + i * 12 * u, 0f), 89 * u))
            }
            "stage" -> {
                // The highlighted game's art fading in towards the end, the strip of short names on top, the game's
                // words above the row and the row of covers, the second one big and ringed, the group's name under it.
                when (look.stageBackdrop) {
                    "dim" -> drawRect(Brush.radialGradient(listOf(t.card, t.backgroundDeep), Offset(w * 0.6f, h * 0.4f), w * 0.7f))
                    "blur" -> drawRect(
                        Brush.linearGradient(
                            listOf(androidx.compose.ui.graphics.lerp(t.peach, t.background, 0.45f), androidx.compose.ui.graphics.lerp(t.sky, t.background, 0.4f)),
                            Offset(w, 0f), Offset(0f, h),
                        ),
                    )
                    else -> {
                        val dx = kotlin.math.sin((drift?.value ?: 0f) * 2 * Math.PI).toFloat() * w * 0.06f
                        drawRect(Brush.linearGradient(listOf(t.peach, t.lavender, t.sky), Offset(w + dx, 0f), Offset(dx, h)))
                        drawCircle(t.butter.copy(alpha = 0.7f), 15 * u, Offset(w * 0.72f + dx, 26 * u))
                    }
                }
                drawRect(Brush.horizontalGradient(listOf(t.background, t.background.copy(alpha = 0.15f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, t.background), h * 0.45f, h))
                val sw = w * 0.5f
                drawRoundRect(t.card.copy(alpha = 0.85f), Offset((w - sw) / 2, 3 * u), Size(sw, 8 * u), CornerRadius(4 * u))
                val chip = (sw - 8 * u) / 5
                for (i in 0 until 5) drawRoundRect(if (i == 2) accents[1] else t.muted.copy(alpha = 0.5f), Offset((w - sw) / 2 + 4 * u + i * chip, 4.5f * u), Size(chip - 2 * u, 5 * u), CornerRadius(2.5f * u))
                bar(8 * u, 17 * u, w * 0.3f, t.text, 7f)
                bar(8 * u, 27 * u, w * 0.22f, accents[1], 3f)
                bar(8 * u, 33 * u, w * 0.36f, t.muted, 2.5f)
                bar(8 * u, 38 * u, w * 0.3f, t.muted, 2.5f)
                bar(8 * u, 44 * u, w * 0.16f, t.mint, 2.5f)
                val ch = h * when (look.stageCovers) { "s" -> 0.22f; "l" -> 0.32f; else -> 0.27f }
                val cw = ch * when (look.cardShape) { "portrait" -> 0.72f; "landscape" -> 1.45f; else -> 1f }
                val base = h - 10 * u
                for (i in 0 until 9) {
                    val s = if (i == 1) 1.18f else 1f
                    val x = 8 * u + i * (cw + 3 * u) - (cw * s - cw) / 2 + if (i > 1) (cw * 0.18f) / 2 else 0f
                    if (x > w) break
                    tile(x, base - ch * s, cw * s, ch * s, i + 1, focused = i == 1)
                }
                bar(8 * u, h - 6 * u, w * 0.2f, t.text, 2.5f)
            }
            "view-carousel" -> {
                val cw = 44 * u
                for (d in listOf(-2, -1, 1, 2)) {
                    val s = 1f - 0.22f * kotlin.math.abs(d)
                    val tw = cw * s
                    tile(w / 2 + d * cw * 0.7f - tw / 2, 12 * u + (cw - tw) / 2, tw, tw, d + 3)
                }
                tile(w / 2 - cw / 2, 12 * u, cw, cw, 0, focused = true)
                bar(w / 2 - w * 0.17f, 66 * u, w * 0.34f, t.text, 5f)
                bar(w / 2 - w * 0.12f, 75 * u, w * 0.24f, t.muted)
            }
            "view-shelf" -> {
                // Two shelves of spines, one game turned out to show its cover, in the bookcase Shelf look chooses: warm
                // wood, matte boards in the theme's colours over a back panel, or open (only a thin line).
                val open = look.shelfLook == ShelfLooks.OPEN
                val wood = when (look.shelfLook) { ShelfLooks.MATTE -> t.cardHigh; ShelfLooks.OPEN -> t.muted.copy(alpha = 0.6f); else -> Color(0xFF8A5A34) }
                when (look.shelfLook) {
                    ShelfLooks.MATTE -> drawRoundRect(t.card.copy(alpha = 0.8f), Offset(3 * u, 4 * u), Size(w - 6 * u, 84 * u), CornerRadius(3 * u))
                    ShelfLooks.OPEN -> Unit
                    else -> drawRoundRect(Color(0xFF4A2F1C), Offset(3 * u, 4 * u), Size(w - 6 * u, 84 * u), CornerRadius(3 * u))
                }
                for (row in 0 until 2) {
                    val top = 8 * u + row * 42 * u
                    for (i in 0 until 12) {
                        val x0 = 8 * u + i * 9 * u + if (i > 1) 20 * u else 0f
                        if (i == 2 && row == 0) tile(8 * u + 2 * 9 * u, top, 26 * u, 32 * u, 0, focused = true)
                        else tile(x0, top + 2 * u, 7 * u, 30 * u, row * 5 + i)
                    }
                    drawRoundRect(wood, Offset(4 * u, top + 33 * u), Size(w - 8 * u, if (open) 1.2f * u else 4 * u), CornerRadius(1.5f * u))
                }
            }
            "view-case" -> {
                // Cartridges in rows on a dark foam tray.
                drawRoundRect(Color(0xFF26262C), Offset(4 * u, 4 * u), Size(w - 8 * u, 84 * u), CornerRadius(6 * u))
                val cols = 7
                val cw = (w - 20 * u - 3 * u * (cols - 1)) / cols
                for (row in 0 until 3) for (c in 0 until cols) tile(10 * u + c * (cw + 3 * u), 9 * u + row * 26 * u, cw, 21 * u, row + c, focused = row == 0 && c == 3)
            }
            "view-grid" -> {
                val cols = 6
                val gap = 3 * u
                val tw = (w - 12 * u - gap * (cols - 1)) / cols
                for (row in 0 until 3) for (c in 0 until cols) tile(6 * u + c * (tw + gap), 6 * u + row * (tw + gap), tw, tw, row + c, focused = row == 0 && c == 1)
            }
            else -> { // shelves
                // As many as the width takes, from edge to edge: covers keep their shape, the wide cards take up what is left.
                fun shelf(y: Float, tw: Float, high: Float, from: Int, wide: Boolean = false) {
                    val room = w - 12 * u
                    val gap = 3 * u
                    val n = ((room + gap) / (tw + gap)).toInt().coerceAtLeast(2)
                    val each = if (wide) (room - gap * (n - 1)) / n else tw
                    val step = if (wide) each + gap else (room - tw) / (n - 1)
                    for (i in 0 until n) tile(6 * u + i * step, y, each, high, i + from, focused = i == 0 && from == 0)
                }
                bar(6 * u, 6 * u, w * 0.2f, t.mint)
                shelf(12 * u, 16 * u, 16 * u, 0)
                bar(6 * u, 34 * u, w * 0.18f, t.lavender)
                shelf(40 * u, 35 * u, 18 * u, 2, wide = true)
                bar(6 * u, 64 * u, w * 0.2f, t.peach)
                shelf(70 * u, 18 * u, 18 * u, 1)
            }
        }
    }
}

/**
 * Icon art: the one place that says where every system's icon, hero and logo come from. There are four sources
 * underneath (real art from the web, one of Tandem's sets, a pack's art, the drawn icons) and they are looked up in
 * that order (ThemePacks.systemIcon), so an option here clears the sources above its own: what is picked is what
 * shows, by construction. A system's own choice (its Edit › Look) still comes first.
 */
internal object IconArt {
    const val THEME = "theme"

    fun web(style: String) = "web:$style"
    fun set(id: String) = "set:$id"
    fun pack(id: String) = "pack:$id"
    fun drawn(id: String) = "drawn:$id"

    /** The option [look] amounts to; [themeHasArt]: the theme in use brings art of its own. */
    fun current(look: Look, themeStyle: String, themeHasArt: Boolean): String = when {
        look.systemArt != null -> web(look.systemArt)
        io.github.zahakj.tandem.data.ArtSets.isSet(look.artSet) -> set(look.artSet!!)
        look.iconPack == ThemePacks.ICONS_DRAWN -> drawn(look.iconStyle ?: themeStyle)
        look.iconPack == "auto" -> if (look.iconStyle != null && !themeHasArt) drawn(look.iconStyle) else THEME // tx-ok: an option id
        else -> pack(look.iconPack)
    }

    /** [look] with option [id] on: its own source set, every source that would hide it cleared (IconLook.put). */
    fun put(look: Look, id: String): Look = look.withIcons(look.icons().put(id))

    private fun missing(): Boolean = io.github.zahakj.tandem.Libraries.all.orEmpty().any { io.github.zahakj.tandem.data.SystemArtFetch.options(it.platform.id).isEmpty() }

    /** Real art was chosen for good: what is missing for it is downloaded now (asked first on mobile data, never in private mode). */
    fun kept() {
        if (Store.settings.look.systemArt == null || io.github.zahakj.tandem.data.SystemArtFetch.running || !missing()) return
        SystemArtUi.fetch()
    }

    fun row(look: Look, base: ThemeSpec): SettingRow {
        val themeArt = ThemePacks.byId(look.theme)?.art?.takeIf { it.iconCount > 0 }
        val packs = ThemePacks.iconSources().filter { it.first != "auto" && it.first != ThemePacks.ICONS_DRAWN } // tx-ok: an option id
        val now = current(look, base.iconStyle.id, themeArt != null)
        val run = io.github.zahakj.tandem.data.SystemArtFetch.run?.takeIf { !it.finished }
        io.github.zahakj.tandem.data.SystemArtFetch.revision
        val have = io.github.zahakj.tandem.Libraries.all.orEmpty().any { io.github.zahakj.tandem.data.SystemArtFetch.options(it.platform.id).isNotEmpty() }
        val webLine = when {
            run != null -> Tx.s(R.string.look_icon_art_fetching, run.done, run.total)
            have -> Tx.s(R.string.look_icon_art_web)
            else -> Tx.s(R.string.look_icon_art_web_fetch)
        }
        val options = listOf(THEME to Tx.s(R.string.look_icon_art_theme)) +
            io.github.zahakj.tandem.data.SystemArt.styles.map { web(it) to SystemArtUi.styleLabel(it) } +
            ArtSet.entries.map { set(it.id) to it.label } +
            packs.map { pack(it.first) to it.second } +
            IconStyle.entries.map { drawn(it.id) to it.label } +
            (if (now.startsWith("pack:") && packs.none { pack(it.first) == now }) listOf(now to now.removePrefix("pack:")) else emptyList())
        val details = options.associate { (id, _) ->
            id to when {
                id == THEME -> Tx.s(R.string.look_icon_art_theme_detail)
                id.startsWith("web:") -> webLine
                id.startsWith("set:") -> Tx.s(R.string.look_icon_art_set)
                id.startsWith("pack:") -> Tx.s(R.string.look_icon_art_pack)
                else -> Tx.s(R.string.look_icon_art_drawn)
            }
        }
        val row = choice(
            Tx.s(R.string.look_icon_art), Glyph.Image, Palette.Accent, Tx.s(R.string.look_icon_art_help),
            options, now,
            look = { id -> IconArtScene(id, base, themeArt) },
            details = details,
            en = "Icon art",
        ) { id ->
            if (id == current(Store.allSettings.look, base.iconStyle.id, themeArt != null)) return@choice
            updateLook { put(it, id) }
            if (id.startsWith("set:")) SetArt.warmLibrary()
            // Picked for good (Settings): the Studio asks when the option is kept, not as the highlight passes.
            if (!Studio.open) kept()
        }
        return row.copy(
            value = if (run != null && now.startsWith("web:")) listOf(row.value, "${run.done}/${run.total}").joinParts() else row.value,
            keywords = "system icons consoles drawn icon style icons from art set real art fetch download photos logos fanart pack pixel neon ${Tx.s(R.string.look_icon_art_words)}",
        )
    }

    /** Nothing but Tandem's own tiles on the icon grid and the Spotlight: no set, no style and no pack. */
    private fun plainTiles(look: Look, base: ThemeSpec): Boolean = look.iconStyle == null && current(look, base.iconStyle.id, ThemePacks.byId(look.theme)?.art?.let { it.iconCount > 0 } == true) == THEME

    /** What a system's tile shows while no other art is on: letters, or its drawing. */
    fun tiles(look: Look, base: ThemeSpec): SettingRow? {
        if (!plainTiles(look, base)) return null
        return choice(
            Tx.s(R.string.look_tiles), Glyph.Grid, Palette.Peach, Tx.s(R.string.look_tiles_help),
            listOf(Ids.LETTERS to Tx.s(R.string.look_tiles_letters), "machine" to Tx.s(R.string.look_tiles_picture), "named" to Tx.s(R.string.look_tiles_named)), look.tileArt ?: Ids.LETTERS, // tx-ok: option ids
            look = { v -> ThreeSystems { id, short, side ->
                Box(Modifier.size(side).clip(rounded(side * 0.2f))) { TileArtView(plainSystemArt(id, short, SystemColors.of(id), drawn = null, tiles = v.takeIf { it != Ids.LETTERS }), side) }
            } },
            en = "Tiles show",
        ) { v -> updateLook { it.copy(tileArt = v.takeIf { x -> x != Ids.LETTERS }) } }.copy(keywords = "monogram letters names consoles machine picture tiles system")
    }

    /** What Tandem draws for a system, wherever it draws one. */
    fun drawings(look: Look, base: ThemeSpec): SettingRow? {
        val now = current(look, base.iconStyle.id, false)
        // A pack's or the web's pictures show what they show, and letters have no drawing.
        if (now.startsWith("web:") || now.startsWith("pack:") || (look.tileArt == null && look.homeLayout == "grid" && plainTiles(look, base))) return null
        val set = look.artSet?.takeIf { now.startsWith("set:") }
        return choice(
            Tx.s(R.string.look_drawings), Glyph.Cartridge, Palette.Mint, Tx.s(R.string.look_drawings_help),
            ArtSubject.entries.map { it.id to it.label }, look.artSubject ?: ArtSubject.Machine.id,
            look = { v -> ThreeSystems { id, short, side ->
                val subject = ArtSubject.of(v) ?: ArtSubject.Machine
                Box(Modifier.size(side).clip(rounded(side * 0.2f))) {
                    if (set != null) SetIconPreview(set, id, short, subject = subject)
                    else TileArtView(plainSystemArt(id, short, SystemColors.of(id), tiles = Store.settings.look.tileArt ?: "named", subject = v, style = io.github.zahakj.tandem.data.FolderStyle.DEFAULT), side)
                }
            } },
            en = "Drawings show",
        ) { v ->
            updateLook { it.copy(artSubject = v.takeIf { x -> x != ArtSubject.Machine.id }) }
            SetArt.warmLibrary()
        }.copy(keywords = "console machine games cartridge disc controller gamepad silhouette simple shape drawings")
    }
}

/** Three of your systems, whole however low the picture. */
@Composable
private fun ThreeSystems(icon: @Composable (id: String, short: String, side: Dp) -> Unit) {
    // Those with a controller of their own first, so every option looks different.
    val systems = previewSystems(12).sortedByDescending { ConsoleArt.has(it.first, ArtSubject.Controller) }.take(3)
    val stage = LocalStage.current
    val thumb = LocalThumb.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().then(if (stage) Modifier else Modifier.background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep)))), contentAlignment = Alignment.Center) {
        // On a stage as large as it has room for; in a strip, two of them.
        val side = (if (thumb) minOf(maxHeight - 8.dp, (maxWidth - 14.dp) / 2) else minOf(if (stage) 132.dp else 76.dp, maxHeight - 12.dp, (maxWidth - 32.dp) / (if (stage) 3.5f else 3f))).coerceAtLeast(0.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(if (thumb) 6.dp else if (stage) side * 0.16f else 10.dp)) { systems.take(if (thumb) 2 else 3).forEach { (id, short) -> icon(id, short, side) } }
    }
}

/** What Icon art's option [id] makes of a few of your systems. */
@Composable
private fun IconArtScene(id: String, base: ThemeSpec, themeArt: PackArt?) {
    val v = id.substringAfter(':', "")
    when {
        id.startsWith("web:") -> WholeArtScene { WebArtScene(v, it) }
        id.startsWith("set:") -> WholeArtScene { ArtSetScene(v, it) }
        id.startsWith("drawn:") -> IconStyleScene(IconStyle.of(v) ?: base.iconStyle)
        id.startsWith("pack:") -> PackIconsScene((ThemePacks.packs.firstOrNull { it.id == v }?.art ?: ThemePacks.assetPacks.firstOrNull { it.dir.name == v }?.art), base.iconStyle)
        // Where the home shows its own tiles under the theme (the icon grid and the Spotlight), the card shows those.
        themeArt == null && Store.allSettings.look.homeLayout in PlainTileLayouts -> PlainTilesScene(Store.allSettings.look.tileArt)
        else -> PackIconsScene(themeArt, base.iconStyle)
    }
}

/** The layouts whose systems are Tandem's own tiles while no other art is on. */
private val PlainTileLayouts = setOf("grid", "spotlight")

/** Three of your systems as their own tiles: letters, or what Tiles show says. */
@Composable
private fun PlainTilesScene(tiles: String?) = ThreeSystems { id, short, side ->
    Box(Modifier.size(side).clip(rounded(side * 0.2f))) { TileArtView(plainSystemArt(id, short, SystemColors.of(id), drawn = null, tiles = tiles), side) }
}

/** A wide picture over a row of four square ones, narrowed until both fit; a low strip shows the four alone. */
@Composable
private fun WholeArtScene(scene: @Composable (Modifier) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
        if (LocalThumb.current) {
            // In a strip: two of its icons through a window, as large as the picture allows.
            val s = minOf(maxHeight, (maxWidth - 8.dp) / 2)
            Box(Modifier.size(s * 2 + 8.dp, s).clipToBounds()) { scene(Modifier.wrapContentSize(Alignment.BottomStart, unbounded = true).width(s * 4 + 24.dp)) }
            return@BoxWithConstraints
        }
        if (LocalStage.current && maxWidth > maxHeight * 1.6f) {
            // On a wide stage: the wide picture as tall as the stage, and the four icons two over two beside it, each
            // through a window on the scene.
            val h = minOf(maxHeight, (maxWidth - 12.dp) / 2.78f)
            val s = (h - 8.dp) / 2
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(h * (16f / 9f), h).clipToBounds()) { scene(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(h, s).clipToBounds()) { scene(Modifier.wrapContentSize(Alignment.BottomStart, unbounded = true).width(s * 4 + 24.dp)) }
                    Box(Modifier.size(h, s).clipToBounds()) { scene(Modifier.wrapContentSize(Alignment.BottomEnd, unbounded = true).width(s * 4 + 24.dp)) }
                }
            }
            return@BoxWithConstraints
        }
        if (maxHeight < 60.dp) {
            // The scene at its own height, seen through a window on its last row.
            val wide = minOf(maxWidth, maxHeight * 4 + 24.dp)
            Box(Modifier.width(wide).height((wide - 24.dp) / 4).clipToBounds()) { scene(Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true)) }
            return@BoxWithConstraints
        }
        // 9/16 of the width, the 8 dp between, and a quarter of what three gaps leave of the width.
        val fits = (maxHeight - 2.dp) / 0.8125f
        scene(Modifier.width(minOf(maxWidth, fits)))
    }
}

/** Three of your systems as [art] has them (a pack's pictures), drawn in [style] where it has none. */
@Composable
private fun PackIconsScene(art: PackArt?, style: IconStyle) {
    val systems = previewSystems(3).take(3)
    val stage = LocalStage.current
    val thumb = LocalThumb.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().then(if (stage) Modifier else Modifier.background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep)))), contentAlignment = Alignment.Center) {
        // Whole icons, however low the picture.
        // In a strip, two of them, as large as the picture allows.
        val side = (if (thumb) minOf(maxHeight - 8.dp, (maxWidth - 14.dp) / 2) else minOf(if (stage) 132.dp else 64.dp, maxHeight - 12.dp, (maxWidth - 32.dp) / (if (stage) 3.5f else 3f))).coerceAtLeast(0.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(if (thumb) 6.dp else if (stage) side * 0.16f else 10.dp)) {
            systems.take(if (thumb) 2 else 3).forEach { (sid, short) ->
                val file = remember(art, sid) { art?.system(ThemePacks.systemIds(sid), "icon") }
                if (file != null) AsyncImage(file, null, Modifier.size(side).clip(rounded(side * 0.19f)), contentScale = ContentScale.Crop)
                else DrawnIcon(short, Devices.of(sid), Palette.forName(sid), side, style = style, system = sid)
            }
        }
    }
}
