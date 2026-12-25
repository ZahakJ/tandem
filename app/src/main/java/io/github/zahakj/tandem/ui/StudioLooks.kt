package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GalleryEntry
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.SetupStore
import io.github.zahakj.tandem.data.Store

/*
 * What the Studio's Discover and Setups tabs hold (Studio.kt), as plain lists its buttons and its deck both read.
 *
 * Discover's rails: Tandem's own looks (the six of StarterLooks and six more below), the built-in themes, the theme
 * packs, and the community gallery. The gallery rail lists only what Get a look last fetched (its cached list): the
 * Studio asks the network for nothing, so private mode and a handheld that is offline see the same Discover. A card
 * with a [Card.change] is tried on the home as the highlight rests on it; the others open something.
 *
 * The six looks here are put together from what ships with Tandem: a built-in theme by its id, an accent, a drawn
 * backdrop, an icon style, a highlight, a surface, and the small dials. A theme id this Tandem doesn't have falls
 * back to the default theme (Themes.byId), so a look never breaks.
 */
object StudioLooks {
    @androidx.compose.runtime.Immutable
    class Card(
        val key: String,
        val name: String,
        /** A line under the name on the card. */
        val sub: String,
        /** What the deck says about it while it is in focus. */
        val detail: String = "",
        /** The theme of the home it gives, over the look in use; null for a card that is a door (a glyph). */
        val spec: ((Look) -> ThemeSpec)? = null,
        val glyph: Glyph = Glyph.Sparkle,
        /** The look with it on; null for a door. */
        val change: ((Look) -> Look)? = null,
        val open: (() -> Unit)? = null,
    ) {
        private var specLook: Look? = null
        private var specMade: ThemeSpec? = null

        /**
         * Its miniature's theme over [look], kept from the last time: a card scrolled back into sight during a held
         * D-pad doesn't resolve its theme again.
         */
        fun specFor(look: Look): ThemeSpec? {
            val make = spec ?: return null
            specMade?.takeIf { specLook == look }?.let { return it }
            return make(look).also { specMade = it; specLook = look }
        }

        /** The look in use is this one already. */
        fun inUse(look: Look): Boolean = change?.let { it(look) == look } ?: false
    }

    @androidx.compose.runtime.Immutable
    class Rail(val id: String, val title: String, val cards: List<Card>)

    class SetupCard(
        val key: String,
        val name: String,
        val kind: String,
        val color: Color,
        /** The layout its sketch draws, in [look]'s own theme when it has one. */
        val layout: String,
        val look: Look? = null,
        /** The theme its sketch is drawn in when it brings one and [look] doesn't say: a starter that puts a pack on. */
        val theme: ThemeSpec? = null,
        val sketch: Boolean = false,
        val glyph: Glyph? = null,
        val detail: String = "",
        val inUse: () -> Boolean = { false },
        val press: (Context) -> Unit,
    )

    /** The small dials a whole look sets itself, back to the theme's: a look tried after another starts clean. */
    private fun Look.plain() = copy(font = null, corner = null, highlightThickness = null, focusScale = null)

    private fun Look.dress(
        theme: String, accent: String, wall: String, iconStyle: String, highlight: String, material: String,
        thickness: Float? = null, corner: Float? = null, font: String? = null, artSet: String? = null,
    ) = copy(
        theme = theme, accent = accent, highlightColor = "accent", wallTop = wall, wallBottom = wall,
        highlight = highlight, material = material, highlightThickness = thickness, focusScale = null, corner = corner, font = font,
    ).withArt(artSet, iconStyle)

    /** Six more looks of Tandem's own, each its own mood. */
    val own: List<StarterLook> = listOf(
        StarterLook("dusk", R.string.studio_look_dusk, R.string.studio_look_dusk_blurb) {
            it.dress("hearth", "#FF9F6B", "fireflies", "sticker", "glow", "frosted", corner = 22f)
        },
        StarterLook("glacier", R.string.studio_look_glacier, R.string.studio_look_glacier_blurb) {
            it.dress("mist", "#2F8FD0", "waves", "flat", "outline", "frosted", thickness = 2f, corner = 14f, font = "clean")
        },
        StarterLook("arcade", R.string.studio_look_arcade, R.string.studio_look_arcade_blurb) {
            it.dress("oled", "#FFD23F", "marquee", "neon", "pulse", "outlined", thickness = 3f, corner = 8f, font = "narrow")
        },
        StarterLook("meadow", R.string.studio_look_meadow, R.string.studio_look_meadow_blurb) {
            it.dress("paper", "#3F9B57", "meadow", "sticker", "lift", "solid", corner = 20f)
        },
        StarterLook("lagoon", R.string.studio_look_lagoon, R.string.studio_look_lagoon_blurb) {
            it.dress("pastel-night", "#3FD5C8", "bubbles", "bubble", "glow", "frosted", corner = 26f)
        },
        StarterLook("pocket", R.string.studio_look_pocket, R.string.studio_look_pocket_blurb) {
            it.dress("oled", "#9BBC0F", "lcd", "lcd", "outline", "outlined", thickness = 3f, corner = 4f, font = "terminal")
        },
    )

