package io.github.zahakj.tandem.bottom

import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * The bottom screen's setup as the screens read it: which one is on is read once and kept, and a setup is read when a
 * game first asks for it. With no file of the player's (every install until they make one) nothing is read at all and
 * the classic setup shows. In Tandem's own process only: Tandem Monitor's window always draws the built-in page.
 */
object BottomStore {
    /** Goes up whenever what is on changes; a screen that reads [whole] with it draws the new one. */
    var revision by mutableIntStateOf(0)
        private set

    private var files: BottomFiles? = null
    private var chosen: Chosen? = null
    private val kept = HashMap<String, Whole>()
    private val looks = HashMap<String, OwnTheme?>()
    private val made = HashMap<String, OwnPiece?>()

    /** Pieces being made and not written yet (the editor's draft), by id: they show as if they were kept. */
    val drafts = io.github.zahakj.tandem.data.mutableStateMapOf<String, OwnPiece>()

    /**
     * What a file somebody shared holds while it is looked at (ui/BottomSharing.kt): drawn as if it were kept, and
     * written nowhere. Its ids are new ones, so it never stands in for anything of the player's.
     */
    var guests by mutableStateOf<BottomShare.Content?>(null)
        private set

    @Synchronized fun show(c: BottomShare.Content?) { guests = c; changed() }

    /** The player's own piece [id]: the one being made, else the one kept; null when there is none by that name. */
    @Synchronized fun piece(id: String): OwnPiece? {
        drafts[id]?.let { return it }
        guests?.pieces?.firstOrNull { it.id == id }?.let { return it }
        val f = files ?: return null
        return made.getOrPut(id) { runCatching { f.piece(id) }.getOrNull() }
    }

    /** The player's own pieces that are kept. */
    @Synchronized fun pieces(): List<OwnPiece> = files?.let { f -> runCatching { f.pieces().mapNotNull(f::piece) }.getOrNull() }.orEmpty()

    @Synchronized fun keep(p: OwnPiece): Boolean {
        val f = files ?: return false
        if (!f.save(p)) return false
        changed()
        return true
    }

    @Synchronized fun removePiece(id: String): Boolean {
        val gone = files?.removePiece(id) == true
        changed()
        return gone
    }

    /** Moves being made and not written yet (the editor's draft), by id. */
    val moveDrafts = io.github.zahakj.tandem.data.mutableStateMapOf<String, OwnMove>()
    private val moved = HashMap<String, OwnMove?>()

    /** The player's own move [id]: the one being made, else the one kept. */
    @Synchronized fun move(id: String): OwnMove? {
        moveDrafts[id]?.let { return it }
        guests?.moves?.firstOrNull { it.id == id }?.let { return it }
        val f = files ?: return null
        return moved.getOrPut(id) { runCatching { f.move(id) }.getOrNull() }
    }

    /** The player's own moves that are kept. */
    @Synchronized fun moves(): List<OwnMove> = files?.let { f -> runCatching { f.moves().mapNotNull(f::move) }.getOrNull() }.orEmpty()

    @Synchronized fun keep(m: OwnMove): Boolean {
        val f = files ?: return false
        if (!f.save(m)) return false
        changed()
        return true
    }

    @Synchronized fun removeMove(id: String): Boolean {
        val gone = files?.removeMove(id) == true
        changed()
        return gone
    }

    @Synchronized fun init(dir: File) {
        files = BottomFiles(dir); chosen = null; kept.clear(); revision++
    }

    /** The setup for [system] and [game], whole. */
    @Synchronized fun whole(system: String? = null, game: String? = null): Whole {
        val f = files ?: return classic
        val c = chosen ?: runCatching { f.chosen() }.getOrDefault(Chosen()).also { chosen = it }
        val id = c.setupFor(system, game)
        if (id == BottomIds.SETUP_CLASSIC) return classic
        BuiltIn.setup(id)?.let { s -> return kept.getOrPut(id) { Whole.of(s) } }
        return kept.getOrPut(id) { runCatching { f.setup(id) ?: f.setup(c.setup) }.getOrNull()?.let(Whole::of) ?: classic }
    }

