package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Backdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** The art picker's rules: what kind each picture is, where it came from, and the order it lists them in. */
class ScreenArtTest {
    @Test fun kindsComeFromTheirFolders() {
        assertEquals(ArtKind.Hero, ScreenArt.kindOf("hero", 16f / 9f))
        // SteamGridDB's 1920 x 620 and 3840 x 1240 heroes are banners.
        assertEquals(ArtKind.Banner, ScreenArt.kindOf("hero", 1920f / 620f))
        assertEquals(ArtKind.Fanart, ScreenArt.kindOf("fanart", 16f / 9f))
        assertEquals(ArtKind.Title, ScreenArt.kindOf("screenshot_title", 4f / 3f))
        assertEquals(ArtKind.Title, ScreenArt.kindOf("titlescreens", null))
        assertEquals(ArtKind.Shot, ScreenArt.kindOf("screenshot_gameplay", null))
        assertEquals(ArtKind.Box, ScreenArt.kindOf("icon", 1f))
        assertEquals(ArtKind.Box, ScreenArt.kindOf("Covers", 1f))
        assertEquals(ArtKind.Front, ScreenArt.kindOf("box2dfront", 0.6f))
        assertEquals(ArtKind.Logo, ScreenArt.kindOf("wheel", 3f))
        assertEquals(ArtKind.Other, ScreenArt.kindOf("misc", 1f))
        assertEquals(ArtKind.Yours, ScreenArt.kindOf("switch", 1f, yours = true))
    }

    @Test fun kindsWeighAsArtPickWeighsThem() {
        assertEquals(Backdrop.Kind.Key, ArtKind.Banner.backdrop)
        assertEquals(Backdrop.Kind.Key, ArtKind.Yours.backdrop)
        assertEquals(Backdrop.Kind.Title, ArtKind.Title.backdrop)
        assertEquals(Backdrop.Kind.Play, ArtKind.Shot.backdrop)
        assertEquals(Backdrop.Kind.Box, ArtKind.Front.backdrop)
    }

    @Test fun whereAPictureCameFrom() {
        assertEquals(ArtOrigin.Source("SteamGridDb"), ScreenArt.originOf("SteamGridDb", yours = false, downloaded = true))
        assertEquals(ArtOrigin.Yours, ScreenArt.originOf(Media.FROM_DEVICE, yours = false, downloaded = true))
        assertEquals(ArtOrigin.Yours, ScreenArt.originOf(null, yours = true, downloaded = false))
        // Downloaded by a Tandem from before sources were noted, or left in a folder by the user or another front end.
        assertEquals(ArtOrigin.Download, ScreenArt.originOf(null, yours = false, downloaded = true))
        assertEquals(ArtOrigin.Folder, ScreenArt.originOf("", yours = false, downloaded = false))
    }

    @Test fun pictureThatFillScreensComeFirstAndTheBiggestLeadsItsKind() {
        fun o(name: String, kind: ArtKind, w: Int, h: Int) = ArtOption(File("/a/$name.png"), kind, w, h, ArtOrigin.Folder)
        val list = listOf(
            o("box", ArtKind.Box, 1024, 1024), o("logo", ArtKind.Logo, 1200, 400), o("small-hero", ArtKind.Banner, 1920, 620),
            o("shot", ArtKind.Shot, 1920, 1080), o("big-hero", ArtKind.Banner, 2560, 827), o("key", ArtKind.Hero, 1920, 1080),
            o("mine", ArtKind.Yours, 800, 600),
        )
        assertEquals(listOf("mine", "key", "big-hero", "small-hero", "shot", "box", "logo"), ScreenArt.sorted(list).map { it.file.nameWithoutExtension })
    }

    @Test fun sizesReadAsTheyAre() {
        assertEquals("2560×827", ScreenArt.sizeLabel(ArtOption(File("a"), ArtKind.Hero, 2560, 827, ArtOrigin.Folder)))
        assertNull(ScreenArt.sizeLabel(ArtOption(File("a"), ArtKind.Hero, 0, 0, ArtOrigin.Folder)))
    }

    @Test fun aSwitch2GameGetsItsOwnCase() {
        val switch = Packaging.of(listOf("switch"))!!
        val two = Packaging.of(listOf("switch2", "switch"))!!
        assertEquals("switch", switch.key)
        assertEquals("switch2", two.key)
        // The same tall case, its own band.
        assertEquals(switch.coverRatio, two.coverRatio, 0.0001f)
        assert(switch.band != two.band)
        // A Switch 2 game's ids name its own system first; a Switch game's never do.
        assertEquals("switch", Packaging.of(listOf("switch", "switch"))!!.key)
        assert(ScrapeSystems.portraitBox(listOf("switch")))
        assert(!ScrapeSystems.portraitBox(listOf("snes")))
    }
}
