package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/**
 * When Tandem last opened each app, for "Lately" in All apps. Only what Tandem opened itself: it never asks Android how
 * apps are used. In none of the backups; Android itself only ever copies it straight to your own new device.
 */
object AppsOpened {
    const val FILE = "apps-opened.json"

    /** The most apps remembered. */
    const val KEPT = 40

    private val json = Json { ignoreUnknownKeys = true }
    private val writer = Executors.newSingleThreadExecutor()
    private var file: File? = null

    var at by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    @Synchronized fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.applicationContext.filesDir, FILE)
        file = f
        at = decode(runCatching { if (f.isFile) f.readText() else null }.getOrNull())
    }

    fun note(ctx: Context, pkg: String, now: Long = System.currentTimeMillis()) {
        init(ctx)
        val (target, text) = synchronized(this) {
            at = with(at, pkg, now)
            (file ?: return) to json.encodeToString(at)
        }
        writer.execute {
            runCatching { SafeSave.whole(target) { it.writeText(text) } }
        }
    }

    fun decode(text: String?): Map<String, Long> = text?.let { SafeJson.decode<Map<String, Long>>(it, json) } ?: emptyMap()

    fun with(was: Map<String, Long>, pkg: String, now: Long): Map<String, Long> =
        (was + (pkg to now)).entries.sortedByDescending { it.value }.take(KEPT).associate { it.key to it.value }
}
