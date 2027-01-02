package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The words on One Row's banner are whole at any height, in any language and at any size: a logo or a name makes room for the line under it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class BannerWordsShot : BannerHome() {
    @After fun tidy() = Lang.choose("en")

    private fun item(g: Game) = SystemColors.of(g.platform.id).let { c -> GridItem("g:${g.key}", TileKind.Game, g.title, "", "", c, TileArt.Monogram(g.title, c), listOf(g), Selected.GameItem(g), true, {}, game = g) }

    /** One with a logo, one with its name in letters, one with a long name. */
    private fun games(): List<Game> {
        val all = Libraries.all.orEmpty().flatMap { it.games }
        val logo = all.first { it.meta.logo != null }
        val short = all.filter { it.meta.logo != null }[1]
        val long = all.filter { it.meta.logo != null }[2].let { Game(it.platform, File(it.file.parentFile, "Lighthouse.bin"), "The Lighthouse Keeper's Long Way Home to Storm Island", null) }
        Libraries.all = Libraries.all.orEmpty().map { l -> if (l.platform.id == long.platform.id) PlatformLibrary(l.platform, l.games + long, l.art) else l }
        val day = System.currentTimeMillis() - 6 * 86_400_000L
        Store.updateAll(mapOf(
            logo.key to { m: GameMeta -> m.copy(lastPlayed = day, playSeconds = 4000) },
            short.key to { m: GameMeta -> m.copy(logo = null, lastPlayed = day, playSeconds = 4000) },
            long.key to { m: GameMeta -> m.copy(logo = null, hero = short.meta.hero, lastPlayed = day, playSeconds = 4000) },
        ))
        return Libraries.all.orEmpty().flatMap { it.games }.let { now -> listOf(logo, short, long).map { g -> now.first { it.key == g.key } } }
    }

    private fun wrong(what: String): List<String> = rule.onAllNodes(SemanticsMatcher("text") { SemanticsActions.GetTextLayoutResult in it.config }, useUnmergedTree = true)
        .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.mapNotNull { n ->
            val seen = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: return@mapNotNull null
            val needs = seen.multiParagraph.height
            val has = minOf(n.size.height.toFloat(), n.boundsInRoot.height)
            if (has < needs - 1.5f) "$what \"${seen.layoutInput.text}\": ${has.toInt()} of ${needs.toInt()} px" else null
        }

    private val heights = listOf(64, 72, 90, 120)

    @Test fun wholeWords() {
        open()
        val items = games().map(::item)
        val wrong = ArrayList<String>()
        for (lang in listOf("ar", "en", "fr", "ja")) for (size in listOf(1f, 1.3f)) {
            font = size
            rule.runOnUiThread {
                Lang.choose(lang)
                shown.value = {
                    Column(Modifier.fillMaxSize().background(Palette.Night).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (h in heights) Row { for (i in items) Box(Modifier.width(440.dp)) { RowBanner(i, h.dp, OneRow.MARQUEE, named = false, here = true) } }
                    }
                }
            }
            settle(2500)
            wrong += wrong("$lang $size")
            save("words-$lang-$size", shot())
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** Names of every length, as they follow each other along a row. */
    private val names = listOf("Okami", "Thunder Pass", "Midnight Harbour", "Lantern Bay Stories", "Comet Courier Express", "The Lighthouse Keeper", "Puddle Hop and the Sea", "Meadow Makers: Autumn Fair", "The Lighthouse Keeper's Long Way Home to Storm Island")

    /** Low banners of neighbours along a row: on one line a name ends in dots only in the smallest letters, so a longer one is never larger than its neighbours. With large text the line under it is whole and never larger than any name. */
    @Test fun namesAlongARow() {
        open()
        val one = Libraries.all.orEmpty().flatMap { it.games }.first { it.meta.hero != null || it.meta.logo != null }
        val made = names.mapIndexed { i, n -> Game(one.platform, File(one.file.parentFile, "Name$i.bin"), n, null) }
        Libraries.all = Libraries.all.orEmpty().map { l -> if (l.platform.id == one.platform.id) PlatformLibrary(l.platform, l.games + made, l.art) else l }
        val day = System.currentTimeMillis() - 6 * 86_400_000L
        Store.updateAll(made.associate { it.key to { m: GameMeta -> m.copy(logo = null, hero = one.meta.hero, lastPlayed = day, playSeconds = 4000) } })
        val items = made.map { g -> item(Libraries.byKey(g.key)!!) }
        val dots = ArrayList<String>()
        for ((h, size) in listOf(64 to 1f, 72 to 1f, 72 to 1.3f, 90 to 1f, 90 to 1.3f, 120 to 1f, 120 to 1.3f)) {
            var least = Float.MAX_VALUE
            var line = 0f
            font = size
            rule.runOnUiThread {
                shown.value = {
                    Column(Modifier.fillMaxSize().background(Palette.Night).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (line in items.chunked(3)) Row { for (i in line) Box(Modifier.width(440.dp)) { RowBanner(i, h.dp, OneRow.MARQUEE, named = false, here = true) } }
                    }
                }
            }
            settle(2500)
            save("names-$h-$size", shot())
            rule.onAllNodes(SemanticsMatcher("name") { SemanticsActions.GetTextLayoutResult in it.config }, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.forEach { n ->
                val seen = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: return@forEach
                val name = seen.layoutInput.text.text
                val sp = seen.layoutInput.style.fontSize.value
                val px = with(seen.layoutInput.density) { seen.layoutInput.style.fontSize.toPx() }
                val cut = (0 until seen.lineCount).any(seen::isLineEllipsized)
                if (name !in names) {
                    line = maxOf(line, px)
                    if (cut) dots += "$h dp, text $size: $name"
                    return@forEach
                }
                least = minOf(least, px)
                if (cut && seen.lineCount == 1 && sp > 12f) dots += "$h dp, text $size, $sp sp: $name"
            }
            if (size > 1f && line > least) dots += "$h dp, text $size: the line is $line px, a name $least px"
            wrong("$h $size").let { if (it.isNotEmpty()) dots += it }
        }
        assertEquals(emptyList<String>(), dots)
    }

    /** The home itself with large Arabic words, on two screens and on one. */
    @Test fun homeArabicLarge() {
        open()
        font = 1.3f
        rule.runOnUiThread { Lang.choose("ar") }
        settle(3000)
        for (k in listOf("continue", "favorites")) { go(widget(k)); save("words-home-$k", shot()) }
        rule.runOnUiThread { one = true }; settle(2500)
        go(widget("continue")); save("words-home-one", shot())
    }
}
