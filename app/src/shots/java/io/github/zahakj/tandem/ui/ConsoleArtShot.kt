package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.ArtSets
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The drawn consoles (ConsoleArt.kt) on contact sheets: every icon style and art set on a dark and a light theme, the
 * plain silhouettes they replace, what else a picture can show, and the icon grid's tiles. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ConsoleArtShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "consoles").apply { mkdirs() }
    private val first = listOf("nes", "snes", "n64", "gc", "switch", "gb", "gba", "n3ds", "psx", "ps2", "psp", "dreamcast")
    private fun short(id: String) = Platforms.all(ApplicationProvider.getApplicationContext()).first { it.id == id }.shortName

    @After fun tidy() { SetSystem.plain = false }

    private fun shoot(name: String, bg: Color, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize().background(bg).padding(16.dp)) { content() } } } }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable private fun Name(text: String, ink: Color) = Text(text, Modifier.width(96.dp), color = ink, fontSize = 17.sp, maxLines = 1)

    private fun styles(theme: ThemeSpec, before: Boolean) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        shoot("styles-${if (before) "before" else "after"}-${theme.id}", theme.background) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (style in IconStyle.entries) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Name(style.id, theme.text)
                    for (id in first) DrawnIcon(short(id), Devices.of(id), theme.accents[(id.hashCode() and 0x7fffffff) % theme.accents.size], 106.dp, style = style, theme = theme, system = id.takeIf { !before })
                    // As small as it gets, with no name under it.
                    if (!before) for (id in listOf("gc", "ps2")) DrawnIcon(short(id), Devices.of(id), theme.accents[(id.hashCode() and 0x7fffffff) % theme.accents.size], 48.dp, style = style, theme = theme, system = id, showLabel = false)
                }
            }
        }
    }
    @Test fun stylesDark() = styles(BuiltInThemes.PastelNight, false)
    @Test fun stylesLight() = styles(BuiltInThemes.Paper, false)
    @Test fun stylesDarkBefore() = styles(BuiltInThemes.PastelNight, true)
    @Test fun stylesLightBefore() = styles(BuiltInThemes.Paper, true)

    private fun sets(theme: ThemeSpec, before: Boolean) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        SetSystem.plain = before
        shoot("sets-${if (before) "before" else "after"}-${theme.id}", theme.background) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (set in ArtSets.ids) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Name(set, theme.text)
                        for (id in first) Box(Modifier.size(130.dp).clip(RoundedCornerShape(18.dp))) { SetIconPreview(set, id, short(id), tone = SetTone.of(theme)) }
                    }
                }
                // One wide picture a set for four machines: the same scene still, the machine new.
                val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
                for (ids in listOf(listOf("nes", "ps2"), listOf("n3ds", "dreamcast"))) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (id in ids) for (set in ArtSets.ids) Canvas(Modifier.size(225.dp, 126.dp).clip(RoundedCornerShape(12.dp))) { paintSetHero(set, SetSystem.of(id), SetTone.of(theme), SetFonts.get(ctx)) }
                }
            }
        }
    }
    @Test fun setsDark() = sets(BuiltInThemes.PastelNight, false)
    @Test fun setsLight() = sets(BuiltInThemes.Paper, false)
    @Test fun setsDarkBefore() = sets(BuiltInThemes.PastelNight, true)
    @Test fun setsLightBefore() = sets(BuiltInThemes.Paper, true)

    /** A part of all the systems, large on the icon grid's tile and small in three styles without a name. */
    private fun sheet(name: String, ids: List<String>, subject: ArtSubject = ArtSubject.Machine) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        val t = BuiltInThemes.PastelNight
        shoot("sheet-$name", t.background) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in ids.chunked(8)) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (id in row) Row(Modifier.width(222.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DrawnIcon(short(id), Devices.of(id), SystemColors.of(id), 168.dp, style = IconStyle.Bubble, theme = t, system = id, subject = subject)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (style in listOf(IconStyle.Bubble, IconStyle.Neon, IconStyle.Lcd)) DrawnIcon(short(id), Devices.of(id), SystemColors.of(id), 48.dp, style = style, theme = t, showLabel = false, system = id, subject = subject)
                        }
                    }
                }
            }
        }
    }
    private val home = "wii wiiu switch2 gbc nds virtualboy ps3 ps4 psvita genesis mastersystem gamegear saturn segacd sega32x xbox xbox360 arcade neogeo pcengine atari2600 wonderswan ngpc c64 msx amiga dos windows android".split(' ')
    @Test fun sheetFirst() = sheet("first", first + listOf("switch", "n64", "ps2"))
    @Test fun sheetHome() = sheet("home", home)
    private val rare = "fds pokemini gameandwatch sg1000 pico naomi atomiswave model3 stv neogeocd ngp pcenginecd supergrafx pcfx atari5200 atari7800 atarijaguar atarilynx 3do cdimono1 colecovision intellivision vectrex channelf odyssey2 vc4000 arcadia megaduck supervision wonderswancolor uzebox".split(' ')
    private val all by lazy { Platforms.all(ApplicationProvider.getApplicationContext()).map { it.id } }
    private val desk by lazy { all - first.toSet() - home.toSet() - rare.toSet() }
    private val pads by lazy { (first + home + rare + desk).filter { ConsoleArt.has(it, ArtSubject.Controller) } }
    @Test fun sheetRare() = sheet("rare", rare)
    @Test fun sheetDesk() = sheet("desk", desk)
    @Test fun sheetGamesOne() = sheet("games-1", (first + home + rare + desk).take(40), ArtSubject.Games)
    @Test fun sheetGamesTwo() = sheet("games-2", (first + home + rare + desk).drop(40).take(40), ArtSubject.Games)
    @Test fun sheetGamesThree() = sheet("games-3", (first + home + rare + desk).drop(80), ArtSubject.Games)
    @Test fun sheetPadsOne() = sheet("pads-1", pads.take(32), ArtSubject.Controller)
    @Test fun sheetPadsTwo() = sheet("pads-2", pads.drop(32), ArtSubject.Controller)

    @Test fun subjects() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        val t = BuiltInThemes.PastelNight
        shoot("subjects", t.background) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                for (subject in ArtSubject.entries) for (style in listOf(IconStyle.Bubble, IconStyle.Sticker)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Name(subject.id, t.text)
                    for (id in first) Box(Modifier.size(136.dp)) { if (ConsoleArt.has(id, subject)) DrawnIcon(short(id), Devices.of(id), SystemColors.of(id), 136.dp, style = style, theme = t, system = id, subject = subject) }
                }
            }
        }
    }

    /** The icon grid itself with twelve systems, its tiles as [tiles] says. */
    private fun grid(name: String, tiles: String?, theme: String = "pastel-night") {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        Lang.choose("en")
        val roms = File(dir, "roms").apply { mkdirs() }
        Libraries.all = first.map { id ->
            val p = Platforms.all(ctx).first { it.id == id }
            PlatformLibrary(p, listOf(Game(p, File("/sdcard/ROMs/$id/Coral Quest.bin"), "Coral Quest", null)), ArtIndex(listOf(id), false, listOf(roms), roms))
        }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(theme = theme, homeLayout = "grid", gridScroll = "horizontal", gridRows = 3, tileArt = tiles)) }
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                Themes.Driver()
                TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) { HomeScreen(Libraries.all.orEmpty()) } }
            }
        }
        repeat(40) { rule.mainClock.advanceTimeBy(150); rule.waitForIdle(); Thread.sleep(20) }
        File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun gridLetters() = grid("grid-before", null)
    @Test fun gridMachine() = grid("grid-machine", "machine")
    @Test fun gridNamed() = grid("grid-named", "named")
    @Test fun gridNamedLight() = grid("grid-named-paper", "named", "paper")
    /** Heroes of [set]: one of each place, and some that share one. */
    private fun heroes(name: String, set: String, ids: List<String>, theme: ThemeSpec = BuiltInThemes.PastelNight) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Store.updateSettings { it.copy(look = it.look.copy(theme = theme.id)) }
        shoot("heroes-$name", theme.background) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in ids.chunked(5)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (id in row) Box(Modifier.size(368.dp, 207.dp).clip(RoundedCornerShape(12.dp))) { SetHeroPreview(set, id, short(id), logo = false) } }
            }
        }
    }
    private val every = "atari2600 nes snes psx gc wii ps3 gb gba switch arcade c64 dos pico8 doom quake quake2 cavestory cannonball flashback easyrpg scummvm flash moonlight videos".split(' ')
    private val kin = "genesis n64 dreamcast ps2 xbox saturn xbox360 ps4 psp nds psvita n3ds gbc switch2 neogeo pcengine intellivision vectrex amiga zxspectrum msx apple2 books virtualboy gameandwatch".split(' ')
    @Test fun heroesPastel() = heroes("pastel", ArtSets.PASTEL, every)
    @Test fun heroesPastelKin() = heroes("pastel-kin", ArtSets.PASTEL, kin)
    @Test fun heroesNeon() = heroes("neon", ArtSets.NEON, every)
    @Test fun heroesPaper() = heroes("paper", ArtSets.PAPER, every, BuiltInThemes.Paper)
    @Test fun heroesMono() = heroes("mono", ArtSets.MONO, every)

    /** Tandem's own app symbols, large. */
    @Test fun appSymbols() = shoot("symbols", BuiltInThemes.PastelNight.background) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in TIcon.entries.chunked(9)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in row) androidx.compose.foundation.Canvas(Modifier.size(196.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF8A5CE0))) { val s = size.width * 0.8f; translate(size.width * 0.1f, size.width * 0.1f) { drawTIcon(i, s, Color.White, Color(0xFF8A5CE0)) } }
            }
        }
    }

    /** The pictures beside the settings' options, as Settings and the Studio show them. */
    @Test fun options() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Store.updateSettings { it.copy(look = it.look.copy(tileArt = "named")) }
        shoot("options", BuiltInThemes.PastelNight.background) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                for (look in listOf(Store.allSettings.look, Store.allSettings.look.copy(artSet = ArtSets.NEON))) for (row in listOfNotNull(IconArt.tiles(look, BuiltInThemes.PastelNight), IconArt.drawings(look, BuiltInThemes.PastelNight))) {
                    Text("${row.label} · ${row.value}", color = Color.White, fontSize = 20.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for ((id, name) in row.options.orEmpty()) Column { Box(Modifier.size(300.dp, 110.dp)) { row.optionLook!!(id) }; Text(name, color = Color.White, fontSize = 17.sp) }
                    }
                }
            }
        }
    }

    /** How long the pictures take: every machine the first time, and again from the cache. */
    @Test fun cost() {
        val pics = ConsoleArt.ids.map { ConsoleArt.of(it)!! }
        val holds = pics.map { SketchHold() }
        fun run() = pics.mapIndexed { i, s -> val t = System.nanoTime(); holds[i].get(s, "cost", 128, 96) { SketchLook.Real(Color.Black, Color.White) }; (System.nanoTime() - t) / 1000 }.sorted()
        // Warm the machine up with another look first.
        for (s in pics) SketchCache.of(s, "warm", 128, 96) { SketchLook.Real(Color.Black, Color.White) }
        val first = run(); val again = run()
        val bytes = pics.sumOf { s -> SketchCache.of(s, "cost", 128, 96) { SketchLook.Real(Color.Black, Color.White) }.let { it.width * it.height * 4 } }
        File(dir, "cost.txt").writeText("${pics.size} machines at 128 px, microseconds: drawn median ${first[pics.size / 2]}, slowest ${first.last()}, all ${first.sum()}; held median ${again[pics.size / 2]}; all pictures ${bytes / 1024} KB\n")
    }
}
