package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which picture covers a screen, and when one too small is shown whole instead (ArtPick, ContainedArt). */
class ArtFitTest {
    // The Thor's screens, and the kinds' weights (Backdrop.Kind).
    private val bottomW = 1240
    private val bottomH = 1080
    private val topW = 1920
    private val topH = 1080
    private val key = 1f
    private val title = 0.62f
    private val play = 0.56f
    private val box = 0.4f

    @Test fun aBannerStretchedSoftLosesToASharpShotOnTheBottomScreen() {
        // An older Tandem's 1280 x 413 hero would be blown up 2.6x to cover the bottom screen.
        assertTrue(ArtFit.coverZoom(1280, 413, bottomW, bottomH) > 2.5f)
        val hero = ArtFit.score(key, 1280, 413, bottomW, bottomH, strict = true)
        val shot = ArtFit.score(play, 1920, 1080, bottomW, bottomH, strict = true)
        assertTrue(shot > hero * 1.5f)
    }

    @Test fun keyArtKeptAtTodaysSizeStillLeads() {
        // A 3840 x 1240 SteamGridDB hero, kept at 2560 x 827: within 1.5x, so it beats the screenshots on the bottom
        // screen too (the owner found key art cropped there looks better than a title screen or a gameplay shot).
        val hero = ArtFit.score(key, 2560, 827, bottomW, bottomH, strict = true)
        assertTrue(ArtFit.coverZoom(2560, 827, bottomW, bottomH) <= ArtFit.SOFT)
        assertTrue(hero > ArtFit.score(title, 1920, 1080, bottomW, bottomH, strict = true))
        assertTrue(hero > ArtFit.score(play, 1920, 1080, bottomW, bottomH, strict = true))
    }

    @Test fun theTopScreenKeepsItsChoice() {
        // A 1920 x 620 hero on the top screen against a title screen: as before, the key art.
        val hero = ArtFit.score(key, 1920, 620, topW, topH, strict = false)
        assertTrue(hero > ArtFit.score(title, 1920, 1080, topW, topH, strict = false))
    }

    @Test fun aSharpBoxBeatsASoftBox() {
        val old = ArtFit.score(box, 640, 640, bottomW, bottomH, strict = true)
        val now = ArtFit.score(box, 1024, 1024, bottomW, bottomH, strict = true)
        assertTrue(now > old)
    }

    @Test fun tooSmallPicturesAreShownWholeAndNeverBlownUpPastTheLimit() {
        // The old hero fits the bottom screen's width: a band 1240 wide, not enlarged at all.
        assertEquals(1240 to 400, ArtFit.containSize(1280, 413, bottomW, bottomH))
        // A 640 box would need 1.69x to fill the height; it stops at 1.5x.
        assertEquals(960 to 960, ArtFit.containSize(640, 640, bottomW, bottomH))
        // A tiny picture: 1.5x, centred in the space.
        assertEquals(300 to 150, ArtFit.containSize(200, 100, bottomW, bottomH))
        assertFalse(ArtFit.coverZoom(1920, 1080, bottomW, bottomH) > ArtFit.SOFT)
        assertEquals(0f, ArtFit.score(key, 0, 0, bottomW, bottomH, strict = true))
    }

    // What a person would pick, from what the owner saw on the Thor: a big hero for Star Fox and Octopath Traveler II
    // (cropped, but sharp and real key art), a screenshot that fills the screen for Splatoon Raiders (whose only hero
    // was a small banner that showed as a thin band).
    private fun pick(vararg c: Triple<Float, Int, Int>, strict: Boolean = true) =
        ArtFit.best(c.toList(), if (strict) bottomW else topW, if (strict) bottomH else topH, strict)

    @Test fun aBigHeroBeatsAFittingScreenshotOrTitleScreen() {
        val hero = Triple(key, 2560, 827)
        assertEquals(2, pick(Triple(title, 1920, 1080), Triple(play, 1920, 1080), hero, Triple(box, 1024, 1024)))
        assertEquals(0, pick(hero, Triple(title, 1280, 720), Triple(play, 1280, 720)))
    }

    @Test fun aSmallBannerLosesToArtThatFillsTheBottomScreen() {
        val banner = Triple(key, 1920, 620)
        assertEquals(1, pick(banner, Triple(play, 1920, 1080)))
        assertEquals(1, pick(banner, Triple(title, 1280, 720)))
        // Fitting 16:9 key art at a high resolution, over the banner of the same kind.
        assertEquals(1, pick(banner, Triple(key, 1920, 1080)))
        // The banner is still the pick when all else is a tiny screenshot.
        assertEquals(0, pick(banner, Triple(play, 256, 224)))
    }

    @Test fun neverASmallPictureWhenABigOneOfTheSameKindIsThere() {
        assertEquals(1, pick(Triple(key, 1280, 413), Triple(key, 2560, 827)))
        assertEquals(0, pick(Triple(key, 2560, 827), Triple(key, 1280, 413)))
        assertEquals(1, pick(Triple(play, 640, 480), Triple(play, 1920, 1080)))
        assertEquals(1, pick(Triple(title, 960, 720), Triple(title, 1920, 1080)))
        assertEquals(1, pick(Triple(box, 512, 512), Triple(box, 1024, 1024)))
        // On the top screen too.
        assertEquals(1, pick(Triple(key, 1920, 620), Triple(key, 2560, 827), strict = false))
        assertEquals(1, pick(Triple(play, 640, 480), Triple(play, 1920, 1080), strict = false))
    }

    @Test fun nothingReadableIsNoPick() {
        assertEquals(-1, pick(Triple(key, 0, 0)))
        assertEquals(-1, pick())
    }

    @Test fun aSlimWindowShowsWhatIsWorthSeeing() {
        // As wide as the picture: the middle needs nothing, a subject at the right edge needs all the room to the left.
        assertEquals(0f, ArtFit.slide(1.8f, 1.8f, 0.6f, 0f, 0f), 0.001f)
        assertEquals(-1f, ArtFit.slide(1.8f, 1.8f, 0.6f, 0f, 1f), 0.001f)
        assertEquals(1f, ArtFit.slide(1.8f, 1.8f, 0.6f, 0f, -1f), 0.001f)
        // A banner twice as wide, already cropped to its right end: the same end again.
        assertEquals(-1f, ArtFit.slide(3.6f, 1.8f, 0.6f, 1f, 1f), 0.001f)
        // Taller than the window: nothing beyond its sides, so nothing to slide for.
        assertEquals(0f, ArtFit.slide(0.7f, 1.8f, 0.6f, 0f, 0f), 0.001f)
        assertEquals(0f, ArtFit.slide(1.8f, 1.8f, 1f, 0f, 1f), 0.001f)
    }
}
