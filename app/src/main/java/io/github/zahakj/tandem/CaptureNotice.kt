package io.github.zahakj.tandem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.monitor.OverlayOwner
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.TandemTheme
import io.github.zahakj.tandem.ui.Themes
import java.io.File

/*
 * The notice a screenshot or a clip leaves (the companion's Screenshot and Clip, and their commands): a small card at the
 * top of the bottom screen, never over the game, with a thumbnail of what was saved and a line saying where it went. It
 * drops in, stays [SHOW_MS], and lifts away; with Reduce motion it only fades. It never takes the controller; a tap on
 * it puts it away. Settings › Two screens › Capture notice turns it off; a capture that failed still says why.
 *
 * Where it goes: on the companion, in its own slot at the foot (in place of the quick buttons for that moment), so it
 * covers nothing. Over anything else on that screen (the emulator's own bottom screen, the game's art, an app) in a
 * small window of its own at the top, which touches pass through, so it never takes a touch or the keys. Without the
 * permission to draw over apps, Android's toast on that screen. Turned off, the tile itself says Saved for a moment.
 */
object CaptureNotice {
    /** What the notice says: a [title], a [line] under it, and a [thumb] of what was saved (none when it failed). */
    data class Card(val title: String, val line: String?, val thumb: Bitmap?, val failed: Boolean, val recording: Boolean = false)

    const val SHOW_MS = 2_600L
    private const val IN_MS = 260
    private const val OUT_MS = 220
    /** Its way in and out, beside the time it stays. */
    const val MOVES_MS = (IN_MS + OUT_MS).toLong()

    private val main = Handler(Looper.getMainLooper())
    private var up: Pair<ComposeView, OverlayOwner>? = null

    /** A screenshot's result, on [screen] (the companion's display). Any thread; reads the thumbnail there. */
    fun shot(ctx: Context, r: GameShot.Result, screen: Int) = when (r) {
        is GameShot.Result.Saved -> show(ctx, screen, Card(Tx.s(R.string.play_capture_shot_title), Tx.s(R.string.play_capture_shot_line), thumbOfImage(r.file), false), CompanionTool.Screenshot)
        is GameShot.Result.Failed -> show(ctx, screen, Card(Tx.s(R.string.play_capture_failed), r.why, null, true), CompanionTool.Screenshot)
    }

    /**
     * A clip is starting (at once, before the screen-capture grant and the recorder are ready). Over the game itself, on
     * one screen, it stays only [stayMs], and the clip begins once it has gone. Any thread.
     */
    fun clipStarting(ctx: Context, screen: Int, seconds: Int, stayMs: Long = SHOW_MS, line: Int = R.string.play_capture_clip_starting_line) =
        show(ctx, screen, Card(Tx.s(R.string.play_capture_clip_recording), Tx.s(line, seconds), null, false, recording = true), CompanionTool.Clip, stayMs)

    /** A clip's result, on [screen]. Any thread. */
    fun clip(ctx: Context, r: GameClip.Result, screen: Int) = when (r) {
        is GameClip.Result.Saved -> show(
            ctx, screen,
            Card(Tx.s(R.string.play_capture_clip_title), Tx.s(if (r.sound) R.string.play_capture_clip_line else R.string.play_capture_clip_line_silent), thumbOfVideo(r.file), false),
            CompanionTool.Clip,
        )
        is GameClip.Result.Failed -> show(ctx, screen, Card(Tx.s(R.string.play_capture_failed), r.why, null, true), CompanionTool.Clip)
    }

    /** Whether a notice is wanted: always for a failure, else unless turned off in Settings. */
    fun wanted(failed: Boolean, on: Boolean): Boolean = failed || on

