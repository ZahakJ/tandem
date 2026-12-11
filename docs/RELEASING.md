# Releasing

How a Tandem release is cut: the signing key, the four repository secrets the release workflow needs, the steps for each version, and the F-Droid listing. This is the maintainer's runbook.

## The signing key

Every release APK must be signed with the same key, or Android refuses to install it over the previous version. Create it once, keep it safe, and never commit it (`*.keystore` and `*.jks` are ignored by git for that reason).

```sh
keytool -genkeypair -v \
  -keystore tandem-release.jks -storetype PKCS12 \
  -alias tandem -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Tandem, O=ZahakJ"
```

`keytool` asks for a password. With PKCS12 keystores the key password is the same as the keystore password; use it for both secrets below.

Back the `.jks` file and its password up somewhere other than your computer, such as a password manager. If the key is lost, existing users have to uninstall (losing their data unless they backed it up) to move to a build signed with a new one.

## Repository secrets

In the repository, **Settings › Secrets and variables › Actions › New repository secret**:

| Secret | Value |
| --- | --- |
| `TANDEM_KEYSTORE_BASE64` | The keystore, base64-encoded: `base64 -w0 tandem-release.jks` (on macOS, `base64 -i tandem-release.jks`) |
| `TANDEM_KEYSTORE_PASSWORD` | The keystore password |
| `TANDEM_KEY_ALIAS` | `tandem`, or whatever alias you chose |
| `TANDEM_KEY_PASSWORD` | The key password (the same as the keystore password for PKCS12) |

The release workflow stops with a clear error if any of them is missing. The secrets are only available to workflows on this repository, never to pull requests from forks.

## Cutting a release

