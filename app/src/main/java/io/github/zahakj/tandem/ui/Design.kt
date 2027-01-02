package io.github.zahakj.tandem.ui

import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.layoutId
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import kotlin.math.min

/**
 * A rounded shape whose corner is worked out from a size. A picture that has next to no room, as while a panel opens,
 * can come to a size below nothing, and a corner below zero is an error when it is laid out: that one is square.
 */
fun rounded(corner: Dp): RoundedCornerShape = RoundedCornerShape(if (corner > 0.dp) corner else 0.dp)

/**
 * Tandem's colours. They come from the live theme ([Themes.live]), so every screen follows theme changes. The
 * default theme, Pastel Night, is a soft night sky with pastel accents.
 */
object Palette {
    val Night get() = Themes.live.background
    val NightDeep get() = Themes.live.backgroundDeep
    val Card get() = Themes.live.card
    val CardHigh get() = Themes.live.cardHigh
    val Peach get() = Themes.live.peach
    val Mint get() = Themes.live.mint
    val Lavender get() = Themes.live.lavender
    val Sky get() = Themes.live.sky
    val Butter get() = Themes.live.butter
    val Text get() = Themes.live.text
    val Muted get() = Themes.live.muted
    /** Text on top of a bright accent tile. */
    val OnAccent get() = Themes.live.onAccent
    /** The theme's (or the user's own) main accent. */
    val Accent get() = Themes.live.accent
    val accents get() = Themes.live.accents

    /** The fill of a chip laid over artwork ([darkChip]). */
    val Chip get() = chipFill(Themes.live)
    /** Plain words and glyphs on a [Chip]: white on a dark theme, the theme's text on a light one. */
    val OnChip get() = chipInk(Themes.live)

    /** The standard card shape for the current theme. */
    val cardShape: Shape get() = RoundedCornerShape(Themes.live.corner.dp)

    /** A stable pastel for anything with a name, so each system and folder keeps its own colour. */
    fun forName(name: String): Color = accents[(name.hashCode() and 0x7fffffff) % accents.size]

    /** The highlight colour for an item whose own colour is [own]: its own, or the accent if the user prefers that. */
    /** [color] as it is, or shifted towards the text colour until it reads on the theme's background (light themes). */
    fun readable(color: Color): Color = Themes.readableOn(color, Themes.live)

    /**
     * [color] as body text (4.5:1) on [surface] of the live theme, over any wallpaper: for a colour from elsewhere,
     * such as another theme's accent shown on a card of this one.
     */
    fun textOn(color: Color, surface: Color = Themes.live.card): Color = Contrast.readable(color, surface, Themes.live.text)

    fun highlightFor(own: Color): Color = if (Store.settings.look.highlightColor == "accent") Accent else own
}

/**
 * A chip over artwork in [t]: its deepest ground, see-through enough to belong to the picture. A light theme's is
 * more solid, so its deep accents and dark words keep their contrast over dark art.
 */
internal fun chipFill(t: ThemeSpec): Color = t.backgroundDeep.copy(alpha = if (t.dark) 0.78f else 0.92f)

/** Plain words on [chipFill]. */
internal fun chipInk(t: ThemeSpec): Color = if (t.dark) Color.White else t.text

/**
 * Words on a tile filled with [fill], a colour mixed with the theme's ground. A dark theme keeps [light] (white, or a
 * tint of it) wherever it stands out as a bold label (3:1), as it always drew; a light theme, whose tile is pale, takes
 * it only at 4.5:1 and otherwise shifts it towards the theme's text until it reads as body text.
 */
internal fun inkOn(fill: Color, light: Color, t: ThemeSpec): Color {
    val f = Contrast.over(fill, t.background.copy(alpha = 1f))
    val c = light.copy(alpha = 1f)
    if (Contrast.ratio(c, f) >= (if (t.dark) Contrast.LARGE else Contrast.BODY)) return light
    for (i in 1..10) { val m = lerp(c, t.text.copy(alpha = 1f), i / 10f); if (Contrast.ratio(m, f) >= Contrast.BODY) return m }
    return if (Contrast.ratio(Color.White, f) >= Contrast.ratio(Color.Black, f)) Color.White else Color.Black
}

/**
 * The highlight ring around an item whose highlight colour is [color]. A dark theme draws it as it always did: the
 * colour lightened towards white by [lighten]. A light theme has pale grounds a lightened ring melts into, so there
 * the colour itself is deepened towards the theme's text until it stands out (3:1) from every surface.
 */
internal fun ringFor(color: Color, t: ThemeSpec, lighten: Float = 0f): Color {
    if (t.dark) return if (lighten > 0f) lerp(color, Color.White, lighten) else color
    val surfaces = Themes.surfaces(t)
    fun ok(c: Color) = surfaces.all { Contrast.ratio(c, it) >= Contrast.LARGE }
    val c = color.copy(alpha = 1f)
    if (ok(c)) return c
    for (i in 1..10) { val m = lerp(c, t.text.copy(alpha = 1f), i / 10f); if (ok(m)) return m }
    return t.text
}

/** The letter on a button badge filled with [badge]: the theme's own ink on an accent where it reads, else black or white. */
internal fun badgeInk(badge: Color, t: ThemeSpec): Color = Themes.onAccentFor(Contrast.over(badge, t.background.copy(alpha = 1f)), t)

private fun nunito(weight: Int) = Weighted(R.font.nunito, FontWeight(weight))

val Nunito = FontFamily(nunito(400), nunito(600), nunito(700), nunito(800), nunito(900))

/*
 * Type in every language. Nunito has Latin (and Cyrillic, Vietnamese) only; Arabic, Japanese and Chinese letters
 * fall back, glyph by glyph, to Android's own fonts (Noto), so a title mixing a Latin game name with Japanese keeps
 * Nunito for the name and never shows empty boxes. Every style has a fixed line height (Material's), so a taller
 * fallback font doesn't push lines apart or move baselines. What the styles do need is the language: it picks the
 * Japanese or the Simplified Chinese shapes of the characters both share (and their line-breaking rules), which
 * otherwise follow Android's language instead of Tandem's. See tandemTypography.
 */
/**
 * The type. In right to left every style is aligned right: text aligned to its start follows its own direction, so a
 * Latin game title or file name in an Arabic row would hug the left of its slot while the row runs from the right.
 * Text centred or aligned on purpose says so itself and keeps that. Left to right adds nothing.
 */
