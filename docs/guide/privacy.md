# Privacy and scraping

Your library and play history stay on your handheld. Tandem has no analytics, telemetry, ads or account of its own, and goes online only for features you start: scraping artwork and details, emulators you ask Tandem to get, RetroAchievements or Steam achievements if you sign in, the Discord status if you connect it, and the look gallery when you open it. The two exceptions are a check for a new version of Tandem every few hours while it is open, and art for Steam shortcuts, both below. [Bump](#bump), if you switch it on, swaps a small card with Tandems in Bluetooth reach and never goes online.

## When Tandem uses the network

Here is every moment Tandem talks to the internet. Almost all of them start with something you do; the last two (marked as exceptions) are the only ones that happen on their own.

- **Scraping**: **Settings › Library & art › Scrape library**, <kbd>Y</kbd> › **Scrape these games** on a system, or **Find art** in a game's edit screen (<kbd>Y</kbd> › **Edit**). A scrape you start keeps going in the background, with its progress on the bottom screen, until it finishes or you stop it. **Get the times** in Search is a scrape too: it only asks your sources (HowLongToBeat, IGDB) how long your games take.
- **Choose from results** in a game's edit screen, which asks your sources for pictures of that one game.
- **Fetch system art** (the **Scrape library** screen, or a system's **Edit › Look › Artwork**), which fetches photos, logos and backdrops of your systems themselves, never anything about your games. Choosing **Console photos**, **Logos** or **Fanart backdrops** in **Settings › Make it yours › Layout & icons › Icon art** does the same when a system has no art yet: it starts when you press <kbd>A</kbd>, before you save. See [System art](scraping.md#system-art).
- **Test** on a source's card, which looks up one well-known game, never one of yours.
- **Your own PC**, only if you connect one ([the Shop](pc-games.md)): Tandem asks the address you typed for your games when it opens, at most every 15 minutes, and when you ask. Nothing goes to anyone else. If you say yes to **Find covers**, your artwork sources get the names of the games on screen that your PC has no picture of, as in a scrape, and never on mobile data. If you turn on saves there, your games’ saves go to the saves folder on that PC, with this device’s name from Android’s settings, or its model if it has none.

- **The LaunchBox database**, downloaded only after you agree to it. A scrape you start refreshes a month-old copy, on Wi-Fi only.
- **RetroAchievements**, only after you sign in with your username and web API key: your profile and recent unlocks in Achievements › Accounts, a game's progress when it is highlighted (at most every ten minutes) and when you come back from it, the progress of games you have played and it was never asked about when you open Achievements (up to 40, slowly), the badges Achievements shows, its whole list when you open <kbd>Y</kbd> › **Achievements** (or the in-game **Achievements** page, when nothing was kept from before), and a game's **Achievements** match page (its edit screen › **Details**) when you open it. An achievement's comments (players' hints) are fetched only when you press <kbd>A</kbd> or tap that achievement, never ahead. Nothing is checked while you play, and never for a hidden game.
- **Steam achievements**, only after you enter your own Steam Web API key and account: when you sign in, when you choose **Look up achievements**, when a Steam game is highlighted (at most every ten minutes), and once when you come back from playing one (never for a hidden game).
- **Discord status**, only after you connect your Discord account, and only while a game plays (see [Discord status](#discord-status)).
- **Get a look** (**Settings › Make it yours › Share › Get a look**): opening it reads the community gallery's list from GitHub, then the preview pictures of the looks it shows, and a look's file when you pick one. **From a link**, or a `tandem://look` link from a QR code, downloads one file, after you say yes. No account, and nothing about you or your games is sent. See [Sharing looks](themes.md#sharing-looks).
- **Getting an emulator**, only after you press for it: **Get** in **Get emulators**, **Download** in the first setup, **Get it** on a system's page, or **Update** when a game doesn't open. Tandem asks the emulator's maker for the newest version, on GitHub, GitLab or the maker's own website (RetroArch's is libretro's server), then downloads its file from there. They see your IP address, as with any download, and which emulator and which file it is; the file is the one that fits your handheld. A download you started that waits for the right network goes on by itself once it is there.
- **The update check**, the first exception: every few hours while Tandem is open (and when you press <kbd>A</kbd> on **Settings › Tandem › Updates › Updates**), Tandem asks GitHub for the number of its latest release. Nothing about you is sent beyond what any download carries (your IP address). Opening the update popup also downloads the release's screenshots, when it has some, for the preview. The new APK is downloaded only when you press **Update**. **Check automatically** (there too) turns it off, private mode skips it, and builds made without self-update have none. See [Software updates](getting-started.md#software-updates).
- **Steam shortcuts' art**, the second exception: after a library scan, a Windows game that is a `.steam` shortcut (or a Steam game installed in DroidDeck or GameNative) and has no box art, hero or logo yet gets them from Steam's public store pictures, by its app id. No account, no key, nothing else sent, never for a hidden game, and never in private mode. To avoid it, put the pictures in place yourself ([Windows and Steam art](library.md#windows-and-steam-games)).

Tandem never scrapes on its own or on a schedule. Peanuts Native, the Switch save sync ([Switch games](switch.md)) and reading the games installed in DroidDeck and GameNative ([how](library.md#games-installed-in-droiddeck-and-gamenative)) work on the device only, through device access, and never go online: their pictures are copied from what the apps already have.

> [!TIP]
> In [private mode](#private-mode) none of this happens: Tandem stays offline.

<details>
<summary>The permissions behind it</summary>

Tandem declares Android's `INTERNET` permission for scraping, RetroAchievements, Steam achievements, the Discord status, the look gallery, the emulators you ask for, your own PC if you connect it and its own update check only; no crash report is ever sent by itself. See the [manifest](../../app/src/main/AndroidManifest.xml) and the code. `ACCESS_NETWORK_STATE` only lets it warn you before a big download on mobile data.

</details>

## What is sent, and to whom

This is exactly what each service receives. Each source can be switched off in **Settings › Library & art › Set up sources**; a source that is off is never contacted. "Title" means the game's name in Tandem, and also the name made from its file.

| Service | When | What it receives |
| --- | --- | --- |
| LaunchBox | On by default, no account | Nothing about your games: the whole database is downloaded and games are matched on the device. Then the pictures you get are downloaded by name. |
| libretro thumbnails | On by default, no account | A system's folder listing, once a week; then picture names made from your game's file name or title. |
| ScreenScraper | Only with your own credentials | Your login and developer ID, and for each game its file name, size, system and checksum (for files up to 64 MB), or its title when the file isn't recognized. |
| IGDB | Only with your own Twitch client ID and secret | Your client ID and secret (to Twitch, for a short-lived token), then the game's title and system. For play times: IGDB's own numbers for the games it found. |
| iiDB | Only with your own API key | Game title, system and preferred region. The API key is sent only to the iiDB API and stays out of backups. |
| SteamGridDB | Only with your own API key | Your API key and the game's title. |
| HowLongToBeat | Off until you switch it on | The game's title. |
| System art: Wikidata and Wikimedia Commons | When you fetch system art; no account | Wikidata: the Wikidata ids of your systems, in one query. Commons: the file names Wikidata gave back. Then the pictures, by their addresses. |
| System art: RetroArch's icons (on GitHub) | When you fetch system art; no account | Each system's libretro name ("Nintendo - Game Boy"), as part of its icon's address. |
| System art: ScreenScraper and IGDB | When you fetch system art, only when switched on and set up | ScreenScraper: your login and developer ID, to read its list of every system (which of them you have isn't sent), then the pictures. IGDB: your client ID and secret (to Twitch), then the IGDB ids of your systems. |
| RetroAchievements | Only when signed in | Your username and web API key, the system's public game list (cached for a week), the ID of a matched game to get your progress and its list, and the ID of an achievement whose hints you open. Games are matched by a hash computed on the device (for disc games too: PlayStation, PlayStation 2, PSP, Sega CD, Saturn, PC Engine CD); the file and the hash are never sent, the hash is only compared with the list on the device. Badge pictures come from media.retroachievements.org. |
| Steam store pictures | After a scan, for `.steam` shortcuts missing art | The app id in the shortcut, as part of the picture's address. |
| Steam Web API | Only with your own key and account | Your key and your SteamID64 (or the profile name you typed, once, to find it), and the app id of each Steam game in your library, to read its achievements and their names and icons. The share of players who have each one is asked for with the app id alone. |
| Discord | Only after you connect your account (Tandem's releases include it; a build from source may not) | While a game plays: its title, its cover and when you started. The connection to Discord stays open only while you play and for a minute after. |
| Your own PC, or your RomM server | Only after you connect it | The name and password, or the key, you connected with; which folders and files are asked for. When pairing with RomM: the name "Tandem" with the handheld's model, and a random number. While the page that finds your PC is open: one question to each address of your own Wi-Fi network, without a name or password. |
| The look gallery (GitHub) | When you open **Get a look**, and when you pick a look or a link | Nothing about you: requests for the gallery's list, its preview pictures and the look you pick. The list is asked for again only when it changed. |
| Emulators: GitHub, GitLab, libretro, or the maker's own website (Eden, Dolphin, PPSSPP, ScummVM, EasyRPG) | When you ask Tandem to get or update one; no account | Which emulator, and the file that fits your handheld; as with any download, your IP address. Nothing about your games. |

> [!IMPORTANT]
> **Hidden games are never sent anywhere**, and neither is any game in a hidden folder or system. They are left out of every scrape and achievement lookup, **Find art** and **Choose from results** won't run for them, and they never show as your Discord status. Android's cloud backup takes nothing of Tandem's, since its files name your games; only a direct transfer to your own new device carries them.

Each service has its own privacy policy, which applies to what you send it. [docs/PRIVACY.md](../PRIVACY.md) lists every address in detail.

## Discord status

Tandem can show what you play as your Discord status: "Playing" and the game's title, its cover, and how long you've been playing. It clears when you stop. It is off until you connect your account in **Settings › Library & art › Accounts › Discord status**: Discord (or your browser, without the Discord app) asks you to authorize Tandem, once. Tandem never asks for your Discord password and never sees it.

- Hidden games, and games in hidden folders or systems, never show, and nothing is sent while private mode is on (not even a cover lookup).
- The **Discord status** tile in **Quick settings** (hold <kbd>Start</kbd>) pauses it and turns it back on, staying connected; turning it off clears your status at once.
- Tandem keeps only the token Discord gives it, in its private storage, outside Tandem's backups and Android's backups. **Disconnect Discord** (the row below it) clears your status, revokes the token with Discord and forgets it. Removing Tandem from **Authorized Apps** in Discord's settings works too.
- The status uses Discord's own Social SDK, which is not open source. Tandem's releases (and the updates Tandem installs) include it, still off until you connect; the source repository doesn't carry it, so a build made from source without it has no Discord status at all and never contacts Discord. See [Building from source](building.md#discord-status).

## Bump

[Bump](plaza.md) swaps a small card with other Tandems you bump into, over Bluetooth LE. It never goes online, and
it is off until you switch it on in **Settings › Tandem › Bump**.

- **What goes out, and to whom**: your card, only to Tandems within Bluetooth reach, only while Bump is on and
  running: your character, the name you gave it, a preset greeting (never free text), your favorite game's title if
  you picked one, the title you played last only if you share it, how many Tandems you've bumped into, and the public key
  that signs the card. **What others see** (on the same page) shows exactly that, from your current card. Hidden games
  are never on it.
- **What never goes out**: your location, accounts, anything you typed, your library, play time, files, and anything
  at all over the internet. Tandem doesn't ask for the location permission; Android's **Nearby devices** permission is
  declared "never for location".
- **On the air**: an advertisement with Bump's service and a random code that changes about every 15 minutes.
  No name, no Bluetooth name and no fixed number, so nobody can tell it's the same handheld from one quarter of an hour
  to the next by listening. The swap itself is a short Bluetooth connection; each card is signed over a fresh random
  number from the other side, so it can't be forged or recorded and replayed. It isn't encrypted: someone listening
  nearby could read the card as it passes, which is no more than anyone you bump into sees on their Plaza.
  Whoever connects learns your Bump key and anyone who swaps gets your card, so a device built to speak Bump can tell
  it's your handheld again after the code changes (a person you blocked too, with a new key of their own): the
  changing code only stops tracking by listening. Someone with two radios could also relay a swap between two Tandems
  that aren't near each other.
- **When it runs**: only while Tandem is in front, unless you switch on **Bump while playing**, which keeps it going
  in games with a notification. Private mode pauses it and closes the Plaza.
- **People you met** stay on your handheld (`plaza.json`). **Hide**, **Block** (by key: their cards are refused and
  never answered) and **Clear Plaza** are in the Plaza and on the settings page.

## Hidden games, folders and systems

One place lists everything you've hidden, so nothing gets lost. <kbd>Start</kbd> › **Hidden** shows games, folders, systems and home folders:

- <kbd>A</kbd> unhides one.
- <kbd>Y</kbd> shows just that one until hidden games are next tucked away.
- The top row shows or tucks away all of them.

The Start row appears only when something is hidden. In private mode it appears only while your PIN has hidden games showing, so nothing on the Start menu suggests that anything is hidden. Showing something does not change what is sent: it is still left out of scraping and achievements.

Hiding asks nothing: the message says it is hidden, and <kbd>Select</kbd> (or a tap on the message) undoes it for 6 seconds. After that, <kbd>Start</kbd> › **Hidden** brings it back.

## Private mode

Without private mode, anyone holding your handheld can switch on **Show hidden games**. Private mode puts hidden games behind a PIN and keeps Tandem offline. Switch it on in **Settings › Tandem › Privacy & hidden › Private mode**, or press <kbd>L1</kbd> + <kbd>R1</kbd> + <kbd>Select</kbd> anywhere in Tandem.

- **The PIN.** The first time, Tandem asks you to choose a PIN of 4 to 6 digits, twice. Type it with the D-pad and <kbd>A</kbd> on the keypad, or tap the keys; <kbd>X</kbd> deletes, <kbd>Start</kbd> is OK, <kbd>B</kbd> cancels. **Settings › Tandem › Privacy & hidden › Private mode PIN** changes it, after asking for the current one.
- **Showing hidden games** needs the PIN: <kbd>L1</kbd> + <kbd>R1</kbd> + <kbd>Select</kbd>, **Settings › Tandem › Privacy & hidden › Show hidden games**, or the top row of <kbd>Start</kbd> › **Hidden**. Tucking them away never asks: <kbd>L1</kbd> + <kbd>R1</kbd> + <kbd>Select</kbd> again, **Tuck away**, or the screensaver, which tucks them away by itself.
- **Turning private mode off** needs the PIN too.
- **The quick switch.** While private mode is off, <kbd>L1</kbd> + <kbd>R1</kbd> + <kbd>Select</kbd> turns it on at once (asking you to choose a PIN first only if there is none yet), and whatever hidden games were showing go out of sight.
- **Wrong tries.** After three wrong PINs in a row, each further try has to wait: 30 seconds, then 1 minute, 2, 4 and so on, up to 30 minutes. The count survives a restart.
- **Forgot your PIN?** Press <kbd>Y</kbd> (or tap **Forgot**) on the PIN pad and start the wait. Everything hidden stays hidden. After 24 hours the PIN pad lets you choose a new PIN, and anything that was showing is tucked away first. Entering the right PIN before then calls the wait off. Nothing gets round a forgotten PIN faster, which is the point: someone who has your handheld for a while can't use Forgot PIN to see your hidden games.
- **Private mode from before PINs.** If private mode was already on when you updated Tandem (or a restored backup turned it on), there is no PIN yet: the first time something asks for it, you choose one.

> [!WARNING]
> The PIN keeps hidden games out of Tandem. It is not encryption: the game files stay in your games folders, where a file manager or an emulator can still see them.

<details>
<summary>How the PIN is stored</summary>

The PIN itself is never stored, only a salted hash of it (PBKDF2), in `private-pin.json` in Tandem's no-backup storage. It is never in Tandem's backups, Android's backups or device transfers, so restoring a backup never brings an old PIN back. Clearing Tandem's storage or uninstalling it removes the PIN too.

</details>

### Staying offline

While private mode is on, Tandem itself sends nothing online:

- No scraping, **Find art**, **Choose from results**, source tests or LaunchBox database download; they say private mode keeps Tandem offline. A scrape under way stops when private mode turns on.
- No RetroAchievements: no progress, profile, game lists, hints or sign-in; a game's list shows what was kept from before.
- No Steam achievements: no lookups, no sign-in; what was fetched before still shows.
- No Discord status, and no cover lookups for it.
- No [PC games](pc-games.md): nothing is asked of your PC, and a download under way stops where it is, to go on later.
- No look gallery and no look downloads; a `.tandem` file you pick still imports.
- No pictures from the web: only those already in Tandem's picture cache show.
- No Bump: it pauses (nothing is advertised or listened for) and the Plaza stays closed.

Nothing is kept to send later. Turning private mode off only makes the next lookup you start possible again.

**Settings › Tandem › Privacy & hidden › Hidden games offline** (off by default, needs [device access](resume.md)) goes further. When a hidden game starts in private mode (so after your PIN brought it out), Tandem turns on Android's airplane mode first, and switches Wi-Fi off too if Android keeps it on in airplane mode. That keeps the emulator itself, and every other app, offline while the game runs: its own achievements, netplay, update checks or rich presence.

<details>
<summary>How Tandem goes offline and comes back</summary>

- When the game's session ends, Tandem puts airplane mode and Wi-Fi back as they were: when you come back to Tandem, when the game quits or crashes (Tandem looks every few seconds while its bottom screen shows the game), or when Tandem starts again after being closed with no game left open.
- Airplane mode that was already on stays on: Tandem only turns off what it turned on.
- Tandem writes down what it changed as soon as it changes it (`offline.json`, in the same no-backup storage), so it can put it back after a restart too.
- If Tandem can't confirm the handheld is offline (device access is off, or Android refuses), the game doesn't start. Pip says "Couldn't go offline, game not started", without naming the game, and offers **Start anyway**.
- **Until closed** (the first choice after Off) keeps airplane mode on when you come back to Tandem with the hidden game still open behind it, where it could still sync. Tandem checks every 20 seconds and puts the radios back once the emulator's app has closed. Tucking hidden games away again (<kbd>L1</kbd> + <kbd>R1</kbd> + <kbd>Select</kbd>) brings them back at once. With **While playing**, coming back to Tandem ends the session and the handheld goes back online; resuming the game takes it offline again.

</details>

What it doesn't cover: whatever an emulator saved while offline and sends once the handheld is back online, and games or apps started outside Tandem. For anything that must never go online, also turn off the emulator's own network features (RetroAchievements, netplay, cloud saves) in its settings.

## What Tandem stores

Everything Tandem knows lives on your device. Here is each piece, where it sits and why:

| What | Where | Why |
| --- | --- | --- |
| Per-game details: title, description, genres, year, rating, favorite, hidden, chosen emulator, artwork paths | `library.json` in Tandem's private storage | To show your library. If the file suddenly shrinks to almost nothing, Tandem keeps the old one beside it for about a month, unless you removed the details yourself |
| Play history: play count, total play time, last played, first seen | `library.json` | Continue playing, Most played, sorting |
| Your own statuses, your ratings, and how far you are in a game (**Progress**, which can be your own words) | `own.json` in Tandem's private storage | To show and sort by them. In Tandem's backups with the game data, where other apps with storage access can read them; never sent anywhere |
| Play next: your list (games, and notes in your own words), and the games you said **Not now** to, with until when | `playnext.json` in Tandem's private storage, with a copy of your list in `playnext-list.json` (and in `widgets.before-list.json`, if it comes from an older Tandem) | To keep your list in your order. `playnext.json` is in Tandem's backups with the game data, where other apps with storage access can read it; never in a shared look, never sent anywhere |
| Games you archived: their name and system, where each file was, its size and date, and where the copy on your PC is | `archive.json` in Tandem's private storage; the games still waiting to be archived in `archive-jobs.json` in its no-backup storage | To keep their place, and to get them back. `archive.json` is in Tandem's backups with the game data, where other apps with storage access can read it. See [Archiving a game](library.md#archiving-a-game) |
| Music: the folders you added, your favorites and the last song (title, artist, album and file path), and the album and sound levels you chose for each game | `music.json` in Tandem's private storage | To go on where you left off. In Tandem's backups with the game data, where other apps with storage access can read it; never sent anywhere |
| The list of your songs, with what their files say about them, and small covers | `music-index.bin` in Tandem's private no-backup storage; the covers in its cache | To show your music at once. Not in any backup; Tandem makes them again when needed |
| This week: whether it shows, the games you said aren't for you, what the board showed in the last eight weeks, this week's re-rolls, and a random number made once on the handheld | `week.json` in Tandem's private storage | To keep the board the same all week and not repeat itself. The picks and your taste are worked out on the handheld each time; nothing is sent anywhere, and hidden games never take part. In Tandem's backups with the game data, never in a shared look. See [This week](library.md#this-week) |
| The last 40 apps you opened from Tandem, and when you last opened each | `apps-opened.json` in Tandem's private storage | For **Lately** in All apps. Not in Tandem's backups or Android's cloud backup; only a direct transfer to your own new device takes it. Never sent anywhere |
| Settings | `settings.json` in Tandem's private storage | To remember your choices |
| How your home is set up: the icon grid, the dock, the widgets, your choices for systems, apps, controllers and tools, the **Setups** you saved, and what Undo needs. It can name your games, apps and folders | `icon-grid.json`, `home.json`, `widgets.json`, `extras.json`, `systems.json`, `app-prefs.json`, `controllers.json`, `tools.json`, `setups.json`, `setups.json.unread` (the last file of setups that couldn't be read, kept before it was replaced), `icon-grid-undo.json`, `cocoon-undo.json` in Tandem's private storage | To show your home as you left it. In Tandem's backups, except that one and what Undo needs |
| The Handbook: the page you read last, and your place in each | `handbook.json` in Tandem's private storage | To go on where you stopped. Not in Tandem's backups |
| Bump: its switches, your card (Me), the people you bumped into (their latest card, how often and when you bumped into them, waves), and the keys you blocked | `plaza.json` in Tandem's private storage | For the Plaza. In Tandem's backups with the game data, never in a shared look, and never in Android's cloud backup (it holds other people's cards). See [Bump](plaza.md) |
| Your Bump key (a 32-byte seed) | `pass-identity.bin` in Tandem's private no-backup storage, sealed with a key that stays in the Android keystore | To sign your card. Never in Tandem's backups, Android's backups or a transfer: a new handheld makes a new key |
| Journal notes, play sessions, and the game started last, with when | `journal.json`, `sessions.json` and `started.json` in Tandem's private storage | The Journal and play time. The first two are in Tandem's backups with the game data, where other apps with storage access can read them |
| Notes, with their screenshots and drawings | `ROMs/notes/<notebook>/` as plain Markdown files, pictures in `<note>.assets/` | So they are yours: readable in any app, kept after uninstalling. Never sent anywhere; any app with storage access can read them. A hidden game's notebook stays out of Tandem's lists while hidden games are hidden. See [Notes](notes.md) |
| Scraping keys and logins (ScreenScraper, IGDB, SteamGridDB), your RetroAchievements key, and your Steam Web API key and account | `scraping.json`, `achievements.json` and `steam.json` in Tandem's private storage | To talk to the services you set up. Left out of Tandem's backups unless you include them, and never in Android's cloud backup |
| Your iiDB key | `iidb-key` in Tandem's private no-backup storage, sealed with the Android keystore | To talk to iiDB. Never in Tandem's backups or Android's backups |
| Your RetroAchievements progress in each game you opened or highlighted, as last fetched, and RetroAchievements' last line about where you were in a game, for up to 300 games | `ra/progress-<game id>.json` and `ra/seen.json` in Tandem's private storage (beside `ra/console-<id>.json`, each system's public game list) | To show a game's list at once, and offline. Not in any backup. **Sign out** deletes them; players' hints are only kept in memory until Tandem closes |
| Your Steam games' achievements, as last fetched | `steam/<app id>.json` in Tandem's private storage | To show them at once, and to tell what is new after a session. Not in any backup; fetched again on the device. **Sign out** of Steam deletes them |
| Your Discord token, if you connected Discord | `discord.json` in Tandem's private no-backup storage | To show your status. Never in Tandem's backups or Android's backups; **Disconnect Discord** deletes it |
| Your PC's address, name and password or key, if you connected one; the list of its games, the downloads waiting, and covers from RomM | `pc-games.json` (password and key sealed with the Android keystore), `pc-list.bin`, `pc-same.json` and `pc-downloads.json` in Tandem's private no-backup storage; covers in its cache | For [the Shop](pc-games.md). Never in Tandem's backups or Android's backups; **Disconnect your PC** deletes them. Half-finished downloads wait in `.tandem-get` in the game folder |
| Saves kept on your PC: whether that is on, how and when each game's save was last synced, and whose saves they are in the emulator | `saves.json` in Tandem's private no-backup storage | To show it on each game. Never in Tandem's backups or Android's backups |
| A salted hash of your private mode PIN, and the count of wrong tries | `private-pin.json` in Tandem's private no-backup storage | To check the PIN. Never in Tandem's backups or Android's backups |
| What Tandem turned off to go offline for a hidden game | `offline.json` in Tandem's private no-backup storage, only while it is offline | To put airplane mode and Wi-Fi back, even after a restart |
| What Tandem changed for a game (performance, fan, refresh rate, the game's volume), how you gave it device access and whether it told you of the handheld's own, which of Android's permissions it has had, and the emulators you asked for | `performance.json`, `game-sound`, `device-access`, `access-told`, `access-given/`, `emulators.json`, `emulators/` in Tandem's private no-backup storage | To put things back, even after a restart, and to finish what you asked for. Never in Tandem's backups or Android's backups |
| Tandem Monitor: its settings and button, the last press of the middle button, its last error, and whether root was refused | `monitor/` and `monitor-root-refused` in Tandem's private storage | For the [Monitor](monitor.md). The settings, the button and the handheld's model are in Tandem's backups with Systems & emulators; the rest is in none |
| Downloaded artwork, logos and video snaps | `ROMs/downloaded_media/<system>/…` (or the place chosen in **Save art to**) | So they are yours to keep, in the layout other frontends read. **Clear downloaded media** removes only what Tandem downloaded |
| Pictures found in your games' own files | Tandem's private no-backup storage (`game-pictures/`) | To show games that have no other art without reading the file again. Never sent anywhere |
| System art you fetched (console photos, logos, backdrops), and who made each | `ROMs/tandem/art/systems/<system>/`, with `credits.json`; the icons and heroes made from them in Tandem's cache | To dress your systems. Never put in a shared look; **Clear downloaded media** removes it. See [System art](scraping.md#system-art) |
| Switch saves replaced by the save sync | `ROMs/tandem/save-sync/backups/<title ID>/<app>/` | So a save that was overwritten can be put back. The newest 20 per game and app are kept. See [Switch games](switch.md#backups) |
| Game manuals and guides, and the page each was left at | `ROMs/manuals/<system>/` (your files, and copies of the ones you pick in a game's edit screen); `manual-pages.json` in Tandem's private storage | Read on either screen. Never sent anywhere, never deleted by Tandem. See [Manuals and guides](library.md#manuals-and-guides) |
| What Tandem found on your handheld: your game folders and files, each game's pictures and where they came from, what a scrape didn't find, the games in DroidDeck and GameNative, how much space things take, and the details from other apps you turned off | `scan-cache.json`, `covers.tsv`, `cover-shapes.tsv`, `cutouts.txt`, `downloaded-media.txt`, `media-sources.tsv`, `scrape-marks/`, `details-tried.tsv`, `app-games/`, `system-storage.json`, `widget-cache.json`, `taken-back.json` in Tandem's private storage | To start fast and not look twice. Not in Tandem's backups; never sent anywhere |
| The LaunchBox database, if you agreed to it | `launchbox/` in Tandem's private storage | To find your games in it on the handheld. Not in any backup |
| Looks you save, and looks you get | `ROMs/tandem/looks/` (files you save with **Share my look**, or with **Share** in the In game editor); `ROMs/tandem/themes/<name>/` (each look you use, as a theme pack); the name, author and description you typed, in Android app preferences; the gallery's list and previews in Tandem's cache | To share and use looks. A look file holds look settings and pictures, and for the bottom screen the names and words you typed into it, which the card shows before you share. Tandem adds nothing about your games or accounts |
| The bottom screen while a game plays: which setup is on, and which system or game has its own; the setups, looks, pieces and moves you made; the pictures you added | `bottom.json` and the `bottom/` folder in Tandem's private storage | To show your bottom screen in a game. Tandem's backups hold it with the look, with the pictures your setups use: up to 64 MB in a backup you make, 16 MB in an automatic one. A setup you share carries its pages, look, moves and pictures, never which game or system uses it |
| Tandem's last crashes | Tandem's private storage (`no_backup/crashes.txt`, `no_backup/crashes-monitor.txt`, the last three each) | Only when Tandem crashes: when, its version, where in the code, and the error's own words, which can name a game, a file or an address. No other app can read them. They leave only in a bug report you make and share, and names are taken out there first. Uninstalling Tandem deletes them |
| Sizes on the home | Tandem's private storage (`no_backup/sizes.txt`, the last ten notes) | Only when a widget, tile or dock icon is drawn at another size than it has: the date and time, Tandem's version, the device's maker and model, the sizes, what kind of widget it is, what kind of thing had the highlight last and how long ago, what its layers held, the size and density of the window it was in, which display that is on, whether the window had the focus, its state and when that last changed, whether Tandem built it anew and whether that put it right, the home's settings that bear on it, and the last twenty things that happened to the home (an app or a game opened, the rows changed) with the seconds between them. It never says which: no name of a game, an app, a file, a theme or a person. No other app can read them and no backup takes them. They leave only in a bug report you make and share. Uninstalling Tandem deletes them |
| Bug reports you make | Tandem's private storage (`files/reports/`, the last three) | Only when you choose **Bug report**. Redacted first (keys, logins, passwords, e-mail and IP addresses, game names, your folder and file names). It also says how large things on the home are drawn, with the last twenty things that happened there (an app or a game opened, the rows changed; never which), the seconds between them and what kind of thing had the highlight last. No other app can read them, and they go nowhere unless you share one. Uninstalling Tandem deletes them. See [Reporting a bug](faq.md#reporting-a-bug) |
| Playlists for multi-disc games | `.m3u` files next to the discs, each starting `# Made by Tandem` | Only when you choose **Make playlists**. See [Multi-disc games](library.md#multi-disc-games) |
| The `ROMs` folder, if you picked it | Android app preferences | To share game files with emulators |
| The last game started in each emulator, and when the current session began | Android app preferences | Resume and play time |

<details>
<summary>Backups, and what Android itself takes</summary>

The JSON files are plain text. **Settings › Tandem › Your data › Back up** copies them to a dated folder in `ROMs/tandem/backup/`, where you can read them; keys and logins only go too if you switch on **Account keys and logins**. Tandem also makes automatic backups there before a restore, a Cocoon import or a reset of the look, and keeps the last five. A backup holds hidden games and hidden folders as they are in Tandem, and the pictures your bottom screen uses, and other apps with storage access can read that folder. Tandem marks it so that gallery apps leave those pictures out. Uninstalling Tandem deletes its private storage, but not those backups or your downloaded artwork. See [Back up and restore](library.md#back-up-and-restore).

Android's cloud backup takes nothing of Tandem's. A direct transfer to your own new device takes Tandem's private storage, except the files holding keys and logins, bug reports, the LaunchBox database and a few things Tandem can fetch again. On Android 11 it also leaves out the Plaza.

</details>

## Permissions

Every permission Tandem asks for, and the one thing each is for. The optional ones stay off until you allow them.

| Permission | Used for |
| --- | --- |
| All files access | Reading the `ROMs` folder and its artwork, and the music folders you added in [Music](music.md). Tandem writes only to `ROMs/tandem/` (backups, imported theme packs, play stats exports, Switch save-sync backups, system art you fetch), `ROMs/downloaded_media/` (artwork you scrape; also in the place chosen in **Save art to**), `ROMs/screenshots/` and `ROMs/clips/` (the companion's Screenshot and Clip buttons), `ROMs/notes/` (your notes) and, for games you get from your PC, the game folder you chose. |
| Internet | Scraping, RetroAchievements, Steam achievements, the Discord status, the look gallery and the emulators you ask for, only when you start or connect them, and the update check every few hours (see above). |
| Install apps, and uninstall apps | Installing a new Tandem when you press **Update**, and the emulators you ask Tandem to get (Android asks you about each); opening Android's uninstall screen for **Uninstall app…** on an Android game. |
| Do Not Disturb access | **Immersion mode**: Do Not Disturb while a game plays. |
| Eden Duo's companion control | Showing a Switch game's own second screen through Eden Duo (**Game screen**). |
| Media-playback foreground service | A song you put on in [Music](music.md) goes on behind a game or with the screen off. Only while it plays. |
| Data-sync foreground service | Getting a game from [your PC](pc-games.md) while you do something else. Only while one is on its way. |
| Keep awake (`WAKE_LOCK`) | Keeps the processor and the Wi-Fi going with the screens off while a game is coming from [your PC](pc-games.md), and lets go when it is paused, waiting or done. |
| Network state | Warning you before a big download on mobile data. |
| Wi-Fi state, and Modify system settings (optional) | The quick panel (hold <kbd>Start</kbd>): showing whether Wi-Fi is on, and changing brightness once you allow it. |
| Access to the games folders you pick | Handing individual game files to emulators that only accept shared files. |
| See installed apps | Finding your emulators and bringing a running one back to the front. |
| Notification access (optional, off until you allow it) | Showing your notifications in the side panel (<kbd>R2</kbd> on home), where <kbd>A</kbd> opens one and <kbd>Y</kbd> clears it. They are kept in memory only, never stored or sent; in private mode only the app and time show. With device access, Tandem can switch this on for itself when you ask. |
| Nearby devices: Bluetooth scan, advertise and connect (optional, asked only when you switch Bump on or open the Bluetooth list) | [Bump](plaza.md): finding other Tandems close by, being found with a code that changes every 15 minutes, and swapping cards. The quick panel's Bluetooth list (hold <kbd>A</kbd> on the tile): your paired devices, and devices in pairing mode nearby while the list is open. Once allowed, the status pills also show whether a paired device is connected (and its battery), from Android's connection broadcasts while Tandem is open; nothing is kept. Declared never for location; Tandem doesn't ask for location at all. Android 12 and newer only. |
| Display over other apps, and a special-use foreground service (optional) | [Tandem Monitor](monitor.md): its window over the bottom screen, and, while the middle button (or a button you picked) opens it, a quiet notification that keeps it ready. With device access, Tandem allows the window for itself when you first open the monitor. It reads the handheld's own numbers (frame times, clocks, temperatures, power, memory) and keeps none of them. |
| Connected-device foreground service (optional) | **Bump while playing**: Bump keeps going behind a game, with its notification. Only while that setting is on. |
| Microphone and screen capture (optional) | The companion's clips: the game's screen and sound, and your voice unless **Voice in clips** is off. With device access, Tandem grants these to itself so a clip starts without asking. |
| Device access (optional, off until you turn it on) | On handhelds whose maker built it in, a small helper of Tandem's can see, close, move and pause apps, turn down the sound of the game in front, take screenshots and clips, send button presses and touches, switch Wi-Fi, Bluetooth and Airplane, join and forget networks, change screen, speed and fan settings, switch AYN's panel off and on, close Retroid's when its button opens Tandem's, clear the caches of emulators and game apps, and install its own updates. One yes covers what Tandem needs for itself too: when you choose something that needs it, or a backup you restore brings such a choice back, and not before, it switches on showing over games, its own accessibility service (to hear the button you picked), Do Not Disturb, notification access, the screen-capture grant and the microphone. **Settings › Playing › Playing › Device access** says which are on, also with device access off. What you switch off in Android's settings stays off until you say yes to it again. Turning device access off takes none of Android's permissions back: showing over games, Do Not Disturb, notification access, the microphone and the screen-capture grant stay until you switch them off in Android. A small part of it runs as root: it reads and changes files inside the folders of emulators and game apps, for their game lists and saves. While a game plays, a small program watches for apps opening and closing, so Tandem knows when the game ends: only that something happened reaches Tandem, and nothing of it is kept or sent. It is used only for the features you use, answers no other app, opens no network connection of its own, and stops when you turn it off. |
| Shizuku (optional) | Checking whether an emulator is still running, and closing it before switching games, and the other features listed in [What Shizuku is used for](resume.md#what-shizuku-is-used-for). In private mode, also turning airplane mode on while a hidden game plays. With root, also copying Switch saves between Eden Duo and Peanuts Native ([Switch games](switch.md#one-save-across-eden-duo-and-peanuts-native)). |
| Accessibility: "Tandem: Controller Home button" (optional, off until you switch it on, or choose something that needs it with device access on, a choice from a restored backup too; then it does only what you chose and keeps both screens' volumes together, and Tandem switches it off again once nothing needs it, never one you switched on yourself) | Making a Bluetooth or USB controller's Home (guide) button work in other apps. It filters key events only: it keeps that one button from external controllers and lets everything else through. If you give the Thor's middle button to [Tandem Monitor](monitor.md#the-middle-button), it keeps that button too, while the monitor answers; if you [pick a button](monitor.md#opening-it-with-any-button) to open the monitor, it keeps only the presses of that button that open it. While the [companion](monitor.md#the-middle-button) is held up with the controller, it hands the controller's buttons to the companion instead of the game, until the companion goes. With **Hold Back to move** on, it watches Back and keeps only the hold that moves an app. On handhelds with a volume for each screen, it notices the volume keys so the bottom screen follows, and never keeps them. It cannot read the screen, records nothing and sends nothing. See [Controls](controls.md#bluetooth-and-usb-controllers). |

**The clipboard** needs no permission. Tandem reads it only when you press **Paste** (or <kbd>R1</kbd>) on the on-screen keyboard, and on an art source's card that is still missing a key or that you come back to from **Get a key**, to offer a copied key. It never saves, logs or sends what it read, and shows at most a key's first three characters. Android may say so with a short note.

## The website

This website is static pages on GitHub Pages. It sets no cookies, runs no analytics, and loads nothing from other sites; the typeface is served from here. GitHub, as the host, sees the usual request details (such as your IP address) as described in [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

## Questions

Something here unclear or wrong? Open an [issue](https://github.com/ZahakJ/tandem/issues). For anything sensitive, use a [private security report](https://github.com/ZahakJ/tandem/security/advisories/new) instead.
