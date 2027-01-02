import java.util.Properties
import javax.inject.Inject
import org.gradle.process.ExecOperations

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
// Tandem for the guide's pictures (`-Ptandem.pictures`, scripts/pictures.mjs): a debug build with a made-up library of its
// own and a door for adb to open each page. No other build has any of it.
val pictures = providers.gradleProperty("tandem.pictures").isPresent
// The dev app shrunk and optimized like a release (`-Ptandem.fast`), for measuring beside the owner's own Tandem.
val fast = providers.gradleProperty("tandem.fast").isPresent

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

// Two small arm64 executables built with the NDK's clang: the controller passthrough helper (src/padlink, PadLink.kt)
// and the start of device access (src/access, access/Helper.kt). They go into the APK as native libraries (lib*.so, so
// the installer unpacks them, executable, into Tandem's library folder). Without an NDK the app builds without them and
// both features stay hidden.
val padlinkClang: File? = newestInSdk("ndk")?.let { v ->
    val os = System.getProperty("os.name").lowercase()
    val host = when { "linux" in os -> "linux-x86_64"; "mac" in os -> "darwin-x86_64"; else -> "windows-x86_64" }
    File(sdkDir, "ndk/$v/toolchains/llvm/prebuilt/$host/bin/aarch64-linux-android30-clang" + if ("windows" in os) ".cmd" else "")
}?.takeIf { it.isFile }
val padlinkLibs = layout.buildDirectory.dir("padlink/jniLibs")
val buildPrograms = padlinkClang?.let { clang ->
    listOf(Triple("buildPadLink", "padlink/padlink.c", "libpadlink.so"), Triple("buildAccess", "access/letgo.c", "libaccess.so"),
        Triple("buildWatch", "access/watch.c", "libwatch.so")).map { (task, from, to) ->
        tasks.register<Exec>(task) {
            val src = file("src/$from")
            val out = padlinkLibs.map { it.file("arm64-v8a/$to") }
            inputs.file(src)
            outputs.file(out)
            doFirst { out.get().asFile.parentFile.mkdirs() }
            commandLine(clang.path, "-O2", "-Wall", "-Wextra", "-fPIE", "-pie", "-s", "-o", out.get().asFile.path, src.path)
        }
    }
}
if (buildPrograms == null) logger.warn("No NDK found: building without the controller passthrough helper and the handheld's own device access")

// The built-in updater (Updates.kt): checks GitHub for a new release and installs it when asked. F-Droid doesn't allow
// apps that update themselves, so a build for it passes -PselfUpdate=false: BuildConfig.SELF_UPDATE is off and the
// updater never runs or shows (R8 drops its code).
val selfUpdate = providers.gradleProperty("selfUpdate").orNull?.trim()?.lowercase() != "false"
// For screenshots and trying the updater: -PupdateFrom=0.6.0 builds a Tandem that checks for updates as if it were that
// version, so the latest release shows up as new (installing it then fails the signing check on a debug build).
val updateFrom = providers.gradleProperty("updateFrom").orNull?.trim().orEmpty()
// Saves on the player's PC (saves/SaveLink.kt) for Switch games, Animal Crossing's islands among them, need root and are
// still being tried on a handheld: off, and said to be not covered, unless a build passes -PswitchSaves.
val switchSaves = providers.gradleProperty("switchSaves").orNull?.let { it.trim().lowercase() != "false" } ?: false
// -PsaveCheck: a debug app of its own that tries save sync with made-up saves, and can reach no other (src/savecheck).
val saveCheck = providers.gradleProperty("saveCheck").isPresent