    /** Puts the setup [id] on for every game; false when it couldn't be written (what was on stays). */
    @Synchronized fun choose(id: String): Boolean {
        val f = files ?: return false
        val c = (chosen ?: runCatching { f.chosen() }.getOrDefault(Chosen())).copy(setup = id)
        if (!f.save(c)) return false
        changed()
        return true
    }

    /** Where a setup of its own is used: "system/<id>" or "game/<id>" to the setup's id. */
    @Synchronized fun scopes(): Map<String, String> {
        val f = files ?: return emptyMap()
        return (chosen ?: runCatching { f.chosen() }.getOrDefault(Chosen()).also { chosen = it }).scopes
    }

    /** Uses the setup [id] for [scope] ("system/<id>", "game/<id>"); null: what every game uses. False when it couldn't be written. */
    @Synchronized fun scope(scope: String, id: String?): Boolean {
        val f = files ?: return false
        val c = chosen ?: runCatching { f.chosen() }.getOrDefault(Chosen())
        if (!f.save(c.copy(scopes = if (id == null) c.scopes - scope else c.scopes + (scope to id)))) return false
        changed()
        return true
    }

    /** The setup that is on for every game. */
    @Synchronized fun on(): Setup {
        val f = files ?: return BuiltIn.classic
        val c = chosen ?: runCatching { f.chosen() }.getOrDefault(Chosen()).also { chosen = it }
        return runCatching { f.setup(c.setup) }.getOrNull() ?: BuiltIn.classic
    }

    /** Tandem's setups, then the player's own. */
    @Synchronized fun all(): List<Setup> = BuiltIn.setups + (files?.let { f -> runCatching { f.setups().mapNotNull(f::setup) }.getOrNull() }.orEmpty())

    /**
     * Puts [s] on for every game. One of Tandem's is chosen by its id; a player's own is written first, and nothing
     * is chosen when that fails.
     */
    @Synchronized fun put(s: Setup): Boolean {
        val f = files ?: return false
        if (BuiltIn.setup(s.id) == null && !f.save(s)) return false
        return choose(s.id)
    }

    /** Writes the player's own [s] without putting it on. */
    @Synchronized fun keep(s: Setup): Boolean {
        val f = files ?: return false
        if (BuiltIn.setup(s.id) != null || !f.save(s)) return false
        changed()
        return true
    }

    /** Takes the player's setup [id] away; when it was on, today's companion is. False when it couldn't be done. */
    @Synchronized fun remove(id: String): Boolean {
        val f = files ?: return false
        if (BuiltIn.setup(id) != null) return false
        val c = chosen ?: runCatching { f.chosen() }.getOrDefault(Chosen())
        if (c.setup == id && !f.save(c.copy(setup = BottomIds.SETUP_CLASSIC))) return false
        val gone = f.remove(id)
        changed()
        return gone
    }

    /** The player's theme [id], read once; null when there is none by that name. */
    @Synchronized fun theme(id: String): OwnTheme? {
        // Tandem's finished looks are themes too; its plain themes are not.
        BuiltInLooks.of(id)?.let { return it.theme }
        if (id.startsWith("tandem/")) return null
        guests?.theme?.takeIf { it.id == id }?.let { return it }
        val f = files ?: return null
        return looks.getOrPut(id) { runCatching { f.theme(id) }.getOrNull() }
    }

    /** The player's themes. */
    @Synchronized fun themes(): List<OwnTheme> = files?.let { f -> runCatching { f.themes().mapNotNull(f::theme) }.getOrNull() }.orEmpty()

    @Synchronized fun keep(t: OwnTheme): Boolean {
        val f = files ?: return false
        if (!f.save(t)) return false
        changed()
        return true
    }

    @Synchronized fun removeTheme(id: String): Boolean {
        val gone = files?.removeTheme(id) == true
        changed()
        return gone
    }

    /** The player's own things as one text, for a backup. */
    @Synchronized fun bundle(): String? = files?.let { f -> runCatching { f.bundle() }.getOrNull() }

    /** A backup was put back: its things come as one file. */
    @Synchronized fun restored(bundle: File) {
        if (bundle.isFile) { runCatching { files?.unbundle(bundle.readText()) }; bundle.delete() }
        changed()
    }

    /** Something was saved: read again. */
    @Synchronized fun changed() { chosen = null; kept.clear(); looks.clear(); made.clear(); moved.clear(); revision++ }

    private val classic = Whole.of(BuiltIn.classic)
}
