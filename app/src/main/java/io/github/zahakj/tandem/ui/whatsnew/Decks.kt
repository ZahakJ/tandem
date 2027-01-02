package io.github.zahakj.tandem.ui.whatsnew

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.ui.Glyph

/*
 * The What's new decks: one per minor version (x.Y.0), one slide per feature. A slide is a picture first (a live piece
 * of Tandem drawn by its own composables with sample data, see Visuals09.kt), then a short title, a line or two, and a
 * short name for the dots and the other screen.
 *
 * ADDING A RELEASE: every minor version needs a deck. Write its slides (a visual each; strings in
 * strings_whatsnew.xml in all five languages) and add it to [Decks.all]. WhatsNewTest fails the build when
 * versionName is a new x.Y.0 without one, and a patch (x.Y.z) shows its minor's deck. docs/RELEASING.md.
 */

/** A slide's colour, looked up in the live theme when drawn (Palette.Peach…), so the registry stays plain data. */
enum class Tint { Peach, Mint, Lavender, Sky, Butter }

/**
 * One feature: [title] and [body] on the top screen beside its [visual], [short] on the dots and the other screen,
 * [glyph] and [tint] for its chip, [mood] Pip's face while it shows (0 happy, 1 excited). [ask]: a last slide that asks
 * something: A says yes, B is Not now.
 */
class Slide(
    val id: String,
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val short: Int,
    val glyph: Glyph,
    val tint: Tint,
    val mood: Int,
    val ask: Ask? = null,
    val visual: @Composable () -> Unit,
)

/** What a slide's button says and does; the deck is closed first. */
class Ask(@StringRes val yes: Int, val take: (android.content.Context) -> Unit)

/** A minor version's deck: its [version] ("0.9.0"), a [tagline] under the version, and its slides. */
class Deck(val version: String, @StringRes val tagline: Int, val slides: List<Slide>)

object Decks {
    /** Every deck, oldest first. A new minor version adds its own at the end. */
    val all: List<Deck> by lazy { listOf(deck090, deck0100, deck0110, deck0120, deck0130, deck0140, deck0150, deck0160, deck0170, deck0180, deck0190, deck0200) }

    val versions: List<String> get() = all.map { it.version }

    fun of(version: String): Deck? = all.firstOrNull { it.version == version }
}

/**
 * After whatever deck comes next, once, for somebody who uses Shizuku on a handheld with its own access (WhatsNew.offer).
 * Its button only opens the question that says what it allows.
 */
internal val accessSlide = Slide(
    "access", R.string.settings_access_offer_title, R.string.settings_access_offer_body, R.string.settings_access, Glyph.Key, Tint.Mint, 0,
    Ask(R.string.settings_access_offer_yes) { io.github.zahakj.tandem.ui.askHandheld(it) },
) { AccessVisual() }

/** 0.9: the lift, the edit screen, try-on, Stage, gliding about, system art, more libraries, sharing and Thock. */
private val deck090 = Deck(
    "0.9.0", R.string.whatsnew_090_tagline,
    listOf(
        Slide("lift", R.string.whatsnew_090_lift_title, R.string.whatsnew_090_lift_body, R.string.whatsnew_090_lift_short, Glyph.Move, Tint.Peach, 1) { LiftVisual() },
        Slide("edit", R.string.whatsnew_090_edit_title, R.string.whatsnew_090_edit_body, R.string.whatsnew_090_edit_short, Glyph.Pencil, Tint.Lavender, 1) { EditVisual() },
        Slide("tryon", R.string.whatsnew_090_tryon_title, R.string.whatsnew_090_tryon_body, R.string.whatsnew_090_tryon_short, Glyph.Layers, Tint.Butter, 0) { TryOnVisual() },
        Slide("stage", R.string.whatsnew_090_stage_title, R.string.whatsnew_090_stage_body, R.string.whatsnew_090_stage_short, Glyph.Screens, Tint.Sky, 1) { StageVisual() },
        Slide("glide", R.string.whatsnew_090_glide_title, R.string.whatsnew_090_glide_body, R.string.whatsnew_090_glide_short, Glyph.Highlight, Tint.Mint, 0) { GlideVisual() },
        Slide("art", R.string.whatsnew_090_art_title, R.string.whatsnew_090_art_body, R.string.whatsnew_090_art_short, Glyph.Image, Tint.Peach, 1) { ArtVisual() },
        Slide("library", R.string.whatsnew_090_library_title, R.string.whatsnew_090_library_body, R.string.whatsnew_090_library_short, Glyph.Gamepad, Tint.Sky, 0) { LibraryVisual() },
        Slide("share", R.string.whatsnew_090_share_title, R.string.whatsnew_090_share_body, R.string.whatsnew_090_share_short, Glyph.Heart, Tint.Lavender, 1) { ShareVisual() },
    ),
)

