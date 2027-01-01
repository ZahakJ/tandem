package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.InGameMenu
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainAwake
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.data.HomeStore
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The game's page (InGamePage.kt) on the companion itself, on made-up games: with pictures of one's own, with the nearest
 * achievement, with neither, without art, with a long name, in every language and with large text. The words are measured
 * too: none cut, none touching another. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class InGamePageShot {
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    // Before the rule: it makes the first game as it is made.
    private val system by lazy { Platforms.all(ctx).first { it.id == "snes" } }
    private val shared by lazy { File(ctx.filesDir, "made-up-storage") }

    private fun intent(): Intent {
        SettingsClarityShot.start(ctx)
        CompanionStage.set()
        CompanionStage.startStill(ctx)
        BottomStore.init(File(ctx.cacheDir, "page" + System.nanoTime()).apply { mkdirs() })
        RetroAchievements.init(ctx)
        app("org.example.tunes", "Tunes", 0xFF3E8F86.toInt()); app("org.example.maps", "Atlas", 0xFF4C8BD9.toInt()); app("org.example.notes", "Jotter", 0xFFD9A93C.toInt())
        HomeStore.updateSettings { it.copy(companionApps = listOf("org.example.tunes", "org.example.maps", "org.example.notes")) }
        Gallery.storage = { shared }
        return info(Scene()).putInto(Intent(ctx, CompanionActivity::class.java))
    }

    private val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(MainAwake()).around(rule)

    @After fun over() { io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night", accent = null)) }; Themes.init(ctx); InGameMenu.beside = false; Lang.choose("en"); BottomStore.choose(BottomIds.SETUP_CLASSIC); HomeStore.updateRa { it.copy(user = "", key = "", matches = emptyMap()) }; CompanionStage.tidy(); SettingsClarityShot.fresh() }

    private fun paint(c: Int) = Paint().apply { color = c; isAntiAlias = true }

    private fun app(pkg: String, label: String, color: Int) {
        val pm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        pm.installPackage(android.content.pm.PackageInfo().apply {
            packageName = pkg
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; name = pkg; nonLocalizedLabel = label }
        })
        val main = android.content.ComponentName(pkg, "$pkg.Main")
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            drawRect(0f, 0f, 192f, 192f, paint(color))
            drawText(label.take(1), 96f, 128f, paint(0xFFFFFFFF.toInt()).apply { textSize = 104f; textAlign = Paint.Align.CENTER; isFakeBoldText = true })
        }
        pm.setApplicationIcon(pkg, android.graphics.drawable.BitmapDrawable(ctx.resources, b))
    }

    /** A made-up game's picture: hills under a sun, a cave with a lamp, or snow, bright to its very foot. */
    private fun scene(kind: Int, shift: Float = 0f, w: Int = 960, h: Int = 540): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val fw = w.toFloat(); val fh = h.toFloat()
        fun sky(a: Long, z: Long) = c.drawRect(0f, 0f, fw, fh, Paint().apply { shader = LinearGradient(0f, 0f, 0f, fh, a.toInt(), z.toInt(), Shader.TileMode.CLAMP) })
        when (kind) {
            0 -> {
                sky(0xFFBFE6F5, 0xFFF7F1D0)
                c.drawCircle(fw * (0.74f - shift), fh * 0.24f, fh * 0.13f, paint(0xFFFFF3A8.toInt()))
                c.drawOval(-fw * 0.2f, fh * 0.52f, fw * 0.7f, fh * 1.5f, paint(0xFF8ED081.toInt()))
                c.drawOval(fw * 0.35f, fh * 0.62f, fw * 1.3f, fh * 1.6f, paint(0xFF5FB87A.toInt()))
                c.drawRoundRect(fw * (0.46f + shift), fh * 0.5f, fw * (0.52f + shift), fh * 0.66f, fh * 0.03f, fh * 0.03f, paint(0xFFF2734B.toInt()))
            }
            1 -> {
                sky(0xFF0B0A14, 0xFF1B1430)
                for (r in listOf(0.34f, 0.2f)) c.drawCircle(fw * (0.62f + shift), fh * 0.5f, fh * r, paint(0x2AE9B25E))
                c.drawRect(0f, fh * 0.72f, fw, fh, paint(0xFF120E1E.toInt()))
                c.drawCircle(fw * (0.66f + shift), fh * 0.55f, fh * 0.025f, paint(0xFFFFD98A.toInt()))
            }
            2 -> {
                sky(0xFFF4F8FC, 0xFFFFFFFF)
                c.drawCircle(fw * 0.3f, fh * 0.7f, fh * 0.12f, paint(0xFFE3EAF2.toInt()))
            }
            3 -> {
                // A busy one: a fair of many small bright things, to its very edges.
                sky(0xFF2B1E5C, 0xFFE0527A)
                val hues = intArrayOf(0xFFFFD34D.toInt(), 0xFF4DD6C1.toInt(), 0xFFFF7A59.toInt(), 0xFFB9F27C.toInt(), 0xFF7CC4FF.toInt(), 0xFFFFFFFF.toInt())
                for (i in 0 until 140) {
                    val x = ((i * 73) % 97) / 97f * fw; val y = ((i * 41) % 89) / 89f * fh; val r = fh * (0.012f + (i % 5) * 0.008f)
                    if (i % 3 == 0) c.drawRect(x - r, y - r, x + r, y + r, paint(hues[i % hues.size])) else c.drawCircle(x, y, r, paint(hues[i % hues.size]))
                }
                for (i in 0 until 9) c.drawRect(fw * i / 9f, fh * (0.62f + (i % 3) * 0.06f), fw * (i + 0.8f) / 9f, fh, paint(if (i % 2 == 0) 0xFF1B1340.toInt() else 0xFF3A2A78.toInt()))
            }
            else -> {
                // Dusk over dunes: warm, mid-bright.
                sky(0xFFF29A4A, 0xFF8C3B5E)
                c.drawCircle(fw * (0.3f + shift), fh * 0.42f, fh * 0.16f, paint(0xFFFFE2A6.toInt()))
                c.drawOval(-fw * 0.3f, fh * 0.6f, fw * 0.8f, fh * 1.6f, paint(0xFF6E2E55.toInt()))
                c.drawOval(fw * 0.3f, fh * 0.7f, fw * 1.4f, fh * 1.7f, paint(0xFF4A1F45.toInt()))
            }
        }
        return b
    }

    /** A made-up game's name as its own lettering, on nothing. */
    private fun logo(title: String): Bitmap {
        val b = Bitmap.createBitmap(900, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val words = title.split(": ")
        val p = paint(0xFFFFFFFF.toInt()).apply { textSize = 150f; isFakeBoldText = true; textSkewX = -0.18f; setShadowLayer(10f, 0f, 8f, 0xAA1B1340.toInt()) }
        p.textSize = minOf(150f, 150f * 840f / p.measureText(words[0]))
        c.drawText(words[0], 20f, 150f, p)
        words.getOrNull(1)?.let { c.drawText(it, 28f, 250f, paint(0xFFFFD34D.toInt()).apply { textSize = 76f; isFakeBoldText = true; setShadowLayer(8f, 0f, 6f, 0xAA1B1340.toInt()) }) }
        return b
    }

    private fun file(name: String, b: Bitmap): String = File(shared, name).apply { parentFile!!.mkdirs(); outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path

    private class Scene(
        val name: String = "page", val title: String = "Puddle Hop: Lily Pad Rally", val kind: Int = 0, val art: Boolean = true, val shots: Int = 3, val trophies: Boolean = true,
        val lang: String = "en", val font: Float = 1f, val at: CompanionItem? = CompanionItem.Tool(CompanionTool.Screenshot), val close: Boolean = true, val nothing: Boolean = false,
        val setup: String = "tandem/play",
        /** The menu is open on the screen above. */
        val menu: Boolean = false,
        val theme: String = "pastel-night", val accent: String? = null, val logo: Boolean = false,
        /** With [nothing] playing: how many games were played before, the last one first. */
        val played: Int = 0,
        /** With [nothing] playing: the last one's set, or a note of it; or games that nobody has played. */
        val lastSet: Boolean = false, val lastNote: Boolean = false, val fresh: Int = 0,
        /** A is down on [at]. */
        val down: Boolean = false,
        /** How long it has been played now. */
        val sitting: Long = CompanionStage.now - CompanionStage.start,
    )

    private val before = listOf("Puddle Hop: Lily Pad Rally" to 0, "Lantern Deep" to 1, "Fairground Nights" to 3, "Dune Runner" to 4, "Snowline" to 2)

    private fun game(s: Scene) = Game(system, File(shared, "roms/${s.title.replace(":", "")}.sfc"), s.title, null)

    private fun info(s: Scene): CompanionInfo = if (s.nothing) CompanionInfo("", "", "", "", null, null, null, GameCompanion.ART, null, CompanionStage.start)
    else CompanionInfo(game(s).key, s.title, "Super Nintendo", "snes", if (s.art) file("art/${s.kind}.png", scene(s.kind)) else null, null, if (s.logo) file("art/logo.png", logo(s.title)) else null, GameCompanion.ART, "org.example.player", CompanionStage.now - s.sitting)

    /** Its set: four of twelve earned, the nearest a made-up one. */
    private fun set(on: Boolean, g: Game) {
        val one = { n: Int, title: String, what: String, has: Int, got: Boolean ->
            "\"$n\":{\"ID\":$n,\"Title\":\"$title\",\"Description\":\"$what\",\"Points\":5,\"BadgeName\":\"\",\"DisplayOrder\":$n,\"NumAwarded\":$has,\"NumAwardedHardcore\":0,\"type\":null${if (got) ",\"DateEarned\":\"2026-05-01 12:00:00\"" else ""}}"
        }
        val list = (1..4).map { one(it, "Hop $it", "Hop", 900, true) } + one(5, "Dry Feet", "Cross the pond without getting wet once", 620, false) + (6..12).map { one(it, "Leap $it", "Leap", 40, false) }
        val f = File(ctx.filesDir, "ra/progress-77.json").apply { parentFile!!.mkdirs() }
        f.writeText("{\"ID\":77,\"Title\":\"Made up\",\"NumAchievements\":12,\"NumDistinctPlayers\":1000,\"NumAwardedToUser\":4,\"NumAwardedToUserHardcore\":0,\"Achievements\":{${list.joinToString(",")}}}")
        HomeStore.updateRa { it.copy(user = if (on) "someone" else "", key = if (on) "made-up" else "", enabled = true, matches = if (on) mapOf(g.key to 77) else emptyMap()) }
    }

    private val wrong = ArrayList<String>()

    private fun shoot(s: Scene) {
        Lang.choose(s.lang)
        shared.deleteRecursively()
        val g = game(s)
        if (!s.nothing) {
            Libraries.all = listOf(PlatformLibrary(system, listOf(g), ArtIndex(emptyList(), true, emptyList())))
            for (n in 0 until s.shots) File(file("ROMs/screenshots/${g.fileTitle.replace(":", "")}/$n.png", scene(s.kind, listOf(0.1f, -0.12f, 0.22f)[n]))).setLastModified(CompanionStage.now - n * 60_000)
        } else {
            // Nothing playing: what was played before, each with its art, the last one an hour ago.
            val games = before.take(maxOf(s.played, s.fresh)).map { (t, _) -> Game(system, File(shared, "roms/${t.replace(":", "")}.sfc"), t, null) }
            Libraries.all = if (games.isEmpty()) emptyList() else listOf(PlatformLibrary(system, games, ArtIndex(emptyList(), true, emptyList())))
            games.forEachIndexed { n, x ->
                val hero = file("art/${before[n].second}.png", scene(before[n].second))
                io.github.zahakj.tandem.data.Store.update(x.key) { it.copy(hero = hero, logo = if (n == 0 && s.logo) file("art/logo.png", logo(x.title)) else null, lastPlayed = if (s.fresh > 0) 0L else System.currentTimeMillis() - 3_600_000L * (1 + n * 30), playSeconds = if (s.fresh > 0) 0L else 3600L * 14 / (n + 1)) }
            }
        }
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(theme = s.theme, accent = s.accent)) }
        Themes.init(ctx)
        set(if (s.nothing) s.lastSet else s.trophies, g)
        val book = io.github.zahakj.tandem.NoteStore.bookFor(g)
        book.dir.deleteRecursively()
        if (s.lastNote) { book.dir.mkdirs(); File(book.dir, io.github.zahakj.tandem.data.NoteFiles.GAME_FILE).writeText("${g.key}\n${g.title}\n"); File(book.dir, "Pond.md").writeText(NOTE + "\n") }
        BottomStore.choose(s.setup)
        val i = info(s)
        rule.mainClock.autoAdvance = false
        val a = rule.activity
        rule.runOnUiThread {
            CompanionStage.move(a)
            a.wake(); a.closeDemo = s.close; a.showCompanion()
            InGameMenu.beside = s.menu
            a.panel.preview(over = s.at != null, controller = s.at != null)
            a.setContent {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, s.font), LocalLayoutDirection provides Lang.layoutDirection) {
                    TandemTheme { key(s) { CompanionScreen(i, a, held = s.at != null) } }
                }
            }
        }
        CompanionStage.settle(rule, 8)
        s.at?.let { rule.runOnUiThread { a.nav.put(it); a.pressedOn.value = if (s.down) it else null } }
        CompanionStage.settle(rule, 6)
        measure(s)
        val bmp = SettingsClarityShot.picture(a)
        File(dir, "ingame-${s.name}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** No word cut and none on another, but for what the player or a set wrote, which may end in dots. */
    private fun measure(s: Scene) {
        if (s.setup != "tandem/play") return
        val all = ArrayList<Pair<String, Rect>>()
        val shots = ArrayList<Rect>()
        val pressed = ArrayList<Rect>()
        fun walk(n: SemanticsNode) {
            if (n.layoutInfo.isPlaced && n.config.getOrNull(SemanticsProperties.TestTag) == "shot") shots += n.boundsInRoot
            if (n.layoutInfo.isPlaced && SemanticsActions.OnClick in n.config) pressed += n.boundsInRoot
            if (n.layoutInfo.isPlaced && SemanticsActions.GetTextLayoutResult in n.config) {
                val out = ArrayList<TextLayoutResult>()
                n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
                out.firstOrNull()?.let { r ->
                    val t = r.layoutInput.text.text
                    if (t.isNotBlank()) {
                        // Where its letters are, not its whole box. One as narrow as its words is measured here on all the room it
                        // might have had, and right to left its lines then start at that room's far end: its box is its letters.
                        val b = n.boundsInRoot
                        val o = if (r.multiParagraph.width > b.width + 1f) b else Rect(b.left + (0 until r.lineCount).minOf { r.getLineLeft(it) }, b.top, b.left + (0 until r.lineCount).maxOf { r.getLineRight(it) }, b.bottom)
                        all += t to o
                        val dots = (0 until r.lineCount).any { r.isLineEllipsized(it) }
                        if (dots && t != LONG && t != NOTE && !t.startsWith("Cross the pond") && before.none { it.first == t }) wrong += "${s.name}: cut: $t"
                    }
                }
            }
            // The row's few apps: small, to be touched, without a word.
            if (n.layoutInfo.isPlaced && SemanticsActions.OnClick in n.config && SemanticsActions.GetTextLayoutResult !in n.config && n.children.isEmpty() && n.size.width <= 36 * ctx.resources.displayMetrics.density) all += "app ${all.size}" to n.boundsInRoot
            n.children.forEach { walk(it) }
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        val whole = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        for ((t, r) in all) if (r.left < whole.left || r.right > whole.right || r.bottom > whole.bottom || r.top < whole.top) wrong += "${s.name}: outside: $t"
        // The pictures stand clear of each other, of every word and of everything there is to press.
        for ((n, r) in shots.withIndex()) {
            if (r.left < whole.left || r.right > whole.right || r.bottom > whole.bottom) wrong += "${s.name}: picture $n outside"
            for (q in shots.drop(n + 1) + all.map { it.second } + pressed.filterNot { it.width >= whole.width - 1f }) if (r.overlaps(q.inflate(-1f))) wrong += "${s.name}: picture $n on $q"
        }
        // The chosen row's words are drawn twice, once in each ink, on the same place: that is no overlap.
        for (n in all.indices) for (m in n + 1 until all.size) {
            val (t, r) = all[n]; val (u, q) = all[m]
            if (t != u && r.overlaps(q.inflate(-1f))) wrong += "${s.name}: $t on $u"
        }
    }

    private fun words(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            if (SemanticsProperties.Text in n.config) out += n.config[SemanticsProperties.Text].map { it.text }
            n.children.forEach { walk(it) }
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    /** From one game to the next: nothing the last one had is on the page of the next, not in its first picture either. */
    @Test fun theNextGameStartsClean() {
        val first = Scene("page-first", shots = 0)
        shoot(first)
        assertTrue("the first game's nearest achievement shows", "Dry Feet" in words())
        val next = info(Scene("page-next", "Lantern Deep", 1))
        val now = mutableStateOf(info(first))
        val a = rule.activity
        rule.runOnUiThread { a.setContent { TandemTheme { CompanionScreen(now.value, a) } } }
        CompanionStage.settle(rule, 8)
        assertTrue("still there", "Dry Feet" in words())
        rule.runOnUiThread { now.value = next }
        repeat(12) {
            rule.mainClock.advanceTimeByFrame()
            val said = words()
            if (said.any { it == next.title }) assertFalse("frame $it", "Dry Feet" in said)
        }
        CompanionStage.settle(rule, 4)
        assertTrue("the next game's page", next.title in words() && "Dry Feet" !in words())
    }

    /** The first minute says "Just started" by itself, in every language; from then on how long it has been. */
    @Test fun theFirstMinute() {
        for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            shoot(Scene("page-started-$lang", lang = lang, sitting = 20_000))
            val begun = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.screens_comp_just_started)
            assertEquals("$lang: ${words()}", 1, words().count { it.equals(begun, ignoreCase = true) })
            assertFalse("$lang: ${words()}", words().any { it.contains(begun, ignoreCase = true) && !it.equals(begun, ignoreCase = true) })
        }
        shoot(Scene("page-a-minute", sitting = 61_000))
        assertTrue("${words()}", words().any { it.startsWith("Playing 1 min") })
        assertEquals("", wrong.joinToString("\n"))
    }

    private fun run(vararg scenes: Scene) { for (s in scenes) shoot(s); assertEquals("", wrong.joinToString("\n")) }

    /** The finer page on every kind of art, both themes, another accent, and with no game running. */
    @Test fun finer() = run(
        Scene("finer-bright"), Scene("finer-dark", "Lantern Deep", 1, at = CompanionItem.Tool(CompanionTool.Achievements)), Scene("finer-busy", "Fairground Nights", 3, logo = true, at = CompanionItem.Tool(CompanionTool.Clip)),
        Scene("finer-dusk", "Dune Runner", 4, shots = 1, at = CompanionItem.AllApps), Scene("finer-snow", "Snowline", 2, shots = 0, at = CompanionItem.Monitor),
        Scene("finer-noart", art = false, shots = 0, trophies = false, at = CompanionItem.CloseGame), Scene("finer-touch", at = null, shots = 2),
        Scene("finer-light", theme = "paper"), Scene("finer-light-dark-art", "Lantern Deep", 1, theme = "paper", shots = 0, at = CompanionItem.Level(0)), Scene("finer-light-snow", "Snowline", 2, theme = "mist", at = CompanionItem.App("org.example.maps")),
        Scene("finer-oled-accent", "Fairground Nights", 3, theme = "oled", accent = "#FF8A5C", at = CompanionItem.Wifi),
        Scene("finer-long", LONG, 1, at = CompanionItem.Level(1)), Scene("finer-ar", "قفزة البركة", lang = "ar"), Scene("finer-text13", font = 1.3f), Scene("finer-text13-ar", "قفزة البركة", 4, font = 1.3f, lang = "ar", shots = 1),
        Scene("finer-fr", lang = "fr", shots = 1), Scene("finer-es", "Dune Runner", 4, lang = "es", at = CompanionItem.AllApps), Scene("finer-ja", lang = "ja", shots = 0), Scene("finer-text13-fr", font = 1.3f, lang = "fr", at = CompanionItem.Tool(CompanionTool.Clip)),
        Scene("finer-one-bare", "Dune Runner", 4, shots = 1, trophies = false), Scene("finer-bare", "Lantern Deep", 1, shots = 0, trophies = false, at = CompanionItem.Tool(CompanionTool.Notes)),
    )
    @Test fun finerIdle() = run(
        Scene("idle", nothing = true, played = 5, at = CompanionItem.Continue), Scene("idle-logo", nothing = true, played = 5, logo = true, at = CompanionItem.Game(Game(system, File(shared, "roms/Fairground Nights.sfc"), "Fairground Nights", null).key)),
        Scene("idle-light", nothing = true, played = 3, theme = "paper", at = CompanionItem.AllApps), Scene("idle-one", nothing = true, played = 1, at = null),
        Scene("idle-never", nothing = true, played = 0, at = CompanionItem.AllApps), Scene("idle-ar", nothing = true, played = 5, lang = "ar", at = CompanionItem.Continue), Scene("idle-text13", nothing = true, played = 5, font = 1.3f, at = CompanionItem.Continue),
    )

    @Test fun finerPressed() = run(Scene("pressed", down = true), Scene("pressed-notes", down = true, at = CompanionItem.Tool(CompanionTool.Notes)), Scene("pressed-app", down = true, at = CompanionItem.App("org.example.maps")))
    @Test fun finerIdleRoom() = run(
        Scene("idle-one-set", nothing = true, played = 1, lastSet = true, at = CompanionItem.Continue), Scene("idle-one-note", nothing = true, played = 1, lastNote = true, at = CompanionItem.Continue),
        Scene("idle-two-set", nothing = true, played = 2, lastSet = true, at = CompanionItem.AllApps), Scene("idle-three-note", nothing = true, played = 3, lastNote = true, theme = "paper"),
        Scene("idle-fresh", nothing = true, fresh = 4, at = CompanionItem.AllApps), Scene("idle-one-set-ar", nothing = true, played = 1, lastSet = true, lang = "ar", at = CompanionItem.Continue),
        Scene("idle-one-set-text13", nothing = true, played = 1, lastSet = true, font = 1.3f, at = CompanionItem.Continue), Scene("idle-never-fr", nothing = true, lang = "fr", at = CompanionItem.AllApps),
    )

    /** A finger on the volume: a tap opens the sliders and changes nothing, a drag moves it from where it is; so do left and right. */
    @Test fun theLevels() {
        shoot(Scene("levels", at = CompanionItem.Level(1)))
        val a = rule.activity
        val audio = ctx.getSystemService(android.media.AudioManager::class.java)
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0)
        a.levels.volume = 5; a.levels.maxVolume = 15
        CompanionStage.settle(rule, 2)
        val root = rule.onRoot(useUnmergedTree = true)
        val d = ctx.resources.displayMetrics.density
        // On the volume's line, far from where its level ends.
        val y = root.fetchSemanticsNode().size.height - 34f * d
        val x = root.fetchSemanticsNode().size.width * 0.66f
        root.performTouchInput { down(androidx.compose.ui.geometry.Offset(x, y)); moveBy(androidx.compose.ui.geometry.Offset(3f, 0f)) }
        CompanionStage.settle(rule, 2)
        assertEquals("held, not moved", 5, a.levels.volume)
        root.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(30f * d, 0f)) }
        root.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(30f * d, 0f)) }
        CompanionStage.settle(rule, 2)
        val drawn = a.levels.volume
        assertTrue("dragged: $drawn", drawn in 7..14)
        root.performTouchInput { up() }
        CompanionStage.settle(rule, 2)
        assertEquals("still the companion", GameCompanion.TANDEM, a.face.value)
        fun key(code: Int) = rule.runOnUiThread { a.panelKey(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code)); a.panelKey(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code)) }
        key(android.view.KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(drawn - 1, a.levels.volume)
        val until = System.currentTimeMillis() + 3_000
        while (audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) != drawn - 1 && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals("set", drawn - 1, audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
        root.performTouchInput { down(androidx.compose.ui.geometry.Offset(x, y)); up() }
        CompanionStage.settle(rule, 4)
        assertEquals("a tap changes nothing", drawn - 1, a.levels.volume)
        assertEquals("a tap opens the sliders", GameCompanion.MONITOR, a.face.value)
        rule.runOnUiThread { a.monitorBack() }
        // The volume buttons, with the page open: it shows where the volume is now.
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 2, 0)
        a.sendBroadcast(Intent(io.github.zahakj.tandem.monitor.MonitorService.VOLUME_CHANGED))
        val soon = System.currentTimeMillis() + 5_000
        while (a.levels.volume != 2 && System.currentTimeMillis() < soon) { org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(20) }
        assertEquals("the buttons are followed", 2, a.levels.volume)
    }

    /** As the page opens the highlight rises with its row: on every picture of the opening it stands round the row's own words. */
    @Test fun theHighlightOpensWithItsRow() {
        val a = rule.activity
        rule.mainClock.autoAdvance = false
        for (at in listOf(CompanionItem.AllApps, CompanionItem.Level(1))) {
            rule.runOnUiThread {
                a.setContent {
                    TandemTheme {
                        key(at) {
                            GamePage(
                                SheetFacts("Dune Runner", "21 min"), PlayInk.themed(PlayInk.Tone(168f, 1f)),
                                listOf(PageRow(listOf(PageCell(CompanionItem.Tool(CompanionTool.Notes), "Notes", Glyph.Pencil))), PageRow(listOf(PageCell(CompanionItem.AllApps, "All apps", Glyph.Grid)), apart = true)),
                                at, listOf(PageLevel(CompanionItem.Level(0), Glyph.Dim, 0.7f, "70%"), PageLevel(CompanionItem.Level(1), Glyph.Volume, 0.4f, "40%")),
                            )
                        }
                    }
                }
            }
            val word = if (at == CompanionItem.AllApps) "All apps" else "40%"
            val d = ctx.resources.displayMetrics.density
            var seen = 0
            val stood = ArrayList<Int>()
            repeat(24) { frame ->
                rule.mainClock.advanceTimeByFrame()
                val nodes = ArrayList<SemanticsNode>()
                fun walk(n: SemanticsNode) { nodes += n; n.children.forEach { walk(it) } }
                walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
                val row = nodes.firstOrNull { SemanticsProperties.Text in it.config && it.config[SemanticsProperties.Text].any { w -> w.text == word } }?.boundsInRoot ?: return@repeat
                val bmp = SettingsClarityShot.picture(a)
                // Down a line inside the highlight, clear of every word: where its fill differs from the ground beside the row.
                val x = (row.left - (if (at == CompanionItem.AllApps) 10f else 4f) * d).toInt().coerceIn(0, bmp.width - 1)
                fun lit(y: Int): Boolean { val p = bmp.getPixel(x, y); val q = bmp.getPixel((2 * d).toInt(), y); return android.graphics.Color.green(p) - android.graphics.Color.green(q) > 5 }
                val from = (row.center.y - 40 * d).toInt(); val to = (row.center.y + 40 * d).toInt().coerceAtMost(bmp.height - 1)
                val ys = (from..to).filter(::lit)
                if (ys.isEmpty() || ys.last() - ys.first() < 20 * d) return@repeat
                seen++; stood += row.center.y.toInt()
                val off = (ys.first() + ys.last()) / 2f - row.center.y
                if (kotlin.math.abs(off) > 1.5f * d) wrong += "$word, frame $frame: the highlight stands $off px from its row"
            }
            assertTrue("$word: seen on $seen pictures of the opening, at $stood", seen >= 4 && stood.distinct().size >= 3)
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    /** Today's companion, and the page in its place. */
    @Test fun beforeAndAfter() = run(Scene("page-before", setup = BottomIds.SETUP_CLASSIC), Scene("page"))
    @Test fun games() = run(
        Scene("page-dark", "Lantern Deep", 1, at = CompanionItem.Tool(CompanionTool.Achievements)), Scene("page-snow", "Snowline", 2, at = CompanionItem.Monitor),
        Scene("page-touch", at = null), Scene("page-one-picture", shots = 1), Scene("page-two-pictures", shots = 2), Scene("page-notrophies", trophies = false),
    )
    @Test fun withoutPictures() = run(
        Scene("page-nearest", shots = 0, at = CompanionItem.AllApps), Scene("page-nearest-dark", "Lantern Deep", 1, shots = 0, at = CompanionItem.App("org.example.maps")),
        Scene("page-bare", shots = 0, trophies = false, at = CompanionItem.CloseGame), Scene("page-noart", art = false, shots = 0),
        Scene("page-noart-bare", art = false, shots = 0, trophies = false, close = false), Scene("page-nogame", nothing = true, at = CompanionItem.AllApps),
    )
    /** Under the open menu: what there is to know, alone. */
    @Test fun underTheMenu() = run(
        Scene("page-both-bottom", menu = true), Scene("page-both-dark", "Lantern Deep", 1, menu = true), Scene("page-both-two", shots = 2, menu = true),
        Scene("page-both-one-bare", shots = 1, trophies = false, menu = true), Scene("page-both-nearest", shots = 0, menu = true),
        Scene("page-both-bare", shots = 0, trophies = false, menu = true), Scene("page-both-longname", LONG, 1, menu = true),
        Scene("page-both-text13", font = 1.3f, menu = true), Scene("page-both-ar", "قفزة البركة", lang = "ar", menu = true), Scene("page-both-fr", lang = "fr", menu = true),
    )

    /** All apps, opened from the page by touch, has the pencil that chooses the row's; from the companion as it was it has none. */
    @Test fun thePencil() {
        val choose = { io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.screens_comp_choose_apps) }
        for (setup in listOf("tandem/play", BottomIds.SETUP_CLASSIC)) {
            shoot(Scene(if (setup == "tandem/play") "page-touch-again" else "page-before-touch", at = null, setup = setup))
            rule.runOnUiThread { rule.activity.nav.put(CompanionItem.AllApps); rule.activity.companionPress!!(CompanionItem.AllApps, false) }
            CompanionStage.settle(rule, 6)
            val pencils = rule.onAllNodesWithContentDescription(choose()).fetchSemanticsNodes().size
            assertEquals(setup, if (setup == "tandem/play") 1 else 0, pencils)
            if (setup == "tandem/play") {
                val bmp = SettingsClarityShot.picture(rule.activity)
                File(dir, "ingame-page-apps.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            rule.runOnUiThread { rule.activity.picker.close() }
        }
    }

    @Test fun longName() = run(Scene("page-longname", LONG, 1, at = CompanionItem.Wifi), Scene("page-longname-text13", LONG, 0, font = 1.3f, shots = 0, at = CompanionItem.Level(0)))
    @Test fun largeText() = run(Scene("page-text13", font = 1.3f), Scene("page-text13-ar", "قفزة البركة", font = 1.3f, lang = "ar"), Scene("page-text13-fr", font = 1.3f, lang = "fr", shots = 0))
    @Test fun languages() = run(
        *listOf("ar", "es", "fr", "ja", "pt-BR", "zh-CN").flatMap { l ->
            val t = if (l == "ar") "قفزة البركة" else "Puddle Hop: Lily Pad Rally"
            listOf(Scene("page-$l", t, lang = l), Scene("page-nearest-$l", t, lang = l, shots = 0, at = CompanionItem.Level(1)))
        }.toTypedArray(),
    )

    /** [setup]'s page [at] as the studio draws it, with readings of a game that runs well. */
    private fun drawn(name: String, setup: io.github.zahakj.tandem.bottom.Setup = io.github.zahakj.tandem.bottom.BuiltIn.native, at: Int = 1, lang: String = "en", font: Float = 1f, theme: String = "pastel-night") {
        Lang.choose(lang)
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(theme = theme, accent = null)) }
        Themes.init(ctx)
        rule.mainClock.autoAdvance = false
        val a = rule.activity
        rule.runOnUiThread {
            a.setContent {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, font), LocalLayoutDirection provides Lang.layoutDirection) {
                    TandemTheme { androidx.compose.foundation.layout.BoxWithConstraints { key(name) { SetupDrawing(setup, width = maxWidth.value, ratio = maxWidth / maxHeight, at = at) } } }
                }
            }
        }
        CompanionStage.settle(rule, 10)
        File(dir, "monitor-$name.png").outputStream().use { SettingsClarityShot.picture(a).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The new Monitor, and the two pages after one piece of each was changed: the look stays. */
    @Test fun monitor() {
        val native = io.github.zahakj.tandem.bottom.BuiltIn.native
        drawn("page"); drawn("game", at = 0); drawn("light", theme = "paper"); drawn("text13", font = 1.3f)
        for (l in listOf("ar", "fr", "ja")) drawn(l, lang = l)
        val (game, monitor) = native.pages!!
        fun with(g: io.github.zahakj.tandem.bottom.Page, m: io.github.zahakj.tandem.bottom.Page) = native.copy(id = "mine01", pages = listOf(g, m))
        val edit = io.github.zahakj.tandem.bottom.PageEdit
        drawn("game-less", with(edit.remove(game, "plcapt"), monitor), 0)
        drawn("game-pip", with(edit.add(edit.remove(game, "plpict"), edit.offers(game).first { it.id == "pip" })!!.first, monitor), 0)
        drawn("game-clock", with(edit.add(edit.remove(game, "plpict"), edit.offers(game).first { it.id == "clock" })!!.first, monitor), 0)
        drawn("less", with(game, edit.remove(monitor, "nmchip")))
        drawn("boxed", with(game, monitor.copy(pieces = monitor.pieces.map { if (it.id == "nmgraf") it.copy(style = "card") else it })))
        drawn("own-look", native.copy(id = "mine01", look = io.github.zahakj.tandem.bottom.LookRef("tandem/paper"), background = io.github.zahakj.tandem.bottom.Background("grid")))
        drawn("starter", with(game, edit.openStarter("mine")))
    }
    @Test @Config(sdk = [34], qualifiers = "w768dp-h432dp-land-400dpi") fun monitorWide() { drawn("16x9"); drawn("16x9-fr", lang = "fr") }
    @Test @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-320dpi") fun monitorFourToThree() = drawn("4x3")
    @Test @Config(sdk = [34], qualifiers = "w480dp-h480dp-land-360dpi") fun monitorSquare() = drawn("square")

    /** A wide lower screen of 1920 by 1080, a 4:3 one, and a square one. */
    @Test @Config(sdk = [34], qualifiers = "w768dp-h432dp-land-400dpi") fun wide() = run(Scene("page-16x9"), Scene("page-16x9-nearest", shots = 0))
    @Test @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-320dpi") fun fourToThree() = run(Scene("page-4x3"))
    @Test @Config(sdk = [34], qualifiers = "w480dp-h480dp-land-360dpi") fun square() = run(Scene("page-square"), Scene("page-square-fr", lang = "fr", shots = 0))

    private companion object { const val NOTE = "The key is under the third lily pad"; const val LONG = "The Extraordinarily Long Voyage of Captain Marmalade and the Clockwork Lighthouse Keepers" }
}
