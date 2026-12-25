package io.github.zahakj.tandem.data

/*
 * Which icon a system wears under a look: the one lookup the home and every miniature of a look ask (ThemePacks.wear
 * gathers what it needs from the handheld and calls it). Plain, no Android: IconWearTest asks it about every look.
 */

/** The part of a look that says where system icons come from. */
data class IconLook(val systemArt: String?, val artSet: String?, val iconPack: String, val iconStyle: String?, val theme: String) {
    /** [id] put on as Icon art puts it on: its own source set, every source that would hide it cleared. */
    fun put(id: String): IconLook {
        val v = id.substringAfter(':', "")
        return when {
            id == THEME -> copy(systemArt = null, artSet = null, iconPack = PACK_AUTO, iconStyle = null)
            id.startsWith("web:") -> copy(systemArt = v)
            id.startsWith("set:") -> copy(systemArt = null, artSet = v)
            id.startsWith("pack:") -> copy(systemArt = null, artSet = null, iconPack = v)
            id.startsWith("drawn:") -> copy(systemArt = null, artSet = null, iconPack = PACK_NONE, iconStyle = v)
            else -> this
        }
    }

    companion object {
        const val THEME = "theme"
        const val PACK_AUTO = "auto"
        const val PACK_NONE = "none"
    }
}

fun Look.icons(): IconLook = IconLook(systemArt, artSet, iconPack, iconStyle, theme)

/** [icons] written back into the look. */
fun Look.withIcons(icons: IconLook): Look = copy(systemArt = icons.systemArt, artSet = icons.artSet, iconPack = icons.iconPack, iconStyle = icons.iconStyle)

/** What a system's icon is, strongest first. */
sealed interface IconWear {
    /** The tile's own design on the icon grid: a game's cover, a mosaic, a symbol, an emoji or a picture. */
    data class Own(val mode: String) : IconWear

    /** Real art fetched for it. */
    data class Web(val option: WebOption) : IconWear

    /** One of Tandem's art sets. */
    data class Set(val id: String) : IconWear

    /** A pack's picture: a theme pack's id, or a smart-folder pack's folder. */
    data class Pack(val id: String) : IconWear

    /** Drawn by Tandem: in [style] when the look names one, else as the home in use draws a plain system. */
    data class Drawn(val style: String?) : IconWear
}

object IconWears {
    /** The pack [look] takes pictures from, or null for none: the theme's own with "auto", else the one chosen. */
    fun pack(look: IconLook): String? = when (look.iconPack) {
        IconLook.PACK_NONE -> null
        IconLook.PACK_AUTO, "" -> look.theme
        else -> look.iconPack
    }

    /**
     * What a system wears under [look]. [own]: the system tile's own style; [grid]: the home is the icon grid, where a
     * tile's own design shows; [web]: the fetched pictures the handheld has for it; [packHas]: whether that pack has
     * an icon for it (and its icons are switched on).
     */
    fun of(look: IconLook, own: FolderStyle?, grid: Boolean, web: Collection<WebOption>, packHas: (String) -> Boolean): IconWear {
        if (grid && own != null && own.icon != FolderStyle.ICON_AUTO) return IconWear.Own(own.icon)
        SystemArt.choose(ArtSlot.Icon, SystemArt.mine(own, ArtSlot.Icon), own?.artSet, look.systemArt, web)?.let { return IconWear.Web(it) }
        ArtSets.setFor(own?.artSet, look.artSet)?.let { return IconWear.Set(it) }
        pack(look)?.takeIf(packHas)?.let { return IconWear.Pack(it) }
        return IconWear.Drawn(look.iconStyle)
    }

    /** Whether [of] needs to know which fetched pictures there are: only when the system or the look picks web art. */
    fun asksWeb(look: IconLook, own: FolderStyle?): Boolean = look.systemArt != null || SystemArt.mine(own, ArtSlot.Icon) != null
}