    /** The gallery's looks as Get a look last saw them (read from its cache when the Studio opens; never fetched here). */
    var gallery by mutableStateOf<List<GalleryEntry>>(emptyList())
        internal set

    /**
     * A theme put on from Discover comes with its own accent: a colour of your own would hide the very thing the
     * card shows. B and Before bring that colour back, and so does Undo once the theme is kept.
     */
    private fun worn(look: Look, id: String) = themeWorn(look, id).copy(accent = null)

    private var listed: List<Rail>? = null
    private var listedPacks: List<ThemePack>? = null
    private var listedGallery: List<GalleryEntry>? = null
    private var listedIn: String? = null

    /**
     * Discover's rails. The same lists and cards until the packs, the gallery or the language change: the D-pad asks
     * for them on every move, and a card that is the same card isn't drawn again.
     */
    fun rails(): List<Rail> {
        val packs = ThemePacks.packs
        val shelf = gallery
        val lang = Tx.s(R.string.studio_rail_looks)
        listed?.takeIf { listedPacks === packs && listedGallery === shelf && listedIn == lang }?.let { return it }
        return build().also { listed = it; listedPacks = packs; listedGallery = shelf; listedIn = lang }
    }

    private fun build(): List<Rail> = buildList {
        val kind = Tx.s(R.string.discover_starter_kind)
        add(Rail("looks", Tx.s(R.string.studio_rail_looks), (StarterLooks.all + own).map { s ->
            Card("look:${s.id}", s.name, kind, s.blurb + "\n" + Tx.s(R.string.studio_look_replaces), spec = { now -> s.spec(now.plain()) }, change = { s.change(it.plain()) })
        }))
        add(Rail("themes", Tx.s(R.string.look_gallery_themes), BuiltInThemes.list.map { t ->
            Card("theme:${t.id}", t.name, t.source, t.tagline, spec = { now -> Themes.resolve(worn(now, t.id)) }, change = { worn(it, t.id) })
        }))
        val packs = ThemePacks.packs
        add(Rail("packs", Tx.s(R.string.look_gallery_packs), packs.map { p ->
            Card(
                "theme:${p.id}", p.name, p.author.ifBlank { p.format.label }, p.description.lineSequence().firstOrNull().orEmpty().take(140),
                spec = { now -> Themes.resolve(worn(now, p.id)) }, change = { worn(it, p.id) },
            )
        } + Card(
            MANAGE_PACKS_KEY, Tx.s(if (packs.isEmpty()) R.string.look_packs_add else R.string.look_packs_manage),
            if (packs.isEmpty()) Tx.s(R.string.look_packs_add_detail) else Tx.p(R.plurals.look_packs_installed, packs.size),
            Tx.s(R.string.look_packs_manage_help), glyph = Glyph.Download, open = { Nav.go(Route.ThemePacks) },
        )))
        add(Rail("gallery", Tx.s(R.string.share_gallery_heading), gallery.take(12).map { e ->
            Card(
                "gallery:${e.id}", e.name, e.author.ifBlank { null }?.let { Tx.s(R.string.look_packs_by, it) } ?: e.tags.joinToString(" · "), e.description.take(140),
                glyph = Glyph.Globe, open = { Nav.go(Route.GetLook) },
            )
        } + Card(DISCOVER_KEY, Tx.s(R.string.share_get_title), Tx.s(R.string.studio_get_more), Tx.s(R.string.share_get_row_help), glyph = Glyph.Download, open = { Nav.go(Route.GetLook) })))
    }

    fun setups(): List<SetupCard> = buildList {
        add(SetupCard(
            Setups.NEW_KEY, Tx.s(R.string.setups_save), Tx.s(R.string.setups_save_detail), Palette.Mint, Store.allSettings.look.homeLayout,
            glyph = Glyph.Plus, detail = Tx.s(R.string.setups_save_help),
        ) { Setups.saveNew() })
        for (s in SetupStore.setups) add(SetupCard(
            Setups.key(s), s.name, Tx.s(R.string.setups_mine), Themes.resolve(s.look).accent, s.look.homeLayout, look = s.look,
            detail = Setups.holds(s), inUse = { Setups.wearing == s.id || Setups.inUse(s) },
        ) { ctx -> Setups.press(ctx, s) })
        for (p in Presets.all) add(SetupCard(
            Setups.presetKey(p), p.title, Tx.s(R.string.setups_starter), p.color, p.layout, theme = Presets.themeOf(p, Store.allSettings.look), sketch = true, detail = p.blurb,
            inUse = { p.matches(Store.allSettings.look, Store.allSettings) },
        ) { ctx -> Setups.forgetUndo(); Presets.press(ctx, p) })
    }
}
