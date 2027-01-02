package io.github.zahakj.tandem.ui

import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import coil.ImageLoader
import coil.disk.DiskCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The pictures of achievements, as RetroAchievements and Steam give them: small, many, and never changed under one
 * address. Each is asked for once and kept in a folder of its own ([DISK] at most, the oldest go first), whatever the
 * server says about its age, so a cabinet seen before is whole without a network. Decoding is never on the main
 * thread; what was decoded stays in memory up to [MEMORY]. A page says what it shows ([want]) and draws what is here
 * ([of]); reading [arrived] while drawing draws it again as more come in.
 */
internal object Badges {
    private const val DISK = 48L * 1024 * 1024
    private const val MEMORY = 12 * 1024 * 1024
    private const val PAGE = 1024 * 1024
    /** Both services draw theirs at 64; more is never shown sharp by keeping more. */
    private const val MOST_PX = 128
    private const val AGAIN_MS = 60_000L

    /** One picture as paint, [w] by [h]. */
    class Badge(val w: Int, val h: Int, val brush: ShaderBrush)

    private val memory = object : LruCache<String, Badge>(MEMORY) { override fun sizeOf(key: String, value: Badge) = value.w * value.h * 4 }
    private val busy = ConcurrentHashMap.newKeySet<String>()
    private val failed = ConcurrentHashMap<String, Long>()
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(4))
    private val main = Handler(Looper.getMainLooper())
    private val telling = AtomicBoolean()

    /** Goes up when pictures came in. */
    var arrived by mutableIntStateOf(0)
        private set

    private val loader: ImageLoader by lazy {
        val app = Tx.context.applicationContext
        ImageLoader.Builder(app).respectCacheHeaders(false).memoryCachePolicy(CachePolicy.DISABLED)
            .diskCache { DiskCache.Builder().directory(File(app.cacheDir, "badges")).maxSizeBytes(DISK).build() }
            .build()
    }

    /** Nobody looks at them: the last page's worth stays, so the same page opens whole again. */
    fun rest() = memory.trimToSize(PAGE)

    fun of(url: String): Badge? = if (url.isBlank()) null else memory.get(url)

    /** There is none to wait for: no picture, or it could not be had. */
    fun missing(url: String): Boolean = url.isBlank() || failed.containsKey(url)

    /** Some are still on their way, or came and are not told of yet. */
    internal val underway: Boolean get() = busy.isNotEmpty() || telling.get()

    /** Drops what is decoded; what is kept on the device stays. For tests, where the main thread may have dropped what was still to be told. */
    internal fun forgetMemory() { memory.evictAll(); telling.set(false) }

    /** Has every one of [urls] on its way that is not here yet. Cheap to call again. */
    fun want(urls: Collection<String>) {
        val now = System.currentTimeMillis()
        for (url in urls) {
            if (url.isBlank() || memory.get(url) != null || now - (failed[url] ?: 0) < AGAIN_MS || !busy.add(url)) continue
            scope.launch {
                try {
                    val got = load(url)
                    if (got == null) failed[url] = System.currentTimeMillis() else { memory.put(url, got); failed.remove(url) }
                } finally {
                    busy.remove(url)
                    tell()
                }
            }
        }
    }

    private suspend fun load(url: String): Badge? {
        val request = ImageRequest.Builder(Tx.context).data(url).size(MOST_PX).precision(Precision.INEXACT).allowHardware(false)
            // Private mode: only what is kept already (Offline.kt).
            .networkCachePolicy(if (NetGate.closed) CachePolicy.DISABLED else CachePolicy.ENABLED).build()
        val b = ((loader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return null
        if (b.width <= 0 || b.height <= 0) return null
        return Badge(b.width, b.height, ShaderBrush(ImageShader(b.onGpu().asImageBitmap())))
    }

    /** Several that come together are one redraw. */
    private fun tell() { if (telling.compareAndSet(false, true)) main.postDelayed({ telling.set(false); arrived++ }, 40) }
}
