package io.github.zahakj.tandem.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.Verdicts
import androidx.compose.ui.test.onRoot
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

/** What the companion's pictures share: a made-up game on a fixed evening, drawn on the test's clock. */
internal object CompanionStage {
    /** 21:41 on a June evening, 21 minutes into the game. */
    val now = SampleTime.date.time
    val start = now - 1_260_000

    /** Before the activity starts. */
    fun set() { WallClock.now = { now }; MonitorDemo.snap = playing() }
    /**
     * The activity comes up without motion: its clock runs on the display's frames, and Robolectric, waiting for the main
     * thread to have nothing left, waited a whole minute for it, as long as a test may. [move] brings motion back.
     */
    fun startStill(ctx: android.content.Context) {
        io.github.zahakj.tandem.data.Store.init(ctx)
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(reduceMotion = true) }
    }

    /** On the main thread, before the content on the test's clock is set. The theme too was loaded without motion. */
    fun move(ctx: android.content.Context) {
        if (!io.github.zahakj.tandem.data.Store.settings.reduceMotion) return
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(reduceMotion = false) }
        Themes.init(ctx)
    }
    fun tidy() { WallClock.now = { System.currentTimeMillis() }; MonitorDemo.snap = null; Charge.sample = null }

    /** A made-up game's art, written once as a file. */
    fun hero(dir: File): String {
        val w = 1240; val h = 1080
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val sky = android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF7FB7E8.toInt(), 0xFF3E6F8F.toInt(), android.graphics.Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sky)
        c.drawCircle(900f, 300f, 140f, android.graphics.Paint().apply { color = 0xFFFFE08A.toInt(); isAntiAlias = true })
        c.drawRect(0f, 700f, w.toFloat(), h.toFloat(), android.graphics.Paint().apply { color = 0xFF3E8F86.toInt() })
        val f = File(dir, "art/companion-hero-made-up.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    /** 52 frames a second of 60: under pace, so the tag shows peach. */
    private fun playing(): Snapshot {
        val ms = FloatArray(120) { if (it % 7 == 0) 33.333f else 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val cores = List(8) { CoreNow(it, 0.3f, 2_496_000, null, null) }
        val v = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 72, gpuMhz = 615, gpuMaxMhz = 719, cores = cores))
        return Snapshot(at = now, access = true, pkg = "dev.eden.eden_emulator", frames = stats, graph = ms, refreshHz = 60f, cores = cores, verdict = v)
    }

    /**
     * The companion on the test's clock. The activity draws on the display's frames (setGatedContent), which the test's
     * clock doesn't hold: Pip and the art move there for as long as they show, so the test would wait for a rest that
     * never comes. Its own content goes, and the same comes back on the clock that the test turns.
     */
    fun onTestClock(rule: AndroidComposeTestRule<*, CompanionActivity>, info: CompanionInfo) {
        rule.mainClock.autoAdvance = false
        // Whatever the test before left chosen for the top row.
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(clock = "12").withBattery(io.github.zahakj.tandem.data.BatteryShow.BOTH)) }
        val a = rule.activity
        rule.runOnUiThread { move(a); a.wake(); a.setContent { TandemTheme { CompanionScreen(info, a) } } }
    }

    /** [times] quarter seconds go by; the pictures come from files, on threads that the test's clock doesn't turn either. */
    fun settle(rule: AndroidComposeTestRule<*, CompanionActivity>, times: Int) = repeat(times) {
        rule.mainClock.advanceTimeBy(250); Thread.sleep(15); rule.waitForIdle()
    }
}

/**
 * The companion as it is during play (its art, then Tandem's face), with its Monitor button; then held up by the middle
 * button (CompanionPanel): on the Monitor view (Tandem Monitor's panel, the whole screen) and back on the companion,
 * with Monitor and Back to the game on top.
 * The Thor's bottom screen, 1240×1080 px at 369 dpi, English and Arabic. Only with `-Ptandem.shots[=folder]`.
 */
abstract class CompanionPanelShot(private val tag: String) {
    private companion object {
        /** How far the drawing may be from the face, made small: about twice what they differ by today. */
        const val DRAWING_MEAN = 32f
        const val DRAWING_FAR = 320
    }

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    private val info by lazy {
        CompanionInfo(
            key = "switch:puddle-hop", title = "Puddle Hop: Lily Pad Rally", system = "Switch", systemId = "switch",
            hero = CompanionStage.hero(dir), box = null, logo = null, mode = GameCompanion.ART, pkg = "dev.eden.eden_emulator",
            start = CompanionStage.start,
        )
    }

