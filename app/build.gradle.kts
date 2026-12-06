import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Discord status (DiscordPresence.kt). Discord's Social SDK is proprietary, so it is never in the repository: a builder
// who has it puts discord_partner_sdk.aar under third_party/discord/ and the application ID in local.properties
// (`discord.appId`, or a `discord.appId` Gradle property); see docs/guide/building.md. Without both, the app builds
// as before: a no-op backend (src/nodiscord) and no Discord setting.
val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) } }
val discordAppId = (localProps.getProperty("discord.appId") ?: providers.gradleProperty("discord.appId").orNull)
    ?.trim()?.takeIf { it.matches(Regex("[0-9]+")) }
val discordAar = rootProject.file("third_party/discord").takeIf { it.isDirectory }?.walkTopDown()
    ?.filter { it.isFile && it.name == "discord_partner_sdk.aar" }?.sortedBy { "debug" in it.path }?.firstOrNull()

val sdkDir: String? = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: localProps.getProperty("sdk.dir")

/** The newest NDK or CMake ([what]: "ndk", "cmake") installed in the Android SDK, so a read-only SDK (Nix) needs no download. */
fun newestInSdk(what: String): String? {
    val sdk = sdkDir ?: return null
    val parts = { v: String -> v.split('.').map { it.toIntOrNull() ?: 0 } }
    return File(sdk, what).listFiles()?.filter { it.isDirectory }?.map { it.name }
        ?.maxWithOrNull { a, b -> parts(a).zip(parts(b)).map { (x, y) -> x.compareTo(y) }.firstOrNull { it != 0 } ?: 0 }
}

// Screenshots without a device (`-Ptandem.shots`, see docs/guide/building.md): Robolectric draws a screen at the
// Thor's top-screen size into PNGs. Off by default, so ordinary builds and tests fetch and run nothing more.
val shots = providers.gradleProperty("tandem.shots").isPresent

val discordNdk = if (discordAar != null) newestInSdk("ndk") else null
val withDiscord = discordAar != null && discordAppId != null && discordNdk != null
if (discordAar != null && !withDiscord) {
    logger.warn("Discord SDK found but " + (if (discordAppId == null) "no discord.appId" else "no NDK installed") + ": building without Discord")
}
// Tandem's release APKs (and so every in-app update) carry Discord status: a release build without the SDK stops here
// rather than ship an update that quietly takes it away (docs/RELEASING.md). Building from source without the SDK,
// pass -Ptandem.noDiscord to build a release anyway. Debug builds never need it.
val noDiscord = providers.gradleProperty("tandem.noDiscord").isPresent
if (!withDiscord && !noDiscord) gradle.taskGraph.whenReady {
    val release = allTasks.filter { it.project == project && it.name.contains("Release") && (it.name.startsWith("assemble") || it.name.startsWith("bundle") || it.name.startsWith("package")) }
    if (release.isNotEmpty()) throw GradleException(
        "A release build without Discord status: " +
            (if (discordAar == null) "no discord_partner_sdk.aar under third_party/discord" else if (discordAppId == null) "no discord.appId in local.properties" else "no NDK installed") +
            ". Link the SDK and local.properties (docs/RELEASING.md), or pass -Ptandem.noDiscord to build without it.",
    )
}

// Controller passthrough helper (src/padlink/padlink.c, PadLink.kt): a small arm64 executable built with the NDK's
// clang. It goes into the APK as a native library (lib*.so, so the installer unpacks it, executable, into Tandem's
// library folder, where Shizuku or su can run it). Without an NDK the app builds without it and the feature stays
// hidden.
val padlinkClang: File? = newestInSdk("ndk")?.let { v ->
    val os = System.getProperty("os.name").lowercase()
    val host = when { "linux" in os -> "linux-x86_64"; "mac" in os -> "darwin-x86_64"; else -> "windows-x86_64" }
    File(sdkDir, "ndk/$v/toolchains/llvm/prebuilt/$host/bin/aarch64-linux-android30-clang" + if ("windows" in os) ".cmd" else "")
}?.takeIf { it.isFile }
val padlinkLibs = layout.buildDirectory.dir("padlink/jniLibs")
val buildPadLink = padlinkClang?.let { clang ->
    tasks.register<Exec>("buildPadLink") {
        val src = file("src/padlink/padlink.c")
        val out = padlinkLibs.map { it.file("arm64-v8a/libpadlink.so") }
        inputs.file(src)
        outputs.file(out)
        doFirst { out.get().asFile.parentFile.mkdirs() }
        commandLine(clang.path, "-O2", "-Wall", "-Wextra", "-fPIE", "-pie", "-s", "-o", out.get().asFile.path, src.path)
    }
}
if (buildPadLink == null) logger.warn("No NDK found: building without the controller passthrough helper")

// The built-in updater (Updates.kt): checks GitHub for a new release and installs it when asked. F-Droid doesn't allow
// apps that update themselves, so a build for it passes -PselfUpdate=false: BuildConfig.SELF_UPDATE is off and the
// updater never runs or shows (R8 drops its code).
val selfUpdate = providers.gradleProperty("selfUpdate").orNull?.trim()?.lowercase() != "false"
// For screenshots and trying the updater: -PupdateFrom=0.6.0 builds a Tandem that checks for updates as if it were that
// version, so the latest release shows up as new (installing it then fails the signing check on a debug build).
val updateFrom = providers.gradleProperty("updateFrom").orNull?.trim().orEmpty()

