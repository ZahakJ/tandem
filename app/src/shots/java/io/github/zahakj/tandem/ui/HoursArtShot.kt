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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Journal's Hours with very many games in view: each has its picture, or a tile that says which it is, and the page
 * holds no more than it may. hours/<what>.png and hours/bytes-<games>.txt, over made-up games with made-up art.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HoursArtShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "hours").apply { mkdirs() } }
    private val today = LocalDate.of(2026, 12, 24)
    private val first = listOf("Amber", "Birch", "Cinder", "Dune", "Ember", "Fern", "Gale", "Harbor", "Iris", "Juniper", "Kelp", "Lumen", "Moss", "Nectar", "Opal")
    private val second = listOf("Trail", "Racers", "Lighthouse", "Tactics", "Garden", "Odyssey", "Parade", "Workshop", "Drift", "Kingdom")
    private var wide = 1920
    private var high = 1080
    private var density = 369f / 160f
    private var words = 1f

    private fun settle(ms: Int = 1500) { Snapshot.sendApplyNotifications(); repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) } }

    /** Thin lines over the art: only a picture as large as a mountain wants still has them. */
    private var fine = false
    /** Of the games, those of the month before have never been seen: half are played then, the others now. */
    private var apart = false
    /** Every game has a picture. */
    private var all = false

    /** Lets no picture be read until it is opened. */
    @Volatile private var gate = java.util.concurrent.CountDownLatch(1)
    private val held by lazy { java.util.concurrent.Executors.newFixedThreadPool(4).asCoroutineDispatcher() }
    private fun hold() { gate = java.util.concurrent.CountDownLatch(1); holdPictures() }
    private fun holdPictures() = HomeLayoutsShot().loader(object : kotlinx.coroutines.CoroutineDispatcher() {
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { held.executor.execute { gate.await(); block.run() } }
    })

    /** A made-up sky over made-up hills, each game's of its own color. */
    private fun art(i: Int, w: Int, h: Int): String {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "hours-$i-$w-$fine.jpg")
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
        val games = (0 until n).map { i -> val p = libs[i % libs.size].platform; val t = "${first[i % 15]} ${second[i / 15]}"; Game(p, File("/sdcard/ROMs/${p.id}/$t.bin"), t, null) }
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
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, look = if (theme.isEmpty()) it.look else it.look.copy(theme = theme)) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        ToolsStore.update { io.github.zahakj.tandem.data.ToolsState() }
        ToolsStore.update(ToolPlans.Journal) { it.withLayout(ToolPlans.Journal, ToolPlans.HOURS) }
        JournalData.clock = { today }; JournalData.weekStart = DayOfWeek.MONDAY; JournalData.extraPictures = emptyList(); GameFeats.extra = emptyList()
        StatsArt.clear()
        val games = library(n, none)
        if (hold) holdPictures()
        // All of them in this month, and of a week's all from Monday to today; half of them in the two months before too.
        val days = if (span == StatSpan.Week) 4 else 24
        HomeStore.editSessions {
            if (apart) games.mapIndexed { i, g -> sit(g, (if (i % 2 == 0) today else today.minusMonths(1)).minusDays(i / 2 % 20L), 11 * 60 + i * 53 % 600, 40 + i * 29 % 70) } else games.mapIndexed { i, g -> sit(g, today.minusDays(i % days.toLong()), 10 * 60 + i / days * (if (span == StatSpan.Week) 50 else 100) + (if (span == StatSpan.Week) i * 13 % 30 else i * 53 % 190), 40 + i * 29 % 70) } +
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
        if (host) { settle(1500); return games }
        if (hold) settle(2500) else arrived(games)
        return games
    }

    private fun withArt(games: List<Game>) = games.filter { Store.get(it.key).let { m -> m.hero != null || m.box != null } }
    private fun arrived(games: List<Game>) { settle(2500); for (i in 0 until 40) { if (withArt(games).all { StatsArt.now(it.key) != null }) break; settle(300) }; settle(1000) }

    private fun shot(): Bitmap = SettingsClarityShot.picture(rule.activity).let { Bitmap.createBitmap(it, 0, 0, wide, high) }
    private fun save(name: String, b: Bitmap = shot()) = b.also { File(dir, "$name.png").outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 100, o) } }

    /** Bytes of every picture the page keeps, whatever it keeps of each. */
    private fun bytes(): Long {
        val kept = StatsArt::class.java.getDeclaredField("kept").apply { isAccessible = true }.get(StatsArt) as LruCache<*, *>
        val seen = java.util.IdentityHashMap<Bitmap, Boolean>()
        for (v in kept.snapshot().values) for (f in v!!.javaClass.declaredFields) if (f.type == Bitmap::class.java) (f.apply { isAccessible = true }.get(v) as Bitmap?)?.let { seen[it] = true }
        return seen.keys.sumOf { it.allocationByteCount.toLong() }
    }

    private fun all(n: Int, most: Long) {
        val games = open(n, StatSpan.Month)
        save("month-$n")
        val have = withArt(games).count { StatsArt.now(it.key) != null }
        File(dir, "bytes-$n.txt").writeText("$n games: ${bytes()} bytes for $have of ${withArt(games).size} pictures\n")
        assertEquals("every game with art has its picture", withArt(games).size, have)
        assertTrue("${bytes()} bytes", bytes() <= most)
    }

    private fun points(b: Bitmap, from: Int = 0) = IntArray((wide - from) * high).also { b.getPixels(it, 0, wide - from, from, 0, wide - from, high) }
    /** How many points of [a] are another color in [b], by more than [by] of 255. */
    private fun differ(a: IntArray, b: IntArray, by: Int) = a.indices.count { i -> listOf(0, 8, 16).any { kotlin.math.abs((a[i] shr it and 255) - (b[i] shr it and 255)) > by } }

    private val megabyte = 1024 * 1024L
    @Test fun ten() = all(10, 7 * megabyte)
    @Test fun forty() = all(40, 12 * megabyte)
    @Test fun sixty() = all(60, 12 * megabyte)
    @Test fun aHundredAndFifty() = all(150, 12 * megabyte)

    /** A week with sixty games: nowhere the grey of a game without a color. */
    @Test fun noGreyBlocks() {
        open(60, StatSpan.Week)
        val b = save("week-60")
        val grey = Snapshot.withMutableSnapshot { StatsInks.rest.toArgb() }
        val px = IntArray(wide * high).also { b.getPixels(it, 0, wide, 0, 0, wide, high) }
        assertEquals("grey pixels", 0, px.count { it == grey })
    }

    /** Two months away and back: no picture was let go, and the page is as it was. One that had a wider place meanwhile may be sharper now. */
    @Test fun awayAndBack() {
        val games = open(60, StatSpan.Month)
        val before = save("back-1")
        for (m in listOf(1L, 2L, 1L)) { rule.runOnUiThread { JournalUi.goDay(today.minusMonths(m)) }; settle(1500) }
        for (g in withArt(games)) assertTrue("${g.title} is still there", StatsArt.now(g.key) != null)
        rule.runOnUiThread { JournalUi.goDay(today) }; settle(1500)
        val a = points(before)
        val other = differ(a, points(save("back-2")), 24)
        File(dir, "back.txt").writeText("$other of ${a.size} points differ to the eye\n")
        assertTrue("$other points changed", other < a.size / 1000)
    }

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

    /** The page at rest with colored tiles, then its pictures come: softly, never from one frame to the next, and not in many waves. */
    @Test fun picturesComeSoftly() {
        val games = open(60, StatSpan.Month, hold = true)
        // Beside the list of games, whose covers are its own.
        val from = 720
        var last: IntArray? = null
        val jumps = ArrayList<Int>()
        gate.countDown()
        film("film-first", every = 4) { b -> val now = points(b, from); last?.let { jumps += differ(it, now, 60) }; last = now }
        arrived(games)
        File(dir, "film-first.txt").writeText("points that jump, frame by frame: $jumps\n")
        assertTrue("the pictures have come", withArt(games).all { StatsArt.now(it.key) != null })
        assertTrue("points that jump: $jumps", jumps.max() < 2000)
    }

    /** What a game's tile without a picture may look like: as much color as this is no quiet shade. */
    private fun colored(b: IntArray) = b.count { p -> val c = listOf(p shr 16 and 255, p shr 8 and 255, p and 255); c.max() - c.min() > 45 }

    /**
     * The Journal opened from the home as it is on a handheld, with its page turn, and a month nobody has looked at, in the
     * frames a handheld had: one of them late as the pictures come. [pictures]: in which frame they may be read.
     */
    private fun softly(name: String, pictures: Int, turn: Boolean) {
        val from = 720
        rule.runOnUiThread { Places.closeAll(); JournalUi.close() }; settle(1500)
        rule.runOnUiThread { StatsArt.clear() }
        if (turn) { rule.runOnUiThread { JournalUi.show(StatSpan.Month) }; for (i in 0 until 200) { settle(300); if (readNow()) break; Thread.sleep(50) }; settle(900); assertTrue("the month before the turn has its pictures", readNow()) }
        hold()
        rule.runOnUiThread { if (turn) JournalUi.goDay(today.minusMonths(1)) else JournalUi.show(StatSpan.Month) }
        val sheet = Bitmap.createBitmap(8 * 484, 6 * 274, Bitmap.Config.ARGB_8888)
        val to = Canvas(sheet)
        var last: IntArray? = null
        var loud = 0; var late = -1
        val jumps = ArrayList<Int>()
        for (i in 0 until 48) {
            if (i == pictures) { gate.countDown(); Thread.sleep(400) }
            // As the pictures come a frame is late, as on the handheld; not while the page itself comes in, which would jump by it.
            val first = late < 0 && i > pictures && readNow()
            if (first) late = i
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(if (first && i !in 5..15) 48 else 16); rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(8)
            val b = shot()
            val now = points(b, from)
            last?.let { jumps += differ(it, now, 60) }
            last = now
            if (i < pictures) loud = maxOf(loud, colored(now))
            to.drawBitmap(b, null, android.graphics.Rect(0, 0, 480, 270).apply { offset(i % 8 * 484, i / 8 * 274) }, Paint(Paint.FILTER_BITMAP_FLAG))
            b.recycle()
        }
        save(name, sheet)
        found += "$name: pictures in frame $late, colored points before them $loud, points that jump $jumps"
        // The line around the day in view has a color of its own. A month's turn changes the page itself until the pictures may be read.
        if (!turn && loud > 15000) wrong += "$name: $loud points of color before the pictures"
        if (late < 0) wrong += "$name: the pictures never came"
        val own = if (turn) pictures - 1 else 0
        if (jumps.drop(own).max() > 2000) wrong += "$name: a jump of ${jumps.drop(own).max()} points"
    }
    private val found = ArrayList<String>()
    private val wrong = ArrayList<String>()
    private fun readNow() = JournalUi.day.let { d -> JournalData.days.filterKeys { it.month == d.month }.values.flatMap { it.games } }.let { k -> k.isNotEmpty() && k.all { StatsArt.now(it) != null } }

    private fun opening(still: Boolean) {
        all = true; apart = true
        open(60, StatSpan.Month, host = true)
        // As a handheld that saves its battery has it: Android's own animators stand still, the page's frames go on.
        val scale = android.animation.ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType)
        if (still) scale.invoke(null, 0f)
        try {
            val kind = if (still) "still" else "moving"
            for (at in listOf(0, 8, 24)) softly("open-$kind-$at", at, turn = false)
            softly("turn-$kind", if (still) 6 else 18, turn = true)
        } finally { scale.invoke(null, 1f); gate.countDown() }
        File(dir, "softly-${if (still) "still" else "moving"}.txt").writeText((found + wrong).joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun opensSoftly() = opening(still = false)
    @Test fun opensSoftlyWhileAndroidsAnimationsStandStill() = opening(still = true)

    /** A month nobody has looked at yet. */
    @Test fun anUnseenMonth() {
        apart = true
        open(60, StatSpan.Month)
        save("unseen-before")
        rule.runOnUiThread { JournalUi.goDay(today.minusMonths(1)) }
        film("film-unseen", every = 3)
        settle(1500); save("unseen-after")
    }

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
    private fun layout(id: String) { rule.runOnUiThread { ToolsStore.update(ToolPlans.Journal) { it.withLayout(ToolPlans.Journal, id) } }; settle(2500) }

    /** The picture saved from the hours, and from the days with nothing read before, is the one saved from the mountains. */
    @Test fun theSavedPictureIsSharp() {
        fine = true
        open(60, StatSpan.Month)
        val top = JournalUi.scene.hills.take(6).map { it.key }.filter { StatsArt.now(it) != null }
        val large = top.isNotEmpty() && top.all { StatsArt.now(it)!!.width >= 480 }
        val hours = saved("saved-hours")
        layout(ToolPlans.ART)
        rule.runOnUiThread { StatsArt.clear() }
        val days = saved("saved-days")
        layout(ToolPlans.HILLS)
        settle(2500)
        val hills = saved("saved-hills")
        val other = listOf(differ(hours, hills, 24), differ(days, hills, 24))
        File(dir, "saved.txt").writeText("points other than in the picture saved from the mountains: from the hours ${other[0]}, from the days ${other[1]}\n")
        assertTrue("$other", other.max() < hills.size / 2000)
        assertTrue("the mountains' pictures are there before they are asked for", large)
    }

    @Test fun paperArabic() { open(60, StatSpan.Month, "ar", "paper"); save("month-60-paper-ar"); rule.runOnUiThread { JournalUi.pickSpan(StatSpan.Week) }; settle(2500); save("week-60-paper-ar") }
    @Test fun noArtAtAll() { open(40, StatSpan.Month, none = true); save("none-month"); rule.runOnUiThread { JournalUi.pickSpan(StatSpan.Week) }; settle(2500); save("none-week") }
    @Test fun noArtAtAllPaper() { open(40, StatSpan.Month, theme = "paper", none = true); save("none-month-paper") }
    @Test fun noArtLarge() { words = 1.3f; open(40, StatSpan.Month, none = true); save("none-month-large"); rule.runOnUiThread { JournalUi.pickSpan(StatSpan.Week) }; settle(2500); save("none-week-large") }
    @Test fun oneScreen() { open(60, StatSpan.Month, one = true); save("one-60") }
    @Test fun oneSmall() { wide = 640; high = 480; density = 1.5f; open(60, StatSpan.Month, one = true); save("one640-60") }
    @Test fun oneSmallPaperArabic() { wide = 640; high = 480; density = 1.5f; open(60, StatSpan.Month, "ar", "paper", one = true); save("one640-60-paper-ar") }
}
