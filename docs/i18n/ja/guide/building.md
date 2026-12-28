# ソースからのビルド

Linux・macOS・WindowsでTandemのAPKをビルドし（Android StudioでもGradleラッパーでもOK）、端末にインストールする方法です。

## 必要なもの

- **JDK 17または21。** Android Studioには使えるものが付属しています。コマンドラインなら、JDK 17か21であればどれでもかまいません（Temurinなど）。
- **Android SDK**：プラットフォーム34（`platforms;android-34`）とbuild-tools 34.0.0（`build-tools;34.0.0`）。
- **Android NDK**（任意。最近のものならどれでも。CIでは29.0.14206865を使用）：コントローラーパススルーのヘルパー用です。なくても、その機能を除いてTandemをビルドできます。
- Git。

Gradleはリポジトリに入っています（`./gradlew`、Windowsでは`gradlew.bat`）。最初のビルドで、Gradle 8.9と必要なものをすべてダウンロードします。

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## Android Studioで

Android Studio Koala（2024.1）以降が必要です。

1. **File › Open**で`tandem`フォルダを選びます。Android StudioがSDKを自動で見つけ、`local.properties`に書きこみます。
2. 足りないSDKの部品のインストールを提案されたら、そのまま任せます。提案されなければ**Tools › SDK Manager**を開き、**SDK Platforms**でAndroid 14（API 34）に、**SDK Tools**でAndroid SDK Build-Tools 34.0.0とNDK (Side by side)にチェックを入れます。
3. **app**の構成を選び、端末をつないだ状態で**Run**を押すか、**Build**メニューからAPKをビルドします。

## コマンドラインで

JDK 17とAndroid SDKのコマンドラインツールをインストールし、SDKの場所をGradleに伝えます。環境変数で指定するか：

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

リポジトリのルートに`local.properties`ファイルを置きます（gitの管理対象外です。Windowsではパスを`/`か`\\`で書きます）。

```properties
sdk.dir=/home/you/Android/Sdk
```

SDKのパッケージをインストールします（コントローラーパススルーが要らなければNDKは省けます）。

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

そしてビルドします。

```sh
./gradlew assembleDebug
```

Windowsでは`gradlew.bat assembleDebug`（PowerShellなら`.\gradlew assembleDebug`）を使います。ほかは同じです。

## APKの出力先

| コマンド | 出力 |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk`：R8で縮小され、高速です。`keystore.properties`がなければ、自分のデバッグ鍵で署名します（[リリースの手順](../../../RELEASING.md)を参照）。 |

Discord SDKがないと、リリースビルドはその旨を表示して止まります。`-Ptandem.noDiscord`を渡せば、SDKなしでビルドできます（[Discordのステータス](#discord-status)）。デバッグビルドならSDKは要りませんが、動作が遅くなります。Tandemの使い心地を確かめるなら、リリースビルドを使ってください。

デバッグビルドは、あなたのファイルにも手を出しません。何を押しても、自分のフォルダーの外にあるストレージのファイルを削除、移動、上書きすることはありません。例外は、ストレージの一番上にある`TandemTest`という名前のフォルダーだけです。削除を試すときは、そこにゲームを入れてください。

自分のビルドは自分の鍵で、公式リリースはプロジェクトの鍵で署名されます。どちらも同じアプリIDなので、互いに上書きインストールはできません。切り替えるときは、先にアンインストールが必要です。

> [!WARNING]
> アンインストールするとTandemのデータが消えるので、先にバックアップしてください（**設定 › Tandem › データ管理 › バックアップ**）。

## 端末へのインストール

USBデバッグ（またはワイヤレスデバッグ）をオンにして：

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug`なら、ビルドとインストールが一度に済みます。Android Studioなら**Run**だけで両方できます。Tandemのログを見るには：

```sh
adb logcat -s Tandem
```

端末では、**設定 › Tandem › 不具合レポート**を使えば、adbなしで同じログを保存できます（個人情報は伏せ字になります）。

## テスト

```sh
./gradlew testDebugUnitTest
```

で、端末なしにパソコン上でユニットテストを実行します。CIでも、プルリクエストごとに同じビルドが走ります。

## コントローラーパススルーのヘルパー