internal fun tandemTypography(locales: androidx.compose.ui.text.intl.LocaleList, rtl: Boolean, family: FontFamily = Nunito) = Typography().let { t ->
    // Japanese breaks a line between phrases (Android 13+), not between any two characters: 「見た目と / 雰囲気」, never
    // 「見た目と雰囲 / 気」. Other languages keep Compose's own breaking.
    val ja = locales.firstOrNull()?.language == "ja"
    val phrases = androidx.compose.ui.text.style.LineBreak.Paragraph.copy(wordBreak = androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase)
    fun TextStyle.n() = copy(fontFamily = family, localeList = locales)
        .let { if (ja) it.copy(lineBreak = phrases) else it }
        .let { if (rtl) it.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Right) else it }
    Typography(
        displaySmall = t.displaySmall.n().copy(fontWeight = FontWeight.Black, fontSize = 30.sp),
        headlineSmall = t.headlineSmall.n().copy(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp),
        titleLarge = t.titleLarge.n().copy(fontWeight = FontWeight.ExtraBold, fontSize = 18.sp),
        titleMedium = t.titleMedium.n().copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
        titleSmall = t.titleSmall.n().copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
        bodyLarge = t.bodyLarge.n().copy(fontSize = 15.sp),
        bodyMedium = t.bodyMedium.n().copy(fontSize = 13.sp, lineHeight = 18.sp),
        bodySmall = t.bodySmall.n().copy(fontSize = 11.sp),
        labelLarge = t.labelLarge.n().copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
        labelMedium = t.labelMedium.n().copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
        labelSmall = t.labelSmall.n().copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
    )
}

/** True inside a [SwapStage], whose wallpaper sits behind the content. */
val LocalOnStage = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Tandem's colours, type and direction for [content], on the theme's ground filling the window; [bare] leaves the ground
 * out and the size to the content (a small window of its own, such as the capture notice: CaptureNotice.kt).
 */
@Composable
fun TandemTheme(bare: Boolean = false, content: @Composable () -> Unit) {
    val t = Themes.live
    val scheme = if (t.dark) {
        darkColorScheme(
            primary = t.accent, secondary = t.peach, tertiary = t.lavender,
            background = t.background, surface = t.background, onBackground = t.text, onSurface = t.text,
        )
    } else {
        lightColorScheme(
            primary = t.accent, secondary = t.peach, tertiary = t.lavender,
            background = t.background, surface = t.background, onBackground = t.text, onSurface = t.text,
        )
    }
    // Android 13's per-app language (Android's Settings › Apps › Tandem › Language, `cmd locale set-app-locales`)
    // arrives as this window's configuration changing, which the process-wide callback in Lang can miss: without
    // this the words changed and the layout stayed left to right until Tandem restarted. Only a change: a new theme
    // (a swap's wallpaper, a popup) doesn't ask Android again.
    val locales = androidx.compose.ui.platform.LocalConfiguration.current.locales
    val seen = remember { arrayOf(locales) }
    LaunchedEffect(locales) { if (seen[0] != locales) { seen[0] = locales; io.github.zahakj.tandem.Lang.sync() } }
    // Tandem's language (Tx.kt): the type's locale, and the layout direction (right to left for Arabic).
    val locale = io.github.zahakj.tandem.Lang.locale
    val direction = io.github.zahakj.tandem.Lang.layoutDirection
    // What is highlighted was put into words when it was highlighted: said again once the screens have the new language.
    val revision = io.github.zahakj.tandem.Lang.revision.intValue
    val spoken = remember { intArrayOf(revision) }
    LaunchedEffect(revision) {
        if (spoken[0] == revision) return@LaunchedEffect
        spoken[0] = revision
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        io.github.zahakj.tandem.Selection.again()
    }
    // The type chosen in the Studio (Type.kt); Tandem's own unless another was picked.
    val font = Store.settings.look.font ?: t.font
    val typography = remember(locale, direction, font) {
        tandemTypography(androidx.compose.ui.text.intl.LocaleList(locale.toLanguageTag()), direction == androidx.compose.ui.unit.LayoutDirection.Rtl, Fonts.family(font))
    }
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = scheme, typography = typography) {
            // On a screen stage the wallpaper (picture, video or drawn backdrop) is already behind everything, so the
            // theme only sets colours and type; painting its background here would cover the wallpaper.
            if (bare) CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides t.text) { content() }
            else Surface(Modifier.fillMaxSize(), color = if (LocalOnStage.current) Color.Transparent else t.background, contentColor = t.text) {
                content()
            }
        }
    }
}

/** Slowly drifting pastel blobs behind everything; [tint] nudges them toward the highlighted item's colour. */
@Composable
fun AnimatedBackdrop(tint: Color = Palette.Lavender, modifier: Modifier = Modifier) =
    Backdrop(BackdropStyle.Blobs, tint, modifier)

/**
 * The frames Pip's blinks and glances run on. On an open popup itself (beside the Start panel): the display's, as the
 * ambient clock stands still while a popup covers the screens ([Ambient.covered]) and its blinks never got a frame.
 * A blink is ten frames every few seconds.
 */
private fun pipFrames(onPopup: Boolean): kotlin.coroutines.CoroutineContext =
    if (onPopup) kotlin.coroutines.EmptyCoroutineContext else AmbientFrames

/**
 * Pip, Tandem's mascot: a tiny two-screen handheld with a face. It bobs gently and blinks now and then.
 * [mood] changes its expression: 0 = happy, 1 = excited (sparkly eyes), 2 = sleepy, 3 = worried (raised brows, a
 * small frown). Not [alive], it is a mark: no blink, no glance.
 */
