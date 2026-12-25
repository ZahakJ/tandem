package io.github.zahakj.tandem.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the Settings catalog reads of the open page: a change to another page must not build it again. */
class CatalogRebuildTest {
    @Test fun `a page change is heard only for the page asked about`() {
        val mine = Route.SettingsPage("play/perf")
        val route = mutableStateOf<Route>(Route.Settings)
        val open = openState(mine) { route.value }
        val observer = SnapshotStateObserver { it() }
        observer.start()
        var heard = 0
        fun read(): Boolean { var v = false; observer.observeReads("catalog", { heard++ }) { v = open.value }; return v }
        fun go(r: Route) { route.value = r; Snapshot.sendApplyNotifications() }
        try {
            assertFalse(read())
            go(Route.SettingsPage("screens")); go(Route.SettingsPage("sound")); go(Route.Home)
            assertEquals(0, heard)
            go(mine)
            assertEquals(1, heard)
            assertTrue(read())
            go(Route.Settings)
            assertEquals(2, heard)
        } finally { observer.stop() }
    }
}
