package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.audio.SoundPack
import io.github.zahakj.tandem.ui.AnimationStyle
import io.github.zahakj.tandem.ui.BackdropStyle
import io.github.zahakj.tandem.ui.HighlightStyle
import io.github.zahakj.tandem.ui.IconStyle
import io.github.zahakj.tandem.ui.SurfaceMaterial
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Share my look's file: what goes in (only look settings), what comes out, and files made to cause harm. */
class LookFileTest {
    @get:Rule val tmp = TemporaryFolder()

    // ---- Privacy ----

    /** Every private thing a full setup can hold, each with a word that must never show up in a look file. */
    private val secrets = listOf(
        "SECRET-THEME-FOLDER", "SECRET-PACK", "SECRET-PHOTO", "SECRET-SOUNDS", "SECRET-HIDDEN-FOLDER", "SECRET-GAME-KEY",
        "SECRET-SYSTEM", "/storage/emulated/0",
    )

    private fun privateSettings(): Settings = Settings(
        sort = SortOrder.MostPlayed,
        showHidden = true,
        showTitles = true,
        autoImportDone = true,
        bottomMode = "art",
        reduceMotion = true,
        welcomeDone = true,
        cocoonSetupDone = true,
        look = Look(
            theme = "pack:SECRET-THEME-FOLDER",
            accent = "#12AB34",
            highlight = "outline",
            highlightThickness = 5f,
            focusScale = 1.2f,
            corner = 22f,
            material = "frosted",
            motion = "smooth",
            homeLayout = "grid",
            gridAcross = 9,
            wallTop = "file:/storage/emulated/0/ROMs/tandem/wallpapers/SECRET-PHOTO.jpg",
            wallBottom = "file:/storage/emulated/0/DCIM/SECRET-PHOTO-2.jpg",
            iconPack = "pack:SECRET-PACK",
            packParts = mapOf("pack:SECRET-PACK" to PackParts(colors = false), "cocoon:SECRET-THEME-FOLDER" to PackParts()),
            soundFiles = "SECRET-SOUNDS",
            soundPack = "chip",
            prompts = "playstation",
            swapAB = true,
            singleScreen = true,
            swapScreens = true,
            iconStyle = "neon",
        ),
        hiddenFolders = listOf(HiddenFolder("SECRET-SYSTEM", "SECRET-HIDDEN-FOLDER", listOf("/storage/emulated/0/SECRET-HIDDEN-FOLDER"), listOf("SECRET-GAME-KEY"))),
        batterySaver = BatteryBefore(reduceMotion = true, videoSnaps = false, kenBurns = false, music = false, motion = "SECRET-SOUNDS"),
        watchFolders = false,
        checkUpdates = false,
    )