@Composable
fun Pip(size: Dp, modifier: Modifier = Modifier, mood: Int = 0, bounce: Boolean = true, alive: Boolean = true) {
    // Pip reacts: a glance the way you move, a happy hop when a game starts, sleepy eyes in the small hours.
    // A Pip on a hidden screen (a kept screen, the top bar while it's away) doesn't glance: its animation would still
    // make the whole window draw again. Nor does one on a screen behind a popup: the popup blurs that screen, and
    // every frame of a glance there meant blurring the whole screen again.
    val layer = LocalLayer.current
    val behindPopup = !LocalInScreensaver.current && (layer == null || layer is KeptLayer) && (Layers.top != null || Nav.overlayOpen)
    val awake = rememberResumed() && !behindPopup && alive
    val onPopup = layer != null && layer !is KeptLayer && Layers.isOpen(layer)
    // Glances and blinks run on AmbientFrames: on every frame while Tandem is in use, on the ambient clock's ticks once
    // idle, so they never add frames of their own between the idle motion's.
    val lookX = remember { Animatable(0f) }
    val lookY = remember { Animatable(0f) }
    val toX = if (awake) PipMind.lookX else 0f
    val toY = if (awake) PipMind.lookY else 0f
    LaunchedEffect(toX) { kotlinx.coroutines.withContext(pipFrames(onPopup)) { lookX.animateTo(toX, androidx.compose.animation.core.spring(0.6f, 400f)) } }
    LaunchedEffect(toY) { kotlinx.coroutines.withContext(pipFrames(onPopup)) { lookY.animateTo(toY, androidx.compose.animation.core.spring(0.6f, 400f)) } }
    val hop = remember { Animatable(0f) }
    LaunchedEffect(PipMind.cheers) {
        if (PipMind.cheers == 0 || Themes.still || !alive) return@LaunchedEffect
        hop.snapTo(0f); hop.animateTo(1f, tween(170)); hop.animateTo(0f, androidx.compose.animation.core.spring(0.35f, 300f))
    }
    val night = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) in 1..5 }
    @Suppress("NAME_SHADOWING") val mood = if (mood == 0 && night && alive) 2 else mood
    // The bob runs on the shared ambient clock's "lively" time (Ambient.kt): read only in the layer below, and it
    // rests once Tandem has been idle for a while (blinks and glances carry on).
    val bobbing = rememberAmbient(bounce && !Themes.still, livelyOnly = true)
    // Blinks every two to four seconds, never in step with another Pip, and now and then twice in a row. Runs
    // wherever Pip is drawn (top screen, bottom screen, panels, menus), only while that screen is showing.
    val blinkAnim = remember { Animatable(1f) }
    val still = Themes.still
    LaunchedEffect(still, awake, onPopup) {
        if (still || !awake) { blinkAnim.snapTo(1f); return@LaunchedEffect }
        val rnd = java.util.Random()
        kotlinx.coroutines.delay(400L + rnd.nextInt(2200))
        while (true) {
            // Once Tandem has settled (half a minute idle) Pip rests with its eyes open, until the next input.
            if (Ambient.settled) androidx.compose.runtime.snapshotFlow { Ambient.settled }.first { !it }
            val times = if (rnd.nextInt(5) == 0) 2 else 1
            kotlinx.coroutines.withContext(pipFrames(onPopup)) {
                repeat(times) { i ->
                    blinkAnim.animateTo(0.08f, tween(65))
                    blinkAnim.animateTo(1f, tween(95))
                    if (i < times - 1) kotlinx.coroutines.delay(110)
                }
            }
            // Calmer once idle: every blink is a few frames of its screen.
            kotlinx.coroutines.delay(if (Ambient.idleNow()) 4000L + rnd.nextInt(3000) else 2000L + rnd.nextInt(2000))
        }
    }
    Canvas(modifier.size(size).graphicsLayer { translationY = (if (bobbing) -Ambient.pingPong(1400, lively = true) * size.toPx() * 0.06f else 0f) - hop.value * size.toPx() * 0.22f; rotationZ = hop.value * 6f }) {
        drawPip(lookX.value, lookY.value, if (still) 1f else blinkAnim.value, mood)
    }
}

