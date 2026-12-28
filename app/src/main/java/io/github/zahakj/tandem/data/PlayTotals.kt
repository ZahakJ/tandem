package io.github.zahakj.tandem.data

/** How long each game has been played, by one rule for every page that adds it up. Plain functions, for tests off the device. */
object PlayTotals {
    /**
     * By key, only games with any time: a game in the library says it itself ([own]), its sessions and whatever it had
     * without one (time brought from another frontend, or from before sessions were kept) together. A game that is gone
     * but whose history was kept still counts whole: what its record ([kept]) says, or its [sessions] where that is more.
     */
    fun perGame(own: Map<String, Long>, kept: Map<String, GameMeta>, sessions: List<PlaySession>): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        for ((k, s) in own) if (s > 0) out[k] = s
        for (s in sessions) if (s.k !in own) out[s.k] = (out[s.k] ?: 0L) + s.d
        for ((k, m) in kept) if (k !in own && m.playSeconds > (out[k] ?: 0L)) out[k] = m.playSeconds
        return out
    }
}
