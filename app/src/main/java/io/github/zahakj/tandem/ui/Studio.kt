package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateMapOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Draft
import io.github.zahakj.tandem.data.ExtrasSettings
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.HomeSettings
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.ToolPlan
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsState
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.WidgetConfig
import io.github.zahakj.tandem.data.WidgetStore
import io.github.zahakj.tandem.data.SetupStore
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store

/*
 * Make it yours: the Studio. A mode over the real home, as Start › Layout's try-on is: nothing is composed twice. The
 * library screen keeps showing the home itself, with the parts that can be changed marked on it (StudioSpots.kt), and
 * the other screen holds the deck (StudioDeck.kt): what the part in focus can be, as pictures.
 *
 * L1 / R1 turn its tabs. Parts: Left and Right move along the parts rail, A opens a part's board of knobs, A on
 * a knob picks it up and Left / Right try each of its options on the home, A keeps and B puts back what it was.
 * Discover: looks and themes, each tried on the home as the highlight rests on it and kept with A. Setups: whole
 * homes. Fine-tune: the small dials, as handles on their parts. Share: a look out, a look in, and starting over.
 * Select shows the home as it was when the Studio opened, any button brings back how it is now. Only A keeps: an
 * option held or a look tried goes back to what it was when the tab is turned or the Studio closes.
 *
 * All of it is a draft (data/Draft.kt): while the Studio is open nothing it changes reaches a file, whichever row or
 * screen changed it. X saves the draft; leaving with changes asks to save or drop them ([leaving]); Y takes back the
 * last thing kept, and gives it back. A Tandem that stops meanwhile comes back as it was saved.
 *
 * Everything here is state and plain functions; the D-pad, A and B come from the activity (MainActivity, as the
 * layout try-on's do) so the home underneath never sees them. Moving between parts, knobs, cards and options changes
 * this state only: a value goes on once the D-pad rests ([pendingTick], [tryTick]), so holding it glides.
 */
object Studio {
    enum class Tab(@StringRes val title: Int, val glyph: Glyph) {
        Discover(R.string.studio_tab_discover, Glyph.Sparkle),
        Parts(R.string.studio_tab_parts, Glyph.Grid),
        Setups(R.string.setups_title, Glyph.Home),
        Tools(R.string.tools_tab, Glyph.Layers),
        Tune(R.string.tune_title, Glyph.Sliders),
        Share(R.string.studio_tab_share, Glyph.Share),
    }

    /** Where the D-pad is in Parts: on the home's parts, on a part's board, or holding one knob. */
    enum class Level { Spots, Board, Adjust }

    var open by mutableStateOf(false)
        private set
    var tab by mutableStateOf(Tab.Parts)
        private set
    var level by mutableStateOf(Level.Spots)
        private set
    /** The part in focus ([StudioPlan.spots]). */
    var spot by mutableStateOf(StudioPlan.START)
        private set
    /** The knob in focus on the board, by its row's English label: rows come and go as the look changes. */
    private var knobKey by mutableStateOf<String?>(null)
    /** While a knob is held: the option the D-pad is on (one past the last is the row's extra card). */
    var option by mutableIntStateOf(0)
        private set
    /** Bumped as [option] moves: the option goes on after a rest (StudioHost). */
    var pendingTick by mutableIntStateOf(0)
        private set
    /** [pendingTick] and [tryTick] as last answered: the two differ while the highlight is on something yet to go on. */
    private var pendingDone by mutableIntStateOf(0)
    private var tryDone by mutableIntStateOf(0)
    /** What the highlight has moved to and the home has yet to show; 0 for nothing. */
    internal val optionDue: Int get() = if (pendingTick != pendingDone) pendingTick else 0
    internal val lookDue: Int get() = if (tryTick != tryDone) tryTick else 0
    /** The home shows how it was when the Studio opened. */
    var comparing by mutableStateOf(false)
        private set

    /** Discover: the rail in focus, the card in focus on each rail (by rail id), and the look tried on, not kept. */
    var rail by mutableIntStateOf(0)
        private set
    val cardAt = mutableStateMapOf<String, Int>()
    var trying by mutableStateOf<String?>(null)
        private set
    /** The name of the look tried on, for the word over the home. */
    var tryingName by mutableStateOf<String?>(null)
        private set
    var tryTick by mutableIntStateOf(0)
        private set
    /** Setups: the card in focus. */
    var setupAt by mutableIntStateOf(0)
        private set

    /** The D-pad is down: a look waits for it to be let go before it goes on (StudioHost). */
    var padHeld by mutableStateOf(false)
        private set

    /** What the other screen showed when the Studio opened, and the layout on the home now: see [layoutShown]. */
    private var homeAt: io.github.zahakj.tandem.Selected? = null
    private var layoutOn: String? = null
    /** The layout the highlight was last sent across to. */
    private var aimed: String? = null
    /** The layout on when the Studio opened and the item of the home that had the highlight then, by its own key. */
    private var openLayout: String? = null
    private var openKey: String? = null
    /** That item, for the home to take the highlight back to once the Studio has closed on that layout. */
    private var backKey: String? = null
    /** A setup put on here that has its own tile to start on (Pocket: the game played last), for as long as it is on. */
    private var landing: Pair<String, () -> Boolean>? = null

    /** The home has the highlight on [key] once the Studio closes, and while it is open, as long as [on]. */
    internal fun landOn(key: String, on: () -> Boolean) { if (open) landing = key to on }

    /** What the home [layout] has lit: where a setup starts, else what was lit when the Studio opened, on that layout. */
    private fun homeKey(layout: String): String? = landing?.takeIf { it.second() }?.first ?: openKey?.takeIf { layout == openLayout }

    /** Where it was opened from, when not on the home itself: shown for what acts there (StudioPlace), and gone back to. */
    internal var from by mutableStateOf<StudioFrom?>(null)
        private set
    /** The items of the places gone back to, and the Console's world then: see [refocus]. */
    private var backIn: List<StudioFrom.Back> = emptyList()
    private var backWorld: String? = null

    /** The highlight goes back to the item it was on when the Studio opened, on the home and in what is open over it (StudioHost, as they settle). */
    internal fun refocus() {
        val key = backKey?.takeIf { ConsoleWorld.system == backWorld }
        val there = backIn.filter { it.here() }
        if (key == null && there.isEmpty()) return
        if (key != null) FocusMemory.remember(Route.Home.key, key)
        for (b in there) FocusMemory.remember(b.route, b.item)
        Nav.focusTick++
    }

    internal fun refocused() { backKey = null; backIn = emptyList() }

    /** The activity, for what needs one (putting a setup on), from [StudioHost]. */
    internal val hosts = PageHosts()
    internal val ctx: Context? get() = hosts.ctx

