package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInRoot
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WidgetStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The setup "Pocket" put on with one press and taken off again. Only with `-Ptandem.shots`. */
class PocketShot : OneScreenPages() {
    private val PocketTilesAtLeast = 5
    private val pocket get() = Presets.byId(Pocket.ID)!!

    private fun home(theme: String, lang: String = "en", layout: String = "grid") = go(layout, lang, then = {
        // Nothing of a grid that was there before: a start on another layout never showed one.
        if (layout != "grid") { IconGrid.home = null; IconGrid.menuData = null }
        Presets.forgetUndo()
        Store.updateSettings { it.copy(look = Look(theme = theme, homeLayout = layout)) }
        IconGridStore.update { IconGridConfig(version = it.version) }
        // The lower screen is there, as on a handheld with two: the home says its zoom itself then.
        ScreenRoles.bottomShowing = other != null
        cutOut(); lastPlayed()
    }) { }

    /** One game's box is a cut-out: a kite on nothing. */
    private fun cutOut() {
        val g = game("Star Kite Racing")
        val file = File(rule.activity.filesDir, "pictures/kite.png")
        if (!file.exists()) {
            file.parentFile!!.mkdirs()
            val b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            fun shape(color: Long, vararg at: Float) = c.drawPath(android.graphics.Path().apply { moveTo(at[0], at[1]); for (i in 2 until at.size step 2) lineTo(at[i], at[i + 1]); close() }, android.graphics.Paint(1).apply { this.color = color.toInt() })
            shape(0xFFFFFFFF, 290f, 14f, 490f, 214f, 300f, 500f, 92f, 236f)
            shape(0xFF8E6BE8, 290f, 40f, 300f, 214f, 118f, 238f); shape(0xFFB49BF2, 290f, 40f, 466f, 216f, 300f, 214f)
            shape(0xFF5B3FB0, 118f, 238f, 300f, 214f, 300f, 470f); shape(0xFF7350CF, 466f, 216f, 300f, 214f, 300f, 470f)
            for ((x, y) in listOf(286f to 520f, 318f to 552f)) c.drawCircle(x, y, 13f, android.graphics.Paint(1).apply { color = 0xFF8E6BE8.toInt() })
            file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
        }
        Store.update(g.key) { it.copy(box = file.path) }
    }

    /** The game played last was played two hours ago. */
    private fun lastPlayed() { io.github.zahakj.tandem.Collections.byLastPlayed().first().let { g -> Store.update(g.key) { it.copy(lastPlayed = System.currentTimeMillis() - 2 * 3_600_000L - 60_000) } } }

    /** Games on the home, so that one can be tall and one cut out. */
    private fun games() {
        rule.runOnUiThread {
            val g = sys("snes").games.take(5).map { "game:" + it.key }
            IconGridStore.update { it.copy(added = g) }
        }
        settle(1500)
    }

    /** Sets [swap] as the setup left the screens. */
    private fun put(on: () -> Unit) { rule.runOnUiThread { on(); swap = other != null && Store.settings.look.swapScreens }; settle(2500) }

    /** As the Studio does: its covers looked at first. */
    private fun wear() = put { Pocket.whenReady(rule.activity) { Presets.press(rule.activity, pocket); swap = other != null && Store.settings.look.swapScreens } }

    private fun box(tag: String, at: Int = 0) = rule.onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()[at].boundsInRoot

    /** From every other home, where no grid was ever on the screen: the games, the folder and the cut-out are there all the same. */
    @Test(timeout = 900_000) fun fromEveryHome() {
        size = Size(854, 480); open()
        for (layout in HomeLayouts.map { it.first }.filter { it != "grid" }) {
            home("paper", layout = layout)
            wear()
            val c = IconGridStore.config
            assertTrue("$layout: games", c.order.count { it.startsWith("game:") } >= PocketTilesAtLeast)
            assertTrue("$layout: a folder", c.order.any { it.startsWith("folder:") || it.startsWith("col:") })
            assertTrue("$layout: one cut out", c.styles.values.any { it.shape == FolderStyle.SHAPE_FREE })
            assertEquals("$layout: the last played", c.dressed?.lead, c.order.first())
            shoot("from $layout")
        }
        sheetOut("pocket-from")
    }

