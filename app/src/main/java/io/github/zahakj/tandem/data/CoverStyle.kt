package io.github.zahakj.tandem.data

import androidx.annotation.StringRes
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/**
 * The style of cover the player likes ([ScrapeSettings.coverStyle]), so a whole grid looks like one set. SteamGridDB is
 * the source that sorts its covers by style; [api] is its own name for one. With a style chosen it is asked for that
 * style first, whatever the order; a game it has none for gets its cover as with [Any].
 */
enum class CoverStyle(@StringRes private val labelRes: Int, val api: String? = null) {
    Any(R.string.scrape_style_any),
    /** Artwork with the game's logo on it. */
    Alternate(R.string.scrape_style_alternate, "alternate"),
    /** The logo over a blurred picture. */
    Blurred(R.string.scrape_style_blurred, "blurred"),
    /** The logo in plain white. */
    WhiteLogo(R.string.scrape_style_white_logo, "white_logo"),
    /** Flat colour and simple shapes. */
    Material(R.string.scrape_style_material, "material"),
    /** Artwork alone. */
    NoLogo(R.string.scrape_style_no_logo, "no_logo");

    val label: String get() = Tx.s(labelRes)
}

/** The kinds of art that can have a source order of their own ([ScrapeSettings.orders]). */
enum class ArtGroup(@StringRes private val labelRes: Int, val kinds: Set<MediaKind>) {
    Covers(R.string.scrape_order_covers, setOf(MediaKind.Box, MediaKind.Front, MediaKind.Spine)),
    Backgrounds(R.string.scrape_order_backgrounds, setOf(MediaKind.Hero)),
    Logos(R.string.scrape_order_logos, setOf(MediaKind.Logo)),
    Screenshots(R.string.scrape_order_screenshots, setOf(MediaKind.Title, MediaKind.Gameplay));

    val label: String get() = Tx.s(labelRes)

    /** True when [s] has art of this kind. */
    fun of(s: ScrapeSource): Boolean = s.kinds.any { it in kinds }
}
