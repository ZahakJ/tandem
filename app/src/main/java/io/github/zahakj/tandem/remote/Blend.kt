package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary

/**
 * The library with a PC's games in it. A game on both is listed once, as the one here: the same system and file name
 * (Tandem's own key for a game), or one known to be the same by its hash or because it was unpacked here ([same]).
 * Pure.
 */
object Blend {
    fun libraries(
        libs: List<PlatformLibrary>, platforms: List<Platform>, pc: Map<String, List<Game>>, same: Map<String, String>, show: Show,
        art: (Platform) -> ArtIndex,
    ): List<PlatformLibrary> {
        if (show == Show.Device || pc.values.all { it.isEmpty() }) return libs
        val have = libs.associateBy { it.platform.id }
        return platforms.mapNotNull { p ->
            val lib = have[p.id]
            val there = pc[p.id].orEmpty()
            if (there.isEmpty()) return@mapNotNull lib.takeIf { show == Show.All }
            val local = lib?.games.orEmpty()
            val keys = local.mapTo(HashSet()) { it.key }
            val stems by lazy { local.mapTo(HashSet()) { it.stem } }
            val twins = HashSet<String>()
            val more = there.filter { g ->
                val r = g.remote ?: return@filter false
                val here = when {
                    g.key in keys -> g.key
                    same[r.path]?.let { it in keys } == true -> same.getValue(r.path)
                    r.unpack && g.stem in stems -> local.first { it.stem == g.stem }.key
                    else -> null
                }
                here?.let { twins += it }
                here == null
            }
            val mine = if (show == Show.Pc) local.filter { it.key in twins } else local
            when {
                mine.isEmpty() && more.isEmpty() -> null
                more.isEmpty() && mine.size == local.size -> lib
                // The systems' order within a list is by name wherever it shows; here the ones on the device come first.
                else -> PlatformLibrary(p, mine + more, lib?.art ?: art(p), lib?.folders.orEmpty())
            }
        }
    }
}