/** Pip itself, one drawing for everywhere: [open] is how far its eyes are, [mood] 2 sleeps and 3 worries. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPip(lookX: Float, lookY: Float, open: Float, mood: Int) {
    val w = size.width
    val h = size.height
    val r = CornerRadius(w * 0.14f)
    val top = Size(w * 0.84f, h * 0.44f)
    val bottom = Size(w * 0.72f, h * 0.36f)
    val topAt = Offset((w - top.width) / 2, h * 0.04f)
    val bottomAt = Offset((w - bottom.width) / 2, h * 0.56f)
    // Pip keeps its own dark screens even in light themes, so its face always reads.
    val screen = if (Themes.live.dark) Palette.NightDeep else Palette.Text
    val screen2 = if (Themes.live.dark) Palette.Night else Palette.Text.copy(alpha = 0.85f)
    val face = if (Themes.live.dark) Palette.Text else Palette.Night
    // Hinge
    drawRoundRect(Palette.Lavender.copy(alpha = 0.7f), Offset(w * 0.3f, h * 0.47f), Size(w * 0.4f, h * 0.1f), CornerRadius(w * 0.05f))
    // Body halves
    drawRoundRect(Palette.Mint, topAt, top, r)
    drawRoundRect(Palette.Sky, bottomAt, bottom, r)
    // Screens
    val inset = w * 0.07f
    drawRoundRect(screen, topAt + Offset(inset, inset), Size(top.width - 2 * inset, top.height - 2 * inset), CornerRadius(w * 0.08f))
    drawRoundRect(screen2, bottomAt + Offset(inset, inset * 0.8f), Size(bottom.width - 2 * inset, bottom.height - 1.6f * inset), CornerRadius(w * 0.07f))
    // Face on the top screen
    val eyeY = topAt.y + top.height * 0.48f
    val eyeDx = top.width * 0.2f
    val cx = w / 2
    // Big round eyes (white) with large dark pupils that travel far, so glances read even when Pip is small.
    val eyeR = w * 0.068f
    for (side in listOf(-1, 1)) {
        val c = Offset(cx + side * eyeDx + lookX * eyeR * 0.25f, eyeY + lookY * eyeR * 0.2f)
        val pupil = Offset(lookX * eyeR * 0.5f, lookY * eyeR * 0.4f)
        when {
            mood == 2 -> drawLine(face, c - Offset(eyeR, 0f), c + Offset(eyeR, 0f), strokeWidth = w * 0.035f, cap = StrokeCap.Round)
            open < 0.35f -> drawArc(
                // A closed eye: a happy little curve, clearly visible as a blink.
                face, 10f, 160f, false, topLeft = c - Offset(eyeR, eyeR * 0.6f), size = Size(eyeR * 2, eyeR * 1.2f),
                style = Stroke(width = w * 0.035f, cap = StrokeCap.Round),
            )
            else -> {
                drawOval(face, c - Offset(eyeR, eyeR * open), Size(eyeR * 2, eyeR * 2 * open))
                drawCircle(screen, eyeR * 0.58f * open.coerceAtLeast(0.6f), c + pupil)
                // Sparkle stays put while the pupil moves, so the eye looks wet and alive.
                drawCircle(face, eyeR * 0.2f, c + pupil + Offset(eyeR * 0.22f, -eyeR * 0.24f))
            }
        }
    }
    // Cheeks and smile
    for (side in listOf(-1, 1)) {
        drawCircle(Palette.Peach.copy(alpha = 0.75f), w * 0.04f, Offset(cx + side * eyeDx * 1.55f, eyeY + w * 0.06f))
    }
    if (mood == 3) {
        // Worried: brows raised towards the middle, and a small frown instead of the smile.
        for (side in listOf(-1, 1)) {
            val bx = cx + side * eyeDx
            val by = eyeY - eyeR * 1.6f
            drawLine(face, Offset(bx + side * eyeR * 1.1f, by + eyeR * 0.35f), Offset(bx - side * eyeR * 0.9f, by - eyeR * 0.35f), strokeWidth = w * 0.028f, cap = StrokeCap.Round)
        }
        drawArc(
            face, 205f, 130f, false,
            topLeft = Offset(cx - w * 0.055f, eyeY + w * 0.075f), size = Size(w * 0.11f, w * 0.07f),
            style = Stroke(width = w * 0.03f, cap = StrokeCap.Round),
        )
    } else drawArc(
        face, 20f, 140f, false,
        topLeft = Offset(cx - w * 0.07f, eyeY + w * 0.01f), size = Size(w * 0.14f, w * 0.1f),
        style = Stroke(width = w * 0.03f, cap = StrokeCap.Round),
    )
    // D-pad and buttons on the lower half
    val padC = Offset(bottomAt.x + bottom.width * 0.27f, bottomAt.y + bottom.height * 0.52f)
    val arm = w * 0.045f
    drawRoundRect(Palette.Lavender, padC - Offset(arm * 1.5f, arm / 2), Size(arm * 3, arm), CornerRadius(arm / 3))
    drawRoundRect(Palette.Lavender, padC - Offset(arm / 2, arm * 1.5f), Size(arm, arm * 3), CornerRadius(arm / 3))
    drawCircle(Palette.Peach, w * 0.035f, Offset(bottomAt.x + bottom.width * 0.72f, padC.y - arm * 0.6f))
    drawCircle(Palette.Butter, w * 0.035f, Offset(bottomAt.x + bottom.width * 0.82f, padC.y + arm * 0.6f))
}

/** 0.3..1..0.3 every 1.7 s on the ambient clock: the Pulse highlight's strength. */
private object PulseState : State<Float> {
    override val value: Float get() = 0.3f + 0.7f * Ambient.pingPong(850)
}

/** The most a focused card may grow in total width, so large items stay inside their container. */
val MaxFocusGrowth = 14.dp

/** Room to leave around focusable items in lazy lists and grids, so a grown, glowing card is never clipped. */
val FocusPadding = 12.dp

/**
 * The card everything is built from. When highlighted it grows a little, lifts, and is marked in the theme's
 * highlight style (glow, outline, lift or pulse) in [glow]; selecting it gives a little squish.
 *
 * Growth is capped by size: a wide row grows only a couple of percent and never spills out of its panel, while a
 * small tile grows by the theme's full focus scale. All per-frame work happens in layer and draw lambdas, so a
 * focus change never recomposes the card's content. With [lifts] off it grows around its centre and stays put, for
 * buttons side by side (a lifted one looks out of line with its neighbours).
 *
 * Touch (Touch.kt): an [entry] (a game, system, collection, app, a row of a built-in app) takes two taps, the
 * first highlighting it, and a long press highlights it and presses Y. A control acts on the first tap and takes
 * the focus with it. [onLongPress] gives any card its own long press instead (an entry's replaces the Y press).
 */
/**
 * The start padding of a highlightable row (a FocusCard, a menu or lift row) in front of its leading icon: the
 * highlight ring's own thickness (it is drawn inside the card, and the theme sets how thick) plus room to breathe,
 * so a highlighted row's icon never touches its outline, on any theme. Every row with a leading icon uses it.
 */
val rowIconInset: Dp
    @Composable get() = Themes.live.highlightThickness.coerceAtLeast(2f).dp + RowIconBreathing

/** The room between the highlight ring's inner edge and a row's leading icon. */
private val RowIconBreathing = 10.dp

/**
 * How much a highlighted card [w] px wide zooms. The room a wide card may grow into follows the zoom asked for, so each
 * step shows on a card the room holds back: half of it below Lift (1.08), all of it there, and up to 10 dp more past it.
 */
private fun focusZoom(w: Float, growPx: Float, focusScale: Float, density: Float): Float {
    val room = growPx * ((focusScale - 1f) / 0.08f).coerceIn(0.5f, 1f) + ((focusScale - 1.08f) / 0.10f).coerceIn(0f, 1f) * 10f * density
    return if (w > 0f) min(focusScale, 1f + room / w) else 1f
}

