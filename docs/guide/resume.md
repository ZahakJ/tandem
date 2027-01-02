# Resume and Shizuku

Tandem can bring a running game back instead of starting it over. This needs [the handheld's own device access](#the-handhelds-own-device-access) or Shizuku; without either, games start fresh, as in most frontends.

## What resume does

Leave a game, browse a little, come back to exactly where you were.

Press <kbd>Home</kbd> mid-game, look around, then pick the same game again: if it is still open in its emulator, Tandem brings the emulator back to the front exactly as you left it.

- A highlighted game that is still running shows a **● Running** badge, and the <kbd>A</kbd> hint says **Resume**.
- A resume is quick: a short zoom instead of the whole launch animation, and no "close the running game?" question, since nothing gets closed.
- A resume counts toward play time, but not as a new play.

## Why it needs access

Android doesn't let apps see which other apps are running. [Shizuku](https://shizuku.rikka.app/) lets an app you allow run a few commands with `adb`-level rights.

<details>
<summary>The commands resume uses</summary>

- `ps -A -o NAME` and `dumpsys activity activities`, to see which emulators have a game open.
- `am force-stop <emulator package>`, to close an emulator before switching games (see [How Tandem decides](#how-tandem-decides)).

</details>

### What counts as running

A game counts as running only while its emulator has a window open, in front or in Recents.

- For emulators with a separate game screen (Eden, Azahar, Dolphin, Cemu, DuckStation, AetherSX2, melonDS, Winlator), that game screen must be open; their menu alone doesn't count.
- A process Android keeps around after you close a game is never shown as running or asked about.

## The handheld's own device access

Some handhelds have a way in built by their maker; the ones from AYN and Retroid do. There, everything on this page works without Shizuku: there is nothing to install.

It is off until you turn it on, in setup or in **Settings › Playing › Playing › Device access**. Setup shows what your handheld gets from it before it asks: resuming games, screenshots and clips, the volume of a game beside your music, Wi-Fi and Bluetooth switches and, on AYN handhelds, performance for each game. A line under them names the rest, and <kbd>Y</kbd> shows the full list.

| Choice | What it means |
| --- | --- |
| **Built in** | Shown only where the handheld has it. Tandem first says what it allows, then asks. |
| **Shizuku** | The app described below. If you already use it, nothing changes until you choose. |
| **Off** | Games start fresh, and the features below are unavailable. |

![Settings › Playing: the Device access row with Built in, Shizuku and Off, Built in chosen, and beside it what device access lets Tandem do.](../../site/assets/screenshots/guide/device-access.webp "Device access")

Tandem starts a small helper of its own that does only a fixed list of things and answers no other app. Choose **Off** and it stops at once.

With **Built in**, a game also has a volume of its own: turn it down, or all the way to nothing to hear only your music. It counts for the game in front and is back to normal when the game closes, when Tandem stops or when you choose **Off**. In a few Android games, short effects can't be turned down this way.

**If you already use Shizuku** on such a handheld, Tandem tells you about **Built in** once, at the end of What's new after an update. **Switch** shows what it allows and asks; **Not now** leaves everything as it is, and it isn't mentioned again. While a game's volume isn't available, the companion's [music page](music.md) says **Needs built-in access** in its place; choose that row to turn it on without leaving the game.

- **Restart the handheld**: the maker's service gave no answer. Restart to try again; Shizuku works meanwhile.
- **Not available**: the handheld's software doesn't allow it, for example after a system update. Use Shizuku instead.

## What Shizuku is used for

Resume is the main reason, but once Shizuku or the handheld's own access is on, other features use it too. Without it, each of these is simply unavailable (its setting says **Needs device access**), and everything else works.

| Feature | Without device access |
| --- | --- |
| [Resume](#what-resume-does), the **● Running** badge, the game switcher | Games start fresh |
| **Close previous game**, **Ask before closing**, **Close game** on the companion | Games are never closed by Tandem |
| The companion's **Screenshot**, and **+ Screenshot** in [Notes](notes.md) | No screenshots from the bottom screen |
| The companion's **Clip** starting without a permission prompt | Android asks for the microphone and screen capture |
| The [Deck](ayn-thor.md#while-you-play) keyboard and trackpad | The Deck says **Needs device access** |
| [Performance profiles](ayn-thor.md#performance-profiles) on AYN handhelds | The rows say **Needs device access** |
| [Moving apps](apps.md#moving-an-open-app) between screens by holding Back | Not available |
| [Play with a controller](controls.md#play-with-a-controller-passthrough) (or root) | A new controller needs mapping in each emulator |
| Wi-Fi, Bluetooth and Airplane tiles switched in place in Quick settings | The tiles open Android's settings page |
| Allowing notification access and Do Not Disturb access for itself | You allow them in Android's settings |
| Installing a Tandem update without a question | Android asks you to confirm |
| Giving itself Eden Duo's control permission for the **Game screen** button | Tandem can't grant it to itself |
| [Peanuts Native](switch.md#peanuts-native): native Switch games and **Build native version** | Switch games play in Eden Duo or Eden |
| A companion app's **Close it with the game** | The app stays open |
| **Hidden games offline** ([private mode](privacy.md#private-mode)) | Not available |
| **Pause in sleep** (needs the handheld's own access, or Shizuku running **as root**) | Games keep running while the screen is off |
| The [Switch save sync](switch.md#one-save-across-eden-duo-and-peanuts-native) (needs the handheld's own access, or root) | Each app keeps its own save |

## Setting up Shizuku

Not needed where the handheld has its own access. A one-time setup, plus a quick restart of Shizuku after each reboot.

1. Install Shizuku and open it.
2. Start it. Without root, use **Start via wireless debugging** and follow its pairing steps (Wi-Fi is needed to start it, not to keep it running).
3. Allow Tandem: on Tandem's setup screen (**Allow device access?**) if Shizuku is already running, or later in Shizuku's list of authorized apps.
4. **Settings › Playing › Playing › Device access** shows **Shizuku** once it works.

> [!IMPORTANT]
> Shizuku doesn't survive a reboot on most devices: start it again after restarting.

## How Tandem decides

What happens when you start a game while another one is still open.

An emulator holds one game at a time, whatever the system: RetroArch runs every core, and GameNative or Winlator run every PC game. Games in **different** emulators can stay open side by side.

When you press <kbd>A</kbd> on a game, Tandem:

1. Checks whether the game's emulator is running.
2. If it is, and the last game Tandem started there is this one, brings it to the front. That is a resume.
3. If it is running a **different** game, closes the emulator first, then starts the new game. Some emulators ignore a new game while another is open, so this is the only reliable way to switch.
4. With **Close previous game** on, also closes every other running emulator.
5. Otherwise, starts the game normally.

> [!WARNING]
> Steps 3 and 4 close emulators the way Android's **Force stop** does. Anything unsaved in those games is lost.
> Save first, or use the emulator's save states.

### Close previous game

**Settings › Playing › Playing › Close previous game** (on by default) closes other emulators when you start a game, so a game left in the background doesn't use memory and battery. Turn it off to keep games in different emulators open; the [game switcher](controls.md) (hold <kbd>Select</kbd>) lists them.

### Tandem asks first

Before closing a game it started, Tandem asks. If a game Tandem started is still running and starting the one you picked would close it, a question names the running game (or each of them, with cover and session time):

| Button | What it does |
| --- | --- |
| **Resume** the running game (highlighted first) | Goes back to it. Nothing is closed. |
| **Close and start** the new game | Press <kbd>A</kbd> twice. The running game is closed and the new one starts. |
| **Cancel** (<kbd>B</kbd>) | Back to the library. |
| **Don't ask again** (<kbd>Y</kbd>) | Stops asking. Nothing is closed this time; press <kbd>A</kbd> again to start. |

This applies wherever you start a game: grids, search, collections, Play next, the Start panel, the game switcher and widgets. **Settings › Playing › Playing › Ask before closing** brings the question back or turns it off.

<details>
<summary>When Tandem closes without asking</summary>

Tandem only asks about games it started itself, since only those can have progress to lose.

- An emulator you opened on its own, or restarted since Tandem started a game in it, is closed quietly without a question: its menu or settings have nothing to save.
- When the game's file has been deleted since, the question names the emulator instead, so it never names a game that isn't really there.
- In private mode a hidden game is shown only as **A hidden game is still running**.

</details>

## Troubleshooting

**The badge never shows.** Look at **Settings › Playing › Playing › Device access**. If it says **Off** though you use Shizuku, Shizuku isn't running or Tandem isn't allowed in it.

**The game restarted anyway.** Android may have closed the emulator in the background to free memory, or the emulator quits when you leave it; check its settings for a "pause in background" option.

**A game left in a small window.** An app that shrinks to a picture-in-picture window when you press <kbd>Home</kbd> (Moonlight, with that setting on, keeps a [streamed game](streaming.md) connected this way) is still running. Pressing <kbd>A</kbd> on its game opens the window back up to the full screen; nothing restarts.

**It resumed the wrong thing.** Tandem only knows the last game it started in that emulator. If you opened another game from inside the emulator, close the emulator and pick the game again.
