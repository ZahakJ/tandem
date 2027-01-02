package io.github.zahakj.tandem.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.zahakj.tandem.Bindings
import io.github.zahakj.tandem.Command
import io.github.zahakj.tandem.DiscordPresence
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.audio.SoundPack
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.flow.collectLatest

/*
 * How Settings is organised.
 *
 * Every feature still writes its own rows in its own file (appearanceSections, soundSettings, systemsSettings...).
 * [SettingsPlan] sorts the rows about how Tandem works into six pages, each a few short groups with the rows people
 * change most first, and nothing folded away; the rows about how it looks go to the parts of the home the Studio points
 * at ([StudioPlan], StudioPlan.kt). A coherent set of rarer rows (the dock and widgets, accounts, performance) is a short page of
 * its own, a [SettingsPlan.Sub], opened from one row on its page. Each setting has one place; rows are picked by
 * their group title and label. Every row a feature builds is either placed or dropped on purpose; SettingsPlanTest
 * fails when one isn't, and a debug build shows a stray row under "Not placed" on its page. docs/SETTINGS.md maps
 * every setting to its place.
 */

/** Galleries above a page's groups. See [SettingsLayout]. */
class SettingsHeaderSpec(
    val keys: List<List<String>>,
    val content: LazyListScope.(target: String?, onFocusKey: (String) -> Unit) -> Unit,
    val row: (String) -> SettingRow?,
)

/** One Settings page: its tile on the first screen (or, for a [parent]'s page, its row there) and its groups. */
class SettingsCategory(
    val id: String,
    val title: String,
    val icon: Glyph,
    val color: Color,
    /** What lives here, in a sentence (side panel and search). */
    val blurb: String,
    /** The current state in a few words, under the tile's title. */
    val summary: String,
    val sections: List<SettingSection>,
    /** The page this one opens from; null for the six pages on the first screen. */
    val parent: String? = null,
    /** [title] in English, never shown: English words find the page in every language. */
    val en: String = title,
) {
    val route: Route get() = SettingsCategories.route(id)

    /** The first few rows of the page, shown with their values beside the tile. */
    val highlights: List<SettingRow> get() = sections.flatMap { it.rows }.take(4)
}

object SettingsCategories {
    /** Page ids in the order the tiles show (and L1/R1 step through them). */
    val ids = listOf("screens", "sound", "controls", "library", "play", "tandem")

    fun route(id: String): Route = Route.SettingsPage(id)

    fun idOf(route: Route): String? = (route as? Route.SettingsPage)?.id

    /** The page a subpage opens from; null for the six pages. */
    fun parentOf(id: String): String? = SettingsPlan.sub(id)?.parent

    /** A page's name, in Tandem's language. */
    fun title(id: String): String = Tx.s(titleRes(id))

    /** What a subpage is for, in a line. */
    fun help(id: String): String = SettingsPlan.sub(id)?.let { Tx.s(it.help) }.orEmpty()

    /** A page's name in English: never shown, for search. */
    fun titleEn(id: String): String = Tx.en(titleRes(id))

    @StringRes private fun titleRes(id: String): Int = SettingsPlan.sub(id)?.name ?: when (id) {
        "screens" -> ScreenRoles.words(R.string.settings_page_screens, R.string.settings_page_screens_one)
        "sound" -> R.string.settings_page_sound
        "controls" -> R.string.settings_page_controls
        "library" -> R.string.settings_page_library
        "tandem" -> R.string.settings_page_tandem
        else -> R.string.settings_page_play
    }

    /** The page L1 (-1) or R1 (+1) moves to; from a subpage, its page's neighbour. */
    fun step(id: String, by: Int): String {
        val top = parentOf(id) ?: id
        return ids[(ids.indexOf(top).coerceAtLeast(0) + by + ids.size) % ids.size]
    }
}

/**
 * Where every row goes: plain data, so a test can check it. A [Pick] is a feature's group title and a row label;
 * [Pick.layout] shows it only with the icon grid ("grid"), only with Orbit ("orbit"), only with Spotlight
 * ("spotlight"), only with Stage ("stage"), with every layout but the icon grid ("nogrid"), with every layout but the icon grid and Spotlight
 * ("other"), or only with the row layouts, none of those three ("rows").
 */
object SettingsPlan {
    data class Pick(val section: String, val label: String, val layout: String? = null)

    /** A group of a page: [title] is its English name (its rows' focus keys use it), [name] what it shows. */
    data class Group(val title: String, @StringRes val name: Int, val main: List<Pick>, @StringRes val note: Int? = null)

    /**
     * A short page of its own, opened from a row on page [parent]; [title] (English, a key) and [name] (shown) name
     * both the row and the page.
     */
    data class Sub(val id: String, val parent: String, val title: String, @StringRes val name: Int, val icon: Glyph, @StringRes val help: Int)

    private fun p(section: String, vararg labels: String) = labels.map { Pick(section, it) }
    private fun grid(section: String, vararg labels: String) = labels.map { Pick(section, it, "grid") }
    private fun nogrid(section: String, vararg labels: String) = labels.map { Pick(section, it, "nogrid") }
    private fun orbit(section: String, vararg labels: String) = labels.map { Pick(section, it, "orbit") }
    private fun spotlight(section: String, vararg labels: String) = labels.map { Pick(section, it, "spotlight") }
    private fun stage(section: String, vararg labels: String) = labels.map { Pick(section, it, "stage") }
    private fun other(section: String, vararg labels: String) = labels.map { Pick(section, it, "other") }
    private fun rows(section: String, vararg labels: String) = labels.map { Pick(section, it, "rows") }

    /** The group of a [Pick] that is the row opening a [Sub]; the pick's label is the subpage's id. */
    const val LINK = "›"
    private fun link(id: String, layout: String? = null) = listOf(Pick(LINK, id, layout))

    /** The label of a [Pick] that takes every row of its group, for groups whose rows change (connected controllers). */
    const val ALL = "*"
    private fun all(section: String) = listOf(Pick(section, ALL))

    /** The kind of home a layout is, as [Pick.layout] tells them apart: "grid", "orbit", "spotlight", "stage" or "rows". */
    fun homeKind(layout: String): String = if (layout in HomeKinds) layout else "rows"

    val HomeKinds = listOf("grid", "orbit", "spotlight", "stage", "rows")

    /** Rows that do nothing while only the top screen is in use (Single screen, or a handheld with one). */
    val twoScreens = setOf(
        "Swap screens", "Apps open on", "Hold Back to move", "Other screen", "Style", "Bottom screen when idle",
        "Bottom screen while playing", "In game", "Off after", "Companion apps", "Name card", "Frame rate while playing",
        "Middle button opens", "Monitor screen", "Screen brightness", "X button", "controls/deck",
        // Captures are taken from beside the game, on the other screen.
        "Clip length", "Voice in clips", "Capture notice", "screens/companion",
    )

    /** Those of [twoScreens] a handheld with one screen and no other has too: the menu over the game, and its captures (InGameMenu.kt). */
    val overGame = setOf("Middle button opens", "Voice in clips", "Capture notice", "screens/companion")

    /** Those of [twoScreens] about where apps start: a second screen that takes only apps is enough for them. */
    val startsOn = setOf("Apps open on", "Hold Back to move")

