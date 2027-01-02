# Privacy

Tandem has no analytics, no telemetry, no ads and no account of its own. It does not phone home, apart from a
look at GitHub for a new version of Tandem every few hours while it is open, which sends nothing about you and can be turned off (see below).

## When Tandem uses the network

Only when you ask it to look something up online:

- **Scraping** (Settings › Library & art › Scrape library, "Scrape these games" in a system's Y menu, or
  "Find art" on a game's edit screen). **Get the times** in Search is a scrape too, of play times only, from HowLongToBeat
  and IGDB, whichever are on (`ui/GameTimes.kt`).
- **Choose from results** on a game's edit screen, which asks every configured source for pictures of that one game.
- **Test** on a source's setup card, which looks up one well-known game ("Super Mario Odyssey"), never yours.
- **Fetch system art** (the Scrape library screen, or "From the web" in a system's artwork studio), which fetches photos,
  logos and backdrops of the systems themselves (`SystemArtFetch.kt`). Choosing Console photos, Logos or Fanart backdrops
  in Settings › Make it yours › Layout & icons › Icon art does the same when a system has no art yet: it starts when the
  choice is kept with A, before the look is saved.
- **Your own PC**, if you connect one (Settings › Library & art › PC games; `remote/`): the address you typed and no
  other, when Tandem opens (at most every 15 minutes), when you ask, and to get a game. Plain http only to private
  addresses, after a warning. With saves turned on there (`saves/`), also the games' saves and the device's name from
  Android's settings, or its model if it has none,
  to a folder of their own on that PC. See the guide's [Your games on your PC](guide/pc-games.md).
- **Downloading the LaunchBox database**, only after you agree to it (the LaunchBox card, the first setup, or the
  question when you start a scrape that needs it). A scrape you start refreshes a month-old copy, only on Wi-Fi.

**Steam shortcuts' art.** After every library scan, a Windows game that is a `.steam` shortcut (a file holding a
Steam app id) and has no box art, hero or logo yet gets the missing ones from Steam's public store CDN
(`cdn.cloudflare.steamstatic.com/steam/apps/<app id>/`: `library_600x900_2x.jpg`, `library_hero.jpg`, `logo.png`),
saved like scraped art (`data/SteamArt.kt`). It sends only the app id, needs no account or key, never runs for a
hidden game and is blocked in private mode. Apart from the update check below, this is the one lookup Tandem makes
without being asked; a failed one is tried again after the next scan.

**Update check.** About every three hours while Tandem is open and in use (and when you press A on **Updates** in Settings › Tandem › Updates), Tandem asks GitHub's API for its latest release (`api.github.com/repos/ZahakJ/tandem/releases/latest`). The
request carries nothing but Tandem's user agent and the mark (ETag) GitHub gave its last answer, so an unchanged one
isn't sent again. A look that got no answer is tried again sooner, after a pause that grows. Nothing is asked while a
game is in front or Tandem isn't, and at most once a day while one seems to be on the other screen; GitHub sees your IP address, as with any download. Only when you
press **Update** does it download that release's APK and `SHA256SUMS` from github.com (`Updates.kt`). Opening the
update popup (which only you do) also downloads the release's screenshots, the `whatsnew-*.webp|png` files attached to
it, from github.com to Tandem's cache, for the preview; they are deleted once the update is installed. Turn the check off
with **Check automatically** (next to Updates); it is blocked in private mode, and builds made with
`-PselfUpdate=false` (for F-Droid) have no update check at all.

**Get a look** (Settings › Make it yours › Share) reads the community gallery when you open it: `index.json` from
`raw.githubusercontent.com/ZahakJ/tandem-gallery/main/` (asked again only when it changed, by its ETag), the preview
pictures of the looks it shows, and a look's `.tandem` file when you pick one (its SHA-256 and size are checked against
the index before anything is installed). **From a link**, and a `tandem://look?url=…` link Tandem is opened with, download
one https file, after you say yes, and never from this device, the local network or a reserved address (checked
for the address, every address its name resolves to and each redirect, `GalleryUrls.safeUrl` in `data/LookGallery.kt`). Nothing about you or your library is sent; GitHub sees your IP address. Sharing a
look to the gallery opens GitHub's form in your browser; Tandem itself uploads nothing. A `.tandem` file holds only
look settings and pictures, from an allow-list (`SharedLook` in `data/LookFile.kt`, `BottomShare` for the bottom screen).
A shared bottom screen also holds the names and words you typed into it, which the card shows before you share. Tandem adds
nothing else: never games, play data, hidden
games, the PIN, accounts, keys, folder paths or device ids, and its pictures are re-encoded, which drops their metadata.

