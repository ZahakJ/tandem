package io.github.zahakj.tandem.data

/** The places for the home's button hints ([Look.hintsAt]) and the icon grid's zoom hint ([Look.zoomHintAt]), and what older settings meant by them. */
object HintsAt {
    const val TOP = "top"
    const val BOTTOM = "bottom"
    const val OFF = "off"
    private val all = setOf(TOP, BOTTOM, OFF)

    /**
     * Never chosen: on the home's own screen ([homeBelow]: the lower one) where the layout has always had them
     * ([withHome]), or else on the details' screen.
     */
    fun hints(chosen: String?, withHome: Boolean, homeBelow: Boolean): String =
        chosen?.takeIf { it in all } ?: if (withHome != homeBelow) TOP else BOTTOM

    /** Never chosen: the bottom screen, or nowhere if it was hidden ([shown] false) before there was a choice. */
    fun zoom(chosen: String?, shown: Boolean): String = chosen?.takeIf { it in all } ?: if (shown) BOTTOM else OFF
}