    /**
     * Whether the row [label] does anything on this handheld: with [oneScreen] for Tandem, [second] a display apps can
     * start on, and [single] screen mode on.
     */
    fun offered(label: String, oneScreen: Boolean, second: Boolean, single: Boolean): Boolean = when {
        // The switch stays wherever there is a second screen to leave out, so it can be turned off again.
        label == "Single screen" -> second
        !oneScreen || label !in twoScreens -> true
        label in overGame && !second && !single -> true
        else -> label in startsOn && second && !single
    }

    /** Whether a pick for [layout] (see [Pick.layout]) shows on a home of [kind]. */
    fun shows(layout: String?, kind: String): Boolean = when (layout) {
        null -> true
        "grid" -> kind == "grid"
        "nogrid" -> kind != "grid"
        "orbit" -> kind == "orbit"
        "spotlight" -> kind == "spotlight"
        "stage" -> kind == "stage"
        "other" -> kind != "grid" && kind != "spotlight"
        // The homes whose dock takes a style: Orbit's tray and Spotlight's rail are their own.
        "docked" -> kind != "orbit" && kind != "spotlight"
        else -> kind == "rows"
    }

    /** Tandem's subpages keep the ids they had under Play & system (links and focus memories name them). */
    val subs: List<Sub> = listOf(
        Sub("screens/art", "screens", "Art & video", R.string.settings_sub_art, Glyph.Film, R.string.settings_sub_art_help),
        Sub("controls/middle", "play", "Monitor panel", R.string.monitor_panel, Glyph.HomeButton, R.string.monitor_panel_sub_help),
        Sub("controls/pads", "controls", "Connected controllers", R.string.settings_sub_pads, Glyph.Gamepad, R.string.settings_sub_pads_help),
        Sub("controls/deck", "controls", "Deck", R.string.settings_sub_deck, Glyph.Keyboard, R.string.settings_sub_deck_help),
        Sub("library/accounts", "library", "Accounts", R.string.settings_sub_accounts, Glyph.Person, R.string.settings_sub_accounts_help),
        Sub("library/pc", "library", "PC games", R.string.shop_settings_title, Glyph.Shop, R.string.shop_settings_help),
        Sub("library/sort", "library", "Sorting & discs", R.string.settings_sub_sort, Glyph.Sort, R.string.settings_sub_sort_help),
        Sub("library/droiddeck", "library", "DroidDeck", R.string.settings_sub_droiddeck, Glyph.Cartridge, R.string.settings_sub_droiddeck_help),
        Sub("library/esde", "library", "ES-DE & Cocoon", R.string.settings_sub_esde, Glyph.FileIn, R.string.settings_sub_esde_help),
        Sub("library/gamenative", "library", "GameNative", R.string.settings_sub_gamenative, Glyph.Monitor, R.string.settings_sub_gamenative_help),
        Sub("play/perf", "play", "Performance & sleep", R.string.settings_sub_perf, Glyph.MoonBolt, R.string.settings_sub_perf_help),
        Sub("play/saver", "play", "Screensaver", R.string.home_play_screensaver, Glyph.Screensaver, R.string.home_saver_page_help),
        Sub("screens/companion", "screens", "Companion & captures", R.string.settings_sub_companion, Glyph.Pip, R.string.settings_sub_companion_help),
        Sub("screens/monitor", "screens", "Tandem Monitor", R.string.monitor_title, Glyph.Monitor, R.string.monitor_sub_help),
        Sub("play/privacy", "tandem", "Privacy & hidden", R.string.settings_sub_privacy, Glyph.Shield, R.string.settings_sub_privacy_help),
        Sub("play/data", "tandem", "Your data", R.string.settings_sub_data, Glyph.Save, R.string.settings_sub_data_help),
        Sub("play/updates", "tandem", "Updates", R.string.settings_updates, Glyph.Update, R.string.whatsnew_sub_help),
        Sub("play/dev", "tandem", "For tinkerers", R.string.settings_sub_dev, Glyph.Wrench, R.string.settings_sub_dev_help),
        Sub("play/pass", "tandem", "Bump", R.string.plaza_settings_title, Glyph.Bump, R.string.plaza_settings_sub_help),
    )

    fun sub(id: String): Sub? = subs.firstOrNull { it.id == id }

    /** Rows that only open a subpage which has its own row elsewhere: search finds the page once, by that row. */
    val doors = setOf("Monitor panel settings")

    /** Rows that take something away. A on them is coral, so coral always means "careful". */
    val careful = setOf("Clear downloaded media", "Disconnect your PC", "Reset suggestions", "Clear Plaza", "Sign out", "Disconnect Discord", "Undo Cocoon import")