    /** A home arranged by hand keeps its rows, and with them every place; the card says so where it can't. */
    @Test(timeout = 600_000) fun aHandMadeOrder() {
        size = Size(854, 480); open(); home("paper")
        val hand = listOf("s:snes", "col:fav", "", "s:gba", "s:switch", "s:ps2")
        fun arrange(way: String) { rule.runOnUiThread { Presets.forgetUndo(); Store.updateSettings { it.copy(look = Look(theme = "paper", homeLayout = "grid", gridRows = 2, gridScroll = way)) }; IconGridStore.update { IconGridConfig(version = it.version, order = hand, lanes = 2) } }; settle(2000) }
        arrange("horizontal")
        assertEquals("nothing moves, nothing is said", null, Pocket.moves())
        val stood = homeShown().slots
        wear()
        assertEquals(2, Store.allSettings.look.gridRows)
        assertEquals("behind the games it is as it was", stood, IconGridStore.config.order.takeLast(stood.size)); assertEquals(0, (IconGridStore.config.order.size - stood.size) % 2)
        keep("hand made, two rows")
        arrange("vertical")
        assertTrue("its card says it", pocket.changes.contains(Pocket.moves()!!))
    }

    /** By the Studio, as a player does it: the message, Y, the question on leaving, and the way back after saving. */
    @Test(timeout = 900_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun studioTwo() {
        for ((lang, scale) in listOf("en" to 1f, "ar" to 1f, "fr" to 1.5f)) studio("two $lang $scale", Size(832, 468, scale), Size(537, 468, scale), lang)
        sheetOut("pocket-studio-two")
    }

    @Test(timeout = 900_000) fun studioOne() {
        for ((lang, s) in listOf("en" to Size(854, 480), "ar" to Size(640, 480), "fr" to Size(569, 427, 1.3f))) studio("one $lang", s, null, lang)
        sheetOut("pocket-studio-one")
    }

    private fun said(title: String) = rule.onAllNodes((androidx.compose.ui.test.hasText(title) or androidx.compose.ui.test.hasContentDescription(title)) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("big-picture")), useUnmergedTree = true).fetchSemanticsNodes().size

