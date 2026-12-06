package io.github.zahakj.tandem

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.profileinstaller.ProfileVerifier

/**
 * Compiles Tandem with its baseline profile soon after an install or update, through Shizuku.
 *
 * Installed from an APK, Android leaves Tandem interpreted and JIT-compiled (`dumpsys package dexopt` says
 * `status=verify reason=install`) until its background dexopt, which only runs while the device sits idle on a
 * charger, often days later. Until then scrolling is rougher: on a Retroid Pocket Duo the 99th percentile frame time
 * roughly doubled (docs/PERFORMANCE.md, "Release build"). With Shizuku, Tandem asks for the same compilation itself,
 * once per installed version, half a minute after it starts. Android doesn't restart it for that: like the nightly
 * dexopt, the compiled code is used from Tandem's next start.
 */
object SelfCompile {
    private const val TAG = "TandemPerf"
    private const val PREFS = "self_compile"
    private const val DONE = "done_for"

    /** After start, so the first frames don't wait and profileinstaller has written the profile. */
    private const val AFTER_START_MS = 30_000L

    /**
     * Whether to compile now: not done yet for this version, and not compiled with the profile already (the nightly
     * dexopt, an app store). No need to wait for profileinstaller: on Android 14 and later ART reads the baseline
     * profile from the APK itself (assets/dexopt/baseline.prof), and profileinstaller may not have written one at all.
     */
    internal fun wanted(doneFor: String?, version: String, compiled: Boolean): Boolean = doneFor != version && !compiled

    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        if (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return
        val info = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull() ?: return
        val version = "${info.longVersionCode}:${info.lastUpdateTime}"
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(DONE, null) == version) return
        Thread({
            try {
                Thread.sleep(AFTER_START_MS)
                val status = ProfileVerifier.getCompilationStatusAsync().get(20, java.util.concurrent.TimeUnit.SECONDS)
                if (!wanted(prefs.getString(DONE, null), version, status.isCompiledWithProfile)) {
                    if (status.isCompiledWithProfile) prefs.edit().putString(DONE, version).apply()
                    return@Thread
                }
                if (!Shell.waitReady(60_000)) return@Thread
                val out = Shell.run("cmd", "package", "compile", "-m", "speed-profile", "-f", app.packageName)
                if (out?.contains("Success") == true) {
                    prefs.edit().putString(DONE, version).apply()
                    Log.i(TAG, "Compiled with the baseline profile through Shizuku (used from the next start)")
                } else {
                    Log.w(TAG, "Compiling through Shizuku didn't work: ${out?.trim()}")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Self-compile skipped", t)
            }
        }, "tandem-compile").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }
}
