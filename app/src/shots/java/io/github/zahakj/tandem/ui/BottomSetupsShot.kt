package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.monitor.Power
import io.github.zahakj.tandem.monitor.ReadoutHold
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.Verdicts
import io.github.zahakj.tandem.monitor.ZoneKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/**
 * Tandem's six bottom setups (bottom/Bottom.kt, ui/BottomSquares.kt) as a game would show them: with everything to
 * show (frames, trophies, notes, a week of play) and with nothing but what every device gives, in English and Arabic
 * on the Thor's bottom screen (1240×1080 px), and filled on a 4:3, a 16:9 and a square one. A made-up game and
 * made-up numbers. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class BottomSetupsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val mb = 1024L * 1024
    private val scene = androidx.compose.runtime.mutableStateOf<@androidx.compose.runtime.Composable () -> Unit>({})
    private var set = false
    private val at1742: Long = Calendar.getInstance().apply { set(2026, 10, 28, 17, 42, 0) }.timeInMillis

    /** A made-up cover (a pond at dusk with lily pads), written once as a file like Tandem's art. */
    private val cover: String by lazy {
        val b = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        fun paint(color: Long) = android.graphics.Paint().apply { this.color = color.toInt(); isAntiAlias = true }
        c.drawRect(0f, 0f, 640f, 290f, android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 290f, 0xFF35518F.toInt(), 0xFFF2B48A.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        c.drawCircle(470f, 150f, 54f, paint(0xFFFFE08A))
        c.drawOval(android.graphics.RectF(-80f, 230f, 300f, 330f), paint(0xFF3D7A63))
        c.drawOval(android.graphics.RectF(330f, 240f, 760f, 330f), paint(0xFF336B58))
        c.drawRect(0f, 280f, 640f, 480f, paint(0xFF2C6F73))
        for ((x, y, r) in listOf(Triple(170f, 380f, 62f), Triple(430f, 420f, 48f), Triple(520f, 335f, 30f), Triple(300f, 320f, 24f))) {
            c.drawOval(android.graphics.RectF(x - r, y - r * 0.5f, x + r, y + r * 0.5f), paint(0xFF8FD18A))
            c.drawArc(android.graphics.RectF(x - r, y - r * 0.5f, x + r, y + r * 0.5f), -20f, 36f, true, paint(0xFF2C6F73))
        }
        val file = File(dir, "bottom-cover-made-up.png")
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.path
    }

    /** With everything: the screen art and a box of its own. Bare: the one picture a game always has. */
    private fun info(filled: Boolean) = CompanionInfo("switch/puddle-hop.nsp", "Puddle Hop: Lily Pad Rally", "Switch", "switch", cover, if (filled) box else cover, null, "tandem", "dev.example.game", at1742 - 2_530_000)

    /** The made-up game's box: the frog on its pad. */
    private val box: String by lazy {
        val b = Bitmap.createBitmap(360, 480, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        fun paint(color: Long) = android.graphics.Paint().apply { this.color = color.toInt(); isAntiAlias = true }
        c.drawRect(0f, 0f, 360f, 480f, android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 480f, 0xFF2C6F73.toInt(), 0xFF173E4A.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        c.drawOval(android.graphics.RectF(40f, 250f, 320f, 400f), paint(0xFF8FD18A))
        c.drawOval(android.graphics.RectF(110f, 190f, 250f, 300f), paint(0xFF63C46A))
        for (ex in listOf(140f, 220f)) { c.drawCircle(ex, 195f, 26f, paint(0xFF63C46A)); c.drawCircle(ex, 192f, 15f, paint(0xFFFFFFFF)); c.drawCircle(ex + 2f, 195f, 7f, paint(0xFF1E2A4A)) }
        c.drawCircle(120f, 80f, 34f, paint(0xFFFFE08A))
        val file = File(dir, "bottom-box-made-up.png")
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.path
    }

    private fun playing(): Snapshot {
        val ms = FloatArray(120) { if (it % 23 == 7) 33.333f else 16.6667f + (it % 5) * 0.25f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val cores = List(8) { CoreNow(it, if (it == 7) 0.71f else 0.3f, 2_016_000, null, 2_496_000) }
        val v = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 41, gpuMhz = 615, gpuMaxMhz = 719, cores = cores))
        return Snapshot(
            at = at1742, access = true, pkg = "dev.example.game", frames = stats, low1 = 41f, graph = ms, refreshHz = 60f,
            gpuBusy = 41, gpuMhz = 615, gpuMaxMhz = 719, cores = cores, temps = mapOf(ZoneKind.Cpu to 53f, ZoneKind.Gpu to 51f),
            power = Power(2.6f, false), battery = 84, mem = MemInfo(11_800 * mb, 6_200 * mb, 900 * mb), fanPct = 28, verdict = v,
        )
    }

    /** What a device without Device access gives: no frames, the rest as read; on the charger. */
    private fun noAccess() = playing().copy(access = false, frames = null, graph = FloatArray(0), low1 = null, fanPct = null, power = Power(19.6f, true), verdict = Verdicts.judge(VerdictIn(false, null)))

    private fun trophies() = RetroAchievements.Progress(
        1, "Puddle Hop", 24, 9, false,
        listOf("First splash" to "Cross the pond once", "Dry feet" to "Finish a rally without falling in", "Frog chorus" to "Find all six singers", "Night bloom" to "Open the moon lily", "Rally champion" to "Win the last cup", "Reed runner" to "Finish rally 4 under a minute", "Heron's friend" to "Bring back the blue key")
            .mapIndexed { i, (a, b) -> RetroAchievements.Achievement(a, b, 5, "", false, false, i) },
    )

    private val notes = listOf("- [x] Blue key from the heron", "- [ ] Third lily pad shortcut", "- [ ] Ask the turtle about the cup", "Rally 4: stay left after the reeds")
    private val week = longArrayOf(2_400, 5_400, 7_800, 1_500, 4_200, 6_900, 1_800)
    private val past = List(60) { i -> (30f + 18f * kotlin.math.sin(i / 6.0).toFloat() + (i % 4)) to (44f + i * 0.14f) }

    private fun shoot(setup: Setup, tag: String, filled: Boolean, name: String, w: Int = 1240, h: Int = 1080, density: Float = 369f / 160f, cut: MutableList<String>? = null) {
        Lang.choose(tag)
        val whole = Whole.of(setup)
        val page = whole.faces[0]
        val snap = if (filled) playing() else noAccess()
        val readout = if (filled) ReadoutHold().next(snap, true) else null
        val levels = CompanionLevels().apply { bright = 11; shown = 11; volume = 9; maxVolume = 15; wifi = true }
        val chips = if (filled) listOf(ChipLook(0, Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_refresh), Tx.s(io.github.zahakj.tandem.R.string.monitor_hz, 60)), ChipLook(1, Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_perf), Tx.s(io.github.zahakj.tandem.R.string.play_perf_standard)), ChipLook(2, Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_fan), Tx.s(io.github.zahakj.tandem.R.string.play_perf_fan_smart))) else emptyList()
        rule.mainClock.autoAdvance = false
        // One composition for every picture of a test: the scene in it changes.
        scene.value = {
            CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                TandemTheme {
                    Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize((w / density).dp, (h / density).dp)) {
                        val env = PieceEnv(
                            info(filled), rule.activity, BottomLook.of(whole), at1742, snap, readout, if (filled) PipFace.Happy else PipFace.Focused, rememberSteadyClock(on = false),
                            listOf(CompanionTool.Screenshot, CompanionTool.Clip, CompanionTool.Notes), emptyList(), canClose = true, levels, { false }, {},
                            says = page.pieces.firstOrNull { it.kind == Kinds.GRAPH }?.id, chips = chips,
                            sample = PieceSample(if (filled) notes else emptyList(), if (filled) trophies() else null, week, if (filled) emptyList() else past),
                        )
                        val closes = page.pieces.any(Kinds::closesGame)
                        SquaresPage(page, whole.background, env, stops = 2, at = 1, strip = ({
                            BottomStrip(env.look, listOf(Tx.s(io.github.zahakj.tandem.R.string.screens_panel_game), Tx.s(io.github.zahakj.tandem.R.string.screens_tab_companion)), 1, close = if (closes) null else ({ CloseChip(env) })) {}
                        }))
                    }
                }
            }
        }
        if (!set) { set = true; rule.setContent { androidx.compose.runtime.key(scene.value) { scene.value() } } }
        repeat(6) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
        // The art is read off the main thread: a moment for it, so no picture is taken with an empty card where the art belongs.
        repeat(4) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(50); rule.waitForIdle() }
        // Words that did not fit where they are drawn: cut off, or ended with dots.
        if (cut != null) for (n in rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
            val out = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            val r = out.firstOrNull() ?: continue
            val dots = (0 until r.lineCount).any { r.isLineEllipsized(it) }
// No room at all, too little height, or a line wider than its place.
            val wide = r.lineCount == 1 && r.multiParagraph.maxIntrinsicWidth > r.size.width + 1f
// Words stay inside their own piece's squares.
            var home: androidx.compose.ui.semantics.SemanticsNode? = n
            while (home != null && !(home.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag) && home.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag] == "piece")) home = home.parent
            if (home != null) {
                val a = n.boundsInRoot; val b = home.boundsInRoot
                if (a.left < b.left - 1f || a.right > b.right + 1f || a.top < b.top - 1f || a.bottom > b.bottom + 1f) cut += tag + " outside its squares: " + r.layoutInput.text.text
            }
            if (dots || wide || r.multiParagraph.height > r.size.height * 1.35f || r.size.width == 0 || r.size.height == 0) cut += tag + (if (dots) " dots: " else " no room (${r.size}): ") + r.layoutInput.text.text
        }
        // The scene sits at the start of the window: on the right where the language reads from the right.
        val whole1 = SettingsClarityShot.picture(rule.activity)
        val bmp = Bitmap.createBitmap(whole1, if (tag == "ar") whole1.width - w else 0, 0, w, h)
        File(dir, "bottom-$name-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The ones made of squares; the game's own page has its pictures in InGamePageShot. */
    private val squares = BuiltIn.setups.filter { s -> s.pages!!.none { it.classic || it.fits } }

    private fun all(tag: String, filled: Boolean) { for (s in squares) shoot(s, tag, filled, s.id.substringAfter('/') + if (filled) "-filled" else "-bare") }

    @Test fun filled() = all("en", true)
    @Test fun filledArabic() = all("ar", true)
    @Test fun bare() = all("en", false)
    @Test fun bareArabic() = all("ar", false)
    /** The other five languages, filled, to look for cut words. */
    /** Every value of every dial of a look on the Tuner's page, one picture each: two values of a dial must be told apart. */
    @Test fun dials() {
        val d = io.github.zahakj.tandem.bottom.LookDials
        val base = BuiltIn.tuner
        fun one(key: String, value: String) = shoot(base.copy(look = d.set(base.look!!, key, value)), "en", true, "look-$key-$value")
        for (v in d.EDGES) one(d.EDGE, v)
        for (v in d.GLASSES) shoot(base.copy(look = d.set(base.look!!, d.GLASS, v), background = io.github.zahakj.tandem.bottom.Background(kind = "art")), "en", true, "look-glass-$v")
        for (v in d.TYPES) one(d.TYPE, v)
        for (v in d.DIAL_KINDS) one(d.DIALS, v)
        for (v in d.GRAPHS) one(d.GRAPH, v)
        for (v in d.CORNERS) one(d.CORNER, v.toString())
        for (a in listOf(0, 45, 90)) shoot(base.copy(background = io.github.zahakj.tandem.bottom.Background(kind = "gradient", angle = a)), "en", true, "look-gradient-$a")
        // Colours no theme has: words must still read on the cards.
        shoot(base.copy(look = d.set(d.set(d.set(base.look!!, "card", "#F4F1E8"), "background", "#D9D2C0"), "accent", "#C2410C")), "en", true, "look-colours-light")
        shoot(base.copy(look = d.set(d.set(base.look!!, "card", "#FFE08A"), "text", "#FFF6C2")), "en", true, "look-colours-clash")
        shoot(base.copy(look = d.set(d.set(base.look!!, d.EDGE, "pop"), d.TYPE, "serif")), "ar", true, "look-pop-serif")
        // The fullest page there can be, thirty pieces of one square each, in every way of drawing a gauge: nothing may fail for want of room.
        val kinds = listOf(io.github.zahakj.tandem.bottom.Kinds.GRAPH to "bars", io.github.zahakj.tandem.bottom.Kinds.FRAMES to "dial", io.github.zahakj.tandem.bottom.Kinds.CLOCK to "digital", io.github.zahakj.tandem.bottom.Kinds.READINGS to "ring", io.github.zahakj.tandem.bottom.Kinds.BATTERY to null, io.github.zahakj.tandem.bottom.Kinds.PIP to null)
        val thirty = (0 until 30).map { n -> val (kind, style) = if (n == 0) kinds[0] else kinds[1 + (n - 1) % 5]; io.github.zahakj.tandem.bottom.Piece("h$n", kind, n % 6, n / 6, 1, 1, style) }
        val full = base.copy(id = "full", pages = listOf(io.github.zahakj.tandem.bottom.Page("full1", pieces = thirty)))
        for (v in d.DIAL_KINDS) shoot(full.copy(look = d.set(d.set(base.look!!, d.DIALS, v), d.EDGE, "glow")), "en", true, "look-full-$v")
        // Tandem's four finished looks, each on its own background.
        for (l in io.github.zahakj.tandem.bottom.BuiltInLooks.list) shoot(base.copy(look = io.github.zahakj.tandem.bottom.LookRef(l.theme.id), background = l.background), "en", true, "look-" + l.theme.id.substringAfter("look-"))
        shoot(base.copy(background = io.github.zahakj.tandem.bottom.Background(kind = "gradient", angle = 45, colours = listOf("#0B3D91", "#F7B32B"))), "en", true, "look-gradient-own")
    }

    /** Every piece in every way it has, in one square: none may fail, and no word may be cut. */
    @Test fun smallest() {
        val all = io.github.zahakj.tandem.bottom.PageEdit.offers.flatMap { o -> (io.github.zahakj.tandem.bottom.PageEdit.styles(o.kind).ifEmpty { listOf(o.style) }).map { o to it } }
        val pieces = all.mapIndexed { n, (o, style) -> io.github.zahakj.tandem.bottom.Piece("k$n", o.kind, n % 6, n / 6, 1, 1, style, dials = o.set?.let { kotlinx.serialization.json.JsonObject(mapOf("set" to kotlinx.serialization.json.JsonPrimitive(it))) }) }
        val page = BuiltIn.tuner.copy(id = "smallest", pages = listOf(io.github.zahakj.tandem.bottom.Page("small1", pieces = pieces)))
        val cut = mutableListOf<String>()
        BottomChecks.tight.clear(); BottomChecks.on = true
        try {
            // In every way a gauge is drawn: a figure stays inside its ring and clear of a needle's marker.
            for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (v in io.github.zahakj.tandem.bottom.LookDials.DIAL_KINDS) {
                val worn = page.copy(look = io.github.zahakj.tandem.bottom.LookDials.set(page.look!!, io.github.zahakj.tandem.bottom.LookDials.DIALS, v))
                shoot(worn, tag, true, "smallest-$v", cut = cut); shoot(worn, tag, false, "smallest-bare-$v", cut = cut)
            }
        } finally { BottomChecks.on = false }
        for (t in BottomChecks.tight.distinct()) cut += "figure over its ring: $t"
        org.junit.Assert.assertEquals("words cut in one square", "", cut.distinct().joinToString(" | "))
    }

    /** Pieces of one's own in every kind and face, large and in one square, and the shipped stickers: no word cut, no figure over its ring. */
    /** The fullest page the editor makes, and a loose page before and after Tidy up. */
    @Test fun fullAndTidy() {
        fun d(vararg p: Pair<String, String>) = kotlinx.serialization.json.JsonObject(p.associate { it.first to kotlinx.serialization.json.JsonPrimitive(it.second) })
        val full = io.github.zahakj.tandem.bottom.Page("full", pieces = listOf(
            Piece("a", Kinds.TITLE, 0, 0, 4, 1), Piece("b", Kinds.CLOCK, 4, 0, 2, 1, "digital"),
            Piece("c", Kinds.GRAPH, 0, 1, 4, 2, "bars", d("figure" to "on")), Piece("d", Kinds.BATTERY, 4, 1, 2, 1, "ring"), Piece("e", Kinds.PIP, 4, 2, 2, 1),
            Piece("f", Kinds.READINGS, 0, 3, 3, 1, "ring"), Piece("g", Kinds.NOTES, 3, 3, 1, 1), Piece("h", Kinds.PLAYTIME, 4, 3, 2, 1),
            Piece("i", Kinds.BUTTONS, 0, 4, 3, 1, "tiles", d("set" to "game")), Piece("j", Kinds.FRAMES, 3, 4, 1, 1, "number"), Piece("k", Kinds.PICTURE, 4, 4, 1, 1, null, d("of" to "art")), Piece("l", Kinds.TROPHIES, 5, 4, 1, 1),
        ))
        assertEquals(io.github.zahakj.tandem.bottom.BottomGrid.CALM_PIECES, full.pieces.size)
        assertTrue(io.github.zahakj.tandem.bottom.PageEdit.full(full) && !io.github.zahakj.tandem.bottom.Squares.overlaps(full))
        val cut = mutableListOf<String>()
        shoot(BuiltIn.cosy.copy(id = "full12", pages = listOf(full)), "en", true, "check-full12", cut = cut)
        assertTrue(cut.toString(), cut.isEmpty())
        val loose = io.github.zahakj.tandem.bottom.Page("loose", pieces = listOf(
            Piece("a", Kinds.TITLE, 1, 0, 4, 1), Piece("b", Kinds.CLOCK, 0, 2, 2, 1, "digital"), Piece("c", Kinds.PLAYTIME, 3, 2, 2, 1), Piece("d", Kinds.BUTTONS, 1, 4, 4, 1, "tiles", d("set" to "game")),
        ))
        val tidy = io.github.zahakj.tandem.bottom.PageEdit.tidy(loose)
        assertEquals(listOf(listOf(0, 0), listOf(4, 0), listOf(0, 1), listOf(2, 1)), tidy.pieces.map { listOf(it.x, it.y) })
        shoot(BuiltIn.cosy.copy(id = "loose", pages = listOf(loose)), "en", true, "tidy-before")
        shoot(BuiltIn.cosy.copy(id = "tidied", pages = listOf(tidy)), "en", true, "tidy-after")
    }

    @Test fun ownPieces() {
        val m = io.github.zahakj.tandem.bottom.OwnMake
        val v = io.github.zahakj.tandem.bottom.OwnValues
        fun own(id: String) = io.github.zahakj.tandem.bottom.OwnPiece(id = id, name = id)
        val made = listOf(
            m.words(own("w1"), listOf("LAP {trophies}", "{run}")), m.words(own("w2"), listOf("{game}", "Played {playtime}", "{date} {time}"), 0),
            m.words(own("w3"), listOf("{frames} fps"), 2), m.words(own("w4"), listOf("{fan}", "{power}")),
            m.face(own("f1"), io.github.zahakj.tandem.bottom.OwnFace(v.BATTERY, "gauge")), m.face(own("f2"), io.github.zahakj.tandem.bottom.OwnFace(v.BATTERY, "bar", 8, "sky")),
            m.face(own("f3"), io.github.zahakj.tandem.bottom.OwnFace(v.TROPHIES, "stars", 5, "butter", label = "Cups")), m.face(own("f4"), io.github.zahakj.tandem.bottom.OwnFace(v.GPU, "ring", colour = "lavender")),
            m.face(own("f5"), io.github.zahakj.tandem.bottom.OwnFace(v.HEAT, "bar", 0, "mint", 50, false, "peach", fromEnd = true)), m.face(own("f6"), io.github.zahakj.tandem.bottom.OwnFace(v.FRAMES, "gauge", colour = "#F7B32B", warnAt = 99, warnBelow = true, warnColour = "mint")),
        )
        BottomStore.drafts.clear(); for (p in made) BottomStore.drafts[p.id] = p
        fun at(n: Int, id: String, x: Int, y: Int, w: Int, h: Int) = io.github.zahakj.tandem.bottom.Piece("o$n", m.kindId(id), x, y, w, h)
        fun stick(n: Int, shape: String, x: Int, y: Int, w: Int = 1, h: Int = 1, colour: String = "butter", turn: Int = 0) =
            m.sticker(io.github.zahakj.tandem.bottom.Piece("s$n", io.github.zahakj.tandem.bottom.Kinds.STICKER, x, y, w, h), io.github.zahakj.tandem.bottom.OwnSticker(shape, colour, turn))
        val page = BuiltIn.tuner.copy(id = "own", pages = listOf(io.github.zahakj.tandem.bottom.Page("own1", pieces = listOf(
            at(0, "w1", 0, 0, 2, 1), at(1, "w2", 2, 0, 3, 1), at(2, "f4", 5, 0, 1, 1),
            at(3, "f1", 0, 1, 2, 2), at(4, "f2", 2, 1, 2, 1), at(5, "f3", 4, 1, 2, 1), at(6, "f5", 2, 2, 2, 1), at(7, "w3", 4, 2, 2, 1),
            at(8, "w1", 0, 3, 1, 1), at(9, "w2", 1, 3, 1, 1), at(10, "f1", 2, 3, 1, 1), at(11, "f2", 3, 3, 1, 1), at(12, "f3", 4, 3, 1, 1), at(13, "f5", 5, 3, 1, 1),
            at(14, "f6", 0, 4, 2, 1), at(15, "w4", 2, 4, 2, 1), at(16, "gone", 4, 4, 1, 1),
            stick(0, "star", 1, 0, colour = "butter", turn = 15), stick(1, "heart", 5, 4, colour = "peach"), stick(2, "bolt", 3, 1, colour = "mint", turn = 345),
        ))))
        val shapes = BuiltIn.tuner.copy(id = "stickers", pages = listOf(io.github.zahakj.tandem.bottom.Page("st1", pieces = m.SHAPES.mapIndexed { n, s -> stick(n, s, n % 6, n / 6, colour = m.COLOURS[n % 6], turn = if (n / 6 == 3) 30 else 0) })))
        val cut = mutableListOf<String>()
        BottomChecks.tight.clear(); BottomChecks.on = true
        try {
            for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) { shoot(page, tag, true, "check-own", cut = cut); shoot(page, tag, false, "check-own-bare", cut = cut) }
            shoot(page.copy(look = io.github.zahakj.tandem.bottom.LookRef(io.github.zahakj.tandem.bottom.BuiltInLooks.list.first().theme.id), background = io.github.zahakj.tandem.bottom.BuiltInLooks.list.first().background), "en", true, "check-own-arcade", cut = cut)
            shoot(shapes, "en", true, "stickers")
        } finally { BottomChecks.on = false; BottomStore.drafts.clear() }
        for (t in BottomChecks.tight.distinct()) cut += "figure over its ring: $t"
        // The game's name and a note are the player's and may be long; everything else must be whole.
        org.junit.Assert.assertEquals("words cut in own pieces", "", cut.distinct().filter { "Puddle Hop" !in it }.joinToString(" | "))
    }

    @Test fun otherLanguages() { for (tag in listOf("es", "fr", "ja", "pt-BR", "zh-CN")) all(tag, true) }
    /** A 4:3 bottom screen (1280×960), a 16:9 one (1920×1080) and a square one (1080×1080). */
    @Test fun otherScreens() {
        for (s in squares) {
            val id = s.id.substringAfter('/')
            shoot(s, "en", true, "$id-4x3", 1280, 960, 2f)
            shoot(s, "en", true, "$id-16x9", 1920, 1080, 2.5f)
            shoot(s, "en", true, "$id-square", 1080, 1080, 2.25f)
        }
    }
}