/**
 * 0.10: This week, Surprise me's reel, multi-disc games, smarter sorting and rules, search filters, RetroAchievements
 * up close, the Settings home, and Plaza, the new soundtrack, last (an equaliser, notes and
 * Pip). Pictures in Visuals010.kt.
 */
private val deck0100 = Deck(
    "0.10.0", R.string.whatsnew_0100_tagline,
    listOf(
        Slide("week", R.string.whatsnew_0100_week_title, R.string.whatsnew_0100_week_body, R.string.whatsnew_0100_week_short, Glyph.Star, Tint.Butter, 1) { WeekVisual() },
        Slide("surprise", R.string.whatsnew_0100_surprise_title, R.string.whatsnew_0100_surprise_body, R.string.whatsnew_0100_surprise_short, Glyph.Sparkle, Tint.Peach, 1) { SurpriseVisual() },
        Slide("discs", R.string.whatsnew_0100_discs_title, R.string.whatsnew_0100_discs_body, R.string.whatsnew_0100_discs_short, Glyph.Layers, Tint.Sky, 0) { DiscsVisual() },
        Slide("smart", R.string.whatsnew_0100_smart_title, R.string.whatsnew_0100_smart_body, R.string.whatsnew_0100_smart_short, Glyph.Sort, Tint.Lavender, 0) { SmartVisual() },
        Slide("search", R.string.whatsnew_0100_search_title, R.string.whatsnew_0100_search_body, R.string.whatsnew_0100_search_short, Glyph.Search, Tint.Mint, 0) { SearchVisual() },
        Slide("ra", R.string.whatsnew_0100_ra_title, R.string.whatsnew_0100_ra_body, R.string.whatsnew_0100_ra_short, Glyph.Trophy, Tint.Butter, 1) { AchievementsVisual() },
        Slide("settings", R.string.whatsnew_0100_settings_title, R.string.whatsnew_0100_settings_body, R.string.whatsnew_0100_settings_short, Glyph.Grid, Tint.Peach, 0) { SettingsVisual() },
        Slide("music", R.string.whatsnew_0100_music_title, R.string.whatsnew_0100_music_body, R.string.whatsnew_0100_music_short, Glyph.Music, Tint.Lavender, 1) { MusicVisual() },
    ),
)

/**
 * 0.11: Bump, the Plaza, Me, three new grooves, a glyph for every setting, Switch saves that follow, and a steadier
 * highlight (the quieter fixes, grouped). Pictures in Visuals011.kt.
 */
private val deck0110 = Deck(
    "0.11.0", R.string.whatsnew_0110_tagline,
    listOf(
        Slide("pass", R.string.whatsnew_0110_pass_title, R.string.whatsnew_0110_pass_body, R.string.whatsnew_0110_pass_short, Glyph.Bump, Tint.Peach, 1) { PassVisual() },
        Slide("plaza", R.string.whatsnew_0110_plaza_title, R.string.whatsnew_0110_plaza_body, R.string.whatsnew_0110_plaza_short, Glyph.Fountain, Tint.Mint, 1) { PlazaVisual() },
        Slide("me", R.string.whatsnew_0110_me_title, R.string.whatsnew_0110_me_body, R.string.whatsnew_0110_me_short, Glyph.FacePencil, Tint.Butter, 1) { MeVisual() },
        Slide("grooves", R.string.whatsnew_0110_grooves_title, R.string.whatsnew_0110_grooves_body, R.string.whatsnew_0110_grooves_short, Glyph.Music, Tint.Lavender, 0) { GroovesVisual() },
        Slide("glyphs", R.string.whatsnew_0110_glyphs_title, R.string.whatsnew_0110_glyphs_body, R.string.whatsnew_0110_glyphs_short, Glyph.Shapes, Tint.Sky, 0) { GlyphsVisual() },
        Slide("switch", R.string.whatsnew_0110_switch_title, R.string.whatsnew_0110_switch_body, R.string.whatsnew_0110_switch_short, Glyph.Save, Tint.Peach, 0) { SwitchVisual() },
        Slide("steady", R.string.whatsnew_0110_steady_title, R.string.whatsnew_0110_steady_body, R.string.whatsnew_0110_steady_short, Glyph.Highlight, Tint.Mint, 0) { SteadyVisual() },
    ),
)