android {
    namespace = "io.github.zahakj.tandem"
    compileSdk = 34
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "io.github.zahakj.tandem"
        minSdk = 30
        targetSdk = 34
        versionCode = 46
        versionName = "0.19.0"
        buildConfigField("long", "DISCORD_APP_ID", "${if (withDiscord) discordAppId else "0"}L")
        buildConfigField("boolean", "SELF_UPDATE", selfUpdate.toString())
        buildConfigField("boolean", "PICTURES", "false")
        buildConfigField("boolean", "SWITCH_SAVES", switchSaves.toString())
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
        if (buildPrograms != null) getByName("main").jniLibs.srcDir(padlinkLibs)
        if (shots) {
            getByName("test").java.srcDir("src/shots/java")
            getByName("test").resources.srcDir("src/shots/resources")
            // As below: the pictures say Tandem.
            getByName("debug").res.setSrcDirs(emptyList<Any>())
        }
        if (pictures) getByName("debug").apply {
            java.srcDir("src/pictures/java")
            manifest.srcFile("src/pictures/AndroidManifest.xml")
            // Without src/debug's name for the app: its top bar says Tandem.
            res.setSrcDirs(emptyList<Any>())
        }
        else if (shots) getByName("test").java.srcDir("src/pictures/java")
        if (saveCheck) getByName("debug").apply { java.srcDir("src/savecheck/java"); manifest.srcFile("src/savecheck/AndroidManifest.xml") }
        else if (shots) getByName("test").java.srcDir("src/savecheck/java")
    }
    // For the tests that need more of Android than its names (Robolectric), in every run.
    testOptions.unitTests.isIncludeAndroidResources = true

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
        debug {
            isPseudoLocalesEnabled = true
            // Installs beside the release, with its own data; src/debug/res names it "Tandem (Dev)".
            applicationIdSuffix = if (saveCheck) ".savecheck" else ".dev"
            if (pictures) buildConfigField("boolean", "PICTURES", "true")
            if (fast) {
                isDebuggable = false
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
        }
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

/**
 * Debug builds only, the test app among them: every call that deletes, moves, renames or overwrites a file, and every
 * command, goes through TestGuard (src/debug), which refuses it on the handheld's real files. Done to the compiled
 * classes, so no page has to know of it, and code to come is covered too. A way to change files that TestGuard doesn't
 * know stops the build: give it one there and here. A release is never touched.
 */
abstract class GuardCalls : com.android.build.api.instrumentation.AsmClassVisitorFactory<com.android.build.api.instrumentation.InstrumentationParameters.None> {
    override fun isInstrumentable(classData: com.android.build.api.instrumentation.ClassData) = !classData.className.startsWith("io.github.zahakj.tandem.TestGuard")

    override fun createClassVisitor(classContext: com.android.build.api.instrumentation.ClassContext, nextClassVisitor: org.objectweb.asm.ClassVisitor): org.objectweb.asm.ClassVisitor =
        GuardedClass(classContext.currentClassData.className.replace('.', '/'), nextClassVisitor)
}

class GuardedClass(private val name: String, next: org.objectweb.asm.ClassVisitor) : org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9, next) {
    private val guard = "io/github/zahakj/tandem/TestGuard"
    private val file = "Ljava/io/File;"; private val path = "Ljava/nio/file/Path;"; private val text = "Ljava/lang/String;"