    /** The settings a look is tried over; null while nothing is tried. */
    private var tryBase: Settings? = null
    private var start: Snap? = null
    private var entry: Snap? = null

    /** The look as it was when the knob in hand was picked up: what is on, not an option only passed over. */
    internal val lookHeld: io.github.zahakj.tandem.data.Look? get() = entry?.settings?.look
    private var after: Snap? = null
    private var aDown = false
    private var bDown = false

    /** Everything a draft holds, as it is at one moment. */
    internal class Snap(val settings: Settings, val home: HomeSettings, val extras: ExtrasSettings, val grid: IconGridConfig, val widgets: WidgetConfig, val tools: ToolsState) {
        fun differs(o: Snap) = settings != o.settings || home != o.home || extras != o.extras || grid != o.grid || widgets != o.widgets || tools != o.tools

        fun with(s: Settings) = Snap(s, home, extras, grid, widgets, tools)

        /** Puts it on: into the draft while one is open, saved otherwise (Undo once the Studio has closed). */
        fun put() {
            if (Store.allSettings != settings) Store.updateSettings { settings }
            if (HomeStore.settings != home) HomeStore.updateSettings { home }
            if (ExtrasStore.settings != extras) ExtrasStore.update { extras }
            if (IconGridStore.config != grid) IconGridStore.put(grid)
            if (WidgetStore.config != widgets) WidgetStore.update { widgets }
            if (ToolsStore.state != tools) ToolsStore.update { tools }
        }

        companion object {
            fun take() = Snap(Store.allSettings, HomeStore.settings, ExtrasStore.settings, IconGridStore.config, WidgetStore.config, ToolsStore.state)
        }
    }

    // --- The draft -----------------------------------------------------------------------------------------------

    /** B or Start with changes not saved: the question is up ([leaveAt]: 0 Save, 1 Don't Save, 2 Keep Editing). */
    var leaving by mutableStateOf(false)
        private set

    /** The leave question as it stood when it was answered: the deck shows it, unchanged, for as long as it takes to go. */
    internal class Left(val was: io.github.zahakj.tandem.data.Look?, val now: io.github.zahakj.tandem.data.Look, val lines: List<String>, val before: Shot?, val after: Shot?)
    internal var left by mutableStateOf<Left?>(null)
    var leaveAt by mutableIntStateOf(0)
        private set
    /** What Y takes back: the draft as it was before the last thing kept. [undone]: it was taken back, Y gives it again. */
    private var undo: Snap? = null
    var canUndo by mutableStateOf(false)
        private set
    var undone by mutableStateOf(false)
        private set
    /** The draft as a row left it for a screen of its own (the widget editor): what it changes there is one step for Y. */
    private var away: Snap? = null
    /** Every row's value when the Studio opened or last saved, by its English label: what "changed" is told against. */
    private var baseline: Map<String, String>? = null
    /** What changed, a short line each ("Theme: Paper"), as of the last moment nothing was in the air. */
    var changes by mutableStateOf<List<String>>(emptyList())
        private set

    /** The look when the Studio opened or last saved: the leave question's Before picture. */
    val savedLook: io.github.zahakj.tandem.data.Look? get() = start?.settings?.look

    /**
     * The draft without what is only in the air (a look tried, a knob held, the comparison). Choose dock apps, Bar
     * icons and Home rows held are not in the air: each press there is in the draft at once.
     */
    private fun settled(): Snap = after ?: back ?: entry?.takeIf { !holdsStrip } ?: Snap.take().let { s -> tryBase?.let { s.with(it) } ?: s }

    /** Something is in the air: the rows don't say what the draft holds right now. */
    private val inAir: Boolean get() = comparing || tryBase != null || (level == Level.Adjust && !holdsStrip)

    /** There are changes not saved. */
    val dirty: Boolean get() = open && start?.differs(settled()) == true

    /** A picture of the home alone, at full size with none of the Studio's marks on it; [whole]: its wallpaper is in it. */
    internal class Shot(val image: androidx.compose.ui.graphics.ImageBitmap, val whole: Boolean)

    /** The home as it was saved and as it is on leaving (the leave question shows both); null: none could be taken. */
    internal var beforeShot by mutableStateOf<Shot?>(null)
    internal var afterShot by mutableStateOf<Shot?>(null)
    /** The picture for the leave question was asked for and came, or could not be taken: until then the question shows none. */
    internal var shotTried by mutableStateOf(false)
    /** Counts the times what is saved changed (opened, saved): the saved picture is taken again. */
    internal var savedTick by mutableIntStateOf(0)
        private set

    /** The rows the player changed themselves since the last save; [wide]: a setup or a whole look went on, and every row it moved counts. */
    private val touched = HashSet<String>()
    /** The row picked up, when picking it up was what marked it: put back, it is one the player did not change. */
    private var fresh: String? = null
    private var wide = false

    private fun say(r: SettingRow): String = r.shownValue.ifEmpty { r.toggle?.let { Tx.s(if (it) R.string.common_on else R.string.common_off) }.orEmpty() }

    private fun rowValues(): Map<String, String> = StudioCatalog.parts.values.asSequence().flatten().associate { it.en to say(it) }

    /**
     * The rows were built again, or something landed (StudioHost says so): the first rows after opening or saving are
     * what was saved, and from then on [changes] is told against them.
     */
    internal fun noteRows() {
        if (!open || inAir) return
        val parts = StudioCatalog.parts
        if (parts.isEmpty()) return
        val base = baseline ?: rowValues().also { baseline = it }
        val now = start?.let { settledDiffers(it) } ?: false
        if (!now) { if (changes.isNotEmpty()) changes = emptyList(); return }
        val seen = HashSet<String>()
        val lines = ArrayList<String>()
        for (r in parts.values.asSequence().flatten()) {
            if (!seen.add(r.en)) continue
            val was = base[r.en] ?: continue
            val value = say(r)
            if (value != was && value.isNotEmpty() && (wide || r.en in touched)) lines += Tx.s(R.string.studio_change_line, r.label, value)
        }
        val s = start
        if (s != null && s.grid != IconGridStore.config) lines += Tx.s(R.string.studio_change_tiles)
        if (s != null && s.widgets != WidgetStore.config && lines.none { it.startsWith(Tx.s(R.string.studio_part_widgets)) }) lines += Tx.s(R.string.studio_part_widgets)
        if (s != null) lines += ToolText.changes(s.tools)
        if (s != null) lines += barColors(s.settings.look.barColors, settled().settings.look.barColors)
        if (lines.isEmpty()) lines += Tx.s(R.string.studio_change_other)
        if (lines != changes) changes = lines
    }