1. Update `versionCode` (add one) and `versionName` in `app/build.gradle.kts`.
2. **A new minor version (x.Y.0) needs a What's new deck** (see [What's new](#whats-new) below). The unit tests
   fail until it has one (`WhatsNewTest`). A patch (x.Y.z) needs nothing: it shows its minor's deck.
3. Add a changelog for F-Droid: `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, a few plain lines, under 500 characters.
4. Tick off what shipped in `ROADMAP.md`.
5. For any new feature or UI/UX change, update `README.md`, the landing page (`site/index.html`), the guide
   (`docs/guide/`) and the screenshots and videos in `site/assets/screenshots/` (retake any that no longer match, on
   the handheld, in [the public look](#whats-new); see its `README.md`). Drop what was removed or renamed. Move
   features that were marked "coming in" into the main list. Bump the version named in the guide's What's new lines
   (`getting-started.md`, `settings.md`).
6. Run the checks: `./gradlew testDebugUnitTest assembleDebug lintDebug`.
7. Write the release notes (see [The notes](#the-notes)) and take the `whatsnew-*.webp` pictures for the popup.
8. [Test it the way players get it](#before-publishing-test-it-the-way-players-get-it).
9. Commit, tag and publish: [with the workflow](#publishing-with-the-workflow) or
   [by hand](#publishing-by-hand). Either way the release carries `tandem-<version>.apk`, `SHA256SUMS`, the notes
   and the `whatsnew-*.webp` pictures.

### The notes

Say what changed for players, in plain words: short sentences, what it does and where to find it, no hype. Write
them as **bold part titles** (or `##` headings) with `-` points under each, the biggest change first and a
**Smaller things** part last: the update popup turns every part into a card of its own. Keep a copy beside the
release (`release-notes-<version>.md`) so the same text goes to GitHub and the F-Droid changelog is cut from it.

### Publishing with the workflow

Tag and push:

```sh
git tag v0.3.0
git push origin main v0.3.0
```

The [release workflow](../.github/workflows/release.yml) checks that the tag matches `versionName`, builds the
release APK, signs it, and creates the GitHub Release with `tandem-<version>.apk`, a `SHA256SUMS` file and
generated notes. If you drafted the release by hand first, it uploads the files to your draft instead. Then paste
the notes over the generated ones and attach the `whatsnew-*.webp` pictures.

The workflow has no Discord SDK, and a release build without it stops (see step 3 under [Publishing by
hand](#publishing-by-hand)), so it builds a release only once the SDK is provided to it.

To rebuild a release (for example after fixing a secret), run the workflow from the Actions tab with **Run workflow**
and the tag name. It replaces the files on the existing release.

### Publishing by hand

Without the four secrets the workflow stops at "Check the signing secrets", so the release is built and signed
locally instead. Tandem's own releases are made this way.

1. Commit and tag (`git tag v0.3.0`), and push the commit and the tag.
2. Put a `keystore.properties` in the project root for the build only (it is ignored by git; delete it after):

   ```properties
   storeFile=/path/to/tandem-release.jks
   storePassword=…
   keyAlias=tandem
   keyPassword=…
   ```

3. Link Discord's SDK into the checkout. Release APKs always carry Discord status, so an in-app update never takes
   it away from someone who connected it. The SDK and the application ID are never in git; link them from the tree
   that has them (here `~/tandem`) into the clean checkout you build from (here `~/tandem-public`):

   ```sh
   cd ~/tandem-public
   mkdir -p third_party
   ln -sfn ~/tandem/third_party/discord third_party/discord
   ln -sfn ~/tandem/local.properties local.properties
   ```

   Without them a release build stops and says what is missing (`-Ptandem.noDiscord` builds one anyway, for
   people building from source; never for a Tandem release).
4. Build from a clean checkout of the tag: `./gradlew clean assembleRelease` (on Nix,
   `nix-shell --run './gradlew clean assembleRelease'`). Check the signature before anything else:
   `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk` must print the fingerprint under
   [Checking a release](#checking-a-release). Then check Discord is in it: `unzip -l
   app/build/outputs/apk/release/app-release.apk | grep -ci discord` must print a number above 0.
5. Name it and sum it:

   ```sh
   cp app/build/outputs/apk/release/app-release.apk tandem-0.3.0.apk
   sha256sum tandem-0.3.0.apk > SHA256SUMS
   ```

6. Create the release with the notes and the files:

   ```sh
   gh release create v0.3.0 --title "Tandem 0.3.0" --notes-file release-notes-0.3.0.md \
     tandem-0.3.0.apk SHA256SUMS whatsnew-*.webp
   ```

7. Check the release page: the APK installs over the previous one, `sha256sum -c SHA256SUMS` passes, and Settings ›
   Play & system › Updates on a handheld running the previous version shows the update with its cards and pictures.

## What's new

Players see a release twice: **before** updating, in the update popup's preview (the release notes as cards, plus
the release's screenshots), and **after**, in the What's new deck on the first start of the new version.

**Every minor version (x.Y.0) has a deck** (`app/src/main/java/.../ui/whatsnew/`). `WhatsNewTest` reads `versionName`
from `app/build.gradle.kts` and fails the build when its minor version has none, so a version bump without a deck
can't ship. Bug-fix versions (x.Y.z) need nothing: they show their minor's deck, and only to someone who hasn't seen
it. To write one:

1. Pick the 6 to 8 things players will love most; group small ones. One slide each, a punchy title and one or two
   lines.
2. Give each slide a picture: preferably a live piece of Tandem drawn by its own composables with sample data (the
   0.9 deck in `Visuals09.kt` uses the art sets, the layout sketches, the L1/R1 strip, the try-on popup, a QR code,
   Pip; the 0.10 deck in `Visuals010.kt` reuses its sample covers and draws This week's reasons, the Settings tiles,
   Pip), laid out at the design size (360 × 232 dp) from the start side so it mirrors in Arabic, its parts
   arriving one after another (`Modifier.arrive(i)`) and then looping (`rememberLoop`), holding a telling still
   frame with Reduce motion. A drawing in a `Canvas` comes next; a picture file is the last resort.
3. Put its strings in `res/values/strings_whatsnew.xml` (`whatsnew_<version>_<slide>_title`, `_body`, `_short`) and
   translate them into all six other languages (`values-ar`, `values-ja`, `values-zh-rCN`, `values-fr`, `values-es`, `values-pt-rBR`, per
   [TRANSLATING.md](TRANSLATING.md) and the glossaries): the test checks every language has every string.
4. Add the `Deck` to `Decks.all` in `ui/whatsnew/Decks.kt`, after the older ones.

To see it on the handheld: Settings › Play & system › **What's new in x.Y** (and search finds "what's new"), or make it
open by itself again by taking `"whatsNewSeen"` out of Tandem's `files/settings.json`.

**Screenshots for the preview (optional).** Attach pictures named `whatsnew-*.webp` (or `.png`) to the GitHub release,
for example `whatsnew-1-lift.webp`, `whatsnew-2-stage.webp`; the popup shows up to eight, in name order, big, beside
the notes. Take them on the handheld in **the public look**, never your own setup:

- the **Pastel Night** theme, with **Tandem's drawn icons** (no icon pack or art set from elsewhere);
- **only Tandem's own apps** in the dock;
- **no personal information**: no account names, notes, photos, play history you'd rather keep, or file paths with
  your name;
- **family-friendly games** only.

WebP at about 1600 px wide keeps each one well under the popup's 6 MB limit.

## Checking a release

Every release is signed with the same certificate. Its SHA-256 fingerprint is

```
97:38:30:09:C1:82:4F:40:52:DD:04:BA:2B:81:5D:CC:78:51:27:1E:1C:B0:43:36:D5:DA:C3:E6:8F:B6:98:27
```

(`CN=Tandem, O=ZahakJ`). It never changes as long as the key doesn't, so users and tools like Obtainium and
AppVerifier can confirm an APK is genuine. The workflow prints it in its notes too. To check one locally:

```sh
apksigner verify --print-certs tandem-0.3.0.apk
sha256sum -c SHA256SUMS
```

To see how a release looks to players (the Start panel row, the popup, Settings › Play & system › Updates), build a Tandem that thinks it is
older: `./gradlew assembleDebug -PupdateFrom=0.6.0`. It checks for updates as if it were 0.6.0, so the latest release
shows up as new; a debug build can't install it (the signing keys differ), so Update stops with a message.

### Before publishing: test it the way players get it

Players update from the last release, with their own settings. A bug that only shows with one theme or one highlight
style can leave them unable to reach Settings, and so unable to update. Before publishing:

1. **Upgrade from the last release, signed.** Install the previous release's APK from GitHub on a test profile, then
   install the new release-signed APK over it (`adb install -r`). Never put a newer build's data under an older
   build: an older Tandem can't always read it.
2. **Common setups.** On the upgraded copy, try each built-in theme (OLED included: it uses the Pulse highlight),
   each highlight style, a theme pack and Arabic. On each: the home grid to the dock and back, Start and its rows,
   Settings and a page or two, a Y menu, search.
3. **A fresh install.** The welcome, then the same walk.
4. **The update check.** With `-PupdateFrom` set to the last release, the Start panel row and the update preview
   appear, and on a release build `Updates.daily` writes `checked_at` in `shared_prefs/updates.xml`.
5. **A release that can lock players out** (focus lost, Settings unreachable) gets a fix release at once. The update
   must stay reachable without the broken screen: the update toast and the Start panel's Update row.

## F-Droid

The store listing lives in `fastlane/metadata/android/en-US/`, in the layout F-Droid reads: title, short and full description, changelogs and images. F-Droid builds apps from source itself; to submit Tandem, open a merge request on [fdroiddata](https://gitlab.com/fdroid/fdroiddata) with a build recipe pointing at this repository and the release tags. F-Droid can also publish our own signed APK when its build reproduces it byte for byte, which keeps one signature for every install source.

Two things F-Droid reviewers will ask about, with the answers:

- **All files access** (`MANAGE_EXTERNAL_STORAGE`): needed to read the `ROMs` folder and artwork that other apps (emulators, scrapers) also use.
- **See all installed apps** (`QUERY_ALL_PACKAGES`): needed to find emulators, which can be any app.

Neither involves the network. Tandem also declares `INTERNET`, used only for scraping the user starts and for RetroAchievements after signing in; [docs/PRIVACY.md](PRIVACY.md) lists every service and what it receives. All of them are optional third-party services, so expect reviewers to weigh the NonFreeNet anti-feature.

## The website

The [pages workflow](../.github/workflows/pages.yml) publishes `site/` and the documentation whenever they change on `main`, once Pages is switched on (see the comment at the top of that file). Nothing needs doing per release, except adding screenshots to `site/assets/screenshots/` when the look changes.