    /** The six pages (in tile order), then the subpages. */
    val pages: Map<String, List<Group>> = mapOf(
        "screens" to listOf(
            Group(
                "Screens", R.string.settings_group_screens,
                p("Screens", "Swap screens") + p("Systems & launching", "Single screen", "Apps open on", "Hold Back to move") +
                    p("Screens", "Auto-rotate"),
            ),
            Group("Other screen", R.string.settings_group_other_screen, grid("Icon grid", "Other screen") + other("Bottom screen", "Style") + p("Widgets", "Bottom screen when idle") + link("screens/art")),
            Group("While playing", R.string.settings_group_while_playing, p("Screen off", "Bottom screen while playing", "Off after") + link("screens/companion") + link("screens/monitor")),
        ),
        "sound" to listOf(
            Group("Sounds", R.string.settings_group_sounds, p("Sound & music", "UI sounds", "Custom sounds", "Sound volume", "Pip's voice")),
            Group("Music", R.string.settings_group_music, p("Sound & music", "Music", "Music volume", "Shuffle my music", "Music for each place", "Next song",
                "Game soundbites", "Soundbite volume")),
        ),
        "controls" to listOf(
            Group(
                "Buttons", R.string.settings_group_buttons,
                p("Controls", "Swap A and B", "Swap X and Y", "Feel each move") + p("Icon grid", "X button") + p("Controls", "Rebind buttons", "Button prompts", "Button hints") + p("Top bar", "Zoom hint") + p("Controls", "Hint style"),
                // Replaced with the live bindings when the page is built (buttonsNote).
                note = R.string.settings_group_buttons_note,
            ),
            Group("Controllers", R.string.settings_group_controllers, all(PadLinkGroup) + link("controls/pads") + link("controls/deck")),
        ),
        "library" to listOf(
            Group(
                "Games & systems", R.string.settings_group_games_systems,
                p("Library", "Rescan games") + p("Game folders", "Game folders") + link("library/pc") + p("Systems & launching", "Systems and emulators", "Get emulators") + link("library/sort") +
                    p("Systems & launching", "Android apps") + p("Game folders", "Watch game folders") + link("library/droiddeck") + link("library/gamenative") + link("library/esde"),
            ),
            Group("Artwork & accounts", R.string.settings_group_artwork_accounts, p("Artwork & details", "Scrape library", "Set up sources", "Pictures from games") + link("library/accounts") + p("Artwork & details", "Save art to", "Move downloaded art", "Clear downloaded media")),
        ),
        "play" to listOf(
            Group(
                "Playing", R.string.settings_group_playing,
                link("play/perf") + link("controls/middle") + p("About", "Device access") + p("Home & play", "Close previous game", "Ask before closing a game", "Immersion mode") +
                    p("Systems & launching", "Launch animation"),
            ),
            Group("Between games", R.string.settings_group_between, link("play/saver") + p("This week", "Weekly picks", "Play next layout", "Reset suggestions") + grid("Extras", "Flip through recent games")),
        ),
        "tandem" to listOf(
            Group(
                "Tandem", R.string.settings_group_tandem,
                link("play/updates") + link("play/privacy") + link("play/data"),
            ),
            Group("Language", R.string.settings_group_language, p("Language", "Language", "Calendar")),
            Group("More", R.string.settings_group_more, p("About", "Handbook") + link("play/pass") + p("Home & play", "Use Tandem as the Home screen") + p("About", "Run setup again") + link("play/dev") + p("About", "Send a bug report")),
        ),
        "screens/companion" to listOf(
            Group("Companion & captures", R.string.settings_sub_companion, p("Screen off", "In game", "Companion apps") + p("Systems & launching", "Clip length", "Voice in clips", "Capture notice")),
        ),
        "screens/art" to listOf(Group("Art & video", R.string.settings_group_art_video, p("Bottom screen", "Video snaps", "Moving art", "Logo size", "Name card"))),
        "controls/middle" to listOf(
            Group(
                "Middle button & Monitor", R.string.monitor_title,
                p("Tandem Monitor", "Monitor panel", "Open the Monitor with", "Monitor button", "Monitor gesture", "Monitor screen", "Middle button opens", "Menu over the game", "Menu button", "Menu gesture", "Also when Tandem isn't Home", "Switch off AYN's panel", "Restore AYN's panel"),
            ),
            // Make it yours has them too.
            Group("Menu over the game", R.string.monitor_menu, p("Menu look", "Menu look", "Menu colors", "Pip in the menu", "Menu rows")),
        ),
        "controls/pads" to listOf(
            Group(ControllersGroup, R.string.settings_group_game_controllers, all(ControllersGroup), note = R.string.settings_group_pads_note),
            Group(HomeButtonGroup, R.string.settings_group_home_button, p(HomeButtonGroup, "Controller Home button", "Hold the Home button")),
        ),
        "controls/deck" to listOf(Group("Deck", R.string.settings_group_deck, p("Deck", "Trackpad sensitivity", "Default layout", "Key sounds", "Key haptics"))),
        "library/accounts" to listOf(
            Group("RetroAchievements", R.string.settings_group_retroachievements, p("RetroAchievements", "Account", "Show achievements", "Look up games again", "Sign out")),
            Group("Steam", R.string.settings_group_steam, p("Steam", "Steam Web API key", "Steam account", "Look up achievements", "Sign out")),
            Group("Discord", R.string.settings_group_discord, p("Discord", "Discord status", "Disconnect Discord")),
        ),
        "library/droiddeck" to listOf(Group("DroidDeck", R.string.settings_sub_droiddeck, p("DroidDeck", "DroidDeck library", "Show DroidDeck games"))),
        "library/pc" to listOf(Group("PC games", R.string.shop_settings_title, p("PC games", "Connect your PC", "Open the Shop", "Your PC", "Connect again", "PC games in the library", "Find covers", "Save games to", "Saves on your PC", "Disconnect your PC"))),
        "library/sort" to listOf(Group("Sorting & discs", R.string.settings_sub_sort, p("Library", "Sort games by", "Favorites first", "Ignore The and A", "Make playlists"))),
        "library/esde" to listOf(
            Group("ES-DE", R.string.settings_group_esde, p("From other apps", "Pictures from ES-DE", "Videos from ES-DE", "Details from ES-DE") + p("Systems & launching", "Emulators from ES-DE", "Read ES-DE again")),
            Group("Cocoon", R.string.settings_group_cocoon, p("From other apps", "Art from Cocoon", "Details from Cocoon")),
        ),
        "library/gamenative" to listOf(Group("GameNative", R.string.settings_sub_gamenative, p("GameNative", "GameNative library", "Show GameNative games"))),
        "play/saver" to listOf(Group("Screensaver", R.string.home_play_screensaver, p("Home & play", "Screensaver", "Screensaver style", "Screensaver starts", "Screensaver goes dark"))),
        "play/perf" to listOf(
            Group(
                "Performance & sleep", R.string.settings_group_perf_sleep,
                // On an AYN device the three rows; elsewhere, or until Tandem may write system settings, the one note.
                p("Performance while playing", "Performance mode", "Fan mode", "Refresh rate", "Performance profiles") + p("Home & play", "Pause games in sleep"),
            ),
            Group("AynRamScript", R.string.aynram_group, all("AynRamScript")),
        ),
        "screens/monitor" to listOf(
            Group(
                "Tandem Monitor", R.string.monitor_title,
                p("Tandem Monitor", "Screen brightness", "Brightness step", "Frame rate while playing", "Monitor panel settings", "Frame-time graph", "GPU card", "CPU card", "Heat card", "Power card", "Memory card"),
            ),
        ),
        "play/privacy" to listOf(
            Group("Privacy & hidden", R.string.settings_group_privacy_hidden, p("Home & play", "Private mode") + p("Library", "Show hidden games") + p("Home & play", "Offline for hidden games", "Private mode PIN")),
        ),
        "play/data" to listOf(
            Group(
                "Your data", R.string.settings_group_your_data,
                p("Your data", "Back up", "Restore") + p("From Cocoon", "Import my Cocoon setup", "Undo Cocoon import") + p("Your data", "Import details") +
                    p("Home & play", "Export play stats"),
            ),
        ),
        "play/updates" to listOf(
            Group(
                "Updates", R.string.settings_updates,
                // Updates in builds with the updater; About Tandem in those without. What's new in every build.
                p("About", "Updates", "About Tandem", "Check automatically", "What's new", "Show what's new"),
            ),
        ),
        "play/dev" to listOf(Group("For tinkerers", R.string.settings_group_tinkerers, p("Developer", "Frame timing overlay") + p("Tandem Monitor", "Monitor's own cost") + p("Developer", "Tour every theme"))),
        "play/pass" to listOf(
            Group(
                "Bump", R.string.plaza_settings_title,
                p("Bump", "Bump", "Bump while playing", "Edit Me", "What others see", "Open the Plaza", "Blocked people", "Clear Plaza", "Bump ID"),
            ),
        ),
    )

    /** The focus key of the row on its page that opens subpage [id] (its group and title, see [rowKey]). */
    fun linkKey(id: String): String? {
        val sub = sub(id) ?: return null
        val group = pages[sub.parent]?.firstOrNull { g -> g.main.any { it.section == LINK && it.label == id } } ?: return null
        return rowKey(group.title, sub.title)
    }

    /**
     * Rows a feature builds that no page should show (a second copy of a setting placed elsewhere): built, but never
     * placed. Art fade: only the List home's preview and a theme pack's pictures of its systems fade, and a theme pack
     * brings its own fade; a saved one keeps working.
     */
    val dropped: List<Pick> = p("Bottom screen", "Art fade")

