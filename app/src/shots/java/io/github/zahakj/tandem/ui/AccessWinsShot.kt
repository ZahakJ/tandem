package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.Pad
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.GameMix
import io.github.zahakj.tandem.ui.whatsnew.Decks
import io.github.zahakj.tandem.ui.whatsnew.WhatsNew
import io.github.zahakj.tandem.ui.whatsnew.WhatsNewOverlay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Where a Shizuku user meets the handheld's own device access: What's new's last slide, and the music page beside a game. Only with `-Ptandem.shots[=folder]`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class AccessWinsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "accesswins").apply { mkdirs() } }
    private val scene = mutableStateOf<@androidx.compose.runtime.Composable () -> Unit>({})
    private val usual = Triple(AccessOffer.shizuku, GameMix.possible, Album.deckOf)
    private val heard = Album.unheardOf
    private val playing = GameMix.playing

    @After fun away() {
        ScreenRoles.hasBottom = true
        WhatsNew.close(); CompanionMusic.hide(); GameMix.over(); Album.stop()
        AccessOffer.shizuku = usual.first; GameMix.possible = usual.second; Album.deckOf = usual.third; Album.unheardOf = heard; GameMix.playing = playing
        MusicStore.update { MusicPrefs() }
        Handheld.reset(); Access.reset(); File(rule.activity.noBackupFilesDir, "access-told").delete()
        Lang.choose("en"); SettingsClarityShot.fresh()
    }

    private fun settle(ms: Int) = repeat(ms / 100) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(6) }

    private fun show(name: String, w: Int, h: Int, d: Float, font: Float = 1f, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.runOnUiThread { scene.value = { CompositionLocalProvider(LocalDensity provides Density(d, font)) { TandemTheme { Box(Modifier.requiredSize((w / d).dp, (h / d).dp).background(Palette.Night)) { content() } } } } }
        settle(4000)
        val full = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { Bitmap.createBitmap(full, (full.width - w) / 2, (full.height - h) / 2, w, h).compress(Bitmap.CompressFormat.PNG, 100, it) }
        full.recycle()
    }

    private fun begin() {
        Store.init(rule.activity); Themes.init(rule.activity)
        Store.updateSettings { it.copy(welcomeDone = true, accessTold = false) }
        Handheld.offered = true; AccessOffer.shizuku = { true }
        rule.mainClock.autoAdvance = false
        rule.setContent { Themes.Driver(); Box(Modifier.fillMaxSize(), androidx.compose.ui.Alignment.Center) { scene.value() } }
    }

    @Test fun theLastSlide() {
        begin()
        for ((tag, font) in listOf("en" to 1f, "ar" to 1f, "fr" to 1.3f, "es" to 1f, "ja" to 1f, "pt-BR" to 1f, "zh-CN" to 1f)) {
            Lang.choose(tag)
            rule.runOnUiThread { Store.updateSettings { it.copy(accessTold = false) }; File(rule.activity.noBackupFilesDir, "access-told").delete(); WhatsNew.begin(Decks.of("0.18.0")); WhatsNew.offer(rule.activity); WhatsNew.go(WhatsNew.deck!!.slides.lastIndex) }
            assertEquals("access", WhatsNew.deck!!.slides[WhatsNew.index].id)
            show("slide-thor-$tag", 1920, 1080, 369f / 160f, font) { WhatsNewOverlay() }
            if (tag in listOf("en", "ar")) { ScreenRoles.hasBottom = false; show("slide-small-$tag", 1280, 960, 2f, 1.3f) { WhatsNewOverlay() }; ScreenRoles.hasBottom = true }
            if (tag == "en") { theme(false); show("slide-thor-light", 1920, 1080, 369f / 160f, font) { WhatsNewOverlay() }; theme(true) }
        }
    }

    /** What [press] moves, every frame of it: thirty to a sheet, six in a row, a sixtieth of a second apart. */
    private fun film(name: String, w: Int, h: Int, press: () -> Unit) {
        val cw = 480; val ch = cw * h / w
        val all = Bitmap.createBitmap(6 * (cw + 4), 5 * (ch + 4), Bitmap.Config.ARGB_8888)
        val to = android.graphics.Canvas(all)
        rule.runOnUiThread(press)
        for (i in 0 until 30) {
            Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            val b = SettingsClarityShot.picture(rule.activity)
            val x = (b.width - w) / 2; val y = (b.height - h) / 2
            to.drawBitmap(b, android.graphics.Rect(x, y, x + w, y + h), android.graphics.Rect(0, 0, cw, ch).apply { offset(i % 6 * (cw + 4), i / 6 * (ch + 4)) }, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            b.recycle()
        }
        File(dir, "$name.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
        all.recycle(); settle(1000)
    }

    private fun theme(dark: Boolean) = rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark == dark }.id)) } }

    /** The slide before it and then this one, on two screens and on one. */
    @Test fun theLastSlideComes() {
        begin()
        for (one in listOf(false, true)) {
            ScreenRoles.hasBottom = !one
            rule.runOnUiThread { Store.updateSettings { it.copy(accessTold = false) }; File(rule.activity.noBackupFilesDir, "access-told").delete(); WhatsNew.begin(Decks.of("0.18.0")); WhatsNew.offer(rule.activity); WhatsNew.go(WhatsNew.deck!!.slides.lastIndex - 1) }
            val (w, h) = if (one) 1280 to 960 else 1920 to 1080
            show("film-slide-before", w, h, if (one) 2f else 369f / 160f) { WhatsNewOverlay() }
            film(if (one) "film-slide-small" else "film-slide", w, h) { WhatsNew.step(1) }
        }
    }

    @Test fun besideAGame() {
        begin()
        val ctx = rule.activity
        rule.runOnUiThread {
            ctx.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 7, 0)
            Music.init(ctx); Album.deckOf = { _, _ -> MusicPieceShot.Still() }; Album.unheardOf = { false }
            Album.play(ctx, From.Own, From.pieces(From.Own, io.github.zahakj.tandem.music.MusicLib.shelf, emptyList()), 0, shuffle = false)
            GameMix.possible = { false }; GameMix.playing = { GameMix.Beside("stand:in", "org.example.game") }; GameMix.look(ctx)
            CompanionMusic.show(ctx)
        }
        settle(1000)
        assertTrue(MusicDo.Access in CompanionMusic.lows)
        for ((tag, font) in listOf("en" to 1f, "ar" to 1f, "fr" to 1.3f, "es" to 1f, "ja" to 1f, "pt-BR" to 1f, "zh-CN" to 1f)) {
            Lang.choose(tag)
            show("music-$tag", 1240, 1080, 369f / 160f, font) { CompanionMusicPanel() }
        }
        Lang.choose("en")
        theme(false); show("music-light", 1240, 1080, 369f / 160f) { CompanionMusicPanel() }; theme(true)
        // By the controller: past the last song and the music's level to the row, A asks, and the first answer is Not now.
        rule.runOnUiThread { repeat(40) { if (CompanionMusic.low != MusicDo.Access) CompanionMusic.onPad(ctx, Pad.Down, false) } }
        assertEquals(MusicDo.Access, CompanionMusic.low)
        show("music-lit", 1240, 1080, 369f / 160f) { CompanionMusicPanel() }
        film("film-question", 1240, 1080) { CompanionMusic.onPad(ctx, Pad.A, false) }
        film("film-question-to-allow", 1240, 1080) { CompanionMusic.onPad(ctx, Pad.Down, false) }
        film("film-question-not-now", 1240, 1080) { CompanionMusic.onPad(ctx, Pad.B, false) }
        rule.runOnUiThread { CompanionMusic.onPad(ctx, Pad.A, false) }
        for ((tag, font) in listOf("en" to 1f, "ar" to 1f, "fr" to 1.3f)) { Lang.choose(tag); show("question-$tag", 1240, 1080, 369f / 160f, font) { CompanionMusicPanel() } }
        // In large words the rows are read to their end before the answers.
        rule.runOnUiThread { CompanionMusic.onPad(ctx, Pad.Down, false) }
        assertEquals(0, CompanionMusic.answer)
        show("question-fr-end", 1240, 1080, 369f / 160f, 1.3f) { CompanionMusicPanel() }
        rule.runOnUiThread { CompanionMusic.onPad(ctx, Pad.Down, false) }
        assertEquals(1, CompanionMusic.answer)
        // It came on: the level stands there.
        rule.runOnUiThread { CompanionMusic.answer(false); GameMix.possible = { true }; GameMix.look(ctx) }
        Lang.choose("en"); show("music-after", 1240, 1080, 369f / 160f) { CompanionMusicPanel() }
        assertTrue(MusicDo.Access !in CompanionMusic.lows && MusicDo.Game in CompanionMusic.lows)
    }
}
