# Compiler depuis les sources

Compile l’APK de Tandem sous Linux, macOS ou Windows, avec Android Studio ou le wrapper Gradle, et installe-le sur un appareil.

## Ce qu’il te faut

- **JDK 17 ou 21.** Android Studio en fournit un qui fait l’affaire ; en ligne de commande, n’importe quel JDK 17 ou 21 (Temurin, par exemple).
- **Android SDK** avec la plateforme 34 (`platforms;android-34`) et les build-tools 34.0.0 (`build-tools;34.0.0`).
- **Android NDK** (facultatif, n’importe quelle version récente ; la CI utilise la 29.0.14206865) pour l’outil de passage de manette. Sans lui, Tandem se compile sans cette fonction.
- Git.

Gradle est fourni avec le dépôt (`./gradlew`, ou `gradlew.bat` sous Windows) ; la première compilation télécharge Gradle 8.9 et tout ce qu’il lui faut.

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## Avec Android Studio

Android Studio Koala (2024.1) ou plus récent.

1. **File › Open** et choisis le dossier `tandem`. Android Studio trouve le SDK tout seul et l’écrit dans `local.properties`.
2. S’il le propose, laisse-le installer les morceaux du SDK qui manquent. Sinon, ouvre **Tools › SDK Manager** et coche Android 14 (API 34) sous **SDK Platforms**, et Android SDK Build-Tools 34.0.0 et NDK (Side by side) sous **SDK Tools**.
3. Choisis la configuration **app** et appuie sur **Run** avec un appareil branché, ou compile un APK depuis le menu **Build**.

## En ligne de commande

Installe un JDK 17 et les outils en ligne de commande de l’Android SDK, puis dis à Gradle où se trouve le SDK, soit avec une variable d’environnement :

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

soit avec un fichier `local.properties` à la racine du dépôt (git l’ignore ; sous Windows, écris le chemin avec `/` ou `\\`) :

```properties
sdk.dir=/home/you/Android/Sdk
```

Installe les paquets du SDK (oublie le NDK si tu n’as pas besoin du passage de manette) :

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

et compile :

```sh
./gradlew assembleDebug
```

Sous Windows, utilise `gradlew.bat assembleDebug` (ou `.\gradlew assembleDebug` dans PowerShell) ; tout le reste est identique.

## Où atterrit l’APK

| Commande | Résultat |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk` : réduit avec R8, et rapide. Signé avec ta clé de debug, sauf si un `keystore.properties` est présent (voir [Publier une version](../../../RELEASING.md)). |

Une version release sans le SDK de Discord s’arrête et le dit, sauf si tu passes `-Ptandem.noDiscord` ([Statut Discord](#discord-status)). Les versions debug n’en ont jamais besoin, mais elles tournent plus lentement : pour juger des sensations de Tandem, prends une version release.

Une version debug ne touche pas non plus à tes fichiers : quoi que tu presses, elle ne supprime, ne déplace et n’écrase rien sur le stockage hors de ses propres dossiers, sauf dans un dossier nommé `TandemTest` à la racine du stockage. Mets-y des jeux pour essayer la suppression.

Tes versions sont signées avec ta propre clé, les versions officielles avec celle du projet. Les deux ont le même identifiant d’appli, donc Android n’installera pas l’une par-dessus l’autre : passer de l’une à l’autre oblige à désinstaller d’abord.

> [!WARNING]
> Désinstaller efface les données de Tandem : fais d’abord une sauvegarde (**Paramètres › Tandem › Tes données › Sauvegarder**).

## Installer sur un appareil

Avec le débogage USB (ou le débogage sans fil) activé :

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` compile et installe en une seule étape ; dans Android Studio, **Run** fait les deux. Pour voir ce que Tandem écrit dans le journal :

```sh
adb logcat -s Tandem
```

Sur l’appareil, **Paramètres › Tandem › Rapport de bug** enregistre les mêmes lignes, expurgées, sans adb.

## Tests

```sh
./gradlew testDebugUnitTest
```

lance les tests unitaires sur ton ordinateur, sans appareil. La CI fait la même compilation pour chaque pull request.

## L’outil de passage de manette

