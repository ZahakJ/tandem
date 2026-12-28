# Building from source

Build the Tandem APK on Linux, macOS or Windows, with Android Studio or the Gradle wrapper, and install it on a device.

## What you need

- **JDK 17 or 21.** Android Studio comes with one that works; on the command line, any JDK 17 or 21 (Temurin, for example).
- **Android SDK** with platform 34 (`platforms;android-34`) and build-tools 34.0.0 (`build-tools;34.0.0`).
- **Android NDK** (optional, any recent one; CI uses 29.0.14206865) for the controller passthrough helper. Without it Tandem builds without that feature.
- Git.

Gradle comes with the repository (`./gradlew`, or `gradlew.bat` on Windows); the first build downloads Gradle 8.9 and everything else it needs.

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## With Android Studio

Android Studio Koala (2024.1) or newer.

1. **File › Open** and pick the `tandem` folder. Android Studio finds the SDK by itself and writes it into `local.properties`.
2. If it asks, let it install the missing SDK parts. Otherwise open **Tools › SDK Manager** and tick Android 14 (API 34) under **SDK Platforms**, and Android SDK Build-Tools 34.0.0 and NDK (Side by side) under **SDK Tools**.
3. Pick the **app** configuration and press **Run** with a device connected, or build an APK from the **Build** menu.

## On the command line

Install a JDK 17 and the Android SDK command-line tools, then tell Gradle where the SDK is, either with an environment variable:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

or with a `local.properties` file in the repository root (git ignores it; on Windows write the path with `/` or `\\`):

```properties
sdk.dir=/home/you/Android/Sdk
```