    /** The calls that go to TestGuard's function of the same name, with what they were made on as the first argument. */
    private val known = setOf(
        "android/system/Os.link(${text}${text})V", "java/io/File.delete()Z", "java/io/File.createNewFile()Z", "java/io/File.renameTo($file)Z",
        "kotlin/io/FilesKt.deleteRecursively($file)Z",
        "kotlin/io/FilesKt.writeText($file${text}Ljava/nio/charset/Charset;)V", "kotlin/io/FilesKt.writeText\$default($file${text}Ljava/nio/charset/Charset;ILjava/lang/Object;)V",
        "kotlin/io/FilesKt.appendText($file${text}Ljava/nio/charset/Charset;)V", "kotlin/io/FilesKt.appendText\$default($file${text}Ljava/nio/charset/Charset;ILjava/lang/Object;)V",
        "kotlin/io/FilesKt.writeBytes($file[B)V", "kotlin/io/FilesKt.appendBytes($file[B)V",
        "kotlin/io/FilesKt.copyTo($file${file}ZI)$file", "kotlin/io/FilesKt.copyTo\$default($file${file}ZIILjava/lang/Object;)$file",
        "kotlin/io/FilesKt.copyRecursively($file${file}ZLkotlin/jvm/functions/Function2;)Z", "kotlin/io/FilesKt.copyRecursively\$default($file${file}ZLkotlin/jvm/functions/Function2;ILjava/lang/Object;)Z",
        "java/nio/file/Files.delete($path)V", "java/nio/file/Files.deleteIfExists($path)Z",
        "java/nio/file/Files.move($path$path[Ljava/nio/file/CopyOption;)$path", "java/nio/file/Files.copy($path$path[Ljava/nio/file/CopyOption;)$path",
        "java/nio/file/Files.copy(Ljava/io/InputStream;$path[Ljava/nio/file/CopyOption;)J",
        "java/nio/file/Files.write($path[B[Ljava/nio/file/OpenOption;)$path", "java/nio/file/Files.newOutputStream($path[Ljava/nio/file/OpenOption;)Ljava/io/OutputStream;",
        "java/nio/channels/FileChannel.open($path[Ljava/nio/file/OpenOption;)Ljava/nio/channels/FileChannel;",
        "android/os/ParcelFileDescriptor.open(${file}I)Landroid/os/ParcelFileDescriptor;",
        "android/content/ContentResolver.openOutputStream(Landroid/net/Uri;)Ljava/io/OutputStream;",
        "java/lang/ProcessBuilder.start()Ljava/lang/Process;", "java/lang/ProcessBuilder.redirectOutput($file)Ljava/lang/ProcessBuilder;", "java/lang/ProcessBuilder.redirectError($file)Ljava/lang/ProcessBuilder;", "java/lang/Process.getOutputStream()Ljava/io/OutputStream;",
    )

    /** What a constructor that opens a file for writing may be given: TestGuard's `opens` looks at it first. */
    private val opening = setOf("($file)V", "(${file}Z)V", "($file$text)V", "($text)V", "(${text}Z)V", "($text$text)V", "(${text}I)V")
    private val opens = Regex("java/io/(FileOutputStream|RandomAccessFile|FileWriter|PrintWriter|PrintStream)|android/media/MediaMuxer|android(x/core)?/util/AtomicFile")

    /** Where a command leaves by another way than ProcessBuilder: the function's own start, and what it is given. */
    private val doors = when (name) {
        "io/github/zahakj/tandem/Shell" -> mapOf("shizukuProcess([Ljava/lang/String;)Ljava/lang/Process;" to ("command" to 1))
        "io/github/zahakj/tandem/access/HelperLink" -> mapOf(
            "start(Ljava/util/List;)Ljava/lang/Process;" to ("command" to 1), "script(${text}Ljava/util/List;)Ljava/lang/Process;" to ("script" to 2))
        else -> emptyMap()
    }
    private val found = HashSet<String>()