    /**
     * The glyph every row shows on its page, by its English label ("group/label" where two groups of a page share a
     * label). It wins over the glyph the feature gives its row, so no two rows on a page share one and a glyph means
     * the same thing wherever it shows (SettingsGlyphsTest). Subpage rows take [Sub.icon].
     */
    val glyphs: Map<String, Glyph> = mapOf(
        // Make it yours: the Studio's parts (StudioPlan.kt)
        "Home layout" to Glyph.Home, "Font" to Glyph.Text, "Get a look" to Glyph.Download, "Manage theme packs" to Glyph.Box,
        "Accent color" to Glyph.Drop, "Highlight style" to Glyph.Highlight, "Surface" to Glyph.Glass,
        "Share my look" to Glyph.Share, "Language" to Glyph.Globe, "Calendar" to Glyph.Calendar,
        "Reset look" to Glyph.Undo,
        "Top screen" to Glyph.TopScreen, "Bottom screen" to Glyph.BottomScreen, "Picture dimming" to Glyph.Dim,
        "Icon art" to Glyph.Shapes, "Tiles show" to Glyph.Tiles, "Drawings show" to Glyph.Cartridge, "Icon pack" to Glyph.Grid, "Fit other apps" to Glyph.Layers,
        "Animation style" to Glyph.Bounce, "Reduce motion" to Glyph.Snail, "Traveling highlight" to Glyph.HighlightMove,
        "Floating titles" to Glyph.FloatText, "Motion intensity" to Glyph.Gauge, "Swap animation" to Glyph.Flip,
        "Highlight thickness" to Glyph.Highlight, "Focus zoom" to Glyph.Zoom, "Card corners" to Glyph.Corners,
        "Dock icon shape" to Glyph.Shapes, "Dock icons" to Glyph.Dots9, "Folder logo size" to Glyph.TextSize, "Your screenshots" to Glyph.Image, "Wrap new games" to Glyph.Gift, "Unwrap all" to Glyph.GiftOpen,
        "Icon size" to Glyph.IconSize, "Scrolling" to Glyph.Scroll, "Icon names" to Glyph.Tag, "Folders open" to Glyph.FolderOpen,
        "Recently played strip" to Glyph.History, "Resume page" to Glyph.NowPlaying, "Orbit holds" to Glyph.Orbit,
        "Continue ribbon" to Glyph.Ribbon, "Spotlight rail" to Glyph.Rail, "Spotlight backdrop" to Glyph.Backdrop,
        "Spotlight motion" to Glyph.Motion, "Stage holds" to Glyph.Stage, "Stage cover size" to Glyph.Resize,
        "Stage backdrop" to Glyph.Backdrop, "Home rows" to Glyph.Rows, "System tiles" to Glyph.Tiles, "Open folders" to Glyph.FolderOpen,
        "Now playing" to Glyph.NowPlaying, "Clock" to Glyph.Clock, "Battery" to Glyph.Battery, "Stats and Quick buttons" to Glyph.Star, "Screensaver" to Glyph.Screensaver, "Screensaver style" to Glyph.Covers, "Screensaver starts" to Glyph.Clock, "Screensaver goes dark" to Glyph.Moon,
        "One row" to Glyph.Rows, "Chosen icon" to Glyph.Highlight, "Chosen icon size" to Glyph.Resize, "Icons beside it" to Glyph.Layers, "Row spacing" to Glyph.Spacing,
        "Row name" to Glyph.Text, "Row facts" to Glyph.Tag, "Name position" to Glyph.Layers, "Above the icons" to Glyph.DockTop, "Below the icons" to Glyph.Covers, "Row covers" to Glyph.CardShape, "Art behind the row" to Glyph.Image,
        "Color on the grid's screen" to Glyph.TopScreen, "Color on the other screen" to Glyph.BottomScreen, "Beside one row" to Glyph.BottomDetails,
        "Icon roundness" to Glyph.Corners, "Icon frame" to Glyph.Highlight, "Space between icons" to Glyph.Spacing,
        "Hero split" to Glyph.Split, "Animated icons" to Glyph.AnimIcon, "Continue card" to Glyph.WideCard, "Flip through recent games" to Glyph.CardFlip,
        "Games view" to Glyph.Views, "Systems open on" to Glyph.Home, "Continue row" to Glyph.History, "Grid size" to Glyph.Grid, "Card shape" to Glyph.CardShape, "Keep cover proportions" to Glyph.Image, "Shelf look" to Glyph.Shelf,
        "Game titles" to Glyph.Text, "Weekly picks" to Glyph.Star, "Play next layout" to Glyph.Covers, "Reset suggestions" to Glyph.Undo,
        "Apps dock" to Glyph.Dock, "Choose dock apps" to Glyph.Checklist, "Dock style" to Glyph.Roller, "Dock on top" to Glyph.DockTop, "System bar" to Glyph.Sparkle, "Bar style" to Glyph.BarEdge, "Bar buttons" to Glyph.Drop, "Bar icons" to Glyph.Checklist,
        "Zoom hint" to Glyph.Zoom, "Game counts" to Glyph.Dots9, "X and Y buttons" to Glyph.Buttons,
        "Auto-hide dock" to Glyph.EyeOff, "Customize widgets" to Glyph.Widgets, "Widgets on the home screen" to Glyph.Home,
        "Widgets on the grid" to Glyph.Grid, "Move the widget row onto the grid" to Glyph.Move,
        // Two screens
        "Single screen" to Glyph.OneScreen, "Swap screens" to Glyph.Swap, "Apps open on" to Glyph.OpenOn,
        "Hold Back to move" to Glyph.HoldButton, "Auto-rotate" to Glyph.Rotate, "Screen brightness" to Glyph.Dim, "Brightness step" to Glyph.Sliders, "Other screen" to Glyph.BottomDetails,
        "Style" to Glyph.BottomDetails, "Bottom screen when idle" to Glyph.BottomWidgets, "Bottom screen while playing" to Glyph.BottomOff, "In game" to Glyph.GamepadSpark,
        "Off after" to Glyph.Timer, "Clip length" to Glyph.Timer, "Voice in clips" to Glyph.Mic, "Companion apps" to Glyph.Grid, "Capture notice" to Glyph.Image,
        "Video snaps" to Glyph.Video, "Moving art" to Glyph.Pan, "Logo size" to Glyph.TextSize, "Name card" to Glyph.WideCard,
        // Sound & music
        "Theme pack music" to Glyph.Cassette, "Theme pack sounds" to Glyph.Box,
        "UI sounds" to Glyph.Bell, "Custom sounds" to Glyph.Waveform, "Sound volume" to Glyph.Volume, "Pip's voice" to Glyph.Bubble,
        "Music" to Glyph.Music, "Music volume" to Glyph.Headphones, "Shuffle my music" to Glyph.Shuffle, "Music for each place" to Glyph.Pin, "Next song" to Glyph.Skip,
        "Game soundbites" to Glyph.Play, "Soundbite volume" to Glyph.Speaker,
        // Controls
        "Button prompts" to Glyph.Buttons, "Button hints" to Glyph.TopScreen, "Hint style" to Glyph.Menu, "Swap A and B" to Glyph.SwapAB, "Swap X and Y" to Glyph.SwapXY, "X button" to Glyph.XButton,
        "Rebind buttons" to Glyph.Rebind, "Feel each move" to Glyph.Vibrate,
        "Controller in games" to Glyph.Plug, "Always use a connected pad" to Glyph.Link,
        "Controller Home button" to Glyph.HomeButton, "Hold the Home button" to Glyph.HoldButton,
        "Trackpad sensitivity" to Glyph.Trackpad, "Default layout" to Glyph.Keyboard, "Key sounds" to Glyph.Volume, "Key haptics" to Glyph.Vibrate,
        // Library & art
        // PC games (PcGamesSettings.kt)
        "Open the Shop" to Glyph.Shop, "Connect your PC" to Glyph.Link, "Connect again" to Glyph.Swap, "Your PC" to Glyph.Monitor,
        "PC games in the library" to Glyph.Cloud, "Find covers" to Glyph.Image, "Save games to" to Glyph.FileIn, "Saves on your PC" to Glyph.Save, "Disconnect your PC" to Glyph.Unlink,
        "Game folders" to Glyph.Folder, "Rescan games" to Glyph.Refresh, "Watch game folders" to Glyph.Eye,
        "Systems and emulators" to Glyph.Handheld, "Get emulators" to Glyph.Plus, "Emulators from ES-DE" to Glyph.FileIn, "Pictures from ES-DE" to Glyph.Image, "Videos from ES-DE" to Glyph.Film, "Details from ES-DE" to Glyph.Text,
        "Art from Cocoon" to Glyph.Layers, "Details from Cocoon" to Glyph.Info, "Read ES-DE again" to Glyph.Refresh, "Android apps" to Glyph.Robot, "Scrape library" to Glyph.FetchArt,
        "Set up sources" to Glyph.Sources, "Pictures from games" to Glyph.Image, "Save art to" to Glyph.Drive, "Move downloaded art" to Glyph.Swap, "Clear downloaded media" to Glyph.Trash,
        "Account" to Glyph.Trophy, "Show achievements" to Glyph.Medal, "Look up games again" to Glyph.Search,
        "RetroAchievements/Sign out" to Glyph.SignOut,
        "Steam Web API key" to Glyph.Key, "Steam account" to Glyph.Person, "Look up achievements" to Glyph.Refresh,
        "Steam/Sign out" to Glyph.Unlink,
        "Discord status" to Glyph.Presence, "Disconnect Discord" to Glyph.Unplug,
        "Sort games by" to Glyph.Sort, "Favorites first" to Glyph.Heart, "Ignore The and A" to Glyph.Strike, "Make playlists" to Glyph.Disc,
        "DroidDeck library" to Glyph.Refresh, "Show DroidDeck games" to Glyph.Eye,
        "GameNative library" to Glyph.Refresh, "Show GameNative games" to Glyph.Eye,
        // Play & system
        "Device access" to Glyph.Resume, "Close previous game" to Glyph.CloseWindow, "Ask before closing a game" to Glyph.AskBubble,
        "Immersion mode" to Glyph.Fullscreen, "Launch animation" to Glyph.Rocket, "Use Tandem as the Home screen" to Glyph.Home,
        "Performance mode" to Glyph.Bolt, "Fan mode" to Glyph.Fan, "Refresh rate" to Glyph.Hz, "Performance profiles" to Glyph.Sliders,
        "Pause games in sleep" to Glyph.Moon,
        "Menu look" to Glyph.Views, "Menu colors" to Glyph.Drop, "Pip in the menu" to Glyph.Pip, "Menu rows" to Glyph.Checklist,
        "Monitor panel" to Glyph.Monitor, "Open the Monitor with" to Glyph.HomeButton, "Monitor screen" to Glyph.OpenOn, "Monitor button" to Glyph.Buttons, "Monitor gesture" to Glyph.HoldButton,
        "Monitor panel settings" to Glyph.HomeButton, "Middle button opens" to Glyph.Layers, "Menu over the game" to Glyph.Menu, "Menu button" to Glyph.Gamepad, "Menu gesture" to Glyph.Bounce, "Also when Tandem isn't Home" to Glyph.Lock, "Switch off AYN's panel" to Glyph.EyeOff, "Restore AYN's panel" to Glyph.Restore, "Frame rate while playing" to Glyph.Resize, "Frame-time graph" to Glyph.Chart, "GPU card" to Glyph.Gauge,
        "CPU card" to Glyph.Bolt, "Heat card" to Glyph.Fan, "Power card" to Glyph.Battery, "Memory card" to Glyph.Memory, "Monitor's own cost" to Glyph.Bug,
        "Private mode" to Glyph.Shield, "Show hidden games" to Glyph.Eye, "Offline for hidden games" to Glyph.WifiOff, "Private mode PIN" to Glyph.Lock,
        "Back up" to Glyph.Save, "Restore" to Glyph.Restore, "Import my Cocoon setup" to Glyph.Download, "Undo Cocoon import" to Glyph.Undo,
        "Import details" to Glyph.FileIn, "Export play stats" to Glyph.Export,
        "Updates" to Glyph.Update, "About Tandem" to Glyph.Info, "What's new" to Glyph.Gift, "Show what's new" to Glyph.Megaphone,
        "Check automatically" to Glyph.Refresh, "Send a bug report" to Glyph.Bug, "Run setup again" to Glyph.Restore,
        "Frame timing overlay" to Glyph.Chart, "Tour every theme" to Glyph.Theme, "Handbook" to Glyph.Handbook,
        "Bump" to Glyph.Bump, "Bump while playing" to Glyph.GamepadSpark, "Edit Me" to Glyph.FacePencil, "What others see" to Glyph.CardEye,
        "Open the Plaza" to Glyph.Fountain, "Blocked people" to Glyph.PersonOff, "Clear Plaza" to Glyph.Trash, "Bump ID" to Glyph.Fingerprint,
    )