    /** A made-up installed app with a launcher icon: a coloured disc with its letter. */
    private fun install(pkg: String, label: String, color: Int) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        pm.installPackage(android.content.pm.PackageInfo().apply {
            packageName = pkg
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; name = pkg; nonLocalizedLabel = label }
        })
        val main = android.content.ComponentName(pkg, "$pkg.Main")
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawRoundRect(0f, 0f, 192f, 192f, 44f, 44f, android.graphics.Paint().apply { this.color = color; isAntiAlias = true })
        c.drawText(label.take(1), 96f, 128f, android.graphics.Paint().apply { this.color = 0xFFFFFFFF.toInt(); textSize = 104f; textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true; isFakeBoldText = true })
        pm.setApplicationIcon(pkg, android.graphics.drawable.BitmapDrawable(ctx.resources, b))
    }

    private fun apps() {
        install("org.ironfoxoss.ironfox", "IronFox", 0xFFE8743B.toInt())
        install("com.discord", "Discord", 0xFF5865F2.toInt())
        install("org.example.tunes", "Tunes", 0xFF3E8F86.toInt())
        install("org.example.maps", "Atlas", 0xFF4C8BD9.toInt())
        install("org.example.wiki", "Wiki", 0xFF7A7A85.toInt())
        install("com.limelight", "Moonlight", 0xFF2F3B52.toInt())
        install("org.example.notes", "Jotter", 0xFFD9A93C.toInt())
        install("org.example.chat", "Signal", 0xFF3A76F0.toInt())
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(companionApps = listOf("org.ironfoxoss.ironfox", "com.discord")) }
    }

    private fun intent(): Intent {
        Lang.choose(tag)
        CompanionStage.set()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        io.github.zahakj.tandem.data.HomeStore.init(ctx)
        apps()
        return info.putInto(Intent(ctx, CompanionActivity::class.java))
    }

    @get:Rule val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }

    @After fun tidy() = CompanionStage.tidy()

    private fun shoot(name: String) {
        CompanionStage.settle(rule, 12)
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "companion-panel-$name-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The battery and the clock in the top row: whole, beside the tabs and B, in every language and at a large text size. */
    @Test fun topRow() {
        rule.mainClock.autoAdvance = false
        val a = rule.activity
        // At its widest: a minute that is a digit shorter would hide a clock with too little room.
        WallClock.now = { java.util.GregorianCalendar(2025, java.util.Calendar.JUNE, 14, 12, 58).timeInMillis }
        val wrong = ArrayList<String>()
        val level = io.github.zahakj.tandem.data.BatteryShow
        fun said(): List<Pair<String, androidx.compose.ui.geometry.Rect>> {
            val out = ArrayList<Pair<String, androidx.compose.ui.geometry.Rect>>()
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
                val c = n.config
                val t = (if (androidx.compose.ui.semantics.SemanticsProperties.ContentDescription in c) c[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].joinToString() else null)
                    ?: (if (androidx.compose.ui.semantics.SemanticsProperties.Text in c) c[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text } else null)
                if (n.layoutInfo.isPlaced && !t.isNullOrBlank() && n.boundsInRoot.bottom < 125f) out += t to n.boundsInRoot
                if (androidx.compose.ui.semantics.SemanticsProperties.ContentDescription in c) return
                n.children.forEach { walk(it) }
            }
            walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
            return out
        }
        try {
            for (keys in listOf(false, true)) for (lang in listOf("en", "fr", "es", "pt-BR", "ar", "ja", "zh-CN")) for (font in listOf(1f, 1.3f)) for (show in level.ids) for (monitor in listOf(false, true)) {
                if (monitor && show != level.BOTH) continue
                Lang.choose(lang)
                Charge.sample = Charge(100, true)
                io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(clock = "12").withBattery(show)) }
                rule.runOnUiThread {
                    if (keys) a.panel.preview(over = true)
                    if (monitor) a.showMonitor(keys = keys) else a.showCompanion()
                    a.setContent {
                        val d = androidx.compose.ui.platform.LocalDensity.current
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, font),
                            androidx.compose.ui.platform.LocalLayoutDirection provides Lang.layoutDirection,
                        ) { TandemTheme { CompanionScreen(info, a, held = keys) } }
                    }
                }
                repeat(6) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
                val name = "$lang $font keys=$keys $show monitor=$monitor"
                val all = said()
                val batteries = all.filter { it.first.startsWith(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_battery, 100)) }
                if (batteries.size != (if (show == level.OFF || monitor) 0 else 1)) wrong += "$name: ${batteries.size} batteries"
                val clocks = all.filter { it.first == Clock.format(java.util.Date(WallClock.now())) }
                // With little room the clock goes first.
                if (clocks.isEmpty()) println("$name: no clock")
                for (m in batteries + clocks) for (o in all) if (o !== m && !(o.second.left <= m.second.left && o.second.right >= m.second.right)) {
                    if (o.second.left < m.second.right + 6 && m.second.left < o.second.right + 6) wrong += "$name: ${m.first} touches ${o.first}"
                }
                if (tag == "en" && show == level.BOTH && (font == 1f || lang == "fr")) shoot("row-$lang-$font-${if (keys) "keys" else "touch"}${if (monitor) "-monitor" else ""}")
            }
        } finally { Charge.sample = null; Lang.choose(tag) }
        org.junit.Assert.assertEquals(emptyList<String>(), wrong)
    }

    /**
     * The picker's drawing of the classic face (ClassicDrawing) against the face itself, both made small: the same
     * parts in the same places. They are two layouts, so a change to one that the other lacks shows here.
     */
    @Test fun theDrawingMatchesTheFace() {
        Charge.sample = Charge(64, false)
        CompanionStage.onTestClock(rule, info)
        val a = rule.activity
        rule.runOnUiThread { a.closeDemo = true; a.showCompanion() }
        CompanionStage.settle(rule, 12)
        val real = SettingsClarityShot.picture(a)
        rule.runOnUiThread {
            a.setContent {
                TandemTheme {
                    ClassicDrawing(
                        info, listOf(io.github.zahakj.tandem.CompanionTool.Screenshot, io.github.zahakj.tandem.CompanionTool.Clip, io.github.zahakj.tandem.CompanionTool.Notes),
                        listOf("org.ironfoxoss.ironfox", "com.discord"), a.levels, rememberSteadyClock(on = false), null,
                    )
                }
            }
        }
        CompanionStage.settle(rule, 12)
        val drawn = SettingsClarityShot.picture(a)
        File(dir, "companion-classic-face-$tag.png").outputStream().use { real.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "companion-classic-drawing-$tag.png").outputStream().use { drawn.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Small, so a different minute or reading does not count, but a tile in another place does.
        val w = 62; val h = 54
        val x = Bitmap.createScaledBitmap(real, w, h, true)
        val y = Bitmap.createScaledBitmap(drawn, w, h, true)
        var sum = 0L
        var far = 0
        for (j in 0 until h) for (i in 0 until w) {
            val p = x.getPixel(i, j); val q = y.getPixel(i, j)
            val d = (Math.abs((p shr 16 and 255) - (q shr 16 and 255)) + Math.abs((p shr 8 and 255) - (q shr 8 and 255)) + Math.abs((p and 255) - (q and 255))) / 3
            sum += d
            if (d > 40) far++
        }
        val mean = sum.toFloat() / (w * h)
        println("classic drawing against the face ($tag): mean difference $mean of 255, $far of ${w * h} squares far apart")
        org.junit.Assert.assertTrue("The drawing of the classic face has drifted from the face: mean $mean, far $far", mean < DRAWING_MEAN && far < DRAWING_FAR)
    }

    @Test fun shootAll() {
        Charge.sample = Charge(64, false)
        CompanionStage.onTestClock(rule, info)
        val a = rule.activity
        // Game, for a game whose emulator draws nothing on the bottom screen: its art and details, with the two tabs.
        shoot("game")
        // Companion: Pip, the game's header with Close game, the Monitor card, the tools and the app row.
        rule.runOnUiThread { a.closeDemo = true; a.showCompanion() }
        shoot("companion")
        // The middle button: the companion held up over whatever is there, with the controller (its highlight).
        rule.runOnUiThread {
            a.panel.preview(over = true)
            a.showCompanion()
            a.nav.home()
            // The held-up window's content, drawn in the activity (Robolectric has no overlay windows).
            a.setContent { TandemTheme { CompanionScreen(info, a, held = true) } }
        }
        shoot("companion-held")
        // On the app row (Y chooses its apps), then Close game pressed once.
        rule.runOnUiThread { a.nav.put(io.github.zahakj.tandem.CompanionItem.App("com.discord")) }
        shoot("companion-apps-row")
        rule.runOnUiThread { a.nav.put(io.github.zahakj.tandem.CompanionItem.CloseGame); a.closeAsk.press(info.pkg!!) }
        shoot("companion-close")
        rule.runOnUiThread { a.closeAsk.cancel() }
        // All apps, then Choose apps.
        rule.runOnUiThread { a.picker.open(CompanionPicker.Mode.Open) }
        shoot("all-apps")
        rule.runOnUiThread { a.picker.close(); a.picker.open(CompanionPicker.Mode.Edit) }
        shoot("choose-apps")
        rule.runOnUiThread { a.picker.close() }
        // The Monitor, one step inside: Companion, Both screens and Controls.
        rule.runOnUiThread { a.showMonitor(keys = true) }
        shoot("monitor")
        // Back on the companion, with a screenshot's notice at the top of the screen.
        rule.runOnUiThread {
            a.monitorBack()
            val thumb = android.graphics.BitmapFactory.decodeFile(info.hero)
            val card = io.github.zahakj.tandem.CaptureNotice.Card(
                io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.play_capture_shot_title),
                io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.play_capture_shot_line), thumb, false,
            )
            a.showNotice(card, 600_000)
            a.setContent { TandemTheme { CompanionScreen(info, a, held = true) } }
        }
        shoot("capture-notice")
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionPanelEnShot : CompanionPanelShot("en")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionPanelArShot : CompanionPanelShot("ar")
