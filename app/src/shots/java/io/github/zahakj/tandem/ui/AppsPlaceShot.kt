package io.github.zahakj.tandem.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as Paper
import android.graphics.Color as Ink
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.AppsOpened
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * All apps as a place (AppsPlace.kt), drawn with made-up apps whose icons are made in every awkward way real ones are:
 * round, a photo, pale on white, a detailed badge, a loose sign without a ground. With 5, 20 and 120 apps, two screens and one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class AppsPlaceShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "appsplace").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private enum class Make { Full, Round, Photo, PaleOnWhite, Badge, Loose, White }
    private class Made(val name: String, val make: Make, val color: Int, val category: Int = -1, val system: Boolean = false, val pkg: String = "org.example." + name.lowercase().replace(" ", ""))

    private val some = listOf(
        Made("Tidepool", Make.Round, 0xFF1FA97C.toInt(), 1), Made("Reelhouse", Make.Full, 0xFFC4304A.toInt(), 2), Made("Longwave", Make.PaleOnWhite, 0xFFB9C6DA.toInt(), 1),
        Made("Wayfarer", Make.Photo, 0xFF2F7DE1.toInt()), Made("Night Owl", Make.Badge, 0xFF4B3FA8.toInt()), Made("Teatime TV", Make.White, 0xFF7C4DDB.toInt(), 2),
        Made("Chatterbox", Make.Full, 0xFFF2C32C.toInt(), 4), Made("Scribble", Make.Loose, 0xFFE9C23C.toInt()), Made("Attic", Make.White, 0xFF5B87F0.toInt()),
        Made("Dog Ear", Make.Badge, 0xFF8A5A3C.toInt()), Made("Fortnight", Make.PaleOnWhite, 0xFFE3B7BE.toInt()), Made("Paper Boat", Make.Round, 0xFF2AA3B8.toInt(), 1),
        Made("Corner Store", Make.Photo, 0xFF3C9A4C.toInt()), Made("Sofa Link", Make.Full, 0xFF10131C.toInt()), Made("Town Square", Make.Loose, 0xFFFFFFFF.toInt(), 4),
        Made("Settings", Make.White, 0xFF6C7890.toInt(), system = true), Made("Files", Make.Round, 0xFF4F7FD0.toInt(), system = true), Made("Clock", Make.Full, 0xFF3E4A6B.toInt(), system = true),
        Made("Calculator", Make.PaleOnWhite, 0xFF9AA4B8.toInt(), system = true), Made("Twofold", Make.Badge, 0xFF3BA37A.toInt(), pkg = "me.magnum.melondualds"),
    )

    private fun paint(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun star(cx: Float, cy: Float, r: Float) = Path().apply {
        for (i in 0 until 10) { val a = Math.PI * (i / 5.0 - 0.5); val q = if (i % 2 == 0) r else r * 0.45f; val x = cx + (q * Math.cos(a)).toFloat(); val y = cy + (q * Math.sin(a)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }
    private fun drawn(px: Int, d: Paper.(Float) -> Unit) = BitmapDrawable(ctx.resources, Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { Paper(it).d(px.toFloat()) })

    private fun icon(a: Made): Drawable = when (a.make) {
        // Layers, as most icons today: 108 units, the middle 72 seen.
        Make.Full -> AdaptiveIconDrawable(drawn(216) { drawColor(a.color) }, drawn(216) { s -> drawPath(star(s / 2, s / 2, s * 0.2f), paint(Ink.WHITE)) })
        Make.White -> AdaptiveIconDrawable(drawn(216) { drawColor(Ink.WHITE) }, drawn(216) { s -> drawCircle(s / 2, s / 2, s * 0.17f, paint(a.color)); drawCircle(s / 2, s / 2, s * 0.08f, paint(Ink.WHITE)) })
        Make.PaleOnWhite -> AdaptiveIconDrawable(drawn(216) { drawColor(Ink.WHITE) }, drawn(216) { s -> drawRoundRect(s * 0.33f, s * 0.36f, s * 0.67f, s * 0.64f, 18f, 18f, paint(a.color)) })
        // One picture, as old icons are.
        Make.Round -> drawn(192) { s -> drawCircle(s / 2, s / 2, s * 0.48f, paint(a.color)); drawPath(star(s / 2, s / 2, s * 0.28f), paint(Ink.WHITE)) }
        Make.Photo -> drawn(192) { s ->
            drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, s, intArrayOf(0xFFFBD9A5.toInt(), a.color, 0xFF14213A.toInt()), null, Shader.TileMode.CLAMP) })
            drawCircle(s * 0.68f, s * 0.3f, s * 0.12f, paint(0xFFFFF4D8.toInt()))
            drawPath(Path().apply { moveTo(0f, s); lineTo(s * 0.35f, s * 0.45f); lineTo(s * 0.6f, s * 0.8f); lineTo(s * 0.8f, s * 0.6f); lineTo(s, s); close() }, paint(0xFF1C2A3E.toInt()))
        }
        Make.Badge -> drawn(192) { s ->
            drawCircle(s / 2, s / 2, s * 0.47f, paint(0xFFE8D9B0.toInt())); drawCircle(s / 2, s / 2, s * 0.42f, paint(a.color))
            for (i in 0 until 24) { val t = Math.PI * i / 12; drawCircle(s / 2 + (s * 0.36f * Math.cos(t)).toFloat(), s / 2 + (s * 0.36f * Math.sin(t)).toFloat(), 3f, paint(0xFFE8D9B0.toInt())) }
            drawText(a.name.take(2), s / 2, s * 0.58f, paint(Ink.WHITE).apply { textSize = s * 0.24f; textAlign = Paint.Align.CENTER; isFakeBoldText = true })
        }
        Make.Loose -> drawn(192) { s -> drawPath(star(s / 2, s / 2, s * 0.44f), paint(a.color)) }
    }

    private fun install(apps: List<Made>) {
        val pm = shadowOf(ctx.packageManager)
        for (a in apps) {
            pm.installPackage(android.content.pm.PackageInfo().apply {
                packageName = a.pkg
                applicationInfo = android.content.pm.ApplicationInfo().apply {
                    packageName = a.pkg; name = a.pkg; nonLocalizedLabel = a.name; category = a.category
                    if (a.system) flags = flags or android.content.pm.ApplicationInfo.FLAG_SYSTEM
                }
            })
            val main = android.content.ComponentName(a.pkg, "${a.pkg}.Main")
            pm.addActivityIfNotPresent(main)
            pm.addIntentFilterForActivity(main, android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
            pm.setApplicationIcon(a.pkg, icon(a))
        }
    }

    private fun settle(ms: Int) = repeat(ms / 50) {
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(50); rule.waitForIdle(); Thread.sleep(8)
    }

    private var one by mutableStateOf<Triple<Int, Int, Float>?>(null)
    /** Another library beside this one, as on the lower screen while an app has the upper one. */
    private var second by mutableStateOf(false)
    /** Android's own text size. */
    private var words by mutableStateOf(1f)

    private fun shoot(name: String) {
        settle(1500)
        for (k in io.github.zahakj.tandem.data.ShelfKind.entries) shelfName(k).takeIf { it.isNotEmpty() }?.let { n ->
            val seen = rule.onAllNodesWithText(n).fetchSemanticsNodes().count { it.boundsInRoot.height > 1f }
            assertTrue("$name: \"$n\" stands $seen times", seen <= 1)
        }
        val all = SettingsClarityShot.picture(rule.activity)
        val s = one
        val b = if (s != null) Bitmap.createBitmap(all, 0, 0, s.first, s.second) else all
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun press(code: Int, times: Int = 1, gap: Int = 100) = repeat(times) {
        val t = android.os.SystemClock.uptimeMillis()
        rule.runOnUiThread {
            for (act in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) rule.activity.window.decorView.dispatchKeyEvent(android.view.KeyEvent(t, t, act, code, 0))
        }
        settle(gap)
    }

    private fun on(): String? = (Selection.current as? Selected.App)?.pkg

    private fun begin(apps: List<Made>) {
        SettingsClarityShot.start(ctx)
        PictureStage.prepare(ctx, roms = Library.romsDir)
        FocusMemory.remember("apps", "")
        install(apps)
        AppsOpened.init(ctx)
        val now = System.currentTimeMillis()
        // Awkward ones first: what is lately opened is seen most.
        apps.take(5).forEachIndexed { i, a -> AppsOpened.note(ctx, a.pkg, now - i * 30 * 3600_000L) }
        HomeStore.updateSettings { it.copy(dock = emptyList()) }
        Libraries.all = Library.scan(Platforms.load(ctx))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val s = one
            CompositionLocalProvider(LocalDensity provides Density(s?.third ?: (369f / 160f), words), LocalLibraryGuest provides true) {
                val d = LocalDensity.current
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(with(d) { Modifier.size((s?.first ?: 1920).toDp(), (s?.second ?: 1080).toDp()) }.clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                        if (second) CompositionLocalProvider(LocalLibraryGuest provides false) { Box(Modifier.size(300.dp)) { TandemTheme { AppsPlace() } } }
                    }
                    if (s == null) Box(with(d) { Modifier.size(1240.toDp(), 1080.toDp()) }.clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(4000)
        rule.runOnUiThread { PictureStage.show(rule.activity, "home-grid", "en") }
        settle(4000)
    }

    @After fun over() {
        rule.runOnUiThread { Panels.close() }
        ScreenRoles.hasBottom = true
        Lang.choose("en")
        io.github.zahakj.tandem.data.AppPrefs.update(some[3].pkg) { it.copy(hidden = false) }
        AppsDrawerState.query = ""; AppsDrawerState.showHidden = false
        settle(500)
        SettingsClarityShot.fresh()
    }

    private fun open() {
        rule.runOnUiThread { Panels.openApps() }; settle(1500)
        val at = rule.onNodeWithTag(APPS_GRID_TAG).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        assertEquals("opened at its beginning", 0f, at)
    }

    @Test fun twentyApps() {
        begin(some)
        shoot("20-home")
        rule.runOnUiThread { Panels.openApps() }
        for (i in 1..9) { settle(50); val b = SettingsClarityShot.picture(rule.activity); File(dir, "20-opening-$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        shoot("20-a")
        rule.runOnUiThread { Panels.close() }; settle(800)
        // Down while the tiles are still in flight: the row is in its place once they have landed.
        rule.runOnUiThread { Panels.openApps() }; settle(150); press(20); shoot("20-early-down")
        rule.runOnUiThread { Panels.close() }; settle(800); open()
        val first = on()
        assertTrue("no app highlighted", first != null)
        for (i in 1..4) { press(22); shoot("20-right-$i") }
        val seen = linkedSetOf(first)
        press(21, 4); settle(600)
        assertEquals("left again to the first", first, on())
        // Along the shelves to the last app, and never stuck at the end of a row.
        repeat(40) { press(22, gap = 150); seen += FocusMemory.get("apps") }
        assertEquals("every app is reached by going right", some.map { it.pkg }.toSet(), seen.filterNotNull().toSet())
        shoot("20-end")
        press(19); press(19)
        shoot("20-up")
        rule.runOnUiThread { Panels.close() }
        for (i in 1..6) { settle(50); val b = SettingsClarityShot.picture(rule.activity); File(dir, "20-closing-$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    /** Sixty pictures a second of opening, along a row, to the next shelf and closing: `film-two/` and `film-one/`, one JPEG a frame. */
    private fun film(name: String, scale: Float) {
        val into = File(dir, "film-$name").apply { deleteRecursively(); mkdirs() }
        val keys = mapOf(66 to 22, 84 to 22, 102 to 22, 126 to 20, 156 to 20)
        rule.runOnUiThread { Panels.openApps() }
        for (i in 0 until 222) {
            keys[i]?.let { press(it, gap = 0) }
            if (i == 186) rule.runOnUiThread { Panels.close() }
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            val all = SettingsClarityShot.picture(rule.activity)
            val (w, h) = one?.let { it.first to it.second } ?: (all.width to all.height)
            val cut = Bitmap.createBitmap(all, 0, 0, w, h)
            val b = Bitmap.createScaledBitmap(cut, (w * scale).toInt() / 2 * 2, (h * scale).toInt() / 2 * 2, true)
            File(into, "%03d.jpg".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            // Let go at once: hundreds of whole screens don't fit in memory.
            for (p in setOf(all, cut, b)) p.recycle()
            // What a capture takes beside its picture goes only when the heap is swept, and the heap itself hardly grows.
            if (i % 12 == 0) { System.gc(); System.runFinalization() }
        }
        settle(800)
    }

    @Test fun films() {
        begin(some)
        film("two", 0.5f)
        ScreenRoles.hasBottom = false; one = Triple(1920, 1080, 2.25f); settle(1500)
        film("one", 2 / 3f)
    }

    @Test fun fiveApps() { begin(some.take(5)); open(); shoot("5-a") }

    /** Down to the end and up again in the second column, slowly and with a held D-pad: over every shelf's name too. */
    @Test fun upAndDownKeepTheColumn() {
        begin(some + (1..60).map { Made("Sampler $it", Make.entries[it % Make.entries.size], Ink.HSVToColor(floatArrayOf(it * 37f % 360, 0.6f, 0.75f)), it % 6) })
        open()
        fun column(): Int {
            val x = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().maxByOrNull { it.boundsInRoot.width * it.boundsInRoot.height }!!.boundsInRoot.center.x
            return (x / (1920f / 6)).toInt()
        }
        for (gap in listOf(700, 50)) {
            press(22, gap = 700)
            val stood = column()
            val seen = ArrayList<String?>()
            repeat(40) { val was = FocusMemory.get("apps"); press(20, gap = gap); if (gap > 100) { if (FocusMemory.get("apps") != was) seen += FocusMemory.get("apps"); assertTrue("down $it: ${column()}", column() <= stood) } }
            settle(1500)
            repeat(40) { val was = FocusMemory.get("apps"); press(19, gap = gap); if (gap > 100 && FocusMemory.get("apps") != was) assertTrue("up $it at ${FocusMemory.get("apps")}: ${column()}", column() <= stood) }
            settle(1500)
            assertTrue("back at $gap: ${column()}", column() <= stood)
            if (gap > 100) assertTrue("lines: ${seen.size}", seen.size > 8)
            shoot("column-$gap")
            rule.runOnUiThread { Panels.close() }; settle(1500); FocusMemory.remember("apps", ""); open()
        }
    }

    /** A finger moved the shelves on and the highlight stayed behind: the next press brings the line after it. */
    @Test fun aPressAfterAFingerLeftTheHighlightBehind() {
        begin(some + (1..60).map { Made("Sampler $it", Make.entries[it % Make.entries.size], Ink.WHITE, it % 6) })
        open()
        fun scroll(by: Float) { rule.onNodeWithTag(APPS_GRID_TAG).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, by) }; settle(1500) }
        fun seen() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().any { it.boundsInRoot.height > 40f && it.boundsInRoot.top >= 0f && it.boundsInRoot.bottom <= 1080f }
        for ((there, code) in listOf(1400f to 20, 1400f to 19, -1400f to 19)) {
            press(20, 2, gap = 700)
            if (there < 0) press(20, 5, gap = 700)
            val was = FocusMemory.get("apps")
            scroll(there); press(code, gap = 700)
            assertTrue("$there $code: still $was", FocusMemory.get("apps") != was)
            assertTrue("$there $code: out of view", seen())
        }
    }

    /** Up over a name and Right at once: both count. */
    @Test fun aQuickSidewaysPressCounts() {
        begin(some)
        fun walk(down: Int, gap: Int): String? {
            FocusMemory.remember("apps", ""); open()
            press(20, down, gap = 700); press(19, gap = gap); press(22, gap = 1500)
            return FocusMemory.get("apps").also { rule.runOnUiThread { Panels.close() }; settle(1500) }
        }
        for (down in 1..3) assertEquals("$down down", walk(down, 1500), walk(down, 0))
    }

    @Test fun manyApps() {
        begin(some + (1..100).map { Made("Sampler $it", Make.entries[it % Make.entries.size], Ink.HSVToColor(floatArrayOf(it * 37f % 360, 0.6f, 0.75f)), it % 6) })
        open(); shoot("120-a")
        press(20, 5); shoot("120-down")
    }

    @Test fun oneScreen() {
        begin(some)
        ScreenRoles.hasBottom = false
        for ((name, size) in listOf("640" to Triple(640, 480, 1f), "854" to Triple(1920, 1080, 2.25f), "square" to Triple(1080, 1080, 2.25f))) {
            one = size
            settle(1500); open(); shoot("one-$name-a")
            press(20, 2); shoot("one-$name-down")
            rule.runOnUiThread { Panels.close() }; settle(800)
        }
    }

    /** Every one of [names] that is drawn has the height it needs, and is there. */
    private fun whole(at: String, names: List<String>) {
        for (n in names) {
            val nodes = rule.onAllNodesWithText(n, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
            assertTrue("$at: no \"$n\"", nodes.isNotEmpty())
            for (node in nodes) {
                val said = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
                node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(said)
                val t = said.first()
                assertTrue("$at: \"$n\" is cut, ${t.size.height} of ${t.multiParagraph.height}", t.size.height >= t.multiParagraph.height - 0.5f)
            }
        }
    }

    /** Android's largest text, on two screens and on the small one, with a name too long for its tile, in the tallest scripts too. */
    @Test fun largeText() {
        val long = Made("The Long Evening Walk by the Harbour", Make.Round, 0xFF1FA97C.toInt(), pkg = "org.example.longwalk")
        begin(listOf(long) + some)
        words = 1.5f
        for (l in listOf("en", "ar", "ja")) {
            Lang.choose(l)
            for (two in listOf(true, false)) {
                ScreenRoles.hasBottom = two; one = if (two) null else Triple(640, 480, 1f); settle(1500); open()
                val at = "large-${if (two) "two" else "one-640"}-$l"
                shoot(at)
                whole(at, listOf(shelfName(io.github.zahakj.tandem.data.ShelfKind.Lately), shelfName(io.github.zahakj.tandem.data.ShelfKind.More), long.name))
                rule.runOnUiThread { Panels.close() }; settle(800)
            }
        }
    }

    /** The lower screen's row of buttons is there in every frame of the opening: the A's green is looked for. */
    @Test fun theButtonsNeverGo() {
        begin(some)
        HomeStore.updateSettings { it.copy(dock = some.take(3).map { a -> a.pkg }) }
        rule.runOnUiThread { Selection.current = Selected.App(Dock.ALL_APPS) }; settle(1500)
        val mint = Palette.Mint.toArgb()
        fun green(): Int {
            val b = SettingsClarityShot.picture(rule.activity); var n = 0
            for (y in 900 until 1080 step 2) for (x in 1920 until 3160 step 2) {
                val p = b.getPixel(x, y)
                if (listOf(16, 8, 0).all { kotlin.math.abs(((p shr it) and 0xff) - ((mint shr it) and 0xff)) < 24 }) n++
            }
            b.recycle(); return n
        }
        assertTrue("a green A at rest", green() > 40)
        rule.runOnUiThread { Panels.openApps() }
        for (i in 1..30) {
            Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            assertTrue("frame $i: no buttons", green() > 40)
        }
    }

    /** The other library coming and going, as an app is opened and left, doesn't bring the home back under the place. */
    @Test fun theHomeStaysAwayAfterAnApp() {
        begin(some); open()
        fun gone() = HomeAway.of(true).by?.invoke()
        assertEquals("the home has gone", 1f, gone())
        rule.runOnUiThread { second = true }; settle(1000)
        rule.runOnUiThread { second = false }; settle(1000)
        assertEquals("and stays away", 1f, gone())
    }

    /** One installed while the place is open stands in it. */
    @Test fun aNewAppComesByItself() {
        begin(some); open()
        install(listOf(Made("Aardvark", Make.Full, 0xFF2F7DE1.toInt())))
        val changes = io.github.zahakj.tandem.Emulators::class.java.getDeclaredField("changes\$delegate").apply { isAccessible = true }.get(null) as androidx.compose.runtime.MutableIntState
        rule.runOnUiThread { changes.intValue++ }; settle(1500)
        assertTrue("read again", AppsRead.cached.orEmpty().any { it.label == "Aardvark" })
        press(20, 1); press(21, 6); shoot("new-app")
    }

    /** Looking for one that is hidden: the way to it, and there it is. */
    @Test fun aHiddenOneIsFound() {
        begin(some)
        io.github.zahakj.tandem.data.AppPrefs.update(some[3].pkg) { it.copy(hidden = true) }
        open(); rule.runOnUiThread { AppsDrawerState.query = "wayf" }; settle(1000); shoot("hidden-ask")
        rule.runOnUiThread { AppsDrawerState.showHidden = true }; settle(1000); shoot("hidden-found")
        assertEquals(some[3].pkg, on())
    }

    @Test fun lightTheme() {
        begin(some)
        Store.updateSettings { it.copy(look = it.look.copy(theme = "paper")) }; settle(1500)
        open(); shoot("light-two"); rule.runOnUiThread { Panels.close() }; settle(800)
        ScreenRoles.hasBottom = false; one = Triple(1920, 1080, 2.25f); settle(1500); open(); shoot("light-one")
    }

    /** One family in every home's dock: the apps, and All apps beside them. */
    @Test fun docks() {
        begin(some)
        HomeStore.updateSettings { it.copy(dock = some.take(6).map { a -> a.pkg }) }
        for (shape in listOf("rounded", "circle", "square")) {
            Store.updateSettings { it.copy(look = it.look.copy(dockIconShape = shape)) }
            shoot("dock-grid-$shape")
        }
        for (home in listOf("console", "list", "orbit")) {
            Store.updateSettings { it.copy(look = it.look.copy(homeLayout = home)) }
            settle(1500); shoot("dock-$home")
        }
    }

    @Test fun rightToLeftAndLongWords() {
        begin(some)
        for (l in listOf("ar", "fr")) { Lang.choose(l); settle(500); open(); shoot("20-$l"); rule.runOnUiThread { Panels.close() }; settle(500) }
    }

    /** White words stand on the app's colour: never glaring, never mud. */
    @Test fun theGroundReadsUnderWhite() {
        for (h in 0 until 360 step 10) for (s in listOf(0f, 0.1f, 0.3f, 1f)) for (v in listOf(0f, 0.2f, 0.6f, 1f)) {
            val c = AppStageTone.of(Color.hsv(h.toFloat(), s, v))
            assertTrue("$h $s $v -> ${c.luminance()}", 1.05f / (c.luminance() + 0.05f) >= 3.5f)
            assertTrue("$h $s $v is mud", maxOf(c.red, c.green, c.blue) >= 0.29f)
        }
        assertEquals(AppStageTone.Calm, AppStageTone.of(null))
        assertEquals(AppStageTone.Calm, AppStageTone.of(Color.White))
    }
}