    /** The bar's icons with another color than before, each with it ("Plaza: Orange"); of a whole look, in one line. */
    private fun barColors(was: Map<String, String>, now: Map<String, String>): List<String> {
        val apps = (was.keys + now.keys).filter { was[it] != now[it] }.mapNotNull(SystemBar::item)
        if (wide && apps.isNotEmpty()) return listOf(Tx.s(R.string.look_bar_icons))
        return apps.map { Tx.s(R.string.studio_change_line, it.title, Tx.s(shadeName(now[it.id]))) }
    }

    private fun settledDiffers(s: Snap) = s.differs(settled())

    /** What is saved is what is on now: the draft starts over from here. */
    private fun rebase() {
        start = Snap.take()
        baseline = null
        changes = emptyList()
        touched.clear()
        wide = false
        savedTick++
        undo = null
        canUndo = false
        undone = false
        noteRows()
    }

    /** X: the draft is written. Undo on the toast puts back what was saved before. */
    fun save() {
        if (!open) return
        keepShown()
        settle()
        val was = start
        if (was == null || !was.differs(Snap.take())) { Sounds.error(); Toasts.show(Tx.s(R.string.studio_compare_same)); return }
        val now = Snap.take()
        backUp(was)
        Draft.commit()
        rebase()
        Sounds.confirm()
        val kept = keepBefore(was, now)
        Toasts.show(Tx.s(R.string.studio_saved), action = Toasts.Action(Tx.s(R.string.grid_undo)) {
            was.put()
            kept?.let(Setups::dropBefore)
            if (Draft.on) { Draft.commit(); rebase() }
            refreshAudio()
            SetArt.warmLibrary()
        })
    }

    /** Pocket was saved over [was]: that stays as a setup of the player's own. Its id, where it was added. */
    private fun keepBefore(was: Snap, now: Snap): String? =
        if (was.grid.dressed != null || now.grid.dressed == null) null else Setups.keepBefore(was.settings, was.home, was.widgets)

    /** An automatic backup of what the save replaces ([was], as it is on disk): taken once, as the draft is written. */
    private fun backUp(was: Snap?) {
        val c = ctx ?: return
        val saved = was ?: return
        val now = Snap.take()
        saved.put()
        io.github.zahakj.tandem.data.Backups.auto(c, "Make it yours", saving = true) // tx-ok: the reason is saved with the backup
        now.put()
    }

    /** Remembers the draft as it is, for Y, before something is kept: [before] when the caller took it earlier. */
    private fun mark(before: Snap = settled()) {
        undo = before
        canUndo = true
        undone = false
    }

    /** Y: the last thing kept is taken back; Y again gives it back. */
    fun undoLast() {
        val u = undo
        if (u == null) { Sounds.error(); return }
        settle()
        val now = Snap.take()
        if (!u.differs(now)) { Sounds.error(); return }
        u.put()
        undo = now
        undone = !undone
        refreshAudio()
        SetArt.warmLibrary()
        Sounds.undo()
        noteRows()
    }

    private fun leaveMove(by: Int) {
        val next = (leaveAt + by).coerceIn(0, 2)
        if (next != leaveAt) { leaveAt = next; Sounds.move() }
    }

    /** The answer to the leave question: 0 saves and closes, 1 drops the draft and closes, 2 goes on editing. */
    fun leaveWith(answer: Int) {
        if (!leaving) return
        if (answer == 0 || answer == 1) left = Left(savedLook, Store.allSettings.look, changes, beforeShot, afterShot)
        leaving = false
        when (answer) {
            0 -> {
                val was = start
                backUp(was)
                Draft.commit()
                val kept = was?.let { keepBefore(it, Snap.take()) }
                Sounds.confirm()
                finish()
                if (was != null) Toasts.show(Tx.s(R.string.studio_saved), action = Toasts.Action(Tx.s(R.string.grid_undo)) {
                    was.put()
                    kept?.let(Setups::dropBefore)
                    if (Draft.on) Draft.commit()
                    refreshAudio()
                    SetArt.warmLibrary()
                })
            }
            1 -> {
                landing = null
                Draft.discard()
                Presets.forgetUndo()
                refreshAudio()
                SetArt.warmLibrary()
                finish()
            }
            else -> Sounds.back()
        }
    }

    private var arrangedFrom: Map<String, List<SettingRow>>? = null
    private var arrangedFor: StudioPlan.State? = null
    private var arranged: Map<String, List<SettingRow>> = emptyMap()
    private var pictureFor: Any? = null
    private var pictureIs = false

    /** The home as the table asks about it (StudioPlan.place): its layout and what hides another row's effect. */
    internal fun state(): StudioPlan.State {
        val look = Store.settings.look
        val theme = Themes.live
        // Whether a wallpaper is a picture is a look at the disk: once for each choice of wallpapers.
        val key = Triple(look.wallTop, look.wallBottom, theme)
        if (key != pictureFor) {
            pictureFor = key
            pictureIs = ScreenSlot.entries.any { wallpaperKey(it, look.wallTop, look.wallBottom, theme).startsWith("file:") }
        }
        return StudioPlan.State(
            look.homeLayout, systemBar = look.systemBar, barEmpty = SystemBar.shownIds().isEmpty(), dock = HomeStore.settings.showDock, dockMinimal = look.dockStyle == "minimal", dockEdge = look.dockStyle == EdgeBar.EDGE, edgeTop = EdgeBar.top(look),
            picture = pictureIs, gridSpotlight = look.gridDetails == "spotlight", gridPicture = look.gridDetails == BigPicture.ID, still = Store.settings.reduceMotion, gridReadout = StudioPlan.GRID_READOUT, view = look.openView, gifTiles = AnimatedArt.anyTile(),
            oneRow = look.gridRows == 1 && look.gridScroll != "vertical", rowView = oneRowOf(look) != null, rowHints = !ScreenRoles.alone || rowHintsBelow(),
            setWorn = look.artSet != null, tilesDrawn = look.tileArt != null || look.iconStyle != null, oneScreen = ScreenRoles.oneScreen,
            folderPanel = FolderOpen.style() == FolderOpen.POPUP, packFrames = ThemePacks.framesOn,
        )
    }

    /**
     * The catalog's rows as this home shows them (StudioPlan.arrange): worked out once per catalog and home. A choice
     * with one option has nothing to choose, so it isn't shown.
     */
    private fun parts(): Map<String, List<SettingRow>> {
        val from = StudioCatalog.parts
        val state = state()
        if (from !== arrangedFrom || state != arrangedFor) {
            arranged = StudioPlan.arrange(from, state) { it.en }.mapValues { (_, rows) -> rows.filter { r -> r.options == null || r.options.size > 1 || r.pickerExtra != null } }
            arrangedFrom = from
            arrangedFor = state
        }
        return arranged
    }