RetroAchievements is contacted only after you sign in, to show your profile and progress, and when you open
**Find match** in a game's Edit details (never for a hidden game). Opening Achievements asks about games you have played that
it was never asked about, up to 40 each time, slowly (`AchievementLookUp`). Coming back from a game asks about that game, and
once more a little later if nothing new was there (`RaUnlocks.kt`). A game's whole list (Y › Achievements, `ui/RaUi.kt`)
is asked for once when it opens, and the in-game page on the bottom screen (`ui/RaCompanion.kt`) asks only when nothing
was kept; each answer is kept in `ra/progress-<id>.json`. The line RetroAchievements
gives with your profile about where you were in the game played last is kept per game in `ra/seen.json`, for up to 300 games
(`RaSeen.kt`). **Sign out** deletes both, and neither is in any backup. An achievement's comments
(`API_GetComments`, players' hints) are asked for only when A or a tap opens that achievement (`RaList.Hints`), kept
in memory for the session, never fetched ahead or while a game plays. Disc games are matched by rcheevos' disc hashes
computed on the device (`RaDisc.kt`), compared with the cached game list; neither files nor hashes are sent.

Steam's Web API is contacted only after you enter your own Web API key and account (Settings › Library & art ›
Accounts): once to check them (and to resolve a profile name you typed), then for each Steam game in your library when
you sign in or choose **Look up achievements**, when the game is highlighted and its record is over ten minutes old,
and once right after you come back from playing it, so Pip can say what you unlocked (`SteamAchievements.kt`). Never
for a hidden game. Each game's record is kept in `steam/<app id>.json` in Tandem's private storage; **Sign out**
deletes them.

Discord is contacted when you connect your Discord account, then only while a game plays (the Discord
status) and once to revoke the link when you disconnect. Tandem's release APKs include Discord's SDK (still off until
you connect); a build from source without it never contacts Discord. For a
game whose cover address isn't known yet, the Discord status looks one up once (LaunchBox's index on this device first, then libretro's folder listing, then
SteamGridDB if you entered a key; only sources that are on, never for a hidden game or in private mode).

An emulator is fetched only when you ask for one: **Get** in Get emulators, **Download** in the first setup, **Get it** on
a system's page, or **Update** when a game doesn't open. Tandem asks its maker's release page for the newest version, then
downloads the file that fits the handheld (`EmulatorGets.kt`; https only, and only from the hosts in the table below,
`EmulatorFiles.HOSTS`). A download that waits for the right network goes on by itself once it is there.

