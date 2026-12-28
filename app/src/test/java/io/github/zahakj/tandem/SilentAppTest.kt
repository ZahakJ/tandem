package io.github.zahakj.tandem

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch

/** DroidDeck's library stops answering: the scan goes on, with the games it gave before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SilentAppTest {
    class Provider : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor {
            hangs?.await()
            return MatrixCursor(arrayOf(DroidDeckContract.COL_APP_ID, DroidDeckContract.COL_SOURCE, DroidDeckContract.COL_NAME)).apply { for ((id, name) in games) addRow(arrayOf(id, "steam", name)) }
        }
        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, v: ContentValues?) = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    }

    companion object {
        @Volatile var hangs: CountDownLatch? = null
        @Volatile var games = mapOf("1001" to "Coral Quest", "1002" to "Owl Night")
    }

    @Test(timeout = 60_000) fun noAnswerKeepsTheKnownGames() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pm = shadowOf(app.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = DroidDeckContract.PACKAGE; applicationInfo = ApplicationInfo().apply { packageName = DroidDeckContract.PACKAGE; name = "DroidDeck" } })
        pm.addOrUpdateProvider(ProviderInfo().apply { authority = DroidDeckContract.AUTHORITY; packageName = DroidDeckContract.PACKAGE; name = Provider::class.java.name; applicationInfo = ApplicationInfo().apply { packageName = DroidDeckContract.PACKAGE } })
        shadowOf(app).grantPermissions(DroidDeckContract.PERMISSION)
        Robolectric.setupContentProvider(Provider::class.java, DroidDeckContract.AUTHORITY)
        // A test before this one in the same process: its folder is still the one written to.
        AppLibraries::class.java.getDeclaredField("dir").apply { isAccessible = true }.set(AppLibraries, null)
        AppLibraries.init(app)
        fun here() = java.io.File(app.filesDir, "app-games/games").listFiles().orEmpty().map { it.name }.sorted()

        assertTrue(AppLibraries.sync(app, emptyList(), force = true))
        assertEquals(AppLibraries.Status.Found(2, shared = true), AppLibraries.droidDeck)
        val before = here()
        assertEquals(2, before.size)

        val never = CountDownLatch(1); hangs = never
        try {
            val from = System.nanoTime()
            assertFalse("nothing changed", AppLibraries.sync(app, emptyList(), force = true))
            assertTrue((System.nanoTime() - from) / 1_000_000 in 4_000..15_000)
            assertEquals(before, here())
            assertEquals(AppLibraries.Status.Found(2, shared = true), AppLibraries.droidDeck)
        } finally { never.countDown(); hangs = null }

        // An answer without a game does take it away.
        games = games - "1002"
        assertTrue(AppLibraries.sync(app, emptyList(), force = true))
        assertEquals(1, here().size)
    }
}
