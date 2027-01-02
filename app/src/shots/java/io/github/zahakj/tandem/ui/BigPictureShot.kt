package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The icon grid below and one big picture above: what each kind of thing looks like there, and how one gives way to the next. Only with `-Ptandem.shots`. */
class BigPictureShot : OneScreenPages() {
    /** What this process holds now and held at most, in MB, and how many big pictures were loaded and are alive. */
    private val loads = java.util.Collections.synchronizedList(ArrayList<java.lang.ref.WeakReference<android.graphics.Bitmap>>())
    @Volatile private var widest = 0
    private companion object { val said = ArrayList<String>() }
    private fun memory(at: String) {
        val s = java.io.File("/proc/self/status").readLines().filter { it.startsWith("VmRSS") || it.startsWith("VmHWM") }.joinToString { l -> l.substringBefore(':') + " " + l.filter(Char::isDigit).toLong() / 1024 }
        val alive = loads.mapNotNull { it.get() }.filter { !it.isRecycled }
        said += "$at: $s, loaded ${loads.size}, alive ${alive.size} of ${alive.sumOf { it.allocationByteCount.toLong() } / 1_000_000} MB, heap ${Runtime.getRuntime().run { totalMemory() - freeMemory() } / 1_000_000}"
        note("picture-memory", said)
    }
    /** Hears of every picture asked for past the image cache: only the big ones are. */
    private fun listen() = rule.runOnUiThread {
        val own = coil.Coil.imageLoader(rule.activity)
        coil.Coil.setImageLoader(own.newBuilder().eventListener(object : coil.EventListener {
            override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) {
                if (request.memoryCachePolicy == coil.request.CachePolicy.DISABLED) (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let { widest = maxOf(widest, it.width); loads += java.lang.ref.WeakReference(it) }
            }
        }).build())
    }

    private fun look(f: (Look) -> Look) = rule.runOnUiThread { Store.updateSettings { it.copy(look = f(it.look)) } }
    private val picture: (Look) -> Look = { it.copy(gridDetails = BigPicture.ID, wallBottom = "weave", tileFrame = "thick", barStyle = "edge", dockStyle = "edge", barButtons = "line") }
    private val plain: (Look) -> Look = { it.copy(gridDetails = "spotlight", wallBottom = "theme", wallTop = "theme", tileFrame = "none", barStyle = "floating", dockStyle = "bar", barButtons = "colourful", theme = "pastel-night") }

    private val keys get() = listOf("Comet Courier", "Coral Quest", "Echo Shrine", "Lantern Bay", "Tiny Tactics", "Night Bloom").map { "game:" + game(it).key }

    private fun home(theme: String, lang: String = "en", with: (Look) -> Look) {
        go("grid", lang, then = { Store.updateSettings { it.copy(look = with(plain(it.look)).copy(theme = theme, gridAcross = 4, gridRows = 3, gridRoundness = 0.28f)) } }) { }
        rule.runOnUiThread {
            val games = keys
            // One with only a small cover, one with nothing at all.
            Store.update(game("Tiny Tactics").key) { it.copy(hero = null, screenshot = null, titleScreen = null, logo = null) }
            Store.update(game("Night Bloom").key) { it.copy(box = null, hero = null, screenshot = null, titleScreen = null, logo = null) }
            IconGridStore.update { it.copy(folders = listOf(HomeFolder("mine", "Rainy days", games.take(4))), added = games, order = listOf(games[0], games[1], games[4], games[2], games[3], "folder:mine", "s:snes", games[5], "s:gba")) }
        }
        settle(1500)
    }

    /** What the last pictures of the window took is given back now: some 30 MB each. */
    private fun tidy() { System.gc(); System.runFinalization() }

