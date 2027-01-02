# Device access

How Tandem does what Android keeps from ordinary apps: seeing and closing running games, screenshots, the radios, the
performance modes, saves in other apps' folders. The player's side of it is in [the guide](guide/resume.md).

There are two ways, and one place that decides between them (`access/Access.kt`):

- **The handheld's own.** AYN and Retroid ship a system service that runs a command as root for any app that asks.
  Tandem uses it for one thing: starting its own helper.
- **Shizuku**, as before, on any handheld.

Features never pick a way. They ask `Shell.ready()` ("can I?") or `Shell.root()`, and call `Shell.run`, `Shell.spawn`,
`Shell.su`, `Shell.asRoot` or `Access.service(name)`. A new use of either way needs a row in the table below and, for the
helper, an entry in `access/Rules.kt`; without one the helper refuses it and `RulesTest` is the place to say so.

## Consent

- Nothing is used until the player turns it on, in setup or in **Settings › Playing › Playing › Device access**, after
  reading what it allows. Being on such a handheld, or updating Tandem, turns nothing on.
- The choice is kept in `noBackupFilesDir`, so no backup and no transfer brings it to another handheld.
- Without a choice everything is as it was: Shizuku, where it allows Tandem.
- With the handheld's own chosen, or Off, `su` is never asked for either. From Off, nothing goes to Shizuku without a question.
- Turning it off (`Access.leave`) first lets a paused game go on and gives AYN its panel back, for a few seconds at most.

## One yes

The yes to device access covers what Tandem needs of Android for itself: nobody is sent to Android's settings for it, or asked
twice (`access/OneYes.kt`, `ui/OneYesAsk.kt`).

- It is switched on when a chosen feature needs it, and only that: showing over apps, Do Not Disturb, notification access,
  and the accessibility service that hears a picked button. Then it is read back. If it isn't on, Android's page opens.
  Brightness and the speed settings need nothing of the kind: the helper sets them.
- Without device access, a handheld that has its own is asked about that first, with Android's page beside it.
- The list of accessibility services belongs to every app. `A11yHeal.put` reads it fresh, watches it while the shell writes,
  and puts back what another app wrote in between. Taking Tandem's out is done by the service itself
  (`disableSelf`), which leaves every other entry alone and needs no rule.
- Tandem remembers that it switched the service on, and switches it off once no picked button, Home button or held Back needs
  it. One the player switched on is never switched off, and stays theirs when Android dropped it and a picked
  button brings it back.
- While it is Tandem's, it does only what was chosen (`A11yHeal.serves`): holding Back and a controller's Home
  button stay as they were until the player wants them, or switches the service on in Android's settings. The volume keys it
  always follows, so that both screens' volumes move together in a game too; it never keeps them.
- What the player switches off in Android's settings stays off, for the service (`A11yHeal.gone`) and for the three others
  (`OneYes.off`, by the files in `access-given/`). A press in a game says so and leads to Android's page; a choice made in
  Tandem asks before it is switched on again; a restored backup, a game's start and the check at Home leave it.
- Turning device access off takes none of these back. The **Device access** row goes on saying what is on.

## The maker's service

`access/MakerService.kt`. Found by its answering to its name, never by the handheld's model.

- It hands back only the first line of what a command prints, and no exit code. That is why it is no use for work.
- Each call runs on its own thread with a 3-second limit, one at a time, never waited for on the main thread. A call that
  hangs is left behind, and no other is made unless that call answers after all: the row says **Restart the handheld**.
- At most four starts in ten minutes, so a helper that keeps dying isn't started for ever.
- A refusal, or a service that is gone after a system update, is said plainly and Shizuku offered.

## The helper

The service starts a small C program of Tandem's (`src/access/letgo.c`), which becomes the helper (`access/Helper.kt`, an
`app_process` program). Both run from where Android installed Tandem; no code is written to a file and run from there.

1. **It lets go of its rights** before any of Tandem's Kotlin runs: capabilities, groups, gid, uid to the shell user,
   `no_new_privs`, and the shell's SELinux label. It closes every file it was given and keeps of the environment only
   what Android's own programs need. A step that fails ends it. Then the helper reads the result back from
   `/proc/self/task/*/status` (`access/Rights.kt`), and ends if a single thread has more than it should.
2. **It hands itself to Tandem.** It calls the provider `<app id>.access`, which only holders of a system permission can
   reach, with a one-time token. Tandem takes a helper only for a token it is waiting for, from the uid it expects.
   The helper has no name in the service manager, no socket and no file: other apps have nothing to find.
3. **It checks every call**: the caller's uid from the binder, and that the package behind it is Tandem's, signed with
   the certificate of the APK the helper runs from.
4. **It does a fixed list of things** (`access/Rules.kt`), each with the shape its arguments may have. Texts, packs,
   settings and files can't add to it.