/** A [FocusCard] drawn as the highlighted one though it has no focus (and makes no sound): Settings drawn ahead (SettingsAhead.kt). */
internal val LocalDrawnLit = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun FocusCard(
    modifier: Modifier = Modifier,
    glow: Color = Palette.Mint,
    shape: Shape = Palette.cardShape,
    onFocus: () -> Unit = {},
    entry: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    lifts: Boolean = true,
    /** No surface at rest: only the highlight draws one. */
    bare: Boolean = false,
    /** What it stands for is going away (a game being closed): it sinks, dims and lets go of its highlight. */
    going: Boolean = false,
    /** The most it gets wider by: less where its neighbors are near. */
    growth: Dp = MaxFocusGrowth,
    /** Given, the card has no look of its own, its content draws it (RowButton.kt); this says while it is pressed. */
    held: MutableState<Boolean>? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val theme = Themes.live
    val glowColor = Palette.highlightFor(glow)
    val interaction = remember { MutableInteractionSource() }
    val has by interaction.collectIsFocusedAsState()
    val drawnLit = LocalDrawnLit.current
    val me = remember { Any() }
    val focused = rememberLit(me, has || drawnLit)
    // Its look only: the content and the highlight's words go by [focused].
    val leaves = rememberPageLeaves()
    val lit = staysLit(focused, leaves)
    val plain = held != null
    val press = remember { mutableStateOf(false) }
    var pressed by held ?: press
    val requester = remember { FocusRequester() }
    // Set in the same focus callback as onFocus, so a long press knows when the screen has seen the new highlight.
    val hasFocus = remember { booleanArrayOf(false) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tap by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onLongPress)
    val holds = entry || onLongPress != null
    // Counted in FocusCards (per window) while it holds the focus, so a lost focus can be noticed and given back.
    var counted by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    // Its words for the details screen, asked for again when the language changes (Selection.again).
    val onFocusNow by rememberUpdatedState(onFocus)
    val say = remember { { onFocusNow() } }
    androidx.compose.runtime.DisposableEffect(view) { onDispose { if (counted) FocusCards.held(view.rootView, hasFocus, false); io.github.zahakj.tandem.Selection.gone(say) } }
    // A card on the screen itself is where Down from the top bar can go back to.
    val layer = LocalLayer.current
    val topBar = LocalTopBar.current
    val onPage = !topBar && (layer == null || layer is KeptLayer)
    val leaving = LocalScreenLeaving.current
    // A tap highlights a top-bar button on purpose (TopBarGate).
    fun tapFocus() { if (topBar) TopBarFocus.ask { requester.requestFocus() } else requester.requestFocus() }
    androidx.compose.runtime.DisposableEffect(onPage) {
        val token = Any()
        if (onPage) PageFocus.add(token, view.rootView, layer, null, null, requester)
        onDispose { PageFocus.remove(token) }
    }
    val density = LocalDensity.current
    val growPx = with(density) { growth.toPx() }
    val focusScale = theme.focusScale
    // How far the card has grown: 0 at rest, 1 highlighted, -1 on its way out; [sink]: how far it gives way to a press. The scale itself depends on the card's width
    // (wide cards grow less) and is worked out in the graphics layer from the laid-out size. (Keeping the width in
    // state made every card of a new screen compose twice: once, then again after its first measure.)
    val grow = animateFloatAsState(
        when { going -> -1f; lit -> 1f; else -> 0f }, Motion.lit(lit && !going, Motion.focus()), label = "card-scale",
    )
    val down = pressed && !plain && !Motion.still
    val sink = animateFloatAsState(if (down) 1f else 0f, Motion.press(down), label = "card-press")
    val lift = animateFloatAsState(if (lit && !going) 1f else 0f, Motion.lit(lit && !going, Motion.lift()), label = "card-lift")
    val dim = animateFloatAsState(if (going) 1f else 0f, Motion.timed(280), label = "card-leaving")
    // On the home's grid a check from outside may ask what the layer below holds (SizeWatch.kt). Nothing here reads it.
    val asked = LocalSeen.current
    if (asked != null) androidx.compose.runtime.DisposableEffect(asked, focusScale, growPx) {
        val says = { "grown %.2f, lifted %.2f, growth %.2f with %.0f px of room".format(java.util.Locale.ROOT, grow.value, lift.value, focusScale, growPx) }
        asked.layers += says
        onDispose { asked.layers -= says }
    }
    // A soft band of light sweeps across the card once the highlight has come to rest on it: not at every step past it.
    val shine = remember { Animatable(1f) }
    LaunchedEffect(focused) {
        if (focused && theme.animation != AnimationStyle.Off && !Layers.handedBack) { shine.snapTo(0f); shine.animateTo(1f, tween(650, delayMillis = 600, easing = FastOutSlowInEasing)) }
        // Left mid-sweep (a quick pass over a row of keys): the band must not stay frozen on the card.
        else shine.snapTo(1f)
    }
    val style = theme.highlight
    // The Pulse highlight breathes on the shared ambient clock (calmer once idle), read only in the draw lambda.
    val pulsing = rememberAmbient(lit && style == HighlightStyle.Pulse && theme.animation != AnimationStyle.Off)
    val pulse: State<Float>? = if (pulsing) PulseState else null
    // Always at least a 2 dp ring (the Lift style too): a shadow alone barely shows on light themes or over art.
    val thickness = with(density) { theme.highlightThickness.coerceAtLeast(2f).dp.toPx() }
    // A ring that can be seen on any theme: the item colour, pushed towards the text colour when it would melt into
    // the background, with a thin contrasting edge inside so it also reads over bright or busy art.
    val ringColor = if (!theme.dark) ringFor(glowColor, theme) else if (contrast(glowColor, theme.background) < 2.2f) lerp(glowColor, theme.text, 0.65f) else glowColor
    val edgeInk = if (ringColor.luminance() > 0.5f) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.55f)
    val hairline = with(density) { 1.dp.toPx() }
    val material = theme.material
    val text = theme.text
    val surfaceColor = theme.cardHigh
    val muted = theme.muted
    val shadowDp = when (style) { HighlightStyle.Outline -> 0f; HighlightStyle.Lift -> 14f; else -> 10f }
    val liftDp = if (!lifts) 0f else if (style == HighlightStyle.Lift) 7f else 4f
    Box(
        modifier
            .liftOrigin(shape = shape, lit = me, seen = { r ->
                // Zoomed and raised, as the layer below draws it.
                val s = if (plain) 0f else focusZoom(r.width, growPx, focusScale, density.density) - 1f
                androidx.compose.ui.geometry.Rect(r.left - r.width * s / 2, r.top - r.height * s / 2 - liftDp * density.density, r.right + r.width * s / 2, r.bottom + r.height * s / 2 - liftDp * density.density)
            })
            // A press whose release never arrived (focus moved away mid-press) must not leave the card squished.
            .onFocusChanged {
                if (it.isFocused != counted) { counted = it.isFocused; FocusCards.held(view.rootView, hasFocus, it.isFocused) }
                hasFocus[0] = it.isFocused
                if (it.isFocused && onPage) TopBarFocus.noted(requester)
                if (it.isFocused) {
                    if (Selection.hears(layer)) Selection.by(say)
                    // A card that says nothing of its own. Content that came late may hand the highlight on at once,
                    // to the item that was asked for: that one speaks for the page.
                    if (onPage && Selection.unsaid && !leaving() && (layer as? KeptLayer)?.dormant != true) {
                        if (PageAlong.leaving) Selection.answered()
                        else scope.launch { kotlinx.coroutines.delay(250); if (hasFocus[0]) Selection.answered() }
                    }
                    Sounds.landed()
                } else pressed = false
            }
            // Focus, keys and taps sit outside the lift and zoom below, so D-pad focus search measures where the
            // card really is: a lifted card made its neighbours look "below" it and Down jumped sideways.
            // A top-bar button takes the focus only by Up, from beside it or when asked (TopBarGate): never as the
            // first thing in the window when the screen's highlighted item went away.
            .then(if (topBar) Modifier.focusProperties { canFocus = TopBarFocus.mayFocus() } else Modifier)
            // Focusable even in touch mode, so a screen can highlight something before the first button press.
            .focusRequester(requester)
            .focusable(interactionSource = interaction)
            .onKeyEvent { e ->
                val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
                if (!select) return@onKeyEvent false
                // Only a release that follows a press on this card counts: the end of a press that started
                // somewhere else (a popup that just closed, the previous screen) must not select this card.
                val wasPressed = pressed
                pressed = e.type == KeyEventType.KeyDown
                if (pressed && !wasPressed && e.nativeKeyEvent.repeatCount == 0) Sounds.press()
                if (e.type == KeyEventType.KeyUp && wasPressed) { PageFrom.pressed(); onClick(); Sounds.select() }
                true
            }
            .pointerInput(entry, holds) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = {
                        val highlighted = hasFocus[0]
                        if (!highlighted) runCatching { tapFocus() }
                        // An entry's first tap only highlights it; a second one opens it.
                        if (highlighted || !entry) { tap(); Sounds.select() } else Sounds.move()
                    },
                    // A long press is never also a tap (detectTapGestures drops the tap once it fires).
                    onLongPress = if (!holds) null else { _: Offset ->
                        Touch.buzz(haptic)
                        val own = hold
                        if (own != null) { if (!hasFocus[0]) runCatching { tapFocus() }; own() }
                        else scope.launch { Touch.holdForY({ hasFocus[0] }) { runCatching { tapFocus() } } }
                    },
                )
            }
            .graphicsLayer {
                val l = if (plain) 0f else lift.value
                // One that draws itself is pressed in its own way.
                val g = if (plain) 0f else grow.value
                val maxScale = focusZoom(size.width, growPx, focusScale, this.density)
                val up = if (g >= 0f) 1f + g * (maxScale - 1f) else 1f + g * 0.05f
                val s = up + (0.95f - up) * sink.value
                scaleX = s; scaleY = s
                val end = if (focused) RowEnd.lean(this.density) else Offset.Zero
                translationX = end.x
                translationY = -l * liftDp * this.density + end.y
                this.shape = shape
                clip = false
            }
            // Inside the lift, so the shadow rises and grows with the card; only outside it (issue #56).
            .then(if (plain) Modifier else Modifier.outerShadow(shape, { (if (lifts || bare) lift.value else if (counted || drawnLit || lit && leaves()) 1f else 0f) * shadowDp * density.density }, glowColor.copy(alpha = 0.35f), glowColor.copy(alpha = 0.9f))
            .drawWithCache {
                // Shapes and brushes are built once per size or colour change, never per frame.
                val edge = shape.createOutline(size, layoutDirection, this)
                val hair = shape.createOutline(Size(size.width - hairline, size.height - hairline), layoutDirection, this)
                val ringBrush: Brush = if (style == HighlightStyle.Outline || style == HighlightStyle.Lift) SolidColor(ringColor)
                else Brush.linearGradient(listOf(text, ringColor, text))
                val edgePath = Path().apply { addOutline(edge) }
                val surface: Brush = when (material) {
                    SurfaceMaterial.Solid -> SolidColor(surfaceColor)
                    SurfaceMaterial.Frosted -> Brush.verticalGradient(listOf(surfaceColor.copy(alpha = 0.8f), surfaceColor.copy(alpha = 0.55f)))
                    SurfaceMaterial.Outlined -> SolidColor(surfaceColor.copy(alpha = 0.32f))
                }
                val rim: Color? = when (material) {
                    SurfaceMaterial.Solid -> null
                    SurfaceMaterial.Frosted -> text.copy(alpha = 0.14f)
                    SurfaceMaterial.Outlined -> muted.copy(alpha = 0.55f)
                }
                /*
                 * Both strokes are centred on the card's own edge and clipped to it, so only their inner halves show: the
                 * ring's outer curve is the card's corner at any radius (an inset copy of the shape would leave a gap).
                 */
                val ringStroke = Stroke(thickness * 2f)
                val inkStroke = Stroke((thickness + hairline) * 2f)
                val hairStroke = Stroke(hairline)
                onDrawWithContent {
                    drawOutline(edge, surface, alpha = if (bare) lift.value else 1f)
                    drawContent()
                    // Over it, not a fade of the card: that would cut its shadow and highlight off at its edges.
                    if (dim.value > 0f) drawOutline(edge, theme.background, alpha = 0.55f * dim.value)
                    if (rim != null) translate(hairline / 2f, hairline / 2f) { drawOutline(hair, rim, alpha = if (bare) lift.value else 1f, style = hairStroke) }
                    // A row of a list (it doesn't lift) hands the ring on in the frame the highlight moves: fading, the
                    // old row's ring rode along with the scroll before the new row's showed.
                    val f = (if (lifts || bare) lift.value else if (counted || drawnLit || lit && leaves()) 1f else 0f) * (pulse?.value ?: 1f)
                    val sh = shine.value
                    if (sh in 0.001f..0.999f) {
                        val w = size.width; val x = -w * 0.6f + sh * w * 2.2f
                        drawOutline(edge, Brush.linearGradient(
                            0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.22f * (1f - sh)), 1f to Color.Transparent,
                            start = androidx.compose.ui.geometry.Offset(x, 0f), end = androidx.compose.ui.geometry.Offset(x + w * 0.45f, size.height),
                        ))
                    }
                    if (f > 0.01f && thickness > 0f) {
                        clipPath(edgePath) {
                            drawOutline(edge, edgeInk, alpha = f.coerceAtMost(1f), style = inkStroke)
                            drawOutline(edge, ringBrush, alpha = f.coerceAtMost(1f), style = ringStroke)
                        }
                    }
                }
            }
            .clip(shape)),
    ) { CompositionLocalProvider(LocalInFocusCard provides true) { content(focused) } }
}

