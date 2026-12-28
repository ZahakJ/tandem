package io.github.zahakj.tandem

import androidx.compose.runtime.MutableState
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** An emulator Tandem doesn't get for anybody still plays its system when it is there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InstalledFirstTest {
    private val duck = "com.github.stenzek.duckstation"

    @Suppress("UNCHECKED_CAST")
    private fun installed(vararg pkgs: String) {
        (Emulators::class.java.getDeclaredField("installed\$delegate").apply { isAccessible = true }.get(null) as MutableState<Set<String>>).value = pkgs.toSet()
    }

    @After fun over() = installed()

    @Test fun duckStationPlaysPlayStationWhenItIsInstalled() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val psx = Platforms.all(ctx).first { it.id == "psx" }
        val game = Game(psx, File("/sdcard/ROMs/psx/Coral Quest.chd"), "Coral Quest", null)
        val picks = EmulatorPicks.load(ctx)
        val h = Handheld(34, 16, snapdragon = true, twoScreens = true)
        fun gets(ready: Boolean) = picks.plan(listOf(PickSystem("psx", ready, core = true)), h).gets.map { it.app.id }
        assertEquals(null, picks.app("duckstation"))
        // Alone and beside RetroArch, whichever came first; and nothing else is offered for it then.
        for (with in listOf(arrayOf(duck), arrayOf(Platforms.RETROARCH, duck))) {
            installed(*with)
            assertEquals(duck, psx.players.first().packageName); assertEquals(duck, psx.playerFor(game)!!.packageName)
            assertTrue(gets(ready = psx.players.isNotEmpty()).isEmpty())
        }
        installed(Platforms.RETROARCH)
        assertEquals("RetroArch · SwanStation", psx.playerFor(game)!!.name)
        installed()
        assertTrue(psx.players.isEmpty()); assertEquals(listOf("retroarch"), gets(ready = false))
    }
}
