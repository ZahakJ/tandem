# 从源码构建

在 Linux、macOS 或 Windows 上，用 Android Studio 或 Gradle wrapper 构建 Tandem 的 APK，并安装到设备上。

## 准备工作

- **JDK 17 或 21。** Android Studio 自带的就能用；命令行下，任意 JDK 17 或 21 都行（比如 Temurin）。
- **Android SDK**，带 platform 34（`platforms;android-34`）和 build-tools 34.0.0（`build-tools;34.0.0`）。
- **Android NDK**（可选，任意较新的版本都行；CI 用的是 29.0.14206865），用于手柄直通助手。没有它也能构建，只是 Tandem 会少了这个功能。
- Git。

Gradle 随仓库提供（`./gradlew`，Windows 上是 `gradlew.bat`）；第一次构建时会自动下载 Gradle 8.9 和其他所需的东西。

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## 用 Android Studio

需要 Android Studio Koala（2024.1）或更新版本。

1. 用 **File › Open** 打开，选择 `tandem` 文件夹。Android Studio 会自己找到 SDK，并写进 `local.properties`。
2. 如果它提示安装缺少的 SDK 组件，同意即可。否则就打开 **Tools › SDK Manager**，在 **SDK Platforms** 下勾选 Android 14（API 34），在 **SDK Tools** 下勾选 Android SDK Build-Tools 34.0.0 和 NDK (Side by side)。
3. 选择 **app** 配置，连上设备后按 **Run**，或者从 **Build** 菜单构建 APK。

## 用命令行

安装 JDK 17 和 Android SDK 命令行工具，然后告诉 Gradle SDK 在哪里。可以用环境变量：

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

也可以在仓库根目录放一个 `local.properties` 文件（git 会忽略它；Windows 上路径用 `/` 或 `\\` 来写）：

```properties
sdk.dir=/home/you/Android/Sdk
```

安装 SDK 组件（不需要手柄直通的话可以跳过 NDK）：

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

然后构建：

```sh
./gradlew assembleDebug
```

Windows 上用 `gradlew.bat assembleDebug`（PowerShell 里是 `.\gradlew assembleDebug`）；其他步骤完全一样。

## APK 在哪里

| 命令 | 输出 |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk`：经 R8 精简，运行更快。没有 `keystore.properties` 时用你的 debug 密钥签名（见[发布](../../../RELEASING.md)）。 |

不带 Discord SDK 的 release 构建会停下来并说明原因，除非你加上 `-Ptandem.noDiscord`（[Discord 状态](#discord-status)）。Debug 构建永远用不着它，但运行得慢一些：想感受 Tandem 真正的手感，请用 release 构建。

Debug 构建也不会动你的文件：无论你按什么，它都不会删除、移动或覆盖自己文件夹以外的存储内容，只有存储根目录下名为 `TandemTest` 的文件夹例外。想试删除功能，就把游戏放在那里。

你构建的版本用你自己的密钥签名，官方正式版用项目的密钥签名。两者的应用 ID 相同，所以 Android 不会让其中一个直接覆盖另一个：想换用另一个，得先卸载。

> [!WARNING]
> 卸载会删除 Tandem 的数据，所以请先备份（**设置 › Tandem › 我的数据 › 备份**）。

## 安装到设备上

打开 USB 调试（或无线调试）后：

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` 一步完成构建和安装；在 Android Studio 里，**Run** 会一并完成。想看 Tandem 输出的日志：

```sh
adb logcat -s Tandem
```

在设备上，**设置 › Tandem › 发送错误报告** 会保存同样的日志（已脱敏），不需要 adb。

## 测试

```sh
./gradlew testDebugUnitTest
```

会在你的电脑上运行单元测试，不需要设备。每个 pull request 都会在 CI 上跑同样的构建。

## 手柄直通助手