    /** Whether [call] of [owner] changes files. What is only read, or made where nothing is, isn't here. */
    private fun changes(owner: String, call: String, desc: String): Boolean = when {
        owner == "java/io/File" -> call == "delete" || call == "deleteOnExit" || call == "renameTo" || call == "createNewFile"
        owner.startsWith("kotlin/io/FilesKt") || owner.startsWith("kotlin/io/path/") -> Regex("(write|append|copy|delete|move).*").matches(call)
        owner == "java/nio/file/Files" -> Regex("(delete|move|copy|write).*|new(OutputStream|BufferedWriter|ByteChannel)").matches(call)
        owner == "java/nio/channels/FileChannel" || owner == "java/nio/channels/AsynchronousFileChannel" || owner == "android/os/ParcelFileDescriptor" -> call.startsWith("open")
        owner == "android/content/ContentResolver" || owner == "android/content/ContentProviderClient" ->
            Regex("delete|update|insert|bulkInsert|applyBatch|openOutputStream|open(Typed)?(Asset)?File.*").matches(call)
        owner == "android/provider/DocumentsContract" -> Regex("(delete|rename|move|remove|copy|create)Document").matches(call)
        owner == "androidx/documentfile/provider/DocumentFile" -> call == "delete" || call == "renameTo"
        owner == "android/system/Os" -> call in setOf("rename", "remove", "open", "truncate", "ftruncate", "link", "symlink")
        owner == "android/database/sqlite/SQLiteDatabase" -> call == "openOrCreateDatabase" || call == "deleteDatabase"
        owner == "android/media/MediaRecorder" -> call == "setOutputFile"
        owner == "java/lang/ProcessBuilder" -> call.startsWith("start") || call == "redirectOutput" || call == "redirectError"
        owner == "java/lang/Runtime" -> call == "exec"
        call == "getOutputStream" -> owner == "java/lang/Process" || owner.endsWith("Process")
        opens.matches(owner) -> call == "<init>" && !Regex("\\(Ljava/io/(FileDescriptor|OutputStream|Writer);.*").matches(desc)
        else -> false
    }

    /** The name and arguments of TestGuard's function for a call, null when the call is left as it is. */
    private fun instead(owner: String, call: String, desc: String, static: Boolean): Pair<String, String>? {
        if (!changes(owner, call, desc)) return null
        val on = if (call == "getOutputStream") "java/lang/Process" else owner
        if (on == name || "$on.$call$desc" !in known) throw org.gradle.api.GradleException("$name: TestGuard doesn't know $owner.$call$desc. Add it there and to GuardCalls.")
        return call to if (static) desc else "(L$on;" + desc.drop(1)
    }

    override fun visitMethod(access: Int, method: String, desc: String, signature: String?, exceptions: Array<out String>?): org.objectweb.asm.MethodVisitor {
        val static = org.objectweb.asm.Opcodes.INVOKESTATIC
        return object : org.objectweb.asm.MethodVisitor(api, super.visitMethod(access, method, desc, signature, exceptions)) {
            private var more = 0

            override fun visitCode() {
                super.visitCode()
                val (to, count) = doors[method + desc] ?: return
                found += method + desc
                for (i in 1..count) visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, i)
                super.visitMethodInsn(static, guard, to, desc.substringBefore(')') + ")V", false)
                more = maxOf(more, count)
            }

            override fun visitMethodInsn(op: Int, owner: String, call: String, to: String, own: Boolean) {
                if (call == "<init>" && changes(owner, call, to)) {
                    if (to !in opening) throw org.gradle.api.GradleException("$name: TestGuard doesn't know $owner$to. Add it there and to GuardCalls.")
                    val two = to != "($file)V" && to != "($text)V"
                    visitInsn(if (two) org.objectweb.asm.Opcodes.DUP2 else org.objectweb.asm.Opcodes.DUP)
                    super.visitMethodInsn(static, guard, "opens", to, false)
                    more = maxOf(more, 2)
                    return super.visitMethodInsn(op, owner, call, to, own)
                }
                val (it, args) = instead(owner, call, to, op == static) ?: return super.visitMethodInsn(op, owner, call, to, own)
                super.visitMethodInsn(static, guard, it, args, false)
            }

            /** `File::delete` and its like. */
            override fun visitInvokeDynamicInsn(call: String, to: String, by: org.objectweb.asm.Handle, vararg given: Any) =
                super.visitInvokeDynamicInsn(call, to, by, *Array(given.size) { i ->
                    val h = given[i] as? org.objectweb.asm.Handle ?: return@Array given[i]
                    val (it, args) = instead(h.owner, h.name, h.desc, h.tag == org.objectweb.asm.Opcodes.H_INVOKESTATIC) ?: return@Array h
                    org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC, guard, it, args, false)
                })

