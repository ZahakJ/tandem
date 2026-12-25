package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.IconLook
import io.github.zahakj.tandem.data.IconWear
import io.github.zahakj.tandem.data.IconWears
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.SystemArt
import io.github.zahakj.tandem.data.WebKind
import io.github.zahakj.tandem.data.WebOption
import io.github.zahakj.tandem.data.WebSource
import io.github.zahakj.tandem.data.icons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A look's card and the home it gives show the same system icons. Both draw from IconWears.of with the look that
 * choosing the card gives, so this asks that look, from homes that had every kind of icon art on already: a look that
 * names its art gets it whatever was on before, a theme keeps the art that was on, and a system with a choice of its
 * own keeps that under any of them.
 */
class IconWearTest {
    private val photo = WebOption(WebSource.ScreenScraper, WebKind.Photo)
    private val logo = WebOption(WebSource.RetroArch, WebKind.Icon)
    private val web = listOf(photo, logo)
    private val pack = "pack:someone"

    /** The home's icon for a system under [look]: what SystemIcon and the miniature both ask (ThemePacks.wear). */
    private fun wears(look: Look, own: FolderStyle? = null, grid: Boolean = false): IconWear =
        IconWears.of(look.icons(), own, grid, web) { it == pack }

    /** Homes with icon art already on, one source at a time and all at once. */
    private val dirty: List<Look> = listOf(
        Look(),
        Look(systemArt = SystemArt.PHOTOS),
        Look(artSet = ArtSet.Neon.id),
        Look(iconPack = pack),
        Look(iconPack = ThemePacks.ICONS_DRAWN, iconStyle = IconStyle.Rune.id),
        Look(theme = pack, iconPack = "auto"),
        Look(systemArt = SystemArt.LOGOS, artSet = ArtSet.Mono.id, iconPack = pack, iconStyle = IconStyle.Chrome.id),
    )

    private val looks = StarterLooks.all + StudioLooks.own

    /** What each look's card promises: its art set, else its drawn style. */
    private val promised: Map<String, IconWear> = mapOf(
        "candy" to IconWear.Set(ArtSet.Pastel.id), "neon" to IconWear.Set(ArtSet.Neon.id), "paper" to IconWear.Set(ArtSet.Paper.id),
        "mono" to IconWear.Set(ArtSet.Mono.id), "pixel" to IconWear.Drawn("pixel"), "stars" to IconWear.Drawn("chrome"),
        "dusk" to IconWear.Drawn("sticker"), "glacier" to IconWear.Drawn("flat"), "arcade" to IconWear.Drawn("neon"),
        "meadow" to IconWear.Drawn("sticker"), "lagoon" to IconWear.Drawn("bubble"), "pocket" to IconWear.Drawn("lcd"),
    )

    @Test fun everyLookIsListed() = assertEquals(looks.map { it.id }.toSet(), promised.keys)

    @Test fun aLookGivesItsOwnArtWhateverWasOnBefore() {
        for (s in looks) for (before in dirty) for (grid in listOf(false, true)) {
            assertEquals("${s.id} over $before", promised[s.id], wears(s.change(before), grid = grid))
        }
    }

    @Test fun aLookPutOnTwiceIsTheSameLook() {
        for (s in looks) for (before in dirty) assertEquals(s.id, s.change(before), s.change(s.change(before)))
    }

    @Test fun aThemeCardKeepsTheArtThatWasOnFromEveryStart() {
        // A built-in theme's card draws the look that themeWorn gives, and choosing it puts that look on: the theme
        // alone changes. The art sources stay, and so does what a system wears, on the icon grid and off it, except
        // art that was the old theme pack's own. Discover also drops the accent, which no icon reads.
        for (t in BuiltInThemes.list) for (before in dirty) for (grid in listOf(false, true)) {
            val after = themeWorn(before, t.id)
            assertEquals("${t.id} over $before", before.copy(theme = t.id), after)
            val was = wears(before, grid = grid)
            val now = wears(after, grid = grid)
            if (was == IconWear.Pack(pack) && before.iconPack == "auto") assertEquals(IconWear.Drawn(before.iconStyle), now)
            else assertEquals("${t.id} over $before", was, now)
            assertEquals(now, wears(after.copy(accent = null), grid = grid))
        }
    }

    @Test fun aThemeCardShowsASystemsOwnChoice() {
        val ownSet = FolderStyle.DEFAULT.copy(artSet = ArtSet.Paper.id)
        for (t in BuiltInThemes.list) for (before in dirty) {
            assertEquals(IconWear.Set(ArtSet.Paper.id), wears(themeWorn(before, t.id), ownSet))
        }
    }

    @Test fun aSystemsOwnChoiceStaysUnderEveryLook() {
        val ownWeb = FolderStyle.DEFAULT.copy(webIcon = logo.id)
        val ownSet = FolderStyle.DEFAULT.copy(artSet = ArtSet.Paper.id)
        val ownPicture = FolderStyle.DEFAULT.copy(icon = FolderStyle.ICON_FILE, iconFile = "/x.png")
        for (s in looks) for (before in dirty) {
            val after = s.change(before)
            assertEquals(IconWear.Web(logo), wears(after, ownWeb))
            assertEquals(IconWear.Set(ArtSet.Paper.id), wears(after, ownSet))
            // A tile's own design shows on the icon grid; the other homes draw the system's art.
            assertEquals(IconWear.Own(FolderStyle.ICON_FILE), wears(after, ownPicture, grid = true))
            assertEquals(promised[s.id], wears(after, ownPicture, grid = false))
        }
    }

    @Test fun theSourcesComeInOneOrder() {
        val all = IconLook(SystemArt.PHOTOS, ArtSet.Neon.id, pack, IconStyle.Flat.id, "oled")
        assertEquals(IconWear.Web(photo), IconWears.of(all, null, false, web) { true })
        assertEquals(IconWear.Set(ArtSet.Neon.id), IconWears.of(all, null, false, emptyList()) { true })
        assertEquals(IconWear.Set(ArtSet.Neon.id), IconWears.of(all.copy(systemArt = null), null, false, web) { true })
        assertEquals(IconWear.Pack(pack), IconWears.of(all.copy(systemArt = null, artSet = null), null, false, web) { true })
        assertEquals(IconWear.Drawn("flat"), IconWears.of(all.copy(systemArt = null, artSet = null), null, false, web) { false })
        assertEquals(IconWear.Drawn(null), IconWears.of(IconLook(null, null, "auto", null, "oled"), null, false, web) { false })
    }

    @Test fun iconArtPutsAnOptionOnAsALookDoes() {
        // Icon art's own options: each is what the home wears once it is chosen, from any start.
        for (before in dirty) {
            assertEquals(IconWear.Set(ArtSet.Paper.id), wears(IconArt.put(before, IconArt.set(ArtSet.Paper.id))))
            assertEquals(IconWear.Drawn("lcd"), wears(IconArt.put(before, IconArt.drawn("lcd"))))
            assertEquals(IconWear.Pack(pack), wears(IconArt.put(before, IconArt.pack(pack))))
            assertTrue(wears(IconArt.put(before, IconArt.web(SystemArt.PHOTOS))) is IconWear.Web)
        }
    }
}