    /** The parts with something to change on this home, along the rail. */
    fun spots(): List<StudioPlan.Spot> = StudioPlan.live(parts())

    /** The part in focus has nothing left on this home (another layout went on): the rail is on the first that has. */
    internal fun keepSpot() {
        if (!open || StudioCatalog.parts.isEmpty()) return
        val live = spots()
        if (live.any { it.id == spot }) return
        spot = StudioPlan.moveSpot(spot, 0, live)
        knobKey = null
        if (tab == Tab.Parts && level == Level.Board) level = Level.Spots
    }

    /** The highlight goes to the row [en] of the board on show (a tap on the board's page marks). */
    fun focusKnob(en: String) {
        if (level == Level.Adjust || rows().none { it.en == en }) return
        if (tab == Tab.Parts) level = Level.Board
        knobKey = en
        Sounds.move()
    }

    /** The rows of the board on show: the part's, or a tab's own. */
    fun rows(tab: Tab = this.tab): List<SettingRow> = when (tab) {
        Tab.Parts -> parts()[spot]
        Tab.Tune -> parts()[StudioPlan.TUNE]
        Tab.Share -> parts()[StudioPlan.SHARE]
        else -> null
    }.orEmpty()

    /** The knob in focus on the board. */
    val knob: Int get() = rows().indexOfFirst { it.en == knobKey }.coerceAtLeast(0)

    fun row(): SettingRow? = rows().getOrNull(knob)

    /** The part a handle shows on: the one in focus, or the one the dial in focus on Fine-tune changes. */
    val handleSpot: String? get() = when (tab) {
        Tab.Parts -> spot
        Tab.Tune -> row()?.let { StudioPlan.spotOf(it.en)?.id }
        else -> null
    }

    /** Whether the board (not the home's parts) has the D-pad. */
    val onBoard: Boolean get() = tab == Tab.Tune || tab == Tab.Share || (tab == Tab.Parts && level != Level.Spots)

    /** The Studio is open and nothing lies over it: its buttons are its own. */
    private fun owning(): Boolean = showing && !Nav.overlayOpen && (Layers.top == null || standsIn()) && !StartMenu.open && TextEntry.request == null

    /** The folder panel is up only because an option is shown in it (StudioPlace): the buttons stay the Studio's. */
    private fun standsIn(): Boolean = FolderPopup.route == null && StudioPlace.popup() != null || IconGrid.openFolder == null && StudioPlace.folder() != null

    /** Open and over the home: a row that opened a screen (theme packs, Get a look) leaves the Studio waiting under it. */
    val showing: Boolean get() = open && Nav.route == Route.Home

    /** The dock is the part chosen, or one of its options is held: the home shows it whole, at full strength. */
    val dockLit: Boolean get() = showing && !comparing && handleSpot == "dock" && (picking || level == Level.Adjust)

    /** The dock's part is the one worked on, at any depth: a home that keeps its dock out of sight shows it. */
    val dockPart: Boolean get() = showing && !comparing && handleSpot == "dock"

    /** Icon art is held: a home that keeps its system icons on another tab shows that tab. */
    val systemsHeld: Boolean get() = showing && !comparing && level == Level.Adjust && row()?.en == "Icon art"

    /** Icon names is the option in focus: the grid's highlight is on a tile, whose name it is about. */
    val namesHeld: Boolean get() = showing && !comparing && onBoard && (tab == Tab.Parts || tab == Tab.Tune) && row()?.en == "Icon names"

    /** An option of the systems' tiles is in focus: Shelves goes to its row of systems. */
    val tilesHeld: Boolean get() = showing && !comparing && onBoard && (tab == Tab.Parts || tab == Tab.Tune) && row()?.en.let { it == "System tiles" || it in SYSTEM_ART }
    private val SYSTEM_ART = setOf("Icon art", "Drawings show")

    /** The tool the Tools tab is on: its page stands over the home, where its layout and choices act (PlayNextPreview). */
    val toolHeld: ToolPlan? get() = if (showing && tab == Tab.Tools && toolsRest) tool else null
    /** The Tools tab has stood for a moment: one only passed with L1 or R1 makes no page over the home ([TOOLS_REST_MS], StudioHost). */
    internal var toolsRest by mutableStateOf(false)
    internal const val TOOLS_REST_MS = 300L
    /** The tool chosen there. */
    var tool by mutableStateOf(ToolPlans.all.first())
        private set
    fun pickTool(p: ToolPlan) { if (p != tool) { tool = p; if (ToolChange.row >= 0) ToolChange.rest(); Sounds.select() } }
    internal fun stepTool(by: Int, round: Boolean) { val all = ToolPlans.all; val to = all.indexOf(tool) + by; all.getOrNull(if (round) Math.floorMod(to, all.size) else to)?.let(::pickTool) }

    /** A tool's layout or choice is about to change on the Tools tab: that is a step Y takes back. */
    internal fun toolChanging() { if (open) mark() }

    /** Home rows is held: the home's own row names are what is worked on (RowPicker), and it shows the one under the highlight. */
    val rowsHeld: Boolean get() = showing && !comparing && holdsRows

    /** A part is being picked: the rail is up and the home has stepped back for it (StudioSpots.kt). */
    val picking: Boolean get() = showing && tab == Tab.Parts && level == Level.Spots && !comparing

    /**
     * The home leaves room for the tab that names what is tried all the while the Studio is over it: made only when a
     * look went on, the size changed in the middle of the look's crossfade and everything showed twice.
     */
    val wordRoom: Boolean get() = showing

    /** The home stands back: for the strip of parts while one is picked, with one screen to itself for the deck all the while. */
    /** The options stand in a panel beside the home (one wide screen): its lists run down, and the D-pad with them. */
    var side by mutableStateOf(false)

    val stepsBack: Boolean get() = picking || showing && ScreenRoles.alone

    /**
     * The home shows [layout] (StudioHost says so whenever it changes). One put on while the Studio is open, whether
     * tried, kept, put back or compared, gets the highlight on what was highlighted when the Studio opened, as the
     * layout try-on does: both screens then show the same thing, during and after.
     */
    internal fun layoutShown(layout: String) {
        if (open && layoutOn != null && layoutOn != layout) {
            homeAt?.let { LayoutSwitch.aim(layout, it) }
            // Back on the layout it opened on: the very item, not the nearest thing to what the other screen showed.
            homeKey(layout)?.let { FocusMemory.remember(Route.Home.key, it) }
            aimed = layout
        }
        layoutOn = layout
    }

    /** The same aim again for [layout], the one on now. */
    internal fun aimAgain(layout: String) {
        if (!open || layoutOn != layout || layout != Store.settings.look.homeLayout) return
        val at = homeAt ?: return
        if (aimed != layout) return
        LayoutSwitch.aim(layout, at)
        homeKey(layout)?.let { FocusMemory.remember(Route.Home.key, it) }
        Nav.focusTick++
    }

