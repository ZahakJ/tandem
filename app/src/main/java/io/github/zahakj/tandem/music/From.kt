package io.github.zahakj.tandem.music

import io.github.zahakj.tandem.audio.Tracks

/** What the player listens to, kept by a name of its own ([id]) in music.json, so it can be found again later. */
sealed interface From {
    val id: String

    data class Album(val key: String) : From { override val id get() = "album:$key" }
    data object Songs : From { override val id get() = "songs" }
    data object Loved : From { override val id get() = "loved" }
    /** Tandem's own soundtracks. */
    data object Own : From { override val id get() = "own" }

    companion object {
        /** Null for a kind this Tandem doesn't know (one made by a newer one). */
        fun of(id: String): From? = when {
            id.startsWith("album:") -> Album(id.removePrefix("album:"))
            id == Songs.id -> Songs
            id == Loved.id -> Loved
            id == Own.id -> Own
            else -> null
        }

        /** What [from] holds on [shelf] now; empty when it is gone. */
        fun pieces(from: From, shelf: Shelf, loved: List<TuneRef>): List<Piece> = when (from) {
            is Album -> shelf.record(from.key)?.tunes.orEmpty().map { Piece(it) }
            Songs -> shelf.tunes.map { Piece(it) }
            Loved -> loved.mapNotNull(shelf::find).map { Piece(it) }
            Own -> Tracks.songs.map { Piece(own = it) }
        }
    }
}