5. **It ends** when access is turned off, when Tandem is updated or removed, 20 seconds after Tandem has gone, and when
   nothing has needed it for 30 seconds ([below](#resting)). A new one ends the one before it. The daily and the Dev
   build each have their own.

Any app on such a handheld can ask the maker's service for root by itself, and so could start the helper. It gains
nothing: the helper hands itself only to the installed Tandem, which doesn't take one it didn't ask for.

### Resting

The helper is an Android runtime of its own and weighs about 50 MB, so it isn't kept for nothing: 30 seconds without a call
and without a program of its own running, it ends. Access is still on, and the row says so (`Handheld.ready()`).

- **The next need starts it** and waits for it, on whatever thread asked, so nothing fails for its being away. A call that
  meets it just as it ends is made again to the next one; the ending one does nothing of it. Coming to rest doesn't count
  towards the four starts in ten minutes.
- **It is started ahead** where something will likely need it: `Access.ahead()`, when a game is started, and while a menu,
  a panel, Settings or a tool is open and somebody is pressing buttons (`HomeHost`). A new place that acts at once on a
  press belongs there too.
- **Looking isn't needing.** `Shell.ready()` and `Shell.root()` start nothing. Something that looks again and again keeps
  the helper up: it should stop when there is nothing to see, as the look at running games does
  (`RunningGames.worthLooking()`), and when nobody presses anything (`RunningGames.nextLook()`: a game left open behind
  Tandem is looked at for 30 seconds after the last press, then at once at the next).
- **It cleans up after itself** (`access/Tidy.kt`) two seconds after its last call, also while a program of its own still
  runs. A smaller heap can't be asked for at its start: Android adds the handheld's own settings after the words of the
  start, and the last one counts.
- **Kept open:** the Monitor's shell, a clip, a copy, the Deck's fallback and a passthrough controller are programs that
  run, and keep it up until they end.
- **A paused game** keeps the root part up, whatever else happens. If it has to end (access turned off, Tandem gone) it
  lets the game go on first. Tandem keeps each process on its list until the root part names it as one that
  goes on, and tries again until then.

### The root part

A second, short-lived process, started the same way, with uid 0 for the few things the shell can't do. It keeps only the
capabilities for reading and writing other owners' files and for signals, and the one group that lets it see whose a
process is. It takes its own short list of commands, ends any that runs longer than three minutes (a save's
step: longer the bigger the save, half an hour at most), and ends itself after 20 seconds without work, but not while it holds a game paused. It is started when one of the rows marked *root* needs it, and never otherwise.

What it can't tell counts as no:

- **Each word** of a script's step has a shape of its own (a game's number, how many saves stay, a path of one kind).
- **A path** must be in the folder of one emulator or game app Tandem knows (`assets/platforms.json`), its kept saves or
  Tandem's own cache, all of the same Android user, before and after its links are followed. No part of it is empty. A part of it that
  can't be looked at is a refusal; only one that isn't there yet is fine.
- **An app** must be one somebody installed: not Tandem, not Android's or the maker's own, and known to Android's
  package service.
- **A process** is paused only when every app under its number is such an app. Whose it is and when it started are read
  before and after; if the number went to another process in between, or can't be read any more, it goes on at once.
- **Its own rights** must have been read from at least its first thread.

### The watch over a game

The helper costs some fifty megabytes, too much beside a game. So while one plays, the helper rests, and a small C program
(`src/access/watch.c`, about a megabyte and a half with Android's `logcat`) says when to look:

- The helper starts it with the shell's rights and the game's package, and hands Tandem the end of a pipe to read. It then
  leaves the helper's family and lives on without it.
- It reads four tags of Android's events log, in memory, the last few lines and then as they come: an activity finished, a task gone, a process gone,
  another activity in front. Of a line it looks only at the tag and the package. What Tandem gets is one byte, never the
  line, and nothing is logged or kept.
- Reading that log takes the `log` group, which the helper has for this alone (the root part hasn't).
  What it starts for Tandem has the group too: without the right to change groups, which it gave up, it can't take it from
  them. So `Rules.kt` lets no command near a log, and `RulesTest` holds it to that. The
  first line it reads gives a byte too, and until Tandem has had one it looks every 2.5 seconds, so a watch that hears
  nothing is never relied on.
- A byte makes `GameExit.kt` start the helper and look as before, until two looks agree. With no byte it looks every five
  minutes.
- It waits on that pipe as well as on the log, so it ends the moment Tandem closes it or is gone: the game ended, access was
  turned off, Tandem was updated or killed. `logcat` ends with it.
- With Shizuku, or when it can't start or keeps ending, Tandem looks every 2.5 seconds.

### The game's level

`access/GameLevel.kt`, asked by `GameSound.kt`. Android gives every player of an app a level over the app's own
(`IPlayer.setVolume`, found through `getActivePlaybackConfigurations`). The helper sets that and nothing else:

- One app at a time: one somebody installed, alone under its number, seen on a screen now, and known to Tandem as one that
  plays games. Only 0 to 1. Behind something else the game has its own sound; asleep nothing changes.
- Only players that say they are a game, media or button sounds, or don't say. An alarm, a ringtone, a notification or a call of
  the same app is at 1, also when it begins later or while the device sleeps. One that is played as media can't be told apart.
- Nothing is written to Android's settings. The level belongs to the player and ends with it.
- It is given back when the game closes, when the Tandem that asked is gone, when access is turned off and before the
  helper ends. If the helper is killed, Tandem has the next one give it back. If both are, the game's name is still in
  `noBackupFilesDir/game-sound`, and the next start gives it back.
- New players are met as Android tells of them, and every second. During ringing and calls Android uses the same level, so
  nothing is touched until they are over. The helper stays up while a game is turned down.
- **What it can't do:** SoundPool ignores the level. The low-latency path straight to the sound chip was not to be had on the
  Thor and is unproven. A new player may be heard for a moment before it is set.

### Saves

`save-sync.sh` and `save-store.sh` say at their top what each step does. What they hold to:

- One step at a time (`Shell.oneScript`), and none begins once nobody waits for it.
- The new save is made whole beside the old one and read back before the old one goes. Cut short at any point there is a
  whole save left, and the next step finds it.
- A save nobody can tell the worth of goes to the backups. They belong to whoever owns the ROMs folder, so a file manager
  opens them.

### The bottom screen's brightness

Android's display service can set one screen's brightness, but hides the call from apps, and its number differs from one
Android to the next. `ShellTool numbers`, run once by the shell, reads the two numbers out and calls nothing; Tandem then
makes the calls through the helper (or Shizuku), which checks the numbers against its own. Up to Android 13 the panel's
backlight file is tried first. Only a Shizuku that runs as root may write it; where that is refused the calls are used. See `monitor/DeviceLink.kt`.

### Known limits

- Paths for the root part are resolved before use. Something that can already write in that app's folder could swap a
  link in between.
- The root part keeps the maker service's SELinux label.
- Unproven where SELinux enforces its rules. Both handhelds this was tried on, an AYN Thor and a Retroid Pocket Duo, run
  it in permissive mode: it writes down what its rules forbid, among them an app's call to the maker's service and most
  of what the root part does, and lets it happen. Where the start is refused, the row says "Not available" and Shizuku
  is there instead. `adb shell getenforce`, or `permissive=` in `adb logcat -b all | grep avc:`, tells which it is.

## What uses it

| Use | Where | Rights |
| --- | --- | --- |
| Running games, resume, the game switcher | `Running.kt`, `SecondaryHome.kt`, `HomeBack.kt` | shell |
| Closing a game or a companion app | `Launcher.kt`, `GameExit.kt` | shell |
| Memory and Storage pages | `SystemProbe.kt` | shell |
| Screenshots, clips without a question | `GameShot.kt`, `GameClip.kt`, `InGameMenu.kt`, `Notes.kt` | shell |
| The Deck, focus back to the game | `Deck.kt`, `FocusGuard.kt`, `FocusCatcher.kt` | shell |
| Telling the game its sticks are in the middle, when one was pushed as the menu over it opened and let go in it: nothing is started for it before the menu has seen that | `InGameMenu.kt` | shell |
| The volume of the game in front (Shizuku can't) | `GameSound.kt` | shell |
| Moving an app to the other screen | `AppMove.kt` | shell |
| Wi-Fi, Bluetooth, Airplane, offline for hidden games | `Radios.kt`, `RadioLinks.kt`, `Offline.kt` | shell |
| Brightness, rotation, volume of a second screen, immersive | `ui/QuickPanel.kt`, `monitor/DeviceLink.kt`, `audio/VolumeKeys.kt`, `Immersion.kt` | shell |
| Performance, fan and refresh rate; AYN's and Retroid's panels | `Performance.kt`, `monitor/AynPanel.kt`, `monitor/RetroidPanel.kt` | shell; switching AYN's panel service: root |
| Tandem Monitor's numbers and picture rate | `monitor/Sampler.kt`, `monitor/ContentRate.kt` | shell |
| Screen off probe | `ScreenOff.kt` | shell |
| Notification, Do Not Disturb, overlay and Eden Duo grants | `ui/SidePanel.kt`, `monitor/MonitorService.kt`, `GameScreens.kt` | shell |
| Installing Tandem's update: `pm install` told the package it must be, and Android holds an update to the installed app's key | `Updates.kt` | shell |
| Peanuts Native: library and builds | `PeanutsNative.kt` | shell |
| Playing with another controller | `PadLink.kt` | shell |
| Pause in sleep; `SleepPauseService.kt` keeps Tandem there to let the game go on | `SleepFreeze.kt` | root |
| RetroArch's installed cores | `RetroArchCores.kt` | root |
| DroidDeck's and GameNative's games | `AppLibraries.kt` | root |
| Switch saves between emulators, save sync | `SaveSync.kt`, `saves/SaveLink.kt` | root |

## Tests

`RulesTest` (what is let through and what isn't), `RightsTest` (what counts as having let go), `GameLevelTest` and `GameSoundKeeperTest` (every way a game gets its sound back), `HandheldTest` (a stand-in
for the maker's service that refuses, hangs, dies, talks rubbish, and helpers with the wrong token or uid),
`SaveSyncScriptTest` and `SaveStoresTest` (both scripts on made-up saves, also ended part way).