    private fun export(s: Settings = privateSettings(), extras: ExtrasSettings = ExtrasSettings(floating = false, intensity = 2)): ByteArray {
        val look = SharedLook.of(s.look, s, extras, wallTop = "theme", wallBottom = "starfield")
        val manifest = LookManifest(name = "Mint dream", author = "Pip", created = "2026-11-22", parts = listOf("colours", "layout"), look = look)
        val out = ByteArrayOutputStream()
        LookFile.write(out, manifest, """{"name":"Mint dream","base":"pastel-night"}""", emptyMap())
        return out.toByteArray()
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                out[e.name] = String(z.readBytes())
            }
        }
        return out
    }

    @Test fun aFullyPopulatedSetupExportsNoPrivateField() {
        val files = unzip(export())
        assertEquals(setOf(LookFile.MANIFEST, LookFile.THEME), files.keys)
        val all = files.values.joinToString("\n")
        for (s in secrets) assertFalse("$s leaked into the look file", all.contains(s))
        // Settings that aren't the look stay home too, whatever their value.
        for (key in listOf("theme", "iconPack", "packParts", "soundFiles", "hiddenFolders", "showHidden", "batterySaver", "prompts", "swapAB", "singleScreen", "swapScreens", "reduceMotion", "sort", "watchFolders")) {
            assertFalse("$key is in look.json", files.getValue(LookFile.MANIFEST).contains("\"$key\":"))
        }
    }

    @Test fun lookJsonHoldsOnlyAllowListedKeys() {
        val manifest = Json.parseToJsonElement(unzip(export()).getValue(LookFile.MANIFEST)) as JsonObject
        assertEquals(setOf("format", "version", "name", "author", "created", "parts", "look"), manifest.keys)
        val look = manifest["look"] as JsonObject
        val allowed = SharedLook.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) }.toSet() }
        assertTrue("unexpected keys: ${look.keys - allowed}", allowed.containsAll(look.keys))
    }

    /**
     * The allow-list itself: adding a field to what a look carries means adding it here, on purpose. Each is a look
     * setting (a [Look] field, or bottomMode, floating, intensity), never anything about games, accounts or files.
     */
    @Test fun theAllowListIsExactlyTheLookSettings() {
        val d = SharedLook.serializer().descriptor
        val fields = (0 until d.elementsCount).map { d.getElementName(it) }.toSet()
        val expected = setOf(
            "accent", "highlightColor", "highlight", "highlightThickness", "focusScale", "corner", "material", "iconStyle",
            "artSet", "tileArt", "artSubject", "systemArtSets", "motion", "swapStyle", "floating", "intensity", "wallTop", "wallBottom", "wallDim",
            "homeLayout", "homeSections", "homeRows", "systemTiles", "overGame", "spotlightRail", "spotlightBackdrop", "spotlightMotion", "orbitGroups",
            "orbitContinue", "stageGroups", "stageCovers", "stageBackdrop", "gameView", "folderPopup", "fullscreenFolders", "cardShape", "shelfLook", "gridSize", "gridHeroSplit",
            "barIcons", "barColors", "gridAcross", "gridRows", "oneRow", "gridScroll", "gridRoundness", "tileFrame", "gridGap", "gridLabels", "gridDetails", "gridFolders",
            "dockStyle", "dockTop", "dockAutoHide", "dockBackground", "dockCount", "dockIconShape",
            "barStyle", "barButtons", "barHidden", "zoomHint", "cornerButtons", "gameCounts",
            "bottomMode", "heroSplit", "heroLogoScale", "heroFolderLogoScale", "heroGradient", "kenBurns", "font", "soundPack", "soundtrack",
        )
        assertEquals(expected, fields)
        val lookFields = Look.serializer().descriptor.let { l -> (0 until l.elementsCount).map { l.getElementName(it) }.toSet() }
        // systemArtSets: each system's own set, kept in icon-grid.json (FolderStyle.artSet), by id only.
        assertTrue((fields - setOf("bottomMode", "floating", "intensity", "systemArtSets")).all { it in lookFields })
        for (never in listOf("theme", "iconPack", "packParts", "soundFiles", "hiddenFolders", "showHidden")) assertFalse(never in fields)
    }

    /**
     * The grid's Icon roundness travels with a look; a tile's own corners, artwork and uploaded pictures are the user's
     * (icon-grid.json), never in a shared look.
     */
    @Test fun gridRoundnessTravelsButTilesOwnLooksNeverDo() {
        val d = SharedLook.serializer().descriptor
        val fields = (0 until d.elementsCount).map { d.getElementName(it) }.toSet()
        assertTrue("gridRoundness" in fields)
        for (never in listOf("styles", "corners", "iconFile", "heroFile", "logoFile", "folders", "animatedArt", "feelMoves")) assertFalse(never in fields)
        val shared = SharedLook.of(Look(gridRoundness = 0.35f), Settings(), ExtrasSettings(), "theme", "theme")
        assertEquals(0.35f, shared.gridRoundness!!, 0f)
        assertEquals(0.5f, SharedLook(gridRoundness = 0.5f).sanitized().gridRoundness!!, 0f)
        assertNull(SharedLook(gridRoundness = 0.9f).sanitized().gridRoundness)
        // Nothing under art/ (where uploads live) is ever written into a .tandem file.
        assertFalse(LookFile.allowed("art/folders/folder_x-icon-1.gif"))
        assertFalse(LookFile.allowed("systems/snes/icon.gif"))
    }

    /**
     * Real system art fetched from the web is third-party art: neither the choice for every system nor a system's own
     * picks travel in a look, and no picture of it is ever copied in, whatever the look file would call it.
     */
    @Test fun fetchedSystemArtNeverTravels() {
        val d = SharedLook.serializer().descriptor
        val fields = (0 until d.elementsCount).map { d.getElementName(it) }.toSet()
        for (never in listOf("systemArt", "webIcon", "webHero", "webLogo")) assertFalse("$never is in a look", never in fields)
        val s = privateSettings().let { it.copy(look = it.look.copy(systemArt = SystemArt.PHOTOS, artSet = ArtSets.NEON)) }
        val styles = mapOf("s:gba" to FolderStyle(webIcon = "wiki-photo", webHero = "ss-fanart", webLogo = "ss-logo", artSet = ArtSets.PAPER))
        val look = SharedLook.of(s.look, s, ExtrasSettings(), "theme", "theme", systemSets = ArtSets.perSystem(styles))
        val text = LookFile.encode(LookManifest(name = "x", look = look))
        for (word in listOf("photos", "wiki-photo", "ss-fanart", "ss-logo", "\"systemArt\"")) assertFalse("$word leaked", text.contains(word))
        // The sets still travel, by id.
        assertTrue(text.contains(ArtSets.PAPER))
        // The pictures: nothing from tandem/art/systems (or scraped media) is ever copied into a look.
        assertTrue(LookFile.localOnly("/storage/emulated/0/ROMs/tandem/art/systems/gba/wiki-photo.jpg"))
        assertTrue(LookFile.localOnly("/storage/emulated/0/ROMs/downloaded_media/gba/covers/x.png"))
        assertFalse(LookFile.localOnly("/storage/emulated/0/ROMs/tandem/packs/neon/systems/gba/icon.png"))
        assertFalse(LookFile.allowed("tandem/art/systems/gba/wiki-photo.jpg"))
        assertFalse(LookFile.allowed("systems/gba/wiki-photo.jpg"))
    }

    /** What is hidden at the top travels; a look made before these settings, or an id Tandem doesn't know, hides nothing. */
    @Test fun hiddenTopIconsTravel() {
        val mine = Look(barHidden = listOf("stats", "journal"), zoomHint = false, cornerButtons = false)
        val got = SharedLook.of(mine, Settings(), ExtrasSettings(), "theme", "theme").applyTo(Look())
        assertEquals(mine.barHidden, got.barHidden)
        assertFalse(got.zoomHint)
        assertFalse(got.cornerButtons)
        assertEquals(mine, SharedLook().applyTo(mine))
        assertEquals("all", SharedLook.of(Look(gameCounts = "all"), Settings(), ExtrasSettings(), "theme", "theme").applyTo(Look()).gameCounts)
        assertNull(SharedLook(gameCounts = "some").sanitized().gameCounts)
        assertEquals(listOf("gallery"), SharedLook(barHidden = listOf("gallery", "../x", "gallery")).sanitized().barHidden)
        // From a Tandem where Stats stood beside the Journal: that is there while one of the two was.
        assertEquals(listOf("stats", "gallery"), SharedLook(barHidden = listOf("stats", "gallery")).sanitized().barHidden)
        assertEquals(emptyList<String>(), SharedLook(barHidden = listOf("journal")).sanitized().barHidden)
        assertEquals(listOf("plaza", "journal"), SharedLook(barIcons = listOf("plaza", "stats")).sanitized().barIcons)
        // The bar's own order travels too; a look that knows only what is put away wins over an order chosen here.
        assertEquals(listOf("settings", "files"), SharedLook.of(Look(barIcons = listOf("settings", "files")), Settings(), ExtrasSettings(), "theme", "theme").applyTo(Look()).barIcons)
        assertNull(SharedLook(barHidden = listOf("stats")).applyTo(Look(barIcons = listOf("stats"))).barIcons)
        assertEquals(listOf("system"), SharedLook(barIcons = listOf("system", "../x", "system")).sanitized().barIcons)
        // The icons' colours travel too, the original ones as well: nothing chosen here stays on top of them.
        val coloured = Look(barColors = mapOf("journal" to "red", "shop" to BarColors.THEME))
        fun travel(l: Look, on: Look) = kotlinx.serialization.json.Json.let { j -> j.decodeFromString(SharedLook.serializer(), j.encodeToString(SharedLook.serializer(), SharedLook.of(l, Settings(), ExtrasSettings(), "theme", "theme"))) }.sanitized().applyTo(on).barColors
        assertEquals(coloured.barColors, travel(coloured, Look()))
        assertEquals(emptyMap<String, String>(), travel(Look(), coloured))
        assertEquals("a look from before says nothing of them", coloured.barColors, SharedLook().applyTo(coloured).barColors)
        assertEquals(mapOf("journal" to "red"), SharedLook(barColors = mapOf("journal" to "red", "../x" to "red", "shop" to "#FF0000")).sanitized().barColors)
        val old = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(Look.serializer(), "{}")
        assertTrue(old.barColors.isEmpty())
        assertTrue(old.barHidden.isEmpty() && old.zoomHint && old.cornerButtons && old.gameCounts == "smart")
    }

    private val toolsOf = ToolsState(mapOf(
        "playNext" to ToolLook("tandem/list", mapOf("reasons" to "off", "from" to "fresh", "SECRET-CHOICE" to "SECRET-VALUE")),
        "SECRET-TOOL" to ToolLook("SECRET-LAYOUT"),
    ))

    private fun withTools(tools: ToolsState?): ByteArray = ByteArrayOutputStream().also { LookFile.write(it, LookManifest(name = "Mint"), """{"name":"Mint"}""", emptyMap(), tools) }.toByteArray()

    private fun reading(toolsJson: String, name: String = LookFile.TOOLS): LookFile.Unpacked {
        val out = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { z ->
            for ((n, t) in unzip(withTools(null)) + (name to toolsJson)) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
        }
        return LookFile.read(ByteArrayInputStream(out.toByteArray()), java.nio.file.Files.createTempDirectory("look").toFile())
    }

    /** The tools' layouts travel; what they show, and where ideas come from, never do. */
    @Test fun toolLayoutsHoldOnlyAllowListedKeys() {
        val files = unzip(withTools(toolsOf))
        val o = Json.parseToJsonElement(files.getValue(LookFile.TOOLS)) as JsonObject
        assertEquals(setOf("format", "version", "playNext", "journal", "achievements"), o.keys)
        assertEquals(setOf("layout", "lengths", "reasons"), (o.getValue("playNext") as JsonObject).keys)
        // Not the day its weeks start on: that stays on the handheld.
        assertEquals(setOf("layout", "opensOn", "before", "dayShows", "noteMarks"), (o.getValue("journal") as JsonObject).keys)
        assertEquals("where they are from, and which are hidden, is nobody else's", setOf("layout", "sortBy"), (o.getValue("achievements") as JsonObject).keys)
        assertFalse(files.values.any { it.contains("SECRET") || it.contains("fresh") })
        assertTrue(files.getValue(LookFile.MANIFEST).contains("\"tools\""))
    }

    /** The menu over a game travels; a look without one, or with one this Tandem doesn't know, leaves the player's own as it is. */
    @Test fun theMenuOverAGameTravelsAndNothingElseChangesIt() {
        val mine = Look(overGame = OverGame(OverGame.BAR, OverGame.LIGHT, pip = false, order = listOf("home", "clip"), hidden = listOf("monitor")))
        fun open(manifest: String) = LookFile.read(
            ByteArrayInputStream(zip(LookFile.MANIFEST to manifest.toByteArray(), LookFile.THEME to """{"name":"x"}""".toByteArray())), java.nio.file.Files.createTempDirectory("look").toFile(),
        ).manifest.look
        fun read(overGame: String) = open("""{"format":"${LookFile.FORMAT}","version":1,"name":"x","look":{"homeLayout":"orbit"$overGame}}""").applyTo(mine)
        val sent = open(LookFile.encode(LookManifest(name = "x", look = SharedLook.of(mine, Settings(), ExtrasSettings(), "theme", "theme"))))
        assertEquals(mine.overGame, sent.applyTo(Look()).overGame)
        assertEquals("none in it", mine.overGame, read("").overGame)
        assertEquals("null in it", mine.overGame, read(""","overGame":null""").overGame)
        assertEquals("a look from a later Tandem", mine.overGame, read(""","overGame":{"look":"spiral","colors":"dark"}""").overGame)
        assertEquals("colors from a later Tandem", mine.overGame, read(""","overGame":{"look":"card","colors":"plasma"}""").overGame)
        assertEquals("the rest of it still comes", "orbit", read(""","overGame":{"look":"spiral"}""").homeLayout)
        val known = read(""","overGame":{"look":"card","colors":"dark","later":1,"order":["home","../x","home"],"hidden":["resume","clip","what"]}""").overGame
        assertEquals(OverGame(OverGame.CARD, OverGame.DARK, order = listOf("home"), hidden = listOf("clip")), known)
    }

    /** What a stranger's file says and this version doesn't know is named on its card: on one line, the way it is read. */
    @Test fun unknownToolLayoutsAreNamedInPlainText() {
        val left = reading("""{"format":"tandem-tools","version":1,"playNext":{"layout":"tandem/spi\u202Eral\nnew"}}""").tools!!.leftOut
        assertEquals(listOf(ToolsJson.LeftOut("playNext.layout", "tandem/spiralnew")), left)
    }

    /** A look made on one screen says nothing of a bottom screen, so where there are two it stays as it is. */
    @Test fun aLookFromOneScreenLeavesTheBottomScreenAlone() {
        val made = SharedLook(wallTop = "theme", wallBottom = "theme", bottomMode = "clock", homeLayout = "orbit").ofOneScreen()
        assertEquals(SharedLook(wallTop = "theme", homeLayout = "orbit"), made)
        assertFalse(made.hasBottomScreen)
        assertTrue(SharedLook(bottomMode = "art").hasBottomScreen && SharedLook(wallBottom = "hero").hasBottomScreen)
        assertEquals("hero", made.applyTo(Look(wallBottom = "hero")).wallBottom)
    }

    /** With nothing chosen there is no file of them, so a Tandem from before them opens the look too. */
    @Test fun defaultToolLayoutsMakeNoFile() {
        for (t in listOf(null, ToolsState(), ToolsState(mapOf("playNext" to ToolLook(null, mapOf("from" to "fresh")))))) {
            val files = unzip(withTools(t))
            assertEquals(setOf(LookFile.MANIFEST, LookFile.THEME), files.keys)
            assertFalse(files.getValue(LookFile.MANIFEST).contains("holds"))
        }
    }

    @Test fun toolLayoutsRoundTripAndLeaveMyOwnChoices() {
        val back = LookFile.read(ByteArrayInputStream(withTools(toolsOf)), java.nio.file.Files.createTempDirectory("look").toFile())
        assertEquals(listOf(LookManifest.TOOLS), back.manifest.holds)
        val p = ToolPlans.PlayNext
        val mine = ToolsState(mapOf("playNext" to ToolLook(null, mapOf("from" to "started", "lengths" to "short"))))
        val worn = mine.wear(back.tools!!.state).of(p)
        assertEquals("tandem/list", worn.layout(p))
        assertEquals(listOf("evening", "off", "started"), p.choices.map { worn.value(p, it.id) })
        assertTrue(back.tools!!.leftOut.isEmpty())
        assertEquals("a look without them changes nothing", mine, mine.wear(ToolsState()))
    }

    /** 0.16 refuses a look with a name it doesn't know, but skips one that starts with a dot. */
    @Test fun anOlderTandemOpensALookWithToolLayouts() {
        val known = setOf("look.json", "theme.json")
        val names = unzip(withTools(toolsOf)).keys
        assertTrue(names.contains(".tools.json"))
        assertTrue("$names", names.all { it in known || it.substringAfterLast('/').startsWith(".") })
    }

    @Test fun toolLayoutsAreReadWithAndWithoutTheDot() {
        for (name in listOf(".tools.json", "tools.json")) {
            val r = reading("""{"format":"tandem-tools","playNext":{"layout":"tandem/list"}}""", name)
            assertEquals(name, "tandem/list", r.tools!!.state.of(ToolPlans.PlayNext).layout(ToolPlans.PlayNext))
            assertEquals(listOf(LookManifest.TOOLS), r.manifest.holds)
            assertTrue(r.file(LookFile.TOOLS).isFile && !r.file(LookFile.TOOLS_PLAIN).exists())
        }
    }

    @Test fun unknownToolLayoutsAreTheDefaultAndSaid() {
        val r = reading("""{"format":"tandem-tools","version":3,"playNext":{"layout":"tandem/spiral","reasons":false,"from":"fresh","notes":"mine"},"diary":{"layout":"tandem/x"}}""")
        val p = ToolPlans.PlayNext
        val look = r.tools!!.state.of(p)
        assertEquals("tandem/windows", look.layout(p))
        assertEquals("off", look.value(p, "reasons"))
        assertEquals("all", look.value(p, "from"))
        assertEquals(listOf("playNext.layout", "playNext.from", "playNext.notes", "diary"), r.tools!!.leftOut.map { it.at })
        val kept = r.file(LookFile.TOOLS).readText()
        assertFalse("what is installed is what was checked: $kept", kept.contains("spiral") || kept.contains("diary") || kept.contains("mine"))
    }

    @Test fun brokenOrHugeToolLayoutsAreRefused() {
        for ((text, why) in listOf("{" to LookProblem.BadJson, """{"format":"other"}""" to LookProblem.BadJson, " ".repeat(LookFile.MAX_JSON.toInt() + 1) to LookProblem.TooBig)) {
            val e = runCatching { reading(text) }.exceptionOrNull()
            assertEquals(why, (e as LookFileException).problem)
        }
    }

    @Test fun wallpaperPathsNeverTravel() {
        val l = SharedLook(wallTop = "file:/storage/emulated/0/x.jpg", wallBottom = "../x").sanitized()
        assertEquals(null, l.wallTop)
        assertEquals(null, l.wallBottom)
    }

    // ---- Round trip ----

    @Test fun roundTrip() {
        val s = privateSettings()
        val bytes = export(s)
        val dir = File(tmp.root, "in")
        val got = LookFile.read(ByteArrayInputStream(bytes), dir)
        assertEquals("Mint dream", got.manifest.name)
        assertEquals("Pip", got.manifest.author)
        assertEquals(listOf("colours", "layout"), got.manifest.parts)
        val applied = got.manifest.look.applyTo(Look())
        assertEquals("#12AB34", applied.accent)
        assertEquals("outline", applied.highlight)
        assertEquals(5f, applied.highlightThickness)
        assertEquals("grid", applied.homeLayout)
        assertEquals(9, applied.gridAcross)
        assertEquals("chip", applied.soundPack)
        assertEquals("none", applied.soundFiles)
        assertEquals("theme", applied.wallTop)
        assertEquals("starfield", applied.wallBottom)
        assertEquals("neon", applied.iconStyle)
        // What isn't the look stays as the importer has it.
        assertEquals(Look().theme, applied.theme)
        assertEquals(Look().prompts, applied.prompts)
        assertEquals(false, got.manifest.look.floating)
        assertEquals(2, got.manifest.look.intensity)
        assertEquals("art", got.manifest.look.bottomMode)
        assertEquals("pastel-night", (got.theme["base"] as kotlinx.serialization.json.JsonPrimitive).content)
    }

    @Test fun theThemesOwnAccentTravelsToo() {
        val s = privateSettings().let { it.copy(look = it.look.copy(accent = null)) }
        val got = LookFile.read(ByteArrayInputStream(export(s)), File(tmp.root, "in"))
        assertEquals(null, got.manifest.look.applyTo(Look(accent = "#FFFFFF")).accent)
    }

    @Test fun sameLookSameBytes() {
        assertTrue(export().contentEquals(export()))
    }

    @Test fun picturesRoundTrip() {
        val icon = File(tmp.root, "icon.png").apply { writeBytes(png(64, 64)) }
        val out = ByteArrayOutputStream()
        LookFile.write(out, LookManifest(name = "x"), "{}", mapOf("systems/snes/icon.png" to icon, "wallpapers/top.png" to icon))
        val got = LookFile.read(ByteArrayInputStream(out.toByteArray()), File(tmp.root, "in"))
        assertEquals(listOf("systems/snes/icon.png", "wallpapers/top.png"), got.images)
    }

    @Test fun writeRefusesPathsOutsideTheAllowList() {
        val f = File(tmp.root, "x.png").apply { writeBytes(png(4, 4)) }
        for (bad in listOf("library.json", "../x.png", "systems/SNES Games/icon.png", "music/song.mp3", "settings.json")) {
            try {
                LookFile.write(ByteArrayOutputStream(), LookManifest(), "{}", mapOf(bad to f))
                fail("$bad was written")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    // ---- Files made to cause harm ----

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }

    private val manifest = """{"format":"tandem-look","version":1,"name":"x"}""".toByteArray()
    private val theme = "{}".toByteArray()

    private fun problem(bytes: ByteArray): LookProblem? {
        val dir = File(tmp.root, "in-${System.nanoTime()}")
        return try {
            LookFile.read(ByteArrayInputStream(bytes), dir)
            null
        } catch (e: LookFileException) {
            assertFalse("a refused file leaves nothing behind", dir.exists())
            e.problem
        }
    }

    @Test fun zipSlipIsRefused() {
        for (evil in listOf("../evil.png", "systems/../../evil.png", "/etc/evil.json", "systems\\..\\evil.png", "./look.json")) {
            assertEquals(evil, LookProblem.BadPath, problem(zip("look.json" to manifest, "theme.json" to theme, evil to png(4, 4))))
        }
        assertFalse(File(tmp.root, "evil.png").exists())
    }

    @Test fun unknownFilesAreRefused() {
        for (other in listOf("run.sh", "classes.dex", "systems/snes/icon.svg", "music/song.mp3", "library.json")) {
            assertEquals(other, LookProblem.BadPath, problem(zip("look.json" to manifest, "theme.json" to theme, other to byteArrayOf(1, 2, 3))))
        }
    }

    @Test fun duplicateEntriesAreRefused() {
        // ZipOutputStream won't write two of a name; the bytes are patched to rename the second.
        val bytes = zip("look.json" to manifest, "theme.json" to theme, "preview.png" to png(4, 4), "previex.png" to png(4, 4))
        val s = String(bytes, Charsets.ISO_8859_1).replace("previex.png", "preview.png").toByteArray(Charsets.ISO_8859_1)
        assertEquals(LookProblem.BadPath, problem(s))
    }

    @Test fun oversizePicturesAreRefused() {
        val big = png(64, 64) + ByteArray(LookFile.MAX_IMAGE.toInt())
        assertEquals(LookProblem.ImageTooLarge, problem(zip("look.json" to manifest, "theme.json" to theme, "preview.png" to big)))
        // Small on disk, huge once decoded.
        assertEquals(LookProblem.ImageTooLarge, problem(zip("look.json" to manifest, "theme.json" to theme, "preview.png" to png(20000, 20000))))
        assertEquals(LookProblem.ImageTooLarge, problem(zip("look.json" to manifest, "theme.json" to theme, "preview.png" to png(4096, 4097))))
    }

    @Test fun tooManyFilesOrTooMuchInAllIsRefused() {
        val many = (0 until LookFile.MAX_ENTRIES + 1).map { "systems/s$it/icon.png" to png(4, 4) }.toTypedArray()
        assertEquals(LookProblem.TooManyFiles, problem(zip("look.json" to manifest, "theme.json" to theme, *many)))
        // Seven pictures of 7.5 MB: each under the limit, together over it.
        val chunk = png(4, 4) + ByteArray((7.5 * (1 shl 20)).toInt())
        val heavy = (0 until 7).map { "systems/s$it/hero.png" to chunk }.toTypedArray()
        assertEquals(LookProblem.TooBig, problem(zip("look.json" to manifest, "theme.json" to theme, *heavy)))
    }

    @Test fun aHugeDownloadStopsEarly() {
        // Random bytes don't compress: a file over the cap is refused while it is still being read.
        val noise = ByteArray((LookFile.MAX_FILE + (1 shl 20)).toInt()).also { java.util.Random(1).nextBytes(it) }
        val stored = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.setLevel(0)
                z.putNextEntry(ZipEntry("look.json")); z.write(manifest); z.closeEntry()
                z.putNextEntry(ZipEntry("preview.png")); z.write(noise); z.closeEntry()
            }
        }.toByteArray()
        assertTrue(problem(stored) in setOf(LookProblem.TooBig, LookProblem.ImageTooLarge))
    }

    @Test fun fakePicturesAreRefused() {
        assertEquals(LookProblem.BadImage, problem(zip("look.json" to manifest, "theme.json" to theme, "preview.png" to "#!/bin/sh".toByteArray())))
        // A PNG named .jpg is not what it says.
        assertEquals(LookProblem.BadImage, problem(zip("look.json" to manifest, "theme.json" to theme, "preview.jpg" to png(4, 4))))
        // The platform's own check can refuse one too.
        val dir = File(tmp.root, "checked")
        try {
            LookFile.read(ByteArrayInputStream(zip("look.json" to manifest, "theme.json" to theme, "preview.png" to png(4, 4))), dir) { false }
            fail()
        } catch (e: LookFileException) { assertEquals(LookProblem.BadImage, e.problem) }
    }

    @Test fun versionsAndFormats() {
        assertEquals(LookProblem.NewerVersion, problem(zip("look.json" to """{"format":"tandem-look","version":2}""".toByteArray(), "theme.json" to theme)))
        assertEquals(LookProblem.NotALook, problem(zip("look.json" to """{"format":"other","version":1}""".toByteArray(), "theme.json" to theme)))
        assertEquals(LookProblem.NotALook, problem(zip("theme.json" to theme)))
        assertEquals(LookProblem.NotALook, problem(zip("look.json" to manifest)))
        assertEquals(LookProblem.BadJson, problem(zip("look.json" to manifest, "theme.json" to "not json".toByteArray())))
        assertEquals(LookProblem.NotALook, problem("plain text, not a zip".toByteArray()))
    }

    @Test fun importedLookKeepsPrism() {
        val m = """{"format":"tandem-look","version":1,"name":"Prism","look":{"homeLayout":"prism"}}"""
        val input = ByteArrayInputStream(zip("look.json" to m.toByteArray(), "theme.json" to theme))
        assertEquals("prism", LookFile.read(input, File(tmp.root, "in")).manifest.look.homeLayout)
    }

    @Test fun importedValuesAreCleaned() {
        val m = """{"format":"tandem-look","version":1,"name":"  Night\u0000 ‮owl  ","author":"${"a".repeat(200)}",
            "look":{"homeLayout":"rm -rf","gridAcross":500,"accent":"red","corner":99,"homeSections":["continue","x"],"soundPack":"thock","wallTop":"hero"}}"""
        val got = LookFile.read(ByteArrayInputStream(zip("look.json" to m.toByteArray(), "theme.json" to theme)), File(tmp.root, "in"))
        assertEquals("Night owl", got.manifest.name)
        assertEquals(40, got.manifest.author.length)
        val l = got.manifest.look
        assertEquals(null, l.homeLayout)
        assertEquals(null, l.gridAcross)
        assertEquals(null, l.accent)
        assertEquals(null, l.homeSections)
        assertEquals("thock", l.soundPack)
        assertEquals("hero", l.wallTop)
    }

    /** A look shared when Lagoon was there brings Shore, as chosen. */
    @Test fun aLookThatNamesLagoonBringsShore() {
        val m = """{"format":"tandem-look","version":1,"name":"Dusk","look":{"soundtrack":"lagoon"}}"""
        val look = LookFile.read(ByteArrayInputStream(zip("look.json" to m.toByteArray(), "theme.json" to theme)), File(tmp.root, "in")).manifest.look
        assertEquals("shore", look.soundtrack)
        val put = look.applyTo(Look(soundtrack = "plaza"))
        assertEquals("shore", put.soundtrackId)
        assertTrue(put.soundtrackPicked)
        assertTrue(put.music)
    }

    /** The rows a home shows travel; what only this handheld can fill, and the names given to rows, never do. */
    @Test fun homeRowsTravelWithoutThePlayersOwn() {
        val rows = HomeRows.BUILT_IN.map { RowSpec(it) } + RowSpec("row-1", of = "backlog", name = "Secret name") + RowSpec("row-2", of = "smart:private-folder")
        val s = privateSettings().let { it.copy(look = HomeRows.put(it.look, rows)) }
        val shared = SharedLook.of(s.look, s, ExtrasSettings(), "theme", "theme")
        val text = LookFile.encode(LookManifest(name = "x", look = shared))
        for (word in listOf("Secret name", "private-folder")) assertFalse("$word leaked", text.contains(word))
        val put = shared.sanitized().applyTo(Look())
        assertEquals(HomeRows.BUILT_IN + "row-1", HomeRows.shown(put).map { it.id })
        // A look from before there were rows of one's own shows its rows alone, not this home's among them.
        val before = SharedLook(homeSections = listOf("systems")).sanitized().applyTo(s.look)
        assertEquals(listOf("systems"), HomeRows.shown(before).map { it.id })
    }

    @Test fun checksums() {
        val f = File(tmp.root, "a.tandem").apply { writeBytes(export()) }
        val sum = LookFile.sha256(f)
        LookFile.verify(f, sum.uppercase())
        try {
            LookFile.verify(f, "0".repeat(64))
            fail("a wrong checksum passed")
        } catch (e: LookFileException) { assertEquals(LookProblem.Mismatch, e.problem) }
    }

    // ---- Pictures ----

    @Test fun sniffsPictureSizes() {
        assertEquals(ImageSniff.Size("png", 640, 360), ImageSniff.size(ByteArrayInputStream(png(640, 360))))
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 4, 0, 0) +
            byteArrayOf(0xFF.toByte(), 0xC0.toByte(), 0, 11, 8, 0x01, 0x68, 0x02, 0x80.toByte(), 3, 0, 0, 0, 0)
        assertEquals(ImageSniff.Size("jpeg", 640, 360), ImageSniff.size(ByteArrayInputStream(jpeg)))
        val vp8x = "RIFF".toByteArray() + ByteArray(4) + "WEBPVP8X".toByteArray() + ByteArray(8) + byteArrayOf(0x7F, 0x02, 0, 0x67, 0x01, 0)
        assertEquals(ImageSniff.Size("webp", 640, 360), ImageSniff.size(ByteArrayInputStream(vp8x)))
        assertEquals(null, ImageSniff.size(ByteArrayInputStream("GIF89a.........................".toByteArray())))
    }

    /** The ids [Ids] copies from the UI's enums. */
    @Test fun idsMatchTheEnums() {
        assertEquals(HighlightStyle.entries.map { it.id }, Ids.highlight.toList())
        assertEquals(SurfaceMaterial.entries.map { it.id }, Ids.material.toList())
        assertEquals(AnimationStyle.entries.map { it.id }, Ids.motion.toList())
        assertEquals(IconStyle.entries.map { it.id }, Ids.iconStyle.toList())
        assertEquals(io.github.zahakj.tandem.ui.ArtSubject.entries.map { it.id }, Ids.artSubject.toList())
        assertEquals(BackdropStyle.entries.map { it.id }, Ids.backdrop.toList())
        assertEquals(SoundPack.entries.map { it.id }, Ids.soundPack.toList())
        // Stats is in the Journal; a look from before still names it.
        assertEquals(io.github.zahakj.tandem.ui.SystemBar.ids, Ids.bar.toList() - "stats")
    }

    companion object {
        /** The start of a PNG: enough for [ImageSniff]. */
        fun png(w: Int, h: Int): ByteArray {
            fun be(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
            return byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10) +
                be(13) + "IHDR".toByteArray() + be(w) + be(h) + byteArrayOf(8, 6, 0, 0, 0) + be(0)
        }
    }
}