    /** What stood above before never shows in between: not as the setup goes on, not as a present opens. And another game played has the wide tile. */
    @Test(timeout = 900_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun nothingOld() {
        size = Size(832, 468); other = Size(537, 468); open(); home("pastel-night"); games()
        val old = sys("switch").platform.name
        // It was on before, and taken off with a system on the picture: that is not what it comes back with.
        val before = IconGridStore.config; val look = Store.allSettings.look
        wear(); rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:switch"); Nav.focusTick++ }; settle(2500)
        assertEquals(1, said(old))
        rule.runOnUiThread { Presets.forgetUndo(); IconGridStore.update { before }; Store.updateSettings { it.copy(look = look) }; swap = false }; settle(2000)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:switch"); Nav.focusTick++ }; settle(1200)
        rule.runOnUiThread { Pocket.whenReady(rule.activity) { Presets.press(rule.activity, pocket); swap = true } }
        frames(150) { f -> assertEquals("frame $f", 0, said(old)) }
        // The picture is read on a thread of its own, which the frames do not wait for.
        settle(2500); keep("put on again"); assertTrue("it is on", pocket.matches(Store.allSettings.look, Store.allSettings)); assertEquals(0, said(old))
        assertEquals(1, said(last().title))
        val g = game("Coral Quest"); val k = "game:" + g.key
        val all = io.github.zahakj.tandem.Libraries.all!!
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "game:" + game("Meadow Makers").key); Nav.focusTick++ }; settle(1500)
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(wrapNew = true)) }; Store.update(g.key) { it.copy(playCount = 0, lastPlayed = 0, playSeconds = 0) }; NewWrap.arrived(rule.activity, all, all.flatMap { it.games }.map { it.key }.toSet() - g.key + "there", emptySet()) }; settle(800)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, k); Nav.focusTick++ }; settle(2500)
        assertTrue(NewWrap.hides(g)); keep("present")
        rule.runOnUiThread { NewWrap.arrived(rule.activity, emptyList(), emptySet(), emptySet()); Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) } }
        frames(90) { f -> assertEquals("opening, frame $f", 0, said("Meadow Makers")); if (f == 12 || f == 24) keep("present opening $f") }
        keep("present open"); assertEquals(1, said(g.title))
        val was = IconGridStore.config.order
        rule.runOnUiThread { Store.update(g.key) { it.copy(lastPlayed = System.currentTimeMillis()) } }; settle(2500)
        val order = IconGridStore.config.order
        assertEquals(k, order.first()); assertEquals("they change places", was.first(), order[was.indexOf(k)]); assertEquals(1, order.count { it == k })
        assertEquals("the player's own order is as it was", was, io.github.zahakj.tandem.data.PocketTiles.rest(IconGridStore.config).order)
        keep("another played")
    }
    private fun last() = io.github.zahakj.tandem.Collections.byLastPlayed().first()

    private var opened = false
    private fun studio(name: String, top: Size, low: Size?, lang: String) {
        size = top; other = low; swap = false; toasts = true
        if (!opened) { open(); opened = true }
        home("pastel-night", lang); games()
        io.github.zahakj.tandem.data.SetupStore.update { emptyList() }
        val before = IconGridStore.config
        val look = Store.allSettings.look
        rule.runOnUiThread { Studio.show(tab = Studio.Tab.Setups, card = Setups.presetKey(pocket)) }; settle(2000)
        put { Studio.tapSetup(StudioLooks.setups().indexOfFirst { it.key == Setups.presetKey(pocket) }) }
        keep("$name asks")
        fun shot(at: Int, s: Size) = Studio.Shot(Bitmap.createBitmap(SettingsClarityShot.picture(rule.activity), Math.round(at * dot), 0, Math.round(s.w * dot), Math.round(s.h * dot)).asImageBitmap(), true)
        put { Confirm.request!!.action.also { Confirm.close() }() }
        rule.runOnUiThread { swap = other != null && Store.settings.look.swapScreens }; settle(600)
        assertTrue("$name: on", pocket.matches(Store.allSettings.look, Store.allSettings))
        rule.runOnUiThread { Toasts.show(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.look_setup_on, pocket.title)) }; settle(700); keep("$name message")
        rule.runOnUiThread { Toasts.message = null }; settle(600)
        val was = shot(0, top); val now = shot(if (low != null) top.w else 0, low ?: top)
        put { Studio.undoLast() }
        assertEquals("$name: Y takes it off", before, IconGridStore.config); assertEquals(look, Store.allSettings.look)
        put { Studio.undoLast() }
        rule.runOnUiThread { Studio.close() }; settle(2500)
        assertTrue(Studio.leaving)
        // The one of the wide upper screen, the other of the lower one, which is nearly as high as it is wide.
        rule.runOnUiThread { Studio.beforeShot = was; Studio.afterShot = now; Studio.shotTried = true }; settle(900)
        keep("$name leaving")
        val answers = List(3) { box("leave-answer", it) }
        val pictures = box("leave-pictures")
        val edge = size.h * dot
        for (a in answers) { assertTrue("$name: an answer is whole: $a", a.bottom <= edge && a.height > 30 * dot); assertTrue("$name: the pictures end over it: $pictures $a", pictures.bottom <= a.top) }
        put { Studio.leaveWith(0) }
        val kept = io.github.zahakj.tandem.data.SetupStore.setups.single()
        assertEquals("what was there is a setup of its own", look.homeLayout to look.theme, kept.look.homeLayout to kept.look.theme)
        put { Setups.press(rule.activity, kept) }
        assertEquals("$name: and the way back", before.order to before.spans, IconGridStore.config.order to IconGridStore.config.spans)
        assertEquals(look.swapScreens, Store.allSettings.look.swapScreens)
        keep("$name back")
    }

    private fun light(key: String) { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }; settle(2000) }

    /** Put on by the Studio while another tile was lit: it starts on the game played last, the row at its beginning. Taken off, the tile of before has the highlight again. */
    private fun starts(name: String, from: Float) {
        for (was in listOf("s:switch", "game:" + sys("snes").games.take(5).last { it.key != last().key }.key)) for (kept in listOf(true, false)) {
            home("pastel-night"); games(); io.github.zahakj.tandem.data.SetupStore.update { emptyList() }
            rule.runOnUiThread { swap = false }; settle(600)
            light(was); assertEquals(was, FocusMemory.holder(Route.Home.key))
            rule.runOnUiThread { Studio.show(tab = Studio.Tab.Setups, card = Setups.presetKey(pocket)) }; settle(2000)
            put { Studio.tapSetup(StudioLooks.setups().indexOfFirst { it.key == Setups.presetKey(pocket) }) }
            put { Confirm.request!!.action.also { Confirm.close() }() }
            put { Studio.close() }
            put { Studio.leaveWith(if (kept) 0 else 1) }
            rule.runOnUiThread { Toasts.message = null }; settle(600)
            if (!kept) { assertEquals("$name: not kept, $was is lit again", was, FocusMemory.holder(Route.Home.key)); continue }
            val lead = "game:" + last().key
            keep("$name starts, was ${was.substringBefore(':')}")
            assertEquals("$name: $was was lit", lead, FocusMemory.holder(Route.Home.key))
            val at = SwapFx.tiles[lead]!!
            val seen = at.boundsInRoot()
            assertTrue("$name: it is whole: $seen of ${at.size}", seen.left >= from * dot && kotlin.math.abs(seen.width - at.size.width) < 2f)
            val before = SwapFx.tiles.filter { it.key != lead && it.value.isAttached }.mapValues { it.value.boundsInRoot() }.filter { it.value.width > 0f && it.value.left >= from * dot && it.value.left < seen.left - 2f }
            assertTrue("$name: nothing stands before it: $before", before.isEmpty())
        }
    }

    @Test(timeout = 900_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun startsTwo() { size = Size(832, 468); other = Size(537, 468); open(); starts("two", 832f) }
    @Test(timeout = 900_000) fun startsOne() { size = Size(854, 480); open(); starts("one", 854 * 0.44f) }

    /** In the bar A opens: the foot says so as soon as the highlight is there, and Play again back on a game. */
    private fun foot(name: String) {
        home("paper"); games(); wear(); rule.runOnUiThread { Toasts.message = null }; settle(600)
        fun says(id: Int) = rule.onAllNodes(androidx.compose.ui.test.hasText(io.github.zahakj.tandem.Tx.s(id)) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("edge-foot")), useUnmergedTree = true).fetchSemanticsNodes().size.coerceAtMost(1)
        val play = io.github.zahakj.tandem.R.string.home_spot_hint_play; val open = io.github.zahakj.tandem.R.string.home_spot_hint_open
        assertEquals("$name: on a game", 1 to 0, says(play) to says(open))
        var since = 0
        for (i in 0 until 4) if (!TopBarFocus.held) pressed(KeyEvent.KEYCODE_DPAD_UP, 12) { if (TopBarFocus.held && ++since > 1) assertEquals("$name: frame $since in the bar", 0 to 1, says(play) to says(open)) }
        assertTrue("$name: in the bar", TopBarFocus.held && since > 1)
        repeat(2) { pressed(KeyEvent.KEYCODE_DPAD_RIGHT, 8) { assertEquals("$name: along the bar", 0 to 1, says(play) to says(open)) } }
        settle(600); keep("$name foot in the bar")
        pressed(KeyEvent.KEYCODE_DPAD_DOWN, 8); settle(600)
        assertEquals("$name: on a game again", 1 to 0, says(play) to says(open))
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun footTwo() { size = Size(832, 468); other = Size(537, 468); open(); foot("two") }
    @Test(timeout = 600_000) fun footOne() { size = Size(854, 480); open(); foot("one") }

    /** One screen, something without a picture lit: its color ends as softly as a picture does, and its name is in the app's own letters. */
    @Test(timeout = 900_000) fun softEdgeOne() {
        size = Size(854, 480); open()
        for ((theme, lang) in listOf("paper" to "en", "pastel-night" to "en", "pastel-night" to "ar")) {
            home(theme, lang); games(); wear(); rule.runOnUiThread { Toasts.message = null }
            val lit = listOf(homeShown().slots.first { it.startsWith("col:") }, "s:snes")
            // The first without any picture: on its plain color.
            rule.runOnUiThread { IconGridStore.update { it.copy(styles = it.styles + (lit[0] to FolderStyle(hero = FolderStyle.HERO_SWEEP))) } }; settle(600)
            for (key in lit) {
                light(key); assertEquals(key == lit[0], heroFor(IconGrid.spot!!) == null); assertEquals(key, FocusMemory.holder(Route.Home.key))
                val title = IconGrid.spot!!.title
                val out = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
                rule.onAllNodes(androidx.compose.ui.test.hasText(title), useUnmergedTree = true).fetchSemanticsNodes().forEach { n -> val a = androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult; if (a in n.config) rule.runOnUiThread { n.config[a].action?.invoke(out) } }
                val name = out.filter { it.layoutInput.style.fontSize.value == 28f }
                if (key.startsWith("col:")) assertTrue("$title is named", name.isNotEmpty())
                for (n in name) { assertEquals(Nunito, n.layoutInput.style.fontFamily); assertEquals(androidx.compose.ui.text.font.FontWeight.Black, n.layoutInput.style.fontWeight) }
                val rtl = lang == "ar"
                val w = size.w * dot; val end = w * 0.44f * 1.12f
                val edge = Math.round(if (rtl) w - end else end)
                val tiles = SwapFx.tiles.values.filter { it.isAttached }.map { it.boundsInRoot() }.filter { it.width > 0f && it.left < edge + 24 && it.right > edge - 24 }
                val free = (Math.round(60 * dot)..Math.round((size.h - 40) * dot)).filter { y -> tiles.none { y > it.top - 16 && y < it.bottom + 16 } }
                keep("one lit ${key.substringBefore(':')} $theme $lang") { all ->
                    fun sum(x: Int, y: Int) = all.getPixel(x, y).let { c -> android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) }
                    val step = free.map { y -> ((-6..-2).sumOf { sum(edge + it, y) } - (2..6).sumOf { sum(edge + it, y) }) / 15f }
                    println("soft edge $theme $lang $key: ${free.size} rows, ${step.average()}")
                    assertTrue("there is room to see it: ${free.size}", free.size > 10)
                    assertTrue("$theme $lang $key ends in an edge of ${step.average()}", kotlin.math.abs(step.average()) < 3.5)
                }
            }
        }
    }

    /** What covers there are is asked on the main thread alone: their list is that thread's. */
    @Test(timeout = 600_000) fun coversAskedOnTheirThread() {
        size = Size(854, 480); open(); home("paper", layout = "carousel")
        val asked = java.util.Collections.synchronizedList(ArrayList<Boolean>())
        CoverArts.asked = { if (Throwable().stackTrace.any { it.className.startsWith("io.github.zahakj.tandem.ui.Pocket") && "Shot" !in it.className }) asked += android.os.Looper.myLooper() == android.os.Looper.getMainLooper() }
        try { wear() } finally { CoverArts.asked = null }
        assertTrue("it asked", asked.isNotEmpty()); assertTrue("off the main thread: $asked", asked.all { it })
        assertTrue("and one is cut out", IconGridStore.config.styles.values.any { it.shape == FolderStyle.SHAPE_FREE })
    }

    /** A game without a logo, played last, has its name on the wide tile; a hidden one never comes there. */
    @Test(timeout = 900_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun namedWithoutLogo() {
        size = Size(832, 468); other = Size(537, 468); open()
        for ((theme, lang) in listOf("paper" to "en", "pastel-night" to "ar")) {
            home(theme, lang); games(); wear()
            val g = game("Coral Quest"); val k = "game:" + g.key
            fun named() = rule.onAllNodes(androidx.compose.ui.test.hasText(g.title) and !androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("big-picture")), useUnmergedTree = true).fetchSemanticsNodes()
            rule.runOnUiThread { Toasts.message = null; Store.update(g.key) { it.copy(logo = null, lastPlayed = System.currentTimeMillis() - 3_600_000L) } }; settle(3000)
            assertEquals(k, IconGridStore.config.order.first())
            keep("no logo $theme $lang")
            assertEquals("its name is on it", 1, named().size)
            val first = IconGridStore.config
            val secret = game("Meadow Makers")
            rule.runOnUiThread { Store.update(secret.key) { it.copy(hidden = true, lastPlayed = System.currentTimeMillis()) }; Store.updateSettings { it.copy(showHidden = true) } }; settle(2500)
            assertEquals("a hidden game stays out of it, even while those show", first.order.first(), IconGridStore.config.order.first())
            rule.runOnUiThread { Store.update(secret.key) { it.copy(hidden = false, lastPlayed = 1) }; Store.updateSettings { it.copy(showHidden = false) } }; settle(600)
        }
    }

    /** Pocket, another setup, Pocket again, each saved: the first home is still there, as it was. */
    @Test(timeout = 900_000) fun theFirstHomeIsNeverLost() {
        size = Size(854, 480); open(); home("pastel-night"); games()
        io.github.zahakj.tandem.data.SetupStore.update { emptyList() }
        val own = Store.allSettings.look
        fun save(p: LookPreset) {
            rule.runOnUiThread { Studio.show(tab = Studio.Tab.Setups, card = Setups.presetKey(p)) }; settle(2000)
            put { Studio.tapSetup(StudioLooks.setups().indexOfFirst { it.key == Setups.presetKey(p) }) }
            put { Confirm.request!!.action.also { Confirm.close() }() }
            put { Studio.save() }
            put { Studio.close() }
            assertTrue("${p.id} is saved", !Studio.leaving && p.matches(Store.allSettings.look, Store.allSettings))
        }
        fun kept() = io.github.zahakj.tandem.data.SetupStore.setups
        save(pocket); val first = kept().single()
        assertEquals(own.theme to own.homeLayout, first.look.theme to first.look.homeLayout)
        save(Presets.byId("minimal")!!); save(pocket)
        assertEquals("the first is as it was", first, kept().first())
        assertEquals(listOf("Before Pocket", "Before Pocket 2"), kept().map { it.name })
        save(Presets.byId("minimal")!!); save(pocket)
        assertEquals("the same home is not kept twice", 2, kept().size)
        put { Setups.press(rule.activity, first) }
        assertEquals(own.theme to own.homeLayout, Store.allSettings.look.theme to Store.allSettings.look.homeLayout)
        assertEquals(null, IconGridStore.config.dressed)
    }

    /** In a folder the words of the picture above stand over its buttons. A present opens without what was there before it. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun folderWords() {
        size = Size(832, 468); other = Size(537, 468); open()
        for (lang in listOf("en", "ar")) {
            home("paper", lang); wear(); rule.runOnUiThread { Toasts.message = null }
            val id = IconGridStore.config.folders.last().id
            rule.runOnUiThread { IconGrid.openFolder = id }; settle(2500)
            keep("folder words $lang")
            assertTrue("the words end over the buttons: ${box("big-words")} ${box("big-hints")}", box("big-words").bottom <= box("big-hints").top + 16 * dot)
            rule.runOnUiThread { IconGrid.openFolder = null }; settle(900)
        }
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        for (theme in listOf("paper", "pastel-night")) {
            home(theme); if (theme != "paper") games(); shoot("$theme before")
            val before = listOf(Store.allSettings, HomeStore.settings, IconGridStore.config, WidgetStore.config, io.github.zahakj.tandem.data.ExtrasStore.settings)
            wear()
            assertTrue(pocket.matches(Store.allSettings.look, Store.allSettings))
            shoot("$theme pocket")
            pressed(KeyEvent.KEYCODE_DPAD_RIGHT, 4); settle(900); shoot("$theme stepped")
            repeat(4) { pressed(KeyEvent.KEYCODE_DPAD_UP, 4); settle(400) }; shoot("$theme bar"); repeat(2) { pressed(KeyEvent.KEYCODE_DPAD_RIGHT, 4); settle(400) }; shoot("$theme tools")
            rule.onNode(androidx.compose.ui.test.hasTestTag("edge:edge:apps"), useUnmergedTree = true).fetchSemanticsNode().let { n -> assertTrue("the highlight is on all apps", n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Focused) { false }) }
            assertEquals("the picture is of all apps, with their icon", IconGrid.menuData!!.first.item("allapps")!!.selected, io.github.zahakj.tandem.Selection.current)
            pressed(KeyEvent.KEYCODE_DPAD_DOWN, 1); settle(700)
            folder("$theme")
            val on = IconGridStore.config
            rule.runOnUiThread { Presets.forgetUndo() }; wear()
            assertEquals("pressed again it dresses nothing twice", on, IconGridStore.config)
            put { Presets.byId("minimal")!!.let { Presets.press(rule.activity, it) } }
            assertEquals("nothing of it stays under another", before[2], IconGridStore.config)
            assertTrue("nor do the screens", !Store.settings.look.swapScreens)
            put { Presets.undo(rule.activity); Presets.forgetUndo(); Store.updateSettings { before[0] as io.github.zahakj.tandem.data.Settings }; HomeStore.updateSettings { before[1] as io.github.zahakj.tandem.data.HomeSettings }; IconGridStore.update { before[2] as IconGridConfig }; WidgetStore.update { before[3] as io.github.zahakj.tandem.data.WidgetConfig }; io.github.zahakj.tandem.data.ExtrasStore.update { before[4] as io.github.zahakj.tandem.data.ExtrasSettings } }
            assertEquals("everything is back", before, listOf(Store.allSettings, HomeStore.settings, IconGridStore.config, WidgetStore.config, io.github.zahakj.tandem.data.ExtrasStore.settings))
            shoot("$theme back")
        }
        sheetOut("pocket-two")
    }

    /** The favorites' folder opened from its tile, and closed. */
    private fun folder(name: String) {
        val id = IconGridStore.config.folders.last().id
        rule.runOnUiThread { Toasts.message = null; FocusMemory.remember(Route.Home.key, "folder:$id"); Nav.focusTick++ }; settle(900)
        shoot("$name on the folder")
        pressed(KeyEvent.KEYCODE_DPAD_CENTER, 4); settle(1500)
        assertEquals(id, IconGrid.openFolder); shoot("$name folder")
        rule.runOnUiThread { IconGrid.openFolder = null }; settle(1500); shoot("$name folder closed")
    }

    /** One of a plain box cover set free, and every picture of the options by themselves. */
    @Test(timeout = 600_000) fun freeAndChoices() {
        size = Size(854, 480)
        open()
        for (frame in listOf("thick", "none")) {
            home("paper"); games()
            wear()
            rule.runOnUiThread {
                Store.updateSettings { it.copy(look = it.look.copy(tileFrame = frame)) }
                val k = "game:" + game("Coral Quest").key
                IconGridStore.update { it.copy(styles = it.styles + (k to FolderStyle(shape = FolderStyle.SHAPE_FREE))) }
            }
            settle(2000); shoot("plain cover free, frame $frame")
        }
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(tileFrame = "thick")) } }
        for ((spot, knob) in listOf("dock" to "Dock on top", "wallpaper" to "Top screen", "tiles" to "Icon frame")) {
            rule.runOnUiThread { Studio.show(spot = spot, knob = knob) }; settle(2500); shoot("choice $knob")
            if (knob == "Top screen") { rule.runOnUiThread { Studio.tapKnob(knob) }; settle(2500); shoot("choice dots"); rule.runOnUiThread { ChoicePicker.close() }; settle(500) }
            rule.runOnUiThread { Studio.close() }; settle(800)
        }
        // The same folder without Pocket, to compare what is around it.
        home("paper"); games()
        rule.runOnUiThread { Toasts.message = null; IconGridStore.update { it.copy(folders = listOf(io.github.zahakj.tandem.data.HomeFolder("f", "Favorites", sys("snes").games.take(4).map { g -> "game:" + g.key }))) } }; settle(900)
        rule.runOnUiThread { IconGrid.openFolder = "f" }; settle(1500); shoot("folder without Pocket")
        rule.runOnUiThread { IconGrid.openFolder = null }; settle(800)
        sheetOut("pocket-choices")
    }

    /** Thirty pictures a second: putting it on, along the grid, into a folder and out, and back to how it was. */
    @Test(timeout = 900_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun film() {
        size = Size(832, 468); other = Size(537, 468); dot = 1f
        open(); home("paper"); games()
        val into = File(System.getProperty("tandem.shots") ?: "build/shots", "pocket-film").apply { deleteRecursively(); mkdirs() }
        var n = 0
        fun run(frames: Int) = frames(frames) { f ->
            if (f % 2 == 1) return@frames
            val all = SettingsClarityShot.picture(rule.activity)
            val b = Bitmap.createBitmap(all, 0, 0, (size.w + other!!.w) / 2 * 2, size.h)
            File(into, "%04d.jpg".format(n++)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            b.recycle(); all.recycle()
            if (n % 12 == 0) { System.gc(); System.runFinalization() }
        }
        fun key(code: Int, then: Int) { pressed(code, 4); run(then) }
        fun press() = rule.runOnUiThread { Pocket.whenReady(rule.activity) { Presets.press(rule.activity, pocket); swap = Store.settings.look.swapScreens } }
        run(30); press(); run(110); rule.runOnUiThread { Toasts.message = null }
        for (k in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT)) key(k, 28)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "folder:" + IconGridStore.config.folders.last().id); Nav.focusTick++ }; run(50)
        key(KeyEvent.KEYCODE_DPAD_CENTER, 70)
        rule.runOnUiThread { IconGrid.openFolder = null }; run(60)
        press(); run(90)
    }

    /** The guide's picture, in each language. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun guide() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        val into = File(System.getProperty("tandem.shots") ?: "build/shots", "pocket").apply { mkdirs() }
        for (lang in listOf("en", "ar")) {
            home("paper", lang)
            // A wide cover's name would be cut by a square icon.
            rule.runOnUiThread { Store.update(game("Drift Island").key) { it.copy(box = Store.get(game("Puddle Patrol").key).box) } }
            wear()
            // The foot says its buttons again once the message is gone.
            rule.runOnUiThread { Toasts.message = null }; settle(1500)
            keep("guide $lang") { all ->
                val b = Bitmap.createBitmap(all, Math.round(size.w * dot), 0, Math.round(other!!.w * dot), Math.round(size.h * dot))
                File(into, "guide-$lang.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
            }
        }
    }

    @Test(timeout = 600_000) fun oneScreen() {
        size = Size(854, 480)
        open()
        for ((s, lang) in listOf(Size(854, 480) to "en", Size(640, 480) to "en", Size(640, 480) to "ar", Size(569, 427, 1.3f) to "en")) {
            size = s
            home(if (lang == "ar") "pastel-night" else "paper", lang); games()
            wear()
            shoot("$lang $s pocket")
        }
        size = Size(854, 480); home("paper")
        rule.runOnUiThread { Studio.show(tab = Studio.Tab.Setups, card = Setups.presetKey(pocket)) }; settle(2500)
        shoot("its card")
        rule.runOnUiThread { Studio.close() }; settle(800)
        sheetOut("pocket-one")
    }
}