    /** The glyph row [label] of group [section] shows on its page; null for rows the plan doesn't know (a controller). */
    fun glyph(section: String, label: String): Glyph? = glyphs[rowKey(section, label)] ?: glyphs[label]
}

/** Words people search for that a row's label doesn't contain (rows can also list their own `keywords`). */
private val Synonyms = mapOf(
    "Accent color" to "color tint hue highlight",
    "Highlight style" to "focus selection glow outline cursor thickness zoom",
    "Surface" to "glass frosted material cards corners",
    "Top screen" to "wallpaper background folder picture photo video gif own",
    "Bottom screen" to "wallpaper background picture photo video gif own",
    "Icon art" to "system icons consoles drawn style pack art set real logos fetch",
    "Icon pack" to "app icons android launcher nova adw arcticons appfilter theme",
    "Animation style" to "bouncy smooth speed",
    "Reduce motion" to "animations still battery",
    "Stats and Quick buttons" to "top bar pills shortcuts statistics quick",
    "Icon size" to "bigger smaller zoom columns across",
    "Grid size" to "bigger smaller cards columns",
    "Games view" to "list grid coverflow",
    "Systems open on" to "console world tab recent all games start first",
    "Continue row" to "console continue recent row last played games count limit",
    "Card shape" to "box art portrait square circle",
    "Keep cover proportions" to "box art whole fit crop cut aspect ratio stretch 4x5",
    "Shelf look" to "bookcase wood matte open spines shelves wallpaper",
    "Swap screens" to "bottom touch library details flip",
    "Swap animation" to "flip scatter push depth fade instant transition",
    "Screen brightness" to "bright dim dark light backlight both together upper lower top bottom",
    "Brightness step" to "bright dim percent buttons press amount 5 10",
    "Auto-rotate" to "rotation orientation portrait landscape sideways tilt",
    "Style" to "bottom screen details art clock",
    "Video snaps" to "preview game videos playback play stop turn off disable battery fast balanced saver delay",
    "Performance mode" to "keep", "Fan mode" to "keep", "Refresh rate" to "keep hz fps",
    "Moving art" to "ken burns pan zoom",
    "Feel each move" to "vibration vibrate rumble haptic buzz",
    "Game soundbites" to "soundbite delay preview clip",
    "UI sounds" to "clicks beeps sfx effects mute sound pack recorded cocoon",
    "Music" to "soundtrack bgm mute quiet background music from folder songs built-in cloud lamp shore plaza terrace calm ambient grooves",
    "Button prompts" to "xbox playstation nintendo glyphs",
    "Button hints" to "top bottom screen hide off corner x y",
    "Hint style" to "icons words pictures labels symbols",
    "Swap A and B" to "nintendo confirm cancel back",
    "Swap X and Y" to "search options",
    "Rebind buttons" to "remap controller mapping chord hold bind shortcut",
    "X button" to "swap search screens",
    "Clock" to "time 24 hour",
    "Battery" to "percentage percent charge charging power icon",
)

