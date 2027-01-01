package io.github.zahakj.tandem.data

/** The ids of the type Tandem is set in ([Look.font]): null for the theme's own (Tandem's, when it names none), or one of [Ids.font]. */
object FontIds {
    const val TANDEM = "tandem"
    /** In a shared look: the theme decides. */
    const val THEME = "theme"

    /** [id] when it is one of Tandem's choices; null for the theme's, and for a name this Tandem doesn't know. */
    fun known(id: String?): String? = id?.takeIf { it in Ids.font }
}
