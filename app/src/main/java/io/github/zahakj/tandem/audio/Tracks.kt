package io.github.zahakj.tandem.audio

/**
 * Tandem's built-in soundtracks, played by the synthesizer, so the music is GPL like the rest of the app and there
 * are no audio files to license: three calm, airy ones ([Air]: "Cloud", the default, "Lamp" and "Shore") and three
 * sister grooves ([Plaza]: "Lagoon", "Plaza" and "Terrace"). The chosen one is the music when the theme pack has none
 * and the music folder isn't chosen (or is empty).
 *
 * A soundtrack is one groove, and it plays everywhere: on the home screen, in Settings and under the screensaver
 * (quieter there), looping without a seam. Next song moves on to the next groove for a while; good news brings in
 * the shared jingle ([jingle]), then the groove comes back.
 */
object Tracks {
    /** The soundtracks' ids in the order they are offered, the calm ones first; known without building a note. */
    val ids: List<String> = listOf("cloud", "lamp", "shore", "lagoon", "plaza", "terrace")

    /** The soundtracks in [ids]' order. */
    val songs: List<Song> by lazy { (Air.all + Plaza.all).let { all -> ids.map { id -> all.first { it.id == id } } } }

    /** The soundtracks by id, with their names: the picker in Sound & music. */
    val soundtracks: List<Pair<String, String>> get() = songs.map { it.id to it.title }

    /** The soundtrack of a setup that never chose one (Look.soundtrack). */
    const val DEFAULT = "cloud"

    /**
     * What a Tandem from before the calm soundtracks played when none was chosen. Such a setup is given it by name on
     * its first load (Store.keepSoundtrack), so it goes on hearing what it heard.
     */
    const val BEFORE_AIR = "plaza"

    /** Soundtrack [id]'s song; an unknown id (one that was removed, such as "calm" or "meadow") is the default. */
    fun of(id: String): Song = songs.firstOrNull { it.id == id } ?: songs.first { it.id == DEFAULT }

    /** The short jingle for good news: the same for every soundtrack. */
    val jingle: Song get() = Plaza.passby

    /** Every built-in piece: the grooves and the jingle. */
    val all: List<Song> get() = songs + Plaza.passby

    fun byId(id: String): Song? = all.firstOrNull { it.id == id }
}
