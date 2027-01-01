package io.github.zahakj.tandem.audio

/**
 * Tandem's built-in soundtracks, played by the synthesizer, so the music is GPL like the rest of the app and there
 * are no audio files to license: three calm, airy ones ([Air]: "Cloud", the default, "Lamp" and "Shore") and two
 * sister grooves ([Plaza]: "Plaza" and "Terrace"). The chosen one is the music when the theme pack has none
 * and the music folder isn't chosen (or is empty).
 *
 * A soundtrack is one groove, and it plays everywhere: on the home screen, in Settings and under the screensaver
 * (quieter there), looping without a seam. Next song moves on to the next groove for a while; good news rings a
 * short tune over it ([jingle]) while it goes on.
 */
object Tracks {
    /** The soundtracks' ids in the order they are offered, the calm ones first; known without building a note. */
    val ids: List<String> = listOf("cloud", "lamp", "shore", "plaza", "terrace")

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

    /** Soundtracks that were taken out while people had them chosen, and the one each of them goes on with. */
    private val instead = mapOf("lagoon" to "shore")

    /** [id] as it is called now: what plays in its place if it was taken out. Everything that reads a saved choice asks this. */
    fun now(id: String?): String? = instead[id] ?: id

    /** Soundtrack [id]'s song; an unknown id (one that was removed, such as "calm" or "meadow") is the default. */
    fun of(id: String): Song = byId(now(id)!!) ?: songs.first { it.id == DEFAULT }

    /** The short tune for good news, in the key and with the sound of [over], the soundtrack it rings over. */
    fun jingle(over: Song): Song = GoodNews.over(over)

    fun byId(id: String): Song? = songs.firstOrNull { it.id == id }
}