/**
 * 0.12: Tandem Monitor, the System app, Wi-Fi and Bluetooth at a glance, Find art, art keys in one press, and Switch
 * games kept as Peanuts packages, and the new icon, Pip up close. Pictures in Visuals012.kt.
 */
private val deck0120 = Deck(
    "0.12.0", R.string.whatsnew_0120_tagline,
    listOf(
        Slide("monitor", R.string.whatsnew_0120_monitor_title, R.string.whatsnew_0120_monitor_body, R.string.whatsnew_0120_monitor_short, Glyph.Gauge, Tint.Mint, 1) { MonitorVisual() },
        Slide("system", R.string.whatsnew_0120_system_title, R.string.whatsnew_0120_system_body, R.string.whatsnew_0120_system_short, Glyph.Memory, Tint.Lavender, 0) { SystemVisual() },
        Slide("radios", R.string.whatsnew_0120_radios_title, R.string.whatsnew_0120_radios_body, R.string.whatsnew_0120_radios_short, Glyph.Wifi, Tint.Sky, 1) { RadiosVisual() },
        Slide("findart", R.string.whatsnew_0120_findart_title, R.string.whatsnew_0120_findart_body, R.string.whatsnew_0120_findart_short, Glyph.FetchArt, Tint.Peach, 1) { FindArtVisual() },
        Slide("keys", R.string.whatsnew_0120_keys_title, R.string.whatsnew_0120_keys_body, R.string.whatsnew_0120_keys_short, Glyph.Key, Tint.Butter, 0) { KeysVisual() },
        Slide("switch", R.string.whatsnew_0120_switch_title, R.string.whatsnew_0120_switch_body, R.string.whatsnew_0120_switch_short, Glyph.Cartridge, Tint.Mint, 0) { SwitchPackagesVisual() },
        Slide("icon", R.string.whatsnew_0120_icon_title, R.string.whatsnew_0120_icon_body, R.string.whatsnew_0120_icon_short, Glyph.Sparkle, Tint.Lavender, 1) { IconVisual() },
    ),
)

/**
 * 0.13: one rule for every cover, Console redrawn, Carousel as a cinema, Library in place of List, Spotlight and Stage,
 * the Monitor on any button, and a calmer Monitor. Pictures in Visuals013.kt.
 */
private val deck0130 = Deck(
    "0.13.0", R.string.whatsnew_0130_tagline,
    listOf(
        Slide("covers", R.string.whatsnew_0130_covers_title, R.string.whatsnew_0130_covers_body, R.string.whatsnew_0130_covers_short, Glyph.Covers, Tint.Peach, 1) { CoversVisual() },
        Slide("console", R.string.whatsnew_0130_console_title, R.string.whatsnew_0130_console_body, R.string.whatsnew_0130_console_short, Glyph.Tiles, Tint.Lavender, 1) { ConsoleVisual() },
        Slide("carousel", R.string.whatsnew_0130_carousel_title, R.string.whatsnew_0130_carousel_body, R.string.whatsnew_0130_carousel_short, Glyph.Film, Tint.Sky, 1) { CarouselVisual() },
        Slide("library", R.string.whatsnew_0130_library_title, R.string.whatsnew_0130_library_body, R.string.whatsnew_0130_library_short, Glyph.Rows, Tint.Mint, 0) { LibraryListVisual() },
        Slide("spotlight", R.string.whatsnew_0130_spotlight_title, R.string.whatsnew_0130_spotlight_body, R.string.whatsnew_0130_spotlight_short, Glyph.Stage, Tint.Butter, 1) { SpotlightVisual() },
        Slide("shortcut", R.string.whatsnew_0130_shortcut_title, R.string.whatsnew_0130_shortcut_body, R.string.whatsnew_0130_shortcut_short, Glyph.HoldButton, Tint.Peach, 0) { ShortcutVisual() },
        Slide("calm", R.string.whatsnew_0130_calm_title, R.string.whatsnew_0130_calm_body, R.string.whatsnew_0130_calm_short, Glyph.Gauge, Tint.Mint, 0) { CalmVisual() },
    ),
)

