package io.github.zahakj.tandem.ui

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.GridJson
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.OwnPlace
import io.github.zahakj.tandem.data.OwnPlaces
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Any of Tandem's own apps put on the grid by hand is there, beside the bar or not, and still is after a restart, an import and an update. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class OwnAppsAddedTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val file get() = File(ctx.filesDir, "icon-grid.json")
    private val undo get() = File(ctx.filesDir, "cocoon-undo.json")
    private val backup get() = File(io.github.zahakj.tandem.Library.romsDir, "backups/cocoon_backup_2026-12-01_10-00-00")
    private val all get() = BuiltInApps.all.map { it.key }

    @Before fun fresh() {
        // The store keeps the folder of the first test it was started in: this one's is another.
        IconGridStore::class.java.getDeclaredField("dir").apply { isAccessible = true }.set(null, null)
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().library()
        undo.delete()
        Store.updateSettings { it.copy(look = Look(homeLayout = "grid")) }
        HomeStore.updateSettings { it.copy(dock = null, showDock = true) }
        IconGridStore.update { IconGridConfig(own = OwnPlaces.VERSION) }
    }

    @After fun clean() { undo.delete(); backup.deleteRecursively(); IconGridStore.update { IconGridConfig(own = OwnPlaces.VERSION) } }

    private fun catalog() = GridCatalog(ctx, Libraries.all.orEmpty())

    /** As New › Tandem app does it, in the first free spot and in one further on. */
    private fun addByHand(keys: List<String>) = keys.forEachIndexed { i, k ->
        val item = catalog().item(k) ?: error("no tile for $k")
        if (i % 2 == 0) IconGridStore.add(k, item.default) else IconGridStore.addAt(k, item.default, homeShown(), 6 + i)
    }

    /** What is on file is what a new start reads; then the start's own tidying. */
    private fun restart() {
        written()
        IconGridStore.reload()
        OwnApps.tidy(ctx)
    }

    private fun written() {
        val want = IconGridStore.config
        for (i in 1..100) { if (GridJson.read(file) == want) break; Thread.sleep(20) }
        assertEquals("written", want, GridJson.read(file))
    }

    /** Older Tandems' file, read as the new one starts; nothing still on its way to the file comes after it. */
    private fun update(c: IconGridConfig) { written(); file.writeText(GridJson.encode(c)); IconGridStore.reload(); OwnApps.tidy(ctx) }

    private fun missing(): List<String> { val shown = catalog().arranged(); return all.filter { k -> k !in shown || OwnPlace.Home !in OwnApps.places(OwnPlaces.idOf(k)!!) } }

    private fun bring(vararg pods: String) {
        val tiles = pods.withIndex().joinToString(",") { (i, p) -> """{"screen":"home","col":$i,"row":0,"item_type":"APP","ref":{"path":"pod/$p"}}""" }
        File(backup, "categories/layout/grid_v1.json").apply { parentFile!!.mkdirs() }.writeText("""{"folders":[],"placements":[$tiles,{"screen":"home","col":7,"row":0,"item_type":"APP","ref":{"path":"switch/Made Up.nsp"}}]}""")
        var ok: Boolean? = null
        CocoonSetup.run(ctx, quiet = true) { ok = it }
        for (i in 1..200) { if (ok != null) break; Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS) }
        assertEquals("the backup was read", true, ok)
    }

    /** A new app of Tandem's has to be in the list of places too, or Bar icons can't offer it. */
    @Test fun everyAppHasItsPlace() = assertEquals(BuiltInApps.all.map { it.id }.sorted(), OwnPlaces.ALL.sorted())

    /** Music stood in the bar as a second Settings. */
    @Test fun everyAppHasItsOwnIconInTheBar() = assertEquals(OwnPlaces.ALL.size, OwnPlaces.ALL.map(SystemBar::glyph).distinct().size)

    @Test fun eachIsThereAndAfterARestart() {
        val bar = SystemBar.shownIds()
        addByHand(all)
        assertEquals(emptyList<String>(), missing())
        assertEquals("the bar keeps its own", bar, SystemBar.shownIds())
        restart()
        assertEquals(emptyList<String>(), missing())
        // Off the bar, the tile stays.
        Store.updateSettings { it.copy(look = it.look.copy(barIcons = emptyList())) }
        restart()
        assertEquals(emptyList<String>(), missing())
    }

    @Test fun onEveryLayout() {
        addByHand(all)
        for (layout in StudioPlan.layouts) {
            Store.updateSettings { it.copy(look = Look(homeLayout = layout)) }
            // The Library is one list of games: there they are in its bar, as many as it holds.
            if (OwnApps.spots()) assertEquals(layout, all.toSet(), catalog().own.toSet())
            else assertTrue(layout, OwnApps.bar().size == OwnPlaces.BAR_MOST)
        }
    }

    @Test fun afterAnImport() {
        bring("silk", "log", "picnic", "settings")
        val brought = listOf("tandem:themes", "tandem:journal", "tandem:gallery", "tandem:settings")
        assertEquals("the backup's own four have their place already", brought, brought.filter { it in missing() })
        addByHand(all)
        restart()
        assertEquals(emptyList<String>(), missing())
        // The same backup once more: what was put there by hand stays, once.
        bring("silk", "log", "picnic", "settings")
        restart()
        assertEquals(emptyList<String>(), missing())
        assertEquals(all.size, catalog().arranged().count { OwnPlaces.idOf(it) != null })
    }

    /** Put there by hand, then an import that has it too, then the update: only what the import alone put there goes. */
    @Test fun afterAnUpdateFrom0170() {
        val two = listOf("tandem:journal", "tandem:themes")
        undo.writeText("""{"grid":{"added":["tandem:journal"]},"look":{},"imported":{"added":["tandem:journal","tandem:themes"]}}""")
        update(IconGridConfig(order = two + "s:switch", added = two))
        assertEquals(listOf("tandem:journal"), IconGridStore.config.added)
    }

    /** Without the top bar the home is where they are: an import leaves out none the backup has. */
    @Test fun afterAnImportWithoutTheBar() {
        Store.updateSettings { it.copy(look = it.look.copy(systemBar = false)) }
        bring("silk", "log", "picnic", "settings")
        val brought = listOf("tandem:themes", "tandem:journal", "tandem:gallery", "tandem:settings")
        assertEquals(emptyList<String>(), brought.filter { it in missing() })
        restart()
        assertEquals(emptyList<String>(), brought.filter { it in missing() })
    }

    @Test fun afterAnUpdateFrom0171() {
        val made = all.joinToString(",") { "\"$it\"" }
        undo.writeText("""{"grid":{},"look":{},"imported":{"added":[$made]}}""")
        // 0.17.1 has taken the import's twins away already: what is there now was put there since.
        update(IconGridConfig(order = all + "s:switch", added = all, own = 1))
        assertEquals(emptyList<String>(), missing())
        restart()
        assertEquals(emptyList<String>(), missing())
        // One it had nowhere is put there now.
        update(IconGridConfig(order = listOf("s:switch"), own = 1))
        addByHand(all)
        restart()
        assertEquals(emptyList<String>(), missing())
    }
}