    fun show(ctx: Context, screen: Int, card: Card, tool: CompanionTool? = null, stayMs: Long = SHOW_MS) {
        val app = ctx.applicationContext
        main.post {
            val companion = GameCompanion.current()
            // The Clip tile says Starting… from the press until the clip's result.
            if (tool == CompanionTool.Clip) companion?.clipStarting?.value = card.recording
            // Turned off: the tile that took it says Saved for a moment instead (a failure still says why).
            if (!wanted(card.failed, SystemPrefs.data.captureNotice)) { if (!card.recording) tool?.let { companion?.flashTool(it) }; return@post }
            // On the companion: its own slot, covering nothing.
            if (companion != null && companion.noticeSlotShows()) { companion.showNotice(card, stayMs); return@post }
            val display = app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(screen)
            if (display == null || !android.provider.Settings.canDrawOverlays(app) || !overlay(app, display, card, stayMs)) {
                val there = display?.let { app.createDisplayContext(it) } ?: app
                Toast.makeText(there, listOfNotNull(card.title, card.line).joinToString(": "), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun overlay(app: Context, display: android.view.Display, card: Card, stayMs: Long): Boolean {
        dismiss()
        val ctx = app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val wm = ctx.getSystemService(WindowManager::class.java)
        val owner = OverlayOwner()
        val view = ComposeView(ctx).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        }
        val still = Themes.still || Store.settings.reduceMotion
        // Bare: the window is the card's size, nothing around it (the theme's ground would fill a box around it).
        view.setContent { TandemTheme(bare = true) { NoticeMotion(card, still, stayMs) { dismiss(view) } } }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Never a touch or the keys: a touch there would make this screen the one keys go to.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            title = "Tandem capture"
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        owner.start()
        val ok = runCatching { wm.addView(view, params) }.onFailure { Log.w("Tandem", "Capture notice refused", it) }.isSuccess
        if (!ok) { owner.stop(); return false }
        up = view to owner
        // However the motion ends, the window goes.
        main.postDelayed({ dismiss(view) }, stayMs + MOVES_MS + 1_000)
        return true
    }

    private fun dismiss(only: ComposeView? = null) {
        val (view, owner) = up ?: return
        if (only != null && only !== view) return
        up = null
        runCatching { view.context.getSystemService(WindowManager::class.java).removeViewImmediate(view) }
        owner.stop()
    }

    /** A screenshot's thumbnail, decoded small. Blocking. */
    private fun thumbOfImage(f: File): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= 240 && o.outHeight / (sample * 2) >= 136) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = io.github.zahakj.tandem.data.Shrink.held(o.outWidth, o.outHeight, sample) })
    }.getOrNull()

    /** A clip's first frame, small. Blocking. */
    private fun thumbOfVideo(f: File): Bitmap? = runCatching {
        android.media.ThumbnailUtils.createVideoThumbnail(f, android.util.Size(240, 136), null)
    }.getOrNull()

    @Composable
    private fun NoticeMotion(card: Card, still: Boolean, stayMs: Long, gone: () -> Unit) {
        val t = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            // In with a soft spring (no bounce past its place), a pause, out quickly and upwards.
            if (still) t.animateTo(1f, tween(IN_MS)) else t.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f))
            kotlinx.coroutines.delay(stayMs)
            t.animateTo(0f, tween(OUT_MS, easing = FastOutSlowInEasing))
            gone()
        }
        // Room around the card for its shadow, inside its own small window.
        Box(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).graphicsLayer {
                alpha = t.value.coerceIn(0f, 1f)
                if (!still) translationY = -(1f - t.value) * 20.dp.toPx()
            },
        ) { NoticeCard(card) }
    }
}

/**
 * The notice itself: a 16:9 thumbnail of what was saved with a small tick on it (a red dot while a clip starts), what it
 * was, and where it went, on the theme's raised card. The same room all round. [modifier] sizes it: the companion's
 * slot fills its place; on its own it is [NOTICE_W] wide. Shown by the screenshots too.
 */
@Composable
internal fun NoticeCard(card: CaptureNotice.Card, modifier: Modifier = Modifier.width(NOTICE_W).height(64.dp)) {
    val shape = RoundedCornerShape(18.dp)
    val pad = 8.dp
    Row(
        modifier.shadow(10.dp, shape, ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
            .clip(shape).background(Palette.CardHigh).border(1.dp, Palette.Text.copy(alpha = 0.08f), shape).padding(pad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumb = remember(card.thumb) { card.thumb?.asImageBitmap() }
        val color = when { card.failed -> Palette.Peach; card.recording -> Palette.Peach; else -> Palette.Mint }
        Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            if (thumb != null) {
                Image(thumb, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(3.dp).size(16.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Palette.Mint).padding(3.dp),
                ) { io.github.zahakj.tandem.ui.TickMark(Palette.NightDeep) }
            } else {
                Box(Modifier.matchParentSize().background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    if (card.recording) Box(Modifier.size(14.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Palette.Peach))
                    else Box(Modifier.size(20.dp)) { GlyphIcon(if (card.failed) Glyph.Info else Glyph.Image, color) }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = pad), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(card.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            card.line?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = if (card.failed) Palette.Peach else Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The notice's width on its own (over another screen than the companion's). */
internal val NOTICE_W = 340.dp