コントローラーパススルー（[操作](controls.md#play-with-a-controller-passthrough)）には小さなネイティブのヘルパーが必要で、NDKがインストールされていればビルドが作ってくれます。NDKがなければ、ビルドは警告（「No NDK found」）を出してヘルパーを省き、その機能は表示されなくなります。

<details>
<summary>ヘルパーのビルドと組みこみのしかた</summary>

ヘルパーは小さなCプログラム、`app/src/padlink/padlink.c`です。ビルドはSDKの中のいちばん新しいNDKで64ビットARM向けにコンパイルし（タスク`buildPadLink`と`buildAccess`）、`lib/arm64-v8a/libpadlink.so`として組みこみます。ネイティブライブラリはインストール時に展開されるので（`useLegacyPackaging`）、TandemはShizukuや`su`を通して実行できます。端末で手動で試すなら、`adb shell <Tandem's lib folder>/libpadlink.so`で使い方が表示されます。2つ目のプログラム`app/src/access/letgo.c`は、本体アクセスのヘルパーを起動します（[しくみ](../../../DEVICE-ACCESS.md)、英語）。

</details>

## Discordのステータス

オプションのDiscordのステータス（[プライバシー](privacy.md#discord-status)）は、DiscordのSocial SDKを使っています。これはプロプライエタリ（非オープンソース）です。TandemのリリースAPKには入っていますが（**アカウント**でアカウントを接続するまではオフ）、リポジトリには含まれないので、ソースからのビルドには入りません。Discordのコードは一切コンパイルされず、設定にも出ません。SDKなしでリリースビルド（`assembleRelease`）をすると、何が足りないかを表示して止まります。Discordなしでビルドするには`-Ptandem.noDiscord`を渡します。デバッグビルドでは不要です。Discordを入れてビルドするには：

1. [Discord Developer Portal](https://discord.com/developers/applications)でDiscordアプリケーションを作り、Social SDKを有効にします。**OAuth2**で**Public Client**をオンにし、アプリケーションのIDを使ってリダイレクト`discord-<application ID>:/authorize/callback`を追加します。
2. ポータルからSocial SDKをダウンロードし、その中の`lib/release/discord_partner_sdk.aar`を`third_party/discord/`にコピーします（その中のどのフォルダでもかまいません）。このフォルダはgitの管理対象外です。SDKは絶対にコミットしないでください。
3. アプリケーションIDを`local.properties`に書きます（または`-Pdiscord.appId=...`を渡します）。

   ```properties
   discord.appId=123456789012345678
   ```

4. Android NDKとCMake 3.22.1をインストールし（**SDK Manager › SDK Tools**、または`sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`）、いつもどおりビルドします。NDKがなければ、ビルドはDiscordを入れず、そう伝えます。

<details>
<summary>Discord SDKがあるとビルドに加わるもの</summary>

`.aar`とIDの両方がそろっていると、ビルドは小さなJNIブリッジ（`app/src/discord`）をコンパイルし、リダイレクト用にSDKのログイン用アクティビティを追加します。SDKのボイスチャット用の権限は取り除かれ、64ビットARMのライブラリだけが入ります（約9 MB増えます）。

</details>

## Nixで

Nixを使っているなら、リポジトリの`shell.nix`がJDK 17、Android SDK（プラットフォーム34、build-tools 34.0.0、NDK）、`adb`、`cwebp`をそろえてくれるので、ほかに何もインストールしなくて済みます。

```sh
nix-shell --run './gradlew assembleDebug'
```

`third_party/discord`があればCMakeも自動で加え、GradleがSDK自身の`aapt2`を使うようにします（Gradleがダウンロードするものは、NixOSでは動かないためです）。

## ガイドブックの画像

アプリの中のガイドブックはこのガイドそのもので、ページに出てくるスクリーンショットと一緒に、ビルド時にAPKに組みこまれます。`PATH`に`cwebp`があれば（`webp`か`libwebp`パッケージ）、ビルドがその画像をおよそ半分のサイズにします。なければ元のサイズのまま入り、ビルドがそう知らせます。

## 端末なしでスクリーンショット

`app/src/shots`のテストは、パソコン上でRobolectricを使い、架空のデモデータでいくつかの画面を描きます（英語とアラビア語、Thorの画面サイズ）。本体がなくても、レイアウトや翻訳を確かめるのに便利です。ガイド用の本物のスクリーンショットは端末から撮ります（やり方は[`site/assets/screenshots`](../../../../site/assets/screenshots/README.md)にあります）。

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

で、そのフォルダにPNGを書き出します（`-Ptandem.shots`だけなら`app/build/shots`）。このプロパティを付けなければ、余計なものは何もダウンロードも実行もされません。各テストの名前は描くものにちなんでいて（`HandbookShot`、`MonitorHubShot`、`RadiosShot`、`SystemShot`など）、それぞれの先頭のコメントに中身が書いてあります。

## 継続的インテグレーション

すべてのプッシュとプルリクエストはGitHub Actions（[`ci.yml`](../../../../.github/workflows/ci.yml)）でビルドされ、デバッグAPKが成果物（artifact）として添付されるので、自分でビルドしなくてもプルリクエストを試せます。リリースは[`release.yml`](../../../../.github/workflows/release.yml)がタグからビルドし、メンテナーが実行を承認してから進みます。プルリクエストの実行からそのシークレットが見えることはありません。[リリースの手順](../../../RELEASING.md)をご覧ください。

## このウェブサイトのビルド

ウェブサイトは`site/`にあり、ドキュメントのページは、依存関係のない小さなスクリプト（Node.js 18以降）で`docs/`のMarkdownから生成します。

```sh
node scripts/build-docs.mjs
```

これで`site/docs/`を書き出します。ページ間や見出しへのリンクが切れていると失敗します。スクリプト冒頭のコメントに、ガイドで使えてGitHubでも崩れない追加の書式がまとめてあります。`<kbd>A</kbd>`のボタンチップ、`> [!TIP]`のコールアウト、`<details>`の折りたたみです。プレビューするには、`npx serve site`や`python3 -m http.server -d site`など、どれでもいいので静的ファイルサーバーで`site/`を配信してください。