android {
    namespace = "io.github.zahakj.tandem"
    compileSdk = 34
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "io.github.zahakj.tandem"
        minSdk = 30
        targetSdk = 34
        versionCode = 22
        versionName = "0.13.1"
        buildConfigField("long", "DISCORD_APP_ID", "${if (withDiscord) discordAppId else "0"}L")
        buildConfigField("boolean", "SELF_UPDATE", selfUpdate.toString())
        buildConfigField("String", "UPDATE_FROM", "\"$updateFrom\"")
        manifestPlaceholders["selfUpdate"] = selfUpdate.toString()
        if (withDiscord) {
            // Where Discord sends the authorization back: discord-<application ID>:/authorize/callback.
            manifestPlaceholders["discordScheme"] = "discord-$discordAppId"
            // The SDK's native library is about 9 MB per ABI; Tandem's handhelds are 64-bit ARM.
            ndk { abiFilters += "arm64-v8a" }
        }
    }

    if (withDiscord) {
        ndkVersion = discordNdk!!
        externalNativeBuild {
            cmake {
                path = file("src/discord/cpp/CMakeLists.txt")
                newestInSdk("cmake")?.let { version = it }
            }
        }
    }
    sourceSets {
        getByName("main").java.srcDir(if (withDiscord) "src/discord/java" else "src/nodiscord/java")
        // Build-type manifests merge over the main one: the SDK's sign-in activity and its redirect, only with the SDK.
        if (withDiscord) listOf("debug", "release").forEach { getByName(it).manifest.srcFile("src/discord/AndroidManifest.xml") }
        // The SDK's open-source notices travel with every APK that carries it (assets/licenses/).
        if (withDiscord) {
            val sdkRoot = rootProject.file("third_party/discord").canonicalFile
            val notices = generateSequence(discordAar!!.canonicalFile.parentFile) { it.parentFile }
                .takeWhile { it.path.startsWith(sdkRoot.path) }.firstNotNullOfOrNull { dir ->
                dir.resolve("License-Notices.txt").takeIf { it.isFile }
            }
            val out = layout.buildDirectory.dir("generated/discordNotices").get().asFile
            if (notices != null) {
                out.resolve("licenses").mkdirs()
                notices.copyTo(out.resolve("licenses/discord-social-sdk-notices.txt"), overwrite = true)
                getByName("main").assets.srcDir(out)
            }
        }
        if (buildPadLink != null) getByName("main").jniLibs.srcDir(padlinkLibs)
        if (shots) getByName("test").java.srcDir("src/shots/java")
    }
    if (shots) testOptions.unitTests.isIncludeAndroidResources = true

    // Local release signing. CI (the release workflow) builds unsigned and signs with apksigner, so nothing here
    // applies there. Locally, a keystore.properties in the project root (storeFile, storePassword, keyAlias,
    // keyPassword; never committed) signs with the release key; without one, release builds are signed with the
    // debug key so `assembleRelease` gives an installable, fast APK for testing. See docs/PERFORMANCE.md.
    val keystoreProps = rootProject.file("keystore.properties").takeIf { it.isFile }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }
    }
    val onCi = System.getenv("CI") == "true"
    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // en-XA (accented and a third longer) and ar-XB (right to left) for checking text fits and nothing is left
        // in English, set with `adb shell cmd locale set-app-locales` (docs/TRANSLATING.md). Debug builds only.
        debug { isPseudoLocalesEnabled = true }
        release {
            // R8 shrinks and optimizes (inlining, removing Compose's debug-only paths). That matters a lot for
            // Compose: a debug build runs unoptimized code and stutters whenever a new screen is composed.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (withDiscord) proguardFiles("src/discord/proguard-rules.pro")
            signingConfig = when {
                keystoreProps != null -> signingConfigs.getByName("release")
                onCi -> null
                else -> signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Native libraries are unpacked on install, so the passthrough helper can be run as a program.
    packaging { jniLibs { useLegacyPackaging = true } }
    // A string not translated yet shows in English (docs/TRANSLATING.md); StringResourcesTest checks the rest.
    lint { disable += "MissingTranslation" }
    buildFeatures {
        compose = true
        buildConfig = true
        prefab = withDiscord
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // A frame of a video as its picture (clips in the Gallery).
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    // Video wallpapers and video snaps (muted, looping, hardware decoded).
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    // Optional: lets Tandem check whether an emulator is still running, so it can resume instead of restart.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // Installs the baseline profile (src/main/baseline-prof.txt) on sideloaded installs, so ART compiles the hot
    // paths (Compose, the main screens) ahead of time instead of interpreting them on the first transitions.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Frame timing overlay (Settings › Data & about › Developer): logs janky frames with the current screen.
    implementation("androidx.metrics:metrics-performance:1.0.0-beta01")
    // QR codes for Share my look's Show QR (LookScreens.kt): ZXing's encoder only, Apache-2.0 (GPL-3.0 compatible).
    implementation("com.google.zxing:core:3.5.3")

    if (withDiscord) {
        implementation(files(discordAar!!))
        // The SDK's sign-in opens a Custom Tab when the Discord app isn't installed.
        implementation("androidx.browser:browser:1.8.0")
    }

    // JVM unit tests (./gradlew testDebugUnitTest). kxml2 is the XML pull parser Android itself uses.
    testImplementation("junit:junit:4.13.2")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    // A real SQLite for GameNativeLibraryTest: GameNative's database read with the same queries as on the device.
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    if (shots) {
        testImplementation("org.robolectric:robolectric:4.14.1")
        testImplementation(composeBom)
        testImplementation("androidx.compose.ui:ui-test-junit4")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
}

if (buildPadLink != null) {
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach { dependsOn(buildPadLink) }
}

// With -Ptandem.shots=<folder> the PNGs land there (default: app/build/shots).
if (shots) tasks.withType<Test>().configureEach {
    val out = providers.gradleProperty("tandem.shots").get().takeIf { it.isNotBlank() && it != "true" }
    systemProperty("tandem.shots", out ?: layout.buildDirectory.dir("shots").get().asFile.path)
}