/**
 * A lift shadow cast by [shape] that is drawn only outside it. Android draws an elevation shadow under the whole caster,
 * so on a see-through card (the Frosted surface, art with clear or soft parts) it showed through the card as a dark
 * band along the inside of its edge, with square inner corners: it looked like an inner shadow or artifacting (issue
 * #56). Here an empty layer with the shape's outline casts the shadow, clipped out of the shape, and the card's own
 * content draws over it with no elevation. [elevation] (px) is read only while drawing, so a lift never recomposes.
 */
@Composable
fun Modifier.outerShadow(shape: Shape, elevation: () -> Float, ambient: Color, spot: Color): Modifier {
    val layer = rememberGraphicsLayer()
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val hole = Path().apply { addOutline(outline) }
        onDrawWithContent {
            val e = elevation()
            if (e > 0.01f && size.minDimension > 0f) {
                layer.setOutline(outline)
                layer.shadowElevation = e
                layer.ambientShadowColor = ambient
                layer.spotShadowColor = spot
                // Under a solid caster Android leaves a hole in the shadow, and for a card far from the middle of the
                // screen the hole shows beside it as a dark shape. A caster that isn't quite solid has none.
                layer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.ModulateAlpha
                layer.alpha = 0.99f
                // A layer with nothing recorded is skipped, shadow and all: a fill too faint to see keeps it drawn
                // (and it lies under the clip anyway).
                layer.record { drawPath(hole, Color.Black, alpha = 0.004f) }
                clipPath(hole, ClipOp.Difference) { drawLayer(layer) }
            }
            drawContent()
        }
    }
}

