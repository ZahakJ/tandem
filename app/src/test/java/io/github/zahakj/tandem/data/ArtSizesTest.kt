package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sizes art is kept at, how SteamGridDB's pictures are ordered, and which saved pictures are worth fetching again. */
class ArtSizesTest {
    private fun img(w: Int, h: Int, tag: String = "${w}x$h", lang: String = "") =
        SteamGridDb.Image("https://cdn/$tag.png", "https://cdn/t/$tag.png", w, h, lang)

    private fun tags(images: List<SteamGridDb.Image>) = images.map { it.url.substringAfterLast('/').substringBefore('.') }

    @Test fun keptSizesCoverTheirBiggestUse() {
        // A screenshot fills the 1920 x 1080 top screen, a 3:1 hero covers its 1080 rows within 1.3x, the box is 1024.
        assertEquals(1920, MediaKind.Gameplay.maxPx)
        assertEquals(1920, MediaKind.Title.maxPx)
        assertTrue(1080f / (MediaKind.Hero.maxPx / (3840f / 1240f)) <= 1.35f)
        assertEquals(1024, MediaKind.Box.maxPx)
        assertTrue(MediaKind.Logo.maxPx >= 1000)
        for (k in MediaKind.entries) assertTrue("$k never shrinks", k.maxPx >= k.oldMaxPx)
    }

    @Test fun heroesWidestFirst() {
        val got = SteamGridDb.ranked(MediaKind.Hero, listOf(img(1920, 620, "a"), img(3840, 1240, "b"), img(1600, 650, "c"), img(1920, 620, "d")))
        assertEquals(listOf("b", "a", "d", "c"), got.map { it.url.substringAfterLast('/').substringBefore('.') })
    }

    @Test fun gridsBiggestFirstKeepingVotesAmongEqualSizes() {
        val got = SteamGridDb.ranked(MediaKind.Box, listOf(img(512, 512, "top-voted"), img(1024, 1024, "big"), img(512, 512, "next")))
        assertEquals(listOf("big", "top-voted", "next"), got.map { it.url.substringAfterLast('/').substringBefore('.') })
    }

    @Test fun theChosenLanguageComesBeforeSize() {
        val images = listOf(img(1024, 1024, "en-big", "en"), img(512, 512, "ja-small", "ja"), img(1024, 1024, "fr-big", "fr"))
        assertEquals(listOf("ja-small", "fr-big", "en-big"), tags(SteamGridDb.ranked(MediaKind.Box, images, listOf("ja", "fr", "en"))))
    }

    @Test fun sizeDecidesWithinOneLanguage() {
        val images = listOf(img(512, 512, "ja-small", "ja"), img(1024, 1024, "ja-big", "ja"), img(1024, 1024, "en", "en"))
        assertEquals(listOf("ja-big", "ja-small", "en"), tags(SteamGridDb.ranked(MediaKind.Box, images, listOf("ja", "en"))))
    }

    @Test fun otherLanguagesAndNoneComeLastButStayOffered() {
        val images = listOf(img(1024, 1024, "ru", "ru"), img(512, 512, "none"), img(512, 512, "en", "en"))
        assertEquals(listOf("en", "ru", "none"), tags(SteamGridDb.ranked(MediaKind.Box, images, listOf("en"))))
    }

    @Test fun sizesPastWhatIsKeptCountAsTheSame() {
        // Both logos are bigger than the 1200 kept: SteamGridDB's own order (its votes) decides, not the pixel count.
        val got = SteamGridDb.ranked(MediaKind.Logo, listOf(img(1300, 400, "voted"), img(4000, 1500, "huge"), img(600, 200, "small")))
        assertEquals(listOf("voted", "huge", "small"), got.map { it.url.substringAfterLast('/').substringBefore('.') })
    }

    @Test fun picturesShrunkByAnOlderTandemAreFoundAgain() {
        assertTrue(MediaKind.Box.shrunkBefore(640, 640))
        assertTrue(MediaKind.Box.shrunkBefore(639, 452)) // scaling rounds down
        assertTrue(MediaKind.Hero.shrunkBefore(1280, 413))
        assertTrue(MediaKind.Gameplay.shrunkBefore(960, 540))
        assertTrue(MediaKind.Logo.shrunkBefore(800, 310))
        // Small to begin with (asking again brings the same one), already big, or unreadable: left alone.
        assertFalse(MediaKind.Box.shrunkBefore(512, 512))
        assertFalse(MediaKind.Hero.shrunkBefore(2560, 827))
        assertFalse(MediaKind.Hero.shrunkBefore(0, 0))
        assertFalse(MediaKind.Video.shrunkBefore(1280, 720))
        assertFalse(MediaKind.Front.shrunkBefore(900, 640))
    }
}
