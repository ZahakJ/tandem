# Settings: where everything lives

Settings opens on eight boxy tiles in three rows: Make it yours (two columns wide) with Search beside it, then one per
page, each with its glyph and name on one line and a tiny sketch of what is set (only the highlighted tile's moves).
Everything about how Tandem looks is in **Make it yours**, the Studio: a mode over the real home (`ui/Studio.kt`, the
parts marked on the home by `ui/StudioSpots.kt`, the deck of pictures on the other screen by `ui/StudioDeck.kt`). Its
rows are ordinary Settings rows, built by the same features and placed on its parts by `ui/StudioPlan.kt` as
`SettingsPlan` places the pages'; `StudioPlanTest` keeps every one within four presses of the Studio opening. The six
pages hold what Tandem does, by function.
Each page is a few short groups, the rows people change most first, and nothing folds away: a page fits in about a
screen and a half. A coherent set of rarer rows (accounts, performance, privacy, your data) is a
short **subpage**, opened from one › row on its page; B goes back to the page. X searches every row of every page and
subpage by label, synonyms ("nintendo" finds Swap A and B) and help text, plus the few settings that live on a screen
of their own (see [Found elsewhere](#found-elsewhere)); picking a result opens its page (a subpage over its page, so
Back goes there) and pulses the row. L1 and R1 flip pages (from a subpage, its page's neighbors);
L2 and R2 jump to the group before or after, round and round (`groupJump`). The quick switches
people flip while playing also sit in Quick settings (see [Found elsewhere](#found-elsewhere)).

Code: `ui/SettingsCatalog.kt` (pages, subpages and groups: `SettingsPlan`), `ui/Settings.kt` (row types, two-pane
layout, side panel), `ui/Choices.kt` (segmented choices, sliders, the option picker), `ui/Showcase.kt` (the side
panel's showcases and their miniature scenes), `ui/SettingsHome.kt` (tiles), `ui/SettingsSearch.kt`. `ui/Presets.kt` holds the whole-setup
looks the first setup offers (Cozy shelves, Icon grid look, Orbit, Minimal) and Pocket (`ui/Pocket.kt`); Settings no longer shows them. The
user guide has every row in plain words, with defaults: [Every setting](guide/settings.md).

## How to add a setting

1. Write the row where the feature lives, in its `xxxSettings()` builder or in `appearanceSections()`. Give it an
   `icon`, a plain-language `help`, and `keywords` with the words people might search for.
2. Choose the row type:
   - `toggle(...)` or `toggle = on` for a switch.
   - `choice(...)` for a choice; never build one by hand with `onLeft`/`onRight`, so the row can show its options
     (`ui/Choices.kt`). Two to four short options (about 30 letters in all) sit on the row as a segmented control:
     Left and Right move along them, A steps on. More, or longer, show the value with a grid mark, and A opens
     `ChoicePicker`, a popup of option cards starting on the one in use (B returns to the row); Left and Right still
     step. Toggles that only mean something together (one needs the other on) are one choice instead: UI sounds (Off
     or a pack), Music (Off or a source), Hold Back to move (Off, Apps, Apps + games), Offline for hidden games, the
     icon grid's Resume page.
   - `number(...)` for a slider (track, fill, knob, value; Left and Right adjust). With a `themeValue`, a "Theme"
     stop below the minimum lets the theme decide again.
   - `opens = true` for a link to another screen.
   - Anything else is an action.
3. If the setting changes how anything looks, give it a showcase (`ui/Showcase.kt`): pass `look`, a miniature of the
   setting's effect drawn in Compose in the live theme's colors. For a toggle `look(on)` draws the On or the Off
   look and the side panel plays them in turn (`ToggleShowcase`); for a choice `look(id)` draws one option, the side
   panel plays every option in turn (`ChoiceShowcase`) and the picker's cards show it too. Each look holds about two
   seconds with a crossfade, under a chip naming it and marking the one **In use**; with Reduce motion they stand
   side by side, still. Keep scenes cheap: one Canvas, motion read in draw or layer lambdas (`loopClock`). Build
   them from the scene helpers there (`MiniScreen`, `DeviceScene`, `LayoutPreview` with a changed `Look`) rather
   than new drawing kits. A `preview` replaces the showcase where a live picture says more (a slider's value, the
   accent swatches side by side).
4. Place it in `SettingsPlan`: in a group of its page, or of a subpage when it is rare and belongs with others there
   (`Sub`, opened by a `link(...)` row on the page). Or drop it there on purpose. There are no folds: no "More
   options". `SettingsPlanTest` fails while a row is neither placed nor dropped, when a page grows past twelve rows,
   or when a subpage isn't opened from exactly one row; a debug build shows a stray row under **Not placed**. Add a
   line to the table below.
5. Name the setting in one to three words. `help` is one short sentence saying what it does (about twelve words), or
   nothing when the name and value already say it: no reasons, lists of cases or button instructions. It shows at the
   foot of the side panel and on the bottom screen. A question asked before a change is as short, with the verb on
   its button. What leaves the device, and what a service or a permission lets Tandem see, is said where it is agreed
   to: in that question, or as the `note` of the keyboard a key is typed on (`TextEntry.ask`).
6. A row that would do nothing as things are is left out while that lasts (the volume of sounds that are off), or its
   help says what it needs. Rows for the second screen are listed in `SettingsPlan.twoScreens`.
7. Its values must look different at any hour and on any library. A picture draws fixed, telling samples (21:41, never
   the time now; 62 % of a battery; a page of games that aren't there yet) and the screen where the change shows. A
   row with nothing to see says so in its sentence instead. Pictures for rows built elsewhere are in
   `ui/SettingsScenes.kt` and `ui/SettingsPanels.kt`.
8. Icons, chips and switches in a box are sized from the box, with room on every side at the largest font size.

Two shots check the last two. `./gradlew testDebugUnitTest -Ptandem.shots=/tmp/shots --tests '*SettingsClarityShot*'`
draws every value of every row, in the morning and in the evening, in `clarity/`: a row's values must differ, and the
same value must not depend on the hour. `--tests '*SettingsSpacingShot*'` measures every page, panel and source card in
every language at the usual and the largest font size, and lists in `spacing/spacing.txt` what is cut, overlaps or
touches its box.

## How a page is laid out

Every measure (margins, row height, icon column, the column for a row's mark, the panel) is in `SettingsGrid`
(`ui/Settings.kt`), used by the home, the pages, search, the game folders and button rebinding. Rows light up in place (`lifts = false`). The side panel has
three bands that never move, and a new row's text replaces the old at once (`PanelSwap`): `PanelHeader` (icon, name, value), the picture (`preview`, or the row's icon large), and
`PanelHelp`, a band of three lines.

Before adding one, ask whether a good default would do, and whether the setting already exists somewhere else. Each
setting has one place: a page never repeats a row from another page or a subpage, and Settings doesn't repeat what a
screen of its own already holds (the scrape options, the source order, the hidden list).

## Pages

| Tile | Summary shows | Groups (› opens a subpage) |
|---|---|---|
| Make it yours (the wide tile; opens the Studio, `ui/Studio.kt`) | theme, home layout | Tabs: Discover (Tandem's looks, themes, theme packs, the gallery), Parts (twelve parts of the home, `ui/StudioPlan.kt`: Layout & icons, Top bar, Games, Color & highlight, Dock, Text, Motion, Wallpaper, Sounds, Keep playing, Widgets, Other screen), Setups, Fine-tune, Share |
| Two screens | single, swapped or the bottom style | Screens; Other screen (Art & video ›); While playing |
| Sound & music | sound pack and music (nothing while the theme pack brings its own audio) | Theme pack (only when the theme pack has music or sounds); Sounds; Music |
| Controls | prompt style, A/B swapped, how many buttons are rebound | Buttons; Controllers (Connected controllers ›, Deck ›) |
| Library & art | games, systems, sources, RetroAchievements, Steam | Games & systems (PC games ›, DroidDeck ›, GameNative ›, ES-DE & Cocoon ›); Artwork & accounts (Accounts ›: RetroAchievements, Steam, Discord) |
| Playing | resume state | Playing (Performance & sleep ›); Between games (Screensaver ›, weekly picks, flipping through recent games) |
| Tandem | Home screen, version | Tandem (Updates ›, Privacy & hidden ›, Your data ›); Language; More (Handbook, Bump ›, Home app, For tinkerers ›, Bug report) |

## Every setting and where it is

A "›" step after a page is its subpage.

| Setting (stored in) | Where | Row type |
|---|---|---|
| `Look.theme` | Make it yours › Discover | gallery |
| `Look.packParts` | Make it yours › Share › Manage theme packs (pack manager); music and sounds also Sound & music › Theme pack | link / toggle |
| `Look.accent` | Make it yours › Color & highlight › Accent color (A types a hex color; also sets what the highlight glows in) | choice |
| `Look.highlight` | Make it yours › Color & highlight › Highlight style | choice |
| `Look.material` | Make it yours › Color & highlight › Surface | choice |
| `Look.wallTop`, `wallBottom` | Make it yours › Wallpaper › Top screen / Bottom screen (your files from `ROMs/tandem/wallpapers`) | choice |
| `Look.wallDim` | Make it yours › Wallpaper › Picture dimming | slider |
| `Look.systemArt`, `artSet`, `iconPack`, `iconStyle` | Make it yours › Layout & icons › Icon art (one row over the four, looked up in that order: real art from the web, Tandem's sets, a pack's art, the drawn styles; `IconArt` in Appearance.kt. Real art is fetched when it is kept, if a system has none. A system's own choice is `FolderStyle.artSet`, `webIcon` / `webHero` / `webLogo`, in its Edit › Look › Artwork) | choice |
| `Look.tileArt` | Make it yours › Layout & icons › Tiles show (`letters` when null, `machine`, `named`; shown while no set, style or pack is on. A new setup starts on `named`, one from before keeps letters) | choice |
| `Look.artSubject` | Make it yours › Layout & icons › Drawings show (`machine` when null, `games`, `controller`, `simple`: `ArtSubject`; the drawings are in ConsoleArt*.kt. A system's own choice is `FolderStyle.subject`, in its Edit › Look › Artwork › Icon) | choice |
| (fetch system art) | Library & art › Scrape library › Fetch system art (`SystemArtFetch`) | action |
| `Look.font` | Make it yours › Text › Font (Tandem's own, Bubble, Storybook, Racer, Pixel, Easy reading; Clean, Book, Terminal, Narrow, Handwritten: families of the device: `ui/Type.kt`) | choice |
| `Look.appIconPack`, `appIconMask` | Make it yours › Layout & icons › Icon pack / Fit other apps (an installed Android icon pack for app icons; `ui/AppIconPacks.kt`, appfilter read by `data/AppFilter.kt`; never in a shared look) | choice / toggle |
| `Look.motion` | Make it yours › Motion › Animation style | choice |
| `Settings.reduceMotion` | Make it yours › Motion › Reduce motion | toggle |
| `ExtrasSettings.floating`, `intensity` | Make it yours › Motion › Floating titles / Motion intensity | toggle / choice |
| `Look.swapStyle` | Make it yours › Motion › Swap animation | choice |
| `Look.highlightThickness` | Make it yours › Fine-tune › Highlight thickness (Theme, or 2, 3, 4, 6, 8 dp; pictures on the row) | choice |
| `Look.focusScale` | Make it yours › Fine-tune › Focus zoom (Theme, or 1.0 to 1.18) | choice |
| `Look.corner` | Make it yours › Fine-tune › Card corners (Theme, or 2 to 34 dp) | choice |
| `Look.dockIconShape` | Make it yours › Fine-tune › Dock icon shape (rounded, circle, square) | choice |
| `Look.dockCount` | Make it yours › Fine-tune › Dock icons (3 to 8) | choice |
| `Look.dockBackground` | Make it yours › Fine-tune › Dock background (bar or floating) | choice |
| `Look.wrapNew` | Make it yours › Fine-tune › Wrap new games (off; on in a new setup) | toggle |
| `Look.capturePile` | Make it yours › Fine-tune › Your screenshots (off; on in a new setup) | toggle |
| `Look.heroFolderLogoScale` | Make it yours › Fine-tune › Folder logo size (Tandem's, or 0.45 to 0.9) | choice |
| (language, own preferences + LocaleManager on Android 13+) | Tandem › Language › Language (System default or English, العربية, 日本語, 简体中文, Français, Español, Português (Brasil); see TRANSLATING.md) | choice |
| (calendar, own preferences; `Dates.choice`) | Tandem › Language › Calendar (Gregorian, Hijri, Chinese, Gregorian + Hijri, Gregorian + Chinese; every date shown goes through `Dates`, see TRANSLATING.md) | choice |
| (share, `look_share` app preferences for the name, author and description) | Make it yours › Share › Share my look (its own page: save, Show QR, share to the gallery; ShareLookScreen) | link |
| (get) | Make it yours › Share › Get a look, and the last card of Discover (its own page: a file, a link, the community gallery, and Tandem's own looks to try on while the gallery is empty; GetLookScreen, StarterLooks.kt) | banner |
| `setups.json` (SetupStore, SetupRules) | Make it yours › Setups (Save this setup; your setups, hold A to save over or remove; the four starting looks) | gallery |
| (reset) | Make it yours › Share › Reset look (keeps buttons, screens, sounds and music) | action |
| `Look.homeLayout` | Make it yours › Layout & icons › Home layout (also Start › Layout, which can change `gridAcross`, `gridSize`, `orbitGroups` or `spotlightRail` on the card tried) | gallery |
| `Look.gridAcross`, `gridRows` | Make it yours › Layout & icons › Icon size (icon grid; also L1/R1 on the grid, which can fix the rows: the row then shows them, and picking a size sets `gridRows` back to 0) | choice |
| `Look.oneRow` (OneRow.kt; null is Classic) | Make it yours › Layout & icons › One row, then Chosen icon, its size, Icons beside it, Row spacing, Row name, Name position, Row facts, Above the icons, Below the icons, Row covers, Art behind the row, Color on the grid's screen, Color on the other screen, Beside one row (icon grid with one row) | gallery |
| `Settings.rowOffered` | (none: Showcase was offered once to a Classic row, OneRowOffer.kt) | |
| `Look.gridScroll` | Make it yours › Layout & icons › Scrolling (icon grid) | choice |
| `Look.gridLabels`, `ExtrasSettings.focusLabels` | Make it yours › Layout & icons › Icon names (icon grid: Always, Highlighted, Off) | choice |
| `ExtrasSettings.recentStrip` | Make it yours › Layout & icons › Recently played strip (icon grid) | choice |
| `Look.gridFolders` | Make it yours › Layout & icons › Folders open (icon grid) | choice |
| `Look.nowPlaying`, `ExtrasSettings.resumeLanding` | Make it yours › Layout & icons › Resume page (icon grid: Off, On, Opens first) or Now playing (every other layout: `nowPlaying` alone) | choice / toggle |
| `Look.gridRoundness`, `gridGap`, `gridHeroSplit` | Make it yours › Layout & icons (icon grid) | choice / slider |
| `ExtrasSettings.animatedArt` | Make it yours › Layout & icons › GIF icons (icon grid: Always, While highlighted, Off) | choice |
| `ExtrasSettings.continueCard`, `continueFlip` (`extras.json`) | Make it yours › Keep playing › Continue card (icon grid); Playing › Between games › Flip recent games | toggle / toggle |
| `IconGridConfig.styles[key].corners` | Not in Settings: a tile's own corners, Y › Edit › Look › Corners (null follows `gridRoundness`) | stepper |
| `Look.homeSections`, `homeRows` (data/HomeRows.kt) | Make it yours › Layout & icons › Home rows (shelves, console): order, hidden rows, rows of one's own | strip |
| `Look.systemTiles` | Make it yours › Layout & icons › System tiles (shelves) | choice |
| `Look.folderPopup`, `fullscreenFolders` | Make it yours › Layout & icons › Open folders (other layouts) | choice |
| `Look.orbitGroups`, `orbitContinue` | Make it yours › Layout & icons › Orbit holds / Continue card (Orbit) | choice / toggle |
| `Look.spotlightRail`, `spotlightBackdrop`, `spotlightMotion` | Make it yours › Layout & icons › Spotlight rail (left, right) / Spotlight backdrop (art, blurred cover, dim) / Spotlight motion (Spotlight) | choice / choice / toggle |
| `Look.gameView`, `gridSize`, `cardShape`, `shelfLook`, `Settings.showTitles` | Make it yours › Games (also Start › Games view in a system or collection; Shelf look: Wood, Matte or Open bookcase for the Shelf view) | choice / toggle |
| `Look.worldStart` | Make it yours › Games › Systems open on (Console's System world: recent, all, last) | choice |
| `Look.consoleRecent` | Make it yours › Games › Continue row (Console's Continue row: 0 for every game, else how many) | choice |
| `WeekState.on` (`week.json`) | Playing › Between games › Weekly picks; Reset suggestions beside it clears `notForMe`, `shown`, `rerolls` and `skipped` | toggle / action |
| `HomeSettings.showDock`, `dock`, `Look.dockStyle`, `dockTop`, `dockAutoHide` | Make it yours › Dock › Apps dock / Choose dock apps / Dock style / Dock on top / Auto-hide dock | toggle / link / choice |
| `Look.systemBar`, `barButtons`, `barHidden`, `barColors` | Make it yours › Top bar › System bar / Bar buttons (colorful, muted) / Bar icons (which show, and Y: the color of each) | toggle / choice / strip |
| `Look.gameCounts` | Make it yours › Layout & icons › Game counts (off, smart folders, all folders; icon grid; `ui/GameCounts.kt`) | choice |
| `Look.zoomHintAt` | Controls › Buttons › Zoom hint, Make it yours › Top bar (icon grid; top screen, bottom screen, off; null reads the older `zoomHint`) | choice |
| `Look.cornerButtons` | Make it yours › Dock › X and Y buttons (icon grid) | toggle |
| `WidgetStore.widgets`, `WidgetConfig.homeEnabled` | Make it yours › Widgets › Customize widgets / Widgets on the home screen | link / toggle |
| `WidgetConfig.gridPlace` | Make it yours › Widgets › Widgets on the grid (icon grid: In cells, As a row) | choice |
| `IconGridConfig.spans` | Y on a widget on the icon grid › Resize | menu |
| `PlayNextState.list` | Your list on Play next, its widget, and Y › Add to your list on a game | menu |
| `Look.clock`, `batteryStyle` (with `battery`, on or off, for older versions) | Make it yours › Top bar › Clock / Battery | choices, shown by `StatusReadout` |
| `HomeSettings.screensaverMinutes` (0 is off; `saverMinutesOn` is what it goes back to) | Playing › Between games › Screensaver › Screensaver, Starts (Quick settings › Screensaver starts it now) | toggle, choice |
| `HomeSettings.saver` | Playing › Between games › Screensaver › Style | choice; picking one plays it, only the dark screen is just chosen |
| `HomeSettings.saverRun` | Playing › Between games › Screensaver › Goes dark | choice |
| `SystemPrefs.singleScreen` | Two screens › Screens › Single screen | toggle |
| `Look.swapScreens` | Two screens › Screens › Swap screens | toggle |
| `AppsData.defaultScreen` | Two screens › Screens › Apps open on (Auto, Top, Bottom) | choice |
| `AppsData.holdBackMoves`, `moveGames` | Two screens › Screens › Hold Back to move (Off, Apps, Apps + games; says what it still needs: device access, the Home button service) | choice |
| `SystemPrefs.keepRotationOff` | Two screens › Screens › Auto-rotate (shown the other way round: On when Tandem leaves it alone) | toggle |
| `Look.gridDetails` (icon grid) or `Settings.bottomMode` (other layouts) | Two screens › Other screen › Other screen / Style | choice |
| (bottom widgets) | Two screens › Other screen › Bottom screen when idle | link |
| `Look.videoSnaps`, `videoDelayMs`, `kenBurns` | Two screens › Art & video › Video snaps (Off, Quick, Normal, Slow) / Moving art | choice / toggle |
| `Look.heroLogoScale`, `heroGradient` | Two screens › Art & video › Logo size (`Look.heroSplit` has no row since the details became one piece of art, `heroGradient` none since only a theme pack's own art fades) | slider |
| `HomeSettings.companion` | Two screens › While playing › Bottom screen (Game art, Tandem companion, Screen off, Leave to emulator: the choice for every system and game without one of its own; 3DS and DS emulators keep their screen) | choice |
| `HomeSettings.companionOffAfter` | Two screens › While playing › Off after (Never, 1, 2, 5, 10 minutes without a touch before the bottom screen goes dark while a game plays; with Screen off, how long a tap lights it) | choice |
| `SystemPrefs.clipVoice` | Two screens › While playing › Voice in clips (your microphone in the companion's clips) | toggle |
| `SystemPrefs.clipSeconds` | Two screens › While playing › Clip length (15, 30, 60 seconds) | choice |
| `SystemConfig.companion`, `GameMeta.companion` | Library & art › Systems and emulators › A on a system › Bottom screen while playing; Y on a game › More › Bottom screen while playing (the same four choices, for that system or game alone) | menu |
| Per-app screen, name, icon, game, hidden (`AppPrefs`) | Y on any app (dock, All apps, Android apps, grid) | menu |
| `PackParts.music`, `PackParts.sounds` | Sound & music › Theme pack › Theme pack music / Theme pack sounds (the group shows only while the theme is a pack with music or sounds of its own) | toggle |
| `Look.sounds`, `soundPack`, `soundVolume` | Sound & music › Sounds › UI sounds (Off, Tandem's 8 packs, then **Custom** when any recorded pack is on the device) / Sound volume | choice / slider |
| `Look.soundFiles` | Sound & music › Sounds › Custom sounds (shown while UI sounds is Custom: Cocoon's sound packs in `ROMs/assets/sounds`, then theme packs' own `sounds`; `none` is no recorded pack) | choice |
| `Look.pipVoice` | Sound & music › Sounds › Pip's voice (a few soft hummed notes with Pip's messages) | toggle |
| `Look.music`, `myMusic`, `soundtrack`, `soundtrackPicked`, `musicVolume` | Sound & music › Music › Music (Off, My music, Cloud, Lamp, Shore, Plaza, Terrace; `soundtrack` null reads as Cloud, the default; picking one sets `soundtrackPicked`; settings from before Cloud, which have no `calmDefault`, are given `"plaza"` on their first load when they name none or one long gone such as `"calm"`, so they go on playing what they played; `"lagoon"`, which was taken out, becomes `"shore"` and stays picked; after that an id Tandem doesn't know is forgotten on load) / Music volume | choice / slider |
| `Look.placeMusic` | Sound & music › Music › Music for each place (built-in soundtracks only) | toggle |
| `Look.musicShuffle` | Sound & music › Music › Shuffle my music | toggle |
| (next song) | Sound & music › Music › Next song | action |
| `Look.hintsAt` | Controls › Buttons › Button hints, Make it yours › Top bar (top screen, bottom screen, off; null: as the layout has always been, or the older `cornerHints`) | choice |
| `Look.hintStyle` | Controls › Buttons › Hint style (icons, words) | choice |
| `Look.prompts`, `xButton` | Controls › Buttons › Button prompts / X button (swap on the icon grid and Orbit homes, everywhere, or search; on Spotlight the first opens the story) | choice |
| `ControllerSettings.bindings` (Swap A and B, Swap X and Y) | Controls › Buttons › Swap A and B (Open on B, Back on A) / Swap X and Y | toggle |
| `ControllerSettings.bindings` | Controls › Buttons › Rebind buttons (a page: every command with its button, chord or hold; A listens for 5 s, X resets one, Y clears one, Reset all) | link |
| `ExtrasSettings.feelMoves` | Controls › Buttons › Vibration (Light, Firm, Off) | choice |
| (`PadLink`, not saved) | Controls › Controllers › Controller in games (also Quick settings › Controller) | choice |
| `ControllerSettings.usePads` | Controls › Controllers › Switch automatically | toggle |
| `ControllerSettings.nintendo` | Controls › Connected controllers › one row per connected controller (Nintendo button labels) | toggle |
| (accessibility service `ControllerHomeService`) | Controls › Connected controllers › Controller Home button (opens Android's Accessibility settings) | link |
| `ControllerSettings.holdHome` | Controls › Connected controllers › Hold Home button | choice |
| `HomeSettings.deckSensitivity` | Controls › Deck › Trackpad sensitivity (0.5× to 3×; the Deck is the bottom-screen keyboard and trackpad for PC games and streams) | slider |
| `HomeSettings.deckLayout` | Controls › Deck › Default layout (Full keyboard, Game keys) | choice |
| `HomeSettings.deckSounds`, `deckHaptics` | Controls › Deck › Key sounds / Key haptics | toggle |
| `GameMeta.companion`, `SystemConfig.companion` (`deck`) | Y on a PC game › More › Bottom screen while playing, and the system's row in Systems: the Deck is a choice there only for PC games and streams | menu |
| `SystemPrefs.roots` (with their document links in `SystemPrefs.trees`) | Library & art › Games & systems › Game folders (the folder manager: `ui/GameFoldersScreen.kt`; A on a folder for options, Y takes it out with Undo) | link |
| (rescan, manuals found: `Manuals.count`) | Library & art › Games & systems › Rescan games (how many games and manuals; manuals in `ROMs/manuals/<system>/`. Per game: Y › Edit details › Manual, stored in `GameMeta.manual`) | action |
| `PcConfig` (`remote/PcConfig.kt`, `pc-games.json`, not backed up) | Library & art › PC games › Connect your PC, then Open the Shop / Your PC / Connect again / PC games in the library / Save games to / Saves on your PC / Disconnect your PC (`ui/PcGamesSettings.kt`) | links, toggle, choice |
| `Settings.watchFolders` | Library & art › Games & systems › Watch game folders (`FolderWatch.kt`; only while Tandem is on screen) | toggle |
| `Settings.sort` | Library & art › Games & systems › Sort games by (also Start › Sort) | choice |
| Systems, emulators, folders (`SystemPrefs`); Cocoon and Daijisho platform files | Library & art › Games & systems › Systems and emulators | link |
| Getting emulators (`EmulatorGets`; nothing is stored but an unfinished download) | Library & art › Games & systems › Get emulators | link |
| What is taken from ES-DE and Cocoon (`SystemsData.esDePictures`, `esDeVideos`, `esDeDetails`, `cocoonArt`, `cocoonDetails`; data/Taking.kt) | Library & art › ES-DE & Cocoon | switches |
| ES-DE's own emulator lists (`SystemsData.esDeEmulators`) | Library & art › ES-DE & Cocoon › Emulators from ES-DE / Read ES-DE again | switch, action |
| Android apps and games (`AppPrefs`) | Library & art › Games & systems › Android apps | link |
| `SystemPrefs.droidDeck`; DroidDeck's library (`AppLibraries.droidDeck`, `files/app-games/`) | Library & art › DroidDeck › DroidDeck library (games found in every store, not installed, or needs root; A looks again) / Show DroidDeck games | action / toggle |
| `SystemPrefs.gameNative`; GameNative's library (`AppLibraries.gameNative`, `files/app-games/`) | Library & art › GameNative › GameNative library (games found in every store, not installed, or needs root; A looks again) / Show GameNative games | action / toggle |
| `Settings.gamePictures` | Library & art › Artwork & accounts › Pictures from games (`inside/GamePictures.kt`) | toggle |
| `SystemsData.artPlace`, `.artPlaces` | Library & art › Artwork & accounts › Save art to, Move downloaded art (`ui/ArtPlaceUi.kt`) | choice / action |
| Scraping (`ScrapeConfig`) | Library & art › Artwork & accounts › Scrape library (what to fetch, region, language, cover shape: the scrape screen; a system's own cover shape, `SystemConfig.coverShape`, also on its page); Clear downloaded media | link / action |
| Scraping sources, their order and keys (LaunchBox, ScreenScraper, IGDB, SteamGridDB, libretro, HowLongToBeat, iiDB) | Library & art › Artwork & accounts › Set up sources (the tiles in order, L1/R1 move one; A opens its card) | link |
| RetroAchievements (`HomeStore.ra`) | Library & art › Accounts › RetroAchievements › Account / Show achievements / Match games again / Sign out | action / toggle |
| Steam achievements (`SteamStore.account`, `steam.json`) | Library & art › Accounts › Steam › Steam API key / Steam account / Look up achievements / Sign out (the last two once signed in) | action |
| Discord status (`DiscordPresence`, token in `noBackupFilesDir/discord.json`) | Library & art › Accounts › Discord › Discord status (Connect) / Disconnect Discord; Quick settings › Discord status tile pauses it (`shown`). In every release; a build from source only with Discord's SDK | action |
| Device access | Playing › Playing › Device access | not chosen; kept in `noBackupFilesDir`, never in a backup |
| `HomeSettings.closePrevious`, `askBeforeClosing` | Playing › Playing › Close previous game / Ask before closing | toggle |
| `HomeSettings.immersion` | Playing › Playing › Immersion mode (shows "Needs Do Not Disturb access" until Tandem is allowed; A allows it through device access, or opens Android's list) | toggle |
| `SystemPrefs.launchAnimation` | Playing › Playing › Launch animation | toggle |
| `HomeSettings.perf` (`mode`, `fan`, `hz`) | Playing › Performance & sleep › Performance mode / Fan mode / Refresh rate (AYN devices: the modes while any game plays, each Keep by default; the refresh rates are the ones the display has) | choice |
| (none) | Playing › Performance & sleep › Performance profiles: the one row that stands in for the three above on a device without AYN's modes ("AYN devices only"), or without device access ("Needs device access": Android lets only the shell write AYN's keys) | action |
| `GameMeta.perf` | Y on a game › More › Performance mode / Fan mode / Refresh rate (Default, Keep, or a value for this game) | menu |
| `HomeSettings.freezeAsleep` | Playing › Performance & sleep › Pause in sleep (shows "Needs root Shizuku" without it) | toggle |
| External `dropcache.conf` | Playing › Performance & sleep › AynRamScript (last saved report, script folder and watchlist; only once the AYNRAMSCRIPT folder is found in Download or a folder chosen before) | action |
| `MonitorSettings.shortcut`, `shortcutKey`, `shortcutGesture` | Playing › Monitor panel › Monitor panel, Monitor button (the device's button, a picked key with Press / Double press / Hold, or off; null follows the device: the middle button on the Thor, off elsewhere), Your button, Gesture | choice, action |
| `MonitorSettings.middle` (`files/monitor/prefs.json`, read by the `:monitor` process too) | Playing › Monitor panel › Monitor panel (the maker's panel, Tandem's, or both; `PanelChoices`) | choice |
| `MonitorSettings.screen` | Playing › Monitor panel › Opens on (bottom or top screen) | choice |
| `MonitorSettings.ownButton` | (set when a Retroid's own monitor button is first heard; it can be chosen from then on) | |
| `MonitorSettings.middleAway` | Playing › Monitor panel › Works with other Home apps (the middle button stays Tandem's while another app is Home; off: AYN's panel then) | toggle |
| `MonitorSettings.aynOff` | Playing › Monitor panel › Hide AYN's panel (the player's agreement to disable AYN's `TccServices` while Tandem is Home and answers the middle button; `AynPanel.decide`) | toggle |
| `Look.overGame` (`look`, `colors`, `pip`, `order`, `hidden`; `data/OverGame.kt`) | Playing › Monitor panel › Menu over the game: Menu look, Menu colors, Pip in the menu (not with Plain), Menu rows; the same rows in Make it yours › Screens. Only where the menu can open | choice, toggle, page |
| `MonitorSettings.mini` | Two screens › Tandem Monitor › Monitor size; also System › Monitor and the monitor's own Mini button | choice |
| `MonitorSettings.graph`, `gpu`, `cpu`, `temps`, `power`, `memory` | Two screens › Tandem Monitor › Frame-time graph / GPU card / CPU card / Heat card / Power card / Memory card | toggle |
| `MonitorSettings.debug` | Tandem › For tinkerers › Monitor usage | toggle |
| `PlazaData.on` (`plaza.json`) | Tandem › Bump › Bump (Me first when there is none, then the permission primer; `PassSwitch`) | toggle |
| `PlazaData.whilePlaying` | Tandem › Bump › Bump while playing (the connected-device foreground service, `PassService`) | toggle |
| `PlazaData.me` (`MeCard`) | Tandem › Bump › Edit Me (Me's own screen, `Route.Tool("me")`) | link |
| (what the card carries) | Tandem › Bump › What others see (a popup, `PassPrivacy`) | action |
| `PlazaData.visitors` | Tandem › Bump › Open the Plaza / Clear Plaza (hold) | link / action |
| `PlazaData.blocked` | Tandem › Bump › Blocked people (hold A unblocks all) | action |
| (`pass-identity.bin`, no-backup) | Tandem › Bump › Bump ID (the key's safety number; when the keystore can't open it, Can't be read and Start fresh behind a hold, which deletes the file and its keystore key and makes a new identity) | action |
| `HomeSettings.privateMode` | Tandem › Privacy & hidden › Private mode | toggle |
| `Settings.showHidden` | Tandem › Privacy & hidden › Show hidden games (in private mode it asks for the PIN) | toggle |
| `HomeSettings.offlineHidden`, `offlineUntilClosed` | Tandem › Privacy & hidden › Hidden games offline (Off, Until closed, While playing) | choice |
| `private-pin.json` (`PinVault`) | Tandem › Privacy & hidden › Private mode PIN | action |
| `Settings.hiddenFolders`, `HomeFolder.hidden`, hidden games | Start › Hidden (each with Unhide; shown while something is hidden and, in private mode, revealed) | menu |
| Home app role | Tandem › More › Home screen app | link |
| Backups (`data/Backup.kt`, `ui/BackupScreen.kt`) | Tandem › Your data › Back up (parts to include, account keys) and Restore (backups newest first, X deletes; then parts to put back) | link |
| (import my Cocoon setup, import gamelists) | Tandem › Your data › Import Cocoon setup / Undo Cocoon import / Import game details | action |
| Play stats, export | Start › Tools › Journal; Tandem › Your data › Export play stats (CSV in `ROMs/tandem`) | link / action |
| Update check (`Updates.kt`) | Tandem › Updates › Updates (this version and the update's state: Up to date, 0.4.1 available, Downloading 42 %, Verifying, or what went wrong; A checks, or shows the update). Builds with `-PselfUpdate=false` show About Tandem (version and license) instead | action |
| What's new (`ui/whatsnew/`) | Tandem › Updates › What's new in 0.9 (opens the current version's deck; its slides play in the side panel). In every build | action |
| `Settings.whatsNew` | Tandem › Updates › Show what's new (the deck opens by itself once on the first start of a new minor version; off, never, and the version counts as seen) | toggle |
| `Settings.whatsNewSeen` | The newest deck seen ("0.9.0"); set when a deck closes, or quietly on a fresh install (its first setup) and with Show what's new off. Not a row | n/a |
| `Settings.checkUpdates` | Tandem › Updates › Check automatically (about every three hours while Tandem is open and in use, sooner after a failed look, with a toast once and the Start panel row; off, only Updates looks; not in builds with `-PselfUpdate=false`) | toggle |
| Frame timing overlay, theme tour (`dev` preferences, `DevTools`) | Tandem › For tinkerers › Frame timing overlay / Tour every theme (debug builds) | switch / action |
| `Settings.welcomeDone` | The first setup is over; not a row | n/a |
| Game switcher, quick settings panel | Hold Select / hold Start anywhere, or what they are rebound to (a note under Controls › Buttons shows the live bindings) | n/a |
| `Settings.batterySaver` (what Battery saver changed) | Quick settings › Battery saver | tile |

### Found elsewhere

Settings search also finds these, which live on a screen of their own, and takes you there (`elsewhereHits` in
`ui/SettingsSearch.kt`): what a scrape fetches (`ScrapeConfig.kinds`), the preferred region and language (the Scrape
library screen), each art source (its card under Set up sources), and Play stats (the Journal).

### Fields with no row

The theme decides highlight color (`Look.highlightColor`, set with the accent). Ring thickness, focus zoom, card corners
and the dock's shape, count and background have rows in Make it yours › Fine-tune now. `Look.splash` (the startup
splash) stays on. `Look.singleScreen` is migrated into `SystemPrefs.singleScreen` on start. `Look.swapAB` and `swapXY` are migrated into `ControllerSettings.bindings` on start (Open and Back, Game options and
Swap screens / Search swapped) and then cleared; the Swap rows read and write the bindings. `SystemPrefs.gameApps`
and `notGameApps` are migrated into `AppPref.game` the first time `app-prefs.json` is written. `AppPref.platform` is
stored but not used yet. A saved theme that is no longer built in, and the old "From the theme" value of
`Look.soundFiles`, are migrated on start (`Themes.migrate`).

## Quick switches

**Start** (the panel that folds open from the left) holds no settings: it goes places and arranges the home screen,
and its **Settings** row (right under All apps) opens Settings' home. Its **Sort ▸** page sets `Settings.sort` (how games are sorted) beside
the home grid's sorts. Code: `startRows` in `ui/StartPanel.kt`.

**Quick settings** (hold Start, the ◐ Quick chip, the Battery widget, and at the top of the R2 side panel: one set of
controls, `QuickControls`) has the device switches only: brightness (always both screens; each on its own is in the
Monitor's Controls, `MonitorPrefs.brightTogether`) and volume sliders, then tiles for Wi-Fi,
Bluetooth and Airplane (switched in place with device access, else they open Android's page), **Controller** (only where
controller passthrough can work), **Discord** (only once an account is connected), **Battery saver**, **Private
mode**, **Screensaver** (starts it now) and **Android** (Android's settings), in rows as even as they come out.
Code: `ui/QuickPanel.kt`.

**Battery saver** turns on Reduce motion and the Minimal animation style, and turns off video snaps, moving art and
music. It notes those five values first (`Settings.batterySaver`) and puts exactly them back when turned off; the
theme, layout and everything else are left alone. Android's own battery saver also stills the backdrops while it is
on (`Themes.still`).
