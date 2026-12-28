package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Small things on the homes a person sees at once: a fact said twice, words left on their own, a hint over words. */
class HomeLooksShot : OneScreenPages() {
    private fun stories(text: String) = Libraries.games.forEach { g -> Store.update(g.key) { it.copy(description = text) } }
    private fun lefts(text: String) = rule.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }

    /** With the other screen telling of the system, its hours are there and not on the orbit as well. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun orbitSaysTheHoursOnce() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        go("orbit", "en", then = { ScreenRoles.bottomShowing = true; Store.updateSettings { it.copy(bottomMode = "details") } }) {}
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:switch"); Nav.focusTick++ }; settle(2500)
        val above = lefts("h played").filter { it.left < size.w * 2 }
        shoot("orbit two")
        rule.runOnUiThread { ScreenRoles.bottomShowing = false }; settle(1500)
        shoot("orbit alone")
        val alone = lefts("h played").filter { it.left < size.w * 2 }
        sheetOut("looks-orbit")
        assertEquals("beside the other screen's", 0, above.size)
        assertEquals("with no other to say them", 1, alone.size)
    }

    /** A game was played since the grid made its tiles: both screens say the system's time as it is now, on the homes after it too. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun bothScreensSayTheSameHours() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        val wrong = ArrayList<String>()
        for (layout in listOf("orbit", "prism")) {
            // The grid's tile of the system, from before the game was played.
            go("grid", "en") {}
            rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:switch"); Nav.focusTick++ }; settle(1500)
            // Without the other screen's say the orbit has the hours as well, so there are two to compare.
            go(layout, "en", then = { ScreenRoles.bottomShowing = false; Store.updateSettings { it.copy(bottomMode = "details") } }) {}
            if (layout == "orbit") { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:switch"); Nav.focusTick++ }; settle(1500) }
            val lib = (Selection.current as Selected.System).library
            val before = systemPlayed(lib.games)
            rule.runOnUiThread { Store.update(lib.games.first().key) { it.copy(playSeconds = it.playSeconds + 12 * 3600L) } }; settle(2500)
            shoot("$layout played")
            val now = systemPlayed(lib.games)
            val said = rule.onAllNodes(hasText("played", substring = true), useUnmergedTree = true).fetchSemanticsNodes().filter { it.boundsInRoot.width > 0f }
                .map { n -> (n.boundsInRoot.left >= size.w * 2) to n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text } }
            if (now == before) wrong += "$layout: the time did not change"
            if (said.none { it.first && now in it.second }) wrong += "$layout: below $said, not $now"
            if (layout == "orbit" && said.none { !it.first && now in it.second }) wrong += "$layout: above $said, not $now"
            if (said.any { before.isNotEmpty() && before in it.second }) wrong += "$layout: still $before in $said"
        }
        sheetOut("looks-hours")
        assertEquals(emptyList<String>(), wrong)
    }

    /** A story of one line stands under the game's other lines, one of more lines beside them. */
    @Test @Config(qualifiers = "w2000dp-h1200dp-land-mdpi") fun aShortStoryStandsWithTheRest() {
        size = Size(854, 480)
        open()
        // Little room: with the rest or not at all, never alone in the middle.
        go("stage", "en", then = { ScreenRoles.bottomShowing = false; stories("Another small story") }) {}
        val little = lefts("Another small story")
        shoot("short little")
        rule.runOnUiThread { size = Size(960, 540) }; settle(2500)
        val brief = lefts("Another small story")
        shoot("short")
        rule.runOnUiThread { stories(LONG) }; settle(2500)
        val long = lefts("A small courier")
        shoot("long")
        sheetOut("looks-stage")
        assertTrue("$little", little.all { it.left < size.w * 0.2f })
        assertTrue("$brief", brief.isNotEmpty() && brief.all { it.left < size.w * 0.2f })
        assertTrue("$long", long.isNotEmpty() && long.all { it.left > size.w * 0.8f })
    }

    /** English on an Arabic screen: the Read hint has the last line to itself, and lies on none of its words. */
    @Test fun theReadHintLiesOnNoWords() {
        size = Size(640, 480, 1.3f)
        open()
        // Held still: while the story moves the hint steps aside.
        go("stage", "ar", then = { ScreenRoles.bottomShowing = false; stories(LONG); Store.updateSettings { it.copy(reduceMotion = true) } }) {}
        val story = lefts("A small courier").first()
        val hint = lefts("R3").first()
        var bright = 0
        shoot("read hint") { b: Bitmap ->
            for (y in hint.top.toInt()..hint.bottom.toInt()) for (x in (hint.right + 24).toInt() until story.right.toInt().coerceAtMost(size.w * 2)) {
                val p = b.getPixel(x, y)
                if (minOf(p shr 16 and 255, p shr 8 and 255, p and 255) > 215) bright++
            }
        }
        sheetOut("looks-read")
        rule.runOnUiThread { Store.updateSettings { it.copy(reduceMotion = false) } }
        assertTrue("$bright white points of words beside the hint", bright < 12)
    }

    /** In a light look Tandem's own small words over a game's art read on the palest art and on the darkest; the pictures have a white logo. */
    @Test fun theWordsOverTheArtReadInLightLooks() {
        size = Size(854, 480)
        open()
        go("stage", "en") {}
        val g = game("Comet Courier")
        val next = game("Star Kite Racing")
        // Pictures of its own: the made-up library's are read by other tests at the same time.
        val hero = java.io.File(rule.activity.filesDir, "words-hero.png")
        val logo = java.io.File(rule.activity.filesDir, "words-logo.png")
        val were = listOf(g, next).associate { it.key to it.meta }
        val wrong = ArrayList<String>()
        // The letters cover less than half of their place: the middle one is the ground.
        fun reads(b: Bitmap, at: androidx.compose.ui.geometry.Rect): Double {
            val seen = (at.left.toInt()..at.right.toInt() step 3).flatMap { x -> (at.top.toInt()..at.bottom.toInt() step 3).map { y -> androidx.compose.ui.graphics.Color(b.getPixel(x, y)) } }.sortedBy { Contrast.luminance(it) }
            val under = seen[seen.size / 2]
            return Contrast.ratio(Contrast.over(Palette.Text.copy(alpha = 0.85f), under), under).toDouble()
        }
        try {
            for ((name, ground) in listOf("pale" to 0xFFFBF6EC.toInt(), "dark" to 0xFF120E1C.toInt())) {
                fun paintAll() {
                    paint(hero, 960, 540) { c -> c.drawColor(ground) }
                    paint(logo, 600, 160) { c -> c.drawText("COMET", 20f, 130f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = -1; textSize = 150f; isFakeBoldText = true }) }
                }
                for (theme in Themes.all.filter { !it.dark }.map { it.id }) for ((layout, words) in listOf("stage" to listOf("Kite Works", "Just now", "A small courier"), "carousel" to listOf("Kite Works"), "console" to listOf("Kite Works", "Systems", "Collections"))) {
                    // The other way round first, then saved over the ones on the screen, as new art is: shown and measured anew.
                    paint(hero, 960, 540) { c -> c.drawColor(ground xor 0xFFFFFF) }
                    paint(logo, 300, 160) { c -> c.drawCircle(150f, 80f, 70f, android.graphics.Paint().apply { color = 0xFF203040.toInt() }) }
                    go(layout, "en", then = {
                        ScreenRoles.bottomShowing = false
                        Store.update(g.key) { it.copy(hero = hero.path, logo = logo.path) }
                        Store.update(next.key) { it.copy(hero = hero.path, logo = null) }
                        Store.updateSettings { it.copy(look = it.look.copy(theme = theme, homeLayout = layout)) }
                    }) {}
                    rule.runOnUiThread { paintAll() }; settle(2500)
                    val places = words.map { it to lefts(it).firstOrNull() }
                    // The white logo, told from the covers by its shape.
                    val mark = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Comet Courier"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.firstOrNull { it.height > 0f && it.width > it.height * 2f }
                    shoot("$name $theme $layout") { b ->
                        if (mark == null) wrong += "$name $theme $layout: no logo"
                        else {
                            val seen = (mark.left.toInt()..mark.right.toInt() step 3).flatMap { x -> (mark.top.toInt()..mark.bottom.toInt() step 3).map { y -> androidx.compose.ui.graphics.Color(b.getPixel(x, y)) } }.sortedBy { Contrast.luminance(it) }
                            val ratio = Contrast.ratio(androidx.compose.ui.graphics.Color.White, seen[seen.size * 3 / 10])
                            if (ratio < 3f) wrong += "$name $theme $layout, its white logo: $ratio"
                        }
                        for ((word, at) in places) {
                            if (at == null) { wrong += "$name $theme $layout: no $word"; continue }
                            reads(b, at).let { if (it < Contrast.BODY) wrong += "$name $theme $layout, $word: $it" }
                        }
                    }
                    // To a game with its name in letters and back: the pane goes to the words that are there now.
                    if (layout == "carousel") for ((step, maker, code) in listOf(Triple("on", "Pixel Harbor", android.view.KeyEvent.KEYCODE_DPAD_RIGHT), Triple("back", "Kite Works", android.view.KeyEvent.KEYCODE_DPAD_LEFT))) {
                        rule.runOnUiThread { for (act in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(act, code)) }; settle(2500)
                        val at = lefts(maker).firstOrNull()
                        shoot("$name $theme $layout $step") { b ->
                            if (at == null) wrong += "$name $theme $layout $step: no $maker"
                            else reads(b, at).let { if (it < Contrast.BODY) wrong += "$name $theme $layout $step, $maker: $it" }
                        }
                    }
                }
            }
        } finally {
            rule.runOnUiThread { for ((key, was) in were) Store.update(key) { was }; Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark }.id)) } }
        }
        sheetOut("looks-words")
        assertEquals(emptyList<String>(), wrong)
    }

    /** While one game's words give way to the next, the soft pane under them has no hard edge where they begin. */
    @Test fun theSoftPaneKeepsItsEdgeWhileGamesChange() {
        size = Size(854, 480)
        open()
        val hero = java.io.File(rule.activity.filesDir, "fade-hero.png")
        paint(hero, 960, 540) { c -> c.drawColor(0xFF120E1C.toInt()) }
        go("stage", "en") {}
        val were = Libraries.games.associate { it.key to it.meta }
        val wrong = ArrayList<String>()
        try {
            for ((layout, code) in listOf("stage" to android.view.KeyEvent.KEYCODE_DPAD_RIGHT, "carousel" to android.view.KeyEvent.KEYCODE_DPAD_RIGHT, "console" to android.view.KeyEvent.KEYCODE_DPAD_RIGHT, "spotlight" to android.view.KeyEvent.KEYCODE_DPAD_DOWN)) {
                go(layout, "en", then = {
                    ScreenRoles.bottomShowing = false
                    for (key in were.keys) Store.update(key) { it.copy(hero = hero.path) }
                    Store.updateSettings { it.copy(look = it.look.copy(theme = "paper", homeLayout = layout)) }
                }) {}
                val at = lefts("Kite Works").firstOrNull()
                if (at == null) { wrong += "$layout: no words"; continue }
                rule.runOnUiThread { for (act in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(act, code)) }
                // Stage's story, which the next game does not have: its place shrinks while it leaves.
                val story = if (layout == "stage") lefts("A small courier").firstOrNull().also { if (it == null) wrong += "$layout: no story" } else null
                var pane = 0.0
                for (frame in 1..4) {
                    rule.mainClock.advanceTimeBy(32); rule.waitForIdle()
                    shoot("$layout $frame") { b ->
                        fun columns(from: Float, to: Float, rows: IntRange) = (from.toInt().coerceAtLeast(0)..to.toInt().coerceAtMost(size.w * 2 - 1)).map { x -> rows.map { y -> b.getPixel(x, y) }.let { p -> listOf(16, 8, 0).map { c -> p.map { (it shr c) and 0xFF }.average() } } }
                        fun List<List<Double>>.step() = zipWithNext { p, n -> p.indices.maxOf { kotlin.math.abs(p[it] - n[it]) } }.max()
                        // Along the line's top, over its letters: from the art beside the words to their own ground.
                        val columns = columns(at.left - 50, at.left + 50, at.top.toInt() + 1..at.top.toInt() + 4)
                        val step = columns.step()
                        // Just over the story, its whole width.
                        if (story != null) columns(story.left, size.w * 2f, story.top.toInt() - 6..story.top.toInt() - 3).step().let { if (it > 8) wrong += "$layout, frame $frame, its story: a step of $it" }
                        pane = maxOf(pane, columns.last()[0] - columns.first()[0])
                        if (step > 8) wrong += "$layout, frame $frame: a step of $step"
                    }
                }
                // Something was there to be cut (Spotlight's art is pale all over).
                if (layout != "spotlight" && pane < 10) wrong += "$layout: no pane ($pane)"
                settle(1500)
                // Back to the game it stood on: the homes remember it, for the tests after this one too.
                val back = if (code == android.view.KeyEvent.KEYCODE_DPAD_DOWN) android.view.KeyEvent.KEYCODE_DPAD_UP else android.view.KeyEvent.KEYCODE_DPAD_LEFT
                rule.runOnUiThread { for (act in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(act, back)) }; settle(1500)
            }
        } finally {
            rule.runOnUiThread { for ((key, was) in were) Store.update(key) { was }; Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark }.id)) } }
        }
        sheetOut("looks-fade")
        assertEquals(emptyList<String>(), wrong)
    }

    private fun paint(f: java.io.File, w: Int, h: Int, draw: (android.graphics.Canvas) -> Unit) {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(android.graphics.Canvas(b))
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        io.github.zahakj.tandem.FileChecks.forget(f.path)
        Images.forget(f)
    }

    /** A solid picture is no logo; a cut-out one saved over it is, at once. */
    @Test fun aLogoSavedOverASolidPictureCounts() {
        SettingsClarityShot.start(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val f = java.io.File(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "solid-logo.png")
        paint(f, 300, 160) { c -> c.drawColor(0xFF203040.toInt()) }
        assertEquals(false, io.github.zahakj.tandem.FileChecks.isCutout(f))
        paint(f, 300, 160) { c -> c.drawCircle(150f, 80f, 70f, android.graphics.Paint().apply { color = -1 }) }
        assertEquals(true, io.github.zahakj.tandem.FileChecks.isCutout(f))
    }

    /** In a place that scrolls sideways a story has no width to fill: it stands on one line. */
    @Test fun aStoryStandsWhereTheWidthIsEndless() {
        size = Size(346, 216)
        SettingsClarityShot.start(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.horizontalScroll(rememberScrollState())) { ClippedStory(LONG, MaterialTheme.typography.bodyMedium, Palette.Text) } } }
        settle(500)
        assertEquals(1, lefts("A small courier").size)
    }

    /** A light look's dark words in the top bar stand on light ground on every home, however dark the art is. */
    @Test fun theTopBarReadsInLightLooks() {
        size = Size(854, 480)
        open()
        val wrong = ArrayList<String>()
        for (theme in Themes.all.filter { !it.dark }.map { it.id }) for ((layout, _) in HomeLayouts) {
            if (layout == "prism") continue // no title there
            go(layout, "en", then = { ScreenRoles.bottomShowing = false; Store.updateSettings { it.copy(look = it.look.copy(theme = theme, homeLayout = layout)) } }) {}
            val word = lefts(Tx.s(io.github.zahakj.tandem.R.string.app_name)).minByOrNull { it.top } ?: run { wrong += "$layout $theme: no title"; null }
            shoot("$theme $layout") { b ->
                if (word == null) return@shoot
                // The ground, not the letters on it: they cover less than half of either place.
                fun ground(l: Int, t: Int, r: Int, d: Int) = (l..r step 4).flatMap { x -> (t..d step 4).map { y -> Contrast.ratio(Palette.Text, androidx.compose.ui.graphics.Color(b.getPixel(x, y))) } }.sorted().let { it[it.size / 2] }
                // Where the page's name stands, beside the title.
                ground(word.right.toInt() + 12, word.top.toInt(), word.right.toInt() + 72, word.bottom.toInt()).let { if (it < Contrast.BODY) wrong += "$layout $theme: $it" }
                if (layout == "stage") lefts("A small courier").first().let { s -> ground(s.left.toInt(), s.top.toInt(), s.right.toInt(), s.bottom.toInt()) }.let { if (it < Contrast.BODY) wrong += "$layout $theme, its story: $it" }
                // The soft pane under the words ends softly: from one column to the next, right of the words, no step to see.
                if (layout == "spotlight") lefts("Kite Works").first().let { s ->
                    val rows = s.top.toInt()..(s.top.toInt() + 200) step 2
                    val columns = (s.right.toInt() + 90 until size.w * 2).map { x -> rows.map { y -> b.getPixel(x, y) }.let { p -> listOf(16, 8, 0).map { c -> p.map { (it shr c) and 0xFF }.average() } } }
                    val step = columns.zipWithNext { p, n -> p.indices.maxOf { kotlin.math.abs(p[it] - n[it]) } }.max()
                    if (step > 2.5) wrong += "$layout $theme, a hard edge beside its words: $step"
                }
            }
        }
        sheetOut("looks-bar")
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark }.id)) } }
        assertEquals(emptyList<String>(), wrong)
    }

    private companion object {
        const val LONG = "A small courier with a big map sets out across floating islands, delivering letters, mending bridges and learning why the wind stopped one summer long ago."
    }
}