/** Stands for the button in "Hold %1$s" while the words around it are taken apart. */
private const val HOLD_BADGE = "\u0001"

/** The words before and after the button in "Hold A", either of them empty by the language; without the marks an Arabic line puts around the button. */
internal fun holdWords(): List<String> =
    Tx.s(R.string.controls_binding_hold, HOLD_BADGE).filterNot { it in '\u2066'..'\u2069' }.split(HOLD_BADGE).map { it.trim() }

/** The row of hints this is in has no room for every word ([KeyHintBar], [FitHints]). */
internal val LocalTightHints = androidx.compose.runtime.compositionLocalOf { false }

/**
 * A round controller-button badge with a label, e.g. (A) Play. Follows the chosen button prompt style.
 *
 * Tapped, it presses its button through the same path as the controller ([HintPress], Touch.kt), or runs
 * [onClick] when given (for a hint whose button isn't routed the usual way). Not [tappable] (a legend), or inside
 * a [FocusCard], it leaves taps alone. The hit area grows to Android's minimum touch target (48 dp) on its own.
 * [held]: the button has to be held for it, and the hint says so around the badge ("Hold A Clear"); a finger held on the
 * hint does the same as the button. In a row with no room it is "Hold A" alone: the highlight is on the words.
 * [worded]: no picture says it to a stranger, so it is its word, and [glyph] only in a row with no room for that.
 * [textColor] and [labelStyle] set the label's colour and type where the theme's won't do (the Plaza's dark glass).
 */
@Composable
fun ButtonHint(button: String, label: String, color: Color = Palette.Text, onClick: (() -> Unit)? = null, tappable: Boolean = true, textColor: Color = Color.Unspecified, labelStyle: androidx.compose.ui.text.TextStyle? = null, glyph: Glyph? = null, held: HoldState? = null, worded: Boolean = false) {
    // With the details on the lower screen that screen says the buttons (KeyHints.Scope). A bare button with no word
    // marks the thing it stands beside (L1 and R1 at the ends of a row of tabs) and stays there.
    if (label.isNotEmpty() && (button in LocalHintsAway.current || LocalCorner.current?.says(button) == false)) return
    val below = LocalHintSink.current
    if (below != null && label.isNotEmpty()) {
        below.Say(button) { ButtonHint(button, label, color, onClick, tappable, glyph = glyph, held = held, worded = worded) }
        return
    }
    // An everyday hint ([glyph]: search, swap, menu, zoom) shows a small picture in place of its word. Where the Button
    // hints setting asks for words it is the word, and the picture only in a row with no room for that. A screen reader
    // hears the word either way.
    val pictured = glyph != null && label.isNotEmpty() && (LocalTightHints.current || !worded && Store.settings.look.hintStyle != "words")
    val press = remember(button) { HintPress.of(button) }
    val active = tappable && !LocalInFocusCard.current && (onClick != null || press != null)
    val own by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val sink = animateFloatAsState(if (pressed) 1f else 0f, Motion.timed(if (pressed) 60 else 160), label = "hint-press")
    val touch = if (!active) Modifier else Modifier
        .graphicsLayer { val s = 1f - 0.08f * sink.value; scaleX = s; scaleY = s }
        .drawWithCache {
            val r = CornerRadius(size.height / 2f)
            val pad = 4.dp.toPx()
            onDrawBehind {
                val p = sink.value
                if (p > 0.01f) drawRoundRect(color.copy(alpha = 0.22f * p), Offset(-pad, -pad), Size(size.width + pad * 2, size.height + pad * 2), CornerRadius(r.x + pad))
            }
        }
        .pointerInput(press, held) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    held?.start()
                    try {
                        val up = tryAwaitRelease()
                        held?.release(early = up)
                    } finally {
                        // The hint itself gone from under the finger (a popup came, with buttons of its own): let go too.
                        pressed = false
                        held?.release(early = false)
                    }
                },
                onTap = { at ->
                    val o = own
                    // One that is held has had its answer by now.
                    if (held != null) Unit else if (o != null) o() else if (press != null) {
                        val fraction = if (press is HintPress.Dpad && !press.horizontal) at.y / size.height else at.x / size.width
                        Touch.press(press, fraction.coerceIn(0f, 1f))
                    }
                },
            )
        }
    // Said as the button it is on now ("L3: Search"), not as the command's name.
    val said = if (pictured) Modifier.semantics(mergeDescendants = true) { contentDescription = "${Prompts.commandOf(button)?.let { Prompts.words(it) } ?: button}: $label" } else Modifier
    // Told to a row that has to give way (FitHints).
    val part = if (label.isEmpty()) HintPart.Leads else if (button == "B") HintPart.Stays else null
    // "Hold" stands before the button or after it, by the language.
    val hold = if (held != null) holdWords() else emptyList()
    val words = labelStyle ?: MaterialTheme.typography.labelLarge
    val ink = textColor.takeOrElse { Palette.Text }
    Row(touch.then(said).layoutId(HintId(button, part)).then(if (label.isNotEmpty()) Modifier.testTag("button-hint") else Modifier), verticalAlignment = Alignment.CenterVertically) {
        hold.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { Text(it, Modifier.padding(end = 5.dp), style = words, color = ink, maxLines = 1) }
        if (button == "◀▶" || button == "▲▼") {
            DpadGlyph(horizontal = button == "◀▶", color = color)
        } else {
            val p = Prompts.of(button)
            // The letter's ink comes from the badge it sits on, not from the accent: a badge keeps the theme's own colour
            // when the accent is changed.
            val badge = p.color ?: hintBadgeColor(button, color)
            // Longer labels (L1, R1) get a pill instead of a circle, so they're never squeezed.
            Box(
                Modifier.height(20.dp).widthIn(min = 20.dp)
                    .clip(if (p.square) RoundedCornerShape(6.dp) else RoundedCornerShape(50)).background(badge)
                    .padding(horizontal = if (p.glyph.length > 1) 5.dp else 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                // In Tandem's own letters whatever font is chosen: Racer's Y reads as a V this small.
                Text(p.glyph, color = p.onColor ?: badgeInk(badge, Themes.live), style = MaterialTheme.typography.labelMedium.copy(fontFamily = Nunito), maxLines = 1)
            }
        }
        hold.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Text(it, Modifier.padding(start = 5.dp), style = words, color = ink, maxLines = 1) }
        if (held != null && LocalTightHints.current) return@Row
        if (pictured) {
            Spacer(Modifier.width(5.dp))
            GlyphIcon(glyph!!, textColor.takeOrElse { Palette.Text }, Modifier.size(18.dp))
        } else if (label.isNotEmpty()) {
            Spacer(Modifier.width(5.dp))
            FitText(label, words, Modifier.weight(1f, fill = false), color = ink)
        }
    }
}

