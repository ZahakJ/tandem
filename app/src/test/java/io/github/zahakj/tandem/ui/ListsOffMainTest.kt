package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.ThisWeek
import io.github.zahakj.tandem.data.AppPrefs
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.SmartRule
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WeekStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * The homes' lists are made in the background ([fromLibrary]) while the main thread changes what they are made of and
 * makes tiles of its own: nothing breaks, and once it is quiet the tiles are the ones the main thread makes alone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ListsOffMainTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val pm = Shadows.shadowOf(ctx.packageManager)
    private val main = Shadows.shadowOf(android.os.Looper.getMainLooper())
    private val apps = (0 until 24).map { "made.up.app$it" }
    private lateinit var games: List<Game>

    @Before fun start() {
        Lang.init(ctx); Lang.choose("en")
        Store.init(ctx); HomeStore.init(ctx); IconGridStore.init(ctx); OwnStore.init(ctx); AppPrefs.init(ctx); WeekStore.init(ctx); PlayNextStore.init(ctx)
        Emulators.refresh(ctx)
        val all = Platforms.all(ctx)
        Libraries.all = listOf("snes", "gba", "nes").map { id ->
            val p = all.first { it.id == id }
            PlatformLibrary(p, (0 until 60).map { Game(p, File(Library.romsDir, "$id/Made up %02d.zip".format(it)), "Made up %02d".format(it), null) }, ArtIndex(p.artIds, true, emptyList(), Library.romsDir))
        }
        games = Libraries.games
        for ((i, pack) in listOf("one", "two").withIndex()) {
            val dir = File(ThemePacks.tandemDir, pack).apply { mkdirs() }
            File(dir, "theme.json").writeText("""{"name":"$pack"}""")
            for (s in listOf("snes", "gba")) File(dir, "systems/$s").apply { mkdirs() }.let { d ->
                File(d, "icon.png").outputStream().use { Bitmap.createBitmap(8 + i, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        IconGridStore.update { c ->
            c.copy(
                added = apps.map { "app:$it" },
                folders = listOf(
                    HomeFolder("a", "First", listOf("s:snes", "app:${apps[0]}", "folder:b")), HomeFolder("b", "Second", listOf("game:${games[0].key}", "app:${apps[1]}", "s:gba")),
                    HomeFolder("s", "Smart", rule = SmartRule(favorites = true)),
                ),
            )
        }
    }

    @After fun clean() { Libraries.all = null; IconGridStore.update { it.copy(added = emptyList(), folders = emptyList(), styles = emptyMap()) }; games.forEach { Store.remove(it.key) } }

    private fun launcher(pkg: String) = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main"; applicationInfo = ApplicationInfo().apply { packageName = pkg } } }
    private val lock: Any = org.robolectric.shadows.ShadowPackageManager::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(null)!!
    private fun install(pkg: String, there: Boolean) {
        val open = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        // Whoever asks the made-up package manager holds its lock, but its list of what opens an app is changed without: asked
        // meanwhile, it threw a ConcurrentModificationException no device can. Changed under the same lock, as a real one does.
        synchronized(lock) {
            if (there) {
                pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = ApplicationInfo().apply { packageName = pkg; name = pkg } })
                @Suppress("DEPRECATION") pm.addResolveInfoForIntent(open, launcher(pkg))
            } else { @Suppress("DEPRECATION") pm.removeResolveInfosForIntent(open, pkg); pm.removePackage(pkg) }
        }
        val was = Emulators.changes
        ctx.sendBroadcast(Intent(if (there) Intent.ACTION_PACKAGE_ADDED else Intent.ACTION_PACKAGE_REMOVED, Uri.parse("package:$pkg")).setPackage(ctx.packageName))
        main.idle()
        val until = System.nanoTime() + 5_000_000_000
        while (Emulators.changes == was) { assertTrue("the change was not heard of", System.nanoTime() < until); Thread.sleep(0, 200_000) }
    }

    private fun words(c: GridCatalog): Map<String, String?> =
        (c.present() + c.defaults + listOf("genres", "col:continue", "folder:a", "folder:b", "folder:s") + apps.map { "app:$it" }).distinct().associateWith { k -> c.item(k)?.let { "${it.title}|${it.type}|${it.detail}|${it.blurb}|${it.art}|${it.games.size}" } }

    @Test fun changesWhileListsAreMade() {
        val wrong = AtomicReference<Throwable>()
        val over = AtomicBoolean(false)
        val made = AtomicInteger()
        val shown = AtomicReference(GridCatalog(ctx, Libraries.all!!).also(::words))
        val makers = (0 until 3).map { n ->
            thread(name = "maker $n") {
                try {
                    while (!over.get()) {
                        // Every thread its own new catalog, and all of them the one that shows as the old, as in the app.
                        val next = GridCatalog(ctx, Libraries.all!!)
                        words(next)
                        val kept = next.after(shown.get())
                        if (n == 0) shown.set(kept)
                        Collections.home(); Collections.genres(); Collections.continuePlaying(); ThisWeek.board()
                        made.incrementAndGet()
                    }
                } catch (t: Throwable) { if (wrong.compareAndSet(null, t)) System.getProperty("tandem.shots")?.let { File(it, "lists").apply { mkdirs() }.resolve("fault.txt").writeText(t.stackTraceToString()) } }
            }
        }
        val rng = kotlin.random.Random(7)
        val there = HashSet<String>()
        val own = OwnStatus(OwnStatus.newId(), "Dropped")
        OwnStore.update { it.with(own) }
        try {
            for (round in 0 until ROUNDS) {
                val g = games[rng.nextInt(games.size)]
                Store.update(g.key) { it.copy(title = "Made up $round", rating = rng.nextFloat(), favorite = !it.favorite, lastPlayed = round.toLong(), playSeconds = it.playSeconds + 60, status = own.id.takeIf { rng.nextBoolean() }, genres = listOf("Genre ${round % 5}")) }
                val pkg = apps[rng.nextInt(apps.size)]
                when (round % 4) {
                    0 -> AppPrefs.update(pkg) { it.copy(name = "Name $round".takeIf { rng.nextBoolean() }) }
                    1 -> IconGridStore.renameFolder(if (rng.nextBoolean()) "a" else "b", "Folder $round")
                    2 -> OwnStore.update { it.rated(g.key, 1 + round % 10) }
                    else -> IconGridStore.setStyle("folder:a", FolderStyle(color = 0xFF000000.toInt() or rng.nextInt(0xFFFFFF)))
                }
                if (round % 50 == 0) {
                    Store.updateSettings { it.copy(look = it.look.copy(iconPack = "pack:" + if (round % 100 == 0) "one" else "two")) }
                    ThemePacks.reloadForStart(Store.allSettings.look)
                }
                if (round % 10 == 0) {
                    val comes = there.add(pkg) || !there.remove(pkg)
                    install(pkg, comes)
                    val says = Dock.launchable(ctx, pkg)
                    assertEquals("round $round: $pkg is ${if (comes) "there" else "gone"}; asked afresh: ${Dock.launchIntent(ctx, pkg) != null}, once more: ${Dock.launchable(ctx, pkg)}, changes ${Emulators.changes}", comes, says)
                }
                // The main thread's own tiles, of the catalog that shows.
                val c = shown.get()
                c.item("app:$pkg"); c.item("folder:a"); c.item("game:${g.key}")
                wrong.get()?.let { throw AssertionError("round $round: " + it.stackTraceToString().lines().filter { l -> "junit" !in l }.take(16).joinToString(" | ") { l -> l.trim() }, it) }
            }
        } finally { over.set(true); makers.forEach { it.join(20_000) } }
        assertNull(wrong.get())
        assertTrue("only ${made.get()} lists were made meanwhile", made.get() > 50)
        // Quiet again: made in the background, and made here alone.
        val was = shown.get()
        val last = AtomicReference<GridCatalog>()
        thread { last.set(GridCatalog(ctx, Libraries.all!!).after(was)) }.join()
        assertEquals(words(GridCatalog(ctx, Libraries.all!!)), words(last.get()))
        // Every app put on the home shows while it is installed, and only then.
        assertTrue(there.isNotEmpty() && there.size < apps.size)
        assertEquals(there.sorted(), apps.filter { last.get().item("app:$it") != null }.sorted())
        val again = AtomicReference<GridCatalog>()
        thread { again.set(GridCatalog(ctx, Libraries.all!!).after(last.get())) }.join()
        assertSame("nothing changed: the one that shows stays", last.get(), again.get())
    }

    private companion object { const val ROUNDS = 4000 }
}
