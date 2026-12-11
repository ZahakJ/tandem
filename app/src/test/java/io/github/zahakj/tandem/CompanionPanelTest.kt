package io.github.zahakj.tandem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionPanelTest {
    // `dumpsys window windows`, shortened, on the Thor with Peanuts+ playing: its Presentation over the companion.
    private val peanuts = """
          Window #11 Window{3eb8423 u0 dev.nxnative.android.peanuts.plus/dev.nxnative.android.GameActivity}:
            mDisplayId=0 rootTaskId=11966 mSession=Session{92e8997 15819:u0a10154}
            mAttrs={(0,0)(fillxfill) ty=BASE_APPLICATION}
          Window #15 Window{653148f u0 dev.nxnative.android.peanuts.plus}:
            mDisplayId=4 rootTaskId=11675 mSession=Session{92e8997 15819:u0a10154}
            mAttrs={(0,0)(fillxfill) gr=FILL CENTER ty=PRESENTATION}
          Window #16 Window{1b08f76 u0 io.github.zahakj.tandem/io.github.zahakj.tandem.CompanionActivity}:
            mDisplayId=4 rootTaskId=11971 mSession=Session{8fa3a3f 30363:u0a10155}
    """.trimIndent()

    @Test fun anEmulatorsOwnBottomScreenIsFound() {
        assertTrue(CompanionPanel.gameDrawsHere(peanuts, "dev.nxnative.android.peanuts.plus", 4))
    }

    @Test fun onlyTheGamesWindowsOnThatDisplayCount() {
        // Eden draws on the top screen only; Tandem's own windows aren't the game's.
        assertFalse(CompanionPanel.gameDrawsHere(peanuts, "dev.eden.eden_emulator", 4))
        assertFalse(CompanionPanel.gameDrawsHere(peanuts, "dev.nxnative.android.peanuts.plus", 2))
        assertFalse(CompanionPanel.gameDrawsHere(peanuts, "dev.nxnative.android", 4))
        assertFalse(CompanionPanel.gameDrawsHere(null, "dev.nxnative.android.peanuts.plus", 4))
        assertFalse(CompanionPanel.gameDrawsHere(peanuts, null, 4))
    }
}
