# Android apps

Your other apps live in the dock, **All apps** (the last dock tile), search results, widgets and, on the icon grid, as tiles of their own. They behave the same everywhere: they open on the screen you chose, and <kbd>Y</kbd> on any of them opens the same menu.

## The app menu

Press <kbd>Y</kbd> on any app to open it, move it, rename it or hide it.

| Action | What it does |
| --- | --- |
| Open | Opens the app on its screen (shown on the right) |
| Open on the top screen / Open on the bottom screen | Opens it on the other screen this once |
| Always open on | Default, Top screen or Bottom screen; <kbd>A</kbd> shows the three, <kbd>◀</kbd> / <kbd>▶</kbd> step through them |
| Add to home / Remove from home | Puts the app on the icon grid, or takes it off |
| Pin to dock / Unpin from dock | The same for the dock |
| Rename | A name of your own; clear it to go back to the app's name |
| Choose icon | A picture from Tandem's Files or Gallery, or a system icon from your theme packs |
| Treat as game | Adds the app to the Android Games system (play time, artwork, Continue playing) |
| Hide from drawer | Keeps it out of All apps |
| App info, Uninstall… | Android's own screens |

The dock's menu can also move the app left or right. Names and icons you choose show everywhere the app shows, Android Games included.

## All apps

Every app you have, in one place of its own: the last tile on the dock. The app you are on stands large on the other screen.

- **Search** at the top (or <kbd>X</kbd>) opens the on-screen keyboard; the list narrows as you type.
- **Pinned** and **Lately** come first, then the rest in groups: video and music, web and social, emulators and more.
- **Show hidden apps** appears once you have hidden one; hidden apps show faded until you switch it off again.
- When a search finds nothing, one button clears it (or shows hidden apps, when a hidden one matches).

## Choosing a screen for apps

Without a choice of its own, an app opens on the screen you start it from:

- touched on the bottom screen, it opens on the bottom screen; touched on the top one, on the top;
- with the controller, it opens on the screen the library is on (the bottom one while the screens are swapped).

To change that:

- **Settings › Two screens › Apps open on** sets another default (Top or Bottom) for every app.
- **Always open on** in an app's menu overrides both.

Games keep their own rules: an Android game opens on the screen set for the game (<kbd>Y</kbd> › **Edit** › **Play** › **Start on**), else the one set in its app menu, else its system's.

### Moving an open app

Android brings an app that is already open back on the screen it is on, so moving it takes one of these:

- **Hold Back** for a moment (about 0.6 s) while the app is in front. It moves to the other screen and opens there from then on; hold Back again within 10 seconds to undo both. A short press is an ordinary Back.
- On the bottom screen's own panel (shown when the library can't be, see below), tap **Move *app* here**.
- **Open on the top screen** (or **bottom screen**), or a screen you chose, moves the app over if it was open on the wrong one.

Moving is a **swap**. An app moved up puts what was on top on the bottom screen: another app moves down, and Tandem's library shows down there, ready to use. Moved down, the app brings the library back on top.

> [!IMPORTANT]
> Moving needs [device access](resume.md), and holding Back needs the Controller Home button service (**Settings › Controls › Connected controllers**).

Games are never moved by holding Back unless **Settings › Two screens › Hold Back to move** is set to **Apps + games**; **Off** switches the shortcut off.

### The library on the bottom screen

While an app has the top screen, the bottom screen shows Tandem's library (Tandem must be the Home app). Touch it to take the controller there.

- What you start from it follows the usual rules: a game takes the top screen over the app, and an app opens on the bottom screen unless its own screen is set to Top.
- **Hold Back** swaps back, and <kbd>Home</kbd> puts everything back as usual.
- Without the library (Tandem isn't running) the bottom screen offers **Back to Tandem**, which moves the app down rather than closing it, and **Android apps**.

## Where it is kept

Per-app choices are kept in `app-prefs.json` next to Tandem's other data. **Settings › Tandem › Your data › Back up** saves them with **Systems & emulators**.
