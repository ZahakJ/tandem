package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.MutableState
import io.github.zahakj.tandem.EmulatorFile
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.GetStage
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.Releases
import io.github.zahakj.tandem.ShutDoor
import io.github.zahakj.tandem.data.HomeStore
import java.io.File
import kotlin.concurrent.thread

/**
 * Getting real emulators in the test app, as far as Android's question and never past it: the page and everything behind
 * it are Tandem's own, only the presses are made here. One that is installed is taken for missing. `do emu --es what`:
 * "look" (`id`, `system`), "none", "yes", "cut" (`at`, in percent), "on", "say", "again" (`id`), "no" and "leave".
 */
internal object EmulatorTrial {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var cutAt = -1L
    @Volatile private var wentOn = -1L

    private fun field(of: Any, name: String) = of.javaClass.getDeclaredField(name).apply { isAccessible = true }

    fun act(ctx: Context, intent: Intent): String {
        val id = intent.getStringExtra("id").orEmpty()
        when (val what = intent.getStringExtra("what")) {
            "look" -> {
                val app = EmulatorPicks.load(ctx).app(id) ?: error("no $id")
                @Suppress("UNCHECKED_CAST") val here = field(Emulators, "installed\$delegate").get(null) as MutableState<Set<String>>
                here.value = here.value - app.pkg
                @Suppress("UNCHECKED_CAST") (field(EmulatorGets, "known").get(null) as MutableMap<String, Any>).clear()
                ShutDoor.question = true
                cutAt = -1; wentOn = -1
                check(EmulatorsUi.get(MainActivity.live?.get() ?: error("Tandem is not open"), app.pkg, intent.getStringExtra("system").orEmpty())) { "not offered" }
            }
            // As if no emulator were installed.
            "none" -> { @Suppress("UNCHECKED_CAST") (field(Emulators, "installed\$delegate").get(null) as MutableState<Set<String>>).value = emptySet(); ShutDoor.question = true }
            "yes" -> { EmulatorGets.start(ctx, false); Nav.focusTick++ }
            // Nothing of Tandem's may go online any more, in the middle of a file; the handheld's own network stays as it is.
            "cut" -> { val at = intent.getIntExtra("at", 50); thread {
                while (true) {
                    val j = EmulatorGets.jobs.firstOrNull() ?: break
                    if (j.stage != GetStage.Loading && j.stage != GetStage.Waiting) break
                    val got = EmulatorGets.gotOf(j)
                    if (j.file.size > 0 && got * 100 >= j.file.size * at) { cutAt = got; main.post { HomeStore.updateSettings { it.copy(privateMode = true) } }; break }
                    Thread.sleep(5)
                }
            } }
            "on" -> {
                HomeStore.updateSettings { it.copy(privateMode = false) }
                EmulatorGets.resumed(ctx)
                thread {
                    var least = Long.MAX_VALUE
                    repeat(400) { EmulatorGets.jobs.firstOrNull()?.takeIf { it.stage == GetStage.Loading }?.let { least = minOf(least, EmulatorGets.gotOf(it)) }; Thread.sleep(5) }
                    wentOn = if (least == Long.MAX_VALUE) -1 else least
                }
            }
            // What Tandem itself does with a question it gives up: Android answers it as one that was cancelled.
            "no" -> ctx.packageManager.packageInstaller.abandonSession(field(EmulatorGets, "session").getInt(null))
            // Its card pressed while Android's question stands unanswered behind Tandem.
            "again" -> EmulatorGets.install(ctx, id)
            "leave" -> EmulatorsUi.leave()
            "say" -> return say(ctx)
            else -> error("do what: $what")
        }
        return "ok"
    }

    private fun say(ctx: Context): String {
        val out = ArrayList<String>()
        out += "route ${Nav.route.key} looking ${EmulatorGets.looking} held ${EmulatorGets.held} allow ${EmulatorGets.needsAllow}"
        @Suppress("UNCHECKED_CAST") val known = (field(EmulatorGets, "known").get(null) as Map<String, Pair<Long, EmulatorFile>>).toMap()
        EmulatorGets.offer?.forEach { i -> out += "offer ${i.app.id} ${i.file?.version} ${i.file?.size} ${i.file?.url} ${if (i.app.id in known) "ANSWERED by its maker" else "FELL BACK to the checked release"}" }
        EmulatorGets.jobs.forEach { j -> out += "job ${j.id} ${j.stage} ${j.trouble} ${EmulatorGets.gotOf(j)}/${j.file.size} mark ${j.mark != null}" }
        out += "session ${field(EmulatorGets, "session").getInt(null)}, alive " + ctx.packageManager.packageInstaller.mySessions.joinToString { "${it.sessionId} ${it.appPackageName}" }.ifEmpty { "none" }
        if (cutAt >= 0) out += "cut at $cutAt, went on from $wentOn"
        val files = File(ctx.noBackupFilesDir, "emulators").listFiles().orEmpty()
        out += "files " + files.joinToString { "${it.name}:${it.length()}" }.ifEmpty { "none" }
        for (f in files.filter { it.extension == "apk" }) ctx.packageManager.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES)?.let { p ->
            val want = EmulatorPicks.load(ctx).app(f.nameWithoutExtension)!!
            val certs = p.signingInfo?.apkContentsSigners.orEmpty().map { Releases.sha256(it.toByteArray()) }.toSet()
            out += "apk ${p.packageName} ${p.versionName} package ${p.packageName == want.pkg} certificate ${certs == want.certs}"
        }
        return out.joinToString(" | ")
    }
}
