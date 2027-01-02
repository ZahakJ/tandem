package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.text.TextLayoutResult
import io.github.zahakj.tandem.AppMemory
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.MemoryMap
import io.github.zahakj.tandem.ProcLine
import io.github.zahakj.tandem.ProcState
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.SizedPath
import io.github.zahakj.tandem.StorageKind
import io.github.zahakj.tandem.StorageReport
import io.github.zahakj.tandem.Tx
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The lower screen's own words beside a page: whole, and above its row of buttons. */
class LowerFootShot : OneScreenPages() {
    private val gb = 1024L * 1024 * 1024
    private val mb = 1024L * 1024

    @org.junit.After fun back() = clear()

    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun english() = whole("en", 1f)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun englishLarge() = whole("en", 1.3f)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun french() = whole("fr", 1f)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun frenchLarge() = whole("fr", 1.3f)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun arabic() = whole("ar", 1f)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun arabicLarge() = whole("ar", 1.3f)

    private fun whole(lang: String, font: Float) {
        size = Size(832, 468, font); other = Size(538, 468)
        open()
        val wrong = ArrayList<String>()
        val edge = size.w * 2f
        for ((name, show, then) in views()) {
            runCatching { go("carousel", lang, ::clear, show) }.onFailure { wrong += "$name: did not open, $it"; settle(2000) }
            rule.runOnUiThread(then); settle(1500)
            val lists = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && it.boundsInRoot.left >= edge }
            rule.runOnUiThread { for (l in lists) l.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 100_000f) }
            if (lists.isNotEmpty()) settle(900)
            val row = rule.onAllNodes(hasTestTag("keys-foot"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.lastOrNull()
            if (row == null) wrong += "$name: no row of buttons"
            val words = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and !hasAnyAncestor(hasTestTag("keys-foot")) and !hasAnyAncestor(hasTestTag("button-hint")), useUnmergedTree = true)
                .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && full(it).left >= edge }
            if (words.isEmpty()) wrong += "$name: nothing to read"
            for (n in words) {
                val text = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }.take(60)
                val at = full(n)
                // (A row a little lower than the space between lines takes nothing off the letters.)
                // A list may cut what scrolls out of it at its top; nothing else is cut anywhere, and nothing lies under the row.
                val scrolls = generateSequence(n.parent) { it.parent }.any { SemanticsProperties.VerticalScrollAxisRange in it.config }
                if (row != null && (if (scrolls) n.boundsInRoot else at).let { it.bottom > row.top + 2f && it.top < row.bottom && it.height > 6f }) wrong += "$name: \"$text\" ends at ${at.bottom.toInt()}, the row begins at ${row.top.toInt()}"
                if (!scrolls && (n.boundsInRoot.height < at.height * 0.8f || n.size.height < tall(n) * 0.8f)) wrong += "$name: \"$text\" is cut, ${n.boundsInRoot.height.toInt()} of ${at.height.toInt()}, its lines need ${tall(n).toInt()} of ${n.size.height}"
            }
            shoot(name)
        }
        val tag = lang + if (font == 1f) "" else "-large"
        sheetOut("foot-$tag")
        java.io.File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen/foot-$tag.txt").writeText(wrong.joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Where it stands, with what a parent cuts off. */
    private fun full(n: SemanticsNode): Rect = n.layoutInfo.coordinates.let { it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false) }

    /** How high its lines are, whatever height it was given. */
    private fun tall(n: SemanticsNode): Float {
        val out = ArrayList<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out.firstOrNull()?.multiParagraph?.height ?: 0f
    }

    /** A name, how to open it, and what is highlighted there. */
    private fun views(): List<Triple<String, () -> Unit, () -> Unit>> = listOf(
        Triple("memory locked", { memory(); SystemUi.open(SystemUi.MEMORY) }, { MemoryPage.focused = "one.lantern" }),
        Triple("memory game", { memory(); SystemUi.open(SystemUi.MEMORY) }, { MemoryPage.focused = "one.player" }),
        Triple("memory all", { memory(); SystemUi.open(SystemUi.MEMORY) }, { MemoryPage.focused = null }),
        Triple("storage place", { storage(); SystemUi.open(SystemUi.STORAGE) }, {
            StoragePage.focused = StorageEntry("place:storage", Tx.s(R.string.system_disk_internal), Tx.s(R.string.system_disk_place_storage), 371 * gb, Palette.Mint, Glyph.Drive, rel = "", isDir = true)
        }),
        Triple("storage file", { storage(); SystemUi.open(SystemUi.STORAGE) }, {
            StoragePage.focused = StorageEntry("file:Download/A long walk around the lake.zip", "A long walk around the lake.zip", "ZIP", 5_800 * mb, Palette.Sky, Glyph.Text, rel = "Download/Walks/A long walk around the lake.zip", modified = System.currentTimeMillis() - 9L * 86_400_000)
        }),
        Triple("storage all", { storage(); SystemUi.open(SystemUi.STORAGE) }, { StoragePage.focused = null }),
        Triple("monitor", { memory(); MonitorDemo.snap = io.github.zahakj.tandem.monitor.Snapshot(); MonitorDemo.disk = 61 * gb to 238 * gb; SystemUi.open(SystemUi.MONITOR) }, {}),
        Triple("handbook contents", { handbook() }, {}),
        Triple("handbook picture", { handbook() }, { HandbookUi.bottomPicture = true }),
        Triple("wifi here", { wifi() }, { WifiPanel.focused = WifiPanel.CURRENT }),
        Triple("wifi other", { wifi() }, { WifiPanel.focused = WifiPanel.netKey("Harbour Cafe") }),
        Triple("bluetooth here", { bluetooth() }, { BtPanel.focused = "dev:aa:00:00:00:00:01" }),
        Triple("bluetooth near", { bluetooth() }, { BtPanel.focused = "dev:aa:00:00:00:00:02" }),
        Triple("smart folder", { SmartFolderForm.openNew(); SmartFolderForm.name = "Long evenings by the lake" }, {
            SmartFolderForm.matches = io.github.zahakj.tandem.Libraries.all.orEmpty().flatMap { it.games }.let { g -> List(60) { g[it % g.size] } }
        }),
        Triple("share code", { Nav.goNow(Route.ShareLook); LookQr.title = "Coral Quest"; LookQr.link = "https://example.com/look" }, {}),
    ) + pages().filter { it.first in setOf("sources", "keyboard", "status editor") }.map { Triple("story behind " + it.first, it.third, {}) }

    private fun wifi() {
        WifiPanel.still = true; WifiPanel.shizuku = true; WifiPanel.listed = true
        WifiPanel.status = io.github.zahakj.tandem.WifiStatus(true, io.github.zahakj.tandem.WifiLink("Maple House", -47, 5180, "192.0.2.23", 0, 866))
        WifiPanel.scans = listOf(
            io.github.zahakj.tandem.WifiScan("02:00:5e:10:20:a4", "Maple House", 5180, -47, "[RSN-PSK-CCMP][ESS]", 2.0),
            io.github.zahakj.tandem.WifiScan("02:00:5e:10:20:a5", "Harbour Cafe", 2437, -61, "[RSN-PSK-CCMP][ESS]", 2.0),
        )
        WifiPanel.saved = listOf(io.github.zahakj.tandem.WifiSaved(0, "Maple House", io.github.zahakj.tandem.WifiSecurity.Wpa2))
        RadioPanel.show(RadioPanel.Kind.Wifi)
    }

    private fun bluetooth() {
        BtPanel.still = true; BtPanel.granted = true; BtPanel.enabled = true
        BtPanel.items = listOf(
            io.github.zahakj.tandem.BtItem("aa:00:00:00:00:01", "Birchwood Pad", io.github.zahakj.tandem.BtKind.Controller, bonded = true, connected = true, battery = 80),
            io.github.zahakj.tandem.BtItem("aa:00:00:00:00:02", "Meadow Buds", io.github.zahakj.tandem.BtKind.Controller, bonded = false, connected = false, rssi = -58),
        )
        RadioPanel.show(RadioPanel.Kind.Bluetooth)
    }

    private fun handbook() {
        io.github.zahakj.tandem.data.Handbook.init(rule.activity)
        HandbookUi.open(io.github.zahakj.tandem.data.HbLink.Page("settings", ""))
    }

    private fun app(pkg: String, state: ProcState, vararg mbs: Long) =
        AppMemory(pkg, mbs.mapIndexed { i, m -> ProcLine(1000 + i, 10_200, m * 1024, if (i == 0) pkg else "$pkg:part$i", m * 1024) }, state, 10_200, true)

    private fun memory() {
        MemoryPage.still = true
        MemoryPage.info = MemInfo(total = 11_800 * mb, available = 4_700 * mb, free = 640 * mb, cached = 3_900 * mb, buffers = 30 * mb, swapTotal = 4 * gb, swapFree = 3_300 * mb)
        val g = game("Comet Courier")
        MemoryPage.rows = listOf(
            MemRow(app("one.player", ProcState.Background, 2_850, 310, 120, 80, 40, 20), "Player", g, io.github.zahakj.tandem.RunningGame("one.player", "Player", g, System.currentTimeMillis() - 3_600_000), true, MemoryMap.Guard.Ok, true),
            MemRow(app("one.lantern", ProcState.Front, 238, 90, 60, 30, 20), "Lantern", null, null, false, MemoryMap.Guard.Self, false),
            MemRow(app("one.brook", ProcState.Active, 296), "Brook", null, null, false, MemoryMap.Guard.Ok, true),
            MemRow(app("one.meadow", ProcState.Cached, 172), "Meadow", null, null, false, MemoryMap.Guard.Ok, true),
        )
    }

    private fun storage() {
        StoragePage.still = true
        StoragePage.stack.clear()
        StoragePage.report = StorageReport(
            at = System.currentTimeMillis() - 240_000, total = 476 * gb, free = 105 * gb,
            kinds = mapOf(
                StorageKind.Games.name to 211 * gb, StorageKind.Pc.name to 38 * gb, StorageKind.Media.name to 19 * gb, StorageKind.Emulators.name to 27 * gb,
                StorageKind.Tandem.name to 900 * mb, StorageKind.Apps.name to 41 * gb, StorageKind.Other.name to 22 * gb,
            ),
            systems = listOf("switch" to 141L, "ps2" to 62L, "windows" to 38L, "psp" to 21L, "gba" to 9L, "snes" to 2L).map { (n, s) -> SizedPath("Games/$n", s * gb) },
            dirs = mapOf("" to 371 * gb, "Games" to 268 * gb), privileged = true, complete = true,
        )
    }

    /** Nothing made up is left for the next page. */
    private fun clear() {
        MemoryPage.still = false; MemoryPage.info = null; MemoryPage.rows = null; MemoryPage.focused = null
        StoragePage.still = false; StoragePage.report = null; StoragePage.focused = null
        MonitorDemo.snap = null; MonitorDemo.disk = null
        HandbookUi.bottomPicture = false; LookQr.link = null
        WifiPanel.still = false; WifiPanel.shizuku = false; WifiPanel.listed = false; WifiPanel.status = null; WifiPanel.scans = emptyList(); WifiPanel.saved = emptyList(); WifiPanel.focused = null
        BtPanel.still = false; BtPanel.items = emptyList(); BtPanel.focused = null
    }
}
