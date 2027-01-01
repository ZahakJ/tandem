package io.github.zahakj.tandem.ui

import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameCollection
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeRows
import io.github.zahakj.tandem.data.RowSpec
import io.github.zahakj.tandem.data.SmartRule
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The home's rows as the home shows them (data/HomeRows.kt has the list): what each is called, its colour, and the
 * games of the player's own. Shelves (Screens.kt) and Console (Layouts.kt) both read them here.
 */
object OwnRows {
    /** The item after the last game of a row that holds more than it shows. */
    const val ALL = "#all"

    private fun system(of: String): String? = of.takeIf { it.startsWith("s:") }?.removePrefix("s:")

    fun title(r: RowSpec): String = when {
        !r.own -> sectionName(r.id)
        r.name.isNotBlank() -> r.name
        r.rule != null -> SmartFolders.describe(r.rule)
        else -> system(r.of)?.let { id -> Libraries.byId(id)?.platform?.name ?: id } ?: Collections.byId(r.of)?.title ?: Tx.s(R.string.look_homerow_own)
    }

    fun color(r: RowSpec): Color = when {
        !r.own -> sectionColor(r.id)
        r.rule != null -> Palette.Mint
        else -> system(r.of)?.let { SystemColors.of(it) } ?: Collections.byId(r.of)?.color ?: Palette.Sky
    }

    fun glyph(r: RowSpec): Glyph = when {
        r.id == GroupPaging.CONTINUE -> Glyph.Clock
        r.id == GroupPaging.SYSTEMS || system(r.of) != null -> Glyph.Gamepad
        r.id == GroupPaging.COLLECTIONS -> Glyph.Layers
        r.rule != null -> Glyph.Sliders
        else -> glyph(r.of)
    }

    fun glyph(collection: String): Glyph = when (collection) {
        "fav" -> Glyph.Heart
        "added" -> Glyph.Sparkle
        "unplayed" -> Glyph.Box
        "most" -> Glyph.Chart
        Collections.PLAYING -> Glyph.Play
        Collections.BACKLOG -> Glyph.Checklist
        Collections.BEATEN -> Glyph.Trophy
        else -> if (collection.startsWith(Collections.SMART)) Glyph.Sparkle else Glyph.Layers
    }

    /** Every game the row holds, in its order; hidden ones only while they are revealed. */
    fun games(r: RowSpec): List<Game> {
        if (r.rule != null) return Collections.smart(r.id, r.rule)
        val sys = system(r.of)
        val all = if (sys != null) Libraries.byId(sys)?.takeIf { Privacy.canShowFolder(sys, null) }?.let { Collections.visible(it.games) }.orEmpty()
        else Collections.byId(r.of)?.games.orEmpty().filter { Privacy.canShow(it) }
        val sort = r.sort.ifEmpty { if (sys != null) SmartRule.SORT_NAME else return all }
        return Collections.arranged(all, sort)
    }

    /** Where See all goes. */
    fun route(r: RowSpec): Route = when {
        r.rule != null || r.of.isEmpty() -> Route.Collection(HomeRows.PAGE + r.id)
        else -> system(r.of)?.let { Route.System(it) } ?: Route.Collection(r.of)
    }

    fun open(r: RowSpec) = when (val to = route(r)) {
        is Route.System -> if (Store.settings.look.homeLayout == "console") ConsoleWorld.open(to.platformId) else Nav.go(to)
        else -> openFolder(to)
    }

    /** A rule row as the page See all opens (Collections.byId); null once the row is gone. */
    fun page(id: String): GameCollection? =
        HomeRows.all(Store.settings.look).firstOrNull { HomeRows.PAGE + it.id == id && it.own }?.let { GameCollection(id, title(it), games(it), color(it)) }
}

/**
 * The games of the player's own rows among [rows], by row id. The first are worked out at once, so the home comes up
 * whole; after that a change of the library or a row is worked out in the background and the old games stay meanwhile
 * (a game hidden just now leaves at once).
 */
@Composable
internal fun ownRowGames(rows: List<RowSpec>, libs: List<PlatformLibrary>): Map<String, List<Game>> {
    val own = rows.filter { it.own }
    if (own.isEmpty()) return emptyMap()
    val statuses = io.github.zahakj.tandem.data.OwnStore.data
    val folders = io.github.zahakj.tandem.data.IconGridStore.config.folders
    val view = Privacy.view
    val first = androidx.compose.runtime.remember { booleanArrayOf(true) }
    val start = androidx.compose.runtime.remember { own.associate { it.id to OwnRows.games(it) } }
    val games by produceState(start, own, libs, statuses, folders, view, Lang.revision.intValue) {
        androidx.compose.runtime.snapshotFlow { Store.meta }.collectLatest {
            if (first[0]) { first[0] = false; return@collectLatest }
            value = withContext(Dispatchers.Default) { own.associate { it.id to OwnRows.games(it) } }
        }
    }
    return fromLibrary(games, view) { games.mapValues { (_, l) -> if (l.all { Privacy.canShow(it) }) l else l.filter { Privacy.canShow(it) } } }
}