While private mode is on, none of the above happens: every request Tandem makes stops before it leaves the device
(`NetGate` in `Offline.kt`: scraping and its downloads, the LaunchBox database, RetroAchievements, cover lookups, the
look gallery, emulators and remote pictures, which then come only from the picture cache), a scrape under way is stopped, and nothing is kept to
send later. With **Offline for hidden games** (off by default, needs device access), starting a hidden game also
turns on airplane mode (and Wi-Fi off, if Android keeps it on in airplane mode) until the game's session ends; airplane
mode the user turned on is never turned off. Emulators' own network features are outside Tandem's control except
through airplane mode. See [Private mode](guide/privacy.md#private-mode).

Tandem never starts a scrape on its own or on a schedule (a scrape you start does keep running in the background until it finishes); the Steam shortcut art and the update check above are the only exceptions. The `INTERNET` permission exists only
for these features; `ACCESS_NETWORK_STATE` only lets Tandem warn you before a big download on mobile data.

## What is sent, and to whom

Each source can be turned off in Settings › Library & art › Set up sources; a source that is off is never contacted.

| Service | When | What it receives |
| --- | --- | --- |
| LaunchBox (gamesdb.launchbox-app.com, images.launchbox-app.com) | On by default, no account | Nothing about your games: the whole database is downloaded and games are looked up on the device. Then the chosen pictures are downloaded by their LaunchBox file names. |
| thumbnails.libretro.com | On by default, no account | The system's folder listing is downloaded once a week; then picture names derived from your game's file name or title. |
| Emulators (api.github.com, github.com and its file servers on githubusercontent.com, gitlab.com, buildbot.libretro.com, git.eden-emu.dev, stable.eden-emu.dev, dolphin-emu.org, dl.dolphin-emu.org, www.ppsspp.org, downloads.scummvm.org, easyrpg.org) | Only when you ask for one: Get in Get emulators, Download in the first setup, Get it on a system's page, Update when a game doesn't open | Which emulator's newest release is asked for, then the file that fits your handheld; as with any download, your IP address. Nothing about your games. |
| ScreenScraper (api.screenscraper.fr) | Only if you entered developer credentials | Your ScreenScraper login (if set), the developer ID, and for each game: the file name, file size, system, and CRC32/MD5 of the file (only for files up to 64 MB). If the file isn't recognized, the game's title. |
| IGDB (id.twitch.tv, api.igdb.com, images.igdb.com) | Only if you entered a Twitch client ID and secret | Your client ID and secret (to Twitch, for an access token kept in memory), then the game's title and system. For how long games take: the numbers IGDB itself has for the games it found, many in one request. |
| SteamGridDB (steamgriddb.com) | Only if you entered an API key | Your API key and the game's title (also for the Discord status's cover lookup, when connected). |
| HowLongToBeat (howlongtobeat.com) | Off until you turn it on, no account | The game's title. |
| Wikidata (query.wikidata.org) and Wikimedia Commons (commons.wikimedia.org, upload.wikimedia.org) | When you fetch system art, no account | Wikidata: one SPARQL query naming your systems' Wikidata ids (only well-formed `Q` ids). Commons: the file names Wikidata gave (photo P18, logo P154), for their picture addresses, license and author; then those pictures. Nothing about your games. |
| RetroArch assets (raw.githubusercontent.com/libretro/retroarch-assets) | When you fetch system art, no account | Each system's libretro name, as the icon's file name. |
| ScreenScraper and IGDB, for system art | When you fetch system art, only if set up and switched on | ScreenScraper: your login and developer ID for `systemesListe` (every system it knows; which ones you have isn't sent), then the chosen pictures. IGDB: your client ID and secret (to Twitch), then your systems' IGDB platform ids, then their logos from images.igdb.com. |
| Steam's video servers | Only for video snaps from LaunchBox | The trailer's address. |
| Steam's store CDN (cdn.cloudflare.steamstatic.com) | After a library scan, for `.steam` shortcuts missing art | The app id in the shortcut, as part of the picture's address. |
| RetroAchievements (retroachievements.org, media.retroachievements.org) | Only after you sign in (Settings › Library & art › Accounts) | Your username and web API key; the console's public game list with hashes (cached for a week); the ID of a matched game, for your progress in it and its list; the ID of an achievement whose comments (hints) you open; badge pictures. Games are matched by a hash computed on the device (disc games too, `RaDisc.kt`); neither the file nor the hash is sent. **Find match** in Edit details uses the same cached game list and sends nothing about the game; an ID you type or "No achievements" stays on the device. |
| Discord (discord.com, through Discord's Social SDK) | Only after you connect your account (Settings › Library & art › Accounts); every release includes the SDK, a build from source may not | Account linking through Discord's OAuth2 (PKCE, public client; Tandem never sees a password). While a game plays: its title, when the session started and the public address of its cover picture (thumbnails.libretro.com, cdn2.steamgriddb.com and similar, images.launchbox-app.com or images.igdb.com, which Discord's servers then fetch), or of the Tandem icon on the project site when no cover address is known. An address with a login or key in it is never sent: ScreenScraper's never, other addresses only without their query. Never for hidden games or while private mode is on. The connection opens when a game starts and closes a minute after it stops. |

**Hidden games are never sent anywhere**, and neither is any game in a hidden folder or hidden system (or inside a
hidden icon-grid folder). They are left out of every scrape, Tandem checks again right before
each lookup in case you hid a game mid-scrape, and "Choose from results" refuses to run for them. Android's cloud
backup takes nothing of Tandem's (`res/xml/data_extraction_rules.xml`, and `backup_rules.xml` for Android 11 takes files
only for a direct transfer), since its files name your games; a direct transfer to your own new device carries them, but
never account keys and logins or the no-backup folder.

Pictures you pick from the device stay on the device.

## Screenshots, clips and sharing

The game companion's **Screenshot** and **Clip** save to `ROMs/screenshots/` and `ROMs/clips/` on the device and
send nothing. A clip records the game's screen and sound, and your voice from the microphone (Settings › Two screens › While playing › Voice in
clips, on by default), only while the clip records (15, 30 or 60 seconds, as you chose) or until you stop it; Android shows a "Recording a clip"
notification meanwhile. With device access, Tandem gives itself Android's screen-capture grant and the microphone
permission so a clip starts without asking. **Share** in the Gallery hands a copy of one picture or clip to the app
you pick in Android's share sheet, and only that app can read it.

## Bump (Bluetooth LE, no network)

Bump (code: `pass/`, off by default) contacts no address. Over Bluetooth LE it advertises Bump's service
UUID with an 8-byte random token in the scan response (fresh every 13 to 17 minutes, never derived from the identity;
no device name, no transmit power), scans for that UUID in short windows, and swaps cards over GATT with another
Tandem: the finder reads a 16-byte nonce and the other side's public key (and stops there if it has that key blocked), writes its card signed (Ed25519) over that nonce, reads the other card
signed over its own nonce, and writes a wave byte. A card carries the character (16 bytes), the name (cleaned, ≤ 12
characters), a preset greeting number, the bump count, the public key, the signing time, and only if the owner
chose them a favorite game's title and the last-played title (never a hidden game's). The exchange is signed, not
encrypted. Scanning is declared `neverForLocation`, and Tandem doesn't ask for location. Nothing runs in private mode,
and behind a game only with Bump while playing on (a connected-device foreground service with a notification).
`plaza.json` (people met, blocks, your card) is in Tandem's backups but never in Android's cloud backup; the
identity seed (`pass-identity.bin`, sealed with an AES key held in the Android keystore) is in the no-backup folder.
User-facing detail: [Bump and the Plaza](guide/plaza.md).

