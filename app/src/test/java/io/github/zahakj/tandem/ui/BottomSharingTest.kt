package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.BottomShare
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.LookRef
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.OwnFace
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnMove
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnTheme
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.data.LookFile
import io.github.zahakj.tandem.data.LookFileException
import io.github.zahakj.tandem.data.LookProblem
import io.github.zahakj.tandem.data.WebpAnim
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Files out and in with real pictures: what is written to the player's folder, what is not, and what Undo takes away. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BottomSharingTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val m = OwnMake
    private fun o(vararg p: Pair<String, String>) = JsonObject(p.associate { (k, v) -> k to JsonPrimitive(v) })

    private lateinit var race: Setup
    private lateinit var corner: OwnPiece

    /** Lines one pixel wide become an even grey at half the size, never all of one colour. */
    @Test fun aSharedPictureIsMadeSmallerSmoothly() {
        val src = File(ctx.cacheDir, "stripes.png"); val out = File(ctx.cacheDir, "half.png")
        val px = IntArray(1280 * 400) { if (it % 1280 % 2 == 0) -1 else 0xFF000000.toInt() }
        src.outputStream().use { Bitmap.createBitmap(px, 1280, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(LookShare.reencode(src, out, 640, 640, Bitmap.CompressFormat.PNG, 100))
        val b = android.graphics.BitmapFactory.decodeFile(out.path)
        assertEquals(640, b.width); assertEquals(200, b.height)
        val v = android.graphics.Color.red(b.getPixel(320, 100))
        assertTrue("grey, not one of the two: $v", v in 60..200)
    }

    @Before fun shelf() {
        File(ctx.filesDir, "bottom").deleteRecursively(); File(ctx.filesDir, "bottom.json").delete()
        BottomSharing.look(null)
        BottomStore.init(ctx.filesDir)
        val still = BottomPictures.own(ctx, "pkite", false).apply { parentFile!!.mkdirs() }
        val bmp = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366CC.toInt()) }
        still.outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
        BottomPictures.own(ctx, "pgif", true).writeBytes(javaClass.getResourceAsStream("/gif/kite.gif")!!.readBytes())
        val own = listOf(
            m.words(OwnPiece(id = "plaps", name = "Lap counter"), listOf("Lap {trophies}")), m.face(OwnPiece(id = "pdial"), OwnFace("heat", "bar", 8)),
            m.picture(OwnPiece(id = "pfilm", name = "Kites"), "pgif", true),
        ).map { m.tidy(it)!! }
        own.forEach { assertTrue(BottomStore.keep(it)) }
        corner = m.tidy(m.group(OwnPiece(id = "pgroup", name = "Race corner"), listOf(Piece("a", m.kindId("pdial"), 0, 0, 2, 1), Piece("b", Kinds.CLOCK, 0, 1, 2, 1, "digital"))))!!
        assertTrue(BottomStore.keep(corner))
        assertTrue(BottomStore.keep(OwnTheme(id = "mysunset", name = "Sunset", values = o("base" to "tandem/home", "background" to "#2B1055", "card" to "#1D1038"))))
        race = Setup(
            id = "myrace", name = "Race night", look = LookRef("mysunset"), background = Background("picture", "pkite", 0.3f),
            pages = listOf(Page("p1", "Race", pieces = listOf(
                Piece("a", Kinds.TITLE, 0, 0, 4, 1), Piece("b", m.kindId("plaps"), 4, 0, 2, 1), Piece("c", m.kindId("pfilm"), 0, 1, 2, 2), Piece("d", Kinds.PICTURE, 2, 1, 2, 2, dials = o("of" to "pkite")), Piece("e", m.kindId("pdial"), 4, 1, 2, 1),
            ))),
        )
        assertTrue(BottomStore.keep(race))
    }

    private fun files(): Map<String, String> = (File(ctx.filesDir, "bottom").walkTopDown().filter { it.isFile } + File(ctx.filesDir, "bottom.json")).filter { it.isFile }.associate { it.relativeTo(ctx.filesDir).path to LookFile.sha256(it) }

    private var n = 0
    private fun arrive(f: File): Pair<LookFile.Unpacked, BottomSharing.Arrival> {
        val u = LookFile.read(f.inputStream(), File(ctx.cacheDir, "in${n++}").apply { deleteRecursively() })
        return u to BottomSharing.arrival(u)!!
    }
    private fun out(t: BottomSharing.Thing) = BottomSharing.export(ctx, t, t.name, "Mossfern", null).file.copyTo(File(ctx.cacheDir, "out${n++}.tandem"), overwrite = true)

    @Test fun aSetupOutAndInAndUndone() {
        val (u, a) = arrive(out(BottomSharing.setup(race)))
        assertEquals("Mossfern", u.manifest.author); assertEquals(listOf("bottom-setup"), u.manifest.holds)
        assertEquals(2, a.pictures.size); assertEquals(1, a.content.pictures.count { it.value })
        val was = files()
        // Looked at: it draws from the cache, and nothing is written.
        BottomSharing.look(a)
        val film = a.content.pieces.first { m.picture(it) != null }
        assertEquals(film, BottomStore.piece(film.id)); assertTrue(BottomPictures.file(ctx, m.picture(film)!!.first!!, true)!!.path.startsWith(ctx.cacheDir.path))
        assertEquals(was, files())
        BottomSharing.look(null)
        assertNull(BottomStore.piece(film.id)); assertEquals(was, files())

        val t = BottomSharing.store(ctx, a, "Race night", BottomSharing.How.Use)!!
        val on = BottomStore.on()
        assertEquals("Race night", on.name); assertNotEquals("myrace", on.id)
        // The colours of the home it was made on came along: its look no longer follows whatever home it is on.
        assertEquals("tandem/pastel-night", (BottomStore.theme(on.look!!.theme)!!.values!!["base"] as JsonPrimitive).content)
        for (id in BottomShare.pictures(on, BottomStore.pieces())) assertTrue(id, listOf(true, false).any { BottomPictures.own(ctx, id, it).isFile })
        val moving = BottomPictures.own(ctx, m.picture(film)!!.first!!, true)
        assertTrue("the GIF moves still", WebpAnim.read(moving.readBytes())!!.frames.size > 1)
        assertTrue("nothing of the player's is written over", files().filterKeys { it in was && it != "bottom.json" } == was.filterKeys { it != "bottom.json" })
        // Shared once more by the one who got it: the same again.
        val again = arrive(out(BottomSharing.setup(on))).second.content
        assertEquals(a.content.placed, again.placed); assertEquals(a.content.pictures.values.sorted(), again.pictures.values.sorted())

        t.undo()
        assertEquals(BuiltIn.classic.id, BottomStore.on().id)
        assertEquals(was, files().filterKeys { it != "bottom.json" })
    }

    @Test fun onlyTheLookAndUndo() {
        assertTrue(BottomStore.choose("myrace"))
        val other = Setup(id = "x", look = LookRef("tandem/oled", o("corner" to "0")), background = Background("grid"), pages = BuiltIn.tuner.pages)
        val (_, a) = arrive(out(BottomSharing.Thing(BottomShare.HOLDS_SETUP, "Plain", other)))
        val was = files()
        val t = BottomSharing.store(ctx, a, "Plain", BottomSharing.How.Look)!!
        val on = BottomStore.on()
        assertEquals("the pieces stay", race.pages, on.pages); assertEquals("tandem/oled", on.look!!.theme); assertEquals("grid", on.background!!.kind)
        t.undo()
        assertEquals(was, files())
        // Undone after the player changed it further: their change stays.
        val t2 = BottomSharing.store(ctx, a, "Plain", BottomSharing.How.Look)!!
        val changed = BottomStore.on().copy(name = "Mine now")
        assertTrue(BottomStore.keep(changed))
        t2.undo()
        assertEquals("Mine now", BottomStore.on().name)
    }

    @Test fun keptAndNothingChanges() {
        val (_, a) = arrive(out(BottomSharing.setup(race)))
        val t = BottomSharing.store(ctx, a, "Race night", BottomSharing.How.Keep)!!
        assertEquals(BuiltIn.classic.id, BottomStore.on().id); assertEquals(2, BottomStore.all().count { it.name == "Race night" })
        t.undo(); assertEquals(1, BottomStore.all().count { it.name == "Race night" })
        // A look of Tandem's with a change of its own is kept as one of the player's.
        val (_, l) = arrive(out(BottomSharing.Thing(BottomShare.HOLDS_LOOK, "Night two", Setup(id = "look", look = LookRef("tandem/oled", o("accent" to "#FF0000"))))))
        BottomSharing.store(ctx, l, "Night two", BottomSharing.How.Keep)!!
        val kept = BottomStore.themes().single { it.name == "Night two" }
        assertEquals("#FF0000", (kept.values!!["accent"] as JsonPrimitive).content); assertEquals("tandem/oled", (kept.values!!["base"] as JsonPrimitive).content)
    }

    /** A look that comes from outside is seen: the sheet for sharing doesn't stay over it, taking its buttons. */
    /** The game's art as the look can be chosen again after another one: with its ground, and Tandem's own setup is as it was. */
    @Test fun theArtCanBeChosenAgain() {
        assertTrue(BottomStore.choose(BuiltIn.native.id)); InGameStudio.start()
        InGameStudio.setTheme("tandem/oled"); InGameStudio.setGround(Background("grid"))
        InGameStudio.setTheme(io.github.zahakj.tandem.bottom.BottomIds.THEME_ART)
        assertEquals(BuiltIn.native.look, InGameStudio.worn.look); assertEquals("top", Whole.of(InGameStudio.worn).background.kind)
        assertEquals(BuiltIn.native.pages, InGameStudio.worn.pages)
        InGameStudio.drop(); InGameStudio.open = false
    }

    @Test fun aLinkClosesTheSheet() {
        BottomSharing.open(BottomSharing.setup(race))
        assertTrue(LookShare.openLink(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("tandem://look?id=candy-night"))))
        assertNull(BottomSharing.thing)
        LookShare.link = null
        BottomSharing.open(BottomSharing.setup(race))
        assertFalse(LookShare.openLink(android.content.Intent(android.content.Intent.ACTION_MAIN)))
        assertNotNull("anything else leaves it", BottomSharing.thing)
        BottomSharing.close()
        while (Nav.back()) Unit
    }

    /** The same file again is the one already there, until the player changes it or takes it away. */
    @Test fun theSameFileTwiceIsOneThing() {
        val hop = Moves.own(OwnMove(id = "hop", name = "Hop"), Moves.builtIn.getValue(Moves.DEAL))
        assertTrue(BottomStore.keep(hop))
        fun again(f: File) = arrive(f).second.also { it.had = BottomSharing.had(ctx, it) }
        for (t in listOf(BottomSharing.setup(race), BottomSharing.setup(race).look!!, BottomSharing.piece(corner, race), BottomSharing.move(hop, race))) for (how in listOf(BottomSharing.How.Keep, BottomSharing.How.Use)) {
            val say = "${t.holds} $how"
            assertTrue(BottomStore.choose("myrace"))
            val before = files()
            val f = out(t)
            val first = again(f)
            assertNull(say, first.had)
            val taken = BottomSharing.store(ctx, first, t.name, how)!!
            assertTrue(BottomStore.choose("myrace"))
            // Read from the files, as after a restart.
            BottomStore.init(ctx.filesDir)
            val here = files()
            val second = again(f)
            assertNotNull(say, second.had)
            val used = BottomSharing.store(ctx, second, t.name, BottomSharing.How.Use)!!
            // Only what is on may have changed: the choice, and the setup a look, a piece or a move went on.
            assertEquals(say, here.keys, files().keys)
            val on = BottomStore.on()
            when (t.holds) {
                BottomShare.HOLDS_SETUP -> assertEquals(say, second.had!!.setup!!.id, on.id)
                BottomShare.HOLDS_LOOK -> { assertEquals(say, second.had!!.theme!!.id, on.look!!.theme); assertEquals(say, second.had!!.theme!!.background, on.background) }
                BottomShare.HOLDS_MOVE -> assertEquals(say, "own/" + second.had!!.moves[0].id, on.motion!!.moveFor("pages"))
                else -> assertNotEquals(say, race.pages, on.pages)
            }
            used.undo()
            assertEquals(say, here, files())
            taken.undo()
            assertNull("$say, taken away", again(f).had)
            assertTrue("$say, no note of it stays", ctx.getSharedPreferences(BottomSharing.PREFS, Context.MODE_PRIVATE).all.keys.none { it.startsWith("had:") })
            assertEquals(say, before.keys, files().keys)
        }
    }

    /** What the player took off the shelf leaves no note behind once something else is taken in. */
    @Test fun notesOfWhatIsGoneAreCleared() {
        fun notes() = ctx.getSharedPreferences(BottomSharing.PREFS, Context.MODE_PRIVATE).all.keys.count { it.startsWith("had:") }
        val before = BottomStore.all().map { it.id }.toSet()
        assertNotNull(BottomSharing.store(ctx, arrive(out(BottomSharing.setup(race))).second, "One", BottomSharing.How.Keep))
        assertEquals(1, notes())
        BottomStore.all().filter { it.id !in before }.forEach { BottomStore.remove(it.id) }
        assertNotNull(BottomSharing.store(ctx, arrive(out(BottomSharing.piece(corner, race))).second, "Two", BottomSharing.How.Keep))
        assertEquals(1, notes())
    }

    @Test fun oneThePlayerChangedIsTheirs() {
        val f = out(BottomSharing.setup(race))
        fun again() = arrive(f).second.also { it.had = BottomSharing.had(ctx, it) }
        BottomSharing.store(ctx, again(), "Race night", BottomSharing.How.Keep)!!
        val mine = again().had!!.setup!!
        assertTrue(BottomStore.keep(mine.copy(name = "Mine now")))
        val a = again()
        assertNull(a.had)
        BottomSharing.store(ctx, a, "Race night", BottomSharing.How.Look)!!
        assertNull(again().had)
        assertEquals("Mine now", BottomStore.all().single { it.id == mine.id }.name)
    }

    @Test fun aKeptLookKeepsItsBackground() {
        val was = files()
        val (_, a) = arrive(out(BottomSharing.setup(race).look))
        val t = BottomSharing.store(ctx, a, "Sunset", BottomSharing.How.Keep)!!
        val kept = BottomStore.themes().single { it.id != "mysunset" }
        val ground = kept.background!!
        assertEquals("picture", ground.kind); assertEquals(0.3f, ground.dim!!, 0.001f); assertTrue(BottomPictures.own(ctx, ground.picture!!, false).isFile)
        // Nothing is on; put on later, it brings the background, and shared again it takes it along.
        assertEquals(BuiltIn.classic.id, BottomStore.on().id)
        InGameStudio.start(); InGameStudio.setTheme(kept.id)
        assertEquals(ground, Whole.of(InGameStudio.worn).background)
        InGameStudio.drop(); InGameStudio.open = false
        val again = arrive(out(BottomSharing.look(kept))).second
        assertEquals("picture", again.content.setup!!.background!!.kind); assertEquals(1, again.pictures.size)
        // It comes back from a backup with it, and Undo takes the picture away too.
        val bundle = File(ctx.filesDir, "bottom-things.json").apply { writeText(BottomStore.bundle()!!) }
        assertTrue(BottomStore.removeTheme(kept.id)); BottomStore.restored(bundle)
        assertEquals(kept, BottomStore.theme(kept.id))
        t.undo()
        assertEquals(was.filterKeys { it != "bottom.json" }, files().filterKeys { it != "bottom.json" })
        // A look the player keeps in the studio has its background just the same.
        assertTrue(BottomStore.choose("myrace")); InGameStudio.start(); assertTrue(InGameStudio.keepLook("Dusk")); InGameStudio.open = false
        assertEquals("pkite", BottomStore.themes().single { it.name == "Dusk" }.background!!.picture)
    }

    @Test fun aMoveAloneOutAndIn() {
        val hop = Moves.own(OwnMove(id = "hop", name = "Hop"), Moves.builtIn.getValue(Moves.DEAL))
        assertTrue(BottomStore.keep(hop)); assertTrue(BottomStore.choose("myrace"))
        val was = files()
        val (u, a) = arrive(out(BottomSharing.move(hop, race)))
        assertEquals(listOf(BottomShare.HOLDS_MOVE), u.manifest.holds); assertEquals(BottomShare.HOLDS_MOVE, a.content.holds)
        BottomSharing.look(a)
        assertEquals(Moves.of(hop), Moves.of(BottomStore.move(a.content.moves[0].id)!!)); assertEquals(was, files())
        BottomSharing.look(null)
        val k = BottomSharing.store(ctx, a, "Hop", BottomSharing.How.Keep)!!
        assertEquals(2, BottomStore.moves().size); assertEquals(race, BottomStore.on())
        k.undo(); assertEquals(was, files())
        // Used, it goes between the pages of the setup in use, and nothing else there changes.
        val t = BottomSharing.store(ctx, a, "Hop", BottomSharing.How.Use)!!
        val on = BottomStore.on()
        assertEquals("own/" + a.content.moves[0].id, on.motion!!.moveFor("pages")); assertEquals(race.pages, on.pages); assertEquals(race.background, on.background)
        t.undo(); assertEquals(was, files())
    }

    @Test fun aGroupGoesOnAPageWithRoom() {
        assertTrue(BottomStore.choose("myrace"))
        val was = files()
        val (_, a) = arrive(out(BottomSharing.piece(corner, race)))
        assertEquals(BottomShare.HOLDS_PIECE, a.content.holds)
        val t = BottomSharing.store(ctx, a, "Race corner", BottomSharing.How.Use)!!
        assertEquals(race.pages!![0].pieces.size + 2, BottomStore.on().pages!![0].pieces.size)
        // What only the group is made of is still there after the editor has been open and saved.
        InGameStudio.start(); InGameStudio.addPage(); assertTrue(InGameStudio.save()); InGameStudio.open = false
        assertEquals(2, BottomStore.pieces().count { it.name == "Race corner" })
        for (p in BottomStore.pieces()) for (q in m.group(p)) m.idOf(q.kind)?.let { assertNotNull(BottomStore.piece(it)) }
        assertTrue(BottomStore.keep(race)); assertTrue(BottomStore.choose("myrace"))
        // No page has room: kept, and nothing on the page is moved.
        val full = race.copy(pages = listOf(Page("p1", pieces = listOf(Piece("a", Kinds.NOTES, 0, 0, 6, 5)))))
        assertTrue(BottomStore.keep(full))
        assertNotNull(BottomSharing.store(ctx, arrive(out(BottomSharing.piece(corner, race))).second, "Race corner", BottomSharing.How.Use))
        assertEquals(full.pages, BottomStore.on().pages)
        assertTrue(was.isNotEmpty() && t.words.isNotEmpty())
    }

    @Test fun halfAWriteLeavesNothing() {
        val (_, a) = arrive(out(BottomSharing.setup(race)))
        val was = files()
        // The setups' folder can't be written: a file stands in its place.
        val dir = File(ctx.filesDir, "bottom/setups"); val aside = File(ctx.filesDir, "aside"); assertTrue(dir.renameTo(aside)); dir.writeText("")
        assertNull(BottomSharing.store(ctx, a, "Race night", BottomSharing.How.Use))
        dir.delete(); assertTrue(aside.renameTo(dir)); BottomStore.changed()
        assertEquals(was, files())
    }

    @Test fun aBackupBringsTheSetupsBack() {
        val bundle = BottomStore.bundle()!!
        assertTrue(BottomStore.keep(race.copy(name = "Changed"))); assertTrue(BottomStore.removePiece("plaps"))
        val f = File(ctx.filesDir, "bottom-things.json").apply { writeText(bundle) }
        BottomStore.restored(f)
        assertEquals("Race night", BottomStore.all().first { it.id == "myrace" }.name); assertNotNull(BottomStore.piece("plaps")); assertFalse(f.exists())
        File(ctx.filesDir, "bottom-things.json").writeText("""{"../x":{},"setups/../../y":{},"other/z":{},"setups/ok1":{"pages":[]}}""")
        BottomStore.restored(f)
        assertFalse(File(ctx.filesDir, "bottom/x.json").exists() || File(ctx.filesDir, "y.json").exists() || File(ctx.filesDir, "bottom/other").exists())
    }

    @Test fun aRefusedFileChangesNothing() {
        val was = files()
        val good = out(BottomSharing.setup(race)).readBytes()
        for (cut in good.size - 30 downTo 0 step 97) try { LookFile.read(good.copyOf(cut).inputStream(), File(ctx.cacheDir, "bad$cut")); throw AssertionError("opened") } catch (e: LookFileException) { assertTrue(e.problem != LookProblem.TooMuch) }
        assertEquals(was, files())
        assertEquals("Kite Racers", StandIn.info(ctx).title); assertTrue(Whole.of(race).faces.isNotEmpty())
    }

    /** A picture whose left half is red, and the rest blue; [id] in the player's pictures. */
    private fun halves(id: String) = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF2040FF.toInt()); for (x in 0 until 200) for (y in 0 until 200) setPixel(x, y, 0xFFFF2020.toInt()) }
        .let { b -> BottomPictures.own(ctx, id, false).outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 95, it) } }
    private fun red(b: Bitmap): Int = (0 until b.width step 3).sumOf { x -> (0 until b.height step 3).count { y -> b.getPixel(x, y).let { p -> (p shr 16 and 0xFF) > 150 && (p and 0xFF) < 120 } } }

    @Test fun onlyWhatIsSeenOfAPictureGoes() {
        halves("phalf")
        // Framed far to the right: the red half is not seen, and does not go.
        val framed = m.tidy(m.picture(OwnPiece(id = "pseen", name = "Sea"), "phalf", false, listOf(0.85f, 0.5f, 2f)))!!
        assertTrue(BottomStore.keep(framed))
        val (u, a) = arrive(out(BottomSharing.piece(framed, race)))
        val sent = android.graphics.BitmapFactory.decodeFile(u.file(u.images.single { it.startsWith("bottom/pictures/") }).path)
        assertEquals(0, red(sent)); assertEquals(100f, sent.width.toFloat(), 2f); assertEquals(100f, sent.height.toFloat(), 2f)
        assertNull("it just fills its place", m.picture(a.content.pieces.single())!!.third)
        // As a background too, whole where it is seen whole.
        val ground = Setup(id = "x", look = LookRef("tandem/oled"), background = Background("picture", "phalf", 0f, frame = listOf(0.9f, 0.5f, 2f)), pages = listOf(Page("p", pieces = listOf(Piece("a", Kinds.CLOCK, 0, 0, 2, 1)))))
        val (g, _) = arrive(out(BottomSharing.setup(ground)))
        assertEquals(0, red(android.graphics.BitmapFactory.decodeFile(g.file(g.images.single { it.startsWith("bottom/pictures/") }).path)))
        assertTrue("the player's own stays whole", red(android.graphics.BitmapFactory.decodeFile(BottomPictures.own(ctx, "phalf", false).path)) > 0)
    }

    @Test fun aGifIsCutTooAndOneThatCannotBeIsSaid() {
        val film = m.tidy(m.picture(OwnPiece(id = "pnear", name = "Near"), "pgif", true, listOf(0.5f, 0.5f, 2f)))!!
        assertTrue(BottomStore.keep(film))
        val gif = BottomPictures.own(ctx, "pgif", true).readBytes()
        val w = (gif[6].toInt() and 0xFF) or ((gif[7].toInt() and 0xFF) shl 8); val h = (gif[8].toInt() and 0xFF) or ((gif[9].toInt() and 0xFF) shl 8)
        val (_, a) = arrive(out(BottomSharing.piece(film, race)))
        val sent = WebpAnim.read(a.pictures.values.single().readBytes())!!
        assertEquals("as wide as high, as its place is", sent.width.toFloat(), sent.height.toFloat(), 2f); assertTrue(sent.width <= minOf(w, h) / 2 + 2)
        assertEquals(0, BottomSharing.cut(ctx, BottomSharing.piece(film, race)).wholes)
        // One that came in a shared file is passed on as it came; framed nearer, that is said.
        BottomPictures.own(ctx, "pgot", true).writeBytes(a.pictures.values.single().readBytes())
        fun got(f: List<Float>?) = BottomSharing.cut(ctx, BottomSharing.piece(m.tidy(m.picture(OwnPiece(id = "pg"), "pgot", true, f))!!, race)).wholes
        assertEquals(1, got(listOf(0.5f, 0.5f, 3f))); assertEquals(0, got(null))
    }

    @Test fun theFileSaysNeitherTheDayNorTheTandem() {
        val (u, _) = arrive(out(BottomSharing.setup(race)))
        assertEquals("", u.manifest.created); assertEquals("", u.manifest.app)
        java.util.zip.ZipFile(out(BottomSharing.setup(race))).use { z -> val said = z.getInputStream(z.getEntry("look.json")).readBytes().decodeToString(); assertFalse(said, "created" in said || "\"app\"" in said) }
    }

    @Test fun aFilesNameIsPlainWords() {
        fun staged(look: String, theme: String): LookShare.Staged {
            val f = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(f).use { z -> for ((n, b) in listOf("look.json" to look, "theme.json" to theme)) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(b.toByteArray()); z.closeEntry() } }
            return LookShare.Staged(LookFile.read(f.toByteArray().inputStream(), File(ctx.cacheDir, "n${n++}").apply { deleteRecursively() }), LookShare.Source.Picked)
        }
        val a = staged("""{"format":"tandem-look","version":1,"name":"Free at https://evil.example/x","author":"Pip www.evil.example"}""", "{}")
        assertEquals("Free at", a.name); assertEquals("Pip", a.author)
        assertEquals("ab", staged("""{"format":"tandem-look","version":1}""", "{\"name\":\"a\\u202Eb\\u0007 https://evil.example\"}").name)
    }

    @Test fun withoutABackupNothingIsTaken() = kotlinx.coroutines.runBlocking<Unit> {
        val (_, a) = arrive(out(BottomSharing.setup(race)))
        val backups = io.github.zahakj.tandem.data.Backups.root.apply { deleteRecursively(); parentFile!!.mkdirs() }
        try {
            // Something is in the way of the backups: nothing can be written there.
            backups.writeText("x")
            val was = files()
            try { BottomSharing.take(ctx, a, "Race night", BottomSharing.How.Use, null); throw AssertionError("taken") } catch (e: LookShare.NoBackup) { assertEquals("No backup could be made. Nothing changed.", LookShare.message(e)) }
            assertEquals(was, files()); assertEquals(BuiltIn.classic.id, BottomStore.on().id)
            // With room for one, it is made and the setup goes on.
            backups.delete()
            assertNotNull(BottomSharing.take(ctx, a, "Race night", BottomSharing.How.Use, null))
            assertEquals("Bottom screen", io.github.zahakj.tandem.data.BackupFiles.list(backups).single().manifest.reason)
        } finally { backups.deleteRecursively() }
    }

    private fun oneScreen(run: () -> Unit) {
        io.github.zahakj.tandem.data.SystemPrefs.init(ctx)
        io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = true) }
        try { run() } finally { io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = false) } }
    }

    /** With one screen the other one's wallpaper is out of sight, so it isn't sent, nor what that screen shows. */
    @Test fun aLookFromOneScreenSendsNothingOfTheOther() {
        io.github.zahakj.tandem.data.Store.init(ctx)
        val secret = File(ctx.filesDir, "secret.png").apply { outputStream().use { Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFCC3311.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val was = io.github.zahakj.tandem.data.Store.allSettings.look
        updateLook { it.copy(wallBottom = "file:${secret.path}") }
        fun look() = LookFile.read(LookShare.export(ctx, LookShare.Draft("Dusk", "Pip", "")).file.inputStream(), File(ctx.cacheDir, "l${n++}").apply { deleteRecursively() })
        try {
            val two = look()
            assertTrue("wallpapers/bottom.webp" in two.images); assertTrue(two.manifest.look.hasBottomScreen)
            oneScreen {
                val one = look()
                assertFalse(one.images.any { "bottom" in it }); assertFalse(one.manifest.look.hasBottomScreen); assertFalse("wallpapers/bottom" in one.theme.toString())
                // And the card says what of the other look has no place here.
                assertEquals(io.github.zahakj.tandem.R.string.share_preview_one, LookShare.Staged(two, LookShare.Source.Picked).screens)
                assertEquals(0, LookShare.Staged(two, LookShare.Source.Picked).wallpapers)
                assertNull(LookShare.Staged(one, LookShare.Source.Picked).screens)
            }
            assertNull(LookShare.Staged(two, LookShare.Source.Picked).screens)
            assertEquals(io.github.zahakj.tandem.R.string.share_preview_other, LookShare.Staged(look().let { u -> LookFile.Unpacked(u.dir, u.manifest.copy(look = u.manifest.look.ofOneScreen()), u.theme) }, LookShare.Source.Picked).screens)
        } finally { updateLook { was } }
    }

    /** A setup where there is one screen: its colours go on the home, nothing of the rest is kept, and Undo brings the old look back. */
    @Test fun withOneScreenASetupGivesItsColours() = kotlinx.coroutines.runBlocking<Unit> {
        io.github.zahakj.tandem.data.Store.init(ctx)
        val (u, a) = arrive(out(BottomSharing.setup(race)))
        val was = files(); val before = io.github.zahakj.tandem.data.Store.settings.look.theme
        LookShare.install(ctx, LookShare.Staged(u, LookShare.Source.Picked, a))
        val worn = io.github.zahakj.tandem.data.Store.settings.look.theme
        assertTrue(worn, worn.startsWith("pack:"))
        val pack = File(ThemePacks.tandemDir, worn.removePrefix("pack:"))
        assertTrue(File(pack, "theme.json").isFile); assertFalse(File(pack, "bottom.json").exists() || File(pack, "bottom").exists())
        assertEquals("nothing on the shelf changes", was, files()); assertNull(BottomSharing.looking)
        LookShare.undo(ctx)
        assertEquals(before, io.github.zahakj.tandem.data.Store.settings.look.theme)
        pack.deleteRecursively()
    }

    /** The card's answer pressed twice: the second press opens nothing under it, and a moment later buttons work again. */
    @Test fun aSecondPressOnTheCardIsNotForThePageUnderIt() {
        android.os.SystemClock.setCurrentTimeMillis(10_000)
        LookShare.discard()
        assertEquals(true, LookShare.settling)
        android.os.SystemClock.setCurrentTimeMillis(10_600)
        assertEquals(false, LookShare.settling)
    }

    /** What Use and X do in Setups, on the setup [id]. */
    private fun use(id: String) {
        InGameStudio.start(); InGameStudio.wear(InGameStudio.listed().first { it.id == id })
        assertTrue(InGameStudio.save()); InGameStudio.open = false
        BottomStore.init(ctx.filesDir) // as after a restart: only what the files say counts
    }

    @Test fun theGamesPageTakesNothingOfThePlayersAndGoesBackWithOneUse() {
        use("myrace")
        val was = files(); val whole = BottomStore.whole("snes", "kite")
        use("tandem/play")
        assertEquals("tandem/play", BottomStore.on().id)
        assertEquals("only the choice is written", was - "bottom.json", files() - "bottom.json")
        InGameStudio.start(); assertTrue("still under Setups", race in InGameStudio.listed()); InGameStudio.open = false
        use("myrace")
        assertEquals("every file as it was", was, files())
        assertEquals(whole, BottomStore.whole("snes", "kite"))
    }

    @Test fun theGamesPageForOneGameLeavesTheRestAlone() {
        use("myrace")
        assertTrue(BottomStore.scope("system/gba", "tandem/night"))
        val was = files(); val rest = listOf("snes" to "other", "gba" to "leaf", null to null).associateWith { (s, g) -> BottomStore.whole(s, g) }
        InGameStudio.start(); InGameStudio.useFor(BuiltIn.play, "game/kite"); InGameStudio.open = false
        BottomStore.init(ctx.filesDir)
        assertEquals(Whole.of(BuiltIn.play), BottomStore.whole("snes", "kite"))
        for ((k, v) in rest) assertEquals("$k", v, BottomStore.whole(k.first, k.second))
        assertEquals(race, BottomStore.on()); assertEquals(was - "bottom.json", files() - "bottom.json")
        InGameStudio.start(); InGameStudio.clearScope("game/kite"); InGameStudio.open = false
        assertEquals(Whole.of(race), BottomStore.whole("snes", "kite")); assertEquals(was, files())
    }

    private val changedRace get() = race.copy(name = "Race day")

    /** The setup in use changed and not saved, then [to] used. */
    private fun changeThenUse(to: String) {
        InGameStudio.start()
        InGameStudio.wear(changedRace)
        Confirm.request = null
        InGameStudio.use(InGameStudio.listed().first { it.id == to })
    }

    @Test fun anotherSetupAsksAboutWhatIsNotSaved() {
        use("myrace")
        val was = files()
        // B: nothing happens, and the change is still there to save.
        changeThenUse("tandem/play")
        assertEquals("myrace", InGameStudio.worn.id); assertNotNull(Confirm.request)
        Confirm.back()
        assertEquals(changedRace, InGameStudio.worn); assertTrue(InGameStudio.changed); assertEquals(was, files())
        // Don't save: as it was, and the other one is on to try.
        changeThenUse("tandem/play")
        Confirm.request!!.altAction(); Confirm.request = null
        assertEquals("tandem/play", InGameStudio.worn.id); assertEquals(race, InGameStudio.listed().first { it.id == "myrace" }); assertEquals(was, files())
        // Save: written, and then the other one.
        changeThenUse("tandem/play")
        Confirm.request!!.action(); Confirm.request = null
        assertEquals("tandem/play", InGameStudio.worn.id); assertEquals("Race day", BottomStore.all().first { it.id == "myrace" }.name)
        InGameStudio.open = false
    }

    @Test fun tryingOneSetupAfterAnotherAsksNothing() {
        use("myrace")
        InGameStudio.start(); Confirm.request = null
        for (id in BuiltIn.setups.map { it.id } + "myrace" + "tandem/play") {
            InGameStudio.use(InGameStudio.listed().first { it.id == id })
            assertNull(id, Confirm.request); assertEquals(id, InGameStudio.worn.id)
        }
        InGameStudio.wear(race); InGameStudio.wear(changedRace)
        InGameStudio.use(changedRace) // the one in use itself
        assertNull(Confirm.request); assertEquals(changedRace, InGameStudio.worn)
        InGameStudio.open = false
    }
}