/**
 * 0.14: the companion redrawn, the middle button and honest frames, the Handbook, Console greeting a running game,
 * long stories that scroll, one place for a game's art, and the PS4. Pictures in Visuals014.kt.
 */
private val deck0140 = Deck(
    "0.14.0", R.string.whatsnew_0140_tagline,
    listOf(
        Slide("companion", R.string.whatsnew_0140_companion_title, R.string.whatsnew_0140_companion_body, R.string.whatsnew_0140_companion_short, Glyph.Pip, Tint.Peach, 1) { CompanionVisual() },
        Slide("middle", R.string.whatsnew_0140_middle_title, R.string.whatsnew_0140_middle_body, R.string.whatsnew_0140_middle_short, Glyph.Swap, Tint.Mint, 1) { MiddleVisual() },
        Slide("handbook", R.string.whatsnew_0140_handbook_title, R.string.whatsnew_0140_handbook_body, R.string.whatsnew_0140_handbook_short, Glyph.Handbook, Tint.Lavender, 1) { HandbookVisual() },
        Slide("console", R.string.whatsnew_0140_console_title, R.string.whatsnew_0140_console_body, R.string.whatsnew_0140_console_short, Glyph.Resume, Tint.Sky, 0) { ConsoleRunningVisual() },
        Slide("story", R.string.whatsnew_0140_story_title, R.string.whatsnew_0140_story_body, R.string.whatsnew_0140_story_short, Glyph.Scroll, Tint.Butter, 0) { StoryVisual() },
        Slide("art", R.string.whatsnew_0140_art_title, R.string.whatsnew_0140_art_body, R.string.whatsnew_0140_art_short, Glyph.Screens, Tint.Peach, 0) { ScreenArtVisual() },
        Slide("ps4", R.string.whatsnew_0140_ps4_title, R.string.whatsnew_0140_ps4_body, R.string.whatsnew_0140_ps4_short, Glyph.Disc, Tint.Lavender, 1) { Ps4Visual() },
    ),
)

/**
 * 0.15: the Shop, saves that follow you, Make it yours, your own wallpapers, statuses and stars, true cartridges, and
 * any colour with the new keyboard. Pictures in Visuals015.kt.
 */
private val deck0150 = Deck(
    "0.15.0", R.string.whatsnew_0150_tagline,
    listOf(
        Slide("shop", R.string.whatsnew_0150_shop_title, R.string.whatsnew_0150_shop_body, R.string.whatsnew_0150_shop_short, Glyph.Monitor, Tint.Peach, 1) { ShopVisual() },
        Slide("studio", R.string.whatsnew_0150_studio_title, R.string.whatsnew_0150_studio_body, R.string.whatsnew_0150_studio_short, Glyph.Theme, Tint.Lavender, 1) { StudioVisual() },
        Slide("wall", R.string.whatsnew_0150_wall_title, R.string.whatsnew_0150_wall_body, R.string.whatsnew_0150_wall_short, Glyph.Image, Tint.Sky, 0) { WallpapersVisual() },
        Slide("status", R.string.whatsnew_0150_status_title, R.string.whatsnew_0150_status_body, R.string.whatsnew_0150_status_short, Glyph.Star, Tint.Butter, 1) { StatusVisual() },
        Slide("case", R.string.whatsnew_0150_case_title, R.string.whatsnew_0150_case_body, R.string.whatsnew_0150_case_short, Glyph.Cartridge, Tint.Peach, 1) { CartridgesVisual() },
        Slide("colour", R.string.whatsnew_0150_colour_title, R.string.whatsnew_0150_colour_body, R.string.whatsnew_0150_colour_short, Glyph.Keyboard, Tint.Mint, 0) { ColourKeysVisual() },
    ),
)

/**
 * 0.16: Make it yours beside your home, art for every console, Get your emulators, archiving and saves on your own
 * PC, the four redesigned places, and quiet in sleep with the new songs. Pictures in Visuals016.kt.
 */