            override fun visitMaxs(stack: Int, locals: Int) = super.visitMaxs(stack + more, locals)
        }
    }

    override fun visitEnd() {
        if (found != doors.keys) throw org.gradle.api.GradleException("$name: TestGuard looks for ${doors.keys - found}. Tell GuardCalls where commands leave now.")
        super.visitEnd()
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { it.instrumentation.transformClassesWith(GuardCalls::class.java, com.android.build.api.instrumentation.InstrumentationScope.PROJECT) {} }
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
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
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
    // Tandem Pass's Ed25519 signatures (pass/Ed25519.kt): Tink's constant-time implementation, Apache-2.0. Only its
    // subtle Ed25519Sign/Ed25519Verify are used, so R8 keeps a few classes of it (no keysets, no protobuf).
    implementation("com.google.crypto.tink:tink-android:1.24.0")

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
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.5.0")
    if (shots) {
        testImplementation(composeBom)
        testImplementation("androidx.compose.ui:ui-test-junit4")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
}

if (buildPrograms != null) {
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach { dependsOn(buildPrograms) }
}

/**
 * The Handbook (Handbook.kt): the user guide the website is built from (the Markdown in docs/guide), its translations
 * (docs/i18n/<language>/guide) and the screenshots those pages show (site/assets/screenshots, WebP), copied
 * into the APK's assets at build time as handbook/<language>/<page>.md and handbook/img/<path>. One source, so the
 * app's handbook and the website never differ. A picture retaken with Tandem in a page's language sits at
 * site/assets/screenshots/<language>/<path> and goes in as handbook/img/<language>/<path>; the page keeps the English
 * path and the Handbook (HandbookMd.localPicture) shows the local one in its place. Only pictures a page shows are copied; a picture a page names that
 * isn't there is left out with a warning (the page shows its words instead). With cwebp on the PATH (shell.nix and CI
 * bring it), each picture is made at most 1280 px wide at quality 72, about half the bytes, still sharp on the
 * reader; without it they are copied as the website has them.
 */
abstract class PackHandbook : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val guide: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val translations: ConfigurableFileCollection
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val screenshots: ConfigurableFileCollection
    @get:Internal abstract val root: DirectoryProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun pack() {
        val out = output.get().asFile.resolve("handbook")
        out.deleteRecursively()
        val root = root.get().asFile
        val pages = ArrayList<Pair<String, File>>() // language → page
        guide.get().asFile.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".md") }.forEach { pages += "en" to it }
        translations.files.filter { it.isFile && it.name.endsWith(".md") && it.parentFile.name == "guide" }.forEach { pages += it.parentFile.parentFile.name to it }
        val picture = Regex("""!\[[^\]]*]\(\s*<?([^\s)>]+)""")
        val shots = root.resolve("site/assets/screenshots").canonicalFile
        val copied = HashSet<String>()
        val cwebp = System.getenv("PATH").orEmpty().split(File.pathSeparator).map { File(it, "cwebp") }.firstOrNull { it.canExecute() }
        if (cwebp == null) logger.warn("Handbook: no cwebp on the PATH, so its pictures go in as they are (bigger)")
        for ((lang, md) in pages) {
            val text = md.readText()
            md.copyTo(out.resolve("$lang/${md.name}"), overwrite = true)
            for (m in picture.findAll(text)) {
                val href = m.groupValues[1].substringBefore('#')
                if (href.startsWith("http:") || href.startsWith("https:")) continue
                // From the page's folder, or (a translation that kept the English paths) from docs/guide.
                val file = md.parentFile.resolve(href).canonicalFile.takeIf { it.startsWith(shots) } ?: guide.get().asFile.resolve(href).canonicalFile
                if (!file.startsWith(shots)) continue
                val rel = file.relativeTo(shots).invariantSeparatorsPath
                // The same picture taken in the page's language (screenshots/ar/guide/x.webp), shown in its place.
                val local = shots.resolve("$lang/$rel")
                if (lang != "en" && local.isFile && copied.add("$lang/$rel")) picture(local, out.resolve("img/$lang/$rel"), cwebp)
                if (!copied.add(rel)) continue
                if (file.isFile) picture(file, out.resolve("img/$rel"), cwebp)
                else logger.warn("Handbook: ${md.relativeTo(root)} shows $href, which isn't there")
            }
        }
    }

    /** [from] made smaller with [cwebp] (no wider than 1280 px), or copied as it is. */
    private fun picture(from: File, to: File, cwebp: File?) {
        to.parentFile.mkdirs()
        if (cwebp != null) {
            val b = from.readBytes()
            val width = if (b.size > 30 && String(b, 12, 4, Charsets.US_ASCII) == "VP8X") 1 + (b[24].toInt() and 0xff or (b[25].toInt() and 0xff shl 8) or (b[26].toInt() and 0xff shl 16))
                else if (b.size > 30 && String(b, 12, 4, Charsets.US_ASCII) == "VP8 ") (b[26].toInt() and 0xff or (b[27].toInt() and 0xff shl 8)) and 0x3fff
                else 0
            val resize = if (width > 1280) listOf("-resize", "1280", "0") else emptyList()
            val ok = runCatching { exec.exec { commandLine(listOf(cwebp.path, "-quiet", "-q", "72", "-m", "6") + resize + listOf(from.path, "-o", to.path)) } }.isSuccess
            // Never bigger than what it was made from.
            if (ok && to.isFile && to.length() in 1 until from.length()) return
        }
        from.copyTo(to, overwrite = true)
    }
}