/** The words people type for these rows, in the language in use: not in their names. */
private val Everyday: Map<String, Int> = mapOf(
    "Device access" to R.string.settings_words_access,
    "Updates" to R.string.settings_words_updates, "About Tandem" to R.string.settings_words_updates,
    "Account" to R.string.settings_words_achievements, "Show achievements" to R.string.settings_words_achievements,
    "Music" to R.string.settings_words_music, "Battery" to R.string.settings_words_battery,
    "Launch animation" to R.string.settings_words_loading,
    "Bottom screen while playing" to R.string.settings_words_screen_off, "Off after" to R.string.settings_words_screen_off,
)

/** This row as its page needs it, where the feature that builds it can't know: what holds it back, what else it sets off. */
private fun SettingRow.tuned(): SettingRow = when (en) {
    // Reduce motion stops both, whatever they say.
    "Moving art", "Launch animation" -> if (Store.settings.reduceMotion) copy(help = Tx.s(R.string.settings_needs_motion, Tx.s(R.string.look_reduce_motion))) else this
    // Android's own switch follows at once, not at the next start.
    "Auto-rotate" -> {
        val press = onClick
        copy(onClick = { press(); SystemControls.followRotation() })
    }
    else -> this
}

/** The rows of every feature, taken out one by one as pages pick them. */
private class RowPool(sections: List<SettingSection>) {
    private val rows = LinkedHashMap<String, Pair<String, SettingRow>>()

    init {
        for (s in sections) for (r in s.rows) {
            val extra = listOfNotNull(Synonyms[r.en], Everyday[r.en]?.let { Tx.s(it) }).joinToString(" ").ifEmpty { null }
            rows.putIfAbsent(rowKey(s.en, r.en), s.title to if (extra == null) r else r.copy(keywords = "${r.keywords} $extra"))
        }
    }

    fun take(pick: SettingsPlan.Pick): SettingRow? = rows.remove(rowKey(pick.section, pick.label))?.second?.let { glyphed(pick.section, it) }

    /** The row [pick] names, left where it is: a part of the Studio shows a few rows that live on a Settings page too. */
    fun peek(pick: SettingsPlan.Pick): SettingRow? = rows[rowKey(pick.section, pick.label)]?.second?.let { glyphed(pick.section, it) }

    /** Every row of group [section], in order (for groups whose rows change, like connected controllers). */
    fun takeAll(section: String): List<SettingRow> {
        val prefix = rowKey(section, "")
        val keys = rows.keys.filter { it.startsWith(prefix) }
        return keys.mapNotNull { rows.remove(it)?.second?.let { r -> glyphed(section, r) } }
    }

    /** [row] with the glyph the plan gives it on its page ([SettingsPlan.glyphs]). */
    private fun glyphed(section: String, row: SettingRow): SettingRow =
        (SettingsPlan.glyph(section, row.en)?.takeIf { it != row.icon }?.let { row.copy(icon = it) } ?: row).tuned().pictured()

    /** Rows nobody picked: a feature added one and the plan doesn't know it yet. */
    fun leftovers(): List<SettingRow> = rows.values.map { it.second }
}

/** The Buttons group's aside: what opens the game switcher and the quick settings, as they are bound right now. */
private fun buttonsNote(style: String): String {
    val map = ControllerStore.live
    fun of(c: Command) = map[c]?.let { Prompts.bindingText(it, style) } ?: Tx.s(R.string.settings_buttons_none)
    return Tx.s(R.string.settings_buttons_note, of(Command.Switcher), of(Command.QuickPanel))
}

/**
 * The icon grid's Resume page, as one row: whether a game still running gets the page left of the grid
 * (`Look.nowPlaying`, Now playing on the other layouts), and whether coming back to Tandem lands on it
 * (`ExtrasSettings.resumeLanding`, which only means something while the page is there).
 */
@Composable
private fun resumePageRow(): SettingRow {
    val shown = Store.settings.look.nowPlaying
    val lands = io.github.zahakj.tandem.data.ExtrasStore.settings.resumeLanding
    val options = listOf("off" to Tx.s(R.string.common_off), "on" to Tx.s(R.string.common_on), "land" to Tx.s(R.string.settings_resume_page_land))
    val now = if (!shown) "off" else if (lands) "land" else "on"
    return choice(
        Tx.s(R.string.settings_resume_page), Glyph.Play, Palette.Mint, Tx.s(R.string.settings_resume_page_help),
        options, now,
        look = { v -> ContinueCardScene(v != "off", lands = v == "land") },
        en = "Resume page",
    ) { v ->
        updateLook { it.copy(nowPlaying = v != "off") }
        if (v != "off") io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(resumeLanding = v == "land") }
    }.copy(keywords = "now playing running game resume home button landing")
}

/** The icon grid's wide first card when no game runs: the last games played, L2 / R2 stepping through them. */
@Composable
private fun continueCardRow(): SettingRow = toggle(
    Tx.s(R.string.settings_continue_card), Glyph.Play, Palette.Mint, Tx.s(R.string.settings_continue_card_help),
    io.github.zahakj.tandem.data.ExtrasStore.settings.continueCard,
    look = { on -> ContinueCardScene(on) },
    en = "Continue card",
) { on -> io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(continueCard = on) } }
    .copy(keywords = "continue card recent recently played last played resume wide first tile l2 r2")

/**
 * Whether L2 / R2 flip that card through the recent games (`ExtrasSettings.continueFlip`). Off, it shows only the last
 * game played and L2 / R2 keep their home meaning there: the Recently played strip, the side panel.
 */
@Composable
private fun continueFlipRow(): SettingRow = toggle(
    Tx.s(R.string.settings_continue_flip), Glyph.CardFlip, Palette.Mint, Tx.s(R.string.settings_continue_flip_help),
    io.github.zahakj.tandem.data.ExtrasStore.settings.continueFlip,
    en = "Flip through recent games",
) { on -> io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(continueFlip = on) } }
    .copy(keywords = "continue card last played hero flip step through recent games deck dots l2 r2 shoulder triggers")

/** What a subpage's row on its page says it holds, in a few words. */
private fun subSummary(id: String, rows: List<SettingRow>): String {
    fun row(en: String) = rows.firstOrNull { it.en == en }
    fun value(en: String) = row(en)?.shownValue
    return when (id) {
        // "0" is the Auto option, whatever it reads in the language.
        "screens/companion" -> value("Companion apps")
        "screens/art" -> value("Video snaps")?.let { Tx.s(R.string.settings_sub_art_videos, it) }
        "controls/middle" -> value("Monitor panel")
        "controls/pads" -> rows.count { it.en !in PadsNotPads }.let { if (it == 0) Tx.s(R.string.settings_sub_pads_none) else Tx.p(R.plurals.settings_sub_pads_connected, it) }
        "controls/deck" -> value("Default layout")
        "library/accounts" -> listOfNotNull(
            "RA ✓".takeIf { HomeStore.ra.user.isNotBlank() && HomeStore.ra.key.isNotBlank() },
            "Steam ✓".takeIf { io.github.zahakj.tandem.data.SteamStore.account.signedIn },
            "Discord ✓".takeIf { DiscordPresence.available && DiscordPresence.linked },
        ).joinParts().ifEmpty { Tx.s(R.string.settings_sub_accounts_none) }
        "library/pc" -> pcGamesSummary()
        "play/saver" -> value("Screensaver style") ?: Tx.s(R.string.common_off)
        "library/droiddeck" -> row("DroidDeck library")?.value
        "library/esde" -> rows.count { it.toggle == true }.let { n -> if (n == 0) Tx.s(R.string.common_off) else Tx.s(R.string.settings_sub_esde_on, n, rows.count { it.toggle != null }) }
        "library/gamenative" -> row("GameNative library")?.value
        "play/privacy" -> Tx.s(if (HomeStore.settings.privateMode) R.string.settings_sub_privacy_on else R.string.settings_sub_privacy_off)
        "play/data" -> Tx.s(R.string.settings_sub_data_summary)
        "play/dev" -> Tx.p(R.plurals.settings_sub_dev_tools, rows.size)
        else -> null
    } ?: rows.firstOrNull()?.shownValue.orEmpty()
}

