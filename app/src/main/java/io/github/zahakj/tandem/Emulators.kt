package io.github.zahakj.tandem

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/**
 * Which apps are installed. Read once, then kept up to date from the system's package broadcasts, so checking an
 * emulator never touches the package manager on the UI thread.
 */
object Emulators {
    /** Compose state: menus and the Systems screen update the moment an emulator is installed or removed. */
    var installed by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Bumped on every package change; lets the library pick up newly installed Android games. */
    var changes by mutableIntStateOf(0)
        private set

    @Volatile private var ready = false
    private val worker = Executors.newSingleThreadExecutor()

    fun isInstalled(pkg: String): Boolean = pkg in installed

    /** True once package changes are watched ([changes] counts them). */
    val watching: Boolean get() = ready

    /** Reads the installed list the first time; later calls are free. Safe from any thread. */
    fun refresh(ctx: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            val app = ctx.applicationContext
            installed = read(app)
            listen(app)
            ready = true
        }
    }

    private fun read(ctx: Context): Set<String> =
        runCatching { ctx.packageManager.getInstalledApplications(0).map { it.packageName }.toSet() }.getOrDefault(emptySet())

    private fun listen(ctx: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                // Re-read off the main thread; a whole list is simpler and safer than patching the set.
                worker.execute {
                    installed = read(ctx)
                    changes++
                    EmulatorGets.noticed(ctx)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else ctx.registerReceiver(receiver, filter)
    }

    /** Opens [pkg] as its launcher icon does; false when it has no launcher entry. */
    fun openApp(ctx: Context, pkg: String): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            Log.i("Tandem", "Nothing opens $pkg")
            false
        }
    }

    /**
     * Opens the web address the person gave [spec]'s emulator in their own platforms.json; false when there is none.
     * Tandem's own emulators are never sent anywhere: it gets them itself (EmulatorGets.kt).
     */
    fun openOwnPlace(ctx: Context, spec: LaunchSpec): Boolean {
        val page = spec.ownPlace ?: return false
        return runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.i("Tandem", "Nothing opens the page given for an emulator") }.isSuccess
    }
}
