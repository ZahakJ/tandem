package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.data.CoverShapeCache
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A screen being composed reads states from a snapshot, taken as it began. A state another thread makes after that is
 * unknown to it, and reading it stops Tandem. Here that thread always comes in between.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EarlyStatesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After fun unset() { Libraries.all = null; FileChecks.clear() }

    /** [make] on another thread once a screen has begun, then [read] in that screen. */
    private fun <T> begun(make: () -> Unit, read: () -> T): T {
        val screen = Snapshot.takeMutableSnapshot()
        try {
            var wrong: Throwable? = null
            Thread { try { make() } catch (e: Throwable) { wrong = e } }.apply { start(); join() }
            wrong?.let { throw it }
            return screen.enter(read)
        } finally { screen.dispose() }
    }

    /** The class [name] as in a new start: made again, whoever used it before in this run. */
    private class Anew(private val name: String) : ClassLoader(EarlyStatesTest::class.java.classLoader) {
        override fun loadClass(n: String, resolve: Boolean): Class<*> {
            if (n != name && !n.startsWith("$name$")) return super.loadClass(n, resolve)
            return findLoadedClass(n) ?: getResourceAsStream(n.replace('.', '/') + ".class")!!.use { it.readBytes() }.let { defineClass(n, it, 0, it.size) }
        }
    }

    private fun states(c: Class<*>): List<Pair<String, Any>> = c.declaredFields
        .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) }
        .onEach { it.isAccessible = true }
        .flatMap { f -> f.get(null).let { v -> if (v is Array<*>) v.toList() else listOf(v) }.mapNotNull { v -> v?.let { f.name to it } } }
        .filter { (_, v) -> v is State<*> || v is androidx.compose.runtime.snapshots.StateObject || v is androidx.compose.animation.core.Animatable<*, *> }

    private fun look(v: Any) {
        when (v) {
            is State<*> -> v.value
            is List<*> -> v.size
            is Map<*, *> -> v.size
            is androidx.compose.animation.core.Animatable<*, *> -> v.value
        }
    }

    /** What of [name]'s states a screen already begun can't read, when another thread is the first to need them. */
    private fun unread(name: String): List<String> {
        var c: Class<*>? = null
        val made = ArrayList<Pair<String, Any>>()
        return begun({ c = Class.forName(name, true, Anew(name)); made += states(c!!) }) {
            made.mapNotNull { (n, v) -> try { look(v); null } catch (e: IllegalStateException) { "${name.substringAfterLast('.')}.${n.substringBefore('$')}" } }
        }.distinct()
    }

    /** Making one calls nobody who waits for changes: it is done under all kinds of locks, a class's first start among them. */
    @Test fun nobodyIsCalled() {
        val other = androidx.compose.runtime.mutableStateOf(0)
        Snapshot.sendApplyNotifications()
        var called = 0
        val waits = Snapshot.registerApplyObserver { _, _ -> called++ }
        try {
            other.value = 1
            Thread { io.github.zahakj.tandem.data.mutableStateOf(1); io.github.zahakj.tandem.data.mutableStateMapOf<String, Int>(); io.github.zahakj.tandem.data.mutableStateListOf<Int>() }.apply { start(); join() }
            assertEquals(0, called)
            Snapshot.sendApplyNotifications()
            assertEquals("the change itself is still told", 1, called)
        } finally { waits.dispose() }
    }

    @Test fun whatRuns() = assertEquals(emptyList<String>(), unread("io.github.zahakj.tandem.RunningGames"))
    @Test fun whatIsStored() = assertEquals(emptyList<String>(), unread("io.github.zahakj.tandem.StorageInfo"))

    /**
     * Every object, what a class keeps for all of its kind and what stands in no class, in the files that make their states
     * with data/States.kt: background work gets to those too. A file that goes back to Compose's own makers is not looked at.
     */
    @Test fun whateverIsReachedInTheBackground() {
        Store.init(ctx); SystemPrefs.init(ctx); Media.init(ctx)
        val root = File("src/main/java")
        val names = root.walk().filter { it.extension == "kt" && it.name != "States.kt" }.flatMap { f ->
            val text = f.readText()
            if (!Regex("""zahakj\.tandem\.data\.mutable\w*Of\b""").containsMatchIn(text)) emptySequence()
            else Regex("""^(?:internal |private |data )*(?:object|class) (\w+)""", RegexOption.MULTILINE).findAll(text).map { it.groupValues[1] }.plus(f.nameWithoutExtension + "Kt").map { f.parentFile!!.relativeTo(root).path.replace('/', '.') + "." + it }
        }.filter { n -> runCatching { Class.forName(n, false, javaClass.classLoader) }.getOrNull()?.declaredFields.orEmpty().any { java.lang.reflect.Modifier.isStatic(it.modifiers) && "androidx.compose" in it.type.name } }.toList()
        assertEquals("found", true, names.size > 80)
        val wrong = ArrayList<String>()
        for (n in names) try { wrong += unread(n) } catch (e: Throwable) { wrong += "$n: ${(e.cause ?: e)}" }
        assertEquals(emptyList<String>(), wrong)
    }

    /** The shapes of covers, kept from last time, read while the shelf is being composed. */
    @Test fun aCoversShape() {
        Store.init(ctx); SystemPrefs.init(ctx); Media.init(ctx)
        val roms = Library.romsDir.apply { deleteRecursively(); mkdirs() }
        FileChecks.clear()
        val p = Platform("c64", "c64", "c64", listOf("c64"), setOf("rom"), emptySet(), listOf("c64"), emptyList(), emptySet())
        val g = Game(p, File(roms, "c64/Kite.rom"), "Kite", null)
        val cover = File(roms, "downloaded_media/c64/covers/Kite.png").apply { parentFile!!.mkdirs(); writeText("x") }
        Libraries.all = listOf(PlatformLibrary(p, listOf(g), ArtIndex(p.artIds, false, listOf(roms))))
        assertEquals(cover, Libraries.of(g)?.box(g))
        val kept = File(ctx.filesDir, "cover-shapes.tsv")
        kept.writeText(CoverShapeCache.text(listOf(CoverShapeCache.line(g.key, 0.72f, CoverShapeCache.Stamp.of(cover)))))
        fun field(n: String) = CoverShapes::class.java.getDeclaredField(n).apply { isAccessible = true }.get(null)
        @Suppress("UNCHECKED_CAST") val shapes = field("shapes") as MutableMap<String, MutableState<Float?>>
        shapes.clear(); (field("started") as AtomicBoolean).set(false)
        try {
            val screen = Snapshot.takeMutableSnapshot()
            try {
                CoverShapes.load(ctx)
                val until = System.currentTimeMillis() + 10_000
                while (shapes.isEmpty() && System.currentTimeMillis() < until) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
                assertEquals("read", 1, shapes.size)
                assertEquals("at once, never none first", 0.72f, screen.enter { CoverShapes.of(ctx, g) })
            } finally { screen.dispose() }
        } finally { shapes.clear(); kept.delete(); roms.deleteRecursively(); Store.remove(g.key) }
    }
}