    /**
     * Opens the Studio: on [tab], or on Parts with part [spot]'s board open ([knob]: the row to land on, by its
     * English label), or on the card [card] of Discover or Setups. From anywhere: it is the home that is dressed.
     * [here]: opened about what is on show, so a system, a collection or a folder it was pressed in stays in view for
     * what acts there, and is open again once the Studio closes.
     */
    fun show(spot: String? = null, tab: Tab? = null, knob: String? = null, card: String? = null, here: Boolean = false) {
        if (open) settle() else {
            // The page's own: opened from the system bar (Y there), the game under it still counts.
            homeAt = io.github.zahakj.tandem.Selection.page
            layoutOn = Store.allSettings.look.homeLayout
            openLayout = layoutOn
            openKey = FocusMemory.get(Route.Home.key)
            backKey = null
            landing = null
            backIn = emptyList()
            from = if (here) StudioFrom.take() else null
            aimed = null
            padHeld = false
        }
        Nav.closeOverlays()
        if (StartMenu.open) StartMenu.close()
        IconGrid.menu = null
        // Left open, the grid's folder would keep every button from the Studio.
        IconGrid.openFolder = null
        FolderPopup.close()
        if (Nav.route != Route.Home) {
            while (Nav.back()) Unit
            if (Nav.route != Route.Home) Nav.replace(Route.Home)
        }
        // Over one of the places: that is left, with what was tried on it and not saved, before the draft begins.
        ToolChange.rest()
        Places.closeAll()
        if (!open) {
            Draft.begin()
            touched.clear()
            wide = false
            start = Snap.take()
            baseline = null
            changes = emptyList()
            undo = null
            away = null
            canUndo = false
            undone = false
            leaving = false
            left = null
            comparing = false
            tryBase = null
            trying = null
            tryingName = null
            aDown = false
            bDown = false
            open = true
            Sounds.menuOpen()
        }
        this.tab = tab ?: Tab.Parts
        if (spot != null && StudioPlan.spot(spot) != null) this.spot = spot
        // A row asked for by name is on the part this home shows it on (the clock, on a home without the top bar).
        if (knob != null && this.tab == Tab.Parts) StudioPlan.partOf(knob, state())?.let { this.spot = it }
        level = if (this.tab == Tab.Parts && spot == null && knob == null) Level.Spots else Level.Board
        knobKey = knob
        if (card != null) focusCard(card)
    }

    /**
     * B from the top, or Start: an option held or a look tried goes back, and the Studio closes, after asking what to
     * do with changes that aren't saved. With none it asks nothing.
     */
    fun close() {
        if (!open) return
        putBack()
        keepShown()
        settle()
        if (dirty) {
            noteRows()
            leaveAt = 0
            leaving = true
            Sounds.select()
            return
        }
        finish()
    }

    /** The Studio closes on whatever the stores hold now; the draft ends with it. */
    private fun finish() {
        Draft.end()
        leaving = false
        undo = null
        away = null
        canUndo = false
        baseline = null
        changes = emptyList()
        // Whatever was put back just now changed the layout: aimed before that layout composes.
        val layout = Store.allSettings.look.homeLayout
        if (layoutOn != null && layoutOn != layout) homeAt?.let { LayoutSwitch.aim(layout, it) }
        // On the layout it opened on, the highlight is back on the item it was on. While the Studio was open that
        // memory was written over: by a layout tried on, and by whatever took the highlight as tiles were built again.
        backKey = homeKey(layout)
        landing = null
        backKey?.let { FocusMemory.remember(Route.Home.key, it) }
        openLayout = null
        openKey = null
        layoutOn = null
        homeAt = null
        open = false
        start = null
        val was = from
        from = null
        if (was != null) {
            backIn = was.open(layout)
            // That was a game in a world which is no more: on the Console itself, the system it was.
            if (backKey != null && was.world != null && ConsoleWorld.system != was.world) backKey = "s:${was.world}"
            // Going into a world forgets what the home had.
            backKey?.let { FocusMemory.remember(Route.Home.key, it) }
        }
        backWorld = ConsoleWorld.system
        Nav.focusTick++
        Sounds.menuClose()
    }

    /**
     * The home is no longer what shows (a row opened a screen): nothing stays in the air while the Studio waits. A
     * knob held is let go as it is: what its own card opened (a colour typed, a picture chosen) decides from there.
     */
    internal fun leave() {
        if (!open) return
        putBack()
        if (level == Level.Adjust) { RowPicker.stop(); BarPicker.stop(); level = Level.Board; entry = null }
        settle()
        if (away == null) away = Snap.take()
    }

    /** The home shows again after a row's own screen: what was changed there is the step Y takes back. */
    internal fun cameBack() {
        val a = away ?: return
        away = null
        if (open && a.differs(Snap.take())) mark(a)
        noteRows()
    }

    /** A color on show for an icon of the bar is part of the draft, as every press in Bar icons is: saving and leaving count it. */
    private fun keepShown() {
        if (comparing) endCompare()
        BarPicker.keepShown()
    }

    /** Ends whatever is in the air, keeping none of it: the comparison, a knob held (put back), a look tried (taken off). */
    private fun settle() {
        if (comparing) endCompare()
        if (holdsStrip) putKnobBack() else if (level == Level.Adjust) dropKnob()
        dropTry()
    }

    // --- Buttons -------------------------------------------------------------------------------------------------