private val deck0160 = Deck(
    "0.16.0", R.string.whatsnew_0160_tagline,
    listOf(
        Slide("beside", R.string.whatsnew_0160_beside_title, R.string.whatsnew_0160_beside_body, R.string.whatsnew_0160_beside_short, Glyph.Theme, Tint.Peach, 1) { BesideVisual() },
        Slide("art", R.string.whatsnew_0160_art_title, R.string.whatsnew_0160_art_body, R.string.whatsnew_0160_art_short, Glyph.Gamepad, Tint.Lavender, 1) { ConsoleArtVisual() },
        Slide("emu", R.string.whatsnew_0160_emu_title, R.string.whatsnew_0160_emu_body, R.string.whatsnew_0160_emu_short, Glyph.Download, Tint.Mint, 0) { EmulatorsVisual() },
        Slide("keep", R.string.whatsnew_0160_keep_title, R.string.whatsnew_0160_keep_body, R.string.whatsnew_0160_keep_short, Glyph.Box, Tint.Butter, 0) { ArchiveSavesVisual() },
        Slide("places", R.string.whatsnew_0160_places_title, R.string.whatsnew_0160_places_body, R.string.whatsnew_0160_places_short, Glyph.Trophy, Tint.Sky, 1) { PlacesVisual() },
        Slide("quiet", R.string.whatsnew_0160_quiet_title, R.string.whatsnew_0160_quiet_body, R.string.whatsnew_0160_quiet_short, Glyph.Moon, Tint.Lavender, 0) { QuietVisual() },
    ),
)

/**
 * 0.17: the new setup and its light, bottom screens of your own, emulators from their makers, the four tools' layouts, the
 * screensavers, sharing a setup, and where downloaded art is kept. Pictures in Visuals017.kt.
 */
private val deck0170 = Deck(
    "0.17.0", R.string.whatsnew_0170_tagline,
    listOf(
        Slide("setup", R.string.whatsnew_0170_setup_title, R.string.whatsnew_0170_setup_body, R.string.whatsnew_0170_setup_short, Glyph.Sparkle, Tint.Lavender, 1) { NewSetupVisual() },
        Slide("lower", R.string.whatsnew_0170_lower_title, R.string.whatsnew_0170_lower_body, R.string.whatsnew_0170_lower_short, Glyph.BottomScreen, Tint.Peach, 1) { LowerScreensVisual() },
        Slide("emu", R.string.whatsnew_0170_emu_title, R.string.whatsnew_0170_emu_body, R.string.whatsnew_0170_emu_short, Glyph.Download, Tint.Mint, 0) { MakersVisual() },
        Slide("tools", R.string.whatsnew_0170_tools_title, R.string.whatsnew_0170_tools_body, R.string.whatsnew_0170_tools_short, Glyph.Trophy, Tint.Butter, 1) { ToolsVisual() },
        Slide("savers", R.string.whatsnew_0170_savers_title, R.string.whatsnew_0170_savers_body, R.string.whatsnew_0170_savers_short, Glyph.Screensaver, Tint.Lavender, 0) { SaversVisual() },
        Slide("share", R.string.whatsnew_0170_share_title, R.string.whatsnew_0170_share_body, R.string.whatsnew_0170_share_short, Glyph.Share, Tint.Sky, 1) { SendVisual() },
        Slide("artplace", R.string.whatsnew_0170_artplace_title, R.string.whatsnew_0170_artplace_body, R.string.whatsnew_0170_artplace_short, Glyph.Drive, Tint.Peach, 0) { ArtPlacesVisual() },
    ),
)

/**
 * 0.18: the menu over a game, the player's own music, the Game page and the Monitor made of pieces, All apps as a page,
 * Achievements and the Journal drawn anew, and how far along a game is. Pictures in Visuals018.kt.
 */
