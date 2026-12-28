package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.bottom.BottomGrid
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.OwnKinds
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnSeg
import io.github.zahakj.tandem.bottom.Whole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Making a piece of one's own in the In game editor (ui/OwnPieceMaker.kt): what the editor keeps, drops and writes,
 * and its two views in seven languages with no word cut. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class OwnMakerShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val studio = InGameStudio

    private fun fresh(base: io.github.zahakj.tandem.bottom.Setup = BuiltIn.tuner) {
        org.robolectric.Shadows.shadowOf(rule.activity.getSystemService(android.os.BatteryManager::class.java)).setIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY, 76)
        BottomStore.init(File(rule.activity.cacheDir, "maker" + System.nanoTime()).apply { mkdirs() })
        assertTrue(BottomStore.put(base))
        studio.start()
        // A page with room: Tandem's own are full, and a new one starts with a little on it.
        assertTrue(studio.addPage())
        assertTrue(studio.page.pieces.isNotEmpty())
        for (p in studio.page.pieces) studio.remove(p.id)
        assertTrue(studio.save())
    }

    private fun own(id: String) = Whole.of(studio.worn).pages.flatMap { it.pieces }.first { it.id == id }.let { OwnMake.idOf(it.kind)!! }

    @Test fun aPieceIsADraftUntilSaved() {
        fresh()
        assertFalse(studio.changed)
        val before = studio.page.pieces.size
        assertTrue(studio.make("words"))
        val id = studio.making!!
        assertEquals(before + 1, studio.page.pieces.size)
        assertEquals("edit", studio.maker)
        assertTrue(studio.changed)
        assertTrue("nothing is written while it is a draft", BottomStore.pieces().isEmpty())
        // Its words change at once, within the limits.
        studio.editOwn { o -> OwnMake.words(o, listOf(OwnMake.line(listOf(OwnSeg.Words("Lap "), OwnSeg.Value("trophies"))), "x".repeat(90))) }
        val lines = OwnMake.lines(studio.madeOwn!!)
        assertEquals("Lap {trophies}", lines[0])
        assertTrue(lines[1].length <= OwnMake.LETTERS)
        // Dropped: the piece and its draft are gone.
        studio.drop()
        studio.pageAt = studio.pages.size - 1
        assertEquals(before, studio.page.pieces.size)
        assertTrue(BottomStore.drafts.isEmpty())
        assertFalse(studio.changed)
        assertNull(studio.maker)

        // Made again and saved without a name: written, because the page uses it; not on the shelf.
        assertTrue(studio.make("bar"))
        val placed = studio.making!!
        assertEquals("bar", OwnMake.face(studio.madeOwn!!)!!.face)
        studio.closeMaker()
        assertTrue(studio.save())
        val kept = own(placed)
        assertNotNull(BottomStore.piece(kept))
        assertTrue(studio.ownOffers().isEmpty())
        assertFalse(studio.changed)
        // Taken off the page and saved: nothing uses it and it has no name, so its file goes.
        studio.remove(placed)
        assertTrue(studio.save())
        assertNull(BottomStore.piece(kept))

        // Named, it stays on the shelf after it leaves the page, and can be placed again.
        assertTrue(studio.make("dial"))
        val dial = studio.making!!
        studio.keepOwnAs("  Heat dial  ")
        studio.closeMaker()
        assertTrue(studio.save())
        studio.remove(dial)
        assertTrue(studio.save())
        val offers = studio.ownOffers()
        assertEquals(1, offers.size)
        assertEquals("Heat dial", studio.offerName(offers[0]))
        assertNotNull(studio.addOwn(offers[0]))
        studio.deleteOwn(OwnMake.idOf(offers[0].kind)!!)
        assertTrue(studio.ownOffers().isEmpty())
        assertTrue(id.isNotEmpty())
    }

    @Test fun stickersAndGroups() {
        // Four pieces on the first page: two to group, two left loose.
        fresh(BuiltIn.cosy)
        studio.pageAt = 0
        val before = studio.page.pieces.size
        repeat(BottomGrid.MAX_STICKERS) { assertTrue("sticker $it", studio.make("sticker")) }
        assertFalse("a page holds twelve", studio.make("sticker"))
        assertEquals(before + BottomGrid.MAX_STICKERS, studio.page.pieces.size)
        studio.editSticker { it.copy(shape = "moon", colour = "sky", turn = 45) }
        assertEquals("moon", OwnMake.sticker(studio.madePiece!!).shape)
        assertEquals(45, OwnMake.sticker(studio.madePiece!!).turn)
        assertTrue(studio.makes(studio.madePiece!!))
        studio.closeMaker()
        // Two pieces grouped, kept under a name, and placed again as one on a new page.
        val two = studio.page.pieces.filter { it.kind != Kinds.STICKER }.take(2)
        for (p in two) studio.group(p.id)
        val tags = studio.page.pieces.filter { it.id in two.map { t -> t.id } }.map { it.group }
        assertNotNull(tags[0]); assertEquals(tags[0], tags[1])
        assertTrue(studio.keepGroup(two[0].id, "Race corner"))
        assertFalse(studio.keepGroup(two[0].id, "  "))
        val offer = studio.ownOffers().single()
        assertEquals("Race corner", studio.offerName(offer))
        assertEquals(OwnKinds.GROUP, OwnMake.kind(BottomStore.piece(OwnMake.idOf(offer.kind)!!)!!))
        studio.pageAt = studio.pages.size - 1
        val first = studio.addOwn(offer)
        assertNotNull(first)
        val placed = studio.page.pieces.filter { it.group == first!!.group }
        assertEquals(2, placed.size)
        assertEquals(two.map { it.kind }.sorted(), placed.map { it.kind }.sorted())
        // The same by ticking on the page: fewer than two makes nothing, two make a group.
        studio.pageAt = 0
        assertTrue(studio.startTicking())
        val loose = studio.page.pieces.filter { it.kind != Kinds.STICKER && it.group == null }.take(2)
        studio.tick(loose[0].id)
        assertNull(studio.makeGroup())
        studio.tick(loose[1].id); studio.tick(loose[1].id); studio.tick(loose[1].id)
        assertEquals(2, studio.ticking!!.size)
        assertNotNull(studio.makeGroup())
        assertNull(studio.ticking)
        val made = studio.page.pieces.filter { it.id in loose.map { l -> l.id } }.map { it.group }
        assertNotNull(made[0]); assertEquals(made[0], made[1]); assertFalse(made[0] == tags[0])
        studio.pageAt = studio.pages.size - 1
        // Leaving the group: the piece is alone again.
        studio.group(placed[0].id)
        assertNull(studio.page.pieces.first { it.id == placed[0].id }.group)
        studio.drop()
    }

    @Test fun wordsByTheirParts() {
        fresh()
        assertTrue(studio.make("words"))
        studio.editOwn { o -> OwnMake.words(o, listOf("Lap {trophies} of {game}", "{run}")) }
        // Y on the first part of the first line: only that part goes.
        FocusMemory.remember(InGameStudio.ROUTE, "line:0:part:0")
        assertTrue(makerRemove())
        assertEquals(listOf("{trophies} of {game}", "{run}"), OwnMake.lines(studio.madeOwn!!))
        FocusMemory.remember(InGameStudio.ROUTE, "line:0:gap:0")
        assertFalse("a gap holds nothing to take away", makerRemove())
        // The size by L2 and R2, stopping at the ends.
        assertTrue(studio.sizeStep(1)); assertFalse(studio.sizeStep(1)); assertEquals(2, OwnMake.size(studio.madeOwn!!))
        assertTrue(studio.sizeStep(-1)); assertTrue(studio.sizeStep(-1)); assertFalse(studio.sizeStep(-1))
        // Every part taken away: the piece stays, with nothing in it.
        FocusMemory.remember(InGameStudio.ROUTE, "line:1:part:0"); assertTrue(makerRemove())
        repeat(3) { FocusMemory.remember(InGameStudio.ROUTE, "line:0:part:0"); makerRemove() }
        assertTrue(OwnMake.lines(studio.madeOwn!!).isEmpty())
        assertNotNull(studio.madePiece)
        studio.drop()
    }

    @Test fun aKeptPieceIsRenamedAndCopied() {
        fresh()
        assertTrue(studio.make("dial"))
        val placed = studio.making!!
        studio.keepOwnAs("Heat dial")
        studio.closeMaker()
        assertTrue(studio.save())
        val kept = own(placed)
        studio.renameOwn(kept, "  Warm dial ")
        assertEquals("Warm dial", studio.offerName(studio.ownOffers().single()))
        studio.renameOwn(kept, "   ")
        assertEquals("Warm dial", studio.offerName(studio.ownOffers().single()))
        // Only here: the placed piece becomes a copy without a name; the kept one is as it was.
        studio.copyHere(placed)
        val copy = own(placed)
        assertFalse(copy == kept)
        assertNull(BottomStore.piece(copy)!!.name)
        assertEquals(1, studio.ownOffers().size)
        assertTrue(studio.save())
        assertNotNull(BottomStore.piece(kept)); assertNotNull(BottomStore.piece(copy))
        // Pages keep one name whatever is on them, and no two read the same.
        val names = faceNames(Whole.of(studio.worn).faces)
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.none { it == "Dial" || it == "Warm dial" })
    }

    /** The kinds, and the editor of each kind, in seven languages: no word cut or ended with dots. */
    @Test fun views() {
        val cut = mutableListOf<String>()
        val scene = androidx.compose.runtime.mutableStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.runtime.key(scene.value) {
                CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                    TandemTheme {
                        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(960.dp, 440.dp).background(androidx.compose.ui.graphics.Color(0xFF14161F))) {
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) { MakerView("ingame") }
                        }
                    }
                }
            }
        }
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (what in listOf("kinds", "words", "dial", "bar", "sticker", "picture", "gone", "deleted")) {
            Lang.choose(tag)
            fresh()
            if (what == "kinds") studio.openMaker() else if (what == "gone") {
                // A picture whose file is gone and a dial that has no reading here: each says so as itself.
                assertTrue(studio.make("picture")); studio.editOwn { o -> OwnMake.picture(o, "nofile", false) }; studio.closeMaker()
                assertTrue(studio.make("dial")); studio.editOwn { o -> OwnMake.face(o, OwnMake.face(o)!!.copy(value = "fan")) }
            } else if (what == "deleted") {
                // A kept bar on a saved page is deleted from the shelf: the page stays, and its place says so.
                assertTrue(studio.make("bar")); studio.keepOwnAs("Cells"); val placed = studio.making!!; studio.closeMaker()
                assertTrue(studio.save())
                studio.deleteOwn(own(placed))
                assertTrue(studio.make("sticker"))
            } else assertTrue(studio.make(what))
            if (what == "words") studio.editOwn { o -> OwnMake.words(o, listOf("{game}", "Lap {trophies}", "{date} {time}")) }
            if (what == "dial") studio.editOwn { o -> OwnMake.face(o, OwnMake.face(o)!!.copy(warnAt = 20, warnBelow = true)) }
            scene.value++
            repeat(6) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            // No id reaches the screen, and an own piece with nothing to show is never drawn as another piece.
            val ids = (BottomStore.drafts.keys + Whole.of(studio.worn).pages.flatMap { p -> listOf(p.id) + p.pieces.map { it.id } }).filter { it.length >= 5 }
            val empties = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("own-empty"), useUnmergedTree = true).fetchSemanticsNodes().size
            if (what == "picture" && empties != 1) cut += "$tag picture: an empty picture must show its own empty state ($empties)"
            if (what == "gone" && empties != 2) cut += "$tag gone: a missing file and a missing reading must each show their own empty state ($empties)"
            var said = false
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
                val out = mutableListOf<TextLayoutResult>()
                n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
                val r = out.firstOrNull() ?: continue
                val text = r.layoutInput.text.text
                if (text == io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.bottom_own_gone)) said = true
                if (ids.any { it in text }) cut += "$tag $what: an id on the screen: $text"
                if ((what == "picture" || what == "gone") && "42 min" in text) cut += "$tag $what: drawn as another piece: $text"
                // The page's own pieces are checked where they are drawn whole (BottomSetupsShot).
                var inPage = false; var up = n.parent
                while (up != null) { if (up.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag) && up.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag] == "piece") inPage = true; up = up.parent }
                if (inPage) continue
                if ((0 until r.lineCount).any { r.isLineEllipsized(it) } || r.size.width == 0 || r.size.height == 0 || r.multiParagraph.height > r.size.height * 1.35f) cut += "$tag $what: $text"
            }
            if (what == "deleted" && !said) cut += "$tag deleted: the place of a deleted piece must say so"
            if (tag == "en" || tag == "ar") {
                val all = SettingsClarityShot.picture(rule.activity)
                val bmp = Bitmap.createBitmap(all, if (tag == "ar") all.width - 1920 else 0, 0, 1920, 880)
                File(dir, "maker-$what-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            studio.drop()
        }
        assertEquals("words cut in the maker", "", cut.distinct().joinToString(" | "))
    }
}