手柄直通（[按键一览](controls.md#play-with-a-controller-passthrough)）需要一个小小的原生助手程序，装了 NDK 的话，构建时会顺手帮你编好。没有 NDK 时，构建会给出警告（“No NDK found”）并跳过它，这个功能也就不会显示。

<details>
<summary>助手是怎么构建和打包的</summary>

助手是一个小 C 程序，`app/src/padlink/padlink.c`。构建时会用 SDK 里最新的 NDK 把它编译成 64 位 ARM 版本（任务 `buildPadLink` 和 `buildAccess`），打包为 `lib/arm64-v8a/libpadlink.so`；原生库会在安装时解压出来（`useLegacyPackaging`），这样 Tandem 才能通过 Shizuku 或 `su` 运行它。想在设备上手动试试：`adb shell <Tandem's lib folder>/libpadlink.so` 会打印它的用法。第二个程序 `app/src/access/letgo.c` 用来启动“设备权限”背后的助手（[工作原理](../../../DEVICE-ACCESS.md)，英文）。

</details>

## Discord 状态

可选的 Discord 状态（[隐私](privacy.md#discord-status)）用的是 Discord 的 Social SDK，它不是开源的。Tandem 的正式版 APK 带有它（默认关闭，在 **账号** 里连接账号后才启用），但仓库里没有它，所以从源码构建的版本不含它：不会编译任何 Discord 代码，设置里也不会出现这一项。没有它的 release 构建（`assembleRelease`）会停下来并说明缺了什么；加上 `-Ptandem.noDiscord` 就能构建不带 Discord 的版本。Debug 构建永远用不着它。想带上它一起构建：

1. 在 [Discord Developer Portal](https://discord.com/developers/applications) 创建一个 Discord 应用，并为它启用 Social SDK。在 **OAuth2** 下打开 **Public Client**，添加重定向地址 `discord-<application ID>:/authorize/callback`，填上你的应用 ID。
2. 从开发者门户下载 Social SDK，把其中的 `lib/release/discord_partner_sdk.aar` 复制到 `third_party/discord/`（里面任意子文件夹都行）。这个文件夹会被 git 忽略；千万不要提交 SDK。
3. 把应用 ID 写进 `local.properties`（或者传 `-Pdiscord.appId=...`）：

   ```properties
   discord.appId=123456789012345678
   ```

4. 安装 Android NDK 和 CMake 3.22.1（**SDK Manager › SDK Tools**，或者 `sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`），然后照常构建。没有 NDK 时，构建会跳过 Discord 并给出提示。

<details>
<summary>带上 Discord SDK 后，构建会多出什么</summary>

`.aar` 和 ID 都在时，构建会编译一个小小的 JNI 桥（`app/src/discord`），并为重定向加上 SDK 的登录 Activity。SDK 的语音聊天权限会被移除，而且只打包 64 位 ARM 的库（大约多 9 MB）。

</details>

## 用 Nix

如果你用 Nix，仓库里的 `shell.nix` 会带来 JDK 17、Android SDK（platform 34、build-tools 34.0.0、NDK）、`adb` 和 `cwebp`，不用再装别的：

```sh
nix-shell --run './gradlew assembleDebug'
```

只要 `third_party/discord` 存在，它就会自动加上 CMake，并让 Gradle 使用 SDK 自带的 `aapt2`（Gradle 自己下载的那个在 NixOS 上跑不起来）。

## 玩家手册里的图片

应用内的玩家手册就是这份指南，构建时连同各页面用到的截图一起打包进 APK。`PATH` 里有 `cwebp`（来自 `webp` 或 `libwebp` 包）时，构建会把这些图片压到原来的一半左右；没有的话就原样打包，构建也会提示。

## 不用设备截图

`app/src/shots` 里的测试会在你的电脑上用 Robolectric 绘制部分页面，有英语和阿拉伯语两种，按 Thor 的屏幕尺寸，配上虚构的演示数据：不用掌机就能检查布局或翻译，很方便。指南里的真实截图来自设备（[`site/assets/screenshots`](../../../../site/assets/screenshots/README.md) 里有说明）。

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

会把 PNG 写到那个文件夹（只写 `-Ptandem.shots` 不带值时写到 `app/build/shots`）。不加这个属性，就不会额外下载或运行任何东西。每个测试都以它绘制的内容命名（`HandbookShot`、`MonitorHubShot`、`RadiosShot`、`SystemShot` 等等）；每个文件顶部的注释写明了里面有什么。

## 持续集成

每次推送和 pull request 都由 GitHub Actions 构建（[`ci.yml`](../../../../.github/workflows/ci.yml)），debug APK 会作为 artifact 附在该次运行上，不用自己构建就能试用某个 pull request。正式版由 [`release.yml`](../../../../.github/workflows/release.yml) 从 tag 构建，需维护者批准这次运行后才会继续；pull request 的运行永远拿不到它的密钥。见[发布](../../../RELEASING.md)。

## 构建本网站

网站放在 `site/` 里，文档页面由一个没有依赖的小脚本从 `docs/` 里的 Markdown 生成（需要 Node.js 18 或更新版本）：

```sh
node scripts/build-docs.mjs
```

它会写出 `site/docs/`，页面之间或指向标题的链接一旦失效就会报错。脚本开头的注释列出了指南可用、在 GitHub 上也照样好读的扩展写法：`<kbd>A</kbd>` 按键图标、`> [!TIP]` 提示框和 `<details>` 折叠块。想预览的话，用任意静态文件服务器托管 `site/` 就行，比如 `npx serve site` 或 `python3 -m http.server -d site`。