val packHandbook = tasks.register<PackHandbook>("packHandbook") {
    guide.set(rootProject.layout.projectDirectory.dir("docs/guide"))
    translations.from(rootProject.fileTree("docs/i18n") { include("*/guide/*.md") })
    screenshots.from(rootProject.fileTree("site/assets/screenshots") { include("**/*.webp") })
    root.set(rootProject.layout.projectDirectory)
    output.set(layout.buildDirectory.dir("generated/handbook"))
}
androidComponents.onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(packHandbook, PackHandbook::output) }

// Test classes run side by side, each in a process of its own (Tandem's state lives in objects, and a save one class left
// unfinished would fail in the next): a quarter of the computer's threads, or -Ptandem.forks.
tasks.withType<Test>().configureEach {
    maxParallelForks = providers.gradleProperty("tandem.forks").orNull?.toInt() ?: (Runtime.getRuntime().availableProcessors() / 4).coerceAtLeast(1)
    setForkEvery(1)
    // Pictures are packed on every core at once, and packing holds the garbage collector off. Java 17 gives up after two tries
    // and says the memory is full, with most of it free (JDK-8192647): it goes on trying instead.
    jvmArgs("-XX:+UnlockDiagnosticVMOptions", "-XX:+IgnoreUnrecognizedVMOptions", "-XX:GCLockerRetryAllocationCount=1000")
    // -Ptandem.part=2/4: the second of four parts, for several computers side by side (ci.yml). A class's name decides its part,
    // so each one is in exactly one of them and a new test needs no list.
    providers.gradleProperty("tandem.part").orNull?.let { p ->
        val (n, of) = p.split('/').map { it.toInt() }
        require(n in 1..of) { "tandem.part=$p: there is no such part" }
        exclude { f -> !f.isDirectory && f.name.endsWith(".class") && f.name.removeSuffix(".class").substringBefore('$').hashCode().mod(of) != n - 1 }
    }
}

// With -Ptandem.shots=<folder> the PNGs land there (default: app/build/shots).
if (shots) tasks.withType<Test>().configureEach {
    val out = providers.gradleProperty("tandem.shots").get().takeIf { it.isNotBlank() && it != "true" }
    systemProperty("tandem.shots", out ?: layout.buildDirectory.dir("shots").get().asFile.path)
}
