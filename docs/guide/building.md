# Building from source

Build the Tandem APK with Nix or with a plain JDK and Android SDK, and install it on a device.

## What you need

- **JDK 17**
- **Android SDK** with platform 34 and build-tools 34.0.0
- **Android NDK** (any recent one) for the controller passthrough helper; without it Tandem builds without that feature
- Git

Gradle itself comes with the repository (`./gradlew`), and the first build downloads the rest.

## With Nix or NixOS

The repository's `shell.nix` provides JDK 17, the Android SDK and `adb`:

```sh
git clone https://github.com/ZahakJ/tandem && cd tandem
nix-shell --run './gradlew assembleDebug'
```

The shell also points Gradle at the SDK's own `aapt2`, because the one Gradle downloads is a generic Linux binary that doesn't run on NixOS.

## With a plain JDK and SDK

Install JDK 17 and the Android SDK (Android Studio installs both). Then tell Gradle where the SDK is, either with an environment variable:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
```

or with a `local.properties` file in the repository root (it is ignored by git):

```properties
sdk.dir=/home/you/Android/Sdk
```

Make sure the right SDK packages are installed:

```sh
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-34" "build-tools;34.0.0" "ndk;27.2.12479018"
```

and build:

```sh
./gradlew assembleDebug
```

## The controller passthrough helper

Controller passthrough ([Controls](controls.md#play-with-a-controller-passthrough)) needs a small native helper, which the build makes for you when an NDK is installed. Without an NDK the build warns and leaves it out, and the feature stays hidden.

<details>
<summary>How the helper is built and packed</summary>

The helper is a small C program, `app/src/padlink/padlink.c`. The build compiles it for 64-bit ARM with the newest NDK in the SDK (task `buildPadLink`) and packs it as `lib/arm64-v8a/libpadlink.so`; native libraries are unpacked on install (`useLegacyPackaging`), so Tandem can run it through Shizuku or `su`. To try it by hand on a device: `adb shell <Tandem's lib folder>/libpadlink.so` prints its usage.

</details>

## Where the APK goes

| Command | Output |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release.apk` (R8 and baseline profile; signed with the debug key unless a `keystore.properties` is present) |

A debug build is signed with your computer's debug key; official releases are signed with the project's release key. Both use the same app id, so Android won't install one over the other: switching between them means uninstalling first.

> [!WARNING]
> Uninstalling deletes Tandem's data, so back up first (**Settings › Play & system › Your data › Back up**).

## Screenshots without a device

`./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'` draws the Settings home at
the Thor's top-screen size (1920×1080 at 369 dpi) in English, French, Arabic, Japanese and Chinese, with Robolectric,
into PNGs in that folder (`app/build/shots` with a bare `-Ptandem.shots`). The top bar isn't drawn. Without the
property nothing extra is fetched or run. The tests are in `app/src/shots`. `--tests '*SettingsGlyphShot*'` draws
every glyph on a contact sheet (at a Settings row's badge size and four times that) and a few Settings pages.
`--tests '*WhatsNew011Shot*'` and `'*WhatsNew012Shot*'` draw the 0.11 and 0.12 What's new pictures at twice their design size, in English and Arabic.
`*GameEditShot*`, `*SystemShot*`, `*RadiosShot*` and `*MonitorShot*` draw a game's edit screen (Find art included), System's Memory
and Storage tabs, the Wi-Fi and Bluetooth lists (with the quick tiles, the top bar and the status pill in each
radio state), and Tandem Monitor (bottom screen, mini readout, System's tab), on demo data; `*MonitorHubShot*` draws the middle
button's panel (the monitor in and out of a game, Controls) in English and Arabic; `*HomeLayoutsShot*` every home layout and a system's grid on a made-up library over a bright wallpaper (English and Arabic), and the guide's Console, Spotlight and Stage pictures; `*CompanionFpsShot*` the game's companion with Frame rate while playing on; `*MonitorShortcutShot*` the Open the Monitor with rows (a Retroid with a picked button, a fresh handheld, the Thor) and the Pick a button… popup, in English and Arabic. `*LegibleShot*` (and
the `busy` System shots) draw help, prompts and empty pages over a bright, striped stand-in for a busy wallpaper. Popups over a scrolling
list come out with a see-through band where the list fades; flatten them onto the panel colour before publishing
(`magick in.png -background "rgb(33,31,46)" -flatten out.png`).

## Installing on a device

With USB debugging (or wireless debugging) on:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` builds and installs in one step. To see what Tandem logs (on the device, **Settings › Play & system › Updates › Send a bug report** saves the same lines, redacted, without adb):

```sh
adb logcat -s Tandem
```

## Discord status

The optional Discord status ([Privacy](privacy.md#discord-status)) uses Discord's Social SDK, which is proprietary. Tandem's release APKs include it (off until you connect your account under **Accounts**), but the repository doesn't carry it, so a build from source leaves it out: no Discord code is compiled in and the setting doesn't show. A release build (`assembleRelease`) without it stops and says what's missing; pass `-Ptandem.noDiscord` to build one without Discord. Debug builds never need it. To build with it:

1. Create a Discord application in the [Discord Developer Portal](https://discord.com/developers/applications) and enable the Social SDK for it. Under **OAuth2**, switch on **Public Client** and add the redirect `discord-<application ID>:/authorize/callback`, with your application's ID.
2. Download the Social SDK from the portal and copy `lib/release/discord_partner_sdk.aar` from it into `third_party/discord/` (any folder inside it works). That folder is ignored by git; never commit the SDK.
3. Put the application ID in `local.properties` (or pass `-Pdiscord.appId=...`):

   ```properties
   discord.appId=123456789012345678
   ```

4. Build as usual. The build also needs the Android NDK and CMake 3.22.1, which Android Studio installs from the SDK Manager. With Nix, `shell.nix` adds them by itself once `third_party/discord` exists. Without an NDK the build leaves Discord out and says so.

<details>
<summary>What the build adds with the Discord SDK</summary>

With both the `.aar` and the ID present, the build compiles a small JNI bridge (`app/src/discord`) and adds the SDK's sign-in activity for the redirect. The SDK's voice-chat permissions are removed, and the build includes only the 64-bit ARM library (about 9 MB more).

</details>

## Continuous integration

Every push and pull request is built by GitHub Actions ([`ci.yml`](../../.github/workflows/ci.yml)), and the debug APK is attached to the run as an artifact, so you can try a pull request without building it yourself. Releases are built from tags by [`release.yml`](../../.github/workflows/release.yml); see [Releasing](../RELEASING.md).

## Building this website

The website lives in `site/`, and the documentation pages are generated from the Markdown in `docs/` by a small script with no dependencies:

```sh
node scripts/build-docs.mjs
```

That writes `site/docs/`, and fails on a broken link between pages or to a heading. The header comment of the script lists the extras the guide can use and that still read well on GitHub: `<kbd>A</kbd>` button chips, `> [!TIP]` callouts and `<details>` folds. To preview, serve `site/` with any static file server, for example `npx serve site` or `python3 -m http.server -d site`.