/**
 * The catalog the first Settings screen built last ([SettingsScreen] stays composed, hidden, while a page is open, and
 * builds it anyway for its tiles): a page and search take it from there instead of composing every feature's rows again
 * in the frame that opens them (about half of opening a page). Null while that screen isn't composed.
 */
object SharedCatalog {
    var latest by androidx.compose.runtime.mutableStateOf<List<SettingsCategory>?>(null)
        internal set
}

/**
 * The Studio's rows as the catalog built them last: by part ([StudioPlan.spots]' ids), then its Fine-tune and Share
 * tabs ([StudioPlan.TUNE], [StudioPlan.SHARE]). Rows the home's layout doesn't use are left out.
 */
object StudioCatalog {
    var parts by androidx.compose.runtime.mutableStateOf<Map<String, List<SettingRow>>>(emptyMap())
        internal set
}

/**
 * Builds the catalog for [SharedCatalog] in a scope of its own, so it is built again only when something it reads
 * changes: [SettingsScreen] recomposing for its own reasons (its focus, a page opening over it) then hands the open page
 * the same catalog, and the page doesn't recompose. Written while composing, before the screen reads it.
 *
 * It takes about 30 ms and is composed while Settings is closed too. So the one change that comes in the middle of a movement,
 * the grid's zoom, reaches it only at rest ([RestedLook]). The rows themselves are never left out for it: they would forget
 * what they loaded, load it again once back, and by that ask for the next build, for as long as the device lies there.
 */
@Composable
fun CatalogSource() {
    SharedCatalog.latest = settingsCatalog()
    androidx.compose.runtime.LaunchedEffect(Unit) { RestedLook.follow() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { SharedCatalog.latest = null; RestedLook.live() } }
}

/**
 * The look for what closed Settings keeps composed: every change at once, except how many icons the grid shows, which follows
 * when nobody has pressed anything for a moment, or as soon as Settings (or the search) opens.
 */
internal object RestedLook {
    /** [shown]: the rows the grid shows where they are left to it (rows 0). They change as it is zoomed too. */
    private data class Zoom(val rows: Int, val shown: Int, val below: Int, val across: Int)
    private fun zoomOf(l: io.github.zahakj.tandem.data.Look) = Zoom(l.gridRows, if (l.gridRows > 0) 0 else GridScale.shown, l.gridRowsBelow, l.gridAcross)
    /** Null: nothing rests, the look as it is (Settings isn't composed, as while the Studio is open). */
    private var rested by androidx.compose.runtime.mutableStateOf<Zoom?>(null)

    private val state = androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) {
        val now = Store.allSettings.look
        val z = rested
        if (z == null || wanted()) now else now.copy(gridRows = z.rows, gridRowsBelow = z.below, gridAcross = z.across)
    }
    val look: io.github.zahakj.tandem.data.Look get() = state.value

    private val shown = androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) {
        val z = rested
        if (z == null || z.rows > 0 || wanted()) GridScale.shown else z.shown
    }

    /** [look] with the rows there are where they are left to the grid, for the scale to say where it stands. */
    fun counted(look: io.github.zahakj.tandem.data.Look): io.github.zahakj.tandem.data.Look =
        if (look.gridRows > 0 || GridScale.vertical(look) || IconGrid.onBottom) look else look.copy(gridRows = shown.value)

    suspend fun follow() = androidx.compose.runtime.snapshotFlow { zoomOf(Store.allSettings.look) }.collectLatest { z ->
        if (rested != null) do kotlinx.coroutines.delay(REST_MS) while (android.os.SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last < REST_MS)
        rested = z
    }

    fun live() { rested = null }

    private const val REST_MS = 1500L
}

/** Whether something on a screen shows the catalog: Settings, one of its pages, or the search over them. */
private fun wanted(): Boolean = Nav.route is Route.SettingsPage || Nav.route == Route.Settings || SettingsSearch.open

/** [settingsCatalog], from the first Settings screen when it is composed ([SharedCatalog]). */
@Composable
fun sharedSettingsCatalog(): List<SettingsCategory> = SharedCatalog.latest ?: settingsCatalog()

/**
 * Every Settings page, with live values: the six, then their subpages; the Studio's parts go to [StudioCatalog]. Composes every feature's rows (they are
 * cheap: values and lambdas), so the first screen can summarise each page and search can find any row.
 */
