# System: memory and storage

**System** shows what is running on your handheld and what fills its storage, and lets you close apps and delete
files. It's handy when something you opened outside Tandem keeps running: Tandem's Resume page only knows the games it
started, System sees everything.

Open it with <kbd>A</kbd> on the **Storage** or **System monitor** widget (each opens its own tab), from **Start ›
Memory & storage**, or search for it (<kbd>X</kbd>, then "system", "ram" or "storage"). It isn't on the home grid by
default: <kbd>Y</kbd> on an empty spot › **New ›** › **Tandem app…** puts it there.

<kbd>L1</kbd> and <kbd>R1</kbd> switch between the three tabs: Memory, Storage and **Monitor**, [Tandem Monitor](monitor.md) (the real frame rate and what holds a game back). The bottom screen shows the highlighted app or file, or a
breakdown of the whole tab; on Monitor, a live glance at free memory, the apps holding the most and free storage.

System sees other apps through [device access](resume.md), the same way Resume does. Without it, Memory shows only Tandem and
Storage can't measure apps and emulator data; both say so.

## Memory

![System on the Memory tab: a ring saying 60% in use and 4.9 GB free of 12 GB, a graph of the last minute, used, cache and swap; on the right what is running: Coral Quest in the background, Tandem in front, Android itself and two apps.](../../site/assets/screenshots/guide/system-memory.webp "Memory")

- **Free memory** is what apps can have right now (Android's own "available" figure, cache it can hand back included).
  The graph shows the last minute. It updates about once a second while you use Tandem and pauses once you leave it
  alone, so it costs nothing in the background.
- **The list** is every running app, biggest first: games and emulators with their game's art, apps you opened
  outside Tandem, and Android's own services. Each shows whether it is **In front**, **Running** (seen or heard, like
  music), **Background** or **Cached** (kept only so it opens faster).
- **The sizes** are each app's fair share: what several apps use together is split between them, so the list adds up to
  what is really in use. **System core** is what Android's kernel and drivers hold, which belongs to no app. Measuring
  takes up to a second, so it is done when the page opens and then about once a minute; <kbd>Select</kbd> measures again.
- <kbd>A</kbd> brings an app back to the front, in its own window.
- <kbd>Y</kbd> closes it. Press it twice: closing a game loses anything not saved.
- <kbd>X</kbd> closes every background app that isn't a game or an emulator. Apps you're using (in front, playing
  music) stay open.
- A lock marks what Tandem never closes: Tandem itself, Android's own parts (System UI, Google Play services, Shizuku),
  your keyboard and your Home app. The bottom screen says why.

## Storage

![System on the Storage tab: 113 GB free with a colored bar and a list of what fills it (Games, PC games, Art & videos, Emulator data, Tandem); on the right the Places: Internal storage, ROMs, Largest files, Emulator caches and Old shader caches, each with its size.](../../site/assets/screenshots/guide/system-storage.webp "Storage")

- **Free space** and a bar of what fills the rest: **Games** (your game folders, by system), **PC games**, **Art &
  videos** (what Tandem downloaded), **Emulator data**, **Tandem**, **Apps** and **Other**. <kbd>A</kbd> on one goes
  where its space is.
- Sizes are measured in the background while the tab is open and kept for next time. <kbd>Select</kbd> measures again.
- **Places**: your whole storage and your games folder to browse, **Largest files**, **Emulator caches**, **Old shader
  caches** (not used for 30 days) and **Tandem's cache**.
- **Browsing**: folders first, with their sizes as they are measured. <kbd>A</kbd> opens a folder, <kbd>B</kbd> goes
  back, <kbd>X</kbd> sorts by size, name or date.
- **Deleting**: <kbd>Y</kbd> › **Delete…**, then hold <kbd>A</kbd>. The question says what goes and how much space it
  frees. A game's file is deleted the way **Delete game** does it, so it leaves your library with its parts.

Some things can't be deleted here: your whole storage, a games folder Tandem reads (or a folder holding one), Android's
own folders (DCIM, Download and the like: what's in them can go), Tandem's own data, and anything apps keep in
`Android/`, except emulator caches. Clearing a cache asks once more: the emulator builds it again, so a game may stutter
a little the first time after.