## Notifications

The side panel (R2 on home) shows the device's notifications once you allow Tandem in Android's **Notification
access** (with device access, Tandem can allow itself when you ask). They are read by `NoteListener` (`Notes.kt`) and kept
in memory only while the listener is connected: never written to a file, logged or sent. A opens one and Y clears
it, as Android would. In private mode the cards show only the app and the time.

## Where things are stored

- Downloaded pictures and clips: `ROMs/downloaded_media/<system>/<icon|hero|logo|screenshot_title|screenshot_gameplay|videos>/`. In the place you chose in Save art to, if not `ROMs`.
  Tandem keeps a list of files it downloaded (in its private storage) so "Clear downloaded media" deletes only
  those, never art from other apps or pictures you chose by hand.
- System art you fetch: `ROMs/tandem/art/systems/<system>/<source>-<kind>.<ext>` with `credits.json` (source, license,
  author, page, as the source gives them), listed with the other downloads so "Clear downloaded media" removes it; the
  icons and heroes made from it in the cache (`web-art/`). Which picture each system wears is in `icon-grid.json`
  (`webIcon`, `webHero`, `webLogo`), the choice for every system in `settings.json` (`Look.systemArt`). None of it is
  ever written into a shared look (`LookFile.localOnly`, and no `SharedLook` field for it).