@Composable
fun settingsCatalog(): List<SettingsCategory> {
    val ctx = LocalContext.current
    val onRescan = remember(ctx) { { LibraryScan.rescan(ctx) } }
    val pool = RowPool(
        appearanceSections() + listOf(
            librarySettings(onRescan), droidDeckSettings(onRescan), gameNativeSettings(onRescan), gameFoldersSettings(), pcGamesSettings(), systemsSettings(), takingSettings(), scrapingSettings(), homeSettings(), flairSettings(), orbitSettings(), spotlightHomeSettings(), stageSettings(), widgetsSettings(),
            achievementsSettings(), steamSettings(), discordSettings(), dataSettings(), aboutSettings(), cocoonSetupSettings(), developerSettings(),
            performanceSettings(), aynRamSettings(), monitorSettings(), menuLookSettings(), screenOffSettings(), deckSettings(), weekSettings(), passSettings(),
            SettingSection("Extras", listOf(resumePageRow(), continueCardRow(), continueFlipRow())), // tx-ok: a plan key, never shown (the plan places the row)
            languageSettings(), studioSettings(),
        ) + controllerSettings(),
    )
    val look = Store.settings.look
    val settings = Store.settings
    val bindings = ControllerStore.live
    SettingsPlan.dropped.forEach { pool.take(it) }

    val homeKind = SettingsPlan.homeKind(look.homeLayout)
    // The Studio's parts first: the rows it only shows too (they stay on their Settings page) are read before a page
    // takes them, the rows that are its own are taken.
    val studio = LinkedHashMap<String, List<SettingRow>>()
    for (spot in StudioPlan.spots) {
        studio[spot.id] = spot.picks.mapNotNull { pk ->
            val row = if (pk in spot.mirrors) pool.peek(pk) else pool.take(pk)
            row?.takeIf { SettingsPlan.shows(pk.layout, homeKind) }
        }
    }
    studio[StudioPlan.TUNE] = StudioPlan.tune.mapNotNull { en -> studio.values.firstNotNullOfOrNull { rows -> rows.firstOrNull { it.en == en } } }
    studio[StudioPlan.SHARE] = StudioPlan.share.mapNotNull { pool.take(it) }
    StudioCatalog.parts = studio

    val oneScreen = ScreenRoles.oneScreen
    val built = HashMap<String, List<SettingSection>>()
    // A subpage is built where its page links to it (its row shows what it holds), so its rows are taken first.
    fun page(id: String): List<SettingSection> = built[id] ?: SettingsPlan.pages.getValue(id).map { g ->
        val main = g.main.flatMap { pk ->
            val shown = SettingsPlan.shows(pk.layout, homeKind) && SettingsPlan.offered(pk.label, oneScreen, ScreenRoles.gamesHaveSecond, SystemPrefs.data.singleScreen)
            // A row for another layout, or for a screen not in use, is taken out unshown, so it never counts as forgotten.
            when {
                pk.section == SettingsPlan.LINK -> listOfNotNull(subRow(pk.label, page(pk.label))?.takeIf { shown })
                pk.label == SettingsPlan.ALL -> pool.takeAll(pk.section).takeIf { shown }.orEmpty()
                else -> listOfNotNull(pool.take(pk)?.takeIf { shown })
            }
        }
        val note = if (g.title == "Buttons") buttonsNote(look.prompts)
            // With no controller there is nothing to turn on.
            else if (g.title == ControllersGroup && io.github.zahakj.tandem.Gamepads.version.let { io.github.zahakj.tandem.Gamepads.run { connected() + swappedOwn() }.isEmpty() }) null
            else g.note?.let { Tx.s(it) }
        // With one screen, its art is all that is left of the other screen's group.
        SettingSection(Tx.s(if (!oneScreen) g.name else when (g.title) { "Other screen" -> R.string.settings_group_art_video; "Screens" -> R.string.settings_page_screens_one; else -> g.name }), main, note = note, en = g.title)
    }.also { built[id] = it }
    // The theme pack's own music and sounds lead the Sound page, when the theme has any.
    val soundPage = listOf(
        SettingSection(Tx.s(R.string.settings_group_theme_pack), pool.takeAll("Theme pack"), note = ThemePacks.byId(look.theme)?.name, en = "Theme pack"),
    ) + page("sound")
    val pages = SettingsPlan.pages.keys.associateWith { if (it == "sound") soundPage else page(it) }.toMutableMap()
    // A row the plan doesn't know yet still shows, so nothing is ever out of reach; a debug build says so.
    val left = pool.leftovers()
    if (left.isNotEmpty()) {
        android.util.Log.w("Tandem", "Settings rows not placed: " + left.joinToString { it.label })
        val debug = io.github.zahakj.tandem.BuildConfig.DEBUG
        pages["tandem"] = pages.getValue("tandem") +
            SettingSection(Tx.s(if (debug) R.string.settings_group_not_placed else R.string.settings_group_other), left, en = if (debug) "Not placed" else "Other")
    }

    val shizuku = remember(ShizukuWatch.version) { Shell.ready() }
    // derivedStateOf: details changing (a scrape, a favourite) only recomposes Settings when the count changes.
    val games by remember { androidx.compose.runtime.derivedStateOf { io.github.zahakj.tandem.Collections.visibleGames().size } }
    val systems = Libraries.all.orEmpty().count { it.games.isNotEmpty() }

    // A page tile's summary is a few parts joined with " · " (PartsText draws them so), each part a whole phrase.
    fun parts(vararg p: String?) = p.filterNotNull().joinParts()
    fun tile(id: String, icon: Glyph, color: Color, @StringRes blurb: Int, summary: String) =
        SettingsCategory(id, SettingsCategories.title(id), icon, color, Tx.s(blurb), summary, pages.getValue(id), en = SettingsCategories.titleEn(id))
    val top = listOf(
        tile(
            "screens", Glyph.Screens, Palette.Sky, ScreenRoles.words(R.string.settings_page_screens_blurb, R.string.settings_page_screens_one_blurb),
            when {
                !ScreenRoles.hasBottom -> ""
                SystemPrefs.data.singleScreen -> Tx.s(R.string.settings_page_screens_single)
                ScreenRoles.swapped -> Tx.s(R.string.settings_page_screens_swapped)
                else -> Tx.s(
                    R.string.settings_page_screens_details,
                    BottomModes.firstOrNull { it.first == settings.bottomMode }?.second ?: Tx.s(R.string.settings_page_screens_details_mode),
                )
            },
        ),
        SettingsCategory(
            "sound", SettingsCategories.title("sound"), Glyph.Music, Palette.Peach, Tx.s(R.string.settings_page_sound_blurb),
            // Pack names (a theme pack's, or a sound pack's) are long and the side panel shows them in full: the tile
            // stays quiet and only says so when sounds are off.
            if (look.sounds) "" else Tx.s(R.string.settings_page_sound_sounds_off),
            soundPage, en = SettingsCategories.titleEn("sound"),
        ),
        tile(
            "controls", Glyph.Gamepad, Palette.Lavender, R.string.settings_page_controls_blurb,
            parts(
                Tx.s(R.string.settings_page_controls_prompts, Prompts.label(look.prompts)),
                Tx.s(R.string.settings_page_controls_swapped).takeIf { Bindings.swapped(bindings, Command.Open, Command.Back) },
                Bindings.changed(bindings).takeIf { it > 0 }?.let { Tx.p(R.plurals.settings_page_controls_rebound, it) },
            ),
        ),
        tile(
            "library", Glyph.Cartridge, Palette.Mint,
            R.string.settings_page_library_blurb,
            parts(
                if (games == 0) Tx.s(R.string.settings_page_library_no_games) else Tx.p(R.plurals.settings_page_library_games, games),
                if (games == 0) null else Tx.p(R.plurals.settings_page_library_systems, systems),
            ),
        ),
        tile(
            "play", Glyph.PlayCircle, Palette.Mint, R.string.settings_page_playing_blurb,
            Tx.s(if (shizuku) R.string.settings_page_play_resume_ready else R.string.settings_page_play_resume_shizuku),
        ),
        tile(
            "tandem", Glyph.Pip, Palette.Lavender, R.string.settings_page_tandem_blurb,
            Tx.s(R.string.settings_about_version, io.github.zahakj.tandem.BuildConfig.VERSION_NAME),
        ),
    )
    val byId = top.associateBy { it.id }
    return top + SettingsPlan.subs.map { s ->
        val parent = byId.getValue(s.parent)
        val sections = pages.getValue(s.id)
        SettingsCategory(
            s.id, SettingsCategories.title(s.id), s.icon, parent.color, SettingsCategories.help(s.id), subSummary(s.id, sections.flatMap { it.rows }), sections,
            parent = s.parent, en = s.title,
        )
    }
}

/** The row on a page that opens subpage [id], or none while the subpage has nothing to show (another layout's). */
private fun subRow(id: String, sections: List<SettingSection>): SettingRow? {
    val sub = SettingsPlan.sub(id) ?: return null
    val rows = sections.flatMap { it.rows }
    val first = rows.firstOrNull() ?: return null
    return SettingRow(
        SettingsCategories.title(id), subSummary(id, rows), first.color, sub.icon, SettingsCategories.help(id), opens = true, en = sub.title,
        inside = { rows.map { it.label to it.shownValue } },
    ) {
        Nav.go(SettingsCategories.route(id))
    }
}

/** The rows on Connected controllers that aren't a controller. */
private val PadsNotPads = setOf("No other controllers", "Controller Home button", "Hold the Home button")
