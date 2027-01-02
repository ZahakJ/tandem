# Getting started

Install Tandem, point it at your games, and answer a few questions on first launch. It takes a few minutes.

## What you need

Four things, and only the first three are required.

- An Android handheld running **Android 11 or newer**. Tandem is designed around dual-screen devices like the AYN Thor, and works on a single screen too.
- Your games, in any folder on the device or an SD card (see [below](#put-your-games-in-place)).
- The emulators you want to use, installed and opened once. The ones Tandem knows out of the box are listed in [Systems and emulators](platforms.md#what-comes-built-in).
- Optional, except on AYN and Retroid handhelds, which don't need it: [Shizuku](https://shizuku.rikka.app/), if you want games to [resume](resume.md) where you left them.

> [!NOTE]
> Tandem doesn't come with games, BIOS files or emulators. It gets an emulator only when you ask, straight from its maker, and games only from your own PC, if you connect it.

## Install the app

- **GitHub Releases.** Download the newest `tandem-<version>.apk` from the [releases page](https://github.com/ZahakJ/tandem/releases/latest) on your handheld and open it. Android asks once whether your browser or file manager may install apps; allow it.
- **Obtainium.** [Obtainium](https://obtainium.imranr.dev/) installs apps straight from GitHub and keeps them updated. Tap **Add app**, paste `https://github.com/ZahakJ/tandem`, and tap **Add**. It then tells you when a new release is out.

Every release APK is signed with the same key, so updates install over the old version and keep your data.

### Software updates

Installed from GitHub Releases, Tandem keeps itself up to date, and **nothing installs until you say so**.

Every few hours while Tandem is open, it asks GitHub for the number of its latest release (nothing else is sent). When a newer one is out:

- a message says so once (**Tandem 0.6.1 is out · open Start to update**), never over a game;
- a quiet **Tandem 0.6.1 is out** row waits in the Start panel until you update.

![The Start panel with a row saying a new Tandem is out.](../../site/assets/screenshots/guide/update-start-row.webp "A new version in the Start panel")

To update:

1. Press <kbd>A</kbd> on that row to see what's coming: the jump from your version to the new one, the download's size and the day it came out, and the release notes. If the release has pictures, they show beside the notes: <kbd>L1</kbd> and <kbd>R1</kbd> (or a swipe) walk them. <kbd>▲</kbd> <kbd>▼</kbd> scroll the notes.
2. Choose **Update** (or **Not now**).
3. Tandem downloads the APK, checks it, and installs it. With [device access](resume.md) on, it installs straight away; otherwise Android asks once to allow installs from Tandem, then to confirm.

Tandem restarts on the new version with your data as it was.

**Checking by hand.** In **Settings › Tandem › Updates**, <kbd>A</kbd> on **Updates** asks GitHub at once and shows where things stand: *Up to date*, *0.6.1 available* (<kbd>A</kbd> opens the notes and Update), the download's progress, or what went wrong.

![Settings › Tandem › Updates: Updates highlighted, with Check automatically and What's new under it.](../../site/assets/screenshots/guide/about-updates.webp "Updates in Settings")

<details>
<summary>How the download is checked, and turning the automatic check off</summary>

Before installing, Tandem checks the APK against the release's `SHA256SUMS` and against Tandem's own signing key, so only a genuine release goes in.

Switch **Settings › Tandem › Updates › Check automatically** off and Tandem never asks GitHub by itself: no message, no Start panel row, and it updates only when you press <kbd>A</kbd> on **Updates** and then **Update**. Private mode skips the automatic check too.

You can also update by hand: download the new `tandem-<version>.apk` from the [releases page](https://github.com/ZahakJ/tandem/releases/latest) and open it, or let [Obtainium](https://obtainium.imranr.dev/) do it. Builds made without the updater have none at all.

</details>

### What's new after an update

The first time you open a new version (0.14, 0.15, 0.16…), Pip shows what it brought: a few slides on the top screen, each with the new thing running live on sample systems and a line or two about it. The bottom screen lists the slides with the one on show lit.

- <kbd>◀</kbd> <kbd>▶</kbd>, <kbd>L1</kbd> <kbd>R1</kbd> or a swipe go back and forth (in Arabic, <kbd>◀</kbd> is the next slide); <kbd>A</kbd> is **Next**, then **Let's play!** on the last one; <kbd>B</kbd> closes it. A tap on a dot or on a name on the bottom screen goes straight there.
- It shows once per version. A bug-fix update (0.9.1, 0.9.2) shows nothing new; if you skip versions, you see only the one you now have. A new install skips it (its first setup is the tour).
- **Settings › Tandem › Updates › What's new in …** (your version) shows it again whenever you like, and **Show what's new** (next to it) turns the automatic one off.
- With **Reduce motion** on, the slides swap with a fade and the pictures hold still.

## Put your games in place

Your games can stay where they are. You point Tandem at the folder during setup, and it can be called anything and laid out any way.

The usual layout is a folder per system, and the names are forgiving (`n3ds`, `3DS`, `Nintendo 3DS` and `3DS ROMs` all work):

```text
Games/
├─ 3DS/           Nintendo 3DS
├─ nds/           Nintendo DS
├─ Switch/        Nintendo Switch
├─ GBA/           Game Boy Advance
└─ PlayStation 2/
```

Other layouts work too:

- **One system's folder** (`Games/3DS`) on its own.
- **Everything mixed in one folder.** A file only one system plays (`.3ds`, `.nsp`, `.gba`, `.sfc`…) is found wherever it is. Disc images and archives (`.iso`, `.chd`, `.zip`…) need a folder named for their system.
- **Subfolders** inside a system folder (for example `3DS/RPG/`) show up in Tandem as folders, up to three levels deep.

The full list of names and file types per system is in [Systems and emulators](platforms.md#what-comes-built-in).

> [!TIP]
> Games in more than one place, or on an SD card? Add each folder in **Settings › Library & art › Game folders**. Their games join the same systems. See [Your own games folder](library.md#your-own-games-folder).

<details>
<summary>The ROMs folder, and what is never taken for a game</summary>

`ROMs` at the top of internal storage (`/storage/emulated/0/ROMs`) is Tandem's own folder, where it keeps its data. It is always read for games too, in the folder-per-system layout only (`ROMs/3ds`, `ROMs/switch`…; loose files in `ROMs` itself are not games). If you already use ES-DE or Cocoon, your games are probably there already.

Folders of updates, DLC, patches or mods are never taken for games.

</details>

Artwork is optional. If you have scraped art before with another frontend, it is most likely in `ROMs/downloaded_media/`, and Tandem uses it as it is; coming from Cocoon, the first scan also brings over the art its gamelists point to. [Your library](library.md#artwork) explains which folders it reads, and [Get artwork](#get-artwork) below fetches the rest.

## First launch

A spark of light opens into Tandem's name, with one line under it: press <kbd>A</kbd> to begin. <kbd>◀</kbd> <kbd>▶</kbd> change the language there, on both screens at once.

Then it asks one question at a time, on the lower screen of two, or beside your home on one. You see only the ones your handheld needs.

- <kbd>A</kbd> chooses the highlighted answer, <kbd>B</kbd> goes back a question.
- **Not now**, or <kbd>Y</kbd> where it is shown, goes on without an answer.
- <kbd>Start</kbd> leaves the rest for later. **Finish setup** in the Start panel goes on from there. If Tandem is closed half way, it opens again at the same question.

### The questions

1. **Allow Tandem to read your games?** Android opens **All files access**: switch Tandem on, then press <kbd>B</kbd> to come back.
2. **Use the ROMs folder for your games?** Android shows the folder: tap **Use this folder**, then **Allow**. **Choose another** if your games are elsewhere. Some emulators (Eden, Cemu and melonDS among them) only open games shared with them this way.
3. **Bring over your Cocoon home?** Only when Tandem finds a Cocoon backup. It brings the layout, theme and dock, and Settings can undo it.
4. **Choose your layout and theme**: Icon grid, Shelves, Orbit or Minimal, and six themes. Your own home changes as you move, and <kbd>A</kbd> keeps it. **Settings › Make it yours** has all the others.
5. **Download covers for your games?** About 105 MB, best on Wi-Fi, with no account. It goes on behind the next questions. [Get artwork](#get-artwork) has more.
6. **Get emulators for your games now?** Each system has one that suits your handheld. <kbd>A</kbd> on a system shows the others, and **None**. Each one is downloaded straight from its maker, inside Tandem, and Android asks before it installs. RetroArch also needs a core for each system: see [Get emulators](platforms.md#get-emulators).
7. **Allow device access?** The rows under it are what your handheld gets from it, and the line below them is what else it allows; <kbd>Y</kbd> shows the full list where the access is built in. On AYN and Retroid handhelds, and wherever Shizuku is running. [Resume and Shizuku](resume.md) says what it does.
8. **Which panel opens while you play?** On AYN and Retroid handhelds: the maker's panel or Tandem's.
9. **Use Tandem as your Home screen?** <kbd>Home</kbd> then always brings you back to Tandem. Android asks you to confirm.

![The top screen during the first setup: the home itself, as an icon grid of made-up games.](../../site/assets/screenshots/guide/setup-layout.webp "The first setup: your own home changes as you choose")
![The lower screen: Choose your layout and theme, with four layouts, six themes and the buttons OK, Back and Finish later.](../../site/assets/screenshots/guide/setup-layout-bottom.webp "The question on the lower screen")
![The same question on a handheld with one screen: the home beside it, and the layouts and themes in a panel.](../../site/assets/screenshots/guide/setup-layout-one.webp "On one screen, the question stands beside your home")

Tandem scans your folders while you answer. The first time, it also looks for ES-DE gamelists and Cocoon backups and brings over what it finds: titles, descriptions, genres, favorites, play time and artwork paths. Artwork in ES-DE's own folder is used where it is. A message from Pip tells you how many games it updated. [Importing](importing.md) has the details.

Nothing here is final: every answer is in Settings too, and **Settings › Tandem › Run setup again** asks them all once more. Nothing changes until you choose it.

## Get artwork

You can get most box art, logos and descriptions without an account.

> [!TIP]
> **Art with no account:**
>
> 1. **Settings › Library & art › Set up sources › LaunchBox › Download** (a one-time download of LaunchBox's index, about 105 MB).
> 2. **Settings › Library & art › Scrape library › Start scraping**.
>
> It is the closest thing to Cocoon's zero-setup scraper: no account, no key, and games are looked up on the handheld.

That gives most systems box art, logos, hero art, screenshots and descriptions. For more, free keys of your own for SteamGridDB (best for PC and Switch) and IGDB are optional, and so is iiDB with an iiSU account (it also brings the clips for **Game soundbites**). [Artwork and scraping](scraping.md) has every step, a worked example, and what to do when a scrape finds nothing.

<details>
<summary>Why Tandem can't come with keys built in</summary>

Each service hands keys to a person under terms that don't allow publishing them, and anything built into an open-source app can be read by anyone.

</details>

## Finding your way around

A quick tour of the two screens and the buttons you'll use most.

The top screen is your library. How the home screen looks depends on the layout you picked (see [Home layouts](themes.md#home-layouts)); the Shelves home has up to three rows:

- **Continue playing**, the games you played most recently (a game still running comes first).
- **Systems**, one card per system that has at least one game.
- **Collections**: [This week](library.md#this-week) first, then Playing, Backlog, Finished, Favorites, Most played, Recently added, Never played and Genres. A collection appears once it has something in it.

![The top screen: Tandem's home as an icon grid, with a Last played card for Coral Quest beside the tiles of systems and apps, Super Nintendo highlighted, the system bar's round buttons in the middle of the top and a dock of apps along the bottom.](../../site/assets/screenshots/home-top.webp "Top screen: the home screen, here in the icon grid layout")
![The bottom screen at the same moment: a big Super Nintendo tile with its game count and play time.](../../site/assets/screenshots/home-bottom-system.webp "Bottom screen: details for what is highlighted")

The bottom screen shows details for whatever is highlighted. The basics:

| Button | What it does |
| --- | --- |
| D-pad or left stick | Move the highlight |
| <kbd>A</kbd> | Open, or play the highlighted game |
| <kbd>B</kbd> | Go back |
| <kbd>Y</kbd> | The highlighted game's menu |
| <kbd>X</kbd> | Search |
| <kbd>Start</kbd> | The Start panel, where Settings is |

The [controller reference](controls.md) lists every button.

Along the top of most screens runs the **top bar**: where you are, a **✦ Scraping** pill while a scrape runs, **● 2 open** while games are running (the [game switcher](controls.md#the-game-switcher)), the games view chip inside a system (and **★ Stats** and **◐ Quick** if you turn them on), the battery and the clock. Press <kbd>▲</kbd> to reach it and <kbd>▼</kbd> to go back to the page. (The icon grid has no top bar: it gives its icons the whole screen.) On the home screen the **system bar** sits in the middle of the top bar, or of the icon grid's caption strip: round buttons for the Plaza, Achievements, Journal, Gallery and Play next, with a preview of the highlighted one on the other screen (see [The top bar](controls.md#the-top-bar)).

![The Y menu on Coral Quest: Play, Favorite, Status, Your rating, Add to your list, Notes, Play time, Hide this game, Edit and Customize this…](../../site/assets/screenshots/guide/game-menu.webp "Y on a game")

To play, highlight a game and press <kbd>A</kbd>. Tandem starts it in the system's emulator. When you come back to Tandem (with <kbd>Home</kbd>, or by quitting the emulator), your place in the library is just as you left it.

## Next steps

- On an AYN Thor? [Setting up on the AYN Thor](ayn-thor.md) has device-specific tips.
- What every setting does, with its default: [Every setting](settings.md).
- Artwork for your games: [Artwork and scraping](scraping.md).
- Add a system or a different emulator: [Systems and emulators](platforms.md).
- Switch games in Eden Duo and Peanuts Native, with one save: [Switch games](switch.md).
- Make games come back where you left them: [Resume and Shizuku](resume.md).
- Make a character and meet other Tandems as you bump into them: [Bump and the Plaza](plaza.md).
- Something not working: [FAQ and troubleshooting](faq.md).