/**
 * One rule for a hint badge's colour, on every screen: the button's own (A mint, B lavender, X sky, Y butter, the
 * shoulders, Start and Select lavender). Only two asks from the caller stand: peach for a warning (Close, Delete)
 * and muted for a deliberately quiet hint (the grid's corners).
 */
@Composable
internal fun hintBadgeColor(button: String, asked: Color): Color = when (asked) {
    Palette.Peach, Palette.Muted -> asked
    else -> when (button) {
        "A" -> Palette.Mint
        "X" -> Palette.Sky
        "Y" -> Palette.Butter
        "B", "L1", "R1", "L2", "R2", "L3", "R3", "Start", "Select" -> Palette.Lavender
        else -> asked
    }
}

/** A small D-pad with the left/right (or up/down) arms lit, for "adjust" hints. Drawn, so no font is needed. */
@Composable
private fun DpadGlyph(horizontal: Boolean, color: Color) {
    val dim = Palette.Muted.copy(alpha = 0.45f)
    Canvas(Modifier.size(20.dp)) {
        val u = size.minDimension
        val arm = u * 0.32f
        val c = Offset(u / 2, u / 2)
        val r = CornerRadius(arm * 0.3f)
        // Arms: lit along the axis that does something.
        drawRoundRect(if (horizontal) color else dim, Offset(0f, c.y - arm / 2), Size(u, arm), r)
        drawRoundRect(if (horizontal) dim else color, Offset(c.x - arm / 2, 0f), Size(arm, u), r)
        drawCircle(Palette.NightDeep.copy(alpha = 0.5f), arm * 0.22f, c)
    }
}

/**
 * The four corner radii, small to large: chips and small covers, rows and tiles, cards, panels and popups. What is
 * pressed has [ButtonShape] and what holds a few of those [BarShape]. Components move onto these one at a time.
 */
object Radius {
    val S = 10.dp
    val M = 14.dp
    val L = 18.dp
    val XL = 24.dp
}

/**
 * Two buttons that do one thing either way (L1 R1: the page before, the next), said together as [label]: side by side
 * in the row they stand in, or as one hint of the lower screen's.
 */
@Composable
fun PairHint(a: String, b: String, label: String, color: Color = Palette.Lavender, onA: (() -> Unit)? = null, onB: (() -> Unit)? = null, tapA: Boolean = true) {
    if ("$a $b" in LocalHintsAway.current || LocalCorner.current?.says("$a $b") == false) return
    val both = @Composable { ButtonHint(a, "", color, onA, tapA); ButtonHint(b, label, color, onB) }
    val below = LocalHintSink.current ?: return both()
    below.Say("$a $b") { Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { both() } }
}

/** Whether button hints are drawn where they are written ([KeyHints.Scope]): a card or a strip that holds nothing else isn't drawn without them. */
@Composable
internal fun hintsHere(): Boolean = LocalHintSink.current == null

/** The hints along the foot of a card, [top] under what is on it; where the lower screen says them, nothing is left here, their room neither. */
@Composable
internal fun HintRow(top: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(14.dp), content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    if (hintsHere()) Row(Modifier.padding(top = top).then(modifier), horizontalArrangement, Alignment.CenterVertically, content) else HintScope.content()
}

/** The one strip for a row of button hints over a screen: the theme's card, nearly opaque. */
@Composable
fun HintPill(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // Said by the lower screen: no empty strip is left here.
    LocalHintSink.current?.let { sink -> sink.Say(null, content); return }
    Row(
        modifier.testTag("hint-pill").awayUnderKeys().heightIn(min = 36.dp).background(Palette.Card.copy(alpha = 0.9f), BarShape).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

/** A small mark's shape (a state, a count, a tag): the corners of a tile. */
val MarkShape = RoundedCornerShape(5.dp)

/** A small tag, used for genres, years and counts. A value or state beside a label is plain words ([ValueChip]). */
@Composable
fun Pill(text: String, color: Color = Palette.Lavender, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(MarkShape).background(color.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp),
    ) { FitText(text, MaterialTheme.typography.labelMedium, color = color) }
}