- Notes (the Notes app and the companion's Notes): plain Markdown files in `ROMs/notes/<notebook>/<name>.md`, their
  pictures in `<name>.assets/` beside them (screenshots, drawings with their `.strokes.json`, pictures copied from the
  Gallery), and a `.game` file in each game's notebook naming the game. Nothing in them is sent anywhere; there is no
  sharing. A screenshot for a note is read from the game's screen on the device through device access (`screencap`) and
  saved only in the note's folder: not in `ROMs/screenshots`, not on the clipboard, not added to Android's media
  library. The files are on shared storage, so any app with storage access can read them, and they stay after Tandem
  is uninstalled; they are not in Tandem's backups. A hidden game's notebook is left out of Tandem's lists while
  hidden games are hidden, but its files stay where they are.
- Crashes and bug reports: when Tandem crashes it notes when, its version, the memory used, where in the code and the first
  line of the error in `no_backup/crashes.txt` (`crashes-monitor.txt` for its Monitor), the last three each. That line can
  name a game, a file or an address; no other app can read it and no backup takes it. A bug report
  (`files/reports/`, the last three) is made only when you ask, holds those notes, why Android says Tandem ended,
  its settings, how large things on the home are drawn with the last twenty things that happened there (an app or a game
  opened, the rows changed; never which) and the seconds between them, what kind of thing had the highlight last, and its
  own log, and is redacted first (`Redactor`). Nothing is sent unless you share it.
- Sizes on the home: when a widget, tile or dock icon is drawn at another size than it has, Tandem notes it in
  `no_backup/sizes.txt`: the date and time, its version, the device's maker and model, the sizes, what kind of widget it
  is, what kind of thing had the highlight last and how long ago, what its layers held, the size and density of the
  window it was in, which display that is on, whether the window had the focus, its state and when that last changed,
  whether Tandem built it anew and whether that put it right, the home's settings that bear on it, and the last twenty
  things that happened to the home (an app or a game opened, the rows changed) with the seconds between them. It never
  says which: no name of a game, an app, a file, a theme or a person. The last ten notes are kept until newer ones take
  their place or Tandem is uninstalled. No other app can read them and no backup takes them. They leave only in a bug
  report you share.
- Game details: Tandem's private `library.json`.
- Your own statuses, your ratings and how far you are in a game, which can be your own words (`data/OwnStore.kt`): Tandem's
  private `own.json`. It is in Tandem's backups under game data, so any app with storage access can read it there. Never sent.
- The last 40 apps opened from Tandem, with when each was last opened (`data/AppsOpened.kt`): Tandem's private
  `apps-opened.json`, for Lately in All apps. In none of Tandem's backups nor Android's cloud backup; only a direct transfer to
  your own new device takes it. Never sent.
- Journal notes (`journal.json`) and play sessions (`sessions.json`): in Tandem's backups under game data. The game started last,
  and when (`started.json`): in none of them.
- Play next (`data/PlayNextStore.kt`): your list (games, and notes in your own words) and what you said Not now to, until when:
  `playnext.json`, in Tandem's backups under game data; copies of the list in `playnext-list.json` and, from an older Tandem,
  `widgets.before-list.json`, in no backup. Never in a shared look, never sent.
- Archived games (`data/ArchiveStore.kt`): name, system, each file's path, size and date, and where the PC's copy is:
  `archive.json`, in Tandem's backups under game data. Those still waiting: `archive-jobs.json` in the no-backup storage.
- The home and your choices: `icon-grid.json`, `home.json`, `widgets.json`, `extras.json`, `systems.json`, `app-prefs.json`,
  `controllers.json`, `tools.json` and `setups.json` (saved setups, with the look), in Tandem's backups; `setups.json.unread` (the last
  file of setups that couldn't be read, kept before it was replaced), `icon-grid-undo.json`, `cocoon-undo.json` and `handbook.json` (the place in each page) are in none. They can name games, apps and folders.
- What was found on the device, in none of Tandem's backups and never sent: `scan-cache.json`, `covers.tsv`, `cover-shapes.tsv`, `cutouts.txt`,
  `downloaded-media.txt`, `media-sources.tsv`, `scrape-marks/`, `details-tried.tsv`,
  `app-games/`, `system-storage.json`, `widget-cache.json`, `taken-back.json`
  (details other apps gave that you turned off) and the LaunchBox database (`launchbox/`).
- The Monitor: `monitor/` (settings, the last middle-button press, the last error) and `monitor-root-refused`. The settings, buttons included, and the
  handheld's model are in Tandem's backups with the systems (`monitor.json`); the rest is in none.
- In the no-backup storage: `saves.json` (saves kept on the PC: on or off, each game's last sync, the emulator's user),
  `performance.json` and `game-sound` (what to put back after a game), `device-access` (the way you chose),
  `access-told` (that you were told of the handheld's own access; also in the settings),
  `access-given/` (which of Android's permissions Tandem has had, so that one you take away stays away),
  `emulators.json` and `emulators/` (what you asked for), and `iidb-key` (sealed by a key in the Android keystore).
- Music (`data/MusicStore.kt`, `music/MusicLib.kt`): Tandem's private `music.json` has the folders the user added, favorites and the last song
  (title, artist, album, file path), and for each game the album and the levels chosen. It is in Tandem's backups under game data,
  so its titles and paths can be read there by any app with storage access. The song index (`music-index.bin`) is in the
  no-backup folder and the covers (`music-covers/`) in the cache: in no backup, made again when needed. All files access is
  also what reads the music folders. Nothing of it is sent anywhere.
- This week (`data/WeekBoard.kt`, `WeekPicks.kt`): worked out on the device from the library's details, play history,
  statuses, HowLongToBeat times already scraped and achievements already cached; it makes no network call of its own,
  and the taste profile is counted each time, never stored. Hidden games never take part, revealed or not. Its state
  (the switch, a salt made once on the device, not-for-me keys, what showed in the last eight weeks, this week's
  re-rolls) is Tandem's private `week.json`: in Tandem's backups under game data, never in a shared look.
- Account details (ScreenScraper login and developer credentials, IGDB client ID and secret, SteamGridDB key):
  Tandem's private `scraping.json`; the RetroAchievements key in `achievements.json` and the Steam Web API key in
  `steam.json` next to it. Passwords, keys and secrets are sealed there (`data/SecretSeal.kt`): AES-256-GCM, bound to
  their file and field, under a random key that is itself sealed by a key held in the Android keystore (`secrets.key`
  in the no-backup storage). Only user names stay readable. Where a handheld's keystore doesn't work, that random key is
  kept unwrapped in the no-backup storage, which other apps cannot read. Values from an older Tandem or a backup with
  keys are sealed the first time they are read. They are left out of the backups Tandem writes to `ROMs/tandem/backup`, because that folder is on shared storage,
  unless the user switches on **Account keys and logins** when backing up. They are never in Android's cloud backup
  (which takes nothing of Tandem's) or a device transfer.
- A cache of libretro folder listings in Tandem's cache folder (safe to clear at any time).
- Cover addresses for the Discord status: the box art's public address in `library.json` (`coverUrl`, set by a
  scrape), and the ones looked up for the Discord status in `discord-covers.json` in the cache folder.
- The Discord refresh token (only after connecting Discord, in builds with Discord's SDK), sealed the same way:
  `discord.json` in Tandem's no-backup storage (`noBackupFilesDir`), so it is never in Tandem's backups, Android's backups or
  device transfers. Disconnect deletes it and revokes it with Discord.
- The private mode PIN as a salted PBKDF2 hash, with the count of wrong tries (`private-pin.json`), and what Tandem
  changed to go offline for a hidden game (`offline.json`, only while it is offline): both in the no-backup storage,
  never in any backup.
- The LaunchBox index (only your systems) in Tandem's private `launchbox/` folder. "Download again" on the
  LaunchBox card rebuilds it.
