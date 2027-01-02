package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Journal with very many games in view. The Play log's icons stand on quiet tiles until their pictures come, softly, one
 * without any says its name, and only what is in sight is kept. The art of the days and the hills come in as softly, also in a
 * month not seen before, and the picture saved is as sharp from each of them. journal-art/<what>.png and journal-art/bytes-<games>.txt, over made-up games with made-up art.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class JournalArtShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "journal-art").apply { mkdirs() } }
    private val today = LocalDate.of(2026, 12, 24)
    private val first = listOf("Amber", "Birch", "Cinder", "Dune", "Ember", "Fern", "Gale", "Harbor", "Iris", "Juniper", "Kelp", "Lumen", "Moss", "Nectar", "Opal")
    private val second = listOf("Trail", "Racers", "Lighthouse", "Tactics", "Garden", "Odyssey", "Parade", "Workshop", "Drift", "Kingdom")
    private val pictures = HomeLayoutsShot()
    private var wide = 1920
    private var high = 1080
    private var density = 369f / 160f
    private var words = 1f
    private var layout = ToolPlans.LOG
    /** Thin lines over the art: only a picture as large as a hill wants still has them. */
    private var fine = false
    /** Of the games, those of the month before have never been seen: half are played then, the others now. */
    private var apart = false
    /** Every game has a picture. */
    private var all = false

    private fun settle(ms: Int = 1500) { Snapshot.sendApplyNotifications(); repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) } }

    /** Lets no picture be read until it is opened. */
    @Volatile private var gate = java.util.concurrent.CountDownLatch(1)
    private val held by lazy { java.util.concurrent.Executors.newFixedThreadPool(4).asCoroutineDispatcher() }
    private fun holdPictures() = pictures.loader(object : kotlinx.coroutines.CoroutineDispatcher() {
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { held.executor.execute { gate.await(); block.run() } }
    })

    /** A made-up sky over made-up hills, each game's of its own color. */
    private fun art(i: Int, w: Int, h: Int): String {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "journal-art-$i-$w-$fine.jpg")
        fun c(s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf(i * 47f % 360f, s, v))
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val to = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), c(0.45f, 0.95f), c(0.75f, 0.5f), Shader.TileMode.CLAMP); to.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.color = android.graphics.Color.argb(230, 255, 244, 214); to.drawCircle(w * (0.35f + i % 5 * 0.08f), h * 0.35f, minOf(w, h) * 0.16f, p)
        p.color = c(0.8f, 0.28f)
        to.drawPath(android.graphics.Path().apply { moveTo(0f, h.toFloat()); for (n in 0..8) lineTo(w * n / 8f, h * (if ((n + i) % 2 == 0) 0.58f else 0.78f)); lineTo(w.toFloat(), h.toFloat()); close() }, p)
        if (fine) { p.color = android.graphics.Color.argb(200, 255, 255, 255); p.strokeWidth = w / 320f; for (n in 0 until 54) to.drawLine(w * n / 54f, 0f, w * n / 54f, h.toFloat(), p) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        b.recycle()
        return f.path
    }

    /** [n] games: most with wide art, every fifth with a cover alone, every tenth with no picture ([none]: not one has any). */
    private fun library(n: Int, none: Boolean): List<Game> {
        val libs = Libraries.all.orEmpty()
        val games = (0 until n).map { i -> val p = libs[i % libs.size].platform; val t = "${first[i % 15]} ${second[i / 15 % 10]}" + if (i < 150) "" else " ${i / 150 + 1}"; Game(p, File("/sdcard/ROMs/${p.id}/$t.bin"), t, null) }
        Libraries.all = libs.map { l -> PlatformLibrary(l.platform, games.filter { it.platform.id == l.platform.id }, l.art) }
        Store.updateAll(games.withIndex().associate { (i, g) ->
            val bare = none || !all && i % 10 == 7
            val cover = i % 5 == 3
            g.key to { m: GameMeta -> m.copy(hero = if (bare || cover) null else art(i, 1280, 720), box = if (bare || !cover) null else art(i, 600, 840)) }
        })
        return games
    }

    private fun sit(g: Game, day: LocalDate, minute: Int, long: Int) = PlaySession(g.key, day.atTime(minute / 60, minute % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), long * 60L)

    private fun open(n: Int, span: StatSpan, tag: String = "en", theme: String = "", one: Boolean = false, none: Boolean = false, hold: Boolean = false, host: Boolean = false): List<Game> {
        Places.closeAll(); JournalUi.close()
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        pictures.apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, look = if (theme.isEmpty()) it.look else it.look.copy(theme = theme)) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        ToolsStore.update { io.github.zahakj.tandem.data.ToolsState() }
        ToolsStore.update(ToolPlans.Journal) { it.withLayout(ToolPlans.Journal, layout) }
        JournalData.clock = { today }; JournalData.weekStart = DayOfWeek.MONDAY; JournalData.extraPictures = emptyList(); GameFeats.extra = emptyList()
        StatsArt.clear()
        val games = library(n, none)
        if (hold) holdPictures()
        // All of them in this month, and of a week's all from Monday to today; half of them in the two months before too.
        val days = if (span == StatSpan.Week) 4 else 24
        HomeStore.editSessions {
            // A year has every game in each of its months.
            if (span == StatSpan.Year) games.flatMapIndexed { i, g -> (0L until 12L).map { m -> sit(g, today.minusMonths(m).minusDays(i % 20L), 8 * 60 + i * 37 % 800, 10 + i * 29 % 50) } }
            else if (apart) games.mapIndexed { i, g -> sit(g, (if (i % 2 == 0) today else today.minusMonths(1)).minusDays(i / 2 % 20L), 11 * 60 + i * 53 % 600, 40 + i * 29 % 70) }
            else games.mapIndexed { i, g -> sit(g, today.minusDays(i % days.toLong()), 10 * 60 + i / days * (if (span == StatSpan.Week) 50 else 100) + (if (span == StatSpan.Week) i * 13 % 30 else i * 53 % 190), 40 + i * 29 % 70) } +
                games.take(n / 2).flatMapIndexed { i, g -> listOf(1L, 2L).map { m -> sit(g, today.minusMonths(m).minusDays(i % 20L), 11 * 60 + i * 37 % 600, 50 + i * 17 % 60) } }
        }
        StatsData.gather(); JournalData.gather()
        rule.mainClock.autoAdvance = false
        // Before the page is there: it would read the pictures of the real day's month first.
        if (!host) rule.runOnUiThread { JournalUi.show(); JournalUi.pickSpan(span); JournalUi.goDay(today) }
        rule.setContent {
            val conf = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current).apply { fontScale = words; screenWidthDp = (wide / density).toInt(); screenHeightDp = (high / density).toInt() }
            CompositionLocalProvider(LocalDensity provides Density(density, words), androidx.compose.ui.platform.LocalConfiguration provides conf, LocalLibraryGuest provides true) {
                Themes.Driver()
                val d = LocalDensity.current
                Box(Modifier.size(with(d) { wide.toDp() }, with(d) { high.toDp() }).clipToBounds().background(Color.Black)) { TandemTheme { if (host) JournalHost() else JournalPage() } }
            }
        }
        if (hold || host) settle(2500) else arrived()
        return games
    }

    private fun shot(): Bitmap = SettingsClarityShot.picture(rule.activity).let { p -> Bitmap.createBitmap(p, 0, 0, wide, high).also { if (it !== p) p.recycle() } }
    private fun save(name: String, b: Bitmap = shot()) = b.also { File(dir, "$name.png").outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 100, o) } }

    private fun points(b: Bitmap, from: Int = 0, to: Int = high) = IntArray((wide - from) * to).also { b.getPixels(it, 0, wide - from, from, 0, wide - from, to) }
    /** How many points of [a] are another color in [b], by more than [by] of 255. */
    private fun differ(a: IntArray, b: IntArray, by: Int) = a.indices.count { i -> listOf(0, 8, 16).any { kotlin.math.abs((a[i] shr it and 255) - (b[i] shr it and 255)) > by } }

    /** [frames] a sixtieth of a second apart, every [every]th on a sheet of 4 by 5: what a press or a picture that comes looks like. */
    private fun film(name: String, every: Int, frames: Int = every * 20, seen: (Bitmap) -> Unit = {}) {
        val sheet = Bitmap.createBitmap(4 * 644, 5 * 364, Bitmap.Config.ARGB_8888)
        val to = Canvas(sheet)
        for (i in 0 until frames) {
            val b = shot()
            seen(b)
            if (i % every == 0 && i / every < 20) to.drawBitmap(b, null, android.graphics.Rect(0, 0, 640, 360).apply { offset(i / every % 4 * 644, i / every / 4 * 364) }, Paint(Paint.FILTER_BITMAP_FLAG))
            b.recycle()
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(25)
        }
        save(name, sheet)
    }

    /** Until nothing is being read any more. */
    private fun arrived() { settle(2500); for (i in 0 until 40) { if (pictures.loading.get() == 0) break; settle(300) }; settle(1000) }
    private fun icons() = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("journal-item") or androidx.compose.ui.test.hasTestTag("journal-item-on")).fetchSemanticsNodes().size
    private fun kept() = coil.Coil.imageLoader(rule.activity).memoryCache?.size ?: 0

    /** On one screen, where the games stand beside the days. However many games, the pictures in memory are those in sight, each as large as it is drawn. */
    private fun inSight(n: Int) {
        open(n, StatSpan.Month, one = true)
        save("month-$n")
        File(dir, "bytes-$n.txt").writeText("$n games: ${icons()} icons in sight, ${kept()} bytes of pictures\n")
        assertTrue("$n games, ${icons()} icons", icons() in 8..45)
        // Those in sight and the few beside the day, at most 288 by 288 but for the chosen one.
        assertTrue("${kept()} bytes for ${icons()} icons", kept() in 1..(icons() + 8) * 420_000)
    }
    @Test fun forty() = inSight(40)
    @Test fun aHundredAndFifty() = inSight(150)

    /** The page at rest with quiet tiles, then its pictures come: softly, never from one frame to the next. */
    @Test fun picturesComeSoftly() {
        open(60, StatSpan.Month, one = true, hold = true)
        val before = save("quiet")
        val quiet = points(before)
        var last: IntArray? = null
        val jumps = ArrayList<Int>()
        gate.countDown()
        film("film-first", every = 3, frames = 70) { b -> val now = points(b); last?.let { jumps += differ(it, now, 60) }; last = now }
        arrived()
        val after = points(save("there"))
        File(dir, "film-first.txt").writeText("points that jump, frame by frame: $jumps; other at the end: ${differ(quiet, after, 60)}\n")
        assertTrue("the pictures have come", differ(quiet, after, 60) > 20_000)
        assertTrue("points that jump: $jumps", jumps.max() < 4000)
    }

    /** Away and back: the page is as it was. */
    @Test fun awayAndBack() {
        open(20, StatSpan.Month)
        val before = points(save("back-1"))
        rule.runOnUiThread { JournalUi.goDay(today.minusMonths(6)) }; settle(1500)
        rule.runOnUiThread { JournalUi.goDay(today) }; settle(1600)
        val other = differ(before, points(save("back-2")), 24)
        assertTrue("$other points changed", other < before.size / 500)
    }

    // ---- the days and the hills

    private fun hills() { layout = ToolPlans.HILLS }
    private fun days() { layout = ToolPlans.ART }
    private fun there() = if (layout == ToolPlans.HILLS) pictured(JournalUi.scene).let { k -> k.isNotEmpty() && k.all { StatsArt.now(it) != null || StatsArt.bare(it) } } else pictures.loading.get() == 0

    /** What a game's tile without a picture may look like: as much color as this is no quiet shade. */
    private fun colored(b: IntArray) = b.count { p -> val c = listOf(p shr 16 and 255, p shr 8 and 255, p and 255); c.max() - c.min() > 45 }

    private val found = ArrayList<String>()
    private val wrong = ArrayList<String>()

    /**
     * The Journal opened from the home as it is on a handheld, with its page turn, and a month nobody has looked at, in the
     * frames a handheld had: one of them late as the pictures come. [at]: in which frame they may be read.
     */
    private fun softly(name: String, at: Int, turn: Boolean) {
        val from = 720
        rule.runOnUiThread { Places.closeAll(); JournalUi.close() }; settle(1500)
        rule.runOnUiThread { StatsArt.clear() }; coil.Coil.imageLoader(rule.activity).memoryCache?.clear()
        if (turn) { rule.runOnUiThread { JournalUi.show(StatSpan.Month) }; settle(900); for (i in 0 until 60) { if (there()) break; settle(300) }; settle(900); assertTrue("the month before the turn has its pictures", there()) }
        gate = java.util.concurrent.CountDownLatch(1); holdPictures()
        rule.runOnUiThread { if (turn) JournalUi.goDay(today.minusMonths(1)) else JournalUi.show(StatSpan.Month) }
        val sheet = Bitmap.createBitmap(8 * 484, 6 * 274, Bitmap.Config.ARGB_8888)
        val to = Canvas(sheet)
        var last: IntArray? = null
        var loud = 0; var late = -1
        val jumps = ArrayList<Int>()
        for (i in 0 until 48) {
            if (i == at) { gate.countDown(); Thread.sleep(400) }
            // As the pictures come a frame is late, as on the handheld; not while the page itself comes in, which would jump by it.
            val first = late < 0 && i > at && there()
            if (first) late = i
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(if (first && i !in 5..15) 48 else 16); rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(8)
            val b = shot()
            // The days under the hills are the image loader's, whose fade this one's leaves out.
            val now = points(b, from, if (layout == ToolPlans.HILLS) high * 3 / 4 else high)
            last?.let { jumps += differ(it, now, 60) }
            last = now
            if (i < at) loud = maxOf(loud, colored(now))
            to.drawBitmap(b, null, android.graphics.Rect(0, 0, 480, 270).apply { offset(i % 8 * 484, i / 8 * 274) }, Paint(Paint.FILTER_BITMAP_FLAG))
            b.recycle()
        }
        save(name, sheet).recycle()
        found += "$name: pictures in frame $late, colored points before them $loud, points that jump $jumps"
        // The hills have their games' colors from the first frame on; the days wait on quiet tiles.
        if (!turn && layout == ToolPlans.ART && loud > 15000) wrong += "$name: $loud points of color before the pictures"
        if (late < 0) wrong += "$name: the pictures never came"
        // A month's turn changes the page itself until the pictures may be read.
        val own = if (turn) at - 1 else 0
        // As they rise the hills themselves change 30000 a frame, and 3000 in their last; all of them at once are 250000.
        if (jumps.drop(own).max() > if (layout == ToolPlans.HILLS) 40_000 else 2000) wrong += "$name: a jump of ${jumps.drop(own).max()} points"
        if (layout == ToolPlans.HILLS && at >= 24 && jumps.drop(at - 1).max() > 5000) wrong += "$name: a jump of ${jumps.drop(at - 1).max()} points as the pictures come"
    }

    private fun opening(still: Boolean) {
        all = true; apart = true
        val name = "${if (layout == ToolPlans.HILLS) "hills" else "days"}-${if (still) "still" else "moving"}"
        open(60, StatSpan.Month, host = true)
        // As a handheld that saves its battery has it: Android's own animators stand still, the page's frames go on.
        val scale = android.animation.ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType)
        if (still) scale.invoke(null, 0f)
        try {
            for (at in listOf(0, 8, 24)) softly("open-$name-$at", at, turn = false)
            // The hills of another month rise for nearly half a second.
            softly("turn-$name", if (layout == ToolPlans.HILLS) 30 else if (still) 6 else 18, turn = true)
        } finally { scale.invoke(null, 1f); gate.countDown() }
        File(dir, "softly-$name.txt").writeText((found + wrong).joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
    @Test fun theDaysOpenSoftly() { days(); opening(still = false) }
    @Test fun theDaysOpenSoftlyWhileAndroidsAnimationsStandStill() { days(); opening(still = true) }
    @Test fun theHillsOpenSoftly() { hills(); opening(still = false) }
    @Test fun theHillsOpenSoftlyWhileAndroidsAnimationsStandStill() { hills(); opening(still = true) }

    /** A month nobody has looked at yet: its pictures come too, and the month left is as it was when one goes back. */
    private fun anUnseenMonth(name: String) {
        apart = true
        open(60, StatSpan.Month)
        val before = points(save("$name-unseen-before"))
        rule.runOnUiThread { JournalUi.goDay(today.minusMonths(1)) }
        film("film-$name-unseen", every = 3)
        arrived(); save("$name-unseen-after")
        assertTrue("its pictures have come", there())
        rule.runOnUiThread { JournalUi.goDay(today) }; settle(1500); arrived()
        val other = differ(before, points(save("$name-unseen-back")), 24)
        assertTrue("$other points changed", other < before.size / 500)
    }
    @Test fun anUnseenMonthOfDays() { days(); anUnseenMonth("days") }
    @Test fun anUnseenMonthOfHills() { hills(); anUnseenMonth("hills") }

    private fun saved(name: String): IntArray {
        JournalUi.saved = null
        // No picture is read for the first half second.
        gate = java.util.concurrent.CountDownLatch(1); holdPictures()
        rule.runOnUiThread { JournalUi.more(); ToolMenu.pick("save") }
        // Here nothing is drawn until a picture is asked for: one for every frame, as the device has it.
        for (i in 0 until 400) { if (JournalUi.saved != null) break; if (i == 30) gate.countDown(); Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); shot().recycle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(20) }
        gate.countDown()
        val f = JournalUi.saved ?: throw AssertionError("no picture was saved")
        f.copyTo(File(dir, "$name.png"), overwrite = true)
        return points(android.graphics.BitmapFactory.decodeFile(f.path))
    }
    private fun wear(id: String) { layout = id; rule.runOnUiThread { ToolsStore.update(ToolPlans.Journal) { it.withLayout(ToolPlans.Journal, id) } }; settle(2500) }

    /** The picture saved from the log, and from the days with nothing read before, is the one saved from the hills. */
    @Test fun theSavedPictureIsSharp() {
        fine = true
        open(60, StatSpan.Month)
        val log = saved("saved-log")
        wear(ToolPlans.ART)
        rule.runOnUiThread { StatsArt.clear() }
        val days = saved("saved-days")
        wear(ToolPlans.HILLS)
        settle(2500)
        val top = pictured(JournalUi.scene).mapNotNull { StatsArt.now(it) }
        assertTrue("the hills' pictures are large", top.isNotEmpty() && top.all { it.width >= 480 })
        val hills = saved("saved-hills")
        val other = listOf(differ(log, hills, 24), differ(days, hills, 24))
        File(dir, "saved.txt").writeText("points other than in the picture saved from the hills: from the log ${other[0]}, from the days ${other[1]}\n")
        assertTrue("$other", other.max() < hills.size / 2000)
    }

    // ---- the log's year

    /** Four hundred games in every month: how long a frame takes while the bars grow in and while the highlight goes from game to game. */
    @Test fun aYearOfFourHundredGames() {
        open(400, StatSpan.Year, none = true)
        save("year-400")
        fun frames(what: String, n: Int, act: (Int) -> Unit): String {
            val took = ArrayList<Double>()
            for (i in 0 until n) { rule.runOnUiThread { act(i) }; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); val from = System.nanoTime(); SettingsClarityShot.picture(rule.activity).recycle(); took += (System.nanoTime() - from) / 1e6 }
            took.sort()
            return "$what: half of $n frames under %.1f ms, nine in ten under %.1f ms\n".format(took[n / 2], took[n * 9 / 10])
        }
        val out = StringBuilder()
        // Once before it counts, for the code to be warm.
        for (round in 0..1) {
            out.clear()
            out.append(frames("at rest", 40) {})
            out.append(frames("the bars grow in", 120) { if (it % 30 == 0) JournalUi.turn(if (it % 60 == 0) -1 else 1) })
            settle(); rule.runOnUiThread { JournalUi.onKey(android.view.KeyEvent.KEYCODE_DPAD_DOWN, true, 0); JournalUi.onKey(android.view.KeyEvent.KEYCODE_DPAD_DOWN, false, 0) }
            out.append(frames("to the games and back", 120) { if (it % 12 == 11) JournalUi.onKey(if (it % 24 == 11) android.view.KeyEvent.KEYCODE_BUTTON_B else android.view.KeyEvent.KEYCODE_DPAD_DOWN, true, 0) })
            rule.runOnUiThread { if (JournalUi.inDay) JournalUi.onKey(android.view.KeyEvent.KEYCODE_BUTTON_B, true, 0) }; settle()
        }
        File(dir, "year-400.txt").writeText(out.toString())
    }

    @Test fun noArtAtAll() { open(40, StatSpan.Month, none = true); save("none-month") }
    @Test fun noArtAtAllPaperArabic() { open(40, StatSpan.Month, "ar", "paper", none = true); save("none-month-paper-ar") }
    @Test fun paperArabic() { open(60, StatSpan.Month, "ar", "paper"); save("month-60-paper-ar") }
    @Test fun noArtLarge() { words = 1.3f; open(40, StatSpan.Month, none = true); save("none-month-large") }
    @Test fun large() { words = 1.3f; open(60, StatSpan.Month); save("month-60-large") }
    @Test fun oneScreen() { open(60, StatSpan.Month, one = true); save("one-60") }
    @Test fun oneSmall() { wide = 640; high = 480; density = 1.5f; open(60, StatSpan.Month, one = true); save("one640-60") }
    @Test fun oneSmallPaperArabic() { wide = 640; high = 480; density = 1.5f; open(60, StatSpan.Month, "ar", "paper", one = true); save("one640-60-paper-ar") }
    @Test fun oneSmallNoArt() { wide = 640; high = 480; density = 1.5f; open(40, StatSpan.Month, one = true, none = true); save("one640-none") }
}