    private fun light(key: String) { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }; settle(1200); tidy() }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun stands() {
        size = Size(832, 468); other = Size(537, 468); swap = true
        memory("start"); open(); listen()
        home("paper") { it }; light(keys[0]); shoot("before, game")
        light("s:snes"); shoot("before, system")
        for (theme in listOf("paper", "pastel-night")) {
            home(theme, with = picture)
            for ((name, key) in listOf("game" to keys[0], "only a cover" to keys[4], "nothing" to keys[5], "system" to "s:snes", "folder" to "folder:mine")) { light(key); shoot("$theme $name"); memory("$theme $name") }
        }
        pressed(KeyEvent.KEYCODE_DPAD_DOWN, 30); pressed(KeyEvent.KEYCODE_DPAD_DOWN, 30); pressed(KeyEvent.KEYCODE_DPAD_DOWN, 30); settle(900); shoot("the dock")
        var clock: String? = null
        rule.runOnUiThread { clock = GridWidgets.add(WidgetKinds.byId("clock")!!, homeShown(), 0) }; settle(1000)
        clock?.let { light(it); shoot("a widget") }
        home("pastel-night", "ar", picture); light(keys[0]); shoot("ar game"); light("s:snes"); shoot("ar system")
        size = Size(832, 468, 1.3f); light(keys[4]); shoot("ar large cover")
        sheetOut("picture-two"); memory("two out")
        look(plain)
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun gridAbove() {
        size = Size(832, 468); other = Size(537, 468)
        memory("start"); open(); listen()
        home("pastel-night", with = picture)
        for ((name, key) in listOf("game" to keys[0], "cover" to keys[4], "system" to "s:snes")) { light(key); shoot("below $name") }
        for ((spot, knob) in listOf("screens" to "Other screen", "screens" to "Top screen")) {
            look { it.copy(wallTop = "weave") }
            rule.runOnUiThread { Studio.show(spot = spot, knob = knob) }; settle(2000)
            rule.runOnUiThread { Studio.tapKnob(knob) }; settle(2000); shoot("choice $knob"); memory("choice $knob")
            rule.runOnUiThread { Studio.close() }; settle(800)
        }
        sheetOut("picture-below")
        look(plain)
        assertEquals("spotlight", Store.settings.look.gridDetails)
    }

    /** Two hundred steps: what is alive at any time is the picture on show and the next one, and no step loads more than its own. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoAtMost() {
        size = Size(832, 468); other = Size(537, 468); swap = true; dot = 1f
        memory("start")
        open(); listen()
        home("paper", with = picture); light(keys[0]); memory("home")
        var most = 0
        for (i in 0 until 200) {
            val key = keys[(i + 1) % 4]
            rule.runOnUiThread { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }
            repeat(5) { settle(200); most = maxOf(most, loads.toList().count { r -> r.get()?.let { !it.isRecycled && it.width > 700 } == true }) }
            if (i % 20 == 19) memory("step ${i + 1}")
        }
        look(plain)
        assertTrue("two hundred steps loaded ${loads.size}", loads.size in 300..430)
        assertTrue("held at once: $most", most in 1..2)
    }

    /** A picture of our own on disk, [paint]ed. */
    private fun made(name: String, w: Int, h: Int, paint: (android.graphics.Canvas) -> Unit): String {
        val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); paint(android.graphics.Canvas(b))
        val f = java.io.File(rule.activity.filesDir, "big-$name.png")
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
        return f.path
    }
    private fun ink(c: Long) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = c.toInt() }

    /**
     * Steps and quick turns back, every single frame: one game's logo is a green bar, the other's a magenta one beside it, so
     * a frame with both says so itself. Each frame's picture is written out and let go before the next.
     */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun turnedRound() {
        size = Size(832, 468); other = Size(537, 468); swap = true; dot = 1f
        memory("start"); open(); listen()
        home("paper", with = picture)
        rule.runOnUiThread {
            val green = made("green", 900, 300) { it.drawRect(0f, 0f, 420f, 300f, ink(0xFF00FF00)) }
            val pink = made("pink", 900, 300) { it.drawRect(480f, 0f, 900f, 300f, ink(0xFFFF00FF)) }
            Store.update(keys[0].removePrefix("game:")) { it.copy(logo = green) }; Store.update(keys[2].removePrefix("game:")) { it.copy(logo = pink) }
        }
        // The one to its right on the grid.
        light(keys[2]); light(keys[0])
        var n = 0
        /** How green, and how magenta, the words' corner is. */
        fun frame(write: Boolean = true): Pair<Float, Float> {
            if (n % 4 == 0) { System.gc(); System.runFinalization() }
            val b = SettingsClarityShot.picture(rule.activity)
            var g = 0; var m = 0
            for (x in 20 until 420 step 4) for (y in 250 until 440 step 4) {
                val p = b.getPixel(x, y); val r = android.graphics.Color.red(p); val gr = android.graphics.Color.green(p); val bl = android.graphics.Color.blue(p)
                g += maxOf(0, gr - maxOf(r, bl)); m += maxOf(0, minOf(r, bl) - gr)
            }
            if (write) java.io.File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen/picture/turn/%03d.jpg".format(n)).apply { parentFile!!.mkdirs() }.outputStream().use { out ->
                val top = android.graphics.Bitmap.createBitmap(b, 0, 0, 1369, 468); top.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out); top.recycle()
            }
            b.recycle(); n++
            return g.toFloat() to m.toFloat()
        }
        val first = frame(false); light(keys[2]); val second = frame(false); light(keys[0])
        assertTrue("the two logos are not seen: $first $second", first.first > second.first * 3 && second.second > first.second * 3)
        val seen = ArrayList<Pair<Float, Float>>(); val at = ArrayList<String>()
        fun look(what: String) { val (g, m) = frame(); seen += (g - second.first) / (first.first - second.first) to (m - first.second) / (second.second - first.second); at += what }
        val r = KeyEvent.KEYCODE_DPAD_RIGHT; val l = KeyEvent.KEYCODE_DPAD_LEFT
        for (k in listOf(9, 12, 15)) { pressed(r, k) { look("$k there") }; pressed(l, 34) { look("$k back") } }
        pressed(r, 34) { look("across") }; pressed(l, 34) { look("home") }
        val both = seen.indices.filter { minOf(seen[it].first, seen[it].second) > 0.12f }
        note("picture-turn", seen.indices.map { "$it ${at[it]}: %.2f %.2f".format(seen[it].first, seen[it].second) }); memory("turned round")
        look(plain)
        assertTrue("never turned halfway", seen.indices.any { at[it].endsWith("back") && seen[it].second > 0.12f })
        assertTrue("both names at once in frames $both", both.isEmpty())
    }

    /** White and yellow pictures, a dark logo, a banner five screens long and a folder's small picture: names stay clear, and nothing is blown up. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun bright() {
        size = Size(832, 468); other = Size(537, 468); swap = true
        memory("start"); open(); listen()
        fun art(name: String, w: Int, h: Int, ground: Long, mark: Long) = made(name, w, h) { c ->
            c.drawColor(ground.toInt()); val p = ink(mark); var x = h * 0.3f; while (x < w) { c.drawCircle(x, h * 0.42f, h * 0.17f, p); c.drawRect(x - h * 0.3f, h * 0.8f, x + h * 0.1f, h * 0.83f, p); x += h * 0.72f }
        }
        for (theme in listOf("paper", "pastel-night")) {
            home(theme, with = picture)
            rule.runOnUiThread {
                val white = art("white", 1920, 1080, 0xFFFFFFFF, 0xFFE4ECF4); val yellow = art("yellow", 1920, 1080, 0xFFFFE21A, 0xFFFFF3A0)
                val long = art("long", 9000, 1000, 0xFFFFFFFF, 0xFFFFD21A); val small = art("small", 460, 215, 0xFFFFFFFF, 0xFF3A7BD5)
                fun letters(name: String, c: Long) = made(name, 900, 300) { it.drawText("SKYLARK", 20f, 220f, ink(c).apply { textSize = 190f; typeface = android.graphics.Typeface.DEFAULT_BOLD }) }
                Store.update(keys[0].removePrefix("game:")) { it.copy(hero = white, screenshot = null, titleScreen = null, logo = letters("light", 0xFFFFFFFF)) }
                Store.update(keys[1].removePrefix("game:")) { it.copy(hero = yellow, screenshot = null, titleScreen = null, logo = null) }
                Store.update(keys[2].removePrefix("game:")) { it.copy(hero = white, screenshot = null, titleScreen = null, logo = letters("dark", 0xFF16161C)) }
                Store.update(keys[3].removePrefix("game:")) { it.copy(hero = long, screenshot = null, titleScreen = null, logo = null) }
                val style = io.github.zahakj.tandem.data.FolderStyle(hero = io.github.zahakj.tandem.data.FolderStyle.HERO_FILE, heroFile = small)
                IconGridStore.update { it.copy(styles = it.styles + ("folder:mine" to style)) }
            }
            settle(600)
            val ground = HashMap<String, Int>(); var middle = 0; var far = 0
            for ((name, key) in listOf("white, white logo" to keys[0], "yellow, a name" to keys[1], "white, dark logo" to keys[2], "long banner" to keys[3], "folder, small art" to "folder:mine")) {
                light(key)
                // Beside the top of the words, and the middle of the picture, which stays as light as it is.
                shoot("$theme $name") { b -> ground[name] = android.graphics.Color.green(b.getPixel(24, 2 * 300)); if (name.startsWith("folder")) far = android.graphics.Color.green(b.getPixel(24, 60)); if (name.startsWith("white, w")) middle = android.graphics.Color.green(b.getPixel(2 * 470, 2 * 120)) }
            }
            note("picture-bright-$theme", listOf("$ground, middle $middle, far $far")); memory("$theme bright")
            if (theme == "pastel-night") { sheetOut("picture-bright"); rule.runOnUiThread { IconGridStore.update { it.copy(styles = it.styles - "folder:mine") } } }
            for (name in listOf("white, white logo", "yellow, a name", "white, dark logo", "long banner")) assertTrue("$theme $name: a shade under dark words, ${ground[name]}", ground[name]!! > 215)
            assertTrue("a folder's small picture over the whole screen: $far", far < 235)
            assertTrue("the picture itself is dimmed: $middle", middle > 215)
        }
        assertTrue("$widest px wide was read for a screen of 1664", widest <= 2400)
        // With one row of icons, what the picture takes the place of is not offered.
        look { it.copy(gridRows = 1, gridScroll = "horizontal", oneRow = io.github.zahakj.tandem.data.OneRow()) }; settle(600)
        for (row in listOf("Beside one row", "Color on the other screen")) assertEquals(row, StudioPlan.Place.Nowhere, StudioPlan.place(row, Studio.state()))
        look { plain(it).copy(oneRow = null, gridRows = 3) }
    }

    private fun letters(name: String, c: Long) = made(name, 900, 300) { it.drawText("SKYLARK", 20f, 220f, ink(c).apply { textSize = 190f; typeface = android.graphics.Typeface.DEFAULT_BOLD }) }

    /** The pictures a shade shows on, each whole and large: nobody may see it as a thing of its own. */
    private fun calm(name: String) {
        memory("start"); open(); listen()
        for (theme in listOf("paper", "pastel-night")) {
            home(theme, with = picture)
            rule.runOnUiThread {
                fun sky(c: android.graphics.Canvas, top: Long, low: Long) { c.drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 700f, top.toInt(), low.toInt(), android.graphics.Shader.TileMode.CLAMP) }) }
                val white = made("pure", 1920, 1080) { it.drawColor(-1) }; val yellow = made("sun", 1920, 1080) { it.drawColor(0xFFFFE21A.toInt()) }
                val hills = made("sky", 1920, 1080) { c -> sky(c, 0xFFCFE8FA, 0xFFFDF3DC); c.drawPath(android.graphics.Path().apply { moveTo(0f, 640f); cubicTo(500f, 480f, 900f, 760f, 1300f, 600f); cubicTo(1600f, 500f, 1800f, 620f, 1920f, 580f); lineTo(1920f, 1080f); lineTo(0f, 1080f); close() }, ink(0xFF22382E)) }
                fun night(n: String, spot: Boolean) = made(n, 1920, 1080) { c -> sky(c, 0xFF10142A, 0xFF1D2340); if (spot) c.drawCircle(560f, 800f, 70f, ink(0xFFFFF6D8)) }
                fun put(i: Int, hero: String, logo: String?) = Store.update(keys[i].removePrefix("game:")) { it.copy(hero = hero, screenshot = null, titleScreen = null, logo = logo) }
                put(0, white, letters("light", 0xFFFFFFFF)); put(1, yellow, null); put(2, hills, null); put(3, night("spot", true), null)
                put(4, night("night", false), letters("dark", 0xFF16161C)); put(5, white, null)
            }
            settle(600)
            for ((what, i) in listOf("white with white logo" to 0, "white" to 5, "yellow" to 1, "light sky" to 2, "one bright spot" to 3, "dark logo on dark" to 4)) {
                light(keys[i])
                shoot("$theme $what") { b ->
                    if (!swap && other == null) return@shoot
                    val at = if (swap) 0 else size.w * 2; val w = (if (swap) size.w else other!!.w) * 2
                    fun g(x: Float, y: Float) = android.graphics.Color.green(b.getPixel(at + (x * w).toInt(), (y * size.h * 2).toInt()))
                    // Of one color all over: the same from side to side, at every height; and no shade in the clock's corner.
                    if (i == 0 || i == 1 || i == 5) for (y in listOf(0.02f, 0.2f, 0.35f, 0.5f, 0.99f)) { val row = listOf(0.01f, 0.3f, 0.6f, 0.99f).map { g(it, y) }; assertTrue("$theme $what at $y: $row", row.max() - row.min() <= 3) }
                    if (i != 3 && i != 4) assertTrue("$theme $what: the clock's corner is ${g(0.99f, 0.02f)}", g(0.99f, 0.02f) > 215)
                }
            }
            // White letters over a light picture with much in it.
            rule.runOnUiThread {
                val town = made("town", 1920, 1080) { c ->
                    c.drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 800f, 0xFFA9DBF5.toInt(), 0xFFFFF1D6.toInt(), android.graphics.Shader.TileMode.CLAMP) })
                    for ((x, y) in listOf(300f to 220f, 980f to 150f, 1500f to 300f)) for (k in -2..2) c.drawCircle(x + k * 70f, y, 80f - kotlin.math.abs(k) * 18f, ink(0xFFFFFFFF))
                    val walls = listOf(0xFFF6C9A8, 0xFFFBE3B5, 0xFFD8E8C4, 0xFFF3B7B0, 0xFFC7DDEB)
                    for (k in 0 until 12) { val top = 480f + k * 137 % 210; c.drawRect(k * 160f, top, k * 160f + 150f, 1080f, ink(walls[k % 5])); for (r in 0 until 5) for (q in 0 until 2) c.drawRect(k * 160f + 25 + q * 60, top + 40 + r * 110, k * 160f + 60 + q * 60, top + 90 + r * 110, ink(0xFF8FA3B5)) }
                }
                Store.update(keys[0].removePrefix("game:")) { it.copy(hero = town, logo = letters("light", 0xFFFFFFFF)) }
            }
            light(keys[0]); shoot("$theme light town")
        }
        sheetOut(name); look(plain)
    }
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun calmTwo() { size = Size(832, 468); other = Size(537, 468); swap = true; calm("picture-calm") }
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun calmBelow() { size = Size(832, 468); other = Size(537, 468); calm("picture-calm-below") }
    /** With one screen the grid has it, whatever was chosen for the other. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun calmOne() { size = Size(832, 468); calm("picture-calm-one") }

    /** Back from a game: the same picture, logo, words and highlight stand there in the first frame, and nothing moves after. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun backFromAGame() {
        size = Size(832, 468); other = Size(537, 468); swap = true; dot = 1f
        memory("start"); open(); listen()
        home("paper", with = picture); light(keys[2]); light(keys[0])
        fun small(): IntArray { val b = SettingsClarityShot.picture(rule.activity); val s = android.graphics.Bitmap.createBitmap(b, 0, 0, 1369, 468); b.recycle(); val px = IntArray(1369 * 468); s.getPixels(px, 0, 1369, 0, 0, 1369, 468); s.recycle(); return px }
        /** How far two pictures are apart on the top screen and on the lower one, 0 to 255, a block of 9 x 9 at a time: the worst. */
        fun apart(a: IntArray, b: IntArray, from: Int, to: Int): Int {
            var most = 0
            for (y in 40 until 468 - 9 step 9) for (x in from until to - 9 step 9) for (shift in listOf(16, 8, 0)) {
                // Pip breathes, and the last game's own card drifts.
                if (from >= 832 && (y < 90 && x < 900 || y in 90..400 && x < 1108)) continue
                var d = 0; for (j in 0 until 9) for (i in 0 until 9) { val k = (y + j) * 1369 + x + i; d += (a[k] shr shift and 255) - (b[k] shr shift and 255) }
                most = maxOf(most, kotlin.math.abs(d) / 81)
            }
            return most
        }
        val before = small(); keep("picture-back-0-before")
        val on = Selection.current; val loaded = loads.size
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); settle(600); tidy()
        val held = loads.toList().count { r -> r.get()?.let { !it.isRecycled && it.width > 700 } == true }
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        val far = ArrayList<String>(); var worst = 0
        for (f in 0 until 40) {
            if (f > 0) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
            if (f == 0) keep("picture-back-1-first")
            val now = small(); val top = apart(before, now, 0, 832); val low = apart(before, now, 832, 1369); worst = maxOf(worst, top, low); far += "$f: top $top, low $low"
            if (f % 4 == 0) tidy()
        }
        settle(600); keep("picture-back-2-after"); note("picture-back", far + "held $held, loaded ${loads.size - loaded} again"); memory("back")
        look(plain)
        assertEquals(on, Selection.current)
        assertEquals("a large picture was held behind the game", 0, held)
        assertTrue("its picture came back sharp", loads.size > loaded)
        assertTrue("something moved on the way back: $far", worst <= 24)
    }

    /** Frame by frame at 60 a second: three steps, one down, a held run, and turned round halfway. Never a frame without a picture. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun film() {
        size = Size(832, 468); other = Size(537, 468); swap = true; dot = 1f
        memory("start"); open(); listen()
        home("paper", with = picture); light(keys[0])
        var n = 0
        val dark = ArrayList<Int>()
        var f = 0
        fun frame() {
            // Every other frame. Each picture of the window leaves some 30 MB behind until the next collection.
            if (f++ % 2 == 1) return
            if (n % 8 == 0) { System.gc(); System.runFinalization() }
            // The sky of every made-up picture is lit: a screen gone dark shows at once.
            val b = SettingsClarityShot.picture(rule.activity)
            var sum = 0L; var c = 0
            for (x in 40 until 800 step 40) for (y in 60 until 200 step 20) { val p = b.getPixel(x, y); sum += android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p); c++ }
            dark += (sum / c / 3).toInt()
            val top = android.graphics.Bitmap.createBitmap(b, 0, 0, 1369, 468)
            java.io.File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen/picture/film/%03d.jpg".format(n++)).apply { parentFile!!.mkdirs() }.outputStream().use { top.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            top.recycle(); b.recycle(); if (n % 40 == 0) memory("frame $n")
        }
        val r = KeyEvent.KEYCODE_DPAD_RIGHT; val l = KeyEvent.KEYCODE_DPAD_LEFT
        for (k in listOf(r, r, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, l)) pressed(k, 32) { frame() }
        val before = Selection.current
        for (i in 0 until 6) pressed(if (i < 3) r else l, 6) { frame() }
        pressed(r, 45) { frame() }
        pressed(l, 12) { frame() }; pressed(r, 45) { frame() }
        note("picture-light", listOf("$dark", "from $before"))
        assertTrue("a frame without a picture: ${dark.min()} of ${dark.max()}", dark.min() > 12)
        look(plain)
    }
}