    /**
     * The D-pad, A and B while the Studio is open, from the activity once the bindings have made them so, before any
     * screen sees them. A and B act on release, and only after a press made here (the release of the A that opened
     * the Studio does nothing). True when the key was used up.
     */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (!owning()) { padHeld = false; return false }
        if (down) putBack()
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) {
            padHeld = down
            // In a panel the answers stand one under the other: Up and Down walk them too.
            if (down) { if (leaving) leaveMove(if (side && dy != 0) dy else along(dx)) else if (comparing) endCompare() else pad(dx, dy) }
            return true
        }
        val role = TryOnKeys.of(code) ?: return false
        if (leaving) {
            if (down) { if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else bDown = true } }
            else if (role == TryOnKeys.Role.Keep) { if (aDown) { aDown = false; leaveWith(leaveAt) } }
            else if (bDown) { bDown = false; leaveWith(2) }
            return true
        }
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else bDown = true }
        } else when (role) {
            TryOnKeys.Role.Keep -> if (aDown) { aDown = false; if (comparing) endCompare() else a() }
            TryOnKeys.Role.Cancel -> if (bDown) { bDown = false; if (comparing) endCompare() else b() }
        }
        return true
    }

    /** Every other button while the Studio is open. True when the press was used up (always, while it owns them). */
    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (leaving) return true
        if (comparing) { endCompare(); return true }
        when (b) {
            // Choose dock apps held: the app under the highlight moves along the dock.
            Button.L1, Button.R1 -> if (holdsRows) {
                // Console's rows go across, the way the language reads; Shelves' go down.
                val by = if (b == Button.L1) -1 else 1
                RowPicker.move(if (io.github.zahakj.tandem.data.Store.settings.look.homeLayout == "console") along(by) else by)
            } else if (holdsDock) {
                val by = along(if (b == Button.L1) -1 else 1)
                if (ctx?.let { DockPicker.move(it, by) } == true) { Sounds.move(); noteRows() } else Sounds.error()
            } else if (holdsBar) { if (!BarPicker.painting) BarPicker.nudge(along(if (b == Button.L1) -1 else 1)) }
            else stepTab(if (b == Button.L1) -1 else 1)
            // The toast's own button first (Undo after Save), then Before.
            Button.Select -> if (Toasts.message != null && Toasts.action != null) Toasts.act() else compare()
            Button.Start -> close()
            Button.X -> save()
            Button.Y, Button.Grab -> if (holdsRows) RowPicker.change() else if (holdsBar) paintBarIcon() else undoLast()
            else -> Unit
        }
        return true
    }

    /** Left and Right along something laid out from the start side: +1 towards the end. */
    private fun along(dx: Int) = if (rtlNow) -dx else dx

    private fun pad(dx: Int, dy: Int) {
        when (tab) {
            Tab.Tools -> tool.let { p -> if (dy != 0) ToolChange.moveRow(p, dy) else ToolChange.step(p, along(dx)) }
            Tab.Discover -> if (side) moveCardDown(along(dx), dy) else moveCard(along(dx), dy)
            Tab.Setups -> {
                val n = StudioLooks.setups().size
                val next = StudioPlan.moveKnob(setupAt.coerceIn(0, (n - 1).coerceAtLeast(0)), n, along(dx), dy, if (side) SIDE_COLUMNS else StudioPlan.COLUMNS)
                if (next != setupAt) { setupAt = next; Sounds.move() }
            }
            else -> when {
                // Along the rail and round its ends; Up and Down have nowhere to go.
                tab == Tab.Parts && level == Level.Spots -> if (dx != 0) {
                    spot = StudioPlan.moveSpot(spot, along(dx), spots())
                    knobKey = null
                    Sounds.move()
                }
                holdsRows -> RowPicker.pad(along(dx), dy)
                holdsBar -> BarPicker.pad(along(dx), dy)
                // In a panel the options stand two to a line: Up and Down go a line.
                level == Level.Adjust -> if (dx != 0) stepOption(along(dx)) else if (side && dy != 0 && (sideGrid(row()) || holdsDock)) stepOption(dy * SIDE_COLUMNS)
                else -> {
                    val rows = rows()
                    val next = StudioPlan.moveKnob(knob, rows.size, along(dx), dy, if (side) 1 else StudioPlan.COLUMNS)
                    if (next != knob) { knobKey = rows.getOrNull(next)?.en; Sounds.move() }
                }
            }
        }
    }

    private fun a() {
        when (tab) {
            Tab.Tools -> ToolChange.step(tool, 1, round = true)
            Tab.Discover -> wearFocused()
            Tab.Setups -> pressSetup()
            else -> when {
                tab == Tab.Parts && level == Level.Spots -> {
                    if (rows().isEmpty()) { Sounds.error(); return }
                    level = Level.Board
                    knobKey = null
                    Sounds.select()
                }
                level == Level.Adjust -> keepKnob()
                else -> pressKnob()
            }
        }
    }

    private fun b() {
        when {
            tab == Tab.Discover && tryBase != null -> { dropTry(); Sounds.back() }
            holdsRows && RowPicker.back() -> Unit
            holdsBar && BarPicker.back() -> Unit
            level == Level.Adjust -> putKnobBack(fade = true)
            tab == Tab.Parts && level == Level.Board -> { level = Level.Spots; Sounds.back() }
            else -> close()
        }
    }

    /** L1 (-1) / R1 (+1): the tab before or after; R1 is the next one in every language. */
    fun stepTab(by: Int) = goTab(Tab.entries[Math.floorMod(tab.ordinal + by, Tab.entries.size)])

    fun goTab(t: Tab) {
        if (t == tab) return
        putBack()
        settle()
        tab = t
        toolsRest = false
        ToolChange.rest()
        level = if (t == Tab.Parts) Level.Spots else Level.Board
        knobKey = null
        Sounds.page()
    }

    // --- Knobs ---------------------------------------------------------------------------------------------------

    /** A on a knob: a switch flips, a choice or a dial is picked up, anything else does what it does. */
    private fun pressKnob() {
        val row = row() ?: return
        fresh = row.en.takeIf { touched.add(it) }
        when {
            row.en == DockPicker.ROW -> {
                val c = ctx ?: return
                entry = Snap.take()
                DockPicker.start(c)
                level = Level.Adjust
                Sounds.select()
            }
            row.en == RowPicker.ROW -> {
                entry = Snap.take()
                RowPicker.start()
                level = Level.Adjust
                Sounds.select()
            }
            row.en == BarPicker.ROW -> {
                entry = Snap.take()
                BarPicker.start()
                level = Level.Adjust
                Sounds.select()
            }
            row.toggle != null -> { mark(); row.onClick(); Sounds.toggle(!row.toggle) }
            row.options != null || row.onLeft != null || row.onRight != null -> {
                entry = Snap.take()
                option = row.options?.indexOfFirst { it.first == row.selected }?.coerceAtLeast(0) ?: 0
                level = Level.Adjust
                Sounds.select()
            }
            else -> {
                val before = Snap.take()
                row.onClick()
                if (before.differs(Snap.take())) mark(before)
                Sounds.select()
            }
        }
    }

    /** How many places the D-pad has along the knob held: its options and its extra card. */
    private fun places(row: SettingRow): Int = row.options.orEmpty().size + if (row.pickerExtra != null) 1 else 0

    private fun stepOption(by: Int) {
        val row = row() ?: return
        if (row.en == DockPicker.ROW) { if (ctx?.let { DockPicker.step(it, by) } == true) Sounds.move(); return }
        if (row.options == null) {
            // A dial: each step goes on at once (it is a small one).
            (if (by < 0) row.onLeft else row.onRight)?.invoke()
            Sounds.toggle()
            return
        }
        val next = (option + by).coerceIn(0, places(row) - 1)
        if (next == option) return
        option = next
        pendingTick++
        Sounds.move()
    }

    /** Puts the option the D-pad rests on onto the home (StudioHost calls it once the D-pad has rested). */
    internal fun commitPending() {
        pendingDone = pendingTick
        if (level != Level.Adjust) return
        val row = row() ?: return
        val id = row.options?.getOrNull(option)?.first ?: return
        if (id != row.selected) row.pick?.invoke(id)
    }

    private fun keepKnob() {
        val row = row()
        row?.let { touched += it.en }
        fresh = null
        // Choose dock apps: A puts the app on the dock or takes it off, and the strip stays up (B is done).
        if (row?.en == DockPicker.ROW) { ctx?.let { DockPicker.toggle(it) }; Sounds.toggle(ctx?.let { DockPicker.onDock(it) } == true); noteRows(); return }
        if (row?.en == RowPicker.ROW) { RowPicker.a(); return }
        if (row?.en == BarPicker.ROW) { BarPicker.a(); return }
        // The extra card (Custom colour…, a picture of your own) opens what it opens; the knob stays held.
        if (row?.options != null && option >= row.options.size) { row.pickerExtra?.second?.invoke(); Sounds.select(); return }
        commitPending()
        val before = entry
        entry = null
        level = Level.Board
        if (before != null && before.differs(Snap.take())) mark(before)
        // Real art kept: what it needs is downloaded now, not as the highlight passed over it.
        if (row?.en == "Icon art") IconArt.kept()
        Sounds.confirm()
        noteRows()
    }

    /** The picture of the option held was adjusted (ArtFraming.kt), which chose it too: the knob is kept, as one step Y takes back. */
    internal fun adjusted() { if (level == Level.Adjust && !holdsDock) keepKnob() }

    /** Whether the option the D-pad rests on is another than the one on (StudioHost: only then is there a change to fade). */
    internal fun pendingChanges(): Boolean {
        if (level != Level.Adjust) return false
        val row = row() ?: return false
        val id = row.options?.getOrNull(option)?.first ?: return false
        return id != row.selected
    }

    private fun putKnobBack(fade: Boolean = false) {
        if (holdsStrip) {
            // Done: the dock or the bar stays as it was made, as one step Y takes back.
            RowPicker.stop()
            BarPicker.stop()
            val before = entry
            entry = null
            level = Level.Board
            if (before != null && before.differs(Snap.take())) mark(before)
            Sounds.back()
            noteRows()
            return
        }
        dropKnob(fade)
        Sounds.back()
    }

    /** Choose dock apps is the knob held. */
    val holdsDock: Boolean get() = level == Level.Adjust && tab != Tab.Discover && tab != Tab.Setups && row()?.en == DockPicker.ROW

    /** Bar icons is the knob held. */
    val holdsBar: Boolean get() = level == Level.Adjust && tab != Tab.Discover && tab != Tab.Setups && row()?.en == BarPicker.ROW

    /** Home rows is the knob held. */
    val holdsRows: Boolean get() = level == Level.Adjust && tab != Tab.Discover && tab != Tab.Setups && row()?.en == RowPicker.ROW

    /** One of the three is held: every press is a change of its own, and B is done. */
    private val holdsStrip: Boolean get() = holdsDock || holdsBar || holdsRows

    /** A tap on a tile of Home rows' other pages. */
    fun tapRowPick(i: Int) { if (holdsRows) { row()?.let { touched += it.en }; fresh = null; RowPicker.tapPick(i) } }

    /** A tap on a row's name, on the home or in the deck. */
    fun tapHomeRow(id: String) { if (holdsRows) { row()?.let { touched += it.en }; fresh = null; RowPicker.tapRow(id) } }

    /** A tap on an icon of Bar icons: it goes from the bar to the shelf, or from there to the bar. */
    fun tapBarIcon(id: String) { if (holdsBar) { row()?.let { touched += it.en }; fresh = null; BarPicker.tap(id) } }

    /** Y on an icon of Bar icons: its colours to choose from. */
    fun paintBarIcon() { if (holdsBar) { row()?.let { touched += it.en }; fresh = null; BarPicker.paint() } }

    /** A finger has picked an icon up there. */
    internal fun dragsBar(): Boolean { if (!holdsBar || BarPicker.painting) return false; row()?.let { touched += it.en }; fresh = null; return true }

    /** A tap on an app in the dock's strip: the highlight goes there and it is put on or taken off. */
    fun tapDockApp(key: String) {
        if (!holdsDock) return
        DockPicker.go(key)
        keepKnob()
    }

    /** The knob held is let go and everything is as it was when it was picked up (its options save as they go on). */
    private fun dropKnob(fade: Boolean = false) {
        level = Level.Board
        fresh?.let { touched -= it }
        fresh = null
        val was = entry
        entry = null
        putBack()
        if (was == null || !was.differs(Snap.take())) return
        // With [fade] the home goes back as it changed, in one fade (StudioHost), where one can be shown.
        if (fade && fades > 0) { back = was; backTick++ } else { was.put(); refreshAudio() }
    }

    /** What B put back and the home has yet to show: it goes on under a fade, or at once before anything else is done. */
    private var back: Snap? = null
    var backTick by mutableIntStateOf(0)
        private set

    /** Hosts that fade what [backTick] announces. */
    internal var fades = 0

    internal fun putBack() {
        val b = back ?: return
        back = null
        b.put()
        refreshAudio()
    }

    private fun refreshAudio() {
        Music.refresh()
        Sounds.refreshFiles()
    }

    // --- Before and after ----------------------------------------------------------------------------------------

    /** Select: the home as it was when the Studio opened; any button then brings back how it is now. */
    private fun compare() {
        val was = start ?: return
        if (level == Level.Adjust) commitPending()
        val now = Snap.take()
        if (!was.differs(now)) { Sounds.error(); Toasts.show(Tx.s(R.string.studio_compare_same)); return }
        after = now
        was.put()
        comparing = true
        Sounds.swap()
    }

    private fun endCompare() {
        after?.put()
        after = null
        comparing = false
        Sounds.swap()
    }

    // --- Discover ------------------------------------------------------------------------------------------------

    fun focusedCard(): StudioLooks.Card? {
        val r = StudioLooks.rails().getOrNull(rail) ?: return null
        return r.cards.getOrNull(cardAt[r.id] ?: 0)
    }

    /** How many cards or options stand on a line of the panel. */
    const val SIDE_COLUMNS = 2

    /** A knob whose options the panel shows as a grid of pictures (the pickers with a form of their own keep theirs). */
    internal fun sideGrid(row: SettingRow?): Boolean = row?.options != null && row.en != DockPicker.ROW && row.en != BarPicker.ROW && row.en != RowPicker.ROW

    /** In a panel a rail's cards stand two to a line: along the line, down the lines, and past the last line the next rail. */
    private fun moveCardDown(dx: Int, dy: Int) {
        val rails = StudioLooks.rails()
        if (rails.isEmpty()) return
        val from = rail.coerceIn(0, rails.size - 1)
        val last = (rails[from].cards.size - 1).coerceAtLeast(0)
        val was = (cardAt[rails[from].id] ?: 0).coerceIn(0, last)
        var at = (was + dx).coerceIn(0, last)
        var to = from
        if (dy != 0) {
            val next = at + dy * SIDE_COLUMNS
            when {
                next in 0..last -> at = next
                dy > 0 && at / SIDE_COLUMNS < last / SIDE_COLUMNS -> at = last
                else -> to = (from + dy).coerceIn(0, rails.size - 1)
            }
        }
        if (to != from) rail = to else cardAt[rails[from].id] = at
        if (to != from || at != was) { tryTick++; Sounds.move() }
    }

    private fun moveCard(dx: Int, dy: Int) {
        val rails = StudioLooks.rails()
        if (rails.isEmpty()) return
        val before = rail to (cardAt[rails[rail.coerceIn(0, rails.size - 1)].id] ?: 0)
        rail = (rail + dy).coerceIn(0, rails.size - 1)
        val r = rails[rail]
        val at = ((cardAt[r.id] ?: 0) + dx).coerceIn(0, (r.cards.size - 1).coerceAtLeast(0))
        cardAt[r.id] = at
        if (before != rail to at) { tryTick++; Sounds.move() }
    }

    private fun focusCard(key: String) {
        if (tab == Tab.Setups) {
            StudioLooks.setups().indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { setupAt = it }
            return
        }
        StudioLooks.rails().forEachIndexed { i, r ->
            val at = r.cards.indexOfFirst { it.key == key }
            if (at >= 0) { rail = i; cardAt[r.id] = at }
        }
    }

    /** The card the highlight rests on goes on the home, unsaved (StudioHost calls it once the D-pad has rested). */
    internal fun tryFocused() {
        tryDone = tryTick
        if (tab != Tab.Discover || comparing) return
        val card = focusedCard()
        val change = card?.change
        if (card == null || change == null) { dropTry(); return }
        val base = tryBase ?: Store.allSettings.also { tryBase = it }
        Store.previewSettings { base.copy(look = change(base.look)) }
        trying = card.key
        tryingName = card.name
    }

    /** Takes off a look that was only tried. */
    private fun dropTry() {
        tryDone = tryTick
        tryBase?.let { b -> Store.previewSettings { b } }
        tryBase = null
        trying = null
        tryingName = null
    }

    /** A on a card: the look is kept (or the card opens what it opens). */
    private fun wearFocused() {
        val card = focusedCard() ?: return
        wide = true
        if (card.change == null) {
            dropTry()
            card.open?.invoke()
            Sounds.select()
            return
        }
        // What it replaces (a colour of your own among it), for Y.
        val before = settled()
        tryFocused()
        tryBase = null
        trying = null
        tryingName = null
        if (before.differs(Snap.take())) mark(before)
        refreshAudio()
        SetArt.warmLibrary()
        Sounds.confirm()
        noteRows()
    }

    // --- Setups --------------------------------------------------------------------------------------------------

    /** A on a setup: it says what it replaces first; one of your own can be saved over or removed from there. */
    private fun pressSetup() {
        val c = ctx ?: return
        val card = StudioLooks.setups().getOrNull(setupAt) ?: return
        if (card.key == Setups.NEW_KEY) { card.press(c); return }
        val mine = SetupStore.setups.firstOrNull { Setups.key(it) == card.key }
        Sounds.select()
        Confirm.ask(
            { Tx.s(R.string.studio_setup_ask, card.name) }, { listOfNotNull(Tx.s(R.string.studio_setup_replaces), if (card.key == "preset:" + Pocket.ID) Pocket.moves() else null).joinToString(" ") }, { Tx.s(R.string.studio_setup_use) },
            alt = if (mine != null) ({ Tx.s(R.string.studio_hint_manage) }) else null, altAction = { mine?.let { Setups.manage(it) } },
        ) {
            val press = press@{
                if (!open) return@press
                val before = Snap.take()
                // The Studio has its own undo: a setup put on before never turns this press into taking it off.
                Presets.forgetUndo()
                Setups.forgetUndo()
                wide = true
                card.press(c)
                if (before.differs(Snap.take())) mark(before)
                noteRows()
            }
            if (card.key == "preset:" + Pocket.ID) Pocket.whenReady(c, press) else press()
        }
    }

    // --- Touch ---------------------------------------------------------------------------------------------------

    fun tapSpot(id: String) {
        putBack()
        if (comparing) { endCompare(); return }
        if (StudioPlan.spot(id) == null) return
        if (tab != Tab.Parts) goTab(Tab.Parts)
        if (holdsStrip) putKnobBack() else if (level == Level.Adjust) dropKnob()
        // A tap moves the rail to the part; a tap on the part it is on opens it.
        if (level == Level.Spots && spot != id) { spot = id; knobKey = null; Sounds.move(); return }
        spot = id
        knobKey = null
        level = Level.Board
        Sounds.select()
    }

    fun tapKnob(en: String) {
        putBack()
        if (comparing) { endCompare(); return }
        if (holdsStrip) putKnobBack() else if (level == Level.Adjust) dropKnob()
        if (tab == Tab.Parts) level = Level.Board
        knobKey = en
        pressKnob()
    }

    fun tapOption(i: Int) {
        val row = row() ?: return
        if (level != Level.Adjust) return
        option = i.coerceIn(0, (places(row) - 1).coerceAtLeast(0))
        if (row.options != null && option >= row.options.size) keepKnob() else commitPending()
    }

    fun tapDial(by: Int) { if (level == Level.Adjust) stepOption(by) }

    fun tapCard(railIndex: Int, at: Int) {
        putBack()
        if (comparing) { endCompare(); return }
        val r = StudioLooks.rails().getOrNull(railIndex) ?: return
        val same = rail == railIndex && (cardAt[r.id] ?: 0) == at
        rail = railIndex
        cardAt[r.id] = at
        if (same || r.cards.getOrNull(at)?.change == null) wearFocused() else tryFocused()
    }

    fun tapSetup(i: Int) {
        putBack()
        if (comparing) { endCompare(); return }
        if (setupAt == i) pressSetup() else setupAt = i
    }

    fun tapA() { putBack(); if (leaving) return; if (comparing) endCompare() else a() }
    fun tapB() { putBack(); if (leaving) { leaveWith(2); return }; if (comparing) endCompare() else b() }
    fun tapCompare() { putBack(); if (comparing) endCompare() else compare() }
}