private val deck0180 = Deck(
    "0.18.0", R.string.whatsnew_0180_tagline,
    listOf(
        Slide("menu", R.string.whatsnew_0180_menu_title, R.string.whatsnew_0180_menu_body, R.string.whatsnew_0180_menu_short, Glyph.Menu, Tint.Peach, 1) { MenuVisual() },
        Slide("music", R.string.whatsnew_0180_music_title, if (GAME_VOLUME) R.string.whatsnew_0180_music_body_game else R.string.whatsnew_0180_music_body, R.string.whatsnew_0180_music_short, Glyph.Music, Tint.Lavender, 1) { OwnMusicVisual() },
        Slide("lower", R.string.whatsnew_0180_lower_title, R.string.whatsnew_0180_lower_body, R.string.whatsnew_0180_lower_short, Glyph.BottomScreen, Tint.Mint, 1) { GamePageVisual() },
        Slide("apps", R.string.whatsnew_0180_apps_title, R.string.whatsnew_0180_apps_body, R.string.whatsnew_0180_apps_short, Glyph.Grid, Tint.Sky, 0) { AllAppsVisual() },
        Slide("tools", R.string.whatsnew_0180_tools_title, R.string.whatsnew_0180_tools_body, R.string.whatsnew_0180_tools_short, Glyph.Trophy, Tint.Butter, 1) { NewToolsVisual() },
        Slide("progress", R.string.whatsnew_0180_progress_title, R.string.whatsnew_0180_progress_body, R.string.whatsnew_0180_progress_short, Glyph.Clock, Tint.Peach, 0) { ProgressVisual() },
    ),
)

/**
 * 0.19: new games as presents, Pip in the menu over a game, a game's missing pictures, one brightness slider, one yes to
 * device access, and names and play times that are easier to read. Pictures in Visuals019.kt.
 */
private val deck0190 = Deck(
    "0.19.0", R.string.whatsnew_0190_tagline,
    listOf(
        Slide("gift", R.string.whatsnew_0190_gift_title, R.string.whatsnew_0190_gift_body, R.string.whatsnew_0190_gift_short, Glyph.Gift, Tint.Peach, 1) { GiftsVisual() },
        Slide("menu", R.string.whatsnew_0190_menu_title, R.string.whatsnew_0190_menu_body, R.string.whatsnew_0190_menu_short, Glyph.Menu, Tint.Mint, 1) { MenuPipVisual() },
        Slide("art", R.string.whatsnew_0190_art_title, R.string.whatsnew_0190_art_body, R.string.whatsnew_0190_art_short, Glyph.FetchArt, Tint.Lavender, 0) { MissingArtVisual() },
        Slide("light", R.string.whatsnew_0190_light_title, R.string.whatsnew_0190_light_body, R.string.whatsnew_0190_light_short, Glyph.Dim, Tint.Butter, 0) { OneSliderVisual() },
        Slide("yes", R.string.whatsnew_0190_yes_title, R.string.whatsnew_0190_yes_body, R.string.whatsnew_0190_yes_short, Glyph.Key, Tint.Mint, 0) { OneYesVisual() },
        Slide("read", R.string.whatsnew_0190_read_title, R.string.whatsnew_0190_read_body, R.string.whatsnew_0190_read_short, Glyph.Text, Tint.Sky, 0) { ReadVisual() },
    ),
)

/**
 * 0.20: one big picture above the games, the bar in the screen's edge, frames and free shapes, all of it as the setup Pocket,
 * widgets with styles, and presents that keep their secret. Pictures in Visuals020.kt.
 */
private val deck0200 = Deck(
    "0.20.0", R.string.whatsnew_0200_tagline,
    listOf(
        Slide("home", R.string.whatsnew_0200_home_title, R.string.whatsnew_0200_home_body, R.string.whatsnew_0200_home_short, Glyph.Screens, Tint.Sky, 1) { BigAboveVisual() },
        Slide("edge", R.string.whatsnew_0200_edge_title, R.string.whatsnew_0200_edge_body, R.string.whatsnew_0200_edge_short, Glyph.BarEdge, Tint.Lavender, 0) { EdgeVisual() },
        Slide("frames", R.string.whatsnew_0200_frames_title, R.string.whatsnew_0200_frames_body, R.string.whatsnew_0200_frames_short, Glyph.Corners, Tint.Peach, 0) { FramesVisual() },
        Slide("pocket", R.string.whatsnew_0200_pocket_title, R.string.whatsnew_0200_pocket_body, R.string.whatsnew_0200_pocket_short, Glyph.Home, Tint.Mint, 1) { PocketVisual() },
        Slide("styles", R.string.whatsnew_0200_styles_title, R.string.whatsnew_0200_styles_body, R.string.whatsnew_0200_styles_short, Glyph.Clock, Tint.Butter, 0) { ClocksVisual() },
        Slide("secret", R.string.whatsnew_0200_secret_title, R.string.whatsnew_0200_secret_body, R.string.whatsnew_0200_secret_short, Glyph.Gift, Tint.Peach, 1) { SecretVisual() },
    ),
)