Le passage de manette ([Commandes](controls.md#play-with-a-controller-passthrough)) a besoin d’un petit outil natif, que la compilation fabrique pour toi quand un NDK est installé. Sans NDK, la compilation prévient (« No NDK found ») et le laisse de côté, et la fonction reste cachée.

<details>
<summary>Comment l’outil est compilé et empaqueté</summary>

L’outil est un petit programme C, `app/src/padlink/padlink.c`. La compilation le construit pour ARM 64 bits avec le NDK le plus récent du SDK (tâches `buildPadLink` et `buildAccess`) et l’empaquette en `lib/arm64-v8a/libpadlink.so` ; les bibliothèques natives sont décompressées à l’installation (`useLegacyPackaging`), pour que Tandem puisse le lancer via Shizuku ou `su`. Pour l’essayer à la main sur un appareil : `adb shell <Tandem's lib folder>/libpadlink.so` affiche son mode d’emploi. Le second programme, `app/src/access/letgo.c`, lance l’outil derrière l’accès à l’appareil ([son fonctionnement](../../../DEVICE-ACCESS.md), en anglais).

</details>

## Statut Discord

Le statut Discord facultatif ([Confidentialité](privacy.md#discord-status)) utilise le Social SDK de Discord, qui est propriétaire. Les APK officiels de Tandem l’incluent (désactivé tant que tu ne connectes pas ton compte dans **Comptes**), mais le dépôt ne le contient pas, donc une version compilée depuis les sources s’en passe : aucun code Discord n’est compilé et le réglage ne s’affiche pas. Une version release (`assembleRelease`) sans lui s’arrête et dit ce qui manque ; passe `-Ptandem.noDiscord` pour en compiler une sans Discord. Les versions debug n’en ont jamais besoin. Pour compiler avec :

1. Crée une application Discord dans le [Discord Developer Portal](https://discord.com/developers/applications) et active-lui le Social SDK. Sous **OAuth2**, active **Public Client** et ajoute la redirection `discord-<application ID>:/authorize/callback`, avec l’ID de ton application.
2. Télécharge le Social SDK depuis le portail et copie son `lib/release/discord_partner_sdk.aar` dans `third_party/discord/` (n’importe quel sous-dossier convient). Ce dossier est ignoré par git ; ne commite jamais le SDK.
3. Mets l’ID de l’application dans `local.properties` (ou passe `-Pdiscord.appId=...`) :

   ```properties
   discord.appId=123456789012345678
   ```

4. Installe l’Android NDK et CMake 3.22.1 (**SDK Manager › SDK Tools**, ou `sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`), et compile comme d’habitude. Sans NDK, la compilation laisse Discord de côté et le dit.

<details>
<summary>Ce que la compilation ajoute avec le SDK de Discord</summary>

Avec le `.aar` et l’ID présents, la compilation construit un petit pont JNI (`app/src/discord`) et ajoute l’activité de connexion du SDK pour la redirection. Les autorisations de chat vocal du SDK sont retirées, et la compilation n’inclut que la bibliothèque ARM 64 bits (environ 9 Mo de plus).

</details>

## Avec Nix

Si tu utilises Nix, le `shell.nix` du dépôt apporte JDK 17, l’Android SDK (plateforme 34, build-tools 34.0.0, le NDK), `adb` et `cwebp`, sans rien d’autre à installer :

```sh
nix-shell --run './gradlew assembleDebug'
```

Il ajoute CMake tout seul dès que `third_party/discord` existe, et indique à Gradle le `aapt2` du SDK lui-même (celui que Gradle télécharge ne tourne pas sous NixOS).

## Les images du Guide

Le Guide intégré à l’appli, c’est ce guide-ci, empaqueté dans l’APK à la compilation avec les captures que montrent ses pages. Avec `cwebp` dans le `PATH` (du paquet `webp` ou `libwebp`), la compilation réduit ces images de moitié environ ; sans lui, elles sont intégrées telles quelles, et la compilation le signale.

## Des captures sans appareil

Les tests de `app/src/shots` dessinent quelques écrans avec Robolectric sur ton ordinateur, en anglais et en arabe, aux tailles d’écran de la Thor, avec des données de démo inventées : pratique pour vérifier une mise en page ou une traduction sans console. Les vraies captures du guide viennent d’un appareil ([`site/assets/screenshots`](../../../../site/assets/screenshots/README.md) explique comment).

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

écrit des PNG dans ce dossier (`app/build/shots` avec un `-Ptandem.shots` sans valeur). Sans la propriété, rien de plus n’est téléchargé ni lancé. Chaque test porte le nom de ce qu’il dessine (`HandbookShot`, `MonitorHubShot`, `RadiosShot`, `SystemShot`, etc.) ; le commentaire en tête de chacun dit ce qu’il contient.

## Intégration continue

Chaque push et chaque pull request est compilé par GitHub Actions ([`ci.yml`](../../../../.github/workflows/ci.yml)), et l’APK debug est joint à l’exécution comme artefact : tu peux essayer une pull request sans la compiler toi-même. Les versions officielles sont compilées à partir des tags par [`release.yml`](../../../../.github/workflows/release.yml), une fois que le mainteneur a approuvé l’exécution ; les exécutions des pull requests ne voient jamais ses secrets. Voir [Publier une version](../../../RELEASING.md).

## Compiler ce site web

Le site vit dans `site/`, et les pages de documentation sont générées à partir du Markdown de `docs/` par un petit script sans dépendances (Node.js 18 ou plus récent) :

```sh
node scripts/build-docs.mjs
```

Ça écrit `site/docs/`, et échoue sur un lien cassé entre pages ou vers un titre. Le commentaire en tête du script liste les extras que le guide peut utiliser et qui restent lisibles sur GitHub : les pastilles de bouton `<kbd>A</kbd>`, les encadrés `> [!TIP]` et les replis `<details>`. Pour prévisualiser, sers `site/` avec n’importe quel serveur de fichiers statiques, par exemple `npx serve site` ou `python3 -m http.server -d site`.