Install the SDK packages (skip the NDK if you don't need controller passthrough):

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

and build:

```sh
./gradlew assembleDebug
```

On Windows, use `gradlew.bat assembleDebug` (or `.\gradlew assembleDebug` in PowerShell); everything else is the same.

## Where the APK goes

| Command | Output |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk`: shrunk with R8 and fast. Signed with your debug key unless a `keystore.properties` is present (see [Releasing](../RELEASING.md)). |

A release build without the Discord SDK stops and says so, unless you pass `-Ptandem.noDiscord` ([Discord status](#discord-status)). Debug builds never need it, but they run slower: for trying how Tandem feels, use a release build.

A debug build also leaves your files alone: whatever you press in it, it deletes, moves or overwrites nothing on the storage outside its own folders, except in a folder named `TandemTest` at the top of the storage. Put games there to try deleting.

Your builds are signed with your own key; official releases with the project's. Both use the same app id, so Android won't install one over the other: switching between them means uninstalling first.

> [!WARNING]
> Uninstalling deletes Tandem's data, so back up first (**Settings › Tandem › Your data › Back up**).

## Installing on a device

With USB debugging (or wireless debugging) on:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` builds and installs in one step; in Android Studio, **Run** does both. To see what Tandem logs:

```sh
adb logcat -s Tandem
```

On the device, **Settings › Tandem › Bug report** saves the same lines, redacted, without adb.

## Tests

```sh
./gradlew testDebugUnitTest
```

runs the unit tests on your computer, with no device. CI runs the same build for every pull request.

## The controller passthrough helper

Controller passthrough ([Controls](controls.md#play-with-a-controller-passthrough)) needs a small native helper, which the build makes for you when an NDK is installed. Without an NDK the build warns ("No NDK found") and leaves it out, and the feature stays hidden.

<details>
<summary>How the helper is built and packed</summary>

The helper is a small C program, `app/src/padlink/padlink.c`. The build compiles it for 64-bit ARM with the newest NDK in the SDK (tasks `buildPadLink` and `buildAccess`) and packs it as `lib/arm64-v8a/libpadlink.so`; native libraries are unpacked on install (`useLegacyPackaging`), so Tandem can run it through Shizuku or `su`. To try it by hand on a device: `adb shell <Tandem's lib folder>/libpadlink.so` prints its usage. The second program, `app/src/access/letgo.c`, starts the helper behind Device access ([how it works](../DEVICE-ACCESS.md)).

</details>

## Discord status

The optional Discord status ([Privacy](privacy.md#discord-status)) uses Discord's Social SDK, which is proprietary. Tandem's release APKs include it (off until you connect your account under **Accounts**), but the repository doesn't carry it, so a build from source leaves it out: no Discord code is compiled in and the setting doesn't show. A release build (`assembleRelease`) without it stops and says what's missing; pass `-Ptandem.noDiscord` to build one without Discord. Debug builds never need it. To build with it:

1. Create a Discord application in the [Discord Developer Portal](https://discord.com/developers/applications) and enable the Social SDK for it. Under **OAuth2**, switch on **Public Client** and add the redirect `discord-<application ID>:/authorize/callback`, with your application's ID.
2. Download the Social SDK from the portal and copy `lib/release/discord_partner_sdk.aar` from it into `third_party/discord/` (any folder inside it works). That folder is ignored by git; never commit the SDK.
3. Put the application ID in `local.properties` (or pass `-Pdiscord.appId=...`):

   ```properties
   discord.appId=123456789012345678
   ```

4. Install the Android NDK and CMake 3.22.1 (**SDK Manager › SDK Tools**, or `sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`), and build as usual. Without an NDK the build leaves Discord out and says so.

<details>
<summary>What the build adds with the Discord SDK</summary>

With both the `.aar` and the ID present, the build compiles a small JNI bridge (`app/src/discord`) and adds the SDK's sign-in activity for the redirect. The SDK's voice-chat permissions are removed, and the build includes only the 64-bit ARM library (about 9 MB more).

</details>

## With Nix

If you use Nix, the repository's `shell.nix` brings JDK 17, the Android SDK (platform 34, build-tools 34.0.0, the NDK), `adb` and `cwebp`, so you don't install anything else:

```sh
nix-shell --run './gradlew assembleDebug'
```

It adds CMake by itself once `third_party/discord` exists, and points Gradle at the SDK's own `aapt2` (the one Gradle downloads doesn't run on NixOS).

## Pictures for the Handbook

The Handbook inside the app is this guide, packed into the APK at build time with the screenshots its pages show. With `cwebp` on the `PATH` (from the `webp` or `libwebp` package), the build makes those pictures about half the size; without it they go in as they are, and the build says so.

## Screenshots without a device

The tests in `app/src/shots` draw some screens with Robolectric on your computer, in English and Arabic, at the Thor's screen sizes, on made-up demo data: handy for checking a layout or a translation without a handheld. Real screenshots for the guide come from a device ([`site/assets/screenshots`](../../site/assets/screenshots/README.md) says how).

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

writes PNGs to that folder (`app/build/shots` with a bare `-Ptandem.shots`). Without the property nothing extra is fetched or run. Each test is named after what it draws (`HandbookShot`, `MonitorHubShot`, `RadiosShot`, `SystemShot` and so on); the comment at the top of each says what's in it.

## Continuous integration

Every push and pull request is built by GitHub Actions ([`ci.yml`](../../.github/workflows/ci.yml)), and the debug APK is attached to the run as an artifact, so you can try a pull request without building it yourself. Releases are built from tags by [`release.yml`](../../.github/workflows/release.yml), once the maintainer approves the run; pull request runs never see its secrets. See [Releasing](../RELEASING.md).

## Building this website

The website lives in `site/`, and the documentation pages are generated from the Markdown in `docs/` by a small script with no dependencies (Node.js 18 or newer):

```sh
node scripts/build-docs.mjs
```

That writes `site/docs/`, and fails on a broken link between pages or to a heading. The header comment of the script lists the extras the guide can use and that still read well on GitHub: `<kbd>A</kbd>` button chips, `> [!TIP]` callouts and `<details>` folds. To preview, serve `site/` with any static file server, for example `npx serve site` or `python3 -m http.server -d site`.
